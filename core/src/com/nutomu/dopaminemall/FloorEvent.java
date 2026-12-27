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
     * 停電フロア（Issue #266 / #545）：主人公がスマホで照らしている前提の描画側暗転マスクと、
     * ミニマップ表示範囲の周辺制限のみを適用する。敵AI・索敵範囲・出現数は通常どおり。
     */
    BLACKOUT("停電", "BLACKOUT", 1.0, 1.0, 1.0);

    /**
     * 停電フロアの明るい範囲（主人公中心＋上下左右1マスの目安、斜め隣接から減衰開始。Issue #266 / #509）。
     */
    public static final float BLACKOUT_BRIGHT_RADIUS_TILES = 1.0f;
    /**
     * 停電フロアの円形グラデーション外縁半径（タイル単位。Issue #266 / #509）。
     */
    public static final float BLACKOUT_GRADIENT_OUTER_TILES = 2.4f;
    /**
     * 停電フロアの暗転最大アルファ（0..1。ほぼ真っ黒にしつつ強い色や近接輪郭をわずかに残す。Issue #266 / #509 / #545）。
     */
    public static final float BLACKOUT_MAX_DARKNESS = 0.95f;
    /**
     * 停電フロアのミニマップ可視半径（主人公中心のチェビシェフ距離・タイル単位。Issue #545）。
     */
    public static final int BLACKOUT_MINIMAP_RADIUS_TILES = 3;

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

    /**
     * 指定タイルが停電時のミニマップ可視半径内（主人公中心）に含まれるかを返す（OpenGL非依存・GWT互換）。
     */
    public static boolean isWithinBlackoutMinimapRadius(int playerX, int playerY, int x, int y) {
        return Math.abs(x - playerX) <= BLACKOUT_MINIMAP_RADIUS_TILES
                && Math.abs(y - playerY) <= BLACKOUT_MINIMAP_RADIUS_TILES;
    }

    /**
     * 矩形占有タイル {@code (x, y) .. (x + tileW - 1, y + tileH - 1)} のいずれかが
     * 停電時のミニマップ可視半径内（主人公中心）に含まれるかを返す（OpenGL非依存・GWT互換、Issue #553）。
     */
    public static boolean isAnyTileWithinBlackoutMinimapRadius(
            int playerX, int playerY, int x, int y, int tileW, int tileH) {
        int w = Math.max(1, tileW);
        int h = Math.max(1, tileH);
        int x1 = x + w - 1;
        int y1 = y + h - 1;
        int minX = playerX - BLACKOUT_MINIMAP_RADIUS_TILES;
        int maxX = playerX + BLACKOUT_MINIMAP_RADIUS_TILES;
        int minY = playerY - BLACKOUT_MINIMAP_RADIUS_TILES;
        int maxY = playerY + BLACKOUT_MINIMAP_RADIUS_TILES;
        return x1 >= minX && x <= maxX && y1 >= minY && y <= maxY;
    }
}
