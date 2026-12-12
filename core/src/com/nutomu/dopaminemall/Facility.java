package com.nutomu.dopaminemall;

/**
 * 施設（Q15決定：部屋タイプ）。
 * ゲームセンター・フードコートはフロアタイプではなく施設（2026-12-03決定）。
 * 毎階1〜2施設がランダムで配置される（FloorGenerator.placeFacilities）。
 * 施設の振る舞い（2026-12-03実装）：案内所は入ると階段の方角と距離を教える。
 * トイレの安全地帯（敵が入らない・HP回復）は2026-12-13に廃止し、
 * 施設としての表示だけ残す。
 * フードコート・ゲームセンター・倉庫・警備室の振る舞いはまだない。
 */
public enum Facility {
    INFO_DESK("案内所", "INFO DESK", Floor.Tile.COUNTER),
    TOILET("トイレ", "TOILET", null),
    FOOD_COURT("フードコート", "FOOD COURT", Floor.Tile.TABLE),
    GAME_CENTER("ゲームセンター", "GAME CENTER", Floor.Tile.MACHINE),
    WAREHOUSE("倉庫", "WAREHOUSE", Floor.Tile.SHELF),
    SECURITY_ROOM("警備室", "SECURITY ROOM", Floor.Tile.COUNTER);

    /** 日本語名（仕様上の名称）。 */
    public final String japaneseName;
    /** HUD 表示名（デフォルトフォントは ASCII のみのため英字で表示）。 */
    public final String displayName;
    /** 施設の部屋に置く家具タイル。null のときは家具を置かない（床のみ）。 */
    public final Floor.Tile furnitureTile;

    Facility(String japaneseName, String displayName, Floor.Tile furnitureTile) {
        this.japaneseName = japaneseName;
        this.displayName = displayName;
        this.furnitureTile = furnitureTile;
    }

    /** 現在の言語での表示名。 */
    public String label() {
        return Localization.isJapanese() ? japaneseName : displayName;
    }

    /** 施設の部屋に置く家具の数（目安）。 */
    public int furnitureCount() {
        switch (this) {
            case GAME_CENTER:
                return 6;
            case FOOD_COURT:
                return 4;
            case WAREHOUSE:
                return 4;
            case INFO_DESK:
                return 1;
            case SECURITY_ROOM:
                return 1;
            case TOILET:
            default:
                return 0;
        }
    }
}
