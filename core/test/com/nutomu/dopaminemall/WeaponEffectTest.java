package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #199（武器の付与効果の基盤と会心・特効・2回攻撃）の単体テスト。
 * クリティカル発生率と上限・基礎攻撃力25%下限保証・特効1.5倍・
 * 2回攻撃の基礎値調整と1ターン1回フック分離・敵4カテゴリ分類・ドロップ重み・
 * UI詳細表示および GameStateSerializer 出力を検証する。
 */
public class WeaponEffectTest {

    /** 常に指定値を返す決定論的 Random。 */
    private static final class FixedRandom extends Random {
        private final double value;

        FixedRandom(double value) {
            this.value = value;
        }

        @Override
        public double nextDouble() {
            return value;
        }
    }

    @After
    public void restoreLanguage() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void critChanceScalesWithRarityAndCapsAt25Percent() {
        assertEquals(0.05, ItemEffect.critChanceFromRarity(0), 1e-6);
        assertEquals(0.122, ItemEffect.critChanceFromRarity(48), 1e-6);
        assertEquals(0.17, ItemEffect.critChanceFromRarity(80), 1e-6);
        assertEquals(0.20, ItemEffect.critChanceFromRarity(100), 1e-6);
        assertTrue(ItemEffect.critChanceFromRarity(100) <= ItemEffect.CRIT_MAX_CHANCE);
        // クランプ検証
        assertEquals(0.05, ItemEffect.critChanceFromRarity(-10), 1e-6);
        assertEquals(0.20, ItemEffect.critChanceFromRarity(500), 1e-6);
    }

    @Test
    public void critDamageApplies2xOr25PercentBaseAttackFloor() {
        // 通常ケース：防御後ダメージ12 → 2倍で24（基礎攻撃力20の25%=5より大きい）
        assertEquals(24, ItemEffect.applyCritDamage(12, 20.0));
        // 高防御ケース：防御後ダメージ2 → 2倍で4だが、基礎攻撃力40の25%=10が下限保証される
        assertEquals(10, ItemEffect.applyCritDamage(2, 40.0));
        // 最低1保証
        assertEquals(1, ItemEffect.applyCritDamage(0, 1.0));
    }

    @Test
    public void slayerApplies1Point5xMultiplierOnlyToMatchingCategory() {
        assertEquals(15, ItemEffect.applySlayerDamage(10));
        assertEquals(2, ItemEffect.applySlayerDamage(1));

        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        assertTrue(pan.hasSlayerAgainst(Enemy.Category.CUSTOMER));
        assertFalse(pan.hasSlayerAgainst(Enemy.Category.STAFF));

        Enemy customer = Enemy.spawnMob(Enemy.Kind.DOPAKID_MALE, 0, 0, 1, new FixedRandom(0.5));
        customer.hp = 500;
        assertEquals(0, customer.defense);
        WeaponCombat.HitOutcome hitCustomer = WeaponCombat.resolveSingleHit(
                20.0, pan, customer, 1.0, new FixedRandom(0.5));
        assertTrue(hitCustomer.slayer);
        assertEquals(30, hitCustomer.damage);

        Enemy staff = Enemy.spawnMob(Enemy.Kind.PART_TIME_WORKER, 0, 0, 1, new FixedRandom(0.5));
        staff.hp = 500;
        assertEquals(0, staff.defense);
        WeaponCombat.HitOutcome hitStaff = WeaponCombat.resolveSingleHit(
                20.0, pan, staff, 1.0, new FixedRandom(0.5));
        assertFalse(hitStaff.slayer);
        assertEquals(20, hitStaff.damage);
    }

