package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #492 第2PR（カスタム屋画面刷新：入口メニュー・修理画面・4ステップフローチャート・確認画面）の単体テスト。
 */
public class CustomShopUiFlowTest {

    @After
    public void resetLang() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void entryDefaultsToCustomizeAndBackClosesShop() {
        CustomShopSession session = new CustomShopSession();
        assertEquals(CustomShopSession.Screen.ENTRY, session.screen());
        assertEquals(CustomShopSession.ENTRY_CUSTOMIZE, session.entryCursor());
        assertEquals(NpcDialog.Stage.CUSTOM_ENTRY,
                NpcDialog.resolveCustomShopStage(session.screen(), session.lastDoneStage()));

        List<Item> items = Arrays.asList(new Item(Item.Kind.UMBRELLA, 0, 0));
        assertFalse("入口メニューでBを押すと閉じる（false）", session.back(items));
    }

    @Test
    public void repairFlowFiltersDegradedEquipmentAndReturnsToEntry() {
        Item okWeapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        okWeapon.enhanceLevel = 2;
        Item degradedArmor = new Item(Item.Kind.DOWN_JACKET, 0, 0);
        degradedArmor.enhanceLevel = -2;
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        List<Item> items = Arrays.asList(okWeapon, degradedArmor, drink);

        CustomShopSession session = new CustomShopSession();
        session.enterRepair(items);
        assertEquals(CustomShopSession.Screen.REPAIR, session.screen());
        assertFalse("修理画面の左右入力は戻るボタン削除済みのため反応しないこと",
                session.moveHorizontal(1, null));
        assertEquals(NpcDialog.Stage.CUSTOM_REPAIR,
                NpcDialog.resolveCustomShopStage(session.screen(), session.lastDoneStage()));

        List<Item> repairable = session.collectRepairableItems(items);
        assertEquals(1, repairable.size());
        assertEquals(degradedArmor, repairable.get(0));

        // 修理完了後は入口メニューへ戻り、完了台詞を保持
        session.returnToEntry(NpcDialog.Stage.CUSTOM_REPAIR_DONE);
        assertEquals(CustomShopSession.Screen.ENTRY, session.screen());
        assertEquals(CustomShopSession.ENTRY_CUSTOMIZE, session.entryCursor());
        assertEquals(NpcDialog.Stage.CUSTOM_REPAIR_DONE,
                NpcDialog.resolveCustomShopStage(session.screen(), session.lastDoneStage()));

        // カーソルを動かすと完了台詞は通常入口台詞へ戻る
        assertTrue(session.moveVertical(1, items, null));
        assertNull(session.lastDoneStage());
        assertEquals(NpcDialog.Stage.CUSTOM_ENTRY,
                NpcDialog.resolveCustomShopStage(session.screen(), session.lastDoneStage()));
    }

