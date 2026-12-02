package com.nutomu.dopaminemall;

/** フロアタイプ（3種類）。ゲームセンター・フードコートはフロアタイプではなく施設（Q15決定）。 */
public enum FloorType {
    TENANT("テナントフロア", "TENANT FLOOR"),
    SUPERMARKET("スーパーフロア", "SUPERMARKET"),
    EVENT("イベントフロア", "EVENT FLOOR");

    /** 日本語名（仕様上の名称）。 */
    public final String japaneseName;
    /** HUD 表示名（デフォルトフォントは ASCII のみのため英字で表示）。 */
    public final String displayName;

    FloorType(String japaneseName, String displayName) {
        this.japaneseName = japaneseName;
        this.displayName = displayName;
    }

    /** 現在の言語での表示名。 */
    public String label() {
        return Localization.isJapanese() ? japaneseName : displayName;
    }
}
