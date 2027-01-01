package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Issue #870: DP専用消耗品（heal == 0, dopamine > 0）の効果表示・使用ログで
 * HP回復0が表示されないこと、および既存 heal > 0 アイテムの表記が変わらないことを検証する。
 */
public class ConsumableEffectFormatTest {

    private Localization.Language prevLang;

    @Before
    public void setUp() {
        prevLang = Localization.getLanguage();
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @After
    public void tearDown() {
        Localization.setLanguage(prevLang);
    }

    @Test
    public void energyDrinkEffectLinesOmitZeroHeal() {
        Item energyDrink = new Item(Item.Kind.ENERGY_DRINK, 0, 0);
        assertEquals("ドーパミン +60%", MallOverlayRenderer.formatInventoryEffectLine(energyDrink));

        ShopMenu.Entry shopEntry = ShopMenu.Entry.item(Item.Kind.ENERGY_DRINK, 1, 100);
        assertEquals("ドーパミン +60%", MallOverlayRenderer.shopEntryDescription(shopEntry));
    }

    @Test
    public void drinkWithHealAndDopamineKeepsExistingFormat() {
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        assertEquals("回復 +10 ドーパミン +30%", MallOverlayRenderer.formatInventoryEffectLine(drink));

        ShopMenu.Entry shopEntry = ShopMenu.Entry.item(Item.Kind.DRINK, 1, 50);
        assertEquals("回復 +10 ドーパミン +30%", MallOverlayRenderer.shopEntryDescription(shopEntry));
    }

    @Test
    public void usedMessageOmitsZeroHpOnlyForDopamineOnlyConsumables() {
        assertEquals("エナドリを使った！ドーパミンが 60% 回復した！",
                MallScreen.formatConsumableUsedMessage("エナドリ", 0, 0, 60));

        // heal > 0 の既存アイテムはHP満タン（実回復量 0）でも従来どおりHP表記を残す
        assertEquals("ドリンクを使った！HPが 0、ドーパミンが 30% 回復した！",
                MallScreen.formatConsumableUsedMessage("ドリンク", 10, 0, 30));
        assertEquals("ドリンクを使った！HPが 10、ドーパミンが 30% 回復した！",
                MallScreen.formatConsumableUsedMessage("ドリンク", 10, 10, 30));
    }
}
