package com.nutomu.dopaminemall;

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
 */
public class Item {
    /** 武器の強化の上限（研磨剤で1つの武器につき最大+3）。 */
    public static final int MAX_ENHANCE = 3;

    /** アイテムの系統。 */
    public enum Type {
        CONSUMABLE, WEAPON, ARMOR, ARROW
    }

    /** アイテムの種類。 */
    public enum Kind {
        /** ドリンク：HP+10、緑色、記号 '!'。 */
        DRINK("ドリンク", "DRINK", '!', Type.CONSUMABLE, 10, 30, 0, 0, 1, 0.3f, 0.9f, 0.4f),
        /** おにぎり：HP+15、白っぽい色、記号 '!'。 */
        ONIGIRI("おにぎり", "ONIGIRI", '!', Type.CONSUMABLE, 15, 0, 0, 0, 1, 0.95f, 0.9f, 0.7f),
        /** スイーツ：HP+25、ピンク色、記号 '!'。 */
        SWEETS("スイーツ", "SWEETS", '!', Type.CONSUMABLE, 25, 20, 0, 0, 1, 1.0f, 0.6f, 0.8f),
        /** 研磨剤：装備中の武器を+1強化する（最大+3）。水色、記号 '!'。 */
        POLISHING_AGENT("研磨剤", "POLISH", '!', Type.CONSUMABLE, 0, 0, 0, 0, 1, 0.6f, 0.85f, 1.0f),
        /** 傘：攻撃+2、茶色、記号 '/'。 */
        UMBRELLA("傘", "UMBRELLA", '/', Type.WEAPON, 0, 0, 2, 0, 1, 0.7f, 0.6f, 0.5f),
        /** フライパン：攻撃+4、灰色、記号 '/'。 */
        FRYING_PAN("フライパン", "FRYING PAN", '/', Type.WEAPON, 0, 0, 4, 0, 1, 0.5f, 0.5f, 0.55f),
        /** バット：攻撃+6、木の茶色、記号 '/'。15Fから出る。 */
        BAT("バット", "BAT", '/', Type.WEAPON, 0, 0, 6, 0, 15, 0.6f, 0.45f, 0.25f),
        /** 包丁：攻撃+8、銀色、記号 '/'。30Fから出る。 */
        KITCHEN_KNIFE("包丁", "KNIFE", '/', Type.WEAPON, 0, 0, 8, 0, 30, 0.8f, 0.8f, 0.85f),
        /** ゴルフクラブ：攻撃+10、緑色、記号 '/'。45Fから出る。 */
        GOLF_CLUB("ゴルフクラブ", "GOLF CLUB", '/', Type.WEAPON, 0, 0, 10, 0, 45, 0.35f, 0.55f, 0.35f),
        /** ダンベル：攻撃+12、濃い灰色、記号 '/'。65Fから出る。 */
        DUMBBELL("ダンベル", "DUMBBELL", '/', Type.WEAPON, 0, 0, 12, 0, 65, 0.3f, 0.3f, 0.35f),
        /** エプロン：防御+1、白、記号 ']'。 */
        APRON("エプロン", "APRON", ']', Type.ARMOR, 0, 0, 0, 1, 1, 0.95f, 0.95f, 0.9f),
        /** ジャケット：防御+2、青色、記号 ']'。 */
        JACKET("ジャケット", "JACKET", ']', Type.ARMOR, 0, 0, 0, 2, 1, 0.3f, 0.5f, 0.9f),
        /** コート：防御+3、茶色、記号 ']'。30Fから出る。 */
        COAT("コート", "COAT", ']', Type.ARMOR, 0, 0, 0, 3, 30, 0.5f, 0.4f, 0.3f),
        /** ダウンジャケット：防御+4、白っぽい色、記号 ']'。50Fから出る。 */
        DOWN_JACKET("ダウンジャケット", "DOWN JKT", ']', Type.ARMOR, 0, 0, 0, 4, 50, 0.85f, 0.85f, 0.9f),
        /** ライダースジャケット：防御+5、黒、記号 ']'。60Fから出る。 */
        RIDERS_JACKET("ライダースジャケット", "RIDERS JKT", ']', Type.ARMOR, 0, 0, 0, 5, 60, 0.15f, 0.15f, 0.18f),
        /** レザーコート：防御+6、濃い茶色、記号 ']'。80Fから出る。 */
        LEATHER_COAT("レザーコート", "LEATHER COAT", ']', Type.ARMOR, 0, 0, 0, 6, 80, 0.35f, 0.22f, 0.15f),
        /** プロテクター：防御+7、クリーム色、記号 ']'。89Fから出る。 */
        PROTECTOR("プロテクター", "PROTECTOR", ']', Type.ARMOR, 0, 0, 0, 7, 89, 0.9f, 0.85f, 0.7f),
        /** ダーツ：投げると向いている方向へ直線に10マス飛ぶ。黄色、記号 '-'。
         * 敵に当たるとプレイヤーの攻撃力でダメージ（シレン式）。当たっても外れても消える。 */
        DARTS("ダーツ", "DARTS", '-', Type.ARROW, 0, 0, 0, 0, 1, 1.0f, 0.85f, 0.2f),
        // 状態異常アイテム（2026-12-13決定）。投げて当てると状態異常を付ける。
        // 既存のモールらしい消耗品名を割り当てた。持続は出発点で調整前提。
        /** 痴漢ブザー：投げて当てると麻痺3ターン（大音量で固まる）。 */
        BUZZER("痴漢ブザー", "BUZZER", '-', Type.ARROW, 0, 0, 0, 0, 1, 1.0f, 0.9f, 0.3f,
                StatusEffect.Kind.PARALYSIS, 3, false),
        /** 催涙スプレー：投げて当てると混乱5ターン。 */
        TEAR_SPRAY("催涙スプレー", "TEAR SPRAY", '-', Type.ARROW, 0, 0, 0, 0, 1, 0.7f, 0.9f, 1.0f,
                StatusEffect.Kind.CONFUSION, 5, false),
        /** クマよけスプレー：投げて当てると毒5ターン（唐辛子成分）。 */
        BEAR_SPRAY("クマよけスプレー", "BEAR SPRAY", '-', Type.ARROW, 0, 0, 0, 0, 1, 1.0f, 0.4f, 0.2f,
                StatusEffect.Kind.POISON, 5, false),
        /** 安眠アロマ：投げて当てると睡眠5ターン。 */
        AROMA("安眠アロマ", "AROMA", '-', Type.ARROW, 0, 0, 0, 0, 1, 0.8f, 0.7f, 1.0f,
                StatusEffect.Kind.SLEEP, 5, false),
        /** 粘着テープ：投げて当てると鈍足5ターン。 */
        TAPE("粘着テープ", "TAPE", '-', Type.ARROW, 0, 0, 0, 0, 1, 0.9f, 0.9f, 0.6f,
                StatusEffect.Kind.SLOW, 5, false),
        /** カフェイン錠：使うと自分が倍速5ターン。 */
        CAFFEINE("カフェイン錠", "CAFFEINE", '!', Type.CONSUMABLE, 0, 0, 0, 0, 1, 0.6f, 0.4f, 0.2f,
                StatusEffect.Kind.HASTE, 5, true);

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
        public final float r;
        public final float g;
        public final float b;
        /** 状態異常効果（状態異常アイテムのみ。それ以外は null）。 */
        public final StatusEffect.Kind statusKind;
        /** 状態異常の持続ターン（ボスには半分で効く）。 */
        public final int statusDuration;
        /** 自分に付ける状態異常かどうか（カフェイン錠）。false なら投げて敵に付ける。 */
        public final boolean statusSelf;

