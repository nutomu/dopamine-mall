package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #927: 同一 Y 行の連続壁ランをテクスチャ種別ごとに最大3パスへ分離し、
 * テナント交差点での tilesAtlas ⇔ shopInteriorWallAtlas テクスチャ往復（flush）を
 * 見た目・前後関係不変で圧縮することを検証する単体テスト。
 */
public class WallPassSeparationTest {

    @Test
    public void findWallRunEndGroupsOnlySameRowContiguousWalls() {
        List<MallScreen.Renderable> list = new ArrayList<MallScreen.Renderable>();
        // y=5 のアイテム → 壁3枚 → 地形1枚
        list.add(makeRenderable(MallScreen.Renderable.KIND_ITEM, 1, 5));
        list.add(makeRenderable(MallScreen.Renderable.KIND_WALL, 2, 5));
        list.add(makeRenderable(MallScreen.Renderable.KIND_WALL, 3, 5));
        list.add(makeRenderable(MallScreen.Renderable.KIND_WALL, 4, 5));
        list.add(makeRenderable(MallScreen.Renderable.KIND_TERRAIN, 5, 5));
        // y=6 の壁2枚（直前に別種別あり）
        list.add(makeRenderable(MallScreen.Renderable.KIND_WALL, 1, 6));
        list.add(makeRenderable(MallScreen.Renderable.KIND_WALL, 2, 6));
        // y=7 の壁2枚（y=6 の壁の直後だが footY が異なるので必ず別ランになる）
        list.add(makeRenderable(MallScreen.Renderable.KIND_WALL, 1, 7));
        list.add(makeRenderable(MallScreen.Renderable.KIND_WALL, 2, 7));

        assertEquals(4, MallScreen.findWallRunEnd(list, 1));
        assertEquals(7, MallScreen.findWallRunEnd(list, 5));
        assertEquals(9, MallScreen.findWallRunEnd(list, 7));
    }

    @Test
    public void renderCallsDrawRenderablesAndSeparatesWallRunPasses() throws IOException {
        String src = readMallScreenSource();

        int shadowIdx = src.indexOf("drawRenderableShadows();");
        int renderablesIdx = src.indexOf("drawRenderables(bob);", shadowIdx);
        assertTrue("drawRenderableShadows call not found", shadowIdx >= 0);
        assertTrue("drawRenderables(bob) should run right after drawRenderableShadows()",
                renderablesIdx > shadowIdx);

        String runBody = extractMethodBody(src, "private void drawWallRun(int start, int end)");
        int skipShopIdx = runBody.indexOf("if (!hasShopWall)");
        int skipOverlayIdx = runBody.indexOf("if (!hasShopWallOverlay)");
        assertTrue("drawWallRun should skip pass 2 when no shop interior wall exists in run",
                skipShopIdx >= 0);
        assertTrue("drawWallRun should skip pass 3 when no shop wall overlay exists in run",
                skipOverlayIdx > skipShopIdx);

        String pass1 = runBody.substring(0, skipShopIdx);
        String pass2 = runBody.substring(skipShopIdx, skipOverlayIdx);
        String pass3 = runBody.substring(skipOverlayIdx);

        // パス1: tilesAtlas のみ（shopInteriorWallTexture を呼ばない）
        assertTrue("pass 1 should draw wallAutoTopTexture",
                pass1.contains("sprites.wallAutoTopTexture("));
        assertTrue("pass 1 should draw regular wall base",
                pass1.contains("drawRegularWallBase("));
        assertFalse("pass 1 must not switch to shopInteriorWallTexture",
                pass1.contains("sprites.shopInteriorWallTexture("));

        // パス2: shopInteriorWallAtlas のみ（tilesAtlas 側の描画を呼ばない）
        assertTrue("pass 2 should draw shopInteriorWallTexture",
                pass2.contains("sprites.shopInteriorWallTexture("));
        assertFalse("pass 2 must not draw wallAutoTopTexture",
                pass2.contains("sprites.wallAutoTopTexture("));
        assertFalse("pass 2 must not draw wall overlay",
                pass2.contains("drawWallOverlay("));

        // パス3: 店舗内壁の装飾・デカールのみ（shopInteriorWallTexture を呼ばない）
        assertTrue("pass 3 should draw shop wall overlay",
                pass3.contains("drawWallOverlay("));
        assertFalse("pass 3 must not draw shopInteriorWallTexture",
                pass3.contains("sprites.shopInteriorWallTexture("));
    }

