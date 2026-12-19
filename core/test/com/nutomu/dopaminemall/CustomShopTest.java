package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/**
 * Issue #200（カスタム屋の即時化・改名・研磨剤廃止と魔改造の効果転移）の単体テスト。
 * 改名・預かり注文からの切り離し・研磨剤の出現/販売/わらしべ除外（既存互換維持）・
 * R連動手数料（500+R*10、タイムセール20%オフ）・効果転移（異種2種保持/同種上位残し/3種以上プレビュー選択）・
 * 強化値合計±1・上限超過の+5%/点（上限+15%）ボーナス変換およびシリアライズを検証する。
 */
public class CustomShopTest {

    /** 常に指定 int 値を返す決定論的 Random（nextInt(3) で 0→-1, 1→0, 2→+1 を制御）。 */
    private static final class FixedIntRandom extends Random {
        private final int value;

        FixedIntRandom(int value) {
            this.value = value;
        }

        @Override
        public int nextInt(int bound) {
            return Math.min(bound - 1, Math.max(0, value));
        }
    }

    @After
    public void restoreLanguage() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void repairShopIsRenamedToCustomShopAndDecoupledFromDepositOrder() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals("カスタム屋", DepositNpc.NpcKind.BLACKSMITH.label());
        assertFalse(DepositNpc.NpcKind.BLACKSMITH.label().contains("リペア"));
        assertFalse(DepositNpc.NpcKind.BLACKSMITH.description().contains("リペア"));
        assertFalse(Localization.t("npc.not_enhanceable").contains("リペア"));

        Localization.setLanguage(Localization.Language.ENGLISH);
        assertEquals("CUSTOM SHOP", DepositNpc.NpcKind.BLACKSMITH.label());

