package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * M3：敵（下層の3種類）。
 * - 客：弱い・数が多い・うろつく
 * - 店員：普通・プレイヤーを追う
 * - 警備員：強い・プレイヤーを追う・たまに出現
 * M5：階層テーマで敵の顔ぶれを変える。
 * - 1〜50階：下層（客・店員・警備員）
 * - 51〜80階：着ぐるみ（マスコット）と展示から逃げ出した動物
 * - 81〜89階：UMA
 * - 90階以上：天使や神話の存在（天界・平面）
 * 各階層に2種ずつ以上の新しい敵を追加。階層が上がるほど基本ステータスも上がる。
 * ボス：階層の節目にその階層を代表する強力な敵1体。
 * 下層：バイト田中／バイトリーダー／エリート社員／副店長（中ボス）、店長（大ボス）。
 * 中層：下層ボスの狂った版（天界の混入による変容）。
 * 上層：天使（中ボス）、大天使（大ボス）。
 * ステータスは予算ポイント配分型で決まる（Issue #179、2026-12-18 3人合意＋承認）：
 * モブ予算(階数) = 24.0 + 4.1 × 階数 に、ボス係数（通常×1.0／強モブ×1.15／
 * 中ボス×1.45／大ボス×1.70）を掛け、スキルコスト（倍速25%・盗み15%等）を
 * 先引きした残りを配分ポイント（HP 1pt／攻撃 4pt／防御 5pt・上限8%）で割り振る。
 * 強モブ（2026-12-07決定）：通常モブの少し強い個体。出現率は5%程度。
 * 名前や見た目には出さない。
 * 出現は敵種ごとのフロア範囲と重みで決まる（pickKind）。
 * 数値はシミュレーション調整前提の出発点。
 * 下層モブ（2026-12-07決定）：モブの店員（CLERK）は廃止し、モブのアルバイト・
 * 社員に分割（社員の方が少し強い）。客系・店員系のモブを大幅に追加した。
 * 巨大ボス（2026-12-13決定）：全ボスではなく大型ボスだけが複数マスを占める。
 * 試作として巨大着ぐるみと大天使（89F）を長方形2×2=4マスにする。
 * 部位は武器部位（主人公に隣接すると攻撃できるマス）・弱点部位
 * （ダメージ倍率）・無敵部位（ダメージ0）で、向きに連動して回転する。
 * 部位破壊は改善案として保留（未実装）。
 * 速い敵（Issue #9、Issue #179でスキルコストへ一般化）：逃げ出した犬・
 * 逃げ出したサルは1ターンに2歩動ける代わりにスキルコスト25%を総予算から
 * 先引きして残りを配分するため、全階で同階の通常モブより明確に脆い。
 * 攻撃は1ターン1回までで、ターン開始時に隣接していたときだけ攻撃し、
 * 移動して隣接してもそのターンは攻撃しない（MallScreen.fastEnemyTurn）。
 * ボスには付けない。
 */
public class Enemy {
    /** 強モブとして出現する確率（通常モブのみ。2026-12-07決定）。 */
    public static final double STRONG_CHANCE = 0.05;
    // ---- 予算ポイント配分型（Issue #179、2026-12-18 3人合意＋にゅーいち承認） ----
    /** モブ予算の基礎値（pt）。モブ予算(階数) = MOB_BUDGET_BASE + MOB_BUDGET_SLOPE × 階数。 */
    public static final double MOB_BUDGET_BASE = 24.0;
    /** モブ予算の1階あたり増加量（pt/階）。 */
    public static final double MOB_BUDGET_SLOPE = 4.1;
    /** ボス係数：通常モブ。 */
    public static final double BOSS_MULT_NONE = 1.0;
    /** ボス係数：強モブ（5%出現・外見同等での不意打ち死を抑える倍率）。 */
    public static final double BOSS_MULT_STRONG = 1.15;
    /** ボス係数：中ボス。 */
    public static final double BOSS_MULT_MID = 1.45;
    /** ボス係数：大ボス。 */
    public static final double BOSS_MULT_MAJOR = 1.70;
    /** ステータスコスト：HP 1あたり（pt）。 */
    public static final double STAT_COST_HP = 1.0;
    /** ステータスコスト：攻撃力 1あたり（pt）。 */
    public static final double STAT_COST_ATTACK = 4.0;
    /** ステータスコスト：防御力 1あたり（pt）。指数減衰(15/16)の終盤暴走を抑えるため5pt。 */
    public static final double STAT_COST_DEFENSE = 5.0;
    /** 防御配分比率の上限（8%）。指数減衰による終盤の過度な硬化を防ぐ歯止め。 */
    public static final double MAX_DEFENSE_RATIO = 0.08;
    /** 倍速2歩敵のスキルコスト割合（25%先引き、Issue #9 の一般化）。 */
    public static final double SPEED_COST_FRACTION = EnemySkill.DOUBLE_SPEED.costRatio;
    /** 兼用種（モブ兼中ボス）が中ボスとして出現する際のHP寄り配分比率。 */
    private static final double DUAL_ROLE_MID_BOSS_HP_RATIO = 0.63;
    private static final double DUAL_ROLE_MID_BOSS_ATK_RATIO = 0.35;
    private static final double DUAL_ROLE_MID_BOSS_DEF_RATIO = 0.02;

    /** 階数に応じたモブ予算（pt）を返す。 */
    public static double mobBudget(int floorNumber) {
        return MOB_BUDGET_BASE + MOB_BUDGET_SLOPE * Math.max(1, floorNumber);
    }

    /** ボス格・強モブに応じたボス係数を返す。 */
    public static double bossMultiplier(BossRank bossRank, boolean strong) {
        if (bossRank == BossRank.MAJOR) {
            return BOSS_MULT_MAJOR;
        }
        if (bossRank == BossRank.MID) {
            return BOSS_MULT_MID;
        }
        return strong ? BOSS_MULT_STRONG : BOSS_MULT_NONE;
    }
    /**
     * 敵の特効カテゴリ（Issue #199）。
     * 初期は現行36種に合わせた4カテゴリで開始する（機械系は該当敵追加とセットで拡張）。
     */
    public enum Category {
        /** 客系（下層の一般客・迷惑客・万引き犯など）。 */
        CUSTOMER("enemy.cat.customer"),
        /** スタッフ系（店員・警備員・清掃員・バイト・社員・店長・狂ったスタッフ系）。 */
        STAFF("enemy.cat.staff"),
        /** 動物・着ぐるみ系（着ぐるみ・逃げ出した動物・UMA）。 */
        ANIMAL_MASCOT("enemy.cat.animal_mascot"),
        /** 天体・神話系（天使・獅子の神・大天使）。 */
        CELESTIAL("enemy.cat.celestial");

        public final String labelKey;

        Category(String labelKey) {
            this.labelKey = labelKey;
        }

        public String label() {
            return Localization.t(labelKey);
        }
    }

    /** 指定フロアに該当カテゴリの敵（通常モブ・警備員・ボス）が出現し得るかどうか。 */
    public static boolean isCategoryPresentOnFloor(Category category, int floorNumber) {
        if (category == null) {
            return false;
        }
        int floor = Math.max(1, floorNumber);
        for (Kind k : Kind.values()) {
            if (k.category() == category && floor >= k.minFloor && floor <= k.maxFloor) {
                return true;
            }
        }
        return false;
    }

    /** ボスの格。中ボスは大ボスの5階下に出る。 */
    public enum BossRank {
        /** 通常の敵（ボスではない）。 */
        NONE,
        /** 中ボス。 */
        MID,
        /** 大ボス。 */
        MAJOR
    }

    /** 巨大ボスの部位（2026-12-13決定）。通常敵は NORMAL のみ。 */
    public enum Part {
        /** 通常部位（通常敵、ダメージ通常）。 */
        NORMAL,
        /** 武器部位：このマスが主人公に隣接していると敵が攻撃できる。
         * 主人公が攻撃したときのダメージは通常。 */
        WEAPON,
        /** 弱点部位：ダメージ倍率が高い。 */
        WEAK,
        /** 無敵部位：ダメージ0。 */
        INVINCIBLE
    }

    /** 弱点部位のダメージ倍率（2026-12-13決定の範囲1.5〜2倍の中間。
     * 数値はテストプレイ／シミュレーション調整前提）。 */
    public static final double WEAK_PART_MULTIPLIER = 1.75;

