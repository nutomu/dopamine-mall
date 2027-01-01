package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第2段階）：叫び・威嚇系（{@link SkillEffectCatalog.TriggerCategory#SHOUT} /
 * {@link EnemySkill#DP_DRAIN_SHOUT}）の音波エフェクト・演出軽減追従・SE呼び出しの回帰テスト。
 */
public class ShoutSkillEffectTest {

    @Test
    public void normalShoutSpawnsRingsGlowSparksAndShakeWithoutHitStop() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(42L));
        fx.spawnShoutEffect(5f, 5f, 7f, 5f);

        // 通常モード: 3重リング + 1グロー + 8指向性火花 = 12粒子
        assertEquals("通常モードでは3リング＋1グロー＋8火花の計12粒子を生成すること",
                12, fx.activeCount());
        assertTrue("通常モードでは軽量シェイクが発火すること", fx.shakeRemaining() > 0f);
        assertEquals("叫び演出はヒットストップを入れずテンポを妨げないこと",
                0f, fx.hitStopRemaining(), 0.0001f);

        // 0.6秒経過ですべての粒子とシェイクが0へ収束すること
        for (int i = 0; i < 12; i++) {
            float vd = fx.update(0.05f);
            assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
        }
        assertEquals("寿命切れ後にアクティブ粒子が0へ戻ること", 0, fx.activeCount());
        assertEquals("シェイクも0へ収束すること", 0f, fx.shakeRemaining(), 0.0001f);
    }

    @Test
    public void reducedEffectsShoutLowersParticlesSuppressesShakeAndShortensDuration() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(10L));
        normalFx.spawnShoutEffect(4f, 4f, 4f, 7f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(10L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnShoutEffect(4f, 4f, 4f, 7f);

        // 軽減モード: 2重リング + 1グロー + 4指向性火花 = 7粒子
        assertEquals("演出軽減モードでは2リング＋1グロー＋4火花の計7粒子であること",
                7, reducedFx.activeCount());
        assertTrue("演出軽減モードは通常モードより粒子数が少ないこと",
                reducedFx.activeCount() < normalFx.activeCount());
        assertEquals("演出軽減モードでは画面シェイクを無効化すること",
                0f, reducedFx.shakeRemaining(), 0.0001f);
        assertEquals("演出軽減モードではヒットストップも0であること",
                0f, reducedFx.hitStopRemaining(), 0.0001f);

        // 軽減モードは durationScale=0.75 のため 0.35秒（0.05f * 7）で全滅するが、通常モードはまだ残る
        for (int i = 0; i < 7; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("演出軽減モードは0.35秒以内に全粒子が終了すること", 0, reducedFx.activeCount());
        assertTrue("通常モードは0.35秒時点で外側リングがまだ残っていること", normalFx.activeCount() > 0);
    }

    @Test
    public void mallScreenTriggerShoutEffectUsesCatalogPlanAndIsNullSafe() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(99L));
        SoundEffects sfx = new SoundEffects(); // 未ロード状態でも例外を出さずに安全終了すること

        SkillEffectCatalog.EffectPlan normalPlan = MallScreen.triggerShoutEffect(
                fx, sfx, 3f, 3f, 6f, 3f);
        assertNotNull(normalPlan);
        assertEquals(SkillEffectCatalog.TriggerCategory.SHOUT, normalPlan.profile.trigger);
        assertTrue("通常時はSE再生が許可されること", normalPlan.playSound);
        assertEquals(12, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan reducedPlan = MallScreen.triggerShoutEffect(
                fx, sfx, 3f, 3f, 3f, 3f);
        assertNotNull(reducedPlan);
        assertTrue(reducedPlan.reducedEffects);
        assertTrue("演出軽減時も可読性のためSE再生は維持されること", reducedPlan.playSound);
        assertEquals(7, fx.activeCount());

        // null引数でも例外を出さないこと
        assertNotNull(MallScreen.triggerShoutEffect(null, null, 0f, 0f, 1f, 0f));
        sfx.play(null);
        sfx.play(null, 1.0f, 1.0f);
        sfx.playSkillShout();
    }
}
