package com.nutomu.dopaminemall;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 遠隔投擲（ダーツ・メダル・ボーリング玉等）およびショッピングカート転がし処理の純粋シミュレーションロジック（Issue #99 第2弾・Issue #284）。
 * {@link MallScreen} から OpenGL 非依存の軌道・衝突・回転床・停止位置・アニメーション計算を切り出し、
 * 単体テストと GWT Java 8 互換性を保つ。
 */
final class ProjectileAndCartLogic {

    /** 投擲・転がる系アイテムの軌道終了理由。 */
    enum ThrowStopReason {
        WALL,
        CART,
        /** ボス部屋の外から部屋内へ入る投擲が境界で遮断された（Issue #379）。 */
        BOSS_ROOM_BOUNDARY,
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

    /** 投擲シミュレーションの結果（軌道・命中地点・外れ時の落下マスを含む、Issue #284）。 */
    static final class ThrowResult {
        final ThrowStopReason stopReason;
        final boolean hitAny;
        final int stopX;
        final int stopY;
        final int spinCount;
        /** 外れた場合に床へドロップする歩行可能マス座標。 */
        final int dropX;
        final int dropY;
        /** 出発点から最後に通過した歩行可能マスまでのタイル経路。 */
        final int[] pathX;
        final int[] pathY;
        /** 命中したタイル座標一覧。 */
        final int[] hitXs;
        final int[] hitYs;

        ThrowResult(ThrowStopReason stopReason, boolean hitAny,
                    int stopX, int stopY, int spinCount) {
            this(stopReason, hitAny, stopX, stopY, spinCount,
                    stopX, stopY,
                    new int[]{stopX}, new int[]{stopY},
                    new int[0], new int[0]);
        }

        ThrowResult(ThrowStopReason stopReason, boolean hitAny,
                    int stopX, int stopY, int spinCount,
                    int dropX, int dropY,
                    int[] pathX, int[] pathY,
                    int[] hitXs, int[] hitYs) {
            this.stopReason = stopReason;
            this.hitAny = hitAny;
            this.stopX = stopX;
            this.stopY = stopY;
            this.spinCount = spinCount;
            this.dropX = dropX;
            this.dropY = dropY;
            this.pathX = pathX;
            this.pathY = pathY;
            this.hitXs = hitXs;
            this.hitYs = hitYs;
        }
    }

    /**
     * 投擲アイテム（主人公・敵共通）の飛行／転がりアニメーションと
     * 命中・壁衝突タイミングを管理する純粋ロジック（Issue #284）。
     * OpenGL 非依存で単体テスト可能。
     */
    static final class ThrowAnim {
        /** 1タイルあたりの飛行所要時間（秒）。テンポを損なわず軌道が追える速度（調整用定数）。 */
        static final float SECONDS_PER_TILE = 0.032f;
        /** 壁・カート衝突時に手前マスから衝突点まで進む追加時間倍率。 */
        static final float WALL_APPROACH_TILES = 0.45f;
        /** 壁・カート衝突後の跳ね返り余韻時間（秒）。 */
        static final float WALL_IMPACT_DURATION = 0.14f;
        /** 回転系・円盤系アイテムの回転速度（度/秒）。 */
        static final float SPIN_DEGREES_PER_SECOND = 720f;

        final Item.Kind kind;
        final int[] pathX;
        final int[] pathY;
        final int[] hitXs;
        final int[] hitYs;
        final ThrowStopReason stopReason;
        final int impactX;
        final int impactY;
        final boolean fromEnemy;

        private float elapsed = 0f;
        private int nextHitIdx = 0;
        private boolean wallImpactConsumed = false;
        private final float travelDuration;
        private final float totalDuration;

        ThrowAnim(Item.Kind kind, ThrowResult res, boolean fromEnemy) {
            this.kind = kind;
            this.pathX = res.pathX;
            this.pathY = res.pathY;
            this.hitXs = res.hitXs;
            this.hitYs = res.hitYs;
            this.stopReason = res.stopReason;
            this.impactX = res.stopX;
            this.impactY = res.stopY;
            this.fromEnemy = fromEnemy;
            int segments = Math.max(0, pathX.length - 1);
            boolean wallOrCart = isWallOrCartImpact();
            float baseTravel = segments * SECONDS_PER_TILE;
            if (wallOrCart) {
                baseTravel += WALL_APPROACH_TILES * SECONDS_PER_TILE;
            }
            this.travelDuration = baseTravel;
            this.totalDuration = baseTravel + (wallOrCart ? WALL_IMPACT_DURATION : 0f);
        }

        boolean isWallOrCartImpact() {
            return stopReason == ThrowStopReason.WALL
                    || stopReason == ThrowStopReason.CART
                    || stopReason == ThrowStopReason.BOSS_ROOM_BOUNDARY;
        }

