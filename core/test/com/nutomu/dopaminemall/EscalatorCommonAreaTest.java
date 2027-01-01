package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #826（エスカレーターおよびスタート地点を店舗・施設部屋内ではなく共用部に配置する）の回帰テスト。
 */
public class EscalatorCommonAreaTest {

    @Test
    public void normalFloorEscalatorsAndStartAreInCommonAreaAcrossManySeeds() {
        long[] masterSeeds = {1L, 7L, 42L, 123L, 999L, 20270101L};
        int[] normalFloors = {1, 2, 3, 4, 6, 7, 8, 9, 11, 14, 21, 33, 49, 51, 67, 83, 99};
        int tenantCount = 0;

        for (long masterSeed : masterSeeds) {
            for (int floorNum : normalFloors) {
                assertFalse("Test floor must be non-boss: F" + floorNum, Enemy.isBossFloor(floorNum));
                Floor f = FloorGenerator.generate(floorNum, FloorGenerator.floorSeed(masterSeed, floorNum));
                if (f.type == FloorType.TENANT) {
                    tenantCount++;
                }

                String ctx = "seed=" + masterSeed + ", F" + floorNum + " (" + f.type + ")";
                assertTrue("Start must be in common area: " + ctx,
                        FloorGenerator.isCommonAreaTile(f, f.startX, f.startY));
                assertTrue("1st escalator must be in common area: " + ctx,
                        FloorGenerator.isCommonAreaTile(f, f.escX, f.escY));
                assertTrue("2nd escalator must be in common area: " + ctx,
                        FloorGenerator.isCommonAreaTile(f, f.stairX, f.stairY));

                for (RoomInfo room : f.rooms) {
                    assertFalse("Start must not be inside room " + room.roomId + ": " + ctx,
                            isInsideRoom(room, f.startX, f.startY));
                    assertFalse("1st escalator must not be inside room " + room.roomId + ": " + ctx,
                            isInsideRoom(room, f.escX, f.escY));
                    assertFalse("2nd escalator must not be inside room " + room.roomId + ": " + ctx,
                            isInsideRoom(room, f.stairX, f.stairY));
                }
                for (FacilityPlacement fac : f.facilities) {
                    assertFalse("Start must not be inside facility " + fac.kind + ": " + ctx,
                            isInsideFacility(fac, f.startX, f.startY));
                    assertFalse("1st escalator must not be inside facility " + fac.kind + ": " + ctx,
                            isInsideFacility(fac, f.escX, f.escY));
                    assertFalse("2nd escalator must not be inside facility " + fac.kind + ": " + ctx,
                            isInsideFacility(fac, f.stairX, f.stairY));
                }

                int[][] dist = f.distancesFrom(f.startX, f.startY);
                assertTrue("1st escalator must be reachable: " + ctx, dist[f.escX][f.escY] > 0);
                assertTrue("2nd escalator must be reachable: " + ctx, dist[f.stairX][f.stairY] > 0);
                assertFalse("Two escalators must be distinct: " + ctx,
                        f.escX == f.stairX && f.escY == f.stairY);
            }
        }
        assertTrue("Multiple TENANT floors should have been verified", tenantCount >= 20);
    }

    @Test
    public void bossFloorKeepsExitRoomExceptionWhileStartStaysInCommonArea() {
        long[] masterSeeds = {1L, 42L, 7777L};
        int[] bossFloors = {10, 20, 50, 65, 85, 90};

        for (long masterSeed : masterSeeds) {
            for (int floorNum : bossFloors) {
                Floor f = FloorGenerator.generate(floorNum, FloorGenerator.floorSeed(masterSeed, floorNum));
                String ctx = "seed=" + masterSeed + ", F" + floorNum;
                assertTrue("Boss floor start must be in common area: " + ctx,
                        FloorGenerator.isCommonAreaTile(f, f.startX, f.startY));
                assertTrue("Boss floor must retain boss exit room: " + ctx, f.hasBossExitRoom);
                assertTrue("Boss floor escalator must remain inside boss exit room: " + ctx,
                        f.isInBossExitRoom(f.escX, f.escY));
                assertEquals("Boss floor stairX must match escX: " + ctx, f.escX, f.stairX);
                assertEquals("Boss floor stairY must match escY: " + ctx, f.escY, f.stairY);
            }
        }
    }

    @Test
    public void farthestTileRelaxesDistanceBeforeFallingBackToRoom() {
        // 1列の長いマップ: x=1 がスタート、x=2..4 が共用部、x=5..15 が部屋内（roomId=0）。
        // maxDist = 14 なので 70% 以上（dist >= 9.8）はすべて部屋内だが、
        // 距離条件を緩和して共用部（x=2..4）から最遠の候補を選ぶこと。
        Floor f = new Floor(FloorType.TENANT, 17, 3);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = (y == 1 && x >= 1 && x <= 15) ? Floor.Tile.FLOOR : Floor.Tile.WALL;
            }
        }
        int rid = f.addRoom(5, 1, 15, 1);
        assertEquals(0, rid);
        f.startX = 1;
        f.startY = 1;

        int[][] dist = f.distancesFrom(f.startX, f.startY);
        int[] chosen = FloorGenerator.farthestTile(f, dist, 14, -1, -1, new Random(1L));
        assertTrue("Chosen tile must stay in common area rather than room",
                FloorGenerator.isCommonAreaTile(f, chosen[0], chosen[1]));
        assertTrue("Chosen tile must not collapse to start",
                chosen[0] != f.startX || chosen[1] != f.startY);
    }

    @Test
    public void farthestTileFallsBackToRoomOnlyWhenNoCommonAreaCandidateExists() {
        // スタート(1,1)以外の全歩行可能タイルが部屋内（roomId=0）の極端なケースでも
        // スタート地点へ潰れずに部屋内から最遠タイルを選べること。
        Floor f = new Floor(FloorType.TENANT, 10, 3);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = (y == 1 && x >= 1 && x <= 8) ? Floor.Tile.FLOOR : Floor.Tile.WALL;
            }
        }
        f.addRoom(2, 1, 8, 1);
        f.startX = 1;
        f.startY = 1;

        int[][] dist = f.distancesFrom(f.startX, f.startY);
        int[] chosen = FloorGenerator.farthestTile(f, dist, 7, -1, -1, new Random(1L));
        assertTrue("Fallback must pick a reachable room tile instead of start",
                chosen[0] >= 2 && chosen[0] <= 8 && chosen[1] == 1);
    }

    private static boolean isInsideRoom(RoomInfo room, int x, int y) {
        return x >= room.x0 && x <= room.x1 && y >= room.y0 && y <= room.y1;
    }

    private static boolean isInsideFacility(FacilityPlacement fac, int x, int y) {
        return x >= fac.x0 && x <= fac.x1 && y >= fac.y0 && y <= fac.y1;
    }
}
