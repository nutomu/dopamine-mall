package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #149（ショップPhase1：自販機・フードコート注文機のメニュー式購入・
 * 所持金／持ち物上限／束管理／タイムセール割引／日本語グリフ収録）の単体テスト。
 */
public class ShopMenuTest {

    @Test
    public void menusHaveValidEntriesAndSaleDiscount() {
        List<ShopMenu.Entry> vending = ShopMenu.entriesFor(ShopMenu.Kind.VENDING);
        List<ShopMenu.Entry> foodCourt = ShopMenu.entriesFor(ShopMenu.Kind.FOOD_COURT);
        assertFalse(vending.isEmpty());
        assertFalse(foodCourt.isEmpty());

        boolean hasMeal = false;
        for (ShopMenu.Entry e : foodCourt) {
            if (e.isMealService()) {
                hasMeal = true;
            }
            assertTrue(e.basePrice > 0);
            int salePrice = e.effectivePrice(FloorEvent.SALE);
            assertTrue(salePrice >= 1 && salePrice < e.basePrice);
            assertEquals(e.basePrice, e.effectivePrice(FloorEvent.NONE));
        }
        assertTrue("Food court must include immediate meal recovery", hasMeal);
        // Issue #196: 10x price scale check
        assertEquals(150, vending.get(0).basePrice);
        assertEquals(120, vending.get(0).effectivePrice(FloorEvent.SALE));
        assertEquals(300, foodCourt.get(0).basePrice);
        assertEquals(240, foodCourt.get(0).effectivePrice(FloorEvent.SALE));

        // Issue #290: フードコート注文機にハンバーガーが含まれ、おにぎり(180G)とスイーツ(300G)の中間価格(240G)
        ShopMenu.Entry burgerEntry = null;
        for (ShopMenu.Entry e : foodCourt) {
            if (!e.isMealService() && e.itemKind == Item.Kind.HAMBURGER) {
                burgerEntry = e;
                break;
            }
        }
        assertTrue("Food court menu must include HAMBURGER", burgerEntry != null);
        assertEquals(ShopMenu.FOOD_COURT_HAMBURGER_PRICE, burgerEntry.basePrice);
        assertEquals(240, burgerEntry.basePrice);
        assertEquals(192, burgerEntry.effectivePrice(FloorEvent.SALE));
    }

    @Test
    public void rejectsInsufficientGoldBeforeInventoryCheck() {
        ShopMenu.Entry drink = ShopMenu.entriesFor(ShopMenu.Kind.VENDING).get(0);
        List<Item> fullBag = filledBag(24, Item.Kind.DRINK);
        assertEquals(ShopMenu.PurchaseStatus.INSUFFICIENT_GOLD,
                ShopMenu.validatePurchase(drink, FloorEvent.NONE, drink.basePrice - 1,
                        fullBag, 24, 10, 30, 50f, 200f));
    }

    @Test
    public void rejectsFullBagForItemsButAllowsMealRecovery() {
        List<Item> fullBag = filledBag(24, Item.Kind.DRINK);
        ShopMenu.Entry onigiri = ShopMenu.entriesFor(ShopMenu.Kind.VENDING).get(1);
        assertEquals(ShopMenu.PurchaseStatus.INVENTORY_FULL,
                ShopMenu.validatePurchase(onigiri, FloorEvent.NONE, 500,
                        fullBag, 24, 10, 30, 50f, 200f));

        // フードコートのその場食事は持ち物枠24個満杯でも利用可能
        ShopMenu.Entry meal = ShopMenu.entriesFor(ShopMenu.Kind.FOOD_COURT).get(0);
        assertTrue(meal.isMealService());
        assertEquals(ShopMenu.PurchaseStatus.OK,
                ShopMenu.validatePurchase(meal, FloorEvent.NONE, 500,
                        fullBag, 24, 10, 30, 50f, 200f));

        // HP・DPともに満タンなら無駄遣いを防ぐ
        assertEquals(ShopMenu.PurchaseStatus.ALREADY_FULL,
                ShopMenu.validatePurchase(meal, FloorEvent.NONE, 500,
                        fullBag, 24, 30, 30, 200f, 200f));
    }

    @Test
    public void stackableBundleFitsIntoExistingStackEvenWhenBagFull() {
        List<Item> bag = filledBag(23, Item.Kind.DRINK);
        // 24枠目に乾電池7個（maxStack=10なので残り3個入る）
        bag.add(new Item(Item.Kind.BATTERY, 0, 0, 7));
        assertEquals(24, bag.size());

        // 乾電池x3は既存スタックにぴったり収まるのでOK
        assertEquals(ShopMenu.PurchaseStatus.OK,
                ShopMenu.checkInventoryFit(bag, Item.Kind.BATTERY, 3, 24));
        // 乾電池x4は1個あふれて新枠が必要になるためFULL
        assertEquals(ShopMenu.PurchaseStatus.INVENTORY_FULL,
                ShopMenu.checkInventoryFit(bag, Item.Kind.BATTERY, 4, 24));
    }

    @Test
    public void respectsMaxCarryLimit() {
        List<Item> bag = new ArrayList<Item>();
        bag.add(new Item(Item.Kind.BOWLING_BALL, 0, 0, 1));
        bag.add(new Item(Item.Kind.BOWLING_BALL, 0, 0, 1));
        assertEquals(ShopMenu.PurchaseStatus.MAX_CARRY,
                ShopMenu.checkInventoryFit(bag, Item.Kind.BOWLING_BALL, 1, 24));
    }

    @Test
    public void allJapaneseShopStringsExistInBitmapFonts() throws Exception {
        String[] fontPaths = {
            "android/assets/fonts/font24.fnt",
            "android/assets/fonts/font16.fnt",
        };
        String[] keys = {
            "shop.vending_title",
            "shop.food_court_title",
            "shop.sale_tag",
            "shop.header",
            "shop.hint",
            "shop.meal_full",
            "shop.meal_full_desc",
            "shop.meal_light",
            "shop.meal_light_desc",
            "shop.bought",
            "shop.ate_full",
            "shop.ate_light",
            "shop.no_gold",
            "shop.inv_full",
            "shop.max_carry",
            "shop.already_full",
            "shop.vending_hint",
            "shop.food_court_hint",
        };

        for (String relPath : fontPaths) {
            File file = new File(relPath);
            if (!file.exists()) {
                file = new File("..", relPath);
            }
            assertTrue("Font asset must exist for glyph verification: " + relPath, file.exists());
            Set<Character> glyphs = loadGlyphs(file);
            for (String key : keys) {
                String text = Localization.t(key);
                assertNotEquals(key, text);
                for (int i = 0; i < text.length(); i++) {
                    char c = text.charAt(i);
                    assertTrue("Missing glyph '" + c + "' in " + relPath + " for " + key,
                            glyphs.contains(c));
                }
            }
        }
    }

    private static List<Item> filledBag(int count, Item.Kind kind) {
        List<Item> bag = new ArrayList<Item>();
        for (int i = 0; i < count; i++) {
            bag.add(new Item(kind, 0, 0, 1));
        }
        return bag;
    }

    private static Set<Character> loadGlyphs(File fntFile) throws Exception {
        Set<Character> chars = new HashSet<Character>();
        Pattern p = Pattern.compile("char id=(\\d+)");
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(fntFile), "UTF-8"));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = p.matcher(line);
                if (m.find()) {
                    chars.add((char) Integer.parseInt(m.group(1)));
                }
            }
        } finally {
            br.close();
        }
        return chars;
    }
}
