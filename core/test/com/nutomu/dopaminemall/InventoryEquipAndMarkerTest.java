package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #482（装備後もアイテムリスト維持・再選択で外す・満杯時ガード・gameOver強制クローズ・カーソル安定）
 * および Issue #483（装備中マーカー [E] 行頭プレフィックス＋未装備行同幅空白の3画面統一）の単体テスト。
 */
public class InventoryEquipAndMarkerTest {

    @After
    public void restoreLanguage() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    private MallScreen createScreenWithOpenInventory() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floor = FloorGenerator.generate(1, 48201L);
        screen.enemies.clear();
        screen.inventory.clear();
        screen.equippedWeapon = null;
        screen.equippedArmor = null;
        screen.showInventory = true;
        screen.selectedItem = 0;
        screen.turn = 10;
        return screen;
    }

    @Test
    public void equippedTagIsBracketEInBothLanguagesAndAlignedAtRowStart() {
        Item sword = new Item(Item.Kind.UMBRELLA, 0, 0);
        sword.enhanceLevel = 3;
        Item armor = new Item(Item.Kind.APRON, 0, 0);

        for (Localization.Language lang : Localization.Language.values()) {
            Localization.setLanguage(lang);
            assertEquals("[E]", Localization.t("npc.tag_equipped"));

            String eqInv = MallOverlayRenderer.formatInventoryRowLabel(sword, true);
            String unInv = MallOverlayRenderer.formatInventoryRowLabel(armor, false);
            assertTrue("持ち物装備中行は [E] プレフィックスで始まること", eqInv.startsWith("[E] "));
            assertTrue("持ち物未装備行は同幅空白で始まること",
                    unInv.startsWith(MallOverlayRenderer.UNEQUIPPED_PREFIX_SPACER));
            assertEquals("持ち物行の名前の左端が揃うこと",
                    eqInv.indexOf(sword.kind.label()), unInv.indexOf(armor.kind.label()));
            assertFalse("旧「装備中」表記を含まないこと", eqInv.contains("装備中"));

            String eqNpc = MallOverlayRenderer.formatNpcRowLabel(sword, true, Localization.t("npc.tag_max"));
            String unNpc = MallOverlayRenderer.formatNpcRowLabel(armor, false, "");
            assertTrue("NPC画面装備中行も [E] プレフィックスで始まること", eqNpc.startsWith("[E] "));
            assertTrue("NPC画面未装備行も同幅空白で始まること",
                    unNpc.startsWith(MallOverlayRenderer.UNEQUIPPED_PREFIX_SPACER));
            assertEquals("NPC画面でも名前の左端が揃うこと",
                    eqNpc.indexOf(sword.kind.label()), unNpc.indexOf(armor.kind.label()));
        }
    }

    @Test
    public void unifiedMenuItemsIncludeEquippedWithoutMutatingInventory() {
        MallScreen screen = createScreenWithOpenInventory();
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item armor = new Item(Item.Kind.APRON, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        screen.equippedWeapon = weapon;
        screen.equippedArmor = armor;
        screen.inventory.add(drink);

        List<Item> display = screen.inventoryMenuItems();
        assertEquals(3, display.size());
        assertSame(weapon, display.get(0));
        assertSame(armor, display.get(1));
        assertSame(drink, display.get(2));
        assertEquals("inventory 本体は増えないこと", 1, screen.inventory.size());
    }

    @Test
    public void equippingAndSwappingWeaponKeepsInventoryOpenAndCursorStable() {
        MallScreen screen = createScreenWithOpenInventory();
        Item w1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item w2 = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        screen.equippedWeapon = w1;
        screen.inventory.add(w2);
        screen.inventory.add(drink);
        // display = [w1 (equipped), w2, drink]
        screen.selectedItem = 1;
        int turnBefore = screen.turn;

        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();

        assertTrue("装備後も持ち物リストが開いたままであること", screen.showInventory);
        assertSame("新しい武器が装備されること", w2, screen.equippedWeapon);
        assertSame("外れた旧武器が元のスロット位置へ戻ること", w1, screen.inventory.get(0));
        assertSame("他アイテムの位置がずれないこと", drink, screen.inventory.get(1));
        assertEquals("カーソル位置が飛ばないこと", 1, screen.selectedItem);
        assertEquals("1ターン消費すること", turnBefore + 1, screen.turn);
    }

    @Test
    public void reselectingEquippedItemUnequipsAndKeepsInventoryOpen() {
        MallScreen screen = createScreenWithOpenInventory();
        Item w1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        screen.equippedWeapon = w1;
        screen.selectedItem = 0;
        int turnBefore = screen.turn;

        assertTrue(screen.activateInventoryMenuItem(0));
        screen.clampSelectedItem();

        assertTrue("装備を外した後も持ち物リストが開いたままであること", screen.showInventory);
        assertNull("武器装備が解除されること", screen.equippedWeapon);
        assertEquals(1, screen.inventory.size());
        assertSame("外した武器が持ち物先頭へ戻ること", w1, screen.inventory.get(0));
        assertEquals(0, screen.selectedItem);
        assertEquals("1ターン消費すること", turnBefore + 1, screen.turn);
    }

    @Test
    public void unequipWhenInventoryFullFailsWithoutConsumingTurn() {
        MallScreen screen = createScreenWithOpenInventory();
        Item w1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        screen.equippedWeapon = w1;
        for (int i = 0; i < MallScreen.MAX_INVENTORY; i++) {
            screen.inventory.add(new Item(Item.Kind.DRINK, 0, 0));
        }
        int turnBefore = screen.turn;

        assertFalse("満杯時は装備を外せないこと", screen.activateInventoryMenuItem(0));

        assertTrue("持ち物リストは開いたままであること", screen.showInventory);
        assertSame("装備が外れていないこと", w1, screen.equippedWeapon);
        assertEquals("持ち物数が増えていないこと", MallScreen.MAX_INVENTORY, screen.inventory.size());
        assertEquals("ターンを消費しないこと", turnBefore, screen.turn);
    }

    @Test
    public void gameOverDuringEquipClosesInventory() {
        MallScreen screen = createScreenWithOpenInventory();
        Item w1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        screen.inventory.add(w1);
        screen.playerX = 5;
        screen.playerY = 5;
        screen.playerHp = 1;
        // 隣接する高攻撃力の敵を配置し、装備直後の enemyTurn() でゲームオーバーにする
        Enemy killer = new Enemy(Enemy.Kind.GUARD_YOUNG, 6, 5, 50, 999, 0);
        screen.enemies.add(killer);

        assertTrue(screen.activateInventoryMenuItem(0));
        assertTrue("敵の攻撃でゲームオーバーになること", screen.gameOver);
        assertFalse("gameOver 時は持ち物リストが強制クローズされること", screen.showInventory);
    }

    @Test
    public void usingConsumableStillClosesInventory() {
        MallScreen screen = createScreenWithOpenInventory();
        screen.playerHp = 10;
        screen.inventory.add(new Item(Item.Kind.DRINK, 0, 0));

        assertTrue(screen.activateInventoryMenuItem(0));
        assertFalse("消耗品使用後は従来どおり持ち物リストが閉じること", screen.showInventory);
    }

    @Test
    public void maxUnifiedInventoryHeightFitsWithinViewport() {
        int maxUnified = MallScreen.MAX_INVENTORY + 2; // 24 + 武器 + 防具 = 26
        int rows = MallOverlayRenderer.inventoryItemRows(maxUnified);
        float panelH = MallOverlayRenderer.inventoryPanelHeight(rows, 34f);
        assertTrue("装備2枠＋持ち物24枠でも画面高さ720px以内に収まること: " + panelH,
                panelH + 58f <= MallScreen.VIEW_H);
    }
}
