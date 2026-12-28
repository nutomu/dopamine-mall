package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 転売ヤー画面の見やすさ・カスタム屋テイスト統一（Issue #497）のレイアウト・文言・実装整合テスト。
 */
public class ResellerUiLayoutTest {

    @After
    public void tearDown() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    private static String readRepoFile(String relPath) throws Exception {
        Path p = Paths.get(relPath);
        if (!Files.exists(p)) {
            p = Paths.get("core", relPath);
        }
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test
    public void depositRowsFitBetweenFeeHeaderAndDetailBox() {
        float[] g = MallOverlayRenderer.computeCustomShopPanelGeometry(640f, 360f, new float[4]);
        float y0 = g[1];
        float panelH = g[3];
        float detailBoxH = 122f;
        float detailBoxBottom = y0 - panelH + MallOverlayRenderer.CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM + 12f;
        float detailBoxTop = detailBoxBottom + detailBoxH;

        float firstRowBottom = MallOverlayRenderer.resellerDepositRowY(y0, 0);
        float firstRowTop = firstRowBottom + MallOverlayRenderer.RESELLER_LIST_ROW_H;
        float lastRowBottom = MallOverlayRenderer.resellerDepositRowY(
                y0, MallOverlayRenderer.RESELLER_DEPOSIT_VISIBLE_ROWS - 1);

        assertTrue("先頭行の上端は費用・定価エリア（y0 - 128）より下にあること", firstRowTop <= y0 - 128f);
        assertTrue("末尾行の下端は詳細枠の上端より上にあること", lastRowBottom > detailBoxTop);
        assertEquals("行間はRESELLER_LIST_ROW_Hで一定",
                MallOverlayRenderer.RESELLER_LIST_ROW_H,
                firstRowBottom - MallOverlayRenderer.resellerDepositRowY(y0, 1),
                0.001f);
    }

    @Test
    public void historyStaircaseIndentIncreasesAndStaysInsidePanel() {
        float[] g = MallOverlayRenderer.computeCustomShopPanelGeometry(640f, 360f, new float[4]);
        float x0 = g[0];
        float panelW = g[2];
        float xStep0 = MallOverlayRenderer.resellerHistoryStepX(x0, panelW, 0);
        float xStep1 = MallOverlayRenderer.resellerHistoryStepX(x0, panelW, 1);
        float xStep2 = MallOverlayRenderer.resellerHistoryStepX(x0, panelW, 2);
        float xStep3 = MallOverlayRenderer.resellerHistoryStepX(x0, panelW, 3);
        float xExtreme = MallOverlayRenderer.resellerHistoryStepX(x0, panelW, 50);

        assertTrue("階段状インデントが1段ごとに右へずれること",
                xStep0 < xStep1 && xStep1 < xStep2 && xStep2 < xStep3);
        assertEquals(MallOverlayRenderer.RESELLER_HISTORY_STEP_X, xStep1 - xStep0, 0.001f);
        assertTrue("極端に多い段数でも右端余白200px以上を残してクランプされること",
                xExtreme <= x0 + panelW - MallOverlayRenderer.MENU_PAD_X - 200f + 0.001f);
    }

    @Test
    public void resellerUiLocalizationKeysPresentInJaAndEn() {
        String[] keys = new String[] {
            "npc.trader_name", "npc.trader_desc", "npc.claim_title",
            "npc.claim_deposited", "npc.claim_history_label", "npc.claim_result",
            "npc.claim_action", "npc.footer_deposit", "npc.footer_claim",
            "npc.claim_inv_full_hold", "npc.claim_max_carry_hold", "npc.claim_make_room_hint",
            "npc.dialog.trader_deposit", "npc.dialog.trader_claim"
        };
        for (Localization.Language lang : Localization.Language.values()) {
            Localization.setLanguage(lang);
            for (String key : keys) {
                String val = Localization.t(key);
                assertFalse("空でないこと: " + lang + " / " + key, val == null || val.trim().isEmpty());
                assertFalse("未定義キーでないこと: " + lang + " / " + key, val.equals(key));
            }
        }
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("転売ヤー　受取", Localization.t("npc.claim_title", Localization.t("npc.trader_name")));
        assertEquals("どれをあずける？", NpcDialog.textFor(NpcDialog.Stage.TRADER_DEPOSIT));
        assertEquals("交換してきた。受け取ってくれ", NpcDialog.textFor(NpcDialog.Stage.TRADER_CLAIM));
    }

    @Test
    public void rendererAndScreenImplementUnifiedResellerUi() throws Exception {
        String mor = readRepoFile("src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        int cacheStart = mor.indexOf("static final class NpcDepositRenderCache {");
        int depStart = mor.indexOf("void drawNpcDepositMenu(");
        int claimStart = mor.indexOf("void drawNpcClaimMenu(", depStart);
        int customStart = mor.indexOf("void drawCustomShopMenu(", claimStart);
        String cacheBody = cacheStart >= 0 ? mor.substring(cacheStart, depStart) : "";
        String depBody = mor.substring(depStart, claimStart);
        String claimBody = mor.substring(claimStart, customStart);

        assertTrue("預ける画面はカスタム屋と同じ右側パネルを使うこと",
                depBody.contains("customShopPanelGeometry()"));
        assertFalse("預ける画面は所持金・持ち物数ヘッダを表示しないこと",
                depBody.contains("\"npc.header\""));
        assertTrue("預ける画面はタイムセール赤文字＋定価取り消し線を持つこと",
                (depBody.contains("\"custom.sale_inline\"") || cacheBody.contains("\"custom.sale_inline\""))
                        && depBody.contains("strikeW"));
        assertTrue("預ける画面はカスタム屋共通の詳細枠を使うこと",
                depBody.contains("drawCustomDetailBoxShape(") && depBody.contains("drawCustomDetailBoxText("));

        assertTrue("受取画面はカスタム屋と同じ右側パネルを使うこと",
                claimBody.contains("customShopPanelGeometry()"));
        assertTrue("受取画面は階段状インデントと幅省略を使うこと",
                claimBody.contains("resellerHistoryStepX(")
                        && (claimBody.contains("truncateToWidth(") || cacheBody.contains("truncateToWidth(")));
        assertTrue("受取画面は持ち物満杯時の保持案内を持つこと",
                (claimBody.contains("\"npc.claim_inv_full_hold\"") || cacheBody.contains("\"npc.claim_inv_full_hold\""))
                        && (claimBody.contains("\"npc.claim_max_carry_hold\"") || cacheBody.contains("\"npc.claim_max_carry_hold\"")));
        assertTrue("受取画面は下部単独ボタンを共通ヘルパーで描画すること",
                claimBody.contains("customSingleButtonBounds(")
                        && claimBody.contains("drawCustomShopButtonShape(")
                        && claimBody.contains("drawCustomShopButtonLabel("));

        String ms = readRepoFile("src/com/nutomu/dopaminemall/MallScreen.java");
        assertTrue("MallScreenが受取画面へ持ち物空き判定を渡すこと",
                ms.contains("overlayRenderer.drawNpcClaimMenu(order, claimFit)"));
        assertTrue("MallScreenの転売ヤータッチ判定が新パネル・行高さに同期していること",
                ms.contains("MallOverlayRenderer.resellerDepositRowY("));
    }
}
