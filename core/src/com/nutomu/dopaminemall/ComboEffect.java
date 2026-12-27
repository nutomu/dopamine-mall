package com.nutomu.dopaminemall;

import java.util.Random;

/**
 * カスタム屋（魔改造）の「組み合わせ効果」テーブルおよび効果計算ロジック（Issue #201 / #195分割3/3）。
 * <ul>
 *   <li>ベース2種（武器／防具）× 素材7カテゴリの14セルを定義する。</li>
 *   <li>装備インスタンス上の転移効果（上限2枠）とは独立した専用1枠として保持する。</li>
 *   <li>魔改造時に付与自体は確定し、確率は戦闘中の発動率（通常枠 10%+R×0.15%+ボーナス上限40%、
 *       低確率枠 5%+R×0.10%+ボーナス上限30%）を表す。</li>
 *   <li>武器・防具ともに戦闘中の判定は1ターン最大1回に制限する。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換（Java 8）で単体テスト可能。
 */
public final class ComboEffect {

    /** 通常枠の基礎発動率（%）。 */
    public static final double NORMAL_BASE_RATE = 10.0;
    /** 通常枠の素材レアリティR1あたりの加算率（%）。 */
    public static final double NORMAL_RATE_PER_RARITY = 0.15;
    /** 通常枠の最大発動率（%）。 */
    public static final double NORMAL_MAX_RATE = 40.0;

    /** 低確率枠の基礎発動率（%）。 */
    public static final double LOW_BASE_RATE = 5.0;
    /** 低確率枠の素材レアリティR1あたりの加算率（%）。 */
    public static final double LOW_RATE_PER_RARITY = 0.10;
    /** 低確率枠の最大発動率（%）。 */
    public static final double LOW_MAX_RATE = 30.0;

    /** 吸血の回復割合（与ダメの20%）。 */
    public static final double VAMPIRISM_RATIO = 0.20;
    /** 吸血の1回あたり回復上限（HP）。 */
    public static final int VAMPIRISM_MAX_HEAL = 5;
    /** 高揚（武器＋DP系）→ DP回復のDP回復量（仮値・調整前提）。 */
    public static final int ELATION_DP_GAIN = 8;
    /** 衝撃波（武器＋投げ物）→ 固定ダメージの追加固定ダメージ最小・最大。 */
    public static final int SHOCKWAVE_MIN_DAMAGE = 3;
    public static final int SHOCKWAVE_MAX_DAMAGE = 5;
    /** スリ（武器＋その他）の獲得金額最小・最大（命中時抽選・1個体上限2回）。 */
    public static final int GOLD_DROP_MIN = 10;
    public static final int GOLD_DROP_MAX = 30;
    /** スリの同一敵個体あたり発動上限回数（Issue #521 合意）。 */
    public static final int STEAL_MAX_PER_ENEMY = 2;
    /** 連撃の追風（武器＋武器）の追撃倍率（旧互換用）。 */
    public static final double FOLLOW_UP_SCALE = 0.5;
    /** 連続攻撃ロマン枠の確率分岐定数（案A: 調整前提）。R>=75 で 乱15% / 運10%、R<75 で 運10%。 */
    public static final double FOLLOW_UP_HIGH_R_RAN_CHANCE = 0.15;
    public static final double FOLLOW_UP_HIGH_R_UN_CHANCE = 0.10;
    public static final double FOLLOW_UP_LOW_R_UN_CHANCE = 0.10;
    /** 追加ダメージ（攻撃力比例）の段階別係数（PR-B では定数定義のみ・新規付与なし）。 */
    public static final double BONUS_ATTACK_DAMAGE_UME = 0.15;
    public static final double BONUS_ATTACK_DAMAGE_TAKE = 0.25;
    public static final double BONUS_ATTACK_DAMAGE_MATSU = 0.35;
    /** しびれ（武器＋ガジェット）の行動不能ターン数。 */
    public static final int PARALYZE_DURATION = 1;

    /** 防具通常3段階（鉄壁・自動再生・興奮防御・トゲ反射）の段階別基礎発動率（%、仮値・調整前提）。 */
    public static final double ARMOR_NORMAL_UME_RATE = 15.0;
    public static final double ARMOR_NORMAL_TAKE_RATE = 22.0;
    public static final double ARMOR_NORMAL_MATSU_RATE = 30.0;
    /** 防具高R帯限定2段階（カウンター・緊急回避）の段階別基礎発動率（%、仮値・調整前提）。 */
    public static final double ARMOR_HIGH_R_TAKE_RATE = 8.0;
    public static final double ARMOR_HIGH_R_MATSU_RATE = 14.0;

