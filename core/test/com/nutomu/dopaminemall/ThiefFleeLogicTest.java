package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.*;

/** ThiefFleeLogic（Issue #180：盗み敵の逃走・条件付きワープ・ワープ先選定）の単体テスト。 */
public class ThiefFleeLogicTest {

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

    private static Enemy makeThiefWithLoot(int x, int y) {
        Enemy thief = new Enemy(Enemy.Kind.PICKPOCKET, x, y, 5);
        thief.stolenItems.add(new Item(Item.Kind.SWEETS, 0, 0));
        thief.startFleeing();
        return thief;
    }

    @Test
    public void chooseFleeStepMovesAwayFromPlayer() {
        Enemy thief = makeThiefWithLoot(5, 5);
        int[] step = ThiefFleeLogic.chooseFleeStep(thief, 4, 5, DIR_DXY,
                new ThiefFleeLogic.TilePredicate() {
                    @Override
                    public boolean test(int x, int y) {
                        return x >= 1 && y >= 1 && x <= 10 && y <= 10;
                    }
                });
        assertNotNull(step);
        assertEquals(1, step[0]);
        assertTrue("Diagonal away step increases Manhattan distance", Math.abs(step[1]) == 1);
    }

    @Test
    public void chooseFleeStepNeverMovesCloserWhenCornered() {
        final Enemy thief = makeThiefWithLoot(1, 1);
        int[] step = ThiefFleeLogic.chooseFleeStep(thief, 2, 2, DIR_DXY,
                new ThiefFleeLogic.TilePredicate() {
                    @Override
                    public boolean test(int x, int y) {
                        return x >= 1 && y >= 1 && !(x == 2 && y == 2);
                    }
                });
        // (1,1) から (2,2) に対して (1,2) や (2,1) はマンハッタン距離が縮むため選ばない。
        assertNull(step);
    }

    @Test
    public void warpConditionTriggersOutOfSightOrAfterTurnsAndDistance() {
        Floor f = makeOpenFloor(30, 30);
        Enemy thief = makeThiefWithLoot(6, 5);

        // 視界内・ターン不足はワープしない
        thief.fleeTurns = 1;
        assertFalse(ThiefFleeLogic.shouldWarpAfterFleeTurn(thief, f, 5, 5, MallScreen.SIGHT));

        // ターン十分でも距離不足（5マス）はワープしない
        thief.x = 10;
        thief.y = 5;
        thief.fleeTurns = ThiefFleeLogic.FLEE_WARP_MIN_TURNS;
        assertFalse(ThiefFleeLogic.shouldWarpAfterFleeTurn(thief, f, 5, 5, MallScreen.SIGHT));

        // ターン十分かつ距離6マス以上なら視界内でもワープする
        thief.x = 11;
        thief.y = 5;
        assertTrue(ThiefFleeLogic.shouldWarpAfterFleeTurn(thief, f, 5, 5, MallScreen.SIGHT));

        // 吸着床にハマっている間はワープしない
        thief.stuckStage = 1;
        assertFalse(ThiefFleeLogic.shouldWarpAfterFleeTurn(thief, f, 5, 5, MallScreen.SIGHT));

        // 視界外に出たら1ターン目でもワープする
        thief.stuckStage = 0;
        thief.fleeTurns = 1;
        thief.x = 15;
        thief.y = 5;
        assertTrue(ThiefFleeLogic.shouldWarpAfterFleeTurn(thief, f, 5, 5, MallScreen.SIGHT));
    }

    @Test
    public void warpDestinationPrefersFarNormalRoomAndExcludesBossAndUnreachable() {
        Floor f = makeOpenFloor(30, 30);
        // 遠い通常部屋 (20..24, 20..24)
        f.addRoom(20, 20, 24, 24);
        // ボス部屋 (20..24, 2..6) — 除外されるべき
        f.hasBossRoom = true;
        f.bossRoomX0 = 20;
        f.bossRoomY0 = 2;
        f.bossRoomX1 = 24;
        f.bossRoomY1 = 6;
        // 孤立した到達不能部屋 (2..6, 20..24) を壁で囲む
        for (int x = 1; x <= 7; x++) {
            f.tiles[x][19] = Floor.Tile.WALL;
            f.tiles[x][25] = Floor.Tile.WALL;
        }
        for (int y = 19; y <= 25; y++) {
            f.tiles[7][y] = Floor.Tile.WALL;
        }
        f.addRoom(2, 20, 6, 24);

        Random rng = new Random(42L);
        int[][] reach = f.distancesFrom(3, 3);
        for (int i = 0; i < 30; i++) {
            int[] dest = ThiefFleeLogic.findWarpDestination(f, 3, 3, MallScreen.SIGHT, rng,
                    new ThiefFleeLogic.TilePredicate() {
                        @Override
                        public boolean test(int x, int y) {
                            return true;
                        }
                    });
            assertNotNull(dest);
            assertFalse("Boss room must be excluded", f.isInBossRoom(dest[0], dest[1]));
            assertTrue("Destination must be reachable", reach[dest[0]][dest[1]] > 0);
            assertFalse("Destination must be outside sight",
                    ThiefFleeLogic.isInPlayerSight(f, 3, 3, dest[0], dest[1], MallScreen.SIGHT));
            assertTrue("Far normal room (20..24, 20..24) should be preferred",
                    dest[0] >= 20 && dest[0] <= 24 && dest[1] >= 20 && dest[1] <= 24);
        }
    }

