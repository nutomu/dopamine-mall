package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Collections;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * OpenGL コンテキストなしで実行できる core ロジックの単体テスト（Issue #56）。
 */
public class CoreRulesAndSerializerTest {

    @Test
    public void expAndMaxHpScaleByLevel() {
        assertEquals(8, GameRules.expForLevel(1));
        assertEquals(32, GameRules.expForLevel(2));
        assertEquals(200, GameRules.expForLevel(5));

        assertEquals(50, GameRules.playerMaxHp(1));
        assertEquals(55, GameRules.playerMaxHp(2));
        assertEquals(100, GameRules.playerMaxHp(11));

        assertEquals(0, GameRules.levelAttackBonus(3));
        assertEquals(1, GameRules.levelAttackBonus(4));
        assertEquals(13, GameRules.levelAttackBonus(52));

        assertEquals(0, GameRules.levelDefenseBonus(9));
        assertEquals(1, GameRules.levelDefenseBonus(10));
        assertEquals(5, GameRules.levelDefenseBonus(52));
    }

    @Test
    public void dopamineBoostAndWarningThresholds() {
        assertEquals(0, GameRules.dopamineBoostPercent(0f));
        assertEquals(0, GameRules.dopamineBoostPercent(100f));
        assertEquals(10, GameRules.dopamineBoostPercent(100.1f));
        assertEquals(10, GameRules.dopamineBoostPercent(149.9f));
        assertEquals(20, GameRules.dopamineBoostPercent(150f));
        assertEquals(20, GameRules.dopamineBoostPercent(199.9f));
        assertEquals(30, GameRules.dopamineBoostPercent(200f));

        assertEquals(3, GameRules.dopamineWarningStage(0f));
        assertEquals(3, GameRules.dopamineWarningStage(5f));
        assertEquals(2, GameRules.dopamineWarningStage(10f));
        assertEquals(1, GameRules.dopamineWarningStage(20f));
        assertEquals(0, GameRules.dopamineWarningStage(20.1f));

        assertEquals(0f, GameRules.clampDopamine(5f, -20f), 0.001f);
        assertEquals(200f, GameRules.clampDopamine(190f, 50f), 0.001f);
    }

    @Test
    public void dopamineDecayScalesExponentiallyAbove100Percent() {
        // 100%以下は現行の基本減少率（1.0x = 0.25%/turn）を維持
        assertEquals(1.0f, GameRules.dopamineDecayMultiplier(0f), 0.0001f);
        assertEquals(1.0f, GameRules.dopamineDecayMultiplier(50f), 0.0001f);
        assertEquals(1.0f, GameRules.dopamineDecayMultiplier(100f), 0.0001f);
        assertEquals(MallScreen.DOPAMINE_DECAY_PER_TURN, GameRules.dopamineDecayPerTurn(100f), 0.0001f);

        // 100%超は指数関数的に増加（a=3.5, k=4.0: 150%≈1.592x, 180%≈2.924x, 200%=5.0x）
        float m120 = GameRules.dopamineDecayMultiplier(120f);
        float m150 = GameRules.dopamineDecayMultiplier(150f);
        float m180 = GameRules.dopamineDecayMultiplier(180f);
        float m200 = GameRules.dopamineDecayMultiplier(200f);

        assertEquals(1.592f, m150, 0.005f);
        assertEquals(2.924f, m180, 0.005f);
        assertEquals(5.0f, m200, 0.0001f);
        assertEquals(MallScreen.DOPAMINE_DECAY_PER_TURN * 5.0f,
                GameRules.dopamineDecayPerTurn(200f), 0.0001f);

        // 単調増加かつ後半ほど急に立ち上がる（凸性）
        assertTrue(1.0f < m120 && m120 < m150 && m150 < m180 && m180 < m200);
        assertTrue((m180 - m150) > (m150 - m120));

        // 200%超の入力でも5.0xにクランプされる
        assertEquals(5.0f, GameRules.dopamineDecayMultiplier(250f), 0.0001f);
    }

    @Test
    public void effectiveAttackAndDefenseApplyBoostAndOverride() {
        assertEquals(6f, GameRules.playerAttackEffective(6, 1, null, 100f, null), 0.001f);
        assertEquals(7.8f, GameRules.playerAttackEffective(6, 1, null, 200f, null), 0.001f);
        assertEquals(99f, GameRules.playerAttackEffective(6, 1, null, 200f, 99), 0.001f);

        assertEquals(1f, GameRules.playerDefenseEffective(0, 10, null, 100f, null), 0.001f);
        assertEquals(0.7f, GameRules.playerDefenseEffective(0, 10, null, 200f, null), 0.001f);
        assertEquals(42f, GameRules.playerDefenseEffective(0, 10, null, 200f, 42), 0.001f);
    }