    /** カウンター（防具＋武器）の反撃倍率（旧互換デフォルト・段階別定数）。 */
    public static final double COUNTER_SCALE = 1.25;
    public static final double COUNTER_SCALE_TAKE = 1.15;
    public static final double COUNTER_SCALE_MATSU = 1.35;
    /** 鉄壁（防具＋防具）のダメージ軽減率（旧互換デフォルト・段階別定数）。 */
    public static final double IRON_WALL_REDUCTION = 0.30;
    public static final double IRON_WALL_REDUCTION_UME = 0.20;
    public static final double IRON_WALL_REDUCTION_TAKE = 0.30;
    public static final double IRON_WALL_REDUCTION_MATSU = 0.40;
    /** 自動再生（防具＋回復系）の被弾時HP回復量（旧互換デフォルト・段階別定数）。 */
    public static final int AUTO_REGEN_HP = 3;
    public static final int AUTO_REGEN_HP_UME = 2;
    public static final int AUTO_REGEN_HP_TAKE = 3;
    public static final int AUTO_REGEN_HP_MATSU = 5;
    /** 興奮防御（防具＋DP系）の被弾時DP回復量（旧互換デフォルト・段階別定数）。 */
    public static final int ADRENALINE_DP_GAIN = 6;
    public static final int ADRENALINE_DP_UME = 4;
    public static final int ADRENALINE_DP_TAKE = 6;
    public static final int ADRENALINE_DP_MATSU = 9;
    /** トゲ反射（防具＋投げ物）の反射率（旧互換デフォルト・段階別定数）。 */
    public static final double THORNS_RATIO = 0.25;
    public static final double THORNS_RATIO_UME = 0.20;
    public static final double THORNS_RATIO_TAKE = 0.25;
    public static final double THORNS_RATIO_MATSU = 0.35;

    /**
     * 素材アイテムの7カテゴリ。
     * 3人合意の確定優先順（{@link #classifyMaterial(Item.Kind)}）：
     * 武器／防具 ＞ DP系（ドリンク・スイーツ） ＞ 回復系（おにぎり） ＞ ガジェット ＞ 投げ物 ＞ その他。
     */
    public enum MaterialCategory {
        WEAPON,
        ARMOR,
        DP,
        HEAL,
        GADGET,
        THROWING,
        OTHER
    }

    /** ベース2種 × 素材7カテゴリの14セル定義。 */
    public enum Kind {
        // 武器ベース（7マス）
        WEAPON_FOLLOW_UP(Item.Type.WEAPON, MaterialCategory.WEAPON, true, "combo.weapon_follow_up"),
        WEAPON_GUARD_BREAK(Item.Type.WEAPON, MaterialCategory.ARMOR, false, "combo.weapon_guard_break"),
        WEAPON_VAMPIRISM(Item.Type.WEAPON, MaterialCategory.HEAL, false, "combo.weapon_vampirism"),
        WEAPON_ELATION(Item.Type.WEAPON, MaterialCategory.DP, false, "combo.weapon_elation"),
        WEAPON_SHOCKWAVE(Item.Type.WEAPON, MaterialCategory.THROWING, false, "combo.weapon_shockwave"),
        WEAPON_PARALYZE(Item.Type.WEAPON, MaterialCategory.GADGET, true, "combo.weapon_paralyze"),
        WEAPON_GOLD_DROP(Item.Type.WEAPON, MaterialCategory.OTHER, false, "combo.weapon_gold_drop"),

        // 防具ベース（7マス）
        ARMOR_COUNTER(Item.Type.ARMOR, MaterialCategory.WEAPON, true, "combo.armor_counter"),
        ARMOR_IRON_WALL(Item.Type.ARMOR, MaterialCategory.ARMOR, false, "combo.armor_iron_wall"),
        ARMOR_AUTO_REGEN(Item.Type.ARMOR, MaterialCategory.HEAL, false, "combo.armor_auto_regen"),
        ARMOR_ADRENALINE(Item.Type.ARMOR, MaterialCategory.DP, false, "combo.armor_adrenaline"),
        ARMOR_THORNS(Item.Type.ARMOR, MaterialCategory.THROWING, false, "combo.armor_thorns"),
        ARMOR_EMERGENCY_DODGE(Item.Type.ARMOR, MaterialCategory.GADGET, true, "combo.armor_emergency_dodge"),
        ARMOR_ANTI_THEFT(Item.Type.ARMOR, MaterialCategory.OTHER, false, "combo.armor_anti_theft");

        public final Item.Type baseType;
        public final MaterialCategory materialCategory;
        public final boolean lowRate;
        public final String nameKey;

