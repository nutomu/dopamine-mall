package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/**
 * ゲーム全体のUIデザインシステム共通定数・描画プリミティブ（Issue #453）。
 *
 * <p>基本テイストは「モールの案内表示 × レトロゲームの明快なコントラスト」。
 * 明るい下層・暗い中上層・停電フロアのいずれでも視認性を保てる半透明暗色パネルを基準とし、
 * 画面ごとの任意RGB・余白・ボーダー指定を減らすための単一ソースを提供する。
 *
 * <p>全カラー定数および描画ヘルパーはゼロGC・GWT（HTML5）互換を維持する。
 */
public final class UiTheme {

    // ---- 余白・サイズ基本単位（8pxグリッド / 4px半刻み） ----
    public static final float SPACE_XS = 4f;
    public static final float SPACE_SM = 8f;
    public static final float SPACE_MD = 16f;
    public static final float SPACE_LG = 24f;

    public static final float PANEL_PAD_X = 20f;
    public static final float PANEL_PAD_Y = 16f;
    public static final float ROW_H_STANDARD = 32f;
    public static final float ROW_H_COMPACT = 28f;

    public static final float BORDER_HAIRLINE = 1.5f;
    public static final float BORDER_THIN = 1.2f;
    public static final float PANEL_SHEEN_H = 2f;
    public static final float TAB_ACCENT_H = 3f;
    public static final float SELECTION_ACCENT_W = 3f;
    public static final float BADGE_H = 22f;

    // ---- フォント階層（Fonts.java の3段階等倍ルールに準拠） ----
    public static final int FONT_SIZE_HEADING = 32;
    public static final int FONT_SIZE_BODY = 24;
    public static final int FONT_SIZE_SUB = 16;

    /** 用途別フォントロール（3段階固定。ビットマップフォントの縮小描画禁止方針に準拠）。 */
    public enum FontRole {
        /** タイトル・ゲームオーバー・大見出し（32px）。 */
        HEADING(FONT_SIZE_HEADING),
        /** メニュー項目・一覧本文・パネル見出し・タブ（24px）。 */
        BODY(FONT_SIZE_BODY),
        /** HUD補助・テーブル詳細列・フッター・バッジ（16px）。 */
        SUB(FONT_SIZE_SUB);

        private final int nominalPx;

        FontRole(int nominalPx) {
            this.nominalPx = nominalPx;
        }

        public int nominalPx() {
            return nominalPx;
        }
    }

    /** 用途ロールに対応する {@link BitmapFont} を返す（未ロード時は null）。 */
    public static BitmapFont fontFor(FontRole role) {
        if (role == FontRole.HEADING) {
            return Fonts.font;
        }
        if (role == FontRole.SUB) {
            return Fonts.hudSmallFont;
        }
        return Fonts.hudFont;
    }

    // ---- サーフェス・ボーダー・区切り線 ----
    /** 標準モーダル／一覧パネル背景（半透明暗色）。 */
    public static final Color PANEL_BG = new Color(0.03f, 0.04f, 0.08f, 0.92f);
    /** オーバーレイ型パネル背景（持ち物一覧など）。 */
    public static final Color PANEL_BG_OVERLAY = new Color(0.03f, 0.04f, 0.08f, 0.90f);
    /** タイトル画面メニューパネル背景（背景イラストを活かす半透明暗色）。 */
    public static final Color PANEL_BG_TITLE = new Color(0.03f, 0.04f, 0.08f, 0.72f);
    /** パネル上端のほのかなガラス光沢ライン。 */
    public static final Color PANEL_SHEEN = new Color(1.00f, 1.00f, 1.00f, 0.06f);
    /** 統一パネル外枠・区切り線カラー。 */
    public static final Color BORDER_SUBTLE = new Color(0.45f, 0.55f, 0.72f, 0.45f);
    /** パネル内水平・垂直区切り線カラー。 */
    public static final Color DIVIDER = new Color(0.45f, 0.55f, 0.72f, 0.45f);
    /** 立ち絵・プレビュー枠の薄スレート背景（黒シルエット視認用）。 */
    public static final Color ART_FRAME_BG = new Color(0.18f, 0.21f, 0.27f, 0.96f);

