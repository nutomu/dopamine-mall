package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 図鑑基盤（3段階登録）＋称号（段階制・安定ID永続化・小さなバフ）を統合管理するクラス（Issue #150 / #265）。
 * - 全階層共通、既存の Preferences（"dopamine-mall"）で3プラットフォーム共通永続化。
 * - 詳細度3段階: ①目撃（SEEN） ②1回撃破（DEFEATED） ③詳細解明（MASTERED）。
 * - ③は撃破ごとに基本20%で抽選、天井10回撃破で確定（レアリティ勾配なし、ボスも例外なし）。
 * - 称号は名前ではなく安定した文字列IDで解放状態を永続化し、仮称や閾値変更でもセーブ互換を維持する。
 * - 壊れた永続データでも例外で落ちず安全に読み飛ばす。
 */
public final class Encyclopedia {

    /** 既存の言語・ミニマップ設定と共通の Preferences 名。 */
    public static final String PREFS_NAME = "dopamine-mall";
    public static final String KEY_ENTRIES = "encyclopedia_v1";
    public static final String KEY_TITLE = "selected_title_v1";
    public static final String KEY_TITLE_STATS = "title_stats_v1";
    public static final String KEY_TITLE_UNLOCKS = "title_unlocks_v1";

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

    /** 敵種別の図鑑ID（出現対象一覧ベースの1始まり・3桁ゼロ埋め・[]なし）を返す（Issue #286 / #465）。 */
    public static String formatEntryId(Enemy.Kind kind) {
        if (kind == null) {
            return "000";
        }
        int activeIdx = ACTIVE_INDEX_BY_ORDINAL[kind.ordinal()];
        if (activeIdx >= 0) {
            return formatEntryId(activeIdx + 1);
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

    /**
     * 敵種が図鑑・称号母数（出現対象）に含まれるかを返す（Issue #265 / #465）。
     * 出現除外種（Enemy.Kind#isExcludedFromSpawn()）は達成不能を避けるため母数から外す。
     */
    public static boolean isCountableForTitles(Enemy.Kind kind) {
        if (kind == null) {
            return false;
        }
        return !kind.isExcludedFromSpawn();
    }

    private static final Enemy.Kind[] ACTIVE_ENEMY_KINDS = buildActiveEnemyKinds();
    private static final int[] ACTIVE_INDEX_BY_ORDINAL = buildActiveIndexByOrdinal();

    private static Enemy.Kind[] buildActiveEnemyKinds() {
        Enemy.Kind[] all = Enemy.Kind.values();
        List<Enemy.Kind> active = new ArrayList<Enemy.Kind>(all.length);
        for (int i = 0; i < all.length; i++) {
            if (isCountableForTitles(all[i])) {
                active.add(all[i]);
            }
        }
        return active.toArray(new Enemy.Kind[active.size()]);
    }

    private static int[] buildActiveIndexByOrdinal() {
        Enemy.Kind[] all = Enemy.Kind.values();
        int[] map = new int[all.length];
        for (int i = 0; i < map.length; i++) {
            map[i] = -1;
        }
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            map[ACTIVE_ENEMY_KINDS[i].ordinal()] = i;
        }
        return map;
    }

    /**
     * 図鑑一覧・達成率母数に含める出現対象の敵種一覧（キャッシュ済み、要素を変更しないこと、Issue #465）。
     * Enemy.Kind#isExcludedFromSpawn() な出現除外種を含まない。
     */
    public static Enemy.Kind[] activeEnemyKinds() {
        return ACTIVE_ENEMY_KINDS;
    }

    /** 敵種が下層（1〜50F）の称号母数に含まれるかを返す。 */
    public static boolean isLowerFloorEnemy(Enemy.Kind kind) {
        return isCountableForTitles(kind) && kind.minFloor <= TitleStats.LOWER_MAX_FLOOR;
    }

    /** 称号の階層帯カテゴリ（Issue #265：下層30・中層20・上層10・90F以遠100・階層無関係40＋既存6）。 */
    public enum TitleTier {
        NONE,
        LEGACY,
        LOWER,
        MIDDLE,
        UPPER,
        INFINITE,
        GENERAL
    }

    /** 称号の解放条件種別。 */
    public enum Metric {
        NONE,
        SEEN,
        DEFEATED,
        MASTERED,
        BOSS_FLOOR,
        MAX_FLOOR,
        INFINITE_DISTANCE,
        LOWER_SEEN_KINDS,
        LOWER_SEEN_ALL,
        LOWER_DEFEATED_KINDS,
        LOWER_DEFEATED_ALL,
        LOWER_MASTERED_KINDS,
        LOWER_MASTERED_ALL,
        LOWER_KILLS,
        LOWER_GOLD,
        CUSTOM_SHOP_USES,
        RESELLER_USES,
        TIME_SALE_PURCHASES,
        VENDING_TICKET_USES,
        LOWER_DP200,
        LOWER_DP0_RECOVERY,
        LOWER_NO_DAMAGE_CLEAR,
        // 中層・上層・90F以遠・階層無関係（段階制200個基盤用）
        MIDDLE_SEEN_KINDS,
        MIDDLE_SEEN_ALL,
        MIDDLE_DEFEATED_KINDS,
        MIDDLE_DEFEATED_ALL,
        MIDDLE_MASTERED_KINDS,
        MIDDLE_MASTERED_ALL,
        MIDDLE_KILLS,
        MIDDLE_GOLD,
        MIDDLE_DP200,
        MIDDLE_DP150_BOSS,
        MIDDLE_NO_DAMAGE_CLEAR,
        UPPER_SEEN_KINDS,
        UPPER_SEEN_ALL,
        UPPER_DEFEATED_KINDS,
        UPPER_DEFEATED_ALL,
        UPPER_MASTERED_KINDS,
        UPPER_MASTERED_ALL,
        UPPER_KILLS,
        INFINITE_SEEN_KINDS,
        INFINITE_SEEN_ALL,
        INFINITE_DEFEATED_KINDS,
        INFINITE_DEFEATED_ALL,
        INFINITE_MASTERED_KINDS,
        INFINITE_MASTERED_ALL,
        INFINITE_KILLS,
        SAME_KIND_KILLS_1,
        SAME_KIND_KILLS_5,
        INFINITE_GOLD,
        INFINITE_DP200,
        INFINITE_NO_DAMAGE_CLEAR,
        INFINITE_ENTRIES,
        TOTAL_RUNS,
        TOTAL_KILLS,
        TOTAL_GOLD,
        GADGET_USES,
        THROW_KILLS,
        TOTAL_DP200,
        TOTAL_DP150_BOSS,
        DP100_CLEAR_STREAK
    }

    /**
     * 段階制200個称号の定義エントリ（Issue #265）。
     * 下層30個は現在有効（Title enum と紐づく）。中層20・上層10・90F以遠100・階層無関係40は
     * 条件定義を基盤に登録しておき、仮称・バランス調整後に段階的に有効化する。
     */
    public static final class TitleSpec {
        public final String id;
        public final TitleTier tier;
        public final Metric metric;
        public final long threshold;
        public final boolean enabled;

        public TitleSpec(String id, TitleTier tier, Metric metric, long threshold, boolean enabled) {
            this.id = id;
            this.tier = tier;
            this.metric = metric;
            this.threshold = threshold;
            this.enabled = enabled;
        }
    }

    private static final List<TitleSpec> PLANNED_200_CATALOG = buildPlanned200Catalog();

    /** Issue #265 の合計200個ロードマップ定義一覧（下層30・中層20・上層10・90F以遠100・階層無関係40）を返す。 */
    public static List<TitleSpec> plannedTitleCatalog() {
        return PLANNED_200_CATALOG;
    }

    private static List<TitleSpec> buildPlanned200Catalog() {
        List<TitleSpec> list = new ArrayList<TitleSpec>(200);
        // 1. 下層30（有効化済み）
        for (Title t : Title.values()) {
            if (t.tier == TitleTier.LOWER) {
                list.add(new TitleSpec(t.id, t.tier, t.metric, t.requiredValue, true));
            }
        }
        // 2. 中層20（条件定義登録済み・段階的有効化待ち）
        int[] midBosses = {59, 64, 69, 74, 79};
        for (int f : midBosses) {
            list.add(new TitleSpec("middle_boss_" + f + "f", TitleTier.MIDDLE, Metric.BOSS_FLOOR, f, false));
        }
        int[] midFloors = {60, 70, 80};
        for (int f : midFloors) {
            list.add(new TitleSpec("middle_floor_" + f + "f", TitleTier.MIDDLE, Metric.MAX_FLOOR, f, false));
        }
        list.add(new TitleSpec("middle_seen_5", TitleTier.MIDDLE, Metric.MIDDLE_SEEN_KINDS, 5, false));
        list.add(new TitleSpec("middle_seen_all", TitleTier.MIDDLE, Metric.MIDDLE_SEEN_ALL, 1, false));
        list.add(new TitleSpec("middle_defeated_5", TitleTier.MIDDLE, Metric.MIDDLE_DEFEATED_KINDS, 5, false));
        list.add(new TitleSpec("middle_defeated_all", TitleTier.MIDDLE, Metric.MIDDLE_DEFEATED_ALL, 1, false));
        list.add(new TitleSpec("middle_mastered_5", TitleTier.MIDDLE, Metric.MIDDLE_MASTERED_KINDS, 5, false));
        list.add(new TitleSpec("middle_mastered_all", TitleTier.MIDDLE, Metric.MIDDLE_MASTERED_ALL, 1, false));
        list.add(new TitleSpec("middle_kills_100", TitleTier.MIDDLE, Metric.MIDDLE_KILLS, 100, false));
        list.add(new TitleSpec("middle_kills_300", TitleTier.MIDDLE, Metric.MIDDLE_KILLS, 300, false));
        list.add(new TitleSpec("middle_gold_100k", TitleTier.MIDDLE, Metric.MIDDLE_GOLD, 100000L, false));
        list.add(new TitleSpec("middle_dp200", TitleTier.MIDDLE, Metric.MIDDLE_DP200, 1, false));
        list.add(new TitleSpec("middle_dp150_boss", TitleTier.MIDDLE, Metric.MIDDLE_DP150_BOSS, 1, false));
        list.add(new TitleSpec("middle_no_damage", TitleTier.MIDDLE, Metric.MIDDLE_NO_DAMAGE_CLEAR, 1, false));

        // 3. 上層10（条件定義登録済み・段階的有効化待ち）
        list.add(new TitleSpec("upper_boss_84f", TitleTier.UPPER, Metric.BOSS_FLOOR, 84, false));
        list.add(new TitleSpec("upper_boss_89f", TitleTier.UPPER, Metric.BOSS_FLOOR, 89, false));
        list.add(new TitleSpec("upper_floor_85f", TitleTier.UPPER, Metric.MAX_FLOOR, 85, false));
        list.add(new TitleSpec("upper_seen_5", TitleTier.UPPER, Metric.UPPER_SEEN_KINDS, 5, false));
        list.add(new TitleSpec("upper_seen_all", TitleTier.UPPER, Metric.UPPER_SEEN_ALL, 1, false));
        list.add(new TitleSpec("upper_defeated_5", TitleTier.UPPER, Metric.UPPER_DEFEATED_KINDS, 5, false));
        list.add(new TitleSpec("upper_defeated_all", TitleTier.UPPER, Metric.UPPER_DEFEATED_ALL, 1, false));
        list.add(new TitleSpec("upper_mastered_5", TitleTier.UPPER, Metric.UPPER_MASTERED_KINDS, 5, false));
        list.add(new TitleSpec("upper_mastered_all", TitleTier.UPPER, Metric.UPPER_MASTERED_ALL, 1, false));
        list.add(new TitleSpec("upper_kills_100", TitleTier.UPPER, Metric.UPPER_KILLS, 100, false));

        // 4. 90F以遠100（段階制・入口からの到達距離読み替え対応）
        int[] infDistSteps = {90, 95, 100, 110, 120, 150, 200, 300, 500, 1000};
        for (int d : infDistSteps) {
            list.add(new TitleSpec("inf_dist_" + d, TitleTier.INFINITE, Metric.INFINITE_DISTANCE, d, false));
        }
        int[] infKindSteps = {1, 3, 5, 10, 15, 20, 30, 40, 50};
        for (int k : infKindSteps) {
            list.add(new TitleSpec("inf_seen_" + k, TitleTier.INFINITE, Metric.INFINITE_SEEN_KINDS, k, false));
        }
        list.add(new TitleSpec("inf_seen_all", TitleTier.INFINITE, Metric.INFINITE_SEEN_ALL, 1, false));
        for (int k : infKindSteps) {
            list.add(new TitleSpec("inf_defeated_" + k, TitleTier.INFINITE, Metric.INFINITE_DEFEATED_KINDS, k, false));
        }
        list.add(new TitleSpec("inf_defeated_all", TitleTier.INFINITE, Metric.INFINITE_DEFEATED_ALL, 1, false));
        for (int k : infKindSteps) {
            list.add(new TitleSpec("inf_mastered_" + k, TitleTier.INFINITE, Metric.INFINITE_MASTERED_KINDS, k, false));
        }
        list.add(new TitleSpec("inf_mastered_all", TitleTier.INFINITE, Metric.INFINITE_MASTERED_ALL, 1, false));
        int[] infKillSteps = {10, 50, 100, 300, 500, 1000, 3000, 5000, 10000, 30000};
        for (int k : infKillSteps) {
            list.add(new TitleSpec("inf_kills_" + k, TitleTier.INFINITE, Metric.INFINITE_KILLS, k, false));
        }
        int[] sameKindSteps = {10, 30, 100, 300, 1000};
        for (int k : sameKindSteps) {
            list.add(new TitleSpec("inf_same1_" + k, TitleTier.INFINITE, Metric.SAME_KIND_KILLS_1, k, false));
        }
        for (int k : sameKindSteps) {
            list.add(new TitleSpec("inf_same5_" + k, TitleTier.INFINITE, Metric.SAME_KIND_KILLS_5, k, false));
        }
        long[] infGoldSteps = {
                100000L, 300000L, 1000000L, 3000000L, 10000000L,
                30000000L, 100000000L, 300000000L, 1000000000L, 3000000000L
        };
        for (long g : infGoldSteps) {
            list.add(new TitleSpec("inf_gold_" + g, TitleTier.INFINITE, Metric.INFINITE_GOLD, g, false));
        }
        int[] infDp200Steps = {1, 5, 10, 30, 50, 100, 300, 500, 1000, 3000};
        for (int n : infDp200Steps) {
            list.add(new TitleSpec("inf_dp200_" + n, TitleTier.INFINITE, Metric.INFINITE_DP200, n, false));
        }
        int[] infNoDmgSteps = {1, 3, 5, 10, 20, 30, 50, 100, 200, 500};
        for (int n : infNoDmgSteps) {
            list.add(new TitleSpec("inf_nodmg_" + n, TitleTier.INFINITE, Metric.INFINITE_NO_DAMAGE_CLEAR, n, false));
        }
        for (int n : infNoDmgSteps) {
            list.add(new TitleSpec("inf_entries_" + n, TitleTier.INFINITE, Metric.INFINITE_ENTRIES, n, false));
        }

        // 5. 階層無関係40（段階制）
        int[] runSteps = {1, 5, 10, 30, 50, 100};
        for (int n : runSteps) {
            list.add(new TitleSpec("gen_runs_" + n, TitleTier.GENERAL, Metric.TOTAL_RUNS, n, false));
        }
        int[] totalKillSteps = {100, 500, 1000, 3000, 10000};
        for (int n : totalKillSteps) {
            list.add(new TitleSpec("gen_kills_" + n, TitleTier.GENERAL, Metric.TOTAL_KILLS, n, false));
        }
        long[] totalGoldSteps = {50000L, 200000L, 1000000L, 5000000L, 20000000L};
        for (long g : totalGoldSteps) {
            list.add(new TitleSpec("gen_gold_" + g, TitleTier.GENERAL, Metric.TOTAL_GOLD, g, false));
        }
        int[] customSteps = {10, 30, 100};
        for (int n : customSteps) {
            list.add(new TitleSpec("gen_custom_" + n, TitleTier.GENERAL, Metric.CUSTOM_SHOP_USES, n, false));
        }
        int[] resellerSteps = {10, 30, 100};
        for (int n : resellerSteps) {
            list.add(new TitleSpec("gen_reseller_" + n, TitleTier.GENERAL, Metric.RESELLER_USES, n, false));
        }
        int[] saleSteps = {20, 50, 100};
        for (int n : saleSteps) {
            list.add(new TitleSpec("gen_timesale_" + n, TitleTier.GENERAL, Metric.TIME_SALE_PURCHASES, n, false));
        }
        int[] gadgetSteps = {50, 150, 300};
        for (int n : gadgetSteps) {
            list.add(new TitleSpec("gen_gadget_" + n, TitleTier.GENERAL, Metric.GADGET_USES, n, false));
        }
        int[] throwSteps = {30, 100, 300};
        for (int n : throwSteps) {
            list.add(new TitleSpec("gen_throw_" + n, TitleTier.GENERAL, Metric.THROW_KILLS, n, false));
        }
        int[] totalDp200Steps = {1, 10, 50};
        for (int n : totalDp200Steps) {
            list.add(new TitleSpec("gen_dp200_" + n, TitleTier.GENERAL, Metric.TOTAL_DP200, n, false));
        }
        int[] totalDp150BossSteps = {1, 5, 20};
        for (int n : totalDp150BossSteps) {
            list.add(new TitleSpec("gen_dp150_boss_" + n, TitleTier.GENERAL, Metric.TOTAL_DP150_BOSS, n, false));
        }
        int[] streakSteps = {10, 20, 30};
        for (int n : streakSteps) {
            list.add(new TitleSpec("gen_dp100_streak_" + n, TitleTier.GENERAL, Metric.DP100_CLEAR_STREAK, n, false));
        }
        return Collections.unmodifiableList(list);
    }

    /**
     * 段階制称号と小さなバフ（+5〜10%相当に抑制。選ばない選択も可能）。
     * 各称号は安定した文字列 {@link #id} を持ち、仮称や閾値を後から変更してもセーブ互換を保つ。
     */
    public enum Title {
        NONE("none", TitleTier.NONE, "title.none", "title.none_cond", "title.none_buff",
                Metric.NONE, 0, 0, 0, 0f),
        // 既存6称号（旧セーブ互換・引き継ぎ対象）
        MALL_EXPLORER("legacy_explorer", TitleTier.LEGACY, "title.explorer", "title.explorer_cond", "title.explorer_buff",
                Metric.SEEN, 20, 100, 0, 0f),
        MALL_GUIDE("legacy_guide", TitleTier.LEGACY, "title.guide", "title.guide_cond", "title.guide_buff",
                Metric.SEEN, 50, 200, 0, 0f),
        MALL_REGULAR("legacy_regular", TitleTier.LEGACY, "title.regular", "title.regular_cond", "title.regular_buff",
                Metric.DEFEATED, 20, 0, 2, 0f),
        MALL_FIGHTER("legacy_fighter", TitleTier.LEGACY, "title.fighter", "title.fighter_cond", "title.fighter_buff",
                Metric.DEFEATED, 50, 0, 3, 0f),
        MALL_CONNOISSEUR("legacy_connoisseur", TitleTier.LEGACY, "title.connoisseur", "title.connoisseur_cond", "title.connoisseur_buff",
                Metric.MASTERED, 15, 0, 0, 10f),
        MALL_MASTER("legacy_master", TitleTier.LEGACY, "title.master", "title.master_cond", "title.master_buff",
                Metric.MASTERED, 50, 150, 2, 0f),

        // 下層30称号（Issue #265 先行実装）
        LOWER_BOSS_9F("lower_boss_9f", TitleTier.LOWER, "title.lower_boss_9f", "title.lower_boss_9f_cond", "title.buff_hp1",
                Metric.BOSS_FLOOR, 9, 0, 1, 0f),
        LOWER_BOSS_19F("lower_boss_19f", TitleTier.LOWER, "title.lower_boss_19f", "title.lower_boss_19f_cond", "title.buff_gold100",
                Metric.BOSS_FLOOR, 19, 100, 0, 0f),
        LOWER_BOSS_29F("lower_boss_29f", TitleTier.LOWER, "title.lower_boss_29f", "title.lower_boss_29f_cond", "title.buff_hp2",
                Metric.BOSS_FLOOR, 29, 0, 2, 0f),
        LOWER_BOSS_44F("lower_boss_44f", TitleTier.LOWER, "title.lower_boss_44f", "title.lower_boss_44f_cond", "title.buff_dp10",
                Metric.BOSS_FLOOR, 44, 0, 0, 10f),
        LOWER_BOSS_49F("lower_boss_49f", TitleTier.LOWER, "title.lower_boss_49f", "title.lower_boss_49f_cond", "title.buff_hp2_gold150",
                Metric.BOSS_FLOOR, 49, 150, 2, 0f),

        LOWER_FLOOR_10F("lower_floor_10f", TitleTier.LOWER, "title.lower_floor_10f", "title.lower_floor_10f_cond", "title.buff_gold100",
                Metric.MAX_FLOOR, 10, 100, 0, 0f),
        LOWER_FLOOR_20F("lower_floor_20f", TitleTier.LOWER, "title.lower_floor_20f", "title.lower_floor_20f_cond", "title.buff_dp5",
                Metric.MAX_FLOOR, 20, 0, 0, 5f),
        LOWER_FLOOR_30F("lower_floor_30f", TitleTier.LOWER, "title.lower_floor_30f", "title.lower_floor_30f_cond", "title.buff_hp1",
                Metric.MAX_FLOOR, 30, 0, 1, 0f),
        LOWER_FLOOR_40F("lower_floor_40f", TitleTier.LOWER, "title.lower_floor_40f", "title.lower_floor_40f_cond", "title.buff_gold150",
                Metric.MAX_FLOOR, 40, 150, 0, 0f),
        LOWER_FLOOR_50F("lower_floor_50f", TitleTier.LOWER, "title.lower_floor_50f", "title.lower_floor_50f_cond", "title.buff_hp2",
                Metric.MAX_FLOOR, 50, 0, 2, 0f),

        LOWER_SEEN_10("lower_seen_10", TitleTier.LOWER, "title.lower_seen_10", "title.lower_seen_10_cond", "title.buff_gold100",
                Metric.LOWER_SEEN_KINDS, 10, 100, 0, 0f),
        LOWER_SEEN_20("lower_seen_20", TitleTier.LOWER, "title.lower_seen_20", "title.lower_seen_20_cond", "title.buff_gold150",
                Metric.LOWER_SEEN_KINDS, 20, 150, 0, 0f),
        LOWER_SEEN_ALL("lower_seen_all", TitleTier.LOWER, "title.lower_seen_all", "title.lower_seen_all_cond", "title.buff_gold200",
                Metric.LOWER_SEEN_ALL, 1, 200, 0, 0f),

        LOWER_DEFEATED_10("lower_defeated_10", TitleTier.LOWER, "title.lower_defeated_10", "title.lower_defeated_10_cond", "title.buff_hp1",
                Metric.LOWER_DEFEATED_KINDS, 10, 0, 1, 0f),
        LOWER_DEFEATED_20("lower_defeated_20", TitleTier.LOWER, "title.lower_defeated_20", "title.lower_defeated_20_cond", "title.buff_hp2",
                Metric.LOWER_DEFEATED_KINDS, 20, 0, 2, 0f),
        LOWER_DEFEATED_ALL("lower_defeated_all", TitleTier.LOWER, "title.lower_defeated_all", "title.lower_defeated_all_cond", "title.buff_hp3",
                Metric.LOWER_DEFEATED_ALL, 1, 0, 3, 0f),

        LOWER_MASTERED_5("lower_mastered_5", TitleTier.LOWER, "title.lower_mastered_5", "title.lower_mastered_5_cond", "title.buff_dp5",
                Metric.LOWER_MASTERED_KINDS, 5, 0, 0, 5f),
        LOWER_MASTERED_15("lower_mastered_15", TitleTier.LOWER, "title.lower_mastered_15", "title.lower_mastered_15_cond", "title.buff_dp10",
                Metric.LOWER_MASTERED_KINDS, 15, 0, 0, 10f),
        LOWER_MASTERED_ALL("lower_mastered_all", TitleTier.LOWER, "title.lower_mastered_all", "title.lower_mastered_all_cond", "title.buff_hp2_gold150",
                Metric.LOWER_MASTERED_ALL, 1, 150, 2, 0f),

        LOWER_KILLS_100("lower_kills_100", TitleTier.LOWER, "title.lower_kills_100", "title.lower_kills_100_cond", "title.buff_hp1",
                Metric.LOWER_KILLS, 100, 0, 1, 0f),
        LOWER_KILLS_300("lower_kills_300", TitleTier.LOWER, "title.lower_kills_300", "title.lower_kills_300_cond", "title.buff_hp3",
                Metric.LOWER_KILLS, 300, 0, 3, 0f),

        LOWER_GOLD_30K("lower_gold_30k", TitleTier.LOWER, "title.lower_gold_30k", "title.lower_gold_30k_cond", "title.buff_gold150",
                Metric.LOWER_GOLD, 30000L, 150, 0, 0f),
        LOWER_GOLD_100K("lower_gold_100k", TitleTier.LOWER, "title.lower_gold_100k", "title.lower_gold_100k_cond", "title.buff_gold200",
                Metric.LOWER_GOLD, 100000L, 200, 0, 0f),

        LOWER_CUSTOM_5("lower_custom_5", TitleTier.LOWER, "title.lower_custom_5", "title.lower_custom_5_cond", "title.buff_hp1_gold100",
                Metric.CUSTOM_SHOP_USES, 5, 100, 1, 0f),
        LOWER_RESELLER_5("lower_reseller_5", TitleTier.LOWER, "title.lower_reseller_5", "title.lower_reseller_5_cond", "title.buff_gold150",
                Metric.RESELLER_USES, 5, 150, 0, 0f),
        LOWER_TIMESALE_10("lower_timesale_10", TitleTier.LOWER, "title.lower_timesale_10", "title.lower_timesale_10_cond", "title.buff_gold200",
                Metric.TIME_SALE_PURCHASES, 10, 200, 0, 0f),
        LOWER_VENDING_30("lower_vending_30", TitleTier.LOWER, "title.lower_vending_30", "title.lower_vending_30_cond", "title.buff_dp5",
                Metric.VENDING_TICKET_USES, 30, 0, 0, 5f),

        LOWER_DP200("lower_dp200", TitleTier.LOWER, "title.lower_dp200", "title.lower_dp200_cond", "title.buff_dp10",
                Metric.LOWER_DP200, 1, 0, 0, 10f),
        LOWER_DP0_RECOVER("lower_dp0_recover", TitleTier.LOWER, "title.lower_dp0_recover", "title.lower_dp0_recover_cond", "title.buff_hp1_gold100",
                Metric.LOWER_DP0_RECOVERY, 1, 100, 1, 0f),
        LOWER_NO_DAMAGE("lower_no_damage", TitleTier.LOWER, "title.lower_no_damage", "title.lower_no_damage_cond", "title.buff_hp2",
                Metric.LOWER_NO_DAMAGE_CLEAR, 1, 0, 2, 0f);

        /** セーブ永続化用の安定した文字列ID（仮称や閾値が変わっても不変）。 */
        public final String id;
        public final TitleTier tier;
        public final String nameKey;
        public final String condKey;
        public final String buffKey;
        public final Metric metric;
        /** 解放に必要な達成値（割合・階数・件数・金額など）。 */
        public final long requiredValue;
        /** 互換用：解放に必要な達成率またはint値。 */
        public final int requiredPercent;
        /** 初期所持金ボーナス（円）。 */
        public final int bonusStartGold;
        /** 最大HPボーナス。 */
        public final int bonusMaxHp;
        /** 初期DPボーナス（%）。 */
        public final float bonusStartDopamine;

        Title(String id, TitleTier tier, String nameKey, String condKey, String buffKey,
              Metric metric, long requiredValue,
              int bonusStartGold, int bonusMaxHp, float bonusStartDopamine) {
            this.id = id;
            this.tier = tier;
            this.nameKey = nameKey;
            this.condKey = condKey;
            this.buffKey = buffKey;
            this.metric = metric;
            this.requiredValue = requiredValue;
            this.requiredPercent = (int) Math.min(Integer.MAX_VALUE, requiredValue);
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
    private final TitleStats titleStats = new TitleStats();
    private final Set<String> unlockedTitleIds = new HashSet<String>();
    private Title selectedTitle = Title.NONE;

    public Encyclopedia() {
        clear();
    }

    public void clear() {
        for (int i = 0; i < stages.length; i++) {
            stages[i] = Stage.UNSEEN;
            defeats[i] = 0;
        }
        titleStats.clear();
        unlockedTitleIds.clear();
        selectedTitle = Title.NONE;
    }

    /** 称号用の永続統計・進行トラッカーを返す（Issue #265）。 */
    public TitleStats titleStats() {
        return titleStats;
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
        // デバッグ一括設定時は現在の図鑑・統計状態に合わせて解放状態を再同期する。
        unlockedTitleIds.clear();
        syncTitleUnlocks();
        if (!isTitleUnlocked(selectedTitle)) {
            selectedTitle = Title.NONE;
        }
    }

    /** 出現対象の全敵が同一の図鑑詳細度であればその段階を返し、混在していれば null を返す（Issue #292 / #465）。 */
    public Stage uniformStageOrNull() {
        if (ACTIVE_ENEMY_KINDS.length == 0) {
            return null;
        }
        Stage first = stages[ACTIVE_ENEMY_KINDS[0].ordinal()];
        for (int i = 1; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (stages[ACTIVE_ENEMY_KINDS[i].ordinal()] != first) {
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
            syncTitleUnlocks();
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
            syncTitleUnlocks();
            return false;
        }
        stages[idx] = Stage.DEFEATED;
        boolean unlockedDetail = defeats[idx] >= DETAIL_PITY_KILLS
                || (rng != null && rng.nextDouble() < DETAIL_CHANCE);
        if (unlockedDetail) {
            stages[idx] = Stage.MASTERED;
            syncTitleUnlocks();
            return true;
        }
        syncTitleUnlocks();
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
        return ACTIVE_ENEMY_KINDS.length;
    }

    public int seenCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (stages[ACTIVE_ENEMY_KINDS[i].ordinal()].code >= Stage.SEEN.code) {
                c++;
            }
        }
        return c;
    }

    public int defeatedCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (stages[ACTIVE_ENEMY_KINDS[i].ordinal()].code >= Stage.DEFEATED.code) {
                c++;
            }
        }
        return c;
    }

