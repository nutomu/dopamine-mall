package com.nutomu.dopaminemall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.junit.Test;

/**
 * 案内所受付嬢NPC（Issue #559 第1弾）の配置・情報ローテーション・多言語・ソース契約テスト。
 */
public class InfoDeskNpcTest {

    @Test
    public void spawnReturnsNullWhenNoInfoDeskFacilityExists() {
        Floor floor = makeFloor(10, 10);
        assertNull(InfoDeskNpc.spawnForFloor(floor, null, null, null, null, 1, 1));
    }

    @Test
    public void spawnPrefersTileAdjacentToCounterAndAvoidsPlayerAndDoors() {
        Floor floor = makeFloor(10, 10);
        floor.facilities.add(new FacilityPlacement(Facility.INFO_DESK, 2, 2, 5, 5));
        floor.tiles[4][4] = Floor.Tile.COUNTER;
        // COUNTERの北(4,3)にプレイヤーを置いた場合は別の隣接マスへ配置される
        InfoDeskNpc npc = InfoDeskNpc.spawnForFloor(
                floor,
                Collections.<Enemy>emptyList(),
                Collections.<Item>emptyList(),
                null,
                Collections.<int[]>emptyList(),
                4, 3);
        assertNotNull(npc);
        int manhattan = Math.abs(npc.x - 4) + Math.abs(npc.y - 4);
        assertEquals("Receptionist should spawn adjacent to COUNTER", 1, manhattan);
        assertFalse("Receptionist must not spawn on player tile", npc.x == 4 && npc.y == 3);
        assertTrue("Receptionist must stay inside INFO_DESK bounds",
                npc.x >= 2 && npc.x <= 5 && npc.y >= 2 && npc.y <= 5);
    }

    @Test
    public void talkCyclesThroughAllFiveTopicsRepeatedly() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            InfoDeskNpc npc = new InfoDeskNpc(3, 3);

            String m0 = npc.talk("北", 5, 7, 4, true, false);
            String m1 = npc.talk("北", 5, 7, 4, true, false);
            String m2 = npc.talk("北", 5, 7, 4, true, false);
            String m3 = npc.talk("北", 5, 7, 4, true, false);
            String m4 = npc.talk("北", 5, 7, 4, true, false);
            String m5 = npc.talk("北", 5, 7, 4, true, false);

            assertTrue("Topic 0 should mention escalator: " + m0, m0.contains("エスカレーター"));
            assertTrue("Topic 1 should mention item count: " + m1, m1.contains("7") && m1.contains("アイテム"));
            assertTrue("Topic 2 should mention enemy count: " + m2, m2.contains("4") && m2.contains("敵"));
            assertTrue("Topic 3 should mention reseller present: " + m3, m3.contains("転売ヤー") && m3.contains("来ています"));
            assertTrue("Topic 4 should mention custom shop absent: " + m4, m4.contains("カスタム屋") && m4.contains("見当たらない"));
            assertEquals("Topic should loop back to topic 0", m0, m5);

            Localization.setLanguage(Localization.Language.ENGLISH);
            String enTraderNo = InfoDeskNpc.formatMessage(InfoDeskNpc.TOPIC_TRADER, "north", 5, 0, 0, false, true);
            String enBlacksmithYes = InfoDeskNpc.formatMessage(InfoDeskNpc.TOPIC_BLACKSMITH, "north", 5, 0, 0, false, true);
            assertTrue("EN trader absent: " + enTraderNo, enTraderNo.toLowerCase().contains("don't see a reseller"));
            assertTrue("EN blacksmith present: " + enBlacksmithYes, enBlacksmithYes.toLowerCase().contains("custom shop is on this floor"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void sourceContractsRemoveLegacyAutoAnnounceAndSeparateNpc() throws IOException {
        File root = resolveRepoRoot();
        String screenSrc = readUtf8(new File(root, "core/src/com/nutomu/dopaminemall/MallScreen.java"));
        assertFalse("Legacy infoDeskAnnounced flag must be removed", screenSrc.contains("infoDeskAnnounced"));
        assertTrue("MallScreen must manage InfoDeskNpc separately", screenSrc.contains("InfoDeskNpc infoDeskNpc"));
        assertTrue("MallScreen must invoke talkToInfoDeskNpc()", screenSrc.contains("talkToInfoDeskNpc()"));
        assertTrue("MallScreen must render KIND_INFO_DESK_NPC", screenSrc.contains("KIND_INFO_DESK_NPC"));
        assertTrue("obtainRenderable must reset r.infoDeskNpc", screenSrc.contains("r.infoDeskNpc = null;"));
        assertTrue("Warp destination check must guard infoDeskNpc",
                screenSrc.contains("isInfoDeskNpcAt(warpDest[0], warpDest[1])"));
        assertTrue("Hit-and-away mid check must guard infoDeskNpc",
                screenSrc.contains("isInfoDeskNpcAt(midX, midY)"));
    }

    private static Floor makeFloor(int w, int h) {
        Floor floor = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                floor.tiles[x][y] = (x == 0 || y == 0 || x == w - 1 || y == h - 1)
                        ? Floor.Tile.WALL : Floor.Tile.FLOOR;
            }
        }
        return floor;
    }

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, "core/src/com/nutomu/dopaminemall/MallScreen.java").isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, "core/src/com/nutomu/dopaminemall/MallScreen.java").isFile()) {
            return parent;
        }
        throw new IllegalStateException("Could not locate repo root from " + cwd);
    }

    private static String readUtf8(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            br.close();
        }
        return sb.toString();
    }
}
