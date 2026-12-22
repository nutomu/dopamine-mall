package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #147 / #176 / #251 / #279（中央オーバーレイ表示・下部枠なしグラデーション＋
 * 最大4行スクロールメッセージ・重要文保護・フェードアウト中復帰・HUD状態アイコン・
 * 施設1行説明および日本語グリフ収録）の単体テスト。
 */
public class NotificationBannerTest {

    @Test
    public void centerBannerLifecycleAndFade() {
        NotificationBanner banner = new NotificationBanner();
        assertFalse(banner.isCenterActive());
        assertEquals(0f, banner.centerAlpha(), 0.0001f);

        banner.showCenter("3F", "テナントフロア");
        assertTrue(banner.isCenterActive());
        assertEquals("3F", banner.centerTitle());
        assertEquals("テナントフロア", banner.centerSubtitle());
        assertEquals(0f, banner.centerAlpha(), 0.0001f);

        // フェードイン途中
        banner.update(NotificationBanner.CENTER_FADE_IN * 0.5f);
        assertEquals(0.5f, banner.centerAlpha(), 0.02f);

        // ホールド区間は完全不透明
        banner.update(0.20f);
        assertEquals(1f, banner.centerAlpha(), 0.0001f);

        // フェードアウト区間へ進める
        for (int i = 0; i < 4; i++) {
            banner.update(0.20f);
        }
        float fadeAlpha = banner.centerAlpha();
        assertTrue("fadeAlpha should be in (0, 1): " + fadeAlpha,
                fadeAlpha > 0f && fadeAlpha < 1f);

        // 1.4秒経過で自動消去
        for (int i = 0; i < 4; i++) {
            banner.update(0.20f);
        }
        assertFalse(banner.isCenterActive());
        assertEquals(0f, banner.centerAlpha(), 0.0001f);
    }

