package com.nutomu.dopaminemall;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * ショップPhase1（自販機・食券機）の商品ラインナップ・価格計算・
 * 購入可否判定（所持金・持ち物上限24個・束管理・満タン判定）を担当する純粋ロジック（Issue #149）。
 * OpenGL 非依存で単体テスト可能。
 */
public final class ShopMenu {

    /** ショップの種類（Phase1は自販機と食券機の2種）。 */
    public enum Kind {
        VENDING("shop.vending_title"),
        FOOD_COURT("shop.food_court_title");

        public final String titleKey;

        Kind(String titleKey) {
            this.titleKey = titleKey;
        }

        public String title() {
            return Localization.t(titleKey);
        }
    }

    /** 購入可否判定の結果。 */
    public enum PurchaseStatus {
        OK,
        INSUFFICIENT_GOLD,
        INVENTORY_FULL,
        MAX_CARRY,
        ALREADY_FULL
    }

    /** ショップメニューの1項目（アイテム購入 または その場での食事回復）。 */
    public static final class Entry {
        /** 購入するアイテム種別。null のときはその場回復サービス（持ち物枠不要）。 */
        public final Item.Kind itemKind;
        /** アイテム購入時の個数（束アイテムは複数個）。 */
        public final int count;
        /** 通常価格（G）。 */
        public final int basePrice;
        /** その場回復：HP全回復かどうか。 */
        public final boolean healFull;
        /** その場回復：固定HP回復量（healFull=false のとき使用）。 */
        public final int healHp;
        /** その場回復：DP回復量。 */
        public final float restoreDp;
        /** その場回復の表示名キー（itemKind==null のとき使用）。 */
        public final String labelKey;
        /** その場回復の説明キー（itemKind==null のとき使用）。 */
        public final String descKey;
        /** その場回復のログメッセージキー（itemKind==null のとき使用）。 */
        public final String logKey;

        private Entry(Item.Kind itemKind, int count, int basePrice,
                      boolean healFull, int healHp, float restoreDp,
                      String labelKey, String descKey, String logKey) {
            this.itemKind = itemKind;
            this.count = count;
            this.basePrice = basePrice;
            this.healFull = healFull;
            this.healHp = healHp;
            this.restoreDp = restoreDp;
            this.labelKey = labelKey;
            this.descKey = descKey;
            this.logKey = logKey;
        }

        static Entry item(Item.Kind kind, int count, int basePrice) {
            return new Entry(kind, count, basePrice, false, 0, 0f, null, null, null);
        }

        static Entry meal(int basePrice, boolean healFull, int healHp, float restoreDp,
                          String labelKey, String descKey, String logKey) {
            return new Entry(null, 0, basePrice, healFull, healHp, restoreDp,
                    labelKey, descKey, logKey);
        }

        public boolean isMealService() {
            return itemKind == null;
        }

        /** フロアイベント（タイムセール時は20%オフ）を考慮した実効価格（G）。 */
        public int effectivePrice(FloorEvent event) {
            if (event == FloorEvent.SALE) {
                return Math.max(1, (basePrice * 4) / 5);
            }
            return basePrice;
        }

        /** メニュー行の商品名。 */
        public String label() {
            if (isMealService()) {
                return Localization.t(labelKey);
            }
            return itemKind.label() + (count > 1 ? " x" + count : "");
        }

        /** メニュー行の記号（アイテムは Item.Kind.symbol、食事は '+'）。 */
        public char symbol() {
            return isMealService() ? '+' : itemKind.symbol;
        }
    }

    private static final List<Entry> VENDING_ENTRIES = Collections.unmodifiableList(Arrays.asList(
            Entry.item(Item.Kind.DRINK, 1, 150),
            Entry.item(Item.Kind.ENERGY_DRINK, 1, 400),
            Entry.item(Item.Kind.ONIGIRI, 1, 200),
            Entry.item(Item.Kind.SWEETS, 1, 350),
            Entry.item(Item.Kind.BATTERY, 3, 250)
    ));

