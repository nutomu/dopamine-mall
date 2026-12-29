package com.nutomu.dopaminemall;

import org.junit.After;
import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #182（トルネコ式持ち物一覧・記号廃止・説明/レアリティ下部表示・▶カーソル＆固定X座標・行ベースライン）の単体テスト。
 */
public class MenuUiLayoutTest {

    @After
    public void restoreLanguage() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void inventoryRowLabelOmitsSymbolsAndInlineDescriptions() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item sword = new Item(Item.Kind.UMBRELLA, 0, 0);
        sword.enhanceLevel = 2;
        String equippedRow = MallOverlayRenderer.formatInventoryRowLabel(sword, true);
        assertTrue(equippedRow.startsWith("[E] "));
        assertTrue(equippedRow.contains(sword.kind.label()));
        assertTrue(equippedRow.contains("+2"));
        assertFalse(equippedRow.contains("装備中"));
        assertFalse(equippedRow.contains(String.valueOf(sword.kind.symbol)));
        assertFalse(equippedRow.startsWith("> "));
        assertFalse(equippedRow.contains(" - "));

        Item potion = new Item(Item.Kind.DRINK, 0, 0);
        potion.count = 3;
        String stackRow = MallOverlayRenderer.formatInventoryRowLabel(potion, false);
        assertTrue(stackRow.startsWith(MallOverlayRenderer.UNEQUIPPED_PREFIX_SPACER));
        assertEquals(equippedRow.indexOf(sword.kind.label()), stackRow.indexOf(potion.kind.label()));
        assertTrue(stackRow.contains("x3"));
        assertFalse(stackRow.contains(String.valueOf(potion.kind.symbol)));
        assertFalse(stackRow.contains("[E]"));
    }

    @Test
    public void inventoryDetailShowsCategoryAndHidesRarity() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item sword = new Item(Item.Kind.UMBRELLA, 0, 0);
        sword.enhanceLevel = -2;
        String row = MallOverlayRenderer.formatInventoryRowLabel(sword, false);
        String effect = MallOverlayRenderer.formatInventoryEffectLine(sword);
        String meta = MallOverlayRenderer.formatInventoryMetaLine(sword);
        assertTrue(row.contains("-2"));
        assertTrue(effect.contains("攻撃"));
        assertTrue(effect.contains("-20%"));
        assertEquals("［武器］", meta);
        assertFalse(meta.contains("R" + sword.kind.rarity));
        assertFalse(meta.contains("コモン"));

        assertEquals("［武器］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.STUN_GUN, 0, 0)));
        assertEquals("［遠距離］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.DARTS, 0, 0)));
        assertEquals("［消耗品］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.DRINK, 0, 0)));
        assertEquals("［ガジェット］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.BUZZER, 0, 0)));
        assertEquals("［ガジェット］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.SPARKLER, 0, 0)));
        assertEquals("［ガジェット］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.FIRECRACKER, 0, 0)));
        assertEquals("［ガジェット］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.CAFFEINE, 0, 0)));
        assertEquals("［防具］", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.APRON, 0, 0)));

        Localization.setLanguage(Localization.Language.ENGLISH);
        assertEquals("[Weapon]", MallOverlayRenderer.formatInventoryMetaLine(sword));
        assertEquals("[Weapon]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.STUN_GUN, 0, 0)));
        assertEquals("[Ranged]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.DARTS, 0, 0)));
        assertEquals("[Consumable]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.DRINK, 0, 0)));
        assertEquals("[Gadget]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.BUZZER, 0, 0)));
        assertEquals("[Gadget]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.SPARKLER, 0, 0)));
        assertEquals("[Gadget]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.FIRECRACKER, 0, 0)));
        assertEquals("[Gadget]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.CAFFEINE, 0, 0)));
        assertEquals("[Armor]", MallOverlayRenderer.formatInventoryMetaLine(new Item(Item.Kind.APRON, 0, 0)));
        assertFalse(MallOverlayRenderer.formatInventoryMetaLine(sword).contains("Common"));
    }

    @Test
    public void npcClaimActionHasNoLegacyAsciiCursorPrefix() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertFalse(Localization.t("npc.claim_action", "テスト").startsWith(">"));
        Localization.setLanguage(Localization.Language.ENGLISH);
        assertFalse(Localization.t("npc.claim_action", "Test").startsWith(">"));
    }

    @Test
    public void sharedMenuRowBaselinesStepConsistentlyByLineHeight() {
        float y0 = 600f;
        float lh = 34f;
        assertEquals(lh, MallOverlayRenderer.inventoryRowBaseline(y0, lh, 0)
                - MallOverlayRenderer.inventoryRowBaseline(y0, lh, 1), 0.001f);
        assertEquals(lh, MallOverlayRenderer.encyclopediaRowBaseline(y0, lh, 0)
                - MallOverlayRenderer.encyclopediaRowBaseline(y0, lh, 1), 0.001f);
        assertEquals(lh, MallOverlayRenderer.shopMenuRowBaseline(y0, lh, 0)
                - MallOverlayRenderer.shopMenuRowBaseline(y0, lh, 1), 0.001f);
        assertEquals(lh, MallOverlayRenderer.npcDepositRowBaseline(y0, lh, 0)
                - MallOverlayRenderer.npcDepositRowBaseline(y0, lh, 1), 0.001f);
        assertEquals(lh, MallOverlayRenderer.stairsConfirmRowBaseline(y0, lh, 0)
                - MallOverlayRenderer.stairsConfirmRowBaseline(y0, lh, 1), 0.001f);
        assertTrue(MallOverlayRenderer.MENU_TEXT_X_OFFSET > MallOverlayRenderer.MENU_PAD_X);
    }

    @Test
    public void encyclopediaHeaderTabsUseFixedPositionsWithoutBracketDecoration() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        String recJa = MallOverlayRenderer.encyclopediaTabLabel(0);
        String titleJa = MallOverlayRenderer.encyclopediaTabLabel(1);
        assertEquals("図鑑", recJa);
        assertEquals("称号", titleJa);
        assertFalse(recJa.contains("[") || recJa.contains("]"));
        assertFalse(titleJa.contains("[") || titleJa.contains("]"));

        Localization.setLanguage(Localization.Language.ENGLISH);
        String recEn = MallOverlayRenderer.encyclopediaTabLabel(0);
        String titleEn = MallOverlayRenderer.encyclopediaTabLabel(1);
        assertEquals("Records", recEn);
        assertEquals("Titles", titleEn);
        assertFalse(recEn.contains("[") || recEn.contains("]"));
        assertFalse(titleEn.contains("[") || titleEn.contains("]"));

        float panelX = 210f;
        float x0 = MallOverlayRenderer.encyclopediaTabX(panelX, 0);
        float x1 = MallOverlayRenderer.encyclopediaTabX(panelX, 1);
        assertEquals(panelX + MallOverlayRenderer.MENU_PAD_X, x0, 0.001f);
        assertEquals(x0 + MallOverlayRenderer.ENCYCLOPEDIA_TAB_W + MallOverlayRenderer.ENCYCLOPEDIA_TAB_GAP,
                x1, 0.001f);
        assertEquals(0, MallOverlayRenderer.encyclopediaTabAtX(panelX, x0 + 10f));
        assertEquals(1, MallOverlayRenderer.encyclopediaTabAtX(panelX, x1 + 10f));
        assertEquals(-1, MallOverlayRenderer.encyclopediaTabAtX(panelX, x0 - 1f));
        assertEquals(-1, MallOverlayRenderer.encyclopediaTabAtX(panelX,
                x0 + MallOverlayRenderer.ENCYCLOPEDIA_TAB_W + MallOverlayRenderer.ENCYCLOPEDIA_TAB_GAP * 0.5f));
        assertEquals(-1, MallOverlayRenderer.encyclopediaTabAtX(panelX,
                x1 + MallOverlayRenderer.ENCYCLOPEDIA_TAB_W + 10f));
    }

    @Test
    public void customShopRepairButtonFitsInHeaderWithoutOverlappingRows() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        String ja = Localization.t("custom.repair_button", Localization.formatCurrency(200));
        assertTrue(ja.contains("修理"));
        assertTrue(ja.contains("200"));

        Localization.setLanguage(Localization.Language.ENGLISH);
        String en = Localization.t("custom.repair_button", Localization.formatCurrency(200));
        assertTrue(en.contains("Repair"));
        assertTrue(en.contains("200"));

        float panelX = 250f;
        float panelTopY = 600f;
        float panelW = 780f;
        float bx = MallOverlayRenderer.customShopRepairButtonX(panelX, panelW);
        float by = MallOverlayRenderer.customShopRepairButtonY(panelTopY);
        // パネル右上に収まり、ヘッダ下段テキスト(y0-56f)や区切り線(y0-108f)・一覧1行目と重ならない
        assertTrue(bx > panelX + panelW * 0.5f);
        assertEquals(panelX + panelW - MallOverlayRenderer.MENU_PAD_X,
                bx + MallOverlayRenderer.CUSTOM_REPAIR_BTN_W, 0.001f);
        assertTrue(by > panelTopY - 56f);
        assertTrue(by > panelTopY - 108f);
        assertTrue(by > MallOverlayRenderer.npcDepositRowBaseline(panelTopY, 34f, 0));

        assertTrue(MallOverlayRenderer.isCustomShopRepairButtonHit(
                panelX, panelTopY, panelW, bx + 10f, by + 10f));
        assertTrue(MallOverlayRenderer.isCustomShopRepairButtonHit(
                panelX, panelTopY, panelW, bx, by));
        assertFalse(MallOverlayRenderer.isCustomShopRepairButtonHit(
                panelX, panelTopY, panelW, bx - 1f, by + 10f));
        assertFalse(MallOverlayRenderer.isCustomShopRepairButtonHit(
                panelX, panelTopY, panelW, bx + 10f, by - 1f));
        assertFalse(MallOverlayRenderer.isCustomShopRepairButtonHit(
                panelX, panelTopY, panelW, bx + MallOverlayRenderer.CUSTOM_REPAIR_BTN_W + 1f, by + 10f));
        assertFalse(MallOverlayRenderer.isCustomShopRepairButtonHit(
                panelX, panelTopY, panelW, bx + 10f, by + MallOverlayRenderer.CUSTOM_REPAIR_BTN_H + 1f));
    }

    @Test
    public void wheelScrollHelpersClampAndKeepSelectionWithinVisibleWindow() {
        assertEquals(1, MallScreen.wheelScrollDirection(1.0f));
        assertEquals(1, MallScreen.wheelScrollDirection(0.25f));
        assertEquals(-1, MallScreen.wheelScrollDirection(-1.0f));
        assertEquals(0, MallScreen.wheelScrollDirection(0.0f));

        assertEquals(0, MallScreen.clampScrollIndex(0, -1, 24));
        assertEquals(1, MallScreen.clampScrollIndex(0, 1, 24));
        assertEquals(23, MallScreen.clampScrollIndex(23, 1, 24));
        assertEquals(22, MallScreen.clampScrollIndex(23, -1, 24));
        assertEquals(0, MallScreen.clampScrollIndex(5, 1, 0));

        // 持ち物24件をホイールで端から端まで移動しても、選択行は常に表示ウィンドウ内に保たれる
        int size = 24;
        int cursor = 0;
        for (int step = 0; step < 30; step++) {
            cursor = MallScreen.clampScrollIndex(cursor, 1, size);
            int start = MallOverlayRenderer.npcDepositWindowStart(cursor, size);
            assertTrue(cursor >= start);
            assertTrue(cursor < start + MallOverlayRenderer.NPC_DEPOSIT_MAX_ROWS);
        }
        assertEquals(size - 1, cursor);
    }

    @Test
    public void equippedHeaderLineShowsEffectsAndPreservesComboOnTruncation() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("武器: -", MallOverlayRenderer.formatEquippedHeaderLine("武器", null, 800f, null));

        Item sword = new Item(Item.Kind.UMBRELLA, 0, 0);
        sword.enhanceLevel = 3;
        sword.effects.add(ItemEffect.crit(10));
        sword.comboEffect = ComboEffect.fromCustomization(sword, new Item(Item.Kind.DRINK, 0, 0));
        sword.comboBonusPercent = 10;
        String full = MallOverlayRenderer.formatEquippedHeaderLine("武器", sword, 9999f, null);
        assertTrue(full.contains(sword.kind.label()));
        assertTrue(full.contains("+3"));
        assertTrue(full.contains(sword.formatEffectsSummary()));
        String comboTag = "[" + sword.comboEffect.labelWithRate(sword.comboBonusPercent) + "]";
        assertTrue("Combo effect must be shown: " + full, full.contains(comboTag));

        // 狭い幅でも組み合わせ効果タグが切り捨てで消えないこと（Issue #237 条件1）
        MallOverlayRenderer.TextWidthMeasurer fixedWidth = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String s) {
                return s.length() * 10f;
            }
        };
        float narrowMaxW = (comboTag.length() + 10) * 10f;
        String narrowed = MallOverlayRenderer.formatEquippedHeaderLine("武器", sword, narrowMaxW, fixedWidth);
        assertTrue("Combo tag must survive truncation: " + narrowed, narrowed.contains(comboTag));
        assertTrue("Truncated width must not exceed maxW", fixedWidth.measure(narrowed) <= narrowMaxW + 0.001f);
    }

    @Test
    public void inventoryMax24RowsFitViewportWithFixedHeaderAndValidTapBounds() {
        float lineH = 34f;
        int itemRows = MallOverlayRenderer.inventoryItemRows(MallScreen.MAX_INVENTORY);
        assertEquals(12, itemRows);
        assertEquals(2, MallOverlayRenderer.inventoryColumns(MallScreen.MAX_INVENTORY));

        float panelH = MallOverlayRenderer.inventoryPanelHeight(itemRows, lineH);
        assertEquals(622f, panelH, 0.001f);

        // VIEW_H=720 の中央配置（cy=360）で上下ともに画面内に収まること
        float cy = MallScreen.VIEW_H / 2f;
        float topLimit = cy + MallScreen.VIEW_H / 2f - 58f;
        float y0 = Math.min(cy + panelH / 2f - 14f, topLimit);
        float panelBottom = y0 - panelH;
        assertTrue("Panel top must stay below tab bar limit", y0 <= topLimit + 0.001f);
        assertTrue("Panel bottom must stay inside viewport", panelBottom >= 0f);

        float topDividerY = y0 - MallOverlayRenderer.INVENTORY_TOP_DIVIDER_OFFSET;
        float descDividerY = MallOverlayRenderer.inventoryRowBaseline(y0, lineH, itemRows) + 8f;
        // タイトル行（y0 - 24f）が上区切り線より上に収まり、下部詳細が効果サブセクション用に確保されること（Issue #523）
        assertTrue("Title line must sit above top divider", (y0 - 24f) > topDividerY);
        assertTrue("Bottom description area must hold header + 3 effect rows + footer",
                MallOverlayRenderer.INVENTORY_DESC_H >= 148f);

        // 最大24枠すべてのタップ判定矩形が上区切り線〜下区切り線に収まり、行同士が重ならないこと
        float prevBottom = topDividerY + 100f;
        for (int row = 0; row < itemRows; row++) {
            float baseline = MallOverlayRenderer.inventoryRowBaseline(y0, lineH, row);
            float ry = baseline - 23f;
            float rTop = ry + lineH;
            assertTrue("Row " + row + " top must be below header divider", rTop <= topDividerY + 0.001f);
            assertTrue("Row " + row + " bottom must be above desc divider", ry >= descDividerY - 0.001f);
            assertTrue("Row " + row + " must not overlap previous row", rTop <= prevBottom + 0.001f);
            prevBottom = ry;
        }
    }

    @Test
    public void helpSectionCyclingWrapsAcrossAllFiveSections() {
        assertEquals(MallOverlayRenderer.HELP_SECTION_FIRE_TV,
                MallOverlayRenderer.cycleHelpSection(MallOverlayRenderer.HELP_SECTION_GAMEPAD, 1));
        assertEquals(MallOverlayRenderer.HELP_SECTION_FLOOR,
                MallOverlayRenderer.cycleHelpSection(MallOverlayRenderer.HELP_SECTION_GAMEPAD, -1));
        assertEquals(MallOverlayRenderer.HELP_SECTION_GAMEPAD,
                MallOverlayRenderer.cycleHelpSection(MallOverlayRenderer.HELP_SECTION_FLOOR, 1));
        assertEquals(MallOverlayRenderer.HELP_SECTION_FIRE_TV,
                MallOverlayRenderer.cycleHelpSection(-1, 1));
    }

    @Test
    public void helpSectionsFitViewportWithoutScrollInBothLanguagesAndLayouts() {
        Localization.Language prev = Localization.getLanguage();
        try {
            float cy = MallScreen.VIEW_H / 2f;
            for (boolean withTabs : new boolean[] {false, true}) {
                float[] panel = MallOverlayRenderer.computeHelpPanelGeometry(
                        MallScreen.VIEW_W / 2f, cy, withTabs, new float[4]);
                float y0 = panel[1];
                float panelH = panel[3];
                float panelBottom = y0 - panelH;
                assertTrue("Help panel top must stay below viewport/tab limit",
                        y0 <= MallScreen.VIEW_H - (withTabs ? 58f : 0f) + 0.001f);
                assertTrue("Help panel bottom must stay inside viewport", panelBottom >= 0f);
                float footerDividerY = y0 - panelH + MallOverlayRenderer.HELP_FOOTER_DIVIDER_OFFSET;

                for (Localization.Language lang : Localization.Language.values()) {
                    Localization.setLanguage(lang);
                    for (GamepadSettings.Layout layout : GamepadSettings.Layout.values()) {
                        for (int sec = 0; sec < MallOverlayRenderer.HELP_SECTION_COUNT; sec++) {
                            String tab = MallOverlayRenderer.helpSectionTabLabel(sec);
                            String head = MallOverlayRenderer.helpSectionHeading(sec, layout);
                            String[] rows = MallOverlayRenderer.helpSectionRows(sec, layout);
                            assertTrue("Tab label non-empty", tab != null && !tab.isEmpty());
                            assertTrue("Heading non-empty", head != null && !head.isEmpty());
                            assertTrue("Rows non-empty", rows.length > 0);
                            float lastRowY = y0 - MallOverlayRenderer.HELP_BODY_TOP_OFFSET
                                    - (rows.length - 1) * MallOverlayRenderer.HELP_LINE_H;
                            assertTrue("Section " + sec + " (" + lang + ") must fit above footer divider",
                                    lastRowY - 16f > footerDividerY);
                            for (String row : rows) {
                                assertTrue("Row non-empty", row != null && !row.isEmpty());
                                assertTrue("Debug menu music note removed",
                                        !row.contains("デバッグメニュー") && !row.contains("debug menu"));
                                assertTrue("Debug state overlay O removed",
                                        !row.contains("ゲーム状態：O") && !row.contains("Game state overlay"));
                                assertTrue("Uses gadget terminology instead of staff/杖",
                                        !row.contains("杖") && !row.contains("staff"));
                            }
                        }
                    }
                }
            }

            // Nintendo vs Xbox でゲームパッド節のボタン位置表記が切り替わること（#240 連動）
            Localization.setLanguage(Localization.Language.JAPANESE);
            String ninHead = MallOverlayRenderer.helpSectionHeading(
                    MallOverlayRenderer.HELP_SECTION_GAMEPAD, GamepadSettings.Layout.NINTENDO);
            String xboxHead = MallOverlayRenderer.helpSectionHeading(
                    MallOverlayRenderer.HELP_SECTION_GAMEPAD, GamepadSettings.Layout.XBOX);
            assertTrue(ninHead.contains("Nintendo"));
            assertTrue(xboxHead.contains("Xbox"));
            String[] ninRows = MallOverlayRenderer.helpSectionRows(
                    MallOverlayRenderer.HELP_SECTION_GAMEPAD, GamepadSettings.Layout.NINTENDO);
            String[] xboxRows = MallOverlayRenderer.helpSectionRows(
                    MallOverlayRenderer.HELP_SECTION_GAMEPAD, GamepadSettings.Layout.XBOX);
            assertTrue("Nintendo confirm/attack is A(右): " + ninRows[1], ninRows[1].contains("A(右)"));
            assertTrue("Xbox confirm/attack is A(下): " + xboxRows[1], xboxRows[1].contains("A(下)"));
            assertTrue("Nintendo menu is X(上): " + ninRows[8], ninRows[8].contains("X(上)"));
            assertTrue("Xbox menu is X(左): " + xboxRows[8], xboxRows[8].contains("X(左)"));
            assertTrue("Gamepad help uses Quick Action terminology: " + ninRows[5], ninRows[5].contains("クイックアクション"));
            assertTrue("Gamepad help assigns R1 to diagonal assist: " + ninRows[0], ninRows[0].contains("R1"));
            assertTrue("Gamepad help assigns L1 to Quick Action Item: " + ninRows[5],
                    ninRows[5].contains("L1") && ninRows[5].contains("消耗品"));
            assertTrue("Gamepad help assigns L1 to Quick Action DP Skill: " + ninRows[7], ninRows[7].contains("L1"));
            assertTrue("Gamepad help assigns START to Help and SELECT to Minimap: " + ninRows[8],
                    ninRows[8].contains("START") && ninRows[8].contains("SELECT"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void helpSectionBarHitTestSelectsExactSectionAndRejectsOutside() {
        float[] panel = MallOverlayRenderer.computeHelpPanelGeometry(
                MallScreen.VIEW_W / 2f, MallScreen.VIEW_H / 2f, true, new float[4]);
        float[] bar = MallOverlayRenderer.computeHelpSectionBarGeometry(
                panel[0], panel[1], panel[2], new float[4]);
        float tabW = bar[2] / MallOverlayRenderer.HELP_SECTION_COUNT;
        float midY = bar[1] + bar[3] / 2f;
        for (int i = 0; i < MallOverlayRenderer.HELP_SECTION_COUNT; i++) {
            float midX = bar[0] + (i + 0.5f) * tabW;
            assertEquals(i, MallOverlayRenderer.hitTestHelpSectionBar(
                    midX, midY, panel[0], panel[1], panel[2]));
        }
        assertEquals(-1, MallOverlayRenderer.hitTestHelpSectionBar(
                bar[0] - 5f, midY, panel[0], panel[1], panel[2]));
        assertEquals(-1, MallOverlayRenderer.hitTestHelpSectionBar(
                bar[0] + 10f, bar[1] - 5f, panel[0], panel[1], panel[2]));
    }

    @Test
    public void logTabLeftRightScrollsPageInsteadOfTabSwitchAndOmitsSelectMinimapHint() {
        assertEquals(-1, MallScreen.logScrollDeltaForKey(Input.Keys.UP));
        assertEquals(-1, MallScreen.logScrollDeltaForKey(Input.Keys.W));
        assertEquals(1, MallScreen.logScrollDeltaForKey(Input.Keys.DOWN));
        assertEquals(1, MallScreen.logScrollDeltaForKey(Input.Keys.S));
        assertEquals(-MallScreen.LOG_PAGE_SCROLL_STEP, MallScreen.logScrollDeltaForKey(Input.Keys.LEFT));
        assertEquals(-MallScreen.LOG_PAGE_SCROLL_STEP, MallScreen.logScrollDeltaForKey(Input.Keys.A));
        assertEquals(-MallScreen.LOG_PAGE_SCROLL_STEP, MallScreen.logScrollDeltaForKey(Input.Keys.PAGE_UP));
        assertEquals(MallScreen.LOG_PAGE_SCROLL_STEP, MallScreen.logScrollDeltaForKey(Input.Keys.RIGHT));
        assertEquals(MallScreen.LOG_PAGE_SCROLL_STEP, MallScreen.logScrollDeltaForKey(Input.Keys.D));
        assertEquals(MallScreen.LOG_PAGE_SCROLL_STEP, MallScreen.logScrollDeltaForKey(Input.Keys.PAGE_DOWN));
        assertEquals(0, MallScreen.logScrollDeltaForKey(Input.Keys.BUTTON_L1));

        Localization.Language prev = Localization.getLanguage();
        try {
            for (Localization.Language lang : Localization.Language.values()) {
                Localization.setLanguage(lang);
                String logHint = Localization.t("log.hint");
                String tabHint = Localization.t("menu.tab_hint");
                assertTrue("log.hint must not mention Select/Minimap: " + logHint,
                        !logHint.contains("Select") && !logHint.contains("ミニマップ") && !logHint.contains("Minimap"));
                assertTrue("menu.tab_hint must not mention Select/Minimap: " + tabHint,
                        !tabHint.contains("Select") && !tabHint.contains("ミニマップ") && !tabHint.contains("Minimap"));
                assertTrue("log.hint must not claim Left/Right switches tabs: " + logHint,
                        !logHint.contains("L1・R1・左右") && !logHint.contains("Left,Right: Tab"));
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void encyclopediaPageTurnAndScrollTriangleHelpers() {
        int recRows = MallOverlayRenderer.encyclopediaVisibleRowsForTab(0);
        int titleRows = MallOverlayRenderer.encyclopediaVisibleRowsForTab(1);
        assertEquals(13, recRows);
        assertEquals(11, titleRows);

        // 図鑑タブ（13行ページ送り・端クランプ・空リスト）
        assertEquals(0, MallScreen.computeEncyclopediaPageCursor(0, 1, 0, recRows));
        assertEquals(13, MallScreen.computeEncyclopediaPageCursor(0, 1, 30, recRows));
        assertEquals(26, MallScreen.computeEncyclopediaPageCursor(13, 1, 30, recRows));
        assertEquals(29, MallScreen.computeEncyclopediaPageCursor(26, 1, 30, recRows));
        assertEquals(16, MallScreen.computeEncyclopediaPageCursor(29, -1, 30, recRows));
        assertEquals(0, MallScreen.computeEncyclopediaPageCursor(5, -1, 30, recRows));

        // 称号タブ（11行ページ送り・端クランプ）
        assertEquals(11, MallScreen.computeEncyclopediaPageCursor(0, 1, 20, titleRows));
        assertEquals(19, MallScreen.computeEncyclopediaPageCursor(11, 1, 20, titleRows));
        assertEquals(8, MallScreen.computeEncyclopediaPageCursor(19, -1, 20, titleRows));

        // スクロール方向三角形の表示判定（上端・中央・下端・非スクロール）
        assertFalse(MallOverlayRenderer.canScrollUp(0));
        assertTrue(MallOverlayRenderer.canScrollDown(0, 13, 30));
        assertTrue(MallOverlayRenderer.canScrollUp(5));
        assertTrue(MallOverlayRenderer.canScrollDown(5, 13, 30));
        assertTrue(MallOverlayRenderer.canScrollUp(17));
        assertFalse(MallOverlayRenderer.canScrollDown(17, 13, 30));
        assertFalse(MallOverlayRenderer.canScrollUp(0));
        assertFalse(MallOverlayRenderer.canScrollDown(0, 13, 10));

        // 操作説明（日英ともページ送り・L1/R1タブ切替を明示）
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String jaHint = Localization.t("enc.hint");
            assertTrue("ja enc.hint should mention page turn: " + jaHint, jaHint.contains("ページ送り"));
            assertTrue("ja enc.hint should mention L1/R1: " + jaHint, jaHint.contains("[L1]/[R1]"));
            Localization.setLanguage(Localization.Language.ENGLISH);
            String enHint = Localization.t("enc.hint");
            assertTrue("en enc.hint should mention Page: " + enHint, enHint.contains("Page"));
            assertTrue("en enc.hint should mention L1/R1: " + enHint, enHint.contains("[L1]/[R1]"));
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
