package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * {@link Enemy} の単体テスト（Issue #77）：
 * ダメージ計算（calcDamage）・巨大ボス（2×2）の占有判定・部位倍率・武器隣接判定を検証する。
 */
public class EnemyTest {

    @Test
    public void calcDamageRespectsDefenseAndMinimumOne() {
        int lowAtk = Enemy.calcDamage(1.0, 50.0, new Random(1L));
        assertEquals(1, lowAtk);

        int highAtk = Enemy.calcDamage(40.0, 5.0, new Random(1L));
        assertTrue("High attack should deal substantial damage: " + highAtk, highAtk >= 20);

        int higherDef = Enemy.calcDamage(40.0, 25.0, new Random(1L));
        assertTrue("Higher defense should reduce damage", higherDef < highAtk);
    }

    @Test
    public void giantBossOccupiesTwoByTwoAndExposesPartsAndWeaponAdjacency() {
        Enemy giant = new Enemy(Enemy.Kind.GIANT_MASCOT, 10, 10, 51, true);
        assertTrue(giant.isGiant());
        assertEquals(2, giant.tileWidth());
        assertEquals(2, giant.tileHeight());

        // 2×2 占有チェック
        assertTrue(giant.occupies(10, 10));
        assertTrue(giant.occupies(11, 10));
        assertTrue(giant.occupies(10, 11));
        assertTrue(giant.occupies(11, 11));
        assertFalse(giant.occupies(9, 10));
        assertFalse(giant.occupies(12, 10));

        // 部位倍率：WEAK > NORMAL > INVINCIBLE(0)
        assertTrue(Enemy.partDamageMultiplier(Enemy.Part.WEAK)
                > Enemy.partDamageMultiplier(Enemy.Part.NORMAL));
        assertEquals(0.0, Enemy.partDamageMultiplier(Enemy.Part.INVINCIBLE), 1e-6);

        // 4マス内に WEAK / NORMAL 等の部位が割り当てられ、隣接位置から武器隣接判定が通る
        boolean anyWeaponAdj = false;
        for (int ty = 9; ty <= 12; ty++) {
            for (int tx = 9; tx <= 12; tx++) {
                if (!giant.occupies(tx, ty) && giant.weaponAdjacentTo(tx, ty)) {
                    anyWeaponAdj = true;
                }
            }
        }
        assertTrue("Giant boss must have at least one weapon-adjacent tile", anyWeaponAdj);
        assertFalse("Far tile must not be weapon-adjacent", giant.weaponAdjacentTo(0, 0));
    }

    @Test
    public void regularEnemyOccupiesSingleTileAndTakeFixedDamageReducesHp() {
        Enemy mob = new Enemy(Enemy.Kind.DOPAKID_MALE, 5, 6, 1, false);
        assertFalse(mob.isGiant());
        assertTrue(mob.occupies(5, 6));
        assertFalse(mob.occupies(6, 6));

        int startHp = mob.hp;
        int dealt = mob.takeFixedDamage(3);
        assertEquals(3, dealt);
        assertEquals(Math.max(0, startHp - 3), mob.hp);
    }

    private static Set<Enemy.Kind> sampleKinds(int floor, int trials, long seed) {
        Random rng = new Random(seed);
        Set<Enemy.Kind> seen = EnumSet.noneOf(Enemy.Kind.class);
        for (int i = 0; i < trials; i++) {
            seen.add(Enemy.pickKind(floor, rng));
        }
        return seen;
    }