    /** 向き0〜7の移動量（MallScreen.DIR_DXY と同じ並び。
     * 0=南、1=南西、2=西、3=北西、4=北、5=北東、6=東、7=南東）。 */
    private static final int[][] FACING_DXY = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1},
            {0, -1}, {1, -1}, {1, 0}, {1, 1}};

    /** 敵の種類。 */
    public enum Kind {
        /** ドパガキ男性客：標準バランス客、青色、記号 'M'。 */
        DOPAKID_MALE("ドパガキ男性客", "Dopakid Male Customer", 'M', 0.48, 0.52, 0.00, 1, 50, 12.5, 0.3f, 0.6f, 1.0f, 55),
        /** ドパガキ女性客：標準バランス客、ピンク色、記号 'F'。 */
        DOPAKID_FEMALE("ドパガキ女性客", "Dopakid Female Customer", 'F', 0.48, 0.52, 0.00, 1, 50, 12.5, 1.0f, 0.55f, 0.75f, 50),
        /** 若警備員：攻撃寄り警備員、赤色、記号 'G'。 */
        GUARD_YOUNG("若警備員", "Young Guard", 'G', 0.46, 0.52, 0.02, 2, 50, 0.0, 0.9f, 0.15f, 0.15f, 80),
        /** 老警備員：防御寄り・硬めの警備員、赤色、記号 'g'。 */
        GUARD_OLD("老警備員", "Old Guard", 'g', 0.48, 0.46, 0.06, 2, 50, 0.0, 0.75f, 0.2f, 0.2f, 65),
        /** 盗撮犯：暗い紫色、記号 'v'。プチパニックに乗じて盗撮する客。 */
        VOYEUR("盗撮犯", "Voyeur", 'v', 0.49, 0.51, 0.00, 3, 50, 5.0, 0.5f, 0.3f, 0.7f, 60),
        /** 痴漢：茶色、記号 'g'。プチパニックの混雑に乗じて痴漢する客。 */
        GROPER("痴漢", "Groper", 'g', 0.50, 0.50, 0.00, 3, 50, 5.0, 0.6f, 0.4f, 0.2f, 75),
        /** スリ：暗い灰色、記号 'p'。盗み＋逃走（スキルコスト15%）。 */
        PICKPOCKET("スリ", "Pickpocket", 'p', 0.48, 0.52, 0.00, 3, 50, 5.0, 0.4f, 0.4f, 0.45f, 55, EnemySkill.STEAL_AND_FLEE),
        /** クレーマー：赤橙色、記号 'C'。主人公を店員と間違えて文句を言う客。 */
        COMPLAINER("クレーマー", "Complainer", 'C', 0.50, 0.49, 0.01, 3, 50, 7.0, 1.0f, 0.3f, 0.2f, 85),
        /** 迷惑系配信者：明るい水色、記号 'n'。配信しながら騒ぐ客。 */
        NUISANCE_STREAMER("迷惑系配信者", "Nuisance Streamer", 'n', 0.50, 0.50, 0.00, 3, 50, 5.0, 0.2f, 0.8f, 0.9f, 60),
        /** 万引き犯：くすんだ緑色、記号 'S'。盗み＋逃走（スキルコスト15%）。 */
        SHOPLIFTER("万引き犯", "Shoplifter", 'S', 0.49, 0.51, 0.00, 3, 50, 2.0, 0.4f, 0.6f, 0.3f, 65, EnemySkill.STEAL_AND_FLEE),
        /** カリスマ店員：金色、記号 'K'。店員の中でやや防御寄り。 */
        CHARISMATIC_CLERK("カリスマ店員", "Charismatic Clerk", 'K', 0.47, 0.49, 0.04, 3, 50, 4.0, 1.0f, 0.8f, 0.2f, 60),
        /** 割引シールを貼る店員：緑色、記号 'D'。割引シール付与（スキルコスト10%）。 */
        DISCOUNT_CLERK("割引シールを貼る店員", "Discount Clerk", 'D', 0.49, 0.51, 0.00, 3, 50, 4.0, 0.3f, 0.8f, 0.3f, 55, EnemySkill.DISCOUNT_STICKER),
        /** ゲームセンター店員：紫色、記号 'a'。遠距離メダル投げ（スキルコスト10%）。 */
        ARCADE_CLERK("ゲームセンター店員", "Arcade Clerk", 'a', 0.48, 0.52, 0.00, 3, 50, 5.0, 0.6f, 0.4f, 0.9f, 60, EnemySkill.MEDAL_THROW),
        /** サボる店員：灰色、記号 'z'。サボり行動は弱点のためスキルコストなし。 */
        SLACKING_CLERK("サボる店員", "Slacking Clerk", 'z', 0.52, 0.48, 0.00, 3, 50, 4.0, 0.6f, 0.6f, 0.6f, 70, EnemySkill.SLACK_OFF),
        /** おせっかい店員：ピンク色、記号 'o'。広範囲追跡（スキルコスト5%）。 */
        MEDDLESOME_CLERK("おせっかい店員", "Meddlesome Clerk", 'o', 0.48, 0.52, 0.00, 3, 50, 4.0, 1.0f, 0.6f, 0.7f, 55, EnemySkill.WIDE_CHASE),
        /** 清掃員：明るい水色、記号 'J'。滑る床生成（スキルコスト10%）。 */
        CLEANER("清掃員", "Cleaner", 'J', 0.50, 0.50, 0.00, 3, 50, 5.0, 0.55f, 0.85f, 0.95f, 60, EnemySkill.SLIPPERY_TRAIL),
        /** 逃げ出した犬：黄土色、記号 'd'（21〜50階、Issue #243）。倍速2歩（スキルコスト25%・紙装甲）。 */
        ESCAPED_DOG("逃げ出した犬", "Escaped Dog", 'd', 0.42, 0.58, 0.00, 21, 50, 5.0, 0.8f, 0.65f, 0.35f, 25, EnemySkill.DOUBLE_SPEED),
        /** 逃げ出した鳥：空色、記号 'f'（21〜50階、Issue #243）。攻撃後に離脱する逃走寄り（スキルコスト10%）。 */
        ESCAPED_BIRD("逃げ出した鳥", "Escaped Bird", 'f', 0.45, 0.55, 0.00, 21, 50, 5.0, 0.55f, 0.8f, 1.0f, 15, EnemySkill.HIT_AND_RUN),
        /** 逃げ出した蛇：深緑色、記号 's'（21〜50階、Issue #243）。毒付与（スキルコスト10%）。 */
        ESCAPED_SNAKE("逃げ出した蛇", "Escaped Snake", 's', 0.46, 0.52, 0.02, 21, 50, 5.0, 0.35f, 0.75f, 0.35f, 20, EnemySkill.POISON_BITE),
        /** クマの着ぐるみ：茶色、記号 'b'（31〜50階、Issue #243）。やや耐久寄り。 */
        BEAR_MASCOT("クマの着ぐるみ", "Bear Mascot", 'b', 0.49, 0.47, 0.04, 31, 50, 4.0, 0.6f, 0.4f, 0.2f, 120),
        /** ウサギの着ぐるみ：白っぽいピンク、記号 'r'（31〜50階、Issue #243）。 */
        RABBIT_MASCOT("ウサギの着ぐるみ", "Rabbit Mascot", 'r', 0.48, 0.50, 0.02, 31, 50, 4.0, 0.95f, 0.85f, 0.9f, 40),
        /** パチモンネズミ着ぐるみ：黒灰色、記号 'm'（31〜50階、Issue #243）。 */
        MOUSE_MASCOT("パチモンネズミ着ぐるみ", "Knockoff Mouse Mascot", 'm', 0.47, 0.51, 0.02, 31, 50, 4.5, 0.35f, 0.35f, 0.45f, 55),
        /** 戦隊ヒーロー：赤色、記号 'H'（31〜50階、Issue #243）。 */
        SENTAI_HERO("戦隊ヒーロー", "Sentai Hero", 'H', 0.46, 0.51, 0.03, 31, 50, 4.5, 0.95f, 0.25f, 0.25f, 75),
        /** 戦隊怪人：暗紫色、記号 'V'（31〜50階、Issue #243）。やや耐久寄り。 */
        SENTAI_VILLAIN("戦隊怪人", "Sentai Villain", 'V', 0.50, 0.45, 0.05, 31, 50, 4.5, 0.45f, 0.25f, 0.55f, 95),
        /** 異形ネズミUMA：暗赤灰色、記号 'u'（51〜80階、Issue #243）。倍速2歩の高速襲撃（スキルコスト25%）。 */
        MOUSE_UMA("異形ネズミUMA", "Aberrant Mouse UMA", 'u', 0.43, 0.57, 0.00, 51, 80, 12.0, 0.45f, 0.2f, 0.3f, 60, EnemySkill.DOUBLE_SPEED),
        /** 本物の怪人：深紫色、記号 'X'（51〜80階、Issue #243）。高耐久＋状態異常（スキルコスト10%）。 */
        REAL_VILLAIN("本物の怪人", "True Villain", 'X', 0.52, 0.41, 0.07, 51, 80, 11.0, 0.35f, 0.15f, 0.45f, 130, EnemySkill.POISON_OR_PARALYSIS),
        /** 歪んだ戦隊ヒーロー：鮮赤色、記号 'Z'（51〜80階、Issue #243）。他の通常敵も「悪」として裁く（スキルコスト5%）。 */
        DISTORTED_HERO("歪んだ戦隊ヒーロー", "Distorted Sentai Hero", 'Z', 0.45, 0.53, 0.02, 51, 80, 11.0, 0.85f, 0.1f, 0.2f, 85, EnemySkill.INDISCRIMINATE_JUSTICE),
        /** 歪み客：濁青色、記号 'c'（51〜80階、Issue #243）。擬態廃止、最初から歪んだ姿の通常敵。 */
        DISTORTED_CUSTOMER("歪み客", "Distorted Customer", 'c', 0.49, 0.49, 0.02, 51, 80, 14.0, 0.45f, 0.5f, 0.7f, 65),
        /** 歪み万引き犯：暗緑色、記号 'h'（51〜80階、Issue #243）。手が増殖（盗み＋逃走強化、スキルコスト20%）。 */
        DISTORTED_SHOPLIFTER("歪み万引き犯", "Distorted Shoplifter", 'h', 0.47, 0.53, 0.00, 51, 80, 9.0, 0.25f, 0.45f, 0.25f, 65, EnemySkill.STEAL_AND_FLEE_ENHANCED),
        /** 歪み警備員：暗赤色、記号 'E'（51〜80階、Issue #243）。目が増殖（索敵範囲拡大、スキルコスト10%）。 */
        DISTORTED_GUARD("歪み警備員", "Distorted Guard", 'E', 0.47, 0.48, 0.05, 51, 80, 11.0, 0.75f, 0.1f, 0.15f, 85, EnemySkill.SUPER_WIDE_CHASE),
        /** 歪み清掃員：青緑色、記号 'W'（51〜80階、Issue #243）。モップ一体化（滑る床を広げて突進、スキルコスト15%）。 */
        DISTORTED_CLEANER("歪み清掃員", "Distorted Cleaner", 'W', 0.48, 0.50, 0.02, 51, 80, 10.0, 0.35f, 0.75f, 0.85f, 75, EnemySkill.SLIPPERY_SPREAD),
        /** 歪みクレーマー：朱色、記号 'Q'（51〜80階、Issue #243）。口が巨大化（DP減少／混乱の叫び、スキルコスト15%）。 */
        DISTORTED_COMPLAINER("歪みクレーマー", "Distorted Complainer", 'Q', 0.49, 0.50, 0.01, 51, 80, 10.0, 0.95f, 0.25f, 0.15f, 85, EnemySkill.DP_DRAIN_SHOUT),
        /** 歪みドパガキ（赤）：赤色、記号 'k'（51〜80階、Issue #340 / 原案再生成3版v1）。髪逆立ち（紙装甲・高火力・倍速、スキルコスト25%）。 */
        DISTORTED_DOPAKID_RED("歪みドパガキ（赤）", "Distorted Dopakid (Red)", 'k', 0.38, 0.62, 0.00, 51, 80, 6.0, 0.92f, 0.22f, 0.30f, 50, EnemySkill.DOUBLE_SPEED),
        /** 歪みドパガキ（黒）：黒紫色、記号 'K'（51〜80階、Issue #340 / 原案再生成3版v2）。髪逆立ち（紙装甲・高火力・倍速、スキルコスト25%）。 */
        DISTORTED_DOPAKID_BLACK("歪みドパガキ（黒）", "Distorted Dopakid (Black)", 'K', 0.38, 0.62, 0.00, 51, 80, 6.0, 0.24f, 0.22f, 0.30f, 50, EnemySkill.DOUBLE_SPEED),
        /** ツチノコ：緑色、記号 't'（81〜89F出現除外済み・図鑑／セーブ互換のため定義維持、Issue #387）。 */
        TSUCHINOKO("ツチノコ", "Tsuchinoko", 't', 0.47, 0.51, 0.02, 81, 89, 0.0, 0.3f, 0.8f, 0.3f, 40),
        /** 雪男：白っぽい水色、記号 'Y'（81〜89F出現除外済み・図鑑／セーブ互換のため定義維持、Issue #387）。 */
        YETI("雪男", "Yeti", 'Y', 0.48, 0.48, 0.04, 81, 89, 0.0, 0.85f, 0.9f, 0.95f, 150),
        // ---- 上層下 81–83F（9種：UMA・怪異中心、Issue #387） ----
        /** 河童：深緑色、記号 'w'（81–84F）。水辺の滑る床生成（スキルコスト10%）。 */
        KAPPA("河童", "Kappa", 'w', 0.48, 0.48, 0.04, 81, 84, 11.0, 0.25f, 0.72f, 0.42f, 45, EnemySkill.SLIPPERY_TRAIL),
        /** モスマン：暗紫色、記号 'O'（81–88F）。霧の奥からの超広範囲索敵＋倍速2歩（スキルコスト35%）。 */
        MOTHMAN("モスマン", "Mothman", 'O', 0.42, 0.56, 0.02, 81, 88, 6.0, 0.38f, 0.25f, 0.48f, 55, EnemySkill.SUPER_WIDE_CHASE, EnemySkill.DOUBLE_SPEED),
        /** キョンシー：青緑色、記号 'j'（81–84F）。呪符で鈍足付与（スキルコスト10%）。 */
        JIANGSHI("キョンシー", "Jiangshi", 'j', 0.50, 0.46, 0.04, 81, 84, 11.0, 0.30f, 0.52f, 0.58f, 65, EnemySkill.CURSE_SLOW),
        /** ゾンビ：くすんだ緑色、記号 'y'（81–84F）。高HP耐久＋毒付与（スキルコスト10%）。 */
        ZOMBIE("ゾンビ", "Zombie", 'y', 0.56, 0.40, 0.04, 81, 84, 12.0, 0.48f, 0.58f, 0.35f, 70, EnemySkill.POISON_BITE),
        /** バジリスク：苔緑色、記号 'R'（81–84F）。直線上の石化視線（スキルコスト15%）。 */
        BASILISK("バジリスク", "Basilisk", 'R', 0.47, 0.49, 0.04, 81, 84, 10.0, 0.32f, 0.62f, 0.28f, 90, EnemySkill.PETRIFY_GAZE),
        /** コカトリス：橙褐色、記号 'T'（81–84F）。近接での麻痺・毒付与（スキルコスト10%）。 */
        COCKATRICE("コカトリス", "Cockatrice", 'T', 0.45, 0.53, 0.02, 81, 84, 10.0, 0.85f, 0.55f, 0.22f, 35, EnemySkill.POISON_OR_PARALYSIS),
        /** 天狗：鮮赤色、記号 'N'（81–88F）。威圧の叫びでDP減少・混乱（スキルコスト15%）。 */
        TENGU("天狗", "Tengu", 'N', 0.45, 0.52, 0.03, 81, 88, 6.0, 0.88f, 0.22f, 0.22f, 75, EnemySkill.DP_DRAIN_SHOUT),
        /** ビッグフット：濃茶色、記号 'U'（81–88F）。純粋な高耐久・超重量級タンク（180kg・スキルコスト0%）。 */
        BIGFOOT("ビッグフット", "Bigfoot", 'U', 0.54, 0.39, 0.07, 81, 88, 6.0, 0.48f, 0.34f, 0.22f, 180),
        /** チュパカブラ：紅紫色、記号 'P'（81–88F）。速く小さい吸血＋ヒット＆アウェイ（スキルコスト45%）。 */
        CHUPACABRA("チュパカブラ", "Chupacabra", 'P', 0.42, 0.58, 0.00, 81, 88, 5.0, 0.65f, 0.25f, 0.38f, 25, EnemySkill.DOUBLE_SPEED, EnemySkill.LIFE_DRAIN, EnemySkill.HIT_AND_RUN),
        // ---- 上層上 85–88F（4種：天界の住人・高格存在、89Fにも出現、Issue #387） ----
        /** 下級天使：淡金色、記号 'l'（85–89F）。広範囲索敵＋威光の叫び（スキルコスト20%）。 */
        LESSER_ANGEL("下級天使", "Lesser Angel", 'l', 0.47, 0.50, 0.03, 85, 89, 20.0, 0.95f, 0.92f, 0.68f, 60, EnemySkill.WIDE_CHASE, EnemySkill.DP_DRAIN_SHOUT),
        /** バンパイア：深紅色、記号 'I'（85–89F）。格の高い吸血＋魅了・蝙蝠化（スキルコスト25%）。 */
        VAMPIRE("バンパイア", "Vampire", 'I', 0.48, 0.49, 0.03, 85, 89, 18.0, 0.58f, 0.12f, 0.28f, 65, EnemySkill.LIFE_DRAIN, EnemySkill.CHARM_BAT),
        /** ケルベロス：暗緋色、記号 'e'（85–89F）。重量級・高火力の倍速番犬（スキルコスト25%）。 */
        CERBERUS("ケルベロス", "Cerberus", 'e', 0.44, 0.54, 0.02, 85, 89, 18.0, 0.72f, 0.22f, 0.15f, 120, EnemySkill.DOUBLE_SPEED),
        /** 麒麟：黄金色、記号 'q'（85–89F）。高耐久神獣＋直線雷撃（スキルコスト15%）。 */
        KIRIN("麒麟", "Kirin", 'q', 0.50, 0.44, 0.06, 85, 89, 16.0, 0.95f, 0.80f, 0.25f, 140, EnemySkill.LIGHTNING_BOLT),
        /** 天使：金色、記号 'A'（90階以上モブ／84F中ボス）。 */
        ANGEL("天使", "Angel", 'A', 0.46, 0.51, 0.03, 90, 9999, 55.0, 1.0f, 0.9f, 0.5f, 70),
        /** 獅子の神：濃い金色、記号 'L'（90階以上）。 */
        LION_GOD("獅子の神", "Lion God", 'L', 0.46, 0.50, 0.04, 90, 9999, 45.0, 0.9f, 0.7f, 0.2f, 200),
        /** 店長：49Fの大ボス（HP寄り配分）、記号 'B'、紫色。 */
        MANAGER("店長", "Manager", 'B', 0.66, 0.32, 0.02, 49, 49, 0.0, 0.7f, 0.3f, 0.8f, 85),
        /** 巨大着ぐるみ：試作巨大ボス（HP寄り配分）、記号 'B'、橙色。 */
        GIANT_MASCOT("巨大着ぐるみ", "Giant Mascot", 'B', 0.64, 0.33, 0.03, 51, 80, 0.0, 0.9f, 0.5f, 0.1f, 150),
        /** 大天使：89Fの大ボス（HP寄り配分・2×2巨大ボス）、記号 'B'、明るい金色。 */
        ARCHANGEL("大天使", "Archangel", 'B', 0.66, 0.32, 0.02, 89, 89, 0.0, 1.0f, 0.95f, 0.3f, 90),
        /** アルバイト：下層モブ（無名の一般店員）、記号 'B'、水色。 */
        PART_TIME_WORKER("アルバイト", "Part-Timer", 'B', 0.47, 0.53, 0.00, 1, 50, 12.0, 0.6f, 0.8f, 1.0f, 60),
        /** バイト田中：9Fの中ボス専用（ステータス配分は据え置き）、記号 'B'、水色。 */
        PART_TIMER("バイト田中", "Part-Timer Tanaka", 'B', 0.47, 0.53, 0.00, 9, 9, 0.0, 0.6f, 0.8f, 1.0f, 60),
        /** バイトリーダー：19Fの中ボス（HP寄り配分）、記号 'B'、青緑色。 */
        SHIFT_LEADER("バイトリーダー", "Shift Leader", 'B', 0.64, 0.35, 0.01, 19, 19, 0.0, 0.3f, 0.8f, 0.8f, 70),
        /** エリート社員：下層モブ兼29F中ボス、記号 'B'、灰青色。 */
        EMPLOYEE("エリート社員", "Elite Employee", 'B', 0.48, 0.50, 0.02, 3, 50, 8.0, 0.6f, 0.6f, 0.8f, 75),
        /** 副店長：44Fの中ボス（HP寄り配分）、記号 'B'、濃い紫色。 */
        ASSISTANT_MANAGER("副店長", "Assistant Manager", 'B', 0.63, 0.35, 0.02, 44, 44, 0.0, 0.5f, 0.3f, 0.7f, 85),
        /** 狂ったバイト田中：59Fの中ボス（HP寄り配分）、記号 'B'、病的な緑色。 */
        MAD_PART_TIMER("狂ったバイト田中", "Mad Part-Timer Tanaka", 'B', 0.63, 0.35, 0.02, 59, 59, 0.0, 0.5f, 0.9f, 0.3f, 60),
        /** 狂ったバイトリーダー：64Fの中ボス（HP寄り配分）、記号 'B'、暗い赤色。 */
        MAD_SHIFT_LEADER("狂ったバイトリーダー", "Mad Shift Leader", 'B', 0.62, 0.36, 0.02, 64, 64, 0.0, 0.8f, 0.2f, 0.2f, 70),
        /** 狂ったエリート社員：69Fの中ボス（HP寄り配分）、記号 'B'、濁った金色。 */
        MAD_EMPLOYEE("狂ったエリート社員", "Mad Elite Employee", 'B', 0.63, 0.35, 0.02, 69, 69, 0.0, 0.8f, 0.7f, 0.2f, 75),
        /** 狂った副店長：74Fの中ボス（HP寄り配分）、記号 'B'、暗いマゼンタ。 */
        MAD_ASSISTANT_MANAGER("狂った副店長", "Mad Assistant Manager", 'B', 0.62, 0.36, 0.02, 74, 74, 0.0, 0.7f, 0.2f, 0.6f, 85),
        /** 狂った店長：79Fの大ボス（HP寄り配分）、記号 'B'、黒ずんだ金色。 */
        MAD_MANAGER("狂った店長", "Mad Manager", 'B', 0.66, 0.32, 0.02, 79, 79, 0.0, 0.6f, 0.5f, 0.1f, 85);

        /** 日本語名（仕様上の名称）。 */
        public final String japaneseName;
        /** 英語名。 */
        public final String englishName;
        /** 表示記号（デフォルトフォントは ASCII のみのため英字）。 */
        public final char symbol;
        /** 配分ポイント比率：HP（スキルコスト先引き後の残予算に対する割合）。 */
        public final double hpRatio;
        /** 配分ポイント比率：攻撃力（スキルコスト先引き後の残予算に対する割合）。 */
        public final double attackRatio;
        /** 配分ポイント比率：防御力（スキルコスト先引き後の残予算に対する割合、上限 MAX_DEFENSE_RATIO）。 */
        public final double defenseRatio;
        /** 所持スキル一覧（Issue #321：一元定義された EnemySkill への参照）。 */
        private final List<EnemySkill> skills;
        /** スキルコスト割合（所持スキルの costRatio 合計。総予算から先引きする割合）。 */
        public final double skillCostRatio;
        /** 出現する最小階（通常モブとして）。 */
        public final int minFloor;
        /** 出現する最大階（通常モブとして）。 */
        public final int maxFloor;
        /** 通常モブ抽選の重み。0 は通常モブとして出現しない
         * （ボス専用種。警備員は階数で増える特別抽選のため 0）。 */
        public final double spawnWeight;
        public final float r;
        public final float g;
        public final float b;
        /** 体重（kg）。体当たりの飛距離を決める仕組み専用の数値（2026-12-13決定）。 */
        public final int weightKg;

        Kind(String japaneseName, String englishName, char symbol,
             double hpRatio, double attackRatio, double defenseRatio,
             int minFloor, int maxFloor, double spawnWeight,
             float r, float g, float b, int weightKg, EnemySkill... skills) {
            this.japaneseName = japaneseName;
            this.englishName = englishName;
            this.symbol = symbol;
            this.hpRatio = hpRatio;
            this.attackRatio = attackRatio;
            this.defenseRatio = defenseRatio;
            if (skills == null || skills.length == 0) {
                this.skills = Collections.emptyList();
            } else {
                List<EnemySkill> copy = new ArrayList<EnemySkill>(skills.length);
                for (int i = 0; i < skills.length; i++) {
                    if (skills[i] != null) {
                        copy.add(skills[i]);
                    }
                }
                this.skills = Collections.unmodifiableList(copy);
            }
            this.skillCostRatio = EnemySkill.totalCostRatio(skills);
            this.minFloor = minFloor;
            this.maxFloor = maxFloor;
            this.spawnWeight = spawnWeight;
            this.r = r;
            this.g = g;
            this.b = b;
            this.weightKg = weightKg;
        }

        /** この敵種が持つスキル一覧（変更不可）。 */
        public List<EnemySkill> skills() {
            return skills;
        }

        /** この敵種が指定スキルを持つか。 */
        public boolean hasSkill(EnemySkill skill) {
            if (skill == null) {
                return false;
            }
            for (int i = 0; i < skills.size(); i++) {
                if (skills.get(i) == skill) {
                    return true;
                }
            }
            return false;
        }

        /** この敵種の特効カテゴリ（Issue #199）。見た目・名称から判別できる4区分。 */
        public Category category() {
            switch (this) {
                case DOPAKID_MALE:
                case DOPAKID_FEMALE:
                case VOYEUR:
                case GROPER:
                case PICKPOCKET:
                case COMPLAINER:
                case NUISANCE_STREAMER:
                case SHOPLIFTER:
                case DISTORTED_CUSTOMER:
                case DISTORTED_SHOPLIFTER:
                case DISTORTED_COMPLAINER:
                case DISTORTED_DOPAKID_RED:
                case DISTORTED_DOPAKID_BLACK:
                    return Category.CUSTOMER;
                case GUARD_YOUNG:
                case GUARD_OLD:
                case CHARISMATIC_CLERK:
                case DISCOUNT_CLERK:
                case ARCADE_CLERK:
                case SLACKING_CLERK:
                case MEDDLESOME_CLERK:
                case CLEANER:
                case DISTORTED_GUARD:
                case DISTORTED_CLEANER:
                case PART_TIME_WORKER:
                case PART_TIMER:
                case SHIFT_LEADER:
                case EMPLOYEE:
                case ASSISTANT_MANAGER:
                case MANAGER:
                case MAD_PART_TIMER:
                case MAD_SHIFT_LEADER:
                case MAD_EMPLOYEE:
                case MAD_ASSISTANT_MANAGER:
                case MAD_MANAGER:
                    return Category.STAFF;
                case BEAR_MASCOT:
                case RABBIT_MASCOT:
                case MOUSE_MASCOT:
                case SENTAI_HERO:
                case SENTAI_VILLAIN:
                case ESCAPED_DOG:
                case ESCAPED_BIRD:
                case ESCAPED_SNAKE:
                case MOUSE_UMA:
                case REAL_VILLAIN:
                case DISTORTED_HERO:
                case TSUCHINOKO:
                case YETI:
                case KAPPA:
                case MOTHMAN:
                case JIANGSHI:
                case ZOMBIE:
                case BASILISK:
                case COCKATRICE:
                case TENGU:
                case BIGFOOT:
                case CHUPACABRA:
                case GIANT_MASCOT:
                    return Category.ANIMAL_MASCOT;
                case LESSER_ANGEL:
                case VAMPIRE:
                case CERBERUS:
                case KIRIN:
                case ANGEL:
                case LION_GOD:
                case ARCHANGEL:
                    return Category.CELESTIAL;
                default:
                    throw new IllegalStateException("Unmapped Enemy.Kind category: " + this);
            }
        }

        /** ラインアップから除外された種かどうか（図鑑・過去セーブ互換のため定義のみ維持、Issue #387）。 */
        public boolean isExcludedFromSpawn() {
            return this == TSUCHINOKO || this == YETI;
        }

        /** ボス専用種かどうか（通常モブとして出現しない種。警備員と出現除外種は除く）。 */
        public boolean isBossOnly() {
            return spawnWeight <= 0.0
                    && this != GUARD_YOUNG && this != GUARD_OLD
                    && !isExcludedFromSpawn();
        }

        /** 速い敵か（Issue #9 / #243 / #321）。ボスには付けない
         * （個体側の Enemy.isFast がボスを除外する）。 */
        public boolean isFast() {
            return hasSkill(EnemySkill.DOUBLE_SPEED);
        }

        /** 滑る床で滑らない敵か（滑る床生成・滑る床拡散スキル持ち）。 */
        public boolean isSlipperyImmune() {
            return hasSkill(EnemySkill.SLIPPERY_TRAIL)
                    || hasSkill(EnemySkill.SLIPPERY_SPREAD);
        }

        /** 索敵範囲（チェビシェフ距離）。超広範囲索敵10、広範囲索敵8、通常5。 */
        public int chaseRange() {
            if (hasSkill(EnemySkill.SUPER_WIDE_CHASE)) {
                return 10;
            }
            if (hasSkill(EnemySkill.WIDE_CHASE)) {
                return 8;
            }
            return 5;
        }

        /** 攻撃時にアイテムを盗む確率（強化盗み70%、通常盗み50%）。 */
        public double stealChance() {
            if (hasSkill(EnemySkill.STEAL_AND_FLEE_ENHANCED)) {
                return 0.70;
            }
            if (hasSkill(EnemySkill.STEAL_AND_FLEE)) {
                return 0.50;
            }
            return 0.0;
        }

        /** 盗み成功後の逃走歩数／ターン（強化盗み3歩、通常盗み2歩）。 */
        public int fleeSteps() {
            if (hasSkill(EnemySkill.STEAL_AND_FLEE_ENHANCED)) {
                return 3;
            }
            if (hasSkill(EnemySkill.STEAL_AND_FLEE)) {
                return 2;
            }
            return 1;
        }

        /** 階数・ボス格・強モブ指定に対する有効配分予算（スキルコスト先引き後、pt）。 */
        public double allocatableBudgetAt(int floorNumber, BossRank bossRank, boolean strong) {
            double total = Enemy.mobBudget(floorNumber) * Enemy.bossMultiplier(bossRank, strong);
            // ボスには倍速等のモブ用スキルコストを先引きしない
            double effectiveSkillCost = bossRank == BossRank.NONE ? skillCostRatio : 0.0;
            return total * (1.0 - effectiveSkillCost);
        }

        /** 防御上限クランプと兼用種の中ボスHP寄り補正を適用した実効配分比率 {hp, atk, def}。 */
        private double[] effectiveRatios(BossRank bossRank) {
            double hr = hpRatio;
            double ar = attackRatio;
            double dr = defenseRatio;
            if (bossRank != BossRank.NONE && !isBossOnly()) {
                hr = DUAL_ROLE_MID_BOSS_HP_RATIO;
                ar = DUAL_ROLE_MID_BOSS_ATK_RATIO;
                dr = DUAL_ROLE_MID_BOSS_DEF_RATIO;
            }
            if (dr > MAX_DEFENSE_RATIO) {
                double excess = dr - MAX_DEFENSE_RATIO;
                dr = MAX_DEFENSE_RATIO;
                double rem = hr + ar;
                if (rem > 0.0) {
                    hr += excess * (hr / rem);
                    ar += excess * (ar / rem);
                } else {
                    hr += excess;
                }
            }
            return new double[]{hr, ar, dr};
        }

        /** 階数 floorNumber での通常モブ相当の HP（最低1）。 */
        public int hpAt(int floorNumber) {
            return hpAt(floorNumber, BossRank.NONE, false);
        }

        /** 階数・ボス格・強モブに応じた HP（最低1）。 */
        public int hpAt(int floorNumber, BossRank bossRank, boolean strong) {
            double avail = allocatableBudgetAt(floorNumber, bossRank, strong);
            double[] ratios = effectiveRatios(bossRank);
            return Math.max(1, (int) Math.round(avail * ratios[0] / STAT_COST_HP));
        }

        /** 階数 floorNumber での通常モブ相当の攻撃力（最低1）。 */
        public int attackAt(int floorNumber) {
            return attackAt(floorNumber, BossRank.NONE, false);
        }

        /** 階数・ボス格・強モブに応じた攻撃力（最低1）。 */
        public int attackAt(int floorNumber, BossRank bossRank, boolean strong) {
            double avail = allocatableBudgetAt(floorNumber, bossRank, strong);
            double[] ratios = effectiveRatios(bossRank);
            return Math.max(1, (int) Math.round(avail * ratios[1] / STAT_COST_ATTACK));
        }

        /** 階数 floorNumber での通常モブ相当の防御力（最低0）。 */
        public int defenseAt(int floorNumber) {
            return defenseAt(floorNumber, BossRank.NONE, false);
        }

        /** 階数・ボス格・強モブに応じた防御力（最低0）。 */
        public int defenseAt(int floorNumber, BossRank bossRank, boolean strong) {
            double avail = allocatableBudgetAt(floorNumber, bossRank, strong);
            double[] ratios = effectiveRatios(bossRank);
            return Math.max(0, (int) Math.round(avail * ratios[2] / STAT_COST_DEFENSE));
        }

        /** 階数 floorNumber での総予算（pt、スキルコスト先引き前のモブ予算）。 */
        public int budgetAt(int floorNumber) {
            return (int) Math.round(Enemy.mobBudget(floorNumber));
        }

        /** 階数 floorNumber でのスキルコスト（pt）。 */
        public int skillCostAt(int floorNumber) {
            return (int) Math.round(Enemy.mobBudget(floorNumber) * skillCostRatio);
        }

        /** 現在の言語での表示名。 */
        public String label() {
            return Localization.isJapanese() ? japaneseName : englishName;
        }

        /** 巨大ボスか（2026-12-13決定）。試作対象は巨大着ぐるみと
         * 大天使（89F）。うまくいったら他の大型ボスや2マスモブへ展開する。 */
        public boolean isGiant() {
            return this == GIANT_MASCOT || this == ARCHANGEL;
        }

        /** 占有する横マス数（巨大ボスは2、通常は1）。 */
        public int tileWidth() {
            return isGiant() ? 2 : 1;
        }

        /** 占有する縦マス数（巨大ボスは2、通常は1）。 */
        public int tileHeight() {
            return isGiant() ? 2 : 1;
        }
    }

    public final Kind kind;
    /** 占有矩形の北西（最小x・最小y）のマス。巨大ボスはここから
     * tileWidth×tileHeight マスを占める。通常敵はこの1マスだけ。 */
    public int x;
    public int y;
    /** 描画用の補間位置（タイル単位）。移動アニメーションで目標タイルへ滑らかに寄る。 */
    public float rx;
    public float ry;
    /** 描画補間の速度（タイル/秒）。速度を連続的に変えて滑らかに動かす。 */
    public float vx;
    public float vy;
    /** 押し下げ→戻りなど、同一フレーム内で連続移動した際の描画専用経由点（論理座標には影響しない）。 */
    public final List<int[]> renderWaypoints = new ArrayList<int[]>();
    /** 向き（0=南、1=南西、2=西、3=北西、4=北、5=北東、6=東、7=南東）。 */
    public int facing = 0;
    /** 攻撃時の突進アニメーション（0 なら攻撃中でない）。 */
    public float lungeTimer = 0f;
    /** 突進する方向（向き 0〜7）。 */
    public int lungeDir = 0;
    public int hp;
    public final int maxHp;
    public final int attack;
    /** 防御力。敵種ごとの一次関数で決まる（2026-12-13決定）。
     * デバッグ用の任意ステータス指定にも対応するため blank final。 */
    public final int defense;
    /** ボスかどうか。ボスは HP が大幅に高く、攻撃も強い。 */
    public final boolean isBoss;
    /** ボスの格（NONE／MID／MAJOR）。isBoss は bossRank != NONE と同じ。 */
    public final BossRank bossRank;
    /** ボスの強さの揺らぎ倍率（HP・攻撃に同じ倍率。±5%、2026-12-13決定）。
     * マスターシードから派生するフロアシードで決定的に決まるため、
     * 同じ世界線では同じボスが同じ強さで現れる。通常敵は1.0。 */
    public final double bossFluctuation;
    /** 強モブかどうか（通常モブの少し強い個体。+1フロア分の加点。名前や見た目には出さない）。 */
    public final boolean strong;
    /** 盗んだアイテム（盗む敵のみ。倒されると全てその場に落として返す）。 */
    public final List<Item> stolenItems = new ArrayList<Item>();
    /** 盗み成功後の逃走モード中かどうか（Issue #180）。ワープ後に false へ戻る。 */
    public boolean fleeing = false;
    /** 現在の逃走モードに入ってからの経過ターン数（Issue #180）。 */
    public int fleeTurns = 0;
    /** 館内放送による誘導ターゲット保持状態（Issue #559 第2弾）。 */
    public boolean hasBroadcastTarget = false;
    public int broadcastTargetX = -1;
    public int broadcastTargetY = -1;
    public int broadcastTurnsLeft = 0;
    /** 状態異常（バフ・デバフ共通定義。2026-12-13決定）。主人公と共通の仕組み。 */
    public final StatusEffect.Holder status = new StatusEffect.Holder();
    /** 組み合わせ効果「しびれ」が最後に発動したターン（連続発動防止・1ターン空ける、Issue #201）。 */
    public int lastComboStunTurn = -99;
    /** 組み合わせ効果「スリ」がこの敵個体へ発動した累計回数（上限2回、Issue #521）。 */
    public int comboStealCount = 0;
    /** 吸着床にハマっている段階（2026-12-13決定）。0=ハマっていない。
     * 1以上は次に抜けようとする回数で、抜ける確率は
     * Floor.adhesiveEscapeChance(stage)（1回目10%・2回目30%・
     * 3回目50%・4回目必ず。割合は暫定）。移動だけが制限され、
     * 隣接していれば攻撃はできる。 */
    public int stuckStage = 0;

    public Enemy(Kind kind, int x, int y, int floorNumber) {
        this(kind, x, y, floorNumber, BossRank.NONE, false);
    }

    public Enemy(Kind kind, int x, int y, int floorNumber, boolean isBoss) {
        this(kind, x, y, floorNumber, isBoss ? BossRank.MAJOR : BossRank.NONE, false);
    }

    public Enemy(Kind kind, int x, int y, int floorNumber, BossRank bossRank) {
        this(kind, x, y, floorNumber, bossRank, false);
    }

    public Enemy(Kind kind, int x, int y, int floorNumber, BossRank bossRank, boolean strong) {
        this(kind, x, y, floorNumber, bossRank, strong, 1.0);
    }

    /** ボスの揺らぎ倍率を指定して作る（FloorGenerator がフロアシードから決める）。 */
    public Enemy(Kind kind, int x, int y, int floorNumber, BossRank bossRank, boolean strong,
                 double bossFluctuation) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.bossRank = bossRank;
        this.isBoss = bossRank != BossRank.NONE;
        // 強モブは通常モブだけ（ボスには適用しない）。
        this.strong = strong && bossRank == BossRank.NONE;
        this.rx = x;
        this.ry = y;
        // 敵ステータス（Issue #179、予算ポイント配分型）：
        // 総予算 = モブ予算(階数) × ボス係数(強モブ×1.15／中ボス×1.45／大ボス×1.70)
        // スキルコスト（倍速・盗み・特殊行動など）を割合で先引きし、残りを
        // 配分ポイント（HP 1pt / 攻撃 4pt / 防御 5pt・上限8%）で各ステータスへ割り振る。
        this.bossFluctuation = bossRank == BossRank.NONE ? 1.0 : bossFluctuation;
        int baseHp = kind.hpAt(floorNumber, bossRank, this.strong);
        int baseAttack = kind.attackAt(floorNumber, bossRank, this.strong);
        if (bossRank != BossRank.NONE) {
            // ボスの揺らぎ（±5%）は HP・攻撃に同じ倍率を掛ける（個体差）。
            this.maxHp = Math.max(1, (int) Math.round(baseHp * this.bossFluctuation));
            this.attack = Math.max(1, (int) Math.round(baseAttack * this.bossFluctuation));
        } else {
            this.maxHp = baseHp;
            this.attack = baseAttack;
        }
        this.hp = maxHp;
        this.defense = kind.defenseAt(floorNumber, bossRank, this.strong);
    }

    /**
     * デバッグ用：ステータスを任意に指定して敵を作る（フロア補正なし）。
     * 戦闘システムの検討（手順1）で、任意のステータスの敵と戦えるようにする。
     * ボスではなく、強モブでもない。指定ステータスがそのまま使われるため
     * 速さコストの差し引きは行わない（速い敵種なら2歩移動だけが付く）。
     */
    public Enemy(Kind kind, int x, int y, int hp, int attack, int defense) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.bossRank = BossRank.NONE;
        this.isBoss = false;
        this.bossFluctuation = 1.0;
        this.strong = false;
        this.rx = x;
        this.ry = y;
        this.maxHp = Math.max(1, hp);
        this.hp = this.maxHp;
        this.attack = Math.max(0, attack);
        this.defense = Math.max(0, defense);
    }

    /**
     * 現在の言語での表示名を返す。
     * 通常モブの社員は無名の一般店員として「社員」を返し、
     * 固定ボス（bossRank != NONE）のみ固有名称（「エリート社員」）を返す。
     */
    public String label() {
        if (bossRank == BossRank.NONE) {
            if (kind == Kind.EMPLOYEE) {
                return Localization.isJapanese() ? "社員" : "Employee";
            }
        }
        return kind.label();
    }

    public boolean isAlive() {
        return hp > 0;
    }

    /** 速い敵か（1ターン2歩。Issue #9）。ボスには付けない。 */
    public boolean isFast() {
        return kind.isFast() && !isBoss;
    }

    /** 巨大ボスか（複数マスを占めるか）。 */
    public boolean isGiant() {
        return kind.isGiant();
    }

    /** 占有する横マス数。 */
    public int tileWidth() {
        return kind.tileWidth();
    }

    /** 占有する縦マス数。 */
    public int tileHeight() {
        return kind.tileHeight();
    }

    /** そのマスを体で占めているか。 */
    public boolean occupies(int tx, int ty) {
        return tx >= x && tx < x + tileWidth()
                && ty >= y && ty < y + tileHeight();
    }

    /** アンカーを (ax, ay) に置いたとき、そのマスを占めるか
     * （移動先の当たり判定用）。 */
    public boolean occupiesAt(int ax, int ay, int tx, int ty) {
        return tx >= ax && tx < ax + tileWidth()
                && ty >= ay && ty < ay + tileHeight();
    }

    /** 体の中心（描画・距離計算用、タイル単位）。 */
    public float centerX() {
        return x + (tileWidth() - 1) / 2f;
    }

    public float centerY() {
        return y + (tileHeight() - 1) / 2f;
    }

    /** そのマスまでのチェビシェフ距離（体に接していれば1、
     * 体の中なら0）。巨大ボスは一番近い部位マスで測る。 */
    public int distanceTo(int tx, int ty) {
        return distanceToAt(x, y, tx, ty);
    }

    /** アンカーを (ax, ay) に置いたときの、そのマスまでの距離
     * （移動先の評価用）。 */
    public int distanceToAt(int ax, int ay, int tx, int ty) {
        int dx = tx < ax ? ax - tx : Math.max(0, tx - (ax + tileWidth() - 1));
        int dy = ty < ay ? ay - ty : Math.max(0, ty - (ay + tileHeight() - 1));
        return Math.max(dx, dy);
    }

    /** アンカーと向きを指定したとき、武器部位がそのマスに隣接するか
     * （巨大ボスの移動先評価用。向きで部位配置が回転する）。 */
    public boolean weaponAdjacentAt(int ax, int ay, int dir, int tx, int ty) {
        int savedX = x;
        int savedY = y;
        int savedFacing = facing;
        x = ax;
        y = ay;
        facing = dir;
        boolean result = weaponAdjacentTo(tx, ty);
        x = savedX;
        y = savedY;
        facing = savedFacing;
        return result;
    }

    /**
     * そのマスの部位（2026-12-13決定）。巨大ボスの2×2では、
     * 向いている側の2マスが武器部位、後ろ側の2マスのうち
     * 右寄りが弱点部位、左寄りが無敵部位になる。
     * 向きが変われば部位配置も一緒に回転する（回転床でも同じ）。
     * 斜め向きでは前方度（向きベクトルへの射影）の高い順に
     * 武器・武器・弱点・無敵と割り当てる。
     * 体の外のマスと通常敵は NORMAL。
     */
    public Part partAt(int tx, int ty) {
        if (!isGiant() || !occupies(tx, ty)) {
            return Part.NORMAL;
        }
        int fx = FACING_DXY[facing][0];
        int fy = FACING_DXY[facing][1];
        int[] mine = partScore(tx - x, ty - y, fx, fy);
        int rank = 0;
        for (int dy = 0; dy < tileHeight(); dy++) {
            for (int dx = 0; dx < tileWidth(); dx++) {
                int[] other = partScore(dx, dy, fx, fy);
                if (other[0] > mine[0]
                        || (other[0] == mine[0] && other[1] > mine[1])) {
                    rank++;
                }
            }
        }
        if (rank <= 1) {
            return Part.WEAPON;
        }
        return rank == 2 ? Part.WEAK : Part.INVINCIBLE;
    }

    /** 部位の順位付け用スコア {前方度, 右寄り度}（大きいほど前／右）。
     * 中心からのずれを2倍した整数で計算する。右は向きの右手側。 */
    private static int[] partScore(int dx, int dy, int fx, int fy) {
        int ox = dx * 2 - 1;
        int oy = dy * 2 - 1;
        int front = ox * fx + oy * fy;
        int right = ox * (-fy) + oy * fx;
        return new int[]{front, right};
    }

    /** 部位のダメージ倍率（弱点は WEAK_PART_MULTIPLIER、無敵は0）。 */
    public static double partDamageMultiplier(Part part) {
        if (part == Part.WEAK) {
            return WEAK_PART_MULTIPLIER;
        }
        if (part == Part.INVINCIBLE) {
            return 0.0;
        }
        return 1.0;
    }

    /** 武器部位のどれかがそのマスに隣接しているか
     * （巨大ボスが攻撃できる条件。通常敵は体への隣接と同じ）。 */
    public boolean weaponAdjacentTo(int tx, int ty) {
        if (!isGiant()) {
            return distanceTo(tx, ty) == 1;
        }
        for (int dy = 0; dy < tileHeight(); dy++) {
            for (int dx = 0; dx < tileWidth(); dx++) {
                if (partAt(x + dx, y + dy) == Part.WEAPON
                        && Math.max(Math.abs(x + dx - tx),
                                Math.abs(y + dy - ty)) == 1) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 体当たりで飛ぶマス数（2026-12-13決定）。ボスは重くて1マス、
     * 通常敵は体重で2〜3マス（重い個体は1マス）。数値は調整前提。 */
    public int knockbackTiles() {
        if (isBoss) {
            return 1;
        }
        if (kind.weightKg <= 70) {
            return 3;
        }
        if (kind.weightKg <= 110) {
            return 2;
        }
        return 1;
    }

    /** 防御の乗算係数（2026-12-09決定：15/16）。トルネコ1式の調整値。 */
    public static final double DEFENSE_FACTOR = 15.0 / 16.0;

    /**
     * ダメージ計算（2026-12-09決定：乗算＋±1/8乱数、トルネコ・シレン式）。
     * ダメージ = max(1, round(攻撃力 × DEFENSE_FACTOR^防御力 × U))。
     * U は 7/8〜9/8 の一様乱数。平均ダメージは決定的な計算と同じで、ぶれだけが加わる。
     * 主人公の攻撃・敵の攻撃・メダル投げのすべてで使う。
     */
    public static int calcDamage(int attack, int defense) {
        return calcDamage((double) attack, (double) defense);
    }

    /** 小数の攻撃力・防御力でも同じ式で計算する（ドーパミンの
     * 100%超え補正 ±10/20/30% をそのまま効かせるため。2026-12-13）。 */
    public static int calcDamage(double attack, double defense) {
        return calcDamage(attack, defense, null);
    }

    /** シード付き乱数を受け取るダメージ計算（null の場合は Math.random() にフォールバック）。 */
    public static int calcDamage(double attack, double defense, Random rng) {
        double u = rng != null ? rng.nextDouble() : Math.random();
        double base = attack * Math.pow(DEFENSE_FACTOR, defense);
        base = base * (0.875 + 0.25 * u);
        return Math.max(1, (int) Math.round(base));
    }

    /** ダメージを受ける。ダメージは calcDamage（乗算＋±1/8乱数）で決まる。 */
    public int takeDamage(int rawAttack) {
        return takeDamage((double) rawAttack);
    }

    /** 小数の攻撃力でダメージを受ける（ドーパミン補正込みの攻撃力用）。 */
    public int takeDamage(double rawAttack) {
        return takeDamage(rawAttack, 1.0);
    }

    /** 部位倍率込みでダメージを受ける（巨大ボスの弱点／無敵部位用。
     * 無敵部位は倍率0でダメージ0、HPも減らない）。 */
    public int takeDamage(double rawAttack, double partMultiplier) {
        return takeDamage(rawAttack, partMultiplier, null);
    }

    /** シード付き乱数を受け取る部位倍率込みダメージ処理（Issue #53）。 */
    public int takeDamage(double rawAttack, double partMultiplier, Random rng) {
        if (partMultiplier <= 0) {
            return 0;
        }
        int damage = Math.max(1, (int) Math.round(
                calcDamage(rawAttack, defense, rng) * partMultiplier));
        hp -= damage;
        return damage;
    }

    /** 固定ダメージを受ける（防御力無視。爆竹系・割合ダメージ・
     * 特殊武器の追加ダメージ用。2026-12-13決定）。最低1ダメージ。 */
    public int takeFixedDamage(int fixedDamage) {
        return takeFixedDamage(fixedDamage, 1.0);
    }

    /** 部位倍率込みの固定ダメージ（無敵部位は0、弱点部位は倍率分）。 */
    public int takeFixedDamage(int fixedDamage, double partMultiplier) {
        if (partMultiplier <= 0) {
            return 0;
        }
        int damage = Math.max(1,
                (int) Math.round(fixedDamage * partMultiplier));
        hp -= damage;
        return damage;
    }

    /** この敵が指定スキルを持つか（Issue #321）。 */
    public boolean hasSkill(EnemySkill skill) {
        return kind.hasSkill(skill);
    }

    /** アイテムを盗む敵かどうか（盗み＋逃走スキル持ち）。 */
    public boolean isThief() {
        return hasSkill(EnemySkill.STEAL_AND_FLEE)
                || hasSkill(EnemySkill.STEAL_AND_FLEE_ENHANCED);
    }

    /** 盗品を所持しているか（Issue #180）。 */
    public boolean hasStolenItems() {
        return !stolenItems.isEmpty();
    }

    /** 盗品を抱えて逃走モード中の盗み敵か（Issue #180）。 */
    public boolean isFleeingThief() {
        return isThief() && hasStolenItems() && fleeing;
    }

    /** 逃走モードを開始する（Issue #180）。 */
    public void startFleeing() {
        fleeing = true;
        fleeTurns = 0;
    }

    /** 逃走モードを終了して通常行動へ戻す（Issue #180）。 */
    public void stopFleeing() {
        fleeing = false;
        fleeTurns = 0;
    }

    /** 館内放送による誘導先座標と残りターン数を設定する（Issue #559 第2弾）。 */
    public void setBroadcastTarget(int tx, int ty, int turns) {
        if (turns <= 0) {
            clearBroadcastTarget();
            return;
        }
        hasBroadcastTarget = true;
        broadcastTargetX = tx;
        broadcastTargetY = ty;
        broadcastTurnsLeft = turns;
    }

    /** 館内放送の誘導状態を解除して通常AIへ戻す（Issue #559 第2弾）。 */
    public void clearBroadcastTarget() {
        hasBroadcastTarget = false;
        broadcastTargetX = -1;
        broadcastTargetY = -1;
        broadcastTurnsLeft = 0;
    }

    /** 館内放送の誘導残りターンを1減らし、期限切れなら解除する（Issue #559 第2弾）。 */
    public void tickBroadcastTurn() {
        if (!hasBroadcastTarget) {
            return;
        }
        broadcastTurnsLeft--;
        if (broadcastTurnsLeft <= 0) {
            clearBroadcastTarget();
        }
    }

    /**
     * 通常モブを生成する。STRONG_CHANCE の確率で強モブになる。
     * ボスはここでは作らない（ボスフロアで別途生成する）。
     */
    public static Enemy spawnMob(Kind kind, int x, int y, int floorNumber, Random random) {
        return spawnMob(kind, x, y, floorNumber, random, 1.0);
    }

    /**
     * 通常モブを生成する。フロアイベント（セール等）による強モブ率倍率を指定できる（Issue #152）。
     */
    public static Enemy spawnMob(Kind kind, int x, int y, int floorNumber, Random random,
                                 double strongChanceMultiplier) {
        double chance = Math.min(1.0, STRONG_CHANCE * strongChanceMultiplier);
        boolean strong = random.nextDouble() < chance;
        return new Enemy(kind, x, y, floorNumber, BossRank.NONE, strong);
    }

    /** 階数に応じた階層テーマ名（HUD 表示用）。現在の言語で返す。 */
    public static String themeName(int floorNumber) {
        if (Localization.isJapanese()) {
            if (floorNumber <= 50) {
                return "下層モール";
            }
            if (floorNumber <= 80) {
                return "着ぐるみ・動物";
            }
            if (floorNumber <= 89) {
                return "UMA";
            }
            return "天界";
        }
        if (floorNumber <= 50) {
            return "LOWER MALL";
        }
        if (floorNumber <= 80) {
            return "MASCOT & ANIMALS";
        }
        if (floorNumber <= 89) {
            return "UMA";
        }
        return "CELESTIAL";
    }

    /**
     * 階数に応じた出現種別を決める（2026-12-13決定）。
     * 敵種ごとの出現フロア範囲（minFloor〜maxFloor）内の種から
     * spawnWeight で重み付き抽選する。
     * 警備員だけは特別扱い：下層（2〜50F）で階が上がるほど出やすくなり
     * （5%＋2%／階、上限30%）、若・老は半分ずつ。1Fには出ない
     * （Q24(a)：開始直後の瀕死をなくすため）。
     * 1〜2Fは範囲の都合でドパガキ客とアルバイトだけになる。
     */
    public static Kind pickKind(int floorNumber, Random random) {
        if (floorNumber >= 2 && floorNumber <= 50) {
            double guardChance = Math.min(0.30, 0.05 + (floorNumber - 1) * 0.02);
            if (random.nextDouble() < guardChance) {
                return random.nextBoolean() ? Kind.GUARD_YOUNG : Kind.GUARD_OLD;
            }
        }
        double total = 0;
        for (Kind kind : Kind.values()) {
            if (kind.spawnWeight > 0
                    && floorNumber >= kind.minFloor && floorNumber <= kind.maxFloor) {
                total += kind.spawnWeight;
            }
        }
        if (total <= 0) {
            return Kind.DOPAKID_MALE;
        }
        double roll = random.nextDouble() * total;
        for (Kind kind : Kind.values()) {
            if (kind.spawnWeight > 0
                    && floorNumber >= kind.minFloor && floorNumber <= kind.maxFloor) {
                roll -= kind.spawnWeight;
                if (roll < 0) {
                    return kind;
                }
            }
        }
        return Kind.DOPAKID_MALE;
    }

    /** ボスが出る階かどうか。 */
    public static boolean isBossFloor(int floorNumber) {
        switch (floorNumber) {
            case 9:
            case 19:
            case 29:
            case 44:
            case 49:
            case 59:
            case 64:
            case 69:
            case 74:
            case 79:
            case 84:
            case 89:
                return true;
            default:
                return false;
        }
    }

    /** ボスフロアのボスの格（中ボス／大ボス）。ボスフロア以外では NONE。 */
    public static BossRank bossRank(int floorNumber) {
        switch (floorNumber) {
            case 49:
            case 79:
            case 89:
                return BossRank.MAJOR;
            case 9:
            case 19:
            case 29:
            case 44:
            case 59:
            case 64:
            case 69:
            case 74:
            case 84:
                return BossRank.MID;
            default:
                return BossRank.NONE;
        }
    }

    /** ボスフロアのボスの種類を決める。ボスフロア以外では null。 */
    public static Kind bossKind(int floorNumber) {
        switch (floorNumber) {
            case 9:
                return Kind.PART_TIMER;
            case 19:
                return Kind.SHIFT_LEADER;
            case 29:
                return Kind.EMPLOYEE;
            case 44:
                return Kind.ASSISTANT_MANAGER;
            case 49:
                return Kind.MANAGER;
            case 59:
                return Kind.MAD_PART_TIMER;
            case 64:
                return Kind.MAD_SHIFT_LEADER;
            case 69:
                return Kind.MAD_EMPLOYEE;
            case 74:
                return Kind.MAD_ASSISTANT_MANAGER;
            case 79:
                return Kind.MAD_MANAGER;
            case 84:
                return Kind.ANGEL;
            case 89:
                return Kind.ARCHANGEL;
            default:
                return null;
        }
    }
}
