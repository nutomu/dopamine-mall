package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * 敵ステータスの予算ポイント配分型（Issue #179）の検証テスト。
 */
public class EnemyBudgetTest {

    @Test
    public void mobBudgetScalesLinearlyWithFloor() {
        assertEquals(28.1, Enemy.mobBudget(1), 1e-6);
        assertEquals(204.4, Enemy.mobBudget(44), 1e-6);
        assertEquals(224.9, Enemy.mobBudget(49), 1e-6);
        assertEquals(388.9, Enemy.mobBudget(89), 1e-6);
        assertTrue(Enemy.mobBudget(0) == Enemy.mobBudget(1));
    }

    @Test
    public void allKindsHaveValidAllocationAndSkillCostRatios() {
        for (Enemy.Kind kind : Enemy.Kind.values()) {
            double sum = kind.hpRatio + kind.attackRatio + kind.defenseRatio;
            assertEquals("Allocation ratio sum must be 1.0 for " + kind.name(), 1.0, sum, 1e-6);
            assertTrue("HP ratio positive for " + kind.name(), kind.hpRatio > 0.0);
            assertTrue("ATK ratio positive for " + kind.name(), kind.attackRatio > 0.0);
            assertTrue("DEF ratio within cap for " + kind.name(),
                    kind.defenseRatio >= 0.0 && kind.defenseRatio <= Enemy.MAX_DEFENSE_RATIO + 1e-9);
            assertTrue("Skill cost ratio in [0, 1) for " + kind.name(),
                    kind.skillCostRatio >= 0.0 && kind.skillCostRatio < 1.0);
        }
    }

    @Test
    public void bossMultipliersMatchAgreedValues() {
        assertEquals(1.0, Enemy.bossMultiplier(Enemy.BossRank.NONE, false), 1e-9);
        assertEquals(1.15, Enemy.bossMultiplier(Enemy.BossRank.NONE, true), 1e-9);
        assertEquals(1.45, Enemy.bossMultiplier(Enemy.BossRank.MID, false), 1e-9);
        assertEquals(1.70, Enemy.bossMultiplier(Enemy.BossRank.MAJOR, false), 1e-9);
    }

    @Test
    public void historicalBossInversionsAreResolved() {
        // 40F 副店長（中ボス） < 50F 店長（大ボス）
        Enemy sub40 = new Enemy(Enemy.Kind.ASSISTANT_MANAGER, 0, 0, 40, Enemy.BossRank.MID);
        Enemy mgr50 = new Enemy(Enemy.Kind.MANAGER, 0, 0, 50, Enemy.BossRank.MAJOR);
        assertTrue("50F Manager HP > 40F Assistant Manager HP", mgr50.maxHp > sub40.maxHp);
        assertTrue("50F Manager ATK > 40F Assistant Manager ATK", mgr50.attack > sub40.attack);

        // 75F 狂った副店長（中ボス） < 80F 狂った店長（大ボス）
        Enemy madSub75 = new Enemy(Enemy.Kind.MAD_ASSISTANT_MANAGER, 0, 0, 75, Enemy.BossRank.MID);
        Enemy madMgr80 = new Enemy(Enemy.Kind.MAD_MANAGER, 0, 0, 80, Enemy.BossRank.MAJOR);
        assertTrue("80F Mad Manager HP > 75F Mad Assistant Manager HP", madMgr80.maxHp > madSub75.maxHp);
        assertTrue("80F Mad Manager ATK > 75F Mad Assistant Manager ATK", madMgr80.attack > madSub75.attack);

        // 85F 天使（中ボス） < 90F 大天使（大ボス）
        Enemy angel85 = new Enemy(Enemy.Kind.ANGEL, 0, 0, 85, Enemy.BossRank.MID);
        Enemy archangel90 = new Enemy(Enemy.Kind.ARCHANGEL, 0, 0, 90, Enemy.BossRank.MAJOR);
        assertTrue("90F Archangel HP > 85F Angel HP", archangel90.maxHp > angel85.maxHp);
        assertTrue("90F Archangel ATK > 85F Angel ATK", archangel90.attack > angel85.attack);
    }

