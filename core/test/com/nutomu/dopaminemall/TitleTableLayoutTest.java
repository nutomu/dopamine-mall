package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * 称号一覧テーブルの固定幅列レイアウト・装備列バッジ・ゲーム中／タイトル画面での
 * 解放条件出し分けを検証するテスト（Issue #446）。
 */
public class TitleTableLayoutTest {

    @Test
    public void titleTableColumnsAreFixedNonOverlappingAndFitPanel() {
        float x0 = 100f;
        float panelW = 1040f;
        float right = x0 + panelW - MallOverlayRenderer.MENU_PAD_X;

        // タイトル画面（inDungeon = false）: 4列（装備 / 称号名 / 効果 / 解放条件）
        float[] titleCols = MallOverlayRenderer.computeTitleTableColumns(x0, panelW, false);
        assertEquals(8, titleCols.length);
        assertTrue("equipW > 0", titleCols[1] > 0f);
        assertTrue("nameX after equip", titleCols[2] >= titleCols[0] + titleCols[1]);
        assertTrue("effectX after name", titleCols[4] >= titleCols[2] + titleCols[3]);
        assertTrue("condX after effect", titleCols[6] >= titleCols[4] + titleCols[5]);
        assertTrue("cond column fits inside panel", titleCols[6] + titleCols[7] <= right + 0.01f);
        assertTrue("condW > 0 on title screen", titleCols[7] > 0f);

        // ゲーム中（inDungeon = true）: 3列（装備 / 称号名 / 効果、解放条件列なし）
        float[] dungeonCols = MallOverlayRenderer.computeTitleTableColumns(x0, panelW, true);
        assertEquals("equipX fixed across modes", titleCols[0], dungeonCols[0], 0.01f);
        assertEquals("equipW fixed across modes", titleCols[1], dungeonCols[1], 0.01f);
        assertEquals("nameX fixed across modes", titleCols[2], dungeonCols[2], 0.01f);
        assertTrue("effectX after name in dungeon", dungeonCols[4] >= dungeonCols[2] + dungeonCols[3]);
        assertTrue("effect column fits inside panel", dungeonCols[4] + dungeonCols[5] <= right + 0.01f);
        assertEquals("condX hidden in dungeon", 0f, dungeonCols[6], 0.01f);
        assertEquals("condW hidden in dungeon", 0f, dungeonCols[7], 0.01f);
        assertTrue("nameW wider in dungeon without cond column", dungeonCols[3] > titleCols[3]);
        assertTrue("effectW wider in dungeon without cond column", dungeonCols[5] > titleCols[5]);
    }

    @Test
    public void formatTitleTableCellsSeparatesEquipBadgeAndHidesConditionInDungeon() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Encyclopedia.Title t = Encyclopedia.Title.LOWER_FLOOR_10F;

            // タイトル画面・装備中
            String[] titleEquipped = MallOverlayRenderer.formatTitleTableCells(t, true, false);
            assertEquals(4, titleEquipped.length);
            assertEquals("[E]", titleEquipped[0]);
            assertEquals(t.label(), titleEquipped[1]);
            assertFalse("Name column must not embed equipped tag",
                    titleEquipped[1].contains("装備中"));
            assertEquals(t.buffLabel(), titleEquipped[2]);
            assertEquals(t.conditionLabel(), titleEquipped[3]);

            // タイトル画面・未装備
            String[] titleUnequipped = MallOverlayRenderer.formatTitleTableCells(t, false, false);
            assertEquals(4, titleUnequipped.length);
            assertEquals("", titleUnequipped[0]);
            assertEquals(t.label(), titleUnequipped[1]);

            // ゲーム中・装備中（解放条件列なし）
            String[] dungeonEquipped = MallOverlayRenderer.formatTitleTableCells(t, true, true);
            assertEquals(3, dungeonEquipped.length);
            assertEquals("[E]", dungeonEquipped[0]);
            assertEquals(t.label(), dungeonEquipped[1]);
            assertEquals(t.buffLabel(), dungeonEquipped[2]);

