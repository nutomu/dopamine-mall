package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 図鑑基盤（3段階登録）＋称号（達成率段階制・小さなバフ）を統合管理するクラス（Issue #150）。
 * - 全階層共通、既存の Preferences（"dopamine-mall"）で3プラットフォーム共通永続化。
 * - 詳細度3段階: ①目撃（SEEN） ②1回撃破（DEFEATED） ③詳細解明（MASTERED）。
 * - ③は撃破ごとに基本20%で抽選、天井10回撃破で確定（レアリティ勾配なし、ボスも例外なし）。
 * - 壊れた永続データでも例外で落ちず安全に読み飛ばす。
 */
public final class Encyclopedia {

    /** 既存の言語・ミニマップ設定と共通の Preferences 名。 */
    public static final String PREFS_NAME = "dopamine-mall";
    public static final String KEY_ENTRIES = "encyclopedia_v1";
    public static final String KEY_TITLE = "selected_title_v1";

    /** 詳細解明の1撃破あたり基本確率（20%）。 */
    public static final double DETAIL_CHANCE = 0.20;
    /** 詳細解明の確定天井（10回撃破で必ず解明）。 */
    public static final int DETAIL_PITY_KILLS = 10;

    /** 図鑑の登録段階。 */
    public enum Stage {
        UNSEEN(0),
        SEEN(1),
        DEFEATED(2),
        MASTERED(3);

        public final int code;

        Stage(int code) {
            this.code = code;
        }

        static Stage fromCode(int code) {
            for (Stage s : values()) {
                if (s.code == code) {
                    return s;
                }
            }
            return UNSEEN;
        }
    }

    /** 図鑑右ペインのスプラッシュ／立ち絵の表示モード（Issue #286）。 */
    public enum ArtMode {
        /** 未発見：スプラッシュアートを表示しない。 */
        NONE,
        /** 段階1（目撃）：透過済み画像の形だけを黒シルエット表示。 */
        SILHOUETTE,
        /** 段階2（撃破）以降：完全なカラー表示。 */
        FULL
    }

    /** 段階に応じた立ち絵表示モードを返す（Issue #286）。 */
    public static ArtMode artModeFor(Stage stage) {
        if (stage == null || stage == Stage.UNSEEN) {
            return ArtMode.NONE;
        }
        if (stage == Stage.SEEN) {
            return ArtMode.SILHOUETTE;
        }
        return ArtMode.FULL;
    }

    /** 図鑑IDを3桁ゼロ埋め文字列（[]なし）に整形する（GWT互換、Issue #286）。 */
    public static String formatEntryId(int oneBasedNumber) {
        int n = Math.max(0, oneBasedNumber);
        if (n < 10) {
            return "00" + n;
        }
        if (n < 100) {
            return "0" + n;
        }
        return String.valueOf(n);
    }

    /** 敵種別の図鑑ID（1始まり・3桁ゼロ埋め・[]なし）を返す（Issue #286）。 */
    public static String formatEntryId(Enemy.Kind kind) {
        if (kind == null) {
            return "000";
        }
        return formatEntryId(kind.ordinal() + 1);
    }

    /**
     * 左一覧の表示文字列を返す（Issue #286）。
     * - IDは3桁ゼロ埋め・[]なし（例: "001 ドパガキ男性客" / 未発見: "003 ???"）
     * - 討伐数・詳細度の数値は一覧に表示しない。
     */
    public static String formatListRowLabel(Enemy.Kind kind, Stage stage) {
        String id = formatEntryId(kind);
        if (kind == null || stage == null || stage == Stage.UNSEEN) {
            return id + " ???";
        }
        return id + " " + kind.label();
    }

    /**
     * 図鑑で参照する敵スプラッシュアートの候補パス一覧を優先順で返す（Issue #286）。
     * ボス・ストーリー登場種は splash/boss_<kind>.png を優先し、一般敵は splash/enemy_<kind>.png 等を探す。
     */
    public static String[] splashPathCandidatesFor(Enemy.Kind kind) {
        if (kind == null) {
            return new String[0];
        }
        String lower = kind.name().toLowerCase();
        boolean preferBossPath = kind.isBossOnly()
                || kind == Enemy.Kind.PART_TIMER
                || kind == Enemy.Kind.EMPLOYEE
                || kind == Enemy.Kind.ANGEL;
        if (preferBossPath) {
            return new String[] {
                    "splash/boss_" + lower + ".png",
                    "splash/enemy_" + lower + ".png",
                    "splash/" + lower + ".png"
            };
        }
        return new String[] {
                "splash/enemy_" + lower + ".png",
                "splash/" + lower + ".png"
        };
    }

