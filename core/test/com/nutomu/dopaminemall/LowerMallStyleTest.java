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
                                                    && d <= MallScreen.DECAL_POSTER_BOOKSTORE));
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

        // 店舗内小物にベンチや自販機・工事用バリケード(SIGN)が紛れないこと
        int shopId = f.addRoom(7, 1, 10, 4);
        RoomInfo shop = new RoomInfo(shopId, 7, 1, 10, 4, 1, false);
        f.rooms.add(shop);
        for (TenantShopType shopType : TenantShopType.values()) {
            shop.shopType = shopType;
            for (int r = 0; r < 10; r++) {
                Sprites.Prop p = LowerMallStyle.chooseLowerPropKind(f, 8, 2, r);
                assertNotNull(p);
                assertNotEquals(Sprites.Prop.BENCH, p);
                assertNotEquals(Sprites.Prop.VENDING, p);
                assertNotEquals("Barricade must not spawn inside shop " + shopType,
                        Sprites.Prop.SIGN, p);
            }
        }
        // 機能施設・ゲームセンターにもバリケードが出ないこと
        shop.shopType = null;
        for (Facility fac : new Facility[]{Facility.INFO_DESK, Facility.TOILET, Facility.WAREHOUSE, Facility.SECURITY_ROOM, Facility.GAME_CENTER}) {
            shop.facility = fac;
            for (int r = 0; r < 10; r++) {
                assertNotEquals("Barricade must not spawn inside facility " + fac,
                        Sprites.Prop.SIGN, LowerMallStyle.chooseLowerPropKind(f, 8, 2, r));
            }
        }
        // スーパーフロアにもバリケードが出ないこと
        Floor superFloor = new Floor(FloorType.SUPERMARKET, 10, 10);
        for (int r = 0; r < 10; r++) {
            assertNotEquals("Barricade must not spawn in supermarket floor",
                    Sprites.Prop.SIGN, LowerMallStyle.chooseLowerPropKind(superFloor, 5, 5, r));
        }
        // イベント広場と通路にはバリケードが候補として残ること
        Floor eventFloor = new Floor(FloorType.EVENT, 10, 10);
        boolean plazaHasSign = false;
        boolean corridorHasSign = false;
        for (int r = 0; r < 10; r++) {
            if (LowerMallStyle.chooseLowerPropKind(eventFloor, 5, 5, r) == Sprites.Prop.SIGN) {
                plazaHasSign = true;
            }
            if (LowerMallStyle.chooseLowerPropKind(f, 1, 5, r) == Sprites.Prop.SIGN) {
                corridorHasSign = true;
            }
        }
        assertTrue("Event plaza should keep SIGN as a candidate", plazaHasSign);
        assertTrue("Corridor should keep SIGN as a candidate", corridorHasSign);

        // 中層以降のランダム配置でも部屋内にはバリケードが出ないこと
        Sprites.Prop[] upperKinds = {Sprites.Prop.LANTERN, Sprites.Prop.SIGN};
        assertNotEquals("Upper floor room must not spawn SIGN",
                Sprites.Prop.SIGN, LowerMallStyle.chooseUpperPropKind(f, 8, 2, upperKinds, 1));
        assertEquals("Upper floor corridor keeps SIGN",
                Sprites.Prop.SIGN, LowerMallStyle.chooseUpperPropKind(f, 1, 5, upperKinds, 1));
    }

    @Test
    public void eachTenantShopPlacesAtMostOneSignNearEntranceAcrossAllShopTypes() {
        for (TenantShopType shopType : TenantShopType.values()) {
            Floor f = new Floor(FloorType.TENANT, 16, 12);
            for (int x = 0; x < f.w; x++) {
                f.tiles[x][0] = Floor.Tile.WALL;
                f.tiles[x][f.h - 1] = Floor.Tile.WALL;
            }
            for (int y = 0; y < f.h; y++) {
                f.tiles[0][y] = Floor.Tile.WALL;
                f.tiles[f.w - 1][y] = Floor.Tile.WALL;
            }
            // 横幅の広いテナント店舗（x=2..12, y=2..6）、南壁中央(7,6)に入口ドア
            int roomId = f.addRoom(2, 2, 12, 6);
            for (int x = 2; x <= 12; x++) {
                f.tiles[x][2] = Floor.Tile.WALL;
                f.tiles[x][6] = Floor.Tile.WALL;
            }
            for (int y = 2; y <= 6; y++) {
                f.tiles[2][y] = Floor.Tile.WALL;
                f.tiles[12][y] = Floor.Tile.WALL;
            }
            f.tiles[7][6] = Floor.Tile.FLOOR;
            f.doors[7][6] = true;
            RoomInfo room = new RoomInfo(roomId, 2, 2, 12, 6, 1, false);
            room.shopType = shopType;
            f.rooms.add(room);

            int[][] decoKind = new int[f.w][f.h];
            int[][] decoSlice = new int[f.w][f.h];
            int[][] decals = new int[f.w][f.h];
            MallScreen.computeWallDeco(f, decoKind, decoSlice);
            MallScreen.computeWallDecals(f, decoKind, decals);

            int signCount = 0;
            int expectedSign = LowerMallStyle.shopSignDecalKind(shopType);
            for (int x = 3; x <= 11; x++) {
                int d = decals[x][6];
                assertNotEquals("Generic DECAL_SIGN must not appear on shop facade",
                        MallScreen.DECAL_SIGN, d);
                if (LowerMallStyle.isShopSignDecal(d)) {
                    signCount++;
                    assertEquals("Sign decal must match shopType " + shopType, expectedSign, d);
                    boolean nearDoor = f.doors[x - 1][6] || f.doors[x + 1][6];
                    assertTrue("Shop sign must be placed adjacent to entrance door for " + shopType, nearDoor);
                }
            }
            assertEquals("Each shop facade must have exactly 1 sign for " + shopType, 1, signCount);
        }

        // 生成フロア全体でも1店舗あたり看板は最大1枚であること
        for (int floorNum = 1; floorNum <= 25; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 4770L + floorNum * 17L);
            int[][] decoKind = new int[f.w][f.h];
            int[][] decoSlice = new int[f.w][f.h];
            int[][] decals = new int[f.w][f.h];
            MallScreen.computeWallDeco(f, decoKind, decoSlice);
            MallScreen.computeWallDecals(f, decoKind, decals);

            for (int i = 0; i < f.rooms.size(); i++) {
                RoomInfo room = f.rooms.get(i);
                if (!room.hasEntrance() || room.bossRoom || room.shopType == null) {
                    continue;
                }
                int signCount = 0;
                for (int x = room.x0 + 1; x < room.x1; x++) {
                    int y = room.y1;
                    if (!f.inBounds(x, y)) {
                        continue;
                    }
                    int d = decals[x][y];
                    if (LowerMallStyle.isShopSignDecal(d)) {
                        signCount++;
                    }
                    if (LowerMallStyle.isShopFacadeWall(f, x, y)) {
                        assertNotEquals("Shop facade must not receive generic DECAL_SIGN",
                                MallScreen.DECAL_SIGN, d);
                    }
                }
                assertTrue("Shop room " + room.roomId + " on floor " + floorNum
                        + " must have at most 1 sign, got " + signCount, signCount <= 1);
            }
        }
    }

    @Test
    public void shopSignDecalBoundsAreHalfSizeInUpperHalfOfWallFront() {
        float px = 200f;
        float py = 300f;
        float baseX = px - MallScreen.TILE / 2f;
        float baseY = py - MallScreen.TILE / 2f;
        float[] rect = new float[4];

        int[] shopSigns = {
            MallScreen.DECAL_SIGN_BOUTIQUE,
            MallScreen.DECAL_SIGN_GENERAL,
            MallScreen.DECAL_SIGN_CAFE,
            MallScreen.DECAL_SIGN_BOOKSTORE
        };
        for (int sign : shopSigns) {
            MallScreen.computeWallDecalBounds(sign, px, py, rect);
            assertEquals("Shop sign width should be half of TILE",
                    MallScreen.TILE * 0.5f, rect[2], 0.001f);
            assertEquals("Shop sign height should be half of WALL_DECO_H",
                    MallScreen.WALL_DECO_H * 0.5f, rect[3], 0.001f);
            assertEquals("Shop sign should be horizontally centered",
                    baseX + MallScreen.TILE * 0.25f, rect[0], 0.001f);
            assertEquals("Shop sign should start at upper half of wall front",
                    baseY + MallScreen.WALL_DECO_H * 0.5f, rect[1], 0.001f);
            assertEquals("Shop sign top should align with wall front top",
                    baseY + MallScreen.WALL_DECO_H, rect[1] + rect[3], 0.001f);
        }

        // 窓・ショーウィンドウは従来どおり全面
        int[] fullSizeDecals = {
            MallScreen.DECAL_WINDOW,
            MallScreen.DECAL_WINDOW_BOUTIQUE,
            MallScreen.DECAL_WINDOW_CAFE,
            MallScreen.DECAL_WINDOW_BOOKSTORE
        };
        for (int decal : fullSizeDecals) {
            MallScreen.computeWallDecalBounds(decal, px, py, rect);
            assertEquals(baseX, rect[0], 0.001f);
            assertEquals(baseY, rect[1], 0.001f);
            assertEquals((float) MallScreen.TILE, rect[2], 0.001f);
            assertEquals((float) MallScreen.WALL_DECO_H, rect[3], 0.001f);
        }
    }

    @Test
    public void posterAndGenericSignDecalBoundsAreScaledAndCenteredSlightlyAboveMiddle() {
        float px = 200f;
        float py = 300f;
        float baseX = px - MallScreen.TILE / 2f;
        float baseY = py - MallScreen.TILE / 2f;
        float[] rect = new float[4];

        // Issue #896: 壁ポスター系は 0.75 倍へ拡大、汎用看板（DECAL_SIGN）は 0.45 倍据え置き。
        float posterScale = MallScreen.POSTER_DECAL_SCALE;
        assertEquals("Poster decal scale should be 0.75", 0.75f, posterScale, 0.0001f);
        float expectedPosterW = MallScreen.TILE * posterScale;
        float expectedPosterH = MallScreen.WALL_DECO_H * posterScale;
        float expectedPosterX = baseX + (MallScreen.TILE - expectedPosterW) * 0.5f;
        float expectedPosterY = baseY + (MallScreen.WALL_DECO_H - expectedPosterH)
                * MallScreen.POSTER_AND_SIGN_DECAL_Y_ANCHOR;

        int[] posterDecals = {
            MallScreen.DECAL_POSTER,
            MallScreen.DECAL_POSTER_BOUTIQUE,
            MallScreen.DECAL_POSTER_GENERAL,
            MallScreen.DECAL_POSTER_CAFE,
            MallScreen.DECAL_POSTER_BOOKSTORE
        };
        for (int decal : posterDecals) {
            assertTrue("Decal " + decal + " should be classified as poster decal",
                    LowerMallStyle.isPosterDecal(decal));
            assertTrue("Decal " + decal + " should be classified as compact poster/sign",
                    LowerMallStyle.isPosterOrGenericSignDecal(decal));
            MallScreen.computeWallDecalBounds(decal, px, py, rect);
            assertEquals("Poster width should be scaled uniformly by POSTER_DECAL_SCALE",
                    expectedPosterW, rect[2], 0.001f);
            assertEquals("Poster height should be scaled uniformly by POSTER_DECAL_SCALE",
                    expectedPosterH, rect[3], 0.001f);
            assertEquals("Aspect ratio should match TILE:WALL_DECO_H",
                    (float) MallScreen.TILE / MallScreen.WALL_DECO_H,
                    rect[2] / rect[3], 0.001f);
            assertEquals("Should be horizontally centered on wall front",
                    expectedPosterX, rect[0], 0.001f);
            assertEquals("Should be positioned at configured Y anchor",
                    expectedPosterY, rect[1], 0.001f);
            assertTrue("Should sit above exact vertical center of wall front",
                    rect[1] > baseY + (MallScreen.WALL_DECO_H - expectedPosterH) * 0.5f);
            assertTrue("Should remain strictly inside top edge of wall front",
                    rect[1] + rect[3] < baseY + MallScreen.WALL_DECO_H);
            assertTrue("Should remain strictly inside bottom edge of wall front",
                    rect[1] > baseY);
        }

        // 汎用看板（DECAL_SIGN）は 0.45 倍据え置きでポスターと分離されていること
        float signScale = MallScreen.GENERIC_SIGN_DECAL_SCALE;
        assertEquals("Generic sign scale should remain 0.45", 0.45f, signScale, 0.0001f);
        assertFalse("Generic sign must not be classified as poster decal",
                LowerMallStyle.isPosterDecal(MallScreen.DECAL_SIGN));
        assertTrue("Generic sign should still be classified as compact poster/sign",
                LowerMallStyle.isPosterOrGenericSignDecal(MallScreen.DECAL_SIGN));
        float expectedSignW = MallScreen.TILE * signScale;
        float expectedSignH = MallScreen.WALL_DECO_H * signScale;
        float expectedSignX = baseX + (MallScreen.TILE - expectedSignW) * 0.5f;
        float expectedSignY = baseY + (MallScreen.WALL_DECO_H - expectedSignH)
                * MallScreen.POSTER_AND_SIGN_DECAL_Y_ANCHOR;
        MallScreen.computeWallDecalBounds(MallScreen.DECAL_SIGN, px, py, rect);
        assertEquals("Generic sign width should remain scaled by GENERIC_SIGN_DECAL_SCALE",
                expectedSignW, rect[2], 0.001f);
        assertEquals("Generic sign height should remain scaled by GENERIC_SIGN_DECAL_SCALE",
                expectedSignH, rect[3], 0.001f);
        assertEquals("Aspect ratio should match TILE:WALL_DECO_H",
                (float) MallScreen.TILE / MallScreen.WALL_DECO_H,
                rect[2] / rect[3], 0.001f);
        assertEquals("Generic sign should be horizontally centered on wall front",
                expectedSignX, rect[0], 0.001f);
        assertEquals("Generic sign should be positioned at configured Y anchor",
                expectedSignY, rect[1], 0.001f);
        assertTrue("Generic sign should sit above exact vertical center of wall front",
                rect[1] > baseY + (MallScreen.WALL_DECO_H - expectedSignH) * 0.5f);
        assertTrue("Generic sign should remain strictly inside top edge of wall front",
                rect[1] + rect[3] < baseY + MallScreen.WALL_DECO_H);
        assertTrue("Generic sign should remain strictly inside bottom edge of wall front",
                rect[1] > baseY);

        // 店舗看板・窓系はポスター/汎用看板の縮小判定に含まれないこと
        assertFalse(LowerMallStyle.isPosterDecal(MallScreen.DECAL_SIGN_BOUTIQUE));
        assertFalse(LowerMallStyle.isPosterOrGenericSignDecal(MallScreen.DECAL_SIGN_BOUTIQUE));
        assertFalse(LowerMallStyle.isPosterOrGenericSignDecal(MallScreen.DECAL_WINDOW));
        assertFalse(LowerMallStyle.isPosterOrGenericSignDecal(MallScreen.DECAL_WINDOW_CAFE));
    }

    @Test
    public void allShopInteriorStylesCoverFourShopTypesWithDistinctLowContrastPatterns() {
        LowerMallStyle.ShopInteriorStyle[] styles = LowerMallStyle.allShopInteriorStyles();
        assertEquals(4, styles.length);
        for (int i = 0; i < styles.length; i++) {
            LowerMallStyle.ShopInteriorStyle a = styles[i];
            assertNotNull(a);
            assertTrue("Floor contrast should stay low for readability", a.floorContrast <= 0.12f);
            assertTrue("Wall contrast should stay low for readability", a.wallContrast <= 0.12f);
            for (int j = i + 1; j < styles.length; j++) {
                LowerMallStyle.ShopInteriorStyle b = styles[j];
                assertNotEquals(a.shopType, b.shopType);
                assertNotEquals("Each shop type must have a distinct floor pattern", a.floorPattern, b.floorPattern);
                assertNotEquals("Each shop type must have a distinct wall pattern", a.wallPattern, b.wallPattern);
            }
        }
        for (TenantShopType t : TenantShopType.values()) {
            assertNotNull("Missing ShopInteriorStyle for " + t, LowerMallStyle.shopInteriorStyle(t));
        }
    }

    @Test
    public void shopInteriorStyleForFloorAndWallRespectsLowerTierAndKeepsFacade() {
        Floor f = new Floor(FloorType.TENANT, 16, 12);
        int roomId = f.addRoom(2, 2, 8, 6);
        for (int x = 2; x <= 8; x++) {
            f.tiles[x][2] = Floor.Tile.WALL;
            f.tiles[x][6] = Floor.Tile.WALL;
        }
        for (int y = 2; y <= 6; y++) {
            f.tiles[2][y] = Floor.Tile.WALL;
            f.tiles[8][y] = Floor.Tile.WALL;
        }
        f.tiles[5][6] = Floor.Tile.FLOOR;
        f.doors[5][6] = true;
        f.roomId[5][6] = -1;
        RoomInfo cafe = new RoomInfo(roomId, 2, 2, 8, 6, 1, false);
        cafe.shopType = TenantShopType.CAFE;
        f.rooms.add(cafe);

        // 下層の店内床
        LowerMallStyle.ShopInteriorStyle floorSt = LowerMallStyle.shopInteriorStyleForFloor(f, 5, 4, 4);
        assertNotNull(floorSt);
        assertEquals(TenantShopType.CAFE, floorSt.shopType);
        // 廊下は null
        assertEquals(null, LowerMallStyle.shopInteriorStyleForFloor(f, 5, 4, 9));
        // 中層以降（51F〜）は null
        assertEquals(null, LowerMallStyle.shopInteriorStyleForFloor(f, 51, 4, 4));

        // 北内壁（南側が店内床）
        LowerMallStyle.ShopInteriorStyle northWallSt = LowerMallStyle.shopInteriorStyleForWall(f, 5, 4, 2);
        assertNotNull(northWallSt);
        assertEquals(TenantShopType.CAFE, northWallSt.shopType);
        // 側壁（東側が店内床）
        LowerMallStyle.ShopInteriorStyle sideWallSt = LowerMallStyle.shopInteriorStyleForWall(f, 5, 2, 4);
        assertNotNull(sideWallSt);
        assertEquals(TenantShopType.CAFE, sideWallSt.shopType);
        // 通路側の店構え外壁は既存表現維持のため null
        assertTrue(LowerMallStyle.isShopFacadeWall(f, 3, 6));
        assertEquals(null, LowerMallStyle.shopInteriorStyleForWall(f, 5, 3, 6));
        // 中層以降（51F〜）は null
        assertEquals(null, LowerMallStyle.shopInteriorStyleForWall(f, 51, 4, 2));
    }

    @Test
    public void shopInteriorStyleForWallDoesNotLeakIntoAdjacentFacilityOrBossRoom() {
        Floor f = new Floor(FloorType.TENANT, 16, 16);
        // 北側: テナント店舗 (y=2..5)
        int shopId = f.addRoom(2, 2, 8, 5);
        RoomInfo cafe = new RoomInfo(shopId, 2, 2, 8, 5, 1, false);
        cafe.shopType = TenantShopType.CAFE;
        f.rooms.add(cafe);

        // 南西側: 施設部屋 (y=7..10, 境界壁 y=6 を共有)
        int facilityId = f.addRoom(2, 7, 4, 10);
        RoomInfo infoDesk = new RoomInfo(facilityId, 2, 7, 4, 10, 1, false);
        infoDesk.facility = Facility.INFO_DESK;
        f.rooms.add(infoDesk);

        // 南東側: ボス部屋 (y=7..10, 境界壁 y=6 を共有)
        int bossId = f.addRoom(6, 7, 8, 10);
        RoomInfo bossRoom = new RoomInfo(bossId, 6, 7, 8, 10, 1, true);
        f.rooms.add(bossRoom);

        // 境界壁 y=6 は北側が CAFE の床だが、南側が施設・ボス部屋の床なので漏らさない
        for (int x = 2; x <= 4; x++) {
            f.tiles[x][6] = Floor.Tile.WALL;
            assertEquals("Wall north of facility room must not use north shop interior style at x=" + x,
                    null, LowerMallStyle.shopInteriorStyleForWall(f, 5, x, 6));
        }
        for (int x = 6; x <= 8; x++) {
            f.tiles[x][6] = Floor.Tile.WALL;
            assertEquals("Wall north of boss room must not use north shop interior style at x=" + x,
                    null, LowerMallStyle.shopInteriorStyleForWall(f, 5, x, 6));
        }
        // 念のため通路（roomId < 0）が南側の場合も引き続き null
        f.tiles[5][6] = Floor.Tile.WALL;
        f.tiles[5][7] = Floor.Tile.FLOOR;
        f.roomId[5][7] = -1;
        assertEquals(null, LowerMallStyle.shopInteriorStyleForWall(f, 5, 5, 6));
    }

    @Test
    public void proceduralShopFloorAndWallPixelsAreDistinctAndDeterministic() {
        LowerMallStyle.ShopInteriorStyle[] styles = LowerMallStyle.allShopInteriorStyles();
        float[][] avgFloor = new float[styles.length][3];
        float[][] avgWall = new float[styles.length][3];
        float[] rgbA = new float[3];
        float[] rgbB = new float[3];

        for (int i = 0; i < styles.length; i++) {
            LowerMallStyle.ShopInteriorStyle st = styles[i];
            int samples = 0;
            for (int py = 0; py < LowerMallStyle.SHOP_FLOOR_TEX_SIZE; py += 4) {
                for (int px = 0; px < LowerMallStyle.SHOP_FLOOR_TEX_SIZE; px += 4) {
                    LowerMallStyle.computeShopFloorPixelRgb(st, px, py, 0, rgbA);
                    LowerMallStyle.computeShopFloorPixelRgb(st, px, py, 0, rgbB);
                    assertArrayEquals("Floor pixel generation must be deterministic", rgbA, rgbB, 0.0001f);
                    for (int c = 0; c < 3; c++) {
                        assertTrue(rgbA[c] >= 0f && rgbA[c] <= 1f);
                        avgFloor[i][c] += rgbA[c];
                    }
                    samples++;
                }
            }
            for (int c = 0; c < 3; c++) {
                avgFloor[i][c] /= samples;
            }

            samples = 0;
            for (int fy = 2; fy < LowerMallStyle.SHOP_WALL_FRONT_H - 2; fy += 3) {
                for (int px = 0; px < LowerMallStyle.SHOP_WALL_TEX_W; px += 4) {
                    LowerMallStyle.computeShopWallFrontPixelRgb(st, px, fy, rgbA);
                    for (int c = 0; c < 3; c++) {
                        assertTrue(rgbA[c] >= 0f && rgbA[c] <= 1f);
                        avgWall[i][c] += rgbA[c];
                    }
                    samples++;
                }
            }
            for (int c = 0; c < 3; c++) {
                avgWall[i][c] /= samples;
            }

            // 上部壁紙と巾木の色が区別できること
            LowerMallStyle.computeShopWallFrontPixelRgb(st, 10, 10, rgbA);
            LowerMallStyle.computeShopWallFrontPixelRgb(st, 10, LowerMallStyle.SHOP_WALL_FRONT_H - 3, rgbB);
            float baseDiff = Math.abs(rgbA[0] - rgbB[0]) + Math.abs(rgbA[1] - rgbB[1]) + Math.abs(rgbA[2] - rgbB[2]);
            assertTrue("Wallpaper and baseboard should be distinguishable for " + st.shopType, baseDiff > 0.2f);
        }

        for (int i = 0; i < styles.length; i++) {
            for (int j = i + 1; j < styles.length; j++) {
                float floorDist = Math.abs(avgFloor[i][0] - avgFloor[j][0])
                        + Math.abs(avgFloor[i][1] - avgFloor[j][1])
                        + Math.abs(avgFloor[i][2] - avgFloor[j][2]);
                float wallDist = Math.abs(avgWall[i][0] - avgWall[j][0])
                        + Math.abs(avgWall[i][1] - avgWall[j][1])
                        + Math.abs(avgWall[i][2] - avgWall[j][2]);
                assertTrue("Floor colors should differ between " + styles[i].shopType + " and " + styles[j].shopType,
                        floorDist > 0.05f);
                assertTrue("Wall colors should differ between " + styles[i].shopType + " and " + styles[j].shopType,
                        wallDist > 0.05f);
            }
        }
    }

    @Test
    public void floorTextureKindAndTintWithPreResolvedZoneMatchCoordinateOverloads() {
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

        int[][] points = {{3, 8}, {3, 3}, {9, 3}, {15, 3}};
        int[] floors = {1, 50, 51};
        for (int fn : floors) {
            for (int[] p : points) {
                LowerMallStyle.FloorZone zone = LowerMallStyle.resolveFloorZone(f, p[0], p[1]);
                assertEquals(
                        LowerMallStyle.floorTextureKind(f, fn, p[0], p[1]),
                        LowerMallStyle.floorTextureKind(f, fn, zone));
                assertArrayEquals(
                        LowerMallStyle.floorTint(f, fn, p[0], p[1]),
                        LowerMallStyle.floorTint(f, fn, zone),
                        0f);
            }
        }
        // null zone は CORRIDOR と同等に安全フォールバックする
        assertEquals(LowerMallStyle.FloorTextureKind.MALL,
                LowerMallStyle.floorTextureKind(f, 10, null));
        assertArrayEquals(LowerMallStyle.floorTint(f, 10, LowerMallStyle.FloorZone.CORRIDOR),
                LowerMallStyle.floorTint(f, 10, null), 0f);
    }

    @Test
    public void wallTopTintIsUniformAcrossZonesWithinFloor() {
        // Issue #705: 壁上面はフロア内の全区画で同一色調を返し、店内壁前面寸法と既存壁比率が一致すること
        assertEquals(48, LowerMallStyle.SHOP_WALL_FRONT_H);
        assertEquals(LowerMallStyle.SHOP_WALL_TEX_H,
                LowerMallStyle.SHOP_WALL_TOP_PX + LowerMallStyle.SHOP_WALL_FRONT_H);

        float[] lowerTop = LowerMallStyle.wallTopTint(1);
        assertArrayEquals(LowerMallStyle.wallTint(1, LowerMallStyle.WallZone.DEFAULT_WALL), lowerTop, 0.0001f);
        assertArrayEquals(LowerMallStyle.wallTopTint(50), lowerTop, 0.0001f);

        float[] upperTop = LowerMallStyle.wallTopTint(51);
        assertArrayEquals(LowerMallStyle.wallTint(51, LowerMallStyle.WallZone.DEFAULT_WALL), upperTop, 0.0001f);
        assertArrayEquals(LowerMallStyle.wallTint(51, LowerMallStyle.WallZone.SHOP_FACADE), upperTop, 0.0001f);
        assertArrayEquals(LowerMallStyle.wallTint(51, LowerMallStyle.WallZone.FUNCTIONAL_WALL), upperTop, 0.0001f);
    }

    @Test
    public void shopFloorPatternsKeepPhaseAcrossVariantsAndWrapSeamlessly() {
        // Issue #812: 4店種すべての店内床で、variant 0/1 間の位相が反転せず微細なゆらぎのみに収まり、
        // かつタイル境界をまたいだ座標（負数・SHOP_FLOOR_TEX_SIZE以上）がモジュロラップで連続すること
        int n = LowerMallStyle.SHOP_FLOOR_TEX_SIZE;
        float[] rgb0 = new float[3];
        float[] rgb1 = new float[3];
        float[] rgbWrap = new float[3];

        for (LowerMallStyle.ShopInteriorStyle st : LowerMallStyle.allShopInteriorStyles()) {
            // パターン間隔がタイルサイズを偶数個で割り切れること（市松・縞・板目が境界で反転しない前提）
            assertEquals("Pattern spacing must divide tile size evenly for " + st.shopType,
                    0, n % st.floorPatternSpacing);
            assertEquals("Tile must contain an even number of pattern cells for " + st.shopType,
                    0, (n / st.floorPatternSpacing) % 2);

            for (int py = 0; py < n; py++) {
                for (int px = 0; px < n; px++) {
                    LowerMallStyle.computeShopFloorPixelRgb(st, px, py, 0, rgb0);
                    LowerMallStyle.computeShopFloorPixelRgb(st, px, py, 1, rgb1);
                    for (int c = 0; c < 3; c++) {
                        // grain最大差(0.03) + vShift(0.010) = 0.040 以内であること（位相が反転すればもっと大きくずれる）
                        float diff = Math.abs(rgb0[c] - rgb1[c]);
                        assertTrue("Variant phase mismatch at (" + px + "," + py + ") for " + st.shopType
                                + " channel " + c + " diff=" + diff, diff <= 0.045f);
                    }
                }
            }

            // 境界外座標のモジュロラップ検証（パディング描画・隣接タイル連続性）
            int[][] wrapChecks = {
                {-1, 0, n - 1, 0},
                {n, 0, 0, 0},
                {0, -1, 0, n - 1},
                {0, n, 0, 0},
                {-2, n + 1, n - 2, 1}
            };
            for (int[] w : wrapChecks) {
                LowerMallStyle.computeShopFloorPixelRgb(st, w[0], w[1], 0, rgbWrap);
                LowerMallStyle.computeShopFloorPixelRgb(st, w[2], w[3], 0, rgb0);
                assertArrayEquals("Out-of-range coordinates must wrap modulo tile size for " + st.shopType,
                        rgb0, rgbWrap, 0.0001f);
            }
        }
    }

    @Test
    public void shopInteriorFloorAtlasIncludesWrapPadding() {
        // Issue #812: 店内床アトラスはLinearフィルタのにじみを防ぐため各セル周囲にパディングを持つこと
        com.badlogic.gdx.graphics.TextureData td = Sprites.createShopInteriorFloorAtlasTextureData();
        int stride = LowerMallStyle.SHOP_FLOOR_TEX_SIZE + Sprites.SHOP_FLOOR_ATLAS_PAD * 2;
        assertTrue("Atlas pad must be positive", Sprites.SHOP_FLOOR_ATLAS_PAD >= 1);
        assertEquals(stride * LowerMallStyle.allShopInteriorStyles().length, td.getWidth());
        assertEquals(stride * 2, td.getHeight());
    }

    @Test
    public void verticalSupermarketShelfDetection() {
        // Issue #920: 縦島（縦連続>横連続かつ3以上）だけ縦島用棚で描く
        Floor f = new Floor(FloorType.SUPERMARKET, 20, 16);
        for (int y = 2; y <= 8; y++) { f.tiles[3][y] = Floor.Tile.SHELF; f.tiles[4][y] = Floor.Tile.SHELF; }
        for (int x = 8; x <= 14; x++) { f.tiles[x][3] = Floor.Tile.SHELF; f.tiles[x][4] = Floor.Tile.SHELF; }
        assertTrue(LowerMallStyle.isVerticalSupermarketShelf(f, 3, 5));
        assertTrue(LowerMallStyle.isVerticalSupermarketShelf(f, 4, 2));
        assertFalse(LowerMallStyle.isVerticalSupermarketShelf(f, 10, 3));
        assertFalse(LowerMallStyle.isVerticalSupermarketShelf(f, 3, 10));
        Floor tenant = new Floor(FloorType.TENANT, 20, 16);
        for (int y = 2; y <= 8; y++) tenant.tiles[3][y] = Floor.Tile.SHELF;
        assertFalse(LowerMallStyle.isVerticalSupermarketShelf(tenant, 3, 5));
    }

    @Test
    public void supermarketShelfDetection() {
        // Issue #848: スーパーの横島だけ専用棚、縦島・テナントは対象外
        Floor f = new Floor(FloorType.SUPERMARKET, 20, 16);
        for (int y = 2; y <= 8; y++) { f.tiles[3][y] = Floor.Tile.SHELF; f.tiles[4][y] = Floor.Tile.SHELF; }
        for (int x = 8; x <= 14; x++) { f.tiles[x][3] = Floor.Tile.SHELF; f.tiles[x][4] = Floor.Tile.SHELF; }
        assertTrue(LowerMallStyle.isSupermarketShelf(f, 10, 3));
        assertFalse(LowerMallStyle.isSupermarketShelf(f, 3, 5));
        assertFalse(LowerMallStyle.isSupermarketShelf(f, 3, 10));
        Floor tenant = new Floor(FloorType.TENANT, 20, 16);
        for (int x = 2; x <= 8; x++) tenant.tiles[x][3] = Floor.Tile.SHELF;
        assertFalse(LowerMallStyle.isSupermarketShelf(tenant, 5, 3));
    }
}