        // カスタム屋は預かり注文（DepositOrder）を受け付けない
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        inv.add(new Item(Item.Kind.FRYING_PAN, 0, 0));
        assertEquals(DepositNpc.ActionStatus.INVALID_ITEM,
                mgr.canDeposit(DepositNpc.NpcKind.BLACKSMITH, inv.get(0), 2000, FloorEvent.NONE));
        assertEquals(DepositNpc.ActionStatus.INVALID_ITEM,
                mgr.deposit(DepositNpc.NpcKind.BLACKSMITH, inv, 0, null, null,
                        2000, 3, FloorEvent.NONE, new Random(1L)).status);
        assertNull(mgr.getOrder(DepositNpc.NpcKind.BLACKSMITH));
    }

    @Test
    public void polishingAgentIsRemovedFromDropsVendingAndWarashibeButEnumRemains() {
        // 既存セーブ互換のため列挙定数自体は残る
        assertNotNull(Item.Kind.POLISHING_AGENT);
        assertNotNull(new Item(Item.Kind.POLISHING_AGENT, 0, 0));

        // 自販機メニューに含まれない
        for (ShopMenu.Entry entry : ShopMenu.entriesFor(ShopMenu.Kind.VENDING)) {
            assertNotEquals(Item.Kind.POLISHING_AGENT, entry.itemKind);
        }

        // 敵関連ドロップに含まれない
        for (Enemy.Kind ek : Enemy.Kind.values()) {
            assertNotEquals("POLISHING_AGENT must not be relatedDropKind for " + ek,
                    Item.Kind.POLISHING_AGENT, Item.relatedDropKind(ek));
        }

        // フロア抽選・消耗品抽選に出現しない
        Random rng = new Random(20261218L);
        for (int i = 0; i < 4000; i++) {
            int floor = 1 + (i % 90);
            assertNotEquals(Item.Kind.POLISHING_AGENT, Item.pickKind(rng, floor));
            assertNotEquals(Item.Kind.POLISHING_AGENT, Item.pickConsumableKind(rng, floor));
        }

        // わらしべ交換履歴にも出現しない
        for (int i = 0; i < 100; i++) {
            List<Item.Kind> chain = DepositNpc.generateWarashibeChain(Item.Kind.DRINK, 1 + (i % 80), rng);
            assertFalse(chain.contains(Item.Kind.POLISHING_AGENT));
        }
    }

    @Test
    public void customShopFeeFollowsRarityFormulaAndSaleDiscount() {
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0); // R0
        Item knife = new Item(Item.Kind.KITCHEN_KNIFE, 0, 0); // R48
        Item dumbbell = new Item(Item.Kind.DUMBBELL, 0, 0); // R80

        assertEquals(500, CustomShop.feeFor(umbrella, FloorEvent.NONE));
        assertEquals(980, CustomShop.feeFor(knife, FloorEvent.NONE));
        assertEquals(1300, CustomShop.feeFor(dumbbell, FloorEvent.NONE));

        // タイムセール20%オフ
        assertEquals(400, CustomShop.feeFor(umbrella, FloorEvent.SALE));
        assertEquals(784, CustomShop.feeFor(knife, FloorEvent.SALE));
        assertEquals(1040, CustomShop.feeFor(dumbbell, FloorEvent.SALE));
    }

    @Test
    public void effectTransferMergesDistinctEffectsUpgradesSameCritAndOffersChoicesOverTwo() {
        // 同種クリティカル（包丁R48 vs ダンベルR80）は強い方（R80）が残り、ダンベルの天体特効も統合される
        Item knife = new Item(Item.Kind.KITCHEN_KNIFE, 0, 0); // CRIT:48
        Item dumbbell = new Item(Item.Kind.DUMBBELL, 0, 0);  // CRIT:80, SLAYER:CELESTIAL
        List<ItemEffect> merged = CustomShop.mergeEffectCandidates(knife, dumbbell);
        assertEquals(2, merged.size());
        assertEquals(ItemEffect.crit(80), merged.get(0));
        assertEquals(ItemEffect.slayer(Enemy.Category.CELESTIAL), merged.get(1));

        // 異種3効果（傘: DOUBLE_ATTACK + ダンベル: CRIT:80, SLAYER:CELESTIAL）→ プレビューで C(3,2)=3択を選べる
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        CustomShop.Preview prev = CustomShop.preview(umbrella, dumbbell, FloorEvent.NONE);
        assertNotNull(prev);
        assertEquals(3, prev.candidates.size());
        assertEquals(3, prev.effectChoices.size());
        for (List<ItemEffect> choice : prev.effectChoices) {
            assertEquals(2, choice.size());
        }

        // 2番目の選択肢（DOUBLE_ATTACK + SLAYER:CELESTIAL）を選んで即時実行
        List<Item> inv = new ArrayList<Item>();
        inv.add(umbrella);
        inv.add(dumbbell);
        CustomShop.Result res = CustomShop.execute(
                inv, 0, 1, 1, umbrella, null, 1000, FloorEvent.NONE, new FixedIntRandom(1));
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals(500, res.feePaid);
        assertEquals(1, inv.size()); // 素材のダンベルが消費され、ベースの傘のみ残る
        assertSame(umbrella, inv.get(0));
        assertEquals(2, umbrella.effects.size());
        assertTrue(umbrella.hasDoubleAttack());
        assertTrue(umbrella.hasSlayerAgainst(Enemy.Category.CELESTIAL));
        assertEquals(0.0, umbrella.critChance(), 1e-6);
    }

    @Test
    public void enhanceSumsWithRandomVarianceAndConvertsOverflowToComboBonusCap15() {
        // ベース+3、素材+3 → 合計6、delta=+1 で生値7 → 上限5にクランプ＆超過2点＝+10%ボーナス（Issue #222: 上限+5）
        Item base = new Item(Item.Kind.FRYING_PAN, 0, 0);
        base.enhanceLevel = 3;
        Item mat1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        mat1.enhanceLevel = 3;
        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(mat1);

        CustomShop.Preview prev = CustomShop.preview(base, mat1, FloorEvent.NONE);
        assertNotNull(prev);
        assertTrue(prev.canOverflow);

        CustomShop.Result res1 = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(2)); // delta=+1
        assertEquals(CustomShop.Status.OK, res1.status);
        assertEquals(Item.MAX_ENHANCE, base.enhanceLevel);
        assertEquals(2, res1.overflowPoints);
        assertEquals(10, res1.addedComboBonusPercent);
        assertEquals(10, base.comboBonusPercent);
        // フライパン（客系特効）へ傘の2回攻撃が転移し、WeaponCombat.perHitAttack で0.625係数が効く
        assertTrue(base.hasDoubleAttack());
        assertTrue(base.hasSlayerAgainst(Enemy.Category.CUSTOMER));
        assertEquals(6.25, WeaponCombat.perHitAttack(10.0, base), 1e-6);

        // さらに+3素材で超過させても上限+15%でキャップされる
        Item mat2 = new Item(Item.Kind.BAT, 0, 0);
        mat2.enhanceLevel = 3;
        inv.add(mat2);
        CustomShop.Result res2 = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(2)); // sum=6, raw=7, overflow=4
        assertEquals(CustomShop.Status.OK, res2.status);
        assertEquals(Item.MAX_ENHANCE, base.enhanceLevel);
        assertEquals(5, res2.addedComboBonusPercent);
        assertEquals(CustomShop.MAX_OVERFLOW_BONUS_PERCENT, base.comboBonusPercent);

        // GameStateSerializer に comboBonus が出力される
        GameStateSerializer serializer = new GameStateSerializer();
        GameStateSerializer.Snapshot s = new GameStateSerializer.Snapshot();
        s.buildVersion = "test";
        s.subScreen = "none";
        s.inventory = Collections.singletonList(base);
        s.equippedWeapon = base;
        String json = serializer.serialize(s);
        assertTrue(json.contains("\"comboBonus\":15"));
    }

    @Test
    public void nonEquipmentMaterialIsConsumedByOneUnitAndValidationRejectsInvalidCases() {
        Item armor = new Item(Item.Kind.COAT, 0, 0);
        armor.enhanceLevel = 0;
        Item darts = new Item(Item.Kind.DARTS, 0, 0, 3);
        List<Item> inv = new ArrayList<Item>();
        inv.add(armor);
        inv.add(darts);

        // 束アイテムを素材にすると1個だけ消費され残り2個残る。sum=0, delta=-1 は下限0にクランプ
        CustomShop.Result res = CustomShop.execute(
                inv, 0, 1, 0, null, armor, 2000, FloorEvent.NONE, new FixedIntRandom(0)); // delta=-1
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals(0, armor.enhanceLevel);
        assertEquals(2, inv.size());
        assertEquals(2, darts.count);

        // バリデーション：消耗品ベース不可、同一アイテム不可、所持金不足不可
        assertEquals(CustomShop.Status.INVALID_BASE,
                CustomShop.execute(inv, 1, 0, 0, null, null, 2000, FloorEvent.NONE, new FixedIntRandom(1)).status);
        assertEquals(CustomShop.Status.SAME_ITEM,
                CustomShop.execute(inv, 0, 0, 0, null, null, 2000, FloorEvent.NONE, new FixedIntRandom(1)).status);
        assertEquals(CustomShop.Status.INSUFFICIENT_GOLD,
                CustomShop.execute(inv, 0, 1, 0, null, null, 100, FloorEvent.NONE, new FixedIntRandom(1)).status);
    }

    @Test
    public void repairRestoresNegativeEnhanceToZeroWithProportionalFee() {
        Item degraded = new Item(Item.Kind.FRYING_PAN, 0, 0);
        degraded.enhanceLevel = -3;
        assertTrue(CustomShop.isRepairable(degraded));
        assertEquals(450, CustomShop.repairFeeFor(degraded, FloorEvent.NONE));
        assertEquals(360, CustomShop.repairFeeFor(degraded, FloorEvent.SALE));

        // 所持金不足ならエラーで強化値は変わらない
        CustomShop.RepairResult failGold = CustomShop.repair(degraded, 200, FloorEvent.NONE);
        assertEquals(CustomShop.Status.INSUFFICIENT_GOLD, failGold.status);
        assertEquals(-3, degraded.enhanceLevel);

        // 修理成功で 0 に戻る（プラスにはしない）
        CustomShop.RepairResult ok = CustomShop.repair(degraded, 500, FloorEvent.NONE);
        assertEquals(CustomShop.Status.OK, ok.status);
        assertEquals(-3, ok.beforeEnhance);
        assertEquals(0, ok.afterEnhance);
        assertEquals(450, ok.feePaid);
        assertEquals(0, degraded.enhanceLevel);

        // 0 以上は修理不要
        assertFalse(CustomShop.isRepairable(degraded));
        assertEquals(CustomShop.Status.NOT_NEEDED,
                CustomShop.repair(degraded, 500, FloorEvent.NONE).status);
        // 消耗品は対象外
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        assertEquals(CustomShop.Status.INVALID_BASE,
                CustomShop.repair(drink, 500, FloorEvent.NONE).status);
    }

    @Test
    public void negativeSumCustomizingClampsToMinEnhanceMinusFive() {
        Item base = new Item(Item.Kind.UMBRELLA, 0, 0);
        base.enhanceLevel = -5;
        Item mat = new Item(Item.Kind.ONIGIRI, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(mat);

        CustomShop.Preview prev = CustomShop.preview(base, mat, FloorEvent.NONE);
        assertNotNull(prev);
        assertEquals(-5, prev.minResultEnhance);
        assertEquals(-4, prev.maxResultEnhance);

        CustomShop.Result res = CustomShop.execute(
                inv, 0, 1, 0, base, null, 1000, FloorEvent.NONE, new FixedIntRandom(0)); // delta=-1
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals(Item.MIN_ENHANCE, base.enhanceLevel);
    }

    @Test
    public void baseRowSelectableIncludesRepairOnlyDegradedEquipment() {
        Item degraded = new Item(Item.Kind.UMBRELLA, 0, 0);
        degraded.enhanceLevel = -2; // 修理費 300円（セール 240円）、魔改造費 500円

        // 所持1個のみでも修理費が足りれば操作可能（グレーアウトしない）
        assertTrue(CustomShop.isBaseRowSelectable(degraded, 1, 300, FloorEvent.NONE));
        assertFalse(CustomShop.isBaseRowSelectable(degraded, 1, 250, FloorEvent.NONE));
        assertTrue(CustomShop.isBaseRowSelectable(degraded, 1, 240, FloorEvent.SALE));

        // 所持2個以上でも魔改造費不足・修理費充足なら操作可能
        assertTrue(CustomShop.isBaseRowSelectable(degraded, 2, 300, FloorEvent.NONE));

        // 強化値0の通常装備は魔改造条件のみ
        Item clean = new Item(Item.Kind.UMBRELLA, 0, 0);
        assertFalse(CustomShop.isBaseRowSelectable(clean, 1, 1000, FloorEvent.NONE));
        assertFalse(CustomShop.isBaseRowSelectable(clean, 2, 499, FloorEvent.NONE));
        assertTrue(CustomShop.isBaseRowSelectable(clean, 2, 500, FloorEvent.NONE));

        // 消耗品は常に不可
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        assertFalse(CustomShop.isBaseRowSelectable(drink, 2, 2000, FloorEvent.NONE));
    }

    @Test
    public void equippedItemsAppearInMenuAndSupportRepairOnlyBaseKeepAndMaterialUnequip() {
        // 予備なし（inventory空）でも装備中のマイナス強化武器が候補に出て修理できる（Issue #235）
        Item eqWpn = new Item(Item.Kind.UMBRELLA, 0, 0);
        eqWpn.enhanceLevel = -3;
        List<Item> emptyInv = new ArrayList<Item>();
        List<Item> repairMenu = DepositNpc.buildMenuItems(emptyInv, eqWpn, null);
        assertEquals(1, repairMenu.size());
        assertEquals(eqWpn, repairMenu.get(0));
        assertTrue(CustomShop.isBaseRowSelectable(eqWpn, repairMenu.size(), 500, FloorEvent.NONE));
        CustomShop.RepairResult rep = CustomShop.repair(repairMenu.get(0), 500, FloorEvent.NONE);
        assertEquals(CustomShop.Status.OK, rep.status);
        assertEquals(0, eqWpn.enhanceLevel);

        // ベースに装備中武器・素材にインベントリアイテムを選んだ場合：装備中は維持され素材のみinventoryから消費
        Item eqArm = new Item(Item.Kind.JACKET, 0, 0);
        Item mat = new Item(Item.Kind.DRINK, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(mat);
        List<Item> menu = DepositNpc.buildMenuItems(inv, eqWpn, eqArm);
        assertEquals(3, menu.size());
        assertEquals(eqWpn, menu.get(0));
        assertEquals(eqArm, menu.get(1));
        assertEquals(mat, menu.get(2));
        CustomShop.Result baseRes = CustomShop.execute(
                menu, 0, 2, 0, eqWpn, eqArm, 5000, FloorEvent.NONE, new Random(1L));
        assertEquals(CustomShop.Status.OK, baseRes.status);
        assertFalse(baseRes.unequippedWeapon);
        assertFalse(baseRes.unequippedArmor);
        assertFalse(DepositNpc.containsIdentity(menu, mat));
        assertTrue(DepositNpc.removeByIdentity(inv, mat));
        assertTrue(inv.isEmpty());

        // 素材に装備中武器を選んだ場合：unequippedWeapon=true で装備解除、インベントリ側ベースは残る
        Item bagWpn = new Item(Item.Kind.UMBRELLA, 0, 0);
        inv.add(bagWpn);
        List<Item> menu2 = DepositNpc.buildMenuItems(inv, eqWpn, eqArm);
        CustomShop.Result matRes = CustomShop.execute(
                menu2, 2, 0, 0, eqWpn, eqArm, 5000, FloorEvent.NONE, new Random(2L));
        assertEquals(CustomShop.Status.OK, matRes.status);
        assertTrue(matRes.unequippedWeapon);
        assertFalse(matRes.unequippedArmor);
        assertEquals(1, inv.size());
        assertEquals(bagWpn, inv.get(0));

        // 預かりNPCに装備中防具を預けた場合：unequippedArmor=true で装備解除、inventoryは影響なし
        DepositNpc npcs = new DepositNpc();
        List<Item> menu3 = DepositNpc.buildMenuItems(inv, null, eqArm);
        DepositNpc.DepositResult depRes = npcs.deposit(
                DepositNpc.NpcKind.TRADER, menu3, 0, null, eqArm,
                5000, 3, FloorEvent.NONE, new Random(3L));
        assertEquals(DepositNpc.ActionStatus.OK, depRes.status);
        assertTrue(depRes.unequippedArmor);
        assertFalse(depRes.unequippedWeapon);
        assertEquals(1, inv.size());

        // 持ち物24件＋装備2件＝最大26件でも表示ウィンドウ内に収まる
        List<Item> fullInv = new ArrayList<Item>();
        for (int i = 0; i < MallScreen.MAX_INVENTORY; i++) {
            fullInv.add(new Item(Item.Kind.DRINK, 0, 0));
        }
        List<Item> maxMenu = DepositNpc.buildMenuItems(fullInv, eqWpn, eqArm);
        assertEquals(MallScreen.MAX_INVENTORY + 2, maxMenu.size());
        for (int c = 0; c < maxMenu.size(); c++) {
            int start = MallOverlayRenderer.npcDepositWindowStart(c, maxMenu.size());
            assertTrue(c >= start);
            assertTrue(c < start + MallOverlayRenderer.NPC_DEPOSIT_MAX_ROWS);
        }
    }
}
