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
 * Issue #199（武器固有効果の基盤と会心・特効・2回攻撃）の単体テスト。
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

        Enemy staff = Enemy.spawnMob(Enemy.Kind.PART_TIMER, 0, 0, 1, new FixedRandom(0.5));
        staff.hp = 500;
        assertEquals(0, staff.defense);
        WeaponCombat.HitOutcome hitStaff = WeaponCombat.resolveSingleHit(
                20.0, pan, staff, 1.0, new FixedRandom(0.5));
        assertFalse(hitStaff.slayer);
        assertEquals(20, hitStaff.damage);
    }

    @Test
    public void doubleAttackScalesBaseBonusAndRunsPostActionHookOncePerTurn() {
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item bat = new Item(Item.Kind.BAT, 0, 0);
        assertTrue(umbrella.hasDoubleAttack());
        assertTrue(bat.hasDoubleAttack());
        // 基礎攻撃力は同格武器（傘2 / バット6）の60〜65%目安（傘1 / バット4）
        assertEquals(1, umbrella.effectiveAttackBonus());
        assertEquals(4, bat.effectiveAttackBonus());

        Enemy target = Enemy.spawnMob(Enemy.Kind.DOPAKID_MALE, 0, 0, 10, new FixedRandom(0.5));
        target.hp = 500;
        assertEquals(0, target.defense);
        WeaponCombat.ActionOutcome outcome = WeaponCombat.resolveAttackAction(
                10.0, bat, target, 1.0, new FixedRandom(0.5));
        assertEquals(2, outcome.hits.size());
        assertEquals(2, outcome.landedHits);
        assertEquals(20, outcome.totalDamage);
        // 2回攻撃でも攻撃アクション末尾の判定フック（#201用）は1ターン1回のみ
        assertEquals(1, outcome.postActionRollCount);

        // 1打目で倒れた場合は2打目を行わない
        target.hp = 5;
        WeaponCombat.ActionOutcome overkill = WeaponCombat.resolveAttackAction(
                10.0, bat, target, 1.0, new FixedRandom(0.5));
        assertEquals(1, overkill.hits.size());
        assertEquals(0, target.hp);
        assertEquals(1, overkill.postActionRollCount);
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

        // 1F（客系あり）ではフライパン（客系特効）が2倍重み、55F（客系なし）では等倍
        double panFloor1 = Item.weaponDropWeight(Item.Kind.FRYING_PAN, 1);
        double panFloor55 = Item.weaponDropWeight(Item.Kind.FRYING_PAN, 55);
        assertEquals(panFloor55 * 2.0, panFloor1, 1e-6);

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
}
