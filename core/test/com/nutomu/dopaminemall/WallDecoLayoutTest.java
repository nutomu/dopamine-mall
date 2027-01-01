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
    public void gameCenterUsesNormalWallWithPostersAndPlacesArcadeMachines() {
        // Issue #813 Phase 1: 北壁にセット絵デカールを貼らず、通常壁紙＋ポスター＋実オブジェクト配置にする。
        Floor f = new Floor(FloorType.TENANT, 14, 12);
        for (int x = 2; x <= 8; x++) {
            f.tiles[x][2] = Floor.Tile.WALL;
            f.tiles[x][7] = Floor.Tile.WALL;
        }
        for (int y = 2; y <= 7; y++) {
            f.tiles[2][y] = Floor.Tile.WALL;
            f.tiles[8][y] = Floor.Tile.WALL;
        }
        f.tiles[5][7] = Floor.Tile.FLOOR;
        f.doors[5][7] = true;
        int rid = f.addRoom(2, 2, 8, 7);
        RoomInfo room = new RoomInfo(rid, 2, 2, 8, 7, 1, false);
        room.facility = Facility.GAME_CENTER;
        f.rooms.add(room);
        FloorGenerator.decorateGameCenterInterior(f, 3, 3, 7, 6, new java.util.Random(42L));
        f.facilities.add(new FacilityPlacement(Facility.GAME_CENTER, 3, 3, 7, 6, rid));

        int[][] kind = new int[f.w][f.h];
        int[][] slice = new int[f.w][f.h];
        int[][] decalKind = new int[f.w][f.h];
        MallScreen.computeWallDeco(f, kind, slice);
        MallScreen.computeWallDecals(f, kind, decalKind);

        int northWallMachines = 0;
        int islandMachines = 0;
        int northPosters = 0;
        for (int x = 3; x <= 7; x++) {
            assertEquals("Game center north wall must not have set wall deco", -1, kind[x][2]);
            if (f.tiles[x][3] == Floor.Tile.MACHINE) {
                northWallMachines++;
            }
            if (decalKind[x][2] == MallScreen.DECAL_POSTER) {
                northPosters++;
            }
        }
        for (int x = 4; x <= 6; x++) {
            if (f.tiles[x][5] == Floor.Tile.MACHINE) {
                islandMachines++;
            }
        }
        assertTrue("Expected arcade machines along north wall", northWallMachines > 0);
        assertTrue("Expected arcade machines in central island", islandMachines > 0);
        assertTrue("Expected poster decal(s) on game center north wall", northPosters > 0);

        // 島の外周1マス（y=4, y=6, x=3(y>=4), x=7(y>=4)）とドア前(5,6)が通行可能であること
        for (int x = 3; x <= 7; x++) {
            assertTrue("North aisle around island must be walkable at (" + x + ",4)", f.tiles[x][4].isWalkable());
            assertTrue("South aisle around island must be walkable at (" + x + ",6)", f.tiles[x][6].isWalkable());
        }
        assertTrue("West aisle around island must be walkable at (3,5)", f.tiles[3][5].isWalkable());
        assertTrue("East aisle around island must be walkable at (7,5)", f.tiles[7][5].isWalkable());
        assertTrue("Tile in front of door must be walkable", f.tiles[5][6].isWalkable());
    }

    @Test
    public void generatedGameCentersAlwaysHaveMachinesPostersAndConnectedWalkablePaths() {
        // Issue #813 Phase 1: 複数シードでゲームセンター生成を検証し、筐体配置・北壁ポスター・動線連結性を確認する。
        int gameCenterCount = 0;
        int islandGameCenterCount = 0;
        for (int floorNum = 1; floorNum <= 45; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 5000L + floorNum * 67L);
            int[][] kind = new int[f.w][f.h];
            int[][] slice = new int[f.w][f.h];
            int[][] decalKind = new int[f.w][f.h];
            MallScreen.computeWallDeco(f, kind, slice);
            MallScreen.computeWallDecals(f, kind, decalKind);

            for (FacilityPlacement p : f.facilities) {
                if (p.kind != Facility.GAME_CENTER) {
                    continue;
                }
                gameCenterCount++;
                int machines = 0;
                int islandMachines = 0;
                int walkableCount = 0;
                int sx = -1;
                int sy = -1;
                for (int x = p.x0; x <= p.x1; x++) {
                    if (p.y0 - 1 >= 0) {
                        assertEquals("GAME_CENTER north wall must not have wall deco",
                                -1, kind[x][p.y0 - 1]);
                    }
                    for (int y = p.y0; y <= p.y1; y++) {
                        if (f.tiles[x][y] == Floor.Tile.MACHINE) {
                            machines++;
                            if (x > p.x0 && x < p.x1 && y > p.y0 && y < p.y1) {
                                islandMachines++;
                            }
                            // ドア前には置かない
                            assertFalse("MACHINE must not be on door", f.doors[x][y]);
                            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                            for (int[] d : dirs) {
                                int nx = x + d[0];
                                int ny = y + d[1];
                                if (f.inBounds(nx, ny)) {
                                    assertFalse("MACHINE must not block door at (" + x + "," + y + ")",
                                            f.doors[nx][ny]);
                                }
                            }
                        } else if (f.tiles[x][y].isWalkable()) {
                            walkableCount++;
                            if (sx < 0) {
                                sx = x;
                                sy = y;
                            }
                        }
                    }
                }
                assertTrue("GAME_CENTER must place at least 1 MACHINE on floor " + floorNum, machines > 0);
                if (p.x1 - p.x0 + 1 >= 4 && p.y1 - p.y0 + 1 >= 4) {
                    islandGameCenterCount++;
                    assertTrue("GAME_CENTER >=4x4 should place island MACHINEs on floor " + floorNum,
                            islandMachines > 0);
                }
                // 部屋内通行可能タイルの連結性を BFS で検証
                assertTrue("GAME_CENTER must have walkable tiles", walkableCount > 0);
                int w = p.x1 - p.x0 + 1;
                int h = p.y1 - p.y0 + 1;
                boolean[][] vis = new boolean[w][h];
                int[] qx = new int[w * h];
                int[] qy = new int[w * h];
                int head = 0;
                int tail = 0;
                vis[sx - p.x0][sy - p.y0] = true;
                qx[tail] = sx;
                qy[tail] = sy;
                tail++;
                int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                while (head < tail) {
                    int cx = qx[head];
                    int cy = qy[head];
                    head++;
                    for (int[] d : dirs) {
                        int nx = cx + d[0];
                        int ny = cy + d[1];
                        if (nx < p.x0 || nx > p.x1 || ny < p.y0 || ny > p.y1) {
                            continue;
                        }
                        if (vis[nx - p.x0][ny - p.y0] || !f.tiles[nx][ny].isWalkable()) {
                            continue;
                        }
                        vis[nx - p.x0][ny - p.y0] = true;
                        qx[tail] = nx;
                        qy[tail] = ny;
                        tail++;
                    }
                }
                assertEquals("All walkable tiles in GAME_CENTER must remain connected on floor " + floorNum,
                        walkableCount, tail);
            }
        }
        assertTrue("Expected GAME_CENTER rooms across 45 floors", gameCenterCount > 0);
        assertTrue("Expected at least one >=4x4 GAME_CENTER with island placement", islandGameCenterCount > 0);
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

        }
        assertTrue("Expected shop room interior shelf wall deco on generated tenant floors",
                tenantShelfCount > 0);
    }

    @Test
    public void lowerMallTenantInteriorWallSkipsSupermarketShelfDecoOnly() {
        assertFalse(MallScreen.shouldDrawWallDeco(null, -1));
        assertTrue(MallScreen.shouldDrawWallDeco(null, MallScreen.DECO_SUPERMARKET));

        for (LowerMallStyle.ShopInteriorStyle style : LowerMallStyle.allShopInteriorStyles()) {
            assertFalse("No deco should not draw for " + style.shopType,
                    MallScreen.shouldDrawWallDeco(style, -1));
            assertFalse("Lower-mall tenant wall must skip DECO_SUPERMARKET for " + style.shopType,
                    MallScreen.shouldDrawWallDeco(style, MallScreen.DECO_SUPERMARKET));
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

    @Test
    public void generalWallDecalsSkipWallsNorthOfSpanningSprites() {
        // Issue #849: 一般壁デカール候補ループも isBlockedByObject(x, y + 1) を除外する。
        Floor f = new Floor(FloorType.TENANT, 10, 6);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = Floor.Tile.WALL;
            }
        }
        // 南側 y=2 を床にし、その全てを solid な SpanningSprite で塞ぐ。
        for (int x = 1; x <= 8; x++) {
            f.tiles[x][2] = Floor.Tile.FLOOR;
        }
        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("supermarket_fridge", 1, 2, 4, 1, true)));
        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("toilet_sink", 5, 2, 4, 1, true)));

        int[][] decoKind = new int[f.w][f.h];
        int[][] decalKind = new int[f.w][f.h];
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                decoKind[x][y] = -1;
            }
        }
        MallScreen.computeWallDecals(f, decoKind, decalKind);

        for (int x = 1; x <= 8; x++) {
            assertTrue(f.isBlockedByObject(x, 2));
            assertEquals("General wall decal must not be placed behind SpanningSprite at (" + x + ",1)",
                    -1, decalKind[x][1]);
        }

        // 生成フロア上でも SpanningSprite の直北壁にデカールが配置されないことを検証する。
        int blockedWallChecks = 0;
        for (int floorNum = 1; floorNum <= 30; floorNum++) {
            Floor gen = FloorGenerator.generate(floorNum, 4000L + floorNum * 59L);
            int[][] gDeco = new int[gen.w][gen.h];
            int[][] gSlice = new int[gen.w][gen.h];
            int[][] gDecal = new int[gen.w][gen.h];
            MallScreen.computeWallDeco(gen, gDeco, gSlice);
            MallScreen.computeWallDecals(gen, gDeco, gDecal);
            for (int x = 0; x < gen.w; x++) {
                for (int y = 0; y + 1 < gen.h; y++) {
                    if (gen.isBlockedByObject(x, y + 1)) {
                        blockedWallChecks++;
                        assertEquals("Wall decal must not overlap SpanningSprite on floor " + floorNum
                                        + " at (" + x + "," + y + ")",
                                -1, gDecal[x][y]);
                    }
                }
            }
        }
        assertTrue("Expected SpanningSprite tiles across generated floors", blockedWallChecks > 0);
    }
}
