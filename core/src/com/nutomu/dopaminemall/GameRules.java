package com.nutomu.dopaminemall;

import java.util.Random;

/**
 * プレイヤーの成長・ドーパミン補正・攻撃／防御計算・回転床の方向変換など、
 * 画面描画（OpenGL）に依存しない純粋なゲームルール計算を集約するクラス（Issue #56）。
 * GWT(HTML5) ビルド互換の標準 Java 構文のみを使用する。
 */
final class GameRules {

    private GameRules() {
    }

    /** レベル L に到達するのに必要な累計経験値（8×L²）。 */
    static int expForLevel(int level) {
        return MallScreen.EXP_FACTOR * level * level;
    }

    /** 指定レベルでの最大HP（50＋5×(レベル−1)）。 */
    static int playerMaxHp(int playerLevel) {
        return MallScreen.PLAYER_BASE_MAX_HP + MallScreen.HP_PER_LEVEL * (playerLevel - 1);
    }

    /** レベルによる攻撃力ボーナス（4レベルごとに+1。Lv52で+13）。 */
    static int levelAttackBonus(int playerLevel) {
        return playerLevel / MallScreen.ATK_LEVEL_INTERVAL;
    }

    /** レベルによる防御力ボーナス（10レベルごとに+1。Lv52で+5）。 */
    static int levelDefenseBonus(int playerLevel) {
        return playerLevel / MallScreen.DEF_LEVEL_INTERVAL;
    }

    /** ドーパミン100%超えの補正率（%）。100%以下は0、100%超〜149%は10、
     * 150〜199%は20、200%は30。攻撃力に＋、防御力に−で効く。 */
    static int dopamineBoostPercent(float dopamine) {
        if (dopamine >= MallScreen.DOPAMINE_MAX) {
            return 30;
        }
        if (dopamine >= 150f) {
            return 20;
        }
        if (dopamine > 100f) {
            return 10;
        }
        return 0;
    }

    // ---- ドーパミン100%超の指数自然減少カーブ（Issue #263・3人合意） ----
    // 100%以下は基本減少率（1.0x）を維持し、100%超〜200%は
    // 1 + k * (exp(a * x) - 1) / (exp(a) - 1)（x = (dp - 100) / 100）で倍率を上げる。
    // 実プレイ後のチューニングはここの定数のみで調整できる。
    /** 指数減少が始まるドーパミンしきい値（%）。 */
    static final float DOPAMINE_OVERFLOW_DECAY_THRESHOLD = 100f;
    /** 指数カーブの急峻さ係数 a（大きいほど180〜200%帯で急に増える）。 */
    static final double DOPAMINE_OVERFLOW_DECAY_CURVE = 3.5;
    /** 200%到達時の追加倍率 k（1.0 + k = 5.0倍）。 */
    static final double DOPAMINE_OVERFLOW_DECAY_MAX_EXTRA = 4.0;
    private static final double DOPAMINE_OVERFLOW_DECAY_DENOM =
            Math.exp(DOPAMINE_OVERFLOW_DECAY_CURVE) - 1.0;

    /** 現在のドーパミン量に対する自然減少倍率（100%以下は1.0倍、200%で5.0倍）。 */
    static float dopamineDecayMultiplier(float dopamine) {
        if (dopamine <= DOPAMINE_OVERFLOW_DECAY_THRESHOLD) {
            return 1f;
        }
        double span = MallScreen.DOPAMINE_MAX - DOPAMINE_OVERFLOW_DECAY_THRESHOLD;
        double x = (dopamine - DOPAMINE_OVERFLOW_DECAY_THRESHOLD) / span;
        if (x > 1.0) {
            x = 1.0;
        }
        double factor = (Math.exp(DOPAMINE_OVERFLOW_DECAY_CURVE * x) - 1.0)
                / DOPAMINE_OVERFLOW_DECAY_DENOM;
        return (float) (1.0 + DOPAMINE_OVERFLOW_DECAY_MAX_EXTRA * factor);
    }

    /** 現在のドーパミン量に対する1ターンあたりの自然減少量（%）。 */
    static float dopamineDecayPerTurn(float dopamine) {
        return MallScreen.DOPAMINE_DECAY_PER_TURN * dopamineDecayMultiplier(dopamine);
    }

    /** ドーパミン加算後の値を 0〜最大値に収める。 */
    static float clampDopamine(float current, float delta) {
        return Math.max(0f, Math.min(MallScreen.DOPAMINE_MAX, current + delta));
    }

    /** 現在のドーパミン量に対応する低下警告の段階（0〜3）。 */
    static int dopamineWarningStage(float dopamine) {
        if (dopamine <= 5f) {
            return 3;
        }
        if (dopamine <= 10f) {
            return 2;
        }
        if (dopamine <= MallScreen.DOPAMINE_LOW_THRESHOLD) {
            return 1;
        }
        return 0;
    }

