package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第6段階）：床変化系スキル（{@link EnemySkill#SLIPPERY_TRAIL}／{@link EnemySkill#SLIPPERY_SPREAD}）の
 * 視覚効果（床面のきらめき・波紋）とSE、演出軽減モード追従、画面内フィルタ、非ブロッキング性の回帰テスト。
 */
public class FloorChangeSkillEffectTest {

    @Test
    public void slipperyTrailAndSpreadCatalogProfilesMatchFloorChangeTrigger() {
        SkillEffectCatalog.Profile trail = SkillEffectCatalog.profileOf(EnemySkill.SLIPPERY_TRAIL);
        SkillEffectCatalog.Profile spread = SkillEffectCatalog.profileOf(EnemySkill.SLIPPERY_SPREAD);

        assertNotNull(trail);
        assertNotNull(spread);
        assertEquals(SkillEffectCatalog.TriggerCategory.FLOOR_CHANGE, trail.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.FLOOR_CHANGE, spread.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.DEFAULT, trail.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.DEFAULT, spread.variant);
        assertTrue(trail.hasTriggerEffect());
        assertTrue(spread.hasTriggerEffect());
        assertFalse(trail.hasResultEffect());
        assertFalse(spread.hasResultEffect());
    }

    @Test
    public void normalFloorChangeEffectSpawnsShimmerParticlesWithoutBlockingTempo() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(42L));
        fx.spawnFloorChangeEffect(5f, 5f);

        // 通常モード: 床グロー(1) + 波紋RING(1) + きらめき粒(3) = 5粒子
        assertEquals("通常モードでは1タイルあたり5粒子を生成すること", 5, fx.activeCount());
        assertEquals("床変化演出はヒットストップを入れないこと", 0f, fx.hitStopRemaining(), 0.0001f);
        assertEquals("床変化演出は画面シェイクを入れないこと", 0f, fx.shakeRemaining(), 0.0001f);

        // 0.40秒経過で全粒子が終了すること（最大寿命 0.34s）
        for (int i = 0; i < 8; i++) {
            float vd = fx.update(0.05f);
            assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
        }
        assertEquals("寿命切れ後にアクティブ粒子が0へ戻ること", 0, fx.activeCount());
    }

    @Test
    public void reducedEffectsTrimsFloorChangeParticlesAndDuration() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(17L));
        normalFx.spawnFloorChangeEffect(5f, 5f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(17L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnFloorChangeEffect(5f, 5f);

        // 軽減モード: 床グロー(1) + きらめき粒(1) = 2粒子（RING省略）
        assertEquals("演出軽減モードでは1タイルあたり2粒子であること", 2, reducedFx.activeCount());
        assertTrue("演出軽減モードは通常モードより粒子数が少ないこと",
                reducedFx.activeCount() < normalFx.activeCount());
        assertEquals(0f, reducedFx.hitStopRemaining(), 0.0001f);
        assertEquals(0f, reducedFx.shakeRemaining(), 0.0001f);

        // 軽減モードは durationScale=0.75 のため 0.25秒（0.05f * 5）で全滅するが、通常モードは残る
        for (int i = 0; i < 5; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("演出軽減モードは0.25秒以内に終了すること", 0, reducedFx.activeCount());
        assertTrue("通常モードは0.25秒時点で粒子がまだ残っていること", normalFx.activeCount() > 0);
    }

    @Test
    public void mallScreenTriggerFloorChangeEffectUsesCatalogPlanAndAvoidsWorldShapePass() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(99L));
        SoundEffects sfx = new SoundEffects();

        SkillEffectCatalog.EffectPlan normalPlan = MallScreen.triggerFloorChangeEffect(
                fx, sfx, EnemySkill.SLIPPERY_TRAIL, 5f, 5f, true);
        assertNotNull(normalPlan);
        assertFalse(normalPlan.reducedEffects);
        assertTrue(normalPlan.playSound);
        assertEquals(5, fx.activeCount());

        // 十字拡散の2タイル目以降（playSound=false）でも視覚効果のみ追加されること
        SkillEffectCatalog.EffectPlan spreadPlan = MallScreen.triggerFloorChangeEffect(
                fx, sfx, EnemySkill.SLIPPERY_SPREAD, 6f, 5f, false);
        assertNotNull(spreadPlan);
        assertEquals(10, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan reducedPlan = MallScreen.triggerFloorChangeEffect(
                fx, sfx, EnemySkill.SLIPPERY_SPREAD, 5f, 5f, true);
        assertNotNull(reducedPlan);
        assertTrue(reducedPlan.reducedEffects);
        assertTrue("演出軽減時もSE再生は維持されること", reducedPlan.playSound);
        assertEquals(2, fx.activeCount());

        // 画面内フィルタ境界値確認（横±7・縦±4以内）
        assertTrue(MallScreen.isTileNearPlayerView(10, 10, 10, 10));
        assertTrue(MallScreen.isTileNearPlayerView(17, 14, 10, 10));
        assertTrue(MallScreen.isTileNearPlayerView(3, 6, 10, 10));
        assertFalse(MallScreen.isTileNearPlayerView(18, 10, 10, 10));
        assertFalse(MallScreen.isTileNearPlayerView(10, 15, 10, 10));

        // null安全確認
        assertNotNull(MallScreen.triggerFloorChangeEffect(null, null, null, 0f, 0f, true));
        sfx.playSkillFloorChange();
        sfx.playSkillFloorChange(true);

        // SpriteBatch完結のため WorldShapePass を起動しないこと
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20270101L);
        screen.enemies.clear();
        screen.clearWorldShapeEffectsForTest();
        MallScreen.triggerFloorChangeEffect(
                screen.combatEffects, sfx, EnemySkill.SLIPPERY_SPREAD, 5f, 5f, true);
        assertFalse("床変化演出はSpriteBatch完結のためWorldShapePassを起動しないこと",
                screen.needsWorldShapePass());
    }
}
