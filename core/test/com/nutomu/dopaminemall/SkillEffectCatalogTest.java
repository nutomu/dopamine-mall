package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #821（第1段階）：{@link SkillEffectCatalog} の網羅性と演出軽減フックの検証。
 */
public class SkillEffectCatalogTest {

    @Test
    public void allEnemySkillsAreMappedWithoutGaps() {
        EnemySkill[] skills = EnemySkill.values();
        assertEquals("EnemySkill enum count", 20, skills.length);
        for (EnemySkill skill : skills) {
            SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(skill);
            assertNotNull("Missing profile for " + skill.name(), profile);
            assertNotNull("Missing trigger for " + skill.name(), profile.trigger);
            assertNotNull("Missing variant for " + skill.name(), profile.variant);
            assertTrue("Skill must have trigger or result: " + skill.name(),
                    profile.hasTriggerEffect() || profile.hasResultEffect());
        }
        assertNull(SkillEffectCatalog.profileOf((EnemySkill) null));
    }

    @Test
    public void allPlayerActionsAndDpSkillsAreMapped() {
        assertEquals(2, QuickActionSelector.DP_SKILL_COUNT);
        for (SkillEffectCatalog.PlayerAction action : SkillEffectCatalog.PlayerAction.values()) {
            SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(action);
            assertNotNull("Missing profile for " + action.name(), profile);
            assertTrue("Player action should reuse existing motion: " + action.name(),
                    profile.reusesExistingAnimation);
        }
        for (int i = 0; i < QuickActionSelector.DP_SKILL_COUNT; i++) {
            assertNotNull("Missing DP skill index " + i, SkillEffectCatalog.profileForDpSkill(i));
        }
        assertNull(SkillEffectCatalog.profileForDpSkill(-1));
        assertNull(SkillEffectCatalog.profileForDpSkill(QuickActionSelector.DP_SKILL_COUNT));
        assertNull(SkillEffectCatalog.profileOf((SkillEffectCatalog.PlayerAction) null));
    }

    @Test
    public void keyTwoLayerProfilesMatchConsensus() {
        SkillEffectCatalog.Profile shout = SkillEffectCatalog.profileOf(EnemySkill.DP_DRAIN_SHOUT);
        assertEquals(SkillEffectCatalog.TriggerCategory.SHOUT, shout.trigger);
        assertTrue(shout.results.contains(SkillEffectCatalog.ResultEffect.DP_DRAIN));
        assertTrue(shout.results.contains(SkillEffectCatalog.ResultEffect.CONFUSION));
        assertEquals(1, shout.implementationPriority);

        SkillEffectCatalog.Profile gaze = SkillEffectCatalog.profileOf(EnemySkill.PETRIFY_GAZE);
        assertEquals(SkillEffectCatalog.TriggerCategory.GAZE_BEAM, gaze.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.LINEAR, gaze.variant);
        assertTrue(gaze.results.contains(SkillEffectCatalog.ResultEffect.PARALYSIS));
        assertEquals(3, gaze.trigger.implementationPriority);
        assertEquals(SkillEffectCatalog.RESULT_IMPLEMENTATION_PRIORITY, gaze.implementationPriority);

        SkillEffectCatalog.Profile bolt = SkillEffectCatalog.profileOf(EnemySkill.LIGHTNING_BOLT);
        assertEquals(SkillEffectCatalog.TriggerCategory.GAZE_BEAM, bolt.trigger);
        assertEquals(SkillEffectCatalog.TriggerVariant.PILLAR_DROP, bolt.variant);
        assertTrue(bolt.results.contains(SkillEffectCatalog.ResultEffect.PARALYSIS));
        assertEquals(3, bolt.trigger.implementationPriority);
        assertEquals(SkillEffectCatalog.RESULT_IMPLEMENTATION_PRIORITY, bolt.implementationPriority);

        SkillEffectCatalog.Profile charmBat = SkillEffectCatalog.profileOf(EnemySkill.CHARM_BAT);
        assertEquals(SkillEffectCatalog.TriggerCategory.MOVEMENT, charmBat.trigger);
        assertTrue(charmBat.reusesExistingAnimation);
        assertTrue(charmBat.results.contains(SkillEffectCatalog.ResultEffect.CONFUSION));
        assertEquals(5, charmBat.trigger.implementationPriority);
        assertEquals(SkillEffectCatalog.RESULT_IMPLEMENTATION_PRIORITY, charmBat.implementationPriority);

        SkillEffectCatalog.Profile steal = SkillEffectCatalog.profileOf(EnemySkill.STEAL_AND_FLEE);
        assertEquals(SkillEffectCatalog.TriggerCategory.STEAL_OR_MARK, steal.trigger);
        assertTrue(steal.reusesExistingAnimation);
        assertTrue(steal.results.contains(SkillEffectCatalog.ResultEffect.ITEM_TAKEN));
        assertEquals(4, steal.trigger.implementationPriority);
        assertEquals(SkillEffectCatalog.RESULT_IMPLEMENTATION_PRIORITY, steal.implementationPriority);

        SkillEffectCatalog.Profile drain = SkillEffectCatalog.profileOf(EnemySkill.LIFE_DRAIN);
        assertEquals(SkillEffectCatalog.TriggerCategory.DRAIN, drain.trigger);
        assertTrue(drain.results.contains(SkillEffectCatalog.ResultEffect.HP_RECOVERED));
        assertEquals(4, drain.trigger.implementationPriority);
        assertEquals(SkillEffectCatalog.RESULT_IMPLEMENTATION_PRIORITY, drain.implementationPriority);

        boolean immutable = false;
        try {
            shout.results.add(SkillEffectCatalog.ResultEffect.POISON);
        } catch (UnsupportedOperationException expected) {
            immutable = true;
        }
        assertTrue("Profile.results must stay unmodifiable", immutable);
    }

    @Test
    public void reducedEffectsHookRespectsCombatEffectSystemFlag() {
        CombatEffectSystem system = new CombatEffectSystem();
        SkillEffectCatalog.Profile shout = SkillEffectCatalog.profileOf(EnemySkill.DP_DRAIN_SHOUT);

        SkillEffectCatalog.EffectPlan normal = SkillEffectCatalog.resolve(shout, system);
        assertFalse(normal.reducedEffects);
        assertTrue(normal.allowShakeAndHitStop);
        assertTrue(normal.showResultIcon);
        assertTrue(normal.playSound);
        assertEquals(1.0f, normal.intensityScale, 0.0001f);

        system.setReducedEffects(true);
        SkillEffectCatalog.EffectPlan reduced = SkillEffectCatalog.resolve(shout, system);
        assertTrue(reduced.reducedEffects);
        assertFalse(reduced.allowShakeAndHitStop);
        assertTrue("Result icon must stay readable in reduced mode", reduced.showResultIcon);
        assertTrue("SE must stay enabled in reduced mode", reduced.playSound);
        assertTrue(reduced.intensityScale < normal.intensityScale);
        assertTrue(reduced.durationScale <= normal.durationScale);
        assertNull(SkillEffectCatalog.resolve(null, system));
    }
}