        Kind(Item.Type baseType, MaterialCategory materialCategory, boolean lowRate, String nameKey) {
            this.baseType = baseType;
            this.materialCategory = materialCategory;
            this.lowRate = lowRate;
            this.nameKey = nameKey;
        }

        public String label() {
            return Localization.t(nameKey);
        }

        public String description() {
            return Localization.t(nameKey + ".desc");
        }

        /** ベース種別と素材カテゴリから該当する組み合わせ効果種別を返す（該当なしなら null）。 */
        public static Kind lookup(Item.Type baseType, MaterialCategory category) {
            if (baseType == null || category == null) {
                return null;
            }
            Kind[] values = values();
            for (int i = 0; i < values.length; i++) {
                if (values[i].baseType == baseType && values[i].materialCategory == category) {
                    return values[i];
                }
            }
            return null;
        }
    }

    /** 通常3段階の竹しきい値（R >= 35）。 */
    public static final int TIER_TAKE_MIN_RARITY = 35;
    /** 通常3段階の松しきい値（R >= 70）。 */
    public static final int TIER_MATSU_MIN_RARITY = 70;
    /** 高R帯限定（カウンター・緊急回避・盗難防止の松）しきい値（R >= 75）。 */
    public static final int HIGH_RARITY_TIER_MIN = 75;
    /** 連続攻撃の特上／高R帯2段階の松しきい値（R >= 85）。 */
    public static final int TIER_TOP_MIN_RARITY = 85;

    /**
     * 組み合わせ効果の段階（松竹梅＋連続攻撃用の特上・運・乱）。
     * Issue #521 / #522 PR-A（共通基盤・挙動不変）。
     */
    public enum EffectTier {
        UME("effect.tier.ume"),
        TAKE("effect.tier.take"),
        MATSU("effect.tier.matsu"),
        TOKUJOU("effect.tier.tokujou"),
        UN("effect.tier.un"),
        RAN("effect.tier.ran");

        public final String nameKey;

        EffectTier(String nameKey) {
            this.nameKey = nameKey;
        }

        public String label() {
            return Localization.t(nameKey);
        }
    }

    /** 盗難防止の段階別無効化確率（%）。 */
    public static final int ANTI_THEFT_UME_RATE = 50;
    public static final int ANTI_THEFT_TAKE_RATE = 75;
    public static final int ANTI_THEFT_MATSU_RATE = 100;

    /**
     * 効果種別と素材レアリティ R（0〜100）から、効果別の確定しきい値ルールで段階を算出する。
     * <ul>
     *   <li>{@link Kind#WEAPON_FOLLOW_UP}: R&lt;35 梅 / 35〜69 竹 / 70〜84 松 / R&gt;=85 特上</li>
     *   <li>{@link Kind#ARMOR_COUNTER} / {@link Kind#ARMOR_EMERGENCY_DODGE}: R&lt;75 null（対象外） / 75〜84 竹 / R&gt;=85 松</li>
     *   <li>{@link Kind#ARMOR_ANTI_THEFT}: R&lt;35 梅(50%) / 35〜74 竹(75%) / R&gt;=75 松(100%)</li>
     *   <li>その他（通常3段階）: R&lt;35 梅 / 35〜69 竹 / R&gt;=70 松</li>
     * </ul>
     */
    public static EffectTier resolveTier(Kind kind, int materialRarity) {
        if (kind == null) {
            return null;
        }
        int r = clampRarity(materialRarity);
        if (kind == Kind.WEAPON_FOLLOW_UP) {
            if (r >= TIER_TOP_MIN_RARITY) {
                return EffectTier.TOKUJOU;
            }
            if (r >= TIER_MATSU_MIN_RARITY) {
                return EffectTier.MATSU;
            }
            if (r >= TIER_TAKE_MIN_RARITY) {
                return EffectTier.TAKE;
            }
            return EffectTier.UME;
        }
        if (kind == Kind.ARMOR_COUNTER || kind == Kind.ARMOR_EMERGENCY_DODGE) {
            if (r < HIGH_RARITY_TIER_MIN) {
                return null;
            }
            return r >= TIER_TOP_MIN_RARITY ? EffectTier.MATSU : EffectTier.TAKE;
        }
        if (kind == Kind.ARMOR_ANTI_THEFT) {
            if (r >= HIGH_RARITY_TIER_MIN) {
                return EffectTier.MATSU;
            }
            if (r >= TIER_TAKE_MIN_RARITY) {
                return EffectTier.TAKE;
            }
            return EffectTier.UME;
        }
        if (r >= TIER_MATSU_MIN_RARITY) {
            return EffectTier.MATSU;
        }
        if (r >= TIER_TAKE_MIN_RARITY) {
            return EffectTier.TAKE;
        }
        return EffectTier.UME;
    }

