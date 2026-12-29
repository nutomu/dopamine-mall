package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #352:
 * 1. touchDown() で showSkills / showLog が story / debug / encyclopedia / title / gameOver より
 *    後ろ（keyDown()・render() と同じ階層順）で判定されること。
 * 2. triggerGameOver() で開いている全モーダル／メニュー状態が確実に閉じ、
 *    ゲームオーバー画面のキー・タップ入力でタイトルへ戻れること。
 */
public class TouchPriorityAndGameOverModalTest {

    @Test
    public void resolveTouchModalLayerPrioritizesUpperScreensOverSkillsAndLog() {
        // showSkills / showLog が開いていても、上位の story / debug / encyclopedia / title / gameOver が優先される
        assertEquals(MallScreen.TouchModalLayer.STORY,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, true, false, false,
                        false, false, false, true, true,
                        false, false, false, false, false, false));

        assertEquals(MallScreen.TouchModalLayer.DEBUG,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, true, false,
                        false, false, false, true, true,
                        false, false, false, false, false, false));

        assertEquals(MallScreen.TouchModalLayer.DEBUG,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, true,
                        false, false, false, true, true,
                        false, false, false, false, false, false));

        assertEquals(MallScreen.TouchModalLayer.ENCYCLOPEDIA,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        true, false, false, true, true,
                        false, false, false, false, false, false));

        assertEquals(MallScreen.TouchModalLayer.TITLE,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        false, true, false, true, true,
                        false, false, false, false, false, false));

        assertEquals(MallScreen.TouchModalLayer.GAME_OVER,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        false, false, true, true, true,
                        false, false, false, false, false, false));

        // 上位画面がすべて閉じていればダンジョン内モーダル層として SKILLS -> LOG -> INFO_DESK_MENU -> NPC_MENU ... の順に解決される
        assertEquals(MallScreen.TouchModalLayer.SKILLS,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        false, false, false, true, true,
                        true, true, true, true, true, true));

        assertEquals(MallScreen.TouchModalLayer.LOG,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        false, false, false, false, true,
                        true, true, true, true, true, true));

        assertEquals(MallScreen.TouchModalLayer.INFO_DESK_MENU,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        false, false, false, false, false,
                        true, true, true, true, true, true));

        assertEquals(MallScreen.TouchModalLayer.NPC_MENU,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        false, false, false, false, false,
                        false, true, true, true, true, true));

        assertEquals(MallScreen.TouchModalLayer.DUNGEON,
                MallScreen.resolveTouchModalLayer(
                        false, false, false, false, false, false,
                        false, false, false, false, false,
                        false, false, false, false, false, false));
    }

    @Test
    public void touchDownAdvancesStoryEvenWhenSkillsOrLogFlagIsSet() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.showSkills = true;
        screen.showLog = true;

        assertTrue(screen.storyManager.triggerGameStart());
        assertTrue(screen.storyManager.isShowing());
        int beforeLine = screen.storyManager.currentLineIndex();

        // showSkills / showLog が true でも、ストーリー表示中のタップはストーリー送りへルーティングされる
        assertTrue(screen.touchDown(100, 100, 0, 0));
        assertTrue("タップでストーリーが1行進む（または完了する）こと",
                !screen.storyManager.isShowing()
                        || screen.storyManager.currentLineIndex() != beforeLine);
        assertTrue("背後の showSkills にタップが吸われて閉じたりしないこと", screen.showSkills);
        assertTrue("背後の showLog にタップが吸われて閉じたりしないこと", screen.showLog);
    }

    @Test
    public void touchDownConsumesDebugScreensBeforeSkillsAndLog() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.showSkills = true;
        screen.showLog = true;

        screen.debugMenu = true;
        assertTrue(screen.touchDown(100, 100, 0, 0));
        assertTrue("debugMenu 表示中は showSkills に貫通しないこと", screen.showSkills);
        assertTrue("debugMenu 表示中は showLog に貫通しないこと", screen.showLog);

        screen.debugMenu = false;
        screen.spriteDebug = true;
        assertTrue(screen.touchDown(100, 100, 0, 0));
        assertTrue("spriteDebug 表示中は showSkills に貫通しないこと", screen.showSkills);
        assertTrue("spriteDebug 表示中は showLog に貫通しないこと", screen.showLog);
    }

    @Test
    public void touchDownReturnsToTitleOnGameOverEvenWhenSkillsOrLogFlagIsSet() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = true;
        screen.gameOverOverlayShown = true;
        screen.showSkills = true;
        screen.showLog = true;

        assertTrue(screen.touchDown(100, 100, 0, 0));
        assertTrue("ゲームオーバー画面のタップでタイトル画面へ戻ること", screen.titleScreen);
        assertFalse(screen.gameOver);
        assertFalse(screen.showSkills);
        assertFalse(screen.showLog);
    }

    @Test
    public void triggerGameOverClosesAllOpenModalStates() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;

        // 全モーダル・メニュー状態を同時に開いた状態を作る
        screen.showPauseMenu = true;
        screen.pauseConfirmQuit = true;
        screen.pauseNotice = "saved";
        screen.showSettings = true;
        screen.showHelp = true;
        screen.showEncyclopedia = true;
        screen.showInventory = true;
        screen.showSkills = true;
        screen.showLog = true;
        screen.showShopMenu = true;
        screen.showNpcMenu = true;
        screen.activeNpc = new DepositNpc.FloorNpc(DepositNpc.NpcKind.values()[0], 3, 3, false);
        screen.showStairsConfirm = true;
        screen.debugMenu = true;
        screen.spriteDebug = true;

        screen.triggerGameOver();

        assertTrue(screen.gameOver);
        assertFalse("showPauseMenu が閉じること", screen.showPauseMenu);
        assertFalse("pauseConfirmQuit がクリアされること", screen.pauseConfirmQuit);
        assertNull("pauseNotice がクリアされること", screen.pauseNotice);
        assertFalse("showSettings が閉じること", screen.showSettings);
        assertFalse("showHelp が閉じること", screen.showHelp);
        assertFalse("showEncyclopedia が閉じること", screen.showEncyclopedia);
        assertFalse("showInventory が閉じること", screen.showInventory);
        assertFalse("showSkills が閉じること", screen.showSkills);
        assertFalse("showLog が閉じること", screen.showLog);
        assertFalse("showShopMenu が閉じること", screen.showShopMenu);
        assertFalse("showNpcMenu が閉じること", screen.showNpcMenu);
        assertNull("activeNpc がクリアされること", screen.activeNpc);
        assertFalse("showStairsConfirm が閉じること", screen.showStairsConfirm);
        assertFalse("debugMenu が閉じること", screen.debugMenu);
        assertFalse("spriteDebug が閉じること", screen.spriteDebug);
    }

    @Test
    public void gameOverInputReturnsToTitleAfterClosingEachModal() {
        String[] modalNames = {
                "showPauseMenu",
                "showSettings",
                "showHelp",
                "showEncyclopedia",
                "showInventory",
                "showSkills",
                "showLog",
                "showShopMenu",
                "showNpcMenu",
                "showStairsConfirm",
                "debugMenu",
                "spriteDebug"
        };

        for (String modal : modalNames) {
            // 1. タップ入力でタイトルへ戻れること
            MallScreen tapScreen = new MallScreen(null);
            tapScreen.titleScreen = false;
            tapScreen.gameOver = false;
            openModal(tapScreen, modal);

            tapScreen.triggerGameOver();
            assertTrue(modal + " で triggerGameOver() 後に gameOver=true になること", tapScreen.gameOver);
            // 入力ロック中は誤スキップされずオーバーレイ未表示のまま維持されること（Issue #710）
            assertTrue(modal + " でロック中タップが消費されること", tapScreen.touchDown(100, 100, 0, 0));
            assertFalse(modal + " でロック中はタイトルへ戻らないこと", tapScreen.titleScreen);
            assertFalse(modal + " でロック中はオーバーレイへ遷移しないこと", tapScreen.gameOverOverlayShown);
            // ロック解除後の1回目タップでオーバーレイ表示、2回目タップでタイトルへ戻れること
            tapScreen.gameOverElapsed = MallScreen.GAME_OVER_INPUT_LOCK_SECONDS;
            assertTrue(modal + " でロック解除後のタップが受理されること", tapScreen.touchDown(100, 100, 0, 0));
            assertTrue(modal + " で1回目タップ後にオーバーレイ表示になること", tapScreen.gameOverOverlayShown);
            assertFalse(modal + " で1回目タップ後はまだタイトルへ戻らないこと", tapScreen.titleScreen);
            assertTrue(modal + " でゲームオーバータップが受理されること", tapScreen.touchDown(100, 100, 0, 0));
            assertTrue(modal + " から死亡後、タップでタイトルへ戻れること", tapScreen.titleScreen);
            assertFalse(modal + " からタイトル復帰後に gameOver=false になること", tapScreen.gameOver);

            // 2. キー入力（Enter）でもロック解除後2回でタイトルへ戻れること
            MallScreen keyScreen = new MallScreen(null);
            keyScreen.titleScreen = false;
            keyScreen.gameOver = false;
            openModal(keyScreen, modal);

            keyScreen.triggerGameOver();
            keyScreen.gameOverElapsed = MallScreen.GAME_OVER_INPUT_LOCK_SECONDS;
            assertTrue(modal + " でロック解除後の Enter キーが受理されること",
                    keyScreen.keyDown(Input.Keys.ENTER));
            assertTrue(modal + " で1回目 Enter 後にオーバーレイ表示になること", keyScreen.gameOverOverlayShown);
            assertFalse(modal + " で1回目 Enter 後はまだタイトルへ戻らないこと", keyScreen.titleScreen);
            keyScreen.keyUp(Input.Keys.ENTER);
            assertTrue(modal + " でゲームオーバー Enter キーが受理されること",
                    keyScreen.keyDown(Input.Keys.ENTER));
            assertTrue(modal + " から死亡後、Enter キーでタイトルへ戻れること", keyScreen.titleScreen);
            assertFalse(modal + " からキー復帰後に gameOver=false になること", keyScreen.gameOver);
        }
    }

    private static void openModal(MallScreen screen, String modalName) {
        if ("showPauseMenu".equals(modalName)) {
            screen.showPauseMenu = true;
            screen.pauseConfirmQuit = true;
            screen.pauseNotice = "notice";
        } else if ("showSettings".equals(modalName)) {
            screen.showSettings = true;
        } else if ("showHelp".equals(modalName)) {
            screen.showHelp = true;
        } else if ("showEncyclopedia".equals(modalName)) {
            screen.showEncyclopedia = true;
        } else if ("showInventory".equals(modalName)) {
            screen.showInventory = true;
        } else if ("showSkills".equals(modalName)) {
            screen.showSkills = true;
        } else if ("showLog".equals(modalName)) {
            screen.showLog = true;
        } else if ("showShopMenu".equals(modalName)) {
            screen.showShopMenu = true;
        } else if ("showNpcMenu".equals(modalName)) {
            screen.showNpcMenu = true;
            screen.activeNpc = new DepositNpc.FloorNpc(DepositNpc.NpcKind.values()[0], 2, 2, false);
        } else if ("showStairsConfirm".equals(modalName)) {
            screen.showStairsConfirm = true;
        } else if ("debugMenu".equals(modalName)) {
            screen.debugMenu = true;
        } else if ("spriteDebug".equals(modalName)) {
            screen.spriteDebug = true;
        } else {
            throw new IllegalArgumentException("Unknown modal: " + modalName);
        }
    }
}
