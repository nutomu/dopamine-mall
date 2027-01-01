package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第8段階）：投擲系（{@link EnemySkill#MEDAL_THROW}／
 * {@link SkillEffectCatalog.PlayerAction#THROW}）および移動・離脱系
 * （{@link EnemySkill#HIT_AND_RUN}／{@link EnemySkill#CHARM_BAT}／
 * {@link SkillEffectCatalog.PlayerAction#DP_HIT_AND_AWAY}／
 * {@link SkillEffectCatalog.PlayerAction#DP_TACKLE}）の既存演出共通化・補完演出・SE、
 * 演出軽減モード追従、非ブロッキング性の回帰テスト。
 */
public class ThrowAndMovementSkillEffectTest {

    @Test
    public void throwAndMovementCatalogProfilesReuseExistingAnimations() {
        SkillEffectCatalog.Profile medal = SkillEffectCatalog.profileOf(EnemySkill.MEDAL_THROW);
        SkillEffectCatalog.Profile pThrow = SkillEffectCatalog.profileOf(SkillEffectCatalog.PlayerAction.THROW);
        SkillEffectCatalog.Profile hitRun = SkillEffectCatalog.profileOf(EnemySkill.HIT_AND_RUN);
        SkillEffectCatalog.Profile charmBat = SkillEffectCatalog.profileOf(EnemySkill.CHARM_BAT);
        SkillEffectCatalog.Profile dpHitAway = SkillEffectCatalog.profileOf(SkillEffectCatalog.PlayerAction.DP_HIT_AND_AWAY);
        SkillEffectCatalog.Profile dpTackle = SkillEffectCatalog.profileOf(SkillEffectCatalog.PlayerAction.DP_TACKLE);

        assertNotNull(medal);
        assertNotNull(pThrow);
        assertNotNull(hitRun);
        assertNotNull(charmBat);
        assertNotNull(dpHitAway);
        assertNotNull(dpTackle);

        assertEquals(SkillEffectCatalog.TriggerCategory.THROW, medal.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.THROW, pThrow.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.MOVEMENT, hitRun.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.MOVEMENT, charmBat.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.MOVEMENT, dpHitAway.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.MOVEMENT, dpTackle.trigger);

        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, medal.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, pThrow.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, hitRun.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, charmBat.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, dpHitAway.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, dpTackle.variant);

        assertTrue(medal.reusesExistingAnimation);
        assertTrue(pThrow.reusesExistingAnimation);
        assertTrue(hitRun.reusesExistingAnimation);
        assertTrue(charmBat.reusesExistingAnimation);
        assertTrue(dpHitAway.reusesExistingAnimation);
        assertTrue(dpTackle.reusesExistingAnimation);
        assertTrue(charmBat.results.contains(SkillEffectCatalog.ResultEffect.CONFUSION));
    }

    @Test
    public void normalAndReducedThrowLaunchEffectAreBriefAndNonBlocking() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(42L));
        normalFx.spawnThrowLaunchEffect(4f, 5f, 1f, 0f, true);

        // 通常モード: 発射グロー(1) + 推進スパーク(3) = 4粒子
        assertEquals("通常モードでは4粒子を生成すること", 4, normalFx.activeCount());
        assertEquals("投擲発射演出はヒットストップを入れないこと", 0f, normalFx.hitStopRemaining(), 0.0001f);
        assertEquals("投擲発射演出は画面シェイクを入れないこと", 0f, normalFx.shakeRemaining(), 0.0001f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(42L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnThrowLaunchEffect(4f, 5f, 1f, 0f, false);

        // 軽減モード: 発射グロー(1) + 推進スパーク(1) = 2粒子
        assertEquals("演出軽減モードでは2粒子であること", 2, reducedFx.activeCount());
        assertTrue(reducedFx.activeCount() < normalFx.activeCount());

        // 0.25秒経過で通常・軽減とも完了（最大寿命 通常0.20s / 軽減0.15s）
        for (int i = 0; i < 5; i++) {
            float vd = normalFx.update(0.05f);
            assertEquals(0.05f, vd, 0.0001f);
            reducedFx.update(0.05f);
        }
        assertEquals(0, normalFx.activeCount());
        assertEquals(0, reducedFx.activeCount());
    }

    @Test
    public void normalAndReducedMovementTrailEffectAreBriefAndNonBlocking() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(19L));
        normalFx.spawnMovementTrailEffect(3f, 3f, 5f, 3f, true);

        // 通常モード: 始点グロー(1) + 残像煙(2) + 風切りスパーク(2) = 5粒子
        assertEquals("通常モードでは5粒子を生成すること", 5, normalFx.activeCount());
        assertEquals("移動・離脱演出はヒットストップを入れないこと", 0f, normalFx.hitStopRemaining(), 0.0001f);
        assertEquals("移動・離脱演出は画面シェイクを入れないこと", 0f, normalFx.shakeRemaining(), 0.0001f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(19L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnMovementTrailEffect(3f, 3f, 5f, 3f, false);

        // 軽減モード: 始点グロー(1) + 残像煙(1) + 風切りスパーク(1) = 3粒子
        assertEquals("演出軽減モードでは3粒子であること", 3, reducedFx.activeCount());
        assertTrue(reducedFx.activeCount() < normalFx.activeCount());

        // 0.20秒時点で軽減モード（最大0.18s）は終了し、通常モード（最大0.24s）は残る
        for (int i = 0; i < 4; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("演出軽減モードは0.20秒以内に終了すること", 0, reducedFx.activeCount());
        assertTrue("通常モードは0.20秒時点でまだ残っていること", normalFx.activeCount() > 0);

        // さらに0.10秒（計0.30秒）で通常モードも完了
        for (int i = 0; i < 2; i++) {
            normalFx.update(0.05f);
        }
        assertEquals(0, normalFx.activeCount());
    }

    @Test
    public void mallScreenTriggerHelpersUseCatalogPlanAndAvoidWorldShapePass() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(88L));
        SoundEffects sfx = new SoundEffects();

        SkillEffectCatalog.EffectPlan enemyThrowPlan = MallScreen.triggerThrowEffect(
                fx, sfx, true, 5f, 5f, -1f, 0f);
        assertNotNull(enemyThrowPlan);
        assertFalse(enemyThrowPlan.reducedEffects);
        assertTrue(enemyThrowPlan.playSound);
        assertEquals(4, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan playerThrowPlan = MallScreen.triggerThrowEffect(
                fx, sfx, false, 5f, 5f, 0f, 1f);
        assertNotNull(playerThrowPlan);
        assertTrue(playerThrowPlan.reducedEffects);
        assertTrue("演出軽減時もSE再生は維持されること", playerThrowPlan.playSound);
        assertEquals(2, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(false);
        SkillEffectCatalog.EffectPlan batPlan = MallScreen.triggerMovementEffect(
                fx, sfx, EnemySkill.CHARM_BAT, null, 5f, 5f, 7f, 5f, true);
        assertNotNull(batPlan);
        assertTrue(batPlan.playSound);
        assertEquals(5, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan tacklePlan = MallScreen.triggerMovementEffect(
                fx, sfx, null, SkillEffectCatalog.PlayerAction.DP_TACKLE, 5f, 5f, 5f, 8f, false);
        assertNotNull(tacklePlan);
        assertTrue(tacklePlan.reducedEffects);
        assertEquals(3, fx.activeCount());

        // null安全確認
        assertNotNull(MallScreen.triggerThrowEffect(null, null, true, 0f, 0f, 1f, 0f));
        assertNotNull(MallScreen.triggerMovementEffect(null, null, null, null, 0f, 0f, 1f, 0f, true));
        sfx.playSkillThrow(true);
        sfx.playSkillThrow(false);
        sfx.playSkillMovement(true);
        sfx.playSkillMovement(false);

        // SpriteBatch完結のため WorldShapePass を起動しないこと
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20270101L);
        screen.enemies.clear();
        screen.clearWorldShapeEffectsForTest();
        MallScreen.triggerThrowEffect(screen.combatEffects, sfx, true, 5f, 5f, 1f, 0f);
        MallScreen.triggerMovementEffect(screen.combatEffects, sfx, EnemySkill.HIT_AND_RUN, null,
                5f, 5f, 6f, 5f, true);
        assertFalse("投擲・移動演出はSpriteBatch完結のためWorldShapePassを起動しないこと",
                screen.needsWorldShapePass());
    }
}
