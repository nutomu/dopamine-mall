package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.After;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #511（現在の強さの内訳表示・B案）の純粋計算および条件付き効果分離の検証テスト。
 */
public class StatusBreakdownTest {

    @After
    public void tearDown() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void breakdownMatchesHudFormattingAndCalculationOrder() {
        Item wpn = new Item(Item.Kind.FRYING_PAN, 0, 0);
        wpn.enhanceLevel = 1; // +10%
        wpn.effects.add(ItemEffect.doubleAttack());
        Item arm = new Item(Item.Kind.APRON, 0, 0);
        arm.enhanceLevel = 1; // +10%

        // Lv4 -> atk+1, def+0, DP 120% -> +10% / -10%
        GameRules.StatusBreakdown bd = GameRules.computeStatusBreakdown(
                6, 1, 4, wpn, arm, 120f, null, null);

        int expectedAtkSub = 6 + GameRules.levelAttackBonus(4) + wpn.effectiveAttackBonus();
        int expectedDefSub = 1 + GameRules.levelDefenseBonus(4) + arm.effectiveDefenseBonus();
        float expectedAtkEff = GameRules.playerAttackEffective(6, 4, wpn, 120f, null);
        float expectedDefEff = GameRules.playerDefenseEffective(1, 4, arm, 120f, null);

        assertEquals(6, bd.baseAttack);
        assertEquals(1, bd.levelAttackBonus);
        assertEquals(wpn.effectiveAttackBonus(), bd.weaponAttackBonus);
        assertEquals(10, bd.weaponEnhancePercent);
        assertEquals(expectedAtkSub, bd.attackSubtotal);
        assertEquals(10, bd.dopamineBoostPercent);
        assertEquals(expectedAtkEff, bd.attackAfterDopamine, 0.0001f);
        assertTrue(bd.doubleAttack);
        assertEquals(WeaponCombat.perHitAttack(expectedAtkEff, wpn), bd.perHitAttack, 0.0001);
        assertEquals(MallHudRenderer.formatAttackDisplay(expectedAtkEff, wpn), bd.finalAttackDisplay);

        assertEquals(1, bd.baseDefense);
        assertEquals(0, bd.levelDefenseBonus);
        assertEquals(arm.effectiveDefenseBonus(), bd.armorDefenseBonus);
        assertEquals(10, bd.armorEnhancePercent);
        assertEquals(expectedDefSub, bd.defenseSubtotal);
        assertEquals(expectedDefEff, bd.defenseAfterDopamine, 0.0001f);
        assertEquals(String.valueOf(Math.round(expectedDefEff)), bd.finalDefenseDisplay);
        assertFalse(bd.debugAttackOverridden);
        assertFalse(bd.debugDefenseOverridden);
    }

    @Test
    public void formatDecimalOneMatchesHudRoundingRules() {
        assertEquals("5", GameRules.formatDecimalOne(5.0));
        assertEquals("5", GameRules.formatDecimalOne(5.04));
        assertEquals("7.5", GameRules.formatDecimalOne(7.5));
        assertEquals("8.9", GameRules.formatDecimalOne(8.91));
        assertEquals("0", GameRules.formatDecimalOne(-0.01));
    }

    @Test
    public void breakdownFlagsDebugOverrideWithoutCrashing() {
        GameRules.StatusBreakdown bd = GameRules.computeStatusBreakdown(
                6, 1, 1, null, null, 200f, 99, 42);
        assertTrue(bd.debugAttackOverridden);
        assertTrue(bd.debugDefenseOverridden);
        assertEquals("99", bd.finalAttackDisplay);
        assertEquals("42", bd.finalDefenseDisplay);
        assertEquals(30, bd.dopamineBoostPercent);
    }

    @Test
    public void conditionalEffectsAreSeparatedFromBaseCalculation() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        List<String> empty = MallOverlayRenderer.formatStatusBreakdownConditionalLines(null, null);
        assertEquals(1, empty.size());
        assertEquals("なし", empty.get(0));

        Item wpn = new Item(Item.Kind.FRYING_PAN, 0, 0);
        wpn.effects.clear();
        wpn.effects.add(ItemEffect.doubleAttack());
        wpn.effects.add(ItemEffect.crit(3));
        wpn.effects.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));
        Item mat = new Item(Item.Kind.APRON, 0, 0);
        wpn.comboEffect = ComboEffect.fromCustomization(wpn, mat);
        wpn.comboBonusPercent = 7;

        List<String> lines = MallOverlayRenderer.formatStatusBreakdownConditionalLines(wpn, null);
        // 2回攻撃は計算行側にあるため、条件付き欄には入らない
        assertEquals(3, lines.size());
        assertTrue(lines.get(0).contains("クリティカル"));
        assertTrue(lines.get(1).contains("特効"));
        assertTrue(lines.get(2).contains(wpn.comboEffect.label()));
    }

    @Test
    public void inventoryStatusKeyAcceptsBumpersTriggersAndWebSyntheticKeys() {
        assertTrue(MallScreen.isInventoryStatusKey(Input.Keys.BUTTON_R2));
        assertTrue(MallScreen.isInventoryStatusKey(Input.Keys.BUTTON_L2));
        assertTrue(MallScreen.isInventoryStatusKey(Input.Keys.BUTTON_R1));
        assertTrue(MallScreen.isInventoryStatusKey(Input.Keys.BUTTON_L1));
        assertTrue(MallScreen.isInventoryStatusKey(Input.Keys.R));
        // Web版ゲームパッド合成キー（html/webapp/index.html: L1->y, R1->u）
        assertTrue(MallScreen.isInventoryStatusKey(Input.Keys.Y));
        assertTrue(MallScreen.isInventoryStatusKey(Input.Keys.U));
        // ゲームパッドYボタン（並べ替え: BUTTON_Y / H）は誤反応させない
        assertFalse(MallScreen.isInventoryStatusKey(Input.Keys.BUTTON_Y));
        assertFalse(MallScreen.isInventoryStatusKey(Input.Keys.H));
        assertTrue(MallScreen.isInventorySortKey(Input.Keys.BUTTON_Y));
        assertTrue(MallScreen.isInventorySortKey(Input.Keys.H));
    }
}
