package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Aボタン（決定／攻撃／話す）の優先順位判定の単体テスト（Issue #314, #327）。
 * 優先順位：メッセージ送り → 階段 → 正面の敵への攻撃 → 正面NPC → ショップ → 正面攻撃（カート／空振り）。
 */
public class ConfirmActionPriorityTest {

    @Test
    public void enemyOverlappingShopPrioritizesAttack() {
        assertEquals(
                MallScreen.ConfirmAction.ATTACK,
                MallScreen.resolveConfirmAction(false, false, true, false, true));
    }

    @Test
    public void enemyOverlappingNpcAndShopPrioritizesAttack() {
        assertEquals(
                MallScreen.ConfirmAction.ATTACK,
                MallScreen.resolveConfirmAction(false, false, true, true, true));
    }

    @Test
    public void messageAdvanceAndStairsTakePrecedenceOverAttack() {
        assertEquals(
                MallScreen.ConfirmAction.MESSAGE_ADVANCE,
                MallScreen.resolveConfirmAction(true, true, true, true, true));
        assertEquals(
                MallScreen.ConfirmAction.STAIRS,
                MallScreen.resolveConfirmAction(false, true, true, true, true));
    }

    @Test
    public void withoutEnemyInFrontNpcThenShopThenFallbackAttack() {
        assertEquals(
                MallScreen.ConfirmAction.NPC,
                MallScreen.resolveConfirmAction(false, false, false, true, true));
        assertEquals(
                MallScreen.ConfirmAction.SHOP,
                MallScreen.resolveConfirmAction(false, false, false, false, true));
        assertEquals(
                MallScreen.ConfirmAction.ATTACK,
                MallScreen.resolveConfirmAction(false, false, false, false, false));
    }
}
