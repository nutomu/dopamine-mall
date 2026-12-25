package com.nutomu.dopaminemall;

/**
 * 敵が持つ特殊スキルの一元定義（Issue #321）。
 * 各スキルの表示名・スキルコスト割合（モブ総予算からの先引き率）・説明を
 * マスターデータとして管理し、{@link Enemy.Kind} の定義・行動判定・図鑑／ダッシュボード表示の
 * 単一の参照元とする。
 *
 * <p>GWT（HTML5）ビルド互換のため、Java 8 標準 API のみを使用する。</p>
 */
public enum EnemySkill {
    /** 倍速2歩（逃げ出した犬・異形ネズミUMA・歪みドパガキ）。 */
    DOUBLE_SPEED(
            "倍速2歩",
            "Double Speed",
            0.25,
            "1ターンに2歩移動する（攻撃は1ターン1回）",
            "Moves 2 tiles per turn (attacks once per turn)"),
    /** 盗み＋逃走（スリ・万引き犯）。 */
    STEAL_AND_FLEE(
            "盗み＋逃走",
            "Steal & Flee",
            0.15,
            "攻撃時に50%でアイテムを盗み、2歩/ターンで逃走・ワープする",
            "50% chance to steal an item on hit, then flees 2 steps/turn and warps"),
    /** 盗み＋逃走（強化）（歪み万引き犯）。 */
    STEAL_AND_FLEE_ENHANCED(
            "盗み＋逃走（強化）",
            "Enhanced Steal & Flee",
            0.20,
            "攻撃時に70%でアイテムを盗み、3歩/ターンで高速逃走・3ターンでワープする",
            "70% chance to steal an item on hit, then flees 3 steps/turn and warps after 3 turns"),
    /** 割引シール付与（割引シールを貼る店員）。 */
    DISCOUNT_STICKER(
            "割引シール付与",
            "Discount Sticker",
            0.10,
            "隣接時に確率で持ち物に割引シールを貼る",
            "Chance to slap a discount sticker onto an item when adjacent"),
    /** 遠距離メダル投げ（ゲームセンター店員）。 */
    MEDAL_THROW(
            "遠距離メダル投げ",
            "Medal Throw",
            0.10,
            "直線上の射程内にいる主人公へメダルを投げる",
            "Throws a medal at the player along a clear straight line"),
    /** 広範囲索敵（おせっかい店員）。 */
    WIDE_CHASE(
            "広範囲索敵",
            "Wide Search",
            0.05,
            "通常より広い範囲（8マス）から主人公を追跡する",
            "Chases the player from a wider range (8 tiles)"),
    /** 超広範囲索敵（歪み警備員）。 */
    SUPER_WIDE_CHASE(
            "超広範囲索敵",
            "Ultra-Wide Search",
            0.10,
            "非常に広い範囲（10マス）から主人公を追跡する",
            "Chases the player from an ultra-wide range (10 tiles)"),
    /** 滑る床生成（清掃員）。 */
    SLIPPERY_TRAIL(
            "滑る床生成",
            "Slippery Trail",
            0.10,
            "滑る床を無効化し、移動元の床を滑る床に変える",
            "Immune to slippery floors and leaves a slippery tile behind"),
    /** 滑る床拡散（歪み清掃員）。 */
    SLIPPERY_SPREAD(
            "滑る床拡散",
            "Slippery Spread",
            0.15,
            "滑る床を無効化し、移動元と上下左右の床を滑る床に変える",
            "Immune to slippery floors and spreads slippery tiles in a cross"),
    /** 攻撃後離脱（逃げ出した鳥）。 */
    HIT_AND_RUN(
            "攻撃後後退",
            "Hit & Run",
            0.10,
            "攻撃した直後に主人公から1歩離れる",
            "Retreats 1 tile away immediately after attacking"),
    /** 毒付与（逃げ出した蛇）。 */
    POISON_BITE(
            "毒付与",
            "Poison Attack",
            0.10,
            "攻撃時に確率で毒状態を付与する",
            "Chance to inflict Poison on hit"),
    /** 毒／麻痺付与（本物の怪人）。 */
    POISON_OR_PARALYSIS(
            "毒／麻痺付与",
            "Poison or Paralysis",
            0.10,
            "攻撃時に確率で毒または麻痺状態を付与する",
            "Chance to inflict Poison or Paralysis on hit"),
    /** 正義の裁き（同士討ち）（歪んだ戦隊ヒーロー）。 */
    INDISCRIMINATE_JUSTICE(
            "同士討ち",
            "Indiscriminate Justice",
            0.05,
            "主人公に隣接していないとき隣接する他の通常敵を攻撃する",
            "Attacks adjacent non-boss enemies when not next to the player"),
    /** 威嚇の叫び（歪みクレーマー）。 */
    DP_DRAIN_SHOUT(
            "混乱の叫び",
            "Intimidating Shout",
            0.15,
            "近距離の視界内で叫び、DPを減少させ確率で混乱を付与する",
            "Shouts at close sight range to drain DP and possibly confuse"),
    /** サボり（サボる店員：弱点行動のためスキルコスト0%）。 */
    SLACK_OFF(
            "サボり",
            "Slack Off",
            0.00,
            "高確率で行動をスキップし、主人公を追わずうろつく（弱点のためコスト0%）",
            "Frequently skips turns and wanders instead of chasing (0% cost weakness)"),
    /** 石化視線（バジリスク：8方向直線上の射程内で麻痺を付与、Issue #387）。 */
    PETRIFY_GAZE(
            "石化視線",
            "Petrify Gaze",
            0.15,
            "直線上の射程内（5マス）にいる主人公を睨み、確率で石化（麻痺）させる",
            "Glares along a clear straight line (5 tiles) to petrify (paralyze) the player"),
    /** 吸血（チュパカブラ・バンパイア：与ダメージの半分を回復、Issue #387）。 */
    LIFE_DRAIN(
            "吸血",
            "Life Drain",
            0.10,
            "攻撃時に与えたダメージの半分（最低1）だけ自身のHPを回復する",
            "Heals itself for half of melee damage dealt (min 1)"),
    /** 魅了・蝙蝠化（バンパイア：攻撃時に混乱付与＋蝙蝠化して離脱、Issue #387）。 */
    CHARM_BAT(
            "魅了・蝙蝠化",
            "Charm & Bat Shift",
            0.15,
            "攻撃時に確率で主人公を魅了（混乱）させ、蝙蝠の姿で最大2歩離脱する",
            "Chance on hit to charm (confuse) the player and shift into a bat to retreat up to 2 tiles"),
    /** 呪符鈍足（キョンシー：攻撃時に確率で鈍足を付与、Issue #387）。 */
    CURSE_SLOW(
            "呪符鈍足",
            "Curse of Slow",
            0.10,
            "攻撃時に確率で主人公に鈍足状態を付与する",
            "Chance to inflict Slow on melee hit"),
    /** 雷撃（麒麟：8方向直線上の遠距離雷ダメージ＋低確率麻痺、Issue #387）。 */
    LIGHTNING_BOLT(
            "雷撃",
            "Lightning Bolt",
            0.15,
            "直線上の射程内（5マス）に雷を落とし、ダメージと低確率で麻痺を与える",
            "Calls down lightning along a clear straight line (5 tiles), dealing damage with a chance to paralyze");

