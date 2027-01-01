package com.nutomu.dopaminemall;

import java.util.Random;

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

    /** 10F（バイト田中ボス階）を初期化してボス参照を返す。 */
    private static Enemy setupBossFloor(EnemyTurnSpyScreen screen) {
        screen.floorNumber = 10;
        screen.loadFloorWithSeed(20261225L);
        assertTrue("10Fはボス部屋ありフロアであること", screen.floor.hasBossRoom);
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

    /** トゲ反射（ARMOR_THORNS）100%発動の防具を作って装備するヘルパー。 */
    private static void equipGuaranteedThornsArmor(EnemyTurnSpyScreen screen) {
        Item armor = new Item(Item.Kind.JACKET, 0, 0);
        armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_THORNS, 100);
        armor.comboBonusPercent = 100;
        screen.equippedArmor = armor;
    }

    /** 乱数依存を排除し、トゲ反射が確実に発動する固定乱数を設定する。 */
    private static void setDeterministicThornsRng(EnemyTurnSpyScreen screen) {
        screen.playRng = new Random(0L) {
            @Override
            public double nextDouble() {
                return 0.0;
            }
            @Override
            public float nextFloat() {
                // ボスのスキル発動判定(nextFloat() < skillChance)を回避するため 0.99f を返す
                return 0.99f;
            }
        };
    }

    @Test
    public void shouldStopTurnEndAfterEnemyStatusForStoryMatchesStoryShowingState() {
        assertTrue("毒撃破で会話が開いた場合はターン終了処理を中断すること",
                MallScreen.shouldStopTurnEndAfterEnemyStatusForStory(true));
        assertFalse("会話が開いていない場合はターン終了処理を続行すること",
                MallScreen.shouldStopTurnEndAfterEnemyStatusForStory(false));
    }

    @Test
    public void enemyTurnStopsRemainingEnemiesAndTurnEndWhenArmorThornsDefeatsBoss() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        screen.bossRoomActivated = true;
        setDeterministicThornsRng(screen);

        // ボスを先頭、後続の雑魚敵を2体目にして両方とも主人公に隣接させる
        screen.enemies.clear();
        screen.playerX = (screen.floor.bossRoomX0 + screen.floor.bossRoomX1) / 2;
        screen.playerY = (screen.floor.bossRoomY0 + screen.floor.bossRoomY1) / 2;
        boss.x = screen.playerX - 1;
        boss.y = screen.playerY;
        boss.hp = 1;
        Enemy trailing = new Enemy(Enemy.Kind.PART_TIMER, screen.playerX + 1, screen.playerY, 9);
        screen.enemies.add(boss);
        screen.enemies.add(trailing);

        equipGuaranteedThornsArmor(screen);
        screen.playerHp = 200;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);
        screen.dopamine = 50f;

        screen.enemyTurn();

        assertFalse("ボスがトゲ反射で撃破されていること", screen.enemies.contains(boss));
        assertTrue("ボス撃破後ストーリー会話が表示されること", screen.storyManager.isShowing());
        assertFalse("ゲームオーバーになっていないこと", screen.gameOver);
        assertEquals("会話発火時点で onPlayerTurnEnd がスキップされること",
                0, screen.playerTurnEndCount);
        assertEquals("後続敵の攻撃も実行されていないこと（trailingの突進タイマー未使用）",
                0f, trailing.lungeTimer, 0.0001f);
        assertEquals("主人公の毒残りターンが消費されていないこと",
                5, screen.playerStatus.remaining(StatusEffect.Kind.POISON));
        float dpAfterBossDefeat = screen.dopamine;
        assertTrue("ボス撃破のDP加算のみで減衰していないこと", dpAfterBossDefeat > 50f);

        // 会話終了後にターン状態が止まったままにならず通常どおり再開することを確認
        screen.storyManager.dismiss();
        assertFalse(screen.storyManager.isShowing());
        screen.playerHp = 200;
        screen.enemyTurn();
        assertEquals("会話終了後は次の敵ターンと onPlayerTurnEnd が再開すること",
                1, screen.enemyTurnExecutedCount);
        assertTrue("会話終了後は後続敵が行動できること", trailing.lungeTimer > 0f);
        assertEquals("会話終了後は主人公の毒も通常どおり進むこと",
                4, screen.playerStatus.remaining(StatusEffect.Kind.POISON));
        assertTrue("会話終了後はDP減衰も再開すること", screen.dopamine < dpAfterBossDefeat);
    }

    @Test
    public void enemyTurnContinuesWhenArmorThornsDefeatsBossAndSkipReadSuppressesStory() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        screen.bossRoomActivated = true;
        setDeterministicThornsRng(screen);
        // 撃破後会話を既読＋skipRead ON にして会話が出ない状態を作る
        assertTrue(screen.storyManager.triggerBossDefeated(boss.kind));
        screen.storyManager.dismiss();
        screen.storyManager.setSkipRead(true);

        screen.enemies.clear();
        screen.playerX = (screen.floor.bossRoomX0 + screen.floor.bossRoomX1) / 2;
        screen.playerY = (screen.floor.bossRoomY0 + screen.floor.bossRoomY1) / 2;
        boss.x = screen.playerX - 1;
        boss.y = screen.playerY;
        boss.hp = 1;
        Enemy trailing = new Enemy(Enemy.Kind.PART_TIMER, screen.playerX + 1, screen.playerY, 9);
        screen.enemies.add(boss);
        screen.enemies.add(trailing);

        equipGuaranteedThornsArmor(screen);
        screen.playerHp = 200;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);
        screen.dopamine = 50f;

        screen.enemyTurn();

        assertFalse("ボスがトゲ反射で撃破されていること", screen.enemies.contains(boss));
        assertFalse("skipRead ON なので会話は表示されないこと", screen.storyManager.isShowing());
        assertTrue("会話が出ない場合は後続敵が従来どおり行動すること", trailing.lungeTimer > 0f);
        assertEquals("会話が出ない場合は onPlayerTurnEnd(true) が従来どおり実行されること",
                1, screen.enemyTurnExecutedCount);
        assertEquals("主人公の毒ターンが従来どおり進むこと",
                4, screen.playerStatus.remaining(StatusEffect.Kind.POISON));
    }

    @Test
    public void onPlayerTurnEndStopsPlayerPoisonAndDpDecayWhenEnemyPoisonDefeatsBoss() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        screen.bossRoomActivated = true;

        // ボス（HP1・毒）と後続敵（毒）を配置し、主人公は毒HP1・DP50の危機状態にする
        screen.enemies.clear();
        boss.hp = 1;
        boss.status.apply(StatusEffect.Kind.POISON, 3, false);
        Enemy other = new Enemy(Enemy.Kind.PART_TIMER, boss.x + 1, boss.y, 9);
        other.hp = 50;
        other.status.apply(StatusEffect.Kind.POISON, 3, false);
        screen.enemies.add(boss);
        screen.enemies.add(other);

        screen.playerHp = 1;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);
        screen.dopamine = 50f;

        screen.onPlayerTurnEnd(true);

        assertFalse("ボスが毒ダメージで撃破されていること", screen.enemies.contains(boss));
        assertTrue("ボス撃破後ストーリー会話が表示されること", screen.storyManager.isShowing());
        assertFalse("会話発火直後の主人公毒死でゲームオーバーにならないこと", screen.gameOver);
        assertTrue("主人公が毒死せず生存していること", screen.playerHp >= 1);
        assertEquals("主人公の毒残りターンが消費されていないこと",
                5, screen.playerStatus.remaining(StatusEffect.Kind.POISON));
        float dpAfterBossDefeat = screen.dopamine;
        assertTrue("ボス撃破のDP加算のみで減衰していないこと", dpAfterBossDefeat > 50f);
        assertEquals("後続敵の毒も会話発火時点で止まっていること",
                3, other.status.remaining(StatusEffect.Kind.POISON));

        // 会話終了後にターン状態が止まったままにならず通常どおり再開することを確認
        screen.storyManager.dismiss();
        assertFalse(screen.storyManager.isShowing());
        screen.playerHp = 50;
        screen.enemyTurn();
        assertEquals("会話終了後は主人公の毒が再開すること",
                4, screen.playerStatus.remaining(StatusEffect.Kind.POISON));
        assertTrue("会話終了後はDP減衰も再開すること", screen.dopamine < dpAfterBossDefeat);
    }

    @Test
    public void onPlayerTurnEndContinuesWhenEnemyPoisonDefeatsBossAndSkipReadSuppressesStory() {
        EnemyTurnSpyScreen screen = new EnemyTurnSpyScreen();
        Enemy boss = setupBossFloor(screen);
        screen.bossRoomActivated = true;
        // 撃破後会話を既読＋skipRead ON にして会話が出ない状態を作る
        assertTrue(screen.storyManager.triggerBossDefeated(boss.kind));
        screen.storyManager.dismiss();
        screen.storyManager.setSkipRead(true);

        screen.enemies.clear();
        boss.hp = 1;
        boss.status.apply(StatusEffect.Kind.POISON, 3, false);
        Enemy other = new Enemy(Enemy.Kind.PART_TIMER, boss.x + 1, boss.y, 9);
        other.hp = 50;
        other.status.apply(StatusEffect.Kind.POISON, 3, false);
        screen.enemies.add(boss);
        screen.enemies.add(other);

        // レベルアップ回復でHP比較が揺れないよう、十分高いレベルに設定
        screen.playerLevel = 30;
        screen.playerHp = 50;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);
        screen.dopamine = 50f;

        screen.onPlayerTurnEnd(true);

        assertFalse("ボスが毒ダメージで撃破されていること", screen.enemies.contains(boss));
        assertFalse("skipRead ON なので会話は表示されないこと", screen.storyManager.isShowing());
        assertEquals("会話が出ない場合は後続敵の毒も従来どおり進むこと",
                2, other.status.remaining(StatusEffect.Kind.POISON));
        assertTrue("会話が出ない場合は主人公の毒ダメージも従来どおり入ること",
                screen.playerHp < 50);
        assertEquals("主人公の毒残りターンも従来どおり消費されること",
                4, screen.playerStatus.remaining(StatusEffect.Kind.POISON));
    }
}
