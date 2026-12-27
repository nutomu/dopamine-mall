package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #590: collectRenderables() の props / items 収集をタイル二重ループ内の
 * propAt() / itemAt() 線形走査から直接インデックス走査へ移行し、
 * 現行等価性（重複時は先頭1件のみ採用・props は FLOOR＋visited・items は visited のみ）と
 * イテレータ確保削減を検証する単体テスト。
 */
public class RenderableScanTest {

    @Test
    public void collectRenderablesUsesDirectIndexedLoopsWithoutPerTileLinearLookup()
            throws IOException {
        String mallSrc = readSource("core/src/com/nutomu/dopaminemall/MallScreen.java");
        String body = extractMethodBody(mallSrc,
                "void collectRenderables(int x0, int x1, int y0, int y1)");

        assertFalse("collectRenderables must not call propAt()", body.contains("propAt("));
        assertFalse("collectRenderables must not call itemAt()", body.contains("itemAt("));

        assertTrue("props should use indexed for loop",
                body.contains("for (int i = 0; i < props.size(); i++)"));
        assertTrue("props should keep FLOOR + visited filter",
                body.contains("floor.tiles[prop.x][prop.y] != Floor.Tile.FLOOR")
                        && body.contains("!floor.visited[prop.x][prop.y]"));
        assertTrue("props should guard duplicate coordinates to keep first-match semantics",
                body.contains("hasRenderableAt(propStart, prop.x, prop.y)"));
        assertTrue("props should preserve renderable id formula",
                body.contains("r.id = prop.y * 10000 + prop.x;"));

        assertTrue("items should use indexed for loop",
                body.contains("for (int i = 0; i < items.size(); i++)"));
        assertTrue("items should keep visited-only filter regardless of tile type",
                body.contains("!floor.inBounds(it.x, it.y) || !floor.visited[it.x][it.y]"));
        assertFalse("items should not restrict tile type to FLOOR",
                body.contains("floor.tiles[it.x][it.y]"));
        assertTrue("items should guard duplicate coordinates to keep first-match semantics",
                body.contains("hasRenderableAt(itemStart, it.x, it.y)"));
        assertTrue("items should preserve renderable id formula",
                body.contains("r.id = it.y * 10000 + it.x;"));
    }

    @Test
    public void propAtAndItemAtUseIndexedForLoops() throws IOException {
        String mallSrc = readSource("core/src/com/nutomu/dopaminemall/MallScreen.java");
        String propAtBody = extractMethodBody(mallSrc, "private Prop propAt(int x, int y)");
        assertTrue("propAt should use indexed for loop",
                propAtBody.contains("for (int i = 0; i < props.size(); i++)"));
        assertFalse("propAt should not use enhanced for loop",
                propAtBody.contains("for (Prop "));

        String gimmickSrc = readSource("core/src/com/nutomu/dopaminemall/GimmickLogic.java");
        String itemAtBody = extractMethodBody(gimmickSrc,
                "static Item itemAt(List<Item> items, int x, int y)");
        assertTrue("itemAt should use indexed for loop",
                itemAtBody.contains("for (int i = 0; i < items.size(); i++)"));
        assertFalse("itemAt should not use enhanced for loop",
                itemAtBody.contains("for (Item "));
    }

    @Test
    public void itemAtReturnsFirstMatchingItemAndHandlesNullOrMissing() {
        assertNull(GimmickLogic.itemAt(null, 1, 2));

        List<Item> items = new ArrayList<Item>();
        assertNull(GimmickLogic.itemAt(items, 1, 2));

        Item first = new Item(Item.Kind.DRINK, 3, 4);
        Item second = new Item(Item.Kind.ONIGIRI, 3, 4);
        Item other = new Item(Item.Kind.SWEETS, 5, 6);
        items.add(first);
        items.add(second);
        items.add(other);

        assertSame("duplicate coordinate must return the first item",
                first, GimmickLogic.itemAt(items, 3, 4));
        assertSame(other, GimmickLogic.itemAt(items, 5, 6));
        assertNull(GimmickLogic.itemAt(items, 9, 9));
    }

    private static String readSource(String relativePath) throws IOException {
        File srcFile = new File(relativePath);
        if (!srcFile.exists()) {
            srcFile = new File("../" + relativePath);
        }
        byte[] bytes = Files.readAllBytes(srcFile.toPath());
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String extractMethodBody(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue("method not found: " + signature, start >= 0);
        int openBrace = source.indexOf('{', start);
        assertTrue("opening brace not found for: " + signature, openBrace >= 0);
        int depth = 0;
        for (int i = openBrace; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(openBrace, i + 1);
                }
            }
        }
        throw new AssertionError("closing brace not found for: " + signature);
    }
}
