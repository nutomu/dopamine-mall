package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #426（Android ゲームパッド {@code BUTTON_START} と Web 版 Start（{@code TAB}）の
 * {@code resolveTabKeyAction()} 経由での完全統一）の回帰テスト。
 */
public class StartButtonParityTest {

    private static final int[] START_KEYS = {
            Input.Keys.TAB,
            Input.Keys.BUTTON_START
    };

    private static final class StartParityTestScreen extends MallScreen {
        StartParityTestScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
            this.floorNumber = 1;
            loadFloorWithSeed(20261225L);
            this.enemies.clear();
            this.floor.gimmicks.clear();
            this.floor.carts.clear();
        }
    }

    private static void press(MallScreen screen, int keycode) {
        assertTrue(screen.keyDown(keycode));
        screen.keyUp(keycode);
    }

    @Test
    public void isStartKeyMatchesOnlyTabAndButtonStart() {
        assertTrue(MallScreen.isStartKey(Input.Keys.TAB));
        assertTrue(MallScreen.isStartKey(Input.Keys.BUTTON_START));
        assertFalse(MallScreen.isStartKey(Input.Keys.BUTTON_A));
        assertFalse(MallScreen.isStartKey(Input.Keys.BUTTON_B));
        assertFalse(MallScreen.isStartKey(Input.Keys.BUTTON_SELECT));
        assertFalse(MallScreen.isStartKey(Input.Keys.ENTER));
        assertFalse(MallScreen.isStartKey(Input.Keys.ESCAPE));
    }

    @Test
    public void dungeonNormalPlayTogglesPauseForBothStartKeys() {
        for (int key : START_KEYS) {
            StartParityTestScreen screen = new StartParityTestScreen();
            assertFalse(screen.isPauseMenuOpenForTest());

            press(screen, key);
            assertTrue("通常ダンジョンでポーズが開くこと (key=" + key + ")",
                    screen.isPauseMenuOpenForTest());
            assertFalse(screen.isHelpOpenForTest());

            press(screen, key);
            assertFalse("再押下でポーズが閉じること (key=" + key + ")",
                    screen.isPauseMenuOpenForTest());
        }
    }

    @Test
    public void quickActionOpenCancelsSelectorAndOpensPauseForBothStartKeys() {
        for (int key : START_KEYS) {
            StartParityTestScreen screen = new StartParityTestScreen();
            assertTrue(screen.keyDown(Input.Keys.BUTTON_L1));
            assertTrue("事前条件: クイックアクション展開中", screen.quickActionSelector.isOpen());

            press(screen, key);
            assertFalse("クイックアクションがキャンセルされること (key=" + key + ")",
                    screen.quickActionSelector.isOpen());
            assertTrue("クイックアクション展開中でもポーズが開くこと (key=" + key + ")",
                    screen.isPauseMenuOpenForTest());
        }
    }

    @Test
    public void shopNpcAndStairsModalsIgnoreBothStartKeysWithoutClosing() {
        for (int key : START_KEYS) {
            // ショップ画面
            StartParityTestScreen shopScreen = new StartParityTestScreen();
            shopScreen.setModalStatesForStartKeyTest(false, false, true, false);
            press(shopScreen, key);
            assertTrue("ショップ画面が閉じないこと (key=" + key + ")",
                    shopScreen.isShopMenuOpenForTest());
            assertFalse(shopScreen.isPauseMenuOpenForTest());
            assertFalse(shopScreen.isHelpOpenForTest());

            // NPC画面
            StartParityTestScreen npcScreen = new StartParityTestScreen();
            npcScreen.setModalStatesForStartKeyTest(false, false, false, true);
            press(npcScreen, key);
            assertTrue("NPC画面が閉じないこと (key=" + key + ")",
                    npcScreen.isNpcMenuOpenForTest());
            assertFalse(npcScreen.isPauseMenuOpenForTest());
            assertFalse(npcScreen.isHelpOpenForTest());

            // 階段確認ダイアログ
            StartParityTestScreen stairsScreen = new StartParityTestScreen();
            stairsScreen.setModalStatesForStartKeyTest(false, true, false, false);
            press(stairsScreen, key);
            assertTrue("階段確認ダイアログが閉じないこと (key=" + key + ")",
                    stairsScreen.isStairsConfirmOpenForTest());
            assertFalse(stairsScreen.isPauseMenuOpenForTest());
            assertFalse(stairsScreen.isHelpOpenForTest());

            // 案内所メニュー（Issue #579）
            StartParityTestScreen infoDeskScreen = new StartParityTestScreen();
            infoDeskScreen.showInfoDeskMenu = true;
            press(infoDeskScreen, key);
            assertTrue("案内所メニューが閉じないこと (key=" + key + ")",
                    infoDeskScreen.showInfoDeskMenu);
            assertFalse(infoDeskScreen.isPauseMenuOpenForTest());
            assertFalse(infoDeskScreen.isHelpOpenForTest());
        }
    }

    @Test
    public void titleScreenOpensAndClosesHelpWithoutStartingGameForBothStartKeys() {
        for (int key : START_KEYS) {
            StartParityTestScreen screen = new StartParityTestScreen();
            screen.titleScreen = true;

            press(screen, key);
            assertTrue("タイトル画面でヘルプが開くこと (key=" + key + ")",
                    screen.isHelpOpenForTest());
            assertTrue("タイトル画面でゲーム開始にならないこと (key=" + key + ")",
                    screen.titleScreen);
            assertFalse(screen.isPauseMenuOpenForTest());

            press(screen, key);
            assertFalse("再押下でヘルプが閉じること (key=" + key + ")",
                    screen.isHelpOpenForTest());
            assertTrue("ヘルプを閉じてもタイトル画面のままであること (key=" + key + ")",
                    screen.titleScreen);
        }

        // 決定操作（BUTTON_A）は従来通りゲーム開始できること
        StartParityTestScreen confirmScreen = new StartParityTestScreen();
        confirmScreen.titleScreen = true;
        press(confirmScreen, Input.Keys.BUTTON_A);
        assertFalse("BUTTON_A でタイトルからゲーム開始できること", confirmScreen.titleScreen);
        assertFalse(confirmScreen.isHelpOpenForTest());
    }

    @Test
    public void gameOverAndDebugScreensToggleHelpForBothStartKeys() {
        for (int key : START_KEYS) {
            // ゲームオーバー画面
            StartParityTestScreen gameOverScreen = new StartParityTestScreen();
            gameOverScreen.gameOver = true;
            press(gameOverScreen, key);
            assertTrue("ゲームオーバー画面でヘルプが開くこと (key=" + key + ")",
                    gameOverScreen.isHelpOpenForTest());
            assertTrue("タイトルへ戻らずゲームオーバー維持 (key=" + key + ")",
                    gameOverScreen.gameOver);
            assertFalse(gameOverScreen.isPauseMenuOpenForTest());
            press(gameOverScreen, key);
            assertFalse(gameOverScreen.isHelpOpenForTest());

            // デバッグメニュー画面
            StartParityTestScreen debugScreen = new StartParityTestScreen();
            debugScreen.debugMenu = true;
            press(debugScreen, key);
            assertTrue("デバッグメニュー画面でヘルプが開くこと (key=" + key + ")",
                    debugScreen.isHelpOpenForTest());
            assertTrue(debugScreen.debugMenu);
            assertFalse(debugScreen.isPauseMenuOpenForTest());
            press(debugScreen, key);
            assertFalse(debugScreen.isHelpOpenForTest());

            // スプライトデバッグ画面
            StartParityTestScreen spriteDebugScreen = new StartParityTestScreen();
            spriteDebugScreen.setModalStatesForStartKeyTest(true, false, false, false);
            press(spriteDebugScreen, key);
            assertTrue("スプライトデバッグ画面でヘルプが開くこと (key=" + key + ")",
                    spriteDebugScreen.isHelpOpenForTest());
            assertTrue(spriteDebugScreen.isSpriteDebugOpenForTest());
            assertFalse(spriteDebugScreen.isPauseMenuOpenForTest());
            press(spriteDebugScreen, key);
            assertFalse(spriteDebugScreen.isHelpOpenForTest());
        }
    }
}