    @Test
    public void lowerAnimalAndMascotSpawnBandsMatchIssue243() {
        Set<Enemy.Kind> animals = EnumSet.of(
                Enemy.Kind.ESCAPED_DOG, Enemy.Kind.ESCAPED_BIRD, Enemy.Kind.ESCAPED_SNAKE);
        Set<Enemy.Kind> mascots = EnumSet.of(
                Enemy.Kind.BEAR_MASCOT, Enemy.Kind.RABBIT_MASCOT,
                Enemy.Kind.MOUSE_MASCOT, Enemy.Kind.SENTAI_HERO, Enemy.Kind.SENTAI_VILLAIN);

        Set<Enemy.Kind> f20 = sampleKinds(20, 2000, 20261222L);
        for (Enemy.Kind k : animals) {
            assertFalse("Animal must not spawn on 20F: " + k, f20.contains(k));
        }
        for (Enemy.Kind k : mascots) {
            assertFalse("Mascot must not spawn on 20F: " + k, f20.contains(k));
        }

        Set<Enemy.Kind> f25 = sampleKinds(25, 3000, 20261223L);
        for (Enemy.Kind k : animals) {
            assertTrue("Animal must spawn on 25F: " + k, f25.contains(k));
        }
        for (Enemy.Kind k : mascots) {
            assertFalse("Mascot must not spawn on 25F: " + k, f25.contains(k));
        }

        Set<Enemy.Kind> f35 = sampleKinds(35, 4000, 20261224L);
        for (Enemy.Kind k : animals) {
            assertTrue("Animal must spawn on 35F: " + k, f35.contains(k));
        }
        for (Enemy.Kind k : mascots) {
            assertTrue("Mascot must spawn on 35F: " + k, f35.contains(k));
        }
    }

    @Test
    public void midFloorUmaAndDistortedHumansSpawnBandsMatchIssue243() {
        Set<Enemy.Kind> midMobs = EnumSet.of(
                Enemy.Kind.MOUSE_UMA, Enemy.Kind.REAL_VILLAIN, Enemy.Kind.DISTORTED_HERO,
                Enemy.Kind.DISTORTED_CUSTOMER, Enemy.Kind.DISTORTED_SHOPLIFTER,
                Enemy.Kind.DISTORTED_GUARD, Enemy.Kind.DISTORTED_CLEANER,
                Enemy.Kind.DISTORTED_COMPLAINER, Enemy.Kind.DISTORTED_DOPAKID);

        Set<Enemy.Kind> f50 = sampleKinds(50, 2000, 20261225L);
        for (Enemy.Kind k : midMobs) {
            assertFalse("Mid mob must not spawn on 50F: " + k, f50.contains(k));
        }

        Set<Enemy.Kind> f60 = sampleKinds(60, 3000, 20261226L);
        assertEquals("51-80F mob pool must match the 9 Issue #243 mid-floor mobs", midMobs, f60);

        Set<Enemy.Kind> f81 = sampleKinds(81, 1000, 20261227L);
        for (Enemy.Kind k : midMobs) {
            assertFalse("Mid mob must not spawn on 81F: " + k, f81.contains(k));
        }
    }

    @Test
    public void escapedMonkeyRemovedAndNewMobRolesConfigured() {
        for (Enemy.Kind k : Enemy.Kind.values()) {
            assertFalse("ESCAPED_MONKEY must be removed", "ESCAPED_MONKEY".equals(k.name()));
        }
        Enemy distortedCustomer = new Enemy(Enemy.Kind.DISTORTED_CUSTOMER, 3, 4, 60);
        assertFalse(distortedCustomer.isBoss);
        assertFalse(distortedCustomer.isFast());
        assertFalse(distortedCustomer.isThief());
        assertEquals(Enemy.Category.CUSTOMER, distortedCustomer.kind.category());
        assertEquals(0.0, distortedCustomer.kind.skillCostRatio, 1e-9);

        assertTrue(Enemy.Kind.ESCAPED_DOG.isFast());
        assertTrue(Enemy.Kind.MOUSE_UMA.isFast());
        assertTrue(Enemy.Kind.DISTORTED_DOPAKID.isFast());
        assertFalse(Enemy.Kind.BEAR_MASCOT.isFast());

        Enemy distortedShoplifter = new Enemy(Enemy.Kind.DISTORTED_SHOPLIFTER, 1, 1, 60);
        assertTrue(distortedShoplifter.isThief());
        assertTrue(Enemy.Kind.DISTORTED_SHOPLIFTER.stealChance() > Enemy.Kind.SHOPLIFTER.stealChance());
        assertEquals(3, Enemy.Kind.DISTORTED_SHOPLIFTER.fleeSteps());

        assertTrue(Enemy.Kind.DISTORTED_GUARD.chaseRange() > Enemy.Kind.MEDDLESOME_CLERK.chaseRange());
        assertTrue(Enemy.Kind.CLEANER.isSlipperyImmune());
        assertTrue(Enemy.Kind.DISTORTED_CLEANER.isSlipperyImmune());
        assertFalse(Enemy.Kind.DISTORTED_CUSTOMER.isSlipperyImmune());
    }

