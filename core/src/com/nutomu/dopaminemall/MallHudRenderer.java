package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/**
 * 左右の闇 HUD（フロア情報・HP/DPバー・ステータス・装備・ターン/所持金・放送・
 * メッセージログ・持ち物概要・最近のアイテム・操作ガイド）を描画する専用クラス。
 * {@link MallScreen} の描画責務を段階的に分離するために作成（Issue #56）。
 */
final class MallHudRenderer {

    /** 1フレーム分の HUD 描画入力（MallScreen 側で再利用し毎フレームの生成を避ける）。 */
    static final class HudState {
        Floor floor;
        int floorNumber;
        boolean bossFloor;
        int playerHp;
        int playerMaxHp;
        float dopamine;
        StatusEffect.Holder playerStatus;
        int playerLevel;
        int playerAttack;
        /** ドーパミン補正込みの小数攻撃力（2回攻撃時の1打表示計算に使用。Issue #203）。 */
        float playerAttackEffective;
        int playerDefense;
        Item equippedWeapon;
        Item equippedArmor;
        int turn;
        int playerGold;
        int minimapMode;
        int inventorySize;
        List<Item.Kind> recentActivityKinds;
        List<String> recentActivityActions;
        /** 下部メッセージ暗転の全体アルファ（0〜1、非表示時は0。Issue #294）。 */
        float bottomMessageAlpha;
        /** 下部メッセージ暗転の現在行数（0〜MAX_BOTTOM_LINES、せり上がり補間済み。Issue #294）。 */
        float bottomMessageGradLines;
        /** 区切り線描画を SpriteBatch へ統合するための 1x1 白テクスチャ（Issue #427）。 */
        Texture whitePixel;
    }

    /** HUD 区切り線の色・太さ（Issue #427 で ShapeRenderer から whitePixel 描画へ統合）。 */
    static final float HUD_DIVIDER_R = 0.55f;
    static final float HUD_DIVIDER_G = 0.53f;
    static final float HUD_DIVIDER_B = 0.65f;
    static final float HUD_DIVIDER_A = 0.9f;
    static final float HUD_DIVIDER_HEIGHT = 2f;

    /** 左HUDの Lv・攻撃・防御のラベル色・区切り色・余白（Issue #449）。 */
    static final float HUD_STAT_LABEL_R = 0.72f;
    static final float HUD_STAT_LABEL_G = 0.76f;
    static final float HUD_STAT_LABEL_B = 0.84f;
    static final float HUD_STAT_LABEL_A = 1.0f;
    static final float HUD_STAT_SEP_R = 0.55f;
    static final float HUD_STAT_SEP_G = 0.58f;
    static final float HUD_STAT_SEP_B = 0.68f;
    static final float HUD_STAT_SEP_A = 0.85f;
    static final float HUD_STAT_LABEL_GAP = 6f;

    /**
     * 左HUDの「攻撃 | 防御」2列レイアウト座標を返す（Issue #449）。
     * 戻り値: {atkX, sepX, defX, atkMaxW, defMaxW}。
     * 攻撃側は小数表示（2回攻撃武器）や高レベル桁増えに備えてやや広めに配分する。
     */
    static float[] computeHudAtkDefColumns(float lx, float lw) {
        float atkX = lx;
        float sepOffset = Math.round(lw * 0.54f);
        float sepX = lx + sepOffset;
        float defX = sepX + 10f;
        float atkMaxW = Math.max(40f, sepX - atkX - 6f);
        float defMaxW = Math.max(40f, (lx + lw) - defX);
        return new float[]{atkX, sepX, defX, atkMaxW, defMaxW};
    }

    /** 左HUDの Lv・攻撃・防御のラベルと数値パーツを分離して返す（Issue #449）。 */
    static String[] formatHudLevelAndCombatParts(int level, double attackEffective,
                                                 Item equippedWeapon, int defense) {
        return new String[]{
                "Lv",
                String.valueOf(level),
                Localization.t("hud.atk"),
                formatAttackDisplay(attackEffective, equippedWeapon),
                Localization.t("hud.def"),
                String.valueOf(defense)
        };
    }

    /** 左右の闇と下部メッセージ暗転を1枚の関数で統合描画するための調整定数（Issue #294）。 */
    static final float SIDE_DARK_MAX_ALPHA = 0.92f;
    static final float SIDE_DARK_DANGER_RED = 0.55f;
    static final float BOTTOM_DARK_MAX_ALPHA = 0.84f;
    /** 左右の闇と下部メッセージ暗転を滑らかに合成する際の最大アルファ上限（Issue #307）。 */
    static final float COMBINED_DARK_MAX_ALPHA = SIDE_DARK_MAX_ALPHA;
    /**
     * 滑らかな合成（一般化ソフトユニオン）の指数パラメータ（Issue #307）。
     * 1.0 で標準の正規化ソフトユニオン、値が大きいほど max に近づき角の濃さを抑える。
     * 1.5 は max の斜め折り目（マッハバンド）を消しつつ二重暗転も抑えるバランス値。
     */
    static final float COMBINED_DARK_BLEND_POWER = 1.5f;
    /** 上端へ向かって柔らかく溶かすカーブ指数（1より大きいほど下側の可読性を保ちつつ上端が滑らかに消える）。 */
    static final float BOTTOM_DARK_CURVE_GAMMA = 1.6f;
    /** 現役行の上に確保する柔らかいフェード帯（行数単位＋追加px）。 */
    static final float BOTTOM_DARK_TOP_FADE_LINES = 1.6f;
    static final float BOTTOM_DARK_EXTRA_TOP = 32f;
    static final int DARKNESS_SIDE_COLS = 8;
    static final int DARKNESS_BOTTOM_ROWS = 12;

