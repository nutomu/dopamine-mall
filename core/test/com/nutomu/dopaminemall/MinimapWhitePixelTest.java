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
 * MallOverlayRenderer.drawMinimap() の背景・枠・動的マーカー描画が whitePixel による
 * 単一 SpriteBatch パスへ統合され、ShapeRenderer 切替が除去されていることを検証する回帰テスト（Issue #431）。
 */
public class MinimapWhitePixelTest {

    private static final String OVERLAY_RENDERER_PATH = "core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java";
    private static final String MALL_SCREEN_PATH = "core/src/com/nutomu/dopaminemall/MallScreen.java";

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, OVERLAY_RENDERER_PATH).isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, OVERLAY_RENDERER_PATH).isFile()) {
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

    private static String extractDrawMinimapBody(String overlayText) {
        int sigIdx = overlayText.indexOf("List<DepositNpc.FloorNpc> floorNpcs,");
        assertTrue("drawMinimap 9-arg signature must exist", sigIdx >= 0);
        int endIdx = overlayText.indexOf("static int minimapTileRgba(", sigIdx);
        assertTrue("minimapTileRgba must follow drawMinimap", endIdx > sigIdx);
        return overlayText.substring(sigIdx, endIdx);
    }

    @Test
    public void drawMinimapUsesSingleSpriteBatchPassWithoutShapeRenderer() throws IOException {
        File root = resolveRepoRoot();
        String body = extractDrawMinimapBody(readUtf8(new File(root, OVERLAY_RENDERER_PATH)));

        assertEquals("drawMinimap must not use ShapeRenderer", 0, countOccurrences(body, "shapes.begin("));
        assertEquals("drawMinimap must not call shapes.end()", 0, countOccurrences(body, "shapes.end("));
        assertEquals("drawMinimap must call batch.begin() exactly once", 1, countOccurrences(body, "batch.begin();"));
        assertEquals("drawMinimap must call batch.end() exactly once", 1, countOccurrences(body, "batch.end();"));
        assertTrue("drawMinimap must guard against null whitePixel", body.contains("if (whitePixel == null)"));
    }

    @Test
    public void drawMinimapPreservesDrawOrderAndResetsBatchColor() throws IOException {
        File root = resolveRepoRoot();
        String body = extractDrawMinimapBody(readUtf8(new File(root, OVERLAY_RENDERER_PATH)));

        int batchBeginIdx = body.indexOf("batch.begin();");
        int ensureTexIdx = body.indexOf("ensureMinimapStaticTexture(");
        int staticDrawIdx = body.indexOf("batch.draw(staticTex,");
        int stairIdx = body.indexOf("floor.visited[floor.stairX][floor.stairY]");
        int resetIdx = body.lastIndexOf("batch.setColor(Color.WHITE);");
        int batchEndIdx = body.indexOf("batch.end();");

        assertTrue("static texture must be prepared before batch.begin()", ensureTexIdx >= 0 && ensureTexIdx < batchBeginIdx);
        assertTrue("background/border must be drawn before staticTex", batchBeginIdx < staticDrawIdx);
        assertTrue("dynamic markers must be drawn after staticTex", staticDrawIdx < stairIdx);
        assertTrue("batch color must be reset to Color.WHITE before batch.end()", resetIdx > stairIdx && resetIdx < batchEndIdx);
    }

    @Test
    public void mallScreenPassesSpritesWhitePixelToDrawMinimap() throws IOException {
        File root = resolveRepoRoot();
        String screenText = readUtf8(new File(root, MALL_SCREEN_PATH));
        assertTrue("MallScreen.drawMinimap must pass sprites.whitePixel",
                screenText.contains("depositNpcs.floorNpcs(), sprites.whitePixel);"));
    }
}
