package com.nutomu.dopaminemall;

/**
 * 画面中央のフロア／施設バナーと、画面下の重要状態変化メッセージボックスの
 * 表示状態・タイマー・フェードアルファを管理する純粋ロジッククラス（Issue #147）。
 * 入力を一切ブロックしない非同期オーバーレイとして動作し、OpenGL 非依存で単体テスト可能。
 */
public final class NotificationBanner {

    /** 中央オーバーレイ（フロア移動・施設入室）の表示時間（秒）。1〜1.5秒の仕様に合わせる。 */
    public static final float CENTER_DURATION = 1.4f;
    /** 中央オーバーレイのフェードイン時間（秒）。 */
    public static final float CENTER_FADE_IN = 0.12f;
    /** 中央オーバーレイのフェードアウト時間（秒）。 */
    public static final float CENTER_FADE_OUT = 0.40f;

    /** 下部状態変化メッセージボックスの表示時間（秒）。 */
    public static final float STATUS_DURATION = 2.0f;
    /** 下部メッセージボックスのフェードイン時間（秒）。 */
    public static final float STATUS_FADE_IN = 0.10f;
    /** 下部メッセージボックスのフェードアウト時間（秒）。 */
    public static final float STATUS_FADE_OUT = 0.45f;

    /** 状態異常回復・解除時のアクセント色（緑）。 */
    public static final float RECOVERY_R = 0.42f;
    public static final float RECOVERY_G = 0.92f;
    public static final float RECOVERY_B = 0.56f;

    // 状態異常ごとの HUD バッジ背景色（R, G, B）と枠線・アクセント色（R, G, B）。
    private static final float[][] STATUS_BG_COLORS = {
        {0.22f, 0.28f, 0.64f}, // SLEEP
        {0.58f, 0.44f, 0.08f}, // PARALYSIS
        {0.58f, 0.16f, 0.48f}, // CONFUSION
        {0.36f, 0.14f, 0.52f}, // POISON
        {0.10f, 0.48f, 0.60f}, // HASTE
        {0.50f, 0.26f, 0.12f}, // SLOW
    };

    private static final float[][] STATUS_BORDER_COLORS = {
        {0.58f, 0.70f, 1.00f}, // SLEEP
        {1.00f, 0.88f, 0.32f}, // PARALYSIS
        {1.00f, 0.50f, 0.90f}, // CONFUSION
        {0.80f, 0.46f, 1.00f}, // POISON
        {0.38f, 0.92f, 1.00f}, // HASTE
        {0.96f, 0.62f, 0.36f}, // SLOW
    };

    private String centerTitle = "";
    private String centerSubtitle = "";
    private float centerElapsed = CENTER_DURATION;

    private String statusMessage = "";
    private float statusAccentR = RECOVERY_R;
    private float statusAccentG = RECOVERY_G;
    private float statusAccentB = RECOVERY_B;
    private float statusElapsed = STATUS_DURATION;

    /** 状態異常の HUD バッジ背景色（{r, g, b}）を返す。 */
    public static float[] statusBgColor(StatusEffect.Kind kind) {
        return STATUS_BG_COLORS[kind.ordinal()];
    }

    /** 状態異常の HUD バッジ枠線・下部ボックスアクセント色（{r, g, b}）を返す。 */
    public static float[] statusBorderColor(StatusEffect.Kind kind) {
        return STATUS_BORDER_COLORS[kind.ordinal()];
    }

    /** 中央オーバーレイを表示する（表示中なら上書きしてタイマーをリセット）。 */
    public void showCenter(String title, String subtitle) {
        if (title == null || title.isEmpty()) {
            return;
        }
        this.centerTitle = title;
        this.centerSubtitle = subtitle != null ? subtitle : "";
        this.centerElapsed = 0f;
    }

    /** 下部メッセージボックスに状態異常の付与を表示する。 */
    public void showStatusApplied(StatusEffect.Kind kind, String message) {
        float[] accent = statusBorderColor(kind);
        showStatus(message, accent[0], accent[1], accent[2]);
    }

    /** 下部メッセージボックスに状態異常の回復・解除を表示する。 */
    public void showStatusRecovered(String message) {
        showStatus(message, RECOVERY_R, RECOVERY_G, RECOVERY_B);
    }

    /** 下部メッセージボックスを任意アクセント色で表示する。 */
    public void showStatus(String message, float r, float g, float b) {
        if (message == null || message.isEmpty()) {
            return;
        }
        this.statusMessage = message;
        this.statusAccentR = r;
        this.statusAccentG = g;
        this.statusAccentB = b;
        this.statusElapsed = 0f;
    }

    /** 経過時間（秒）を進める。負値や異常に大きな値は無視・クランプする。 */
    public void update(float delta) {
        if (delta <= 0f) {
            return;
        }
        float step = Math.min(delta, 0.25f);
        if (centerElapsed < CENTER_DURATION) {
            centerElapsed = Math.min(CENTER_DURATION, centerElapsed + step);
        }
        if (statusElapsed < STATUS_DURATION) {
            statusElapsed = Math.min(STATUS_DURATION, statusElapsed + step);
        }
    }

    /** 中央オーバーレイを即座に消す。 */
    public void clearCenter() {
        centerElapsed = CENTER_DURATION;
        centerTitle = "";
        centerSubtitle = "";
    }

    /** 下部メッセージボックスを即座に消す。 */
    public void clearStatus() {
        statusElapsed = STATUS_DURATION;
        statusMessage = "";
    }

    /** 両方の表示を即座に消す。 */
    public void clearAll() {
        clearCenter();
        clearStatus();
    }

    public boolean isCenterActive() {
        return centerElapsed < CENTER_DURATION && !centerTitle.isEmpty();
    }

    public float centerAlpha() {
        if (!isCenterActive()) {
            return 0f;
        }
        return computeAlpha(centerElapsed, CENTER_DURATION, CENTER_FADE_IN, CENTER_FADE_OUT);
    }

    public String centerTitle() {
        return centerTitle;
    }

    public String centerSubtitle() {
        return centerSubtitle;
    }

    public boolean isStatusActive() {
        return statusElapsed < STATUS_DURATION && !statusMessage.isEmpty();
    }

    public float statusAlpha() {
        if (!isStatusActive()) {
            return 0f;
        }
        return computeAlpha(statusElapsed, STATUS_DURATION, STATUS_FADE_IN, STATUS_FADE_OUT);
    }

    public String statusMessage() {
        return statusMessage;
    }

    public float statusAccentR() {
        return statusAccentR;
    }

    public float statusAccentG() {
        return statusAccentG;
    }

    public float statusAccentB() {
        return statusAccentB;
    }

    static float computeAlpha(float elapsed, float duration, float fadeIn, float fadeOut) {
        if (elapsed < 0f || elapsed >= duration) {
            return 0f;
        }
        if (fadeIn > 0f && elapsed < fadeIn) {
            return elapsed / fadeIn;
        }
        float remaining = duration - elapsed;
        if (fadeOut > 0f && remaining < fadeOut) {
            return remaining / fadeOut;
        }
        return 1f;
    }
}
