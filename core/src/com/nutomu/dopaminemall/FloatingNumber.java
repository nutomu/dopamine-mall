package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;

/**
 * 敵・主人公の頭上にダメージ／回復数値をポップ表示するための純粋データ・状態管理クラス
 * （Issue #279 第2段階：D 数値のフィールド表示）。
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class FloatingNumber {

    public enum Kind {
        ENEMY_DAMAGE(1.00f, 0.96f, 0.86f),
        CRITICAL_DAMAGE(1.00f, 0.82f, 0.18f),
        PLAYER_DAMAGE(1.00f, 0.42f, 0.36f),
        HEAL(0.42f, 0.96f, 0.56f);

        public final float r;
        public final float g;
        public final float b;

        Kind(float r, float g, float b) {
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    public static final class Entry {
        public final int tileX;
        public final int tileY;
        public final String text;
        public final Kind kind;
        public final float stackOffsetY;
        public float elapsed;

        Entry(int tileX, int tileY, String text, Kind kind, float stackOffsetY) {
            this.tileX = tileX;
            this.tileY = tileY;
            this.text = text;
            this.kind = kind;
            this.stackOffsetY = stackOffsetY;
            this.elapsed = 0f;
        }
    }

    /** 1件あたりの表示時間（秒）。調整可能定数。 */
    public static final float DURATION = 0.72f;
    /** 消滅前フェードアウト時間（秒）。 */
    public static final float FADE_OUT = 0.28f;
    /** 表示期間中の上昇距離（ピクセル）。 */
    public static final float RISE_PX = 28f;
    /** キャラクター頭上の開始オフセット（ピクセル）。 */
    public static final float INITIAL_OFFSET_Y = 24f;
    /** 同一タイルへ連続発生した際の縦ずらし幅（ピクセル）。 */
    public static final float STACK_OFFSET_Y = 18f;
    /** 同一タイルで縦ずらし判定を行う経過時間しきい値（秒）。 */
    public static final float STACK_WINDOW = 0.35f;
    /** 同時表示数の上限（超えた場合は最古の通常ダメージを優先削除し、無ければ最古を削除して描画負荷を抑える）。 */
    public static final int MAX_POPUPS = 24;

    private final List<Entry> entries = new ArrayList<Entry>();

    /** 上限超過時に優先保護すべき重要ポップ（会心・被弾・回復）かどうか。 */
    public static boolean isImportant(Kind kind) {
        return kind != null && kind != Kind.ENEMY_DAMAGE;
    }

    public void spawnDamage(int tileX, int tileY, int amount, boolean critical, boolean toPlayer) {
        if (amount <= 0) {
            return;
        }
        Kind kind = toPlayer ? Kind.PLAYER_DAMAGE
                : (critical ? Kind.CRITICAL_DAMAGE : Kind.ENEMY_DAMAGE);
        String text = critical ? (amount + "!") : String.valueOf(amount);
        spawn(tileX, tileY, text, kind);
    }

    public void spawnHeal(int tileX, int tileY, int amount) {
        if (amount <= 0) {
            return;
        }
        spawn(tileX, tileY, "+" + amount, Kind.HEAL);
    }

    public void spawn(int tileX, int tileY, String text, Kind kind) {
        if (text == null || text.isEmpty() || kind == null) {
            return;
        }
        if (entries.size() >= MAX_POPUPS) {
            entries.remove(findEvictionIndex());
        }
        int sameTileRecent = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.tileX == tileX && e.tileY == tileY && e.elapsed < STACK_WINDOW) {
                sameTileRecent++;
            }
        }
        entries.add(new Entry(tileX, tileY, text, kind, sameTileRecent * STACK_OFFSET_Y));
    }

    private int findEvictionIndex() {
        for (int i = 0; i < entries.size(); i++) {
            if (!isImportant(entries.get(i).kind)) {
                return i;
            }
        }
        return 0;
    }

    public void update(float delta) {
        if (delta <= 0f || entries.isEmpty()) {
            return;
        }
        float step = Math.min(delta, 0.25f);
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            e.elapsed += step;
            if (e.elapsed >= DURATION) {
                entries.remove(i);
            }
        }
    }

    public void clear() {
        entries.clear();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public int size() {
        return entries.size();
    }

    public Entry get(int index) {
        return entries.get(index);
    }

    /** タイル中心から上方向への描画オフセット（ピクセル）。ease-out でふわりと上がる。 */
    public static float offsetY(Entry e) {
        float t = Math.max(0f, Math.min(1f, e.elapsed / DURATION));
        float eased = 1f - (1f - t) * (1f - t);
        return INITIAL_OFFSET_Y + e.stackOffsetY + RISE_PX * eased;
    }

    /** 描画アルファ（0〜1）。 */
    public static float alpha(Entry e) {
        if (e.elapsed < 0f || e.elapsed >= DURATION) {
            return 0f;
        }
        float remaining = DURATION - e.elapsed;
        if (FADE_OUT > 0f && remaining < FADE_OUT) {
            return remaining / FADE_OUT;
        }
        return 1f;
    }
}
