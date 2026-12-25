package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #445 第1段階（袋叩き対策：敵配置＋敵AI）の回帰テスト。
 */
public class AntiGankPhase1Test {

    private static Floor openFloor(int w, int h) {
        Floor f = new Floor(FloorType.TENANT, w, h);
        for (int x = 1; x < w - 1; x++) {
            for (int y = 1; y < h - 1; y++) {
                f.tiles[x][y] = Floor.Tile.FLOOR;
            }
        }
        return f;
    }

    @Test
    public void spawnEnemiesRespectsExpandedStartSafeRadiusAndMonsterHouseExclusion() {
        int[] floors = {1, 2, 3, 5, 10, 15, 25, 40};
        long[] seeds = {1L, 7L, 42L, 123L, 999L};
        for (long master : seeds) {
            for (int fNum : floors) {
                long seed = FloorGenerator.floorSeed(master, fNum);
                Floor floor = FloorGenerator.generate(fNum, seed);
                List<Enemy> enemies = FloorGenerator.spawnEnemies(floor, fNum);
                assertFalse("Should spawn enemies on F" + fNum, enemies.isEmpty());

                if (floor.hasMonsterHouse) {
                    boolean startInsideMh = floor.startX >= floor.mhX0 && floor.startX <= floor.mhX1
                            && floor.startY >= floor.mhY0 && floor.startY <= floor.mhY1;
                    assertFalse("Start must not be inside monster house on F" + fNum, startInsideMh);
                }

                for (Enemy e : enemies) {
                    if (e.bossRank != Enemy.BossRank.NONE) {
                        continue;
                    }
                    int md = Math.abs(e.x - floor.startX) + Math.abs(e.y - floor.startY);
                    assertTrue("Enemy at (" + e.x + "," + e.y + ") too close to start ("
                                    + floor.startX + "," + floor.startY + "), dist=" + md,
                            md > FloorGenerator.ENEMY_START_SAFE_RADIUS);
                }
            }
        }
    }

    @Test
    public void spawnEnemiesSpreadsNormalEnemiesAndRemainsDeterministic() {
        int checkedFloors = 0;
        for (long master = 1L; master <= 15L; master++) {
            long seed = FloorGenerator.floorSeed(master, 3);
            Floor floorA = FloorGenerator.generate(3, seed);
            List<Enemy> enemiesA = FloorGenerator.spawnEnemies(floorA, 3);

            // 決定性の確認（同一シードで完全一致）
            Floor floorB = FloorGenerator.generate(3, seed);
            List<Enemy> enemiesB = FloorGenerator.spawnEnemies(floorB, 3);
            assertEquals(enemiesA.size(), enemiesB.size());
            for (int i = 0; i < enemiesA.size(); i++) {
                assertEquals(enemiesA.get(i).x, enemiesB.get(i).x);
                assertEquals(enemiesA.get(i).y, enemiesB.get(i).y);
                assertEquals(enemiesA.get(i).kind, enemiesB.get(i).kind);
            }

            if (floorA.hasMonsterHouse) {
                continue;
            }
            checkedFloors++;
            Set<Integer> usedRooms = new HashSet<Integer>();
            for (int i = 0; i < enemiesA.size(); i++) {
                Enemy ei = enemiesA.get(i);
                int r = floorA.roomId[ei.x][ei.y];
                if (r >= 0) {
                    assertTrue("Two normal enemies spawned in same room " + r, usedRooms.add(r));
                }
                for (int j = i + 1; j < enemiesA.size(); j++) {
                    Enemy ej = enemiesA.get(j);
                    int spacing = Math.abs(ei.x - ej.x) + Math.abs(ei.y - ej.y);
                    assertTrue("Normal enemies spawned too close: spacing=" + spacing,
                            spacing >= FloorGenerator.ENEMY_MIN_SPACING);
                }
            }
        }
        assertTrue("Expected non-MH floors to verify spread", checkedFloors >= 5);
    }

