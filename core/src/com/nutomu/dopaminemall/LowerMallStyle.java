package com.nutomu.dopaminemall;

/**
 * 下層（1〜50F）を「明るい現代のショッピングモール」として表現するための
 * 場所カテゴリ判定・床/壁マテリアル選択・店構えデカール・小物配置ルール（Issue #454 第1段階）。
 *
 * <p>中層（51F〜）以降は既存ルールへフォールバックし、下層の現代モール感と中層以降の
 * 歪み・暗さの対比を明確に保つ。描画ループ内のGC負荷を避けるため、色調配列はすべて
 * 静的定数を返す（GWT互換）。</p>
 */
public final class LowerMallStyle {
    /** 下層（現代のショッピングモール）の上限階。 */
    public static final int LOWER_MAX_FLOOR = 50;

    /** 下層フロアにおける場所カテゴリ。 */
    public enum FloorZone {
        CORRIDOR,
        SHOP_BOUTIQUE,
        SHOP_GENERAL_STORE,
        SHOP_CAFE,
        SHOP_BOOKSTORE,
        SUPERMARKET,
        FOOD_COURT,
        GAME_CENTER,
        EVENT_PLAZA,
        FUNCTIONAL
    }

    /** 既存床テクスチャ（tiles.atlas 内）の種別。 */
    public enum FloorTextureKind {
        MALL,
        WOOD,
        CARPET,
        FUNCTIONAL,
        SUPERMARKET
    }

    /** 壁の役割カテゴリ（下層の壁色調分けに使用）。 */
    public enum WallZone {
        CORRIDOR_OUTER,
        SHOP_FACADE,
        FUNCTIONAL_WALL,
        DEFAULT_WALL
    }

    // --- 下層（1〜50F）の床色調（明るく清潔感のある現代モール基準） ---
    private static final float[] TINT_FLOOR_CORRIDOR = {1.00f, 0.99f, 0.96f};
    private static final float[] TINT_FLOOR_BOUTIQUE = {1.00f, 0.95f, 0.92f};
    private static final float[] TINT_FLOOR_GENERAL_STORE = {1.00f, 0.98f, 0.91f};
    private static final float[] TINT_FLOOR_CAFE = {0.94f, 0.89f, 0.82f};
    private static final float[] TINT_FLOOR_BOOKSTORE = {0.92f, 0.94f, 0.99f};
    private static final float[] TINT_FLOOR_SUPERMARKET = {0.95f, 1.00f, 0.95f};
    private static final float[] TINT_FLOOR_FOOD_COURT = {1.00f, 0.96f, 0.89f};
    private static final float[] TINT_FLOOR_GAME_CENTER = {0.91f, 0.91f, 1.00f};
    private static final float[] TINT_FLOOR_EVENT_PLAZA = {0.94f, 0.96f, 1.00f};
    private static final float[] TINT_FLOOR_FUNCTIONAL = {0.89f, 0.92f, 0.95f};

    // --- 中層以降（51F〜）の従来床色調 ---
    private static final float[] TINT_LEGACY_SUPERMARKET = {0.9f, 1.0f, 0.9f};
    private static final float[] TINT_LEGACY_EVENT = {0.9f, 0.95f, 1.0f};
    private static final float[] TINT_LEGACY_DEFAULT = {1.0f, 1.0f, 1.0f};

    // --- 下層（1〜50F）の壁色調（中層以降の寒色暗め壁と対比） ---
    private static final float[] TINT_WALL_SHOP_FACADE = {0.98f, 0.95f, 0.89f};
    private static final float[] TINT_WALL_CORRIDOR_OUTER = {0.95f, 0.96f, 0.99f};
    private static final float[] TINT_WALL_FUNCTIONAL = {0.86f, 0.90f, 0.94f};
    private static final float[] TINT_WALL_LOWER_DEFAULT = {0.92f, 0.93f, 0.96f};
    private static final float[] TINT_WALL_UPPER_DEFAULT = {0.84f, 0.85f, 0.92f};

