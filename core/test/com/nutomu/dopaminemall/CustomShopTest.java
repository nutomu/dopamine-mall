package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/**
 * Issue #200 / #201 / #222 / #492（カスタム屋の即時化・改名・研磨剤廃止・魔改造仕様刷新）の単体テスト。
 * 改名・預かり注文からの切り離し・研磨剤の出現/販売/わらしべ除外（既存互換維持）・
 * R連動手数料（500+R*10、タイムセール20%オフ）・付与効果選抜（min(候補数, 2)件ちょうど・ベース優先初期選択）・
 * 同種装備のみ強化＋内部係数ボーナス（1〜10倍）・上限+10と超過ボーナス変換（+5%/点・上限+15%）・
 * +10ベース選択可否・用語統一およびシリアライズを検証する。
 */
public class CustomShopTest {

    /** 常に指定 int 値を返す決定論的 Random（nextInt(1000) のロール値を直接制御）。 */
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

        // 異種3効果（傘: ATTACK_UP:1 + ダンベル: CRIT:80, SLAYER:CELESTIAL）→ プレビューで C(3,2)=3択を選べる
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        assertFalse(CustomShop.isCustomized(umbrella));
        CustomShop.Preview prev = CustomShop.preview(umbrella, dumbbell, FloorEvent.NONE);
        assertNotNull(prev);
        assertFalse(prev.sameEquipment);
        assertEquals(0, prev.guaranteedEnhanceGain);
        assertEquals(3, prev.candidates.size());
        assertEquals(3, prev.effectChoices.size());
        for (List<ItemEffect> choice : prev.effectChoices) {
            assertEquals(2, choice.size());
        }

