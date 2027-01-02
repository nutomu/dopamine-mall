package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;

/**
 * カスタム屋（魔改造・修理）の新UI画面状態と遷移ロジック（Issue #492 第2PR）。
 * <ul>
 *   <li>入口メニュー（魔改造する／修理する／やめる）を起点とし、魔改造・修理の完了後は入口メニューへ戻る。</li>
 *   <li>魔改造は4ステップ（ベース→くっつけるアイテム→合成効果→付与効果）＋確認画面で構成し、
 *       選択肢が1つしかないステップも飛ばさず表示する。</li>
 *   <li>Bボタン（戻る操作）は全画面で「ひとつ前に戻る」に統一し（入口メニューのみ閉じる）、
 *       Selectボタンで会話自体を即時終了する（Issue #498）。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換（Java 8）で単体テスト可能。
 */
public final class CustomShopSession {

    /** カスタム屋の画面モード。 */
    public enum Screen {
        /** 入口メニュー（魔改造する／修理する／やめる）。 */
        ENTRY,
        /** 修理画面（マイナス強化値装備リスト＋詳細＋修理費用＋修理する）。 */
        REPAIR,
        /** 魔改造 1/4：ベースを選択。 */
        STEP1_BASE,
        /** 魔改造 2/4：くっつけるアイテムを選択。 */
        STEP2_MATERIAL,
        /** 魔改造 3/4：合成効果を選択。 */
        STEP3_COMBO,
        /** 魔改造 4/4：付与効果を選択。 */
        STEP4_EFFECTS,
        /** 魔改造 確認画面。 */
        CONFIRM
    }

    /** 入口メニューの選択肢インデックス。 */
    public static final int ENTRY_CUSTOMIZE = 0;
    public static final int ENTRY_REPAIR = 1;
    public static final int ENTRY_LEAVE = 2;
    public static final int ENTRY_OPTION_COUNT = 3;

    private Screen screen = Screen.ENTRY;
    private int entryCursor = ENTRY_CUSTOMIZE;
    private int repairCursor = 0;
    private int itemCursor = 0;
    private int baseIndex = -1;
    private int materialIndex = -1;
    private boolean replaceCombo = true;
    private int comboCursor = 0;
    private ComboEffect lockedCandidateCombo = null;
    private boolean[] effectMask = new boolean[0];
    private int effectCursor = 0;
    private NpcDialog.Stage lastDoneStage = null;

    private final List<Item> repairableScratch = new ArrayList<Item>();
    private final List<Item> selectableScratch = new ArrayList<Item>();
    private int[] selectableIndicesScratch = new int[32];
    private int selectableCount = 0;

    /** 会話開始時にセッションを入口メニュー（初期カーソル：魔改造する）へ初期化する。 */
    public void reset() {
        screen = Screen.ENTRY;
        entryCursor = ENTRY_CUSTOMIZE;
        repairCursor = 0;
        itemCursor = 0;
        baseIndex = -1;
        materialIndex = -1;
        replaceCombo = true;
        comboCursor = 0;
        lockedCandidateCombo = null;
        effectMask = new boolean[0];
        effectCursor = 0;
        lastDoneStage = null;
    }

    /** 魔改造・修理の完了後に入口メニューへ戻り、完了台詞を保持する（Issue #492）。 */
    public void returnToEntry(NpcDialog.Stage doneStage) {
        reset();
        lastDoneStage = doneStage;
    }

    public Screen screen() {
        return screen;
    }

    public int entryCursor() {
        return entryCursor;
    }

    public void setEntryCursor(int index) {
        if (index >= 0 && index < ENTRY_OPTION_COUNT) {
            entryCursor = index;
            lastDoneStage = null;
        }
    }

    public int repairCursor() {
        return repairCursor;
    }

    public void setRepairCursor(int index, int repairableCount) {
        if (repairableCount <= 0) {
            repairCursor = 0;
            return;
        }
        repairCursor = Math.max(0, Math.min(index, repairableCount - 1));
    }

