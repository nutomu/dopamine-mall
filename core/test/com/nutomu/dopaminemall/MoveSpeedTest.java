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

    @Test
    public void snapPlayerRenderPositionClearsWaypointsEvenWhenLogicalPosMatches() {
        // 補間途中に古い経由点が残った状態で、直前の論理座標と同じ座標へスナップしても
        // 古い経由点がクリアされ逆走しないことを検証する（Issue #552）。
        MallScreen screen = new MallScreen(null);
        screen.playerX = 5;
        screen.playerY = 6;
        screen.playerRx = 5f;
        screen.playerRy = 5.2f;
        screen.playerVx = 0f;
        screen.playerVy = 2.0f;
        screen.updatePlayerRenderWaypoints();

        screen.playerX = 5;
        screen.playerY = 7;
        screen.updatePlayerRenderWaypoints();
        assertEquals(2, screen.playerRenderWaypoints.size());

        // (5, 7) のままスナップ（前フロア最終座標と偶然一致するケース相当）
        screen.snapPlayerRenderPosition();
        assertEquals(5f, screen.playerRx, 0.0001f);
        assertEquals(7f, screen.playerRy, 0.0001f);
        assertEquals(0f, screen.playerVx, 0.0001f);
        assertEquals(0f, screen.playerVy, 0.0001f);
        assertEquals(5, screen.lastPlayerLogicalX);
        assertEquals(7, screen.lastPlayerLogicalY);
        assertTrue("waypoints should be cleared on snap", screen.playerRenderWaypoints.isEmpty());

        // 次フレームの更新でもキューが空のまま維持される
        screen.updatePlayerRenderWaypoints();
        assertTrue("waypoints should remain empty after update", screen.playerRenderWaypoints.isEmpty());
    }

    @Test
    public void snapPlayerRenderPositionFollowedBySameFrameStepDoesNotKeepStaleWaypoints() {
        // スナップ直後の同一フレーム内に次の1歩移動が発生しても、
        // スナップ前の古い経由点が残らず新しい移動先のみが積まれることを検証する（Issue #552）。
        MallScreen screen = new MallScreen(null);
        screen.playerX = 2;
        screen.playerY = 3;
        screen.playerRx = 2f;
        screen.playerRy = 2.1f;
        screen.updatePlayerRenderWaypoints();
        assertEquals(1, screen.playerRenderWaypoints.size());

        // ワープ等で (10, 10) へスナップ
        screen.playerX = 10;
        screen.playerY = 10;
        screen.snapPlayerRenderPosition();
        assertTrue(screen.playerRenderWaypoints.isEmpty());

        // 同一フレーム内に (11, 10) へ1歩移動してから updatePlayerRenderWaypoints() が呼ばれる
        screen.playerX = 11;
        screen.playerY = 10;
        screen.updatePlayerRenderWaypoints();
        assertEquals(1, screen.playerRenderWaypoints.size());
        assertEquals(11, screen.playerRenderWaypoints.get(0)[0]);
        assertEquals(10, screen.playerRenderWaypoints.get(0)[1]);
    }

    @Test
    public void enemyKnockbackWaypointsAnimatePushThenReturn() {
        // 体当たりで (5,5) -> (6,5) へ押し下げ後、同一フレームで (5,5) へ戻っても
        // 描画上は押し下げ先へ弾き飛んでから元の位置へ戻る（Issue #719）。
        MallScreen screen = new MallScreen(null);
        Enemy e = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 1, false);
        MallScreen.enqueueRenderWaypoint(e.renderWaypoints, 6, 5);
        MallScreen.enqueueRenderWaypoint(e.renderWaypoints, 5, 5);
        assertEquals(2, e.renderWaypoints.size());

        float maxRx = e.rx;
        for (int i = 0; i < 40; i++) {
            screen.updateEnemyRenderPosition(e, 0.016f);
            if (e.rx > maxRx) {
                maxRx = e.rx;
            }
            assertTrue("should not overshoot past knockback tile", e.rx <= 6.001f);
        }
        assertTrue("enemy should visibly move to knockback tile before returning", maxRx >= 5.95f);
        assertTrue("waypoints should be drained after push and return", e.renderWaypoints.isEmpty());
        assertEquals("enemy should return to logical x", 5f, e.rx, 0.02f);
        assertEquals("enemy should remain on logical y", 5f, e.ry, 0.001f);
    }

    @Test
    public void enemyKnockbackSingleWaypointMovesOnceWhenNotReturning() {
        // 押し下げ先で止まった場合は 1 段の補間で押し下げ先へ移動する（Issue #719）。
        MallScreen screen = new MallScreen(null);
        Enemy e = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 1, false);
        e.x = 7;
        MallScreen.enqueueRenderWaypoint(e.renderWaypoints, 7, 5);
        assertEquals(1, e.renderWaypoints.size());

        for (int i = 0; i < 40; i++) {
            screen.updateEnemyRenderPosition(e, 0.016f);
        }
        assertTrue("single waypoint should be cleared on arrival", e.renderWaypoints.isEmpty());
        assertEquals(7f, e.rx, 0.02f);
        assertEquals(5f, e.ry, 0.001f);
    }
}
