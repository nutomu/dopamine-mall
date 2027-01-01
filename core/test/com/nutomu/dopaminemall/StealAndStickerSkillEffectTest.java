package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第7段階）：盗み・付与系スキル（{@link EnemySkill#STEAL_AND_FLEE}／
 * {@link EnemySkill#STEAL_AND_FLEE_ENHANCED}／{@link EnemySkill#DISCOUNT_STICKER}）の
 * 視覚効果（瞬間アイコン＋スパーク／割引タグスタンプ）とSE、演出軽減モード追従、非ブロッキング性の回帰テスト。
 */
public class StealAndStickerSkillEffectTest {

    @Test
    public void stealAndStickerCatalogProfilesMatchTwoLayerDesign() {
        SkillEffectCatalog.Profile steal = SkillEffectCatalog.profileOf(EnemySkill.STEAL_AND_FLEE);
        SkillEffectCatalog.Profile stealEnh = SkillEffectCatalog.profileOf(EnemySkill.STEAL_AND_FLEE_ENHANCED);
        SkillEffectCatalog.Profile sticker = SkillEffectCatalog.profileOf(EnemySkill.DISCOUNT_STICKER);

        assertNotNull(steal);
        assertNotNull(stealEnh);
        assertNotNull(sticker);

        assertEquals(SkillEffectCatalog.TriggerCategory.STEAL_OR_MARK, steal.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.STEAL_OR_MARK, stealEnh.trigger);
        assertEquals(SkillEffectCatalog.TriggerCategory.STEAL_OR_MARK, sticker.trigger);

        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, steal.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.REUSE_EXISTING, stealEnh.variant);
        assertEquals(SkillEffectCatalog.TriggerVariant.DEFAULT, sticker.variant);

        assertTrue(steal.reusesExistingAnimation);
        assertTrue(stealEnh.reusesExistingAnimation);
        assertFalse(sticker.reusesExistingAnimation);

        assertTrue(steal.results.contains(SkillEffectCatalog.ResultEffect.ITEM_TAKEN));
        assertTrue(stealEnh.results.contains(SkillEffectCatalog.ResultEffect.ITEM_TAKEN));
        assertTrue(sticker.results.contains(SkillEffectCatalog.ResultEffect.STICKER_APPLIED));
    }

    @Test
    public void normalStealEffectSpawnsIconAndSparksWithoutBlockingTempo() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(42L));
        fx.spawnStealEffect(5f, 5f, 6f, 5f);

        // 通常モード: バッグアイコン(1) + 奪取グロー(1) + スパーク(4) = 6粒子
        assertEquals("通常モードでは6粒子を生成すること", 6, fx.activeCount());
        assertEquals("盗難演出はヒットストップを入れないこと", 0f, fx.hitStopRemaining(), 0.0001f);
        assertEquals("盗難演出は画面シェイクを入れないこと", 0f, fx.shakeRemaining(), 0.0001f);

        // 0.45秒経過で全粒子が終了すること（最大寿命 0.40s）
        for (int i = 0; i < 9; i++) {
            float vd = fx.update(0.05f);
            assertEquals("ヒットストップなしのため視覚デルタが減衰しないこと", 0.05f, vd, 0.0001f);
        }
        assertEquals("寿命切れ後にアクティブ粒子が0へ戻ること", 0, fx.activeCount());
    }

    @Test
    public void reducedStealEffectKeepsIconAndShortensDuration() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(17L));
        normalFx.spawnStealEffect(5f, 5f, 6f, 5f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(17L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnStealEffect(5f, 5f, 6f, 5f);

        // 軽減モード: バッグアイコン(1) + 奪取グロー(1) + スパーク(2) = 4粒子
        assertEquals("演出軽減モードでは4粒子であること", 4, reducedFx.activeCount());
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
        assertTrue("通常モードは0.35秒時点でアイコンがまだ残っていること", normalFx.activeCount() > 0);
    }

    @Test
    public void normalAndReducedStickerEffectSpawnsStampIconWithoutBlockingTempo() {
        CombatEffectSystem normalFx = new CombatEffectSystem(new Random(77L));
        normalFx.spawnStickerEffect(5f, 5f);

        // 通常モード: 割引タグアイコン(1) + 貼付グロー(1) + リング(1) + スパーク(4) = 7粒子
        assertEquals("通常モードでは7粒子を生成すること", 7, normalFx.activeCount());
        assertEquals("割引シール演出はヒットストップを入れないこと", 0f, normalFx.hitStopRemaining(), 0.0001f);
        assertEquals("割引シール演出は画面シェイクを入れないこと", 0f, normalFx.shakeRemaining(), 0.0001f);

        CombatEffectSystem reducedFx = new CombatEffectSystem(new Random(77L));
        reducedFx.setReducedEffects(true);
        reducedFx.spawnStickerEffect(5f, 5f);

        // 軽減モード: 割引タグアイコン(1) + 貼付グロー(1) + スパーク(2) = 4粒子（リング省略）
        assertEquals("演出軽減モードでは4粒子であること", 4, reducedFx.activeCount());
        assertTrue(reducedFx.activeCount() < normalFx.activeCount());

        // 0.35秒時点で軽減モードは完了し、通常モードはまだ残る（通常0.44s / 軽減0.33s）
        for (int i = 0; i < 7; i++) {
            normalFx.update(0.05f);
            reducedFx.update(0.05f);
        }
        assertEquals("演出軽減モードは0.35秒以内に終了すること", 0, reducedFx.activeCount());
        assertTrue("通常モードは0.35秒時点でアイコンがまだ残っていること", normalFx.activeCount() > 0);

        // さらに0.15秒（計0.50秒）で通常モードも全滅すること
        for (int i = 0; i < 3; i++) {
            normalFx.update(0.05f);
        }
        assertEquals(0, normalFx.activeCount());
    }

    @Test
    public void mallScreenTriggerHelpersUseCatalogPlanAndAvoidWorldShapePass() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(99L));
        SoundEffects sfx = new SoundEffects();

        SkillEffectCatalog.EffectPlan stealPlan = MallScreen.triggerStealEffect(
                fx, sfx, EnemySkill.STEAL_AND_FLEE, 5f, 5f, 6f, 5f);
        assertNotNull(stealPlan);
        assertFalse(stealPlan.reducedEffects);
        assertTrue(stealPlan.showResultIcon);
        assertTrue(stealPlan.playSound);
        assertEquals(6, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan stealEnhReduced = MallScreen.triggerStealEffect(
                fx, sfx, EnemySkill.STEAL_AND_FLEE_ENHANCED, 5f, 5f, 6f, 5f);
        assertNotNull(stealEnhReduced);
        assertTrue(stealEnhReduced.reducedEffects);
        assertTrue("演出軽減時も結果アイコンは維持されること", stealEnhReduced.showResultIcon);
        assertTrue("演出軽減時もSE再生は維持されること", stealEnhReduced.playSound);
        assertEquals(4, fx.activeCount());

        fx.clear();
        fx.setReducedEffects(false);
        SkillEffectCatalog.EffectPlan stickerPlan = MallScreen.triggerStickerEffect(fx, sfx, 5f, 5f);
        assertNotNull(stickerPlan);
        assertFalse(stickerPlan.reducedEffects);
        assertTrue(stickerPlan.showResultIcon);
        assertTrue(stickerPlan.playSound);
        assertEquals(7, fx.activeCount());

        // null安全確認
        assertNotNull(MallScreen.triggerStealEffect(null, null, null, 0f, 0f, 1f, 0f));
        assertNotNull(MallScreen.triggerStickerEffect(null, null, 0f, 0f));
        sfx.playSkillSteal();
        sfx.playSkillSticker();

        // SpriteBatch完結のため WorldShapePass を起動しないこと
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20270101L);
        screen.enemies.clear();
        screen.clearWorldShapeEffectsForTest();
        MallScreen.triggerStealEffect(
                screen.combatEffects, sfx, EnemySkill.STEAL_AND_FLEE, 5f, 5f, 6f, 5f);
        MallScreen.triggerStickerEffect(screen.combatEffects, sfx, 5f, 5f);
        assertFalse("盗み・割引シール演出はSpriteBatch完結のためWorldShapePassを起動しないこと",
                screen.needsWorldShapePass());
    }
}
