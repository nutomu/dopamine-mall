package com.nutomu.dopaminemall;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 遠隔投擲（ダーツ・ボーリング玉等）およびショッピングカート転がし処理の純粋シミュレーションロジック（Issue #99 第2弾）。
 * {@link MallScreen} から OpenGL 非依存の軌道・衝突・回転床・停止位置計算を切り出し、
 * 単体テストと GWT Java 8 互換性を保つ。
 */
final class ProjectileAndCartLogic {

    /** 投擲・転がる系アイテムの軌道終了理由。 */
    enum ThrowStopReason {
        WALL,
        CART,
        HIT_STOP,
        RANGE_END
    }

    /** 投擲シミュレーションの敵ヒット時コールバック（GWT 互換のため独自インターフェース）。 */
    interface ThrowHitHandler {
        void onHit(Enemy target, int x, int y);
    }

    /** カート押しシミュレーションの敵ヒット時コールバック（GWT 互換のため独自インターフェース）。 */
    interface CartHitHandler {
        void onHit(Enemy target, int x, int y);
    }

    /** 投擲シミュレーションの結果。 */
    static final class ThrowResult {
        final ThrowStopReason stopReason;
        final boolean hitAny;
        final int stopX;
        final int stopY;
        final int spinCount;

        ThrowResult(ThrowStopReason stopReason, boolean hitAny,
                    int stopX, int stopY, int spinCount) {
            this.stopReason = stopReason;
            this.hitAny = hitAny;
            this.stopX = stopX;
            this.stopY = stopY;
            this.spinCount = spinCount;
        }
    }

    /** カート押しシミュレーションの結果（経路・敵衝突地点・壁衝突地点を含む、Issue #249）。 */
    static final class CartPushResult {
        final boolean moved;
        final int hitCount;
        final boolean spun;
        final int[] pathX;
        final int[] pathY;
        final int[] hitXs;
        final int[] hitYs;
        final boolean hitWall;
        final int impactX;
        final int impactY;

        CartPushResult(boolean moved, int hitCount, boolean spun,
                       int[] pathX, int[] pathY,
                       int[] hitXs, int[] hitYs,
                       boolean hitWall, int impactX, int impactY) {
            this.moved = moved;
            this.hitCount = hitCount;
            this.spun = spun;
            this.pathX = pathX;
            this.pathY = pathY;
            this.hitXs = hitXs;
            this.hitYs = hitYs;
            this.hitWall = hitWall;
            this.impactX = impactX;
            this.impactY = impactY;
        }
    }

    /**
     * カート突き飛ばし時の移動アニメーション・敵衝突・壁衝突タイミングを管理する純粋ロジック（Issue #249）。
     * OpenGL 非依存で単体テスト可能。
     */
    static final class CartPushAnim {
        /** 1タイルあたりの移動所要時間（秒）。テンポを損なわず軌道が追える速度。 */
        static final float SECONDS_PER_TILE = 0.042f;
        /** 壁・障害物へ衝突した後の跳ね返り余韻時間（秒）。 */
        static final float WALL_IMPACT_DURATION = 0.18f;

        final Floor.Cart cart;
        final int[] pathX;
        final int[] pathY;
        final int[] hitXs;
        final int[] hitYs;
        final boolean hitWall;
        final int impactX;
        final int impactY;

        private float elapsed = 0f;
        private boolean facingLeft;
        private int nextHitIdx = 0;
        private boolean wallImpactConsumed = false;
        private final float rollDuration;
        private final float totalDuration;

        CartPushAnim(Floor.Cart cart, CartPushResult res, boolean initialFacingLeft) {
            this.cart = cart;
            this.pathX = res.pathX;
            this.pathY = res.pathY;
            this.hitXs = res.hitXs;
            this.hitYs = res.hitYs;
            this.hitWall = res.hitWall;
            this.impactX = res.impactX;
            this.impactY = res.impactY;
            this.facingLeft = initialFacingLeft;
            int segments = Math.max(0, pathX.length - 1);
            this.rollDuration = segments * SECONDS_PER_TILE;
            this.totalDuration = rollDuration + (hitWall && segments > 0 ? WALL_IMPACT_DURATION : 0f);
            updateFacingForSegment(0);
        }

