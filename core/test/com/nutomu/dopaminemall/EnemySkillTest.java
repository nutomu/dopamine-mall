package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 敵スキル一元定義（{@link EnemySkill}）と {@link Enemy.Kind} の整合性・
 * 既存スキルコスト実数値の不変性を検証するテスト（Issue #321）。
 */
public class EnemySkillTest {

    @Test
    public void allSkillsHaveNamesDescriptionsAndValidCostRatios() {
        for (EnemySkill skill : EnemySkill.values()) {
            assertNotNull(skill.japaneseName);
            assertNotNull(skill.englishName);
            assertNotNull(skill.japaneseDescription);
            assertNotNull(skill.englishDescription);
            assertFalse("japaneseName empty: " + skill.name(), skill.japaneseName.trim().isEmpty());
            assertFalse("englishName empty: " + skill.name(), skill.englishName.trim().isEmpty());
            assertFalse("japaneseDescription empty: " + skill.name(), skill.japaneseDescription.trim().isEmpty());
            assertFalse("englishDescription empty: " + skill.name(), skill.englishDescription.trim().isEmpty());
            assertTrue("costRatio out of range: " + skill.name(),
                    skill.costRatio >= 0.0 && skill.costRatio < 1.0);
            assertFalse("label empty: " + skill.name(), skill.label().trim().isEmpty());
            assertFalse("description empty: " + skill.name(), skill.description().trim().isEmpty());
        }
    }

    @Test
    public void totalCostRatioSumsSkillsSafely() {
        assertEquals(0.0, EnemySkill.totalCostRatio(), 1e-9);
        assertEquals(0.0, EnemySkill.totalCostRatio((EnemySkill[]) null), 1e-9);
        assertEquals(0.25, EnemySkill.totalCostRatio(EnemySkill.DOUBLE_SPEED), 1e-9);
        assertEquals(0.35, EnemySkill.totalCostRatio(
                EnemySkill.DOUBLE_SPEED, EnemySkill.POISON_BITE, null), 1e-9);
        assertEquals(EnemySkill.DOUBLE_SPEED.costRatio, Enemy.SPEED_COST_FRACTION, 1e-9);
    }

    @Test
    public void everyKindSkillCostRatioMatchesLegacyExactValues() {
        Map<Enemy.Kind, Double> expectedNonZeroCosts = new EnumMap<Enemy.Kind, Double>(Enemy.Kind.class);
        expectedNonZeroCosts.put(Enemy.Kind.PICKPOCKET, 0.15);
        expectedNonZeroCosts.put(Enemy.Kind.SHOPLIFTER, 0.15);
        expectedNonZeroCosts.put(Enemy.Kind.DISCOUNT_CLERK, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.ARCADE_CLERK, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.MEDDLESOME_CLERK, 0.05);
        expectedNonZeroCosts.put(Enemy.Kind.CLEANER, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.ESCAPED_DOG, 0.25);
        expectedNonZeroCosts.put(Enemy.Kind.ESCAPED_BIRD, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.ESCAPED_SNAKE, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.MOUSE_UMA, 0.25);
        expectedNonZeroCosts.put(Enemy.Kind.REAL_VILLAIN, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.DISTORTED_HERO, 0.05);
        expectedNonZeroCosts.put(Enemy.Kind.DISTORTED_SHOPLIFTER, 0.20);
        expectedNonZeroCosts.put(Enemy.Kind.DISTORTED_GUARD, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.DISTORTED_CLEANER, 0.15);
        expectedNonZeroCosts.put(Enemy.Kind.DISTORTED_COMPLAINER, 0.15);
        expectedNonZeroCosts.put(Enemy.Kind.DISTORTED_DOPAKID_RED, 0.25);
        expectedNonZeroCosts.put(Enemy.Kind.DISTORTED_DOPAKID_BLACK, 0.25);
        expectedNonZeroCosts.put(Enemy.Kind.KAPPA, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.MOTHMAN, 0.35);
        expectedNonZeroCosts.put(Enemy.Kind.JIANGSHI, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.ZOMBIE, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.BASILISK, 0.15);
        expectedNonZeroCosts.put(Enemy.Kind.COCKATRICE, 0.10);
        expectedNonZeroCosts.put(Enemy.Kind.TENGU, 0.15);
        expectedNonZeroCosts.put(Enemy.Kind.CHUPACABRA, 0.45);
        expectedNonZeroCosts.put(Enemy.Kind.LESSER_ANGEL, 0.20);
        expectedNonZeroCosts.put(Enemy.Kind.VAMPIRE, 0.25);
        expectedNonZeroCosts.put(Enemy.Kind.CERBERUS, 0.25);
        expectedNonZeroCosts.put(Enemy.Kind.KIRIN, 0.15);

        for (Enemy.Kind kind : Enemy.Kind.values()) {
            double expected = expectedNonZeroCosts.containsKey(kind)
                    ? expectedNonZeroCosts.get(kind) : 0.0;
            assertEquals("Skill cost mismatch for " + kind.name(),
                    expected, kind.skillCostRatio, 1e-9);

            double sumFromSkills = 0.0;
            for (EnemySkill s : kind.skills()) {
                sumFromSkills += s.costRatio;
                assertTrue(kind.hasSkill(s));
            }
            assertEquals("skills() sum mismatch for " + kind.name(),
                    kind.skillCostRatio, sumFromSkills, 1e-9);
            assertFalse(kind.hasSkill(null));
        }
    }

