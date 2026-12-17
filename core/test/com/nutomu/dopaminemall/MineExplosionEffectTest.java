package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * MineExplosionEffect の単体テスト（Issue #160）。
 */
public class MineExplosionEffectTest {

    @Test
    public void triggerRegistersFlashAndDecaysUntilExpiry() {
        MineExplosionEffect fx = new MineExplosionEffect();
        assertTrue(fx.isEmpty());

        fx.trigger(5, 8);
        assertFalse(fx.isEmpty());
        assertEquals(1, fx.activeCount());

        MineExplosionEffect.BlastFlash flash = fx.activeFlashes().get(0);
        assertEquals(5, flash.centerX);
        assertEquals(8, flash.centerY);
        assertEquals(1f, flash.remainingRatio(), 0.0001f);
        assertEquals(0f, flash.progress(), 0.0001f);
        assertTrue(flash.tileAlpha(true) > flash.tileAlpha(false));
        assertTrue(flash.coreAlpha() > 0.8f);

        float initialRadius = flash.shockwaveRadiusTiles();
        fx.update(MineExplosionEffect.DURATION * 0.5f);
        assertEquals(1, fx.activeCount());
        assertEquals(0.5f, flash.remainingRatio(), 0.001f);
        assertTrue(flash.shockwaveRadiusTiles() > initialRadius);

        // 後半はコアフラッシュが消え、範囲フラッシュだけ残ってフェードする
        fx.update(MineExplosionEffect.DURATION * 0.25f);
        assertEquals(1, fx.activeCount());
        assertEquals(0f, flash.coreAlpha(), 0.0001f);
        assertTrue(flash.tileAlpha(false) > 0f);

        // 寿命を過ぎたら自動除去される
        fx.update(MineExplosionEffect.DURATION * 0.30f);
        assertTrue(fx.isEmpty());
        assertEquals(0, fx.activeCount());
    }

    @Test
    public void chainDetonationTracksMultipleIndependentPositions() {
        MineExplosionEffect fx = new MineExplosionEffect();
        fx.trigger(3, 4);
        fx.trigger(4, 4);
        fx.trigger(4, 5);

        assertEquals(3, fx.activeCount());
        assertEquals(3, fx.activeFlashes().get(0).centerX);
        assertEquals(4, fx.activeFlashes().get(1).centerX);
        assertEquals(5, fx.activeFlashes().get(2).centerY);

        fx.update(MineExplosionEffect.DURATION + 0.01f);
        assertTrue(fx.isEmpty());
    }

    @Test
    public void nonPositiveDeltaAndClearAreSafe() {
        MineExplosionEffect fx = new MineExplosionEffect();
        fx.trigger(2, 2);

        fx.update(0f);
        fx.update(-0.5f);
        assertEquals(1, fx.activeCount());
        assertEquals(1f, fx.activeFlashes().get(0).remainingRatio(), 0.0001f);

        fx.clear();
        assertTrue(fx.isEmpty());
    }
}
