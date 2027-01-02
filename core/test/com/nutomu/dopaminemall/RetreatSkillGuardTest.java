package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #905: 攻撃後離脱スキル（{@link EnemySkill#CHARM_BAT} / {@link EnemySkill#HIT_AND_RUN}）で
 * 離脱先のギミックにより敵が死亡・消滅・吸着、または主人公がゲームオーバーになった場合に、
 * 2歩目の離脱移動や離脱メッセージによる上書きが発生しないことの検証テスト。
 */
public class RetreatSkillGuardTest {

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
        Floor floor = new Floor(FloorType.TENANT, 10, 10);
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 10; x++) {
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

    @Test
    public void charmBatSuppressesShiftMessageWhenEnemyVanishesOnSecondStepPitfall() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.PITFALL, 6, 3));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertFalse("vampire should vanish in 2nd-step pitfall", screen.enemies.contains(vampire));
        assertFalse("player should remain alive", screen.gameOver);
        assertEquals("pitfall message must not be overwritten by bat shift message",
                Localization.t("msg.gimmick_pitfall_enemy", vampire.label()), screen.message);
    }

    @Test
    public void charmBatSuppressesShiftMessageWhenEnemyDiesOnSecondStepMine() {
        // 高層地雷ダメージで低HPのバンパイアが2歩目に確実に死亡する設定
        MallScreen screen = createBaseScreen(50, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 6, 3));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        vampire.hp = 1;
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertFalse("vampire should die on 2nd-step mine", vampire.isAlive());
        assertFalse("dead vampire should be removed from enemies", screen.enemies.contains(vampire));
        assertFalse("player outside blast radius should remain alive", screen.gameOver);
        assertNotEquals("bat shift message must not overwrite defeat/mine message",
                Localization.t("msg.vampire_bat_shift", vampire.label()), screen.message);
    }

    @Test
    public void charmBatStopsSecondStepAndSuppressesMessageOnFirstStepMineGameOver() {
        // (4,3) -> 1歩目 (4,4) は主人公(3,3)とチェビシェフ距離1（地雷爆風内）かつユークリッド距離増加
        // 2歩目候補として (4,5) を開けておき、ゲームオーバー後に2歩目へ進まないことも検証する
        MallScreen screen = createBaseScreen(50, new int[][] {
                { 3, 3 }, { 4, 3 }, { 4, 4 }, { 4, 5 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 4, 4));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        vampire.hp = 500;
        // 近接1撃では生存し、直後の50F地雷爆風で確実にゲームオーバーになるHP
        screen.playerHp = vampire.attack + 15;
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertTrue("player should be killed by 1st-step mine blast", screen.gameOver);
        assertTrue("high-HP vampire should survive the mine blast", vampire.isAlive());
        assertEquals("vampire must stop at 1st step X after gameOver", 4, vampire.x);
        assertEquals("vampire must not take 2nd step to (4,5) after gameOver", 4, vampire.y);
        assertNotEquals("bat shift message must not overwrite mine game-over message",
                Localization.t("msg.vampire_bat_shift", vampire.label()), screen.message);
    }

    @Test
    public void charmBatSuppressesShiftMessageWhenStuckOnSecondStepAdhesive() {
        MallScreen screen = createBaseScreen(10, new int[][] {
                { 3, 3 }, { 4, 3 }, { 5, 3 }, { 6, 3 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.ADHESIVE, 6, 3));

        Enemy vampire = new Enemy(Enemy.Kind.VAMPIRE, 4, 3, 1);
        screen.enemies.add(vampire);

        screen.enemyTurn();

        assertTrue("vampire should remain alive on adhesive", vampire.isAlive());
        assertEquals(6, vampire.x);
        assertEquals(3, vampire.y);
        assertEquals("vampire should be stuck on 2nd-step adhesive", 1, vampire.stuckStage);
        assertEquals("adhesive message must not be overwritten by bat shift message",
                Localization.t("msg.gimmick_adhesive_enemy", vampire.label()), screen.message);
    }

    @Test
    public void hitAndRunSuppressesRetreatMessageOnFirstStepMineGameOver() {
        MallScreen screen = createBaseScreen(50, new int[][] {
                { 3, 3 }, { 4, 3 }, { 4, 4 }
        });
        screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.MINE, 4, 4));

        Enemy bird = new Enemy(Enemy.Kind.ESCAPED_BIRD, 4, 3, 1);
        bird.hp = 500;
        screen.playerHp = bird.attack + 15;
        screen.enemies.add(bird);

        screen.enemyTurn();

        assertTrue("player should be killed by retreat mine blast", screen.gameOver);
        assertTrue("high-HP bird should survive the mine blast", bird.isAlive());
        assertEquals(4, bird.x);
        assertEquals(4, bird.y);
        assertNotEquals("retreat message must not overwrite mine game-over message",
                Localization.t("msg.bird_retreat", bird.label()), screen.message);
    }
}