    // --- 下層小物候補テーブル（場所の意味に合わせて選定） ---
    private static final Sprites.Prop[] PROPS_CORRIDOR = {
        Sprites.Prop.PLANT, Sprites.Prop.BENCH, Sprites.Prop.TRASH,
        Sprites.Prop.SIGN, Sprites.Prop.VENDING
    };
    private static final Sprites.Prop[] PROPS_SHOP = {
        Sprites.Prop.PLANT, Sprites.Prop.SIGN
    };
    private static final Sprites.Prop[] PROPS_FOOD_COURT = {
        Sprites.Prop.TRASH, Sprites.Prop.VENDING, Sprites.Prop.PLANT
    };
    private static final Sprites.Prop[] PROPS_FUNCTIONAL = {
        Sprites.Prop.TRASH, Sprites.Prop.SIGN
    };
    private static final Sprites.Prop[] PROPS_PLAZA_OR_SUPER = {
        Sprites.Prop.PLANT, Sprites.Prop.SIGN, Sprites.Prop.TRASH, Sprites.Prop.VENDING
    };

    private LowerMallStyle() {
    }

    /** 下層（1〜50F）かどうか。 */
    public static boolean isLowerTier(int floorNumber) {
        return floorNumber <= LOWER_MAX_FLOOR;
    }

    /** 指定タイルの場所カテゴリを返す。 */
    public static FloorZone resolveFloorZone(Floor floor, int x, int y) {
        if (floor == null || !floor.inBounds(x, y)) {
            return FloorZone.CORRIDOR;
        }
        RoomInfo room = floor.roomInfoAt(x, y);
        if (room != null) {
            if (room.facility != null) {
                return zoneForFacility(room.facility);
            }
            if (room.shopType != null) {
                return zoneForShop(room.shopType);
            }
        }
        // RoomInfo 未付与の施設配置（レガシーテスト等）へのフォールバック
        for (int i = 0; i < floor.facilities.size(); i++) {
            FacilityPlacement fp = floor.facilities.get(i);
            if (x >= fp.x0 && x <= fp.x1 && y >= fp.y0 && y <= fp.y1) {
                return zoneForFacility(fp.kind);
            }
        }
        if (floor.type == FloorType.SUPERMARKET) {
            return FloorZone.SUPERMARKET;
        }
        if (floor.type == FloorType.EVENT) {
            return FloorZone.EVENT_PLAZA;
        }
        return FloorZone.CORRIDOR;
    }

    private static FloorZone zoneForFacility(Facility facility) {
        switch (facility) {
            case FOOD_COURT:
                return FloorZone.FOOD_COURT;
            case GAME_CENTER:
                return FloorZone.GAME_CENTER;
            case TOILET:
            case WAREHOUSE:
            case SECURITY_ROOM:
            case INFO_DESK:
            default:
                return FloorZone.FUNCTIONAL;
        }
    }

    private static FloorZone zoneForShop(TenantShopType shopType) {
        switch (shopType) {
            case BOUTIQUE:
                return FloorZone.SHOP_BOUTIQUE;
            case GENERAL_STORE:
                return FloorZone.SHOP_GENERAL_STORE;
            case CAFE:
                return FloorZone.SHOP_CAFE;
            case BOOKSTORE:
                return FloorZone.SHOP_BOOKSTORE;
            default:
                return FloorZone.CORRIDOR;
        }
    }

    /** 指定タイルで使う床テクスチャ種別を返す。 */
    public static FloorTextureKind floorTextureKind(Floor floor, int floorNumber, int x, int y) {
        if (floor == null) {
            return FloorTextureKind.MALL;
        }
        if (!isLowerTier(floorNumber)) {
            switch (floor.type) {
                case SUPERMARKET:
                    return FloorTextureKind.WOOD;
                case EVENT:
                    return FloorTextureKind.CARPET;
                case TENANT:
                default:
                    return FloorTextureKind.MALL;
            }
        }
        switch (resolveFloorZone(floor, x, y)) {
            case SHOP_GENERAL_STORE:
            case SHOP_CAFE:
            case FOOD_COURT:
                return FloorTextureKind.WOOD;
            case SHOP_BOUTIQUE:
            case SHOP_BOOKSTORE:
            case GAME_CENTER:
            case EVENT_PLAZA:
                return FloorTextureKind.CARPET;
            case SUPERMARKET:
                return FloorTextureKind.SUPERMARKET;
            case FUNCTIONAL:
                return FloorTextureKind.FUNCTIONAL;
            case CORRIDOR:
            default:
                return FloorTextureKind.MALL;
        }
    }

