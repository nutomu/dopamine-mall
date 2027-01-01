package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 案内所の軽量な受付嬢NPC（{@link InfoDeskNpc}）の配置・フロア情報ローテーション検証（Issue #559 第1弾）。
 */
public class InfoDeskNpcTest {

    @Test
    public void spawnForFloorPlacesOnInfoDeskCounterAndAbsentWhenNoInfoDesk() {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        floor.tiles[4][2] = Floor.Tile.COUNTER;
        floor.facilities.add(new FacilityPlacement(Facility.INFO_DESK, 3, 2, 6, 5, 0));

        InfoDeskNpc npc = new InfoDeskNpc();
        npc.spawnForFloor(floor);

        assertTrue(npc.isPresent());
        assertEquals(4, npc.x());
        assertEquals(2, npc.y());
        assertTrue(npc.isAt(4, 2));
        assertFalse(npc.isAt(3, 2));
        assertEquals(0, npc.nextTopicIndex());

        Floor noInfoFloor = new Floor(FloorType.TENANT, 12, 12);
        noInfoFloor.facilities.add(new FacilityPlacement(Facility.TOILET, 3, 2, 6, 5, 0));
        npc.spawnForFloor(noInfoFloor);

        assertFalse(npc.isPresent());
        assertFalse(npc.isAt(4, 2));
    }

    @Test
    public void generatedFloorsWithInfoDeskAlwaysHaveCounterAndReceptionist() {
        int infoDeskFloorCount = 0;
        for (int seed = 1; seed <= 60; seed++) {
            Floor floor = FloorGenerator.generate(1 + (seed % 9), seed * 37L);
            boolean hasInfoDesk = false;
            for (FacilityPlacement fp : floor.facilities) {
                if (fp.kind == Facility.INFO_DESK) {
                    hasInfoDesk = true;
                    break;
                }
            }
            if (!hasInfoDesk) {
                continue;
            }
            infoDeskFloorCount++;
            InfoDeskNpc npc = new InfoDeskNpc();
            npc.spawnForFloor(floor);
            assertTrue("seed=" + seed + " must spawn receptionist", npc.isPresent());
            assertEquals("seed=" + seed + " receptionist should stand at COUNTER",
                    Floor.Tile.COUNTER, floor.tiles[npc.x()][npc.y()]);
        }
        assertTrue("Expected at least 5 generated floors with INFO_DESK", infoDeskFloorCount >= 5);
    }

    @Test
    public void nextFloorInfoMessageRotatesTopicsAndReflectsLatestState() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            InfoDeskNpc npc = new InfoDeskNpc();

            String m1 = npc.nextFloorInfoMessage(5, 8, true, false, "北", 12);
            String m2 = npc.nextFloorInfoMessage(4, 7, true, false, "北", 12);
            String m3 = npc.nextFloorInfoMessage(4, 7, true, false, "北", 12);
            String m4 = npc.nextFloorInfoMessage(4, 7, true, false, "北", 12);
            // 5回目は先頭トピック（残りアイテム数）に戻り、最新の0個を案内する
            String m5 = npc.nextFloorInfoMessage(0, 0, false, false, "南", 3);

