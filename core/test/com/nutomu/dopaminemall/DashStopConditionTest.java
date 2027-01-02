package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #365（ダッシュ中の遠距離被弾・毒・DP0%歩行ダメージ・異常なDP減少・
 * ボス部屋起動・ストーリー発火での停止判定）の検証テスト。
 *
 * <p>既知の限界：HP／DPの判定はステップ前後の純減ベースのため、同一ステップで回復床・
 * 自然回復・DP床・アイテム取得が重なって小さい被弾やDP減少が相殺された場合は停止しない。
 * また、滑る床（{@code slideOnSlippery()}）の内部ループは本対応の範囲外。</p>
 */
public class DashStopConditionTest {

    @Test
    public void stopsOnHpLossAndContinuesWhenHpUnchangedOrHealed() {
        float dpBefore = 50f;
        float dpAfterNormal = dpBefore - GameRules.dopamineDecayPerTurn(dpBefore);

        assertTrue("1以上のHP減少（遠距離被弾・毒・DP0%歩行ダメージ等）で停止すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 99, dpBefore, dpAfterNormal, false, false, false, false));
        assertTrue("HPが0になった場合も停止すること",
                MallScreen.shouldStopDashAfterStep(
                        2, 0, dpBefore, dpAfterNormal, false, false, false, false));
        assertFalse("HP変化なし＋通常DP自然減衰のみなら継続すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, false, false));
        assertFalse("HP回復（自然回復・回復床等）では停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        90, 95, dpBefore, dpAfterNormal, false, false, false, false));
    }

    @Test
    public void doesNotStopOnNormalDopamineDecayAcrossRanges() {
        // 通常領域（<= 100%）
        float normalBefore = 60f;
        float normalAfter = normalBefore - GameRules.dopamineDecayPerTurn(normalBefore);
        assertFalse("通常領域の1ターン自然減衰では停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, normalBefore, normalAfter, false, false, false, false));

        // 0%付近でクランプされるケース
        assertFalse("低DPから0%へ自然減衰しただけでは停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, 0.15f, 0f, false, false, false, false));

        // 100%超のオーバーフロー領域（減衰倍率 > 1）
        float overflowBefore = 130f;
        float overflowAfter = overflowBefore - GameRules.dopamineDecayPerTurn(overflowBefore);
        assertFalse("オーバーフロー領域の通常1ターン自然減衰では停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, overflowBefore, overflowAfter, false, false, false, false));

        // DP回復
        assertFalse("DP回復では停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, 50f, 70f, false, false, false, false));
    }

    @Test
    public void stopsOnAbnormalDopamineDrain() {
        // 通常領域での遠距離叫び（DP-8＋自然減衰相当）
        float normalBefore = 60f;
        float normalDrain = GameRules.dopamineDecayPerTurn(normalBefore) + 8f;
        assertTrue("通常自然減衰を超える異常なDP減少で停止すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, normalBefore, normalBefore - normalDrain,
                        false, false, false, false));

        // オーバーフロー領域での異常DP減少
        float overflowBefore = 130f;
        float overflowDrain = GameRules.dopamineDecayPerTurn(overflowBefore) + 8f;
        assertTrue("オーバーフロー領域でも自然減衰を超えるDP減少で停止すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, overflowBefore, overflowBefore - overflowDrain,
                        false, false, false, false));

        // 閾値（自然減衰 + 0.01f）をわずかに超える減少
        float slightExcess = GameRules.dopamineDecayPerTurn(normalBefore) + 0.05f;
        assertTrue("許容誤差0.01fを超えるDP減少で停止すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, normalBefore, normalBefore - slightExcess,
                        false, false, false, false));
    }

    @Test
    public void stopsOnBossRoomActivationChangeOnly() {
        float dpBefore = 50f;
        float dpAfterNormal = dpBefore - GameRules.dopamineDecayPerTurn(dpBefore);

        assertTrue("ボス部屋が未起動→起動に変化したら停止すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, true, false, false));
        assertFalse("すでにボス部屋起動済みのまま変化がなければ停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, true, true, false, false));
    }

    @Test
    public void stopsOnStoryTransitionButNotWhenAlreadyShowing() {
        float dpBefore = 50f;
        float dpAfterNormal = dpBefore - GameRules.dopamineDecayPerTurn(dpBefore);

        assertTrue("ストーリーが非表示→表示に遷移したら停止すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, false, true));
        assertFalse("ステップ開始前からストーリー表示中だった場合は遷移として止めないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, true, true));
        assertFalse("ストーリーが表示→非表示になっても停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, true, false));
        assertFalse("ストーリーが非表示のままなら停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, false, false));
    }

    @Test
    public void stopsOnBossDoorWarningTransitionOnly() {
        float dpBefore = 50f;
        float dpAfterNormal = dpBefore - GameRules.dopamineDecayPerTurn(dpBefore);

        assertTrue("ボス部屋入口警告が false -> true に遷移したら停止すること",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, false, false,
                        false, true));
        assertFalse("すでに警告済みのまま（true -> true）なら再入力で停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, false, false,
                        true, true));
        assertFalse("警告が解除された（true -> false）だけでは停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, false, false,
                        true, false));
        assertFalse("警告が未発火のまま（false -> false）なら停止しないこと",
                MallScreen.shouldStopDashAfterStep(
                        100, 100, dpBefore, dpAfterNormal, false, false, false, false,
                        false, false));
    }
}
