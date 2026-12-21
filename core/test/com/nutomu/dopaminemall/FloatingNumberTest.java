package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #279 第2段階（数値の頭上ポップ表示）の単体テスト。
 */
public class FloatingNumberTest {

    @Test
    public void lifecycleRisesFadesAndExpires() {
        FloatingNumber fn = new FloatingNumber();
        assertTrue(fn.isEmpty());

        fn.spawnDamage(5, 7, 18, false, false);
        assertEquals(1, fn.size());
        FloatingNumber.Entry e = fn.get(0);
        assertEquals("18", e.text);
        assertEquals(FloatingNumber.Kind.ENEMY_DAMAGE, e.kind);
        assertEquals(1f, FloatingNumber.alpha(e), 0.0001f);
        float y0 = FloatingNumber.offsetY(e);

        fn.update(0.20f);
        assertTrue(FloatingNumber.offsetY(e) > y0);
        assertEquals(1f, FloatingNumber.alpha(e), 0.0001f);

        // フェードアウト区間へ進める
        fn.update(0.25f);
        fn.update(0.15f);
        float fade = FloatingNumber.alpha(e);
        assertTrue("fade alpha should be in (0, 1): " + fade, fade > 0f && fade < 1f);

        // 表示時間を過ぎると消去される
        fn.update(0.25f);
        assertTrue(fn.isEmpty());
    }

    @Test
    public void sameTilePopupsStackVerticallyWithoutOverlap() {
        FloatingNumber fn = new FloatingNumber();
        fn.spawnDamage(3, 4, 10, false, false);
        fn.spawnDamage(3, 4, 24, true, false);
        fn.spawnDamage(4, 4, 8, false, true);

        assertEquals(3, fn.size());
        assertEquals("10", fn.get(0).text);
        assertEquals("24!", fn.get(1).text);
        assertEquals(FloatingNumber.Kind.CRITICAL_DAMAGE, fn.get(1).kind);
        assertEquals(FloatingNumber.Kind.PLAYER_DAMAGE, fn.get(2).kind);
        assertEquals(0f, fn.get(0).stackOffsetY, 0.0001f);
        assertEquals(FloatingNumber.STACK_OFFSET_Y, fn.get(1).stackOffsetY, 0.0001f);
        assertEquals(0f, fn.get(2).stackOffsetY, 0.0001f);
    }

    @Test
    public void respectsMaxCapIgnoresInvalidValuesAndClears() {
        FloatingNumber fn = new FloatingNumber();
        fn.spawnDamage(1, 1, 0, false, false);
        fn.spawnHeal(1, 1, -5);
        assertTrue(fn.isEmpty());

        for (int i = 0; i < FloatingNumber.MAX_POPUPS + 5; i++) {
            fn.spawnDamage(i, 0, i + 1, false, false);
        }
        assertEquals(FloatingNumber.MAX_POPUPS, fn.size());
        assertEquals("6", fn.get(0).text);

        // 異常に大きい delta はクランプされる
        fn.update(10f);
        assertFalse(fn.isEmpty());

        fn.clear();
        assertTrue(fn.isEmpty());
    }

    @Test
    public void evictionPrioritizesOldestNormalDamageOverImportantPopups() {
        FloatingNumber fn = new FloatingNumber();
        // 先頭に重要ポップ3種（会心・被弾・回復）を登録
        fn.spawnDamage(0, 0, 50, true, false);
        fn.spawnDamage(1, 0, 12, false, true);
        fn.spawnHeal(2, 0, 30);

        // 通常ダメージで上限超過まで埋める（重要3 + 通常21 = 24件、さらに通常3件追加）
        for (int i = 1; i <= FloatingNumber.MAX_POPUPS; i++) {
            fn.spawnDamage(i, 1, i, false, false);
        }
        assertEquals(FloatingNumber.MAX_POPUPS, fn.size());

        // 重要ポップ3種は先頭に残ったまま、最古の通常ダメージ(1, 2, 3)から順に削除される
        assertEquals("50!", fn.get(0).text);
        assertEquals(FloatingNumber.Kind.CRITICAL_DAMAGE, fn.get(0).kind);
        assertEquals("12", fn.get(1).text);
        assertEquals(FloatingNumber.Kind.PLAYER_DAMAGE, fn.get(1).kind);
        assertEquals("+30", fn.get(2).text);
        assertEquals(FloatingNumber.Kind.HEAL, fn.get(2).kind);
        assertEquals("4", fn.get(3).text);
        assertEquals(FloatingNumber.Kind.ENEMY_DAMAGE, fn.get(3).kind);

        // 通常ダメージが1件も無い状態で上限超過した場合は、最古の重要ポップが削除される
        fn.clear();
        for (int i = 1; i <= FloatingNumber.MAX_POPUPS; i++) {
            fn.spawnDamage(i, 2, i, true, false);
        }
        fn.spawnHeal(0, 3, 99);
        assertEquals(FloatingNumber.MAX_POPUPS, fn.size());
        assertEquals("2!", fn.get(0).text);
        assertEquals("+99", fn.get(FloatingNumber.MAX_POPUPS - 1).text);
    }

    @Test
    public void allKindsHaveValidColors() {
        for (FloatingNumber.Kind k : FloatingNumber.Kind.values()) {
            assertTrue(k.r >= 0f && k.r <= 1f);
            assertTrue(k.g >= 0f && k.g <= 1f);
            assertTrue(k.b >= 0f && k.b <= 1f);
        }
    }
}