            assertTrue("1st should report remaining items: " + m1, m1.contains("5個"));
            assertTrue("2nd should report remaining enemies: " + m2, m2.contains("7体"));
            assertTrue("3rd should report trader present: " + m3, m3.contains("転売ヤー"));
            assertFalse("3rd should not claim custom shop: " + m3, m3.contains("カスタム屋"));
            assertTrue("4th should report escalator: " + m4,
                    m4.contains("エスカレーター") && m4.contains("北") && m4.contains("12"));
            assertTrue("5th should wrap around to updated 0 items: " + m5, m5.contains("すべて拾われた"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void formatTopicMessageCoversAllBranchesInJapaneseAndEnglish() {
        Localization.Language prev = Localization.getLanguage();
        try {
            for (Localization.Language lang : Localization.Language.values()) {
                Localization.setLanguage(lang);
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.REMAINING_ITEMS, 0, 0, false, false, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.REMAINING_ITEMS, 3, 0, false, false, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.REMAINING_ENEMIES, 0, 0, false, false, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.REMAINING_ENEMIES, 0, 4, false, false, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.FLOOR_NPCS, 0, 0, true, true, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.FLOOR_NPCS, 0, 0, true, false, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.FLOOR_NPCS, 0, 0, false, true, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.FLOOR_NPCS, 0, 0, false, false, "N", 1).isEmpty());
                assertFalse(InfoDeskNpc.formatTopicMessage(
                        InfoDeskNpc.InfoTopic.ESCALATOR, 0, 0, false, false, "N", 6).isEmpty());
            }

            Localization.setLanguage(Localization.Language.JAPANESE);
            String bothJa = InfoDeskNpc.formatTopicMessage(
                    InfoDeskNpc.InfoTopic.FLOOR_NPCS, 0, 0, true, true, "北", 5);
            assertTrue(bothJa.contains("転売ヤー") && bothJa.contains("カスタム屋"));
            String customJa = InfoDeskNpc.formatTopicMessage(
                    InfoDeskNpc.InfoTopic.FLOOR_NPCS, 0, 0, false, true, "北", 5);
            assertTrue(customJa.contains("カスタム屋") && !customJa.contains("転売ヤー"));
            String noneJa = InfoDeskNpc.formatTopicMessage(
                    InfoDeskNpc.InfoTopic.FLOOR_NPCS, 0, 0, false, false, "北", 5);
            assertTrue(noneJa.contains("いない"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void resetClearsPositionAndTopicCursor() {
        Floor floor = new Floor(FloorType.TENANT, 10, 10);
        floor.tiles[3][2] = Floor.Tile.COUNTER;
        floor.facilities.add(new FacilityPlacement(Facility.INFO_DESK, 2, 2, 5, 5, 0));

        InfoDeskNpc npc = new InfoDeskNpc();
        npc.spawnForFloor(floor);
        npc.nextFloorInfoMessage(1, 1, false, false, "北", 2);
        assertEquals(1, npc.nextTopicIndex());

        npc.reset();
        assertFalse(npc.isPresent());
        assertEquals(-1, npc.x());
        assertEquals(-1, npc.y());
        assertEquals(0, npc.nextTopicIndex());
        assertFalse(npc.isBroadcastUsed());
    }

    @Test
    public void triggerBroadcastRespectsRadiusLimitBossAndSpecialExclusionsAndSingleUse() {
        Floor floor = new Floor(FloorType.TENANT, 40, 40);
        floor.tiles[10][10] = Floor.Tile.COUNTER;
        floor.facilities.add(new FacilityPlacement(Facility.INFO_DESK, 9, 9, 12, 12, 0));

        InfoDeskNpc npc = new InfoDeskNpc();
        npc.spawnForFloor(floor);
        assertTrue(npc.isPresent());
        assertFalse(npc.isBroadcastUsed());

        java.util.List<Enemy> enemies = new java.util.ArrayList<Enemy>();
        // 範囲内の通常敵6体（距離 2, 4, 6, 8, 10, 12）
        Enemy e1 = new Enemy(Enemy.Kind.GUARD_YOUNG, 12, 10, 1);
        Enemy e2 = new Enemy(Enemy.Kind.GUARD_YOUNG, 14, 10, 1);
        Enemy e3 = new Enemy(Enemy.Kind.GUARD_YOUNG, 16, 10, 1);
        Enemy e4 = new Enemy(Enemy.Kind.GUARD_YOUNG, 18, 10, 1);
        Enemy e5 = new Enemy(Enemy.Kind.GUARD_YOUNG, 20, 10, 1);
        Enemy e6 = new Enemy(Enemy.Kind.GUARD_YOUNG, 22, 10, 1);
        // 範囲外の通常敵
        Enemy far = new Enemy(Enemy.Kind.GUARD_YOUNG, 35, 35, 1);
        // ボス（除外）
        Enemy boss = new Enemy(Enemy.Kind.PART_TIMER, 11, 10, 1, Enemy.BossRank.MAJOR);
        // サボる店員（除外）
        Enemy slacker = new Enemy(Enemy.Kind.SLACKING_CLERK, 11, 11, 1);
        // 盗品所持・逃走中の万引き犯（除外）
        Enemy fleeingThief = new Enemy(Enemy.Kind.SHOPLIFTER, 10, 11, 1);
        fleeingThief.stolenItems.add(new Item(Item.Kind.ONIGIRI, 0, 0));
        fleeingThief.startFleeing();

        enemies.add(e6);
        enemies.add(far);
        enemies.add(boss);
        enemies.add(slacker);
        enemies.add(fleeingThief);
        enemies.add(e4);
        enemies.add(e2);
        enemies.add(e5);
        enemies.add(e1);
        enemies.add(e3);

        int lured = npc.triggerBroadcast(enemies, 10, 11);
        assertEquals(InfoDeskNpc.BROADCAST_MAX_ENEMIES, lured);
        assertTrue(npc.isBroadcastUsed());

        // 近い順の5体（e1..e5）のみ誘導される
        assertTrue(e1.hasBroadcastTarget);
        assertTrue(e2.hasBroadcastTarget);
        assertTrue(e3.hasBroadcastTarget);
        assertTrue(e4.hasBroadcastTarget);
        assertTrue(e5.hasBroadcastTarget);
        assertEquals(10, e1.broadcastTargetX);
        assertEquals(11, e1.broadcastTargetY);
        assertEquals(InfoDeskNpc.BROADCAST_DURATION_TURNS, e1.broadcastTurnsLeft);

        assertFalse("6th enemy exceeds cap", e6.hasBroadcastTarget);
        assertFalse("far enemy outside radius", far.hasBroadcastTarget);
        assertFalse("boss excluded", boss.hasBroadcastTarget);
        assertFalse("slacker excluded", slacker.hasBroadcastTarget);
        assertFalse("fleeing thief excluded", fleeingThief.hasBroadcastTarget);

        // 2回目は使用済みで -1 を返す
        assertEquals(-1, npc.triggerBroadcast(enemies, 10, 11));
    }

    @Test
    public void broadcastTargetTicksDownAndClearsOnExpiry() {
        Enemy e = new Enemy(Enemy.Kind.GUARD_YOUNG, 5, 5, 1);
        e.setBroadcastTarget(10, 10, 2);
        assertTrue(e.hasBroadcastTarget);
        assertEquals(2, e.broadcastTurnsLeft);

        e.tickBroadcastTurn();
        assertTrue(e.hasBroadcastTarget);
        assertEquals(1, e.broadcastTurnsLeft);

        e.tickBroadcastTurn();
        assertFalse(e.hasBroadcastTarget);
        assertEquals(0, e.broadcastTurnsLeft);
        assertEquals(-1, e.broadcastTargetX);
        assertEquals(-1, e.broadcastTargetY);
    }

    @Test
    public void formatBroadcastMessageCoversAllBranchesInJapaneseAndEnglish() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertTrue(InfoDeskNpc.formatBroadcastMessage(3).contains("3体"));
            assertTrue(InfoDeskNpc.formatBroadcastMessage(0).contains("反応する敵はいない"));
            assertTrue(InfoDeskNpc.formatBroadcastMessage(-1).contains("すでに終了"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            assertTrue(InfoDeskNpc.formatBroadcastMessage(3).contains("3"));
            assertTrue(InfoDeskNpc.formatBroadcastMessage(0).contains("no enemies"));
            assertTrue(InfoDeskNpc.formatBroadcastMessage(-1).contains("already"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void enemyTurnTicksBroadcastTurnInFinallyForAllActionPaths() throws Exception {
        java.nio.file.Path path = java.nio.file.Paths.get(
                "src/com/nutomu/dopaminemall/MallScreen.java");
        String src = new String(
                java.nio.file.Files.readAllBytes(path),
                java.nio.charset.StandardCharsets.UTF_8);

        int start = src.indexOf("void enemyTurn()");
        assertTrue("enemyTurn() must exist", start >= 0);
        int end = src.indexOf("private static int sign(float v)", start);
        assertTrue("end marker must exist", end > start);
        String body = src.substring(start, end);

        int tryIdx = body.indexOf("try {");
        int incapacitatedIdx = body.indexOf("e.status.incapacitated()");
        int adhesiveIdx = body.indexOf("tryEscapeAdhesiveEnemy(e)");
        int fleeingIdx = body.indexOf("fleeingThiefTurn(e);");
        int fastIdx = body.indexOf("fastEnemyTurn(e);");
        int finallyIdx = body.indexOf("} finally {");
        int tickIdx = body.indexOf("e.tickBroadcastTurn();");

        assertTrue("try block must wrap incapacitated path", tryIdx >= 0 && tryIdx < incapacitatedIdx);
        assertTrue("try block must wrap adhesive escape path", tryIdx < adhesiveIdx && adhesiveIdx < finallyIdx);
        assertTrue("try block must wrap fleeing thief path", tryIdx < fleeingIdx && fleeingIdx < finallyIdx);
        assertTrue("try block must wrap fast enemy path", tryIdx < fastIdx && fastIdx < finallyIdx);
        assertTrue("tickBroadcastTurn() must run inside finally block", finallyIdx >= 0 && tickIdx > finallyIdx);
        assertEquals("tickBroadcastTurn() should appear once in enemyTurn()",
                tickIdx, body.lastIndexOf("e.tickBroadcastTurn();"));
    }

    @Test
    public void infoDeskMenuFocusAndOverlaySuppression() throws Exception {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.showInfoDeskMenu = true;

        screen.infoDeskMenuIndex = 1;
        assertEquals(1, screen.currentMenuFocus());
        screen.infoDeskMenuIndex = -5;
        assertEquals(0, screen.currentMenuFocus());
        screen.infoDeskMenuIndex = 99;
        assertEquals(2, screen.currentMenuFocus());

        screen.showInfoDeskMenu = false;
        assertEquals(-1, screen.currentMenuFocus());

        java.nio.file.Path path = java.nio.file.Paths.get(
                "src/com/nutomu/dopaminemall/MallScreen.java");
        String src = new String(
                java.nio.file.Files.readAllBytes(path),
                java.nio.charset.StandardCharsets.UTF_8);

        int overlayStart = src.indexOf("boolean showPlayOverlays =");
        assertTrue("showPlayOverlays must exist", overlayStart >= 0);
        int overlayEnd = src.indexOf("drawHud(showPlayOverlays);", overlayStart);
        assertTrue("showPlayOverlays block must end before drawHud", overlayEnd > overlayStart);
        assertTrue("showPlayOverlays must exclude !showInfoDeskMenu",
                src.substring(overlayStart, overlayEnd).contains("!showInfoDeskMenu"));

        int pauseStart = src.indexOf("private void openPauseMenu()");
        assertTrue("openPauseMenu() must exist", pauseStart >= 0);
        int pauseEnd = src.indexOf("private void closePauseMenu()", pauseStart);
        assertTrue("openPauseMenu() must clear showInfoDeskMenu",
                src.substring(pauseStart, pauseEnd).contains("showInfoDeskMenu = false;"));
    }

    @Test
    public void counterDrawSkippedOnlyAtReceptionistTileAndFeetAreFloorAligned() throws Exception {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        floor.tiles[4][2] = Floor.Tile.COUNTER;
        floor.tiles[5][2] = Floor.Tile.COUNTER;
        floor.tiles[9][9] = Floor.Tile.COUNTER; // 他施設のカウンター想定
        floor.facilities.add(new FacilityPlacement(Facility.INFO_DESK, 3, 2, 6, 5, 0));

        InfoDeskNpc npc = new InfoDeskNpc();
        npc.spawnForFloor(floor);

        assertTrue(npc.isPresent());
        assertEquals(4, npc.x());
        assertEquals(2, npc.y());
        assertTrue(npc.isAt(4, 2));
        assertFalse("adjacent empty info desk counter should still render", npc.isAt(5, 2));
        assertFalse("other facility counter should still render", npc.isAt(9, 9));
        assertEquals("COUNTER collision must remain intact", Floor.Tile.COUNTER, floor.tiles[4][2]);

        java.nio.file.Path path = java.nio.file.Paths.get(
                "src/com/nutomu/dopaminemall/MallScreen.java");
        String src = new String(
                java.nio.file.Files.readAllBytes(path),
                java.nio.charset.StandardCharsets.UTF_8);

        int counterStart = src.indexOf("case COUNTER:");
        assertTrue("case COUNTER: must exist", counterStart >= 0);
        int counterEnd = src.indexOf("case STAGE:", counterStart);
        assertTrue("case STAGE: must follow case COUNTER:", counterEnd > counterStart);
        String counterBlock = src.substring(counterStart, counterEnd);
        assertTrue("case COUNTER: must skip draw when infoDeskNpc.isAt(x, y)",
                counterBlock.contains("if (infoDeskNpc.isAt(x, y))"));

        int recStart = src.indexOf("private void drawReceptionist()");
        assertTrue("drawReceptionist() must exist", recStart >= 0);
        int recEnd = src.indexOf("private void drawBlackoutOverlay", recStart);
        assertTrue("drawReceptionist() end must exist", recEnd > recStart);
        String recBlock = src.substring(recStart, recEnd);
        assertFalse("drawReceptionist() must not lift by TILE * 0.10f",
                recBlock.contains("TILE * 0.10f"));
    }
}
