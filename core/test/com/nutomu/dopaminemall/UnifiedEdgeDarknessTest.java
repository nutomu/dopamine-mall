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

        // 途中位置では max(side, bottom) より滑らかに持ち上がりつつ、単純二重重ね(a+b-a*b)や上限より濃くならない
        float combinedMid = MallHudRenderer.computeCombinedDarknessAlpha(sideAtMidLeft, bottomAtFloor);
        assertTrue("滑らかな合成は max(side, bottom) より大きいこと",
                combinedMid > Math.max(sideAtMidLeft, bottomAtFloor));
        float naiveBlend = sideAtMidLeft + bottomAtFloor - sideAtMidLeft * bottomAtFloor;
        assertTrue("統合関数は二重重ねより濃くならないこと", combinedMid < naiveBlend);
        assertTrue("統合関数は上限を超えないこと", combinedMid <= MallHudRenderer.COMBINED_DARK_MAX_ALPHA + EPS);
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

    @Test
    public void smoothCombinedDarknessPreservesBoundariesAndMonotonicity() {
        assertEquals(0f, MallHudRenderer.computeCombinedDarknessAlpha(0f, 0f), EPS);
        assertEquals(0.6f, MallHudRenderer.computeCombinedDarknessAlpha(0.6f, 0f), EPS);
        assertEquals(0.6f, MallHudRenderer.computeCombinedDarknessAlpha(0f, 0.6f), EPS);
        assertEquals(0.4f, MallHudRenderer.computeCombinedDarknessAlpha(-0.2f, 0.4f), EPS);

        // 対称性
        assertEquals(
                MallHudRenderer.computeCombinedDarknessAlpha(0.3f, 0.7f),
                MallHudRenderer.computeCombinedDarknessAlpha(0.7f, 0.3f),
                EPS);

        // 単調非減少性（片側固定で他方を増やしたとき減少しない）
        float prev = 0f;
        for (int i = 0; i <= 20; i++) {
            float s = MallHudRenderer.SIDE_DARK_MAX_ALPHA * (i / 20f);
            float cur = MallHudRenderer.computeCombinedDarknessAlpha(s, 0.5f);
            assertTrue("単調非減少であること (i=" + i + ")", cur >= prev - EPS);
            assertTrue("上限を超えないこと (i=" + i + ")", cur <= MallHudRenderer.COMBINED_DARK_MAX_ALPHA + EPS);
            prev = cur;
        }
    }

    @Test
    public void smoothCombinedDarknessHasNoGradientCreaseAlongDiagonal() {
        // sideAlpha == bottomAlpha の等高線を横断しても微分（傾き）が不連続に折れないことを検証（Issue #307）
        // Math.max では leftSlope=0, rightSlope=1 で傾き差が 1.0 になるが、滑らかな合成では連続になる。
        float b = 0.45f;
        float h = 0.005f;
        float fMinus = MallHudRenderer.computeCombinedDarknessAlpha(b - h, b);
        float fMid = MallHudRenderer.computeCombinedDarknessAlpha(b, b);
        float fPlus = MallHudRenderer.computeCombinedDarknessAlpha(b + h, b);

        float leftSlope = (fMid - fMinus) / h;
        float rightSlope = (fPlus - fMid) / h;
        float slopeJump = Math.abs(rightSlope - leftSlope);

        assertTrue("s==b 付近で傾きが正で滑らかに推移すること (left=" + leftSlope + ", right=" + rightSlope + ")",
                leftSlope > 0.1f && rightSlope > 0.1f);
        assertTrue("s==b 等高線上で折り目（傾きの急変）がないこと: jump=" + slopeJump,
                slopeJump < 0.05f);
    }

    @Test
    public void statusBottomPaddingRaisesMessageByRoughlyHalfLineWithIntegerAlignment() {
        float linePitch = MallOverlayRenderer.STATUS_FONT_SIZE * MallOverlayRenderer.STATUS_LINE_HEIGHT_RATIO;
        float pad = MallOverlayRenderer.STATUS_BOTTOM_PADDING;

        // 元余白14pxに約0.5行分（linePitch * 0.5 ≒ 16.8px）を加えた31pxとし、画面端分離と最下段視認を両立する（Issue #328）
        assertEquals("STATUS_BOTTOM_PADDING は0.5行余白の31pxであること", 31f, pad, 0.0f);
        assertTrue("下部余白は元14px＋0.4行ピッチ以上であること: " + pad, pad >= 14f + linePitch * 0.4f);
        assertTrue("下部余白は1行ピッチ未満に収まり浮き過ぎないこと: " + pad, pad < linePitch);
        // サブピクセル描画による文字震え防止のため整数ピクセルに揃っていること（Issue #313 / #328）
        assertEquals("STATUS_BOTTOM_PADDING は整数ピクセルであること", Math.rint(pad), pad, 0.0f);

        // 1行表示時も下部暗転がテキスト上端を十分に覆うこと
        float h1 = MallHudRenderer.computeBottomDarknessHeight(1f);
        float textTop1 = pad + linePitch;
        assertTrue("1行表示時の暗転上端はテキスト上端より十分高いこと", h1 > textTop1 + linePitch);
        float alphaBehind1 = MallHudRenderer.computeBottomDarknessAlpha(textTop1, h1, 1f);
        assertTrue("1行表示時のテキスト背後暗転が十分な濃さを保つこと: " + alphaBehind1, alphaBehind1 > 0.45f);
    }
}
