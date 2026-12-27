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
    public void androidDoesNotSwapButtonsRegardlessOfLayout() {
        int[] faceButtons = {
                Input.Keys.BUTTON_A, Input.Keys.BUTTON_B,
                Input.Keys.BUTTON_X, Input.Keys.BUTTON_Y
        };
        for (int key : faceButtons) {
            assertEquals(key, GamepadSettings.remapAndroidGamepadKey(key, GamepadSettings.Layout.XBOX, true));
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
        assertEquals(7, MallOverlayRenderer.START_MENU_TAB_COUNT);
        assertEquals(6, MallOverlayRenderer.TAB_SETTINGS);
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

    @Test
    public void settingsToggleAcceptsLeftRightOnlyAndRejectsABConfirm() {
        assertTrue(MallScreen.isSettingsToggleKey(Input.Keys.LEFT));
        assertTrue(MallScreen.isSettingsToggleKey(Input.Keys.RIGHT));
        assertTrue(MallScreen.isSettingsToggleKey(Input.Keys.A));
        assertTrue(MallScreen.isSettingsToggleKey(Input.Keys.D));

        assertFalse(MallScreen.isSettingsToggleKey(Input.Keys.BUTTON_A));
        assertFalse(MallScreen.isSettingsToggleKey(Input.Keys.BUTTON_B));
        assertFalse(MallScreen.isSettingsToggleKey(Input.Keys.M));
        assertFalse(MallScreen.isSettingsToggleKey(Input.Keys.N));
        assertFalse(MallScreen.isSettingsToggleKey(Input.Keys.ENTER));
        assertFalse(MallScreen.isSettingsToggleKey(Input.Keys.DPAD_CENTER));
        assertFalse(MallScreen.isSettingsToggleKey(Input.Keys.SPACE));
    }

    @Test
    public void settingsCloseAcceptsBAndMenuCloseKeysNotAOrStart() {
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.BUTTON_B));
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.N));
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.ESCAPE));
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.BACK));
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.BUTTON_X));
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.J));
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.MENU));
        assertTrue(MallScreen.isSettingsCloseKey(Input.Keys.I));

        assertFalse(MallScreen.isSettingsCloseKey(Input.Keys.BUTTON_START));
        assertFalse(MallScreen.isSettingsCloseKey(Input.Keys.BUTTON_A));
        assertFalse(MallScreen.isSettingsCloseKey(Input.Keys.M));
        assertFalse(MallScreen.isSettingsCloseKey(Input.Keys.LEFT));
        assertFalse(MallScreen.isSettingsCloseKey(Input.Keys.RIGHT));
    }

    @Test
    public void gameplayInputIsBlockedForAllStartMenuTabsIncludingSettings() {
        assertFalse(MallScreen.isGameplayInputBlocked(
                false, false, false, false, false, false, false, false,
                false, false, false, false, false));
        // 持ち物 / ログ / 図鑑 / ヘルプ / 設定 の全5タブでゲーム操作が遮断される
        assertTrue(MallScreen.isGameplayInputBlocked(
                false, false, false, true, false, false, false, false,
                false, false, false, false, false));
        assertTrue(MallScreen.isGameplayInputBlocked(
                false, false, false, false, true, false, false, false,
                false, false, false, false, false));
        assertTrue(MallScreen.isGameplayInputBlocked(
                false, false, false, false, false, false, false, false,
                false, false, false, true, false));
        assertTrue(MallScreen.isGameplayInputBlocked(
                false, false, false, false, false, false, true, false,
                false, false, false, false, false));
        assertTrue(MallScreen.isGameplayInputBlocked(
                false, false, false, false, false, false, false, true,
                false, false, false, false, false));
    }

    @Test
    public void twoDirectionPressComposesDiagonalAndCardinalWithoutR1Lock() {
        // Issue #245 / #314: 上＋右の2方向同時押しは斜め、1方向はその方向（R1斜め固定は廃止）。
        org.junit.Assert.assertArrayEquals(new int[]{1, -1},
                MallScreen.composeHeldDirection(1, -1));
        org.junit.Assert.assertArrayEquals(new int[]{-1, 1},
                MallScreen.composeHeldDirection(-1, 1));
        org.junit.Assert.assertArrayEquals(new int[]{0, -1},
                MallScreen.composeHeldDirection(0, -1));
        org.junit.Assert.assertArrayEquals(new int[]{1, 0},
                MallScreen.composeHeldDirection(1, 0));
        // 相殺・無入力は null。
        org.junit.Assert.assertNull(MallScreen.composeHeldDirection(0, 0));
        // R1斜め移動アシスト（diagonalOnly=true）は単方向を無視し、斜めのみ許可（Issue #330）
        org.junit.Assert.assertArrayEquals(new int[]{1, -1},
                MallScreen.composeHeldDirection(1, -1, true));
        org.junit.Assert.assertArrayEquals(new int[]{-1, 1},
                MallScreen.composeHeldDirection(-1, 1, true));
        org.junit.Assert.assertNull(MallScreen.composeHeldDirection(0, -1, true));
        org.junit.Assert.assertNull(MallScreen.composeHeldDirection(1, 0, true));
        org.junit.Assert.assertNull(MallScreen.composeHeldDirection(0, 0, true));
    }

    @Test
    public void composeHeldDirectionReusesProvidedBufferWithoutAllocation() {
        int[] out = new int[]{9, 9};
        int[] res = MallScreen.composeHeldDirection(2, -3, false, out);
        org.junit.Assert.assertSame(out, res);
        org.junit.Assert.assertArrayEquals(new int[]{1, -1}, out);

        // 無入力・diagonalOnly 単方向では null を返し、バッファを変更しない。
        org.junit.Assert.assertNull(MallScreen.composeHeldDirection(0, 0, false, out));
        org.junit.Assert.assertArrayEquals(new int[]{1, -1}, out);
        org.junit.Assert.assertNull(MallScreen.composeHeldDirection(1, 0, true, out));
        org.junit.Assert.assertArrayEquals(new int[]{1, -1}, out);
    }

    @Test
    public void gamepadWaitComboRequiresSimultaneousAAndBInEitherOrder() {
        // Android/Desktop パッド（BUTTON_A + BUTTON_B）
        assertTrue(MallScreen.isGamepadWaitCombo(Input.Keys.BUTTON_A, true, true));
        assertTrue(MallScreen.isGamepadWaitCombo(Input.Keys.BUTTON_B, true, true));
        // Web 版合成キー（M=A, N=B）
        assertTrue(MallScreen.isGamepadWaitCombo(Input.Keys.M, true, true));
        assertTrue(MallScreen.isGamepadWaitCombo(Input.Keys.N, true, true));

        // 単独押しでは発動しない
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.BUTTON_A, true, false));
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.BUTTON_B, false, true));
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.M, true, false));
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.N, false, true));

        // A/B 以外のキー（攻撃・方向・決定キー等）は両方押下中でも誤発動しない
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.BUTTON_X, true, true));
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.UP, true, true));
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.ENTER, true, true));
        assertFalse(MallScreen.isGamepadWaitCombo(Input.Keys.DPAD_CENTER, true, true));
    }

    @Test
    public void holdWaitSlowsNearEnemiesAndStopsWhenAdjacent() {
        // 隣接したら繰り返し停止（押しっぱなしで殴られ続けない）
        assertTrue(MallScreen.holdWaitInterval(1) < 0f);
        assertTrue(MallScreen.holdWaitInterval(0) < 0f);
        // 近いほどゆっくり、遠ければ高速
        assertTrue(MallScreen.holdWaitInterval(2) > MallScreen.holdWaitInterval(3));
        assertTrue(MallScreen.holdWaitInterval(3) > MallScreen.holdWaitInterval(4));
        assertEquals(MallScreen.holdWaitInterval(4),
                MallScreen.holdWaitInterval(Integer.MAX_VALUE), 0.0001f);
    }
}
