package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #882: {@link FloorGenerator#decorateTenantShopInterior} のフォールバック家具配置
 * （CAFE / BOUTIQUE / BOOKSTORE / GENERAL_STORE および {@link FloorGenerator#placeNorthFurniture}）で
 * 部屋内の4方向連結性が分断されないことを検証する。
 */
public class TenantShopFallbackConnectivityTest {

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

    /** 外周壁を持つ小部屋を作成する。内側は (2..w-3, 2..h-3)、RoomInfo 外形は (1..w-2, 1..h-2)。 */
    private static Floor makeRoom(int w, int h) {
        Floor f = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                boolean inside = x >= 2 && x <= w - 3 && y >= 2 && y <= h - 3;
                f.tiles[x][y] = inside ? Floor.Tile.FLOOR : Floor.Tile.WALL;
            }
        }
        f.startX = 0;
        f.startY = 0;
        f.escX = 0;
        f.escY = h - 1;
        f.stairX = w - 1;
        f.stairY = 0;
        return f;
    }

    private static void addDoor(Floor f, int doorX, int doorY) {
        f.tiles[doorX][doorY] = Floor.Tile.FLOOR;
        f.doors[doorX][doorY] = true;
    }

    @Test
    public void placeNorthFurnitureRollsBackWhenSplittingInterior() {
        // 内側 (2..5, 2..3)、西ドア (1,2)。
        // (3,3) に既存 TABLE があるため、北辺 (3,2) が左側 (x=2) と右側 (x=4..5) を繋ぐ唯一の橋になる。
        // placeNorthFurniture が (3,2) を選んだ場合はロールバックされ、4方向連結性が保たれることを検証する。
        int nonBridgePlaced = 0;
        for (long seed = 1; seed <= 80; seed++) {
            Floor f = makeRoom(8, 6);
            addDoor(f, 1, 2);
            f.tiles[3][3] = Floor.Tile.TABLE;
            FloorGenerator.placeNorthFurniture(f, 2, 2, 5, 3,
                    Floor.Tile.COUNTER, 8, new Random(seed));
            assertEquals("Bridge tile (3,2) must be rolled back to FLOOR (seed=" + seed + ")",
                    Floor.Tile.FLOOR, f.tiles[3][2]);
            assertInterior4DirConnected(f, 2, 2, 5, 3, "placeNorthFurniture seed=" + seed);
            if (f.tiles[4][2] == Floor.Tile.COUNTER || f.tiles[5][2] == Floor.Tile.COUNTER) {
                nonBridgePlaced++;
            }
        }
        assertTrue("Non-bridge north tiles should still allow placement", nonBridgePlaced > 0);
    }

    @Test
    public void cafeFallbackTwoStageRollsBackBlockingSeatWhileKeepingTable() {
        // 内側 (2..4, 2..5)、西ドア (1,2)。RoomInfo 外形は (1..5, 1..6)。
        // (3,2) と (3,3) に既存 TABLE を置くことで、北辺の空きは (2,2)（ドア隣接）と (4,2)（幅1）のみとなり
        // 幅2のみの CAFE 専用オブジェクトは置けずフォールバック経路に入る。
        // 左側 (x=2) と右側 (x=4) の橋は (3,4) と (3,5) の2マスのため、
        // (3,5) に TABLE を残しつつ (3,4) の SEAT のみロールバックされることを検証する。
        int tableKeptWithoutSeat = 0;
        RoomInfo room = new RoomInfo(1, 1, 1, 5, 6, 1, false);
        for (long seed = 1; seed <= 120; seed++) {
            Floor f = makeRoom(7, 8);
            addDoor(f, 1, 2);
            f.tiles[3][2] = Floor.Tile.TABLE;
            f.tiles[3][3] = Floor.Tile.TABLE;
            FloorGenerator.decorateTenantShopInterior(f, room, TenantShopType.CAFE, new Random(seed));
            assertTrue("Expected CAFE fallback path (no spanning sprites)", f.spanningSprites.isEmpty());
            assertInterior4DirConnected(f, 2, 2, 4, 5, "cafeFallback seed=" + seed);
            if (f.tiles[3][5] == Floor.Tile.TABLE && f.tiles[3][4] == Floor.Tile.FLOOR) {
                tableKeptWithoutSeat++;
            }
        }
        assertTrue("Expected at least one case where CAFE TABLE stayed while blocking SEAT rolled back",
                tableKeptWithoutSeat > 0);
    }

    @Test
    public void bookstoreFallbackSouthTableRollsBackWhenSplittingInterior() {
        // 内側 (2..4, 2..3)、北ドアを (2,1) と (4,1) に配置し、(3,2) に既存 TABLE を置く。
        // 北辺 (2,2)/(4,2) はドア隣接、(3,2) は埋まっているため BOOKSTORE 専用オブジェクトは置けずフォールバック経路に入る。
        // 南辺中央 (3,3) は左右を繋ぐ唯一の橋なので、BOOKSTORE フォールバックの南端 TABLE が
        // (3,3) を選んだ場合はロールバックされることを検証する。
        RoomInfo room = new RoomInfo(1, 1, 1, 5, 4, 2, false);
        for (long seed = 1; seed <= 100; seed++) {
            Floor f = makeRoom(7, 6);
            addDoor(f, 2, 1);
            addDoor(f, 4, 1);
            f.tiles[3][2] = Floor.Tile.TABLE;
            FloorGenerator.decorateTenantShopInterior(f, room, TenantShopType.BOOKSTORE, new Random(seed));
            assertTrue("Expected BOOKSTORE fallback path (no spanning sprites)", f.spanningSprites.isEmpty());
            assertEquals("South bridge (3,3) must stay FLOOR (seed=" + seed + ")",
                    Floor.Tile.FLOOR, f.tiles[3][3]);
            assertInterior4DirConnected(f, 2, 2, 4, 3, "bookstoreFallback seed=" + seed);
        }
    }

    @Test
    public void smallAndCornerDoorTenantShopsKeepFallbackConnected() {
        TenantShopType[] types = TenantShopType.values();
        RoomInfo cornerRoom = new RoomInfo(1, 1, 1, 5, 5, 1, false);
        for (int t = 0; t < types.length; t++) {
            TenantShopType shop = types[t];
            for (long seed = 1; seed <= 60; seed++) {
                // 内側 3x3 (2..4, 2..4)、左上角北ドア (2,1)。
                Floor f = makeRoom(7, 7);
                addDoor(f, 2, 1);
                FloorGenerator.decorateTenantShopInterior(f, cornerRoom, shop, new Random(seed));
                assertInterior4DirConnected(f, 2, 2, 4, 4,
                        shop.name() + " cornerRoom seed=" + seed);
            }
        }
    }
}
