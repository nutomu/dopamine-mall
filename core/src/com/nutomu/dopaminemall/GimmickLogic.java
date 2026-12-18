package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * フロアギミック・ショッピングカート・視線（LOS）判定の純粋ロジック（Issue #99）。
 * {@link MallScreen} から OpenGL 非依存の判定・計算を切り出し、単体テストと GWT 互換性を保つ。
 */
final class GimmickLogic {

    /** ランダムワープ先探索の最大試行回数。 */
    static final int RANDOM_WARP_MAX_TRIES = 200;

    private GimmickLogic() {
    }

    /** 指定座標を占有している敵を返す（巨大ボスの複数マス占有に対応）。 */
    static Enemy enemyAt(List<Enemy> enemies, int x, int y) {
        if (enemies == null) {
            return null;
        }
        for (Enemy e : enemies) {
            if (e.occupies(x, y)) {
                return e;
            }
        }
        return null;
    }

    /** 敵の体の下にあるギミック一覧（巨大ボスは複数マス分、重複なし）。 */
    static List<Floor.Gimmick> gimmicksUnder(Floor floor, Enemy e) {
        List<Floor.Gimmick> result = new ArrayList<Floor.Gimmick>();
        if (floor == null || e == null) {
            return result;
        }
        for (int dy = 0; dy < e.tileHeight(); dy++) {
            for (int dx = 0; dx < e.tileWidth(); dx++) {
                Floor.Gimmick g = floor.gimmickAt(e.x + dx, e.y + dy);
                if (g != null && !result.contains(g)) {
                    result.add(g);
                }
            }
        }
        return result;
    }

    /** 敵の体のどれかのマスが滑る床か（清掃員は滑らない）。 */
    static boolean enemyOnSlippery(Floor floor, Enemy e) {
        if (floor == null || e == null || e.kind == Enemy.Kind.CLEANER) {
            return false;
        }
        for (int dy = 0; dy < e.tileHeight(); dy++) {
            for (int dx = 0; dx < e.tileWidth(); dx++) {
                if (floor.inBounds(e.x + dx, e.y + dy)
                        && floor.slippery[e.x + dx][e.y + dy]) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * ランダムワープの飛び先を選ぶ（2026-12-13決定）。
     * 同じフロアの歩行可能タイルからランダムに選び、ボス部屋は除外
     * （モンスターハウスへは飛んでよい）。階段・ギミック・敵・カート・預けNPC・主人公の
     * いるタイルも除く。見つからなければ null。
     */
    static int[] randomWarpDestination(Floor floor, int playerX, int playerY,
                                       List<Enemy> enemies,
                                       DepositNpc depositNpcs,
                                       Random rng) {
        if (floor == null || rng == null || floor.w <= 2 || floor.h <= 2) {
            return null;
        }
        for (int tries = 0; tries < RANDOM_WARP_MAX_TRIES; tries++) {
            int x = 1 + rng.nextInt(floor.w - 2);
            int y = 1 + rng.nextInt(floor.h - 2);
            if (!floor.isWalkable(x, y) || floor.isInBossRoom(x, y)) {
                continue;
            }
            if ((x == floor.escX && y == floor.escY)
                    || (x == floor.stairX && y == floor.stairY)) {
                continue;
            }
            if (floor.gimmickAt(x, y) != null
                    || enemyAt(enemies, x, y) != null
                    || floor.cartAt(x, y) != null
                    || (depositNpcs != null && depositNpcs.npcAt(x, y) != null)) {
                continue;
            }
            if (x == playerX && y == playerY) {
                continue;
            }
            return new int[]{x, y};
        }
        return null;
    }

    /** 回復床1ターンあたりの回復量を計算する（最低1）。 */
    static int healFloorAmount(int maxHp, double fractionPerTurn) {
        return Math.max(1, (int) Math.round(maxHp * fractionPerTurn));
    }

    /**
     * 回復床に乗っている敵全員のHPを回復する。
     *
     * @return 実際にHPが回復した敵の体数
     */
    static int applyHealFloorToEnemies(Floor floor, List<Enemy> enemies,
                                       double fractionPerTurn) {
        if (floor == null || enemies == null) {
            return 0;
        }
        int healedCount = 0;
        for (Enemy e : enemies) {
            boolean onHeal = false;
            for (Floor.Gimmick eg : gimmicksUnder(floor, e)) {
                if (eg.kind == Floor.GimmickKind.HEAL) {
                    onHeal = true;
                }
            }
            if (onHeal && e.hp < e.maxHp) {
                int heal = healFloorAmount(e.maxHp, fractionPerTurn);
                e.hp = Math.min(e.maxHp, e.hp + heal);
                healedCount++;
            }
        }
        return healedCount;
    }

    /**
     * ショッピングカートが指定方向へ1マス進めるかを判定する（2026-12-15決定）。
     * 壁・家具・階段・他のカート・主人公・ボス部屋・預けNPCの手前で止まる。
     */
    static boolean canPushCart(Floor floor, Floor.Cart cart, int dx, int dy,
                               int playerX, int playerY,
                               DepositNpc depositNpcs) {
        if (floor == null || cart == null) {
            return false;
        }
        int nx = cart.x + dx;
        int ny = cart.y + dy;
        if (!floor.inBounds(nx, ny)
                || floor.tiles[nx][ny] != Floor.Tile.FLOOR
                || (nx == playerX && ny == playerY)
                || floor.isInBossRoom(nx, ny)
                || (depositNpcs != null && depositNpcs.npcAt(nx, ny) != null)) {
            return false;
        }
        Floor.Cart other = floor.cartAt(nx, ny);
        return other == null || other == cart;
    }

    /**
     * 2点間の視線が壁・家具に遮られていないか判定する。
     * ブレゼンハムの直線で中間のタイルを調べる。始点・終点は調べない。
     * 敵やプレイヤーのいるマスは遮らない（ゆるめの仮仕様）。
     */
    static boolean hasLineOfSight(Floor floor, int x0, int y0, int x1, int y1) {
        if (floor == null) {
            return false;
        }
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;
        while (x != x1 || y != y1) {
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
            if ((x != x1 || y != y1) && !floor.isWalkable(x, y)) {
                return false;
            }
        }
        return true;
    }
}
