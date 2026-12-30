package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #593（案B）: 主人公歩行・敵描画ホットパスのスプライト名テーブルキャッシュと
 * TextureRegion/Norm エントリ配列キャッシュの等価性・境界・破棄・呼び出し構造を検証する。
 */
public class CharacterSpriteCacheTest {

    private static final String SPRITES_PATH = "core/src/com/nutomu/dopaminemall/Sprites.java";
    private static final String MALL_SCREEN_PATH = "core/src/com/nutomu/dopaminemall/MallScreen.java";
    private static final String CHARACTERS_ATLAS_PATH = "android/assets/sprites2d/characters.atlas";

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, SPRITES_PATH).isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, SPRITES_PATH).isFile()) {
            return parent;
        }
        throw new IllegalStateException("Could not locate repository root from user.dir=" + cwd);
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

    @Test
    public void heroSpriteNameCacheMatchesFormatAndReusesInstances() {
        for (int dir = 0; dir < 8; dir++) {
            for (int frame = 0; frame < 8; frame++) {
                String expected = "hero_d" + dir + "_f" + frame;
                String first = Sprites.heroSpriteNameStatic(dir, frame);
                String second = Sprites.heroSpriteNameStatic(dir, frame);
                assertEquals(expected, first);
                assertSame("Cached hero sprite name instance should be reused", first, second);
            }
        }
        // 範囲外入力は例外を出さず従来形式を返す
        assertEquals("hero_d-1_f0", Sprites.heroSpriteNameStatic(-1, 0));
        assertEquals("hero_d8_f9", Sprites.heroSpriteNameStatic(8, 9));
    }

    @Test
    public void enemySpriteNameCacheMatchesAllKindsBossDirFrameAndReusesInstances() {
        boolean sawChibi = false;
        boolean sawSingle = false;

        for (Enemy.Kind kind : Enemy.Kind.values()) {
            for (int b = 0; b < 2; b++) {
                boolean isBoss = (b == 1);
                String chibiKey = Sprites.enemyChibiKeyStatic(kind, isBoss);
                byte mode = Sprites.enemySpriteMode(kind, isBoss);
                if (chibiKey != null) {
                    sawChibi = true;
                    assertEquals(3, mode);
                    for (int dir = 0; dir < 8; dir++) {
                        for (int frame = 0; frame < 8; frame++) {
                            String expected = chibiKey + "_d" + dir + "_f" + frame;
                            String first = Sprites.enemySpriteNameStatic(kind, dir, frame, isBoss);
                            String second = Sprites.enemySpriteNameStatic(kind, dir, frame, isBoss);
                            assertEquals(expected, first);
                            assertSame("Cached chibi enemy sprite name should be reused", first, second);
                            // frame >= 8 は % 8 と等価
                            assertSame(first, Sprites.enemySpriteNameStatic(kind, dir, frame + 8, isBoss));
                        }
                    }
                } else {
                    String base0 = Sprites.enemySpriteNameStatic(kind, 0, 0, isBoss);
                    String base0Again = Sprites.enemySpriteNameStatic(kind, 0, 5, isBoss);
                    assertSame("Non-chibi enemy sprite name should ignore frame and reuse instance",
                            base0, base0Again);
                    if (mode == 1) {
                        sawSingle = true;
                    } else {
                        throw new AssertionError("Unexpected enemy sprite mode: " + mode);
                    }
                }
            }
        }
        assertTrue("Expected at least one chibi enemy", sawChibi);
        assertTrue("Expected at least one single-image enemy", sawSingle);
    }

    @Test
    public void allEnemyKindsResolveToExistingCharactersAtlasRegions() throws IOException {
        File root = resolveRepoRoot();
        String atlasText = readUtf8(new File(root, CHARACTERS_ATLAS_PATH));
        Set<String> regions = new HashSet<String>();
        for (String raw : atlasText.split("\n")) {
            String line = raw.replace("\r", "");
            if (line.isEmpty() || line.charAt(0) == ' ' || line.charAt(0) == '\t') {
                continue;
            }
            if (line.indexOf(':') >= 0) {
                continue;
            }
            String trimmed = line.trim();
            if (!trimmed.endsWith(".png")) {
                regions.add(trimmed);
            }
        }

        Set<String> missing = new TreeSet<String>();
        for (Enemy.Kind kind : Enemy.Kind.values()) {
            for (int b = 0; b < 2; b++) {
                boolean isBoss = (b == 1);
                byte mode = Sprites.enemySpriteMode(kind, isBoss);
                if (mode == 3) {
                    for (int dir = 0; dir < 8; dir++) {
                        for (int frame = 0; frame < 8; frame++) {
                            String name = Sprites.enemySpriteNameStatic(kind, dir, frame, isBoss);
                            if (!regions.contains(name)) {
                                missing.add(kind + "(boss=" + isBoss + "):" + name);
                            }
                        }
                    }
                } else {
                    String name = Sprites.enemySpriteNameStatic(kind, 0, 0, isBoss);
                    if (!regions.contains(name)) {
                        missing.add(kind + "(boss=" + isBoss + "):" + name);
                    }
                }
            }
        }
        assertTrue("Enemy sprite regions missing from characters.atlas: " + missing, missing.isEmpty());
    }

    @Test
    public void mallScreenAndSpritesUseCachedDrawEntryHotPathAndClearOnDispose() throws IOException {
        File root = resolveRepoRoot();
        String spritesText = readUtf8(new File(root, SPRITES_PATH));
        String mallText = readUtf8(new File(root, MALL_SCREEN_PATH));

        // dispose() で新しい配列キャッシュをクリアしていること
        int disposeIdx = spritesText.indexOf("public void dispose()");
        assertTrue("dispose() must exist", disposeIdx >= 0);
        String disposeBody = spritesText.substring(disposeIdx);
        assertTrue("dispose() must clear character draw caches",
                disposeBody.contains("clearCharacterDrawCaches();"));

        // 境界ガード（dir & 7 / frame & 7）が drawHero/drawEnemy のエントリ取得に入っていること
        int heroEntryIdx = spritesText.indexOf("CharacterDrawEntry heroDrawEntry(");
        assertTrue("heroDrawEntry must exist", heroEntryIdx >= 0);
        String heroEntryBody = spritesText.substring(heroEntryIdx, heroEntryIdx + 400);
        assertTrue("heroDrawEntry must guard dir & 7", heroEntryBody.contains("dir & 7"));
        assertTrue("heroDrawEntry must guard frame & 7", heroEntryBody.contains("frame & 7"));

        // MallScreen.drawCharacter(Enemy e) と drawPlayer() が drawEnemy / drawHero を使うこと
        int drawEnemyIdx = mallText.indexOf("private void drawCharacter(Enemy e)");
        assertTrue("drawCharacter(Enemy e) must exist", drawEnemyIdx >= 0);
        int drawEnemyEnd = mallText.indexOf("private void drawNpc(", drawEnemyIdx);
        String drawEnemyBody = mallText.substring(drawEnemyIdx, drawEnemyEnd);
        assertTrue("drawCharacter(Enemy e) must call sprites.drawEnemy(",
                drawEnemyBody.contains("sprites.drawEnemy(batch, e.kind, e.isBoss, e.facing, frame, px, py, height);"));

        int drawPlayerIdx = mallText.indexOf("private void drawPlayer(float bob)");
        assertTrue("drawPlayer must exist", drawPlayerIdx >= 0);
        int drawPlayerEnd = mallText.indexOf("private boolean playerMoving()", drawPlayerIdx);
        String drawPlayerBody = mallText.substring(drawPlayerIdx, drawPlayerEnd);
        assertTrue("drawPlayer must call sprites.drawHero(",
                drawPlayerBody.contains("sprites.drawHero(batch, playerFacing, walkFrame(), px, py, TILE);"));
        assertTrue("drawPlayer should keep heroActionSpriteName outside cache scope",
                drawPlayerBody.contains("sprites.heroActionSpriteName(heroAction, frame)"));
    }
}
