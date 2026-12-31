package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * ストーリー表示（ゲーム開始・ボス戦闘前掛け合い・ボス撃破後）のイベント定義と既読管理を担うクラス（Issue #169 / #238）。
 * - 既定では毎回表示し、設定「既読ストーリーをスキップ」（skipRead）が ON のときのみ既読イベントをスキップする。
 * - 既読状態・スキップ設定は Preferences（"dopamine-mall"）へ3プラットフォーム共通で永続化する。
 * - 複数行の掛け合い（戦闘前 2〜3 行、50F 店長撃破後 2 行。40F・75F は状況説明のナレーション行を含む）を 1 行ずつ送る状態を管理する。
 * - OpenGL 非依存で単体テスト可能、かつ GWT 互換。
 */
public final class StoryManager {

    /** 既存の言語・ミニマップ・図鑑設定と共通の Preferences 名。 */
    public static final String PREFS_NAME = "dopamine-mall";
    /** 既読ストーリーイベント一覧の保存キー。 */
    public static final String KEY_READ_EVENTS = "story_read_v1";
    /** 既読ストーリーをスキップする設定の保存キー（Issue #238 / #240 共有、既定 OFF）。 */
    public static final String KEY_SKIP_READ = "story_skip_read";
    /** 主人公スプラッシュ画像の内部パス。 */
    public static final String HERO_SPLASH_PATH = "splash/hero.png";

    /** ストーリーイベントの場面種別。 */
    public enum Phase {
        INTRO,
        PRE_BATTLE,
        POST_BATTLE
    }

    /** 話者側（対峙レイアウトでは BOSS＝左、HERO＝右）。NARRATION は話者名・立ち絵なしの状況説明。 */
    public enum Speaker {
        HERO,
        BOSS,
        NARRATION
    }

    /** 1 行分のセリフ定義。 */
    public static final class Line {
        public final Speaker speaker;
        public final String speakerKey;
        public final String textKey;

        public Line(Speaker speaker, String speakerKey, String textKey) {
            this.speaker = speaker;
            this.speakerKey = speakerKey;
            this.textKey = textKey;
        }

        public String speakerName() {
            return speakerKey == null ? "" : Localization.t(speakerKey);
        }

        /** 話者名・立ち絵なしの状況説明行か。 */
        public boolean isNarration() {
            return speaker == Speaker.NARRATION;
        }

        public String text() {
            return Localization.t(textKey);
        }
    }

    private static Line heroLine(String textKey) {
        return new Line(Speaker.HERO, "story.speaker.hero", textKey);
    }

    private static Line bossLine(String speakerKey, String textKey) {
        return new Line(Speaker.BOSS, speakerKey, textKey);
    }

    private static Line narrationLine(String textKey) {
        return new Line(Speaker.NARRATION, null, textKey);
    }

    /** ストーリー表示イベント。文章は Localization で日英管理する。 */
    public enum Event {
        GAME_START("intro", Phase.INTRO, null, HERO_SPLASH_PATH, false,
                heroLine("story.intro.line1")),

