package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #467 回帰テスト:
 * 1. 跳ね上げ床（{@code LAUNCH}）昇階時に、境界フロア（50F→51F / 80F→81F / 89F→90F）で
 *    {@code addDopamine(DOPAMINE_PER_FLOOR)} が {@code floorNumber++} より先に実行され、
 *    DP200% 到達が突破前の階層帯へ正しく帰属すること。
 * 2. {@code syncAndSaveTitleProgress()} が {@code setImportantMessage()}（金色強調・重要文保護）を
 *    呼び出し、通常メッセージで上書きされず重要メッセージとして扱われること。
 */
public class LaunchAscentAndTitleNotificationTest {

    @Test
    public void launchBoundaryFloor50To51AttributesDp200ToLowerTier() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        float startDp = 190f;
        stats.onFloorEntered(50, startDp);

        // エスカレーター／跳ね上げ床の正しい順序:
        // onFloorCleared(50) -> addDopamine(+20 at 50F) -> floorNumber++ (51) -> onFloorEntered(51)
        stats.onFloorCleared(50, startDp);
        float nextDp = GameRules.clampDopamine(startDp, MallScreen.DOPAMINE_PER_FLOOR);
        assertEquals(200f, nextDp, 0.001f);
        stats.onDopamineChanged(50, nextDp);
        stats.onFloorEntered(51, nextDp);