    @Test
    public void wallRunBatchingReducesTextureSwitchesAndPreservesLayerOrderOn3F() {
        final int TEX_TILES = 1;
        final int TEX_SHOP_WALL = 2;
        final int TEX_WORLD = 3;

        int seeds = 20;
        int legacyPeakSum = 0;
        int batchedPeakSum = 0;
        int legacyPeakMax = 0;
        int batchedPeakMax = 0;

        for (int s = 0; s < seeds; s++) {
            MallScreen screen = new MallScreen(null);
            screen.floorNumber = 3;
            screen.loadFloorWithSeed(20270103L + s * 997L);
            screen.enemies.clear();
            Floor f = screen.floor;
            for (int y = 0; y < f.h; y++) {
                for (int x = 0; x < f.w; x++) {
                    f.visited[x][y] = true;
                }
            }
            MallScreen.LowerMallStyleCache styleCache = new MallScreen.LowerMallStyleCache();
            styleCache.ensure(f, 3);

            int bestLegacy = 0;
            int bestBatched = 0;
            // 画面サイズ（幅約20タイル×高さ約13タイル）でフロア全体を2タイル刻み走査
            int halfW = 10;
            int halfH = 7;
            for (int cy = halfH; cy < f.h - halfH; cy += 2) {
                for (int cx = halfW; cx < f.w - halfW; cx += 2) {
                    screen.collectRenderables(cx - halfW, cx + halfW, cy - halfH, cy + halfH);
                    screen.sortRenderables();

                    int legacySwitches = simulateSwitches(
                            screen, styleCache, false, TEX_TILES, TEX_SHOP_WALL, TEX_WORLD);
                    int batchedSwitches = simulateSwitches(
                            screen, styleCache, true, TEX_TILES, TEX_SHOP_WALL, TEX_WORLD);

                    assertTrue("batched switches should never exceed legacy switches",
                            batchedSwitches <= legacySwitches);
                    if (legacySwitches > bestLegacy) {
                        bestLegacy = legacySwitches;
                        bestBatched = batchedSwitches;
                    }
                }
            }
            legacyPeakSum += bestLegacy;
            batchedPeakSum += bestBatched;
            if (bestLegacy > legacyPeakMax) {
                legacyPeakMax = bestLegacy;
            }
            if (bestBatched > batchedPeakMax) {
                batchedPeakMax = bestBatched;
            }
        }

        double legacyAvg = legacyPeakSum / (double) seeds;
        double batchedAvg = batchedPeakSum / (double) seeds;
        double reduction = 1.0 - (batchedAvg / legacyAvg);
        System.out.printf(
                "[WallPassSeparationTest] 3F 20-seed peak texture switches: legacyAvg=%.1f (max=%d) -> batchedAvg=%.1f (max=%d), reduction=%.1f%%%n",
                legacyAvg, legacyPeakMax, batchedAvg, batchedPeakMax, reduction * 100.0);
        assertTrue(String.format(
                "Expected >= 40%% flush reduction on 3F tenant intersections, got legacyAvg=%.1f batchedAvg=%.1f (%.1f%%), max %d -> %d",
                legacyAvg, batchedAvg, reduction * 100.0, legacyPeakMax, batchedPeakMax),
                reduction >= 0.40);
    }

