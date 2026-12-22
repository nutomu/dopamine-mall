package com.nutomu.dopaminemall;

/**
 * 画面中央のフロア／施設バナーと、画面下の枠なしグラデーション＋スクロールメッセージ
 * （通常メッセージ・状態変化・回復・重要放送を一本化）の表示状態・タイマー・スクロール・
 * フェードアルファを管理する純粋ロジッククラス（Issue #147 / #176 / #251 / #279）。
 * <ul>
 *   <li>同一メッセージの連続表示を抑制する（Issue #251）。</li>
 *   <li>通常は必要な行数だけせり上がり、メッセージが溜まると最大4行まで上方向へ拡張する（Issue #279）。</li>
 *   <li>5行目以降は表示窓を4行のまま維持し、最古行を上部フェードゾーンへスクロールしながら消す。</li>
 *   <li>重要文（撃破・ドロップ・入手・図鑑解明・会心・放送等）は最低表示時間（{@link #IMPORTANT_MIN_DISPLAY}）を保証する。</li>
 *   <li>フェードアウト中に新行が到着した場合は消えかけの状態からフェードインへ復帰し、スクロールを継続する。</li>
 *   <li>入力を必須ブロックしない非同期オーバーレイとして動作し、OpenGL 非依存で単体テスト可能。</li>
 * </ul>
 */
public final class NotificationBanner {

    /** 中央オーバーレイ（フロア移動・施設入室）のフェードイン時間（秒、Issue #287）。 */
    public static final float CENTER_FADE_IN = 0.12f;
    /** 中央オーバーレイの保持時間（秒、Issue #287）。 */
    public static final float CENTER_HOLD_DURATION = 0.88f;
    /** 中央オーバーレイのフェードアウト時間（秒、Issue #287）。 */
    public static final float CENTER_FADE_OUT = 0.40f;
    /** 中央オーバーレイの総表示時間（秒：フェードイン＋保持＋フェードアウト = 1.4秒）。 */
    public static final float CENTER_DURATION = CENTER_FADE_IN + CENTER_HOLD_DURATION + CENTER_FADE_OUT;

    /** 下部メッセージの最大表示行数（通常は行数分だけせり上がり、最大4行まで拡張。Issue #279）。 */
    public static final int MAX_BOTTOM_LINES = 4;

    /** スクロール＋新行フェードインの所要時間（秒、ease-out。Issue #279）。 */
    public static final float SCROLL_DURATION = 0.25f;

    /** 最後のメッセージから全体フェードアウトを開始するまでの保持時間（秒。2〜3秒目安、Issue #279）。 */
    public static final float STATUS_HOLD_DURATION = 2.4f;
    /** 全体フェードイン（およびフェードアウト中からの復帰）時間（秒）。 */
    public static final float STATUS_FADE_IN = 0.25f;
    /** 全体フェードアウト時間（秒。約0.5秒目安、Issue #279）。 */
    public static final float STATUS_FADE_OUT = 0.50f;
    /** 下部メッセージの標準総表示時間（保持＋フェードアウト、互換定数）。 */
    public static final float STATUS_DURATION = STATUS_HOLD_DURATION + STATUS_FADE_OUT;

    /** 重要文保護中に待機キューへ積める上限件数（Issue #251）。 */
    public static final int MAX_PENDING_MESSAGES = 16;

    /** 待機メッセージがあるときの自動スクロール間隔（秒。送りボタンと併用、Issue #251）。 */
    public static final float AUTO_SCROLL_INTERVAL = 1.1f;

    /** 重要文（会心・撃破・ドロップ・入手・図鑑解明・放送等）を最低限表示する保証時間（秒。Issue #279）。 */
    public static final float IMPORTANT_MIN_DISPLAY = 0.85f;

    /** 新しい1行が定位置より少し下から入ってくる初期オフセット（行数単位）。 */
    public static final float NEW_LINE_ENTER_OFFSET_LINES = 0.65f;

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

    // 5行目以降で押し出され、上部フェードゾーンへスクロールしながら消える最古行
    private String exitingLine = null;
    private float exitingR = NORMAL_R;
    private float exitingG = NORMAL_G;
    private float exitingB = NORMAL_B;

    private final String[] pendingLines = new String[MAX_PENDING_MESSAGES];
    private final float[] pendingR = new float[MAX_PENDING_MESSAGES];
    private final float[] pendingG = new float[MAX_PENDING_MESSAGES];
    private final float[] pendingB = new float[MAX_PENDING_MESSAGES];
    private final boolean[] pendingImportant = new boolean[MAX_PENDING_MESSAGES];
    private int pendingHead = 0;
    private int pendingCount = 0;

