package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #800（ボス撃破後に奥の扉が開き、その先にエスカレーター1か所）と
 * Issue #801（ボス覚醒時に入口封鎖・撃破で再開放）の単体テスト。
 */
public class BossDoorEscalatorTest {

    private static final int[] ALL_BOSS_FLOORS = {
            10, 20, 30, 40, 50, 60, 65, 70, 75, 80, 85, 90
    };

    @Test
    public void bossFloorsHaveLockedExitRoomWithSingleEscalatorAcrossSeeds() {
        long[] seeds = {1L, 42L, 123L, 999L, 7777L, 314159L, 20270101L};
        for (int floorNum : ALL_BOSS_FLOORS) {
            for (long masterSeed : seeds) {
                Floor floor = FloorGenerator.generate(floorNum,
                        FloorGenerator.floorSeed(masterSeed, floorNum));
                String ctx = "F" + floorNum + " seed=" + masterSeed;
                assertTrue(ctx + ": boss room must be carved", floor.hasBossRoom);
                assertTrue(ctx + ": exit room must be reserved", floor.hasBossExitRoom);

                // 出口は奥の小部屋のエスカレーター1か所だけ。
                int escalators = 0;
                for (int x = 0; x < floor.w; x++) {
                    for (int y = 0; y < floor.h; y++) {
                        if (floor.tiles[x][y] == Floor.Tile.ESCALATOR) {
                            escalators++;
                            assertTrue(ctx + ": escalator must be in exit room",
                                    floor.isInBossExitRoom(x, y));
                        }
                    }
                }
                assertEquals(ctx + ": exactly one escalator", 1, escalators);
                assertTrue(ctx + ": esc/stair coords alias the single exit",
                        floor.escX == floor.stairX && floor.escY == floor.stairY);

                // 奥の扉は入口の反対側の壁にあり、施錠中は通行不可。
                assertTrue(ctx + ": exit door locked at generation", floor.bossExitDoorLocked);
                assertFalse(ctx + ": locked exit door not walkable",
                        floor.isWalkable(floor.bossExitDoorX, floor.bossExitDoorY));
                assertTrue(ctx + ": exit door is a door tile",
                        floor.doors[floor.bossExitDoorX][floor.bossExitDoorY]);
                boolean entranceNorthSouth = floor.bossDoorY == floor.bossRoomY0 - 1
                        || floor.bossDoorY == floor.bossRoomY1 + 1;
                if (entranceNorthSouth) {
                    assertTrue(ctx + ": exit door on opposite horizontal wall",
                            floor.bossExitDoorY == floor.bossRoomY0 - 1
                                    || floor.bossExitDoorY == floor.bossRoomY1 + 1);
                    assertTrue(ctx + ": exit door opposite entrance",
                            (floor.bossDoorY == floor.bossRoomY0 - 1)
                                    != (floor.bossExitDoorY == floor.bossRoomY0 - 1));
                } else {
                    assertTrue(ctx + ": exit door opposite entrance",
                            (floor.bossDoorX == floor.bossRoomX0 - 1)
                                    != (floor.bossExitDoorX == floor.bossRoomX0 - 1));
                }

                // 入口は生成直後は開いており、ボス部屋内へ到達できる。
                assertFalse(ctx + ": entrance open before activation",
                        floor.bossEntranceSealed);
                assertTrue(ctx + ": entrance walkable before activation",
                        floor.isWalkable(floor.bossDoorX, floor.bossDoorY));
                int[][] dist = floor.distancesFrom(floor.startX, floor.startY);
                assertTrue(ctx + ": boss room reachable",
                        dist[floor.bossSpawnX][floor.bossSpawnY] >= 0);
                assertTrue(ctx + ": escalator unreachable while locked",
                        dist[floor.escX][floor.escY] < 0);

                // 撃破後は奥の扉が開き、小部屋のエスカレーターへ到達できる。
                floor.syncBossDoors(true, false, true, false);
                assertFalse(ctx + ": exit door opens after defeat",
                        floor.bossExitDoorLocked);
                assertTrue(ctx + ": exit door walkable after defeat",
                        floor.isWalkable(floor.bossExitDoorX, floor.bossExitDoorY));
                int[][] distAfter = floor.distancesFrom(floor.startX, floor.startY);
                assertTrue(ctx + ": escalator reachable after defeat",
                        distAfter[floor.escX][floor.escY] >= 0);
            }
        }
    }

