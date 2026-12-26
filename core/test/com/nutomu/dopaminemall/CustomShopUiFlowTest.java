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
        mat.effects.add(ItemEffect.doubleAttack());

        Item food = new Item(Item.Kind.ONIGIRI, 0, 0);
        List<Item> items = Arrays.asList(food, base, mat);

        CustomShopSession session = new CustomShopSession();
        session.enterCustomize(items);
        assertEquals(CustomShopSession.Screen.STEP1_BASE, session.screen());
        assertEquals("最初の装備候補へ初期カーソルが合うこと", 1, session.itemCursor());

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
        assertEquals(2, session.itemCursor());
        assertTrue(session.back(items));
        assertEquals(CustomShopSession.Screen.STEP1_BASE, session.screen());
        assertEquals(1, session.itemCursor());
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
                    ItemEffect.doubleAttack()
            };
            for (ItemEffect fx : sampleEffects) {
                String desc = fx.description();
                assertFalse("ItemEffect desc blank for " + fx, desc.trim().isEmpty());
                assertFalse("ItemEffect desc fell back to key for " + fx, desc.startsWith("effect."));
            }
        }
    }
}
