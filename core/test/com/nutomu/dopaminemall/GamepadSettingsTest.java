package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #240: 設定画面・ゲームパッドレイアウト切替（Nintendo既定／Xbox）の単体テスト。
 */
public class GamepadSettingsTest {

    @Test
    public void defaultLayoutIsNintendoAndPrefParsingIsSafe() {
        assertEquals(GamepadSettings.Layout.NINTENDO, GamepadSettings.Layout.fromPrefValue(null));
        assertEquals(GamepadSettings.Layout.NINTENDO, GamepadSettings.Layout.fromPrefValue(""));
        assertEquals(GamepadSettings.Layout.NINTENDO, GamepadSettings.Layout.fromPrefValue("unknown"));
        assertEquals(GamepadSettings.Layout.NINTENDO, GamepadSettings.Layout.fromPrefValue("nintendo"));
        assertEquals(GamepadSettings.Layout.XBOX, GamepadSettings.Layout.fromPrefValue("xbox"));
        assertEquals(GamepadSettings.Layout.XBOX, GamepadSettings.Layout.fromPrefValue(" XBOX "));

        assertEquals(GamepadSettings.Layout.XBOX, GamepadSettings.Layout.NINTENDO.toggle());
        assertEquals(GamepadSettings.Layout.NINTENDO, GamepadSettings.Layout.XBOX.toggle());
        assertEquals("nintendo", GamepadSettings.Layout.NINTENDO.prefValue());
        assertEquals("xbox", GamepadSettings.Layout.XBOX.prefValue());
    }

    @Test
    public void androidXboxSwapsABAndXYOnly() {
        assertEquals(Input.Keys.BUTTON_B,
                GamepadSettings.remapAndroidGamepadKey(Input.Keys.BUTTON_A, GamepadSettings.Layout.XBOX, true));
        assertEquals(Input.Keys.BUTTON_A,
                GamepadSettings.remapAndroidGamepadKey(Input.Keys.BUTTON_B, GamepadSettings.Layout.XBOX, true));
        assertEquals(Input.Keys.BUTTON_Y,
                GamepadSettings.remapAndroidGamepadKey(Input.Keys.BUTTON_X, GamepadSettings.Layout.XBOX, true));
        assertEquals(Input.Keys.BUTTON_X,
                GamepadSettings.remapAndroidGamepadKey(Input.Keys.BUTTON_Y, GamepadSettings.Layout.XBOX, true));
    }

    @Test
    public void androidNintendoAndNonAndroidDoNotSwapGamepadKeys() {
        int[] faceButtons = {
                Input.Keys.BUTTON_A, Input.Keys.BUTTON_B,
                Input.Keys.BUTTON_X, Input.Keys.BUTTON_Y
        };
        for (int key : faceButtons) {
            assertEquals(key, GamepadSettings.remapAndroidGamepadKey(key, GamepadSettings.Layout.NINTENDO, true));
            assertEquals(key, GamepadSettings.remapAndroidGamepadKey(key, GamepadSettings.Layout.XBOX, false));
            assertEquals(key, GamepadSettings.remapAndroidGamepadKey(key, GamepadSettings.Layout.NINTENDO, false));
        }
    }

    @Test
    public void keyboardAndFireTvKeysAreUnaffectedByLayout() {
        int[] unaffected = {
                Input.Keys.M, Input.Keys.N, Input.Keys.J, Input.Keys.H,
                Input.Keys.UP, Input.Keys.DOWN, Input.Keys.LEFT, Input.Keys.RIGHT,
                Input.Keys.DPAD_CENTER, Input.Keys.CENTER, Input.Keys.ENTER,
                Input.Keys.BACK, Input.Keys.MENU, Input.Keys.ESCAPE,
                Input.Keys.BUTTON_L1, Input.Keys.BUTTON_R1,
                Input.Keys.BUTTON_START, Input.Keys.BUTTON_SELECT,
                Input.Keys.MEDIA_REWIND, Input.Keys.MEDIA_FAST_FORWARD
        };
        for (int key : unaffected) {
            assertEquals(key, GamepadSettings.remapAndroidGamepadKey(key, GamepadSettings.Layout.XBOX, true));
            assertEquals(key, GamepadSettings.remapAndroidGamepadKey(key, GamepadSettings.Layout.NINTENDO, true));
        }
    }

    @Test
    public void startMenuTabsIncludeSettingsAndCycleAcrossFiveTabs() {
        assertEquals(5, MallOverlayRenderer.START_MENU_TAB_COUNT);
        assertEquals(4, MallOverlayRenderer.TAB_SETTINGS);
        assertEquals(MallOverlayRenderer.TAB_SETTINGS,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_HELP, 1));
        assertEquals(MallOverlayRenderer.TAB_ITEMS,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_SETTINGS, 1));
        assertEquals(MallOverlayRenderer.TAB_SETTINGS,
                MallOverlayRenderer.cycleStartMenuTab(MallOverlayRenderer.TAB_ITEMS, -1));
    }

    @Test
    public void storyManagerSkipReadDefaultsFalseAndToggles() {
        StoryManager sm = new StoryManager();
        assertFalse(sm.isSkipRead());
        sm.setSkipRead(true);
        assertTrue(sm.isSkipRead());
        sm.setSkipRead(false);
        assertFalse(sm.isSkipRead());
    }

    @Test
    public void gameStateSerializerIncludesGamepadLayout() {
        GameStateSerializer serializer = new GameStateSerializer();
        GameStateSerializer.Snapshot snap = new GameStateSerializer.Snapshot();
        snap.buildVersion = "test";
        snap.subScreen = "settings";
        snap.gamepadLayout = GamepadSettings.Layout.XBOX.prefValue();
        String json = serializer.serialize(snap);
        assertTrue(json.contains("\"gamepadLayout\":\"xbox\""));

        snap.gamepadLayout = null;
        String defaultJson = serializer.serialize(snap);
        assertTrue(defaultJson.contains("\"gamepadLayout\":\"nintendo\""));
    }
}
