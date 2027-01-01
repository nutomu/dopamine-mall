package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * M4：アイテム（4系統）＋手順4（2026-12-09決定の組み合わせ案）。
 * - 回復：ドリンク（HP+10、ドーパミン+30）、おにぎり（HP+15）、
 *   スイーツ（HP+25、ドーパミン+20）。使うと即座に回復する。
 *   刺激物（ドリンク・スイーツ）はドーパミンも回復する（2026-12-13決定）。
 * - 武器：傘（攻撃+2）、フライパン（攻撃+4）、バット（攻撃+6）、包丁（攻撃+8）、
 *   ゴルフクラブ（攻撃+10）、ダンベル（攻撃+12）。装備すると攻撃力に加算される。
 *   強い武器は上の階から出る（階層別ドロップ）。
 * - 防具：エプロン（防御+1）、ジャケット（防御+2）、コート（防御+3）、
 *   ダウンジャケット（防御+4）、ライダースジャケット（防御+5）、
 *   レザーコート（防御+6）、プロテクター（防御+7）。装備すると防御力に加算される。
 *   強い防具は上の階から出る（階層別ドロップ）。
 * - 矢：ダーツ。投げると向いている方向へ直線に飛び、敵に当たるとプレイヤーの
 *   攻撃力でダメージを与える。射程10マス。当たっても外れても消える。
 * - 研磨剤：消耗品。装備中の武器を+1強化する（1つの武器につき最大+3）。
 * 武器・防具は1つずつ装備できる。
 *
 * レアリティ値システム（2026-12-13決定、Issue #333で表示廃止）：
 * - アイテム種ごとに内部レアリティ値 R（0〜100）を持つ。
 *   R数値・ランク名はプレイヤーに表示せず、内部の効果計算・出現制御・図鑑ソートにのみ使用する。
 * - 効果は R からの一次式で算出する（下の *FromRarity メソッド群）。
 *   既存アイテムには現行効果と同等になる R を割り当てた。
 * - 割合ダメージ（花火系）：最大HPの (10 + R×0.4)% ダメージ、防御無視。
 * - 固定ダメージ（爆竹系）：10 + R×0.4 の固定ダメージ、防御無視
 *   （低HP・高防御の敵に効く）。
 * - 特殊武器（スタンガン）：通常攻撃に確率で追加固定ダメージ。
 *   発動率 = 10 + R×0.3%、追加固定 = 5 + R×0.25。
 * - フロア出現上限：R上限 = min(100, 16 + 階数×1.2)。
 *   フロアアイテム生成と敵ドロップの両方に適用し、序盤で高Rが出ない。
 * - 敵ドロップは敵種ごとに関連アイテムを持ち、ドロップ率 =
 *   max(2%, 15% × (1 - R/100))。
 * 数値・式はテストプレイ／シミュレーションでリファイン前提の出発点。
 */
public class Item {
    /** 装備の強化値の下限（Issue #222 / #492: -5〜+10）。 */
    public static final int MIN_ENHANCE = -5;
    /** 装備の強化値の上限（Issue #492: -5〜+10）。 */
    public static final int MAX_ENHANCE = 10;
    /** メダル投擲の射程（マス）。主人公・ゲームセンター店員で共通参照する（Issue #284）。 */
    public static final int MEDAL_THROW_RANGE = 4;
    /** メダル投擲のダメージ倍率（プレイヤー攻撃力に掛ける、Issue #284）。 */
    public static final double MEDAL_THROW_POWER = 0.6;
    /** メダルのレアリティ値 R（Issue #284）。 */
    public static final int MEDAL_RARITY = 5;
    /** メダルの1枠最大スタック数（Issue #284）。 */
    public static final int MEDAL_MAX_STACK = 20;
    /** 強化値1段階あたりの倍率変化（%）。基礎値 × (1 + 強化値 × 10%)。 */
    public static final int ENHANCE_PERCENT_PER_LEVEL = 10;

    /** ハンバーガーの基礎回復HP（Issue #290）。 */
    public static final int HAMBURGER_HEAL = 20;
    /** ハンバーガーのドーパミン回復量（Issue #290）。 */
    public static final int HAMBURGER_DOPAMINE = 15;
    /** ハンバーガーのレアリティ（おにぎり R10 とスイーツ R20 の中間。Issue #290）。 */
    public static final int HAMBURGER_RARITY = 15;

    /** フロアドロップ抽選の回復35%枠における累積確率しきい値（R昇順に緩やかな傾斜）。 */
    public static final double FLOOR_PICK_DRINK_MAX = 0.11;
    public static final double FLOOR_PICK_ONIGIRI_MAX = 0.20;
    public static final double FLOOR_PICK_HAMBURGER_MAX = 0.27;
    public static final double FLOOR_PICK_SWEETS_MAX = 0.32;
    public static final double FLOOR_PICK_ENERGY_DRINK_MAX = 0.35;

    /** 汎用消耗品ドロップ抽選の回復85%枠における累積確率しきい値。 */
    public static final double CONSUMABLE_PICK_DRINK_MAX = 0.26;
    public static final double CONSUMABLE_PICK_ONIGIRI_MAX = 0.48;
    public static final double CONSUMABLE_PICK_HAMBURGER_MAX = 0.65;
    public static final double CONSUMABLE_PICK_SWEETS_MAX = 0.78;
    public static final double CONSUMABLE_PICK_ENERGY_DRINK_MAX = 0.85;

    /** アイテムの系統。 */
    public enum Type {
        CONSUMABLE, WEAPON, ARMOR, ARROW
    }

    /**
     * プレイヤー向けのアイテムカテゴリ（持ち物詳細・クイックアクション共通、Issue #330 / #333）。
     * 防具（{@link #ARMOR}）は持ち物詳細では表示するが、クイックアクションの対象外。
     */
    public enum Category {
        WEAPON("quick.cat.weapon"),
        RANGED("quick.cat.ranged"),
        CONSUMABLE("quick.cat.consumable"),
        GADGET("quick.cat.gadget"),
        ARMOR("quick.cat.armor");

        private final String labelKey;

        Category(String labelKey) {
            this.labelKey = labelKey;
        }

        /** ローカライズ済みのカテゴリ名（武器／遠距離／消耗品／ガジェット／防具）。 */
        public String label() {
            return Localization.t(labelKey);
        }
    }

