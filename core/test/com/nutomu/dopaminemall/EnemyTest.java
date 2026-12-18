package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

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
}