            // 日英とも E / [E] に統一し、列幅もコンパクトであること（Issue #711）
            assertEquals("E", Localization.t("enc.title_col_equip"));
            assertEquals("[E]", Localization.t("enc.title_badge_equipped"));
            Localization.setLanguage(Localization.Language.ENGLISH);
            assertEquals("E", Localization.t("enc.title_col_equip"));
            assertEquals("[E]", Localization.t("enc.title_badge_equipped"));
            assertTrue("Equip column should be compact for [E]",
                    MallOverlayRenderer.TITLE_EQUIP_COL_W <= 48f);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void buildTitleTabVisibleRowsHidesConditionsInDungeonAndShowsOnTitle() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Encyclopedia enc = new Encyclopedia();
            enc.titleStats().onFloorEntered(10, 100f);
            assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_FLOOR_10F));

            List<String> titleRows = MallOverlayRenderer.buildTitleTabVisibleRows(enc, false);
            List<String> dungeonRows = MallOverlayRenderer.buildTitleTabVisibleRows(enc, true);
            assertEquals(2, titleRows.size());
            assertEquals(2, dungeonRows.size());

            assertTrue("Title screen row should include condition",
                    titleRows.get(1).contains(Encyclopedia.Title.LOWER_FLOOR_10F.conditionLabel()));
            assertFalse("In-dungeon row must NOT include condition",
                    dungeonRows.get(1).contains(Encyclopedia.Title.LOWER_FLOOR_10F.conditionLabel()));
            assertTrue("In-dungeon row should include title name",
                    dungeonRows.get(1).contains(Encyclopedia.Title.LOWER_FLOOR_10F.label()));
            assertTrue("In-dungeon row should include buff effect",
                    dungeonRows.get(1).contains(Encyclopedia.Title.LOWER_FLOOR_10F.buffLabel()));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void titleTabRowBaselineOffsetsBelowHeaderRow() {
        float y0 = 600f;
        float lh = 34f;
        assertEquals(MallOverlayRenderer.encyclopediaRowBaseline(y0, lh, 0),
                MallOverlayRenderer.encyclopediaRowBaselineForTab(y0, lh, 0, 0), 0.001f);
        assertEquals(MallOverlayRenderer.encyclopediaRowBaseline(y0, lh, 0) - MallOverlayRenderer.TITLE_TABLE_HEADER_H,
                MallOverlayRenderer.encyclopediaRowBaselineForTab(y0, lh, 1, 0), 0.001f);
        assertEquals(lh,
                MallOverlayRenderer.encyclopediaRowBaselineForTab(y0, lh, 1, 0)
                        - MallOverlayRenderer.encyclopediaRowBaselineForTab(y0, lh, 1, 1), 0.001f);
    }

    @Test
    public void computeTitleTableColumnsReusesOutputBuffer() {
        float x0 = 100f;
        float panelW = 1040f;
        float[] buf = new float[8];

        float[] titleExpected = MallOverlayRenderer.computeTitleTableColumns(x0, panelW, false);
        float[] titleActual = MallOverlayRenderer.computeTitleTableColumns(x0, panelW, false, buf);
        assertSame(buf, titleActual);
        assertArrayEquals(titleExpected, titleActual, 0.001f);

        float[] dungeonExpected = MallOverlayRenderer.computeTitleTableColumns(x0, panelW, true);
        float[] dungeonActual = MallOverlayRenderer.computeTitleTableColumns(x0, panelW, true, buf);
        assertSame(buf, dungeonActual);
        assertArrayEquals(dungeonExpected, dungeonActual, 0.001f);
    }

    @Test
    public void formatTitleSummaryWithCountMatchesDefaultAndClamps() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Encyclopedia enc = new Encyclopedia();
            enc.titleStats().onFloorEntered(10, 100f);

            int unlocked = Math.max(0, enc.visibleTitles().size() - 1);
            assertEquals(enc.formatTitleSummary(), enc.formatTitleSummary(unlocked));

            int total = enc.totalUnlockableTitles();
            assertEquals(Localization.t("enc.title_summary", 0, total, total),
                    enc.formatTitleSummary(-3));
            assertEquals(Localization.t("enc.title_summary", total, total, 0),
                    enc.formatTitleSummary(total + 10));
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