    @Test
    public void umbrellaAndBatUseAttackUpInsteadOfInnateDoubleAttack() {
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item bat = new Item(Item.Kind.BAT, 0, 0);
        assertFalse(Item.Kind.UMBRELLA.hasInnateDoubleAttack());
        assertFalse(Item.Kind.BAT.hasInnateDoubleAttack());
        assertFalse(umbrella.hasDoubleAttack());
        assertFalse(bat.hasDoubleAttack());
        assertEquals(10, umbrella.attackUpPercent());
        assertEquals(16, bat.attackUpPercent());
        assertEquals(2, umbrella.effectiveAttackBonus());
        assertEquals(6, bat.effectiveAttackBonus());

        // Lv1（基礎6・Lvボーナス0・強化0・DP100%）：
        // 傘: (6+2)*1.10 = 8.8（通常1打）
        float umbrellaAtk = GameRules.playerAttackEffective(6, 1, umbrella, 100f, null);
        assertEquals(8.8f, umbrellaAtk, 1e-4f);
        assertEquals(8.8, WeaponCombat.perHitAttack(umbrellaAtk, umbrella), 1e-4);

        // バット(R=32): (6+6)*1.16 = 13.92（通常1打）
        float batAtk = GameRules.playerAttackEffective(6, 1, bat, 100f, null);
        assertEquals(13.92f, batAtk, 1e-4f);
        assertEquals(13.92, WeaponCombat.perHitAttack(batAtk, bat), 1e-4);

        Enemy target = Enemy.spawnMob(Enemy.Kind.DOPAKID_MALE, 0, 0, 1, new FixedRandom(0.5));
        target.hp = 500;
        assertEquals(0, target.defense);

        WeaponCombat.ActionOutcome umbrellaOut = WeaponCombat.resolveAttackAction(
                umbrellaAtk, umbrella, target, 1.0, new FixedRandom(0.5));
        assertEquals(1, umbrellaOut.hits.size());
        assertEquals(1, umbrellaOut.landedHits);
        assertEquals(9, umbrellaOut.totalDamage);

        WeaponCombat.ActionOutcome batOut = WeaponCombat.resolveAttackAction(
                batAtk, bat, target, 1.0, new FixedRandom(0.5));
        assertEquals(1, batOut.hits.size());
        assertEquals(1, batOut.landedHits);
        assertEquals(14, batOut.totalDamage);
    }

    @Test
    public void doubleAttackScalesFullPerHitAttackAndRunsPostActionHookOncePerTurn() {
        // Issue #513 既存セーブ互換: 明示的に DOUBLE_ATTACK が付いている旧アイテムは引き続き2回攻撃として動作する
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        umbrella.effects.clear();
        umbrella.effects.add(ItemEffect.doubleAttack());
        Item bat = new Item(Item.Kind.BAT, 0, 0);
        bat.effects.clear();
        bat.effects.add(ItemEffect.doubleAttack());
        assertTrue(umbrella.hasDoubleAttack());
        assertTrue(bat.hasDoubleAttack());
        // Issue #203: 武器ボーナス単体には係数を掛けず、R由来の素の値（傘+2 / バット+6）を保持する
        assertEquals(2, umbrella.effectiveAttackBonus());
        assertEquals(6, bat.effectiveAttackBonus());

        // 素の状態（Lv1ボーナス0・強化0・DP100%）：
        // 傘: (6+2)*0.625 = 1打5.0 → 2打合計10.0
        float umbrellaAtk = GameRules.playerAttackEffective(6, 1, umbrella, 100f, null);
        assertEquals(8.0f, umbrellaAtk, 1e-6f);
        assertEquals(5.0, WeaponCombat.perHitAttack(umbrellaAtk, umbrella), 1e-6);
        assertEquals(10.0, WeaponCombat.perHitAttack(umbrellaAtk, umbrella) * 2.0, 1e-6);

        // バット: (6+6)*0.625 = 1打7.5 → 2打合計15.0（端数は小数保持し、各打のcalcDamage内でMath.round）
        float batAtk = GameRules.playerAttackEffective(6, 1, bat, 100f, null);
        assertEquals(12.0f, batAtk, 1e-6f);
        assertEquals(7.5, WeaponCombat.perHitAttack(batAtk, bat), 1e-6);
        assertEquals(15.0, WeaponCombat.perHitAttack(batAtk, bat) * 2.0, 1e-6);

        Enemy target = Enemy.spawnMob(Enemy.Kind.DOPAKID_MALE, 0, 0, 1, new FixedRandom(0.5));
        target.hp = 500;
        assertEquals(0, target.defense);

        // 傘: DEF=0, u=0.5 で 5+5 = 10 ダメージ
        WeaponCombat.ActionOutcome umbrellaOut = WeaponCombat.resolveAttackAction(
                umbrellaAtk, umbrella, target, 1.0, new FixedRandom(0.5));
        assertEquals(2, umbrellaOut.hits.size());
        assertEquals(2, umbrellaOut.landedHits);
        assertEquals(5, umbrellaOut.hits.get(0).damage);
        assertEquals(5, umbrellaOut.hits.get(1).damage);
        assertEquals(10, umbrellaOut.totalDamage);
        // 2回攻撃でも攻撃アクション末尾の判定フック（#201用）は1ターン1回のみ
        assertEquals(1, umbrellaOut.postActionRollCount);

        // バット: DEF=0, u=0.5 で各打 round(7.5)=8 → 8+8 = 16 ダメージ（理論2打合計15.0）
        WeaponCombat.ActionOutcome batOut = WeaponCombat.resolveAttackAction(
                batAtk, bat, target, 1.0, new FixedRandom(0.5));
        assertEquals(2, batOut.hits.size());
        assertEquals(8, batOut.hits.get(0).damage);
        assertEquals(8, batOut.hits.get(1).damage);
        assertEquals(16, batOut.totalDamage);
        assertEquals(1, batOut.postActionRollCount);

        // 1打目で倒れた場合は2打目を行わない
        target.hp = 5;
        WeaponCombat.ActionOutcome overkill = WeaponCombat.resolveAttackAction(
                umbrellaAtk, umbrella, target, 1.0, new FixedRandom(0.5));
        assertEquals(1, overkill.hits.size());
        assertEquals(0, target.hp);
        assertEquals(1, overkill.postActionRollCount);
    }

