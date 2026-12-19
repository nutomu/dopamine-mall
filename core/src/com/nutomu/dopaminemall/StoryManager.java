package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * ストーリー表示（最小限：ゲーム開始＋ボス撃破）のイベント定義と既読管理を担うクラス（Issue #169）。
 * - 表示場面は「ゲーム開始時（GAME_START）」と「ボス撃破時（BOSS_*）」の2種類のみ。
 * - 区切りの階数（10階ごと・階層境界）では表示しない。
 * - 一度表示したイベントは既読として Preferences（"dopamine-mall"）へ3プラットフォーム共通で保存し、
 *   2回目以降は再表示しない。
 * - OpenGL 非依存で単体テスト可能、かつ GWT 互換。
 */
public final class StoryManager {

    /** 既存の言語・ミニマップ・図鑑設定と共通の Preferences 名。 */
    public static final String PREFS_NAME = "dopamine-mall";
    /** 既読ストーリーイベント一覧の保存キー。 */
    public static final String KEY_READ_EVENTS = "story_read_v1";
    /** 既読ストーリーをスキップする設定の保存キー（Issue #238 / #240 共有、既定 OFF）。 */
    public static final String KEY_SKIP_READ = "story_skip_read";

    /** ストーリー表示イベント。文章は Localization の story.<id>.title / story.<id>.body で管理する。 */
    public enum Event {
        GAME_START("intro", null, "splash/hero.png"),
        BOSS_PART_TIMER("boss_part_timer", Enemy.Kind.PART_TIMER, "splash/boss_part_timer.png"),
        BOSS_SHIFT_LEADER("boss_shift_leader", Enemy.Kind.SHIFT_LEADER, "splash/boss_shift_leader.png"),
        BOSS_EMPLOYEE("boss_employee", Enemy.Kind.EMPLOYEE, "splash/boss_employee.png"),
        BOSS_ASSISTANT_MANAGER("boss_assistant_manager", Enemy.Kind.ASSISTANT_MANAGER, "splash/boss_assistant_manager.png"),
        BOSS_MANAGER("boss_manager", Enemy.Kind.MANAGER, "splash/boss_manager.png"),
        BOSS_MAD_PART_TIMER("boss_mad_part_timer", Enemy.Kind.MAD_PART_TIMER, "splash/boss_mad_part_timer.png"),
        BOSS_MAD_SHIFT_LEADER("boss_mad_shift_leader", Enemy.Kind.MAD_SHIFT_LEADER, "splash/boss_mad_shift_leader.png"),
        BOSS_MAD_EMPLOYEE("boss_mad_employee", Enemy.Kind.MAD_EMPLOYEE, "splash/boss_mad_employee.png"),
        BOSS_MAD_ASSISTANT_MANAGER("boss_mad_assistant_manager", Enemy.Kind.MAD_ASSISTANT_MANAGER, "splash/boss_mad_assistant_manager.png"),
        BOSS_MAD_MANAGER("boss_mad_manager", Enemy.Kind.MAD_MANAGER, "splash/boss_mad_manager.png"),
        BOSS_ANGEL("boss_angel", Enemy.Kind.ANGEL, "splash/boss_angel.png"),
        BOSS_ARCHANGEL("boss_archangel", Enemy.Kind.ARCHANGEL, "splash/boss_archangel.png");

        /** 既読永続化および Localization キーに使う安定識別子。 */
        public final String id;
        /** ボス撃破イベントの場合は対応する Enemy.Kind、ゲーム開始時は null。 */
        public final Enemy.Kind bossKind;
        /** 原案スプラッシュ画像の内部パス（未配置時は描画側で既存スプライトへフォールバック）。 */
        public final String splashPath;

        Event(String id, Enemy.Kind bossKind, String splashPath) {
            this.id = id;
            this.bossKind = bossKind;
            this.splashPath = splashPath;
        }

        public String titleKey() {
            return "story." + id + ".title";
        }

        public String bodyKey() {
            return "story." + id + ".body";
        }

        public String title() {
            return Localization.t(titleKey());
        }

        public String body() {
            return Localization.t(bodyKey());
        }

        /** ボスの Enemy.Kind に対応するストーリーイベントを返す。非ボス種は null。 */
        public static Event forBoss(Enemy.Kind kind) {
            if (kind == null) {
                return null;
            }
            for (Event e : values()) {
                if (e.bossKind == kind) {
                    return e;
                }
            }
            return null;
        }