    /** 盗難防止の段階別無効化確率（%）。 */
    public static int antiTheftRatePercent(EffectTier tier) {
        if (tier == EffectTier.MATSU) {
            return ANTI_THEFT_MATSU_RATE;
        }
        if (tier == EffectTier.TAKE) {
            return ANTI_THEFT_TAKE_RATE;
        }
        return ANTI_THEFT_UME_RATE;
    }

    /**
     * 防具効果の発動回数制限（Issue #522 合意）：
     * 回復系（自動再生・興奮防御）は1ターン最大1回、
     * 防御・反撃・盗難防止系は被弾／盗難発生ごと抽選。
     */
    public static boolean isArmorTurnLimited(Kind kind) {
        return kind == Kind.ARMOR_AUTO_REGEN || kind == Kind.ARMOR_ADRENALINE;
    }

    /** カウンターの段階別反撃倍率。 */
    public static double counterScale(EffectTier tier) {
        if (tier == EffectTier.MATSU) {
            return COUNTER_SCALE_MATSU;
        }
        if (tier == EffectTier.TAKE) {
            return COUNTER_SCALE_TAKE;
        }
        return COUNTER_SCALE;
    }

    /** 鉄壁の段階別ダメージ軽減率。 */
    public static double ironWallReduction(EffectTier tier) {
        if (tier == EffectTier.MATSU) {
            return IRON_WALL_REDUCTION_MATSU;
        }
        if (tier == EffectTier.TAKE) {
            return IRON_WALL_REDUCTION_TAKE;
        }
        if (tier == EffectTier.UME) {
            return IRON_WALL_REDUCTION_UME;
        }
        return IRON_WALL_REDUCTION;
    }

    /** 自動再生の段階別HP回復量。 */
    public static int autoRegenHp(EffectTier tier) {
        if (tier == EffectTier.MATSU) {
            return AUTO_REGEN_HP_MATSU;
        }
        if (tier == EffectTier.TAKE) {
            return AUTO_REGEN_HP_TAKE;
        }
        if (tier == EffectTier.UME) {
            return AUTO_REGEN_HP_UME;
        }
        return AUTO_REGEN_HP;
    }

    /** 興奮防御の段階別DP回復量。 */
    public static int adrenalineDpGain(EffectTier tier) {
        if (tier == EffectTier.MATSU) {
            return ADRENALINE_DP_MATSU;
        }
        if (tier == EffectTier.TAKE) {
            return ADRENALINE_DP_TAKE;
        }
        if (tier == EffectTier.UME) {
            return ADRENALINE_DP_UME;
        }
        return ADRENALINE_DP_GAIN;
    }

    /** トゲ反射の段階別反射率。 */
    public static double thornsRatio(EffectTier tier) {
        if (tier == EffectTier.MATSU) {
            return THORNS_RATIO_MATSU;
        }
        if (tier == EffectTier.TAKE) {
            return THORNS_RATIO_TAKE;
        }
        if (tier == EffectTier.UME) {
            return THORNS_RATIO_UME;
        }
        return THORNS_RATIO;
    }

    /** 追加ダメージ（攻撃力比例）の段階別係数（PR-B では定数定義のみ・新規付与は割り当て決定後）。 */
    public static double bonusAttackDamageRatio(EffectTier tier) {
        if (tier == EffectTier.MATSU) {
            return BONUS_ATTACK_DAMAGE_MATSU;
        }
        if (tier == EffectTier.TAKE) {
            return BONUS_ATTACK_DAMAGE_TAKE;
        }
        return BONUS_ATTACK_DAMAGE_UME;
    }

    /**
     * 連続攻撃（{@link Kind#WEAPON_FOLLOW_UP}）の段階を確率分岐（案A）で確定する。
     * Step3 プレビュー生成時に呼び出し、実行結果と一致させる。
     * <ul>
     *   <li>{@code R >= 75}: 乱 15% / 運 10% / それ以外は王道ライン（松 or 特上）</li>
     *   <li>{@code R < 75}: 運 10% / それ以外は王道ライン（梅 / 竹 / 松）</li>
     * </ul>
     */
    public static EffectTier resolveFollowUpTier(int materialRarity, Random rng) {
        int r = clampRarity(materialRarity);
        if (rng != null) {
            double roll = rng.nextDouble();
            if (r >= HIGH_RARITY_TIER_MIN) {
                if (roll < FOLLOW_UP_HIGH_R_RAN_CHANCE) {
                    return EffectTier.RAN;
                }
                if (roll < FOLLOW_UP_HIGH_R_RAN_CHANCE + FOLLOW_UP_HIGH_R_UN_CHANCE) {
                    return EffectTier.UN;
                }
            } else if (roll < FOLLOW_UP_LOW_R_UN_CHANCE) {
                return EffectTier.UN;
            }
        }
        return resolveTier(Kind.WEAPON_FOLLOW_UP, r);
    }

