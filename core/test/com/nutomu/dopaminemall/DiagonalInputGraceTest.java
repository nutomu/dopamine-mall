package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #706（ゲームパッド斜め入力で2歩進む問題の修正：core側斜め合成猶予）の回帰テスト。
 * 完全同時、1〜2フレームずれ、スティック軸ずれ相当、単方向タップ、長押し継続、
 * 反対方向同時押し、R1アシスト、ポーズ／修飾キーキャンセルを検証する。
 */
public class DiagonalInputGraceTest {

    private static MallScreen createOpenFloorScreen() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20261229L);
        screen.enemies.clear();
        screen.floor.gimmicks.clear();
        screen.floor.gimmickAt(0, 0);
        screen.floor.carts.clear();
        screen.depositNpcs.reset();
        int w = screen.floor.w;
        int h = screen.floor.h;
        for (int y = 2; y < Math.min(h - 2, 14); y++) {
            for (int x = 2; x < Math.min(w - 2, 16); x++) {
                screen.floor.tiles[x][y] = Floor.Tile.FLOOR;
                screen.floor.slippery[x][y] = false;
            }
        }
        screen.floor.stairX = 1;
        screen.floor.stairY = 1;
        screen.floor.escX = 1;
        screen.floor.escY = 1;
        screen.playerX = 7;
        screen.playerY = 7;
        screen.playerRx = 7f;
        screen.playerRy = 7f;
        screen.playerStuckStage = 0;
        screen.playerStatus.clearAll();
        screen.turn = 0;
        return screen;
    }

    /** 描画補間を目標位置へ追いつかせつつ、入力更新を1フレーム進める。 */
    private static void advanceFrame(MallScreen screen, float delta) {
        screen.tickHeldInputForTest(delta);
        screen.playerRx = screen.playerX;
        screen.playerRy = screen.playerY;
    }

    @Test
    public void sameFrameTwoKeyDownMovesExactlyOneDiagonalStep() {
        // Web Gamepad ブリッジが同フレームで keydown(UP) -> keydown(RIGHT) を連続発火する再現
        MallScreen screen = createOpenFloorScreen();

        assertTrue(screen.keyDown(Input.Keys.UP));
        assertEquals("1キー目直後は猶予中で未移動であること", 7, screen.playerX);
        assertEquals(7, screen.playerY);
        assertTrue(screen.pendingCardinalActive);

        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        assertFalse("2キー目で斜め確定し猶予が解除されること", screen.pendingCardinalActive);
        assertEquals("斜め右上へ1歩のみ移動すること", 8, screen.playerX);
        assertEquals(6, screen.playerY);
        assertEquals("1ターンだけ進むこと", 1, screen.turn);
        assertTrue("bufferedMoves に2歩目が積まれないこと", screen.bufferedMoves.isEmpty());

        // 離しても追加移動しないこと
        screen.keyUp(Input.Keys.UP);
        screen.keyUp(Input.Keys.RIGHT);
        advanceFrame(screen, 0.05f);
        assertEquals(8, screen.playerX);
        assertEquals(6, screen.playerY);
        assertEquals(1, screen.turn);
    }

    @Test
    public void staggeredOneToTwoFrameDiagonalMovesExactlyOneStep() {
        // 十字キーで1〜2フレーム（32ms < 35ms）ずれて2方向目が入る再現
        MallScreen screen = createOpenFloorScreen();

        assertTrue(screen.keyDown(Input.Keys.DOWN));
        advanceFrame(screen, 1f / 60f);
        advanceFrame(screen, 1f / 60f);
        assertEquals("2フレーム（約33.3ms）時点ではまだ単方向確定前であること", 7, screen.playerX);
        assertEquals(7, screen.playerY);

        assertTrue(screen.keyDown(Input.Keys.LEFT));
        assertEquals("斜め左下へ1歩のみ移動すること", 6, screen.playerX);
        assertEquals(8, screen.playerY);
        assertEquals(1, screen.turn);
        assertTrue("bufferedMoves に2歩目が積まれないこと", screen.bufferedMoves.isEmpty());

        // 離すタイミングが1フレームずれても2歩目が出ないこと
        screen.keyUp(Input.Keys.DOWN);
        advanceFrame(screen, 1f / 60f);
        screen.keyUp(Input.Keys.LEFT);
        advanceFrame(screen, 0.05f);
        assertEquals(6, screen.playerX);
        assertEquals(8, screen.playerY);
        assertEquals(1, screen.turn);
    }

    @Test
    public void analogStickAxisSkewMovesExactlyOneDiagonalStep() {
        // アナログスティックを斜めに倒し、X軸→20ms後にY軸が閾値を超え、短時間で離す再現
        MallScreen screen = createOpenFloorScreen();

        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        screen.tickHeldInputForTest(0.020f);
        assertEquals(7, screen.playerX);
        assertEquals(7, screen.playerY);

        assertTrue(screen.keyDown(Input.Keys.DOWN));
        assertEquals("斜め右下へ1歩のみ移動すること", 8, screen.playerX);
        assertEquals(8, screen.playerY);
        assertEquals(1, screen.turn);
        assertTrue(screen.bufferedMoves.isEmpty());

        // 初回ディレイ（0.40s）未満の滞在（0.18s）後に離す → 2歩目が出ないこと
        for (int i = 0; i < 10; i++) {
            advanceFrame(screen, 0.018f);
        }
        screen.keyUp(Input.Keys.RIGHT);
        screen.keyUp(Input.Keys.DOWN);
        assertEquals(8, screen.playerX);
        assertEquals(8, screen.playerY);
        assertEquals(1, screen.turn);
    }

    @Test
    public void quickSingleDirectionTapReleasesWithinGraceStillMovesOneStep() {
        // 猶予時間（35ms）以内に離された単方向タップが消えずに1歩進むこと
        MallScreen screen = createOpenFloorScreen();

        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        screen.tickHeldInputForTest(0.016f);
        assertEquals("猶予中はまだ未移動であること", 7, screen.playerX);

        screen.keyUp(Input.Keys.RIGHT);
        assertFalse("離した時点で保留が解消されること", screen.pendingCardinalActive);
        assertEquals("単方向タップが消えず右へ1歩進むこと", 8, screen.playerX);
        assertEquals(7, screen.playerY);
        assertEquals(1, screen.turn);

        // その後フレームが進んでも2歩目が出ないこと
        advanceFrame(screen, 0.10f);
        assertEquals(8, screen.playerX);
        assertEquals(1, screen.turn);
    }

    @Test
    public void sustainedHoldMoveDoesNotDoubleDelayWithGraceWindow() {
        // 単方向長押しで猶予時間と HOLD_MOVE_INITIAL_DELAY が二重加算されないこと
        MallScreen screen = createOpenFloorScreen();

        assertTrue(screen.keyDown(Input.Keys.RIGHT));
        // 3フレーム（約50ms >= 35ms）で1歩目が確定
        float dt = 1f / 60f;
        advanceFrame(screen, dt);
        advanceFrame(screen, dt);
        assertEquals(7, screen.playerX);
        advanceFrame(screen, dt);
        assertEquals("猶予満了で1歩目が確定すること", 8, screen.playerX);
        assertEquals(1, screen.turn);

        // 残り (HOLD_MOVE_INITIAL_DELAY - DIAGONAL_GRACE_TIME) だけ押し続ければ2歩目が出る
        // （猶予と初回ディレイが二重に加算されないこと）
        float remainingToSecondStep = MallScreen.HOLD_MOVE_INITIAL_DELAY - MallScreen.DIAGONAL_GRACE_TIME;
        advanceFrame(screen, remainingToSecondStep - 0.02f);
        assertEquals("初回ディレイ到達前は2歩目が出ないこと", 8, screen.playerX);

        advanceFrame(screen, 0.025f);
        assertEquals("合計約0.40sで2歩目が出ること（二重遅延なし）", 9, screen.playerX);
        assertEquals(2, screen.turn);
        assertTrue(screen.holdMoveRepeating);

        // 3歩目は HOLD_MOVE_MIN_INTERVAL で出る
        advanceFrame(screen, MallScreen.HOLD_MOVE_MIN_INTERVAL);
        assertEquals("3歩目は最小間隔で連続移動すること", 10, screen.playerX);
        assertEquals(3, screen.turn);
    }

    @Test
    public void oppositeKeysDuringGraceCancelConsistentWithHeldDirection() {
        // 猶予中に反対方向キーが押された場合、heldDirection() の仕様どおり相殺され移動しないこと
        MallScreen screen = createOpenFloorScreen();

        assertTrue(screen.keyDown(Input.Keys.LEFT));
        screen.keyDown(Input.Keys.RIGHT);
        advanceFrame(screen, MallScreen.DIAGONAL_GRACE_TIME + 0.01f);
        assertEquals("反対方向同時押し中は移動しないこと", 7, screen.playerX);
        assertEquals(7, screen.playerY);
        assertEquals(0, screen.turn);

        // 猶予中に反対方向→片方を離した場合は残った方向へ1歩進むこと
        screen.keyUp(Input.Keys.LEFT);
        screen.keyUp(Input.Keys.RIGHT);
        assertTrue(screen.keyDown(Input.Keys.LEFT));
        screen.keyDown(Input.Keys.RIGHT);
        screen.keyUp(Input.Keys.LEFT);
        advanceFrame(screen, MallScreen.DIAGONAL_GRACE_TIME + 0.01f);
        assertEquals("残ったRIGHT方向へ1歩進むこと", 8, screen.playerX);
        assertEquals(7, screen.playerY);
        assertEquals(1, screen.turn);
    }

    @Test
    public void r1AssistBlocksCardinalAndAllowsImmediateDiagonal() {
        MallScreen screen = createOpenFloorScreen();

        screen.keyDown(Input.Keys.BUTTON_R1);
        screen.keyDown(Input.Keys.UP);
        assertFalse("R1押下中は単方向保留も立たないこと", screen.pendingCardinalActive);
        advanceFrame(screen, MallScreen.DIAGONAL_GRACE_TIME + 0.02f);
        assertEquals(7, screen.playerX);
        assertEquals(7, screen.playerY);

        screen.keyDown(Input.Keys.LEFT);
        assertEquals("R1＋2方向で即座に斜め1歩進むこと", 6, screen.playerX);
        assertEquals(6, screen.playerY);
        assertEquals(1, screen.turn);
    }

    @Test
    public void pauseAndModifierKeysCancelPendingCardinalMove() {
        // 猶予中の pause() で保留が消え、復帰後に誤移動しないこと
        MallScreen screen = createOpenFloorScreen();
        assertTrue(screen.keyDown(Input.Keys.UP));
        assertTrue(screen.pendingCardinalActive);
        screen.pause();
        assertFalse(screen.pendingCardinalActive);
        advanceFrame(screen, 0.10f);
        assertEquals(7, screen.playerX);
        assertEquals(7, screen.playerY);

        // 猶予中にB（ダッシュ修飾）を押した場合、通常1歩が誤発火しないこと
        assertTrue(screen.keyDown(Input.Keys.UP));
        assertTrue(screen.pendingCardinalActive);
        screen.keyDown(Input.Keys.BUTTON_B);
        assertFalse("B押下で保留がキャンセルされること", screen.pendingCardinalActive);
        screen.keyUp(Input.Keys.UP);
        assertEquals("離しても通常1歩が誤発火しないこと", 7, screen.playerY);
    }
}
