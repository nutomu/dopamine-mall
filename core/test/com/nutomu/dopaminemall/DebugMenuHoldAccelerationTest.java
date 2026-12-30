package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #772（デバッグメニューの数値入力を左右キー長押し＋加速増減にする）の検証テスト。
 */
public class DebugMenuHoldAccelerationTest {

    private static final class DebugHoldTestScreen extends MallScreen {
        DebugHoldTestScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
            this.floorNumber = 1;
            loadFloorWithSeed(20261231L);
            this.enemies.clear();
            this.floor.gimmicks.clear();
        }
    }

    @Test
    public void numericRowsAndNonNumericRowsIdentified() {
        assertTrue("Floor(0) は数値行", MallScreen.isDebugNumericRow(0));
        assertFalse("Give item(1) は非数値行", MallScreen.isDebugNumericRow(1));
        assertTrue("HP(2) は数値行", MallScreen.isDebugNumericRow(2));
        assertTrue("ATK(3) は数値行", MallScreen.isDebugNumericRow(3));
        assertTrue("DEF(4) は数値行", MallScreen.isDebugNumericRow(4));
        assertTrue("Level(5) は数値行", MallScreen.isDebugNumericRow(5));
        assertFalse("Reset(6) は非数値行", MallScreen.isDebugNumericRow(6));
        assertFalse("Sprite viewer(7) は非数値行", MallScreen.isDebugNumericRow(7));
        assertFalse("Story viewer(8) は非数値行", MallScreen.isDebugNumericRow(8));
        assertFalse("Encyclopedia(9) は非数値行", MallScreen.isDebugNumericRow(9));
        assertFalse("Music(10) は非数値行", MallScreen.isDebugNumericRow(10));
        assertFalse("Giant part markers(11) は非数値行", MallScreen.isDebugNumericRow(11));
        assertFalse("Close(12) は非数値行", MallScreen.isDebugNumericRow(12));
    }

    @Test
    public void stepAcceleratesAndCapsByRowAndRange() {
        // Floor (row 0, range 98): 1 -> 2 -> 5 -> 10
        assertEquals(1, MallScreen.debugHoldStepFor(0, 0.0f, 98));
        assertEquals(2, MallScreen.debugHoldStepFor(0, 0.7f, 98));
        assertEquals(5, MallScreen.debugHoldStepFor(0, 1.5f, 98));
        assertEquals(10, MallScreen.debugHoldStepFor(0, 2.5f, 98));

        // Level (row 5, range 98): 最大ステップを 5 に抑える
        assertEquals(1, MallScreen.debugHoldStepFor(5, 0.0f, 98));
        assertEquals(2, MallScreen.debugHoldStepFor(5, 0.7f, 98));
        assertEquals(5, MallScreen.debugHoldStepFor(5, 1.5f, 98));
        assertEquals(5, MallScreen.debugHoldStepFor(5, 3.0f, 98));

        // 小さい範囲 (<=20): 最大 2
        assertEquals(2, MallScreen.debugHoldStepFor(2, 3.0f, 20));
        // 中くらいの範囲 (<=60): 最大 5
        assertEquals(5, MallScreen.debugHoldStepFor(2, 3.0f, 50));
    }

    @Test
    public void singleTapMovesByOneWithoutPrematureRepeat() {
        DebugHoldTestScreen screen = new DebugHoldTestScreen();
        screen.openDebugMenu();
        assertEquals(0, screen.debugMenuIndex);
        assertEquals(1, screen.debugFloorValue);

        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        assertEquals("押下直後は +1", 2, screen.debugFloorValue);

        // 初回ディレイ未満の経過ではリピートしない
        screen.updateDebugMenuHold(0.10f);
        screen.updateDebugMenuHold(0.10f);
        assertEquals("初回ディレイ未満は増えない", 2, screen.debugFloorValue);
        assertFalse(screen.debugHoldRepeating);

        screen.keyUp(Input.Keys.RIGHT);
        screen.updateDebugMenuHold(0.50f);
        assertEquals("キーを離せば増えない", 2, screen.debugFloorValue);
    }

    @Test
    public void floorReachesMaxFromMinWithinFewSecondsOnHold() {
        DebugHoldTestScreen screen = new DebugHoldTestScreen();
        screen.openDebugMenu();
        assertEquals(1, screen.debugFloorValue);

        // RIGHT (DPAD_RIGHT と同一キーコード) 長押しで 1 -> 99 へ
        assertTrue(screen.keyDown(Input.Keys.DPAD_RIGHT));
        assertEquals(2, screen.debugFloorValue);

        float dt = 1f / 60f;
        float elapsed = 0f;
        int maxStepObserved = 0;
        int prev = screen.debugFloorValue;
        while (elapsed < 4.0f && screen.debugFloorValue < DebugActions.MAX_FLOOR) {
            screen.updateDebugMenuHold(dt);
            elapsed += dt;
            int diff = screen.debugFloorValue - prev;
            if (diff > maxStepObserved) {
                maxStepObserved = diff;
            }
            prev = screen.debugFloorValue;
        }
        assertEquals("MAX_FLOOR に到達すること", DebugActions.MAX_FLOOR, screen.debugFloorValue);
        assertTrue("数秒以内（4秒未満）に到達すること: elapsed=" + elapsed, elapsed < 4.0f);
        assertTrue("加速して2以上のステップが発生すること: maxStep=" + maxStepObserved, maxStepObserved >= 5);

        // 上限クランプ後も音が増えず、値も超えない
        int sfxAtMax = screen.debugHoldSfxPlayedCount;
        assertTrue("効果音は全リピート回数より間引かれること", sfxAtMax < screen.debugHoldRepeatTicks);
        for (int i = 0; i < 30; i++) {
            screen.updateDebugMenuHold(dt);
        }
        assertEquals(DebugActions.MAX_FLOOR, screen.debugFloorValue);
        assertEquals("上限クランプ時は効果音を鳴らさないこと", sfxAtMax, screen.debugHoldSfxPlayedCount);
        screen.keyUp(Input.Keys.DPAD_RIGHT);
    }

    @Test
    public void adKeysAndLeftDirectionDecreaseAndClampAtMin() {
        DebugHoldTestScreen screen = new DebugHoldTestScreen();
        screen.openDebugMenu();
        screen.debugFloorValue = 25;

        assertTrue(screen.keyDown(Input.Keys.A));
        assertEquals(24, screen.debugFloorValue);

        float dt = 1f / 60f;
        for (int i = 0; i < 180; i++) {
            screen.updateDebugMenuHold(dt);
        }
        assertEquals("Aキー長押しで下限クランプまで減少すること",
                DebugActions.MIN_FLOOR, screen.debugFloorValue);
        screen.keyUp(Input.Keys.A);
    }

    @Test
    public void levelRowCapsMaxStepAtFive() {
        DebugHoldTestScreen screen = new DebugHoldTestScreen();
        screen.openDebugMenu();
        screen.debugMenuIndex = 5; // Level
        screen.debugLevelValue = 1;

        assertTrue(screen.keyDown(Input.Keys.D));
        assertEquals(2, screen.debugLevelValue);

        float dt = 1f / 60f;
        int maxStepObserved = 0;
        int prev = screen.debugLevelValue;
        for (int i = 0; i < 260; i++) {
            screen.updateDebugMenuHold(dt);
            int diff = screen.debugLevelValue - prev;
            if (diff > maxStepObserved) {
                maxStepObserved = diff;
            }
            prev = screen.debugLevelValue;
        }
        assertEquals("MAX_LEVEL に到達すること", MallScreen.MAX_LEVEL, screen.debugLevelValue);
        assertTrue("Level 行の最大ステップは 5 以下に抑えられること: maxStep=" + maxStepObserved,
                maxStepObserved <= 5);
        screen.keyUp(Input.Keys.D);
    }

    @Test
    public void nonNumericRowsDoNotRepeatOnHold() {
        DebugHoldTestScreen screen = new DebugHoldTestScreen();
        screen.openDebugMenu();
        screen.debugMenuIndex = 1; // Give item (非数値行)
        int initialItem = screen.debugItemIndex;

        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        int afterTap = screen.debugItemIndex;
        assertEquals((initialItem + 1) % Item.Kind.values().length, afterTap);

        for (int i = 0; i < 120; i++) {
            screen.updateDebugMenuHold(1f / 60f);
        }
        assertEquals("非数値行は長押ししてもリピートしないこと", afterTap, screen.debugItemIndex);
        assertFalse(screen.debugHoldRepeating);
        screen.keyUp(Input.Keys.RIGHT);
    }

    @Test
    public void resetsAccelerationOnReleaseRowChangeCloseAndPause() {
        DebugHoldTestScreen screen = new DebugHoldTestScreen();
        screen.openDebugMenu();
        screen.debugFloorValue = 1;

        // 1. 加速状態まで進める
        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        for (int i = 0; i < 120; i++) {
            screen.updateDebugMenuHold(1f / 60f);
        }
        assertTrue(screen.debugHoldRepeating);
        assertTrue(screen.debugHoldRepeatElapsed > 1.0f);

        // 2. 下キーで行移動すると加速状態がリセットされる
        assertTrue(screen.keyDown(Input.Keys.DOWN));
        assertFalse("行移動でリピートがリセットされること", screen.debugHoldRepeating);
        assertEquals(0, screen.debugHoldDir);
        assertEquals(0f, screen.debugHoldRepeatElapsed, 0.0001f);
        screen.keyUp(Input.Keys.DOWN);
        screen.keyUp(Input.Keys.RIGHT);

        // 3. ATK 行で再度加速してからメニューを閉じるとリセットされる
        screen.debugMenuIndex = 3;
        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        for (int i = 0; i < 60; i++) {
            screen.updateDebugMenuHold(1f / 60f);
        }
        assertTrue(screen.debugHoldRepeating);
        assertTrue(screen.keyDown(Input.Keys.ESCAPE));
        assertFalse(screen.debugMenu);
        assertFalse("メニュー閉鎖でリセットされること", screen.debugHoldRepeating);
        assertEquals(0, screen.debugHoldDir);
        screen.keyUp(Input.Keys.RIGHT);
        screen.keyUp(Input.Keys.ESCAPE);

        // 4. pause() でもクリアされる
        screen.openDebugMenu();
        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        for (int i = 0; i < 60; i++) {
            screen.updateDebugMenuHold(1f / 60f);
        }
        assertTrue(screen.debugHoldRepeating);
        screen.pause();
        assertFalse("pause() でデバッグ長押し状態もクリアされること", screen.debugHoldRepeating);
        assertFalse(screen.hasAnyPauseClearableInputState());
    }

    @Test
    public void opposingHorizontalKeysCancelAndResetHold() {
        DebugHoldTestScreen screen = new DebugHoldTestScreen();
        screen.openDebugMenu();
        screen.debugFloorValue = 10;

        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        assertTrue(screen.keyDown(Input.Keys.LEFT));
        int afterBoth = screen.debugFloorValue;

        for (int i = 0; i < 60; i++) {
            screen.updateDebugMenuHold(1f / 60f);
        }
        assertEquals("左右同時押し時は相殺されリピートしないこと", afterBoth, screen.debugFloorValue);
        assertFalse(screen.debugHoldRepeating);
    }
}
