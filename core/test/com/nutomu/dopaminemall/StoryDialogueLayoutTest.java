package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.Pixmap;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #280（ストーリー会話 D1白バー＋名前色N3）のレイアウト定数と
 * スプラッシュ読み込み判定の単体テスト。
 */
public class StoryDialogueLayoutTest {

    @Test
    public void whiteBarColorsMatchDecision() {
        assertEquals(0xFFFFFF, MallOverlayRenderer.STORY_BAR_RGB);
        assertEquals(0x55565E, MallOverlayRenderer.STORY_NAME_RGB);
        assertEquals(0x1C1C22, MallOverlayRenderer.STORY_BODY_RGB);
        assertTrue(MallOverlayRenderer.STORY_DIM_ALPHA < 0.5f);
    }

    @Test
    public void textStartsRightOfBustArea() {
        // 立ち絵エリア（左余白＋最大幅）と文字開始位置が重ならない
        assertTrue(MallOverlayRenderer.STORY_BUST_X + MallOverlayRenderer.STORY_BUST_MAX_W
                <= MallOverlayRenderer.STORY_TEXT_X);
        // バーは画面下部、立ち絵はバーより上へはみ出す
        assertTrue(MallOverlayRenderer.STORY_BUST_H > MallOverlayRenderer.STORY_BAR_H);
        assertTrue(MallOverlayRenderer.STORY_BAR_H < MallScreen.VIEW_H / 3f);
    }

    @Test
    public void bustSizeScalesByHeightForPlacedSplash() {
        // 配置済み主人公スプラッシュ 512x1024（上部58%クロップ）想定。幅上限で決まる
        float[] size = MallOverlayRenderer.storyBustSize(512, 1024);
        assertEquals(MallOverlayRenderer.STORY_BUST_MAX_W, size[0], 0.01f);
        assertTrue(size[1] > MallOverlayRenderer.STORY_BAR_H * 2f);
        assertTrue(size[0] <= MallOverlayRenderer.STORY_BUST_MAX_W);
        assertTrue(MallOverlayRenderer.STORY_BUST_X + size[0]
                <= MallOverlayRenderer.STORY_TEXT_X);
    }

    @Test
    public void bustSizeCapsWidthForWideSplash() {
        float[] size = MallOverlayRenderer.storyBustSize(1024, 512);
        assertEquals(MallOverlayRenderer.STORY_BUST_MAX_W, size[0], 0.01f);
        assertTrue(size[1] < MallOverlayRenderer.STORY_BUST_H);
        assertEquals(0f, MallOverlayRenderer.storyBustSize(0, 512)[0], 0.01f);
    }

    @Test
    public void onlyAlphaFormatsAreUsableAsSplash() {
        assertTrue(Sprites.hasAlphaFormat(Pixmap.Format.RGBA8888));
        assertTrue(Sprites.hasAlphaFormat(Pixmap.Format.RGBA4444));
        assertFalse(Sprites.hasAlphaFormat(Pixmap.Format.RGB888));
        assertFalse(Sprites.hasAlphaFormat(Pixmap.Format.RGB565));
        assertFalse(Sprites.hasAlphaFormat(null));
    }

    @Test
    public void fadeDurationsAreShortAndProgressIsMonotonic() {
        // 3場面フェードの目安：入場・退場 0.2〜0.3秒、行切替クロスフェード 0.15〜0.2秒
        assertTrue(MallOverlayRenderer.STORY_ENTER_FADE_SECONDS >= 0.2f);
        assertTrue(MallOverlayRenderer.STORY_ENTER_FADE_SECONDS <= 0.3f);
        assertTrue(MallOverlayRenderer.STORY_CROSSFADE_SECONDS >= 0.15f);
        assertTrue(MallOverlayRenderer.STORY_CROSSFADE_SECONDS <= 0.2f);
        assertTrue(MallOverlayRenderer.STORY_EXIT_FADE_SECONDS >= 0.2f);
        assertTrue(MallOverlayRenderer.STORY_EXIT_FADE_SECONDS <= 0.3f);
        float duration = MallOverlayRenderer.STORY_CROSSFADE_SECONDS;
        assertEquals(0f, MallOverlayRenderer.storyFadeProgress(0f, duration), 0.001f);
        assertEquals(0f, MallOverlayRenderer.storyFadeProgress(-1f, duration), 0.001f);
        float mid = MallOverlayRenderer.storyFadeProgress(duration / 2f, duration);
        assertTrue(mid > 0f && mid < 1f);
        assertEquals(1f, MallOverlayRenderer.storyFadeProgress(duration, duration), 0.001f);
        assertEquals(1f, MallOverlayRenderer.storyFadeProgress(10f, duration), 0.001f);
    }