    public int masteredCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (stages[ACTIVE_ENEMY_KINDS[i].ordinal()] == Stage.MASTERED) {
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

    /** 下層（1〜50F・出現対象）の敵種総数を返す。 */
    public int lowerTotalKinds() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (isLowerFloorEnemy(ACTIVE_ENEMY_KINDS[i])) {
                c++;
            }
        }
        return c;
    }

    /** 下層の敵の目撃種数を返す。 */
    public int lowerSeenCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isLowerFloorEnemy(k) && stages[k.ordinal()].code >= Stage.SEEN.code) {
                c++;
            }
        }
        return c;
    }

    /** 下層の敵の撃破種数を返す。 */
    public int lowerDefeatedCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isLowerFloorEnemy(k) && stages[k.ordinal()].code >= Stage.DEFEATED.code) {
                c++;
            }
        }
        return c;
    }

    /** 下層の敵の詳細解明種数を返す。 */
    public int lowerMasteredCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isLowerFloorEnemy(k) && stages[k.ordinal()] == Stage.MASTERED) {
                c++;
            }
        }
        return c;
    }

    private static int percent(int num, int den) {
        if (den <= 0) {
            return 0;
        }
        return (num * 100) / den;
    }

    /** 現在の図鑑・統計状態から新規に条件を満たした称号を安定ID集合へ同期する。 */
    public void syncTitleUnlocks() {
        Title[] titles = Title.values();
        for (int i = 0; i < titles.length; i++) {
            Title t = titles[i];
            if (t == Title.NONE) {
                continue;
            }
            if (!unlockedTitleIds.contains(t.id) && meetsTitleCondition(t)) {
                unlockedTitleIds.add(t.id);
            }
        }
    }

    /** 指定称号の条件を現在満たしているかを評価する（永続解放済みフラグとは別）。 */
    public boolean meetsTitleCondition(Title title) {
        if (title == null || title.metric == Metric.NONE) {
            return true;
        }
        long req = title.requiredValue;
        switch (title.metric) {
            case SEEN:
                return seenPercent() >= req;
            case DEFEATED:
                return defeatedPercent() >= req;
            case MASTERED:
                return masteredPercent() >= req;
            case BOSS_FLOOR:
                return titleStats.hasDefeatedBossFloor((int) req);
            case MAX_FLOOR:
                return titleStats.maxFloorReached() >= req;
            case LOWER_SEEN_KINDS:
                return lowerSeenCount() >= req;
            case LOWER_SEEN_ALL: {
                int total = lowerTotalKinds();
                return total > 0 && lowerSeenCount() >= total;
            }
            case LOWER_DEFEATED_KINDS:
                return lowerDefeatedCount() >= req;
            case LOWER_DEFEATED_ALL: {
                int total = lowerTotalKinds();
                return total > 0 && lowerDefeatedCount() >= total;
            }
            case LOWER_MASTERED_KINDS:
                return lowerMasteredCount() >= req;
            case LOWER_MASTERED_ALL: {
                int total = lowerTotalKinds();
                return total > 0 && lowerMasteredCount() >= total;
            }
            case LOWER_KILLS:
                return titleStats.lowerKills() >= req;
            case LOWER_GOLD:
                return titleStats.lowerGold() >= req;
            case CUSTOM_SHOP_USES:
                return titleStats.customShopUses() >= req;
            case RESELLER_USES:
                return titleStats.resellerUses() >= req;
            case TIME_SALE_PURCHASES:
                return titleStats.timeSalePurchases() >= req;
            case VENDING_TICKET_USES:
                return titleStats.vendingAndTicketUses() >= req;
            case LOWER_DP200:
                return titleStats.lowerDp200Count() >= req;
            case LOWER_DP0_RECOVERY:
                return titleStats.lowerDp0RecoveryClears() >= req;
            case LOWER_NO_DAMAGE_CLEAR:
                return titleStats.lowerNoDamageClears() >= req;
            default:
                return false;
        }
    }

    /** 指定称号が解放されているか（一度解放された安定IDは閾値変更後も維持される）。 */
    public boolean isTitleUnlocked(Title title) {
        if (title == null || title.metric == Metric.NONE) {
            return true;
        }
        if (unlockedTitleIds.contains(title.id)) {
            return true;
        }
        if (meetsTitleCondition(title)) {
            unlockedTitleIds.add(title.id);
            return true;
        }
        return false;
    }

    /** 解放済み称号の安定ID一覧を不変集合で返す（テスト・永続化検証用）。 */
    public Set<String> unlockedTitleIds() {
        syncTitleUnlocks();
        return Collections.unmodifiableSet(unlockedTitleIds);
    }

    /**
     * 称号タブに表示するリスト（NONE＋解放済み称号のみ）。
     * 未解放称号は名前・条件とも非表示とする（Issue #265）。
     */
    public List<Title> visibleTitles() {
        syncTitleUnlocks();
        List<Title> list = new ArrayList<Title>();
        Title[] all = Title.values();
        for (int i = 0; i < all.length; i++) {
            Title t = all[i];
            if (t == Title.NONE || isTitleUnlocked(t)) {
                list.add(t);
            }
        }
        return list;
    }

    /** NONE を除く解放済み称号の個数を返す。 */
    public int unlockedTitleCount() {
        syncTitleUnlocks();
        int count = 0;
        Title[] all = Title.values();
        for (int i = 0; i < all.length; i++) {
            if (all[i] != Title.NONE && isTitleUnlocked(all[i])) {
                count++;
            }
        }
        return count;
    }

    /** NONE を除く全称号数（現在有効な称号数）を返す。 */
    public int totalUnlockableTitles() {
        return Math.max(0, Title.values().length - 1);
    }

    /** 未解放称号の個数を返す（UIでは名前・条件を出さずこの個数のみ表示する）。 */
    public int lockedTitleCount() {
        return Math.max(0, totalUnlockableTitles() - unlockedTitleCount());
    }

    /** 称号タブ向けの解放状況サマリー文字列を返す（未解放は個数のみ）。 */
    public String formatTitleSummary() {
        return Localization.t("enc.title_summary",
                unlockedTitleCount(), totalUnlockableTitles(), lockedTitleCount());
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
        syncTitleUnlocks();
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
     * 図鑑・称号オーバーレイの現在タブに対応するメニュー項目一覧（__gameState 公開用、Issue #166 / #265）。
     * tab == 0: 未目撃の敵は "???"。
     * tab == 1: NONE＋解放済み称号のみを返し、未解放称号の名前・条件は露出しない。
     */
    public List<String> menuOptionsForTab(int tab) {
        List<String> opts = new ArrayList<String>();
        if (tab == 0) {
            for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
                Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
                opts.add(stageOf(k) == Stage.UNSEEN ? "???" : k.label());
            }
        } else {
            List<Title> visible = visibleTitles();
            for (int i = 0; i < visible.size(); i++) {
                opts.add(visible.get(i).label());
            }
        }
        return opts;
    }

    /** 現在の表示一覧サイズに合わせてカーソル位置をクランプする（空なら -1）。 */
    public int clampCursorForTabInstance(int tab, int cursor) {
        int size = tab == 0 ? ACTIVE_ENEMY_KINDS.length : visibleTitles().size();
        if (size <= 0) {
            return -1;
        }
        return Math.max(0, Math.min(cursor, size - 1));
    }

    /** 指定タブの一覧サイズに合わせてカーソル位置をクランプする（静的互換メソッド）。 */
    public static int clampCursorForTab(int tab, int cursor) {
        int size = tab == 0 ? ACTIVE_ENEMY_KINDS.length : Title.values().length;
        if (size <= 0) {
            return -1;
        }
        return Math.max(0, Math.min(cursor, size - 1));
    }

    /** 永続保存用の図鑑エントリ文字列へシリアライズする。 */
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

    /** 永続保存用の統計カウンタ文字列へシリアライズする（Issue #265）。 */
    public String serializeTitleStats() {
        return titleStats.serialize();
    }

    /** 永続保存用の解放済み称号ID文字列へシリアライズする（Issue #265）。 */
    public String serializeUnlockedTitleIds() {
        syncTitleUnlocks();
        if (unlockedTitleIds.isEmpty()) {
            return "";
        }
        List<String> sorted = new ArrayList<String>(unlockedTitleIds);
        Collections.sort(sorted);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0) {
                sb.append(';');
            }
            sb.append(sorted.get(i));
        }
        return sb.toString();
    }

    /** 装備中称号の永続保存用安定IDを返す（Issue #265）。 */
    public String serializeSelectedTitleId() {
        return selectedTitle == null ? Title.NONE.id : selectedTitle.id;
    }

    /**
     * 旧形式シリアライズ文字列（図鑑＋装備称号のみ）から復元する。
     * 既存6個の解放状態は図鑑データから自動で引き継がれる。
     */
    public void deserialize(String entriesRaw, String titleRaw) {
        deserialize(entriesRaw, titleRaw, null, null);
    }

    /**
     * シリアライズ文字列から復元する（統計カウンタ・解放済み安定ID対応、Issue #265）。
     * 壊れたデータ・未知の種別・不正数値は例外を投げずに無視・クランプする。
     */
    public void deserialize(String entriesRaw, String titleRaw, String statsRaw, String unlocksRaw) {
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
        if (statsRaw != null && !statsRaw.isEmpty()) {
            titleStats.deserialize(statsRaw);
        }
        if (unlocksRaw != null && !unlocksRaw.isEmpty()) {
            String[] ids = unlocksRaw.split(";");
            for (int i = 0; i < ids.length; i++) {
                String rawId = ids[i];
                if (rawId == null) {
                    continue;
                }
                String trimmed = rawId.trim();
                if (trimmed.isEmpty() || Title.NONE.id.equals(trimmed) || Title.NONE.name().equals(trimmed)) {
                    continue;
                }
                Title resolved = parseTitle(trimmed);
                if (resolved != null && resolved != Title.NONE) {
                    unlockedTitleIds.add(resolved.id);
                } else if (isValidTitleIdToken(trimmed)) {
                    // 将来のバージョンで追加されたIDも壊さず保持する
                    unlockedTitleIds.add(trimmed);
                }
            }
        }
        syncTitleUnlocks();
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
            String titleRaw = prefs.getString(KEY_TITLE, Title.NONE.id);
            String statsRaw = prefs.getString(KEY_TITLE_STATS, "");
            String unlocksRaw = prefs.getString(KEY_TITLE_UNLOCKS, "");
            deserialize(entriesRaw, titleRaw, statsRaw, unlocksRaw);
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
            saveToPreferences(Gdx.app.getPreferences(PREFS_NAME));
        } catch (Exception ignored) {
            // ストレージ制限のある環境でもゲーム進行を止めない。
        }
    }

    /** 指定 Preferences へ解放ID同期後に永続保存し、統計の未保存フラグをクリアする（Issue #442）。 */
    void saveToPreferences(Preferences prefs) {
        if (prefs == null) {
            return;
        }
        syncTitleUnlocks();
        prefs.putString(KEY_ENTRIES, serializeEntries());
        prefs.putString(KEY_TITLE, serializeSelectedTitleId());
        prefs.putString(KEY_TITLE_STATS, serializeTitleStats());
        prefs.putString(KEY_TITLE_UNLOCKS, serializeUnlockedTitleIds());
        prefs.flush();
        titleStats.clearDirty();
    }

    /** TitleStats の永続カウンタに未保存の変更がある場合のみ保存する（Issue #442）。 */
    public boolean saveIfTitleStatsDirty() {
        if (!titleStats.isDirty()) {
            return false;
        }
        saveToPreferences();
        return true;
    }

    /** テスト用：指定 Preferences に対して dirty 時のみ保存する（Issue #442）。 */
    boolean saveIfTitleStatsDirty(Preferences prefs) {
        if (!titleStats.isDirty()) {
            return false;
        }
        saveToPreferences(prefs);
        return true;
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

    /** 安定ID（優先）または旧enum名から Title を解決する（Issue #265）。 */
    public static Title parseTitle(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String trimmed = raw.trim();
        Title[] all = Title.values();
        for (int i = 0; i < all.length; i++) {
            if (all[i].id.equals(trimmed)) {
                return all[i];
            }
        }
        try {
            return Title.valueOf(trimmed);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isValidTitleIdToken(String token) {
        if (token.isEmpty() || token.length() > 64) {
            return false;
        }
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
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
