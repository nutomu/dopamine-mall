package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #888: 通常敵（モンスターハウス含む）・アイテム・装飾小物の初期配置が
 * ボス部屋入口ドアおよび奥の扉を除外することの回帰テスト。
 */
public class BossDoorSpawnExclusionTest {

    private static final int[] ALL_BOSS_FLOORS = {
            10, 20, 30, 40, 50, 60, 65, 70, 75, 80, 85, 90
    };

    @Test
    public void isBossDoorMatchesEntranceAndExitDoorsOnly() {
        Floor bossFloor = FloorGenerator.generate(10, FloorGenerator.floorSeed(20261225L, 10));
        assertTrue(bossFloor.hasBossRoom);
        assertTrue(bossFloor.hasBossExitRoom);
        assertTrue("entrance door must be recognized",
                bossFloor.isBossDoor(bossFloor.bossDoorX, bossFloor.bossDoorY));
        assertTrue("exit door must be recognized",
                bossFloor.isBossDoor(bossFloor.bossExitDoorX, bossFloor.bossExitDoorY));
        assertFalse("boss room interior is not a boss door",
                bossFloor.isBossDoor(bossFloor.bossRoomX0, bossFloor.bossRoomY0));
        assertFalse("boss exit room interior is not a boss door",
                bossFloor.isBossDoor(bossFloor.bossExitX0, bossFloor.bossExitY0));
        assertFalse("start tile is not a boss door",
                bossFloor.isBossDoor(bossFloor.startX, bossFloor.startY));

        Floor normalFloor = FloorGenerator.generate(1, FloorGenerator.floorSeed(20261225L, 1));
        assertFalse(normalFloor.hasBossRoom);
        assertFalse(normalFloor.hasBossExitRoom);
        assertFalse(normalFloor.isBossDoor(0, 0));
        assertFalse(normalFloor.isBossDoor(normalFloor.startX, normalFloor.startY));
    }

    @Test
    public void regressionSeedsNeverSpawnEnemiesItemsOrPropsOnBossDoors() {
        int[] floors = {
                // 通常敵・モンスターハウス敵の再現シード
                20, 30, 60, 65, 65, 70, 75, 90,
                // 床アイテムの再現シード
                75, 80, 80,
                // 装飾小物の再現シード
                65, 65, 70, 75, 85, 90
        };
        long[] seeds = {
                27199419L, 34499692L, 67399521L, 65700139L, 69799770L, 73499902L, 79399836L, 96399701L,
                77899971L, 83399941L, 84599833L,
                65100193L, 70199734L, 75599713L, 75500187L, 85100253L, 90800205L
        };
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        for (int i = 0; i < floors.length; i++) {
            assertNoInitialSpawnOnBossDoors(screen, floors[i], seeds[i]);
        }
    }

    @Test
    public void allBossFloorsSweepNeverSpawnsOnBossDoors() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        for (int floorNum : ALL_BOSS_FLOORS) {
            for (long masterSeed = 1L; masterSeed <= 20L; masterSeed++) {
                long floorSeed = FloorGenerator.floorSeed(masterSeed, floorNum);
                assertNoInitialSpawnOnBossDoors(screen, floorNum, floorSeed);
            }
        }
    }

    private static void assertNoInitialSpawnOnBossDoors(MallScreen screen, int floorNum, long floorSeed) {
        screen.floorNumber = floorNum;
        screen.loadFloorWithSeed(floorSeed);
        Floor floor = screen.floor;
        String ctx = "F" + floorNum + " seed=" + floorSeed;
        assertTrue(ctx + ": boss room must exist", floor.hasBossRoom);

        assertTileClearOfSpawns(ctx + " entranceDoor", screen, floor.bossDoorX, floor.bossDoorY);
        if (floor.hasBossExitRoom) {
            assertTileClearOfSpawns(ctx + " exitDoor", screen, floor.bossExitDoorX, floor.bossExitDoorY);
        }
    }

    private static void assertTileClearOfSpawns(String label, MallScreen screen, int x, int y) {
        for (Enemy e : screen.enemies) {
            assertFalse(label + ": enemy spawned on boss door (" + e.kind + ")", e.occupies(x, y));
        }
        assertNull(label + ": item spawned on boss door", screen.itemAt(x, y));
        assertFalse(label + ": prop spawned on boss door", screen.hasPropAt(x, y));
    }
}
