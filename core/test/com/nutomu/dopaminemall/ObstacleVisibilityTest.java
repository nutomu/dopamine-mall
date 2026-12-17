package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #148（障害物ごとの衝突メッセージ分岐と日本語グリフ収録）の単体テスト。
 */
public class ObstacleVisibilityTest {

    @Test
    public void eachObstacleTileHasDistinctBumpMessageKey() {
        Floor.Tile[] obstacles = {
            Floor.Tile.WALL,
            Floor.Tile.SHELF,
            Floor.Tile.MACHINE,
            Floor.Tile.TABLE,
            Floor.Tile.COUNTER,
            Floor.Tile.STAGE,
            Floor.Tile.SEAT,
        };
        Set<String> seenKeys = new HashSet<String>();
        for (Floor.Tile tile : obstacles) {
            assertFalse("Obstacle should not be walkable: " + tile, tile.isWalkable());
            String key = Floor.bumpMessageKey(tile);
            assertTrue("Duplicate bump key for " + tile + ": " + key, seenKeys.add(key));
            String localized = Localization.t(key);
            assertNotEquals("Missing localization for " + key, key, localized);
            assertFalse(localized.isEmpty());
        }
        assertEquals("msg.wall_bump", Floor.bumpMessageKey(null));
    }

    @Test
    public void bumpMessageKeyAtHandlesTilesAndBounds() {
        Floor floor = new Floor(FloorType.TENANT, 5, 5);
        floor.tiles[1][1] = Floor.Tile.SHELF;
        floor.tiles[2][1] = Floor.Tile.MACHINE;
        floor.tiles[3][1] = Floor.Tile.TABLE;
        floor.tiles[1][2] = Floor.Tile.COUNTER;
        floor.tiles[2][2] = Floor.Tile.STAGE;
        floor.tiles[3][2] = Floor.Tile.SEAT;

        assertEquals("msg.bump_shelf", floor.bumpMessageKeyAt(1, 1));
        assertEquals("msg.bump_machine", floor.bumpMessageKeyAt(2, 1));
        assertEquals("msg.bump_table", floor.bumpMessageKeyAt(3, 1));
        assertEquals("msg.bump_counter", floor.bumpMessageKeyAt(1, 2));
        assertEquals("msg.bump_stage", floor.bumpMessageKeyAt(2, 2));
        assertEquals("msg.bump_seat", floor.bumpMessageKeyAt(3, 2));
        // 範囲外は壁扱い
        assertEquals("msg.wall_bump", floor.bumpMessageKeyAt(-1, 0));
        assertEquals("msg.wall_bump", floor.bumpMessageKeyAt(5, 5));
    }

    @Test
    public void allJapaneseBumpMessagesExistInHudFont() throws Exception {
        File fontFile = new File("android/assets/fonts/font16.fnt");
        if (!fontFile.exists()) {
            fontFile = new File("../android/assets/fonts/font16.fnt");
        }
        if (!fontFile.exists()) {
            return;
        }
        Set<Character> glyphs = loadGlyphs(fontFile);
        String[] keys = {
            "msg.wall_bump",
            "msg.bump_shelf",
            "msg.bump_machine",
            "msg.bump_table",
            "msg.bump_counter",
            "msg.bump_stage",
            "msg.bump_seat",
            "msg.bump_cart",
        };
        for (String key : keys) {
            String text = Localization.t(key);
            assertNotEquals(key, text);
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                assertTrue("Missing glyph '" + c + "' in font16.fnt for " + key,
                        glyphs.contains(c));
            }
        }
    }

    private static Set<Character> loadGlyphs(File fntFile) throws Exception {
        Set<Character> chars = new HashSet<Character>();
        Pattern p = Pattern.compile("char id=(\\d+)");
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(fntFile), "UTF-8"));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = p.matcher(line);
                if (m.find()) {
                    chars.add((char) Integer.parseInt(m.group(1)));
                }
            }
        } finally {
            br.close();
        }
        return chars;
    }
}