    private float containerAlpha = 0f;
    private boolean fadingOut = false;
    private float holdElapsed = 0f;
    private float pulseClock = 0f;

    private float scrollProgress = 1f;
    private boolean firstLineEntering = false;
    private float gradientHeightStart = 0f;
    private float gradientHeightCurrent = 0f;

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

    /** 0〜1 の進捗に対する 2 次 ease-out 補間を返す（Issue #279）。 */
    public static float easeOut(float t) {
        if (t <= 0f) {
            return 0f;
        }
        if (t >= 1f) {
            return 1f;
        }
        float inv = 1f - t;
        return 1f - inv * inv;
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

    /** 重要文かどうかを色とキーワードから判定する（Issue #279）。 */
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
                || message.contains("落とした")
                || message.contains("取り戻した")
                || message.contains("図鑑")
                || message.contains("解明")
                || message.contains("レベルが")
                || message.contains("Critical")
                || message.contains("critical")
                || message.contains("Defeated")
                || message.contains("defeated")
                || message.contains("dropped")
                || message.contains("Recovered")
                || message.contains("obtained")
                || message.contains("picked up")
                || message.contains("Encyclopedia")
                || message.contains("encyclopedia")
                || message.contains("leveled up");
    }

    private static boolean colorMatches(float r1, float g1, float b1,
                                        float r2, float g2, float b2) {
        return Math.abs(r1 - r2) < 0.01f
                && Math.abs(g1 - g2) < 0.01f
                && Math.abs(b1 - b2) < 0.01f;
    }

    /** 下部メッセージに通常メッセージ（白）を追加表示する（Issue #176 / #251 / #279）。 */
    public boolean showNormal(String message) {
        return showStatus(message, NORMAL_R, NORMAL_G, NORMAL_B,
                isImportantMessage(message, NORMAL_R, NORMAL_G, NORMAL_B));
    }

    /** 下部メッセージに重要放送・称号解放（金／黄）を追加表示する（Issue #176 / #251 / #279）。 */
    public boolean showImportant(String message) {
        return showStatus(message, IMPORTANT_R, IMPORTANT_G, IMPORTANT_B, true);
    }

    /** 下部メッセージに状態異常の付与を表示する（重要文として最低表示時間を保証）。 */
    public boolean showStatusApplied(StatusEffect.Kind kind, String message) {
        float[] accent = statusBorderColor(kind);
        return showStatus(message, accent[0], accent[1], accent[2], true);
    }

    /** 下部メッセージに状態異常の回復・解除・HP/DP回復を表示する（重要文として最低表示時間を保証）。 */
    public boolean showStatusRecovered(String message) {
        return showStatus(message, RECOVERY_R, RECOVERY_G, RECOVERY_B, true);
    }

    /** 色とメッセージ内容から重要度を自動判定して下部メッセージへ追加する（互換用）。 */
    public boolean showStatus(String message, float r, float g, float b) {
        return showStatus(message, r, g, b, isImportantMessage(message, r, g, b));
    }

