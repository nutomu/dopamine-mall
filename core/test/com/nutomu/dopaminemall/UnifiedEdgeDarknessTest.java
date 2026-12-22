package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * 左右の闇と下部メッセージ暗転を1枚の関数で統合描画するロジックの検証（Issue #294）。
 */
public class UnifiedEdgeDarknessTest {

    private static final float EPS = 1e-4f;
    private static final float LEFT_X = 0f;
    private static final float RIGHT_X = MallScreen.VIEW_W;
    private static final float SIDE_W = MallScreen.SIDE_W;

    @Test
    public void noMessageLeavesOnlySideDarkness() {
        assertEquals(0f, MallHudRenderer.computeBottomDarknessHeight(0f), EPS);
        assertEquals(0f, MallHudRenderer.computeBottomDarknessAlpha(0f, 150f, 0f), EPS);

        float leftEdge = MallHudRenderer.computeSideDarknessAlpha(LEFT_X, LEFT_X, RIGHT_X, SIDE_W);
        float center = MallHudRenderer.computeSideDarknessAlpha(RIGHT_X / 2f, LEFT_X, RIGHT_X, SIDE_W);
        float rightEdge = MallHudRenderer.computeSideDarknessAlpha(RIGHT_X, LEFT_X, RIGHT_X, SIDE_W);

        assertEquals(MallHudRenderer.SIDE_DARK_MAX_ALPHA, leftEdge, EPS);
        assertEquals(0f, center, EPS);
        assertEquals(MallHudRenderer.SIDE_DARK_MAX_ALPHA, rightEdge, EPS);
    }

    @Test
    public void overlapAtBottomCornersDoesNotExceedMaxDarkness() {
        float totalH = MallHudRenderer.computeBottomDarknessHeight(4f);
        float bottomAtFloor = MallHudRenderer.computeBottomDarknessAlpha(0f, totalH, 1f);
        float sideAtLeftEdge = MallHudRenderer.computeSideDarknessAlpha(LEFT_X, LEFT_X, RIGHT_X, SIDE_W);
        float sideAtMidLeft = MallHudRenderer.computeSideDarknessAlpha(LEFT_X + SIDE_W * 0.5f, LEFT_X, RIGHT_X, SIDE_W);

        // 左下端では左右の闇(0.92)と下部暗転(0.84)が重なっても二重加算されず 0.92 を維持する
        float combinedCorner = MallHudRenderer.computeCombinedDarknessAlpha(sideAtLeftEdge, bottomAtFloor);
        assertEquals(MallHudRenderer.SIDE_DARK_MAX_ALPHA, combinedCorner, EPS);

        // 途中位置でも max(side, bottom) であり、加算ブレンド(a+b-a*b)より濃くならない
        float combinedMid = MallHudRenderer.computeCombinedDarknessAlpha(sideAtMidLeft, bottomAtFloor);
        assertEquals(Math.max(sideAtMidLeft, bottomAtFloor), combinedMid, EPS);
        float naiveBlend = sideAtMidLeft + bottomAtFloor - sideAtMidLeft * bottomAtFloor;
        assertTrue("統合関数は二重重ねより濃くならないこと", combinedMid < naiveBlend);
    }

    @Test
    public void bottomCurveIsMonotonicAndSoftlyFadesToZeroAtTop() {
        float totalH = MallHudRenderer.computeBottomDarknessHeight(2f);
        assertTrue(totalH > 100f);

        float prev = MallHudRenderer.computeBottomDarknessAlpha(0f, totalH, 1f);
        assertEquals(MallHudRenderer.BOTTOM_DARK_MAX_ALPHA, prev, EPS);

        int steps = 40;
        for (int i = 1; i <= steps; i++) {
            float dy = totalH * ((float) i / steps);
            float cur = MallHudRenderer.computeBottomDarknessAlpha(dy, totalH, 1f);
            assertTrue("上に向かって単調減少すること (step=" + i + ")", cur <= prev + EPS);
            prev = cur;
        }
        assertEquals(0f, prev, EPS);

        // 上端直前（95%高さ）では十分に薄く、硬い境界が見えないこと
        float nearTop = MallHudRenderer.computeBottomDarknessAlpha(totalH * 0.95f, totalH, 1f);
        assertTrue("上端付近は柔らかく溶けていること: " + nearTop, nearTop < 0.04f);

        // 2行目上端位置では文字可読性を保てる濃さがあること
        float linePitch = MallOverlayRenderer.STATUS_FONT_SIZE * MallOverlayRenderer.STATUS_LINE_HEIGHT_RATIO;
        float textTopDy = MallOverlayRenderer.STATUS_BOTTOM_PADDING + 2f * linePitch;
        float behindTextTop = MallHudRenderer.computeBottomDarknessAlpha(textTopDy, totalH, 1f);
        assertTrue("テキスト背後は十分な濃さを保つこと: " + behindTextTop, behindTextTop > 0.45f);
    }

    @Test
    public void heightRisesSmoothlyWithLineCount() {
        float h1 = MallHudRenderer.computeBottomDarknessHeight(1f);
        float h15 = MallHudRenderer.computeBottomDarknessHeight(1.5f);
        float h2 = MallHudRenderer.computeBottomDarknessHeight(2f);
        float h4 = MallHudRenderer.computeBottomDarknessHeight(4f);

        assertTrue(h1 < h15 && h15 < h2 && h2 < h4);
        assertEquals((h1 + h2) * 0.5f, h15, EPS);
    }

    @Test
    public void dopamineDangerRedAppliesOnlyToSideDarknessNotBottomCenter() {
        float totalH = MallHudRenderer.computeBottomDarknessHeight(3f);
        float bottomA = MallHudRenderer.computeBottomDarknessAlpha(0f, totalH, 1f);

        // ダンジョン中央下部（sideAlpha = 0）では赤み 0
        float centerCombined = MallHudRenderer.computeCombinedDarknessAlpha(0f, bottomA);
        assertEquals(0f, MallHudRenderer.computeCombinedDarknessRed(0f, centerCombined, 1f), EPS);

        // 左端（sideAlpha = 0.92 >= bottomA）では従来の赤み 0.55 を維持
        float sideEdge = MallHudRenderer.SIDE_DARK_MAX_ALPHA;
        float edgeCombined = MallHudRenderer.computeCombinedDarknessAlpha(sideEdge, bottomA);
        assertEquals(MallHudRenderer.SIDE_DARK_DANGER_RED,
                MallHudRenderer.computeCombinedDarknessRed(sideEdge, edgeCombined, 1f), EPS);

        // DP 通常時（danger = 0）は赤み 0
        assertEquals(0f, MallHudRenderer.computeCombinedDarknessRed(sideEdge, edgeCombined, 0f), EPS);
    }
}