        /** 永続化文字列 ID からイベントを復元する。未知・空文字は null。 */
        public static Event fromId(String id) {
            if (id == null || id.isEmpty()) {
                return null;
            }
            for (Event e : values()) {
                if (e.id.equals(id)) {
                    return e;
                }
            }
            return null;
        }
    }

    private final Set<Event> readEvents = new HashSet<Event>();
    private Event activeEvent = null;
    /** 既読のストーリーをスキップするか（既定 false＝OFF。Issue #238 / #240）。 */
    private boolean skipRead = false;

    /** 指定イベントが既読かどうか。 */
    public boolean isRead(Event event) {
        return event != null && readEvents.contains(event);
    }

    /** 既読件数。 */
    public int readCount() {
        return readEvents.size();
    }

    /** 現在ストーリー表示オーバーレイが開いているか。 */
    /** 既読ストーリーのスキップ設定が ON かどうか（既定 false）。 */
    public boolean isSkipRead() {
        return skipRead;
    }

    /** 既読ストーリーのスキップ設定を更新し Preferences へ保存する（Issue #238 / #240）。 */
    public void setSkipRead(boolean skipRead) {
        this.skipRead = skipRead;
        saveToPreferences();
    }

    public boolean isShowing() {
        return activeEvent != null;
    }

    /** 現在表示中のイベント（非表示時は null）。 */
    public Event activeEvent() {
        return activeEvent;
    }

    /**
     * 未読の場合のみストーリーを表示状態にし、既読フラグを立てて保存する。
     * 既に既読または null の場合は何もせず false を返す。
     */
    public boolean triggerIfUnread(Event event) {
        if (event == null || readEvents.contains(event)) {
            return false;
        }
        readEvents.add(event);
        activeEvent = event;
        saveToPreferences();
        return true;
    }

    /** ゲーム開始時の導入ストーリーを未読時のみ表示する。 */
    public boolean triggerGameStart() {
        return triggerIfUnread(Event.GAME_START);
    }

    /** ボス撃破時のストーリーを未読時のみ表示する。 */
    public boolean triggerBossDefeated(Enemy.Kind bossKind) {
        return triggerIfUnread(Event.forBoss(bossKind));
    }

    /** 表示中のストーリーを即座に閉じる（既読フラグは保持する）。 */
    public void dismiss() {
        activeEvent = null;
    }

    /** 既読状態と表示中状態をすべて初期化する。 */
    public void clear() {
        readEvents.clear();
        activeEvent = null;
    }

    /** 既読イベント一覧をカンマ区切り文字列へシリアライズする（宣言順で決定論的）。 */
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Event e : Event.values()) {
            if (readEvents.contains(e)) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(e.id);
            }
        }
        return sb.toString();
    }

    /** シリアライズ済み文字列から既読イベント一覧を復元する。壊れたトークンは安全に無視する。 */
    public void deserialize(String raw) {
        readEvents.clear();
        if (raw == null || raw.isEmpty()) {
            return;
        }
        String[] parts = raw.split(",");
        for (String token : parts) {
            Event e = Event.fromId(token.trim());
            if (e != null) {
                readEvents.add(e);
            }
        }
    }

    /** Preferences（"dopamine-mall"）から既読フラグを読み込む（3プラットフォーム共通）。 */
    public void loadFromPreferences() {
        try {
            if (Gdx.app == null) {
                return;
            }
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            deserialize(prefs.getString(KEY_READ_EVENTS, ""));
            skipRead = prefs.getBoolean(KEY_SKIP_READ, false);
        } catch (Exception ignored) {
            readEvents.clear();
        }
    }

    /** Preferences（"dopamine-mall"）へ既読フラグを保存する（3プラットフォーム共通）。 */
    public void saveToPreferences() {
        try {
            if (Gdx.app == null) {
                return;
            }
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            prefs.putString(KEY_READ_EVENTS, serialize());
            prefs.putBoolean(KEY_SKIP_READ, skipRead);
            prefs.flush();
        } catch (Exception ignored) {
            // ストレージ制限のある環境でもゲーム進行を止めない。
        }
    }

    /** 全ストーリーの日本語文字列（タイトル・本文）を返す（テスト・フォント確認用）。 */
    public static List<String> allLocalizedKeys() {
        List<String> keys = new ArrayList<String>();
        keys.add("story.hint");
        for (Event e : Event.values()) {
            keys.add(e.titleKey());
            keys.add(e.bodyKey());
        }
        return keys;
    }
}