    @Test
    public void normalFloorsKeepTwoEscalatorsAndNoBossDoors() {
        int[] floors = {1, 9, 11, 49, 51, 64, 81, 91, 100};
        for (int floorNum : floors) {
            Floor floor = FloorGenerator.generate(floorNum,
                    FloorGenerator.floorSeed(42L, floorNum));
            assertFalse("F" + floorNum + " must not have boss exit room",
                    floor.hasBossExitRoom);
            assertFalse(floor.bossExitDoorLocked);
            assertFalse(floor.bossEntranceSealed);
            int escalators = 0;
            for (int x = 0; x < floor.w; x++) {
                for (int y = 0; y < floor.h; y++) {
                    if (floor.tiles[x][y] == Floor.Tile.ESCALATOR) {
                        escalators++;
                    }
                }
            }
            assertEquals("F" + floorNum + " keeps two escalators", 2, escalators);
        }
    }

    /** 手作りフロアで扉状態の導出（封鎖・遅延・ワープ脱出・再入室・撃破）を検証する。 */
    @Test
    public void syncBossDoorsDerivesSealingFromBattleState() {
        Floor floor = new Floor(FloorType.TENANT, 20, 20);
        floor.hasBossRoom = true;
        floor.bossRoomX0 = 5;
        floor.bossRoomY0 = 5;
        floor.bossRoomX1 = 13;
        floor.bossRoomY1 = 11;
        floor.bossDoorX = 9;
        floor.bossDoorY = 4;
        floor.hasBossExitRoom = true;
        floor.bossExitDoorX = 9;
        floor.bossExitDoorY = 12;
        floor.bossExitX0 = 8;
        floor.bossExitY0 = 13;
        floor.bossExitX1 = 10;
        floor.bossExitY1 = 14;
        floor.bossExitDoorLocked = true;

        // 覚醒前：入口は開き、奥の扉は施錠。
        assertEquals(0, floor.syncBossDoors(false, true, false, false));
        assertFalse(floor.bossEntranceSealed);
        assertTrue(floor.bossExitDoorLocked);
        assertTrue(floor.isWalkable(floor.bossDoorX, floor.bossDoorY));
        assertFalse(floor.isWalkable(floor.bossExitDoorX, floor.bossExitDoorY));
        assertEquals("msg.boss_exit_door_locked",
                floor.bumpMessageKeyAt(floor.bossExitDoorX, floor.bossExitDoorY));

        // 覚醒して部屋内にいる：入口封鎖（戻り値 bit1）。
        assertEquals(1, floor.syncBossDoors(true, true, true, false));
        assertTrue(floor.bossEntranceSealed);
        assertFalse(floor.isWalkable(floor.bossDoorX, floor.bossDoorY));
        assertEquals("msg.boss_entrance_sealed",
                floor.bumpMessageKeyAt(floor.bossDoorX, floor.bossDoorY));

        // ワープ等で部屋外へ出た：封鎖が解けて再入室できる。
        floor.syncBossDoors(true, true, false, false);
        assertFalse(floor.bossEntranceSealed);
        assertTrue(floor.isWalkable(floor.bossDoorX, floor.bossDoorY));
        assertTrue("exit door stays locked while boss alive",
                floor.bossExitDoorLocked);

        // 再入室：再封鎖。ただし入口ドア占有中は封鎖を遅らせる。
        assertEquals(0, floor.syncBossDoors(true, true, true, true));
        assertFalse("sealing delayed while door occupied", floor.bossEntranceSealed);
        assertEquals(1, floor.syncBossDoors(true, true, true, false));
        assertTrue(floor.bossEntranceSealed);

        // 撃破：入口も奥の扉も開く（戻り値 bit2）。
        assertEquals(2, floor.syncBossDoors(true, false, true, false));
        assertFalse(floor.bossEntranceSealed);
        assertFalse(floor.bossExitDoorLocked);
        assertTrue(floor.isWalkable(floor.bossDoorX, floor.bossDoorY));
        assertTrue(floor.isWalkable(floor.bossExitDoorX, floor.bossExitDoorY));
    }

