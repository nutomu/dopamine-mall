package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;

/**
 * クイックアクション（R1＝アイテム、L1＝DPスキル）の「押して方向選択→A発動」統一UIの純粋状態マシン（Issue #261 / #314）。
 * <ul>
 *   <li>R1押下：上=武器（装備中を除く）、右=遠距離、下=ガジェット、左=その他。</li>
 *   <li>L1押下：上=ヒットアンドアウェイ、右=体当たり、下/左=将来拡張用空きスロット。</li>
 *   <li>方向入力でカテゴリ切替、同方向の再入力でカテゴリ内巡回。斜め入力・押しっぱなし巡回は無視する。</li>
 *   <li>使えない項目はグレー表示・無反応・ターン非消費。</li>
 *   <li>R1/L1を離すか B でキャンセル（B履歴戻りは Issue #314 で廃止）。A発動後は R1/L1 と A の両方を離すまで再入しない。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class QuickActionSelector {

    public enum Mode {
        NONE,
        R1_ITEM,
        L1_DP
    }

    /** 十字スロット方向定数（上=0、右=1、下=2、左=3）。 */
    public static final int DIR_UP = 0;
    public static final int DIR_RIGHT = 1;
    public static final int DIR_DOWN = 2;
    public static final int DIR_LEFT = 3;
    public static final int SLOT_COUNT = 4;

    /** L1 DPスキルのスロット定義。下・左は将来4つまで拡張可能。 */
    public static final int DP_SLOT_HIT_AND_AWAY = DIR_UP;
    public static final int DP_SLOT_TACKLE = DIR_RIGHT;
    public static final int DP_COST_HIT_AND_AWAY = 10;
    public static final int DP_COST_TACKLE = 12;

    private Mode mode = Mode.NONE;
    private int selectedSlot = DIR_UP;
    private int selectedIndex = 0;

    /** 最後に使った R1 アイテムの記憶（次回 R1 押下時の初期選択用）。 */
    private int lastItemSlot = DIR_UP;
    private Item.Kind lastItemKind = null;
    /** 最後に使った L1 DP スキルの記憶（次回 L1 押下時の初期選択用）。 */
    private int lastDpSlot = DP_SLOT_HIT_AND_AWAY;

    /** 発動後の再入ロック（R1/L1 と A の両方を離すまで解除しない）。 */
    private boolean lockedUntilRelease = false;

    public Mode mode() {
        return mode;
    }

    public boolean isOpen() {
        return mode != Mode.NONE;
    }

    public boolean isLockedUntilRelease() {
        return lockedUntilRelease;
    }

    public int selectedSlot() {
        return selectedSlot;
    }

    public int selectedIndex() {
        return selectedIndex;
    }

    /**
     * R1押下時にアイテム選択モードを開く。再入ロック中は開かない。
     */
    public boolean openItem(List<Item> inventory, Item equippedWeapon) {
        if (lockedUntilRelease || mode == Mode.R1_ITEM) {
            return false;
        }
        mode = Mode.R1_ITEM;
        // 最後に使ったアイテムが残っていれば初期選択する
        if (lastItemKind != null) {
            List<Item> lastList = itemsForSlot(lastItemSlot, inventory, equippedWeapon);
            for (int i = 0; i < lastList.size(); i++) {
                if (lastList.get(i).kind == lastItemKind) {
                    selectedSlot = lastItemSlot;
                    selectedIndex = i;
                    return true;
                }
            }
        }
        // 残っていない場合は最後のカテゴリ、それも空なら最初の非空カテゴリを選ぶ
        if (!itemsForSlot(lastItemSlot, inventory, equippedWeapon).isEmpty()) {
            selectedSlot = lastItemSlot;
            selectedIndex = 0;
            return true;
        }
        for (int s = 0; s < SLOT_COUNT; s++) {
            if (!itemsForSlot(s, inventory, equippedWeapon).isEmpty()) {
                selectedSlot = s;
                selectedIndex = 0;
                return true;
            }
        }
        selectedSlot = DIR_UP;
        selectedIndex = 0;
        return true;
    }

    /**
     * L1押下時にDPスキル選択モードを開く。再入ロック中は開かない。
     */
    public boolean openDp() {
        if (lockedUntilRelease || mode == Mode.L1_DP) {
            return false;
        }
        mode = Mode.L1_DP;
        selectedSlot = lastDpSlot;
        selectedIndex = 0;
        return true;
    }

    /** R1/L1 を離したとき、または B を押したときのキャンセル処理。 */
    public void cancel() {
        mode = Mode.NONE;
    }

    /**
     * A 発動完了時に呼ぶ：モードを閉じ、R1/L1 と A の両方を離すまで再入ロックを掛ける。
     */
    public void markActivatedItem(int slot, Item.Kind kind) {
        lastItemSlot = slot;
        lastItemKind = kind;
        mode = Mode.NONE;
        lockedUntilRelease = true;
    }

    /**
     * L1 DP スキル発動完了時に呼ぶ：モードを閉じ、再入ロックを掛ける。
     */
    public void markActivatedDp(int slot) {
        lastDpSlot = slot;
        mode = Mode.NONE;
        lockedUntilRelease = true;
    }

    /**
     * キー解放ごとに呼び出し、L1/R1 と A がすべて離されたら再入ロックを解除する。
     */
    public void updateReleaseLock(boolean l1Held, boolean r1Held, boolean aHeld) {
        if (lockedUntilRelease && !l1Held && !r1Held && !aHeld) {
            lockedUntilRelease = false;
        }
    }

    /** 強制リセット（フロア遷移・リスタート・ゲームオーバー時）。 */
    public void reset() {
        mode = Mode.NONE;
        lockedUntilRelease = false;
    }

    /**
     * 方向入力 (dx, dy) を十字スロットへ変換する。
     * 斜め入力（dx != 0 && dy != 0）や (0, 0) は -1 を返して無視する（Issue #261）。
     */
    public static int cardinalSlotFromDelta(int dx, int dy) {
        if (dx != 0 && dy != 0) {
            return -1;
        }
        if (dx == 0 && dy < 0) {
            return DIR_UP;
        }
        if (dx > 0 && dy == 0) {
            return DIR_RIGHT;
        }
        if (dx == 0 && dy > 0) {
            return DIR_DOWN;
        }
        if (dx < 0 && dy == 0) {
            return DIR_LEFT;
        }
        return -1;
    }

    /**
     * 方向入力を処理する。斜めは無視。別方向ならカテゴリ切替、同方向ならカテゴリ内巡回。
     *
     * @return 選択状態が変化した場合 {@code true}
     */
    public boolean onDirection(int dx, int dy, List<Item> inventory, Item equippedWeapon) {
        if (!isOpen()) {
            return false;
        }
        int dir = cardinalSlotFromDelta(dx, dy);
        if (dir < 0) {
            return false;
        }
        if (mode == Mode.L1_DP) {
            if (dir == selectedSlot) {
                return false;
            }
            selectedSlot = dir;
            selectedIndex = 0;
            return true;
        }
        // R1_ITEM
        if (dir != selectedSlot) {
            selectedSlot = dir;
            selectedIndex = 0;
            return true;
        }
        List<Item> list = itemsForSlot(selectedSlot, inventory, equippedWeapon);
        if (list.size() <= 1) {
            return false;
        }
        selectedIndex = (selectedIndex + 1) % list.size();
        return true;
    }

    /** R1 の指定スロットに属するアイテム一覧を返す（装備中武器は除外、Issue #261）。 */
    public static List<Item> itemsForSlot(int slot, List<Item> inventory, Item equippedWeapon) {
        List<Item> result = new ArrayList<Item>();
        if (inventory == null) {
            return result;
        }
        for (int i = 0; i < inventory.size(); i++) {
            Item it = inventory.get(i);
            if (it == null) {
                continue;
            }
            switch (slot) {
                case DIR_UP:
                    if (it.kind.type == Item.Type.WEAPON && it != equippedWeapon) {
                        result.add(it);
                    }
                    break;
                case DIR_RIGHT:
                    if (it.kind.type == Item.Type.ARROW) {
                        result.add(it);
                    }
                    break;
                case DIR_DOWN:
                    // ガジェット（杖等）：将来アイテム追加時にここへ分類する
                    break;
                case DIR_LEFT:
                    if (it.kind.type == Item.Type.CONSUMABLE || it.kind.type == Item.Type.ARMOR) {
                        result.add(it);
                    }
                    break;
                default:
                    break;
            }
        }
        return result;
    }

    /** 現在 R1 で選択中のアイテムを返す（空スロットなら null）。 */
    public Item selectedItem(List<Item> inventory, Item equippedWeapon) {
        if (mode != Mode.R1_ITEM) {
            return null;
        }
        List<Item> list = itemsForSlot(selectedSlot, inventory, equippedWeapon);
        if (list.isEmpty()) {
            return null;
        }
        int idx = Math.max(0, Math.min(selectedIndex, list.size() - 1));
        return list.get(idx);
    }

    /** 同一種別のアイテム残数（所持数）を返す。 */
    public static int countKindInSlot(int slot, Item.Kind kind, List<Item> inventory, Item equippedWeapon) {
        if (kind == null) {
            return 0;
        }
        List<Item> list = itemsForSlot(slot, inventory, equippedWeapon);
        int count = 0;
        for (int i = 0; i < list.size(); i++) {
            Item it = list.get(i);
            if (it.kind == kind) {
                count += Math.max(0, it.count);
            }
        }
        return count;
    }

    /**
     * R1 選択アイテムが現在使用可能か判定する（使えないものはグレー表示・無反応・ターン非消費）。
     * <ul>
     *   <li>武器：隣接1マス先に敵またはカートがある場合のみ使用可（装備変更せず1回攻撃）。</li>
     *   <li>遠距離：所持していれば常時使用可（射程外でも消費して1ターン経過）。</li>
     *   <li>その他：研磨剤は装備武器あり＆最大強化未満のみ使用可。回復・防具は常時使用可。</li>
     * </ul>
     */
    public static boolean isItemUsable(Item item, Item equippedWeapon, boolean hasAdjacentTarget) {
        if (item == null) {
            return false;
        }
        if (item.kind.type == Item.Type.WEAPON) {
            return hasAdjacentTarget;
        }
        if (item.kind == Item.Kind.POLISHING_AGENT) {
            return equippedWeapon != null && equippedWeapon.enhanceLevel < Item.MAX_ENHANCE;
        }
        return true;
    }

    /**
     * L1 DP スキルスロットが現在使用可能か判定する（グレー表示・無反応・ターン非消費の基準）。
     */
    public static boolean isDpSlotUsable(int slot, float currentDopamine,
                                         boolean hasHitAndAwayTarget, boolean hasTackleTarget) {
        if (slot == DP_SLOT_HIT_AND_AWAY) {
            return currentDopamine >= DP_COST_HIT_AND_AWAY && hasHitAndAwayTarget;
        }
        if (slot == DP_SLOT_TACKLE) {
            return currentDopamine >= DP_COST_TACKLE && hasTackleTarget;
        }
        return false;
    }
}
