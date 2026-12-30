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
        screen.inventoryDisplayOrder.clear();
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
    public void equippingAndSwappingWeaponKeepsInventoryOpenAndFollowsEquippedItem() {
        MallScreen screen = createScreenWithOpenInventory();
        Item w1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item w2 = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        screen.equippedWeapon = w1;
        screen.inventory.add(w2);
        screen.inventory.add(drink);
        // 常時自動並べ替え: [w1(装備中), w2(武器), drink(消耗品)]
        screen.selectedItem = 1;
        int turnBefore = screen.turn;

        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();

        List<Item> after = screen.inventoryMenuItems();
        assertTrue("装備後も持ち物リストが開いたままであること", screen.showInventory);
        assertSame("新しい武器が装備されること", w2, screen.equippedWeapon);
        assertSame("自動並べ替えで新装備武器が先頭に来ること", w2, after.get(0));
        assertSame("外れた旧武器が未装備武器位置へ移動すること", w1, after.get(1));
        assertSame("消耗品が末尾に保たれること", drink, after.get(2));
        assertEquals("カーソルが新しく装備した武器（index 0）へ追従すること", 0, screen.selectedItem);
        assertSame("カーソルが操作した武器を指していること", w2, after.get(screen.selectedItem));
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
    public void firstEquipFromUnequippedAutoSortsAndFollowsEquippedItemCursor() {
        MallScreen screen = createScreenWithOpenInventory();
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        screen.inventory.add(drink);
        screen.inventory.add(weapon);
        // 常時自動並べ替え: 武器→消耗品 なので [weapon, drink]
        List<Item> before = screen.inventoryMenuItems();
        assertSame("開いた時点で武器が消耗品より前に並んでいること", weapon, before.get(0));
        assertSame(drink, before.get(1));
        screen.selectedItem = 0;

        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();

        List<Item> after = screen.inventoryMenuItems();
        assertTrue("初回装備後も持ち物リストが開いたままであること", screen.showInventory);
        assertSame("武器が装備されること", weapon, screen.equippedWeapon);
        assertEquals("カーソルが装備した武器（index 0）を追従すること", 0, screen.selectedItem);
        assertSame("カーソルが操作した武器を指していること", weapon, after.get(screen.selectedItem));
        assertSame("消耗品は2番目に並ぶこと", drink, after.get(1));

        // そのまま再選択してもドリンクを誤爆せず武器が外れること
        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();
        assertNull("再選択で武器が外れること", screen.equippedWeapon);
        assertTrue("ドリンクが誤使用されていないこと", screen.inventory.contains(drink));
    }

    @Test
    public void firstArmorEquipWhileWeaponEquippedAutoSortsToSlot1AndFollowsCursor() {
        MallScreen screen = createScreenWithOpenInventory();
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item unequippedWeapon = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        Item armor = new Item(Item.Kind.APRON, 0, 0);
        screen.equippedWeapon = weapon;
        screen.inventory.add(drink);
        screen.inventory.add(armor);
        screen.inventory.add(unequippedWeapon);
        // 常時自動並べ替え: [[E]weapon, unequippedWeapon(武器), armor(防具), drink(消耗品)]
        List<Item> before = screen.inventoryMenuItems();
        assertSame(armor, before.get(2));
        screen.selectedItem = 2;

        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();

        List<Item> after = screen.inventoryMenuItems();
        assertSame("防具が装備されること", armor, screen.equippedArmor);
        assertSame("装備中武器が index 0", weapon, after.get(0));
        assertSame("装備中防具が自動並べ替えで index 1 へ移動すること", armor, after.get(1));
        assertEquals("カーソルが移動先の防具（index 1）へ追従すること", 1, screen.selectedItem);
        assertSame("カーソルが操作した防具を指していること", armor, after.get(screen.selectedItem));
    }

    @Test
    public void unequippingWeaponWhileArmorEquippedAutoSortsAndFollowsUnequippedWeapon() {
        MallScreen screen = createScreenWithOpenInventory();
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item armor = new Item(Item.Kind.APRON, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        screen.equippedWeapon = weapon;
        screen.equippedArmor = armor;
        screen.inventory.add(drink);
        // display = [[E]weapon, [E]armor, drink]
        screen.selectedItem = 0;

        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();

        List<Item> after = screen.inventoryMenuItems();
        assertTrue("解除後も持ち物リストが開いたままであること", screen.showInventory);
        assertNull("武器が外れること", screen.equippedWeapon);
        assertSame("防具は装備されたままであること", armor, screen.equippedArmor);
        assertSame("装備中防具が先頭（index 0）へ移動すること", armor, after.get(0));
        assertSame("外した武器が未装備武器位置（index 1）へ移動すること", weapon, after.get(1));
        assertEquals("カーソルが外した武器（index 1）へ追従すること", 1, screen.selectedItem);
        assertSame("カーソルが防具ではなく外した武器を指していること", weapon, after.get(screen.selectedItem));

        // そのまま再選択しても防具が外れず武器が再装備され、カーソルが index 0 へ追従すること
        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();
        assertSame("武器が再装備されること", weapon, screen.equippedWeapon);
        assertSame("防具が誤って外れていないこと", armor, screen.equippedArmor);
        assertEquals("再装備後は先頭（index 0）へ追従すること", 0, screen.selectedItem);
    }

    @Test
    public void inventoryIsAlwaysAutoSortedWithoutManualSortAction() {
        MallScreen screen = createScreenWithOpenInventory();
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        Item dart = new Item(Item.Kind.MEDAL, 0, 0);
        Item umbrellaWeak = new Item(Item.Kind.UMBRELLA, 0, 0);
        umbrellaWeak.enhanceLevel = -2;
        Item umbrellaStrong = new Item(Item.Kind.UMBRELLA, 0, 0);
        umbrellaStrong.enhanceLevel = 4;
        Item equippedArmor = new Item(Item.Kind.APRON, 0, 0);
        Item equippedWeapon = new Item(Item.Kind.FRYING_PAN, 0, 0);

        screen.inventory.add(drink);
        screen.inventory.add(umbrellaWeak);
        screen.inventory.add(dart);
        screen.inventory.add(umbrellaStrong);
        screen.inventory.add(equippedArmor);
        screen.inventory.add(equippedWeapon);

        // 開いた時点で既にカテゴリ・名前・強化値降順で自動並べ替えされていること
        List<Item> initial = screen.inventoryMenuItems();
        assertEquals(6, initial.size());
        int weaponIdx = initial.indexOf(equippedWeapon);
        assertTrue(weaponIdx >= 0);
        assertTrue(screen.activateInventoryMenuItem(weaponIdx));
        int armorIdx = screen.inventoryMenuItems().indexOf(equippedArmor);
        assertTrue(armorIdx >= 0);
        assertTrue(screen.activateInventoryMenuItem(armorIdx));

        List<Item> sorted = screen.inventoryMenuItems();
        assertSame("1番目は装備中武器", equippedWeapon, sorted.get(0));
        assertSame("2番目は装備中防具", equippedArmor, sorted.get(1));
        assertSame("3番目は未装備武器（強化値高い順）", umbrellaStrong, sorted.get(2));
        assertSame("4番目は同名武器（強化値低い方）", umbrellaWeak, sorted.get(3));
        assertSame("5番目は投擲", dart, sorted.get(4));
        assertSame("6番目は消耗品", drink, sorted.get(5));
    }

    @Test
    public void identicalSortKeysPreserveStableOrderAcrossEquipAndResync() {
        MallScreen screen = createScreenWithOpenInventory();
        Item u1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item u2 = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item u3 = new Item(Item.Kind.UMBRELLA, 0, 0);
        screen.inventory.add(u3);
        screen.inventory.add(u1);
        screen.inventory.add(u2);

        List<Item> first = screen.inventoryMenuItems();
        assertSame("内部連番の安定タイブレークで u1 が先頭", u1, first.get(0));
        assertSame("2番目は u2", u2, first.get(1));
        assertSame("3番目は u3", u3, first.get(2));

        // u2 を装備→解除しても元の安定順序（u1, u2, u3）が崩れないこと
        screen.selectedItem = 1;
        assertTrue(screen.activateInventoryMenuItem(1));
        assertSame(u2, screen.equippedWeapon);
        assertEquals(0, screen.selectedItem);
        assertTrue(screen.activateInventoryMenuItem(0));
        assertNull(screen.equippedWeapon);

        List<Item> after = screen.inventoryMenuItems();
        assertSame(u1, after.get(0));
        assertSame(u2, after.get(1));
        assertSame(u3, after.get(2));
        assertEquals("解除後も u2（index 1）へカーソルが追従すること", 1, screen.selectedItem);
    }

    @Test
    public void removingSelectedItemAtTailClampsCursorToPreviousSlot() {
        MallScreen screen = createScreenWithOpenInventory();
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        screen.inventory.add(weapon);
        screen.inventory.add(drink);
        // [weapon, drink] の末尾（index 1）を選択中に drink を消費
        screen.selectedItem = 1;
        screen.playerHp = 10;

        assertTrue(screen.activateInventoryMenuItem(screen.selectedItem));
        screen.clampSelectedItem();

        assertEquals("末尾のアイテム消滅後は1つ前（index 0）へフォールバックすること",
                0, screen.selectedItem);
        assertSame(weapon, screen.inventoryMenuItems().get(screen.selectedItem));
    }

    @Test
    public void inventoryYAndHKeysDoNotTriggerSortAction() {
        MallScreen screen = createScreenWithOpenInventory();
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        screen.inventory.add(drink);
        screen.inventory.add(weapon);
        screen.selectedItem = 1;
        int turnBefore = screen.turn;

        assertTrue(screen.keyDown(com.badlogic.gdx.Input.Keys.BUTTON_Y));
        assertTrue(screen.keyDown(com.badlogic.gdx.Input.Keys.H));
        assertTrue("Y/H を押しても持ち物画面は開いたままであること", screen.showInventory);
        assertFalse("強さの内訳画面へ誤遷移しないこと", screen.showInventoryStatus);
        assertEquals("カーソル位置が変わらないこと", 1, screen.selectedItem);
        assertEquals("ターンを消費しないこと", turnBefore, screen.turn);
    }

    @Test
    public void inventoryFooterHintOmitsSortActionInBothLanguages() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String ja = Localization.t("inv.sort_hint");
            assertFalse("日本語フッターに [Y] 表記を含めないこと: " + ja, ja.contains("[Y]"));
            assertFalse("日本語フッターに並べ替え表記を含めないこと: " + ja, ja.contains("並べ替え"));
            assertTrue("使う案内が残ること: " + ja, ja.contains("[A]"));
            assertTrue("閉じる案内が残ること: " + ja, ja.contains("[B]/[X]"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            String en = Localization.t("inv.sort_hint");
            assertFalse("英語フッターに [Y] 表記を含めないこと: " + en, en.contains("[Y]"));
            assertFalse("英語フッターに Sort 表記を含めないこと: " + en, en.contains("Sort"));
            assertTrue("Use guidance remains: " + en, en.contains("[A]"));
            assertTrue("Close guidance remains: " + en, en.contains("[B]/[X]"));
        } finally {
            Localization.setLanguage(prev);
        }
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

    @Test
    public void inventoryDetailEffectsHideOriginAndExpectedValueAndFormatSlayer() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item sword = new Item(Item.Kind.FRYING_PAN, 0, 0);
        sword.enhanceLevel = 1;
        sword.effects.clear();
        sword.effects.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));
        sword.comboEffect = ComboEffect.fromCustomization(sword, new Item(Item.Kind.DRINK, 0, 0));
        sword.comboBonusPercent = 10;

        String baseLine = MallOverlayRenderer.formatInventoryBaseStatsLine(sword);
        assertTrue("基本情報行にカテゴリと攻撃値が含まれること: " + baseLine,
                baseLine.contains("［") && baseLine.contains("攻撃 +"));

        List<String> lines = MallOverlayRenderer.formatInventoryDetailEffectLines(sword);
        assertEquals("特効＋組み合わせ効果の2行になること: " + lines, 2, lines.size());
        assertEquals("敵種特効：客系に1.5倍", lines.get(0));
        assertFalse("出自（合成効果/付与効果）を出さないこと: " + lines,
                lines.toString().contains("合成効果") || lines.toString().contains("付与効果"));
        assertFalse("期待値を出さないこと: " + lines, lines.toString().contains("期待"));
        assertFalse("詳細サブセクションでは角括弧で囲まないこと: " + lines.get(1),
                lines.get(1).startsWith("["));

        // 他画面共用の formatInventoryEffectLine は従来どおり [combo] を維持すること
        String shared = MallOverlayRenderer.formatInventoryEffectLine(sword);
        assertTrue("共用1行サマリは壊さないこと: " + shared, shared.contains("["));

        // 消耗品では効果サブセクション行を返さない
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        assertTrue(MallOverlayRenderer.formatInventoryDetailEffectLines(drink).isEmpty());
        assertTrue(MallOverlayRenderer.formatInventoryBaseStatsLine(drink).contains("回復"));
    }

    @Test
    public void inventoryDetailFormatsAllFollowUpTiersWithoutExpectedValue() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Item sword = new Item(Item.Kind.FRYING_PAN, 0, 0);
            sword.effects.clear();

            ComboEffect.EffectTier[] tiers = {
                    ComboEffect.EffectTier.UME,
                    ComboEffect.EffectTier.TAKE,
                    ComboEffect.EffectTier.MATSU,
                    ComboEffect.EffectTier.TOKUJOU,
                    ComboEffect.EffectTier.UN,
                    ComboEffect.EffectTier.RAN
            };
            String[] expectedJa = {
                    "連続攻撃（梅）：2回10%",
                    "連続攻撃（竹）：2回20%",
                    "連続攻撃（松）：2回10%・3回10%",
                    "連続攻撃（特上）：2回20%・3回10%",
                    "連続攻撃（運）：4回4%・5回1%",
                    "連続攻撃（乱）：2回4%・3回3%・4回2%・5回1%"
            };
            String[] expectedEn = {
                    "Multi-Strike (Ume): 2x 10%",
                    "Multi-Strike (Take): 2x 20%",
                    "Multi-Strike (Matsu): 2x 10%, 3x 10%",
                    "Multi-Strike (Supreme): 2x 20%, 3x 10%",
                    "Multi-Strike (Luck): 4x 4%, 5x 1%",
                    "Multi-Strike (Chaos): 2x 4%, 3x 3%, 4x 2%, 5x 1%"
            };

            Localization.setLanguage(Localization.Language.JAPANESE);
            for (int i = 0; i < tiers.length; i++) {
                sword.comboEffect = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 50, tiers[i]);
                List<String> lines = MallOverlayRenderer.formatInventoryDetailEffectLines(sword);
                assertEquals(1, lines.size());
                assertEquals(expectedJa[i], lines.get(0));
                assertFalse("期待値を出さないこと: " + lines.get(0), lines.get(0).contains("期待"));
                assertFalse("出自を出さないこと: " + lines.get(0),
                        lines.get(0).contains("合成") || lines.get(0).contains("付与"));
                assertTrue("説明文にも確率内訳が含まれること: " + sword.comboEffect.description(),
                        sword.comboEffect.description().contains(ComboEffect.followUpOddsSummary(tiers[i])));
            }

            // 旧セーブ互換（tier == null）でも R に応じた段階表記が出ること
            sword.comboEffect = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 50);
            assertEquals("連続攻撃（竹）：2回20%",
                    MallOverlayRenderer.formatInventoryDetailEffectLines(sword).get(0));

            // 共用1行サマリは引き続き [連続攻撃（竹）] 形式を維持すること
            sword.comboEffect = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 50, ComboEffect.EffectTier.TAKE);
            assertTrue(MallOverlayRenderer.formatInventoryEffectLine(sword).contains("[連続攻撃（竹）]"));

            // 防具の松竹梅効果も持ち物詳細に反映されること
            Item armor = new Item(Item.Kind.APRON, 0, 0);
            armor.effects.clear();
            armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 80, ComboEffect.EffectTier.MATSU);
            List<String> armorLines = MallOverlayRenderer.formatInventoryDetailEffectLines(armor);
            assertEquals(1, armorLines.size());
            assertEquals("鉄壁（松）(30%)", armorLines.get(0));

            Localization.setLanguage(Localization.Language.ENGLISH);
            for (int i = 0; i < tiers.length; i++) {
                sword.comboEffect = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 50, tiers[i]);
                List<String> lines = MallOverlayRenderer.formatInventoryDetailEffectLines(sword);
                assertEquals(1, lines.size());
                assertEquals(expectedEn[i], lines.get(0));
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
