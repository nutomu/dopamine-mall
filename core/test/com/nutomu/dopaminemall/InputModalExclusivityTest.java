package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #348: クイックアクション中のタップ貫通・方向転換予約(F)・マウスホイールのモーダル排他制御の単体テスト。
 */
public class InputModalExclusivityTest {

    @Test
    public void dungeonTouchIsBlockedWhileQuickActionIsOpen() {
        assertTrue(MallScreen.shouldBlockDungeonTouchForQuickAction(true));
        assertFalse(MallScreen.shouldBlockDungeonTouchForQuickAction(false));
    }

    @Test
    public void faceReserveDirectionConsumedOnlyInNormalDungeonGameplay() {
        // 通常ダンジョン中に方向キーを押した場合は向き変更を許可
        assertTrue(MallScreen.canConsumeFaceReserveDirection(true, false, false));

        // 方向キー以外は向き変更しない
        assertFalse(MallScreen.canConsumeFaceReserveDirection(false, false, false));

        // ポーズ・ヘルプ・ストーリー・その他モーダル表示中（gameplayInputBlocked）は貫通させない
        assertFalse(MallScreen.canConsumeFaceReserveDirection(true, true, false));

        // クイックアクション展開中は貫通させない
        assertFalse(MallScreen.canConsumeFaceReserveDirection(true, false, true));

        // isGameplayInputBlocked と組み合わせてもヘルプ／ストーリー／各種モーダルで遮断される
        boolean helpBlocked = MallScreen.isGameplayInputBlocked(
                false, false, false, false, false, false,
                true, false, false, false, false, false, false);
        assertFalse(MallScreen.canConsumeFaceReserveDirection(true, helpBlocked, false));

        boolean storyBlocked = MallScreen.isGameplayInputBlocked(
                false, false, false, false, false, false,
                false, false, false, false, false, false, true);
        assertFalse(MallScreen.canConsumeFaceReserveDirection(true, storyBlocked, false));
    }

    @Test
    public void wheelScrollRoutesToTopmostScrollableModalOnly() {
        // 図鑑のみ表示（タイトル画面上も含む）→ ENCYCLOPEDIA
        assertEquals(MallScreen.WheelScrollTarget.ENCYCLOPEDIA,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        true, false, false, false, false, false, false, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.ENCYCLOPEDIA,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        true, true, false, false, false, false, false, false, false, false, false));

        // ログ画面のみ表示 → LOG
        assertEquals(MallScreen.WheelScrollTarget.LOG,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, false, false, true, false, false, false, false, false, false));

        // NPCメニューのみ表示 → NPC_MENU
        assertEquals(MallScreen.WheelScrollTarget.NPC_MENU,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, false, false, false, false, true, false, false, false, false));

        // 案内所メニューのみ表示 → NONE
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, false, false, false, false, false, false, true, false, false));

        // 何も開いていない通常ダンジョン → NONE
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, false, false, false, false, false, false, false, false, false));
    }

    @Test
    public void wheelScrollBlockedByUpperModals() {
        // タイトル図鑑の上にヘルプを重ねた場合 → NONE（背後図鑑への貫通防止）
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, true, false, false, false,
                        true, true, false, false, false, false, false, false, false, false, false));

        // 図鑑の上にデバッグメニューを重ねた場合 → NONE
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, true,
                        true, false, false, false, false, false, false, false, false, false, false));

        // NPCメニューの上にデバッグメニューを重ねた場合 → NONE
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, true,
                        false, false, false, false, false, false, true, false, false, false, false));

        // ポーズ・設定・ストーリー・スプライトデバッグ・クイックアクション展開中は背後のログ／図鑑／NPCへ貫通させない
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        true, false, false, false, false, false,
                        false, false, false, false, true, false, false, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, true, false, false, false, false,
                        false, false, false, false, true, false, false, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, true, false, false,
                        false, false, false, false, false, false, true, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, true, false,
                        true, false, false, false, false, false, false, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, false, false, true, false, false, false, false, false, true));

        // タイトル画面・ゲームオーバー・スキル・持ち物表示中は背後のログやNPCへ貫通させない
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, true, false, false, true, false, false, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, true, false, false, false, true, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, false, true, true, false, false, false, false, false, false));
        assertEquals(MallScreen.WheelScrollTarget.NONE,
                MallScreen.resolveWheelScrollTarget(
                        false, false, false, false, false, false,
                        false, false, false, false, false, true, true, false, false, false, false));
    }

    @Test
    public void npcDoneDialogBarHiddenWhileInfoDeskOrOtherModalIsOpen() {
        // 完了バー表示中で他モーダルが閉じていれば描画可
        assertTrue(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, false, false, false, false, false, false, false));
        // 完了バー非表示なら描画不可
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                false, false, false, false, false, false, false, false, false, false, false));
        // 案内所メニュー表示中は重なり防止のため描画不可（Issue #613）
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, true, false, false, false, false, false, false, false));
        // その他モーダル表示中もすべて描画不可
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, true, false, false, false, false, false, false, false, false, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, true, false, false, false, false, false, false, false, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, true, false, false, false, false, false, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, false, true, false, false, false, false, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, false, false, true, false, false, false, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, false, false, false, true, false, false, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, false, false, false, false, true, false, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, false, false, false, false, false, true, false));
        assertFalse(MallScreen.shouldDrawNpcDoneDialogBar(
                true, false, false, false, false, false, false, false, false, false, true));
    }
}
