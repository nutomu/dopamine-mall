package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;

/**
 * 状態異常（バフ・デバフ共通定義。2026-12-13決定）。
 * 主人公にも敵にも同じ仕組みで付加できる。
 * 攻撃力・防御力の変化はドーパミンシステムのみで扱い、
 * 数値補正系のバフは入れない（シレン・トルネコに倣う）。
 * 効果の強さ・持続ターンは出発点で、
 * テストプレイ／シミュレーションで調整する前提。
 */
public final class StatusEffect {
    /** 状態異常の種類。 */
    public enum Kind {
        /** 睡眠：数ターン動けない。攻撃を受けると起きる。 */
        SLEEP("睡眠", "Sleep", 5, false),
        /** 麻痺：数ターン動けない。攻撃を受けても起きない。 */
        PARALYSIS("麻痺", "Paralysis", 3, false),
        /** 混乱：ランダムに移動・攻撃する。 */
        CONFUSION("混乱", "Confusion", 5, false),
        /** 毒：ターンごとに最大HPの2%（最低1）のダメージ。 */
        POISON("毒", "Poison", 5, false),
        /** 倍速：2回行動できる。 */
        HASTE("倍速", "Haste", 5, true),
        /** 鈍足：隔ターン行動になる。 */
        SLOW("鈍足", "Slow", 5, false);

        public final String japaneseName;
        public final String englishName;
        /** 標準の持続ターン（出発点。ボスには半分で効く）。 */
        public final int defaultDuration;
        /** 有利な効果（バフ）かどうか。 */
        public final boolean beneficial;

        Kind(String japaneseName, String englishName, int defaultDuration,
             boolean beneficial) {
            this.japaneseName = japaneseName;
            this.englishName = englishName;
            this.defaultDuration = defaultDuration;
            this.beneficial = beneficial;
        }

        /** 現在の言語での表示名。 */
        public String label() {
            return Localization.isJapanese() ? japaneseName : englishName;
        }
    }

    /** {@link Kind#values()} の静的キャッシュ（毎フレームの配列確保回避用、外部への直接公開なし）。 */
    static final Kind[] KINDS = Kind.values();

    /** 毒の1ターンあたりダメージ割合（最大HP比。出発点）。 */
    public static final double POISON_FRACTION_PER_TURN = 0.02;

    /** 毒の1ターンあたりダメージ（最大HPの2%、最低1）。 */
    public static int poisonDamage(int maxHp) {
        return Math.max(1, (int) Math.round(maxHp * POISON_FRACTION_PER_TURN));
    }

    private StatusEffect() {
    }

    /**
     * 1体分の状態異常の保持（主人公・敵共通）。
     * 種類ごとに残りターンを持ち、重ね掛けは長い方を取る。
     * 倍速と鈍足は同時には付かず、後から付いた方が上書きする。
     */
    public static final class Holder {
        private final int[] remaining = new int[KINDS.length];
        /** 鈍足・倍速の隔ターン判定用トグル。 */
        private boolean speedToggle = false;
        private String cachedSummary = "";
        private boolean cachedJapanese = Localization.isJapanese();
        private boolean summaryDirty = false;

        /** 状態異常を付ける。boss なら持続は半分（最低1ターン）。 */
        public void apply(Kind kind, int duration, boolean boss) {
            int d = boss ? Math.max(1, duration / 2) : Math.max(1, duration);
            if (kind == Kind.HASTE) {
                if (remaining[Kind.SLOW.ordinal()] != 0) {
                    remaining[Kind.SLOW.ordinal()] = 0;
                    summaryDirty = true;
                }
                speedToggle = false;
            } else if (kind == Kind.SLOW) {
                if (remaining[Kind.HASTE.ordinal()] != 0) {
                    remaining[Kind.HASTE.ordinal()] = 0;
                    summaryDirty = true;
                }
                if (!has(Kind.SLOW)) {
                    speedToggle = false;
                }
            }
            int idx = kind.ordinal();
            int next = Math.max(remaining[idx], d);
            if (next != remaining[idx]) {
                remaining[idx] = next;
                summaryDirty = true;
            }
        }

        /** その状態異常が付いているか。 */
        public boolean has(Kind kind) {
            return remaining[kind.ordinal()] > 0;
        }

        /** 残りターン（付いていなければ0）。 */
        public int remaining(Kind kind) {
            return remaining[kind.ordinal()];
        }

        /** その状態異常を消す（睡眠が攻撃で解ける等）。 */
        public void clear(Kind kind) {
            int idx = kind.ordinal();
            if (remaining[idx] != 0) {
                remaining[idx] = 0;
                summaryDirty = true;
            }
            if (kind == Kind.SLOW) {
                speedToggle = false;
            }
        }

        /** 全ての状態異常を消す（リスタート時等）。 */
        public void clearAll() {
            for (int i = 0; i < remaining.length; i++) {
                if (remaining[i] != 0) {
                    remaining[i] = 0;
                    summaryDirty = true;
                }
            }
            speedToggle = false;
        }

        /** 何か状態異常が付いているか。 */
        public boolean any() {
            for (int r : remaining) {
                if (r > 0) {
                    return true;
                }
            }
            return false;
        }

        /** 行動不能か（睡眠・麻痺）。 */
        public boolean incapacitated() {
            return has(Kind.SLEEP) || has(Kind.PARALYSIS);
        }

        /**
         * 速度による行動可否を1回分判定する。
         * 鈍足なら隔ターンで false、倍速・通常なら true。
         * 倍速の2回行動は呼び出し側で回数を増やして扱う。
         */
        public boolean consumeSpeedTurn() {
            if (!has(Kind.SLOW)) {
                return true;
            }
            speedToggle = !speedToggle;
            return speedToggle;
        }

        /** 1ターン分の行動回数（倍速なら2、それ以外は1）。 */
        public int actionsPerTurn() {
            return has(Kind.HASTE) ? 2 : 1;
        }

        /**
         * 1ターン経過させる。切れた状態異常のリストを返す
         * （メッセージ表示用）。
         */
        public List<Kind> tick() {
            List<Kind> expired = new ArrayList<Kind>();
            for (int i = 0; i < KINDS.length; i++) {
                Kind kind = KINDS[i];
                if (remaining[i] > 0) {
                    remaining[i]--;
                    summaryDirty = true;
                    if (remaining[i] == 0) {
                        expired.add(kind);
                        if (kind == Kind.SLOW) {
                            speedToggle = false;
                        }
                    }
                }
            }
            return expired;
        }

        /** 表示用サマリ（例：「睡眠3 麻痺2」。何もなければ空文字）。 */
        public String summary() {
            boolean jp = Localization.isJapanese();
            if (!summaryDirty && jp == cachedJapanese) {
                return cachedSummary;
            }
            StringBuilder sb = null;
            for (int i = 0; i < KINDS.length; i++) {
                int r = remaining[i];
                if (r > 0) {
                    if (sb == null) {
                        sb = new StringBuilder();
                    } else {
                        sb.append(' ');
                    }
                    sb.append(KINDS[i].label()).append(r);
                }
            }
            cachedSummary = (sb == null) ? "" : sb.toString();
            cachedJapanese = jp;
            summaryDirty = false;
            return cachedSummary;
        }
    }
}
