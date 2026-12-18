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
}
