package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;

/**
 * {@link MallHudRenderer.HighFreqHudCache} の定常ヒット・値変化・言語切替時の更新を検証するテスト（Issue #617）。
 */
public class HighFreqHudCacheTest {

    private static MallHudRenderer.HudState baseState() {
        MallHudRenderer.HudState s = new MallHudRenderer.HudState();
        s.playerHp = 50;
        s.playerMaxHp = 60;
        s.dopamine = 100.0f;
        s.turn = 12;
        s.playerGold = 1234;
        s.inventorySize = 5;
        return s;
    }

    @Test
    public void steadyFrameReusesAllCachedStrings() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.HighFreqHudCache cache = new MallHudRenderer.HighFreqHudCache();
            MallHudRenderer.HudState s = baseState();

            cache.update(s, Localization.Language.JAPANESE);
            assertEquals(5, cache.formatCount);
            String hp = cache.hpText;
            String dp = cache.dpText;
            String turn = cache.turnText;
            String gold = cache.goldText;
            String inv = cache.invTitleText;

            assertEquals("50/60", hp);
            assertEquals("100%", dp);
            assertEquals(Localization.t("hud.turn", 12), turn);
            assertEquals(Localization.t("hud.gold", Localization.formatCurrency(1234)), gold);
            assertEquals(Localization.t("inv.title", 5, MallScreen.MAX_INVENTORY), inv);

            // 丸め値が変わらない微細な DP 揺れを含め、定常フレームでは再生成しない
            s.dopamine = 100.4f;
            cache.update(s, Localization.Language.JAPANESE);
            assertEquals(5, cache.formatCount);
            assertSame(hp, cache.hpText);
            assertSame(dp, cache.dpText);
            assertSame(turn, cache.turnText);
            assertSame(gold, cache.goldText);
            assertSame(inv, cache.invTitleText);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void updatesOnlyChangedFieldAndRespondsToLanguageSwitch() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.HighFreqHudCache cache = new MallHudRenderer.HighFreqHudCache();
            MallHudRenderer.HudState s = baseState();

            cache.update(s, Localization.Language.JAPANESE);
            String jpHp = cache.hpText;
            String jpDp = cache.dpText;
            String jpTurn = cache.turnText;
            String jpGold = cache.goldText;
            String jpInv = cache.invTitleText;

            // HP のみ変更 -> HP 以外は再利用
            s.playerHp = 45;
            cache.update(s, Localization.Language.JAPANESE);
            assertEquals(6, cache.formatCount);
            assertEquals("45/60", cache.hpText);
            assertSame(jpDp, cache.dpText);
            assertSame(jpTurn, cache.turnText);
            assertSame(jpGold, cache.goldText);
            assertSame(jpInv, cache.invTitleText);

            // 言語切替 (JP -> EN) -> 言語依存の 3 項目のみ即時反映（HP/DP は再利用）
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.update(s, Localization.Language.ENGLISH);
            assertEquals(9, cache.formatCount);
            assertSame(jpDp, cache.dpText);
            assertNotEquals(jpTurn, cache.turnText);
            assertNotEquals(jpGold, cache.goldText);
            assertNotEquals(jpInv, cache.invTitleText);
            assertEquals(Localization.t("hud.turn", 12), cache.turnText);
            assertEquals(Localization.t("hud.gold", Localization.formatCurrency(1234)), cache.goldText);
            assertEquals(Localization.t("inv.title", 5, MallScreen.MAX_INVENTORY), cache.invTitleText);

            // HP 以外の個別更新
            s.dopamine = 88.6f;
            s.turn = 13;
            s.playerGold = 2000;
            s.inventorySize = 6;
            cache.update(s, Localization.Language.ENGLISH);
            assertEquals(13, cache.formatCount);
            assertEquals("89%", cache.dpText);
            assertEquals(Localization.t("hud.turn", 13), cache.turnText);
            assertEquals(Localization.t("hud.gold", Localization.formatCurrency(2000)), cache.goldText);
            assertEquals(Localization.t("inv.title", 6, MallScreen.MAX_INVENTORY), cache.invTitleText);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void statusBadgeLabelCachesPerKindAndInvalidatesOnLanguageSwitch() {
        Localization.Language prev = Localization.getLanguage();
        try {
            StatusEffect.Kind kind = StatusEffect.KINDS[0];

            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.HighFreqHudCache cache = new MallHudRenderer.HighFreqHudCache();
            String first = cache.statusBadgeLabel(0, kind, 3, Localization.Language.JAPANESE);
            assertEquals(kind.label() + 3, first);
            assertEquals(1, cache.formatCount);

            // 同一ターン・同一言語なら再利用
            String second = cache.statusBadgeLabel(0, kind, 3, Localization.Language.JAPANESE);
            assertSame(first, second);
            assertEquals(1, cache.formatCount);

            // 残りターン変化で再生成
            String updated = cache.statusBadgeLabel(0, kind, 2, Localization.Language.JAPANESE);
            assertEquals(kind.label() + 2, updated);
            assertEquals(2, cache.formatCount);

            // 言語切替で即時再生成（残りターンが同じでも無効化される）
            Localization.setLanguage(Localization.Language.ENGLISH);
            String en = cache.statusBadgeLabel(0, kind, 2, Localization.Language.ENGLISH);
            assertEquals(kind.label() + 2, en);
            assertEquals(3, cache.formatCount);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void statusBadgeWidthReusesAndInvalidatesOnFontLangAndRem() {
        Localization.Language prev = Localization.getLanguage();
        try {
            StatusEffect.Kind kind = StatusEffect.KINDS[0];
            Object fontA = new Object();
            Object fontB = new Object();
            final int[] calls = {0};
            final float[] scale = {8f};
            MallHudRenderer.TextWidthMeasurer measurer = s -> {
                calls[0]++;
                return s.length() * scale[0];
            };

            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.HighFreqHudCache cache = new MallHudRenderer.HighFreqHudCache();

            float w1 = cache.statusBadgeWidth(0, kind, 3, Localization.Language.JAPANESE, fontA, measurer);
            assertEquals(1, calls[0]);
            assertEquals((kind.label() + 3).length() * 8f, w1, 0.001f);

            // 静止フレーム: 再計測0回
            float w2 = cache.statusBadgeWidth(0, kind, 3, Localization.Language.JAPANESE, fontA, measurer);
            assertEquals(1, calls[0]);
            assertEquals(w1, w2, 0.001f);

            // 残りターン変化で再計測
            float wRem = cache.statusBadgeWidth(0, kind, 12, Localization.Language.JAPANESE, fontA, measurer);
            assertEquals(2, calls[0]);
            assertNotEquals(w1, wRem);

            // フォント参照変化で再計測
            scale[0] = 10f;
            float wFont = cache.statusBadgeWidth(0, kind, 12, Localization.Language.JAPANESE, fontB, measurer);
            assertEquals(3, calls[0]);
            assertEquals((kind.label() + 12).length() * 10f, wFont, 0.001f);

            // 言語切替で再計測
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.statusBadgeWidth(0, kind, 12, Localization.Language.ENGLISH, fontB, measurer);
            assertEquals(4, calls[0]);
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
