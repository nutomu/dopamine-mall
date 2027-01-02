package com.nutomu.dopaminemall;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #909: プレイヤーの体当たり（{@code MallScreen.tackle()}）で吹き飛ばした敵が
 * ワープ床（直接／滑る床経由）や致命地雷（誘爆によるゲームオーバー）を踏んだ際に、
 * ワープ先への横断軌跡演出・ワープ時の余分な waypoint・ゲームオーバー後の軌跡／waypoint 登録が
 * 発火しないことの検証テスト。
 * また、滑る床の通常停止（壁・通常床止まり）では軌跡演出を残しつつ
 * {@code msg.knocked_back} は従来どおり抑止されることも検証する。
 */
public class TackleGimmickGuardTest {

    private static MallScreen createBaseScreen(int floorNumber, int[][] walkableTiles) {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = floorNumber;
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 12; x++) {
                floor.tiles[x][y] = Floor.Tile.WALL;
                floor.visited[x][y] = true;
            }
        }
        for (int[] t : walkableTiles) {
            floor.tiles[t[0]][t[1]] = Floor.Tile.FLOOR;
        }
        screen.floor = floor;
        screen.enemies.clear();
        screen.playerX = 3;
        screen.playerY = 3;
        setPlayerFacing(screen, 6); // DIR_DXY[6] = {1, 0} (+x)
        screen.playerHp = 500;
        screen.dopamine = 100f;
        screen.playRng = new Random(1L);
        screen.combatEffects.clear();
        return screen;
    }

    private static void setPlayerFacing(MallScreen screen, int facing) {
        try {
            Field f = MallScreen.class.getDeclaredField("playerFacing");
            f.setAccessible(true);
            f.setInt(screen, facing);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Failed to set playerFacing", e);
        }
    }

    private static Floor.Gimmick oneWayWarp(int x, int y, int destX, int destY) {
        Floor.Gimmick g = new Floor.Gimmick(Floor.GimmickKind.WARP_ONEWAY, x, y);
        g.linkX = destX;
        g.linkY = destY;
        return g;
    }

    private static int countActiveSmokeParticles(CombatEffectSystem effects) {
        try {
            Field poolField = CombatEffectSystem.class.getDeclaredField("pool");
            poolField.setAccessible(true);
            CombatEffectSystem.PooledParticle[] pool =
                    (CombatEffectSystem.PooledParticle[]) poolField.get(effects);
            int count = 0;
            for (CombatEffectSystem.PooledParticle p : pool) {
                if (p.active && p.kind == CombatEffectSystem.Kind.SMOKE) {
                    count++;
                }
            }
            return count;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Failed to inspect CombatEffectSystem pool", e);
        }
    }

    @Test
    public void tackleIntoDirectWarpSkipsMovementTrailWaypointAndPreservesWarpMessage() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }, { 9, 8 }
        });
        screen.floor.gimmicks.add(oneWayWarp(5, 3, 9, 8));

        Enemy enemy = new Enemy(Enemy.Kind.SHOPLIFTER, 4, 3, 1);
        enemy.hp = 500;
        screen.enemies.add(enemy);

        assertTrue(screen.tackle());

        assertTrue("enemy should remain alive after warp", enemy.isAlive());
        assertEquals("enemy should warp to destination X", 9, enemy.x);
        assertEquals("enemy should warp to destination Y", 8, enemy.y);
        assertEquals("direct warp must not spawn cross-map DP_TACKLE movement trail smoke",
                0, countActiveSmokeParticles(screen.combatEffects));
        assertTrue("direct warp must not enqueue extra render waypoints",
                enemy.renderWaypoints.isEmpty());
        assertEquals("warp message must not be overwritten by knockback message",
                Localization.t("msg.gimmick_warp_enemy", enemy.label()), screen.message);
    }

    @Test
    public void tackleViaSlipperyIntoWarpSkipsMovementTrailWaypointAndPreservesWarpMessage() {
        // (4,3) -> 1マス目 (5,3) の滑る床から滑走し、通常ノックバック距離を超える (8,3) のワープ床を踏む
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }, { 7, 3 }, { 8, 3 }, { 9, 8 }
        });
        screen.floor.slippery[5][3] = true;
        screen.floor.slippery[6][3] = true;
        screen.floor.slippery[7][3] = true;
        screen.floor.gimmicks.add(oneWayWarp(8, 3, 9, 8));

        Enemy enemy = new Enemy(Enemy.Kind.SHOPLIFTER, 4, 3, 1);
        enemy.hp = 500;
        screen.enemies.add(enemy);

        assertTrue(screen.tackle());

        assertTrue("enemy should remain alive after slippery->warp", enemy.isAlive());
        assertEquals("enemy should warp to destination X", 9, enemy.x);
        assertEquals("enemy should warp to destination Y", 8, enemy.y);
        assertEquals("slippery->warp must not spawn cross-map DP_TACKLE movement trail smoke",
                0, countActiveSmokeParticles(screen.combatEffects));
        assertTrue("slippery->warp must not enqueue extra render waypoints",
                enemy.renderWaypoints.isEmpty());
        assertEquals("warp message must not be overwritten by knockback message",
                Localization.t("msg.gimmick_warp_enemy", enemy.label()), screen.message);
    }

    @Test
    public void tackleViaSlipperyNormalStopKeepsMovementTrailAndSuppressesKnockbackMessage() {
        // (4,3) -> (5,3)-(7,3) を滑走し、(8,3) の通常床で停止する（ギミック未発動）
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }, { 7, 3 }, { 8, 3 }
        });
        screen.floor.slippery[5][3] = true;
        screen.floor.slippery[6][3] = true;
        screen.floor.slippery[7][3] = true;

        Enemy enemy = new Enemy(Enemy.Kind.SHOPLIFTER, 4, 3, 1);
        enemy.hp = 500;
        screen.enemies.add(enemy);

        assertTrue(screen.tackle());

        assertTrue("enemy should remain alive after normal slippery stop", enemy.isAlive());
        assertFalse("normal slippery stop should enqueue render waypoint",
                enemy.renderWaypoints.isEmpty());
        assertEquals("post-slide knockback waypoint should record (8,3)",
                8, enemy.renderWaypoints.get(0)[0]);
        assertEquals(3, enemy.renderWaypoints.get(0)[1]);
        assertTrue("normal slippery stop should still spawn DP_TACKLE movement trail smoke",
                countActiveSmokeParticles(screen.combatEffects) > 0);
        assertNotEquals("normal slippery stop should keep suppressing msg.knocked_back",
                Localization.t("msg.knocked_back", enemy.label(), 1), screen.message);
    }

    @Test
    public void tackleIntoFatalMineGameOverSkipsMovementTrailAndWaypoint() {
        // (5,3) の地雷が (4,3) の地雷を誘爆し、隣接する主人公 (3,3) がゲームオーバーになる状況
        MallScreen screen = createBaseScreen(50, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 4, 3));
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 5, 3));
        screen.playerHp = 10;

        Enemy enemy = new Enemy(Enemy.Kind.SHOPLIFTER, 4, 3, 1);
        enemy.hp = 500;
        screen.enemies.add(enemy);

        assertTrue(screen.tackle());

        assertTrue("player should be killed by chain-exploded mine blast", screen.gameOver);
        assertTrue("high-HP enemy should survive the mine blast", enemy.isAlive());
        assertEquals("enemy should stop on mine tile X", 5, enemy.x);
        assertEquals(3, enemy.y);
        assertEquals("gameOver tackle must not spawn DP_TACKLE movement trail smoke",
                0, countActiveSmokeParticles(screen.combatEffects));
        assertTrue("gameOver tackle must not enqueue render waypoints",
                enemy.renderWaypoints.isEmpty());
        assertNotEquals("gameOver tackle must not overwrite message with knockback",
                Localization.t("msg.knocked_back", enemy.label(), 1), screen.message);
    }
}
