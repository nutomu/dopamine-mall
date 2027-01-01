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

    private static Floor makeHitAndAwayTestFloor(boolean withBossRoom) {
        Floor f = new Floor(FloorType.TENANT, 18, 14);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = (x == 0 || y == 0 || x == f.w - 1 || y == f.h - 1)
                        ? Floor.Tile.WALL
                        : Floor.Tile.FLOOR;
            }
        }
        if (withBossRoom) {
            f.hasBossRoom = true;
            f.bossRoomX0 = 5;
            f.bossRoomY0 = 3;
            f.bossRoomX1 = 13;
            f.bossRoomY1 = 9;
            for (int x = 4; x <= 14; x++) {
                f.tiles[x][2] = Floor.Tile.WALL;
                f.tiles[x][10] = Floor.Tile.WALL;
            }
            for (int y = 2; y <= 10; y++) {
                f.tiles[4][y] = Floor.Tile.WALL;
                f.tiles[14][y] = Floor.Tile.WALL;
            }
            f.tiles[7][2] = Floor.Tile.FLOOR;
            f.bossDoorX = 7;
            f.bossDoorY = 2;
        }
        return f;
    }

    @Test
    public void canHitAndAwayTargetChecksMidEnemyWallCartAndTargetPresence() {
        // 1マス先が空（歩行可能・敵なし・カートなし・預かりNPCなし・ボス部屋境界なし）＋2マス先に敵 → true
        assertTrue(MallScreen.canHitAndAwayTarget(true, false, false, false, false, true));

        // 1マス先に敵（敵2体並び・巨大ボス隣接）かつ2マス先に敵 → false
        assertFalse(MallScreen.canHitAndAwayTarget(true, true, false, false, false, true));

        // 1マス先が壁（歩行不可）かつ2マス先に敵 → false
        assertFalse(MallScreen.canHitAndAwayTarget(false, false, false, false, false, true));

        // 1マス先がカートかつ2マス先に敵 → false
        assertFalse(MallScreen.canHitAndAwayTarget(true, false, true, false, false, true));

        // 1マス先が預かりNPCかつ2マス先に敵 → false（Issue #382）
        assertFalse(MallScreen.canHitAndAwayTarget(true, false, false, true, false, true));

        // ボス部屋外→部屋内の境界跨ぎ → false（Issue #382）
        assertFalse(MallScreen.canHitAndAwayTarget(true, false, false, false, true, true));

        // 2マス先に敵なし（1マス先が空）→ false
        assertFalse(MallScreen.canHitAndAwayTarget(true, false, false, false, false, false));

        // 複合遮蔽（壁＋敵、敵＋カート＋NPC等）→ false
        assertFalse(MallScreen.canHitAndAwayTarget(false, true, false, false, false, true));
        assertFalse(MallScreen.canHitAndAwayTarget(true, true, true, true, true, true));
    }

    @Test
    public void hitAndAwayBossRoomBoundaryBlocksOutsideToInsideAndAllowsInsideAndNoBossFloor() {
        Floor bossFloor = makeHitAndAwayTestFloor(true);

        // 部屋外（入口の1マス外: 7,1）→ 部屋内（7,3）：入口タイル(7,2)は歩行可能だが境界跨ぎで不可
        assertTrue(bossFloor.isWalkable(7, 2));
        assertTrue(MallScreen.isBlockedByBossRoomBoundary(bossFloor, 7, 1, 7, 3));
        assertFalse(MallScreen.canHitAndAwayTarget(
                bossFloor.isWalkable(7, 2), false, false, false,
                MallScreen.isBlockedByBossRoomBoundary(bossFloor, 7, 1, 7, 3), true));

        // 部屋外（入口タイル上: 7,2）→ 部屋内（7,4）：境界跨ぎで不可
        assertTrue(bossFloor.isWalkable(7, 3));
        assertTrue(MallScreen.isBlockedByBossRoomBoundary(bossFloor, 7, 2, 7, 4));
        assertFalse(MallScreen.canHitAndAwayTarget(
                bossFloor.isWalkable(7, 3), false, false, false,
                MallScreen.isBlockedByBossRoomBoundary(bossFloor, 7, 2, 7, 4), true));

        // 部屋内（7,3）→ 部屋内（7,5）：通常どおり可
        assertFalse(MallScreen.isBlockedByBossRoomBoundary(bossFloor, 7, 3, 7, 5));
        assertTrue(MallScreen.canHitAndAwayTarget(
                bossFloor.isWalkable(7, 4), false, false, false,
                MallScreen.isBlockedByBossRoomBoundary(bossFloor, 7, 3, 7, 5), true));

        // ボス部屋なしフロア：影響なし（同座標でも可）
        Floor normalFloor = makeHitAndAwayTestFloor(false);
        assertFalse(MallScreen.isBlockedByBossRoomBoundary(normalFloor, 7, 1, 7, 3));
        assertTrue(MallScreen.canHitAndAwayTarget(
                normalFloor.isWalkable(7, 2), false, false, false,
                MallScreen.isBlockedByBossRoomBoundary(normalFloor, 7, 1, 7, 3), true));
        assertFalse(MallScreen.isBlockedByBossRoomBoundary(normalFloor, 7, 2, 7, 4));
        assertTrue(MallScreen.canHitAndAwayTarget(
                normalFloor.isWalkable(7, 3), false, false, false,
                MallScreen.isBlockedByBossRoomBoundary(normalFloor, 7, 2, 7, 4), true));
    }

    @Test
    public void resolveHitAndAwayBlockedMessageKeyDistinguishesBossRoomBoundary() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        // 遮蔽なし＋2マス先に敵あり＋ボス部屋境界跨ぎ → 専用文言
        String key = MallScreen.resolveHitAndAwayBlockedMessageKey(
                true, false, false, false, true, true);
        assertEquals("msg.hit_and_away_boss_room_boundary", key);
        assertTrue(Localization.t(key).contains("ボス部屋"));

        // 1マス先が預かりNPC遮蔽 → 既存文言（境界跨ぎの有無によらず）
        assertEquals("msg.no_enemy_ahead", MallScreen.resolveHitAndAwayBlockedMessageKey(
                true, false, false, true, false, true));
        assertEquals("msg.no_enemy_ahead", MallScreen.resolveHitAndAwayBlockedMessageKey(
                true, false, false, true, true, true));

        // 1マス先が壁・敵・カート遮蔽または対象なし → 既存文言
        assertEquals("msg.no_enemy_ahead", MallScreen.resolveHitAndAwayBlockedMessageKey(
                false, false, false, false, true, true));
        assertEquals("msg.no_enemy_ahead", MallScreen.resolveHitAndAwayBlockedMessageKey(
                true, true, false, false, true, true));
        assertEquals("msg.no_enemy_ahead", MallScreen.resolveHitAndAwayBlockedMessageKey(
                true, false, true, false, true, true));
        assertEquals("msg.no_enemy_ahead", MallScreen.resolveHitAndAwayBlockedMessageKey(
                true, false, false, false, true, false));
        assertEquals("msg.no_enemy_ahead", MallScreen.resolveHitAndAwayBlockedMessageKey(
                true, false, false, false, false, false));
    }

    @Test
    public void resolveConfusedDirectionIndexRespectsConfusionState() {
        // 非混乱時は現在の向きをそのまま返す
        assertEquals(2, MallScreen.resolveConfusedDirectionIndex(2, false, 6));
        assertEquals(5, MallScreen.resolveConfusedDirectionIndex(5, false, 0));

        // 混乱時はランダム方向インデックスを 0〜7 へ正規化して返す
        assertEquals(6, MallScreen.resolveConfusedDirectionIndex(2, true, 6));
        assertEquals(0, MallScreen.resolveConfusedDirectionIndex(4, true, 8));
        assertEquals(7, MallScreen.resolveConfusedDirectionIndex(0, true, -1));
    }

    @Test
    public void executeTemporaryWeaponAttackHandlesConfusionMissCartAndBlockedAction() {
        Item tempWeapon = new Item(Item.Kind.BAT, 0, 0);

        // 1a. 非混乱時: 正面（dir=0: dx=0, dy=1）に敵・カートがなければ false で不発
        final int[] beginCalled = { 0 };
        final int[] clearedBlockedCart = { 0 };
        boolean noTargetNormalResult = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, false,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) { return false; }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { beginCalled[0]++; return true; }
                    @Override public void clearBlockedCartTarget() { clearedBlockedCart[0]++; }
                    @Override public int nextRandomDirectionIndex() { return 4; }
                    @Override public void onConfusedDirectionResolved(int f) {}
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) {}
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() {}
                });
        assertFalse("非混乱時は正面に対象がなければ不発", noTargetNormalResult);
        assertEquals(0, beginCalled[0]);
        assertEquals(0, clearedBlockedCart[0]);

        // 1b. 混乱中（Issue #398）: 正面に敵・カートがなくても発動し、ランダム方向が空なら空振り＋1ターン消費
        final int[] noFrontMissCalled = { 0 };
        final int[] noFrontResolvedFacing = { -1 };
        final int[] noFrontWeaponAttack = { 0 };
        boolean noFrontConfusedMiss = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, true,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) { return false; }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { beginCalled[0]++; return true; }
                    @Override public void clearBlockedCartTarget() { clearedBlockedCart[0]++; }
                    @Override public int nextRandomDirectionIndex() { return 4; }
                    @Override public void onConfusedDirectionResolved(int f) { noFrontResolvedFacing[0] = f; }
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) { noFrontWeaponAttack[0]++; }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() { noFrontMissCalled[0]++; }
                });
        assertTrue("混乱中は正面に対象がなくても発動して空振り＋1ターン消費になる", noFrontConfusedMiss);
        assertEquals(1, beginCalled[0]);
        assertEquals(1, clearedBlockedCart[0]);
        assertEquals(4, noFrontResolvedFacing[0]);
        assertEquals(0, noFrontWeaponAttack[0]);
        assertEquals(1, noFrontMissCalled[0]);

        // 1c. 混乱中（Issue #398）: 正面に敵・カートがなくてもランダム方向に敵がいれば一時武器攻撃が当たる
        final int[] sideAttackDir = { 0, 0 };
        final int[] sideAttackCount = { 0 };
        boolean noFrontConfusedHit = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, true,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) { return dx == 1 && dy == 0; }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { return true; }
                    @Override public void clearBlockedCartTarget() {}
                    @Override public int nextRandomDirectionIndex() { return 6; } // (1, 0)
                    @Override public void onConfusedDirectionResolved(int f) {}
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) {
                        assertSame(tempWeapon, w);
                        sideAttackCount[0]++;
                        sideAttackDir[0] = dx;
                        sideAttackDir[1] = dy;
                    }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() { org.junit.Assert.fail("ランダム方向に敵がいれば空振りにならない"); }
                });
        assertTrue(noFrontConfusedHit);
        assertEquals(1, sideAttackCount[0]);
        assertEquals(1, sideAttackDir[0]);
        assertEquals(0, sideAttackDir[1]);

        // 2. beginPlayerAction() 失敗経路でも blockedCartTarget はクリアされ、攻撃・空振りへ進まない
        final int[] blockedAttackCount = { 0 };
        final int[] blockedMissCount = { 0 };
        clearedBlockedCart[0] = 0;
        boolean blockedResult = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, true,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) { return dx == 0 && dy == 1; }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { return false; }
                    @Override public void clearBlockedCartTarget() { clearedBlockedCart[0]++; }
                    @Override public int nextRandomDirectionIndex() { return 4; }
                    @Override public void onConfusedDirectionResolved(int f) {}
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) { blockedAttackCount[0]++; }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() { blockedMissCount[0]++; }
                });
        assertTrue(blockedResult);
        assertEquals("beginPlayerAction()失敗経路でもblockedCartTargetをクリア", 1, clearedBlockedCart[0]);
        assertEquals(0, blockedAttackCount[0]);
        assertEquals(0, blockedMissCount[0]);

        // 3. 混乱で逸れた先（dir=4: dx=0, dy=-1）が空 → 一時武器差し替えなしで空振り（1ターン消費）
        final int[] missCleared = { 0 };
        final int[] missResolvedFacing = { -1 };
        final int[] missWeaponAttack = { 0 };
        final int[] missCartPush = { 0 };
        final int[] missCalled = { 0 };
        boolean confusedMissResult = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, true,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) { return dx == 0 && dy == 1; }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { return true; }
                    @Override public void clearBlockedCartTarget() { missCleared[0]++; }
                    @Override public int nextRandomDirectionIndex() { return 4; } // (0, -1)
                    @Override public void onConfusedDirectionResolved(int f) { missResolvedFacing[0] = f; }
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) { missWeaponAttack[0]++; }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) { missCartPush[0]++; }
                    @Override public void onConfusedMiss() { missCalled[0]++; }
                });
        assertTrue(confusedMissResult);
        assertEquals(1, missCleared[0]);
        assertEquals(4, missResolvedFacing[0]);
        assertEquals("混乱空振り時は一時武器差し替えを行わない", 0, missWeaponAttack[0]);
        assertEquals(0, missCartPush[0]);
        assertEquals(1, missCalled[0]);

        // 4. 混乱で逸れた先（dir=6: dx=1, dy=0）にカートあり → 新方向 (1, 0) でカート押し／破壊
        final int[] cartDir = { 0, 0 };
        final int[] cartPushCount = { 0 };
        final int[] cartWeaponCount = { 0 };
        boolean confusedCartResult = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, true,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) { return dx == 0 && dy == 1; }
                    @Override public boolean hasCartAt(int dx, int dy) { return dx == 1 && dy == 0; }
                    @Override public boolean beginPlayerAction() { return true; }
                    @Override public void clearBlockedCartTarget() {}
                    @Override public int nextRandomDirectionIndex() { return 6; } // (1, 0)
                    @Override public void onConfusedDirectionResolved(int f) {}
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) { cartWeaponCount[0]++; }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {
                        cartPushCount[0]++;
                        cartDir[0] = dx;
                        cartDir[1] = dy;
                    }
                    @Override public void onConfusedMiss() { org.junit.Assert.fail("カートがあれば空振りにならない"); }
                });
        assertTrue(confusedCartResult);
        assertEquals(0, cartWeaponCount[0]);
        assertEquals(1, cartPushCount[0]);
        assertEquals(1, cartDir[0]);
        assertEquals(0, cartDir[1]);

        // 5. 混乱で逸れた先（dir=2: dx=-1, dy=0）に敵あり → 新方向 (-1, 0) で一時武器攻撃
        final int[] enemyDir = { 0, 0 };
        final int[] enemyWeaponCount = { 0 };
        boolean confusedEnemyResult = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, true,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) {
                        return (dx == 0 && dy == 1) || (dx == -1 && dy == 0);
                    }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { return true; }
                    @Override public void clearBlockedCartTarget() {}
                    @Override public int nextRandomDirectionIndex() { return 2; } // (-1, 0)
                    @Override public void onConfusedDirectionResolved(int f) {}
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) {
                        assertSame(tempWeapon, w);
                        enemyWeaponCount[0]++;
                        enemyDir[0] = dx;
                        enemyDir[1] = dy;
                    }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() { org.junit.Assert.fail("敵がいれば空振りにならない"); }
                });
        assertTrue(confusedEnemyResult);
        assertEquals(1, enemyWeaponCount[0]);
        assertEquals(-1, enemyDir[0]);
        assertEquals(0, enemyDir[1]);

        // 6. 非混乱時は正面（dir=0: dx=0, dy=1）の敵をそのまま一時武器攻撃し、混乱通知は呼ばれない
        final int[] normalCleared = { 0 };
        final int[] normalAttack = { 0 };
        final int[] normalConfusedNotify = { 0 };
        boolean normalResult = MallScreen.executeTemporaryWeaponAttack(tempWeapon, false, 0, false,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) { return dx == 0 && dy == 1; }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { return true; }
                    @Override public void clearBlockedCartTarget() { normalCleared[0]++; }
                    @Override public int nextRandomDirectionIndex() { return 4; }
                    @Override public void onConfusedDirectionResolved(int f) { normalConfusedNotify[0]++; }
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) {
                        normalAttack[0]++;
                        assertEquals(0, dx);
                        assertEquals(1, dy);
                    }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() {}
                });
        assertTrue(normalResult);
        assertEquals(1, normalCleared[0]);
        assertEquals(1, normalAttack[0]);
        assertEquals(0, normalConfusedNotify[0]);
    }

    @Test
    public void confusionTargetAvailabilityAndUsabilityFollowsIssue398() {
        Item bat = new Item(Item.Kind.BAT, 0, 0);

        // 1. 混乱中（非睡眠・非麻痺）は正面に対象がいなくても一時武器・DPスキルが選択・実行可能になる
        boolean confusedAdj = MallScreen.resolveTargetAvailabilityForAction(false, true, false);
        boolean confusedHa = MallScreen.resolveTargetAvailabilityForAction(false, true, false);
        boolean confusedTackle = MallScreen.resolveTargetAvailabilityForAction(false, true, false);
        assertTrue(confusedAdj);
        assertTrue(confusedHa);
        assertTrue(confusedTackle);
        assertTrue("混乱中は正面に対象がなくても一時武器が使用可能",
                QuickActionSelector.isItemUsable(bat, null, confusedAdj));
        assertTrue("混乱中は正面に対象がなくてもDP十分ならヒットアンドアウェイが使用可能",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_HIT_AND_AWAY,
                        QuickActionSelector.DP_COST_HIT_AND_AWAY,
                        confusedHa, confusedTackle));
        assertTrue("混乱中は正面に対象がなくてもDP十分なら体当たりが使用可能",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_TACKLE,
                        QuickActionSelector.DP_COST_TACKLE,
                        confusedHa, confusedTackle));

        // 2. 混乱中でもDP不足時はDPスキルがグレーアウト・実行不可のまま
        assertFalse("混乱中でもDP不足時はヒットアンドアウェイ不可",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_HIT_AND_AWAY,
                        QuickActionSelector.DP_COST_HIT_AND_AWAY - 1,
                        confusedHa, confusedTackle));
        assertFalse("混乱中でもDP不足時は体当たり不可",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_TACKLE,
                        QuickActionSelector.DP_COST_TACKLE - 1,
                        confusedHa, confusedTackle));

        // 3. 睡眠・麻痺中（incapacitated=true）は混乱と重複していても対象なし緩和を行わずグレーアウト維持
        boolean sleepNoTarget = MallScreen.resolveTargetAvailabilityForAction(false, false, true);
        boolean sleepAndConfusedNoTarget = MallScreen.resolveTargetAvailabilityForAction(false, true, true);
        assertFalse(sleepNoTarget);
        assertFalse(sleepAndConfusedNoTarget);
        assertFalse("睡眠・麻痺中は正面対象なしなら一時武器グレーアウト維持",
                QuickActionSelector.isItemUsable(bat, null, sleepAndConfusedNoTarget));
        assertFalse("睡眠・麻痺中は正面対象なしならDPスキルグレーアウト維持",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_HIT_AND_AWAY, 100f,
                        sleepAndConfusedNoTarget, sleepAndConfusedNoTarget));
        assertFalse("睡眠・麻痺中は正面対象なしなら体当たりグレーアウト維持",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_TACKLE, 100f,
                        sleepAndConfusedNoTarget, sleepAndConfusedNoTarget));

        // 4. 非混乱時は従来どおり正面の対象・遮蔽・ボス部屋境界条件でグレーアウト・実行可否が決まる
        boolean normalNoTarget = MallScreen.resolveTargetAvailabilityForAction(false, false, false);
        boolean normalWithTarget = MallScreen.resolveTargetAvailabilityForAction(true, false, false);
        assertFalse(normalNoTarget);
        assertTrue(normalWithTarget);
        assertFalse(QuickActionSelector.isItemUsable(bat, null, normalNoTarget));
        assertTrue(QuickActionSelector.isItemUsable(bat, null, normalWithTarget));
        boolean blockedByBossRoom = MallScreen.canHitAndAwayTarget(true, false, false, false, true, true);
        assertFalse("非混乱時はボス部屋境界跨ぎでヒットアンドアウェイ不可のまま",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_HIT_AND_AWAY, 100f,
                        MallScreen.resolveTargetAvailabilityForAction(blockedByBossRoom, false, false),
                        normalNoTarget));
        assertFalse("非混乱時は正面に敵がいなければ体当たり不可のまま",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_TACKLE, 100f,
                        normalNoTarget, normalNoTarget));
        assertTrue("非混乱時に正面に敵がいれば体当たり可能",
                QuickActionSelector.isDpSkillUsable(
                        QuickActionSelector.DP_SKILL_TACKLE, 100f,
                        normalNoTarget, normalWithTarget));
    }

    @Test
    public void meleeAndTackleRespectBossRoomBoundaryIssue864() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        f.hasBossRoom = true;
        f.bossRoomX0 = 2;
        f.bossRoomY0 = 2;
        f.bossRoomX1 = 6;
        f.bossRoomY1 = 5;
        f.bossDoorX = 4;
        f.bossDoorY = 6; // 入口ドアタイルは isInBossRoom == false

        // 入口ドアタイル (4,6) から部屋内 (4,5) への攻撃は遮断される
        boolean outsideToInside = MallScreen.isBlockedByBossRoomBoundary(f, 4, 6, 4, 5);
        assertTrue(outsideToInside);
        assertFalse(MallScreen.canMeleeOrTackleTarget(outsideToInside, true));
        assertEquals("msg.hit_and_away_boss_room_boundary",
                MallScreen.resolveMeleeOrTackleBlockedMessageKey(outsideToInside, true));
        assertEquals("msg.no_enemy_ahead",
                MallScreen.resolveMeleeOrTackleBlockedMessageKey(outsideToInside, false));

        // hasTackleTarget() と揃えた表示判定：非混乱時はグレーアウト
        boolean tackleAvailBlocked = MallScreen.resolveTargetAvailabilityForAction(
                MallScreen.canMeleeOrTackleTarget(outsideToInside, true), false, false);
        assertFalse(QuickActionSelector.isDpSkillUsable(
                QuickActionSelector.DP_SKILL_TACKLE, 100f, false, tackleAvailBlocked));

        // 部屋内同士 (4,5) -> (4,4) の攻撃は従来どおり通る
        boolean insideToInside = MallScreen.isBlockedByBossRoomBoundary(f, 4, 5, 4, 4);
        assertFalse(insideToInside);
        assertTrue(MallScreen.canMeleeOrTackleTarget(insideToInside, true));

        // 一時武器経由：非混乱時に境界遮断で hasEnemyAt=false になると beginPlayerAction が呼ばれずターン消費なし
        Item bat = new Item(Item.Kind.BAT, 0, 0);
        final int[] beginCount = {0};
        final int[] attackCount = {0};
        final int[] missCount = {0};
        boolean normalBlocked = MallScreen.executeTemporaryWeaponAttack(
                bat, false, 0, false,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) {
                        return MallScreen.canMeleeOrTackleTarget(outsideToInside, true);
                    }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { beginCount[0]++; return true; }
                    @Override public void clearBlockedCartTarget() {}
                    @Override public int nextRandomDirectionIndex() { return 0; }
                    @Override public void onConfusedDirectionResolved(int resolvedFacing) {}
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) { attackCount[0]++; }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() { missCount[0]++; }
                });
        assertFalse(normalBlocked);
        assertEquals(0, beginCount[0]);
        assertEquals(0, attackCount[0]);
        assertEquals(0, missCount[0]);

        // 一時武器経由：混乱時に境界遮断で hasEnemyAt=false になると空振りで1ターン消費・武器攻撃なし
        boolean confusedBlocked = MallScreen.executeTemporaryWeaponAttack(
                bat, false, 0, true,
                new MallScreen.TemporaryWeaponActionCallbacks() {
                    @Override public boolean hasEnemyAt(int dx, int dy) {
                        return MallScreen.canMeleeOrTackleTarget(outsideToInside, true);
                    }
                    @Override public boolean hasCartAt(int dx, int dy) { return false; }
                    @Override public boolean beginPlayerAction() { beginCount[0]++; return true; }
                    @Override public void clearBlockedCartTarget() {}
                    @Override public int nextRandomDirectionIndex() { return 0; }
                    @Override public void onConfusedDirectionResolved(int resolvedFacing) {}
                    @Override public void attackEnemyWithTemporaryWeapon(Item w, int dx, int dy) { attackCount[0]++; }
                    @Override public void pushOrDestroyCartAt(int dx, int dy) {}
                    @Override public void onConfusedMiss() { missCount[0]++; }
                });
        assertTrue(confusedBlocked);
        assertEquals(1, beginCount[0]);
        assertEquals(0, attackCount[0]);
        assertEquals(1, missCount[0]);
    }

    @Test
    public void quickActionWeaponRespectsBossRoomBoundaryIssue884() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        f.hasBossRoom = true;
        f.bossRoomX0 = 2;
        f.bossRoomY0 = 2;
        f.bossRoomX1 = 6;
        f.bossRoomY1 = 5;
        f.bossDoorX = 4;
        f.bossDoorY = 6; // 入口ドアタイルは isInBossRoom == false

        Item equipped = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item unequipped = new Item(Item.Kind.BAT, 0, 0);

        // 入口ドア (4,6) -> 部屋内 (4,5) の敵は境界跨ぎのため非混乱時はグレーアウト（使用不可）
        boolean outsideToInside = MallScreen.isBlockedByBossRoomBoundary(f, 4, 6, 4, 5);
        assertTrue(outsideToInside);
        boolean blockedNormal = MallScreen.hasAdjacentAttackTarget(
                outsideToInside, true, false, false, false);
        assertFalse(blockedNormal);
        assertFalse(QuickActionSelector.isItemUsable(unequipped, equipped, blockedNormal));

        // 混乱中（非行動不能）は resolveTargetAvailabilityForAction() どおり使用可能のまま
        boolean blockedConfused = MallScreen.hasAdjacentAttackTarget(
                outsideToInside, true, false, true, false);
        assertTrue(blockedConfused);
        assertTrue(QuickActionSelector.isItemUsable(unequipped, equipped, blockedConfused));

        // 混乱かつ睡眠・麻痺など行動不能中は使用不可
        assertFalse(MallScreen.hasAdjacentAttackTarget(
                outsideToInside, true, false, true, true));

        // 部屋内同士 (4,5) -> (4,4) の敵は従来どおり使用可能
        boolean insideToInside = MallScreen.isBlockedByBossRoomBoundary(f, 4, 5, 4, 4);
        assertFalse(insideToInside);
        boolean sameSideEnemy = MallScreen.hasAdjacentAttackTarget(
                insideToInside, true, false, false, false);
        assertTrue(sameSideEnemy);
        assertTrue(QuickActionSelector.isItemUsable(unequipped, equipped, sameSideEnemy));

        // カート隣接は従来どおり使用可能
        boolean cartAdjacent = MallScreen.hasAdjacentAttackTarget(
                false, false, true, false, false);
        assertTrue(cartAdjacent);
        assertTrue(QuickActionSelector.isItemUsable(unequipped, equipped, cartAdjacent));

        // 対象なし・非混乱は使用不可
        boolean noTarget = MallScreen.hasAdjacentAttackTarget(
                false, false, false, false, false);
        assertFalse(noTarget);
        assertFalse(QuickActionSelector.isItemUsable(unequipped, equipped, noTarget));
    }
}
