package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #432: {@code MallScreen.render()} のワールド {@code ShapeRenderer} パスを
 * 描画対象0件の空フレーム（下層 1〜50F の通常探索時など）でスキップし、
 * 各7条件の単一ソース判定および対象ありフレームでの GL ブレンド状態復元を検証するテスト。
 */
public class WorldShapePassSkipTest {

    private static final String MALL_SCREEN_PATH = "core/src/com/nutomu/dopaminemall/MallScreen.java";

    private static final class ShapePassTestScreen extends MallScreen {
        ShapePassTestScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
            this.floorNumber = 1;
            loadFloorWithSeed(20261226L);
            this.enemies.clear();
            clearWorldShapeEffectsForTest();
        }
    }

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, MALL_SCREEN_PATH).isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, MALL_SCREEN_PATH).isFile()) {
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
    public void needsWorldShapePassPureHelperCoversAllSevenFlags() {
        assertFalse("全7条件がfalseなら空フレームとしてスキップすること",
                MallScreen.needsWorldShapePass(false, false, false, false, false, false, false));

        // 各要素1つだけが有効な場合に必ず true を返すこと
        assertTrue("階層オーバーレイ単独でtrue",
                MallScreen.needsWorldShapePass(true, false, false, false, false, false, false));
        assertTrue("暗いフロア端フェード単独でtrue",
                MallScreen.needsWorldShapePass(false, true, false, false, false, false, false));
        assertTrue("可視巨大ボス単独でtrue",
                MallScreen.needsWorldShapePass(false, false, true, false, false, false, false));
        assertTrue("地雷爆発単独でtrue",
                MallScreen.needsWorldShapePass(false, false, false, true, false, false, false));
        assertTrue("カート衝撃波単独でtrue",
                MallScreen.needsWorldShapePass(false, false, false, false, true, false, false));
        assertTrue("投擲衝撃波単独でtrue",
                MallScreen.needsWorldShapePass(false, false, false, false, false, true, false));
        assertTrue("無テクスチャパーティクル単独でtrue",
                MallScreen.needsWorldShapePass(false, false, false, false, false, false, true));
        assertTrue("全条件trueでtrue",
                MallScreen.needsWorldShapePass(true, true, true, true, true, true, true));
    }

    @Test
    public void hasThemeOverlayChecksAlphaThreshold() {
        assertFalse(MallScreen.hasThemeOverlay(null));
        assertFalse(MallScreen.hasThemeOverlay(new float[] {1f, 1f, 1f}));
        assertFalse(MallScreen.hasThemeOverlay(new float[] {1f, 0.96f, 0.85f, 0f}));
        assertFalse(MallScreen.hasThemeOverlay(new float[] {1f, 0.96f, 0.85f, -0.05f}));
        assertTrue(MallScreen.hasThemeOverlay(new float[] {0.85f, 0.88f, 1f, 0.08f}));
    }

    @Test
    public void emptyLowerFloorFrameSkipsWorldShapePassWithoutGlCalls() {
        ShapePassTestScreen screen = new ShapePassTestScreen();
        GL20 prevGl = Gdx.gl;
        Gdx.gl = null;
        try {
            assertFalse("1F通常探索の空フレームでは needsWorldShapePass() が false",
                    screen.needsWorldShapePass());
            // Gdx.gl == null, shapes == null の状態でも一切GL/ShapeRendererを呼ばずにfalseで返ること
            assertFalse("空フレームでは drawWorldShapePass() がGL呼び出しなしでスキップされること",
                    screen.drawWorldShapePass());

            screen.floorNumber = 50;
            assertFalse("50F（下層上限）の空フレームでもスキップされること",
                    screen.drawWorldShapePass());
        } finally {
            Gdx.gl = prevGl;
        }
    }

    @Test
    public void themeOverlayEnablesWorldShapePassFromFloor51() {
        ShapePassTestScreen screen = new ShapePassTestScreen();
        screen.floorNumber = 1;
        assertFalse(screen.needsWorldShapePass());
        screen.floorNumber = 50;
        assertFalse(screen.needsWorldShapePass());

        screen.floorNumber = 51;
        assertTrue("51F（中層）はオーバーレイalpha>0のためtrue", screen.needsWorldShapePass());
        screen.floorNumber = 81;
        assertTrue("81F（上層）はオーバーレイalpha>0のためtrue", screen.needsWorldShapePass());
        screen.floorNumber = 90;
        assertTrue("90F（最上層）はオーバーレイalpha>0のためtrue", screen.needsWorldShapePass());
    }

    @Test
    public void darkFloorEdgeFadeTogglesWorldShapePass() {
        ShapePassTestScreen screen = new ShapePassTestScreen();
        assertFalse(screen.needsWorldShapePass());

        screen.setDarkFloorEdgeFadeForTest(true);
        assertTrue("darkFloorEdgeFade有効時はtrue", screen.needsWorldShapePass());

        screen.setDarkFloorEdgeFadeForTest(false);
        assertFalse("darkFloorEdgeFade無効時はfalseに戻る", screen.needsWorldShapePass());
    }

    @Test
    public void giantBossMarkerRequiresBothGiantAndVisible() {
        ShapePassTestScreen screen = new ShapePassTestScreen();
        // 全タイル未訪問にして可視性を制御する
        for (int x = 0; x < screen.floor.visited.length; x++) {
            for (int y = 0; y < screen.floor.visited[x].length; y++) {
                screen.floor.visited[x][y] = false;
            }
        }

        // 通常敵が可視でも巨大ボス部位マーカーは不要
        Enemy mob = new Enemy(Enemy.Kind.SHOPLIFTER, 2, 2, 1, false);
        screen.floor.visited[2][2] = true;
        screen.enemies.add(mob);
        assertFalse("通常敵のみ可視ではfalse", screen.needsWorldShapePass());

        // 巨大ボスが未訪問タイル上にある場合は不可視のため不要
        Enemy giant = new Enemy(Enemy.Kind.GIANT_MASCOT, 5, 5, 50, true);
        screen.enemies.add(giant);
        assertFalse("不可視の巨大ボスはfalse", screen.needsWorldShapePass());

        // 巨大ボスの占有タイルのうち1マスでも可視になっても、部位マーカー表示がデフォルト OFF なら不要（Issue #775）
        screen.floor.visited[6][6] = true;
        assertFalse("部位マーカー表示OFF時は可視の巨大ボスがいてもfalse", screen.needsWorldShapePass());

        // デバッグメニューで部位マーカー表示を ON にすると必要になる
        screen.showGiantPartMarkers = true;
        assertTrue("部位マーカー表示ONかつ可視の巨大ボスがいればtrue", screen.needsWorldShapePass());
    }

    @Test
    public void mineCartThrowImpactEffectsToggleWorldShapePass() {
        ShapePassTestScreen screen = new ShapePassTestScreen();
        assertFalse(screen.needsWorldShapePass());

        screen.triggerMineExplosionForTest(3, 3);
        assertTrue("地雷爆発アクティブ時はtrue", screen.needsWorldShapePass());
        screen.clearWorldShapeEffectsForTest();
        assertFalse(screen.needsWorldShapePass());

        screen.addCartImpactEffectForTest(3f, 3f, true, 0.2f);
        assertTrue("カート衝撃波アクティブ時はtrue", screen.needsWorldShapePass());
        screen.clearWorldShapeEffectsForTest();
        assertFalse(screen.needsWorldShapePass());

        screen.addThrowImpactEffectForTest(4f, 4f, false, 0.18f);
        assertTrue("投擲衝撃波アクティブ時はtrue", screen.needsWorldShapePass());
        screen.clearWorldShapeEffectsForTest();
        assertFalse(screen.needsWorldShapePass());
    }

    @Test
    public void onlyUntexturedParticlesTriggerWorldShapePass() {
        ShapePassTestScreen screen = new ShapePassTestScreen();
        assertFalse(screen.needsWorldShapePass());

        // テクスチャ付き（霧など）は SpriteBatch 側で描くため ShapeRenderer パスは不要
        screen.addParticleForTest(2f, 2f, new TextureRegion());
        assertFalse("テクスチャ付きパーティクルのみならfalse", screen.needsWorldShapePass());

        // 無テクスチャパーティクルが1件でもあれば true
        screen.addParticleForTest(2f, 2f, null);
        assertTrue("無テクスチャパーティクルが混在すればtrue", screen.needsWorldShapePass());

        screen.clearWorldShapeEffectsForTest();
        assertFalse(screen.needsWorldShapePass());
    }

    @Test
    public void drawWorldShapePassUsesSingleSourcePredicatesAndRestoresBlendState() throws IOException {
        File root = resolveRepoRoot();
        String text = readUtf8(new File(root, MALL_SCREEN_PATH));

        // render() が drawWorldShapePass() を呼び出し、直書きの shapes.begin を持たないこと
        int afterThrowIdx = text.indexOf("drawThrowAnimBatchEffects();");
        int overlaySpritesIdx = text.indexOf("drawWorldOverlaySpritesAndLabels();", afterThrowIdx);
        assertTrue(afterThrowIdx > 0 && overlaySpritesIdx > afterThrowIdx);
        String renderSlice = text.substring(afterThrowIdx, overlaySpritesIdx);
        assertTrue("render() は drawWorldShapePass() を呼ぶこと",
                renderSlice.contains("drawWorldShapePass();"));
        assertFalse("render() にワールド shapes.begin が直書きされていないこと",
                renderSlice.contains("shapes.begin("));

        // drawWorldShapePass() 内の順序検証: 事前判定 → glEnable → glBlendFunc → begin → end → glDisable
        int methodStart = text.indexOf("boolean drawWorldShapePass() {");
        int methodEnd = text.indexOf("void setDarkFloorEdgeFadeForTest(", methodStart);
        assertTrue(methodStart > 0 && methodEnd > methodStart);
        String passBody = text.substring(methodStart, methodEnd);

        int guardIdx = passBody.indexOf("if (!needsWorldShapePass(");
        int enableIdx = passBody.indexOf("Gdx.gl.glEnable(GL20.GL_BLEND);");
        int blendFuncIdx = passBody.indexOf("Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);");
        int projIdx = passBody.indexOf("shapes.setProjectionMatrix(camera.combined);");
        int beginIdx = passBody.indexOf("shapes.begin(ShapeRenderer.ShapeType.Filled);");
        int endIdx = passBody.indexOf("shapes.end();");
        int disableIdx = passBody.indexOf("Gdx.gl.glDisable(GL20.GL_BLEND);");

        assertTrue("事前判定が glEnable より前にあること", guardIdx > 0 && guardIdx < enableIdx);
        assertTrue("glEnable -> glBlendFunc -> setProjectionMatrix -> begin -> end -> glDisable の順であること",
                enableIdx < blendFuncIdx
                        && blendFuncIdx < projIdx
                        && projIdx < beginIdx
                        && beginIdx < endIdx
                        && endIdx < disableIdx);

        // 各描画メソッドが単一ソースの判定ヘルパーを利用していること
        assertTrue(text.contains("if (!hasDarkFloorEdgeFade()) {"));
        assertTrue(text.contains("if (!isGiantPartMarkerVisible(e)) {"));
        assertTrue(text.contains("if (!hasActiveMineExplosions()) {"));
        assertTrue(text.contains("if (!hasActiveCartImpactShapeEffects()) {"));
        assertTrue(text.contains("if (!hasActiveThrowImpactShapeEffects()) {"));
        assertTrue(passBody.contains("if (!isUntexturedParticle(p)) {"));
    }
}
