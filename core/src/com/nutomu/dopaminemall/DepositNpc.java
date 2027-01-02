package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * NPC（カスタム屋／転売ヤー）のフロア配置・預かり純粋ロジック（Issue #151 / #198 / #200）。
 * <ul>
 *   <li>1ラン内完結（ラン開始・リスタート時に {@link #reset()} で全リセット）。</li>
 *   <li>カスタム屋（{@link NpcKind#BLACKSMITH}）：即時カスタム専用（{@link CustomShop} で処理）。</li>
 *   <li>転売ヤー（{@link NpcKind#TRADER}）：任意のアイテム1個を預けてわらしべ長者式に3段階交換し、
 *       3〜5 階後（均等抽選）に必ず再会できる（交換履歴を保持）。</li>
 *   <li>転売ヤーの手数料は {@code 300円 + 預ける物のR × 7円}（300〜1,000円、タイムセール20%オフ）。</li>
 *   <li>受取時に持ち物満杯・所持上限に達している場合はアイテムを失わずNPCが保持し続ける。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class DepositNpc {

    /** 再会までの最小階数オフセット（3階後）。 */
    public static final int MIN_RETURN_OFFSET = 3;
    /** 再会階数オフセットの幅（3, 4, 5 の3通りを均等抽選）。 */
    public static final int RETURN_OFFSET_RANGE = 3;
    /** 未預け時の通常フロア出現率（各NPC種別ごと）。 */
    public static final double NORMAL_SPAWN_CHANCE = 0.25;
    /** わらしべ交換のステップ数（初期アイテム → 1 → 2 → 最終 の3回交換）。 */
    public static final int WARASHIBE_STEPS = 3;
    /** 転売ヤーの基本手数料（円、Issue #198）。 */
    public static final int TRADER_BASE_FEE = 300;
    /** 転売ヤーの預けるアイテムのレアリティ1あたりの追加手数料（円、Issue #198）。 */
    public static final int TRADER_FEE_PER_RARITY = 7;

    /** NPCの種類。 */
    public enum NpcKind {
        /** カスタム屋NPC（Issue #200 より預かり廃止・即時カスタムは CustomShop で処理）。 */
        BLACKSMITH("npc.blacksmith_name", "npc.blacksmith_desc", CustomShop.BASE_FEE, 1.0f, 0.78f, 0.45f),
        /** 転売ヤーNPC（Issue #198 で改名・R連動手数料へ見直し）。 */
        TRADER("npc.trader_name", "npc.trader_desc", TRADER_BASE_FEE, 0.45f, 0.95f, 0.78f);

        public final String nameKey;
        public final String descKey;
        public final int baseFee;
        public final float r;
        public final float g;
        public final float b;

        NpcKind(String nameKey, String descKey, int baseFee, float r, float g, float b) {
            this.nameKey = nameKey;
            this.descKey = descKey;
            this.baseFee = baseFee;
            this.r = r;
            this.g = g;
            this.b = b;
        }

        public String label() {
            return Localization.t(nameKey);
        }

        public String description() {
            return Localization.t(descKey);
        }

        /** フロアイベント（タイムセール20%オフ）を考慮した基本費用（アイテム未選択時の下限円）。 */
        public int effectiveFee(FloorEvent event) {
            return effectiveFee(null, event);
        }

        /**
         * 対象アイテムのレアリティRとフロアイベント（タイムセール20%オフ）を考慮した実効費用（円、Issue #198）。
         * <ul>
         *   <li>カスタム屋：{@code 500 + ベースのR × 10}（500〜1,500円）</li>
         *   <li>転売ヤー：{@code 300 + 預ける物のR × 7}（300〜1,000円）</li>
         * </ul>
         */
        public int effectiveFee(Item item, FloorEvent event) {
            if (this == BLACKSMITH) {
                return CustomShop.feeFor(item, event);
            }
            return traderFeeFor(item, event);
        }
    }

    /** 預け入れ・受取の判定結果。 */
    public enum ActionStatus {
        OK,
        INSUFFICIENT_GOLD,
        ALREADY_DEPOSITED,
        NOT_ENHANCEABLE,
        MAX_ENHANCED,
        INVENTORY_FULL,
        MAX_CARRY,
        NO_ORDER,
        INVALID_ITEM
    }

    /** 1ラン内でNPCに預けている依頼データ。 */
    public static final class DepositOrder {
        public final NpcKind npcKind;
        public final Item depositedItem;
        public final int depositFloor;
        public final int returnFloor;
        public final int fee;
        public final Item resultItem;
        public final List<Item.Kind> tradeHistory;

        public DepositOrder(NpcKind npcKind, Item depositedItem, int depositFloor,
                            int returnFloor, int fee, Item resultItem,
                            List<Item.Kind> tradeHistory) {
            this.npcKind = npcKind;
            this.depositedItem = depositedItem;
            this.depositFloor = depositFloor;
            this.returnFloor = returnFloor;
            this.fee = fee;
            this.resultItem = resultItem;
            this.tradeHistory = tradeHistory == null
                    ? Collections.<Item.Kind>emptyList()
                    : Collections.unmodifiableList(new ArrayList<Item.Kind>(tradeHistory));
        }

        /** わらしべ交換履歴の整形文字列（例：「ドリンク → おにぎり → スイーツ → フライパン」）。 */
        public String formatTradeHistory() {
            if (tradeHistory.isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < tradeHistory.size(); i++) {
                if (i > 0) {
                    sb.append(" → ");
                }
                sb.append(tradeHistory.get(i).label());
            }
            return sb.toString();
        }
    }

    /** 現在のフロアに配置されているNPC実体。 */
    public static final class FloorNpc {
        public final NpcKind kind;
        public final int x;
        public final int y;
        /** true のとき預かり品の返却待ち（再会状態）。 */
        public final boolean returning;

        public FloorNpc(NpcKind kind, int x, int y, boolean returning) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.returning = returning;
        }
    }

    /** 預け入れ実行の結果。 */
    public static final class DepositResult {
        public final ActionStatus status;
        public final DepositOrder order;
        public final boolean unequippedWeapon;
        public final boolean unequippedArmor;
        public final int feePaid;

        DepositResult(ActionStatus status, DepositOrder order,
                      boolean unequippedWeapon, boolean unequippedArmor, int feePaid) {
            this.status = status;
            this.order = order;
            this.unequippedWeapon = unequippedWeapon;
            this.unequippedArmor = unequippedArmor;
            this.feePaid = feePaid;
        }

        static DepositResult error(ActionStatus status) {
            return new DepositResult(status, null, false, false, 0);
        }
    }

    /** 受取実行の結果。 */
    public static final class ClaimResult {
        public final ActionStatus status;
        public final DepositOrder order;
        public final Item receivedItem;

        ClaimResult(ActionStatus status, DepositOrder order, Item receivedItem) {
            this.status = status;
            this.order = order;
            this.receivedItem = receivedItem;
        }

        static ClaimResult error(ActionStatus status, DepositOrder order) {
            return new ClaimResult(status, order, null);
        }
    }

    private final Map<NpcKind, DepositOrder> pendingOrders =
            new EnumMap<NpcKind, DepositOrder>(NpcKind.class);
    private final List<FloorNpc> floorNpcs = new ArrayList<FloorNpc>();

    /** ラン開始・リスタート時に全預かり状態とフロア配置をリセットする。 */
    public void reset() {
        pendingOrders.clear();
        floorNpcs.clear();
    }

    /** 指定NPCに現在預けている依頼（なければ null）。 */
    public DepositOrder getOrder(NpcKind kind) {
        return kind == null ? null : pendingOrders.get(kind);
    }

    /** いずれかのNPCにアイテムを預け中かどうか。 */
    public boolean hasAnyOrder() {
        return !pendingOrders.isEmpty();
    }

    /** 現在のフロアに配置されているNPC一覧（変更不可）。 */
    public List<FloorNpc> floorNpcs() {
        return Collections.unmodifiableList(floorNpcs);
    }

    /** 指定座標にいるNPCを返す（いなければ null）。 */
    public FloorNpc npcAt(int x, int y) {
        for (int i = 0; i < floorNpcs.size(); i++) {
            FloorNpc npc = floorNpcs.get(i);
            if (npc.x == x && npc.y == y) {
                return npc;
            }
        }
        return null;
    }

    /**
     * 転売ヤーの手数料（円、Issue #198）：{@code 300 + 預ける物のR × 7}（300〜1,000円）。
     * タイムセール時は20%オフ（既存ショップ・カスタム屋と統一）。
     */
    public static int traderFeeFor(Item item, FloorEvent event) {
        int rarity = item != null ? Math.max(0, Math.min(100, item.kind.rarity)) : 0;
        int raw = TRADER_BASE_FEE + rarity * TRADER_FEE_PER_RARITY;
        if (event == FloorEvent.SALE) {
            return Math.max(1, (raw * 4) / 5);
        }
        return raw;
    }

    /**
     * カスタム屋・預かりNPCの候補一覧を組み立てる（Issue #235）。
     * 装備中の武器・防具（inventory 外で保持されている場合）を先頭に含め、続けて inventory を並べる。
     * 既に inventory 内に同一参照が含まれている場合は重複追加しない。
     */
    public static List<Item> buildMenuItems(List<Item> inventory, Item equippedWeapon, Item equippedArmor) {
        List<Item> list = new ArrayList<Item>();
        if (equippedWeapon != null && (inventory == null || !containsIdentity(inventory, equippedWeapon))) {
            list.add(equippedWeapon);
        }
        if (equippedArmor != null && equippedArmor != equippedWeapon
                && (inventory == null || !containsIdentity(inventory, equippedArmor))) {
            list.add(equippedArmor);
        }
        if (inventory != null) {
            list.addAll(inventory);
        }
        return list;
    }

    /** リスト内に指定インスタンス（== 同一参照）が含まれるかを返す（Issue #235）。 */
    public static boolean containsIdentity(List<Item> list, Item target) {
        if (list == null || target == null) {
            return false;
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == target) {
                return true;
            }
        }
        return false;
    }

    /** リストから指定インスタンス（== 同一参照）を1件取り除く（Issue #235）。 */
    public static boolean removeByIdentity(List<Item> list, Item target) {
        if (list == null || target == null) {
            return false;
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == target) {
                list.remove(i);
                return true;
            }
        }
        return false;
    }

    /** 指定アイテムが武器・防具かつ未最大強化かを判定する補助メソッド。 */
    public static ActionStatus checkBlacksmithEligibility(Item item) {
        if (item == null) {
            return ActionStatus.INVALID_ITEM;
        }
        if (item.kind.type != Item.Type.WEAPON && item.kind.type != Item.Type.ARMOR) {
            return ActionStatus.NOT_ENHANCEABLE;
        }
        if (item.enhanceLevel >= Item.MAX_ENHANCE) {
            return ActionStatus.MAX_ENHANCED;
        }
        return ActionStatus.OK;
    }

    /** 預け入れ可否を事前判定する（持ち物や所持金は変更しない）。
     * Issue #200 より預かりロジックは交換役（TRADER）専用となり、カスタム屋（BLACKSMITH）は即時処理。 */
    public ActionStatus canDeposit(NpcKind kind, Item item, int playerGold, FloorEvent event) {
        if (kind == null || kind == NpcKind.BLACKSMITH || item == null || item.count <= 0) {
            return ActionStatus.INVALID_ITEM;
        }
        if (pendingOrders.containsKey(kind)) {
            return ActionStatus.ALREADY_DEPOSITED;
        }
        int fee = kind.effectiveFee(item, event);
        if (playerGold < fee) {
            return ActionStatus.INSUFFICIENT_GOLD;
        }
        return ActionStatus.OK;
    }

    /**
     * 持ち物の指定インデックスのアイテムを1個預ける。
     * <ul>
     *   <li>束アイテム（count &gt; 1）は1個だけ預け、残りの束を持ち物に残す。</li>
     *   <li>装備中の武器・防具を預けた場合は結果フラグ（unequippedWeapon/Armor）で通知する。</li>
     *   <li>再会階数は {@code floorNumber + 3..5} を均等抽選する。</li>
     * </ul>
     */
    public DepositResult deposit(NpcKind kind, List<Item> inventory, int inventoryIndex,
                                 Item equippedWeapon, Item equippedArmor,
                                 int playerGold, int floorNumber, FloorEvent event, Random rng) {
        if (inventory == null || inventoryIndex < 0 || inventoryIndex >= inventory.size()) {
            return DepositResult.error(ActionStatus.INVALID_ITEM);
        }
        Item target = inventory.get(inventoryIndex);
        ActionStatus check = canDeposit(kind, target, playerGold, event);
        if (check != ActionStatus.OK) {
            return DepositResult.error(check);
        }

        int fee = kind.effectiveFee(target, event);
        Item depositedSnapshot = copySingleUnit(target);
        boolean unequippedWeapon = false;
        boolean unequippedArmor = false;
        if (target.count > 1) {
            target.count--;
        } else {
            inventory.remove(inventoryIndex);
            if (target == equippedWeapon) {
                unequippedWeapon = true;
            }
            if (target == equippedArmor) {
                unequippedArmor = true;
            }
        }

        int offset = MIN_RETURN_OFFSET + rng.nextInt(RETURN_OFFSET_RANGE);
        int returnFloor = floorNumber + offset;
        List<Item.Kind> history = generateWarashibeChain(depositedSnapshot.kind, returnFloor, rng);
        Item.Kind finalKind = history.get(history.size() - 1);
        Item resultItem = new Item(finalKind, 0, 0, 1);

        DepositOrder order = new DepositOrder(kind, depositedSnapshot, floorNumber,
                returnFloor, fee, resultItem, history);
        pendingOrders.put(kind, order);
        removeFloorNpc(kind);
        return new DepositResult(ActionStatus.OK, order, unequippedWeapon, unequippedArmor, fee);
    }

    /**
     * 再会したNPCから完成品を受け取る。
     * 持ち物満杯または所持上限（maxCarry）に達している場合は注文とNPCを保持したまま失敗を返す。
     */
    public ClaimResult claim(NpcKind kind, List<Item> inventory, int maxInventory) {
        DepositOrder order = pendingOrders.get(kind);
        if (order == null) {
            return ClaimResult.error(ActionStatus.NO_ORDER, null);
        }
        ShopMenu.PurchaseStatus fit = ShopMenu.checkInventoryFit(
                inventory, order.resultItem.kind, order.resultItem.count, maxInventory);
        if (fit == ShopMenu.PurchaseStatus.MAX_CARRY) {
            return ClaimResult.error(ActionStatus.MAX_CARRY, order);
        }
        if (fit != ShopMenu.PurchaseStatus.OK) {
            return ClaimResult.error(ActionStatus.INVENTORY_FULL, order);
        }

        Item received = copySingleUnit(order.resultItem);
        received.count = order.resultItem.count;
        Item.AddResult addRes = Item.addToInventory(inventory, received, maxInventory);
        if (addRes != Item.AddResult.ADDED_ALL) {
            return ClaimResult.error(ActionStatus.INVENTORY_FULL, order);
        }
        pendingOrders.remove(kind);
        removeFloorNpc(kind);
        return new ClaimResult(ActionStatus.OK, order, copySingleUnit(order.resultItem));
    }

    /**
     * 現在フロアに預かりNPCを配置する。
     * <ul>
     *   <li>{@code floorNumber >= order.returnFloor} の預かり依頼があるNPCは必ず配置（再会保証）。</li>
     *   <li>未預けのNPCは非ボス階で {@link #NORMAL_SPAWN_CHANCE} の確率で出現。</li>
     * </ul>
     */
    public void spawnForFloor(Floor floor, int floorNumber, boolean isBossFloor,
                              List<Enemy> enemies, List<Item> items,
                              List<int[]> extraBlocked, Random rng) {
        floorNpcs.clear();
        if (floor == null || rng == null) {
            return;
        }
        NpcKind[] kinds = NpcKind.values();
        for (int i = 0; i < kinds.length; i++) {
            NpcKind kind = kinds[i];
            DepositOrder order = pendingOrders.get(kind);
            if (order != null) {
                if (floorNumber >= order.returnFloor) {
                    int[] pos = pickSpawnTile(floor, enemies, items, extraBlocked, rng, true);
                    if (pos != null) {
                        floorNpcs.add(new FloorNpc(kind, pos[0], pos[1], true));
                    }
                }
            } else if (!isBossFloor) {
                if (rng.nextDouble() < NORMAL_SPAWN_CHANCE) {
                    int[] pos = pickSpawnTile(floor, enemies, items, extraBlocked, rng, false);
                    if (pos != null) {
                        floorNpcs.add(new FloorNpc(kind, pos[0], pos[1], false));
                    }
                }
            }
        }
    }

    /**
     * わらしべ長者式の交換履歴（初期アイテム＋3回の交換＝計4種）を生成する。
     * 返却階のレアリティ上限（+12のゆとり）の範囲で、重複を避けつつ段階的にレアリティが上がるよう抽選する。
     */
    public static List<Item.Kind> generateWarashibeChain(Item.Kind startKind, int returnFloor, Random rng) {
        List<Item.Kind> chain = new ArrayList<Item.Kind>(WARASHIBE_STEPS + 1);
        Item.Kind current = startKind != null ? startKind : Item.Kind.DRINK;
        chain.add(current);

        int maxRarityCap = Math.min(100, (int) Math.round(Item.rarityCapForFloor(Math.max(1, returnFloor))) + 12);
        Item.Kind[] all = Item.Kind.values();

        for (int step = 1; step <= WARASHIBE_STEPS; step++) {
            int stepCeiling = Math.min(100, Math.max(current.rarity + 15,
                    current.rarity + ((maxRarityCap - current.rarity) * step) / WARASHIBE_STEPS + 8));
            stepCeiling = Math.min(maxRarityCap, Math.max(stepCeiling, current.rarity));

            // 1. 現在よりレアリティが高い未登場アイテムを優先
            List<Item.Kind> strictHigher = new ArrayList<Item.Kind>();
            // 2. 現在以上のレアリティの未登場アイテム
            List<Item.Kind> nonDecreasing = new ArrayList<Item.Kind>();
            // 3. キャップ内の任意の未登場アイテム（高レア品預け時のフォールバック）
            List<Item.Kind> anyDistinct = new ArrayList<Item.Kind>();

            for (int i = 0; i < all.length; i++) {
                Item.Kind candidate = all[i];
                if (candidate == Item.Kind.POLISHING_AGENT || chain.contains(candidate)) {
                    continue;
                }
                if (candidate.rarity > current.rarity && candidate.rarity <= stepCeiling) {
                    strictHigher.add(candidate);
                }
                if (candidate.rarity >= current.rarity && candidate.rarity <= Math.max(maxRarityCap, current.rarity)) {
                    nonDecreasing.add(candidate);
                }
                if (candidate.rarity <= Math.max(maxRarityCap, current.rarity)) {
                    anyDistinct.add(candidate);
                }
            }

            List<Item.Kind> pool;
            if (!strictHigher.isEmpty()) {
                pool = strictHigher;
            } else if (!nonDecreasing.isEmpty()) {
                pool = nonDecreasing;
            } else if (!anyDistinct.isEmpty()) {
                pool = anyDistinct;
            } else {
                // 万一全種が対象外なら開始種別以外の任意アイテム
                pool = new ArrayList<Item.Kind>();
                for (int i = 0; i < all.length; i++) {
                    if (all[i] != Item.Kind.POLISHING_AGENT && !chain.contains(all[i])) {
                        pool.add(all[i]);
                    }
                }
            }

            Item.Kind next = pool.isEmpty() ? current : pool.get(rng.nextInt(pool.size()));
            chain.add(next);
            current = next;
        }
        return chain;
    }

    /** アイテム表示名（強化値＋割引シール付き）。 */
    public static String formatItemName(Item item) {
        if (item == null) {
            return "-";
        }
        String name = item.kind.label();
        String enhTag = Item.formatEnhanceTag(item.enhanceLevel);
        if (!enhTag.isEmpty()) {
            name += enhTag;
        }
        if (item.count > 1) {
            name += " x" + item.count;
        }
        return name;
    }

    /** 即時カスタム完了後など、現在フロアから指定NPCを退場させる（Issue #200）。 */
    public void consumeFloorNpc(NpcKind kind) {
        removeFloorNpc(kind);
    }

    private void removeFloorNpc(NpcKind kind) {
        for (int i = floorNpcs.size() - 1; i >= 0; i--) {
            if (floorNpcs.get(i).kind == kind) {
                floorNpcs.remove(i);
            }
        }
    }

    private static Item copySingleUnit(Item src) {
        Item copy = new Item(src.kind, 0, 0, 1);
        copy.enhanceLevel = src.enhanceLevel;
        copy.comboBonusPercent = src.comboBonusPercent;
        copy.comboEffect = src.comboEffect;
        copy.effects.clear();
        copy.effects.addAll(src.effects);
        return copy;
    }

    /** フロアに部屋区分（roomId >= 0）が存在するかを返す（TENANT 等は true、SUPERMARKET/EVENT 等の開放フロアは false）。 */
    public static boolean hasAnyRoom(Floor floor) {
        if (floor == null) {
            return false;
        }
        for (int x = 0; x < floor.w; x++) {
            for (int y = 0; y < floor.h; y++) {
                if (floor.roomId[x][y] >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final int[] DIRS4_X = {1, -1, 0, 0};
    private static final int[] DIRS4_Y = {0, 0, 1, -1};

    private static boolean isDoorOrBossDoor(Floor floor, int x, int y) {
        if (floor.doors[x][y]) {
            return true;
        }
        return (floor.hasBossRoom && x == floor.bossDoorX && y == floor.bossDoorY)
                || (floor.hasBossExitRoom && x == floor.bossExitDoorX && y == floor.bossExitDoorY)
                || floor.isSealedBossDoor(x, y);
    }

    private static boolean isAdjacentToDoor(Floor floor, int x, int y) {
        for (int d = 0; d < 4; d++) {
            int nx = x + DIRS4_X[d];
            int ny = y + DIRS4_Y[d];
            if (floor.inBounds(nx, ny) && isDoorOrBossDoor(floor, nx, ny)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 静的歩行可能マス（{@code floor.isWalkable} かつ既存NPCなし）上の4方向BFS到達マス数を数える（Issue #886）。
     * {@code blockX >= 0} の場合はそのマスを通行不可として仮配置チェックを行う。
     */
    private static int countReachable4Dir(Floor floor, boolean[][] npcBlocked,
                                          int startX, int startY,
                                          int blockX, int blockY,
                                          int[] qx, int[] qy, boolean[][] visited) {
        for (int x = 0; x < floor.w; x++) {
            Arrays.fill(visited[x], false);
        }
        if (!floor.inBounds(startX, startY) || !floor.isWalkable(startX, startY)
                || npcBlocked[startX][startY] || (startX == blockX && startY == blockY)) {
            return 0;
        }
        int head = 0;
        int tail = 0;
        visited[startX][startY] = true;
        qx[tail] = startX;
        qy[tail] = startY;
        tail++;
        while (head < tail) {
            int cx = qx[head];
            int cy = qy[head];
            head++;
            for (int d = 0; d < 4; d++) {
                int nx = cx + DIRS4_X[d];
                int ny = cy + DIRS4_Y[d];
                if (!floor.inBounds(nx, ny) || visited[nx][ny]) {
                    continue;
                }
                if ((nx == blockX && ny == blockY) || npcBlocked[nx][ny] || !floor.isWalkable(nx, ny)) {
                    continue;
                }
                visited[nx][ny] = true;
                qx[tail] = nx;
                qy[tail] = ny;
                tail++;
            }
        }
        return tail;
    }

    private static int[] pickFirstNonDisconnecting(List<int[]> candidates, Floor floor,
                                                   boolean[][] npcBlocked,
                                                   boolean[][] reachableBefore, int beforeCount,
                                                   int[] qx, int[] qy, boolean[][] visited) {
        if (candidates.isEmpty() || beforeCount <= 0) {
            return null;
        }
        for (int i = 0; i < candidates.size(); i++) {
            int[] pos = candidates.get(i);
            int bx = pos[0];
            int by = pos[1];
            if (!reachableBefore[bx][by]) {
                continue;
            }
            int afterCount = countReachable4Dir(
                    floor, npcBlocked, floor.startX, floor.startY, bx, by, qx, qy, visited);
            if (afterCount == beforeCount - 1) {
                return pos;
            }
        }
        return null;
    }

    int[] pickSpawnTile(Floor floor, List<Enemy> enemies, List<Item> items,
                        List<int[]> extraBlocked, Random rng, boolean guarantee) {
        boolean requireRoom = hasAnyRoom(floor);
        List<int[]> preferred = new ArrayList<int[]>();
        List<int[]> fallback = new ArrayList<int[]>();
        for (int x = 1; x < floor.w - 1; x++) {
            for (int y = 1; y < floor.h - 1; y++) {
                // 部屋・通路構造のフロアでは通路（roomId < 0）を塞がないよう部屋内のみに配置する
                if ((requireRoom && floor.roomId[x][y] < 0) || !floor.isWalkable(x, y)) {
                    continue;
                }
                if (floor.hasBossRoom && (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y))) {
                    continue;
                }
                if (isDoorOrBossDoor(floor, x, y)) {
                    continue;
                }
                if (x == floor.startX && y == floor.startY) {
                    continue;
                }
                if (floor.tiles[x][y] == Floor.Tile.STAIRS || floor.tiles[x][y] == Floor.Tile.ESCALATOR) {
                    continue;
                }
                if (npcAt(x, y) != null) {
                    continue;
                }
                if (isOccupied(x, y, floor, enemies, items, extraBlocked)) {
                    continue;
                }
                if (floor.gimmickAt(x, y) == null && !floor.slippery[x][y] && !isAdjacentToDoor(floor, x, y)) {
                    preferred.add(new int[]{x, y});
                } else {
                    fallback.add(new int[]{x, y});
                }
            }
        }

        // 4方向到達性の事前計測（Issue #886）
        boolean[][] npcBlocked = new boolean[floor.w][floor.h];
        for (int i = 0; i < floorNpcs.size(); i++) {
            FloorNpc npc = floorNpcs.get(i);
            if (floor.inBounds(npc.x, npc.y)) {
                npcBlocked[npc.x][npc.y] = true;
            }
        }
        int[] qx = new int[floor.w * floor.h];
        int[] qy = new int[floor.w * floor.h];
        boolean[][] reachableBefore = new boolean[floor.w][floor.h];
        boolean[][] visited = new boolean[floor.w][floor.h];
        int beforeCount = countReachable4Dir(
                floor, npcBlocked, floor.startX, floor.startY, -1, -1, qx, qy, reachableBefore);

        if (!preferred.isEmpty()) {
            Collections.shuffle(preferred, rng);
            if (beforeCount > 0) {
                int[] safe = pickFirstNonDisconnecting(
                        preferred, floor, npcBlocked, reachableBefore, beforeCount, qx, qy, visited);
                if (safe != null) {
                    return safe;
                }
            } else {
                return preferred.get(0);
            }
        }
        if (!fallback.isEmpty()) {
            Collections.shuffle(fallback, rng);
            if (beforeCount > 0) {
                int[] safe = pickFirstNonDisconnecting(
                        fallback, floor, npcBlocked, reachableBefore, beforeCount, qx, qy, visited);
                if (safe != null) {
                    return safe;
                }
            } else {
                return fallback.get(0);
            }
        }
        if (!preferred.isEmpty()) {
            return preferred.get(0);
        }
        if (!fallback.isEmpty()) {
            return fallback.get(0);
        }
        if (!guarantee) {
            return null;
        }
        // 再会保証の最終フォールバック：部屋ありフロアでは部屋内（roomId >= 0）に限定し、ドア／ボスドアを除外して配置
        List<int[]> lastResort = new ArrayList<int[]>();
        for (int x = 1; x < floor.w - 1; x++) {
            for (int y = 1; y < floor.h - 1; y++) {
                if ((!requireRoom || floor.roomId[x][y] >= 0) && floor.isWalkable(x, y)
                        && !floor.isInBossRoom(x, y) && !floor.isInBossExitRoom(x, y)
                        && !isDoorOrBossDoor(floor, x, y)
                        && floor.tiles[x][y] != Floor.Tile.ESCALATOR
                        && floor.tiles[x][y] != Floor.Tile.STAIRS
                        && (x != floor.startX || y != floor.startY)
                        && npcAt(x, y) == null) {
                    lastResort.add(new int[]{x, y});
                }
            }
        }
        if (!lastResort.isEmpty()) {
            int[] safe = pickFirstNonDisconnecting(
                    lastResort, floor, npcBlocked, reachableBefore, beforeCount, qx, qy, visited);
            if (safe != null) {
                return safe;
            }
            return lastResort.get(0);
        }
        return null;
    }

    private static boolean isOccupied(int x, int y, Floor floor,
                                      List<Enemy> enemies, List<Item> items,
                                      List<int[]> extraBlocked) {
        if (floor.cartAt(x, y) != null) {
            return true;
        }
        if (enemies != null) {
            for (int i = 0; i < enemies.size(); i++) {
                Enemy e = enemies.get(i);
                if (e.occupies(x, y)) {
                    return true;
                }
            }
        }
        if (items != null) {
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                if (it.x == x && it.y == y) {
                    return true;
                }
            }
        }
        if (extraBlocked != null) {
            for (int i = 0; i < extraBlocked.size(); i++) {
                int[] p = extraBlocked.get(i);
                if (p != null && p.length >= 2 && p[0] == x && p[1] == y) {
                    return true;
                }
            }
        }
        return false;
    }
}
