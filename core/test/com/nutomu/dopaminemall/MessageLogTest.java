package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #177（ログ履歴リングバッファ・自動最下端スクロール・Startメニュータブ循環）の単体テスト。
 */
public class MessageLogTest {

    @Test
    public void defaultCapacityIsFiftyAndClampsToHundred() {
        MessageLog def = new MessageLog();
        assertEquals(50, def.capacity());
        assertTrue(def.isEmpty());

        MessageLog capped = new MessageLog(250);
        assertEquals(MessageLog.MAX_CAPACITY, capped.capacity());

        MessageLog min = new MessageLog(0);
        assertEquals(1, min.capacity());
    }

    @Test
    public void ringBufferPreservesChronologicalOrderAndEvictsOldest() {
        MessageLog log = new MessageLog(50);
        for (int i = 1; i <= 65; i++) {
            log.add(i <= 30 ? 1 : 2, "msg-" + i, 0.9f, 0.8f, 0.7f);
        }
        assertEquals(50, log.size());
        assertFalse(log.isEmpty());
        // 最古は msg-16（index 0）、最新は msg-65（index 49）
        assertEquals("msg-16", log.get(0).text);
        assertEquals(1, log.get(0).floorNumber);
        assertEquals("msg-65", log.get(49).text);
        assertEquals(2, log.get(49).floorNumber);
        assertEquals(0.9f, log.get(49).r, 0.0001f);
        assertEquals(0.8f, log.get(49).g, 0.0001f);
        assertEquals(0.7f, log.get(49).b, 0.0001f);
    }

    @Test
    public void ignoresNullAndEmptyAndClearsCleanly() {
        MessageLog log = new MessageLog(5);
        log.add(1, null, 1f, 1f, 1f);
        log.add(1, "", 1f, 1f, 1f);
        assertEquals(0, log.size());

        log.add(3, "タイムセール開催！", 1f, 0.85f, 0.35f);
        assertEquals(1, log.size());
        assertEquals(3, log.get(0).floorNumber);

        log.clear();
        assertTrue(log.isEmpty());
        assertEquals(0, log.size());
    }

    @Test
    public void scrollHelpersAutoScrollToBottomAndClampBounds() {
        assertEquals(0, MessageLog.bottomScrollTop(0, 12));
        assertEquals(0, MessageLog.bottomScrollTop(8, 12));
        assertEquals(0, MessageLog.bottomScrollTop(12, 12));
        assertEquals(13, MessageLog.bottomScrollTop(25, 12));

        assertEquals(0, MessageLog.clampScrollTop(-5, 25, 12));
        assertEquals(7, MessageLog.clampScrollTop(7, 25, 12));
        assertEquals(13, MessageLog.clampScrollTop(99, 25, 12));
        assertEquals(0, MessageLog.clampScrollTop(3, 5, 12));
    }

    @Test
    public void startMenuTabCyclesInAgreedOrder() {
        assertEquals(7, MallOverlayRenderer.START_MENU_TAB_COUNT);
        assertEquals(MallOverlayRenderer.TAB_ITEMS, 0);
        assertEquals(MallOverlayRenderer.TAB_SKILLS, 1);
        assertEquals(MallOverlayRenderer.TAB_LOG, 2);
        assertEquals(MallOverlayRenderer.TAB_ENCYCLOPEDIA, 3);
        assertEquals(MallOverlayRenderer.TAB_TITLES, 4);
        assertEquals(MallOverlayRenderer.TAB_HELP, 5);
        assertEquals(MallOverlayRenderer.TAB_SETTINGS, 6);

        assertEquals(MallOverlayRenderer.TAB_SKILLS,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_ITEMS, 1));
        assertEquals(MallOverlayRenderer.TAB_LOG,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_SKILLS, 1));
        assertEquals(MallOverlayRenderer.TAB_ENCYCLOPEDIA,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_LOG, 1));
        assertEquals(MallOverlayRenderer.TAB_TITLES,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_ENCYCLOPEDIA, 1));
        assertEquals(MallOverlayRenderer.TAB_HELP,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_TITLES, 1));
        assertEquals(MallOverlayRenderer.TAB_SETTINGS,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_HELP, 1));
        assertEquals(MallOverlayRenderer.TAB_ITEMS,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_SETTINGS, 1));
        assertEquals(MallOverlayRenderer.TAB_SETTINGS,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_ITEMS, -1));
    }

    @Test
    public void startMenuCommonCloseKeyIncludesMenuAndStart() {
        assertTrue(MallScreen.isStartMenuCommonCloseKey(Input.Keys.MENU));
        assertTrue(MallScreen.isStartMenuCommonCloseKey(Input.Keys.BUTTON_X));
        assertTrue(MallScreen.isStartMenuCommonCloseKey(Input.Keys.J));
        assertTrue(MallScreen.isStartMenuCommonCloseKey(Input.Keys.BUTTON_B));
        assertTrue(MallScreen.isStartMenuCommonCloseKey(Input.Keys.ESCAPE));
        assertTrue(MallScreen.isStartMenuCommonCloseKey(Input.Keys.BACK));
        assertTrue(MallScreen.isStartMenuCommonCloseKey(Input.Keys.N));
        assertFalse(MallScreen.isStartMenuCommonCloseKey(Input.Keys.BUTTON_START));
        assertFalse(MallScreen.isStartMenuCommonCloseKey(Input.Keys.SPACE));
        assertFalse(MallScreen.isStartMenuCommonCloseKey(Input.Keys.BUTTON_SELECT));
        assertFalse(MallScreen.isStartMenuCommonCloseKey(Input.Keys.ENTER));
    }

    @Test
    public void minimapToggleKeyAndModeCycleAreConsistent() {
        assertTrue(MallScreen.isMinimapToggleKey(Input.Keys.BUTTON_SELECT));
        assertTrue(MallScreen.isMinimapToggleKey(Input.Keys.SPACE));
        assertFalse(MallScreen.isMinimapToggleKey(Input.Keys.MENU));
        assertFalse(MallScreen.isMinimapToggleKey(Input.Keys.BUTTON_START));

        assertEquals(1, MallScreen.nextMinimapMode(0));
        assertEquals(2, MallScreen.nextMinimapMode(1));
        assertEquals(0, MallScreen.nextMinimapMode(2));
    }
}
