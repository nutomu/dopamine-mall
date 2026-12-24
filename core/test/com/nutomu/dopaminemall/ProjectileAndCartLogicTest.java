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

    @Test
    public void alignedEightDirectionAndCanThrowStraightToEnforceStraightLineAndRange() {
        Floor f = makeOpenFloor(15, 15);
        int range = Item.Kind.MEDAL.throwRange;

        assertArrayEquals(new int[]{1, 0},
                ProjectileAndCartLogic.alignedEightDirection(3, 5, 6, 5));
        assertArrayEquals(new int[]{-1, 1},
                ProjectileAndCartLogic.alignedEightDirection(6, 3, 4, 5));
        assertNull("Off-axis target must return null",
                ProjectileAndCartLogic.alignedEightDirection(3, 5, 6, 6));
        assertNull("Same tile must return null",
                ProjectileAndCartLogic.alignedEightDirection(3, 5, 3, 5));

        assertTrue(ProjectileAndCartLogic.canThrowStraightTo(f, 3, 5, 3 + range, 5, 2, range));
        assertTrue(ProjectileAndCartLogic.canThrowStraightTo(f, 3, 5, 5, 7, 2, range));
        assertFalse("Off-axis by 1 tile must not throw",
                ProjectileAndCartLogic.canThrowStraightTo(f, 3, 5, 6, 6, 2, range));
        assertFalse("Adjacent (dist 1) is below minRange 2",
                ProjectileAndCartLogic.canThrowStraightTo(f, 3, 5, 4, 5, 2, range));
        assertFalse("Beyond MEDAL.throwRange must not throw",
                ProjectileAndCartLogic.canThrowStraightTo(f, 3, 5, 3 + range + 1, 5, 2, range));

        f.tiles[5][5] = Floor.Tile.WALL;
        assertFalse("Wall on line blocks throw",
                ProjectileAndCartLogic.canThrowStraightTo(f, 3, 5, 6, 5, 2, range));
    }

    @Test
    public void canThrowStraightToBlocksWhenAnotherEnemyIsInBetween() {
        Floor f = makeOpenFloor(15, 15);
        int range = Item.Kind.MEDAL.throwRange;
        Enemy clerk = new Enemy(Enemy.Kind.ARCADE_CLERK, 3, 5, 3);
        Enemy blocker = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 3);
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(clerk);
        enemies.add(blocker);

        // 水平射線上に他敵がいるときは投擲しない（メダル無限増殖の防止・Issue #311）
        assertFalse("Another enemy on horizontal line must block throw decision",
                ProjectileAndCartLogic.canThrowStraightTo(
                        f, clerk.x, clerk.y, 6, 5, 2, range, enemies, clerk));

        // 斜め射線上に他敵がいるときも投擲しない
        blocker.x = 4;
        blocker.y = 6;
        assertFalse("Another enemy on diagonal line must block throw decision",
                ProjectileAndCartLogic.canThrowStraightTo(
                        f, clerk.x, clerk.y, 5, 7, 2, range, enemies, clerk));
    }

    @Test
    public void arcadeClerkThrowsNormallyWhenLineIsClear() {
        Floor f = makeOpenFloor(15, 15);
        int range = Item.Kind.MEDAL.throwRange;
        Enemy clerk = new Enemy(Enemy.Kind.ARCADE_CLERK, 3, 5, 3);
        Enemy offLine = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 6, 3);
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(clerk);
        enemies.add(offLine);

        // 他敵が射線外であれば従来どおり投擲可能で、そのまま命中する
        assertTrue("Clear horizontal line with off-line enemy must allow throw",
                ProjectileAndCartLogic.canThrowStraightTo(
                        f, clerk.x, clerk.y, 6, 5, 2, range, enemies, clerk));
        ProjectileAndCartLogic.ThrowResult res = ProjectileAndCartLogic.simulateEnemyThrow(
                f, Item.Kind.MEDAL, clerk, 6, 5, 1, 0, enemies, new Random(1L));
        assertTrue("Unobstructed throw must hit player", res.hitAny);
        assertEquals(6, res.stopX);
        assertEquals(5, res.stopY);

        // 斜め射線も空いていれば投擲可能
        assertTrue("Clear diagonal line must allow throw",
                ProjectileAndCartLogic.canThrowStraightTo(
                        f, clerk.x, clerk.y, 5, 7, 2, range, enemies, clerk));
    }

    @Test
    public void medalIsCommonThrownItemWithExpectedStatsAndDrop() {
        assertEquals(Item.Type.ARROW, Item.Kind.MEDAL.type);
        assertEquals(Item.MEDAL_THROW_RANGE, Item.Kind.MEDAL.throwRange);
        assertEquals(Item.MEDAL_MAX_STACK, Item.Kind.MEDAL.maxStack);
        assertEquals(Item.Kind.MEDAL, Item.relatedDropKind(Enemy.Kind.ARCADE_CLERK));
    }

    @Test
    public void simulateThrowRecordsDropTileBeforeWallAndAtRangeEnd() {
        Floor f = makeOpenFloor(15, 10);
        f.tiles[6][5] = Floor.Tile.WALL;

        ProjectileAndCartLogic.ThrowResult wallRes = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.MEDAL, 2, 5, 1, 0,
                Collections.<Enemy>emptyList(), new Random(1L), null, null);
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.WALL, wallRes.stopReason);
        assertFalse(wallRes.hitAny);
        assertEquals(6, wallRes.stopX);
        assertEquals(5, wallRes.stopY);
        assertEquals(5, wallRes.dropX);
        assertEquals(5, wallRes.dropY);
        assertEquals(4, wallRes.pathX.length); // 2, 3, 4, 5

        ProjectileAndCartLogic.ThrowResult rangeRes = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.MEDAL, 2, 3, 1, 0,
                Collections.<Enemy>emptyList(), new Random(1L), null, null);
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.RANGE_END, rangeRes.stopReason);
        assertFalse(rangeRes.hitAny);
        assertEquals(2 + Item.Kind.MEDAL.throwRange, rangeRes.dropX);
        assertEquals(3, rangeRes.dropY);
    }

    @Test
    public void simulateEnemyThrowHitsAlignedPlayerAndDropsMedalWhenBlockedOrWall() {
        Floor f = makeOpenFloor(15, 15);
        Enemy clerk = new Enemy(Enemy.Kind.ARCADE_CLERK, 3, 5, 3);
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(clerk);

        ProjectileAndCartLogic.ThrowResult hitRes = ProjectileAndCartLogic.simulateEnemyThrow(
                f, Item.Kind.MEDAL, clerk, 6, 5, 1, 0, enemies, new Random(1L));
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.HIT_STOP, hitRes.stopReason);
        assertTrue(hitRes.hitAny);
        assertEquals(6, hitRes.stopX);
        assertEquals(5, hitRes.stopY);
        assertEquals(1, hitRes.hitXs.length);

        // 途中に別の敵がいると主人公には当たらず手前に落ちる
        Enemy blocker = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 3);
        enemies.add(blocker);
        ProjectileAndCartLogic.ThrowResult blockedRes = ProjectileAndCartLogic.simulateEnemyThrow(
                f, Item.Kind.MEDAL, clerk, 6, 5, 1, 0, enemies, new Random(1L));
        assertFalse(blockedRes.hitAny);
        assertEquals(4, blockedRes.dropX);
        assertEquals(5, blockedRes.dropY);

        // 途中に壁があると壁の1マス手前に落ちる
        enemies.remove(blocker);
        f.tiles[5][5] = Floor.Tile.WALL;
        ProjectileAndCartLogic.ThrowResult wallRes = ProjectileAndCartLogic.simulateEnemyThrow(
                f, Item.Kind.MEDAL, clerk, 6, 5, 1, 0, enemies, new Random(1L));
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.WALL, wallRes.stopReason);
        assertFalse(wallRes.hitAny);
        assertEquals(4, wallRes.dropX);
        assertEquals(5, wallRes.dropY);
    }

    @Test
    public void throwAnimInterpolatesFlightAndTriggersHitAndWallImpacts() {
        Floor f = makeOpenFloor(15, 10);
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(new Enemy(Enemy.Kind.DOPAKID_MALE, 6, 5, 1));

        ProjectileAndCartLogic.ThrowResult hitRes = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.DARTS, 2, 5, 1, 0, enemies, new Random(1L), null, null);
        ProjectileAndCartLogic.ThrowAnim hitAnim =
                new ProjectileAndCartLogic.ThrowAnim(Item.Kind.DARTS, hitRes, false);
        assertFalse(hitAnim.isFinished());
        assertEquals(2f, hitAnim.renderX(), 0.001f);
        hitAnim.update(ProjectileAndCartLogic.ThrowAnim.SECONDS_PER_TILE * 1.5f);
        assertTrue(hitAnim.renderX() > 2.5f && hitAnim.renderX() < 6f);

        int[] hx = new int[4];
        int[] hy = new int[4];
        int hits = 0;
        for (int i = 0; i < 30 && !hitAnim.isFinished(); i++) {
            hitAnim.update(0.02f);
            hits += hitAnim.consumeNewlyReachedHits(hx, hy);
        }
        assertTrue(hitAnim.isFinished());
        assertEquals(1, hits);
        assertEquals(6, hx[0]);
        assertEquals(5, hy[0]);

        f.tiles[6][3] = Floor.Tile.WALL;
        ProjectileAndCartLogic.ThrowResult wallRes = ProjectileAndCartLogic.simulateThrow(
                f, Item.Kind.MEDAL, 2, 3, 1, 0,
                Collections.<Enemy>emptyList(), new Random(1L), null, null);
        ProjectileAndCartLogic.ThrowAnim wallAnim =
                new ProjectileAndCartLogic.ThrowAnim(Item.Kind.MEDAL, wallRes, true);
        int wallImpacts = 0;
        for (int i = 0; i < 40 && !wallAnim.isFinished(); i++) {
            wallAnim.update(0.02f);
            if (wallAnim.consumeWallImpactTriggered()) {
                wallImpacts++;
            }
        }
        assertTrue(wallAnim.isFinished());
        assertEquals(1, wallImpacts);
        assertEquals(5f, wallAnim.renderX(), 0.01f);
        assertEquals(3f, wallAnim.renderY(), 0.01f);
    }
    private static Floor makeBossRoomTestFloor() {
        Floor f = makeOpenFloor(18, 14);
        f.hasBossRoom = true;
        f.bossRoomX0 = 5;
        f.bossRoomY0 = 3;
        f.bossRoomX1 = 13;
        f.bossRoomY1 = 9;
        // 外周壁を張り、北辺 (7, 2) に入口ドアを1マス開ける
        for (int x = 4; x <= 14; x++) {
            f.tiles[x][2] = Floor.Tile.WALL;
            f.tiles[x][10] = Floor.Tile.WALL;
        }
        for (int y = 2; y <= 10; y++) {
            f.tiles[4][y] = Floor.Tile.WALL;
            f.tiles[14][y] = Floor.Tile.WALL;
        }
        f.tiles[7][2] = Floor.Tile.FLOOR;
        f.bossDoorX = 7;
        f.bossDoorY = 2;
        return f;
    }

    @Test
    public void simulateThrowBlocksAtBossRoomBoundaryFromOutsideForAllThrowTypes() {
        Floor f = makeBossRoomTestFloor();
        List<Enemy> enemies = new ArrayList<Enemy>();
        Enemy boss = new Enemy(Enemy.Kind.MANAGER, 11, 6, 10, Enemy.BossRank.MAJOR);
        enemies.add(boss);

        Item.Kind[] kinds = new Item.Kind[]{
                Item.Kind.DARTS,
                Item.Kind.BOWLING_BALL,
                Item.Kind.GOLF_BALL,
                Item.Kind.FIREWORK,
                Item.Kind.CRACKER,
                Item.Kind.BEAR_SPRAY
        };
        for (Item.Kind kind : kinds) {
            final int[] hitCount = new int[]{0};
            // 入口タイル（部屋外: 7, 2）から斜め右下 (1, 1) で奥のボス (11, 6) へ投擲
            ProjectileAndCartLogic.ThrowResult fromDoor = ProjectileAndCartLogic.simulateThrow(
                    f, kind, 7, 2, 1, 1, enemies, new Random(1L),
                    new ProjectileAndCartLogic.ThrowHitHandler() {
                        @Override
                        public void onHit(Enemy target, int x, int y) {
                            hitCount[0]++;
                        }
                    }, null);
            assertEquals("kind=" + kind, ProjectileAndCartLogic.ThrowStopReason.BOSS_ROOM_BOUNDARY, fromDoor.stopReason);
            assertFalse("kind=" + kind, fromDoor.hitAny);
            assertEquals("kind=" + kind, 0, hitCount[0]);
            assertEquals(7, fromDoor.dropX);
            assertEquals(2, fromDoor.dropY);
            assertFalse(f.isInBossRoom(fromDoor.dropX, fromDoor.dropY));
            assertEquals(8, fromDoor.stopX);
            assertEquals(3, fromDoor.stopY);

            ProjectileAndCartLogic.ThrowAnim anim = new ProjectileAndCartLogic.ThrowAnim(kind, fromDoor, false);
            assertTrue(anim.isWallOrCartImpact());

            // 入口のさらに1マス手前（部屋外: 7, 1）から真下 (0, 1) に投げた場合も入口手前 (7, 2) で停止
            ProjectileAndCartLogic.ThrowResult fromCorridor = ProjectileAndCartLogic.simulateThrow(
                    f, kind, 7, 1, 0, 1, enemies, new Random(1L), null, null);
            assertEquals("kind=" + kind, ProjectileAndCartLogic.ThrowStopReason.BOSS_ROOM_BOUNDARY, fromCorridor.stopReason);
            assertFalse("kind=" + kind, fromCorridor.hitAny);
            assertEquals(7, fromCorridor.dropX);
            assertEquals(2, fromCorridor.dropY);
            assertFalse(f.isInBossRoom(fromCorridor.dropX, fromCorridor.dropY));
        }

        // 専用メッセージキーが日英で解決できること
        assertTrue(Localization.t("msg.throw_boss_room_boundary", Item.Kind.DARTS.label()).contains("入口"));
    }

    @Test
    public void simulateThrowInsideBossRoomReachesBossAndNoBossRoomUnaffected() {
        Floor bossFloor = makeBossRoomTestFloor();
        List<Enemy> enemies = new ArrayList<Enemy>();
        Enemy boss = new Enemy(Enemy.Kind.MANAGER, 11, 6, 10, Enemy.BossRank.MAJOR);
        enemies.add(boss);

        // 部屋内 (8, 3) からの投擲は通常どおりボスへ命中する
        final int[] hits = new int[]{0};
        ProjectileAndCartLogic.ThrowResult insideRes = ProjectileAndCartLogic.simulateThrow(
                bossFloor, Item.Kind.DARTS, 8, 3, 1, 1, enemies, new Random(1L),
                new ProjectileAndCartLogic.ThrowHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        hits[0]++;
                    }
                }, null);
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.HIT_STOP, insideRes.stopReason);
        assertTrue(insideRes.hitAny);
        assertEquals(1, hits[0]);
        assertEquals(11, insideRes.stopX);
        assertEquals(6, insideRes.stopY);

        // ボス部屋のないフロアでは同じ座標配置でも影響なく命中する
        Floor normalFloor = makeOpenFloor(18, 14);
        normalFloor.hasBossRoom = false;
        ProjectileAndCartLogic.ThrowResult normalRes = ProjectileAndCartLogic.simulateThrow(
                normalFloor, Item.Kind.DARTS, 7, 2, 1, 1, enemies, new Random(1L), null, null);
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.HIT_STOP, normalRes.stopReason);
        assertTrue(normalRes.hitAny);
        assertEquals(11, normalRes.stopX);
        assertEquals(6, normalRes.stopY);
    }

    @Test
    public void placeItemAtOrNearDoesNotSpillIntoBossRoomWhenEntranceOccupied() {
        Floor f = makeBossRoomTestFloor();
        List<Enemy> enemies = new ArrayList<Enemy>();
        List<Item> items = new ArrayList<Item>();
        // 入口マス (7, 2) に既にアイテムがある状態
        items.add(new Item(Item.Kind.MEDAL, 7, 2));

        // 部屋外の空きマス (6, 1)〜(8, 1) がある場合は部屋外へずれ、ボス部屋内 (6..8, 3) には入らない
        Item dropped1 = new Item(Item.Kind.DARTS, 7, 2);
        MallScreen.placeItemAtOrNear(dropped1, 7, 2, f, enemies, items, null);
        assertFalse("drop must not spill into boss room", f.isInBossRoom(dropped1.x, dropped1.y));

        // 入口周囲の部屋外マス (6,1), (7,1), (8,1) もすべて塞がっている場合はボス部屋内へ逃げず入口マスへ重なる
        Floor tight = makeBossRoomTestFloor();
        tight.tiles[6][1] = Floor.Tile.WALL;
        tight.tiles[7][1] = Floor.Tile.WALL;
        tight.tiles[8][1] = Floor.Tile.WALL;
        List<Item> tightItems = new ArrayList<Item>();
        tightItems.add(new Item(Item.Kind.MEDAL, 7, 2));

        Item dropped2 = new Item(Item.Kind.DARTS, 7, 2);
        MallScreen.placeItemAtOrNear(dropped2, 7, 2, tight, enemies, tightItems, null);
        assertEquals(7, dropped2.x);
        assertEquals(2, dropped2.y);
        assertFalse("drop must stay outside boss room even when outside neighbors are blocked",
                tight.isInBossRoom(dropped2.x, dropped2.y));
    }

    @Test
    public void complainerShoutBlockedByWallAndBossRoomBoundaryButAllowsClearLineOfSight() {
        // 1. 壁越し叫びが届かない（探索済み・射程内でも壁で遮断）
        Floor wallFloor = makeOpenFloor(12, 10);
        wallFloor.tiles[5][5] = Floor.Tile.WALL;
        assertFalse("壁越しの叫びは遮断されること",
                MallScreen.canComplainerShout(wallFloor, 4, 5, 6, 5, 2, true));
        assertFalse("壁越しの斜め叫び（中間壁あり）も遮断されること",
                MallScreen.canComplainerShout(wallFloor, 4, 4, 6, 6, 2, true));

        // 2. ボス部屋境界をまたぐ叫びが届かない（外→内・内→外とも遮断）
        Floor bossFloor = makeBossRoomTestFloor();
        // 入口タイル (7, 2)［外］→ ボス部屋内 (7, 3)［内］（距離1・直線・視界内）
        assertFalse("ボス部屋入口外から部屋内への叫びは遮断されること",
                MallScreen.canComplainerShout(bossFloor, 7, 2, 7, 3, 1, true));
        // 廊下 (7, 1)［外］→ ボス部屋内 (7, 3)［内］（距離2）
        assertFalse("ボス部屋外廊下から部屋内への叫びは遮断されること",
                MallScreen.canComplainerShout(bossFloor, 7, 1, 7, 3, 2, true));
        // ボス部屋内 (7, 3)［内］→ 入口タイル (7, 2)［外］
        assertFalse("ボス部屋内から部屋外への叫びも遮断されること",
                MallScreen.canComplainerShout(bossFloor, 7, 3, 7, 2, 1, true));

        // 3. 射線が通る通常ケース（通常フロア・ボス部屋内同士）は従来どおり届く
        Floor clearFloor = makeOpenFloor(12, 10);
        assertTrue("通常フロアで射線が通る場合は届くこと",
                MallScreen.canComplainerShout(clearFloor, 4, 5, 7, 5, 3, true));
        assertTrue("ボス部屋内同士で射線が通る場合は届くこと",
                MallScreen.canComplainerShout(bossFloor, 6, 5, 9, 5, 3, true));
        // 射程外・未視界は従来どおり false
        assertFalse("射程外は届かないこと",
                MallScreen.canComplainerShout(clearFloor, 4, 5, 8, 5, 4, true));
        assertFalse("未視界は届かないこと",
                MallScreen.canComplainerShout(clearFloor, 4, 5, 6, 5, 2, false));
    }

    @Test
    public void enemyMedalThrowBlockedAtBossRoomBoundaryButAllowsInsideAndNormalFloor() {
        Floor bossFloor = makeBossRoomTestFloor();
        int range = Item.Kind.MEDAL.throwRange;
        List<Enemy> enemies = new ArrayList<Enemy>();

        // ボス部屋外（廊下 7, 1 / 入口 7, 2）→ 部屋内 (7, 4) のメダル投げは遮断
        Enemy outsideClerk = new Enemy(Enemy.Kind.ARCADE_CLERK, 7, 1, 10);
        enemies.add(outsideClerk);
        assertFalse("ボス部屋外から部屋内への canThrowStraightTo は false",
                ProjectileAndCartLogic.canThrowStraightTo(
                        bossFloor, 7, 1, 7, 4, 2, range, enemies, outsideClerk));
        assertFalse("ボス部屋入口タイルから部屋内への canThrowStraightTo は false",
                ProjectileAndCartLogic.canThrowStraightTo(
                        bossFloor, 7, 2, 7, 4, 2, range, enemies, outsideClerk));

        ProjectileAndCartLogic.ThrowResult fromOutside = ProjectileAndCartLogic.simulateEnemyThrow(
                bossFloor, Item.Kind.MEDAL, outsideClerk, 7, 4, 0, 1, enemies, new Random(1L));
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.BOSS_ROOM_BOUNDARY, fromOutside.stopReason);
        assertFalse(fromOutside.hitAny);
        assertEquals(7, fromOutside.dropX);
        assertEquals(2, fromOutside.dropY);
        assertFalse("ドロップ先がボス部屋内に入らないこと",
                bossFloor.isInBossRoom(fromOutside.dropX, fromOutside.dropY));

        // ボス部屋内 (7, 4) → 部屋外 (7, 1) も遮断
        Enemy insideClerk = new Enemy(Enemy.Kind.ARCADE_CLERK, 7, 4, 10);
        List<Enemy> insideEnemies = new ArrayList<Enemy>();
        insideEnemies.add(insideClerk);
        assertFalse("ボス部屋内から部屋外への canThrowStraightTo は false",
                ProjectileAndCartLogic.canThrowStraightTo(
                        bossFloor, 7, 4, 7, 1, 2, range, insideEnemies, insideClerk));
        ProjectileAndCartLogic.ThrowResult fromInside = ProjectileAndCartLogic.simulateEnemyThrow(
                bossFloor, Item.Kind.MEDAL, insideClerk, 7, 1, 0, -1, insideEnemies, new Random(1L));
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.BOSS_ROOM_BOUNDARY, fromInside.stopReason);
        assertFalse(fromInside.hitAny);
        assertEquals(7, fromInside.dropX);
        assertEquals(3, fromInside.dropY);
        assertTrue(bossFloor.isInBossRoom(fromInside.dropX, fromInside.dropY));

        // 射線が通る通常ケース（ボス部屋内同士 & ボス部屋なしフロア）は従来どおり命中
        assertTrue("ボス部屋内同士で射線が通る場合は canThrowStraightTo が true",
                ProjectileAndCartLogic.canThrowStraightTo(
                        bossFloor, 7, 4, 7, 7, 2, range, insideEnemies, insideClerk));
        ProjectileAndCartLogic.ThrowResult insideHit = ProjectileAndCartLogic.simulateEnemyThrow(
                bossFloor, Item.Kind.MEDAL, insideClerk, 7, 7, 0, 1, insideEnemies, new Random(1L));
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.HIT_STOP, insideHit.stopReason);
        assertTrue(insideHit.hitAny);

        Floor normalFloor = makeOpenFloor(18, 14);
        normalFloor.hasBossRoom = false;
        assertTrue("通常フロアで射線が通る場合は canThrowStraightTo が true",
                ProjectileAndCartLogic.canThrowStraightTo(
                        normalFloor, 7, 1, 7, 4, 2, range, enemies, outsideClerk));
        ProjectileAndCartLogic.ThrowResult normalHit = ProjectileAndCartLogic.simulateEnemyThrow(
                normalFloor, Item.Kind.MEDAL, outsideClerk, 7, 4, 0, 1, enemies, new Random(1L));
        assertEquals(ProjectileAndCartLogic.ThrowStopReason.HIT_STOP, normalHit.stopReason);
        assertTrue(normalHit.hitAny);
    }
}
