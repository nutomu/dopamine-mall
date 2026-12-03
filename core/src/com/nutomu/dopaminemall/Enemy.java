package com.nutomu.dopaminemall;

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
 * 下層：アルバイト／バイトリーダー／社員／副店長（中ボス）、店長（大ボス）。
 * 中層：下層ボスの狂った版（天界の混入による変容）。
 * 上層：天使（中ボス）、大天使（大ボス）。
 * ステータスはフロア難易度（Q21決定）で決まる。
 * 中ボスは D+3 で計算して HP×3・攻撃×1.3、大ボスは D+5 で計算して HP×5・攻撃×1.5。
 */
public class Enemy {
    /** ボスの格。中ボスは大ボスの5階下に出る。 */
    public enum BossRank {
        /** 通常の敵（ボスではない）。 */
        NONE,
        /** 中ボス。 */
        MID,
        /** 大ボス。 */
        MAJOR
    }

    /** 敵の種類。 */
    public enum Kind {
        /** 客：HP8／攻撃3、ピンク色、記号 'c'。 */
        CUSTOMER("客", "Customer", 'c', 8, 3, 1.0f, 0.55f, 0.75f),
        /** 店員：HP14／攻撃5、オレンジ色、記号 's'。 */
        CLERK("店員", "Clerk", 's', 14, 5, 1.0f, 0.55f, 0.2f),
        /** 警備員：HP24／攻撃8、赤色、記号 'G'。 */
        GUARD("警備員", "Guard", 'G', 24, 8, 0.9f, 0.15f, 0.15f),
        /** クマの着ぐるみ：HP22／攻撃7、茶色、記号 'b'（5〜9階）。 */
        BEAR_MASCOT("クマの着ぐるみ", "Bear Mascot", 'b', 22, 7, 0.6f, 0.4f, 0.2f),
        /** ウサギの着ぐるみ：HP16／攻撃6、白っぽいピンク、記号 'r'（5〜9階）。 */
        RABBIT_MASCOT("ウサギの着ぐるみ", "Rabbit Mascot", 'r', 16, 6, 0.95f, 0.85f, 0.9f),
        /** 逃げ出した犬：HP18／攻撃8、黄土色、記号 'd'（5〜9階）。 */
        ESCAPED_DOG("逃げ出した犬", "Escaped Dog", 'd', 18, 8, 0.8f, 0.65f, 0.35f),
        /** 逃げ出したサル：HP14／攻撃7、赤茶色、記号 'm'（5〜9階）。 */
        ESCAPED_MONKEY("逃げ出したサル", "Escaped Monkey", 'm', 14, 7, 0.75f, 0.55f, 0.3f),
        /** ツチノコ：HP30／攻撃11、緑色、記号 't'（10〜14階）。 */
        TSUCHINOKO("ツチノコ", "Tsuchinoko", 't', 30, 11, 0.3f, 0.8f, 0.3f),
        /** 雪男：HP38／攻撃13、白っぽい水色、記号 'Y'（10〜14階）。 */
        YETI("雪男", "Yeti", 'Y', 38, 13, 0.85f, 0.9f, 0.95f),
        /** 天使：HP48／攻撃16、金色、記号 'A'（15階以上）。 */
        ANGEL("天使", "Angel", 'A', 48, 16, 1.0f, 0.9f, 0.5f),
        /** 獅子の神：HP60／攻撃20、濃い金色、記号 'L'（15階以上）。 */
        LION_GOD("獅子の神", "Lion God", 'L', 60, 20, 0.9f, 0.7f, 0.2f),
        /** 店長：5Fのボス。基準は店員相当、記号 'B'、紫色。 */
        MANAGER("店長", "Manager", 'B', 14, 5, 0.7f, 0.3f, 0.8f),
        /** 巨大着ぐるみ：10Fのボス。基準はクマの着ぐるみ相当、記号 'B'、橙色。 */
        GIANT_MASCOT("巨大着ぐるみ", "Giant Mascot", 'B', 22, 7, 0.9f, 0.5f, 0.1f),
        /** 大天使：15F以上のボス。基準は天使相当、記号 'B'、明るい金色。 */
        ARCHANGEL("大天使", "Archangel", 'B', 48, 16, 1.0f, 0.95f, 0.3f),
        /** アルバイト：下層の中ボス（9F）。店員より弱い、記号 'B'、水色。 */
        PART_TIMER("アルバイト", "Part-Timer", 'B', 10, 4, 0.6f, 0.8f, 1.0f),
        /** バイトリーダー：下層の中ボス（19F）。店員と警備員の間、記号 'B'、青緑色。 */
        SHIFT_LEADER("バイトリーダー", "Shift Leader", 'B', 16, 6, 0.3f, 0.8f, 0.8f),
        /** 社員：下層の中ボス（29F）。正社員、記号 'B'、灰青色。 */
        EMPLOYEE("社員", "Employee", 'B', 18, 6, 0.6f, 0.6f, 0.8f),
        /** 副店長：下層の中ボス（44F）。店長の右腕、記号 'B'、濃い紫色。 */
        ASSISTANT_MANAGER("副店長", "Assistant Manager", 'B', 20, 7, 0.5f, 0.3f, 0.7f),
        /** 狂ったアルバイト：中層の中ボス（59F）。清掃に取り憑かれた、記号 'B'、病的な緑色。 */
        MAD_PART_TIMER("狂ったアルバイト", "Mad Part-Timer", 'B', 14, 6, 0.5f, 0.9f, 0.3f),
        /** 狂ったバイトリーダー：中層の中ボス（64F）。独裁的なシフトリーダー、記号 'B'、暗い赤色。 */
        MAD_SHIFT_LEADER("狂ったバイトリーダー", "Mad Shift Leader", 'B', 20, 8, 0.8f, 0.2f, 0.2f),
        /** 狂った社員：中層の中ボス（69F）。売上ノルマに取り憑かれた、記号 'B'、濁った金色。 */
        MAD_EMPLOYEE("狂った社員", "Mad Employee", 'B', 22, 8, 0.8f, 0.7f, 0.2f),
        /** 狂った副店長：中層の中ボス（74F）。万引きを疑う偏執狂、記号 'B'、暗いマゼンタ。 */
        MAD_ASSISTANT_MANAGER("狂った副店長", "Mad Assistant Manager", 'B', 26, 9, 0.7f, 0.2f, 0.6f),
        /** 狂った店長：中層の大ボス（79F）。完全に変容した店長、記号 'B'、黒ずんだ金色。 */
        MAD_MANAGER("狂った店長", "Mad Manager", 'B', 30, 10, 0.6f, 0.5f, 0.1f);