    @Test
    public void spinTwistAlwaysChangesDirectionDeterministically() {
        Random rng1 = new Random(12345L);
        Random rng2 = new Random(12345L);
        for (int i = 0; i < 50; i++) {
            int[] d1 = GameRules.spinTwistDirection(1, 0, rng1);
            int[] d2 = GameRules.spinTwistDirection(1, 0, rng2);
            assertEquals(d1[0], d2[0]);
            assertEquals(d1[1], d2[1]);
            assertFalse(d1[0] == 1 && d1[1] == 0);
        }
    }

    @Test
    public void enemyCalcDamageIsDeterministicWithSeededRng() {
        Random rng1 = new Random(777L);
        Random rng2 = new Random(777L);
        for (int i = 0; i < 30; i++) {
            int dmg1 = Enemy.calcDamage(15.0, 4.0, rng1);
            int dmg2 = Enemy.calcDamage(15.0, 4.0, rng2);
            assertEquals(dmg1, dmg2);
            assertTrue(dmg1 >= 1);
        }
    }

    @Test
    public void gameStateSerializerEscapesJsonAndFormatsValues() {
        GameStateSerializer serializer = new GameStateSerializer();
        GameStateSerializer.Snapshot s = new GameStateSerializer.Snapshot();
        s.buildVersion = "test-1";
        s.titleScreen = false;
        s.gameOver = false;
        s.japanese = true;
        s.subScreen = "none";
        s.menuOptions = Collections.singletonList("a\"b\\c\nd");
        s.focusedIndex = -1;
        s.fpsAvg = 60.0f;
        s.fpsMin = 58.3f;
        s.frameMsMax = 16.7f;
        s.animating = false;
        s.floor = null;
        s.masterSeed = 1234567890123456789L;
        s.lastAction = "move:up";
        s.lastActionAccepted = true;
        s.recentEvents = Collections.singletonList("ev1");
        s.floorNumber = 2;
        s.turn = 10;
        s.playerX = 3;
        s.playerY = 4;
        s.playerFacing = 0;
        s.playerHp = 45;
        s.playerMaxHp = 50;
        s.playerLevel = 1;
        s.playerExp = 4;
        s.expForNextLevel = 32;
        s.playerAttack = 6;
        s.playerDefense = 0;
        s.playerGold = 25;
        s.dopamine = 100f;
        s.dopamineMax = 200f;
        s.playerStatusSummary = "";
        s.playerStuckStage = 0;
        s.heroAction = "";
        s.enemies = Collections.emptyList();
        s.inventory = Collections.emptyList();
        s.equippedWeapon = null;
        s.equippedArmor = null;
        s.showInventory = false;
        s.showHelp = false;
        s.showStairsConfirm = false;
        s.bossRoomActivated = false;
        s.message = "msg\"quote\"";
        s.announcement = "";

        String json = serializer.serialize(s);
        assertTrue(json.startsWith("{"));
        assertTrue(json.endsWith("}"));
        assertTrue(json.contains("\"build\":\"test-1\""));
        assertTrue(json.contains("\"masterSeed\":\"1234567890123456789\""));
        assertTrue(json.contains("\"menuOptions\":[\"a\\\"b\\\\c\\u000ad\"]"));
        assertTrue(json.contains("\"message\":\"msg\\\"quote\\\"\""));
        assertTrue(json.contains("\"gold\":25"));
        assertTrue(json.contains("\"stairs\":null"));
        // floor == null でも floor ありと同じキーが揃う（Issue #74）。
        assertTrue(json.contains("\"slippery\":[]"));
        assertTrue(json.contains("\"carts\":[]"));
        assertEquals("58.3", GameStateSerializer.fmt1(58.34f));
    }