    /** ドーパミン補正・攻撃力アップ付与効果込みの攻撃力（小数）。デバッグ上書き中は上書き値をそのまま使う。 */
    static float playerAttackEffective(int baseAttack, int playerLevel,
                                       Item equippedWeapon, float dopamine,
                                       Integer debugAttackOverride) {
        if (debugAttackOverride != null) {
            return debugAttackOverride.intValue();
        }
        int base = baseAttack + levelAttackBonus(playerLevel)
                + (equippedWeapon != null ? equippedWeapon.effectiveAttackBonus() : 0);
        int atkUpPct = equippedWeapon != null ? equippedWeapon.attackUpPercent() : 0;
        float afterEffect = atkUpPct > 0 ? base * (1f + atkUpPct / 100f) : base;
        return afterEffect * (1f + dopamineBoostPercent(dopamine) / 100f);
    }

    /** ドーパミン補正込みの防御力（小数、最低0）。デバッグ上書き中は上書き値をそのまま使う。 */
    static float playerDefenseEffective(int baseDefense, int playerLevel,
                                        Item equippedArmor, float dopamine,
                                        Integer debugDefenseOverride) {
        if (debugDefenseOverride != null) {
            return debugDefenseOverride.intValue();
        }
        int base = baseDefense + levelDefenseBonus(playerLevel)
                + (equippedArmor != null ? equippedArmor.effectiveDefenseBonus() : 0);
        return Math.max(0f, base * (1f - dopamineBoostPercent(dopamine) / 100f));
    }

    /** 強さの内訳表示（Issue #511）で使う、計算順を保持した不変スナップショット。 */
    static final class StatusBreakdown {
        final int baseAttack;
        final int levelAttackBonus;
        final int weaponAttackBonus;
        final int weaponEnhancePercent;
        final int attackSubtotal;
        final int attackUpPercent;
        final float attackAfterEffect;
        final int baseDefense;
        final int levelDefenseBonus;
        final int armorDefenseBonus;
        final int armorEnhancePercent;
        final int defenseSubtotal;
        final int dopamineBoostPercent;
        final float attackAfterDopamine;
        final float defenseAfterDopamine;
        final boolean doubleAttack;
        final double perHitAttack;
        final boolean debugAttackOverridden;
        final boolean debugDefenseOverridden;
        final String finalAttackDisplay;
        final String finalDefenseDisplay;
        /** 加算内訳（Issue #524）：合計 == 身体能力 + 武器/防具 + 補正行（最後の補正行で丸め差分を吸収）。 */
        final int attackBody;
        final int attackWeapon;
        final int attackUpDelta;
        final int attackDpDelta;
        final int attackBuffDelta;
        final int attackTotalRounded;
        final int defenseBody;
        final int defenseArmor;
        final int defenseDpDelta;
        final int defenseBuffDelta;
        final int defenseTotalRounded;

        StatusBreakdown(int baseAttack, int levelAttackBonus,
                        int weaponAttackBonus, int weaponEnhancePercent,
                        int attackSubtotal,
                        int attackUpPercent, float attackAfterEffect,
                        int baseDefense, int levelDefenseBonus,
                        int armorDefenseBonus, int armorEnhancePercent,
                        int defenseSubtotal,
                        int dopamineBoostPercent,
                        float attackAfterDopamine, float defenseAfterDopamine,
                        boolean doubleAttack, double perHitAttack,
                        boolean debugAttackOverridden, boolean debugDefenseOverridden,
                        String finalAttackDisplay, String finalDefenseDisplay,
                        int attackUpDelta, int attackDpDelta, int attackBuffDelta,
                        int attackTotalRounded,
                        int defenseDpDelta, int defenseBuffDelta,
                        int defenseTotalRounded) {
            this.baseAttack = baseAttack;
            this.levelAttackBonus = levelAttackBonus;
            this.weaponAttackBonus = weaponAttackBonus;
            this.weaponEnhancePercent = weaponEnhancePercent;
            this.attackSubtotal = attackSubtotal;
            this.attackUpPercent = attackUpPercent;
            this.attackAfterEffect = attackAfterEffect;
            this.baseDefense = baseDefense;
            this.levelDefenseBonus = levelDefenseBonus;
            this.armorDefenseBonus = armorDefenseBonus;
            this.armorEnhancePercent = armorEnhancePercent;
            this.defenseSubtotal = defenseSubtotal;
            this.dopamineBoostPercent = dopamineBoostPercent;
            this.attackAfterDopamine = attackAfterDopamine;
            this.defenseAfterDopamine = defenseAfterDopamine;
            this.doubleAttack = doubleAttack;
            this.perHitAttack = perHitAttack;
            this.debugAttackOverridden = debugAttackOverridden;
            this.debugDefenseOverridden = debugDefenseOverridden;
            this.finalAttackDisplay = finalAttackDisplay;
            this.finalDefenseDisplay = finalDefenseDisplay;
            this.attackBody = baseAttack + levelAttackBonus;
            this.attackWeapon = weaponAttackBonus;
            this.attackUpDelta = attackUpDelta;
            this.attackDpDelta = attackDpDelta;
            this.attackBuffDelta = attackBuffDelta;
            this.attackTotalRounded = attackTotalRounded;
            this.defenseBody = baseDefense + levelDefenseBonus;
            this.defenseArmor = armorDefenseBonus;
            this.defenseDpDelta = defenseDpDelta;
            this.defenseBuffDelta = defenseBuffDelta;
            this.defenseTotalRounded = defenseTotalRounded;
        }
    }

