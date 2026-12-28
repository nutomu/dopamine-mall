package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #700: スプラッシュ画像の LRU キャッシュ（追い出し・最近参照保護・clear 時の dispose・
 * 負キャッシュ分離・all からの所有権分離・Pixmap 引き渡し）を検証する。
 */
public class SplashLruCacheTest {

    private static final String SPRITES_PATH = "core/src/com/nutomu/dopaminemall/Sprites.java";

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, SPRITES_PATH).isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, SPRITES_PATH).isFile()) {
            return parent;
        }
        throw new IllegalStateException("Could not locate repository root from user.dir=" + cwd);
    }

    private static String readUtf8(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            br.close();
        }
        return sb.toString();
    }

    @Test
    public void evictsLeastRecentlyUsedAndDisposesIt() {
        final List<String> disposed = new ArrayList<String>();
        Sprites.SplashLruCache.Disposer<String> disposer = new Sprites.SplashLruCache.Disposer<String>() {
            @Override
            public void dispose(String value) {
                disposed.add(value);
            }
        };

        Sprites.SplashLruCache<String> cache =
                new Sprites.SplashLruCache<String>(Sprites.OPTIONAL_SPLASH_CACHE_MAX);
        assertEquals(8, Sprites.OPTIONAL_SPLASH_CACHE_MAX);

        for (int i = 0; i < 8; i++) {
            cache.put("k" + i, "v" + i, disposer);
        }
        assertEquals(8, cache.size());
        assertTrue(disposed.isEmpty());

        // k0 を参照して MRU に昇格させる → 次に追い出されるのは k1
        assertEquals("v0", cache.get("k0"));
        cache.put("k8", "v8", disposer);
        assertEquals(8, cache.size());
        assertEquals(1, disposed.size());
        assertEquals("v1", disposed.get(0));
        assertNull(cache.get("k1"));
        assertEquals("v0", cache.get("k0"));
        assertEquals("v8", cache.get("k8"));
    }

    @Test
    public void overwriteDisposesPreviousOnlyWhenDifferentInstance() {
        final List<String> disposed = new ArrayList<String>();
        Sprites.SplashLruCache.Disposer<String> disposer = new Sprites.SplashLruCache.Disposer<String>() {
            @Override
            public void dispose(String value) {
                disposed.add(value);
            }
        };

        Sprites.SplashLruCache<String> cache = new Sprites.SplashLruCache<String>(3);
        String first = new String("texA");
        String replacement = new String("texA2");
        cache.put("a", first, disposer);
        // 同一インスタンス再登録では dispose されない
        cache.put("a", first, disposer);
        assertTrue(disposed.isEmpty());
        // 別インスタンス上書きでは旧インスタンスが dispose される
        cache.put("a", replacement, disposer);
        assertEquals(1, disposed.size());
        assertSame(first, disposed.get(0));
        assertSame(replacement, cache.get("a"));
        assertEquals(1, cache.size());
    }

    @Test
    public void clearDisposesAllEntriesAndResetsSize() {
        final List<String> disposed = new ArrayList<String>();
        Sprites.SplashLruCache.Disposer<String> disposer = new Sprites.SplashLruCache.Disposer<String>() {
            @Override
            public void dispose(String value) {
                disposed.add(value);
            }
        };

        Sprites.SplashLruCache<String> cache = new Sprites.SplashLruCache<String>(3);
        cache.put("a", "va", disposer);
        cache.put("b", "vb", disposer);
        cache.put("c", "vc", disposer);
        cache.clear(disposer);

        assertEquals(0, cache.size());
        assertEquals(3, disposed.size());
        assertTrue(disposed.contains("va"));
        assertTrue(disposed.contains("vb"));
        assertTrue(disposed.contains("vc"));
        assertNull(cache.get("a"));
    }

    @Test
    public void spritesLoadOptionalSplashSeparatesOwnershipAndAvoidsDoubleDecode() throws IOException {
        File root = resolveRepoRoot();
        String spritesText = readUtf8(new File(root, SPRITES_PATH));

        int methodStart = spritesText.indexOf("public Texture loadOptionalSplash(");
        assertTrue("loadOptionalSplash must exist", methodStart >= 0);
        int methodEnd = spritesText.indexOf("public Texture loadEnemySplash(", methodStart);
        assertTrue("loadEnemySplash must exist", methodEnd > methodStart);
        String body = spritesText.substring(methodStart, methodEnd);

        // 案2-a: FileTextureData へ検証済み Pixmap を引き渡す
        assertTrue("must pass decoded pixmap to FileTextureData",
                body.contains("new FileTextureData(fh, pixmap, null, mipMaps)"));
        // 二重 dispose 防止フラグ
        assertTrue("must track pixmap ownership", body.contains("pixmapOwnedByTexture = true;"));
        // all リストに積まない所有権分離
        assertFalse("splash textures must not be added to all", body.contains("all.add(loaded)"));
        // 負キャッシュは LRU 上限から分離
        assertTrue("must check missingOptionalSplashes", body.contains("missingOptionalSplashes.contains(path)"));
        assertTrue("must record missingOptionalSplashes", body.contains("missingOptionalSplashes.add(path)"));

        int disposeIdx = spritesText.indexOf("public void dispose()");
        assertTrue("dispose() must exist", disposeIdx >= 0);
        String disposeBody = spritesText.substring(disposeIdx);
        assertTrue("dispose() must clear optionalSplashCache with disposer",
                disposeBody.contains("optionalSplashCache.clear(TEXTURE_DISPOSER);"));
        assertTrue("dispose() must clear missingOptionalSplashes",
                disposeBody.contains("missingOptionalSplashes.clear();"));
    }
}
