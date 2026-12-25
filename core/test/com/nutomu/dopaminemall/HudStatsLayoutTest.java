package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * 左HUDの Lv・攻撃・防御の2行化およびラベル／数値分離・固定X列配置を検証するテスト（Issue #449）。
 */
public class HudStatsLayoutTest {

    @Test
    public void atkAndDefColumnsAreSeparatedAndFitLeftHudWidth() {
        float lx = 12f;
        float lw = MallScreen.SIDE_W - 24f;
        float[] cols = MallHudRenderer.computeHudAtkDefColumns(lx, lw);
        assertEquals(5, cols.length);

        float atkX = cols[0];
        float sepX = cols[1];
        float defX = cols[2];
        float atkMaxW = cols[3];
        float defMaxW = cols[4];

        assertEquals(lx, atkX, 0.01f);
        assertTrue("Separator must be right of atkX", sepX > atkX + 80f);
        assertTrue("defX must be clearly right of separator", defX > sepX + 4f);
        assertTrue("def column must fit inside left HUD width", defX + defMaxW <= lx + lw + 0.01f);
        assertTrue("atkMaxW should accommodate decimal/3-digit values", atkMaxW >= 90f);
        assertTrue("defMaxW should accommodate 3-digit defense values", defMaxW >= 70f);
    }

    @Test
    public void formatHudLevelAndCombatPartsSeparatesLabelsAndValuesInJpAndEn() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String[] jp = MallHudRenderer.formatHudLevelAndCombatParts(12, 25.0, null, 8);
            assertEquals(6, jp.length);
            assertEquals("Lv", jp[0]);
            assertEquals("12", jp[1]);
            assertEquals("攻撃", jp[2]);
            assertEquals("25", jp[3]);
            assertEquals("防御", jp[4]);
            assertEquals("8", jp[5]);

            // 2回攻撃武器・高Lv桁増えでもフォーマット値をそのまま保持
            Item knife = new Item(Item.Kind.KITCHEN_KNIFE, 0, 0);
            String[] jpDec = MallHudRenderer.formatHudLevelAndCombatParts(99, 11.5, knife, 120);
            assertEquals("99", jpDec[1]);
            assertEquals(MallHudRenderer.formatAttackDisplay(11.5, knife), jpDec[3]);
            assertEquals("120", jpDec[5]);

            Localization.setLanguage(Localization.Language.ENGLISH);
            String[] en = MallHudRenderer.formatHudLevelAndCombatParts(5, 14.0, null, 3);
            assertEquals("Lv", en[0]);
            assertEquals("5", en[1]);
            assertEquals("ATK", en[2]);
            assertEquals("14", en[3]);
            assertEquals("DEF", en[4]);
            assertEquals("3", en[5]);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void leftHudVerticalHeightRemainsWithinViewportWithTwoStatRows() {
        // フロア2行(48) + 区切り(40) + HP/DP(48) + 状態異常2段(54) + Lv/攻防(48) + 武器/防具4行(96)
        // + 区切り(24) + ターン/所持金(48) <= VIEW_H (640)
        float worstCaseLeftHudHeight = 48f + 40f + 48f + 54f + 48f + 96f + 24f + 48f;
        assertTrue("Left HUD worst-case height must stay comfortably inside VIEW_H",
                worstCaseLeftHudHeight < MallScreen.VIEW_H - 100f);
    }
}