    @Test
    public void shouldEnemyChasePlayerRequiresLosSameRoomOrProximity() {
        Floor floor = openFloor(20, 20);
        // x=7 に壁を立てて左右を分断
        for (int y = 1; y < 19; y++) {
            floor.tiles[7][y] = Floor.Tile.WALL;
        }
        Enemy normalBlocked = new Enemy(Enemy.Kind.GUARD_YOUNG, 9, 10, 1, Enemy.BossRank.NONE, false, 1.0);
        // プレイヤー(5,10)と距離4だが壁越しで別区画 -> 追跡しない
        assertFalse("Wall-blocked normal enemy should not chase",
                MallScreen.shouldEnemyChasePlayer(floor, normalBlocked, 5, 10, 4, false));

        // 棚(SHELF)で遮蔽された場合も追跡しない
        floor.tiles[7][10] = Floor.Tile.SHELF;
        assertFalse("Shelf-blocked normal enemy should not chase",
                MallScreen.shouldEnemyChasePlayer(floor, normalBlocked, 5, 10, 4, false));

        // 視線が通るなら距離4で追跡する
        floor.tiles[7][10] = Floor.Tile.FLOOR;
        assertTrue("Enemy with clear LOS within chaseRange should chase",
                MallScreen.shouldEnemyChasePlayer(floor, normalBlocked, 5, 10, 4, false));

        // 距離外(6 > 5)なら視線が通っていても追跡しない
        assertFalse("Enemy outside chaseRange should not chase",
                MallScreen.shouldEnemyChasePlayer(floor, normalBlocked, 3, 10, 6, false));

        // 至近距離(dist <= 2)なら角・遮蔽越しでも気配で気づく
        floor.tiles[7][10] = Floor.Tile.WALL;
        Enemy nearby = new Enemy(Enemy.Kind.GUARD_YOUNG, 8, 10, 1, Enemy.BossRank.NONE, false, 1.0);
        assertTrue("Nearby enemy within proximity dist should chase",
                MallScreen.shouldEnemyChasePlayer(floor, nearby, 6, 10, 2, false));

        // 同じ部屋(roomId一致)なら棚越しでも追跡する
        floor.tiles[7][10] = Floor.Tile.SHELF;
        floor.roomId[5][10] = 3;
        floor.roomId[9][10] = 3;
        assertTrue("Enemy in the same room should chase",
                MallScreen.shouldEnemyChasePlayer(floor, normalBlocked, 5, 10, 4, false));
        floor.roomId[5][10] = -1;
        floor.roomId[9][10] = -1;

        // SLACK_OFF(サボる店員)は至近距離・視線通過でも追わない
        floor.tiles[7][10] = Floor.Tile.FLOOR;
        Enemy slacker = new Enemy(Enemy.Kind.SLACKING_CLERK, 7, 10, 1, Enemy.BossRank.NONE, false, 1.0);
        assertFalse("SLACK_OFF enemy must never chase",
                MallScreen.shouldEnemyChasePlayer(floor, slacker, 6, 10, 1, false));

        // WIDE_CHASE(おせっかい店員)は視線が通れば距離8で追うが、壁越し距離6では追わない
        Enemy wide = new Enemy(Enemy.Kind.MEDDLESOME_CLERK, 13, 10, 1, Enemy.BossRank.NONE, false, 1.0);
        assertTrue("WIDE_CHASE with clear LOS at dist 8 should chase",
                MallScreen.shouldEnemyChasePlayer(floor, wide, 5, 10, 8, false));
        floor.tiles[9][10] = Floor.Tile.WALL;
        assertFalse("WIDE_CHASE blocked by wall at dist 6 should not chase",
                MallScreen.shouldEnemyChasePlayer(floor, wide, 7, 10, 6, false));

        // ボスは壁越しでもchaseRange内なら追跡維持
        Enemy boss = new Enemy(Enemy.Kind.GUARD_YOUNG, 11, 10, 10, Enemy.BossRank.MID, false, 1.0);
        assertTrue("Boss within chaseRange should still chase",
                MallScreen.shouldEnemyChasePlayer(floor, boss, 7, 10, 4, false));
    }

    @Test
    public void monsterHouseEnemiesBypassLosOnlyWhenAnnounced() {
        Floor floor = openFloor(20, 20);
        floor.hasMonsterHouse = true;
        floor.mhX0 = 10;
        floor.mhX1 = 16;
        floor.mhY0 = 8;
        floor.mhY1 = 14;
        // 遮蔽物を挟む
        for (int y = 1; y < 19; y++) {
            floor.tiles[12][y] = Floor.Tile.WALL;
        }
        Enemy mhEnemy = new Enemy(Enemy.Kind.GUARD_YOUNG, 15, 10, 1, Enemy.BossRank.NONE, false, 1.0);

        // 起動前は壁越しに追わない
        assertFalse("Unannounced monster house enemy should not chase through wall",
                MallScreen.shouldEnemyChasePlayer(floor, mhEnemy, 10, 10, 5, false));

        // 起動後は意図的な大勢戦として視線・距離制限を免除し追跡する
        assertTrue("Announced monster house enemy should chase regardless of LOS",
                MallScreen.shouldEnemyChasePlayer(floor, mhEnemy, 10, 10, 5, true));
        assertTrue("Announced monster house enemy at dist 7 should still chase",
                MallScreen.shouldEnemyChasePlayer(floor, mhEnemy, 8, 10, 7, true));
    }
}
