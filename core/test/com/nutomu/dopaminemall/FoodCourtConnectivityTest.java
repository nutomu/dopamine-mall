package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #880: フードコート（{@link Facility#FOOD_COURT}）の家具配置
 * ({@link FloorGenerator#decorateFacilityInterior}) でテーブル・椅子により
 * 部屋内の4方向連結性が分断されないことを検証する。
 */
public class FoodCourtConnectivityTest {

    /**
     * 部屋内側 (x0..x1, y0..y1) の歩行可能タイルがすべて1つの4方向連結成分になっていることを検証する。
     */
    private static void assertInterior4DirConnected(Floor f, int x0, int y0, int x1, int y1,
            String context) {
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
        assertTrue(context + ": walkable interior tiles must be >= 2", total >= 2);
        boolean[][] seen = new boolean[f.w][f.h];
        List<int[]> stack = new ArrayList<int[]>();
        stack.add(new int[]{sx, sy});
        seen[sx][sy] = true;
        int reached = 0;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] cur = stack.remove(stack.size() - 1);
            reached++;
            for (int i = 0; i < dirs.length; i++) {
                int nx = cur[0] + dirs[i][0];
                int ny = cur[1] + dirs[i][1];
                if (nx < x0 || nx > x1 || ny < y0 || ny > y1 || seen[nx][ny]) {
                    continue;
                }
                if (!f.isWalkable(nx, ny)) {
                    continue;
                }
                seen[nx][ny] = true;
                stack.add(new int[]{nx, ny});
            }
        }
        assertEquals(context + ": all walkable interior tiles must be 4-dir connected",
                total, reached);
    }

    /** 外周壁＋指定位置のドア1か所を持つテスト用小部屋を作成する。内側は (2..w-3, 2..h-3)。 */
    private static Floor makeRoomWithDoor(int w, int h, int doorX, int doorY) {
        Floor f = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                boolean inside = x >= 2 && x <= w - 3 && y >= 2 && y <= h - 3;
                f.tiles[x][y] = inside ? Floor.Tile.FLOOR : Floor.Tile.WALL;
            }
        }
        f.tiles[doorX][doorY] = Floor.Tile.FLOOR;
        f.doors[doorX][doorY] = true;
        f.startX = 0;
        f.startY = 0;
        f.escX = 0;
        f.escY = h - 1;
        f.stairX = w - 1;
        f.stairY = 0;
        return f;
    }

    @Test
    public void regressionSeedsKeepFoodCourtFourDirConnected() {
        int[] floors = {12, 72, 54};
        long[] seeds = {10000307L, 16000487L, 23100700L};
        for (int i = 0; i < floors.length; i++) {
            Floor f = FloorGenerator.generate(floors[i], seeds[i]);
            int foodCourts = 0;
            for (FacilityPlacement fp : f.facilities) {
                if (fp.kind == Facility.FOOD_COURT) {
                    foodCourts++;
                    assertInterior4DirConnected(f, fp.x0, fp.y0, fp.x1, fp.y1,
                            floors[i] + "F seed=" + seeds[i]);
                }
            }
            assertTrue("Expected FOOD_COURT on " + floors[i] + "F seed=" + seeds[i],
                    foodCourts > 0);
        }
    }

    @Test
    public void multiFloorSweepKeepsAllFoodCourtsConnectedAndPopulated() {
        int foodCourtCount = 0;
        int tablesTotal = 0;
        int seatsTotal = 0;
        for (int floorNum = 1; floorNum <= 90; floorNum += 3) {
            for (int s = 0; s < 10; s++) {
                long seed = floorNum * 100000L + s * 7919L + 17L;
                Floor f = FloorGenerator.generate(floorNum, seed);
                for (FacilityPlacement fp : f.facilities) {
                    if (fp.kind == Facility.FOOD_COURT) {
                        foodCourtCount++;
                        assertInterior4DirConnected(f, fp.x0, fp.y0, fp.x1, fp.y1,
                                floorNum + "F seed=" + seed);
                        for (int x = fp.x0; x <= fp.x1; x++) {
                            for (int y = fp.y0; y <= fp.y1; y++) {
                                if (f.tiles[x][y] == Floor.Tile.TABLE) {
                                    tablesTotal++;
                                } else if (f.tiles[x][y] == Floor.Tile.SEAT) {
                                    seatsTotal++;
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue("Sweep should inspect FOOD_COURT facilities", foodCourtCount >= 10);
        assertTrue("FOOD_COURT should still place tables", tablesTotal > 0);
        assertTrue("FOOD_COURT should still place seats", seatsTotal > 0);
    }

    @Test
    public void tightCornerDoorFoodCourtNeverSplitsOnTableOrSeat() {
        // 4x3 内側 (2..5, 2..4) の左上角 (2,2) の北側 (2,1) にドアがある狭い部屋で
        // 複数シード回してもテーブル・椅子によって4方向分断されないことを確認する。
        for (long seed = 1; seed <= 200; seed++) {
            Floor f = makeRoomWithDoor(8, 7, 2, 1);
            FloorGenerator.decorateFacilityInterior(f, 2, 2, 5, 4,
                    Facility.FOOD_COURT, new Random(seed));
            assertInterior4DirConnected(f, 2, 2, 5, 4, "tightCorner seed=" + seed);
        }
    }

    @Test
    public void seatBlockingConnectivityRollsBackSeatWhileKeepingTable() {
        // 内側 (2..5, 2..5)、西ドア (1,2)。
        // (3,2) と (3,3) に既に TABLE がある場合、左側 (x=2) と右側 (x=4..5) の通り道は
        // (3,4) と (3,5) の2マスのみになる。下辺 (3,5) に TABLE を置いても (3,4) 経由で
        // 連結は保たれるが、その北側 (3,4) に SEAT を置くと左右が分断される。
        // 2段チェックにより TABLE を残しつつ SEAT のみロールバックされることを検証する。
        int tableKeptWithoutSeat = 0;
        for (long seed = 1; seed <= 100; seed++) {
            Floor f = makeRoomWithDoor(8, 8, 1, 2);
            f.tiles[3][2] = Floor.Tile.TABLE;
            f.tiles[3][3] = Floor.Tile.TABLE;
            FloorGenerator.decorateFacilityInterior(f, 2, 2, 5, 5,
                    Facility.FOOD_COURT, new Random(seed));
            assertInterior4DirConnected(f, 2, 2, 5, 5, "seatRollback seed=" + seed);
            if (f.tiles[3][5] == Floor.Tile.TABLE && f.tiles[3][4] == Floor.Tile.FLOOR) {
                tableKeptWithoutSeat++;
            }
        }
        assertTrue("Expected at least one case where TABLE stayed while blocking SEAT rolled back",
                tableKeptWithoutSeat > 0);
    }
}
