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
    public void walkHeightsExceedGameTileAndKeepBossRatio() {
        float normal = MallScreen.debugWalkHeight(false);
        float boss = MallScreen.debugWalkHeight(true);
        assertEquals(108f, normal, 0.001f);
        assertEquals(148f, boss, 0.001f);
        assertTrue("Normal debug height must be >= game TILE", normal >= MallScreen.TILE);
        float ratio = boss / normal;
        assertTrue("Boss/normal ratio should stay near 1.4x (actual=" + ratio + ")",
                ratio >= 1.3f && ratio <= 1.5f);
    }

    @Test
    public void walkGridFitsWithinHeaderAndHintWithoutRowOverlap() {
        float headerBottom = MallDebugRenderer.DEBUG_HEADER_ACTION_Y_OFFSET - 24f;
        float hintTop = MallDebugRenderer.DEBUG_HINT_Y_OFFSET + 25f; // 保守的な余白
        float[] heights = {MallScreen.debugWalkHeight(false), MallScreen.debugWalkHeight(true)};
        for (float h : heights) {
            float topRowFeet = MallDebugRenderer.DEBUG_WALK_CENTER_FEET_Y_OFFSET
                    + MallDebugRenderer.DEBUG_WALK_ROW_SPACING;
            float midRowFeet = MallDebugRenderer.DEBUG_WALK_CENTER_FEET_Y_OFFSET;
            float botRowFeet = MallDebugRenderer.DEBUG_WALK_CENTER_FEET_Y_OFFSET
                    - MallDebugRenderer.DEBUG_WALK_ROW_SPACING;

            float maxTop = topRowFeet + h + MallDebugRenderer.DEBUG_WALK_BOUNCE_MAX;
            assertTrue("Top row exceeds header bottom: " + maxTop + " > " + headerBottom,
                    maxTop <= headerBottom);
            assertTrue("Bottom row feet below conservative hint top: " + botRowFeet + " < " + hintTop,
                    botRowFeet >= hintTop);
            assertTrue("Middle row overlaps top row for height " + h,
                    midRowFeet + h + MallDebugRenderer.DEBUG_WALK_BOUNCE_MAX <= topRowFeet);
            assertTrue("Bottom row overlaps middle row for height " + h,
                    botRowFeet + h + MallDebugRenderer.DEBUG_WALK_BOUNCE_MAX <= midRowFeet);
        }

        float normalActionTop = MallDebugRenderer.DEBUG_ACTION_FEET_Y_OFFSET
                + MallScreen.debugWalkHeight(false) * MallDebugRenderer.DEBUG_ACTION_SCALE;
        assertTrue("Action view exceeds header bottom: " + normalActionTop + " > " + headerBottom,
                normalActionTop <= headerBottom);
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
