package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 飲食アニメーション（eat / drink）を次の移動・行動で即キャンセルする回帰テスト（Issue #669）。
 * {@code trap} はスコープ外として保持されることも確認する。
 */
public class ConsumeHeroActionCancelTest {

    @Test
    public void onlyEatAndDrinkAreConsumeActions() {
        assertTrue(MallScreen.isConsumeHeroAction("eat"));
        assertTrue(MallScreen.isConsumeHeroAction("drink"));
        assertFalse(MallScreen.isConsumeHeroAction("trap"));
        assertFalse(MallScreen.isConsumeHeroAction(""));
        assertFalse(MallScreen.isConsumeHeroAction(null));
    }

    @Test
    public void cancelConsumeHeroActionClearsEatAndDrinkButPreservesTrap() {
        MallScreen screen = new MallScreen(null);

        screen.startHeroAction("eat");
        assertEquals("eat", screen.currentHeroAction());
        assertTrue(screen.currentHeroActionTimer() > 0f);
        screen.cancelConsumeHeroAction();
        assertNull(screen.currentHeroAction());
        assertEquals(0f, screen.currentHeroActionTimer(), 0.0001f);

        screen.startHeroAction("drink");
        assertEquals("drink", screen.currentHeroAction());
        assertTrue(screen.currentHeroActionTimer() > 0f);
        screen.cancelConsumeHeroAction();
        assertNull(screen.currentHeroAction());
        assertEquals(0f, screen.currentHeroActionTimer(), 0.0001f);

        screen.startHeroAction("trap");
        float trapTimer = screen.currentHeroActionTimer();
        assertTrue(trapTimer > 0f);
        screen.cancelConsumeHeroAction();
        assertEquals("trap", screen.currentHeroAction());
        assertEquals(trapTimer, screen.currentHeroActionTimer(), 0.0001f);
    }
}