    /** 図鑑表示用の基礎HPを返す（最小出現階・ボス専用種はその階のボス格基準、Issue #286）。 */
    public static int baseHpFor(Enemy.Kind kind) {
        if (kind == null) {
            return 0;
        }
        Enemy.BossRank rank = kind.isBossOnly()
                ? Enemy.bossRank(kind.minFloor) : Enemy.BossRank.NONE;
        return kind.hpAt(kind.minFloor, rank, false);
    }

    /** 図鑑表示用の基礎攻撃力を返す（最小出現階・ボス専用種はその階のボス格基準、Issue #286）。 */
    public static int baseAttackFor(Enemy.Kind kind) {
        if (kind == null) {
            return 0;
        }
        Enemy.BossRank rank = kind.isBossOnly()
                ? Enemy.bossRank(kind.minFloor) : Enemy.BossRank.NONE;
        return kind.attackAt(kind.minFloor, rank, false);
    }

    /** 段階3で表示するドロップアイテム候補を返す（ボス専用種はボス戦利品3種、通常敵は関連ドロップ、Issue #286）。 */
    public static Item.Kind[] dropItemsFor(Enemy.Kind kind) {
        if (kind == null) {
            return new Item.Kind[0];
        }
        if (kind.isBossOnly()) {
            return new Item.Kind[] {
                    Item.Kind.FRYING_PAN, Item.Kind.JACKET, Item.Kind.SWEETS
            };
        }
        return new Item.Kind[] { Item.relatedDropKind(kind) };
    }