    public int itemCursor() {
        return itemCursor;
    }

    public void setItemCursor(int index, int itemCount) {
        if (itemCount <= 0) {
            itemCursor = 0;
            return;
        }
        itemCursor = Math.max(0, Math.min(index, itemCount - 1));
    }

    public int baseIndex() {
        return baseIndex;
    }

    public int materialIndex() {
        return materialIndex;
    }

    public boolean replaceCombo() {
        return replaceCombo;
    }

    public void setReplaceCombo(boolean replace) {
        replaceCombo = replace;
    }

    public int comboCursor() {
        return comboCursor;
    }

    public void setComboCursor(int cursor) {
        comboCursor = Math.max(0, cursor);
    }

    /** Step3 プレビュー生成時点で確定済みの合成効果候補（未確定なら null）。 */
    public ComboEffect lockedCandidateCombo() {
        return lockedCandidateCombo;
    }

    public boolean[] effectMask() {
        return effectMask;
    }

    public int effectCursor() {
        return effectCursor;
    }

    public void setEffectCursor(int cursor) {
        effectCursor = Math.max(0, cursor);
    }

    public NpcDialog.Stage lastDoneStage() {
        return lastDoneStage;
    }

    public void clearLastDoneStage() {
        lastDoneStage = null;
    }

    /** 魔改造4ステップの現在ステップ番号（1..4）。それ以外の画面では 0 を返す。 */
    public int flowStepNumber() {
        if (screen == Screen.STEP1_BASE) return 1;
        if (screen == Screen.STEP2_MATERIAL) return 2;
        if (screen == Screen.STEP3_COMBO) return 3;
        if (screen == Screen.STEP4_EFFECTS) return 4;
        return 0;
    }

    /** マイナス強化値の修理対象装備だけを抽出して再利用リストへ格納する。 */
    public List<Item> collectRepairableItems(List<Item> allItems) {
        repairableScratch.clear();
        if (allItems != null) {
            for (int i = 0; i < allItems.size(); i++) {
                Item it = allItems.get(i);
                if (CustomShop.isRepairable(it)) {
                    repairableScratch.add(it);
                }
            }
        }
        if (repairableScratch.isEmpty()) {
            repairCursor = 0;
        } else if (repairCursor >= repairableScratch.size()) {
            repairCursor = repairableScratch.size() - 1;
        }
        return repairableScratch;
    }

    /**
     * 魔改造ステップ1（ベース選択）またはステップ2（くっつけるアイテム選択）で選択可能なアイテムだけを
     * 抽出して再利用リストへ格納する（Issue #918）。
     * <ul>
     *   <li>STEP1_BASE: {@link CustomShop#isEligibleBase(Item)} を満たす装備のみ。</li>
     *   <li>STEP2_MATERIAL: 選択中のベース自身（{@code i == baseIndex}）を除いた全アイテム。</li>
     * </ul>
     */
    public List<Item> collectSelectableItems(List<Item> allItems) {
        selectableScratch.clear();
        selectableCount = 0;
        if (allItems != null && (screen == Screen.STEP1_BASE || screen == Screen.STEP2_MATERIAL)) {
            int n = allItems.size();
            if (selectableIndicesScratch.length < n) {
                selectableIndicesScratch = new int[n];
            }
            for (int i = 0; i < n; i++) {
                Item it = allItems.get(i);
                boolean include = (screen == Screen.STEP1_BASE)
                        ? CustomShop.isEligibleBase(it)
                        : (i != baseIndex);
                if (include) {
                    selectableScratch.add(it);
                    selectableIndicesScratch[selectableCount++] = i;
                }
            }
        }
        if (selectableScratch.isEmpty()) {
            itemCursor = 0;
        } else if (itemCursor >= selectableScratch.size()) {
            itemCursor = selectableScratch.size() - 1;
        }
        return selectableScratch;
    }