    @Test
    public void distortedHeroFriendlyFireDropAvoidsOverlapAndCart() {
        Floor floor = new Floor(FloorType.TENANT, 9, 9);
        for (int y = 1; y <= 7; y++) {
            for (int x = 1; x <= 7; x++) {
                floor.tiles[x][y] = Floor.Tile.FLOOR;
            }
        }
        floor.carts.add(new Floor.Cart(4, 4));
        List<Enemy> enemies = new ArrayList<>();
        Enemy hero = new Enemy(Enemy.Kind.DISTORTED_HERO, 3, 4, 60);
        enemies.add(hero);
        List<Item> items = new ArrayList<>();
        items.add(new Item(Item.Kind.DRINK, 4, 3));

        Item stolen1 = new Item(Item.Kind.FRYING_PAN, 0, 0);
        stolen1.enhanceLevel = 2;
        Item stolen2 = new Item(Item.Kind.SWEETS, 0, 0);

        MallScreen.placeItemAtOrNear(stolen1, 4, 4, floor, enemies, items, null);
        MallScreen.placeItemAtOrNear(stolen2, 4, 4, floor, enemies, items, null);

        assertEquals(3, items.size());
        assertFalse("Must not drop on cart tile", stolen1.x == 4 && stolen1.y == 4);
        assertFalse("Must not drop on cart tile", stolen2.x == 4 && stolen2.y == 4);
        assertFalse("Must not overlap existing item", stolen1.x == 4 && stolen1.y == 3);
        assertFalse("Must not overlap existing item", stolen2.x == 4 && stolen2.y == 3);
        assertFalse("Must not overlap hero", stolen1.x == 3 && stolen1.y == 4);
        assertFalse("Must not overlap hero", stolen2.x == 3 && stolen2.y == 4);
        assertFalse("Two returned stolen items must not overlap each other",
                stolen1.x == stolen2.x && stolen1.y == stolen2.y);
        assertEquals("Enhance value must be preserved", 2, stolen1.enhanceLevel);
    }

    @Test
    public void monsterHouseHasEnemiesBecomesFalseWhenLastEnemyRemoved() {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        floor.hasMonsterHouse = true;
        floor.mhX0 = 3;
        floor.mhY0 = 3;
        floor.mhX1 = 7;
        floor.mhY1 = 7;

        List<Enemy> enemies = new ArrayList<>();
        Enemy heroOutside = new Enemy(Enemy.Kind.DISTORTED_HERO, 2, 5, 60);
        Enemy targetInside = new Enemy(Enemy.Kind.DISTORTED_SHOPLIFTER, 3, 5, 60);
        enemies.add(heroOutside);
        enemies.add(targetInside);

        assertTrue("MH still has targetInside", MallScreen.monsterHouseHasEnemies(floor, enemies));
        enemies.remove(targetInside);
        assertFalse("MH must be empty once targetInside is removed",
                MallScreen.monsterHouseHasEnemies(floor, enemies));
    }

    @Test
    public void distortedHeroJudgeDefeatMessageFormatsInJaAndEn() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String ja = Localization.t("msg.distorted_hero_judge_defeat",
                    "歪んだ戦隊ヒーロー", "歪んだ万引き犯", 18, "歪んだ万引き犯");
            assertTrue(ja.contains("18"));
            assertTrue(ja.contains("倒した"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            String en = Localization.t("msg.distorted_hero_judge_defeat",
                    "Distorted Hero", "Distorted Shoplifter", 18, "Distorted Shoplifter");
            assertTrue(en.contains("18"));
            assertTrue(en.contains("defeated"));
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