    /**
     * 連続攻撃（{@link Kind#WEAPON_FOLLOW_UP}）の攻撃回数を段階別確率テーブルから抽選する（Issue #521）。
     * <ul>
     *   <li>梅: 1回90%・2回10%（期待1.10）</li>
     *   <li>竹: 1回80%・2回20%（期待1.20）</li>
     *   <li>松: 1回80%・2回10%・3回10%（期待1.30）</li>
     *   <li>特上: 1回70%・2回20%・3回10%（期待1.40）</li>
     *   <li>運: 1回95%・4回4%・5回1%（期待1.16）</li>
     *   <li>乱: 1回90%・2回4%・3回3%・4回2%・5回1%（期待1.23）</li>
     * </ul>
     */
    public static int rollFollowUpHitCount(EffectTier tier, Random rng) {
        if (rng == null || tier == null) {
            return 1;
        }
        int p = rng.nextInt(100);
        switch (tier) {
            case UME:
                return p < 90 ? 1 : 2;
            case TAKE:
                return p < 80 ? 1 : 2;
            case MATSU:
                if (p < 80) return 1;
                if (p < 90) return 2;
                return 3;
            case TOKUJOU:
                if (p < 70) return 1;
                if (p < 90) return 2;
                return 3;
            case UN:
                if (p < 95) return 1;
                if (p < 99) return 4;
                return 5;
            case RAN:
                if (p < 90) return 1;
                if (p < 94) return 2;
                if (p < 97) return 3;
                if (p < 99) return 4;
                return 5;
            default:
                return 1;
        }
    }

    /** スリが同一敵個体へさらに発動可能か判定する（上限 {@link #STEAL_MAX_PER_ENEMY} 回）。 */
    public static boolean canTriggerStealOn(Enemy target) {
        return target != null && target.comboStealCount < STEAL_MAX_PER_ENEMY;
    }

    public final Kind kind;
    /** 組み合わせ元素材のレアリティ R（0〜100）。 */
    public final int materialRarity;
    /** 効果の段階（旧セーブ互換・高R帯未満の防具効果は null 可）。 */
    public final EffectTier tier;

    public ComboEffect(Kind kind, int materialRarity) {
        this(kind, materialRarity, resolveTier(kind, materialRarity));
    }

    public ComboEffect(Kind kind, int materialRarity, EffectTier tier) {
        this.kind = kind;
        this.materialRarity = clampRarity(materialRarity);
        this.tier = tier;
    }

    private static int clampRarity(int r) {
        if (r < 0) {
            return 0;
        }
        if (r > 100) {
            return 100;
        }
        return r;
    }

    /**
     * 素材アイテム種別を7カテゴリのいずれかへ決定的に分類する。
     * <p>
     * 優先順（3人合意）：
     * <ol>
     *   <li>武器（{@link Item.Type#WEAPON}）</li>
     *   <li>防具（{@link Item.Type#ARMOR}）</li>
     *   <li>DP系（{@code dopamine > 0}：ドリンク・スイーツ）</li>
     *   <li>回復系（{@code heal > 0}：おにぎり）</li>
     *   <li>ガジェット（状態異常・割合ダメージ・固定ダメージアイテム）</li>
     *   <li>投げ物（上記以外の {@link Item.Type#ARROW}：ダーツ・ビー玉・乾電池・ゴルフボール・ボーリング玉）</li>
     *   <li>その他（上記以外のフォールバック枠）</li>
     * </ol>
     */
    public static MaterialCategory classifyMaterial(Item.Kind kind) {
        if (kind == null) {
            return MaterialCategory.OTHER;
        }
        if (kind.type == Item.Type.WEAPON) {
            return MaterialCategory.WEAPON;
        }
        if (kind.type == Item.Type.ARMOR) {
            return MaterialCategory.ARMOR;
        }
        if (kind.dopamine > 0) {
            return MaterialCategory.DP;
        }
        if (kind.heal > 0) {
            return MaterialCategory.HEAL;
        }
        if (kind.statusKind != null || kind.percentDamageItem || kind.fixedDamageItem) {
            return MaterialCategory.GADGET;
        }
        if (kind.type == Item.Type.ARROW) {
            return MaterialCategory.THROWING;
        }
        return MaterialCategory.OTHER;
    }