    /**
     * 現在の選択リスト上のカーソル位置に対応する元インベントリのインデックスを返す。
     * 対象外・範囲外の場合は -1。
     */
    public int selectableInventoryIndex(int displayCursor, List<Item> allItems) {
        collectSelectableItems(allItems);
        if (displayCursor < 0 || displayCursor >= selectableCount) {
            return -1;
        }
        return selectableIndicesScratch[displayCursor];
    }

    private int displayIndexForInventory(int inventoryIndex, List<Item> allItems) {
        collectSelectableItems(allItems);
        for (int i = 0; i < selectableCount; i++) {
            if (selectableIndicesScratch[i] == inventoryIndex) {
                return i;
            }
        }
        return 0;
    }

    /** 現在のベース・くっつけるアイテムからプレビューを生成する（未選択時は null）。 */
    public CustomShop.Preview currentPreview(List<Item> allItems, FloorEvent event) {
        if (allItems == null || baseIndex < 0 || baseIndex >= allItems.size()
                || materialIndex < 0 || materialIndex >= allItems.size()) {
            return null;
        }
        return CustomShop.preview(allItems.get(baseIndex), allItems.get(materialIndex), event,
                lockedCandidateCombo, null);
    }

    /** 入口メニューから「魔改造する」へ遷移する。 */
    public void enterCustomize(List<Item> allItems) {
        lastDoneStage = null;
        screen = Screen.STEP1_BASE;
        baseIndex = -1;
        materialIndex = -1;
        itemCursor = 0;
        collectSelectableItems(allItems);
    }

    /** 入口メニューから「修理する」へ遷移する。 */
    public void enterRepair(List<Item> allItems) {
        lastDoneStage = null;
        screen = Screen.REPAIR;
        collectRepairableItems(allItems);
        repairCursor = 0;
    }

    /**
     * ステップ1でベース装備を確定し、ステップ2（くっつけるアイテム選択）へ進む。
     * 不正な場合は画面を遷移させずステータスを返す。
     */
    public CustomShop.Status confirmBase(int index, List<Item> allItems) {
        if (screen != Screen.STEP1_BASE || allItems == null || index < 0 || index >= allItems.size()) {
            return CustomShop.Status.INVALID_BASE;
        }
        Item base = allItems.get(index);
        if (!CustomShop.isEligibleBase(base)) {
            return CustomShop.Status.INVALID_BASE;
        }
        baseIndex = index;
        materialIndex = -1;
        lockedCandidateCombo = null;
        itemCursor = 0;
        screen = Screen.STEP2_MATERIAL;
        collectSelectableItems(allItems);
        return CustomShop.Status.OK;
    }

    /**
     * ステップ2でくっつけるアイテムを確定し、ステップ3（合成効果選択）へ進む。
     * 選択肢が1択でも飛ばさず必ずステップ3を表示する（Issue #492）。
     */
    public CustomShop.Status confirmMaterial(int index, List<Item> allItems, FloorEvent event) {
        return confirmMaterial(index, allItems, event, null);
    }

    public CustomShop.Status confirmMaterial(int index, List<Item> allItems, FloorEvent event,
                                             java.util.Random rng) {
        if (screen != Screen.STEP2_MATERIAL || allItems == null || index < 0 || index >= allItems.size()) {
            return CustomShop.Status.INVALID_MATERIAL;
        }
        if (index == baseIndex) {
            return CustomShop.Status.SAME_ITEM;
        }
        materialIndex = index;
        lockedCandidateCombo = ComboEffect.fromCustomization(
                allItems.get(baseIndex), allItems.get(materialIndex), rng);
        CustomShop.Preview prev = currentPreview(allItems, event);
        if (prev == null) {
            materialIndex = -1;
            lockedCandidateCombo = null;
            return CustomShop.Status.INVALID_MATERIAL;
        }
        if (prev.canChooseComboKeepOrReplace) {
            replaceCombo = false; // 初期選択：今の合成効果を維持（プレビュー準拠）
            comboCursor = 0;
        } else {
            // 新規合成候補ありなら付与、候補外（R<75高R限定防具等）なら既存維持
            replaceCombo = (prev.candidateComboEffect != null);
            comboCursor = 1;     // 決定ボタンへ直接フォーカス（1押しで次へ進める）
        }
        effectMask = CustomShop.initialEffectSelection(prev.effectCandidates);
        effectCursor = effectMask.length <= CustomShop.MAX_EFFECTS ? effectMask.length : 0;
        screen = Screen.STEP3_COMBO;
        return CustomShop.Status.OK;
    }