    // ---- テキスト階層 ----
    /** 主要本文・通常項目。 */
    public static final Color TEXT_PRIMARY = new Color(1.00f, 1.00f, 1.00f, 1.00f);
    /** 効果説明・副本文。 */
    public static final Color TEXT_SECONDARY = new Color(0.88f, 0.92f, 0.98f, 1.00f);
    /** ヘッダー補助情報（現在装備行など）。 */
    public static final Color TEXT_HEADER_INFO = new Color(0.76f, 0.84f, 0.94f, 0.96f);
    /** 非アクティブタブ・控えめなラベル。 */
    public static final Color TEXT_MUTED = new Color(0.72f, 0.76f, 0.84f, 0.92f);
    /** メタ情報・カテゴリ・操作ヒント。 */
    public static final Color TEXT_META = new Color(0.70f, 0.78f, 0.88f, 0.95f);
    /** 無効項目・未遭遇項目。 */
    public static final Color TEXT_DISABLED = new Color(0.56f, 0.58f, 0.64f, 1.00f);

    // ---- 選択状態・アクティブタブ ----
    /** 選択行の半透明ハイライト背景。 */
    public static final Color SELECT_BG = new Color(1.00f, 0.85f, 0.20f, 0.22f);
    /** 選択行左端およびアクティブタブ下端のアクセントバー。 */
    public static final Color SELECT_ACCENT = new Color(1.00f, 0.88f, 0.35f, 0.95f);
    /** 選択中テキスト・パネル見出しの主強調色（黄）。 */
    public static final Color SELECT_TEXT = new Color(1.00f, 1.00f, 0.00f, 1.00f);
    /** 選択行内の補助列テキスト（解放条件など）。 */
    public static final Color SELECT_SUB_TEXT = new Color(1.00f, 0.95f, 0.65f, 1.00f);
    /** アクティブタブ背景。 */
    public static final Color TAB_ACTIVE_BG = new Color(1.00f, 0.85f, 0.28f, 0.22f);
    /** アクティブタブ文字色。 */
    public static final Color TAB_ACTIVE_TEXT = new Color(1.00f, 0.94f, 0.55f, 1.00f);

    // ---- セマンティック状態カラー ----
    /** 装備中テキスト・コンプリート済み表示（シアン）。 */
    public static final Color EQUIPPED_TEXT = new Color(0.00f, 1.00f, 1.00f, 1.00f);
    /** 装備中ピルバッジ塗り。 */
    public static final Color EQUIPPED_BADGE_BG = new Color(0.10f, 0.70f, 0.85f, 0.28f);
    /** 装備中ピルバッジ枠。 */
    public static final Color EQUIPPED_BADGE_BORDER = new Color(0.30f, 0.90f, 1.00f, 0.92f);
    /** 警告・次ラン反映注記・重要通知（ゴールド）。 */
    public static final Color WARNING_TEXT = new Color(1.00f, 0.84f, 0.00f, 1.00f);
    /** 危険・呪い／マイナス強化アイテム（サーモン赤）。 */
    public static final Color DANGER_TEXT = new Color(0.98f, 0.50f, 0.45f, 1.00f);
    /** 回復・ポジティブ効果（緑）。 */
    public static final Color HEAL_TEXT = new Color(0.42f, 0.92f, 0.56f, 1.00f);
    /** 所持金・価格（アンバーゴールド）。 */
    public static final Color GOLD_TEXT = new Color(1.00f, 0.86f, 0.32f, 1.00f);

    private UiTheme() {
    }

    /**
     * 一覧行のテキスト色を共通優先順位で決定する。
     * 優先順: 選択中 &gt; 危険（マイナス強化等） &gt; 装備中 &gt; 無効 &gt; 通常。
     */
    public static Color rowTextColor(boolean selected, boolean danger,
                                     boolean equipped, boolean disabled) {
        if (selected) {
            return SELECT_TEXT;
        }
        if (danger) {
            return DANGER_TEXT;
        }
        if (equipped) {
            return EQUIPPED_TEXT;
        }
        if (disabled) {
            return TEXT_DISABLED;
        }
        return TEXT_PRIMARY;
    }

