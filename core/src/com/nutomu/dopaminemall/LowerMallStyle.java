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
        Sprites.Prop.PLANT
    };
    private static final Sprites.Prop[] PROPS_FOOD_COURT = {
        Sprites.Prop.TRASH, Sprites.Prop.VENDING, Sprites.Prop.PLANT
    };
    private static final Sprites.Prop[] PROPS_FUNCTIONAL = {
        Sprites.Prop.TRASH
    };
    private static final Sprites.Prop[] PROPS_EVENT_PLAZA = {
        Sprites.Prop.PLANT, Sprites.Prop.SIGN, Sprites.Prop.TRASH, Sprites.Prop.VENDING
    };
    private static final Sprites.Prop[] PROPS_SUPER_OR_ARCADE = {
        Sprites.Prop.PLANT, Sprites.Prop.TRASH, Sprites.Prop.VENDING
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

    private static final int[] SIDE_WALL_DX = {-1, 1, 0};
    private static final int[] SIDE_WALL_DY = {0, 0, -1};

    /** 指定タイルで使う床テクスチャ種別を返す。 */
    public static FloorTextureKind floorTextureKind(Floor floor, int floorNumber, int x, int y) {
        if (floor == null) {
            return FloorTextureKind.MALL;
        }
        FloorZone zone = isLowerTier(floorNumber) ? resolveFloorZone(floor, x, y) : null;
        return floorTextureKind(floor, floorNumber, zone);
    }

    /** 解決済み {@link FloorZone} を使って床テクスチャ種別を返す（ホットパス用）。 */
    public static FloorTextureKind floorTextureKind(Floor floor, int floorNumber, FloorZone zone) {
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
        FloorZone resolved = (zone != null) ? zone : FloorZone.CORRIDOR;
        switch (resolved) {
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
        FloorZone zone = isLowerTier(floorNumber) ? resolveFloorZone(floor, x, y) : null;
        return floorTint(floor, floorNumber, zone);
    }

    /** 解決済み {@link FloorZone} を使って床色調（RGB 3要素、静的配列）を返す（ホットパス用）。 */
    public static float[] floorTint(Floor floor, int floorNumber, FloorZone zone) {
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
        FloorZone resolved = (zone != null) ? zone : FloorZone.CORRIDOR;
        switch (resolved) {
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

    /** ポスター系デカール（汎用ポスター＋店種専用ポスター）かどうか（Issue #815）。 */
    public static boolean isPosterDecal(int decalKind) {
        return decalKind == MallScreen.DECAL_POSTER
                || decalKind == MallScreen.DECAL_POSTER_BOUTIQUE
                || decalKind == MallScreen.DECAL_POSTER_GENERAL
                || decalKind == MallScreen.DECAL_POSTER_CAFE
                || decalKind == MallScreen.DECAL_POSTER_BOOKSTORE;
    }

    /** ポスター系および汎用看板の縮小対象デカールかどうか（Issue #815）。 */
    public static boolean isPosterOrGenericSignDecal(int decalKind) {
        return isPosterDecal(decalKind) || decalKind == MallScreen.DECAL_SIGN;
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
        return wallTint(floorNumber, resolveWallZone(floor, x, y));
    }

    /** 壁上面（基礎部分）の色調（RGB 3要素、静的配列）を返す。
     * Issue #705: フロア内で壁上面の素材・色調を統一するため、店種や区画によらず共通値を返す。 */
    public static float[] wallTopTint(int floorNumber) {
        return isLowerTier(floorNumber) ? TINT_WALL_LOWER_DEFAULT : TINT_WALL_UPPER_DEFAULT;
    }

    /** 壁ゾーンから壁タイルの色調（RGB 3要素、静的配列）を返す（キャッシュ利用向け）。 */
    public static float[] wallTint(int floorNumber, WallZone zone) {
        if (!isLowerTier(floorNumber)) {
            return TINT_WALL_UPPER_DEFAULT;
        }
        if (zone == null) {
            return TINT_WALL_LOWER_DEFAULT;
        }
        switch (zone) {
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
     * スーパーの縦島（南北に伸びる棚島）の棚タイルか判定する（Issue #920）。
     * 縦連続長が横連続長より長く3マス以上なら縦島として、上から見下ろした
     * 縦島用棚（上面＋側面の商品）で描画する。横島・テナント棚は従来どおり。
     */
    public static boolean isVerticalSupermarketShelf(Floor floor, int x, int y) {
        if (floor == null || floor.type != FloorType.SUPERMARKET
                || !floor.inBounds(x, y) || floor.tiles[x][y] != Floor.Tile.SHELF) {
            return false;
        }
        int vert = 1;
        for (int ty = y - 1; ty >= 0 && floor.tiles[x][ty] == Floor.Tile.SHELF; ty--) vert++;
        for (int ty = y + 1; ty < floor.h && floor.tiles[x][ty] == Floor.Tile.SHELF; ty++) vert++;
        int horiz = 1;
        for (int tx = x - 1; tx >= 0 && floor.tiles[tx][y] == Floor.Tile.SHELF; tx--) horiz++;
        for (int tx = x + 1; tx < floor.w && floor.tiles[tx][y] == Floor.Tile.SHELF; tx++) horiz++;
        return vert >= 3 && vert > horiz;
    }

    /**
     * スーパーフロアの横島・壁沿いの棚タイルか判定する（Issue #848）。
     * 縦島は {@link #isVerticalSupermarketShelf} の見下ろし棚、それ以外の
     * スーパーの棚はハナ作スーパー専用棚で描き、共有 {@code shelf}
     * （テナント・中層以降）は上書きしない。
     */
    public static boolean isSupermarketShelf(Floor floor, int x, int y) {
        return floor != null && floor.type == FloorType.SUPERMARKET
                && floor.inBounds(x, y) && floor.tiles[x][y] == Floor.Tile.SHELF
                && !isVerticalSupermarketShelf(floor, x, y);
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
            case EVENT_PLAZA:
                pool = PROPS_EVENT_PLAZA;
                break;
            case SUPERMARKET:
            case GAME_CENTER:
                pool = PROPS_SUPER_OR_ARCADE;
                break;
            case CORRIDOR:
            default:
                pool = PROPS_CORRIDOR;
                break;
        }
        int idx = ((roll % pool.length) + pool.length) % pool.length;
        return pool[idx];
    }

    /** 中層以降のランダム配置で、部屋内（店舗・施設等）にはバリケード(SIGN)を出さない（Issue #811）。 */
    public static Sprites.Prop chooseUpperPropKind(Floor floor, int x, int y, Sprites.Prop[] kinds, int roll) {
        int idx = ((roll % kinds.length) + kinds.length) % kinds.length;
        Sprites.Prop chosen = kinds[idx];
        if (chosen == Sprites.Prop.SIGN && floor != null && floor.inBounds(x, y) && floor.roomId[x][y] >= 0) {
            for (int step = 1; step < kinds.length; step++) {
                Sprites.Prop alt = kinds[(idx + step) % kinds.length];
                if (alt != Sprites.Prop.SIGN) {
                    return alt;
                }
            }
        }
        return chosen;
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

    // =========================================================================
    // 店種別の店内床・内壁プロシージャル描画データ表（Issue #454 第2段階）
    // =========================================================================

    /** 店種別の店内床模様パターン。 */
    public enum ShopFloorPattern {
        MARBLE_CHECK,
        MOSAIC_TILE,
        WARM_PLANK,
        DARK_WOOD_RUG
    }

    /** 店種別の内壁壁紙パターン。 */
    public enum ShopWallPattern {
        VERTICAL_STRIPE,
        PEG_DOT,
        BRICK_PANEL,
        WAINSCOT_WOOD
    }

    /**
     * 4店種（ブティック／雑貨屋／カフェ／書店）の店内床・内壁スタイル定義。
     * 模様は低コントラストを基本とし、アイテム・敵・歩行可否の判読性を妨げない。
     */
    public static final class ShopInteriorStyle {
        public final TenantShopType shopType;
        public final ShopFloorPattern floorPattern;
        public final ShopWallPattern wallPattern;
        public final float[] floorBaseRgb;
        public final float[] floorAccentRgb;
        public final float[] wallBaseRgb;
        public final float[] wallAccentRgb;
        public final float[] wainscotRgb;
        public final float[] baseboardRgb;
        public final int floorPatternSpacing;
        public final int wallPatternSpacing;
        public final float floorContrast;
        public final float wallContrast;

        ShopInteriorStyle(TenantShopType shopType,
                          ShopFloorPattern floorPattern,
                          ShopWallPattern wallPattern,
                          float[] floorBaseRgb,
                          float[] floorAccentRgb,
                          float[] wallBaseRgb,
                          float[] wallAccentRgb,
                          float[] wainscotRgb,
                          float[] baseboardRgb,
                          int floorPatternSpacing,
                          int wallPatternSpacing,
                          float floorContrast,
                          float wallContrast) {
            this.shopType = shopType;
            this.floorPattern = floorPattern;
            this.wallPattern = wallPattern;
            this.floorBaseRgb = floorBaseRgb;
            this.floorAccentRgb = floorAccentRgb;
            this.wallBaseRgb = wallBaseRgb;
            this.wallAccentRgb = wallAccentRgb;
            this.wainscotRgb = wainscotRgb;
            this.baseboardRgb = baseboardRgb;
            this.floorPatternSpacing = floorPatternSpacing;
            this.wallPatternSpacing = wallPatternSpacing;
            this.floorContrast = floorContrast;
            this.wallContrast = wallContrast;
        }
    }

    /** 店内床タイルのプロシージャル生成サイズ（px）。 */
    public static final int SHOP_FLOOR_TEX_SIZE = 64;
    /** 店内壁タイルのプロシージャル生成サイズ（64:112 ≒ 102:178 の既存壁比率）。 */
    public static final int SHOP_WALL_TEX_W = 64;
    public static final int SHOP_WALL_TEX_H = 112;
    /** 既存壁テクスチャ上面の高さ比率基準（px）。残りの下48pxが前面。 */
    public static final int SHOP_WALL_TOP_PX = 64;
    /** 店内壁前面テクスチャの高さ（px、Issue #705: 上面は wallAuto を共用するため前面のみ生成）。 */
    public static final int SHOP_WALL_FRONT_H = SHOP_WALL_TEX_H - SHOP_WALL_TOP_PX;

    private static final ShopInteriorStyle STYLE_BOUTIQUE = new ShopInteriorStyle(
            TenantShopType.BOUTIQUE,
            ShopFloorPattern.MARBLE_CHECK,
            ShopWallPattern.VERTICAL_STRIPE,
            new float[]{0.96f, 0.93f, 0.91f},
            new float[]{0.87f, 0.80f, 0.78f},
            new float[]{0.97f, 0.93f, 0.90f},
            new float[]{0.89f, 0.81f, 0.78f},
            new float[]{0.82f, 0.75f, 0.73f},
            new float[]{0.62f, 0.54f, 0.52f},
            16, 8, 0.06f, 0.07f);

    private static final ShopInteriorStyle STYLE_GENERAL_STORE = new ShopInteriorStyle(
            TenantShopType.GENERAL_STORE,
            ShopFloorPattern.MOSAIC_TILE,
            ShopWallPattern.PEG_DOT,
            new float[]{0.95f, 0.94f, 0.88f},
            new float[]{0.85f, 0.84f, 0.76f},
            new float[]{0.93f, 0.96f, 0.90f},
            new float[]{0.82f, 0.87f, 0.78f},
            new float[]{0.76f, 0.83f, 0.72f},
            new float[]{0.56f, 0.62f, 0.52f},
            16, 8, 0.07f, 0.08f);

    private static final ShopInteriorStyle STYLE_CAFE = new ShopInteriorStyle(
            TenantShopType.CAFE,
            ShopFloorPattern.WARM_PLANK,
            ShopWallPattern.BRICK_PANEL,
            new float[]{0.87f, 0.78f, 0.67f},
            new float[]{0.75f, 0.64f, 0.52f},
            new float[]{0.94f, 0.89f, 0.82f},
            new float[]{0.84f, 0.76f, 0.67f},
            new float[]{0.64f, 0.50f, 0.39f},
            new float[]{0.46f, 0.35f, 0.27f},
            8, 12, 0.08f, 0.08f);

    private static final ShopInteriorStyle STYLE_BOOKSTORE = new ShopInteriorStyle(
            TenantShopType.BOOKSTORE,
            ShopFloorPattern.DARK_WOOD_RUG,
            ShopWallPattern.WAINSCOT_WOOD,
            new float[]{0.79f, 0.82f, 0.88f},
            new float[]{0.71f, 0.75f, 0.83f},
            new float[]{0.84f, 0.87f, 0.92f},
            new float[]{0.77f, 0.80f, 0.87f},
            new float[]{0.55f, 0.45f, 0.38f},
            new float[]{0.40f, 0.32f, 0.26f},
            8, 8, 0.06f, 0.06f);

    private static final ShopInteriorStyle[] ALL_SHOP_STYLES = {
        STYLE_BOUTIQUE, STYLE_GENERAL_STORE, STYLE_CAFE, STYLE_BOOKSTORE
    };

    /** 全4店種の店内スタイル定義を返す（起動時テクスチャ生成・テスト用）。 */
    public static ShopInteriorStyle[] allShopInteriorStyles() {
        return ALL_SHOP_STYLES;
    }

    /** 店種に対応する店内スタイル定義を返す。 */
    public static ShopInteriorStyle shopInteriorStyle(TenantShopType shopType) {
        if (shopType == null) {
            return null;
        }
        switch (shopType) {
            case BOUTIQUE:
                return STYLE_BOUTIQUE;
            case GENERAL_STORE:
                return STYLE_GENERAL_STORE;
            case CAFE:
                return STYLE_CAFE;
            case BOOKSTORE:
                return STYLE_BOOKSTORE;
            default:
                return null;
        }
    }

    /**
     * 下層（1〜50F）のテナント4店種の床タイルであれば {@link ShopInteriorStyle} を返す。
     * 通路・施設・中層以降は {@code null}（既存の tiles.atlas 床を使用）。
     */
    public static ShopInteriorStyle shopInteriorStyleForFloor(Floor floor, int floorNumber, int x, int y) {
        if (floor == null || !isLowerTier(floorNumber) || !floor.inBounds(x, y)) {
            return null;
        }
        RoomInfo room = floor.roomInfoAt(x, y);
        if (room == null || room.facility != null || room.shopType == null) {
            return null;
        }
        return shopInteriorStyle(room.shopType);
    }

    /**
     * 下層（1〜50F）のテナント4店種の内壁タイルであれば {@link ShopInteriorStyle} を返す。
     * 通路側の店構え外壁（{@link #isShopFacadeWall(Floor, int, int)}）は除外して既存表現を維持する。
     */
    public static ShopInteriorStyle shopInteriorStyleForWall(Floor floor, int floorNumber, int x, int y) {
        if (floor == null || !isLowerTier(floorNumber) || !floor.inBounds(x, y)) {
            return null;
        }
        if (floor.tiles[x][y] != Floor.Tile.WALL || isShopFacadeWall(floor, x, y)) {
            return null;
        }
        // 前面が見える南側がテナント店舗の床であれば、その店の北内壁として優先採用する。
        if (y + 1 < floor.h && floor.tiles[x][y + 1] != Floor.Tile.WALL) {
            RoomInfo south = floor.roomInfoAt(x, y + 1);
            if (south != null && south.facility == null && south.shopType != null) {
                return shopInteriorStyle(south.shopType);
            }
            // 南側が通路・他区画なら内壁として塗らない（通路・施設・ボス部屋の外観維持）
            return null;
        }
        // 側壁・隅壁：東・西・北のいずれかがテナント店舗の床であれば統一感を保つ。
        for (int i = 0; i < SIDE_WALL_DX.length; i++) {
            int nx = x + SIDE_WALL_DX[i];
            int ny = y + SIDE_WALL_DY[i];
            if (floor.inBounds(nx, ny) && floor.tiles[nx][ny] != Floor.Tile.WALL) {
                RoomInfo adj = floor.roomInfoAt(nx, ny);
                if (adj != null && adj.facility == null && adj.shopType != null) {
                    return shopInteriorStyle(adj.shopType);
                }
            }
        }
        return null;
    }

    /**
     * 店内床タイルの1ピクセル分の RGB（0〜1）を決定的に計算する（純粋関数・GWT互換）。
     * Issue #812: すべてのパターン周期を {@link #SHOP_FLOOR_TEX_SIZE} の約数かつ {@code variant} 非依存に統一し、
     * 隣接タイル境界で市松・縦縞・板目・斜め模様の位相がシームレスにつながることを保証する。
     * {@code px}/{@code py} はタイル幅でモジュロラップされるため、アトラスの境界パディング生成にもそのまま利用できる。
     * {@code variant} は 0/1 で微細な明暗ゆらぎ・粒状ノイズのみを変え、パターン位相は変更しない。
     */
    public static void computeShopFloorPixelRgb(ShopInteriorStyle style, int px, int py, int variant, float[] outRgb) {
        int n = SHOP_FLOOR_TEX_SIZE;
        int wx = ((px % n) + n) % n;
        int wy = ((py % n) + n) % n;
        int s = style.floorPatternSpacing;
        float t = 0f;
        int patternHash = ((wx * 37 + wy * 17) ^ (wx * 13 - wy * 29)) & 255;
        int grainHash = ((wx * 37 + wy * 17 + (variant & 1) * 101) ^ (wx * 13 - wy * 29)) & 255;
        float grain = ((grainHash / 255f) - 0.5f) * 0.03f;
        switch (style.floorPattern) {
            case MARBLE_CHECK: {
                int cx = wx / s;
                int cy = wy / s;
                int lx = wx % s;
                int ly = wy % s;
                if (((cx + cy) & 1) == 1) {
                    t = 0.55f;
                }
                if (lx == 0 || ly == 0) {
                    t = Math.max(t, 0.85f);
                }
                // 微細な斜め石目ベイン（32は64の約数のため上下左右の境界で連続）
                if (((wx + wy * 2) % 32) == 0 && (patternHash & 3) == 0) {
                    t = Math.max(t, 0.50f);
                }
                break;
            }
            case MOSAIC_TILE: {
                int lx = wx % s;
                int ly = wy % s;
                if (lx == 0 || ly == 0) {
                    t = 0.90f;
                } else if (lx == s / 2 && ly == s / 2) {
                    t = 0.35f;
                } else if ((((wx / s) + (wy / s)) & 1) == 0) {
                    t = 0.18f;
                }
                break;
            }
            case WARM_PLANK: {
                int row = wy / s;
                int ly = wy % s;
                int offset = (row & 1) * 16;
                int lx = (wx + offset) % 32;
                if (ly == 0 || lx == 0) {
                    t = 0.92f;
                } else if ((row & 1) == 1) {
                    t = 0.24f;
                }
                // 木目ライン（板幅s=8周期のため上下左右の境界で連続）
                if ((ly == 3 || ly == 6) && (patternHash & 1) == 0) {
                    t = Math.max(t, 0.38f);
                }
                break;
            }
            case DARK_WOOD_RUG:
            default: {
                int stripe = (wx / s) & 1;
                t = stripe == 0 ? 0.18f : 0.42f;
                if ((wy % 4) == 0) {
                    t = Math.min(1f, t + 0.14f);
                }
                if (((wx + wy) % 16) == 0) {
                    t = Math.max(t, 0.65f);
                }
                break;
            }
        }
        float vShift = (variant & 1) == 1 ? -0.010f : 0f;
        for (int c = 0; c < 3; c++) {
            float base = style.floorBaseRgb[c];
            float acc = style.floorAccentRgb[c];
            outRgb[c] = clamp01(base + (acc - base) * t + grain + vShift);
        }
    }

    /**
     * 店内壁前面タイル（64x48）の1ピクセル分の RGB（0〜1）を決定的に計算する（純粋関数・GWT互換）。
     * Issue #705: 上面はフロア共通の wallAuto を共用するため、前面（上部壁紙＋チェアレール＋腰壁＋巾木）のみ生成する。
     */
    public static void computeShopWallFrontPixelRgb(ShopInteriorStyle style, int px, int fy, float[] outRgb) {
        int py = fy + SHOP_WALL_TOP_PX;
        int hash = ((px * 31 + py * 19) ^ (px * 7 - py * 13)) & 255;
        float grain = ((hash / 255f) - 0.5f) * 0.025f;

        if (fy < 2) {
            // 天井際モールディング（見切り影）
            for (int c = 0; c < 3; c++) {
                outRgb[c] = clamp01(style.wallAccentRgb[c] - 0.08f);
            }
            return;
        }
        if (fy >= 42) {
            // 巾木（床際 6px）
            float bevel = (fy == 42) ? 0.06f : (fy == 47 ? -0.06f : 0f);
            for (int c = 0; c < 3; c++) {
                outRgb[c] = clamp01(style.baseboardRgb[c] + bevel + grain);
            }
            return;
        }
        if (fy >= 30) {
            // 腰壁（12px）＋上端 2px チェアレール
            if (fy < 32) {
                for (int c = 0; c < 3; c++) {
                    outRgb[c] = clamp01(style.baseboardRgb[c] + 0.12f);
                }
                return;
            }
            float panel = ((px % 16) == 0 || (px % 16) == 15) ? -0.05f : 0f;
            for (int c = 0; c < 3; c++) {
                outRgb[c] = clamp01(style.wainscotRgb[c] + panel + grain);
            }
            return;
        }

        // 上部壁紙ゾーン（fy: 2..29）
        int s = style.wallPatternSpacing;
        float t = 0f;
        switch (style.wallPattern) {
            case VERTICAL_STRIPE:
                t = ((px / s) & 1) == 0 ? 0f : 0.72f;
                break;
            case PEG_DOT: {
                int lx = px % s;
                int ly = fy % s;
                t = (lx == s / 2 && ly == s / 2) ? 0.85f : 0f;
                break;
            }
            case BRICK_PANEL: {
                int row = fy / 6;
                int ly = fy % 6;
                int lx = (px + ((row & 1) * (s / 2))) % s;
                t = (ly == 0 || lx == 0) ? 0.85f : ((row & 1) == 0 ? 0.10f : 0.22f);
                break;
            }
            case WAINSCOT_WOOD:
            default: {
                t = ((px + fy) % s == 0) ? 0.45f : (((px % 4) == 0) ? 0.16f : 0f);
                break;
            }
        }
        for (int c = 0; c < 3; c++) {
            float base = style.wallBaseRgb[c];
            float acc = style.wallAccentRgb[c];
            outRgb[c] = clamp01(base + (acc - base) * t + grain);
        }
    }

    private static float clamp01(float v) {
        if (v < 0f) {
            return 0f;
        }
        if (v > 1f) {
            return 1f;
        }
        return v;
    }
}