    /** ベース装備と素材アイテムから付与される組み合わせ効果を生成する（決定論版、不正なら null）。 */
    public static ComboEffect fromCustomization(Item base, Item material) {
        return fromCustomization(base, material, null);
    }

    /**
     * ベース装備と素材アイテムから付与される組み合わせ効果を生成する（不正なら null）。
     * {@code rng != null} のとき、連続攻撃（{@link Kind#WEAPON_FOLLOW_UP}）は案Aの確率分岐で段階を確定する。
     */
    public static ComboEffect fromCustomization(Item base, Item material, Random rng) {
        if (base == null || material == null || base.kind == null || material.kind == null) {
            return null;
        }
        if (base.kind.type != Item.Type.WEAPON && base.kind.type != Item.Type.ARMOR) {
            return null;
        }
        MaterialCategory cat = classifyMaterial(material.kind);
        Kind kind = Kind.lookup(base.kind.type, cat);
        if (kind == null) {
            return null;
        }
        EffectTier resolvedTier = (kind == Kind.WEAPON_FOLLOW_UP)
                ? resolveFollowUpTier(material.kind.rarity, rng)
                : resolveTier(kind, material.kind.rarity);
        // 高R帯限定防具効果（カウンター・緊急回避）で R < 75 のときは候補外（null）とする（Issue #522 合意）
        if (resolvedTier == null) {
            return null;
        }
        return new ComboEffect(kind, material.kind.rarity, resolvedTier);
    }

    /** 旧セーブ互換（tier == null）も考慮した実効段階を返す（高R帯未満の旧防具は null）。 */
    public EffectTier effectiveTier() {
        return tier != null ? tier : resolveTier(kind, materialRarity);
    }

    /**
     * 戦闘中の発動率（%）を算出する。
     * <ul>
     *   <li>防具効果（Issue #522 段階別定数テーブル＋オーバーフローボーナス）：
     *       盗難防止は 梅50/竹75/松100%（上限100%）、
     *       高R帯限定（カウンター・緊急回避）は 竹8/松14%+ボーナス（上限30%）、
     *       通常防具（鉄壁・自動再生・興奮防御・トゲ反射）は 梅15/竹22/松30%+ボーナス（上限40%）。</li>
     *   <li>武器効果：通常枠 {@code min(40, 10 + R × 0.15 + bonus)} / 低確率枠 {@code min(30, 5 + R × 0.10 + bonus)}。</li>
     * </ul>
     */
    public double triggerRatePercent(int comboBonusPercent) {
        int bonus = Math.max(0, Math.min(CustomShop.MAX_OVERFLOW_BONUS_PERCENT, comboBonusPercent));
        if (kind != null && kind.baseType == Item.Type.ARMOR) {
            EffectTier t = effectiveTier();
            if (kind == Kind.ARMOR_ANTI_THEFT) {
                return Math.min(100.0, antiTheftRatePercent(t) + bonus);
            }
            if (kind == Kind.ARMOR_COUNTER || kind == Kind.ARMOR_EMERGENCY_DODGE) {
                if (t == EffectTier.MATSU) {
                    return Math.min(LOW_MAX_RATE, ARMOR_HIGH_R_MATSU_RATE + bonus);
                }
                if (t == EffectTier.TAKE) {
                    return Math.min(LOW_MAX_RATE, ARMOR_HIGH_R_TAKE_RATE + bonus);
                }
                // 旧セーブ（R < 75 で tier == null）の互換フォールバック
                return Math.min(LOW_MAX_RATE, LOW_BASE_RATE + materialRarity * LOW_RATE_PER_RARITY + bonus);
            }
            if (t == EffectTier.MATSU) {
                return Math.min(NORMAL_MAX_RATE, ARMOR_NORMAL_MATSU_RATE + bonus);
            }
            if (t == EffectTier.TAKE) {
                return Math.min(NORMAL_MAX_RATE, ARMOR_NORMAL_TAKE_RATE + bonus);
            }
            return Math.min(NORMAL_MAX_RATE, ARMOR_NORMAL_UME_RATE + bonus);
        }
        if (kind.lowRate) {
            double raw = LOW_BASE_RATE + materialRarity * LOW_RATE_PER_RARITY + bonus;
            return Math.min(LOW_MAX_RATE, raw);
        }
        double raw = NORMAL_BASE_RATE + materialRarity * NORMAL_RATE_PER_RARITY + bonus;
        return Math.min(NORMAL_MAX_RATE, raw);
    }

