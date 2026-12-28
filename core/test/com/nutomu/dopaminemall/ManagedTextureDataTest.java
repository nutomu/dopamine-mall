package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.GdxRuntimeException;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * {@link Sprites} のプロシージャル生成テクスチャ5種と {@link MallOverlayRenderer} の
 * ミニマップ静的キャッシュテクスチャが LibGDX の managed テクスチャとして構築され、
 * Android の GL コンテキスト復帰時に安全に再アップロードできることを検証する単体テスト（Issue #357）。
 */
public class ManagedTextureDataTest {

    @BeforeClass
    public static void loadGdxNatives() {
        GdxNativesLoader.load();
    }

    private static void assertProceduralManagedLifecycle(TextureData data, int expectedW, int expectedH) {
        assertTrue("must be managed for Android GL context reload", data.isManaged());
        assertTrue("procedural TextureData should dispose temporary Pixmap after upload", data.disposePixmap());
        assertFalse("procedural TextureData should not generate mipmaps", data.useMipMaps());
        assertEquals(TextureData.TextureDataType.Pixmap, data.getType());
        assertEquals(Pixmap.Format.RGBA8888, data.getFormat());
        assertEquals(expectedW, data.getWidth());
        assertEquals(expectedH, data.getHeight());
        assertFalse("must not be prepared before first prepare()", data.isPrepared());

        // 初回アップロード相当
        data.prepare();
        assertTrue(data.isPrepared());
        Pixmap first = data.consumePixmap();
        assertFalse("must reset prepared flag after consumePixmap()", data.isPrepared());
        assertNotNull(first);
        assertFalse(first.isDisposed());
        assertEquals(expectedW, first.getWidth());
        assertEquals(expectedH, first.getHeight());
        first.dispose();
        assertTrue(first.isDisposed());

        // GL コンテキスト復帰時の再アップロード相当：新しい未解放 Pixmap が再生成されること
        data.prepare();
        assertTrue(data.isPrepared());
        Pixmap second = data.consumePixmap();
        assertFalse(data.isPrepared());
        assertNotNull(second);
        assertNotSame("must allocate a fresh Pixmap instead of reusing disposed instance", first, second);
        assertFalse("re-prepared Pixmap must not be disposed", second.isDisposed());
        assertEquals(expectedW, second.getWidth());
        assertEquals(expectedH, second.getHeight());
        second.dispose();
    }

    @Test
    public void spritesProceduralTexturesAreManagedWithExpectedSizesAndReproduciblePixmaps() {
        assertProceduralManagedLifecycle(Sprites.createBlackoutMaskTextureData(), 128, 128);
        assertProceduralManagedLifecycle(Sprites.createBlackoutSolidTextureData(), 1, 1);
        assertProceduralManagedLifecycle(Sprites.createWhitePixelTextureData(), 1, 1);
        assertProceduralManagedLifecycle(Sprites.createShadowTextureData(), 64, 32);
        assertProceduralManagedLifecycle(Sprites.createFloorShadowAtlasTextureData(), 256, 64);
    }

    @Test
    public void proceduralPixmapsRenderExpectedKeyPixels() {
        TextureData whiteData = Sprites.createWhitePixelTextureData();
        whiteData.prepare();
        Pixmap whitePm = whiteData.consumePixmap();
        try {
            assertEquals(Color.rgba8888(1f, 1f, 1f, 1f), whitePm.getPixel(0, 0));
        } finally {
            whitePm.dispose();
        }

        TextureData solidData = Sprites.createBlackoutSolidTextureData();
        solidData.prepare();
        Pixmap solidPm = solidData.consumePixmap();
        try {
            assertEquals(Color.rgba8888(0f, 0f, 0f, FloorEvent.BLACKOUT_MAX_DARKNESS),
                    solidPm.getPixel(0, 0));
        } finally {
            solidPm.dispose();
        }

        TextureData maskData = Sprites.createBlackoutMaskTextureData();
        maskData.prepare();
        Pixmap maskPm = maskData.consumePixmap();
        try {
            assertEquals(Color.rgba8888(0f, 0f, 0f, FloorEvent.BLACKOUT_MAX_DARKNESS),
                    maskPm.getPixel(0, 0));
        } finally {
            maskPm.dispose();
        }

        TextureData shadowData = Sprites.createShadowTextureData();
        shadowData.prepare();
        Pixmap shadowPm = shadowData.consumePixmap();
        try {
            int centerAlpha = shadowPm.getPixel(32, 16) & 0xff;
            int cornerAlpha = shadowPm.getPixel(0, 0) & 0xff;
            assertTrue("shadow center should have non-zero alpha", centerAlpha > 0);
            assertEquals("shadow corner should be transparent", 0, cornerAlpha);
        } finally {
            shadowPm.dispose();
        }
    }

    @Test
    public void managedProceduralTextureDataEnforcesPrepareLifecycle() {
        TextureData data = Sprites.createWhitePixelTextureData();
        try {
            data.consumePixmap();
            fail("consumePixmap() before prepare() must throw GdxRuntimeException");
        } catch (GdxRuntimeException expected) {
            // expected
        }

        data.prepare();
        try {
            data.prepare();
            fail("double prepare() must throw GdxRuntimeException");
        } catch (GdxRuntimeException expected) {
            // expected
        } finally {
            data.consumePixmap().dispose();
        }
    }

    @Test
    public void minimapTextureDataIsManagedAndRetainsPixmapForIncrementalUpdates() {
        Floor floor = new Floor(FloorType.TENANT, 7, 5);
        floor.tiles[1][1] = Floor.Tile.FLOOR;
        floor.tiles[2][1] = Floor.Tile.STAIRS;
        floor.visited[1][1] = true;

        int[] cache = new int[floor.w * floor.h];
        Pixmap minimapPixmap = new Pixmap(floor.w, floor.h, Pixmap.Format.RGBA8888);
        try {
            minimapPixmap.setBlending(Pixmap.Blending.None);
            MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, minimapPixmap, true);

            TextureData data = MallOverlayRenderer.createMinimapTextureData(minimapPixmap);
            assertTrue("minimap TextureData must be managed", data.isManaged());
            assertFalse("minimap TextureData must keep resident minimapPixmap (disposePixmap=false)",
                    data.disposePixmap());
            assertTrue("PixmapTextureData is always prepared", data.isPrepared());
            assertFalse(data.useMipMaps());
            assertEquals(TextureData.TextureDataType.Pixmap, data.getType());
            assertEquals(Pixmap.Format.RGBA8888, data.getFormat());
            assertEquals(floor.w, data.getWidth());
            assertEquals(floor.h, data.getHeight());
            assertSame("consumePixmap() must return the resident minimapPixmap",
                    minimapPixmap, data.consumePixmap());
            assertFalse("minimapPixmap must remain alive after consumePixmap()", minimapPixmap.isDisposed());

            // 探索拡大による差分更新が同じ TextureData 経由で参照できること（再アップロード時に最新地形を反映）
            floor.visited[2][1] = true;
            assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, minimapPixmap, false));
            assertEquals(MallOverlayRenderer.minimapTileRgba(floor, 2, 1, false),
                    data.consumePixmap().getPixel(2, 1));
            assertFalse(minimapPixmap.isDisposed());
        } finally {
            minimapPixmap.dispose();
        }
    }
}