    /** ステップ3のラジオ選択肢数（既存合成効果があれば2、未魔改造なら1）。 */
    public static int comboRadioOptionCount(CustomShop.Preview prev) {
        return (prev != null && prev.canChooseComboKeepOrReplace) ? 2 : 1;
    }

    /** ステップ3のフォーカス可能項目数（ラジオ選択肢＋決定ボタン）。 */
    public static int comboFocusCount(CustomShop.Preview prev) {
        return comboRadioOptionCount(prev) + 1;
    }

    /**
     * ステップ3でA/Enterを押した際の処理。
     * ラジオ項目上ならその項目を選択して決定ボタンへフォーカス移動（戻り値 false）、
     * 決定ボタン上（または1択時）ならステップ4へ遷移（戻り値 true）。
     */
    public boolean confirmComboStep(CustomShop.Preview prev) {
        if (screen != Screen.STEP3_COMBO || prev == null) {
            return false;
        }
        int radioCount = comboRadioOptionCount(prev);
        if (radioCount == 1) {
            replaceCombo = (prev.candidateComboEffect != null);
            enterStep4(prev);
            return true;
        }
        if (comboCursor == 0) {
            replaceCombo = false;
            comboCursor = radioCount;
            return false;
        }
        if (comboCursor == 1) {
            replaceCombo = true;
            comboCursor = radioCount;
            return false;
        }
        enterStep4(prev);
        return true;
    }

    /** ステップ3の決定ボタンを直接押してステップ4へ進む。 */
    public boolean advanceFromComboToEffects(CustomShop.Preview prev) {
        if (screen != Screen.STEP3_COMBO || prev == null) {
            return false;
        }
        if (!prev.canChooseComboKeepOrReplace) {
            replaceCombo = true;
        }
        enterStep4(prev);
        return true;
    }

    private void enterStep4(CustomShop.Preview prev) {
        int candCount = prev.effectCandidates.size();
        if (effectMask == null || effectMask.length != candCount) {
            effectMask = CustomShop.initialEffectSelection(prev.effectCandidates);
        }
        effectCursor = candCount <= CustomShop.MAX_EFFECTS ? candCount : 0;
        screen = Screen.STEP4_EFFECTS;
    }

    /** ステップ4のフォーカス可能項目数（付与効果候補数＋決定ボタン）。 */
    public int effectFocusCount() {
        return effectMask.length + 1;
    }

    /** ステップ4で指定インデックスの付与効果チェックをトグルする。 */
    public boolean toggleEffect(int index) {
        if (screen != Screen.STEP4_EFFECTS || index < 0 || index >= effectMask.length) {
            return false;
        }
        effectMask[index] = !effectMask[index];
        return true;
    }

    /** ステップ4で現在選択中の付与効果件数。 */
    public int selectedEffectCount() {
        int count = 0;
        for (int i = 0; i < effectMask.length; i++) {
            if (effectMask[i]) {
                count++;
            }
        }
        return count;
    }

    /** ステップ4の決定条件（min(候補数, 2) 件ちょうど）を満たすかどうか。 */
    public boolean isEffectSelectionReady() {
        return CustomShop.isEffectSelectionValid(effectMask.length, selectedEffectCount());
    }

    /**
     * ステップ4で決定ボタンを押して確認画面へ進む。
     * 件数条件を満たさない場合は遷移せず false を返す。
     */
    public boolean advanceFromEffectsToConfirm() {
        if (screen != Screen.STEP4_EFFECTS || !isEffectSelectionReady()) {
            return false;
        }
        screen = Screen.CONFIRM;
        return true;
    }