    /** 左右の闇グラデーションの透明側。 */
    private static final Color DARK_FADE = new Color(0f, 0f, 0f, 0f);

    private final OrthographicCamera camera;
    private final SpriteBatch batch;
    private final ShapeRenderer shapes;
    private final GlyphLayout layout;

    /** 毎フレームの割り当てを避けるための再利用 Color と区切り線・統合暗転メッシュバッファ。 */
    private final Color hudDarkEdge = new Color(0f, 0f, 0f, SIDE_DARK_MAX_ALPHA);
    private final Color darkBL = new Color();
    private final Color darkBR = new Color();
    private final Color darkTR = new Color();
    private final Color darkTL = new Color();
    private final float[] darkGridX = new float[DARKNESS_SIDE_COLS * 2 + 2];
    private final float[] hudDividers = new float[8 * 3];
    private int hudDividerCount = 0;

    /** HUD 状態異常アイコンバッジのレイアウト再利用バッファ（Issue #147）。 */
    private static final int MAX_STATUS_BADGES = StatusEffect.Kind.values().length;
    private static final float STATUS_BADGE_H = 20f;
    private static final float STATUS_BADGE_PAD_X = 6f;
    private static final float STATUS_BADGE_GAP_X = 5f;
    private static final float STATUS_BADGE_GAP_Y = 4f;
    private final StatusEffect.Kind[] statusBadgeKinds = new StatusEffect.Kind[MAX_STATUS_BADGES];
    private final String[] statusBadgeLabels = new String[MAX_STATUS_BADGES];
    private final float[] statusBadgeX = new float[MAX_STATUS_BADGES];
    private final float[] statusBadgeY = new float[MAX_STATUS_BADGES];
    private final float[] statusBadgeW = new float[MAX_STATUS_BADGES];
    private int statusBadgeCount = 0;

    /** drawWrapped() の毎フレーム O(L^2) 計測・String 生成を防ぐ軽量キャッシュ（Issue #146）。 */
    private final WrapCache wrapCache = new WrapCache();
    private BitmapFont activeWrapFont;
    private final TextWidthMeasurer hudWidthMeasurer = new TextWidthMeasurer() {
        @Override
        public float measure(String s) {
            layout.setText(activeWrapFont, s);
            return layout.width;
        }
    };

    MallHudRenderer(OrthographicCamera camera, SpriteBatch batch,
                    ShapeRenderer shapes, GlyphLayout layout) {
        this.camera = camera;
        this.batch = batch;
        this.shapes = shapes;
        this.layout = layout;
    }

    /** 右の闇に置くミニマップ（モード2）の1マスサイズ。空きスペースを活かして拡大表示する（Issue #176）。 */
    static float minimapCell(int floorW, int floorH) {
        float maxW = MallScreen.SIDE_W - 24f;
        float maxH = 340f;
        float byW = (float) Math.floor(maxW / Math.max(1, floorW));
        float byH = (float) Math.floor(maxH / Math.max(1, floorH));
        return Math.max(3f, Math.min(8f, Math.min(byW, byH)));
    }

    static float minimapCell(int floorW) {
        return minimapCell(floorW, floorW);
    }

    private void addHudDivider(float x, float y, float w) {
        if (hudDividerCount * 3 + 2 < hudDividers.length) {
            int idx = hudDividerCount * 3;
            hudDividers[idx] = x;
            hudDividers[idx + 1] = y;
            hudDividers[idx + 2] = w;
            hudDividerCount++;
        }
    }

    /** 文字列の描画幅を測るコールバック（単体テストで OpenGL 非依存に検証するための境界）。 */
    interface TextWidthMeasurer {
        float measure(String text);
    }

    /**
     * HUD 折り返し結果の軽量キャッシュ（Issue #146）。
     * <ul>
     *   <li>キャッシュヒット時は String 生成・GlyphLayout 計測を行わず O(1) で不変リストを返す。</li>
     *   <li>言語切替（Fonts.reload()）等でフォントインスタンスが変わったら自動で全クリアする。</li>
     *   <li>エントリ上限（{@link #MAX_ENTRIES}）超過時は丸ごとクリアしてメモリ膨張を防ぐ。</li>
     * </ul>
     */
    static final class WrapCache {
        static final int MAX_ENTRIES = 256;
        private static final int MAX_WIDTH_BUCKETS = 8;

