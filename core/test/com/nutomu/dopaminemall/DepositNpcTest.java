package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * 預かりNPC（カスタム屋・転売ヤー、Issue #151 / #198 / #200）の単体テスト。
 * 1ラン内完結・3〜5階後の均等抽選・再会保証・強化・わらしべ履歴・
 * 持ち物上限／束／装備中アイテム処理・既存フォント収録文字を検証する。
 */
public class DepositNpcTest {

    @Test
    public void traderDepositSignalsUnequipAndAppliesSaleDiscount() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        inv.add(pan);

        int expectedSaleFee = DepositNpc.traderFeeFor(pan, FloorEvent.SALE);
        DepositNpc.DepositResult res = mgr.deposit(
                DepositNpc.NpcKind.TRADER, inv, 0, pan, null,
                expectedSaleFee + 100, 4, FloorEvent.SALE, new Random(42L));
        assertEquals(DepositNpc.ActionStatus.OK, res.status);
        assertEquals(expectedSaleFee, res.feePaid);
        assertEquals(expectedSaleFee, res.order.fee);
        assertTrue(res.unequippedWeapon);
        assertFalse(res.unequippedArmor);
        assertTrue(inv.isEmpty());
        assertNotNull(mgr.getOrder(DepositNpc.NpcKind.TRADER));
        assertTrue(res.order.returnFloor >= 7 && res.order.returnFloor <= 9);

