package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Issue #196: GWT互換・ロケール非依存の3桁カンマ区切り＆通貨表示（円 / yen）の単体テスト。
 */
public class CurrencyFormatTest {

    @Test
    public void formatNumberAddsCommasCorrectly() {
        assertEquals("0", Localization.formatNumber(0));
        assertEquals("5", Localization.formatNumber(5));
        assertEquals("50", Localization.formatNumber(50));
        assertEquals("999", Localization.formatNumber(999));
        assertEquals("1,000", Localization.formatNumber(1000));
        assertEquals("1,230", Localization.formatNumber(1230));
        assertEquals("12,345", Localization.formatNumber(12345));
        assertEquals("1,000,000", Localization.formatNumber(1000000));
        assertEquals("-50", Localization.formatNumber(-50));
        assertEquals("-1,230", Localization.formatNumber(-1230));
        assertEquals("2,147,483,647", Localization.formatNumber(Integer.MAX_VALUE));
        assertEquals("-2,147,483,648", Localization.formatNumber(Integer.MIN_VALUE));
    }

    @Test
    public void formatCurrencyAndTemplatesMatchJapaneseAndEnglish() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("0円", Localization.formatCurrency(0));
            assertEquals("50円", Localization.formatCurrency(50));
            assertEquals("1,230円", Localization.formatCurrency(1230));
            assertEquals("1,000,000円", Localization.formatCurrency(1000000));
            assertEquals("所持金 1,230円",
                    Localization.t("hud.gold", Localization.formatCurrency(1230)));
            assertEquals("1,230円を手に入れた！",
                    Localization.t("msg.gold_gained", Localization.formatCurrency(1230)));
            assertEquals("所持金: 1,230円    持ち物: 5/24",
                    Localization.t("shop.header", Localization.formatCurrency(1230), 5, 24));
            assertEquals("所持金: 1,230円    費用: 100円    持ち物: 5/24",
                    Localization.t("npc.header", Localization.formatCurrency(1230),
                            Localization.formatCurrency(100), 5, 24));
            assertEquals("初期所持金+100円", Localization.t("title.explorer_buff"));
            assertEquals("初期所持金+200円", Localization.t("title.guide_buff"));
            assertEquals("最大HP+2・初期所持金+150円", Localization.t("title.master_buff"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            assertEquals("0 yen", Localization.formatCurrency(0));
            assertEquals("50 yen", Localization.formatCurrency(50));
            assertEquals("1,230 yen", Localization.formatCurrency(1230));
            assertEquals("1,000,000 yen", Localization.formatCurrency(1000000));
            assertEquals("GOLD 1,230 yen",
                    Localization.t("hud.gold", Localization.formatCurrency(1230)));
            assertEquals("Got 1,230 yen!",
                    Localization.t("msg.gold_gained", Localization.formatCurrency(1230)));
            assertEquals("Gold: 1,230 yen    Bag: 5/24",
                    Localization.t("shop.header", Localization.formatCurrency(1230), 5, 24));
            assertEquals("Gold: 1,230 yen    Fee: 100 yen    Bag: 5/24",
                    Localization.t("npc.header", Localization.formatCurrency(1230),
                            Localization.formatCurrency(100), 5, 24));
            assertEquals("Start Gold +100 yen", Localization.t("title.explorer_buff"));
            assertEquals("Start Gold +200 yen", Localization.t("title.guide_buff"));
            assertEquals("Max HP +2 / Gold +150 yen", Localization.t("title.master_buff"));
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
