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
    /** 雷撃（落下・柱型）スキル時の軽量シェイク振幅（px）と持続時間（秒、Issue #821）。 */
    static final float SHAKE_LIGHTNING_AMP = 4.0f;
    static final float SHAKE_LIGHTNING_DUR = 0.13f;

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
        RING,
        /** 対象の頭上に浮かぶ状態異常アイコン（通常アルファ・色＋形状で区別、Issue #821）。 */
        STATUS_ICON,
        /** 始点(x, y)から終点(endX, endY)を結ぶ直線ビーム／落雷柱（加算ブレンド、Issue #821）。 */
        BEAM,
        /** 盗み・割引シール等の瞬間結果アイコン（通常アルファ・色＋形状で区別、Issue #821）。 */
        MARK_ICON
    }

    /** プール内で再利用するパーティクル要素（プレイ中 new しない）。 */
    static final class PooledParticle {
        boolean active;
        Kind kind = Kind.SPARK;
        boolean additive;
        /** タイル座標（整数がタイル中心、+y が画面下方向）。 */
        float x, y;
        /** {@link Kind#BEAM} の終点タイル座標。 */
        float endX, endY;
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
        /** {@link Kind#STATUS_ICON} 描画時に使用する状態異常種別。 */
        StatusEffect.Kind statusKind;
        /** {@link Kind#MARK_ICON} 描画時に使用する結果演出種別（盗み・割引シール等、Issue #821）。 */
        SkillEffectCatalog.ResultEffect resultKind;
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
     * Issue #821（第3段階）：状態異常付与の結果演出（色＋頭上形状アイコン＋カラーフラッシュ）を発生させる。
     * ターン進行や入力を妨げない非同期オーバーレイとし、ヒットストップ・画面シェイクは入れない。
     */
    public void spawnStatusResultEffect(float tx, float ty, StatusEffect.Kind kind) {
        if (kind == null) {
            return;
        }
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolveStatus(kind, this);
        spawnStatusResultEffect(tx, ty, kind, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って状態異常付与の結果演出を発生させる。
     *
     * @param tx 対象のタイルX座標
     * @param ty 対象のタイルY座標
     * @param kind 付与された状態異常種別
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnStatusResultEffect(float tx, float ty, StatusEffect.Kind kind,
                                        SkillEffectCatalog.EffectPlan plan) {
        if (kind == null) {
            return;
        }
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float intensityScale = plan != null ? plan.intensityScale : (reduced ? 0.45f : 1.0f);
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        boolean showIcon = plan != null ? plan.showResultIcon : true;

        float[] col = NotificationBanner.statusBorderColor(kind);
        float r = col[0];
        float g = col[1];
        float b = col[2];

        // 1. 頭上ステータスアイコン（色だけでなく形状でも区別し、演出軽減モードでも維持する）
        if (showIcon) {
            PooledParticle icon = acquire();
            if (icon != null) {
                icon.kind = Kind.STATUS_ICON;
                icon.statusKind = kind;
                icon.additive = false;
                icon.x = tx;
                icon.y = ty - 0.52f;
                icon.vx = 0f;
                icon.vy = -0.45f;
                icon.gravity = 0f;
                icon.drag = 3.2f;
                icon.maxLife = icon.life = 0.62f * durationScale;
                icon.sizeStart = 24f;
                icon.sizeEnd = 30f;
                icon.angleDeg = 0f;
                icon.angularVelDeg = (kind == StatusEffect.Kind.CONFUSION) ? 140f : 0f;
                icon.r0 = Math.min(1f, r * 0.85f + 0.15f);
                icon.g0 = Math.min(1f, g * 0.85f + 0.15f);
                icon.b0 = Math.min(1f, b * 0.85f + 0.15f);
                icon.r1 = r;
                icon.g1 = g;
                icon.b1 = b;
                icon.alpha = 0.96f;
            }
        }

        // 2. 対象のカラーフラッシュ（誰に付いたかを即座に示すコア発光）
        PooledParticle glow = acquire();
        if (glow != null) {
            glow.kind = Kind.GLOW;
            glow.statusKind = null;
            glow.additive = true;
            glow.x = tx;
            glow.y = ty;
            glow.vx = 0f;
            glow.vy = 0f;
            glow.gravity = 0f;
            glow.drag = 0f;
            glow.maxLife = glow.life = 0.26f * durationScale;
            glow.sizeStart = 20f;
            glow.sizeEnd = reduced ? 44f : 58f;
            glow.angleDeg = 45f;
            glow.angularVelDeg = 75f;
            glow.r0 = Math.min(1f, r * 0.7f + 0.3f);
            glow.g0 = Math.min(1f, g * 0.7f + 0.3f);
            glow.b0 = Math.min(1f, b * 0.7f + 0.3f);
            glow.r1 = r;
            glow.g1 = g;
            glow.b1 = b;
            glow.alpha = reduced ? 0.28f : 0.48f;
        }

        // 3. 対象周囲のカラー衝撃リング（通常モードのみ）
        if (!reduced) {
            PooledParticle ring = acquire();
            if (ring != null) {
                ring.kind = Kind.RING;
                ring.statusKind = null;
                ring.additive = true;
                ring.x = tx;
                ring.y = ty;
                ring.vx = 0f;
                ring.vy = 0f;
                ring.gravity = 0f;
                ring.drag = 0f;
                ring.maxLife = ring.life = 0.30f * durationScale;
                ring.sizeStart = 18f;
                ring.sizeEnd = 84f;
                ring.angleDeg = 0f;
                ring.angularVelDeg = 0f;
                ring.r0 = Math.min(1f, r * 0.8f + 0.2f);
                ring.g0 = Math.min(1f, g * 0.8f + 0.2f);
                ring.b0 = Math.min(1f, b * 0.8f + 0.2f);
                ring.r1 = r;
                ring.g1 = g;
                ring.b1 = b;
                ring.alpha = 0.45f;
            }
        }

        // 4. 状態種別ごとのアクセント小粒子（通常4個・演出軽減時は2個）
        int accentCount = Math.max(2, Math.round(4f * intensityScale));
        for (int i = 0; i < accentCount; i++) {
            PooledParticle p = acquire();
            if (p == null) {
                break;
            }
            p.statusKind = null;
            double ang = (2.0 * Math.PI * i / accentCount) + (rng.nextFloat() - 0.5f) * 0.45;
            p.x = tx + (float) Math.cos(ang) * 0.20f;
            p.y = ty + (float) Math.sin(ang) * 0.18f;
            p.r0 = Math.min(1f, r * 0.8f + 0.2f);
            p.g0 = Math.min(1f, g * 0.8f + 0.2f);
            p.b0 = Math.min(1f, b * 0.8f + 0.2f);
            p.r1 = r * 0.7f;
            p.g1 = g * 0.7f;
            p.b1 = b * 0.7f;

            switch (kind) {
                case POISON:
                    p.kind = Kind.SMOKE;
                    p.additive = false;
                    p.vx = (rng.nextFloat() - 0.5f) * 0.45f;
                    p.vy = -(0.65f + rng.nextFloat() * 0.55f);
                    p.gravity = 0f;
                    p.drag = 1.8f;
                    p.maxLife = p.life = (0.36f + rng.nextFloat() * 0.10f) * durationScale;
                    p.sizeStart = 7f;
                    p.sizeEnd = 14f;
                    p.angleDeg = rng.nextFloat() * 90f;
                    p.angularVelDeg = (rng.nextFloat() - 0.5f) * 80f;
                    p.alpha = reduced ? 0.42f : 0.65f;
                    break;
                case PARALYSIS:
                    p.kind = Kind.SPARK;
                    p.additive = true;
                    float pSpeed = 1.8f + rng.nextFloat() * 1.4f;
                    p.vx = (float) Math.cos(ang) * pSpeed;
                    p.vy = (float) Math.sin(ang) * pSpeed;
                    p.gravity = 0f;
                    p.drag = 4.5f;
                    p.maxLife = p.life = (0.20f + rng.nextFloat() * 0.08f) * durationScale;
                    p.sizeStart = 9f;
                    p.sizeEnd = 2f;
                    p.angleDeg = 0f;
                    p.angularVelDeg = 0f;
                    p.alpha = reduced ? 0.55f : 0.88f;
                    break;
                case CONFUSION:
                    p.kind = Kind.SHARD;
                    p.additive = false;
                    float cSpeed = 0.9f + rng.nextFloat() * 0.8f;
                    p.vx = (float) Math.cos(ang) * cSpeed;
                    p.vy = (float) Math.sin(ang) * cSpeed - 0.35f;
                    p.gravity = 0.4f;
                    p.drag = 2.6f;
                    p.maxLife = p.life = (0.34f + rng.nextFloat() * 0.10f) * durationScale;
                    p.sizeStart = 7f;
                    p.sizeEnd = 2.5f;
                    p.angleDeg = rng.nextFloat() * 360f;
                    p.angularVelDeg = (rng.nextFloat() - 0.5f) * 420f;
                    p.alpha = reduced ? 0.65f : 0.90f;
                    break;
                case SLOW:
                    p.kind = Kind.SHARD;
                    p.additive = false;
                    p.vx = (rng.nextFloat() - 0.5f) * 0.4f;
                    p.vy = 0.55f + rng.nextFloat() * 0.45f;
                    p.gravity = 1.4f;
                    p.drag = 1.8f;
                    p.maxLife = p.life = (0.34f + rng.nextFloat() * 0.08f) * durationScale;
                    p.sizeStart = 7f;
                    p.sizeEnd = 3f;
                    p.angleDeg = 45f;
                    p.angularVelDeg = 0f;
                    p.alpha = reduced ? 0.60f : 0.85f;
                    break;
                case HASTE:
                    p.kind = Kind.SPARK;
                    p.additive = true;
                    p.vx = (rng.nextFloat() - 0.5f) * 0.6f;
                    p.vy = -(1.9f + rng.nextFloat() * 1.1f);
                    p.gravity = 0f;
                    p.drag = 3.0f;
                    p.maxLife = p.life = (0.24f + rng.nextFloat() * 0.08f) * durationScale;
                    p.sizeStart = 9f;
                    p.sizeEnd = 2f;
                    p.angleDeg = 0f;
                    p.angularVelDeg = 0f;
                    p.alpha = reduced ? 0.58f : 0.90f;
                    break;
                case SLEEP:
                default:
                    p.kind = Kind.SMOKE;
                    p.additive = false;
                    p.vx = (rng.nextFloat() - 0.5f) * 0.35f;
                    p.vy = -(0.35f + rng.nextFloat() * 0.40f);
                    p.gravity = 0f;
                    p.drag = 1.5f;
                    p.maxLife = p.life = (0.40f + rng.nextFloat() * 0.10f) * durationScale;
                    p.sizeStart = 6f;
                    p.sizeEnd = 12f;
                    p.angleDeg = rng.nextFloat() * 90f;
                    p.angularVelDeg = (rng.nextFloat() - 0.5f) * 45f;
                    p.alpha = reduced ? 0.40f : 0.62f;
                    break;
            }
        }
    }

    /**
     * Issue #821（第4段階）：視線・光線系の直線型（{@link SkillEffectCatalog.TriggerVariant#LINEAR} /
     * {@link EnemySkill#PETRIFY_GAZE}）を発動者から対象への直線ビーム＋瞳の閃光＋着弾リング＋石化破片で表現する。
     * ターン進行や入力を妨げない非同期オーバーレイとし、ヒットストップ・画面シェイクは入れない。
     */
    public void spawnGazeBeamEffect(float sx, float sy, float tx, float ty) {
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(
                SkillEffectCatalog.profileOf(EnemySkill.PETRIFY_GAZE), this);
        spawnGazeBeamEffect(sx, sy, tx, ty, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って直線型の視線・光線エフェクトを発生させる。
     */
    public void spawnGazeBeamEffect(float sx, float sy, float tx, float ty,
                                    SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);

        // 1. 発動者→対象の直線ビーム（黄緑コア→石グレーへ収束）
        PooledParticle beam = acquire();
        if (beam != null) {
            beam.kind = Kind.BEAM;
            beam.additive = true;
            beam.x = sx;
            beam.y = sy;
            beam.endX = tx;
            beam.endY = ty;
            beam.vx = 0f;
            beam.vy = 0f;
            beam.gravity = 0f;
            beam.drag = 0f;
            beam.maxLife = beam.life = 0.28f * durationScale;
            beam.sizeStart = reduced ? 7f : 10f;
            beam.sizeEnd = 1.5f;
            beam.angleDeg = 0f;
            beam.angularVelDeg = 0f;
            beam.r0 = 0.72f;
            beam.g0 = 1.00f;
            beam.b0 = 0.56f;
            beam.r1 = 0.58f;
            beam.g1 = 0.64f;
            beam.b1 = 0.56f;
            beam.alpha = reduced ? 0.62f : 0.88f;
        }

        // 2. 発動者の瞳の閃光グロー
        PooledParticle eyeGlow = acquire();
        if (eyeGlow != null) {
            eyeGlow.kind = Kind.GLOW;
            eyeGlow.additive = true;
            eyeGlow.x = sx;
            eyeGlow.y = sy;
            eyeGlow.vx = 0f;
            eyeGlow.vy = 0f;
            eyeGlow.gravity = 0f;
            eyeGlow.drag = 0f;
            eyeGlow.maxLife = eyeGlow.life = 0.22f * durationScale;
            eyeGlow.sizeStart = 20f;
            eyeGlow.sizeEnd = reduced ? 40f : 54f;
            eyeGlow.angleDeg = 0f;
            eyeGlow.angularVelDeg = 90f;
            eyeGlow.r0 = 0.82f;
            eyeGlow.g0 = 1.00f;
            eyeGlow.b0 = 0.68f;
            eyeGlow.r1 = 0.45f;
            eyeGlow.g1 = 0.78f;
            eyeGlow.b1 = 0.38f;
            eyeGlow.alpha = reduced ? 0.32f : 0.52f;
        }

        // 3. 対象着弾の収束リング
        PooledParticle ring = acquire();
        if (ring != null) {
            ring.kind = Kind.RING;
            ring.additive = true;
            ring.x = tx;
            ring.y = ty;
            ring.vx = 0f;
            ring.vy = 0f;
            ring.gravity = 0f;
            ring.drag = 0f;
            ring.maxLife = ring.life = 0.26f * durationScale;
            ring.sizeStart = reduced ? 68f : 86f;
            ring.sizeEnd = 16f;
            ring.angleDeg = 0f;
            ring.angularVelDeg = 0f;
            ring.r0 = 0.78f;
            ring.g0 = 1.00f;
            ring.b0 = 0.64f;
            ring.r1 = 0.62f;
            ring.g1 = 0.66f;
            ring.b1 = 0.62f;
            ring.alpha = reduced ? 0.36f : 0.55f;
        }

        // 4. 視線ラインに沿ったきらめき火花（通常6 / 軽減3）
        float dx = tx - sx;
        float dy = ty - sy;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float perpX = len > 0.001f ? -dy / len : 0f;
        float perpY = len > 0.001f ? dx / len : 1f;
        int sparkCount = reduced ? 3 : 6;
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle sp = acquire();
            if (sp == null) {
                break;
            }
            float u = (i + 0.5f) / sparkCount;
            float side = (i % 2 == 0) ? 1f : -1f;
            float drift = (0.7f + rng.nextFloat() * 0.9f) * side;
            sp.kind = Kind.SPARK;
            sp.additive = true;
            sp.x = sx + dx * u;
            sp.y = sy + dy * u;
            sp.vx = perpX * drift + (len > 0.001f ? (dx / len) * 0.8f : 0f);
            sp.vy = perpY * drift + (len > 0.001f ? (dy / len) * 0.8f : 0f);
            sp.gravity = 0f;
            sp.drag = 3.5f;
            sp.maxLife = sp.life = (0.18f + rng.nextFloat() * 0.08f) * durationScale;
            sp.sizeStart = 6f + rng.nextFloat() * 3f;
            sp.sizeEnd = 1.5f;
            sp.angleDeg = 0f;
            sp.angularVelDeg = 0f;
            sp.r0 = 0.78f;
            sp.g0 = 1.00f;
            sp.b0 = 0.65f;
            sp.r1 = 0.55f;
            sp.g1 = 0.68f;
            sp.b1 = 0.52f;
            sp.alpha = reduced ? 0.52f : 0.80f;
        }

        // 5. 対象位置の石化破片（通常4 / 軽減2、通常アルファ）
        int shardCount = reduced ? 2 : 4;
        for (int i = 0; i < shardCount; i++) {
            PooledParticle sh = acquire();
            if (sh == null) {
                break;
            }
            double ang = (2.0 * Math.PI * i / shardCount) + (rng.nextFloat() - 0.5f) * 0.4;
            float speed = 1.2f + rng.nextFloat() * 1.1f;
            sh.kind = Kind.SHARD;
            sh.additive = false;
            sh.x = tx + (float) Math.cos(ang) * 0.14f;
            sh.y = ty + (float) Math.sin(ang) * 0.14f;
            sh.vx = (float) Math.cos(ang) * speed;
            sh.vy = (float) Math.sin(ang) * speed - 0.6f;
            sh.gravity = 3.5f;
            sh.drag = 2.0f;
            sh.maxLife = sh.life = (0.24f + rng.nextFloat() * 0.08f) * durationScale;
            sh.sizeStart = 6.5f;
            sh.sizeEnd = 2.5f;
            sh.angleDeg = rng.nextFloat() * 360f;
            sh.angularVelDeg = (rng.nextBoolean() ? 1f : -1f) * (140f + rng.nextFloat() * 120f);
            sh.r0 = 0.74f;
            sh.g0 = 0.78f;
            sh.b0 = 0.72f;
            sh.r1 = 0.45f;
            sh.g1 = 0.48f;
            sh.b1 = 0.46f;
            sh.alpha = reduced ? 0.60f : 0.85f;
        }
    }

    /**
     * Issue #821（第4段階）：視線・光線系の落下・柱型（{@link SkillEffectCatalog.TriggerVariant#PILLAR_DROP} /
     * {@link EnemySkill#LIGHTNING_BOLT}）を上空からの落雷柱＋ジグザグ稲妻＋発動者放電グロー＋
     * 着弾リング＆帯電火花で表現する。ターン進行や入力を妨げず、ヒットストップは入れない。
     */
    public void spawnLightningPillarEffect(float sx, float sy, float tx, float ty) {
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(
                SkillEffectCatalog.profileOf(EnemySkill.LIGHTNING_BOLT), this);
        spawnLightningPillarEffect(sx, sy, tx, ty, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って落下・柱型の雷撃エフェクトを発生させる。
     */
    public void spawnLightningPillarEffect(float sx, float sy, float tx, float ty,
                                           SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        boolean allowShake = plan != null ? plan.allowShakeAndHitStop : !reduced;

        float skyY = ty - 3.6f;

        // 1. 上空から対象へ落ちる落雷メイン柱
        PooledParticle pillar = acquire();
        if (pillar != null) {
            pillar.kind = Kind.BEAM;
            pillar.additive = true;
            pillar.x = tx;
            pillar.y = skyY;
            pillar.endX = tx;
            pillar.endY = ty;
            pillar.vx = 0f;
            pillar.vy = 0f;
            pillar.gravity = 0f;
            pillar.drag = 0f;
            pillar.maxLife = pillar.life = 0.26f * durationScale;
            pillar.sizeStart = reduced ? 12f : 18f;
            pillar.sizeEnd = 2.0f;
            pillar.angleDeg = 0f;
            pillar.angularVelDeg = 0f;
            pillar.r0 = 1.00f;
            pillar.g0 = 0.98f;
            pillar.b0 = 0.72f;
            pillar.r1 = 0.50f;
            pillar.g1 = 0.85f;
            pillar.b1 = 1.00f;
            pillar.alpha = reduced ? 0.58f : 0.88f;
        }

        // 2. 上空→対象を折れ線で結ぶジグザグ稲妻セグメント（通常3 / 軽減2）
        int segCount = reduced ? 2 : 3;
        float prevX = tx;
        float prevY = skyY;
        for (int i = 0; i < segCount; i++) {
            PooledParticle seg = acquire();
            if (seg == null) {
                break;
            }
            float nextU = (float) (i + 1) / segCount;
            float nextY = skyY + (ty - skyY) * nextU;
            float nextX = (i == segCount - 1)
                    ? tx
                    : tx + ((i % 2 == 0) ? 1f : -1f) * (0.28f + rng.nextFloat() * 0.18f);
            seg.kind = Kind.BEAM;
            seg.additive = true;
            seg.x = prevX;
            seg.y = prevY;
            seg.endX = nextX;
            seg.endY = nextY;
            seg.vx = 0f;
            seg.vy = 0f;
            seg.gravity = 0f;
            seg.drag = 0f;
            seg.maxLife = seg.life = 0.22f * durationScale;
            seg.sizeStart = reduced ? 4.5f : 6.0f;
            seg.sizeEnd = 1.2f;
            seg.angleDeg = 0f;
            seg.angularVelDeg = 0f;
            seg.r0 = 1.00f;
            seg.g0 = 1.00f;
            seg.b0 = 0.92f;
            seg.r1 = 0.88f;
            seg.g1 = 0.95f;
            seg.b1 = 1.00f;
            seg.alpha = reduced ? 0.72f : 0.95f;
            prevX = nextX;
            prevY = nextY;
        }

        // 3. 発動者（麒麟など）の放電グロー（誰が撃ったかを明示）
        PooledParticle casterGlow = acquire();
        if (casterGlow != null) {
            casterGlow.kind = Kind.GLOW;
            casterGlow.additive = true;
            casterGlow.x = sx;
            casterGlow.y = sy;
            casterGlow.vx = 0f;
            casterGlow.vy = 0f;
            casterGlow.gravity = 0f;
            casterGlow.drag = 0f;
            casterGlow.maxLife = casterGlow.life = 0.20f * durationScale;
            casterGlow.sizeStart = 18f;
            casterGlow.sizeEnd = reduced ? 38f : 50f;
            casterGlow.angleDeg = 22.5f;
            casterGlow.angularVelDeg = 80f;
            casterGlow.r0 = 1.00f;
            casterGlow.g0 = 0.96f;
            casterGlow.b0 = 0.55f;
            casterGlow.r1 = 0.55f;
            casterGlow.g1 = 0.85f;
            casterGlow.b1 = 1.00f;
            casterGlow.alpha = reduced ? 0.28f : 0.45f;
        }

        // 4. 着弾点の強烈な閃光グロー
        PooledParticle impactGlow = acquire();
        if (impactGlow != null) {
            impactGlow.kind = Kind.GLOW;
            impactGlow.additive = true;
            impactGlow.x = tx;
            impactGlow.y = ty;
            impactGlow.vx = 0f;
            impactGlow.vy = 0f;
            impactGlow.gravity = 0f;
            impactGlow.drag = 0f;
            impactGlow.maxLife = impactGlow.life = 0.24f * durationScale;
            impactGlow.sizeStart = 28f;
            impactGlow.sizeEnd = reduced ? 62f : 86f;
            impactGlow.angleDeg = 0f;
            impactGlow.angularVelDeg = 120f;
            impactGlow.r0 = 1.00f;
            impactGlow.g0 = 0.98f;
            impactGlow.b0 = 0.78f;
            impactGlow.r1 = 0.55f;
            impactGlow.g1 = 0.88f;
            impactGlow.b1 = 1.00f;
            impactGlow.alpha = reduced ? 0.36f : 0.62f;
        }

        // 5. 着弾点の衝撃リング（通常2 / 軽減1）
        int ringCount = reduced ? 1 : 2;
        for (int i = 0; i < ringCount; i++) {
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
            ring.maxLife = ring.life = (0.22f + i * 0.08f) * durationScale;
            ring.sizeStart = 22f;
            ring.sizeEnd = (128f + i * 48f) * (reduced ? 0.82f : 1.0f);
            ring.angleDeg = 0f;
            ring.angularVelDeg = 0f;
            ring.r0 = 1.00f;
            ring.g0 = 0.95f;
            ring.b0 = 0.55f;
            ring.r1 = 0.45f;
            ring.g1 = 0.85f;
            ring.b1 = 1.00f;
            ring.alpha = reduced ? 0.34f : (0.56f - i * 0.14f);
        }

        // 6. 着弾点から放射状に散る帯電火花（通常8 / 軽減4）
        int sparkCount = reduced ? 4 : 8;
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle sp = acquire();
            if (sp == null) {
                break;
            }
            double ang = (2.0 * Math.PI * i / sparkCount) + (rng.nextFloat() - 0.5f) * 0.25;
            float speed = 3.0f + rng.nextFloat() * 2.8f;
            sp.kind = Kind.SPARK;
            sp.additive = true;
            sp.x = tx + (float) Math.cos(ang) * 0.12f;
            sp.y = ty + (float) Math.sin(ang) * 0.12f;
            sp.vx = (float) Math.cos(ang) * speed;
            sp.vy = (float) Math.sin(ang) * speed;
            sp.gravity = 0f;
            sp.drag = 3.8f;
            sp.maxLife = sp.life = (0.18f + rng.nextFloat() * 0.09f) * durationScale;
            sp.sizeStart = 7f + rng.nextFloat() * 4f;
            sp.sizeEnd = 1.5f;
            sp.angleDeg = 0f;
            sp.angularVelDeg = 0f;
            sp.r0 = 1.00f;
            sp.g0 = 0.96f;
            sp.b0 = 0.62f;
            sp.r1 = 0.42f;
            sp.g1 = 0.88f;
            sp.b1 = 1.00f;
            sp.alpha = reduced ? 0.58f : 0.90f;
        }

        if (allowShake) {
            triggerShake(SHAKE_LIGHTNING_AMP, SHAKE_LIGHTNING_DUR);
        }
    }

    /**
     * 吸収・回復系スキル（Issue #821 第5段階：{@link EnemySkill#LIFE_DRAIN}）の
     * 視覚効果（対象から発動者へ流れる吸収粒＋発動者のHP回復演出）を発生させる。
     * 既存のパーティクルプールのみを再利用し、ヒットストップや画面シェイクは入れない。
     */
    public void spawnDrainEffect(float sx, float sy, float tx, float ty) {
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(
                SkillEffectCatalog.profileOf(EnemySkill.LIFE_DRAIN), this);
        spawnDrainEffect(sx, sy, tx, ty, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って吸収・回復系スキルの視覚効果を発生させる。
     *
     * @param sx 発動者（吸収して回復する側）の中心タイルX座標
     * @param sy 発動者（吸収して回復する側）の中心タイルY座標
     * @param tx 対象（吸収される側）のタイルX座標
     * @param ty 対象（吸収される側）のタイルY座標
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnDrainEffect(float sx, float sy, float tx, float ty,
                                 SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float intensityScale = plan != null ? plan.intensityScale : (reduced ? 0.45f : 1.0f);
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        boolean showResult = plan == null || plan.showResultIcon;

        // 1. 対象側の吸引フラッシュ（どこから生命力を吸われたかを即座に示す深紅グロー）
        PooledParticle targetGlow = acquire();
        if (targetGlow != null) {
            targetGlow.kind = Kind.GLOW;
            targetGlow.statusKind = null;
            targetGlow.additive = true;
            targetGlow.x = tx;
            targetGlow.y = ty;
            targetGlow.vx = 0f;
            targetGlow.vy = 0f;
            targetGlow.gravity = 0f;
            targetGlow.drag = 0f;
            targetGlow.maxLife = targetGlow.life = 0.22f * durationScale;
            targetGlow.sizeStart = 20f;
            targetGlow.sizeEnd = reduced ? 40f : 54f;
            targetGlow.angleDeg = 45f;
            targetGlow.angularVelDeg = -65f;
            targetGlow.r0 = 1.0f;
            targetGlow.g0 = 0.28f;
            targetGlow.b0 = 0.40f;
            targetGlow.r1 = 0.68f;
            targetGlow.g1 = 0.06f;
            targetGlow.b1 = 0.18f;
            targetGlow.alpha = reduced ? 0.30f : 0.48f;
        }

        // 2. 対象から発動者へ吸い込まれる光の粒（通常8個・演出軽減時は4個）
        int streamCount = Math.max(4, Math.round(8f * intensityScale));
        for (int i = 0; i < streamCount; i++) {
            PooledParticle p = acquire();
            if (p == null) {
                break;
            }
            p.kind = Kind.SPARK;
            p.statusKind = null;
            p.additive = true;
            double spreadAng = (2.0 * Math.PI * i / streamCount) + (rng.nextFloat() - 0.5f) * 0.40;
            float offsetR = 0.14f + rng.nextFloat() * 0.18f;
            float startX = tx + (float) Math.cos(spreadAng) * offsetR;
            float startY = ty + (float) Math.sin(spreadAng) * offsetR;
            float travelLife = (0.24f + rng.nextFloat() * 0.12f) * durationScale;
            float safeLife = Math.max(0.08f, travelLife);
            p.x = startX;
            p.y = startY;
            p.vx = (sx - startX) / safeLife;
            p.vy = (sy - startY) / safeLife;
            p.gravity = 0f;
            p.drag = 0f;
            p.maxLife = p.life = travelLife;
            p.sizeStart = reduced ? 8f : 11f;
            p.sizeEnd = 3f;
            p.angleDeg = 0f;
            p.angularVelDeg = 0f;
            p.r0 = 1.0f;
            p.g0 = 0.24f;
            p.b0 = 0.38f;
            p.r1 = 1.0f;
            p.g1 = 0.78f;
            p.b1 = 0.86f;
            p.alpha = reduced ? 0.62f : 0.90f;
        }

        // 3. 結果演出（HP_RECOVERED）：発動者側の回復グロー・リング・上昇光粒
        if (showResult) {
            PooledParticle healGlow = acquire();
            if (healGlow != null) {
                healGlow.kind = Kind.GLOW;
                healGlow.statusKind = null;
                healGlow.additive = true;
                healGlow.x = sx;
                healGlow.y = sy;
                healGlow.vx = 0f;
                healGlow.vy = 0f;
                healGlow.gravity = 0f;
                healGlow.drag = 0f;
                healGlow.maxLife = healGlow.life = 0.30f * durationScale;
                healGlow.sizeStart = 18f;
                healGlow.sizeEnd = reduced ? 44f : 60f;
                healGlow.angleDeg = 45f;
                healGlow.angularVelDeg = 55f;
                healGlow.r0 = 0.45f;
                healGlow.g0 = 1.0f;
                healGlow.b0 = 0.65f;
                healGlow.r1 = 0.16f;
                healGlow.g1 = 0.78f;
                healGlow.b1 = 0.42f;
                healGlow.alpha = reduced ? 0.32f : 0.52f;
            }

            if (!reduced) {
                PooledParticle healRing = acquire();
                if (healRing != null) {
                    healRing.kind = Kind.RING;
                    healRing.statusKind = null;
                    healRing.additive = true;
                    healRing.x = sx;
                    healRing.y = sy;
                    healRing.vx = 0f;
                    healRing.vy = 0f;
                    healRing.gravity = 0f;
                    healRing.drag = 0f;
                    healRing.maxLife = healRing.life = 0.34f * durationScale;
                    healRing.sizeStart = 18f;
                    healRing.sizeEnd = 96f;
                    healRing.angleDeg = 0f;
                    healRing.angularVelDeg = 0f;
                    healRing.r0 = 0.42f;
                    healRing.g0 = 1.0f;
                    healRing.b0 = 0.62f;
                    healRing.r1 = 0.15f;
                    healRing.g1 = 0.76f;
                    healRing.b1 = 0.40f;
                    healRing.alpha = 0.48f;
                }
            }

            int healMotes = reduced ? 2 : 3;
            for (int i = 0; i < healMotes; i++) {
                PooledParticle mote = acquire();
                if (mote == null) {
                    break;
                }
                mote.kind = Kind.GLOW;
                mote.statusKind = null;
                mote.additive = true;
                float xSpread = (i - (healMotes - 1) * 0.5f) * 0.24f;
                mote.x = sx + xSpread;
                mote.y = sy + 0.10f + (rng.nextFloat() - 0.5f) * 0.12f;
                mote.vx = (rng.nextFloat() - 0.5f) * 0.25f;
                mote.vy = -(0.85f + rng.nextFloat() * 0.45f);
                mote.gravity = -0.8f;
                mote.drag = 1.2f;
                mote.maxLife = mote.life = (0.34f + i * 0.05f) * durationScale;
                mote.sizeStart = reduced ? 7f : 9f;
                mote.sizeEnd = 2f;
                mote.angleDeg = 45f;
                mote.angularVelDeg = 90f;
                mote.r0 = 0.68f;
                mote.g0 = 1.0f;
                mote.b0 = 0.78f;
                mote.r1 = 0.22f;
                mote.g1 = 0.88f;
                mote.b1 = 0.48f;
                mote.alpha = reduced ? 0.58f : 0.86f;
            }
        }
    }

    /**
     * Issue #821（第6段階）：床変化系スキル（{@link EnemySkill#SLIPPERY_TRAIL}／{@link EnemySkill#SLIPPERY_SPREAD}）の
     * 視覚効果（床面の水光沢グロー＋繊細な波紋＋浮かび上がるきらめき粒）を発生させる。
     * 既存のパーティクルプールのみを再利用し、ヒットストップや画面シェイクは入れない。
     */
    public void spawnFloorChangeEffect(float tx, float ty) {
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(
                SkillEffectCatalog.profileOf(EnemySkill.SLIPPERY_TRAIL), this);
        spawnFloorChangeEffect(tx, ty, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って床変化系スキルの視覚効果を発生させる。
     *
     * @param tx 変化した床タイルのX座標
     * @param ty 変化した床タイルのY座標
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnFloorChangeEffect(float tx, float ty,
                                       SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);

        // 1. 床面の水光沢グロー（通常床から滑る床へ変わった瞬間の反射光）
        PooledParticle glow = acquire();
        if (glow != null) {
            glow.kind = Kind.GLOW;
            glow.statusKind = null;
            glow.additive = true;
            glow.x = tx;
            glow.y = ty;
            glow.vx = 0f;
            glow.vy = 0f;
            glow.gravity = 0f;
            glow.drag = 0f;
            glow.maxLife = glow.life = 0.24f * durationScale;
            glow.sizeStart = 18f;
            glow.sizeEnd = reduced ? 36f : 48f;
            glow.angleDeg = 45f;
            glow.angularVelDeg = 50f;
            glow.r0 = 0.72f;
            glow.g0 = 0.96f;
            glow.b0 = 1.00f;
            glow.r1 = 0.28f;
            glow.g1 = 0.76f;
            glow.b1 = 0.98f;
            glow.alpha = reduced ? 0.24f : 0.40f;
        }

        // 2. 繊細な波紋リング（通常モードのみ。複数タイル同時拡散でも視界を塞がないサイズに抑える）
        if (!reduced) {
            PooledParticle ring = acquire();
            if (ring != null) {
                ring.kind = Kind.RING;
                ring.statusKind = null;
                ring.additive = true;
                ring.x = tx;
                ring.y = ty;
                ring.vx = 0f;
                ring.vy = 0f;
                ring.gravity = 0f;
                ring.drag = 0f;
                ring.maxLife = ring.life = 0.28f * durationScale;
                ring.sizeStart = 16f;
                ring.sizeEnd = 74f;
                ring.angleDeg = 0f;
                ring.angularVelDeg = 0f;
                ring.r0 = 0.68f;
                ring.g0 = 0.95f;
                ring.b0 = 1.00f;
                ring.r1 = 0.24f;
                ring.g1 = 0.74f;
                ring.b1 = 0.96f;
                ring.alpha = 0.38f;
            }
        }

        // 3. 床からふわりと浮かぶきらめき粒（通常3個・演出軽減時は1個）
        int shimmerCount = reduced ? 1 : 3;
        for (int i = 0; i < shimmerCount; i++) {
            PooledParticle mote = acquire();
            if (mote == null) {
                break;
            }
            mote.kind = Kind.GLOW;
            mote.statusKind = null;
            mote.additive = true;
            double ang = (2.0 * Math.PI * i / shimmerCount) + (rng.nextFloat() - 0.5f) * 0.6;
            float offsetR = shimmerCount == 1 ? 0.08f : (0.14f + rng.nextFloat() * 0.16f);
            mote.x = tx + (float) Math.cos(ang) * offsetR;
            mote.y = ty + (float) Math.sin(ang) * offsetR * 0.75f;
            mote.vx = (rng.nextFloat() - 0.5f) * 0.22f;
            mote.vy = -(0.45f + rng.nextFloat() * 0.30f);
            mote.gravity = -0.35f;
            mote.drag = 1.8f;
            mote.maxLife = mote.life = (0.26f + i * 0.04f) * durationScale;
            mote.sizeStart = reduced ? 6f : 8f;
            mote.sizeEnd = 1.5f;
            mote.angleDeg = 45f;
            mote.angularVelDeg = 120f;
            mote.r0 = 0.90f;
            mote.g0 = 0.99f;
            mote.b0 = 1.00f;
            mote.r1 = 0.40f;
            mote.g1 = 0.86f;
            mote.b1 = 1.00f;
            mote.alpha = reduced ? 0.55f : 0.85f;
        }
    }

    /**
     * Issue #821（第7段階）：盗み・付与系の盗難瞬間演出（{@link EnemySkill#STEAL_AND_FLEE}／
     * {@link EnemySkill#STEAL_AND_FLEE_ENHANCED}）を発生させる。
     * 既存の「盗む→高速逃走」の動きを活かし、盗まれた瞬間の小アイコン（バッグ形状）＋金色の軌跡粒で
     * 何が起きたかを即座に視認させる。ヒットストップや画面シェイクは入れない。
     */
    public void spawnStealEffect(float px, float py, float thiefX, float thiefY) {
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(
                SkillEffectCatalog.profileOf(EnemySkill.STEAL_AND_FLEE), this);
        spawnStealEffect(px, py, thiefX, thiefY, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って盗難瞬間演出を発生させる。
     *
     * @param px 盗まれた対象（主人公）のタイルX座標
     * @param py 盗まれた対象（主人公）のタイルY座標
     * @param thiefX 盗んだ敵のタイルX座標
     * @param thiefY 盗んだ敵のタイルY座標
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnStealEffect(float px, float py, float thiefX, float thiefY,
                                 SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        boolean showIcon = plan != null ? plan.showResultIcon : true;

        // 1. 盗まれた瞬間のバッグアイコン（主人公→敵へ弧を描いて飛び、軽減モードでも維持する）
        if (showIcon) {
            PooledParticle icon = acquire();
            if (icon != null) {
                float life = 0.40f * durationScale;
                float startY = py - 0.30f;
                float endY = thiefY - 0.45f;
                icon.kind = Kind.MARK_ICON;
                icon.resultKind = SkillEffectCatalog.ResultEffect.ITEM_TAKEN;
                icon.additive = false;
                icon.x = px;
                icon.y = startY;
                icon.vx = life > 0.001f ? (thiefX - px) / life : 0f;
                icon.vy = (life > 0.001f ? (endY - startY) / life : 0f) - 0.45f;
                icon.gravity = 2.2f;
                icon.drag = 0f;
                icon.maxLife = icon.life = life;
                icon.sizeStart = 20f;
                icon.sizeEnd = 24f;
                icon.angleDeg = 0f;
                icon.angularVelDeg = 0f;
                icon.r0 = 1.00f;
                icon.g0 = 0.86f;
                icon.b0 = 0.30f;
                icon.r1 = 0.98f;
                icon.g1 = 0.62f;
                icon.b1 = 0.16f;
                icon.alpha = 0.96f;
            }
        }

        // 2. 主人公側の奪取フラッシュ（被弾の赤と区別しやすい金色グロー）
        PooledParticle glow = acquire();
        if (glow != null) {
            glow.kind = Kind.GLOW;
            glow.additive = true;
            glow.x = px;
            glow.y = py;
            glow.vx = 0f;
            glow.vy = 0f;
            glow.gravity = 0f;
            glow.drag = 0f;
            glow.maxLife = glow.life = 0.22f * durationScale;
            glow.sizeStart = 18f;
            glow.sizeEnd = reduced ? 36f : 50f;
            glow.angleDeg = 45f;
            glow.angularVelDeg = 70f;
            glow.r0 = 1.00f;
            glow.g0 = 0.88f;
            glow.b0 = 0.36f;
            glow.r1 = 0.96f;
            glow.g1 = 0.58f;
            glow.b1 = 0.14f;
            glow.alpha = reduced ? 0.28f : 0.46f;
        }

        // 3. 主人公→敵方向へ流れる盗取スパーク（通常4 / 軽減2）
        float dx = thiefX - px;
        float dy = thiefY - py;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float dirX = dist > 0.001f ? dx / dist : 1f;
        float dirY = dist > 0.001f ? dy / dist : 0f;
        float perpX = -dirY;
        float perpY = dirX;
        int sparkCount = reduced ? 2 : 4;
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle sp = acquire();
            if (sp == null) {
                break;
            }
            float frac = sparkCount > 1 ? ((float) i / (sparkCount - 1) - 0.5f) : 0f;
            float life = (0.22f + i * 0.03f) * durationScale;
            float speed = Math.max(2.2f, dist / Math.max(0.15f, life));
            sp.kind = Kind.SPARK;
            sp.additive = true;
            sp.x = px + perpX * frac * 0.22f;
            sp.y = py + perpY * frac * 0.22f;
            sp.vx = dirX * speed + perpX * frac * 0.8f;
            sp.vy = dirY * speed + perpY * frac * 0.8f;
            sp.gravity = 0f;
            sp.drag = 2.0f;
            sp.maxLife = sp.life = life;
            sp.sizeStart = reduced ? 6f : 8f;
            sp.sizeEnd = 1.5f;
            sp.angleDeg = 0f;
            sp.angularVelDeg = 0f;
            sp.r0 = 1.00f;
            sp.g0 = 0.90f;
            sp.b0 = 0.42f;
            sp.r1 = 0.96f;
            sp.g1 = 0.56f;
            sp.b1 = 0.14f;
            sp.alpha = reduced ? 0.55f : 0.86f;
        }
    }

    /**
     * Issue #821（第7段階）：盗み・付与系の割引シール貼付演出（{@link EnemySkill#DISCOUNT_STICKER}）を発生させる。
     * 対象の頭上に割引タグアイコンが貼り付くアニメーションと衝撃波紋・火花を再生する。
     * ヒットストップや画面シェイクは入れない。
     */
    public void spawnStickerEffect(float tx, float ty) {
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(
                SkillEffectCatalog.profileOf(EnemySkill.DISCOUNT_STICKER), this);
        spawnStickerEffect(tx, ty, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って割引シール貼付演出を発生させる。
     *
     * @param tx 貼付対象（主人公）のタイルX座標
     * @param ty 貼付対象（主人公）のタイルY座標
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnStickerEffect(float tx, float ty,
                                   SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        boolean showIcon = plan != null ? plan.showResultIcon : true;

        // 1. 割引シールタグアイコン（拡大状態からペタッと定着するスタンプ演出、軽減モードでも維持）
        if (showIcon) {
            PooledParticle icon = acquire();
            if (icon != null) {
                icon.kind = Kind.MARK_ICON;
                icon.resultKind = SkillEffectCatalog.ResultEffect.STICKER_APPLIED;
                icon.additive = false;
                icon.x = tx;
                icon.y = ty - 0.44f;
                icon.vx = 0f;
                icon.vy = -0.18f;
                icon.gravity = 0f;
                icon.drag = 2.8f;
                icon.maxLife = icon.life = 0.44f * durationScale;
                icon.sizeStart = 32f;
                icon.sizeEnd = 24f;
                icon.angleDeg = -14f;
                icon.angularVelDeg = 18f;
                icon.r0 = 1.00f;
                icon.g0 = 0.34f;
                icon.b0 = 0.24f;
                icon.r1 = 1.00f;
                icon.g1 = 0.72f;
                icon.b1 = 0.20f;
                icon.alpha = 0.96f;
            }
        }

        // 2. 貼付時の赤橙グロー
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
            glow.maxLife = glow.life = 0.24f * durationScale;
            glow.sizeStart = 20f;
            glow.sizeEnd = reduced ? 38f : 54f;
            glow.angleDeg = 0f;
            glow.angularVelDeg = 60f;
            glow.r0 = 1.00f;
            glow.g0 = 0.48f;
            glow.b0 = 0.22f;
            glow.r1 = 0.96f;
            glow.g1 = 0.20f;
            glow.b1 = 0.16f;
            glow.alpha = reduced ? 0.30f : 0.48f;
        }

        // 3. 貼付リング（通常モードのみ）
        if (!reduced) {
            PooledParticle ring = acquire();
            if (ring != null) {
                ring.kind = Kind.RING;
                ring.additive = true;
                ring.x = tx;
                ring.y = ty;
                ring.vx = 0f;
                ring.vy = 0f;
                ring.gravity = 0f;
                ring.drag = 0f;
                ring.maxLife = ring.life = 0.26f * durationScale;
                ring.sizeStart = 20f;
                ring.sizeEnd = 78f;
                ring.angleDeg = 0f;
                ring.angularVelDeg = 0f;
                ring.r0 = 1.00f;
                ring.g0 = 0.56f;
                ring.b0 = 0.22f;
                ring.r1 = 0.96f;
                ring.g1 = 0.22f;
                ring.b1 = 0.18f;
                ring.alpha = 0.44f;
            }
        }

        // 4. 貼付の弾け火花（通常4 / 軽減2）
        int sparkCount = reduced ? 2 : 4;
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle sp = acquire();
            if (sp == null) {
                break;
            }
            double ang = (2.0 * Math.PI * i / sparkCount) + Math.PI * 0.25;
            float speed = 2.0f + rng.nextFloat() * 1.2f;
            sp.kind = Kind.SPARK;
            sp.additive = true;
            sp.x = tx + (float) Math.cos(ang) * 0.12f;
            sp.y = ty + (float) Math.sin(ang) * 0.12f;
            sp.vx = (float) Math.cos(ang) * speed;
            sp.vy = (float) Math.sin(ang) * speed;
            sp.gravity = 0f;
            sp.drag = 3.6f;
            sp.maxLife = sp.life = (0.20f + i * 0.03f) * durationScale;
            sp.sizeStart = reduced ? 6f : 8f;
            sp.sizeEnd = 1.5f;
            sp.angleDeg = 0f;
            sp.angularVelDeg = 0f;
            sp.r0 = 1.00f;
            sp.g0 = 0.86f;
            sp.b0 = 0.28f;
            sp.r1 = 0.98f;
            sp.g1 = 0.26f;
            sp.b1 = 0.18f;
            sp.alpha = reduced ? 0.55f : 0.86f;
        }
    }

    /**
     * Issue #821（第8段階）：投擲系スキル（{@link EnemySkill#MEDAL_THROW}／
     * {@link SkillEffectCatalog.PlayerAction#THROW}）の発射時補完演出を発生させる。
     * 既存の {@code ThrowAnim}／{@code ThrowImpactEffect} を活かしたまま、
     * 発射元の短い閃光と方向性スパークのみを非同期オーバーレイで補う（ヒットストップ・シェイクなし）。
     */
    public void spawnThrowLaunchEffect(float sx, float sy, float dx, float dy, boolean enemyThrow) {
        SkillEffectCatalog.Profile profile = enemyThrow
                ? SkillEffectCatalog.profileOf(EnemySkill.MEDAL_THROW)
                : SkillEffectCatalog.profileOf(SkillEffectCatalog.PlayerAction.THROW);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, this);
        spawnThrowLaunchEffect(sx, sy, dx, dy, enemyThrow, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って投擲発射時の補完演出を発生させる。
     *
     * @param sx 投擲元のタイルX座標
     * @param sy 投擲元のタイルY座標
     * @param dx 投擲方向X
     * @param dy 投擲方向Y
     * @param enemyThrow 敵の投擲（メダル投げ等）なら {@code true}、主人公の投擲なら {@code false}
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnThrowLaunchEffect(float sx, float sy, float dx, float dy,
                                       boolean enemyThrow, SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        double baseAngle = (dx == 0f && dy == 0f) ? 0.0 : Math.atan2(dy, dx);

        // 1. 発射元の瞬間グロー（敵メダル投げは金橙、主人公投擲は白シアン）
        PooledParticle glow = acquire();
        if (glow != null) {
            glow.kind = Kind.GLOW;
            glow.additive = true;
            glow.x = sx + (float) Math.cos(baseAngle) * 0.16f;
            glow.y = sy + (float) Math.sin(baseAngle) * 0.16f;
            glow.vx = 0f;
            glow.vy = 0f;
            glow.gravity = 0f;
            glow.drag = 0f;
            glow.maxLife = glow.life = 0.16f * durationScale;
            glow.sizeStart = 18f;
            glow.sizeEnd = reduced ? 32f : 44f;
            glow.angleDeg = 0f;
            glow.angularVelDeg = 90f;
            if (enemyThrow) {
                glow.r0 = 1.00f; glow.g0 = 0.86f; glow.b0 = 0.34f;
                glow.r1 = 0.96f; glow.g1 = 0.46f; glow.b1 = 0.16f;
            } else {
                glow.r0 = 0.92f; glow.g0 = 0.98f; glow.b0 = 1.00f;
                glow.r1 = 0.45f; glow.g1 = 0.84f; glow.b1 = 1.00f;
            }
            glow.alpha = reduced ? 0.32f : 0.52f;
        }

        // 2. 投擲方向への推進スパーク（通常3 / 軽減1）
        int sparkCount = reduced ? 1 : 3;
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle sp = acquire();
            if (sp == null) {
                break;
            }
            float frac = sparkCount > 1 ? ((float) i / (sparkCount - 1) - 0.5f) : 0f;
            double ang = baseAngle + frac * Math.toRadians(34.0);
            float speed = 3.4f + rng.nextFloat() * 1.4f;
            sp.kind = Kind.SPARK;
            sp.additive = true;
            sp.x = sx + (float) Math.cos(baseAngle) * 0.14f;
            sp.y = sy + (float) Math.sin(baseAngle) * 0.14f;
            sp.vx = (float) Math.cos(ang) * speed;
            sp.vy = (float) Math.sin(ang) * speed;
            sp.gravity = 0f;
            sp.drag = 4.2f;
            sp.maxLife = sp.life = (0.14f + rng.nextFloat() * 0.06f) * durationScale;
            sp.sizeStart = 6.5f;
            sp.sizeEnd = 1.5f;
            sp.angleDeg = 0f;
            sp.angularVelDeg = 0f;
            if (enemyThrow) {
                sp.r0 = 1.00f; sp.g0 = 0.90f; sp.b0 = 0.44f;
                sp.r1 = 0.95f; sp.g1 = 0.48f; sp.b1 = 0.14f;
            } else {
                sp.r0 = 0.90f; sp.g0 = 0.98f; sp.b0 = 1.00f;
                sp.r1 = 0.36f; sp.g1 = 0.78f; sp.b1 = 1.00f;
            }
            sp.alpha = reduced ? 0.50f : 0.82f;
        }
    }

    /**
     * Issue #821（第8段階）：移動・離脱系スキル（{@link EnemySkill#HIT_AND_RUN}／
     * {@link EnemySkill#CHARM_BAT}／{@link SkillEffectCatalog.PlayerAction#DP_HIT_AND_AWAY}／
     * {@link SkillEffectCatalog.PlayerAction#DP_TACKLE} 等）の残像・風切り軌跡を発生させる。
     * 既存の移動・吹っ飛びアニメーションを活かしたまま、始点→終点の残像と風粒を非同期で補う
     * （ヒットストップ・シェイクなし）。
     */
    public void spawnMovementTrailEffect(float sx, float sy, float tx, float ty, boolean batShift) {
        SkillEffectCatalog.Profile profile = batShift
                ? SkillEffectCatalog.profileOf(EnemySkill.CHARM_BAT)
                : SkillEffectCatalog.profileOf(EnemySkill.HIT_AND_RUN);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, this);
        spawnMovementTrailEffect(sx, sy, tx, ty, batShift, plan);
    }

    /**
     * {@link SkillEffectCatalog.EffectPlan} に従って移動・離脱の残像・軌跡演出を発生させる。
     *
     * @param sx 移動元のタイルX座標
     * @param sy 移動元のタイルY座標
     * @param tx 移動先（または到達点）のタイルX座標
     * @param ty 移動先（または到達点）のタイルY座標
     * @param batShift 蝙蝠化離脱（{@link EnemySkill#CHARM_BAT}）なら紫紅系、通常疾走・離脱なら白青系
     * @param plan 演出軽減設定を反映済みの実行方針（{@code null} 時は本インスタンスの軽減設定を参照）
     */
    public void spawnMovementTrailEffect(float sx, float sy, float tx, float ty,
                                         boolean batShift, SkillEffectCatalog.EffectPlan plan) {
        boolean reduced = plan != null ? plan.reducedEffects : reducedEffects;
        float durationScale = plan != null ? plan.durationScale : (reduced ? 0.75f : 1.0f);
        float vx = tx - sx;
        float vy = ty - sy;
        double baseAngle = (vx == 0f && vy == 0f) ? 0.0 : Math.atan2(vy, vx);

        // 1. 始点の残像グロー（1粒子）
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
            glow.maxLife = glow.life = 0.24f * durationScale;
            glow.sizeStart = 24f;
            glow.sizeEnd = reduced ? 36f : 48f;
            glow.angleDeg = 0f;
            glow.angularVelDeg = batShift ? 95f : 45f;
            if (batShift) {
                glow.r0 = 0.86f; glow.g0 = 0.36f; glow.b0 = 0.96f;
                glow.r1 = 0.45f; glow.g1 = 0.10f; glow.b1 = 0.52f;
            } else {
                glow.r0 = 0.78f; glow.g0 = 0.94f; glow.b0 = 1.00f;
                glow.r1 = 0.34f; glow.g1 = 0.72f; glow.b1 = 0.96f;
            }
            glow.alpha = reduced ? 0.28f : 0.46f;
        }

        // 2. 始点→終点の中間残像煙（通常2 / 軽減1）
        int trailCount = reduced ? 1 : 2;
        for (int i = 0; i < trailCount; i++) {
            PooledParticle puff = acquire();
            if (puff == null) {
                break;
            }
            float t = (float) (i + 1) / (trailCount + 1);
            puff.kind = Kind.SMOKE;
            puff.additive = false;
            puff.x = sx + vx * t;
            puff.y = sy + vy * t;
            puff.vx = (float) Math.cos(baseAngle) * 0.45f;
            puff.vy = (float) Math.sin(baseAngle) * 0.45f - 0.15f;
            puff.gravity = 0f;
            puff.drag = 3.5f;
            puff.maxLife = puff.life = 0.22f * durationScale;
            puff.sizeStart = 20f;
            puff.sizeEnd = 34f;
            puff.angleDeg = rng.nextFloat() * 360f;
            puff.angularVelDeg = (rng.nextFloat() - 0.5f) * 90f;
            if (batShift) {
                puff.r0 = 0.38f; puff.g0 = 0.16f; puff.b0 = 0.48f;
                puff.r1 = 0.16f; puff.g1 = 0.08f; puff.b1 = 0.22f;
            } else {
                puff.r0 = 0.80f; puff.g0 = 0.92f; puff.b0 = 1.00f;
                puff.r1 = 0.50f; puff.g1 = 0.72f; puff.b1 = 0.88f;
            }
            puff.alpha = reduced ? 0.32f : 0.48f;
        }

        // 3. 風切りスパーク（通常2 / 軽減1）
        int sparkCount = reduced ? 1 : 2;
        for (int i = 0; i < sparkCount; i++) {
            PooledParticle sp = acquire();
            if (sp == null) {
                break;
            }
            float frac = sparkCount > 1 ? ((float) i / (sparkCount - 1) - 0.5f) : 0f;
            double ang = baseAngle + frac * Math.toRadians(28.0);
            float speed = 2.6f + rng.nextFloat() * 1.2f;
            sp.kind = Kind.SPARK;
            sp.additive = true;
            sp.x = sx + vx * 0.25f;
            sp.y = sy + vy * 0.25f;
            sp.vx = (float) Math.cos(ang) * speed;
            sp.vy = (float) Math.sin(ang) * speed;
            sp.gravity = 0f;
            sp.drag = 3.8f;
            sp.maxLife = sp.life = 0.18f * durationScale;
            sp.sizeStart = 6f;
            sp.sizeEnd = 1.5f;
            sp.angleDeg = 0f;
            sp.angularVelDeg = 0f;
            if (batShift) {
                sp.r0 = 0.96f; sp.g0 = 0.44f; sp.b0 = 0.98f;
                sp.r1 = 0.56f; sp.g1 = 0.14f; sp.b1 = 0.72f;
            } else {
                sp.r0 = 0.92f; sp.g0 = 0.98f; sp.b0 = 1.00f;
                sp.r1 = 0.40f; sp.g1 = 0.82f; sp.b1 = 1.00f;
            }
            sp.alpha = reduced ? 0.48f : 0.78f;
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

        if (p.kind == Kind.STATUS_ICON) {
            drawStatusIcon(batch, whitePixel, wx, wy, size, p.statusKind, p.angleDeg, r, g, b, a);
            return;
        }
        if (p.kind == Kind.MARK_ICON) {
            drawMarkIcon(batch, whitePixel, wx, wy, size, p.resultKind, p.angleDeg, r, g, b, a);
            return;
        }
        if (p.kind == Kind.BEAM) {
            float ex = p.endX * tileSize;
            float ey = -p.endY * tileSize;
            float dx = ex - wx;
            float dy = ey - wy;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len <= 0.5f) {
                return;
            }
            float angleDeg = (float) Math.toDegrees(Math.atan2(dy, dx));
            float outerThick = Math.max(2f, size * 1.9f);
            float coreThick = Math.max(1.2f, size);
            // 外側の淡いオーラ帯
            batch.setColor(r, g, b, a * 0.36f);
            batch.draw(whitePixel,
                    wx, wy - outerThick * 0.5f,
                    0f, outerThick * 0.5f,
                    len, outerThick,
                    1f, 1f, angleDeg,
                    0, 0, 1, 1, false, false);
            // 内側の高輝度コア
            batch.setColor(Math.min(1f, r * 0.5f + 0.5f),
                    Math.min(1f, g * 0.5f + 0.5f),
                    Math.min(1f, b * 0.5f + 0.5f), a);
            batch.draw(whitePixel,
                    wx, wy - coreThick * 0.5f,
                    0f, coreThick * 0.5f,
                    len, coreThick,
                    1f, 1f, angleDeg,
                    0, 0, 1, 1, false, false);
            return;
        }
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

    /**
     * 状態異常の種類ごとに異なる幾何学アイコンを {@code whitePixel} のみで描画する（ゼロGC・GWT互換）。
     * 暗色の背景プレートを敷いた上に状態カラー本体を描き、明暗どちらの床でも判読できるようにする。
     */
    private void drawStatusIcon(SpriteBatch batch, Texture whitePixel,
                                float wx, float wy, float size,
                                StatusEffect.Kind kind, float angleDeg,
                                float r, float g, float b, float a) {
        if (kind == null) {
            return;
        }
        // 背景の丸み暗色プレート（2枚の45度ずらし矩形で八角形プレートを構成）
        float bgSize = size * 1.12f;
        batch.setColor(0.06f, 0.06f, 0.11f, a * 0.72f);
        batch.draw(whitePixel, wx - bgSize * 0.5f, wy - bgSize * 0.5f,
                bgSize * 0.5f, bgSize * 0.5f, bgSize, bgSize,
                1f, 1f, 0f, 0, 0, 1, 1, false, false);
        batch.draw(whitePixel, wx - bgSize * 0.5f, wy - bgSize * 0.5f,
                bgSize * 0.5f, bgSize * 0.5f, bgSize, bgSize,
                1f, 1f, 45f, 0, 0, 1, 1, false, false);

        batch.setColor(r, g, b, a);
        float thick = Math.max(2.2f, size * 0.14f);
        switch (kind) {
            case POISON:
                // 毒：大小3つの泡クラスタ
                drawDot(batch, whitePixel, wx - size * 0.18f, wy - size * 0.14f, size * 0.34f, 45f);
                drawDot(batch, whitePixel, wx + size * 0.18f, wy + size * 0.04f, size * 0.26f, 45f);
                drawDot(batch, whitePixel, wx - size * 0.04f, wy + size * 0.26f, size * 0.18f, 45f);
                break;
            case PARALYSIS:
                // 麻痺／石化：稲妻マーク（ジグザグ3線分）
                drawSegment(batch, whitePixel,
                        wx + size * 0.16f, wy + size * 0.36f,
                        wx - size * 0.16f, wy + size * 0.02f, thick);
                drawSegment(batch, whitePixel,
                        wx - size * 0.16f, wy + size * 0.02f,
                        wx + size * 0.16f, wy - size * 0.02f, thick);
                drawSegment(batch, whitePixel,
                        wx + size * 0.16f, wy - size * 0.02f,
                        wx - size * 0.16f, wy - size * 0.36f, thick);
                break;
            case CONFUSION:
                // 混乱／魅了：回転する四芒星スパーク
                float armLen = size * 0.72f;
                batch.draw(whitePixel, wx - armLen * 0.5f, wy - thick * 0.5f,
                        armLen * 0.5f, thick * 0.5f, armLen, thick,
                        1f, 1f, angleDeg, 0, 0, 1, 1, false, false);
                batch.draw(whitePixel, wx - armLen * 0.5f, wy - thick * 0.5f,
                        armLen * 0.5f, thick * 0.5f, armLen, thick,
                        1f, 1f, angleDeg + 90f, 0, 0, 1, 1, false, false);
                float diagLen = size * 0.44f;
                batch.draw(whitePixel, wx - diagLen * 0.5f, wy - thick * 0.4f,
                        diagLen * 0.5f, thick * 0.4f, diagLen, thick * 0.8f,
                        1f, 1f, angleDeg + 45f, 0, 0, 1, 1, false, false);
                batch.draw(whitePixel, wx - diagLen * 0.5f, wy - thick * 0.4f,
                        diagLen * 0.5f, thick * 0.4f, diagLen, thick * 0.8f,
                        1f, 1f, angleDeg + 135f, 0, 0, 1, 1, false, false);
                break;
            case SLOW:
                // 鈍足：下向き二重シェブロン（vv）
                drawChevron(batch, whitePixel, wx, wy + size * 0.14f, size * 0.30f, -size * 0.16f, thick);
                drawChevron(batch, whitePixel, wx, wy - size * 0.14f, size * 0.30f, -size * 0.16f, thick);
                break;
            case HASTE:
                // 倍速：上向き二重シェブロン（^^）
                drawChevron(batch, whitePixel, wx, wy + size * 0.14f, size * 0.30f, size * 0.16f, thick);
                drawChevron(batch, whitePixel, wx, wy - size * 0.14f, size * 0.30f, size * 0.16f, thick);
                break;
            case SLEEP:
            default:
                // 睡眠：Z字マーク（上横・斜め・下横）
                float hw = size * 0.24f;
                float hh = size * 0.26f;
                drawSegment(batch, whitePixel, wx - hw, wy + hh, wx + hw, wy + hh, thick);
                drawSegment(batch, whitePixel, wx + hw, wy + hh, wx - hw, wy - hh, thick);
                drawSegment(batch, whitePixel, wx - hw, wy - hh, wx + hw, wy - hh, thick);
                break;
        }
    }

    /**
     * 盗み・割引シール等の瞬間結果アイコンを {@code whitePixel} のみで描画する（ゼロGC・GWT互換）。
     * {@link #drawStatusIcon} と同じ暗色八角プレートを敷き、明暗どちらの床でも判読できるようにする。
     */
    private void drawMarkIcon(SpriteBatch batch, Texture whitePixel,
                              float wx, float wy, float size,
                              SkillEffectCatalog.ResultEffect resultKind, float angleDeg,
                              float r, float g, float b, float a) {
        if (resultKind == null) {
            return;
        }
        // 背景の丸み暗色プレート（2枚の45度ずらし矩形で八角形プレートを構成）
        float bgSize = size * 1.16f;
        batch.setColor(0.06f, 0.06f, 0.11f, a * 0.74f);
        batch.draw(whitePixel, wx - bgSize * 0.5f, wy - bgSize * 0.5f,
                bgSize * 0.5f, bgSize * 0.5f, bgSize, bgSize,
                1f, 1f, 0f, 0, 0, 1, 1, false, false);
        batch.draw(whitePixel, wx - bgSize * 0.5f, wy - bgSize * 0.5f,
                bgSize * 0.5f, bgSize * 0.5f, bgSize, bgSize,
                1f, 1f, 45f, 0, 0, 1, 1, false, false);

        float thick = Math.max(2.0f, size * 0.12f);
        if (resultKind == SkillEffectCatalog.ResultEffect.ITEM_TAKEN) {
            // 盗難：持ち手付きショッピングバッグ形状
            float bagW = size * 0.58f;
            float bagH = size * 0.48f;
            float bagY = wy - size * 0.08f;
            batch.setColor(r, g, b, a);
            batch.draw(whitePixel, wx - bagW * 0.5f, bagY - bagH * 0.5f,
                    bagW * 0.5f, bagH * 0.5f, bagW, bagH,
                    1f, 1f, angleDeg, 0, 0, 1, 1, false, false);
            // 持ち手アーチ（左縦・上横・右縦）
            float handleHalfW = size * 0.16f;
            float handleBaseY = bagY + bagH * 0.46f;
            float handleTopY = handleBaseY + size * 0.22f;
            drawSegment(batch, whitePixel,
                    wx - handleHalfW, handleBaseY,
                    wx - handleHalfW, handleTopY, thick);
            drawSegment(batch, whitePixel,
                    wx - handleHalfW, handleTopY,
                    wx + handleHalfW, handleTopY, thick);
            drawSegment(batch, whitePixel,
                    wx + handleHalfW, handleTopY,
                    wx + handleHalfW, handleBaseY, thick);
            // バッグ中央の明るいハイライト帯
            batch.setColor(1.0f, 0.96f, 0.80f, a * 0.85f);
            float stripeW = bagW * 0.72f;
            float stripeH = Math.max(1.8f, size * 0.09f);
            batch.draw(whitePixel, wx - stripeW * 0.5f, bagY - stripeH * 0.5f,
                    stripeW * 0.5f, stripeH * 0.5f, stripeW, stripeH,
                    1f, 1f, angleDeg, 0, 0, 1, 1, false, false);
        } else if (resultKind == SkillEffectCatalog.ResultEffect.STICKER_APPLIED) {
            // 割引シール：斜めラベル＋タグ穴＋黄色の割引スラッシュ（%）
            float tagW = size * 0.72f;
            float tagH = size * 0.48f;
            batch.setColor(r, g, b, a);
            batch.draw(whitePixel, wx - tagW * 0.5f, wy - tagH * 0.5f,
                    tagW * 0.5f, tagH * 0.5f, tagW, tagH,
                    1f, 1f, angleDeg, 0, 0, 1, 1, false, false);
            // 値札左側のタグ穴
            batch.setColor(0.10f, 0.06f, 0.08f, a * 0.88f);
            drawDot(batch, whitePixel, wx - size * 0.22f, wy + size * 0.04f, size * 0.11f, angleDeg);
            // 値札中央〜右側の黄色「%」割引マーク（斜線＋上下ドット）
            batch.setColor(1.00f, 0.95f, 0.36f, a);
            drawSegment(batch, whitePixel,
                    wx - size * 0.04f, wy - size * 0.14f,
                    wx + size * 0.22f, wy + size * 0.14f, thick);
            drawDot(batch, whitePixel, wx + size * 0.00f, wy + size * 0.11f, size * 0.10f, 45f);
            drawDot(batch, whitePixel, wx + size * 0.18f, wy - size * 0.11f, size * 0.10f, 45f);
        }
    }

    private void drawDot(SpriteBatch batch, Texture whitePixel,
                         float cx, float cy, float sz, float rotDeg) {
        batch.draw(whitePixel, cx - sz * 0.5f, cy - sz * 0.5f,
                sz * 0.5f, sz * 0.5f, sz, sz,
                1f, 1f, rotDeg, 0, 0, 1, 1, false, false);
    }

    private void drawChevron(SpriteBatch batch, Texture whitePixel,
                             float cx, float cy, float halfW, float tipDy, float thick) {
        drawSegment(batch, whitePixel, cx - halfW, cy - tipDy * 0.5f, cx, cy + tipDy * 0.5f, thick);
        drawSegment(batch, whitePixel, cx, cy + tipDy * 0.5f, cx + halfW, cy - tipDy * 0.5f, thick);
    }

    private void drawSegment(SpriteBatch batch, Texture whitePixel,
                             float x0, float y0, float x1, float y1, float thick) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len <= 0.1f) {
            return;
        }
        float mx = (x0 + x1) * 0.5f;
        float my = (y0 + y1) * 0.5f;
        float rot = (float) Math.toDegrees(Math.atan2(dy, dx));
        batch.draw(whitePixel, mx - len * 0.5f, my - thick * 0.5f,
                len * 0.5f, thick * 0.5f, len, thick,
                1f, 1f, rot, 0, 0, 1, 1, false, false);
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
                p.statusKind = null;
                p.resultKind = null;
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
