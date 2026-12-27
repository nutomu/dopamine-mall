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
            assertTrue("5th should wrap around to updated 0 items: " + m5, m5.contains("全部拾った"));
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
    }
}
