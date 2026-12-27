package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #586: 下層描画ホットパス用フロア単位キャッシュ（{@link MallScreen.LowerMallStyleCache}）の
 * 全タイル等価性・範囲外一致・無効化条件の単体テスト。
 */
public class LowerMallStyleCacheTest {

    private static Floor createTenantFloorWithShopAndFacility() {
        Floor f = new Floor(FloorType.TENANT, 16, 14);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = Floor.Tile.WALL;
                f.roomId[x][y] = -1;
            }
        }
        // 中央通路
        for (int x = 1; x < f.w - 1; x++) {
            for (int y = 6; y <= 8; y++) {
                f.tiles[x][y] = Floor.Tile.FLOOR;
            }
        }
        // テナント店舗（ブティック: 外壁含む矩形 1..7 x 1..5、内側 2..6 x 2..4）
        RoomInfo boutique = new RoomInfo(1, 1, 1, 7, 5, 1, false);
        boutique.shopType = TenantShopType.BOUTIQUE;
        f.rooms.add(boutique);
        for (int x = 2; x <= 6; x++) {
            for (int y = 2; y <= 4; y++) {
                f.tiles[x][y] = Floor.Tile.FLOOR;
                f.roomId[x][y] = 1;
            }
        }
        f.doors[4][5] = true;
        f.tiles[4][5] = Floor.Tile.FLOOR;

        // 施設（トイレ: 外壁含む矩形 8..14 x 1..5、内側 9..13 x 2..4）
        RoomInfo toilet = new RoomInfo(2, 8, 1, 14, 5, 1, false);
        toilet.facility = Facility.TOILET;
        f.rooms.add(toilet);
        f.facilities.add(new FacilityPlacement(Facility.TOILET, 9, 2, 13, 4));
        for (int x = 9; x <= 13; x++) {
            for (int y = 2; y <= 4; y++) {
                f.tiles[x][y] = Floor.Tile.FLOOR;
                f.roomId[x][y] = 2;
            }
        }
        return f;
    }

    @Test
    public void cachedValuesMatchDirectLowerMallStyleCallsForAllTiles() {
        Floor f = createTenantFloorWithShopAndFacility();
        int floorNumber = 1;
        MallScreen.LowerMallStyleCache cache = new MallScreen.LowerMallStyleCache();
        cache.ensure(f, floorNumber);

        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                assertEquals("floorZone mismatch at (" + x + "," + y + ")",
                        LowerMallStyle.resolveFloorZone(f, x, y),
                        cache.floorZoneAt(x, y));

                if (f.tiles[x][y] == Floor.Tile.WALL) {
                    LowerMallStyle.ShopInteriorStyle directShop =
                            LowerMallStyle.shopInteriorStyleForWall(f, floorNumber, x, y);
                    assertSame("wallShopStyle mismatch at (" + x + "," + y + ")",
                            directShop, cache.wallShopStyleAt(x, y));
                    if (directShop == null) {
                        assertEquals("wallZone mismatch at (" + x + "," + y + ")",
                                LowerMallStyle.resolveWallZone(f, x, y),
                                cache.wallZoneAt(x, y));
                        assertSame("wallTint mismatch at (" + x + "," + y + ")",
                                LowerMallStyle.wallTint(f, floorNumber, x, y),
                                LowerMallStyle.wallTint(floorNumber, cache.wallZoneAt(x, y)));
                    }
                }
            }
        }
    }

    @Test
    public void outOfBoundsLookupsMatchDirectCalls() {
        Floor f = createTenantFloorWithShopAndFacility();
        MallScreen.LowerMallStyleCache cache = new MallScreen.LowerMallStyleCache();
        cache.ensure(f, 5);

        int[][] coords = {
                {-1, 0}, {0, -1}, {f.w, 0}, {0, f.h}, {-1, -1}, {f.w, f.h}
        };
        for (int[] c : coords) {
            int x = c[0];
            int y = c[1];
            assertEquals(LowerMallStyle.resolveFloorZone(f, x, y), cache.floorZoneAt(x, y));
            assertNull(cache.wallShopStyleAt(x, y));
            assertEquals(LowerMallStyle.resolveWallZone(f, x, y), cache.wallZoneAt(x, y));
        }
    }

    @Test
    public void cacheInvalidatesOnFloorInstanceAndTierChanges() {
        Floor first = createTenantFloorWithShopAndFacility();
        Floor second = new Floor(FloorType.SUPERMARKET, 10, 10);
        MallScreen.LowerMallStyleCache cache = new MallScreen.LowerMallStyleCache();

        cache.ensure(first, 1);
        assertTrue(cache.matches(first, 1));
        assertTrue(cache.matches(first, 50));
        assertFalse(cache.matches(first, 51));
        assertFalse(cache.matches(second, 1));

        // 上層へ切替: 配列確保せず、wallTintは上層デフォルトを返す
        cache.ensure(first, 51);
        assertTrue(cache.matches(first, 51));
        assertNull(cache.wallShopStyleAt(3, 1));
        assertSame(LowerMallStyle.wallTint(first, 51, 3, 1),
                LowerMallStyle.wallTint(51, cache.wallZoneAt(3, 1)));

        // 別フロア（下層）へ切替: 新フロアの値へ再構築される
        cache.ensure(second, 2);
        assertTrue(cache.matches(second, 2));
        assertEquals(LowerMallStyle.FloorZone.SUPERMARKET, cache.floorZoneAt(5, 5));
    }
}
