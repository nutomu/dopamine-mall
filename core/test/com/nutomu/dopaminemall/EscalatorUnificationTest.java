package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.Color;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #455（階段とエスカレーターをエスカレーター2か所へ統一）の回帰テスト。
 */
public class EscalatorUnificationTest {

    @Test
    public void floorGeneratorPlacesTwoEscalatorsAndZeroStairsTiles() {
        int[] floors = {1, 5, 10, 25, 50, 65, 85, 100};
        long[] seeds = {1L, 42L, 7777L};

        for (long masterSeed : seeds) {
            for (int floorNum : floors) {
                Floor floor = FloorGenerator.generate(floorNum, FloorGenerator.floorSeed(masterSeed, floorNum));
                assertEquals("1st exit must be ESCALATOR on F" + floorNum,
                        Floor.Tile.ESCALATOR, floor.tiles[floor.escX][floor.escY]);
                assertEquals("2nd exit must be ESCALATOR on F" + floorNum,
                        Floor.Tile.ESCALATOR, floor.tiles[floor.stairX][floor.stairY]);

                int escalatorCount = 0;
                for (int x = 0; x < floor.w; x++) {
                    for (int y = 0; y < floor.h; y++) {
                        assertNotEquals("No STAIRS tile should be generated on F" + floorNum,
                                Floor.Tile.STAIRS, floor.tiles[x][y]);
                        if (floor.tiles[x][y] == Floor.Tile.ESCALATOR) {
                            escalatorCount++;
                        }
                    }
                }

                int[][] dist = floor.distancesFrom(floor.startX, floor.startY);
                if (Enemy.isBossFloor(floorNum)) {
                    // Issue #800: ボスフロアの出口は1か所だけ（奥の小部屋内）。
                    assertEquals("Exactly 1 escalator must exist on boss F" + floorNum,
                            1, escalatorCount);
                    assertTrue("boss exit coords must alias the single escalator on F" + floorNum,
                            floor.escX == floor.stairX && floor.escY == floor.stairY);
                    assertTrue("boss floor must have exit room on F" + floorNum,
                            floor.hasBossExitRoom);
                    assertTrue("escalator must be inside boss exit room on F" + floorNum,
                            floor.isInBossExitRoom(floor.escX, floor.escY));
                    assertFalse("escalator must not be inside boss room on F" + floorNum,
                            floor.isInBossRoom(floor.escX, floor.escY));
                    assertTrue("exit door must start locked on F" + floorNum,
                            floor.bossExitDoorLocked);
                    assertFalse("locked exit door must not be walkable on F" + floorNum,
                            floor.isWalkable(floor.bossExitDoorX, floor.bossExitDoorY));
                    assertTrue("escalator behind locked door must be unreachable on F" + floorNum,
                            dist[floor.escX][floor.escY] < 0);
                } else {
                    assertFalse("two exits must be at distinct tiles on F" + floorNum,
                            floor.escX == floor.stairX && floor.escY == floor.stairY);
                    assertEquals("Exactly 2 escalators must exist on F" + floorNum, 2, escalatorCount);
                    assertTrue("1st escalator must be reachable from start on F" + floorNum,
                            dist[floor.escX][floor.escY] >= 0);
                    assertTrue("2nd escalator must be reachable from start on F" + floorNum,
                            dist[floor.stairX][floor.stairY] >= 0);
                }
            }
        }
    }

    @Test
    public void minimapColorsUnifyEscalatorAndLegacyStairs() {
        Floor floor = new Floor(FloorType.TENANT, 4, 2);
        floor.tiles[1][0] = Floor.Tile.ESCALATOR;
        floor.tiles[2][0] = Floor.Tile.STAIRS;
        floor.visited[1][0] = true;
        floor.visited[2][0] = true;

        int expectedCorner = Color.rgba8888(0.2f, 0.9f, 0.35f, 0.92f);
        int expectedFull = Color.rgba8888(0.2f, 0.9f, 0.35f, 0.90f);
        assertEquals(expectedCorner, MallOverlayRenderer.minimapTileRgba(floor, 1, 0, false));
        assertEquals(expectedCorner, MallOverlayRenderer.minimapTileRgba(floor, 2, 0, false));
        assertEquals(expectedFull, MallOverlayRenderer.minimapTileRgba(floor, 1, 0, true));
        assertEquals(expectedFull, MallOverlayRenderer.minimapTileRgba(floor, 2, 0, true));
    }

