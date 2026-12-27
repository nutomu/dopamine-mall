package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * カスタム屋の即時カスタム・魔改造ロジック（Issue #200 / #201 / #492）。
 * <ul>
 *   <li>預かり注文（{@link DepositNpc.DepositOrder}）を使わず、その場で即座に結果が確定する。</li>
 *   <li>ベースは武器または防具（強化値上限 {@link Item#MAX_ENHANCE} 到達済みでも選択可）、
 *       くっつけるアイテムはベース自身以外の任意アイテム（1個消費）。</li>
 *   <li>手数料は {@code 500円 + ベースのR × 10円}（500〜1,500円、タイムセール20%オフ）。</li>
 *   <li>付与効果の選抜：異種効果は両方保持（上限2つ）、同種効果は強い方のみ残す。
 *       選択件数は {@code min(候補数, 2)} 件ちょうどで統一し、初期選択はベースの効果を優先する。</li>
 *   <li>強化値（Issue #492）：同じ装備（同一 {@link Item.Kind}）をくっつけた場合のみ上昇し、
 *       違うアイテムではベースの強化値を維持する。
 *       上昇量は {@code max(1, くっつける装備の強化値 × 係数)}（最低保証 +1）。
 *       係数ボーナスはくっつける装備の強化値がプラスのときのみ内部確率（1倍80%／2倍10%／3倍5%／4倍3%／5倍1.9%／10倍0.1%）で発生する。
 *       上限（{@link Item#MAX_ENHANCE} = +10）を超過した分は切り捨てず、
 *       合成効果の発動率ボーナス（+5%/点、上限+15%）へ変換して保持する。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class CustomShop {

    /** 1装備が保持できる付与効果の最大数。 */
    public static final int MAX_EFFECTS = 2;
    /** 強化値上限超過1点あたりの合成効果発動率ボーナス（%）。 */
    public static final int OVERFLOW_BONUS_PER_POINT = 5;
    /** 超過ボーナスの上限（%）。 */
    public static final int MAX_OVERFLOW_BONUS_PERCENT = 15;
    /** カスタム屋の基本手数料（円）。 */
    public static final int BASE_FEE = 500;
    /** カスタム屋のベースレアリティ1あたりの追加手数料（円）。 */
    public static final int FEE_PER_RARITY = 10;
    /** カスタム屋修理のマイナス1段階あたり料金（円、Issue #222）。 */
    public static final int REPAIR_FEE_PER_POINT = 150;
    /** 強化値係数ボーナス抽選の分母（千分率、Issue #492）。 */
    public static final int BONUS_ROLL_SCALE = 1000;

    private CustomShop() {
    }

    /** カスタム実行の判定結果。 */
    public enum Status {
        OK,
        INVALID_BASE,
        INVALID_MATERIAL,
        SAME_ITEM,
        INSUFFICIENT_GOLD,
        INVALID_CHOICE,
        NOT_NEEDED
    }

    /** 魔改造の強化値係数ボーナス段階（カスタム屋の完了台詞分岐用、Issue #492）。 */
    public enum EnhanceBonusTier {
        /** 通常（1倍、または異なるアイテム、またはくっつける装備の強化値が0以下）。 */
        NONE,
        /** 上出来（2〜4倍）。 */
        GOOD,
        /** とびきり（5倍）。 */
        GREAT,
        /** 最高クラス（10倍）。 */
        MIRACLE
    }

    /** 付与効果の選抜候補1件（保持アイテム名・ベース由来フラグ付き、Issue #492）。 */
    public static final class EffectCandidate {
        public final ItemEffect effect;
        public final String sourceItemName;
        public final boolean fromBase;

        public EffectCandidate(ItemEffect effect, String sourceItemName, boolean fromBase) {
            this.effect = effect;
            this.sourceItemName = sourceItemName != null ? sourceItemName : "";
            this.fromBase = fromBase;
        }
    }

    /** カスタム屋修理の実行結果（Issue #222）。 */
    public static final class RepairResult {
        public final Status status;
        public final Item repairedItem;
        public final int beforeEnhance;
        public final int afterEnhance;
        public final int feePaid;

        RepairResult(Status status, Item repairedItem, int beforeEnhance, int afterEnhance, int feePaid) {
            this.status = status;
            this.repairedItem = repairedItem;
            this.beforeEnhance = beforeEnhance;
            this.afterEnhance = afterEnhance;
            this.feePaid = feePaid;
        }

        static RepairResult error(Status status) {
            return new RepairResult(status, null, 0, 0, 0);
        }
    }

    /** 確定前プレビュー情報。 */
    public static final class Preview {
        public final Item base;
        public final Item material;
        public final int fee;
        public final boolean sameEquipment;
        public final int baseEnhance;
        /** 最低保証での強化値上昇量（異種アイテムなら 0、同種装備なら max(1, material.enhanceLevel)）。 */
        public final int guaranteedEnhanceGain;
        /** 最低保証での魔改造後強化値（上限 {@link Item#MAX_ENHANCE} にクランプ）。 */
        public final int guaranteedResultEnhance;
        /** 最低保証での上限超過ポイント。 */
        public final int guaranteedOverflowPoints;
        public final int enhanceSum;
        public final int minResultEnhance;
        public final int maxResultEnhance;
        public final boolean canOverflow;
        public final List<ItemEffect> candidates;
        public final List<EffectCandidate> effectCandidates;
        public final List<List<ItemEffect>> effectChoices;
        /** ベースが既に保持している合成効果（未付与なら null）。 */
        public final ComboEffect existingComboEffect;
        /** 今回のくっつけるアイテムで新たに付与される合成効果候補。 */
        public final ComboEffect candidateComboEffect;
        /** ベース＋くっつけるアイテム合算後の引き継ぎ確定ボーナス（%、上限+15%）。 */
        public final int previewComboBonusPercent;
        /** 既存合成効果の戦闘中発動率（%、未付与なら 0）。 */
        public final int existingComboRatePercent;
        /** 新合成効果の戦闘中発動率（%）。 */
        public final int candidateComboRatePercent;
        /** 既存の合成効果があり、置換／維持を選択できるかどうか。 */
        public final boolean canChooseComboKeepOrReplace;

        public Preview(Item base, Item material, int fee,
                       boolean sameEquipment,
                       int baseEnhance, int guaranteedEnhanceGain,
                       int guaranteedResultEnhance, int guaranteedOverflowPoints,
                       List<ItemEffect> candidates,
                       List<EffectCandidate> effectCandidates,
                       List<List<ItemEffect>> effectChoices,
                       ComboEffect existingComboEffect,
                       ComboEffect candidateComboEffect,
                       int previewComboBonusPercent) {
            this.base = base;
            this.material = material;
            this.fee = fee;
            this.sameEquipment = sameEquipment;
            this.baseEnhance = baseEnhance;
            this.guaranteedEnhanceGain = guaranteedEnhanceGain;
            this.guaranteedResultEnhance = guaranteedResultEnhance;
            this.guaranteedOverflowPoints = guaranteedOverflowPoints;
            this.enhanceSum = baseEnhance + guaranteedEnhanceGain;
            this.minResultEnhance = guaranteedResultEnhance;
            this.maxResultEnhance = guaranteedResultEnhance;
            this.canOverflow = guaranteedOverflowPoints > 0;
            this.candidates = Collections.unmodifiableList(candidates);
            this.effectCandidates = Collections.unmodifiableList(effectCandidates);
            this.effectChoices = Collections.unmodifiableList(effectChoices);
            this.existingComboEffect = existingComboEffect;
            this.candidateComboEffect = candidateComboEffect;
            this.previewComboBonusPercent = previewComboBonusPercent;
            this.existingComboRatePercent = existingComboEffect != null
                    ? existingComboEffect.displayRatePercent(previewComboBonusPercent) : 0;
            this.candidateComboRatePercent = candidateComboEffect != null
                    ? candidateComboEffect.displayRatePercent(previewComboBonusPercent) : 0;
            this.canChooseComboKeepOrReplace = existingComboEffect != null && candidateComboEffect != null;
        }
    }

    /** 即時カスタム実行の結果。 */
    public static final class Result {
        public final Status status;
        public final Item customizedBase;
        public final String consumedMaterialName;
        public final int feePaid;
        public final boolean sameEquipment;
        public final int beforeEnhance;
        public final int afterEnhance;
        public final int enhanceDelta;
        public final int enhanceMultiplier;
        public final int enhanceGain;
        public final EnhanceBonusTier enhanceBonusTier;
        public final int overflowPoints;
        public final int addedComboBonusPercent;
        public final int totalComboBonusPercent;
        public final List<ItemEffect> keptEffects;
        public final ComboEffect finalComboEffect;
        public final int finalComboRatePercent;
        public final boolean unequippedWeapon;
        public final boolean unequippedArmor;

        Result(Status status, Item customizedBase, String consumedMaterialName,
               int feePaid, boolean sameEquipment,
               int beforeEnhance, int afterEnhance, int enhanceDelta,
               int enhanceMultiplier, int enhanceGain, EnhanceBonusTier enhanceBonusTier,
               int overflowPoints, int addedComboBonusPercent, int totalComboBonusPercent,
               List<ItemEffect> keptEffects,
               ComboEffect finalComboEffect,
               boolean unequippedWeapon, boolean unequippedArmor) {
            this.status = status;
            this.customizedBase = customizedBase;
            this.consumedMaterialName = consumedMaterialName;
            this.feePaid = feePaid;
            this.sameEquipment = sameEquipment;
            this.beforeEnhance = beforeEnhance;
            this.afterEnhance = afterEnhance;
            this.enhanceDelta = enhanceDelta;
            this.enhanceMultiplier = enhanceMultiplier;
            this.enhanceGain = enhanceGain;
            this.enhanceBonusTier = enhanceBonusTier != null ? enhanceBonusTier : EnhanceBonusTier.NONE;
            this.overflowPoints = overflowPoints;
            this.addedComboBonusPercent = addedComboBonusPercent;
            this.totalComboBonusPercent = totalComboBonusPercent;
            this.keptEffects = keptEffects == null
                    ? Collections.<ItemEffect>emptyList()
                    : Collections.unmodifiableList(new ArrayList<ItemEffect>(keptEffects));
            this.finalComboEffect = finalComboEffect;
            this.finalComboRatePercent = finalComboEffect != null
                    ? finalComboEffect.displayRatePercent(totalComboBonusPercent) : 0;
            this.unequippedWeapon = unequippedWeapon;
            this.unequippedArmor = unequippedArmor;
        }

        static Result error(Status status) {
            return new Result(status, null, "", 0, false,
                    0, 0, 0, 1, 0, EnhanceBonusTier.NONE,
                    0, 0, 0,
                    Collections.<ItemEffect>emptyList(), null, false, false);
        }
    }

    /** ベース装備として選択可能かどうか（武器・防具のみ。最大強化+10でも効果転移・超過変換のため選択可）。 */
    public static boolean isEligibleBase(Item item) {
        return item != null
                && (item.kind.type == Item.Type.WEAPON || item.kind.type == Item.Type.ARMOR);
    }

    /** 魔改造済み装備かどうか（魔改造では必ず合成効果が付くため、合成効果の有無で判定する。Issue #492）。 */
    public static boolean isCustomized(Item item) {
        return item != null && item.comboEffect != null;
    }

    /** 同じ装備（同一アイテム種別ID）かどうか。強化値や付与効果が違っても同種なら true（Issue #492）。 */
    public static boolean isSameEquipment(Item base, Item material) {
        return isEligibleBase(base) && material != null && base.kind == material.kind;
    }

    /**
     * 強化値係数ボーナスの抽選（内部仕様、Issue #492）。
     * <ul>
     *   <li>1倍: 80.0%（0..799）</li>
     *   <li>2倍: 10.0%（800..899）</li>
     *   <li>3倍: 5.0%（900..949）</li>
     *   <li>4倍: 3.0%（950..979）</li>
     *   <li>5倍: 1.9%（980..998）</li>
     *   <li>10倍: 0.1%（999）</li>
     * </ul>
     */
    public static int rollEnhanceMultiplier(Random rng) {
        if (rng == null) {
            return 1;
        }
        return multiplierForRoll(rng.nextInt(BONUS_ROLL_SCALE));
    }

    /** 0..999 の千分率ロール値を強化値係数（1/2/3/4/5/10）へ変換する。 */
    public static int multiplierForRoll(int roll) {
        if (roll < 800) {
            return 1;
        }
        if (roll < 900) {
            return 2;
        }
        if (roll < 950) {
            return 3;
        }
        if (roll < 980) {
            return 4;
        }
        if (roll < 999) {
            return 5;
        }
        return 10;
    }

    /** 強化値係数からカスタム屋の完了台詞段階を返す（Issue #492）。 */
    public static EnhanceBonusTier bonusTierForMultiplier(int multiplier) {
        if (multiplier >= 10) {
            return EnhanceBonusTier.MIRACLE;
        }
        if (multiplier >= 5) {
            return EnhanceBonusTier.GREAT;
        }
        if (multiplier >= 2) {
            return EnhanceBonusTier.GOOD;
        }
        return EnhanceBonusTier.NONE;
    }

    /** 最低保証での強化値上昇量を返す（同種装備なら max(1, くっつける装備の強化値)、異種なら 0）。 */
    public static int guaranteedEnhanceGain(Item base, Item material) {
        if (!isSameEquipment(base, material)) {
            return 0;
        }
        return Math.max(1, material.enhanceLevel);
    }

    /** 指定係数での強化値上昇量を返す（くっつける装備の強化値が0以下なら係数は効かず最低保証+1）。 */
    public static int calculateEnhanceGain(Item base, Item material, int multiplier) {
        if (!isSameEquipment(base, material)) {
            return 0;
        }
        if (material.enhanceLevel <= 0) {
            return 1;
        }
        int mult = Math.max(1, multiplier);
        return Math.max(1, material.enhanceLevel * mult);
    }

    /** カスタム屋で修理可能かどうか（武器・防具かつ強化値がマイナスの場合のみ。Issue #222）。 */
    public static boolean isRepairable(Item item) {
        return isEligibleBase(item) && item.enhanceLevel < 0;
    }

    /**
     * カスタム屋のベース選択画面（step 0）で対象行を操作可能（グレーアウトしない）とみなすか判定する（Issue #225）。
     * 魔改造可能（所持2個以上かつ魔改造費以上）または修理可能（マイナス強化値かつ修理費以上）のいずれかを満たせば true。
     */
    public static boolean isBaseRowSelectable(Item item, int inventorySize, int playerGold, FloorEvent event) {
        if (!isEligibleBase(item)) {
            return false;
        }
        boolean canCustomize = inventorySize >= 2 && playerGold >= feeFor(item, event);
        boolean canRepair = isRepairable(item) && playerGold >= repairFeeFor(item, event);
        return canCustomize || canRepair;
    }

    /**
     * カスタム屋修理の手数料（円）：マイナス幅に比例（{@code |enhanceLevel| × 150円}、タイムセール20%オフ）。
     * 修理対象外なら 0 を返す。
     */
    public static int repairFeeFor(Item item, FloorEvent event) {
        if (!isRepairable(item)) {
            return 0;
        }
        int deficit = -Item.clampEnhance(item.enhanceLevel);
        int raw = deficit * REPAIR_FEE_PER_POINT;
        if (event == FloorEvent.SALE) {
            return Math.max(1, (raw * 4) / 5);
        }
        return raw;
    }

    /**
     * カスタム屋でマイナス強化値の装備を 0 まで修理する（Issue #222）。
     * プラス側への強化は魔改造（{@link #execute}）のみ。
     */
    public static RepairResult repair(Item item, int playerGold, FloorEvent event) {
        if (!isEligibleBase(item)) {
            return RepairResult.error(Status.INVALID_BASE);
        }
        if (item.enhanceLevel >= 0) {
            return RepairResult.error(Status.NOT_NEEDED);
        }
        int fee = repairFeeFor(item, event);
        if (playerGold < fee) {
            return RepairResult.error(Status.INSUFFICIENT_GOLD);
        }
        int before = item.enhanceLevel;
        item.enhanceLevel = 0;
        return new RepairResult(Status.OK, item, before, 0, fee);
    }

    /**
     * カスタム屋の手数料（円）：{@code 500 + ベースのR × 10}（500〜1,500円）。
     * タイムセール時は20%オフ（既存ショップ・NPC仕様と統一）。
     */
    public static int feeFor(Item base, FloorEvent event) {
        int rarity = base != null ? Math.max(0, Math.min(100, base.kind.rarity)) : 0;
        int raw = BASE_FEE + rarity * FEE_PER_RARITY;
        if (event == FloorEvent.SALE) {
            return Math.max(1, (raw * 4) / 5);
        }
        return raw;
    }

    /**
     * ベースとくっつけるアイテムの付与効果を統合し、保持アイテム名・ベース由来フラグ付き候補一覧を返す（Issue #492）。
     */
    public static List<EffectCandidate> buildEffectCandidates(Item base, Item material) {
        List<EffectCandidate> merged = new ArrayList<EffectCandidate>();
        String baseName = base != null ? DepositNpc.formatItemName(base) : "";
        String matName = material != null ? DepositNpc.formatItemName(material) : "";
        if (base != null) {
            for (int i = 0; i < base.effects.size(); i++) {
                addOrUpgradeEffectCandidate(merged, base.effects.get(i), baseName, true);
            }
        }
        if (material != null) {
            for (int i = 0; i < material.effects.size(); i++) {
                addOrUpgradeEffectCandidate(merged, material.effects.get(i), matName, false);
            }
        }
        return merged;
    }

    private static void addOrUpgradeEffectCandidate(List<EffectCandidate> target,
                                                    ItemEffect incoming,
                                                    String sourceItemName,
                                                    boolean fromBase) {
        if (incoming == null) {
            return;
        }
        for (int i = 0; i < target.size(); i++) {
            EffectCandidate existing = target.get(i);
            if (isSameEffectCategory(existing.effect, incoming)) {
                if ((incoming.kind == ItemEffect.Kind.CRIT || incoming.kind == ItemEffect.Kind.ATTACK_UP)
                        && incoming.powerRarity > existing.effect.powerRarity) {
                    target.set(i, new EffectCandidate(incoming, sourceItemName, existing.fromBase));
                }
                return;
            }
        }
        target.add(new EffectCandidate(incoming, sourceItemName, fromBase));
    }

    /**
     * ベースとくっつけるアイテムの効果を統合し、同種効果は強い方のみ残した候補リストを返す。
     * <ul>
     *   <li>{@link ItemEffect.Kind#CRIT}: 同種扱い。{@code powerRarity} が高い方（発生率が高い方）を残す。</li>
     *   <li>{@link ItemEffect.Kind#ATTACK_UP}: 同種扱い。{@code powerRarity} が高い方（上昇率が高い方）を残す。</li>
     *   <li>{@link ItemEffect.Kind#SLAYER}: 対象カテゴリが同一なら同種として重複除去。別カテゴリは異種扱い。</li>
     *   <li>{@link ItemEffect.Kind#DOUBLE_ATTACK}: 同種として1つに統合。</li>
     * </ul>
     */
    public static List<ItemEffect> mergeEffectCandidates(Item base, Item material) {
        List<EffectCandidate> entries = buildEffectCandidates(base, material);
        List<ItemEffect> merged = new ArrayList<ItemEffect>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            merged.add(entries.get(i).effect);
        }
        return merged;
    }

    private static boolean isSameEffectCategory(ItemEffect a, ItemEffect b) {
        if (a.kind != b.kind) {
            return false;
        }
        if (a.kind == ItemEffect.Kind.SLAYER) {
            return a.targetCategory == b.targetCategory;
        }
        return true;
    }

    /**
     * 付与効果の必須選択件数：{@code min(候補数, 2)} 件ちょうど（Issue #492）。
     * 0件は0件、1〜2件は全件、3件以上はちょうど2件。
     */
    public static int requiredEffectSelectionCount(int candidateCount) {
        return Math.min(Math.max(0, candidateCount), MAX_EFFECTS);
    }

    /** 付与効果の選択件数が決定条件（{@code min(候補数, 2)} 件ちょうど）を満たすか判定する（Issue #492）。 */
    public static boolean isEffectSelectionValid(int candidateCount, int selectedCount) {
        return selectedCount == requiredEffectSelectionCount(candidateCount);
    }

    /**
     * 付与効果チェックボックスの初期選択状態を返す（Issue #492）。
     * ベースの効果を優先して {@code min(候補数, 2)} 件を選択済みにする。
     */
    public static boolean[] initialEffectSelection(List<EffectCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return new boolean[0];
        }
        int n = candidates.size();
        boolean[] selected = new boolean[n];
        int required = requiredEffectSelectionCount(n);
        int picked = 0;
        for (int i = 0; i < n && picked < required; i++) {
            if (candidates.get(i).fromBase) {
                selected[i] = true;
                picked++;
            }
        }
        for (int i = 0; i < n && picked < required; i++) {
            if (!selected[i]) {
                selected[i] = true;
                picked++;
            }
        }
        return selected;
    }

    /**
     * 確定前プレビューでプレイヤーが選べる「付与効果の組合せ一覧」を返す。
     * 候補が2つ以下ならそのまま全保持する1択、3つ以上なら上限2つの全組合せ C(n, 2) を返す。
     */
    public static List<List<ItemEffect>> buildEffectChoices(Item base, Item material) {
        List<ItemEffect> candidates = mergeEffectCandidates(base, material);
        List<List<ItemEffect>> choices = new ArrayList<List<ItemEffect>>();
        if (candidates.size() <= MAX_EFFECTS) {
            choices.add(Collections.unmodifiableList(candidates));
            return choices;
        }
        for (int i = 0; i < candidates.size(); i++) {
            for (int j = i + 1; j < candidates.size(); j++) {
                List<ItemEffect> pair = new ArrayList<ItemEffect>(MAX_EFFECTS);
                pair.add(candidates.get(i));
                pair.add(candidates.get(j));
                choices.add(Collections.unmodifiableList(pair));
            }
        }
        return choices;
    }

    /** 効果リストの表示用整形文字列（空なら「効果なし」）。 */
    public static String formatEffectList(List<ItemEffect> effects) {
        if (effects == null || effects.isEmpty()) {
            return Localization.t("custom.no_effects");
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < effects.size(); i++) {
            if (i > 0) {
                sb.append(" / ");
            }
            sb.append(effects.get(i).label());
        }
        return sb.toString();
    }

    /** 確定前プレビューを生成する（決定論版）。ベースまたはくっつけるアイテムが不正なら null を返す。 */
    public static Preview preview(Item base, Item material, FloorEvent event) {
        return preview(base, material, event, null, null);
    }

    /** 確定前プレビューを生成する（乱数または確定済み候補を指定可能、Issue #521 案A）。 */
    public static Preview preview(Item base, Item material, FloorEvent event,
                                  ComboEffect presetCandidateCombo, Random rng) {
        if (!isEligibleBase(base) || material == null || base == material) {
            return null;
        }
        int fee = feeFor(base, event);
        boolean sameEquip = isSameEquipment(base, material);
        int guaranteedGain = guaranteedEnhanceGain(base, material);
        int guaranteedRaw = base.enhanceLevel + guaranteedGain;
        int guaranteedResult;
        int guaranteedOverflow;
        if (sameEquip && guaranteedRaw > Item.MAX_ENHANCE) {
            guaranteedResult = Item.MAX_ENHANCE;
            guaranteedOverflow = guaranteedRaw - Item.MAX_ENHANCE;
        } else {
            guaranteedResult = sameEquip ? Math.max(Item.MIN_ENHANCE, guaranteedRaw) : base.enhanceLevel;
            guaranteedOverflow = 0;
        }
        List<EffectCandidate> candidateEntries = buildEffectCandidates(base, material);
        List<ItemEffect> candidates = new ArrayList<ItemEffect>(candidateEntries.size());
        for (int i = 0; i < candidateEntries.size(); i++) {
            candidates.add(candidateEntries.get(i).effect);
        }
        List<List<ItemEffect>> choices = buildEffectChoices(base, material);
        int carriedBonus = Math.min(MAX_OVERFLOW_BONUS_PERCENT,
                Math.max(0, base.comboBonusPercent) + Math.max(0, material.comboBonusPercent));
        ComboEffect candidateCombo = presetCandidateCombo != null
                ? presetCandidateCombo
                : ComboEffect.fromCustomization(base, material, rng);
        return new Preview(base, material, fee, sameEquip,
                base.enhanceLevel, guaranteedGain, guaranteedResult, guaranteedOverflow,
                candidates, candidateEntries, choices,
                base.comboEffect, candidateCombo, carriedBonus);
    }

    /**
     * 即時カスタムを実行する。
     * <ul>
     *   <li>くっつけるアイテムは1個消費（束アイテムなら count--、単体なら inventory から除去）。</li>
     *   <li>ベース装備はその場で書き換える（装備中であっても装備状態を維持）。</li>
     *   <li>所持金の減算は呼び出し側が {@link Result#feePaid} 分を適用する。</li>
     * </ul>
     */
    public static Result execute(List<Item> inventory, int baseIndex, int materialIndex,
                                 int effectChoiceIndex,
                                 Item equippedWeapon, Item equippedArmor,
                                 int playerGold, FloorEvent event, Random rng) {
        return execute(inventory, baseIndex, materialIndex, effectChoiceIndex, true,
                equippedWeapon, equippedArmor, playerGold, event, rng);
    }

    /**
     * 即時カスタムを実行する（既存の合成効果を置換するか維持するかを指定可能、Issue #201 / #492）。
     */
    public static Result execute(List<Item> inventory, int baseIndex, int materialIndex,
                                 int effectChoiceIndex, boolean replaceComboEffect,
                                 Item equippedWeapon, Item equippedArmor,
                                 int playerGold, FloorEvent event, Random rng) {
        if (inventory == null || baseIndex < 0 || baseIndex >= inventory.size()) {
            return Result.error(Status.INVALID_BASE);
        }
        if (materialIndex < 0 || materialIndex >= inventory.size()) {
            return Result.error(Status.INVALID_MATERIAL);
        }
        if (baseIndex == materialIndex) {
            return Result.error(Status.SAME_ITEM);
        }
        Item base = inventory.get(baseIndex);
        Item material = inventory.get(materialIndex);
        if (!isEligibleBase(base)) {
            return Result.error(Status.INVALID_BASE);
        }
        if (material == null || material.count <= 0) {
            return Result.error(Status.INVALID_MATERIAL);
        }
        List<List<ItemEffect>> choices = buildEffectChoices(base, material);
        if (effectChoiceIndex < 0 || effectChoiceIndex >= choices.size()) {
            return Result.error(Status.INVALID_CHOICE);
        }
        return executeCore(inventory, baseIndex, materialIndex, choices.get(effectChoiceIndex),
                replaceComboEffect, null, equippedWeapon, equippedArmor, playerGold, event, rng);
    }

    /**
     * チェックボックス選択マスク（{@link #buildEffectCandidates} に対応）で即時カスタムを実行する（Issue #492）。
     * 選択件数が {@code min(候補数, 2)} 件ちょうどでない場合は {@link Status#INVALID_CHOICE} を返す。
     */
    public static Result executeWithSelectedEffects(List<Item> inventory, int baseIndex, int materialIndex,
                                                    boolean[] selectedMask, boolean replaceComboEffect,
                                                    Item equippedWeapon, Item equippedArmor,
                                                    int playerGold, FloorEvent event, Random rng) {
        return executeWithSelectedEffects(inventory, baseIndex, materialIndex,
                selectedMask, replaceComboEffect, null,
                equippedWeapon, equippedArmor, playerGold, event, rng);
    }

    /**
     * Step3 プレビューで確定した合成効果候補（{@code presetCandidateCombo}）を指定して即時カスタムを実行する（Issue #521 案A）。
     */
    public static Result executeWithSelectedEffects(List<Item> inventory, int baseIndex, int materialIndex,
                                                    boolean[] selectedMask, boolean replaceComboEffect,
                                                    ComboEffect presetCandidateCombo,
                                                    Item equippedWeapon, Item equippedArmor,
                                                    int playerGold, FloorEvent event, Random rng) {
        if (inventory == null || baseIndex < 0 || baseIndex >= inventory.size()) {
            return Result.error(Status.INVALID_BASE);
        }
        if (materialIndex < 0 || materialIndex >= inventory.size()) {
            return Result.error(Status.INVALID_MATERIAL);
        }
        if (baseIndex == materialIndex) {
            return Result.error(Status.SAME_ITEM);
        }
        Item base = inventory.get(baseIndex);
        Item material = inventory.get(materialIndex);
        if (!isEligibleBase(base)) {
            return Result.error(Status.INVALID_BASE);
        }
        if (material == null || material.count <= 0) {
            return Result.error(Status.INVALID_MATERIAL);
        }
        List<EffectCandidate> candidates = buildEffectCandidates(base, material);
        int candidateCount = candidates.size();
        if (candidateCount == 0) {
            if (selectedMask != null && selectedMask.length > 0) {
                for (int i = 0; i < selectedMask.length; i++) {
                    if (selectedMask[i]) {
                        return Result.error(Status.INVALID_CHOICE);
                    }
                }
            }
            return executeCore(inventory, baseIndex, materialIndex, Collections.<ItemEffect>emptyList(),
                    replaceComboEffect, presetCandidateCombo, equippedWeapon, equippedArmor, playerGold, event, rng);
        }
        if (selectedMask == null || selectedMask.length != candidateCount) {
            return Result.error(Status.INVALID_CHOICE);
        }
        List<ItemEffect> chosenEffects = new ArrayList<ItemEffect>(MAX_EFFECTS);
        for (int i = 0; i < candidateCount; i++) {
            if (selectedMask[i]) {
                chosenEffects.add(candidates.get(i).effect);
            }
        }
        if (!isEffectSelectionValid(candidateCount, chosenEffects.size())) {
            return Result.error(Status.INVALID_CHOICE);
        }
        return executeCore(inventory, baseIndex, materialIndex, chosenEffects,
                replaceComboEffect, presetCandidateCombo, equippedWeapon, equippedArmor, playerGold, event, rng);
    }

    private static Result executeCore(List<Item> inventory, int baseIndex, int materialIndex,
                                      List<ItemEffect> chosenEffects, boolean replaceComboEffect,
                                      ComboEffect presetCandidateCombo,
                                      Item equippedWeapon, Item equippedArmor,
                                      int playerGold, FloorEvent event, Random rng) {
        Item base = inventory.get(baseIndex);
        Item material = inventory.get(materialIndex);
        int fee = feeFor(base, event);
        if (playerGold < fee) {
            return Result.error(Status.INSUFFICIENT_GOLD);
        }

        int beforeEnhance = base.enhanceLevel;
        boolean sameEquip = isSameEquipment(base, material);
        int appliedMultiplier = 1;
        int gain = 0;
        EnhanceBonusTier bonusTier = EnhanceBonusTier.NONE;
        int afterEnhance;
        int overflowPoints = 0;

        if (sameEquip) {
            if (material.enhanceLevel > 0) {
                appliedMultiplier = rollEnhanceMultiplier(rng);
                bonusTier = bonusTierForMultiplier(appliedMultiplier);
            }
            gain = calculateEnhanceGain(base, material, appliedMultiplier);
            int rawEnhance = beforeEnhance + gain;
            if (rawEnhance > Item.MAX_ENHANCE) {
                afterEnhance = Item.MAX_ENHANCE;
                overflowPoints = rawEnhance - Item.MAX_ENHANCE;
            } else {
                afterEnhance = Math.max(Item.MIN_ENHANCE, rawEnhance);
            }
        } else {
            afterEnhance = beforeEnhance;
        }
        int enhanceDelta = afterEnhance - beforeEnhance;

        int prevBonus = Math.max(0, base.comboBonusPercent);
        int carriedBonus = Math.min(MAX_OVERFLOW_BONUS_PERCENT,
                prevBonus + Math.max(0, material.comboBonusPercent));
        int newBonus = carriedBonus;
        if (overflowPoints > 0) {
            newBonus = Math.min(MAX_OVERFLOW_BONUS_PERCENT,
                    carriedBonus + overflowPoints * OVERFLOW_BONUS_PER_POINT);
        }
        int addedBonus = Math.max(0, newBonus - prevBonus);
        ComboEffect candidateCombo = presetCandidateCombo != null
                ? presetCandidateCombo
                : ComboEffect.fromCustomization(base, material, rng);
        ComboEffect finalCombo = (candidateCombo != null && (base.comboEffect == null || replaceComboEffect))
                ? candidateCombo : base.comboEffect;

        String materialName = DepositNpc.formatItemName(material);
        boolean unequippedWeapon = false;
        boolean unequippedArmor = false;
        if (material.count > 1) {
            material.count--;
        } else {
            inventory.remove(materialIndex);
            if (material == equippedWeapon) {
                unequippedWeapon = true;
            }
            if (material == equippedArmor) {
                unequippedArmor = true;
            }
        }

        base.enhanceLevel = afterEnhance;
        base.comboBonusPercent = newBonus;
        base.comboEffect = finalCombo;
        base.effects.clear();
        base.effects.addAll(chosenEffects);

        return new Result(Status.OK, base, materialName, fee, sameEquip,
                beforeEnhance, afterEnhance, enhanceDelta,
                appliedMultiplier, gain, bonusTier,
                overflowPoints, addedBonus, newBonus,
                chosenEffects, finalCombo, unequippedWeapon, unequippedArmor);
    }
}
