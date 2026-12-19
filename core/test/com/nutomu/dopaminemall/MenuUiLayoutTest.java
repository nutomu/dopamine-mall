package com.nutomu.dopaminemall;

import org.junit.After;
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
        assertTrue(equippedRow.contains(sword.kind.label()));
        assertTrue(equippedRow.contains("+2"));
        assertTrue(equippedRow.contains("装備中"));
        assertFalse(equippedRow.contains(String.valueOf(sword.kind.symbol)));
        assertFalse(equippedRow.startsWith("> "));
        assertFalse(equippedRow.contains(" - "));

        Item potion = new Item(Item.Kind.DRINK, 0, 0);
        potion.count = 3;
        String stackRow = MallOverlayRenderer.formatInventoryRowLabel(potion, false);
        assertTrue(stackRow.contains("x3"));
        assertFalse(stackRow.contains(String.valueOf(potion.kind.symbol)));
        assertFalse(stackRow.contains("装備中"));
    }

    @Test
    public void inventoryDetailMovesEffectAndRarityToBottomArea() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item sword = new Item(Item.Kind.UMBRELLA, 0, 0);
        sword.enhanceLevel = -2;
        String row = MallOverlayRenderer.formatInventoryRowLabel(sword, false);
        String effect = MallOverlayRenderer.formatInventoryEffectLine(sword);
        String meta = MallOverlayRenderer.formatInventoryMetaLine(sword);
        assertTrue(row.contains("-2"));
        assertTrue(effect.contains("攻撃"));
        assertTrue(effect.contains("-20%"));
        assertTrue(meta.contains("R" + sword.kind.rarity));
        assertTrue(meta.contains(sword.kind.rarityLabel()));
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
}
