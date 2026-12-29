package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.Color;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

/**
 * {@link UiTheme} の共通デザイン定数・優先順位ロジック・代表画面適用の契約テスト（Issue #453 第1段階）。
 */
public class UiThemeTest {

    private static void assertValidColor(String name, Color c) {
        assertNotNull(name + " must not be null", c);
        assertTrue(name + ".r in [0,1]", c.r >= 0f && c.r <= 1f);
        assertTrue(name + ".g in [0,1]", c.g >= 0f && c.g <= 1f);
        assertTrue(name + ".b in [0,1]", c.b >= 0f && c.b <= 1f);
        assertTrue(name + ".a in [0,1]", c.a >= 0f && c.a <= 1f);
    }

    @Test
    public void paletteTokensAreValidAndReadable() {
        Color[] all = {
            UiTheme.PANEL_BG, UiTheme.PANEL_BG_OVERLAY, UiTheme.PANEL_BG_TITLE, UiTheme.PANEL_SHEEN,
            UiTheme.BORDER_SUBTLE, UiTheme.DIVIDER, UiTheme.ART_FRAME_BG,
            UiTheme.TEXT_PRIMARY, UiTheme.TEXT_SECONDARY, UiTheme.TEXT_HEADER_INFO,
            UiTheme.TEXT_MUTED, UiTheme.TEXT_META, UiTheme.TEXT_DISABLED,
            UiTheme.SELECT_BG, UiTheme.SELECT_ACCENT, UiTheme.SELECT_TEXT,
            UiTheme.SELECT_SUB_TEXT, UiTheme.TAB_ACTIVE_BG, UiTheme.TAB_ACTIVE_TEXT,
            UiTheme.EQUIPPED_TEXT, UiTheme.EQUIPPED_BADGE_BG, UiTheme.EQUIPPED_BADGE_BORDER,
            UiTheme.WARNING_TEXT, UiTheme.DANGER_TEXT, UiTheme.HEAL_TEXT, UiTheme.GOLD_TEXT
        };
        for (int i = 0; i < all.length; i++) {
            assertValidColor("token#" + i, all[i]);
        }

        // パネルは明るい下層・暗い上層双方で文字が読める高不透明度の暗色であること
        assertTrue("PANEL_BG alpha >= 0.85", UiTheme.PANEL_BG.a >= 0.85f);
        assertTrue("PANEL_BG_OVERLAY alpha >= 0.85", UiTheme.PANEL_BG_OVERLAY.a >= 0.85f);
        assertTrue("PANEL_BG_TITLE alpha >= 0.65", UiTheme.PANEL_BG_TITLE.a >= 0.65f);
        float panelLum = 0.2126f * UiTheme.PANEL_BG.r + 0.7152f * UiTheme.PANEL_BG.g + 0.0722f * UiTheme.PANEL_BG.b;
        float textLum = 0.2126f * UiTheme.TEXT_PRIMARY.r + 0.7152f * UiTheme.TEXT_PRIMARY.g + 0.0722f * UiTheme.TEXT_PRIMARY.b;
        assertTrue("Dark panel luminance < 0.15", panelLum < 0.15f);
        assertTrue("Primary text luminance > 0.9", textLum > 0.9f);
    }

    @Test
    public void spacingGridAndFontHierarchyAreConsistent() {
        assertEquals(4f, UiTheme.SPACE_XS, 0.001f);
        assertEquals(UiTheme.SPACE_XS * 2f, UiTheme.SPACE_SM, 0.001f);
        assertEquals(UiTheme.SPACE_SM * 2f, UiTheme.SPACE_MD, 0.001f);
        assertEquals(UiTheme.SPACE_SM * 3f, UiTheme.SPACE_LG, 0.001f);
        assertTrue(UiTheme.BORDER_HAIRLINE > 0f);
        assertTrue(UiTheme.BORDER_THIN > 0f);
        assertTrue(UiTheme.BADGE_H > 0f);

        assertEquals(3, UiTheme.FontRole.values().length);
        assertEquals(32, UiTheme.FontRole.HEADING.nominalPx());
        assertEquals(24, UiTheme.FontRole.BODY.nominalPx());
        assertEquals(16, UiTheme.FontRole.SUB.nominalPx());
    }

