package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #349（タイトル／ゲームオーバー画面でのデバッグストーリー閲覧描画と、
 * 死亡・リスタート時のストーリー状態・復帰フラグ・入力状態の確実なクリア）の検証テスト。
 */
public class StoryScreenTransitionTest {

    /** drawStoryOverlay の呼び出し回数を記録できるテスト用 MallScreen。 */
    private static final class StoryOverlaySpyScreen extends MallScreen {
        int storyOverlayDrawCount = 0;

        StoryOverlaySpyScreen() {
            super(null);
        }

        @Override
        void drawStoryOverlay(float delta) {
            storyOverlayDrawCount++;
        }
    }

    @Test
    public void titleGameOverAndSpriteDebugOverlaysAlwaysDrawStory() {
        StoryOverlaySpyScreen screen = new StoryOverlaySpyScreen();
        screen.startDebugStoryBrowse(0);
        assertTrue(screen.storyManager.isShowing());

        screen.titleScreen = true;
        screen.drawTitleOverlays(0.016f);
        assertEquals("タイトル画面でストーリーオーバーレイが描画されること", 1, screen.storyOverlayDrawCount);

        screen.titleScreen = false;
        screen.gameOver = true;
        screen.drawGameOverOverlays(0.016f);
        assertEquals("ゲームオーバー画面でストーリーオーバーレイが描画されること", 2, screen.storyOverlayDrawCount);

        screen.gameOver = false;
        screen.drawSpriteDebugOverlays(0.016f);
        assertEquals("スプライトデバッグ画面でもストーリーオーバーレイが描画されること", 3, screen.storyOverlayDrawCount);

        // 非表示中も退場フェード更新のため呼び出されること
        screen.storyManager.stopBrowse();
        assertFalse(screen.storyManager.isShowing());
        screen.drawTitleOverlays(0.016f);
        screen.drawGameOverOverlays(0.016f);
        screen.drawSpriteDebugOverlays(0.016f);
        assertEquals(6, screen.storyOverlayDrawCount);
    }

    @Test
    public void debugStoryBrowseOperatesAndReturnsToDebugMenuOnTitleAndGameOver() {
        // 1. タイトル画面からのデバッグストーリー閲覧
        MallScreen titleScreen = new MallScreen(null);
        titleScreen.titleScreen = true;
        titleScreen.gameOver = false;
        titleScreen.startDebugStoryBrowse(0);
        assertTrue(titleScreen.storyManager.isShowing());
        assertTrue(titleScreen.storyManager.isBrowsing());
        assertTrue(titleScreen.returnToDebugMenuAfterStoryBrowse);
        assertFalse(titleScreen.debugMenu);
        assertEquals(0, titleScreen.storyManager.browseIndex());

        // 右キーで次場面へジャンプ
        assertTrue(titleScreen.keyDown(Input.Keys.RIGHT));
        assertEquals(1, titleScreen.storyManager.browseIndex());

        // 画面タップで1行送り
        int beforeLine = titleScreen.storyManager.currentLineIndex();
        assertTrue(titleScreen.touchDown(100, 100, 0, 0));
        assertTrue(titleScreen.storyManager.isShowing());
        assertTrue(titleScreen.storyManager.currentLineIndex() != beforeLine
                || titleScreen.storyManager.browseIndex() != 1);

        // Escape で中断するとストーリーが閉じ、復帰フラグが落ちてデバッグメニューへ戻る
        assertTrue(titleScreen.keyDown(Input.Keys.ESCAPE));
        assertFalse(titleScreen.storyManager.isShowing());
        assertFalse(titleScreen.storyManager.isBrowsing());
        assertFalse(titleScreen.returnToDebugMenuAfterStoryBrowse);
        assertTrue(titleScreen.debugMenu);
        assertTrue("タイトル画面フラグ自体は維持されること", titleScreen.titleScreen);

        // 2. ゲームオーバー画面からのデバッグストーリー閲覧
        MallScreen goScreen = new MallScreen(null);
        goScreen.titleScreen = false;
        goScreen.gameOver = true;
        goScreen.startDebugStoryBrowse(0);
        assertTrue(goScreen.storyManager.isShowing());
        assertTrue(goScreen.storyManager.isBrowsing());
        assertTrue(goScreen.returnToDebugMenuAfterStoryBrowse);

        assertTrue(goScreen.keyDown(Input.Keys.RIGHT));
        assertEquals(1, goScreen.storyManager.browseIndex());

        assertTrue(goScreen.keyDown(Input.Keys.ESCAPE));
        assertFalse(goScreen.storyManager.isShowing());
        assertFalse(goScreen.storyManager.isBrowsing());
        assertFalse(goScreen.returnToDebugMenuAfterStoryBrowse);
        assertTrue(goScreen.debugMenu);
        assertTrue("ゲームオーバー状態自体は維持されること", goScreen.gameOver);
    }

