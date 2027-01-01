package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

import java.util.Random;

/**
 * Issue #450（第1段階）：固定容量パーティクルプール・一括描画基盤と、
 * 戦闘代表演出（通常攻撃・被ダメージ・敵撃破）＋非ブロッキング短ヒットストップ・
 * 軽量画面シェイク・演出軽減モードを管理するクラス。
 *
 * <p>設計方針:
 * <ul>
 *   <li>プレイ中のオブジェクト生成ゼロ（固定配列 {@link #MAX_CAPACITY} 件を再利用）</li>
 *   <li>{@code sprites.whitePixel} を用いた {@link SpriteBatch} 一括描画（通常アルファ→加算ブレンドの最大2パス）とし、
 *       ワールド {@code ShapeRenderer} パスを増やさない（Issue #432 の空フレームスキップと完全両立）</li>
 *   <li>ヒットストップ（35〜50ms）は視覚タイマーのみを対象とし、ターン進行や移動入力を一切ブロックしない</li>
 *   <li>演出軽減モード（{@link #setReducedEffects(boolean)}）では画面シェイク・ヒットストップを無効化し、
 *       粒子上限を抑えつつ、当たり・被弾・撃破の視認性は維持する</li>
 * </ul>
 */
public class CombatEffectSystem {

    /** プール全体の固定容量（通常モード上限）。 */
    public static final int MAX_CAPACITY = 256;
    /** 演出軽減モード時の同時アクティブ上限。 */
    public static final int REDUCED_CAPACITY = 96;

    /** 通常攻撃の視覚ヒットストップ時間（秒）。 */
    static final float HITSTOP_NORMAL = 0.035f;
    /** 会心・ボス命中時の視覚ヒットストップ時間（秒）。 */
    static final float HITSTOP_HEAVY = 0.050f;
    /** ヒットストップの上限（秒）。ターン制テンポを崩さないため 60ms 以内に抑える。 */
    static final float MAX_HITSTOP = 0.060f;

    /** 通常攻撃時の軽量シェイク振幅（px）と持続時間（秒）。 */
    static final float SHAKE_ATTACK_AMP = 2.5f;
    static final float SHAKE_ATTACK_DUR = 0.075f;
    /** 会心・ボス命中時のシェイク振幅（px）と持続時間（秒）。 */
    static final float SHAKE_HEAVY_AMP = 4.5f;
    static final float SHAKE_HEAVY_DUR = 0.11f;
    /** 被ダメージ時のシェイク振幅（px）と持続時間（秒）。 */
    static final float SHAKE_DAMAGE_AMP = 3.5f;
    static final float SHAKE_DAMAGE_DANGER_AMP = 6.0f;
    static final float SHAKE_DAMAGE_DUR = 0.12f;
    /** 叫び・威嚇スキル時の軽量シェイク振幅（px）と持続時間（秒、Issue #821）。 */
    static final float SHAKE_SHOUT_AMP = 2.8f;
    static final float SHAKE_SHOUT_DUR = 0.11f;

    /** 通常／軽減モード時の画面フラッシュ最大不透明度。 */
    public static final float FLASH_ALPHA_NORMAL = 0.22f;
    public static final float FLASH_ALPHA_REDUCED = 0.08f;

    /** パーティクルの描画種別。 */
    public enum Kind {
        /** 進行方向へ伸びる鋭い火花（加算ブレンド）。 */
        SPARK,
        /** 中心から柔らかく光るダイヤ状フラッシュ（加算ブレンド）。 */
        GLOW,
        /** 回転しながら散るピクセル破片（通常アルファ）。 */
        SHARD,
        /** 上へ漂いながら広がる煙パフ（通常アルファ）。 */
        SMOKE,
        /** 外側へ広がる薄い円形衝撃リング（加算ブレンド）。 */
        RING
    }

    /** プール内で再利用するパーティクル要素（プレイ中 new しない）。 */
    static final class PooledParticle {
        boolean active;
        Kind kind = Kind.SPARK;
        boolean additive;
        /** タイル座標（整数がタイル中心、+y が画面下方向）。 */
        float x, y;
        /** 速度（タイル/秒）。 */
        float vx, vy;
        /** 重力加速度（タイル/秒^2、+が下向き）。 */
        float gravity;
        /** 速度減衰係数（1/秒）。 */
        float drag;
        float life, maxLife;
        /** ピクセル単位の開始／終了サイズ。 */
        float sizeStart, sizeEnd;
        /** 回転角（度）と角速度（度/秒）。 */
        float angleDeg, angularVelDeg;
        /** 開始色・終了色・最大不透明度。 */
        float r0, g0, b0;
        float r1, g1, b1;
        float alpha;
    }

