package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * {@link MallHudRenderer.WrapCache} の単体テスト（Issue #146）。
 * 折り返し結果の一致、1文字超過ガード、キャッシュヒット、フォント再生成時のクリア、
 * 上限超過クリア、および返却リストの不変性を検証する。
 */
public class MallHudWrapCacheTest {

    private static final class CountingMeasurer implements MallHudRenderer.TextWidthMeasurer {
        private final float charWidth;
        int calls = 0;

        CountingMeasurer(float charWidth) {
            this.charWidth = charWidth;
        }

        @Override
        public float measure(String text) {
            calls++;
            return text.length() * charWidth;
        }
    }

    @Test
    public void wrapsTextByCharacterWidthAndCachesHit() {
        MallHudRenderer.WrapCache cache = new MallHudRenderer.WrapCache();
        Object fontA = new Object();
        CountingMeasurer measurer = new CountingMeasurer(10f);

        List<String> first = cache.getOrWrap(fontA, 35f, "ABCDEFGH", measurer);
        assertEquals(Arrays.asList("ABC", "DEF", "GH"), first);
        int callsAfterFirst = measurer.calls;
        assertTrue(callsAfterFirst > 0);

        // 2回目（同一フォント・同一幅・同一文字列）はキャッシュヒットし計測されない
        List<String> second = cache.getOrWrap(fontA, 35f, "ABCDEFGH", measurer);
        assertSame(first, second);
        assertEquals(callsAfterFirst, measurer.calls);
    }

    @Test
    public void advancesAtLeastOneCharWhenSingleCharExceedsMaxW() {
        MallHudRenderer.WrapCache cache = new MallHudRenderer.WrapCache();
        Object fontA = new Object();
        CountingMeasurer measurer = new CountingMeasurer(50f);

        List<String> lines = cache.getOrWrap(fontA, 10f, "あいう", measurer);
        assertEquals(Arrays.asList("あ", "い", "う"), lines);
    }

    @Test
    public void clearsCacheWhenFontInstanceChanges() {
        MallHudRenderer.WrapCache cache = new MallHudRenderer.WrapCache();
        Object fontJp = new Object();
        Object fontEn = new Object();
        CountingMeasurer jpMeasurer = new CountingMeasurer(16f);
        CountingMeasurer enMeasurer = new CountingMeasurer(8f);

        List<String> jpLines = cache.getOrWrap(fontJp, 32f, "ABCD", jpMeasurer);
        assertEquals(Arrays.asList("AB", "CD"), jpLines);
        assertEquals(1, cache.size());

        // Fonts.reload() 相当で別インスタンスに切り替わったらキャッシュを全クリアして再計測
        List<String> enLines = cache.getOrWrap(fontEn, 32f, "ABCD", enMeasurer);
        assertEquals(Arrays.asList("ABCD"), enLines);
        assertEquals(1, cache.size());
        assertTrue(enMeasurer.calls > 0);
    }

    @Test
    public void separatesEntriesByMaxWidth() {
        MallHudRenderer.WrapCache cache = new MallHudRenderer.WrapCache();
        Object fontA = new Object();
        CountingMeasurer measurer = new CountingMeasurer(10f);

        List<String> narrow = cache.getOrWrap(fontA, 20f, "ABCD", measurer);
        List<String> wide = cache.getOrWrap(fontA, 40f, "ABCD", measurer);
        assertEquals(Arrays.asList("AB", "CD"), narrow);
        assertEquals(Arrays.asList("ABCD"), wide);
        assertEquals(2, cache.size());
    }

    @Test
    public void clearsCacheWhenMaxEntriesExceeded() {
        MallHudRenderer.WrapCache cache = new MallHudRenderer.WrapCache();
        Object fontA = new Object();
        CountingMeasurer measurer = new CountingMeasurer(10f);

        for (int i = 0; i < MallHudRenderer.WrapCache.MAX_ENTRIES; i++) {
            cache.getOrWrap(fontA, 100f, "msg-" + i, measurer);
        }
        assertEquals(MallHudRenderer.WrapCache.MAX_ENTRIES, cache.size());

        // 上限到達後の新規エントリ追加で一旦全クリアされ、サイズ1から再スタートする
        cache.getOrWrap(fontA, 100f, "overflow", measurer);
        assertEquals(1, cache.size());
    }

    @Test
    public void returnedListIsUnmodifiable() {
        MallHudRenderer.WrapCache cache = new MallHudRenderer.WrapCache();
        List<String> lines = cache.getOrWrap(new Object(), 100f, "hello", new CountingMeasurer(10f));
        try {
            lines.add("mutated");
            fail("Expected UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            // OK
        }
    }
}
