package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * 主人公の移動速度定数および最高速度計算の単体テスト（Issue #252）。
 * 1マス 0.34秒、斜め移動は1マス同時間維持、ダッシュ等の追いつき速度は現行比率（最大3倍）であることを検証する。
 */
public class MoveSpeedTest {

    @Test
    public void moveTimeIsUpdatedTo034SecondsPerTile() {
        assertEquals(0.34f, MallScreen.MOVE_TIME, 0.0001f);
    }

    @Test
    public void cardinalAndDiagonalSingleStepKeepSameDurationPerTile() {
        float cardinalSpeed = MallScreen.computeMoveMaxSpeed(1f, 0f);
        float expectedCardinal = 1f / MallScreen.MOVE_TIME;
        assertEquals("cardinal speed should be 1 / MOVE_TIME", expectedCardinal, cardinalSpeed, 0.001f);

        // catchUp が発動しない定常区間（dist <= 1.3）で斜め方向を検証
        float diagDist = (float) Math.sqrt(2.0);
        float diagSpeed = MallScreen.computeMoveMaxSpeed(0.5f, 0.5f);
        // 斜め距離 √2 を √2 倍の速度（1.414f 係数）で進むため、1マスあたりの所要時間は直進とほぼ同じ
        assertTrue("diagonal speed should scale by ~sqrt(2) over cardinal",
                diagSpeed > cardinalSpeed * 1.41f && diagSpeed < cardinalSpeed * 1.42f);
        float cardinalDuration = 1f / cardinalSpeed;
        float diagDuration = diagDist / diagSpeed;
        assertEquals("diagonal 1-tile duration should match cardinal MOVE_TIME",
                cardinalDuration, diagDuration, 0.001f);
    }

    @Test
    public void catchUpSpeedScalesUpToThreeTimesBaseSpeedForDash() {
        float base = MallScreen.computeMoveMaxSpeed(1f, 0f);
        // 遅れ 1.3 マスまでは基本速度のまま
        assertEquals(base, MallScreen.computeMoveMaxSpeed(1.3f, 0f), 0.001f);
        // 遅れが大きいダッシュ時は最大 3.0 倍（現行比率維持）
        float dashMax = MallScreen.computeMoveMaxSpeed(6f, 0f);
        assertEquals(base * 3f, dashMax, 0.001f);
    }

    @Test
    public void renderWaypointsKeepTurnOrderAndDedupe() {
        // 「下→右」の2ターン移動は経由点を順に辿る（角の壁を直線で切らない）。
        List<int[]> waypoints = new ArrayList<int[]>();
        MallScreen.enqueueRenderWaypoint(waypoints, 5, 6);
        MallScreen.enqueueRenderWaypoint(waypoints, 5, 6);
        MallScreen.enqueueRenderWaypoint(waypoints, 6, 6);
        assertEquals(2, waypoints.size());
        assertEquals(5, waypoints.get(0)[0]);
        assertEquals(6, waypoints.get(0)[1]);
        assertEquals(6, waypoints.get(1)[0]);
        assertEquals(6, waypoints.get(1)[1]);
    }
}
