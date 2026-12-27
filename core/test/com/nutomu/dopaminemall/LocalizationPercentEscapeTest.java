package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #527: 引数なし Localization.t() / tOrNull() で %% が % にエスケープ解除されることを検証する。
 */
public class LocalizationPercentEscapeTest {
    private Localization.Language prevLanguage;

    @Before
    public void setUp() {
        prevLanguage = Localization.getLanguage();
    }

    @After
    public void tearDown() {
        Localization.setLanguage(prevLanguage);
    }

    @Test
    public void affectedKeysUnescapePercentInJapaneseAndEnglish() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("タイムセール -20%", Localization.t("custom.sale_inline"));
        assertEquals("1打62.5%×2（効果抽選2回）", Localization.t("effect.double_attack.desc"));
        assertEquals("1打62.5%×2（効果抽選2回）", ItemEffect.doubleAttack().description());
        assertEquals("確率で攻撃回数が増える（威力減衰なし）", ComboEffect.Kind.WEAPON_FOLLOW_UP.description());
        assertEquals("与ダメージの20%（最大5）HP回復", ComboEffect.Kind.WEAPON_VAMPIRISM.description());
        assertEquals("被弾時に125%威力で反撃する", ComboEffect.Kind.ARMOR_COUNTER.description());
        assertEquals("被弾時のダメージを30%軽減する", ComboEffect.Kind.ARMOR_IRON_WALL.description());
        assertEquals("被弾ダメージの25%を反射する", ComboEffect.Kind.ARMOR_THORNS.description());
        assertEquals("タイムセール -20%", Localization.tOrNull("custom.sale_inline"));

        Localization.setLanguage(Localization.Language.ENGLISH);
        assertEquals("Time Sale -20%", Localization.t("custom.sale_inline"));
        assertEquals("Hits twice (62.5% x2, 2 effect rolls)", Localization.t("effect.double_attack.desc"));
        assertEquals("Hits twice (62.5% x2, 2 effect rolls)", ItemEffect.doubleAttack().description());
        assertEquals("Chance to strike multiple times at full power", ComboEffect.Kind.WEAPON_FOLLOW_UP.description());
        assertEquals("Heals 20% of damage dealt (max 5 HP)", ComboEffect.Kind.WEAPON_VAMPIRISM.description());
        assertEquals("Counters for 125% damage when hit", ComboEffect.Kind.ARMOR_COUNTER.description());
        assertEquals("Reduces incoming damage by 30%", ComboEffect.Kind.ARMOR_IRON_WALL.description());
        assertEquals("Reflects 25% of incoming damage", ComboEffect.Kind.ARMOR_THORNS.description());
        assertEquals("Time Sale -20%", Localization.tOrNull("custom.sale_inline"));
    }

    @Test
    public void noRegisteredNoArgKeyLeavesLiteralDoublePercent() {
        List<String> keys = Localization.allKeys();
        assertTrue("Expected registered localization keys", keys.size() > 100);

        for (Localization.Language lang : Localization.Language.values()) {
            Localization.setLanguage(lang);
            List<String> offenders = new ArrayList<String>();
            for (String key : keys) {
                String rendered = Localization.t(key);
                // %s / %d を含まない引数なしキーで %% が残らないことを全件検証
                if (!rendered.contains("%s") && !rendered.contains("%d") && rendered.contains("%%")) {
                    offenders.add(lang + ":" + key + "=" + rendered);
                }
                String orNull = Localization.tOrNull(key);
                if (orNull != null && !orNull.contains("%s") && !orNull.contains("%d") && orNull.contains("%%")) {
                    offenders.add(lang + ":tOrNull:" + key + "=" + orNull);
                }
            }
            assertTrue("No-arg keys still containing %%: " + offenders, offenders.isEmpty());
        }
    }

    @Test
    public void normalKeysKeepZeroAllocationFastPath() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        String first = Localization.t("title.menu_start");
        String second = Localization.t("title.menu_start");
        assertSame("Normal key without %% should return cached string instance", first, second);
    }

    @Test
    public void edgeCasesWithNullArgsMixedSpecifiersAndQuadPercent() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("タイムセール -20%", Localization.t("custom.sale_inline", (Object[]) null));
        assertEquals("%%", Localization.t("%%%%"));
        assertEquals("値=%s (50%)", Localization.t("値=%s (50%%)"));
        assertFalse(Localization.t("effect.crit", 25).contains("%%"));
        assertEquals("クリティカル25%", Localization.t("effect.crit", 25));
    }

    @Test
    public void comboMessagesFormatEnemyThenDamageInEnglishAndJapanese() {
        Localization.setLanguage(Localization.Language.ENGLISH);
        assertEquals("Multi-Strike! Shopper took +12 extra damage!",
                Localization.t("msg.combo_follow_up", "Shopper", 12));
        assertEquals("Fixed Damage! Shopper took +12 damage!",
                Localization.t("msg.combo_shockwave", "Shopper", 12));
        assertEquals("Counter! Shopper took 8 damage!",
                Localization.t("msg.combo_counter", "Shopper", 8));
        assertEquals("Thorns! Shopper took 5 reflected damage!",
                Localization.t("msg.combo_thorns", "Shopper", 5));

        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("連続攻撃！ お客さんに+12の追撃ダメージ！",
                Localization.t("msg.combo_follow_up", "お客さん", 12));
        assertEquals("固定ダメージ！ お客さんに+12の追加ダメージ！",
                Localization.t("msg.combo_shockwave", "お客さん", 12));
        assertEquals("カウンター！ お客さんに8の反撃ダメージ！",
                Localization.t("msg.combo_counter", "お客さん", 8));
        assertEquals("トゲ反射！ お客さんに5ダメージを跳ね返した！",
                Localization.t("msg.combo_thorns", "お客さん", 5));
    }

    @Test
    public void allRegisteredKeysMatchFormatSpecifierOrderBetweenJapaneseAndEnglish() {
        List<String> keys = Localization.allKeys();
        assertTrue("Expected registered localization keys", keys.size() > 100);

        List<String> mismatches = new ArrayList<String>();
        for (String key : keys) {
            String ja = Localization.rawPattern(key, Localization.Language.JAPANESE);
            String en = Localization.rawPattern(key, Localization.Language.ENGLISH);
            List<String> jaSpecs = extractFormatSpecifiers(ja);
            List<String> enSpecs = extractFormatSpecifiers(en);
            if (!jaSpecs.equals(enSpecs)) {
                mismatches.add(key + " (JA=" + jaSpecs + ", EN=" + enSpecs + ")");
            }
        }
        assertTrue("Format specifier order/count mismatch between JA and EN: " + mismatches,
                mismatches.isEmpty());
    }

    private static List<String> extractFormatSpecifiers(String pattern) {
        List<String> specs = new ArrayList<String>();
        if (pattern == null) {
            return specs;
        }
        for (int i = 0; i < pattern.length(); i++) {
            if (pattern.charAt(i) == '%' && i + 1 < pattern.length()) {
                char next = pattern.charAt(i + 1);
                if (next == '%') {
                    i++;
                    continue;
                }
                if (next == 's' || next == 'd') {
                    specs.add("%" + next);
                    i++;
                }
            }
        }
        return specs;
    }
}
