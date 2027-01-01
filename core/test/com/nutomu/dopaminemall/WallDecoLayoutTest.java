package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #244 / #258: 壁デカール（ゲーム機・商品棚・ポスター等）の配置ルールと
 * オブジェクト二重表示防止の単体テスト。
 */
public class WallDecoLayoutTest {

    @Test
    public void islandGameCenterUsesObjectsOnlyWithoutWallDecoFallback() {
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        // 周囲に壁がない開けた区画（島配置）
        f.facilities.add(new FacilityPlacement(Facility.GAME_CENTER, 3, 4, 6, 7));
        f.tiles[3][4] = Floor.Tile.MACHINE;
        f.tiles[5][4] = Floor.Tile.MACHINE;

        int[][] kind = new int[f.w][f.h];
        int[][] slice = new int[f.w][f.h];
        MallScreen.computeWallDeco(f, kind, slice);

        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                assertEquals("Island game center must not place wall deco at (" + x + "," + y + ")",
                        -1, kind[x][y]);
            }
        }
    }

    @Test
    public void wallAdjacentGameCenterUsesDecalOnNorthWallWithoutOverlappingObjects() {
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        for (int x = 3; x <= 6; x++) {
            f.tiles[x][3] = Floor.Tile.WALL;
        }
        assertTrue(FloorGenerator.hasFacilityWallRun(f, 3, 6, 3));
        f.facilities.add(new FacilityPlacement(Facility.GAME_CENTER, 3, 4, 6, 7));

        int[][] kind = new int[f.w][f.h];
        int[][] slice = new int[f.w][f.h];
        MallScreen.computeWallDeco(f, kind, slice);

        for (int x = 3; x <= 6; x++) {
            assertEquals(MallScreen.DECO_GAME_CENTER, kind[x][3]);
            assertEquals(-1, kind[x][4]);
        }
    }

    @Test
    public void supermarketOuterPerimeterWallsNeverReceiveShelfDeco() {
        Floor f = new Floor(FloorType.SUPERMARKET, 14, 12);
        for (int x = 0; x < f.w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][f.h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < f.h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[f.w - 1][y] = Floor.Tile.WALL;
        }

        int[][] kind = new int[f.w][f.h];
        int[][] slice = new int[f.w][f.h];
        MallScreen.computeWallDeco(f, kind, slice);

        for (int x = 0; x < f.w; x++) {
            assertEquals("North outer wall must not have shelf deco", -1, kind[x][0]);
            assertEquals("South outer wall must not have shelf deco", -1, kind[x][f.h - 1]);
        }
        for (int y = 0; y < f.h; y++) {
            assertEquals("West outer wall must not have shelf deco", -1, kind[0][y]);
            assertEquals("East outer wall must not have shelf deco", -1, kind[f.w - 1][y]);
        }
    }

    @Test
    public void shopRoomInteriorNorthWallReceivesShelfDecoAndSkipsFrontFurniture() {
        Floor f = new Floor(FloorType.TENANT, 14, 12);
        for (int x = 0; x < f.w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][f.h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < f.h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[f.w - 1][y] = Floor.Tile.WALL;
        }
        // 店舗区画（部屋）: x=2..9, y=2..7（北壁 y=2、南壁 y=7）
        f.addRoom(2, 2, 9, 7);
        for (int x = 2; x <= 9; x++) {
            f.tiles[x][2] = Floor.Tile.WALL;
            f.tiles[x][7] = Floor.Tile.WALL;
        }
        for (int y = 2; y <= 7; y++) {
            f.tiles[2][y] = Floor.Tile.WALL;
            f.tiles[9][y] = Floor.Tile.WALL;
        }
        // 手前（y=3）に大型家具を配置（Issue #244 の重複禁止）
        f.tiles[4][3] = Floor.Tile.COUNTER;
        f.tiles[5][3] = Floor.Tile.SHELF;
        f.tiles[6][3] = Floor.Tile.MACHINE;

        int[][] kind = new int[f.w][f.h];
        int[][] slice = new int[f.w][f.h];
        MallScreen.computeWallDeco(f, kind, slice);

        // 部屋の内幅北壁（x=3,7,8）は商品棚デカールが付き、手前家具あり（x=4,5,6）と左右端壁（x=2,9）は付かない
        assertEquals(-1, kind[2][2]);
        assertEquals(MallScreen.DECO_SUPERMARKET, kind[3][2]);
        assertEquals(-1, kind[4][2]);
        assertEquals(-1, kind[5][2]);
        assertEquals(-1, kind[6][2]);
        assertEquals(MallScreen.DECO_SUPERMARKET, kind[7][2]);
        assertEquals(MallScreen.DECO_SUPERMARKET, kind[8][2]);
        assertEquals(-1, kind[9][2]);

        // 通路側外壁（部屋の南壁 y=7）およびマップ外周壁（y=0）には商品棚デカールを置かない
        for (int x = 2; x <= 9; x++) {
            assertEquals("Corridor-facing south wall must not have shelf deco", -1, kind[x][7]);
            assertEquals("Outer perimeter north wall must not have shelf deco", -1, kind[x][0]);
        }
    }

    @Test
    public void outerPerimeterWallDecalsUsePostersAndSignsOnly() {
        int outerDecalCount = 0;
        for (int floorNum = 1; floorNum <= 30; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 2000L + floorNum * 53L);
            int[][] decoKind = new int[f.w][f.h];
            int[][] decoSlice = new int[f.w][f.h];
            int[][] decalKind = new int[f.w][f.h];
            MallScreen.computeWallDeco(f, decoKind, decoSlice);
            MallScreen.computeWallDecals(f, decoKind, decalKind);

            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    int decal = decalKind[x][y];
                    if (decal >= 0 && MallScreen.isOuterPerimeterWall(f, x, y)) {
                        outerDecalCount++;
                        assertTrue("Outer perimeter wall decal must be POSTER or SIGN, got " + decal,
                                decal == MallScreen.DECAL_POSTER || decal == MallScreen.DECAL_SIGN);
                    }
                }
            }
        }
        assertTrue("Expected at least one outer perimeter poster/sign decal across 30 floors",
                outerDecalCount > 0);
    }

    @Test
    public void randomWallDecalsOnlyPlaceAllowedKinds() {
        // Issue #814 / #822: 扉・シャッターの壁デカールは削除済み。
        // ランダム配置・店種別配置を含む全壁デカールが許可された種類のみであること。
        int checkedDecalCount = 0;
        for (int floorNum = 1; floorNum <= 60; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 3000L + floorNum * 41L);
            int[][] decoKind = new int[f.w][f.h];
            int[][] decoSlice = new int[f.w][f.h];
            int[][] decalKind = new int[f.w][f.h];
            MallScreen.computeWallDeco(f, decoKind, decoSlice);
            MallScreen.computeWallDecals(f, decoKind, decalKind);

            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    int decal = decalKind[x][y];
                    if (decal >= 0) {
                        checkedDecalCount++;
                        assertTrue("Wall decal kind must be in allowed range [0.."
                                        + MallScreen.DECAL_POSTER_BOOKSTORE + "], got " + decal
                                        + " on floor " + floorNum + " at (" + x + "," + y + ")",
                                decal == MallScreen.DECAL_POSTER
                                        || decal == MallScreen.DECAL_SIGN
                                        || decal == MallScreen.DECAL_WINDOW
                                        || decal == MallScreen.DECAL_WINDOW_BOUTIQUE
                                        || decal == MallScreen.DECAL_WINDOW_CAFE
                                        || decal == MallScreen.DECAL_WINDOW_BOOKSTORE
                                        || decal == MallScreen.DECAL_SIGN_BOUTIQUE
                                        || decal == MallScreen.DECAL_SIGN_GENERAL
                                        || decal == MallScreen.DECAL_SIGN_CAFE
                                        || decal == MallScreen.DECAL_SIGN_BOOKSTORE
                                        || decal == MallScreen.DECAL_POSTER_BOUTIQUE
                                        || decal == MallScreen.DECAL_POSTER_GENERAL
                                        || decal == MallScreen.DECAL_POSTER_CAFE
                                        || decal == MallScreen.DECAL_POSTER_BOOKSTORE);
                    }
                }
            }
        }
        assertTrue("Expected wall decals to be placed across generated floors", checkedDecalCount > 0);
    }

    @Test
    public void generatedFloorsNeverOverlapWallDecoWithFrontFurnitureOrNonWalls() {
        int tenantShelfCount = 0;
        for (int floorNum = 1; floorNum <= 25; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 1000L + floorNum * 37L);
            int[][] kind = new int[f.w][f.h];
            int[][] slice = new int[f.w][f.h];
            MallScreen.computeWallDeco(f, kind, slice);

            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    if (kind[x][y] >= 0) {
                        assertEquals("Wall deco must only be placed on WALL tiles",
                                Floor.Tile.WALL, f.tiles[x][y]);
                        if (y + 1 < f.h) {
                            assertFalse("Wall deco must not overlap front tall furniture at (" + x + "," + (y + 1) + ")",
                                    MallScreen.isTallWallFrontFurniture(f.tiles[x][y + 1]));
                        }
                        if (kind[x][y] == MallScreen.DECO_SUPERMARKET) {
                            assertFalse("Shelf deco must never be placed on outer perimeter wall (" + x + "," + y + ")",
                                    MallScreen.isOuterPerimeterWall(f, x, y));
                            assertTrue("Shelf deco must face an interior shop room (" + x + "," + y + ")",
                                    y + 1 < f.h && f.roomId[x][y + 1] >= 0 && !f.isInBossRoom(x, y + 1));
                            tenantShelfCount++;
                        }
                    }
                }
            }
            for (FacilityPlacement p : f.facilities) {
                if (p.kind == Facility.GAME_CENTER
                        && FloorGenerator.hasFacilityWallRun(f, p.x0, p.x1, p.y0 - 1)) {
                    for (int x = p.x0; x <= p.x1; x++) {
                        assertFalse("Wall-adjacent GAME_CENTER must not place MACHINE on y0",
                                f.tiles[x][p.y0] == Floor.Tile.MACHINE);
                    }
                }
            }
        }
        assertTrue("Expected shop room interior shelf wall deco on generated tenant floors",
                tenantShelfCount > 0);
    }

    @Test
    public void lowerMallTenantInteriorWallSkipsSupermarketShelfDecoOnly() {
        assertFalse(MallScreen.shouldDrawWallDeco(null, -1));
        assertTrue(MallScreen.shouldDrawWallDeco(null, MallScreen.DECO_SUPERMARKET));
        assertTrue(MallScreen.shouldDrawWallDeco(null, MallScreen.DECO_GAME_CENTER));

        for (LowerMallStyle.ShopInteriorStyle style : LowerMallStyle.allShopInteriorStyles()) {
            assertFalse("No deco should not draw for " + style.shopType,
                    MallScreen.shouldDrawWallDeco(style, -1));
            assertFalse("Lower-mall tenant wall must skip DECO_SUPERMARKET for " + style.shopType,
                    MallScreen.shouldDrawWallDeco(style, MallScreen.DECO_SUPERMARKET));
            assertTrue("Non-supermarket deco must still draw for " + style.shopType,
                    MallScreen.shouldDrawWallDeco(style, MallScreen.DECO_GAME_CENTER));
        }
    }

    @Test
    public void bossExitRoomNorthWallNeverReceivesShelfDecoOrDecal() {
        // Issue #805: 奥の小部屋の内側タイルにも roomId が入るため、
        // isInBossExitRoom 除外がないと北側内壁に商品棚デカールが付いてしまう。
        int exitRooms = 0;
        int[] bossFloors = {10, 20, 30, 40, 50, 60, 65, 70, 75, 80, 85, 90};
        for (int floorNum : bossFloors) {
            for (long seed = 1; seed <= 4; seed++) {
                Floor f = FloorGenerator.generate(floorNum, seed * 7919L + floorNum);
                if (!f.hasBossExitRoom) {
                    continue;
                }
                exitRooms++;
                int[][] kind = new int[f.w][f.h];
                int[][] slice = new int[f.w][f.h];
                int[][] decalKind = new int[f.w][f.h];
                MallScreen.computeWallDeco(f, kind, slice);
                MallScreen.computeWallDecals(f, kind, decalKind);
                for (int x = 0; x < f.w; x++) {
                    for (int y = 0; y + 1 < f.h; y++) {
                        if (f.isInBossExitRoom(x, y + 1)) {
                            assertEquals("Boss exit room north wall must not have shelf deco at ("
                                    + x + "," + y + ") floor " + floorNum, -1, kind[x][y]);
                            assertEquals("Boss exit room north wall must not have wall decal at ("
                                    + x + "," + y + ") floor " + floorNum, -1, decalKind[x][y]);
                        }
                    }
                }
            }
        }
        assertTrue("Expected at least one boss exit room across boss floors", exitRooms > 0);
    }
}
