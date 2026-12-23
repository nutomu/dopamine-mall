package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #326（Startボタン＝ポーズ専用、Xボタン＝7タブ全部入りメニュー＋区切り線）の検証テスト。
 */
public class PauseAndMenuTabsTest {

    @After
    public void tearDown() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void xMenuHasSevenTabsWithDividerBetweenLogAndEncyclopedia() {
        assertEquals(7, MallOverlayRenderer.START_MENU_TAB_COUNT);
        assertEquals(0, MallOverlayRenderer.TAB_ITEMS);
        assertEquals(1, MallOverlayRenderer.TAB_SKILLS);
        assertEquals(2, MallOverlayRenderer.TAB_LOG);
        assertEquals(3, MallOverlayRenderer.TAB_ENCYCLOPEDIA);
        assertEquals(4, MallOverlayRenderer.TAB_TITLES);
        assertEquals(5, MallOverlayRenderer.TAB_HELP);
        assertEquals(6, MallOverlayRenderer.TAB_SETTINGS);
        assertEquals(MallOverlayRenderer.TAB_LOG, MallOverlayRenderer.START_MENU_DIVIDER_AFTER_TAB);

        float x0 = 180f;
        float yBottom = 672f;
        float barW = MallOverlayRenderer.START_MENU_TAB_BAR_W;
        float barH = 40f;
        float tabW = MallOverlayRenderer.startMenuTabWidth(barW);
        float logRight = MallOverlayRenderer.startMenuTabLeftX(x0, barW, MallOverlayRenderer.TAB_LOG) + tabW;
        float encLeft = MallOverlayRenderer.startMenuTabLeftX(x0, barW, MallOverlayRenderer.TAB_ENCYCLOPEDIA);
        float dividerX = MallOverlayRenderer.startMenuDividerX(x0, barW);

        assertTrue("区切り線はログタブの右側にあること", dividerX > logRight);
        assertTrue("区切り線は図鑑タブの左側にあること", dividerX < encLeft);
        assertEquals(MallOverlayRenderer.START_MENU_TAB_DIVIDER_GAP, encLeft - logRight, 0.01f);

        // 各タブの中央は対応タブ番号にヒットし、区切り線ギャップ中央は -1
        for (int i = 0; i < MallOverlayRenderer.START_MENU_TAB_COUNT; i++) {
            float center = MallOverlayRenderer.startMenuTabLeftX(x0, barW, i) + tabW * 0.5f;
            assertEquals("tab " + i, i,
                    MallOverlayRenderer.hitTestStartMenuTabStatic(x0, yBottom, barW, barH, center, yBottom + 20f));
        }
        assertEquals(-1, MallOverlayRenderer.hitTestStartMenuTabStatic(
                x0, yBottom, barW, barH, dividerX, yBottom + 20f));
        assertEquals(-1, MallOverlayRenderer.hitTestStartMenuTabStatic(
                x0, yBottom, barW, barH, x0 - 10f, yBottom + 20f));
    }

    @Test
    public void formatPlayTimeFormatsMinutesAndHours() {
        assertEquals("00:00", MallOverlayRenderer.formatPlayTime(-5f));
        assertEquals("00:00", MallOverlayRenderer.formatPlayTime(0f));
        assertEquals("00:09", MallOverlayRenderer.formatPlayTime(9.9f));
        assertEquals("01:05", MallOverlayRenderer.formatPlayTime(65f));
        assertEquals("59:59", MallOverlayRenderer.formatPlayTime(3599f));
        assertEquals("1:00:00", MallOverlayRenderer.formatPlayTime(3600f));
        assertEquals("2:05:09", MallOverlayRenderer.formatPlayTime(7509f));
    }

    @Test
    public void pauseMenuOrderAndConfirmDialogSpecifySuspendSaveState() {
        assertEquals("「ゲームに戻る」が最上部であること", 0, MallOverlayRenderer.PAUSE_ROW_RESUME);
        assertEquals(1, MallOverlayRenderer.PAUSE_ROW_SUSPEND);
        assertEquals(2, MallOverlayRenderer.PAUSE_ROW_QUIT);
        assertEquals(3, MallOverlayRenderer.PAUSE_ROW_COUNT);

        Localization.setLanguage(Localization.Language.JAPANESE);
        String[] noSaveJa = MallOverlayRenderer.pauseQuitConfirmLines(false);
        assertEquals(2, noSaveJa.length);
        assertTrue(noSaveJa[0].contains("中断セーブ"));
        assertTrue(noSaveJa[0].contains("なし"));
        assertTrue(noSaveJa[1].contains("進行"));

        String[] withSaveJa = MallOverlayRenderer.pauseQuitConfirmLines(true);
        assertEquals(2, withSaveJa.length);
        assertTrue(withSaveJa[0].contains("中断セーブ"));
        assertTrue(withSaveJa[0].contains("あり"));
        assertTrue(withSaveJa[1].contains("再開"));

        Localization.setLanguage(Localization.Language.ENGLISH);
        String[] noSaveEn = MallOverlayRenderer.pauseQuitConfirmLines(false);
        assertTrue(noSaveEn[0].contains("Suspend Save"));
        assertTrue(noSaveEn[1].contains("lost"));

        String[] withSaveEn = MallOverlayRenderer.pauseQuitConfirmLines(true);
        assertTrue(withSaveEn[0].contains("Suspend Save"));
        assertTrue(withSaveEn[1].contains("resume"));
    }

    @Test
    public void helpLocalizationReflectsStartAsPause() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertTrue(Localization.t("help.gp.menu", "X").contains("ポーズ：START"));
        assertTrue(Localization.t("help.kb.menu").contains("ポーズ Tab"));
        assertEquals("図鑑", Localization.t("menu.tab_encyclopedia"));
        assertEquals("称号", Localization.t("menu.tab_titles"));

        Localization.setLanguage(Localization.Language.ENGLISH);
        assertTrue(Localization.t("help.gp.menu", "X").contains("Pause: START"));
        assertTrue(Localization.t("help.kb.menu").contains("Pause: Tab"));
        assertEquals("Bestiary", Localization.t("menu.tab_encyclopedia"));
        assertEquals("Titles", Localization.t("menu.tab_titles"));
    }
}