        private Object cachedFontToken;
        private final float[] bucketWidths = new float[MAX_WIDTH_BUCKETS];
        @SuppressWarnings("unchecked")
        private final HashMap<String, List<String>>[] bucketMaps = new HashMap[MAX_WIDTH_BUCKETS];
        private int bucketCount = 0;
        private int totalEntries = 0;

        List<String> getOrWrap(Object fontToken, float maxW, String text,
                               TextWidthMeasurer measurer) {
            if (text == null || text.isEmpty()) {
                return Collections.emptyList();
            }
            if (fontToken != cachedFontToken) {
                clear();
                cachedFontToken = fontToken;
            }
            HashMap<String, List<String>> bucket = findBucket(maxW);
            if (bucket != null) {
                List<String> cached = bucket.get(text);
                if (cached != null) {
                    return cached;
                }
            }
            if (totalEntries >= MAX_ENTRIES) {
                clear();
                cachedFontToken = fontToken;
                bucket = null;
            }
            if (bucket == null) {
                bucket = createBucket(maxW, fontToken);
            }
            List<String> wrapped = computeWrappedLines(text, maxW, measurer);
            bucket.put(text, wrapped);
            totalEntries++;
            return wrapped;
        }

        int size() {
            return totalEntries;
        }

        void clear() {
            for (int i = 0; i < bucketCount; i++) {
                bucketMaps[i].clear();
                bucketMaps[i] = null;
            }
            bucketCount = 0;
            totalEntries = 0;
        }

        private HashMap<String, List<String>> findBucket(float maxW) {
            for (int i = 0; i < bucketCount; i++) {
                if (bucketWidths[i] == maxW) {
                    return bucketMaps[i];
                }
            }
            return null;
        }

        private HashMap<String, List<String>> createBucket(float maxW, Object fontToken) {
            if (bucketCount >= MAX_WIDTH_BUCKETS) {
                clear();
                cachedFontToken = fontToken;
            }
            HashMap<String, List<String>> map = new HashMap<String, List<String>>();
            bucketWidths[bucketCount] = maxW;
            bucketMaps[bucketCount] = map;
            bucketCount++;
            return map;
        }

        /** テキストを横幅 maxW に収まるよう文字単位で折り返し、不変リストとして返す。 */
        static List<String> computeWrappedLines(String text, float maxW,
                                                TextWidthMeasurer measurer) {
            if (text == null || text.isEmpty()) {
                return Collections.emptyList();
            }
            List<String> lines = new ArrayList<String>();
            String rest = text;
            while (!rest.isEmpty()) {
                int n = 0;
                while (n < rest.length()) {
                    if (measurer.measure(rest.substring(0, n + 1)) > maxW) {
                        break;
                    }
                    n++;
                }
                if (n == 0) {
                    n = 1;
                }
                lines.add(rest.substring(0, n));
                rest = rest.substring(n);
            }
            return Collections.unmodifiableList(lines);
        }
    }

    /** テキストを横幅 maxW に収まるよう文字単位で折り返して描く。次の行の y を返す。 */
    private float drawWrapped(float x, float maxW, float y, String text) {
        float lineH = 24f;
        BitmapFont hudFont = Fonts.hudSmallFont;
        activeWrapFont = hudFont;
        List<String> lines = wrapCache.getOrWrap(hudFont, maxW, text, hudWidthMeasurer);
        for (int i = 0, len = lines.size(); i < len; i++) {
            hudFont.draw(batch, lines.get(i), x, y);
            y -= lineH;
        }
        return y;
    }

