package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #625: MallScreen.currentMenuOptions() / currentMenuFocus() の
 * showPauseMenu 対応と subScreenName() 優先順位一致を検証する。
 */
public class MenuModalPriorityTest {

    private static MallScreen newBaseScreen() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        return screen;
    }

    private static void setInt(MallScreen screen, String fieldName, int value) throws Exception {
        Field f = MallScreen.class.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.setInt(screen, value);
    }

    @After
    public void tearDown() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void pauseMenuReturnsOptionsAndClampedFocus() throws Exception {
        Localization.setLanguage(Localization.Language.JAPANESE);
        MallScreen screen = newBaseScreen();
        screen.showPauseMenu = true;
        screen.pauseConfirmQuit = false;
        screen.showSettings = true;
        screen.showSkills = true;

        List<String> opts = screen.currentMenuOptions();
        assertEquals(MallOverlayRenderer.PAUSE_ROW_COUNT, opts.size());
        assertEquals(Localization.t("pause.resume"), opts.get(0));
        assertEquals(Localization.t("pause.suspend_save"), opts.get(1));
        assertEquals(Localization.t("pause.return_title"), opts.get(2));

        setInt(screen, "pauseMenuIndex", 1);
        assertEquals(1, screen.currentMenuFocus());
        setInt(screen, "pauseMenuIndex", -3);
        assertEquals(0, screen.currentMenuFocus());
        setInt(screen, "pauseMenuIndex", 99);
        assertEquals(MallOverlayRenderer.PAUSE_ROW_COUNT - 1, screen.currentMenuFocus());
    }

    @Test
    public void pauseConfirmQuitReturnsTwoChoicesAndClampedFocus() throws Exception {
        Localization.setLanguage(Localization.Language.JAPANESE);
        MallScreen screen = newBaseScreen();
        screen.showPauseMenu = true;
        screen.pauseConfirmQuit = true;

        List<String> opts = screen.currentMenuOptions();
        assertEquals(MallOverlayRenderer.PAUSE_CONFIRM_COUNT, opts.size());
        assertEquals(Localization.t("pause.confirm_yes"), opts.get(0));
        assertEquals(Localization.t("pause.confirm_no"), opts.get(1));

        setInt(screen, "pauseConfirmIndex", 0);
        assertEquals(0, screen.currentMenuFocus());
        setInt(screen, "pauseConfirmIndex", 1);
        assertEquals(1, screen.currentMenuFocus());
        setInt(screen, "pauseConfirmIndex", -1);
        assertEquals(0, screen.currentMenuFocus());
        setInt(screen, "pauseConfirmIndex", 5);
        assertEquals(MallOverlayRenderer.PAUSE_CONFIRM_COUNT - 1, screen.currentMenuFocus());
    }

    @Test
    public void showSkillsYieldsToHigherPriorityModalsInFocusAndOptions() throws Exception {
        MallScreen screen = newBaseScreen();
        screen.showSkills = true;
        setInt(screen, "selectedSkill", 1);

        // 単独時はスキル2件とフォーカス1
        assertEquals(2, screen.currentMenuOptions().size());
        assertEquals(1, screen.currentMenuFocus());

        // showHelp の方が優先（subScreenName: help > skills）
        screen.showHelp = true;
        assertTrue(screen.currentMenuOptions().isEmpty());
        assertEquals(-1, screen.currentMenuFocus());
        screen.showHelp = false;

        // showInfoDeskMenu の方が優先（subScreenName: info_desk > skills）
        screen.showInfoDeskMenu = true;
        screen.infoDeskMenuIndex = 2;
        assertEquals(Localization.t("info_desk.menu_info"), screen.currentMenuOptions().get(0));
        assertEquals(2, screen.currentMenuFocus());
        screen.showInfoDeskMenu = false;

        // showLog の方が優先（subScreenName: log > skills）
        screen.showLog = true;
        assertTrue(screen.currentMenuOptions().isEmpty());
        assertEquals(-1, screen.currentMenuFocus());
    }

    @Test
    public void npcMenuTakesPriorityOverInfoDeskAndLogTakesPriorityOverSkills() {
        MallScreen screen = newBaseScreen();
        screen.showNpcMenu = true;
        screen.showInfoDeskMenu = true;
        screen.infoDeskMenuIndex = 2;
        // activeNpc == null かつ所持アイテムなし → NPC メニュー側（空 / -1）が勝つ
        assertTrue(screen.currentMenuOptions().isEmpty());
        assertEquals(-1, screen.currentMenuFocus());

        // showInfoDeskMenu は showLog より優先
        screen.showNpcMenu = false;
        screen.showLog = true;
        assertEquals(3, screen.currentMenuOptions().size());
        assertEquals(2, screen.currentMenuFocus());
    }
}