    @Test
    public void warpDestinationFallsBackToCorridorWhenNoNormalRoomAvailable() {
        Floor f = makeOpenFloor(25, 25);
        // 通常部屋を一切登録せず、通路のみにする
        Random rng = new Random(7L);
        int[] dest = ThiefFleeLogic.findWarpDestination(f, 2, 2, MallScreen.SIGHT, rng,
                new ThiefFleeLogic.TilePredicate() {
                    @Override
                    public boolean test(int x, int y) {
                        return true;
                    }
                });
        assertNotNull(dest);
        int manh = Math.abs(dest[0] - 2) + Math.abs(dest[1] - 2);
        assertTrue("Far corridor fallback should prefer Manhattan >= 12",
                manh >= ThiefFleeLogic.WARP_PREFER_DIST);
    }

    @Test
    public void thiefResumesFleeingOnlyWhenCarryingLootAndSeeingPlayer() {
        Floor f = makeOpenFloor(25, 25);
        Enemy thief = makeThiefWithLoot(20, 20);
        thief.stopFleeing();

        // 視界外では通常行動のまま
        assertFalse(ThiefFleeLogic.shouldResumeFleeing(thief, f, 2, 2, MallScreen.SIGHT));

        // 視界内に入ると再逃走する
        thief.x = 5;
        thief.y = 2;
        assertTrue(ThiefFleeLogic.shouldResumeFleeing(thief, f, 2, 2, MallScreen.SIGHT));

        // 盗品を持っていない盗み敵は逃走しない
        thief.stolenItems.clear();
        assertFalse(ThiefFleeLogic.shouldResumeFleeing(thief, f, 2, 2, MallScreen.SIGHT));
    }

    @Test
    public void adhesiveEscapeAttemptsForNormalAndFleeingEnemies() {
        // 未吸着（stuckStage == 0）は距離・逃走状態にかかわらず脱出判定なし
        assertFalse(MallScreen.shouldAttemptAdhesiveEscape(0, 1, false));
        assertFalse(MallScreen.shouldAttemptAdhesiveEscape(0, 2, false));
        assertFalse(MallScreen.shouldAttemptAdhesiveEscape(0, 1, true));
        assertFalse(MallScreen.shouldAttemptAdhesiveEscape(0, 2, true));

        // 通常敵（非逃走）：隣接時は攻撃可能なので脱出判定なし、非隣接時は判定あり
        for (int stage = 1; stage <= 4; stage++) {
            assertFalse("Normal adjacent enemy should not attempt escape at stage " + stage,
                    MallScreen.shouldAttemptAdhesiveEscape(stage, 1, false));
            assertTrue("Normal non-adjacent enemy should attempt escape at stage " + stage,
                    MallScreen.shouldAttemptAdhesiveEscape(stage, 2, false));
            assertTrue("Normal distant enemy should attempt escape at stage " + stage,
                    MallScreen.shouldAttemptAdhesiveEscape(stage, 5, false));
        }

        // 逃走中の盗み敵：隣接時・非隣接時ともに脱出判定あり（Issue #375）
        for (int stage = 1; stage <= 4; stage++) {
            assertTrue("Fleeing adjacent thief should attempt escape at stage " + stage,
                    MallScreen.shouldAttemptAdhesiveEscape(stage, 1, true));
            assertTrue("Fleeing non-adjacent thief should attempt escape at stage " + stage,
                    MallScreen.shouldAttemptAdhesiveEscape(stage, 2, true));
            assertTrue("Fleeing distant thief should attempt escape at stage " + stage,
                    MallScreen.shouldAttemptAdhesiveEscape(stage, 5, true));
        }
    }

    @Test
    public void stuckAdjacentThiefResumingFleeingBecomesEligibleForAdhesiveEscape() {
        Floor f = makeOpenFloor(15, 15);
        Enemy thief = makeThiefWithLoot(3, 2);
        thief.stopFleeing();
        thief.stuckStage = 1;

        int dist = thief.distanceTo(2, 2);
        assertEquals(1, dist);
        // 再逃走判定を先に走らせることで、隣接＆吸着中の盗品所持盗み敵がそのターンから
        // 脱出判定対象になることを確認する（Issue #375）
        assertTrue(ThiefFleeLogic.shouldResumeFleeing(thief, f, 2, 2, MallScreen.SIGHT));
        thief.startFleeing();
        assertTrue(thief.isFleeingThief());
        assertEquals("startFleeing should not increment fleeTurns", 0, thief.fleeTurns);
        assertTrue(MallScreen.shouldAttemptAdhesiveEscape(
                thief.stuckStage, dist, thief.isFleeingThief()));
    }
}
