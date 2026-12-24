package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Issue #261 / #314 / #330（L1集約クイックアクション：方向キー=アイテム、X/Y=DPスキル巡回）の単体テスト。
 */
public class QuickActionSelectorTest {

    @Test
    public void categorizesItemsWithConsumableDownGadgetLeftAndExcludesArmorAndEquippedWeapon() {
        Item equippedBat = new Item(Item.Kind.BAT, 0, 0);
        Item sparePan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item stunGun = new Item(Item.Kind.STUN_GUN, 0, 0);
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        Item buzzer = new Item(Item.Kind.BUZZER, 0, 0);
        Item sparkler = new Item(Item.Kind.SPARKLER, 0, 0);
        Item firecracker = new Item(Item.Kind.FIRECRACKER, 0, 0);
        Item caffeine = new Item(Item.Kind.CAFFEINE, 0, 0);
        Item armor = new Item(Item.Kind.APRON, 0, 0);

        List<Item> inv = new ArrayList<Item>();
        inv.add(equippedBat);
        inv.add(sparePan);
        inv.add(stunGun);
        inv.add(darts);
        inv.add(drink);
        inv.add(buzzer);
        inv.add(sparkler);
        inv.add(firecracker);
        inv.add(caffeine);
        inv.add(armor);

        List<Item> weapons = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_UP, inv, equippedBat);
        assertEquals(2, weapons.size());
        assertSame(sparePan, weapons.get(0));
        assertSame(stunGun, weapons.get(1));

