package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #405: ボス部屋入室時（{@code tryMove}／{@code tryDashStep}）の戦前会話発火や、
 * ボス撃破時の撃破後会話発火直後に {@code enemyTurn()} がスキップされること、
 * および {@code skipRead} ON 等で会話が出ない場合は従来どおり {@code enemyTurn()} が
 * 実行されることを検証するテスト。
 */
public class BossStoryEnemyTurnSkipTest {

    /** onPlayerTurnEnd の実行回数を記録できるテスト用 MallScreen。 */
    private static final class EnemyTurnSpyScreen extends MallScreen {
        int playerTurnEndCount = 0;
        int enemyTurnExecutedCount = 0;

        EnemyTurnSpyScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
        }

        @Override
        void onPlayerTurnEnd(boolean enemyTurnExecuted) {
            playerTurnEndCount++;
            if (enemyTurnExecuted) {
                enemyTurnExecutedCount++;
            }
            super.onPlayerTurnEnd(enemyTurnExecuted);
        }
    }

    /** 9F（アルバイト 田中ボス階）を初期化してボス参照を返す。 */
    private static Enemy setupBossFloor(EnemyTurnSpyScreen screen) {
        screen.floorNumber = 9;
        screen.loadFloorWithSeed(20261225L);
        assertTrue("9Fはボス部屋ありフロアであること", screen.floor.hasBossRoom);
        assertFalse(screen.bossRoomActivated);
        Enemy boss = null;
        for (Enemy e : screen.enemies) {
            if (e.isBoss) {
                boss = e;
                break;
            }
        }
        assertNotNull("ボスが配置されていること", boss);
        return boss;
    }

    /**
     * ボス部屋の外から1歩でボス部屋へ入室できる (startX, startY, dx, dy) を探す。
     * 入室先マスに敵・カート・ギミックがない位置を返す。
     */
    private static int[] findBossRoomEntryStep(EnemyTurnSpyScreen screen) {
        Floor f = screen.floor;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = 1; y < f.h - 1; y++) {
            for (int x = 1; x < f.w - 1; x++) {
                if (f.isInBossRoom(x, y) || !f.isWalkable(x, y)) {
                    continue;
                }
                for (int[] d : dirs) {
                    int nx = x + d[0];
                    int ny = y + d[1];
                    if (f.isInBossRoom(nx, ny) && f.isWalkable(nx, ny)
                            && f.cartAt(nx, ny) == null
                            && !f.slippery[nx][ny]) {
                        // 入室先マスのギミック・敵を除外して純粋な入室をテスト
                        f.gimmicks.clear();
                        return new int[]{x, y, d[0], d[1]};
                    }
                }
            }
        }
        throw new AssertionError("ボス部屋入口の隣接ステップが見つかりません");
    }

    @Test
    public void shouldSkipEnemyTurnForStoryMatchesStoryShowingState() {
        assertTrue("会話表示中は enemyTurn をスキップすること",
                MallScreen.shouldSkipEnemyTurnForStory(true));
        assertFalse("会話非表示なら enemyTurn を実行すること",
                MallScreen.shouldSkipEnemyTurnForStory(false));
    }

    @Test
    public void tryMoveIntoBossRoomSkipsEnemyTurnWhenPreBattleStoryShows() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        int[] step = findBossRoomEntryStep(screen);
        screen.playerX = step[0];
        screen.playerY = step[1];
        // ボスを入室先から離しておき、入室ステップ自体が攻撃にならないようにする
        boss.x = screen.floor.bossSpawnX;
        boss.y = screen.floor.bossSpawnY;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);
        int hpBefore = screen.playerHp;

        assertTrue("通常歩行でボス部屋へ入室できること", screen.tryMove(step[2], step[3]));
        assertTrue("ボス部屋が起動すること", screen.bossRoomActivated);
        assertTrue("ボス戦前会話が表示されること", screen.storyManager.isShowing());
        assertEquals("会話表示中は enemyTurn が実行されないこと", 0, screen.playerTurnEndCount);
        assertEquals("敵ターン未実行のため毒ダメージ等が入らないこと", hpBefore, screen.playerHp);

        // 会話を閉じた後は主人公の行動から通常どおり敵ターンが再開する
        screen.storyManager.dismiss();
        assertFalse(screen.storyManager.isShowing());
        screen.enemyTurn();
        assertEquals("会話終了後は通常どおり enemyTurn が実行されること", 1, screen.enemyTurnExecutedCount);
    }

    @Test
    public void tryMoveIntoBossRoomRunsEnemyTurnWhenSkipReadSuppressesStory() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        // 既読＋skipRead ON で戦前会話が出ない状態を作る
        assertTrue(screen.storyManager.triggerBossPreBattle(boss.kind));
        screen.storyManager.dismiss();
        screen.storyManager.setSkipRead(true);

        int[] step = findBossRoomEntryStep(screen);
        screen.playerX = step[0];
        screen.playerY = step[1];
        boss.x = screen.floor.bossSpawnX;
        boss.y = screen.floor.bossSpawnY;

        assertTrue(screen.tryMove(step[2], step[3]));
        assertTrue(screen.bossRoomActivated);
        assertFalse("skipRead ON の既読会話は表示されないこと", screen.storyManager.isShowing());
        assertEquals("会話が出ない場合は従来どおり enemyTurn が実行されること",
                1, screen.enemyTurnExecutedCount);
    }

    @Test
    public void tryDashStepIntoBossRoomSkipsEnemyTurnWhenStoryShows() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        int[] step = findBossRoomEntryStep(screen);
        screen.playerX = step[0];
        screen.playerY = step[1];
        boss.x = screen.floor.bossSpawnX;
        boss.y = screen.floor.bossSpawnY;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);
        int hpBefore = screen.playerHp;

        assertTrue("ダッシュ1歩でボス部屋へ入室できること", screen.tryDashStep(step[2], step[3]));
        assertTrue(screen.bossRoomActivated);
        assertTrue("ダッシュ入室でもボス戦前会話が表示されること", screen.storyManager.isShowing());
        assertEquals("ダッシュ入室の会話表示中も enemyTurn が実行されないこと",
                0, screen.playerTurnEndCount);
        assertEquals("敵ターン未実行のため毒ダメージ等が入らないこと", hpBefore, screen.playerHp);
    }

    @Test
    public void tryDashStepIntoBossRoomRunsEnemyTurnWhenSkipReadSuppressesStory() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        assertTrue(screen.storyManager.triggerBossPreBattle(boss.kind));
        screen.storyManager.dismiss();
        screen.storyManager.setSkipRead(true);

        int[] step = findBossRoomEntryStep(screen);
        screen.playerX = step[0];
        screen.playerY = step[1];
        boss.x = screen.floor.bossSpawnX;
        boss.y = screen.floor.bossSpawnY;

        assertTrue(screen.tryDashStep(step[2], step[3]));
        assertTrue(screen.bossRoomActivated);
        assertFalse(screen.storyManager.isShowing());
        assertEquals("ダッシュ入室でも会話が出ない場合は従来どおり enemyTurn が実行されること",
                1, screen.enemyTurnExecutedCount);
    }

    @Test
    public void bossDefeatSkipsEnemyTurnWhenDefeatedStoryShows() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        screen.bossRoomActivated = true;
        // 主人公をボスの隣に置き、HP1のボスを通常攻撃で撃破する
        screen.playerX = boss.x - 1;
        screen.playerY = boss.y;
        boss.hp = 1;
        // 毒HP1の危機状態でも撃破直後の敵ターンが走らず会話が強制終了されないことを確認
        screen.playerHp = 1;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);

        screen.attackEnemyAt(boss.x, boss.y, boss);

        assertFalse("ボスが撃破されて除去されること", screen.enemies.contains(boss));
        assertTrue("ボス撃破後会話が表示されること", screen.storyManager.isShowing());
        assertFalse("撃破直後の毒死等でゲームオーバーにならないこと", screen.gameOver);
        assertEquals("ボス撃破後会話の表示中は enemyTurn が実行されないこと",
                0, screen.playerTurnEndCount);
        assertTrue("撃破直後に毒ダメージで死亡していないこと", screen.playerHp >= 1);
        assertEquals("敵ターン未実行のため毒の残りターンが消費されないこと",
                5, screen.playerStatus.remaining(StatusEffect.Kind.POISON));
    }

    @Test
    public void bossDefeatRunsEnemyTurnWhenSkipReadSuppressesStory() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        screen.bossRoomActivated = true;
        // 撃破後会話を既読＋skipRead ON にして会話が出ない状態を作る
        assertTrue(screen.storyManager.triggerBossDefeated(boss.kind));
        screen.storyManager.dismiss();
        screen.storyManager.setSkipRead(true);

        screen.playerX = boss.x - 1;
        screen.playerY = boss.y;
        boss.hp = 1;

        screen.attackEnemyAt(boss.x, boss.y, boss);

        assertFalse("ボスが撃破されて除去されること", screen.enemies.contains(boss));
        assertFalse("skipRead ON の既読撃破後会話は表示されないこと", screen.storyManager.isShowing());
        assertEquals("会話が出ない場合は従来どおり enemyTurn が実行されること",
                1, screen.enemyTurnExecutedCount);
    }
}