    @Test
    public void behaviorHelperMethodsStayConsistentWithSkills() {
        assertTrue(Enemy.Kind.SLACKING_CLERK.hasSkill(EnemySkill.SLACK_OFF));
        assertEquals(0.0, Enemy.Kind.SLACKING_CLERK.skillCostRatio, 1e-9);

        assertTrue(Enemy.Kind.ESCAPED_DOG.isFast());
        assertTrue(Enemy.Kind.MOUSE_UMA.isFast());
        assertTrue(Enemy.Kind.DISTORTED_DOPAKID_RED.isFast());
        assertTrue(Enemy.Kind.DISTORTED_DOPAKID_BLACK.isFast());
        assertFalse(Enemy.Kind.DOPAKID_MALE.isFast());

        assertTrue(Enemy.Kind.CLEANER.isSlipperyImmune());
        assertTrue(Enemy.Kind.DISTORTED_CLEANER.isSlipperyImmune());
        assertFalse(Enemy.Kind.GUARD_YOUNG.isSlipperyImmune());

        assertEquals(8, Enemy.Kind.MEDDLESOME_CLERK.chaseRange());
        assertEquals(10, Enemy.Kind.DISTORTED_GUARD.chaseRange());
        assertEquals(5, Enemy.Kind.GUARD_YOUNG.chaseRange());

        assertEquals(0.50, Enemy.Kind.PICKPOCKET.stealChance(), 1e-9);
        assertEquals(0.50, Enemy.Kind.SHOPLIFTER.stealChance(), 1e-9);
        assertEquals(0.70, Enemy.Kind.DISTORTED_SHOPLIFTER.stealChance(), 1e-9);
        assertEquals(0.0, Enemy.Kind.DOPAKID_MALE.stealChance(), 1e-9);

        assertEquals(2, Enemy.Kind.PICKPOCKET.fleeSteps());
        assertEquals(2, Enemy.Kind.SHOPLIFTER.fleeSteps());
        assertEquals(3, Enemy.Kind.DISTORTED_SHOPLIFTER.fleeSteps());
        assertEquals(1, Enemy.Kind.DOPAKID_MALE.fleeSteps());

        Enemy thief = new Enemy(Enemy.Kind.SHOPLIFTER, 0, 0, 10);
        Enemy enhancedThief = new Enemy(Enemy.Kind.DISTORTED_SHOPLIFTER, 0, 0, 60);
        Enemy normal = new Enemy(Enemy.Kind.DOPAKID_MALE, 0, 0, 10);
        assertTrue(thief.isThief());
        assertTrue(enhancedThief.isThief());
        assertFalse(normal.isThief());
        assertTrue(enhancedThief.hasSkill(EnemySkill.STEAL_AND_FLEE_ENHANCED));
        assertFalse(normal.hasSkill(EnemySkill.DOUBLE_SPEED));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void kindSkillsListIsUnmodifiable() {
        Enemy.Kind.ESCAPED_DOG.skills().add(EnemySkill.POISON_BITE);
    }
}
