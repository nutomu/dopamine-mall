package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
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
    }

    /** 左右の闇グラデーションの透明側。 */
    private static final Color DARK_FADE = new Color(0f, 0f, 0f, 0f);

    private final OrthographicCamera camera;
    private final SpriteBatch batch;
    private final ShapeRenderer shapes;
    private final GlyphLayout layout;

    /** 毎フレームの割り当てを避けるための再利用 Color と区切り線バッファ。 */
    private final Color hudDarkEdge = new Color(0f, 0f, 0f, 0.92f);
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
        Color darkEdge = hudDarkEdge.set(0.55f * dopamineDanger, 0f, 0f, 0.92f);
        // 左の闇：左端はほぼ不透明な黒（低下時は赤み）、ダンジョン端は透明。
        shapes.rect(leftX, bottomY, MallScreen.SIDE_W, MallScreen.VIEW_H,
                darkEdge, DARK_FADE, DARK_FADE, darkEdge);
        // 右の闇：ダンジョン端は透明、右端はほぼ不透明な黒（低下時は赤み）。
        shapes.rect(dungeonRight, bottomY, MallScreen.SIDE_W, MallScreen.VIEW_H,
                DARK_FADE, darkEdge, darkEdge, DARK_FADE);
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
        // Lv・攻撃・防御を1行（DP警告色・状態異常色を引き継がないよう白へ戻す）
        hudFont.setColor(Color.WHITE);
        double atkEffective = s.playerAttackEffective > 0f ? s.playerAttackEffective : s.playerAttack;
        y = drawWrapped(lx, lw, y, Localization.t("hud.level", s.playerLevel)
                + " " + Localization.t("hud.atk") + " " + formatAttackDisplay(atkEffective, s.equippedWeapon)
                + " " + Localization.t("hud.def") + " " + s.playerDefense);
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
        batch.end();

        // 区切り線（B案）
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0.55f, 0.53f, 0.65f, 0.9f);
        for (int i = 0; i < hudDividerCount; i++) {
            int idx = i * 3;
            shapes.rect(hudDividers[idx], hudDividers[idx + 1], hudDividers[idx + 2], 2f);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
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
}
