package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #244: 壁デカール（ゲーム機・スーパー棚）とオブジェクトの二重表示防止の単体テスト。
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
    public void supermarketWallDecoSkipsTilesDirectlyBehindCounterOrShelf() {
        Floor f = new Floor(FloorType.SUPERMARKET, 14, 12);
        for (int x = 0; x < f.w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][f.h - 1] = Floor.Tile.WALL;
        }
        f.tiles[4][1] = Floor.Tile.COUNTER;
        f.tiles[5][1] = Floor.Tile.SHELF;
        f.tiles[6][1] = Floor.Tile.MACHINE;

        int[][] kind = new int[f.w][f.h];
        int[][] slice = new int[f.w][f.h];
        MallScreen.computeWallDeco(f, kind, slice);

        assertEquals(MallScreen.DECO_SUPERMARKET, kind[3][0]);
        assertEquals(-1, kind[4][0]);
        assertEquals(-1, kind[5][0]);
        assertEquals(-1, kind[6][0]);
        assertEquals(MallScreen.DECO_SUPERMARKET, kind[7][0]);
    }

    @Test
    public void generatedFloorsNeverOverlapWallDecoWithFrontFurnitureOrNonWalls() {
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
    }
}