    @Test
    public void triggerGameOverClearsStoryReturnFlagAndInputBuffers() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;

        // ボス撃破ストーリー表示中＋クイックアクション開＋先行入力あり＋復帰フラグ残存の状態で死亡
        assertTrue(screen.storyManager.triggerBossDefeated(Enemy.Kind.PART_TIMER));
        assertTrue(screen.storyManager.isShowing());
        assertTrue(screen.storyManager.isRead(StoryManager.Event.BOSS_PART_TIMER));
        screen.returnToDebugMenuAfterStoryBrowse = true;
        assertTrue(screen.quickActionSelector.open());
        assertTrue(screen.quickActionSelector.isOpen());
        screen.bufferedMoves.add(new int[]{1, 0});

        screen.triggerGameOver();

        assertTrue(screen.gameOver);
        assertFalse("死亡時にストーリー表示状態が閉じること", screen.storyManager.isShowing());
        assertFalse(screen.storyManager.isBrowsing());
        assertFalse("死亡時にデバッグ復帰フラグがクリアされること", screen.returnToDebugMenuAfterStoryBrowse);
        assertFalse("死亡時にクイックアクションがリセットされること", screen.quickActionSelector.isOpen());
        assertTrue("死亡時に先行移動バッファがクリアされること", screen.bufferedMoves.isEmpty());
        assertTrue("既存挙動どおり既読フラグ自体は維持されること",
                screen.storyManager.isRead(StoryManager.Event.BOSS_PART_TIMER));

        // 閲覧モード中の死亡でも同様に閉じること
        screen.gameOver = false;
        screen.startDebugStoryBrowse(2);
        assertTrue(screen.storyManager.isBrowsing());
        screen.triggerGameOver();
        assertFalse(screen.storyManager.isShowing());
        assertFalse(screen.storyManager.isBrowsing());
        assertFalse(screen.returnToDebugMenuAfterStoryBrowse);
    }

    @Test
    public void restartWithMasterSeedClearsStoryAndReturnFlag() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;

        // デバッグストーリー閲覧中にリスタート
        screen.startDebugStoryBrowse(3);
        assertTrue(screen.storyManager.isShowing());
        assertTrue(screen.storyManager.isBrowsing());
        assertTrue(screen.returnToDebugMenuAfterStoryBrowse);
        assertTrue(screen.quickActionSelector.open());
        screen.bufferedMoves.add(new int[]{0, 1});

        screen.restartWithMasterSeed(20261224L);

        assertFalse("リスタート後にストーリー表示状態が残らないこと", screen.storyManager.isShowing());
        assertFalse("リスタート後に閲覧モードが残らないこと", screen.storyManager.isBrowsing());
        assertFalse("リスタート後にデバッグ復帰フラグが残らないこと", screen.returnToDebugMenuAfterStoryBrowse);
        assertFalse("リスタート後にクイックアクションが残らないこと", screen.quickActionSelector.isOpen());
        assertTrue("リスタート後に先行移動バッファが残らないこと", screen.bufferedMoves.isEmpty());

        // 通常ストーリー表示中にリスタートしても確実に閉じること
        assertTrue(screen.storyManager.triggerGameStart());
        assertTrue(screen.storyManager.isShowing());
        screen.restartWithMasterSeed(20261225L);
        assertFalse(screen.storyManager.isShowing());
        assertFalse(screen.returnToDebugMenuAfterStoryBrowse);
    }
}
