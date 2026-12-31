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
 * 上層（81–90F）敵13種の本実装を検証するテスト（Issue #387）。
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
    public void upperLower81To83SpawnsAll9AndExcludesUpper4() {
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
    public void upperUpper86To89SpawnsAll4() {
        for (int floor = 86; floor <= 89; floor++) {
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
    public void bossFloors85And90PreserveBossesAndAvoidLowerFallback() {
        assertTrue(Enemy.isBossFloor(85));
        assertEquals(Enemy.BossRank.MID, Enemy.bossRank(85));
        assertEquals(Enemy.Kind.ANGEL, Enemy.bossKind(85));

        assertTrue(Enemy.isBossFloor(90));
        assertEquals(Enemy.BossRank.MAJOR, Enemy.bossRank(90));
        assertEquals(Enemy.Kind.ARCHANGEL, Enemy.bossKind(90));

        Set<Enemy.Kind> f85 = sampleKinds(85, 2000, 38985L);

        assertFalse(f85.contains(Enemy.Kind.DOPAKID_MALE));

        Set<Enemy.Kind> f90 = sampleKinds(90, 4000, 38990L);
        // Issue #798: モスマン・天狗・ビッグフット・チュパカブラは81-90Fのため90Fにも出現する。
        Set<Enemy.Kind> expected90 = EnumSet.copyOf(UPPER_UPPER_4);
        expected90.add(Enemy.Kind.MOTHMAN);
        expected90.add(Enemy.Kind.TENGU);
        expected90.add(Enemy.Kind.BIGFOOT);
        expected90.add(Enemy.Kind.CHUPACABRA);
        assertTrue("90F mobs must include the 4 upper-upper kinds", f90.containsAll(UPPER_UPPER_4));
        assertTrue("90F mobs must stay within upper-upper 4 + 81-90F kinds: " + f90,
                expected90.containsAll(f90));
        assertFalse(f90.contains(Enemy.Kind.DOPAKID_MALE));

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
        Enemy chupa = new Enemy(Enemy.Kind.CHUPACABRA, 0, 0, 86);
        Enemy vamp = new Enemy(Enemy.Kind.VAMPIRE, 0, 0, 86);
        assertTrue("Vampire maxHp should exceed Chupacabra maxHp on 86F", vamp.maxHp > chupa.maxHp);
        assertNotEquals(Enemy.Kind.CHUPACABRA.category(), Enemy.Kind.VAMPIRE.category());
    }
}