    /** 段階3で表示するドロップアイテム一覧の整形文字列を返す（Issue #286）。 */
    public static String formatDropItems(Enemy.Kind kind) {
        Item.Kind[] drops = dropItemsFor(kind);
        if (drops.length == 0) {
            return "";
        }
        String sep = Localization.isJapanese() ? "・" : ", ";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < drops.length; i++) {
            if (i > 0) {
                sb.append(sep);
            }
            sb.append(drops[i].label());
        }
        return sb.toString();
    }

    /**
     * 敵の背景・サイドストーリー文章を返す（未整備なら null、Issue #286）。
     * Localization に "enc.lore.<kind_lower>" が登録されている場合のみ表示される。
     */
    public static String loreFor(Enemy.Kind kind) {
        if (kind == null) {
            return null;
        }
        return Localization.tOrNull("enc.lore." + kind.name().toLowerCase());
    }

    /** 称号の解放条件種別（目撃率／撃破率／詳細率）。 */
    public enum Metric {
        NONE,
        SEEN,
        DEFEATED,
        MASTERED
    }

    /**
     * 達成率に応じた段階制称号と小さなバフ（+5〜10%相当に抑制。選ばない選択も可能）。
     */
    public enum Title {
        NONE("title.none", "title.none_cond", "title.none_buff",
                Metric.NONE, 0, 0, 0, 0f),
        MALL_EXPLORER("title.explorer", "title.explorer_cond", "title.explorer_buff",
                Metric.SEEN, 20, 100, 0, 0f),
        MALL_GUIDE("title.guide", "title.guide_cond", "title.guide_buff",
                Metric.SEEN, 50, 200, 0, 0f),
        MALL_REGULAR("title.regular", "title.regular_cond", "title.regular_buff",
                Metric.DEFEATED, 20, 0, 2, 0f),
        MALL_FIGHTER("title.fighter", "title.fighter_cond", "title.fighter_buff",
                Metric.DEFEATED, 50, 0, 3, 0f),
        MALL_CONNOISSEUR("title.connoisseur", "title.connoisseur_cond", "title.connoisseur_buff",
                Metric.MASTERED, 15, 0, 0, 10f),
        MALL_MASTER("title.master", "title.master_cond", "title.master_buff",
                Metric.MASTERED, 50, 150, 2, 0f);

        public final String nameKey;
        public final String condKey;
        public final String buffKey;
        public final Metric metric;
        /** 解放に必要な達成率（0〜100%）。 */
        public final int requiredPercent;
        /** 初期所持金ボーナス（G）。 */
        public final int bonusStartGold;
        /** 最大HPボーナス。 */
        public final int bonusMaxHp;
        /** 初期DPボーナス（%）。 */
        public final float bonusStartDopamine;

        Title(String nameKey, String condKey, String buffKey,
              Metric metric, int requiredPercent,
              int bonusStartGold, int bonusMaxHp, float bonusStartDopamine) {
            this.nameKey = nameKey;
            this.condKey = condKey;
            this.buffKey = buffKey;
            this.metric = metric;
            this.requiredPercent = requiredPercent;
            this.bonusStartGold = bonusStartGold;
            this.bonusMaxHp = bonusMaxHp;
            this.bonusStartDopamine = bonusStartDopamine;
        }

        public String label() {
            return Localization.t(nameKey);
        }

        public String conditionLabel() {
            return Localization.t(condKey);
        }

        public String buffLabel() {
            return Localization.t(buffKey);
        }
    }

    private final Stage[] stages = new Stage[Enemy.Kind.values().length];
    private final int[] defeats = new int[Enemy.Kind.values().length];
    private Title selectedTitle = Title.NONE;

    public Encyclopedia() {
        clear();
    }

    public void clear() {
        for (int i = 0; i < stages.length; i++) {
            stages[i] = Stage.UNSEEN;
            defeats[i] = 0;
        }
        selectedTitle = Title.NONE;
    }

    /** 指定コードが有効な図鑑詳細度（0〜3）かどうかを返す（Issue #292）。 */
    public static boolean isValidStageCode(int stageCode) {
        return stageCode >= Stage.UNSEEN.code && stageCode <= Stage.MASTERED.code;
    }

    /** デバッグメニュー用の詳細度ラベル（英語ASCII、Issue #292）。 */
    public static String debugStageLabel(int stageCode) {
        switch (stageCode) {
            case 0:
                return "0 (Reset)";
            case 1:
                return "1 (Seen)";
            case 2:
                return "2 (Defeated)";
            case 3:
                return "3 (Mastered)";
            default:
                return String.valueOf(stageCode);
        }
    }

    /**
     * 全敵の図鑑詳細度を一律設定する（デバッグ用、Issue #292）。
     * 範囲外（0〜3以外）の場合は状態を変更せず false を返す。
     */
    public boolean setAllStages(int stageCode) {
        if (!isValidStageCode(stageCode)) {
            return false;
        }
        setAllStages(Stage.fromCode(stageCode));
        return true;
    }

    /**
     * 全敵の図鑑詳細度を一律設定する（デバッグ用、Issue #292）。
     * 永続化・再読込時の整合性を保つため、討伐数も段階に合わせて設定し、
     * 解放条件を満たさなくなった装備称号は NONE に戻す。
     */
    public void setAllStages(Stage stage) {
        if (stage == null) {
            return;
        }
        int targetDefeats;
        switch (stage) {
            case DEFEATED:
                targetDefeats = 1;
                break;
            case MASTERED:
                targetDefeats = DETAIL_PITY_KILLS;
                break;
            case UNSEEN:
            case SEEN:
            default:
                targetDefeats = 0;
                break;
        }
        for (int i = 0; i < stages.length; i++) {
            stages[i] = stage;
            defeats[i] = targetDefeats;
        }
        if (!isTitleUnlocked(selectedTitle)) {
            selectedTitle = Title.NONE;
        }
    }

    /** 全敵が同一の図鑑詳細度であればその段階を返し、混在していれば null を返す（Issue #292）。 */
    public Stage uniformStageOrNull() {
        if (stages.length == 0) {
            return null;
        }
        Stage first = stages[0];
        for (int i = 1; i < stages.length; i++) {
            if (stages[i] != first) {
                return null;
            }
        }
        return first;
    }

    /** ①目撃登録。新規に目撃状態へ遷移した場合のみ true を返す。 */
    public boolean recordSeen(Enemy.Kind kind) {
        if (kind == null) {
            return false;
        }
        int idx = kind.ordinal();
        if (stages[idx] == Stage.UNSEEN) {
            stages[idx] = Stage.SEEN;
            return true;
        }
        return false;
    }

    /**
     * ②撃破登録＋③詳細解明の抽選（20%、10回撃破で確定天井、ボスも例外なし）。
     * この撃破で新たに詳細解明（MASTERED）に達した場合に true を返す。
     */
    public boolean recordDefeat(Enemy.Kind kind, Random rng) {
        if (kind == null) {
            return false;
        }
        int idx = kind.ordinal();
        if (defeats[idx] < Integer.MAX_VALUE) {
            defeats[idx]++;
        }
        if (stages[idx] == Stage.MASTERED) {
            return false;
        }
        stages[idx] = Stage.DEFEATED;
        boolean unlockedDetail = defeats[idx] >= DETAIL_PITY_KILLS
                || (rng != null && rng.nextDouble() < DETAIL_CHANCE);
        if (unlockedDetail) {
            stages[idx] = Stage.MASTERED;
            return true;
        }
        return false;
    }

    public Stage stageOf(Enemy.Kind kind) {
        if (kind == null) {
            return Stage.UNSEEN;
        }
        return stages[kind.ordinal()];
    }

    public int defeatsOf(Enemy.Kind kind) {
        if (kind == null) {
            return 0;
        }
        return defeats[kind.ordinal()];
    }

    public int totalKinds() {
        return stages.length;
    }

    public int seenCount() {
        int c = 0;
        for (Stage s : stages) {
            if (s.code >= Stage.SEEN.code) {
                c++;
            }
        }
        return c;
    }

    public int defeatedCount() {
        int c = 0;
        for (Stage s : stages) {
            if (s.code >= Stage.DEFEATED.code) {
                c++;
            }
        }
        return c;
    }

    public int masteredCount() {
        int c = 0;
        for (Stage s : stages) {
            if (s == Stage.MASTERED) {
                c++;
            }
        }
        return c;
    }

    public int seenPercent() {
        return percent(seenCount(), totalKinds());
    }

    public int defeatedPercent() {
        return percent(defeatedCount(), totalKinds());
    }

    public int masteredPercent() {
        return percent(masteredCount(), totalKinds());
    }

    private static int percent(int num, int den) {
        if (den <= 0) {
            return 0;
        }
        return (num * 100) / den;
    }

    /** 指定称号が現在の達成率で解放されているか。 */
    public boolean isTitleUnlocked(Title title) {
        if (title == null || title.metric == Metric.NONE) {
            return true;
        }
        switch (title.metric) {
            case SEEN:
                return seenPercent() >= title.requiredPercent;
            case DEFEATED:
                return defeatedPercent() >= title.requiredPercent;
            case MASTERED:
                return masteredPercent() >= title.requiredPercent;
            default:
                return true;
        }
    }

    public Title selectedTitle() {
        return selectedTitle;
    }

    /** 解放済みの称号を装備する（NONE は常に可能）。未解放なら false を返す。 */
    public boolean selectTitle(Title title) {
        if (title == null) {
            selectedTitle = Title.NONE;
            return true;
        }
        if (!isTitleUnlocked(title)) {
            return false;
        }
        selectedTitle = title;
        return true;
    }

    /** 全称号の解放状態スナップショットを返す（解放通知の差分検出用、Issue #181）。 */
    public boolean[] titleUnlockSnapshot() {
        Title[] titles = Title.values();
        boolean[] snap = new boolean[titles.length];
        for (int i = 0; i < titles.length; i++) {
            snap[i] = isTitleUnlocked(titles[i]);
        }
        return snap;
    }

    /** 指定スナップショット以降に新たに解放された称号一覧を返す（Issue #181）。 */
    public List<Title> newlyUnlockedSince(boolean[] before) {
        List<Title> unlocked = new ArrayList<Title>();
        Title[] titles = Title.values();
        for (int i = 0; i < titles.length; i++) {
            boolean wasUnlocked = before != null && i < before.length && before[i];
            if (!wasUnlocked && isTitleUnlocked(titles[i])) {
                unlocked.add(titles[i]);
            }
        }
        return unlocked;
    }

    /**
     * 図鑑・称号オーバーレイの現在タブに対応するメニュー項目一覧（__gameState 公開用、Issue #166）。
     * 未目撃の敵・未解放の称号は画面表示どおり "???" とし、内容が漏れないようにする（Issue #181）。
     */
    public List<String> menuOptionsForTab(int tab) {
        List<String> opts = new ArrayList<String>();
        if (tab == 0) {
            Enemy.Kind[] kinds = Enemy.Kind.values();
            for (int i = 0; i < kinds.length; i++) {
                Enemy.Kind k = kinds[i];
                opts.add(stageOf(k) == Stage.UNSEEN ? "???" : k.label());
            }
        } else {
            Title[] titles = Title.values();
            for (int i = 0; i < titles.length; i++) {
                Title t = titles[i];
                opts.add(isTitleUnlocked(t) ? t.label() : "???");
            }
        }
        return opts;
    }

    /** 指定タブの一覧サイズに合わせてカーソル位置をクランプする（空なら -1）。 */
    public static int clampCursorForTab(int tab, int cursor) {
        int size = tab == 0 ? Enemy.Kind.values().length : Title.values().length;
        if (size <= 0) {
            return -1;
        }
        return Math.max(0, Math.min(cursor, size - 1));
    }

    /** 永続保存用のコンパクト文字列へシリアライズする。 */
    public String serializeEntries() {
        StringBuilder sb = new StringBuilder();
        Enemy.Kind[] kinds = Enemy.Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            if (stages[i] == Stage.UNSEEN && defeats[i] == 0) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(kinds[i].name())
                    .append(':')
                    .append(stages[i].code)
                    .append(':')
                    .append(defeats[i]);
        }
        return sb.toString();
    }

    /**
     * シリアライズ文字列から復元する。壊れたデータ・未知の種別・不正数値は
     * 例外を投げずに無視・クランプする。
     */
    public void deserialize(String entriesRaw, String titleRaw) {
        clear();
        if (entriesRaw != null && !entriesRaw.isEmpty()) {
            String[] tokens = entriesRaw.split(";");
            for (int i = 0; i < tokens.length; i++) {
                String token = tokens[i];
                if (token == null || token.isEmpty()) {
                    continue;
                }
                String[] parts = token.split(":");
                if (parts.length < 3) {
                    continue;
                }
                Enemy.Kind kind = parseKind(parts[0]);
                if (kind == null) {
                    continue;
                }
                int stageCode = parseNonNegativeInt(parts[1]);
                int defeatCount = parseNonNegativeInt(parts[2]);
                if (stageCode < 0 || defeatCount < 0) {
                    continue;
                }
                Stage stage = Stage.fromCode(stageCode);
                if (defeatCount >= DETAIL_PITY_KILLS) {
                    stage = Stage.MASTERED;
                } else if (defeatCount > 0 && stage.code < Stage.DEFEATED.code) {
                    stage = Stage.DEFEATED;
                }
                stages[kind.ordinal()] = stage;
                defeats[kind.ordinal()] = defeatCount;
            }
        }
        Title parsedTitle = parseTitle(titleRaw);
        if (parsedTitle != null && isTitleUnlocked(parsedTitle)) {
            selectedTitle = parsedTitle;
        } else {
            selectedTitle = Title.NONE;
        }
    }

    /** Preferences（"dopamine-mall"）から読み込む（3プラットフォーム共通）。 */
    public void loadFromPreferences() {
        try {
            if (Gdx.app == null) {
                return;
            }
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            String entriesRaw = prefs.getString(KEY_ENTRIES, "");
            String titleRaw = prefs.getString(KEY_TITLE, Title.NONE.name());
            deserialize(entriesRaw, titleRaw);
        } catch (Exception ignored) {
            clear();
        }
    }

    /** Preferences（"dopamine-mall"）へ永続保存する（3プラットフォーム共通）。 */
    public void saveToPreferences() {
        try {
            if (Gdx.app == null) {
                return;
            }
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            prefs.putString(KEY_ENTRIES, serializeEntries());
            prefs.putString(KEY_TITLE, selectedTitle.name());
            prefs.flush();
        } catch (Exception ignored) {
            // ストレージ制限のある環境でもゲーム進行を止めない。
        }
    }

    private static Enemy.Kind parseKind(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return Enemy.Kind.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Title parseTitle(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return Title.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int parseNonNegativeInt(String raw) {
        if (raw == null || raw.isEmpty()) {
            return -1;
        }
        try {
            int val = Integer.parseInt(raw);
            return val >= 0 ? val : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