    private final PooledParticle[] pool;
    private final Random rng;

    private int activeCount = 0;
    private int peakActiveCount = 0;
    private int totalSpawned = 0;
    private int droppedByCapCount = 0;
    private int lastDrawPasses = 0;

    private boolean reducedEffects = false;

    private float hitStopTimer = 0f;
    private float shakeTimer = 0f;
    private float shakeDuration = 0f;
    private float shakeAmplitude = 0f;
    private float shakeOffsetX = 0f;
    private float shakeOffsetY = 0f;

    public CombatEffectSystem() {
        this(new Random());
    }

    public CombatEffectSystem(Random rng) {
        this.rng = rng != null ? rng : new Random();
        this.pool = new PooledParticle[MAX_CAPACITY];
        for (int i = 0; i < MAX_CAPACITY; i++) {
            this.pool[i] = new PooledParticle();
        }
    }

    public boolean isReducedEffects() {
        return reducedEffects;
    }

    public void setReducedEffects(boolean reduced) {
        this.reducedEffects = reduced;
        if (reduced) {
            hitStopTimer = 0f;
            shakeTimer = 0f;
            shakeDuration = 0f;
            shakeAmplitude = 0f;
            shakeOffsetX = 0f;
            shakeOffsetY = 0f;
        }
    }

    /** 現在の設定に応じたアクティブ粒子数上限を返す。 */
    public int effectiveCapacity() {
        return reducedEffects ? REDUCED_CAPACITY : MAX_CAPACITY;
    }

    /** 現在の設定に応じた画面フラッシュ最大不透明度を返す。 */
    public float flashMaxAlpha() {
        return reducedEffects ? FLASH_ALPHA_REDUCED : FLASH_ALPHA_NORMAL;
    }

    /** 全パーティクル・ヒットストップ・シェイクをクリアする（設定フラグは維持）。 */
    public void clear() {
        for (int i = 0; i < MAX_CAPACITY; i++) {
            pool[i].active = false;
        }
        activeCount = 0;
        hitStopTimer = 0f;
        shakeTimer = 0f;
        shakeDuration = 0f;
        shakeAmplitude = 0f;
        shakeOffsetX = 0f;
        shakeOffsetY = 0f;
        lastDrawPasses = 0;
    }

    /** 計測カウンタをリセットする。 */
    public void resetStats() {
        peakActiveCount = activeCount;
        totalSpawned = 0;
        droppedByCapCount = 0;
    }

    public int activeCount() {
        return activeCount;
    }

    public int peakActiveCount() {
        return peakActiveCount;
    }

    public int totalSpawned() {
        return totalSpawned;
    }

    public int droppedByCapCount() {
        return droppedByCapCount;
    }

    public int lastDrawPasses() {
        return lastDrawPasses;
    }

    public float hitStopRemaining() {
        return hitStopTimer;
    }

    public float shakeRemaining() {
        return shakeTimer;
    }

    public float shakeOffsetX() {
        return shakeOffsetX;
    }

    public float shakeOffsetY() {
        return shakeOffsetY;
    }

