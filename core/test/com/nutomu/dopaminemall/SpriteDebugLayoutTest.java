package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** スプライト確認画面の8方向3×3配置とアクション一覧の回帰テスト（Issue #722）。 */
public class SpriteDebugLayoutTest {

    @Test
    public void walkGridPlacesAllEightDirectionsAroundEmptyCenter() {
        assertArrayEquals(new int[] {0, -1}, MallDebugRenderer.walkGridOffset(0));  // S
        assertArrayEquals(new int[] {-1, -1}, MallDebugRenderer.walkGridOffset(1)); // SW
        assertArrayEquals(new int[] {-1, 0}, MallDebugRenderer.walkGridOffset(2));  // W
        assertArrayEquals(new int[] {-1, 1}, MallDebugRenderer.walkGridOffset(3));  // NW
        assertArrayEquals(new int[] {0, 1}, MallDebugRenderer.walkGridOffset(4));   // N
        assertArrayEquals(new int[] {1, 1}, MallDebugRenderer.walkGridOffset(5));   // NE
        assertArrayEquals(new int[] {1, 0}, MallDebugRenderer.walkGridOffset(6));   // E
        assertArrayEquals(new int[] {1, -1}, MallDebugRenderer.walkGridOffset(7));  // SE

        Set<String> cells = new HashSet<String>();
        for (int d = 0; d < 8; d++) {
            int[] offset = MallDebugRenderer.walkGridOffset(d);
            assertFalse("Center cell must remain empty", offset[0] == 0 && offset[1] == 0);
            assertTrue("Offset must be unique for dir " + d,
                    cells.add(offset[0] + "," + offset[1]));
        }
        assertEquals(8, cells.size());
    }

    @Test
    public void heroDebugActionsIncludeWalkDrinkEatAndTrap() {
        assertArrayEquals(new String[] {null, "drink", "eat", "trap"},
                MallScreen.HERO_DEBUG_ACTIONS);
    }

    @Test
    public void localizationContainsActionKeysAndRemovesObsoleteDebugKeys() {
        assertFalse("debug.walk".equals(Localization.t("debug.walk")));
        assertFalse("debug.action.drink".equals(Localization.t("debug.action.drink")));
        assertFalse("debug.action.eat".equals(Localization.t("debug.action.eat")));
        assertFalse("debug.action.trap".equals(Localization.t("debug.action.trap")));
        assertFalse("debug.hint_actions".equals(Localization.t("debug.hint_actions")));
        assertEquals("debug.scales", Localization.t("debug.scales"));
        assertEquals("debug.cell", Localization.t("debug.cell"));
        assertEquals("debug.idle", Localization.t("debug.idle"));
        assertEquals("debug.attack", Localization.t("debug.attack"));
    }
}