    /** アイテムの種類。 */
    public enum Kind {
        /** ドリンク：HP+10、緑色、記号 '!'。 */
        DRINK("ドリンク", "DRINK", '!', Type.CONSUMABLE, 10, 30, 0, 0, 1, 5, 0.3f, 0.9f, 0.4f),
        /** おにぎり：HP+15、白っぽい色、記号 '!'。 */
        ONIGIRI("おにぎり", "ONIGIRI", '!', Type.CONSUMABLE, 15, 0, 0, 0, 1, 10, 0.95f, 0.9f, 0.7f),
        /** ハンバーガー：HP+20・ドーパミン+15、R15、記号 '!'（Issue #290）。 */
        HAMBURGER("ハンバーガー", "HAMBURGER", '!', Type.CONSUMABLE,
                HAMBURGER_HEAL, HAMBURGER_DOPAMINE, 0, 0, 1, HAMBURGER_RARITY, 0.90f, 0.55f, 0.25f),
        /** スイーツ：HP+25、ピンク色、記号 '!'。 */
        SWEETS("スイーツ", "SWEETS", '!', Type.CONSUMABLE, 25, 20, 0, 0, 1, 20, 1.0f, 0.6f, 0.8f),
        /** 研磨剤：Issue #200 でドロップ・自販機販売を廃止（既存セーブ・列挙互換のため定数のみ維持）。 */
        POLISHING_AGENT("研磨剤", "POLISH", '!', Type.CONSUMABLE, 0, 0, 0, 0, 1, 25, 0.6f, 0.85f, 1.0f),
        /** 傘：攻撃+2、茶色、記号 '/'。 */
        UMBRELLA("傘", "UMBRELLA", '/', Type.WEAPON, 0, 0, 2, 0, 1, 0, 0.7f, 0.6f, 0.5f),
        /** フライパン：攻撃+4、灰色、記号 '/'。 */
        FRYING_PAN("フライパン", "FRYING PAN", '/', Type.WEAPON, 0, 0, 4, 0, 1, 16, 0.5f, 0.5f, 0.55f),
        /** バット：攻撃+6、木の茶色、記号 '/'。15Fから出る。 */
        BAT("バット", "BAT", '/', Type.WEAPON, 0, 0, 6, 0, 15, 32, 0.6f, 0.45f, 0.25f),
        /** 包丁：攻撃+8、銀色、記号 '/'。30Fから出る。 */
        KITCHEN_KNIFE("包丁", "KNIFE", '/', Type.WEAPON, 0, 0, 8, 0, 30, 48, 0.8f, 0.8f, 0.85f),
        /** ゴルフクラブ：攻撃+10、緑色、記号 '/'。45Fから出る。 */
        GOLF_CLUB("ゴルフクラブ", "GOLF CLUB", '/', Type.WEAPON, 0, 0, 10, 0, 45, 64, 0.35f, 0.55f, 0.35f),
        /** ダンベル：攻撃+12、濃い灰色、記号 '/'。65Fから出る。 */
        DUMBBELL("ダンベル", "DUMBBELL", '/', Type.WEAPON, 0, 0, 12, 0, 65, 80, 0.3f, 0.3f, 0.35f),
        /** エプロン：防御+1、白、記号 ']'。 */
        APRON("エプロン", "APRON", ']', Type.ARMOR, 0, 0, 0, 1, 1, 0, 0.95f, 0.95f, 0.9f),
        /** ジャケット：防御+2、青色、記号 ']'。 */
        JACKET("ジャケット", "JACKET", ']', Type.ARMOR, 0, 0, 0, 2, 1, 12, 0.3f, 0.5f, 0.9f),
        /** コート：防御+3、茶色、記号 ']'。30Fから出る。 */
        COAT("コート", "COAT", ']', Type.ARMOR, 0, 0, 0, 3, 30, 24, 0.5f, 0.4f, 0.3f),
        /** ダウンジャケット：防御+4、白っぽい色、記号 ']'。50Fから出る。 */
        DOWN_JACKET("ダウンジャケット", "DOWN JKT", ']', Type.ARMOR, 0, 0, 0, 4, 50, 36, 0.85f, 0.85f, 0.9f),
        /** ライダースジャケット：防御+5、黒、記号 ']'。60Fから出る。 */
        RIDERS_JACKET("ライダースジャケット", "RIDERS JKT", ']', Type.ARMOR, 0, 0, 0, 5, 60, 48, 0.15f, 0.15f, 0.18f),
        /** レザーコート：防御+6、濃い茶色、記号 ']'。80Fから出る。 */
        LEATHER_COAT("レザーコート", "LEATHER COAT", ']', Type.ARMOR, 0, 0, 0, 6, 80, 60, 0.35f, 0.22f, 0.15f),
        /** プロテクター：防御+7、クリーム色、記号 ']'。90Fから出る。 */
        PROTECTOR("プロテクター", "PROTECTOR", ']', Type.ARMOR, 0, 0, 0, 7, 90, 72, 0.9f, 0.85f, 0.7f),
        /** ダーツ：投げると向いている方向へ直線に10マス飛ぶ。黄色、記号 '-'。
         * 敵に当たるとプレイヤーの攻撃力でダメージ（シレン式）。当たっても外れても消える。 */
        DARTS("ダーツ", "DARTS", '-', Type.ARROW, 0, 0, 0, 0, 1, 10, 1.0f, 0.85f, 0.2f,
                1.0, 10, false, false, 0, 10),
        // 投擲系・転がる系の遠隔武器（2026-12-15決定、2026-12-16束上限追加 Issue #76）。
        // ダメージはプレイヤー攻撃力×throwPower（防御で軽減される打撲系）。
        // 数値はゆるめの出発点で、テストプレイで調整する前提。
        /** メダル：ゲームセンター店員・主人公共通の投擲アイテム（Issue #284）。射程は定数で調整可能。 */
        MEDAL("メダル", "MEDAL", '-', Type.ARROW, 0, 0, 0, 0, 1, MEDAL_RARITY, 1.0f, 0.82f, 0.25f,
                MEDAL_THROW_POWER, MEDAL_THROW_RANGE, false, false, 0, MEDAL_MAX_STACK),
        /** ビー玉：投擲打撲系。弱いがよく落ちる。射程8。1枠最大20個まで束ねられる。 */
        MARBLE("ビー玉", "MARBLE", '-', Type.ARROW, 0, 0, 0, 0, 1, 5, 0.3f, 0.6f, 1.0f,
                0.5, 8, false, false, 0, 20),
        /** 乾電池：投擲打撲系。ビー玉より重くて痛い。射程8。1枠最大10個まで束ねられる。 */
        BATTERY("乾電池", "BATTERY", '-', Type.ARROW, 0, 0, 0, 0, 1, 10, 0.9f, 0.6f, 0.2f,
                0.8, 8, false, false, 0, 10),
        /** ゴルフボール：投擲打撲系。硬くてよく飛ぶ。射程10。1枠最大8個まで束ねられる。 */
        GOLF_BALL("ゴルフボール", "GOLF BALL", '-', Type.ARROW, 0, 0, 0, 0, 1, 15, 0.95f, 0.95f, 0.95f,
                1.2, 10, false, false, 0, 8),
        /** ボーリング玉：転がる系。射程10を貫通し、回転床で方向が
         * 捻じ曲げられる。重いので束ねず1個1枠、最大2個までしか持てず、あまり落ちない。 */
        BOWLING_BALL("ボーリング玉", "BOWLING BALL", '-', Type.ARROW, 0, 0, 0, 0, 1, 20, 0.25f, 0.2f, 0.45f,
                1.6, 10, true, true, 2, 1),
        // 状態異常アイテム（2026-12-13決定）。投げて当てると状態異常を付ける。
        // 既存のモールらしい消耗品名を割り当てた。持続は出発点で調整前提。
        /** 痴漢ブザー：投げて当てると麻痺3ターン（大音量で固まる）。 */
        BUZZER("痴漢ブザー", "BUZZER", '-', Type.ARROW, 0, 0, 0, 0, 1, 10, 1.0f, 0.9f, 0.3f,
                StatusEffect.Kind.PARALYSIS, 3, false),
        /** 催涙スプレー：投げて当てると混乱5ターン。 */
        TEAR_SPRAY("催涙スプレー", "TEAR SPRAY", '-', Type.ARROW, 0, 0, 0, 0, 1, 30, 0.7f, 0.9f, 1.0f,
                StatusEffect.Kind.CONFUSION, 5, false),
        /** クマよけスプレー：投げて当てると毒5ターン（唐辛子成分）。 */
        BEAR_SPRAY("クマよけスプレー", "BEAR SPRAY", '-', Type.ARROW, 0, 0, 0, 0, 1, 30, 1.0f, 0.4f, 0.2f,
                StatusEffect.Kind.POISON, 5, false),
        /** 安眠アロマ：投げて当てると睡眠5ターン。 */
        AROMA("安眠アロマ", "AROMA", '-', Type.ARROW, 0, 0, 0, 0, 1, 30, 0.8f, 0.7f, 1.0f,
                StatusEffect.Kind.SLEEP, 5, false),
        /** 粘着テープ：投げて当てると鈍足5ターン。 */
        TAPE("粘着テープ", "TAPE", '-', Type.ARROW, 0, 0, 0, 0, 1, 30, 0.9f, 0.9f, 0.6f,
                StatusEffect.Kind.SLOW, 5, false),
        /** カフェイン錠：使うと自分が倍速5ターン。 */
        CAFFEINE("カフェイン錠", "CAFFEINE", '!', Type.CONSUMABLE, 0, 0, 0, 0, 1, 30, 0.6f, 0.4f, 0.2f,
                StatusEffect.Kind.HASTE, 5, true),
        // 割合ダメージアイテム（2026-12-13決定）：投げて当てると最大HPの
        // (10 + R×0.4)% ダメージ（防御無視）。高Rほどレアで使い捨て。
        /** 手持ち花火：最大HPの18%ダメージ（R20。2026-12-14調整で
         * 序盤ボス戦の切り札として効くようR0→20）。 */
        SPARKLER("手持ち花火", "SPARKLER", '-', Type.ARROW, 0, 0, 0, 0, 1, 20, 1.0f, 0.8f, 0.3f,
                true, false, false),
        /** 打ち上げ花火：最大HPの30%ダメージ。 */
        FIREWORK("打ち上げ花火", "FIREWORK", '-', Type.ARROW, 0, 0, 0, 0, 1, 50, 1.0f, 0.5f, 0.2f,
                true, false, false),
        /** 大玉花火：最大HPの50%ダメージ。 */
        BIG_FIREWORK("大玉花火", "BIG FIREWORK", '-', Type.ARROW, 0, 0, 0, 0, 1, 100, 1.0f, 0.3f, 0.5f,
                true, false, false),
        // 固定ダメージアイテム（2026-12-13決定）：投げて当てると
        // 10 + R×0.4 の固定ダメージ（防御無視）。低HP・高防御の敵に効く。
        /** クラッカー：固定18ダメージ（R20。2026-12-14調整）。 */
        CRACKER("クラッカー", "CRACKER", '-', Type.ARROW, 0, 0, 0, 0, 1, 20, 0.9f, 0.7f, 0.9f,
                false, true, false),
        /** 爆竹：固定30ダメージ。 */
        FIRECRACKER("爆竹", "FIRECRACKER", '-', Type.ARROW, 0, 0, 0, 0, 1, 50, 0.9f, 0.2f, 0.2f,
                false, true, false),
        /** 爆竹束：固定50ダメージ。 */
        FIRECRACKER_BUNDLE("爆竹束", "CRACKER BUNDLE", '-', Type.ARROW, 0, 0, 0, 0, 1, 100, 0.7f, 0.1f, 0.1f,
                false, true, false),
        // 特殊武器（2026-12-13決定）：通常攻撃に確率で追加固定ダメージ。
        /** スタンガン：攻撃+8、発動率24%で追加固定17ダメージ。40Fから出る。 */
        STUN_GUN("スタンガン", "STUN GUN", '/', Type.WEAPON, 0, 0, 8, 0, 40, 48, 0.4f, 0.8f, 1.0f,
                false, false, true),
        /** エナドリ：ドーパミン+60、HP回復なし。DP特化の大回復枠（Issue #859 案A）。
         * 倍速はカフェイン錠の個性として残し、こちらはDPスキルの燃料枠。
         * 回復量は R から算出されるため、HP を付けると R30 で HP+35 になり強すぎる。
         * R30 のため R 上限により序盤フロアには出ない。 */
        ENERGY_DRINK("エナドリ", "ENERGY DRINK", '!', Type.CONSUMABLE, 0, 60, 0, 0, 1, 30,
                0.2f, 0.9f, 0.3f);