    /**
     * 1フレーム分の演出タイマーとパーティクルを更新する。
     *
     * @param delta 実フレーム経過時間（秒）
     * @return 視覚エフェクト（斬撃・星・突進など）へ渡す実効デルタ（ヒットストップ中は 0f）
     */
    public float update(float delta) {
        if (delta <= 0f) {
            return 0f;
        }
        float clamped = Math.min(delta, 0.1f);

        // シェイクはヒットストップ中も滑らかに減衰させる
        if (shakeTimer > 0f && !reducedEffects) {
            shakeTimer = Math.max(0f, shakeTimer - clamped);
            if (shakeTimer <= 0f || shakeDuration <= 0f) {
                shakeOffsetX = 0f;
                shakeOffsetY = 0f;
            } else {
                float decay = shakeTimer / shakeDuration;
                float mag = shakeAmplitude * decay;
                shakeOffsetX = (rng.nextFloat() * 2f - 1f) * mag;
                shakeOffsetY = (rng.nextFloat() * 2f - 1f) * mag;
            }
        } else {
            shakeOffsetX = 0f;
            shakeOffsetY = 0f;
        }

        // 視覚ヒットストップ（入力・ターン進行は一切止めず、視覚演出の進行のみ一瞬止める）
        float visualDelta = clamped;
        if (hitStopTimer > 0f && !reducedEffects) {
            if (clamped < hitStopTimer) {
                hitStopTimer -= clamped;
                return 0f;
            }
            visualDelta = clamped - hitStopTimer;
            hitStopTimer = 0f;
        }

        int alive = 0;
        for (int i = 0; i < MAX_CAPACITY; i++) {
            PooledParticle p = pool[i];
            if (!p.active) {
                continue;
            }
            p.life -= visualDelta;
            if (p.life <= 0f) {
                p.active = false;
                continue;
            }
            if (p.drag > 0f) {
                float damp = Math.max(0f, 1f - p.drag * visualDelta);
                p.vx *= damp;
                p.vy *= damp;
            }
            p.vy += p.gravity * visualDelta;
            p.x += p.vx * visualDelta;
            p.y += p.vy * visualDelta;
            p.angleDeg += p.angularVelDeg * visualDelta;
            alive++;
        }
        activeCount = alive;
        return visualDelta;
    }

    /**
     * 通常攻撃（会心・ボス命中・2回攻撃の強弱込み）の代表演出を発生させる。
     * 既存の斬撃スプライト・ヒット星の下地に重ねる前提で設計されている。
     */
    public void spawnAttackEffect(float tx, float ty, int dirX, int dirY,
            boolean critical, boolean bossHit, boolean doubleHit) {
        boolean heavy = critical || bossHit;
        int sparkCount = heavy ? 10 : (doubleHit ? 8 : 6);
        if (reducedEffects) {
            sparkCount = Math.max(3, sparkCount / 2);
        }

        float baseAngle = (dirX == 0 && dirY == 0)
                ? 0f
                : (float) Math.atan2(dirY, dirX);

        // 1. 攻撃方向へ飛ぶ鋭い火花（加算ブレンド）
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle p = acquire();
            if (p == null) {
                break;
            }
            float spread = (rng.nextFloat() - 0.5f) * (heavy ? 1.9f : 1.5f);
            float ang = baseAngle + spread;
            float speed = (heavy ? 2.4f : 1.8f) + rng.nextFloat() * (heavy ? 2.6f : 1.8f);
            p.kind = Kind.SPARK;
            p.additive = true;
            p.x = tx + (rng.nextFloat() - 0.5f) * 0.22f;
            p.y = ty + (rng.nextFloat() - 0.5f) * 0.22f;
            p.vx = (float) Math.cos(ang) * speed;
            p.vy = (float) Math.sin(ang) * speed;
            p.gravity = 0.6f;
            p.drag = 4.2f;
            p.maxLife = p.life = (heavy ? 0.20f : 0.16f) + rng.nextFloat() * 0.10f;
            p.sizeStart = heavy ? 14f : 10f;
            p.sizeEnd = 3f;
            p.angleDeg = 0f;
            p.angularVelDeg = 0f;
            if (critical) {
                p.r0 = 1.0f; p.g0 = 0.98f; p.b0 = 0.72f;
                p.r1 = 1.0f; p.g1 = 0.52f; p.b1 = 0.14f;
            } else if (doubleHit) {
                p.r0 = 0.85f; p.g0 = 0.98f; p.b0 = 1.0f;
                p.r1 = 0.35f; p.g1 = 0.75f; p.b1 = 1.0f;
            } else {
                p.r0 = 1.0f; p.g0 = 0.96f; p.b0 = 0.78f;
                p.r1 = 1.0f; p.g1 = 0.72f; p.b1 = 0.24f;
            }
            p.alpha = reducedEffects ? 0.70f : 0.95f;
        }

        // 2. 命中点の柔らかいコア発光（加算ブレンド）
        PooledParticle glow = acquire();
        if (glow != null) {
            glow.kind = Kind.GLOW;
            glow.additive = true;
            glow.x = tx;
            glow.y = ty;
            glow.vx = 0f;
            glow.vy = 0f;
            glow.gravity = 0f;
            glow.drag = 0f;
            glow.maxLife = glow.life = heavy ? 0.18f : 0.13f;
            glow.sizeStart = heavy ? 22f : 16f;
            glow.sizeEnd = heavy ? 46f : 32f;
            glow.angleDeg = 45f;
            glow.angularVelDeg = 120f;
            glow.r0 = 1.0f; glow.g0 = critical ? 0.92f : 0.96f; glow.b0 = critical ? 0.50f : 0.76f;
            glow.r1 = 1.0f; glow.g1 = 0.62f; glow.b1 = 0.18f;
            glow.alpha = reducedEffects ? 0.30f : 0.55f;
        }

