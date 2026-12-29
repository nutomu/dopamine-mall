package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #351（{@code pause()} / {@code hide()} でのクイックアクションUI・
 * 再入ロック・ホールド／ダッシュ／向き予約系入力状態の一括クリア）の検証テスト。
 */
public class PauseHideInputClearTest {

    private static final class PauseTestScreen extends MallScreen {
        int turnCount = 0;

        PauseTestScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
            this.floorNumber = 1;
            loadFloorWithSeed(20261225L);
            this.enemies.clear();
            this.floor.gimmicks.clear();
            this.floor.carts.clear();
            this.floor.clearSpanningSprites();
            this.floor.facilities.clear();
            // プレイヤー周囲を歩行可能な床にして移動テストを安定化（Floor.tiles は [x][y]、Issue #435）
            this.playerX = Math.max(2, Math.min(this.floor.w - 3, this.playerX));
            this.playerY = Math.max(2, Math.min(this.floor.h - 3, this.playerY));
            int px = this.playerX;
            int py = this.playerY;
            this.floor.tiles[px][py] = Floor.Tile.FLOOR;
            if (this.floor.inBounds(px + 1, py)) {
                this.floor.tiles[px + 1][py] = Floor.Tile.FLOOR;
            }
            if (this.floor.inBounds(px - 1, py)) {
                this.floor.tiles[px - 1][py] = Floor.Tile.FLOOR;
            }
        }

