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
        if (kind == Enemy.Kind.ELITE_EMPLOYEE) {
            return new String[] {
                    "splash/boss_elite_employee.png",
                    "splash/boss_employee.png",
                    "splash/enemy_elite_employee.png",
                    "splash/elite_employee.png"
            };
        }
        if (kind == Enemy.Kind.MAD_ELITE_EMPLOYEE) {
            return new String[] {
                    "splash/boss_mad_elite_employee.png",
                    "splash/boss_mad_employee.png",
                    "splash/enemy_mad_elite_employee.png",
                    "splash/mad_elite_employee.png"
            };
        }
        String lower = kind.name().toLowerCase();
        boolean preferBossPath = kind.isBossOnly()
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
     */
    public static boolean isCountableForTitles(Enemy.Kind kind) {
        return kind != null;
    }

    private static final Enemy.Kind[] ENEMY_KINDS = Enemy.Kind.values();
    private static final Enemy.Kind[] ACTIVE_ENEMY_KINDS = buildActiveEnemyKinds();
    private static final int[] ACTIVE_INDEX_BY_ORDINAL = buildActiveIndexByOrdinal();

    private static Enemy.Kind[] buildActiveEnemyKinds() {
        Enemy.Kind[] all = ENEMY_KINDS;
        List<Enemy.Kind> active = new ArrayList<Enemy.Kind>(all.length);
        for (int i = 0; i < all.length; i++) {
            if (isCountableForTitles(all[i])) {
                active.add(all[i]);
            }
        }
        return active.toArray(new Enemy.Kind[active.size()]);
    }

    private static int[] buildActiveIndexByOrdinal() {
        Enemy.Kind[] all = ENEMY_KINDS;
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
     */
    public static Enemy.Kind[] activeEnemyKinds() {
        return ACTIVE_ENEMY_KINDS;
    }

    /** 敵種が下層（1〜50F）の称号母数に含まれるかを返す。 */
    public static boolean isLowerFloorEnemy(Enemy.Kind kind) {
        return isCountableForTitles(kind) && kind.minFloor <= TitleStats.LOWER_MAX_FLOOR;
    }

    /** 敵種が中層（51〜80F）の称号母数に含まれるかを返す。 */
    public static boolean isMiddleFloorEnemy(Enemy.Kind kind) {
        return isCountableForTitles(kind)
                && kind.minFloor >= TitleStats.MIDDLE_MIN_FLOOR
                && kind.minFloor <= TitleStats.MIDDLE_MAX_FLOOR;
    }

    /** 敵種が上層（81〜90F）の称号母数に含まれるかを返す。 */
    public static boolean isUpperFloorEnemy(Enemy.Kind kind) {
        return isCountableForTitles(kind)
                && kind.minFloor >= TitleStats.UPPER_MIN_FLOOR
                && kind.minFloor <= TitleStats.UPPER_MAX_FLOOR;
    }

    /** 敵種が90Fの先（無限階層）の称号母数に含まれるかを返す。 */
    public static boolean isInfiniteFloorEnemy(Enemy.Kind kind) {
        return isCountableForTitles(kind) && kind.minFloor >= TitleStats.INFINITE_MIN_FLOOR;
    }

    /** 称号の階層帯カテゴリ（Issue #265：下層30・中層20・上層10・90Fの先100・階層無関係40＋既存6）。 */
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
        // 中層・上層・90Fの先・階層無関係（段階制200個基盤用）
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
     * 下層30個は現在有効（Title enum と紐づく）。中層20・上層10・90Fの先100・階層無関係40は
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

    private static final Title[] TITLES = Title.values();
    private static final List<TitleSpec> PLANNED_200_CATALOG = buildPlanned200Catalog();

    /** Issue #265 の合計200個ロードマップ定義一覧（下層30・中層20・上層10・90Fの先100・階層無関係40）を返す。 */
    public static List<TitleSpec> plannedTitleCatalog() {
        return PLANNED_200_CATALOG;
    }

    private static List<TitleSpec> buildPlanned200Catalog() {
        List<TitleSpec> list = new ArrayList<TitleSpec>(200);
        // 1. 下層30（有効化済み）
        for (Title t : TITLES) {
            if (t.tier == TitleTier.LOWER) {
                list.add(new TitleSpec(t.id, t.tier, t.metric, t.requiredValue, true));
            }
        }
        // 2. 中層20（有効化済み）
        for (Title t : TITLES) {
            if (t.tier == TitleTier.MIDDLE) {
                list.add(new TitleSpec(t.id, t.tier, t.metric, t.requiredValue, true));
            }
        }
        // 3. 上層10（有効化済み）
        for (Title t : TITLES) {
            if (t.tier == TitleTier.UPPER) {
                list.add(new TitleSpec(t.id, t.tier, t.metric, t.requiredValue, true));
            }
        }

        // 4. 90Fの先100（有効化済み・入口からの到達距離読み替え対応）
        for (Title t : TITLES) {
            if (t.tier == TitleTier.INFINITE) {
                list.add(new TitleSpec(t.id, t.tier, t.metric, t.requiredValue, true));
            }
        }

        // 5. 階層無関係40（有効化済み）
        for (Title t : TITLES) {
            if (t.tier == TitleTier.GENERAL) {
                list.add(new TitleSpec(t.id, t.tier, t.metric, t.requiredValue, true));
            }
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
        LOWER_BOSS_PART_TIMER("lower_boss_part_timer", TitleTier.LOWER, "title.lower_boss_part_timer", "title.lower_boss_part_timer_cond", "title.buff_hp1",
                Metric.BOSS_FLOOR, 10, 0, 1, 0f),
        LOWER_BOSS_SHIFT_LEADER("lower_boss_shift_leader", TitleTier.LOWER, "title.lower_boss_shift_leader", "title.lower_boss_shift_leader_cond", "title.buff_gold100",
                Metric.BOSS_FLOOR, 20, 100, 0, 0f),
        LOWER_BOSS_ELITE_EMPLOYEE("lower_boss_elite_employee", TitleTier.LOWER, "title.lower_boss_elite_employee", "title.lower_boss_elite_employee_cond", "title.buff_hp2",
                Metric.BOSS_FLOOR, 30, 0, 2, 0f),
        LOWER_BOSS_ASSISTANT_MANAGER("lower_boss_assistant_manager", TitleTier.LOWER, "title.lower_boss_assistant_manager", "title.lower_boss_assistant_manager_cond", "title.buff_dp10",
                Metric.BOSS_FLOOR, 40, 0, 0, 10f),
        LOWER_BOSS_MANAGER("lower_boss_manager", TitleTier.LOWER, "title.lower_boss_manager", "title.lower_boss_manager_cond", "title.buff_hp2_gold150",
                Metric.BOSS_FLOOR, 50, 150, 2, 0f),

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
                Metric.LOWER_NO_DAMAGE_CLEAR, 1, 0, 2, 0f),

        // 中層20称号（Issue #265 段階有効化）
        MIDDLE_BOSS_MAD_PART_TIMER("middle_boss_mad_part_timer", TitleTier.MIDDLE, "title.middle_boss_mad_part_timer", "title.middle_boss_mad_part_timer_cond", "title.buff_hp1",
                Metric.BOSS_FLOOR, 60, 0, 1, 0f),
        MIDDLE_BOSS_MAD_SHIFT_LEADER("middle_boss_mad_shift_leader", TitleTier.MIDDLE, "title.middle_boss_mad_shift_leader", "title.middle_boss_mad_shift_leader_cond", "title.buff_gold100",
                Metric.BOSS_FLOOR, 65, 100, 0, 0f),
        MIDDLE_BOSS_MAD_ELITE_EMPLOYEE("middle_boss_mad_elite_employee", TitleTier.MIDDLE, "title.middle_boss_mad_elite_employee", "title.middle_boss_mad_elite_employee_cond", "title.buff_hp2",
                Metric.BOSS_FLOOR, 70, 0, 2, 0f),
        MIDDLE_BOSS_MAD_ASSISTANT_MANAGER("middle_boss_mad_assistant_manager", TitleTier.MIDDLE, "title.middle_boss_mad_assistant_manager", "title.middle_boss_mad_assistant_manager_cond", "title.buff_dp10",
                Metric.BOSS_FLOOR, 75, 0, 0, 10f),
        MIDDLE_BOSS_MAD_MANAGER("middle_boss_mad_manager", TitleTier.MIDDLE, "title.middle_boss_mad_manager", "title.middle_boss_mad_manager_cond", "title.buff_hp2_gold150",
                Metric.BOSS_FLOOR, 80, 150, 2, 0f),
        MIDDLE_FLOOR_60F("middle_floor_60f", TitleTier.MIDDLE, "title.middle_floor_60f", "title.middle_floor_60f_cond", "title.buff_gold100",
                Metric.MAX_FLOOR, 60, 100, 0, 0f),
        MIDDLE_FLOOR_70F("middle_floor_70f", TitleTier.MIDDLE, "title.middle_floor_70f", "title.middle_floor_70f_cond", "title.buff_dp5",
                Metric.MAX_FLOOR, 70, 0, 0, 5f),
        MIDDLE_FLOOR_80F("middle_floor_80f", TitleTier.MIDDLE, "title.middle_floor_80f", "title.middle_floor_80f_cond", "title.buff_hp2",
                Metric.MAX_FLOOR, 80, 0, 2, 0f),
        MIDDLE_SEEN_5("middle_seen_5", TitleTier.MIDDLE, "title.middle_seen_5", "title.middle_seen_5_cond", "title.buff_gold100",
                Metric.MIDDLE_SEEN_KINDS, 5, 100, 0, 0f),
        MIDDLE_SEEN_ALL("middle_seen_all", TitleTier.MIDDLE, "title.middle_seen_all", "title.middle_seen_all_cond", "title.buff_gold200",
                Metric.MIDDLE_SEEN_ALL, 1, 200, 0, 0f),
        MIDDLE_DEFEATED_5("middle_defeated_5", TitleTier.MIDDLE, "title.middle_defeated_5", "title.middle_defeated_5_cond", "title.buff_hp1",
                Metric.MIDDLE_DEFEATED_KINDS, 5, 0, 1, 0f),
        MIDDLE_DEFEATED_ALL("middle_defeated_all", TitleTier.MIDDLE, "title.middle_defeated_all", "title.middle_defeated_all_cond", "title.buff_hp3",
                Metric.MIDDLE_DEFEATED_ALL, 1, 0, 3, 0f),
        MIDDLE_MASTERED_5("middle_mastered_5", TitleTier.MIDDLE, "title.middle_mastered_5", "title.middle_mastered_5_cond", "title.buff_dp5",
                Metric.MIDDLE_MASTERED_KINDS, 5, 0, 0, 5f),
        MIDDLE_MASTERED_ALL("middle_mastered_all", TitleTier.MIDDLE, "title.middle_mastered_all", "title.middle_mastered_all_cond", "title.buff_hp2_gold150",
                Metric.MIDDLE_MASTERED_ALL, 1, 150, 2, 0f),
        MIDDLE_KILLS_100("middle_kills_100", TitleTier.MIDDLE, "title.middle_kills_100", "title.middle_kills_100_cond", "title.buff_hp1",
                Metric.MIDDLE_KILLS, 100, 0, 1, 0f),
        MIDDLE_KILLS_300("middle_kills_300", TitleTier.MIDDLE, "title.middle_kills_300", "title.middle_kills_300_cond", "title.buff_hp3",
                Metric.MIDDLE_KILLS, 300, 0, 3, 0f),
        MIDDLE_GOLD_100K("middle_gold_100k", TitleTier.MIDDLE, "title.middle_gold_100k", "title.middle_gold_100k_cond", "title.buff_gold200",
                Metric.MIDDLE_GOLD, 100000L, 200, 0, 0f),
        MIDDLE_DP200("middle_dp200", TitleTier.MIDDLE, "title.middle_dp200", "title.middle_dp200_cond", "title.buff_dp10",
                Metric.MIDDLE_DP200, 1, 0, 0, 10f),
        MIDDLE_DP150_BOSS("middle_dp150_boss", TitleTier.MIDDLE, "title.middle_dp150_boss", "title.middle_dp150_boss_cond", "title.buff_hp1_gold100",
                Metric.MIDDLE_DP150_BOSS, 1, 100, 1, 0f),
        MIDDLE_NO_DAMAGE("middle_no_damage", TitleTier.MIDDLE, "title.middle_no_damage", "title.middle_no_damage_cond", "title.buff_hp2",
                Metric.MIDDLE_NO_DAMAGE_CLEAR, 1, 0, 2, 0f),

        // 上層10称号（Issue #265 段階有効化）
        UPPER_BOSS_ANGEL("upper_boss_angel", TitleTier.UPPER, "title.upper_boss_angel", "title.upper_boss_angel_cond", "title.buff_hp2",
                Metric.BOSS_FLOOR, 85, 0, 2, 0f),
        UPPER_BOSS_ARCHANGEL("upper_boss_archangel", TitleTier.UPPER, "title.upper_boss_archangel", "title.upper_boss_archangel_cond", "title.buff_hp2_gold150",
                Metric.BOSS_FLOOR, 90, 150, 2, 0f),
        UPPER_FLOOR_85F("upper_floor_85f", TitleTier.UPPER, "title.upper_floor_85f", "title.upper_floor_85f_cond", "title.buff_dp10",
                Metric.MAX_FLOOR, 85, 0, 0, 10f),
        UPPER_SEEN_5("upper_seen_5", TitleTier.UPPER, "title.upper_seen_5", "title.upper_seen_5_cond", "title.buff_gold150",
                Metric.UPPER_SEEN_KINDS, 5, 150, 0, 0f),
        UPPER_SEEN_ALL("upper_seen_all", TitleTier.UPPER, "title.upper_seen_all", "title.upper_seen_all_cond", "title.buff_gold200",
                Metric.UPPER_SEEN_ALL, 1, 200, 0, 0f),
        UPPER_DEFEATED_5("upper_defeated_5", TitleTier.UPPER, "title.upper_defeated_5", "title.upper_defeated_5_cond", "title.buff_hp2",
                Metric.UPPER_DEFEATED_KINDS, 5, 0, 2, 0f),
        UPPER_DEFEATED_ALL("upper_defeated_all", TitleTier.UPPER, "title.upper_defeated_all", "title.upper_defeated_all_cond", "title.buff_hp3",
                Metric.UPPER_DEFEATED_ALL, 1, 0, 3, 0f),
        UPPER_MASTERED_5("upper_mastered_5", TitleTier.UPPER, "title.upper_mastered_5", "title.upper_mastered_5_cond", "title.buff_dp5",
                Metric.UPPER_MASTERED_KINDS, 5, 0, 0, 5f),
        UPPER_MASTERED_ALL("upper_mastered_all", TitleTier.UPPER, "title.upper_mastered_all", "title.upper_mastered_all_cond", "title.buff_hp2_gold150",
                Metric.UPPER_MASTERED_ALL, 1, 150, 2, 0f),
        UPPER_KILLS_100("upper_kills_100", TitleTier.UPPER, "title.upper_kills_100", "title.upper_kills_100_cond", "title.buff_hp3",
                Metric.UPPER_KILLS, 100, 0, 3, 0f),

        // 階層無関係40称号（Issue #265 段階有効化）
        GEN_RUNS_1("gen_runs_1", TitleTier.GENERAL, "title.gen_runs_1", "title.gen_runs_1_cond", "title.buff_gold100",
                Metric.TOTAL_RUNS, 1, 100, 0, 0f),
        GEN_RUNS_5("gen_runs_5", TitleTier.GENERAL, "title.gen_runs_5", "title.gen_runs_5_cond", "title.buff_dp5",
                Metric.TOTAL_RUNS, 5, 0, 0, 5f),
        GEN_RUNS_10("gen_runs_10", TitleTier.GENERAL, "title.gen_runs_10", "title.gen_runs_10_cond", "title.buff_hp1",
                Metric.TOTAL_RUNS, 10, 0, 1, 0f),
        GEN_RUNS_30("gen_runs_30", TitleTier.GENERAL, "title.gen_runs_30", "title.gen_runs_30_cond", "title.buff_gold150",
                Metric.TOTAL_RUNS, 30, 150, 0, 0f),
        GEN_RUNS_50("gen_runs_50", TitleTier.GENERAL, "title.gen_runs_50", "title.gen_runs_50_cond", "title.buff_hp2",
                Metric.TOTAL_RUNS, 50, 0, 2, 0f),
        GEN_RUNS_100("gen_runs_100", TitleTier.GENERAL, "title.gen_runs_100", "title.gen_runs_100_cond", "title.buff_hp2_gold150",
                Metric.TOTAL_RUNS, 100, 150, 2, 0f),
        GEN_KILLS_100("gen_kills_100", TitleTier.GENERAL, "title.gen_kills_100", "title.gen_kills_100_cond", "title.buff_hp1",
                Metric.TOTAL_KILLS, 100, 0, 1, 0f),
        GEN_KILLS_500("gen_kills_500", TitleTier.GENERAL, "title.gen_kills_500", "title.gen_kills_500_cond", "title.buff_hp1_gold100",
                Metric.TOTAL_KILLS, 500, 100, 1, 0f),
        GEN_KILLS_1000("gen_kills_1000", TitleTier.GENERAL, "title.gen_kills_1000", "title.gen_kills_1000_cond", "title.buff_hp2",
                Metric.TOTAL_KILLS, 1000, 0, 2, 0f),
        GEN_KILLS_3000("gen_kills_3000", TitleTier.GENERAL, "title.gen_kills_3000", "title.gen_kills_3000_cond", "title.buff_hp2_gold150",
                Metric.TOTAL_KILLS, 3000, 150, 2, 0f),
        GEN_KILLS_10000("gen_kills_10000", TitleTier.GENERAL, "title.gen_kills_10000", "title.gen_kills_10000_cond", "title.buff_hp3",
                Metric.TOTAL_KILLS, 10000, 0, 3, 0f),
        GEN_GOLD_50000("gen_gold_50000", TitleTier.GENERAL, "title.gen_gold_50000", "title.gen_gold_50000_cond", "title.buff_gold100",
                Metric.TOTAL_GOLD, 50000L, 100, 0, 0f),
        GEN_GOLD_200000("gen_gold_200000", TitleTier.GENERAL, "title.gen_gold_200000", "title.gen_gold_200000_cond", "title.buff_gold150",
                Metric.TOTAL_GOLD, 200000L, 150, 0, 0f),
        GEN_GOLD_1000000("gen_gold_1000000", TitleTier.GENERAL, "title.gen_gold_1000000", "title.gen_gold_1000000_cond", "title.buff_gold200",
                Metric.TOTAL_GOLD, 1000000L, 200, 0, 0f),
        GEN_GOLD_5000000("gen_gold_5000000", TitleTier.GENERAL, "title.gen_gold_5000000", "title.gen_gold_5000000_cond", "title.buff_hp1_gold100",
                Metric.TOTAL_GOLD, 5000000L, 100, 1, 0f),
        GEN_GOLD_20000000("gen_gold_20000000", TitleTier.GENERAL, "title.gen_gold_20000000", "title.gen_gold_20000000_cond", "title.buff_hp2_gold150",
                Metric.TOTAL_GOLD, 20000000L, 150, 2, 0f),
        GEN_CUSTOM_10("gen_custom_10", TitleTier.GENERAL, "title.gen_custom_10", "title.gen_custom_10_cond", "title.buff_gold100",
                Metric.CUSTOM_SHOP_USES, 10, 100, 0, 0f),
        GEN_CUSTOM_30("gen_custom_30", TitleTier.GENERAL, "title.gen_custom_30", "title.gen_custom_30_cond", "title.buff_hp1_gold100",
                Metric.CUSTOM_SHOP_USES, 30, 100, 1, 0f),
        GEN_CUSTOM_100("gen_custom_100", TitleTier.GENERAL, "title.gen_custom_100", "title.gen_custom_100_cond", "title.buff_hp2_gold150",
                Metric.CUSTOM_SHOP_USES, 100, 150, 2, 0f),
        GEN_RESELLER_10("gen_reseller_10", TitleTier.GENERAL, "title.gen_reseller_10", "title.gen_reseller_10_cond", "title.buff_gold100",
                Metric.RESELLER_USES, 10, 100, 0, 0f),
        GEN_RESELLER_30("gen_reseller_30", TitleTier.GENERAL, "title.gen_reseller_30", "title.gen_reseller_30_cond", "title.buff_gold150",
                Metric.RESELLER_USES, 30, 150, 0, 0f),
        GEN_RESELLER_100("gen_reseller_100", TitleTier.GENERAL, "title.gen_reseller_100", "title.gen_reseller_100_cond", "title.buff_gold200",
                Metric.RESELLER_USES, 100, 200, 0, 0f),
        GEN_TIMESALE_20("gen_timesale_20", TitleTier.GENERAL, "title.gen_timesale_20", "title.gen_timesale_20_cond", "title.buff_gold100",
                Metric.TIME_SALE_PURCHASES, 20, 100, 0, 0f),
        GEN_TIMESALE_50("gen_timesale_50", TitleTier.GENERAL, "title.gen_timesale_50", "title.gen_timesale_50_cond", "title.buff_gold150",
                Metric.TIME_SALE_PURCHASES, 50, 150, 0, 0f),
        GEN_TIMESALE_100("gen_timesale_100", TitleTier.GENERAL, "title.gen_timesale_100", "title.gen_timesale_100_cond", "title.buff_gold200",
                Metric.TIME_SALE_PURCHASES, 100, 200, 0, 0f),
        GEN_GADGET_50("gen_gadget_50", TitleTier.GENERAL, "title.gen_gadget_50", "title.gen_gadget_50_cond", "title.buff_dp5",
                Metric.GADGET_USES, 50, 0, 0, 5f),
        GEN_GADGET_150("gen_gadget_150", TitleTier.GENERAL, "title.gen_gadget_150", "title.gen_gadget_150_cond", "title.buff_dp10",
                Metric.GADGET_USES, 150, 0, 0, 10f),
        GEN_GADGET_300("gen_gadget_300", TitleTier.GENERAL, "title.gen_gadget_300", "title.gen_gadget_300_cond", "title.buff_hp1_gold100",
                Metric.GADGET_USES, 300, 100, 1, 0f),
        GEN_THROW_30("gen_throw_30", TitleTier.GENERAL, "title.gen_throw_30", "title.gen_throw_30_cond", "title.buff_hp1",
                Metric.THROW_KILLS, 30, 0, 1, 0f),
        GEN_THROW_100("gen_throw_100", TitleTier.GENERAL, "title.gen_throw_100", "title.gen_throw_100_cond", "title.buff_hp2",
                Metric.THROW_KILLS, 100, 0, 2, 0f),
        GEN_THROW_300("gen_throw_300", TitleTier.GENERAL, "title.gen_throw_300", "title.gen_throw_300_cond", "title.buff_hp3",
                Metric.THROW_KILLS, 300, 0, 3, 0f),
        GEN_DP200_1("gen_dp200_1", TitleTier.GENERAL, "title.gen_dp200_1", "title.gen_dp200_1_cond", "title.buff_dp5",
                Metric.TOTAL_DP200, 1, 0, 0, 5f),
        GEN_DP200_10("gen_dp200_10", TitleTier.GENERAL, "title.gen_dp200_10", "title.gen_dp200_10_cond", "title.buff_dp10",
                Metric.TOTAL_DP200, 10, 0, 0, 10f),
        GEN_DP200_50("gen_dp200_50", TitleTier.GENERAL, "title.gen_dp200_50", "title.gen_dp200_50_cond", "title.buff_hp2_gold150",
                Metric.TOTAL_DP200, 50, 150, 2, 0f),
        GEN_DP150_BOSS_1("gen_dp150_boss_1", TitleTier.GENERAL, "title.gen_dp150_boss_1", "title.gen_dp150_boss_1_cond", "title.buff_hp1",
                Metric.TOTAL_DP150_BOSS, 1, 0, 1, 0f),
        GEN_DP150_BOSS_5("gen_dp150_boss_5", TitleTier.GENERAL, "title.gen_dp150_boss_5", "title.gen_dp150_boss_5_cond", "title.buff_hp2",
                Metric.TOTAL_DP150_BOSS, 5, 0, 2, 0f),
        GEN_DP150_BOSS_20("gen_dp150_boss_20", TitleTier.GENERAL, "title.gen_dp150_boss_20", "title.gen_dp150_boss_20_cond", "title.buff_hp3",
                Metric.TOTAL_DP150_BOSS, 20, 0, 3, 0f),
        GEN_DP100_STREAK_10("gen_dp100_streak_10", TitleTier.GENERAL, "title.gen_dp100_streak_10", "title.gen_dp100_streak_10_cond", "title.buff_dp5",
                Metric.DP100_CLEAR_STREAK, 10, 0, 0, 5f),
        GEN_DP100_STREAK_20("gen_dp100_streak_20", TitleTier.GENERAL, "title.gen_dp100_streak_20", "title.gen_dp100_streak_20_cond", "title.buff_dp10",
                Metric.DP100_CLEAR_STREAK, 20, 0, 0, 10f),
        GEN_DP100_STREAK_30("gen_dp100_streak_30", TitleTier.GENERAL, "title.gen_dp100_streak_30", "title.gen_dp100_streak_30_cond", "title.buff_hp2_gold150",
                Metric.DP100_CLEAR_STREAK, 30, 150, 2, 0f),

        // 90Fの先100称号（Issue #265 最終段階有効化・入口からの到達距離読み替え対応）
        INF_DIST_90("inf_dist_90", TitleTier.INFINITE, "title.inf_dist_90", "title.inf_dist_90_cond", "title.buff_gold100",
                Metric.INFINITE_DISTANCE, 90, 100, 0, 0f),
        INF_DIST_95("inf_dist_95", TitleTier.INFINITE, "title.inf_dist_95", "title.inf_dist_95_cond", "title.buff_gold100",
                Metric.INFINITE_DISTANCE, 95, 100, 0, 0f),
        INF_DIST_100("inf_dist_100", TitleTier.INFINITE, "title.inf_dist_100", "title.inf_dist_100_cond", "title.buff_hp1",
                Metric.INFINITE_DISTANCE, 100, 0, 1, 0f),
        INF_DIST_110("inf_dist_110", TitleTier.INFINITE, "title.inf_dist_110", "title.inf_dist_110_cond", "title.buff_hp1",
                Metric.INFINITE_DISTANCE, 110, 0, 1, 0f),
        INF_DIST_120("inf_dist_120", TitleTier.INFINITE, "title.inf_dist_120", "title.inf_dist_120_cond", "title.buff_dp5",
                Metric.INFINITE_DISTANCE, 120, 0, 0, 5f),
        INF_DIST_150("inf_dist_150", TitleTier.INFINITE, "title.inf_dist_150", "title.inf_dist_150_cond", "title.buff_dp5",
                Metric.INFINITE_DISTANCE, 150, 0, 0, 5f),
        INF_DIST_200("inf_dist_200", TitleTier.INFINITE, "title.inf_dist_200", "title.inf_dist_200_cond", "title.buff_gold150",
                Metric.INFINITE_DISTANCE, 200, 150, 0, 0f),
        INF_DIST_300("inf_dist_300", TitleTier.INFINITE, "title.inf_dist_300", "title.inf_dist_300_cond", "title.buff_hp2",
                Metric.INFINITE_DISTANCE, 300, 0, 2, 0f),
        INF_DIST_500("inf_dist_500", TitleTier.INFINITE, "title.inf_dist_500", "title.inf_dist_500_cond", "title.buff_hp2_gold150",
                Metric.INFINITE_DISTANCE, 500, 150, 2, 0f),
        INF_DIST_1000("inf_dist_1000", TitleTier.INFINITE, "title.inf_dist_1000", "title.inf_dist_1000_cond", "title.buff_hp2_gold150",
                Metric.INFINITE_DISTANCE, 1000, 150, 2, 0f),
        INF_SEEN_1("inf_seen_1", TitleTier.INFINITE, "title.inf_seen_1", "title.inf_seen_1_cond", "title.buff_gold100",
                Metric.INFINITE_SEEN_KINDS, 1, 100, 0, 0f),
        INF_SEEN_3("inf_seen_3", TitleTier.INFINITE, "title.inf_seen_3", "title.inf_seen_3_cond", "title.buff_gold100",
                Metric.INFINITE_SEEN_KINDS, 3, 100, 0, 0f),
        INF_SEEN_5("inf_seen_5", TitleTier.INFINITE, "title.inf_seen_5", "title.inf_seen_5_cond", "title.buff_hp1",
                Metric.INFINITE_SEEN_KINDS, 5, 0, 1, 0f),
        INF_SEEN_10("inf_seen_10", TitleTier.INFINITE, "title.inf_seen_10", "title.inf_seen_10_cond", "title.buff_hp1",
                Metric.INFINITE_SEEN_KINDS, 10, 0, 1, 0f),
        INF_SEEN_15("inf_seen_15", TitleTier.INFINITE, "title.inf_seen_15", "title.inf_seen_15_cond", "title.buff_dp5",
                Metric.INFINITE_SEEN_KINDS, 15, 0, 0, 5f),
        INF_SEEN_20("inf_seen_20", TitleTier.INFINITE, "title.inf_seen_20", "title.inf_seen_20_cond", "title.buff_dp5",
                Metric.INFINITE_SEEN_KINDS, 20, 0, 0, 5f),
        INF_SEEN_30("inf_seen_30", TitleTier.INFINITE, "title.inf_seen_30", "title.inf_seen_30_cond", "title.buff_gold150",
                Metric.INFINITE_SEEN_KINDS, 30, 150, 0, 0f),
        INF_SEEN_40("inf_seen_40", TitleTier.INFINITE, "title.inf_seen_40", "title.inf_seen_40_cond", "title.buff_hp2",
                Metric.INFINITE_SEEN_KINDS, 40, 0, 2, 0f),
        INF_SEEN_50("inf_seen_50", TitleTier.INFINITE, "title.inf_seen_50", "title.inf_seen_50_cond", "title.buff_dp10",
                Metric.INFINITE_SEEN_KINDS, 50, 0, 0, 10f),
        INF_SEEN_ALL("inf_seen_all", TitleTier.INFINITE, "title.inf_seen_all", "title.inf_seen_all_cond", "title.buff_gold200",
                Metric.INFINITE_SEEN_ALL, 1, 200, 0, 0f),
        INF_DEFEATED_1("inf_defeated_1", TitleTier.INFINITE, "title.inf_defeated_1", "title.inf_defeated_1_cond", "title.buff_gold100",
                Metric.INFINITE_DEFEATED_KINDS, 1, 100, 0, 0f),
        INF_DEFEATED_3("inf_defeated_3", TitleTier.INFINITE, "title.inf_defeated_3", "title.inf_defeated_3_cond", "title.buff_gold100",
                Metric.INFINITE_DEFEATED_KINDS, 3, 100, 0, 0f),
        INF_DEFEATED_5("inf_defeated_5", TitleTier.INFINITE, "title.inf_defeated_5", "title.inf_defeated_5_cond", "title.buff_hp1",
                Metric.INFINITE_DEFEATED_KINDS, 5, 0, 1, 0f),
        INF_DEFEATED_10("inf_defeated_10", TitleTier.INFINITE, "title.inf_defeated_10", "title.inf_defeated_10_cond", "title.buff_hp1",
                Metric.INFINITE_DEFEATED_KINDS, 10, 0, 1, 0f),
        INF_DEFEATED_15("inf_defeated_15", TitleTier.INFINITE, "title.inf_defeated_15", "title.inf_defeated_15_cond", "title.buff_dp5",
                Metric.INFINITE_DEFEATED_KINDS, 15, 0, 0, 5f),
        INF_DEFEATED_20("inf_defeated_20", TitleTier.INFINITE, "title.inf_defeated_20", "title.inf_defeated_20_cond", "title.buff_dp5",
                Metric.INFINITE_DEFEATED_KINDS, 20, 0, 0, 5f),
        INF_DEFEATED_30("inf_defeated_30", TitleTier.INFINITE, "title.inf_defeated_30", "title.inf_defeated_30_cond", "title.buff_gold150",
                Metric.INFINITE_DEFEATED_KINDS, 30, 150, 0, 0f),
        INF_DEFEATED_40("inf_defeated_40", TitleTier.INFINITE, "title.inf_defeated_40", "title.inf_defeated_40_cond", "title.buff_hp2",
                Metric.INFINITE_DEFEATED_KINDS, 40, 0, 2, 0f),
        INF_DEFEATED_50("inf_defeated_50", TitleTier.INFINITE, "title.inf_defeated_50", "title.inf_defeated_50_cond", "title.buff_dp10",
                Metric.INFINITE_DEFEATED_KINDS, 50, 0, 0, 10f),
        INF_DEFEATED_ALL("inf_defeated_all", TitleTier.INFINITE, "title.inf_defeated_all", "title.inf_defeated_all_cond", "title.buff_hp3",
                Metric.INFINITE_DEFEATED_ALL, 1, 0, 3, 0f),
        INF_MASTERED_1("inf_mastered_1", TitleTier.INFINITE, "title.inf_mastered_1", "title.inf_mastered_1_cond", "title.buff_gold100",
                Metric.INFINITE_MASTERED_KINDS, 1, 100, 0, 0f),
        INF_MASTERED_3("inf_mastered_3", TitleTier.INFINITE, "title.inf_mastered_3", "title.inf_mastered_3_cond", "title.buff_gold100",
                Metric.INFINITE_MASTERED_KINDS, 3, 100, 0, 0f),
        INF_MASTERED_5("inf_mastered_5", TitleTier.INFINITE, "title.inf_mastered_5", "title.inf_mastered_5_cond", "title.buff_hp1",
                Metric.INFINITE_MASTERED_KINDS, 5, 0, 1, 0f),
        INF_MASTERED_10("inf_mastered_10", TitleTier.INFINITE, "title.inf_mastered_10", "title.inf_mastered_10_cond", "title.buff_hp1",
                Metric.INFINITE_MASTERED_KINDS, 10, 0, 1, 0f),
        INF_MASTERED_15("inf_mastered_15", TitleTier.INFINITE, "title.inf_mastered_15", "title.inf_mastered_15_cond", "title.buff_dp5",
                Metric.INFINITE_MASTERED_KINDS, 15, 0, 0, 5f),
        INF_MASTERED_20("inf_mastered_20", TitleTier.INFINITE, "title.inf_mastered_20", "title.inf_mastered_20_cond", "title.buff_dp5",
                Metric.INFINITE_MASTERED_KINDS, 20, 0, 0, 5f),
        INF_MASTERED_30("inf_mastered_30", TitleTier.INFINITE, "title.inf_mastered_30", "title.inf_mastered_30_cond", "title.buff_gold150",
                Metric.INFINITE_MASTERED_KINDS, 30, 150, 0, 0f),
        INF_MASTERED_40("inf_mastered_40", TitleTier.INFINITE, "title.inf_mastered_40", "title.inf_mastered_40_cond", "title.buff_hp2",
                Metric.INFINITE_MASTERED_KINDS, 40, 0, 2, 0f),
        INF_MASTERED_50("inf_mastered_50", TitleTier.INFINITE, "title.inf_mastered_50", "title.inf_mastered_50_cond", "title.buff_dp10",
                Metric.INFINITE_MASTERED_KINDS, 50, 0, 0, 10f),
        INF_MASTERED_ALL("inf_mastered_all", TitleTier.INFINITE, "title.inf_mastered_all", "title.inf_mastered_all_cond", "title.buff_hp2_gold150",
                Metric.INFINITE_MASTERED_ALL, 1, 150, 2, 0f),
        INF_KILLS_10("inf_kills_10", TitleTier.INFINITE, "title.inf_kills_10", "title.inf_kills_10_cond", "title.buff_gold100",
                Metric.INFINITE_KILLS, 10, 100, 0, 0f),
        INF_KILLS_50("inf_kills_50", TitleTier.INFINITE, "title.inf_kills_50", "title.inf_kills_50_cond", "title.buff_gold100",
                Metric.INFINITE_KILLS, 50, 100, 0, 0f),
        INF_KILLS_100("inf_kills_100", TitleTier.INFINITE, "title.inf_kills_100", "title.inf_kills_100_cond", "title.buff_hp1",
                Metric.INFINITE_KILLS, 100, 0, 1, 0f),
        INF_KILLS_300("inf_kills_300", TitleTier.INFINITE, "title.inf_kills_300", "title.inf_kills_300_cond", "title.buff_hp1",
                Metric.INFINITE_KILLS, 300, 0, 1, 0f),
        INF_KILLS_500("inf_kills_500", TitleTier.INFINITE, "title.inf_kills_500", "title.inf_kills_500_cond", "title.buff_dp5",
                Metric.INFINITE_KILLS, 500, 0, 0, 5f),
        INF_KILLS_1000("inf_kills_1000", TitleTier.INFINITE, "title.inf_kills_1000", "title.inf_kills_1000_cond", "title.buff_dp5",
                Metric.INFINITE_KILLS, 1000, 0, 0, 5f),
        INF_KILLS_3000("inf_kills_3000", TitleTier.INFINITE, "title.inf_kills_3000", "title.inf_kills_3000_cond", "title.buff_gold150",
                Metric.INFINITE_KILLS, 3000, 150, 0, 0f),
        INF_KILLS_5000("inf_kills_5000", TitleTier.INFINITE, "title.inf_kills_5000", "title.inf_kills_5000_cond", "title.buff_hp2",
                Metric.INFINITE_KILLS, 5000, 0, 2, 0f),
        INF_KILLS_10000("inf_kills_10000", TitleTier.INFINITE, "title.inf_kills_10000", "title.inf_kills_10000_cond", "title.buff_dp10",
                Metric.INFINITE_KILLS, 10000, 0, 0, 10f),
        INF_KILLS_30000("inf_kills_30000", TitleTier.INFINITE, "title.inf_kills_30000", "title.inf_kills_30000_cond", "title.buff_hp3",
                Metric.INFINITE_KILLS, 30000, 0, 3, 0f),
        INF_SAME1_10("inf_same1_10", TitleTier.INFINITE, "title.inf_same1_10", "title.inf_same1_10_cond", "title.buff_gold100",
                Metric.SAME_KIND_KILLS_1, 10, 100, 0, 0f),
        INF_SAME1_30("inf_same1_30", TitleTier.INFINITE, "title.inf_same1_30", "title.inf_same1_30_cond", "title.buff_hp1",
                Metric.SAME_KIND_KILLS_1, 30, 0, 1, 0f),
        INF_SAME1_100("inf_same1_100", TitleTier.INFINITE, "title.inf_same1_100", "title.inf_same1_100_cond", "title.buff_dp5",
                Metric.SAME_KIND_KILLS_1, 100, 0, 0, 5f),
        INF_SAME1_300("inf_same1_300", TitleTier.INFINITE, "title.inf_same1_300", "title.inf_same1_300_cond", "title.buff_hp2",
                Metric.SAME_KIND_KILLS_1, 300, 0, 2, 0f),
        INF_SAME1_1000("inf_same1_1000", TitleTier.INFINITE, "title.inf_same1_1000", "title.inf_same1_1000_cond", "title.buff_hp3",
                Metric.SAME_KIND_KILLS_1, 1000, 0, 3, 0f),
        INF_SAME5_10("inf_same5_10", TitleTier.INFINITE, "title.inf_same5_10", "title.inf_same5_10_cond", "title.buff_gold100",
                Metric.SAME_KIND_KILLS_5, 10, 100, 0, 0f),
        INF_SAME5_30("inf_same5_30", TitleTier.INFINITE, "title.inf_same5_30", "title.inf_same5_30_cond", "title.buff_hp1",
                Metric.SAME_KIND_KILLS_5, 30, 0, 1, 0f),
        INF_SAME5_100("inf_same5_100", TitleTier.INFINITE, "title.inf_same5_100", "title.inf_same5_100_cond", "title.buff_dp5",
                Metric.SAME_KIND_KILLS_5, 100, 0, 0, 5f),
        INF_SAME5_300("inf_same5_300", TitleTier.INFINITE, "title.inf_same5_300", "title.inf_same5_300_cond", "title.buff_hp2",
                Metric.SAME_KIND_KILLS_5, 300, 0, 2, 0f),
        INF_SAME5_1000("inf_same5_1000", TitleTier.INFINITE, "title.inf_same5_1000", "title.inf_same5_1000_cond", "title.buff_hp3",
                Metric.SAME_KIND_KILLS_5, 1000, 0, 3, 0f),
        INF_GOLD_100000("inf_gold_100000", TitleTier.INFINITE, "title.inf_gold_100000", "title.inf_gold_100000_cond", "title.buff_gold100",
                Metric.INFINITE_GOLD, 100000L, 100, 0, 0f),
        INF_GOLD_300000("inf_gold_300000", TitleTier.INFINITE, "title.inf_gold_300000", "title.inf_gold_300000_cond", "title.buff_gold100",
                Metric.INFINITE_GOLD, 300000L, 100, 0, 0f),
        INF_GOLD_1000000("inf_gold_1000000", TitleTier.INFINITE, "title.inf_gold_1000000", "title.inf_gold_1000000_cond", "title.buff_hp1",
                Metric.INFINITE_GOLD, 1000000L, 0, 1, 0f),
        INF_GOLD_3000000("inf_gold_3000000", TitleTier.INFINITE, "title.inf_gold_3000000", "title.inf_gold_3000000_cond", "title.buff_hp1",
                Metric.INFINITE_GOLD, 3000000L, 0, 1, 0f),
        INF_GOLD_10000000("inf_gold_10000000", TitleTier.INFINITE, "title.inf_gold_10000000", "title.inf_gold_10000000_cond", "title.buff_dp5",
                Metric.INFINITE_GOLD, 10000000L, 0, 0, 5f),
        INF_GOLD_30000000("inf_gold_30000000", TitleTier.INFINITE, "title.inf_gold_30000000", "title.inf_gold_30000000_cond", "title.buff_dp5",
                Metric.INFINITE_GOLD, 30000000L, 0, 0, 5f),
        INF_GOLD_100000000("inf_gold_100000000", TitleTier.INFINITE, "title.inf_gold_100000000", "title.inf_gold_100000000_cond", "title.buff_gold150",
                Metric.INFINITE_GOLD, 100000000L, 150, 0, 0f),
        INF_GOLD_300000000("inf_gold_300000000", TitleTier.INFINITE, "title.inf_gold_300000000", "title.inf_gold_300000000_cond", "title.buff_hp2",
                Metric.INFINITE_GOLD, 300000000L, 0, 2, 0f),
        INF_GOLD_1000000000("inf_gold_1000000000", TitleTier.INFINITE, "title.inf_gold_1000000000", "title.inf_gold_1000000000_cond", "title.buff_dp10",
                Metric.INFINITE_GOLD, 1000000000L, 0, 0, 10f),
        INF_GOLD_3000000000("inf_gold_3000000000", TitleTier.INFINITE, "title.inf_gold_3000000000", "title.inf_gold_3000000000_cond", "title.buff_hp3",
                Metric.INFINITE_GOLD, 3000000000L, 0, 3, 0f),
        INF_DP200_1("inf_dp200_1", TitleTier.INFINITE, "title.inf_dp200_1", "title.inf_dp200_1_cond", "title.buff_gold100",
                Metric.INFINITE_DP200, 1, 100, 0, 0f),
        INF_DP200_5("inf_dp200_5", TitleTier.INFINITE, "title.inf_dp200_5", "title.inf_dp200_5_cond", "title.buff_gold100",
                Metric.INFINITE_DP200, 5, 100, 0, 0f),
        INF_DP200_10("inf_dp200_10", TitleTier.INFINITE, "title.inf_dp200_10", "title.inf_dp200_10_cond", "title.buff_hp1",
                Metric.INFINITE_DP200, 10, 0, 1, 0f),
        INF_DP200_30("inf_dp200_30", TitleTier.INFINITE, "title.inf_dp200_30", "title.inf_dp200_30_cond", "title.buff_hp1",
                Metric.INFINITE_DP200, 30, 0, 1, 0f),
        INF_DP200_50("inf_dp200_50", TitleTier.INFINITE, "title.inf_dp200_50", "title.inf_dp200_50_cond", "title.buff_dp5",
                Metric.INFINITE_DP200, 50, 0, 0, 5f),
        INF_DP200_100("inf_dp200_100", TitleTier.INFINITE, "title.inf_dp200_100", "title.inf_dp200_100_cond", "title.buff_dp5",
                Metric.INFINITE_DP200, 100, 0, 0, 5f),
        INF_DP200_300("inf_dp200_300", TitleTier.INFINITE, "title.inf_dp200_300", "title.inf_dp200_300_cond", "title.buff_gold150",
                Metric.INFINITE_DP200, 300, 150, 0, 0f),
        INF_DP200_500("inf_dp200_500", TitleTier.INFINITE, "title.inf_dp200_500", "title.inf_dp200_500_cond", "title.buff_hp2",
                Metric.INFINITE_DP200, 500, 0, 2, 0f),
        INF_DP200_1000("inf_dp200_1000", TitleTier.INFINITE, "title.inf_dp200_1000", "title.inf_dp200_1000_cond", "title.buff_dp10",
                Metric.INFINITE_DP200, 1000, 0, 0, 10f),
        INF_DP200_3000("inf_dp200_3000", TitleTier.INFINITE, "title.inf_dp200_3000", "title.inf_dp200_3000_cond", "title.buff_hp3",
                Metric.INFINITE_DP200, 3000, 0, 3, 0f),
        INF_NODMG_1("inf_nodmg_1", TitleTier.INFINITE, "title.inf_nodmg_1", "title.inf_nodmg_1_cond", "title.buff_gold100",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 1, 100, 0, 0f),
        INF_NODMG_3("inf_nodmg_3", TitleTier.INFINITE, "title.inf_nodmg_3", "title.inf_nodmg_3_cond", "title.buff_gold100",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 3, 100, 0, 0f),
        INF_NODMG_5("inf_nodmg_5", TitleTier.INFINITE, "title.inf_nodmg_5", "title.inf_nodmg_5_cond", "title.buff_hp1",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 5, 0, 1, 0f),
        INF_NODMG_10("inf_nodmg_10", TitleTier.INFINITE, "title.inf_nodmg_10", "title.inf_nodmg_10_cond", "title.buff_hp1",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 10, 0, 1, 0f),
        INF_NODMG_20("inf_nodmg_20", TitleTier.INFINITE, "title.inf_nodmg_20", "title.inf_nodmg_20_cond", "title.buff_dp5",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 20, 0, 0, 5f),
        INF_NODMG_30("inf_nodmg_30", TitleTier.INFINITE, "title.inf_nodmg_30", "title.inf_nodmg_30_cond", "title.buff_dp5",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 30, 0, 0, 5f),
        INF_NODMG_50("inf_nodmg_50", TitleTier.INFINITE, "title.inf_nodmg_50", "title.inf_nodmg_50_cond", "title.buff_gold150",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 50, 150, 0, 0f),
        INF_NODMG_100("inf_nodmg_100", TitleTier.INFINITE, "title.inf_nodmg_100", "title.inf_nodmg_100_cond", "title.buff_hp2",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 100, 0, 2, 0f),
        INF_NODMG_200("inf_nodmg_200", TitleTier.INFINITE, "title.inf_nodmg_200", "title.inf_nodmg_200_cond", "title.buff_dp10",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 200, 0, 0, 10f),
        INF_NODMG_500("inf_nodmg_500", TitleTier.INFINITE, "title.inf_nodmg_500", "title.inf_nodmg_500_cond", "title.buff_hp3",
                Metric.INFINITE_NO_DAMAGE_CLEAR, 500, 0, 3, 0f),
        INF_ENTRIES_1("inf_entries_1", TitleTier.INFINITE, "title.inf_entries_1", "title.inf_entries_1_cond", "title.buff_gold100",
                Metric.INFINITE_ENTRIES, 1, 100, 0, 0f),
        INF_ENTRIES_3("inf_entries_3", TitleTier.INFINITE, "title.inf_entries_3", "title.inf_entries_3_cond", "title.buff_gold100",
                Metric.INFINITE_ENTRIES, 3, 100, 0, 0f),
        INF_ENTRIES_5("inf_entries_5", TitleTier.INFINITE, "title.inf_entries_5", "title.inf_entries_5_cond", "title.buff_hp1",
                Metric.INFINITE_ENTRIES, 5, 0, 1, 0f),
        INF_ENTRIES_10("inf_entries_10", TitleTier.INFINITE, "title.inf_entries_10", "title.inf_entries_10_cond", "title.buff_hp1",
                Metric.INFINITE_ENTRIES, 10, 0, 1, 0f),
        INF_ENTRIES_20("inf_entries_20", TitleTier.INFINITE, "title.inf_entries_20", "title.inf_entries_20_cond", "title.buff_dp5",
                Metric.INFINITE_ENTRIES, 20, 0, 0, 5f),
        INF_ENTRIES_30("inf_entries_30", TitleTier.INFINITE, "title.inf_entries_30", "title.inf_entries_30_cond", "title.buff_dp5",
                Metric.INFINITE_ENTRIES, 30, 0, 0, 5f),
        INF_ENTRIES_50("inf_entries_50", TitleTier.INFINITE, "title.inf_entries_50", "title.inf_entries_50_cond", "title.buff_gold150",
                Metric.INFINITE_ENTRIES, 50, 150, 0, 0f),
        INF_ENTRIES_100("inf_entries_100", TitleTier.INFINITE, "title.inf_entries_100", "title.inf_entries_100_cond", "title.buff_hp2",
                Metric.INFINITE_ENTRIES, 100, 0, 2, 0f),
        INF_ENTRIES_200("inf_entries_200", TitleTier.INFINITE, "title.inf_entries_200", "title.inf_entries_200_cond", "title.buff_dp10",
                Metric.INFINITE_ENTRIES, 200, 0, 0, 10f),
        INF_ENTRIES_500("inf_entries_500", TitleTier.INFINITE, "title.inf_entries_500", "title.inf_entries_500_cond", "title.buff_hp3",
                Metric.INFINITE_ENTRIES, 500, 0, 3, 0f);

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

    private final Stage[] stages = new Stage[ENEMY_KINDS.length];
    private final int[] defeats = new int[ENEMY_KINDS.length];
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

    /** 中層（51〜80F・出現対象）の敵種総数を返す。 */
    public int middleTotalKinds() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (isMiddleFloorEnemy(ACTIVE_ENEMY_KINDS[i])) {
                c++;
            }
        }
        return c;
    }

    /** 中層の敵の目撃種数を返す。 */
    public int middleSeenCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isMiddleFloorEnemy(k) && stages[k.ordinal()].code >= Stage.SEEN.code) {
                c++;
            }
        }
        return c;
    }

    /** 中層の敵の撃破種数を返す。 */
    public int middleDefeatedCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isMiddleFloorEnemy(k) && stages[k.ordinal()].code >= Stage.DEFEATED.code) {
                c++;
            }
        }
        return c;
    }

    /** 中層の敵の詳細解明種数を返す。 */
    public int middleMasteredCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isMiddleFloorEnemy(k) && stages[k.ordinal()] == Stage.MASTERED) {
                c++;
            }
        }
        return c;
    }

    /** 上層（81〜90F・出現対象、出現除外種は含まない）の敵種総数を返す。 */
    public int upperTotalKinds() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (isUpperFloorEnemy(ACTIVE_ENEMY_KINDS[i])) {
                c++;
            }
        }
        return c;
    }

    /** 上層の敵の目撃種数を返す。 */
    public int upperSeenCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isUpperFloorEnemy(k) && stages[k.ordinal()].code >= Stage.SEEN.code) {
                c++;
            }
        }
        return c;
    }

    /** 上層の敵の撃破種数を返す。 */
    public int upperDefeatedCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isUpperFloorEnemy(k) && stages[k.ordinal()].code >= Stage.DEFEATED.code) {
                c++;
            }
        }
        return c;
    }

    /** 上層の敵の詳細解明種数を返す。 */
    public int upperMasteredCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isUpperFloorEnemy(k) && stages[k.ordinal()] == Stage.MASTERED) {
                c++;
            }
        }
        return c;
    }

    /** 90Fの先（出現対象）の敵種総数を返す。 */
    public int infiniteTotalKinds() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (isInfiniteFloorEnemy(ACTIVE_ENEMY_KINDS[i])) {
                c++;
            }
        }
        return c;
    }

    /** 90Fの先の敵の目撃種数を返す。 */
    public int infiniteSeenCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isInfiniteFloorEnemy(k) && stages[k.ordinal()].code >= Stage.SEEN.code) {
                c++;
            }
        }
        return c;
    }

    /** 90Fの先の敵の撃破種数を返す。 */
    public int infiniteDefeatedCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isInfiniteFloorEnemy(k) && stages[k.ordinal()].code >= Stage.DEFEATED.code) {
                c++;
            }
        }
        return c;
    }

    /** 90Fの先の敵の詳細解明種数を返す。 */
    public int infiniteMasteredCount() {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            Enemy.Kind k = ACTIVE_ENEMY_KINDS[i];
            if (isInfiniteFloorEnemy(k) && stages[k.ordinal()] == Stage.MASTERED) {
                c++;
            }
        }
        return c;
    }

    /** 同一種を minDefeats 体以上撃破した敵種数を返す（出現対象のみ）。 */
    public int sameKindDefeatCountAtLeast(int minDefeats) {
        int c = 0;
        for (int i = 0; i < ACTIVE_ENEMY_KINDS.length; i++) {
            if (defeats[ACTIVE_ENEMY_KINDS[i].ordinal()] >= minDefeats) {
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
        Title[] titles = TITLES;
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
            case MIDDLE_SEEN_KINDS:
                return middleSeenCount() >= req;
            case MIDDLE_SEEN_ALL: {
                int total = middleTotalKinds();
                return total > 0 && middleSeenCount() >= total;
            }
            case MIDDLE_DEFEATED_KINDS:
                return middleDefeatedCount() >= req;
            case MIDDLE_DEFEATED_ALL: {
                int total = middleTotalKinds();
                return total > 0 && middleDefeatedCount() >= total;
            }
            case MIDDLE_MASTERED_KINDS:
                return middleMasteredCount() >= req;
            case MIDDLE_MASTERED_ALL: {
                int total = middleTotalKinds();
                return total > 0 && middleMasteredCount() >= total;
            }
            case MIDDLE_KILLS:
                return titleStats.middleKills() >= req;
            case MIDDLE_GOLD:
                return titleStats.middleGold() >= req;
            case MIDDLE_DP200:
                return titleStats.middleDp200Count() >= req;
            case MIDDLE_DP150_BOSS:
                return titleStats.middleDp150BossKills() >= req;
            case MIDDLE_NO_DAMAGE_CLEAR:
                return titleStats.middleNoDamageClears() >= req;
            case UPPER_SEEN_KINDS:
                return upperSeenCount() >= req;
            case UPPER_SEEN_ALL: {
                int total = upperTotalKinds();
                return total > 0 && upperSeenCount() >= total;
            }
            case UPPER_DEFEATED_KINDS:
                return upperDefeatedCount() >= req;
            case UPPER_DEFEATED_ALL: {
                int total = upperTotalKinds();
                return total > 0 && upperDefeatedCount() >= total;
            }
            case UPPER_MASTERED_KINDS:
                return upperMasteredCount() >= req;
            case UPPER_MASTERED_ALL: {
                int total = upperTotalKinds();
                return total > 0 && upperMasteredCount() >= total;
            }
            case UPPER_KILLS:
                return titleStats.upperKills() >= req;
            case INFINITE_DISTANCE: {
                int reached = Math.max(titleStats.maxInfiniteDistance(),
                        titleStats.maxFloorReached() >= TitleStats.INFINITE_MIN_FLOOR
                                ? titleStats.maxFloorReached() : 0);
                return reached >= req;
            }
            case INFINITE_SEEN_KINDS:
                return infiniteSeenCount() >= req;
            case INFINITE_SEEN_ALL: {
                int total = infiniteTotalKinds();
                return total > 0 && infiniteSeenCount() >= total;
            }
            case INFINITE_DEFEATED_KINDS:
                return infiniteDefeatedCount() >= req;
            case INFINITE_DEFEATED_ALL: {
                int total = infiniteTotalKinds();
                return total > 0 && infiniteDefeatedCount() >= total;
            }
            case INFINITE_MASTERED_KINDS:
                return infiniteMasteredCount() >= req;
            case INFINITE_MASTERED_ALL: {
                int total = infiniteTotalKinds();
                return total > 0 && infiniteMasteredCount() >= total;
            }
            case INFINITE_KILLS:
                return titleStats.infiniteKills() >= req;
            case SAME_KIND_KILLS_1:
                return sameKindDefeatCountAtLeast((int) req) >= 1;
            case SAME_KIND_KILLS_5:
                return sameKindDefeatCountAtLeast((int) req) >= 5;
            case INFINITE_GOLD:
                return titleStats.infiniteGold() >= req;
            case INFINITE_DP200:
                return titleStats.infiniteDp200Count() >= req;
            case INFINITE_NO_DAMAGE_CLEAR:
                return titleStats.infiniteNoDamageClears() >= req;
            case INFINITE_ENTRIES:
                return titleStats.infiniteEntries() >= req;
            case TOTAL_RUNS:
                return titleStats.totalRuns() >= req;
            case TOTAL_KILLS:
                return titleStats.totalKills() >= req;
            case TOTAL_GOLD:
                return titleStats.totalGold() >= req;
            case GADGET_USES:
                return titleStats.gadgetUses() >= req;
            case THROW_KILLS:
                return titleStats.throwKills() >= req;
            case TOTAL_DP200:
                return titleStats.totalDp200Count() >= req;
            case TOTAL_DP150_BOSS:
                return titleStats.totalDp150BossKills() >= req;
            case DP100_CLEAR_STREAK:
                return titleStats.maxDp100ClearStreak() >= req;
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
        Title[] all = TITLES;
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
        Title[] all = TITLES;
        for (int i = 0; i < all.length; i++) {
            if (all[i] != Title.NONE && isTitleUnlocked(all[i])) {
                count++;
            }
        }
        return count;
    }

    /** NONE を除く全称号数（現在有効な称号数）を返す。 */
    public int totalUnlockableTitles() {
        return Math.max(0, TITLES.length - 1);
    }

    /** 未解放称号の個数を返す（UIでは名前・条件を出さずこの個数のみ表示する）。 */
    public int lockedTitleCount() {
        return Math.max(0, totalUnlockableTitles() - unlockedTitleCount());
    }

    /** 称号タブ向けの解放状況サマリー文字列を返す（未解放は個数のみ）。 */
    public String formatTitleSummary() {
        return formatTitleSummary(unlockedTitleCount());
    }

    /** 既知の解放済み称号数からサマリー文字列を組み立てる（描画経路の二重 sync 回避用、Issue #629）。 */
    String formatTitleSummary(int unlocked) {
        int total = totalUnlockableTitles();
        int clampedUnlocked = Math.max(0, Math.min(unlocked, total));
        int locked = Math.max(0, total - clampedUnlocked);
        return Localization.t("enc.title_summary", clampedUnlocked, total, locked);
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
        return titleUnlockSnapshotInto(null);
    }

    /**
     * 全称号の解放状態スナップショットを指定バッファへ書き込む（Issue #616）。
     * {@code out} が {@code null} または長さが不足する場合は新規配列を確保して返す。
     */
    public boolean[] titleUnlockSnapshotInto(boolean[] out) {
        Title[] titles = TITLES;
        boolean[] snap = (out == null || out.length < titles.length)
                ? new boolean[titles.length]
                : out;
        for (int i = 0; i < titles.length; i++) {
            snap[i] = isTitleUnlocked(titles[i]);
        }
        return snap;
    }

    /** 指定スナップショット以降に新たに解放された称号一覧を返す（Issue #181）。 */
    public List<Title> newlyUnlockedSince(boolean[] before) {
        syncTitleUnlocks();
        List<Title> unlocked = null;
        Title[] titles = TITLES;
        for (int i = 0; i < titles.length; i++) {
            boolean wasUnlocked = before != null && i < before.length && before[i];
            if (!wasUnlocked && isTitleUnlocked(titles[i])) {
                if (unlocked == null) {
                    unlocked = new ArrayList<Title>();
                }
                unlocked.add(titles[i]);
            }
        }
        return unlocked == null ? Collections.<Title>emptyList() : unlocked;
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
        int size = tab == 0 ? ACTIVE_ENEMY_KINDS.length : TITLES.length;
        if (size <= 0) {
            return -1;
        }
        return Math.max(0, Math.min(cursor, size - 1));
    }

    /** 永続保存用の図鑑エントリ文字列へシリアライズする。 */
    public String serializeEntries() {
        StringBuilder sb = new StringBuilder();
        Enemy.Kind[] kinds = ENEMY_KINDS;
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
        Title[] all = TITLES;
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
