package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * {@link FloorGenerator} の単体テスト（Issue #77）：
 * シード決定性・歩行可能スタート/階段・ボス部屋生成・ショッピングカート周囲安全配置を検証する。
 */
public class FloorGeneratorTest {

    @Test
    public void generateIsDeterministicForSameFloorAndSeed() {
        long seed = FloorGenerator.floorSeed(123456L, 7);
        Floor a = FloorGenerator.generate(7, seed);
        Floor b = FloorGenerator.generate(7, seed);

        assertEquals(a.type, b.type);
        assertEquals(a.startX, b.startX);
        assertEquals(a.startY, b.startY);
        assertEquals(a.stairX, b.stairX);
        assertEquals(a.stairY, b.stairY);
        assertEquals(a.hasBossRoom, b.hasBossRoom);
        assertEquals(a.carts.size(), b.carts.size());
        for (int y = 0; y < a.h; y++) {
            for (int x = 0; x < a.w; x++) {
                assertEquals("Tile mismatch at (" + x + "," + y + ")", a.tiles[x][y], b.tiles[x][y]);
            }
        }
    }

    @Test
    public void multipleFloorsAndSeedsProduceValidStartStairsAndCarts() {
        int[] floors = {1, 5, 10, 20, 30, 50, 75, 100};
        long[] masterSeeds = {1L, 42L, 9999L};

        for (int s = 0; s < masterSeeds.length; s++) {
            for (int f = 0; f < floors.length; f++) {
                int floorNum = floors[f];
                long seed = FloorGenerator.floorSeed(masterSeeds[s], floorNum);
                Floor floor = FloorGenerator.generate(floorNum, seed);
                assertNotNull(floor);
                assertTrue("start must be walkable on F" + floorNum,
                        floor.isWalkable(floor.startX, floor.startY));
                assertTrue("stairs must be walkable on F" + floorNum,
                        floor.isWalkable(floor.stairX, floor.stairY));
                assertFalse("start and stairs must differ on F" + floorNum,
                        floor.startX == floor.stairX && floor.startY == floor.stairY);

                if (Enemy.isBossFloor(floorNum)) {
                    assertTrue("Boss floor F" + floorNum + " must have boss room", floor.hasBossRoom);
                }

                // カートはスタート/階段に重ならず、歩行可能タイル上に配置される
                for (int c = 0; c < floor.carts.size(); c++) {
                    Floor.Cart cart = floor.carts.get(c);
                    assertTrue(floor.isWalkable(cart.x, cart.y));
                    assertFalse(cart.x == floor.startX && cart.y == floor.startY);
                    assertFalse(cart.x == floor.stairX && cart.y == floor.stairY);
                }

                List<Enemy> enemies = FloorGenerator.spawnEnemies(floor, floorNum);
                assertNotNull(enemies);
                assertFalse("Floor F" + floorNum + " should spawn enemies", enemies.isEmpty());
                List<Item> items = FloorGenerator.spawnItems(floor, floorNum, enemies);
                assertNotNull(items);
            }
        }
    }

    @Test
    public void distancesFrom4DirRejectsDiagonalCornerCut() {
        Floor floor = new Floor(FloorType.TENANT, 5, 5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                floor.tiles[x][y] = Floor.Tile.WALL;
            }
        }
        // (1,1) と (2,2) が角だけで接する構造：8方向では到達可能だが4方向では到達不能
        floor.tiles[1][1] = Floor.Tile.FLOOR;
        floor.tiles[2][2] = Floor.Tile.FLOOR;

        int[][] dist8 = floor.distancesFrom(1, 1);
        int[][] dist4 = floor.distancesFrom4Dir(1, 1);
        assertEquals(1, dist8[2][2]);
        assertEquals(-1, dist4[2][2]);
    }

    @Test
    public void issue850BossRoomReproductionSeedsAreReachableIn4Directions() {
        int[] floors = {10, 10, 40};
        long[] seeds = {10109750L, 10049912L, 40249462L};
        for (int i = 0; i < floors.length; i++) {
            Floor floor = FloorGenerator.generate(floors[i], seeds[i]);
            assertNotNull(floor);
            assertTrue("Boss room must exist on F" + floors[i] + " seed=" + seeds[i],
                    floor.hasBossRoom);
            assertAllWalkableReachable4Dir(floor, "F" + floors[i] + " seed=" + seeds[i]);
        }
    }

    @Test
    public void bossFloorsAcrossManySeedsAreReachableIn4Directions() {
        int[] bossFloors = {10, 20, 30, 40, 50};
        for (int i = 0; i < bossFloors.length; i++) {
            int floorNum = bossFloors[i];
            for (long s = 0; s < 20; s++) {
                long seed = FloorGenerator.floorSeed(1000L + s * 37L, floorNum);
                Floor floor = FloorGenerator.generate(floorNum, seed);
                assertAllWalkableReachable4Dir(floor, "F" + floorNum + " seed=" + seed);
            }
        }
    }

    private static void assertAllWalkableReachable4Dir(Floor floor, String label) {
        int[][] dist4 = floor.distancesFrom4Dir(floor.startX, floor.startY);
        for (int x = 0; x < floor.w; x++) {
            for (int y = 0; y < floor.h; y++) {
                if (floor.isInBossExitRoom(x, y)) {
                    continue;
                }
                if (floor.isWalkable(x, y)) {
                    assertTrue(label + " tile (" + x + "," + y + ") must be 4-dir reachable",
                            dist4[x][y] >= 0);
                }
            }
        }
        if (floor.hasBossRoom) {
            assertTrue(label + " bossDoor must be 4-dir reachable",
                    dist4[floor.bossDoorX][floor.bossDoorY] >= 0);
        }
    }
}