        void update(float delta) {
            if (delta <= 0f) {
                return;
            }
            elapsed = Math.min(totalDuration, elapsed + Math.min(delta, 0.1f));
        }

        boolean isFinished() {
            return elapsed >= totalDuration;
        }

        float renderX() {
            return interpolateCoord(pathX, impactX);
        }

        float renderY() {
            return interpolateCoord(pathY, impactY);
        }

        private float interpolateCoord(int[] path, int imp) {
            if (path.length == 0) {
                return imp;
            }
            int segments = path.length - 1;
            float baseSegDuration = segments * SECONDS_PER_TILE;
            if (segments > 0 && elapsed < baseSegDuration) {
                float pos = elapsed / SECONDS_PER_TILE;
                int seg = Math.min(segments - 1, (int) pos);
                float t = pos - seg;
                return path[seg] + (path[seg + 1] - path[seg]) * t;
            }
            float end = path[segments];
            if (isWallOrCartImpact()) {
                float approachDuration = WALL_APPROACH_TILES * SECONDS_PER_TILE;
                if (elapsed < travelDuration && approachDuration > 0f) {
                    float t = Math.min(1f, (elapsed - baseSegDuration) / approachDuration);
                    return end + (imp - end) * (0.45f * t);
                }
                if (WALL_IMPACT_DURATION > 0f) {
                    float p = Math.min(1f, (elapsed - travelDuration) / WALL_IMPACT_DURATION);
                    // 壁・カートから少し跳ね返って手前マスへ戻る
                    return end + (imp - end) * (0.45f * (1f - p));
                }
            }
            return end;
        }

        /** 描画時の回転角度（度）。転がる系・メダル・球体は回転し、ダーツ等は進行方向を向く。 */
        float rotationDegrees() {
            if (kind.rolling || kind == Item.Kind.MEDAL
                    || kind == Item.Kind.MARBLE || kind == Item.Kind.GOLF_BALL) {
                return (elapsed * SPIN_DEGREES_PER_SECOND) % 360f;
            }
            int dx = 0;
            int dy = 0;
            int segments = pathX.length - 1;
            if (segments > 0) {
                int seg = Math.min(segments - 1, (int) (elapsed / SECONDS_PER_TILE));
                dx = pathX[seg + 1] - pathX[seg];
                dy = pathY[seg + 1] - pathY[seg];
            } else if (pathX.length > 0) {
                dx = impactX - pathX[0];
                dy = impactY - pathY[0];
            }
            if (dx == 0 && dy == 0) {
                return 0f;
            }
            // ゲーム論理座標はY下向き、LibGDX描画座標はY上向きのため -dy
            return (float) (Math.atan2(-dy, dx) * 180.0 / Math.PI);
        }