    /** 左右の闇にUIを描く（Q40・決定73：上部204pxのHUD帯は廃止）。
     * HUD B案（2026-12-13、にゅーいち承認）：区切り線でセクションを分ける。
     * 左の闇：フロア情報／HP・DPバー／Lv・攻撃・防御／武器・防具／ターン・所持金／
     * 放送（青）／メッセージログ（白）。
     * 右の闇：ミニマップ／持ち物個数・最近のアイテム4件／操作ガイド。
     * 左右の闇はダンジョン端から画面端へグラデーションで暗くする。 */
    void drawHud(HudState s) {
        float topY = camera.position.y + MallScreen.VIEW_H / 2f;
        float bottomY = camera.position.y - MallScreen.VIEW_H / 2f;
        float leftX = camera.position.x - MallScreen.VIEW_W / 2f;
        float rightX = camera.position.x + MallScreen.VIEW_W / 2f;
        float dungeonRight = rightX - MallScreen.SIDE_W;
        // 16pxフォントを等倍で描く（20pxでも左右の闇232px幅では大きすぎた）。
        // 行間は24px（フォントの1.5倍）取って詰まって見えないようにする。
        float lineH = 24f;
        float lx = leftX + 12;
        float lw = MallScreen.SIDE_W - 24;
        float rx = dungeonRight + 12;
        float rw = MallScreen.SIDE_W - 24;

        // バーの幾何：ラベル「HP」「DP」（幅を揃える）の右にバー、その右に数値。
        float barX = lx + 28;
        float barW = 110f;
        float barH = 12f;
        // 行の y（テキストの上端）。フロア2行 → 区切り → HP → DP の順。
        // テキスト側の進行（2行＋区切り前22px・後18px）と一致させる。
        float hpRowY = topY - lineH * 2 - 40;
        float dpRowY = hpRowY - lineH;
        float hpRatio = s.playerMaxHp > 0 ? (float) s.playerHp / s.playerMaxHp : 0f;
        // DPバー全体が最大200%で、中央が100%。
        float dopamineRatio = Math.max(0f, Math.min(1f, s.dopamine / MallScreen.DOPAMINE_MAX));

        // 継続中の状態異常を HUD アイコンバッジとしてレイアウト計算（Issue #147）。
        statusBadgeCount = 0;
        if (s.playerStatus != null && s.playerStatus.any()) {
            BitmapFont badgeFont = Fonts.hudSmallFont;
            float curX = lx;
            float curY = dpRowY - lineH;
            StatusEffect.Kind[] kinds = StatusEffect.Kind.values();
            for (int i = 0; i < kinds.length; i++) {
                StatusEffect.Kind kind = kinds[i];
                int rem = s.playerStatus.remaining(kind);
                if (rem <= 0) {
                    continue;
                }
                String label = kind.label() + rem;
                layout.setText(badgeFont, label);
                float bw = layout.width + STATUS_BADGE_PAD_X * 2f;
                if (curX > lx && curX + bw > lx + lw) {
                    curX = lx;
                    curY -= (STATUS_BADGE_H + STATUS_BADGE_GAP_Y);
                }
                statusBadgeKinds[statusBadgeCount] = kind;
                statusBadgeLabels[statusBadgeCount] = label;
                statusBadgeX[statusBadgeCount] = curX;
                statusBadgeY[statusBadgeCount] = curY;
                statusBadgeW[statusBadgeCount] = bw;
                statusBadgeCount++;
                curX += bw + STATUS_BADGE_GAP_X;
            }
        }

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        // ドーパミン枯渇警告（2026-12-13、にゅーいち決定）：DP20%以下で、
        // やばさ（(20-DP)/20）に比例して左右の闇の画面端側に赤みを入れる。
        // 0%で最大（R=0.55）。上下には入れない。
        float dopamineDanger = Math.max(0f, Math.min(1f,
                (MallScreen.DOPAMINE_LOW_THRESHOLD - s.dopamine)
                        / MallScreen.DOPAMINE_LOW_THRESHOLD));
        // 左右の闇と下部メッセージ暗転を1枚の関数で統合描画（重なりによる濃さムラ・矩形感を排除。Issue #294）。
        drawUnifiedEdgeDarkness(leftX, rightX, bottomY, topY, dopamineDanger,
                s.bottomMessageAlpha, s.bottomMessageGradLines);
        // HPバー：背景＋現在HP分。
        shapes.setColor(0f, 0f, 0f, 0.7f);
        shapes.rect(barX, hpRowY - 12, barW, barH);
        shapes.setColor(0.2f, 0.9f, 0.35f, 1f);
        shapes.rect(barX, hpRowY - 12, barW * hpRatio, barH);
        // DPバー：背景＋現在値分（0%は赤、低下時は橙、100%超えは紫寄り）。
        shapes.setColor(0f, 0f, 0f, 0.7f);
        shapes.rect(barX, dpRowY - 12, barW, barH);
        if (s.dopamine <= 0f) {
            shapes.setColor(0.9f, 0.15f, 0.15f, 1f);
        } else if (s.dopamine <= MallScreen.DOPAMINE_LOW_THRESHOLD) {
            shapes.setColor(0.95f, 0.55f, 0.15f, 1f);
        } else if (s.dopamine > 100f) {
            shapes.setColor(0.75f, 0.35f, 0.95f, 1f);
        } else {
            shapes.setColor(0.95f, 0.45f, 0.75f, 1f);
        }
        shapes.rect(barX, dpRowY - 12, barW * dopamineRatio, barH);
        // 100%の目盛り（バー中央の白い線）。
        shapes.setColor(1f, 1f, 1f, 0.8f);
        shapes.rect(barX + barW / 2f, dpRowY - 12, 1.5f, barH);
        // 状態異常の HUD アイコンバッジ背景＋枠線（Issue #147）。
        for (int i = 0; i < statusBadgeCount; i++) {
            float[] border = NotificationBanner.statusBorderColor(statusBadgeKinds[i]);
            float[] bg = NotificationBanner.statusBgColor(statusBadgeKinds[i]);
            float bx = statusBadgeX[i];
            float by = statusBadgeY[i] - STATUS_BADGE_H + 4f;
            float bw = statusBadgeW[i];
            shapes.setColor(border[0], border[1], border[2], 0.95f);
            shapes.rect(bx, by, bw, STATUS_BADGE_H);
            shapes.setColor(bg[0], bg[1], bg[2], 0.92f);
            shapes.rect(bx + 1.5f, by + 1.5f, bw - 3f, STATUS_BADGE_H - 3f);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        // 区切り線の位置は折り返しで変わるため、テキスト描画中に集めて最後に描く。
        hudDividerCount = 0;

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // 左右HUDは16pxフォントを等倍で描く。24pxフォントの0.75倍縮小は
        // ビットマップが潰れて文字ががくがくするため使わない（2026-12-13指摘）。
        BitmapFont hudFont = Fonts.hudSmallFont;
        float y = topY - lineH;
        hudFont.setColor(Color.WHITE);
        // フロア情報：階数・フロア種別／テーマ・ボスマーク
        hudFont.draw(batch, Localization.t("hud.floor", s.floorNumber)
                        + " " + s.floor.type.label(), lx, y);
        y -= lineH;
        String theme = "[" + Enemy.themeName(s.floorNumber) + "]";
        if (s.bossFloor) {
            theme += "  " + Localization.t("hud.boss_floor");
        }
        hudFont.setColor(Color.LIGHT_GRAY);
        hudFont.draw(batch, theme, lx, y);
        // フロア情報と区切り線がくっつかないよう余白を広めに取る
        // （2026-12-13、にゅーいちの指摘）。
        y -= 22;
        addHudDivider(lx, y, lw);
        y -= 18;
        // HPバー行（バーは shapes で描画済み）
        hudFont.setColor(0.65f, 1f, 0.7f, 1f);
        hudFont.draw(batch, "HP", lx, y);
        hudFont.setColor(Color.WHITE);
        hudFont.draw(batch, s.playerHp + "/" + s.playerMaxHp, barX + barW + 8, y);
        y -= lineH;
        // DPバー行（DP＝ドーパミン。ヘルプで補足）。
        // 低下時はラベルと数値を橙に、0%では赤にして見落としを防ぐ。
        if (s.dopamine <= 0f) {
            hudFont.setColor(0.95f, 0.2f, 0.2f, 1f);
        } else if (s.dopamine <= MallScreen.DOPAMINE_LOW_THRESHOLD) {
            hudFont.setColor(1f, 0.6f, 0.15f, 1f);
        } else {
            hudFont.setColor(0.95f, 0.65f, 0.85f, 1f);
        }
        hudFont.draw(batch, "DP", lx, y);
        if (s.dopamine > MallScreen.DOPAMINE_LOW_THRESHOLD) {
            hudFont.setColor(Color.WHITE);
        }
        hudFont.draw(batch, (int) Math.round(s.dopamine) + "%", barX + barW + 8, y);
        y -= lineH;
        // 状態異常（Issue #147）：継続中の状態異常を色分け HUD アイコンバッジで常時表示する。
        if (statusBadgeCount > 0) {
            hudFont.setColor(Color.WHITE);
            for (int i = 0; i < statusBadgeCount; i++) {
                hudFont.draw(batch, statusBadgeLabels[i],
                        statusBadgeX[i] + STATUS_BADGE_PAD_X, statusBadgeY[i]);
            }
            y = statusBadgeY[statusBadgeCount - 1] - (STATUS_BADGE_H + 6f);
        }
        // Lv と 攻撃・防御を2行に分けて色分け描画（ラベル淡色・数値白、区切り線付き。Issue #449）
        double atkEffective = s.playerAttackEffective > 0f ? s.playerAttackEffective : s.playerAttack;
        String[] statParts = formatHudLevelAndCombatParts(
                s.playerLevel, atkEffective, s.equippedWeapon, s.playerDefense);
        // 1行目: Lv <数値>
        hudFont.setColor(HUD_STAT_LABEL_R, HUD_STAT_LABEL_G, HUD_STAT_LABEL_B, HUD_STAT_LABEL_A);
        layout.setText(hudFont, statParts[0]);
        hudFont.draw(batch, statParts[0], lx, y);
        hudFont.setColor(Color.WHITE);
        hudFont.draw(batch, statParts[1], lx + layout.width + HUD_STAT_LABEL_GAP, y);
        y -= lineH;
        // 2行目: 攻撃 <数値> | 防御 <数値>（固定X配置で桁増え・小数でも位置がぶれない）
        float[] combatCols = computeHudAtkDefColumns(lx, lw);
        float atkX = combatCols[0];
        float sepX = combatCols[1];
        float defX = combatCols[2];
        hudFont.setColor(HUD_STAT_LABEL_R, HUD_STAT_LABEL_G, HUD_STAT_LABEL_B, HUD_STAT_LABEL_A);
        layout.setText(hudFont, statParts[2]);
        hudFont.draw(batch, statParts[2], atkX, y);
        hudFont.setColor(Color.WHITE);
        hudFont.draw(batch, statParts[3], atkX + layout.width + HUD_STAT_LABEL_GAP, y);
        if (s.whitePixel != null) {
            batch.setColor(HUD_STAT_SEP_R, HUD_STAT_SEP_G, HUD_STAT_SEP_B, HUD_STAT_SEP_A);
            batch.draw(s.whitePixel, sepX, y - 14f, 1.5f, 15f);
            batch.setColor(Color.WHITE);
        }
        hudFont.setColor(HUD_STAT_LABEL_R, HUD_STAT_LABEL_G, HUD_STAT_LABEL_B, HUD_STAT_LABEL_A);
        layout.setText(hudFont, statParts[4]);
        hudFont.draw(batch, statParts[4], defX, y);
        hudFont.setColor(Color.WHITE);
        hudFont.draw(batch, statParts[5], defX + layout.width + HUD_STAT_LABEL_GAP, y);
        y -= lineH;
        // 武器・防具は最初から2行に分ける（1行だと変な位置で折り返すため。
        // 2026-12-17 にゅーいち指摘）。長い名前は各行で折り返す。
        if (s.equippedWeapon != null && s.equippedWeapon.enhanceLevel < 0) {
            hudFont.setColor(1f, 0.45f, 0.45f, 1f);
        } else {
            hudFont.setColor(Color.WHITE);
        }
        y = drawWrapped(lx, lw, y,
                Localization.t("hud.wpn") + ":"
                        + (s.equippedWeapon != null
                        ? s.equippedWeapon.kind.label() + Item.formatEnhanceTag(s.equippedWeapon.enhanceLevel)
                        : "-"));
        if (s.equippedArmor != null && s.equippedArmor.enhanceLevel < 0) {
            hudFont.setColor(1f, 0.45f, 0.45f, 1f);
        } else {
            hudFont.setColor(Color.WHITE);
        }
        y = drawWrapped(lx, lw, y,
                Localization.t("hud.arm") + ":"
                        + (s.equippedArmor != null
                        ? s.equippedArmor.kind.label() + Item.formatEnhanceTag(s.equippedArmor.enhanceLevel)
                        : "-"));
        hudFont.setColor(Color.WHITE);
        y -= 8;
        addHudDivider(lx, y, lw);
        y -= 16;
        // ターン・所持金（進行情報としてステータスと分ける。Issue #196 で2行化＋円表記）
        // 常時放送欄と左HUDログは廃止し、下部2行メッセージへ移行（Issue #176）。
        hudFont.setColor(Color.GOLD);
        hudFont.draw(batch, Localization.t("hud.turn", s.turn), lx, y);
        y -= lineH;
        hudFont.draw(batch, Localization.t("hud.gold",
                Localization.formatCurrency(s.playerGold)), lx, y);

        // 右の闇：拡大ミニマップ（drawMinimap）／持ち物・最近（新しいものが上）／STARTガイド1行（Issue #176）。
        float ry;
        if (s.minimapMode == 2) {
            // ミニマップにラベルは付けない（2026-12-13指摘：被るため削除）。
            ry = topY - 12 - s.floor.h * minimapCell(s.floor.w, s.floor.h) - 38;
        } else {
            // ミニマップが右の闇にない（オフ／全体図）ときは右の闇の上端から置く。
            ry = topY - lineH;
        }
        addHudDivider(rx, ry + 14, rw);
        hudFont.setColor(Color.WHITE);
        hudFont.draw(batch, Localization.t("inv.title", s.inventorySize, MallScreen.MAX_INVENTORY),
                rx, ry);
        ry -= lineH + 4f;
        // 最近のアイテム4件（新しいものが上。拾った／使用／装備）
        hudFont.setColor(Color.LIGHT_GRAY);
        hudFont.draw(batch, Localization.t("hud.recent"), rx, ry);
        ry -= lineH + 2f;
        int shown = Math.min(4, s.recentActivityKinds.size());
        hudFont.setColor(Color.WHITE);
        for (int i = 0; i < shown; i++) {
            String action = s.recentActivityActions.get(i);
            String key = "picked".equals(action) ? "hud.recent_picked"
                    : "equipped".equals(action) ? "hud.recent_equipped"
                    : "hud.recent_used";
            ry = drawWrapped(rx, rw, ry, "・" + Localization.t(key,
                    s.recentActivityKinds.get(i).label()));
            ry -= 2f;
        }
        if (shown == 0) {
            hudFont.setColor(Color.LIGHT_GRAY);
            hudFont.draw(batch, Localization.t("inv.empty"), rx, ry);
            ry -= lineH;
        }
        // 操作ガイド常時表示は廃止し、初見発見性のため START: メニュー のみ右HUD下部に薄く残す（Issue #176）。
        float hintY = Math.min(ry - 14f, bottomY + 26f);
        hudFont.setColor(0.68f, 0.70f, 0.78f, 0.78f);
        hudFont.draw(batch, Localization.t("hud.start_menu"), rx, hintY);
        hudFont.setColor(Color.WHITE);
        // 区切り線（B案）：whitePixel で同一 SpriteBatch 内に統合描画し、2回目 ShapeRenderer 切替を削減（Issue #427）
        drawHudDividers(s.whitePixel);
        batch.end();
    }

    /** 蓄積済みの HUD 区切り線を whitePixel テクスチャで一括描画し、描画カラーを白に戻す。 */
    private void drawHudDividers(Texture whitePixel) {
        if (whitePixel == null || hudDividerCount <= 0) {
            return;
        }
        batch.setColor(HUD_DIVIDER_R, HUD_DIVIDER_G, HUD_DIVIDER_B, HUD_DIVIDER_A);
        for (int i = 0; i < hudDividerCount; i++) {
            int idx = i * 3;
            batch.draw(whitePixel, hudDividers[idx], hudDividers[idx + 1],
                    hudDividers[idx + 2], HUD_DIVIDER_HEIGHT);
        }
        batch.setColor(Color.WHITE);
    }

    /**
     * HUD の攻撃力表示文字列を組み立てる（Issue #203）。
     * 通常武器・素手は整数丸め、2回攻撃武器は係数適用後の1打攻撃力を小数第1位まで（整数なら小数省略）で
     * {@code "5×2"} / {@code "7.5×2"} のように表示し、実ダメージ計算と一致させる。GWT互換。
     */
    static String formatAttackDisplay(double playerAttackEffective, Item equippedWeapon) {
        if (equippedWeapon != null && equippedWeapon.hasDoubleAttack()) {
            double perHit = WeaponCombat.perHitAttack(playerAttackEffective, equippedWeapon);
            long tenths = Math.round(perHit * 10.0);
            if (tenths % 10 == 0) {
                return (tenths / 10) + "×2";
            }
            return (tenths / 10) + "." + (tenths % 10) + "×2";
        }
        return String.valueOf((int) Math.round(playerAttackEffective));
    }

    /**
     * 下部メッセージ暗転の総高さ（上端位置、画面下端からの px）を返す（Issue #294）。
     * 行数（gradLines）のアニメーションに連動して上端が滑らかにせり上がる。
     */
    static float computeBottomDarknessHeight(float gradLines) {
        if (gradLines <= 0.001f) {
            return 0f;
        }
        float linePitch = MallOverlayRenderer.STATUS_FONT_SIZE
                * MallOverlayRenderer.STATUS_LINE_HEIGHT_RATIO;
        return MallOverlayRenderer.STATUS_BOTTOM_PADDING
                + gradLines * linePitch
                + BOTTOM_DARK_TOP_FADE_LINES * linePitch
                + BOTTOM_DARK_EXTRA_TOP;
    }

    /**
     * 画面上の水平座標 {@code x} に対する左右の闇アルファ（0〜{@link #SIDE_DARK_MAX_ALPHA}）を返す。
     */
    static float computeSideDarknessAlpha(float x, float leftX, float rightX, float sideWidth) {
        if (sideWidth <= 0f) {
            return 0f;
        }
        float leftEdgeInner = leftX + sideWidth;
        if (x < leftEdgeInner) {
            float t = (leftEdgeInner - x) / sideWidth;
            return SIDE_DARK_MAX_ALPHA * Math.max(0f, Math.min(1f, t));
        }
        float rightEdgeInner = rightX - sideWidth;
        if (x > rightEdgeInner) {
            float t = (x - rightEdgeInner) / sideWidth;
            return SIDE_DARK_MAX_ALPHA * Math.max(0f, Math.min(1f, t));
        }
        return 0f;
    }

    /**
     * 画面下端からの距離 {@code dyFromBottom} に対する下部メッセージ暗転アルファを返す（Issue #294）。
     * 単一の C1 連続カーブ（1 - smoothstep(u^gamma)）で下端から上端へ滑らかに溶けるため、
     * 途中の折れ目や上端の硬い境界が生じない。
     */
    static float computeBottomDarknessAlpha(float dyFromBottom, float totalHeight, float messageAlpha) {
        float clampedMsg = Math.max(0f, Math.min(1f, messageAlpha));
        if (clampedMsg <= 0f || totalHeight <= 0.5f || dyFromBottom >= totalHeight) {
            return 0f;
        }
        if (dyFromBottom <= 0f) {
            return BOTTOM_DARK_MAX_ALPHA * clampedMsg;
        }
        float u = dyFromBottom / totalHeight;
        float w = (float) Math.pow(u, BOTTOM_DARK_CURVE_GAMMA);
        float falloff = 1f - w * w * (3f - 2f * w);
        return BOTTOM_DARK_MAX_ALPHA * clampedMsg * Math.max(0f, falloff);
    }

    /**
     * 左右の闇と下部メッセージ暗転を1枚の関数で滑らかに統合したアルファを返す（Issue #294, #307）。
     * 単純な {@code Math.max} だと {@code sideAlpha == bottomAlpha} の等高線に微分不連続な折り目
     * （斜めの切込み・マッハバンド）が知覚されるため、上限 {@link #COMBINED_DARK_MAX_ALPHA} で正規化した
     * 一般化ソフトユニオン {@code M * (u^p + v^p - u^p * v^p)^(1/p)} により、
     * 境界一致（片側 0 で他方をそのまま返す）・上限維持・滑らかな合成を両立する。
     */
    static float computeCombinedDarknessAlpha(float sideAlpha, float bottomAlpha) {
        float s = Math.max(0f, sideAlpha);
        float b = Math.max(0f, bottomAlpha);
        if (s <= 0f) {
            return b;
        }
        if (b <= 0f) {
            return s;
        }
        float maxAlpha = COMBINED_DARK_MAX_ALPHA;
        if (s >= maxAlpha || b >= maxAlpha) {
            return Math.max(s, b);
        }
        double u = s / maxAlpha;
        double v = b / maxAlpha;
        double p = COMBINED_DARK_BLEND_POWER;
        double up = Math.pow(u, p);
        double vp = Math.pow(v, p);
        double union = up + vp - up * vp;
        return (float) (maxAlpha * Math.pow(Math.max(0.0, Math.min(1.0, union)), 1.0 / p));
    }

    /**
     * 統合暗転の赤み成分（ドーパミン低下警告用）を返す。
     * 赤みは左右の闇成分のみに適用し、上下（中央下部）には入れない。
     */
    static float computeCombinedDarknessRed(float sideAlpha, float combinedAlpha, float dopamineDanger) {
        if (dopamineDanger <= 0f || sideAlpha <= 0f || combinedAlpha <= 0f) {
            return 0f;
        }
        float clampedDanger = Math.max(0f, Math.min(1f, dopamineDanger));
        float sideShare = Math.min(1f, sideAlpha / combinedAlpha);
        return SIDE_DARK_DANGER_RED * clampedDanger * sideShare;
    }

    private void drawUnifiedEdgeDarkness(float leftX, float rightX, float bottomY, float topY,
                                         float dopamineDanger, float bottomMessageAlpha,
                                         float bottomMessageGradLines) {
        float dungeonRight = rightX - MallScreen.SIDE_W;
        Color darkEdge = hudDarkEdge.set(SIDE_DARK_DANGER_RED * dopamineDanger, 0f, 0f, SIDE_DARK_MAX_ALPHA);
        float totalH = Math.min(MallScreen.VIEW_H, computeBottomDarknessHeight(bottomMessageGradLines));
        if (bottomMessageAlpha <= 0.001f || totalH <= 0.5f) {
            // 下部メッセージ非表示時は従来の左右2枚のみで高速描画する。
            shapes.rect(leftX, bottomY, MallScreen.SIDE_W, MallScreen.VIEW_H,
                    darkEdge, DARK_FADE, DARK_FADE, darkEdge);
            shapes.rect(dungeonRight, bottomY, MallScreen.SIDE_W, MallScreen.VIEW_H,
                    DARK_FADE, darkEdge, darkEdge, DARK_FADE);
            return;
        }

        // 上側（下部暗転より上）は左右の闇のみ。
        float splitY = bottomY + totalH;
        float upperH = topY - splitY;
        if (upperH > 0.5f) {
            shapes.rect(leftX, splitY, MallScreen.SIDE_W, upperH,
                    darkEdge, DARK_FADE, DARK_FADE, darkEdge);
            shapes.rect(dungeonRight, splitY, MallScreen.SIDE_W, upperH,
                    DARK_FADE, darkEdge, darkEdge, DARK_FADE);
        }

        // 下側（bottomY 〜 splitY）は左右の闇＋下部暗転を1枚の関数でメッシュ描画する。
        int colsSide = DARKNESS_SIDE_COLS;
        for (int i = 0; i <= colsSide; i++) {
            darkGridX[i] = leftX + MallScreen.SIDE_W * ((float) i / colsSide);
        }
        for (int i = 0; i <= colsSide; i++) {
            darkGridX[colsSide + 1 + i] = dungeonRight + MallScreen.SIDE_W * ((float) i / colsSide);
        }
        int totalCols = darkGridX.length - 1;
        int rows = DARKNESS_BOTTOM_ROWS;
        for (int r = 0; r < rows; r++) {
            float dy0 = totalH * ((float) r / rows);
            float dy1 = totalH * ((float) (r + 1) / rows);
            float y0 = bottomY + dy0;
            float y1 = bottomY + dy1;
            float bA0 = computeBottomDarknessAlpha(dy0, totalH, bottomMessageAlpha);
            float bA1 = computeBottomDarknessAlpha(dy1, totalH, bottomMessageAlpha);
            for (int c = 0; c < totalCols; c++) {
                float x0 = darkGridX[c];
                float x1 = darkGridX[c + 1];
                float sA0 = computeSideDarknessAlpha(x0, leftX, rightX, MallScreen.SIDE_W);
                float sA1 = computeSideDarknessAlpha(x1, leftX, rightX, MallScreen.SIDE_W);
                float aBL = computeCombinedDarknessAlpha(sA0, bA0);
                float aBR = computeCombinedDarknessAlpha(sA1, bA0);
                float aTR = computeCombinedDarknessAlpha(sA1, bA1);
                float aTL = computeCombinedDarknessAlpha(sA0, bA1);
                if (aBL <= 0.0005f && aBR <= 0.0005f && aTR <= 0.0005f && aTL <= 0.0005f) {
                    continue;
                }
                darkBL.set(computeCombinedDarknessRed(sA0, aBL, dopamineDanger), 0f, 0f, aBL);
                darkBR.set(computeCombinedDarknessRed(sA1, aBR, dopamineDanger), 0f, 0f, aBR);
                darkTR.set(computeCombinedDarknessRed(sA1, aTR, dopamineDanger), 0f, 0f, aTR);
                darkTL.set(computeCombinedDarknessRed(sA0, aTL, dopamineDanger), 0f, 0f, aTL);
                shapes.rect(x0, y0, x1 - x0, y1 - y0, darkBL, darkBR, darkTR, darkTL);
            }
        }
    }
}