        Kind(String japaneseName, String displayName, char symbol, Type type,
             int heal, int dopamine, int attackBonus, int defenseBonus, int minFloor,
             float r, float g, float b) {
            this.japaneseName = japaneseName;
            this.displayName = displayName;
            this.symbol = symbol;
            this.type = type;
            this.heal = heal;
            this.dopamine = dopamine;
            this.attackBonus = attackBonus;
            this.defenseBonus = defenseBonus;
            this.minFloor = minFloor;
            this.r = r;
            this.g = g;
            this.b = b;
            this.statusKind = null;
            this.statusDuration = 0;
            this.statusSelf = false;
        }

        Kind(String japaneseName, String displayName, char symbol, Type type,
             int heal, int dopamine, int attackBonus, int defenseBonus, int minFloor,
             float r, float g, float b,
             StatusEffect.Kind statusKind, int statusDuration, boolean statusSelf) {
            this.japaneseName = japaneseName;
            this.displayName = displayName;
            this.symbol = symbol;
            this.type = type;
            this.heal = heal;
            this.dopamine = dopamine;
            this.attackBonus = attackBonus;
            this.defenseBonus = defenseBonus;
            this.minFloor = minFloor;
            this.r = r;
            this.g = g;
            this.b = b;
            this.statusKind = statusKind;
            this.statusDuration = statusDuration;
            this.statusSelf = statusSelf;
        }

