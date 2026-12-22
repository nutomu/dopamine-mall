package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.EnumSet;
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
}