        void update(float delta) {
            if (delta <= 0f) {
                return;
            }
            elapsed = Math.min(totalDuration, elapsed + Math.min(delta, 0.1f));
            int segments = Math.max(0, pathX.length - 1);
            if (segments > 0) {
                int seg = Math.min(segments - 1, (int) (elapsed / SECONDS_PER_TILE));
                updateFacingForSegment(seg);
            }
        }

        boolean isFinished() {
            return elapsed >= totalDuration;
        }

        boolean facingLeft() {
            return facingLeft;
        }

        float renderX() {
            int segments = pathX.length - 1;
            if (segments <= 0) {
                return cart.x;
            }
            if (elapsed < rollDuration) {
                float pos = elapsed / SECONDS_PER_TILE;
                int seg = Math.min(segments - 1, (int) pos);
                float t = pos - seg;
                return pathX[seg] + (pathX[seg + 1] - pathX[seg]) * t;
            }
            // 壁衝突後のわずかな反動バウンス
            float endX = pathX[segments];
            if (hitWall && WALL_IMPACT_DURATION > 0f) {
                float p = Math.min(1f, (elapsed - rollDuration) / WALL_IMPACT_DURATION);
                float bounce = (float) Math.sin(p * Math.PI) * 0.18f;
                int dx = Integer.signum(impactX - pathX[segments]);
                return endX - dx * bounce;
            }
            return endX;
        }

        float renderY() {
            int segments = pathY.length - 1;
            if (segments <= 0) {
                return cart.y;
            }
            if (elapsed < rollDuration) {
                float pos = elapsed / SECONDS_PER_TILE;
                int seg = Math.min(segments - 1, (int) pos);
                float t = pos - seg;
                return pathY[seg] + (pathY[seg + 1] - pathY[seg]) * t;
            }
            float endY = pathY[segments];
            if (hitWall && WALL_IMPACT_DURATION > 0f) {
                float p = Math.min(1f, (elapsed - rollDuration) / WALL_IMPACT_DURATION);
                float bounce = (float) Math.sin(p * Math.PI) * 0.18f;
                int dy = Integer.signum(impactY - pathY[segments]);
                return endY - dy * bounce;
            }
            return endY;
        }

        /** 現フレームまでに通過した敵衝突地点を取り出す。戻り値は新規発生件数。 */
        int consumeNewlyReachedEnemyHits(int[] outX, int[] outY) {
            int count = 0;
            int reachedStep = (pathX.length <= 1) ? 0
                    : Math.min(pathX.length - 1, (int) (elapsed / SECONDS_PER_TILE) + 1);
            while (nextHitIdx < hitXs.length && count < outX.length) {
                int hx = hitXs[nextHitIdx];
                int hy = hitYs[nextHitIdx];
                boolean reached = (elapsed >= rollDuration);
                if (!reached) {
                    for (int i = 1; i <= reachedStep && i < pathX.length; i++) {
                        if (pathX[i] == hx && pathY[i] == hy) {
                            reached = true;
                            break;
                        }
                    }
                }
                if (!reached) {
                    break;
                }
                outX[count] = hx;
                outY[count] = hy;
                count++;
                nextHitIdx++;
            }
            return count;
        }

        /** 壁・障害物への到達時に1回だけ true を返す。 */
        boolean consumeWallImpactTriggered() {
            if (!hitWall || wallImpactConsumed || elapsed < rollDuration) {
                return false;
            }
            wallImpactConsumed = true;
            return true;
        }

        private void updateFacingForSegment(int seg) {
            if (seg < 0 || seg + 1 >= pathX.length) {
                return;
            }
            int dx = pathX[seg + 1] - pathX[seg];
            if (dx < 0) {
                facingLeft = true;
            } else if (dx > 0) {
                facingLeft = false;
            }
        }
    }

    private ProjectileAndCartLogic() {
    }