    /**
     * アイテム一覧行の行頭 {@code [E]} マーカー色を返す（Issue #501 / #506）。
     * 選択可能行は選択・劣化状態によらず常に {@link #EQUIPPED_TEXT}（青/シアン）とし、
     * 選択不可行は A案として {@link #TEXT_DISABLED}（グレー）へ落として選択不可を優先表示する。
     * 持ち物一覧（{@code drawInventory}）には選択不可行が存在しないため、常に {@code selectable = true} を渡す。
     */
    public static Color equippedMarkerColor(boolean selectable) {
        return selectable ? EQUIPPED_TEXT : TEXT_DISABLED;
    }

    /**
     * アイテム一覧行の本体名テキスト色を返す（Issue #501 / #506）。
     * {@code [E]} マーカーは {@link #equippedMarkerColor(boolean)} で別色描画する前提のため、
     * 選択可能行では装備中フラグを色へ混ぜず {@link #rowTextColor(boolean, boolean, boolean, boolean)}
     * に委譲する（選択=黄 &gt; 劣化=赤 &gt; 通常=白）。選択不可行は {@link #TEXT_DISABLED}（グレー）。
     */
    public static Color itemRowBodyColor(boolean selected, boolean danger, boolean selectable) {
        return selectable ? rowTextColor(selected, danger, false, false) : TEXT_DISABLED;
    }

    /**
     * 統一デザインの半透明暗色パネル（背景＋上端ほのかな光沢＋4辺ヘアライン枠）を
     * {@link ShapeRenderer}（Filled開始済み）へ描画する。
     */
    public static void drawPanel(ShapeRenderer shapes, float x, float yBottom,
                                 float w, float h, Color bg) {
        if (shapes == null || w <= 0f || h <= 0f) {
            return;
        }
        Color fill = bg != null ? bg : PANEL_BG;
        shapes.setColor(fill);
        shapes.rect(x, yBottom, w, h);

        // 上端のほのかなガラス光沢
        shapes.setColor(PANEL_SHEEN);
        shapes.rect(x + BORDER_HAIRLINE,
                yBottom + h - BORDER_HAIRLINE - PANEL_SHEEN_H,
                Math.max(0f, w - BORDER_HAIRLINE * 2f),
                PANEL_SHEEN_H);

        // 4辺ヘアライン枠
        shapes.setColor(BORDER_SUBTLE);
        shapes.rect(x, yBottom + h - BORDER_HAIRLINE, w, BORDER_HAIRLINE);
        shapes.rect(x, yBottom, w, BORDER_HAIRLINE);
        shapes.rect(x, yBottom, BORDER_HAIRLINE, h);
        shapes.rect(x + w - BORDER_HAIRLINE, yBottom, BORDER_HAIRLINE, h);
    }

    /**
     * 統一デザインの半透明暗色パネルを {@link SpriteBatch} + {@code whitePixel} へ単一パス描画する。
     */
    public static void drawPanelBatch(SpriteBatch batch, Texture whitePixel,
                                      float x, float yBottom, float w, float h, Color bg) {
        if (batch == null || whitePixel == null || w <= 0f || h <= 0f) {
            return;
        }
        Color fill = bg != null ? bg : PANEL_BG;
        batch.setColor(fill);
        batch.draw(whitePixel, x, yBottom, w, h);

        batch.setColor(PANEL_SHEEN);
        batch.draw(whitePixel, x + BORDER_HAIRLINE,
                yBottom + h - BORDER_HAIRLINE - PANEL_SHEEN_H,
                Math.max(0f, w - BORDER_HAIRLINE * 2f),
                PANEL_SHEEN_H);

        batch.setColor(BORDER_SUBTLE);
        batch.draw(whitePixel, x, yBottom + h - BORDER_HAIRLINE, w, BORDER_HAIRLINE);
        batch.draw(whitePixel, x, yBottom, w, BORDER_HAIRLINE);
        batch.draw(whitePixel, x, yBottom, BORDER_HAIRLINE, h);
        batch.draw(whitePixel, x + w - BORDER_HAIRLINE, yBottom, BORDER_HAIRLINE, h);
        batch.setColor(Color.WHITE);
    }