    @Test
    public void rowTextColorFollowsUnifiedPriority() {
        // 優先順: 選択中 > 危険 > 装備中 > 無効 > 通常
        assertSame(UiTheme.SELECT_TEXT, UiTheme.rowTextColor(true, true, true, true));
        assertSame(UiTheme.DANGER_TEXT, UiTheme.rowTextColor(false, true, true, true));
        assertSame(UiTheme.EQUIPPED_TEXT, UiTheme.rowTextColor(false, false, true, true));
        assertSame(UiTheme.TEXT_DISABLED, UiTheme.rowTextColor(false, false, false, true));
        assertSame(UiTheme.TEXT_PRIMARY, UiTheme.rowTextColor(false, false, false, false));
    }

    @Test
    public void drawHelpersSafelyHandleNullGraphicsObjects() {
        // OpenGLコンテキスト外のnull呼び出しで例外を出さないこと
        UiTheme.drawPanel(null, 0f, 0f, 100f, 100f, UiTheme.PANEL_BG);
        UiTheme.drawPanelBatch(null, null, 0f, 0f, 100f, 100f, UiTheme.PANEL_BG);
        UiTheme.drawSelectionRow(null, 0f, 0f, 100f, 32f);
        UiTheme.drawActiveTabHighlight(null, 0f, 0f, 100f, 40f);
        UiTheme.drawDivider(null, 0f, 100f, 50f);
        UiTheme.drawVerticalDivider(null, 50f, 0f, 100f);
        UiTheme.drawEquippedBadge(null, null, null, null, 0f, 0f, 80f, 22f, "装備中");
    }

