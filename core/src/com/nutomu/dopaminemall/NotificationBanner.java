package com.nutomu.dopaminemall;

/**
 * 画面中央のフロア／施設バナーと、画面下の2行メッセージボックス（通常メッセージ・
 * 状態変化・回復・重要放送を一本化）の表示状態・タイマー・フェードアルファを管理する
 * 純粋ロジッククラス（Issue #147 / Issue #176）。
 * 入力を一切ブロックしない非同期オーバーレイとして動作し、OpenGL 非依存で単体テスト可能。
 */
public final class NotificationBanner {

    /** 中央オーバーレイ（フロア移動・施設入室）の表示時間（秒）。1〜1.5秒の仕様に合わせる。 */
    public static final float CENTER_DURATION = 1.4f;
    /** 中央オーバーレイのフェードイン時間（秒）。 */
    public static final float CENTER_FADE_IN = 0.12f;
    /** 中央オーバーレイのフェードアウト時間（秒）。 */
    public static final float CENTER_FADE_OUT = 0.40f;

    /** 下部2行メッセージボックスの表示時間（秒）。2.5〜3.0秒の仕様に合わせる（Issue #176）。 */
    public static final float STATUS_DURATION = 2.8f;
    /** 下部メッセージボックスのフェードイン時間（秒）。 */
    public static final float STATUS_FADE_IN = 0.08f;
    /** 下部メッセージボックスのフェードアウト時間（秒）。0.4〜0.5秒の仕様に合わせる（Issue #176）。 */
    public static final float STATUS_FADE_OUT = 0.45f;

    /** 下部メッセージボックスの最大表示行数（Issue #176）。 */
    public static final int MAX_BOTTOM_LINES = 2;

    /** 通常メッセージの色（白）。 */
    public static final float NORMAL_R = 1.00f;
    public static final float NORMAL_G = 1.00f;
    public static final float NORMAL_B = 1.00f;

    /** 回復・状態異常解除時の色（緑）。 */
    public static final float RECOVERY_R = 0.42f;
    public static final float RECOVERY_G = 0.92f;
    public static final float RECOVERY_B = 0.56f;

    /** セール等の重要放送・称号解放時の色（金／黄）。 */
    public static final float IMPORTANT_R = 1.00f;
    public static final float IMPORTANT_G = 0.85f;
    public static final float IMPORTANT_B = 0.25f;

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

    private final String[] bottomLines = new String[MAX_BOTTOM_LINES];
    private final float[] bottomR = new float[MAX_BOTTOM_LINES];
    private final float[] bottomG = new float[MAX_BOTTOM_LINES];
    private final float[] bottomB = new float[MAX_BOTTOM_LINES];
    private int bottomCount = 0;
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

    /** 下部2行メッセージボックスに通常メッセージ（白）を追加表示する（Issue #176）。 */
    public void showNormal(String message) {
        showStatus(message, NORMAL_R, NORMAL_G, NORMAL_B);
    }

    /** 下部2行メッセージボックスに重要放送・称号解放（金／黄）を追加表示する（Issue #176）。 */
    public void showImportant(String message) {
        showStatus(message, IMPORTANT_R, IMPORTANT_G, IMPORTANT_B);
    }

    /** 下部メッセージボックスに状態異常の付与を表示する。 */
    public void showStatusApplied(StatusEffect.Kind kind, String message) {
        float[] accent = statusBorderColor(kind);
        showStatus(message, accent[0], accent[1], accent[2]);
    }

    /** 下部メッセージボックスに状態異常の回復・解除・HP/DP回復を表示する。 */
    public void showStatusRecovered(String message) {
        showStatus(message, RECOVERY_R, RECOVERY_G, RECOVERY_B);
    }

    /**
     * 下部2行メッセージボックスへ指定色でメッセージを追加表示する。
     * 表示中なら直近2行を維持して古い行を押し出し、非表示中なら1行目から新しく始める。
     * 順番待ちはせず即座に反映し、表示タイマーをリセットする（Issue #176）。
     */
    public void showStatus(String message, float r, float g, float b) {
        if (message == null || message.isEmpty()) {
            return;
        }
        if (!isStatusActive()) {
            bottomCount = 0;
        }
        if (bottomCount < MAX_BOTTOM_LINES) {
            bottomLines[bottomCount] = message;
            bottomR[bottomCount] = r;
            bottomG[bottomCount] = g;
            bottomB[bottomCount] = b;
            bottomCount++;
        } else {
            for (int i = 0; i < MAX_BOTTOM_LINES - 1; i++) {
                bottomLines[i] = bottomLines[i + 1];
                bottomR[i] = bottomR[i + 1];
                bottomG[i] = bottomG[i + 1];
                bottomB[i] = bottomB[i + 1];
            }
            int last = MAX_BOTTOM_LINES - 1;
            bottomLines[last] = message;
            bottomR[last] = r;
            bottomG[last] = g;
            bottomB[last] = b;
        }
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
        bottomCount = 0;
        for (int i = 0; i < MAX_BOTTOM_LINES; i++) {
            bottomLines[i] = null;
        }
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
        return statusElapsed < STATUS_DURATION && bottomCount > 0;
    }

    public float statusAlpha() {
        if (!isStatusActive()) {
            return 0f;
        }
        return computeAlpha(statusElapsed, STATUS_DURATION, STATUS_FADE_IN, STATUS_FADE_OUT);
    }

    /** 現在保持している下部メッセージ行数（0〜2）。 */
    public int bottomLineCount() {
        return isStatusActive() ? bottomCount : 0;
    }

    /** 下部メッセージの指定行テキスト（0=古い行、末尾=最新行）。 */
    public String bottomLine(int index) {
        return bottomLines[index];
    }

    public float bottomLineR(int index) {
        return bottomR[index];
    }

    public float bottomLineG(int index) {
        return bottomG[index];
    }

    public float bottomLineB(int index) {
        return bottomB[index];
    }

    /** 最新の下部メッセージテキストを返す（互換アクセサ）。 */
    public String statusMessage() {
        return bottomCount > 0 ? bottomLines[bottomCount - 1] : "";
    }

    public float statusAccentR() {
        return bottomCount > 0 ? bottomR[bottomCount - 1] : NORMAL_R;
    }

    public float statusAccentG() {
        return bottomCount > 0 ? bottomG[bottomCount - 1] : NORMAL_G;
    }

    public float statusAccentB() {
        return bottomCount > 0 ? bottomB[bottomCount - 1] : NORMAL_B;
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