    /**
     * 攻撃・防御の内訳を既存計算関数から一括生成する（Issue #511 / #524）。
     * 最終表示文字列は左HUD（{@link MallHudRenderer#formatAttackDisplay} / {@code Math.round}）と同一規則で揃える。
     * 加算内訳の合計は {@code Math.round(finalEff)} に一致させ、端数が出る最後の補正行で差分を吸収する。
     */
    static StatusBreakdown computeStatusBreakdown(int baseAttack, int baseDefense,
                                                  int playerLevel,
                                                  Item equippedWeapon, Item equippedArmor,
                                                  float dopamine,
                                                  Integer debugAttackOverride,
                                                  Integer debugDefenseOverride) {
        int lvAtk = levelAttackBonus(playerLevel);
        int wpnAtk = equippedWeapon != null ? equippedWeapon.effectiveAttackBonus() : 0;
        int wpnPct = equippedWeapon != null ? Item.enhancePercent(equippedWeapon.enhanceLevel) : 0;
        int atkSubtotal = baseAttack + lvAtk + wpnAtk;
        int atkUpPct = equippedWeapon != null ? equippedWeapon.attackUpPercent() : 0;
        float atkAfterEffect = atkUpPct > 0 ? atkSubtotal * (1f + atkUpPct / 100f) : atkSubtotal;

        int lvDef = levelDefenseBonus(playerLevel);
        int armDef = equippedArmor != null ? equippedArmor.effectiveDefenseBonus() : 0;
        int armPct = equippedArmor != null ? Item.enhancePercent(equippedArmor.enhanceLevel) : 0;
        int defSubtotal = baseDefense + lvDef + armDef;

        int dpBoost = dopamineBoostPercent(dopamine);
        float atkEff = playerAttackEffective(baseAttack, playerLevel, equippedWeapon, dopamine, debugAttackOverride);
        float defEff = playerDefenseEffective(baseDefense, playerLevel, equippedArmor, dopamine, debugDefenseOverride);

        int atkTotalRounded = Math.round(atkEff);
        int defTotalRounded = Math.round(defEff);

        int atkUpDelta = 0;
        int atkDpDelta = 0;
        if (debugAttackOverride == null) {
            if (dpBoost != 0) {
                if (atkUpPct > 0) {
                    int afterEffectRounded = Math.round(atkAfterEffect);
                    atkUpDelta = afterEffectRounded - atkSubtotal;
                    atkDpDelta = atkTotalRounded - afterEffectRounded;
                } else {
                    atkDpDelta = atkTotalRounded - atkSubtotal;
                }
            } else if (atkUpPct > 0) {
                atkUpDelta = atkTotalRounded - atkSubtotal;
            }
        }

        int defDpDelta = 0;
        if (debugDefenseOverride == null && dpBoost != 0) {
            defDpDelta = defTotalRounded - defSubtotal;
        }

        boolean dbl = equippedWeapon != null && equippedWeapon.hasDoubleAttack();
        double perHit = WeaponCombat.perHitAttack(atkEff, equippedWeapon);
        String finalAtk = MallHudRenderer.formatAttackDisplay(atkEff, equippedWeapon);
        String finalDef = String.valueOf(defTotalRounded);

        return new StatusBreakdown(
                baseAttack, lvAtk, wpnAtk, wpnPct, atkSubtotal,
                atkUpPct, atkAfterEffect,
                baseDefense, lvDef, armDef, armPct, defSubtotal,
                dpBoost, atkEff, defEff,
                dbl, perHit,
                debugAttackOverride != null, debugDefenseOverride != null,
                finalAtk, finalDef,
                atkUpDelta, atkDpDelta, 0, atkTotalRounded,
                defDpDelta, 0, defTotalRounded);
    }

    /** 小数第1位までに丸めて整形する（整数なら小数点を省略。HUD表示と同一丸め規則）。 */
    static String formatDecimalOne(double value) {
        long tenths = Math.round(value * 10.0);
        if (tenths % 10 == 0) {
            return String.valueOf(tenths / 10);
        }
        long abs = Math.abs(tenths);
        String sign = tenths < 0 ? "-" : "";
        return sign + (abs / 10) + "." + (abs % 10);
    }

    /** 回転床で捻じ曲げられた新しい方向（今の方向とは必ず違うランダムな方向を返す）。 */
    static int[] spinTwistDirection(int dx, int dy, Random rng) {
        int cur = MallScreen.directionOf(dx, dy);
        int nd = (cur + 1 + rng.nextInt(7)) % 8;
        return MallScreen.DIR_DXY[nd];
    }
}