        // 戦闘前掛け合い（ボス部屋進入時）
        PRE_BOSS_PART_TIMER("pre_boss_part_timer", Phase.PRE_BATTLE, Enemy.Kind.PART_TIMER,
                "splash/boss_part_timer.png", false,
                bossLine("story.speaker.part_timer", "story.pre_boss_part_timer.line1"),
                heroLine("story.pre_boss_part_timer.line2")),
        PRE_BOSS_SHIFT_LEADER("pre_boss_shift_leader", Phase.PRE_BATTLE, Enemy.Kind.SHIFT_LEADER,
                "splash/boss_shift_leader.png", false,
                bossLine("story.speaker.shift_leader", "story.pre_boss_shift_leader.line1"),
                heroLine("story.pre_boss_shift_leader.line2")),
        PRE_BOSS_EMPLOYEE("pre_boss_employee", Phase.PRE_BATTLE, Enemy.Kind.ELITE_EMPLOYEE,
                "splash/boss_employee.png", false,
                bossLine("story.speaker.employee", "story.pre_boss_employee.line1"),
                heroLine("story.pre_boss_employee.line2")),
        PRE_BOSS_ASSISTANT_MANAGER("pre_boss_assistant_manager", Phase.PRE_BATTLE, Enemy.Kind.ASSISTANT_MANAGER,
                "splash/boss_assistant_manager.png", false,
                narrationLine("story.pre_boss_assistant_manager.line1"),
                heroLine("story.pre_boss_assistant_manager.line2"),
                bossLine("story.speaker.assistant_manager", "story.pre_boss_assistant_manager.line3")),
        PRE_BOSS_MANAGER("pre_boss_manager", Phase.PRE_BATTLE, Enemy.Kind.MANAGER,
                "splash/boss_manager.png", false,
                bossLine("story.speaker.manager", "story.pre_boss_manager.line1"),
                heroLine("story.pre_boss_manager.line2")),
        PRE_BOSS_MAD_PART_TIMER("pre_boss_mad_part_timer", Phase.PRE_BATTLE, Enemy.Kind.MAD_PART_TIMER,
                "splash/boss_mad_part_timer.png", false,
                bossLine("story.speaker.mad_part_timer", "story.pre_boss_mad_part_timer.line1"),
                heroLine("story.pre_boss_mad_part_timer.line2")),
        PRE_BOSS_MAD_SHIFT_LEADER("pre_boss_mad_shift_leader", Phase.PRE_BATTLE, Enemy.Kind.MAD_SHIFT_LEADER,
                "splash/boss_mad_shift_leader.png", false,
                bossLine("story.speaker.mad_shift_leader", "story.pre_boss_mad_shift_leader.line1"),
                heroLine("story.pre_boss_mad_shift_leader.line2")),
        PRE_BOSS_MAD_EMPLOYEE("pre_boss_mad_employee", Phase.PRE_BATTLE, Enemy.Kind.MAD_ELITE_EMPLOYEE,
                "splash/boss_mad_employee.png", false,
                bossLine("story.speaker.mad_employee", "story.pre_boss_mad_employee.line1"),
                heroLine("story.pre_boss_mad_employee.line2")),
        PRE_BOSS_MAD_ASSISTANT_MANAGER("pre_boss_mad_assistant_manager", Phase.PRE_BATTLE, Enemy.Kind.MAD_ASSISTANT_MANAGER,
                "splash/boss_mad_assistant_manager.png", false,
                narrationLine("story.pre_boss_mad_assistant_manager.line1"),
                bossLine("story.speaker.mad_assistant_manager", "story.pre_boss_mad_assistant_manager.line2"),
                heroLine("story.pre_boss_mad_assistant_manager.line3")),
        PRE_BOSS_MAD_MANAGER("pre_boss_mad_manager", Phase.PRE_BATTLE, Enemy.Kind.MAD_MANAGER,
                "splash/boss_mad_manager.png", false,
                bossLine("story.speaker.mad_manager", "story.pre_boss_mad_manager.line1"),
                heroLine("story.pre_boss_mad_manager.line2")),
        PRE_BOSS_ANGEL("pre_boss_angel", Phase.PRE_BATTLE, Enemy.Kind.ANGEL,
                "splash/boss_angel.png", false,
                bossLine("story.speaker.angel", "story.pre_boss_angel.line1"),
                heroLine("story.pre_boss_angel.line2")),
        PRE_BOSS_ARCHANGEL("pre_boss_archangel", Phase.PRE_BATTLE, Enemy.Kind.ARCHANGEL,
                "splash/boss_archangel.png", false,
                bossLine("story.speaker.archangel", "story.pre_boss_archangel.line1"),
                heroLine("story.pre_boss_archangel.line2")),