    /**
     * 遠隔投擲の発射方向 (dx, dy) を決定する。
     * 混乱中は 8 方向からランダムに選ぶ（Issue #133）。
     */
    static int[] resolveThrowDirection(int facing, boolean confused,
                                       int[][] dirDxy, Random rng) {
        if (confused) {
            int[] d = dirDxy[rng.nextInt(dirDxy.length)];
            return new int[]{d[0], d[1]};
        }
        return new int[]{dirDxy[facing][0], dirDxy[facing][1]};
    }

    /**
     * 割合ダメージ・固定ダメージ・状態異常系の単体停止投擲アイテムかどうか。
     */
    static boolean isSingleTargetSpecialThrow(Item.Kind kind) {
        return kind.percentDamageItem || kind.fixedDamageItem || kind.statusKind != null;
    }

    /**
     * 遠隔投擲・転がる系アイテムの軌道と衝突をシミュレートする（2026-12-15決定・Issue #112）。
     * <ul>
     *   <li>壁・歩行不可タイルで停止（{@link ThrowStopReason#WALL}）。</li>
     *   <li>転がる系（{@code kind.rolling}）はショッピングカートに当たって停止（{@link ThrowStopReason#CART}）。
     *       投擲系はカート越しに通過する。</li>
     *   <li>貫通系（{@code kind.piercing}）は同じ敵に1回だけ当たり、そのまま飛び続ける。</li>
     *   <li>転がる系は回転床で {@link GameRules#spinTwistDirection} により方向が捻じ曲げられる。</li>
     * </ul>
     */
    static ThrowResult simulateThrow(Floor floor, Item.Kind kind,
                                     int startX, int startY, int dx, int dy,
                                     List<Enemy> enemies, Random rng,
                                     ThrowHitHandler onHit, Runnable onSpin) {
        int x = startX;
        int y = startY;
        Set<Enemy> pierced = new HashSet<Enemy>();
        boolean hitAny = false;
        int spinCount = 0;
        boolean specialSingle = isSingleTargetSpecialThrow(kind);

        for (int step = 1; step <= kind.throwRange; step++) {
            x += dx;
            y += dy;
            if (!floor.isWalkable(x, y)) {
                return new ThrowResult(ThrowStopReason.WALL, hitAny, x, y, spinCount);
            }
            if (kind.rolling && floor.cartAt(x, y) != null) {
                return new ThrowResult(ThrowStopReason.CART, hitAny, x, y, spinCount);
            }
            Enemy target = GimmickLogic.enemyAt(enemies, x, y);
            if (target != null) {
                if (specialSingle) {
                    if (onHit != null) {
                        onHit.onHit(target, x, y);
                    }
                    return new ThrowResult(ThrowStopReason.HIT_STOP, true, x, y, spinCount);
                }
                if (!pierced.contains(target)) {
                    pierced.add(target);
                    hitAny = true;
                    if (onHit != null) {
                        onHit.onHit(target, x, y);
                    }
                }
                if (!kind.piercing) {
                    return new ThrowResult(ThrowStopReason.HIT_STOP, hitAny, x, y, spinCount);
                }
            }
            if (kind.rolling) {
                Floor.Gimmick g = floor.gimmickAt(x, y);
                if (g != null && g.kind == Floor.GimmickKind.SPIN) {
                    int[] nd = GameRules.spinTwistDirection(dx, dy, rng);
                    dx = nd[0];
                    dy = nd[1];
                    spinCount++;
                    if (onSpin != null) {
                        onSpin.run();
                    }
                }
            }
        }
        return new ThrowResult(ThrowStopReason.RANGE_END, hitAny, x, y, spinCount);
    }