        /** 現フレームまでに通過した命中地点を取り出す。戻り値は新規発生件数。 */
        int consumeNewlyReachedHits(int[] outX, int[] outY) {
            int count = 0;
            int reachedStep = (pathX.length <= 1) ? 0
                    : Math.min(pathX.length - 1, (int) (elapsed / SECONDS_PER_TILE) + 1);
            while (nextHitIdx < hitXs.length && count < outX.length) {
                int hx = hitXs[nextHitIdx];
                int hy = hitYs[nextHitIdx];
                boolean reached = (elapsed >= travelDuration);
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

        /** 壁・カート衝突への到達時に1回だけ true を返す。 */
        boolean consumeWallImpactTriggered() {
            if (!isWallOrCartImpact() || wallImpactConsumed || elapsed < travelDuration) {
                return false;
            }
            wallImpactConsumed = true;
            return true;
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
     * 始点から終点が8方向（上下左右＋斜め45度）の直線上にある場合、単位方向ベクトル {dx, dy} を返す。
     * 同一点または直線上でない場合は null を返す（Issue #284）。
     */
    static int[] alignedEightDirection(int fromX, int fromY, int toX, int toY) {
        int dx = toX - fromX;
        int dy = toY - fromY;
        if (dx == 0 && dy == 0) {
            return null;
        }
        if (dx != 0 && dy != 0 && Math.abs(dx) != Math.abs(dy)) {
            return null;
        }
        return new int[]{Integer.signum(dx), Integer.signum(dy)};
    }

    /**
     * 始点から終点へ8方向直線で投擲可能か判定する（Issue #284）。
     * 距離が [minRange, maxRange] の範囲内であり、8方向直線上で、途中に歩行不可タイルがない場合のみ true。
     */
    static boolean canThrowStraightTo(Floor floor, int startX, int startY,
                                      int targetX, int targetY,
                                      int minRange, int maxRange) {
        return canThrowStraightTo(floor, startX, startY, targetX, targetY,
                minRange, maxRange, null, null);
    }

    /**
     * 始点から終点へ8方向直線で投擲可能か判定する（Issue #284 / #311）。
     * 距離が [minRange, maxRange] の範囲内であり、8方向直線上で、途中に歩行不可タイルがなく、
     * {@code enemies} が指定されている場合は途中のマスに {@code thrower} 以外の敵がいない場合のみ true。
     */
    static boolean canThrowStraightTo(Floor floor, int startX, int startY,
                                      int targetX, int targetY,
                                      int minRange, int maxRange,
                                      List<Enemy> enemies, Enemy thrower) {
        int[] dir = alignedEightDirection(startX, startY, targetX, targetY);
        if (dir == null) {
            return false;
        }
        int dist = Math.max(Math.abs(targetX - startX), Math.abs(targetY - startY));
        if (dist < minRange || dist > maxRange) {
            return false;
        }
        // ボス部屋境界（外→内・内→外とも）をまたぐ遠距離投擲を遮断する（Issue #395）。
        boolean startInBossRoom = floor.hasBossRoom && floor.isInBossRoom(startX, startY);
        int x = startX;
        int y = startY;
        for (int step = 1; step <= dist; step++) {
            x += dir[0];
            y += dir[1];
            if (!floor.isWalkable(x, y)) {
                return false;
            }
            if (floor.hasBossRoom && floor.isInBossRoom(x, y) != startInBossRoom) {
                return false;
            }
            if (step < dist && enemies != null) {
                Enemy blocker = GimmickLogic.enemyAt(enemies, x, y);
                if (blocker != null && blocker != thrower) {
                    return false;
                }
            }
        }
        return true;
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

    private static int[] trimArray(int[] src, int len) {
        int[] out = new int[len];
        for (int i = 0; i < len; i++) {
            out[i] = src[i];
        }
        return out;
    }

    /**
     * 遠隔投擲・転がる系アイテムの軌道と衝突をシミュレートする（2026-12-15決定・Issue #112・Issue #284）。
     * <ul>
     *   <li>壁・歩行不可タイルで停止（{@link ThrowStopReason#WALL}）。{@code dropX/dropY} は手前の歩行可能マス。</li>
     *   <li>ボス部屋外（入口タイル含む）から開始した投擲がボス部屋内へ入ろうとした場合、
     *       起動状態・投擲種別を問わず境界手前で停止する（{@link ThrowStopReason#BOSS_ROOM_BOUNDARY}、Issue #379）。</li>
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
        int maxSteps = Math.max(0, kind.throwRange);
        int[] rawPathX = new int[maxSteps + 1];
        int[] rawPathY = new int[maxSteps + 1];
        int pathLen = 0;
        rawPathX[pathLen] = startX;
        rawPathY[pathLen] = startY;
        pathLen++;
        int[] rawHitX = new int[Math.max(1, maxSteps)];
        int[] rawHitY = new int[Math.max(1, maxSteps)];
        int hitLen = 0;

        Set<Enemy> pierced = new HashSet<Enemy>();
        boolean hitAny = false;
        int spinCount = 0;
        boolean specialSingle = isSingleTargetSpecialThrow(kind);
        // ボス部屋外（入口タイル含む）からの投擲は、起動状態によらず部屋内へ入る境界手前で遮断する（Issue #379）。
        boolean startedOutsideBossRoom = floor.hasBossRoom && !floor.isInBossRoom(startX, startY);

        for (int step = 1; step <= maxSteps; step++) {
            int prevX = x;
            int prevY = y;
            x += dx;
            y += dy;
            if (!floor.isWalkable(x, y)) {
                return new ThrowResult(ThrowStopReason.WALL, hitAny, x, y, spinCount,
                        prevX, prevY,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            if (startedOutsideBossRoom && floor.isInBossRoom(x, y)) {
                return new ThrowResult(ThrowStopReason.BOSS_ROOM_BOUNDARY, hitAny, x, y, spinCount,
                        prevX, prevY,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            if (kind.rolling && floor.cartAt(x, y) != null) {
                return new ThrowResult(ThrowStopReason.CART, hitAny, x, y, spinCount,
                        prevX, prevY,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            rawPathX[pathLen] = x;
            rawPathY[pathLen] = y;
            pathLen++;

            Enemy target = GimmickLogic.enemyAt(enemies, x, y);
            if (target != null) {
                if (specialSingle) {
                    if (hitLen < rawHitX.length) {
                        rawHitX[hitLen] = x;
                        rawHitY[hitLen] = y;
                        hitLen++;
                    }
                    if (onHit != null) {
                        onHit.onHit(target, x, y);
                    }
                    return new ThrowResult(ThrowStopReason.HIT_STOP, true, x, y, spinCount,
                            x, y,
                            trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                            trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
                }
                if (!pierced.contains(target)) {
                    pierced.add(target);
                    hitAny = true;
                    if (hitLen < rawHitX.length) {
                        rawHitX[hitLen] = x;
                        rawHitY[hitLen] = y;
                        hitLen++;
                    }
                    if (onHit != null) {
                        onHit.onHit(target, x, y);
                    }
                }
                if (!kind.piercing) {
                    return new ThrowResult(ThrowStopReason.HIT_STOP, hitAny, x, y, spinCount,
                            x, y,
                            trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                            trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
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
        return new ThrowResult(ThrowStopReason.RANGE_END, hitAny, x, y, spinCount,
                x, y,
                trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
    }

    /**
     * 敵による遠隔投擲（ゲームセンター店員のメダル投げ等）を主人公と同じ直線判定でシミュレートする（Issue #284）。
     * <ul>
     *   <li>8方向の単位ベクトル (dx, dy) へ最大 {@code kind.throwRange} マス進める。</li>
     *   <li>壁・カートに当たった場合は手前マスを {@code dropX/dropY} として停止（外れ）。</li>
     *   <li>主人公マス {@code (targetX, targetY)} に到達すれば {@code hitAny = true} で停止。</li>
     *   <li>途中に他の敵がいる場合はそこで遮られて停止（{@code hitAny = false}、手前マスに落下）。</li>
     * </ul>
     */
    static ThrowResult simulateEnemyThrow(Floor floor, Item.Kind kind,
                                          Enemy thrower,
                                          int targetX, int targetY,
                                          int dx, int dy,
                                          List<Enemy> enemies, Random rng) {
        int startX = thrower.x;
        int startY = thrower.y;
        int x = startX;
        int y = startY;
        int maxSteps = Math.max(0, kind.throwRange);
        int[] rawPathX = new int[maxSteps + 1];
        int[] rawPathY = new int[maxSteps + 1];
        int pathLen = 0;
        rawPathX[pathLen] = startX;
        rawPathY[pathLen] = startY;
        pathLen++;
        int[] rawHitX = new int[1];
        int[] rawHitY = new int[1];
        int hitLen = 0;
        int spinCount = 0;
        // ボス部屋境界（外→内・内→外とも）をまたぐ投擲は境界手前で遮断する（Issue #395）。
        boolean startInBossRoom = floor.hasBossRoom && floor.isInBossRoom(startX, startY);

        for (int step = 1; step <= maxSteps; step++) {
            int prevX = x;
            int prevY = y;
            x += dx;
            y += dy;
            if (!floor.isWalkable(x, y)) {
                return new ThrowResult(ThrowStopReason.WALL, false, x, y, spinCount,
                        prevX, prevY,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            if (floor.hasBossRoom && floor.isInBossRoom(x, y) != startInBossRoom) {
                return new ThrowResult(ThrowStopReason.BOSS_ROOM_BOUNDARY, false, x, y, spinCount,
                        prevX, prevY,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            if (kind.rolling && floor.cartAt(x, y) != null) {
                return new ThrowResult(ThrowStopReason.CART, false, x, y, spinCount,
                        prevX, prevY,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            rawPathX[pathLen] = x;
            rawPathY[pathLen] = y;
            pathLen++;

            if (x == targetX && y == targetY) {
                rawHitX[0] = x;
                rawHitY[0] = y;
                hitLen = 1;
                return new ThrowResult(ThrowStopReason.HIT_STOP, true, x, y, spinCount,
                        x, y,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            Enemy blocker = GimmickLogic.enemyAt(enemies, x, y);
            if (blocker != null && blocker != thrower) {
                return new ThrowResult(ThrowStopReason.HIT_STOP, false, x, y, spinCount,
                        prevX, prevY,
                        trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                        trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
            }
            if (kind.rolling) {
                Floor.Gimmick g = floor.gimmickAt(x, y);
                if (g != null && g.kind == Floor.GimmickKind.SPIN) {
                    int[] nd = GameRules.spinTwistDirection(dx, dy, rng);
                    dx = nd[0];
                    dy = nd[1];
                    spinCount++;
                }
            }
        }
        return new ThrowResult(ThrowStopReason.RANGE_END, false, x, y, spinCount,
                x, y,
                trimArray(rawPathX, pathLen), trimArray(rawPathY, pathLen),
                trimArray(rawHitX, hitLen), trimArray(rawHitY, hitLen));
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
        int[] pathX = trimArray(rawPathX, pathLen);
        int[] pathY = trimArray(rawPathY, pathLen);
        int[] hitXs = trimArray(rawHitX, hitLen);
        int[] hitYs = trimArray(rawHitY, hitLen);
        return new CartPushResult(moved, hit.size(), spun,
                pathX, pathY, hitXs, hitYs, hitWall, impactX, impactY);
    }
}
