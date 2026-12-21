package com.nutomu.dopaminemall;

/**
 * 画面中央のフロア／施設バナーと、画面下の2行メッセージボックス（通常メッセージ・
 * 状態変化・回復・重要放送を一本化）の表示状態・タイマー・フェードアルファを管理する
 * 純粋ロジッククラス（Issue #147 / Issue #176 / Issue #251）。
 * <ul>
 *   <li>同一メッセージの連続表示を抑制する（Issue #251）。</li>
 *   <li>直近2行を自動表示し、3行以上たまるときのみ待機キューへ積んで「▼」送り
 *       （ボタン送り＋自動スクロール併用）を行う（Issue #251）。</li>
 *   <li>入力を必須ブロックしない非同期オーバーレイとして動作し、OpenGL 非依存で単体テスト可能。</li>
 * </ul>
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

    /** 3行以上たまったときの待機キュー上限（Issue #251）。 */
    public static final int MAX_PENDING_MESSAGES = 16;

    /** 待機メッセージがあるときの自動スクロール間隔（秒。テンポを落とさず送りボタンと併用、Issue #251）。 */
    public static final float AUTO_SCROLL_INTERVAL = 1.1f;

    /** 重要文（会心・撃破・入手・放送等）を最低限表示する保証時間（秒。Issue #279 第1段階）。 */
    public static final float IMPORTANT_MIN_DISPLAY = 0.85f;

    /** 「壁だ。」を表示する連続衝突回数のしきい値（Issue #251）。 */
    public static final int WALL_BUMP_SHOW_THRESHOLD = 3;

    /** 「壁だ。」のローカライズキー。 */
    public static final String WALL_BUMP_KEY = "msg.wall_bump";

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
    private final boolean[] bottomImportant = new boolean[MAX_BOTTOM_LINES];
    private final float[] bottomAge = new float[MAX_BOTTOM_LINES];
    private int bottomCount = 0;

    private final String[] pendingLines = new String[MAX_PENDING_MESSAGES];
    private final float[] pendingR = new float[MAX_PENDING_MESSAGES];
    private final float[] pendingG = new float[MAX_PENDING_MESSAGES];
    private final float[] pendingB = new float[MAX_PENDING_MESSAGES];
    private final boolean[] pendingImportant = new boolean[MAX_PENDING_MESSAGES];
    private int pendingHead = 0;
    private int pendingCount = 0;

    private float statusElapsed = STATUS_DURATION;

    /** 状態異常の HUD バッジ背景色（{r, g, b}）を返す。 */
    public static float[] statusBgColor(StatusEffect.Kind kind) {
        return STATUS_BG_COLORS[kind.ordinal()];
    }

    /** 状態異常の HUD バッジ枠線・下部ボックスアクセント色（{r, g, b}）を返す。 */
    public static float[] statusBorderColor(StatusEffect.Kind kind) {
        return STATUS_BORDER_COLORS[kind.ordinal()];
    }

    /** 指定メッセージキーが壁衝突（「壁だ。」）か判定する（Issue #251）。 */
    public static boolean isWallBumpKey(String messageKey) {
        return WALL_BUMP_KEY.equals(messageKey);
    }

    /** 連続壁衝突回数が表示しきい値（3回）に達しているか判定する（Issue #251）。 */
    public static boolean shouldShowWallBump(int consecutiveWallBumps) {
        return consecutiveWallBumps >= WALL_BUMP_SHOW_THRESHOLD;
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

    /** 重要文かどうかを色とキーワードから判定する（Issue #279 第1段階）。 */
    public static boolean isImportantMessage(String message, float r, float g, float b) {
        if (colorMatches(r, g, b, IMPORTANT_R, IMPORTANT_G, IMPORTANT_B)) {
            return true;
        }
        if (message == null) {
            return false;
        }
        return message.contains("会心")
                || message.contains("倒した")
                || message.contains("手に入れた")
                || message.contains("拾った")
                || message.contains("レベルが")
                || message.contains("Critical")
                || message.contains("critical")
                || message.contains("defeated")
                || message.contains("obtained")
                || message.contains("picked up")
                || message.contains("leveled up");
    }

    private static boolean colorMatches(float r1, float g1, float b1,
                                        float r2, float g2, float b2) {
        return Math.abs(r1 - r2) < 0.01f
                && Math.abs(g1 - g2) < 0.01f
                && Math.abs(b1 - b2) < 0.01f;
    }

    /** 下部2行メッセージボックスに通常メッセージ（白）を追加表示する（Issue #176 / #251 / #279）。 */
    public boolean showNormal(String message) {
        return showStatus(message, NORMAL_R, NORMAL_G, NORMAL_B,
                isImportantMessage(message, NORMAL_R, NORMAL_G, NORMAL_B));
    }

    /** 下部2行メッセージボックスに重要放送・称号解放（金／黄）を追加表示する（Issue #176 / #251 / #279）。 */
    public boolean showImportant(String message) {
        return showStatus(message, IMPORTANT_R, IMPORTANT_G, IMPORTANT_B, true);
    }

    /** 下部メッセージボックスに状態異常の付与を表示する（重要文として最低表示時間を保証）。 */
    public boolean showStatusApplied(StatusEffect.Kind kind, String message) {
        float[] accent = statusBorderColor(kind);
        return showStatus(message, accent[0], accent[1], accent[2], true);
    }

    /** 下部メッセージボックスに状態異常の回復・解除・HP/DP回復を表示する（重要文として最低表示時間を保証）。 */
    public boolean showStatusRecovered(String message) {
        return showStatus(message, RECOVERY_R, RECOVERY_G, RECOVERY_B, true);
    }

    /** 色とメッセージ内容から重要度を自動判定して下部ボックスへ追加する（互換用）。 */
    public boolean showStatus(String message, float r, float g, float b) {
        return showStatus(message, r, g, b, isImportantMessage(message, r, g, b));
    }

    /**
     * 下部2行メッセージボックスへ指定色・重要度でメッセージを追加表示する（Issue #176 / #251 / #279 第1段階）。
     * <ul>
     *   <li>表示中または待機中の最新メッセージと同一テキストなら連続表示を抑制し {@code false} を返す。</li>
     *   <li>最新優先：先頭行が重要文の最低表示保証時間（{@link #IMPORTANT_MIN_DISPLAY}）内でなければ、
     *       即座に先頭行を押し出して最新行を表示する（未表示の古い通常文はログタブ行き）。</li>
     *   <li>先頭行が重要文で保証時間内の場合は待機キューへ積み、未表示の古い通常文は最新文へ置き換えて
     *       重要文と最新文が失われないようにする。</li>
     * </ul>
     *
     * @return 新規メッセージとして受理した場合 {@code true}、空文字または連続重複で抑制した場合 {@code false}
     */
    public boolean showStatus(String message, float r, float g, float b, boolean important) {
        if (message == null || message.isEmpty()) {
            return false;
        }
        if (!isStatusActive()) {
            bottomCount = 0;
            clearPendingQueue();
        } else {
            String latest = latestQueuedOrVisibleMessage();
            if (message.equals(latest)) {
                // 連続重複は新規追加せず、表示中ならフェードアウトしないよう維持する
                if (statusElapsed > STATUS_FADE_IN) {
                    statusElapsed = STATUS_FADE_IN;
                }
                return false;
            }
        }
        if (bottomCount < MAX_BOTTOM_LINES) {
            bottomLines[bottomCount] = message;
            bottomR[bottomCount] = r;
            bottomG[bottomCount] = g;
            bottomB[bottomCount] = b;
            bottomImportant[bottomCount] = important;
            bottomAge[bottomCount] = 0f;
            bottomCount++;
            this.statusElapsed = 0f;
            return true;
        }
        // 最新優先：先頭行が重要文の最低表示保証中でなければ、待機させず即表示して遅れゼロにする
        if (pendingCount == 0 && !isLineProtected(0)) {
            shiftBottomAndAppend(message, r, g, b, important);
            this.statusElapsed = STATUS_FADE_IN;
            return true;
        }
        // 重要文が最低表示保証中の場合は待機キューへ積む。古い未表示の通常文が溜まらないよう整理する
        pruneStaleNormalPending();
        if (pendingCount >= MAX_PENDING_MESSAGES) {
            shiftAndPopPending();
        }
        boolean wasEmpty = (pendingCount == 0);
        int tail = (pendingHead + pendingCount) % MAX_PENDING_MESSAGES;
        pendingLines[tail] = message;
        pendingR[tail] = r;
        pendingG[tail] = g;
        pendingB[tail] = b;
        pendingImportant[tail] = important;
        pendingCount++;
        if (wasEmpty && statusElapsed > STATUS_FADE_IN) {
            statusElapsed = STATUS_FADE_IN;
        }
        return true;
    }

    /**
     * 待機中のメッセージを1行分だけ下部2行ボックスへスクロール反映する（▼送りボタン／自動スクロール共通）。
     *
     * @return 1行送った場合 {@code true}、待機メッセージがない場合 {@code false}
     */
    public boolean advanceStatus() {
        if (!hasPendingMessages()) {
            return false;
        }
        shiftAndPopPending();
        this.statusElapsed = STATUS_FADE_IN;
        return true;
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
        if (bottomCount > 0 && statusElapsed < STATUS_DURATION) {
            statusElapsed += step;
            for (int i = 0; i < bottomCount; i++) {
                bottomAge[i] += step;
            }
            if (pendingCount > 0) {
                // 先頭行の重要文が最低表示時間を過ぎたら、自動スクロールを待たずに次の文を表示して遅れを防ぐ
                if (!isLineProtected(0) || statusElapsed >= AUTO_SCROLL_INTERVAL) {
                    advanceStatus();
                }
            } else if (statusElapsed > STATUS_DURATION) {
                statusElapsed = STATUS_DURATION;
            }
        }
    }

    /** 中央オーバーレイを即座に消す。 */
    public void clearCenter() {
        centerElapsed = CENTER_DURATION;
        centerTitle = "";
        centerSubtitle = "";
    }

    /** 下部メッセージボックスと待機キューを即座に消す。 */
    public void clearStatus() {
        statusElapsed = STATUS_DURATION;
        bottomCount = 0;
        for (int i = 0; i < MAX_BOTTOM_LINES; i++) {
            bottomLines[i] = null;
            bottomImportant[i] = false;
            bottomAge[i] = 0f;
        }
        clearPendingQueue();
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

    /** 3行以上たまって▼送り待ちのメッセージがあるか（Issue #251）。 */
    public boolean hasPendingMessages() {
        return isStatusActive() && pendingCount > 0;
    }

    /** 待機中のメッセージ件数を返す（Issue #251）。 */
    public int pendingMessageCount() {
        return isStatusActive() ? pendingCount : 0;
    }

    /** ▼インジケータの点滅アルファ（0〜1）。待機メッセージがない場合は 0。 */
    public float pendingIndicatorAlpha() {
        if (!hasPendingMessages()) {
            return 0f;
        }
        return 0.55f + 0.45f * (float) Math.sin(statusElapsed * 8.0f);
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

    private String latestQueuedOrVisibleMessage() {
        if (pendingCount > 0) {
            int lastIdx = (pendingHead + pendingCount - 1) % MAX_PENDING_MESSAGES;
            return pendingLines[lastIdx];
        }
        if (bottomCount > 0) {
            return bottomLines[bottomCount - 1];
        }
        return null;
    }

    private boolean isLineProtected(int index) {
        return index >= 0 && index < bottomCount
                && bottomImportant[index] && bottomAge[index] < IMPORTANT_MIN_DISPLAY;
    }

    private void shiftBottomAndAppend(String message, float r, float g, float b, boolean important) {
        for (int i = 0; i < MAX_BOTTOM_LINES - 1; i++) {
            bottomLines[i] = bottomLines[i + 1];
            bottomR[i] = bottomR[i + 1];
            bottomG[i] = bottomG[i + 1];
            bottomB[i] = bottomB[i + 1];
            bottomImportant[i] = bottomImportant[i + 1];
            bottomAge[i] = bottomAge[i + 1];
        }
        int last = MAX_BOTTOM_LINES - 1;
        bottomLines[last] = message;
        bottomR[last] = r;
        bottomG[last] = g;
        bottomB[last] = b;
        bottomImportant[last] = important;
        bottomAge[last] = 0f;
    }

    /** 待機キューから未表示の古い通常文を間引き、重要文だけを保持して最新優先にする。 */
    private void pruneStaleNormalPending() {
        if (pendingCount == 0) {
            return;
        }
        int write = 0;
        for (int i = 0; i < pendingCount; i++) {
            int src = (pendingHead + i) % MAX_PENDING_MESSAGES;
            if (pendingImportant[src]) {
                int dst = (pendingHead + write) % MAX_PENDING_MESSAGES;
                if (dst != src) {
                    pendingLines[dst] = pendingLines[src];
                    pendingR[dst] = pendingR[src];
                    pendingG[dst] = pendingG[src];
                    pendingB[dst] = pendingB[src];
                    pendingImportant[dst] = true;
                }
                write++;
            }
        }
        for (int i = write; i < pendingCount; i++) {
            int idx = (pendingHead + i) % MAX_PENDING_MESSAGES;
            pendingLines[idx] = null;
            pendingImportant[idx] = false;
        }
        pendingCount = write;
    }

    private void shiftAndPopPending() {
        shiftBottomAndAppend(
                pendingLines[pendingHead],
                pendingR[pendingHead],
                pendingG[pendingHead],
                pendingB[pendingHead],
                pendingImportant[pendingHead]);
        pendingLines[pendingHead] = null;
        pendingImportant[pendingHead] = false;
        pendingHead = (pendingHead + 1) % MAX_PENDING_MESSAGES;
        pendingCount--;
    }

    private void clearPendingQueue() {
        for (int i = 0; i < MAX_PENDING_MESSAGES; i++) {
            pendingLines[i] = null;
            pendingImportant[i] = false;
        }
        pendingHead = 0;
        pendingCount = 0;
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
