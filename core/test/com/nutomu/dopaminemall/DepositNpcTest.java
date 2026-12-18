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
 * 預かりNPC（リペア屋・トレード商、Issue #151）の単体テスト。
 * 1ラン内完結・3〜5階後の均等抽選・再会保証・強化・わらしべ履歴・
 * 持ち物上限／束／装備中アイテム処理・既存フォント収録文字を検証する。
 */
public class DepositNpcTest {

    @Test
    public void blacksmithEnhancesWeaponAndArmorAndSignalsUnequip() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item coat = new Item(Item.Kind.COAT, 0, 0);
        inv.add(pan);
        inv.add(coat);

        int baseAtk = pan.effectiveAttackBonus();
        int baseDef = coat.effectiveDefenseBonus();

        DepositNpc.DepositResult res = mgr.deposit(
                DepositNpc.NpcKind.BLACKSMITH, inv, 0, pan, coat,
                500, 4, FloorEvent.NONE, new Random(42L));
        assertEquals(DepositNpc.ActionStatus.OK, res.status);
        assertEquals(100, res.feePaid);
        assertTrue(res.unequippedWeapon);
        assertFalse(res.unequippedArmor);
        assertEquals(1, inv.size());
        assertNotNull(mgr.getOrder(DepositNpc.NpcKind.BLACKSMITH));
        assertTrue(res.order.returnFloor >= 7 && res.order.returnFloor <= 9);
        assertEquals(1, res.order.resultItem.enhanceLevel);

        DepositNpc.ClaimResult claim = mgr.claim(DepositNpc.NpcKind.BLACKSMITH, inv, 24);
        assertEquals(DepositNpc.ActionStatus.OK, claim.status);
        assertNull(mgr.getOrder(DepositNpc.NpcKind.BLACKSMITH));
        assertEquals(2, inv.size());
        Item enhancedPan = inv.get(1);
        assertEquals(Item.Kind.FRYING_PAN, enhancedPan.kind);
        assertEquals(1, enhancedPan.enhanceLevel);
        assertEquals(baseAtk + 1, enhancedPan.effectiveAttackBonus());

        // 防具も同様に強化され、effectiveDefenseBonus に +1 が反映される
        DepositNpc.DepositResult armorRes = mgr.deposit(
                DepositNpc.NpcKind.BLACKSMITH, inv, 0, null, coat,
                500, 10, FloorEvent.SALE, new Random(99L));
        assertEquals(DepositNpc.ActionStatus.OK, armorRes.status);
        assertEquals(80, armorRes.feePaid);
        assertFalse(armorRes.unequippedWeapon);
        assertTrue(armorRes.unequippedArmor);

