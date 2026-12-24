package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #390: 滑る床の連続滑走（{@code slideOnSlippery}）がボス部屋入室の
 * ストーリー会話発火・睡眠／麻痺付与時に開始しない／途中で停止することの検証テスト。
 */
public class SlipperySlideStopConditionTest {

    @Test
    public void normalSlipperySlideContinuesWhenHealthyAndNoStory() {
        StatusEffect.Holder playerStatus = new StatusEffect.Holder();
        StoryManager storyManager = new StoryManager();

        assertTrue("通常状態の滑る床では滑走を開始・継続すること",
                MallScreen.canContinueSlipperySlide(
                        false, 0, true,
                        storyManager.isShowing(), playerStatus.incapacitated()));
        assertFalse("会話非表示なら enemyTurn 前に停止しないこと",
                MallScreen.shouldStopSlipperySlideBeforeEnemyTurn(storyManager.isShowing()));
        assertFalse("通常状態なら enemyTurn 後も停止しないこと",
                MallScreen.shouldStopSlipperySlideAfterEnemyTurn(
                        false, playerStatus.incapacitated(), storyManager.isShowing()));
    }

    @Test
    public void nonSlipperyOrStuckOrGameOverPreventsSlideAsBefore() {
        assertFalse("滑らない床では滑走しないこと",
                MallScreen.canContinueSlipperySlide(false, 0, false, false, false));
        assertFalse("吸着床拘束中は滑走しないこと",
                MallScreen.canContinueSlipperySlide(false, 1, true, false, false));
        assertFalse("ゲームオーバー時は滑走しないこと",
                MallScreen.canContinueSlipperySlide(true, 0, true, false, false));
    }

    @Test
    public void bossPreBattleStoryPreventsSlideStartAndStopsBeforeEnemyTurn() {
        StatusEffect.Holder playerStatus = new StatusEffect.Holder();
        StoryManager storyManager = new StoryManager();

        // ボス部屋入室で戦前会話が発火した直後を再現
        assertTrue(storyManager.triggerBossPreBattle(Enemy.Kind.PART_TIMER));
        assertTrue(storyManager.isShowing());

        // tryMove / tryDashStep 開始前ガードおよび while 継続条件で滑走を開始・継続しない
        assertFalse("ストーリー会話表示中は滑走を開始しないこと",
                MallScreen.canContinueSlipperySlide(
                        false, 0, true,
                        storyManager.isShowing(), playerStatus.incapacitated()));

        // slideOnSlippery ループ内で checkBossRoomEntry() 直後に発火した場合は enemyTurn() 前に停止する
        assertTrue("滑走中の会話発火では enemyTurn 前に即停止すること",
                MallScreen.shouldStopSlipperySlideBeforeEnemyTurn(storyManager.isShowing()));

        // 会話を閉じれば通常滑走が可能に戻る
        storyManager.dismiss();
        assertFalse(storyManager.isShowing());
        assertTrue("会話終了後は通常の滑る床で滑走できること",
                MallScreen.canContinueSlipperySlide(
                        false, 0, true,
                        storyManager.isShowing(), playerStatus.incapacitated()));
    }

    @Test
    public void sleepAndParalysisPreventSlideStartAndStopAfterEnemyTurn() {
        StoryManager storyManager = new StoryManager();

        // 睡眠付与
        StatusEffect.Holder sleepStatus = new StatusEffect.Holder();
        sleepStatus.apply(StatusEffect.Kind.SLEEP, 3, false);
        assertTrue(sleepStatus.incapacitated());
        assertFalse("睡眠中は滑走を開始しないこと",
                MallScreen.canContinueSlipperySlide(
                        false, 0, true,
                        storyManager.isShowing(), sleepStatus.incapacitated()));
        assertTrue("滑走中の enemyTurn で睡眠が付与されたら停止すること",
                MallScreen.shouldStopSlipperySlideAfterEnemyTurn(
                        false, sleepStatus.incapacitated(), storyManager.isShowing()));

        // 麻痺付与
        StatusEffect.Holder paralysisStatus = new StatusEffect.Holder();
        paralysisStatus.apply(StatusEffect.Kind.PARALYSIS, 3, false);
        assertTrue(paralysisStatus.incapacitated());
        assertFalse("麻痺中は滑走を開始しないこと",
                MallScreen.canContinueSlipperySlide(
                        false, 0, true,
                        storyManager.isShowing(), paralysisStatus.incapacitated()));
        assertTrue("滑走中の enemyTurn で麻痺が付与されたら停止すること",
                MallScreen.shouldStopSlipperySlideAfterEnemyTurn(
                        false, paralysisStatus.incapacitated(), storyManager.isShowing()));
    }

    @Test
    public void nonIncapacitatingStatusEffectsDoNotStopNormalSlide() {
        StatusEffect.Holder status = new StatusEffect.Holder();
        status.apply(StatusEffect.Kind.POISON, 5, false);
        status.apply(StatusEffect.Kind.CONFUSION, 3, false);
        status.apply(StatusEffect.Kind.SLOW, 5, false);

        assertFalse(status.incapacitated());
        assertTrue("毒・混乱・鈍足など行動可能な状態異常だけでは滑走を止めないこと",
                MallScreen.canContinueSlipperySlide(
                        false, 0, true, false, status.incapacitated()));
        assertFalse("行動可能な状態異常のみなら enemyTurn 後も滑走継続すること",
                MallScreen.shouldStopSlipperySlideAfterEnemyTurn(
                        false, status.incapacitated(), false));
    }

    @Test
    public void gameOverStopsSlideAfterEnemyTurn() {
        assertTrue("滑走中の enemyTurn でゲームオーバーになったら停止すること",
                MallScreen.shouldStopSlipperySlideAfterEnemyTurn(true, false, false));
    }
}