    @Test
    public void representativeScreensUseUiThemeAndDocExists() throws Exception {
        File overlayFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        String src = new String(Files.readAllBytes(overlayFile.toPath()), StandardCharsets.UTF_8);

        int encStart = src.indexOf("void drawEncyclopedia(");
        int encEnd = src.indexOf("float[] shopMenuGeometry(", encStart);
        assertTrue("drawEncyclopedia found", encStart >= 0 && encEnd > encStart);
        String encMethod = src.substring(encStart, encEnd);
        assertTrue("drawEncyclopedia uses UiTheme.drawPanel", encMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawEncyclopedia uses UiTheme.drawSelectionRow", encMethod.contains("UiTheme.drawSelectionRow("));
        assertTrue("drawEncyclopedia uses UiTheme.equippedMarkerColor", encMethod.contains("UiTheme.equippedMarkerColor("));

        int invStart = src.indexOf("void drawInventory(");
        int invEnd = src.indexOf("void drawShopMenu(", invStart);
        assertTrue("drawInventory found", invStart >= 0 && invEnd > invStart);
        String invMethod = src.substring(invStart, invEnd);
        assertTrue("drawInventory uses UiTheme.drawPanel", invMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawInventory uses UiTheme.drawSelectionRow", invMethod.contains("UiTheme.drawSelectionRow("));
        assertTrue("drawInventory uses UiTheme.equippedMarkerColor", invMethod.contains("UiTheme.equippedMarkerColor("));
        assertTrue("drawInventory uses UiTheme.itemRowBodyColor", invMethod.contains("UiTheme.itemRowBodyColor("));

        File designDoc = locateRepoFile("docs/UI_DESIGN.md");
        assertTrue("docs/UI_DESIGN.md must exist", designDoc.isFile());
    }

    @Test
    public void phase2ScreensAndHudUseUiTheme() throws Exception {
        File overlayFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        String overlaySrc = new String(Files.readAllBytes(overlayFile.toPath()), StandardCharsets.UTF_8);

        // 共通区切り線ヘルパー
        int divStart = overlaySrc.indexOf("private void drawDivider(");
        int divEnd = overlaySrc.indexOf("static String formatInventoryRowLabel(", divStart);
        assertTrue("drawDivider found", divStart >= 0 && divEnd > divStart);
        assertTrue("drawDivider delegates to UiTheme.drawDivider",
                overlaySrc.substring(divStart, divEnd).contains("UiTheme.drawDivider("));

        // ポーズ（タイトル復帰確認含む）
        int pauseStart = overlaySrc.indexOf("void drawPauseMenu(");
        int pauseEnd = overlaySrc.indexOf("float[] skillsMenuGeometry(", pauseStart);
        assertTrue("drawPauseMenu found", pauseStart >= 0 && pauseEnd > pauseStart);
        String pauseMethod = overlaySrc.substring(pauseStart, pauseEnd);
        assertTrue("drawPauseMenu uses UiTheme.drawPanel", pauseMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawPauseMenu uses UiTheme.drawSelectionRow", pauseMethod.contains("UiTheme.drawSelectionRow("));

        // スキル
        int skillsStart = overlaySrc.indexOf("void drawSkillsMenu(");
        int skillsEnd = overlaySrc.indexOf("private void drawDiamondIcon(", skillsStart);
        assertTrue("drawSkillsMenu found", skillsStart >= 0 && skillsEnd > skillsStart);
        String skillsMethod = overlaySrc.substring(skillsStart, skillsEnd);
        assertTrue("drawSkillsMenu uses UiTheme.drawPanel", skillsMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawSkillsMenu uses UiTheme.drawSelectionRow", skillsMethod.contains("UiTheme.drawSelectionRow("));

        // 設定
        int settingsStart = overlaySrc.indexOf("void drawSettingsMenu(int selectedIndex, GamepadSettings.Layout gamepadLayout,\n"
                + "                          boolean skipReadStory, boolean muted, boolean japanese,\n"
                + "                          boolean reducedEffects)");
        if (settingsStart < 0) {
            settingsStart = overlaySrc.indexOf("void drawSettingsMenu(");
        }
        int settingsEnd = overlaySrc.indexOf("float[] logHistoryGeometry(", settingsStart);
        assertTrue("drawSettingsMenu found", settingsStart >= 0 && settingsEnd > settingsStart);
        String settingsMethod = overlaySrc.substring(settingsStart, settingsEnd);
        assertTrue("drawSettingsMenu uses UiTheme.drawPanel", settingsMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawSettingsMenu uses UiTheme.drawSelectionRow", settingsMethod.contains("UiTheme.drawSelectionRow("));

        // ショップ
        int shopStart = overlaySrc.indexOf("void drawShopMenu(");
        int shopEnd = overlaySrc.indexOf("static final int NPC_DEPOSIT_MAX_ROWS", shopStart);
        assertTrue("drawShopMenu found", shopStart >= 0 && shopEnd > shopStart);
        String shopMethod = overlaySrc.substring(shopStart, shopEnd);
        assertTrue("drawShopMenu uses UiTheme.drawPanel", shopMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawShopMenu uses UiTheme.drawSelectionRow", shopMethod.contains("UiTheme.drawSelectionRow("));
        assertTrue("drawShopMenu uses UiTheme.rowTextColor", shopMethod.contains("UiTheme.rowTextColor("));

        // 階段確認ダイアログ
        int stairsStart = overlaySrc.indexOf("void drawStairsConfirm(");
        int stairsEnd = overlaySrc.indexOf("void drawGameOver(", stairsStart);
        assertTrue("drawStairsConfirm found", stairsStart >= 0 && stairsEnd > stairsStart);
        String stairsMethod = overlaySrc.substring(stairsStart, stairsEnd);
        assertTrue("drawStairsConfirm uses UiTheme.drawPanel", stairsMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawStairsConfirm uses UiTheme.drawSelectionRow", stairsMethod.contains("UiTheme.drawSelectionRow("));

        // HUD
        File hudFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallHudRenderer.java");
        String hudSrc = new String(Files.readAllBytes(hudFile.toPath()), StandardCharsets.UTF_8);
        assertTrue("MallHudRenderer uses UiTheme.TEXT_PRIMARY", hudSrc.contains("UiTheme.TEXT_PRIMARY"));
        assertTrue("MallHudRenderer uses UiTheme.TEXT_MUTED", hudSrc.contains("UiTheme.TEXT_MUTED"));
        assertTrue("MallHudRenderer uses UiTheme.DANGER_TEXT", hudSrc.contains("UiTheme.DANGER_TEXT"));
        assertTrue("MallHudRenderer uses UiTheme.GOLD_TEXT", hudSrc.contains("UiTheme.GOLD_TEXT"));
        assertTrue("MallHudRenderer uses UiTheme.BORDER_HAIRLINE", hudSrc.contains("UiTheme.BORDER_HAIRLINE"));
    }

    @Test
    public void phase3aStartTabsLogAndHelpUseUiTheme() throws Exception {
        File overlayFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        String src = new String(Files.readAllBytes(overlayFile.toPath()), StandardCharsets.UTF_8);

        int tabStart = src.indexOf("void drawStartMenuTabBar(");
        int tabEnd = src.indexOf("static String formatPlayTime(", tabStart);
        assertTrue("drawStartMenuTabBar found", tabStart >= 0 && tabEnd > tabStart);
        String tabMethod = src.substring(tabStart, tabEnd);
        assertTrue("drawStartMenuTabBar uses UiTheme.drawPanel", tabMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawStartMenuTabBar uses UiTheme.drawActiveTabHighlight",
                tabMethod.contains("UiTheme.drawActiveTabHighlight("));
        assertTrue("drawStartMenuTabBar uses UiTheme.drawVerticalDivider",
                tabMethod.contains("UiTheme.drawVerticalDivider("));

        int logStart = src.indexOf("void drawLogHistory(");
        int logEnd = src.indexOf("static int cycleHelpSection(", logStart);
        assertTrue("drawLogHistory found", logStart >= 0 && logEnd > logStart);
        String logMethod = src.substring(logStart, logEnd);
        assertTrue("drawLogHistory uses UiTheme.drawPanel", logMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawLogHistory uses UiTheme.SELECT_TEXT", logMethod.contains("UiTheme.SELECT_TEXT"));
        assertTrue("drawLogHistory uses UiTheme.TEXT_META", logMethod.contains("UiTheme.TEXT_META"));

        int helpStart = src.indexOf("void drawHelp(boolean withStartTabs, int section,");
        int helpEnd = src.indexOf("void drawTitle(", helpStart);
        assertTrue("drawHelp found", helpStart >= 0 && helpEnd > helpStart);
        String helpMethod = src.substring(helpStart, helpEnd);
        assertTrue("drawHelp uses UiTheme.drawPanel", helpMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawHelp uses UiTheme.drawActiveTabHighlight",
                helpMethod.contains("UiTheme.drawActiveTabHighlight("));
        assertTrue("drawHelp uses UiTheme.TEXT_SECONDARY", helpMethod.contains("UiTheme.TEXT_SECONDARY"));
    }

    @Test
    public void phase3bNpcAndCustomShopMenusUseUiTheme() throws Exception {
        File overlayFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        String src = new String(Files.readAllBytes(overlayFile.toPath()), StandardCharsets.UTF_8);

        int depStart = src.indexOf("void drawNpcDepositMenu(");
        int depEnd = src.indexOf("void drawNpcClaimMenu(", depStart);
        assertTrue("drawNpcDepositMenu found", depStart >= 0 && depEnd > depStart);
        String depMethod = src.substring(depStart, depEnd);
        assertTrue("drawNpcDepositMenu uses UiTheme.drawPanel", depMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawNpcDepositMenu uses UiTheme.drawSelectionRow", depMethod.contains("UiTheme.drawSelectionRow("));
        assertTrue("drawNpcDepositMenu uses UiTheme.equippedMarkerColor", depMethod.contains("UiTheme.equippedMarkerColor("));
        assertTrue("drawNpcDepositMenu uses UiTheme.itemRowBodyColor", depMethod.contains("UiTheme.itemRowBodyColor("));
        assertTrue("drawNpcDepositMenu highlights negative enhanceLevel (Issue #486)",
                depMethod.contains("it.enhanceLevel < 0"));
        assertTrue("drawNpcDepositMenu renders item detail box (Issue #486 / #497)",
                depMethod.contains("drawCustomDetailBoxText("));

        int claimStart = src.indexOf("void drawNpcClaimMenu(");
        int claimEnd = src.indexOf("void drawCustomShopMenu(", claimStart);
        assertTrue("drawNpcClaimMenu found", claimStart >= 0 && claimEnd > claimStart);
        String claimMethod = src.substring(claimStart, claimEnd);
        assertTrue("drawNpcClaimMenu uses UiTheme.drawPanel", claimMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawNpcClaimMenu uses single CTA button (Issue #497)",
                claimMethod.contains("drawCustomShopButtonShape("));

        int customStart = src.indexOf("void drawCustomShopMenu(");
        int customEnd = src.indexOf("private static String shopEntryDescription(", customStart);
        assertTrue("drawCustomShopMenu found", customStart >= 0 && customEnd > customStart);
        String customMethod = src.substring(customStart, customEnd);
        assertTrue("drawCustomShopMenu uses UiTheme.drawPanel", customMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawCustomShopMenu uses UiTheme.drawSelectionRow", customMethod.contains("UiTheme.drawSelectionRow("));
        assertTrue("drawCustomShopMenu uses UiTheme.equippedMarkerColor", customMethod.contains("UiTheme.equippedMarkerColor("));
        assertTrue("drawCustomShopMenu uses UiTheme.itemRowBodyColor", customMethod.contains("UiTheme.itemRowBodyColor("));
        assertTrue("drawCustomShopMenu highlights negative enhanceLevel (Issue #486)",
                customMethod.contains("it.enhanceLevel < 0"));
        assertTrue("drawCustomShopMenu renders item detail box (Issue #486 / #492)",
                customMethod.contains("drawCustomDetailBoxText("));
    }

    @Test
    public void phase3cTitleGameOverAndPresentationUseUiTheme() throws Exception {
        File overlayFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        String src = new String(Files.readAllBytes(overlayFile.toPath()), StandardCharsets.UTF_8);

        int titleStart = src.indexOf("void drawTitle(");
        int titleEnd = src.indexOf("void drawInventory(", titleStart);
        assertTrue("drawTitle found", titleStart >= 0 && titleEnd > titleStart);
        String titleMethod = src.substring(titleStart, titleEnd);
        assertTrue("drawTitle uses UiTheme.drawPanel", titleMethod.contains("UiTheme.drawPanel("));
        assertTrue("drawTitle uses UiTheme.PANEL_BG_TITLE", titleMethod.contains("UiTheme.PANEL_BG_TITLE"));
        assertTrue("drawTitle uses UiTheme.drawSelectionRow", titleMethod.contains("UiTheme.drawSelectionRow("));
        assertTrue("drawTitle uses UiTheme.SELECT_TEXT", titleMethod.contains("UiTheme.SELECT_TEXT"));
        assertTrue("drawTitle uses UiTheme.TEXT_PRIMARY", titleMethod.contains("UiTheme.TEXT_PRIMARY"));

        int goStart = src.indexOf("void drawGameOver(");
        int goEnd = src.indexOf("void drawMinimap(", goStart);
        assertTrue("drawGameOver found", goStart >= 0 && goEnd > goStart);
        String goMethod = src.substring(goStart, goEnd);
        assertTrue("drawGameOver uses UiTheme.TEXT_MUTED", goMethod.contains("UiTheme.TEXT_MUTED"));
        assertTrue("drawGameOver uses UiTheme.TEXT_PRIMARY", goMethod.contains("UiTheme.TEXT_PRIMARY"));
        assertTrue("drawGameOver uses UiTheme.GOLD_TEXT", goMethod.contains("UiTheme.GOLD_TEXT"));
        assertTrue("drawGameOver uses UiTheme.TEXT_META", goMethod.contains("UiTheme.TEXT_META"));
        assertTrue("drawGameOver uses UiTheme.TEXT_SECONDARY", goMethod.contains("UiTheme.TEXT_SECONDARY"));
        assertTrue("drawGameOver uses UiTheme.TEXT_HEADER_INFO", goMethod.contains("UiTheme.TEXT_HEADER_INFO"));

        int miniStart = src.indexOf("void drawMinimap(Floor floor, int minimapMode, float compactCell,");
        int miniEnd = src.indexOf("void drawCenterBanner(", miniStart);
        assertTrue("drawMinimap found", miniStart >= 0 && miniEnd > miniStart);
        String miniMethod = src.substring(miniStart, miniEnd);
        assertTrue("drawMinimap uses UiTheme.PANEL_BG", miniMethod.contains("UiTheme.PANEL_BG"));
        assertTrue("drawMinimap uses UiTheme.BORDER_SUBTLE", miniMethod.contains("UiTheme.BORDER_SUBTLE"));
        assertTrue("drawMinimap uses UiTheme.BORDER_HAIRLINE", miniMethod.contains("UiTheme.BORDER_HAIRLINE"));

        int statusStart = src.indexOf("void drawStatusMessageBox(");
        int statusEnd = src.indexOf("static String truncateToWidth(", statusStart);
        assertTrue("drawStatusMessageBox found", statusStart >= 0 && statusEnd > statusStart);
        String statusMethod = src.substring(statusStart, statusEnd);
        assertTrue("drawStatusMessageBox uses UiTheme.SELECT_ACCENT", statusMethod.contains("UiTheme.SELECT_ACCENT"));

        assertEquals(UiTheme.GOLD_TEXT.r, MallOverlayRenderer.CENTER_SUBTITLE_R, 0.0001f);
        assertEquals(UiTheme.GOLD_TEXT.g, MallOverlayRenderer.CENTER_SUBTITLE_G, 0.0001f);
        assertEquals(UiTheme.GOLD_TEXT.b, MallOverlayRenderer.CENTER_SUBTITLE_B, 0.0001f);
        assertEquals(UiTheme.BORDER_HAIRLINE, MallOverlayRenderer.CENTER_LINE_HEIGHT, 0.0001f);
        assertEquals(UiTheme.PANEL_PAD_X, MallOverlayRenderer.STATUS_BOX_H_PADDING, 0.0001f);
    }

    @Test
    public void listSelectionRowAlignsBackgroundTextAndCursorCenters() throws Exception {
        float[] capHeights = {16f, 18f, 20f, 22f};
        float[] rowHeights = {32f, 34f, 40f, 44f, 50f};
        for (float capH : capHeights) {
            for (float rowH : rowHeights) {
                float baseline = 420f;
                float textCenter = baseline - capH * 0.5f;
                float cursorCenter = MallOverlayRenderer.selectionRowCenterY(baseline, capH);
                float bgBottom = MallOverlayRenderer.selectionRowBottomY(baseline, capH, rowH);
                float bgCenter = bgBottom + rowH * 0.5f;
                assertEquals("cursor center matches text center", textCenter, cursorCenter, 0.0001f);
                assertEquals("selection bg center matches text center", textCenter, bgCenter, 0.0001f);
            }
        }

        File overlayFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        String src = new String(Files.readAllBytes(overlayFile.toPath()), StandardCharsets.UTF_8);
        String[] methods = {
            "void drawInventory(",
            "void drawEncyclopedia(",
            "void drawPauseMenu(",
            "void drawSettingsMenu(",
            "void drawSkillsMenu(",
            "void drawShopMenu(",
            "void drawStairsConfirm("
        };
        for (String sig : methods) {
            int start = src.lastIndexOf(sig);
            assertTrue("method found: " + sig, start >= 0);
            int nextMethod = src.indexOf("\n    void ", start + sig.length());
            String body = nextMethod > start ? src.substring(start, nextMethod) : src.substring(start);
            assertTrue(sig + " uses selectionRowBottomY", body.contains("selectionRowBottomY("));
            assertTrue(sig + " uses selectionRowCenterY", body.contains("selectionRowCenterY("));
        }

        File screenFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallScreen.java");
        String screenSrc = new String(Files.readAllBytes(screenFile.toPath()), StandardCharsets.UTF_8);
        int skillsTouchStart = screenSrc.indexOf("overlayRenderer.skillsMenuGeometry();");
        int skillsTouchEnd = screenSrc.indexOf("if (showLog) {", skillsTouchStart);
        assertTrue("showSkills touch handler found", skillsTouchStart >= 0 && skillsTouchEnd > skillsTouchStart);
        String skillsTouchBlock = screenSrc.substring(skillsTouchStart, skillsTouchEnd);
        assertTrue("showSkills touch hit-test uses selectionRowBottomY",
                skillsTouchBlock.contains("MallOverlayRenderer.selectionRowBottomY(baseline, capH, skg[4] - 4f)"));
    }

    @Test
    public void itemListEquippedMarkerAndBodyColorAreUnified() throws Exception {
        // 選択可能行: [E] は常に青/シアン、選択不可行（A案）: [E] もグレー
        assertSame(UiTheme.EQUIPPED_TEXT, UiTheme.equippedMarkerColor(true));
        assertSame(UiTheme.TEXT_DISABLED, UiTheme.equippedMarkerColor(false));

        // 本体名: 選択可能行は 選択(黄) > 劣化(赤) > 通常(白)、選択不可行は常にグレー
        assertSame(UiTheme.SELECT_TEXT, UiTheme.itemRowBodyColor(true, false, true));
        assertSame(UiTheme.SELECT_TEXT, UiTheme.itemRowBodyColor(true, true, true));
        assertSame(UiTheme.DANGER_TEXT, UiTheme.itemRowBodyColor(false, true, true));
        assertSame(UiTheme.TEXT_PRIMARY, UiTheme.itemRowBodyColor(false, false, true));
        assertSame(UiTheme.TEXT_DISABLED, UiTheme.itemRowBodyColor(true, false, false));
        assertSame(UiTheme.TEXT_DISABLED, UiTheme.itemRowBodyColor(true, true, false));
        assertSame(UiTheme.TEXT_DISABLED, UiTheme.itemRowBodyColor(false, true, false));
        assertSame(UiTheme.TEXT_DISABLED, UiTheme.itemRowBodyColor(false, false, false));

        File overlayFile = locateRepoFile("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        String src = new String(Files.readAllBytes(overlayFile.toPath()), StandardCharsets.UTF_8);

        // 持ち物一覧: 選択不可行が存在しない例外のため selectable=true 固定
        int invStart = src.indexOf("void drawInventory(");
        int invEnd = src.indexOf("void drawShopMenu(", invStart);
        String invBody = src.substring(invStart, invEnd);
        assertTrue("drawInventory fixes equippedMarkerColor(true) (no unselectable rows)",
                invBody.contains("UiTheme.equippedMarkerColor(true)"));
        assertTrue("drawInventory fixes itemRowBodyColor(..., true) (no unselectable rows)",
                invBody.contains("UiTheme.itemRowBodyColor(sel, it.enhanceLevel < 0, true)"));

        // 転売ヤー預かり一覧: 選択不可行あり（A案で selectable をそのまま渡す）
        int depStart = src.indexOf("void drawNpcDepositMenu(");
        int depEnd = src.indexOf("void drawNpcClaimMenu(", depStart);
        String depBody = src.substring(depStart, depEnd);
        assertTrue("drawNpcDepositMenu passes selectable to equippedMarkerColor (Option A)",
                depBody.contains("UiTheme.equippedMarkerColor(selectable)"));
        assertTrue("drawNpcDepositMenu passes selectable to itemRowBodyColor",
                depBody.contains("UiTheme.itemRowBodyColor(selected, it.enhanceLevel < 0, selectable)"));
        assertFalse("drawNpcDepositMenu does not mix equipped into rowTextColor",
                depBody.contains("UiTheme.rowTextColor("));

        // カスタム屋 修理一覧: 劣化装備一覧で全行選択可能（danger=true, selectable=true）
        int repStart = src.indexOf("private void drawCustomShopRepair(");
        int repEnd = src.indexOf("private void drawCustomShopItemSelect(", repStart);
        String repBody = src.substring(repStart, repEnd);
        assertTrue("drawCustomShopRepair uses equippedMarkerColor(true)",
                repBody.contains("UiTheme.equippedMarkerColor(true)"));
        assertTrue("drawCustomShopRepair uses itemRowBodyColor(isSel, true, true)",
                repBody.contains("UiTheme.itemRowBodyColor(isSel, true, true)"));
        assertFalse("drawCustomShopRepair does not mix equipped into rowTextColor",
                repBody.contains("UiTheme.rowTextColor("));

        // カスタム屋 ステップ1・2一覧: 選択不可行あり（A案で selectable をそのまま渡す）
        int stepStart = src.indexOf("private void drawCustomShopItemSelect(");
        int stepEnd = src.indexOf("private void drawCustomShopComboStep(", stepStart);
        String stepBody = src.substring(stepStart, stepEnd);
        assertTrue("drawCustomShopItemSelect passes selectable to equippedMarkerColor (Option A)",
                stepBody.contains("UiTheme.equippedMarkerColor(selectable)"));
        assertTrue("drawCustomShopItemSelect passes selectable to itemRowBodyColor",
                stepBody.contains("UiTheme.itemRowBodyColor(isSel, it.enhanceLevel < 0, selectable)"));
        assertFalse("drawCustomShopItemSelect does not mix equipped into rowTextColor",
                stepBody.contains("UiTheme.rowTextColor("));
    }

    private static File locateRepoFile(String relativePath) {
        File direct = new File(relativePath);
        if (direct.exists()) {
            return direct;
        }
        File parent = new File("..", relativePath);
        if (parent.exists()) {
            return parent;
        }
        return direct;
    }
}
