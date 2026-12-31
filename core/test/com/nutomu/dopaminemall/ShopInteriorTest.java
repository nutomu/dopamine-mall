package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Issue #454: 雑貨屋・カフェ・書店専用オブジェクト配置と店種別ポスターのテスト。 */
public class ShopInteriorTest {

    private static Floor roomFloor(int w, int h) {
        Floor f = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][1] = Floor.Tile.WALL;
            f.tiles[x][h - 2] = Floor.Tile.WALL;
            f.tiles[x][h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[1][y] = Floor.Tile.WALL;
            f.tiles[w - 2][y] = Floor.Tile.WALL;
            f.tiles[w - 1][y] = Floor.Tile.WALL;
        }
        f.tiles[w / 2][h - 2] = Floor.Tile.FLOOR;
        f.doors[w / 2][h - 2] = true;
        f.startX = 0;
        f.startY = 0;
        return f;
    }

    private static void assertConnected(Floor f, int ix0, int iy0, int ix1, int iy1) {
        int total = 0;
        int sx = -1;
        int sy = -1;
        for (int x = ix0; x <= ix1; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (f.isWalkable(x, y)) {
                    total++;
                    if (sx < 0) { sx = x; sy = y; }
                }
            }
        }
        assertTrue(total >= 2);
        int[][] dist = f.distancesFrom(sx, sy);
        int reached = 0;
        for (int x = ix0; x <= ix1; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (f.isWalkable(x, y) && dist[x][y] >= 0) {
                    reached++;
                }
            }
        }
        assertEquals(total, reached);
    }

    @Test
    public void largeShopsPlaceDedicatedObjects() {
        String[][] keys = {
            {"general_shelf", "general_stationery", "general_plush"},
            {"cafe_counter", "cafe_cake_case", "cafe_table", "cafe_table"},
            {"bookstore_shelf", "bookstore_magazine", "bookstore_table"}
        };
        int[][] widths = {{2, 1, 1}, {2, 2, 2, 2}, {1, 1, 2}};
        boolean[][] island = {
            {false, false, false}, {false, false, true, true}, {false, false, true}
        };
        for (int shop = 0; shop < keys.length; shop++) {
            Floor f = roomFloor(14, 12);
            int placed = FloorGenerator.decorateShopInterior(
                    f, 2, 2, 11, 9, new Random(454L + shop), keys[shop], widths[shop], island[shop]);
            assertTrue("shop " + shop + " placed " + placed, placed >= 3);
            for (int i = 0; i < f.spanningSprites.size(); i++) {
                Floor.SpanningSprite s = f.spanningSprites.get(i);
                assertTrue(s.x >= 2 && s.eastX() <= 11 && s.y >= 2 && s.southY() <= 9);
                assertTrue(s.y == 2 || s.y == 4);
                for (int tx = s.x; tx <= s.eastX(); tx++) {
                    assertFalse(f.isWalkable(tx, s.y));
                    assertFalse(f.doors[tx][s.y]);
                }
            }
            assertConnected(f, 2, 2, 11, 9);
        }
    }

    @Test
    public void smallShopPlacesOnlyWhatFits() {
        Floor f = roomFloor(7, 7);
        int placed = FloorGenerator.decorateShopInterior(f, 2, 2, 4, 4, new Random(7L),
                new String[]{"cafe_counter", "cafe_cake_case", "cafe_table"},
                new int[]{2, 2, 2}, new boolean[]{false, false, true});
        assertTrue(placed >= 1);
        assertConnected(f, 2, 2, 4, 4);
    }

    @Test
    public void generatedShopsKeepFloorPlayableAndShowObjects() {
        int[] rooms = new int[4];
        int[] withObjects = new int[4];
        String[] prefixes = {"boutique_", "general_", "cafe_", "bookstore_"};
        for (int floorNum = 1; floorNum <= 25; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 45400L + floorNum * 131L);
            int[][] dist = f.distancesFrom(f.startX, f.startY);
            // ボス階の出口は奥の小部屋内（施錠中は到達不能。Issue #800）。
            if (!f.hasBossExitRoom) {
                assertTrue(dist[f.escX][f.escY] >= 0);
                assertTrue(dist[f.stairX][f.stairY] >= 0);
            }
            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    if (f.isWalkable(x, y) && !f.isInBossExitRoom(x, y)) {
                        assertTrue("unreachable " + x + "," + y + " floor " + floorNum,
                                dist[x][y] >= 0);
                    }
                }
            }
            for (int i = 0; i < f.rooms.size(); i++) {
                RoomInfo room = f.rooms.get(i);
                if (room.shopType == null) {
                    continue;
                }
                int idx = room.shopType.ordinal();
                rooms[idx]++;
                boolean has = false;
                for (int j = 0; j < f.spanningSprites.size(); j++) {
                    Floor.SpanningSprite s = f.spanningSprites.get(j);
                    if (room.containsInterior(s.x, s.y)) {
                        has = true;
                        assertTrue(s.spriteKey + " in " + room.shopType,
                                s.spriteKey.startsWith(prefixes[idx]));
                    }
                }
                if (has) {
                    withObjects[idx]++;
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            assertTrue("rooms for shop " + i, rooms[i] > 0);
            assertTrue("objects for shop " + i + ": " + withObjects[i] + "/" + rooms[i],
                    withObjects[i] * 2 >= rooms[i]);
        }
    }

    @Test
    public void facadePosterSlotsUseShopPosters() {
        TenantShopType[] types = TenantShopType.values();
        int[] posters = {
            MallScreen.DECAL_POSTER_BOUTIQUE, MallScreen.DECAL_POSTER_GENERAL,
            MallScreen.DECAL_POSTER_CAFE, MallScreen.DECAL_POSTER_BOOKSTORE
        };
        for (int i = 0; i < types.length; i++) {
            RoomInfo room = new RoomInfo(0, 2, 2, 12, 6, 1, false);
            room.shopType = types[i];
            boolean found = false;
            for (int x = 3; x <= 11; x++) {
                int d = LowerMallStyle.shopFacadeNonSignDecalKind(room, x);
                if (d == posters[i]) {
                    found = true;
                }
                for (int j = 0; j < posters.length; j++) {
                    if (j != i) {
                        assertFalse("poster leak " + types[i], d == posters[j]);
                    }
                }
            }
            assertTrue("poster for " + types[i], found);
        }
    }
}
