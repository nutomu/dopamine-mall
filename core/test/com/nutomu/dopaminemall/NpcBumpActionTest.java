package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #377: tryMove() における預かりNPC接触と行動判定順（事前チェック／鈍足トグル／混乱／睡眠・麻痺／吸着床）の単体テスト。
 */
public class NpcBumpActionTest {

    @Test
    public void nonConfusedNormalAndSlowBothTogglesOpenMenuWithoutConsumingSpeedTurn() {
        // 通常状態：事前チェックでメニューを開く（ターン非消費）
        StatusEffect.Holder normal = new StatusEffect.Holder();
        assertEquals(MallScreen.NpcBumpAction.OPEN_MENU_NO_TURN,
                MallScreen.resolvePreCheckNpcBump(normal, false, true));

        // 鈍足（行動可能ターン直前：次の consumeSpeedTurn() が true になる状態）
        StatusEffect.Holder slowActionTurn = new StatusEffect.Holder();
        slowActionTurn.apply(StatusEffect.Kind.SLOW, 5, false);
        assertEquals(MallScreen.NpcBumpAction.OPEN_MENU_NO_TURN,
                MallScreen.resolvePreCheckNpcBump(slowActionTurn, false, true));
        // 事前チェックでは consumeSpeedTurn() を通らないため、次の実際の行動が行動可能（true）のまま維持される
        assertTrue("Action turn toggle must remain unconsumed after NPC pre-check",
                slowActionTurn.consumeSpeedTurn());

        // 鈍足（スキップターン直前：次の consumeSpeedTurn() が false になる状態）
        assertEquals(MallScreen.NpcBumpAction.OPEN_MENU_NO_TURN,
                MallScreen.resolvePreCheckNpcBump(slowActionTurn, false, true));
        // 事前チェックではスキップ消費せず、次の実際の行動でスキップ（false）になる
        assertFalse("Skip turn toggle must remain unconsumed after NPC pre-check",
                slowActionTurn.consumeSpeedTurn());
    }

    @Test
    public void nonConfusedStuckOnAdhesiveOpensMenuBeforeEscapeCheck() {
        // 吸着床（playerStuckStage > 0）にハマっていても、tryMove() の事前チェックは
        // 吸着脱出判定より前に走るため、Aボタン会話と同様に脱出判定なしでメニューが開く現行線引きを維持する
        StatusEffect.Holder status = new StatusEffect.Holder();
        assertEquals(MallScreen.NpcBumpAction.OPEN_MENU_NO_TURN,
                MallScreen.resolvePreCheckNpcBump(status, false, true));

        // 鈍足併用でも同様
        status.apply(StatusEffect.Kind.SLOW, 5, false);
        assertEquals(MallScreen.NpcBumpAction.OPEN_MENU_NO_TURN,
                MallScreen.resolvePreCheckNpcBump(status, false, true));
    }

    @Test
    public void confusedBumpIntoNpcConsumesTurnWithoutOpeningMenu() {
        // 混乱（単独）：事前チェックはスキップし、beginPlayerAction() 通過後に衝突扱い＋1ターン消費
        StatusEffect.Holder confused = new StatusEffect.Holder();
        confused.apply(StatusEffect.Kind.CONFUSION, 5, false);
        assertEquals(MallScreen.NpcBumpAction.DEFER_TO_BEGIN_ACTION,
                MallScreen.resolvePreCheckNpcBump(confused, false, true));
        assertTrue(confused.consumeSpeedTurn());
        assertEquals(MallScreen.NpcBumpAction.CONFUSED_BUMP_CONSUME_TURN,
                MallScreen.resolvePostActionNpcBump(confused.has(StatusEffect.Kind.CONFUSION)));

        // 混乱＋鈍足：事前チェックを通らないため、通常の行動コストとして consumeSpeedTurn() がトグルを進める
        StatusEffect.Holder confusedSlow = new StatusEffect.Holder();
        confusedSlow.apply(StatusEffect.Kind.CONFUSION, 5, false);
        confusedSlow.apply(StatusEffect.Kind.SLOW, 5, false);

        // 1回目：行動可能ターン → 後段NPC衝突でメニューを開かず1ターン消費
        assertEquals(MallScreen.NpcBumpAction.DEFER_TO_BEGIN_ACTION,
                MallScreen.resolvePreCheckNpcBump(confusedSlow, false, true));
        assertTrue("First slow turn under confusion should be action turn",
                confusedSlow.consumeSpeedTurn());
        assertEquals(MallScreen.NpcBumpAction.CONFUSED_BUMP_CONSUME_TURN,
                MallScreen.resolvePostActionNpcBump(confusedSlow.has(StatusEffect.Kind.CONFUSION)));

        // 2回目：スキップターン → beginPlayerAction() 側でスキップ消費し後段には進まない
        assertEquals(MallScreen.NpcBumpAction.DEFER_TO_BEGIN_ACTION,
                MallScreen.resolvePreCheckNpcBump(confusedSlow, false, true));
        assertFalse("Second slow turn under confusion should be skip turn",
                confusedSlow.consumeSpeedTurn());
    }

    @Test
    public void incapacitatedSleepOrParalysisDefersToBeginPlayerAction() {
        StatusEffect.Holder sleeping = new StatusEffect.Holder();
        sleeping.apply(StatusEffect.Kind.SLEEP, 5, false);
        assertTrue(sleeping.incapacitated());
        assertEquals(MallScreen.NpcBumpAction.DEFER_TO_BEGIN_ACTION,
                MallScreen.resolvePreCheckNpcBump(sleeping, false, true));

        StatusEffect.Holder paralyzed = new StatusEffect.Holder();
        paralyzed.apply(StatusEffect.Kind.PARALYSIS, 3, false);
        assertTrue(paralyzed.incapacitated());
        assertEquals(MallScreen.NpcBumpAction.DEFER_TO_BEGIN_ACTION,
                MallScreen.resolvePreCheckNpcBump(paralyzed, false, true));
    }

    @Test
    public void enemyAtTargetOrNoNpcDefersToBeginPlayerAction() {
        StatusEffect.Holder normal = new StatusEffect.Holder();
        assertEquals(MallScreen.NpcBumpAction.DEFER_TO_BEGIN_ACTION,
                MallScreen.resolvePreCheckNpcBump(normal, true, true));
        assertEquals(MallScreen.NpcBumpAction.DEFER_TO_BEGIN_ACTION,
                MallScreen.resolvePreCheckNpcBump(normal, false, false));
        assertEquals(MallScreen.NpcBumpAction.OPEN_MENU_NO_TURN,
                MallScreen.resolvePostActionNpcBump(false));
    }
}