    @Test
    public void statusMessageBoxAppliedAndRecovered() {
        NotificationBanner banner = new NotificationBanner();
        assertFalse(banner.isStatusActive());

        banner.showStatusApplied(StatusEffect.Kind.POISON, "毒になった！");
        assertTrue(banner.isStatusActive());
        assertEquals("毒になった！", banner.statusMessage());
        float[] poisonBorder = NotificationBanner.statusBorderColor(StatusEffect.Kind.POISON);
        assertEquals(poisonBorder[0], banner.statusAccentR(), 0.0001f);
        assertEquals(poisonBorder[1], banner.statusAccentG(), 0.0001f);
        assertEquals(poisonBorder[2], banner.statusAccentB(), 0.0001f);

        banner.update(0.25f);
        assertEquals(1f, banner.statusAlpha(), 0.0001f);

        // 回復通知が追加され、ホールドタイマーがリセットされる
        banner.showStatusRecovered("毒が切れた。");
        assertTrue(banner.isStatusActive());
        assertEquals("毒が切れた。", banner.statusMessage());
        assertEquals(NotificationBanner.RECOVERY_G, banner.statusAccentG(), 0.0001f);

        for (int i = 0; i < 15; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
        assertEquals(0f, banner.statusAlpha(), 0.0001f);
    }

    @Test
    public void bottomMessagesExpandUpToFourLinesAndResetAfterFullFadeOut() {
        NotificationBanner banner = new NotificationBanner();
        assertEquals(4, NotificationBanner.MAX_BOTTOM_LINES);
        assertEquals(0f, banner.gradientHeightLines(), 0.0001f);

        // 1行目：最初から4行分確保せず1行分へせり上がる
        banner.showNormal("1行目");
        assertEquals(1, banner.bottomLineCount());
        assertEquals("1行目", banner.bottomLine(0));
        assertEquals(NotificationBanner.NORMAL_R, banner.bottomLineR(0), 0.0001f);
        banner.update(NotificationBanner.SCROLL_DURATION);
        assertEquals(1f, banner.gradientHeightLines(), 0.01f);

        // 2行目：1行目が上へスクロールし、グラデーションも2行分へ
        banner.showImportant("タイムセール開催中！");
        assertEquals(2, banner.bottomLineCount());
        assertEquals("1行目", banner.bottomLine(0));
        assertEquals("タイムセール開催中！", banner.bottomLine(1));
        assertEquals(NotificationBanner.IMPORTANT_G, banner.bottomLineG(1), 0.0001f);
        banner.update(NotificationBanner.SCROLL_DURATION);
        assertEquals(2f, banner.gradientHeightLines(), 0.01f);

        // 3〜4行目：最大4行まで上方向へ伸びる
        assertTrue(banner.showStatusRecovered("HPが20回復した！"));
        assertEquals(3, banner.bottomLineCount());
        banner.update(NotificationBanner.SCROLL_DURATION);
        assertEquals(3f, banner.gradientHeightLines(), 0.01f);

        assertTrue(banner.showNormal("店員に10ダメージ！"));
        assertEquals(4, banner.bottomLineCount());
        assertFalse(banner.hasPendingMessages());
        banner.update(NotificationBanner.SCROLL_DURATION);
        assertEquals(4f, banner.gradientHeightLines(), 0.01f);

        // 完全フェードアウト後はリセットされ、次は1行目から始まる
        for (int i = 0; i < 15; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
        assertEquals(0, banner.bottomLineCount());
        assertEquals(0f, banner.gradientHeightLines(), 0.0001f);

        banner.showNormal("新しいメッセージ");
        assertEquals(1, banner.bottomLineCount());
        assertEquals("新しいメッセージ", banner.bottomLine(0));
        banner.update(NotificationBanner.SCROLL_DURATION);
        assertEquals(1f, banner.gradientHeightLines(), 0.01f);
    }

    @Test
    public void scrollAndFadeAnimationTransitionsForStatesOneThroughEight() {
        NotificationBanner banner = new NotificationBanner();

        // 1. 無表示：グラデーションなし、文字なし
        assertFalse(banner.isStatusActive());
        assertEquals(0f, banner.gradientHeightLines(), 0.0001f);
        assertEquals(0f, banner.statusAlpha(), 0.0001f);

        // 2. 最初の1行：定位置より少し下からフェードインしながら定位置へ収まる
        banner.showNormal("行1");
        assertTrue(banner.lineSlotPosition(0) < 0f);
        assertEquals(0f, banner.lineAlpha(0), 0.0001f);
        banner.update(NotificationBanner.SCROLL_DURATION * 0.5f);
        assertTrue(banner.gradientHeightLines() > 0f && banner.gradientHeightLines() < 1f);
        assertTrue(banner.lineAlpha(0) > 0f && banner.lineAlpha(0) < 1f);
        assertTrue(banner.lineSlotPosition(0) < 0f);
        banner.update(NotificationBanner.SCROLL_DURATION * 0.5f);
        assertEquals(0f, banner.lineSlotPosition(0), 0.001f);
        assertEquals(1f, banner.lineAlpha(0), 0.001f);
        assertEquals(1f, banner.gradientHeightLines(), 0.001f);

        // 3〜4. 2〜4行目：既存行が上にスクロールし、新行が下からフェードイン
        banner.showNormal("行2");
        banner.update(NotificationBanner.SCROLL_DURATION * 0.5f);
        float midSlot0 = banner.lineSlotPosition(0);
        assertTrue("existing line should scroll from 0 to 1, got " + midSlot0,
                midSlot0 > 0f && midSlot0 < 1f);
        assertTrue(banner.lineAlpha(1) > 0f && banner.lineAlpha(1) < 1f);
        banner.update(NotificationBanner.SCROLL_DURATION * 0.5f);
        assertEquals(1f, banner.lineSlotPosition(0), 0.001f);
        assertEquals(0f, banner.lineSlotPosition(1), 0.001f);

        banner.showNormal("行3");
        banner.update(NotificationBanner.SCROLL_DURATION);
        banner.showNormal("行4");
        banner.update(NotificationBanner.SCROLL_DURATION);
        assertEquals(4, banner.bottomLineCount());
        assertFalse(banner.hasExitingLine());

        // 5. 5行目以降：表示窓は4行のまま、最古行が上部フェードゾーンで薄くなりながら消える
        banner.showNormal("行5");
        assertEquals(4, banner.bottomLineCount());
        assertEquals("行2", banner.bottomLine(0));
        assertEquals("行5", banner.bottomLine(3));
        assertTrue(banner.hasExitingLine());
        assertEquals("行1", banner.exitingLine());
        assertEquals(3f, banner.exitingLineSlotPosition(), 0.001f);
        assertEquals(1f, banner.exitingLineAlpha(), 0.001f);

        banner.update(NotificationBanner.SCROLL_DURATION * 0.5f);
        assertTrue(banner.hasExitingLine());
        float exitSlot = banner.exitingLineSlotPosition();
        float exitAlpha = banner.exitingLineAlpha();
        assertTrue("exiting line should rise into top fade zone: " + exitSlot,
                exitSlot > 3f && exitSlot < 4f);
        assertTrue("exiting line should fade out: " + exitAlpha,
                exitAlpha > 0f && exitAlpha < 1f);

        banner.update(NotificationBanner.SCROLL_DURATION * 0.5f);
        assertFalse(banner.hasExitingLine());
        assertEquals(4f, banner.gradientHeightLines(), 0.001f);

        // 6. 落ち着いたら：最後のメッセージから保持時間後に全体フェードアウト開始
        for (int i = 0; i < 9; i++) {
            banner.update(0.25f);
        }
        assertTrue("should enter fade-out after hold duration", banner.isFadingOut());
        banner.update(NotificationBanner.STATUS_FADE_OUT * 0.5f);
        float midFadeAlpha = banner.statusAlpha();
        assertTrue("mid fade alpha should be in (0, 1): " + midFadeAlpha,
                midFadeAlpha > 0f && midFadeAlpha < 1f);

        // 7. フェードアウト中に新行：消さずに消えかけからフェードイン復帰し、新行が下から入ってスクロール継続
        assertTrue(banner.showNormal("行6"));
        assertFalse("should cancel fade-out on new line", banner.isFadingOut());
        assertEquals(4, banner.bottomLineCount());
        assertEquals("行3", banner.bottomLine(0));
        assertEquals("行6", banner.bottomLine(3));
        assertTrue(banner.hasExitingLine());
        assertEquals("行2", banner.exitingLine());
        assertEquals(midFadeAlpha, banner.statusAlpha(), 0.001f);

        banner.update(0.10f);
        assertTrue("containerAlpha should rise back toward 1", banner.statusAlpha() > midFadeAlpha);
        banner.update(0.20f);
        assertEquals(1f, banner.statusAlpha(), 0.001f);

        // 8. 完全に消えた後は初期状態から再開
        for (int i = 0; i < 15; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
        assertEquals(0, banner.bottomLineCount());
        assertTrue(banner.showNormal("再スタート"));
        assertEquals(1, banner.bottomLineCount());
        assertEquals("再スタート", banner.bottomLine(0));
    }

    @Test
    public void consecutiveDuplicateMessagesAreSuppressedWhileActive() {
        NotificationBanner banner = new NotificationBanner();
        assertTrue(banner.showNormal("店員がサボっている。"));
        assertFalse(banner.showNormal("店員がサボっている。"));
        assertEquals(1, banner.bottomLineCount());
        assertFalse(banner.hasPendingMessages());

        // 別メッセージが挟まれば2行目として受理される
        assertTrue(banner.showNormal("スライムに10ダメージ！"));
        assertFalse(banner.showNormal("スライムに10ダメージ！"));
        assertEquals(2, banner.bottomLineCount());

        // 3件目も連続重複を抑制する
        assertTrue(banner.showNormal("スライムを倒した！"));
        assertFalse(banner.showNormal("スライムを倒した！"));
        assertFalse(banner.hasPendingMessages());
        assertEquals(3, banner.bottomLineCount());
        assertEquals("スライムを倒した！", banner.bottomLine(2));

        // 完全にフェードアウトした後なら同じメッセージを再表示できる
        for (int i = 0; i < 15; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
        assertTrue(banner.showNormal("スライムを倒した！"));
        assertEquals(1, banner.bottomLineCount());
    }

    @Test
    public void fiveOrMoreMessagesWithProtectedImportantLineQueueAndAutoScroll() {
        NotificationBanner banner = new NotificationBanner();
        assertTrue(banner.showNormal("店員を倒した！"));
        assertTrue(banner.showImportant("120Gを手に入れた！"));
        assertTrue(banner.showNormal("店員に12ダメージ！"));
        assertTrue(banner.showNormal("8ダメージを受けた！"));
        assertFalse(banner.hasPendingMessages());
        assertEquals(0f, banner.pendingIndicatorAlpha(), 0.0001f);
        assertEquals(4, banner.bottomLineCount());

        // 5件目：先頭行が重要文（倒した）の保証時間中のため待機キューに入る
        assertTrue(banner.showStatusRecovered("レベルが2に上がった！"));
        assertTrue(banner.hasPendingMessages());
        assertEquals(1, banner.pendingMessageCount());
        assertTrue(banner.pendingIndicatorAlpha() > 0f);

        // 重要文の最低表示保証時間（0.85秒）を超えると即座に次の重要文へ進む
        for (int i = 0; i < 4; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.hasPendingMessages());
        assertEquals("120Gを手に入れた！", banner.bottomLine(0));
        assertEquals("レベルが2に上がった！", banner.bottomLine(3));

        // キュー消化後は通常通りフェードアウトする
        for (int i = 0; i < 15; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
    }

    @Test
    public void normalMessagesAdvanceImmediatelyWithoutLag() {
        NotificationBanner banner = new NotificationBanner();
        assertTrue(banner.showNormal("店員に10ダメージ！"));
        assertTrue(banner.showNormal("10ダメージを受けた！"));
        assertTrue(banner.showNormal("店員に12ダメージ！"));
        assertTrue(banner.showNormal("12ダメージを受けた！"));
        assertTrue(banner.showNormal("店員に14ダメージ！"));
        assertTrue(banner.showNormal("14ダメージを受けた！"));

        assertFalse(banner.hasPendingMessages());
        assertEquals(0, banner.pendingMessageCount());
        assertEquals(4, banner.bottomLineCount());
        assertEquals("店員に12ダメージ！", banner.bottomLine(0));
        assertEquals("14ダメージを受けた！", banner.bottomLine(3));
    }

    @Test
    public void importantMessageIsProtectedAndDropsStaleNormalPending() {
        NotificationBanner banner = new NotificationBanner();
        assertTrue(banner.showImportant("タイムセール開催中！"));
        assertTrue(banner.showNormal("店員に8ダメージ！"));
        assertTrue(banner.showNormal("8ダメージを受けた！"));
        assertTrue(banner.showNormal("店員に9ダメージ！"));
        // 5件目以降：先頭の重要文が最低表示時間内なので待機キューへ入り、古い通常待機文は間引かれる
        assertTrue(banner.showNormal("9ダメージを受けた！"));
        assertTrue(banner.showNormal("店員に11ダメージ！"));
        assertTrue(banner.showNormal("11ダメージを受けた！"));

        assertEquals("タイムセール開催中！", banner.bottomLine(0));
        assertEquals(1, banner.pendingMessageCount());

        // まだ0.85秒未満なので切り替わらない
        banner.update(0.25f);
        banner.update(0.25f);
        assertEquals("タイムセール開催中！", banner.bottomLine(0));
        assertTrue(banner.hasPendingMessages());

        // 0.85秒を超えると最新文が即反映される
        banner.update(0.25f);
        banner.update(0.25f);
        assertFalse(banner.hasPendingMessages());
        assertEquals("11ダメージを受けた！", banner.bottomLine(3));
    }

    @Test
    public void importantKeywordDetectionWorksForJaAndEn() {
        assertTrue(NotificationBanner.isImportantMessage("会心の一撃！",
                NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B));
        assertTrue(NotificationBanner.isImportantMessage("店員を倒した！",
                NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B));
        assertTrue(NotificationBanner.isImportantMessage("店員がおにぎりを落とした！",
                NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B));
        assertTrue(NotificationBanner.isImportantMessage("図鑑の情報が解明された！",
                NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B));
        assertTrue(NotificationBanner.isImportantMessage("Critical hit!",
                NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B));
        assertTrue(NotificationBanner.isImportantMessage("Slime dropped Onigiri!",
                NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B));
        assertTrue(NotificationBanner.isImportantMessage("任意の放送",
                NotificationBanner.IMPORTANT_R, NotificationBanner.IMPORTANT_G, NotificationBanner.IMPORTANT_B));
        assertFalse(NotificationBanner.isImportantMessage("店員に8ダメージ！",
                NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B));
    }

    @Test
    public void wallBumpThresholdRequiresThreeConsecutiveBumps() {
        assertEquals(3, NotificationBanner.WALL_BUMP_SHOW_THRESHOLD);
        assertTrue(NotificationBanner.isWallBumpKey("msg.wall_bump"));
        assertFalse(NotificationBanner.isWallBumpKey("msg.bump_shelf"));
        assertFalse(NotificationBanner.isWallBumpKey(null));

        assertFalse(NotificationBanner.shouldShowWallBump(0));
        assertFalse(NotificationBanner.shouldShowWallBump(1));
        assertFalse(NotificationBanner.shouldShowWallBump(2));
        assertTrue(NotificationBanner.shouldShowWallBump(3));
        assertTrue(NotificationBanner.shouldShowWallBump(4));
    }

    @Test
    public void ignoresInvalidDeltaAndEmptyText() {
        NotificationBanner banner = new NotificationBanner();
        banner.showCenter("", "ignored");
        assertFalse(banner.isCenterActive());
        banner.showStatus(null, 1f, 1f, 1f);
        assertFalse(banner.isStatusActive());

        banner.showCenter("1F", "テナントフロア");
        banner.update(-1f);
        banner.update(0f);
        assertTrue(banner.isCenterActive());
        // 異常に大きい delta（タブ切替等）でも1フレームで即消去されないようクランプされる
        banner.update(10f);
        assertTrue(banner.isCenterActive());
        banner.clearAll();
        assertFalse(banner.isCenterActive());
        assertFalse(banner.isStatusActive());
    }

    @Test
    public void everyStatusKindHasValidColors() {
        for (StatusEffect.Kind kind : StatusEffect.Kind.values()) {
            float[] bg = NotificationBanner.statusBgColor(kind);
            float[] border = NotificationBanner.statusBorderColor(kind);
            assertEquals(3, bg.length);
            assertEquals(3, border.length);
            for (int i = 0; i < 3; i++) {
                assertTrue(bg[i] >= 0f && bg[i] <= 1f);
                assertTrue(border[i] >= 0f && border[i] <= 1f);
            }
        }
    }

    @Test
    public void allFacilitiesHaveNonEmptyDescriptions() {
        for (Facility facility : Facility.values()) {
            assertFalse(facility.japaneseDescription.isEmpty());
            assertFalse(facility.englishDescription.isEmpty());
            assertFalse(facility.description().isEmpty());
        }
    }

    @Test
    public void allNewJapaneseUiStringsExistInBitmapFonts() throws Exception {
        String[] fontFiles = {
            "android/assets/fonts/font32.fnt",
            "android/assets/fonts/font24.fnt",
            "android/assets/fonts/font16.fnt",
        };
        StringBuilder allText = new StringBuilder();
        for (Facility f : Facility.values()) {
            allText.append(f.japaneseName).append(f.japaneseDescription);
        }
        for (FloorType ft : FloorType.values()) {
            allText.append(ft.japaneseName);
        }
        for (StatusEffect.Kind k : StatusEffect.Kind.values()) {
            allText.append(k.japaneseName);
        }
        allText.append("目を覚ました！").append("0123456789F/");

        for (String relPath : fontFiles) {
            File file = resolveAssetFile(relPath);
            if (!file.exists()) {
                continue;
            }
            Set<Character> glyphs = loadGlyphs(file);
            for (int i = 0; i < allText.length(); i++) {
                char c = allText.charAt(i);
                assertTrue("Missing glyph '" + c + "' in " + relPath, glyphs.contains(c));
            }
        }
    }

    private static File resolveAssetFile(String relPath) {
        File direct = new File(relPath);
        if (direct.exists()) {
            return direct;
        }
        return new File("..", relPath);
    }

    @Test
    public void truncateToWidthLeavesShortTextUnchangedAndEllipsizesOverflow() {
        // 1文字=10px の簡易計測器で境界挙動を検証（Issue #188）
        MallOverlayRenderer.TextWidthMeasurer fixed10 = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                return text.length() * 10f;
            }
        };
        assertEquals("ABCDE", MallOverlayRenderer.truncateToWidth("ABCDE", 50f, fixed10));
        assertEquals("ABCD…", MallOverlayRenderer.truncateToWidth("ABCDEF", 50f, fixed10));
        assertEquals("…", MallOverlayRenderer.truncateToWidth("ABCDEF", 10f, fixed10));
        assertEquals("", MallOverlayRenderer.truncateToWidth("ABCDEF", 5f, fixed10));
        assertEquals("", MallOverlayRenderer.truncateToWidth("", 50f, fixed10));
        assertEquals("", MallOverlayRenderer.truncateToWidth(null, 50f, fixed10));
    }

    @Test
    public void saleAnnouncementFitsAndLongMessagesTruncateWithinStatusBox() throws Exception {
        File fnt24 = resolveAssetFile("android/assets/fonts/font24.fnt");
        if (!fnt24.exists()) {
            return;
        }
        final Map<Character, Integer> advances = loadGlyphAdvances(fnt24);
        MallOverlayRenderer.TextWidthMeasurer fntMeasurer = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                float w = 0f;
                for (int i = 0; i < text.length(); i++) {
                    Integer adv = advances.get(text.charAt(i));
                    w += adv != null ? adv : 24f;
                }
                return w;
            }
        };
        float maxTextW = MallOverlayRenderer.STATUS_BOX_MAX_W
                - MallOverlayRenderer.STATUS_BOX_H_PADDING * 2f;

        // セール告知文（3桁階層含む）が省略なしで728px枠内に収まること
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String saleJa = Localization.t("announce.event_sale", 100);
            assertTrue("JA sale announcement should fit in " + maxTextW + "px, actual="
                    + fntMeasurer.measure(saleJa), fntMeasurer.measure(saleJa) <= maxTextW);
            assertEquals(saleJa, MallOverlayRenderer.truncateToWidth(saleJa, maxTextW, fntMeasurer));

            Localization.setLanguage(Localization.Language.ENGLISH);
            String saleEn = Localization.t("announce.event_sale", 100);
            assertTrue("EN sale announcement should fit in " + maxTextW + "px, actual="
                    + fntMeasurer.measure(saleEn), fntMeasurer.measure(saleEn) <= maxTextW);
            assertEquals(saleEn, MallOverlayRenderer.truncateToWidth(saleEn, maxTextW, fntMeasurer));
        } finally {
            Localization.setLanguage(prevLang);
        }

        // 名前入りで728pxを超える長文は末尾「…」付きで728px以内に収まること
        String longMsg = "盗まれた プロテクター+3、ダンベル+3、エネルギードリンク、高級スイーツ を取り返した！";
        assertTrue(fntMeasurer.measure(longMsg) > maxTextW);
        String truncated = MallOverlayRenderer.truncateToWidth(longMsg, maxTextW, fntMeasurer);
        assertTrue("Truncated text should end with ellipsis: " + truncated,
                truncated.endsWith(MallOverlayRenderer.ELLIPSIS));
        assertTrue("Truncated width should fit in " + maxTextW + "px, actual="
                + fntMeasurer.measure(truncated), fntMeasurer.measure(truncated) <= maxTextW);
    }

