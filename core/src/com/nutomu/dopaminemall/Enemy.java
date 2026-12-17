package com.nutomu.dopaminemall;

import java.util.ArrayList;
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
 * 下層：アルバイト 田中／バイトリーダー／幹部候補社員／副店長（中ボス）、店長（大ボス）。
 * 中層：下層ボスの狂った版（天界の混入による変容）。
 * 上層：天使（中ボス）、大天使（大ボス）。
 * ステータスは敵種ごとの一次関数で決まる（2026-12-13決定）：
 * HP・攻撃力・防御力それぞれ切片と傾きを持ち、
 * ステータス(階数) = 切片 + 傾き × 階数（切り捨て）。
 * 階数部分のずらし：強モブは階数+1、中ボスは階数+3、大ボスは階数+5。
 * ボス倍率は階数で逓減する（2026-12-14シミュレーション調整。
 * 敵種の一次関数自体が階数で伸びるため、均一倍率だと終盤が突出する）。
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
 * 速い敵（2026-12-13決定、Issue #9）：逃げ出した犬・逃げ出したサルは
 * 1ターンに2歩動ける代わりに紙装甲になる。速さコストは予算
 * （HP＋4×攻撃＋4×防御）の25%（下限8pt）で、HPに6割・攻撃に4割を
 * 寄せて差し引くため、全階で同種の通常敵より明確に脆い。
 * 攻撃は1ターン1回までで、ターン開始時に隣接していたときだけ攻撃し、
 * 移動して隣接してもそのターンは攻撃しない（MallScreen.fastEnemyTurn）。
 * ボスには付けない。
 */