    private static int simulateSwitches(
            MallScreen screen, MallScreen.LowerMallStyleCache styleCache,
            boolean useWallRuns, int texTiles, int texShopWall, int texWorld) {
        int switches = 0;
        int currentTex = 0;
        List<MallScreen.Renderable> list = screen.renderables;
        Map<Integer, Integer> lastStageByTile = new HashMap<Integer, Integer>();
        float prevNonWallFootY = Float.POSITIVE_INFINITY;

        int i = 0;
        int n = list.size();
        while (i < n) {
            MallScreen.Renderable r = list.get(i);
            if (r.kind == MallScreen.Renderable.KIND_WALL) {
                if (!useWallRuns) {
                    int[] state = new int[] {currentTex, switches};
                    emitSingleWallLegacy(screen, styleCache, r, texTiles, texShopWall, state);
                    currentTex = state[0];
                    switches = state[1];
                    i++;
                } else {
                    int end = MallScreen.findWallRunEnd(list, i);
                    float runFootY = r.footY;
                    assertTrue("footY order must remain non-increasing across runs",
                            runFootY <= prevNonWallFootY);
                    prevNonWallFootY = runFootY;

                    boolean hasShopWall = false;
                    boolean hasShopWallOverlay = false;
                    // パス1: tilesAtlas
                    for (int k = i; k < end; k++) {
                        MallScreen.Renderable w = list.get(k);
                        assertEquals("all walls in a run must share footY", 0, Float.compare(runFootY, w.footY));
                        int tileKey = w.y * 10000 + w.x;
                        LowerMallStyle.ShopInteriorStyle style = styleCache.wallShopStyleAt(w.x, w.y);
                        if (currentTex != texTiles) {
                            currentTex = texTiles;
                            switches++;
                        }
                        recordStage(lastStageByTile, tileKey, 1);
                        if (style != null) {
                            hasShopWall = true;
                            if (screen.hasWallOverlay(w.x, w.y, style)) {
                                hasShopWallOverlay = true;
                            }
                        } else if (screen.hasWallOverlay(w.x, w.y, null)) {
                            recordStage(lastStageByTile, tileKey, 3);
                        }
                    }
                    // パス2: shopInteriorWallAtlas
                    if (hasShopWall) {
                        for (int k = i; k < end; k++) {
                            MallScreen.Renderable w = list.get(k);
                            LowerMallStyle.ShopInteriorStyle style = styleCache.wallShopStyleAt(w.x, w.y);
                            if (style == null) {
                                continue;
                            }
                            if (currentTex != texShopWall) {
                                currentTex = texShopWall;
                                switches++;
                            }
                            recordStage(lastStageByTile, w.y * 10000 + w.x, 2);
                        }
                    }
                    // パス3: tilesAtlas（店舗内壁オーバーレイ）
                    if (hasShopWallOverlay) {
                        for (int k = i; k < end; k++) {
                            MallScreen.Renderable w = list.get(k);
                            LowerMallStyle.ShopInteriorStyle style = styleCache.wallShopStyleAt(w.x, w.y);
                            if (style == null || !screen.hasWallOverlay(w.x, w.y, style)) {
                                continue;
                            }
                            if (currentTex != texTiles) {
                                currentTex = texTiles;
                                switches++;
                            }
                            recordStage(lastStageByTile, w.y * 10000 + w.x, 3);
                        }
                    }
                    i = end;
                }
            } else {
                assertTrue("footY order must remain non-increasing", r.footY <= prevNonWallFootY);
                prevNonWallFootY = r.footY;
                int tex = (r.kind == MallScreen.Renderable.KIND_SPANNING_SPRITE
                        || r.kind == MallScreen.Renderable.KIND_TERRAIN) ? texWorld : texTiles;
                if (currentTex != tex) {
                    currentTex = tex;
                    switches++;
                }
                i++;
            }
        }
        return switches;
    }

    private static void emitSingleWallLegacy(
            MallScreen screen, MallScreen.LowerMallStyleCache styleCache,
            MallScreen.Renderable w, int texTiles, int texShopWall, int[] state) {
        LowerMallStyle.ShopInteriorStyle style = styleCache.wallShopStyleAt(w.x, w.y);
        if (state[0] != texTiles) {
            state[0] = texTiles;
            state[1]++;
        }
        if (style != null) {
            if (state[0] != texShopWall) {
                state[0] = texShopWall;
                state[1]++;
            }
        }
        if (screen.hasWallOverlay(w.x, w.y, style)) {
            if (state[0] != texTiles) {
                state[0] = texTiles;
                state[1]++;
            }
        }
    }

    private static void recordStage(Map<Integer, Integer> lastStageByTile, int tileKey, int stage) {
        Integer prev = lastStageByTile.get(tileKey);
        if (prev != null) {
            assertTrue("wall tile layer order must be strictly increasing (top -> front -> overlay)",
                    stage > prev);
        }
        lastStageByTile.put(tileKey, stage);
    }

    private static MallScreen.Renderable makeRenderable(int kind, int x, int y) {
        MallScreen.Renderable r = new MallScreen.Renderable();
        r.kind = kind;
        r.x = x;
        r.y = y;
        r.footX = x * MallScreen.TILE;
        r.footY = -y * MallScreen.TILE;
        r.id = y * 10000 + x;
        return r;
    }

    private static String readMallScreenSource() throws IOException {
        File srcFile = new File("core/src/com/nutomu/dopaminemall/MallScreen.java");
        if (!srcFile.exists()) {
            srcFile = new File("src/com/nutomu/dopaminemall/MallScreen.java");
        }
        assertTrue("MallScreen.java should be locatable", srcFile.exists());
        return new String(Files.readAllBytes(srcFile.toPath()), StandardCharsets.UTF_8);
    }

    private static String extractMethodBody(String src, String signature) {
        int start = src.indexOf(signature);
        assertTrue("method not found: " + signature, start >= 0);
        int braceStart = src.indexOf('{', start);
        assertTrue("opening brace not found: " + signature, braceStart >= 0);
        int depth = 0;
        for (int i = braceStart; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return src.substring(braceStart, i + 1);
                }
            }
        }
        throw new AssertionError("unclosed method body: " + signature);
    }
}
