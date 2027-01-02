package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #373（方向連打の先行入力バッファ {@code updateBufferedMove} のクリア条件）の検証テスト。
 *
 * <p>既知の限界：HP／DPの判定はステップ前後の純減ベースのため、同一ステップ内で回復床・
 * 自然回復・DP床・アイテム取得が重なって小さい被弾やDP減少が相殺された場合はクリアされない。</p>
 */
public class BufferedMoveClearConditionTest {

    private static float normalDpAfter(float dpBefore) {
        return dpBefore - GameRules.dopamineDecayPerTurn(dpBefore);
    }

    @Test
    public void continuesOnNormalWalkAndNonStopGimmicks() {
        float dpBefore = 60f;
        float dpAfter = normalDpAfter(dpBefore);

        // 通常歩行（1マス移動・通常DP自然減衰）
        assertFalse("通常歩行ではバッファをクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5,
                        false,
                        100, 100, dpBefore, dpAfter,
                        false, false, false, false,
                        0, 0));

        // 回復床（HP回復・gimmickStop=false）
        assertFalse("回復床ではバッファをクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5,
                        MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.HEAL),
                        80, 95, dpBefore, dpAfter,
                        false, false, false, false,
                        0, 0));

        // DP床（DP回復・gimmickStop=false）
        assertFalse("DP床ではバッファをクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5,
                        MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.DP),
                        100, 100, 50f, 70f,
                        false, false, false, false,
                        0, 0));

        // 回転床（gimmickStop=false）
        assertFalse("回転床ではバッファをクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5,
                        MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.SPIN),
                        100, 100, dpBefore, dpAfter,
                        false, false, false, false,
                        0, 0));

        // 滑る床（複数マス滑ってもgimmickStop=falseなら継続）
        assertFalse("滑る床（停止ギミック未踏）では複数マス移動してもクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 9, 5,
                        MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.SLIPPERY),
                        100, 100, dpBefore, dpAfter,
                        false, false, false, false,
                        0, 0));

        // 低DP・オーバーフロー領域の通常自然減衰
        assertFalse("低DPから0%への通常自然減衰だけではクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5,
                        false,
                        100, 100, 0.15f, 0f,
                        false, false, false, false,
                        0, 0));

        float overflowBefore = 130f;
        assertFalse("オーバーフロー領域の通常1ターン自然減衰ではクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5,
                        false,
                        100, 100, overflowBefore, normalDpAfter(overflowBefore),
                        false, false, false, false,
                        0, 0));
    }

    @Test
    public void gimmickStopKindBoundaryMatchesSpec() {
        // クリアしないギミック4種＋null
        assertFalse("nullは停止ギミックではないこと", MallScreen.isPlayerGimmickStopKind(null));
        assertFalse("滑る床は停止ギミックではないこと",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.SLIPPERY));
        assertFalse("回転床は停止ギミックではないこと",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.SPIN));
        assertFalse("回復床は停止ギミックではないこと",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.HEAL));
        assertFalse("DP床は停止ギミックではないこと",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.DP));

        // クリアする停止ギミック8種（ワープ3種・吸着・地雷・スイッチ・落とし穴・跳ね上げ）
        assertTrue("吸着床は停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.ADHESIVE));
        assertTrue("地雷は停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.MINE));
        assertTrue("スイッチ床は停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.SWITCH));
        assertTrue("落とし穴は停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.PITFALL));
        assertTrue("跳ね上げ床は停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.LAUNCH));
        assertTrue("2点ワープは停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.WARP));
        assertTrue("一方通行ワープは停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.WARP_ONEWAY));
        assertTrue("ランダムワープは停止ギミックであること",
                MallScreen.isPlayerGimmickStopKind(Floor.GimmickKind.WARP_RANDOM));
    }

    @Test
    public void clearsOnBasicStopsAndGimmickStop() {
        float dpBefore = 60f;
        float dpAfter = normalDpAfter(dpBefore);

        assertTrue("tryMove失敗でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        false, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0));

        assertTrue("ゲームオーバーでクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, true, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0));

        assertTrue("敵隣接でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, true, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0));

        assertTrue("階段到達でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, true,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0));

        assertTrue("フロア変化でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 2, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0));

        // 座標不変（吸着脱出失敗・行動不能・鈍足スキップ・混乱衝突など原因不問）
        assertTrue("tryMoveがtrueでも座標不変ならクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 5, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0));

        // gimmickStop（近距離ワープやスイッチ床など座標差1・HP/フロア不変でも確実にクリア）
        assertTrue("gimmickStop=true（ワープ・吸着・地雷・スイッチ等）でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, true,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0));
    }

    @Test
    public void clearsOnHpLossAbnormalDpBossAndStoryTransition() {
        float dpBefore = 60f;
        float dpAfter = normalDpAfter(dpBefore);

        assertTrue("HP減少（遠距離被弾・毒・DP0%歩行ダメージ等）でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 99, dpBefore, dpAfter, false, false, false, false, 0, 0));

        float abnormalDpAfter = dpBefore - GameRules.dopamineDecayPerTurn(dpBefore) - 8f;
        assertTrue("通常自然減衰を超える異常DP減少でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, abnormalDpAfter, false, false, false, false, 0, 0));

        assertTrue("ボス部屋起動変化でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, true, false, false, 0, 0));

        assertFalse("すでにボス部屋起動済みで変化がなければクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, true, true, false, false, 0, 0));

        assertTrue("ストーリーの非表示→表示遷移でクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, true, 0, 0));

        assertFalse("開始前からストーリー表示中だった場合は遷移としてクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, true, true, 0, 0));

        assertTrue("ボス部屋入口警告が false -> true に遷移したらクリアすること",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0,
                        false, true));

        assertFalse("すでに警告済み（true -> true）のままならクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0,
                        true, true));

        assertFalse("警告が解除された（true -> false）だけではクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter, false, false, false, false, 0, 0,
                        true, false));
    }

    @Test
    public void clearsOnNewlyAppliedHarmfulStatusButNotExistingOrBeneficial() {
        float dpBefore = 60f;
        float dpAfter = normalDpAfter(dpBefore);

        assertEquals("nullホルダーのマスクは0であること", 0, MallScreen.harmfulStatusMask(null));

        // 有害状態異常（睡眠・麻痺・混乱・毒・鈍足）の新規付与
        StatusEffect.Kind[] harmfulKinds = {
            StatusEffect.Kind.SLEEP,
            StatusEffect.Kind.PARALYSIS,
            StatusEffect.Kind.CONFUSION,
            StatusEffect.Kind.POISON,
            StatusEffect.Kind.SLOW
        };
        for (StatusEffect.Kind kind : harmfulKinds) {
            StatusEffect.Holder before = new StatusEffect.Holder();
            StatusEffect.Holder after = new StatusEffect.Holder();
            after.apply(kind, kind.defaultDuration, false);

            int maskBefore = MallScreen.harmfulStatusMask(before);
            int maskAfter = MallScreen.harmfulStatusMask(after);

            assertTrue(kind + " の新規付与でクリアすること",
                    MallScreen.shouldClearBufferedMovesAfterStep(
                            true, false, false, false,
                            1, 1, 5, 5, 6, 5, false,
                            100, 100, dpBefore, dpAfter,
                            false, false, false, false,
                            maskBefore, maskAfter));

            assertFalse(kind + " を開始前から所持したまま移動できた場合は新規付与としてクリアしないこと",
                    MallScreen.shouldClearBufferedMovesAfterStep(
                            true, false, false, false,
                            1, 1, 5, 5, 6, 5, false,
                            100, 100, dpBefore, dpAfter,
                            false, false, false, false,
                            maskAfter, maskAfter));
        }

        // 有利な状態異常（倍速）はマスクに含めずクリアしない
        StatusEffect.Holder hasteAfter = new StatusEffect.Holder();
        hasteAfter.apply(StatusEffect.Kind.HASTE, StatusEffect.Kind.HASTE.defaultDuration, false);
        assertEquals("倍速は有害状態異常マスクに含まれないこと",
                0, MallScreen.harmfulStatusMask(hasteAfter));
        assertFalse("倍速の新規付与ではクリアしないこと",
                MallScreen.shouldClearBufferedMovesAfterStep(
                        true, false, false, false,
                        1, 1, 5, 5, 6, 5, false,
                        100, 100, dpBefore, dpAfter,
                        false, false, false, false,
                        0, MallScreen.harmfulStatusMask(hasteAfter)));
    }
}