    /** 表示用の整数丸め発動率（%）。 */
    public int displayRatePercent(int comboBonusPercent) {
        return (int) Math.round(triggerRatePercent(comboBonusPercent));
    }

    /** 戦闘中の発動判定（0.0〜1.0）。 */
    public boolean rollTrigger(int comboBonusPercent, Random rng) {
        return rollWithRate(triggerRatePercent(comboBonusPercent), rng);
    }

    /**
     * しびれ用の実効発動率（%）。ボス・中ボス級はボーナス込みの最終発動率を半減する。
     */
    public double effectiveParalyzeRatePercent(int comboBonusPercent, boolean isBoss) {
        double base = triggerRatePercent(comboBonusPercent);
        return isBoss ? (base * 0.5) : base;
    }

    /** しびれが同一敵個体へ連続発動しないようにするクールダウン判定（1ターン空ける）。 */
    public static boolean canTriggerParalyzeOn(Enemy target, int currentTurn) {
        if (target == null) {
            return false;
        }
        return currentTurn > target.lastComboStunTurn + 1;
    }

    public static boolean rollWithRate(double ratePercent, Random rng) {
        if (rng == null || ratePercent <= 0.0) {
            return false;
        }
        return rng.nextDouble() * 100.0 < ratePercent;
    }

    /** 連撃の追風（武器＋武器）：0.5倍追撃ダメージ（最低1）。 */
    public static int calcFollowUpDamage(double playerAttack, double targetDefense,
                                         double partMult, Random rng) {
        if (partMult <= 0.0) {
            return 0;
        }
        int base = Enemy.calcDamage(playerAttack * FOLLOW_UP_SCALE, targetDefense, rng);
        return Math.max(1, (int) Math.round(base * partMult));
    }

    /** ガードブレイク（武器＋防具）：{@code floor(対象DEF / 2)}、最低1。 */
    public static int calcGuardBreakBonus(double targetDefense) {
        return Math.max(1, (int) Math.floor(Math.max(0.0, targetDefense) / 2.0));
    }

    /** 吸血（武器＋回復系）：与ダメージの20%、最低1・上限5。 */
    public static int calcVampirismHeal(int dealtDamage) {
        if (dealtDamage <= 0) {
            return 0;
        }
        int raw = (int) Math.round(dealtDamage * VAMPIRISM_RATIO);
        return Math.min(VAMPIRISM_MAX_HEAL, Math.max(1, raw));
    }

    /** 衝撃波（武器＋投げ物）：追加固定ダメージ +3〜5。 */
    public static int rollShockwaveDamage(Random rng) {
        int span = SHOCKWAVE_MAX_DAMAGE - SHOCKWAVE_MIN_DAMAGE + 1;
        return SHOCKWAVE_MIN_DAMAGE + (rng != null ? rng.nextInt(span) : 0);
    }

    /** 武器＋その他（小銭拾い）：撃破時に 10〜30円。 */
    public static int rollGoldDrop(Random rng) {
        int span = GOLD_DROP_MAX - GOLD_DROP_MIN + 1;
        return GOLD_DROP_MIN + (rng != null ? rng.nextInt(span) : 0);
    }

    /** カウンター（防具＋武器）：反撃ダメージ（最低1、旧互換デフォルト倍率）。 */
    public static int calcCounterDamage(double playerAttack, double attackerDefense, Random rng) {
        return calcCounterDamage(playerAttack, attackerDefense, null, rng);
    }

    /** カウンター（防具＋武器）：段階別倍率（竹1.15倍／松1.35倍）で反撃ダメージ（最低1）。 */
    public static int calcCounterDamage(double playerAttack, double attackerDefense, EffectTier tier, Random rng) {
        return Math.max(1, Enemy.calcDamage(playerAttack * counterScale(tier), attackerDefense, rng));
    }

    /** 鉄壁（防具＋防具）：被ダメージ軽減（最低1、旧互換デフォルト30%）。 */
    public static int calcIronWallDamage(int incomingDamage) {
        return calcIronWallDamage(incomingDamage, null);
    }

    /** 鉄壁（防具＋防具）：段階別軽減率（梅20%／竹30%／松40%）で軽減（最低1）。 */
    public static int calcIronWallDamage(int incomingDamage, EffectTier tier) {
        if (incomingDamage <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(incomingDamage * (1.0 - ironWallReduction(tier))));
    }

    /** トゲ反射（防具＋投げ物）：被ダメージ反射（最低1、旧互換デフォルト25%）。 */
    public static int calcThornsDamage(int incomingDamage) {
        return calcThornsDamage(incomingDamage, null);
    }

