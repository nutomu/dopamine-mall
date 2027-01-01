package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/** GimmickLogic（Issue #99：ギミック・カート押し・視線判定の純粋ロジック）の単体テスト。 */
public class GimmickLogicTest {

    private static Floor makeOpenFloor(int w, int h) {
        Floor f = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                boolean border = (x == 0 || y == 0 || x == w - 1 || y == h - 1);
                f.tiles[x][y] = border ? Floor.Tile.WALL : Floor.Tile.FLOOR;
            }
        }
        return f;
    }

    @Test
    public void hasLineOfSightClearStraightAndDiagonal() {
        Floor f = makeOpenFloor(10, 10);
        assertTrue(GimmickLogic.hasLineOfSight(f, 2, 2, 7, 2));
        assertTrue(GimmickLogic.hasLineOfSight(f, 2, 2, 7, 7));
        assertTrue(GimmickLogic.hasLineOfSight(f, 3, 3, 3, 3));
    }

    @Test
    public void hasLineOfSightBlockedByWallInMiddleButNotEndpoints() {
        Floor f = makeOpenFloor(10, 10);
        f.tiles[5][2] = Floor.Tile.WALL;
        assertFalse("Wall between points blocks LOS",
                GimmickLogic.hasLineOfSight(f, 2, 2, 7, 2));
        // 始点・終点自体は壁でも中間タイルが歩行可能なら true（仕様通り）
        f.tiles[5][2] = Floor.Tile.FLOOR;
        f.tiles[7][2] = Floor.Tile.WALL;
        assertTrue("Endpoint tile is not checked",
                GimmickLogic.hasLineOfSight(f, 2, 2, 7, 2));
    }

    @Test
    public void canPushCartRespectsWallsPlayerBossRoomAndOtherCart() {
        Floor f = makeOpenFloor(10, 10);
        Floor.Cart cart = new Floor.Cart(4, 4);
        f.carts.add(cart);

        // 空き床へは押せる
        assertTrue(GimmickLogic.canPushCart(f, cart, 1, 0, 2, 2, null));

        // プレイヤーがいるマスへは押せない
        assertFalse(GimmickLogic.canPushCart(f, cart, 1, 0, 5, 4, null));

        // 壁へは押せない
        f.tiles[5][4] = Floor.Tile.WALL;
        assertFalse(GimmickLogic.canPushCart(f, cart, 1, 0, 2, 2, null));
        f.tiles[5][4] = Floor.Tile.FLOOR;

        // 階段（FLOOR以外）へは押せない
        f.tiles[5][4] = Floor.Tile.STAIRS;
        assertFalse(GimmickLogic.canPushCart(f, cart, 1, 0, 2, 2, null));
        f.tiles[5][4] = Floor.Tile.FLOOR;

        // 別のカートがあるマスへは押せない
        Floor.Cart other = new Floor.Cart(5, 4);
        f.carts.add(other);
        assertFalse(GimmickLogic.canPushCart(f, cart, 1, 0, 2, 2, null));
        f.carts.remove(other);

        // ボス部屋へは押せない
        f.hasBossRoom = true;
        f.bossRoomX0 = 5;
        f.bossRoomY0 = 3;
        f.bossRoomX1 = 7;
        f.bossRoomY1 = 5;
        assertFalse(GimmickLogic.canPushCart(f, cart, 1, 0, 2, 2, null));
    }

    @Test
    public void canPushCartBlockedByDepositNpc() {
        Floor f = makeOpenFloor(10, 10);
        for (int x = 2; x <= 7; x++) {
            for (int y = 2; y <= 7; y++) {
                f.roomId[x][y] = 0;
            }
        }
        DepositNpc npcs = new DepositNpc();
        // 確実に1体以上スポーンするシードを探す
        for (int seed = 0; seed < 50 && npcs.floorNpcs().isEmpty(); seed++) {
            npcs.spawnForFloor(f, 2, false, Collections.<Enemy>emptyList(),
                    Collections.<Item>emptyList(), null, new Random(seed));
        }
        assertFalse("Expected at least one DepositNpc spawned", npcs.floorNpcs().isEmpty());
        DepositNpc.FloorNpc npc = npcs.floorNpcs().get(0);
        Floor.Cart cart = new Floor.Cart(npc.x - 1, npc.y);
        f.carts.add(cart);
        assertFalse("Cart cannot be pushed onto a DepositNpc tile",
                GimmickLogic.canPushCart(f, cart, 1, 0, 1, 1, npcs));
    }

    @Test
    public void randomWarpDestinationExcludesBlockedEntitiesAndReturnsOnlyOpenTile() {
        // 内部タイルは 2x2 のみ: (1,1), (2,1), (1,2), (2,2)
        Floor f = makeOpenFloor(4, 4);
        f.escX = 1;
        f.escY = 1;
        f.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 2, 1));
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(new Enemy(Enemy.Kind.DOPAKID_MALE, 1, 2, 1));
        // 残る唯一の空きタイルは (2,2)
        int[] dest = GimmickLogic.randomWarpDestination(f, 0, 0, enemies, null, new Random(42L));
        assertNotNull(dest);
        assertEquals(2, dest[0]);
        assertEquals(2, dest[1]);

        // 主人公を (2,2) に置くと候補ゼロになり null を返す
        int[] none = GimmickLogic.randomWarpDestination(f, 2, 2, enemies, null, new Random(42L));
        assertNull(none);
    }

    @Test
    public void randomWarpDestinationExcludesBossRoomAndCart() {
        Floor f = makeOpenFloor(5, 5);
        // 内部 3x3 = (1..3, 1..3)
        // ボス部屋を (1,1)-(2,3) に設定 → 残りは (3,1), (3,2), (3,3)
        f.hasBossRoom = true;
        f.bossRoomX0 = 1;
        f.bossRoomY0 = 1;
        f.bossRoomX1 = 2;
        f.bossRoomY1 = 3;
        f.carts.add(new Floor.Cart(3, 1));
        f.carts.add(new Floor.Cart(3, 2));

        int[] dest = GimmickLogic.randomWarpDestination(
                f, 0, 0, Collections.<Enemy>emptyList(), null, new Random(7L));
        assertNotNull(dest);
        assertEquals(3, dest[0]);
        assertEquals(3, dest[1]);
    }

    @Test
    public void healFloorAmountHasMinimumOfOne() {
        assertEquals(1, GimmickLogic.healFloorAmount(10, 0.01));
        assertEquals(5, GimmickLogic.healFloorAmount(100, 0.05));
    }

    @Test
    public void applyHealFloorToEnemiesHealsOnlyDamagedEnemiesOnHealGimmick() {
        Floor f = makeOpenFloor(8, 8);
        f.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 3, 3));
        f.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.DP, 5, 5));

        Enemy damagedOnHeal = new Enemy(Enemy.Kind.DOPAKID_MALE, 3, 3, 10);
        int expectedHeal = GimmickLogic.healFloorAmount(damagedOnHeal.maxHp, 0.05);
        int startHp = Math.max(1, damagedOnHeal.maxHp - expectedHeal - 10);
        damagedOnHeal.hp = startHp;

        Enemy fullOnHeal = new Enemy(Enemy.Kind.DOPAKID_MALE, 3, 3, 10);
        fullOnHeal.hp = fullOnHeal.maxHp;

        Enemy damagedOnDp = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 10);
        int dpStartHp = Math.max(1, damagedOnDp.maxHp - 20);
        damagedOnDp.hp = dpStartHp;

        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(damagedOnHeal);
        enemies.add(fullOnHeal);
        enemies.add(damagedOnDp);

        int healed = GimmickLogic.applyHealFloorToEnemies(f, enemies, 0.05);
        assertEquals(1, healed);
        assertEquals(Math.min(damagedOnHeal.maxHp, startHp + expectedHeal), damagedOnHeal.hp);
        assertEquals(fullOnHeal.maxHp, fullOnHeal.hp);
        assertEquals(dpStartHp, damagedOnDp.hp);
    }

    @Test
    public void enemyOnSlipperyExemptsCleaner() {
        Floor f = makeOpenFloor(8, 8);
        f.slippery[4][4] = true;

        Enemy dopakid = new Enemy(Enemy.Kind.DOPAKID_MALE, 4, 4, 1);
        Enemy cleaner = new Enemy(Enemy.Kind.CLEANER, 4, 4, 1);
        assertTrue(GimmickLogic.enemyOnSlippery(f, dopakid));
        assertFalse("Cleaner never slips on slippery tiles",
                GimmickLogic.enemyOnSlippery(f, cleaner));
    }

    @Test
    public void calcMineDamageWithinExpectedRangeAndAtLeastOne() {
        Random rng = new Random(123L);
        for (int i = 0; i < 50; i++) {
            int dmg = GimmickLogic.calcMineDamage(20, 10, rng);
            // base + floor/2 = 25, range [25 * 0.875, 25 * 1.125] = [22, 28]
            assertTrue("Expected mine damage in [21, 29], got " + dmg,
                    dmg >= 21 && dmg <= 29);
        }
        assertEquals(1, GimmickLogic.calcMineDamage(0, 0, new Random(1L)));
    }

    @Test
    public void switchFloorRngIsDeterministicPerCoordinatesAndFloor() {
        Random r1 = GimmickLogic.switchFloorRng(100L, 200L, 5, 10, 12);
        Random r2 = GimmickLogic.switchFloorRng(100L, 200L, 5, 10, 12);
        Random rOther = GimmickLogic.switchFloorRng(100L, 200L, 5, 11, 12);
        int v1 = r1.nextInt(100000);
        int v2 = r2.nextInt(100000);
        assertEquals(v1, v2);
        assertNotEquals(v1, rOther.nextInt(100000));
    }

    @Test
    public void switchItemTileSelectsOnlyOpenAdjacentTile() {
        Floor f = makeOpenFloor(8, 8);
        // 主人公 (4,4) の周囲8マスのうち、(5,5) だけ空きにして他を塞ぐ
        f.tiles[3][3] = Floor.Tile.WALL;
        f.tiles[4][3] = Floor.Tile.WALL;
        f.tiles[5][3] = Floor.Tile.WALL;
        f.escX = 3;
        f.escY = 4;
        f.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 5, 4));
        f.carts.add(new Floor.Cart(3, 5));
        List<Item> items = new ArrayList<Item>();
        items.add(new Item(Item.Kind.SWEETS, 4, 5));

        int[] pos = GimmickLogic.switchItemTile(
                f, 4, 4, Collections.<Enemy>emptyList(), items, null, new Random(1L));
        assertNotNull(pos);
        assertEquals(5, pos[0]);
        assertEquals(5, pos[1]);

        // (5,5) も敵で塞ぐと null
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 5, 1));
        assertNull(GimmickLogic.switchItemTile(
                f, 4, 4, enemies, items, null, new Random(1L)));
    }

    @Test
    public void switchMonsterHouseBoundsAndSpawnTilesExcludeAdjacentAndBossRoom() {
        Floor f = makeOpenFloor(12, 12);
        // 部屋0を (2,2)-(7,7) に設定
        for (int x = 2; x <= 7; x++) {
            for (int y = 2; y <= 7; y++) {
                f.roomId[x][y] = 0;
            }
        }
        int[] roomBounds = GimmickLogic.switchMonsterHouseBounds(f, 4, 4);
        assertArrayEquals(new int[]{2, 2, 7, 7}, roomBounds);

        // 廊下（roomId == -1）では主人公中心の 5x5 に収まる
        int[] corridorBounds = GimmickLogic.switchMonsterHouseBounds(f, 9, 9);
        assertArrayEquals(new int[]{7, 7, 10, 10}, corridorBounds);

        // ボス部屋を (6,2)-(7,7) に置くと、候補から主人公隣接(3..5,3..5)とボス部屋が除外される
        f.hasBossRoom = true;
        f.bossRoomX0 = 6;
        f.bossRoomY0 = 2;
        f.bossRoomX1 = 7;
        f.bossRoomY1 = 7;
        List<int[]> tiles = GimmickLogic.switchMonsterHouseSpawnTiles(
                f, 4, 4, roomBounds, Collections.<Enemy>emptyList(), null);
        assertFalse(tiles.isEmpty());
        for (int[] t : tiles) {
            assertTrue("Must not spawn adjacent to player",
                    GimmickLogic.chebyshev(t[0], t[1], 4, 4) > 1);
            assertFalse("Must not spawn in boss room",
                    f.isInBossRoom(t[0], t[1]));
            assertEquals(0, f.roomId[t[0]][t[1]]);
        }
    }

    @Test
    public void enemySlipperyExpiresAfterDurationTurns() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        f.markEnemySlippery(3, 4);
        assertTrue(f.slippery[3][4]);
        assertEquals(Floor.ENEMY_SLIPPERY_DURATION_TURNS, f.slipperyRemainingTurns[3][4]);

        for (int t = 1; t < Floor.ENEMY_SLIPPERY_DURATION_TURNS; t++) {
            assertEquals(0, f.tickTemporarySlippery());
            assertTrue("Should remain slippery before expiry (turn " + t + ")", f.slippery[3][4]);
        }
        assertEquals(1, f.tickTemporarySlippery());
        assertFalse("Enemy slippery tile should dry up after duration", f.slippery[3][4]);
        assertEquals(0, f.slipperyRemainingTurns[3][4]);
    }

    @Test
    public void permanentFloorSlipperyNeverExpiresEvenIfEnemyWalksOverIt() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        f.slippery[5][5] = true; // フロア生成時の恒久ギミック（remainingTurns == 0）
        f.markEnemySlippery(5, 5);
        assertEquals(0, f.slipperyRemainingTurns[5][5]);

        for (int t = 0; t < Floor.ENEMY_SLIPPERY_DURATION_TURNS + 20; t++) {
            assertEquals(0, f.tickTemporarySlippery());
            assertTrue("Permanent slippery tile must stay slippery", f.slippery[5][5]);
        }
    }

    @Test
    public void enemySlipperyRefreshesTimerAndIgnoresNonFloorTiles() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        f.tiles[2][2] = Floor.Tile.STAIRS;
        f.tiles[2][3] = Floor.Tile.WALL;
        f.markEnemySlippery(2, 2);
        f.markEnemySlippery(2, 3);
        assertFalse(f.slippery[2][2]);
        assertFalse(f.slippery[2][3]);

        f.markEnemySlippery(6, 6, 5);
        f.tickTemporarySlippery();
        f.tickTemporarySlippery();
        assertEquals(3, f.slipperyRemainingTurns[6][6]);
        // 清掃員が再度通過したら残りターンが延長される
        f.markEnemySlippery(6, 6, 5);
        assertEquals(5, f.slipperyRemainingTurns[6][6]);
    }

    @Test
    public void randomWarpDestinationExcludesBossEntranceAndExitDoors() {
        // 内部タイルは 2x2: (1,1)=player, (2,1)=bossDoor, (1,2)=bossExitDoor, (2,2)=wall
        Floor f = makeOpenFloor(4, 4);
        f.hasBossRoom = true;
        f.bossDoorX = 2;
        f.bossDoorY = 1;
        f.bossEntranceSealed = false;
        f.hasBossExitRoom = true;
        f.bossExitDoorX = 1;
        f.bossExitDoorY = 2;
        f.bossExitDoorLocked = false;
        f.tiles[2][2] = Floor.Tile.WALL;

        // 候補がボス入口ドア・奥扉しか残らない場合は null
        assertNull("Unsealed boss entrance and unlocked exit doors must be excluded",
                GimmickLogic.randomWarpDestination(f, 1, 1, Collections.<Enemy>emptyList(), null, new Random(7L)));

        // 通常タイル (2,2) を1マスだけ開ければ必ずそこが選ばれる
        f.tiles[2][2] = Floor.Tile.FLOOR;
        int[] dest = GimmickLogic.randomWarpDestination(f, 1, 1, Collections.<Enemy>emptyList(), null, new Random(7L));
        assertNotNull(dest);
        assertEquals(2, dest[0]);
        assertEquals(2, dest[1]);
    }

    @Test
    public void canPushCartExcludesBossEntranceAndExitDoors() {
        Floor f = makeOpenFloor(8, 8);
        f.hasBossRoom = true;
        f.bossRoomX0 = 2;
        f.bossRoomY0 = 1;
        f.bossRoomX1 = 5;
        f.bossRoomY1 = 2;
        f.bossDoorX = 3;
        f.bossDoorY = 3;
        f.bossEntranceSealed = false;
        f.hasBossExitRoom = true;
        f.bossExitX0 = 2;
        f.bossExitY0 = 5;
        f.bossExitX1 = 5;
        f.bossExitY1 = 6;
        f.bossExitDoorX = 3;
        f.bossExitDoorY = 4;
        f.bossExitDoorLocked = false;

        // 未封鎖のボス部屋入口ドアへは押し込めない
        Floor.Cart cartNearEntrance = new Floor.Cart(2, 3);
        f.carts.add(cartNearEntrance);
        assertFalse("Unsealed boss entrance door must block cart push",
                GimmickLogic.canPushCart(f, cartNearEntrance, 1, 0, 1, 3, null));
        // 通常床方向への押し込みは従来どおり許可
        assertTrue("Normal floor tile must allow cart push",
                GimmickLogic.canPushCart(f, cartNearEntrance, -1, 0, 2, 4, null));

        // 開放後のボス部屋奥扉へは押し込めない
        Floor.Cart cartNearExit = new Floor.Cart(2, 4);
        f.carts.add(cartNearExit);
        assertFalse("Unlocked boss exit door must block cart push",
                GimmickLogic.canPushCart(f, cartNearExit, 1, 0, 1, 4, null));
    }

    @Test
    public void switchItemTileExcludesBossEntranceAndExitDoorsAndFallsBackToNull() {
        Floor f = makeOpenFloor(8, 8);
        // 主人公 (4,4) の周囲8マスを壁で埋め、未封鎖ボス入口ドア (5,4) と開放後奥扉 (4,5) だけ床にする
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx != 0 || dy != 0) {
                    f.tiles[4 + dx][4 + dy] = Floor.Tile.WALL;
                }
            }
        }
        f.tiles[5][4] = Floor.Tile.FLOOR;
        f.tiles[4][5] = Floor.Tile.FLOOR;
        f.hasBossRoom = true;
        f.bossDoorX = 5;
        f.bossDoorY = 4;
        f.bossEntranceSealed = false;
        f.hasBossExitRoom = true;
        f.bossExitDoorX = 4;
        f.bossExitDoorY = 5;
        f.bossExitDoorLocked = false;

        // 候補がボス入口ドア・奥扉のみの場合は null（呼び出し側で主人公足元へフォールバック）
        assertNull("Boss entrance and exit doors must be excluded from switchItemTile",
                GimmickLogic.switchItemTile(
                        f, 4, 4, Collections.<Enemy>emptyList(), Collections.<Item>emptyList(), null, new Random(1L)));

        // 封鎖・施錠状態でも変わらず null
        f.bossEntranceSealed = true;
        f.bossExitDoorLocked = true;
        assertNull("Sealed/locked boss doors must also be excluded from switchItemTile",
                GimmickLogic.switchItemTile(
                        f, 4, 4, Collections.<Enemy>emptyList(), Collections.<Item>emptyList(), null, new Random(1L)));

        // 通常床 (3,4) を1マス開けると、未封鎖状態でも必ずその通常床だけが選ばれる
        f.bossEntranceSealed = false;
        f.bossExitDoorLocked = false;
        f.tiles[3][4] = Floor.Tile.FLOOR;
        for (int seed = 0; seed < 20; seed++) {
            int[] pos = GimmickLogic.switchItemTile(
                    f, 4, 4, Collections.<Enemy>emptyList(), Collections.<Item>emptyList(), null, new Random(seed));
            assertNotNull(pos);
            assertEquals(3, pos[0]);
            assertEquals(4, pos[1]);
        }
    }

    @Test
    public void switchMonsterHouseSpawnTilesExcludesBossEntranceAndExitDoorsAndReturnsEmptyFallback() {
        Floor f = makeOpenFloor(10, 10);
        // 廊下（roomId == -1）で主人公 (5,5) 中心の 5x5 (3..7, 3..7) を壁で埋める
        for (int x = 3; x <= 7; x++) {
            for (int y = 3; y <= 7; y++) {
                if (x != 5 || y != 5) {
                    f.tiles[x][y] = Floor.Tile.WALL;
                }
            }
        }
        // 非隣接マス (7,5) を未封鎖ボス入口ドア、(5,7) を開放後ボス奥扉にする
        f.tiles[7][5] = Floor.Tile.FLOOR;
        f.tiles[5][7] = Floor.Tile.FLOOR;
        f.hasBossRoom = true;
        f.bossDoorX = 7;
        f.bossDoorY = 5;
        f.bossEntranceSealed = false;
        f.hasBossExitRoom = true;
        f.bossExitDoorX = 5;
        f.bossExitDoorY = 7;
        f.bossExitDoorLocked = false;

        int[] bounds = GimmickLogic.switchMonsterHouseBounds(f, 5, 5);
        List<int[]> onlyDoors = GimmickLogic.switchMonsterHouseSpawnTiles(
                f, 5, 5, bounds, Collections.<Enemy>emptyList(), null);
        assertTrue("When only boss doors remain, spawn tile list must be empty", onlyDoors.isEmpty());

        // 非隣接の通常床 (3,5) を1マス開けると、その通常床だけが候補に入る
        f.tiles[3][5] = Floor.Tile.FLOOR;
        List<int[]> withNormal = GimmickLogic.switchMonsterHouseSpawnTiles(
                f, 5, 5, bounds, Collections.<Enemy>emptyList(), null);
        assertEquals(1, withNormal.size());
        assertEquals(3, withNormal.get(0)[0]);
        assertEquals(5, withNormal.get(0)[1]);
    }
}
