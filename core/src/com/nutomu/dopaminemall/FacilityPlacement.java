package com.nutomu.dopaminemall;

/** フロア内に配置された施設1つ分（種類＋部屋の内側範囲＋紐づく部屋ID）。 */
public class FacilityPlacement {
    public final Facility kind;
    /** 部屋の内側範囲（両端を含む）。 */
    public final int x0, y0, x1, y1;
    /** 紐づく閉空間の部屋ID（Floor.roomId）。テスト等で未指定の場合は -1。 */
    public final int roomId;

    public FacilityPlacement(Facility kind, int x0, int y0, int x1, int y1) {
        this(kind, x0, y0, x1, y1, -1);
    }

    public FacilityPlacement(Facility kind, int x0, int y0, int x1, int y1, int roomId) {
        this.kind = kind;
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.roomId = roomId;
    }

    /** 壁と入口を持つ閉空間（部屋ID付き）として配置されているか。 */
    public boolean isEnclosedRoom() {
        return roomId >= 0;
    }
}
