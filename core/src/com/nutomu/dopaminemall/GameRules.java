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

    /** ドーパミン補正込みの攻撃力（小数）。デバッグ上書き中は上書き値をそのまま使う。 */
    static float playerAttackEffective(int baseAttack, int playerLevel,
                                       Item equippedWeapon, float dopamine,
                                       Integer debugAttackOverride) {
        if (debugAttackOverride != null) {
            return debugAttackOverride.intValue();
        }
        int base = baseAttack + levelAttackBonus(playerLevel)
                + (equippedWeapon != null ? equippedWeapon.effectiveAttackBonus() : 0);
        return base * (1f + dopamineBoostPercent(dopamine) / 100f);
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

    /** 回転床で捻じ曲げられた新しい方向（今の方向とは必ず違うランダムな方向を返す）。 */
    static int[] spinTwistDirection(int dx, int dy, Random rng) {
        int cur = MallScreen.directionOf(dx, dy);
        int nd = (cur + 1 + rng.nextInt(7)) % 8;
        return MallScreen.DIR_DXY[nd];
    }
}
