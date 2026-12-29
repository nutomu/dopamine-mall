package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * 上層（81–89F）敵13種の本実装を検証するテスト（Issue #387 / #744 でツチノコ・雪男を削除済み）。
 */
public class UpperFloorEnemiesTest {

    private static final Set<Enemy.Kind> LOWER_UPPER_9 = EnumSet.of(
            Enemy.Kind.KAPPA,
            Enemy.Kind.MOTHMAN,
            Enemy.Kind.JIANGSHI,
            Enemy.Kind.ZOMBIE,
            Enemy.Kind.BASILISK,
            Enemy.Kind.COCKATRICE,
            Enemy.Kind.TENGU,
            Enemy.Kind.BIGFOOT,
            Enemy.Kind.CHUPACABRA
    );

    private static final Set<Enemy.Kind> UPPER_UPPER_4 = EnumSet.of(
            Enemy.Kind.LESSER_ANGEL,
            Enemy.Kind.VAMPIRE,
            Enemy.Kind.CERBERUS,
            Enemy.Kind.KIRIN
    );

    private static Set<Enemy.Kind> sampleKinds(int floor, int trials, long seed) {
        Random rng = new Random(seed);
        Set<Enemy.Kind> seen = EnumSet.noneOf(Enemy.Kind.class);
        for (int i = 0; i < trials; i++) {
            seen.add(Enemy.pickKind(floor, rng));
        }
        return seen;
    }

    @Test
    public void upperLower81To83SpawnsAll9AndExcludesUpper4AndRetired() {
        for (int floor = 81; floor <= 83; floor++) {
            Set<Enemy.Kind> seen = sampleKinds(floor, 4000, 38700L + floor);
            assertEquals("81-83F must spawn exactly the 9 lower-upper kinds (floor=" + floor + ")",
                    LOWER_UPPER_9, seen);
            for (Enemy.Kind upper : UPPER_UPPER_4) {
                assertFalse("Upper-upper kind must not spawn on " + floor + "F: " + upper,
                        seen.contains(upper));
            }
        }
    }

    @Test
    public void upperUpper85To88SpawnsAll4AndExcludesRetired() {
        for (int floor = 85; floor <= 88; floor++) {
            Set<Enemy.Kind> seen = sampleKinds(floor, 4000, 38800L + floor);
            for (Enemy.Kind upper : UPPER_UPPER_4) {
                assertTrue("Upper-upper kind must spawn on " + floor + "F: " + upper,
                        seen.contains(upper));
            }
            assertFalse("Must never fall back to DOPAKID_MALE on " + floor + "F",
                    seen.contains(Enemy.Kind.DOPAKID_MALE));
        }
    }

    @Test
    public void bossFloors84And89PreserveBossesAndAvoidLowerFallback() {
        assertTrue(Enemy.isBossFloor(84));
        assertEquals(Enemy.BossRank.MID, Enemy.bossRank(84));
        assertEquals(Enemy.Kind.ANGEL, Enemy.bossKind(84));

        assertTrue(Enemy.isBossFloor(89));
        assertEquals(Enemy.BossRank.MAJOR, Enemy.bossRank(89));
        assertEquals(Enemy.Kind.ARCHANGEL, Enemy.bossKind(89));

        Set<Enemy.Kind> f84 = sampleKinds(84, 2000, 38984L);
        assertFalse(f84.contains(Enemy.Kind.DOPAKID_MALE));

        Set<Enemy.Kind> f89 = sampleKinds(89, 2000, 38989L);
        assertEquals("89F mobs must be the 4 upper-upper kinds", UPPER_UPPER_4, f89);
    }

    @Test
    public void noRetiredKindsRemainDefined() {
        for (Enemy.Kind k : Enemy.Kind.values()) {
            assertNotEquals("TSUCHINOKO", k.name());
            assertNotEquals("YETI", k.name());
            assertFalse("No enemy kind should be excluded: " + k, k.isExcludedFromSpawn());
        }
    }

    @Test
    public void all13KindsHaveDistinctSymbolsAndRequiredDifferentiation() {
        Set<Enemy.Kind> all13 = EnumSet.copyOf(LOWER_UPPER_9);
        all13.addAll(UPPER_UPPER_4);
        assertEquals(13, all13.size());

        Set<Character> symbols = new HashSet<Character>();
        for (Enemy.Kind k : all13) {
            assertTrue("Duplicate symbol in upper 13: " + k.symbol + " for " + k,
                    symbols.add(k.symbol));
            assertTrue("Weight must be positive for " + k, k.weightKg > 0);
            assertFalse("Should not be boss-only: " + k, k.isBossOnly());
            assertFalse("Should not be excluded: " + k, k.isExcludedFromSpawn());
        }

        // バジリスク vs コカトリス（直線石化視線 vs 近接麻痺・毒）
        assertTrue(Enemy.Kind.BASILISK.hasSkill(EnemySkill.PETRIFY_GAZE));
        assertFalse(Enemy.Kind.BASILISK.hasSkill(EnemySkill.POISON_OR_PARALYSIS));
        assertTrue(Enemy.Kind.COCKATRICE.hasSkill(EnemySkill.POISON_OR_PARALYSIS));
        assertFalse(Enemy.Kind.COCKATRICE.hasSkill(EnemySkill.PETRIFY_GAZE));

        // チュパカブラ vs バンパイア（速く小さい吸血＋離脱 vs 格の高い吸血＋魅了・蝙蝠化）
        assertTrue(Enemy.Kind.CHUPACABRA.isFast());
        assertTrue(Enemy.Kind.CHUPACABRA.hasSkill(EnemySkill.LIFE_DRAIN));
        assertTrue(Enemy.Kind.CHUPACABRA.hasSkill(EnemySkill.HIT_AND_RUN));
        assertFalse(Enemy.Kind.CHUPACABRA.hasSkill(EnemySkill.CHARM_BAT));

        assertFalse(Enemy.Kind.VAMPIRE.isFast());
        assertTrue(Enemy.Kind.VAMPIRE.hasSkill(EnemySkill.LIFE_DRAIN));
        assertTrue(Enemy.Kind.VAMPIRE.hasSkill(EnemySkill.CHARM_BAT));
        assertTrue("Chupacabra should be lighter than Vampire",
                Enemy.Kind.CHUPACABRA.weightKg < Enemy.Kind.VAMPIRE.weightKg);

        // 同階比較でバンパイアはチュパカブラより高耐久（格の高い吸血）
        Enemy chupa = new Enemy(Enemy.Kind.CHUPACABRA, 0, 0, 85);
        Enemy vamp = new Enemy(Enemy.Kind.VAMPIRE, 0, 0, 85);
        assertTrue("Vampire maxHp should exceed Chupacabra maxHp on 85F", vamp.maxHp > chupa.maxHp);
        assertNotEquals(Enemy.Kind.CHUPACABRA.category(), Enemy.Kind.VAMPIRE.category());
    }
}