    /**
     * 統一デザインの選択行ハイライト（半透明黄背景＋左端3pxアクセントバー）を描画する。
     */
    public static void drawSelectionRow(ShapeRenderer shapes, float x, float yBottom,
                                        float w, float h) {
        if (shapes == null || w <= 0f || h <= 0f) {
            return;
        }
        shapes.setColor(SELECT_BG);
        shapes.rect(x, yBottom, w, h);
        shapes.setColor(SELECT_ACCENT);
        shapes.rect(x, yBottom, Math.min(SELECTION_ACCENT_W, w), h);
    }

    /**
     * アクティブタブのハイライト（半透明背景＋下端3pxアクセントバー）を描画する。
     */
    public static void drawActiveTabHighlight(ShapeRenderer shapes, float x, float yBottom,
                                              float w, float h) {
        if (shapes == null || w <= 0f || h <= 0f) {
            return;
        }
        shapes.setColor(TAB_ACTIVE_BG);
        shapes.rect(x, yBottom, w, h);
        shapes.setColor(SELECT_ACCENT);
        shapes.rect(x, yBottom - 1.5f, w, TAB_ACCENT_H);
    }

    /** 統一デザインの水平区切り線を描画する。 */
    public static void drawDivider(ShapeRenderer shapes, float x, float w, float y) {
        if (shapes == null || w <= 0f) {
            return;
        }
        shapes.setColor(DIVIDER);
        shapes.rect(x, y, w, BORDER_HAIRLINE);
    }

    /** 統一デザインの垂直区切り線を描画する。 */
    public static void drawVerticalDivider(ShapeRenderer shapes, float x, float yBottom, float h) {
        if (shapes == null || h <= 0f) {
            return;
        }
        shapes.setColor(DIVIDER);
        shapes.rect(x, yBottom, BORDER_HAIRLINE, h);
    }

    /**
     * 装備中バッジ（シアン系塗り＋4辺細枠＋中央揃えテキスト）を {@link SpriteBatch} へ描画する。
     * {@code whitePixel == null} の場合もテキストのみ安全に描画し、末尾で {@code batch.setColor(Color.WHITE)} へ戻す。
     */
    public static void drawEquippedBadge(SpriteBatch batch, Texture whitePixel,
                                         BitmapFont font, GlyphLayout layout,
                                         float x, float yBottom, float w, float h,
                                         String text) {
        if (batch == null || font == null || layout == null || text == null || text.isEmpty()) {
            return;
        }
        drawEquippedBadgeBackground(batch, whitePixel, x, yBottom, w, h);
        layout.setText(font, text);
        font.setColor(EQUIPPED_TEXT);
        font.draw(batch, text,
                x + (w - layout.width) * 0.5f,
                yBottom + (h + layout.height) * 0.5f);
    }

    /**
     * 計測済みテキスト寸法を受け取る装備中バッジ描画オーバーロード（Issue #692）。
     * 毎フレームの {@code layout.setText()} を避けるためにキャッシュ済みの幅・高さを渡す。
     */
    public static void drawEquippedBadge(SpriteBatch batch, Texture whitePixel,
                                         BitmapFont font,
                                         float x, float yBottom, float w, float h,
                                         String text, float textWidth, float textHeight) {
        if (batch == null || font == null || text == null || text.isEmpty()) {
            return;
        }
        drawEquippedBadgeBackground(batch, whitePixel, x, yBottom, w, h);
        font.setColor(EQUIPPED_TEXT);
        font.draw(batch, text,
                x + (w - textWidth) * 0.5f,
                yBottom + (h + textHeight) * 0.5f);
    }

    private static void drawEquippedBadgeBackground(SpriteBatch batch, Texture whitePixel,
                                                    float x, float yBottom, float w, float h) {
        if (whitePixel != null) {
            batch.setColor(EQUIPPED_BADGE_BG);
            batch.draw(whitePixel, x, yBottom, w, h);
            batch.setColor(EQUIPPED_BADGE_BORDER);
            batch.draw(whitePixel, x, yBottom + h - BORDER_THIN, w, BORDER_THIN);
            batch.draw(whitePixel, x, yBottom, w, BORDER_THIN);
            batch.draw(whitePixel, x, yBottom, BORDER_THIN, h);
            batch.draw(whitePixel, x + w - BORDER_THIN, yBottom, BORDER_THIN, h);
            batch.setColor(Color.WHITE);
        }
    }
}
