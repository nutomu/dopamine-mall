package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #813 第2弾: ゲームセンター専用筐体3種（クレーン／メダル／プリクラ）の
 * 配置と、専用部屋の面積拡大＋従来サイズへのフォールバックの単体テスト。
 */
public class GameCenterLayoutTest {

    private static final String[] CABINET_KEYS = {
        "gamecenter_crane", "gamecenter_medal", "gamecenter_purikura"
    };

    /** 壁で囲まれた部屋（内寸 iw×ih）を持つフロアを作り、南壁中央にドアを開ける。 */
    private static Floor floorWithRoom(int iw, int ih) {
        Floor f = new Floor(FloorType.TENANT, iw + 8, ih + 8);
        int x0 = 3;
        int y0 = 3;
        int x1 = x0 + iw + 1;
        int y1 = y0 + ih + 1;
        for (int x = x0; x <= x1; x++) {
            f.tiles[x][y0] = Floor.Tile.WALL;
            f.tiles[x][y1] = Floor.Tile.WALL;
        }
        for (int y = y0; y <= y1; y++) {
            f.tiles[x0][y] = Floor.Tile.WALL;
            f.tiles[x1][y] = Floor.Tile.WALL;
        }
        int dx = x0 + 1 + iw / 2;
        f.tiles[dx][y1] = Floor.Tile.FLOOR;
        f.doors[dx][y1] = true;
        int rid = f.addRoom(x0, y0, x1, y1);
        RoomInfo room = new RoomInfo(rid, x0, y0, x1, y1, 1, false);
        room.facility = Facility.GAME_CENTER;
        f.rooms.add(room);
        f.startX = 0;
        f.startY = 0;
        f.escX = 1;
        f.escY = 0;
        f.stairX = 2;
        f.stairY = 0;
        return f;
    }

    private static Set<String> cabinetKeysIn(Floor f, int x0, int y0, int x1, int y1) {
        Set<String> keys = new HashSet<String>();
        for (Floor.SpanningSprite s : f.spanningSprites) {
            if (s.spriteKey.startsWith("gamecenter_")
                    && s.x >= x0 && s.x <= x1 && s.y >= y0 && s.y <= y1) {
                keys.add(s.spriteKey);
                assertEquals("cabinet must occupy 1 tile wide", 1, s.tileW);
                assertEquals("cabinet must occupy 1 tile high", 1, s.tileH);
                assertTrue("cabinet must be solid", s.solid);
            }
        }
        return keys;
    }

