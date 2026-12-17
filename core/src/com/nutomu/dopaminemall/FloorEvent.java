package com.nutomu.dopaminemall;

/**
 * フロアごとの特別なイベント（Issue #152 / Q33決定）。
 * {@link Floor} に1つだけ持たせることで、既存の {@link FloorType} や
 * 施設配置と競合せずに拡張できる基盤とする。
 * 初期実装は {@link #SALE}（タイムセール）のみ。
 * マスコットパレード・停電等は後続 Issue で追加予定。
 */
public enum FloorEvent {
    /** 通常フロア（イベントなし）。 */
    NONE("通常", "NORMAL", 1.0, 1.0, 1.0),
    /**
     * タイムセール：アイテムが多く出現し、敵も興奮して出現数・強モブ率が増える。
     * 数値係数は暫定（バランスを壊さない控えめな設定）。
     */
    SALE("タイムセール", "TIME SALE", 1.5, 1.25, 2.0);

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
}