    /**
     * ショッピングカートを押して転がすシミュレーション（2026-12-15決定・Issue #51）。
     * <ul>
     *   <li>壁・家具・階段・他のカート・主人公・ボス部屋・預けNPCの手前で止まる。</li>
     *   <li>敵のいるマスは通り抜けて1体につき1回 {@code onHit} を呼ぶ。</li>
     *   <li>回転床に乗ると {@link GameRules#spinTwistDirection} で方向が捻じ曲げられる。</li>
     *   <li>停止位置に生存中の敵がいる場合は、最後に通過した空きマスへ戻して重なりを防ぐ。</li>
     * </ul>
     */
    static CartPushResult simulateCartPush(Floor floor, Floor.Cart cart,
                                           int dx, int dy,
                                           int playerX, int playerY,
                                           DepositNpc depositNpcs,
                                           List<Enemy> enemies,
                                           Random rng,
                                           CartHitHandler onHit,
                                           Runnable onSpin) {
        Set<Enemy> hit = new HashSet<Enemy>();
        boolean moved = false;
        boolean spun = false;
        int lastFreeX = cart.x;
        int lastFreeY = cart.y;
        int limit = (floor.w + floor.h) * 2;
        int[] rawPathX = new int[limit + 2];
        int[] rawPathY = new int[limit + 2];
        int pathLen = 0;
        rawPathX[pathLen] = cart.x;
        rawPathY[pathLen] = cart.y;
        pathLen++;
        int[] rawHitX = new int[Math.max(1, enemies != null ? enemies.size() : 1)];
        int[] rawHitY = new int[rawHitX.length];
        int hitLen = 0;
        boolean hitWall = false;
        int impactX = cart.x;
        int impactY = cart.y;

        for (int step = 0; step < limit; step++) {
            if (!GimmickLogic.canPushCart(
                    floor, cart, dx, dy, playerX, playerY, depositNpcs)) {
                if (moved) {
                    hitWall = true;
                    impactX = cart.x + dx;
                    impactY = cart.y + dy;
                }
                break;
            }
            int nx = cart.x + dx;
            int ny = cart.y + dy;
            cart.x = nx;
            cart.y = ny;
            if (dx < 0) {
                cart.facingLeft = true;
            } else if (dx > 0) {
                cart.facingLeft = false;
            }
            moved = true;
            if (pathLen < rawPathX.length) {
                rawPathX[pathLen] = nx;
                rawPathY[pathLen] = ny;
                pathLen++;
            }

            Enemy target = GimmickLogic.enemyAt(enemies, nx, ny);
            if (target != null && !hit.contains(target)) {
                hit.add(target);
                if (hitLen < rawHitX.length) {
                    rawHitX[hitLen] = nx;
                    rawHitY[hitLen] = ny;
                    hitLen++;
                }
                if (onHit != null) {
                    onHit.onHit(target, nx, ny);
                }
            }
            if (GimmickLogic.enemyAt(enemies, nx, ny) == null) {
                lastFreeX = nx;
                lastFreeY = ny;
            }
            Floor.Gimmick g = floor.gimmickAt(nx, ny);
            if (g != null && g.kind == Floor.GimmickKind.SPIN) {
                int[] nd = GameRules.spinTwistDirection(dx, dy, rng);
                dx = nd[0];
                dy = nd[1];
                spun = true;
                if (onSpin != null) {
                    onSpin.run();
                }
            }
        }
        // 停止位置に生存中の敵がいる場合は、最後に通過した空きマスへ戻して重なりを防ぐ（Issue #51）。
        if (GimmickLogic.enemyAt(enemies, cart.x, cart.y) != null) {
            cart.x = lastFreeX;
            cart.y = lastFreeY;
            if (pathLen < rawPathX.length) {
                rawPathX[pathLen] = lastFreeX;
                rawPathY[pathLen] = lastFreeY;
                pathLen++;
            }
            hitWall = false;
            impactX = lastFreeX;
            impactY = lastFreeY;
        }
        int[] pathX = new int[pathLen];
        int[] pathY = new int[pathLen];
        for (int i = 0; i < pathLen; i++) {
            pathX[i] = rawPathX[i];
            pathY[i] = rawPathY[i];
        }
        int[] hitXs = new int[hitLen];
        int[] hitYs = new int[hitLen];
        for (int i = 0; i < hitLen; i++) {
            hitXs[i] = rawHitX[i];
            hitYs[i] = rawHitY[i];
        }
        return new CartPushResult(moved, hit.size(), spun,
                pathX, pathY, hitXs, hitYs, hitWall, impactX, impactY);
    }
}