    /**
     * 下部メッセージへ指定色・重要度でメッセージを追加表示する（Issue #176 / #251 / #279）。
     * <ul>
     *   <li>表示中または待機中の最新メッセージと同一テキストなら連続表示を抑制し {@code false} を返す。</li>
     *   <li>無表示から1行目が来たら初期状態からグラデーションと1行目がせり上がる。</li>
     *   <li>フェードアウト中に新行が来たら既存の行を消さずにフェードインへ復帰し、スクロールを継続する。</li>
     *   <li>最大4行（{@link #MAX_BOTTOM_LINES}）に達するまでは表示窓を上へ拡張し、5行目以降は
     *       最古行を上部フェードゾーンへ押し出しながらスクロールする（最古行が重要文の最低表示保証中なら待機キューへ積む）。</li>
     * </ul>
     *
     * @return 新規メッセージとして受理した場合 {@code true}、空文字または連続重複で抑制した場合 {@code false}
     */
    public boolean showStatus(String message, float r, float g, float b, boolean important) {
        if (message == null || message.isEmpty()) {
            return false;
        }
        if (!isStatusActive()) {
            resetBottomState();
        } else {
            String latest = latestQueuedOrVisibleMessage();
            if (message.equals(latest)) {
                // 連続重複は新規追加せず、フェードアウト中なら復帰して表示を維持する
                fadingOut = false;
                holdElapsed = 0f;
                return false;
            }
        }
        // フェードアウト中だった場合は消えかけの状態からそのままフェードインへ戻す
        fadingOut = false;
        holdElapsed = 0f;

        if (bottomCount < MAX_BOTTOM_LINES) {
            boolean wasEmpty = (bottomCount == 0);
            gradientHeightStart = gradientHeightCurrent;
            exitingLine = null;
            bottomLines[bottomCount] = message;
            bottomR[bottomCount] = r;
            bottomG[bottomCount] = g;
            bottomB[bottomCount] = b;
            bottomImportant[bottomCount] = important;
            bottomAge[bottomCount] = 0f;
            bottomCount++;
            firstLineEntering = wasEmpty;
            scrollProgress = 0f;
            if (wasEmpty && containerAlpha <= 0f) {
                // 初回フレームでもアクティブ扱いになるよう極小の初期アルファを付与しない場合でも
                // isStatusActive() は bottomCount > 0 で判定し、update で 0 -> 1 へ滑らかに上げる
                containerAlpha = 0f;
            }
            return true;
        }

        // 4行満杯時：先頭行（最古行）が重要文の最低表示保証中でなければ、待機させず即座にスクロール押し出し
        if (pendingCount == 0 && !isLineProtected(0)) {
            shiftBottomAndAppend(message, r, g, b, important);
            return true;
        }

        // 重要文が最低表示保証中の場合は待機キューへ積む。古い未表示の通常文が溜まらないよう整理する
        pruneStaleNormalPending();
        if (pendingCount >= MAX_PENDING_MESSAGES) {
            shiftAndPopPending();
        }
        int tail = (pendingHead + pendingCount) % MAX_PENDING_MESSAGES;
        pendingLines[tail] = message;
        pendingR[tail] = r;
        pendingG[tail] = g;
        pendingB[tail] = b;
        pendingImportant[tail] = important;
        pendingCount++;
        return true;
    }

    /**
     * 待機中のメッセージを1行分だけ下部メッセージへスクロール反映する（▼送りボタン／自動スクロール共通）。
     *
     * @return 1行送った場合 {@code true}、待機メッセージがない場合 {@code false}
     */
    public boolean advanceStatus() {
        if (!hasPendingMessages()) {
            return false;
        }
        fadingOut = false;
        holdElapsed = 0f;
        shiftAndPopPending();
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
        if (bottomCount <= 0) {
            return;
        }

        pulseClock += step;
        for (int i = 0; i < bottomCount; i++) {
            bottomAge[i] += step;
        }

        // 行スクロール・グラデーションせり上がり補間（ease-out）
        if (scrollProgress < 1f) {
            if (SCROLL_DURATION > 0f) {
                scrollProgress = Math.min(1f, scrollProgress + step / SCROLL_DURATION);
            } else {
                scrollProgress = 1f;
            }
            float eased = easeOut(scrollProgress);
            gradientHeightCurrent = gradientHeightStart + (bottomCount - gradientHeightStart) * eased;
            if (scrollProgress >= 1f) {
                exitingLine = null;
                firstLineEntering = false;
                gradientHeightCurrent = bottomCount;
            }
        } else {
            gradientHeightCurrent = bottomCount;
        }

        // 待機キューの消化（重要文の最低表示保証が切れたら即反映）
        if (pendingCount > 0) {
            fadingOut = false;
            holdElapsed += step;
            if (containerAlpha < 1f) {
                containerAlpha = Math.min(1f, containerAlpha + step / STATUS_FADE_IN);
            }
            if (!isLineProtected(0) || holdElapsed >= AUTO_SCROLL_INTERVAL) {
                advanceStatus();
            }
            return;
        }

        if (fadingOut) {
            containerAlpha -= step / STATUS_FADE_OUT;
            if (containerAlpha <= 0f) {
                resetBottomState();
            }
        } else {
            if (containerAlpha < 1f) {
                containerAlpha = Math.min(1f, containerAlpha + step / STATUS_FADE_IN);
            }
            holdElapsed += step;
            if (holdElapsed >= STATUS_HOLD_DURATION && !hasAnyProtectedImportantLine()) {
                fadingOut = true;
            }
        }
    }

    /** 中央オーバーレイを即座に消す。 */
    public void clearCenter() {
        centerElapsed = CENTER_DURATION;
        centerTitle = "";
        centerSubtitle = "";
    }

    /** 下部メッセージと待機キューを即座に消す。 */
    public void clearStatus() {
        resetBottomState();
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
        return bottomCount > 0 && (!fadingOut || containerAlpha > 0f);
    }