    @Test
    public void doubleAttackIncludesLevelEnhanceDopamineAndTransferredEffectAndScalesCritFloor() {
        // レベルボーナス(+2 at Lv8)・強化値(+2, 割合方式＋最低+1保証で傘2→3)・ドーパミン補正(+20% at DP150)はすべて0.625の内側に入る（Issue #222）
        // Issue #513 互換確認: 旧 DOUBLE_ATTACK を明示付与した場合の計算検証
        Item enhancedUmbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        enhancedUmbrella.effects.clear();
        enhancedUmbrella.effects.add(ItemEffect.doubleAttack());
        enhancedUmbrella.enhanceLevel = 2;
        // (基礎6 + Lv8ボーナス2 + 傘強化後3) * 1.20 = 11 * 1.20 = 13.2
        float boostedAtk = GameRules.playerAttackEffective(6, 8, enhancedUmbrella, 150f, null);
        assertEquals(13.2f, boostedAtk, 1e-4f);
        // 1打 = 13.2 * 0.625 = 8.25 → 2打合計16.5
        assertEquals(8.25, WeaponCombat.perHitAttack(boostedAtk, enhancedUmbrella), 1e-4);

        // #200 魔改造で通常武器へ2回攻撃が転移した場合も同一の0.625係数が掛かる
        Item transferred = new Item(Item.Kind.KITCHEN_KNIFE, 0, 0);
        transferred.effects.add(ItemEffect.doubleAttack());
        float knifeAtk = GameRules.playerAttackEffective(6, 1, transferred, 100f, null);
        assertEquals(14.0f, knifeAtk, 1e-6f);
        assertEquals(8.75, WeaponCombat.perHitAttack(knifeAtk, transferred), 1e-6);

        // クリティカル25%下限保証は係数適用後の1打攻撃力（hitAttack）を基準にする
        // 攻撃力40.0の2回攻撃＋クリティカル武器: hitAttack = 40.0 * 0.625 = 25.0 → 25%下限 = round(6.25) = 6
        // （未調整40.0基準だと10になるため、6であることを確認する）
        Enemy highDef = new Enemy(Enemy.Kind.ANGEL, 0, 0, 500, 10, 100);
        // FixedRandom(0.0) で乱数下限＆クリティカル確定（critChance > 0）
        WeaponCombat.HitOutcome critHit = WeaponCombat.resolveSingleHit(
                40.0, transferred, highDef, 1.0, new FixedRandom(0.0));
        assertTrue(critHit.critical);
        assertEquals(6, critHit.damage);
    }

    @Test
    public void hudAndInventoryAttackDisplayMatchDoubleAttackCalculation() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item bat = new Item(Item.Kind.BAT, 0, 0);
        Item knife = new Item(Item.Kind.KITCHEN_KNIFE, 0, 0);