    private static int countMachines(Floor f, int x0, int y0, int x1, int y1) {
        int n = 0;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (f.tiles[x][y] == Floor.Tile.MACHINE) {
                    n++;
                }
            }
        }
        return n;
    }

    /** 部屋内の通行可能タイル（オブジェクト占有含む）が1連結成分か BFS で確認する。 */
    private static void assertInteriorConnected(Floor f, int x0, int y0, int x1, int y1) {
        int total = 0;
        int sx = -1;
        int sy = -1;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (f.isWalkable(x, y)) {
                    total++;
                    if (sx < 0) {
                        sx = x;
                        sy = y;
                    }
                }
            }
        }
        assertTrue("room must have walkable tiles", total > 0);
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        boolean[][] vis = new boolean[w][h];
        int[] qx = new int[w * h];
        int[] qy = new int[w * h];
        int head = 0;
        int tail = 0;
        vis[sx - x0][sy - y0] = true;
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
                if (nx < x0 || nx > x1 || ny < y0 || ny > y1 || vis[nx - x0][ny - y0]) {
                    continue;
                }
                if (!f.isWalkable(nx, ny)) {
                    continue;
                }
                vis[nx - x0][ny - y0] = true;
                qx[tail] = nx;
                qy[tail] = ny;
                tail++;
            }
        }
        assertEquals("all walkable tiles in room must be connected", total, tail);
    }

    private static void assertNothingNearDoor(Floor f, int x0, int y0, int x1, int y1) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                boolean occupied = f.tiles[x][y] == Floor.Tile.MACHINE || f.isBlockedByObject(x, y);
                if (!occupied) {
                    continue;
                }
                assertFalse("nothing on door at (" + x + "," + y + ")", f.doors[x][y]);
                int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] d : dirs) {
                    int nx = x + d[0];
                    int ny = y + d[1];
                    if (f.inBounds(nx, ny)) {
                        assertFalse("nothing next to door at (" + x + "," + y + ")",
                                f.doors[nx][ny]);
                    }
                }
            }
        }
    }

    @Test
    public void largeRoomPlacesAllThreeCabinetsMixedWithArcadeMachines() {
        // 専用大部屋相当（内寸10×7）とテナント標準（内寸6×5）の両方で3種そろうこと。
        int[][] sizes = {{10, 7}, {12, 8}, {8, 6}, {6, 5}};
        for (int[] size : sizes) {
            for (long seed = 1; seed <= 8; seed++) {
                Floor f = floorWithRoom(size[0], size[1]);
                int x0 = 4;
                int y0 = 4;
                int x1 = x0 + size[0] - 1;
                int y1 = y0 + size[1] - 1;
                FloorGenerator.decorateGameCenterInterior(f, x0, y0, x1, y1, new Random(seed));
                Set<String> keys = cabinetKeysIn(f, x0, y0, x1, y1);
                for (String key : CABINET_KEYS) {
                    assertTrue(key + " must be placed in " + size[0] + "x" + size[1]
                            + " room (seed " + seed + ")", keys.contains(key));
                }
                assertTrue("arcade MACHINEs must be mixed in " + size[0] + "x" + size[1],
                        countMachines(f, x0, y0, x1, y1) > 0);
                assertNothingNearDoor(f, x0, y0, x1, y1);
                assertInteriorConnected(f, x0, y0, x1, y1);
                // 北壁沿いにポスター用の空きが2マス以上残ること。
                int openNorth = 0;
                for (int x = x0; x <= x1; x++) {
                    if (f.tiles[x][y0] == Floor.Tile.FLOOR && !f.isBlockedByObject(x, y0)) {
                        openNorth++;
                    }
                }
                assertTrue("north wall must keep poster gaps in " + size[0] + "x" + size[1],
                        openNorth >= 2);
                // 南端の通路行と島の東西通路（内側両端列）は通行可能に保たれること。
                for (int x = x0; x <= x1; x++) {
                    assertTrue("south aisle must be walkable at (" + x + "," + y1 + ")",
                            f.isWalkable(x, y1));
                }
                for (int y = y0 + 2; y <= y1 - 1; y += 2) {
                    assertTrue("west aisle must be walkable at (" + x0 + "," + y + ")",
                            f.isWalkable(x0, y));
                    assertTrue("east aisle must be walkable at (" + x1 + "," + y + ")",
                            f.isWalkable(x1, y));
                }
            }
        }
    }

    @Test
    public void smallRoomFallsBackToArcadeMachinesOnly() {
        // 従来の専用小部屋相当（内寸4..6×3..4）では専用筐体を置かず MACHINE のみ。
        int[][] sizes = {{4, 3}, {5, 4}, {6, 4}, {6, 3}};
        for (int[] size : sizes) {
            for (long seed = 1; seed <= 8; seed++) {
                Floor f = floorWithRoom(size[0], size[1]);
                int x0 = 4;
                int y0 = 4;
                int x1 = x0 + size[0] - 1;
                int y1 = y0 + size[1] - 1;
                FloorGenerator.decorateGameCenterInterior(f, x0, y0, x1, y1, new Random(seed));
                assertTrue("small room " + size[0] + "x" + size[1] + " must not place cabinets",
                        cabinetKeysIn(f, x0, y0, x1, y1).isEmpty());
                assertTrue("small room must still place MACHINEs",
                        countMachines(f, x0, y0, x1, y1) > 0);
                assertNothingNearDoor(f, x0, y0, x1, y1);
                assertInteriorConnected(f, x0, y0, x1, y1);
            }
        }
    }

    @Test
    public void cabinetDisplayHeightIsCappedAtOnePointOneFiveTiles() {
        for (String key : CABINET_KEYS) {
            assertEquals(key + " height cap", 1.15f,
                    MallScreen.spanningSpriteMaxHeightFactor(key), 0.001f);
        }
    }

    @Test
    public void dedicatedGameCenterRoomIsMuchLargerThanConventional() {
        // 開けたフロアでは内寸8..12×6..8（面積48..96、従来12..24の平均約4倍）が置けること。
        int placed = 0;
        int large = 0;
        for (long seed = 1; seed <= 20; seed++) {
            Floor f = new Floor(FloorType.SUPERMARKET, 44, 30);
            for (int x = 0; x < f.w; x++) {
                f.tiles[x][0] = Floor.Tile.WALL;
                f.tiles[x][f.h - 1] = Floor.Tile.WALL;
            }
            for (int y = 0; y < f.h; y++) {
                f.tiles[0][y] = Floor.Tile.WALL;
                f.tiles[f.w - 1][y] = Floor.Tile.WALL;
            }
            f.startX = 2;
            f.startY = 2;
            f.escX = 41;
            f.escY = 2;
            f.stairX = 41;
            f.stairY = 3;
            FloorGenerator.placeDedicatedFacilityRoom(f, Facility.GAME_CENTER, new Random(seed));
            assertEquals("dedicated room must be placed on open floor (seed " + seed + ")",
                    1, f.facilities.size());
            FacilityPlacement p = f.facilities.get(0);
            int iw = p.x1 - p.x0 + 1;
            int ih = p.y1 - p.y0 + 1;
            placed++;
            if (iw >= 8 && iw <= 12 && ih >= 6 && ih <= 8) {
                large++;
                assertTrue("large room area must be at least double the conventional max",
                        iw * ih >= 48);
                // 大部屋には専用筐体3種が入っていること。
                assertEquals("large dedicated room must contain all cabinets",
                        3, cabinetKeysIn(f, p.x0, p.y0, p.x1, p.y1).size());
                assertInteriorConnected(f, p.x0, p.y0, p.x1, p.y1);
                assertNothingNearDoor(f, p.x0, p.y0, p.x1, p.y1);
            }
        }
        assertEquals(20, placed);
        assertTrue("most dedicated game centers on open floor must be large, got " + large,
                large >= 15);
    }

    @Test
    public void dedicatedGameCenterFallsBackToConventionalSizeWhenLargeDoesNotFit() {
        // 大部屋（外寸10×8以上＋外側1マス余裕）が入らない狭い空き地でも、
        // 従来サイズ（内寸4..6×3..4）へフォールバックして置けること。
        int placed = 0;
        for (long seed = 1; seed <= 40; seed++) {
            Floor f = new Floor(FloorType.SUPERMARKET, 22, 15);
            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    f.tiles[x][y] = Floor.Tile.WALL;
                }
            }
            // 空き地は12×8だけ（大部屋は外寸＋余裕で12×10以上要るため入らない）。
            for (int x = 2; x <= 13; x++) {
                for (int y = 2; y <= 9; y++) {
                    f.tiles[x][y] = Floor.Tile.FLOOR;
                }
            }
            f.startX = 20;
            f.startY = 13;
            f.escX = 20;
            f.escY = 12;
            f.stairX = 19;
            f.stairY = 13;
            FloorGenerator.placeDedicatedFacilityRoom(f, Facility.GAME_CENTER, new Random(seed));
            if (!f.facilities.isEmpty()) {
                placed++;
                FacilityPlacement p = f.facilities.get(0);
                int iw = p.x1 - p.x0 + 1;
                int ih = p.y1 - p.y0 + 1;
                assertTrue("fallback room must be conventional width, got " + iw,
                        iw >= 4 && iw <= 6);
                assertTrue("fallback room must be conventional height, got " + ih,
                        ih >= 3 && ih <= 4);
                assertTrue("fallback small room must not place cabinets",
                        cabinetKeysIn(f, p.x0, p.y0, p.x1, p.y1).isEmpty());
                assertTrue("fallback room must place MACHINEs",
                        countMachines(f, p.x0, p.y0, p.x1, p.y1) > 0);
            }
        }
        assertTrue("fallback must place the room in most seeds, got " + placed + "/40",
                placed >= 20);
    }

    @Test
    public void generatedGameCentersKeepCabinetsConnectedAndClearOfDoors() {
        int gameCenters = 0;
        int withCabinets = 0;
        int largeRooms = 0;
        for (int floorNum = 1; floorNum <= 45; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 5000L + floorNum * 67L);
            for (FacilityPlacement p : f.facilities) {
                if (p.kind != Facility.GAME_CENTER) {
                    continue;
                }
                gameCenters++;
                int iw = p.x1 - p.x0 + 1;
                int ih = p.y1 - p.y0 + 1;
                Set<String> keys = cabinetKeysIn(f, p.x0, p.y0, p.x1, p.y1);
                if (iw >= 6 && ih >= 5) {
                    largeRooms++;
                    assertEquals("large generated room " + iw + "x" + ih
                            + " must contain all 3 cabinets on floor " + floorNum,
                            3, keys.size());
                } else {
                    assertTrue("small generated room must not contain cabinets on floor "
                            + floorNum, keys.isEmpty());
                }
                if (!keys.isEmpty()) {
                    withCabinets++;
                }
                assertTrue("generated game center must place MACHINEs on floor " + floorNum,
                        countMachines(f, p.x0, p.y0, p.x1, p.y1) > 0);
                assertNothingNearDoor(f, p.x0, p.y0, p.x1, p.y1);
                assertInteriorConnected(f, p.x0, p.y0, p.x1, p.y1);
            }
        }
        assertTrue("expected game centers across 45 floors", gameCenters > 0);
        assertTrue("expected large game center rooms across 45 floors", largeRooms > 0);
        assertTrue("expected game centers with cabinets across 45 floors", withCabinets > 0);
    }

    @Test
    public void northWallKeepsMinOpenPosterGapsWhenGapPhaseOverlapsDoor() {
        // Issue #853 再現ケース: 15F/4515090 と 20F/719961 で
        // dx == gapPhase と isNearDoor が重なり、北壁空きマスが minOpenNorth(2) を割っていた。
        int[] floors = {15, 20};
        long[] seeds = {4515090L, 719961L};
        for (int i = 0; i < floors.length; i++) {
            Floor f = FloorGenerator.generate(floors[i], seeds[i]);
            boolean found = false;
            for (FacilityPlacement p : f.facilities) {
                if (p.kind != Facility.GAME_CENTER) {
                    continue;
                }
                found = true;
                int w = p.x1 - p.x0 + 1;
                int minOpenNorth = (w >= 5) ? 2 : (w >= 3 ? 1 : 0);
                int openNorth = 0;
                for (int x = p.x0; x <= p.x1; x++) {
                    if (f.tiles[x][p.y0] == Floor.Tile.FLOOR && !f.isBlockedByObject(x, p.y0)) {
                        openNorth++;
                    }
                }
                assertTrue("north wall open tiles must be >= " + minOpenNorth
                        + " on " + floors[i] + "F seed=" + seeds[i]
                        + " (actual=" + openNorth + ", w=" + w + ")",
                        openNorth >= minOpenNorth);
            }
            assertTrue("expected GAME_CENTER on " + floors[i] + "F seed=" + seeds[i], found);
        }
    }
}
