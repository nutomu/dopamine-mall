package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #907: 敵の複数歩移動（{@code fastEnemyTurn} / {@code fleeingThiefTurn}）や
 * 攻撃後離脱（{@link EnemySkill#CHARM_BAT} / {@link EnemySkill#HIT_AND_RUN}）で、
 * ワープ床・地雷（敵生還）・滑る床経由のギミック停止後に2歩目が連鎖せず、
 * 離脱メッセージの上書きも起きないことの検証テスト。
 */
public class EnemyGimmickStopPropagationTest {

    /** nextDouble() が常に 0.0 を返し、CHARM_BAT を決定的に発動させる乱数。 */
    private static final class AlwaysTriggerRandom extends Random {
        AlwaysTriggerRandom() {
            super(1L);
        }

        @Override
        public double nextDouble() {
            return 0.0;
        }
    }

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
        screen.playerHp = 500;
        screen.dopamine = 100f;
        screen.playRng = new AlwaysTriggerRandom();
        return screen;
    }

    private static Floor.Gimmick oneWayWarp(int x, int y, int destX, int destY) {
        Floor.Gimmick g = new Floor.Gimmick(Floor.GimmickKind.WARP_ONEWAY, x, y);
        g.linkX = destX;
        g.linkY = destY;
        return g;
    }

    @Test
    public void fastEnemyStopsAfterFirstStepWarp() {
        MallScreen screen = createBaseScreen(25, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 },
                { 8, 5 }, { 7, 5 }
        });
        screen.floor.gimmicks.add(oneWayWarp(5, 3, 8, 5));

        Enemy dog = new Enemy(Enemy.Kind.ESCAPED_DOG, 6, 3, 25);
        screen.enemies.add(dog);

        screen.enemyTurn();

        assertTrue("dog should remain alive after warp", dog.isAlive());
        assertEquals("dog must stay at warp destination X without taking 2nd step", 8, dog.x);
        assertEquals("dog must stay at warp destination Y without taking 2nd step", 5, dog.y);
    }

    @Test
    public void fastEnemyStopsAfterFirstStepMineSurvival() {
        MallScreen screen = createBaseScreen(25, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 5, 3));

        Enemy dog = new Enemy(Enemy.Kind.ESCAPED_DOG, 6, 3, 25);
        dog.hp = 500;
        screen.enemies.add(dog);

        screen.enemyTurn();

        assertTrue("high-HP dog should survive the mine", dog.isAlive());
        assertEquals("dog must stop on mine tile X without taking 2nd step", 5, dog.x);
        assertEquals("dog must stop on mine tile Y without taking 2nd step", 3, dog.y);
    }

    @Test
    public void fleeingThiefStopsAfterFirstStepWarp() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 },
                { 8, 5 }, { 9, 5 }
        });
        screen.floor.gimmicks.add(oneWayWarp(5, 3, 8, 5));

        Enemy thief = new Enemy(Enemy.Kind.SHOPLIFTER, 4, 3, 10);
        thief.stolenItems.add(new Item(Item.Kind.SWEETS, 0, 0));
        thief.startFleeing();
        screen.enemies.add(thief);

        screen.enemyTurn();

        assertTrue("thief should remain alive after warp", thief.isAlive());
        assertEquals("fleeing thief must stay at warp destination X without 2nd step", 8, thief.x);
        assertEquals("fleeing thief must stay at warp destination Y without 2nd step", 5, thief.y);
    }

    @Test
    public void fleeingThiefStopsAfterFirstStepMineSurvival() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 5, 3));

        Enemy thief = new Enemy(Enemy.Kind.SHOPLIFTER, 4, 3, 10);
        thief.stolenItems.add(new Item(Item.Kind.SWEETS, 0, 0));
        thief.startFleeing();
        thief.hp = 500;
        screen.enemies.add(thief);

        screen.enemyTurn();

        assertTrue("high-HP thief should survive the mine", thief.isAlive());
        assertEquals("fleeing thief must stop on mine tile X without 2nd step", 5, thief.x);
        assertEquals("fleeing thief must stop on mine tile Y without 2nd step", 3, thief.y);
    }

    @Test
    public void charmBatStopsAndSuppressesMessageOnFirstStepWarp() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 },
                { 7, 3 }, { 8, 3 }
        });
        screen.floor.gimmicks.add(oneWayWarp(5, 3, 7, 3));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertTrue("vampire should remain alive after warp", vampire.isAlive());
        assertEquals("vampire must stay at warp destination X without 2nd step", 7, vampire.x);
        assertEquals("vampire must stay at warp destination Y without 2nd step", 3, vampire.y);
        assertEquals("warp message must not be overwritten by bat shift message",
                Localization.t("msg.gimmick_warp_enemy", vampire.label()), screen.message);
    }

    @Test
    public void charmBatStopsAndSuppressesMessageOnFirstStepMineSurvival() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 5, 3));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        vampire.hp = 500;
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertTrue("high-HP vampire should survive the mine", vampire.isAlive());
        assertFalse("player should remain alive", screen.gameOver);
        assertEquals("vampire must stop on 1st-step mine tile X", 5, vampire.x);
        assertEquals("vampire must stop on 1st-step mine tile Y", 3, vampire.y);
        assertNotEquals("bat shift message must not overwrite mine message",
                Localization.t("msg.vampire_bat_shift", vampire.label()), screen.message);
    }

    @Test
    public void charmBatSuppressesMessageOnSecondStepWarp() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 },
                { 8, 3 }
        });
        screen.floor.gimmicks.add(oneWayWarp(6, 3, 8, 3));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertTrue("vampire should remain alive after 2nd-step warp", vampire.isAlive());
        assertEquals(8, vampire.x);
        assertEquals(3, vampire.y);
        assertEquals("2nd-step warp message must not be overwritten by bat shift message",
                Localization.t("msg.gimmick_warp_enemy", vampire.label()), screen.message);
    }

    @Test
    public void charmBatSuppressesMessageOnSecondStepMineSurvival() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 6, 3));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        vampire.hp = 500;
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertTrue("high-HP vampire should survive 2nd-step mine", vampire.isAlive());
        assertEquals(6, vampire.x);
        assertEquals(3, vampire.y);
        assertNotEquals("bat shift message must not overwrite 2nd-step mine message",
                Localization.t("msg.vampire_bat_shift", vampire.label()), screen.message);
    }

    @Test
    public void charmBatStillShowsShiftMessageWhenSecondStepBlockedByWall() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }
        });

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertEquals(5, vampire.x);
        assertEquals(3, vampire.y);
        assertEquals("1-step retreat blocked by wall on 2nd step should still show bat shift message",
                Localization.t("msg.vampire_bat_shift", vampire.label()), screen.message);
    }

    @Test
    public void hitAndRunSuppressesRetreatMessageOnFirstStepWarp() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 7, 3 }
        });
        screen.floor.gimmicks.add(oneWayWarp(5, 3, 7, 3));

        Enemy bird = new Enemy(Enemy.Kind.ESCAPED_BIRD, 4, 3, 1);
        screen.enemies.add(bird);

        screen.enemyTurn();

        assertTrue("bird should remain alive after warp", bird.isAlive());
        assertEquals(7, bird.x);
        assertEquals(3, bird.y);
        assertEquals("warp message must not be overwritten by bird retreat message",
                Localization.t("msg.gimmick_warp_enemy", bird.label()), screen.message);
    }

    @Test
    public void hitAndRunSuppressesRetreatMessageOnFirstStepMineSurvival() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 5, 3));

        Enemy bird = new Enemy(Enemy.Kind.ESCAPED_BIRD, 4, 3, 1);
        bird.hp = 500;
        screen.enemies.add(bird);

        screen.enemyTurn();

        assertTrue("high-HP bird should survive the mine", bird.isAlive());
        assertEquals(5, bird.x);
        assertEquals(3, bird.y);
        assertNotEquals("bird retreat message must not overwrite mine message",
                Localization.t("msg.bird_retreat", bird.label()), screen.message);
    }

    @Test
    public void slipperySlideIntoWarpStopsFastEnemySecondStep() {
        MallScreen screen = createBaseScreen(25, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }, { 7, 3 },
                { 8, 5 }, { 7, 5 }
        });
        screen.floor.slippery[6][3] = true;
        screen.floor.gimmicks.add(oneWayWarp(5, 3, 8, 5));

        Enemy dog = new Enemy(Enemy.Kind.ESCAPED_DOG, 7, 3, 25);
        screen.enemies.add(dog);

        screen.enemyTurn();

        assertTrue("dog should remain alive after slippery slide into warp", dog.isAlive());
        assertEquals("dog must stay at warp destination X without 2nd step", 8, dog.x);
        assertEquals("dog must stay at warp destination Y without 2nd step", 5, dog.y);
    }

    @Test
    public void slipperySlideIntoWarpSuppressesCharmBatSecondStepAndMessage() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }, { 7, 3 },
                { 8, 5 }, { 9, 5 }
        });
        screen.floor.slippery[5][3] = true;
        screen.floor.gimmicks.add(oneWayWarp(6, 3, 8, 5));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertTrue("vampire should remain alive after slippery slide into warp", vampire.isAlive());
        assertEquals("vampire must stay at warp destination X without 2nd step", 8, vampire.x);
        assertEquals("vampire must stay at warp destination Y without 2nd step", 5, vampire.y);
        assertEquals("warp message via slippery slide must not be overwritten by bat shift message",
                Localization.t("msg.gimmick_warp_enemy", vampire.label()), screen.message);
    }

    @Test
    public void slipperySlideIntoMineSurvivalStopsFastEnemySecondStep() {
        MallScreen screen = createBaseScreen(25, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }, { 7, 3 }
        });
        screen.floor.slippery[6][3] = true;
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 5, 3));

        Enemy dog = new Enemy(Enemy.Kind.ESCAPED_DOG, 7, 3, 25);
        dog.hp = 500;
        screen.enemies.add(dog);

        screen.enemyTurn();

        assertTrue("high-HP dog should survive mine after slippery slide", dog.isAlive());
        assertEquals("dog must stop on mine tile X without taking 2nd step", 5, dog.x);
        assertEquals("dog must stop on mine tile Y without taking 2nd step", 3, dog.y);
    }

    @Test
    public void slipperySlideNormalStopStillAllowsFastEnemySecondStep() {
        // 滑る床(6,3)を通過して通常床(5,3)に普通に止まっただけならギミック停止ではなく、2歩目で(4,3)へ進める
        MallScreen screen = createBaseScreen(25, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }, { 7, 3 }
        });
        screen.floor.slippery[6][3] = true;

        Enemy dog = new Enemy(Enemy.Kind.ESCAPED_DOG, 7, 3, 25);
        screen.enemies.add(dog);

        screen.enemyTurn();

        assertEquals("dog should slide through (6,3) to (5,3) and still take 2nd step to (4,3)", 4, dog.x);
        assertEquals(3, dog.y);
    }
}
