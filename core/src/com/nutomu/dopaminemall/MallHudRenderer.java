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
        int baseAttack;
        int baseDefense;
        Integer debugAttackOverride;
        Integer debugDefenseOverride;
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
    /** 左HUDの縦内訳・装備効果行のレイアウト定数（Issue #524）。 */
    static final float HUD_SECTION_ROW_H = 21f;
    static final float HUD_SUB_LINE_H = 18f;
    static final float HUD_SUB_INDENT = 10f;
    static final int MAX_HUD_WEAPON_EFFECT_LINES = 2;
    static final int MAX_HUD_ARMOR_EFFECT_LINES = 2;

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
    /** 左右の闇のダンジョン境界側フェード帯幅（SIDE_W に対する比率、Issue #917）。 */
    static final float SIDE_DARK_FADE_RATIO = 0.06f;
    /** 左右の闇のプラトー開始アルファ（HUD テキスト開始位置の視認性を確保、Issue #917）。 */
    static final float SIDE_DARK_PLATEAU_ALPHA = 0.68f;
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
    static final int DARKNESS_SIDE_COLS = 20;
    static final int DARKNESS_BOTTOM_ROWS = 12;
    static final int DARKNESS_GRID_COLS = DARKNESS_SIDE_COLS * 2 + 2;
    static final int DARKNESS_GRID_ROWS = DARKNESS_BOTTOM_ROWS + 1;

    /** 左右の闇アルファの1次元事前計算テーブル（厳密な左右対称を保証するため正規化比率から算出。Issue #610）。 */
    private static final float[] SIDE_DARKNESS_ALPHA = buildSideDarknessAlphaTable();
    /** 下部暗転カーブ減衰係数の1次元事前計算テーブル（totalH に非依存。Issue #610）。 */
    private static final float[] BOTTOM_DARKNESS_FALLOFF = buildBottomDarknessFalloffTable();

    private static float[] buildSideDarknessAlphaTable() {
        float[] table = new float[DARKNESS_GRID_COLS];
        for (int i = 0; i <= DARKNESS_SIDE_COLS; i++) {
            float t = (float) (DARKNESS_SIDE_COLS - i) / DARKNESS_SIDE_COLS;
            float alpha = computeSideDarknessAlphaFromRatio(t);
            table[i] = alpha;
            table[DARKNESS_GRID_COLS - 1 - i] = alpha;
        }
        return table;
    }

    private static float[] buildBottomDarknessFalloffTable() {
        float[] table = new float[DARKNESS_GRID_ROWS];
        table[0] = 1f;
        for (int r = 1; r < DARKNESS_BOTTOM_ROWS; r++) {
            float u = (float) r / DARKNESS_BOTTOM_ROWS;
            float w = (float) Math.pow(u, BOTTOM_DARK_CURVE_GAMMA);
            table[r] = Math.max(0f, 1f - w * w * (3f - 2f * w));
        }
        table[DARKNESS_BOTTOM_ROWS] = 0f;
        return table;
    }

    /**
     * 高頻度 HUD 文字列（HP / DP / ターン / 所持金 / 持ち物数 / 状態異常バッジ）の軽量ダーティキャッシュ（Issue #617）。
     * 各項目は独立にキー比較するため、値・言語が変化しない定常フレームでの文字列・varargs 配列確保をゼロにする。
     */
    static final class HighFreqHudCache {
        private boolean hpValid = false;
        private int cachedHp;
        private int cachedMaxHp;
        String hpText = "";

        private boolean dpValid = false;
        private int cachedDpRounded;
        String dpText = "";

        private Localization.Language cachedTurnLang;
        private int cachedTurn;
        String turnText = "";

        private Localization.Language cachedGoldLang;
        private int cachedGold;
        String goldText = "";

        private Localization.Language cachedInvLang;
        private int cachedInvSize;
        String invTitleText = "";

        private Localization.Language cachedStatusLang;
        private Object cachedStatusFont;
        private final int[] cachedStatusRem = new int[MAX_STATUS_BADGES];
        private final String[] cachedStatusLabels = new String[MAX_STATUS_BADGES];
        private final float[] cachedStatusWidths = new float[MAX_STATUS_BADGES];

        int formatCount = 0;

        HighFreqHudCache() {
            for (int i = 0; i < MAX_STATUS_BADGES; i++) {
                cachedStatusRem[i] = -1;
                cachedStatusWidths[i] = -1f;
            }
        }

        void update(HudState s, Localization.Language lang) {
            if (!hpValid || s.playerHp != cachedHp || s.playerMaxHp != cachedMaxHp) {
                cachedHp = s.playerHp;
                cachedMaxHp = s.playerMaxHp;
                hpText = s.playerHp + "/" + s.playerMaxHp;
                hpValid = true;
                formatCount++;
            }
            int dpRounded = (int) Math.round(s.dopamine);
            if (!dpValid || dpRounded != cachedDpRounded) {
                cachedDpRounded = dpRounded;
                dpText = dpRounded + "%";
                dpValid = true;
                formatCount++;
            }
            if (cachedTurnLang != lang || s.turn != cachedTurn) {
                cachedTurnLang = lang;
                cachedTurn = s.turn;
                turnText = Localization.t("hud.turn", s.turn);
                formatCount++;
            }
            if (cachedGoldLang != lang || s.playerGold != cachedGold) {
                cachedGoldLang = lang;
                cachedGold = s.playerGold;
                goldText = Localization.t("hud.gold", Localization.formatCurrency(s.playerGold));
                formatCount++;
            }
            if (cachedInvLang != lang || s.inventorySize != cachedInvSize) {
                cachedInvLang = lang;
                cachedInvSize = s.inventorySize;
                invTitleText = Localization.t("inv.title", s.inventorySize, MallScreen.MAX_INVENTORY);
                formatCount++;
            }
        }

        String statusBadgeLabel(int kindIndex, StatusEffect.Kind kind, int rem,
                                Localization.Language lang) {
            if (cachedStatusLang != lang) {
                cachedStatusLang = lang;
                for (int i = 0; i < MAX_STATUS_BADGES; i++) {
                    cachedStatusRem[i] = -1;
                    cachedStatusWidths[i] = -1f;
                }
            }
            if (cachedStatusRem[kindIndex] != rem || cachedStatusLabels[kindIndex] == null) {
                cachedStatusRem[kindIndex] = rem;
                cachedStatusLabels[kindIndex] = kind.label() + rem;
                cachedStatusWidths[kindIndex] = -1f;
                formatCount++;
            }
            return cachedStatusLabels[kindIndex];
        }

        float statusBadgeWidth(int kindIndex, StatusEffect.Kind kind, int rem,
                               Localization.Language lang, Object fontKey,
                               TextWidthMeasurer measurer) {
            String label = statusBadgeLabel(kindIndex, kind, rem, lang);
            if (cachedStatusFont != fontKey) {
                cachedStatusFont = fontKey;
                for (int i = 0; i < MAX_STATUS_BADGES; i++) {
                    cachedStatusWidths[i] = -1f;
                }
            }
            if (cachedStatusWidths[kindIndex] < 0f) {
                cachedStatusWidths[kindIndex] = measurer.measure(label);
            }
            return cachedStatusWidths[kindIndex];
        }
    }

    /** 統合暗転メッシュ頂点グリッド（13×18=234頂点）のダーティキャッシュ（Issue #610）。 */
    static final class EdgeDarknessCache {
        final float[][] alpha = new float[DARKNESS_GRID_ROWS][DARKNESS_GRID_COLS];
        final float[][] red = new float[DARKNESS_GRID_ROWS][DARKNESS_GRID_COLS];
        float cachedBottomMessageAlpha = Float.NaN;
        float cachedDopamineDanger = Float.NaN;
        int alphaRecomputeCount = 0;
        int redRecomputeCount = 0;

        void update(float bottomMessageAlpha, float dopamineDanger) {
            float clampedMsg = Math.max(0f, Math.min(1f, bottomMessageAlpha));
            float clampedDanger = Math.max(0f, Math.min(1f, dopamineDanger));
            boolean alphaChanged = clampedMsg != cachedBottomMessageAlpha;
            if (alphaChanged) {
                for (int r = 0; r < DARKNESS_GRID_ROWS; r++) {
                    float bA = BOTTOM_DARK_MAX_ALPHA * clampedMsg * BOTTOM_DARKNESS_FALLOFF[r];
                    float[] rowAlpha = alpha[r];
                    for (int c = 0; c <= DARKNESS_SIDE_COLS; c++) {
                        float combined = computeCombinedDarknessAlpha(SIDE_DARKNESS_ALPHA[c], bA);
                        rowAlpha[c] = combined;
                        rowAlpha[DARKNESS_GRID_COLS - 1 - c] = combined;
                    }
                }
                cachedBottomMessageAlpha = clampedMsg;
                alphaRecomputeCount++;
            }
            if (clampedDanger <= 0f) {
                if (cachedDopamineDanger != 0f) {
                    for (int r = 0; r < DARKNESS_GRID_ROWS; r++) {
                        float[] rowRed = red[r];
                        for (int c = 0; c < DARKNESS_GRID_COLS; c++) {
                            rowRed[c] = 0f;
                        }
                    }
                    cachedDopamineDanger = 0f;
                }
            } else if (alphaChanged || clampedDanger != cachedDopamineDanger) {
                for (int r = 0; r < DARKNESS_GRID_ROWS; r++) {
                    float[] rowAlpha = alpha[r];
                    float[] rowRed = red[r];
                    for (int c = 0; c <= DARKNESS_SIDE_COLS; c++) {
                        float rVal = computeCombinedDarknessRed(
                                SIDE_DARKNESS_ALPHA[c], rowAlpha[c], clampedDanger);
                        rowRed[c] = rVal;
                        rowRed[DARKNESS_GRID_COLS - 1 - c] = rVal;
                    }
                }
                cachedDopamineDanger = clampedDanger;
                redRecomputeCount++;
            }
        }
    }

    /** HUD テキストの輪郭補助用 1px 黒ドロップシャドウ色（GCゼロ再利用、Issue #917）。 */
    private static final Color HUD_TEXT_SHADOW = new Color(0f, 0f, 0f, 0.55f);

    private final OrthographicCamera camera;
    private final SpriteBatch batch;
    private final ShapeRenderer shapes;
    private final GlyphLayout layout;

    /** 毎フレームの割り当てを避けるための再利用 Color と区切り線・統合暗転メッシュバッファ。 */
    private final Color hudSavedColor = new Color();
    private final Color darkBL = new Color();
    private final Color darkBR = new Color();
    private final Color darkTR = new Color();
    private final Color darkTL = new Color();
    private final float[] darkGridX = new float[DARKNESS_GRID_COLS];
    private final EdgeDarknessCache edgeDarknessCache = new EdgeDarknessCache();
    private final float[] hudDividers = new float[8 * 3];
    private int hudDividerCount = 0;
    private final float[] hudStatSeparators = new float[4 * 4];
    private int hudStatSeparatorCount = 0;

    /** 低頻度 HUD セクションの単一キャッシュ（Issue #596・2分割案）。
     * 計算・文字列生成が重い低頻度セクションのみ1箇所でキー比較して再構築する。 */
    private final LowFreqHudCache lowFreqCache = new LowFreqHudCache();
    /** 高頻度 HUD 文字列（HP/DP/ターン/所持金/持ち物数/状態異常バッジ）のダーティキャッシュ（Issue #617）。 */
    private final HighFreqHudCache highFreqCache = new HighFreqHudCache();

    /** HUD 状態異常アイコンバッジのレイアウト再利用バッファ（Issue #147）。 */
    private static final int MAX_STATUS_BADGES = StatusEffect.KINDS.length;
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

    /** 左HUDの攻撃・防御内訳の縦区切り線を蓄積し、末尾の whitePixel パスで一括描画する（Issue #592）。 */
    private void addHudStatSeparator(float x, float y, float w, float h) {
        if (hudStatSeparatorCount * 4 + 3 < hudStatSeparators.length) {
            int idx = hudStatSeparatorCount * 4;
            hudStatSeparators[idx] = x;
            hudStatSeparators[idx + 1] = y;
            hudStatSeparators[idx + 2] = w;
            hudStatSeparators[idx + 3] = h;
            hudStatSeparatorCount++;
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
        return drawWrapped(x, maxW, y, text, 24f);
    }

    /** HUD テキストを軽量 1px 黒ドロップシャドウ付きで描画する（GCゼロ再利用、Issue #917）。 */
    private void drawHudTextWithShadow(BitmapFont font, CharSequence text, float x, float y) {
        hudSavedColor.set(font.getColor());
        font.setColor(HUD_TEXT_SHADOW);
        font.draw(batch, text, x + 1f, y - 1f);
        font.setColor(hudSavedColor);
        font.draw(batch, text, x, y);
    }

    /** 指定行間でテキストを横幅 maxW に折り返して描く。次の行の y を返す。 */
    private float drawWrapped(float x, float maxW, float y, String text, float lineH) {
        return drawWrapped(x, maxW, y, text, lineH, false);
    }

    /** 指定行間でテキストを横幅 maxW に折り返して描く（影オプション付き）。次の行の y を返す。 */
    private float drawWrapped(float x, float maxW, float y, String text, float lineH, boolean withShadow) {
        BitmapFont hudFont = Fonts.hudSmallFont;
        activeWrapFont = hudFont;
        List<String> lines = wrapCache.getOrWrap(hudFont, maxW, text, hudWidthMeasurer);
        for (int i = 0, len = lines.size(); i < len; i++) {
            if (withShadow) {
                drawHudTextWithShadow(hudFont, lines.get(i), x, y);
            } else {
                hudFont.draw(batch, lines.get(i), x, y);
            }
            y -= lineH;
        }
        return y;
    }

    /** 符号付き整数差分を整形する（正値は {@code +N}、負値は {@code -N}）。 */
    static String formatSignedDelta(int delta) {
        return delta > 0 ? "+" + delta : String.valueOf(delta);
    }

    /**
     * 左HUDの攻撃力加算内訳行を生成する（Issue #524）。
     * 補正が 0 の行は省略し、将来のバフ／デバフ拡張行も非ゼロ時のみ出力する。
     */
    static void formatAttackBreakdownLines(GameRules.StatusBreakdown bd, List<String> out) {
        out.clear();
        if (bd.debugAttackOverridden) {
            out.add(Localization.t("status.debug_override", bd.attackTotalRounded));
            return;
        }
        out.add(Localization.t("hud.bd_body") + " " + bd.attackBody);
        out.add(Localization.t("hud.bd_weapon") + " " + bd.attackWeapon);
        if (bd.attackUpDelta != 0) {
            String line = Localization.t("hud.bd_atk_up") + " " + formatSignedDelta(bd.attackUpDelta);
            if (bd.attackUpPercent > 0) {
                line += " (+" + bd.attackUpPercent + "%)";
            }
            out.add(line);
        } else if (bd.attackUpPercent > 0) {
            out.add(Localization.t("hud.bd_atk_up") + " +" + bd.attackUpPercent + "%");
        }
        if (bd.attackDpDelta != 0) {
            out.add(Localization.t("hud.bd_dp") + " " + formatSignedDelta(bd.attackDpDelta));
        }
        if (bd.attackBuffDelta > 0) {
            out.add(Localization.t("hud.bd_buff") + " " + formatSignedDelta(bd.attackBuffDelta));
        } else if (bd.attackBuffDelta < 0) {
            out.add(Localization.t("hud.bd_debuff") + " " + formatSignedDelta(bd.attackBuffDelta));
        }
    }

    /**
     * 左HUDの防御力加算内訳行を生成する（Issue #524）。
     * DP補正が負値（DP100%超）の場合は符号付きで出力し、0の行は省略する。
     */
    static void formatDefenseBreakdownLines(GameRules.StatusBreakdown bd, List<String> out) {
        out.clear();
        if (bd.debugDefenseOverridden) {
            out.add(Localization.t("status.debug_override", bd.defenseTotalRounded));
            return;
        }
        out.add(Localization.t("hud.bd_body") + " " + bd.defenseBody);
        out.add(Localization.t("hud.bd_armor") + " " + bd.defenseArmor);
        if (bd.defenseDpDelta != 0) {
            out.add(Localization.t("hud.bd_dp") + " " + formatSignedDelta(bd.defenseDpDelta));
        }
        if (bd.defenseBuffDelta > 0) {
            out.add(Localization.t("hud.bd_buff") + " " + formatSignedDelta(bd.defenseBuffDelta));
        } else if (bd.defenseBuffDelta < 0) {
            out.add(Localization.t("hud.bd_debuff") + " " + formatSignedDelta(bd.defenseBuffDelta));
        }
    }

    /**
     * 左HUDの装備効果欄に表示する確率・条件付き効果行を生成する（Issue #524）。
     * 常時数値補正の {@code ATTACK_UP} は攻撃力内訳側で表示するため除外し、
     * 上限 {@code maxLines} を超える場合は末尾を {@code 他N件} にまとめる。
     */
    static void formatEquipEffectLines(Item item, int maxLines, List<String> out) {
        formatEquipEffectLines(item, maxLines, out, new ArrayList<String>(4));
    }

    static void formatEquipEffectLines(Item item, int maxLines, List<String> out, List<String> scratch) {
        out.clear();
        scratch.clear();
        if (item == null || maxLines <= 0) {
            return;
        }
        for (int i = 0; i < item.effects.size(); i++) {
            ItemEffect fx = item.effects.get(i);
            if (fx.kind == ItemEffect.Kind.ATTACK_UP) {
                continue;
            }
            scratch.add(fx.label());
        }
        if (item.kind.specialWeapon) {
            scratch.add(Localization.t("inv.special",
                    (int) Math.round(item.kind.procChance() * 100),
                    item.kind.procFixedDamage()).trim());
        }
        if (item.comboEffect != null) {
            scratch.add(item.comboEffect.labelWithRate(item.comboBonusPercent));
        }
        if (scratch.size() <= maxLines) {
            out.addAll(scratch);
        } else {
            for (int i = 0; i < maxLines - 1; i++) {
                out.add(scratch.get(i));
            }
            int overflow = scratch.size() - (maxLines - 1);
            out.add(Localization.t("hud.bd_more", overflow));
        }
    }

    /**
     * 低頻度 HUD セクション（フロア見出し・攻撃/防御内訳・装備名/効果・最近のアイテム4件）の
     * 統合キャッシュ（Issue #596）。
     * <ul>
     *   <li>DP は丸め%ではなく {@link GameRules#dopamineBoostPercent(float)} をキーに含め、
     *       100.0%→100.4% のような丸め値が同一のまま補正段階だけ変わる境界を検知する。</li>
     *   <li>装備は参照＋{@code enhanceLevel} だけでなく {@code kind}・{@code effects} の各要素・
     *       {@code comboEffect}・{@code comboBonusPercent} を値比較し、インプレース変更にも追従する。</li>
     *   <li>ヒット時はアロケーションゼロで前回結果をそのまま返す。</li>
     * </ul>
     */
    static final class LowFreqHudCache {
        private static final int MAX_RECENT = 4;

        private boolean valid = false;
        private int rebuildCount = 0;

        // 比較キー
        private Localization.Language language;
        private int floorNumber;
        private FloorType floorType;
        private boolean bossFloor;
        private int baseAttack;
        private int baseDefense;
        private int playerLevel;
        private int dopamineBoostPercent;
        private Integer debugAttackOverride;
        private Integer debugDefenseOverride;

        private boolean hasWeapon;
        private Item.Kind weaponKind;
        private int weaponEnhanceLevel;
        private ComboEffect weaponComboEffect;
        private int weaponComboBonusPercent;
        private final List<ItemEffect> weaponEffectsCopy = new ArrayList<ItemEffect>(4);

        private boolean hasArmor;
        private Item.Kind armorKind;
        private int armorEnhanceLevel;
        private ComboEffect armorComboEffect;
        private int armorComboBonusPercent;
        private final List<ItemEffect> armorEffectsCopy = new ArrayList<ItemEffect>(4);

        int recentShown;
        private final Item.Kind[] recentKinds = new Item.Kind[MAX_RECENT];
        private final String[] recentActions = new String[MAX_RECENT];

        // キャッシュ済み出力
        String floorLine = "";
        String themeLine = "";
        String lvText = "";
        GameRules.StatusBreakdown breakdown;
        String atkTitle = "";
        String defTitle = "";

        // 見出し幅キャッシュ（LowFreqHudCache.valid とは独立にフォント参照＋文字列をキーにする。Issue #648）
        private Object cachedHeadingFont;
        private String cachedLvLabel;
        private float cachedLvLabelWidth;
        private String cachedAtkTitleKey;
        private float cachedAtkTitleWidth;
        private String cachedDefTitleKey;
        private float cachedDefTitleWidth;
        String atkTotalText = "";
        String defTotalText = "";
        final List<String> atkLines = new ArrayList<String>(6);
        final List<String> defLines = new ArrayList<String>(5);
        String weaponHeader = "";
        String armorHeader = "";
        final List<String> weaponEffectLines = new ArrayList<String>(MAX_HUD_WEAPON_EFFECT_LINES);
        final List<String> armorEffectLines = new ArrayList<String>(MAX_HUD_ARMOR_EFFECT_LINES);
        String recentTitle = "";
        final String[] recentLines = new String[MAX_RECENT];
        String invEmptyText = "";
        String startMenuText = "";

        private final List<String> equipScratch = new ArrayList<String>(6);

        /** 入力スナップショットと比較し、変化時のみ低頻度セクションを再構築する。 */
        boolean update(HudState s) {
            Localization.Language lang = Localization.getLanguage();
            FloorType fType = s.floor != null ? s.floor.type : null;
            int dpBoost = GameRules.dopamineBoostPercent(s.dopamine);
            int shown = s.recentActivityKinds != null
                    ? Math.min(MAX_RECENT, s.recentActivityKinds.size()) : 0;
            if (s.recentActivityActions != null) {
                shown = Math.min(shown, s.recentActivityActions.size());
            } else {
                shown = 0;
            }

            if (valid
                    && lang == language
                    && s.floorNumber == floorNumber
                    && fType == floorType
                    && s.bossFloor == bossFloor
                    && s.baseAttack == baseAttack
                    && s.baseDefense == baseDefense
                    && s.playerLevel == playerLevel
                    && dpBoost == dopamineBoostPercent
                    && integerEquals(s.debugAttackOverride, debugAttackOverride)
                    && integerEquals(s.debugDefenseOverride, debugDefenseOverride)
                    && equipMatches(s.equippedWeapon, hasWeapon, weaponKind, weaponEnhanceLevel,
                            weaponComboEffect, weaponComboBonusPercent, weaponEffectsCopy)
                    && equipMatches(s.equippedArmor, hasArmor, armorKind, armorEnhanceLevel,
                            armorComboEffect, armorComboBonusPercent, armorEffectsCopy)
                    && recentMatches(shown, s.recentActivityKinds, s.recentActivityActions)) {
                return false;
            }

            // キー保存
            language = lang;
            floorNumber = s.floorNumber;
            floorType = fType;
            bossFloor = s.bossFloor;
            baseAttack = s.baseAttack;
            baseDefense = s.baseDefense;
            playerLevel = s.playerLevel;
            dopamineBoostPercent = dpBoost;
            debugAttackOverride = s.debugAttackOverride;
            debugDefenseOverride = s.debugDefenseOverride;

            if (s.equippedWeapon != null) {
                hasWeapon = true;
                weaponKind = s.equippedWeapon.kind;
                weaponEnhanceLevel = s.equippedWeapon.enhanceLevel;
                weaponComboEffect = s.equippedWeapon.comboEffect;
                weaponComboBonusPercent = s.equippedWeapon.comboBonusPercent;
                copyEffects(s.equippedWeapon.effects, weaponEffectsCopy);
            } else {
                hasWeapon = false;
                weaponKind = null;
                weaponEnhanceLevel = 0;
                weaponComboEffect = null;
                weaponComboBonusPercent = 0;
                weaponEffectsCopy.clear();
            }

            if (s.equippedArmor != null) {
                hasArmor = true;
                armorKind = s.equippedArmor.kind;
                armorEnhanceLevel = s.equippedArmor.enhanceLevel;
                armorComboEffect = s.equippedArmor.comboEffect;
                armorComboBonusPercent = s.equippedArmor.comboBonusPercent;
                copyEffects(s.equippedArmor.effects, armorEffectsCopy);
            } else {
                hasArmor = false;
                armorKind = null;
                armorEnhanceLevel = 0;
                armorComboEffect = null;
                armorComboBonusPercent = 0;
                armorEffectsCopy.clear();
            }

            recentShown = shown;
            for (int i = 0; i < shown; i++) {
                recentKinds[i] = s.recentActivityKinds.get(i);
                recentActions[i] = s.recentActivityActions.get(i);
            }
            for (int i = shown; i < MAX_RECENT; i++) {
                recentKinds[i] = null;
                recentActions[i] = null;
                recentLines[i] = null;
            }

            // 出力再構築
            floorLine = Localization.t("hud.floor", s.floorNumber)
                    + (fType != null ? " " + fType.label() : "");
            String theme = "[" + Enemy.themeName(s.floorNumber) + "]";
            if (s.bossFloor) {
                theme += "  " + Localization.t("hud.boss_floor");
            }
            themeLine = theme;
            lvText = String.valueOf(s.playerLevel);

            breakdown = GameRules.computeStatusBreakdown(
                    s.baseAttack, s.baseDefense, s.playerLevel,
                    s.equippedWeapon, s.equippedArmor, s.dopamine,
                    s.debugAttackOverride, s.debugDefenseOverride);
            atkTitle = Localization.t("hud.atk_total");
            defTitle = Localization.t("hud.def_total");
            atkTotalText = breakdown.finalAttackDisplay;
            defTotalText = String.valueOf(breakdown.defenseTotalRounded);
            formatAttackBreakdownLines(breakdown, atkLines);
            formatDefenseBreakdownLines(breakdown, defLines);

            weaponHeader = Localization.t("hud.wpn") + ": "
                    + (s.equippedWeapon != null
                    ? s.equippedWeapon.kind.label() + Item.formatEnhanceTag(s.equippedWeapon.enhanceLevel)
                    : "-");
            formatEquipEffectLines(s.equippedWeapon, MAX_HUD_WEAPON_EFFECT_LINES,
                    weaponEffectLines, equipScratch);
            armorHeader = Localization.t("hud.arm") + ": "
                    + (s.equippedArmor != null
                    ? s.equippedArmor.kind.label() + Item.formatEnhanceTag(s.equippedArmor.enhanceLevel)
                    : "-");
            formatEquipEffectLines(s.equippedArmor, MAX_HUD_ARMOR_EFFECT_LINES,
                    armorEffectLines, equipScratch);

            recentTitle = Localization.t("hud.recent");
            for (int i = 0; i < shown; i++) {
                String action = recentActions[i];
                String key = "picked".equals(action) ? "hud.recent_picked"
                        : "equipped".equals(action) ? "hud.recent_equipped"
                        : "hud.recent_used";
                recentLines[i] = "・" + Localization.t(key, recentKinds[i].label());
            }
            invEmptyText = Localization.t("inv.empty");
            startMenuText = Localization.t("hud.start_menu");

            valid = true;
            rebuildCount++;
            return true;
        }

        int rebuildCount() {
            return rebuildCount;
        }

        private void syncHeadingFont(Object fontKey) {
            if (cachedHeadingFont != fontKey) {
                cachedHeadingFont = fontKey;
                cachedLvLabel = null;
                cachedAtkTitleKey = null;
                cachedDefTitleKey = null;
            }
        }

        float lvLabelWidth(String label, Object fontKey, TextWidthMeasurer measurer) {
            syncHeadingFont(fontKey);
            if (cachedLvLabel == null || !cachedLvLabel.equals(label)) {
                cachedLvLabel = label;
                cachedLvLabelWidth = measurer.measure(label);
            }
            return cachedLvLabelWidth;
        }

        float atkTitleWidth(Object fontKey, TextWidthMeasurer measurer) {
            syncHeadingFont(fontKey);
            if (cachedAtkTitleKey == null || !cachedAtkTitleKey.equals(atkTitle)) {
                cachedAtkTitleKey = atkTitle;
                cachedAtkTitleWidth = measurer.measure(atkTitle);
            }
            return cachedAtkTitleWidth;
        }

        float defTitleWidth(Object fontKey, TextWidthMeasurer measurer) {
            syncHeadingFont(fontKey);
            if (cachedDefTitleKey == null || !cachedDefTitleKey.equals(defTitle)) {
                cachedDefTitleKey = defTitle;
                cachedDefTitleWidth = measurer.measure(defTitle);
            }
            return cachedDefTitleWidth;
        }

        private boolean recentMatches(int shown, List<Item.Kind> kinds, List<String> actions) {
            if (shown != recentShown) {
                return false;
            }
            for (int i = 0; i < shown; i++) {
                if (kinds.get(i) != recentKinds[i]) {
                    return false;
                }
                String a = actions.get(i);
                String cached = recentActions[i];
                if (a == null ? cached != null : !a.equals(cached)) {
                    return false;
                }
            }
            return true;
        }

        private static boolean integerEquals(Integer a, Integer b) {
            return a == null ? b == null : a.equals(b);
        }

        private static boolean equipMatches(Item item, boolean hadItem, Item.Kind kind,
                                            int enhanceLevel, ComboEffect comboEffect,
                                            int comboBonusPercent, List<ItemEffect> cachedEffects) {
            if (item == null) {
                return !hadItem;
            }
            if (!hadItem
                    || item.kind != kind
                    || item.enhanceLevel != enhanceLevel
                    || item.comboEffect != comboEffect
                    || item.comboBonusPercent != comboBonusPercent) {
                return false;
            }
            int size = item.effects != null ? item.effects.size() : 0;
            if (size != cachedEffects.size()) {
                return false;
            }
            for (int i = 0; i < size; i++) {
                ItemEffect a = item.effects.get(i);
                ItemEffect b = cachedEffects.get(i);
                if (a == null ? b != null : !a.equals(b)) {
                    return false;
                }
            }
            return true;
        }

        private static void copyEffects(List<ItemEffect> src, List<ItemEffect> dst) {
            dst.clear();
            if (src != null) {
                for (int i = 0, n = src.size(); i < n; i++) {
                    dst.add(src.get(i));
                }
            }
        }
    }

    /** 左HUDの縦内訳・装備効果行のレイアウト定数検証用に最大高さを返す。 */
    static float computeLeftHudVerticalHeight(int statusBadgeRows,
                                              int atkDetailLines,
                                              int defDetailLines,
                                              int weaponEffectLines,
                                              int armorEffectLines,
                                              boolean wrappedWeaponName,
                                              boolean wrappedArmorName) {
        float y = 0f;
        y += 48f + 40f + 48f; // フロア2行 + 区切り + HP/DP
        if (statusBadgeRows > 0) {
            y += statusBadgeRows * (STATUS_BADGE_H + STATUS_BADGE_GAP_Y) + 6f;
        }
        y += HUD_SECTION_ROW_H + 1f; // Lv
        y += HUD_SUB_LINE_H + atkDetailLines * HUD_SUB_LINE_H + 4f; // 攻撃力 + 内訳
        y += HUD_SUB_LINE_H + defDetailLines * HUD_SUB_LINE_H + 4f; // 防御力 + 内訳
        y += HUD_SECTION_ROW_H * (wrappedWeaponName ? 2 : 1) + weaponEffectLines * HUD_SUB_LINE_H;
        y += HUD_SECTION_ROW_H * (wrappedArmorName ? 2 : 1) + armorEffectLines * HUD_SUB_LINE_H;
        y += 6f + 16f; // 区切り
        y += HUD_SECTION_ROW_H * 2f; // ターン・所持金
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
        Localization.Language hudLang = Localization.getLanguage();
        highFreqCache.update(s, hudLang);
        statusBadgeCount = 0;
        if (s.playerStatus != null && s.playerStatus.any()) {
            BitmapFont badgeFont = Fonts.hudSmallFont;
            float curX = lx;
            float curY = dpRowY - lineH;
            StatusEffect.Kind[] kinds = StatusEffect.KINDS;
            for (int i = 0; i < kinds.length; i++) {
                StatusEffect.Kind kind = kinds[i];
                int rem = s.playerStatus.remaining(kind);
                if (rem <= 0) {
                    continue;
                }
                String label = highFreqCache.statusBadgeLabel(i, kind, rem, hudLang);
                activeWrapFont = badgeFont;
                float labelW = highFreqCache.statusBadgeWidth(
                        i, kind, rem, hudLang, badgeFont, hudWidthMeasurer);
                float bw = labelW + STATUS_BADGE_PAD_X * 2f;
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
        hudStatSeparatorCount = 0;

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // 左右HUDは16pxフォントを等倍で描く。24pxフォントの0.75倍縮小は
        // ビットマップが潰れて文字ががくがくするため使わない（2026-12-13指摘）。
        BitmapFont hudFont = Fonts.hudSmallFont;
        float y = topY - lineH;
        hudFont.setColor(Color.WHITE);
        // 低頻度セクション（フロア見出し・内訳・装備・最近のアイテム4件）を単一キャッシュで更新（Issue #596）。
        lowFreqCache.update(s);

        // フロア情報：階数・フロア種別／テーマ・ボスマーク
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        hudFont.draw(batch, lowFreqCache.floorLine, lx, y);
        y -= lineH;
        hudFont.setColor(UiTheme.TEXT_MUTED);
        hudFont.draw(batch, lowFreqCache.themeLine, lx, y);
        // フロア情報と区切り線がくっつかないよう余白を広めに取る
        // （2026-12-13、にゅーいちの指摘）。
        y -= 22;
        addHudDivider(lx, y, lw);
        y -= 18;
        // HPバー行（バーは shapes で描画済み）
        hudFont.setColor(UiTheme.HEAL_TEXT);
        hudFont.draw(batch, "HP", lx, y);
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        hudFont.draw(batch, highFreqCache.hpText, barX + barW + 8, y);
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
        hudFont.draw(batch, highFreqCache.dpText, barX + barW + 8, y);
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
        // Lv と 攻撃力・防御力の縦内訳（Issue #524）。計算は #511 と同じ StatusBreakdown を共有し、キャッシュを再利用（Issue #596）。
        // 1行目: Lv <数値>
        activeWrapFont = hudFont;
        String lvLabel = "Lv";
        hudFont.setColor(UiTheme.TEXT_MUTED);
        float lvW = lowFreqCache.lvLabelWidth(lvLabel, hudFont, hudWidthMeasurer);
        hudFont.draw(batch, lvLabel, lx, y);
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        hudFont.draw(batch, lowFreqCache.lvText, lx + lvW + HUD_STAT_LABEL_GAP, y);
        y -= HUD_SECTION_ROW_H + 1f;

        // 攻撃力 <合計> ＋ 内訳行（身体能力 / 武器 / 攻撃力強化 / DP効果 / バフ・デバフ）
        // 2回攻撃装備時は #521 の連続攻撃移行まで 5×2 表記（finalAttackDisplay）を維持し、1打減衰の誤認を防ぐ。
        hudFont.setColor(UiTheme.TEXT_MUTED);
        float atkTitleW = lowFreqCache.atkTitleWidth(hudFont, hudWidthMeasurer);
        hudFont.draw(batch, lowFreqCache.atkTitle, lx, y);
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        hudFont.draw(batch, lowFreqCache.atkTotalText, lx + atkTitleW + HUD_STAT_LABEL_GAP, y);
        y -= HUD_SUB_LINE_H;
        float atkTopY = y;
        hudFont.setColor(UiTheme.TEXT_MUTED);
        for (int i = 0, n = lowFreqCache.atkLines.size(); i < n; i++) {
            hudFont.draw(batch, lowFreqCache.atkLines.get(i), lx + HUD_SUB_INDENT, y);
            y -= HUD_SUB_LINE_H;
        }
        if (!lowFreqCache.atkLines.isEmpty()) {
            addHudStatSeparator(lx + 2f, y + 5f,
                    UiTheme.BORDER_HAIRLINE, (atkTopY - y) - 4f);
        }
        y -= 4f;

        // 防御力 <合計> ＋ 内訳行（身体能力 / 防具 / DP効果 / バフ・デバフ）
        hudFont.setColor(UiTheme.TEXT_MUTED);
        float defTitleW = lowFreqCache.defTitleWidth(hudFont, hudWidthMeasurer);
        hudFont.draw(batch, lowFreqCache.defTitle, lx, y);
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        hudFont.draw(batch, lowFreqCache.defTotalText, lx + defTitleW + HUD_STAT_LABEL_GAP, y);
        y -= HUD_SUB_LINE_H;
        float defTopY = y;
        hudFont.setColor(UiTheme.TEXT_MUTED);
        for (int i = 0, n = lowFreqCache.defLines.size(); i < n; i++) {
            hudFont.draw(batch, lowFreqCache.defLines.get(i), lx + HUD_SUB_INDENT, y);
            y -= HUD_SUB_LINE_H;
        }
        if (!lowFreqCache.defLines.isEmpty()) {
            addHudStatSeparator(lx + 2f, y + 5f,
                    UiTheme.BORDER_HAIRLINE, (defTopY - y) - 4f);
        }
        y -= 4f;

        // 武器・防具と各確率・条件付き効果（Issue #524）。長い名前は各行で折り返す。
        if (s.equippedWeapon != null && s.equippedWeapon.enhanceLevel < 0) {
            hudFont.setColor(UiTheme.DANGER_TEXT);
        } else {
            hudFont.setColor(UiTheme.TEXT_PRIMARY);
        }
        y = drawWrapped(lx, lw, y, lowFreqCache.weaponHeader, HUD_SECTION_ROW_H);
        if (!lowFreqCache.weaponEffectLines.isEmpty()) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            for (int i = 0, n = lowFreqCache.weaponEffectLines.size(); i < n; i++) {
                y = drawWrapped(lx + HUD_SUB_INDENT, lw - HUD_SUB_INDENT, y,
                        lowFreqCache.weaponEffectLines.get(i), HUD_SUB_LINE_H);
            }
        }
        if (s.equippedArmor != null && s.equippedArmor.enhanceLevel < 0) {
            hudFont.setColor(UiTheme.DANGER_TEXT);
        } else {
            hudFont.setColor(UiTheme.TEXT_PRIMARY);
        }
        y = drawWrapped(lx, lw, y, lowFreqCache.armorHeader, HUD_SECTION_ROW_H);
        if (!lowFreqCache.armorEffectLines.isEmpty()) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            for (int i = 0, n = lowFreqCache.armorEffectLines.size(); i < n; i++) {
                y = drawWrapped(lx + HUD_SUB_INDENT, lw - HUD_SUB_INDENT, y,
                        lowFreqCache.armorEffectLines.get(i), HUD_SUB_LINE_H);
            }
        }
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        y -= 6;
        addHudDivider(lx, y, lw);
        y -= 16;
        // ターン・所持金（進行情報としてステータスと分ける。Issue #196 で2行化＋円表記）
        // 常時放送欄と左HUDログは廃止し、下部2行メッセージへ移行（Issue #176）。
        hudFont.setColor(UiTheme.GOLD_TEXT);
        hudFont.draw(batch, highFreqCache.turnText, lx, y);
        y -= HUD_SECTION_ROW_H;
        hudFont.draw(batch, highFreqCache.goldText, lx, y);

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
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        drawHudTextWithShadow(hudFont, highFreqCache.invTitleText, rx, ry);
        ry -= lineH + 4f;
        // 最近のアイテム4件（新しいものが上。拾った／使用／装備）
        hudFont.setColor(UiTheme.TEXT_MUTED);
        drawHudTextWithShadow(hudFont, lowFreqCache.recentTitle, rx, ry);
        ry -= lineH + 2f;
        int shown = lowFreqCache.recentShown;
        hudFont.setColor(UiTheme.TEXT_PRIMARY);
        for (int i = 0; i < shown; i++) {
            ry = drawWrapped(rx, rw, ry, lowFreqCache.recentLines[i], 24f, true);
            ry -= 2f;
        }
        if (shown == 0) {
            hudFont.setColor(UiTheme.TEXT_MUTED);
            drawHudTextWithShadow(hudFont, lowFreqCache.invEmptyText, rx, ry);
            ry -= lineH;
        }
        // 操作ガイド常時表示は廃止し、初見発見性のため START: メニュー のみ右HUD下部に薄く残す（Issue #176）。
        float hintY = Math.min(ry - 14f, bottomY + 26f);
        hudFont.setColor(UiTheme.TEXT_META);
        drawHudTextWithShadow(hudFont, lowFreqCache.startMenuText, rx, hintY);
        hudFont.setColor(Color.WHITE);
        // 区切り線（B案）：whitePixel で同一 SpriteBatch 内に統合描画し、2回目 ShapeRenderer 切替を削減（Issue #427）
        drawHudDividers(s.whitePixel);
        batch.end();
    }

    /** 蓄積済みの HUD 区切り線（横線・縦内訳線）を whitePixel テクスチャで一括描画し、描画カラーを白に戻す。 */
    private void drawHudDividers(Texture whitePixel) {
        if (whitePixel == null || (hudDividerCount <= 0 && hudStatSeparatorCount <= 0)) {
            return;
        }
        if (hudDividerCount > 0) {
            batch.setColor(HUD_DIVIDER_R, HUD_DIVIDER_G, HUD_DIVIDER_B, HUD_DIVIDER_A);
            for (int i = 0; i < hudDividerCount; i++) {
                int idx = i * 3;
                batch.draw(whitePixel, hudDividers[idx], hudDividers[idx + 1],
                        hudDividers[idx + 2], HUD_DIVIDER_HEIGHT);
            }
        }
        if (hudStatSeparatorCount > 0) {
            batch.setColor(HUD_STAT_SEP_R, HUD_STAT_SEP_G, HUD_STAT_SEP_B, HUD_STAT_SEP_A);
            for (int i = 0; i < hudStatSeparatorCount; i++) {
                int idx = i * 4;
                batch.draw(whitePixel, hudStatSeparators[idx], hudStatSeparators[idx + 1],
                        hudStatSeparators[idx + 2], hudStatSeparators[idx + 3]);
            }
        }
        batch.setColor(Color.WHITE);
    }

    /**
     * HUD の攻撃力表示文字列を組み立てる。GWT互換。
     */
    static String formatAttackDisplay(double playerAttackEffective, Item equippedWeapon) {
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
     * ダンジョン境界からの正規化距離 {@code t}（0＝境界、1＝画面外端）に対する左右の闇アルファを返す（Issue #917）。
     * 内側 {@link #SIDE_DARK_FADE_RATIO} のフェード帯で smoothstep により {@link #SIDE_DARK_PLATEAU_ALPHA} へ
     * 滑らかに立ち上げ、そこから画面端へ {@link #SIDE_DARK_MAX_ALPHA} まで緩やかに濃くすることで、
     * 右 HUD テキスト開始位置の視認性確保と自然な境界フェードを左右対称に両立する。
     */
    static float computeSideDarknessAlphaFromRatio(float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        if (clamped <= 0f) {
            return 0f;
        }
        if (clamped >= 1f) {
            return SIDE_DARK_MAX_ALPHA;
        }
        if (clamped < SIDE_DARK_FADE_RATIO) {
            float u = clamped / SIDE_DARK_FADE_RATIO;
            float smooth = u * u * (3f - 2f * u);
            return SIDE_DARK_PLATEAU_ALPHA * smooth;
        }
        float u = (clamped - SIDE_DARK_FADE_RATIO) / (1f - SIDE_DARK_FADE_RATIO);
        return SIDE_DARK_PLATEAU_ALPHA + (SIDE_DARK_MAX_ALPHA - SIDE_DARK_PLATEAU_ALPHA) * u;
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
            return computeSideDarknessAlphaFromRatio(t);
        }
        float rightEdgeInner = rightX - sideWidth;
        if (x > rightEdgeInner) {
            float t = (x - rightEdgeInner) / sideWidth;
            return computeSideDarknessAlphaFromRatio(t);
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

    /**
     * 左右の闇領域を {@link #SIDE_DARKNESS_ALPHA} テーブルに従う分割ストリップで描画する（Issue #917）。
     * 下部メッセージ非表示時および下部暗転の上側領域を、下部統合メッシュと同一カーブ・同一頂点列で
     * 描画することで {@code splitY} 境界の段差（シーム）を防ぐ。
     */
    private void drawSideDarknessStrips(float leftX, float dungeonRight, float y, float height,
                                        float dangerRed) {
        int colsSide = DARKNESS_SIDE_COLS;
        float stepW = MallScreen.SIDE_W / colsSide;
        // 左の闇（i = 0..colsSide）
        for (int i = 0; i < colsSide; i++) {
            float aL = SIDE_DARKNESS_ALPHA[i];
            float aR = SIDE_DARKNESS_ALPHA[i + 1];
            if (aL <= 0.0005f && aR <= 0.0005f) {
                continue;
            }
            float x0 = leftX + stepW * i;
            darkBL.set(aL > 0f ? dangerRed : 0f, 0f, 0f, aL);
            darkBR.set(aR > 0f ? dangerRed : 0f, 0f, 0f, aR);
            shapes.rect(x0, y, stepW, height, darkBL, darkBR, darkBR, darkBL);
        }
        // 右の闇（colsSide + 1 .. DARKNESS_GRID_COLS - 1）
        int rightOffset = colsSide + 1;
        for (int i = 0; i < colsSide; i++) {
            float aL = SIDE_DARKNESS_ALPHA[rightOffset + i];
            float aR = SIDE_DARKNESS_ALPHA[rightOffset + i + 1];
            if (aL <= 0.0005f && aR <= 0.0005f) {
                continue;
            }
            float x0 = dungeonRight + stepW * i;
            darkBL.set(aL > 0f ? dangerRed : 0f, 0f, 0f, aL);
            darkBR.set(aR > 0f ? dangerRed : 0f, 0f, 0f, aR);
            shapes.rect(x0, y, stepW, height, darkBL, darkBR, darkBR, darkBL);
        }
    }

    private void drawUnifiedEdgeDarkness(float leftX, float rightX, float bottomY, float topY,
                                         float dopamineDanger, float bottomMessageAlpha,
                                         float bottomMessageGradLines) {
        float dungeonRight = rightX - MallScreen.SIDE_W;
        float clampedDanger = Math.max(0f, Math.min(1f, dopamineDanger));
        float dangerRed = SIDE_DARK_DANGER_RED * clampedDanger;
        float totalH = Math.min(MallScreen.VIEW_H, computeBottomDarknessHeight(bottomMessageGradLines));
        if (bottomMessageAlpha <= 0.001f || totalH <= 0.5f) {
            // 下部メッセージ非表示時も非線形カーブを反映した左右ストリップで描画する（Issue #917）。
            drawSideDarknessStrips(leftX, dungeonRight, bottomY, MallScreen.VIEW_H, dangerRed);
            return;
        }

        // 上側（下部暗転より上）は左右の闇のみ（下部メッシュと同一カーブ・同一頂点列でシームを防ぐ）。
        float splitY = bottomY + totalH;
        float upperH = topY - splitY;
        if (upperH > 0.5f) {
            drawSideDarknessStrips(leftX, dungeonRight, splitY, upperH, dangerRed);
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
        edgeDarknessCache.update(bottomMessageAlpha, dopamineDanger);
        float[][] gridAlpha = edgeDarknessCache.alpha;
        float[][] gridRed = edgeDarknessCache.red;
        boolean hasDanger = dopamineDanger > 0f;
        for (int r = 0; r < rows; r++) {
            float y0 = bottomY + totalH * ((float) r / rows);
            float y1 = bottomY + totalH * ((float) (r + 1) / rows);
            float[] aRow0 = gridAlpha[r];
            float[] aRow1 = gridAlpha[r + 1];
            float[] rRow0 = gridRed[r];
            float[] rRow1 = gridRed[r + 1];
            for (int c = 0; c < totalCols; c++) {
                float aBL = aRow0[c];
                float aBR = aRow0[c + 1];
                float aTR = aRow1[c + 1];
                float aTL = aRow1[c];
                if (aBL <= 0.0005f && aBR <= 0.0005f && aTR <= 0.0005f && aTL <= 0.0005f) {
                    continue;
                }
                float x0 = darkGridX[c];
                float x1 = darkGridX[c + 1];
                if (hasDanger) {
                    darkBL.set(rRow0[c], 0f, 0f, aBL);
                    darkBR.set(rRow0[c + 1], 0f, 0f, aBR);
                    darkTR.set(rRow1[c + 1], 0f, 0f, aTR);
                    darkTL.set(rRow1[c], 0f, 0f, aTL);
                } else {
                    darkBL.set(0f, 0f, 0f, aBL);
                    darkBR.set(0f, 0f, 0f, aBR);
                    darkTR.set(0f, 0f, 0f, aTR);
                    darkTL.set(0f, 0f, 0f, aTL);
                }
                shapes.rect(x0, y0, x1 - x0, y1 - y0, darkBL, darkBR, darkTR, darkTL);
            }
        }
    }
}
