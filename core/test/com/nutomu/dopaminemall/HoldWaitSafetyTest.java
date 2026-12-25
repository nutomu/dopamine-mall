package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #371（A+B高速足踏み {@code updateHoldWait()} の安全停止判定と
 * {@code holdWaitBlocked} フラグ）の検証テスト。
 */
public class HoldWaitSafetyTest {

    private static int bit(StatusEffect.Kind kind) {
        return 1 << kind.ordinal();
    }

    /** テスト用の軽量 MallScreen（敵行動・ターン終了時の状況を制御可能）。 */
    private static final class HoldWaitTestScreen extends MallScreen {
        int turnCount = 0;
        Runnable onTurnEndHook;

        HoldWaitTestScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
            this.floorNumber = 1;
            loadFloorWithSeed(20261225L);
            // 隣接敵による停止を避け、純粋に安全停止判定を検証する
            this.enemies.clear();
            this.floor.gimmicks.clear();
            this.floor.gimmickAt(this.playerX, this.playerY);
        }

        @Override
        void onPlayerTurnEnd(boolean enemyTurnExecuted) {
            turnCount++;
            super.onPlayerTurnEnd(enemyTurnExecuted);
            if (onTurnEndHook != null) {
                onTurnEndHook.run();
            }
        }
    }

    @Test
    public void harmfulStatusMaskIgnoresBeneficialAndTracksAllHarmfulKinds() {
        assertEquals(0, MallScreen.harmfulStatusMask(null));

        StatusEffect.Holder holder = new StatusEffect.Holder();
        assertEquals(0, MallScreen.harmfulStatusMask(holder));

        holder.apply(StatusEffect.Kind.HASTE, 5, false);
        assertEquals("倍速（有利効果）は有害マスクに含めないこと",
                0, MallScreen.harmfulStatusMask(holder));

        StatusEffect.Kind[] harmfulKinds = {
                StatusEffect.Kind.SLEEP,
                StatusEffect.Kind.PARALYSIS,
                StatusEffect.Kind.CONFUSION,
                StatusEffect.Kind.POISON,
                StatusEffect.Kind.SLOW
        };
        for (StatusEffect.Kind kind : harmfulKinds) {
            StatusEffect.Holder h = new StatusEffect.Holder();
            h.apply(kind, 3, false);
            assertEquals("有害状態異常 " + kind + " のビットが立つこと",
                    bit(kind), MallScreen.harmfulStatusMask(h));
        }
    }

    @Test
    public void stopsOnHpLossAndContinuesOnUnchangedOrFullHpRecovery() {
        float dpBefore = 50f;
        float dpAfterNormal = dpBefore - GameRules.dopamineDecayPerTurn(dpBefore);

        assertTrue("1以上のHP減少で停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 99, dpBefore, dpAfterNormal, 0, 0));
        assertTrue("HPが0になった場合も停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(2, 0, dpBefore, dpAfterNormal, 0, 0));
        assertFalse("HP変化なし＋通常DP減衰のみなら継続すること",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, dpBefore, dpAfterNormal, 0, 0));
        assertFalse("HP回復（満タン到達含む）では停止しないこと",
                MallScreen.shouldStopHoldWaitAfterTurn(99, 100, dpBefore, dpAfterNormal, 0, 0));
    }

    @Test
    public void stopsOnAbnormalDopamineDrainAndDpZeroArrival() {
        // 通常領域の通常自然減衰（0%超）は継続
        float normalBefore = 60f;
        float normalAfter = normalBefore - GameRules.dopamineDecayPerTurn(normalBefore);
        assertFalse("通常領域の自然減衰（0%超）では停止しないこと",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, normalBefore, normalAfter, 0, 0));

        // オーバーフロー領域の通常自然減衰は継続
        float overflowBefore = 130f;
        float overflowAfter = overflowBefore - GameRules.dopamineDecayPerTurn(overflowBefore);
        assertFalse("オーバーフロー領域の自然減衰では停止しないこと",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, overflowBefore, overflowAfter, 0, 0));

        // DP回復は継続
        assertFalse("DP回復では停止しないこと",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, 50f, 65f, 0, 0));

        // 異常DP減少（遠距離叫び等）は停止
        float drain = GameRules.dopamineDecayPerTurn(normalBefore) + 8f;
        assertTrue("通常自然減衰を超える異常DP減少で停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, normalBefore, normalBefore - drain, 0, 0));

        float overflowDrain = GameRules.dopamineDecayPerTurn(overflowBefore) + 0.05f;
        assertTrue("オーバーフロー領域でも許容誤差0.01f超のDP減少で停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, overflowBefore, overflowBefore - overflowDrain, 0, 0));

        // DP 0%到達は通常減衰でも停止
        assertTrue("自然減衰でDPが0%に到達したら停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, 0.15f, 0f, 0, 0));

        // もともとDP 0%の状態で他の危険がない場合は停止しない
        assertFalse("開始前からDP 0%のまま他変化なしなら継続すること",
                MallScreen.shouldStopHoldWaitAfterTurn(100, 100, 0f, 0f, 0, 0));
    }

    @Test
    public void stopsOnNewHarmfulStatusOrActivePoisonOffsetByHealing() {
        float dpBefore = 50f;
        float dpAfterNormal = dpBefore - GameRules.dopamineDecayPerTurn(dpBefore);

        StatusEffect.Kind[] harmfulKinds = {
                StatusEffect.Kind.SLEEP,
                StatusEffect.Kind.PARALYSIS,
                StatusEffect.Kind.CONFUSION,
                StatusEffect.Kind.POISON,
                StatusEffect.Kind.SLOW
        };
        for (StatusEffect.Kind kind : harmfulKinds) {
            assertTrue(kind + " の新規付与で停止すること",
                    MallScreen.shouldStopHoldWaitAfterTurn(
                            100, 100, dpBefore, dpAfterNormal, 0, bit(kind)));
        }

        // 既存の非毒状態異常（鈍足等）が継続・解除するだけなら停止しない
        assertFalse("既存鈍足の継続だけでは停止しないこと",
                MallScreen.shouldStopHoldWaitAfterTurn(
                        100, 100, dpBefore, dpAfterNormal,
                        bit(StatusEffect.Kind.SLOW), bit(StatusEffect.Kind.SLOW)));
        assertFalse("既存混乱の解除では停止しないこと",
                MallScreen.shouldStopHoldWaitAfterTurn(
                        100, 100, dpBefore, dpAfterNormal,
                        bit(StatusEffect.Kind.CONFUSION), 0));

        // 既存鈍足に加えて新規に混乱が付与された場合は停止
        assertTrue("既存有害状態異常に加えて別の有害状態異常が新規付与されたら停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(
                        100, 100, dpBefore, dpAfterNormal,
                        bit(StatusEffect.Kind.SLOW),
                        bit(StatusEffect.Kind.SLOW) | bit(StatusEffect.Kind.CONFUSION)));

        // 毒ダメージが自然回復／回復床で相殺され hpAfter >= hpBefore でも停止する境界
        assertTrue("既存毒＋回復相殺でhpAfter==hpBeforeになっても停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(
                        90, 90, dpBefore, dpAfterNormal,
                        bit(StatusEffect.Kind.POISON), bit(StatusEffect.Kind.POISON)));
        assertTrue("既存毒＋回復床でhpAfter>hpBeforeになっても停止すること",
                MallScreen.shouldStopHoldWaitAfterTurn(
                        90, 95, dpBefore, dpAfterNormal,
                        bit(StatusEffect.Kind.POISON), bit(StatusEffect.Kind.POISON)));
    }

    @Test
    public void updateHoldWaitContinuesSafelyIncludingFullHpArrival() {
        HoldWaitTestScreen screen = new HoldWaitTestScreen();
        screen.dopamine = 80f;
        screen.playerHp = screen.playerMaxHp() - 1;
        screen.floor.gimmicks.add(new Floor.Gimmick(
                Floor.GimmickKind.HEAL, screen.playerX, screen.playerY));

        // 初回ディレイ（0.35s）経過で1ターン進み、HPが満タンに到達しても停止しない
        screen.updateHoldWait(0.36f);
        assertEquals(1, screen.turnCount);
        assertEquals("回復床・自然回復でHP満タンに到達していること", screen.playerMaxHp(), screen.playerHp);
        assertFalse("HP満タン到達では holdWaitBlocked にならないこと", screen.holdWaitBlocked);

        // 連続待機間隔（0.07s）経過でさらに1ターン継続できる
        screen.updateHoldWait(0.08f);
        assertEquals(2, screen.turnCount);
        assertFalse(screen.holdWaitBlocked);
    }

    @Test
    public void updateHoldWaitStopsOnDpZeroAndStaysBlockedUntilReset() {
        HoldWaitTestScreen screen = new HoldWaitTestScreen();
        screen.dopamine = 0.10f;

        screen.updateHoldWait(0.36f);
        assertEquals(1, screen.turnCount);
        assertEquals(0f, screen.dopamine, 0.0001f);
        assertTrue("DP 0%到達で holdWaitBlocked が立つこと", screen.holdWaitBlocked);

        // 押しっぱなしのままフレームが進んでも追加ターンは進まない
        screen.updateHoldWait(0.50f);
        screen.updateHoldWait(0.50f);
        assertEquals("ブロック中は追加ターンが進まないこと", 1, screen.turnCount);

        // A/B を離す（resetHoldWait）と解除され、再度押し直せば進行できる
        screen.resetHoldWait();
        assertFalse(screen.holdWaitBlocked);
        screen.updateHoldWait(0.36f);
        assertEquals("リセット後は再押下で進行できること", 2, screen.turnCount);
    }

    @Test
    public void updateHoldWaitStopsOnExistingPoisonEvenWhenOffsetByHealFloor() {
        HoldWaitTestScreen screen = new HoldWaitTestScreen();
        screen.dopamine = 80f;
        screen.playerHp = Math.max(10, screen.playerMaxHp() - 5);
        int hpBefore = screen.playerHp;
        screen.playerStatus.apply(StatusEffect.Kind.POISON, 5, false);
        // 回復床を足元に置いて毒ダメージを相殺させる
        screen.floor.gimmicks.add(new Floor.Gimmick(
                Floor.GimmickKind.HEAL, screen.playerX, screen.playerY));

        screen.updateHoldWait(0.36f);
        assertEquals(1, screen.turnCount);
        assertTrue("回復床によりHPが減少していない（相殺された）こと", screen.playerHp >= hpBefore);
        assertTrue("HPが相殺されても既存毒で holdWaitBlocked が立つこと", screen.holdWaitBlocked);

        screen.updateHoldWait(0.50f);
        assertEquals("ブロック中は追加ターンが進まないこと", 1, screen.turnCount);
    }

    @Test
    public void updateHoldWaitStopsOnRangedDamageOrNewHarmfulStatus() {
        // 1. 遠距離被弾相当のHP減少
        HoldWaitTestScreen dmgScreen = new HoldWaitTestScreen();
        dmgScreen.dopamine = 80f;
        dmgScreen.onTurnEndHook = new Runnable() {
            @Override
            public void run() {
                dmgScreen.playerHp -= 5;
            }
        };
        dmgScreen.updateHoldWait(0.36f);
        assertEquals(1, dmgScreen.turnCount);
        assertTrue("HP減少で holdWaitBlocked が立つこと", dmgScreen.holdWaitBlocked);
        dmgScreen.updateHoldWait(0.50f);
        assertEquals(1, dmgScreen.turnCount);

        // 2. 遠距離叫び相当の混乱付与＋異常DP減少
        HoldWaitTestScreen statusScreen = new HoldWaitTestScreen();
        statusScreen.dopamine = 80f;
        statusScreen.onTurnEndHook = new Runnable() {
            @Override
            public void run() {
                statusScreen.playerStatus.apply(StatusEffect.Kind.CONFUSION, 4, false);
            }
        };
        statusScreen.updateHoldWait(0.36f);
        assertEquals(1, statusScreen.turnCount);
        assertTrue("有害状態異常の新規付与で holdWaitBlocked が立つこと", statusScreen.holdWaitBlocked);
        statusScreen.updateHoldWait(0.50f);
        assertEquals(1, statusScreen.turnCount);
    }
}