        /** 現在の言語での表示名。 */
        public String label() {
            return Localization.isJapanese() ? japaneseName : displayName;
        }
    }

    public final Kind kind;
    public int x;
    public int y;
    /** 割引シール付きかどうか（割引シールを貼る店員の特殊行動で付く）。
     * 付いていると効果が弱くなる：消耗品は回復量が半分、武器・防具は
     * ボーナスが1減る（最低0）。シールは剥がせない。 */
    public boolean discounted = false;
    /** 研磨剤による武器の強化回数（0〜MAX_ENHANCE）。武器以外では使わない。
     * 強化はアイテム自体に付くので、盗まれて返ってきても残る。 */
    public int enhanceLevel = 0;

    public Item(Kind kind, int x, int y) {
        this.kind = kind;
        this.x = x;
        this.y = y;
    }

    /** 実効の回復量（割引シール付きなら半分）。 */
    public int effectiveHeal() {
        return discounted ? kind.heal / 2 : kind.heal;
    }

    /** 実効のドーパミン回復量（割引シール付きなら半分）。 */
    public int effectiveDopamine() {
        return discounted ? kind.dopamine / 2 : kind.dopamine;
    }

    /** 実効の攻撃力ボーナス（研磨剤の強化分を含む。割引シール付きなら合計が1減る。最低0）。 */
    public int effectiveAttackBonus() {
        int total = kind.attackBonus + enhanceLevel;
        return discounted ? Math.max(0, total - 1) : total;
    }

    /** 実効の防御力ボーナス（割引シール付きなら1減る。最低0）。 */
    public int effectiveDefenseBonus() {
        return discounted ? Math.max(0, kind.defenseBonus - 1) : kind.defenseBonus;
    }

    /** ランダムな種類を1つ選ぶ（1F用。pickKind(random, 1) と同じ）。 */
    public static Kind pickKind(Random random) {
        return pickKind(random, 1);
    }

    /** ランダムな種類を1つ選ぶ。階層別ドロップ：強い武器・防具は上の階から出る。
     * 全体の割合は回復40%・研磨剤5%・ダーツ10%・状態異常15%・武器15%・防具15%
     * （2026-12-13、状態異常アイテム追加で配分を変更）。
     * 武器・防具の枠の中では、その階で出る種類から均等に選ぶ。 */
    public static Kind pickKind(Random random, int floor) {
        double r = random.nextDouble();
        if (r < 0.18) return Kind.DRINK;
        if (r < 0.32) return Kind.ONIGIRI;
        if (r < 0.40) return Kind.SWEETS;
        if (r < 0.45) return Kind.POLISHING_AGENT;
        if (r < 0.55) return Kind.DARTS;
        if (r < 0.70) return pickStatusKind(random);
        if (r < 0.85) return pickFromTier(random, floor, Type.WEAPON);
        return pickFromTier(random, floor, Type.ARMOR);
    }

    /** 指定した系統のうち、その階で出る種類から1つ均等に選ぶ。 */
    private static Kind pickFromTier(Random random, int floor, Type type) {
        int count = 0;
        for (Kind k : Kind.values()) {
            if (k.type == type && floor >= k.minFloor) {
                count++;
            }
        }
        int pick = random.nextInt(count);
        for (Kind k : Kind.values()) {
            if (k.type == type && floor >= k.minFloor) {
                if (pick == 0) {
                    return k;
                }
                pick--;
            }
        }
        // 到達しないはず（傘・エプロンは1Fから出る）。念のためのフォールバック。
        return type == Type.WEAPON ? Kind.UMBRELLA : Kind.APRON;
    }

    /** 状態異常アイテムからランダムに1つ選ぶ（均等）。 */
    public static Kind pickStatusKind(Random random) {
        Kind[] kinds = {Kind.BUZZER, Kind.TEAR_SPRAY, Kind.BEAR_SPRAY,
                Kind.AROMA, Kind.TAPE, Kind.CAFFEINE};
        return kinds[random.nextInt(kinds.length)];
    }

    /** ランダムな消耗品を1つ選ぶ（敵のドロップ用。ドリンク30%・おにぎり25%・
     * スイーツ20%・研磨剤10%・状態異常15%）。 */
    public static Kind pickConsumableKind(Random random) {
        double r = random.nextDouble();
        if (r < 0.30) return Kind.DRINK;
        if (r < 0.55) return Kind.ONIGIRI;
        if (r < 0.75) return Kind.SWEETS;
        if (r < 0.85) return Kind.POLISHING_AGENT;
        return pickStatusKind(random);
    }
}
