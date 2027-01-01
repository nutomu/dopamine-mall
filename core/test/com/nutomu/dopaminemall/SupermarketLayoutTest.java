package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * スーパーフロアの商品棚島配置（Issue #827 Phase 2：横島・縦島混在）の回帰テスト。
 */
public class SupermarketLayoutTest {

    @Test
    public void supermarketHasContiguousShelfIslandsAndRegisterRow() {
        int checked = 0;
        for (int floorNumber = 2; floorNumber <= 60; floorNumber++) {
            if (Enemy.isBossFloor(floorNumber)) {
                continue;
            }
            for (long seed = 1; seed <= 12; seed++) {
                Floor floor = FloorGenerator.generate(floorNumber, seed * 997L + floorNumber);
                if (floor.type != FloorType.SUPERMARKET) {
                    continue;
                }
                checked++;
                int shelfCount = 0;
                int maxHorizontalRun = 0;
                int maxVerticalRun = 0;
                int southCounterCount = 0;
                for (int y = 1; y < floor.h - 1; y++) {
                    int run = 0;
                    for (int x = 1; x < floor.w - 1; x++) {
                        if (floor.tiles[x][y] == Floor.Tile.SHELF) {
                            shelfCount++;
                            run++;
                            if (run > maxHorizontalRun) {
                                maxHorizontalRun = run;
                            }
                        } else {
                            run = 0;
                        }
                        if (y == floor.h - 6 && floor.tiles[x][y] == Floor.Tile.COUNTER) {
                            southCounterCount++;
                        }
                    }
                }
                for (int x = 1; x < floor.w - 1; x++) {
                    int run = 0;
                    for (int y = 1; y < floor.h - 1; y++) {
                        if (floor.tiles[x][y] == Floor.Tile.SHELF) {
                            run++;
                            if (run > maxVerticalRun) {
                                maxVerticalRun = run;
                            }
                        } else {
                            run = 0;
                        }
                    }
                }
                // 旧点在配置(60枚・最大連続1)よりも十分な棚密度と、横島・縦島それぞれの長さ5以上の連続島を持つこと。
                assertTrue("supermarket should have >= 100 shelf tiles (got " + shelfCount
                        + ", seed=" + seed + ")", shelfCount >= 100);
                assertTrue("supermarket should have contiguous horizontal shelf island >= 5 tiles (got "
                        + maxHorizontalRun + ", seed=" + seed + ")", maxHorizontalRun >= 5);
                assertTrue("supermarket should have contiguous vertical shelf island >= 5 tiles (got "
                        + maxVerticalRun + ", seed=" + seed + ")", maxVerticalRun >= 5);
                // 南側のレジ列風カウンターが配置されていること。
                assertTrue("supermarket should have south register counters (got "
                        + southCounterCount + ", seed=" + seed + ")", southCounterCount >= 6);
            }
        }
        assertTrue("expected to test multiple supermarket floors (checked=" + checked + ")",
                checked >= 15);
    }

    @Test
    public void supermarketIsFullyReachableWithoutExcessiveDetour() {
        int checked = 0;
        for (int floorNumber = 2; floorNumber <= 60; floorNumber++) {
            if (Enemy.isBossFloor(floorNumber)) {
                continue;
            }
            for (long seed = 1; seed <= 12; seed++) {
                Floor floor = FloorGenerator.generate(floorNumber, seed * 1301L + floorNumber);
                if (floor.type != FloorType.SUPERMARKET) {
                    continue;
                }
                checked++;
                int[][] dist = floor.distancesFrom(floor.startX, floor.startY);
                assertTrue("escalator must be reachable", dist[floor.escX][floor.escY] >= 0);
                assertTrue("stair must be reachable", dist[floor.stairX][floor.stairY] >= 0);
                // 過度な遠回りにならないこと（44x30マップでマンハッタン距離比が極端に悪くないこと）。
                int manhattan = Math.abs(floor.escX - floor.startX)
                        + Math.abs(floor.escY - floor.startY);
                if (manhattan >= 8) {
                    assertTrue("detour to escalator too long: dist=" + dist[floor.escX][floor.escY]
                                    + " manhattan=" + manhattan,
                            dist[floor.escX][floor.escY] <= manhattan * 2 + 12);
                }
                // カートが通路を塞いでいないこと（周囲8マスに壁/棚がない開けた位置であること）。
                for (Floor.Cart cart : floor.carts) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (dx == 0 && dy == 0) {
                                continue;
                            }
                            int nx = cart.x + dx;
                            int ny = cart.y + dy;
                            assertFalse("cart should not block narrow aisle next to non-floor at ("
                                            + nx + "," + ny + ")",
                                    floor.tiles[nx][ny] != Floor.Tile.FLOOR);
                        }
                    }
                }
                // 歩行可能タイルがすべて到達可能であること。
                for (int x = 1; x < floor.w - 1; x++) {
                    for (int y = 1; y < floor.h - 1; y++) {
                        if (floor.isWalkable(x, y)) {
                            assertTrue("unreachable walkable tile at (" + x + "," + y + ")",
                                    dist[x][y] >= 0);
                        }
                    }
                }
            }
        }
        assertTrue("expected to test multiple supermarket floors (checked=" + checked + ")",
                checked >= 15);
    }
}
