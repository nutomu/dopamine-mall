package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/** ProjectileAndCartLogic（Issue #99 第2弾：遠隔投擲・カート転がし純粋ロジック）の単体テスト。 */
public class ProjectileAndCartLogicTest {

    private static final int[][] DIR_DXY = {
            {0, 1}, {1, 1}, {1, 0}, {1, -1},
            {0, -1}, {-1, -1}, {-1, 0}, {-1, 1}
    };

    private static Floor makeOpenFloor(int w, int h) {
        Floor f = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                boolean border = (x == 0 || y == 0 || x == w - 1 || y == h - 1);
                f.tiles[x][y] = border ? Floor.Tile.WALL : Floor.Tile.FLOOR;
            }
        }
        return f;
    }

    @Test
    public void resolveThrowDirectionUsesFacingNormallyAndRandomWhenConfused() {
        int[] normal = ProjectileAndCartLogic.resolveThrowDirection(
                2, false, DIR_DXY, new Random(1L));
        assertArrayEquals(new int[]{1, 0}, normal);

        int[] confused = ProjectileAndCartLogic.resolveThrowDirection(
                2, true, DIR_DXY, new Random(123L));
        assertTrue(Math.abs(confused[0]) <= 1 && Math.abs(confused[1]) <= 1);
        assertFalse(confused[0] == 0 && confused[1] == 0);
    }

    @Test
    public void simulateThrowDartsPassesOverCartAndStopsOnFirstEnemy() {
        Floor f = makeOpenFloor(15, 10);
        f.carts.add(new Floor.Cart(4, 5));
        List<Enemy> enemies = new ArrayList<Enemy>();
        Enemy e1 = new Enemy(Enemy.Kind.DOPAKID_MALE, 6, 5, 1);
        Enemy e2 = new Enemy(Enemy.Kind.DOPAKID_MALE, 8, 5, 1);
        enemies.add(e1);
        enemies.add(e2);

        final List<Enemy> hitOrder = new ArrayList<Enemy>();
        ProjectileAndCartLogic.ThrowResult res = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.DARTS, 2, 5, 1, 0, enemies, new Random(1L),
                new ProjectileAndCartLogic.ThrowHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        hitOrder.add(target);
                    }
                }, null);

        assertEquals(ProjectileAndCartLogic.ThrowStopReason.HIT_STOP, res.stopReason);
        assertTrue(res.hitAny);
        assertEquals(1, hitOrder.size());
        assertSame(e1, hitOrder.get(0));
    }

    @Test
    public void simulateThrowBowlingStopsAtCart() {
        Floor f = makeOpenFloor(15, 10);
        f.carts.add(new Floor.Cart(5, 5));

        ProjectileAndCartLogic.ThrowResult res = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.BOWLING_BALL, 2, 5, 1, 0,
                Collections.<Enemy>emptyList(), new Random(1L), null, null);

        assertEquals(ProjectileAndCartLogic.ThrowStopReason.CART, res.stopReason);
        assertFalse(res.hitAny);
        assertEquals(5, res.stopX);
        assertEquals(5, res.stopY);
    }

    @Test
    public void simulateThrowBowlingPiercesMultipleEnemiesOnceEachAndSpins() {
        Floor f = makeOpenFloor(15, 15);
        f.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.SPIN, 6, 5));
        List<Enemy> enemies = new ArrayList<Enemy>();
        Enemy e1 = new Enemy(Enemy.Kind.DOPAKID_MALE, 4, 5, 1);
        Enemy e2 = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 1);
        enemies.add(e1);
        enemies.add(e2);

        final List<Enemy> hits = new ArrayList<Enemy>();
        final int[] spins = {0};
        ProjectileAndCartLogic.ThrowResult res = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.BOWLING_BALL, 2, 5, 1, 0, enemies, new Random(7L),
                new ProjectileAndCartLogic.ThrowHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        hits.add(target);
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        spins[0]++;
                    }
                });

        assertTrue(res.hitAny);
        assertEquals(2, hits.size());
        assertSame(e1, hits.get(0));
        assertSame(e2, hits.get(1));
        assertTrue("Bowling ball should twist on SPIN gimmick", res.spinCount >= 1);
        assertEquals(res.spinCount, spins[0]);
    }

    @Test
    public void simulateThrowStopsAtWall() {
        Floor f = makeOpenFloor(10, 10);
        f.tiles[5][5] = Floor.Tile.WALL;

        ProjectileAndCartLogic.ThrowResult res = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.DARTS, 2, 5, 1, 0,
                Collections.<Enemy>emptyList(), new Random(1L), null, null);

        assertEquals(ProjectileAndCartLogic.ThrowStopReason.WALL, res.stopReason);
        assertFalse(res.hitAny);
        assertEquals(5, res.stopX);
        assertEquals(5, res.stopY);
    }

    @Test
    public void simulateCartPushRollsToWallHittingEachEnemyOnceAndAvoidsOverlap() {
        Floor f = makeOpenFloor(10, 10);
        Floor.Cart cart = new Floor.Cart(2, 5);
        f.carts.add(cart);

        final List<Enemy> enemies = new ArrayList<Enemy>();
        // (4,5) の敵は撃破されて消え、(8,5)（壁の直前）の敵は生存して残るケース
        final Enemy defeated = new Enemy(Enemy.Kind.DOPAKID_MALE, 4, 5, 1);
        final Enemy survivor = new Enemy(Enemy.Kind.DOPAKID_MALE, 8, 5, 1);
        enemies.add(defeated);
        enemies.add(survivor);

        final List<Enemy> hitList = new ArrayList<Enemy>();
        ProjectileAndCartLogic.CartPushResult res = ProjectileAndCartLogic.simulateCartPush(
                f, cart, 1, 0, 1, 5, null, enemies, new Random(1L),
                new ProjectileAndCartLogic.CartHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        hitList.add(target);
                        if (target == defeated) {
                            enemies.remove(target);
                        }
                    }
                }, null);

        assertTrue(res.moved);
        assertEquals(2, res.hitCount);
        assertFalse(res.spun);
        // 壁(9,5)の手前(8,5)には生存敵がいるため、直前の空きマス(7,5)へ戻って重なりを防ぐ（Issue #51）
        assertEquals(7, cart.x);
        assertEquals(5, cart.y);
    }

    @Test
    public void simulateCartPushReturnsNotMovedWhenBlockedImmediately() {
        Floor f = makeOpenFloor(8, 8);
        f.tiles[4][4] = Floor.Tile.WALL;
        Floor.Cart cart = new Floor.Cart(3, 4);
        f.carts.add(cart);

        ProjectileAndCartLogic.CartPushResult res = ProjectileAndCartLogic.simulateCartPush(
                f, cart, 1, 0, 2, 4, null, Collections.<Enemy>emptyList(),
                new Random(1L), null, null);

        assertFalse(res.moved);
        assertEquals(0, res.hitCount);
        assertEquals(3, cart.x);
        assertEquals(4, cart.y);
    }

    @Test
    public void simulateCartPushTwistsOnSpinGimmick() {
        Floor f = makeOpenFloor(10, 10);
        f.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.SPIN, 4, 5));
        Floor.Cart cart = new Floor.Cart(2, 5);
        f.carts.add(cart);

        final int[] spinCalls = {0};
        ProjectileAndCartLogic.CartPushResult res = ProjectileAndCartLogic.simulateCartPush(
                f, cart, 1, 0, 1, 5, null, Collections.<Enemy>emptyList(),
                new Random(42L), null,
                new Runnable() {
                    @Override
                    public void run() {
                        spinCalls[0]++;
                    }
                });

        assertTrue(res.moved);
        assertTrue(res.spun);
        assertTrue(spinCalls[0] >= 1);
    }

    @Test
    public void cartPushResultRecordsPathEnemyHitsAndWallImpact() {
        Floor f = makeOpenFloor(10, 10);
        Floor.Cart cart = new Floor.Cart(2, 5);
        f.carts.add(cart);

        final List<Enemy> enemies = new ArrayList<Enemy>();
        final Enemy e1 = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 1);
        enemies.add(e1);

        ProjectileAndCartLogic.CartPushResult res = ProjectileAndCartLogic.simulateCartPush(
                f, cart, 1, 0, 1, 5, null, enemies, new Random(1L),
                new ProjectileAndCartLogic.CartHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        enemies.remove(target);
                    }
                }, null);

        assertTrue(res.moved);
        assertTrue(res.hitWall);
        assertEquals(8, cart.x);
        assertEquals(5, cart.y);
        assertEquals(9, res.impactX);
        assertEquals(5, res.impactY);
        assertFalse(cart.facingLeft);
        // 経路は開始(2,5)から最終(8,5)まで7点
        assertEquals(7, res.pathX.length);
        assertEquals(2, res.pathX[0]);
        assertEquals(8, res.pathX[res.pathX.length - 1]);
        // 敵衝突地点(5,5)が記録されている
        assertEquals(1, res.hitXs.length);
        assertEquals(5, res.hitXs[0]);
        assertEquals(5, res.hitYs[0]);
    }

    @Test
    public void cartPushAnimInterpolatesFlipsHorizontallyAndTriggersImpacts() {
        Floor f = makeOpenFloor(10, 10);
        Floor.Cart cart = new Floor.Cart(7, 5);
        f.carts.add(cart);

        final List<Enemy> enemies = new ArrayList<Enemy>();
        final Enemy e1 = new Enemy(Enemy.Kind.DOPAKID_MALE, 4, 5, 1);
        enemies.add(e1);

        ProjectileAndCartLogic.CartPushResult res = ProjectileAndCartLogic.simulateCartPush(
                f, cart, -1, 0, 8, 5, null, enemies, new Random(1L),
                new ProjectileAndCartLogic.CartHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        enemies.remove(target);
                    }
                }, null);

        assertTrue(cart.facingLeft);
        ProjectileAndCartLogic.CartPushAnim anim =
                new ProjectileAndCartLogic.CartPushAnim(cart, res, true);
        assertFalse(anim.isFinished());
        assertTrue(anim.facingLeft());
        assertEquals(7f, anim.renderX(), 0.001f);

        int[] hx = new int[4];
        int[] hy = new int[4];
        int enemyHitEvents = 0;
        int wallHitEvents = 0;
        for (int i = 0; i < 40 && !anim.isFinished(); i++) {
            anim.update(0.03f);
            enemyHitEvents += anim.consumeNewlyReachedEnemyHits(hx, hy);
            if (anim.consumeWallImpactTriggered()) {
                wallHitEvents++;
            }
        }
        assertTrue(anim.isFinished());
        assertEquals(1, enemyHitEvents);
        assertEquals(4, hx[0]);
        assertEquals(5, hy[0]);
        assertEquals(1, wallHitEvents);
        assertEquals(1f, anim.renderX(), 0.01f);
        assertEquals(5f, anim.renderY(), 0.01f);
    }

    @Test
    public void verticalCartPushPreservesExistingHorizontalFacing() {
        Floor f = makeOpenFloor(10, 10);
        Floor.Cart cart = new Floor.Cart(5, 2);
        cart.facingLeft = true;
        f.carts.add(cart);

        ProjectileAndCartLogic.CartPushResult res = ProjectileAndCartLogic.simulateCartPush(
                f, cart, 0, 1, 5, 1, null, Collections.<Enemy>emptyList(),
                new Random(1L), null, null);

        assertTrue(res.moved);
        assertTrue("Vertical push should preserve previous horizontal facing", cart.facingLeft);
    }
}
