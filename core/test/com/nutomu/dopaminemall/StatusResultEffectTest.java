package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第3段階）：状態異常付与の結果演出（色＋頭上形状アイコン＋カラーフラッシュ＋SE）と
 * 演出軽減モード追従・カタログ連携・非ブロッキング性の回帰テスト。
 */
public class StatusResultEffectTest {

    @Test
    public void allStatusKindsMapToCatalogResultProfiles() {
        for (StatusEffect.Kind kind : StatusEffect.Kind.values()) {
            SkillEffectCatalog.ResultEffect result = SkillEffectCatalog.resultEffectOf(kind);
            assertNotNull("ResultEffect must be mapped for " + kind.name(), result);

            SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(kind);
            assertNotNull("Profile must be mapped for " + kind.name(), profile);
            assertFalse("Pure status result profile should not add a trigger", profile.hasTriggerEffect());
            assertTrue("Status profile must have a result effect", profile.hasResultEffect());
            assertTrue("Profile results must contain mapped ResultEffect", profile.results.contains(result));
            assertEquals("Priority must match RESULT_IMPLEMENTATION_PRIORITY",
                    SkillEffectCatalog.RESULT_IMPLEMENTATION_PRIORITY, profile.implementationPriority);
        }
        assertNull(SkillEffectCatalog.resultEffectOf(null));
        assertNull(SkillEffectCatalog.profileOf((StatusEffect.Kind) null));
    }

    @Test
    public void normalStatusResultSpawnsIconGlowRingAccentsWithoutBlockingTempo() {
        for (StatusEffect.Kind kind : StatusEffect.Kind.values()) {
            CombatEffectSystem fx = new CombatEffectSystem(new Random(42L));
            fx.spawnStatusResultEffect(6f, 5f, kind);

            // 通常モード: 1 STATUS_ICON + 1 GLOW + 1 RING + 4 アクセント粒子 = 7粒子
            assertEquals("通常モードでは7粒子を生成すること (" + kind.name() + ")",
                    7, fx.activeCount());
            assertEquals("状態異常結果演出はヒットストップを入れないこと",
                    0f, fx.hitStopRemaining(), 0.0001f);
            assertEquals("状態異常結果演出は画面シェイクを入れないこと",
                    0f, fx.shakeRemaining(), 0.0001f);

            // 0.70秒経過で全粒子が終了すること（寿命0.62s）
            for (int i = 0; i < 14; i++) {
                float vd = fx.update(0.05f);
                assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
            }
            assertEquals("寿命切れ後にアクティブ粒子が0へ戻ること (" + kind.name() + ")",
                    0, fx.activeCount());
        }
    }

    @Test
    public void reducedEffectsKeepsStatusIconWhileTrimmingParticlesAndDuration() {
        for (StatusEffect.Kind kind : StatusEffect.Kind.values()) {
            CombatEffectSystem normalFx = new CombatEffectSystem(new Random(17L));
            normalFx.spawnStatusResultEffect(4f, 4f, kind);

            CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(17L));
            reducedFx.setReducedEffects(true);
            reducedFx.spawnStatusResultEffect(4f, 4f, kind);

            // 軽減モード: 1 STATUS_ICON + 1 GLOW + 2 アクセント粒子 = 4粒子（RING省略）
            assertEquals("演出軽減モードでは4粒子（アイコン維持）であること (" + kind.name() + ")",
                    4, reducedFx.activeCount());
            assertTrue("演出軽減モードは通常モードより粒子数が少ないこと",
                    reducedFx.activeCount() < normalFx.activeCount());
            assertEquals(0f, reducedFx.hitStopRemaining(), 0.0001f);
            assertEquals(0f, reducedFx.shakeRemaining(), 0.0001f);

            // 軽減モードは durationScale=0.75 のため 0.50秒（0.05f * 10）で全滅するが、通常モードはアイコンが残る
            for (int i = 0; i < 10; i++) {
                normalFx.update(0.05f);
                reducedFx.update(0.05f);
            }
            assertEquals("演出軽減モードは0.50秒以内に終了すること (" + kind.name() + ")",
                    0, reducedFx.activeCount());
            assertTrue("通常モードは0.50秒時点で頭上アイコンがまだ残っていること (" + kind.name() + ")",
                    normalFx.activeCount() > 0);
        }
    }

    @Test
    public void mallScreenTriggerStatusResultEffectUsesCatalogPlanAndAvoidsWorldShapePass() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(99L));
        SoundEffects sfx = new SoundEffects();

        SkillEffectCatalog.EffectPlan normalPlan = MallScreen.triggerStatusResultEffect(
                fx, sfx, 3f, 4f, StatusEffect.Kind.POISON);
        assertNotNull(normalPlan);
        assertTrue(normalPlan.showResultIcon);
        assertTrue(normalPlan.playSound);
        assertEquals(7, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan reducedPlan = MallScreen.triggerStatusResultEffect(
                fx, sfx, 3f, 4f, StatusEffect.Kind.PARALYSIS);
        assertNotNull(reducedPlan);
        assertTrue(reducedPlan.reducedEffects);
        assertTrue("演出軽減時も頭上アイコン表示は維持されること", reducedPlan.showResultIcon);
        assertTrue("演出軽減時もSE再生は維持されること", reducedPlan.playSound);
        assertEquals(4, fx.activeCount());

        // null安全確認
        assertNull(MallScreen.triggerStatusResultEffect(fx, sfx, 0f, 0f, null));
        assertNotNull(MallScreen.triggerStatusResultEffect(null, null, 0f, 0f, StatusEffect.Kind.SLOW));
        sfx.playStatusApplied(null);
        for (StatusEffect.Kind kind : StatusEffect.Kind.values()) {
            sfx.playStatusApplied(kind);
        }

        // SpriteBatch完結のため WorldShapePass を起動しないこと
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20270101L);
        screen.enemies.clear();
        screen.clearWorldShapeEffectsForTest();
        MallScreen.triggerStatusResultEffect(screen.combatEffects, sfx, 5f, 5f, StatusEffect.Kind.CONFUSION);
        assertFalse("状態異常結果演出はSpriteBatch完結のためWorldShapePassを起動しないこと",
                screen.needsWorldShapePass());
    }
}