        // 2番目の選択肢（ATTACK_UP:1 + SLAYER:CELESTIAL）を選んで即時実行
        List<Item> inv = new ArrayList<Item>();
        inv.add(umbrella);
        inv.add(dumbbell);
        CustomShop.Result res = CustomShop.execute(
                inv, 0, 1, 1, umbrella, null, 1000, FloorEvent.NONE, new FixedIntRandom(0));
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals(500, res.feePaid);
        assertEquals(1, inv.size()); // くっつけるアイテムのダンベルが消費され、ベースの傘のみ残る
        assertSame(umbrella, inv.get(0));
        assertTrue(CustomShop.isCustomized(umbrella));
        assertEquals(2, umbrella.effects.size());
        assertEquals(10, umbrella.attackUpPercent());
        assertTrue(umbrella.hasSlayerAgainst(Enemy.Category.CELESTIAL));
        assertEquals(0.0, umbrella.critChance(), 1e-6);
    }

    @Test
    public void onlySameEquipmentEnhancesAndDifferentItemPreservesEnhanceLevel() {
        // 異なるアイテム（フライパン+3 + 傘+4）では強化値は維持される（+3のまま）
        Item base = new Item(Item.Kind.FRYING_PAN, 0, 0);
        base.enhanceLevel = 3;
        Item diffMat = new Item(Item.Kind.UMBRELLA, 0, 0);
        diffMat.enhanceLevel = 4;
        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(diffMat);

        CustomShop.Preview diffPrev = CustomShop.preview(base, diffMat, FloorEvent.NONE);
        assertNotNull(diffPrev);
        assertFalse(diffPrev.sameEquipment);
        assertEquals(0, diffPrev.guaranteedEnhanceGain);
        assertEquals(3, diffPrev.guaranteedResultEnhance);
        assertEquals(0, diffPrev.guaranteedOverflowPoints);
        assertFalse(diffPrev.canOverflow);

        // ロールが10倍相当(999)でも異種アイテムでは強化値が上がらない
        CustomShop.Result diffRes = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(999));
        assertEquals(CustomShop.Status.OK, diffRes.status);
        assertFalse(diffRes.sameEquipment);
        assertEquals(3, base.enhanceLevel);
        assertEquals(0, diffRes.enhanceGain);
        assertEquals(1, diffRes.enhanceMultiplier);
        assertEquals(CustomShop.EnhanceBonusTier.NONE, diffRes.enhanceBonusTier);
        assertEquals(0, diffRes.overflowPoints);
        // 付与効果の転移は異種でも正常に機能する
        assertEquals(10, base.attackUpPercent());
        assertTrue(base.hasSlayerAgainst(Enemy.Category.CUSTOMER));
        assertEquals(10.0, WeaponCombat.perHitAttack(10.0, base), 1e-6);

        // 同じ装備（同一 Item.Kind、強化値・効果違い）なら強化値が上がる
        Item sameMat = new Item(Item.Kind.FRYING_PAN, 0, 0);
        sameMat.enhanceLevel = 2;
        sameMat.effects.clear();
        inv.add(sameMat);
        CustomShop.Preview samePrev = CustomShop.preview(base, sameMat, FloorEvent.NONE);
        assertNotNull(samePrev);
        assertTrue(samePrev.sameEquipment);
        assertEquals(2, samePrev.guaranteedEnhanceGain);
        assertEquals(5, samePrev.guaranteedResultEnhance);

        CustomShop.Result sameRes = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)); // 1倍
        assertEquals(CustomShop.Status.OK, sameRes.status);
        assertTrue(sameRes.sameEquipment);
        assertEquals(1, sameRes.enhanceMultiplier);
        assertEquals(2, sameRes.enhanceGain);
        assertEquals(5, base.enhanceLevel);
        assertEquals(CustomShop.EnhanceBonusTier.NONE, sameRes.enhanceBonusTier);
    }

    @Test
    public void sameEquipmentWithZeroOrNegativeMaterialGuaranteesPlusOneWithoutBonus() {
        // くっつける側が 0 でも最低 +1 保証、ロール999でも係数ボーナスは発動しない
        Item base = new Item(Item.Kind.BAT, 0, 0);
        base.enhanceLevel = 2;
        Item zeroMat = new Item(Item.Kind.BAT, 0, 0);
        zeroMat.enhanceLevel = 0;
        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(zeroMat);

        CustomShop.Preview prevZero = CustomShop.preview(base, zeroMat, FloorEvent.NONE);
        assertNotNull(prevZero);
        assertEquals(1, prevZero.guaranteedEnhanceGain);
        assertEquals(3, prevZero.guaranteedResultEnhance);

        CustomShop.Result resZero = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(999));
        assertEquals(CustomShop.Status.OK, resZero.status);
        assertEquals(3, base.enhanceLevel);
        assertEquals(1, resZero.enhanceGain);
        assertEquals(1, resZero.enhanceMultiplier);
        assertEquals(CustomShop.EnhanceBonusTier.NONE, resZero.enhanceBonusTier);

        // くっつける側がマイナス（-3）でも最低 +1 保証、係数ボーナスは発動しない
        Item negMat = new Item(Item.Kind.BAT, 0, 0);
        negMat.enhanceLevel = -3;
        inv.add(negMat);
        CustomShop.Preview prevNeg = CustomShop.preview(base, negMat, FloorEvent.NONE);
        assertNotNull(prevNeg);
        assertEquals(1, prevNeg.guaranteedEnhanceGain);
        assertEquals(4, prevNeg.guaranteedResultEnhance);

        CustomShop.Result resNeg = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(999));
        assertEquals(CustomShop.Status.OK, resNeg.status);
        assertEquals(4, base.enhanceLevel);
        assertEquals(1, resNeg.enhanceGain);
        assertEquals(1, resNeg.enhanceMultiplier);
        assertEquals(CustomShop.EnhanceBonusTier.NONE, resNeg.enhanceBonusTier);
    }

    @Test
    public void multiplierRollDistributionAndBonusTiersMatchSpec() {
        // 境界値チェック：1倍(0..799), 2倍(800..899), 3倍(900..949), 4倍(950..979), 5倍(980..998), 10倍(999)
        assertEquals(1, CustomShop.multiplierForRoll(0));
        assertEquals(1, CustomShop.multiplierForRoll(799));
        assertEquals(2, CustomShop.multiplierForRoll(800));
        assertEquals(2, CustomShop.multiplierForRoll(899));
        assertEquals(3, CustomShop.multiplierForRoll(900));
        assertEquals(3, CustomShop.multiplierForRoll(949));
        assertEquals(4, CustomShop.multiplierForRoll(950));
        assertEquals(4, CustomShop.multiplierForRoll(979));
        assertEquals(5, CustomShop.multiplierForRoll(980));
        assertEquals(5, CustomShop.multiplierForRoll(998));
        assertEquals(10, CustomShop.multiplierForRoll(999));

        // 1000通り全件の件数検証
        int c1 = 0, c2 = 0, c3 = 0, c4 = 0, c5 = 0, c10 = 0;
        for (int r = 0; r < CustomShop.BONUS_ROLL_SCALE; r++) {
            int m = CustomShop.multiplierForRoll(r);
            if (m == 1) c1++;
            else if (m == 2) c2++;
            else if (m == 3) c3++;
            else if (m == 4) c4++;
            else if (m == 5) c5++;
            else if (m == 10) c10++;
            else fail("Unexpected multiplier: " + m);
        }
        assertEquals(800, c1);
        assertEquals(100, c2);
        assertEquals(50, c3);
        assertEquals(30, c4);
        assertEquals(19, c5);
        assertEquals(1, c10);

        // 台詞段階マッピング
        assertEquals(CustomShop.EnhanceBonusTier.NONE, CustomShop.bonusTierForMultiplier(1));
        assertEquals(CustomShop.EnhanceBonusTier.GOOD, CustomShop.bonusTierForMultiplier(2));
        assertEquals(CustomShop.EnhanceBonusTier.GOOD, CustomShop.bonusTierForMultiplier(3));
        assertEquals(CustomShop.EnhanceBonusTier.GOOD, CustomShop.bonusTierForMultiplier(4));
        assertEquals(CustomShop.EnhanceBonusTier.GREAT, CustomShop.bonusTierForMultiplier(5));
        assertEquals(CustomShop.EnhanceBonusTier.MIRACLE, CustomShop.bonusTierForMultiplier(10));

        // 実際に2倍・5倍・10倍を発生させた結果検証
        Item base2 = new Item(Item.Kind.UMBRELLA, 0, 0);
        base2.enhanceLevel = 1;
        Item mat2 = new Item(Item.Kind.UMBRELLA, 0, 0);
        mat2.enhanceLevel = 2;
        List<Item> inv2 = new ArrayList<Item>();
        inv2.add(base2);
        inv2.add(mat2);
        CustomShop.Result r2 = CustomShop.execute(
                inv2, 0, 1, 0, base2, null, 2000, FloorEvent.NONE, new FixedIntRandom(800)); // 2倍
        assertEquals(CustomShop.Status.OK, r2.status);
        assertEquals(2, r2.enhanceMultiplier);
        assertEquals(4, r2.enhanceGain);
        assertEquals(5, base2.enhanceLevel);
        assertEquals(CustomShop.EnhanceBonusTier.GOOD, r2.enhanceBonusTier);

        Item base5 = new Item(Item.Kind.UMBRELLA, 0, 0);
        base5.enhanceLevel = 0;
        Item mat5 = new Item(Item.Kind.UMBRELLA, 0, 0);
        mat5.enhanceLevel = 2;
        List<Item> inv5 = new ArrayList<Item>();
        inv5.add(base5);
        inv5.add(mat5);
        CustomShop.Result r5 = CustomShop.execute(
                inv5, 0, 1, 0, base5, null, 2000, FloorEvent.NONE, new FixedIntRandom(980)); // 5倍 -> +10
        assertEquals(CustomShop.Status.OK, r5.status);
        assertEquals(5, r5.enhanceMultiplier);
        assertEquals(10, r5.enhanceGain);
        assertEquals(10, base5.enhanceLevel);
        assertEquals(0, r5.overflowPoints);
        assertEquals(CustomShop.EnhanceBonusTier.GREAT, r5.enhanceBonusTier);

        Item base10 = new Item(Item.Kind.UMBRELLA, 0, 0);
        base10.enhanceLevel = 2;
        Item mat10 = new Item(Item.Kind.UMBRELLA, 0, 0);
        mat10.enhanceLevel = 1;
        List<Item> inv10 = new ArrayList<Item>();
        inv10.add(base10);
        inv10.add(mat10);
        CustomShop.Result r10 = CustomShop.execute(
                inv10, 0, 1, 0, base10, null, 2000, FloorEvent.NONE, new FixedIntRandom(999)); // 10倍 -> +10 => raw 12 -> +10 & 超過2(+10%)
        assertEquals(CustomShop.Status.OK, r10.status);
        assertEquals(10, r10.enhanceMultiplier);
        assertEquals(10, r10.enhanceGain);
        assertEquals(Item.MAX_ENHANCE, base10.enhanceLevel);
        assertEquals(2, r10.overflowPoints);
        assertEquals(10, r10.addedComboBonusPercent);
        assertEquals(10, base10.comboBonusPercent);
        assertEquals(CustomShop.EnhanceBonusTier.MIRACLE, r10.enhanceBonusTier);
    }

    @Test
    public void enhanceOverflowCoversPlus9CrossingAlreadyPlus10AndAlreadyMaxBonus15() {
        assertEquals(10, Item.MAX_ENHANCE);

        // ケース1: +9 から上限 +10 を跨ぐ（+9 + 同種+2、1倍 → 生値11 → +10 & 超過1点=+5%）
        Item base = new Item(Item.Kind.FRYING_PAN, 0, 0);
        base.enhanceLevel = 9;
        Item matCross = new Item(Item.Kind.FRYING_PAN, 0, 0);
        matCross.enhanceLevel = 2;
        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(matCross);

        CustomShop.Preview prevCross = CustomShop.preview(base, matCross, FloorEvent.NONE);
        assertNotNull(prevCross);
        assertTrue(prevCross.canOverflow);
        assertEquals(10, prevCross.guaranteedResultEnhance);
        assertEquals(1, prevCross.guaranteedOverflowPoints);

        CustomShop.Result resCross = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)); // 1倍
        assertEquals(CustomShop.Status.OK, resCross.status);
        assertEquals(Item.MAX_ENHANCE, base.enhanceLevel);
        assertEquals(1, resCross.overflowPoints);
        assertEquals(5, resCross.addedComboBonusPercent);
        assertEquals(5, base.comboBonusPercent);

        // ケース2: ベースが既に +10 の場合でもベース選択でき、同種装備で超過分が発動率ボーナスへ変換される
        assertTrue(CustomShop.isEligibleBase(base));
        assertTrue(CustomShop.isBaseRowSelectable(base, 2, 2000, FloorEvent.NONE));
        Item matAtMax = new Item(Item.Kind.FRYING_PAN, 0, 0);
        matAtMax.enhanceLevel = 2;
        inv.add(matAtMax);
        CustomShop.Result resAtMax = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)); // 1倍 -> 生値12 -> 超過2点=+10% -> 合計15%
        assertEquals(CustomShop.Status.OK, resAtMax.status);
        assertEquals(Item.MAX_ENHANCE, base.enhanceLevel);
        assertEquals(2, resAtMax.overflowPoints);
        assertEquals(10, resAtMax.addedComboBonusPercent);
        assertEquals(CustomShop.MAX_OVERFLOW_BONUS_PERCENT, base.comboBonusPercent);

        // ケース3: 合成効果の発動率ボーナスが既に最大 (+15%) の場合、さらに超過しても+15%でキャップされる
        Item matCap = new Item(Item.Kind.FRYING_PAN, 0, 0);
        matCap.enhanceLevel = 3;
        inv.add(matCap);
        CustomShop.Result resCap = CustomShop.execute(
                inv, 0, 1, 0, base, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)); // 超過3点
        assertEquals(CustomShop.Status.OK, resCap.status);
        assertEquals(Item.MAX_ENHANCE, base.enhanceLevel);
        assertEquals(3, resCap.overflowPoints);
        assertEquals(0, resCap.addedComboBonusPercent);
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
    public void effectSelectionRuleRequiresExactMinOfCandidatesAndTwoWithBasePriority() {
        // 決定条件の境界テスト
        assertEquals(0, CustomShop.requiredEffectSelectionCount(0));
        assertEquals(1, CustomShop.requiredEffectSelectionCount(1));
        assertEquals(2, CustomShop.requiredEffectSelectionCount(2));
        assertEquals(2, CustomShop.requiredEffectSelectionCount(3));
        assertEquals(2, CustomShop.requiredEffectSelectionCount(4));

        assertTrue(CustomShop.isEffectSelectionValid(0, 0));
        assertFalse(CustomShop.isEffectSelectionValid(0, 1));
        assertTrue(CustomShop.isEffectSelectionValid(1, 1));
        assertFalse(CustomShop.isEffectSelectionValid(1, 0));
        assertTrue(CustomShop.isEffectSelectionValid(2, 2));
        assertFalse(CustomShop.isEffectSelectionValid(2, 1));
        assertTrue(CustomShop.isEffectSelectionValid(3, 2));
        assertFalse(CustomShop.isEffectSelectionValid(3, 1));
        assertFalse(CustomShop.isEffectSelectionValid(3, 3));
        assertTrue(CustomShop.isEffectSelectionValid(4, 2));
        assertFalse(CustomShop.isEffectSelectionValid(4, 1));

        // 0件: 効果なし防具同士 → 初期選択空・そのまま決定可
        Item coat1 = new Item(Item.Kind.COAT, 0, 0);
        Item coat2 = new Item(Item.Kind.JACKET, 0, 0);
        List<CustomShop.EffectCandidate> c0 = CustomShop.buildEffectCandidates(coat1, coat2);
        assertEquals(0, c0.size());
        assertEquals(0, CustomShop.initialEffectSelection(c0).length);
        List<Item> inv0 = new ArrayList<Item>();
        inv0.add(coat1);
        inv0.add(coat2);
        assertEquals(CustomShop.Status.OK,
                CustomShop.executeWithSelectedEffects(inv0, 0, 1, new boolean[0], true,
                        null, coat1, 2000, FloorEvent.NONE, new FixedIntRandom(0)).status);

        // 1件: 傘（ATTACK_UP:1）+ 効果なしアイテム → 初期選択 [true]、[false]は拒否
        Item umb1 = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item drink1 = new Item(Item.Kind.DRINK, 0, 0);
        List<CustomShop.EffectCandidate> c1 = CustomShop.buildEffectCandidates(umb1, drink1);
        assertEquals(1, c1.size());
        assertTrue(c1.get(0).fromBase);
        assertArrayEquals(new boolean[]{true}, CustomShop.initialEffectSelection(c1));
        List<Item> inv1 = new ArrayList<Item>();
        inv1.add(umb1);
        inv1.add(drink1);
        assertEquals(CustomShop.Status.INVALID_CHOICE,
                CustomShop.executeWithSelectedEffects(inv1, 0, 1, new boolean[]{false}, true,
                        umb1, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)).status);
        assertEquals(CustomShop.Status.OK,
                CustomShop.executeWithSelectedEffects(inv1, 0, 1, new boolean[]{true}, true,
                        umb1, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)).status);

        // 3件以上: ベース2効果（フライパン改造済み: CUSTOMER特効 + DOUBLE_ATTACK）＋くっつける装備2効果（ダンベル: CRIT80 + CELESTIAL特効）= 4件
        // 初期選択はベース優先で先頭2件 [true, true, false, false]
        Item base4 = new Item(Item.Kind.FRYING_PAN, 0, 0);
        base4.effects.add(ItemEffect.doubleAttack());
        Item mat4 = new Item(Item.Kind.DUMBBELL, 0, 0);
        List<CustomShop.EffectCandidate> c4 = CustomShop.buildEffectCandidates(base4, mat4);
        assertEquals(4, c4.size());
        assertTrue(c4.get(0).fromBase);
        assertTrue(c4.get(1).fromBase);
        assertFalse(c4.get(2).fromBase);
        assertFalse(c4.get(3).fromBase);
        assertArrayEquals(new boolean[]{true, true, false, false}, CustomShop.initialEffectSelection(c4));

        List<Item> inv4 = new ArrayList<Item>();
        inv4.add(base4);
        inv4.add(mat4);
        // 1件選択や3件選択は決定不可
        assertEquals(CustomShop.Status.INVALID_CHOICE,
                CustomShop.executeWithSelectedEffects(inv4, 0, 1, new boolean[]{true, false, false, false}, true,
                        base4, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)).status);
        assertEquals(CustomShop.Status.INVALID_CHOICE,
                CustomShop.executeWithSelectedEffects(inv4, 0, 1, new boolean[]{true, true, true, false}, true,
                        base4, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)).status);
        // ちょうど2件選択（ベース1＋くっつける側1）で成功
        CustomShop.Result res4 = CustomShop.executeWithSelectedEffects(
                inv4, 0, 1, new boolean[]{false, true, true, false}, true,
                base4, null, 2000, FloorEvent.NONE, new FixedIntRandom(0));
        assertEquals(CustomShop.Status.OK, res4.status);
        assertEquals(2, base4.effects.size());
        assertTrue(base4.hasDoubleAttack());
        assertTrue(base4.critChance() > 0.0);
    }

    @Test
    public void localizationUnifiesCustomShopTerminology() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertTrue(Localization.t("custom.preview_combo", "吸血", 18).contains("合成効果"));
        assertTrue(Localization.t("custom.preview_combo_replace", "吸血", 18, "高揚", 15).contains("合成効果"));
        assertTrue(Localization.t("custom.preview_combo_keep", "吸血", 18, "高揚", 15).contains("合成効果"));
        assertTrue(Localization.t("custom.choice_hint").contains("付与効果"));
        assertTrue(Localization.t("custom.step_preview", "傘", "傘").contains("付与効果"));
        assertTrue(Localization.t("custom.step_material", "傘").contains("くっつけるアイテム"));
        assertTrue(Localization.t("custom.need_two_items").contains("くっつけるアイテム"));
        assertTrue(Localization.t("custom.same_item").contains("くっつけるアイテム"));
        assertTrue(Localization.t("custom.tag_customized").contains("魔改造済"));
    }

    @Test
    public void nonEquipmentMaterialIsConsumedByOneUnitAndValidationRejectsInvalidCases() {
        Item armor = new Item(Item.Kind.COAT, 0, 0);
        armor.enhanceLevel = 0;
        Item darts = new Item(Item.Kind.DARTS, 0, 0, 3);
        List<Item> inv = new ArrayList<Item>();
        inv.add(armor);
        inv.add(darts);

        // 束アイテムをくっつけると1個だけ消費され残り2個残る。異種アイテムのため強化値0を維持
        CustomShop.Result res = CustomShop.execute(
                inv, 0, 1, 0, null, armor, 2000, FloorEvent.NONE, new FixedIntRandom(0));
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals(0, armor.enhanceLevel);
        assertEquals(2, inv.size());
        assertEquals(2, darts.count);

        // バリデーション：消耗品ベース不可、同一アイテム不可、所持金不足不可
        assertEquals(CustomShop.Status.INVALID_BASE,
                CustomShop.execute(inv, 1, 0, 0, null, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)).status);
        assertEquals(CustomShop.Status.SAME_ITEM,
                CustomShop.execute(inv, 0, 0, 0, null, null, 2000, FloorEvent.NONE, new FixedIntRandom(0)).status);
        assertEquals(CustomShop.Status.INSUFFICIENT_GOLD,
                CustomShop.execute(inv, 0, 1, 0, null, null, 100, FloorEvent.NONE, new FixedIntRandom(0)).status);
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
    public void negativeBaseWithDifferentItemKeepsEnhanceAndSameItemRaisesByAtLeastOne() {
        Item base = new Item(Item.Kind.UMBRELLA, 0, 0);
        base.enhanceLevel = -5;
        Item mat = new Item(Item.Kind.ONIGIRI, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(mat);

        // 異種アイテムでは -5 のまま維持
        CustomShop.Preview prev = CustomShop.preview(base, mat, FloorEvent.NONE);
        assertNotNull(prev);
        assertEquals(-5, prev.guaranteedResultEnhance);

        CustomShop.Result res = CustomShop.execute(
                inv, 0, 1, 0, base, null, 1000, FloorEvent.NONE, new FixedIntRandom(0));
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals(Item.MIN_ENHANCE, base.enhanceLevel);

        // 同種装備（0）なら最低 +1 で -4 へ上昇
        Item same = new Item(Item.Kind.UMBRELLA, 0, 0);
        inv.add(same);
        CustomShop.Result resSame = CustomShop.execute(
                inv, 0, 1, 0, base, null, 1000, FloorEvent.NONE, new FixedIntRandom(0));
        assertEquals(CustomShop.Status.OK, resSame.status);
        assertEquals(-4, base.enhanceLevel);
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

        // 強化値+10到達済み装備でもベースとして選択可能（Issue #492）
        Item maxed = new Item(Item.Kind.UMBRELLA, 0, 0);
        maxed.enhanceLevel = Item.MAX_ENHANCE;
        assertTrue(CustomShop.isBaseRowSelectable(maxed, 2, 500, FloorEvent.NONE));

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

        // ベースに装備中武器・くっつけるアイテムにインベントリアイテムを選んだ場合：装備中は維持され消費分のみinventoryから除去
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

        // くっつけるアイテムに装備中武器を選んだ場合：unequippedWeapon=true で装備解除、インベントリ側ベースは残る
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