    @Test
    public void skillCostDeductionAppliesToFastAndThiefMobs() {
        int floor = 60;
        Enemy rabbit = new Enemy(Enemy.Kind.RABBIT_MASCOT, 0, 0, floor);
        Enemy dog = new Enemy(Enemy.Kind.ESCAPED_DOG, 0, 0, floor);
        int rabbitPts = rabbit.maxHp + 4 * rabbit.attack + 5 * rabbit.defense;
        int dogPts = dog.maxHp + 4 * dog.attack + 5 * dog.defense;
        assertEquals(0.25, Enemy.Kind.ESCAPED_DOG.skillCostRatio, 1e-9);
        assertTrue("Fast dog must have strictly fewer stat points than normal mascot on same floor",
                dogPts < rabbitPts * 0.80);

        int lowerFloor = 25;
        Enemy normal = new Enemy(Enemy.Kind.DOPAKID_MALE, 0, 0, lowerFloor);
        Enemy thief = new Enemy(Enemy.Kind.PICKPOCKET, 0, 0, lowerFloor);
        int normalPts = normal.maxHp + 4 * normal.attack + 5 * normal.defense;
        int thiefPts = thief.maxHp + 4 * thief.attack + 5 * thief.defense;
        assertEquals(0.15, Enemy.Kind.PICKPOCKET.skillCostRatio, 1e-9);
        assertTrue("Thief must have strictly fewer stat points than 0%-skill mob on same floor",
                thiefPts < normalPts * 0.90);
    }

    @Test
    public void strongMobAndBossFluctuationBehaveAsExpected() {
        Enemy normal = new Enemy(Enemy.Kind.DOPAKID_MALE, 0, 0, 30, Enemy.BossRank.NONE, false);
        Enemy strong = new Enemy(Enemy.Kind.DOPAKID_MALE, 0, 0, 30, Enemy.BossRank.NONE, true);
        assertTrue("Strong mob HP > normal mob HP", strong.maxHp > normal.maxHp);
        assertTrue("Strong mob ATK > normal mob ATK", strong.attack > normal.attack);

        Enemy bossLow = new Enemy(Enemy.Kind.MANAGER, 0, 0, 49, Enemy.BossRank.MAJOR, false, 0.95);
        Enemy bossHigh = new Enemy(Enemy.Kind.MANAGER, 0, 0, 49, Enemy.BossRank.MAJOR, false, 1.05);
        assertTrue("Boss fluctuation scales HP", bossHigh.maxHp > bossLow.maxHp);
        assertTrue("Boss fluctuation scales ATK", bossHigh.attack > bossLow.attack);
        assertEquals("Defense is not scaled by fluctuation", bossLow.defense, bossHigh.defense);
    }

    @Test
    public void employeeMobAndEliteBossAreSplitCorrectly() {
        Enemy mobEmployee = new Enemy(Enemy.Kind.EMPLOYEE, 0, 0, 29, Enemy.BossRank.NONE);
        Enemy bossEmployee = new Enemy(Enemy.Kind.ELITE_EMPLOYEE, 0, 0, 29, Enemy.BossRank.MID);
        double mobHpShare = (double) mobEmployee.maxHp / (mobEmployee.maxHp + 4 * mobEmployee.attack);
        double bossHpShare = (double) bossEmployee.maxHp / (bossEmployee.maxHp + 4 * bossEmployee.attack);
        assertTrue("MID boss form should be more HP-weighted than mob form", bossHpShare > mobHpShare + 0.10);
        assertEquals("社員", Enemy.Kind.EMPLOYEE.japaneseName);
        assertEquals("エリート社員", Enemy.Kind.ELITE_EMPLOYEE.japaneseName);
        assertTrue("ELITE_EMPLOYEE should be boss-only", Enemy.Kind.ELITE_EMPLOYEE.isBossOnly());
        assertEquals("EMPLOYEE should not spawn below 21F", 0.0, Enemy.effectiveSpawnWeight(Enemy.Kind.EMPLOYEE, 20), 0.0001);
        assertTrue("EMPLOYEE should spawn at 21F", Enemy.effectiveSpawnWeight(Enemy.Kind.EMPLOYEE, 21) > 0.0);
        assertTrue("EMPLOYEE weight should taper after 40F",
                Enemy.effectiveSpawnWeight(Enemy.Kind.EMPLOYEE, 41) < Enemy.effectiveSpawnWeight(Enemy.Kind.EMPLOYEE, 40));
        assertEquals("EMPLOYEE should not spawn above 60F", 0.0, Enemy.effectiveSpawnWeight(Enemy.Kind.EMPLOYEE, 61), 0.0001);
    }
}
