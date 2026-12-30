package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

    @Test
    public void additiveBreakdownSumsMatchRoundedTotalsAcrossDopamineAndAttackUp() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            float[] dpValues = {0f, 80f, 100f, 120f, 150f, 200f};
            int[] levels = {1, 4, 12, 25, 40};
            for (int lv : levels) {
                for (float dp : dpValues) {
                    Item wpnPlain = new Item(Item.Kind.FRYING_PAN, 0, 0);
                    wpnPlain.effects.clear();
                    wpnPlain.enhanceLevel = 1;
                    Item wpnAtkUp = new Item(Item.Kind.FRYING_PAN, 0, 0);
                    wpnAtkUp.effects.clear();
                    wpnAtkUp.effects.add(ItemEffect.attackUp(50));
                    Item arm = new Item(Item.Kind.APRON, 0, 0);
                    arm.enhanceLevel = 2;

                    Item[] weapons = {null, wpnPlain, wpnAtkUp};
                    for (Item w : weapons) {
                        GameRules.StatusBreakdown bd = GameRules.computeStatusBreakdown(
                                6, 1, lv, w, arm, dp, null, null);
                        int atkSum = bd.attackBody + bd.attackWeapon
                                + bd.attackUpDelta + bd.attackDpDelta + bd.attackBuffDelta;
                        int defSum = bd.defenseBody + bd.defenseArmor
                                + bd.defenseDpDelta + bd.defenseBuffDelta;
                        assertEquals("ATK sum mismatch lv=" + lv + " dp=" + dp,
                                bd.attackTotalRounded, atkSum);
                        assertEquals("DEF sum mismatch lv=" + lv + " dp=" + dp,
                                bd.defenseTotalRounded, defSum);
                        assertEquals(Math.round(bd.attackAfterDopamine), bd.attackTotalRounded);
                        assertEquals(Math.round(bd.defenseAfterDopamine), bd.defenseTotalRounded);
                    }
                }
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void breakdownOmitsZeroDeltasShowsSignedDpAndSupportsFutureBuff() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            List<String> atkLines = new ArrayList<String>();
            List<String> defLines = new ArrayList<String>();

            // DP 100%: DP効果 0 行・攻撃力強化 0 行・バフ/デバフ 0 行を省略
            GameRules.StatusBreakdown bdPlain = GameRules.computeStatusBreakdown(
                    6, 2, 1, null, null, 100f, null, null);
            MallHudRenderer.formatAttackBreakdownLines(bdPlain, atkLines);
            MallHudRenderer.formatDefenseBreakdownLines(bdPlain, defLines);
            assertEquals(2, atkLines.size());
            assertEquals("身体能力 6", atkLines.get(0));
            assertEquals("武器 0", atkLines.get(1));
            assertEquals(2, defLines.size());
            assertEquals("身体能力 2", defLines.get(0));
            assertEquals("防具 0", defLines.get(1));

            // DP 200%: 攻撃の DP効果は正符号、防御の DP効果は負符号
            Item arm = new Item(Item.Kind.APRON, 0, 0);
            GameRules.StatusBreakdown bdHighDp = GameRules.computeStatusBreakdown(
                    6, 4, 1, null, arm, 200f, null, null);
            MallHudRenderer.formatAttackBreakdownLines(bdHighDp, atkLines);
            MallHudRenderer.formatDefenseBreakdownLines(bdHighDp, defLines);
            assertTrue(atkLines.get(2).startsWith("DP効果 +"));
            assertTrue(defLines.get(2).startsWith("DP効果 -"));
            assertEquals(bdHighDp.defenseTotalRounded,
                    bdHighDp.defenseBody + bdHighDp.defenseArmor + bdHighDp.defenseDpDelta);

            // 将来のバフ/デバフ拡張行（非ゼロ時のみ出力）
            GameRules.StatusBreakdown bdBuff = new GameRules.StatusBreakdown(
                    6, 0, 0, 0, 6, 0, 6f,
                    4, 0, 0, 0, 4, 0, 8f, 3f,
                    false, 8.0, false, false, "8", "3",
                    0, 0, 2, 8, 0, -1, 3);
            MallHudRenderer.formatAttackBreakdownLines(bdBuff, atkLines);
            MallHudRenderer.formatDefenseBreakdownLines(bdBuff, defLines);
            assertTrue(atkLines.contains("バフ +2"));
            assertTrue(defLines.contains("デバフ -1"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void attackUpBreakdownShowsPercentAndZeroDelta() {
        Localization.Language prev = Localization.getLanguage();
        try {
            List<String> atkLines = new ArrayList<String>();

            // 序盤で丸め差分が 0 でも上昇率があれば行を表示（日本語・英語）
            Item lowWpn = new Item(Item.Kind.FRYING_PAN, 0, 0);
            lowWpn.effects.clear();
            lowWpn.effects.add(ItemEffect.attackUp(0)); // +10%
            int baseAtkForZeroDelta = 4 - lowWpn.effectiveAttackBonus();
            GameRules.StatusBreakdown bdZero = GameRules.computeStatusBreakdown(
                    baseAtkForZeroDelta, 2, 1, lowWpn, null, 100f, null, null);
            assertEquals(10, bdZero.attackUpPercent);
            assertEquals(0, bdZero.attackUpDelta);

            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.formatAttackBreakdownLines(bdZero, atkLines);
            assertTrue("Expected zero-delta % line, got: " + atkLines,
                    atkLines.contains("攻撃力強化 +10%"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            MallHudRenderer.formatAttackBreakdownLines(bdZero, atkLines);
            assertTrue("Expected zero-delta % line in EN, got: " + atkLines,
                    atkLines.contains("ATK Up +10%"));

            // 差分が非ゼロの場合は差分と%を併記し、加算内訳の合計整合を保つ
            GameRules.StatusBreakdown bdPos = GameRules.computeStatusBreakdown(
                    20, 2, 1, lowWpn, null, 100f, null, null);
            assertTrue(bdPos.attackUpDelta > 0);
            assertEquals(bdPos.attackTotalRounded,
                    bdPos.attackBody + bdPos.attackWeapon + bdPos.attackUpDelta
                            + bdPos.attackDpDelta + bdPos.attackBuffDelta);

            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.formatAttackBreakdownLines(bdPos, atkLines);
            assertTrue("Expected delta+% line, got: " + atkLines,
                    atkLines.contains("攻撃力強化 +" + bdPos.attackUpDelta + " (+10%)"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            MallHudRenderer.formatAttackBreakdownLines(bdPos, atkLines);
            assertTrue("Expected delta+% line in EN, got: " + atkLines,
                    atkLines.contains("ATK Up +" + bdPos.attackUpDelta + " (+10%)"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void equipEffectLinesExcludeAttackUpAndCapWithOverflow() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Item wpn = new Item(Item.Kind.FRYING_PAN, 0, 0);
            wpn.effects.clear();
            wpn.effects.add(ItemEffect.attackUp(50));
            wpn.effects.add(ItemEffect.doubleAttack());
            wpn.effects.add(ItemEffect.crit(3));
            wpn.effects.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));

            List<String> lines = new ArrayList<String>();
            MallHudRenderer.formatEquipEffectLines(wpn, MallHudRenderer.MAX_HUD_WEAPON_EFFECT_LINES, lines);
            assertEquals(MallHudRenderer.MAX_HUD_WEAPON_EFFECT_LINES, lines.size());
            assertFalse("ATTACK_UP must not appear in probabilistic effect list",
                    lines.get(0).contains("攻撃力アップ"));
            assertEquals("他2件", lines.get(1));

            // 武器効果上限・上限なし時
            List<String> allLines = new ArrayList<String>();
            MallHudRenderer.formatEquipEffectLines(wpn, 5, allLines);
            assertEquals(3, allLines.size());
            assertTrue(allLines.get(0).contains("2回攻撃"));
            assertTrue(allLines.get(1).contains("クリティカル"));
            assertTrue(allLines.get(2).contains("特効"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void doubleAttackRetainsMultiplierDisplayUntilIssue521() {
        Item dbl = new Item(Item.Kind.FRYING_PAN, 0, 0);
        dbl.effects.clear();
        dbl.effects.add(ItemEffect.doubleAttack());

        GameRules.StatusBreakdown bdDbl = GameRules.computeStatusBreakdown(
                6, 1, 1, dbl, null, 100f, null, null);
        assertTrue("Double-attack display should retain ×2 until #521: " + bdDbl.finalAttackDisplay,
                bdDbl.finalAttackDisplay.endsWith("×2"));
        assertEquals(bdDbl.attackTotalRounded,
                bdDbl.attackBody + bdDbl.attackWeapon + bdDbl.attackUpDelta
                        + bdDbl.attackDpDelta + bdDbl.attackBuffDelta);

        Item plain = new Item(Item.Kind.FRYING_PAN, 0, 0);
        plain.effects.clear();
        GameRules.StatusBreakdown bdPlain = GameRules.computeStatusBreakdown(
                6, 1, 1, plain, null, 100f, null, null);
        assertEquals(String.valueOf(bdPlain.attackTotalRounded), bdPlain.finalAttackDisplay);
    }

    @Test
    public void breakdownLeftHudWorstCaseFitsInsideViewport() {
        // 状態異常2段 + 攻撃内訳4行(身体/武器/強化/DP) + 防御内訳3行(身体/防具/DP)
        // + 武器効果2行 + 防具効果2行 + 装備名折り返しあり
        float worst = MallHudRenderer.computeLeftHudVerticalHeight(
                2, 4, 3,
                MallHudRenderer.MAX_HUD_WEAPON_EFFECT_LINES,
                MallHudRenderer.MAX_HUD_ARMOR_EFFECT_LINES,
                true, true);
        float maxAllowed = MallScreen.VIEW_H - 24f - 16f; // topY-lineH 開始＋下部余白
        assertTrue("Worst-case breakdown HUD height (" + worst + ") must fit in VIEW_H (" + maxAllowed + ")",
                worst <= maxAllowed);
    }
}