    @Test
    public void centerBannerDurationConstantsAreConsistent() {
        assertTrue(NotificationBanner.CENTER_FADE_IN > 0f);
        assertTrue(NotificationBanner.CENTER_HOLD_DURATION > 0f);
        assertTrue(NotificationBanner.CENTER_FADE_OUT > 0f);
        assertEquals(
                NotificationBanner.CENTER_FADE_IN
                        + NotificationBanner.CENTER_HOLD_DURATION
                        + NotificationBanner.CENTER_FADE_OUT,
                NotificationBanner.CENTER_DURATION,
                0.0001f);
    }

    @Test
    public void centerLineGradientAlphaIsSymmetricAndSmooth() {
        assertEquals(1f, MallOverlayRenderer.centerLineGradientAlpha(0f), 0.0001f);
        assertEquals(0f, MallOverlayRenderer.centerLineGradientAlpha(1f), 0.0001f);
        assertEquals(0f, MallOverlayRenderer.centerLineGradientAlpha(-1f), 0.0001f);
        assertEquals(0f, MallOverlayRenderer.centerLineGradientAlpha(1.5f), 0.0001f);
        assertEquals(
                MallOverlayRenderer.centerLineGradientAlpha(0.4f),
                MallOverlayRenderer.centerLineGradientAlpha(-0.4f),
                0.0001f);
        float prev = 1f;
        for (int i = 1; i <= 10; i++) {
            float u = i / 10f;
            float a = MallOverlayRenderer.centerLineGradientAlpha(u);
            assertTrue("alpha must decrease monotonically at u=" + u, a < prev);
            prev = a;
        }
    }

