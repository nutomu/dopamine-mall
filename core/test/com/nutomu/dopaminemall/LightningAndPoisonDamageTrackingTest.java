package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #466:
 * 1. 麒麟の遠距離雷撃（{@code EnemySkill.LIGHTNING_BOLT}）でダメージを受けた際に
 *    {@link TitleStats#onPlayerDamaged()} と {@link CombatEffectSystem#spawnPlayerDamageEffect} が呼ばれ、
 *    ノーダメージ突破判定が折れること。
 * 2. 毒のターン経過ダメージ（{@link MallScreen#tickPlayerStatusOnce}）で
 *    {@link TitleStats#onPlayerDamaged()} が呼ばれ、ノーダメージ突破判定が折れること。
 */
public class LightningAndPoisonDamageTrackingTest {

    @Test
    public void lightningBoltPositiveDamageMarksDamagedAndSpawnsEffect() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        stats.onFloorEntered(25, 100f);
        assertFalse(stats.tookDamageOnCurrentFloor());

        CombatEffectSystem effects = new CombatEffectSystem(new Random(42L));
        assertEquals(0, effects.activeCount());

        MallScreen.recordLightningBoltDamage(18, 10f, 5f, 10f, 8f, 82, 100, stats, effects);

        assertTrue("雷撃被弾で現在フロアの被弾フラグが立つこと", stats.tookDamageOnCurrentFloor());
        assertTrue("雷撃被弾で被弾パーティクルが生成されること", effects.activeCount() > 0);
        assertTrue("雷撃被弾で画面シェイクが起動すること", effects.shakeRemaining() > 0f);

        stats.onFloorCleared(25, 100f);
        assertEquals("雷撃被弾後はノーダメージ突破に加算されないこと", 0, stats.lowerNoDamageClears());
    }

    @Test
    public void lightningBoltZeroDamageDoesNotMarkDamagedOrSpawnEffect() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        stats.onFloorEntered(25, 100f);

        CombatEffectSystem effects = new CombatEffectSystem(new Random(42L));
        MallScreen.recordLightningBoltDamage(0, 10f, 5f, 10f, 8f, 100, 100, stats, effects);

        assertFalse("0ダメージでは被弾フラグが立たないこと", stats.tookDamageOnCurrentFloor());
        assertEquals("0ダメージでは被弾エフェクトが発生しないこと", 0, effects.activeCount());

        stats.onFloorCleared(25, 100f);
        assertEquals("0ダメージならノーダメージ突破に加算されること", 1, stats.lowerNoDamageClears());
    }

    @Test
    public void poisonTickDamageMarksDamagedAndPreventsNoDamageClear() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        stats.onFloorEntered(55, 100f);
        assertFalse(stats.tookDamageOnCurrentFloor());

        StatusEffect.Holder status = new StatusEffect.Holder();
        status.apply(StatusEffect.Kind.POISON, 5, false);

        MallScreen.PlayerStatusTickResult result = MallScreen.tickPlayerStatusOnce(
                status, 100, 100, false, stats);

        assertTrue("毒ダメージが発生すること", result.poisonDamage > 0);
        assertFalse(result.fatalPoison);
        assertTrue("毒ダメージで現在フロアの被弾フラグが立つこと", stats.tookDamageOnCurrentFloor());

        stats.onFloorCleared(55, 100f);
        assertEquals("毒被弾後は中層ノーダメージ突破に加算されないこと", 0, stats.middleNoDamageClears());
    }

    @Test
    public void fatalPoisonTickAlsoMarksDamaged() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        stats.onFloorEntered(90, 100f);

        StatusEffect.Holder status = new StatusEffect.Holder();
        status.apply(StatusEffect.Kind.POISON, 3, false);

        MallScreen.PlayerStatusTickResult result = MallScreen.tickPlayerStatusOnce(
                status, 1, 100, false, stats);

        assertTrue(result.poisonDamage > 0);
        assertTrue(result.fatalPoison);
        assertTrue("致死毒ダメージでも被弾フラグが立つこと", stats.tookDamageOnCurrentFloor());
    }

    @Test
    public void nonPoisonStatusTickDoesNotMarkDamaged() {
        TitleStats stats = new TitleStats();
        stats.onRunStarted();
        stats.onFloorEntered(10, 100f);

        StatusEffect.Holder status = new StatusEffect.Holder();
        status.apply(StatusEffect.Kind.HASTE, 3, false);

        MallScreen.PlayerStatusTickResult result = MallScreen.tickPlayerStatusOnce(
                status, 100, 100, true, stats);

        assertEquals(0, result.poisonDamage);
        assertFalse("毒以外の状態異常経過では被弾フラグが立たないこと", stats.tookDamageOnCurrentFloor());

        stats.onFloorCleared(10, 100f);
        assertEquals("無傷のまま突破すればノーダメージ突破に加算されること", 1, stats.lowerNoDamageClears());
    }
}