        @Override
        void onPlayerTurnEnd(boolean enemyTurnExecuted) {
            turnCount++;
            super.onPlayerTurnEnd(enemyTurnExecuted);
        }
    }

    @Test
    public void pauseClosesQuickActionAndAllowsImmediateReopenWithoutKeyUp() {
        PauseTestScreen screen = new PauseTestScreen();
        assertTrue(screen.keyDown(Input.Keys.BUTTON_L1));
        assertTrue("L1押下でクイックアクションが開くこと", screen.quickActionSelector.isOpen());

        // フォーカス喪失（keyUpなし）
        screen.pause();

        assertFalse("pause()でクイックアクションが閉じること", screen.quickActionSelector.isOpen());
        assertFalse("pause()で再入ロックが解除されること",
                screen.quickActionSelector.isLockedUntilRelease());
        assertFalse("pause()でクリア対象入力状態が残らないこと",
                screen.hasAnyPauseClearableInputState());

        // 復帰後に keyUp なしで L1 を再押下して開けること
        assertTrue(screen.keyDown(Input.Keys.BUTTON_L1));
        assertTrue("復帰後にキー離し直しなしで再オープンできること",
                screen.quickActionSelector.isOpen());
    }

    @Test
    public void hideClosesQuickActionAndClearsActivationReleaseLock() {
        PauseTestScreen screen = new PauseTestScreen();
        assertTrue(screen.keyDown(Input.Keys.Y));
        assertTrue(screen.quickActionSelector.isOpen());
        // 発動直後の再入ロック状態を再現（L1/Y と A を押したまま hide()）
        screen.quickActionSelector.markActivated();
        assertFalse(screen.quickActionSelector.isOpen());
        assertTrue("発動直後は再入ロック中であること",
                screen.quickActionSelector.isLockedUntilRelease());

        // フォーカス喪失（keyUpなし）
        screen.hide();

        assertFalse("hide()で再入ロックが解除されること",
                screen.quickActionSelector.isLockedUntilRelease());
        assertFalse("hide()でクリア対象入力状態が残らないこと",
                screen.hasAnyPauseClearableInputState());

        // 復帰後にキー離し直しなしで再オープンできること
        assertTrue(screen.keyDown(Input.Keys.Y));
        assertTrue("hide()復帰後に再入ロックで阻害されず再オープンできること",
                screen.quickActionSelector.isOpen());
    }

    @Test
    public void pauseClearsActivationReleaseLockAndRestoresNormalOperation() {
        PauseTestScreen screen = new PauseTestScreen();
        assertTrue(screen.keyDown(Input.Keys.BUTTON_L1));
        screen.quickActionSelector.markActivated();
        assertTrue(screen.quickActionSelector.isLockedUntilRelease());

        screen.pause();

        assertFalse("pause()で再入ロックが解除されること",
                screen.quickActionSelector.isLockedUntilRelease());
        assertTrue(screen.keyDown(Input.Keys.BUTTON_L1));
        assertTrue("pause()復帰後にL1で即再オープンできること",
                screen.quickActionSelector.isOpen());
    }

    @Test
    public void pauseAndHideClearFaceReserveSoNextDirectionMovesNormally() {
        PauseTestScreen screen = new PauseTestScreen();
        int startX = screen.playerX;
        int startY = screen.playerY;

        assertTrue(screen.keyDown(Input.Keys.F));
        assertTrue("Fキーで向き変更予約が立つこと", screen.hasAnyPauseClearableInputState());

        screen.pause();
        assertFalse("pause()で向き変更予約がクリアされること",
                screen.hasAnyPauseClearableInputState());

        // 右移動が「向き変更だけ」にならず実際に1マス進むこと（Issue #706: 単方向タップは離した時点で確定）
        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        screen.keyUp(Input.Keys.RIGHT);
        assertEquals("向き変更予約クリア後は通常通り1マス移動すること", startX + 1, screen.playerX);
        assertEquals(startY, screen.playerY);

        // hide() でも同様に向き変更予約がクリアされること
        assertTrue(screen.keyDown(Input.Keys.F));
        screen.hide();
        assertFalse("hide()で向き変更予約がクリアされること",
                screen.hasAnyPauseClearableInputState());
        assertTrue(screen.keyDown(Input.Keys.LEFT));
        screen.keyUp(Input.Keys.LEFT);
        assertEquals("hide()後も通常通り1マス移動すること", startX, screen.playerX);
        assertEquals(startY, screen.playerY);
    }

    @Test
    public void pauseAndHideClearHoldDashWaitStatesAndPreventUnintendedStepOnResume() {
        // pause() の検証
        PauseTestScreen screen1 = new PauseTestScreen();
        screen1.seedHoldAndDashInputStateForTest();
        screen1.quickActionSelector.open();
        assertTrue(screen1.hasAnyPauseClearableInputState());

        int x1 = screen1.playerX;
        int y1 = screen1.playerY;
        int turns1 = screen1.turnCount;

        screen1.pause();

        assertFalse("pause()後に全ホールド・ダッシュ・予約状態がクリアされること",
                screen1.hasAnyPauseClearableInputState());
        for (int i = 0; i < 5; i++) {
            screen1.tickHeldInputForTest(0.2f);
        }
        assertEquals("pause()復帰後に残状態から意図しない移動が出ないこと", x1, screen1.playerX);
        assertEquals(y1, screen1.playerY);
        assertEquals("pause()復帰後に残状態から意図しないターン消費が出ないこと", turns1, screen1.turnCount);

        // hide() の検証
        PauseTestScreen screen2 = new PauseTestScreen();
        screen2.seedHoldAndDashInputStateForTest();
        screen2.quickActionSelector.markActivated();
        assertTrue(screen2.hasAnyPauseClearableInputState());

        int x2 = screen2.playerX;
        int y2 = screen2.playerY;
        int turns2 = screen2.turnCount;

        screen2.hide();

        assertFalse("hide()後に全ホールド・ダッシュ・予約状態がクリアされること",
                screen2.hasAnyPauseClearableInputState());
        for (int i = 0; i < 5; i++) {
            screen2.tickHeldInputForTest(0.2f);
        }
        assertEquals("hide()復帰後に残状態から意図しない移動が出ないこと", x2, screen2.playerX);
        assertEquals(y2, screen2.playerY);
        assertEquals("hide()復帰後に残状態から意図しないターン消費が出ないこと", turns2, screen2.turnCount);
    }
}
