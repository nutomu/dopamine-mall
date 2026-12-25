package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #450（第1段階）：固定容量パーティクルプール・戦闘代表演出（通常攻撃・被ダメージ・敵撃破）・
 * 非ブロッキング短ヒットストップ・軽量シェイク・演出軽減設定の回帰テスト。
 */
public class CombatEffectSystemTest {

    @Test
    public void poolRespectsFixedCapacityAndRecyclesAfterExpiry() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(42L));
        assertEquals(CombatEffectSystem.MAX_CAPACITY, fx.effectiveCapacity());

        for (int i = 0; i < 40; i++) {
            fx.spawnEnemyDefeatEffect(5f, 5f, 0.9f, 0.3f, 0.2f, true);
        }
        assertTrue("通常モードの上限256件を超えないこと",
                fx.activeCount() <= CombatEffectSystem.MAX_CAPACITY);
        assertEquals("ピーク値も上限以内であること",
                CombatEffectSystem.MAX_CAPACITY, fx.peakActiveCount());
        assertTrue("上限超過分が計測されること", fx.droppedByCapCount() > 0);

        // 十分時間を進めると全粒子が解放されて再利用可能になる
        for (int step = 0; step < 30; step++) {
            fx.update(0.05f);
        }
        assertEquals("寿命切れ後はアクティブ0件になること", 0, fx.activeCount());

        fx.spawnAttackEffect(3f, 4f, 1, 0, false, false, false);
        assertTrue("解放後のプールから再利用して生成できること", fx.activeCount() > 0);
    }

    @Test
    public void attackHitStopIsVisualOnlyAndWithinSixtyMilliseconds() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(7L));
        fx.spawnAttackEffect(4f, 6f, 1, 0, true, false, false);

        assertTrue("会心攻撃で短ヒットストップが発火すること", fx.hitStopRemaining() > 0f);
        assertTrue("ヒットストップは60ms以内に収まること",
                fx.hitStopRemaining() <= CombatEffectSystem.MAX_HITSTOP + 0.0001f);
        assertTrue("会心攻撃で軽量シェイクが発火すること", fx.shakeRemaining() > 0f);

        // ヒットストップ前半フレームでは visualDelta が 0 になる
        float vd1 = fx.update(0.020f);
        assertEquals("ヒットストップ中は視覚デルタが0fであること", 0f, vd1, 0.0001f);

        // ヒットストップ終了後は通常の視覚デルタへ復帰する
        float vd2 = fx.update(0.050f);
        assertTrue("ヒットストップ消化後は正の視覚デルタが返ること", vd2 > 0f);
        assertEquals("ヒットストップが0へ収束すること", 0f, fx.hitStopRemaining(), 0.0001f);

        // シェイクも短時間で0へ収束する
        for (int i = 0; i < 10; i++) {
            fx.update(0.03f);
        }
        assertEquals(0f, fx.shakeRemaining(), 0.0001f);
        assertEquals(0f, fx.shakeOffsetX(), 0.0001f);
        assertEquals(0f, fx.shakeOffsetY(), 0.0001f);
    }

    @Test
    public void playerDamageAndEnemyDefeatSpawnExpectedParticles() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(123L));

        fx.spawnPlayerDamageEffect(2f, 3f, -1, 0, 18, 12, 50);
        int afterDamage = fx.activeCount();
        assertTrue("被ダメージで火花とリングが発生すること", afterDamage >= 7);
        assertTrue("低HP被弾でシェイクが発生すること", fx.shakeRemaining() > 0f);

        fx.clear();
        fx.spawnEnemyDefeatEffect(8f, 9f, 0.2f, 0.8f, 0.4f, false);
        int normalDefeat = fx.activeCount();
        assertTrue("通常敵撃破で破片・煙・光・リングが発生すること", normalDefeat >= 15);
        assertEquals("通常敵撃破単独ではヒットストップしないこと", 0f, fx.hitStopRemaining(), 0.0001f);

        fx.clear();
        fx.spawnEnemyDefeatEffect(8f, 9f, 0.9f, 0.2f, 0.2f, true);
        assertTrue("ボス撃破は通常敵より多い粒子を発生させること", fx.activeCount() > normalDefeat);
        assertTrue("ボス撃破はヒットストップとシェイクを伴うこと",
                fx.hitStopRemaining() > 0f && fx.shakeRemaining() > 0f);
    }

    @Test
    public void reducedEffectsDisablesShakeAndHitStopWhileKeepingHitCues() {
        CombatEffectSystem fx = new CombatEffectSystem(new Random(99L));
        fx.setReducedEffects(true);

        assertEquals(CombatEffectSystem.REDUCED_CAPACITY, fx.effectiveCapacity());
        assertEquals(CombatEffectSystem.FLASH_ALPHA_REDUCED, fx.flashMaxAlpha(), 0.0001f);

        fx.spawnAttackEffect(3f, 3f, 0, 1, true, true, true);
        assertEquals("演出軽減ON時はヒットストップ0", 0f, fx.hitStopRemaining(), 0.0001f);
        assertEquals("演出軽減ON時はシェイク0", 0f, fx.shakeRemaining(), 0.0001f);
        assertTrue("演出軽減ONでも当たり視認用の粒子は残ること", fx.activeCount() > 0);

        fx.spawnPlayerDamageEffect(3f, 4f, 0, 1, 20, 10, 50);
        assertEquals("被弾時もシェイク0", 0f, fx.shakeRemaining(), 0.0001f);

        // 上限96件で頭打ちになること
        for (int i = 0; i < 20; i++) {
            fx.spawnEnemyDefeatEffect(5f, 5f, 1f, 0.5f, 0.2f, true);
        }
        assertTrue("演出軽減ON時は96件以下で抑制されること",
                fx.activeCount() <= CombatEffectSystem.REDUCED_CAPACITY);
    }

    @Test
    public void combatEffectsDoNotTriggerWorldShapePassAndSettingsRowIsWired() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.loadFloorWithSeed(20261226L);
        screen.enemies.clear();
        screen.clearWorldShapeEffectsForTest();

        screen.combatEffects.spawnAttackEffect(5f, 5f, 1, 0, true, false, false);
        screen.combatEffects.spawnEnemyDefeatEffect(5f, 5f, 1f, 0.4f, 0.2f, false);
        assertFalse("CombatEffectSystem の描画は SpriteBatch 完結のため WorldShapePass を起動しないこと",
                screen.needsWorldShapePass());

        assertEquals("設定画面の行数が演出軽減追加で5行であること",
                5, MallOverlayRenderer.SETTINGS_ROW_COUNT);
        screen.setReducedEffects(true, false);
        assertTrue(screen.reducedEffects);
        assertTrue(screen.combatEffects.isReducedEffects());

        String labelJa = Localization.t("settings.reduced_effects");
        String descJa = Localization.t("settings.reduced_effects_desc");
        assertNotNull(labelJa);
        assertNotNull(descJa);
        assertFalse(labelJa.isEmpty());
        assertFalse(descJa.isEmpty());
    }
}
