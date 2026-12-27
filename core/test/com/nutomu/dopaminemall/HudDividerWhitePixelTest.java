package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * MallHudRenderer.drawHud() の区切り線描画が whitePixel による SpriteBatch 描画へ統合され、
 * 2回目の ShapeRenderer 切替が除去されていることを検証する回帰テスト（Issue #427）。
 */
public class HudDividerWhitePixelTest {

    private static final String HUD_RENDERER_PATH = "core/src/com/nutomu/dopaminemall/MallHudRenderer.java";
    private static final String MALL_SCREEN_PATH = "core/src/com/nutomu/dopaminemall/MallScreen.java";

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, HUD_RENDERER_PATH).isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, HUD_RENDERER_PATH).isFile()) {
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

    private static int countOccurrences(String text, String needle) {
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(needle, idx)) >= 0) {
            count++;
            idx += needle.length();
        }
        return count;
    }

    @Test
    public void dividerStyleConstantsMatchOriginalValues() {
        assertEquals(0.55f, MallHudRenderer.HUD_DIVIDER_R, 1e-6f);
        assertEquals(0.53f, MallHudRenderer.HUD_DIVIDER_G, 1e-6f);
        assertEquals(0.65f, MallHudRenderer.HUD_DIVIDER_B, 1e-6f);
        assertEquals(0.9f, MallHudRenderer.HUD_DIVIDER_A, 1e-6f);
        assertEquals(2f, MallHudRenderer.HUD_DIVIDER_HEIGHT, 1e-6f);
        assertEquals(0.55f, MallHudRenderer.HUD_STAT_SEP_R, 1e-6f);
        assertEquals(0.58f, MallHudRenderer.HUD_STAT_SEP_G, 1e-6f);
        assertEquals(0.68f, MallHudRenderer.HUD_STAT_SEP_B, 1e-6f);
        assertEquals(0.85f, MallHudRenderer.HUD_STAT_SEP_A, 1e-6f);
    }

    @Test
    public void drawHudBatchesStatSeparatorsIntoEndOfBatchPass() throws IOException {
        File root = resolveRepoRoot();
        String hudText = readUtf8(new File(root, HUD_RENDERER_PATH));

        int drawHudIdx = hudText.indexOf("void drawHud(");
        assertTrue("drawHud method must exist", drawHudIdx >= 0);
        int batchBeginIdx = hudText.indexOf("batch.begin();", drawHudIdx);
        int drawCallIdx = hudText.indexOf("drawHudDividers(s.whitePixel);", batchBeginIdx);
        assertTrue("drawHudDividers(s.whitePixel) must be called inside drawHud()", drawCallIdx > batchBeginIdx);

        String textPass = hudText.substring(batchBeginIdx, drawCallIdx);
        assertEquals("drawHud() text pass must not draw whitePixel directly (Issue #592)",
                0, countOccurrences(textPass, "batch.draw(s.whitePixel"));
        assertEquals("drawHud() should queue both attack and defense stat separators",
                2, countOccurrences(textPass, "addHudStatSeparator("));

        int helperIdx = hudText.indexOf("private void drawHudDividers(");
        int helperEndIdx = hudText.indexOf("batch.setColor(Color.WHITE);", helperIdx);
        assertTrue("drawHudDividers helper must exist and reset color", helperIdx >= 0 && helperEndIdx > helperIdx);
        String helperBody = hudText.substring(helperIdx, helperEndIdx);
        assertTrue("drawHudDividers must apply HUD_STAT_SEP_* color for vertical separators",
                helperBody.contains("batch.setColor(HUD_STAT_SEP_R, HUD_STAT_SEP_G, HUD_STAT_SEP_B, HUD_STAT_SEP_A);"));
        assertTrue("drawHudDividers must draw queued hudStatSeparators",
                helperBody.contains("hudStatSeparators[idx + 3]"));
    }

    @Test
    public void drawHudUsesSingleShapeRendererPassAndResetsBatchColor() throws IOException {
        File root = resolveRepoRoot();
        String hudText = readUtf8(new File(root, HUD_RENDERER_PATH));

        assertEquals("MallHudRenderer should only call shapes.begin() once (no 2nd ShapeRenderer switch)",
                1, countOccurrences(hudText, "shapes.begin("));

        int drawCallIdx = hudText.indexOf("drawHudDividers(s.whitePixel);");
        int batchEndIdx = hudText.indexOf("batch.end();", drawCallIdx >= 0 ? drawCallIdx : 0);
        assertTrue("drawHudDividers(s.whitePixel) must be called", drawCallIdx >= 0);
        assertTrue("drawHudDividers must run before batch.end()", batchEndIdx > drawCallIdx);

        int helperIdx = hudText.indexOf("private void drawHudDividers(");
        assertTrue("drawHudDividers helper must exist", helperIdx >= 0);
        int resetIdx = hudText.indexOf("batch.setColor(Color.WHITE);", helperIdx);
        assertTrue("drawHudDividers must reset batch color to Color.WHITE", resetIdx > helperIdx);
    }

    @Test
    public void mallScreenPassesSpritesWhitePixelToHudState() throws IOException {
        File root = resolveRepoRoot();
        String screenText = readUtf8(new File(root, MALL_SCREEN_PATH));
        assertTrue("MallScreen.drawHud must pass sprites.whitePixel to HudState",
                screenText.contains("s.whitePixel = sprites.whitePixel;"));
    }
}