        /** 日本語名（仕様上の名称）。 */
        public final String japaneseName;
        /** 英語名。 */
        public final String englishName;
        /** 表示記号（デフォルトフォントは ASCII のみのため英字）。 */
        public final char symbol;
        /** 基準 HP。 */
        public final int baseHp;
        /** 基準攻撃力。 */
        public final int baseAttack;
        public final float r;
        public final float g;
        public final float b;

        Kind(String japaneseName, String englishName, char symbol, int baseHp, int baseAttack,
             float r, float g, float b) {
            this.japaneseName = japaneseName;
            this.englishName = englishName;
            this.symbol = symbol;
            this.baseHp = baseHp;
            this.baseAttack = baseAttack;
            this.r = r;
            this.g = g;
            this.b = b;
        }

        /** 現在の言語での表示名。 */
        public String label() {
            return Localization.isJapanese() ? japaneseName : englishName;
        }
    }

    public final Kind kind;
    public int x;
    public int y;
    /** 描画用の補間位置（タイル単位）。移動アニメーションで目標タイルへ滑らかに寄る。 */
    public float rx;
    public float ry;
    /** 向き（0=南、1=南西、2=西、3=北西、4=北、5=北東、6=東、7=南東）。 */
    public int facing = 0;
    /** 攻撃時の突進アニメーション（0 なら攻撃中でない）。 */
    public float lungeTimer = 0f;
    /** 突進する方向（向き 0〜7）。 */
    public int lungeDir = 0;
    public int hp;
    public final int maxHp;
    public final int attack;
    /** 防御力（今は全種類 0）。 */
    public final int defense = 0;
    /** ボスかどうか。ボスは HP が大幅に高く、攻撃も強い。 */
    public final boolean isBoss;
    /** ボスの格（NONE／MID／MAJOR）。isBoss は bossRank != NONE と同じ。 */
    public final BossRank bossRank;

