package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #876: 敵側の近接攻撃（通常・倍速・混乱・割引シール等の付随効果）が
 * ボス部屋境界をまたいで発生しないことの検証テスト。
 */
public class EnemyBossBoundaryMeleeTest {

    private static class BossDoorSetup {
        final MallScreen screen;
        final int doorX;
        final int doorY;
        final int innerX;
        final int innerY;

        BossDoorSetup(MallScreen screen, int doorX, int doorY, int innerX, int innerY) {
            this.screen = screen;
            this.doorX = doorX;
            this.doorY = doorY;
            this.innerX = innerX;
            this.innerY = innerY;
        }
    }

    private static BossDoorSetup createBossDoorSetup() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 10;
        screen.loadFloorWithSeed(20261225L);
        Floor floor = screen.floor;
        assertTrue("10F must have a boss room", floor.hasBossRoom);

        int doorX = floor.bossDoorX;
        int doorY = floor.bossDoorY;
        assertFalse("bossDoor itself must be outside boss room", floor.isInBossRoom(doorX, doorY));

        int innerX = -1;
        int innerY = -1;
        for (int dy = -1; dy <= 1 && innerX < 0; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                int tx = doorX + dx;
                int ty = doorY + dy;
                if (floor.isInBossRoom(tx, ty) && floor.isWalkable(tx, ty)) {
                    innerX = tx;
                    innerY = ty;
                    break;
                }
            }
        }
        assertTrue("walkable boss-room interior tile adjacent to bossDoor must exist", innerX >= 0);

        // テスト対象以外の敵・カートをクリアし、入口封鎖も解除した状態から開始する
        screen.enemies.clear();
        floor.carts.clear();
        floor.bossEntranceSealed = false;
        screen.bossRoomActivated = true;
        screen.playerHp = screen.playerMaxHp();
        screen.dopamine = 100f;
        return new BossDoorSetup(screen, doorX, doorY, innerX, innerY);
    }

    private static int[] findAdjacentTileOnSide(Floor floor, int cx, int cy, boolean inBossRoom,
            int excludeX, int excludeY) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                int tx = cx + dx;
                int ty = cy + dy;
                if (tx == excludeX && ty == excludeY) continue;
                if (floor.inBounds(tx, ty)
                        && floor.isWalkable(tx, ty)
                        && floor.isInBossRoom(tx, ty) == inBossRoom) {
                    return new int[] { tx, ty };
                }
            }
        }
        return null;
    }

    @Test
    public void isSameBossRoomSideChecksBoundaryAndNoBossRoom() {
        BossDoorSetup setup = createBossDoorSetup();
        Floor floor = setup.screen.floor;

        Enemy innerBoss = new Enemy(Enemy.Kind.PART_TIME_WORKER, setup.innerX, setup.innerY, 10, true);
        Enemy doorEnemy = new Enemy(Enemy.Kind.PART_TIME_WORKER, setup.doorX, setup.doorY, 10);

        assertFalse("boss inside room vs player on bossDoor must be different side",
                MallScreen.isSameBossRoomSide(floor, innerBoss, setup.doorX, setup.doorY));
        assertFalse("enemy on bossDoor vs player inside room must be different side",
                MallScreen.isSameBossRoomSide(floor, doorEnemy, setup.innerX, setup.innerY));

        int[] otherInner = findAdjacentTileOnSide(floor, setup.innerX, setup.innerY, true,
                setup.doorX, setup.doorY);
        assertNotNull(otherInner);
        assertTrue("both inside boss room must be same side",
                MallScreen.isSameBossRoomSide(floor, innerBoss, otherInner[0], otherInner[1]));

        int[] otherOuter = findAdjacentTileOnSide(floor, setup.doorX, setup.doorY, false,
                setup.innerX, setup.innerY);
        assertNotNull(otherOuter);
        assertTrue("both outside boss room must be same side",
                MallScreen.isSameBossRoomSide(floor, doorEnemy, otherOuter[0], otherOuter[1]));

        // ボス部屋なしフロア・null は常に true
        Floor normalFloor = new Floor(FloorType.TENANT, 10, 10);
        assertTrue(MallScreen.isSameBossRoomSide(normalFloor, doorEnemy, 5, 5));
        assertTrue(MallScreen.isSameBossRoomSide(null, doorEnemy, 5, 5));
        assertTrue(MallScreen.isSameBossRoomSide(floor, null, setup.doorX, setup.doorY));
    }

    @Test
    public void bossInsideRoomCannotMeleePlayerOnBossDoorAndStaysInside() {
        BossDoorSetup setup = createBossDoorSetup();
        MallScreen screen = setup.screen;

        Enemy boss = new Enemy(Enemy.Kind.PART_TIME_WORKER, setup.innerX, setup.innerY, 10, true);
        screen.enemies.add(boss);
        screen.playerX = setup.doorX;
        screen.playerY = setup.doorY;
        int hpBefore = screen.playerHp;

        for (int t = 0; t < 10; t++) {
            screen.enemyTurn();
            assertEquals("boss inside room must not damage player on bossDoor", hpBefore, screen.playerHp);
            assertTrue("boss must remain inside boss room", screen.floor.isInBossRoom(boss.x, boss.y));
        }
    }

    @Test
    public void outsideDiscountClerkCannotMeleeOrApplyStickerAcrossBossBoundary() {
        BossDoorSetup setup = createBossDoorSetup();
        MallScreen screen = setup.screen;

        Enemy clerk = new Enemy(Enemy.Kind.DISCOUNT_CLERK, setup.doorX, setup.doorY, 10);
        screen.enemies.add(clerk);
        screen.playerX = setup.innerX;
        screen.playerY = setup.innerY;
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        weapon.enhanceLevel = 3;
        screen.equippedWeapon = weapon;
        int hpBefore = screen.playerHp;

        for (int t = 0; t < 20; t++) {
            screen.enemyTurn();
            assertEquals("outside enemy must not damage player inside boss room", hpBefore, screen.playerHp);
            assertEquals("outside discount clerk must not degrade weapon across boss boundary",
                    3, weapon.enhanceLevel);
            assertFalse("outside enemy must not step into boss room",
                    screen.floor.isInBossRoom(clerk.x, clerk.y));
        }
    }

    @Test
    public void fastAndConfusedEnemiesCannotMeleeAcrossBossBoundary() {
        // 1. 速い敵（DOUBLE_SPEED + HASTE）が入口ドア越しに隣接：攻撃せず境界も越えない
        BossDoorSetup fastSetup = createBossDoorSetup();
        MallScreen fastScreen = fastSetup.screen;
        Enemy dog = new Enemy(Enemy.Kind.ESCAPED_DOG, fastSetup.doorX, fastSetup.doorY, 10);
        dog.status.apply(StatusEffect.Kind.HASTE, 20, false);
        fastScreen.enemies.add(dog);
        fastScreen.playerX = fastSetup.innerX;
        fastScreen.playerY = fastSetup.innerY;
        int fastHpBefore = fastScreen.playerHp;

        for (int t = 0; t < 10; t++) {
            fastScreen.enemyTurn();
            assertEquals("fast+haste enemy must not melee across boss boundary",
                    fastHpBefore, fastScreen.playerHp);
            assertFalse("fast+haste enemy must stay outside boss room",
                    fastScreen.floor.isInBossRoom(dog.x, dog.y));
        }

        // 2. 混乱した速い敵が入口ドア越しに隣接：攻撃せず境界も越えない
        BossDoorSetup confFastSetup = createBossDoorSetup();
        MallScreen confFastScreen = confFastSetup.screen;
        Enemy confDog = new Enemy(Enemy.Kind.ESCAPED_DOG, confFastSetup.doorX, confFastSetup.doorY, 10);
        confDog.status.apply(StatusEffect.Kind.CONFUSION, 20, false);
        confFastScreen.enemies.add(confDog);
        confFastScreen.playerX = confFastSetup.innerX;
        confFastScreen.playerY = confFastSetup.innerY;
        int confFastHpBefore = confFastScreen.playerHp;

        for (int t = 0; t < 15; t++) {
            // 毎ターン境界越し隣接に戻してランダム攻撃試行を確実に検証する
            confDog.x = confFastSetup.doorX;
            confDog.y = confFastSetup.doorY;
            confFastScreen.enemyTurn();
            assertEquals("confused fast enemy must not melee across boss boundary",
                    confFastHpBefore, confFastScreen.playerHp);
            assertFalse("confused fast enemy must never step into boss room",
                    confFastScreen.floor.isInBossRoom(confDog.x, confDog.y));
        }

        // 3. 混乱したボスが部屋内から入口ドア上の主人公へ隣接：攻撃せず部屋内に留まる
        BossDoorSetup confBossSetup = createBossDoorSetup();
        MallScreen confBossScreen = confBossSetup.screen;
        Enemy confBoss = new Enemy(Enemy.Kind.PART_TIME_WORKER, confBossSetup.innerX, confBossSetup.innerY, 10, true);
        confBoss.status.apply(StatusEffect.Kind.CONFUSION, 20, false);
        confBossScreen.enemies.add(confBoss);
        confBossScreen.playerX = confBossSetup.doorX;
        confBossScreen.playerY = confBossSetup.doorY;
        int confBossHpBefore = confBossScreen.playerHp;

        for (int t = 0; t < 15; t++) {
            confBoss.x = confBossSetup.innerX;
            confBoss.y = confBossSetup.innerY;
            confBossScreen.enemyTurn();
            assertEquals("confused boss must not melee player on bossDoor",
                    confBossHpBefore, confBossScreen.playerHp);
            assertTrue("confused boss must stay inside boss room",
                    confBossScreen.floor.isInBossRoom(confBoss.x, confBoss.y));
        }
    }

    @Test
    public void meleeStillHitsNormallyWhenBothAreOnSameSide() {
        // 両方ボス部屋内
        BossDoorSetup innerSetup = createBossDoorSetup();
        MallScreen innerScreen = innerSetup.screen;
        int[] otherInner = findAdjacentTileOnSide(innerScreen.floor, innerSetup.innerX, innerSetup.innerY,
                true, innerSetup.doorX, innerSetup.doorY);
        assertNotNull(otherInner);
        Enemy boss = new Enemy(Enemy.Kind.PART_TIME_WORKER, innerSetup.innerX, innerSetup.innerY, 10, true);
        innerScreen.enemies.add(boss);
        innerScreen.playerX = otherInner[0];
        innerScreen.playerY = otherInner[1];
        int innerHpBefore = innerScreen.playerHp;

        innerScreen.enemyTurn();
        assertTrue("boss must hit player when both are inside boss room",
                innerScreen.playerHp < innerHpBefore);

        // 両方ボス部屋外
        BossDoorSetup outerSetup = createBossDoorSetup();
        MallScreen outerScreen = outerSetup.screen;
        int[] otherOuter = findAdjacentTileOnSide(outerScreen.floor, outerSetup.doorX, outerSetup.doorY,
                false, outerSetup.innerX, outerSetup.innerY);
        assertNotNull(otherOuter);
        Enemy worker = new Enemy(Enemy.Kind.PART_TIME_WORKER, outerSetup.doorX, outerSetup.doorY, 10);
        outerScreen.enemies.add(worker);
        outerScreen.playerX = otherOuter[0];
        outerScreen.playerY = otherOuter[1];
        int outerHpBefore = outerScreen.playerHp;

        outerScreen.enemyTurn();
        assertTrue("normal enemy must hit player when both are outside boss room",
                outerScreen.playerHp < outerHpBefore);
    }
}