public class Enemy {
    /** 強モブとして出現する確率（通常モブのみ。2026-12-07決定）。 */
    public static final double STRONG_CHANCE = 0.05;
    /** 速さコストの下限（pt。2026-12-13決定、Issue #9）。 */
    public static final int SPEED_COST_MIN = 8;
    /** 速さコストの予算比（2026-12-13決定、Issue #9）。
     * 固定値だと高層で相対的に安くなり「速くて強い敵」になるため、
     * 全階で紙装甲の役割を保てる割合方式にした。 */
    public static final double SPEED_COST_FRACTION = 0.25;
    /** 速さコストのうち HP から引く割合（残りは攻撃から引く）。
     * 防御は元々小さいので引かない。数値は調整前提。 */
    public static final double SPEED_COST_HP_SHARE = 0.6;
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
        /** ドパガキ男性客：HP8／攻撃3、青色、記号 'M'。
         * 2026-12-06決定で CUSTOMER を男女に分割したうちの男性側。
         * 基礎値は分割前の CUSTOMER と同じ。 */
        DOPAKID_MALE("ドパガキ男性客", "Dopakid Male Customer", 'M', 6.0, 2.0, 2.5, 0.5, 0.0, 0.0, 1, 50, 12.5, 0.3f, 0.6f, 1.0f, 55),
        /** ドパガキ女性客：HP8／攻撃3、ピンク色、記号 'F'。
         * 2026-12-06決定で CUSTOMER を男女に分割したうちの女性側。
         * 基礎値・色は分割前の CUSTOMER と同じ。 */
        DOPAKID_FEMALE("ドパガキ女性客", "Dopakid Female Customer", 'F', 6.0, 2.0, 2.5, 0.5, 0.0, 0.0, 1, 50, 12.5, 1.0f, 0.55f, 0.75f, 50),
        /** 若警備員：HP26／攻撃8、赤色、記号 'G'。
         * 2026-12-12決定で GUARD を若・老に分割したうちの若い側。
         * 老警備員より少し強い。 */
        GUARD_YOUNG("若警備員", "Young Guard", 'G', 24.0, 2.0, 7.5, 0.5, 0.0, 0.02, 2, 50, 0.0, 0.9f, 0.15f, 0.15f, 80),
        /** 老警備員：HP22／攻撃7、赤色、記号 'g'。
         * 2026-12-12決定で GUARD を若・老に分割したうちの年配側。 */
        GUARD_OLD("老警備員", "Old Guard", 'g', 20.0, 2.0, 6.5, 0.5, 1.0, 0.01, 2, 50, 0.0, 0.75f, 0.2f, 0.2f, 65),
        /** 盗撮犯：HP8／攻撃3、暗い紫色、記号 'v'。プチパニックに乗じて盗撮する客。 */
        VOYEUR("盗撮犯", "Voyeur", 'v', 6.0, 2.0, 2.5, 0.5, 0.0, 0.0, 3, 50, 5.0, 0.5f, 0.3f, 0.7f, 60),
        /** 痴漢：HP10／攻撃3、茶色、記号 'g'。プチパニックの混雑に乗じて痴漢する客。 */
        GROPER("痴漢", "Groper", 'g', 8.0, 2.0, 2.5, 0.5, 0.0, 0.0, 3, 50, 5.0, 0.6f, 0.4f, 0.2f, 75),
        /** スリ：HP8／攻撃4、暗い灰色、記号 'p'。主人公のアイテムをすり取る。 */
        PICKPOCKET("スリ", "Pickpocket", 'p', 6.0, 2.0, 3.5, 0.5, 0.0, 0.0, 3, 50, 5.0, 0.4f, 0.4f, 0.45f, 55),
        /** クレーマー：HP12／攻撃4、赤橙色、記号 'C'。主人公を店員と間違えて文句を言う客。 */
        COMPLAINER("クレーマー", "Complainer", 'C', 10.0, 2.0, 3.5, 0.5, 0.0, 0.01, 3, 50, 7.0, 1.0f, 0.3f, 0.2f, 85),
        /** 迷惑系配信者：HP10／攻撃3、明るい水色、記号 'n'。配信しながら騒ぐ客。 */
        NUISANCE_STREAMER("迷惑系配信者", "Nuisance Streamer", 'n', 8.0, 2.0, 2.5, 0.5, 0.0, 0.0, 3, 50, 5.0, 0.2f, 0.8f, 0.9f, 60),
        /** 万引き犯：HP12／攻撃4、くすんだ緑色、記号 'S'。主人公のアイテムを盗む。 */
        SHOPLIFTER("万引き犯", "Shoplifter", 'S', 10.0, 2.0, 3.5, 0.5, 0.0, 0.0, 3, 50, 2.0, 0.4f, 0.6f, 0.3f, 65),
        /** カリスマ店員：HP18／攻撃6、金色、記号 'K'。ブランドショップの有名店員。店員の中で強め。 */
        CHARISMATIC_CLERK("カリスマ店員", "Charismatic Clerk", 'K', 16.0, 2.0, 5.5, 0.5, 1.0, 0.01, 3, 50, 4.0, 1.0f, 0.8f, 0.2f, 60),
        /** 割引シールを貼る店員：HP12／攻撃4、緑色、記号 'D'。アイテムに割引シールを貼る店員。 */
        DISCOUNT_CLERK("割引シールを貼る店員", "Discount Clerk", 'D', 10.0, 2.0, 3.5, 0.5, 0.0, 0.0, 3, 50, 4.0, 0.3f, 0.8f, 0.3f, 55),
        /** ゲームセンター店員：HP14／攻撃5、紫色、記号 'a'。メダルを投げてくる店員。 */
        ARCADE_CLERK("ゲームセンター店員", "Arcade Clerk", 'a', 12.0, 2.0, 4.5, 0.5, 0.0, 0.0, 3, 50, 5.0, 0.6f, 0.4f, 0.9f, 60),
        /** サボる店員：HP10／攻撃3、灰色、記号 'z'。やる気がなくあまり動かない店員。 */
        SLACKING_CLERK("サボる店員", "Slacking Clerk", 'z', 8.0, 2.0, 2.5, 0.5, 0.0, 0.0, 3, 50, 4.0, 0.6f, 0.6f, 0.6f, 70),
        /** おせっかい店員：HP12／攻撃5、ピンク色、記号 'o'。服のアドバイスをしながら付きまとう店員。 */
        MEDDLESOME_CLERK("おせっかい店員", "Meddlesome Clerk", 'o', 10.0, 2.0, 4.5, 0.5, 0.0, 0.0, 3, 50, 4.0, 1.0f, 0.6f, 0.7f, 55),
        /** 清掃員：HP10／攻撃3、明るい水色、記号 'J'。
         * 2026-12-06決定の範囲効果（モップ掛けで通った跡の床が滑る床になる）を
         * 2026-12-08に実装。基礎値は弱い店員モブ相当の仮値（HP10／攻撃3）。 */
        CLEANER("清掃員", "Cleaner", 'J', 8.0, 2.0, 2.5, 0.5, 0.0, 0.0, 3, 50, 5.0, 0.55f, 0.85f, 0.95f, 60),
        /** クマの着ぐるみ：HP22／攻撃7、茶色、記号 'b'（5〜9階）。 */
        BEAR_MASCOT("クマの着ぐるみ", "Bear Mascot", 'b', 20.0, 2.0, 6.5, 0.5, 1.0, 0.02, 51, 80, 30.0, 0.6f, 0.4f, 0.2f, 120),
        /** ウサギの着ぐるみ：HP16／攻撃6、白っぽいピンク、記号 'r'（5〜9階）。 */
        RABBIT_MASCOT("ウサギの着ぐるみ", "Rabbit Mascot", 'r', 14.0, 2.0, 5.5, 0.5, 0.0, 0.02, 51, 80, 25.0, 0.95f, 0.85f, 0.9f, 40),
        /** 逃げ出した犬：黄土色、記号 'd'（51〜80階）。速い敵
         * （1ターン2歩、速さコスト分だけ紙装甲。Issue #9）。 */
        ESCAPED_DOG("逃げ出した犬", "Escaped Dog", 'd', 16.1, 1.9, 7.48, 0.52, 0.0, 0.0, 51, 80, 25.0, 0.8f, 0.65f, 0.35f, 25),
        /** 逃げ出したサル：赤茶色、記号 'm'（51〜80階）。速い敵
         * （1ターン2歩、速さコスト分だけ紙装甲。Issue #9）。 */
        ESCAPED_MONKEY("逃げ出したサル", "Escaped Monkey", 'm', 12.1, 1.9, 6.48, 0.52, 0.0, 0.01, 51, 80, 20.0, 0.75f, 0.55f, 0.3f, 30),
        /** ツチノコ：HP30／攻撃11、緑色、記号 't'（10〜14階）。 */
        TSUCHINOKO("ツチノコ", "Tsuchinoko", 't', 28.1, 1.9, 10.5, 0.5, 1.0, 0.01, 81, 89, 55.0, 0.3f, 0.8f, 0.3f, 40),
        /** 雪男：HP38／攻撃13、白っぽい水色、記号 'Y'（10〜14階）。 */
        YETI("雪男", "Yeti", 'Y', 36.1, 1.9, 12.5, 0.5, 2.0, 0.01, 81, 89, 45.0, 0.85f, 0.9f, 0.95f, 150),
        /** 天使：HP48／攻撃16、金色、記号 'A'（15階以上）。 */
        ANGEL("天使", "Angel", 'A', 46.1, 1.9, 15.5, 0.5, 2.0, 0.01, 90, 9999, 55.0, 1.0f, 0.9f, 0.5f, 70),
        /** 獅子の神：HP60／攻撃20、濃い金色、記号 'L'（15階以上）。 */
        LION_GOD("獅子の神", "Lion God", 'L', 58.1, 1.9, 19.5, 0.5, 3.0, 0.01, 90, 9999, 45.0, 0.9f, 0.7f, 0.2f, 200),
        /** 店長：5Fのボス。基準は店員相当、記号 'B'、紫色。 */
        MANAGER("店長", "Manager", 'B', 12.0, 2.0, 4.5, 0.5, 1.0, 0.02, 49, 49, 0.0, 0.7f, 0.3f, 0.8f, 85),
        /** 巨大着ぐるみ：10Fのボス。基準はクマの着ぐるみ相当、記号 'B'、橙色。 */
        GIANT_MASCOT("巨大着ぐるみ", "Giant Mascot", 'B', 20.0, 2.0, 6.5, 0.5, 1.0, 0.02, 51, 80, 0.0, 0.9f, 0.5f, 0.1f, 150),
        /** 大天使：15F以上のボス。基準は天使相当、記号 'B'、明るい金色。 */
        ARCHANGEL("大天使", "Archangel", 'B', 46.0, 2.0, 15.5, 0.5, 2.0, 0.01, 89, 89, 0.0, 1.0f, 0.95f, 0.3f, 90),
        /** アルバイト 田中：下層の中ボス（9F）。長く勤めるベテランで社員よりホールを知る、記号 'B'、水色。 */
        PART_TIMER("アルバイト 田中", "Part-Timer Tanaka", 'B', 14.0, 2.0, 5.5, 0.5, 0.0, 0.0, 1, 50, 12.0, 0.6f, 0.8f, 1.0f, 60),
        /** バイトリーダー：下層の中ボス（19F）。店員と警備員の間、記号 'B'、青緑色。 */
        SHIFT_LEADER("バイトリーダー", "Shift Leader", 'B', 14.0, 2.0, 5.5, 0.5, 0.0, 0.02, 19, 19, 0.0, 0.3f, 0.8f, 0.8f, 70),
        /** 幹部候補社員：下層の中ボス（29F）。店の評判と自分の出世を気にする、記号 'B'、灰青色。 */
        EMPLOYEE("幹部候補社員", "Executive Candidate", 'B', 16.0, 2.0, 5.5, 0.5, 0.0, 0.01, 3, 50, 8.0, 0.6f, 0.6f, 0.8f, 75),
        /** 副店長：下層の中ボス（44F）。店長の右腕、記号 'B'、濃い紫色。 */
        ASSISTANT_MANAGER("副店長", "Assistant Manager", 'B', 18.0, 2.0, 6.5, 0.5, 1.0, 0.02, 44, 44, 0.0, 0.5f, 0.3f, 0.7f, 85),
        /** 狂ったアルバイト 田中：中層の中ボス（59F）。清掃に取り憑かれた、記号 'B'、病的な緑色。 */
        MAD_PART_TIMER("狂ったアルバイト 田中", "Mad Part-Timer Tanaka", 'B', 12.0, 2.0, 5.5, 0.5, 0.0, 0.02, 59, 59, 0.0, 0.5f, 0.9f, 0.3f, 60),
        /** 狂ったバイトリーダー：中層の中ボス（64F）。独裁的なシフトリーダー、記号 'B'、暗い赤色。 */
        MAD_SHIFT_LEADER("狂ったバイトリーダー", "Mad Shift Leader", 'B', 18.0, 2.0, 7.5, 0.5, 1.0, 0.02, 64, 64, 0.0, 0.8f, 0.2f, 0.2f, 70),
        /** 狂った幹部候補社員：中層の中ボス（69F）。売上ノルマに取り憑かれた、記号 'B'、濁った金色。 */
        MAD_EMPLOYEE("狂った幹部候補社員", "Mad Executive Candidate", 'B', 20.0, 2.0, 7.5, 0.5, 1.0, 0.02, 69, 69, 0.0, 0.8f, 0.7f, 0.2f, 75),
        /** 狂った副店長：中層の中ボス（74F）。店の金は自分のものと思い込むいかれた守銭奴、記号 'B'、暗いマゼンタ。 */
        MAD_ASSISTANT_MANAGER("狂った副店長", "Mad Assistant Manager", 'B', 24.0, 2.0, 8.5, 0.5, 1.0, 0.02, 74, 74, 0.0, 0.7f, 0.2f, 0.6f, 85),
        /** 狂った店長：中層の大ボス（79F）。完全に変容した店長、記号 'B'、黒ずんだ金色。 */
        MAD_MANAGER("狂った店長", "Mad Manager", 'B', 28.0, 2.0, 9.5, 0.5, 2.0, 0.01, 79, 79, 0.0, 0.6f, 0.5f, 0.1f, 85);