        float umbrellaAtk = GameRules.playerAttackEffective(6, 1, umbrella, 100f, null);
        float batAtk = GameRules.playerAttackEffective(6, 1, bat, 100f, null);
        float knifeAtk = GameRules.playerAttackEffective(6, 1, knife, 100f, null);

        // HUD 表示: 傘 "9" (8.8→9), バット "14" (13.92→14), 包丁 "14"（Issue #513 で固有2回攻撃廃止）
        assertEquals("9", MallHudRenderer.formatAttackDisplay(umbrellaAtk, umbrella));
        assertEquals("14", MallHudRenderer.formatAttackDisplay(batAtk, bat));
        assertEquals("14", MallHudRenderer.formatAttackDisplay(knifeAtk, knife));

        // 持ち物詳細: 素の武器ボーナスと ATTACK_UP(%) の明記
        String umbrellaDesc = MallOverlayRenderer.formatInventoryEffectLine(umbrella);
        assertTrue(umbrellaDesc.contains("攻撃 +2"));
        assertTrue(umbrellaDesc.contains("攻撃力+10%"));
        String batDesc = MallOverlayRenderer.formatInventoryEffectLine(bat);
        assertTrue(batDesc.contains("攻撃 +6"));
        assertTrue(batDesc.contains("攻撃力+16%"));

