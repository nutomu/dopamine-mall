package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Aボタン（決定／攻撃／話す／待機）の優先順位判定の単体テスト（Issue #314, #327, #332, #666）。
 * 優先順位：メッセージ送り → 階段 → 正面の敵への攻撃 → 正面NPC → 正面カートへの攻撃 → ショップ → 1ターン待機。
 */
public class ConfirmActionPriorityTest {

    @Test
    public void enemyOverlappingShopPrioritizesAttack() {
        assertEquals(
                MallScreen.ConfirmAction.ATTACK,
                MallScreen.resolveConfirmAction(false, false, true, false, true, false));
    }

    @Test
    public void cartOverlappingShopPrioritizesAttack() {
        assertEquals(
                MallScreen.ConfirmAction.ATTACK,
                MallScreen.resolveConfirmAction(false, false, false, false, true, true));
    }

    @Test
    public void enemyOverlappingNpcAndShopPrioritizesAttack() {
        assertEquals(
                MallScreen.ConfirmAction.ATTACK,
                MallScreen.resolveConfirmAction(false, false, true, true, true, true));
    }

    @Test
    public void messageAdvanceAndStairsTakePrecedenceOverAttack() {
        assertEquals(
                MallScreen.ConfirmAction.MESSAGE_ADVANCE,
                MallScreen.resolveConfirmAction(true, true, true, true, true, true));
        assertEquals(
                MallScreen.ConfirmAction.STAIRS,
                MallScreen.resolveConfirmAction(false, true, true, true, true, true));
    }

    @Test
    public void withoutEnemyInFrontNpcThenCartThenShopThenWait() {
        assertEquals(
                MallScreen.ConfirmAction.NPC,
                MallScreen.resolveConfirmAction(false, false, false, true, true, true));
        assertEquals(
                MallScreen.ConfirmAction.ATTACK,
                MallScreen.resolveConfirmAction(false, false, false, false, true, true));
        assertEquals(
                MallScreen.ConfirmAction.SHOP,
                MallScreen.resolveConfirmAction(false, false, false, false, true, false));
        assertEquals(
                MallScreen.ConfirmAction.WAIT,
                MallScreen.resolveConfirmAction(false, false, false, false, false, false));
    }

    @Test
    public void waitMessageAndHelpTextAreLocalized() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("待機した", Localization.t("msg.waited"));
            String gpWait = Localization.t("help.gp.wait", "A(右)", "B(下)");
            assertTrue(gpWait.contains("敵がいないときにAで1ターン待機"));
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
