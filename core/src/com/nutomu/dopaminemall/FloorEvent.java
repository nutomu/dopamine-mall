package com.nutomu.dopaminemall;

/**
 * フロアごとの特別なイベント（Issue #152 / #266）。
 * {@link Floor} に1つだけ持たせることで、既存の {@link FloorType} や
 * 施設配置と競合せずに拡張できる基盤とする。
 */
public enum FloorEvent {
    /** 通常フロア（イベントなし）。 */
    NONE("通常", "NORMAL", 1.0, 1.0, 1.0),
    /**
     * タイムセール：アイテムが多く出現し、敵も興奮して出現数・強モブ率が増える。
     * 数値係数は暫定（バランスを壊さない控えめな設定）。
     */
    SALE("タイムセール", "TIME SALE", 1.5, 1.25, 2.0),
    /**
     * 停電フロア（Issue #266）：主人公がスマホで照らしている前提の描画側暗転マスクのみを適用する。
     * 敵AI・索敵範囲・出現数・ミニマップ表示は通常どおり。
     */
    BLACKOUT("停電", "BLACKOUT", 1.0, 1.0, 1.0);

    /**
     * 停電フロアの明るい範囲（主人公中心 3x3＝周囲9マス目安、調整可能。Issue #266）。
     */
    public static final float BLACKOUT_BRIGHT_RADIUS_TILES = 1.65f;
    /**
     * 停電フロアの円形グラデーション外縁半径（タイル単位、調整可能。Issue #266）。
     */
    public static final float BLACKOUT_GRADIENT_OUTER_TILES = 3.6f;
    /**
     * 停電フロアの暗転最大アルファ（0..1、調整可能。暗い範囲でも敵・罠・アイテムが半分ほど見える強さ）。
     */
    public static final float BLACKOUT_MAX_DARKNESS = 0.62f;

    /** 日本語表示名。 */
    public final String japaneseName;
    /** 英語表示名。 */
    public final String displayName;
    /** アイテム出現数の倍率。 */
    public final double itemCountMultiplier;
    /** 通常敵出現数の倍率。 */
    public final double enemyCountMultiplier;
    /** 強モブ（興奮した敵）出現率の倍率。 */
    public final double strongMobChanceMultiplier;

    FloorEvent(String japaneseName, String displayName,
               double itemCountMultiplier, double enemyCountMultiplier,
               double strongMobChanceMultiplier) {
        this.japaneseName = japaneseName;
        this.displayName = displayName;
        this.itemCountMultiplier = itemCountMultiplier;
        this.enemyCountMultiplier = enemyCountMultiplier;
        this.strongMobChanceMultiplier = strongMobChanceMultiplier;
    }

    /** 現在の言語での表示名。 */
    public String label() {
        return Localization.isJapanese() ? japaneseName : displayName;
    }

    /**
     * 停電フロアの暗転マスクアルファを距離（タイル単位）から計算する（OpenGL非依存・GWT互換）。
     * 内側半径以下は 0（完全明）、外側半径以上は {@code maxDarkness}、その間は滑らかに補間する。
     */
    public static float computeBlackoutAlpha(float distTiles, float innerRadiusTiles,
                                             float outerRadiusTiles, float maxDarkness) {
        float clampedMax = Math.max(0f, Math.min(1f, maxDarkness));
        if (distTiles <= innerRadiusTiles) {
            return 0f;
        }
        if (outerRadiusTiles <= innerRadiusTiles || distTiles >= outerRadiusTiles) {
            return clampedMax;
        }
        float t = (distTiles - innerRadiusTiles) / (outerRadiusTiles - innerRadiusTiles);
        float smooth = t * t * (3f - 2f * t);
        return smooth * clampedMax;
    }
}
