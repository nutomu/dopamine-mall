package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * {@link StatusEffect} の単体テスト（Issue #77, #391）：
 * 重複適用・倍速/鈍足の排他・ボス持続半減・consumeSpeedTurn・tick・毒ダメージ・
 * 鈍足解除/上書き時の speedToggle リセットを検証する。
 */
public class StatusEffectTest {

    @Test
    public void bossDurationIsHalvedWithMinimumOne() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        holder.apply(StatusEffect.Kind.SLEEP, 5, true);
        assertEquals(2, holder.remaining(StatusEffect.Kind.SLEEP));

        holder.apply(StatusEffect.Kind.PARALYSIS, 1, true);
        assertEquals(1, holder.remaining(StatusEffect.Kind.PARALYSIS));
    }

    @Test
    public void duplicateApplyKeepsLongerRemainingDuration() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        holder.apply(StatusEffect.Kind.CONFUSION, 5, false);
        assertEquals(5, holder.remaining(StatusEffect.Kind.CONFUSION));

        // 短い持続で上書きされない
        holder.apply(StatusEffect.Kind.CONFUSION, 2, false);
        assertEquals(5, holder.remaining(StatusEffect.Kind.CONFUSION));

        // 長い持続なら延長される
        holder.apply(StatusEffect.Kind.CONFUSION, 8, false);
        assertEquals(8, holder.remaining(StatusEffect.Kind.CONFUSION));
    }

    @Test
    public void hasteAndSlowAreMutuallyExclusiveAndControlActionsPerTurn() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        assertEquals(1, holder.actionsPerTurn());

        holder.apply(StatusEffect.Kind.HASTE, 4, false);
        assertTrue(holder.has(StatusEffect.Kind.HASTE));
        assertEquals(2, holder.actionsPerTurn());

        // 鈍足適用で倍速は解除される
        holder.apply(StatusEffect.Kind.SLOW, 4, false);
        assertFalse(holder.has(StatusEffect.Kind.HASTE));
        assertTrue(holder.has(StatusEffect.Kind.SLOW));
        assertEquals(1, holder.actionsPerTurn());

        // 鈍足中は隔ターンで consumeSpeedTurn が交互に true/false を返す
        boolean first = holder.consumeSpeedTurn();
        boolean second = holder.consumeSpeedTurn();
        assertTrue("SLOW should alternate skip/act turns", first != second);
    }

    @Test
    public void incapacitatedAndTickExpirationWorkCorrectly() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        assertFalse(holder.incapacitated());

        holder.apply(StatusEffect.Kind.PARALYSIS, 1, false);
        assertTrue(holder.incapacitated());
        List<StatusEffect.Kind> expired = holder.tick();
        assertEquals(1, expired.size());
        assertEquals(StatusEffect.Kind.PARALYSIS, expired.get(0));
        assertFalse(holder.incapacitated());
        assertFalse(holder.any());
    }

    @Test
    public void poisonDamageHasMinimumOneAndScalesWithMaxHp() {
        assertEquals(1, StatusEffect.poisonDamage(10));
        assertEquals(2, StatusEffect.poisonDamage(100));
        assertEquals(10, StatusEffect.poisonDamage(500));
    }

    @Test
    public void slowSpeedToggleResetsOnNaturalExpiration() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        // 初回：奇数ターン（5ターン）鈍足で 1T:true, 2T:false, 3T:true, 4T:false, 5T:true → 自然解除
        holder.apply(StatusEffect.Kind.SLOW, 5, false);
        assertTrue(holder.consumeSpeedTurn());
        holder.tick();
        assertFalse(holder.consumeSpeedTurn());
        holder.tick();
        assertTrue(holder.consumeSpeedTurn());
        holder.tick();
        assertFalse(holder.consumeSpeedTurn());
        holder.tick();
        assertTrue(holder.consumeSpeedTurn());
        List<StatusEffect.Kind> expired = holder.tick();
        assertTrue(expired.contains(StatusEffect.Kind.SLOW));
        assertFalse(holder.has(StatusEffect.Kind.SLOW));

        // 再付与：初回と同じく1ターン目行動可（true）、2ターン目スキップ（false）
        holder.apply(StatusEffect.Kind.SLOW, 5, false);
        assertTrue("First turn after natural SLOW expiration should be actionable",
                holder.consumeSpeedTurn());
        assertFalse("Second turn after natural SLOW expiration should skip",
                holder.consumeSpeedTurn());
    }

    @Test
    public void slowSpeedToggleResetsOnClear() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        holder.apply(StatusEffect.Kind.SLOW, 5, false);
        // 1ターン目消費で speedToggle=true に進んだ状態で clear(SLOW)
        assertTrue(holder.consumeSpeedTurn());
        holder.clear(StatusEffect.Kind.SLOW);
        assertFalse(holder.has(StatusEffect.Kind.SLOW));

        // 再付与：1ターン目から一貫して行動可（true）→スキップ（false）
        holder.apply(StatusEffect.Kind.SLOW, 5, false);
        assertTrue("First turn after clear(SLOW) should be actionable",
                holder.consumeSpeedTurn());
        assertFalse("Second turn after clear(SLOW) should skip",
                holder.consumeSpeedTurn());
    }

    @Test
    public void slowSpeedToggleResetsOnHasteOverwrite() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        holder.apply(StatusEffect.Kind.SLOW, 5, false);
        // 1ターン目消費で speedToggle=true の状態で HASTE 上書き
        assertTrue(holder.consumeSpeedTurn());
        holder.apply(StatusEffect.Kind.HASTE, 5, false);
        assertFalse(holder.has(StatusEffect.Kind.SLOW));
        assertTrue(holder.has(StatusEffect.Kind.HASTE));

        // 再度 SLOW 付与：1ターン目から一貫して行動可（true）→スキップ（false）
        holder.apply(StatusEffect.Kind.SLOW, 5, false);
        assertTrue("First turn after HASTE overwrite should be actionable",
                holder.consumeSpeedTurn());
        assertFalse("Second turn after HASTE overwrite should skip",
                holder.consumeSpeedTurn());
    }

    @Test
    public void slowSpeedTogglePreservedWhenReappliedWhileActive() {
        StatusEffect.Holder holder = new StatusEffect.Holder();
        holder.apply(StatusEffect.Kind.SLOW, 3, false);
        // 1ターン目行動可（true）のあと、鈍足中に再付与（残りターン更新）
        assertTrue(holder.consumeSpeedTurn());
        holder.apply(StatusEffect.Kind.SLOW, 5, false);
        assertEquals(5, holder.remaining(StatusEffect.Kind.SLOW));

        // 鈍足継続中のため speedToggle はリセットされず、次のターンはスキップ（false）
        assertFalse("Reapplying SLOW while already active should not reset toggle",
                holder.consumeSpeedTurn());
        assertTrue(holder.consumeSpeedTurn());
    }

    @Test
    public void summaryCachesAndUpdatesOnMutationsAndLanguageSwitch() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            StatusEffect.Holder holder = new StatusEffect.Holder();

            // 初期状態は空文字かつキャッシュヒット
            String empty1 = holder.summary();
            String empty2 = holder.summary();
            assertEquals("", empty1);
            assertSame(empty1, empty2);

            // apply() で更新され、状態不変の連続呼び出しでは同一インスタンスを返す
            holder.apply(StatusEffect.Kind.SLEEP, 3, false);
            holder.apply(StatusEffect.Kind.POISON, 2, false);
            String ja1 = holder.summary();
            String ja2 = holder.summary();
            assertEquals("睡眠3 毒2", ja1);
            assertSame(ja1, ja2);

            // 短い持続時間の再適用（実質変化なし）ではキャッシュインスタンスを維持
            holder.apply(StatusEffect.Kind.SLEEP, 1, false);
            assertSame(ja1, holder.summary());

            // 言語切替で即座に追従し、再キャッシュされる
            Localization.setLanguage(Localization.Language.ENGLISH);
            String en1 = holder.summary();
            String en2 = holder.summary();
            assertEquals("Sleep3 Poison2", en1);
            assertSame(en1, en2);

            // tick() で残りターン更新・満了反映
            holder.tick();
            assertEquals("Sleep2 Poison1", holder.summary());
            holder.tick();
            assertEquals("Sleep1", holder.summary());

            // 排他上書き（HASTE / SLOW）
            holder.apply(StatusEffect.Kind.HASTE, 4, false);
            assertEquals("Sleep1 Haste4", holder.summary());
            holder.apply(StatusEffect.Kind.SLOW, 3, false);
            assertEquals("Sleep1 Slow3", holder.summary());

            // clear() / clearAll()
            holder.clear(StatusEffect.Kind.SLEEP);
            assertEquals("Slow3", holder.summary());
            holder.clearAll();
            assertEquals("", holder.summary());
        } finally {
            Localization.setLanguage(prevLang);
        }
    }
}
