package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第4段階）：視線・光線系（{@link SkillEffectCatalog.TriggerCategory#GAZE_BEAM} /
 * {@link EnemySkill#PETRIFY_GAZE} 直線型・{@link EnemySkill#LIGHTNING_BOLT} 落下柱型）の
 * エフェクト・演出軽減追従・SE呼び出しの回帰テスト。
 */
public class GazeBeamSkillEffectTest {

    @Test
    public void normalAndReducedPetrifyGazeBeamParticlesAndNoShake() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(42L));
        normalFx.spawnGazeBeamEffect(3f, 5f, 7f, 5f);

        // 通常モード: 2層ビーム + 1目元グロー + 1命中リング + 4火花 = 8粒子
        assertEquals("通常モードの石化視線は2ビーム＋1グロー＋1リング＋4火花の計8粒子であること",
                8, normalFx.activeCount());
        assertEquals("石化視線はシェイクを入れないこと", 0f, normalFx.shakeRemaining(), 0.0001f);
        assertEquals("石化視線はヒットストップを入れないこと", 0f, normalFx.hitStopRemaining(), 0.0001f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(42L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnGazeBeamEffect(3f, 5f, 7f, 5f);

        // 軽減モード: 1層ビーム + 1目元グロー + 2火花 = 4粒子
        assertEquals("軽減モードの石化視線は1ビーム＋1グロー＋2火花の計4粒子であること",
                4, reducedFx.activeCount());
        assertEquals("軽減モードでもシェイク0であること", 0f, reducedFx.shakeRemaining(), 0.0001f);
        assertEquals("軽減モードでもヒットストップ0であること", 0f, reducedFx.hitStopRemaining(), 0.0001f);

        for (int i = 0; i < 8; i++) {
            float vd = normalFx.update(0.05f);
            assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
            reducedFx.update(0.05f);
        }
        assertEquals("通常モードの石化視線が寿命切れ後に0へ戻ること", 0, normalFx.activeCount());
        assertEquals("軽減モードの石化視線が寿命切れ後に0へ戻ること", 0, reducedFx.activeCount());
    }

    @Test
    public void normalAndReducedLightningBoltPillarAndShakeBehavior() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(77L));
        normalFx.spawnLightningBoltEffect(6f, 4f);

        // 通常モード: 2層雷柱 + 1着弾グロー + 2衝撃リング + 6電気火花 = 11粒子
        assertEquals("通常モードの落雷は2雷柱＋1グロー＋2リング＋6火花の計11粒子であること",
                11, normalFx.activeCount());
        assertTrue("通常モードの落雷では軽量シェイクが発火すること", normalFx.shakeRemaining() > 0f);
        assertEquals("落雷演出はヒットストップを入れずテンポを妨げないこと",
                0f, normalFx.hitStopRemaining(), 0.0001f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(77L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnLightningBoltEffect(6f, 4f);

        // 軽減モード: 1層雷柱 + 1着弾グロー + 1衝撃リング + 3電気火花 = 6粒子
        assertEquals("軽減モードの落雷は1雷柱＋1グロー＋1リング＋3火花の計6粒子であること",
                6, reducedFx.activeCount());
        assertEquals("軽減モードでは画面シェイクを無効化すること", 0f, reducedFx.shakeRemaining(), 0.0001f);
        assertEquals("軽減モードではヒットストップも0であること", 0f, reducedFx.hitStopRemaining(), 0.0001f);

        for (int i = 0; i < 8; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("通常モードの落雷が寿命切れ後に0へ戻ること", 0, normalFx.activeCount());
        assertEquals("軽減モードの落雷が寿命切れ後に0へ戻ること", 0, reducedFx.activeCount());
        assertEquals("シェイクも0へ収束すること", 0f, normalFx.shakeRemaining(), 0.0001f);
    }

    @Test
    public void mallScreenTriggerHelpersUseCatalogPlanAndAreNullSafe() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(123L));
        SoundEffects sfx = new SoundEffects();

        SkillEffectCatalog.EffectPlan gazePlan = MallScreen.triggerPetrifyGazeEffect(
                fx, sfx, 2f, 2f, 5f, 2f);
        assertNotNull(gazePlan);
        assertEquals(SkillEffectCatalog.TriggerCategory.GAZE_BEAM, gazePlan.profile.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.LINEAR, gazePlan.profile.variant);
        assertTrue("通常時はSE再生が許可されること", gazePlan.playSound);
        assertEquals(8, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan boltReducedPlan = MallScreen.triggerLightningBoltEffect(
                fx, sfx, 4f, 4f);
        assertNotNull(boltReducedPlan);
        assertEquals(SkillEffectCatalog.TriggerCategory.GAZE_BEAM, boltReducedPlan.profile.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.PILLAR_DROP, boltReducedPlan.profile.variant);
        assertTrue(boltReducedPlan.reducedEffects);
        assertTrue("演出軽減時も可読性のためSE再生は維持されること", boltReducedPlan.playSound);
        assertEquals(6, fx.activeCount());

        // null引数でも例外を出さないこと
        assertNotNull(MallScreen.triggerPetrifyGazeEffect(null, null, 0f, 0f, 1f, 0f));
        assertNotNull(MallScreen.triggerLightningBoltEffect(null, null, 0f, 0f));
        sfx.playPetrifyGaze();
        sfx.playLightningBolt();
    }
}
