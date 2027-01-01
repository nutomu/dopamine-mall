package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * フロアギミック（地雷・スイッチ床・ワープ・回復床・滑る床）・ショッピングカート・視線（LOS）判定の純粋ロジック（Issue #99）。
 * {@link MallScreen} から OpenGL 非依存の判定・計算を切り出し、単体テストと GWT 互換性を保つ。
 */
final class GimmickLogic {

    /** ランダムワープ先探索の最大試行回数。 */
    static final int RANDOM_WARP_MAX_TRIES = 200;
    /** スイッチ床の決定的乱数シード用ソルト（"SWITCH" の ASCII 値）。 */
    static final long SWITCH_SEED_SALT = 0x535749544348L;

    private GimmickLogic() {
    }

    /** ボス部屋入口ドア・奥扉タイルか（封鎖・施錠状態によらず常時 true）。 */
    static boolean isBossDoorTile(Floor floor, int x, int y) {
        return (floor.hasBossRoom && x == floor.bossDoorX && y == floor.bossDoorY)
                || (floor.hasBossExitRoom && x == floor.bossExitDoorX && y == floor.bossExitDoorY);
    }

    /** 2点間のチェビシェフ距離（8方向移動での最小歩数）。 */
    static int chebyshev(int x0, int y0, int x1, int y1) {
        return Math.max(Math.abs(x0 - x1), Math.abs(y0 - y1));
    }

