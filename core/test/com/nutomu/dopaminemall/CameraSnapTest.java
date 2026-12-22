package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * {@link MallScreen#computeSnappedCameraPosition(float, float, int, int, float[])} の単体テスト（Issue #313）。
 * 縦移動・横移動の補間小数座標でもカメラ座標およびビューポート下端・左端が整数ピクセルにスナップされ、
 * かつ移動の単調性とフロア端クランプ・小フロア中央配置が保たれることを検証する。
 */
public class CameraSnapTest {

    @Test
    public void verticalMovementInterpolationAlwaysSnapsToIntegerPixels() {
        float[] out = new float[2];
        int floorW = 30;
        int floorH = 24;
        float fixedX = 12f * MallScreen.TILE;
        float prevY = Float.POSITIVE_INFINITY;

        // y = 10 -> 11 への縦移動補間（60ステップ）
        for (int step = 0; step <= 60; step++) {
            float ry = 10f + (step / 60f);
            float targetY = -ry * MallScreen.TILE;
            MallScreen.computeSnappedCameraPosition(fixedX, targetY, floorW, floorH, out);

            assertEquals("camera.x must be integer", Math.rint(out[0]), out[0], 0.0f);
            assertEquals("camera.y must be integer", Math.rint(out[1]), out[1], 0.0f);

            float viewBottom = out[1] - MallScreen.VIEW_H / 2f;
            float viewLeft = out[0] - MallScreen.VIEW_W / 2f;
            assertEquals("viewBottom must be integer", Math.rint(viewBottom), viewBottom, 0.0f);
            assertEquals("viewLeft must be integer", Math.rint(viewLeft), viewLeft, 0.0f);

            // 下方向移動でカメラYは単調減少（逆戻りせず滑らかに1〜2px刻みで追従）
            assertTrue("camera.y should be monotonically non-increasing", out[1] <= prevY);
            if (prevY != Float.POSITIVE_INFINITY) {
                assertTrue("camera.y step should remain smooth (<= 3px)", (prevY - out[1]) <= 3f);
            }
            prevY = out[1];
        }
    }

    @Test
    public void floorBoundsClampAndSmallFloorCenterStayInteger() {
        float[] out = new float[2];

        // 大フロアの左上端・右下端クランプ
        int largeW = 30;
        int largeH = 24;
        MallScreen.computeSnappedCameraPosition(-9999.3f, 9999.7f, largeW, largeH, out);
        assertEquals(Math.round(-MallScreen.TILE / 2f + MallScreen.VIEW_W / 2f), out[0], 0.0f);
        assertEquals(Math.round((MallScreen.TILE / 2f + 96f) - MallScreen.VIEW_H / 2f), out[1], 0.0f);

        MallScreen.computeSnappedCameraPosition(9999.3f, -9999.7f, largeW, largeH, out);
        float maxX = (largeW - 1) * MallScreen.TILE + MallScreen.TILE / 2f;
        float minY = -(largeH - 1) * MallScreen.TILE - MallScreen.TILE / 2f;
        assertEquals(Math.round(maxX - MallScreen.VIEW_W / 2f), out[0], 0.0f);
        assertEquals(Math.round(minY + MallScreen.VIEW_H / 2f), out[1], 0.0f);

        // 画面より小さいフロア（中央座標が小数になっても整数スナップされる）
        int smallW = 5;
        int smallH = 4;
        MallScreen.computeSnappedCameraPosition(123.4f, -234.6f, smallW, smallH, out);
        assertEquals("small floor camera.x must be integer", Math.rint(out[0]), out[0], 0.0f);
        assertEquals("small floor camera.y must be integer", Math.rint(out[1]), out[1], 0.0f);
    }
}
