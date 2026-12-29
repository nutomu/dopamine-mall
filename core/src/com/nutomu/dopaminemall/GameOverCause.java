package com.nutomu.dopaminemall;

/**
 * ゲームオーバー時の死因種別（Issue #710）。
 * 言語切替に追従できるよう、発生時は種別・発生源名・最後のダメージ量を保持し、
 * 描画時に {@link #format(String, int)} で現在言語の文字列へ整形する。
 * OpenGL 非依存・GWT 互換。
 */
public enum GameOverCause {
    ENEMY_ATTACK("over.cause.enemy_attack"),
    CONFUSED_ENEMY_ATTACK("over.cause.confused_enemy_attack"),
    MEDAL_THROW("over.cause.medal_throw"),
    LIGHTNING("over.cause.lightning"),
    LANDMINE("over.cause.landmine"),
    POISON("over.cause.poison"),
    DOPAMINE_DEPLETED("over.cause.dopamine_depleted"),
    UNKNOWN("over.cause.unknown");

    public final String textKey;

    GameOverCause(String textKey) {
        this.textKey = textKey;
    }

    /** 発生源名と最後のダメージ量から、現在言語の死因表示テキストを生成する。 */
    public String format(String sourceName, int damage) {
        int safeDamage = Math.max(0, damage);
        String safeSource = (sourceName == null || sourceName.isEmpty())
                ? Localization.t("over.cause.someone")
                : sourceName;
        switch (this) {
            case ENEMY_ATTACK:
            case CONFUSED_ENEMY_ATTACK:
            case MEDAL_THROW:
            case LIGHTNING:
                return Localization.t(textKey, safeSource, safeDamage);
            case LANDMINE:
            case POISON:
            case DOPAMINE_DEPLETED:
                return Localization.t(textKey, safeDamage);
            case UNKNOWN:
            default:
                return Localization.t(UNKNOWN.textKey);
        }
    }
}