    @Test
    public void trackedTextWidthAddsLetterSpacingBetweenChars() {
        assertEquals(0f, MallOverlayRenderer.trackedTextWidth(null, 0, 8f), 0.0001f);
        assertEquals(0f, MallOverlayRenderer.trackedTextWidth(new float[] {20f}, 0, 8f), 0.0001f);
        assertEquals(20f, MallOverlayRenderer.trackedTextWidth(new float[] {20f}, 1, 8f), 0.0001f);
        assertEquals(48f, MallOverlayRenderer.trackedTextWidth(new float[] {20f, 20f}, 2, 8f), 0.0001f);
        assertEquals(76f, MallOverlayRenderer.trackedTextWidth(new float[] {18f, 22f, 20f}, 3, 8f), 0.0001f);
        assertEquals(40f, MallOverlayRenderer.trackedTextWidth(new float[] {20f, 20f}, 2, -5f), 0.0001f);
    }

    @Test
    public void centerBannerConstantsMatchBorderlessSpec() {
        assertTrue("Title scale should be larger than subtitle scale",
                MallOverlayRenderer.CENTER_TITLE_SCALE > MallOverlayRenderer.CENTER_SUBTITLE_SCALE);
        assertTrue("Title letter spacing should be positive",
                MallOverlayRenderer.CENTER_TITLE_LETTER_SPACING > 0f);
        assertTrue("Text shadow alpha should be visible",
                MallOverlayRenderer.CENTER_SHADOW_ALPHA > 0.5f
                        && MallOverlayRenderer.CENTER_SUBTITLE_SHADOW_ALPHA > 0.5f);
        assertTrue("Subtitle color should be gold-toned (R > G > B)",
                MallOverlayRenderer.CENTER_SUBTITLE_R > MallOverlayRenderer.CENTER_SUBTITLE_G
                        && MallOverlayRenderer.CENTER_SUBTITLE_G > MallOverlayRenderer.CENTER_SUBTITLE_B);
        assertTrue("Gradient line should have positive width and segments",
                MallOverlayRenderer.CENTER_LINE_WIDTH > 0f
                        && MallOverlayRenderer.CENTER_LINE_HEIGHT > 0f
                        && MallOverlayRenderer.CENTER_LINE_SEGMENTS >= 4);
    }

    private static Map<Character, Integer> loadGlyphAdvances(File fntFile) throws Exception {
        Map<Character, Integer> advances = new HashMap<Character, Integer>();
        Pattern p = Pattern.compile("char id=(\\d+).*?xadvance=(-?\\d+)");
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(fntFile), "UTF-8"));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = p.matcher(line);
                if (m.find()) {
                    advances.put((char) Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
                }
            }
        } finally {
            br.close();
        }
        return advances;
    }

    private static Set<Character> loadGlyphs(File fntFile) throws Exception {
        Set<Character> chars = new HashSet<Character>();
        Pattern p = Pattern.compile("char id=(\\d+)");
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(fntFile), "UTF-8"));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = p.matcher(line);
                if (m.find()) {
                    chars.add((char) Integer.parseInt(m.group(1)));
                }
            }
        } finally {
            br.close();
        }
        return chars;
    }
}