    /** 全体（グラデーション＋全行）の不透明度（0〜1）。 */
    public float statusAlpha() {
        if (!isStatusActive()) {
            return 0f;
        }
        return containerAlpha;
    }

    /** 現在全体フェードアウト中かどうか（Issue #279）。 */
    public boolean isFadingOut() {
        return isStatusActive() && fadingOut;
    }

    /** 現在のスクロールアニメーション進捗（0〜1、Issue #279）。 */
    public float scrollProgress() {
        return scrollProgress;
    }

    /**
     * 下部グラデーションの現在高さを行数単位（0〜{@link #MAX_BOTTOM_LINES}）で返す。
     * 行数が増えるたびにせり上がり、最初から4行分は確保しない（Issue #279）。
     */
    public float gradientHeightLines() {
        if (!isStatusActive()) {
            return 0f;
        }
        return gradientHeightCurrent;
    }

    /**
     * 指定行（0=最古／上段、{@code bottomCount - 1}=最新／最下段）の描画スロット位置（行数単位）を返す。
     * 0 が最下段の定位置、1 がその1行上。新行は定位置より少し下から入り、既存行は1行分上へスクロールする。
     */
    public float lineSlotPosition(int index) {
        int slotFromBottom = (bottomCount - 1) - index;
        float eased = easeOut(scrollProgress);
        float remaining = 1f - eased;
        if (index == bottomCount - 1) {
            return -NEW_LINE_ENTER_OFFSET_LINES * remaining;
        }
        return slotFromBottom - remaining;
    }

    /** 指定行の個別アルファ（0〜1）。新着行はフェードインし、既存行は 1.0。 */
    public float lineAlpha(int index) {
        if (index == bottomCount - 1) {
            return firstLineEntering ? easeOut(scrollProgress) : easeOut(scrollProgress);
        }
        return 1f;
    }

    /** 5行目以降で上部フェードゾーンへ押し出され中の退場行が存在するか（Issue #279）。 */
    public boolean hasExitingLine() {
        return isStatusActive() && exitingLine != null && scrollProgress < 1f;
    }

    public String exitingLine() {
        return exitingLine;
    }

    public float exitingLineR() {
        return exitingR;
    }

    public float exitingLineG() {
        return exitingG;
    }

    public float exitingLineB() {
        return exitingB;
    }

    /** 退場行のスロット位置（最上段 {@code MAX_BOTTOM_LINES - 1} から上部フェードゾーン {@code MAX_BOTTOM_LINES} へ移動）。 */
    public float exitingLineSlotPosition() {
        return (MAX_BOTTOM_LINES - 1) + easeOut(scrollProgress);
    }

    /** 退場行の個別アルファ（上部フェードゾーンで 1 -> 0 へ薄くなりながら消える）。 */
    public float exitingLineAlpha() {
        if (!hasExitingLine()) {
            return 0f;
        }
        return 1f - easeOut(scrollProgress);
    }

    /** 重要文保護などで▼送り待ちのメッセージがあるか（Issue #251）。 */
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
        return 0.55f + 0.45f * (float) Math.sin(pulseClock * 8.0f);
    }

    /** 現在保持している下部メッセージ行数（0〜{@link #MAX_BOTTOM_LINES}）。 */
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

    private void resetBottomState() {
        containerAlpha = 0f;
        fadingOut = false;
        holdElapsed = 0f;
        pulseClock = 0f;
        scrollProgress = 1f;
        firstLineEntering = false;
        gradientHeightStart = 0f;
        gradientHeightCurrent = 0f;
        exitingLine = null;
        bottomCount = 0;
        for (int i = 0; i < MAX_BOTTOM_LINES; i++) {
            bottomLines[i] = null;
            bottomImportant[i] = false;
            bottomAge[i] = 0f;
        }
        clearPendingQueue();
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

    private boolean hasAnyProtectedImportantLine() {
        for (int i = 0; i < bottomCount; i++) {
            if (isLineProtected(i)) {
                return true;
            }
        }
        return false;
    }

    private void shiftBottomAndAppend(String message, float r, float g, float b, boolean important) {
        // 最古行を上部フェードゾーンの退場行として退避する
        exitingLine = bottomLines[0];
        exitingR = bottomR[0];
        exitingG = bottomG[0];
        exitingB = bottomB[0];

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

        gradientHeightStart = gradientHeightCurrent;
        firstLineEntering = false;
        scrollProgress = 0f;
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