    /** 指定タイルの床色調（RGB 3要素、静的配列）を返す。 */
    public static float[] floorTint(Floor floor, int floorNumber, int x, int y) {
        if (floor == null) {
            return TINT_LEGACY_DEFAULT;
        }
        if (!isLowerTier(floorNumber)) {
            switch (floor.type) {
                case SUPERMARKET:
                    return TINT_LEGACY_SUPERMARKET;
                case EVENT:
                    return TINT_LEGACY_EVENT;
                case TENANT:
                default:
                    return TINT_LEGACY_DEFAULT;
            }
        }
        switch (resolveFloorZone(floor, x, y)) {
            case SHOP_BOUTIQUE:
                return TINT_FLOOR_BOUTIQUE;
            case SHOP_GENERAL_STORE:
                return TINT_FLOOR_GENERAL_STORE;
            case SHOP_CAFE:
                return TINT_FLOOR_CAFE;
            case SHOP_BOOKSTORE:
                return TINT_FLOOR_BOOKSTORE;
            case SUPERMARKET:
                return TINT_FLOOR_SUPERMARKET;
            case FOOD_COURT:
                return TINT_FLOOR_FOOD_COURT;
            case GAME_CENTER:
                return TINT_FLOOR_GAME_CENTER;
            case EVENT_PLAZA:
                return TINT_FLOOR_EVENT_PLAZA;
            case FUNCTIONAL:
                return TINT_FLOOR_FUNCTIONAL;
            case CORRIDOR:
            default:
                return TINT_FLOOR_CORRIDOR;
        }
    }

    /**
     * テナント店舗の通路側外壁（南壁・店構え面）に属する {@link RoomInfo} を返す。
     * 該当しなければ {@code null}。
     */
    public static RoomInfo shopFacadeRoomAt(Floor floor, int x, int y) {
        if (floor == null || !floor.inBounds(x, y) || floor.tiles[x][y] != Floor.Tile.WALL) {
            return null;
        }
        if (x <= 0 || x >= floor.w - 1 || y <= 0 || y >= floor.h - 1) {
            return null;
        }
        // 南側が通路（roomId < 0 かつ壁でない）であること
        int southY = y + 1;
        if (floor.tiles[x][southY] == Floor.Tile.WALL || floor.roomId[x][southY] >= 0) {
            return null;
        }
        for (int i = 0; i < floor.rooms.size(); i++) {
            RoomInfo room = floor.rooms.get(i);
            if (!room.hasEntrance() || room.bossRoom || room.shopType == null) {
                continue;
            }
            if (y == room.y1 && x > room.x0 && x < room.x1) {
                return room;
            }
        }
        return null;
    }

    /** テナント店舗の通路側店構え壁かどうか。 */
    public static boolean isShopFacadeWall(Floor floor, int x, int y) {
        return shopFacadeRoomAt(floor, x, y) != null;
    }

    /** 店種別看板デカール（ブティック・雑貨屋・カフェ・書店）かどうか（Issue #477）。 */
    public static boolean isShopSignDecal(int decalKind) {
        return decalKind == MallScreen.DECAL_SIGN_BOUTIQUE
                || decalKind == MallScreen.DECAL_SIGN_GENERAL
                || decalKind == MallScreen.DECAL_SIGN_CAFE
                || decalKind == MallScreen.DECAL_SIGN_BOOKSTORE;
    }

