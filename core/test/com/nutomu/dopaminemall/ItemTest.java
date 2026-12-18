package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * {@link Item} の単体テスト（Issue #77）：
 * 割引シール（discounted）による回復量・攻撃/防御ボーナス補正と maxCarry / 束スタックを検証する。
 */
public class ItemTest {

    @Test
    public void discountStickerReducesHealAttackAndDefenseCorrectly() {
        Item onigiri = new Item(Item.Kind.ONIGIRI, 0, 0);
        int normalHeal = onigiri.effectiveHeal();
        onigiri.discounted = true;
        assertTrue("Discounted heal should be smaller than normal",
                onigiri.effectiveHeal() < normalHeal);
        assertTrue("Discounted heal should stay >= 1", onigiri.effectiveHeal() >= 1);

        Item weapon = new Item(Item.Kind.FRYING_PAN, 0, 0);
        int normalAtk = weapon.effectiveAttackBonus();
        weapon.discounted = true;
        assertEquals(Math.max(0, normalAtk - 1), weapon.effectiveAttackBonus());

        Item armor = new Item(Item.Kind.JACKET, 0, 0);
        int normalDef = armor.effectiveDefenseBonus();
        armor.discounted = true;
        assertEquals(Math.max(0, normalDef - 1), armor.effectiveDefenseBonus());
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
}
