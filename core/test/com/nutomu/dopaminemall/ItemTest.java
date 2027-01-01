package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * {@link Item} の単体テスト（Issue #77 / #222）：
 * 割合方式強化値（-5〜+5・最低±1保証）、旧 discounted セーブ移行、劣化対象選択・階層低下幅、
 * maxCarry / 束スタックを検証する。
 */
public class ItemTest {

    @Test
    public void ratioEnhanceScalesWithPercentAndGuaranteesMinPlusMinusOne() {
        assertEquals(-5, Item.MIN_ENHANCE);
        assertEquals(10, Item.MAX_ENHANCE);

        // ダンベル（R=80, base=12）: 10%/段で線形に変化（+10で約2倍）
        Item dumbbell = new Item(Item.Kind.DUMBBELL, 0, 0);
        assertEquals(12, dumbbell.effectiveAttackBonus());
        dumbbell.enhanceLevel = 1;
        assertEquals(13, dumbbell.effectiveAttackBonus());
        dumbbell.enhanceLevel = 3;
        assertEquals(16, dumbbell.effectiveAttackBonus());
        dumbbell.enhanceLevel = 5;
        assertEquals(18, dumbbell.effectiveAttackBonus());
        dumbbell.enhanceLevel = 10;
        assertEquals(24, dumbbell.effectiveAttackBonus());
        assertEquals(10, Item.clampEnhance(15));
        dumbbell.enhanceLevel = -1;
        assertEquals(11, dumbbell.effectiveAttackBonus());
        dumbbell.enhanceLevel = -5;
        assertEquals(6, dumbbell.effectiveAttackBonus());

        // 傘（R=0, base=2）: 割合が0.5未満でも最低±1保証
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        assertEquals(2, umbrella.effectiveAttackBonus());
        umbrella.enhanceLevel = 1;
        assertEquals(3, umbrella.effectiveAttackBonus());
        umbrella.enhanceLevel = -1;
        assertEquals(1, umbrella.effectiveAttackBonus());

        // エプロン（R=0, base=1）: +1 で 2、-1 で 0（下限0）
        Item apron = new Item(Item.Kind.APRON, 0, 0);
        assertEquals(1, apron.effectiveDefenseBonus());
        apron.enhanceLevel = 1;
        assertEquals(2, apron.effectiveDefenseBonus());
        apron.enhanceLevel = -1;
        assertEquals(0, apron.effectiveDefenseBonus());

        // フォーマット表記（率併記・符号付き）
        assertEquals("+2", Item.formatEnhanceTag(2));
        assertEquals("-3", Item.formatEnhanceTag(-3));
        assertEquals("", Item.formatEnhanceTag(0));
        assertEquals("+2", Item.formatEnhanceSigned(2));
        assertEquals("0", Item.formatEnhanceSigned(0));
        assertEquals("-1", Item.formatEnhanceSigned(-1));
        assertEquals(" (+20%)", Item.formatEnhancePercentTag(2));
        assertEquals(" (-30%)", Item.formatEnhancePercentTag(-3));
        assertEquals("", Item.formatEnhancePercentTag(0));
    }

    @Test
    public void legacyDiscountedMigratesEquipmentToMinusOneAndIgnoresConsumables() {
        assertEquals(-1, Item.migrateLegacyEnhance(Item.Type.WEAPON, 0, true));
        assertEquals(1, Item.migrateLegacyEnhance(Item.Type.ARMOR, 2, true));
        assertEquals(-5, Item.migrateLegacyEnhance(Item.Type.WEAPON, -5, true));
        assertEquals(3, Item.migrateLegacyEnhance(Item.Type.WEAPON, 3, false));
        assertEquals(0, Item.migrateLegacyEnhance(Item.Type.CONSUMABLE, 0, true));
        assertEquals(0, Item.migrateLegacyEnhance(Item.Type.ARROW, 0, true));
    }

    @Test
    public void degradeStepScalesByFloorAndSlotSelectionAvoidsConsecutiveSameSlot() {
        assertEquals(1, Item.degradeStepForFloor(1));
        assertEquals(1, Item.degradeStepForFloor(60));
        assertEquals(2, Item.degradeStepForFloor(61));
        assertEquals(2, Item.degradeStepForFloor(90));
        assertEquals(3, Item.degradeStepForFloor(91));
        assertEquals(3, Item.degradeStepForFloor(100));

        // 未装備なら -1（何も起きない）
        assertEquals(-1, Item.selectDegradeSlot(null, null, -1, new Random(1)));

        Item w = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item a = new Item(Item.Kind.JACKET, 0, 0);
        // 直前が武器(0)なら防具(1)、直前が防具(1)なら武器(0)へ緩和
        assertEquals(1, Item.selectDegradeSlot(w, a, 0, new Random(1)));
        assertEquals(0, Item.selectDegradeSlot(w, a, 1, new Random(1)));

        // 片方がすでに -5 ならもう片方を選ぶ。両方 -5 なら -1
        w.enhanceLevel = Item.MIN_ENHANCE;
        assertEquals(1, Item.selectDegradeSlot(w, a, 1, new Random(1)));
        a.enhanceLevel = Item.MIN_ENHANCE;
        assertEquals(-1, Item.selectDegradeSlot(w, a, -1, new Random(1)));
    }

