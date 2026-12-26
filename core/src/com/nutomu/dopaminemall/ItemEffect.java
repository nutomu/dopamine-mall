package com.nutomu.dopaminemall;

/**
 * 装備（武器・防具）のインスタンスの付与効果（初期の付与効果・転移効果）の表現（Issue #199）。
 * 後続の魔改造による効果転移（#200）・組み合わせ効果（#201）でそのまま拡張できるよう、
 * Item インスタンス側の List<ItemEffect> で複数保持する不変値オブジェクトとして設計する。
 * GWT(HTML5) ビルド互換の標準 Java 構文のみを使用する。
 */
public final class ItemEffect {

    /** 効果の種別。 */
    public enum Kind {
        /** クリティカル（会心の一撃）：発生率のみR依存、倍率2倍、基礎攻撃力25%下限保証。 */
        CRIT,
        /** 特効：対象カテゴリの敵にダメージ1.5倍。 */
        SLAYER,
        /** 2回攻撃：1回の攻撃アクションで2回ヒット判定を行う。 */
        DOUBLE_ATTACK
    }

    /** クリティカルの基礎発生率（5%）。 */
    public static final double CRIT_BASE_CHANCE = 0.05;
    /** クリティカル発生率のレアリティ係数（R×0.15%）。 */
    public static final double CRIT_PER_RARITY = 0.0015;
    /** クリティカル発生率の上限（25%）。 */
    public static final double CRIT_MAX_CHANCE = 0.25;
    /** クリティカルのダメージ倍率（固定2倍）。 */
    public static final double CRIT_MULTIPLIER = 2.0;
    /** クリティカルの下限保証（基礎攻撃力の25%）。 */
    public static final double CRIT_MIN_BASE_ATK_RATIO = 0.25;
    /** 特効のダメージ倍率（1.5倍）。 */
    public static final double SLAYER_MULTIPLIER = 1.5;
    /** 2回攻撃時の1打あたり攻撃力係数（基礎＋Lvボーナス＋武器ボーナス＋強化＋ドーパミン補正の全体に掛ける。Issue #203）。 */
    public static final double DOUBLE_ATTACK_BASE_SCALE = 0.625;

    public final Kind kind;
    /** SLAYER 時の対象敵カテゴリ。それ以外は null。 */
    public final Enemy.Category targetCategory;
    /** 効果の強さの基準となるレアリティ値 R（0〜100）。 */
    public final int powerRarity;

    private ItemEffect(Kind kind, Enemy.Category targetCategory, int powerRarity) {
        this.kind = kind;
        this.targetCategory = targetCategory;
        this.powerRarity = Math.max(0, Math.min(100, powerRarity));
    }

    /** クリティカル効果を生成する（発生率は R 依存）。 */
    public static ItemEffect crit(int rarity) {
        return new ItemEffect(Kind.CRIT, null, rarity);
    }

    /** 特効効果を生成する（対象カテゴリに対して 1.5 倍）。 */
    public static ItemEffect slayer(Enemy.Category targetCategory) {
        if (targetCategory == null) {
            throw new IllegalArgumentException("targetCategory must not be null");
        }
        return new ItemEffect(Kind.SLAYER, targetCategory, 0);
    }

    /** 2回攻撃効果を生成する。 */
    public static ItemEffect doubleAttack() {
        return new ItemEffect(Kind.DOUBLE_ATTACK, null, 0);
    }

    /** クリティカル発生率（0.0〜0.25）= min(25%, 5% + R×0.15%)。 */
    public static double critChanceFromRarity(int rarity) {
        int clamped = Math.max(0, Math.min(100, rarity));
        return Math.min(CRIT_MAX_CHANCE, CRIT_BASE_CHANCE + clamped * CRIT_PER_RARITY);
    }

    /** この効果が CRIT の場合の発生率（0.0〜0.25）。CRIT 以外は 0。 */
    public double critChance() {
        return kind == Kind.CRIT ? critChanceFromRarity(powerRarity) : 0.0;
    }

    /**
     * クリティカル適用後のダメージを算出する。
     * 防御後ダメージ×2 と 基礎攻撃力の25% の大きい方を下限保証し、高防御相手でも無駄にならないようにする。
     */
    public static int applyCritDamage(int postDefenseDamage, double baseAttack) {
        int doubled = (int) Math.round(postDefenseDamage * CRIT_MULTIPLIER);
        int guaranteedFloor = Math.max(1, (int) Math.round(baseAttack * CRIT_MIN_BASE_ATK_RATIO));
        return Math.max(doubled, guaranteedFloor);
    }

    /** 特効適用後のダメージ（1.5倍、最低1）を算出する。 */
    public static int applySlayerDamage(int damage) {
        return Math.max(1, (int) Math.round(damage * SLAYER_MULTIPLIER));
    }

    /** アイテム詳細 UI 向けの表示ラベル。 */
    public String label() {
        if (kind == Kind.CRIT) {
            return Localization.t("effect.crit", (int) Math.round(critChance() * 100.0));
        }
        if (kind == Kind.SLAYER && targetCategory != null) {
            return Localization.t("effect.slayer", targetCategory.label());
        }
        return Localization.t("effect.double_attack");
    }

    /** 付与効果の簡潔な説明文（現在言語、Issue #492）。 */
    public String description() {
        if (kind == Kind.CRIT) {
            return Localization.t("effect.crit.desc", (int) Math.round(critChance() * 100.0));
        }
        if (kind == Kind.SLAYER && targetCategory != null) {
            return Localization.t("effect.slayer.desc", targetCategory.label());
        }
        return Localization.t("effect.double_attack.desc");
    }

    /** GameStateSerializer 向けのコンパクトな識別トークン。 */
    public String serializeToken() {
        if (kind == Kind.CRIT) {
            return "CRIT:" + powerRarity;
        }
        if (kind == Kind.SLAYER && targetCategory != null) {
            return "SLAYER:" + targetCategory.name();
        }
        return kind.name();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ItemEffect)) return false;
        ItemEffect other = (ItemEffect) o;
        return kind == other.kind
                && targetCategory == other.targetCategory
                && powerRarity == other.powerRarity;
    }

    @Override
    public int hashCode() {
        int h = kind.hashCode();
        h = 31 * h + (targetCategory != null ? targetCategory.hashCode() : 0);
        h = 31 * h + powerRarity;
        return h;
    }
}
