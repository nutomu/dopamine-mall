package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #372（方向キー長押し移動 {@code updateHoldMove} の安全停止と最小間隔ガード）の検証テスト。
 */
public class HoldMoveSafetyTest {

    private static MallScreen createOpenFloorScreen() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20261225L);
        // 敵・ギミック・階段の干渉を排除した広い歩行可能空間を用意する
        screen.enemies.clear();
        screen.floor.gimmicks.clear();
        screen.floor.gimmickAt(0, 0); // gimmickGrid キャッシュを0件へ同期
        screen.floor.carts.clear();
        screen.depositNpcs.reset();
        int w = screen.floor.w;
        int h = screen.floor.h;
        for (int y = 2; y < Math.min(h - 2, 12); y++) {
            for (int x = 2; x < Math.min(w - 2, 16); x++) {
                screen.floor.tiles[x][y] = Floor.Tile.FLOOR;
                screen.floor.slippery[x][y] = false;
            }
        }
        screen.floor.stairX = 1;
        screen.floor.stairY = 1;
        screen.floor.escX = 1;
        screen.floor.escY = 1;
        screen.playerX = 5;
        screen.playerY = 5;
        screen.playerRx = 5f;
        screen.playerRy = 5f;
        screen.playerStuckStage = 0;
        screen.playerStatus.clearAll();
        screen.turn = 0;
        return screen;
    }

    @Test
    public void minIntervalGuardBlocksRapidFireEvenAtZeroRemain() {
        float minInterval = MallScreen.HOLD_MOVE_MIN_INTERVAL;
        assertTrue("最小間隔は正の値であること", minInterval > 0f);
        assertFalse("remain==0 でも最小間隔未満は発火しないこと",
                MallScreen.canTriggerHoldMoveStep(minInterval - 0.01f, 0f));
        assertFalse("60FPSの1フレームでは発火しないこと",
                MallScreen.canTriggerHoldMoveStep(1f / 60f, 0f));
        assertTrue("最小間隔到達かつ remain<=0.3f で発火すること",
                MallScreen.canTriggerHoldMoveStep(minInterval, 0f));
        assertTrue("remain==0.3f 境界でも発火すること",
                MallScreen.canTriggerHoldMoveStep(minInterval, 0.3f));
        assertFalse("最小間隔到達でも remain>0.3f なら発火しないこと",
                MallScreen.canTriggerHoldMoveStep(minInterval + 0.5f, 0.31f));

        // Issue #560: 初回（1歩目→2歩目）は HOLD_MOVE_INITIAL_DELAY が必要
        float initialDelay = MallScreen.HOLD_MOVE_INITIAL_DELAY;
        assertTrue("初回ディレイは最小間隔より長いこと", initialDelay > minInterval);
        assertFalse("初回は最小間隔に到達しても発火しないこと",
                MallScreen.canTriggerHoldMoveStep(minInterval, 0f, false));
        assertFalse("初回は初回ディレイ未満では発火しないこと",
                MallScreen.canTriggerHoldMoveStep(initialDelay - 0.01f, 0f, false));
        assertTrue("初回は初回ディレイ到達かつ remain<=0.3f で発火すること",
                MallScreen.canTriggerHoldMoveStep(initialDelay, 0f, false));
        assertFalse("初回ディレイ到達でも remain>0.3f なら発火しないこと",
                MallScreen.canTriggerHoldMoveStep(initialDelay + 0.5f, 0.31f, false));
        assertTrue("連続移動中（3歩目以降）は最小間隔で発火すること",
                MallScreen.canTriggerHoldMoveStep(minInterval, 0f, true));
    }

    @Test
    public void beforeStepHelperStopsOnIncapacitatedConfusedOrStuck() {
        assertFalse("通常状態では停止しないこと",
                MallScreen.shouldStopHoldMoveBeforeStep(false, false, 0));
        assertTrue("行動不能（睡眠・麻痺）では停止すること",
                MallScreen.shouldStopHoldMoveBeforeStep(true, false, 0));
        assertTrue("混乱中では停止すること",
                MallScreen.shouldStopHoldMoveBeforeStep(false, true, 0));
        assertTrue("吸着床ハマり中では停止すること",
                MallScreen.shouldStopHoldMoveBeforeStep(false, false, 1));
    }

    @Test
    public void afterStepHelperNormalWalkAndStopConditions() {
        // 通常1マス歩行（上下左右・斜め）は継続
        assertFalse("通常直進1マスは継続すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 6, 5,
                        false, false, 0, false, false));
        assertFalse("通常斜め1マスは継続すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 6, 6,
                        false, false, 0, false, false));

        // 各種停止条件
        assertTrue("tryMove失敗で停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        false, false, 1, 1, 5, 5, 5, 5,
                        false, false, 0, false, false));
        assertTrue("ゲームオーバーで停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, true, 1, 1, 5, 5, 6, 5,
                        false, false, 0, false, false));
        assertTrue("フロア変化で停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 2, 5, 5, 6, 5,
                        false, false, 0, false, false));
        assertTrue("実行後に睡眠・麻痺になったら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 6, 5,
                        true, false, 0, false, false));
        assertTrue("実行後に混乱になったら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 6, 5,
                        false, true, 0, false, false));
        assertTrue("吸着床にハマったら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 6, 5,
                        false, false, 1, false, false));
        assertTrue("ワープフラグが立ったら1マス移動でも停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 6, 5,
                        false, false, 0, true, false));
        assertTrue("移動距離が1マスを超えたら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 10, 5,
                        false, false, 0, false, false));
        assertTrue("鈍足スキップ以外の座標不変では停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 5, 5,
                        false, false, 0, false, false));
    }

    @Test
    public void afterStepHelperAllowsSlowSkipOnlyWithoutOtherHazards() {
        // 鈍足スキップ時だけは座標不変の停止条件から除外し、最小間隔ガード前提で継続可
        assertFalse("鈍足スキップ単独なら座標不変でも停止しないこと",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 5, 5,
                        false, false, 0, false, true));

        // ただし鈍足スキップ中でも睡眠・麻痺・混乱・吸着・ゲームオーバー・フロア変化時は停止する
        assertTrue("鈍足スキップ中に行動不能になったら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 5, 5,
                        true, false, 0, false, true));
        assertTrue("鈍足スキップ中に混乱になったら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 5, 5,
                        false, true, 0, false, true));
        assertTrue("鈍足スキップ中に吸着したら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, false, 1, 1, 5, 5, 5, 5,
                        false, false, 1, false, true));
        assertTrue("鈍足スキップ中にゲームオーバーになったら停止すること",
                MallScreen.shouldStopHoldMoveAfterStep(
                        true, true, 1, 1, 5, 5, 5, 5,
                        false, false, 0, false, true));
    }

    @Test
    public void updateHoldMoveSlowSkipRespectsMinIntervalAndContinues() {
        MallScreen screen = createOpenFloorScreen();
        screen.playerStatus.apply(StatusEffect.Kind.SLOW, 6, false);
        // 1回目の consumeSpeedTurn() は true（行動）なので1歩動かして次のスキップターンを準備する
        assertTrue(screen.tryMove(1, 0));
        assertEquals(6, screen.playerX);
        screen.playerRx = screen.playerX;
        screen.playerRy = screen.playerY;
        int turnBefore = screen.turn;

        // 右キー長押し開始（1フレーム目は方向記録とタイマーリセット）
        screen.heldKeys.add(Integer.valueOf(Input.Keys.RIGHT));
        screen.updateHoldMove(1f / 60f);
        assertEquals("方向初回フレームではターン消費しないこと", turnBefore, screen.turn);

        // 最小間隔未満（10フレーム = 約0.167秒）は remain==0 でも発火しないこと
        for (int i = 0; i < 10; i++) {
            screen.updateHoldMove(1f / 60f);
        }
        assertEquals("最小間隔未満では鈍足スキップも発火しないこと", turnBefore, screen.turn);
        assertFalse("最小間隔待機中はブロックされないこと", screen.holdMoveBlocked);

        // 初回は最小間隔に到達してもまだ発火せず、初回ディレイ到達で初めて発火する（Issue #560）
        screen.updateHoldMove(MallScreen.HOLD_MOVE_MIN_INTERVAL - (10f / 60f));
        assertEquals("初回は最小間隔到達だけでは発火しないこと", turnBefore, screen.turn);
        screen.updateHoldMove(MallScreen.HOLD_MOVE_INITIAL_DELAY - MallScreen.HOLD_MOVE_MIN_INTERVAL);
        assertEquals("鈍足スキップで1ターンだけ進むこと", turnBefore + 1, screen.turn);
        assertEquals("スキップターンなので座標は変わらないこと", 6, screen.playerX);
        assertFalse("鈍足スキップでは holdMoveBlocked にならないこと", screen.holdMoveBlocked);

        // 直後の複数フレーム（最小間隔未満）で毎フレーム連射しないこと
        for (int i = 0; i < 10; i++) {
            screen.updateHoldMove(1f / 60f);
        }
        assertEquals("スキップ直後も最小間隔未満では連射しないこと", turnBefore + 1, screen.turn);

        // 再度最小間隔到達で次の行動ターンが実行され、1マス前進できること
        screen.updateHoldMove(MallScreen.HOLD_MOVE_MIN_INTERVAL);
        assertEquals("次の行動ターンで1マス前進すること", 7, screen.playerX);
        assertEquals(turnBefore + 2, screen.turn);
        assertFalse("通常前進後もブロックされないこと", screen.holdMoveBlocked);
    }

    @Test
    public void updateHoldMoveStopsOnAdhesiveSleepParalysisConfusionAndWarp() {
        // 1) 吸着床を踏んだ直後に停止し、60FPSで連射しないこと
        MallScreen adhesiveScreen = createOpenFloorScreen();
        Floor.Gimmick adhesive = new Floor.Gimmick(Floor.GimmickKind.ADHESIVE, 6, 5);
        adhesiveScreen.floor.gimmicks.add(adhesive);
        adhesiveScreen.heldKeys.add(Integer.valueOf(Input.Keys.RIGHT));
        adhesiveScreen.updateHoldMove(1f / 60f); // 方向登録
        adhesiveScreen.updateHoldMove(MallScreen.HOLD_MOVE_INITIAL_DELAY); // (6,5)の吸着床を踏む
        assertEquals(6, adhesiveScreen.playerX);
        assertTrue("吸着床にハマること", adhesiveScreen.playerStuckStage > 0);
        assertTrue("吸着床を踏んだ直後に holdMoveBlocked になること", adhesiveScreen.holdMoveBlocked);
        int turnAfterAdhesive = adhesiveScreen.turn;
        for (int i = 0; i < 60; i++) {
            adhesiveScreen.updateHoldMove(1f / 60f);
        }
        assertEquals("吸着後に押し続けてもターン暴走しないこと", turnAfterAdhesive, adhesiveScreen.turn);

        // 2) 睡眠・麻痺・混乱中は長押しが即ブロックされターン消費しないこと
        StatusEffect.Kind[] blockingStatuses = {
                StatusEffect.Kind.SLEEP,
                StatusEffect.Kind.PARALYSIS,
                StatusEffect.Kind.CONFUSION
        };
        for (StatusEffect.Kind kind : blockingStatuses) {
            MallScreen s = createOpenFloorScreen();
            s.playerStatus.apply(kind, 5, false);
            s.heldKeys.add(Integer.valueOf(Input.Keys.RIGHT));
            s.updateHoldMove(1f / 60f); // 方向登録
            for (int i = 0; i < 30; i++) {
                s.updateHoldMove(1f / 60f);
            }
            assertTrue(kind + "中は holdMoveBlocked になること", s.holdMoveBlocked);
            assertEquals(kind + "中は長押しでターンが進まないこと", 0, s.turn);
        }

        // 3) ワープ床を踏んだ直後に remain==0 でも停止し、着地先で1歩踏み出さないこと
        MallScreen warpScreen = createOpenFloorScreen();
        Floor.Gimmick warp = new Floor.Gimmick(Floor.GimmickKind.WARP_ONEWAY, 6, 5);
        warp.linkX = 10;
        warp.linkY = 8;
        warpScreen.floor.gimmicks.add(warp);
        warpScreen.heldKeys.add(Integer.valueOf(Input.Keys.RIGHT));
        warpScreen.updateHoldMove(1f / 60f); // 方向登録
        warpScreen.updateHoldMove(MallScreen.HOLD_MOVE_INITIAL_DELAY); // (6,5)のワープ床を踏む
        assertEquals(10, warpScreen.playerX);
        assertEquals(8, warpScreen.playerY);
        assertTrue("ワープ直後に holdMoveBlocked になること", warpScreen.holdMoveBlocked);
        int turnAfterWarp = warpScreen.turn;
        for (int i = 0; i < 60; i++) {
            warpScreen.updateHoldMove(1f / 60f);
        }
        assertEquals("ワープ後に押し続けても着地先で進まないこと", 10, warpScreen.playerX);
        assertEquals("ワープ後に押し続けてもターンが進まないこと", turnAfterWarp, warpScreen.turn);
    }
}