        /** 日本語名（仕様上の名称）。 */
        public final String japaneseName;
        /** 表示名（デフォルトフォントは ASCII のみのため英字で表示）。 */
        public final String displayName;
        /** 表示記号（回復 '!'、武器 '/'、防具 ']'）。 */
        public final char symbol;
        public final Type type;
        /** 回復量（回復アイテムのみ）。 */
        public final int heal;
        /** ドーパミン回復量（刺激物の回復アイテムのみ。2026-12-13決定）。 */
        public final int dopamine;
        /** 攻撃力ボーナス（武器のみ）。 */
        public final int attackBonus;
        /** 防御力ボーナス（防具のみ）。 */
        public final int defenseBonus;
        /** 出始める階（階層別ドロップ用。1なら1Fから出る）。 */
        public final int minFloor;
        /** 内部レアリティ値 R（0〜100。2026-12-13決定、Issue #333で非表示化）。
         * 効果・ドロップ率・フロア出現上限・図鑑ソートは R から算出する（プレイヤーには表示しない）。 */
        public final int rarity;
        /** 割合ダメージアイテムかどうか（花火系）。 */
        public final boolean percentDamageItem;
        /** 固定ダメージアイテムかどうか（爆竹系）。 */
        public final boolean fixedDamageItem;
        /** 特殊武器かどうか（通常攻撃に追加固定ダメージが発動する）。 */
        public final boolean specialWeapon;
        public final float r;
        public final float g;
        public final float b;
        /** 状態異常効果（状態異常アイテムのみ。それ以外は null）。 */
        public final StatusEffect.Kind statusKind;
        /** 状態異常の持続ターン（ボスには半分で効く）。 */
        public final int statusDuration;
        /** 自分に付ける状態異常かどうか（カフェイン錠）。false なら投げて敵に付ける。 */
        public final boolean statusSelf;
        /** 投擲ダメージ倍率（プレイヤー攻撃力に掛ける。投擲系のみ）。 */
        public final double throwPower;
        /** 投擲の射程（マス）。 */
        public final int throwRange;
        /** 貫通するか（ボーリング玉。敵に当たっても止まらない）。 */
        public final boolean piercing;
        /** 転がる系か（ボーリング玉。回転床で方向が捻じ曲げられる）。 */
        public final boolean rolling;
        /** 同時に持てる最大個数（0なら無制限。ボーリング玉は2個）。 */
        public final int maxCarry;
        /** 1枠に束ねられる最大個数（1なら束ねない。投擲系はアイテムごとに設定。Issue #76）。 */
        public final int maxStack;

