package com.nutomu.dopaminemall;

/**
 * 壁と入口（ドア）を持つ閉空間（部屋）の定義（Issue #447）。
 * 施設・テナント店種・ボス部屋のメタデータを roomId と一体で保持する。
 */
public class RoomInfo {
    /** Floor.roomId に対応する部屋ID。 */
    public final int roomId;
    /** 部屋の外形矩形（壁を含む、両端を含む）。内側は (x0+1..x1-1, y0+1..y1-1)。 */
    public final int x0, y0, x1, y1;
    /** 入口（ドア）の数。1以上であれば入口のある閉空間として扱う。 */
    public final int doorCount;
    /** ボス部屋かどうか。 */
    public final boolean bossRoom;
    /** 施設部屋として割り当てられている場合の施設種別（テナント店種と排他）。 */
    public Facility facility;
    /** テナント店舗として割り当てられている場合の店種（施設と排他）。 */
    public TenantShopType shopType;

    public RoomInfo(int roomId, int x0, int y0, int x1, int y1, int doorCount, boolean bossRoom) {
        this.roomId = roomId;
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.doorCount = doorCount;
        this.bossRoom = bossRoom;
    }

    /** 入口（ドア）を持つ閉空間かどうか。 */
    public boolean hasEntrance() {
        return doorCount > 0;
    }

    /** 部屋の内側（壁を除く歩行可能候補領域）に含まれるか。 */
    public boolean containsInterior(int x, int y) {
        return x > x0 && x < x1 && y > y0 && y < y1;
    }

    /**
     * 入室時の中央バナーに表示するタイトルを返す。
     * 入口がない空間・ボス部屋・種別未設定の部屋では null を返す。
     */
    public String bannerTitle() {
        if (!hasEntrance() || bossRoom) {
            return null;
        }
        if (facility != null) {
            return facility.label();
        }
        if (shopType != null) {
            return shopType.label();
        }
        return null;
    }
}
