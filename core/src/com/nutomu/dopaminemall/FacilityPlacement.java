package com.nutomu.dopaminemall;

/** フロア内に配置された施設1つ分（種類＋部屋の範囲）。 */
public class FacilityPlacement {
    public final Facility kind;
    /** 部屋の範囲（両端を含む）。 */
    public final int x0, y0, x1, y1;

    public FacilityPlacement(Facility kind, int x0, int y0, int x1, int y1) {
        this.kind = kind;
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
    }
}