    @Test
    public void escalatorTierTintVariesByLowerMidUpperTier() {
        float[] lower1 = MallScreen.escalatorTierTint(1);
        float[] lower50 = MallScreen.escalatorTierTint(50);
        float[] mid51 = MallScreen.escalatorTierTint(51);
        float[] mid80 = MallScreen.escalatorTierTint(80);
        float[] upper81 = MallScreen.escalatorTierTint(81);
        float[] upper100 = MallScreen.escalatorTierTint(100);

        assertEquals(1f, lower1[0], 0.001f);
        assertEquals(1f, lower1[1], 0.001f);
        assertEquals(1f, lower1[2], 0.001f);
        assertEquals(lower1[0], lower50[0], 0.001f);

        assertEquals(mid51[0], mid80[0], 0.001f);
        assertEquals(mid51[1], mid80[1], 0.001f);
        assertEquals(mid51[2], mid80[2], 0.001f);
        assertTrue("mid tier tint should differ from lower", mid51[0] < lower1[0]);

        assertEquals(upper81[0], upper100[0], 0.001f);
        assertEquals(upper81[1], upper100[1], 0.001f);
        assertEquals(upper81[2], upper100[2], 0.001f);
        assertTrue("upper tier tint should differ from mid", upper81[2] > mid51[2]);
    }

    @Test
    public void nearestEscalatorOffsetSelectsCloserOfTwoExits() {
        Floor floor = new Floor(FloorType.TENANT, 30, 30);
        floor.escX = 25;
        floor.escY = 25;
        floor.stairX = 6;
        floor.stairY = 4;

        int[] nearStair = MallScreen.nearestEscalatorOffset(floor, 3, 2);
        assertEquals(3, nearStair[0]);
        assertEquals(2, nearStair[1]);

        int[] nearEsc = MallScreen.nearestEscalatorOffset(floor, 22, 24);
        assertEquals(3, nearEsc[0]);
        assertEquals(1, nearEsc[1]);
    }

    @Test
    public void localizationUsesEscalatorInBothJapaneseAndEnglish() {
        Localization.Language prev = Localization.getLanguage();
        try {
            String[] keys = {
                    "msg.stairs_hint",
                    "msg.info_desk",
                    "help.tv.confirm",
                    "help.kb.attack",
                    "help.sys.dp1"
            };
            Localization.setLanguage(Localization.Language.JAPANESE);
            for (String key : keys) {
                String text = Localization.t(key, "北", 5);
                assertTrue("JA " + key + " must mention エスカレーター: " + text,
                        text.contains("エスカレーター"));
                assertFalse("JA " + key + " must not mention 階段: " + text,
                        text.contains("階段"));
            }

            Localization.setLanguage(Localization.Language.ENGLISH);
            for (String key : keys) {
                String text = Localization.t(key, "north", 5);
                assertTrue("EN " + key + " must mention escalator: " + text,
                        text.toLowerCase().contains("escalator"));
                assertFalse("EN " + key + " must not mention stairs: " + text,
                        text.toLowerCase().contains("stairs"));
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void sourceContractsUnifyEventAndRendering() throws IOException {
        File root = resolveRepoRoot();
        String screenSrc = readUtf8(new File(root, "core/src/com/nutomu/dopaminemall/MallScreen.java"));
        assertFalse("MallScreen must not emit legacy stairs_up event", screenSrc.contains("\"stairs_up\""));
        assertTrue("MallScreen must emit escalator_up event", screenSrc.contains("recordEvent(\"escalator_up\")"));
        assertFalse("MallScreen must not render sprites.stairs for floor exits", screenSrc.contains("sprites.stairs"));

        String overlaySrc = readUtf8(new File(root, "core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java"));
        assertFalse("MallOverlayRenderer must not use legacy blue stairs marker color",
                overlaySrc.contains("0.2f, 0.45f, 1f"));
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
