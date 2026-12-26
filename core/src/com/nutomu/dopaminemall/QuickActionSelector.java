package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;

/**
 * L1集約クイックアクションの純粋状態マシン（Issue #261 / #314 / #330）。
 * <ul>
 *   <li>L1保持で開き、初期状態は常に未選択（{@link Mode#UNSELECTED}、前回モード・選択を記憶しない）。</li>
 *   <li>方向キー（斜め無視）：アイテム選択（{@link Mode#ITEM}）へ切替・選択（上=武器［装備中除く］、右=遠距離、下=消耗品、左=ガジェット）。防具は対象外。同方向再入力でカテゴリ内巡回。</li>
 *   <li>X/Y：DPスキル選択（{@link Mode#DP_SKILL}）へ切替・前後巡回（ヒットアンドアウェイ / 体当たり）。</li>
 *   <li>スキル選択中に方向キーでアイテム側へ、アイテム選択中にX/Yでスキル側へ相互遷移。</li>
 *   <li>未選択または使用不可の項目でAを押しても無反応・ターン非消費。</li>
 *   <li>L1を離したらキャンセル。B・R1はクイックアクション中不使用。A発動後はL1とAの両方を離すまで再入しない。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class QuickActionSelector {

    public enum Mode {
        NONE,
        UNSELECTED,
        ITEM,
        DP_SKILL
    }

    /** 十字スロット方向定数（上=0、右=1、下=2、左=3）。 */
    public static final int DIR_UP = 0;
    public static final int DIR_RIGHT = 1;
    public static final int DIR_DOWN = 2;
    public static final int DIR_LEFT = 3;
    public static final int SLOT_COUNT = 4;

    /** DPスキルのインデックス定数（X/Y巡回およびXメニュー「スキル」タブ共通）。 */
    public static final int DP_SKILL_HIT_AND_AWAY = 0;
    public static final int DP_SKILL_TACKLE = 1;
    public static final int DP_SKILL_COUNT = 2;
    public static final int DP_COST_HIT_AND_AWAY = 10;
    public static final int DP_COST_TACKLE = 12;

    private Mode mode = Mode.NONE;
    private int selectedSlot = -1;
    private int selectedIndex = 0;
    private int selectedDpSkill = -1;

    /** 発動後の再入ロック（L1 と A の両方を離すまで解除しない）。 */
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

    public int selectedDpSkill() {
        return mode == Mode.DP_SKILL ? selectedDpSkill : -1;
    }

    /**
     * L1押下時にクイックアクションを未選択状態で開く（Issue #330）。
     * 再入ロック中や既に開いている場合は開かない。
     */
    public boolean open() {
        if (lockedUntilRelease || isOpen()) {
            return false;
        }
        mode = Mode.UNSELECTED;
        selectedSlot = -1;
        selectedIndex = 0;
        selectedDpSkill = -1;
        return true;
    }

    /** L1を離したときのキャンセル処理。 */
    public void cancel() {
        mode = Mode.NONE;
        selectedSlot = -1;
        selectedIndex = 0;
        selectedDpSkill = -1;
    }

    /**
     * A 発動完了時に呼ぶ：モードを閉じ、L1 と A の両方を離すまで再入ロックを掛ける。
     */
    public void markActivated() {
        mode = Mode.NONE;
        selectedSlot = -1;
        selectedIndex = 0;
        selectedDpSkill = -1;
        lockedUntilRelease = true;
    }

    /**
     * キー解放ごとに呼び出し、L1 と A がすべて離されたら再入ロックを解除する。
     */
    public void updateReleaseLock(boolean l1Held, boolean aHeld) {
        if (lockedUntilRelease && !l1Held && !aHeld) {
            lockedUntilRelease = false;
        }
    }

    /** 強制リセット（フロア遷移・リスタート・ゲームオーバー時）。 */
    public void reset() {
        cancel();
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
     * 方向入力を処理する。斜めは無視。
     * 未選択またはDPスキル選択中ならアイテム選択側へ切替え、別方向ならカテゴリ切替、同方向ならカテゴリ内巡回。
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
        if (mode != Mode.ITEM) {
            mode = Mode.ITEM;
            selectedSlot = dir;
            selectedIndex = 0;
            selectedDpSkill = -1;
            return true;
        }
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

    /**
     * X/Y 入力で DP スキル選択側へ切替・前後巡回する（Issue #330）。
     * {@code delta > 0} で次へ（X）、{@code delta < 0} で前へ（Y）。
     * 未選択またはアイテム選択中から遷移した場合は、正方向なら先頭・負方向なら末尾を選ぶ。
     *
     * @return 選択状態が変化した場合 {@code true}
     */
    public boolean onCycleDpSkill(int delta) {
        if (!isOpen() || delta == 0 || DP_SKILL_COUNT <= 0) {
            return false;
        }
        if (mode != Mode.DP_SKILL) {
            mode = Mode.DP_SKILL;
            selectedSlot = -1;
            selectedIndex = 0;
            selectedDpSkill = delta > 0 ? 0 : (DP_SKILL_COUNT - 1);
            return true;
        }
        int next = ((selectedDpSkill + delta) % DP_SKILL_COUNT + DP_SKILL_COUNT) % DP_SKILL_COUNT;
        if (next == selectedDpSkill) {
            return false;
        }
        selectedDpSkill = next;
        return true;
    }

    /**
     * 十字スロットに対応する {@link Item.Category} を返す（Issue #330 / #333 で持ち物詳細と分類を一元化）。
     * 上=武器、右=遠距離、下=消耗品、左=ガジェット。無効スロットは {@code null}。
     */
    public static Item.Category categoryForSlot(int slot) {
        switch (slot) {
            case DIR_UP:
                return Item.Category.WEAPON;
            case DIR_RIGHT:
                return Item.Category.RANGED;
            case DIR_DOWN:
                return Item.Category.CONSUMABLE;
            case DIR_LEFT:
                return Item.Category.GADGET;
            default:
                return null;
        }
    }

    /**
     * 指定スロットに属するアイテム一覧を返す（Issue #261 / #330 / #333）。
     * 上=武器（装備中除く）、右=遠距離、下=消耗品（防具は対象外）、左=ガジェット。
     */
    public static List<Item> itemsForSlot(int slot, List<Item> inventory, Item equippedWeapon) {
        List<Item> result = new ArrayList<Item>();
        fillItemsForSlot(slot, inventory, equippedWeapon, result);
        return result;
    }

    /**
     * 指定スロットに属するアイテム一覧を呼び出し側バッファへ詰め替える（毎フレーム生成削減、Issue #491）。
     * 呼び出し前に {@code out} を {@code clear()} するため、スロット別の専用バッファを渡すこと。
     */
    public static void fillItemsForSlot(int slot, List<Item> inventory, Item equippedWeapon, List<Item> out) {
        if (out == null) {
            return;
        }
        out.clear();
        Item.Category targetCategory = categoryForSlot(slot);
        if (targetCategory == null || inventory == null) {
            return;
        }
        for (int i = 0; i < inventory.size(); i++) {
            Item it = inventory.get(i);
            if (it == null || it.kind.category() != targetCategory) {
                continue;
            }
            if (targetCategory == Item.Category.WEAPON && it == equippedWeapon) {
                continue;
            }
            out.add(it);
        }
    }

    /** 現在アイテム選択モードで選択中のアイテムを返す（未選択・スキルモード・空スロットなら null）。 */
    public Item selectedItem(List<Item> inventory, Item equippedWeapon) {
        if (mode != Mode.ITEM || selectedSlot < 0) {
            return null;
        }
        List<Item> list = itemsForSlot(selectedSlot, inventory, equippedWeapon);
        return selectedItemFromSlotList(list);
    }

    /** 既に抽出済みの選択スロット一覧から現在選択中のアイテムを返す（追加アロケーション回避、Issue #491）。 */
    public Item selectedItemFromSlotList(List<Item> slotList) {
        if (mode != Mode.ITEM || selectedSlot < 0 || slotList == null || slotList.isEmpty()) {
            return null;
        }
        int idx = Math.max(0, Math.min(selectedIndex, slotList.size() - 1));
        return slotList.get(idx);
    }

    /** 同一種別のアイテム残数（所持数）を返す（中間リスト非生成、Issue #491）。 */
    public static int countKindInSlot(int slot, Item.Kind kind, List<Item> inventory, Item equippedWeapon) {
        if (kind == null || inventory == null) {
            return 0;
        }
        Item.Category targetCategory = categoryForSlot(slot);
        if (targetCategory == null || kind.category() != targetCategory) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < inventory.size(); i++) {
            Item it = inventory.get(i);
            if (it == null || it.kind != kind) {
                continue;
            }
            if (targetCategory == Item.Category.WEAPON && it == equippedWeapon) {
                continue;
            }
            count += Math.max(0, it.count);
        }
        return count;
    }

    /**
     * 選択アイテムが現在クイックアクションで使用可能か判定する（使えないものはグレー表示・無反応・ターン非消費）。
     * <ul>
     *   <li>武器：隣接1マス先に敵またはカートがある場合のみ使用可（装備変更せず1回攻撃）。</li>
     *   <li>遠距離：所持していれば常時使用可（射程外でも消費して1ターン経過）。</li>
     *   <li>消耗品：研磨剤は装備武器あり＆最大強化未満のみ使用可。その他消耗品は常時使用可。</li>
     *   <li>ガジェット：所持していれば常時使用可。</li>
     *   <li>防具：クイックアクション対象外（常に不可）。</li>
     * </ul>
     */
    public static boolean isItemUsable(Item item, Item equippedWeapon, boolean hasAdjacentTarget) {
        if (item == null || item.kind.category() == Item.Category.ARMOR) {
            return false;
        }
        if (item.kind.category() == Item.Category.WEAPON) {
            return hasAdjacentTarget;
        }
        if (item.kind == Item.Kind.POLISHING_AGENT) {
            return equippedWeapon != null && equippedWeapon.enhanceLevel < Item.MAX_ENHANCE;
        }
        return true;
    }

    /** 指定DPスキルのDP消費量（%）を返す。 */
    public static int dpSkillCost(int skillIndex) {
        if (skillIndex == DP_SKILL_HIT_AND_AWAY) {
            return DP_COST_HIT_AND_AWAY;
        }
        if (skillIndex == DP_SKILL_TACKLE) {
            return DP_COST_TACKLE;
        }
        return 0;
    }

    /**
     * DPスキルが現在使用可能か判定する（グレー表示・無反応・ターン非消費の基準）。
     */
    public static boolean isDpSkillUsable(int skillIndex, float currentDopamine,
                                          boolean hasHitAndAwayTarget, boolean hasTackleTarget) {
        if (skillIndex == DP_SKILL_HIT_AND_AWAY) {
            return currentDopamine >= DP_COST_HIT_AND_AWAY && hasHitAndAwayTarget;
        }
        if (skillIndex == DP_SKILL_TACKLE) {
            return currentDopamine >= DP_COST_TACKLE && hasTackleTarget;
        }
        return false;
    }
}
