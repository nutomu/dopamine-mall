package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #454: ブティック専用オブジェクト（複数マス画像）の配置と
 * ブティック専用ポスター壁デカールの単体テスト。
 */
public class BoutiqueInteriorTest {

    /** 外周が壁で、南壁中央に入口ドアのある部屋を作る。内側は (2..w-3, 2..h-3)。 */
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

    private static void assertInteriorConnected(Floor f, int ix0, int iy0, int ix1, int iy1) {
        int total = 0;
        int sx = -1;
        int sy = -1;
        for (int x = ix0; x <= ix1; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (f.isWalkable(x, y)) {
                    total++;
                    if (sx < 0) {
                        sx = x;
                        sy = y;
                    }
                }
            }
        }
        assertTrue("Interior must keep walkable tiles", total >= 2);
        int[][] dist = f.distancesFrom(sx, sy);
        int reached = 0;
        for (int x = ix0; x <= ix1; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (f.isWalkable(x, y) && dist[x][y] >= 0) {
                    reached++;
                }
            }
        }
        assertEquals("All walkable interior tiles must stay connected", total, reached);
    }

    @Test
    public void largeBoutiquePlacesMultipleObjectsAlongNorthWall() {
        Floor f = roomFloor(14, 12);
        int placed = FloorGenerator.decorateBoutiqueInterior(f, 2, 2, 11, 9, new Random(454L));
        assertTrue("Large boutique should place several objects, got " + placed, placed >= 3);
        assertEquals(placed, f.spanningSprites.size());
        Set<String> keys = new HashSet<String>();
        for (int i = 0; i < f.spanningSprites.size(); i++) {
            Floor.SpanningSprite s = f.spanningSprites.get(i);
            keys.add(s.spriteKey);
            assertTrue(s.spriteKey.startsWith("boutique_"));
            if (s.spriteKey.endsWith("_shelf")) {
                assertEquals("Shelves occupy one tile wide", 1, s.tileW);
            }
            assertTrue("Footprint must stay inside the room",
                    s.x >= 2 && s.eastX() <= 11 && s.y >= 2 && s.southY() <= 9);
            assertTrue("Objects hug the north wall or the island row",
                    s.y == 2 || s.y == 4);
            for (int tx = s.x; tx <= s.eastX(); tx++) {
                assertFalse("Object must block its footprint", f.isWalkable(tx, s.y));
                assertFalse("Object must not touch the door", f.doors[tx][s.y]);
            }
        }
        assertTrue("Clothing rack is the boutique signature", keys.contains("boutique_rack"));
        assertTrue("Mannequin is the boutique signature", keys.contains("boutique_mannequin"));
        assertInteriorConnected(f, 2, 2, 11, 9);
    }

    @Test
    public void smallBoutiquePlacesOnlyWhatFits() {
        // 内側 3x3
        Floor f = roomFloor(7, 7);
        int placed = FloorGenerator.decorateBoutiqueInterior(f, 2, 2, 4, 4, new Random(7L));
        assertTrue("Small boutique should still place something, got " + placed, placed >= 1);
        assertInteriorConnected(f, 2, 2, 4, 4);

        // 内側 2x2
        Floor tiny = roomFloor(6, 6);
        int tinyPlaced = FloorGenerator.decorateBoutiqueInterior(tiny, 2, 2, 3, 3, new Random(7L));
        assertTrue("Tiny boutique must not overfill, got " + tinyPlaced, tinyPlaced <= 1);
        assertInteriorConnected(tiny, 2, 2, 3, 3);
    }

    @Test
    public void boutiqueWithNorthDoorPlacesNothingBlockingEntrance() {
        Floor f = roomFloor(6, 6);
        // 入口を北壁へ移す（北行がすべてドア隣接になる）
        f.tiles[3][4] = Floor.Tile.WALL;
        f.doors[3][4] = false;
        f.tiles[2][1] = Floor.Tile.FLOOR;
        f.doors[2][1] = true;
        int placed = FloorGenerator.decorateBoutiqueInterior(f, 2, 2, 3, 3, new Random(7L));
        assertTrue("At most the diagonal tile may be used, got " + placed, placed <= 1);
        assertFalse("Door-adjacent tile must stay free", f.isBlockedByObject(2, 2));
        assertInteriorConnected(f, 2, 2, 3, 3);
    }

    @Test
    public void generatedBoutiquesKeepFloorPlayable() {
        int boutiqueRooms = 0;
        int roomsWithObjects = 0;
        for (int floorNum = 1; floorNum <= 25; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 45400L + floorNum * 131L);
            int[][] dist = f.distancesFrom(f.startX, f.startY);
            // ボス階の出口は奥の小部屋内（施錠中は到達不能。Issue #800）。
            if (!f.hasBossExitRoom) {
                assertTrue("Escalator must stay reachable", dist[f.escX][f.escY] >= 0);
                assertTrue("Stairs must stay reachable", dist[f.stairX][f.stairY] >= 0);
            }
            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    if (f.isWalkable(x, y) && !f.isInBossExitRoom(x, y)) {
                        assertTrue("Walkable tile (" + x + "," + y + ") on floor "
                                + floorNum + " must stay reachable", dist[x][y] >= 0);
                    }
                    assertFalse("Object must not cover the start tile",
                            f.isBlockedByObject(x, y) && x == f.startX && y == f.startY);
                }
            }
            for (int i = 0; i < f.rooms.size(); i++) {
                RoomInfo room = f.rooms.get(i);
                if (room.shopType != TenantShopType.BOUTIQUE) {
                    continue;
                }
                boutiqueRooms++;
                boolean hasObject = false;
                for (int j = 0; j < f.spanningSprites.size(); j++) {
                    Floor.SpanningSprite s = f.spanningSprites.get(j);
                    if (room.containsInterior(s.x, s.y)) {
                        hasObject = true;
                        assertTrue(s.spriteKey.startsWith("boutique_"));
                    }
                }
                if (hasObject) {
                    roomsWithObjects++;
                }
            }
        }
        assertTrue("Expected boutique rooms across generated floors", boutiqueRooms > 0);
        assertTrue("Most boutiques should show dedicated objects: "
                + roomsWithObjects + "/" + boutiqueRooms,
                roomsWithObjects * 2 >= boutiqueRooms);
    }

    @Test
    public void boutiqueFacadePosterSlotUsesDedicatedPoster() {
        Floor f = new Floor(FloorType.TENANT, 16, 12);
        RoomInfo boutique = new RoomInfo(0, 2, 2, 12, 6, 1, false);
        boutique.shopType = TenantShopType.BOUTIQUE;
        // offset 1（ポスター枠）はブティック専用ポスター
        assertEquals(MallScreen.DECAL_POSTER_BOUTIQUE,
                LowerMallStyle.shopFacadeNonSignDecalKind(boutique, 3));
        // offset 0 はショーウィンドウのまま
        assertEquals(MallScreen.DECAL_WINDOW_BOUTIQUE,
                LowerMallStyle.shopFacadeNonSignDecalKind(boutique, 4));

        TenantShopType[] others = {
            TenantShopType.GENERAL_STORE, TenantShopType.CAFE, TenantShopType.BOOKSTORE
        };
        for (int i = 0; i < others.length; i++) {
            RoomInfo room = new RoomInfo(0, 2, 2, 12, 6, 1, false);
            room.shopType = others[i];
            for (int x = 3; x <= 11; x++) {
                assertFalse("Boutique poster must not leak to " + others[i],
                        LowerMallStyle.shopFacadeNonSignDecalKind(room, x)
                                == MallScreen.DECAL_POSTER_BOUTIQUE);
            }
        }
    }
}