        List<Item> ranged = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_RIGHT, inv, equippedBat);
        assertEquals(1, ranged.size());
        assertSame(darts, ranged.get(0));

        List<Item> consumables = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_DOWN, inv, equippedBat);
        assertEquals(1, consumables.size());
        assertSame(drink, consumables.get(0));

        List<Item> gadgets = QuickActionSelector.itemsForSlot(
                QuickActionSelector.DIR_LEFT, inv, equippedBat);
        assertEquals(4, gadgets.size());
        assertSame(buzzer, gadgets.get(0));
        assertSame(sparkler, gadgets.get(1));
        assertSame(firecracker, gadgets.get(2));
        assertSame(caffeine, gadgets.get(3));

        // 防具はクイックアクション対象外
        assertFalse(QuickActionSelector.isItemUsable(armor, equippedBat, true));
    }

    @Test
    public void opensUnselectedAndSwitchesBetweenItemAndDpSkillByInput() {
        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(pan);
        inv.add(umbrella);
        inv.add(darts);

        QuickActionSelector sel = new QuickActionSelector();
        assertTrue(sel.open());
        assertEquals(QuickActionSelector.Mode.UNSELECTED, sel.mode());
        assertEquals(-1, sel.selectedSlot());
        assertEquals(-1, sel.selectedDpSkill());
        assertNull(sel.selectedItem(inv, null));

        // 斜め入力は無視される
        assertFalse(sel.onDirection(1, -1, inv, null));
        assertEquals(QuickActionSelector.Mode.UNSELECTED, sel.mode());

        // 上方向でアイテムモード（武器）へ遷移
        assertTrue(sel.onDirection(0, -1, inv, null));
        assertEquals(QuickActionSelector.Mode.ITEM, sel.mode());
        assertEquals(QuickActionSelector.DIR_UP, sel.selectedSlot());
        assertSame(pan, sel.selectedItem(inv, null));

        // 同方向（上）で武器内を巡回
        assertTrue(sel.onDirection(0, -1, inv, null));
        assertSame(umbrella, sel.selectedItem(inv, null));

        // 別方向（右）で遠距離へ切替
        assertTrue(sel.onDirection(1, 0, inv, null));
        assertEquals(QuickActionSelector.DIR_RIGHT, sel.selectedSlot());
        assertSame(darts, sel.selectedItem(inv, null));

        // アイテム選択中に X (+1) で DPスキル側へ遷移
        assertTrue(sel.onCycleDpSkill(1));
        assertEquals(QuickActionSelector.Mode.DP_SKILL, sel.mode());
        assertEquals(QuickActionSelector.DP_SKILL_HIT_AND_AWAY, sel.selectedDpSkill());
        assertNull(sel.selectedItem(inv, null));

        // X (+1) で次の DPスキル（体当たり）へ巡回
        assertTrue(sel.onCycleDpSkill(1));
        assertEquals(QuickActionSelector.DP_SKILL_TACKLE, sel.selectedDpSkill());

        // Y (-1) で前の DPスキル（ヒットアンドアウェイ）へ戻る
        assertTrue(sel.onCycleDpSkill(-1));
        assertEquals(QuickActionSelector.DP_SKILL_HIT_AND_AWAY, sel.selectedDpSkill());

        // DPスキル選択中に方向キーでアイテム側へ戻る
        assertTrue(sel.onDirection(0, 1, inv, null));
        assertEquals(QuickActionSelector.Mode.ITEM, sel.mode());
        assertEquals(QuickActionSelector.DIR_DOWN, sel.selectedSlot());
        assertEquals(-1, sel.selectedDpSkill());

        // L1離しキャンセル
        sel.cancel();
        assertFalse(sel.isOpen());
        assertEquals(QuickActionSelector.Mode.NONE, sel.mode());
    }

    @Test
    public void neverRemembersPreviousModeAndEnforcesPostActivationReleaseLock() {
        Item darts = new Item(Item.Kind.DARTS, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(darts);

        QuickActionSelector sel = new QuickActionSelector();
        assertTrue(sel.open());
        assertTrue(sel.onCycleDpSkill(-1)); // 負方向なら末尾の体当たりから
        assertEquals(QuickActionSelector.DP_SKILL_TACKLE, sel.selectedDpSkill());

        sel.markActivated();
        assertFalse(sel.isOpen());
        assertTrue(sel.isLockedUntilRelease());
        assertFalse(sel.open());

        // L1だけ離してもAが押されていればロック継続
        sel.updateReleaseLock(false, true);
        assertTrue(sel.isLockedUntilRelease());
        assertFalse(sel.open());

        // 両方離すとロック解除され、次回開くときは必ず未選択から開始
        sel.updateReleaseLock(false, false);
        assertFalse(sel.isLockedUntilRelease());
        assertTrue(sel.open());
        assertEquals(QuickActionSelector.Mode.UNSELECTED, sel.mode());
        assertEquals(-1, sel.selectedSlot());
        assertEquals(-1, sel.selectedDpSkill());
    }

    @Test
    public void dpSkillAndItemUsabilityRulesWorkAsAgreed() {
        assertTrue(QuickActionSelector.isDpSkillUsable(
                QuickActionSelector.DP_SKILL_HIT_AND_AWAY, 10f, true, false));
        assertFalse(QuickActionSelector.isDpSkillUsable(
                QuickActionSelector.DP_SKILL_HIT_AND_AWAY, 9f, true, false));
        assertFalse(QuickActionSelector.isDpSkillUsable(
                QuickActionSelector.DP_SKILL_HIT_AND_AWAY, 50f, false, false));

        assertTrue(QuickActionSelector.isDpSkillUsable(
                QuickActionSelector.DP_SKILL_TACKLE, 12f, false, true));
        assertFalse(QuickActionSelector.isDpSkillUsable(
                QuickActionSelector.DP_SKILL_TACKLE, 11f, false, true));
        assertFalse(QuickActionSelector.isDpSkillUsable(
                QuickActionSelector.DP_SKILL_TACKLE, 50f, false, false));

        assertFalse(QuickActionSelector.isDpSkillUsable(-1, 100f, true, true));
        assertFalse(QuickActionSelector.isDpSkillUsable(99, 100f, true, true));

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
                QuickActionSelector.DIR_DOWN, Item.Kind.DRINK, inv, null));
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
    }

    @Test
    public void quickActionCategoriesAlignWithItemKindCategory() {
        assertEquals(Item.Category.WEAPON, QuickActionSelector.categoryForSlot(QuickActionSelector.DIR_UP));
        assertEquals(Item.Category.RANGED, QuickActionSelector.categoryForSlot(QuickActionSelector.DIR_RIGHT));
        assertEquals(Item.Category.CONSUMABLE, QuickActionSelector.categoryForSlot(QuickActionSelector.DIR_DOWN));
        assertEquals(Item.Category.GADGET, QuickActionSelector.categoryForSlot(QuickActionSelector.DIR_LEFT));

        // 代表アイテムのカテゴリ期待値を直接固定（ComboEffect.classifyMaterial のガジェット定義と整合）
        assertEquals(Item.Category.WEAPON, Item.Kind.UMBRELLA.category());
        assertEquals(Item.Category.WEAPON, Item.Kind.STUN_GUN.category());
        assertEquals(Item.Category.ARMOR, Item.Kind.APRON.category());
        assertEquals(Item.Category.RANGED, Item.Kind.DARTS.category());
        assertEquals(Item.Category.RANGED, Item.Kind.BOWLING_BALL.category());
        assertEquals(Item.Category.CONSUMABLE, Item.Kind.DRINK.category());
        assertEquals(Item.Category.CONSUMABLE, Item.Kind.ONIGIRI.category());
        assertEquals(Item.Category.GADGET, Item.Kind.BUZZER.category());
        assertEquals(Item.Category.GADGET, Item.Kind.TEAR_SPRAY.category());
        assertEquals(Item.Category.GADGET, Item.Kind.SPARKLER.category());
        assertEquals(Item.Category.GADGET, Item.Kind.FIRECRACKER.category());
        assertEquals(Item.Category.GADGET, Item.Kind.CAFFEINE.category());

        for (Item.Kind kind : Item.Kind.values()) {
            if (ComboEffect.classifyMaterial(kind) == ComboEffect.MaterialCategory.GADGET) {
                assertEquals("ComboEffect GADGET must map to Item.Category.GADGET: " + kind,
                        Item.Category.GADGET, kind.category());
            }
            Item item = new Item(kind, 0, 0);
            List<Item> single = java.util.Collections.singletonList(item);
            Item.Category cat = kind.category();
            int matchedSlots = 0;
            for (int slot = 0; slot < QuickActionSelector.SLOT_COUNT; slot++) {
                boolean inSlot = !QuickActionSelector.itemsForSlot(slot, single, null).isEmpty();
                if (QuickActionSelector.categoryForSlot(slot) == cat) {
                    assertTrue("Kind " + kind + " should appear in slot " + slot, inSlot);
                    matchedSlots++;
                } else {
                    assertFalse("Kind " + kind + " should not appear in slot " + slot, inSlot);
                }
            }
            if (cat == Item.Category.ARMOR) {
                assertEquals(0, matchedSlots);
            } else {
                assertEquals(1, matchedSlots);
            }
        }
    }

    @Test
    public void beltLayoutFitsInside1280x720WithAdjacentAreasAndNoOverlap() {
        MallOverlayRenderer.QuickActionLayout lay =
                MallOverlayRenderer.computeQuickActionLayout(640f, 360f);

        // パネル全体が1280×720画面内に収まること
        assertTrue(lay.panelX >= 0f);
        assertTrue(lay.panelY >= 0f);
        assertTrue(lay.panelX + lay.panelW <= 1280f);
        assertTrue(lay.panelY + lay.panelH <= 720f);

        // 左アイテム＋右スキル＋下詳細帯が隙間なく隣接配置されていること
        assertEquals(lay.panelX, lay.leftX, 0.01f);
        assertEquals(lay.leftX + lay.leftW, lay.rightX, 0.01f);
        assertEquals(lay.panelX + lay.panelW, lay.rightX + lay.rightW, 0.01f);
        assertEquals(lay.bottomY + lay.bottomH, lay.leftY, 0.01f);
        assertEquals(lay.bottomY + lay.bottomH, lay.rightY, 0.01f);
        assertEquals(lay.panelW, lay.bottomW, 0.01f);

        // 十字4スロットが左エリア内かつ相互に重ならないこと
        for (int i = 0; i < QuickActionSelector.SLOT_COUNT; i++) {
            assertTrue("slot " + i + " left bound", lay.slotX[i] > lay.leftX);
            assertTrue("slot " + i + " right bound", lay.slotX[i] + lay.slotW[i] < lay.rightX);
            assertTrue("slot " + i + " bottom bound", lay.slotY[i] > lay.leftY);
            assertTrue("slot " + i + " top bound", lay.slotY[i] + lay.slotH[i] < lay.leftY + lay.leftH);
            for (int j = i + 1; j < QuickActionSelector.SLOT_COUNT; j++) {
                boolean overlapX = lay.slotX[i] < lay.slotX[j] + lay.slotW[j]
                        && lay.slotX[i] + lay.slotW[i] > lay.slotX[j];
                boolean overlapY = lay.slotY[i] < lay.slotY[j] + lay.slotH[j]
                        && lay.slotY[i] + lay.slotH[i] > lay.slotY[j];
                assertFalse("スロット " + i + " と " + j + " が重ならないこと", overlapX && overlapY);
            }
        }
        // 左右スロットは中央空白を詰めて横幅を十分確保していること
        assertTrue(lay.slotW[QuickActionSelector.DIR_LEFT] > lay.slotW[QuickActionSelector.DIR_UP]);
        assertTrue(lay.slotW[QuickActionSelector.DIR_RIGHT] > lay.slotW[QuickActionSelector.DIR_DOWN]);

        // 右エリアのスキル縦リスト枠が右エリア内に収まること
        assertTrue(lay.skillBoxX > lay.rightX);
        assertTrue(lay.skillBoxX + lay.skillBoxW < lay.rightX + lay.rightW);
        assertTrue(lay.skillBoxY > lay.rightY);
        assertTrue(lay.skillBoxY + lay.skillBoxH < lay.rightY + lay.rightH);

        // 下帯の左詳細・中央説明・右A決定ボタンが下帯内に重なりなく収まること
        assertTrue(lay.detailLeftX >= lay.bottomX);
        assertTrue(lay.detailLeftX + lay.detailLeftW < lay.detailMidX);
        assertTrue(lay.detailMidX + lay.detailMidW < lay.confirmCx - lay.confirmR);
        assertTrue(lay.confirmCx + lay.confirmR < lay.bottomX + lay.bottomW);
    }

    @Test
    public void itemAndSkillBeltIndicesFollowUnselectedEmptyCenterAndOneWayCycle() {
        // アイテム帯：未選択時はアンカー(-1)を空にして奥へ 0, 1 を並べる
        int[] empty = MallOverlayRenderer.buildItemBeltIndices(0, 0, false);
        assertEquals(-1, empty[0]);
        assertEquals(-1, empty[1]);
        assertEquals(-1, empty[2]);

        int[] unsel1 = MallOverlayRenderer.buildItemBeltIndices(1, 0, false);
        assertEquals(-1, unsel1[0]);
        assertEquals(0, unsel1[1]);
        assertEquals(-1, unsel1[2]);

        int[] unsel3 = MallOverlayRenderer.buildItemBeltIndices(3, 0, false);
        assertEquals(-1, unsel3[0]);
        assertEquals(0, unsel3[1]);
        assertEquals(1, unsel3[2]);

        // アイテム帯：選択時はアンカーに sel、奥へ一方向巡回（重複なし）
        int[] sel1 = MallOverlayRenderer.buildItemBeltIndices(1, 0, true);
        assertEquals(0, sel1[0]);
        assertEquals(-1, sel1[1]);
        assertEquals(-1, sel1[2]);

        int[] sel2 = MallOverlayRenderer.buildItemBeltIndices(2, 1, true);
        assertEquals(1, sel2[0]);
        assertEquals(0, sel2[1]);
        assertEquals(-1, sel2[2]);

        int[] sel3 = MallOverlayRenderer.buildItemBeltIndices(3, 2, true);
        assertEquals(2, sel3[0]);
        assertEquals(0, sel3[1]);
        assertEquals(1, sel3[2]);

        // スキル縦リスト：未選択時は中央(-1)空き、上に先頭(0)、下に末尾(n-1)
        int[] skUnsel = MallOverlayRenderer.buildSkillBeltIndices(2, -1, false);
        assertEquals(0, skUnsel[0]);
        assertEquals(-1, skUnsel[1]);
        assertEquals(1, skUnsel[2]);

        // スキル縦リスト：選択時は [prev, sel, next]
        int[] skSel = MallOverlayRenderer.buildSkillBeltIndices(3, 0, true);
        assertEquals(2, skSel[0]);
        assertEquals(0, skSel[1]);
        assertEquals(1, skSel[2]);
    }

    @Test
    public void confirmBlinkAlphaAndSkillLabelUnification() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("スキル", Localization.t("quick.area.skill"));
        assertEquals("スキル", Localization.t("quick.mode.dp"));
        assertEquals("スキル", Localization.t("skills.title"));
        assertEquals("アイテム", Localization.t("quick.area.item"));
        assertEquals("投擲", MallOverlayRenderer.quickActionSlotGroupLabel(QuickActionSelector.DIR_RIGHT));

        // 点滅アルファは [0.62, 1.00] の範囲で脈動すること
        for (int i = 0; i < 20; i++) {
            float a = MallOverlayRenderer.quickConfirmBlinkAlpha(i * 0.13f);
            assertTrue("blink alpha lower bound: " + a, a >= 0.619f);
            assertTrue("blink alpha upper bound: " + a, a <= 1.001f);
        }
        assertEquals(0f, MallOverlayRenderer.quickBeltEaseOut(0f), 0.001f);
        assertEquals(1f, MallOverlayRenderer.quickBeltEaseOut(1f), 0.001f);
        assertEquals(0.25f, MallOverlayRenderer.quickBeltEaseOut(0.5f), 0.001f);
    }

    @Test
    public void slotRepresentativeItemLabelFormatting() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("—", MallOverlayRenderer.formatQuickActionSlotItemLabel(null));

        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        assertEquals(Item.Kind.UMBRELLA.label(),
                MallOverlayRenderer.formatQuickActionSlotItemLabel(umbrella));

        Item enhanced = new Item(Item.Kind.UMBRELLA, 0, 0);
        enhanced.enhanceLevel = 2;
        assertEquals(Item.Kind.UMBRELLA.label() + Item.formatEnhanceTag(2),
                MallOverlayRenderer.formatQuickActionSlotItemLabel(enhanced));
    }

    @Test
    public void temporaryWeaponAttackRestoresEquippedWeaponBeforeEnemyTurn() {
        // ケース1: 本来の武器装備中 → 攻撃解決中のみ一時武器、敵ターン開始時は本来の武器へ復元済み
        final Item prevWeapon = new Item(Item.Kind.BAT, 0, 0);
        prevWeapon.enhanceLevel = 2;
        final Item tempWeapon = new Item(Item.Kind.FRYING_PAN, 0, 0);
        tempWeapon.enhanceLevel = 3;

        final Item[] currentEquipped = { prevWeapon };
        final Item[] weaponDuringAttack = { null };
        final Item[] weaponDuringEnemyTurn = { null };
        final int[] turnAdvanced = { 0 };

        MallScreen.runTemporaryWeaponAttack(tempWeapon, new MallScreen.TemporaryWeaponContext() {
            @Override
            public Item getEquippedWeapon() {
                return currentEquipped[0];
            }

            @Override
            public void setEquippedWeapon(Item weapon) {
                currentEquipped[0] = weapon;
            }

            @Override
            public void resolveAttackWithoutEndingTurn() {
                weaponDuringAttack[0] = currentEquipped[0];
            }

            @Override
            public boolean isGameOver() {
                return false;
            }

            @Override
            public void advanceTurnAfterAttack() {
                turnAdvanced[0]++;
                weaponDuringEnemyTurn[0] = currentEquipped[0];
                // 割引店員の劣化スロット判定が未装備の一時武器ではなく本来の装備武器を対象にすること
                int slot = Item.selectDegradeSlot(currentEquipped[0], null, -1, new Random(0));
                assertEquals(0, slot);
                Item degradeTarget = currentEquipped[0];
                assertSame(prevWeapon, degradeTarget);
                degradeTarget.enhanceLevel = Item.clampEnhance(degradeTarget.enhanceLevel - 1);
            }
        });

        assertSame(tempWeapon, weaponDuringAttack[0]);
        assertSame(prevWeapon, weaponDuringEnemyTurn[0]);
        assertSame(prevWeapon, currentEquipped[0]);
        assertEquals(1, turnAdvanced[0]);
        assertEquals("本来の装備武器のみ劣化する", 1, prevWeapon.enhanceLevel);
        assertEquals("未装備の一時武器は劣化しない", 3, tempWeapon.enhanceLevel);

        // ケース2: 素手状態 → 敵ターン開始時は null に復元済みで割引シール対象なし
        final Item[] bareEquipped = { null };
        final Item[] bareDuringAttack = { null };
        final Item[] bareDuringEnemyTurn = { tempWeapon };
        final int[] bareSlot = { 99 };

        MallScreen.runTemporaryWeaponAttack(tempWeapon, new MallScreen.TemporaryWeaponContext() {
            @Override
            public Item getEquippedWeapon() {
                return bareEquipped[0];
            }

            @Override
            public void setEquippedWeapon(Item weapon) {
                bareEquipped[0] = weapon;
            }

            @Override
            public void resolveAttackWithoutEndingTurn() {
                bareDuringAttack[0] = bareEquipped[0];
            }

            @Override
            public boolean isGameOver() {
                return false;
            }

            @Override
            public void advanceTurnAfterAttack() {
                bareDuringEnemyTurn[0] = bareEquipped[0];
                bareSlot[0] = Item.selectDegradeSlot(bareEquipped[0], null, -1, new Random(0));
            }
        });

        assertSame(tempWeapon, bareDuringAttack[0]);
        assertNull(bareDuringEnemyTurn[0]);
        assertNull(bareEquipped[0]);
        assertEquals("素手状態では割引シール対象スロットなし", -1, bareSlot[0]);
        assertEquals("未装備の一時武器は劣化しない", 3, tempWeapon.enhanceLevel);
    }

    @Test
    public void temporaryWeaponAttackSkipsEnemyTurnOnGameOverAndRestoresOnException() {
        final Item prevWeapon = new Item(Item.Kind.BAT, 0, 0);
        final Item tempWeapon = new Item(Item.Kind.FRYING_PAN, 0, 0);

        // 攻撃解決中にゲームオーバーになった場合：装備は復元され、敵ターンは実行されない
        final Item[] equipped = { prevWeapon };
        final boolean[] dead = { false };
        final int[] turnAdvanced = { 0 };

        MallScreen.runTemporaryWeaponAttack(tempWeapon, new MallScreen.TemporaryWeaponContext() {
            @Override
            public Item getEquippedWeapon() {
                return equipped[0];
            }

            @Override
            public void setEquippedWeapon(Item weapon) {
                equipped[0] = weapon;
            }

            @Override
            public void resolveAttackWithoutEndingTurn() {
                dead[0] = true;
            }

            @Override
            public boolean isGameOver() {
                return dead[0];
            }

            @Override
            public void advanceTurnAfterAttack() {
                turnAdvanced[0]++;
            }
        });

        assertSame(prevWeapon, equipped[0]);
        assertEquals("ゲームオーバー時は敵ターンを実行しない", 0, turnAdvanced[0]);

        // 攻撃解決中に例外が発生しても finally で本来の武器へ復元されること
        boolean caught = false;
        try {
            MallScreen.runTemporaryWeaponAttack(tempWeapon, new MallScreen.TemporaryWeaponContext() {
                @Override
                public Item getEquippedWeapon() {
                    return equipped[0];
                }

                @Override
                public void setEquippedWeapon(Item weapon) {
                    equipped[0] = weapon;
                }

                @Override
                public void resolveAttackWithoutEndingTurn() {
                    throw new IllegalStateException("boom");
                }

                @Override
                public boolean isGameOver() {
                    return false;
                }

                @Override
                public void advanceTurnAfterAttack() {
                    turnAdvanced[0]++;
                }
            });
        } catch (IllegalStateException expected) {
            caught = true;
        }
        assertTrue(caught);
        assertSame(prevWeapon, equipped[0]);
        assertEquals(0, turnAdvanced[0]);
    }

    @Test
    public void markQuickActionActivatedIfAliveDoesNotRelockOnGameOver() {
        // 生存時は閉じて再入ロックが掛かる
        QuickActionSelector aliveSel = new QuickActionSelector();
        assertTrue(aliveSel.open());
        MallScreen.markQuickActionActivatedIfAlive(aliveSel, false);
        assertFalse(aliveSel.isOpen());
        assertTrue(aliveSel.isLockedUntilRelease());

        // 敵ターン中の triggerGameOver() で reset() された後に呼ばれても lockedUntilRelease が残らない
        QuickActionSelector deadSel = new QuickActionSelector();
        assertTrue(deadSel.open());
        deadSel.reset();
        MallScreen.markQuickActionActivatedIfAlive(deadSel, true);
        assertFalse(deadSel.isOpen());
        assertFalse(deadSel.isLockedUntilRelease());

        // reset() 前に gameOver=true で呼ばれた場合でも開いたまま・ロック残存にならない
        QuickActionSelector openDeadSel = new QuickActionSelector();
        assertTrue(openDeadSel.open());
        MallScreen.markQuickActionActivatedIfAlive(openDeadSel, true);
        assertFalse(openDeadSel.isOpen());
        assertFalse(openDeadSel.isLockedUntilRelease());
    }

    @Test
    public void canHitAndAwayTargetChecksMidEnemyWallCartAndTargetPresence() {
        // 1マス先が空（歩行可能・敵なし・カートなし）＋2マス先に敵 → true
        assertTrue(MallScreen.canHitAndAwayTarget(true, false, false, true));

        // 1マス先に敵（敵2体並び・巨大ボス隣接）かつ2マス先に敵 → false
        assertFalse(MallScreen.canHitAndAwayTarget(true, true, false, true));

        // 1マス先が壁（歩行不可）かつ2マス先に敵 → false
        assertFalse(MallScreen.canHitAndAwayTarget(false, false, false, true));

        // 1マス先がカートかつ2マス先に敵 → false
        assertFalse(MallScreen.canHitAndAwayTarget(true, false, true, true));

        // 2マス先に敵なし（1マス先が空）→ false
        assertFalse(MallScreen.canHitAndAwayTarget(true, false, false, false));

        // 複合遮蔽（壁＋敵、敵＋カート等）→ false
        assertFalse(MallScreen.canHitAndAwayTarget(false, true, false, true));
        assertFalse(MallScreen.canHitAndAwayTarget(true, true, true, true));
    }
}