    /** 日本語スキル名。 */
    public final String japaneseName;
    /** 英語スキル名。 */
    public final String englishName;
    /** スキルコスト割合（総予算から先引きする割合。0.0〜1.0未満）。 */
    public final double costRatio;
    /** 日本語説明。 */
    public final String japaneseDescription;
    /** 英語説明。 */
    public final String englishDescription;

    EnemySkill(String japaneseName, String englishName, double costRatio,
               String japaneseDescription, String englishDescription) {
        this.japaneseName = japaneseName;
        this.englishName = englishName;
        this.costRatio = costRatio;
        this.japaneseDescription = japaneseDescription;
        this.englishDescription = englishDescription;
    }

    /** 現在の言語でのスキル表示名。 */
    public String label() {
        return Localization.isJapanese() ? japaneseName : englishName;
    }

    /** 現在の言語でのスキル説明。 */
    public String description() {
        return Localization.isJapanese() ? japaneseDescription : englishDescription;
    }

    /** 指定したスキル群のスキルコスト割合合計を返す。 */
    public static double totalCostRatio(EnemySkill... skills) {
        if (skills == null || skills.length == 0) {
            return 0.0;
        }
        double total = 0.0;
        for (int i = 0; i < skills.length; i++) {
            if (skills[i] != null) {
                total += skills[i].costRatio;
            }
        }
        return total;
    }
}
