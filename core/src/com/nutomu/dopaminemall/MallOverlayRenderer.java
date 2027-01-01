package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

import java.util.ArrayList;
import java.util.List;

/**
 * タイトル画面・操作説明（ヘルプ）・持ち物一覧・階段確認ダイアログ・
 * ゲームオーバー画面・ミニマップなどのオーバーレイ描画とタップ判定用ジオメトリを担当するクラス。
 * {@link MallScreen} の描画責務を段階的に分離するために作成（Issue #56）。
 */
final class MallOverlayRenderer {

    /** ミニマップ上で敵を表示するかどうかの判定コールバック。 */
    interface EnemyVisibility {
        boolean isVisible(Enemy e);
    }

    /** テキストの描画幅（px）を返すコールバック（省略判定のテスト容易化・GWT互換。Issue #188）。 */
    interface TextWidthMeasurer {
        float measure(String text);
    }

    /** 下部メッセージの最大幅・左右余白・省略記号・スクロール／影描画定数（Issue #176 / #188 / #279 / #294 / #328）。 */
    static final float STATUS_BOX_MAX_W = 768f;
    static final float STATUS_BOX_H_PADDING = UiTheme.PANEL_PAD_X;
    static final String ELLIPSIS = "…";
    static final float STATUS_FONT_SIZE = 24f;
    static final float STATUS_LINE_HEIGHT_RATIO = 1.4f;
    /** 画面下端から1行目下端までの余白（px）。画面最下部への張り付きと最下段視認のバランスから元14px＋約0.5行分（16.8px）の31pxとする（Issue #328）。 */
    static final float STATUS_BOTTOM_PADDING = 31f;
    static final float STATUS_SHADOW_OFFSET_X = 2.0f;
    static final float STATUS_SHADOW_OFFSET_Y = 2.0f;
    static final float STATUS_SHADOW_ALPHA = 0.90f;

    /** フロア／施設入場の中央枠なしテキスト表示定数（Issue #287：案A）。 */
    static final float CENTER_BANNER_OFFSET_Y = 36f;
    static final float CENTER_TITLE_SCALE = 1.50f;
    static final float CENTER_TITLE_LETTER_SPACING = 8f;
    static final float CENTER_TITLE_R = 1.00f;
    static final float CENTER_TITLE_G = 0.98f;
    static final float CENTER_TITLE_B = 0.92f;
    static final float CENTER_SUBTITLE_SCALE = 0.95f;
    static final float CENTER_SUBTITLE_R = UiTheme.GOLD_TEXT.r;
    static final float CENTER_SUBTITLE_G = UiTheme.GOLD_TEXT.g;
    static final float CENTER_SUBTITLE_B = UiTheme.GOLD_TEXT.b;
    static final float CENTER_SHADOW_OFFSET_X = 2.5f;
    static final float CENTER_SHADOW_OFFSET_Y = 2.5f;
    static final float CENTER_SHADOW_ALPHA = 0.90f;
    static final float CENTER_SUBTITLE_SHADOW_OFFSET_X = 1.8f;
    static final float CENTER_SUBTITLE_SHADOW_OFFSET_Y = 1.8f;
    static final float CENTER_SUBTITLE_SHADOW_ALPHA = 0.88f;
    static final float CENTER_LINE_WIDTH = 280f;
    static final float CENTER_LINE_HEIGHT = UiTheme.BORDER_HAIRLINE;
    static final int CENTER_LINE_SEGMENTS = 16;
    static final float CENTER_LINE_R = UiTheme.GOLD_TEXT.r;
    static final float CENTER_LINE_G = UiTheme.GOLD_TEXT.g;
    static final float CENTER_LINE_B = UiTheme.GOLD_TEXT.b;
    static final float CENTER_LINE_MAX_ALPHA = 0.85f;
    static final float CENTER_TITLE_GAP_ABOVE_LINE = 14f;
    static final float CENTER_SUBTITLE_GAP_BELOW_LINE = 14f;

    /**
     * 中央バナーのグラデーションライン用アルファ減衰関数（Issue #287）。
     * 中央（{@code normalizedFromCenter == 0}）で 1.0、左右端（{@code >= 1}）で 0.0 を返す。
     */
    static float centerLineGradientAlpha(float normalizedFromCenter) {
        float t = Math.abs(normalizedFromCenter);
        if (t >= 1f) {
            return 0f;
        }
        float inv = 1f - t;
        return inv * inv;
    }

    /**
     * 字間（letterSpacing）を適用した文字列の総幅を計算する純粋ヘルパー（Issue #287）。
     * 1文字以下の場合は字間を加算しない。負の字間は 0 として扱う。
     */
    static float trackedTextWidth(float[] charAdvances, int count, float letterSpacing) {
        if (charAdvances == null || count <= 0) {
            return 0f;
        }
        int n = Math.min(count, charAdvances.length);
        float spacing = Math.max(0f, letterSpacing);
        float total = 0f;
        for (int i = 0; i < n; i++) {
            total += Math.max(0f, charAdvances[i]);
        }
        if (n > 1) {
            total += spacing * (n - 1);
        }
        return total;
    }

    /** ゲームオーバー画面の表示時間・サイズ・色定数（Issue #289）。 */
    static final float GAME_OVER_FADE_IN_DURATION = 0.45f;
    static final float GAME_OVER_PROMPT_DELAY = 0.55f;
    static final float GAME_OVER_PROMPT_FADE_DURATION = 0.35f;
    static final float GAME_OVER_PROMPT_BLINK_PERIOD = 1.80f;
    static final float GAME_OVER_TITLE_SCALE = 2.0f;
    static final float GAME_OVER_TITLE_LETTER_SPACING = 10f;
    static final float GAME_OVER_TITLE_OFFSET_Y = 205f;
    static final float GAME_OVER_TITLE_R = 0.92f;
    static final float GAME_OVER_TITLE_G = 0.22f;
    static final float GAME_OVER_TITLE_B = 0.24f;
    static final float GAME_OVER_LINE_WIDTH = 440f;
    static final float GAME_OVER_LINE_HEIGHT = 2.0f;
    static final int GAME_OVER_LINE_SEGMENTS = 20;
    static final float GAME_OVER_LINE_GAP_BELOW_TITLE = 20f;
    static final float GAME_OVER_LINE_R = 0.88f;
    static final float GAME_OVER_LINE_G = 0.18f;
    static final float GAME_OVER_LINE_B = 0.20f;
    static final float GAME_OVER_LINE_MAX_ALPHA = 0.90f;
    static final float GAME_OVER_CAUSE_OFFSET_Y = 140f;
    static final float GAME_OVER_CAUSE_MAX_WIDTH = 860f;
    static final float GAME_OVER_CAUSE_SCALE = 1.0f;
    static final float GAME_OVER_STATS_WIDTH = 780f;
    static final float GAME_OVER_STATS_OFFSET_Y = 82f;
    static final float GAME_OVER_STAT_LABEL_SCALE = 1.0f;
    static final float GAME_OVER_STAT_VALUE_SCALE = 1.0f;
    static final float GAME_OVER_STAT_LABEL_VALUE_GAP = 32f;
    static final float GAME_OVER_GAINED_OFFSET_Y = -28f;
    static final float GAME_OVER_GAINED_MAX_WIDTH = 860f;
    static final float GAME_OVER_GAINED_HEADER_SCALE = 1.0f;
    static final float GAME_OVER_GAINED_ROW_SCALE = 1.0f;
    static final float GAME_OVER_GAINED_HEADER_GAP = 36f;
    static final float GAME_OVER_GAINED_ROW_PITCH = 34f;
    static final int GAME_OVER_GAINED_MAX_NAMES_PER_ROW = 4;
    static final float GAME_OVER_PROMPT_OFFSET_Y = -295f;
    static final float GAME_OVER_PROMPT_SCALE = 1.0f;

    /** ゲームオーバー本文のフェードインアルファ（0..1）。 */
    static float gameOverContentAlpha(float elapsed) {
        if (elapsed <= 0f) {
            return 0f;
        }
        if (GAME_OVER_FADE_IN_DURATION <= 0f || elapsed >= GAME_OVER_FADE_IN_DURATION) {
            return 1f;
        }
        float t = elapsed / GAME_OVER_FADE_IN_DURATION;
        return t * t * (3f - 2f * t);
    }

    /** ゲームオーバー下部プロンプトのフェードイン＋緩やかな明滅アルファ（0..1）。 */
    static float gameOverPromptAlpha(float elapsed) {
        float afterDelay = elapsed - GAME_OVER_PROMPT_DELAY;
        if (afterDelay <= 0f) {
            return 0f;
        }
        float fade = GAME_OVER_PROMPT_FADE_DURATION <= 0f
                ? 1f
                : Math.min(1f, afterDelay / GAME_OVER_PROMPT_FADE_DURATION);
        float pulse = 1f;
        if (GAME_OVER_PROMPT_BLINK_PERIOD > 0f) {
            double phase = (afterDelay / GAME_OVER_PROMPT_BLINK_PERIOD) * Math.PI * 2.0;
            pulse = 0.78f + 0.22f * (float) Math.cos(phase);
        }
        return fade * pulse;
    }

    /** 「今回の挑戦で得たもの」各行の名前一覧を連結する（上限超過時は「ほかN件」を付与）。 */
    static String formatGainedNames(List<String> names, int maxDisplay) {
        if (names == null || names.isEmpty()) {
            return "";
        }
        int limit = maxDisplay > 0 ? Math.min(maxDisplay, names.size()) : names.size();
        String sep = Localization.isJapanese() ? "、" : ", ";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            if (i > 0) {
                sb.append(sep);
            }
            sb.append(names.get(i));
        }
        int remaining = names.size() - limit;
        if (remaining > 0) {
            sb.append(Localization.isJapanese() ? " " : " ");
            sb.append(Localization.t("over.gained_more", remaining));
        }
        return sb.toString();
    }

    /**
     * ゲームオーバー画面の「今回の挑戦で得たもの」に表示する行一覧を構築する（Issue #289）。
     * 各要素は {@code {項目ラベル, 値}}。該当がないカテゴリは行を出さない（空表示にしない）。
     */
    static List<String[]> buildGameOverGainedRows(RunRecord runRecord) {
        List<String[]> rows = new ArrayList<String[]>();
        if (runRecord == null) {
            return rows;
        }
        List<Encyclopedia.Title> titles = runRecord.newlyUnlockedTitlesForDisplay();
        if (!titles.isEmpty()) {
            List<String> names = new ArrayList<String>(titles.size());
            for (int i = 0; i < titles.size(); i++) {
                names.add(titles.get(i).label());
            }
            rows.add(new String[] {
                    Localization.t("over.gained_titles"),
                    formatGainedNames(names, GAME_OVER_GAINED_MAX_NAMES_PER_ROW)
            });
        }
        List<Item.Kind> items = runRecord.firstAcquiredItems();
        if (!items.isEmpty()) {
            List<String> names = new ArrayList<String>(items.size());
            for (int i = 0; i < items.size(); i++) {
                names.add(items.get(i).label());
            }
            rows.add(new String[] {
                    Localization.t("over.gained_items"),
                    formatGainedNames(names, GAME_OVER_GAINED_MAX_NAMES_PER_ROW)
            });
        }
        List<Enemy.Kind> bosses = runRecord.firstDefeatedBosses();
        if (!bosses.isEmpty()) {
            List<String> names = new ArrayList<String>(bosses.size());
            for (int i = 0; i < bosses.size(); i++) {
                names.add(bosses.get(i).label());
            }
            rows.add(new String[] {
                    Localization.t("over.gained_bosses"),
                    formatGainedNames(names, GAME_OVER_GAINED_MAX_NAMES_PER_ROW)
            });
        }
        return rows;
    }

    /** ストーリー会話 D1白バー（Issue #280）。画面下部いっぱいの純白バー＋話者1人の上半身。 */
    static final float STORY_BAR_H = 152f;
    static final float STORY_BUST_H = 560f;
    static final float STORY_BUST_X = 8f;
    static final float STORY_BUST_MAX_W = 430f;
    static final float STORY_TEXT_X = 446f;
    static final float STORY_TEXT_RIGHT_PAD = 52f;
    static final float STORY_DIM_ALPHA = 0.38f;
    static final float STORY_BUST_CROP = 0.58f;
    static final int STORY_BAR_RGB = 0xFFFFFF;
    static final int STORY_NAME_RGB = 0x55565E;
    static final int STORY_BODY_RGB = 0x1C1C22;
    /** 話者名のベースライン位置（白バー上端からの距離）。名前は本文と同じ24pxフォントで描く。 */
    static final float STORY_NAME_BASELINE_FROM_BAR_TOP = 32f;
    /** 本文のベースライン位置（話者名ベースラインからの距離）。 */
    static final float STORY_BODY_BASELINE_FROM_NAME = 40f;
    /** 会話モードに入るとき、全体（白バー＋暗転＋立ち絵＋名前・本文）がフェードインする時間（秒）。 */
    static final float STORY_ENTER_FADE_SECONDS = 0.25f;
    /** 話者・行が切り替わるとき、立ち絵と名前・本文がクロスフェードする時間（秒）。白バーはそのまま。 */
    static final float STORY_CROSSFADE_SECONDS = 0.18f;
    /** 会話モードが終わるとき、全体がフェードアウトする時間（秒）。この間は入力を受け付けない。 */
    static final float STORY_EXIT_FADE_SECONDS = 0.25f;
    /** 右下「▼」送りインジケータの半幅・高さ・中心Y（白バー下端からの距離）。形状描画でフォントグリフ非依存。 */
    static final float STORY_NEXT_HALF_W = 7f;
    static final float STORY_NEXT_H = 8.5f;
    static final float STORY_NEXT_CENTER_Y_FROM_BAR_BOTTOM = 24f;
    /** 「▼」点滅の速さ（下部メッセージ▼の 0.55 + 0.45*sin(elapsed*8) と同方式）。 */
    static final float STORY_NEXT_BLINK_SPEED = 8f;
    /** デバッグ用ストーリー一気通貫閲覧の場面インジケータ最小幅（Issue #323）。 */
    static final float STORY_BROWSE_BANNER_MIN_W = 620f;
    /** デバッグ用ストーリー一気通貫閲覧の場面インジケータ高さ（2行分）。 */
    static final float STORY_BROWSE_BANNER_H = 58f;
    /** デバッグ用ストーリー一気通貫閲覧の場面インジケータ上端余白。 */
    static final float STORY_BROWSE_BANNER_TOP_MARGIN = 14f;

    /** フェード進捗（0〜1、イーズアウト）。経過が負なら0、duration 以上で1。 */
    static float storyFadeProgress(float elapsedSeconds, float durationSeconds) {
        if (elapsedSeconds <= 0f || durationSeconds <= 0f) {
            return elapsedSeconds > 0f ? 1f : 0f;
        }
        float t = Math.min(1f, elapsedSeconds / durationSeconds);
        return 1f - (1f - t) * (1f - t);
    }

    /** 「▼」送りインジケータの点滅アルファ（下部メッセージ▼と同方式、0.10〜1.00）。 */
    static float storyNextIndicatorAlpha(float elapsedSeconds) {
        return 0.55f + 0.45f * (float) Math.sin(elapsedSeconds * STORY_NEXT_BLINK_SPEED);
    }

    /** スプラッシュ上半身（上部58%クロップ）の表示サイズ。高さ基準・幅上限つき。 */
    static float[] storyBustSize(int texW, int texH) {
        if (texW <= 0 || texH <= 0) {
            return new float[] {0f, 0f};
        }
        int cropH = Math.max(1, Math.round(texH * STORY_BUST_CROP));
        float scale = Math.min(STORY_BUST_H / cropH, STORY_BUST_MAX_W / texW);
        return new float[] {texW * scale, cropH * scale};
    }

    /** Xメニュー全部入りタブ定数（Issue #177 / #326 / #330：持ち物・スキル・ログ ｜ 図鑑・称号・ヘルプ・設定）。 */
    static final int TAB_ITEMS = 0;
    static final int TAB_SKILLS = 1;
    static final int TAB_LOG = 2;
    static final int TAB_ENCYCLOPEDIA = 3;
    static final int TAB_TITLES = 4;
    static final int TAB_HELP = 5;
    static final int TAB_SETTINGS = 6;
    static final int START_MENU_TAB_COUNT = 7;
    /** 使用頻度グループ（持ち物・スキル・ログ）と参照・設定グループ（図鑑・称号・ヘルプ・設定）の区切り位置（Issue #326）。 */
    static final int START_MENU_DIVIDER_AFTER_TAB = TAB_LOG;
    static final float START_MENU_TAB_DIVIDER_GAP = 14f;
    static final float START_MENU_TAB_BAR_W = 920f;
    static final float START_MENU_TAB_SIDE_PAD = 54f;

    /** Startポーズ専用画面の項目定数（Issue #326：「ゲームに戻る」を最上部）。 */
    static final int PAUSE_ROW_RESUME = 0;
    static final int PAUSE_ROW_SUSPEND = 1;
    static final int PAUSE_ROW_QUIT = 2;
    static final int PAUSE_ROW_COUNT = 3;
    static final int PAUSE_CONFIRM_YES = 0;
    static final int PAUSE_CONFIRM_NO = 1;
    static final int PAUSE_CONFIRM_COUNT = 2;
    /** 設定画面の項目行数（ボタンレイアウト / 既読ストーリースキップ / サウンド / 言語。Issue #240）。 */
    static final int SETTINGS_ROW_COUNT = 5;

    /** ヘルプ画面のセクション定数（Issue #241：デバイス別操作説明＋システム＋フロア）。 */
    static final int HELP_SECTION_GAMEPAD = 0;
    static final int HELP_SECTION_FIRE_TV = 1;
    static final int HELP_SECTION_KEYBOARD = 2;
    static final int HELP_SECTION_SYSTEM = 3;
    static final int HELP_SECTION_FLOOR = 4;
    static final int HELP_SECTION_COUNT = 5;
    static final float HELP_PANEL_W = 900f;
    static final float HELP_PANEL_H = 588f;
    static final float HELP_SECTION_BAR_TOP_OFFSET = 52f;
    static final float HELP_SECTION_BAR_H = 32f;
    static final float HELP_TOP_DIVIDER_OFFSET = 94f;
    static final float HELP_HEADING_OFFSET = 112f;
    static final float HELP_BODY_TOP_OFFSET = 148f;
    static final float HELP_LINE_H = 32f;
    static final float HELP_FOOTER_DIVIDER_OFFSET = 46f;

    /** ログ履歴画面の1ページ表示行数（Issue #177）。 */
    static final int LOG_VISIBLE_ROWS = 12;

    /** Startメニューのタブインデックスを循環移動する（Issue #177）。 */
    static int cycleStartMenuTab(int current, int delta) {
        int base = (current < 0 || current >= START_MENU_TAB_COUNT) ? TAB_ITEMS : current;
        return ((base + delta) % START_MENU_TAB_COUNT + START_MENU_TAB_COUNT) % START_MENU_TAB_COUNT;
    }

    /** メニュー区切り線の色（情報階層と選択肢を分ける。Issue #182）。 */
    private static final Color MENU_DIVIDER_COLOR = new Color(0.45f, 0.55f, 0.72f, 0.45f);
    /** クイックアクション詳細欄の文字色定数（毎フレームの Color 生成を回避。Issue #305）。 */
    private static final Color QUICK_TITLE_DISABLED_COLOR = new Color(0.56f, 0.58f, 0.64f, 1f);
    private static final Color QUICK_META_USABLE_COLOR = new Color(0.84f, 0.92f, 1f, 1f);
    private static final Color QUICK_META_DISABLED_COLOR = new Color(0.55f, 0.57f, 0.63f, 1f);
    private static final Color QUICK_DESC_USABLE_COLOR = new Color(0.92f, 0.94f, 0.96f, 1f);
    private static final Color QUICK_DESC_DISABLED_COLOR = new Color(0.52f, 0.54f, 0.60f, 1f);
    private static final Color QUICK_ITEM_ACCENT_COLOR = new Color(1.00f, 0.76f, 0.24f, 1f);
    private static final Color QUICK_DP_ACCENT_COLOR = new Color(0.28f, 0.84f, 1.00f, 1f);
    private static final Color QUICK_STANDBY_ACCENT_COLOR = new Color(0.68f, 0.74f, 0.86f, 1f);
    private static final Color QUICK_ACTION_ITEM_COLOR = new Color(1.00f, 0.90f, 0.54f, 1f);
    private static final Color QUICK_ACTION_DP_COLOR = new Color(0.56f, 0.94f, 1.00f, 1f);
    /** クイックアクション帯スクロールUIの定数パレット・アニメ定数（毎フレームの Color 生成を回避。Issue #319）。 */
    static final float QUICK_BELT_SCROLL_DURATION = 0.12f;
    static final float QUICK_CONFIRM_BLINK_SPEED = 5.2f;
    private static final Color QUICK_SHADOW = new Color(0.00f, 0.00f, 0.00f, 0.38f);
    private static final Color QUICK_ITEM_BG_DIM = new Color(0.07f, 0.10f, 0.16f, 0.82f);
    private static final Color QUICK_ITEM_BG_ACTIVE = new Color(0.07f, 0.21f, 0.43f, 0.90f);
    private static final Color QUICK_SKILL_BG_DIM = new Color(0.17f, 0.08f, 0.10f, 0.82f);
    private static final Color QUICK_SKILL_BG_ACTIVE = new Color(0.43f, 0.10f, 0.13f, 0.90f);
    private static final Color QUICK_BOTTOM_BG_DIM = new Color(0.09f, 0.11f, 0.16f, 0.88f);
    private static final Color QUICK_BORDER_DIM = new Color(0.56f, 0.63f, 0.75f, 0.62f);
    private static final Color QUICK_BORDER_ITEM_ACTIVE = new Color(0.38f, 0.68f, 1.00f, 0.96f);
    private static final Color QUICK_BORDER_SKILL_ACTIVE = new Color(0.95f, 0.36f, 0.38f, 0.96f);
    private static final Color QUICK_AREA_ITEM_TITLE_DIM = new Color(0.64f, 0.74f, 0.86f, 0.88f);
    private static final Color QUICK_AREA_ITEM_TITLE_ACTIVE = new Color(0.76f, 0.88f, 1.00f, 1.00f);
    private static final Color QUICK_AREA_SKILL_TITLE_DIM = new Color(0.84f, 0.56f, 0.58f, 0.88f);
    private static final Color QUICK_AREA_SKILL_TITLE_ACTIVE = new Color(1.00f, 0.72f, 0.72f, 1.00f);
    private static final Color QUICK_SLOT_BG = new Color(0.07f, 0.09f, 0.14f, 0.76f);
    private static final Color QUICK_SLOT_BG_SELECTED = new Color(0.42f, 0.28f, 0.06f, 0.62f);
    private static final Color QUICK_SLOT_BORDER = new Color(0.64f, 0.72f, 0.84f, 0.54f);
    private static final Color QUICK_SLOT_BORDER_SELECTED = new Color(0.98f, 0.72f, 0.18f, 0.96f);
    private static final Color QUICK_SLOT_CHIP_BG_DIM = new Color(0.11f, 0.15f, 0.23f, 0.94f);
    private static final Color QUICK_SLOT_CHIP_BG_ACTIVE = new Color(0.10f, 0.24f, 0.46f, 0.96f);
    private static final Color QUICK_SLOT_DASH_COLOR = new Color(0.58f, 0.66f, 0.78f, 0.66f);
    private static final Color QUICK_PILL_BG_USABLE = new Color(0.99f, 0.72f, 0.16f, 0.98f);
    private static final Color QUICK_PILL_BG_DISABLED = new Color(0.40f, 0.43f, 0.50f, 0.86f);
    private static final Color QUICK_SLOT_INK_DARK = new Color(0.10f, 0.07f, 0.02f, 1f);
    private static final Color QUICK_SLOT_ITEM_TEXT = new Color(0.88f, 0.92f, 0.97f, 0.92f);
    private static final Color QUICK_SLOT_ITEM_FADE = new Color(0.76f, 0.82f, 0.90f, 0.42f);
    private static final Color QUICK_SLOT_CAT_TEXT = new Color(0.84f, 0.90f, 0.98f, 0.96f);
    private static final Color QUICK_SKILL_KEY_CYAN = new Color(0.32f, 0.90f, 0.96f, 0.96f);
    private static final Color QUICK_CONFIRM_GREEN = new Color(0.36f, 0.89f, 0.52f, 1.00f);
    private static final Color QUICK_CONFIRM_GLOW = new Color(0.36f, 0.89f, 0.52f, 0.28f);
    private static final Color QUICK_CONFIRM_DIM_BG = new Color(0.15f, 0.18f, 0.24f, 0.76f);
    private static final Color QUICK_CONFIRM_DIM_BORDER = new Color(0.46f, 0.50f, 0.58f, 0.72f);
    private static final Color QUICK_CONFIRM_DIM_TEXT = new Color(0.52f, 0.56f, 0.64f, 0.88f);
    private static final Color QUICK_SUB_TEXT_COLOR = new Color(0.76f, 0.82f, 0.90f, 0.82f);

    /** クイックアクションUIのアニメ用軽量状態（ゼロGC。Issue #319 / #631）。 */
    float quickAnimTime = 0f;
    QuickActionSelector.Mode quickPrevMode = QuickActionSelector.Mode.NONE;
    int quickPrevSlot = -1;
    int quickPrevItemIndex = -1;
    int quickPrevSkill = -1;
    float quickItemScrollTimer = 0f;
    float quickSkillScrollTimer = 0f;
    int quickSkillScrollDir = 0;
    private static final Color SKILL_DP_BADGE_COLOR = new Color(0.45f, 0.90f, 1.00f, 1f);
    /** メニュー共通の左右余白と▶カーソル領域幅（固定X座標で行頭ずれを防止。Issue #182）。 */
    static final float MENU_PAD_X = 20f;
    static final float MENU_CURSOR_SIZE = 11f;
    static final float MENU_CURSOR_GUTTER = 22f;
    static final float MENU_TEXT_X_OFFSET = MENU_PAD_X + MENU_CURSOR_GUTTER;

    /** 選択行の左側に「▶」三角形カーソルを描く（フォント未収録でも全プラットフォームで均一表示。Issue #182）。 */
    private void drawSelectionCursor(float x, float centerY, float size, Color color) {
        shapes.setColor(color);
        float halfH = size * 0.52f;
        shapes.triangle(x, centerY + halfH, x, centerY - halfH, x + size, centerY);
    }

    /** パネル内の水平区切り線を描く（Issue #182 / #453）。 */
    private void drawDivider(float x0, float panelW, float y) {
        UiTheme.drawDivider(shapes, x0 + UiTheme.SPACE_MD, panelW - UiTheme.SPACE_MD * 2f, y);
    }

    /** 持ち物リスト行の表示テキスト（トルネコ式：行頭[E]＋アイテム名・強化値・個数。未装備行も同幅空白で左端を揃える。Issue #182 / #483）。 */
    static String formatInventoryRowLabel(Item item, boolean equipped) {
        return formatEquippedPrefix(equipped) + formatInventoryItemBody(item);
    }

    /** 未装備行の行頭スペーサー（"[E] " と同文字数でテキスト上の左端を揃える。Issue #483）。 */
    static final String UNEQUIPPED_PREFIX_SPACER = "    ";

    /** 装備中マーカーの行頭プレフィックス（装備中 "[E] " / 未装備 "    "、Issue #483）。 */
    static String formatEquippedPrefix(boolean equipped) {
        return equipped ? Localization.t("npc.tag_equipped") + " " : UNEQUIPPED_PREFIX_SPACER;
    }

    /** 持ち物リスト行のアイテム本体テキスト（名前・強化値・個数のみ、行頭マーカー除く。Issue #182 / #483）。 */
    static String formatInventoryItemBody(Item item) {
        StringBuilder sb = new StringBuilder();
        sb.append(item.kind.label());
        String enhTag = Item.formatEnhanceTag(item.enhanceLevel);
        if (!enhTag.isEmpty()) {
            sb.append(enhTag);
        }
        if (item.count > 1) {
            sb.append(" x").append(item.count);
        }
        return sb.toString();
    }

    /** 持ち物下部説明エリア1行目（選択中アイテムの効果・割引シール情報。Issue #182）。 */
    static String formatInventoryEffectLine(Item it) {
        String desc;
        if (it.kind.percentDamageItem) {
            desc = Localization.t("inv.percent", (int) Math.round(it.kind.percentDamage()));
        } else if (it.kind.fixedDamageItem) {
            desc = Localization.t("inv.fixed", it.kind.fixedDamage());
        } else if (it.kind.statusKind != null) {
            desc = Localization.t(it.kind.statusSelf
                            ? "inv.status_self" : "inv.status_throw",
                    it.kind.statusKind.label(), it.kind.statusDuration);
        } else if (it.kind.type == Item.Type.CONSUMABLE) {
            if (it.kind == Item.Kind.POLISHING_AGENT) {
                desc = Localization.t("inv.polish");
            } else {
                desc = formatConsumableEffectLine(it.effectiveHeal(), it.effectiveDopamine());
            }
        } else if (it.kind.type == Item.Type.WEAPON) {
            desc = Localization.t("inv.atk", it.effectiveAttackBonus())
                    + Item.formatEnhancePercentTag(it.enhanceLevel);
            String fx = it.formatEffectsSummary();
            if (!fx.isEmpty()) {
                desc += "  " + fx;
            }
            if (it.kind.specialWeapon) {
                desc += Localization.t("inv.special",
                        (int) Math.round(it.kind.procChance() * 100),
                        it.kind.procFixedDamage());
            }
        } else if (it.kind.type == Item.Type.ARROW) {
            desc = Localization.t("inv.arrow", it.kind.throwRange);
        } else {
            desc = Localization.t("inv.def", it.effectiveDefenseBonus())
                    + Item.formatEnhancePercentTag(it.enhanceLevel);
            String fx = it.formatEffectsSummary();
            if (!fx.isEmpty()) {
                desc += "  " + fx;
            }
        }
        if (it.comboEffect != null) {
            desc += "  [" + it.comboEffect.labelWithRate(it.comboBonusPercent) + "]";
        }
        // Issue #222: discounted フラグはマイナス強化値へ統一済み
        return desc;
    }

    /** L1クロス選択詳細パネルのメタ行（残数・使用可否など、効果行と重複しない情報。Issue #261）。 */
    static String formatQuickActionItemMeta(Item sel, int qty, boolean usable) {
        if (sel.kind.type == Item.Type.WEAPON) {
            return Localization.t("quick.item.weapon_range_note")
                    + "  /  " + Localization.t(usable ? "quick.usable" : "quick.disabled");
        } else if (sel.kind.type == Item.Type.ARROW) {
            return Localization.t("quick.item.ranged_qty", qty)
                    + "  /  " + Localization.t("quick.usable");
        } else {
            return Localization.t("quick.item.other_meta", qty)
                    + "  /  " + Localization.t(usable ? "quick.usable" : "quick.disabled");
        }
    }

    /** 持ち物下部説明エリア2行目：アイテムカテゴリ表示（クイックアクションと共通分類、Issue #333）。 */
    static String formatInventoryMetaLine(Item it) {
        return Localization.t("inv.category", it.kind.category().label());
    }

    /** 持ち物下部説明エリア：基本ステータス行（カテゴリ＋攻撃／防御または消費効果。Issue #523）。 */
    static String formatInventoryBaseStatsLine(Item it) {
        String cat = Localization.t("inv.category", it.kind.category().label());
        if (it.kind.type == Item.Type.WEAPON) {
            return cat + "  " + Localization.t("inv.atk", it.effectiveAttackBonus())
                    + Item.formatEnhancePercentTag(it.enhanceLevel);
        }
        if (it.kind.type == Item.Type.ARMOR) {
            return cat + "  " + Localization.t("inv.def", it.effectiveDefenseBonus())
                    + Item.formatEnhancePercentTag(it.enhanceLevel);
        }
        return cat + "  " + formatInventoryEffectLine(it);
    }

    /**
     * 持ち物下部説明エリアの「効果」サブセクション行リスト（Issue #523）。
     * 効果の出自（合成効果／付与効果）や期待値はユーザーへ表示しない。
     * 既存 {@link #formatInventoryEffectLine(Item)} は他画面と共用のため変更しない。
     */
    static List<String> formatInventoryDetailEffectLines(Item it) {
        List<String> lines = new ArrayList<String>();
        if (it == null || (it.kind.type != Item.Type.WEAPON && it.kind.type != Item.Type.ARMOR)) {
            return lines;
        }
        for (int i = 0; i < it.effects.size(); i++) {
            ItemEffect fx = it.effects.get(i);
            if (fx.kind == ItemEffect.Kind.SLAYER && fx.targetCategory != null) {
                lines.add(Localization.t("inv.effect_slayer_detail", fx.targetCategory.label()));
            } else {
                lines.add(fx.label());
            }
        }
        if (it.kind.type == Item.Type.WEAPON && it.kind.specialWeapon) {
            lines.add(Localization.t("inv.special",
                    (int) Math.round(it.kind.procChance() * 100),
                    it.kind.procFixedDamage()).trim());
        }
        if (it.comboEffect != null) {
            lines.add(it.comboEffect.inventoryDetailLabel(it.comboBonusPercent));
        }
        return lines;
    }

    /** 持ち物画面ヘッダ高さ（タイトル＋HP／強さ内訳バッジ＋区切り。上部装備2行を削除、Issue #523）。 */
    static final float INVENTORY_HEADER_H = 66f;
    /** 持ち物画面下部説明エリア高さ（基本情報＋効果サブセクション＋フッター、Issue #523）。 */
    static final float INVENTORY_DESC_H = 148f;
    /** 持ち物画面ヘッダの区切り線 Y オフセット（上端 y0 からの距離）。 */
    static final float INVENTORY_TOP_DIVIDER_OFFSET = 54f;
    /** 持ち物画面ヘッダ 武器行／防具行のベースライン Y オフセット（互換定数）。 */
    static final float INVENTORY_HEADER_WPN_OFFSET = 54f;
    static final float INVENTORY_HEADER_ARM_OFFSET = 78f;

    /**
     * 持ち物画面ヘッダの装備1行（武器／防具）を整形する（Issue #237 案A）。
     * <ul>
     *   <li>装備中の強化値・基本ボーナス・付与効果（{@link Item#formatEffectsSummary()}）・
     *       特殊武器発動情報・組み合わせ効果（{@code [効果名 発動率%]}）を1行で表示する。</li>
     *   <li>幅が足りない場合でも、組み合わせ効果サフィックスが切り捨てで消えないよう
     *       先に前半（名前・基本情報）側を切り詰める。</li>
     * </ul>
     */
    static String formatEquippedHeaderLine(String slotLabel, Item it,
                                           float maxW, TextWidthMeasurer measurer) {
        if (it == null) {
            return slotLabel + ": -";
        }
        StringBuilder prefix = new StringBuilder();
        prefix.append(slotLabel).append(": ").append(it.kind.label())
                .append(Item.formatEnhanceTag(it.enhanceLevel));
        if (it.kind.type == Item.Type.WEAPON) {
            prefix.append(" (").append(Localization.t("inv.atk", it.effectiveAttackBonus()))
                    .append(Item.formatEnhancePercentTag(it.enhanceLevel)).append(")");
        } else {
            prefix.append(" (").append(Localization.t("inv.def", it.effectiveDefenseBonus()))
                    .append(Item.formatEnhancePercentTag(it.enhanceLevel)).append(")");
        }
        String fx = it.formatEffectsSummary();
        if (!fx.isEmpty()) {
            prefix.append("  ").append(fx);
        }
        if (it.kind.type == Item.Type.WEAPON && it.kind.specialWeapon) {
            prefix.append(Localization.t("inv.special",
                    (int) Math.round(it.kind.procChance() * 100),
                    it.kind.procFixedDamage()));
        }
        String suffix = it.comboEffect != null
                ? "  [" + it.comboEffect.labelWithRate(it.comboBonusPercent) + "]"
                : "";
        String full = prefix.toString() + suffix;
        if (measurer == null || maxW <= 0f || measurer.measure(full) <= maxW) {
            return full;
        }
        if (suffix.isEmpty()) {
            return truncateToWidth(full, maxW, measurer);
        }
        float suffixW = measurer.measure(suffix);
        if (suffixW >= maxW) {
            return truncateToWidth(suffix.trim(), maxW, measurer);
        }
        String fittedPrefix = truncateToWidth(prefix.toString(), maxW - suffixW, measurer);
        return fittedPrefix + suffix;
    }

    /**
     * テキストの描画Y（libGDX BitmapFont 上端基準）と capHeight から、
     * テキストおよびカーソルの縦中心Y座標を返す（Issue #500）。
     */
    static float selectionRowCenterY(float baselineY, float capHeight) {
        return baselineY - capHeight * 0.5f;
    }

    /**
     * テキストの描画Y・capHeight・行高から、選択背景ボックスの下端Y座標を返す（Issue #500）。
     * 選択背景中心・テキスト中心・カーソル中心の3者を常に一致させる。
     */
    static float selectionRowBottomY(float baselineY, float capHeight, float rowH) {
        return selectionRowCenterY(baselineY, capHeight) - rowH * 0.5f;
    }

    /** 持ち物パネルの合計高さを計算する（装備の有無によらず一定。Issue #237）。 */
    static float inventoryPanelHeight(int itemRows, float lineH) {
        return INVENTORY_HEADER_H + itemRows * lineH + INVENTORY_DESC_H;
    }

    static float inventoryRowBaseline(float y0, float lineH, int row) {
        return y0 - 70f - row * lineH;
    }

    static float encyclopediaRowBaseline(float y0, float lineH, int row) {
        return y0 - 84f - row * lineH;
    }

    /** 称号タブのテーブル列見出し高さ（Issue #446）。 */
    static final float TITLE_TABLE_HEADER_H = 28f;
    /** 称号テーブル列間の余白（px、Issue #446）。 */
    static final float TITLE_COL_GAP = 14f;
    /** 称号テーブルの固定幅「E」列幅（px、Issue #446 / #711）。 */
    static final float TITLE_EQUIP_COL_W = 44f;

    /** タブに応じた行ベースラインY座標（称号タブは列見出し分だけ下へオフセット、Issue #446）。 */
    static float encyclopediaRowBaselineForTab(float y0, float lineH, int tab, int row) {
        if (tab == 1) {
            return y0 - 84f - TITLE_TABLE_HEADER_H - row * lineH;
        }
        return encyclopediaRowBaseline(y0, lineH, row);
    }

    /**
     * 称号一覧テーブルの固定列レイアウトを返す（Issue #446）。
     * 戻り値: {equipX, equipW, nameX, nameW, effectX, effectW, condX, condW}。
     * {@code inDungeon == true} の場合は解放条件列を非表示（condX=0, condW=0）とし、3列で横幅を活用する。
     */
    static float[] computeTitleTableColumns(float x0, float panelW, boolean inDungeon) {
        return computeTitleTableColumns(x0, panelW, inDungeon, new float[8]);
    }

    /**
     * 称号一覧テーブルの固定列レイアウトを {@code out} に書き込んで返す（毎フレーム確保回避、Issue #629）。
     * {@code out} が null または長さ 8 未満の場合は新規配列を確保して返す。
     */
    static float[] computeTitleTableColumns(float x0, float panelW, boolean inDungeon, float[] out) {
        float[] cols = (out != null && out.length >= 8) ? out : new float[8];
        float left = x0 + MENU_TEXT_X_OFFSET;
        float right = x0 + panelW - MENU_PAD_X;
        float equipX = left;
        float equipW = TITLE_EQUIP_COL_W;
        float nameX = equipX + equipW + TITLE_COL_GAP;
        float rem = Math.max(60f, right - nameX);
        if (inDungeon) {
            float nameW = Math.round((rem - TITLE_COL_GAP) * 0.44f);
            float effectX = nameX + nameW + TITLE_COL_GAP;
            float effectW = Math.max(40f, right - effectX);
            cols[0] = equipX;
            cols[1] = equipW;
            cols[2] = nameX;
            cols[3] = nameW;
            cols[4] = effectX;
            cols[5] = effectW;
            cols[6] = 0f;
            cols[7] = 0f;
            return cols;
        }
        float avail = rem - TITLE_COL_GAP * 2f;
        float nameW = Math.round(avail * 0.30f);
        float effectX = nameX + nameW + TITLE_COL_GAP;
        float effectW = Math.round(avail * 0.33f);
        float condX = effectX + effectW + TITLE_COL_GAP;
        float condW = Math.max(40f, right - condX);
        cols[0] = equipX;
        cols[1] = equipW;
        cols[2] = nameX;
        cols[3] = nameW;
        cols[4] = effectX;
        cols[5] = effectW;
        cols[6] = condX;
        cols[7] = condW;
        return cols;
    }

    /** 称号一覧の1行分の各列テキストを返す（inDungeon時は3列、タイトル画面時は4列。Issue #446）。 */
    static String[] formatTitleTableCells(Encyclopedia.Title t, boolean equipped, boolean inDungeon) {
        String badge = equipped ? Localization.t("enc.title_badge_equipped") : "";
        String name = t.label();
        String effect = t.buffLabel();
        if (inDungeon) {
            return new String[]{badge, name, effect};
        }
        return new String[]{badge, name, effect, t.conditionLabel()};
    }

    static float shopMenuRowBaseline(float y0, float lineH, int row) {
        return y0 - 108f - row * lineH;
    }

    static float npcDepositRowBaseline(float y0, float lineH, int visIdx) {
        return y0 - 134f - visIdx * lineH;
    }

    static float stairsConfirmRowBaseline(float y0, float lineH, int row) {
        return y0 - 86f - row * lineH;
    }

    private final OrthographicCamera camera;
    private final SpriteBatch batch;
    private final ShapeRenderer shapes;
    private final GlyphLayout layout;

    /** 毎フレームの割り当てを避けるための再利用ジオメトリ配列。 */
    private final float[] titleMenuGeom = new float[5];
    private final float[] inventoryGeom = new float[9];
    private final float[] stairsConfirmGeom = new float[5];
    private final float[] infoDeskMenuGeom = new float[5];
    private final float[] shopMenuGeom = new float[5];
    private final float[] npcMenuGeom = new float[5];
    private final float[] encyclopediaGeom = new float[5];
    private final float[] logHistoryGeom = new float[5];
    private final float[] settingsMenuGeom = new float[5];
    private final float[] skillsMenuGeom = new float[5];
    private final float[] startTabBarGeom = new float[4];
    private final float[] pauseMenuGeom = new float[5];
    private final float[] helpPanelGeom = new float[4];
    private final float[] helpSectionBarGeom = new float[4];
    /** 中央バナーのグラデーションライン描画用 Color（毎フレームのアロケーション回避、Issue #287）。 */
    private final Color centerLineLeft = new Color();
    private final Color centerLineRight = new Color();

    /** 下部メッセージの省略結果キャッシュ（退場行スロット含む。毎フレームの計測・文字列生成を避ける。Issue #188 / #279 / #620 / #637）。 */
    private final String[] cachedStatusRaw = new String[NotificationBanner.MAX_BOTTOM_LINES + 1];
    private final String[] cachedStatusFitted = new String[NotificationBanner.MAX_BOTTOM_LINES + 1];
    private final float[] cachedStatusMaxW = new float[NotificationBanner.MAX_BOTTOM_LINES + 1];
    private final Object[] cachedStatusFont = new Object[NotificationBanner.MAX_BOTTOM_LINES + 1];

    /**
     * ストーリー会話のフェード状態（描画側で入場・行切替・退場を検出する）。
     * storyEvent が表示中（退場フェード中はそのスナップショット）、prevStoryEvent が
     * クロスフェードで消えていく前行。null なら会話UIは完全に非表示。
     */
    private StoryManager.Event storyEvent = null;
    private int storyLineIndex = -1;
    private StoryManager.Event prevStoryEvent = null;
    private int prevStoryLineIndex = -1;
    private boolean storyEntering = false;
    private boolean storyExiting = false;
    private float storyEnterElapsed = 0f;
    private float storyLineElapsed = 0f;
    private float storyExitElapsed = 0f;
    private float storyTotalElapsed = 0f;

    /** 会話モード終了のフェードアウト中か（この間は入力を受け付けない）。 */
    boolean isStoryExiting() {
        return storyExiting;
    }

    /** ストーリー描画のフェード状態・前回スナップショットを即座に初期化する（死亡・リスタート用、Issue #349）。 */
    void resetStoryState() {
        storyEvent = null;
        storyLineIndex = -1;
        prevStoryEvent = null;
        prevStoryLineIndex = -1;
        storyEntering = false;
        storyExiting = false;
        storyEnterElapsed = 0f;
        storyExitElapsed = 0f;
        storyLineElapsed = 0f;
        storyTotalElapsed = 0f;
    }

    /** BitmapFont と共有 GlyphLayout を紐付ける再利用可能な幅計測器（Issue #491）。 */
    private static final class FontTextWidthMeasurer implements TextWidthMeasurer {
        private final BitmapFont font;
        private final GlyphLayout layout;

        FontTextWidthMeasurer(BitmapFont font, GlyphLayout layout) {
            this.font = font;
            this.layout = layout;
        }

        @Override
        public float measure(String text) {
            layout.setText(font, text);
            return layout.width;
        }
    }

    /** BitmapFont ごとにキャッシュした TextWidthMeasurer（描画ループの毎フレーム生成削減、Issue #491）。 */
    private final List<FontTextWidthMeasurer> fontMeasurerCache = new ArrayList<FontTextWidthMeasurer>(4);

    /** drawQuickActionSelector() で毎フレーム再利用するワークバッファ（Issue #491）。 */
    private final QuickActionLayout quickLayoutBuf = new QuickActionLayout();
    @SuppressWarnings("unchecked")
    private final ArrayList<Item>[] quickSlotLists = new ArrayList[QuickActionSelector.SLOT_COUNT];
    private final boolean[] quickSkillUsable = new boolean[QuickActionSelector.DP_SKILL_COUNT];
    private final float[] quickChipX = new float[QuickActionSelector.SLOT_COUNT];
    private final float[] quickChipY = new float[QuickActionSelector.SLOT_COUNT];
    private final int[] quickItemBeltBuf = new int[3];
    private final int[] quickSkillBeltBuf = new int[3];
    private final QuickActionRenderCache quickActionCache = new QuickActionRenderCache();
    private final EncyclopediaRenderCache encyclopediaCache = new EncyclopediaRenderCache();

    /** ミニマップ静的レイヤーのテクスチャキャッシュ（Issue #305）。 */
    private Pixmap minimapPixmap;
    private Texture minimapTexture;
    private int minimapCacheW = -1;
    private int minimapCacheH = -1;
    private Floor minimapCacheFloor;
    private boolean minimapCacheFullOverlay;
    private int minimapCacheVersion = Integer.MIN_VALUE;
    private int[] minimapTileRgbaCache;
    private boolean[] minimapFacilityDiscoveredCache;
    private int minimapFacilityCacheCount = -1;

    MallOverlayRenderer(OrthographicCamera camera, SpriteBatch batch,
                        ShapeRenderer shapes, GlyphLayout layout) {
        this.camera = camera;
        this.batch = batch;
        this.shapes = shapes;
        this.layout = layout;
        for (int i = 0; i < cachedStatusMaxW.length; i++) {
            cachedStatusMaxW[i] = -1f;
        }
        for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
            this.quickSlotLists[s] = new ArrayList<Item>();
        }
    }

    /** キャッシュ用に確保した GPU / Pixmap リソースおよびワークバッファ参照を解放する（Issue #305 / #491）。 */
    void dispose() {
        disposeMinimapCache();
        fontMeasurerCache.clear();
        for (int s = 0; s < quickSlotLists.length; s++) {
            quickSlotLists[s].clear();
        }
    }

    private void disposeMinimapCache() {
        if (minimapTexture != null) {
            minimapTexture.dispose();
            minimapTexture = null;
        }
        if (minimapPixmap != null) {
            minimapPixmap.dispose();
            minimapPixmap = null;
        }
        minimapCacheW = -1;
        minimapCacheH = -1;
        minimapCacheFloor = null;
        minimapCacheFullOverlay = false;
        minimapCacheVersion = Integer.MIN_VALUE;
        minimapTileRgbaCache = null;
        minimapFacilityDiscoveredCache = null;
        minimapFacilityCacheCount = -1;
    }

    /** タイトルメニューの矩形（描画とタップ判定で共通。Issue #30）。
     * 戻り値: {左端x, 下端y, 幅, 高さ, 行間隔}。 */
    float[] titleMenuGeometry() {
        float left = camera.position.x - MallScreen.VIEW_W / 2f;
        float bottom = camera.position.y - MallScreen.VIEW_H / 2f;
        titleMenuGeom[0] = left + 40f;
        titleMenuGeom[1] = bottom + 30f;
        titleMenuGeom[2] = 360f;
        titleMenuGeom[3] = 244f;
        titleMenuGeom[4] = 52f;
        return titleMenuGeom;
    }

    /** 持ち物一覧の列数を返す（11個以上で2列表示。Issue #76 / #130）。 */
    static int inventoryColumns(int inventorySize) {
        return inventorySize > 10 ? 2 : 1;
    }

    /** 持ち物一覧の1列あたり行数を返す（Issue #76 / #130）。 */
    static int inventoryItemRows(int inventorySize) {
        int columns = inventoryColumns(inventorySize);
        return Math.max(1, (inventorySize + columns - 1) / columns);
    }

    /**
     * 持ち物一覧の2列表示時に左右キーで反対の列へカーソルを移動した先のインデックスを返す（Issue #130）。
     * 1列表示（10個以下）や空リストのときは元のインデックスをそのまま返す。
     * 左列から右列へ移る際に対応する行がない場合は右列の末尾（inventorySize - 1）へ丸める。
     */
    static int moveInventoryColumn(int selectedItem, int inventorySize) {
        if (inventorySize <= 0 || inventoryColumns(inventorySize) < 2) {
            return selectedItem;
        }
        int itemRows = inventoryItemRows(inventorySize);
        if (selectedItem < itemRows) {
            return Math.min(selectedItem + itemRows, inventorySize - 1);
        }
        return selectedItem - itemRows;
    }

    /** 持ち物一覧パネルの矩形とレイアウト情報（描画とタップ判定で共通。Issue #30 / #182）。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高, 列数, 列あたり行数, 列幅, 予備(0)}。 */
    float[] inventoryGeometry(int inventorySize) {
        float cx = camera.position.x;
        float cy = camera.position.y;
        float lineH = 34f;
        // 持ち物上限24個（Issue #76）：11個以上は2列表示（最大12行×2列）にして画面に収める。
        int columns = inventoryColumns(inventorySize);
        int itemRows = inventoryItemRows(inventorySize);
        // トルネコ式（名前のみ一覧＋下部説明）により2列でも860px（タブバー幅と統一）に余裕で収まる（Issue #182）。
        float panelW = columns == 2 ? 860f : 680f;
        float colW = (panelW - 32f) / columns;
        // ヘッダ(タイトル+武器行+防具行+区切り) 128px + アイテム行 + 下部説明2行(区切り含む) 86px
        float panelH = inventoryPanelHeight(itemRows, lineH);
        float topLimit = cy + MallScreen.VIEW_H / 2f - 58f;
        float y0 = Math.min(cy + panelH / 2f - 14f, topLimit);
        inventoryGeom[0] = cx - panelW / 2f;
        inventoryGeom[1] = y0;
        inventoryGeom[2] = panelW;
        inventoryGeom[3] = panelH;
        inventoryGeom[4] = lineH;
        inventoryGeom[5] = columns;
        inventoryGeom[6] = itemRows;
        inventoryGeom[7] = colW;
        inventoryGeom[8] = 0f;
        return inventoryGeom;
    }

    /** 図鑑・称号パネルの定数群（調整可能、Issue #150 / #286）。 */
    static final float ENCYCLOPEDIA_PANEL_W = 960f;
    static final float ENCYCLOPEDIA_LINE_H = 34f;
    static final int ENCYCLOPEDIA_VISIBLE_ROWS = 13;
    static final float ENCYCLOPEDIA_HEADER_H = 58f;
    static final float ENCYCLOPEDIA_BOTTOM_PAD = 46f;
    static final float ENCYCLOPEDIA_FOOTER_H = 34f;
    /** 左ペイン（一覧）の幅（Issue #286）。 */
    static final float ENCYCLOPEDIA_LIST_W = 360f;
    static final float ENCYCLOPEDIA_RIGHT_PAD = 18f;
    static final float ENCYCLOPEDIA_ART_BOX_W = 220f;
    static final float ENCYCLOPEDIA_ART_BOX_H = 440f;
    static final float ENCYCLOPEDIA_ART_INNER_PAD = 12f;
    /** 正面スプライトへフォールバックする際の最大描画サイズ（ドット絵の過拡大防止、Issue #286）。 */
    static final float ENCYCLOPEDIA_FALLBACK_MAX_SIZE = 180f;
    static final float ENCYCLOPEDIA_INFO_GAP = 20f;
    static final float ENCYCLOPEDIA_INFO_LINE_H = 26f;
    static final float ENCYCLOPEDIA_INFO_SECTION_GAP = 10f;
    /** 黒シルエットがはっきり視認できるよう、立ち絵枠に敷く薄スレート背景色（Issue #286）。 */
    static final float ENCYCLOPEDIA_ART_BG_R = 0.20f;
    static final float ENCYCLOPEDIA_ART_BG_G = 0.23f;
    static final float ENCYCLOPEDIA_ART_BG_B = 0.30f;
    static final float ENCYCLOPEDIA_ART_BG_A = 0.85f;
    /** 図鑑・称号ヘッダ内のタブ数・固定幅・間隔（Issue #227：ラベル重複排除と位置ずれ防止）。 */
    static final int ENCYCLOPEDIA_TAB_COUNT = 2;
    static final float ENCYCLOPEDIA_TAB_W = 160f;
    static final float ENCYCLOPEDIA_TAB_GAP = 12f;

    /** 図鑑右ペイン描画用の再利用矩形配列（毎フレームのアロケーション回避）。 */
    private final float[] encyclopediaArtRect = new float[4];
    private final float[] encyclopediaInfoRect = new float[4];
    /** 称号一覧テーブル列レイアウト用の再利用配列（Issue #629）。 */
    private final float[] titleTableCols = new float[8];

    /** 図鑑・称号ヘッダの各タブ枠の左端X座標を返す（選択状態に依存しない固定位置、Issue #227）。 */
    static float encyclopediaTabX(float panelX, int tabIndex) {
        return panelX + MENU_PAD_X + tabIndex * (ENCYCLOPEDIA_TAB_W + ENCYCLOPEDIA_TAB_GAP);
    }

    /** 図鑑・称号ヘッダのタブ表示ラベルを返す（[] 装飾なし・選択状態非依存、Issue #227）。 */
    static String encyclopediaTabLabel(int tabIndex) {
        return tabIndex == 0 ? Localization.t("enc.tab_records") : Localization.t("enc.tab_titles");
    }

    /** 図鑑・称号ヘッダ上のX座標に対応するタブindex（0 or 1）を返す。タブ枠外なら -1。 */
    static int encyclopediaTabAtX(float panelX, float wx) {
        for (int i = 0; i < ENCYCLOPEDIA_TAB_COUNT; i++) {
            float tx = encyclopediaTabX(panelX, i);
            if (wx >= tx && wx <= tx + ENCYCLOPEDIA_TAB_W) {
                return i;
            }
        }
        return -1;
    }

    /** 図鑑・称号パネルの矩形を計算する（OpenGL非依存・テスト用、Issue #286）。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。 */
    static float[] computeEncyclopediaGeometry(float camX, float camY, float[] out) {
        float panelW = ENCYCLOPEDIA_PANEL_W;
        float lineH = ENCYCLOPEDIA_LINE_H;
        float panelH = 84f + (ENCYCLOPEDIA_VISIBLE_ROWS - 1) * lineH + 23f + ENCYCLOPEDIA_BOTTOM_PAD;
        float topLimit = camY + MallScreen.VIEW_H / 2f - ENCYCLOPEDIA_HEADER_H;
        float y0 = Math.min(camY + panelH / 2f - 14f, topLimit);
        out[0] = camX - panelW / 2f;
        out[1] = y0;
        out[2] = panelW;
        out[3] = panelH;
        out[4] = lineH;
        return out;
    }

    /** 図鑑タブ右ペイン内の立ち絵枠矩形を返す（{x, bottomY, w, h}、Issue #286）。 */
    static float[] computeEncyclopediaArtRect(float panelX, float panelTopY, float panelH, float[] out) {
        float bodyTop = panelTopY - ENCYCLOPEDIA_HEADER_H;
        float bodyBottom = panelTopY - panelH + ENCYCLOPEDIA_FOOTER_H;
        float bodyH = bodyTop - bodyBottom;
        float artH = Math.min(ENCYCLOPEDIA_ART_BOX_H, Math.max(0f, bodyH - 28f));
        float artX = panelX + ENCYCLOPEDIA_LIST_W + ENCYCLOPEDIA_RIGHT_PAD;
        float artY = bodyBottom + (bodyH - artH) * 0.5f;
        out[0] = artX;
        out[1] = artY;
        out[2] = ENCYCLOPEDIA_ART_BOX_W;
        out[3] = artH;
        return out;
    }

    /** 図鑑タブ右ペイン内の詳細テキスト領域を返す（{x, topY, w, h}、Issue #286）。 */
    static float[] computeEncyclopediaInfoRect(float panelX, float panelTopY, float panelW,
                                               float panelH, float[] out) {
        float artRight = panelX + ENCYCLOPEDIA_LIST_W + ENCYCLOPEDIA_RIGHT_PAD + ENCYCLOPEDIA_ART_BOX_W;
        float infoX = artRight + ENCYCLOPEDIA_INFO_GAP;
        float infoRight = panelX + panelW - ENCYCLOPEDIA_RIGHT_PAD;
        float infoTopY = panelTopY - ENCYCLOPEDIA_HEADER_H - 24f;
        float infoBottomY = panelTopY - panelH + ENCYCLOPEDIA_FOOTER_H + 8f;
        out[0] = infoX;
        out[1] = infoTopY;
        out[2] = Math.max(0f, infoRight - infoX);
        out[3] = Math.max(0f, infoTopY - infoBottomY);
        return out;
    }

    /** タップX座標が現在タブの一覧列内にあるか返す（図鑑タブは左ペインのみ、称号タブは全幅、Issue #286）。 */
    static boolean isInEncyclopediaListColumn(float panelX, float panelW, int tab, float wx) {
        if (tab == 0) {
            return wx >= panelX && wx <= panelX + ENCYCLOPEDIA_LIST_W;
        }
        return wx >= panelX && wx <= panelX + panelW;
    }

    /**
     * 図鑑右ペインに表示する段階別の詳細テキスト行一覧を返す（名前見出しは除く、Issue #286）。
     * - 未発見: 「未発見」のみ
     * - 段階1（目撃）: 系統、出現フロア
     * - 段階2（撃破）: 段階1＋討伐数、基礎HP、攻撃力
     * - 段階3（詳細解明）: 段階2＋ドロップアイテム＋背景・サイドストーリー（整備済みの敵のみ）
     */
    static List<String> buildEncyclopediaDetailLines(Encyclopedia enc, Enemy.Kind kind) {
        List<String> lines = new ArrayList<String>();
        Encyclopedia.Stage st = enc.stageOf(kind);
        if (st == Encyclopedia.Stage.UNSEEN) {
            lines.add(Localization.t("enc.unseen"));
            return lines;
        }
        lines.add(Localization.t("enc.category", kind.category().label()));
        lines.add(Localization.t("enc.floor_range", kind.minFloor, kind.maxFloor));
        if (st.code >= Encyclopedia.Stage.DEFEATED.code) {
            lines.add(Localization.t("enc.defeats_line", enc.defeatsOf(kind)));
            lines.add(Localization.t("enc.base_hp_line", Encyclopedia.baseHpFor(kind)));
            lines.add(Localization.t("enc.base_atk_line", Encyclopedia.baseAttackFor(kind)));
        }
        if (st == Encyclopedia.Stage.MASTERED) {
            lines.add(Localization.t("enc.drop_line", Encyclopedia.formatDropItems(kind)));
            String lore = Encyclopedia.loreFor(kind);
            if (lore != null && !lore.isEmpty()) {
                lines.add(lore);
            }
        }
        return lines;
    }

    float[] encyclopediaGeometry() {
        return computeEncyclopediaGeometry(camera.position.x, camera.position.y, encyclopediaGeom);
    }

    /**
     * 図鑑・称号の統合オーバーレイ描画（タブ切替、Issue #150 / #182 / #286）。
     * tab == 0: 図鑑（左一覧・右スプラッシュ＋段階別詳細）、tab == 1: 称号（達成率解放＋装備切替）。
     */
    /** スクロール可能な一覧で上方向（前の項目）へ移動できるか（Issue #714）。 */
    static boolean canScrollUp(int windowStart) {
        return windowStart > 0;
    }

    /** スクロール可能な一覧で下方向（次の項目）へ移動できるか（Issue #714）。 */
    static boolean canScrollDown(int windowStart, int visibleRows, int totalSize) {
        return windowStart + visibleRows < totalSize;
    }

    /** タブごとの図鑑・称号一覧の表示行数（称号タブは列見出し＋下部サマリーのため2行余裕を持つ、Issue #265 / #446）。 */
    static int encyclopediaVisibleRowsForTab(int tab) {
        return tab == 0 ? ENCYCLOPEDIA_VISIBLE_ROWS : Math.max(1, ENCYCLOPEDIA_VISIBLE_ROWS - 2);
    }

    /** 称号タブに表示される行テキスト一覧（タイトル画面相当・全列）。 */
    static List<String> buildTitleTabVisibleRows(Encyclopedia enc) {
        return buildTitleTabVisibleRows(enc, false);
    }

    /** 称号タブに表示される行テキスト一覧（inDungeon で解放条件の表示有無を切り替え、Issue #446）。 */
    static List<String> buildTitleTabVisibleRows(Encyclopedia enc, boolean inDungeon) {
        List<Encyclopedia.Title> visible = enc.visibleTitles();
        List<String> rows = new ArrayList<String>(visible.size());
        for (int i = 0; i < visible.size(); i++) {
            Encyclopedia.Title t = visible.get(i);
            String[] cells = formatTitleTableCells(t, enc.selectedTitle() == t, inDungeon);
            StringBuilder sb = new StringBuilder();
            for (int c = 0; c < cells.length; c++) {
                if (c > 0 && sb.length() > 0 && !cells[c].isEmpty()) {
                    sb.append(" | ");
                }
                sb.append(cells[c]);
            }
            rows.add(sb.toString());
        }
        return rows;
    }

    void drawEncyclopedia(Encyclopedia enc, int tab, int cursor, boolean inDungeon,
                          Encyclopedia.Title runTitle, Sprites sprites) {
        float[] g = encyclopediaGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];

        Enemy.Kind[] kinds = Encyclopedia.activeEnemyKinds();
        List<Encyclopedia.Title> visibleTitles = (tab == 0) ? null : enc.visibleTitles();
        int listSize = tab == 0 ? kinds.length : visibleTitles.size();
        int clampedCursor = listSize > 0 ? Math.max(0, Math.min(cursor, listSize - 1)) : 0;
        int maxRows = encyclopediaVisibleRowsForTab(tab);
        int windowStart = 0;
        if (listSize > maxRows) {
            windowStart = Math.max(0, Math.min(
                    clampedCursor - maxRows / 2,
                    listSize - maxRows));
        }
        int visibleRow = clampedCursor - windowStart;
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        float[] artRect = computeEncyclopediaArtRect(x0, y0, panelH, encyclopediaArtRect);
        float[] infoRect = computeEncyclopediaInfoRect(x0, y0, panelW, panelH, encyclopediaInfoRect);
        float titleNoteDividerY = y0 - panelH + ENCYCLOPEDIA_FOOTER_H + 38f;
        float footerDividerY = y0 - panelH + ENCYCLOPEDIA_FOOTER_H;
        boolean canUp = canScrollUp(windowStart);
        boolean canDown = canScrollDown(windowStart, maxRows, listSize);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG);
        UiTheme.drawDivider(shapes, x0, panelW, y0 - ENCYCLOPEDIA_HEADER_H);
        UiTheme.drawDivider(shapes, x0, panelW, footerDividerY);
        int activeEncTab = (tab == 1) ? 1 : 0;
        if (!inDungeon) {
            float activeTabX = encyclopediaTabX(x0, activeEncTab);
            UiTheme.drawActiveTabHighlight(shapes, activeTabX, y0 - 55f, ENCYCLOPEDIA_TAB_W, 49f);
        }

        if (tab == 0) {
            // 左右ペイン区切り線
            UiTheme.drawVerticalDivider(shapes, x0 + ENCYCLOPEDIA_LIST_W, footerDividerY,
                    panelH - ENCYCLOPEDIA_HEADER_H - ENCYCLOPEDIA_FOOTER_H);
            // 立ち絵枠（黒シルエットの視認性を確保する薄スレート背景）
            shapes.setColor(ENCYCLOPEDIA_ART_BG_R, ENCYCLOPEDIA_ART_BG_G,
                    ENCYCLOPEDIA_ART_BG_B, ENCYCLOPEDIA_ART_BG_A);
            shapes.rect(artRect[0], artRect[1], artRect[2], artRect[3]);
            shapes.setColor(UiTheme.BORDER_SUBTLE);
            shapes.rect(artRect[0], artRect[1], artRect[2], UiTheme.BORDER_HAIRLINE);
            shapes.rect(artRect[0], artRect[1] + artRect[3] - UiTheme.BORDER_HAIRLINE, artRect[2], UiTheme.BORDER_HAIRLINE);
            shapes.rect(artRect[0], artRect[1], UiTheme.BORDER_HAIRLINE, artRect[3]);
            shapes.rect(artRect[0] + artRect[2] - UiTheme.BORDER_HAIRLINE, artRect[1], UiTheme.BORDER_HAIRLINE, artRect[3]);
        } else {
            UiTheme.drawDivider(shapes, x0, panelW, y0 - ENCYCLOPEDIA_HEADER_H - TITLE_TABLE_HEADER_H);
            UiTheme.drawDivider(shapes, x0, panelW, titleNoteDividerY);
        }

        if (listSize > 0) {
            float selBaseline = encyclopediaRowBaselineForTab(y0, lineH, tab, visibleRow);
            float selWidth = (tab == 0 ? ENCYCLOPEDIA_LIST_W : panelW) - 24f;
            float capH = hudFont.getCapHeight();
            UiTheme.drawSelectionRow(shapes, x0 + 12f,
                    selectionRowBottomY(selBaseline, capH, lineH), selWidth, lineH);
            drawSelectionCursor(x0 + MENU_PAD_X, selectionRowCenterY(selBaseline, capH),
                    MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        }
        // スクロール可能方向の三角形示唆（▲▼：一覧端、◀▶：ページ送り可能時、Issue #714）
        if (canUp || canDown) {
            float triX = (tab == 0) ? (x0 + ENCYCLOPEDIA_LIST_W - 14f) : (x0 + panelW - 18f);
            float upTriY = (tab == 0)
                    ? (y0 - ENCYCLOPEDIA_HEADER_H - 12f)
                    : (y0 - ENCYCLOPEDIA_HEADER_H - TITLE_TABLE_HEADER_H - 12f);
            float downTriY = (tab == 0) ? (footerDividerY + 12f) : (titleNoteDividerY + 12f);
            shapes.setColor(UiTheme.TEXT_HEADER_INFO);
            if (canUp) {
                drawDirectionTriangle(triX, upTriY, 5.5f, QuickActionSelector.DIR_UP);
            }
            if (canDown) {
                drawDirectionTriangle(triX, downTriY, 5.5f, QuickActionSelector.DIR_DOWN);
            }
            float pageTriY = y0 - panelH + ENCYCLOPEDIA_FOOTER_H * 0.5f;
            if (canUp) {
                drawDirectionTriangle(x0 + panelW - MENU_PAD_X - 24f, pageTriY, 5.5f, QuickActionSelector.DIR_LEFT);
            }
            if (canDown) {
                drawDirectionTriangle(x0 + panelW - MENU_PAD_X - 8f, pageTriY, 5.5f, QuickActionSelector.DIR_RIGHT);
            }
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        encyclopediaCache.updateAssets(Localization.getLanguage(), hudFont, smallFont);
        TextWidthMeasurer hudMeasurer = fontWidthMeasurer(hudFont);
        encyclopediaCache.updateTabs(hudMeasurer);
        float tabTextY = (y0 - 55f) + 49f / 2f + hudFont.getCapHeight() / 2f;
        if (inDungeon) {
            // Start/Xメニュー経由時はダイアログ内サブタブを非表示にし、L1/R1に一本化する（Issue #714）
            hudFont.setColor(UiTheme.SELECT_TEXT);
            hudFont.draw(batch, encyclopediaCache.tabLabels[activeEncTab], x0 + MENU_PAD_X, tabTextY);
        } else {
            for (int i = 0; i < ENCYCLOPEDIA_TAB_COUNT; i++) {
                float tx = encyclopediaTabX(x0, i);
                String tabLabel = encyclopediaCache.tabLabels[i];
                float lx = tx + (ENCYCLOPEDIA_TAB_W - encyclopediaCache.tabWidths[i]) / 2f;
                hudFont.setColor(i == activeEncTab ? UiTheme.TAB_ACTIVE_TEXT : UiTheme.TEXT_MUTED);
                hudFont.draw(batch, tabLabel, lx, tabTextY);
            }
        }
        float textX = x0 + MENU_TEXT_X_OFFSET;

        if (tab == 0) {
            final float maxListTextW = ENCYCLOPEDIA_LIST_W - MENU_TEXT_X_OFFSET - 14f;
            int end = Math.min(kinds.length, windowStart + ENCYCLOPEDIA_VISIBLE_ROWS);
            for (int i = windowStart; i < end; i++) {
                float rowY = encyclopediaRowBaseline(y0, lineH, i - windowStart);
                Enemy.Kind k = kinds[i];
                Encyclopedia.Stage st = enc.stageOf(k);
                String rowLabel = encyclopediaCache.enemyRowText(i - windowStart, k, st, maxListTextW, hudMeasurer);
                boolean sel = (i == clampedCursor);
                hudFont.setColor(UiTheme.rowTextColor(
                        sel, false, st == Encyclopedia.Stage.MASTERED, st == Encyclopedia.Stage.UNSEEN));
                hudFont.draw(batch, rowLabel, textX, rowY);
            }

            if (kinds.length > 0) {
                Enemy.Kind selKind = kinds[clampedCursor];
                Encyclopedia.Stage st = enc.stageOf(selKind);
                Encyclopedia.ArtMode artMode = Encyclopedia.artModeFor(st);

                // 右ペイン：スプラッシュアート（未配置・アルファなしは正面スプライトへフォールバック）
                if (artMode != Encyclopedia.ArtMode.NONE && sprites != null) {
                    float innerX = artRect[0] + ENCYCLOPEDIA_ART_INNER_PAD;
                    float innerY = artRect[1] + ENCYCLOPEDIA_ART_INNER_PAD;
                    float innerW = Math.max(1f, artRect[2] - ENCYCLOPEDIA_ART_INNER_PAD * 2f);
                    float innerH = Math.max(1f, artRect[3] - ENCYCLOPEDIA_ART_INNER_PAD * 2f);
                    if (artMode == Encyclopedia.ArtMode.SILHOUETTE) {
                        batch.setColor(0f, 0f, 0f, 1f);
                    } else {
                        batch.setColor(Color.WHITE);
                    }
                    Texture splash = sprites.loadEnemySplash(selKind);
                    if (splash != null) {
                        drawCenteredTexture(splash, innerX, innerY, innerW, innerH);
                    } else {
                        TextureRegion portrait = sprites.enemyPortrait(selKind, selKind.isBossOnly());
                        float fbW = Math.min(innerW, ENCYCLOPEDIA_FALLBACK_MAX_SIZE);
                        float fbH = Math.min(innerH, ENCYCLOPEDIA_FALLBACK_MAX_SIZE);
                        drawCenteredRegion(portrait,
                                innerX + (innerW - fbW) * 0.5f,
                                innerY + (innerH - fbH) * 0.5f,
                                fbW, fbH);
                    }
                    batch.setColor(Color.WHITE);
                }

                // 右ペイン：段階別の属性・詳細情報（Issue #642：リスト・専用GlyphLayoutをキャッシュ）
                float infoX = infoRect[0];
                float cursorY = infoRect[1];
                float infoW = infoRect[2];
                encyclopediaCache.updateDetail(enc, selKind, st, infoW, hudFont, smallFont);
                if (st == Encyclopedia.Stage.UNSEEN) {
                    hudFont.setColor(0.70f, 0.74f, 0.82f, 0.95f);
                    hudFont.draw(batch, encyclopediaCache.detailLines.get(0), infoX, cursorY);
                } else {
                    hudFont.draw(batch, encyclopediaCache.detailHeadingLayout, infoX, cursorY);
                    cursorY -= Math.max(32f, encyclopediaCache.detailHeadingLayout.height) + 14f;

                    int lineCount = encyclopediaCache.detailLines.size();
                    for (int li = 0; li < lineCount; li++) {
                        if (li == 2 || li == 5) {
                            cursorY -= ENCYCLOPEDIA_INFO_SECTION_GAP;
                        }
                        GlyphLayout lineLayout = encyclopediaCache.detailLineLayouts[li];
                        smallFont.draw(batch, lineLayout, infoX, cursorY);
                        cursorY -= Math.max(ENCYCLOPEDIA_INFO_LINE_H, lineLayout.height + 8f);
                    }
                }
            }
        } else {
            // 称号タブ（Issue #265 / #446）：固定幅テーブル（列見出し・装備列バッジ・選択ハイライト両立）。
            // ゲーム中（inDungeon == true）は解放条件列を完全非表示にして3列で横幅を活用する。
            float[] cols = computeTitleTableColumns(x0, panelW, inDungeon, titleTableCols);
            float equipX = cols[0];
            float equipW = cols[1];
            float nameX = cols[2];
            float nameW = cols[3];
            float effectX = cols[4];
            float effectW = cols[5];
            float condX = cols[6];
            float condW = cols[7];

            float headerY = y0 - ENCYCLOPEDIA_HEADER_H - 7f;
            encyclopediaCache.updateTitleColumns();
            smallFont.setColor(UiTheme.TEXT_MUTED);
            smallFont.draw(batch, encyclopediaCache.titleColEquip, equipX, headerY);
            smallFont.draw(batch, encyclopediaCache.titleColName, nameX, headerY);
            smallFont.draw(batch, encyclopediaCache.titleColEffect, effectX, headerY);
            if (!inDungeon) {
                smallFont.draw(batch, encyclopediaCache.titleColCond, condX, headerY);
            }

            TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
            String badgeText = encyclopediaCache.badgeText(equipW, hudMeasurer);
            int end = Math.min(visibleTitles.size(), windowStart + maxRows);
            for (int i = windowStart; i < end; i++) {
                int rowIdx = i - windowStart;
                float rowY = encyclopediaRowBaselineForTab(y0, lineH, tab, rowIdx);
                Encyclopedia.Title t = visibleTitles.get(i);
                boolean equipped = enc.selectedTitle() == t;
                boolean sel = (i == clampedCursor);

                // 装備列：アイテム一覧と同じ [E] マーカーを固定幅で直接描画（Issue #711）。
                if (equipped) {
                    hudFont.setColor(UiTheme.equippedMarkerColor(true));
                    hudFont.draw(batch, badgeText, equipX, rowY);
                }

                // 称号名列・効果列・解放条件列（各列ごとに幅省略結果をキャッシュ、Issue #642）。
                hudFont.setColor(sel ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
                hudFont.draw(batch, encyclopediaCache.titleNameText(rowIdx, t, nameW, hudMeasurer), nameX, rowY);

                smallFont.setColor(sel ? UiTheme.SELECT_TEXT : UiTheme.TEXT_SECONDARY);
                smallFont.draw(batch, encyclopediaCache.titleEffectText(rowIdx, t, effectW, smallMeasurer), effectX, rowY - 1f);

                if (!inDungeon) {
                    smallFont.setColor(sel ? UiTheme.SELECT_SUB_TEXT : UiTheme.TEXT_MUTED);
                    smallFont.draw(batch, encyclopediaCache.titleCondText(rowIdx, t, condW, smallMeasurer), condX, rowY - 1f);
                }
            }
            // visibleTitles は Title.NONE を必ず含むため、サイズ-1 が解放済み称号数と一致する（Issue #629）。
            String summary = encyclopediaCache.summaryText(enc, Math.max(0, visibleTitles.size() - 1));
            smallFont.setColor(UiTheme.TEXT_MUTED);
            smallFont.draw(batch, summary, x0 + MENU_PAD_X, titleNoteDividerY - 18f);
            if (inDungeon) {
                boolean pendingChange = enc.selectedTitle() != runTitle;
                encyclopediaCache.updateNote(smallMeasurer);
                smallFont.setColor(pendingChange ? UiTheme.WARNING_TEXT : UiTheme.TEXT_MUTED);
                smallFont.draw(batch, encyclopediaCache.noteText,
                        x0 + panelW - MENU_PAD_X - encyclopediaCache.noteWidth,
                        titleNoteDividerY - 18f);
            }
        }
        // 下部フッタ（ログ履歴と揃った操作案内。Issue #714）
        encyclopediaCache.updateHint();
        float footerY = y0 - panelH + 22f;
        smallFont.setColor(UiTheme.TEXT_META);
        smallFont.draw(batch, encyclopediaCache.hintText, x0 + MENU_PAD_X, footerY);
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** ショップメニューの矩形（描画とタップ判定で共通。Issue #149 / #182）。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。 */
    float[] shopMenuGeometry(int entryCount) {
        float panelW = 760f;
        float lineH = 36f;
        float panelH = 104f + Math.max(1, entryCount) * lineH + 22f;
        shopMenuGeom[0] = camera.position.x - panelW / 2f;
        shopMenuGeom[1] = camera.position.y + panelH / 2f;
        shopMenuGeom[2] = panelW;
        shopMenuGeom[3] = panelH;
        shopMenuGeom[4] = lineH;
        return shopMenuGeom;
    }

    /** 階段確認パネルの矩形（描画とタップ判定で共通。Issue #21 / #182）。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。 */
    float[] stairsConfirmGeometry() {
        float panelW = 520f;
        float lineH = 38f;
        float panelH = 82f + 2f * lineH + 22f;
        stairsConfirmGeom[0] = camera.position.x - panelW / 2f;
        stairsConfirmGeom[1] = camera.position.y + panelH / 2f;
        stairsConfirmGeom[2] = panelW;
        stairsConfirmGeom[3] = panelH;
        stairsConfirmGeom[4] = lineH;
        return stairsConfirmGeom;
    }

    /** Xメニュー上部タブバーの1タブ幅（区切り線ギャップを除いた均等幅。Issue #326）。 */
    static float startMenuTabWidth(float barW) {
        float innerW = barW - START_MENU_TAB_SIDE_PAD * 2f - START_MENU_TAB_DIVIDER_GAP;
        return innerW / START_MENU_TAB_COUNT;
    }

    /** Xメニュー上部タブバーの各タブ左端X座標（区切り線以降はギャップ分右へシフト。Issue #326）。 */
    static float startMenuTabLeftX(float x0, float barW, int tabIndex) {
        float tabW = startMenuTabWidth(barW);
        float gap = tabIndex > START_MENU_DIVIDER_AFTER_TAB ? START_MENU_TAB_DIVIDER_GAP : 0f;
        return x0 + START_MENU_TAB_SIDE_PAD + tabIndex * tabW + gap;
    }

    /** Xメニュー上部タブバーのグループ区切り線（ログ｜図鑑）の中心X座標（Issue #326）。 */
    static float startMenuDividerX(float x0, float barW) {
        float tabW = startMenuTabWidth(barW);
        return x0 + START_MENU_TAB_SIDE_PAD
                + (START_MENU_DIVIDER_AFTER_TAB + 1) * tabW
                + START_MENU_TAB_DIVIDER_GAP * 0.5f;
    }

    /** Xメニュー上部タブバーのタップ判定（OpenGL非依存・テスト用。Issue #177 / #326）。 */
    static int hitTestStartMenuTabStatic(float x0, float yBottom, float barW, float barH,
                                         float wx, float wy) {
        if (wy < yBottom || wy > yBottom + barH || wx < x0 || wx > x0 + barW) {
            return -1;
        }
        float tabW = startMenuTabWidth(barW);
        for (int i = 0; i < START_MENU_TAB_COUNT; i++) {
            float tx = startMenuTabLeftX(x0, barW, i);
            if (wx >= tx && wx <= tx + tabW) {
                return i;
            }
        }
        return -1;
    }

    /** Xメニュー上部タブバーの矩形（{左端x, 下端y, 幅, 高さ}。Issue #177 / #326）。 */
    float[] startMenuTabBarGeometry() {
        float barW = START_MENU_TAB_BAR_W;
        float barH = 40f;
        startTabBarGeom[0] = camera.position.x - barW / 2f;
        startTabBarGeom[1] = camera.position.y + MallScreen.VIEW_H / 2f - 8f - barH;
        startTabBarGeom[2] = barW;
        startTabBarGeom[3] = barH;
        return startTabBarGeom;
    }

    /**
     * Xメニュー上部タブバーのタップ判定（Issue #177 / #326）。
     * タブ領域内ならタブ番号（0..6）、外または区切り線ギャップ上なら -1 を返す。
     */
    int hitTestStartMenuTab(float wx, float wy) {
        float[] g = startMenuTabBarGeometry();
        return hitTestStartMenuTabStatic(g[0], g[1], g[2], g[3], wx, wy);
    }

    /**
     * スタートメニュー共通タブバー・ログ履歴・ヘルプ画面の描画用文字列・幅計測キャッシュ（Issue #659）。
     * 言語・フォント参照・レイアウト幅・表示データが変わらない静止フレームでは
     * 配列確保・文字列生成・truncateToWidth()・幅計測を 0 回にする。
     */
    static final class StartMenuCommonRenderCache {
        private Localization.Language lang;
        private BitmapFont smallFont;

        // 1. drawStartMenuTabBar() キャッシュ（activeTab / barW はキー外）
        private boolean tabBarValid;
        final String[] tabLabels = new String[START_MENU_TAB_COUNT];
        final float[] tabLabelWidths = new float[START_MENU_TAB_COUNT];
        float tabR1Width;

        // 2. drawLogHistory() キャッシュ（Entry は全フィールド final の不変クラス）
        private boolean logStringsValid;
        private int logTotal = -1;
        private int logCapacity = -1;
        private int logClampedTop = -1;
        private float logMaxRowTextW = -1f;
        private int logVisibleCount = -1;
        private boolean logRowsValid;
        String logTitleText = "";
        String logRangeText = "";
        float logRangeWidth;
        String logEmptyText = "";
        String logHintText = "";
        final MessageLog.Entry[] logEntryRefs = new MessageLog.Entry[LOG_VISIBLE_ROWS];
        final String[] logFloorTags = new String[LOG_VISIBLE_ROWS];
        final String[] logFittedTexts = new String[LOG_VISIBLE_ROWS];

        // 3. drawHelp() キャッシュ
        private boolean helpTabsValid;
        String helpTitleText = "";
        String helpHintText = "";
        String helpHintTabsText = "";
        final String[] helpTabLabels = new String[HELP_SECTION_COUNT];
        final float[] helpTabWidths = new float[HELP_SECTION_COUNT];

        private boolean helpPageValid;
        private int helpPageSec = -1;
        String helpPageLabel = "";
        float helpPageLabelWidth;

        private boolean helpBodyValid;
        private int helpBodySec = -1;
        private GamepadSettings.Layout helpBodyLayout;
        private float helpBodyMaxW = -1f;
        String helpHeading = "";
        String[] helpFittedRows = new String[0];

        void updateAssets(Localization.Language currentLang, BitmapFont currentSmallFont) {
            if (currentLang != lang || currentSmallFont != smallFont) {
                lang = currentLang;
                smallFont = currentSmallFont;
                tabBarValid = false;
                logStringsValid = false;
                logRowsValid = false;
                helpTabsValid = false;
                helpPageValid = false;
                helpBodyValid = false;
            }
        }

        void updateTabBar(TextWidthMeasurer measurer) {
            if (tabBarValid) {
                return;
            }
            tabLabels[0] = Localization.t("menu.tab_items");
            tabLabels[1] = Localization.t("menu.tab_skills");
            tabLabels[2] = Localization.t("menu.tab_log");
            tabLabels[3] = Localization.t("menu.tab_encyclopedia");
            tabLabels[4] = Localization.t("menu.tab_titles");
            tabLabels[5] = Localization.t("menu.tab_help");
            tabLabels[6] = Localization.t("menu.tab_settings");
            tabR1Width = measurer.measure("[R1]");
            for (int i = 0; i < START_MENU_TAB_COUNT; i++) {
                tabLabelWidths[i] = measurer.measure(tabLabels[i]);
            }
            tabBarValid = true;
        }

        void updateLog(MessageLog log, int total, int capacity, int clampedTop,
                float maxRowTextW, TextWidthMeasurer rowMeasurer) {
            if (!logStringsValid || total != logTotal || capacity != logCapacity
                    || clampedTop != logClampedTop) {
                if (!logStringsValid) {
                    logEmptyText = Localization.t("log.empty");
                    logHintText = Localization.t("log.hint");
                }
                if (!logStringsValid || total != logTotal || capacity != logCapacity) {
                    logTitleText = Localization.t("log.title", total, capacity);
                }
                if (total > 0) {
                    int firstNo = clampedTop + 1;
                    int lastNo = Math.min(total, clampedTop + LOG_VISIBLE_ROWS);
                    logRangeText = firstNo + "-" + lastNo + " / " + total;
                    logRangeWidth = rowMeasurer.measure(logRangeText);
                } else {
                    logRangeText = "";
                    logRangeWidth = 0f;
                }
                logStringsValid = true;
                logTotal = total;
                logCapacity = capacity;
                logClampedTop = clampedTop;
            }

            if (total == 0) {
                if (logVisibleCount != 0 || !logRowsValid) {
                    for (int i = 0; i < LOG_VISIBLE_ROWS; i++) {
                        logEntryRefs[i] = null;
                        logFloorTags[i] = null;
                        logFittedTexts[i] = null;
                    }
                    logVisibleCount = 0;
                    logMaxRowTextW = maxRowTextW;
                    logRowsValid = true;
                }
                return;
            }

            int visibleCount = Math.min(LOG_VISIBLE_ROWS, total - clampedTop);
            boolean rowsMatch = logRowsValid
                    && visibleCount == logVisibleCount
                    && Float.compare(maxRowTextW, logMaxRowTextW) == 0;
            if (rowsMatch) {
                for (int i = 0; i < visibleCount; i++) {
                    if (log.get(clampedTop + i) != logEntryRefs[i]) {
                        rowsMatch = false;
                        break;
                    }
                }
            }
            if (!rowsMatch) {
                for (int i = 0; i < visibleCount; i++) {
                    MessageLog.Entry entry = log.get(clampedTop + i);
                    logEntryRefs[i] = entry;
                    logFloorTags[i] = "[" + entry.floorNumber + "F]";
                    logFittedTexts[i] = truncateToWidth(entry.text, maxRowTextW, rowMeasurer);
                }
                for (int i = visibleCount; i < LOG_VISIBLE_ROWS; i++) {
                    logEntryRefs[i] = null;
                    logFloorTags[i] = null;
                    logFittedTexts[i] = null;
                }
                logVisibleCount = visibleCount;
                logMaxRowTextW = maxRowTextW;
                logRowsValid = true;
            }
        }

        void updateHelpTabs(TextWidthMeasurer bodyMeasurer) {
            if (helpTabsValid) {
                return;
            }
            helpTitleText = Localization.t("help.title");
            helpHintText = Localization.t("help.hint");
            helpHintTabsText = Localization.t("help.hint_tabs");
            for (int i = 0; i < HELP_SECTION_COUNT; i++) {
                helpTabLabels[i] = helpSectionTabLabel(i);
                helpTabWidths[i] = bodyMeasurer.measure(helpTabLabels[i]);
            }
            helpTabsValid = true;
        }

        void updateHelpPage(int safeSec, TextWidthMeasurer bodyMeasurer) {
            if (helpPageValid && safeSec == helpPageSec) {
                return;
            }
            helpPageLabel = "< " + (safeSec + 1) + " / " + HELP_SECTION_COUNT + " >";
            helpPageLabelWidth = bodyMeasurer.measure(helpPageLabel);
            helpPageSec = safeSec;
            helpPageValid = true;
        }

        void updateHelpBody(int safeSec, GamepadSettings.Layout gamepadLayout,
                float maxBodyW, TextWidthMeasurer bodyMeasurer) {
            GamepadSettings.Layout normalizedLayout =
                    gamepadLayout != null ? gamepadLayout : GamepadSettings.Layout.NINTENDO;
            if (helpBodyValid
                    && safeSec == helpBodySec
                    && normalizedLayout == helpBodyLayout
                    && Float.compare(maxBodyW, helpBodyMaxW) == 0) {
                return;
            }
            helpHeading = helpSectionHeading(safeSec, normalizedLayout);
            String[] rows = helpSectionRows(safeSec, normalizedLayout);
            if (helpFittedRows.length != rows.length) {
                helpFittedRows = new String[rows.length];
            }
            for (int i = 0; i < rows.length; i++) {
                helpFittedRows[i] = truncateToWidth(rows[i], maxBodyW, bodyMeasurer);
            }
            helpBodySec = safeSec;
            helpBodyLayout = normalizedLayout;
            helpBodyMaxW = maxBodyW;
            helpBodyValid = true;
        }
    }

    private final StartMenuCommonRenderCache startMenuCommonCache = new StartMenuCommonRenderCache();

    /**
     * スタートメニュー3画面（ポーズ・スキル・設定）の描画用文字列・幅計測キャッシュ（Issue #678）。
     * {@link StartMenuCommonRenderCache} は smallFont 専用前提のため、hudFont も計測に使う
     * この3画面は独立クラスに分離する。
     */
    static final class StartMenuPanelsRenderCache {
        private Localization.Language lang;
        private BitmapFont hudFont;
        private BitmapFont smallFont;

        // 1. drawPauseMenu() キャッシュ
        private boolean pauseStaticValid;
        String pauseTitle = "";
        float pauseTitleWidth;
        String pauseConfirmTitle = "";
        float pauseConfirmTitleWidth;
        final String[] pauseRows = new String[PAUSE_ROW_COUNT];
        final String[] pauseChoices = new String[PAUSE_CONFIRM_COUNT];
        String[] pauseConfirmLinesWithSave = new String[0];
        String[] pauseConfirmLinesNoSave = new String[0];
        String pauseHint = "";
        String pauseConfirmHint = "";

        private boolean pauseStatusValid;
        private int pauseFloorNumber = -1;
        private int pausePlayTimeWholeSec = -1;
        private int pausePlayerGold = Integer.MIN_VALUE;
        String pauseStatusLine = "";
        float pauseStatusWidth;

        // 2. drawSkillsMenu() キャッシュ
        private boolean skillsStaticValid;
        String skillsTitle = "";
        String skillsHint = "";
        final String[] skillsNames = new String[QuickActionSelector.DP_SKILL_COUNT];
        final String[] skillsDescs = new String[QuickActionSelector.DP_SKILL_COUNT];

        private boolean skillsDpHeaderValid;
        private int skillsRoundedDp = Integer.MIN_VALUE;
        String skillsDpHeader = "";
        float skillsDpHeaderWidth;

        private final boolean[] skillsRowValid = new boolean[QuickActionSelector.DP_SKILL_COUNT];
        private final int[] skillsRowStates = new int[QuickActionSelector.DP_SKILL_COUNT];
        private final int[] skillsRowCosts = new int[QuickActionSelector.DP_SKILL_COUNT];
        final String[] skillsRightTexts = new String[QuickActionSelector.DP_SKILL_COUNT];
        final float[] skillsRightWidths = new float[QuickActionSelector.DP_SKILL_COUNT];

        // 3. drawSettingsMenu() キャッシュ
        private boolean settingsLabelsValid;
        String settingsTitle = "";
        String settingsHint = "";
        final String[] settingsLabels = new String[SETTINGS_ROW_COUNT];
        String settingsReducedEffectsDesc = "";
        String settingsLayoutXboxDesc = "";
        String settingsLayoutNintendoDesc = "";

        private boolean settingsValuesValid;
        private GamepadSettings.Layout settingsLayout;
        private boolean settingsSkipReadStory;
        private boolean settingsMuted;
        private boolean settingsJapanese;
        private boolean settingsReducedEffects;
        final String[] settingsValTexts = new String[SETTINGS_ROW_COUNT];
        final float[] settingsValWidths = new float[SETTINGS_ROW_COUNT];

        void updateAssets(Localization.Language currentLang, BitmapFont currentHudFont,
                          BitmapFont currentSmallFont) {
            boolean langChanged = (currentLang != lang);
            boolean hudChanged = (currentHudFont != hudFont);
            boolean smallChanged = (currentSmallFont != smallFont);
            if (langChanged || hudChanged || smallChanged) {
                lang = currentLang;
                hudFont = currentHudFont;
                smallFont = currentSmallFont;
                if (langChanged) {
                    pauseStaticValid = false;
                    pauseStatusValid = false;
                    skillsStaticValid = false;
                    skillsDpHeaderValid = false;
                    for (int i = 0; i < skillsRowValid.length; i++) {
                        skillsRowValid[i] = false;
                    }
                    settingsLabelsValid = false;
                    settingsValuesValid = false;
                } else {
                    if (hudChanged) {
                        pauseStaticValid = false;
                        settingsValuesValid = false;
                    }
                    if (smallChanged) {
                        pauseStatusValid = false;
                        skillsDpHeaderValid = false;
                        for (int i = 0; i < skillsRowValid.length; i++) {
                            skillsRowValid[i] = false;
                        }
                    }
                }
            }
        }

        void updatePauseStatic(TextWidthMeasurer hudMeasurer) {
            if (pauseStaticValid) {
                return;
            }
            pauseTitle = Localization.t("pause.title");
            pauseTitleWidth = hudMeasurer.measure(pauseTitle);
            pauseConfirmTitle = Localization.t("pause.confirm_title");
            pauseConfirmTitleWidth = hudMeasurer.measure(pauseConfirmTitle);
            pauseRows[0] = Localization.t("pause.resume");
            pauseRows[1] = Localization.t("pause.suspend_save");
            pauseRows[2] = Localization.t("pause.return_title");
            pauseChoices[0] = Localization.t("pause.confirm_yes");
            pauseChoices[1] = Localization.t("pause.confirm_no");
            pauseConfirmLinesWithSave = pauseQuitConfirmLines(true);
            pauseConfirmLinesNoSave = pauseQuitConfirmLines(false);
            pauseHint = Localization.t("pause.hint");
            pauseConfirmHint = Localization.t("pause.confirm_hint");
            pauseStaticValid = true;
        }

        void updatePauseStatus(int floorNumber, float playTimeSeconds, int playerGold,
                               TextWidthMeasurer smallMeasurer) {
            int wholeSec = (int) Math.max(0f, playTimeSeconds);
            if (pauseStatusValid && floorNumber == pauseFloorNumber
                    && wholeSec == pausePlayTimeWholeSec && playerGold == pausePlayerGold) {
                return;
            }
            pauseStatusLine = Localization.t("pause.status_floor", floorNumber)
                    + "   |   "
                    + Localization.t("pause.status_time", formatPlayTime(wholeSec))
                    + "   |   "
                    + Localization.t("pause.status_gold", Localization.formatCurrency(playerGold));
            pauseStatusWidth = smallMeasurer.measure(pauseStatusLine);
            pauseFloorNumber = floorNumber;
            pausePlayTimeWholeSec = wholeSec;
            pausePlayerGold = playerGold;
            pauseStatusValid = true;
        }

        void updateSkillsStatic() {
            if (skillsStaticValid) {
                return;
            }
            skillsTitle = Localization.t("skills.title");
            skillsHint = Localization.t("skills.hint");
            skillsNames[0] = Localization.t("quick.dp.hit_and_away");
            skillsNames[1] = Localization.t("quick.dp.tackle");
            skillsDescs[0] = Localization.t("quick.dp.hit_and_away_desc");
            skillsDescs[1] = Localization.t("quick.dp.tackle_desc");
            skillsStaticValid = true;
        }

        void updateSkillsDpHeader(float currentDopamine, TextWidthMeasurer smallMeasurer) {
            int roundedDp = Math.round(currentDopamine);
            if (skillsDpHeaderValid && roundedDp == skillsRoundedDp) {
                return;
            }
            skillsDpHeader = Localization.t("skills.current_dp", roundedDp);
            skillsDpHeaderWidth = smallMeasurer.measure(skillsDpHeader);
            skillsRoundedDp = roundedDp;
            skillsDpHeaderValid = true;
        }

        void updateSkillsStatusRow(int row, int statusState, int cost,
                                   TextWidthMeasurer smallMeasurer) {
            if (skillsRowValid[row] && skillsRowStates[row] == statusState
                    && skillsRowCosts[row] == cost) {
                return;
            }
            String statusTag;
            if (statusState == 0) {
                statusTag = Localization.t("quick.usable");
            } else if (statusState == 1) {
                statusTag = Localization.t("skills.need_dp");
            } else {
                statusTag = Localization.t("skills.no_target");
            }
            String rightText = Localization.t("quick.dp.cost", cost) + "  /  " + statusTag;
            skillsRightTexts[row] = rightText;
            skillsRightWidths[row] = smallMeasurer.measure(rightText);
            skillsRowStates[row] = statusState;
            skillsRowCosts[row] = cost;
            skillsRowValid[row] = true;
        }

        void updateSettingsLabels() {
            if (settingsLabelsValid) {
                return;
            }
            settingsTitle = Localization.t("settings.title");
            settingsHint = Localization.t("settings.hint");
            settingsLabels[0] = Localization.t("settings.gamepad_layout");
            settingsLabels[1] = Localization.t("settings.skip_read_story");
            settingsLabels[2] = Localization.t("settings.sound");
            settingsLabels[3] = Localization.t("settings.language");
            settingsLabels[4] = Localization.t("settings.reduced_effects");
            settingsReducedEffectsDesc = Localization.t("settings.reduced_effects_desc");
            settingsLayoutXboxDesc = Localization.t("settings.layout_xbox_desc");
            settingsLayoutNintendoDesc = Localization.t("settings.layout_nintendo_desc");
            settingsLabelsValid = true;
        }

        void updateSettingsValues(GamepadSettings.Layout safeLayout, boolean skipReadStory,
                                  boolean muted, boolean japanese, boolean reducedEffects,
                                  TextWidthMeasurer hudMeasurer) {
            if (settingsValuesValid && safeLayout == settingsLayout
                    && skipReadStory == settingsSkipReadStory && muted == settingsMuted
                    && japanese == settingsJapanese && reducedEffects == settingsReducedEffects) {
                return;
            }
            settingsValTexts[0] = "< " + (safeLayout == GamepadSettings.Layout.XBOX
                    ? Localization.t("settings.layout_xbox")
                    : Localization.t("settings.layout_nintendo")) + " >";
            settingsValTexts[1] = "< " + (skipReadStory
                    ? Localization.t("settings.on")
                    : Localization.t("settings.off")) + " >";
            settingsValTexts[2] = "< " + (muted
                    ? Localization.t("settings.off")
                    : Localization.t("settings.on")) + " >";
            settingsValTexts[3] = "< " + (japanese
                    ? Localization.t("settings.lang_ja")
                    : Localization.t("settings.lang_en")) + " >";
            settingsValTexts[4] = "< " + (reducedEffects
                    ? Localization.t("settings.on")
                    : Localization.t("settings.off")) + " >";
            for (int i = 0; i < SETTINGS_ROW_COUNT; i++) {
                settingsValWidths[i] = hudMeasurer.measure(settingsValTexts[i]);
            }
            settingsLayout = safeLayout;
            settingsSkipReadStory = skipReadStory;
            settingsMuted = muted;
            settingsJapanese = japanese;
            settingsReducedEffects = reducedEffects;
            settingsValuesValid = true;
        }
    }

    private final StartMenuPanelsRenderCache startMenuPanelsCache = new StartMenuPanelsRenderCache();

    /**
     * drawGameOver() の毎フレーム配列確保・文字列生成・幅計測・truncateToWidth() を
     * キャッシュ化する（Issue #679）。
     * contentAlpha / promptAlpha はフェード中に毎フレーム変化するためキー外とし、
     * 描画側の setColor(..., alpha) で反映する（UiThemeTest 互換も維持）。
     */
    static final class GameOverRenderCache {
        private static final int STAT_COUNT = 4;

        private Localization.Language lang;
        private BitmapFont titleFont;
        private float titleScaleX;
        private float titleScaleY;
        private BitmapFont hudFont;
        private float hudScaleX;
        private float hudScaleY;
        private BitmapFont labelFont;
        private float labelScaleX;
        private float labelScaleY;

        private boolean titleValid;
        private final float[] titleMeasureOut = new float[2];
        String titleText = "";
        float titleHeight;
        float titleTrackedWidth;

        private boolean causeValid;
        private GameOverCause lastCause;
        private String lastCauseSource;
        private int lastCauseDamage;
        String causeText = "";
        float causeWidth;

        private boolean statsLabelsValid;
        final String[] statLabels = new String[STAT_COUNT];
        final float[] statLabelWidths = new float[STAT_COUNT];

        private boolean statsValuesValid;
        private int lastFloorNumber;
        private int lastTurn;
        private int lastDefeats;
        private int lastPlayerGold;
        final String[] statValues = new String[STAT_COUNT];
        final float[] statValueWidths = new float[STAT_COUNT];

        private boolean gainedValid;
        private boolean lastHasRunRecord;
        private final List<Encyclopedia.Title> lastTitles = new ArrayList<Encyclopedia.Title>();
        private final List<Item.Kind> lastItems = new ArrayList<Item.Kind>();
        private final List<Enemy.Kind> lastBosses = new ArrayList<Enemy.Kind>();
        String gainedHeader = "";
        float gainedHeaderWidth;
        int gainedRowCount;
        String[] gainedPrefixes = new String[0];
        String[] gainedValues = new String[0];
        float[] gainedPrefixWidths = new float[0];
        float[] gainedTotalWidths = new float[0];

        private boolean promptValid;
        String promptText = "";
        float promptWidth;

        private static <T> boolean sameList(List<T> cached, List<T> current) {
            int size = current.size();
            if (cached.size() != size) {
                return false;
            }
            for (int i = 0; i < size; i++) {
                T a = cached.get(i);
                T b = current.get(i);
                if (a == null ? b != null : !a.equals(b)) {
                    return false;
                }
            }
            return true;
        }

        void updateAssets(Localization.Language currentLang,
                          BitmapFont currentTitleFont, float currentTitleScaleX, float currentTitleScaleY,
                          BitmapFont currentHudFont, float currentHudScaleX, float currentHudScaleY,
                          BitmapFont currentLabelFont, float currentLabelScaleX, float currentLabelScaleY) {
            boolean langChanged = (currentLang != lang);
            boolean titleChanged = (currentTitleFont != titleFont)
                    || Float.compare(currentTitleScaleX, titleScaleX) != 0
                    || Float.compare(currentTitleScaleY, titleScaleY) != 0;
            boolean hudChanged = (currentHudFont != hudFont)
                    || Float.compare(currentHudScaleX, hudScaleX) != 0
                    || Float.compare(currentHudScaleY, hudScaleY) != 0;
            boolean labelChanged = (currentLabelFont != labelFont)
                    || Float.compare(currentLabelScaleX, labelScaleX) != 0
                    || Float.compare(currentLabelScaleY, labelScaleY) != 0;

            if (langChanged || titleChanged || hudChanged || labelChanged) {
                lang = currentLang;
                titleFont = currentTitleFont;
                titleScaleX = currentTitleScaleX;
                titleScaleY = currentTitleScaleY;
                hudFont = currentHudFont;
                hudScaleX = currentHudScaleX;
                hudScaleY = currentHudScaleY;
                labelFont = currentLabelFont;
                labelScaleX = currentLabelScaleX;
                labelScaleY = currentLabelScaleY;

                if (langChanged) {
                    titleValid = false;
                    causeValid = false;
                    statsLabelsValid = false;
                    statsValuesValid = false;
                    gainedValid = false;
                    promptValid = false;
                } else {
                    if (titleChanged) {
                        titleValid = false;
                    }
                    if (labelChanged) {
                        statsLabelsValid = false;
                    }
                    if (hudChanged) {
                        causeValid = false;
                        statsValuesValid = false;
                        gainedValid = false;
                        promptValid = false;
                    }
                }
            }
        }

        void updateTitle(CenterTitleMeasurer measurer) {
            if (titleValid) {
                return;
            }
            titleText = Localization.t("over.title");
            titleMeasureOut[0] = 0f;
            titleMeasureOut[1] = 0f;
            measurer.measure(titleText, titleMeasureOut);
            titleHeight = titleMeasureOut[0];
            titleTrackedWidth = titleMeasureOut[1];
            titleValid = true;
        }

        void updateCause(GameOverCause cause, String sourceName, int damage,
                         TextWidthMeasurer causeMeasurer) {
            GameOverCause safeCause = (cause != null) ? cause : GameOverCause.UNKNOWN;
            String safeSource = (sourceName != null) ? sourceName : "";
            if (causeValid
                    && lastCause == safeCause
                    && lastCauseDamage == damage
                    && safeSource.equals(lastCauseSource)) {
                return;
            }
            String raw = safeCause.format(safeSource, damage);
            causeText = truncateToWidth(raw, GAME_OVER_CAUSE_MAX_WIDTH, causeMeasurer);
            causeWidth = causeMeasurer.measure(causeText);
            lastCause = safeCause;
            lastCauseSource = safeSource;
            lastCauseDamage = damage;
            causeValid = true;
        }

        void updateStatsLabels(TextWidthMeasurer labelMeasurer) {
            if (statsLabelsValid) {
                return;
            }
            statLabels[0] = Localization.t("over.stat_floor");
            statLabels[1] = Localization.t("over.stat_turn");
            statLabels[2] = Localization.t("over.stat_defeats");
            statLabels[3] = Localization.t("over.stat_gold");
            for (int i = 0; i < STAT_COUNT; i++) {
                statLabelWidths[i] = labelMeasurer.measure(statLabels[i]);
            }
            statsLabelsValid = true;
        }

        void updateStatsValues(int floorNumber, int turn, int defeats, int playerGold,
                               TextWidthMeasurer valueMeasurer) {
            if (statsValuesValid
                    && lastFloorNumber == floorNumber
                    && lastTurn == turn
                    && lastDefeats == defeats
                    && lastPlayerGold == playerGold) {
                return;
            }
            statValues[0] = floorNumber + "F";
            statValues[1] = Localization.formatNumber(turn);
            statValues[2] = Localization.formatNumber(defeats);
            statValues[3] = Localization.formatCurrency(playerGold);
            for (int i = 0; i < STAT_COUNT; i++) {
                statValueWidths[i] = valueMeasurer.measure(statValues[i]);
            }
            lastFloorNumber = floorNumber;
            lastTurn = turn;
            lastDefeats = defeats;
            lastPlayerGold = playerGold;
            statsValuesValid = true;
        }

        void updateGained(RunRecord runRecord,
                          TextWidthMeasurer headerMeasurer,
                          TextWidthMeasurer rowMeasurer) {
            boolean hasRecord = (runRecord != null);
            if (gainedValid && hasRecord == lastHasRunRecord) {
                if (!hasRecord) {
                    return;
                }
                if (sameList(lastTitles, runRecord.newlyUnlockedTitlesForDisplay())
                        && sameList(lastItems, runRecord.firstAcquiredItems())
                        && sameList(lastBosses, runRecord.firstDefeatedBosses())) {
                    return;
                }
            }

            lastHasRunRecord = hasRecord;
            lastTitles.clear();
            lastItems.clear();
            lastBosses.clear();
            if (hasRecord) {
                lastTitles.addAll(runRecord.newlyUnlockedTitlesForDisplay());
                lastItems.addAll(runRecord.firstAcquiredItems());
                lastBosses.addAll(runRecord.firstDefeatedBosses());
            }

            List<String[]> gainedRows = buildGameOverGainedRows(runRecord);
            gainedRowCount = gainedRows.size();
            if (gainedRowCount == 0) {
                gainedValid = true;
                return;
            }

            gainedHeader = Localization.t("over.gained_header");
            gainedHeaderWidth = headerMeasurer.measure(gainedHeader);

            if (gainedPrefixes.length < gainedRowCount) {
                gainedPrefixes = new String[gainedRowCount];
                gainedValues = new String[gainedRowCount];
                gainedPrefixWidths = new float[gainedRowCount];
                gainedTotalWidths = new float[gainedRowCount];
            }
            String colon = Localization.isJapanese() ? "：" : ": ";
            for (int i = 0; i < gainedRowCount; i++) {
                String[] row = gainedRows.get(i);
                String prefix = row[0] + colon;
                float prefixW = rowMeasurer.measure(prefix);
                float valueMaxW = Math.max(120f, GAME_OVER_GAINED_MAX_WIDTH - prefixW);
                String val = truncateToWidth(row[1], valueMaxW, rowMeasurer);
                float valW = rowMeasurer.measure(val);
                gainedPrefixes[i] = prefix;
                gainedValues[i] = val;
                gainedPrefixWidths[i] = prefixW;
                gainedTotalWidths[i] = prefixW + valW;
            }
            gainedValid = true;
        }

        void updatePrompt(TextWidthMeasurer promptMeasurer) {
            if (promptValid) {
                return;
            }
            promptText = Localization.t("over.to_title");
            promptWidth = promptMeasurer.measure(promptText);
            promptValid = true;
        }
    }

    private final GameOverRenderCache gameOverCache = new GameOverRenderCache();

    /**
     * drawTitle() のメニュー項目・右下メタ情報（build/seed）キャッシュ（Issue #680）。
     * メニュー項目は言語キー、build/seed の文字列・幅計測は (smallFont, buildVersion, masterSeed) で分離保持する。
     */
    static final class TitleRenderCache {
        private Localization.Language lang;
        final String[] menuItems = new String[4];

        private boolean metaValid;
        private BitmapFont smallFont;
        private String buildVersion;
        private long masterSeed;
        String buildText = "";
        float buildWidth;
        String seedText = "";
        float seedWidth;

        void updateMenu(Localization.Language currentLang) {
            if (currentLang == lang) {
                return;
            }
            lang = currentLang;
            menuItems[0] = Localization.t("title.menu_start");
            menuItems[1] = Localization.t("title.menu_encyclopedia");
            menuItems[2] = Localization.t("title.menu_help");
            menuItems[3] = Localization.t("title.menu_language");
        }

        void updateMeta(BitmapFont font, String currentBuildVersion, long currentMasterSeed,
                        TextWidthMeasurer measurer) {
            boolean buildEquals = currentBuildVersion == buildVersion
                    || (currentBuildVersion != null && currentBuildVersion.equals(buildVersion));
            if (metaValid && font == smallFont && buildEquals && currentMasterSeed == masterSeed) {
                return;
            }
            smallFont = font;
            buildVersion = currentBuildVersion;
            masterSeed = currentMasterSeed;
            buildText = "build " + currentBuildVersion;
            buildWidth = measurer.measure(buildText);
            seedText = "seed " + currentMasterSeed;
            seedWidth = measurer.measure(seedText);
            metaValid = true;
        }
    }

    private final TitleRenderCache titleCache = new TitleRenderCache();

    interface NpcDialogBodyMeasurer {
        void measure(GlyphLayout target, String text, float textW);
    }

    /**
     * drawNpcDialogBar() の話者名・本文折り返し GlyphLayout キャッシュ（Issue #680）。
     * フェード中の alpha 変化はキー外とし、alpha=1f ベース色で計測した GlyphLayout に
     * {@link StoryRenderCache#applyAlpha(GlyphLayout, float)} で透明度のみ反映する。
     */
    static final class NpcDialogBarRenderCache {
        private boolean valid;
        private Localization.Language lang;
        private BitmapFont bodyFont;
        private DepositNpc.NpcKind kind;
        private NpcDialog.Stage stage;
        private String textOverride;
        private float textW;
        String speakerLabel = "";
        final GlyphLayout bodyLayout = new GlyphLayout();

        void update(Localization.Language currentLang, BitmapFont currentBodyFont,
                    DepositNpc.NpcKind currentKind, NpcDialog.Stage currentStage,
                    float currentTextW, NpcDialogBodyMeasurer measurer) {
            update(currentLang, currentBodyFont, currentKind, currentStage, null, currentTextW, measurer);
        }

        void update(Localization.Language currentLang, BitmapFont currentBodyFont,
                    DepositNpc.NpcKind currentKind, NpcDialog.Stage currentStage,
                    String currentTextOverride, float currentTextW, NpcDialogBodyMeasurer measurer) {
            boolean sameOverride = currentTextOverride == null
                    ? textOverride == null
                    : currentTextOverride.equals(textOverride);
            if (valid
                    && currentLang == lang
                    && currentBodyFont == bodyFont
                    && currentKind == kind
                    && currentStage == stage
                    && sameOverride
                    && Float.compare(currentTextW, textW) == 0) {
                return;
            }
            lang = currentLang;
            bodyFont = currentBodyFont;
            kind = currentKind;
            stage = currentStage;
            textOverride = currentTextOverride;
            textW = currentTextW;
            speakerLabel = currentKind != null
                    ? currentKind.label()
                    : Localization.t("npc.receptionist_name");
            String bodyText = currentTextOverride != null
                    ? currentTextOverride
                    : NpcDialog.textFor(currentStage);
            measurer.measure(bodyLayout, bodyText, currentTextW);
            valid = true;
        }
    }

    private final NpcDialogBarRenderCache npcDialogBarCache = new NpcDialogBarRenderCache();

    interface CenterTitleMeasurer {
        void measure(String title, float[] outHeightAndTrackedW);
    }

    /**
     * drawCenterBanner() の文字列計測結果キャッシュ（Issue #660）。
     * バナー表示中はタイトル・サブタイトルが不変のため、フォント参照・元スケール・
     * 文字列値（subtitle は null と "" を同一視）をキーに計測結果を再利用する。
     */
    static final class CenterBannerRenderCache {
        private final float[] titleOut = new float[2];

        BitmapFont titleFontRef;
        float titleOrigScaleX;
        float titleOrigScaleY;
        String cachedTitle;
        boolean titleValid;
        float titleHeight;
        float trackedTitleWidth;

        BitmapFont subFontRef;
        float subOrigScaleX;
        float subOrigScaleY;
        String cachedSubtitle;
        boolean subtitleValid;
        float subtitleWidth;

        void updateTitle(BitmapFont titleFont, float origScaleX, float origScaleY,
                String title, CenterTitleMeasurer measurer) {
            String safeTitle = title != null ? title : "";
            if (titleValid
                    && titleFont == titleFontRef
                    && Float.compare(origScaleX, titleOrigScaleX) == 0
                    && Float.compare(origScaleY, titleOrigScaleY) == 0
                    && safeTitle.equals(cachedTitle)) {
                return;
            }
            titleOut[0] = 0f;
            titleOut[1] = 0f;
            measurer.measure(safeTitle, titleOut);
            titleFontRef = titleFont;
            titleOrigScaleX = origScaleX;
            titleOrigScaleY = origScaleY;
            cachedTitle = safeTitle;
            titleHeight = titleOut[0];
            trackedTitleWidth = titleOut[1];
            titleValid = true;
        }

        void updateSubtitle(BitmapFont subFont, float origScaleX, float origScaleY,
                String subtitle, TextWidthMeasurer measurer) {
            String safeSub = subtitle != null ? subtitle : "";
            if (subtitleValid
                    && subFont == subFontRef
                    && Float.compare(origScaleX, subOrigScaleX) == 0
                    && Float.compare(origScaleY, subOrigScaleY) == 0
                    && safeSub.equals(cachedSubtitle)) {
                return;
            }
            subtitleWidth = safeSub.isEmpty() ? 0f : measurer.measure(safeSub);
            subFontRef = subFont;
            subOrigScaleX = origScaleX;
            subOrigScaleY = origScaleY;
            cachedSubtitle = safeSub;
            subtitleValid = true;
        }
    }

    private final CenterBannerRenderCache centerBannerCache = new CenterBannerRenderCache();

    interface StoryBodyLayoutBuilder {
        void build(GlyphLayout target, String text, float textW);
    }

    /**
     * drawStory() / drawStoryContent() の文字列生成・折り返し・幅計測キャッシュ（Issue #660）。
     * - ページ表示: bodyFont 参照・lineIndex・lineCount をキーに文字列と幅をキャッシュ。
     * - 閲覧インジケータ: 言語・bannerFont 参照・browseTitle をキーに幅をキャッシュし、
     *   背景矩形計算パスと文字描画パスの1フレーム内2重計測を解消。
     * - 本文折り返し: 現在行／クロスフェード前行の2スロットで専用 GlyphLayout と話者名を保持し、
     *   行送り時はスロット回転で再折り返しなしに引き継ぐ。描画時は各 GlyphRun.color.a のみ更新する。
     */
    static final class StoryRenderCache {
        static final class BodySlot {
            boolean valid;
            String speakerName = "";
            String text = "";
            float textW;
            final GlyphLayout layout = new GlyphLayout();

            boolean matches(String speaker, String body, float maxW) {
                return valid
                        && Float.compare(maxW, textW) == 0
                        && speaker.equals(speakerName)
                        && body.equals(text);
            }

            void clear() {
                valid = false;
                speakerName = "";
                text = "";
                textW = 0f;
                layout.reset();
            }
        }

        Localization.Language lang;
        BitmapFont bodyFontRef;
        BitmapFont bannerFontRef;

        boolean pageValid;
        int cachedLineIndex = -1;
        int cachedLineCount = -1;
        String pageStr = "";
        float pageWidth;

        boolean browseValid;
        String cachedBrowseTitle;
        float browseTitleWidth;
        String browseHint = "";
        float browseHintWidth;

        BodySlot currentSlot = new BodySlot();
        BodySlot prevSlot = new BodySlot();

        void updateAssets(Localization.Language currentLang,
                BitmapFont bodyFont, BitmapFont bannerFont) {
            if (currentLang != lang) {
                lang = currentLang;
                bodyFontRef = bodyFont;
                bannerFontRef = bannerFont;
                invalidateBodyAndPage();
                invalidateBrowse();
                return;
            }
            if (bodyFont != bodyFontRef) {
                bodyFontRef = bodyFont;
                invalidateBodyAndPage();
            }
            if (bannerFont != bannerFontRef) {
                bannerFontRef = bannerFont;
                invalidateBrowse();
            }
        }

        void invalidateBodyAndPage() {
            pageValid = false;
            currentSlot.clear();
            prevSlot.clear();
        }

        void invalidateBrowse() {
            browseValid = false;
            cachedBrowseTitle = null;
        }

        void clearSlots() {
            currentSlot.clear();
            prevSlot.clear();
            pageValid = false;
            cachedLineIndex = -1;
            cachedLineCount = -1;
            pageStr = "";
            pageWidth = 0f;
        }

        void updatePage(int lineIndex, int lineCount, TextWidthMeasurer bodyMeasurer) {
            if (pageValid && lineIndex == cachedLineIndex && lineCount == cachedLineCount) {
                return;
            }
            pageStr = (lineIndex + 1) + " / " + lineCount;
            pageWidth = bodyMeasurer.measure(pageStr);
            cachedLineIndex = lineIndex;
            cachedLineCount = lineCount;
            pageValid = true;
        }

        void updateBrowse(String browseTitle, TextWidthMeasurer bannerMeasurer) {
            String safeTitle = browseTitle != null ? browseTitle : "";
            if (browseValid && safeTitle.equals(cachedBrowseTitle)) {
                return;
            }
            browseHint = Localization.t("story.browse.hint");
            browseTitleWidth = bannerMeasurer.measure(safeTitle);
            browseHintWidth = bannerMeasurer.measure(browseHint);
            cachedBrowseTitle = safeTitle;
            browseValid = true;
        }

        BodySlot getOrBuildBodySlot(String speakerName, String text, float textW,
                StoryBodyLayoutBuilder builder) {
            String safeSpeaker = speakerName != null ? speakerName : "";
            String safeText = text != null ? text : "";
            if (currentSlot.matches(safeSpeaker, safeText, textW)) {
                return currentSlot;
            }
            if (prevSlot.matches(safeSpeaker, safeText, textW)) {
                return prevSlot;
            }
            // 行送り時は旧 current を prev へ退避し、再利用するスロットのみ再折り返しする
            BodySlot oldCurrent = currentSlot;
            currentSlot = prevSlot;
            prevSlot = oldCurrent;
            builder.build(currentSlot.layout, safeText, textW);
            currentSlot.speakerName = safeSpeaker;
            currentSlot.text = safeText;
            currentSlot.textW = textW;
            currentSlot.valid = true;
            return currentSlot;
        }

        static void applyAlpha(GlyphLayout target, float alpha) {
            int a = Math.max(0, Math.min(255, (int) (alpha * 255f)));
            com.badlogic.gdx.utils.IntArray colors = target.colors;
            // libGDX 1.12+: colors は (glyphIndex, packedABGR) のペア配列（A は上位8bit）
            for (int i = 1; i < colors.size; i += 2) {
                int abgr = colors.get(i);
                colors.set(i, (abgr & 0x00FFFFFF) | (a << 24));
            }
        }
    }

    private final StoryRenderCache storyCache = new StoryRenderCache();
    private final Color storyBodyBaseColor = new Color(0x1C / 255f, 0x1C / 255f, 0x22 / 255f, 1f);

    /**
     * Xメニュー上部の7タブバー（持ち物・スキル・ログ ｜ 図鑑・称号・ヘルプ・設定）を描画する（Issue #177 / #326 / #330）。
     */
    void drawStartMenuTabBar(int activeTab) {
        float[] g = startMenuTabBarGeometry();
        float x0 = g[0];
        float yBottom = g[1];
        float barW = g[2];
        float barH = g[3];
        float tabW = startMenuTabWidth(barW);
        float dividerX = startMenuDividerX(x0, barW);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, yBottom, barW, barH, UiTheme.PANEL_BG);
        // 使用頻度グループ（持ち物・スキル・ログ）と参照・設定グループ（図鑑・称号・ヘルプ・設定）の区切り線
        UiTheme.drawVerticalDivider(shapes, dividerX - UiTheme.BORDER_HAIRLINE * 0.5f,
                yBottom + 7f, barH - 14f);
        if (activeTab >= 0 && activeTab < START_MENU_TAB_COUNT) {
            float tx = startMenuTabLeftX(x0, barW, activeTab);
            UiTheme.drawActiveTabHighlight(shapes, tx + 3f, yBottom + 3f, tabW - 6f, barH - 6f);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        BitmapFont font = Fonts.hudSmallFont;
        startMenuCommonCache.updateAssets(Localization.getLanguage(), font);
        startMenuCommonCache.updateTabBar(fontWidthMeasurer(font));
        float textY = yBottom + barH / 2f + font.getCapHeight() / 2f;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        font.setColor(UiTheme.TEXT_META);
        font.draw(batch, "[L1]", x0 + 12f, textY);
        font.draw(batch, "[R1]", x0 + barW - 12f - startMenuCommonCache.tabR1Width, textY);
        for (int i = 0; i < START_MENU_TAB_COUNT; i++) {
            float tx = startMenuTabLeftX(x0, barW, i);
            float lx = tx + (tabW - startMenuCommonCache.tabLabelWidths[i]) / 2f;
            font.setColor(i == activeTab ? UiTheme.TAB_ACTIVE_TEXT : UiTheme.TEXT_MUTED);
            font.draw(batch, startMenuCommonCache.tabLabels[i], lx, textY);
        }
        font.setColor(Color.WHITE);
        batch.end();
    }

    /** プレイ時間（秒）を MM:SS または H:MM:SS 形式に整形する（GWT互換。Issue #326）。 */
    static String formatPlayTime(float seconds) {
        int total = seconds > 0f ? (int) seconds : 0;
        int hours = total / 3600;
        int mins = (total % 3600) / 60;
        int secs = total % 60;
        StringBuilder sb = new StringBuilder();
        if (hours > 0) {
            sb.append(hours).append(':');
        }
        if (mins < 10) {
            sb.append('0');
        }
        sb.append(mins).append(':');
        if (secs < 10) {
            sb.append('0');
        }
        sb.append(secs);
        return sb.toString();
    }

    /** ポーズ画面「タイトルに戻る」確認ダイアログの説明2行を返す（中断セーブ有無を明記。Issue #326）。 */
    static String[] pauseQuitConfirmLines(boolean hasSuspendSave) {
        if (hasSuspendSave) {
            return new String[] {
                Localization.t("pause.confirm_with_save_1"),
                Localization.t("pause.confirm_with_save_2")
            };
        }
        return new String[] {
            Localization.t("pause.confirm_no_save_1"),
            Localization.t("pause.confirm_no_save_2")
        };
    }

    /** ポーズ専用パネルの矩形（{左端x, 上端y, 幅, 高さ, 行高}。Issue #326）。 */
    float[] pauseMenuGeometry() {
        float panelW = 600f;
        float lineH = 44f;
        float panelH = 356f;
        pauseMenuGeom[0] = camera.position.x - panelW / 2f;
        pauseMenuGeom[1] = camera.position.y + panelH / 2f;
        pauseMenuGeom[2] = panelW;
        pauseMenuGeom[3] = panelH;
        pauseMenuGeom[4] = lineH;
        return pauseMenuGeom;
    }

    static float pauseRowBaseline(float y0, float lineH, int row) {
        return y0 - 154f - row * lineH;
    }

    static float pauseConfirmRowBaseline(float y0, float lineH, int row) {
        return y0 - 216f - row * lineH;
    }

    /**
     * Startボタン専用のポーズオーバーレイを描画する（Issue #326）。
     * 状態表示（現在フロア・プレイ時間・所持金）＋「ゲームに戻る」「中断セーブ」「タイトルに戻る」と
     * タイトル復帰確認ダイアログ（中断セーブ有無・進行の扱いを明記）を1画面で扱う。
     */
    void drawPauseMenu(int floorNumber, float playTimeSeconds, int playerGold,
                       int selectedRow, boolean confirmQuit, int confirmChoice,
                       boolean hasSuspendSave, String noticeText) {
        float[] g = pauseMenuGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];

        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        float titleDividerY = y0 - 56f;
        float statusDividerY = y0 - 108f;
        float footerDividerY = y0 - panelH + 46f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        // 画面全体を軽く暗転させてポーズ中であることを明確にする
        shapes.setColor(0f, 0f, 0f, 0.56f);
        shapes.rect(camera.position.x - MallScreen.VIEW_W / 2f,
                camera.position.y - MallScreen.VIEW_H / 2f,
                MallScreen.VIEW_W, MallScreen.VIEW_H);
        // パネル本体（Issue #453 第2段階：UiTheme 統一パネル）
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG);
        drawDivider(x0, panelW, titleDividerY);
        drawDivider(x0, panelW, statusDividerY);
        drawDivider(x0, panelW, footerDividerY);

        if (confirmQuit) {
            int sel = (confirmChoice == PAUSE_CONFIRM_YES) ? PAUSE_CONFIRM_YES : PAUSE_CONFIRM_NO;
            float selBaseline = pauseConfirmRowBaseline(y0, lineH, sel);
            float capH = hudFont.getCapHeight();
            UiTheme.drawSelectionRow(shapes, x0 + UiTheme.SPACE_MD,
                    selectionRowBottomY(selBaseline, capH, lineH),
                    panelW - UiTheme.SPACE_MD * 2f, lineH);
            drawSelectionCursor(x0 + MENU_PAD_X, selectionRowCenterY(selBaseline, capH),
                    MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        } else {
            int sel = Math.max(0, Math.min(selectedRow, PAUSE_ROW_COUNT - 1));
            float selBaseline = pauseRowBaseline(y0, lineH, sel);
            float capH = hudFont.getCapHeight();
            UiTheme.drawSelectionRow(shapes, x0 + UiTheme.SPACE_MD,
                    selectionRowBottomY(selBaseline, capH, lineH),
                    panelW - UiTheme.SPACE_MD * 2f, lineH);
            drawSelectionCursor(x0 + MENU_PAD_X, selectionRowCenterY(selBaseline, capH),
                    MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        startMenuPanelsCache.updateAssets(Localization.getLanguage(), hudFont, smallFont);
        startMenuPanelsCache.updatePauseStatic(fontWidthMeasurer(hudFont));
        startMenuPanelsCache.updatePauseStatus(floorNumber, playTimeSeconds, playerGold,
                fontWidthMeasurer(smallFont));

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // タイトル見出し
        String header = confirmQuit
                ? startMenuPanelsCache.pauseConfirmTitle
                : startMenuPanelsCache.pauseTitle;
        float headerW = confirmQuit
                ? startMenuPanelsCache.pauseConfirmTitleWidth
                : startMenuPanelsCache.pauseTitleWidth;
        hudFont.setColor(UiTheme.SELECT_TEXT);
        hudFont.draw(batch, header, x0 + (panelW - headerW) * 0.5f, y0 - 20f);

        // 状態表示（現在フロア・プレイ時間・所持金）
        smallFont.setColor(UiTheme.TEXT_HEADER_INFO);
        smallFont.draw(batch, startMenuPanelsCache.pauseStatusLine,
                x0 + (panelW - startMenuPanelsCache.pauseStatusWidth) * 0.5f, y0 - 76f);

        float textX = x0 + MENU_TEXT_X_OFFSET;
        if (confirmQuit) {
            String[] infoLines = hasSuspendSave
                    ? startMenuPanelsCache.pauseConfirmLinesWithSave
                    : startMenuPanelsCache.pauseConfirmLinesNoSave;
            smallFont.setColor(hasSuspendSave ? UiTheme.EQUIPPED_TEXT : UiTheme.WARNING_TEXT);
            smallFont.draw(batch, infoLines[0], x0 + MENU_PAD_X, y0 - 128f);
            smallFont.setColor(UiTheme.TEXT_SECONDARY);
            smallFont.draw(batch, infoLines[1], x0 + MENU_PAD_X, y0 - 156f);

            int sel = (confirmChoice == PAUSE_CONFIRM_YES) ? PAUSE_CONFIRM_YES : PAUSE_CONFIRM_NO;
            for (int i = 0; i < PAUSE_CONFIRM_COUNT; i++) {
                float baseline = pauseConfirmRowBaseline(y0, lineH, i);
                hudFont.setColor(i == sel ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
                hudFont.draw(batch, startMenuPanelsCache.pauseChoices[i], textX, baseline);
            }
            smallFont.setColor(UiTheme.TEXT_META);
            smallFont.draw(batch, startMenuPanelsCache.pauseConfirmHint,
                    x0 + MENU_PAD_X, y0 - panelH + 30f);
        } else {
            int sel = Math.max(0, Math.min(selectedRow, PAUSE_ROW_COUNT - 1));
            for (int i = 0; i < PAUSE_ROW_COUNT; i++) {
                float baseline = pauseRowBaseline(y0, lineH, i);
                if (i == PAUSE_ROW_SUSPEND) {
                    hudFont.setColor(i == sel ? UiTheme.TEXT_MUTED : UiTheme.TEXT_DISABLED);
                } else {
                    hudFont.setColor(i == sel ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
                }
                hudFont.draw(batch, startMenuPanelsCache.pauseRows[i], textX, baseline);
            }
            if (noticeText != null && !noticeText.isEmpty()) {
                smallFont.setColor(UiTheme.WARNING_TEXT);
                smallFont.draw(batch, noticeText, x0 + MENU_PAD_X, y0 - panelH + 74f);
            }
            smallFont.setColor(UiTheme.TEXT_META);
            smallFont.draw(batch, startMenuPanelsCache.pauseHint,
                    x0 + MENU_PAD_X, y0 - panelH + 30f);
        }

        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** スキル画面パネルの矩形（{左端x, 上端y, 幅, 高さ, 行高}。Issue #330）。 */
    float[] skillsMenuGeometry() {
        float panelW = 780f;
        float lineH = 54f;
        float panelH = 92f + QuickActionSelector.DP_SKILL_COUNT * lineH + 108f;
        float topLimit = camera.position.y + MallScreen.VIEW_H / 2f - 58f;
        float y0 = Math.min(camera.position.y + panelH / 2f - 14f, topLimit);
        skillsMenuGeom[0] = camera.position.x - panelW / 2f;
        skillsMenuGeom[1] = y0;
        skillsMenuGeom[2] = panelW;
        skillsMenuGeom[3] = panelH;
        skillsMenuGeom[4] = lineH;
        return skillsMenuGeom;
    }

    static float skillsRowBaseline(float y0, float lineH, int row) {
        return y0 - 104f - row * lineH;
    }

    /**
     * Xメニュー「スキル」タブ（DPスキル正式導線）を描画する（Issue #330）。
     */
    void drawSkillsMenu(int selectedIndex, float currentDopamine,
                        boolean hasHitAndAwayTarget, boolean hasTackleTarget) {
        float[] g = skillsMenuGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];
        int count = QuickActionSelector.DP_SKILL_COUNT;
        int sel = Math.max(0, Math.min(selectedIndex, count - 1));

        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        float topDividerY = y0 - 60f;
        float descDividerY = skillsRowBaseline(y0, lineH, count) + 18f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, topDividerY);
        drawDivider(x0, panelW, descDividerY);

        float capH = hudFont.getCapHeight();
        float selBaseline = skillsRowBaseline(y0, lineH, sel);
        UiTheme.drawSelectionRow(shapes, x0 + 12f,
                selectionRowBottomY(selBaseline, capH, lineH - 4f), panelW - 24f, lineH - 4f);
        // ひし形カーソル（DPスキル識別アイコン）
        drawDiamondIcon(x0 + MENU_PAD_X + 6f, selectionRowCenterY(selBaseline, capH), 6.5f,
                UiTheme.SELECT_TEXT);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        startMenuPanelsCache.updateAssets(Localization.getLanguage(), hudFont, smallFont);
        startMenuPanelsCache.updateSkillsStatic();
        startMenuPanelsCache.updateSkillsDpHeader(currentDopamine, smallMeasurer);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        hudFont.setColor(QUICK_DP_ACCENT_COLOR);
        hudFont.draw(batch, startMenuPanelsCache.skillsTitle, x0 + MENU_PAD_X, y0 - 24f);

        smallFont.setColor(SKILL_DP_BADGE_COLOR);
        smallFont.draw(batch, startMenuPanelsCache.skillsDpHeader,
                x0 + panelW - MENU_PAD_X - startMenuPanelsCache.skillsDpHeaderWidth, y0 - 28f);

        float textX = x0 + MENU_TEXT_X_OFFSET;
        for (int i = 0; i < count; i++) {
            float rowY = skillsRowBaseline(y0, lineH, i);
            boolean active = (i == sel);
            boolean usable = QuickActionSelector.isDpSkillUsable(
                    i, currentDopamine, hasHitAndAwayTarget, hasTackleTarget);
            int cost = QuickActionSelector.dpSkillCost(i);
            if (!usable) {
                hudFont.setColor(UiTheme.TEXT_DISABLED);
            } else if (active) {
                hudFont.setColor(UiTheme.SELECT_TEXT);
            } else {
                hudFont.setColor(UiTheme.TEXT_PRIMARY);
            }
            hudFont.draw(batch, startMenuPanelsCache.skillsNames[i], textX, rowY);

            int statusState = usable ? 0 : (currentDopamine < cost ? 1 : 2);
            startMenuPanelsCache.updateSkillsStatusRow(i, statusState, cost, smallMeasurer);
            smallFont.setColor(usable ? UiTheme.TEXT_HEADER_INFO : UiTheme.TEXT_DISABLED);
            smallFont.draw(batch, startMenuPanelsCache.skillsRightTexts[i],
                    x0 + panelW - MENU_PAD_X - startMenuPanelsCache.skillsRightWidths[i], rowY - 3f);
        }

        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, startMenuPanelsCache.skillsDescs[sel], x0 + MENU_PAD_X, descDividerY - 18f);
        smallFont.setColor(UiTheme.TEXT_META);
        smallFont.draw(batch, startMenuPanelsCache.skillsHint, x0 + MENU_PAD_X, descDividerY - 50f);

        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** ひし形アイコン（DPスキル識別用、Filled ShapeRenderer内で呼ぶ）。 */
    private void drawDiamondIcon(float cx, float cy, float r, Color color) {
        shapes.setColor(color);
        shapes.triangle(cx, cy + r, cx + r, cy, cx - r, cy);
        shapes.triangle(cx, cy - r, cx + r, cy, cx - r, cy);
    }

    /** 設定画面パネルの矩形（{左端x, 上端y, 幅, 高さ, 行高}。Issue #240）。 */
    float[] settingsMenuGeometry() {
        float panelW = 780f;
        float lineH = 42f;
        float panelH = 84f + SETTINGS_ROW_COUNT * lineH + 92f;
        float topLimit = camera.position.y + MallScreen.VIEW_H / 2f - 58f;
        float y0 = Math.min(camera.position.y + panelH / 2f - 14f, topLimit);
        settingsMenuGeom[0] = camera.position.x - panelW / 2f;
        settingsMenuGeom[1] = y0;
        settingsMenuGeom[2] = panelW;
        settingsMenuGeom[3] = panelH;
        settingsMenuGeom[4] = lineH;
        return settingsMenuGeom;
    }

    static float settingsRowBaseline(float y0, float lineH, int row) {
        return y0 - 94f - row * lineH;
    }

    /**
     * 設定画面（スタートメニュー「設定」タブ）を描画する（Issue #240）。
     */
    void drawSettingsMenu(int selectedIndex, GamepadSettings.Layout gamepadLayout,
                          boolean skipReadStory, boolean muted, boolean japanese) {
        drawSettingsMenu(selectedIndex, gamepadLayout, skipReadStory, muted, japanese, false);
    }

    void drawSettingsMenu(int selectedIndex, GamepadSettings.Layout gamepadLayout,
                          boolean skipReadStory, boolean muted, boolean japanese,
                          boolean reducedEffects) {
        float[] g = settingsMenuGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];
        int sel = Math.max(0, Math.min(selectedIndex, SETTINGS_ROW_COUNT - 1));
        GamepadSettings.Layout safeLayout = gamepadLayout != null
                ? gamepadLayout : GamepadSettings.Layout.NINTENDO;

        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        float topDividerY = y0 - 58f;
        float descDividerY = settingsRowBaseline(y0, lineH, SETTINGS_ROW_COUNT) + 12f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, topDividerY);
        drawDivider(x0, panelW, descDividerY);

        float selBaseline = settingsRowBaseline(y0, lineH, sel);
        float capH = hudFont.getCapHeight();
        UiTheme.drawSelectionRow(shapes, x0 + 12f,
                selectionRowBottomY(selBaseline, capH, lineH), panelW - 24f, lineH);
        drawSelectionCursor(x0 + MENU_PAD_X, selectionRowCenterY(selBaseline, capH),
                MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        startMenuPanelsCache.updateAssets(Localization.getLanguage(), hudFont, smallFont);
        startMenuPanelsCache.updateSettingsLabels();
        startMenuPanelsCache.updateSettingsValues(safeLayout, skipReadStory, muted, japanese,
                reducedEffects, fontWidthMeasurer(hudFont));

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        hudFont.setColor(UiTheme.SELECT_TEXT);
        hudFont.draw(batch, startMenuPanelsCache.settingsTitle, x0 + MENU_PAD_X, y0 - 24f);

        float textX = x0 + MENU_TEXT_X_OFFSET;
        for (int i = 0; i < SETTINGS_ROW_COUNT; i++) {
            float rowY = settingsRowBaseline(y0, lineH, i);
            boolean active = (i == sel);
            hudFont.setColor(active ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
            hudFont.draw(batch, startMenuPanelsCache.settingsLabels[i], textX, rowY);

            hudFont.setColor(active ? UiTheme.WARNING_TEXT : UiTheme.TEXT_HEADER_INFO);
            hudFont.draw(batch, startMenuPanelsCache.settingsValTexts[i],
                    x0 + panelW - MENU_PAD_X - startMenuPanelsCache.settingsValWidths[i], rowY);
        }

        String descText = (sel == 4)
                ? startMenuPanelsCache.settingsReducedEffectsDesc
                : (safeLayout == GamepadSettings.Layout.XBOX
                        ? startMenuPanelsCache.settingsLayoutXboxDesc
                        : startMenuPanelsCache.settingsLayoutNintendoDesc);
        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, descText, x0 + MENU_PAD_X, descDividerY - 18f);
        smallFont.setColor(UiTheme.TEXT_META);
        smallFont.draw(batch, startMenuPanelsCache.settingsHint, x0 + MENU_PAD_X, descDividerY - 46f);

        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** ログ履歴パネルの矩形（{左端x, 上端y, 幅, 高さ, 行高}。Issue #177）。 */
    float[] logHistoryGeometry() {
        float panelW = 860f;
        float lineH = 34f;
        // ヘッダ2行＋履歴12行＋フッタ1行＋上下余白
        float panelH = 28f + (LOG_VISIBLE_ROWS + 3) * lineH + 20f;
        logHistoryGeom[0] = camera.position.x - panelW / 2f;
        logHistoryGeom[1] = camera.position.y + panelH / 2f - 14f;
        logHistoryGeom[2] = panelW;
        logHistoryGeom[3] = panelH;
        logHistoryGeom[4] = lineH;
        return logHistoryGeom;
    }

    /**
     * ログ履歴画面を描画する（Issue #177）。
     * 時系列（新しいものが下）で表示し、フロア番号と種別カラーを薄く添える。
     */
    void drawLogHistory(MessageLog log, int scrollTop) {
        float[] g = logHistoryGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];

        int total = log != null ? log.size() : 0;
        int capacity = log != null ? log.capacity() : MessageLog.DEFAULT_CAPACITY;
        int clampedTop = MessageLog.clampScrollTop(scrollTop, total, LOG_VISIBLE_ROWS);
        boolean canUp = canScrollUp(clampedTop);
        boolean canDown = canScrollDown(clampedTop, LOG_VISIBLE_ROWS, total);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, y0 - 58f);
        // スクロール可能方向の三角形示唆（上端で▲、下端で▼を非表示。Issue #714）
        if (canUp || canDown) {
            float triX = x0 + panelW - UiTheme.SPACE_LG - 8f;
            shapes.setColor(UiTheme.TEXT_HEADER_INFO);
            if (canUp) {
                drawDirectionTriangle(triX, y0 - 58f - 14f, 5.5f, QuickActionSelector.DIR_UP);
            }
            if (canDown) {
                drawDirectionTriangle(triX, y0 - panelH + 40f, 5.5f, QuickActionSelector.DIR_DOWN);
            }
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        BitmapFont titleFont = Fonts.hudFont;
        final BitmapFont rowFont = Fonts.hudSmallFont;
        float tagX = x0 + UiTheme.SPACE_LG;
        float textX = x0 + 96f;
        float maxRowTextW = panelW - (textX - x0) - UiTheme.SPACE_LG;
        startMenuCommonCache.updateAssets(Localization.getLanguage(), rowFont);
        startMenuCommonCache.updateLog(log, total, capacity, clampedTop,
                maxRowTextW, fontWidthMeasurer(rowFont));

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        float ty = y0 - 26f;
        titleFont.setColor(UiTheme.SELECT_TEXT);
        titleFont.draw(batch, startMenuCommonCache.logTitleText, x0 + UiTheme.SPACE_LG, ty);
        if (total > 0) {
            rowFont.setColor(UiTheme.TEXT_HEADER_INFO);
            rowFont.draw(batch, startMenuCommonCache.logRangeText,
                    x0 + panelW - UiTheme.SPACE_LG - startMenuCommonCache.logRangeWidth, ty - 2f);
        }

        ty -= lineH + 6f;

        if (total == 0) {
            ty -= lineH * 1.5f;
            rowFont.setColor(UiTheme.TEXT_MUTED);
            rowFont.draw(batch, startMenuCommonCache.logEmptyText, x0 + UiTheme.SPACE_LG, ty);
        } else {
            int visibleCount = Math.min(LOG_VISIBLE_ROWS, total - clampedTop);
            for (int i = 0; i < visibleCount; i++) {
                ty -= lineH;
                MessageLog.Entry entry = startMenuCommonCache.logEntryRefs[i];
                rowFont.setColor(UiTheme.TEXT_META);
                rowFont.draw(batch, startMenuCommonCache.logFloorTags[i], tagX, ty);
                // 種別カラーを白寄りへ薄くブレンドして読みやすさを保つ
                float r = 0.25f + 0.75f * entry.r;
                float gr = 0.25f + 0.75f * entry.g;
                float b = 0.25f + 0.75f * entry.b;
                rowFont.setColor(r, gr, b, 0.96f);
                rowFont.draw(batch, startMenuCommonCache.logFittedTexts[i], textX, ty);
            }
        }

        // 下部フッタ（最小限の操作案内のみ。Issue #260：Selectミニマップ案内は表示しない）
        float footerY = y0 - panelH + 22f;
        rowFont.setColor(UiTheme.TEXT_META);
        rowFont.draw(batch, startMenuCommonCache.logHintText, x0 + UiTheme.SPACE_LG, footerY);

        titleFont.setColor(Color.WHITE);
        rowFont.setColor(Color.WHITE);
        batch.end();
    }

    /** ヘルプ画面のセクションインデックスを循環移動する（Issue #241）。 */
    static int cycleHelpSection(int current, int delta) {
        int base = (current < 0 || current >= HELP_SECTION_COUNT) ? HELP_SECTION_GAMEPAD : current;
        return ((base + delta) % HELP_SECTION_COUNT + HELP_SECTION_COUNT) % HELP_SECTION_COUNT;
    }

    /** ヘルプ画面のセクションタブ表示名（Issue #241）。 */
    static String helpSectionTabLabel(int section) {
        switch (section) {
            case HELP_SECTION_FIRE_TV:
                return Localization.t("help.sec.firetv.tab");
            case HELP_SECTION_KEYBOARD:
                return Localization.t("help.sec.keyboard.tab");
            case HELP_SECTION_SYSTEM:
                return Localization.t("help.sec.system.tab");
            case HELP_SECTION_FLOOR:
                return Localization.t("help.sec.floor.tab");
            case HELP_SECTION_GAMEPAD:
            default:
                return Localization.t("help.sec.gamepad.tab");
        }
    }

    /** ヘルプ画面のセクション本文見出し（ゲームパッド節は現在レイアウトを明示。Issue #241）。 */
    static String helpSectionHeading(int section, GamepadSettings.Layout layout) {
        GamepadSettings.Layout safe = layout != null ? layout : GamepadSettings.Layout.NINTENDO;
        switch (section) {
            case HELP_SECTION_FIRE_TV:
                return Localization.t("help.sec.firetv.head");
            case HELP_SECTION_KEYBOARD:
                return Localization.t("help.sec.keyboard.head");
            case HELP_SECTION_SYSTEM:
                return Localization.t("help.sec.system.head");
            case HELP_SECTION_FLOOR:
                return Localization.t("help.sec.floor.head");
            case HELP_SECTION_GAMEPAD:
            default:
                return safe == GamepadSettings.Layout.XBOX
                        ? Localization.t("help.sec.gamepad.head_xbox")
                        : Localization.t("help.sec.gamepad.head_nintendo");
        }
    }

    /** ヘルプ画面の各セクション本文行リスト（1画面収容・GWT互換・OpenGL非依存。Issue #241）。 */
    static String[] helpSectionRows(int section, GamepadSettings.Layout layout) {
        GamepadSettings.Layout safe = layout != null ? layout : GamepadSettings.Layout.NINTENDO;
        switch (section) {
            case HELP_SECTION_FIRE_TV:
                return new String[] {
                    Localization.t("help.tv.move"),
                    Localization.t("help.tv.confirm"),
                    Localization.t("help.tv.back"),
                    Localization.t("help.tv.menu"),
                    Localization.t("help.tv.section"),
                    Localization.t("help.tv.note"),
                };
            case HELP_SECTION_KEYBOARD:
                return new String[] {
                    Localization.t("help.kb.move"),
                    Localization.t("help.kb.attack"),
                    Localization.t("help.kb.dash"),
                    Localization.t("help.kb.face"),
                    Localization.t("help.kb.diagwait"),
                    Localization.t("help.kb.switch"),
                    Localization.t("help.kb.num"),
                    Localization.t("help.kb.dp"),
                    Localization.t("help.kb.menu"),
                    Localization.t("help.kb.minimap"),
                    Localization.t("help.kb.mouse"),
                };
            case HELP_SECTION_SYSTEM:
                return new String[] {
                    Localization.t("help.sys.dp1"),
                    Localization.t("help.sys.dp2"),
                    Localization.t("help.sys.hp"),
                    Localization.t("help.sys.status1"),
                    Localization.t("help.sys.status2"),
                    Localization.t("help.sys.fast"),
                    Localization.t("help.sys.giant1"),
                    Localization.t("help.sys.giant2"),
                    Localization.t("help.sys.settings"),
                };
            case HELP_SECTION_FLOOR:
                return new String[] {
                    Localization.t("help.flr.gimmick1"),
                    Localization.t("help.flr.gimmick2"),
                    Localization.t("help.flr.switch1"),
                    Localization.t("help.flr.switch2"),
                    Localization.t("help.flr.ranged1"),
                    Localization.t("help.flr.ranged2"),
                    Localization.t("help.flr.cart"),
                    Localization.t("help.flr.blackout"),
                };
            case HELP_SECTION_GAMEPAD:
            default: {
                String prefix = safe == GamepadSettings.Layout.XBOX
                        ? "help.pad.xbox." : "help.pad.nintendo.";
                String btnA = Localization.t(prefix + "a");
                String btnB = Localization.t(prefix + "b");
                String btnX = Localization.t(prefix + "x");
                String btnY = Localization.t(prefix + "y");
                return new String[] {
                    Localization.t("help.gp.move"),
                    Localization.t("help.gp.confirm", btnA),
                    Localization.t("help.gp.dash", btnB, btnB),
                    Localization.t("help.gp.face", btnY),
                    Localization.t("help.gp.wait", btnA, btnB),
                    Localization.t("help.gp.switch1", btnA),
                    Localization.t("help.gp.switch2"),
                    Localization.t("help.gp.dp", btnX, btnY, btnA, btnX),
                    Localization.t("help.gp.menu", btnX),
                };
            }
        }
    }

    /** ヘルプパネルの矩形（{左端x, 上端y, 幅, 高さ}。Issue #241）。 */
    static float[] computeHelpPanelGeometry(float cx, float cy, boolean withStartTabs, float[] out) {
        float x0 = cx - HELP_PANEL_W / 2f;
        float y0 = withStartTabs
                ? (cy + MallScreen.VIEW_H / 2f - 58f)
                : (cy + HELP_PANEL_H / 2f);
        out[0] = x0;
        out[1] = y0;
        out[2] = HELP_PANEL_W;
        out[3] = HELP_PANEL_H;
        return out;
    }

    /** ヘルプ内セクションバーの矩形（{左端x, 下端y, 幅, 高さ}。Issue #241）。 */
    static float[] computeHelpSectionBarGeometry(float x0, float y0, float panelW, float[] out) {
        float pad = 20f;
        out[0] = x0 + pad;
        out[1] = y0 - HELP_SECTION_BAR_TOP_OFFSET - HELP_SECTION_BAR_H;
        out[2] = panelW - pad * 2f;
        out[3] = HELP_SECTION_BAR_H;
        return out;
    }

    /** ヘルプ内セクションバーのタップ判定（該当セクション0..4、外なら-1。Issue #241）。 */
    static int hitTestHelpSectionBar(float wx, float wy, float x0, float y0, float panelW) {
        float[] bar = computeHelpSectionBarGeometry(x0, y0, panelW, new float[4]);
        float bx = bar[0];
        float by = bar[1];
        float bw = bar[2];
        float bh = bar[3];
        if (wy < by || wy > by + bh || wx < bx || wx > bx + bw) {
            return -1;
        }
        int idx = (int) ((wx - bx) / (bw / HELP_SECTION_COUNT));
        return Math.max(0, Math.min(HELP_SECTION_COUNT - 1, idx));
    }

    /** 現在のカメラ位置に対するヘルプパネル矩形（{左端x, 上端y, 幅, 高さ}）。 */
    float[] helpPanelGeometry(boolean withStartTabs) {
        return computeHelpPanelGeometry(camera.position.x, camera.position.y,
                withStartTabs, helpPanelGeom);
    }

    /** ヘルプ画面のセクションバータップ判定（0..4、外なら-1。Issue #241）。 */
    int hitTestHelpSection(float wx, float wy, boolean withStartTabs) {
        float[] g = helpPanelGeometry(withStartTabs);
        return hitTestHelpSectionBar(wx, wy, g[0], g[1], g[2]);
    }

    /** 操作説明（ヘルプ）のオーバーレイ描画。デバッグ用の情報は出さない。 */
    void drawHelp() {
        drawHelp(false, HELP_SECTION_GAMEPAD, GamepadSettings.Layout.NINTENDO);
    }

    /** 操作説明（ヘルプ）のオーバーレイ描画（Startメニュータブ併用時は上端余白を確保。Issue #177 / #241）。 */
    void drawHelp(boolean withStartTabs) {
        drawHelp(withStartTabs, HELP_SECTION_GAMEPAD, GamepadSettings.Layout.NINTENDO);
    }

    /** セクション分けされたヘルプ画面を描画する（Issue #241）。 */
    void drawHelp(boolean withStartTabs, int section, GamepadSettings.Layout gamepadLayout) {
        int safeSec = (section < 0 || section >= HELP_SECTION_COUNT) ? HELP_SECTION_GAMEPAD : section;
        float[] g = helpPanelGeometry(withStartTabs);
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float[] bar = computeHelpSectionBarGeometry(x0, y0, panelW, helpSectionBarGeom);
        float barX = bar[0];
        float barY = bar[1];
        float barW = bar[2];
        float barH = bar[3];
        float tabW = barW / HELP_SECTION_COUNT;
        float topDividerY = y0 - HELP_TOP_DIVIDER_OFFSET;
        float footerDividerY = y0 - panelH + HELP_FOOTER_DIVIDER_OFFSET;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        // セクションバー背景とアクティブハイライト
        shapes.setColor(0.08f, 0.10f, 0.17f, 0.92f);
        shapes.rect(barX, barY, barW, barH);
        float activeTabX = barX + safeSec * tabW;
        UiTheme.drawActiveTabHighlight(shapes, activeTabX + 2f, barY + 2f, tabW - 4f, barH - 4f);
        drawDivider(x0, panelW, topDividerY);
        drawDivider(x0, panelW, footerDividerY);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        BitmapFont titleFont = Fonts.hudFont;
        final BitmapFont bodyFont = Fonts.hudSmallFont;
        float textX = x0 + MENU_PAD_X + 12f;
        float maxBodyW = panelW - (textX - x0) - MENU_PAD_X;
        TextWidthMeasurer measurer = fontWidthMeasurer(bodyFont);
        startMenuCommonCache.updateAssets(Localization.getLanguage(), bodyFont);
        startMenuCommonCache.updateHelpTabs(measurer);
        startMenuCommonCache.updateHelpPage(safeSec, measurer);
        startMenuCommonCache.updateHelpBody(safeSec, gamepadLayout, maxBodyW, measurer);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // タイトル行 + ページ表示
        float titleY = y0 - 20f;
        titleFont.setColor(UiTheme.SELECT_TEXT);
        titleFont.draw(batch, startMenuCommonCache.helpTitleText, x0 + MENU_PAD_X, titleY);
        bodyFont.setColor(UiTheme.TEXT_HEADER_INFO);
        bodyFont.draw(batch, startMenuCommonCache.helpPageLabel,
                x0 + panelW - MENU_PAD_X - startMenuCommonCache.helpPageLabelWidth, titleY - 2f);

        // セクションタブ見出し
        float tabTextY = barY + barH / 2f + bodyFont.getCapHeight() / 2f;
        for (int i = 0; i < HELP_SECTION_COUNT; i++) {
            float lx = barX + i * tabW + (tabW - startMenuCommonCache.helpTabWidths[i]) / 2f;
            bodyFont.setColor(i == safeSec ? UiTheme.TAB_ACTIVE_TEXT : UiTheme.TEXT_MUTED);
            bodyFont.draw(batch, startMenuCommonCache.helpTabLabels[i], lx, tabTextY);
        }

        // セクション本文見出し
        titleFont.setColor(UiTheme.TAB_ACTIVE_TEXT);
        titleFont.draw(batch, startMenuCommonCache.helpHeading, x0 + MENU_PAD_X + UiTheme.SPACE_XS, y0 - HELP_HEADING_OFFSET);

        // 本文行（行間・余白を確保し、幅超過時は安全に省略）
        float ty = y0 - HELP_BODY_TOP_OFFSET;
        String[] fittedRows = startMenuCommonCache.helpFittedRows;
        for (int i = 0; i < fittedRows.length; i++) {
            boolean highlightDiag = (safeSec == HELP_SECTION_GAMEPAD && i == 0);
            bodyFont.setColor(highlightDiag ? UiTheme.SELECT_TEXT : UiTheme.TEXT_SECONDARY);
            bodyFont.draw(batch, fittedRows[i], textX, ty);
            ty -= HELP_LINE_H;
        }

        // フッタ操作案内
        float footerY = y0 - panelH + 28f;
        bodyFont.setColor(UiTheme.TEXT_META);
        bodyFont.draw(batch,
                withStartTabs ? startMenuCommonCache.helpHintTabsText : startMenuCommonCache.helpHintText,
                x0 + MENU_PAD_X, footerY);

        titleFont.setColor(Color.WHITE);
        bodyFont.setColor(Color.WHITE);
        batch.end();
    }

    /** タイトル画面（2026-12-13 レイアウト決定）。 */
    void drawTitle(Sprites sprites, int titleMenuIndex, String buildVersion, long masterSeed) {
        float cx = camera.position.x;
        float cy = camera.position.y;
        float left = cx - MallScreen.VIEW_W / 2f;
        float bottom = cy - MallScreen.VIEW_H / 2f;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        batch.setColor(Color.WHITE);
        batch.draw(sprites.titleBackground, left, bottom, MallScreen.VIEW_W, MallScreen.VIEW_H);
        // ロゴ：幅868（光の広がり込み）、上端から24px。
        float logoW = 868f;
        float logoH = logoW * sprites.titleLogo.getHeight()
                / sprites.titleLogo.getWidth();
        batch.draw(sprites.titleLogo, cx - logoW / 2f,
                cy + MallScreen.VIEW_H / 2f - 24f - logoH, logoW, logoH);
        batch.end();

        // メニューパネル（左下、340x195、余白40）。
        float[] tg = titleMenuGeometry();
        float panelX = tg[0];
        float panelY = tg[1];
        float panelW = tg[2];
        float panelH = tg[3];
        float rowStep = tg[4];
        BitmapFont font = Fonts.font;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, panelX, panelY, panelW, panelH, UiTheme.PANEL_BG_TITLE);
        if (titleMenuIndex >= 0 && titleMenuIndex < 4) {
            float selY = panelY + panelH - 36f - titleMenuIndex * rowStep;
            float selCenterY = selY - font.getCapHeight() * 0.5f;
            float selRowH = rowStep - UiTheme.SPACE_SM;
            UiTheme.drawSelectionRow(shapes,
                    panelX + UiTheme.SPACE_SM,
                    selCenterY - selRowH * 0.5f,
                    panelW - UiTheme.SPACE_SM * 2f,
                    selRowH);
            drawSelectionCursor(panelX + 26f, selCenterY,
                    14f, UiTheme.SELECT_TEXT);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.begin();
        titleCache.updateMenu(Localization.getLanguage());
        String[] items = titleCache.menuItems;
        for (int i = 0; i < items.length; i++) {
            font.setColor(i == titleMenuIndex
                    ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
            float y = panelY + panelH - 36f - i * rowStep;
            font.draw(batch, items[i], panelX + 52f, y);
        }
        font.setColor(Color.WHITE);
        // build情報（ハッシュ＋日時）とマスターシード：右下端、黒、小さく。
        // シードはこのプレイの世界線の識別子（?seed= で再現できる）。
        BitmapFont small = Fonts.hudSmallFont;
        titleCache.updateMeta(small, buildVersion, masterSeed, fontWidthMeasurer(small));
        small.setColor(Color.BLACK);
        small.draw(batch, titleCache.buildText,
                left + MallScreen.VIEW_W - 12f - titleCache.buildWidth,
                bottom + 24f);
        small.draw(batch, titleCache.seedText,
                left + MallScreen.VIEW_W - 12f - titleCache.seedWidth,
                bottom + 44f);
        batch.end();
    }

    /**
     * 持ち物画面（{@link #drawInventory}）のヘッダ・フッター・一覧行テキストキャッシュ（Issue #632）。
     * 選択中アイテム詳細（案2）は効果スナップショット等の依存が複雑なため対象外（別切り分け）。
     */
    static final class InventoryRenderCache {
        private Localization.Language lang = null;
        private int cachedBagCount = -1;
        String titleText = "";

        private int cachedHp = Integer.MIN_VALUE;
        private int cachedMaxHp = Integer.MIN_VALUE;
        String hpText = "";
        float hpW = 0f;

        String statusBadgeText = "";
        float statusBadgeW = 0f;

        String equippedTag = "";
        float equippedPrefixW = 0f;
        private BitmapFont cachedListFont = null;
        private BitmapFont cachedSmallFont = null;

        private float cachedDescMaxW = Float.NaN;
        String sortHintText = "";

        private float cachedMaxBodyW = Float.NaN;
        private int cachedCount = -1;
        final String[] rowBodies = new String[MallScreen.MAX_INVENTORY];
        private final Item.Kind[] rowKinds = new Item.Kind[MallScreen.MAX_INVENTORY];
        private final int[] rowEnhances = new int[MallScreen.MAX_INVENTORY];
        private final int[] rowCounts = new int[MallScreen.MAX_INVENTORY];

        // 選択中アイテム詳細テキストキャッシュ（Issue #635 / #632 案2）
        static final int MAX_VISIBLE_DETAIL_EFFECT_LINES = 3;
        private boolean detailValid = false;
        private float detailDescMaxW = Float.NaN;
        private Item.Kind detailKind = null;
        private int detailEnhanceLevel = Integer.MIN_VALUE;
        private ComboEffect detailComboEffect = null;
        private int detailComboBonusPercent = 0;
        private int detailEffectCount = -1;
        private ItemEffect.Kind[] detailEffectKinds = new ItemEffect.Kind[4];
        private Enemy.Category[] detailEffectTargets = new Enemy.Category[4];
        private int[] detailEffectPowers = new int[4];
        private final StringBuilder detailOverflowBuf = new StringBuilder();
        String detailBaseLine = "";
        int detailEffectLineCount = 0;
        final String[] detailEffectLines = new String[MAX_VISIBLE_DETAIL_EFFECT_LINES];

        void updateLanguageAssets(Localization.Language currentLang,
                                  BitmapFont listFont,
                                  BitmapFont smallFont,
                                  TextWidthMeasurer listMeasurer,
                                  TextWidthMeasurer smallMeasurer) {
            boolean langChanged = (lang != currentLang);
            if (langChanged) {
                lang = currentLang;
                cachedBagCount = -1;
                cachedDescMaxW = Float.NaN;
                cachedMaxBodyW = Float.NaN;
                cachedCount = -1;
                detailValid = false;
                statusBadgeText = Localization.t("inv.status_badge");
                equippedTag = Localization.t("npc.tag_equipped");
                cachedListFont = null;
                cachedSmallFont = null;
            }
            if (cachedListFont != listFont) {
                cachedListFont = listFont;
                equippedPrefixW = listMeasurer.measure(equippedTag + " ");
                cachedMaxBodyW = Float.NaN;
            }
            if (cachedSmallFont != smallFont) {
                cachedSmallFont = smallFont;
                statusBadgeW = smallMeasurer.measure(statusBadgeText);
                cachedHp = Integer.MIN_VALUE;
                cachedMaxHp = Integer.MIN_VALUE;
                cachedDescMaxW = Float.NaN;
                detailValid = false;
            }
        }

        String titleText(int bagCount) {
            if (cachedBagCount != bagCount) {
                cachedBagCount = bagCount;
                titleText = Localization.t("inv.title", bagCount, MallScreen.MAX_INVENTORY);
            }
            return titleText;
        }

        void updateHp(int hp, int maxHp, TextWidthMeasurer smallMeasurer) {
            if (cachedHp != hp || cachedMaxHp != maxHp) {
                cachedHp = hp;
                cachedMaxHp = maxHp;
                hpText = "HP " + hp + "/" + maxHp;
                hpW = smallMeasurer.measure(hpText);
            }
        }

        String sortHintText(float descMaxW, TextWidthMeasurer smallMeasurer) {
            if (cachedDescMaxW != descMaxW) {
                cachedDescMaxW = descMaxW;
                sortHintText = truncateToWidth(Localization.t("inv.sort_hint"), descMaxW, smallMeasurer);
            }
            return sortHintText;
        }

        void updateRowBodies(List<Item> inventory, float maxBodyW, TextWidthMeasurer listMeasurer) {
            int n = Math.min(inventory.size(), rowBodies.length);
            boolean allReset = (cachedMaxBodyW != maxBodyW || cachedCount != n);
            cachedMaxBodyW = maxBodyW;
            cachedCount = n;
            for (int i = 0; i < n; i++) {
                Item it = inventory.get(i);
                if (allReset || rowKinds[i] != it.kind || rowEnhances[i] != it.enhanceLevel
                        || rowCounts[i] != it.count) {
                    rowKinds[i] = it.kind;
                    rowEnhances[i] = it.enhanceLevel;
                    rowCounts[i] = it.count;
                    rowBodies[i] = truncateToWidth(formatInventoryItemBody(it), maxBodyW, listMeasurer);
                }
            }
        }

        private boolean detailEffectsMatch(List<ItemEffect> effects) {
            int sz = effects == null ? 0 : effects.size();
            if (sz != detailEffectCount) {
                return false;
            }
            for (int i = 0; i < sz; i++) {
                ItemEffect fx = effects.get(i);
                if (fx.kind != detailEffectKinds[i]
                        || fx.targetCategory != detailEffectTargets[i]
                        || fx.powerRarity != detailEffectPowers[i]) {
                    return false;
                }
            }
            return true;
        }

        private void snapshotDetailEffects(List<ItemEffect> effects) {
            int sz = effects == null ? 0 : effects.size();
            if (sz > detailEffectKinds.length) {
                detailEffectKinds = new ItemEffect.Kind[sz];
                detailEffectTargets = new Enemy.Category[sz];
                detailEffectPowers = new int[sz];
            }
            detailEffectCount = sz;
            for (int i = 0; i < sz; i++) {
                ItemEffect fx = effects.get(i);
                detailEffectKinds[i] = fx.kind;
                detailEffectTargets[i] = fx.targetCategory;
                detailEffectPowers[i] = fx.powerRarity;
            }
        }

        /**
         * 選択中アイテムの下部詳細テキスト（基本ステータス行・最大3行の効果サブセクション）をキャッシュ更新する（Issue #635）。
         * count は詳細行で未使用のためキーに含めず、effects は不変3フィールド（kind/targetCategory/powerRarity）で要素比較する。
         */
        void updateSelectedDetail(Item selIt, float descMaxW, TextWidthMeasurer smallMeasurer) {
            if (detailValid
                    && detailDescMaxW == descMaxW
                    && detailKind == selIt.kind
                    && detailEnhanceLevel == selIt.enhanceLevel
                    && detailComboEffect == selIt.comboEffect
                    && detailComboBonusPercent == selIt.comboBonusPercent
                    && detailEffectsMatch(selIt.effects)) {
                return;
            }
            detailValid = true;
            detailDescMaxW = descMaxW;
            detailKind = selIt.kind;
            detailEnhanceLevel = selIt.enhanceLevel;
            detailComboEffect = selIt.comboEffect;
            detailComboBonusPercent = selIt.comboBonusPercent;
            snapshotDetailEffects(selIt.effects);

            detailBaseLine = truncateToWidth(formatInventoryBaseStatsLine(selIt), descMaxW, smallMeasurer);
            if (selIt.kind.type == Item.Type.WEAPON || selIt.kind.type == Item.Type.ARMOR) {
                List<String> effectLines = formatInventoryDetailEffectLines(selIt);
                float effMaxW = Math.max(40f, descMaxW - 16f);
                int visible = Math.min(MAX_VISIBLE_DETAIL_EFFECT_LINES, effectLines.size());
                detailEffectLineCount = visible;
                for (int i = 0; i < visible; i++) {
                    String line;
                    if (i == MAX_VISIBLE_DETAIL_EFFECT_LINES - 1
                            && effectLines.size() > MAX_VISIBLE_DETAIL_EFFECT_LINES) {
                        detailOverflowBuf.setLength(0);
                        for (int j = i; j < effectLines.size(); j++) {
                            if (j > i) {
                                detailOverflowBuf.append(" / ");
                            }
                            detailOverflowBuf.append(effectLines.get(j));
                        }
                        line = detailOverflowBuf.toString();
                    } else {
                        line = effectLines.get(i);
                    }
                    detailEffectLines[i] = truncateToWidth(line, effMaxW, smallMeasurer);
                }
                for (int i = visible; i < MAX_VISIBLE_DETAIL_EFFECT_LINES; i++) {
                    detailEffectLines[i] = null;
                }
            } else {
                detailEffectLineCount = 0;
                for (int i = 0; i < MAX_VISIBLE_DETAIL_EFFECT_LINES; i++) {
                    detailEffectLines[i] = null;
                }
            }
        }
    }

    private final InventoryRenderCache inventoryCache = new InventoryRenderCache();

    /**
     * drawQuickActionSelector() の毎フレーム文字列生成・truncateToWidth() 計測・折り返しレイアウトを
     * キャッシュする（Issue #640 / 案2）。
     * 言語・フォント参照・最大幅・アイテム/スキル属性・使用可否（色）の変化時のみ再計算する。
     */
    static final class QuickActionRenderCache {
        static final int SLOT_BELT_LEN = 3;
        static final int SLOT_ENTRY_COUNT = QuickActionSelector.SLOT_COUNT * SLOT_BELT_LEN;

        private Localization.Language lang = null;
        private BitmapFont cachedTitleFont = null;
        private BitmapFont cachedHeadFont = null;
        private BitmapFont cachedSmallFont = null;

        // グループ名チップ（4スロット）固定配列（Issue #685）
        private boolean groupChipsValid = false;
        final String[] groupLabels = new String[QuickActionSelector.SLOT_COUNT];
        final float[] chipW = new float[QuickActionSelector.SLOT_COUNT];

        // 固定バッジ幅キャッシュ（Issue #689: headFont 参照変化時のみ再計測）
        private boolean badgeWidthsValid = false;
        float badgeWidthX = 0f;
        float badgeWidthY = 0f;
        float badgeWidthA = 0f;

        // 固定ラベルキャッシュ（Issue #685: lang 変化時のみ再取得）
        private boolean fixedLabelsValid = false;
        final String[] skillLabels = new String[QuickActionSelector.DP_SKILL_COUNT];
        final String[] skillDescs = new String[QuickActionSelector.DP_SKILL_COUNT];
        String areaItemTitle = "";
        String areaSkillTitle = "";
        String cancelLabel = "";
        String confirmLabel = "";

        // 4方向スロット帯（最大12件）固定配列
        private final boolean[] slotValid = new boolean[SLOT_ENTRY_COUNT];
        private final Item.Kind[] slotKinds = new Item.Kind[SLOT_ENTRY_COUNT];
        private final int[] slotEnhances = new int[SLOT_ENTRY_COUNT];
        private final BitmapFont[] slotFonts = new BitmapFont[SLOT_ENTRY_COUNT];
        private final float[] slotMaxW = new float[SLOT_ENTRY_COUNT];
        final String[] slotTexts = new String[SLOT_ENTRY_COUNT];
        final float[] slotWidths = new float[SLOT_ENTRY_COUNT];

        // スキル帯（3件）固定配列
        private final boolean[] skillValid = new boolean[SLOT_BELT_LEN];
        private final int[] skillIndices = new int[SLOT_BELT_LEN];
        private final BitmapFont[] skillFonts = new BitmapFont[SLOT_BELT_LEN];
        private final float[] skillMaxW = new float[SLOT_BELT_LEN];
        final String[] skillTexts = new String[SLOT_BELT_LEN];
        final float[] skillWidths = new float[SLOT_BELT_LEN];

        // 下帯：アイテム空
        private boolean emptyTitleValid = false;
        private float emptyTitleMaxW = Float.NaN;
        String emptyTitleText = "";

        // 下帯：アイテム選択中（タイトル）
        private boolean itemTitleValid = false;
        private Item.Kind itemTitleKind = null;
        private int itemTitleEnhance = Integer.MIN_VALUE;
        private float itemTitleMaxW = Float.NaN;
        BitmapFont itemTitleFont = null;
        String itemTitleText = "";

        // 下帯：アイテム選択中（効果文・折り返し）
        private boolean itemDescValid = false;
        private Item.Kind itemDescKind = null;
        private int itemDescEnhance = Integer.MIN_VALUE;
        private ComboEffect itemDescComboEffect = null;
        private int itemDescComboBonusPercent = 0;
        private int itemDescEffectCount = -1;
        private ItemEffect.Kind[] itemDescEffectKinds = new ItemEffect.Kind[4];
        private Enemy.Category[] itemDescEffectTargets = new Enemy.Category[4];
        private int[] itemDescEffectPowers = new int[4];
        private float itemDescMaxW = Float.NaN;
        private boolean itemDescUsable = false;
        String itemDescText = "";
        final GlyphLayout itemDescLayout = new GlyphLayout();

        // 下帯：アイテム所持数文字列
        private boolean ownedValid = false;
        private int ownedQty = Integer.MIN_VALUE;
        private boolean ownedUsable = false;
        String ownedText = "";

        // 下帯：スキル選択中（タイトル・説明・消費DP）
        private boolean skillTitleValid = false;
        private int skillTitleIndex = -1;
        private float skillTitleMaxW = Float.NaN;
        BitmapFont skillDetailFont = null;
        String skillDetailTitleText = "";

        private boolean skillDescValid = false;
        private int skillDescIndex = -1;
        private float skillDescMaxW = Float.NaN;
        private boolean skillDescUsable = false;
        String skillDescText = "";
        final GlyphLayout skillDescLayout = new GlyphLayout();

        private boolean skillCostValid = false;
        private int skillCostValue = Integer.MIN_VALUE;
        private boolean skillCostUsable = false;
        String skillCostText = "";

        // 下帯：未選択
        private boolean unselectedTitleValid = false;
        private float unselectedTitleMaxW = Float.NaN;
        String unselectedTitleText = "";

        private boolean unselectedDescValid = false;
        private float unselectedDescMaxW = Float.NaN;
        final GlyphLayout unselectedDescLayout = new GlyphLayout();

        void updateAssets(Localization.Language currentLang,
                          BitmapFont titleFont,
                          BitmapFont headFont,
                          BitmapFont smallFont) {
            boolean langChanged = (lang != currentLang);
            boolean titleFontChanged = (cachedTitleFont != titleFont);
            boolean headFontChanged = (cachedHeadFont != headFont);
            boolean smallFontChanged = (cachedSmallFont != smallFont);

            if (langChanged || titleFontChanged || headFontChanged || smallFontChanged) {
                lang = currentLang;
                cachedTitleFont = titleFont;
                cachedHeadFont = headFont;
                cachedSmallFont = smallFont;
            }
            if (langChanged) {
                groupChipsValid = false;
                fixedLabelsValid = false;
                invalidateAllSlots();
                invalidateAllSkills();
                emptyTitleValid = false;
                itemTitleValid = false;
                itemDescValid = false;
                ownedValid = false;
                skillTitleValid = false;
                skillDescValid = false;
                skillCostValid = false;
                unselectedTitleValid = false;
                unselectedDescValid = false;
                if (headFontChanged) {
                    badgeWidthsValid = false;
                }
                updateFixedLabels();
                return;
            }
            if (smallFontChanged) {
                groupChipsValid = false;
            }
            if (headFontChanged || smallFontChanged) {
                for (int i = 0; i < SLOT_ENTRY_COUNT; i++) {
                    if (slotValid[i] && slotFonts[i] != headFont && slotFonts[i] != smallFont) {
                        slotValid[i] = false;
                        slotTexts[i] = null;
                        slotWidths[i] = 0f;
                    }
                }
                for (int i = 0; i < SLOT_BELT_LEN; i++) {
                    if (skillValid[i] && skillFonts[i] != headFont && skillFonts[i] != smallFont) {
                        skillValid[i] = false;
                        skillTexts[i] = null;
                        skillWidths[i] = 0f;
                    }
                }
            }
            if (titleFontChanged) {
                emptyTitleValid = false;
            }
            if (titleFontChanged || headFontChanged) {
                itemTitleValid = false;
                skillTitleValid = false;
            }
            if (headFontChanged) {
                badgeWidthsValid = false;
                itemDescValid = false;
                skillDescValid = false;
                unselectedTitleValid = false;
                unselectedDescValid = false;
            }
        }

        void updateFixedLabels() {
            if (fixedLabelsValid) {
                return;
            }
            fixedLabelsValid = true;
            skillLabels[0] = Localization.t("quick.dp.hit_and_away");
            skillLabels[1] = Localization.t("quick.dp.tackle");
            skillDescs[0] = Localization.t("quick.dp.hit_and_away_desc");
            skillDescs[1] = Localization.t("quick.dp.tackle_desc");
            areaItemTitle = Localization.t("quick.area.item");
            areaSkillTitle = Localization.t("quick.area.skill");
            cancelLabel = Localization.t("quick.unselected.cancel");
            confirmLabel = Localization.t("quick.confirm");
        }

        void updateGroupChips(TextWidthMeasurer smallMeasurer) {
            if (groupChipsValid) {
                return;
            }
            groupChipsValid = true;
            for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
                String label = quickActionSlotGroupLabel(s);
                groupLabels[s] = label;
                chipW[s] = smallMeasurer.measure(label) + 26f;
            }
        }

        void updateBadgeWidths(TextWidthMeasurer headMeasurer) {
            if (badgeWidthsValid) {
                return;
            }
            badgeWidthsValid = true;
            badgeWidthX = headMeasurer.measure("X");
            badgeWidthY = headMeasurer.measure("Y");
            badgeWidthA = headMeasurer.measure("A");
        }

        private void invalidateAllSlots() {
            for (int i = 0; i < SLOT_ENTRY_COUNT; i++) {
                slotValid[i] = false;
                slotKinds[i] = null;
                slotEnhances[i] = Integer.MIN_VALUE;
                slotFonts[i] = null;
                slotMaxW[i] = Float.NaN;
                slotTexts[i] = null;
                slotWidths[i] = 0f;
            }
        }

        private void invalidateAllSkills() {
            for (int i = 0; i < SLOT_BELT_LEN; i++) {
                skillValid[i] = false;
                skillIndices[i] = -1;
                skillFonts[i] = null;
                skillMaxW[i] = Float.NaN;
                skillTexts[i] = null;
                skillWidths[i] = 0f;
            }
        }

        void clearSlotLabel(int slot, int beltPos) {
            int idx = slot * SLOT_BELT_LEN + beltPos;
            slotValid[idx] = false;
            slotKinds[idx] = null;
            slotEnhances[idx] = Integer.MIN_VALUE;
            slotFonts[idx] = null;
            slotMaxW[idx] = Float.NaN;
            slotTexts[idx] = null;
            slotWidths[idx] = 0f;
        }

        String slotLabel(int slot, int beltPos, Item item, BitmapFont font,
                         float maxW, TextWidthMeasurer measurer) {
            int idx = slot * SLOT_BELT_LEN + beltPos;
            if (slotValid[idx]
                    && slotKinds[idx] == item.kind
                    && slotEnhances[idx] == item.enhanceLevel
                    && slotFonts[idx] == font
                    && slotMaxW[idx] == maxW) {
                return slotTexts[idx];
            }
            slotValid[idx] = true;
            slotKinds[idx] = item.kind;
            slotEnhances[idx] = item.enhanceLevel;
            slotFonts[idx] = font;
            slotMaxW[idx] = maxW;
            String raw = formatQuickActionSlotItemLabel(item);
            String truncated = truncateToWidth(raw, maxW, measurer);
            slotTexts[idx] = truncated;
            slotWidths[idx] = measurer.measure(truncated);
            return truncated;
        }

        float slotLabelWidth(int slot, int beltPos) {
            return slotWidths[slot * SLOT_BELT_LEN + beltPos];
        }

        void clearSkillLabel(int beltPos) {
            skillValid[beltPos] = false;
            skillIndices[beltPos] = -1;
            skillFonts[beltPos] = null;
            skillMaxW[beltPos] = Float.NaN;
            skillTexts[beltPos] = null;
            skillWidths[beltPos] = 0f;
        }

        String skillLabel(int beltPos, int skillIdx, String rawLabel, BitmapFont font,
                          float maxW, TextWidthMeasurer measurer) {
            if (skillValid[beltPos]
                    && skillIndices[beltPos] == skillIdx
                    && skillFonts[beltPos] == font
                    && skillMaxW[beltPos] == maxW) {
                return skillTexts[beltPos];
            }
            skillValid[beltPos] = true;
            skillIndices[beltPos] = skillIdx;
            skillFonts[beltPos] = font;
            skillMaxW[beltPos] = maxW;
            String truncated = truncateToWidth(rawLabel, maxW, measurer);
            skillTexts[beltPos] = truncated;
            skillWidths[beltPos] = measurer.measure(truncated);
            return truncated;
        }

        float skillLabelWidth(int beltPos) {
            return skillWidths[beltPos];
        }

        String emptyTitle(float maxW, TextWidthMeasurer titleMeasurer) {
            if (emptyTitleValid && emptyTitleMaxW == maxW) {
                return emptyTitleText;
            }
            emptyTitleValid = true;
            emptyTitleMaxW = maxW;
            emptyTitleText = truncateToWidth(Localization.t("quick.empty"), maxW, titleMeasurer);
            return emptyTitleText;
        }

        void updateItemTitle(Item item, BitmapFont titleFont, BitmapFont headFont, float maxW,
                             TextWidthMeasurer titleMeasurer, TextWidthMeasurer headMeasurer) {
            if (itemTitleValid
                    && itemTitleKind == item.kind
                    && itemTitleEnhance == item.enhanceLevel
                    && itemTitleMaxW == maxW) {
                return;
            }
            itemTitleValid = true;
            itemTitleKind = item.kind;
            itemTitleEnhance = item.enhanceLevel;
            itemTitleMaxW = maxW;
            String raw = formatQuickActionSlotItemLabel(item);
            if (titleMeasurer.measure(raw) > maxW) {
                itemTitleFont = headFont;
                itemTitleText = truncateToWidth(raw, maxW, headMeasurer);
            } else {
                itemTitleFont = titleFont;
                itemTitleText = truncateToWidth(raw, maxW, titleMeasurer);
            }
        }

        private boolean itemDescEffectsMatch(List<ItemEffect> effects) {
            int sz = effects == null ? 0 : effects.size();
            if (sz != itemDescEffectCount) {
                return false;
            }
            for (int i = 0; i < sz; i++) {
                ItemEffect fx = effects.get(i);
                if (fx.kind != itemDescEffectKinds[i]
                        || fx.targetCategory != itemDescEffectTargets[i]
                        || fx.powerRarity != itemDescEffectPowers[i]) {
                    return false;
                }
            }
            return true;
        }

        private void snapshotItemDescEffects(List<ItemEffect> effects) {
            int sz = effects == null ? 0 : effects.size();
            if (sz > itemDescEffectKinds.length) {
                itemDescEffectKinds = new ItemEffect.Kind[sz];
                itemDescEffectTargets = new Enemy.Category[sz];
                itemDescEffectPowers = new int[sz];
            }
            itemDescEffectCount = sz;
            for (int i = 0; i < sz; i++) {
                ItemEffect fx = effects.get(i);
                itemDescEffectKinds[i] = fx.kind;
                itemDescEffectTargets[i] = fx.targetCategory;
                itemDescEffectPowers[i] = fx.powerRarity;
            }
        }

        void updateItemDesc(Item item, BitmapFont headFont, float maxW,
                            boolean usable, Color color) {
            if (itemDescValid
                    && itemDescKind == item.kind
                    && itemDescEnhance == item.enhanceLevel
                    && itemDescComboEffect == item.comboEffect
                    && itemDescComboBonusPercent == item.comboBonusPercent
                    && itemDescMaxW == maxW
                    && itemDescUsable == usable
                    && itemDescEffectsMatch(item.effects)) {
                return;
            }
            itemDescValid = true;
            itemDescKind = item.kind;
            itemDescEnhance = item.enhanceLevel;
            itemDescComboEffect = item.comboEffect;
            itemDescComboBonusPercent = item.comboBonusPercent;
            itemDescMaxW = maxW;
            itemDescUsable = usable;
            snapshotItemDescEffects(item.effects);
            itemDescText = formatInventoryEffectLine(item);
            itemDescLayout.setText(headFont, itemDescText, color, maxW,
                    com.badlogic.gdx.utils.Align.left, true);
        }

        String ownedText(int qty, boolean usable) {
            if (ownedValid && ownedQty == qty && ownedUsable == usable) {
                return ownedText;
            }
            ownedValid = true;
            ownedQty = qty;
            ownedUsable = usable;
            String t = Localization.t("quick.qty", qty);
            if (!usable) {
                t = t + "  /  " + Localization.t("quick.disabled");
            }
            ownedText = t;
            return ownedText;
        }

        void updateSkillTitle(int skillIdx, String rawTitle, BitmapFont titleFont, BitmapFont headFont,
                              float maxW, TextWidthMeasurer titleMeasurer, TextWidthMeasurer headMeasurer) {
            if (skillTitleValid && skillTitleIndex == skillIdx && skillTitleMaxW == maxW) {
                return;
            }
            skillTitleValid = true;
            skillTitleIndex = skillIdx;
            skillTitleMaxW = maxW;
            if (titleMeasurer.measure(rawTitle) > maxW) {
                skillDetailFont = headFont;
                skillDetailTitleText = truncateToWidth(rawTitle, maxW, headMeasurer);
            } else {
                skillDetailFont = titleFont;
                skillDetailTitleText = truncateToWidth(rawTitle, maxW, titleMeasurer);
            }
        }

        void updateSkillDesc(int skillIdx, String rawDesc, BitmapFont headFont, float maxW,
                             boolean usable, Color color) {
            if (skillDescValid
                    && skillDescIndex == skillIdx
                    && skillDescMaxW == maxW
                    && skillDescUsable == usable) {
                return;
            }
            skillDescValid = true;
            skillDescIndex = skillIdx;
            skillDescMaxW = maxW;
            skillDescUsable = usable;
            skillDescText = rawDesc;
            skillDescLayout.setText(headFont, skillDescText, color, maxW,
                    com.badlogic.gdx.utils.Align.left, true);
        }

        String skillCostText(int cost, boolean usable) {
            if (skillCostValid && skillCostValue == cost && skillCostUsable == usable) {
                return skillCostText;
            }
            skillCostValid = true;
            skillCostValue = cost;
            skillCostUsable = usable;
            String t = Localization.t("quick.dp.cost", cost);
            if (!usable) {
                t = t + "  /  " + Localization.t("quick.disabled");
            }
            skillCostText = t;
            return skillCostText;
        }

        String unselectedTitle(float maxW, TextWidthMeasurer headMeasurer) {
            if (unselectedTitleValid && unselectedTitleMaxW == maxW) {
                return unselectedTitleText;
            }
            unselectedTitleValid = true;
            unselectedTitleMaxW = maxW;
            unselectedTitleText = truncateToWidth(Localization.t("quick.unselected.title"), maxW, headMeasurer);
            return unselectedTitleText;
        }

        GlyphLayout unselectedDesc(BitmapFont headFont, float maxW, Color color) {
            if (unselectedDescValid && unselectedDescMaxW == maxW) {
                return unselectedDescLayout;
            }
            unselectedDescValid = true;
            unselectedDescMaxW = maxW;
            unselectedDescLayout.setText(headFont, Localization.t("quick.unselected.desc"), color,
                    maxW, com.badlogic.gdx.utils.Align.left, true);
            return unselectedDescLayout;
        }
    }

    /**
     * drawEncyclopedia() の毎フレーム truncateToWidth() 計測・詳細行リスト確保・折り返しレイアウト・
     * タイトルサマリー・タブ/フッター幅計測をキャッシュする（Issue #642 / 案2）。
     * 言語・hudFont/smallFont 参照・行内容・ステージ・討伐数・列幅・解放数の変化時のみ再計算する。
     */
    static final class EncyclopediaRenderCache {
        static final int ENEMY_MAX_ROWS = ENCYCLOPEDIA_VISIBLE_ROWS;
        static final int TITLE_MAX_ROWS = Math.max(1, ENCYCLOPEDIA_VISIBLE_ROWS - 2);
        static final int TAB_COUNT = ENCYCLOPEDIA_TAB_COUNT;
        static final int INITIAL_DETAIL_LAYOUTS = 8;
        private static final Color DETAIL_BODY_COLOR = new Color(0.95f, 0.97f, 1f, 1f);

        private Localization.Language lang = null;
        private BitmapFont cachedHudFont = null;
        private BitmapFont cachedSmallFont = null;

        // タブ見出し（2件）
        private boolean tabsValid = false;
        final String[] tabLabels = new String[TAB_COUNT];
        final float[] tabWidths = new float[TAB_COUNT];

        // 敵図鑑タブ左一覧（最大13行）
        private final boolean[] enemyRowValid = new boolean[ENEMY_MAX_ROWS];
        private final Enemy.Kind[] enemyRowKinds = new Enemy.Kind[ENEMY_MAX_ROWS];
        private final Encyclopedia.Stage[] enemyRowStages = new Encyclopedia.Stage[ENEMY_MAX_ROWS];
        private final float[] enemyRowMaxW = new float[ENEMY_MAX_ROWS];
        final String[] enemyRowTexts = new String[ENEMY_MAX_ROWS];

        // 敵図鑑タブ右詳細ペイン（リスト・専用 GlyphLayout）
        private boolean detailValid = false;
        private Enemy.Kind detailKind = null;
        private Encyclopedia.Stage detailStage = null;
        private int detailDefeats = Integer.MIN_VALUE;
        private float detailInfoW = Float.NaN;
        private boolean detailHeadingMastered = false;
        List<String> detailLines = null;
        final GlyphLayout detailHeadingLayout = new GlyphLayout();
        GlyphLayout[] detailLineLayouts = new GlyphLayout[INITIAL_DETAIL_LAYOUTS];

        // 称号タブ：列見出し（4件）
        private boolean titleColsValid = false;
        String titleColEquip = "";
        String titleColName = "";
        String titleColEffect = "";
        String titleColCond = "";

        // 称号タブ：装備中バッジ
        private boolean badgeValid = false;
        private float badgeMaxW = Float.NaN;
        String badgeText = "";
        private boolean badgeSizeValid = false;
        private BitmapFont badgeSizeFont = null;
        private String badgeSizeText = null;
        float badgeTextWidth = 0f;
        float badgeTextHeight = 0f;

        // 称号タブ一覧テーブル（最大11行 × 3列）
        private final boolean[] titleNameValid = new boolean[TITLE_MAX_ROWS];
        private final Encyclopedia.Title[] titleNameItems = new Encyclopedia.Title[TITLE_MAX_ROWS];
        private final float[] titleNameMaxW = new float[TITLE_MAX_ROWS];
        final String[] titleNameTexts = new String[TITLE_MAX_ROWS];

        private final boolean[] titleEffectValid = new boolean[TITLE_MAX_ROWS];
        private final Encyclopedia.Title[] titleEffectItems = new Encyclopedia.Title[TITLE_MAX_ROWS];
        private final float[] titleEffectMaxW = new float[TITLE_MAX_ROWS];
        final String[] titleEffectTexts = new String[TITLE_MAX_ROWS];

        private final boolean[] titleCondValid = new boolean[TITLE_MAX_ROWS];
        private final Encyclopedia.Title[] titleCondItems = new Encyclopedia.Title[TITLE_MAX_ROWS];
        private final float[] titleCondMaxW = new float[TITLE_MAX_ROWS];
        final String[] titleCondTexts = new String[TITLE_MAX_ROWS];

        // 称号タブフッター
        private boolean summaryValid = false;
        private int summaryUnlockedCount = Integer.MIN_VALUE;
        String summaryText = "";

        private boolean noteValid = false;
        String noteText = "";
        float noteWidth = 0f;

        private boolean hintValid = false;
        String hintText = "";

        EncyclopediaRenderCache() {
            for (int i = 0; i < detailLineLayouts.length; i++) {
                detailLineLayouts[i] = new GlyphLayout();
            }
        }

        void updateAssets(Localization.Language currentLang, BitmapFont hudFont, BitmapFont smallFont) {
            boolean langChanged = (lang != currentLang);
            boolean hudFontChanged = (cachedHudFont != hudFont);
            boolean smallFontChanged = (cachedSmallFont != smallFont);

            if (langChanged || hudFontChanged || smallFontChanged) {
                lang = currentLang;
                cachedHudFont = hudFont;
                cachedSmallFont = smallFont;
            }
            if (langChanged || hudFontChanged) {
                tabsValid = false;
                invalidateEnemyRows();
                invalidateTitleColumn(titleNameValid, titleNameItems, titleNameMaxW, titleNameTexts);
                detailValid = false;
            }
            if (langChanged || smallFontChanged) {
                badgeValid = false;
                badgeSizeValid = false;
                badgeSizeFont = null;
                badgeSizeText = null;
                invalidateTitleColumn(titleEffectValid, titleEffectItems, titleEffectMaxW, titleEffectTexts);
                invalidateTitleColumn(titleCondValid, titleCondItems, titleCondMaxW, titleCondTexts);
                noteValid = false;
                detailValid = false;
            }
            if (langChanged) {
                summaryValid = false;
                titleColsValid = false;
                hintValid = false;
            }
        }

        private void invalidateEnemyRows() {
            for (int i = 0; i < ENEMY_MAX_ROWS; i++) {
                enemyRowValid[i] = false;
                enemyRowKinds[i] = null;
                enemyRowStages[i] = null;
                enemyRowMaxW[i] = Float.NaN;
                enemyRowTexts[i] = null;
            }
        }

        private static void invalidateTitleColumn(boolean[] valid, Encyclopedia.Title[] items,
                                                  float[] maxW, String[] texts) {
            for (int i = 0; i < valid.length; i++) {
                valid[i] = false;
                items[i] = null;
                maxW[i] = Float.NaN;
                texts[i] = null;
            }
        }

        void updateTabs(TextWidthMeasurer hudMeasurer) {
            if (tabsValid) {
                return;
            }
            tabsValid = true;
            for (int i = 0; i < TAB_COUNT; i++) {
                String label = encyclopediaTabLabel(i);
                tabLabels[i] = label;
                tabWidths[i] = hudMeasurer.measure(label);
            }
        }

        String enemyRowText(int row, Enemy.Kind kind, Encyclopedia.Stage stage,
                            float maxW, TextWidthMeasurer hudMeasurer) {
            if (enemyRowValid[row]
                    && enemyRowKinds[row] == kind
                    && enemyRowStages[row] == stage
                    && enemyRowMaxW[row] == maxW) {
                return enemyRowTexts[row];
            }
            enemyRowValid[row] = true;
            enemyRowKinds[row] = kind;
            enemyRowStages[row] = stage;
            enemyRowMaxW[row] = maxW;
            String text = truncateToWidth(Encyclopedia.formatListRowLabel(kind, stage), maxW, hudMeasurer);
            enemyRowTexts[row] = text;
            return text;
        }

        void updateDetail(Encyclopedia enc, Enemy.Kind selKind, Encyclopedia.Stage stage,
                          float infoW, BitmapFont hudFont, BitmapFont smallFont) {
            int defeats = enc.defeatsOf(selKind);
            boolean mastered = (stage == Encyclopedia.Stage.MASTERED);
            if (detailValid
                    && detailKind == selKind
                    && detailStage == stage
                    && detailDefeats == defeats
                    && detailInfoW == infoW
                    && detailHeadingMastered == mastered) {
                return;
            }
            detailValid = true;
            detailKind = selKind;
            detailStage = stage;
            detailDefeats = defeats;
            detailInfoW = infoW;
            detailHeadingMastered = mastered;
            detailLines = buildEncyclopediaDetailLines(enc, selKind);

            if (stage == Encyclopedia.Stage.UNSEEN) {
                return;
            }
            Color headingColor = mastered ? Color.CYAN : Color.WHITE;
            detailHeadingLayout.setText(hudFont, selKind.label(), headingColor, infoW,
                    com.badlogic.gdx.utils.Align.left, true);

            int count = detailLines.size();
            if (count > detailLineLayouts.length) {
                GlyphLayout[] expanded = new GlyphLayout[count];
                for (int i = 0; i < detailLineLayouts.length; i++) {
                    expanded[i] = detailLineLayouts[i];
                }
                for (int i = detailLineLayouts.length; i < count; i++) {
                    expanded[i] = new GlyphLayout();
                }
                detailLineLayouts = expanded;
            }
            for (int li = 0; li < count; li++) {
                Color lineColor = (li >= 5) ? Color.CYAN : DETAIL_BODY_COLOR;
                detailLineLayouts[li].setText(smallFont, detailLines.get(li), lineColor, infoW,
                        com.badlogic.gdx.utils.Align.left, true);
            }
        }

        void updateTitleColumns() {
            if (titleColsValid) {
                return;
            }
            titleColsValid = true;
            titleColEquip = Localization.t("enc.title_col_equip");
            titleColName = Localization.t("enc.title_col_name");
            titleColEffect = Localization.t("enc.title_col_effect");
            titleColCond = Localization.t("enc.title_col_cond");
        }

        String badgeText(float maxW, TextWidthMeasurer smallMeasurer) {
            if (badgeValid && badgeMaxW == maxW) {
                return badgeText;
            }
            badgeValid = true;
            badgeMaxW = maxW;
            badgeText = truncateToWidth(Localization.t("enc.title_badge_equipped"), maxW, smallMeasurer);
            badgeSizeValid = false;
            badgeSizeText = null;
            return badgeText;
        }

        void updateBadgeSize(BitmapFont smallFont, GlyphLayout layout, String text) {
            if (badgeSizeValid && badgeSizeFont == smallFont && text.equals(badgeSizeText)) {
                return;
            }
            layout.setText(smallFont, text);
            badgeSizeFont = smallFont;
            badgeSizeText = text;
            badgeTextWidth = layout.width;
            badgeTextHeight = layout.height;
            badgeSizeValid = true;
        }

        String titleNameText(int row, Encyclopedia.Title t, float maxW, TextWidthMeasurer hudMeasurer) {
            if (titleNameValid[row] && titleNameItems[row] == t && titleNameMaxW[row] == maxW) {
                return titleNameTexts[row];
            }
            titleNameValid[row] = true;
            titleNameItems[row] = t;
            titleNameMaxW[row] = maxW;
            String text = truncateToWidth(t.label(), maxW, hudMeasurer);
            titleNameTexts[row] = text;
            return text;
        }

        String titleEffectText(int row, Encyclopedia.Title t, float maxW, TextWidthMeasurer smallMeasurer) {
            if (titleEffectValid[row] && titleEffectItems[row] == t && titleEffectMaxW[row] == maxW) {
                return titleEffectTexts[row];
            }
            titleEffectValid[row] = true;
            titleEffectItems[row] = t;
            titleEffectMaxW[row] = maxW;
            String text = truncateToWidth(t.buffLabel(), maxW, smallMeasurer);
            titleEffectTexts[row] = text;
            return text;
        }

        String titleCondText(int row, Encyclopedia.Title t, float maxW, TextWidthMeasurer smallMeasurer) {
            if (titleCondValid[row] && titleCondItems[row] == t && titleCondMaxW[row] == maxW) {
                return titleCondTexts[row];
            }
            titleCondValid[row] = true;
            titleCondItems[row] = t;
            titleCondMaxW[row] = maxW;
            String text = truncateToWidth(t.conditionLabel(), maxW, smallMeasurer);
            titleCondTexts[row] = text;
            return text;
        }

        String summaryText(Encyclopedia enc, int unlockedCount) {
            if (summaryValid && summaryUnlockedCount == unlockedCount) {
                return summaryText;
            }
            summaryValid = true;
            summaryUnlockedCount = unlockedCount;
            summaryText = enc.formatTitleSummary(unlockedCount);
            return summaryText;
        }

        void updateNote(TextWidthMeasurer smallMeasurer) {
            if (noteValid) {
                return;
            }
            noteValid = true;
            noteText = Localization.t("enc.title_next_run_note");
            noteWidth = smallMeasurer.measure(noteText);
        }

        void updateHint() {
            if (hintValid) {
                return;
            }
            hintValid = true;
            hintText = Localization.t("enc.hint");
        }
    }

    /**
     * drawInventoryStatusBreakdown() の毎フレーム文字列生成・truncateToWidth()・condLines 確保を
     * キャッシュする（Issue #644 / 案2）。
     * Item.effects は可変 List のため参照比較ではなく要素比較（kind/targetCategory/powerRarity）で変化検知し、
     * condLines は再利用配列＋件数で保持して静止フレームでの List 確保・計測を 0 回にする。
     */
    static final class StatusBreakdownRenderCache {
        private Localization.Language lang = null;
        private BitmapFont cachedHudFont = null;
        private BitmapFont cachedSmallFont = null;

        // 言語固定テキスト（lang 変化時のみ再取得）
        String titleText = "";
        String closeHintText = "";
        String condTitleText = "";
        String debugOverrideText = "";
        private String condHintRaw = "";
        private float condHintMaxW = Float.NaN;
        String condHintText = "";

        // ヘッダ meta（HP / DP）＋幅
        private boolean metaValid = false;
        private int cachedHp = Integer.MIN_VALUE;
        private int cachedMaxHp = Integer.MIN_VALUE;
        private int cachedDpRounded = Integer.MIN_VALUE;
        String metaText = "";
        float metaWidth = 0f;

        // 攻撃・防御スナップショット
        private boolean statsValid = false;
        private float statsTextMaxW = Float.NaN;
        private String finalAttackDisplay = null;
        private int baseAttack = Integer.MIN_VALUE;
        private int levelAttackBonus = Integer.MIN_VALUE;
        private int weaponAttackBonus = Integer.MIN_VALUE;
        private int attackSubtotal = Integer.MIN_VALUE;
        private int attackUpPercent = Integer.MIN_VALUE;
        private float attackAfterEffect = Float.NaN;
        private int dopamineBoostPercent = Integer.MIN_VALUE;
        private float attackAfterDopamine = Float.NaN;
        private boolean doubleAttack = false;
        private double perHitAttack = Double.NaN;
        private boolean debugAttackOverridden = false;
        private boolean hasWeaponEnhance = false;
        private int weaponEnhanceLevel = Integer.MIN_VALUE;

        private String finalDefenseDisplay = null;
        private int baseDefense = Integer.MIN_VALUE;
        private int levelDefenseBonus = Integer.MIN_VALUE;
        private int armorDefenseBonus = Integer.MIN_VALUE;
        private int defenseSubtotal = Integer.MIN_VALUE;
        private float defenseAfterDopamine = Float.NaN;
        private boolean debugDefenseOverridden = false;
        private boolean hasArmorEnhance = false;
        private int armorEnhanceLevel = Integer.MIN_VALUE;

        String atkHeaderText = "";
        String atkBaseLine = "";
        String atkUpLine = "";
        String atkDpLine = "";
        String doubleAttackLine = "";
        String defHeaderText = "";
        String defBaseLine = "";
        String defDpLine = "";

        // 条件付き効果行（再利用配列＋件数）
        private boolean condValid = false;
        private float condTextMaxW = Float.NaN;
        private boolean condHasWeapon = false;
        private Item.Kind condWpnKind = null;
        private int condWpnEnhance = Integer.MIN_VALUE;
        private ComboEffect condWpnCombo = null;
        private int condWpnComboBonus = 0;
        private int condWpnEffectCount = -1;
        private ItemEffect.Kind[] condWpnEffectKinds = new ItemEffect.Kind[4];
        private Enemy.Category[] condWpnEffectTargets = new Enemy.Category[4];
        private int[] condWpnEffectPowers = new int[4];

        private boolean condHasArmor = false;
        private Item.Kind condArmKind = null;
        private int condArmEnhance = Integer.MIN_VALUE;
        private ComboEffect condArmCombo = null;
        private int condArmComboBonus = 0;
        private int condArmEffectCount = -1;
        private ItemEffect.Kind[] condArmEffectKinds = new ItemEffect.Kind[4];
        private Enemy.Category[] condArmEffectTargets = new Enemy.Category[4];
        private int[] condArmEffectPowers = new int[4];

        int condLineCount = 0;
        String[] condLines = new String[8];

        void updateAssets(Localization.Language currentLang, BitmapFont hudFont, BitmapFont smallFont) {
            if (lang != currentLang) {
                lang = currentLang;
                cachedHudFont = null;
                cachedSmallFont = null;
                titleText = Localization.t("status.title");
                closeHintText = Localization.t("status.close_hint");
                condTitleText = Localization.t("status.conditional_title");
                debugOverrideText = Localization.t("status.debug_override");
                condHintRaw = Localization.t("status.conditional_hint");
                condHintMaxW = Float.NaN;
                metaValid = false;
                statsValid = false;
                condValid = false;
            }
            if (cachedHudFont != hudFont) {
                cachedHudFont = hudFont;
                statsValid = false;
            }
            if (cachedSmallFont != smallFont) {
                cachedSmallFont = smallFont;
                metaValid = false;
                statsValid = false;
                condValid = false;
                condHintMaxW = Float.NaN;
            }
        }

        void updateMeta(int playerHp, int playerMaxHp, float dopamine, TextWidthMeasurer smallMeasurer) {
            int dpRounded = Math.round(dopamine);
            if (metaValid && cachedHp == playerHp && cachedMaxHp == playerMaxHp && cachedDpRounded == dpRounded) {
                return;
            }
            metaValid = true;
            cachedHp = playerHp;
            cachedMaxHp = playerMaxHp;
            cachedDpRounded = dpRounded;
            metaText = (playerMaxHp > 0 ? "HP " + playerHp + "/" + playerMaxHp + "  " : "")
                    + "DP " + dpRounded + "%";
            metaWidth = smallMeasurer.measure(metaText);
        }

        String condHintText(float textMaxW, TextWidthMeasurer smallMeasurer) {
            if (condHintMaxW == textMaxW) {
                return condHintText;
            }
            condHintMaxW = textMaxW;
            condHintText = truncateToWidth(condHintRaw, textMaxW, smallMeasurer);
            return condHintText;
        }

        private static boolean effectsMatch(List<ItemEffect> effects, int cachedCount,
                                            ItemEffect.Kind[] kinds, Enemy.Category[] targets, int[] powers) {
            int sz = effects == null ? 0 : effects.size();
            if (sz != cachedCount) {
                return false;
            }
            for (int i = 0; i < sz; i++) {
                ItemEffect fx = effects.get(i);
                if (fx.kind != kinds[i]
                        || fx.targetCategory != targets[i]
                        || fx.powerRarity != powers[i]) {
                    return false;
                }
            }
            return true;
        }

        private static boolean strEq(String a, String b) {
            return a == b || (a != null && a.equals(b));
        }

        void updateConditionalLines(Item equippedWeapon, Item equippedArmor,
                                    float textMaxW, TextWidthMeasurer smallMeasurer) {
            boolean hasWpn = equippedWeapon != null;
            Item.Kind wKind = hasWpn ? equippedWeapon.kind : null;
            int wEnh = hasWpn ? equippedWeapon.enhanceLevel : 0;
            ComboEffect wCombo = hasWpn ? equippedWeapon.comboEffect : null;
            int wComboBonus = hasWpn ? equippedWeapon.comboBonusPercent : 0;
            List<ItemEffect> wEffects = hasWpn ? equippedWeapon.effects : null;

            boolean hasArm = equippedArmor != null;
            Item.Kind aKind = hasArm ? equippedArmor.kind : null;
            int aEnh = hasArm ? equippedArmor.enhanceLevel : 0;
            ComboEffect aCombo = hasArm ? equippedArmor.comboEffect : null;
            int aComboBonus = hasArm ? equippedArmor.comboBonusPercent : 0;
            List<ItemEffect> aEffects = hasArm ? equippedArmor.effects : null;

            if (condValid
                    && condTextMaxW == textMaxW
                    && condHasWeapon == hasWpn
                    && condWpnKind == wKind
                    && condWpnEnhance == wEnh
                    && condWpnCombo == wCombo
                    && condWpnComboBonus == wComboBonus
                    && effectsMatch(wEffects, condWpnEffectCount, condWpnEffectKinds, condWpnEffectTargets, condWpnEffectPowers)
                    && condHasArmor == hasArm
                    && condArmKind == aKind
                    && condArmEnhance == aEnh
                    && condArmCombo == aCombo
                    && condArmComboBonus == aComboBonus
                    && effectsMatch(aEffects, condArmEffectCount, condArmEffectKinds, condArmEffectTargets, condArmEffectPowers)) {
                return;
            }

            condValid = true;
            condTextMaxW = textMaxW;
            condHasWeapon = hasWpn;
            condWpnKind = wKind;
            condWpnEnhance = wEnh;
            condWpnCombo = wCombo;
            condWpnComboBonus = wComboBonus;
            int wSz = wEffects == null ? 0 : wEffects.size();
            if (wSz > condWpnEffectKinds.length) {
                condWpnEffectKinds = new ItemEffect.Kind[wSz];
                condWpnEffectTargets = new Enemy.Category[wSz];
                condWpnEffectPowers = new int[wSz];
            }
            condWpnEffectCount = wSz;
            for (int i = 0; i < wSz; i++) {
                ItemEffect fx = wEffects.get(i);
                condWpnEffectKinds[i] = fx.kind;
                condWpnEffectTargets[i] = fx.targetCategory;
                condWpnEffectPowers[i] = fx.powerRarity;
            }

            condHasArmor = hasArm;
            condArmKind = aKind;
            condArmEnhance = aEnh;
            condArmCombo = aCombo;
            condArmComboBonus = aComboBonus;
            int aSz = aEffects == null ? 0 : aEffects.size();
            if (aSz > condArmEffectKinds.length) {
                condArmEffectKinds = new ItemEffect.Kind[aSz];
                condArmEffectTargets = new Enemy.Category[aSz];
                condArmEffectPowers = new int[aSz];
            }
            condArmEffectCount = aSz;
            for (int i = 0; i < aSz; i++) {
                ItemEffect fx = aEffects.get(i);
                condArmEffectKinds[i] = fx.kind;
                condArmEffectTargets[i] = fx.targetCategory;
                condArmEffectPowers[i] = fx.powerRarity;
            }

            List<String> raw = formatStatusBreakdownConditionalLines(equippedWeapon, equippedArmor);
            int count = raw.size();
            if (count > condLines.length) {
                condLines = new String[count];
            }
            condLineCount = count;
            for (int i = 0; i < count; i++) {
                condLines[i] = truncateToWidth("・" + raw.get(i), textMaxW, smallMeasurer);
            }
            for (int i = count; i < condLines.length; i++) {
                condLines[i] = null;
            }
        }

        void updateStats(GameRules.StatusBreakdown bd, Item equippedWeapon, Item equippedArmor,
                         float textMaxW, TextWidthMeasurer smallMeasurer) {
            boolean hasWpnEnh = equippedWeapon != null;
            int wpnEnh = hasWpnEnh ? equippedWeapon.enhanceLevel : 0;
            boolean hasArmEnh = equippedArmor != null;
            int armEnh = hasArmEnh ? equippedArmor.enhanceLevel : 0;

            if (statsValid
                    && statsTextMaxW == textMaxW
                    && strEq(finalAttackDisplay, bd.finalAttackDisplay)
                    && baseAttack == bd.baseAttack
                    && levelAttackBonus == bd.levelAttackBonus
                    && weaponAttackBonus == bd.weaponAttackBonus
                    && attackSubtotal == bd.attackSubtotal
                    && attackUpPercent == bd.attackUpPercent
                    && Float.compare(attackAfterEffect, bd.attackAfterEffect) == 0
                    && dopamineBoostPercent == bd.dopamineBoostPercent
                    && Float.compare(attackAfterDopamine, bd.attackAfterDopamine) == 0
                    && doubleAttack == bd.doubleAttack
                    && Double.compare(perHitAttack, bd.perHitAttack) == 0
                    && debugAttackOverridden == bd.debugAttackOverridden
                    && hasWeaponEnhance == hasWpnEnh
                    && weaponEnhanceLevel == wpnEnh
                    && strEq(finalDefenseDisplay, bd.finalDefenseDisplay)
                    && baseDefense == bd.baseDefense
                    && levelDefenseBonus == bd.levelDefenseBonus
                    && armorDefenseBonus == bd.armorDefenseBonus
                    && defenseSubtotal == bd.defenseSubtotal
                    && Float.compare(defenseAfterDopamine, bd.defenseAfterDopamine) == 0
                    && debugDefenseOverridden == bd.debugDefenseOverridden
                    && hasArmorEnhance == hasArmEnh
                    && armorEnhanceLevel == armEnh) {
                return;
            }

            statsValid = true;
            statsTextMaxW = textMaxW;
            finalAttackDisplay = bd.finalAttackDisplay;
            baseAttack = bd.baseAttack;
            levelAttackBonus = bd.levelAttackBonus;
            weaponAttackBonus = bd.weaponAttackBonus;
            attackSubtotal = bd.attackSubtotal;
            attackUpPercent = bd.attackUpPercent;
            attackAfterEffect = bd.attackAfterEffect;
            dopamineBoostPercent = bd.dopamineBoostPercent;
            attackAfterDopamine = bd.attackAfterDopamine;
            doubleAttack = bd.doubleAttack;
            perHitAttack = bd.perHitAttack;
            debugAttackOverridden = bd.debugAttackOverridden;
            hasWeaponEnhance = hasWpnEnh;
            weaponEnhanceLevel = wpnEnh;

            finalDefenseDisplay = bd.finalDefenseDisplay;
            baseDefense = bd.baseDefense;
            levelDefenseBonus = bd.levelDefenseBonus;
            armorDefenseBonus = bd.armorDefenseBonus;
            defenseSubtotal = bd.defenseSubtotal;
            defenseAfterDopamine = bd.defenseAfterDopamine;
            debugDefenseOverridden = bd.debugDefenseOverridden;
            hasArmorEnhance = hasArmEnh;
            armorEnhanceLevel = armEnh;

            atkHeaderText = Localization.t("status.atk_header", bd.finalAttackDisplay);
            String wpnPctTag = hasWpnEnh ? Item.formatEnhancePercentTag(wpnEnh) : "";
            atkBaseLine = truncateToWidth(Localization.t("status.atk_base_line",
                    bd.baseAttack, bd.levelAttackBonus, bd.weaponAttackBonus, wpnPctTag),
                    textMaxW, smallMeasurer);
            atkUpLine = bd.attackUpPercent > 0
                    ? truncateToWidth(Localization.t("status.attack_up_line",
                            bd.attackUpPercent, GameRules.formatDecimalOne(bd.attackAfterEffect)),
                            textMaxW, smallMeasurer)
                    : "";
            atkDpLine = truncateToWidth(formatAttackDpLine(bd), textMaxW, smallMeasurer);
            doubleAttackLine = bd.doubleAttack
                    ? truncateToWidth(Localization.t("status.double_attack",
                            GameRules.formatDecimalOne(bd.perHitAttack)), textMaxW, smallMeasurer)
                    : "";

            defHeaderText = Localization.t("status.def_header", bd.finalDefenseDisplay);
            String armPctTag = hasArmEnh ? Item.formatEnhancePercentTag(armEnh) : "";
            defBaseLine = truncateToWidth(Localization.t("status.def_base_line",
                    bd.baseDefense, bd.levelDefenseBonus, bd.armorDefenseBonus, armPctTag),
                    textMaxW, smallMeasurer);
            String rawDefDpLine = bd.dopamineBoostPercent > 0
                    ? Localization.t("status.subtotal_dp_def", bd.defenseSubtotal, bd.dopamineBoostPercent,
                            GameRules.formatDecimalOne(bd.defenseAfterDopamine))
                    : Localization.t("status.subtotal_only", String.valueOf(bd.defenseSubtotal),
                            GameRules.formatDecimalOne(bd.defenseAfterDopamine));
            defDpLine = truncateToWidth(rawDefDpLine, textMaxW, smallMeasurer);
        }
    }

    private final StatusBreakdownRenderCache statusBreakdownCache = new StatusBreakdownRenderCache();

    /**
     * ショップメニュー描画キャッシュ（Issue #647）。
     * {@code shopMenuGeometry()} はカメラ位置依存の軽量算術でタップ判定と共通のため対象外とし、
     * ヘッダー部（所持金・持ち物数）とタイトル＆行データ部でダーティ判定を分離して保持する。
     * {@code selectedIndex} および購入可否は色決定のみに効くためキー外。
     */
    static final class ShopMenuRenderCache {
        private Localization.Language lang = null;
        private BitmapFont cachedHudFont = null;

        // ヘッダー部: playerGold / inventorySize / lang
        private boolean headerValid = false;
        private int cachedPlayerGold = Integer.MIN_VALUE;
        private int cachedInventorySize = Integer.MIN_VALUE;
        String headerText = "";

        // タイトル＆行データ部: kind / floorEvent / entries(件数＋要素参照) / lang / hudFont
        private boolean contentValid = false;
        private ShopMenu.Kind cachedKind = null;
        private FloorEvent cachedFloorEvent = null;
        private int cachedEntryCount = -1;
        private ShopMenu.Entry[] cachedEntries = new ShopMenu.Entry[8];

        String titleText = "";
        int rowCount = 0;
        String[] rowTexts = new String[8];
        int[] rowPrices = new int[8];
        String[] rowPriceTexts = new String[8];
        float[] rowPriceWidths = new float[8];

        void updateAssets(Localization.Language currentLang, BitmapFont hudFont) {
            if (lang != currentLang) {
                lang = currentLang;
                cachedHudFont = null;
                headerValid = false;
                contentValid = false;
            }
            if (cachedHudFont != hudFont) {
                cachedHudFont = hudFont;
                contentValid = false;
            }
        }

        void updateHeader(int playerGold, int inventorySize) {
            if (headerValid && cachedPlayerGold == playerGold && cachedInventorySize == inventorySize) {
                return;
            }
            headerValid = true;
            cachedPlayerGold = playerGold;
            cachedInventorySize = inventorySize;
            headerText = Localization.t("shop.header",
                    Localization.formatCurrency(playerGold), inventorySize, MallScreen.MAX_INVENTORY);
        }

        private void ensureCapacity(int size) {
            if (size <= cachedEntries.length) {
                return;
            }
            int newCap = Math.max(size, cachedEntries.length * 2);
            cachedEntries = new ShopMenu.Entry[newCap];
            rowTexts = new String[newCap];
            rowPrices = new int[newCap];
            rowPriceTexts = new String[newCap];
            rowPriceWidths = new float[newCap];
        }

        private boolean entriesMatch(List<ShopMenu.Entry> entries) {
            int sz = entries.size();
            if (sz != cachedEntryCount) {
                return false;
            }
            for (int i = 0; i < sz; i++) {
                if (cachedEntries[i] != entries.get(i)) {
                    return false;
                }
            }
            return true;
        }

        void updateContent(ShopMenu.Kind kind, FloorEvent floorEvent,
                           List<ShopMenu.Entry> entries, TextWidthMeasurer hudMeasurer) {
            if (contentValid && cachedKind == kind && cachedFloorEvent == floorEvent
                    && entriesMatch(entries)) {
                return;
            }
            contentValid = true;
            cachedKind = kind;
            cachedFloorEvent = floorEvent;
            titleText = kind.title()
                    + (floorEvent == FloorEvent.SALE ? Localization.t("shop.sale_tag") : "");

            int sz = entries.size();
            ensureCapacity(sz);
            cachedEntryCount = sz;
            rowCount = sz;
            for (int i = 0; i < sz; i++) {
                ShopMenu.Entry entry = entries.get(i);
                cachedEntries[i] = entry;
                int price = entry.effectivePrice(floorEvent);
                String desc = shopEntryDescription(entry);
                rowTexts[i] = entry.label() + "  -  " + desc;
                rowPrices[i] = price;
                String priceText = Localization.formatCurrency(price);
                rowPriceTexts[i] = priceText;
                rowPriceWidths[i] = hudMeasurer.measure(priceText);
            }
            for (int i = sz; i < cachedEntries.length; i++) {
                cachedEntries[i] = null;
                rowTexts[i] = null;
                rowPriceTexts[i] = null;
            }
        }
    }

    private final ShopMenuRenderCache shopMenuCache = new ShopMenuRenderCache();

    /** 魔改造ショップのフローチャート・魔改造済バッジ・詳細枠・修理・コンボ/効果選択・確認画面描画用キャッシュ（Issue #651 / #655 / #657 / #667）。 */
    static final class CustomShopRenderCache {
        private static final String[] FLOW_TITLE_KEYS = {
            "custom.flow_1",
            "custom.flow_2",
            "custom.flow_3",
            "custom.flow_4"
        };
        private static final int CUSTOM_EFFECT_VISIBLE_ROWS = 4;
        private static final int CUSTOM_CONFIRM_ROW_COUNT = 6;

        private Localization.Language lang = null;
        private BitmapFont cachedSmallFont = null;
        private BitmapFont cachedHudFont = null;
        private BitmapFont cachedHeadingFont = null;

        // フローチャート部: lang / smallFont / panelW / 正規化後 val1〜val4
        private boolean flowchartValid = false;
        private float cachedPanelW = Float.NaN;
        private final String[] cachedVals = new String[4];
        final String[] stepTitles = new String[4];
        final float[] stepTitleWidths = new float[4];
        final String[] stepVals = new String[4];
        final float[] stepValWidths = new float[4];

        // 魔改造済バッジ部: lang / smallFont
        private boolean badgeValid = false;
        String badgeText = "";
        float badgeTextWidth = 0f;

        // 詳細枠部（Issue #655）: lang / smallFont / panelW / showLine5 / item 不変属性
        private boolean detailValid = false;
        private float detailPanelW = Float.NaN;
        private boolean detailShowLine5 = false;
        private Item.Kind detailKind = null;
        private int detailEnhanceLevel = 0;
        private ComboEffect detailComboEffect = null;
        private int detailComboBonusPercent = 0;
        private boolean detailIsCustomized = false;
        private int detailEffectCount = 0;
        private ItemEffect.Kind[] detailEffectKinds = new ItemEffect.Kind[4];
        private Enemy.Category[] detailEffectTargets = new Enemy.Category[4];
        private int[] detailEffectPowers = new int[4];

        String detailHeaderPrefix = "";
        float detailHeaderPrefixWidth = 0f;
        String detailName = "";
        String detailStatsLine = "";
        String detailEffectsLine = "";
        String detailComboLine = "";
        String detailMetaLine = "";

        // 修理画面部（Issue #657）: 装備タグ/prefix幅・可視行テキスト・費用/セール/所持金
        private boolean repairPrefixValid = false;
        String repairEquippedTag = "";
        float repairPrefixW = 0f;

        private boolean repairRowsValid = false;
        private float repairRowsPanelW = Float.NaN;
        private int repairRowsCount = 0;
        private final Item.Kind[] repairRowKinds = new Item.Kind[CUSTOM_REPAIR_VISIBLE_ROWS];
        private final int[] repairRowEnhance = new int[CUSTOM_REPAIR_VISIBLE_ROWS];
        private final int[] repairRowCounts = new int[CUSTOM_REPAIR_VISIBLE_ROWS];
        private final boolean[] repairRowCustomized = new boolean[CUSTOM_REPAIR_VISIBLE_ROWS];
        final String[] repairRowTexts = new String[CUSTOM_REPAIR_VISIBLE_ROWS];

        private boolean repairCostValid = false;
        private int repairCachedFee = 0;
        private int repairCachedRawFee = 0;
        private boolean repairCachedIsSale = false;
        private int repairCachedPlayerGold = 0;
        private int repairCachedEnhanceLevel = 0;
        String repairFeeStr = "";
        float repairFeeWidth = 0f;
        String repairSaleInline = "";
        String repairRegText = "";
        float repairRegPrefixWidth = 0f;
        float repairRegPriceWidth = 0f;
        String repairRestoreNote = "";
        String repairGoldStr = "";
        float repairGoldWidth = 0f;

        // ステップ3（合成効果選択、Issue #667）
        private boolean comboStepValid = false;
        private float comboStepPanelW = Float.NaN;
        private Item.Kind comboStepBaseKind = null;
        private Item.Kind comboStepMatKind = null;
        private boolean comboStepHasTwo = false;
        private boolean comboStepReplace = false;
        private ComboEffect comboStepExisting = null;
        private int comboStepExistingRate = 0;
        private ComboEffect comboStepCandidate = null;
        private int comboStepCandidateRate = 0;
        String comboStepBaseVal = "";
        String comboStepMatVal = "";
        String comboStepComboVal = "";
        int comboStepRadioCount = 0;
        final String[] comboStepTitles = new String[2];
        final boolean[] comboStepHasEffect = new boolean[2];
        final String[] comboStepEffectLabels = new String[2];
        final String[] comboStepRateTexts = new String[2];
        final float[] comboStepRateWidths = new float[2];
        final String[] comboStepDescs = new String[2];

        // ステップ4（付与効果選択、Issue #667）: 候補リスト側と選択状態側を分離
        private boolean effectsCandValid = false;
        private float effectsCandPanelW = Float.NaN;
        private int effectsCandDrawCount = 0;
        private final ItemEffect.Kind[] effectsCandKinds = new ItemEffect.Kind[CUSTOM_EFFECT_VISIBLE_ROWS];
        private final Enemy.Category[] effectsCandTargets = new Enemy.Category[CUSTOM_EFFECT_VISIBLE_ROWS];
        private final int[] effectsCandPowers = new int[CUSTOM_EFFECT_VISIBLE_ROWS];
        private final String[] effectsCandSources = new String[CUSTOM_EFFECT_VISIBLE_ROWS];
        final String[] effectsCandRowTexts = new String[CUSTOM_EFFECT_VISIBLE_ROWS];
        final String[] effectsCandRowDescs = new String[CUSTOM_EFFECT_VISIBLE_ROWS];

        private boolean effectsStateValid = false;
        private Item.Kind effectsStateBaseKind = null;
        private Item.Kind effectsStateMatKind = null;
        private boolean effectsStateHasTwo = false;
        private boolean effectsStateReplace = false;
        private ComboEffect effectsStateExisting = null;
        private ComboEffect effectsStateCandidate = null;
        private int effectsStateCandCount = 0;
        private int effectsStateSelCount = 0;
        private int effectsStateRequired = 0;
        String effectsBaseVal = "";
        String effectsMatVal = "";
        String effectsComboVal = "";
        String effectsFlowVal = "";
        String effectsCountText = "";

        // 確認画面（Issue #667）: 6行テーブル側と費用・所持金側を分離
        private boolean confirmRowsValid = false;
        private float confirmRowsPanelW = Float.NaN;
        private Item.Kind confirmRowsBaseKind = null;
        private Item.Kind confirmRowsMatKind = null;
        private boolean confirmRowsSameEquip = false;
        private int confirmRowsBaseEnhance = 0;
        private int confirmRowsResultEnhance = 0;
        private boolean confirmRowsHasTwo = false;
        private boolean confirmRowsReplace = false;
        private ComboEffect confirmRowsExisting = null;
        private ComboEffect confirmRowsCandidate = null;
        private int confirmRowsFxCount = 0;
        private final ItemEffect.Kind[] confirmRowsFxKinds = new ItemEffect.Kind[2];
        private final Enemy.Category[] confirmRowsFxTargets = new Enemy.Category[2];
        private final int[] confirmRowsFxPowers = new int[2];
        final String[] confirmLabels = new String[CUSTOM_CONFIRM_ROW_COUNT];
        final String[] confirmValues = new String[CUSTOM_CONFIRM_ROW_COUNT];

        private boolean confirmCostValid = false;
        private int confirmCachedFee = 0;
        private int confirmCachedRawFee = 0;
        private boolean confirmCachedIsSale = false;
        private int confirmCachedPlayerGold = 0;
        String confirmFeeLabel = "";
        String confirmFeeStr = "";
        float confirmFeeWidth = 0f;
        String confirmSaleInline = "";
        String confirmRegText = "";
        float confirmRegPrefixWidth = 0f;
        float confirmRegPriceWidth = 0f;
        String confirmGoldStr = "";
        float confirmGoldWidth = 0f;

        // 共通フッター・ボタン幅・入口画面・ステップ1/2一覧（Issue #686）
        private boolean footerValid = false;
        private String cachedFooterText = null;
        private float cachedFooterMaxW = Float.NaN;
        String footerFittedText = "";

        private boolean buttonLabelValid = false;
        private String cachedButtonLabel = null;
        float buttonLabelWidth = 0f;

        private boolean entryLabelsValid = false;
        String entryTitleNormal = "";
        String entryTitleSale = "";
        String entryFooter = "";
        String entryPrompt = "";
        final String[] entryOptionLabels = new String[CustomShopSession.ENTRY_OPTION_COUNT];

        private boolean itemSelectLabelsValid = false;
        String itemSelectTitle = "";
        String itemSelectFooterStep1 = "";
        String itemSelectFooterStep2 = "";
        String itemSelectPromptStep1 = "";
        String itemSelectPromptStep2 = "";
        String itemSelectEmptyBag = "";

        private boolean itemSelectPrefixValid = false;
        String itemSelectEquippedTag = "";
        float itemSelectPrefixW = 0f;

        private boolean itemSelectRowsValid = false;
        private float itemSelectRowsPanelW = Float.NaN;
        private boolean itemSelectRowsIsStep2 = false;
        private int itemSelectRowsBaseIdx = -1;
        private int itemSelectRowsTotalSize = 0;
        private int itemSelectRowsStart = 0;
        private int itemSelectRowsCount = 0;
        private final Item.Kind[] itemSelectRowKinds = new Item.Kind[CUSTOM_LIST_VISIBLE_ROWS];
        private final int[] itemSelectRowEnhance = new int[CUSTOM_LIST_VISIBLE_ROWS];
        private final int[] itemSelectRowCounts = new int[CUSTOM_LIST_VISIBLE_ROWS];
        private final boolean[] itemSelectRowCustomized = new boolean[CUSTOM_LIST_VISIBLE_ROWS];
        final String[] itemSelectRowTexts = new String[CUSTOM_LIST_VISIBLE_ROWS];
        final boolean[] itemSelectRowSelectable = new boolean[CUSTOM_LIST_VISIBLE_ROWS];

        private static String normalizeVal(String val) {
            return (val != null && !val.isEmpty()) ? val : "-";
        }

        private static boolean strEq(String a, String b) {
            return a == null ? b == null : a.equals(b);
        }

        private static boolean comboEq(ComboEffect a, ComboEffect b) {
            return a == null ? b == null : a.equals(b);
        }

        void updateAssets(Localization.Language currentLang, BitmapFont smallFont) {
            if (lang != currentLang) {
                lang = currentLang;
                cachedSmallFont = null;
                cachedHudFont = null;
                cachedHeadingFont = null;
                flowchartValid = false;
                badgeValid = false;
                detailValid = false;
                repairPrefixValid = false;
                repairRowsValid = false;
                repairCostValid = false;
                comboStepValid = false;
                effectsCandValid = false;
                effectsStateValid = false;
                confirmRowsValid = false;
                confirmCostValid = false;
                footerValid = false;
                buttonLabelValid = false;
                entryLabelsValid = false;
                itemSelectLabelsValid = false;
                itemSelectPrefixValid = false;
                itemSelectRowsValid = false;
            }
            if (cachedSmallFont != smallFont) {
                cachedSmallFont = smallFont;
                flowchartValid = false;
                badgeValid = false;
                detailValid = false;
                repairCostValid = false;
                comboStepValid = false;
                effectsCandValid = false;
                confirmCostValid = false;
                footerValid = false;
            }
        }

        void updateHudFont(BitmapFont hudFont) {
            if (cachedHudFont != hudFont) {
                cachedHudFont = hudFont;
                repairPrefixValid = false;
                repairRowsValid = false;
                repairCostValid = false;
                comboStepValid = false;
                effectsCandValid = false;
                confirmRowsValid = false;
                buttonLabelValid = false;
                itemSelectPrefixValid = false;
                itemSelectRowsValid = false;
            }
        }

        void updateHeadingFont(BitmapFont headingFont) {
            if (cachedHeadingFont != headingFont) {
                cachedHeadingFont = headingFont;
                confirmCostValid = false;
            }
        }

        /**
         * 魔改造ステップ3（合成効果選択）の表示文字列・省略・レート幅をキャッシュ更新する（Issue #667）。
         * radioCursor・色・ボタン状態は描画側で決定するためキー外。
         */
        void updateComboStep(float panelW, Item.Kind baseKind, Item.Kind matKind,
                             boolean hasTwo, boolean replace,
                             ComboEffect existingCombo, int existingRate,
                             ComboEffect candidateCombo, int candidateRate,
                             TextWidthMeasurer hudMeasurer, TextWidthMeasurer smallMeasurer) {
            if (comboStepValid
                    && comboStepPanelW == panelW
                    && comboStepBaseKind == baseKind
                    && comboStepMatKind == matKind
                    && comboStepHasTwo == hasTwo
                    && comboStepReplace == replace
                    && comboEq(comboStepExisting, existingCombo)
                    && comboStepExistingRate == existingRate
                    && comboEq(comboStepCandidate, candidateCombo)
                    && comboStepCandidateRate == candidateRate) {
                return;
            }
            comboStepValid = true;
            comboStepPanelW = panelW;
            comboStepBaseKind = baseKind;
            comboStepMatKind = matKind;
            comboStepHasTwo = hasTwo;
            comboStepReplace = replace;
            comboStepExisting = existingCombo;
            comboStepExistingRate = existingRate;
            comboStepCandidate = candidateCombo;
            comboStepCandidateRate = candidateRate;

            comboStepBaseVal = baseKind.label();
            comboStepMatVal = matKind.label();
            if (hasTwo && !replace) {
                comboStepComboVal = Localization.t("custom.combo_keep_tag", existingCombo.label());
            } else if (hasTwo) {
                comboStepComboVal = Localization.t("custom.combo_replace_tag", candidateCombo.label());
            } else if (candidateCombo != null) {
                comboStepComboVal = Localization.t("custom.combo_new_tag", candidateCombo.label());
            } else if (existingCombo != null) {
                comboStepComboVal = Localization.t("custom.combo_keep_tag", existingCombo.label());
            } else {
                comboStepComboVal = Localization.t("custom.detail_none");
            }

            comboStepRadioCount = hasTwo ? 2 : 1;
            float cardW = panelW - MENU_PAD_X * 2f;
            float textMaxW = cardW - 56f;
            for (int i = 0; i < comboStepRadioCount; i++) {
                String radioTitle;
                ComboEffect effect;
                int rate;
                if (hasTwo && i == 0) {
                    radioTitle = Localization.t("custom.combo_keep_radio");
                    effect = existingCombo;
                    rate = existingRate;
                } else if (hasTwo) {
                    radioTitle = Localization.t("custom.combo_replace_radio");
                    effect = candidateCombo;
                    rate = candidateRate;
                } else if (candidateCombo != null) {
                    radioTitle = Localization.t("custom.combo_new_radio");
                    effect = candidateCombo;
                    rate = candidateRate;
                } else if (existingCombo != null) {
                    radioTitle = Localization.t("custom.combo_keep_radio");
                    effect = existingCombo;
                    rate = existingRate;
                } else {
                    radioTitle = Localization.t("custom.combo_none_radio");
                    effect = null;
                    rate = 0;
                }
                comboStepTitles[i] = truncateToWidth(radioTitle, textMaxW, hudMeasurer);
                if (effect != null) {
                    String rateText = Localization.t("custom.combo_rate", rate);
                    float rateW = smallMeasurer.measure(rateText);
                    comboStepHasEffect[i] = true;
                    comboStepRateTexts[i] = rateText;
                    comboStepRateWidths[i] = rateW;
                    comboStepEffectLabels[i] = truncateToWidth(effect.label(), textMaxW - rateW - 16f, smallMeasurer);
                    comboStepDescs[i] = truncateToWidth(effect.description(), textMaxW, smallMeasurer);
                } else {
                    comboStepHasEffect[i] = false;
                    comboStepRateTexts[i] = "";
                    comboStepRateWidths[i] = 0f;
                    comboStepEffectLabels[i] = "";
                    comboStepDescs[i] = truncateToWidth(Localization.t("custom.combo_high_r_hint"), textMaxW, smallMeasurer);
                }
            }
            for (int i = comboStepRadioCount; i < 2; i++) {
                comboStepTitles[i] = "";
                comboStepHasEffect[i] = false;
                comboStepRateTexts[i] = "";
                comboStepRateWidths[i] = 0f;
                comboStepEffectLabels[i] = "";
                comboStepDescs[i] = "";
            }
        }

        /**
         * 魔改造ステップ4（付与効果選択）の候補リスト表示文字列・省略をキャッシュ更新する（Issue #667）。
         * チェック状態の切替やカーソル移動では無効化されない。
         */
        void updateEffectsCandidates(float panelW, List<CustomShop.EffectCandidate> cands,
                                     TextWidthMeasurer hudMeasurer, TextWidthMeasurer smallMeasurer) {
            int drawCount = cands == null ? 0 : Math.min(CUSTOM_EFFECT_VISIBLE_ROWS, cands.size());
            boolean match = effectsCandValid
                    && effectsCandPanelW == panelW
                    && effectsCandDrawCount == drawCount;
            if (match) {
                for (int i = 0; i < drawCount; i++) {
                    CustomShop.EffectCandidate cand = cands.get(i);
                    ItemEffect fx = cand.effect;
                    if (fx.kind != effectsCandKinds[i]
                            || fx.targetCategory != effectsCandTargets[i]
                            || fx.powerRarity != effectsCandPowers[i]
                            || !strEq(cand.sourceItemName, effectsCandSources[i])) {
                        match = false;
                        break;
                    }
                }
            }
            if (match) {
                return;
            }
            effectsCandValid = true;
            effectsCandPanelW = panelW;
            effectsCandDrawCount = drawCount;
            float rowW = panelW - MENU_PAD_X * 2f;
            float textMaxW = rowW - 44f;
            for (int i = 0; i < drawCount; i++) {
                CustomShop.EffectCandidate cand = cands.get(i);
                ItemEffect fx = cand.effect;
                effectsCandKinds[i] = fx.kind;
                effectsCandTargets[i] = fx.targetCategory;
                effectsCandPowers[i] = fx.powerRarity;
                effectsCandSources[i] = cand.sourceItemName;
                String rowText = fx.label() + "（" + cand.sourceItemName + "）";
                effectsCandRowTexts[i] = truncateToWidth(rowText, textMaxW, hudMeasurer);
                effectsCandRowDescs[i] = truncateToWidth(fx.description(), textMaxW, smallMeasurer);
            }
            for (int i = drawCount; i < CUSTOM_EFFECT_VISIBLE_ROWS; i++) {
                effectsCandKinds[i] = null;
                effectsCandTargets[i] = null;
                effectsCandPowers[i] = 0;
                effectsCandSources[i] = null;
                effectsCandRowTexts[i] = "";
                effectsCandRowDescs[i] = "";
            }
        }

        /**
         * 魔改造ステップ4（付与効果選択）の選択状態・フローチャート値をキャッシュ更新する（Issue #667）。
         * 候補リスト側の省略結果とは独立に更新される。
         */
        void updateEffectsState(Item.Kind baseKind, Item.Kind matKind,
                                boolean hasTwo, boolean replace,
                                ComboEffect existingCombo, ComboEffect candidateCombo,
                                int candCount, int selCount, int required) {
            if (effectsStateValid
                    && effectsStateBaseKind == baseKind
                    && effectsStateMatKind == matKind
                    && effectsStateHasTwo == hasTwo
                    && effectsStateReplace == replace
                    && comboEq(effectsStateExisting, existingCombo)
                    && comboEq(effectsStateCandidate, candidateCombo)
                    && effectsStateCandCount == candCount
                    && effectsStateSelCount == selCount
                    && effectsStateRequired == required) {
                return;
            }
            effectsStateValid = true;
            effectsStateBaseKind = baseKind;
            effectsStateMatKind = matKind;
            effectsStateHasTwo = hasTwo;
            effectsStateReplace = replace;
            effectsStateExisting = existingCombo;
            effectsStateCandidate = candidateCombo;
            effectsStateCandCount = candCount;
            effectsStateSelCount = selCount;
            effectsStateRequired = required;

            effectsBaseVal = baseKind.label();
            effectsMatVal = matKind.label();
            if (hasTwo && !replace) {
                effectsComboVal = Localization.t("custom.combo_keep_tag", existingCombo.label());
            } else if (candidateCombo != null) {
                effectsComboVal = candidateCombo.label();
            } else if (existingCombo != null) {
                effectsComboVal = Localization.t("custom.combo_keep_tag", existingCombo.label());
            } else {
                effectsComboVal = Localization.t("custom.detail_none");
            }
            effectsFlowVal = candCount == 0
                    ? Localization.t("custom.no_effects")
                    : Localization.t("custom.effects_flow_count", selCount);
            effectsCountText = Localization.t("custom.effects_selected_count", selCount, required);
        }

        /**
         * 魔改造確認画面の6行テーブル文字列・省略をキャッシュ更新する（Issue #667）。
         * playerGold やセール有無の変動では無効化されない。
         */
        void updateConfirmRows(float panelW, Item.Kind baseKind, Item.Kind matKind,
                               boolean sameEquipment, int baseEnhance, int resultEnhance,
                               boolean hasTwo, boolean replace,
                               ComboEffect existingCombo, ComboEffect candidateCombo,
                               List<ItemEffect> selectedEffects, TextWidthMeasurer hudMeasurer) {
            int fxCount = selectedEffects == null ? 0 : Math.min(2, selectedEffects.size());
            boolean match = confirmRowsValid
                    && confirmRowsPanelW == panelW
                    && confirmRowsBaseKind == baseKind
                    && confirmRowsMatKind == matKind
                    && confirmRowsSameEquip == sameEquipment
                    && confirmRowsBaseEnhance == baseEnhance
                    && confirmRowsResultEnhance == resultEnhance
                    && confirmRowsHasTwo == hasTwo
                    && confirmRowsReplace == replace
                    && comboEq(confirmRowsExisting, existingCombo)
                    && comboEq(confirmRowsCandidate, candidateCombo)
                    && confirmRowsFxCount == fxCount;
            if (match) {
                for (int i = 0; i < fxCount; i++) {
                    ItemEffect fx = selectedEffects.get(i);
                    if (fx.kind != confirmRowsFxKinds[i]
                            || fx.targetCategory != confirmRowsFxTargets[i]
                            || fx.powerRarity != confirmRowsFxPowers[i]) {
                        match = false;
                        break;
                    }
                }
            }
            if (match) {
                return;
            }
            confirmRowsValid = true;
            confirmRowsPanelW = panelW;
            confirmRowsBaseKind = baseKind;
            confirmRowsMatKind = matKind;
            confirmRowsSameEquip = sameEquipment;
            confirmRowsBaseEnhance = baseEnhance;
            confirmRowsResultEnhance = resultEnhance;
            confirmRowsHasTwo = hasTwo;
            confirmRowsReplace = replace;
            confirmRowsExisting = existingCombo;
            confirmRowsCandidate = candidateCombo;
            confirmRowsFxCount = fxCount;
            for (int i = 0; i < fxCount; i++) {
                ItemEffect fx = selectedEffects.get(i);
                confirmRowsFxKinds[i] = fx.kind;
                confirmRowsFxTargets[i] = fx.targetCategory;
                confirmRowsFxPowers[i] = fx.powerRarity;
            }
            for (int i = fxCount; i < 2; i++) {
                confirmRowsFxKinds[i] = null;
                confirmRowsFxTargets[i] = null;
                confirmRowsFxPowers[i] = 0;
            }

            String fx1 = fxCount >= 1
                    ? selectedEffects.get(0).label() : Localization.t("custom.detail_none");
            String fx2 = fxCount >= 2
                    ? selectedEffects.get(1).label() : Localization.t("custom.detail_none");
            String comboSummary;
            if (hasTwo && !replace) {
                comboSummary = Localization.t("custom.combo_keep_tag", existingCombo.label());
            } else if (hasTwo) {
                comboSummary = Localization.t("custom.combo_replace_tag", candidateCombo.label());
            } else if (candidateCombo != null) {
                comboSummary = candidateCombo.label();
            } else if (existingCombo != null) {
                comboSummary = Localization.t("custom.combo_keep_tag", existingCombo.label());
            } else {
                comboSummary = Localization.t("custom.detail_none");
            }
            String enhanceSummary = sameEquipment
                    ? Item.formatEnhanceSigned(baseEnhance) + " → "
                            + Item.formatEnhanceSigned(resultEnhance)
                    : Localization.t("custom.confirm_enhance_keep", Item.formatEnhanceSigned(baseEnhance));

            confirmLabels[0] = Localization.t("custom.confirm_base");
            confirmLabels[1] = Localization.t("custom.confirm_material");
            confirmLabels[2] = Localization.t("custom.confirm_enhance");
            confirmLabels[3] = Localization.t("custom.confirm_combo");
            confirmLabels[4] = Localization.t("custom.confirm_effect1");
            confirmLabels[5] = Localization.t("custom.confirm_effect2");

            float valueMaxW = panelW - 180f - MENU_PAD_X;
            confirmValues[0] = truncateToWidth(baseKind.label(), valueMaxW, hudMeasurer);
            confirmValues[1] = truncateToWidth(
                    Localization.t("custom.confirm_consumed", matKind.label()), valueMaxW, hudMeasurer);
            confirmValues[2] = truncateToWidth(enhanceSummary, valueMaxW, hudMeasurer);
            confirmValues[3] = truncateToWidth(comboSummary, valueMaxW, hudMeasurer);
            confirmValues[4] = truncateToWidth(fx1, valueMaxW, hudMeasurer);
            confirmValues[5] = truncateToWidth(fx2, valueMaxW, hudMeasurer);
        }

        /**
         * 魔改造確認画面の費用・セール表示・所持金文字列と幅をキャッシュ更新する（Issue #667）。
         * 6行テーブル側とは独立に更新され、canAfford は色・ボタン状態のみのためキー外。
         */
        void updateConfirmCost(int fee, int rawFee, boolean isSale, int playerGold,
                               TextWidthMeasurer headingMeasurer, TextWidthMeasurer smallMeasurer) {
            if (confirmCostValid
                    && confirmCachedFee == fee
                    && confirmCachedRawFee == rawFee
                    && confirmCachedIsSale == isSale
                    && confirmCachedPlayerGold == playerGold) {
                return;
            }
            confirmCostValid = true;
            confirmCachedFee = fee;
            confirmCachedRawFee = rawFee;
            confirmCachedIsSale = isSale;
            confirmCachedPlayerGold = playerGold;

            confirmFeeLabel = Localization.t("custom.confirm_fee");
            confirmFeeStr = Localization.formatCurrency(fee);
            if (isSale) {
                confirmFeeWidth = headingMeasurer.measure(confirmFeeStr);
                confirmSaleInline = Localization.t("custom.sale_inline");
                String regPrefix = Localization.t("custom.regular_price_label") + " ";
                String regPrice = Localization.formatCurrency(rawFee);
                confirmRegText = regPrefix + regPrice;
                confirmRegPrefixWidth = smallMeasurer.measure(regPrefix);
                confirmRegPriceWidth = smallMeasurer.measure(regPrice);
            } else {
                confirmFeeWidth = 0f;
                confirmSaleInline = "";
                confirmRegText = "";
                confirmRegPrefixWidth = 0f;
                confirmRegPriceWidth = 0f;
            }
            confirmGoldStr = Localization.t("custom.confirm_gold", Localization.formatCurrency(playerGold));
            confirmGoldWidth = smallMeasurer.measure(confirmGoldStr);
        }

        /**
         * 魔改造ショップ全画面共通フッターの省略結果をキャッシュ更新する（Issue #686）。
         */
        String updateFooter(String footerText, float maxW, TextWidthMeasurer smallMeasurer) {
            if (footerValid && cachedFooterMaxW == maxW && strEq(cachedFooterText, footerText)) {
                return footerFittedText;
            }
            footerValid = true;
            cachedFooterText = footerText;
            cachedFooterMaxW = maxW;
            footerFittedText = truncateToWidth(footerText, maxW, smallMeasurer);
            return footerFittedText;
        }

        /**
         * 魔改造ショップのボタンラベル幅を単一スロットでキャッシュ更新する（Issue #686）。
         * 現行の drawCustomShopMenu() は画面排他切り替えのため1フレーム1回（drawNpcClaimMenu() も排他）。
         */
        float updateButtonLabelWidth(String label, TextWidthMeasurer hudMeasurer) {
            if (buttonLabelValid && strEq(cachedButtonLabel, label)) {
                return buttonLabelWidth;
            }
            buttonLabelValid = true;
            cachedButtonLabel = label;
            buttonLabelWidth = hudMeasurer.measure(label);
            return buttonLabelWidth;
        }

        /**
         * 魔改造ショップ入口画面の固定ラベル・セール見出しをキャッシュ更新する（Issue #686）。
         */
        void updateEntryLabels() {
            if (entryLabelsValid) {
                return;
            }
            entryLabelsValid = true;
            entryTitleNormal = DepositNpc.NpcKind.BLACKSMITH.label();
            entryTitleSale = entryTitleNormal + Localization.t("shop.sale_tag");
            entryFooter = Localization.t("custom.footer_entry");
            entryPrompt = Localization.t("custom.entry_prompt");
            for (int i = 0; i < CustomShopSession.ENTRY_OPTION_COUNT; i++) {
                entryOptionLabels[i] = (i == CustomShopSession.ENTRY_CUSTOMIZE)
                        ? Localization.t("custom.entry_customize")
                        : (i == CustomShopSession.ENTRY_REPAIR
                                ? Localization.t("custom.entry_repair")
                                : Localization.t("custom.entry_leave"));
            }
        }

        /**
         * 魔改造ステップ1/2（ベース・素材選択）の固定ラベルをキャッシュ更新する（Issue #686）。
         */
        void updateItemSelectLabels() {
            if (itemSelectLabelsValid) {
                return;
            }
            itemSelectLabelsValid = true;
            itemSelectTitle = Localization.t("custom.title_customize");
            itemSelectFooterStep1 = Localization.t("custom.footer_step1");
            itemSelectFooterStep2 = Localization.t("custom.footer_step2");
            itemSelectPromptStep1 = Localization.t("custom.step1_prompt");
            itemSelectPromptStep2 = Localization.t("custom.step2_prompt");
            itemSelectEmptyBag = Localization.t("npc.empty_bag");
        }

        /**
         * 魔改造ステップ1/2の装備タグと prefix 幅をキャッシュ更新する（Issue #686）。
         */
        void updateItemSelectPrefix(TextWidthMeasurer hudMeasurer) {
            if (itemSelectPrefixValid) {
                return;
            }
            itemSelectPrefixValid = true;
            itemSelectEquippedTag = Localization.t("npc.tag_equipped");
            itemSelectPrefixW = hudMeasurer.measure(itemSelectEquippedTag + " ");
            itemSelectRowsValid = false;
        }

        /**
         * 魔改造ステップ1/2の可視行テキストと選択可否をキャッシュ更新する（Issue #686）。
         * items.size() >= 2 が selectable に影響するため totalSize もキーに含める。
         */
        void updateItemSelectRows(float panelW, boolean isStep2, int baseIdx,
                                  List<Item> items, int start, int end,
                                  TextWidthMeasurer hudMeasurer) {
            int totalSize = items == null ? 0 : items.size();
            int count = Math.max(0, Math.min(CUSTOM_LIST_VISIBLE_ROWS, end - start));
            boolean match = itemSelectRowsValid
                    && itemSelectRowsPanelW == panelW
                    && itemSelectRowsIsStep2 == isStep2
                    && itemSelectRowsBaseIdx == baseIdx
                    && itemSelectRowsTotalSize == totalSize
                    && itemSelectRowsStart == start
                    && itemSelectRowsCount == count;
            if (match) {
                for (int r = 0; r < count; r++) {
                    Item it = items.get(start + r);
                    boolean customized = CustomShop.isCustomized(it);
                    if (itemSelectRowKinds[r] != it.kind
                            || itemSelectRowEnhance[r] != it.enhanceLevel
                            || itemSelectRowCounts[r] != it.count
                            || itemSelectRowCustomized[r] != customized) {
                        match = false;
                        break;
                    }
                }
            }
            if (match) {
                return;
            }
            itemSelectRowsValid = true;
            itemSelectRowsPanelW = panelW;
            itemSelectRowsIsStep2 = isStep2;
            itemSelectRowsBaseIdx = baseIdx;
            itemSelectRowsTotalSize = totalSize;
            itemSelectRowsStart = start;
            itemSelectRowsCount = count;
            for (int r = 0; r < count; r++) {
                int idx = start + r;
                Item it = items.get(idx);
                boolean customized = CustomShop.isCustomized(it);
                boolean selectable;
                String statusTag = "";
                if (!isStep2) {
                    selectable = CustomShop.isEligibleBase(it) && totalSize >= 2;
                    if (!CustomShop.isEligibleBase(it)) {
                        statusTag = Localization.t("npc.tag_invalid");
                    } else if (it.enhanceLevel >= Item.MAX_ENHANCE) {
                        statusTag = Localization.t("npc.tag_max");
                    }
                } else {
                    selectable = (idx != baseIdx);
                    if (idx == baseIdx) {
                        statusTag = Localization.t("custom.tag_base");
                    }
                }
                itemSelectRowKinds[r] = it.kind;
                itemSelectRowEnhance[r] = it.enhanceLevel;
                itemSelectRowCounts[r] = it.count;
                itemSelectRowCustomized[r] = customized;
                itemSelectRowSelectable[r] = selectable;
                float maxBodyW = npcMenuBodyMaxWidth(panelW, itemSelectPrefixW) - (customized ? 86f : 0f);
                itemSelectRowTexts[r] = formatNpcItemRowText(it, statusTag, maxBodyW, hudMeasurer);
            }
            for (int r = count; r < CUSTOM_LIST_VISIBLE_ROWS; r++) {
                itemSelectRowKinds[r] = null;
                itemSelectRowEnhance[r] = 0;
                itemSelectRowCounts[r] = 0;
                itemSelectRowCustomized[r] = false;
                itemSelectRowSelectable[r] = false;
                itemSelectRowTexts[r] = "";
            }
        }

        /**
         * 魔改造ショップ修理画面の装備タグと prefix 幅をキャッシュ更新する（Issue #657）。
         */
        void updateRepairPrefix(TextWidthMeasurer hudMeasurer) {
            if (repairPrefixValid) {
                return;
            }
            repairPrefixValid = true;
            repairEquippedTag = Localization.t("npc.tag_equipped");
            repairPrefixW = hudMeasurer.measure(repairEquippedTag + " ");
            repairRowsValid = false;
        }

        /**
         * 魔改造ショップ修理画面の可視行テキストをキャッシュ更新する（Issue #657）。
         * 修理で enhanceLevel が変わり得るため、各行の kind / enhanceLevel / count / customized をキーに含める。
         * equipped と選択状態は描画側で色/表示分岐のみに使うためキー外。
         */
        void updateRepairRows(float panelW, List<Item> repairable, int start, int end,
                              TextWidthMeasurer hudMeasurer) {
            int count = Math.max(0, Math.min(CUSTOM_REPAIR_VISIBLE_ROWS, end - start));
            boolean match = repairRowsValid
                    && repairRowsPanelW == panelW
                    && repairRowsCount == count;
            if (match) {
                for (int r = 0; r < count; r++) {
                    Item it = repairable.get(start + r);
                    boolean customized = CustomShop.isCustomized(it);
                    if (repairRowKinds[r] != it.kind
                            || repairRowEnhance[r] != it.enhanceLevel
                            || repairRowCounts[r] != it.count
                            || repairRowCustomized[r] != customized) {
                        match = false;
                        break;
                    }
                }
            }
            if (match) {
                return;
            }
            repairRowsValid = true;
            repairRowsPanelW = panelW;
            repairRowsCount = count;
            for (int r = 0; r < count; r++) {
                Item it = repairable.get(start + r);
                boolean customized = CustomShop.isCustomized(it);
                repairRowKinds[r] = it.kind;
                repairRowEnhance[r] = it.enhanceLevel;
                repairRowCounts[r] = it.count;
                repairRowCustomized[r] = customized;
                float maxBodyW = npcMenuBodyMaxWidth(panelW, repairPrefixW) - (customized ? 86f : 0f);
                repairRowTexts[r] = formatNpcItemRowText(it, "", maxBodyW, hudMeasurer);
            }
            for (int r = count; r < CUSTOM_REPAIR_VISIBLE_ROWS; r++) {
                repairRowKinds[r] = null;
                repairRowEnhance[r] = 0;
                repairRowCounts[r] = 0;
                repairRowCustomized[r] = false;
                repairRowTexts[r] = "";
            }
        }

        /**
         * 魔改造ショップ修理画面の費用・セール表示・補足・所持金文字列と幅をキャッシュ更新する（Issue #657）。
         * canRepair は色・ボタン状態のみなのでキー外。
         */
        void updateRepairCost(int repairFee, int rawFee, boolean isSale, int playerGold, int enhanceLevel,
                              TextWidthMeasurer hudMeasurer, TextWidthMeasurer smallMeasurer) {
            if (repairCostValid
                    && repairCachedFee == repairFee
                    && repairCachedRawFee == rawFee
                    && repairCachedIsSale == isSale
                    && repairCachedPlayerGold == playerGold
                    && repairCachedEnhanceLevel == enhanceLevel) {
                return;
            }
            repairCostValid = true;
            repairCachedFee = repairFee;
            repairCachedRawFee = rawFee;
            repairCachedIsSale = isSale;
            repairCachedPlayerGold = playerGold;
            repairCachedEnhanceLevel = enhanceLevel;

            repairFeeStr = Localization.formatCurrency(repairFee);
            if (isSale) {
                repairFeeWidth = hudMeasurer.measure(repairFeeStr);
                repairSaleInline = Localization.t("custom.sale_inline");
                String regPrefix = Localization.t("custom.regular_price_label") + " ";
                String regPrice = Localization.formatCurrency(rawFee);
                repairRegText = regPrefix + regPrice;
                repairRegPrefixWidth = smallMeasurer.measure(regPrefix);
                repairRegPriceWidth = smallMeasurer.measure(regPrice);
            } else {
                repairFeeWidth = 0f;
                repairSaleInline = "";
                repairRegText = "";
                repairRegPrefixWidth = 0f;
                repairRegPriceWidth = 0f;
            }
            repairRestoreNote = Localization.t("custom.repair_restore_note",
                    Item.formatEnhanceSigned(enhanceLevel));
            repairGoldStr = Localization.t("custom.confirm_gold", Localization.formatCurrency(playerGold));
            repairGoldWidth = smallMeasurer.measure(repairGoldStr);
        }

        void updateFlowchart(float panelW, String val1, String val2, String val3, String val4,
                             TextWidthMeasurer smallMeasurer) {
            String d0 = normalizeVal(val1);
            String d1 = normalizeVal(val2);
            String d2 = normalizeVal(val3);
            String d3 = normalizeVal(val4);
            if (flowchartValid && cachedPanelW == panelW
                    && strEq(cachedVals[0], d0)
                    && strEq(cachedVals[1], d1)
                    && strEq(cachedVals[2], d2)
                    && strEq(cachedVals[3], d3)) {
                return;
            }
            flowchartValid = true;
            cachedPanelW = panelW;
            cachedVals[0] = d0;
            cachedVals[1] = d1;
            cachedVals[2] = d2;
            cachedVals[3] = d3;

            float pad = MENU_PAD_X;
            float arrowGap = 18f;
            float boxW = (panelW - pad * 2f - arrowGap * 3f) * 0.25f;
            float labelMaxW = boxW - 8f;
            for (int i = 0; i < 4; i++) {
                String stepTitle = Localization.t(FLOW_TITLE_KEYS[i]);
                String fittedTitle = truncateToWidth(stepTitle, labelMaxW, smallMeasurer);
                stepTitles[i] = fittedTitle;
                stepTitleWidths[i] = smallMeasurer.measure(fittedTitle);

                String fittedVal = truncateToWidth(cachedVals[i], boxW, smallMeasurer);
                stepVals[i] = fittedVal;
                stepValWidths[i] = smallMeasurer.measure(fittedVal);
            }
        }

        void updateCustomizedBadge(TextWidthMeasurer smallMeasurer) {
            if (badgeValid) {
                return;
            }
            badgeValid = true;
            badgeText = Localization.t("custom.badge_customized");
            badgeTextWidth = smallMeasurer.measure(badgeText);
        }

        private boolean detailEffectsMatch(List<ItemEffect> effects) {
            int sz = effects == null ? 0 : effects.size();
            if (sz != detailEffectCount) {
                return false;
            }
            for (int i = 0; i < sz; i++) {
                ItemEffect fx = effects.get(i);
                if (fx.kind != detailEffectKinds[i]
                        || fx.targetCategory != detailEffectTargets[i]
                        || fx.powerRarity != detailEffectPowers[i]) {
                    return false;
                }
            }
            return true;
        }

        private void snapshotDetailEffects(List<ItemEffect> effects) {
            int sz = effects == null ? 0 : effects.size();
            if (sz > detailEffectKinds.length) {
                detailEffectKinds = new ItemEffect.Kind[sz];
                detailEffectTargets = new Enemy.Category[sz];
                detailEffectPowers = new int[sz];
            }
            detailEffectCount = sz;
            for (int i = 0; i < sz; i++) {
                ItemEffect fx = effects.get(i);
                detailEffectKinds[i] = fx.kind;
                detailEffectTargets[i] = fx.targetCategory;
                detailEffectPowers[i] = fx.powerRarity;
            }
        }

        /**
         * 魔改造ショップの詳細枠（1〜5行目）の表示文字列と prefix 幅をキャッシュ更新する（Issue #655）。
         * 色は描画側で決定し、effects は可変リスト参照ではなく不変3フィールドをスナップショット保持する。
         */
        void updateDetailBox(float panelW, boolean showLine5, Item item, TextWidthMeasurer smallMeasurer) {
            boolean customized = CustomShop.isCustomized(item);
            if (detailValid
                    && detailPanelW == panelW
                    && detailShowLine5 == showLine5
                    && detailKind == item.kind
                    && detailEnhanceLevel == item.enhanceLevel
                    && detailComboEffect == item.comboEffect
                    && detailComboBonusPercent == item.comboBonusPercent
                    && detailIsCustomized == customized
                    && detailEffectsMatch(item.effects)) {
                return;
            }
            detailValid = true;
            detailPanelW = panelW;
            detailShowLine5 = showLine5;
            detailKind = item.kind;
            detailEnhanceLevel = item.enhanceLevel;
            detailComboEffect = item.comboEffect;
            detailComboBonusPercent = item.comboBonusPercent;
            detailIsCustomized = customized;
            snapshotDetailEffects(item.effects);

            float bw = panelW - MENU_PAD_X * 2f;
            float maxW = bw - 24f;

            // 1行目: 詳細 <アイテム名> (+ [魔改造済] 幅)
            detailHeaderPrefix = Localization.t("custom.detail_header") + "  ";
            detailHeaderPrefixWidth = smallMeasurer.measure(detailHeaderPrefix);
            float nameMaxW = maxW - detailHeaderPrefixWidth - (customized ? 84f : 0f);
            detailName = truncateToWidth(item.kind.label(), nameMaxW, smallMeasurer);

            // 2行目: カテゴリ・性能・強化値
            String statsLine;
            if (item.kind.type == Item.Type.WEAPON) {
                statsLine = item.kind.category().label() + "  ATK +" + item.effectiveAttackBonus()
                        + "  " + Localization.t("custom.detail_enhance", Item.formatEnhanceSigned(item.enhanceLevel));
            } else if (item.kind.type == Item.Type.ARMOR) {
                statsLine = item.kind.category().label() + "  DEF +" + item.effectiveDefenseBonus()
                        + "  " + Localization.t("custom.detail_enhance", Item.formatEnhanceSigned(item.enhanceLevel));
            } else {
                statsLine = item.kind.category().label() + "  " + formatInventoryEffectLine(item);
            }
            detailStatsLine = truncateToWidth(statsLine, maxW, smallMeasurer);

            // 3行目: 付与効果
            String fxStr = item.effects.isEmpty()
                    ? Localization.t("custom.detail_none")
                    : CustomShop.formatEffectList(item.effects);
            String effectsLine = Localization.t("custom.detail_effects", fxStr);
            detailEffectsLine = truncateToWidth(effectsLine, maxW, smallMeasurer);

            // 4行目: 合成効果（あれば効果名＋発動率＋説明）
            if (item.comboEffect != null) {
                String comboInfo = Localization.t("custom.detail_combo",
                        item.comboEffect.labelWithRate(item.comboBonusPercent))
                        + "  " + item.comboEffect.description();
                detailComboLine = truncateToWidth(comboInfo, maxW, smallMeasurer);
            } else {
                String comboNone = Localization.t("custom.detail_combo", Localization.t("custom.detail_none"));
                detailComboLine = truncateToWidth(comboNone, maxW, smallMeasurer);
            }

            // 5行目: 説明・メタ情報（高さに余裕がある場合）
            if (showLine5) {
                String meta = (item.kind.type == Item.Type.WEAPON || item.kind.type == Item.Type.ARMOR)
                        ? formatInventoryEffectLine(item) + "  " + formatInventoryMetaLine(item)
                        : formatInventoryMetaLine(item);
                detailMetaLine = truncateToWidth(meta, maxW, smallMeasurer);
            } else {
                detailMetaLine = "";
            }
        }
    }

    private final CustomShopRenderCache customShopCache = new CustomShopRenderCache();

    /**
     * 預かりNPC（転売ヤー・鍛冶屋等）の預け入れ／受取メニューのキャッシュ（Issue #658）。
     * 色・選択ハイライト・装備マーカー表示有無・ボタン有効状態は描画側で決定する。
     */
    static final class NpcDepositRenderCache {
        private Localization.Language lang;
        private BitmapFont hudFont;
        private BitmapFont smallFont;

        // 預けメニュー：ヘッダ・フッター・説明文・feeLabel 幅
        private boolean depositHeaderValid;
        private DepositNpc.NpcKind depositHeaderKind;
        private float depositHeaderPanelW = Float.NaN;
        String depositTitle = "";
        String depositFooter = "";
        String depositDesc = "";
        String depositFeeLabel = "";
        float depositFeeLabelWidth;
        String depositEmptyBag = "";

        // 預けメニュー：所持金不足メッセージ（固定文言のため言語＋smallFontのみ）
        private boolean depositNoGoldValid;
        String depositNoGoldText = "";
        float depositNoGoldWidth;

        // 預けメニュー：装備タグ幅（言語＋hudFontのみ）
        private boolean depositPrefixValid;
        String depositEquippedTag = "";
        float depositPrefixW;

        // 預けメニュー：費用・セール表示
        private boolean depositFeeValid;
        private int depositFee = Integer.MIN_VALUE;
        private int depositRawFee = Integer.MIN_VALUE;
        private boolean depositIsSale;
        String depositFeeStr = "";
        float depositFeeWidth;
        String depositSaleInline = "";
        String depositRegPriceStr = "";
        float depositRegPriceWidth;

        // 預けメニュー：可視行テキスト
        private boolean depositRowsValid;
        private DepositNpc.NpcKind depositRowsKind;
        private float depositRowsPanelW = Float.NaN;
        private float depositRowsPrefixW = Float.NaN;
        private int depositRowCount;
        private Item.Kind[] depositRowKinds = new Item.Kind[RESELLER_DEPOSIT_VISIBLE_ROWS];
        private int[] depositRowEnhances = new int[RESELLER_DEPOSIT_VISIBLE_ROWS];
        private int[] depositRowCounts = new int[RESELLER_DEPOSIT_VISIBLE_ROWS];
        private boolean[] depositRowCustomized = new boolean[RESELLER_DEPOSIT_VISIBLE_ROWS];
        private DepositNpc.ActionStatus[] depositRowEligs = new DepositNpc.ActionStatus[RESELLER_DEPOSIT_VISIBLE_ROWS];
        String[] depositRowTexts = new String[RESELLER_DEPOSIT_VISIBLE_ROWS];

        // 受取メニュー：タイトル・フッター・履歴ラベル
        private boolean claimHeaderValid;
        private DepositNpc.NpcKind claimHeaderKind;
        private float claimHeaderPanelW = Float.NaN;
        String claimTitle = "";
        String claimFooter = "";
        String claimHistoryLabel = "";

        // 受取メニュー：預け品・履歴・結果・ボタンラベル
        private boolean claimOrderValid;
        private float claimOrderPanelW = Float.NaN;
        private float claimOrderButtonW = Float.NaN;
        private int claimDepositFloor = Integer.MIN_VALUE;
        private Item.Kind claimDepKind;
        private int claimDepEnhance;
        private int claimDepCount;
        private Item.Kind claimResKind;
        private int claimResEnhance;
        private int claimResCount;
        int claimHistoryCount;
        private Item.Kind[] claimHistoryKinds = new Item.Kind[4];
        String claimDepositedLine = "";
        String[] claimHistoryLines = new String[4];
        String claimResultLine = "";
        String claimActionLabel = "";

        // 受取メニュー：満杯警告枠
        private boolean claimHoldValid;
        private float claimHoldPanelW = Float.NaN;
        private boolean claimHoldMaxCarry;
        String claimHoldMsg = "";
        String claimMakeRoomHint = "";

        void updateAssets(Localization.Language lang, BitmapFont hudFont, BitmapFont smallFont) {
            boolean langChanged = this.lang != lang;
            boolean hudChanged = this.hudFont != hudFont;
            boolean smallChanged = this.smallFont != smallFont;
            if (!langChanged && !hudChanged && !smallChanged) {
                return;
            }
            this.lang = lang;
            this.hudFont = hudFont;
            this.smallFont = smallFont;
            if (langChanged || smallChanged) {
                depositHeaderValid = false;
                depositNoGoldValid = false;
                depositFeeValid = false;
                claimHeaderValid = false;
                claimHoldValid = false;
            }
            if (langChanged || hudChanged) {
                depositPrefixValid = false;
                depositRowsValid = false;
                depositFeeValid = false;
                claimHeaderValid = false;
                claimOrderValid = false;
            }
        }

        void updateDepositHeader(DepositNpc.NpcKind kind, float panelW, TextWidthMeasurer smallMeasurer) {
            if (depositHeaderValid && depositHeaderKind == kind && depositHeaderPanelW == panelW) {
                return;
            }
            depositHeaderValid = true;
            depositHeaderKind = kind;
            depositHeaderPanelW = panelW;
            float maxContentW = panelW - MENU_PAD_X * 2f;
            depositTitle = kind.label();
            depositFooter = truncateToWidth(Localization.t("npc.footer_deposit"), maxContentW, smallMeasurer);
            depositDesc = truncateToWidth(kind.description(), maxContentW, smallMeasurer);
            depositFeeLabel = Localization.t("custom.confirm_fee");
            depositFeeLabelWidth = smallMeasurer.measure(depositFeeLabel);
            depositEmptyBag = Localization.t("npc.empty_bag");
        }

        void updateDepositNoGold(TextWidthMeasurer smallMeasurer) {
            if (depositNoGoldValid) {
                return;
            }
            depositNoGoldValid = true;
            depositNoGoldText = Localization.t("npc.no_gold");
            depositNoGoldWidth = smallMeasurer.measure(depositNoGoldText);
        }

        void updateDepositPrefix(TextWidthMeasurer hudMeasurer) {
            if (depositPrefixValid) {
                return;
            }
            depositPrefixValid = true;
            depositEquippedTag = Localization.t("npc.tag_equipped");
            depositPrefixW = hudMeasurer.measure(depositEquippedTag + " ");
        }

        void updateDepositFee(int fee, int rawFee, boolean isSale,
                              TextWidthMeasurer hudMeasurer, TextWidthMeasurer smallMeasurer) {
            if (depositFeeValid && depositFee == fee && depositRawFee == rawFee && depositIsSale == isSale) {
                return;
            }
            depositFeeValid = true;
            depositFee = fee;
            depositRawFee = rawFee;
            depositIsSale = isSale;
            depositFeeStr = Localization.formatCurrency(fee);
            if (isSale) {
                depositFeeWidth = hudMeasurer.measure(depositFeeStr);
                depositSaleInline = Localization.t("custom.sale_inline");
                depositRegPriceStr = Localization.formatCurrency(rawFee);
                depositRegPriceWidth = smallMeasurer.measure(depositRegPriceStr);
            } else {
                depositFeeWidth = 0f;
                depositSaleInline = "";
                depositRegPriceStr = "";
                depositRegPriceWidth = 0f;
            }
        }

        void updateDepositRows(DepositNpc.NpcKind kind, float panelW, List<Item> items,
                               int start, int end, TextWidthMeasurer hudMeasurer) {
            int count = Math.max(0, end - start);
            if (count > depositRowTexts.length) {
                depositRowKinds = new Item.Kind[count];
                depositRowEnhances = new int[count];
                depositRowCounts = new int[count];
                depositRowCustomized = new boolean[count];
                depositRowEligs = new DepositNpc.ActionStatus[count];
                depositRowTexts = new String[count];
            }
            boolean match = depositRowsValid
                    && depositRowsKind == kind
                    && depositRowsPanelW == panelW
                    && depositRowsPrefixW == depositPrefixW
                    && depositRowCount == count;
            if (match) {
                for (int r = 0; r < count; r++) {
                    Item it = items.get(start + r);
                    boolean customized = CustomShop.isCustomized(it);
                    DepositNpc.ActionStatus elig = kind == DepositNpc.NpcKind.BLACKSMITH
                            ? DepositNpc.checkBlacksmithEligibility(it)
                            : DepositNpc.ActionStatus.OK;
                    if (depositRowKinds[r] != it.kind
                            || depositRowEnhances[r] != it.enhanceLevel
                            || depositRowCounts[r] != it.count
                            || depositRowCustomized[r] != customized
                            || depositRowEligs[r] != elig) {
                        match = false;
                        break;
                    }
                }
            }
            if (match) {
                return;
            }
            depositRowsValid = true;
            depositRowsKind = kind;
            depositRowsPanelW = panelW;
            depositRowsPrefixW = depositPrefixW;
            depositRowCount = count;
            for (int r = 0; r < count; r++) {
                Item it = items.get(start + r);
                boolean customized = CustomShop.isCustomized(it);
                DepositNpc.ActionStatus elig = kind == DepositNpc.NpcKind.BLACKSMITH
                        ? DepositNpc.checkBlacksmithEligibility(it)
                        : DepositNpc.ActionStatus.OK;
                depositRowKinds[r] = it.kind;
                depositRowEnhances[r] = it.enhanceLevel;
                depositRowCounts[r] = it.count;
                depositRowCustomized[r] = customized;
                depositRowEligs[r] = elig;
                String statusTag = "";
                if (elig == DepositNpc.ActionStatus.MAX_ENHANCED) {
                    statusTag = Localization.t("npc.tag_max");
                } else if (elig == DepositNpc.ActionStatus.NOT_ENHANCEABLE) {
                    statusTag = Localization.t("npc.tag_invalid");
                }
                float maxBodyW = npcMenuBodyMaxWidth(panelW, depositPrefixW) - (customized ? 86f : 0f);
                depositRowTexts[r] = formatNpcItemRowText(it, statusTag, maxBodyW, hudMeasurer);
            }
        }

        void updateClaimHeader(DepositNpc.NpcKind kind, float panelW, TextWidthMeasurer smallMeasurer) {
            if (claimHeaderValid && claimHeaderKind == kind && claimHeaderPanelW == panelW) {
                return;
            }
            claimHeaderValid = true;
            claimHeaderKind = kind;
            claimHeaderPanelW = panelW;
            float maxContentW = panelW - MENU_PAD_X * 2f;
            claimTitle = Localization.t("npc.claim_title", kind.label());
            claimFooter = truncateToWidth(Localization.t("npc.footer_claim"), maxContentW, smallMeasurer);
            claimHistoryLabel = Localization.t("npc.claim_history_label");
        }

        void updateClaimOrder(DepositNpc.DepositOrder order, float panelW, float buttonW,
                              TextWidthMeasurer hudMeasurer) {
            int histSize = order.tradeHistory.size();
            if (histSize > claimHistoryLines.length) {
                claimHistoryKinds = new Item.Kind[histSize];
                claimHistoryLines = new String[histSize];
            }
            Item dep = order.depositedItem;
            Item res = order.resultItem;
            boolean match = claimOrderValid
                    && claimOrderPanelW == panelW
                    && claimOrderButtonW == buttonW
                    && claimDepositFloor == order.depositFloor
                    && claimDepKind == (dep != null ? dep.kind : null)
                    && claimDepEnhance == (dep != null ? dep.enhanceLevel : 0)
                    && claimDepCount == (dep != null ? dep.count : 0)
                    && claimResKind == (res != null ? res.kind : null)
                    && claimResEnhance == (res != null ? res.enhanceLevel : 0)
                    && claimResCount == (res != null ? res.count : 0)
                    && claimHistoryCount == histSize;
            if (match) {
                for (int i = 0; i < histSize; i++) {
                    if (claimHistoryKinds[i] != order.tradeHistory.get(i)) {
                        match = false;
                        break;
                    }
                }
            }
            if (match) {
                return;
            }
            claimOrderValid = true;
            claimOrderPanelW = panelW;
            claimOrderButtonW = buttonW;
            claimDepositFloor = order.depositFloor;
            claimDepKind = dep != null ? dep.kind : null;
            claimDepEnhance = dep != null ? dep.enhanceLevel : 0;
            claimDepCount = dep != null ? dep.count : 0;
            claimResKind = res != null ? res.kind : null;
            claimResEnhance = res != null ? res.enhanceLevel : 0;
            claimResCount = res != null ? res.count : 0;
            claimHistoryCount = histSize;

            float maxContentW = panelW - MENU_PAD_X * 2f;
            float x0 = 0f;
            String depositedLine = Localization.t("npc.claim_deposited",
                    order.depositFloor, DepositNpc.formatItemName(dep));
            claimDepositedLine = truncateToWidth(depositedLine, maxContentW, hudMeasurer);

            for (int i = 0; i < histSize; i++) {
                Item.Kind hk = order.tradeHistory.get(i);
                claimHistoryKinds[i] = hk;
                float sx = resellerHistoryStepX(x0, panelW, i);
                float stepMaxW = (x0 + panelW - MENU_PAD_X) - sx;
                String stepText = (i == 0 ? "" : "→ ") + hk.label();
                claimHistoryLines[i] = truncateToWidth(stepText, stepMaxW, hudMeasurer);
            }

            String resultLine = Localization.t("npc.claim_result",
                    DepositNpc.formatItemName(res));
            claimResultLine = truncateToWidth(resultLine, maxContentW, hudMeasurer);

            String actionLabel = Localization.t("npc.claim_action",
                    DepositNpc.formatItemName(res));
            claimActionLabel = truncateToWidth(actionLabel, buttonW - 24f, hudMeasurer);
        }

        void updateClaimHold(ShopMenu.PurchaseStatus effectiveFit, float panelW,
                             TextWidthMeasurer smallMeasurer) {
            boolean isMaxCarry = effectiveFit == ShopMenu.PurchaseStatus.MAX_CARRY;
            if (claimHoldValid && claimHoldPanelW == panelW && claimHoldMaxCarry == isMaxCarry) {
                return;
            }
            claimHoldValid = true;
            claimHoldPanelW = panelW;
            claimHoldMaxCarry = isMaxCarry;
            float maxWarnW = panelW - MENU_PAD_X * 2f - 24f;
            String holdMsg = isMaxCarry
                    ? Localization.t("npc.claim_max_carry_hold")
                    : Localization.t("npc.claim_inv_full_hold");
            claimHoldMsg = truncateToWidth(holdMsg, maxWarnW, smallMeasurer);
            claimMakeRoomHint = truncateToWidth(Localization.t("npc.claim_make_room_hint"), maxWarnW, smallMeasurer);
        }
    }

    private final NpcDepositRenderCache npcDepositCache = new NpcDepositRenderCache();

    /** 持ち物一覧：トルネコ式のオーバーレイ表示（装備中＋持ち物の統合ビュー、行頭[E]統一、右上にHP表示。Issue #182 / #482 / #483）。 */
    void drawInventory(List<Item> inventory, int bagCount, int selectedItem,
                       Item equippedWeapon, Item equippedArmor,
                       int playerHp, int playerMaxHp, boolean damageFlashing) {
        float[] ig = inventoryGeometry(inventory.size());
        float x0 = ig[0];
        float y0 = ig[1];
        float panelW = ig[2];
        float panelH = ig[3];
        float lineH = ig[4];
        int columns = (int) ig[5];
        int itemRows = (int) ig[6];
        float colW = ig[7];

        BitmapFont hudFont = Fonts.hudFont;
        final BitmapFont smallFont = Fonts.hudSmallFont;
        float topDividerY = y0 - INVENTORY_TOP_DIVIDER_OFFSET;
        float descDividerY = inventoryRowBaseline(y0, lineH, itemRows) + 8f;
        int clampedSel = inventory.isEmpty() ? -1 : Math.max(0, Math.min(selectedItem, inventory.size() - 1));

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        UiTheme.drawDivider(shapes, x0, panelW, topDividerY);
        UiTheme.drawDivider(shapes, x0, panelW, descDividerY);
        if (clampedSel >= 0) {
            int selCol = columns == 2 && clampedSel >= itemRows ? 1 : 0;
            int selRow = selCol == 1 ? clampedSel - itemRows : clampedSel;
            float selBaseline = inventoryRowBaseline(y0, lineH, selRow);
            float colStartX = x0 + 12f + selCol * colW;
            float capH = hudFont.getCapHeight();
            UiTheme.drawSelectionRow(shapes, colStartX,
                    selectionRowBottomY(selBaseline, capH, lineH), colW - 8f, lineH);
            drawSelectionCursor(x0 + MENU_PAD_X + selCol * colW,
                    selectionRowCenterY(selBaseline, capH),
                    MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        final BitmapFont listFont = hudFont;
        TextWidthMeasurer listMeasurer = fontWidthMeasurer(listFont);
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        inventoryCache.updateLanguageAssets(Localization.getLanguage(), listFont, smallFont, listMeasurer, smallMeasurer);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // 情報階層（ヘッダ）：タイトル＋現在HP（リスト表示中でも被ダメ・HP変動に気づけるよう右上に併記、Issue #482）＋現在装備
        hudFont.setColor(UiTheme.SELECT_TEXT);
        hudFont.draw(batch, inventoryCache.titleText(bagCount),
                x0 + MENU_PAD_X, y0 - 24f);
        if (playerMaxHp > 0) {
            inventoryCache.updateHp(playerHp, playerMaxHp, smallMeasurer);
            float hpW = inventoryCache.hpW;
            boolean lowHp = damageFlashing || playerHp * 4 <= playerMaxHp;
            smallFont.setColor(lowHp ? UiTheme.DANGER_TEXT : UiTheme.TEXT_HEADER_INFO);
            smallFont.draw(batch, inventoryCache.hpText, x0 + panelW - MENU_PAD_X - hpW, y0 - 26f);
            // 持ち物ヘッダは短い誘導のみに留める（強さの内訳本体はサブ枠側、Issue #511）
            float badgeX = x0 + panelW - MENU_PAD_X - hpW - 22f - inventoryCache.statusBadgeW;
            smallFont.setColor(UiTheme.TEXT_META);
            smallFont.draw(batch, inventoryCache.statusBadgeText, badgeX, y0 - 26f);
        }

        // 選択肢階層（アイテム一覧）：固定X座標で名前・強化・個数・装備マークのみ表示
        float maxColTextW = colW - MENU_CURSOR_GUTTER - 24f;
        String equippedTag = inventoryCache.equippedTag;
        float prefixW = inventoryCache.equippedPrefixW;
        float maxBodyW = Math.max(40f, maxColTextW - prefixW);
        inventoryCache.updateRowBodies(inventory, maxBodyW, listMeasurer);
        for (int i = 0; i < inventory.size(); i++) {
            int col = columns == 2 && i >= itemRows ? 1 : 0;
            int row = col == 1 ? i - itemRows : i;
            float rowY = inventoryRowBaseline(y0, lineH, row);
            float textX = x0 + MENU_TEXT_X_OFFSET + col * colW;
            Item it = inventory.get(i);
            boolean equipped = (it == equippedWeapon || it == equippedArmor);
            String bodyText = i < inventoryCache.rowBodies.length
                    ? inventoryCache.rowBodies[i]
                    : truncateToWidth(formatInventoryItemBody(it), maxBodyW, listMeasurer);
            boolean sel = (i == clampedSel);
            // 持ち物一覧には選択不可行が存在しないため selectable=true 固定（Issue #501 / #506）
            if (equipped) {
                hudFont.setColor(UiTheme.equippedMarkerColor(true));
                hudFont.draw(batch, equippedTag, textX, rowY);
            }
            hudFont.setColor(UiTheme.itemRowBodyColor(sel, it.enhanceLevel < 0, true));
            hudFont.draw(batch, bodyText, textX + prefixW, rowY);
        }
        if (inventory.isEmpty()) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            hudFont.draw(batch, Localization.t("inv.empty"),
                    x0 + MENU_TEXT_X_OFFSET, inventoryRowBaseline(y0, lineH, 0));
        }

        // 情報階層（下部説明エリア）：選択中アイテムの基本情報＋効果サブセクション＋フッター操作ヒント（Issue #501 / #507 / #523 / #635）
        float descMaxW = panelW - MENU_PAD_X * 2f;
        if (clampedSel >= 0) {
            Item selIt = inventory.get(clampedSel);
            inventoryCache.updateSelectedDetail(selIt, descMaxW, smallMeasurer);
            smallFont.setColor(selIt.enhanceLevel < 0 ? UiTheme.DANGER_TEXT : UiTheme.TEXT_SECONDARY);
            smallFont.draw(batch, inventoryCache.detailBaseLine, x0 + MENU_PAD_X, descDividerY - 10f);
            if (selIt.kind.type == Item.Type.WEAPON || selIt.kind.type == Item.Type.ARMOR) {
                smallFont.setColor(UiTheme.TEXT_HEADER_INFO);
                smallFont.draw(batch, Localization.t("inv.effects_header"),
                        x0 + MENU_PAD_X, descDividerY - 32f);
                float effX = x0 + MENU_PAD_X + 16f;
                if (inventoryCache.detailEffectLineCount == 0) {
                    smallFont.setColor(UiTheme.TEXT_MUTED);
                    smallFont.draw(batch, Localization.t("inv.effects_none"),
                            effX, descDividerY - 53f);
                } else {
                    smallFont.setColor(UiTheme.TEXT_SECONDARY);
                    for (int i = 0; i < inventoryCache.detailEffectLineCount; i++) {
                        smallFont.draw(batch, inventoryCache.detailEffectLines[i],
                                effX, descDividerY - 53f - i * 21f);
                    }
                }
            }
        }
        smallFont.setColor(UiTheme.TEXT_META);
        smallFont.draw(batch,
                inventoryCache.sortHintText(descMaxW, smallMeasurer),
                x0 + MENU_PAD_X, y0 - panelH + 22f);
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** 強さ内訳サブ枠（Issue #511）の条件付き効果（計算外）リストを返す。GWT互換。 */
    static String formatAttackDpLine(GameRules.StatusBreakdown bd) {
        String startVal = bd.attackUpPercent > 0
                ? GameRules.formatDecimalOne(bd.attackAfterEffect)
                : String.valueOf(bd.attackSubtotal);
        return bd.dopamineBoostPercent > 0
                ? Localization.t("status.subtotal_dp_atk", startVal, bd.dopamineBoostPercent,
                        GameRules.formatDecimalOne(bd.attackAfterDopamine))
                : Localization.t("status.subtotal_only", startVal,
                        GameRules.formatDecimalOne(bd.attackAfterDopamine));
    }

    static List<String> formatStatusBreakdownConditionalLines(Item equippedWeapon, Item equippedArmor) {
        List<String> lines = new ArrayList<String>();
        if (equippedWeapon != null) {
            for (int i = 0; i < equippedWeapon.effects.size(); i++) {
                ItemEffect fx = equippedWeapon.effects.get(i);
                if (fx.kind == ItemEffect.Kind.SLAYER || fx.kind == ItemEffect.Kind.CRIT) {
                    lines.add(fx.label());
                }
            }
            if (equippedWeapon.kind.specialWeapon) {
                lines.add(Localization.t("inv.special",
                        (int) Math.round(equippedWeapon.kind.procChance() * 100),
                        equippedWeapon.kind.procFixedDamage()).trim());
            }
            if (equippedWeapon.comboEffect != null) {
                lines.add(equippedWeapon.comboEffect.labelWithRate(equippedWeapon.comboBonusPercent));
            }
        }
        if (equippedArmor != null && equippedArmor.comboEffect != null) {
            lines.add(equippedArmor.comboEffect.labelWithRate(equippedArmor.comboBonusPercent));
        }
        if (lines.isEmpty()) {
            lines.add(Localization.t("status.conditional_none"));
        }
        return lines;
    }

    /** 持ち物ヘッダ右上の「強さ内訳」誘導バッジのヒット領域（{x, y, w, h}）を返す（Issue #511）。 */
    float[] inventoryStatusButtonBounds(int inventorySize, int playerHp, int playerMaxHp) {
        float[] ig = inventoryGeometry(inventorySize);
        float x0 = ig[0];
        float y0 = ig[1];
        float panelW = ig[2];
        BitmapFont smallFont = Fonts.hudSmallFont;
        float hpW = 0f;
        if (playerMaxHp > 0) {
            layout.setText(smallFont, "HP " + playerHp + "/" + playerMaxHp);
            hpW = layout.width;
        }
        layout.setText(smallFont, Localization.t("inv.status_badge"));
        float badgeW = layout.width + 12f;
        float badgeX = x0 + panelW - MENU_PAD_X - hpW - 22f - layout.width - 6f;
        float badgeY = y0 - 44f;
        return new float[]{badgeX, badgeY, badgeW, 28f};
    }

    /** Xメニュー内「強さの内訳」サブ枠を縦内訳で描画する（Issue #511・B案 / #644 キャッシュ化）。 */
    void drawInventoryStatusBreakdown(GameRules.StatusBreakdown bd,
                                      Item equippedWeapon, Item equippedArmor,
                                      int playerHp, int playerMaxHp, float dopamine) {
        float panelW = 640f;
        float textMaxW = panelW - MENU_PAD_X * 2f - 16f;
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        TextWidthMeasurer measurer = fontWidthMeasurer(smallFont);
        statusBreakdownCache.updateAssets(Localization.getLanguage(), hudFont, smallFont);
        statusBreakdownCache.updateConditionalLines(equippedWeapon, equippedArmor, textMaxW, measurer);

        int atkLines = 2 + (bd.attackUpPercent > 0 ? 1 : 0) + (bd.doubleAttack ? 1 : 0) + (bd.debugAttackOverridden ? 1 : 0);
        int defLines = 2 + (bd.debugDefenseOverridden ? 1 : 0);
        float rowH = 28f;
        float sectionHeaderH = 30f;
        float panelH = 66f
                + sectionHeaderH + atkLines * rowH + 20f
                + sectionHeaderH + defLines * rowH + 20f
                + sectionHeaderH + statusBreakdownCache.condLineCount * rowH + 26f
                + 42f;
        float cx = camera.position.x;
        float cy = camera.position.y;
        float x0 = cx - panelW / 2f;
        float topLimit = cy + MallScreen.VIEW_H / 2f - 58f;
        float y0 = Math.min(cy + panelH / 2f - 14f, topLimit);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        float div1 = y0 - 54f;
        UiTheme.drawDivider(shapes, x0, panelW, div1);
        float div2 = div1 - 14f - sectionHeaderH - atkLines * rowH - 6f;
        UiTheme.drawDivider(shapes, x0, panelW, div2);
        float div3 = div2 - 14f - sectionHeaderH - defLines * rowH - 6f;
        UiTheme.drawDivider(shapes, x0, panelW, div3);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        float leftX = x0 + MENU_PAD_X;
        float subX = leftX + 16f;
        statusBreakdownCache.updateMeta(playerHp, playerMaxHp, dopamine, measurer);
        statusBreakdownCache.updateStats(bd, equippedWeapon, equippedArmor, textMaxW, measurer);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // ヘッダ
        hudFont.setColor(UiTheme.SELECT_TEXT);
        hudFont.draw(batch, statusBreakdownCache.titleText, leftX, y0 - 22f);
        smallFont.setColor(UiTheme.TEXT_HEADER_INFO);
        smallFont.draw(batch, statusBreakdownCache.metaText,
                x0 + panelW - MENU_PAD_X - statusBreakdownCache.metaWidth, y0 - 24f);

        // 攻撃セクション
        float curY = div1 - 16f;
        hudFont.setColor(UiTheme.SELECT_TEXT);
        hudFont.draw(batch, statusBreakdownCache.atkHeaderText, leftX, curY);
        curY -= sectionHeaderH;
        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, statusBreakdownCache.atkBaseLine, subX, curY);
        curY -= rowH;
        if (bd.attackUpPercent > 0) {
            smallFont.setColor(UiTheme.TEXT_HEADER_INFO);
            smallFont.draw(batch, statusBreakdownCache.atkUpLine, subX, curY);
            curY -= rowH;
            smallFont.setColor(UiTheme.TEXT_SECONDARY);
        }
        smallFont.draw(batch, statusBreakdownCache.atkDpLine, subX, curY);
        curY -= rowH;
        if (bd.doubleAttack) {
            smallFont.setColor(UiTheme.TEXT_HEADER_INFO);
            smallFont.draw(batch, statusBreakdownCache.doubleAttackLine, subX, curY);
            curY -= rowH;
        }
        if (bd.debugAttackOverridden) {
            smallFont.setColor(UiTheme.DANGER_TEXT);
            smallFont.draw(batch, statusBreakdownCache.debugOverrideText, subX, curY);
        }

        // 防御セクション
        curY = div2 - 16f;
        hudFont.setColor(UiTheme.SELECT_TEXT);
        hudFont.draw(batch, statusBreakdownCache.defHeaderText, leftX, curY);
        curY -= sectionHeaderH;
        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, statusBreakdownCache.defBaseLine, subX, curY);
        curY -= rowH;
        smallFont.draw(batch, statusBreakdownCache.defDpLine, subX, curY);
        curY -= rowH;
        if (bd.debugDefenseOverridden) {
            smallFont.setColor(UiTheme.DANGER_TEXT);
            smallFont.draw(batch, statusBreakdownCache.debugOverrideText, subX, curY);
        }

        // 条件付き効果セクション（計算外）
        curY = div3 - 16f;
        hudFont.setColor(UiTheme.TEXT_HEADER_INFO);
        hudFont.draw(batch, statusBreakdownCache.condTitleText, leftX, curY);
        curY -= sectionHeaderH;
        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        for (int i = 0; i < statusBreakdownCache.condLineCount; i++) {
            smallFont.draw(batch, statusBreakdownCache.condLines[i], subX, curY);
            curY -= rowH;
        }
        smallFont.setColor(UiTheme.TEXT_META);
        smallFont.draw(batch, statusBreakdownCache.condHintText(textMaxW, measurer), subX, curY + 2f);

        // フッター
        smallFont.setColor(UiTheme.TEXT_META);
        smallFont.draw(batch, statusBreakdownCache.closeHintText,
                leftX, y0 - panelH + 22f);
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /**
     * ショップPhase1（自販機・食券機）のメニュー描画（Issue #149）。
     * 既存の持ち物一覧パネルと同じ様式（暗背景・黄ハイライト・Fonts.hudFont）を流用する。
     */
    void drawShopMenu(ShopMenu.Kind kind, List<ShopMenu.Entry> entries,
                      int selectedIndex, FloorEvent floorEvent,
                      int playerGold, int inventorySize) {
        float[] g = shopMenuGeometry(entries.size());
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];

        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, y0 - 82f);
        if (!entries.isEmpty()) {
            int sel = Math.max(0, Math.min(selectedIndex, entries.size() - 1));
            float selBaseline = shopMenuRowBaseline(y0, lineH, sel);
            float capH = hudFont.getCapHeight();
            UiTheme.drawSelectionRow(shapes, x0 + 12f,
                    selectionRowBottomY(selBaseline, capH, lineH), panelW - 24f, lineH);
            drawSelectionCursor(x0 + MENU_PAD_X, selectionRowCenterY(selBaseline, capH),
                    MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        shopMenuCache.updateAssets(Localization.getLanguage(), hudFont);
        shopMenuCache.updateHeader(playerGold, inventorySize);
        shopMenuCache.updateContent(kind, floorEvent, entries, fontWidthMeasurer(hudFont));

        hudFont.setColor(UiTheme.SELECT_TEXT);
        hudFont.draw(batch, shopMenuCache.titleText, x0 + MENU_PAD_X, y0 - 24f);
        smallFont.setColor(UiTheme.GOLD_TEXT);
        smallFont.draw(batch, shopMenuCache.headerText, x0 + MENU_PAD_X, y0 - 56f);

        float textX = x0 + MENU_TEXT_X_OFFSET;
        for (int i = 0; i < shopMenuCache.rowCount; i++) {
            float rowY = shopMenuRowBaseline(y0, lineH, i);
            int price = shopMenuCache.rowPrices[i];
            boolean canAfford = playerGold >= price;
            hudFont.setColor(canAfford
                    ? UiTheme.rowTextColor(i == selectedIndex, false, false, false)
                    : UiTheme.TEXT_DISABLED);
            hudFont.draw(batch, shopMenuCache.rowTexts[i], textX, rowY);

            hudFont.setColor(canAfford ? UiTheme.GOLD_TEXT : UiTheme.DANGER_TEXT);
            hudFont.draw(batch, shopMenuCache.rowPriceTexts[i],
                    x0 + panelW - MENU_PAD_X - shopMenuCache.rowPriceWidths[i], rowY);
        }
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    static final int NPC_DEPOSIT_MAX_ROWS = 8;
    /** 預かりNPC・カスタム屋のアイテムリスト下部説明エリア高さ（2行＋区切り線、Issue #486）。 */
    static final float NPC_MENU_DESC_FOOTER_H = 82f;
    /** カスタム屋ステップ0のヘッダ右上「修理」ボタン寸法（Issue #231：ヘッダ・所持金・行タップと誤爆しない独立領域）。 */
    static final float CUSTOM_REPAIR_BTN_W = 250f;
    static final float CUSTOM_REPAIR_BTN_H = 42f;
    static final float CUSTOM_REPAIR_BTN_TOP_OFFSET = 10f;

    /** カスタム屋「修理」ボタンの左端X座標を返す（Issue #231）。 */
    static float customShopRepairButtonX(float panelX, float panelW) {
        return panelX + panelW - MENU_PAD_X - CUSTOM_REPAIR_BTN_W;
    }

    /** カスタム屋「修理」ボタンの下端Y座標を返す（ヘッダ右上 y0 - 52f 〜 y0 - 10f、Issue #231）。 */
    static float customShopRepairButtonY(float panelTopY) {
        return panelTopY - CUSTOM_REPAIR_BTN_TOP_OFFSET - CUSTOM_REPAIR_BTN_H;
    }

    /** 指定座標 (wx, wy) がカスタム屋「修理」ボタン枠内かどうかを判定する（Issue #231）。 */
    static boolean isCustomShopRepairButtonHit(float panelX, float panelTopY, float panelW,
                                               float wx, float wy) {
        float bx = customShopRepairButtonX(panelX, panelW);
        float by = customShopRepairButtonY(panelTopY);
        return wx >= bx && wx <= bx + CUSTOM_REPAIR_BTN_W
                && wy >= by && wy <= by + CUSTOM_REPAIR_BTN_H;
    }

    // ---- カスタム屋新UIレイアウト定数・ジオメトリ計算（Issue #492 第2PR） ----
    static final float CUSTOM_PANEL_W = 780f;
    static final float CUSTOM_PANEL_H = 516f;
    static final float CUSTOM_TITLE_DIVIDER_OFFSET = 50f;
    static final float CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM = 34f;
    static final int CUSTOM_LIST_VISIBLE_ROWS = 5;
    static final int CUSTOM_REPAIR_VISIBLE_ROWS = 4;
    static final float CUSTOM_LIST_ROW_H = 32f;
    static final float CUSTOM_ENTRY_ROW_H = 44f;
    static final float CUSTOM_COMBO_CARD_H = 86f;
    static final float CUSTOM_COMBO_CARD_GAP = 12f;
    static final float CUSTOM_EFFECT_ROW_H = 52f;
    static final float CUSTOM_BUTTON_H = 42f;
    static final float CUSTOM_BUTTON_BOTTOM_GAP = 46f;

    private static final Color CUSTOM_SUBPANEL_BG = new Color(0.06f, 0.08f, 0.14f, 0.92f);
    private static final Color CUSTOM_FLOW_ACTIVE_BG = new Color(0.55f, 0.42f, 0.08f, 0.78f);
    private static final Color CUSTOM_FLOW_INACTIVE_BG = new Color(0.08f, 0.10f, 0.16f, 0.86f);
    private static final Color CUSTOM_CTA_BG = new Color(0.96f, 0.80f, 0.24f, 1.00f);
    private static final Color CUSTOM_CTA_INACTIVE_BG = new Color(0.32f, 0.27f, 0.12f, 0.90f);
    private static final Color CUSTOM_CTA_DISABLED_BG = new Color(0.16f, 0.18f, 0.24f, 0.85f);
    private static final Color CUSTOM_CTA_INK = new Color(0.08f, 0.09f, 0.12f, 1.00f);
    private static final Color CUSTOM_SECONDARY_BG = new Color(0.13f, 0.16f, 0.24f, 0.92f);
    private static final Color CUSTOM_BADGE_BG = new Color(0.45f, 0.34f, 0.08f, 0.58f);
    private static final Color CUSTOM_RADIO_ACTIVE_BG = new Color(0.38f, 0.29f, 0.08f, 0.72f);
    private static final Color CUSTOM_RADIO_INACTIVE_BG = new Color(0.07f, 0.09f, 0.15f, 0.90f);

    private final float[] customPanelGeom = new float[4];
    private final float[] customBtnGeom = new float[4];
    private final java.util.List<ItemEffect> customConfirmEffectsScratch =
            new java.util.ArrayList<ItemEffect>(CustomShop.MAX_EFFECTS);

    /**
     * カスタム屋新UIパネルの矩形を計算する（OpenGL非依存の純粋計算、Issue #492）。
     * 画面左の立ち絵と下部白バーに重ならない右側領域へ配置する。
     * 戻り値: {左端x, 上端y, 幅, 高さ}。
     */
    static float[] computeCustomShopPanelGeometry(float camX, float camY, float[] out) {
        float viewLeft = camX - MallScreen.VIEW_W / 2f;
        float viewBottom = camY - MallScreen.VIEW_H / 2f;
        float x0 = viewLeft + MallScreen.VIEW_W - CUSTOM_PANEL_W - NPC_MENU_RIGHT_MARGIN;
        float availBottom = viewBottom + NPC_DIALOG_BAR_H + NPC_MENU_BOTTOM_GAP;
        float availTop = viewBottom + MallScreen.VIEW_H - NPC_MENU_TOP_MARGIN;
        float centerY = (availBottom + availTop) * 0.5f;
        float y0 = centerY + CUSTOM_PANEL_H * 0.5f;
        if (y0 > availTop) {
            y0 = availTop;
        }
        if (y0 - CUSTOM_PANEL_H < availBottom) {
            y0 = availBottom + CUSTOM_PANEL_H;
        }
        out[0] = x0;
        out[1] = y0;
        out[2] = CUSTOM_PANEL_W;
        out[3] = CUSTOM_PANEL_H;
        return out;
    }

    float[] customShopPanelGeometry() {
        return computeCustomShopPanelGeometry(camera.position.x, camera.position.y, customPanelGeom);
    }

    /** カスタム屋リストの表示開始インデックスを計算する。 */
    static int customShopWindowStart(int selectedIndex, int itemCount, int maxVisible) {
        if (itemCount <= maxVisible) {
            return 0;
        }
        int sel = Math.max(0, Math.min(selectedIndex, itemCount - 1));
        int half = maxVisible / 2;
        int start = sel - half;
        if (start < 0) {
            start = 0;
        }
        int maxStart = itemCount - maxVisible;
        if (start > maxStart) {
            start = maxStart;
        }
        return start;
    }

    /** 入口メニューの各項目行の下端Y座標。 */
    static float customEntryRowY(float y0, int index) {
        return y0 - 144f - index * (CUSTOM_ENTRY_ROW_H + 8f);
    }

    /** リスト行の下端Y座標（withFlowchart=true: 魔改造1/2、false: 修理画面）。 */
    static float customListRowY(float y0, boolean withFlowchart, int visIdx) {
        float firstBottom = withFlowchart ? (y0 - 190f) : (y0 - 118f);
        return firstBottom - visIdx * CUSTOM_LIST_ROW_H;
    }

    /** ステップ3の合成効果ラジオカードの下端Y座標。 */
    static float customComboCardY(float y0, int cardIdx) {
        float firstBottom = y0 - 248f;
        return firstBottom - cardIdx * (CUSTOM_COMBO_CARD_H + CUSTOM_COMBO_CARD_GAP);
    }

    /** ステップ4の付与効果チェックボックス行の下端Y座標。 */
    static float customEffectRowY(float y0, int idx) {
        float firstBottom = y0 - 210f;
        return firstBottom - idx * CUSTOM_EFFECT_ROW_H;
    }

    /** ステップ3・4・修理・確認画面下部の単独主ボタン矩形 {x, yBottom, w, h}。 */
    static float[] customSingleButtonBounds(float x0, float y0, float panelW, float panelH, float[] out) {
        out[0] = x0 + MENU_PAD_X;
        out[1] = y0 - panelH + CUSTOM_BUTTON_BOTTOM_GAP;
        out[2] = panelW - MENU_PAD_X * 2f;
        out[3] = CUSTOM_BUTTON_H;
        return out;
    }

    // ---- 転売ヤー新UIレイアウト定数・ジオメトリ計算（Issue #497） ----
    static final int RESELLER_DEPOSIT_VISIBLE_ROWS = 6;
    static final float RESELLER_LIST_ROW_H = CUSTOM_LIST_ROW_H;
    static final float RESELLER_HISTORY_STEP_X = 28f;
    static final float RESELLER_HISTORY_ROW_H = 34f;

    /** 転売ヤー預ける画面のアイテム行の下端Y座標（Issue #497）。 */
    static float resellerDepositRowY(float y0, int visIdx) {
        return y0 - 170f - visIdx * RESELLER_LIST_ROW_H;
    }

    /** 転売ヤー受取画面のわらしべ交換履歴の階段状インデントX座標（Issue #497）。 */
    static float resellerHistoryStepX(float x0, float panelW, int stepIndex) {
        float base = x0 + MENU_PAD_X + 16f + Math.max(0, stepIndex) * RESELLER_HISTORY_STEP_X;
        float maxX = x0 + panelW - MENU_PAD_X - 200f;
        return Math.min(base, maxX);
    }

    static boolean isPointInRect(float px, float py, float rx, float ry, float rw, float rh) {
        return px >= rx && px <= rx + rw && py >= ry && py <= ry + rh;
    }

    /** 預かりNPC預け入れメニューの表示開始インデックスを計算する。 */
    static int npcDepositWindowStart(int selectedIndex, int itemCount) {
        if (itemCount <= NPC_DEPOSIT_MAX_ROWS) {
            return 0;
        }
        int sel = Math.max(0, Math.min(selectedIndex, itemCount - 1));
        int half = NPC_DEPOSIT_MAX_ROWS / 2;
        int start = sel - half;
        if (start < 0) {
            start = 0;
        }
        int maxStart = itemCount - NPC_DEPOSIT_MAX_ROWS;
        if (start > maxStart) {
            start = maxStart;
        }
        return start;
    }

    // ── NPC会話バー＋メニュー同時表示のレイアウト定数（Issue #291、ストーリーD1/N3と同系統） ──
    static final float NPC_DIALOG_BAR_H = STORY_BAR_H;
    static final float NPC_DIALOG_BUST_X = STORY_BUST_X;
    static final float NPC_DIALOG_BUST_H = STORY_BUST_H;
    static final float NPC_DIALOG_BUST_MAX_W = STORY_BUST_MAX_W;
    static final float NPC_DIALOG_TEXT_X = STORY_TEXT_X;
    static final float NPC_DIALOG_TEXT_RIGHT_PAD = STORY_TEXT_RIGHT_PAD;
    static final float NPC_DIALOG_DIM_ALPHA = STORY_DIM_ALPHA;
    static final int NPC_DIALOG_BAR_RGB = STORY_BAR_RGB;
    static final int NPC_DIALOG_NAME_RGB = STORY_NAME_RGB;
    static final int NPC_DIALOG_BODY_RGB = STORY_BODY_RGB;
    private static final Color NPC_DIALOG_BODY_BASE_COLOR = new Color(
            ((NPC_DIALOG_BODY_RGB >> 16) & 0xFF) / 255f,
            ((NPC_DIALOG_BODY_RGB >> 8) & 0xFF) / 255f,
            (NPC_DIALOG_BODY_RGB & 0xFF) / 255f,
            1f);
    static final float NPC_DIALOG_NAME_BASELINE_FROM_BAR_TOP = STORY_NAME_BASELINE_FROM_BAR_TOP;
    static final float NPC_DIALOG_BODY_BASELINE_FROM_NAME = STORY_BODY_BASELINE_FROM_NAME;
    static final float NPC_MENU_PANEL_W = 780f;
    static final float NPC_MENU_LINE_H = 34f;
    static final float NPC_MENU_RIGHT_MARGIN = 36f;
    static final float NPC_MENU_BOTTOM_GAP = 20f;
    static final float NPC_MENU_TOP_MARGIN = 20f;

    /**
     * NPC同時表示メニューの矩形を計算する（OpenGL非依存の純粋計算、Issue #291）。
     * 画面左の立ち絵（NPC_DIALOG_BUST_X + NPC_DIALOG_BUST_MAX_W）と下部白バー（NPC_DIALOG_BAR_H）
     * に重ならない画面右側領域に配置する。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。
     */
    static float[] computeNpcMenuGeometry(float camX, float camY, int bodyRows, float[] out) {
        return computeNpcMenuGeometry(camX, camY, bodyRows, false, out);
    }

    /**
     * NPC同時表示メニューの矩形を計算する（OpenGL非依存の純粋計算、Issue #291 / #486）。
     * {@code withDescFooter} が {@code true} のときは下部に選択中アイテムの説明2行エリアを確保する。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。
     */
    static float[] computeNpcMenuGeometry(float camX, float camY, int bodyRows,
                                          boolean withDescFooter, float[] out) {
        float panelW = NPC_MENU_PANEL_W;
        float lineH = NPC_MENU_LINE_H;
        float footerH = withDescFooter ? NPC_MENU_DESC_FOOTER_H : 22f;
        float panelH = 130f + Math.max(1, bodyRows) * lineH + footerH;
        float viewLeft = camX - MallScreen.VIEW_W / 2f;
        float viewBottom = camY - MallScreen.VIEW_H / 2f;
        float x0 = viewLeft + MallScreen.VIEW_W - panelW - NPC_MENU_RIGHT_MARGIN;
        float availBottom = viewBottom + NPC_DIALOG_BAR_H + NPC_MENU_BOTTOM_GAP;
        float availTop = viewBottom + MallScreen.VIEW_H - NPC_MENU_TOP_MARGIN;
        float centerY = (availBottom + availTop) * 0.5f;
        float y0 = centerY + panelH * 0.5f;
        if (y0 > availTop) {
            y0 = availTop;
        }
        if (y0 - panelH < availBottom) {
            y0 = availBottom + panelH;
        }
        out[0] = x0;
        out[1] = y0;
        out[2] = panelW;
        out[3] = panelH;
        out[4] = lineH;
        return out;
    }

    /** 預かりNPC・カスタム屋のアイテムリスト下部説明エリアの区切り線Y座標を返す（Issue #486）。 */
    static float npcMenuDescDividerY(float y0, float lineH, int visibleCount) {
        return y0 - 130f - Math.max(1, visibleCount) * lineH - 4f;
    }

    /** 預かりNPCメニューの矩形（描画とタップ判定で共通。Issue #151 / #182 / #291）。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。 */
    float[] npcMenuGeometry(int bodyRows) {
        return computeNpcMenuGeometry(camera.position.x, camera.position.y, bodyRows, false, npcMenuGeom);
    }

    /** 預かりNPC・カスタム屋メニューの矩形（説明フッター有無を指定可能。Issue #486）。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。 */
    float[] npcMenuGeometry(int bodyRows, boolean withDescFooter) {
        return computeNpcMenuGeometry(camera.position.x, camera.position.y, bodyRows, withDescFooter, npcMenuGeom);
    }

    /**
     * NPC会話バー（D1純白バー＋左はみ出し透過スプラッシュ上半身＋N3濃グレー話者名＋本文）を描画する（Issue #291）。
     *
     * @param kind        NPC種別（カスタム屋・転売ヤー）
     * @param stage       現在の台詞段階
     * @param sprites     スプライト管理（透過スプラッシュ未配置・アルファなし時は既存NPCスプライトへフォールバック）
     * @param dimBackdrop メニュー同時表示時は true（背景を薄く暗転）、完了時の一言のみ表示時は false
     * @param alpha       全体不透明度（0..1）
     */
    void drawNpcDialogBar(DepositNpc.NpcKind kind, NpcDialog.Stage stage,
                          Sprites sprites, boolean dimBackdrop, float alpha) {
        drawNpcDialogBar(kind, stage, null, sprites, dimBackdrop, alpha);
    }

    /** 本文上書き付きのNPC会話バー描画（Issue #794）。 */
    void drawNpcDialogBar(DepositNpc.NpcKind kind, NpcDialog.Stage stage, String textOverride,
                          Sprites sprites, boolean dimBackdrop, float alpha) {
        if (kind == null || stage == null || alpha <= 0.001f) {
            return;
        }
        drawNpcDialogBarInternal(kind, NpcDialog.splashPathFor(kind), stage, textOverride, sprites, dimBackdrop, alpha);
    }

    /**
     * 案内所受付嬢の会話バー（D1純白バー＋左はみ出し透過スプラッシュ上半身＋N3濃グレー話者名＋本文）を描画する（Issue #717）。
     */
    void drawReceptionistDialogBar(NpcDialog.Stage stage,
                                   Sprites sprites, boolean dimBackdrop, float alpha) {
        drawReceptionistDialogBar(stage, null, sprites, dimBackdrop, alpha);
    }

    /** 本文上書き付きの案内所受付嬢会話バー描画（Issue #794）。 */
    void drawReceptionistDialogBar(NpcDialog.Stage stage, String textOverride,
                                   Sprites sprites, boolean dimBackdrop, float alpha) {
        if (stage == null || alpha <= 0.001f) {
            return;
        }
        drawNpcDialogBarInternal(null, NpcDialog.RECEPTIONIST_SPLASH_PATH, stage, textOverride, sprites, dimBackdrop, alpha);
    }

    private void drawNpcDialogBarInternal(DepositNpc.NpcKind kind, String splashPath,
                                          NpcDialog.Stage stage, String textOverride, Sprites sprites,
                                          boolean dimBackdrop, float alpha) {
        float clampedAlpha = Math.max(0f, Math.min(1f, alpha));
        float viewLeft = camera.position.x - MallScreen.VIEW_W / 2f;
        float viewBottom = camera.position.y - MallScreen.VIEW_H / 2f;
        float barY = viewBottom;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        if (dimBackdrop) {
            shapes.setColor(0.02f, 0.02f, 0.05f, NPC_DIALOG_DIM_ALPHA * clampedAlpha);
            shapes.rect(viewLeft, viewBottom, MallScreen.VIEW_W, MallScreen.VIEW_H);
        }
        // D1白バー：画面下部いっぱいの純白 #ffffff（枠なし）
        shapes.setColor(
                ((NPC_DIALOG_BAR_RGB >> 16) & 0xFF) / 255f,
                ((NPC_DIALOG_BAR_RGB >> 8) & 0xFF) / 255f,
                (NPC_DIALOG_BAR_RGB & 0xFF) / 255f,
                clampedAlpha);
        shapes.rect(viewLeft, barY, MallScreen.VIEW_W, NPC_DIALOG_BAR_H);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        if (sprites != null) {
            batch.setColor(1f, 1f, 1f, clampedAlpha);
            Texture splash = sprites.loadOptionalSplash(splashPath);
            if (splash != null) {
                drawStoryBust(splash, viewLeft + NPC_DIALOG_BUST_X, viewBottom);
            } else {
                TextureRegion portrait = kind != null
                        ? sprites.npcPortrait(kind)
                        : sprites.receptionistPortrait();
                drawCenteredRegion(portrait, viewLeft + NPC_DIALOG_BUST_X, viewBottom,
                        NPC_DIALOG_BUST_MAX_W, NPC_DIALOG_BUST_H * 0.8f);
            }
            batch.setColor(Color.WHITE);
        }

        float textX = viewLeft + NPC_DIALOG_TEXT_X;
        float textW = MallScreen.VIEW_W - NPC_DIALOG_TEXT_X - NPC_DIALOG_TEXT_RIGHT_PAD;
        float speakerY = barY + NPC_DIALOG_BAR_H - NPC_DIALOG_NAME_BASELINE_FROM_BAR_TOP;
        BitmapFont bodyFont = Fonts.hudFont;
        npcDialogBarCache.update(Localization.getLanguage(), bodyFont, kind, stage, textOverride, textW,
                (target, text, wrapW) -> target.setText(bodyFont, text,
                        NPC_DIALOG_BODY_BASE_COLOR, wrapW,
                        com.badlogic.gdx.utils.Align.left, true));
        // 名前：濃グレー #55565e（N3）
        bodyFont.setColor(
                ((NPC_DIALOG_NAME_RGB >> 16) & 0xFF) / 255f,
                ((NPC_DIALOG_NAME_RGB >> 8) & 0xFF) / 255f,
                (NPC_DIALOG_NAME_RGB & 0xFF) / 255f,
                clampedAlpha);
        bodyFont.draw(batch, npcDialogBarCache.speakerLabel, textX, speakerY);
        // 本文：#1c1c22（キャッシュ生成時は alpha=1f ベース色、描画前に alpha のみ更新）
        StoryRenderCache.applyAlpha(npcDialogBarCache.bodyLayout, clampedAlpha);
        bodyFont.draw(batch, npcDialogBarCache.bodyLayout, textX,
                speakerY - NPC_DIALOG_BODY_BASELINE_FROM_NAME);
        bodyFont.setColor(Color.WHITE);
        batch.setColor(Color.WHITE);
        batch.end();
    }

    /** 預かりNPC（転売ヤー）の預け入れメニュー描画（カスタム屋統一テイスト、Issue #151 / #182 / #486 / #497）。 */
    void drawNpcDepositMenu(DepositNpc.NpcKind kind, List<Item> inventory,
                            Item equippedWeapon, Item equippedArmor,
                            int selectedIndex, FloorEvent floorEvent,
                            int playerGold) {
        List<Item> items = DepositNpc.buildMenuItems(inventory, equippedWeapon, equippedArmor);
        float[] g = customShopPanelGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];

        int sel = items.isEmpty() ? 0 : Math.max(0, Math.min(selectedIndex, items.size() - 1));
        int start = customShopWindowStart(sel, items.size(), RESELLER_DEPOSIT_VISIBLE_ROWS);
        int end = Math.min(items.size(), start + RESELLER_DEPOSIT_VISIBLE_ROWS);
        Item highlighted = !items.isEmpty() ? items.get(sel) : null;

        int fee = kind.effectiveFee(highlighted, floorEvent);
        int rawFee = kind.effectiveFee(highlighted, FloorEvent.NONE);
        boolean isSale = floorEvent == FloorEvent.SALE && rawFee > fee;
        boolean canAfford = playerGold >= fee;

        float detailBoxH = 122f;
        float detailBoxBottom = y0 - panelH + CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM + 12f;

        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, y0 - CUSTOM_TITLE_DIVIDER_OFFSET);
        drawDivider(x0, panelW, y0 - panelH + CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM);
        if (!items.isEmpty()) {
            int visSel = sel - start;
            if (visSel >= 0 && visSel < RESELLER_DEPOSIT_VISIBLE_ROWS) {
                float ry = resellerDepositRowY(y0, visSel);
                UiTheme.drawSelectionRow(shapes, x0 + 14f, ry, panelW - 28f, RESELLER_LIST_ROW_H);
                drawSelectionCursor(x0 + MENU_PAD_X + 2f, ry + RESELLER_LIST_ROW_H * 0.5f,
                        MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
            }
            for (int i = start; i < end; i++) {
                if (CustomShop.isCustomized(items.get(i))) {
                    float ry = resellerDepositRowY(y0, i - start);
                    drawCustomizedBadgeShape(x0 + panelW - MENU_PAD_X - 4f,
                            ry + RESELLER_LIST_ROW_H * 0.5f, 76f);
                }
            }
        }
        drawCustomDetailBoxShape(x0, detailBoxBottom, panelW, detailBoxH, highlighted);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        float strikeX = 0f;
        float strikeY = 0f;
        float strikeW = 0f;

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        TextWidthMeasurer hudMeasurer = fontWidthMeasurer(hudFont);
        npcDepositCache.updateAssets(Localization.getLanguage(), hudFont, smallFont);
        npcDepositCache.updateDepositHeader(kind, panelW, smallMeasurer);
        npcDepositCache.updateDepositFee(fee, rawFee, isSale, hudMeasurer, smallMeasurer);

        hudFont.setColor(kind.r, kind.g, kind.b, 1f);
        hudFont.draw(batch, npcDepositCache.depositTitle, x0 + MENU_PAD_X, y0 - 16f);
        smallFont.setColor(UiTheme.TEXT_MUTED);
        smallFont.draw(batch, npcDepositCache.depositFooter, x0 + MENU_PAD_X, y0 - panelH + 23f);

        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, npcDepositCache.depositDesc, x0 + MENU_PAD_X, y0 - 66f);

        // 費用表示（所持金・持ち物数は表示せずカスタム屋に合わせる）
        float feeY = y0 - 94f;
        smallFont.setColor(UiTheme.GOLD_TEXT);
        smallFont.draw(batch, npcDepositCache.depositFeeLabel, x0 + MENU_PAD_X, feeY - 4f);
        float feeX = x0 + MENU_PAD_X + Math.max(56f, npcDepositCache.depositFeeLabelWidth + 16f);
        hudFont.setColor(canAfford ? (isSale ? UiTheme.DANGER_TEXT : UiTheme.GOLD_TEXT) : UiTheme.DANGER_TEXT);
        hudFont.draw(batch, npcDepositCache.depositFeeStr, feeX, feeY);
        if (isSale) {
            smallFont.setColor(UiTheme.DANGER_TEXT);
            smallFont.draw(batch, npcDepositCache.depositSaleInline,
                    feeX + npcDepositCache.depositFeeWidth + 12f, feeY - 4f);
            float regY = feeY - 24f;
            smallFont.setColor(UiTheme.TEXT_MUTED);
            smallFont.draw(batch, npcDepositCache.depositRegPriceStr, feeX, regY);
            strikeX = feeX;
            strikeW = npcDepositCache.depositRegPriceWidth;
            strikeY = regY - smallFont.getCapHeight() * 0.42f;
        }
        if (!canAfford) {
            npcDepositCache.updateDepositNoGold(smallMeasurer);
            smallFont.setColor(UiTheme.DANGER_TEXT);
            smallFont.draw(batch, npcDepositCache.depositNoGoldText,
                    x0 + panelW - MENU_PAD_X - npcDepositCache.depositNoGoldWidth, feeY - 4f);
        }

        float textX = x0 + MENU_TEXT_X_OFFSET;
        if (items.isEmpty()) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            hudFont.draw(batch, npcDepositCache.depositEmptyBag, textX,
                    resellerDepositRowY(y0, 0) + RESELLER_LIST_ROW_H * 0.5f + hudFont.getCapHeight() * 0.5f);
        } else {
            npcDepositCache.updateDepositPrefix(hudMeasurer);
            npcDepositCache.updateDepositRows(kind, panelW, items, start, end, hudMeasurer);
            String equippedTag = npcDepositCache.depositEquippedTag;
            float prefixW = npcDepositCache.depositPrefixW;
            for (int i = start; i < end; i++) {
                Item it = items.get(i);
                int r = i - start;
                float ry = resellerDepositRowY(y0, r);
                float baseline = ry + RESELLER_LIST_ROW_H * 0.5f + hudFont.getCapHeight() * 0.5f;
                boolean selected = (i == sel);
                boolean equipped = (it == equippedWeapon || it == equippedArmor);
                boolean customized = CustomShop.isCustomized(it);
                DepositNpc.ActionStatus elig = kind == DepositNpc.NpcKind.BLACKSMITH
                        ? DepositNpc.checkBlacksmithEligibility(it)
                        : DepositNpc.ActionStatus.OK;
                int itemFee = kind.effectiveFee(it, floorEvent);
                boolean selectable = (elig == DepositNpc.ActionStatus.OK && playerGold >= itemFee);
                // 選択可能行は [E] 常時青＋本体名は状態色、選択不可行は [E] もグレー（A案、Issue #506）
                if (equipped) {
                    hudFont.setColor(UiTheme.equippedMarkerColor(selectable));
                    hudFont.draw(batch, equippedTag, textX, baseline);
                }
                hudFont.setColor(UiTheme.itemRowBodyColor(selected, it.enhanceLevel < 0, selectable));
                hudFont.draw(batch, npcDepositCache.depositRowTexts[r], textX + prefixW, baseline);
                if (customized) {
                    drawCustomizedBadgeText(x0 + panelW - MENU_PAD_X - 4f,
                            ry + RESELLER_LIST_ROW_H * 0.5f, 76f);
                }
            }
            drawCustomDetailBoxText(x0, detailBoxBottom, panelW, detailBoxH, highlighted);
        }
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();

        if (isSale && strikeW > 0f) {
            shapes.setProjectionMatrix(camera.combined);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(UiTheme.TEXT_MUTED);
            shapes.rect(strikeX, strikeY, strikeW, 1.5f);
            shapes.end();
        }
    }

    /** 預かりNPC（転売ヤー）の受取メニュー描画（持ち物空き前提の後方互換オーバーロード）。 */
    void drawNpcClaimMenu(DepositNpc.DepositOrder order) {
        drawNpcClaimMenu(order, ShopMenu.PurchaseStatus.OK);
    }

    /** 預かりNPC（転売ヤー）の受取メニュー描画（階段状交換履歴・満杯保持表示・カスタム屋統一テイスト、Issue #497）。 */
    void drawNpcClaimMenu(DepositNpc.DepositOrder order, ShopMenu.PurchaseStatus claimFit) {
        float[] g = customShopPanelGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];

        DepositNpc.NpcKind kind = order != null ? order.npcKind : DepositNpc.NpcKind.TRADER;
        boolean hasHistory = order != null && !order.tradeHistory.isEmpty();
        ShopMenu.PurchaseStatus effectiveFit = claimFit != null ? claimFit : ShopMenu.PurchaseStatus.OK;
        boolean canClaim = (order != null && effectiveFit == ShopMenu.PurchaseStatus.OK);
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;

        float warnBoxBottom = y0 - 414f;
        float warnBoxH = 56f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, y0 - CUSTOM_TITLE_DIVIDER_OFFSET);
        drawDivider(x0, panelW, y0 - panelH + CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM);
        if (order != null && !canClaim) {
            float wx = x0 + MENU_PAD_X;
            float ww = panelW - MENU_PAD_X * 2f;
            shapes.setColor(CUSTOM_SUBPANEL_BG);
            shapes.rect(wx, warnBoxBottom, ww, warnBoxH);
            shapes.setColor(UiTheme.DANGER_TEXT);
            shapes.rect(wx, warnBoxBottom + warnBoxH - 1.5f, ww, 1.5f);
            shapes.rect(wx, warnBoxBottom, ww, 1.5f);
            shapes.rect(wx, warnBoxBottom, 1.5f, warnBoxH);
            shapes.rect(wx + ww - 1.5f, warnBoxBottom, 1.5f, warnBoxH);
        }
        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonShape(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                true, canClaim, canClaim);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        TextWidthMeasurer hudMeasurer = fontWidthMeasurer(hudFont);
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        npcDepositCache.updateAssets(Localization.getLanguage(), hudFont, smallFont);
        npcDepositCache.updateClaimHeader(kind, panelW, smallMeasurer);

        hudFont.setColor(kind.r, kind.g, kind.b, 1f);
        hudFont.draw(batch, npcDepositCache.claimTitle, x0 + MENU_PAD_X, y0 - 16f);
        smallFont.setColor(UiTheme.TEXT_MUTED);
        smallFont.draw(batch, npcDepositCache.claimFooter, x0 + MENU_PAD_X, y0 - panelH + 23f);

        if (order != null) {
            customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
            npcDepositCache.updateClaimOrder(order, panelW, customBtnGeom[2], hudMeasurer);

            hudFont.setColor(UiTheme.TEXT_PRIMARY);
            hudFont.draw(batch, npcDepositCache.claimDepositedLine, x0 + MENU_PAD_X, y0 - 74f);

            if (hasHistory) {
                smallFont.setColor(UiTheme.HEAL_TEXT);
                smallFont.draw(batch, npcDepositCache.claimHistoryLabel, x0 + MENU_PAD_X, y0 - 114f);
                int histSize = npcDepositCache.claimHistoryCount;
                for (int i = 0; i < histSize; i++) {
                    float sx = resellerHistoryStepX(x0, panelW, i);
                    float sy = y0 - 148f - i * RESELLER_HISTORY_ROW_H;
                    boolean isFinal = (i == histSize - 1);
                    hudFont.setColor(isFinal ? UiTheme.GOLD_TEXT : UiTheme.TEXT_PRIMARY);
                    hudFont.draw(batch, npcDepositCache.claimHistoryLines[i], sx, sy);
                }
            }

            float resultY = hasHistory ? (y0 - 306f) : (y0 - 134f);
            hudFont.setColor(UiTheme.GOLD_TEXT);
            hudFont.draw(batch, npcDepositCache.claimResultLine, x0 + MENU_PAD_X, resultY);

            if (!canClaim) {
                npcDepositCache.updateClaimHold(effectiveFit, panelW, smallMeasurer);
                smallFont.setColor(UiTheme.DANGER_TEXT);
                smallFont.draw(batch, npcDepositCache.claimHoldMsg,
                        x0 + MENU_PAD_X + 12f, warnBoxBottom + warnBoxH - 12f);
                smallFont.setColor(UiTheme.TEXT_SECONDARY);
                smallFont.draw(batch, npcDepositCache.claimMakeRoomHint,
                        x0 + MENU_PAD_X + 12f, warnBoxBottom + warnBoxH - 36f);
            }

            drawCustomShopButtonLabel(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                    npcDepositCache.claimActionLabel, true, canClaim, canClaim);
        }
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /**
     * カスタム屋の新UI描画（入口メニュー・修理・4ステップフローチャート・確認画面、Issue #492 第2PR）。
     */
    void drawCustomShopMenu(List<Item> inventory,
                            Item equippedWeapon, Item equippedArmor,
                            CustomShopSession session,
                            FloorEvent floorEvent, int playerGold) {
        if (session == null) {
            return;
        }
        List<Item> items = DepositNpc.buildMenuItems(inventory, equippedWeapon, equippedArmor);
        float[] g = customShopPanelGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];

        CustomShopSession.Screen screen = session.screen();
        if (screen == CustomShopSession.Screen.ENTRY) {
            drawCustomShopEntry(x0, y0, panelW, panelH, session, floorEvent);
        } else if (screen == CustomShopSession.Screen.REPAIR) {
            drawCustomShopRepair(x0, y0, panelW, panelH, items, equippedWeapon, equippedArmor,
                    session, floorEvent, playerGold);
        } else if (screen == CustomShopSession.Screen.STEP1_BASE
                || screen == CustomShopSession.Screen.STEP2_MATERIAL) {
            drawCustomShopItemSelect(x0, y0, panelW, panelH, items, equippedWeapon, equippedArmor,
                    session, screen == CustomShopSession.Screen.STEP2_MATERIAL);
        } else if (screen == CustomShopSession.Screen.STEP3_COMBO) {
            drawCustomShopComboStep(x0, y0, panelW, panelH, items, session, floorEvent);
        } else if (screen == CustomShopSession.Screen.STEP4_EFFECTS) {
            drawCustomShopEffectsStep(x0, y0, panelW, panelH, items, session, floorEvent);
        } else {
            drawCustomShopConfirm(x0, y0, panelW, panelH, items, session, floorEvent, playerGold);
        }
    }

    private void drawCustomShopHeaderAndFooter(float x0, float y0, float panelW, float panelH,
                                               String titleText, String footerText) {
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        hudFont.setColor(DepositNpc.NpcKind.BLACKSMITH.r, DepositNpc.NpcKind.BLACKSMITH.g,
                DepositNpc.NpcKind.BLACKSMITH.b, 1f);
        hudFont.draw(batch, titleText, x0 + MENU_PAD_X, y0 - 16f);
        smallFont.setColor(UiTheme.TEXT_MUTED);
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        smallFont.draw(batch,
                customShopCache.updateFooter(footerText, panelW - MENU_PAD_X * 2f, smallMeasurer),
                x0 + MENU_PAD_X, y0 - panelH + 23f);
    }

    private void drawCustomShopPanelFrameShapes(float x0, float y0, float panelW, float panelH) {
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, y0 - CUSTOM_TITLE_DIVIDER_OFFSET);
        drawDivider(x0, panelW, y0 - panelH + CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM);
    }

    private void drawCustomShopButtonShape(float bx, float by, float bw, float bh,
                                           boolean primary, boolean focused, boolean enabled) {
        if (!enabled) {
            shapes.setColor(CUSTOM_CTA_DISABLED_BG);
        } else if (primary) {
            shapes.setColor(focused ? CUSTOM_CTA_BG : CUSTOM_CTA_INACTIVE_BG);
        } else {
            shapes.setColor(focused ? UiTheme.TAB_ACTIVE_BG : CUSTOM_SECONDARY_BG);
        }
        shapes.rect(bx, by, bw, bh);
        Color border = !enabled ? UiTheme.BORDER_SUBTLE
                : (focused ? UiTheme.SELECT_ACCENT : UiTheme.BORDER_SUBTLE);
        shapes.setColor(border);
        float bwLine = focused ? 2f : 1.5f;
        shapes.rect(bx, by + bh - bwLine, bw, bwLine);
        shapes.rect(bx, by, bw, bwLine);
        shapes.rect(bx, by, bwLine, bh);
        shapes.rect(bx + bw - bwLine, by, bwLine, bh);
    }

    private void drawCustomShopButtonLabel(float bx, float by, float bw, float bh,
                                           String label, boolean primary, boolean focused, boolean enabled) {
        BitmapFont hudFont = Fonts.hudFont;
        customShopCache.updateHudFont(hudFont);
        float labelW = customShopCache.updateButtonLabelWidth(label, fontWidthMeasurer(hudFont));
        float tx = bx + (bw - labelW) * 0.5f;
        float ty = by + bh * 0.5f + hudFont.getCapHeight() * 0.5f;
        if (!enabled) {
            hudFont.setColor(UiTheme.TEXT_DISABLED);
        } else if (primary && focused) {
            hudFont.setColor(CUSTOM_CTA_INK);
        } else if (focused) {
            hudFont.setColor(UiTheme.SELECT_TEXT);
        } else {
            hudFont.setColor(UiTheme.TEXT_PRIMARY);
        }
        hudFont.draw(batch, label, tx, ty);
    }

    /** 魔改造4ステップのフローチャート（図形パス）：現在ステップを強調、他をグレーアウト。 */
    private void drawCustomShopFlowchartShapes(float x0, float y0, float panelW, int activeStep) {
        float pad = MENU_PAD_X;
        float arrowGap = 18f;
        float boxW = (panelW - pad * 2f - arrowGap * 3f) * 0.25f;
        float boxH = 44f;
        float boxBottom = y0 - 104f;
        for (int i = 0; i < 4; i++) {
            float bx = x0 + pad + i * (boxW + arrowGap);
            boolean active = (i + 1 == activeStep);
            shapes.setColor(active ? CUSTOM_FLOW_ACTIVE_BG : CUSTOM_FLOW_INACTIVE_BG);
            shapes.rect(bx, boxBottom, boxW, boxH);
            shapes.setColor(active ? UiTheme.SELECT_ACCENT : UiTheme.BORDER_SUBTLE);
            float b = active ? 2f : 1.2f;
            shapes.rect(bx, boxBottom + boxH - b, boxW, b);
            shapes.rect(bx, boxBottom, boxW, b);
            shapes.rect(bx, boxBottom, b, boxH);
            shapes.rect(bx + boxW - b, boxBottom, b, boxH);
            if (i < 3) {
                float ax = bx + boxW + 5f;
                float ay = boxBottom + boxH * 0.5f;
                shapes.setColor(UiTheme.TEXT_MUTED);
                shapes.triangle(ax, ay + 5f, ax, ay - 5f, ax + 7f, ay);
            }
        }
    }

    /** 魔改造4ステップのフローチャート（文字パス）：選択値はフローチャートの下にのみ表示する。 */
    private void drawCustomShopFlowchartText(float x0, float y0, float panelW, int activeStep,
                                             String val1, String val2, String val3, String val4) {
        BitmapFont smallFont = Fonts.hudSmallFont;
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateFlowchart(panelW, val1, val2, val3, val4, smallMeasurer);
        float pad = MENU_PAD_X;
        float arrowGap = 18f;
        float boxW = (panelW - pad * 2f - arrowGap * 3f) * 0.25f;
        float boxH = 44f;
        float boxBottom = y0 - 104f;
        for (int i = 0; i < 4; i++) {
            float bx = x0 + pad + i * (boxW + arrowGap);
            boolean active = (i + 1 == activeStep);
            String val = (i == 0) ? val1 : (i == 1) ? val2 : (i == 2) ? val3 : val4;

            String fittedTitle = customShopCache.stepTitles[i];
            float titleW = customShopCache.stepTitleWidths[i];
            float tx = bx + (boxW - titleW) * 0.5f;
            float ty = boxBottom + boxH * 0.5f + smallFont.getCapHeight() * 0.5f;
            smallFont.setColor(active ? UiTheme.SELECT_TEXT : UiTheme.TEXT_DISABLED);
            smallFont.draw(batch, fittedTitle, tx, ty);

            String fittedVal = customShopCache.stepVals[i];
            float valW = customShopCache.stepValWidths[i];
            float vx = bx + (boxW - valW) * 0.5f;
            float vy = boxBottom - 8f;
            smallFont.setColor((val != null && !val.isEmpty()) ? UiTheme.GOLD_TEXT : UiTheme.TEXT_DISABLED);
            smallFont.draw(batch, fittedVal, vx, vy);
        }
    }

    /** 魔改造済ピルバッジ（図形パス）。 */
    private void drawCustomizedBadgeShape(float rightEdgeX, float centerY, float badgeW) {
        float bh = 20f;
        float bx = rightEdgeX - badgeW;
        float by = centerY - bh * 0.5f;
        shapes.setColor(CUSTOM_BADGE_BG);
        shapes.rect(bx, by, badgeW, bh);
        shapes.setColor(UiTheme.SELECT_ACCENT);
        shapes.rect(bx, by + bh - 1f, badgeW, 1f);
        shapes.rect(bx, by, badgeW, 1f);
        shapes.rect(bx, by, 1f, bh);
        shapes.rect(bx + badgeW - 1f, by, 1f, bh);
    }

    /** 魔改造済ピルバッジ（文字パス）。 */
    private void drawCustomizedBadgeText(float rightEdgeX, float centerY, float badgeW) {
        BitmapFont smallFont = Fonts.hudSmallFont;
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateCustomizedBadge(fontWidthMeasurer(smallFont));
        String badge = customShopCache.badgeText;
        float tx = rightEdgeX - badgeW + (badgeW - customShopCache.badgeTextWidth) * 0.5f;
        float ty = centerY + smallFont.getCapHeight() * 0.5f;
        smallFont.setColor(UiTheme.GOLD_TEXT);
        smallFont.draw(batch, badge, tx, ty);
    }

    /** アイテム詳細枠の背景描画（図形パス）。 */
    private void drawCustomDetailBoxShape(float x0, float boxBottom, float panelW, float boxH, Item item) {
        float bx = x0 + MENU_PAD_X;
        float bw = panelW - MENU_PAD_X * 2f;
        shapes.setColor(CUSTOM_SUBPANEL_BG);
        shapes.rect(bx, boxBottom, bw, boxH);
        shapes.setColor(UiTheme.BORDER_SUBTLE);
        shapes.rect(bx, boxBottom + boxH - 1.2f, bw, 1.2f);
        shapes.rect(bx, boxBottom, bw, 1.2f);
        shapes.rect(bx, boxBottom, 1.2f, boxH);
        shapes.rect(bx + bw - 1.2f, boxBottom, 1.2f, boxH);
        if (CustomShop.isCustomized(item)) {
            drawCustomizedBadgeShape(bx + bw - 10f, boxBottom + boxH - 18f, 76f);
        }
    }

    /** アイテム詳細枠の文字描画（名前・カテゴリ・性能・強化値・付与効果・合成効果・説明）。 */
    private void drawCustomDetailBoxText(float x0, float boxBottom, float panelW, float boxH, Item item) {
        if (item == null) {
            return;
        }
        BitmapFont smallFont = Fonts.hudSmallFont;
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        float bx = x0 + MENU_PAD_X;
        float bw = panelW - MENU_PAD_X * 2f;
        float tx = bx + 12f;
        float topY = boxBottom + boxH - 10f;
        float line5Y = topY - 96f;
        boolean showLine5 = (line5Y - 14f >= boxBottom);

        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateDetailBox(panelW, showLine5, item, smallMeasurer);

        // 1行目: 詳細 <アイテム名> + [魔改造済]
        boolean customized = CustomShop.isCustomized(item);
        smallFont.setColor(UiTheme.GOLD_TEXT);
        smallFont.draw(batch, customShopCache.detailHeaderPrefix, tx, topY);
        smallFont.setColor(UiTheme.TEXT_PRIMARY);
        smallFont.draw(batch, customShopCache.detailName, tx + customShopCache.detailHeaderPrefixWidth, topY);
        if (customized) {
            drawCustomizedBadgeText(bx + bw - 10f, boxBottom + boxH - 18f, 76f);
        }

        // 2行目: カテゴリ・性能・強化値
        float line2Y = topY - 24f;
        smallFont.setColor(item.enhanceLevel < 0 ? UiTheme.DANGER_TEXT : UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, customShopCache.detailStatsLine, tx, line2Y);

        // 3行目: 付与効果
        float line3Y = topY - 48f;
        smallFont.setColor(item.effects.isEmpty() ? UiTheme.TEXT_MUTED : UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, customShopCache.detailEffectsLine, tx, line3Y);

        // 4行目: 合成効果（あれば効果名＋発動率＋説明）
        float line4Y = topY - 72f;
        smallFont.setColor(item.comboEffect != null ? UiTheme.WARNING_TEXT : UiTheme.TEXT_MUTED);
        smallFont.draw(batch, customShopCache.detailComboLine, tx, line4Y);

        // 5行目: 説明・メタ情報（高さに余裕がある場合）
        if (showLine5) {
            smallFont.setColor(UiTheme.TEXT_META);
            smallFont.draw(batch, customShopCache.detailMetaLine, tx, line5Y);
        }
    }

    /** 1. 入口メニュー（魔改造する／修理する／やめる）。 */
    private void drawCustomShopEntry(float x0, float y0, float panelW, float panelH,
                                     CustomShopSession session, FloorEvent floorEvent) {
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        int sel = session.entryCursor();
        float selY = customEntryRowY(y0, sel);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        drawCustomShopPanelFrameShapes(x0, y0, panelW, panelH);
        UiTheme.drawSelectionRow(shapes, x0 + 16f, selY, panelW - 32f, CUSTOM_ENTRY_ROW_H);
        drawSelectionCursor(x0 + MENU_PAD_X + 6f, selY + CUSTOM_ENTRY_ROW_H * 0.5f,
                MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateEntryLabels();
        String title = floorEvent == FloorEvent.SALE
                ? customShopCache.entryTitleSale : customShopCache.entryTitleNormal;
        drawCustomShopHeaderAndFooter(x0, y0, panelW, panelH, title, customShopCache.entryFooter);

        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, customShopCache.entryPrompt, x0 + MENU_PAD_X, y0 - 74f);

        float textX = x0 + MENU_TEXT_X_OFFSET + 6f;
        for (int i = 0; i < CustomShopSession.ENTRY_OPTION_COUNT; i++) {
            float ry = customEntryRowY(y0, i);
            float baseline = ry + CUSTOM_ENTRY_ROW_H * 0.5f + hudFont.getCapHeight() * 0.5f;
            String label = customShopCache.entryOptionLabels[i];
            hudFont.setColor(i == sel ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
            hudFont.draw(batch, label, textX, baseline);
        }
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** 2. 修理画面（マイナス強化値装備リスト＋詳細枠＋修理費用＋修理する／ひとつ前に戻る）。 */
    private void drawCustomShopRepair(float x0, float y0, float panelW, float panelH,
                                      List<Item> allItems, Item equippedWeapon, Item equippedArmor,
                                      CustomShopSession session, FloorEvent floorEvent, int playerGold) {
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        List<Item> repairable = session.collectRepairableItems(allItems);
        int sel = session.repairCursor();
        Item selected = !repairable.isEmpty() ? repairable.get(sel) : null;
        int start = customShopWindowStart(sel, repairable.size(), CUSTOM_REPAIR_VISIBLE_ROWS);
        int end = Math.min(repairable.size(), start + CUSTOM_REPAIR_VISIBLE_ROWS);

        int repairFee = selected != null ? CustomShop.repairFeeFor(selected, floorEvent) : 0;
        int rawFee = selected != null ? CustomShop.repairFeeFor(selected, FloorEvent.NONE) : 0;
        boolean isSale = floorEvent == FloorEvent.SALE && selected != null && rawFee > repairFee;
        boolean canRepair = selected != null && playerGold >= repairFee;

        float detailBoxH = 122f;
        float detailBoxBottom = y0 - 344f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        drawCustomShopPanelFrameShapes(x0, y0, panelW, panelH);

        if (!repairable.isEmpty()) {
            int visSel = sel - start;
            if (visSel >= 0 && visSel < CUSTOM_REPAIR_VISIBLE_ROWS) {
                float ry = customListRowY(y0, false, visSel);
                UiTheme.drawSelectionRow(shapes, x0 + 14f, ry, panelW - 28f, CUSTOM_LIST_ROW_H);
                drawSelectionCursor(x0 + MENU_PAD_X + 2f, ry + CUSTOM_LIST_ROW_H * 0.5f,
                        MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
            }
            for (int i = start; i < end; i++) {
                if (CustomShop.isCustomized(repairable.get(i))) {
                    float ry = customListRowY(y0, false, i - start);
                    drawCustomizedBadgeShape(x0 + panelW - MENU_PAD_X - 4f, ry + CUSTOM_LIST_ROW_H * 0.5f, 76f);
                }
            }
        }
        drawCustomDetailBoxShape(x0, detailBoxBottom, panelW, detailBoxH, selected);

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonShape(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                true, canRepair, canRepair);

        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        // 文字描画
        float strikeX = 0f;
        float strikeY = 0f;
        float strikeW = 0f;

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        drawCustomShopHeaderAndFooter(x0, y0, panelW, panelH,
                Localization.t("custom.title_repair"), Localization.t("custom.footer_repair"));

        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, Localization.t("custom.repair_prompt"), x0 + MENU_PAD_X, y0 - 66f);

        float textX = x0 + MENU_TEXT_X_OFFSET;
        if (repairable.isEmpty()) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            hudFont.draw(batch, Localization.t("custom.repair_empty"), textX, y0 - 110f);
        } else {
            TextWidthMeasurer listMeasurer = fontWidthMeasurer(hudFont);
            TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
            customShopCache.updateAssets(Localization.getLanguage(), smallFont);
            customShopCache.updateHudFont(hudFont);
            customShopCache.updateRepairPrefix(listMeasurer);
            customShopCache.updateRepairRows(panelW, repairable, start, end, listMeasurer);

            String equippedTag = customShopCache.repairEquippedTag;
            float prefixW = customShopCache.repairPrefixW;
            for (int i = start; i < end; i++) {
                Item it = repairable.get(i);
                int visRow = i - start;
                float ry = customListRowY(y0, false, visRow);
                float baseline = ry + CUSTOM_LIST_ROW_H * 0.5f + hudFont.getCapHeight() * 0.5f;
                boolean isSel = (i == sel);
                boolean equipped = (it == equippedWeapon || it == equippedArmor);
                boolean customized = CustomShop.isCustomized(it);
                String rowText = customShopCache.repairRowTexts[visRow];
                // 修理一覧は劣化装備の閲覧・選択用リストで全行選択可能（費用不足は下部ボタン非活性、Issue #506）
                if (equipped) {
                    hudFont.setColor(UiTheme.equippedMarkerColor(true));
                    hudFont.draw(batch, equippedTag, textX, baseline);
                }
                hudFont.setColor(UiTheme.itemRowBodyColor(isSel, true, true));
                hudFont.draw(batch, rowText, textX + prefixW, baseline);
                if (customized) {
                    drawCustomizedBadgeText(x0 + panelW - MENU_PAD_X - 4f, ry + CUSTOM_LIST_ROW_H * 0.5f, 76f);
                }
            }
            drawCustomDetailBoxText(x0, detailBoxBottom, panelW, detailBoxH, selected);

            // 修理費用表示エリア
            float costY = detailBoxBottom - 16f;
            customShopCache.updateRepairCost(repairFee, rawFee, isSale, playerGold, selected.enhanceLevel,
                    listMeasurer, smallMeasurer);
            smallFont.setColor(UiTheme.TEXT_MUTED);
            smallFont.draw(batch, Localization.t("custom.repair_cost_label"), x0 + MENU_PAD_X, costY - 4f);

            hudFont.setColor(canRepair ? (isSale ? UiTheme.DANGER_TEXT : UiTheme.GOLD_TEXT) : UiTheme.DANGER_TEXT);
            float feeX = x0 + MENU_PAD_X + 104f;
            hudFont.draw(batch, customShopCache.repairFeeStr, feeX, costY);
            if (isSale) {
                smallFont.setColor(UiTheme.DANGER_TEXT);
                smallFont.draw(batch, customShopCache.repairSaleInline,
                        feeX + customShopCache.repairFeeWidth + 12f, costY - 4f);
                float regY = costY - 26f;
                smallFont.setColor(UiTheme.TEXT_MUTED);
                smallFont.draw(batch, customShopCache.repairRegText, feeX, regY);
                strikeX = feeX + customShopCache.repairRegPrefixWidth;
                strikeW = customShopCache.repairRegPriceWidth;
                strikeY = regY - smallFont.getCapHeight() * 0.42f;
            }
            smallFont.setColor(UiTheme.TEXT_SECONDARY);
            smallFont.draw(batch, customShopCache.repairRestoreNote, x0 + MENU_PAD_X, costY - (isSale ? 48f : 32f));

            smallFont.setColor(canRepair ? UiTheme.TEXT_META : UiTheme.DANGER_TEXT);
            smallFont.draw(batch, customShopCache.repairGoldStr,
                    x0 + panelW - MENU_PAD_X - customShopCache.repairGoldWidth, costY - 4f);
        }

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonLabel(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                Localization.t("custom.btn_do_repair"), true, canRepair, canRepair);

        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();

        if (isSale && strikeW > 0f) {
            shapes.setProjectionMatrix(camera.combined);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(UiTheme.TEXT_MUTED);
            shapes.rect(strikeX, strikeY, strikeW, 1.5f);
            shapes.end();
        }
    }

    /** 3・4. 魔改造 ステップ1（ベース選択）・ステップ2（くっつけるアイテム選択）。費用・強化変化タグは表示しない。 */
    private void drawCustomShopItemSelect(float x0, float y0, float panelW, float panelH,
                                          List<Item> items, Item equippedWeapon, Item equippedArmor,
                                          CustomShopSession session, boolean isStep2) {
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        int sel = items.isEmpty() ? 0 : Math.max(0, Math.min(session.itemCursor(), items.size() - 1));
        Item highlighted = !items.isEmpty() ? items.get(sel) : null;
        int start = customShopWindowStart(sel, items.size(), CUSTOM_LIST_VISIBLE_ROWS);
        int end = Math.min(items.size(), start + CUSTOM_LIST_VISIBLE_ROWS);
        int baseIdx = session.baseIndex();
        String baseVal = (isStep2 && baseIdx >= 0 && baseIdx < items.size())
                ? items.get(baseIdx).kind.label() : "";

        float detailBoxH = 122f;
        float detailBoxBottom = y0 - panelH + CUSTOM_FOOTER_DIVIDER_FROM_BOTTOM + 8f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        drawCustomShopPanelFrameShapes(x0, y0, panelW, panelH);
        drawCustomShopFlowchartShapes(x0, y0, panelW, isStep2 ? 2 : 1);

        if (!items.isEmpty()) {
            int visSel = sel - start;
            if (visSel >= 0 && visSel < CUSTOM_LIST_VISIBLE_ROWS) {
                float ry = customListRowY(y0, true, visSel);
                UiTheme.drawSelectionRow(shapes, x0 + 14f, ry, panelW - 28f, CUSTOM_LIST_ROW_H);
                drawSelectionCursor(x0 + MENU_PAD_X + 2f, ry + CUSTOM_LIST_ROW_H * 0.5f,
                        MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
            }
            for (int i = start; i < end; i++) {
                if (CustomShop.isCustomized(items.get(i))) {
                    float ry = customListRowY(y0, true, i - start);
                    drawCustomizedBadgeShape(x0 + panelW - MENU_PAD_X - 4f, ry + CUSTOM_LIST_ROW_H * 0.5f, 76f);
                }
            }
        }
        drawCustomDetailBoxShape(x0, detailBoxBottom, panelW, detailBoxH, highlighted);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateItemSelectLabels();
        drawCustomShopHeaderAndFooter(x0, y0, panelW, panelH,
                customShopCache.itemSelectTitle,
                isStep2 ? customShopCache.itemSelectFooterStep2 : customShopCache.itemSelectFooterStep1);
        drawCustomShopFlowchartText(x0, y0, panelW, isStep2 ? 2 : 1, baseVal, "", "", "");

        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch,
                isStep2 ? customShopCache.itemSelectPromptStep2 : customShopCache.itemSelectPromptStep1,
                x0 + MENU_PAD_X, y0 - 136f);

        float textX = x0 + MENU_TEXT_X_OFFSET;
        if (items.isEmpty()) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            hudFont.draw(batch, customShopCache.itemSelectEmptyBag, textX, y0 - 178f);
        } else {
            TextWidthMeasurer listMeasurer = fontWidthMeasurer(hudFont);
            customShopCache.updateHudFont(hudFont);
            customShopCache.updateItemSelectPrefix(listMeasurer);
            customShopCache.updateItemSelectRows(panelW, isStep2, baseIdx, items, start, end, listMeasurer);
            String equippedTag = customShopCache.itemSelectEquippedTag;
            float prefixW = customShopCache.itemSelectPrefixW;
            for (int i = start; i < end; i++) {
                Item it = items.get(i);
                int visRow = i - start;
                float ry = customListRowY(y0, true, visRow);
                float baseline = ry + CUSTOM_LIST_ROW_H * 0.5f + hudFont.getCapHeight() * 0.5f;
                boolean isSel = (i == sel);
                boolean equipped = (it == equippedWeapon || it == equippedArmor);
                boolean customized = CustomShop.isCustomized(it);
                boolean selectable = customShopCache.itemSelectRowSelectable[visRow];
                String rowText = customShopCache.itemSelectRowTexts[visRow];
                // 選択可能行は [E] 常時青＋本体名は状態色、選択不可行は [E] もグレー（A案、Issue #506）
                if (equipped) {
                    hudFont.setColor(UiTheme.equippedMarkerColor(selectable));
                    hudFont.draw(batch, equippedTag, textX, baseline);
                }
                hudFont.setColor(UiTheme.itemRowBodyColor(isSel, it.enhanceLevel < 0, selectable));
                hudFont.draw(batch, rowText, textX + prefixW, baseline);
                if (customized) {
                    drawCustomizedBadgeText(x0 + panelW - MENU_PAD_X - 4f, ry + CUSTOM_LIST_ROW_H * 0.5f, 76f);
                }
            }
            drawCustomDetailBoxText(x0, detailBoxBottom, panelW, detailBoxH, highlighted);
        }
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** 5. 魔改造 ステップ3（合成効果を選択：ラジオボタン形式＋決定ボタン）。 */
    private void drawCustomShopComboStep(float x0, float y0, float panelW, float panelH,
                                         List<Item> items, CustomShopSession session, FloorEvent floorEvent) {
        CustomShop.Preview prev = session.currentPreview(items, floorEvent);
        if (prev == null) {
            return;
        }
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        boolean hasTwo = prev.canChooseComboKeepOrReplace;
        int radioCount = hasTwo ? 2 : 1;
        int cursor = session.comboCursor();
        boolean replace = session.replaceCombo();

        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        TextWidthMeasurer listMeasurer = fontWidthMeasurer(hudFont);
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateHudFont(hudFont);
        customShopCache.updateComboStep(panelW, prev.base.kind, prev.material.kind,
                hasTwo, replace,
                prev.existingComboEffect, prev.existingComboRatePercent,
                prev.candidateComboEffect, prev.candidateComboRatePercent,
                listMeasurer, smallMeasurer);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        drawCustomShopPanelFrameShapes(x0, y0, panelW, panelH);
        drawCustomShopFlowchartShapes(x0, y0, panelW, 3);

        float cardX = x0 + MENU_PAD_X;
        float cardW = panelW - MENU_PAD_X * 2f;
        for (int i = 0; i < radioCount; i++) {
            float cy = customComboCardY(y0, i);
            boolean checked = hasTwo ? (i == 0 ? !replace : replace) : true;
            boolean focused = (cursor == i);
            shapes.setColor(checked ? CUSTOM_RADIO_ACTIVE_BG : CUSTOM_RADIO_INACTIVE_BG);
            shapes.rect(cardX, cy, cardW, CUSTOM_COMBO_CARD_H);
            Color border = (focused || checked) ? UiTheme.SELECT_ACCENT : UiTheme.BORDER_SUBTLE;
            float b = focused ? 2.5f : 1.5f;
            shapes.setColor(border);
            shapes.rect(cardX, cy + CUSTOM_COMBO_CARD_H - b, cardW, b);
            shapes.rect(cardX, cy, cardW, b);
            shapes.rect(cardX, cy, b, CUSTOM_COMBO_CARD_H);
            shapes.rect(cardX + cardW - b, cy, b, CUSTOM_COMBO_CARD_H);

            // ラジオ丸アイコン
            float rx = cardX + 22f;
            float ry = cy + CUSTOM_COMBO_CARD_H - 22f;
            shapes.setColor(checked ? UiTheme.SELECT_ACCENT : UiTheme.TEXT_MUTED);
            shapes.circle(rx, ry, 8f, 16);
            shapes.setColor(checked ? CUSTOM_RADIO_ACTIVE_BG : CUSTOM_RADIO_INACTIVE_BG);
            shapes.circle(rx, ry, 5.5f, 16);
            if (checked) {
                shapes.setColor(UiTheme.SELECT_ACCENT);
                shapes.circle(rx, ry, 3.8f, 14);
            }
        }

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        boolean decideFocused = (cursor == radioCount);
        drawCustomShopButtonShape(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                true, decideFocused, true);
        if (decideFocused) {
            drawSelectionCursor(customBtnGeom[0] + 18f, customBtnGeom[1] + customBtnGeom[3] * 0.5f,
                    MENU_CURSOR_SIZE, CUSTOM_CTA_INK);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        drawCustomShopHeaderAndFooter(x0, y0, panelW, panelH,
                Localization.t("custom.title_customize"), Localization.t("custom.footer_step3"));
        drawCustomShopFlowchartText(x0, y0, panelW, 3,
                customShopCache.comboStepBaseVal,
                customShopCache.comboStepMatVal,
                customShopCache.comboStepComboVal, "");

        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, Localization.t("custom.step3_prompt"), x0 + MENU_PAD_X, y0 - 136f);

        for (int i = 0; i < radioCount; i++) {
            float cy = customComboCardY(y0, i);
            boolean checked = hasTwo ? (i == 0 ? !replace : replace) : true;
            hudFont.setColor(checked ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
            hudFont.draw(batch, customShopCache.comboStepTitles[i],
                    cardX + 40f, cy + CUSTOM_COMBO_CARD_H - 12f);

            if (customShopCache.comboStepHasEffect[i]) {
                float rateW = customShopCache.comboStepRateWidths[i];
                smallFont.setColor(UiTheme.GOLD_TEXT);
                smallFont.draw(batch, customShopCache.comboStepEffectLabels[i],
                        cardX + 40f, cy + CUSTOM_COMBO_CARD_H - 42f);
                smallFont.setColor(UiTheme.TEXT_SECONDARY);
                smallFont.draw(batch, customShopCache.comboStepRateTexts[i],
                        cardX + cardW - 16f - rateW, cy + CUSTOM_COMBO_CARD_H - 42f);
                smallFont.setColor(UiTheme.TEXT_META);
                smallFont.draw(batch, customShopCache.comboStepDescs[i],
                        cardX + 40f, cy + CUSTOM_COMBO_CARD_H - 64f);
            } else {
                smallFont.setColor(UiTheme.TEXT_META);
                smallFont.draw(batch, customShopCache.comboStepDescs[i],
                        cardX + 40f, cy + CUSTOM_COMBO_CARD_H - 48f);
            }
        }

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonLabel(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                Localization.t("custom.btn_decide"), true, decideFocused, true);
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** 6. 魔改造 ステップ4（付与効果を選択：チェックボックス形式＋選択中件数＋決定ボタン）。合成効果・費用は載せない。 */
    private void drawCustomShopEffectsStep(float x0, float y0, float panelW, float panelH,
                                           List<Item> items, CustomShopSession session, FloorEvent floorEvent) {
        CustomShop.Preview prev = session.currentPreview(items, floorEvent);
        if (prev == null) {
            return;
        }
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        List<CustomShop.EffectCandidate> cands = prev.effectCandidates;
        int candCount = cands.size();
        boolean[] mask = session.effectMask();
        int selCount = session.selectedEffectCount();
        int required = CustomShop.requiredEffectSelectionCount(candCount);
        boolean ready = session.isEffectSelectionReady();
        int cursor = session.effectCursor();
        boolean decideFocused = (cursor == candCount);

        boolean hasTwo = prev.canChooseComboKeepOrReplace;
        TextWidthMeasurer listMeasurer = fontWidthMeasurer(hudFont);
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateHudFont(hudFont);
        customShopCache.updateEffectsState(prev.base.kind, prev.material.kind,
                hasTwo, session.replaceCombo(),
                prev.existingComboEffect, prev.candidateComboEffect,
                candCount, selCount, required);
        customShopCache.updateEffectsCandidates(panelW, cands, listMeasurer, smallMeasurer);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        drawCustomShopPanelFrameShapes(x0, y0, panelW, panelH);
        drawCustomShopFlowchartShapes(x0, y0, panelW, 4);

        float rowX = x0 + MENU_PAD_X;
        float rowW = panelW - MENU_PAD_X * 2f;
        int drawCount = Math.min(4, candCount);
        for (int i = 0; i < drawCount; i++) {
            float ry = customEffectRowY(y0, i);
            boolean checked = i < mask.length && mask[i];
            boolean focused = (cursor == i);
            if (focused) {
                UiTheme.drawSelectionRow(shapes, rowX - 4f, ry + 2f, rowW + 8f, CUSTOM_EFFECT_ROW_H - 4f);
            }
            // チェックボックス枠
            float cbSize = 20f;
            float cbX = rowX + 6f;
            float cbY = ry + CUSTOM_EFFECT_ROW_H - 28f;
            shapes.setColor(checked ? CUSTOM_FLOW_ACTIVE_BG : CUSTOM_SUBPANEL_BG);
            shapes.rect(cbX, cbY, cbSize, cbSize);
            shapes.setColor(checked ? UiTheme.SELECT_ACCENT : UiTheme.BORDER_SUBTLE);
            shapes.rect(cbX, cbY + cbSize - 1.5f, cbSize, 1.5f);
            shapes.rect(cbX, cbY, cbSize, 1.5f);
            shapes.rect(cbX, cbY, 1.5f, cbSize);
            shapes.rect(cbX + cbSize - 1.5f, cbY, 1.5f, cbSize);
            if (checked) {
                shapes.setColor(UiTheme.SELECT_TEXT);
                shapes.rect(cbX + 5f, cbY + 5f, cbSize - 10f, cbSize - 10f);
            }
        }

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonShape(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                true, decideFocused, ready);
        if (decideFocused && ready) {
            drawSelectionCursor(customBtnGeom[0] + 18f, customBtnGeom[1] + customBtnGeom[3] * 0.5f,
                    MENU_CURSOR_SIZE, CUSTOM_CTA_INK);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        drawCustomShopHeaderAndFooter(x0, y0, panelW, panelH,
                Localization.t("custom.title_customize"), Localization.t("custom.footer_step4"));
        drawCustomShopFlowchartText(x0, y0, panelW, 4,
                customShopCache.effectsBaseVal,
                customShopCache.effectsMatVal,
                customShopCache.effectsComboVal,
                customShopCache.effectsFlowVal);

        smallFont.setColor(UiTheme.TEXT_SECONDARY);
        smallFont.draw(batch, Localization.t("custom.step4_prompt"), x0 + MENU_PAD_X, y0 - 136f);

        if (candCount == 0) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            hudFont.draw(batch, Localization.t("custom.effects_empty"), rowX + 10f, y0 - 190f);
        } else {
            for (int i = 0; i < drawCount; i++) {
                float ry = customEffectRowY(y0, i);
                boolean checked = i < mask.length && mask[i];
                hudFont.setColor(checked ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
                hudFont.draw(batch, customShopCache.effectsCandRowTexts[i],
                        rowX + 36f, ry + CUSTOM_EFFECT_ROW_H - 9f);
                smallFont.setColor(UiTheme.TEXT_META);
                smallFont.draw(batch, customShopCache.effectsCandRowDescs[i],
                        rowX + 36f, ry + 15f);
            }
        }

        // 選択中件数
        smallFont.setColor(ready ? UiTheme.HEAL_TEXT : UiTheme.DANGER_TEXT);
        smallFont.draw(batch, customShopCache.effectsCountText,
                rowX, y0 - panelH + CUSTOM_BUTTON_BOTTOM_GAP + CUSTOM_BUTTON_H + 22f);

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonLabel(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                Localization.t("custom.btn_decide"), true, decideFocused, ready);
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    /** 7. 確認画面（フローチャート非表示・2列ラベル＋値・費用大＋セール時定価取り消し線・魔改造する／ひとつ前に戻る）。 */
    private void drawCustomShopConfirm(float x0, float y0, float panelW, float panelH,
                                       List<Item> items, CustomShopSession session,
                                       FloorEvent floorEvent, int playerGold) {
        CustomShop.Preview prev = session.currentPreview(items, floorEvent);
        if (prev == null) {
            return;
        }
        BitmapFont headingFont = Fonts.font;
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;

        int fee = prev.fee;
        int rawFee = CustomShop.feeFor(prev.base, FloorEvent.NONE);
        boolean isSale = floorEvent == FloorEvent.SALE && rawFee > fee;
        boolean canAfford = playerGold >= fee;

        session.fillSelectedEffects(prev, customConfirmEffectsScratch);
        TextWidthMeasurer headingMeasurer = fontWidthMeasurer(headingFont);
        TextWidthMeasurer listMeasurer = fontWidthMeasurer(hudFont);
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        customShopCache.updateAssets(Localization.getLanguage(), smallFont);
        customShopCache.updateHudFont(hudFont);
        customShopCache.updateHeadingFont(headingFont);
        customShopCache.updateConfirmRows(panelW, prev.base.kind, prev.material.kind,
                prev.sameEquipment, prev.baseEnhance, prev.guaranteedResultEnhance,
                prev.canChooseComboKeepOrReplace, session.replaceCombo(),
                prev.existingComboEffect, prev.candidateComboEffect,
                customConfirmEffectsScratch, listMeasurer);
        customShopCache.updateConfirmCost(fee, rawFee, isSale, playerGold,
                headingMeasurer, smallMeasurer);

        float costDividerY = y0 - 294f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        drawCustomShopPanelFrameShapes(x0, y0, panelW, panelH);
        drawDivider(x0, panelW, costDividerY);

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonShape(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                true, canAfford, canAfford);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        float strikeX = 0f;
        float strikeY = 0f;
        float strikeW = 0f;

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        drawCustomShopHeaderAndFooter(x0, y0, panelW, panelH,
                Localization.t("custom.title_customize"), Localization.t("custom.footer_confirm"));

        float labelX = x0 + MENU_PAD_X + 4f;
        float valueX = x0 + 180f;
        float rowStartY = y0 - 74f;
        float rowStep = 36f;

        for (int i = 0; i < 6; i++) {
            float ry = rowStartY - i * rowStep;
            smallFont.setColor(UiTheme.TEXT_MUTED);
            smallFont.draw(batch, customShopCache.confirmLabels[i], labelX, ry - 4f);
            hudFont.setColor(UiTheme.TEXT_PRIMARY);
            hudFont.draw(batch, customShopCache.confirmValues[i], valueX, ry);
        }

        // 費用セクション（大きく表示、タイムセール時は赤文字＋定価取り消し線）
        float costY = costDividerY - 22f;
        smallFont.setColor(UiTheme.TEXT_MUTED);
        smallFont.draw(batch, customShopCache.confirmFeeLabel, labelX, costY - 8f);

        Color feeColor = !canAfford ? UiTheme.DANGER_TEXT
                : (isSale ? UiTheme.DANGER_TEXT : UiTheme.GOLD_TEXT);
        headingFont.setColor(feeColor);
        headingFont.draw(batch, customShopCache.confirmFeeStr, valueX, costY);
        if (isSale) {
            smallFont.setColor(UiTheme.DANGER_TEXT);
            smallFont.draw(batch, customShopCache.confirmSaleInline,
                    valueX + customShopCache.confirmFeeWidth + 14f, costY - 8f);
            float regY = costY - 38f;
            smallFont.setColor(UiTheme.TEXT_MUTED);
            smallFont.draw(batch, customShopCache.confirmRegText, valueX, regY);
            strikeX = valueX + customShopCache.confirmRegPrefixWidth;
            strikeW = customShopCache.confirmRegPriceWidth;
            strikeY = regY - smallFont.getCapHeight() * 0.42f;
        }
        smallFont.setColor(canAfford ? UiTheme.TEXT_META : UiTheme.DANGER_TEXT);
        smallFont.draw(batch, customShopCache.confirmGoldStr,
                x0 + panelW - MENU_PAD_X - customShopCache.confirmGoldWidth, costY - 8f);

        customSingleButtonBounds(x0, y0, panelW, panelH, customBtnGeom);
        drawCustomShopButtonLabel(customBtnGeom[0], customBtnGeom[1], customBtnGeom[2], customBtnGeom[3],
                Localization.t("custom.btn_do_customize"), true, canAfford, canAfford);

        headingFont.setColor(Color.WHITE);
        hudFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();

        if (isSale && strikeW > 0f) {
            shapes.setProjectionMatrix(camera.combined);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(UiTheme.TEXT_MUTED);
            shapes.rect(strikeX, strikeY, strikeW, 1.5f);
            shapes.end();
        }
    }

    static String formatConsumableEffectLine(int heal, int dopamine) {
        if (heal == 0 && dopamine > 0) {
            return Localization.t("inv.dopamine_only", dopamine);
        }
        String desc = Localization.t("inv.heal", heal);
        if (dopamine > 0) {
            desc += Localization.t("inv.dopamine", dopamine);
        }
        return desc;
    }

    static String shopEntryDescription(ShopMenu.Entry entry) {
        if (entry.isMealService()) {
            return Localization.t(entry.descKey);
        }
        Item.Kind k = entry.itemKind;
        if (k == Item.Kind.POLISHING_AGENT) {
            return Localization.t("inv.polish");
        }
        if (k.type == Item.Type.ARROW) {
            return Localization.t("inv.arrow", k.throwRange);
        }
        return formatConsumableEffectLine(k.heal, k.dopamine);
    }

    /** 案内所メニューのパネル幾何計算（純粋計算、OpenGL非依存。Issue #559 / #717）。
     * 転売ヤー・カスタム屋と同様に画面左スプラッシュ・下部白バーと重ならない右側へ配置する。
     * 戻り値: {左端x, 上端y, 幅, 高さ, 行高}。 */
    static float[] computeInfoDeskMenuGeometry(float camX, float camY, float[] out) {
        float panelW = 360f;
        float lineH = 38f;
        float panelH = 82f + 3 * lineH + 22f;
        float viewLeft = camX - MallScreen.VIEW_W / 2f;
        float viewBottom = camY - MallScreen.VIEW_H / 2f;
        float x0 = viewLeft + MallScreen.VIEW_W - panelW - NPC_MENU_RIGHT_MARGIN;
        float availBottom = viewBottom + NPC_DIALOG_BAR_H + NPC_MENU_BOTTOM_GAP;
        float availTop = viewBottom + MallScreen.VIEW_H - NPC_MENU_TOP_MARGIN;
        float centerY = (availBottom + availTop) * 0.5f;
        float y0 = centerY + panelH * 0.5f;
        if (y0 > availTop) {
            y0 = availTop;
        }
        if (y0 - panelH < availBottom) {
            y0 = availBottom + panelH;
        }
        out[0] = x0;
        out[1] = y0;
        out[2] = panelW;
        out[3] = panelH;
        out[4] = lineH;
        return out;
    }

    /** 案内所メニューのパネル幾何計算（描画とタップ判定で共通。Issue #559 第2弾 / #717）。 */
    float[] infoDeskMenuGeometry() {
        return computeInfoDeskMenuGeometry(camera.position.x, camera.position.y, infoDeskMenuGeom);
    }

    static float infoDeskMenuRowBaseline(float y0, float lineH, int row) {
        return y0 - 86f - row * lineH;
    }

    private final InfoDeskMenuRenderCache infoDeskMenuCache = new InfoDeskMenuRenderCache();
    private final StairsConfirmRenderCache stairsConfirmCache = new StairsConfirmRenderCache();

    /** 案内所メニューの固定ラベル・選択肢配列を言語単位でキャッシュする（Issue #692）。 */
    static final class InfoDeskMenuRenderCache {
        private Localization.Language lang = null;
        String title = "";
        final String[] optionsUnused = new String[3];
        final String[] optionsUsed = new String[3];

        void update(Localization.Language currentLang) {
            if (lang == currentLang) {
                return;
            }
            lang = currentLang;
            title = Localization.t("info_desk.menu_title");
            String info = Localization.t("info_desk.menu_info");
            String cancel = Localization.t("info_desk.menu_cancel");
            optionsUnused[0] = info;
            optionsUnused[1] = Localization.t("info_desk.menu_broadcast");
            optionsUnused[2] = cancel;
            optionsUsed[0] = info;
            optionsUsed[1] = Localization.t("info_desk.menu_broadcast_used");
            optionsUsed[2] = cancel;
        }

        String[] options(boolean broadcastUsed) {
            return broadcastUsed ? optionsUsed : optionsUnused;
        }
    }

    /** 階段確認ダイアログの固定ラベル・選択肢配列を言語単位でキャッシュする（Issue #692）。 */
    static final class StairsConfirmRenderCache {
        private Localization.Language lang = null;
        String title = "";
        final String[] options = new String[2];

        void update(Localization.Language currentLang) {
            if (lang == currentLang) {
                return;
            }
            lang = currentLang;
            title = Localization.t("stairs.confirm");
            options[0] = Localization.t("stairs.yes");
            options[1] = Localization.t("stairs.no");
        }
    }

    /** 案内所メニューダイアログ（Issue #559 第2弾）。
     * 3択（フロアの様子を聞く／館内放送を流す／やめる）を中央パネルに表示する。 */
    void drawInfoDeskMenu(int selectedIndex, boolean broadcastUsed) {
        float[] g = infoDeskMenuGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];

        BitmapFont hudFont = Fonts.hudFont;
        float selBaseline = infoDeskMenuRowBaseline(y0, lineH, selectedIndex);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, y0 - 58f);
        float capH = hudFont.getCapHeight();
        UiTheme.drawSelectionRow(shapes, x0 + 12f,
                selectionRowBottomY(selBaseline, capH, lineH), panelW - 24f, lineH);
        drawSelectionCursor(x0 + MENU_PAD_X, selectionRowCenterY(selBaseline, capH),
                MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        infoDeskMenuCache.update(Localization.getLanguage());
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        hudFont.draw(batch, infoDeskMenuCache.title, x0 + MENU_PAD_X, y0 - 24f);
        String[] options = infoDeskMenuCache.options(broadcastUsed);
        float textX = x0 + MENU_TEXT_X_OFFSET;
        for (int i = 0; i < options.length; i++) {
            float rowY = infoDeskMenuRowBaseline(y0, lineH, i);
            Color c;
            if (i == selectedIndex) {
                c = UiTheme.SELECT_TEXT;
            } else if (i == 1 && broadcastUsed) {
                c = UiTheme.TEXT_MUTED;
            } else {
                c = UiTheme.TEXT_PRIMARY;
            }
            hudFont.setColor(c);
            hudFont.draw(batch, options[i], textX, rowY);
        }
        hudFont.setColor(Color.WHITE);
        batch.end();
    }

    /** 階段確認ダイアログ（2026-12-14決定）。持ち物一覧と同じ様式の
     * 中央パネルに「次の階へ進みますか?」と はい／いいえ を出す。 */
    void drawStairsConfirm(int stairsConfirmIndex) {
        float[] g = stairsConfirmGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        float lineH = g[4];

        BitmapFont hudFont = Fonts.hudFont;
        float selBaseline = stairsConfirmRowBaseline(y0, lineH, stairsConfirmIndex);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        UiTheme.drawPanel(shapes, x0, y0 - panelH, panelW, panelH, UiTheme.PANEL_BG_OVERLAY);
        drawDivider(x0, panelW, y0 - 58f);
        // 選んでいる項目のハイライト＋▶カーソル（Issue #182 / #453 / #500）。
        float capH = hudFont.getCapHeight();
        UiTheme.drawSelectionRow(shapes, x0 + 12f,
                selectionRowBottomY(selBaseline, capH, lineH), panelW - 24f, lineH);
        drawSelectionCursor(x0 + MENU_PAD_X, selectionRowCenterY(selBaseline, capH),
                MENU_CURSOR_SIZE, UiTheme.SELECT_TEXT);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        stairsConfirmCache.update(Localization.getLanguage());
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        hudFont.draw(batch, stairsConfirmCache.title, x0 + MENU_PAD_X, y0 - 24f);
        String[] options = stairsConfirmCache.options;
        float textX = x0 + MENU_TEXT_X_OFFSET;
        for (int i = 0; i < options.length; i++) {
            float rowY = stairsConfirmRowBaseline(y0, lineH, i);
            hudFont.setColor(i == stairsConfirmIndex ? UiTheme.SELECT_TEXT : UiTheme.TEXT_PRIMARY);
            hudFont.draw(batch, options[i], textX, rowY);
        }
        hudFont.setColor(Color.WHITE);
        batch.end();
    }

    /**
     * ゲームオーバー画面（Issue #289）。
     * 完全ブラックアウト上に、赤系・字間広めの「ゲームオーバー」＋赤いグラデーションライン、
     * 戦績4項目（到達フロア／ターン／討伐数／所持金）の横並び表示、
     * 該当がある場合のみ「今回の挑戦で得たもの」、下部に「ボタンでタイトルへ」を描く。
     */
    void drawGameOver(int floorNumber, int turn, int defeats, int playerGold,
                      RunRecord runRecord, float elapsed) {
        drawGameOver(floorNumber, turn, defeats, playerGold, runRecord, elapsed,
                GameOverCause.UNKNOWN, "", 0);
    }

    /** ゲームオーバー画面（死因表示付き、Issue #289 / #710）。 */
    void drawGameOver(int floorNumber, int turn, int defeats, int playerGold,
                      RunRecord runRecord, float elapsed,
                      GameOverCause cause, String causeSource, int causeDamage) {
        float cx = camera.position.x;
        float cy = camera.position.y;
        float contentAlpha = gameOverContentAlpha(elapsed);
        float promptAlpha = gameOverPromptAlpha(elapsed);

        // 完全ブラックアウト（念のため画面全体を純黒で塗りつぶす）
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 1f);
        shapes.rect(cx - MallScreen.VIEW_W / 2f, cy - MallScreen.VIEW_H / 2f,
                MallScreen.VIEW_W, MallScreen.VIEW_H);
        shapes.end();

        // タイトル直下の赤いグラデーションライン（中央最大・左右端で0へ減衰）
        float titleCenterY = cy + GAME_OVER_TITLE_OFFSET_Y;
        float lineY = titleCenterY - GAME_OVER_LINE_GAP_BELOW_TITLE;
        if (contentAlpha > 0.001f) {
            float lineHalfW = GAME_OVER_LINE_WIDTH * 0.5f;
            float lineLeftX = cx - lineHalfW;
            float segW = GAME_OVER_LINE_WIDTH / GAME_OVER_LINE_SEGMENTS;
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.setProjectionMatrix(camera.combined);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            for (int i = 0; i < GAME_OVER_LINE_SEGMENTS; i++) {
                float u0 = ((float) i / GAME_OVER_LINE_SEGMENTS) * 2f - 1f;
                float u1 = ((float) (i + 1) / GAME_OVER_LINE_SEGMENTS) * 2f - 1f;
                float a0 = centerLineGradientAlpha(u0) * GAME_OVER_LINE_MAX_ALPHA * contentAlpha;
                float a1 = centerLineGradientAlpha(u1) * GAME_OVER_LINE_MAX_ALPHA * contentAlpha;
                centerLineLeft.set(GAME_OVER_LINE_R, GAME_OVER_LINE_G, GAME_OVER_LINE_B, a0);
                centerLineRight.set(GAME_OVER_LINE_R, GAME_OVER_LINE_G, GAME_OVER_LINE_B, a1);
                shapes.rect(lineLeftX + i * segW, lineY - GAME_OVER_LINE_HEIGHT * 0.5f,
                        segW, GAME_OVER_LINE_HEIGHT,
                        centerLineLeft, centerLineRight, centerLineRight, centerLineLeft);
            }
            shapes.end();
            Gdx.gl.glDisable(GL20.GL_BLEND);
        }

        BitmapFont titleFont = Fonts.font;
        BitmapFont hudFont = Fonts.hudFont;
        BitmapFont labelFont = Fonts.hudSmallFont;
        float baseTitleScaleX = titleFont.getData().scaleX;
        float baseTitleScaleY = titleFont.getData().scaleY;
        float baseHudScaleX = hudFont.getData().scaleX;
        float baseHudScaleY = hudFont.getData().scaleY;
        float baseLabelScaleX = labelFont.getData().scaleX;
        float baseLabelScaleY = labelFont.getData().scaleY;
        gameOverCache.updateAssets(
                Localization.getLanguage(),
                titleFont, baseTitleScaleX, baseTitleScaleY,
                hudFont, baseHudScaleX, baseHudScaleY,
                labelFont, baseLabelScaleX, baseLabelScaleY);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        if (contentAlpha > 0.001f) {
            // 1. 「ゲームオーバー」大・字間広め・赤系（font32 の整数2倍でガタつき防止 / Issue #668）
            try {
                titleFont.getData().setScale(
                        baseTitleScaleX * GAME_OVER_TITLE_SCALE,
                        baseTitleScaleY * GAME_OVER_TITLE_SCALE);
                gameOverCache.updateTitle((t, out) -> {
                    layout.setText(titleFont, t);
                    out[0] = layout.height;
                    out[1] = measureTrackedTextWidth(titleFont, t, GAME_OVER_TITLE_LETTER_SPACING);
                });
                float titleX = cx - gameOverCache.titleTrackedWidth * 0.5f;
                float titleY = titleCenterY + gameOverCache.titleHeight;
                titleFont.setColor(GAME_OVER_TITLE_R, GAME_OVER_TITLE_G, GAME_OVER_TITLE_B, contentAlpha);
                drawTrackedText(titleFont, gameOverCache.titleText, titleX, titleY, GAME_OVER_TITLE_LETTER_SPACING);
            } finally {
                titleFont.getData().setScale(baseTitleScaleX, baseTitleScaleY);
                titleFont.setColor(Color.WHITE);
            }

            // 1.5. 死因表示（赤いライン直下・戦績4項目の上、Issue #710）
            try {
                hudFont.getData().setScale(
                        baseHudScaleX * GAME_OVER_CAUSE_SCALE,
                        baseHudScaleY * GAME_OVER_CAUSE_SCALE);
                gameOverCache.updateCause(cause, causeSource, causeDamage, fontWidthMeasurer(hudFont));
                hudFont.setColor(UiTheme.TEXT_SECONDARY.r, UiTheme.TEXT_SECONDARY.g,
                        UiTheme.TEXT_SECONDARY.b, contentAlpha);
                hudFont.draw(batch, gameOverCache.causeText,
                        cx - gameOverCache.causeWidth * 0.5f, cy + GAME_OVER_CAUSE_OFFSET_Y);
            } finally {
                hudFont.getData().setScale(baseHudScaleX, baseHudScaleY);
                hudFont.setColor(Color.WHITE);
            }

            // 2. 戦績4項目を横並び表示（到達フロア / ターン / 討伐数 / 所持金）
            try {
                TextWidthMeasurer labelMeasurer = fontWidthMeasurer(labelFont);
                gameOverCache.updateStatsLabels(labelMeasurer);

                hudFont.getData().setScale(
                        baseHudScaleX * GAME_OVER_STAT_VALUE_SCALE,
                        baseHudScaleY * GAME_OVER_STAT_VALUE_SCALE);
                TextWidthMeasurer statValueMeasurer = fontWidthMeasurer(hudFont);
                gameOverCache.updateStatsValues(floorNumber, turn, defeats, playerGold, statValueMeasurer);

                float statsLeftX = cx - GAME_OVER_STATS_WIDTH * 0.5f;
                float colW = GAME_OVER_STATS_WIDTH / gameOverCache.statLabels.length;
                float labelY = cy + GAME_OVER_STATS_OFFSET_Y;
                float valueY = labelY - GAME_OVER_STAT_LABEL_VALUE_GAP;
                for (int i = 0; i < gameOverCache.statLabels.length; i++) {
                    float colCx = statsLeftX + colW * (i + 0.5f);
                    labelFont.setColor(UiTheme.TEXT_MUTED.r, UiTheme.TEXT_MUTED.g,
                            UiTheme.TEXT_MUTED.b, contentAlpha);
                    labelFont.draw(batch, gameOverCache.statLabels[i],
                            colCx - gameOverCache.statLabelWidths[i] * 0.5f, labelY);

                    Color valColor = (i == 3) ? UiTheme.GOLD_TEXT : UiTheme.TEXT_PRIMARY;
                    hudFont.setColor(valColor.r, valColor.g, valColor.b, contentAlpha);
                    hudFont.draw(batch, gameOverCache.statValues[i],
                            colCx - gameOverCache.statValueWidths[i] * 0.5f, valueY);
                }

                // 3. 「今回の挑戦で得たもの」（該当行が1つ以上あるときのみ表示）
                TextWidthMeasurer headerMeasurer = s -> {
                    float prevSX = hudFont.getData().scaleX;
                    float prevSY = hudFont.getData().scaleY;
                    hudFont.getData().setScale(
                            baseHudScaleX * GAME_OVER_GAINED_HEADER_SCALE,
                            baseHudScaleY * GAME_OVER_GAINED_HEADER_SCALE);
                    try {
                        layout.setText(hudFont, s);
                        return layout.width;
                    } finally {
                        hudFont.getData().setScale(prevSX, prevSY);
                    }
                };
                TextWidthMeasurer rowMeasurer = s -> {
                    float prevSX = hudFont.getData().scaleX;
                    float prevSY = hudFont.getData().scaleY;
                    hudFont.getData().setScale(
                            baseHudScaleX * GAME_OVER_GAINED_ROW_SCALE,
                            baseHudScaleY * GAME_OVER_GAINED_ROW_SCALE);
                    try {
                        layout.setText(hudFont, s);
                        return layout.width;
                    } finally {
                        hudFont.getData().setScale(prevSX, prevSY);
                    }
                };
                gameOverCache.updateGained(runRecord, headerMeasurer, rowMeasurer);

                if (gameOverCache.gainedRowCount > 0) {
                    float headerY = cy + GAME_OVER_GAINED_OFFSET_Y;
                    hudFont.getData().setScale(
                            baseHudScaleX * GAME_OVER_GAINED_HEADER_SCALE,
                            baseHudScaleY * GAME_OVER_GAINED_HEADER_SCALE);
                    hudFont.setColor(UiTheme.GOLD_TEXT.r, UiTheme.GOLD_TEXT.g,
                            UiTheme.GOLD_TEXT.b, contentAlpha);
                    hudFont.draw(batch, gameOverCache.gainedHeader,
                            cx - gameOverCache.gainedHeaderWidth * 0.5f, headerY);

                    hudFont.getData().setScale(
                            baseHudScaleX * GAME_OVER_GAINED_ROW_SCALE,
                            baseHudScaleY * GAME_OVER_GAINED_ROW_SCALE);
                    float rowY = headerY - GAME_OVER_GAINED_HEADER_GAP;
                    for (int i = 0; i < gameOverCache.gainedRowCount; i++) {
                        float startX = cx - gameOverCache.gainedTotalWidths[i] * 0.5f;
                        hudFont.setColor(UiTheme.TEXT_META.r, UiTheme.TEXT_META.g,
                                UiTheme.TEXT_META.b, contentAlpha);
                        hudFont.draw(batch, gameOverCache.gainedPrefixes[i], startX, rowY);
                        hudFont.setColor(UiTheme.TEXT_SECONDARY.r, UiTheme.TEXT_SECONDARY.g,
                                UiTheme.TEXT_SECONDARY.b, contentAlpha);
                        hudFont.draw(batch, gameOverCache.gainedValues[i],
                                startX + gameOverCache.gainedPrefixWidths[i], rowY);
                        rowY -= GAME_OVER_GAINED_ROW_PITCH;
                    }
                }
            } finally {
                labelFont.setColor(Color.WHITE);
                hudFont.getData().setScale(baseHudScaleX, baseHudScaleY);
                hudFont.setColor(Color.WHITE);
            }
        }

        // 4. 下部「ボタンでタイトルへ」
        if (promptAlpha > 0.001f) {
            try {
                hudFont.getData().setScale(
                        baseHudScaleX * GAME_OVER_PROMPT_SCALE,
                        baseHudScaleY * GAME_OVER_PROMPT_SCALE);
                gameOverCache.updatePrompt(fontWidthMeasurer(hudFont));
                hudFont.setColor(UiTheme.TEXT_HEADER_INFO.r, UiTheme.TEXT_HEADER_INFO.g,
                        UiTheme.TEXT_HEADER_INFO.b, promptAlpha);
                hudFont.draw(batch, gameOverCache.promptText,
                        cx - gameOverCache.promptWidth * 0.5f, cy + GAME_OVER_PROMPT_OFFSET_Y);
            } finally {
                hudFont.getData().setScale(baseHudScaleX, baseHudScaleY);
                hudFont.setColor(Color.WHITE);
            }
        }
        batch.end();
    }

    /** ミニマップ：半透明オーバーレイ表示（全体図／右の闇のミニマップ）。通った道だけ表示する。 */
    void drawMinimap(Floor floor, int minimapMode, float compactCell,
                     int playerX, int playerY, List<Enemy> enemies,
                     EnemyVisibility visibility) {
        drawMinimap(floor, minimapMode, compactCell, playerX, playerY, enemies, visibility, null, null);
    }

    void drawMinimap(Floor floor, int minimapMode, float compactCell,
                     int playerX, int playerY, List<Enemy> enemies,
                     EnemyVisibility visibility, List<DepositNpc.FloorNpc> floorNpcs,
                     Texture whitePixel) {
        if (whitePixel == null) {
            return;
        }
        boolean fullOverlay = (minimapMode == 1);
        float topY = camera.position.y + MallScreen.VIEW_H / 2f;
        float cell;
        float mapW;
        float mapH;
        float ox;
        float oy;
        if (fullOverlay) {
            // モード1：全体図オーバーレイ（ダンジョン領域の中央に広く半透明表示し、
            // 後ろのゲーム画面が透けて見えるようにする）
            float maxW = MallScreen.DUNGEON_COLS * MallScreen.TILE - 64f;
            float maxH = MallScreen.DUNGEON_ROWS * MallScreen.TILE - 48f;
            cell = (float) Math.floor(Math.min(maxW / floor.w, maxH / floor.h));
            if (cell < 8f) {
                cell = 8f;
            }
            mapW = floor.w * cell;
            mapH = floor.h * cell;
            ox = camera.position.x - mapW / 2f;
            oy = camera.position.y - mapH / 2f;
        } else {
            // モード2：右の闇のミニマップ（右上にコンパクトに表示。ラベルなし）
            cell = compactCell;
            mapW = floor.w * cell;
            mapH = floor.h * cell;
            ox = camera.position.x + MallScreen.VIEW_W / 2f - mapW - 12;
            oy = topY - 12 - mapH;
        }

        float bgAlpha = fullOverlay ? 0.25f : 0.38f;
        float borderAlpha = fullOverlay ? 0.35f : 0.45f;
        float markerAlpha = fullOverlay ? 0.90f : 0.92f;

        // 静的レイヤー（探索済み地形・壁・ドア・ギミック・滑る床）はキャッシュテクスチャを1ドローコールで描く（Issue #305）。
        Texture staticTex = ensureMinimapStaticTexture(floor, fullOverlay);
        // 背景・枠・静的レイヤー・動的マーカーを whitePixel で単一の SpriteBatch パスに統合し、
        // 毎フレーム2回の ShapeRenderer 切替を削減する（Issue #431）。
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        float borderT = UiTheme.BORDER_HAIRLINE;
        batch.setColor(UiTheme.PANEL_BG.r, UiTheme.PANEL_BG.g, UiTheme.PANEL_BG.b, bgAlpha);
        batch.draw(whitePixel, ox - 6, oy - 6, mapW + 12, mapH + 12);
        batch.setColor(UiTheme.BORDER_SUBTLE.r, UiTheme.BORDER_SUBTLE.g, UiTheme.BORDER_SUBTLE.b, borderAlpha);
        batch.draw(whitePixel, ox - 6, oy + mapH + 6 - borderT, mapW + 12, borderT);
        batch.draw(whitePixel, ox - 6, oy - 6, mapW + 12, borderT);
        batch.draw(whitePixel, ox - 6, oy - 6, borderT, mapH + 12);
        batch.draw(whitePixel, ox + mapW + 6 - borderT, oy - 6, borderT, mapH + 12);

        boolean blackout = (floor.event == FloorEvent.BLACKOUT);
        int blackoutRadius = FloorEvent.BLACKOUT_MINIMAP_RADIUS_TILES;
        int blackoutX0 = Math.max(0, playerX - blackoutRadius);
        int blackoutY0 = Math.max(0, playerY - blackoutRadius);
        int blackoutX1 = Math.min(floor.w - 1, playerX + blackoutRadius);
        int blackoutY1 = Math.min(floor.h - 1, playerY + blackoutRadius);

        batch.setColor(Color.WHITE);
        if (blackout) {
            // 停電フロアでは静的キャッシュを壊さずに主人公周囲の矩形だけを切り出して描く（Issue #545）。
            int srcW = blackoutX1 - blackoutX0 + 1;
            int srcH = blackoutY1 - blackoutY0 + 1;
            if (srcW > 0 && srcH > 0) {
                float drawX = ox + blackoutX0 * cell;
                float drawY = oy + (floor.h - 1 - blackoutY1) * cell;
                batch.draw(staticTex, drawX, drawY, srcW * cell, srcH * cell,
                        blackoutX0, blackoutY0, srcW, srcH, false, false);
            }
        } else {
            batch.draw(staticTex, ox, oy, mapW, mapH);
        }

        // 探索済み範囲のエスカレーター（2か所統一、Issue #455）・施設を分かりやすいマーカーで表示する
        if (floor.visited[floor.stairX][floor.stairY]
                && (!blackout || FloorEvent.isWithinBlackoutMinimapRadius(playerX, playerY, floor.stairX, floor.stairY))) {
            float mx = ox + floor.stairX * cell;
            float my = oy + (floor.h - 1 - floor.stairY) * cell;
            batch.setColor(1f, 1f, 1f, markerAlpha);
            batch.draw(whitePixel, mx - 1.5f, my - 1.5f, cell + 3, cell + 3);
            batch.setColor(0.2f, 0.9f, 0.35f, markerAlpha);
            batch.draw(whitePixel, mx - 0.5f, my - 0.5f, cell + 1, cell + 1);
        }
        if (floor.visited[floor.escX][floor.escY]
                && (!blackout || FloorEvent.isWithinBlackoutMinimapRadius(playerX, playerY, floor.escX, floor.escY))) {
            float mx = ox + floor.escX * cell;
            float my = oy + (floor.h - 1 - floor.escY) * cell;
            batch.setColor(1f, 1f, 1f, markerAlpha);
            batch.draw(whitePixel, mx - 1.5f, my - 1.5f, cell + 3, cell + 3);
            batch.setColor(0.2f, 0.9f, 0.35f, markerAlpha);
            batch.draw(whitePixel, mx - 0.5f, my - 0.5f, cell + 1, cell + 1);
        }
        // 施設：いずれかのタイルが探索済みの場合、中心にオレンジのマーカーを表示する（発見判定はキャッシュ、停電クリップは毎フレーム維持）
        for (int i = 0; i < floor.facilities.size(); i++) {
            boolean discovered = minimapFacilityDiscoveredCache != null
                    && i < minimapFacilityCacheCount
                    && minimapFacilityDiscoveredCache[i];
            if (!discovered) {
                continue;
            }
            FacilityPlacement fp = floor.facilities.get(i);
            float cx = (fp.x0 + fp.x1) / 2f;
            float cy = (fp.y0 + fp.y1) / 2f;
            if (blackout && (Math.abs(cx - playerX) > blackoutRadius || Math.abs(cy - playerY) > blackoutRadius)) {
                continue;
            }
            float mx = ox + cx * cell;
            float my = oy + (floor.h - 1 - cy) * cell;
            batch.setColor(1f, 0.6f, 0.1f, markerAlpha);
            batch.draw(whitePixel, mx - 1f, my - 1f, cell + 2, cell + 2);
        }
        // プレイヤー：白い外枠＋金色で現在地を一目で分かるようにする
        float px = ox + playerX * cell;
        float py = oy + (floor.h - 1 - playerY) * cell;
        batch.setColor(1f, 1f, 1f, 0.95f);
        batch.draw(whitePixel, px - 2f, py - 2f, cell + 4f, cell + 4f);
        batch.setColor(1f, 0.85f, 0.15f, 0.95f);
        batch.draw(whitePixel, px - 1f, py - 1f, cell + 2f, cell + 2f);

        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            boolean stolenHighlight = e.isThief() && e.hasStolenItems();
            int tileW = e.tileWidth();
            int tileH = e.tileHeight();
            if (!stolenHighlight) {
                if (!visibility.isVisible(e)) {
                    continue;
                }
                if (blackout && !FloorEvent.isAnyTileWithinBlackoutMinimapRadius(
                        playerX, playerY, e.x, e.y, tileW, tileH)) {
                    continue;
                }
            }
            if (stolenHighlight) {
                float ex = ox + e.x * cell;
                float ey = oy + (floor.h - e.y - tileH) * cell;
                // 盗品所持中の盗み敵は視界外でも専用色（赤橙枠＋明るい金色）で表示する（Issue #180）。
                batch.setColor(1f, 0.3f, 0.1f, markerAlpha);
                batch.draw(whitePixel, ex - 2f, ey - 2f, cell + 3f, cell + 3f);
                batch.setColor(1f, 0.92f, 0.15f, markerAlpha);
                batch.draw(whitePixel, ex - 1f, ey - 1f, cell + 1f, cell + 1f);
            } else {
                int drawTileX0 = blackout ? Math.max(e.x, blackoutX0) : e.x;
                int drawTileY0 = blackout ? Math.max(e.y, blackoutY0) : e.y;
                int drawTileX1 = blackout ? Math.min(e.x + tileW - 1, blackoutX1) : (e.x + tileW - 1);
                int drawTileY1 = blackout ? Math.min(e.y + tileH - 1, blackoutY1) : (e.y + tileH - 1);
                int drawW = drawTileX1 - drawTileX0 + 1;
                int drawH = drawTileY1 - drawTileY0 + 1;
                if (drawW <= 0 || drawH <= 0) {
                    continue;
                }
                float ex = ox + drawTileX0 * cell;
                float ey = oy + (floor.h - 1 - drawTileY1) * cell;
                if (e.isBoss) {
                    batch.setColor(1f, 0.85f, 0.2f, markerAlpha);
                } else {
                    batch.setColor(1f, 0.25f, 0.25f, markerAlpha);
                }
                // 巨大ボスは2×2分を塗る（停電時は可視矩形内へクリップ、Issue #553）。
                batch.draw(whitePixel, ex - 1, ey - 1,
                        cell * drawW + 1, cell * drawH + 1);
            }
        }
        if (floorNpcs != null) {
            for (int i = 0; i < floorNpcs.size(); i++) {
                DepositNpc.FloorNpc npc = floorNpcs.get(i);
                if (!floor.inBounds(npc.x, npc.y) || !floor.visited[npc.x][npc.y]) {
                    continue;
                }
                if (blackout && !FloorEvent.isWithinBlackoutMinimapRadius(playerX, playerY, npc.x, npc.y)) {
                    continue;
                }
                float nx = ox + npc.x * cell;
                float ny = oy + (floor.h - 1 - npc.y) * cell;
                if (npc.returning) {
                    batch.setColor(1f, 1f, 1f, 0.95f);
                    batch.draw(whitePixel, nx - 2f, ny - 2f, cell + 4f, cell + 4f);
                }
                batch.setColor(npc.kind.r, npc.kind.g, npc.kind.b, markerAlpha);
                batch.draw(whitePixel, nx - 1f, ny - 1f, cell + 2f, cell + 2f);
            }
        }
        batch.setColor(Color.WHITE);
        batch.end();
    }

    /**
     * ミニマップ静的レイヤーの1タイル分の描画色（RGBA8888）を返す（未探索は 0）。
     * {@link Floor#gimmickAt(int, int)} の二重呼び出しを避け、単体テストからも直接検証可能にする（Issue #305）。
     */
    static int minimapTileRgba(Floor floor, int x, int y, boolean fullOverlay) {
        if (!floor.visited[x][y]) {
            return 0;
        }
        float floorAlpha = fullOverlay ? 0.42f : 0.50f;
        float wallAlpha = fullOverlay ? 0.55f : 0.60f;
        float objAlpha = fullOverlay ? 0.50f : 0.55f;
        float markerAlpha = fullOverlay ? 0.90f : 0.92f;
        Floor.Tile t = floor.tiles[x][y];
        if (t == Floor.Tile.ESCALATOR || t == Floor.Tile.STAIRS) {
            // Issue #455: 次階への出口（エスカレーター2か所）は同一色で統一
            return Color.rgba8888(0.2f, 0.9f, 0.35f, markerAlpha);
        }
        if (floor.isSealedBossDoor(x, y)) {
            // Issue #800 / #801：封鎖・施錠中のボス部屋の扉は赤系で示す。
            return Color.rgba8888(0.85f, 0.30f, 0.30f, 0.90f);
        }
        if (t == Floor.Tile.WALL) {
            return Color.rgba8888(0.45f, 0.42f, 0.58f, wallAlpha);
        }
        if (floor.doors[x][y]) {
            return Color.rgba8888(1f, 0.8f, 0.2f, 0.85f);
        }
        Floor.Gimmick gimmick = floor.gimmickAt(x, y);
        if (gimmick != null) {
            float[] gc = MallScreen.gimmickColor(gimmick);
            return Color.rgba8888(gc[0], gc[1], gc[2], markerAlpha);
        }
        if (floor.slippery[x][y]) {
            return Color.rgba8888(0.45f, 0.85f, 1f, 0.55f);
        }
        if (floor.isWalkable(x, y)) {
            return Color.rgba8888(0.78f, 0.86f, 0.96f, floorAlpha);
        }
        return Color.rgba8888(0.6f, 0.55f, 0.45f, objAlpha);
    }

    /**
     * ミニマップ静的タイル色のキャッシュ配列を最新状態と同期し、1タイルでも変化があれば {@code true} を返す。
     * {@code pixmap} が非 null の場合は変化のあったピクセルのみ上書きする（Issue #305）。
     */
    static boolean syncMinimapRgbaBuffer(Floor floor, boolean fullOverlay,
                                         int[] cache, Pixmap pixmap, boolean forceFull) {
        boolean dirty = false;
        int w = floor.w;
        int h = floor.h;
        for (int y = 0; y < h; y++) {
            int rowOffset = y * w;
            for (int x = 0; x < w; x++) {
                int rgba = minimapTileRgba(floor, x, y, fullOverlay);
                int idx = rowOffset + x;
                if (forceFull || cache[idx] != rgba) {
                    cache[idx] = rgba;
                    if (pixmap != null) {
                        pixmap.drawPixel(x, y, rgba);
                    }
                    dirty = true;
                }
            }
        }
        return dirty;
    }

    /**
     * ミニマップ静的キャッシュ用の managed {@link TextureData} を生成する（Issue #357）。
     * {@code disposePixmap = false} により差分更新用の常駐 {@code minimapPixmap} を保持しつつ、
     * Android の GL コンテキスト復帰時に最新の探索済み地形が自動再アップロードされるようにする。
     */
    static TextureData createMinimapTextureData(Pixmap pixmap) {
        return new PixmapTextureData(pixmap, null, false, false, true);
    }

    /**
     * ミニマップ静的キャッシュを再走査なしで再利用できるか判定する（Issue #608）。
     * フロア参照・表示モード・バージョン・サイズがいずれか異なれば再同期が必要。
     */
    static boolean isMinimapCacheHit(Floor cachedFloor, boolean cachedFullOverlay, int cachedVersion,
                                     int cachedW, int cachedH, Floor floor, boolean fullOverlay) {
        return cachedFloor == floor
                && cachedFullOverlay == fullOverlay
                && cachedVersion == floor.minimapVersion()
                && cachedW == floor.w
                && cachedH == floor.h;
    }

    /** 施設ごとの発見済みフラグを {@code out} へ書き込む（Issue #608）。 */
    static void syncFacilityDiscoveredCache(Floor floor, boolean[] out) {
        int count = floor.facilities.size();
        for (int i = 0; i < count; i++) {
            FacilityPlacement fp = floor.facilities.get(i);
            boolean discovered = false;
            for (int x = fp.x0; x <= fp.x1 && !discovered; x++) {
                for (int y = fp.y0; y <= fp.y1; y++) {
                    if (floor.visited[x][y]) {
                        discovered = true;
                        break;
                    }
                }
            }
            out[i] = discovered;
        }
    }

    private void updateMinimapCacheMeta(Floor floor, boolean fullOverlay) {
        minimapCacheFloor = floor;
        minimapCacheFullOverlay = fullOverlay;
        minimapCacheVersion = floor.minimapVersion();
        int count = floor.facilities.size();
        if (minimapFacilityDiscoveredCache == null || minimapFacilityDiscoveredCache.length < count) {
            minimapFacilityDiscoveredCache = new boolean[count];
        }
        syncFacilityDiscoveredCache(floor, minimapFacilityDiscoveredCache);
        minimapFacilityCacheCount = count;
    }

    /** ミニマップ静的レイヤーのキャッシュテクスチャを返し、変化時のみ再走査・差分があるときのみ GPU へ再転送する（Issue #305 / #357 / #608）。 */
    private Texture ensureMinimapStaticTexture(Floor floor, boolean fullOverlay) {
        boolean recreate = (minimapTexture == null || minimapPixmap == null
                || minimapTileRgbaCache == null
                || minimapCacheW != floor.w || minimapCacheH != floor.h);
        if (recreate) {
            disposeMinimapCache();
            minimapCacheW = floor.w;
            minimapCacheH = floor.h;
            minimapTileRgbaCache = new int[floor.w * floor.h];
            minimapPixmap = new Pixmap(floor.w, floor.h, Pixmap.Format.RGBA8888);
            minimapPixmap.setBlending(Pixmap.Blending.None);
            syncMinimapRgbaBuffer(floor, fullOverlay, minimapTileRgbaCache, minimapPixmap, true);
            updateMinimapCacheMeta(floor, fullOverlay);
            minimapTexture = new Texture(createMinimapTextureData(minimapPixmap));
            minimapTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            return minimapTexture;
        }
        if (isMinimapCacheHit(minimapCacheFloor, minimapCacheFullOverlay, minimapCacheVersion,
                minimapCacheW, minimapCacheH, floor, fullOverlay)) {
            return minimapTexture;
        }
        boolean bufferDirty = syncMinimapRgbaBuffer(floor, fullOverlay, minimapTileRgbaCache, minimapPixmap, false);
        updateMinimapCacheMeta(floor, fullOverlay);
        if (bufferDirty) {
            // managed Texture への Texture#draw(Pixmap, int, int) は LibGDX が GdxRuntimeException を投げるため、
            // 同一の PixmapTextureData で load() を呼んで最新 Pixmap を既存 GL ハンドルへ再転送する（Issue #357）。
            minimapTexture.load(minimapTexture.getTextureData());
        }
        return minimapTexture;
    }

    /**
     * フロア移動・施設入室時の中央テキスト表示（Issue #147 / #287：案A・枠なし）。
     * 枠・背景ボックスを廃し、上段にフロア数（大きく字間広め）、間に細い金色グラデーションライン、
     * 下段にフロア名／施設名（小さめ金色系）を影付きで描く。入力を妨げず自動でフェードアウトする。
     */
    void drawCenterBanner(NotificationBanner banner) {
        if (banner == null || !banner.isCenterActive()) {
            return;
        }
        float alpha = banner.centerAlpha();
        if (alpha <= 0.001f) {
            return;
        }
        String title = banner.centerTitle();
        String subtitle = banner.centerSubtitle();
        boolean hasSubtitle = subtitle != null && !subtitle.isEmpty();

        float cx = camera.position.x;
        float cy = camera.position.y + CENTER_BANNER_OFFSET_Y;

        if (hasSubtitle) {
            float lineHalfW = CENTER_LINE_WIDTH * 0.5f;
            float lineLeftX = cx - lineHalfW;
            float lineY = cy - CENTER_LINE_HEIGHT * 0.5f;
            float segW = CENTER_LINE_WIDTH / CENTER_LINE_SEGMENTS;
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.setProjectionMatrix(camera.combined);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            for (int i = 0; i < CENTER_LINE_SEGMENTS; i++) {
                float u0 = ((float) i / CENTER_LINE_SEGMENTS) * 2f - 1f;
                float u1 = ((float) (i + 1) / CENTER_LINE_SEGMENTS) * 2f - 1f;
                float a0 = centerLineGradientAlpha(u0) * CENTER_LINE_MAX_ALPHA * alpha;
                float a1 = centerLineGradientAlpha(u1) * CENTER_LINE_MAX_ALPHA * alpha;
                centerLineLeft.set(CENTER_LINE_R, CENTER_LINE_G, CENTER_LINE_B, a0);
                centerLineRight.set(CENTER_LINE_R, CENTER_LINE_G, CENTER_LINE_B, a1);
                shapes.rect(lineLeftX + i * segW, lineY, segW, CENTER_LINE_HEIGHT,
                        centerLineLeft, centerLineRight, centerLineRight, centerLineLeft);
            }
            shapes.end();
            Gdx.gl.glDisable(GL20.GL_BLEND);
        }

        BitmapFont titleFont = Fonts.font;
        BitmapFont subFont = Fonts.hudFont;
        float origTitleScaleX = titleFont.getData().scaleX;
        float origTitleScaleY = titleFont.getData().scaleY;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        try {
            titleFont.getData().setScale(
                    origTitleScaleX * CENTER_TITLE_SCALE,
                    origTitleScaleY * CENTER_TITLE_SCALE);
            centerBannerCache.updateTitle(titleFont, origTitleScaleX, origTitleScaleY, title,
                    (t, out) -> {
                        layout.setText(titleFont, t);
                        out[0] = layout.height;
                        out[1] = measureTrackedTextWidth(titleFont, t, CENTER_TITLE_LETTER_SPACING);
                    });
            float titleH = centerBannerCache.titleHeight;
            float trackedW = centerBannerCache.trackedTitleWidth;
            float titleX = cx - trackedW * 0.5f;
            float titleY = hasSubtitle
                    ? cy + CENTER_TITLE_GAP_ABOVE_LINE + titleH
                    : cy + titleH * 0.5f;
            titleFont.setColor(0f, 0f, 0f, CENTER_SHADOW_ALPHA * alpha);
            drawTrackedText(titleFont, title,
                    titleX + CENTER_SHADOW_OFFSET_X, titleY - CENTER_SHADOW_OFFSET_Y,
                    CENTER_TITLE_LETTER_SPACING);
            titleFont.setColor(CENTER_TITLE_R, CENTER_TITLE_G, CENTER_TITLE_B, alpha);
            drawTrackedText(titleFont, title, titleX, titleY, CENTER_TITLE_LETTER_SPACING);
        } finally {
            titleFont.getData().setScale(origTitleScaleX, origTitleScaleY);
            titleFont.setColor(Color.WHITE);
        }
        if (hasSubtitle) {
            float origSubScaleX = subFont.getData().scaleX;
            float origSubScaleY = subFont.getData().scaleY;
            try {
                subFont.getData().setScale(
                        origSubScaleX * CENTER_SUBTITLE_SCALE,
                        origSubScaleY * CENTER_SUBTITLE_SCALE);
                centerBannerCache.updateSubtitle(subFont, origSubScaleX, origSubScaleY, subtitle,
                        s -> {
                            layout.setText(subFont, s);
                            return layout.width;
                        });
                float subX = cx - centerBannerCache.subtitleWidth * 0.5f;
                float subY = cy - CENTER_SUBTITLE_GAP_BELOW_LINE;
                subFont.setColor(0f, 0f, 0f, CENTER_SUBTITLE_SHADOW_ALPHA * alpha);
                subFont.draw(batch, subtitle,
                        subX + CENTER_SUBTITLE_SHADOW_OFFSET_X,
                        subY - CENTER_SUBTITLE_SHADOW_OFFSET_Y);
                subFont.setColor(CENTER_SUBTITLE_R, CENTER_SUBTITLE_G, CENTER_SUBTITLE_B, alpha);
                subFont.draw(batch, subtitle, subX, subY);
            } finally {
                subFont.getData().setScale(origSubScaleX, origSubScaleY);
                subFont.setColor(Color.WHITE);
            }
        }
        batch.end();
    }

    /** 字間（letterSpacing）を適用した文字列の描画幅をグリフ送り幅から計算する（0アロケーション、GWT互換）。 */
    private float measureTrackedTextWidth(BitmapFont font, String text, float letterSpacing) {
        if (text == null || text.isEmpty()) {
            return 0f;
        }
        BitmapFont.BitmapFontData data = font.getData();
        float scaleX = data.scaleX;
        float spacing = Math.max(0f, letterSpacing);
        float total = 0f;
        int len = text.length();
        for (int i = 0; i < len; i++) {
            BitmapFont.Glyph g = data.getGlyph(text.charAt(i));
            if (g != null) {
                total += g.xadvance * scaleX;
            }
        }
        if (len > 1) {
            total += spacing * (len - 1);
        }
        return total;
    }

    /** 字間（letterSpacing）を適用して1文字ずつ描画する（String生成なし、GWT互換）。 */
    private void drawTrackedText(BitmapFont font, String text, float x, float y, float letterSpacing) {
        if (text == null || text.isEmpty()) {
            return;
        }
        BitmapFont.BitmapFontData data = font.getData();
        float scaleX = data.scaleX;
        float spacing = Math.max(0f, letterSpacing);
        float cursorX = x;
        int len = text.length();
        for (int i = 0; i < len; i++) {
            font.draw(batch, text, cursorX, y, i, i + 1, 0f,
                    com.badlogic.gdx.utils.Align.left, false);
            BitmapFont.Glyph g = data.getGlyph(text.charAt(i));
            if (g != null) {
                cursorX += g.xadvance * scaleX + spacing;
            }
        }
    }

    /**
     * 画面下部のスクロールメッセージ本文と▼インジケータを描く（Issue #279 / #294）。
     * 背景の下部暗転は左右の闇と一体化した1枚の関数として {@link MallHudRenderer} 側で描画するため、
     * ここでは背景矩形を重ねず、影付きテキストと送り待ち▼のみを描く。
     */
    void drawStatusMessageBox(NotificationBanner banner) {
        if (banner == null || !banner.isStatusActive()) {
            return;
        }
        float alpha = banner.statusAlpha();
        int lineCount = banner.bottomLineCount();
        boolean hasExiting = banner.hasExitingLine();
        if (alpha <= 0.001f || (lineCount <= 0 && !hasExiting)) {
            return;
        }
        BitmapFont boxFont = Fonts.hudFont;
        float dungeonW = MallScreen.VIEW_W - MallScreen.SIDE_W * 2f;
        float boxW = Math.min(STATUS_BOX_MAX_W, dungeonW - 24f);
        float cx = camera.position.x;
        float viewBottom = camera.position.y - MallScreen.VIEW_H / 2f;
        float linePitch = STATUS_FONT_SIZE * STATUS_LINE_HEIGHT_RATIO;
        boolean hasPending = banner.hasPendingMessages();

        // 重要文保護中などで送り待ちがあるときのみ右下に▼三角を描画（フォントグリフ非依存、Issue #251）
        if (hasPending) {
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.setProjectionMatrix(camera.combined);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            float pulse = banner.pendingIndicatorAlpha() * alpha;
            float triCx = cx + boxW / 2f - 14f;
            float triCy = viewBottom + STATUS_BOTTOM_PADDING + 8f;
            float triHalfW = 5.5f;
            float triH = 6.5f;
            shapes.setColor(UiTheme.SELECT_ACCENT.r, UiTheme.SELECT_ACCENT.g, UiTheme.SELECT_ACCENT.b, pulse);
            shapes.triangle(
                    triCx - triHalfW, triCy + triH * 0.5f,
                    triCx + triHalfW, triCy + triH * 0.5f,
                    triCx, triCy - triH * 0.5f);
            shapes.end();
            Gdx.gl.glDisable(GL20.GL_BLEND);
        }

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        float textX = (cx - boxW / 2f) + STATUS_BOX_H_PADDING;
        float maxTextW = boxW - STATUS_BOX_H_PADDING * 2f;
        float bottomMaxTextW = hasPending ? Math.max(80f, maxTextW - 18f) : maxTextW;
        float baseLineY = viewBottom + STATUS_BOTTOM_PADDING + boxFont.getCapHeight();
        for (int i = 0; i < lineCount; i++) {
            float lineAlpha = banner.lineAlpha(i) * alpha;
            if (lineAlpha <= 0.001f) {
                continue;
            }
            float y = baseLineY + banner.lineSlotPosition(i) * linePitch;
            float widthLimit = (i == lineCount - 1) ? bottomMaxTextW : maxTextW;
            String msg = fitStatusLine(i, boxFont, banner.bottomLine(i), widthLimit);
            drawShadowedMessageLine(boxFont, msg, textX, y,
                    banner.bottomLineR(i), banner.bottomLineG(i), banner.bottomLineB(i), lineAlpha);
        }
        if (hasExiting) {
            float exitAlpha = banner.exitingLineAlpha() * alpha;
            if (exitAlpha > 0.001f) {
                float y = baseLineY + banner.exitingLineSlotPosition() * linePitch;
                String exitMsg = fitStatusLine(NotificationBanner.MAX_BOTTOM_LINES, boxFont,
                        banner.exitingLine(), maxTextW);
                drawShadowedMessageLine(boxFont, exitMsg, textX, y,
                        banner.exitingLineR(), banner.exitingLineG(), banner.exitingLineB(), exitAlpha);
            }
        }
        boxFont.setColor(Color.WHITE);
        batch.end();
    }

    /**
     * 文字列が {@code maxWidth} px を超える場合、末尾に省略記号（…）を付けて収まる最長文字列へ丸める（Issue #188）。
     * 収まる文字列は元の参照をそのまま返す。
     */
    static String truncateToWidth(String text, float maxWidth, TextWidthMeasurer measurer) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) {
            return text == null ? "" : text;
        }
        if (measurer.measure(text) <= maxWidth) {
            return text;
        }
        if (measurer.measure(ELLIPSIS) > maxWidth) {
            return "";
        }
        int lo = 0;
        int hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            String candidate = text.substring(0, mid) + ELLIPSIS;
            if (measurer.measure(candidate) <= maxWidth) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo == 0 ? ELLIPSIS : text.substring(0, lo) + ELLIPSIS;
    }

    /** NPC・カスタム屋メニューのアイテム行本体（行頭タグの右側）の最大描画幅を返す（Issue #490）。 */
    static float npcMenuBodyMaxWidth(float panelW, float prefixW) {
        return Math.max(40f, panelW - MENU_TEXT_X_OFFSET - MENU_PAD_X - prefixW);
    }

    /** NPC・カスタム屋メニューの行全体（左右パディング内側）の最大描画幅を返す（Issue #490）。 */
    static float npcMenuFullLineMaxWidth(float panelW) {
        return Math.max(40f, panelW - MENU_PAD_X * 2f);
    }

    /**
     * 後置サフィックス（強化値・個数・状態タグ等）を欠損させずに、
     * 本体テキストのみを幅上限に合わせて "…" で省略する（Issue #490）。
     */
    static String truncateWithPreservedSuffix(String baseText, String suffix,
                                              float maxWidth, TextWidthMeasurer measurer) {
        String safeBase = baseText != null ? baseText : "";
        String safeSuffix = suffix != null ? suffix : "";
        if (safeSuffix.isEmpty()) {
            return truncateToWidth(safeBase, maxWidth, measurer);
        }
        String full = safeBase + safeSuffix;
        if (maxWidth <= 0f || measurer.measure(full) <= maxWidth) {
            return full;
        }
        if (measurer.measure(safeSuffix) > maxWidth) {
            return truncateToWidth(full, maxWidth, measurer);
        }
        if (measurer.measure(ELLIPSIS + safeSuffix) > maxWidth) {
            return safeSuffix;
        }
        int lo = 0;
        int hi = safeBase.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            String candidate = safeBase.substring(0, mid) + ELLIPSIS + safeSuffix;
            if (measurer.measure(candidate) <= maxWidth) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return (lo == 0 ? ELLIPSIS : safeBase.substring(0, lo) + ELLIPSIS) + safeSuffix;
    }

    /**
     * 転売ヤー・鍛冶屋・カスタム屋のアイテム一覧行テキストを生成し、
     * 強化値・個数・後置状態タグ（[MAX]/[N/A]/(base)等）を保持したまま幅内に省略する（Issue #490）。
     */
    static String formatNpcItemRowText(Item item, String statusTag,
                                       float maxWidth, TextWidthMeasurer measurer) {
        String safeTag = statusTag != null ? statusTag : "";
        if (item == null) {
            return truncateWithPreservedSuffix("-", safeTag, maxWidth, measurer);
        }
        StringBuilder suffix = new StringBuilder();
        String enhTag = Item.formatEnhanceTag(item.enhanceLevel);
        if (!enhTag.isEmpty()) {
            suffix.append(enhTag);
        }
        if (item.count > 1) {
            suffix.append(" x").append(item.count);
        }
        if (!safeTag.isEmpty()) {
            suffix.append(safeTag);
        }
        return truncateWithPreservedSuffix(item.kind.label(), suffix.toString(), maxWidth, measurer);
    }

    private String fitStatusLine(int slot, final BitmapFont font, String raw, float maxWidth) {
        return fitStatusLine(slot, font, raw, maxWidth, fontWidthMeasurer(font));
    }

    String fitStatusLine(int slot, String raw, float maxWidth, TextWidthMeasurer measurer) {
        return fitStatusLine(slot, null, raw, maxWidth, measurer);
    }

    String fitStatusLine(int slot, Object fontKey, String raw, float maxWidth, TextWidthMeasurer measurer) {
        if (raw == null) {
            return "";
        }
        if (slot >= 0 && slot < cachedStatusRaw.length) {
            if (cachedStatusMaxW[slot] == maxWidth
                    && cachedStatusFont[slot] == fontKey
                    && raw.equals(cachedStatusRaw[slot])) {
                return cachedStatusFitted[slot];
            }
            String fitted = truncateToWidth(raw, maxWidth, measurer);
            cachedStatusMaxW[slot] = maxWidth;
            cachedStatusFont[slot] = fontKey;
            cachedStatusRaw[slot] = raw;
            cachedStatusFitted[slot] = fitted;
            return fitted;
        }
        return truncateToWidth(raw, maxWidth, measurer);
    }

    private void drawShadowedMessageLine(BitmapFont font, String text, float x, float y,
                                         float r, float g, float b, float alpha) {
        font.setColor(0f, 0f, 0f, STATUS_SHADOW_ALPHA * alpha);
        font.draw(batch, text, x + STATUS_SHADOW_OFFSET_X, y - STATUS_SHADOW_OFFSET_Y);
        font.setColor(r, g, b, alpha);
        font.draw(batch, text, x, y);
    }

    /**
     * ストーリー表示オーバーレイを描く（Issue #280：D1白バー＋名前色N3）。
     * - 画面下部いっぱいの純白バー（#ffffff）に、話者1人だけの透過済みスプラッシュ上半身が
     *   バー左から上へはみ出す。対峙2枠は廃止し、話者切替で差し替える。
     * - 名前・本文は立ち絵と重ならない右側。名前は濃グレー #55565e（話者で色を変えない）、
     *   本文は #1c1c22。背景暗転は薄く（0.38）。
     * - 透過済みスプラッシュが未配置（またはアルファなし）の相手は、暗い矩形を描かず
     *   既存の正面スプライトへフォールバックする。透過版を配置すれば自動で切り替わる。
     * - 90F 撃破後の風景プレースホルダは白バーの上側全面に描き、両立させる。
     * - 話者名は本文と同じ24pxフォント（ビットマップフォントの縮小描画はがくがくするため
     *   スケール変更はしない）。右下の送り表示は文字ヒントではなく点滅する「▼」三角。
     * - フェードは3場面：入場時は全体（白バー＋暗転＋立ち絵＋名前・本文）がフェードイン、
     *   話者・行の切替時は立ち絵と名前・本文がクロスフェード（白バーはそのまま）、
     *   終了時は全体がフェードアウトしてから通常画面へ戻る。
     *   入力は入場・クロスフェード中でも受け付け、次行でクロスフェードをやり直す。
     *   終了フェード中のみ入力を受け付けない（isStoryExiting）。
     * - 非表示中も毎フレーム呼ばれる前提で、退場フェードの描画と状態初期化を行う。
     */
    void drawStory(StoryManager storyManager, Sprites sprites, float delta) {
        float dt = Math.max(0f, delta);
        boolean showing = storyManager != null && storyManager.isShowing()
                && storyManager.activeEvent() != null && storyManager.currentLine() != null;
        if (showing) {
            StoryManager.Event event = storyManager.activeEvent();
            int lineIndex = storyManager.currentLineIndex();
            if (storyExiting) {
                // 退場フェード中に次の会話が始まったら、入場からやり直す
                storyExiting = false;
                storyEvent = null;
            }
            if (storyEvent == null) {
                // 入場：全体フェードイン
                storyEvent = event;
                storyLineIndex = lineIndex;
                prevStoryEvent = null;
                prevStoryLineIndex = -1;
                storyEntering = true;
                storyEnterElapsed = 0f;
                storyLineElapsed = STORY_CROSSFADE_SECONDS;
                storyTotalElapsed = 0f;
            } else if (event != storyEvent || lineIndex != storyLineIndex) {
                // 行・話者切替：前行を残してクロスフェード
                prevStoryEvent = storyEvent;
                prevStoryLineIndex = storyLineIndex;
                storyEvent = event;
                storyLineIndex = lineIndex;
                storyLineElapsed = 0f;
            }
            storyEnterElapsed += dt;
            if (storyEnterElapsed >= STORY_ENTER_FADE_SECONDS) {
                storyEntering = false;
            }
            storyLineElapsed += dt;
            storyTotalElapsed += dt;
        } else {
            if (storyEvent == null) {
                return;
            }
            if (!storyExiting) {
                // 終了：全体フェードアウト（表示中だった行のスナップショットを描き続ける）
                storyExiting = true;
                storyEntering = false;
                storyExitElapsed = 0f;
            }
            storyExitElapsed += dt;
            storyLineElapsed += dt;
            storyTotalElapsed += dt;
            if (storyExitElapsed >= STORY_EXIT_FADE_SECONDS) {
                storyEvent = null;
                storyLineIndex = -1;
                prevStoryEvent = null;
                prevStoryLineIndex = -1;
                storyExiting = false;
                storyCache.clearSlots();
                return;
            }
        }
        storyCache.updateAssets(Localization.getLanguage(), Fonts.hudFont, Fonts.hudFont);
        StoryManager.Event event = storyEvent;
        // 全体アルファ：入場フェードイン／退場フェードアウト（白バー・暗転にもかかる）
        float wholeAlpha = storyExiting
                ? 1f - storyFadeProgress(storyExitElapsed, STORY_EXIT_FADE_SECONDS)
                : storyEntering
                        ? storyFadeProgress(storyEnterElapsed, STORY_ENTER_FADE_SECONDS)
                        : 1f;
        // クロスフェード進捗：現在行がこの割合、前行が残りの割合で見える
        float crossAlpha = prevStoryEvent == null
                ? 1f
                : storyFadeProgress(storyLineElapsed, STORY_CROSSFADE_SECONDS);
        if (crossAlpha >= 1f) {
            prevStoryEvent = null;
            prevStoryLineIndex = -1;
        }
        float viewLeft = camera.position.x - MallScreen.VIEW_W / 2f;
        float viewBottom = camera.position.y - MallScreen.VIEW_H / 2f;
        float barY = viewBottom;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        // 背景は薄く暗転する（プレビュー D1 の 0.38）
        shapes.setColor(0.02f, 0.02f, 0.05f, STORY_DIM_ALPHA * wholeAlpha);
        shapes.rect(viewLeft, viewBottom, MallScreen.VIEW_W, MallScreen.VIEW_H);

        // 90F 撃破後：風景プレースホルダ（白バーの上側全面。アート差し替え前提のグラデーション）
        if (event.heavenBackdrop) {
            float skyY = barY + STORY_BAR_H;
            float skyH = MallScreen.VIEW_H - STORY_BAR_H;
            int bands = 12;
            float bandH = skyH / bands;
            for (int i = 0; i < bands; i++) {
                float t = (float) i / (float) (bands - 1);
                float r = 0.96f * (1f - t) + 0.34f * t;
                float g = 0.90f * (1f - t) + 0.64f * t;
                float b = 0.72f * (1f - t) + 0.96f * t;
                shapes.setColor(r, g, b, 0.90f * wholeAlpha);
                shapes.rect(viewLeft, skyY + i * bandH, MallScreen.VIEW_W, bandH + 0.5f);
            }
        }

        // D1白バー：画面下部いっぱいの純白 #ffffff（枠なし）
        shapes.setColor(1f, 1f, 1f, wholeAlpha);
        shapes.rect(viewLeft, barY, MallScreen.VIEW_W, STORY_BAR_H);

        // 右下：「▼」送りインジケータ（下部メッセージ▼と同方式の点滅＋形状描画。
        // ▼グリフは font24/32 に未収録のためフォントには依存しない）
        float nextCx = viewLeft + MallScreen.VIEW_W - STORY_TEXT_RIGHT_PAD - STORY_NEXT_HALF_W;
        float nextCy = barY + STORY_NEXT_CENTER_Y_FROM_BAR_BOTTOM;
        shapes.setColor(0x55 / 255f, 0x56 / 255f, 0x5E / 255f,
                storyNextIndicatorAlpha(storyTotalElapsed) * wholeAlpha);
        shapes.triangle(
                nextCx - STORY_NEXT_HALF_W, nextCy + STORY_NEXT_H * 0.5f,
                nextCx + STORY_NEXT_HALF_W, nextCy + STORY_NEXT_H * 0.5f,
                nextCx, nextCy - STORY_NEXT_H * 0.5f);

        // デバッグ用ストーリー一気通貫閲覧の場面インジケータ背景（Issue #323）
        boolean browsing = showing && storyManager.isBrowsing();
        String browseTitle = null;
        String browseHint = null;
        float browseBannerX = 0f;
        float browseBannerY = 0f;
        float browseBannerW = 0f;
        if (browsing) {
            browseTitle = storyManager.formatBrowseIndicator();
            BitmapFont bannerFont = Fonts.hudFont;
            storyCache.updateBrowse(browseTitle, s -> {
                layout.setText(bannerFont, s);
                return layout.width;
            });
            browseHint = storyCache.browseHint;
            float titleW = storyCache.browseTitleWidth;
            float hintW = storyCache.browseHintWidth;
            browseBannerW = Math.min(MallScreen.VIEW_W - 32f,
                    Math.max(STORY_BROWSE_BANNER_MIN_W, Math.max(titleW, hintW) + 40f));
            browseBannerX = viewLeft + (MallScreen.VIEW_W - browseBannerW) / 2f;
            browseBannerY = viewBottom + MallScreen.VIEW_H
                    - STORY_BROWSE_BANNER_TOP_MARGIN - STORY_BROWSE_BANNER_H;
            shapes.setColor(0.06f, 0.07f, 0.11f, 0.82f * wholeAlpha);
            shapes.rect(browseBannerX, browseBannerY, browseBannerW, STORY_BROWSE_BANNER_H);
        }

        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();

        float textX = viewLeft + STORY_TEXT_X;
        float textW = MallScreen.VIEW_W - STORY_TEXT_X - STORY_TEXT_RIGHT_PAD;
        float speakerY = barY + STORY_BAR_H - STORY_NAME_BASELINE_FROM_BAR_TOP;
        // クロスフェード中は前行（消えていく）→現在行（現れる）の順に重ねる
        if (prevStoryEvent != null && crossAlpha < 1f) {
            drawStoryContent(sprites, prevStoryEvent, prevStoryLineIndex,
                    (1f - crossAlpha) * wholeAlpha, viewLeft, viewBottom, textX, textW, speakerY);
        }
        drawStoryContent(sprites, event, storyLineIndex,
                crossAlpha * wholeAlpha, viewLeft, viewBottom, textX, textW, speakerY);

        // 複数行のページインジケータ（例: 1 / 2）
        if (event.lineCount() > 1) {
            BitmapFont bodyFont = Fonts.hudFont;
            storyCache.updatePage(storyLineIndex, event.lineCount(), s -> {
                layout.setText(bodyFont, s);
                return layout.width;
            });
            bodyFont.setColor(0.45f, 0.46f, 0.50f, wholeAlpha);
            bodyFont.draw(batch, storyCache.pageStr,
                    viewLeft + MallScreen.VIEW_W - storyCache.pageWidth - STORY_TEXT_RIGHT_PAD,
                    speakerY);
            bodyFont.setColor(Color.WHITE);
        }
        if (browsing && browseTitle != null) {
            BitmapFont bannerFont = Fonts.hudFont;
            bannerFont.setColor(1f, 0.94f, 0.72f, wholeAlpha);
            bannerFont.draw(batch, browseTitle,
                    browseBannerX + (browseBannerW - storyCache.browseTitleWidth) / 2f,
                    browseBannerY + STORY_BROWSE_BANNER_H - 9f);
            bannerFont.setColor(0.84f, 0.86f, 0.90f, wholeAlpha);
            bannerFont.draw(batch, browseHint,
                    browseBannerX + (browseBannerW - storyCache.browseHintWidth) / 2f,
                    browseBannerY + 23f);
            bannerFont.setColor(Color.WHITE);
        }
        batch.setColor(Color.WHITE);
        batch.end();
    }

    /** 1行分の立ち絵＋話者名＋本文を指定アルファで描く（クロスフェードの両側で共通）。 */
    private void drawStoryContent(Sprites sprites, StoryManager.Event event, int lineIndex,
                                  float alpha, float viewLeft, float viewBottom,
                                  float textX, float textW, float speakerY) {
        StoryManager.Line line = event.lineAt(lineIndex);
        if (line == null || alpha <= 0.001f) {
            return;
        }
        boolean bossActive = line.speaker == StoryManager.Speaker.BOSS;
        boolean narration = line.isNarration();
        // 話者1人のみ：透過済みスプラッシュ上半身がバー左から上へはみ出す
        // ナレーション（状況説明）は立ち絵なし・話者名なしで本文を全幅に描く
        if (sprites != null && !narration) {
            batch.setColor(1f, 1f, 1f, alpha);
            Texture splash = sprites.loadOptionalSplash(
                    bossActive ? event.splashPath : StoryManager.HERO_SPLASH_PATH);
            if (splash != null) {
                drawStoryBust(splash, viewLeft + STORY_BUST_X, viewBottom);
            } else if (bossActive && event.bossKind != null) {
                // 未配置／アルファなしの相手は既存フォールバック（正面スプライト）
                TextureRegion portrait = sprites.enemyPortrait(event.bossKind, true);
                drawCenteredRegion(portrait, viewLeft + STORY_BUST_X, viewBottom,
                        STORY_BUST_MAX_W, STORY_BUST_H * 0.8f);
            }
            batch.setColor(Color.WHITE);
        }
        // 名前・本文は立ち絵と重ならない右側。名前は本文と同じ24pxフォントで描く
        // （32pxは大きすぎたため。ビットマップフォントのスケール変更はがくがくするので使わない）
        BitmapFont bodyFont = Fonts.hudFont;
        float drawTextX = narration ? viewLeft + STORY_TEXT_RIGHT_PAD : textX;
        float drawTextW = narration
                ? MallScreen.VIEW_W - STORY_TEXT_RIGHT_PAD * 2f : textW;
        StoryRenderCache.BodySlot slot = storyCache.getOrBuildBodySlot(
                line.speakerName(), line.text(), drawTextW,
                (target, body, maxW) -> target.setText(bodyFont, body, storyBodyBaseColor, maxW,
                        com.badlogic.gdx.utils.Align.left, true));
        if (!narration) {
            // 名前：濃グレー #55565e（N3、話者で色を変えない）
            bodyFont.setColor(0x55 / 255f, 0x56 / 255f, 0x5E / 255f, alpha);
            bodyFont.draw(batch, slot.speakerName, textX, speakerY);
        }
        // 本文：#1c1c22（再構築時にRGB焼き込み済み、描画時は各runのアルファのみ更新）
        // ナレーションは名前行がない分、本文を名前の位置から始める
        StoryRenderCache.applyAlpha(slot.layout, alpha);
        bodyFont.draw(batch, slot.layout, drawTextX,
                narration ? speakerY : speakerY - STORY_BODY_BASELINE_FROM_NAME);
        bodyFont.setColor(Color.WHITE);
    }


    /** クイックアクションUI（帯スクロール＋青L／赤逆L）のレイアウト座標（再利用可能バッファ対応、Issue #319 / #491）。 */
    static final class QuickActionLayout {
        float panelX, panelY, panelW, panelH;
        float leftX, leftY, leftW, leftH;
        float rightX, rightY, rightW, rightH;
        float bottomX, bottomY, bottomW, bottomH;
        float crossCx, crossCy;
        final float[] slotX, slotY, slotW, slotH;
        float skillBoxX, skillBoxY, skillBoxW, skillBoxH;
        float detailLeftX, detailLeftW;
        float detailMidX, detailMidW;
        float confirmCx, confirmCy, confirmR;

        QuickActionLayout() {
            this.slotX = new float[QuickActionSelector.SLOT_COUNT];
            this.slotY = new float[QuickActionSelector.SLOT_COUNT];
            this.slotW = new float[QuickActionSelector.SLOT_COUNT];
            this.slotH = new float[QuickActionSelector.SLOT_COUNT];
        }

        QuickActionLayout(float panelX, float panelY, float panelW, float panelH,
                          float leftX, float leftY, float leftW, float leftH,
                          float rightX, float rightY, float rightW, float rightH,
                          float bottomX, float bottomY, float bottomW, float bottomH,
                          float crossCx, float crossCy,
                          float[] slotX, float[] slotY, float[] slotW, float[] slotH,
                          float skillBoxX, float skillBoxY, float skillBoxW, float skillBoxH,
                          float detailLeftX, float detailLeftW,
                          float detailMidX, float detailMidW,
                          float confirmCx, float confirmCy, float confirmR) {
            this.panelX = panelX;
            this.panelY = panelY;
            this.panelW = panelW;
            this.panelH = panelH;
            this.leftX = leftX;
            this.leftY = leftY;
            this.leftW = leftW;
            this.leftH = leftH;
            this.rightX = rightX;
            this.rightY = rightY;
            this.rightW = rightW;
            this.rightH = rightH;
            this.bottomX = bottomX;
            this.bottomY = bottomY;
            this.bottomW = bottomW;
            this.bottomH = bottomH;
            this.crossCx = crossCx;
            this.crossCy = crossCy;
            this.slotX = slotX;
            this.slotY = slotY;
            this.slotW = slotW;
            this.slotH = slotH;
            this.skillBoxX = skillBoxX;
            this.skillBoxY = skillBoxY;
            this.skillBoxW = skillBoxW;
            this.skillBoxH = skillBoxH;
            this.detailLeftX = detailLeftX;
            this.detailLeftW = detailLeftW;
            this.detailMidX = detailMidX;
            this.detailMidW = detailMidW;
            this.confirmCx = confirmCx;
            this.confirmCy = confirmCy;
            this.confirmR = confirmR;
        }
    }

    /**
     * 画面中心 (cx, cy) からクイックアクション新仕様（左アイテム十字＋右スキル＋下帯を隙間なく隣接配置）の
     * レイアウトを算出する（Issue #319）。
     */
    static QuickActionLayout computeQuickActionLayout(float cx, float cy) {
        return computeQuickActionLayout(cx, cy, null);
    }

    /**
     * 画面中心 (cx, cy) からクイックアクションのレイアウトを算出し、呼び出し側バッファ {@code out} へ書き込む
     * （{@code out == null} の場合は新規生成、Issue #491）。
     */
    static QuickActionLayout computeQuickActionLayout(float cx, float cy, QuickActionLayout out) {
        QuickActionLayout target = (out != null) ? out : new QuickActionLayout();
        float panelW = 980f;
        float panelH = 564f;
        float panelX = Math.round(cx - panelW / 2f);
        float panelY = Math.round(cy - panelH / 2f - 10f);

        float bottomH = 128f;
        float bottomX = panelX;
        float bottomY = panelY;
        float bottomW = panelW;

        float upperY = bottomY + bottomH;
        float upperH = panelH - bottomH;
        float leftW = 610f;
        float rightW = panelW - leftW;
        float leftX = panelX;
        float rightX = panelX + leftW;

        // 左エリア：十字4スロット（中央空白を詰めて左右スロットに幅を確保）
        float crossCx = leftX + leftW / 2f;
        float crossCy = upperY + upperH / 2f - 12f;
        float hSlotW = 266f;
        float hSlotH = 74f;
        float hGap = 22f;
        float vSlotW = 240f;
        float vSlotH = 138f;
        float vGap = 16f;

        target.slotW[0] = vSlotW;
        target.slotW[1] = hSlotW;
        target.slotW[2] = vSlotW;
        target.slotW[3] = hSlotW;
        target.slotH[0] = vSlotH;
        target.slotH[1] = hSlotH;
        target.slotH[2] = vSlotH;
        target.slotH[3] = hSlotH;
        target.slotX[0] = crossCx - vSlotW / 2f;          // UP: 武器
        target.slotX[1] = crossCx + hGap / 2f;            // RIGHT: 投擲
        target.slotX[2] = crossCx - vSlotW / 2f;          // DOWN: 消耗品
        target.slotX[3] = crossCx - hGap / 2f - hSlotW;   // LEFT: ガジェット
        target.slotY[0] = crossCy + hSlotH / 2f + vGap;
        target.slotY[1] = crossCy - hSlotH / 2f;
        target.slotY[2] = crossCy - hSlotH / 2f - vGap - vSlotH;
        target.slotY[3] = crossCy - hSlotH / 2f;

        // 右エリア：スキル縦リスト枠
        float skillBoxW = 318f;
        float skillBoxH = 292f;
        float skillBoxX = rightX + (rightW - skillBoxW) / 2f;
        float skillBoxY = upperY + (upperH - 36f - skillBoxH) / 2f;

        // 下帯：左（タイトル）＋中央（説明・所持数/消費DP）＋右（A決定ボタン）
        float detailLeftX = bottomX + 32f;
        float detailLeftW = 286f;
        float detailMidX = bottomX + 336f;
        float detailMidW = 452f;
        float confirmCx = bottomX + bottomW - 124f;
        float confirmCy = bottomY + bottomH / 2f;
        float confirmR = 25f;

        target.panelX = panelX;
        target.panelY = panelY;
        target.panelW = panelW;
        target.panelH = panelH;
        target.leftX = leftX;
        target.leftY = upperY;
        target.leftW = leftW;
        target.leftH = upperH;
        target.rightX = rightX;
        target.rightY = upperY;
        target.rightW = rightW;
        target.rightH = upperH;
        target.bottomX = bottomX;
        target.bottomY = bottomY;
        target.bottomW = bottomW;
        target.bottomH = bottomH;
        target.crossCx = crossCx;
        target.crossCy = crossCy;
        target.skillBoxX = skillBoxX;
        target.skillBoxY = skillBoxY;
        target.skillBoxW = skillBoxW;
        target.skillBoxH = skillBoxH;
        target.detailLeftX = detailLeftX;
        target.detailLeftW = detailLeftW;
        target.detailMidX = detailMidX;
        target.detailMidW = detailMidW;
        target.confirmCx = confirmCx;
        target.confirmCy = confirmCy;
        target.confirmR = confirmR;
        return target;
    }

    /**
     * アイテム帯に表示する3枠 [anchorIdx, next1Idx, next2Idx] を返す純粋ヘルパー（空枠は -1。Issue #319）。
     * 未選択時は中央寄りアンカーを空（-1）にし、奥へ先頭・次を並べる。
     * 選択時はアンカーに選択中アイテムを置き、キー方向奥へ一方向巡回で次・次の次を重複なく並べる。
     */
    static int[] buildItemBeltIndices(int listSize, int selectedIndex, boolean slotSelected) {
        int[] out = new int[3];
        fillItemBeltIndices(listSize, selectedIndex, slotSelected, out);
        return out;
    }

    /** アイテム帯3枠 [anchorIdx, next1Idx, next2Idx] を呼び出し側配列へ書き込む（毎フレーム生成削減、Issue #491）。 */
    static void fillItemBeltIndices(int listSize, int selectedIndex, boolean slotSelected, int[] out) {
        if (listSize <= 0) {
            out[0] = -1;
            out[1] = -1;
            out[2] = -1;
            return;
        }
        if (!slotSelected) {
            out[0] = -1;
            out[1] = 0;
            out[2] = listSize >= 2 ? 1 : -1;
            return;
        }
        int sel = ((selectedIndex % listSize) + listSize) % listSize;
        out[0] = sel;
        out[1] = listSize >= 2 ? (sel + 1) % listSize : -1;
        out[2] = listSize >= 3 ? (sel + 2) % listSize : -1;
    }

    /**
     * スキル縦リストに表示する3枠 [prevIdx(上), centerIdx(中央), nextIdx(下)] を返す純粋ヘルパー（空枠は -1。Issue #319）。
     * 未選択時は中央を空（-1）にし、上に先頭（Xで選ばれる項目）、下に末尾（Yで選ばれる項目）を並べる。
     */
    static int[] buildSkillBeltIndices(int skillCount, int selectedSkill, boolean skillMode) {
        int[] out = new int[3];
        fillSkillBeltIndices(skillCount, selectedSkill, skillMode, out);
        return out;
    }

    /** スキル縦リスト3枠 [prevIdx, centerIdx, nextIdx] を呼び出し側配列へ書き込む（毎フレーム生成削減、Issue #491）。 */
    static void fillSkillBeltIndices(int skillCount, int selectedSkill, boolean skillMode, int[] out) {
        if (skillCount <= 0) {
            out[0] = -1;
            out[1] = -1;
            out[2] = -1;
            return;
        }
        if (!skillMode) {
            out[0] = 0;
            out[1] = -1;
            out[2] = skillCount == 1 ? -1 : skillCount - 1;
            return;
        }
        int sel = ((selectedSkill % skillCount) + skillCount) % skillCount;
        if (skillCount == 1) {
            out[0] = -1;
            out[1] = sel;
            out[2] = -1;
            return;
        }
        out[0] = (sel - 1 + skillCount) % skillCount;
        out[1] = sel;
        out[2] = (sel + 1) % skillCount;
    }

    /** 帯スクロールの残り比率 [0..1] を2次イーズアウトで補間する純粋ヘルパー（Issue #319）。 */
    static float quickBeltEaseOut(float remainingRatio) {
        if (remainingRatio <= 0f) {
            return 0f;
        }
        if (remainingRatio >= 1f) {
            return 1f;
        }
        return remainingRatio * remainingRatio;
    }

    /** 選択中かつ使用可能な A 決定ボタンの点滅アルファ（0.62〜1.00）を返す純粋ヘルパー（Issue #319）。 */
    static float quickConfirmBlinkAlpha(float elapsedSeconds) {
        float wave = 0.5f + 0.5f * (float) Math.sin(elapsedSeconds * QUICK_CONFIRM_BLINK_SPEED);
        return 0.62f + 0.38f * wave;
    }

    /** 十字スロットに表示するアイテム名（空ならダッシュ、強化値付き。Issue #319）。 */
    static String formatQuickActionSlotItemLabel(Item item) {
        if (item == null || item.kind == null) {
            return "—";
        }
        return item.kind.label() + Item.formatEnhanceTag(item.enhanceLevel);
    }

    /** 十字スロットの枠ラベル名を返す（上:武器 / 右:投擲 / 下:消耗品 / 左:ガジェット。Issue #319）。 */
    static String quickActionSlotGroupLabel(int slot) {
        switch (slot) {
            case QuickActionSelector.DIR_UP:
                return Localization.t("quick.cat.weapon");
            case QuickActionSelector.DIR_RIGHT:
                return Localization.t("quick.slot.ranged");
            case QuickActionSelector.DIR_DOWN:
                return Localization.t("quick.cat.consumable");
            case QuickActionSelector.DIR_LEFT:
                return Localization.t("quick.cat.gadget");
            default:
                return "";
        }
    }

    /** 1px細線の矩形フレームを描画する（Issue #319）。 */
    private void drawHairlineRect(float x, float y, float w, float h, float t) {
        shapes.rect(x, y + h - t, w, t);
        shapes.rect(x, y, w, t);
        shapes.rect(x, y, t, h);
        shapes.rect(x + w - t, y, t, h);
    }

    /** 破線の矩形フレームを描画する（未選択時の中央空きスロット用。GWT互換。Issue #319）。 */
    private void drawDashedRect(float x, float y, float w, float h, float dash, float gap, float t) {
        float step = dash + gap;
        for (float px = x; px < x + w; px += step) {
            float seg = Math.min(dash, x + w - px);
            shapes.rect(px, y + h - t, seg, t);
            shapes.rect(px, y, seg, t);
        }
        for (float py = y; py < y + h; py += step) {
            float seg = Math.min(dash, y + h - py);
            shapes.rect(x, py, t, seg);
            shapes.rect(x + w - t, py, t, seg);
        }
    }

    /**
     * グループ名ラベルが被る辺の一部だけ枠線を途切れさせて矩形枠を描く（Issue #319）。
     * {@code gapOnTop} が true なら上辺、false なら下辺の [gapX0, gapX1] を空ける。
     */
    private void drawRectBorderWithGap(float x, float y, float w, float h, float t,
                                       boolean gapOnTop, float gapX0, float gapX1) {
        float clamped0 = Math.max(x, Math.min(x + w, gapX0));
        float clamped1 = Math.max(clamped0, Math.min(x + w, gapX1));
        // 左右辺
        shapes.rect(x, y, t, h);
        shapes.rect(x + w - t, y, t, h);
        if (gapOnTop) {
            // 下辺は連続
            shapes.rect(x, y, w, t);
            // 上辺はギャップを空けて左右に分ける
            if (clamped0 > x) {
                shapes.rect(x, y + h - t, clamped0 - x, t);
            }
            if (clamped1 < x + w) {
                shapes.rect(clamped1, y + h - t, (x + w) - clamped1, t);
            }
        } else {
            // 上辺は連続
            shapes.rect(x, y + h - t, w, t);
            // 下辺はギャップを空けて左右に分ける
            if (clamped0 > x) {
                shapes.rect(x, y, clamped0 - x, t);
            }
            if (clamped1 < x + w) {
                shapes.rect(clamped1, y, (x + w) - clamped1, t);
            }
        }
    }

    /** 方向三角アイコンを描く（▲=0, ▶=1, ▼=2, ◀=3。tools/chars.txt未収録文字を回避。Issue #319）。 */
    private void drawDirectionTriangle(float cx, float cy, float radius, int dir) {
        if (dir == QuickActionSelector.DIR_UP) {
            shapes.triangle(cx, cy + radius, cx - radius, cy - radius * 0.72f, cx + radius, cy - radius * 0.72f);
        } else if (dir == QuickActionSelector.DIR_DOWN) {
            shapes.triangle(cx, cy - radius, cx - radius, cy + radius * 0.72f, cx + radius, cy + radius * 0.72f);
        } else if (dir == QuickActionSelector.DIR_LEFT) {
            shapes.triangle(cx - radius, cy, cx + radius * 0.72f, cy + radius, cx + radius * 0.72f, cy - radius);
        } else {
            shapes.triangle(cx + radius, cy, cx - radius * 0.72f, cy + radius, cx - radius * 0.72f, cy - radius);
        }
    }

    /** 枠線のみの丸リングを描く（X/Y/Aバッジ用。Issue #319）。 */
    private void drawCircleRing(float cx, float cy, float outerR, float thickness, Color ringColor, Color innerFill) {
        shapes.setColor(ringColor);
        shapes.circle(cx, cy, outerR, 28);
        shapes.setColor(innerFill);
        shapes.circle(cx, cy, Math.max(1f, outerR - thickness), 28);
    }

    /** 既存呼び出し互換オーバーロード（delta=0 扱い）。 */
    void drawQuickActionSelector(QuickActionSelector selector,
                                 List<Item> inventory,
                                 Item equippedWeapon,
                                 float currentDopamine,
                                 boolean hasAdjacentTarget,
                                 boolean hasHitAndAwayTarget,
                                 boolean hasTackleTarget) {
        drawQuickActionSelector(selector, inventory, equippedWeapon, currentDopamine,
                hasAdjacentTarget, hasHitAndAwayTarget, hasTackleTarget, 0f);
    }

    /**
     * クイックアクション非表示時にアニメ状態を初期化する（Issue #631）。
     * {@code MallScreen.render()} の非表示分岐（{@code !showPlayOverlays || !quickActionSelector.isOpen()}）
     * および {@link #drawQuickActionSelector} の防御分岐から呼ばれる。
     */
    void resetQuickActionAnimState() {
        quickAnimTime = 0f;
        quickPrevMode = QuickActionSelector.Mode.NONE;
        quickPrevSlot = -1;
        quickPrevItemIndex = -1;
        quickPrevSkill = -1;
        quickItemScrollTimer = 0f;
        quickSkillScrollTimer = 0f;
        quickSkillScrollDir = 0;
    }

    /**
     * クイックアクションの選択変化検出とアニメタイマー更新を行う（Issue #319 / #631）。
     */
    void updateQuickActionAnimState(QuickActionSelector selector, float delta) {
        if (selector == null || !selector.isOpen()) {
            resetQuickActionAnimState();
            return;
        }
        float dt = Math.max(0f, Math.min(0.1f, delta));
        quickAnimTime += dt;

        QuickActionSelector.Mode mode = selector.mode();
        boolean isItemMode = (mode == QuickActionSelector.Mode.ITEM);
        boolean isSkillMode = (mode == QuickActionSelector.Mode.DP_SKILL);
        int selSlot = isItemMode ? selector.selectedSlot() : -1;
        int selItemIdx = isItemMode ? selector.selectedIndex() : -1;
        int selSkill = isSkillMode ? selector.selectedDpSkill() : -1;

        // 選択変化を検出して帯スクロールアニメをトリガー
        if (quickPrevMode == QuickActionSelector.Mode.NONE) {
            quickAnimTime = 0f;
            quickItemScrollTimer = 0f;
            quickSkillScrollTimer = 0f;
        } else {
            if (isItemMode && (quickPrevMode != QuickActionSelector.Mode.ITEM
                    || selSlot != quickPrevSlot || selItemIdx != quickPrevItemIndex)) {
                quickItemScrollTimer = QUICK_BELT_SCROLL_DURATION;
            }
            if (isSkillMode && (quickPrevMode != QuickActionSelector.Mode.DP_SKILL
                    || selSkill != quickPrevSkill)) {
                int diff = 1;
                if (quickPrevMode == QuickActionSelector.Mode.DP_SKILL && quickPrevSkill >= 0) {
                    int nextUp = (quickPrevSkill + 1) % QuickActionSelector.DP_SKILL_COUNT;
                    diff = (selSkill == nextUp) ? 1 : -1;
                } else if (selSkill == QuickActionSelector.DP_SKILL_COUNT - 1) {
                    diff = -1;
                }
                quickSkillScrollDir = diff;
                quickSkillScrollTimer = QUICK_BELT_SCROLL_DURATION;
            }
        }
        quickPrevMode = mode;
        quickPrevSlot = selSlot;
        quickPrevItemIndex = selItemIdx;
        quickPrevSkill = selSkill;
        if (quickItemScrollTimer > 0f) {
            quickItemScrollTimer = Math.max(0f, quickItemScrollTimer - dt);
        }
        if (quickSkillScrollTimer > 0f) {
            quickSkillScrollTimer = Math.max(0f, quickSkillScrollTimer - dt);
        }
    }

    /**
     * L1集約クイックアクションオーバーレイを描画する（Issue #261 / #319 / #330 / #333）。
     * 左アイテム十字（帯スクロール）＋右スキル縦リスト＋下詳細帯を隙間なく隣接配置し、
     * アイテム選択中は左＋下を青L字、スキル選択中は右＋下を赤逆L字で連結強調する。
     */
    void drawQuickActionSelector(QuickActionSelector selector,
                                 List<Item> inventory,
                                 Item equippedWeapon,
                                 float currentDopamine,
                                 boolean hasAdjacentTarget,
                                 boolean hasHitAndAwayTarget,
                                 boolean hasTackleTarget,
                                 float delta) {
        if (selector == null || !selector.isOpen()) {
            resetQuickActionAnimState();
            return;
        }
        updateQuickActionAnimState(selector, delta);
        QuickActionSelector.Mode mode = selector.mode();
        boolean isItemMode = (mode == QuickActionSelector.Mode.ITEM);
        boolean isSkillMode = (mode == QuickActionSelector.Mode.DP_SKILL);
        int selSlot = isItemMode ? selector.selectedSlot() : -1;
        int selSkill = isSkillMode ? selector.selectedDpSkill() : -1;

        float itemScrollProgress = QUICK_BELT_SCROLL_DURATION > 0f
                ? quickBeltEaseOut(quickItemScrollTimer / QUICK_BELT_SCROLL_DURATION) : 0f;
        float skillScrollProgress = QUICK_BELT_SCROLL_DURATION > 0f
                ? quickBeltEaseOut(quickSkillScrollTimer / QUICK_BELT_SCROLL_DURATION) : 0f;

        float cx = camera.position.x;
        float cy = camera.position.y;
        QuickActionLayout lay = computeQuickActionLayout(cx, cy, quickLayoutBuf);

        // スロットごとのアイテム一覧（スロット別4バッファ再利用）と選択可能状態
        ArrayList<Item>[] slotLists = quickSlotLists;
        for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
            QuickActionSelector.fillItemsForSlot(s, inventory, equippedWeapon, slotLists[s]);
        }
        Item selectedItem = (isItemMode && selSlot >= 0 && selSlot < QuickActionSelector.SLOT_COUNT)
                ? selector.selectedItemFromSlotList(slotLists[selSlot])
                : null;
        boolean selectedItemUsable = selectedItem != null
                && QuickActionSelector.isItemUsable(selectedItem, equippedWeapon, hasAdjacentTarget);

        boolean[] skillUsable = quickSkillUsable;
        for (int i = 0; i < QuickActionSelector.DP_SKILL_COUNT; i++) {
            skillUsable[i] = QuickActionSelector.isDpSkillUsable(
                    i, currentDopamine, hasHitAndAwayTarget, hasTackleTarget);
        }
        boolean selUsable = (isItemMode && selectedItemUsable)
                || (isSkillMode && selSkill >= 0 && selSkill < skillUsable.length && skillUsable[selSkill]);

        BitmapFont titleFont = Fonts.font;
        BitmapFont headFont = Fonts.hudFont;
        BitmapFont smallFont = Fonts.hudSmallFont;
        TextWidthMeasurer titleMeasurer = fontWidthMeasurer(titleFont);
        TextWidthMeasurer headMeasurer = fontWidthMeasurer(headFont);
        TextWidthMeasurer smallMeasurer = fontWidthMeasurer(smallFont);
        quickActionCache.updateAssets(Localization.getLanguage(), titleFont, headFont, smallFont);
        quickActionCache.updateGroupChips(smallMeasurer);
        quickActionCache.updateBadgeWidths(headMeasurer);
        String[] skillLabels = quickActionCache.skillLabels;

        // グループ名チップの配置計算（枠線を一部消す位置とテキスト描画で共有・キャッシュ再利用）
        String[] groupLabels = quickActionCache.groupLabels;
        float[] chipX = quickChipX;
        float[] chipY = quickChipY;
        float[] chipW = quickActionCache.chipW;
        float chipH = 22f;
        for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
            float w = chipW[s];
            float sx = lay.slotX[s];
            float sy = lay.slotY[s];
            float sw = lay.slotW[s];
            float sh = lay.slotH[s];
            if (s == QuickActionSelector.DIR_UP) {
                chipX[s] = sx + (sw - w) / 2f;
                chipY[s] = sy + sh - chipH / 2f;
            } else if (s == QuickActionSelector.DIR_DOWN) {
                chipX[s] = sx + (sw - w) / 2f;
                chipY[s] = sy - chipH / 2f;
            } else if (s == QuickActionSelector.DIR_LEFT) {
                // ガジェットは上辺左
                chipX[s] = sx + 14f;
                chipY[s] = sy + sh - chipH / 2f;
            } else {
                // 投擲は上辺右
                chipX[s] = sx + sw - w - 14f;
                chipY[s] = sy + sh - chipH / 2f;
            }
        }

        // ---- 1. 図形パス ----
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        // パネル全体シャドウ
        shapes.setColor(QUICK_SHADOW);
        shapes.rect(lay.panelX + 5f, lay.panelY - 7f, lay.panelW, lay.panelH);

        // 3エリア背景塗り（隙間なし・L字/逆L字は同色で連結）
        shapes.setColor(isItemMode ? QUICK_ITEM_BG_ACTIVE : QUICK_ITEM_BG_DIM);
        shapes.rect(lay.leftX, lay.leftY, lay.leftW, lay.leftH);
        shapes.setColor(isSkillMode ? QUICK_SKILL_BG_ACTIVE : QUICK_SKILL_BG_DIM);
        shapes.rect(lay.rightX, lay.rightY, lay.rightW, lay.rightH);
        shapes.setColor(isItemMode ? QUICK_ITEM_BG_ACTIVE
                : (isSkillMode ? QUICK_SKILL_BG_ACTIVE : QUICK_BOTTOM_BG_DIM));
        shapes.rect(lay.bottomX, lay.bottomY, lay.bottomW, lay.bottomH);

        // 3エリア外枠・L字／逆L字ボーダー
        float borderT = 2f;
        if (isItemMode) {
            // 非選択（右エリア）の控えめ外枠
            shapes.setColor(QUICK_BORDER_DIM);
            shapes.rect(lay.rightX, lay.rightY + lay.rightH - 1.5f, lay.rightW, 1.5f);
            shapes.rect(lay.rightX + lay.rightW - 1.5f, lay.rightY, 1.5f, lay.rightH);
            // 青L字（左エリア＋下帯）の外周を一体で囲む（左と下の境界線は描かない）
            shapes.setColor(QUICK_BORDER_ITEM_ACTIVE);
            shapes.rect(lay.leftX, lay.leftY + lay.leftH - borderT, lay.leftW, borderT); // 左エリア上辺
            shapes.rect(lay.leftX, lay.bottomY, borderT, lay.panelH);                    // 全体左辺
            shapes.rect(lay.bottomX, lay.bottomY, lay.bottomW, borderT);                 // 全体下辺
            shapes.rect(lay.bottomX + lay.bottomW - borderT, lay.bottomY, borderT, lay.bottomH); // 下帯右辺
            shapes.rect(lay.rightX, lay.bottomY + lay.bottomH - borderT, lay.rightW, borderT);   // 下帯右上段差
            shapes.rect(lay.rightX - borderT / 2f, lay.leftY, borderT, lay.leftH);               // 左右境界線
        } else if (isSkillMode) {
            // 非選択（左エリア）の控えめ外枠
            shapes.setColor(QUICK_BORDER_DIM);
            shapes.rect(lay.leftX, lay.leftY + lay.leftH - 1.5f, lay.leftW, 1.5f);
            shapes.rect(lay.leftX, lay.leftY, 1.5f, lay.leftH);
            // 赤逆L字（右エリア＋下帯）の外周を一体で囲む（右と下の境界線は描かない）
            shapes.setColor(QUICK_BORDER_SKILL_ACTIVE);
            shapes.rect(lay.rightX, lay.rightY + lay.rightH - borderT, lay.rightW, borderT); // 右エリア上辺
            shapes.rect(lay.rightX + lay.rightW - borderT, lay.bottomY, borderT, lay.panelH); // 全体右辺
            shapes.rect(lay.bottomX, lay.bottomY, lay.bottomW, borderT);                     // 全体下辺
            shapes.rect(lay.bottomX, lay.bottomY, borderT, lay.bottomH);                     // 下帯左辺
            shapes.rect(lay.leftX, lay.bottomY + lay.bottomH - borderT, lay.leftW, borderT); // 下帯左上段差
            shapes.rect(lay.rightX - borderT / 2f, lay.rightY, borderT, lay.rightH);         // 左右境界線
        } else {
            // 未選択：全体を控えめなスレート細線で区切る
            shapes.setColor(QUICK_BORDER_DIM);
            drawHairlineRect(lay.panelX, lay.panelY, lay.panelW, lay.panelH, 1.5f);
            shapes.rect(lay.rightX, lay.leftY, 1.2f, lay.leftH);
            shapes.rect(lay.bottomX, lay.bottomY + lay.bottomH, lay.bottomW, 1.2f);
        }

        // アイテム4スロット（背景・枠線［グループ名部欠け］・アンカー［破線 or アンバーピル］・チップ）
        for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
            float sx = lay.slotX[s];
            float sy = lay.slotY[s];
            float sw = lay.slotW[s];
            float sh = lay.slotH[s];
            boolean selected = (s == selSlot);
            boolean gapOnTop = (s != QuickActionSelector.DIR_DOWN);

            // スロット背景
            shapes.setColor(selected ? QUICK_SLOT_BG_SELECTED : QUICK_SLOT_BG);
            shapes.rect(sx, sy, sw, sh);

            // スロット枠線（グループ名ラベル区間だけ途切れさせる）
            float gap0 = chipX[s] - 2f;
            float gap1 = chipX[s] + chipW[s] + 2f;
            if (selected) {
                shapes.setColor(QUICK_SLOT_BORDER_SELECTED);
                drawRectBorderWithGap(sx, sy, sw, sh, 2f, gapOnTop, gap0, gap1);
                drawRectBorderWithGap(sx + 4f, sy + 4f, sw - 8f, sh - 8f, 1f, gapOnTop, gap0, gap1);
            } else {
                shapes.setColor(QUICK_SLOT_BORDER);
                drawRectBorderWithGap(sx, sy, sw, sh, 1.2f, gapOnTop, gap0, gap1);
            }

            // アンカー領域（選択中はアンバーピル、未選択時は破線の空スロット）
            float pillX, pillY, pillW, pillH;
            if (s == QuickActionSelector.DIR_UP) {
                pillW = sw - 46f;
                pillH = 38f;
                pillX = sx + (sw - pillW) / 2f;
                pillY = sy + 12f;
            } else if (s == QuickActionSelector.DIR_DOWN) {
                pillW = sw - 46f;
                pillH = 38f;
                pillX = sx + (sw - pillW) / 2f;
                pillY = sy + sh - pillH - 12f;
            } else if (s == QuickActionSelector.DIR_LEFT) {
                pillW = 114f;
                pillH = 42f;
                pillX = sx + sw - pillW - 12f;
                pillY = sy + (sh - pillH) / 2f - 2f;
            } else {
                pillW = 114f;
                pillH = 42f;
                pillX = sx + 12f;
                pillY = sy + (sh - pillH) / 2f - 2f;
            }

            if (selected) {
                boolean hasItem = !slotLists[s].isEmpty();
                shapes.setColor(hasItem && selectedItemUsable ? QUICK_PILL_BG_USABLE : QUICK_PILL_BG_DISABLED);
                shapes.rect(pillX, pillY, pillW, pillH);
            } else {
                shapes.setColor(QUICK_SLOT_DASH_COLOR);
                drawDashedRect(pillX, pillY, pillW, pillH, 7f, 5f, 1.5f);
            }

            // グループ名チップ背景＋方向三角アイコン
            shapes.setColor(isItemMode ? QUICK_SLOT_CHIP_BG_ACTIVE : QUICK_SLOT_CHIP_BG_DIM);
            shapes.rect(chipX[s], chipY[s], chipW[s], chipH);
            shapes.setColor(QUICK_SLOT_CAT_TEXT);
            float triCy = chipY[s] + chipH / 2f;
            if (s == QuickActionSelector.DIR_RIGHT) {
                // 投擲▶（右側に三角）
                drawDirectionTriangle(chipX[s] + chipW[s] - 10f, triCy, 5f, s);
            } else {
                // ▲武器 / ◀ガジェット / ▼消耗品（左側に三角）
                drawDirectionTriangle(chipX[s] + 10f, triCy, 5f, s);
            }
        }

        // 右エリア：スキル縦リスト枠
        float sbX = lay.skillBoxX;
        float sbY = lay.skillBoxY;
        float sbW = lay.skillBoxW;
        float sbH = lay.skillBoxH;
        shapes.setColor(isSkillMode ? QUICK_SLOT_BG_SELECTED : QUICK_SLOT_BG);
        shapes.rect(sbX, sbY, sbW, sbH);
        if (isSkillMode) {
            shapes.setColor(QUICK_SLOT_BORDER_SELECTED);
            drawHairlineRect(sbX, sbY, sbW, sbH, 2f);
            drawHairlineRect(sbX + 4f, sbY + 4f, sbW - 8f, sbH - 8f, 1f);
        } else {
            shapes.setColor(QUICK_SLOT_BORDER);
            drawHairlineRect(sbX, sbY, sbW, sbH, 1.2f);
        }

        // スキル中央枠（未選択は破線、選択中はアンバーピル）
        float skPillW = sbW - 56f;
        float skPillH = 48f;
        float skPillX = sbX + (sbW - skPillW) / 2f;
        float skPillY = sbY + (sbH - skPillH) / 2f;
        if (isSkillMode) {
            shapes.setColor(selUsable ? QUICK_PILL_BG_USABLE : QUICK_PILL_BG_DISABLED);
            shapes.rect(skPillX, skPillY, skPillW, skPillH);
        } else {
            shapes.setColor(QUICK_SLOT_DASH_COLOR);
            drawDashedRect(skPillX, skPillY, skPillW, skPillH, 8f, 5f, 1.5f);
        }

        // ▲X（右寄せ）と ▼Y（左寄せ）のバッジ図形
        float xBadgeCx = sbX + sbW - 34f;
        float xBadgeCy = sbY + sbH - 34f;
        float yBadgeCx = sbX + 58f;
        float yBadgeCy = sbY + 34f;
        Color skillInnerBg = isSkillMode ? QUICK_SLOT_BG_SELECTED : QUICK_SLOT_BG;
        shapes.setColor(QUICK_SKILL_KEY_CYAN);
        drawDirectionTriangle(xBadgeCx - 28f, xBadgeCy, 7.5f, QuickActionSelector.DIR_UP);
        drawCircleRing(xBadgeCx, xBadgeCy, 16f, 2.2f, QUICK_SKILL_KEY_CYAN, skillInnerBg);

        shapes.setColor(QUICK_SKILL_KEY_CYAN);
        drawDirectionTriangle(yBadgeCx - 28f, yBadgeCy, 7.5f, QuickActionSelector.DIR_DOWN);
        drawCircleRing(yBadgeCx, yBadgeCy, 16f, 2.2f, QUICK_SKILL_KEY_CYAN, skillInnerBg);

        // 下帯右側：A 決定ボタン（未選択／使用不可はグレー減光、選択中かつ使用可能は点滅グロウ）
        float confirmBlink = quickConfirmBlinkAlpha(quickAnimTime);
        if (selUsable) {
            shapes.setColor(QUICK_CONFIRM_GLOW.r, QUICK_CONFIRM_GLOW.g, QUICK_CONFIRM_GLOW.b,
                    0.18f + 0.24f * (confirmBlink - 0.62f) / 0.38f);
            shapes.circle(lay.confirmCx, lay.confirmCy, lay.confirmR + 14f, 32);
            shapes.setColor(QUICK_CONFIRM_GLOW.r, QUICK_CONFIRM_GLOW.g, QUICK_CONFIRM_GLOW.b,
                    0.32f + 0.30f * (confirmBlink - 0.62f) / 0.38f);
            shapes.circle(lay.confirmCx, lay.confirmCy, lay.confirmR + 7f, 32);
            shapes.setColor(QUICK_CONFIRM_GREEN.r, QUICK_CONFIRM_GREEN.g, QUICK_CONFIRM_GREEN.b, confirmBlink);
            shapes.circle(lay.confirmCx, lay.confirmCy, lay.confirmR, 32);
        } else {
            drawCircleRing(lay.confirmCx, lay.confirmCy, lay.confirmR, 2f,
                    QUICK_CONFIRM_DIM_BORDER, QUICK_CONFIRM_DIM_BG);
        }

        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        // ---- 2. テキストパス ----
        batch.setProjectionMatrix(camera.combined);
        batch.begin();

        // エリアタイトル（「アイテム」「スキル」のみ。画面タイトルなし）
        headFont.setColor(isItemMode ? QUICK_AREA_ITEM_TITLE_ACTIVE : QUICK_AREA_ITEM_TITLE_DIM);
        headFont.draw(batch, quickActionCache.areaItemTitle, lay.leftX + 24f, lay.leftY + lay.leftH - 18f);
        headFont.setColor(isSkillMode ? QUICK_AREA_SKILL_TITLE_ACTIVE : QUICK_AREA_SKILL_TITLE_DIM);
        headFont.draw(batch, quickActionCache.areaSkillTitle, lay.rightX + 24f, lay.rightY + lay.rightH - 18f);

        // アイテム4スロットの帯テキスト＋枠グループ名
        for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
            float sx = lay.slotX[s];
            float sy = lay.slotY[s];
            float sw = lay.slotW[s];
            float sh = lay.slotH[s];
            boolean selected = (s == selSlot);
            List<Item> list = slotLists[s];
            int[] belt = quickItemBeltBuf;
            fillItemBeltIndices(list.size(), selected ? selector.selectedIndex() : 0, selected, belt);
            float scrollOff = selected ? itemScrollProgress : 0f;

            // グループ名テキスト（枠に被せたチップ内）
            smallFont.setColor(QUICK_SLOT_CAT_TEXT);
            float chipTextY = chipY[s] + chipH / 2f + smallFont.getCapHeight() / 2f;
            if (s == QuickActionSelector.DIR_RIGHT) {
                smallFont.draw(batch, groupLabels[s], chipX[s] + 7f, chipTextY);
            } else {
                smallFont.draw(batch, groupLabels[s], chipX[s] + 19f, chipTextY);
            }

            // 帯アイテム名（アイテム名のみ、端は薄くフェード）
            if (s == QuickActionSelector.DIR_UP || s == QuickActionSelector.DIR_DOWN) {
                boolean isUp = (s == QuickActionSelector.DIR_UP);
                float centerX = sx + sw / 2f;
                float maxW = sw - 34f;
                float anchorCy = isUp ? (sy + 12f + 19f) : (sy + sh - 12f - 19f);
                float stepY = isUp ? 36f : -36f;
                float animShiftY = stepY * scrollOff;

                for (int k = 0; k < 3; k++) {
                    int idx = belt[k];
                    if (idx < 0 || idx >= list.size()) {
                        quickActionCache.clearSlotLabel(s, k);
                        continue;
                    }
                    Item beltItem = list.get(idx);
                    float rowCy = anchorCy + stepY * k + animShiftY;
                    if (k == 0 && selected) {
                        headFont.setColor(selectedItemUsable ? QUICK_SLOT_INK_DARK : QUICK_DESC_USABLE_COLOR);
                        String txt = quickActionCache.slotLabel(s, k, beltItem, headFont, sw - 54f, headMeasurer);
                        headFont.draw(batch, txt, centerX - quickActionCache.slotLabelWidth(s, k) / 2f,
                                rowCy + headFont.getCapHeight() / 2f);
                    } else if (k == 1) {
                        smallFont.setColor(QUICK_SLOT_ITEM_TEXT);
                        String txt = quickActionCache.slotLabel(s, k, beltItem, smallFont, maxW, smallMeasurer);
                        smallFont.draw(batch, txt, centerX - quickActionCache.slotLabelWidth(s, k) / 2f,
                                rowCy + smallFont.getCapHeight() / 2f);
                    } else {
                        smallFont.setColor(QUICK_SLOT_ITEM_FADE);
                        String txt = quickActionCache.slotLabel(s, k, beltItem, smallFont, maxW, smallMeasurer);
                        smallFont.draw(batch, txt, centerX - quickActionCache.slotLabelWidth(s, k) / 2f,
                                rowCy + smallFont.getCapHeight() / 2f);
                    }
                }
            } else {
                // LEFT (ガジェット): アンカー右端、左へ next1, next2
                // RIGHT (投擲): アンカー左端、右へ next1, next2
                boolean isLeft = (s == QuickActionSelector.DIR_LEFT);
                float rowCy = sy + sh / 2f - 2f;
                float pillW = 114f;
                float anchorCx = isLeft ? (sx + sw - 12f - pillW / 2f) : (sx + 12f + pillW / 2f);
                float dirSign = isLeft ? -1f : 1f;
                float animShiftX = dirSign * 32f * scrollOff;

                // アンカー（k=0）
                if (belt[0] >= 0 && belt[0] < list.size() && selected) {
                    smallFont.setColor(selectedItemUsable ? QUICK_SLOT_INK_DARK : QUICK_DESC_USABLE_COLOR);
                    String txt = quickActionCache.slotLabel(s, 0, list.get(belt[0]), smallFont, pillW - 12f, smallMeasurer);
                    smallFont.draw(batch, txt,
                            anchorCx + animShiftX * 0.35f - quickActionCache.slotLabelWidth(s, 0) / 2f,
                            rowCy + smallFont.getCapHeight() / 2f);
                } else {
                    quickActionCache.clearSlotLabel(s, 0);
                }
                // 次（k=1）
                if (belt[1] >= 0 && belt[1] < list.size()) {
                    smallFont.setColor(QUICK_SLOT_ITEM_TEXT);
                    float nextW = 78f;
                    float nextCx = isLeft
                            ? (sx + sw - 12f - pillW - 44f + animShiftX * 0.5f)
                            : (sx + 12f + pillW + 44f + animShiftX * 0.5f);
                    String txt = quickActionCache.slotLabel(s, 1, list.get(belt[1]), smallFont, nextW, smallMeasurer);
                    smallFont.draw(batch, txt, nextCx - quickActionCache.slotLabelWidth(s, 1) / 2f,
                            rowCy + smallFont.getCapHeight() / 2f);
                } else {
                    quickActionCache.clearSlotLabel(s, 1);
                }
                // 次の次（k=2：端フェード）
                if (belt[2] >= 0 && belt[2] < list.size()) {
                    smallFont.setColor(QUICK_SLOT_ITEM_FADE);
                    float fadeW = 54f;
                    float fadeCx = isLeft ? (sx + 30f) : (sx + sw - 30f);
                    String txt = quickActionCache.slotLabel(s, 2, list.get(belt[2]), smallFont, fadeW, smallMeasurer);
                    smallFont.draw(batch, txt, fadeCx - quickActionCache.slotLabelWidth(s, 2) / 2f,
                            rowCy + smallFont.getCapHeight() / 2f);
                } else {
                    quickActionCache.clearSlotLabel(s, 2);
                }
            }
        }

        // 右エリア：スキル縦リストのテキスト（▲X / 前 / 選択中 / 次 / ▼Y）
        headFont.setColor(QUICK_SKILL_KEY_CYAN);
        headFont.draw(batch, "X", xBadgeCx - quickActionCache.badgeWidthX / 2f,
                xBadgeCy + headFont.getCapHeight() / 2f);
        headFont.draw(batch, "Y", yBadgeCx - quickActionCache.badgeWidthY / 2f,
                yBadgeCy + headFont.getCapHeight() / 2f);

        int[] skillBelt = quickSkillBeltBuf;
        fillSkillBeltIndices(QuickActionSelector.DP_SKILL_COUNT, selSkill, isSkillMode, skillBelt);
        float skillCenterX = sbX + sbW / 2f;
        float skillCenterY = skPillY + skPillH / 2f;
        float skillShiftY = isSkillMode ? (quickSkillScrollDir * 24f * skillScrollProgress) : 0f;

        if (skillBelt[0] >= 0 && skillBelt[0] < skillLabels.length) {
            smallFont.setColor(QUICK_SLOT_ITEM_TEXT);
            String txt = quickActionCache.skillLabel(0, skillBelt[0], skillLabels[skillBelt[0]], smallFont, sbW - 40f, smallMeasurer);
            smallFont.draw(batch, txt, skillCenterX - quickActionCache.skillLabelWidth(0) / 2f,
                    skillCenterY + 58f + skillShiftY + smallFont.getCapHeight() / 2f);
        } else {
            quickActionCache.clearSkillLabel(0);
        }
        if (skillBelt[1] >= 0 && skillBelt[1] < skillLabels.length && isSkillMode) {
            headFont.setColor(selUsable ? QUICK_SLOT_INK_DARK : QUICK_DESC_USABLE_COLOR);
            String txt = quickActionCache.skillLabel(1, skillBelt[1], skillLabels[skillBelt[1]], headFont, skPillW - 18f, headMeasurer);
            headFont.draw(batch, txt, skillCenterX - quickActionCache.skillLabelWidth(1) / 2f,
                    skillCenterY + skillShiftY * 0.4f + headFont.getCapHeight() / 2f);
        } else {
            quickActionCache.clearSkillLabel(1);
        }
        if (skillBelt[2] >= 0 && skillBelt[2] < skillLabels.length) {
            smallFont.setColor(QUICK_SLOT_ITEM_TEXT);
            String txt = quickActionCache.skillLabel(2, skillBelt[2], skillLabels[skillBelt[2]], smallFont, sbW - 40f, smallMeasurer);
            smallFont.draw(batch, txt, skillCenterX - quickActionCache.skillLabelWidth(2) / 2f,
                    skillCenterY - 58f + skillShiftY + smallFont.getCapHeight() / 2f);
        } else {
            quickActionCache.clearSkillLabel(2);
        }

        // 下帯：詳細表示（左＝カテゴリ＆名前、中央＝説明＆所持数/消費DP、右＝A決定）
        float bottomTopY = lay.bottomY + lay.bottomH;
        if (isItemMode) {
            if (selectedItem == null) {
                smallFont.setColor(QUICK_AREA_ITEM_TITLE_ACTIVE);
                smallFont.draw(batch, groupLabels[selSlot], lay.detailLeftX, bottomTopY - 24f);
                titleFont.setColor(QUICK_TITLE_DISABLED_COLOR);
                titleFont.draw(batch, quickActionCache.emptyTitle(lay.detailLeftW, titleMeasurer),
                        lay.detailLeftX, bottomTopY - 58f);
                smallFont.setColor(QUICK_SUB_TEXT_COLOR);
                smallFont.draw(batch, quickActionCache.cancelLabel, lay.detailMidX, lay.bottomY + 30f);
            } else {
                smallFont.setColor(QUICK_AREA_ITEM_TITLE_ACTIVE);
                smallFont.draw(batch, selectedItem.kind.category().label(), lay.detailLeftX, bottomTopY - 24f);
                quickActionCache.updateItemTitle(selectedItem, titleFont, headFont, lay.detailLeftW,
                        titleMeasurer, headMeasurer);
                BitmapFont nameFont = quickActionCache.itemTitleFont;
                nameFont.setColor(selectedItemUsable ? Color.WHITE : QUICK_TITLE_DISABLED_COLOR);
                nameFont.draw(batch, quickActionCache.itemTitleText,
                        lay.detailLeftX, bottomTopY - 58f);

                // 説明文（最大2行折り返し）
                Color descColor = selectedItemUsable ? QUICK_DESC_USABLE_COLOR : QUICK_DESC_DISABLED_COLOR;
                quickActionCache.updateItemDesc(selectedItem, headFont, lay.detailMidW,
                        selectedItemUsable, descColor);
                headFont.setColor(descColor);
                headFont.draw(batch, quickActionCache.itemDescLayout, lay.detailMidX, bottomTopY - 24f);

                // 所持数（使用不可時のみ補足）
                int qty = QuickActionSelector.countKindInSlot(selSlot, selectedItem.kind, inventory, equippedWeapon);
                String ownedText = quickActionCache.ownedText(qty, selectedItemUsable);
                smallFont.setColor(selectedItemUsable ? QUICK_SUB_TEXT_COLOR : QUICK_META_DISABLED_COLOR);
                smallFont.draw(batch, ownedText, lay.detailMidX, lay.bottomY + 30f);
            }
        } else if (isSkillMode) {
            // スキル選択時：上段のカテゴリ重複タグは出さず空欄（将来の系統表示用）
            int skillSlot = (selSkill == QuickActionSelector.DP_SKILL_HIT_AND_AWAY) ? 0 : 1;
            String skillTitle = skillLabels[skillSlot];
            String skillDesc = quickActionCache.skillDescs[skillSlot];
            quickActionCache.updateSkillTitle(selSkill, skillTitle, titleFont, headFont,
                    lay.detailLeftW, titleMeasurer, headMeasurer);
            BitmapFont nameFont = quickActionCache.skillDetailFont;
            nameFont.setColor(selUsable ? Color.WHITE : QUICK_TITLE_DISABLED_COLOR);
            nameFont.draw(batch, quickActionCache.skillDetailTitleText,
                    lay.detailLeftX, lay.bottomY + lay.bottomH / 2f + nameFont.getCapHeight() / 2f - 4f);

            Color descColor = selUsable ? QUICK_DESC_USABLE_COLOR : QUICK_DESC_DISABLED_COLOR;
            quickActionCache.updateSkillDesc(selSkill, skillDesc, headFont, lay.detailMidW, selUsable, descColor);
            headFont.setColor(descColor);
            headFont.draw(batch, quickActionCache.skillDescLayout, lay.detailMidX, bottomTopY - 24f);

            int cost = QuickActionSelector.dpSkillCost(selSkill);
            String costText = quickActionCache.skillCostText(cost, selUsable);
            smallFont.setColor(selUsable ? QUICK_SUB_TEXT_COLOR : QUICK_META_DISABLED_COLOR);
            smallFont.draw(batch, costText, lay.detailMidX, lay.bottomY + 30f);
        } else {
            // 未選択時の下帯：「方向キー / X・Y で選択」＋説明文＋小さく「L1を離すとキャンセル」
            headFont.setColor(Color.WHITE);
            headFont.draw(batch, quickActionCache.unselectedTitle(lay.detailLeftW, headMeasurer),
                    lay.detailLeftX, lay.bottomY + lay.bottomH / 2f + headFont.getCapHeight() / 2f - 4f);

            headFont.setColor(QUICK_DESC_USABLE_COLOR);
            GlyphLayout unselectedLayout = quickActionCache.unselectedDesc(
                    headFont, lay.detailMidW, QUICK_DESC_USABLE_COLOR);
            headFont.draw(batch, unselectedLayout, lay.detailMidX, bottomTopY - 24f);

            smallFont.setColor(QUICK_SUB_TEXT_COLOR);
            smallFont.draw(batch, quickActionCache.cancelLabel, lay.detailMidX, lay.bottomY + 30f);
        }

        // A 決定ボタンテキスト
        headFont.setColor(selUsable ? QUICK_SLOT_INK_DARK : QUICK_CONFIRM_DIM_TEXT);
        headFont.draw(batch, "A", lay.confirmCx - quickActionCache.badgeWidthA / 2f,
                lay.confirmCy + headFont.getCapHeight() / 2f);
        headFont.setColor(selUsable ? Color.WHITE : QUICK_CONFIRM_DIM_TEXT);
        headFont.draw(batch, quickActionCache.confirmLabel,
                lay.confirmCx + lay.confirmR + 12f, lay.confirmCy + headFont.getCapHeight() / 2f);

        titleFont.setColor(Color.WHITE);
        headFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
        batch.end();
    }

    TextWidthMeasurer fontWidthMeasurer(BitmapFont font) {
        for (int i = 0; i < fontMeasurerCache.size(); i++) {
            FontTextWidthMeasurer cached = fontMeasurerCache.get(i);
            if (cached.font == font) {
                return cached;
            }
        }
        FontTextWidthMeasurer created = new FontTextWidthMeasurer(font, layout);
        fontMeasurerCache.add(created);
        return created;
    }

    /** 透過済みスプラッシュの上半身（上部58%）を左下基準で描画する（Issue #280）。 */
    private void drawStoryBust(Texture tex, float x, float bottomY) {
        int tw = tex.getWidth();
        int th = tex.getHeight();
        if (tw <= 0 || th <= 0) {
            return;
        }
        int cropH = Math.max(1, Math.round(th * STORY_BUST_CROP));
        float[] size = storyBustSize(tw, th);
        batch.draw(tex, x, bottomY, size[0], size[1], 0, 0, tw, cropH, false, false);
    }

    /** Texture をアスペクト比維持で枠内中央に描画する（Issue #286）。 */
    private void drawCenteredTexture(Texture tex, float x, float y, float w, float h) {
        if (tex == null || tex.getWidth() <= 0 || tex.getHeight() <= 0) {
            return;
        }
        float rw = tex.getWidth();
        float rh = tex.getHeight();
        float scale = Math.min(w / rw, h / rh);
        float dw = rw * scale;
        float dh = rh * scale;
        batch.draw(tex,
                x + (w - dw) * 0.5f,
                y + (h - dh) * 0.5f,
                dw, dh);
    }

    /** TextureRegion をアスペクト比維持で枠内中央に描画する。 */
    private void drawCenteredRegion(TextureRegion region, float x, float y, float w, float h) {
        if (region == null || region.getRegionWidth() <= 0 || region.getRegionHeight() <= 0) {
            return;
        }
        float rw = region.getRegionWidth();
        float rh = region.getRegionHeight();
        float scale = Math.min(w / rw, h / rh);
        float dw = rw * scale;
        float dh = rh * scale;
        batch.draw(region,
                x + (w - dw) / 2f,
                y + (h - dh) / 2f,
                dw, dh);
    }

    /** ShapeRenderer（Filled）で矩形の細枠を描く。 */
    private void drawRectBorder(float x, float y, float w, float h, float t,
                                float r, float g, float b, float a) {
        shapes.setColor(r, g, b, a);
        shapes.rect(x, y + h - t, w, t);
        shapes.rect(x, y, w, t);
        shapes.rect(x, y, t, h);
        shapes.rect(x + w - t, y, t, h);
    }

    private void drawCentered(BitmapFont f, String text, float cx, float y) {
        layout.setText(f, text);
        f.draw(batch, text, cx - layout.width / 2f, y);
    }
}