    /** 店種に対応する店舗看板デカール種別を返す（Issue #477）。 */
    public static int shopSignDecalKind(TenantShopType shopType) {
        if (shopType == null) {
            return MallScreen.DECAL_SIGN_GENERAL;
        }
        switch (shopType) {
            case BOUTIQUE:
                return MallScreen.DECAL_SIGN_BOUTIQUE;
            case CAFE:
                return MallScreen.DECAL_SIGN_CAFE;
            case BOOKSTORE:
                return MallScreen.DECAL_SIGN_BOOKSTORE;
            case GENERAL_STORE:
            default:
                return MallScreen.DECAL_SIGN_GENERAL;
        }
    }

    /**
     * 店舗看板以外の店構え壁デカール（ショーウィンドウ・ポスター）を決定的に返す（Issue #477）。
     * 4店種共通で看板は入口付近の1枚に限定するため、それ以外の店構え壁には看板を返さない。
     */
    public static int shopFacadeNonSignDecalKind(RoomInfo shopRoom, int x) {
        int offset = Math.abs(x - shopRoom.x0) & 1;
        switch (shopRoom.shopType) {
            case BOUTIQUE:
                // 店種専用ポスター（Issue #454）。
                return offset == 0 ? MallScreen.DECAL_WINDOW_BOUTIQUE
                        : MallScreen.DECAL_POSTER_BOUTIQUE;
            case CAFE:
                return offset == 0 ? MallScreen.DECAL_WINDOW_CAFE
                        : MallScreen.DECAL_POSTER_CAFE;
            case BOOKSTORE:
                return offset == 0 ? MallScreen.DECAL_POSTER_BOOKSTORE
                        : MallScreen.DECAL_WINDOW_BOOKSTORE;
            case GENERAL_STORE:
            default:
                return MallScreen.DECAL_POSTER_GENERAL;
        }
    }

    /**
     * テナント店舗の店構え壁（南外壁）に貼る壁デカール種別を決定的に返す。
     * 入口ドアのすぐ隣には店種別看板を優先し、それ以外はショーウィンドウ・ポスターを組み合わせる（Issue #477）。
     */
    public static int shopFacadeDecalKind(Floor floor, RoomInfo shopRoom, int x, int y) {
        return shopFacadeDecalKind(floor, shopRoom, x, y, true);
    }

    /**
     * テナント店舗の店構え壁（南外壁）に貼る壁デカール種別を決定的に返す（Issue #477）。
     * {@code allowSign} が {@code false} のときは入口脇でも看板を返さず、ショーウィンドウ／ポスターを返す。
     */
    public static int shopFacadeDecalKind(Floor floor, RoomInfo shopRoom, int x, int y, boolean allowSign) {
        boolean nearDoor = (x > 0 && floor.doors[x - 1][y])
                || (x < floor.w - 1 && floor.doors[x + 1][y]);
        if (allowSign && nearDoor) {
            return shopSignDecalKind(shopRoom.shopType);
        }
        return shopFacadeNonSignDecalKind(shopRoom, x);
    }

    /** 壁タイルの役割カテゴリを判定する。 */
    public static WallZone resolveWallZone(Floor floor, int x, int y) {
        if (floor == null || !floor.inBounds(x, y)) {
            return WallZone.DEFAULT_WALL;
        }
        if (isShopFacadeWall(floor, x, y)) {
            return WallZone.SHOP_FACADE;
        }
        RoomInfo room = floor.roomInfoAt(x, y);
        if (room != null && room.facility != null && zoneForFacility(room.facility) == FloorZone.FUNCTIONAL) {
            return WallZone.FUNCTIONAL_WALL;
        }
        if (y + 1 < floor.h && floor.roomId[x][y + 1] < 0) {
            return WallZone.CORRIDOR_OUTER;
        }
        return WallZone.DEFAULT_WALL;
    }