    /** トゲ反射（防具＋投げ物）：段階別反射率（梅20%／竹25%／松35%）で反射（最低1）。 */
    public static int calcThornsDamage(int incomingDamage, EffectTier tier) {
        if (incomingDamage <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(incomingDamage * thornsRatio(tier)));
    }

    /** 緊急回避（防具＋ガジェット）：被ダメージ半減（切り上げ：3→2）、最低1。 */
    public static int calcEmergencyDodgeDamage(int incomingDamage) {
        if (incomingDamage <= 0) {
            return 0;
        }
        return Math.max(1, (incomingDamage + 1) / 2);
    }

    public String label() {
        EffectTier t = effectiveTier();
        if (kind != null && t != null) {
            return Localization.t("effect.with_tier", kind.label(), t.label());
        }
        return kind.label();
    }

    /** 表示用の合成効果説明（現在言語、防具は段階別数値を反映、Issue #492 / #522）。 */
    public String description() {
        if (kind == null) {
            return "";
        }
        EffectTier t = effectiveTier();
        if (t != null) {
            switch (kind) {
                case WEAPON_FOLLOW_UP:
                    return Localization.t("combo.weapon_follow_up.desc_fmt", followUpOddsSummary(t));
                case ARMOR_COUNTER:
                    return Localization.t("combo.armor_counter.desc_fmt", (int) Math.round(counterScale(t) * 100.0));
                case ARMOR_IRON_WALL:
                    return Localization.t("combo.armor_iron_wall.desc_fmt", (int) Math.round(ironWallReduction(t) * 100.0));
                case ARMOR_AUTO_REGEN:
                    return Localization.t("combo.armor_auto_regen.desc_fmt", autoRegenHp(t));
                case ARMOR_ADRENALINE:
                    return Localization.t("combo.armor_adrenaline.desc_fmt", adrenalineDpGain(t));
                case ARMOR_THORNS:
                    return Localization.t("combo.armor_thorns.desc_fmt", (int) Math.round(thornsRatio(t) * 100.0));
                default:
                    break;
            }
        }
        return kind.description();
    }

    /** 例: {@code HP吸収（梅）(18%)} / {@code 緊急回避（松）(14%)} */
    public String labelWithRate(int comboBonusPercent) {
        if (kind == Kind.WEAPON_FOLLOW_UP && effectiveTier() != null) {
            return label();
        }
        return label() + "(" + displayRatePercent(comboBonusPercent) + "%)";
    }

    /**
     * 連続攻撃（{@link Kind#WEAPON_FOLLOW_UP}）の段階別確率内訳テキストを返す（Issue #523）。
     * 期待値は内部資料のため表示しない。
     */
    public static String followUpOddsSummary(EffectTier tier) {
        if (tier == null) {
            return "";
        }
        switch (tier) {
            case UME:
                return Localization.t("combo.weapon_follow_up.odds_ume");
            case TAKE:
                return Localization.t("combo.weapon_follow_up.odds_take");
            case MATSU:
                return Localization.t("combo.weapon_follow_up.odds_matsu");
            case TOKUJOU:
                return Localization.t("combo.weapon_follow_up.odds_tokujou");
            case UN:
                return Localization.t("combo.weapon_follow_up.odds_un");
            case RAN:
                return Localization.t("combo.weapon_follow_up.odds_ran");
            default:
                return "";
        }
    }

    /**
     * 持ち物詳細の効果サブセクション向け表記（Issue #523 段階2）。
     * 連続攻撃は段階別の攻撃回数・確率内訳を併記する（例: {@code 連続攻撃（竹）：2回20%}）。
     * その他の効果は {@link #labelWithRate(int)} を返す。期待値・出自は表示しない。
     */
    public String inventoryDetailLabel(int comboBonusPercent) {
        if (kind == Kind.WEAPON_FOLLOW_UP) {
            EffectTier t = effectiveTier();
            if (t != null) {
                return Localization.t("inv.effect_detail_pair", label(), followUpOddsSummary(t));
            }
        }
        return labelWithRate(comboBonusPercent);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ComboEffect)) {
            return false;
        }
        ComboEffect other = (ComboEffect) o;
        return kind == other.kind && materialRarity == other.materialRarity && tier == other.tier;
    }

    @Override
    public int hashCode() {
        int result = kind != null ? kind.ordinal() + 1 : 0;
        result = 31 * result + materialRarity;
        result = 31 * result + (tier != null ? tier.ordinal() + 1 : 0);
        return result;
    }
}
