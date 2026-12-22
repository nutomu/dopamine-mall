package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #261（L1/R1操作見直し：押して方向選択→A発動に統一）の単体テスト。
 */
public class QuickActionSelectorTest {

    @Test
    public void l1CategorizesItemsAndExcludesEquippedWeapon() {
        Item equippedBat = new Item(Item.Kind.BAT, 0, 0);
        Item sparePan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);

        List<Item> inv = new ArrayList<Item>();
        inv.add(equippedBat);
        inv.add(sparePan);
        inv.add(darts);
        inv.add(drink);

        List<Item> weapons = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_UP, inv, equippedBat);
        assertEquals(1, weapons.size());
        assertSame(sparePan, weapons.get(0));

        List<Item> ranged = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_RIGHT, inv, equippedBat);
        assertEquals(1, ranged.size());
        assertSame(darts, ranged.get(0));

        List<Item> gadgets = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_DOWN, inv, equippedBat);
        assertTrue(gadgets.isEmpty());

        List<Item> others = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_LEFT, inv, equippedBat);
        assertEquals(1, others.size());
        assertSame(drink, others.get(0));
    }

    @Test
    public void r1ItemDirectionSwitchesCategoryCyclesSameDirIgnoresDiagonalAndCancelsCleanly() {
        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(pan);
        inv.add(umbrella);
        inv.add(darts);

        QuickActionSelector sel = new QuickActionSelector();
        assertTrue(sel.openItem(inv, null));
        assertEquals(QuickActionSelector.Mode.R1_ITEM, sel.mode());
        assertEquals(QuickActionSelector.DIR_UP, sel.selectedSlot());
        assertSame(pan, sel.selectedItem(inv, null));

        // 斜め入力は無視される
        assertFalse(sel.onDirection(1, -1, inv, null));
        assertSame(pan, sel.selectedItem(inv, null));

        // 同じ方向（上）で武器内を巡回
        assertTrue(sel.onDirection(0, -1, inv, null));
        assertSame(umbrella, sel.selectedItem(inv, null));

        // 別方向（右）で遠距離へ切替
        assertTrue(sel.onDirection(1, 0, inv, null));
        assertEquals(QuickActionSelector.DIR_RIGHT, sel.selectedSlot());
        assertSame(darts, sel.selectedItem(inv, null));

        // B押下または離しで即キャンセル（履歴戻りは廃止、Issue #314）
        sel.cancel();
        assertFalse(sel.isOpen());
        assertEquals(QuickActionSelector.Mode.NONE, sel.mode());
    }

    @Test
    public void remembersLastUsedItemAndEnforcesPostActivationReleaseLock() {
        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(pan);
        inv.add(darts);
        inv.add(drink);

        QuickActionSelector sel = new QuickActionSelector();
        assertTrue(sel.openItem(inv, null));
        sel.onDirection(1, 0, inv, null); // 右：ダーツ
        sel.markActivatedItem(QuickActionSelector.DIR_RIGHT, Item.Kind.DARTS);

        // 発動直後は閉じて再入ロック中
        assertFalse(sel.isOpen());
        assertTrue(sel.isLockedUntilRelease());
        assertFalse(sel.openItem(inv, null));
        assertFalse(sel.openDp());

        // R1だけ離してもAが押されていればロック継続
        sel.updateReleaseLock(false, false, true);
        assertTrue(sel.isLockedUntilRelease());
        assertFalse(sel.openItem(inv, null));

        // 両方離すとロック解除され、前回使ったダーツが初期選択される
        sel.updateReleaseLock(false, false, false);
        assertFalse(sel.isLockedUntilRelease());
        assertTrue(sel.openItem(inv, null));
        assertEquals(QuickActionSelector.DIR_RIGHT, sel.selectedSlot());
        assertSame(darts, sel.selectedItem(inv, null));
    }

    @Test
    public void l1DpSelectorAndUsabilityRulesWorkAsAgreed() {
        QuickActionSelector sel = new QuickActionSelector();
        assertTrue(sel.openDp());
        assertEquals(QuickActionSelector.Mode.L1_DP, sel.mode());
        assertEquals(QuickActionSelector.DP_SLOT_HIT_AND_AWAY, sel.selectedSlot());

        // DP・対象条件チェック
        assertTrue(QuickActionSelector.isDpSlotUsable(
                QuickActionSelector.DP_SLOT_HIT_AND_AWAY, 10f, true, false));
        assertFalse(QuickActionSelector.isDpSlotUsable(
                QuickActionSelector.DP_SLOT_HIT_AND_AWAY, 9f, true, false));
        assertFalse(QuickActionSelector.isDpSlotUsable(
                QuickActionSelector.DP_SLOT_HIT_AND_AWAY, 50f, false, false));

        assertTrue(QuickActionSelector.isDpSlotUsable(
                QuickActionSelector.DP_SLOT_TACKLE, 12f, false, true));
        assertFalse(QuickActionSelector.isDpSlotUsable(
                QuickActionSelector.DP_SLOT_TACKLE, 11f, false, true));
        assertFalse(QuickActionSelector.isDpSlotUsable(
                QuickActionSelector.DP_SLOT_TACKLE, 50f, false, false));

        // 将来スロット（下・左）は常に使用不可
        assertFalse(QuickActionSelector.isDpSlotUsable(QuickActionSelector.DIR_DOWN, 100f, true, true));
        assertFalse(QuickActionSelector.isDpSlotUsable(QuickActionSelector.DIR_LEFT, 100f, true, true));

        // 武器は隣接対象ありのみ使用可、遠距離は常時使用可、研磨剤は装備武器あり＆最大強化未満のみ
        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        Item polish = new Item(Item.Kind.POLISHING_AGENT, 0, 0);
        Item maxBat = new Item(Item.Kind.BAT, 0, 0);
        maxBat.enhanceLevel = Item.MAX_ENHANCE;

        assertFalse(QuickActionSelector.isItemUsable(pan, null, false));
        assertTrue(QuickActionSelector.isItemUsable(pan, null, true));
        assertTrue(QuickActionSelector.isItemUsable(darts, null, false));
        assertFalse(QuickActionSelector.isItemUsable(polish, null, false));
        assertFalse(QuickActionSelector.isItemUsable(polish, maxBat, false));
        assertTrue(QuickActionSelector.isItemUsable(polish, pan, false));
        assertNull(sel.selectedItem(null, null));
    }

    @Test
    public void countKindInSlotSumsStackedItemCounts() {
        Item dartsStack1 = new Item(Item.Kind.DARTS, 0, 0, 5);
        Item dartsStack2 = new Item(Item.Kind.DARTS, 0, 0, 3);
        Item singleDrink = new Item(Item.Kind.DRINK, 0, 0);
        Item drinkStack = new Item(Item.Kind.DRINK, 0, 0, 2);

        List<Item> inv = new ArrayList<Item>();
        inv.add(dartsStack1);
        inv.add(dartsStack2);
        inv.add(singleDrink);
        inv.add(drinkStack);

        assertEquals(8, QuickActionSelector.countKindInSlot(
                QuickActionSelector.DIR_RIGHT, Item.Kind.DARTS, inv, null));
        assertEquals(3, QuickActionSelector.countKindInSlot(
                QuickActionSelector.DIR_LEFT, Item.Kind.DRINK, inv, null));
        assertEquals(0, QuickActionSelector.countKindInSlot(
                QuickActionSelector.DIR_RIGHT, Item.Kind.DRINK, inv, null));
    }

    @Test
    public void detailPanelMetaAndEffectReuseInventoryEffectLine() {
        Localization.setLanguage(Localization.Language.JAPANESE);

        Item darts = new Item(Item.Kind.DARTS, 0, 0, 5);
        String dartsMeta = MallOverlayRenderer.formatQuickActionItemMeta(darts, 5, true);
        String dartsEffect = MallOverlayRenderer.formatInventoryEffectLine(darts);
        assertTrue("残数5が含まれること: " + dartsMeta, dartsMeta.contains("残数 5"));
        assertTrue("使用可が含まれること: " + dartsMeta, dartsMeta.contains("使用可"));
        assertTrue("射程が表示されること: " + dartsEffect, dartsEffect.contains("射程"));

        Item drink = new Item(Item.Kind.DRINK, 0, 0, 2);
        String drinkMeta = MallOverlayRenderer.formatQuickActionItemMeta(drink, 2, true);
        String drinkEffect = MallOverlayRenderer.formatInventoryEffectLine(drink);
        assertTrue("残数2が含まれること: " + drinkMeta, drinkMeta.contains("残数 2"));
        assertTrue("回復量が表示されること: " + drinkEffect, drinkEffect.contains("回復"));

        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        String panMeta = MallOverlayRenderer.formatQuickActionItemMeta(pan, 1, false);
        String panEffect = MallOverlayRenderer.formatInventoryEffectLine(pan);
        assertTrue("使用不可が含まれること: " + panMeta, panMeta.contains("使用不可"));
        assertTrue("攻撃力が重複しないこと: " + panMeta, !panMeta.contains("攻撃+") && !panMeta.contains("攻撃 +"));
        assertTrue("攻撃力が効果行に表示されること: " + panEffect, panEffect.contains("攻撃"));
        assertTrue("R値が含まれること: " + dartsMeta, dartsMeta.contains("R" + darts.kind.rarity));
        assertTrue("R値が含まれること: " + drinkMeta, drinkMeta.contains("R" + drink.kind.rarity));
        assertTrue("R値が含まれること: " + panMeta, panMeta.contains("R" + pan.kind.rarity));
    }

    @Test
    public void quickActionGlassLayoutFitsInsidePanelWithoutOverlap() {
        float panelX = 250f;
        float panelY = 200f;
        float[] xs = new float[QuickActionSelector.SLOT_COUNT];
        float[] ys = new float[QuickActionSelector.SLOT_COUNT];
        MallOverlayRenderer.computeQuickActionSlotRects(panelX, panelY, xs, ys);

        float dividerX = panelX + MallOverlayRenderer.QUICK_DIVIDER_OFFSET_X;
        for (int i = 0; i < QuickActionSelector.SLOT_COUNT; i++) {
            float x0 = xs[i];
            float y0 = ys[i];
            float x1 = x0 + MallOverlayRenderer.QUICK_SLOT_W;
            float y1 = y0 + MallOverlayRenderer.QUICK_SLOT_H;
            assertTrue("左端がパネル内: slot " + i, x0 >= panelX + 16f);
            assertTrue("右端が区切り線より左: slot " + i, x1 <= dividerX - 16f);
            assertTrue("下端がパネル内: slot " + i, y0 >= panelY + 16f);
            assertTrue("上端がヘッダより下: slot " + i, y1 <= panelY + MallOverlayRenderer.QUICK_PANEL_H - 56f);
            for (int j = i + 1; j < QuickActionSelector.SLOT_COUNT; j++) {
                boolean separated = (x1 <= xs[j]) || (xs[j] + MallOverlayRenderer.QUICK_SLOT_W <= x0)
                        || (y1 <= ys[j]) || (ys[j] + MallOverlayRenderer.QUICK_SLOT_H <= y0);
                assertTrue("スロット同士が重ならないこと: " + i + " vs " + j, separated);
            }
        }
    }

    @Test
    public void quickActionSlotSubLabelShowsRepresentativeItemAndDpCost() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        pan.enhanceLevel = 2;
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(pan);
        inv.add(umbrella);
        inv.add(darts);

        QuickActionSelector sel = new QuickActionSelector();
        assertTrue(sel.openItem(inv, null));
        // 選択中の武器スロットは現在選択中アイテム（強化値含む）、非選択の遠距離スロットは先頭アイテム、空スロットは空文字
        assertEquals(pan.kind.label() + "+2",
                MallOverlayRenderer.formatQuickActionSlotSubLabel(sel, QuickActionSelector.DIR_UP, inv, null));
        assertEquals(darts.kind.label(),
                MallOverlayRenderer.formatQuickActionSlotSubLabel(sel, QuickActionSelector.DIR_RIGHT, inv, null));
        assertEquals("",
                MallOverlayRenderer.formatQuickActionSlotSubLabel(sel, QuickActionSelector.DIR_DOWN, inv, null));

        // 武器スロット内で巡回すると選択中スロットの代表表示も追従する
        assertTrue(sel.onDirection(0, -1, inv, null));
        assertEquals(umbrella.kind.label(),
                MallOverlayRenderer.formatQuickActionSlotSubLabel(sel, QuickActionSelector.DIR_UP, inv, null));

        // DPスキルモードではDP消費を表示し、空きスロットは空文字
        sel.cancel();
        assertTrue(sel.openDp());
        assertEquals("DP 10%",
                MallOverlayRenderer.formatQuickActionSlotSubLabel(sel, QuickActionSelector.DP_SLOT_HIT_AND_AWAY, inv, null));
        assertEquals("DP 12%",
                MallOverlayRenderer.formatQuickActionSlotSubLabel(sel, QuickActionSelector.DP_SLOT_TACKLE, inv, null));
        assertEquals("",
                MallOverlayRenderer.formatQuickActionSlotSubLabel(sel, QuickActionSelector.DIR_DOWN, inv, null));
    }
}