        Kind(String japaneseName, String displayName, char symbol, Type type,
             int heal, int dopamine, int attackBonus, int defenseBonus, int minFloor,
             int rarity, float r, float g, float b) {
            this(japaneseName, displayName, symbol, type, heal, dopamine,
                    attackBonus, defenseBonus, minFloor, rarity, r, g, b,
                    null, 0, false, false, false, false, 1.0, 10, false, false, 0, 1);
        }

        Kind(String japaneseName, String displayName, char symbol, Type type,
             int heal, int dopamine, int attackBonus, int defenseBonus, int minFloor,
             int rarity, float r, float g, float b,
             StatusEffect.Kind statusKind, int statusDuration, boolean statusSelf) {
            this(japaneseName, displayName, symbol, type, heal, dopamine,
                    attackBonus, defenseBonus, minFloor, rarity, r, g, b,
                    statusKind, statusDuration, statusSelf, false, false, false,
                    1.0, 10, false, false, 0, 1);
        }

        Kind(String japaneseName, String displayName, char symbol, Type type,
             int heal, int dopamine, int attackBonus, int defenseBonus, int minFloor,
             int rarity, float r, float g, float b,
             boolean percentDamageItem, boolean fixedDamageItem, boolean specialWeapon) {
            this(japaneseName, displayName, symbol, type, heal, dopamine,
                    attackBonus, defenseBonus, minFloor, rarity, r, g, b,
                    null, 0, false, percentDamageItem, fixedDamageItem, specialWeapon,
                    1.0, 10, false, false, 0, 1);
        }

        Kind(String japaneseName, String displayName, char symbol, Type type,
             int heal, int dopamine, int attackBonus, int defenseBonus, int minFloor,
             int rarity, float r, float g, float b,
             double throwPower, int throwRange, boolean piercing,
             boolean rolling, int maxCarry, int maxStack) {
            this(japaneseName, displayName, symbol, type, heal, dopamine,
                    attackBonus, defenseBonus, minFloor, rarity, r, g, b,
                    null, 0, false, false, false, false,
                    throwPower, throwRange, piercing, rolling, maxCarry, maxStack);
        }

        private Kind(String japaneseName, String displayName, char symbol, Type type,
             int heal, int dopamine, int attackBonus, int defenseBonus, int minFloor,
             int rarity, float r, float g, float b,
             StatusEffect.Kind statusKind, int statusDuration, boolean statusSelf,
             boolean percentDamageItem, boolean fixedDamageItem, boolean specialWeapon,
             double throwPower, int throwRange, boolean piercing,
             boolean rolling, int maxCarry, int maxStack) {
            this.japaneseName = japaneseName;
            this.displayName = displayName;
            this.symbol = symbol;
            this.type = type;
            this.heal = heal;
            this.dopamine = dopamine;
            this.attackBonus = attackBonus;
            this.defenseBonus = defenseBonus;
            this.minFloor = minFloor;
            this.rarity = Math.max(0, Math.min(100, rarity));
            this.r = r;
            this.g = g;
            this.b = b;
            this.statusKind = statusKind;
            this.statusDuration = statusDuration;
            this.statusSelf = statusSelf;
            this.percentDamageItem = percentDamageItem;
            this.fixedDamageItem = fixedDamageItem;
            this.specialWeapon = specialWeapon;
            this.throwPower = throwPower;
            this.throwRange = throwRange;
            this.piercing = piercing;
            this.rolling = rolling;
            this.maxCarry = maxCarry;
            this.maxStack = Math.max(1, maxStack);
        }

        /** 使用時に主人公の「食べる」アクションスプライトを再生する対象か。 */
        public boolean isEatAction() {
            return this == ONIGIRI || this == HAMBURGER || this == SWEETS;
        }

        /**
         * 持ち物詳細・クイックアクション共通のアイテムカテゴリを返す（Issue #333）。
         * 優先順は {@link ComboEffect#classifyMaterial(Item.Kind)} のガジェット定義に揃える：
         * 武器／防具 → 状態異常・割合ダメージ・固定ダメージならガジェット → その他の {@link Type#ARROW} は遠距離 → 残りは消耗品。
         */
        public Category category() {
            if (type == Type.WEAPON) {
                return Category.WEAPON;
            }
            if (type == Type.ARMOR) {
                return Category.ARMOR;
            }
            if (statusKind != null || percentDamageItem || fixedDamageItem) {
                return Category.GADGET;
            }
            if (type == Type.ARROW) {
                return Category.RANGED;
            }
            return Category.CONSUMABLE;
        }

        /** 割合ダメージ（最大HPに対する%。花火系のみ）。割合 = 10 + R×0.4。 */
        public double percentDamage() {
            return percentDamageFromRarity(rarity);
        }

        /** 固定ダメージ（爆竹系のみ）。固定 = 10 + R×0.4。 */
        public int fixedDamage() {
            return fixedDamageFromRarity(rarity);
        }

        /** 特殊武器の追加固定ダメージ発動率（0〜1）。発動率 = 10 + R×0.3%。 */
        public double procChance() {
            return procChanceFromRarity(rarity);
        }

        /** 特殊武器の追加固定ダメージ。追加固定 = 5 + R×0.25。 */
        public int procFixedDamage() {
            return procFixedDamageFromRarity(rarity);
        }

