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
    public void mipMapsOnlyForPowerOfTwoSizes() {
        assertTrue(Sprites.isPowerOfTwo(512));
        assertTrue(Sprites.isPowerOfTwo(1024));
        assertFalse(Sprites.isPowerOfTwo(500));
        assertFalse(Sprites.isPowerOfTwo(0));
        assertFalse(Sprites.isPowerOfTwo(-512));
    }
}
