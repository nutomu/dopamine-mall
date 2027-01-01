package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第4段階）：視線・光線系（{@link SkillEffectCatalog.TriggerCategory#GAZE_BEAM}）の
 * 直線型（{@link EnemySkill#PETRIFY_GAZE}）および落下・柱型（{@link EnemySkill#LIGHTNING_BOLT}）の
 * 視覚効果・演出軽減追従・SE呼び出しの回帰テスト。
 */
public class GazeBeamSkillEffectTest {

    @Test
    public void normalLinearGazeBeamSpawnsBeamGlowRingSparksShardsWithoutBlocking() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(42L));
        fx.spawnGazeBeamEffect(3f, 4f, 7f, 4f);

        // 通常モード: 1ビーム + 1瞳グロー + 1着弾リング + 6線分火花 + 4石化破片 = 13粒子
        assertEquals("通常モードの直線型視線は計13粒子を生成すること", 13, fx.activeCount());
        assertEquals("直線型視線はヒットストップを入れないこと", 0f, fx.hitStopRemaining(), 0.0001f);
        assertEquals("直線型視線は画面シェイクを入れないこと", 0f, fx.shakeRemaining(), 0.0001f);

        // 0.45秒経過で全粒子が寿命切れになること
        for (int i = 0; i < 9; i++) {
            float vd = fx.update(0.05f);
            assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
        }
        assertEquals("寿命切れ後にアクティブ粒子が0へ戻ること", 0, fx.activeCount());
    }

    @Test
    public void reducedLinearGazeBeamLowersParticlesAndShortensDuration() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(11L));
        normalFx.spawnGazeBeamEffect(2f, 2f, 6f, 6f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(11L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnGazeBeamEffect(2f, 2f, 6f, 6f);

        // 軽減モード: 1ビーム + 1瞳グロー + 1着弾リング + 3線分火花 + 2石化破片 = 8粒子
        assertEquals("演出軽減モードの直線型視線は計8粒子であること", 8, reducedFx.activeCount());
        assertTrue("演出軽減モードは通常モードより粒子数が少ないこと",
                reducedFx.activeCount() < normalFx.activeCount());

        // 軽減モードは durationScale=0.75 のため 0.25秒（0.05f * 5）で全滅するが通常モードは残る
        for (int i = 0; i < 5; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("演出軽減モードは0.25秒以内に終了すること", 0, reducedFx.activeCount());
        assertTrue("通常モードは0.25秒時点でビームや破片がまだ残っていること", normalFx.activeCount() > 0);
    }

    @Test
    public void normalLightningPillarSpawnsPillarZigzagGlowsRingsSparksAndShake() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(77L));
        fx.spawnLightningPillarEffect(2f, 5f, 6f, 5f);

        // 通常モード: 1メイン柱 + 3ジグザグ稲妻 + 1発動者グロー + 1着弾グロー + 2衝撃リング + 8帯電火花 = 16粒子
        assertEquals("通常モードの落雷柱は計16粒子を生成すること", 16, fx.activeCount());
        assertTrue("通常モードの落雷柱は軽量シェイクが発火すること", fx.shakeRemaining() > 0f);
        assertEquals("落雷柱はヒットストップを入れずテンポを妨げないこと", 0f, fx.hitStopRemaining(), 0.0001f);

        // 0.45秒経過で全粒子とシェイクが0へ収束すること
        for (int i = 0; i < 9; i++) {
            float vd = fx.update(0.05f);
            assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
        }
        assertEquals("寿命切れ後にアクティブ粒子が0へ戻ること", 0, fx.activeCount());
        assertEquals("シェイクも0へ収束すること", 0f, fx.shakeRemaining(), 0.0001f);
    }

    @Test
    public void reducedLightningPillarLowersParticlesSuppressesShakeAndShortensDuration() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(19L));
        normalFx.spawnLightningPillarEffect(4f, 4f, 4f, 8f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(19L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnLightningPillarEffect(4f, 4f, 4f, 8f);

        // 軽減モード: 1メイン柱 + 2ジグザグ稲妻 + 1発動者グロー + 1着弾グロー + 1衝撃リング + 4帯電火花 = 10粒子
        assertEquals("演出軽減モードの落雷柱は計10粒子であること", 10, reducedFx.activeCount());
        assertTrue("演出軽減モードは通常モードより粒子数が少ないこと",
                reducedFx.activeCount() < normalFx.activeCount());
        assertEquals("演出軽減モードでは画面シェイクを無効化すること", 0f, reducedFx.shakeRemaining(), 0.0001f);
        assertEquals("演出軽減モードではヒットストップも0であること", 0f, reducedFx.hitStopRemaining(), 0.0001f);

        // 軽減モードは durationScale=0.75 のため 0.25秒で全滅するが通常モードはまだ残る
        for (int i = 0; i < 5; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("演出軽減モードは0.25秒以内に終了すること", 0, reducedFx.activeCount());
        assertTrue("通常モードは0.25秒時点で柱やリングがまだ残っていること", normalFx.activeCount() > 0);
    }

    @Test
    public void mallScreenTriggerGazeBeamDispatchesVariantsAndIsNullSafe() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(123L));
        SoundEffects sfx = new SoundEffects(); // 未ロードでも安全終了すること

        // 直線型（PETRIFY_GAZE）
        SkillEffectCatalog.EffectPlan gazePlan = MallScreen.triggerGazeBeamEffect(
                EnemySkill.PETRIFY_GAZE, fx, sfx, 2f, 3f, 6f, 3f);
        assertNotNull(gazePlan);
        assertEquals(SkillEffectCatalog.TriggerCategory.GAZE_BEAM, gazePlan.profile.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.LINEAR, gazePlan.profile.variant);
        assertTrue(gazePlan.playSound);
        assertEquals(13, fx.activeCount());

        // 落下・柱型（LIGHTNING_BOLT）
        fx.clear();
        SkillEffectCatalog.EffectPlan boltPlan = MallScreen.triggerGazeBeamEffect(
                EnemySkill.LIGHTNING_BOLT, fx, sfx, 2f, 3f, 6f, 3f);
        assertNotNull(boltPlan);
        assertEquals(SkillEffectCatalog.TriggerCategory.GAZE_BEAM, boltPlan.profile.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.PILLAR_DROP, boltPlan.profile.variant);
        assertTrue(boltPlan.playSound);
        assertEquals(16, fx.activeCount());

        // 演出軽減時もSE許可は維持
        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan reducedBoltPlan = MallScreen.triggerGazeBeamEffect(
                EnemySkill.LIGHTNING_BOLT, fx, sfx, 2f, 3f, 6f, 3f);
        assertNotNull(reducedBoltPlan);
        assertTrue(reducedBoltPlan.reducedEffects);
        assertTrue(reducedBoltPlan.playSound);
        assertEquals(10, fx.activeCount());

        // 非GAZE_BEAMスキルやnull引数でも安全であること
        fx.clear();
        assertNull(MallScreen.triggerGazeBeamEffect(EnemySkill.DP_DRAIN_SHOUT, fx, sfx, 0f, 0f, 1f, 0f));
        assertNull(MallScreen.triggerGazeBeamEffect(null, fx, sfx, 0f, 0f, 1f, 0f));
        assertEquals(0, fx.activeCount());
        assertNotNull(MallScreen.triggerGazeBeamEffect(EnemySkill.PETRIFY_GAZE, null, null, 0f, 0f, 1f, 0f));
        sfx.playSkillGaze();
        sfx.playSkillLightning();
    }
}