    @Test
    public void floorGeneratorCartsArePlacedOnOpenEightNeighborFloor() {
        for (int floorNum = 1; floorNum <= 6; floorNum++) {
            Floor floor = FloorGenerator.generate(floorNum, 1000L + floorNum);
            for (Floor.Cart cart : floor.carts) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = cart.x + dx;
                        int ny = cart.y + dy;
                        assertTrue(floor.inBounds(nx, ny));
                        assertEquals(Floor.Tile.FLOOR, floor.tiles[nx][ny]);
                        assertFalse(floor.doors[nx][ny]);
                        if (dx != 0 || dy != 0) {
                            assertNotEquals(cart, floor.cartAt(nx, ny));
                        }
                    }
                }
            }
        }
    }

    @Test
    public void inventoryStackingMergesOverflowsAndRespectsMaxCarry() {
        java.util.List<Item> inv = new java.util.ArrayList<Item>();

        // 持ち物上限は24枠（Issue #76）。
        assertEquals(24, MallScreen.MAX_INVENTORY);
        assertEquals(20, Item.Kind.MARBLE.maxStack);
        assertEquals(10, Item.Kind.BATTERY.maxStack);
        assertEquals(8, Item.Kind.GOLF_BALL.maxStack);
        assertEquals(10, Item.Kind.DARTS.maxStack);
        assertEquals(1, Item.Kind.BOWLING_BALL.maxStack);

        // ビー玉を21個拾うと20個の束＋新枠1個になる。
        for (int i = 0; i < 20; i++) {
            assertEquals(Item.AddResult.ADDED_ALL,
                    Item.addToInventory(inv, new Item(Item.Kind.MARBLE, 0, 0), MallScreen.MAX_INVENTORY));
        }
        assertEquals(1, inv.size());
        assertEquals(20, inv.get(0).count);

        assertEquals(Item.AddResult.ADDED_ALL,
                Item.addToInventory(inv, new Item(Item.Kind.MARBLE, 0, 0), MallScreen.MAX_INVENTORY));
        assertEquals(2, inv.size());
        assertEquals(20, inv.get(0).count);
        assertEquals(1, inv.get(1).count);

        // 残り22枠をドリンクで埋めて満杯（24/24）にする。
        for (int i = 0; i < 22; i++) {
            assertEquals(Item.AddResult.ADDED_ALL,
                    Item.addToInventory(inv, new Item(Item.Kind.DRINK, 0, 0), MallScreen.MAX_INVENTORY));
        }
        assertEquals(24, inv.size());

        // 満杯でも既存のビー玉スタック（1/20）には加算できる。
        assertEquals(Item.AddResult.ADDED_ALL,
                Item.addToInventory(inv, new Item(Item.Kind.MARBLE, 0, 0), MallScreen.MAX_INVENTORY));
        assertEquals(24, inv.size());
        assertEquals(2, inv.get(1).count);

        // 満杯で既存スタックがない別種は拾えない。
        assertEquals(Item.AddResult.FULL,
                Item.addToInventory(inv, new Item(Item.Kind.DARTS, 0, 0), MallScreen.MAX_INVENTORY));

        // ボーリング玉は束ねず1個1枠、最大2個まで。
        java.util.List<Item> bowlingInv = new java.util.ArrayList<Item>();
        assertEquals(Item.AddResult.ADDED_ALL,
                Item.addToInventory(bowlingInv, new Item(Item.Kind.BOWLING_BALL, 0, 0), MallScreen.MAX_INVENTORY));
        assertEquals(Item.AddResult.ADDED_ALL,
                Item.addToInventory(bowlingInv, new Item(Item.Kind.BOWLING_BALL, 0, 0), MallScreen.MAX_INVENTORY));
        assertEquals(2, bowlingInv.size());
        assertEquals(1, bowlingInv.get(0).count);
        assertEquals(Item.AddResult.MAX_CARRY,
                Item.addToInventory(bowlingInv, new Item(Item.Kind.BOWLING_BALL, 0, 0), MallScreen.MAX_INVENTORY));
    }

    @Test
    public void testMoveInventoryColumn() {
        // 1列表示（10個以下）では左右移動しない
        assertEquals(0, MallOverlayRenderer.moveInventoryColumn(0, 0));
        assertEquals(3, MallOverlayRenderer.moveInventoryColumn(3, 10));

        // 11個（2列・1列あたり6行：左0..5、右6..10）
        assertEquals(6, MallOverlayRenderer.moveInventoryColumn(0, 11));
        assertEquals(10, MallOverlayRenderer.moveInventoryColumn(4, 11));
        // 左列末尾（5）は右列に対応する行がないため末尾（10）へ丸める
        assertEquals(10, MallOverlayRenderer.moveInventoryColumn(5, 11));
        // 右列から左列への折り返し
        assertEquals(0, MallOverlayRenderer.moveInventoryColumn(6, 11));
        assertEquals(4, MallOverlayRenderer.moveInventoryColumn(10, 11));

        // 24個（2列・1列あたり12行：左0..11、右12..23）
        assertEquals(12, MallOverlayRenderer.moveInventoryColumn(0, 24));
        assertEquals(23, MallOverlayRenderer.moveInventoryColumn(11, 24));
        assertEquals(11, MallOverlayRenderer.moveInventoryColumn(23, 24));
    }
}