    @Test
    public void nextIndicatorBlinksWithinBar() {
        // ▼点滅アルファは下部メッセージ▼と同じ 0.10〜1.00 の範囲
        for (float t = 0f; t < 3f; t += 0.05f) {
            float a = MallOverlayRenderer.storyNextIndicatorAlpha(t);
            assertTrue(a >= 0.10f && a <= 1.00f);
        }
        // ▼は白バーの内側・右下（本文右端に揃う位置）に収まる
        assertTrue(MallOverlayRenderer.STORY_NEXT_CENTER_Y_FROM_BAR_BOTTOM
                - MallOverlayRenderer.STORY_NEXT_H / 2f > 0f);
        assertTrue(MallOverlayRenderer.STORY_NEXT_CENTER_Y_FROM_BAR_BOTTOM
                + MallOverlayRenderer.STORY_NEXT_H / 2f
                < MallOverlayRenderer.STORY_BAR_H);
        // 名前・本文ベースラインも白バーの内側
        assertTrue(MallOverlayRenderer.STORY_NAME_BASELINE_FROM_BAR_TOP > 0f);
        assertTrue(MallOverlayRenderer.STORY_NAME_BASELINE_FROM_BAR_TOP
                + MallOverlayRenderer.STORY_BODY_BASELINE_FROM_NAME
                < MallOverlayRenderer.STORY_BAR_H);
    }

    @Test
    public void heroSpeakerNameIsNamiKido() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("城戸 波深", Localization.t("story.speaker.hero"));
            Localization.setLanguage(Localization.Language.ENGLISH);
            assertEquals("Nami Kido", Localization.t("story.speaker.hero"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void bossSpeakerNamesMatchEnemyKinds() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Enemy.Kind[] bosses = {
                    Enemy.Kind.PART_TIMER,
                    Enemy.Kind.SHIFT_LEADER,
                    Enemy.Kind.ELITE_EMPLOYEE,
                    Enemy.Kind.ASSISTANT_MANAGER,
                    Enemy.Kind.MANAGER,
                    Enemy.Kind.MAD_PART_TIMER,
                    Enemy.Kind.MAD_SHIFT_LEADER,
                    Enemy.Kind.MAD_ELITE_EMPLOYEE,
                    Enemy.Kind.MAD_ASSISTANT_MANAGER,
                    Enemy.Kind.MAD_MANAGER,
                    Enemy.Kind.ANGEL,
                    Enemy.Kind.ARCHANGEL
            };
            String[] keys = {
                    "story.speaker.part_timer",
                    "story.speaker.shift_leader",
                    "story.speaker.employee",
                    "story.speaker.assistant_manager",
                    "story.speaker.manager",
                    "story.speaker.mad_part_timer",
                    "story.speaker.mad_shift_leader",
                    "story.speaker.mad_employee",
                    "story.speaker.mad_assistant_manager",
                    "story.speaker.mad_manager",
                    "story.speaker.angel",
                    "story.speaker.archangel"
            };
            for (int i = 0; i < bosses.length; i++) {
                Localization.setLanguage(Localization.Language.JAPANESE);
                assertEquals(keys[i] + " (ja)", bosses[i].japaneseName, Localization.t(keys[i]));
                Localization.setLanguage(Localization.Language.ENGLISH);
                assertEquals(keys[i] + " (en)", bosses[i].englishName, Localization.t(keys[i]));
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void mipMapsOnlyForPowerOfTwoSizes() {
        assertTrue(Sprites.isPowerOfTwo(512));
        assertTrue(Sprites.isPowerOfTwo(1024));
        assertFalse(Sprites.isPowerOfTwo(500));
        assertFalse(Sprites.isPowerOfTwo(0));
        assertFalse(Sprites.isPowerOfTwo(-512));
    }

    @Test
    public void browseBannerDoesNotOverlapBustOrWhiteBar() {
        float bannerBottomFromViewBottom = MallScreen.VIEW_H
                - MallOverlayRenderer.STORY_BROWSE_BANNER_TOP_MARGIN
                - MallOverlayRenderer.STORY_BROWSE_BANNER_H;
        assertTrue("Browse banner must sit above bust area",
                bannerBottomFromViewBottom >= MallOverlayRenderer.STORY_BUST_H);
        assertTrue("Browse banner must sit above white dialogue bar",
                bannerBottomFromViewBottom > MallOverlayRenderer.STORY_BAR_H);

        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertFalse(Localization.t("story.browse.hint").isEmpty());
            Localization.setLanguage(Localization.Language.ENGLISH);
            assertFalse(Localization.t("story.browse.hint").isEmpty());
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