    @Test
    public void infoDeskGuidesToBossExitDoorOnBossFloors() {
        Floor floor = FloorGenerator.generate(10, FloorGenerator.floorSeed(42L, 10));
        assertTrue(floor.hasBossExitRoom);
        int[] offset = MallScreen.nearestEscalatorOffset(floor, floor.startX, floor.startY);
        assertEquals(floor.bossExitDoorX - floor.startX, offset[0]);
        assertEquals(floor.bossExitDoorY - floor.startY, offset[1]);

        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String ja = InfoDeskNpc.formatTopicMessage(InfoDeskNpc.InfoTopic.ESCALATOR,
                    0, 0, false, false, "北", 12, true);
            assertTrue(ja.contains("奥の扉") && ja.contains("エスカレーター"));
            Localization.setLanguage(Localization.Language.ENGLISH);
            String en = InfoDeskNpc.formatTopicMessage(InfoDeskNpc.InfoTopic.ESCALATOR,
                    0, 0, false, false, "north", 12, true);
            assertTrue(en.toLowerCase().contains("far door")
                    && en.toLowerCase().contains("escalator"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void localizationContainsBossDoorMessagesInBothLanguages() {
        String[] keys = {
                "msg.boss_room_door_warning",
                "msg.boss_entrance_sealed_now",
                "msg.boss_entrance_sealed",
                "msg.boss_exit_door_locked",
                "msg.boss_defeated_doors_open",
                "msg.info_desk_boss_exit_door",
        };
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            for (String key : keys) {
                String text = Localization.t(key, "北", 5);
                assertFalse("JA " + key + " must be defined", text.equals(key));
                assertTrue("JA " + key + " must contain Japanese: " + text,
                        text.matches(".*[\\u3040-\\u30ff\\u4e00-\\u9fff].*"));
            }
            assertTrue(Localization.t("msg.boss_room_door_warning").contains("出られない"));
            assertTrue(Localization.t("msg.boss_defeated_doors_open").contains("エスカレーター"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            for (String key : keys) {
                String text = Localization.t(key, "north", 5);
                assertFalse("EN " + key + " must be defined", text.equals(key));
                assertTrue("EN " + key + " must contain English: " + text,
                        text.matches(".*[A-Za-z].*"));
            }
            assertTrue(Localization.t("msg.boss_defeated_doors_open")
                    .toLowerCase().contains("escalator"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void minimapMarksSealedBossDoorInRed() {
        Floor floor = new Floor(FloorType.TENANT, 10, 10);
        floor.hasBossRoom = true;
        floor.bossDoorX = 5;
        floor.bossDoorY = 5;
        floor.doors[5][5] = true;
        floor.visited[5][5] = true;
        int open = MallOverlayRenderer.minimapTileRgba(floor, 5, 5, false);
        floor.bossEntranceSealed = true;
        int sealed = MallOverlayRenderer.minimapTileRgba(floor, 5, 5, false);
        assertTrue("sealed door color must differ from open door", open != sealed);
        assertEquals(com.badlogic.gdx.graphics.Color.rgba8888(0.85f, 0.30f, 0.30f, 0.90f),
                sealed);
    }

    @Test
    public void bossExitRoomNorthWallReceivesNoWallDecoOrDecals() {
        long[] seeds = {1L, 42L, 123L, 999L, 7777L, 314159L, 20270101L};
        int checkedWalls = 0;
        for (int floorNum : ALL_BOSS_FLOORS) {
            for (long masterSeed : seeds) {
                Floor floor = FloorGenerator.generate(floorNum,
                        FloorGenerator.floorSeed(masterSeed, floorNum));
                assertTrue("F" + floorNum + " seed=" + masterSeed + ": exit room must exist",
                        floor.hasBossExitRoom);
                int[][] decoKind = new int[floor.w][floor.h];
                int[][] decoSlice = new int[floor.w][floor.h];
                int[][] decalKind = new int[floor.w][floor.h];
                MallScreen.computeWallDeco(floor, decoKind, decoSlice);
                MallScreen.computeWallDecals(floor, decoKind, decalKind);

                for (int x = 0; x < floor.w; x++) {
                    for (int y = 0; y < floor.h - 1; y++) {
                        if (floor.tiles[x][y] == Floor.Tile.WALL
                                && floor.isInBossExitRoom(x, y + 1)) {
                            checkedWalls++;
                            String ctx = "F" + floorNum + " seed=" + masterSeed + " (" + x + "," + y + ")";
                            assertFalse(ctx + ": boss exit room north wall must not be shop wall",
                                    MallScreen.isShopRoomInteriorNorthWall(floor, x, y));
                            assertEquals(ctx + ": boss exit room north wall must have no wall deco",
                                    -1, decoKind[x][y]);
                            assertEquals(ctx + ": boss exit room north wall must have no wall decal",
                                    -1, decalKind[x][y]);
                        }
                    }
                }
            }
        }
        assertTrue("expected to inspect boss exit room north walls", checkedWalls > 0);
    }
}
