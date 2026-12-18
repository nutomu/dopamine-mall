package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * カスタム屋の即時カスタム・魔改造ロジック（Issue #200 / #201）。
 * <ul>
 *   <li>預かり注文（{@link DepositNpc.DepositOrder}）を使わず、その場で即座に結果が確定する。</li>
 *   <li>ベースは武器または防具、素材はベース自身以外の任意アイテム（1個消費）。</li>
 *   <li>手数料は {@code 500円 + ベースのR × 10円}（500〜1,500円、タイムセール20%オフ）。</li>
 *   <li>効果転移：異種効果は両方保持（上限2つ）、同種効果は強い方のみ残す。
 *       候補が3つ以上ある場合は確定前プレビューで保持する2効果の組合せをプレイヤーが選択する。</li>
 *   <li>強化値：ベース＋素材の合計強化値を基準に {@code -1 / 0 / +1} の均等振れ（下限0）。
 *       上限（{@link Item#MAX_ENHANCE}）を超過した分は切り捨てず、
 *       組み合わせ効果（第3段階 #201）の発生率ボーナス（+5%/点、上限+15%）へ変換して保持する。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class CustomShop {

    /** 1装備が保持できる効果の最大数。 */
    public static final int MAX_EFFECTS = 2;
    /** 強化値上限超過1点あたりの組み合わせ効果発生率ボーナス（%）。 */
    public static final int OVERFLOW_BONUS_PER_POINT = 5;
    /** 超過ボーナスの上限（%）。 */
    public static final int MAX_OVERFLOW_BONUS_PERCENT = 15;
    /** カスタム屋の基本手数料（円）。 */
    public static final int BASE_FEE = 500;
    /** カスタム屋のベースレアリティ1あたりの追加手数料（円）。 */
    public static final int FEE_PER_RARITY = 10;
    /** カスタム屋修理のマイナス1段階あたり料金（円、Issue #222）。 */
    public static final int REPAIR_FEE_PER_POINT = 150;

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
        public final int baseEnhance;
        public final int enhanceSum;
        public final int minResultEnhance;
        public final int maxResultEnhance;
        public final boolean canOverflow;
        public final List<ItemEffect> candidates;
        public final List<List<ItemEffect>> effectChoices;
        /** ベースが既に保持している組み合わせ効果（未付与なら null）。 */
        public final ComboEffect existingComboEffect;
        /** 今回の素材で新たに付与される組み合わせ効果候補。 */
        public final ComboEffect candidateComboEffect;
        /** ベース＋素材合算後の引き継ぎ確定ボーナス（%、上限+15%）。 */
        public final int previewComboBonusPercent;
        /** 既存組み合わせ効果の戦闘中発動率（%、未付与なら 0）。 */
        public final int existingComboRatePercent;
        /** 新組み合わせ効果の戦闘中発動率（%）。 */
        public final int candidateComboRatePercent;
        /** 既存の組み合わせ効果があり、置換／維持を選択できるかどうか。 */
        public final boolean canChooseComboKeepOrReplace;

        public Preview(Item base, Item material, int fee,
                       int baseEnhance, int enhanceSum,
                       int minResultEnhance, int maxResultEnhance,
                       boolean canOverflow,
                       List<ItemEffect> candidates,
                       List<List<ItemEffect>> effectChoices,
                       ComboEffect existingComboEffect,
                       ComboEffect candidateComboEffect,
                       int previewComboBonusPercent) {
            this.base = base;
            this.material = material;
            this.fee = fee;
            this.baseEnhance = baseEnhance;
            this.enhanceSum = enhanceSum;
            this.minResultEnhance = minResultEnhance;
            this.maxResultEnhance = maxResultEnhance;
            this.canOverflow = canOverflow;
            this.candidates = Collections.unmodifiableList(candidates);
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
        public final int beforeEnhance;
        public final int afterEnhance;
        public final int enhanceDelta;
        public final int overflowPoints;
        public final int addedComboBonusPercent;
        public final int totalComboBonusPercent;
        public final List<ItemEffect> keptEffects;
        public final ComboEffect finalComboEffect;
        public final int finalComboRatePercent;
        public final boolean unequippedWeapon;
        public final boolean unequippedArmor;

        Result(Status status, Item customizedBase, String consumedMaterialName,
               int feePaid, int beforeEnhance, int afterEnhance, int enhanceDelta,
               int overflowPoints, int addedComboBonusPercent, int totalComboBonusPercent,
               List<ItemEffect> keptEffects,
               ComboEffect finalComboEffect,
               boolean unequippedWeapon, boolean unequippedArmor) {
            this.status = status;
            this.customizedBase = customizedBase;
            this.consumedMaterialName = consumedMaterialName;
            this.feePaid = feePaid;
            this.beforeEnhance = beforeEnhance;
            this.afterEnhance = afterEnhance;
            this.enhanceDelta = enhanceDelta;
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
            return new Result(status, null, "", 0, 0, 0, 0, 0, 0, 0,
                    Collections.<ItemEffect>emptyList(), null, false, false);
        }
    }

    /** ベース装備として選択可能かどうか（武器・防具のみ。最大強化でも効果転移・超過変換のため選択可）。 */
    public static boolean isEligibleBase(Item item) {
        return item != null
                && (item.kind.type == Item.Type.WEAPON || item.kind.type == Item.Type.ARMOR);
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
     * ベースと素材の効果を統合し、同種効果は強い方のみ残した候補リストを返す。
     * <ul>
     *   <li>{@link ItemEffect.Kind#CRIT}: 同種扱い。{@code powerRarity} が高い方（発生率が高い方）を残す。</li>
     *   <li>{@link ItemEffect.Kind#SLAYER}: 対象カテゴリが同一なら同種として重複除去。別カテゴリは異種扱い。</li>
     *   <li>{@link ItemEffect.Kind#DOUBLE_ATTACK}: 同種として1つに統合。</li>
     * </ul>
     */
    public static List<ItemEffect> mergeEffectCandidates(Item base, Item material) {
        List<ItemEffect> merged = new ArrayList<ItemEffect>();
        if (base != null) {
            for (int i = 0; i < base.effects.size(); i++) {
                addOrUpgradeEffect(merged, base.effects.get(i));
            }
        }
        if (material != null) {
            for (int i = 0; i < material.effects.size(); i++) {
                addOrUpgradeEffect(merged, material.effects.get(i));
            }
        }
        return merged;
    }

    private static void addOrUpgradeEffect(List<ItemEffect> target, ItemEffect incoming) {
        if (incoming == null) {
            return;
        }
        for (int i = 0; i < target.size(); i++) {
            ItemEffect existing = target.get(i);
            if (isSameEffectCategory(existing, incoming)) {
                if (incoming.kind == ItemEffect.Kind.CRIT && incoming.powerRarity > existing.powerRarity) {
                    target.set(i, incoming);
                }
                return;
            }
        }
        target.add(incoming);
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
     * 確定前プレビューでプレイヤーが選べる「保持効果の組合せ一覧」を返す。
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

    /** 確定前プレビューを生成する。ベースまたは素材が不正なら null を返す。 */
    public static Preview preview(Item base, Item material, FloorEvent event) {
        if (!isEligibleBase(base) || material == null || base == material) {
            return null;
        }
        int fee = feeFor(base, event);
        int sum = base.enhanceLevel + material.enhanceLevel;
        int minFloor = sum < 0 ? Item.MIN_ENHANCE : 0;
        int minResult = Math.max(minFloor, Math.min(Item.MAX_ENHANCE, sum - 1));
        int maxResult = Math.max(minFloor, Math.min(Item.MAX_ENHANCE, sum + 1));
        boolean canOverflow = (sum + 1) > Item.MAX_ENHANCE;
        List<ItemEffect> candidates = mergeEffectCandidates(base, material);
        List<List<ItemEffect>> choices = buildEffectChoices(base, material);
        int carriedBonus = Math.min(MAX_OVERFLOW_BONUS_PERCENT,
                Math.max(0, base.comboBonusPercent) + Math.max(0, material.comboBonusPercent));
        ComboEffect candidateCombo = ComboEffect.fromCustomization(base, material);
        return new Preview(base, material, fee, base.enhanceLevel, sum,
                minResult, maxResult, canOverflow, candidates, choices,
                base.comboEffect, candidateCombo, carriedBonus);
    }

    /**
     * 即時カスタムを実行する。
     * <ul>
     *   <li>素材は1個消費（束アイテムなら count--、単体なら inventory から除去）。</li>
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
     * 即時カスタムを実行する（既存の組み合わせ効果を置換するか維持するかを指定可能、Issue #201）。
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
        int fee = feeFor(base, event);
        if (playerGold < fee) {
            return Result.error(Status.INSUFFICIENT_GOLD);
        }

        List<List<ItemEffect>> choices = buildEffectChoices(base, material);
        if (effectChoiceIndex < 0 || effectChoiceIndex >= choices.size()) {
            return Result.error(Status.INVALID_CHOICE);
        }
        List<ItemEffect> chosenEffects = choices.get(effectChoiceIndex);

        int beforeEnhance = base.enhanceLevel;
        int sum = base.enhanceLevel + material.enhanceLevel;
        int minFloor = sum < 0 ? Item.MIN_ENHANCE : 0;
        int delta = (rng != null ? rng.nextInt(3) : 1) - 1; // -1, 0, +1
        int rawEnhance = sum + delta;
        int afterEnhance;
        int overflowPoints = 0;
        if (rawEnhance > Item.MAX_ENHANCE) {
            afterEnhance = Item.MAX_ENHANCE;
            overflowPoints = rawEnhance - Item.MAX_ENHANCE;
        } else {
            afterEnhance = Math.max(minFloor, rawEnhance);
        }

        int prevBonus = Math.max(0, base.comboBonusPercent);
        int carriedBonus = Math.min(MAX_OVERFLOW_BONUS_PERCENT,
                prevBonus + Math.max(0, material.comboBonusPercent));
        int newBonus = carriedBonus;
        if (overflowPoints > 0) {
            newBonus = Math.min(MAX_OVERFLOW_BONUS_PERCENT,
                    carriedBonus + overflowPoints * OVERFLOW_BONUS_PER_POINT);
        }
        int addedBonus = Math.max(0, newBonus - prevBonus);
        ComboEffect candidateCombo = ComboEffect.fromCustomization(base, material);
        ComboEffect finalCombo = (base.comboEffect == null || replaceComboEffect)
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

        return new Result(Status.OK, base, materialName, fee,
                beforeEnhance, afterEnhance, delta,
                overflowPoints, addedBonus, newBonus,
                chosenEffects, finalCombo, unequippedWeapon, unequippedArmor);
    }
}