        // 3. 衝撃波リング（加算ブレンド・円形）
        int ringCount = (heavy && !reducedEffects) ? 2 : 1;
        for (int r = 0; r < ringCount; r++) {
            PooledParticle ring = acquire();
            if (ring == null) {
                break;
            }
            ring.kind = Kind.RING;
            ring.additive = true;
            ring.x = tx;
            ring.y = ty;
            ring.vx = 0f;
            ring.vy = 0f;
            ring.gravity = 0f;
            ring.drag = 0f;
            ring.maxLife = ring.life = (heavy ? 0.22f : 0.17f) + r * 0.05f;
            ring.sizeStart = 18f + r * 8f;
            ring.sizeEnd = (heavy ? 76f : 56f) + r * 16f;
            ring.angleDeg = 0f;
            ring.angularVelDeg = 0f;
            ring.r0 = 1.0f; ring.g0 = critical ? 0.88f : 0.95f; ring.b0 = critical ? 0.35f : 0.65f;
            ring.r1 = 1.0f; ring.g1 = 0.55f; ring.b1 = 0.18f;
            ring.alpha = reducedEffects ? 0.25f : 0.45f;
        }

        if (!reducedEffects) {
            triggerHitStop(heavy ? HITSTOP_HEAVY : HITSTOP_NORMAL);
            triggerShake(heavy ? SHAKE_HEAVY_AMP : SHAKE_ATTACK_AMP,
                    heavy ? SHAKE_HEAVY_DUR : SHAKE_ATTACK_DUR);
        }
    }

    /**
     * プレイヤー被ダメージ時の代表演出（方向火花・赤リング・危険度連動シェイク）を発生させる。
     */
    public void spawnPlayerDamageEffect(float px, float py, int knockDirX, int knockDirY,
            int damage, int playerHp, int playerMaxHp) {
        boolean danger = playerMaxHp > 0 && (playerHp * 10 <= playerMaxHp * 3 || damage * 4 >= playerMaxHp);
        int sparkCount = danger ? 9 : 6;
        if (reducedEffects) {
            sparkCount = Math.max(3, sparkCount / 2);
        }
        float baseAngle = (knockDirX == 0 && knockDirY == 0)
                ? 0f
                : (float) Math.atan2(knockDirY, knockDirX);

        for (int i = 0; i < sparkCount; i++) {
            PooledParticle p = acquire();
            if (p == null) {
                break;
            }
            float ang = baseAngle + (rng.nextFloat() - 0.5f) * 2.1f;
            float speed = 1.6f + rng.nextFloat() * 2.2f;
            p.kind = Kind.SPARK;
            p.additive = true;
            p.x = px + (rng.nextFloat() - 0.5f) * 0.25f;
            p.y = py + (rng.nextFloat() - 0.5f) * 0.25f;
            p.vx = (float) Math.cos(ang) * speed;
            p.vy = (float) Math.sin(ang) * speed;
            p.gravity = 0.9f;
            p.drag = 3.8f;
            p.maxLife = p.life = 0.18f + rng.nextFloat() * 0.10f;
            p.sizeStart = danger ? 13f : 10f;
            p.sizeEnd = 3f;
            p.angleDeg = 0f;
            p.angularVelDeg = 0f;
            p.r0 = 1.0f; p.g0 = 0.36f; p.b0 = 0.24f;
            p.r1 = 0.85f; p.g1 = 0.08f; p.b1 = 0.08f;
            p.alpha = reducedEffects ? 0.65f : 0.92f;
        }

        PooledParticle ring = acquire();
        if (ring != null) {
            ring.kind = Kind.RING;
            ring.additive = true;
            ring.x = px;
            ring.y = py;
            ring.vx = 0f;
            ring.vy = 0f;
            ring.gravity = 0f;
            ring.drag = 0f;
            ring.maxLife = ring.life = danger ? 0.24f : 0.18f;
            ring.sizeStart = 20f;
            ring.sizeEnd = danger ? 82f : 62f;
            ring.angleDeg = 0f;
            ring.angularVelDeg = 0f;
            ring.r0 = 1.0f; ring.g0 = 0.25f; ring.b0 = 0.20f;
            ring.r1 = 0.90f; ring.g1 = 0.08f; ring.b1 = 0.10f;
            ring.alpha = reducedEffects ? 0.28f : 0.50f;
        }

        if (!reducedEffects) {
            triggerShake(danger ? SHAKE_DAMAGE_DANGER_AMP : SHAKE_DAMAGE_AMP, SHAKE_DAMAGE_DUR);
        }
    }

    /**
     * 敵撃破時の代表演出（敵カラーのピクセル破片＋上昇煙＋解散光リング）を発生させる。
     */
    public void spawnEnemyDefeatEffect(float ex, float ey, float r, float g, float b, boolean isBoss) {
        int shardCount = isBoss ? 16 : 10;
        int smokeCount = isBoss ? 6 : 3;
        if (reducedEffects) {
            shardCount = isBoss ? 8 : 5;
            smokeCount = isBoss ? 3 : 2;
        }

        // 1. ピクセル破片（敵カラーで回転しながら放物線状に散る）
        for (int i = 0; i < shardCount; i++) {
            PooledParticle p = acquire();
            if (p == null) {
                break;
            }
            float ang = rng.nextFloat() * (float) (Math.PI * 2.0);
            float speed = (isBoss ? 1.4f : 0.9f) + rng.nextFloat() * (isBoss ? 2.6f : 1.9f);
            p.kind = Kind.SHARD;
            p.additive = false;
            p.x = ex + (rng.nextFloat() - 0.5f) * 0.36f;
            p.y = ey + (rng.nextFloat() - 0.5f) * 0.36f;
            p.vx = (float) Math.cos(ang) * speed;
            p.vy = (float) Math.sin(ang) * speed - 0.6f;
            p.gravity = 2.6f;
            p.drag = 2.4f;
            p.maxLife = p.life = (isBoss ? 0.48f : 0.34f) + rng.nextFloat() * 0.22f;
            p.sizeStart = (isBoss ? 10f : 7f) + rng.nextFloat() * 4f;
            p.sizeEnd = 2f;
            p.angleDeg = rng.nextFloat() * 360f;
            p.angularVelDeg = (rng.nextFloat() - 0.5f) * 540f;
            float brighten = 0.85f + rng.nextFloat() * 0.30f;
            p.r0 = Math.min(1f, r * brighten);
            p.g0 = Math.min(1f, g * brighten);
            p.b0 = Math.min(1f, b * brighten);
            p.r1 = r * 0.45f;
            p.g1 = g * 0.45f;
            p.b1 = b * 0.45f;
            p.alpha = 0.95f;
        }

        // 2. 煙パフ（上へ緩やかに漂いながら膨張して消える）
        for (int i = 0; i < smokeCount; i++) {
            PooledParticle p = acquire();
            if (p == null) {
                break;
            }
            p.kind = Kind.SMOKE;
            p.additive = false;
            p.x = ex + (rng.nextFloat() - 0.5f) * 0.45f;
            p.y = ey + (rng.nextFloat() - 0.5f) * 0.35f;
            p.vx = (rng.nextFloat() - 0.5f) * 0.55f;
            p.vy = -(0.35f + rng.nextFloat() * 0.55f);
            p.gravity = 0f;
            p.drag = 1.6f;
            p.maxLife = p.life = (isBoss ? 0.55f : 0.40f) + rng.nextFloat() * 0.20f;
            p.sizeStart = isBoss ? 14f : 10f;
            p.sizeEnd = isBoss ? 34f : 24f;
            p.angleDeg = rng.nextFloat() * 90f;
            p.angularVelDeg = (rng.nextFloat() - 0.5f) * 60f;
            p.r0 = Math.min(1f, 0.55f + r * 0.35f);
            p.g0 = Math.min(1f, 0.55f + g * 0.35f);
            p.b0 = Math.min(1f, 0.55f + b * 0.35f);
            p.r1 = 0.25f; p.g1 = 0.25f; p.b1 = 0.30f;
            p.alpha = reducedEffects ? 0.22f : 0.35f;
        }

        // 3. 撃破時の光ほどけ（加算ブレンドのコア発光＋リング）
        PooledParticle glow = acquire();
        if (glow != null) {
            glow.kind = Kind.GLOW;
            glow.additive = true;
            glow.x = ex;
            glow.y = ey;
            glow.vx = 0f;
            glow.vy = 0f;
            glow.gravity = 0f;
            glow.drag = 0f;
            glow.maxLife = glow.life = isBoss ? 0.30f : 0.20f;
            glow.sizeStart = isBoss ? 32f : 20f;
            glow.sizeEnd = isBoss ? 78f : 48f;
            glow.angleDeg = 45f;
            glow.angularVelDeg = 90f;
            glow.r0 = Math.min(1f, r * 0.5f + 0.5f);
            glow.g0 = Math.min(1f, g * 0.5f + 0.5f);
            glow.b0 = Math.min(1f, b * 0.5f + 0.5f);
            glow.r1 = r; glow.g1 = g; glow.b1 = b;
            glow.alpha = reducedEffects ? 0.28f : 0.50f;
        }

        PooledParticle ring = acquire();
        if (ring != null) {
            ring.kind = Kind.RING;
            ring.additive = true;
            ring.x = ex;
            ring.y = ey;
            ring.vx = 0f;
            ring.vy = 0f;
            ring.gravity = 0f;
            ring.drag = 0f;
            ring.maxLife = ring.life = isBoss ? 0.34f : 0.22f;
            ring.sizeStart = 20f;
            ring.sizeEnd = isBoss ? 110f : 68f;
            ring.angleDeg = 0f;
            ring.angularVelDeg = 0f;
            ring.r0 = Math.min(1f, r * 0.6f + 0.4f);
            ring.g0 = Math.min(1f, g * 0.6f + 0.4f);
            ring.b0 = Math.min(1f, b * 0.6f + 0.4f);
            ring.r1 = r; ring.g1 = g; ring.b1 = b;
            ring.alpha = reducedEffects ? 0.22f : 0.42f;
        }

        if (!reducedEffects && isBoss) {
            triggerHitStop(HITSTOP_HEAVY);
            triggerShake(SHAKE_HEAVY_AMP, SHAKE_HEAVY_DUR);
        }
    }

    /**
     * Issue #821（第2段階）：叫び・威嚇系（{@link SkillEffectCatalog.TriggerCategory#SHOUT}）の
     * 音波リング＋指向性ソニック火花＋中心フラッシュを発生させる。
     * ターン進行や入力を妨げない非同期オーバーレイとし、ヒットストップは入れない。
     */
    public void spawnShoutEffect(float sx, float sy, float tx, float ty) {
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(
                SkillEffectCatalog.profileOf(EnemySkill.DP_DRAIN_SHOUT), this);
        spawnShoutEffect(sx, sy, tx, ty, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って叫び・威嚇系の音波エフェクトを発生させる。
     *
     * @param sx 発動者（敵）の中心タイルX座標
     * @param sy 発動者（敵）の中心タイルY座標
     * @param tx 対象（主人公）のタイルX座標
     * @param ty 対象（主人公）のタイルY座標
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnShoutEffect(float sx, float sy, float tx, float ty,
                                 SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float intensityScale = plan != null ? plan.intensityScale : (reduced ? 0.45f : 1.0f);
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        boolean allowShake = plan != null ? plan.allowShakeAndHitStop : !reduced;

        // 1. 同心円状に広がる音波リング（通常3重・演出軽減時は2重）
        int ringCount = reduced ? 2 : 3;
        float alphaScale = reduced ? 0.65f : intensityScale;
        float radiusScale = reduced ? 0.85f : 1.0f;
        for (int i = 0; i < ringCount; i++) {
            PooledParticle ring = acquire();
            if (ring == null) {
                break;
            }
            ring.kind = Kind.RING;
            ring.additive = true;
            ring.x = sx;
            ring.y = sy;
            ring.vx = 0f;
            ring.vy = 0f;
            ring.gravity = 0f;
            ring.drag = 0f;
            ring.maxLife = ring.life = (0.24f + i * 0.10f) * durationScale;
            ring.sizeStart = 24f - i * 4f;
            ring.sizeEnd = (210f + i * 65f) * radiusScale;
            ring.angleDeg = 0f;
            ring.angularVelDeg = 0f;
            ring.r0 = 1.0f;
            ring.g0 = 0.50f;
            ring.b0 = 0.88f;
            ring.r1 = 0.92f;
            ring.g1 = 0.16f;
            ring.b1 = 0.38f;
            ring.alpha = Math.min(0.65f, (0.58f - i * 0.10f) * alphaScale);
        }

        // 2. 発動者の位置に短い中心グロー（誰が叫んだかを即座に示す）
        PooledParticle glow = acquire();
        if (glow != null) {
            glow.kind = Kind.GLOW;
            glow.additive = true;
            glow.x = sx;
            glow.y = sy;
            glow.vx = 0f;
            glow.vy = 0f;
            glow.gravity = 0f;
            glow.drag = 0f;
            glow.maxLife = glow.life = 0.22f * durationScale;
            glow.sizeStart = 18f;
            glow.sizeEnd = reduced ? 44f : 58f;
            glow.angleDeg = 45f;
            glow.angularVelDeg = 60f;
            glow.r0 = 1.0f;
            glow.g0 = 0.72f;
            glow.b0 = 0.95f;
            glow.r1 = 0.90f;
            glow.g1 = 0.18f;
            glow.b1 = 0.45f;
            glow.alpha = reduced ? 0.28f : 0.48f;
        }

        // 3. 対象方向へ扇状に飛ぶ音波火花（発動元→対象の関係を視覚化）
        float dx = tx - sx;
        float dy = ty - sy;
        double baseAngle = (dx == 0f && dy == 0f) ? 0.0 : Math.atan2(dy, dx);
        int sparkCount = Math.max(3, Math.round(8f * intensityScale));
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle sp = acquire();
            if (sp == null) {
                break;
            }
            float frac = sparkCount > 1 ? ((float) i / (sparkCount - 1) - 0.5f) : 0f;
            double jitter = (rng.nextFloat() - 0.5f) * 0.14;
            double ang = baseAngle + frac * Math.toRadians(76.0) + jitter;
            float speed = 3.2f + rng.nextFloat() * 2.6f;
            sp.kind = Kind.SPARK;
            sp.additive = true;
            sp.x = sx + (float) Math.cos(ang) * 0.18f;
            sp.y = sy + (float) Math.sin(ang) * 0.18f;
            sp.vx = (float) Math.cos(ang) * speed;
            sp.vy = (float) Math.sin(ang) * speed;
            sp.gravity = 0f;
            sp.drag = 3.2f;
            sp.maxLife = sp.life = (0.18f + rng.nextFloat() * 0.10f) * durationScale;
            sp.sizeStart = 7f + rng.nextFloat() * 4f;
            sp.sizeEnd = 1.5f;
            sp.angleDeg = 0f;
            sp.angularVelDeg = 0f;
            sp.r0 = 1.0f;
            sp.g0 = 0.62f;
            sp.b0 = 0.90f;
            sp.r1 = 0.95f;
            sp.g1 = 0.22f;
            sp.b1 = 0.35f;
            sp.alpha = reduced ? 0.55f : 0.85f;
        }

        if (allowShake) {
            triggerShake(SHAKE_SHOUT_AMP, SHAKE_SHOUT_DUR);
        }
    }

    /**
     * アクティブな全パーティクルを {@code whitePixel} を用いて既存 {@link SpriteBatch} 内で一括描画する。
     * 通常アルファパス → 加算ブレンドパスの最大2パスにまとめ、終了時に標準ブレンドへ復元する。
     */
    public void render(SpriteBatch batch, Texture whitePixel, float tileSize) {
        if (activeCount <= 0 || batch == null || whitePixel == null) {
            lastDrawPasses = 0;
            return;
        }
        int passes = 0;
        boolean hasAdditive = false;

        // Pass 1: 通常アルファ（SHARD / SMOKE）
        boolean drewAlpha = false;
        for (int i = 0; i < MAX_CAPACITY; i++) {
            PooledParticle p = pool[i];
            if (!p.active) {
                continue;
            }
            if (p.additive) {
                hasAdditive = true;
                continue;
            }
            drawParticle(batch, whitePixel, p, tileSize);
            drewAlpha = true;
        }
        if (drewAlpha) {
            passes++;
        }

        // Pass 2: 加算ブレンド（SPARK / GLOW / RING）
        if (hasAdditive) {
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            for (int i = 0; i < MAX_CAPACITY; i++) {
                PooledParticle p = pool[i];
                if (!p.active || !p.additive) {
                    continue;
                }
                drawParticle(batch, whitePixel, p, tileSize);
            }
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            passes++;
        }

        batch.setColor(1f, 1f, 1f, 1f);
        lastDrawPasses = passes;
    }

    private void drawParticle(SpriteBatch batch, Texture whitePixel, PooledParticle p, float tileSize) {
        float t = p.maxLife > 0f ? Math.max(0f, Math.min(1f, 1f - p.life / p.maxLife)) : 1f;
        // ease-out cubic で動きとサイズ変化に緩急をつける
        float inv = 1f - t;
        float easeOut = 1f - inv * inv * inv;
        float size = p.sizeStart + (p.sizeEnd - p.sizeStart) * easeOut;
        float r = p.r0 + (p.r1 - p.r0) * t;
        float g = p.g0 + (p.g1 - p.g0) * t;
        float b = p.b0 + (p.b1 - p.b0) * t;
        float a = Math.max(0f, inv) * p.alpha;
        if (a <= 0.005f || size <= 0.5f) {
            return;
        }

        float wx = p.x * tileSize;
        float wy = -p.y * tileSize;
        batch.setColor(r, g, b, a);

        if (p.kind == Kind.RING) {
            // 円周上に短い線分を配置し、実線枠に見えない薄い円形リングにする
            float radius = size * 0.5f;
            int segments = 24;
            float segLen = (float) (2.0 * Math.PI * radius / segments) * 0.85f;
            float thick = Math.max(1.0f, 2.0f * inv);
            for (int i = 0; i < segments; i++) {
                double ang = 2.0 * Math.PI * i / segments;
                float cx = wx + (float) Math.cos(ang) * radius;
                float cy = wy + (float) Math.sin(ang) * radius;
                float rot = (float) Math.toDegrees(ang) + 90f;
                batch.draw(whitePixel, cx - segLen * 0.5f, cy - thick * 0.5f,
                        segLen * 0.5f, thick * 0.5f, segLen, thick,
                        1f, 1f, rot, 0, 0, 1, 1, false, false);
            }
            return;
        }
        if (p.kind == Kind.GLOW || p.kind == Kind.SMOKE) {
            // 同心の縮小矩形を重ね、中心ほど濃い柔らかい円形に見せる
            for (int i = 0; i < 4; i++) {
                float f = 1f - i * 0.22f;
                float sz = size * f;
                batch.setColor(r, g, b, a * 0.35f);
                batch.draw(whitePixel, wx - sz * 0.5f, wy - sz * 0.5f,
                        sz * 0.5f, sz * 0.5f, sz, sz,
                        1f, 1f, p.angleDeg + i * 22.5f, 0, 0, 1, 1, false, false);
            }
            return;
        }

        if (p.kind == Kind.SPARK) {
            float len = Math.max(4f, size * 1.6f);
            float thick = Math.max(2f, size * 0.28f);
            float angleDeg = (float) Math.toDegrees(Math.atan2(-p.vy, p.vx));
            batch.draw(whitePixel,
                    wx - len * 0.5f, wy - thick * 0.5f,
                    len * 0.5f, thick * 0.5f,
                    len, thick,
                    1f, 1f, angleDeg,
                    0, 0, 1, 1, false, false);
            return;
        }

        // GLOW / SHARD / SMOKE
        batch.draw(whitePixel,
                wx - size * 0.5f, wy - size * 0.5f,
                size * 0.5f, size * 0.5f,
                size, size,
                1f, 1f, p.angleDeg,
                0, 0, 1, 1, false, false);
    }

    private void triggerHitStop(float duration) {
        float capped = Math.min(MAX_HITSTOP, Math.max(0f, duration));
        if (capped > hitStopTimer) {
            hitStopTimer = capped;
        }
    }

    private void triggerShake(float amplitude, float duration) {
        if (amplitude <= 0f || duration <= 0f) {
            return;
        }
        if (amplitude >= shakeAmplitude || shakeTimer <= 0f) {
            shakeAmplitude = amplitude;
            shakeDuration = duration;
            shakeTimer = duration;
        }
    }

    private PooledParticle acquire() {
        int cap = effectiveCapacity();
        if (activeCount >= cap) {
            droppedByCapCount++;
            return null;
        }
        for (int i = 0; i < cap; i++) {
            PooledParticle p = pool[i];
            if (!p.active) {
                p.active = true;
                activeCount++;
                totalSpawned++;
                if (activeCount > peakActiveCount) {
                    peakActiveCount = activeCount;
                }
                return p;
            }
        }
        droppedByCapCount++;
        return null;
    }
}