    /** 食券機のハンバーガー価格（おにぎり R10=180G とスイーツ R20=300G の中間。Issue #290）。 */
    public static final int FOOD_COURT_HAMBURGER_PRICE = 240;

    private static final List<Entry> FOOD_COURT_ENTRIES = Collections.unmodifiableList(Arrays.asList(
            Entry.meal(300, true, 0, 40f,
                    "shop.meal_full", "shop.meal_full_desc", "shop.ate_full"),
            Entry.meal(150, false, 30, 25f,
                    "shop.meal_light", "shop.meal_light_desc", "shop.ate_light"),
            Entry.item(Item.Kind.ONIGIRI, 1, 180),
            Entry.item(Item.Kind.HAMBURGER, 1, FOOD_COURT_HAMBURGER_PRICE),
            Entry.item(Item.Kind.SWEETS, 1, 300),
            Entry.item(Item.Kind.DRINK, 1, 120)
    ));

    private ShopMenu() {
    }

    /** 指定ショップ種類の不変メニュー一覧を返す。 */
    public static List<Entry> entriesFor(Kind kind) {
        if (kind == Kind.FOOD_COURT) {
            return FOOD_COURT_ENTRIES;
        }
        return VENDING_ENTRIES;
    }

    /**
     * 持ち物リストを変更せずに、指定アイテムが全数入るかどうかを判定する。
     * 束ねられるアイテム（maxStack > 1）は既存スタックの空き容量＋空き枠数で厳密に計算する。
     */
    public static PurchaseStatus checkInventoryFit(List<Item> inventory, Item.Kind kind,
                                                   int count, int maxInventory) {
        if (kind == null || count <= 0) {
            return PurchaseStatus.INVENTORY_FULL;
        }
        if (kind.maxCarry > 0) {
            int carried = 0;
            for (int i = 0; i < inventory.size(); i++) {
                Item held = inventory.get(i);
                if (held.kind == kind) {
                    carried += held.count;
                }
            }
            if (carried + count > kind.maxCarry) {
                return PurchaseStatus.MAX_CARRY;
            }
        }
        int maxStack = Math.max(1, kind.maxStack);
        int remaining = count;
        if (maxStack > 1) {
            for (int i = 0; i < inventory.size() && remaining > 0; i++) {
                Item held = inventory.get(i);
                if (held.kind == kind && held.count < maxStack) {
                    remaining -= (maxStack - held.count);
                }
            }
        }
        if (remaining <= 0) {
            return PurchaseStatus.OK;
        }
        int slotsNeeded = (remaining + maxStack - 1) / maxStack;
        int freeSlots = Math.max(0, maxInventory - inventory.size());
        return slotsNeeded <= freeSlots ? PurchaseStatus.OK : PurchaseStatus.INVENTORY_FULL;
    }

    /** 購入可否を事前検証する（所持金 → 食事満タン判定／持ち物空き判定の順）。 */
    public static PurchaseStatus validatePurchase(Entry entry, FloorEvent event,
                                                  int playerGold, List<Item> inventory,
                                                  int maxInventory, int playerHp,
                                                  int playerMaxHp, float dopamine,
                                                  float maxDopamine) {
        if (entry == null) {
            return PurchaseStatus.INVENTORY_FULL;
        }
        int price = entry.effectivePrice(event);
        if (playerGold < price) {
            return PurchaseStatus.INSUFFICIENT_GOLD;
        }
        if (entry.isMealService()) {
            if (playerHp >= playerMaxHp && dopamine >= maxDopamine - 0.01f) {
                return PurchaseStatus.ALREADY_FULL;
            }
            return PurchaseStatus.OK;
        }
        return checkInventoryFit(inventory, entry.itemKind, entry.count, maxInventory);
    }
}
