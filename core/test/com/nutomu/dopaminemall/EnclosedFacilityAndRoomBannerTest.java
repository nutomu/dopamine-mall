package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #447 第1段階:
 * 施設・店舗の閉空間統一（壁＋入口ドア）・少数4店種割り当て・
 * 中央部屋名バナーの表示条件（閉空間かつ初回入室のみ）を検証する単体テスト。
 */
public class EnclosedFacilityAndRoomBannerTest {

    @Test
    public void allGeneratedFacilitiesAreEnclosedRoomsWithEntrancesAndFullReachability() {
        int totalFacilities = 0;
        int tenantFloorCount = 0;
        int nonTenantFacilityCount = 0;

        for (int floorNum = 1; floorNum <= 60; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 44700L + floorNum * 31L);
            if (f.type == FloorType.TENANT) {
                tenantFloorCount++;
            }

            // 全歩行可能タイルの到達可能性を維持していること
            int[][] dist = f.distancesFrom(f.startX, f.startY);
            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    // ボス階の奥の小部屋は施錠中到達不能が正しい（Issue #800）。
                    if (f.isWalkable(x, y) && !f.isInBossExitRoom(x, y)) {
                        assertTrue("Walkable tile (" + x + "," + y + ") must be reachable on floor " + floorNum,
                                dist[x][y] >= 0);
                    }
                }
            }

            for (FacilityPlacement fp : f.facilities) {
                totalFacilities++;
                if (f.type != FloorType.TENANT) {
                    nonTenantFacilityCount++;
                }
                assertTrue("Facility must be enclosed in a room on floor " + floorNum,
                        fp.isEnclosedRoom());
                RoomInfo info = f.roomInfoById(fp.roomId);
                assertNotNull("Facility roomId must map to RoomInfo on floor " + floorNum, info);
                assertTrue("Facility room must have at least one entrance door", info.hasEntrance());
                assertEquals(fp.kind, info.facility);
                assertNull("Facility room must not also have a tenant shopType", info.shopType);
                assertFalse("Facility room must not be bossRoom", info.bossRoom);

                // 外周が壁またはドアで閉じられていること
                int doorCount = 0;
                for (int x = info.x0; x <= info.x1; x++) {
                    for (int y = info.y0; y <= info.y1; y++) {
                        boolean perimeter = (x == info.x0 || x == info.x1 || y == info.y0 || y == info.y1);
                        if (perimeter) {
                            if (f.doors[x][y]) {
                                assertEquals(Floor.Tile.FLOOR, f.tiles[x][y]);
                                assertEquals(-1, f.roomId[x][y]);
                                doorCount++;
                            } else {
                                assertEquals("Perimeter must be WALL at (" + x + "," + y + ")",
                                        Floor.Tile.WALL, f.tiles[x][y]);
                            }
                        } else {
                            assertEquals("Interior must belong to facility roomId",
                                    fp.roomId, f.roomId[x][y]);
                        }
                    }
                }
                assertTrue("Facility room perimeter must have >= 1 door", doorCount >= 1);
            }
        }

        assertTrue("Expected tenant floors across 60 floors", tenantFloorCount > 0);
        assertTrue("Expected enclosed facilities across 60 floors", totalFacilities > 20);
        assertTrue("Expected dedicated enclosed facility rooms on non-tenant floors", nonTenantFacilityCount > 0);
    }

    @Test
    public void tenantRoomsReceiveDeterministicShopTypesAcrossAllFourKinds() {
        Set<TenantShopType> seen = new HashSet<TenantShopType>();
        for (int floorNum = 1; floorNum <= 30; floorNum++) {
            long seed = 99000L + floorNum * 17L;
            Floor f1 = FloorGenerator.generate(floorNum, seed);
            Floor f2 = FloorGenerator.generate(floorNum, seed);

            assertEquals("Room count must be deterministic for same seed",
                    f1.rooms.size(), f2.rooms.size());
            for (int i = 0; i < f1.rooms.size(); i++) {
                RoomInfo r1 = f1.rooms.get(i);
                RoomInfo r2 = f2.rooms.get(i);
                assertEquals(r1.roomId, r2.roomId);
                assertEquals(r1.facility, r2.facility);
                assertEquals(r1.shopType, r2.shopType);
                if (r1.shopType != null) {
                    seen.add(r1.shopType);
                }
            }
        }
        assertEquals("All 4 initial tenant shop types should appear",
                TenantShopType.values().length, seen.size());
    }

    @Test
    public void roomBannerShowsOnlyOnFirstEntryToEnclosedNonBossRoom() {
        Floor f = new Floor(FloorType.TENANT, 20, 15);
        // 施設部屋（入口あり）
        int facRoomId = f.addRoom(2, 2, 7, 6);
        f.roomId[4][6] = -1;
        f.doors[4][6] = true;
        RoomInfo facRoom = new RoomInfo(facRoomId, 2, 2, 7, 6, 1, false);
        facRoom.facility = Facility.GAME_CENTER;
        f.rooms.add(facRoom);

        // テナント店舗部屋（入口あり）
        int shopRoomId = f.addRoom(10, 2, 15, 6);
        f.roomId[12][6] = -1;
        f.doors[12][6] = true;
        RoomInfo shopRoom = new RoomInfo(shopRoomId, 10, 2, 15, 6, 1, false);
        shopRoom.shopType = TenantShopType.CAFE;
        f.rooms.add(shopRoom);

        // 入口なし部屋（doorCount=0）
        int noDoorRoomId = f.addRoom(2, 9, 6, 13);
        RoomInfo noDoorRoom = new RoomInfo(noDoorRoomId, 2, 9, 6, 13, 0, false);
        noDoorRoom.facility = Facility.TOILET;
        f.rooms.add(noDoorRoom);

        // ボス部屋
        int bossRoomId = f.addRoom(10, 9, 15, 13);
        f.roomId[12][9] = -1;
        f.doors[12][9] = true;
        RoomInfo bossRoom = new RoomInfo(bossRoomId, 10, 9, 15, 13, 1, true);
        f.rooms.add(bossRoom);

        Set<Integer> announced = new HashSet<Integer>();

        // 通路（roomId == -1）では表示しない
        assertNull(MallScreen.resolveRoomEntryBannerTitle(f, 1, 1, announced));
        // ドアタイル（roomId == -1）では表示しない
        assertNull(MallScreen.resolveRoomEntryBannerTitle(f, 4, 6, announced));
        // 入口なし部屋では表示しない
        assertNull(MallScreen.resolveRoomEntryBannerTitle(f, 4, 11, announced));
        // ボス部屋では表示しない
        assertNull(MallScreen.resolveRoomEntryBannerTitle(f, 12, 11, announced));

        // 施設部屋の初回入室で表示され、再入室では表示されない
        assertEquals(Facility.GAME_CENTER.label(),
                MallScreen.resolveRoomEntryBannerTitle(f, 4, 4, announced));
        assertNull("Re-entry to same facility room must not repeat banner",
                MallScreen.resolveRoomEntryBannerTitle(f, 5, 4, announced));

        // テナント店舗の初回入室で店種名が表示され、再入室では表示されない
        assertEquals(TenantShopType.CAFE.label(),
                MallScreen.resolveRoomEntryBannerTitle(f, 12, 4, announced));
        assertNull("Re-entry to same tenant room must not repeat banner",
                MallScreen.resolveRoomEntryBannerTitle(f, 13, 4, announced));
    }
}
