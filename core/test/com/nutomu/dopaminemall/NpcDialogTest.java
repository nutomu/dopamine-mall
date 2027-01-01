package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #291（NPC表示を会話バー＋メニュー同時表示にする）の単体テスト。
 * <ul>
 *   <li>カスタム屋・転売ヤーの選択段階ごとの台詞遷移とローカライズ</li>
 *   <li>完了時の一言台詞タイマーの保持・フェードアウト・自動消去</li>
 *   <li>スプラッシュアートパスと未定義種別の安全なnull返却</li>
 *   <li>会話バー＋右側同時表示メニューのレイアウト非重複・色定数（D1白バー＋N3濃グレー）</li>
 * </ul>
 */
public class NpcDialogTest {

    @After
    public void resetLang() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void customShopStageTransitionsFollowSelectionSteps() {
        assertEquals(NpcDialog.Stage.CUSTOM_BASE,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.BLACKSMITH, false, 0, false));
        assertEquals(NpcDialog.Stage.CUSTOM_MATERIAL,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.BLACKSMITH, false, 1, false));
        assertEquals(NpcDialog.Stage.CUSTOM_PREVIEW,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.BLACKSMITH, false, 2, false));
        assertEquals(NpcDialog.Stage.CUSTOM_REPAIR_DONE,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.BLACKSMITH, false, 0, true));
        // ステップ1・2では修理直後フラグより現在ステップの台詞が優先される
        assertEquals(NpcDialog.Stage.CUSTOM_MATERIAL,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.BLACKSMITH, false, 1, true));
        assertEquals(NpcDialog.Stage.CUSTOM_PREVIEW,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.BLACKSMITH, false, 2, true));
    }

    @Test
    public void traderStageTransitionsCoverDepositAndClaim() {
        assertEquals(NpcDialog.Stage.TRADER_DEPOSIT,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.TRADER, false, 0, false));
        assertEquals(NpcDialog.Stage.TRADER_CLAIM,
                NpcDialog.resolveMenuStage(DepositNpc.NpcKind.TRADER, true, 0, false));
    }

    @Test
    public void allStageLinesAreLocalizedAndDistinctPerStep() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("どれをカスタムする？", NpcDialog.textFor(NpcDialog.Stage.CUSTOM_BASE));
        assertEquals("くっつけるアイテムはどれにする？", NpcDialog.textFor(NpcDialog.Stage.CUSTOM_MATERIAL));
        assertEquals("これでいい？", NpcDialog.textFor(NpcDialog.Stage.CUSTOM_PREVIEW));
        assertEquals("いい仕上がりだ", NpcDialog.textFor(NpcDialog.Stage.CUSTOM_DONE));
        assertEquals("今回は上出来だ", NpcDialog.textFor(NpcDialog.Stage.CUSTOM_DONE_GOOD));
        assertEquals("とびきりの出来だ！", NpcDialog.textFor(NpcDialog.Stage.CUSTOM_DONE_GREAT));
        assertEquals("神業の逸品だ！！", NpcDialog.textFor(NpcDialog.Stage.CUSTOM_DONE_MIRACLE));
        assertEquals("また後で会おうぜ", NpcDialog.textFor(NpcDialog.Stage.TRADER_DEPOSIT_DONE));
        assertEquals(NpcDialog.Stage.CUSTOM_DONE, NpcDialog.stageForCustomDone(CustomShop.EnhanceBonusTier.NONE));
        assertEquals(NpcDialog.Stage.CUSTOM_DONE_GOOD, NpcDialog.stageForCustomDone(CustomShop.EnhanceBonusTier.GOOD));
        assertEquals(NpcDialog.Stage.CUSTOM_DONE_GREAT, NpcDialog.stageForCustomDone(CustomShop.EnhanceBonusTier.GREAT));
        assertEquals(NpcDialog.Stage.CUSTOM_DONE_MIRACLE, NpcDialog.stageForCustomDone(CustomShop.EnhanceBonusTier.MIRACLE));

        for (NpcDialog.Stage stage : NpcDialog.Stage.values()) {
            String ja = NpcDialog.textFor(stage);
            assertFalse("JA line must not be blank for " + stage, ja.trim().isEmpty());
            assertNotEquals("JA line must not fall back to key for " + stage, stage.textKey, ja);
        }

        Localization.setLanguage(Localization.Language.ENGLISH);
        assertEquals("Catch you later.", NpcDialog.textFor(NpcDialog.Stage.TRADER_DEPOSIT_DONE));
        for (NpcDialog.Stage stage : NpcDialog.Stage.values()) {
            String en = NpcDialog.textFor(stage);
            assertFalse("EN line must not be blank for " + stage, en.trim().isEmpty());
            assertNotEquals("EN line must not fall back to key for " + stage, stage.textKey, en);
        }
        assertNotEquals(
                NpcDialog.textFor(NpcDialog.Stage.CUSTOM_BASE),
                NpcDialog.textFor(NpcDialog.Stage.CUSTOM_MATERIAL));
        assertNotEquals(
                NpcDialog.textFor(NpcDialog.Stage.CUSTOM_MATERIAL),
                NpcDialog.textFor(NpcDialog.Stage.CUSTOM_PREVIEW));
        assertNotEquals(
                NpcDialog.textFor(NpcDialog.Stage.TRADER_DEPOSIT),
                NpcDialog.textFor(NpcDialog.Stage.TRADER_CLAIM));
    }

    @Test
    public void splashPathMappingMatchesNpcAssets() {
        assertEquals("splash/npc_custom_shop.png",
                NpcDialog.splashPathFor(DepositNpc.NpcKind.BLACKSMITH));
        assertEquals("splash/npc_reseller.png",
                NpcDialog.splashPathFor(DepositNpc.NpcKind.TRADER));
        assertEquals("splash/npc_receptionist.png",
                NpcDialog.RECEPTIONIST_SPLASH_PATH);
        assertNull(NpcDialog.splashPathFor(null));
    }

    @Test
    public void doneOneLinerHoldsThenFadesOutAndClears() {
        NpcDialog dialog = new NpcDialog();
        assertFalse(dialog.isDoneShowing());
        assertEquals(0f, dialog.doneAlpha(), 0.0001f);

        dialog.triggerDone(DepositNpc.NpcKind.BLACKSMITH, NpcDialog.Stage.CUSTOM_DONE);
        assertTrue(dialog.isDoneShowing());
        assertEquals(DepositNpc.NpcKind.BLACKSMITH, dialog.doneKind());
        assertEquals(NpcDialog.Stage.CUSTOM_DONE, dialog.doneStage());
        assertEquals(1f, dialog.doneAlpha(), 0.0001f);

        dialog.update(NpcDialog.DONE_HOLD_SECONDS * 0.5f);
        assertTrue(dialog.isDoneShowing());
        assertEquals(1f, dialog.doneAlpha(), 0.0001f);

        dialog.update(NpcDialog.DONE_HOLD_SECONDS * 0.5f + NpcDialog.DONE_FADE_OUT_SECONDS * 0.5f);
        assertTrue(dialog.isDoneShowing());
        assertEquals(0.5f, dialog.doneAlpha(), 0.05f);

        dialog.update(NpcDialog.DONE_FADE_OUT_SECONDS);
        assertFalse(dialog.isDoneShowing());
        assertNull(dialog.doneKind());
        assertNull(dialog.doneStage());
        assertEquals(0f, dialog.doneAlpha(), 0.0001f);
    }

    @Test
    public void npcDialogBarStyleMatchesStoryD1N3Constants() {
        assertEquals(MallOverlayRenderer.STORY_BAR_H, MallOverlayRenderer.NPC_DIALOG_BAR_H, 0.01f);
        assertEquals(0xFFFFFF, MallOverlayRenderer.NPC_DIALOG_BAR_RGB);
        assertEquals(0x55565E, MallOverlayRenderer.NPC_DIALOG_NAME_RGB);
        assertEquals(0x1C1C22, MallOverlayRenderer.NPC_DIALOG_BODY_RGB);
    }

    @Test
    public void npcMenuGeometrySitsRightOfBustAndAboveWhiteBar() {
        float camX = MallScreen.VIEW_W / 2f;
        float camY = MallScreen.VIEW_H / 2f;
        float viewLeft = 0f;
        float viewBottom = 0f;
        float bustRight = viewLeft + MallOverlayRenderer.NPC_DIALOG_BUST_X
                + MallOverlayRenderer.NPC_DIALOG_BUST_MAX_W;
        float barTop = viewBottom + MallOverlayRenderer.NPC_DIALOG_BAR_H;
        float[] geom = new float[5];

        for (int rows = 1; rows <= MallOverlayRenderer.NPC_DEPOSIT_MAX_ROWS; rows++) {
            MallOverlayRenderer.computeNpcMenuGeometry(camX, camY, rows, geom);
            float x0 = geom[0];
            float y0 = geom[1];
            float panelW = geom[2];
            float panelH = geom[3];
            assertTrue("Menu must not overlap left bust for rows=" + rows, x0 >= bustRight);
            assertTrue("Menu must stay inside right screen edge for rows=" + rows,
                    x0 + panelW <= viewLeft + MallScreen.VIEW_W);
            assertTrue("Menu bottom must stay above white bar for rows=" + rows,
                    y0 - panelH >= barTop);
            assertTrue("Menu top must stay inside top screen edge for rows=" + rows,
                    y0 <= viewBottom + MallScreen.VIEW_H);

            // Issue #486: 説明フッター付きでも立ち絵・白バー・画面端に収まること
            MallOverlayRenderer.computeNpcMenuGeometry(camX, camY, rows, true, geom);
            float fx0 = geom[0];
            float fy0 = geom[1];
            float fPanelW = geom[2];
            float fPanelH = geom[3];
            float fLineH = geom[4];
            assertTrue("Footer menu must not overlap left bust for rows=" + rows, fx0 >= bustRight);
            assertTrue("Footer menu must stay inside right screen edge for rows=" + rows,
                    fx0 + fPanelW <= viewLeft + MallScreen.VIEW_W);
            assertTrue("Footer menu bottom must stay above white bar for rows=" + rows,
                    fy0 - fPanelH >= barTop);
            assertTrue("Footer menu top must stay inside top screen edge for rows=" + rows,
                    fy0 <= viewBottom + MallScreen.VIEW_H);
            float descDividerY = MallOverlayRenderer.npcMenuDescDividerY(fy0, fLineH, rows);
            float lastRowBaseline = MallOverlayRenderer.npcDepositRowBaseline(fy0, fLineH, rows - 1);
            assertTrue("Description divider must sit below last item row for rows=" + rows,
                    descDividerY < lastRowBaseline);
            assertTrue("Description footer must leave room for 2 lines above panel bottom for rows=" + rows,
                    descDividerY - 42f > fy0 - fPanelH);
        }
    }

    @Test
    public void receptionistDoneOneLinerAndMenuGeometryWorkWithoutOverlap() {
        NpcDialog dialog = new NpcDialog();
        dialog.triggerReceptionistDone(NpcDialog.Stage.RECEPTION_INFO);
        assertTrue(dialog.isDoneShowing());
        assertTrue(dialog.isDoneReceptionist());
        assertNull(dialog.doneKind());
        assertEquals(NpcDialog.Stage.RECEPTION_INFO, dialog.doneStage());
        assertEquals(1f, dialog.doneAlpha(), 0.0001f);

        dialog.update(NpcDialog.doneTotalDuration());
        assertFalse(dialog.isDoneShowing());
        assertFalse(dialog.isDoneReceptionist());
        assertNull(dialog.doneStage());

        float camX = MallScreen.VIEW_W / 2f;
        float camY = MallScreen.VIEW_H / 2f;
        float bustRight = MallOverlayRenderer.NPC_DIALOG_BUST_X
                + MallOverlayRenderer.NPC_DIALOG_BUST_MAX_W;
        float barTop = MallOverlayRenderer.NPC_DIALOG_BAR_H;
        float[] geom = new float[5];
        MallOverlayRenderer.computeInfoDeskMenuGeometry(camX, camY, geom);
        assertTrue("Info desk menu must not overlap left bust", geom[0] >= bustRight);
        assertTrue("Info desk menu must stay inside right screen edge",
                geom[0] + geom[2] <= MallScreen.VIEW_W);
        assertTrue("Info desk menu bottom must stay above white bar",
                geom[1] - geom[3] >= barTop);
        assertTrue("Info desk menu top must stay inside top screen edge",
                geom[1] <= MallScreen.VIEW_H);
    }

    @Test
    public void infoTextUsesLongerHoldAndStripsReceptionistPrefix() {
        assertEquals("このフロアにはアイテムが残り3個あるよ。",
                NpcDialog.stripReceptionistPrefix("受付嬢：このフロアにはアイテムが残り3個あるよ。"));
        assertEquals("There are 3 items left on this floor.",
                NpcDialog.stripReceptionistPrefix("Receptionist: There are 3 items left on this floor."));
        assertEquals("転売ヤーに剣をあずけた。",
                NpcDialog.stripReceptionistPrefix("転売ヤーに剣をあずけた。"));

        NpcDialog dialog = new NpcDialog();
        String msg = "このフロアにはアイテムが残り3個あるよ。";
        dialog.triggerReceptionistInfo(NpcDialog.Stage.RECEPTION_INFO, msg);
        assertTrue(dialog.isDoneShowing());
        assertTrue(dialog.isInfoShowing());
        assertEquals(msg, dialog.doneTextOverride());

        // 一言の保持時間（1.6s）を過ぎても情報文は不透明のまま保持される
        dialog.update(NpcDialog.DONE_HOLD_SECONDS + 0.5f);
        assertTrue(dialog.isInfoShowing());
        assertEquals(1f, dialog.doneAlpha(), 0.0001f);

        // INFO_HOLD_SECONDS + フェード時間経過で自動消去
        dialog.update(NpcDialog.INFO_HOLD_SECONDS + NpcDialog.DONE_FADE_OUT_SECONDS);
        assertFalse(dialog.isDoneShowing());
        assertFalse(dialog.isInfoShowing());
        assertNull(dialog.doneTextOverride());
    }

    @Test
    public void multilineInfoAutoAdvancesAfterHoldAndSupportsManualAdvance() {
        NpcDialog dialog = new NpcDialog();
        dialog.triggerReceptionistInfo(NpcDialog.Stage.RECEPTION_INFO, "1行目\n2行目");
        assertTrue(dialog.hasNextPage());
        assertEquals("1行目", dialog.doneTextOverride());

        // 保持時間未満は1ページ目を不透明のまま保持する
        dialog.update(NpcDialog.INFO_HOLD_SECONDS - 0.1f);
        assertTrue(dialog.isInfoShowing());
        assertEquals(1f, dialog.doneAlpha(), 0.0001f);
        assertEquals("1行目", dialog.doneTextOverride());
        assertTrue(dialog.hasNextPage());

        // 保持時間経過で自動的に2ページ目へ進む（大スパイクでも1ページずつ送って読み飛ばしを防ぐ）
        dialog.update(10f);
        assertTrue(dialog.isInfoShowing());
        assertEquals(1f, dialog.doneAlpha(), 0.0001f);
        assertFalse(dialog.hasNextPage());
        assertEquals("2行目", dialog.doneTextOverride());
        assertFalse(dialog.advancePage());

        // 最終ページは保持時間＋フェードアウト経過で消去される
        dialog.update(NpcDialog.totalDurationFor(NpcDialog.INFO_HOLD_SECONDS));
        assertFalse(dialog.isDoneShowing());

        // 手動 advancePage() による即送りも動作する
        dialog.triggerReceptionistInfo(NpcDialog.Stage.RECEPTION_INFO, "A行\nB行");
        assertTrue(dialog.advancePage());
        assertFalse(dialog.hasNextPage());
        assertEquals("B行", dialog.doneTextOverride());
        dialog.update(NpcDialog.totalDurationFor(NpcDialog.INFO_HOLD_SECONDS));
        assertFalse(dialog.isDoneShowing());
    }

    @Test
    public void customShopSessionPreservesAndClearsDoneStage() {
        CustomShopSession session = new CustomShopSession();
        session.returnToEntry(NpcDialog.Stage.CUSTOM_DONE);
        assertEquals(NpcDialog.Stage.CUSTOM_DONE, session.lastDoneStage());

        session.setEntryCursor(CustomShopSession.ENTRY_REPAIR);
        assertNull(session.lastDoneStage());

        session.returnToEntry(NpcDialog.Stage.CUSTOM_REPAIR_DONE);
        assertEquals(NpcDialog.Stage.CUSTOM_REPAIR_DONE, session.lastDoneStage());
        session.clearLastDoneStage();
        assertNull(session.lastDoneStage());
    }

    @Test
    public void traderDoneDialogShowsNpcLineInsteadOfNarrationOverride() {
        NpcDialog dialog = new NpcDialog();
        dialog.triggerDone(DepositNpc.NpcKind.TRADER, NpcDialog.Stage.TRADER_DEPOSIT_DONE);
        assertTrue(dialog.isDoneShowing());
        assertFalse(dialog.isInfoShowing());
        assertNull(dialog.doneTextOverride());
        assertEquals("また後で会おうぜ", NpcDialog.textFor(NpcDialog.Stage.TRADER_DEPOSIT_DONE));

        dialog.triggerDone(DepositNpc.NpcKind.TRADER, NpcDialog.Stage.TRADER_CLAIM_DONE);
        assertTrue(dialog.isDoneShowing());
        assertFalse(dialog.isInfoShowing());
        assertNull(dialog.doneTextOverride());
        assertEquals(NpcDialog.Stage.TRADER_CLAIM_DONE, dialog.doneStage());
    }
}