        DepositNpc.ClaimResult armorClaim = mgr.claim(DepositNpc.NpcKind.BLACKSMITH, inv, 24);
        assertEquals(DepositNpc.ActionStatus.OK, armorClaim.status);
        Item enhancedCoat = inv.get(inv.size() - 1);
        assertEquals(Item.Kind.COAT, enhancedCoat.kind);
        assertEquals(1, enhancedCoat.enhanceLevel);
        assertEquals(baseDef + 1, enhancedCoat.effectiveDefenseBonus());
    }

    @Test
    public void blacksmithRejectsInvalidItemsAndMaxEnhanceAndLowGold() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        Item drink = new Item(Item.Kind.DRINK, 0, 0);
        Item maxed = new Item(Item.Kind.BAT, 0, 0);
        maxed.enhanceLevel = Item.MAX_ENHANCE;
        Item umbrella = new Item(Item.Kind.UMBRELLA, 0, 0);
        inv.add(drink);
        inv.add(maxed);
        inv.add(umbrella);

        assertEquals(DepositNpc.ActionStatus.NOT_ENHANCEABLE,
                mgr.deposit(DepositNpc.NpcKind.BLACKSMITH, inv, 0, null, null, 1000, 2, FloorEvent.NONE, new Random(1L)).status);
        assertEquals(DepositNpc.ActionStatus.MAX_ENHANCED,
                mgr.deposit(DepositNpc.NpcKind.BLACKSMITH, inv, 1, null, null, 1000, 2, FloorEvent.NONE, new Random(1L)).status);
        assertEquals(DepositNpc.ActionStatus.INSUFFICIENT_GOLD,
                mgr.deposit(DepositNpc.NpcKind.BLACKSMITH, inv, 2, null, null, 99, 2, FloorEvent.NONE, new Random(1L)).status);
        assertEquals(3, inv.size());
    }

    @Test
    public void traderSplitsStackAndBuildsWarashibeHistory() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        Item darts = new Item(Item.Kind.DARTS, 0, 0, 5);
        inv.add(darts);

        DepositNpc.DepositResult res = mgr.deposit(
                DepositNpc.NpcKind.TRADER, inv, 0, null, null,
                200, 3, FloorEvent.NONE, new Random(1234L));
        assertEquals(DepositNpc.ActionStatus.OK, res.status);
        assertEquals(50, res.feePaid);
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
                    100, 10, FloorEvent.NONE, rng);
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
                DepositNpc.NpcKind.BLACKSMITH, inv, 0, null, null,
                100, 2, FloorEvent.NONE, new Random(77L));
        int returnFloor = res.order.returnFloor;

        Floor floor = FloorGenerator.generate(returnFloor, FloorGenerator.floorSeed(12345L, returnFloor));
        // ボス階であっても返却待ちのNPCは必ず再会配置される
        mgr.spawnForFloor(floor, returnFloor, true, Collections.<Enemy>emptyList(),
                Collections.<Item>emptyList(), Collections.<int[]>emptyList(), new Random(88L));
        DepositNpc.FloorNpc found = null;
        for (DepositNpc.FloorNpc npc : mgr.floorNpcs()) {
            if (npc.kind == DepositNpc.NpcKind.BLACKSMITH) {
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
        assertNull(mgr.getOrder(DepositNpc.NpcKind.BLACKSMITH));
        assertTrue(mgr.floorNpcs().isEmpty());
    }

    @Test
    public void claimWhenInventoryFullOrMaxCarryDoesNotLoseDepositedItem() {
        DepositNpc mgr = new DepositNpc();
        List<Item> inv = new ArrayList<Item>();
        inv.add(new Item(Item.Kind.UMBRELLA, 0, 0));
        mgr.deposit(DepositNpc.NpcKind.BLACKSMITH, inv, 0, null, null,
                100, 2, FloorEvent.NONE, new Random(55L));

        // 持ち物を24枠すべて埋める
        for (int i = 0; i < 24; i++) {
            inv.add(new Item(Item.Kind.DRINK, 0, 0));
        }
        DepositNpc.ClaimResult fullRes = mgr.claim(DepositNpc.NpcKind.BLACKSMITH, inv, 24);
        assertEquals(DepositNpc.ActionStatus.INVENTORY_FULL, fullRes.status);
        // 預かり注文は失われず保持され続ける
        assertNotNull(mgr.getOrder(DepositNpc.NpcKind.BLACKSMITH));
        assertEquals(24, inv.size());

        // 1枠空ければ正常に受け取れる
        inv.remove(0);
        DepositNpc.ClaimResult okRes = mgr.claim(DepositNpc.NpcKind.BLACKSMITH, inv, 24);
        assertEquals(DepositNpc.ActionStatus.OK, okRes.status);
        assertNull(mgr.getOrder(DepositNpc.NpcKind.BLACKSMITH));
        assertEquals(24, inv.size());
        assertEquals(Item.Kind.UMBRELLA, inv.get(23).kind);
        assertEquals(1, inv.get(23).enhanceLevel);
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
                mgr.deposit(DepositNpc.NpcKind.BLACKSMITH, inv, 0, null, null, 100, Math.max(1, f - 5), FloorEvent.NONE, rng);
                mgr.deposit(DepositNpc.NpcKind.TRADER, inv, 0, null, null, 100, Math.max(1, f - 5), FloorEvent.NONE, rng);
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
                    "npc.claim_inv_full", "npc.claim_max_carry"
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