    /** 指定座標にあるアイテムを返す（なければ null）。 */
    static Item itemAt(List<Item> items, int x, int y) {
        if (items == null) {
            return null;
        }
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it.x == x && it.y == y) {
                return it;
            }
        }
        return null;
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
        if (floor == null || e == null || e.kind.isSlipperyImmune()) {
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
     * 地雷爆発のダメージを計算する（2026-12-13決定：±1/8 の揺らぎ、最低1）。
     */
    static int calcMineDamage(int mineDamageBase, int floorNumber, Random rng) {
        return Math.max(1, (int) Math.round(
                (mineDamageBase + floorNumber / 2)
                        * (0.875 + 0.25 * rng.nextDouble())));
    }

    /**
     * 地雷爆発範囲（周囲8マス含む）に入った敵の最大部位倍率を返す。
     * 巨大ボスは爆発範囲に入った部位の中で一番効く倍率を使う（無敵部位のみなら 0）。
     */
    static double minePartMultiplier(Enemy e, int mineX, int mineY) {
        if (e == null) {
            return 0;
        }
        double partMult = 0;
        for (int dy = 0; dy < e.tileHeight(); dy++) {
            for (int dx = 0; dx < e.tileWidth(); dx++) {
                if (chebyshev(e.x + dx, e.y + dy, mineX, mineY) <= 1) {
                    partMult = Math.max(partMult, Enemy.partDamageMultiplier(
                            e.partAt(e.x + dx, e.y + dy)));
                }
            }
        }
        return partMult;
    }

    /**
     * スイッチ床のイベント抽選用決定的乱数を生成する（2026-12-14決定）。
     * 同じ世界線（masterSeed）の同じ階・同じ座標のスイッチは常に同じ乱数列になる。
     */
    static Random switchFloorRng(long masterSeed, long floorSeed,
                                 int floorNumber, int x, int y) {
        return new Random(masterSeed ^ floorSeed
                ^ SWITCH_SEED_SALT
                ^ ((long) floorNumber << 48)
                ^ ((long) x << 16) ^ (long) y);
    }

    /**
     * スイッチ床のアイテム出現先：主人公の周囲8マスの空きタイルから決定的に1つ選ぶ。
     * なければ null（主人公の足元に落とす）。
     */
    static int[] switchItemTile(Floor floor, int playerX, int playerY,
                                List<Enemy> enemies, List<Item> items,
                                DepositNpc depositNpcs, Random random) {
        if (floor == null || random == null) {
            return null;
        }
        List<int[]> tiles = new ArrayList<int[]>();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int x = playerX + dx;
                int y = playerY + dy;
                if (!floor.isWalkable(x, y) || floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)) {
                    continue;
                }
                if (isBossDoorTile(floor, x, y)) {
                    continue;
                }
                if ((x == floor.escX && y == floor.escY)
                        || (x == floor.stairX && y == floor.stairY)) {
                    continue;
                }
                if (enemyAt(enemies, x, y) != null
                        || itemAt(items, x, y) != null
                        || floor.gimmickAt(x, y) != null
                        || floor.cartAt(x, y) != null
                        || (depositNpcs != null && depositNpcs.npcAt(x, y) != null)) {
                    continue;
                }
                tiles.add(new int[]{x, y});
            }
        }
        if (tiles.isEmpty()) {
            return null;
        }
        return tiles.get(random.nextInt(tiles.size()));
    }

    /**
     * スイッチ床モンスターハウスの対象矩形 {@code {x0, y0, x1, y1}} を算出する。
     * 部屋内ならその部屋全体、廊下なら主人公中心の 5×5（外壁除外）。
     */
    static int[] switchMonsterHouseBounds(Floor floor, int playerX, int playerY) {
        int room = floor.roomId[playerX][playerY];
        int x0 = Math.max(1, playerX - 2);
        int x1 = Math.min(floor.w - 2, playerX + 2);
        int y0 = Math.max(1, playerY - 2);
        int y1 = Math.min(floor.h - 2, playerY + 2);
        if (room >= 0) {
            x0 = floor.w;
            y0 = floor.h;
            x1 = -1;
            y1 = -1;
            for (int x = 0; x < floor.w; x++) {
                for (int y = 0; y < floor.h; y++) {
                    if (floor.roomId[x][y] == room) {
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                    }
                }
            }
        }
        return new int[]{x0, y0, x1, y1};
    }

    /**
     * スイッチ床モンスターハウスの敵出現候補タイル一覧を返す。
     * 主人公の隣接マス・ボス部屋・階段・既存エンティティ／ギミック／カート／預けNPCは除外する。
     */
    static List<int[]> switchMonsterHouseSpawnTiles(Floor floor,
                                                    int playerX, int playerY,
                                                    int[] bounds,
                                                    List<Enemy> enemies,
                                                    DepositNpc depositNpcs) {
        List<int[]> tiles = new ArrayList<int[]>();
        if (floor == null || bounds == null || bounds.length < 4) {
            return tiles;
        }
        int room = floor.roomId[playerX][playerY];
        for (int x = bounds[0]; x <= bounds[2]; x++) {
            for (int y = bounds[1]; y <= bounds[3]; y++) {
                if (!floor.isWalkable(x, y) || floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)) {
                    continue;
                }
                if (isBossDoorTile(floor, x, y)) {
                    continue;
                }
                if (room >= 0 && floor.roomId[x][y] != room) {
                    continue;
                }
                if (chebyshev(x, y, playerX, playerY) <= 1) {
                    continue;
                }
                if ((x == floor.escX && y == floor.escY)
                        || (x == floor.stairX && y == floor.stairY)) {
                    continue;
                }
                if (enemyAt(enemies, x, y) != null
                        || floor.gimmickAt(x, y) != null
                        || floor.cartAt(x, y) != null
                        || (depositNpcs != null && depositNpcs.npcAt(x, y) != null)) {
                    continue;
                }
                tiles.add(new int[]{x, y});
            }
        }
        return tiles;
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
            if (!floor.isWalkable(x, y) || floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)) {
                continue;
            }
            if ((floor.hasBossRoom && x == floor.bossDoorX && y == floor.bossDoorY)
                    || (floor.hasBossExitRoom && x == floor.bossExitDoorX && y == floor.bossExitDoorY)) {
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
                || floor.isBlockedByObject(nx, ny)
                || (nx == playerX && ny == playerY)
                || floor.isInBossRoom(nx, ny) || floor.isInBossExitRoom(nx, ny)
                || floor.isSealedBossDoor(nx, ny)
                || (floor.hasBossRoom && nx == floor.bossDoorX && ny == floor.bossDoorY)
                || (floor.hasBossExitRoom && nx == floor.bossExitDoorX && ny == floor.bossExitDoorY)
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
