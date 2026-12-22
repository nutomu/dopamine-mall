package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 1挑戦（ゲーム開始〜ゲームオーバー）の戦績・初達成記録と、
 * アイテム／装備の永続初入手記録を管理するクラス（Issue #289）。
 * <p>
 * - ボス初討伐の永続判定は既存の {@link Encyclopedia#defeatsOf(Enemy.Kind)} を利用し、
 *   既存の図鑑データと重複保存しない。
 * - 装備・アイテムの初入手は既存の図鑑に記録がないため、共通 Preferences（"dopamine-mall"）の
 *   {@link #KEY_DISCOVERED_ITEMS} へ永続保存する（3プラットフォーム共通・GWT互換）。
 * - 称号行は Issue #265（称号システム拡張）実装後に {@link #ENABLE_NEW_TITLES_DISPLAY} を
 *   有効化するまで非表示とする。
 */
public final class RunRecord {

    /** 装備・アイテムの永続初入手記録キー（Preferences "dopamine-mall" 内）。 */
    public static final String KEY_DISCOVERED_ITEMS = "discovered_items_v1";

    /**
     * ゲームオーバー画面で「新たに得た称号」行を表示するフラグ。
     * Issue #265（称号システム拡張）実装後に true へ切り替える。
     */
    public static final boolean ENABLE_NEW_TITLES_DISPLAY = false;

    private final boolean[] discoveredItems = new boolean[Item.Kind.values().length];
    private int runDefeats = 0;
    private final List<Item.Kind> firstAcquiredItems = new ArrayList<Item.Kind>();
    private final List<Enemy.Kind> firstDefeatedBosses = new ArrayList<Enemy.Kind>();
    private final List<Encyclopedia.Title> newlyUnlockedTitles = new ArrayList<Encyclopedia.Title>();

    public RunRecord() {
        clearAll();
    }

    /** 永続記録と今回の挑戦記録をすべて初期化する（テスト・デバッグ用）。 */
    public void clearAll() {
        for (int i = 0; i < discoveredItems.length; i++) {
            discoveredItems[i] = false;
        }
        resetRun();
    }

    /** 今回の挑戦の戦績・初達成記録のみ初期化する（永続初入手記録は保持）。 */
    public void resetRun() {
        runDefeats = 0;
        firstAcquiredItems.clear();
        firstDefeatedBosses.clear();
        newlyUnlockedTitles.clear();
    }

    /**
     * 装備・アイテムの入手を記録する。
     * 永続記録上「初めて入手した」種別であれば永続記録と今回の挑戦記録へ追加し true を返す。
     */
    public boolean recordItemAcquired(Item.Kind kind) {
        if (kind == null) {
            return false;
        }
        int idx = kind.ordinal();
        if (discoveredItems[idx]) {
            return false;
        }
        discoveredItems[idx] = true;
        if (!firstAcquiredItems.contains(kind)) {
            firstAcquiredItems.add(kind);
        }
        return true;
    }

    /** 指定アイテム／装備をこれまで一度でも入手したことがあるか。 */
    public boolean isItemDiscovered(Item.Kind kind) {
        return kind != null && discoveredItems[kind.ordinal()];
    }

    /**
     * 敵の撃破を記録する。
     * ボス初討伐の永続判定は {@link Encyclopedia#defeatsOf(Enemy.Kind)} == 0（撃破記録前）の結果を
     * 呼び出し側から受け取ることで、図鑑データとの重複保存を避ける。
     *
     * @return この撃破が「今回の挑戦での初討伐ボス」に該当したら true
     */
    public boolean recordEnemyDefeat(Enemy.Kind kind, boolean isBoss,
                                     boolean wasFirstDefeatInEncyclopedia) {
        if (runDefeats < Integer.MAX_VALUE) {
            runDefeats++;
        }
        if (kind == null || !isBoss || !wasFirstDefeatInEncyclopedia) {
            return false;
        }
        if (!firstDefeatedBosses.contains(kind)) {
            firstDefeatedBosses.add(kind);
            return true;
        }
        return false;
    }

    /** 今回の挑戦中に新たに解放された称号を記録する（Issue #265 実装後の表示用フック）。 */
    public void recordTitleUnlocked(Encyclopedia.Title title) {
        if (title == null || title == Encyclopedia.Title.NONE) {
            return;
        }
        if (!newlyUnlockedTitles.contains(title)) {
            newlyUnlockedTitles.add(title);
        }
    }

    /** 今回の挑戦の総討伐数。 */
    public int runDefeats() {
        return runDefeats;
    }

    /** 今回の挑戦で初めて入手した装備・アイテム一覧（入手順・重複なし）。 */
    public List<Item.Kind> firstAcquiredItems() {
        return Collections.unmodifiableList(firstAcquiredItems);
    }

    /** 今回の挑戦で初めて討伐したボス一覧（討伐順・重複なし）。 */
    public List<Enemy.Kind> firstDefeatedBosses() {
        return Collections.unmodifiableList(firstDefeatedBosses);
    }

    /**
     * ゲームオーバー画面に表示する「新たに得た称号」一覧。
     * Issue #265 実装前（{@link #ENABLE_NEW_TITLES_DISPLAY} == false）は常に空を返す。
     */
    public List<Encyclopedia.Title> newlyUnlockedTitlesForDisplay() {
        if (!ENABLE_NEW_TITLES_DISPLAY) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(newlyUnlockedTitles);
    }

    /** 「今回の挑戦で得たもの」セクションに表示すべき項目が1件以上あるか。 */
    public boolean hasRunDiscoveries() {
        return !firstAcquiredItems.isEmpty()
                || !firstDefeatedBosses.isEmpty()
                || !newlyUnlockedTitlesForDisplay().isEmpty();
    }

    /** 永続保存用のコンパクト文字列へシリアライズする。 */
    public String serializeDiscoveredItems() {
        StringBuilder sb = new StringBuilder();
        Item.Kind[] kinds = Item.Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            if (!discoveredItems[i]) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(kinds[i].name());
        }
        return sb.toString();
    }

    /**
     * シリアライズ文字列から永続初入手記録を復元する。
     * 壊れたデータ・未知の種別名は例外を投げずに無視する。
     */
    public void deserializeDiscoveredItems(String raw) {
        for (int i = 0; i < discoveredItems.length; i++) {
            discoveredItems[i] = false;
        }
        if (raw == null || raw.isEmpty()) {
            return;
        }
        String[] tokens = raw.split(";");
        for (int i = 0; i < tokens.length; i++) {
            Item.Kind kind = parseItemKind(tokens[i]);
            if (kind != null) {
                discoveredItems[kind.ordinal()] = true;
            }
        }
    }

    /** Preferences（"dopamine-mall"）から永続初入手記録を読み込む。 */
    public void loadFromPreferences() {
        try {
            if (Gdx.app == null) {
                return;
            }
            Preferences prefs = Gdx.app.getPreferences(Encyclopedia.PREFS_NAME);
            String raw = prefs.getString(KEY_DISCOVERED_ITEMS, "");
            deserializeDiscoveredItems(raw);
        } catch (Exception ignored) {
            for (int i = 0; i < discoveredItems.length; i++) {
                discoveredItems[i] = false;
            }
        }
    }

    /** Preferences（"dopamine-mall"）へ永続初入手記録を保存する。 */
    public void saveToPreferences() {
        try {
            if (Gdx.app == null) {
                return;
            }
            Preferences prefs = Gdx.app.getPreferences(Encyclopedia.PREFS_NAME);
            prefs.putString(KEY_DISCOVERED_ITEMS, serializeDiscoveredItems());
            prefs.flush();
        } catch (Exception ignored) {
            // ストレージ制限のある環境でもゲーム進行を止めない。
        }
    }

    private static Item.Kind parseItemKind(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Item.Kind.valueOf(trimmed);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
