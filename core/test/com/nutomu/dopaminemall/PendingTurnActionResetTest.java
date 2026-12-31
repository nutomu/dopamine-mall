package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #421: 滑る床でのボス部屋入室ストーリー会話中断（{@code slideOnSlippery()}）および
 * 落とし穴・跳ね上げ床による階移動（{@code loadFloorWithSeed()}）の直後に
 * {@code pendingTurnAction = TURN_ACTION_WALK} が残留せず、続く非歩行アクションで
 * DP 0% 歩行ダメージ誤発火や不正な HP 自然回復が起きないことを検証するテスト。
 */
public class PendingTurnActionResetTest {

    /**
     * 1回の自然回復判定で即座に HP+1 となるよう最大HPを500（500 * 0.002 = 1.0）に固定し、
     * {@code TURN_ACTION_WALK} の持ち越し有無を確実に検知できるテスト用 MallScreen。
     */
    private static final class TestMallScreen extends MallScreen {
        TestMallScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
        }

        @Override
        int playerMaxHp() {
            return 500;
        }
    }

    /** 移動可能な隣接2マス (x, y) -> (x+dx, y+dy) を探す（敵・カート・滑る床・ギミックをクリア）。 */
    private static int[] findWalkableStep(MallScreen screen) {
        Floor f = screen.floor;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = 1; y < f.h - 1; y++) {
            for (int x = 1; x < f.w - 1; x++) {
                if (!f.isWalkable(x, y)) {
                    continue;
                }
                for (int[] d : dirs) {
                    int nx = x + d[0];
                    int ny = y + d[1];
                    if (f.isWalkable(nx, ny) && f.cartAt(nx, ny) == null) {
                        f.gimmicks.clear();
                        f.gimmickAt(0, 0);
                        f.slippery[x][y] = false;
                        f.slippery[nx][ny] = false;
                        screen.enemies.clear();
                        return new int[]{x, y, d[0], d[1]};
                    }
                }
            }
        }
        throw new AssertionError("歩行可能な隣接マスが見つかりません");
    }

    /**
     * ボス部屋の外2マスから1歩で滑る床へ入り、続く滑走1歩目でボス部屋へ入室できる
     * (startX, startY, dx, dy) を探す。
     */
    private static int[] findSlipperyBossRoomEntry(MallScreen screen) {
        Floor f = screen.floor;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = 2; y < f.h - 2; y++) {
            for (int x = 2; x < f.w - 2; x++) {
                if (f.isInBossRoom(x, y) || !f.isWalkable(x, y)) {
                    continue;
                }
                for (int[] d : dirs) {
                    int midX = x + d[0];
                    int midY = y + d[1];
                    int inX = midX + d[0];
                    int inY = midY + d[1];
                    if (midX <= 0 || midX >= f.w - 1 || midY <= 0 || midY >= f.h - 1
                            || inX <= 0 || inX >= f.w - 1 || inY <= 0 || inY >= f.h - 1) {
                        continue;
                    }
                    if (!f.isInBossRoom(midX, midY) && f.isInBossRoom(inX, inY)
                            && f.isWalkable(midX, midY) && f.isWalkable(inX, inY)
                            && f.cartAt(midX, midY) == null && f.cartAt(inX, inY) == null) {
                        f.gimmicks.clear();
                        f.gimmickAt(0, 0);
                        f.slippery[x][y] = false;
                        f.slippery[midX][midY] = true;
                        f.slippery[inX][inY] = false;
                        return new int[]{x, y, d[0], d[1]};
                    }
                }
            }
        }
        throw new AssertionError("滑る床経由のボス部屋入室ルートが見つかりません");
    }

    /** プレイヤー隣接マスに反撃しない睡眠状態のダミー敵を配置し、非歩行アクション（attackEnemyAt）対象にする。 */
    private static Enemy spawnSleepingAdjacentDummy(MallScreen screen) {
        screen.enemies.clear();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            int ex = screen.playerX + d[0];
            int ey = screen.playerY + d[1];
            if (screen.floor.isWalkable(ex, ey)) {
                Enemy dummy = new Enemy(Enemy.Kind.PART_TIMER, ex, ey, 1, 1, 0);
                screen.enemies.add(dummy);
                return dummy;
            }
        }
        throw new AssertionError("ダミー敵を配置できる隣接マスが見つかりません");
    }

    @Test
    public void pitfallFloorTransitionResetsPendingWalkForDpZeroAndRegen() {
        TestMallScreen screen = new TestMallScreen();
        screen.floorNumber = 2;
        screen.loadFloorWithSeed(20261225L);
        int[] step = findWalkableStep(screen);
        screen.playerX = step[0];
        screen.playerY = step[1];
        screen.floor.gimmicks.add(new Floor.Gimmick(
                Floor.GimmickKind.PITFALL, step[0] + step[2], step[1] + step[3]));

        assertTrue("落とし穴マスへ歩行できること", screen.tryMove(step[2], step[3]));
        assertEquals("落とし穴で1Fへ階移動していること", 1, screen.floorNumber);
        assertFalse("階移動後に TURN_ACTION_WALK が残留していないこと",
                screen.isPendingTurnActionWalk());

        // 直後の非歩行アクション（通常攻撃）で DP 0% 歩行ダメージが誤発火しないこと
        Enemy dummy = spawnSleepingAdjacentDummy(screen);
        screen.dopamine = 0f;
        screen.playerHp = 1;
        screen.attackEnemyAt(dummy.x, dummy.y, dummy);
        assertFalse("DP 0% 時の非歩行アクションで歩行ダメージ死しないこと", screen.gameOver);
        assertEquals("DP 0% 時の非歩行アクションでHPが減少しないこと", 1, screen.playerHp);

        // 再度落とし穴で階移動し、DP > 0% 時の非歩行アクションで不正なHP自然回復が起きないこと
        screen.floorNumber = 2;
        screen.loadFloorWithSeed(20261225L);
        step = findWalkableStep(screen);
        screen.playerX = step[0];
        screen.playerY = step[1];
        screen.floor.gimmicks.add(new Floor.Gimmick(
                Floor.GimmickKind.PITFALL, step[0] + step[2], step[1] + step[3]));
        assertTrue(screen.tryMove(step[2], step[3]));
        assertEquals(1, screen.floorNumber);

        dummy = spawnSleepingAdjacentDummy(screen);
        screen.dopamine = 50f;
        screen.playerHp = 100;
        screen.attackEnemyAt(dummy.x, dummy.y, dummy);
        assertEquals("DP > 0% 時の非歩行アクションでHP自然回復が誤発火しないこと", 100, screen.playerHp);
    }

    @Test
    public void launchFloorTransitionViaDashResetsPendingWalk() {
        TestMallScreen screen = new TestMallScreen();
        screen.floorNumber = 2;
        screen.loadFloorWithSeed(20261225L);
        int[] step = findWalkableStep(screen);
        screen.playerX = step[0];
        screen.playerY = step[1];
        screen.floor.gimmicks.add(new Floor.Gimmick(
                Floor.GimmickKind.LAUNCH, step[0] + step[2], step[1] + step[3]));

        assertTrue("ダッシュで跳ね上げ床へ進入できること", screen.tryDashStep(step[2], step[3]));
        assertEquals("跳ね上げ床で3Fへ階移動していること", 3, screen.floorNumber);
        assertFalse("跳ね上げ床の階移動後に TURN_ACTION_WALK が残留していないこと",
                screen.isPendingTurnActionWalk());

        Enemy dummy = spawnSleepingAdjacentDummy(screen);
        screen.dopamine = 0f;
        screen.playerHp = 10;
        screen.attackEnemyAt(dummy.x, dummy.y, dummy);
        assertEquals("跳ね上げ床後の非歩行アクションで DP 0% 歩行ダメージが入らないこと",
                10, screen.playerHp);
    }

    @Test
    public void slipperyBossRoomStoryInterruptResetsPendingWalkForDpZeroAndRegen() {
        // ケース1: DP 0% での誤歩行ダメージ防止
        TestMallScreen screen = new TestMallScreen();
        screen.floorNumber = 10;
        screen.loadFloorWithSeed(20261225L);
        assertTrue(screen.floor.hasBossRoom);
        Enemy boss = null;
        for (Enemy e : screen.enemies) {
            if (e.isBoss) {
                boss = e;
                break;
            }
        }
        assertNotNull(boss);
        int[] route = findSlipperyBossRoomEntry(screen);
        // ボス以外の敵を除き、ボスを滑走先から離す
        screen.enemies.clear();
        boss.x = screen.floor.bossSpawnX;
        boss.y = screen.floor.bossSpawnY;
        screen.enemies.add(boss);

        screen.playerX = route[0];
        screen.playerY = route[1];
        screen.dopamine = 50f;
        screen.playerHp = 50;

        assertTrue("滑る床経由でボス部屋へ滑走入室できること", screen.tryMove(route[2], route[3]));
        assertTrue("ボス部屋が起動していること", screen.bossRoomActivated);
        assertTrue("滑走中のボス部屋入室で戦前ストーリー会話が表示されること",
                screen.storyManager.isShowing());
        assertFalse("滑る床の会話中断後に TURN_ACTION_WALK が残留していないこと",
                screen.isPendingTurnActionWalk());

        // 会話を閉じた直後に DP 0% で非歩行アクションを実行しても歩行ダメージが入らないこと
        screen.storyManager.dismiss();
        Enemy dummy = spawnSleepingAdjacentDummy(screen);
        screen.dopamine = 0f;
        screen.playerHp = 1;
        screen.attackEnemyAt(dummy.x, dummy.y, dummy);
        assertFalse("会話中断後の非歩行アクションで DP 0% 歩行ダメージ死しないこと", screen.gameOver);
        assertEquals("会話中断後の非歩行アクションでHPが減少しないこと", 1, screen.playerHp);

        // ケース2: DP > 0% での不正HP自然回復防止
        TestMallScreen screen2 = new TestMallScreen();
        screen2.floorNumber = 10;
        screen2.loadFloorWithSeed(20261225L);
        Enemy boss2 = null;
        for (Enemy e : screen2.enemies) {
            if (e.isBoss) {
                boss2 = e;
                break;
            }
        }
        assertNotNull(boss2);
        int[] route2 = findSlipperyBossRoomEntry(screen2);
        screen2.enemies.clear();
        boss2.x = screen2.floor.bossSpawnX;
        boss2.y = screen2.floor.bossSpawnY;
        screen2.enemies.add(boss2);
        screen2.playerX = route2[0];
        screen2.playerY = route2[1];
        screen2.dopamine = 50f;
        screen2.playerHp = 100;

        assertTrue(screen2.tryMove(route2[2], route2[3]));
        assertTrue(screen2.storyManager.isShowing());
        assertFalse(screen2.isPendingTurnActionWalk());

        screen2.storyManager.dismiss();
        Enemy dummy2 = spawnSleepingAdjacentDummy(screen2);
        screen2.dopamine = 50f;
        screen2.playerHp = 100;
        screen2.attackEnemyAt(dummy2.x, dummy2.y, dummy2);
        assertEquals("会話中断後の非歩行アクションでHP自然回復が誤発火しないこと",
                100, screen2.playerHp);
    }
}
