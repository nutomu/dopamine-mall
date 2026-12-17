package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 地雷爆発の範囲フラッシュ演出を管理する（Issue #160）。
 * 爆発位置を中心とした 3x3 マス（周囲8マス＋中心）の短い範囲フラッシュと
 * 中心の衝撃波リングの寿命・減衰をフレーム単位で更新する。
 * 誘爆時は複数座標のフラッシュを同時に保持できる。
 */
public class MineExplosionEffect {

    /** 爆発範囲フラッシュの継続時間（秒）。 */
    public static final float DURATION = 0.42f;
    /** 爆発のチェビシェフ半径（1 = 中心＋周囲8マスの 3x3）。 */
    public static final int BLAST_RADIUS = 1;

    /** 1回の地雷爆発に対応する範囲フラッシュ状態。 */
    public static final class BlastFlash {
        public final int centerX;
        public final int centerY;
        public float life;
        public final float maxLife;

        public BlastFlash(int centerX, int centerY, float maxLife) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.maxLife = maxLife;
            this.life = maxLife;
        }

        /** 残存時間比（1.0 = 発生直後、0.0 = 終了）。 */
        public float remainingRatio() {
            if (maxLife <= 0f) {
                return 0f;
            }
            float r = life / maxLife;
            return Math.max(0f, Math.min(1f, r));
        }

        /** 進行度（0.0 = 発生直後、1.0 = 終了）。 */
        public float progress() {
            return 1f - remainingRatio();
        }

        /** 被害範囲タイル（中心／周囲8マス）の不透明度。 */
        public float tileAlpha(boolean isCenter) {
            float r = remainingRatio();
            return (isCenter ? 0.62f : 0.38f) * r;
        }

        /** 中心の高温コアフラッシュの不透明度（前半で強く光り素早く消える）。 */
        public float coreAlpha() {
            float r = remainingRatio();
            if (r <= 0.35f) {
                return 0f;
            }
            return ((r - 0.35f) / 0.65f) * 0.85f;
        }

        /** 中心から広がる衝撃波リングの半径（タイル単位）。 */
        public float shockwaveRadiusTiles() {
            return 0.35f + 1.30f * progress();
        }
    }

    private final List<BlastFlash> flashes = new ArrayList<BlastFlash>();

    /** 指定タイル座標での爆発フラッシュを登録する。 */
    public void trigger(int centerX, int centerY) {
        flashes.add(new BlastFlash(centerX, centerY, DURATION));
    }

    /** 経過時間 delta 秒だけ全フラッシュを進め、終了したものを除く。 */
    public void update(float delta) {
        if (delta <= 0f) {
            return;
        }
        for (int i = flashes.size() - 1; i >= 0; i--) {
            BlastFlash fx = flashes.get(i);
            fx.life -= delta;
            if (fx.life <= 0f) {
                flashes.remove(i);
            }
        }
    }

    /** フロア移動やリスタート時に演出をすべて消去する。 */
    public void clear() {
        flashes.clear();
    }

    /** 現在再生中の爆発フラッシュ一覧（読み取り専用）。 */
    public List<BlastFlash> activeFlashes() {
        return Collections.unmodifiableList(flashes);
    }

    public int activeCount() {
        return flashes.size();
    }

    public boolean isEmpty() {
        return flashes.isEmpty();
    }
}