        /** 日本語名（仕様上の名称）。 */
        public final String japaneseName;
        /** 英語名。 */
        public final String englishName;
        /** 表示記号（デフォルトフォントは ASCII のみのため英字）。 */
        public final char symbol;
        /** HP の切片。HP(階数) = floor(hpIntercept + hpSlope × 階数)。 */
        public final double hpIntercept;
        /** HP の傾き（1階あたりの増加量）。 */
        public final double hpSlope;
        /** 攻撃力の切片。攻撃力(階数) = floor(atkIntercept + atkSlope × 階数)。 */
        public final double atkIntercept;
        /** 攻撃力の傾き。 */
        public final double atkSlope;
        /** 防御力の切片。防御力(階数) = floor(defIntercept + defSlope × 階数)。 */
        public final double defIntercept;
        /** 防御力の傾き。 */
        public final double defSlope;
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
             double hpIntercept, double hpSlope,
             double atkIntercept, double atkSlope,
             double defIntercept, double defSlope,
             int minFloor, int maxFloor, double spawnWeight,
             float r, float g, float b, int weightKg) {
            this.japaneseName = japaneseName;
            this.englishName = englishName;
            this.symbol = symbol;
            this.hpIntercept = hpIntercept;
            this.hpSlope = hpSlope;
            this.atkIntercept = atkIntercept;
            this.atkSlope = atkSlope;
            this.defIntercept = defIntercept;
            this.defSlope = defSlope;
            this.minFloor = minFloor;
            this.maxFloor = maxFloor;
            this.spawnWeight = spawnWeight;
            this.r = r;
            this.g = g;
            this.b = b;
            this.weightKg = weightKg;
        }

        /** 階数 d での HP（一次関数、切り捨て、最低1）。 */
        public int hpAt(int d) {
            return Math.max(1, (int) Math.floor(hpIntercept + hpSlope * d));
        }

        /** 階数 d での攻撃力（一次関数、切り捨て、最低0）。 */
        public int attackAt(int d) {
            return Math.max(0, (int) Math.floor(atkIntercept + atkSlope * d));
        }

        /** 階数 d での防御力（一次関数、切り捨て、最低0）。 */
        public int defenseAt(int d) {
            return Math.max(0, (int) Math.floor(defIntercept + defSlope * d));
        }

        /** 速い敵か（2026-12-13決定、Issue #9）。逃げ出した動物だけ。
         * 着ぐるみは中身が人なので速くない。ボスには付けない
         * （個体側の Enemy.isFast がボスを除外する）。 */
        public boolean isFast() {
            return this == ESCAPED_DOG || this == ESCAPED_MONKEY;
        }

        /** 階数 d での予算換算（HP1pt=1、攻撃4pt=1、防御4pt=1）。
         * 速さコストの計算専用で、ステータス自体は一次関数のまま。 */
        public int budgetAt(int d) {
            return hpAt(d) + 4 * attackAt(d) + 4 * defenseAt(d);
        }

        /** 階数 d での速さコスト（pt）。max(8, 予算の25%)。
         * 速くない敵種は0。 */
        public int speedCostAt(int d) {
            if (!isFast()) {
                return 0;
            }
            return Math.max(SPEED_COST_MIN,
                    (int) Math.round(budgetAt(d) * SPEED_COST_FRACTION));
        }

        /** 速さコストを差し引いた後の HP（階数 d）。コストの6割を
         * HP から引く（1pt=1HP）。最低1。 */
        public int fastHpAt(int d) {
            int hpCut = (int) Math.round(
                    speedCostAt(d) * SPEED_COST_HP_SHARE);
            return Math.max(1, hpAt(d) - hpCut);
        }

        /** 速さコストを差し引いた後の攻撃力（階数 d）。コストの4割を
         * 攻撃から引く（4pt=1攻撃）。最低1。 */
        public int fastAttackAt(int d) {
            int atkCut = (int) Math.round(
                    speedCostAt(d) * (1.0 - SPEED_COST_HP_SHARE) / 4.0);
            return Math.max(1, attackAt(d) - atkCut);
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
    /** 状態異常（バフ・デバフ共通定義。2026-12-13決定）。主人公と共通の仕組み。 */
    public final StatusEffect.Holder status = new StatusEffect.Holder();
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
        // 敵ステータス（2026-12-13決定）：敵種ごとの一次関数
        // ステータス(階数) = 切片 + 傾き × 階数（切り捨て）。
        // 階数部分のずらし：強モブは階数+1、中ボスは階数+3、大ボスは階数+5。
        // ボス倍率（2026-12-14シミュレーション調整）：階数で逓減する。
        // 中ボス HP×(2.6-0.013×階数)・攻撃×(1.15-0.0015×階数)、
        // 大ボス HP×(2.6-0.014×階数)・攻撃×(1.12-0.0012×階数)。
        // 敵種の一次関数自体が階数で伸びるため、均一倍率（旧 中HP×3・
        // 攻撃×1.3／大HP×5・攻撃×1.5）だと終盤ボスが突出して
        // シナリオを使っても勝てなかった。防御力にはボス倍率を掛けない。
        int d = floorNumber;
        if (bossRank == BossRank.MID) {
            d = floorNumber + 3;
        } else if (bossRank == BossRank.MAJOR) {
            d = floorNumber + 5;
        } else if (this.strong) {
            d = floorNumber + 1;
        }
        int scaledHp = kind.hpAt(d);
        int scaledAttack = kind.attackAt(d);
        // ボスの揺らぎ（±5%）は HP・攻撃に同じ倍率を掛ける（個体差）。
        // 範囲はシミュレーション調整前提の出発点（2026-12-13決定）。
        this.bossFluctuation = bossRank == BossRank.NONE ? 1.0 : bossFluctuation;
        if (bossRank == BossRank.MID) {
            double hpMult = Math.max(1.0, 2.6 - 0.013 * floorNumber);
            double atkMult = Math.max(1.0, 1.15 - 0.0015 * floorNumber);
            this.maxHp = Math.max(1, (int) Math.round(scaledHp * hpMult * this.bossFluctuation));
            this.attack = Math.max(1, (int) Math.round(scaledAttack * atkMult * this.bossFluctuation));
        } else if (bossRank == BossRank.MAJOR) {
            double hpMult = Math.max(1.0, 2.6 - 0.014 * floorNumber);
            double atkMult = Math.max(1.0, 1.12 - 0.0012 * floorNumber);
            this.maxHp = Math.max(1, (int) Math.round(scaledHp * hpMult * this.bossFluctuation));
            this.attack = Math.max(1, (int) Math.round(scaledAttack * atkMult * this.bossFluctuation));
        } else if (kind.isFast()) {
            // 速い敵（Issue #9）：速さコスト max(8, 予算25%) を
            // HP・攻撃から差し引いた紙装甲ステータスにする。
            // 強モブの階数+1 も含めた d で計算するので、
            // 強モブでも通常の同種より脆いままになる。
            this.maxHp = kind.fastHpAt(d);
            this.attack = kind.fastAttackAt(d);
        } else {
            this.maxHp = scaledHp;
            this.attack = scaledAttack;
        }
        this.hp = maxHp;
        this.defense = kind.defenseAt(d);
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
     * 通常モブのアルバイト／社員は無名の一般店員として「アルバイト」／「社員」を返し、
     * 固定ボス（bossRank != NONE）のみ固有名称（「アルバイト 田中」／「幹部候補社員」）を返す。
     */
    public String label() {
        if (bossRank == BossRank.NONE) {
            if (kind == Kind.PART_TIMER) {
                return Localization.isJapanese() ? "アルバイト" : "Part-Timer";
            }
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

    /** アイテムを盗む敵かどうか（万引き犯・スリ）。 */
    public boolean isThief() {
        return kind == Kind.SHOPLIFTER || kind == Kind.PICKPOCKET;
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