        // 既存セーブ互換: 明示的に DOUBLE_ATTACK が付いている旧アイテムは従来どおり "5×2" / "7.5×2"
        Item legacyUmbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        legacyUmbrella.effects.clear();
        legacyUmbrella.effects.add(ItemEffect.doubleAttack());
        float legacyUmbrellaAtk = GameRules.playerAttackEffective(6, 1, legacyUmbrella, 100f, null);
        assertEquals("5×2", MallHudRenderer.formatAttackDisplay(legacyUmbrellaAtk, legacyUmbrella));
        assertTrue(MallOverlayRenderer.formatInventoryEffectLine(legacyUmbrella)
                .contains("2回攻撃(1打62.5%×2・効果抽選2回)"));
    }

    @Test
    public void all36EnemiesBelongToFourInitialCategoriesAndFloorDropWeightsCapAt2x() {
        Map<Enemy.Category, Integer> counts = new EnumMap<Enemy.Category, Integer>(Enemy.Category.class);
        for (Enemy.Kind k : Enemy.Kind.values()) {
            Enemy.Category cat = k.category();
            assertNotNull("Category must not be null for " + k, cat);
            counts.put(cat, (counts.containsKey(cat) ? counts.get(cat) : 0) + 1);
        }
        assertEquals(4, counts.size());
        for (Enemy.Category cat : Enemy.Category.values()) {
            assertTrue("Category must have at least 1 enemy: " + cat, counts.get(cat) > 0);
        }

        // 1F（客系あり）ではフライパン（客系特効）が2倍重み、85F（客系なし）では等倍
        // （Issue #243で中層51〜80Fにも歪み客系が追加されたため、客系なしの85Fで比較）
        double panFloor1 = Item.weaponDropWeight(Item.Kind.FRYING_PAN, 1);
        double panFloor85 = Item.weaponDropWeight(Item.Kind.FRYING_PAN, 85);
        assertEquals(panFloor85 * 2.0, panFloor1, 1e-6);

        // 60F（動物・着ぐるみ系あり）ではゴルフクラブが2倍重み
        double golfFloor60 = Item.weaponDropWeight(Item.Kind.GOLF_CLUB, 60);
        double golfFloor10 = Item.weaponDropWeight(Item.Kind.GOLF_CLUB, 10);
        assertEquals(golfFloor10 * 2.0, golfFloor60, 1e-6);
    }

    @Test
    public void itemEffectsAppearInDetailUiAndSerializerJson() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item knife = new Item(Item.Kind.KITCHEN_KNIFE, 0, 0);
        String knifeDesc = MallOverlayRenderer.formatInventoryEffectLine(knife);
        assertTrue(knifeDesc.contains("クリティカル12%"));

        Item dumbbell = new Item(Item.Kind.DUMBBELL, 0, 0);
        String dumbbellDesc = MallOverlayRenderer.formatInventoryEffectLine(dumbbell);
        assertTrue(dumbbellDesc.contains("クリティカル17%"));
        assertTrue(dumbbellDesc.contains("天体・神話系特効"));

        // インスタンス List へ動的に効果追加（#200 魔改造転移の前提）
        Item custom = new Item(Item.Kind.FRYING_PAN, 0, 0);
        custom.effects.add(ItemEffect.crit(80));
        assertEquals(0.17, custom.critChance(), 1e-6);
        assertTrue(custom.hasSlayerAgainst(Enemy.Category.CUSTOMER));

        GameStateSerializer serializer = new GameStateSerializer();
        GameStateSerializer.Snapshot s = new GameStateSerializer.Snapshot();
        s.buildVersion = "test";
        s.subScreen = "none";
        s.inventory = Collections.singletonList(dumbbell);
        s.equippedWeapon = knife;
        s.enemies = Collections.singletonList(
                Enemy.spawnMob(Enemy.Kind.ANGEL, 1, 1, 90, new FixedRandom(0.5)));
        String json = serializer.serialize(s);
        assertTrue(json.contains("\"effects\":[\"CRIT:80\",\"SLAYER:CELESTIAL\"]"));
        assertTrue(json.contains("\"effects\":[\"CRIT:48\"]"));
        assertTrue(json.contains("\"category\":\"CELESTIAL\""));
    }

    @Test
    public void attackUpEffectScalesWithRarityMergesHighestAndCombinesWithDoubleAttack() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        assertEquals(10, ItemEffect.attackUpPercentFromRarity(0));
        assertEquals(20, ItemEffect.attackUpPercentFromRarity(50));
        assertEquals(30, ItemEffect.attackUpPercentFromRarity(100));
        assertEquals(10, ItemEffect.attackUpPercentFromRarity(-10));
        assertEquals(30, ItemEffect.attackUpPercentFromRarity(200));

        ItemEffect atkUp = ItemEffect.attackUp(50);
        assertEquals(20, atkUp.attackUpPercent());
        assertEquals("攻撃力+20%", atkUp.label());
        assertEquals("ATTACK_UP:50", atkUp.serializeToken());

        // 武器の攻撃力アップは基礎＋Lv＋武器ボーナスに割合(%)で常時乗る（DP補正・旧2回攻撃係数とも独立）
        Item bat = new Item(Item.Kind.BAT, 0, 0);
        bat.effects.clear();
        bat.effects.add(ItemEffect.doubleAttack());
        bat.effects.add(atkUp);
        // 素: (6 + 6) = 12 → +20% = 14.4 → DP100%でそのまま 14.4
        float atkEff = GameRules.playerAttackEffective(6, 1, bat, 100f, null);
        assertEquals(14.4f, atkEff, 1e-4f);
        // 旧2回攻撃(0.625) と組み合わせ可能（互換確認）: 14.4 * 0.625 = 9.0 / 打
        assertEquals(9.0, WeaponCombat.perHitAttack(atkEff, bat), 1e-4);

        // 魔改造の効果統合では同種 ATTACK_UP のうち powerRarity が高い方を残す
        Item low = new Item(Item.Kind.FRYING_PAN, 0, 0);
        low.effects.clear();
        low.effects.add(ItemEffect.attackUp(20)); // +14%
        Item high = new Item(Item.Kind.KITCHEN_KNIFE, 0, 0);
        high.effects.clear();
        high.effects.add(ItemEffect.attackUp(80)); // +26%
        java.util.List<ItemEffect> merged = CustomShop.mergeEffectCandidates(low, high);
        assertEquals(1, merged.size());
        assertEquals(ItemEffect.Kind.ATTACK_UP, merged.get(0).kind);
        assertEquals(80, merged.get(0).powerRarity);
        assertEquals(26, merged.get(0).attackUpPercent());

        // セーブJSON出力互換
        GameStateSerializer serializer = new GameStateSerializer();
        GameStateSerializer.Snapshot s = new GameStateSerializer.Snapshot();
        s.buildVersion = "test";
        s.subScreen = "none";
        s.equippedWeapon = bat;
        String json = serializer.serialize(s);
        assertTrue(json.contains("\"ATTACK_UP:50\""));
    }
}