    @Test
    public void fourStepCustomizeFlowShowsAllStepsAndBackAlwaysStepsOneBack() {
        Item base = new Item(Item.Kind.UMBRELLA, 0, 0);
        base.enhanceLevel = Item.MAX_ENHANCE; // +10到達済みでもベース選択可
        base.effects.clear();
        base.effects.add(ItemEffect.crit(50));
        base.effects.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));

        Item mat = new Item(Item.Kind.UMBRELLA, 0, 0);
        mat.enhanceLevel = 1;
        mat.effects.clear();
        mat.effects.add(ItemEffect.attackUp(40));

        Item food = new Item(Item.Kind.ONIGIRI, 0, 0);
        List<Item> items = Arrays.asList(food, base, mat);

        CustomShopSession session = new CustomShopSession();
        session.enterCustomize(items);
        assertEquals(CustomShopSession.Screen.STEP1_BASE, session.screen());
        List<Item> step1Items = session.collectSelectableItems(items);
        assertEquals("Step1では消耗品を除外し武器2件のみ表示", 2, step1Items.size());
        assertEquals(base, step1Items.get(0));
        assertEquals(mat, step1Items.get(1));
        assertEquals("フィルタ済みリストの先頭へ初期カーソルが合うこと", 0, session.itemCursor());
        assertEquals("表示index 0 は元インベントリ index 1", 1, session.selectableInventoryIndex(0, items));

        // 非装備（消耗品）はベース選択不可
        assertEquals(CustomShop.Status.INVALID_BASE, session.confirmBase(0, items));
        assertEquals(CustomShopSession.Screen.STEP1_BASE, session.screen());

        // +10の武器はベース選択可
        assertEquals(CustomShop.Status.OK, session.confirmBase(1, items));
        assertEquals(CustomShopSession.Screen.STEP2_MATERIAL, session.screen());
        assertEquals(1, session.baseIndex());

        // ベース自身はくっつけるアイテム不可
        assertEquals(CustomShop.Status.SAME_ITEM, session.confirmMaterial(1, items, FloorEvent.NONE));
        assertEquals(CustomShopSession.Screen.STEP2_MATERIAL, session.screen());

        // ステップ2確定 → 未魔改造でもステップ3（1択）を飛ばさず表示する
        assertEquals(CustomShop.Status.OK, session.confirmMaterial(2, items, FloorEvent.NONE));
        assertEquals(CustomShopSession.Screen.STEP3_COMBO, session.screen());
        CustomShop.Preview prev = session.currentPreview(items, FloorEvent.NONE);
        assertNotNull(prev);
        assertFalse(prev.canChooseComboKeepOrReplace);
        assertEquals(1, CustomShopSession.comboRadioOptionCount(prev));
        assertTrue(session.replaceCombo());

        // ステップ3確定 → ステップ4（3候補からちょうど2件選択）
        assertTrue(session.confirmComboStep(prev));
        assertEquals(CustomShopSession.Screen.STEP4_EFFECTS, session.screen());
        assertEquals(3, session.effectMask().length);
        assertEquals("ベース効果2件が初期選択されていること", 2, session.selectedEffectCount());
        assertTrue(session.isEffectSelectionReady());

        // 1件外して1件選択にすると決定不可
        assertTrue(session.toggleEffect(0));
        assertEquals(1, session.selectedEffectCount());
        assertFalse(session.isEffectSelectionReady());
        assertFalse(session.advanceFromEffectsToConfirm());

        // 3番目の効果を追加してちょうど2件にすると確認画面へ進める
        assertTrue(session.toggleEffect(2));
        assertEquals(2, session.selectedEffectCount());
        assertTrue(session.isEffectSelectionReady());
        assertTrue(session.advanceFromEffectsToConfirm());
        assertEquals(CustomShopSession.Screen.CONFIRM, session.screen());
        assertFalse("確認画面の左右入力は戻るボタン削除済みのため反応しないこと",
                session.moveHorizontal(1, prev));
        assertFalse("確認画面の上下入力は戻るボタン削除済みのため反応しないこと",
                session.moveVertical(1, items, prev));

        // 選択中効果スナップショットの確認
        List<ItemEffect> selectedFx = new ArrayList<ItemEffect>();
        session.fillSelectedEffects(prev, selectedFx);
        assertEquals(2, selectedFx.size());

        // Bボタンで全画面を1段階ずつ戻れること（全体キャンセルにならない）
        assertTrue(session.back(items));
        assertEquals(CustomShopSession.Screen.STEP4_EFFECTS, session.screen());
        assertTrue(session.back(items));
        assertEquals(CustomShopSession.Screen.STEP3_COMBO, session.screen());
        assertTrue(session.back(items));
        assertEquals(CustomShopSession.Screen.STEP2_MATERIAL, session.screen());
        assertEquals("Step2へ戻ると直前素材(mat: 表示index 1)にカーソル復元", 1, session.itemCursor());
        assertTrue(session.back(items));
        assertEquals(CustomShopSession.Screen.STEP1_BASE, session.screen());
        assertEquals("Step1へ戻ると直前ベース(base: 表示index 0)にカーソル復元", 0, session.itemCursor());
        assertTrue(session.back(items));
        assertEquals(CustomShopSession.Screen.ENTRY, session.screen());
        assertFalse(session.back(items));
    }

    @Test
    public void alreadyCustomizedBaseShowsTwoRadioChoicesAndDefaultsToKeep() {
        Item base = new Item(Item.Kind.DOWN_JACKET, 0, 0);
        base.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 50);
        Item mat = new Item(Item.Kind.DRINK, 0, 0);
        List<Item> items = Arrays.asList(base, mat);

        CustomShopSession session = new CustomShopSession();
        session.enterCustomize(items);
        assertEquals(CustomShop.Status.OK, session.confirmBase(0, items));
        assertEquals(CustomShop.Status.OK, session.confirmMaterial(1, items, FloorEvent.NONE));

        CustomShop.Preview prev = session.currentPreview(items, FloorEvent.NONE);
        assertNotNull(prev);
        assertTrue(prev.canChooseComboKeepOrReplace);
        assertEquals(2, CustomShopSession.comboRadioOptionCount(prev));
        assertFalse("既存合成効果あり時の初期選択は維持", session.replaceCombo());
        assertEquals(0, session.comboCursor());

        // 下移動で「新しい合成効果に置き換える」へ切り替わる
        assertTrue(session.moveVertical(1, items, prev));
        assertTrue(session.replaceCombo());
        assertEquals(1, session.comboCursor());

        // 決定でフォーカスが決定ボタンへ移り、もう一度決定でステップ4へ
        assertFalse(session.confirmComboStep(prev));
        assertEquals(2, session.comboCursor());
        assertTrue(session.confirmComboStep(prev));
        assertEquals(CustomShopSession.Screen.STEP4_EFFECTS, session.screen());
        // 候補0〜2件は初期フォーカスが決定ボタン（操作なしで進める）
        assertEquals(session.effectMask().length, session.effectCursor());
        assertTrue(session.isEffectSelectionReady());
        assertTrue(session.advanceFromEffectsToConfirm());
        assertEquals(CustomShopSession.Screen.CONFIRM, session.screen());
    }

    @Test
    public void customShopPanelAndButtonsFitRightOfBustAndAboveDialogBar() {
        float camX = MallScreen.VIEW_W / 2f;
        float camY = MallScreen.VIEW_H / 2f;
        float bustRight = MallOverlayRenderer.NPC_DIALOG_BUST_X + MallOverlayRenderer.NPC_DIALOG_BUST_MAX_W;
        float barTop = MallOverlayRenderer.NPC_DIALOG_BAR_H;

        float[] g = new float[4];
        MallOverlayRenderer.computeCustomShopPanelGeometry(camX, camY, g);
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];

        assertTrue("左立ち絵と重ならないこと", x0 >= bustRight);
        assertTrue("画面右端内に収まること", x0 + panelW <= MallScreen.VIEW_W);
        assertTrue("下部白バーと重ならないこと", y0 - panelH >= barTop);
        assertTrue("画面上端内に収まること", y0 <= MallScreen.VIEW_H);

        float[] singleBtn = new float[4];
        MallOverlayRenderer.customSingleButtonBounds(x0, y0, panelW, panelH, singleBtn);
        assertTrue("単独ボタンがパネル左端内であること", singleBtn[0] >= x0);
        assertTrue("単独ボタンがパネル右端内であること", singleBtn[0] + singleBtn[2] <= x0 + panelW);
        assertTrue("ボタンがフッター区切り線より上であること",
                singleBtn[1] >= y0 - panelH + MallOverlayRenderer.CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM);

        // ステップ4の4行目と単独決定ボタンが重ならないこと
        float lastEffectRowBottom = MallOverlayRenderer.customEffectRowY(y0, 3);
        assertTrue("付与効果4件目と決定ボタンが重ならないこと",
                lastEffectRowBottom > singleBtn[1] + singleBtn[3] + 16f);
    }

    @Test
    public void selectKeyClosesConversationDirectlyWithoutConsumingTransaction() {
        assertTrue("BUTTON_SELECT でNPC会話終了できること",
                MallScreen.isNpcSelectCloseKey(com.badlogic.gdx.Input.Keys.BUTTON_SELECT));
        assertTrue("キーボード SPACE（Select相当）でNPC会話終了できること",
                MallScreen.isNpcSelectCloseKey(com.badlogic.gdx.Input.Keys.SPACE));
        assertFalse("Bボタンは1段階戻りでありSelect即時終了キーではないこと",
                MallScreen.isNpcSelectCloseKey(com.badlogic.gdx.Input.Keys.BUTTON_B));
        assertFalse("ENTER はSelect即時終了キーではないこと",
                MallScreen.isNpcSelectCloseKey(com.badlogic.gdx.Input.Keys.ENTER));

        Item base = new Item(Item.Kind.UMBRELLA, 0, 0);
        base.enhanceLevel = 2;
        Item mat = new Item(Item.Kind.UMBRELLA, 0, 0);
        mat.enhanceLevel = 1;
        List<Item> items = new ArrayList<Item>(Arrays.asList(base, mat));

        CustomShopSession session = new CustomShopSession();
        session.enterCustomize(items);
        assertEquals(CustomShop.Status.OK, session.confirmBase(0, items));
        assertEquals(CustomShop.Status.OK, session.confirmMaterial(1, items, FloorEvent.NONE));
        CustomShop.Preview prev = session.currentPreview(items, FloorEvent.NONE);
        assertTrue(session.confirmComboStep(prev));
        assertTrue(session.advanceFromEffectsToConfirm());
        assertEquals(CustomShopSession.Screen.CONFIRM, session.screen());

        // Selectで会話終了（reset）しても未確定のアイテム・強化値は一切消費・変更されない
        session.reset();
        assertEquals(CustomShopSession.Screen.ENTRY, session.screen());
        assertEquals(-1, session.baseIndex());
        assertEquals(-1, session.materialIndex());
        assertEquals(2, items.size());
        assertEquals(2, base.enhanceLevel);
        assertEquals(1, mat.enhanceLevel);
        assertNull(base.comboEffect);
    }

    @Test
    public void comboAndItemEffectDescriptionsAreLocalizedInBothLanguages() {
        for (Localization.Language lang : Localization.Language.values()) {
            Localization.setLanguage(lang);
            for (ComboEffect.Kind k : ComboEffect.Kind.values()) {
                String desc = k.description();
                assertFalse("ComboEffect desc blank for " + k, desc.trim().isEmpty());
                assertNotEquals("ComboEffect desc fell back to key for " + k, k.nameKey + ".desc", desc);
            }
            ItemEffect[] sampleEffects = {
                    ItemEffect.crit(50),
                    ItemEffect.slayer(Enemy.Category.STAFF),
                    ItemEffect.attackUp(40)
            };
            for (ItemEffect fx : sampleEffects) {
                String desc = fx.description();
                assertFalse("ItemEffect desc blank for " + fx, desc.trim().isEmpty());
                assertFalse("ItemEffect desc fell back to key for " + fx, desc.startsWith("effect."));
            }
        }
    }

    @Test
    public void step1AndStep2FilterIneligibleItemsAndHandleEmptyStates() {
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        Item food = new Item(Item.Kind.ONIGIRI, 0, 0);
        Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item armor = new Item(Item.Kind.DOWN_JACKET, 0, 0);

        // 1. 消耗品のみ → Step1 表示0件、上下移動不可、Bで入口へ戻る
        List<Item> onlyConsumables = Arrays.asList(drink, food);
        CustomShopSession session = new CustomShopSession();
        session.enterCustomize(onlyConsumables);
        assertEquals(CustomShopSession.Screen.STEP1_BASE, session.screen());
        assertTrue("装備なし時はStep1が0件", session.collectSelectableItems(onlyConsumables).isEmpty());
        assertEquals(-1, session.selectableInventoryIndex(0, onlyConsumables));
        assertFalse("0件時は上下移動不可", session.moveVertical(1, onlyConsumables, null));
        assertTrue(session.back(onlyConsumables));
        assertEquals(CustomShopSession.Screen.ENTRY, session.screen());

        // 2. 装備1個だけ所持 → Step1 で1件表示・選択可 → Step2 へ進めて0件案内状態
        List<Item> singleEquip = Arrays.asList(weapon);
        session.enterCustomize(singleEquip);
        assertEquals(1, session.collectSelectableItems(singleEquip).size());
        assertEquals(0, session.selectableInventoryIndex(0, singleEquip));
        assertEquals(CustomShop.Status.OK, session.confirmBase(0, singleEquip));
        assertEquals(CustomShopSession.Screen.STEP2_MATERIAL, session.screen());
        assertTrue("ベース以外にアイテムが無い時はStep2が0件",
                session.collectSelectableItems(singleEquip).isEmpty());
        assertEquals(-1, session.selectableInventoryIndex(0, singleEquip));
        assertFalse("Step2が0件時は上下移動不可", session.moveVertical(1, singleEquip, null));
        assertTrue("BでStep1へ戻れる", session.back(singleEquip));
        assertEquals(CustomShopSession.Screen.STEP1_BASE, session.screen());
        assertEquals(0, session.itemCursor());

        // 3. 混在インベントリ → Step1は装備2件のみ、Step2はベース以外の3件（消耗品含む）
        List<Item> mixed = Arrays.asList(drink, weapon, food, armor);
        session.enterCustomize(mixed);
        List<Item> s1 = session.collectSelectableItems(mixed);
        assertEquals(2, s1.size());
        assertEquals(weapon, s1.get(0));
        assertEquals(armor, s1.get(1));
        // 下移動で armor (表示index 1 -> 元index 3) をベース選択
        assertTrue(session.moveVertical(1, mixed, null));
        assertEquals(1, session.itemCursor());
        int invBase = session.selectableInventoryIndex(session.itemCursor(), mixed);
        assertEquals(3, invBase);
        assertEquals(CustomShop.Status.OK, session.confirmBase(invBase, mixed));
        // Step2 は armor(index 3) を除外した [drink, weapon, food] の3件
        List<Item> s2 = session.collectSelectableItems(mixed);
        assertEquals(3, s2.size());
        assertEquals(drink, s2.get(0));
        assertEquals(weapon, s2.get(1));
        assertEquals(food, s2.get(2));
        assertEquals(0, session.selectableInventoryIndex(0, mixed));
        assertEquals(1, session.selectableInventoryIndex(1, mixed));
        assertEquals(2, session.selectableInventoryIndex(2, mixed));

        // 0件案内文言が日英両言語で定義されていること
        for (Localization.Language lang : Localization.Language.values()) {
            Localization.setLanguage(lang);
            assertNotEquals("custom.base_empty", Localization.t("custom.base_empty"));
            assertNotEquals("custom.material_empty", Localization.t("custom.material_empty"));
        }
    }

    @Test
    public void customFlowStep2LabelIsShortenedAndFitsWithoutTruncation() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("ベースを選択", Localization.t("custom.flow_1"));
            assertEquals("混ぜる物を選択", Localization.t("custom.flow_2"));
            assertEquals("合成効果を選択", Localization.t("custom.flow_3"));
            assertEquals("付与効果を選択", Localization.t("custom.flow_4"));

            // 関連する案内文・台詞側の用語「くっつけるアイテム」は維持する（Issue #919）
            assertTrue(Localization.t("custom.step2_prompt").contains("くっつけるアイテム"));
            assertTrue(Localization.t("custom.step_material", "テスト").contains("くっつけるアイテム"));
            assertTrue(Localization.t("npc.dialog.custom_material").contains("くっつけるアイテム"));

            // 実際の魔改造パネル幅で全4ステップが省略されずに収まること（hudSmallFont相当の全角16px/文字で検証）
            float[] geom = MallOverlayRenderer.computeCustomShopPanelGeometry(0f, 0f, new float[4]);
            float panelW = geom[2];
            MallOverlayRenderer.TextWidthMeasurer jaSmallMeasurer = new MallOverlayRenderer.TextWidthMeasurer() {
                @Override
                public float measure(String text) {
                    return text == null ? 0f : text.length() * 16f;
                }
            };
            MallOverlayRenderer.CustomShopRenderCache jaCache = new MallOverlayRenderer.CustomShopRenderCache();
            jaCache.updateFlowchart(panelW, "-", "-", "-", "-", jaSmallMeasurer);
            String[] expectedJa = {
                    Localization.t("custom.flow_1"),
                    Localization.t("custom.flow_2"),
                    Localization.t("custom.flow_3"),
                    Localization.t("custom.flow_4")
            };
            for (int i = 0; i < 4; i++) {
                assertEquals("Step " + (i + 1) + " should not be truncated in JA",
                        expectedJa[i], jaCache.stepTitles[i]);
            }

            // 英語側も同様に省略されないこと
            Localization.setLanguage(Localization.Language.ENGLISH);
            MallOverlayRenderer.TextWidthMeasurer enSmallMeasurer = new MallOverlayRenderer.TextWidthMeasurer() {
                @Override
                public float measure(String text) {
                    return text == null ? 0f : text.length() * 10f;
                }
            };
            MallOverlayRenderer.CustomShopRenderCache enCache = new MallOverlayRenderer.CustomShopRenderCache();
            enCache.updateFlowchart(panelW, "-", "-", "-", "-", enSmallMeasurer);
            String[] expectedEn = {
                    Localization.t("custom.flow_1"),
                    Localization.t("custom.flow_2"),
                    Localization.t("custom.flow_3"),
                    Localization.t("custom.flow_4")
            };
            for (int i = 0; i < 4; i++) {
                assertEquals("Step " + (i + 1) + " should not be truncated in EN",
                        expectedEn[i], enCache.stepTitles[i]);
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
