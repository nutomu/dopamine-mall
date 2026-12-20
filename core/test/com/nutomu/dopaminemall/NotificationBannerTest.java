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
 * Issue #147（中央オーバーレイ表示・下部状態変化ボックス・HUD状態アイコン・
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

        // 回復通知で上書きされ、タイマーがリセットされる
        banner.showStatusRecovered("毒が切れた。");
        assertTrue(banner.isStatusActive());
        assertEquals("毒が切れた。", banner.statusMessage());
        assertEquals(NotificationBanner.RECOVERY_G, banner.statusAccentG(), 0.0001f);

        for (int i = 0; i < 12; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
        assertEquals(0f, banner.statusAlpha(), 0.0001f);
    }

    @Test
    public void bottomMessageBoxKeepsLatestTwoLinesWithColorsAndResetsTimer() {
        NotificationBanner banner = new NotificationBanner();
        banner.showNormal("1行目");
        assertEquals(1, banner.bottomLineCount());
        assertEquals("1行目", banner.bottomLine(0));
        assertEquals(NotificationBanner.NORMAL_R, banner.bottomLineR(0), 0.0001f);

        banner.update(1.5f);
        banner.showImportant("タイムセール開催中！");
        assertEquals(2, banner.bottomLineCount());
        assertEquals("1行目", banner.bottomLine(0));
        assertEquals("タイムセール開催中！", banner.bottomLine(1));
        assertEquals(NotificationBanner.IMPORTANT_G, banner.bottomLineG(1), 0.0001f);

        // 3件目は待機キューへ積まれ、▼送り（advanceStatus）で最古行が押し出される（Issue #251）
        assertFalse(banner.hasPendingMessages());
        assertTrue(banner.showStatusRecovered("HPが20回復した！"));
        assertTrue(banner.hasPendingMessages());
        assertEquals(1, banner.pendingMessageCount());
        assertEquals("1行目", banner.bottomLine(0));
        assertEquals("タイムセール開催中！", banner.bottomLine(1));

        assertTrue(banner.advanceStatus());
        assertFalse(banner.hasPendingMessages());
        assertEquals(2, banner.bottomLineCount());
        assertEquals("タイムセール開催中！", banner.bottomLine(0));
        assertEquals("HPが20回復した！", banner.bottomLine(1));
        assertEquals(NotificationBanner.RECOVERY_G, banner.bottomLineG(1), 0.0001f);

        // フェードアウト後に新着が来たら古い行を引き継がず1行目から開始する
        for (int i = 0; i < 12; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
        assertEquals(0, banner.bottomLineCount());

        banner.showNormal("新しいメッセージ");
        assertEquals(1, banner.bottomLineCount());
        assertEquals("新しいメッセージ", banner.bottomLine(0));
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

        // 3件目（待機キュー末尾）と同一の連続メッセージも抑制される
        assertTrue(banner.showNormal("スライムを倒した！"));
        assertFalse(banner.showNormal("スライムを倒した！"));
        assertEquals(1, banner.pendingMessageCount());

        // 完全にフェードアウトした後なら同じメッセージを再表示できる
        assertTrue(banner.advanceStatus());
        for (int i = 0; i < 14; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
        assertTrue(banner.showNormal("スライムを倒した！"));
        assertEquals(1, banner.bottomLineCount());
    }

    @Test
    public void threeOrMoreMessagesQueueWithPendingIndicatorAndAutoScroll() {
        NotificationBanner banner = new NotificationBanner();
        assertTrue(banner.showNormal("店員に12ダメージ！"));
        assertFalse(banner.hasPendingMessages());
        assertEquals(0f, banner.pendingIndicatorAlpha(), 0.0001f);

        assertTrue(banner.showNormal("店員を倒した！"));
        assertFalse(banner.hasPendingMessages());

        // 3件目・4件目で待機キューに入り▼インジケータが有効になる
        assertTrue(banner.showImportant("120Gを手に入れた！"));
        assertTrue(banner.showStatusRecovered("レベルが2に上がった！"));
        assertTrue(banner.hasPendingMessages());
        assertEquals(2, banner.pendingMessageCount());
        assertTrue(banner.pendingIndicatorAlpha() > 0f);
        assertEquals("店員に12ダメージ！", banner.bottomLine(0));
        assertEquals("店員を倒した！", banner.bottomLine(1));

        // 自動スクロール間隔を超えると自動で1行送られる
        for (int i = 0; i < 5; i++) {
            banner.update(0.25f);
        }
        assertEquals(1, banner.pendingMessageCount());
        assertEquals("店員を倒した！", banner.bottomLine(0));
        assertEquals("120Gを手に入れた！", banner.bottomLine(1));

        // 次の自動スクロールで4件目も反映され、▼待ちが解消する
        for (int i = 0; i < 5; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.hasPendingMessages());
        assertEquals("120Gを手に入れた！", banner.bottomLine(0));
        assertEquals("レベルが2に上がった！", banner.bottomLine(1));

        // キュー消化後は通常通りフェードアウトする
        for (int i = 0; i < 14; i++) {
            banner.update(0.25f);
        }
        assertFalse(banner.isStatusActive());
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
