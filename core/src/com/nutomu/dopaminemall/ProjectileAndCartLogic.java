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

    /** カート押しシミュレーションの結果。 */
    static final class CartPushResult {
        final boolean moved;
        final int hitCount;
        final boolean spun;

        CartPushResult(boolean moved, int hitCount, boolean spun) {
            this.moved = moved;
            this.hitCount = hitCount;
            this.spun = spun;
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

        for (int step = 0; step < limit; step++) {
            if (!GimmickLogic.canPushCart(
                    floor, cart, dx, dy, playerX, playerY, depositNpcs)) {
                break;
            }
            int nx = cart.x + dx;
            int ny = cart.y + dy;
            cart.x = nx;
            cart.y = ny;
            moved = true;

            Enemy target = GimmickLogic.enemyAt(enemies, nx, ny);
            if (target != null && !hit.contains(target)) {
                hit.add(target);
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
        }
        return new CartPushResult(moved, hit.size(), spun);
    }
}
