package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * テナント等の非スーパーフロアで棚（{@link Floor.Tile#SHELF}）が横一列に連続配置されず、
 * 1マス独立の島配置になっていることを検証する回帰テスト（Issue #441）。
 * ※スーパーフロアの棚は Issue #827 の合意により連続した島＋通路配置へ変更済み
 * （検証は {@link SupermarketLayoutTest} を参照）。
 */
public class ShelfIslandPlacementTest {

    private static int countHorizontalAdjacentShelves(Floor f) {
        int adjacentPairs = 0;
        for (int y = 0; y < f.h; y++) {
            for (int x = 0; x + 1 < f.w; x++) {
                if (f.tiles[x][y] == Floor.Tile.SHELF
                        && f.tiles[x + 1][y] == Floor.Tile.SHELF) {
                    adjacentPairs++;
                }
            }
        }
        return adjacentPairs;
    }

    private static int countTile(Floor f, Floor.Tile tile) {
        int count = 0;
        for (int y = 0; y < f.h; y++) {
            for (int x = 0; x < f.w; x++) {
                if (f.tiles[x][y] == tile) {
                    count++;
                }
            }
        }
        return count;
    }

    @Test
    public void generatedFloorsNeverPlaceHorizontallyAdjacentShelves() {
        int supermarketSeen = 0;
        int tenantWithShelves = 0;
        int supermarketCounters = 0;

        for (int i = 0; i < 120; i++) {
            int floorNum = 1 + (i % 50);
            Floor f = FloorGenerator.generate(floorNum, 441000L + i);
            int shelves = countTile(f, Floor.Tile.SHELF);
            if (f.type == FloorType.SUPERMARKET) {
                supermarketSeen++;
                assertTrue("Supermarket floor should still contain island shelves", shelves > 0);
                supermarketCounters += countTile(f, Floor.Tile.COUNTER);
                continue;
            }
            assertEquals("Horizontally adjacent SHELF tiles must not occur (seed=" + (441000L + i)
                            + ", type=" + f.type + ")",
                    0, countHorizontalAdjacentShelves(f));
            if (f.type == FloorType.TENANT && shelves > 0) {
                tenantWithShelves++;
            }
        }

        assertTrue("Expected at least one SUPERMARKET floor in sample", supermarketSeen > 0);
        assertTrue("Expected SUPERMARKET counters to remain intact", supermarketCounters > 0);
        assertTrue("Expected TENANT floors to still contain island shelves", tenantWithShelves > 0);
    }
}