    /** 壁タイルの色調（RGB 3要素、静的配列）を返す。 */
    public static float[] wallTint(Floor floor, int floorNumber, int x, int y) {
        if (!isLowerTier(floorNumber)) {
            return TINT_WALL_UPPER_DEFAULT;
        }
        switch (resolveWallZone(floor, x, y)) {
            case SHOP_FACADE:
                return TINT_WALL_SHOP_FACADE;
            case CORRIDOR_OUTER:
                return TINT_WALL_CORRIDOR_OUTER;
            case FUNCTIONAL_WALL:
                return TINT_WALL_FUNCTIONAL;
            case DEFAULT_WALL:
            default:
                return TINT_WALL_LOWER_DEFAULT;
        }
    }

    /**
     * {@link Floor.Tile#SHELF} タイルに本棚（{@code bookshelf}）を使うべきかどうか。
     * 書店（{@link TenantShopType#BOOKSTORE}）では本棚、ブティック・雑貨屋・スーパー・施設では
     * 商品棚（{@code shelf}）を使い分け、同じ棚の繰り返し感を抑える。
     */
    public static boolean usesBookshelfForShelfTile(Floor floor, int x, int y) {
        if (floor == null || !floor.inBounds(x, y)) {
            return false;
        }
        RoomInfo room = floor.roomInfoAt(x, y);
        if (room != null) {
            if (room.shopType != null) {
                return room.shopType == TenantShopType.BOOKSTORE;
            }
            if (room.facility != null) {
                return false;
            }
        }
        return floor.type == FloorType.TENANT;
    }

    /**
     * 下層の装飾小物を配置するのに自然な床タイルか判定する。
     * ドア上・ドア隣接タイルは入口視認性と動線確保のため常に除外し、
     * {@code requireWallAdjacent} が真のときは通路中央への孤立配置を避けて壁際に寄せる。
     */
    public static boolean isSuitableLowerPropTile(Floor floor, int x, int y, boolean requireWallAdjacent) {
        if (floor == null || !floor.inBounds(x, y)
                || floor.tiles[x][y] != Floor.Tile.FLOOR
                || floor.isBlockedByObject(x, y)) {
            return false;
        }
        if (floor.doors[x][y] || isAdjacentToDoor(floor, x, y)) {
            return false;
        }
        if (requireWallAdjacent && floor.roomId[x][y] < 0) {
            return isAdjacentToWall(floor, x, y);
        }
        return true;
    }

    /** 下層の場所カテゴリに応じた装飾小物種別を決定的に返す。 */
    public static Sprites.Prop chooseLowerPropKind(Floor floor, int x, int y, int roll) {
        Sprites.Prop[] pool;
        switch (resolveFloorZone(floor, x, y)) {
            case SHOP_BOUTIQUE:
            case SHOP_GENERAL_STORE:
            case SHOP_CAFE:
            case SHOP_BOOKSTORE:
                pool = PROPS_SHOP;
                break;
            case FOOD_COURT:
                pool = PROPS_FOOD_COURT;
                break;
            case FUNCTIONAL:
                pool = PROPS_FUNCTIONAL;
                break;
            case SUPERMARKET:
            case EVENT_PLAZA:
            case GAME_CENTER:
                pool = PROPS_PLAZA_OR_SUPER;
                break;
            case CORRIDOR:
            default:
                pool = PROPS_CORRIDOR;
                break;
        }
        int idx = ((roll % pool.length) + pool.length) % pool.length;
        return pool[idx];
    }

    private static boolean isAdjacentToDoor(Floor floor, int x, int y) {
        return (x > 0 && floor.doors[x - 1][y])
                || (x < floor.w - 1 && floor.doors[x + 1][y])
                || (y > 0 && floor.doors[x][y - 1])
                || (y < floor.h - 1 && floor.doors[x][y + 1]);
    }

    private static boolean isAdjacentToWall(Floor floor, int x, int y) {
        return (x > 0 && floor.tiles[x - 1][y] == Floor.Tile.WALL)
                || (x < floor.w - 1 && floor.tiles[x + 1][y] == Floor.Tile.WALL)
                || (y > 0 && floor.tiles[x][y - 1] == Floor.Tile.WALL)
                || (y < floor.h - 1 && floor.tiles[x][y + 1] == Floor.Tile.WALL);
    }
}