        /**
         * 武器種ごとの初期の付与効果リストを返す（Issue #199）。
         * 効果は武器種ごとに固定、強さはレアリティ R 依存。
         */
        public List<ItemEffect> defaultEffects() {
            List<ItemEffect> list = new ArrayList<ItemEffect>(2);
            switch (this) {
                case UMBRELLA:
                case BAT:
                    // Issue #513: 固有の2回攻撃を廃止し、R依存の攻撃力アップ(%)へ統一（複数回攻撃は合成効果のみ）
                    list.add(ItemEffect.attackUp(rarity));
                    break;
                case FRYING_PAN:
                    list.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));
                    break;
                case KITCHEN_KNIFE:
                    list.add(ItemEffect.crit(rarity));
                    break;
                case STUN_GUN:
                    list.add(ItemEffect.slayer(Enemy.Category.STAFF));
                    break;
                case GOLF_CLUB:
                    list.add(ItemEffect.slayer(Enemy.Category.ANIMAL_MASCOT));
                    break;
                case DUMBBELL:
                    list.add(ItemEffect.crit(rarity));
                    list.add(ItemEffect.slayer(Enemy.Category.CELESTIAL));
                    break;
                default:
                    break;
            }
            return Collections.unmodifiableList(list);
        }

        /**
         * 初期の付与効果として2回攻撃を持つ武器種かどうか。
         * @deprecated Issue #513 により固有の2回攻撃は廃止されたため常に {@code false} を返す。
         */
        @Deprecated
        public boolean hasInnateDoubleAttack() {
            return false;
        }

        /** 初期の付与効果に特効を持つ場合、その対象カテゴリを返す（持たなければ null）。 */
        public Enemy.Category innateSlayerCategory() {
            List<ItemEffect> defs = defaultEffects();
            for (int i = 0; i < defs.size(); i++) {
                ItemEffect ef = defs.get(i);
                if (ef.kind == ItemEffect.Kind.SLAYER) {
                    return ef.targetCategory;
                }
            }
            return null;
        }

        /** 現在の言語での表示名。 */
        public String label() {
            return Localization.isJapanese() ? japaneseName : displayName;
        }
    }

    public final Kind kind;
    public int x;
    public int y;
    /** 装備（武器・防具）の強化値（{@link #MIN_ENHANCE}〜{@link #MAX_ENHANCE}、-5〜+10）。
     * 装備以外では常に 0（Issue #222 で discounted フラグを廃止しマイナス強化値へ統一）。 */
    public int enhanceLevel = 0;
    /** 所持・束の個数（通常1。投擲系の束は 1..kind.maxStack。Issue #76）。 */
    public int count = 1;
    /** 装備インスタンスの付与効果リスト（初期の付与効果・転移効果、GWT互換 List、Issue #199）。 */
    public final List<ItemEffect> effects = new ArrayList<ItemEffect>();
    /** カスタム屋の強化上限超過で変換された組み合わせ効果発生率ボーナス（%、+5%/点・上限+15%、Issue #200）。 */
    public int comboBonusPercent = 0;
    /** 魔改造の組み合わせ効果専用1枠（転移効果2枠とは独立、Issue #201）。未付与なら null。 */
    public ComboEffect comboEffect = null;
    /** 同キー同士の持ち物自動並べ替えで順序を安定させるための内部連番（非表示、Issue #773）。 */
    private static int nextSortOrderId = 0;
    final int sortOrderId;

    public Item(Kind kind, int x, int y) {
        this(kind, x, y, 1);
    }

    public Item(Kind kind, int x, int y, int count) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.count = Math.max(1, count);
        this.sortOrderId = ++nextSortOrderId;
        if (kind != null) {
            this.effects.addAll(kind.defaultEffects());
        }
    }

    /** 指定種別の効果を持つかどうか。 */
    public boolean hasEffect(ItemEffect.Kind effectKind) {
        for (int i = 0; i < effects.size(); i++) {
            if (effects.get(i).kind == effectKind) {
                return true;
            }
        }
        return false;
    }

    /** インスタンス上のクリティカル発生率（複数ある場合は最大値、無ければ 0）。 */
    public double critChance() {
        double best = 0.0;
        for (int i = 0; i < effects.size(); i++) {
            ItemEffect ef = effects.get(i);
            if (ef.kind == ItemEffect.Kind.CRIT) {
                double c = ef.critChance();
                if (c > best) {
                    best = c;
                }
            }
        }
        return best;
    }

    /** 指定カテゴリの敵に対する特効を持つかどうか。 */
    public boolean hasSlayerAgainst(Enemy.Category category) {
        if (category == null) {
            return false;
        }
        for (int i = 0; i < effects.size(); i++) {
            ItemEffect ef = effects.get(i);
            if (ef.kind == ItemEffect.Kind.SLAYER && ef.targetCategory == category) {
                return true;
            }
        }
        return false;
    }

    /** 2回攻撃効果を持つかどうか。 */
    public boolean hasDoubleAttack() {
        return hasEffect(ItemEffect.Kind.DOUBLE_ATTACK);
    }

    /** インスタンス上の攻撃力アップ率（%、複数ある場合は最大値、無ければ 0。Issue #513）。 */
    public int attackUpPercent() {
        int best = 0;
        for (int i = 0; i < effects.size(); i++) {
            ItemEffect ef = effects.get(i);
            if (ef.kind == ItemEffect.Kind.ATTACK_UP) {
                int pct = ef.attackUpPercent();
                if (pct > best) {
                    best = pct;
                }
            }
        }
        return best;
    }

    /** アイテム詳細 UI 用の付与効果一覧文字列（効果なしなら空文字）。 */
    public String formatEffectsSummary() {
        if (effects.isEmpty()) {
            return "";
        }
        String sep = Localization.isJapanese() ? "・" : " / ";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < effects.size(); i++) {
            if (i > 0) {
                sb.append(sep);
            }
            sb.append(effects.get(i).label());
        }
        return sb.toString();
    }

    /** 持ち物追加の結果（Issue #76）。 */
    public enum AddResult {
        ADDED_ALL,
        ADDED_PARTIAL,
        FULL,
        MAX_CARRY
    }

    /**
     * 持ち物リストへアイテムを追加する（Issue #76）。
     * 束ねられる投擲系（kind.maxStack > 1）は既存の同種スタックへ加算し、
     * 束の上限を超える分は空き枠があれば新しい枠へ入れる。
     * 戻り値が ADDED_PARTIAL の場合、incoming.count は拾い残した個数に更新される。
     */
    public static AddResult addToInventory(java.util.List<Item> inventory, Item incoming, int maxInventory) {
        if (incoming == null || incoming.count <= 0) {
            return AddResult.FULL;
        }
        if (incoming.kind.maxCarry > 0) {
            int carried = 0;
            for (Item held : inventory) {
                if (held.kind == incoming.kind) {
                    carried += held.count;
                }
            }
            if (carried + incoming.count > incoming.kind.maxCarry) {
                return AddResult.MAX_CARRY;
            }
        }
        int maxStack = Math.max(1, incoming.kind.maxStack);
        int initialCount = incoming.count;
        if (maxStack > 1) {
            for (Item held : inventory) {
                if (incoming.count <= 0) {
                    break;
                }
                if (held.kind == incoming.kind
                        && held.enhanceLevel == incoming.enhanceLevel
                        && held.count < maxStack) {
                    int space = maxStack - held.count;
                    int add = Math.min(space, incoming.count);
                    held.count += add;
                    incoming.count -= add;
                }
            }
            if (incoming.count <= 0) {
                return AddResult.ADDED_ALL;
            }
            while (incoming.count > 0 && inventory.size() < maxInventory) {
                if (incoming.count <= maxStack) {
                    inventory.add(incoming);
                    return AddResult.ADDED_ALL;
                }
                Item chunk = new Item(incoming.kind, incoming.x, incoming.y, maxStack);
                chunk.enhanceLevel = incoming.enhanceLevel;
                inventory.add(chunk);
                incoming.count -= maxStack;
            }
            return incoming.count < initialCount ? AddResult.ADDED_PARTIAL : AddResult.FULL;
        }
        if (inventory.size() >= maxInventory) {
            return AddResult.FULL;
        }
        inventory.add(incoming);
        return AddResult.ADDED_ALL;
    }

    /** 強化値を {@link #MIN_ENHANCE}〜{@link #MAX_ENHANCE}（-5〜+10）にクランプする。 */
    public static int clampEnhance(int level) {
        return Math.max(MIN_ENHANCE, Math.min(MAX_ENHANCE, level));
    }

    /** 強化値に対応する割合変化（%）を返す（例: +2 → +20、-3 → -30）。 */
    public static int enhancePercent(int level) {
        return clampEnhance(level) * ENHANCE_PERCENT_PER_LEVEL;
    }

    /**
     * 割合方式による装備ボーナス算出（Issue #222）。
     * {@code 基礎値 × (1 + 強化値 × 10%)} を四捨五入し、強化値が正なら最低 +1、負なら最低 -1 を保証する（結果下限 0）。
     */
    public static int applyEnhanceRatio(int base, int enhanceLevel) {
        if (base <= 0) {
            return 0;
        }
        int clamped = clampEnhance(enhanceLevel);
        if (clamped == 0) {
            return base;
        }
        int delta = (int) Math.round(base * (clamped * ENHANCE_PERCENT_PER_LEVEL / 100.0));
        if (clamped > 0 && delta < 1) {
            delta = 1;
        } else if (clamped < 0 && delta > -1) {
            delta = -1;
        }
        return Math.max(0, base + delta);
    }

    /** 名前末尾に付ける強化値タグ（0なら空、+N / -N）。 */
    public static String formatEnhanceTag(int enhanceLevel) {
        int clamped = clampEnhance(enhanceLevel);
        if (clamped > 0) {
            return "+" + clamped;
        }
        if (clamped < 0) {
            return String.valueOf(clamped);
        }
        return "";
    }

    /** メッセージ・プレビュー用の符号付き強化値文字列（+2 / 0 / -1）。 */
    public static String formatEnhanceSigned(int enhanceLevel) {
        int clamped = clampEnhance(enhanceLevel);
        if (clamped > 0) {
            return "+" + clamped;
        }
        return String.valueOf(clamped);
    }

    /** 強化値に応じた率表記（0なら空、例: " (+20%)" / " (-10%)"）。 */
    public static String formatEnhancePercentTag(int enhanceLevel) {
        int pct = enhancePercent(enhanceLevel);
        if (pct > 0) {
            return " (+" + pct + "%)";
        }
        if (pct < 0) {
            return " (" + pct + "%)";
        }
        return "";
    }

    /**
     * 旧セーブデータからの移行用強化値変換（Issue #222）。
     * 旧 discounted フラグ付きの武器・防具は強化値 -1 へ変換し、消費アイテム・矢は無視（0）する。
     */
    public static int migrateLegacyEnhance(Type type, int savedEnhance, boolean legacyDiscounted) {
        if (type != Type.WEAPON && type != Type.ARMOR) {
            return 0;
        }
        int migrated = legacyDiscounted ? savedEnhance - 1 : savedEnhance;
        return clampEnhance(migrated);
    }

    /**
     * 階層に応じた劣化（値引きシール等）の1回あたり低下幅を返す（Issue #222）。
     * 基本 -1（1〜60F）、上層 -2（61〜90F）、90Fの先 -3。
     */
    public static int degradeStepForFloor(int floorNumber) {
        if (floorNumber >= 91) {
            return 3;
        }
        if (floorNumber >= 61) {
            return 2;
        }
        return 1;
    }

    /**
     * 劣化系（値引きシール等）の対象装備部位を選ぶ（Issue #222）。
     * 装備中の武器（0）または防具（1）のみ対象。未装備または両方すでに下限（-5）なら -1 を返す。
     * 両方対象可能な場合、直前に貼られた部位（lastDegradedSlot）を除外して連続直撃を緩和する。
     */
    public static int selectDegradeSlot(Item equippedWeapon, Item equippedArmor,
                                        int lastDegradedSlot, Random rng) {
        boolean canWeapon = equippedWeapon != null && equippedWeapon.enhanceLevel > MIN_ENHANCE;
        boolean canArmor = equippedArmor != null && equippedArmor.enhanceLevel > MIN_ENHANCE;
        if (!canWeapon && !canArmor) {
            return -1;
        }
        if (canWeapon && canArmor) {
            if (lastDegradedSlot == 0) {
                return 1;
            }
            if (lastDegradedSlot == 1) {
                return 0;
            }
            return (rng != null && rng.nextBoolean()) ? 1 : 0;
        }
        return canWeapon ? 0 : 1;
    }

    /** 実効の回復量（Rから算出。Issue #222 で消耗品への割引シール影響を廃止）。 */
    public int effectiveHeal() {
        return kind.heal > 0 ? healFromRarity(kind.rarity) : 0;
    }

    /** 実効のドーパミン回復量（Issue #222 で消耗品への割引シール影響を廃止）。 */
    public int effectiveDopamine() {
        return kind.dopamine;
    }

    /** 実効の攻撃力ボーナス（Rから算出 × 割合方式強化、最低±1保証、下限0。Issue #222）。
     * 2回攻撃武器の62.5%係数は武器ボーナス単体ではなく、WeaponCombat.perHitAttack で
     * 1打の攻撃力全体へ適用する（Issue #203）。 */
    public int effectiveAttackBonus() {
        int base = kind.type == Type.WEAPON
                ? weaponAttackFromRarity(kind.rarity) : kind.attackBonus;
        return kind.type == Type.WEAPON ? applyEnhanceRatio(base, enhanceLevel) : Math.max(0, base);
    }

    /** 実効の防御力ボーナス（Rから算出 × 割合方式強化、最低±1保証、下限0。Issue #222）。 */
    public int effectiveDefenseBonus() {
        int base = kind.type == Type.ARMOR
                ? armorDefenseFromRarity(kind.rarity) : kind.defenseBonus;
        return kind.type == Type.ARMOR ? applyEnhanceRatio(base, enhanceLevel) : Math.max(0, base);
    }

    // ---- レアリティ値からの効果算出（仮計算式、2026-12-13決定） ----
    // 既存アイテムの R は現行効果と同等になるよう割り当てた：
    // 武器 傘R0=+2 … ダンベルR80=+12、防具 エプロンR0=+1 … プロテクターR72=+7、
    // 回復 ドリンクR5=10 … スイーツR20=25。

    /** 武器の攻撃力ボーナス = 2 + R/8。 */
    public static int weaponAttackFromRarity(int rarity) {
        return 2 + rarity / 8;
    }

    /** 防具の防御力ボーナス = 1 + R/12。 */
    public static int armorDefenseFromRarity(int rarity) {
        return 1 + rarity / 12;
    }

    /** 回復量 = 5 + R。 */
    public static int healFromRarity(int rarity) {
        return 5 + rarity;
    }

    /** 割合ダメージ（最大HPに対する%）= 10 + R×0.4（R0で10%、R100で50%）。 */
    public static double percentDamageFromRarity(int rarity) {
        return 10.0 + rarity * 0.4;
    }

    /** 固定ダメージ = 10 + R×0.4（R0で10、R100で50）。 */
    public static int fixedDamageFromRarity(int rarity) {
        return (int) Math.round(10.0 + rarity * 0.4);
    }

    /** 特殊武器の発動率（0〜1）= (10 + R×0.3)%。 */
    public static double procChanceFromRarity(int rarity) {
        return (10.0 + rarity * 0.3) / 100.0;
    }

    /** 特殊武器の追加固定ダメージ = 5 + R×0.25
     * （2026-12-14調整。スタンガンR48で17、期待値+4.1/手となり
     * ダンベル+12と並ぶ。高防御の相手には防御無視分が効く）。 */
    public static int procFixedDamageFromRarity(int rarity) {
        return (int) Math.round(5.0 + rarity * 0.25);
    }

    /** フロア出現の R 上限 = min(100, 16 + 階数×1.2)。
     * 1Fで17、10Fで28、30Fで50（打ち上げ花火が30Fボス前に出る）、
     * 50Fで76、70Fで100。
     * フロアアイテム生成と敵ドロップの両方に適用する。 */
    public static double rarityCapForFloor(int floor) {
        return Math.min(100.0, 16.0 + floor * 1.2);
    }

    /** その階で出現できるか（出始める階と R 上限の両方）。 */
    public static boolean canAppearOnFloor(Kind kind, int floor) {
        return floor >= kind.minFloor && kind.rarity <= rarityCapForFloor(floor);
    }

    /** 敵ドロップ率 = max(2%, 15% × (1 - R/100))。Rが高いほど落ちにくい。 */
    public static double dropChanceForRarity(int rarity) {
        return Math.max(0.02, 0.15 * (1.0 - rarity / 100.0));
    }

    /** ランダムな種類を1つ選ぶ（1F用。pickKind(random, 1) と同じ）。 */
    public static Kind pickKind(Random random) {
        return pickKind(random, 1);
    }

    /** ランダムな種類を1つ選ぶ（フロアアイテム生成用）。
     * Issue #200 で研磨剤を廃止し、元の5%枠を武器・防具へ均等再配分した：
     * 回復35%・投擲10%・状態異常15%・割合ダメージ5%・固定ダメージ5%・武器15%・防具15%。
     * 各枠の中では、その階で出現できる（minFloor と R 上限）種類から
     * R が高いほど出にくい重み（101-R）で選ぶ。枠に候補がなければ
     * ドリンクにフォールバックする。 */
    public static Kind pickKind(Random random, int floor) {
        double r = random.nextDouble();
        if (r < FLOOR_PICK_DRINK_MAX) return pickWithinCap(random, floor, Kind.DRINK);
        if (r < FLOOR_PICK_ONIGIRI_MAX) return pickWithinCap(random, floor, Kind.ONIGIRI);
        if (r < FLOOR_PICK_HAMBURGER_MAX) return pickWithinCap(random, floor, Kind.HAMBURGER);
        if (r < FLOOR_PICK_SWEETS_MAX) return pickWithinCap(random, floor, Kind.SWEETS);
        if (r < FLOOR_PICK_ENERGY_DRINK_MAX) return pickWithinCap(random, floor, Kind.ENERGY_DRINK);
        if (r < 0.45) return pickThrownKind(random, floor);
        if (r < 0.60) return pickStatusKind(random, floor);
        if (r < 0.65) return pickPercentKind(random, floor);
        if (r < 0.70) return pickFixedKind(random, floor);
        if (r < 0.85) return pickFromTier(random, floor, Type.WEAPON);
        return pickFromTier(random, floor, Type.ARMOR);
    }

    /** 単独枠のアイテム。その階の R 上限を超える場合はドリンクに差し替える
     * （序盤で高Rの消耗品が出ないようにするため）。 */
    private static Kind pickWithinCap(Random random, int floor, Kind kind) {
        if (canAppearOnFloor(kind, floor)) {
            return kind;
        }
        // フォールバックはドリンク／おにぎりに分散させる。
        return random.nextBoolean() ? Kind.DRINK : Kind.ONIGIRI;
    }

    /** その階で出現する敵カテゴリに特効が合う武器のドロップ重み倍率上限（Issue #199）。 */
    public static final double FLOOR_SLAYER_DROP_WEIGHT_MULT = 2.0;

    /**
     * 武器ドロップ抽選時の重み（Issue #199）。
     * 基本重み (101 - R) に、その階の敵カテゴリへ刺さる特効武器は ×2.0 の重み付けを行う。
     */
    public static double weaponDropWeight(Kind kind, int floor) {
        double base = 101 - kind.rarity;
        Enemy.Category slayerCat = kind.innateSlayerCategory();
        if (slayerCat != null && Enemy.isCategoryPresentOnFloor(slayerCat, floor)) {
            return base * FLOOR_SLAYER_DROP_WEIGHT_MULT;
        }
        return base;
    }

    /** 指定した系統のうち、その階で出現できる種類から R 重み付きで1つ選ぶ。 */
    private static Kind pickFromTier(Random random, int floor, Type type) {
        List<Kind> candidates = new ArrayList<Kind>();
        for (Kind k : Kind.values()) {
            if (k.type == type && canAppearOnFloor(k, floor)) {
                candidates.add(k);
            }
        }
        if (candidates.isEmpty()) {
            return type == Type.WEAPON ? Kind.UMBRELLA : Kind.APRON;
        }
        if (type == Type.WEAPON) {
            double total = 0.0;
            for (int i = 0; i < candidates.size(); i++) {
                total += weaponDropWeight(candidates.get(i), floor);
            }
            double pick = random.nextDouble() * total;
            for (int i = 0; i < candidates.size(); i++) {
                Kind k = candidates.get(i);
                pick -= weaponDropWeight(k, floor);
                if (pick < 0) {
                    return k;
                }
            }
            return candidates.get(candidates.size() - 1);
        }
        return pickWeightedByRarity(random, candidates);
    }

    /** R が高いほど出にくい重み（101-R）で1つ選ぶ。 */
    private static Kind pickWeightedByRarity(Random random,
                                              java.util.List<Kind> candidates) {
        double total = 0;
        for (Kind k : candidates) {
            total += 101 - k.rarity;
        }
        double pick = random.nextDouble() * total;
        for (Kind k : candidates) {
            pick -= 101 - k.rarity;
            if (pick < 0) {
                return k;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    /** 投擲系・転がる系の遠隔武器から選ぶ（2026-12-15決定）。
     * 枠の中の重みはダーツ40・ビー玉25・乾電池20・ゴルフボール12・
     * ボーリング玉3。ボーリング玉は全体でも約0.3%とあまり落ちない。
     * その階で出現できない種類（R上限）は除く。 */
    public static Kind pickThrownKind(Random random, int floor) {
        Kind[] kinds = {Kind.DARTS, Kind.MARBLE, Kind.BATTERY,
                Kind.GOLF_BALL, Kind.BOWLING_BALL};
        double[] weights = {40, 25, 20, 12, 3};
        double total = 0;
        for (int i = 0; i < kinds.length; i++) {
            if (canAppearOnFloor(kinds[i], floor)) {
                total += weights[i];
            }
        }
        if (total <= 0) {
            return Kind.DARTS;
        }
        double pick = random.nextDouble() * total;
        for (int i = 0; i < kinds.length; i++) {
            if (!canAppearOnFloor(kinds[i], floor)) {
                continue;
            }
            pick -= weights[i];
            if (pick < 0) {
                return kinds[i];
            }
        }
        return Kind.DARTS;
    }

    /** 状態異常アイテムから、その階で出現できるものを R 重み付きで選ぶ。
     * 状態異常は並列の種類なので、候補が少ない序盤は枠自体を候補数に
     * 比例して絞る（痴漢ブザーだけが15%出るのを防ぐ）。 */
    public static Kind pickStatusKind(Random random, int floor) {
        Kind[] kinds = {Kind.BUZZER, Kind.TEAR_SPRAY, Kind.BEAR_SPRAY,
                Kind.AROMA, Kind.TAPE, Kind.CAFFEINE};
        int candidates = 0;
        for (Kind k : kinds) {
            if (canAppearOnFloor(k, floor)) {
                candidates++;
            }
        }
        if (candidates == 0 || random.nextDouble() >= (double) candidates / kinds.length) {
            return random.nextBoolean() ? Kind.DRINK : Kind.ONIGIRI;
        }
        return pickFromList(random, floor, kinds);
    }

    /** 割合ダメージアイテム（花火系）から R 重み付きで選ぶ。 */
    public static Kind pickPercentKind(Random random, int floor) {
        Kind[] kinds = {Kind.SPARKLER, Kind.FIREWORK, Kind.BIG_FIREWORK};
        return pickFromList(random, floor, kinds);
    }

    /** 固定ダメージアイテム（爆竹系）から R 重み付きで選ぶ。 */
    public static Kind pickFixedKind(Random random, int floor) {
        Kind[] kinds = {Kind.CRACKER, Kind.FIRECRACKER, Kind.FIRECRACKER_BUNDLE};
        return pickFromList(random, floor, kinds);
    }

    private static Kind pickFromList(Random random, int floor, Kind[] kinds) {
        java.util.List<Kind> candidates = new java.util.ArrayList<Kind>();
        for (Kind k : kinds) {
            if (canAppearOnFloor(k, floor)) {
                candidates.add(k);
            }
        }
        if (candidates.isEmpty()) {
            return Kind.DRINK;
        }
        return pickWeightedByRarity(random, candidates);
    }

    /** ランダムな消耗品を1つ選ぶ（汎用。R 上限を適用する。Issue #200/#290 で再配分）。 */
    public static Kind pickConsumableKind(Random random, int floor) {
        double r = random.nextDouble();
        if (r < CONSUMABLE_PICK_DRINK_MAX) return Kind.DRINK;
        if (r < CONSUMABLE_PICK_ONIGIRI_MAX) return pickWithinCap(random, floor, Kind.ONIGIRI);
        if (r < CONSUMABLE_PICK_HAMBURGER_MAX) return pickWithinCap(random, floor, Kind.HAMBURGER);
        if (r < CONSUMABLE_PICK_SWEETS_MAX) return pickWithinCap(random, floor, Kind.SWEETS);
        if (r < CONSUMABLE_PICK_ENERGY_DRINK_MAX) return pickWithinCap(random, floor, Kind.ENERGY_DRINK);
        return pickStatusKind(random, floor);
    }

    /**
     * 敵種ごとの関連ドロップアイテム（2026-12-13決定）。
     * 「あの敵を狙って倒す」動機を作るため、敵の素性に合うアイテムを割り当てる。
     * ドロップ率は dropChanceForRarity（R で決まる）、出現は R 上限も適用する。
     * ボスは確定ドロップが別にあるため、ここは通常モブ中心（ボス種も念のため定義）。
     */
    public static Kind relatedDropKind(Enemy.Kind enemyKind) {
        switch (enemyKind) {
            case DOPAKID_MALE: return Kind.DRINK;
            case DOPAKID_FEMALE: return Kind.SWEETS;
            case GUARD_YOUNG: return Kind.BUZZER;
            case GUARD_OLD: return Kind.ONIGIRI;
            case VOYEUR: return Kind.TEAR_SPRAY;
            case GROPER: return Kind.BUZZER;
            case PICKPOCKET: return Kind.SWEETS;
            case COMPLAINER: return Kind.HAMBURGER;
            case NUISANCE_STREAMER: return Kind.CAFFEINE;
            case SHOPLIFTER: return Kind.DARTS;
            case CHARISMATIC_CLERK: return Kind.SWEETS;
            case DISCOUNT_CLERK: return Kind.DRINK;
            case ARCADE_CLERK: return Kind.MEDAL;
            case SLACKING_CLERK: return Kind.AROMA;
            case MEDDLESOME_CLERK: return Kind.TAPE;
            case CLEANER: return Kind.TAPE;
            case BEAR_MASCOT: return Kind.BEAR_SPRAY;
            case RABBIT_MASCOT: return Kind.ONIGIRI;
            case MOUSE_MASCOT: return Kind.SWEETS;
            case SENTAI_HERO: return Kind.DRINK;
            case SENTAI_VILLAIN: return Kind.CRACKER;
            case ESCAPED_DOG: return Kind.HAMBURGER;
            case ESCAPED_BIRD: return Kind.DARTS;
            case ESCAPED_SNAKE: return Kind.TEAR_SPRAY;
            case MOUSE_UMA: return Kind.CAFFEINE;
            case REAL_VILLAIN: return Kind.BEAR_SPRAY;
            case DISTORTED_HERO: return Kind.FIRECRACKER;
            case DISTORTED_CUSTOMER: return Kind.DRINK;
            case DISTORTED_SHOPLIFTER: return Kind.DARTS;
            case DISTORTED_GUARD: return Kind.BUZZER;
            case DISTORTED_CLEANER: return Kind.TAPE;
            case DISTORTED_COMPLAINER: return Kind.HAMBURGER;
            case DISTORTED_DOPAKID_RED: return Kind.CAFFEINE;
            case DISTORTED_DOPAKID_BLACK: return Kind.CAFFEINE;
            case KAPPA: return Kind.DRINK;
            case MOTHMAN: return Kind.CAFFEINE;
            case JIANGSHI: return Kind.TAPE;
            case ZOMBIE: return Kind.ONIGIRI;
            case BASILISK: return Kind.TEAR_SPRAY;
            case COCKATRICE: return Kind.DARTS;
            case TENGU: return Kind.FIRECRACKER;
            case BIGFOOT: return Kind.HAMBURGER;
            case CHUPACABRA: return Kind.DRINK;
            case LESSER_ANGEL: return Kind.SPARKLER;
            case VAMPIRE: return Kind.SWEETS;
            case CERBERUS: return Kind.FIREWORK;
            case KIRIN: return Kind.FIREWORK;
            case ANGEL: return Kind.SPARKLER;
            case PART_TIME_WORKER: return Kind.HAMBURGER;
            case PART_TIMER: return Kind.HAMBURGER;
            case EMPLOYEE: return Kind.CAFFEINE;
            case ELITE_EMPLOYEE: return Kind.CAFFEINE;
            case SHIFT_LEADER: return Kind.CAFFEINE;
            case ASSISTANT_MANAGER: return Kind.SWEETS;
            case MANAGER: return Kind.SWEETS;
            case GIANT_MASCOT: return Kind.BEAR_SPRAY;
            case ARCHANGEL: return Kind.BIG_FIREWORK;
            case MAD_PART_TIMER: return Kind.TAPE;
            case MAD_SHIFT_LEADER: return Kind.BUZZER;
            case MAD_ELITE_EMPLOYEE: return Kind.CAFFEINE;
            case MAD_ASSISTANT_MANAGER: return Kind.FIRECRACKER;
            case MAD_MANAGER: return Kind.FIREWORK;
            default: return Kind.DRINK;
        }
    }
}