    /** 現在選択中の付与効果一覧を指定リストへ書き出す（確認画面表示用・ゼロGC）。 */
    public void fillSelectedEffects(CustomShop.Preview prev, List<ItemEffect> out) {
        out.clear();
        if (prev == null || effectMask == null) {
            return;
        }
        int n = Math.min(prev.effectCandidates.size(), effectMask.length);
        for (int i = 0; i < n; i++) {
            if (effectMask[i]) {
                out.add(prev.effectCandidates.get(i).effect);
            }
        }
    }

    /** 上下入力によるカーソル移動。移動できたら true を返す。 */
    public boolean moveVertical(int delta, List<Item> allItems, CustomShop.Preview prev) {
        if (delta == 0) {
            return false;
        }
        switch (screen) {
            case ENTRY:
                entryCursor = (entryCursor + delta + ENTRY_OPTION_COUNT) % ENTRY_OPTION_COUNT;
                lastDoneStage = null;
                return true;
            case REPAIR: {
                List<Item> repairable = collectRepairableItems(allItems);
                if (repairable.isEmpty()) {
                    return false;
                }
                repairCursor = (repairCursor + delta + repairable.size()) % repairable.size();
                return true;
            }
            case STEP1_BASE:
            case STEP2_MATERIAL: {
                List<Item> selectable = collectSelectableItems(allItems);
                int count = selectable.size();
                if (count <= 0) {
                    return false;
                }
                itemCursor = (itemCursor + delta + count) % count;
                return true;
            }
            case STEP3_COMBO: {
                int total = comboFocusCount(prev);
                if (total <= 0) {
                    return false;
                }
                comboCursor = (comboCursor + delta + total) % total;
                if (prev != null && prev.canChooseComboKeepOrReplace) {
                    if (comboCursor == 0) {
                        replaceCombo = false;
                    } else if (comboCursor == 1) {
                        replaceCombo = true;
                    }
                }
                return true;
            }
            case STEP4_EFFECTS: {
                int total = effectFocusCount();
                if (total <= 0) {
                    return false;
                }
                effectCursor = (effectCursor + delta + total) % total;
                return true;
            }
            case CONFIRM:
            default:
                return false;
        }
    }

    /** 左右入力による切替（ステップ3の合成効果ラジオのみ。修理・確認画面は戻るボタン削除済み、Issue #498）。 */
    public boolean moveHorizontal(int delta, CustomShop.Preview prev) {
        if (delta == 0) {
            return false;
        }
        if (screen == Screen.STEP3_COMBO && prev != null && prev.canChooseComboKeepOrReplace) {
            replaceCombo = !replaceCombo;
            comboCursor = replaceCombo ? 1 : 0;
            return true;
        }
        return false;
    }

    /**
     * Bボタンによる「ひとつ前に戻る」処理（Issue #492）。
     * <ul>
     *   <li>入口メニューにいる場合は false を返す（呼び出し元がカスタム屋メニューを閉じる）。</li>
     *   <li>それ以外の全画面では必ず1段階前へ戻り true を返す。</li>
     * </ul>
     */
    public boolean back(List<Item> allItems) {
        switch (screen) {
            case CONFIRM:
                screen = Screen.STEP4_EFFECTS;
                effectCursor = effectMask.length;
                return true;
            case STEP4_EFFECTS:
                screen = Screen.STEP3_COMBO;
                return true;
            case STEP3_COMBO: {
                int prevMaterial = materialIndex;
                screen = Screen.STEP2_MATERIAL;
                materialIndex = -1;
                itemCursor = displayIndexForInventory(prevMaterial, allItems);
                return true;
            }
            case STEP2_MATERIAL: {
                int prevBase = baseIndex;
                screen = Screen.STEP1_BASE;
                baseIndex = -1;
                itemCursor = displayIndexForInventory(prevBase, allItems);
                return true;
            }
            case STEP1_BASE:
            case REPAIR:
                screen = Screen.ENTRY;
                lastDoneStage = null;
                return true;
            case ENTRY:
            default:
                return false;
        }
    }
}
