package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第5段階）：吸収・回復系スキル（{@link EnemySkill#LIFE_DRAIN}）の
 * 視覚効果（対象から発動者への吸収粒＋発動者のHP回復演出）とSE、演出軽減モード追従、
 * 非ブロッキング性の回帰テスト。
 */
public class DrainSkillEffectTest {

    @Test
    public void lifeDrainCatalogProfileMatchesDrainTriggerAndHpRecoveredResult() {
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(EnemySkill.LIFE_DRAIN);
        assertNotNull(profile);
        assertEquals(SkillEffectCatalog.TriggerCategory.DRAIN, profile.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.DEFAULT, profile.variant);
        assertTrue(profile.hasTriggerEffect());
        assertTrue(profile.hasResultEffect());
        assertTrue(profile.results.contains(SkillEffectCatalog.ResultEffect.HP_RECOVERED));
    }

    @Test
    public void normalDrainEffectSpawnsStreamAndHealParticlesWithoutBlockingTempo() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(42L));
        fx.spawnDrainEffect(6f, 5f, 5f, 5f);

        // 通常モード: 対象GLOW(1) + 吸収SPARK(8) + 回復GLOW(1) + 回復RING(1) + 上昇回復粒(3) = 14粒子
        assertEquals("通常モードでは14粒子を生成すること", 14, fx.activeCount());
        assertEquals("吸収演出はヒットストップを入れないこと", 0f, fx.hitStopRemaining(), 0.0001f);
        assertEquals("吸収演出は画面シェイクを入れないこと", 0f, fx.shakeRemaining(), 0.0001f);

        // 0.50秒経過で全粒子が終了すること（最大寿命 0.44s）
        for (int i = 0; i < 10; i++) {
            float vd = fx.update(0.05f);
            assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
        }
        assertEquals("寿命切れ後にアクティブ粒子が0へ戻ること", 0, fx.activeCount());
    }

    @Test
    public void reducedEffectsTrimsDrainParticlesAndDurationWhileKeepingHealReadability() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(17L));
        normalFx.spawnDrainEffect(6f, 5f, 5f, 5f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(17L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnDrainEffect(6f, 5f, 5f, 5f);

        // 軽減モード: 対象GLOW(1) + 吸収SPARK(4) + 回復GLOW(1) + 上昇回復粒(2) = 8粒子（RING省略）
        assertEquals("演出軽減モードでは8粒子（吸収＋回復の可読性維持）であること", 8, reducedFx.activeCount());
        assertTrue("演出軽減モードは通常モードより粒子数が少ないこと",
                reducedFx.activeCount() < normalFx.activeCount());
        assertEquals(0f, reducedFx.hitStopRemaining(), 0.0001f);
        assertEquals(0f, reducedFx.shakeRemaining(), 0.0001f);

        // 軽減モードは durationScale=0.75 のため 0.35秒（0.05f * 7）で全滅するが、通常モードは残る
        for (int i = 0; i < 7; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("演出軽減モードは0.35秒以内に終了すること", 0, reducedFx.activeCount());
        assertTrue("通常モードは0.35秒時点で回復光粒がまだ残っていること", normalFx.activeCount() > 0);
    }

    @Test
    public void mallScreenTriggerDrainEffectUsesCatalogPlanAndAvoidsWorldShapePass() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(99L));
        SoundEffects sfx = new SoundEffects();

        SkillEffectCatalog.EffectPlan normalPlan = MallScreen.triggerDrainEffect(
                fx, sfx, 6f, 5f, 5f, 5f);
        assertNotNull(normalPlan);
        assertFalse(normalPlan.reducedEffects);
        assertTrue(normalPlan.showResultIcon);
        assertTrue(normalPlan.playSound);
        assertEquals(14, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan reducedPlan = MallScreen.triggerDrainEffect(
                fx, sfx, 6f, 5f, 5f, 5f);
        assertNotNull(reducedPlan);
        assertTrue(reducedPlan.reducedEffects);
        assertTrue("演出軽減時も回復結果表現は維持されること", reducedPlan.showResultIcon);
        assertTrue("演出軽減時もSE再生は維持されること", reducedPlan.playSound);
        assertEquals(8, fx.activeCount());

        // null安全確認
        assertNotNull(MallScreen.triggerDrainEffect(null, null, 0f, 0f, 1f, 1f));
        sfx.playSkillDrain();

        // SpriteBatch完結のため WorldShapePass を起動しないこと
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20270101L);
        screen.enemies.clear();
        screen.clearWorldShapeEffectsForTest();
        MallScreen.triggerDrainEffect(screen.combatEffects, sfx, 6f, 5f, 5f, 5f);
        assertFalse("吸収・回復演出はSpriteBatch完結のためWorldShapePassを起動しないこと",
                screen.needsWorldShapePass());
    }
}
