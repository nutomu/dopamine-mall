package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #454 第1段階: 下層（1〜50F）の現代ショッピングモール表現
 * （場所カテゴリ別の床・壁差別化、テナント店構えデカール、本棚/商品棚使い分け、小物配置ルール）の単体テスト。
 */
public class LowerMallStyleTest {

    @Test
    public void resolvesDistinctFloorZonesAndTexturesOnLowerFloors() {
        Floor f = new Floor(FloorType.TENANT, 20, 16);
        int boutiqueId = f.addRoom(1, 1, 5, 5);
        RoomInfo boutique = new RoomInfo(boutiqueId, 1, 1, 5, 5, 1, false);
        boutique.shopType = TenantShopType.BOUTIQUE;
        f.rooms.add(boutique);

        int cafeId = f.addRoom(7, 1, 11, 5);
        RoomInfo cafe = new RoomInfo(cafeId, 7, 1, 11, 5, 1, false);
        cafe.shopType = TenantShopType.CAFE;
        f.rooms.add(cafe);

        int restroomId = f.addRoom(13, 1, 17, 5);
        RoomInfo restroom = new RoomInfo(restroomId, 13, 1, 17, 5, 1, false);
        restroom.facility = Facility.TOILET;
        f.rooms.add(restroom);

        assertEquals(LowerMallStyle.FloorZone.CORRIDOR, LowerMallStyle.resolveFloorZone(f, 3, 8));
        assertEquals(LowerMallStyle.FloorZone.SHOP_BOUTIQUE, LowerMallStyle.resolveFloorZone(f, 3, 3));
        assertEquals(LowerMallStyle.FloorZone.SHOP_CAFE, LowerMallStyle.resolveFloorZone(f, 9, 3));
        assertEquals(LowerMallStyle.FloorZone.FUNCTIONAL, LowerMallStyle.resolveFloorZone(f, 15, 3));

        // 下層（1〜50F）は場所カテゴリごとに床テクスチャ・色調を差別化
        assertEquals(LowerMallStyle.FloorTextureKind.MALL, LowerMallStyle.floorTextureKind(f, 10, 3, 8));
        assertEquals(LowerMallStyle.FloorTextureKind.CARPET, LowerMallStyle.floorTextureKind(f, 10, 3, 3));
        assertEquals(LowerMallStyle.FloorTextureKind.WOOD, LowerMallStyle.floorTextureKind(f, 10, 9, 3));
        assertEquals(LowerMallStyle.FloorTextureKind.FUNCTIONAL, LowerMallStyle.floorTextureKind(f, 10, 15, 3));

        float[] corridorTint = LowerMallStyle.floorTint(f, 10, 3, 8);
        float[] functionalTint = LowerMallStyle.floorTint(f, 10, 15, 3);
        assertTrue("Corridor and functional floor tints should differ on lower floors",
                corridorTint[0] != functionalTint[0] || corridorTint[2] != functionalTint[2]);

        // 中層以降（51F〜）は従来の FloorType 基準へフォールバック（下層との対比を維持）
        assertEquals(LowerMallStyle.FloorTextureKind.MALL, LowerMallStyle.floorTextureKind(f, 51, 3, 3));
        assertEquals(LowerMallStyle.FloorTextureKind.MALL, LowerMallStyle.floorTextureKind(f, 51, 9, 3));
    }

    @Test
    public void lowerTierWallsAreBrighterAndDifferentiatedFromUpperTier() {
        Floor f = new Floor(FloorType.TENANT, 14, 12);
        int shopId = f.addRoom(2, 2, 7, 6);
        for (int x = 2; x <= 7; x++) {
            f.tiles[x][2] = Floor.Tile.WALL;
            f.tiles[x][6] = Floor.Tile.WALL;
        }
        for (int y = 2; y <= 6; y++) {
            f.tiles[2][y] = Floor.Tile.WALL;
            f.tiles[7][y] = Floor.Tile.WALL;
        }
        f.tiles[4][6] = Floor.Tile.FLOOR;
        f.doors[4][6] = true;
        f.roomId[4][6] = -1;
        RoomInfo shop = new RoomInfo(shopId, 2, 2, 7, 6, 1, false);
        shop.shopType = TenantShopType.BOUTIQUE;
        f.rooms.add(shop);

        assertTrue(LowerMallStyle.isShopFacadeWall(f, 3, 6));
        assertEquals(LowerMallStyle.WallZone.SHOP_FACADE, LowerMallStyle.resolveWallZone(f, 3, 6));

        float[] lowerFacade = LowerMallStyle.wallTint(f, 1, 3, 6);
        float[] upperWall = LowerMallStyle.wallTint(f, 55, 3, 6);
        assertTrue("Lower mall facade wall should be brighter than mid/upper wall",
                lowerFacade[0] > upperWall[0] && lowerFacade[1] > upperWall[1]);
    }

