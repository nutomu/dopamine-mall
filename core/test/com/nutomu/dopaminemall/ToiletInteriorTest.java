package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * トイレ施設の専用オブジェクト（便器・洗面台）配置のテスト。
 * 北壁沿い配置、ドア前・スタート・階段・エスカレーター回避、
 * 部屋内連結性の維持、小さい部屋でのフォールバックを検証する。
 */
public class ToiletInteriorTest {

    /** 外周が壁で、南壁中央に入口ドアのある部屋を作る。内側は (2..w-3, 2..h-3)。 */
    private static Floor roomFloor(int w, int h) {
        Floor f = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][1] = Floor.Tile.WALL;
            f.tiles[x][h - 2] = Floor.Tile.WALL;
            f.tiles[x][h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[1][y] = Floor.Tile.WALL;
            f.tiles[w - 2][y] = Floor.Tile.WALL;
            f.tiles[w - 1][y] = Floor.Tile.WALL;
        }
        f.tiles[w / 2][h - 2] = Floor.Tile.FLOOR;
        f.doors[w / 2][h - 2] = true;
        f.startX = 0;
        f.startY = 0;
        f.escX = 0;
        f.escY = h - 1;
        f.stairX = w - 1;
        f.stairY = 0;
        return f;
    }

    private static void assertInteriorConnected(Floor f, int ix0, int iy0, int ix1, int iy1) {
        int total = 0;
        int sx = -1;
        int sy = -1;
        for (int x = ix0; x <= ix1; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (f.isWalkable(x, y)) {
                    total++;
                    if (sx < 0) {
                        sx = x;
                        sy = y;
                    }
                }
            }
        }
        assertTrue("Interior must keep walkable tiles", total >= 2);
        int[][] dist = f.distancesFrom(sx, sy);
        int reached = 0;
        for (int x = ix0; x <= ix1; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (f.isWalkable(x, y) && dist[x][y] >= 0) {
                    reached++;
                }
            }
        }
        assertEquals("All walkable interior tiles must stay connected", total, reached);
    }

    @Test
    public void largeToiletPlacesSinkAndTwoBowlsAlongNorthWall() {
        Floor f = roomFloor(14, 10);
        int placed = FloorGenerator.decorateToiletInterior(f, 2, 2, 11, 7, new Random(101L));
        assertEquals(3, placed);
        int sinks = 0;
        int bowls = 0;
        for (Floor.SpanningSprite s : f.spanningSprites) {
            assertTrue("toilet objects should be along the north wall", s.y == 2);
            assertTrue(s.x >= 2 && s.x <= 11);
            assertFalse("object must not cover the door tile", f.doors[s.x][s.y]);
            if (s.spriteKey.equals("toilet_sink")) {
                sinks++;
            } else if (s.spriteKey.equals("toilet_bowl")) {
                bowls++;
            } else {
                assertTrue("unexpected sprite key: " + s.spriteKey, false);
            }
        }
        assertEquals(1, sinks);
        assertEquals(2, bowls);
        assertInteriorConnected(f, 2, 2, 11, 7);
    }

    @Test
    public void mediumToiletPlacesSinkAndOneBowl() {
        Floor f = roomFloor(9, 8);
        // 内側幅5（<6）なので洗面台1台＋便器1台。
        int placed = FloorGenerator.decorateToiletInterior(f, 2, 2, 6, 5, new Random(202L));
        assertEquals(2, placed);
        assertInteriorConnected(f, 2, 2, 6, 5);
    }

    @Test
    public void northDoorKeepsDoorFrontClear() {
        Floor f = roomFloor(12, 9);
        // 南ドアを消して北壁中央にドアを開ける。
        f.tiles[6][7] = Floor.Tile.WALL;
        f.doors[6][7] = false;
        f.tiles[6][1] = Floor.Tile.FLOOR;
        f.doors[6][1] = true;
        int placed = FloorGenerator.decorateToiletInterior(f, 2, 2, 9, 6, new Random(303L));
        assertTrue("objects should still be placed beside the door", placed >= 2);
        for (Floor.SpanningSprite s : f.spanningSprites) {
            // ドアタイル自体と上下左右隣接（ドア前）には置かない。
            assertTrue("object must not be next to the north door",
                    Math.abs(s.x - 6) + Math.abs(s.y - 1) > 1);
        }
        assertInteriorConnected(f, 2, 2, 9, 6);
    }

    @Test
    public void tinyToiletPlacesNothingInsteadOfBreaking() {
        Floor f = roomFloor(7, 7);
        // 内側が幅1・高さ3で、北端がドア隣接になる形にする。
        f.tiles[3][1] = Floor.Tile.FLOOR;
        f.doors[3][1] = true;
        int placed = FloorGenerator.decorateToiletInterior(f, 3, 2, 3, 4, new Random(404L));
        assertEquals(0, placed);
        assertTrue(f.spanningSprites.isEmpty());
    }

    @Test
    public void generatedToiletsGetObjectsWithoutBlockingReservedTiles() {
        int toiletFloors = 0;
        int decoratedFloors = 0;
        for (int i = 0; i < 240; i++) {
            int floorNum = 2 + (i % 49);
            if (Enemy.isBossFloor(floorNum)) {
                continue;
            }
            Floor f = FloorGenerator.generate(floorNum, 770001L + i * 131L);
            for (FacilityPlacement p : f.facilities) {
                if (p.kind != Facility.TOILET) {
                    continue;
                }
                toiletFloors++;
                int inside = 0;
                for (Floor.SpanningSprite s : f.spanningSprites) {
                    if (!s.spriteKey.startsWith("toilet_")) {
                        continue;
                    }
                    assertTrue("toilet object inside the toilet room",
                            s.x >= p.x0 && s.x <= p.x1 && s.y == p.y0);
                    assertFalse(f.doors[s.x][s.y]);
                    assertFalse(s.x == f.startX && s.y == f.startY);
                    assertFalse(s.x == f.escX && s.y == f.escY);
                    assertFalse(s.x == f.stairX && s.y == f.stairY);
                    inside++;
                }
                if (inside > 0) {
                    decoratedFloors++;
                }
            }
        }
        assertTrue("expected to see toilet facilities (got " + toiletFloors + ")",
                toiletFloors >= 10);
        assertTrue("most generated toilets should be decorated (got " + decoratedFloors
                + "/" + toiletFloors + ")",
                decoratedFloors >= toiletFloors * 3 / 4);
    }
}
