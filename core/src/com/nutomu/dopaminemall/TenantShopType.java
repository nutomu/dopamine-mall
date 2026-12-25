package com.nutomu.dopaminemall;

/**
 * テナント区画に割り当てる店種（Issue #447 第1段階）。
 * 既存アセットで暫定差別化しやすい少数4種から開始する。
 * 日本語名は既存プリベイクフォント（tools/chars.txt）収録文字のみ使用する。
 */
public enum TenantShopType {
    BOUTIQUE("ブティック", "BOUTIQUE", Floor.Tile.SHELF, Floor.Tile.COUNTER),
    GENERAL_STORE("雑貨屋", "GENERAL STORE", Floor.Tile.SHELF, null),
    CAFE("カフェ", "CAFE", Floor.Tile.TABLE, Floor.Tile.SEAT),
    BOOKSTORE("書店", "BOOKSTORE", Floor.Tile.SHELF, Floor.Tile.TABLE);

    /** 日本語表示名。 */
    public final String japaneseName;
    /** 英語表示名。 */
    public final String displayName;
    /** 主に配置する家具タイル。 */
    public final Floor.Tile primaryFurniture;
    /** 補助的に配置する家具タイル（不要なら null）。 */
    public final Floor.Tile secondaryFurniture;

    TenantShopType(String japaneseName, String displayName,
                   Floor.Tile primaryFurniture, Floor.Tile secondaryFurniture) {
        this.japaneseName = japaneseName;
        this.displayName = displayName;
        this.primaryFurniture = primaryFurniture;
        this.secondaryFurniture = secondaryFurniture;
    }

    /** 現在の言語での表示名。 */
    public String label() {
        return Localization.isJapanese() ? japaneseName : displayName;
    }
}