    public Enemy(Kind kind, int x, int y, int floorNumber) {
        this(kind, x, y, floorNumber, BossRank.NONE);
    }

    public Enemy(Kind kind, int x, int y, int floorNumber, boolean isBoss) {
        this(kind, x, y, floorNumber, isBoss ? BossRank.MAJOR : BossRank.NONE);
    }

    public Enemy(Kind kind, int x, int y, int floorNumber, BossRank bossRank) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.bossRank = bossRank;
        this.isBoss = bossRank != BossRank.NONE;
        this.rx = x;
        this.ry = y;
        // Q21決定：フロア難易度 D = 階数。HP +2／階、攻撃 +1／2階。
        // 中ボスは D+3 で計算して HP×3・攻撃×1.3、大ボスは D+5 で計算して HP×5・攻撃×1.5。
        int d = floorNumber;
        if (bossRank == BossRank.MID) {
            d = floorNumber + 3;
        } else if (bossRank == BossRank.MAJOR) {
            d = floorNumber + 5;
        }
        int scaledHp = kind.baseHp + (d - 1) * 2;
        int scaledAttack = kind.baseAttack + (d - 1) / 2;
        if (bossRank == BossRank.MID) {
            this.maxHp = scaledHp * 3;
            this.attack = Math.round(scaledAttack * 1.3f);
        } else if (bossRank == BossRank.MAJOR) {
            this.maxHp = scaledHp * 5;
            this.attack = Math.round(scaledAttack * 1.5f);
        } else {
            this.maxHp = scaledHp;
            this.attack = scaledAttack;
        }
        this.hp = maxHp;
    }

    public boolean isAlive() {
        return hp > 0;
    }

    /** ダメージを受ける。ダメージは攻撃力−防御力、最低1。 */
    public int takeDamage(int rawAttack) {
        int damage = Math.max(1, rawAttack - defense);
        hp -= damage;
        return damage;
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

    /** 階数に応じた出現種別を決める。 */
    public static Kind pickKind(int floorNumber, Random random) {
        double r = random.nextDouble();
        if (floorNumber <= 50) {
            // 下層：客・店員・警備員。警備員は階が上がるほど出やすくなる。
            // 1階には警備員は出ない（Q24(a)：開始直後の瀕死をなくすため）。
            double guardChance = floorNumber == 1 ? 0.0
                    : 0.05 + (floorNumber - 1) * 0.02;
            if (guardChance > 0.30) {
                guardChance = 0.30;
            }
            if (r < guardChance) {
                return Kind.GUARD;
            }
            if (floorNumber <= 2) {
                return r < 0.70 ? Kind.CUSTOMER : Kind.CLERK;
            }
            return r < 0.55 ? Kind.CUSTOMER : Kind.CLERK;
        }
        if (floorNumber <= 80) {
            // 着ぐるみ・動物フロア：クマ／ウサギの着ぐるみ、逃げ出した犬／サル。
            if (r < 0.30) return Kind.BEAR_MASCOT;
            if (r < 0.55) return Kind.RABBIT_MASCOT;
            if (r < 0.80) return Kind.ESCAPED_DOG;
            return Kind.ESCAPED_MONKEY;
        }
        if (floorNumber <= 89) {
            // UMAフロア：ツチノコ／雪男。
            return r < 0.55 ? Kind.TSUCHINOKO : Kind.YETI;
        }
        // 天界フロア：天使／獅子の神。
        return r < 0.55 ? Kind.ANGEL : Kind.LION_GOD;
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