        // Issue #200: カスタム屋（BLACKSMITH）は預かり対象外（即時処理へ移行）
        inv.add(new Item(Item.Kind.UMBRELLA, 0, 0));
        assertEquals(DepositNpc.ActionStatus.INVALID_ITEM,
                mgr.deposit(DepositNpc.NpcKind.BLACKSMITH, inv, 0, null, null,
                        1000, 4, FloorEvent.NONE, new Random(1L)).status);
    }

    @Test
    public void traderSplitsStackAndBuildsWarashibeHistory() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        Item darts = new Item(Item.Kind.DARTS, 0, 0, 5);
        inv.add(darts);

        int expectedFee = DepositNpc.traderFeeFor(darts, FloorEvent.NONE);
        DepositNpc.DepositResult res = mgr.deposit(
                DepositNpc.NpcKind.TRADER, inv, 0, null, null,
                expectedFee + 100, 3, FloorEvent.NONE, new Random(1234L));
        assertEquals(DepositNpc.ActionStatus.OK, res.status);
        assertEquals(expectedFee, res.feePaid);
        // 束アイテムは1個だけ預け、残り4個は持ち物に残る
        assertEquals(1, inv.size());
        assertEquals(4, inv.get(0).count);

        // わらしべ交換履歴は初期＋3段階＝4種、すべて重複なし
        List<Item.Kind> hist = res.order.tradeHistory;
        assertEquals(DepositNpc.WARASHIBE_STEPS + 1, hist.size());
        assertEquals(Item.Kind.DARTS, hist.get(0));
        assertEquals(res.order.resultItem.kind, hist.get(hist.size() - 1));
        assertEquals(hist.size(), new HashSet<Item.Kind>(hist).size());
        String formatted = res.order.formatTradeHistory();
        assertTrue(formatted.contains(" → "));

        DepositNpc.ClaimResult claim = mgr.claim(DepositNpc.NpcKind.TRADER, inv, 24);
        assertEquals(DepositNpc.ActionStatus.OK, claim.status);
        assertEquals(res.order.resultItem.kind, claim.receivedItem.kind);
    }

    @Test
    public void returnFloorOffsetDistributionIsUniformBetweenThreeAndFive() {
        int[] counts = new int[6];
        Random rng = new Random(20261217L);
        for (int i = 0; i < 300; i++) {
            DepositNpc mgr = new DepositNpc();
            List<Item> inv = new ArrayList<Item>();
            inv.add(new Item(Item.Kind.DRINK, 0, 0));
            DepositNpc.DepositResult res = mgr.deposit(
                    DepositNpc.NpcKind.TRADER, inv, 0, null, null,
                    1500, 10, FloorEvent.NONE, rng);
            assertEquals(DepositNpc.ActionStatus.OK, res.status);
            int offset = res.order.returnFloor - 10;
            assertTrue("offset out of 3..5: " + offset, offset >= 3 && offset <= 5);
            counts[offset]++;
        }
        // 300回均等抽選なら各値およそ100回（極端な偏りがないことを検証）
        for (int off = 3; off <= 5; off++) {
            assertTrue("offset " + off + " too rare: " + counts[off], counts[off] >= 65);
            assertTrue("offset " + off + " too frequent: " + counts[off], counts[off] <= 135);
        }
    }

    @Test
    public void reunionIsGuaranteedAtReturnFloorAndResetClearsAllState() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        inv.add(new Item(Item.Kind.UMBRELLA, 0, 0));
        DepositNpc.DepositResult res = mgr.deposit(
                DepositNpc.NpcKind.TRADER, inv, 0, null, null,
                1500, 2, FloorEvent.NONE, new Random(77L));
        int returnFloor = res.order.returnFloor;

        Floor floor = FloorGenerator.generate(returnFloor, FloorGenerator.floorSeed(12345L, returnFloor));
        // ボス階であっても返却待ちのNPCは必ず再会配置される
        mgr.spawnForFloor(floor, returnFloor, true, Collections.<Enemy>emptyList(),
                Collections.<Item>emptyList(), Collections.<int[]>emptyList(), new Random(88L));
        DepositNpc.FloorNpc found = null;
        for (DepositNpc.FloorNpc npc : mgr.floorNpcs()) {
            if (npc.kind == DepositNpc.NpcKind.TRADER) {
                found = npc;
            }
        }
        assertNotNull("returning NPC must spawn on returnFloor", found);
        assertTrue(found.returning);
        assertTrue(floor.isWalkable(found.x, found.y));
        if (DepositNpc.hasAnyRoom(floor)) {
            assertTrue("returning NPC must spawn inside a room (roomId >= 0)", floor.roomId[found.x][found.y] >= 0);
        }

        // ラン終了（リスタート）で全預かり状態・配置がリセットされる
        mgr.reset();
        assertFalse(mgr.hasAnyOrder());
        assertNull(mgr.getOrder(DepositNpc.NpcKind.TRADER));
        assertTrue(mgr.floorNpcs().isEmpty());
    }

    @Test
    public void claimWhenInventoryFullOrMaxCarryDoesNotLoseDepositedItem() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        inv.add(new Item(Item.Kind.UMBRELLA, 0, 0));
        DepositNpc.DepositResult dep = mgr.deposit(DepositNpc.NpcKind.TRADER, inv, 0, null, null,
                1500, 2, FloorEvent.NONE, new Random(55L));
        assertEquals(DepositNpc.ActionStatus.OK, dep.status);
        Item.Kind expectedResultKind = dep.order.resultItem.kind;

        // 持ち物を24枠すべて埋める（結果と被らないよう非スタック品で埋める）
        for (int i = 0; i < 24; i++) {
            inv.add(new Item(Item.Kind.UMBRELLA, 0, 0));
        }
        DepositNpc.ClaimResult fullRes = mgr.claim(DepositNpc.NpcKind.TRADER, inv, 24);
        assertEquals(DepositNpc.ActionStatus.INVENTORY_FULL, fullRes.status);
        // 預かり注文は失われず保持され続ける
        assertNotNull(mgr.getOrder(DepositNpc.NpcKind.TRADER));
        assertEquals(24, inv.size());

        // 1枠空ければ正常に受け取れる
        inv.remove(0);
        DepositNpc.ClaimResult okRes = mgr.claim(DepositNpc.NpcKind.TRADER, inv, 24);
        assertEquals(DepositNpc.ActionStatus.OK, okRes.status);
        assertNull(mgr.getOrder(DepositNpc.NpcKind.TRADER));
        assertEquals(24, inv.size());
        assertEquals(expectedResultKind, okRes.receivedItem.kind);
    }


    @Test
    public void spawnedNpcsAreAlwaysInsideRoomsAndNeverInCorridors() {
        Random rng = new Random(2026121702L);
        int totalSpawned = 0;
        int roomFloorSpawned = 0;
        for (int f = 1; f <= 30; f++) {
            Floor floor = FloorGenerator.generate(f, FloorGenerator.floorSeed(987654L, f));
            boolean boss = Enemy.isBossFloor(f);
            boolean hasRooms = DepositNpc.hasAnyRoom(floor);
            DepositNpc mgr = new DepositNpc();
            // 通常出現と返却再会の両方を検証
            if (f % 2 == 0) {
                List<Item> inv = new ArrayList<Item>();
                inv.add(new Item(Item.Kind.UMBRELLA, 0, 0));
                inv.add(new Item(Item.Kind.DRINK, 0, 0));
                mgr.deposit(DepositNpc.NpcKind.TRADER, inv, 0, null, null, 1500, Math.max(1, f - 5), FloorEvent.NONE, rng);
            }
            mgr.spawnForFloor(floor, f, boss, Collections.<Enemy>emptyList(),
                    Collections.<Item>emptyList(), Collections.<int[]>emptyList(), rng);
            for (DepositNpc.FloorNpc npc : mgr.floorNpcs()) {
                totalSpawned++;
                assertTrue("NPC must be on walkable tile on " + f + "F", floor.isWalkable(npc.x, npc.y));
                if (hasRooms) {
                    roomFloorSpawned++;
                    assertTrue("NPC must be inside a room (roomId >= 0), not corridor on " + f + "F",
                            floor.roomId[npc.x][npc.y] >= 0);
                }
                assertFalse("NPC must not spawn on player start tile",
                        npc.x == floor.startX && npc.y == floor.startY);
            }
        }
        assertTrue("Expected at least 10 NPC spawns across 30 floors", totalSpawned >= 10);
        assertTrue("Expected at least 5 NPC spawns on room-based TENANT floors", roomFloorSpawned >= 5);
    }

    @Test
    public void traderFeeScalesWithRarityAndSaleDiscountAndStaysBelowCustomShop() {
        // R=0（傘）: 300円 / タイムセール 240円
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        assertEquals(0, umbrella.kind.rarity);
        assertEquals(300, DepositNpc.traderFeeFor(umbrella, FloorEvent.NONE));
        assertEquals(240, DepositNpc.traderFeeFor(umbrella, FloorEvent.SALE));
        assertEquals(300, DepositNpc.NpcKind.TRADER.effectiveFee(umbrella, FloorEvent.NONE));
        assertEquals(240, DepositNpc.NpcKind.TRADER.effectiveFee(umbrella, FloorEvent.SALE));

        // R=100（大玉花火）: 1,000円 / タイムセール 800円
        Item crown = new Item(Item.Kind.BIG_FIREWORK, 0, 0);
        assertEquals(100, crown.kind.rarity);
        assertEquals(1000, DepositNpc.traderFeeFor(crown, FloorEvent.NONE));
        assertEquals(800, DepositNpc.traderFeeFor(crown, FloorEvent.SALE));

        // 全アイテム種で 300 + R*7（300〜1,000円）・SALE 20%オフ・常にカスタム屋より軽い序列を検証
        for (Item.Kind kind : Item.Kind.values()) {
            Item item = new Item(kind, 0, 0);
            int clampedR = Math.max(0, Math.min(100, kind.rarity));
            int expectedRaw = 300 + clampedR * 7;
            int expectedSale = Math.max(1, (expectedRaw * 4) / 5);
            int actualRaw = DepositNpc.NpcKind.TRADER.effectiveFee(item, FloorEvent.NONE);
            int actualSale = DepositNpc.NpcKind.TRADER.effectiveFee(item, FloorEvent.SALE);
            assertEquals("raw fee mismatch for " + kind, expectedRaw, actualRaw);
            assertEquals("sale fee mismatch for " + kind, expectedSale, actualSale);
            assertTrue("raw fee out of 300..1000 for " + kind, actualRaw >= 300 && actualRaw <= 1000);
            int customRaw = DepositNpc.NpcKind.BLACKSMITH.effectiveFee(item, FloorEvent.NONE);
            assertEquals(CustomShop.feeFor(item, FloorEvent.NONE), customRaw);
            assertTrue("reseller must stay cheaper than custom shop for " + kind, actualRaw < customRaw);
        }
    }

    @Test
    public void traderDepositRejectsInsufficientGoldAtRScaledFee() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        Item crown = new Item(Item.Kind.BIG_FIREWORK, 0, 0); // R=100 -> 1,000円 (SALE 800円)
        inv.add(crown);

        assertEquals(DepositNpc.ActionStatus.INSUFFICIENT_GOLD,
                mgr.canDeposit(DepositNpc.NpcKind.TRADER, crown, 999, FloorEvent.NONE));
        assertEquals(DepositNpc.ActionStatus.INSUFFICIENT_GOLD,
                mgr.deposit(DepositNpc.NpcKind.TRADER, inv, 0, null, null,
                        999, 5, FloorEvent.NONE, new Random(1L)).status);
        assertEquals(1, inv.size());

        // タイムセール時は800円で不足判定・支払額が一致する
        assertEquals(DepositNpc.ActionStatus.INSUFFICIENT_GOLD,
                mgr.canDeposit(DepositNpc.NpcKind.TRADER, crown, 799, FloorEvent.SALE));
        assertEquals(DepositNpc.ActionStatus.OK,
                mgr.canDeposit(DepositNpc.NpcKind.TRADER, crown, 800, FloorEvent.SALE));
        DepositNpc.DepositResult res = mgr.deposit(
                DepositNpc.NpcKind.TRADER, inv, 0, null, null,
                800, 5, FloorEvent.SALE, new Random(2L));
        assertEquals(DepositNpc.ActionStatus.OK, res.status);
        assertEquals(800, res.feePaid);
        assertEquals(800, res.order.fee);
    }

    @Test
    public void resellerRenameHasNoRemainingTraderStrings() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("転売ヤー", DepositNpc.NpcKind.TRADER.label());
            String[] npcKeys = {
                    "npc.blacksmith_name", "npc.trader_name",
                    "npc.blacksmith_desc", "npc.trader_desc",
                    "npc.header", "npc.deposit_hint",
                    "npc.claim_title", "npc.claim_hint",
                    "npc.claim_deposited", "npc.claim_result",
                    "npc.claim_history_label", "npc.claim_action",
                    "npc.empty_bag", "npc.no_gold",
                    "npc.not_enhanceable", "npc.max_enhanced",
                    "npc.already_deposited",
                    "npc.deposited_blacksmith", "npc.deposited_trader",
                    "npc.claimed_blacksmith", "npc.claimed_trader",
                    "npc.claim_inv_full", "npc.claim_max_carry"
            };
            for (String key : npcKeys) {
                String text = Localization.t(key);
                assertFalse("Old name 'トレード商' remained in " + key + ": " + text, text.contains("トレード商"));
                assertFalse("Old name 'リペア屋' remained in " + key + ": " + text, text.contains("リペア屋"));
            }
            assertEquals("転売ヤーに%sをあずけた（-%s）。", Localization.t("npc.deposited_trader"));
            assertTrue(Localization.t("npc.claimed_trader").contains("転売ヤー"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            assertEquals("RESELLER", DepositNpc.NpcKind.TRADER.label());
            assertEquals("Left %s with Reseller (-%s).", Localization.t("npc.deposited_trader"));
            assertTrue(Localization.t("npc.claimed_trader").contains("Reseller"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void allJapaneseNpcStringsExistInPrebakedFonts() throws Exception {
        String[] fontFiles = {
                "android/assets/fonts/font16.fnt",
                "android/assets/fonts/font24.fnt",
                "android/assets/fonts/font32.fnt"
        };
        List<Set<Character>> fontCharSets = new ArrayList<Set<Character>>();
        for (String path : fontFiles) {
            File f = resolveAssetFile(path);
            assertTrue("Font file missing: " + path, f.exists());
            fontCharSets.add(loadFontChars(f));
        }

        {
            String[] keys = {
                    "npc.blacksmith_name", "npc.trader_name",
                    "npc.blacksmith_desc", "npc.trader_desc",
                    "npc.header", "npc.deposit_hint",
                    "npc.claim_title", "npc.claim_hint",
                    "npc.claim_deposited", "npc.claim_result",
                    "npc.claim_history_label", "npc.claim_action",
                    "npc.tag_ready", "npc.tag_equipped",
                    "npc.tag_max", "npc.tag_invalid",
                    "npc.empty_bag", "npc.no_gold",
                    "npc.not_enhanceable", "npc.max_enhanced",
                    "npc.already_deposited",
                    "npc.deposited_blacksmith", "npc.deposited_trader",
                    "npc.claimed_blacksmith", "npc.claimed_trader",
                    "npc.claim_inv_full", "npc.claim_max_carry",
                    "custom.step_base", "custom.step_material", "custom.step_preview",
                    "custom.tag_base", "custom.no_effects",
                    "custom.preview_enhance", "custom.preview_overflow",
                    "custom.choice_hint", "custom.choice_single",
                    "custom.need_two_items", "custom.same_item",
                    "custom.done", "custom.done_overflow"
            };
            for (String key : keys) {
                String text = Localization.t(key).replace("%d", "").replace("%s", "");
                for (int fi = 0; fi < fontCharSets.size(); fi++) {
                    Set<Character> chars = fontCharSets.get(fi);
                    for (int ci = 0; ci < text.length(); ci++) {
                        char ch = text.charAt(ci);
                        assertTrue("Missing glyph '" + ch + "' in " + fontFiles[fi] + " for key " + key,
                                chars.contains(ch));
                    }
                }
            }
        }
    }

    private static File resolveAssetFile(String relativePath) {
        File direct = new File(relativePath);
        if (direct.exists()) {
            return direct;
        }
        return new File("..", relativePath);
    }

    private static Set<Character> loadFontChars(File file) throws Exception {
        Set<Character> set = new HashSet<Character>();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("char id=")) {
                    int start = "char id=".length();
                    int end = line.indexOf(' ', start);
                    String idStr = end > 0 ? line.substring(start, end) : line.substring(start);
                    set.add((char) Integer.parseInt(idStr.trim()));
                }
            }
        } finally {
            br.close();
        }
        return set;
    }
}