        // ボス撃破後（50F 店長のみ掛け合い 2 行、その他は主人公モノローグ 1 行）
        BOSS_PART_TIMER("boss_part_timer", Phase.POST_BATTLE, Enemy.Kind.PART_TIMER,
                "splash/boss_part_timer.png", false,
                heroLine("story.boss_part_timer.line1")),
        BOSS_SHIFT_LEADER("boss_shift_leader", Phase.POST_BATTLE, Enemy.Kind.SHIFT_LEADER,
                "splash/boss_shift_leader.png", false,
                heroLine("story.boss_shift_leader.line1")),
        BOSS_EMPLOYEE("boss_employee", Phase.POST_BATTLE, Enemy.Kind.ELITE_EMPLOYEE,
                "splash/boss_employee.png", false,
                heroLine("story.boss_employee.line1")),
        BOSS_ASSISTANT_MANAGER("boss_assistant_manager", Phase.POST_BATTLE, Enemy.Kind.ASSISTANT_MANAGER,
                "splash/boss_assistant_manager.png", false,
                heroLine("story.boss_assistant_manager.line1")),
        BOSS_MANAGER("boss_manager", Phase.POST_BATTLE, Enemy.Kind.MANAGER,
                "splash/boss_manager.png", false,
                bossLine("story.speaker.manager", "story.boss_manager.line1"),
                heroLine("story.boss_manager.line2")),
        BOSS_MAD_PART_TIMER("boss_mad_part_timer", Phase.POST_BATTLE, Enemy.Kind.MAD_PART_TIMER,
                "splash/boss_mad_part_timer.png", false,
                heroLine("story.boss_mad_part_timer.line1")),
        BOSS_MAD_SHIFT_LEADER("boss_mad_shift_leader", Phase.POST_BATTLE, Enemy.Kind.MAD_SHIFT_LEADER,
                "splash/boss_mad_shift_leader.png", false,
                heroLine("story.boss_mad_shift_leader.line1")),
        BOSS_MAD_EMPLOYEE("boss_mad_employee", Phase.POST_BATTLE, Enemy.Kind.MAD_ELITE_EMPLOYEE,
                "splash/boss_mad_employee.png", false,
                heroLine("story.boss_mad_employee.line1")),
        BOSS_MAD_ASSISTANT_MANAGER("boss_mad_assistant_manager", Phase.POST_BATTLE, Enemy.Kind.MAD_ASSISTANT_MANAGER,
                "splash/boss_mad_assistant_manager.png", false,
                heroLine("story.boss_mad_assistant_manager.line1")),
        BOSS_MAD_MANAGER("boss_mad_manager", Phase.POST_BATTLE, Enemy.Kind.MAD_MANAGER,
                "splash/boss_mad_manager.png", false,
                heroLine("story.boss_mad_manager.line1")),
        BOSS_ANGEL("boss_angel", Phase.POST_BATTLE, Enemy.Kind.ANGEL,
                "splash/boss_angel.png", false,
                heroLine("story.boss_angel.line1")),
        BOSS_ARCHANGEL("boss_archangel", Phase.POST_BATTLE, Enemy.Kind.ARCHANGEL,
                "splash/boss_archangel.png", true,
                heroLine("story.boss_archangel.line1"));

        /** 既読永続化および Localization キーに使う安定識別子。 */
        public final String id;
        /** 場面種別（導入・戦闘前・撃破後）。 */
        public final Phase phase;
        /** ボスイベントの場合は対応する Enemy.Kind、ゲーム開始時は null。 */
        public final Enemy.Kind bossKind;
        /** 原案スプラッシュ画像の内部パス（未配置時は描画側で既存スプライトへフォールバック）。 */
        public final String splashPath;
        /** 90F 撃破後の天界風景背景枠を表示するか。 */
        public final boolean heavenBackdrop;
        /** 表示するセリフ配列（1〜3行）。 */
        public final Line[] lines;

        Event(String id, Phase phase, Enemy.Kind bossKind, String splashPath,
              boolean heavenBackdrop, Line... lines) {
            this.id = id;
            this.phase = phase;
            this.bossKind = bossKind;
            this.splashPath = splashPath;
            this.heavenBackdrop = heavenBackdrop;
            this.lines = lines;
        }