        assertEquals("50F突破時のDP200%は下層カウンタへ加算されること", 1, stats.lowerDp200Count());
        assertEquals("51F（中層）のDP200%カウンタへ誤加算されないこと", 0, stats.middleDp200Count());
        assertEquals(1, stats.totalDp200Count());
    }

    @Test
    public void launchBoundaryFloor80To81AttributesDp200ToMiddleTier() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        float startDp = 185f;
        stats.onFloorEntered(80, startDp);

        stats.onFloorCleared(80, startDp);
        float nextDp = GameRules.clampDopamine(startDp, MallScreen.DOPAMINE_PER_FLOOR);
        stats.onDopamineChanged(80, nextDp);
        stats.onFloorEntered(81, nextDp);

        assertEquals("80F突破時のDP200%は中層カウンタへ加算されること", 1, stats.middleDp200Count());
        assertEquals(0, stats.infiniteDp200Count());
        assertEquals(1, stats.totalDp200Count());
    }

    @Test
    public void launchBoundaryFloor89To90DoesNotMisattributeToInfiniteTier() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        float startDp = 180f;
        stats.onFloorEntered(89, startDp);

        stats.onFloorCleared(89, startDp);
        float nextDp = GameRules.clampDopamine(startDp, MallScreen.DOPAMINE_PER_FLOOR);
        stats.onDopamineChanged(89, nextDp);
        stats.onFloorEntered(90, nextDp);

        assertEquals("89F突破時のDP200%は無限階層カウンタへ誤加算されないこと", 0, stats.infiniteDp200Count());
        assertEquals("累計DP200%カウンタには加算されること", 1, stats.totalDp200Count());
    }

    @Test
    public void mallScreenLaunchOrderMatchesEscalatorAscent() throws IOException {
        String src = readMallScreenSource();

        int launchStart = src.indexOf("case LAUNCH: {");
        assertTrue("case LAUNCH block should exist in MallScreen.java", launchStart >= 0);
        int launchEnd = src.indexOf("break;", launchStart);
        assertTrue("case LAUNCH block should end with break;", launchEnd > launchStart);
        String launchBlock = src.substring(launchStart, launchEnd);

        int idxCleared = launchBlock.indexOf("onFloorCleared(floorNumber, dopamine);");
        int idxAddDp = launchBlock.indexOf("addDopamine(DOPAMINE_PER_FLOOR);");
        int idxFloorInc = launchBlock.indexOf("floorNumber++;");
        int idxLoad = launchBlock.indexOf("loadFloor();");

        assertTrue("onFloorCleared must appear in case LAUNCH", idxCleared >= 0);
        assertTrue("addDopamine(DOPAMINE_PER_FLOOR) must appear in case LAUNCH", idxAddDp > idxCleared);
        assertTrue("floorNumber++ must appear after addDopamine(DOPAMINE_PER_FLOOR) in case LAUNCH",
                idxFloorInc > idxAddDp);
        assertTrue("loadFloor() must appear after floorNumber++ in case LAUNCH", idxLoad > idxFloorInc);
    }

    @Test
    public void syncAndSaveTitleProgressUsesImportantMessageColorAndProtection() throws IOException {
        String src = readMallScreenSource();

        int syncStart = src.indexOf("private void syncAndSaveTitleProgress(boolean[] titlesBefore)");
        assertTrue("syncAndSaveTitleProgress should exist in MallScreen.java", syncStart >= 0);
        int syncEnd = src.indexOf("private void recordTitleGoldGained(", syncStart);
        assertTrue("syncAndSaveTitleProgress end marker should exist", syncEnd > syncStart);
        String syncBody = src.substring(syncStart, syncEnd);

        assertTrue("syncAndSaveTitleProgress must call setImportantMessage",
                syncBody.contains("setImportantMessage(Localization.t(\"enc.title_unlocked_msg\", title.label()))"));
        assertFalse("syncAndSaveTitleProgress must not call normal setMessage",
                syncBody.contains("setMessage("));

        // 重要メッセージ（金色）として表示・ログ記録され、直後の通常メッセージから保護されること
        NotificationBanner banner = new NotificationBanner();
        MessageLog log = new MessageLog();
        String titleMsg = Localization.t("enc.title_unlocked_msg", Encyclopedia.Title.values()[1].label());

        boolean shown = banner.showStatus(titleMsg,
                NotificationBanner.IMPORTANT_R,
                NotificationBanner.IMPORTANT_G,
                NotificationBanner.IMPORTANT_B);
        assertTrue("称号解放メッセージがバナーへ表示されること", shown);
        log.add(10, titleMsg,
                NotificationBanner.IMPORTANT_R,
                NotificationBanner.IMPORTANT_G,
                NotificationBanner.IMPORTANT_B);

        assertEquals(titleMsg, banner.statusMessage());
        assertEquals(NotificationBanner.IMPORTANT_R, banner.statusAccentR(), 0.0001f);
        assertEquals(NotificationBanner.IMPORTANT_G, banner.statusAccentG(), 0.0001f);
        assertEquals(NotificationBanner.IMPORTANT_B, banner.statusAccentB(), 0.0001f);
        assertTrue("金色指定が重要メッセージとして判定されること",
                NotificationBanner.isImportantMessage(titleMsg,
                        NotificationBanner.IMPORTANT_R,
                        NotificationBanner.IMPORTANT_G,
                        NotificationBanner.IMPORTANT_B));

        MessageLog.Entry entry = log.get(log.size() - 1);
        assertEquals(titleMsg, entry.text);
        assertEquals(NotificationBanner.IMPORTANT_R, entry.r, 0.0001f);
        assertEquals(NotificationBanner.IMPORTANT_G, entry.g, 0.0001f);
        assertEquals(NotificationBanner.IMPORTANT_B, entry.b, 0.0001f);
    }

    private static String readMallScreenSource() throws IOException {
        File cwd = new File(".").getCanonicalFile();
        File candidate = new File(cwd, "core/src/com/nutomu/dopaminemall/MallScreen.java");
        if (!candidate.isFile()) {
            candidate = new File(cwd, "src/com/nutomu/dopaminemall/MallScreen.java");
        }
        if (!candidate.isFile() && cwd.getParentFile() != null) {
            candidate = new File(cwd.getParentFile(), "core/src/com/nutomu/dopaminemall/MallScreen.java");
        }
        assertTrue("MallScreen.java should be locatable", candidate.isFile());
        return new String(Files.readAllBytes(candidate.toPath()), StandardCharsets.UTF_8);
    }
}