    @Test
    public void differentiatesBookshelfAndProductShelfByTenantShopType() {
        Floor f = new Floor(FloorType.TENANT, 16, 10);
        int bookId = f.addRoom(1, 1, 5, 5);
        RoomInfo bookstore = new RoomInfo(bookId, 1, 1, 5, 5, 1, false);
        bookstore.shopType = TenantShopType.BOOKSTORE;
        f.rooms.add(bookstore);

        int boutiqueId = f.addRoom(7, 1, 11, 5);
        RoomInfo boutique = new RoomInfo(boutiqueId, 7, 1, 11, 5, 1, false);
        boutique.shopType = TenantShopType.BOUTIQUE;
        f.rooms.add(boutique);

        assertTrue("BOOKSTORE should render SHELF as bookshelf",
                LowerMallStyle.usesBookshelfForShelfTile(f, 3, 3));
        assertFalse("BOUTIQUE should render SHELF as product shelf",
                LowerMallStyle.usesBookshelfForShelfTile(f, 9, 3));
    }

    @Test
    public void shopFacadeWallsReceiveDeterministicSignageWithoutAdjacentOverlap() {
        int facadeDecalsPlaced = 0;
        for (int floorNum = 1; floorNum <= 25; floorNum++) {
            long seed = 4540L + floorNum * 31L;
            Floor f = FloorGenerator.generate(floorNum, seed);
            int[][] decoKind = new int[f.w][f.h];
            int[][] decoSlice = new int[f.w][f.h];
            int[][] decal1 = new int[f.w][f.h];
            int[][] decal2 = new int[f.w][f.h];

            MallScreen.computeWallDeco(f, decoKind, decoSlice);
            MallScreen.computeWallDecals(f, decoKind, decal1);
            MallScreen.computeWallDecals(f, decoKind, decal2);

            for (int x = 0; x < f.w; x++) {
                assertArrayEquals("Wall decals must be deterministic for same floor/seed",
                        decal1[x], decal2[x]);
                for (int y = 0; y < f.h; y++) {
                    if (decal1[x][y] >= 0) {
                        assertEquals("Wall decal must only be on WALL", Floor.Tile.WALL, f.tiles[x][y]);
                        if (x > 0) {
                            assertEquals("Adjacent decals are forbidden", -1, decal1[x - 1][y]);
                        }
                        if (LowerMallStyle.isShopFacadeWall(f, x, y)) {
                            facadeDecalsPlaced++;
                            int d = decal1[x][y];
                            assertTrue("Shop facade decal should be shop-specific sign/window or POSTER",
                                    d == MallScreen.DECAL_POSTER
                                            || (d >= MallScreen.DECAL_WINDOW_BOUTIQUE
                                                    && d <= MallScreen.DECAL_SIGN_BOOKSTORE));
                        }
                    }
                }
            }
        }
        assertTrue("Expected tenant shop facade decals across generated lower floors",
                facadeDecalsPlaced > 0);
    }

    @Test
    public void lowerPropPlacementAvoidsDoorsAndHugsCorridorWalls() {
        Floor f = new Floor(FloorType.TENANT, 12, 10);
        for (int x = 0; x < f.w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][f.h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < f.h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[f.w - 1][y] = Floor.Tile.WALL;
        }
        f.doors[5][4] = true;

        assertFalse("Door tile itself is not suitable for prop",
                LowerMallStyle.isSuitableLowerPropTile(f, 5, 4, true));
        assertFalse("Tile adjacent to door is not suitable for prop",
                LowerMallStyle.isSuitableLowerPropTile(f, 5, 5, true));
        assertFalse("Open middle of corridor is rejected when wall-adjacent required",
                LowerMallStyle.isSuitableLowerPropTile(f, 8, 5, true));
        assertTrue("Corridor tile next to outer wall is suitable",
                LowerMallStyle.isSuitableLowerPropTile(f, 1, 5, true));

        // 店舗内小物にベンチや自販機が紛れないこと
        int shopId = f.addRoom(7, 1, 10, 4);
        RoomInfo shop = new RoomInfo(shopId, 7, 1, 10, 4, 1, false);
        shop.shopType = TenantShopType.BOOKSTORE;
        f.rooms.add(shop);
        for (int r = 0; r < 10; r++) {
            Sprites.Prop p = LowerMallStyle.chooseLowerPropKind(f, 8, 2, r);
            assertNotNull(p);
            assertNotEquals(Sprites.Prop.BENCH, p);
            assertNotEquals(Sprites.Prop.VENDING, p);
        }
    }
}