    @Test
    public void bowlingBallEnforcesMaxCarryTwo() {
        assertEquals(2, Item.Kind.BOWLING_BALL.maxCarry);
        assertEquals(1, Item.Kind.BOWLING_BALL.maxStack);

        List<Item> inv = new ArrayList<Item>();
        assertEquals(Item.AddResult.ADDED_ALL,
                Item.addToInventory(inv, new Item(Item.Kind.BOWLING_BALL, 0, 0), 20));
        assertEquals(Item.AddResult.ADDED_ALL,
                Item.addToInventory(inv, new Item(Item.Kind.BOWLING_BALL, 0, 0), 20));
        assertEquals(Item.AddResult.MAX_CARRY,
                Item.addToInventory(inv, new Item(Item.Kind.BOWLING_BALL, 0, 0), 20));
        assertEquals(2, inv.size());
    }

    @Test
    public void thrownItemsStackUpToMaxStack() {
        List<Item> inv = new ArrayList<Item>();
        Item.addToInventory(inv, new Item(Item.Kind.DARTS, 0, 0, 6), 20);
        Item.addToInventory(inv, new Item(Item.Kind.DARTS, 0, 0, 6), 20);
        // DARTS maxStack == 10 -> 10 + 2 の2枠に分かれる
        assertEquals(2, inv.size());
        assertEquals(10, inv.get(0).count);
        assertEquals(2, inv.get(1).count);
    }

    @Test
    public void hamburgerHasExpectedStatsEatActionAndDropAvailability() {
        Item burger = new Item(Item.Kind.HAMBURGER, 0, 0);
        assertEquals("ハンバーガー", Item.Kind.HAMBURGER.japaneseName);
        assertEquals("HAMBURGER", Item.Kind.HAMBURGER.displayName);
        assertEquals(Item.Type.CONSUMABLE, Item.Kind.HAMBURGER.type);
        assertEquals(Item.HAMBURGER_HEAL, burger.effectiveHeal());
        assertEquals(20, burger.effectiveHeal());
        assertEquals(Item.HAMBURGER_DOPAMINE, burger.effectiveDopamine());
        assertEquals(15, burger.effectiveDopamine());
        assertEquals(Item.HAMBURGER_RARITY, Item.Kind.HAMBURGER.rarity);
        assertTrue(Item.Kind.ONIGIRI.rarity < Item.Kind.HAMBURGER.rarity
                && Item.Kind.HAMBURGER.rarity < Item.Kind.SWEETS.rarity);
        assertTrue(Item.canAppearOnFloor(Item.Kind.HAMBURGER, 1));

        // 食べるアクション対象（ドリンクは飲むなので false）
        assertTrue(Item.Kind.HAMBURGER.isEatAction());
        assertTrue(Item.Kind.ONIGIRI.isEatAction());
        assertTrue(Item.Kind.SWEETS.isEatAction());
        assertEquals(false, Item.Kind.DRINK.isEatAction());

        // カスタム素材分類は DP 回復を持つため DP 枠
        assertEquals(ComboEffect.MaterialCategory.DP,
                ComboEffect.classifyMaterial(Item.Kind.HAMBURGER));

        // フロアドロップと汎用消耗品ドロップの両方で出現する
        Random rng = new Random(290L);
        int floorHits = 0;
        int consumableHits = 0;
        for (int i = 0; i < 2000; i++) {
            if (Item.pickKind(rng, 1) == Item.Kind.HAMBURGER) {
                floorHits++;
            }
            if (Item.pickConsumableKind(rng, 1) == Item.Kind.HAMBURGER) {
                consumableHits++;
            }
        }
        assertTrue("HAMBURGER should appear in floor drops", floorHits > 0);
        assertTrue("HAMBURGER should appear in consumable drops", consumableHits > 0);

        // 敵ドロップ対象に含まれる
        boolean foundEnemyDrop = false;
        for (Enemy.Kind ek : Enemy.Kind.values()) {
            if (Item.relatedDropKind(ek) == Item.Kind.HAMBURGER) {
                foundEnemyDrop = true;
                break;
            }
        }
        assertTrue("HAMBURGER should be assigned to at least one enemy relatedDropKind",
                foundEnemyDrop);
    }

    @Test
    public void energyDrinkIsDopamineFocusedAndAppearsInDrops() {
        Item energy = new Item(Item.Kind.ENERGY_DRINK, 0, 0);
        assertEquals("エナドリ", Item.Kind.ENERGY_DRINK.japaneseName);
        assertEquals(Item.Type.CONSUMABLE, Item.Kind.ENERGY_DRINK.type);
        assertEquals(0, energy.effectiveHeal());
        // ドリンク（DP+30）の倍の DP 大回復枠。倍速は付けない（カフェイン錠の個性）。
        assertEquals(60, energy.effectiveDopamine());
        assertEquals(null, Item.Kind.ENERGY_DRINK.statusKind);
        assertEquals(false, Item.Kind.ENERGY_DRINK.isEatAction());
        assertEquals(ComboEffect.MaterialCategory.DP,
                ComboEffect.classifyMaterial(Item.Kind.ENERGY_DRINK));
        // R30 のため序盤には出ず、R 上限が届く階から出る。
        assertEquals(false, Item.canAppearOnFloor(Item.Kind.ENERGY_DRINK, 1));
        assertTrue(Item.canAppearOnFloor(Item.Kind.ENERGY_DRINK, 20));

        Random rng = new Random(859L);
        int floorHits = 0;
        int consumableHits = 0;
        for (int i = 0; i < 4000; i++) {
            if (Item.pickKind(rng, 20) == Item.Kind.ENERGY_DRINK) {
                floorHits++;
            }
            if (Item.pickConsumableKind(rng, 20) == Item.Kind.ENERGY_DRINK) {
                consumableHits++;
            }
        }
        assertTrue("ENERGY_DRINK should appear in floor drops", floorHits > 0);
        assertTrue("ENERGY_DRINK should appear in consumable drops", consumableHits > 0);
    }
}