        /** 対峙レイアウト（左ボス＋右主人公）で表示するイベントか。 */
        public boolean isFaceOff() {
            return phase == Phase.PRE_BATTLE || this == BOSS_MANAGER;
        }

        public int lineCount() {
            return lines.length;
        }

        public Line lineAt(int index) {
            if (index < 0 || index >= lines.length) {
                return null;
            }
            return lines[index];
        }

        public String titleKey() {
            return "story." + id + ".title";
        }

        public String bodyKey() {
            return lines[0].textKey;
        }

        public String title() {
            return Localization.t(titleKey());
        }

        public String body() {
            return lines[0].text();
        }

        /** ボスの Enemy.Kind に対応する戦闘前イベントを返す。非ボス種は null。 */
        public static Event forBossPreBattle(Enemy.Kind kind) {
            if (kind == null) {
                return null;
            }
            for (Event e : values()) {
                if (e.phase == Phase.PRE_BATTLE && e.bossKind == kind) {
                    return e;
                }
            }
            return null;
        }

        /** ボスの Enemy.Kind に対応する撃破後イベントを返す。非ボス種は null。 */
        public static Event forBoss(Enemy.Kind kind) {
            if (kind == null) {
                return null;
            }
            for (Event e : values()) {
                if (e.phase == Phase.POST_BATTLE && e.bossKind == kind) {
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

    /**
     * デバッグ用ストーリー一気通貫閲覧の時系列プレイリスト（Issue #323）。
     * intro → 各ボスの戦闘前・撃破後を階数順に並べる。
     */
    private static final Event[] BROWSE_PLAYLIST = {
            Event.GAME_START,
            Event.PRE_BOSS_PART_TIMER, Event.BOSS_PART_TIMER,
            Event.PRE_BOSS_SHIFT_LEADER, Event.BOSS_SHIFT_LEADER,
            Event.PRE_BOSS_EMPLOYEE, Event.BOSS_EMPLOYEE,
            Event.PRE_BOSS_ASSISTANT_MANAGER, Event.BOSS_ASSISTANT_MANAGER,
            Event.PRE_BOSS_MANAGER, Event.BOSS_MANAGER,
            Event.PRE_BOSS_MAD_PART_TIMER, Event.BOSS_MAD_PART_TIMER,
            Event.PRE_BOSS_MAD_SHIFT_LEADER, Event.BOSS_MAD_SHIFT_LEADER,
            Event.PRE_BOSS_MAD_EMPLOYEE, Event.BOSS_MAD_EMPLOYEE,
            Event.PRE_BOSS_MAD_ASSISTANT_MANAGER, Event.BOSS_MAD_ASSISTANT_MANAGER,
            Event.PRE_BOSS_MAD_MANAGER, Event.BOSS_MAD_MANAGER,
            Event.PRE_BOSS_ANGEL, Event.BOSS_ANGEL,
            Event.PRE_BOSS_ARCHANGEL, Event.BOSS_ARCHANGEL
    };

    private final Set<Event> readEvents = new HashSet<Event>();
    private Event activeEvent = null;
    private int activeLineIndex = 0;
    /** 既読のストーリーをスキップするか（既定 false＝毎回表示。Issue #238 / #240）。 */
    private boolean skipRead = false;
    /** デバッグ用の一気通貫閲覧モード中か（既読フラグを汚さない。Issue #323）。 */
    private boolean browseMode = false;
    /** 閲覧モード中の現在インデックス（BROWSE_PLAYLIST 上の 0 始まり、非閲覧時は -1）。 */
    private int browseIndex = -1;

    /** 指定イベントが既読かどうか。 */
    public boolean isRead(Event event) {
        return event != null && readEvents.contains(event);
    }

    /** 既読件数。 */
    public int readCount() {
        return readEvents.size();
    }

    /** 既読ストーリーのスキップ設定が ON かどうか（既定 false）。 */
    public boolean isSkipRead() {
        return skipRead;
    }

    /** 既読ストーリーのスキップ設定を更新し Preferences へ保存する（Issue #238 / #240）。 */
    public void setSkipRead(boolean skipRead) {
        this.skipRead = skipRead;
        saveToPreferences();
    }

    /** 現在ストーリー表示オーバーレイが開いているか。 */
    public boolean isShowing() {
        return activeEvent != null;
    }

    /** 現在表示中のイベント（非表示時は null）。 */
    public Event activeEvent() {
        return activeEvent;
    }

    /** 現在表示中の行インデックス（0 始まり）。 */
    public int currentLineIndex() {
        return activeLineIndex;
    }

    /** 現在表示中のセリフ行（非表示時は null）。 */
    public Line currentLine() {
        return activeEvent != null ? activeEvent.lineAt(activeLineIndex) : null;
    }

    /** 次のセリフ行が残っているか。 */
    public boolean hasNextLine() {
        return activeEvent != null && activeLineIndex + 1 < activeEvent.lineCount();
    }

    /**
     * ストーリーを表示状態にし、既読フラグを立てて保存する（Issue #238）。
     * - skipRead が false（既定）のときは既読でも毎回表示する。
     * - skipRead が true かつ既読のときはスキップして false を返す。
     */
    public boolean trigger(Event event) {
        if (event == null) {
            return false;
        }
        if (skipRead && readEvents.contains(event)) {
            return false;
        }
        boolean newlyRead = readEvents.add(event);
        browseMode = false;
        browseIndex = -1;
        activeEvent = event;
        activeLineIndex = 0;
        if (newlyRead) {
            saveToPreferences();
        }
        return true;
    }

    /** 後方互換エイリアス（trigger と同義）。 */
    public boolean triggerIfUnread(Event event) {
        return trigger(event);
    }

    /** ゲーム開始時の導入ストーリーを表示する（skipRead ON かつ既読ならスキップ）。 */
    public boolean triggerGameStart() {
        return trigger(Event.GAME_START);
    }

    /** ボス戦闘前の掛け合いストーリーを表示する（skipRead ON かつ既読ならスキップ）。 */
    public boolean triggerBossPreBattle(Enemy.Kind bossKind) {
        return trigger(Event.forBossPreBattle(bossKind));
    }

    /** ボス撃破後のストーリーを表示する（skipRead ON かつ既読ならスキップ）。 */
    public boolean triggerBossDefeated(Enemy.Kind bossKind) {
        return trigger(Event.forBoss(bossKind));
    }

    /**
     * セリフを 1 行進める。次行があれば true を返して表示継続し、
     * 最終行ならオーバーレイを閉じて false を返す。
     * 閲覧モード中は {@link #advanceBrowse()} へ委譲し、場面末尾から次の場面へ連続遷移する。
     */
    public boolean advance() {
        if (browseMode) {
            return advanceBrowse();
        }
        if (activeEvent == null) {
            return false;
        }
        if (activeLineIndex + 1 < activeEvent.lineCount()) {
            activeLineIndex++;
            return true;
        }
        activeEvent = null;
        activeLineIndex = 0;
        return false;
    }

    /** 表示中のストーリーを即座に閉じる（既読フラグは保持する）。 */
    public void dismiss() {
        browseMode = false;
        browseIndex = -1;
        activeEvent = null;
        activeLineIndex = 0;
    }

    /** 既読状態と表示中状態をすべて初期化する。 */
    public void clear() {
        readEvents.clear();
        browseMode = false;
        browseIndex = -1;
        activeEvent = null;
        activeLineIndex = 0;
    }

    /** 一気通貫閲覧プレイリストの総場面数を返す（Issue #323）。 */
    public static int browseCount() {
        return BROWSE_PLAYLIST.length;
    }

    /** 一気通貫閲覧プレイリストの指定インデックス（0 始まり）のイベントを返す。範囲外は null。 */
    public static Event browseEventAt(int index) {
        if (index < 0 || index >= BROWSE_PLAYLIST.length) {
            return null;
        }
        return BROWSE_PLAYLIST[index];
    }

    /** 指定インデックスの場面インジケータ表示文字列を返す（例: "[1/25] ドーパミン・モールへ"）。 */
    public static String formatBrowseLabel(int index) {
        Event e = browseEventAt(index);
        if (e == null) {
            return "";
        }
        return "[" + (index + 1) + "/" + BROWSE_PLAYLIST.length + "] " + e.title();
    }

    /** デバッグ用の一気通貫閲覧モード中かどうか。 */
    public boolean isBrowsing() {
        return browseMode && activeEvent != null;
    }

    /** 閲覧モード中の現在場面インデックス（0 始まり）。非閲覧時は -1。 */
    public int browseIndex() {
        return isBrowsing() ? browseIndex : -1;
    }

    /** 閲覧モード中の現在地インジケータ文字列を返す（非閲覧時は空文字）。 */
    public String formatBrowseIndicator() {
        if (!isBrowsing()) {
            return "";
        }
        return formatBrowseLabel(browseIndex);
    }

    /**
     * デバッグ用のストーリー一気通貫閲覧を開始する（Issue #323）。
     * 既読フラグ（readEvents / Preferences）は一切変更せず、skipRead 設定も無視して再生する。
     */
    public boolean startBrowseAll(int startIndex) {
        if (BROWSE_PLAYLIST.length == 0) {
            return false;
        }
        int clamped = Math.max(0, Math.min(BROWSE_PLAYLIST.length - 1, startIndex));
        browseMode = true;
        browseIndex = clamped;
        activeEvent = BROWSE_PLAYLIST[clamped];
        activeLineIndex = 0;
        return true;
    }

    /**
     * 閲覧モードでセリフを 1 行進める。場面の末尾なら次の場面の先頭へ連続遷移し、
     * 最終場面の最終行を終えたら閲覧モードを終了して false を返す。
     */
    public boolean advanceBrowse() {
        if (!isBrowsing()) {
            return false;
        }
        if (activeLineIndex + 1 < activeEvent.lineCount()) {
            activeLineIndex++;
            return true;
        }
        if (browseIndex + 1 < BROWSE_PLAYLIST.length) {
            browseIndex++;
            activeEvent = BROWSE_PLAYLIST[browseIndex];
            activeLineIndex = 0;
            return true;
        }
        stopBrowse();
        return false;
    }

    /**
     * 閲覧モードで場面を delta 件だけジャンプする（両端はループする）。
     * 既読フラグは変更しない。
     */
    public boolean jumpBrowse(int delta) {
        if (!isBrowsing()) {
            return false;
        }
        int count = BROWSE_PLAYLIST.length;
        browseIndex = ((browseIndex + delta) % count + count) % count;
        activeEvent = BROWSE_PLAYLIST[browseIndex];
        activeLineIndex = 0;
        return true;
    }

    /** 閲覧モードを中断して閉じる（既読フラグは変更しない）。 */
    public void stopBrowse() {
        browseMode = false;
        browseIndex = -1;
        activeEvent = null;
        activeLineIndex = 0;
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

    /** Preferences（"dopamine-mall"）から既読フラグとスキップ設定を読み込む（3プラットフォーム共通）。 */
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

    /** Preferences（"dopamine-mall"）へ既読フラグとスキップ設定を保存する（3プラットフォーム共通）。 */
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

    /** 全ストーリーのローカライズキー一覧を返す（テスト・フォント確認用）。 */
    public static List<String> allLocalizedKeys() {
        List<String> keys = new ArrayList<String>();
        for (Event e : Event.values()) {
            keys.add(e.titleKey());
            for (Line line : e.lines) {
                if (line.speakerKey != null) {
                    keys.add(line.speakerKey);
                }
                keys.add(line.textKey);
            }
        }
        return keys;
    }
}
