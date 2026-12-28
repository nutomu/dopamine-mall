package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import org.junit.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #626: Sprites.spanningSpriteTexture() の missingRegions 負キャッシュ、
 * atlas null ガード、および探索順（world -> tiles -> characters）維持を検証する。
 */
public class SpanningSpriteCacheTest {

    private static Unsafe getUnsafe() throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (Unsafe) f.get(null);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = Sprites.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static Set<String> getMissingRegions(Sprites sprites) throws Exception {
        Field f = Sprites.class.getDeclaredField("missingRegions");
        f.setAccessible(true);
        return (Set<String>) f.get(sprites);
    }

    private static Sprites newBareSprites(
            TextureAtlas worldAtlas, TextureAtlas tilesAtlas, TextureAtlas charactersAtlas) throws Exception {
        Sprites s = (Sprites) getUnsafe().allocateInstance(Sprites.class);
        setField(s, "regionCache", new HashMap<String, TextureRegion>());
        setField(s, "missingRegions", new HashSet<String>());
        setField(s, "worldAtlas", worldAtlas);
        setField(s, "tilesAtlas", tilesAtlas);
        setField(s, "charactersAtlas", charactersAtlas);
        return s;
    }

    private static class CountingAtlas extends TextureAtlas {
        int calls = 0;
        final Map<String, AtlasRegion> regions = new HashMap<String, AtlasRegion>();

        @Override
        public AtlasRegion findRegion(String name) {
            calls++;
            return regions.get(name);
        }
    }

    private static TextureAtlas.AtlasRegion newRegion() throws Exception {
        return (TextureAtlas.AtlasRegion) getUnsafe().allocateInstance(TextureAtlas.AtlasRegion.class);
    }

    @Test
    public void nullAtlasesReturnNullAndCacheMissingKey() throws Exception {
        Sprites sprites = newBareSprites(null, null, null);
        assertNull(sprites.spanningSpriteTexture(null));
        assertNull(sprites.spanningSpriteTexture(""));
        assertTrue(getMissingRegions(sprites).isEmpty());

        assertNull(sprites.spanningSpriteTexture("missing_obj"));
        assertTrue("Missing key should be added to missingRegions",
                getMissingRegions(sprites).contains("missing_obj"));
        // 2回目も NPE なく null
        assertNull(sprites.spanningSpriteTexture("missing_obj"));
    }

    @Test
    public void missingKeyIsNotRequeriedOnSubsequentCalls() throws Exception {
        CountingAtlas world = new CountingAtlas();
        CountingAtlas tiles = new CountingAtlas();
        CountingAtlas chars = new CountingAtlas();
        Sprites sprites = newBareSprites(world, tiles, chars);

        assertNull(sprites.spanningSpriteTexture("absent_fountain"));
        assertEquals(1, world.calls);
        assertEquals(1, tiles.calls);
        assertEquals(1, chars.calls);
        assertTrue(getMissingRegions(sprites).contains("absent_fountain"));

        // 2回目は負キャッシュで即返り、全アトラス再探索されない
        assertNull(sprites.spanningSpriteTexture("absent_fountain"));
        assertEquals(1, world.calls);
        assertEquals(1, tiles.calls);
        assertEquals(1, chars.calls);
    }

    @Test
    public void searchOrderRemainsWorldThenTilesThenCharacters() throws Exception {
        CountingAtlas world = new CountingAtlas();
        CountingAtlas tiles = new CountingAtlas();
        CountingAtlas chars = new CountingAtlas();

        TextureAtlas.AtlasRegion worldReg = newRegion();
        TextureAtlas.AtlasRegion tilesReg = newRegion();
        TextureAtlas.AtlasRegion charsReg = newRegion();

        world.regions.put("dup_all", worldReg);
        tiles.regions.put("dup_all", tilesReg);
        chars.regions.put("dup_all", charsReg);

        tiles.regions.put("dup_tc", tilesReg);
        chars.regions.put("dup_tc", charsReg);

        chars.regions.put("only_c", charsReg);

        Sprites sprites = newBareSprites(world, tiles, chars);

        assertSame(worldReg, sprites.spanningSpriteTexture("dup_all"));
        assertSame(tilesReg, sprites.spanningSpriteTexture("dup_tc"));
        assertSame(charsReg, sprites.spanningSpriteTexture("only_c"));
        assertFalse(getMissingRegions(sprites).contains("dup_all"));
        assertFalse(getMissingRegions(sprites).contains("dup_tc"));
        assertFalse(getMissingRegions(sprites).contains("only_c"));
    }
}
