package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * フロアタイプに応じたフロア生成。
 * 5種類のフロアタイプ（テナント／スーパー／ゲームセンター／フードコート／イベント）を、
 * それぞれのレイアウトのルールで生成する。
 */
public class FloorGenerator {

    /**
     * 階数からフロアタイプを選ぶ。階数で候補を絞ってランダム。
     * フロアタイプは3種類（Q15決定）。ゲームセンター・フードコートは
     * フロアタイプではなく施設（部屋）として配置される。
     * - イベントフロアはどの階でも稀（8%）に出現する。
     * - 1〜2階：テナント／スーパー中心。
     * - 3階以上：テナント／スーパー均等寄り。
     */
    public static FloorType selectType(int floorNumber, Random random) {
        if (random.nextDouble() < 0.08) {
            return FloorType.EVENT;
        }
        double r = random.nextDouble();
        if (floorNumber <= 2) {
            return r < 0.55 ? FloorType.TENANT : FloorType.SUPERMARKET;
        } else {
            return r < 0.5 ? FloorType.TENANT : FloorType.SUPERMARKET;
        }
    }

    /** 1試行のシードを混ぜるための黄金比定数（試行ごとに別のシードにするため）。 */
    private static final long ATTEMPT_SEED_MIX = 0x9E3779B97F4A7C5L;

    /**
     * マスターシードと階数から、その階の生成シードを決める
     * （マスターシード方式、2026-12-13決定）。
     * 階数が1つ違うだけでシードが大きく変わるよう黄金比定数を掛ける
     * （連続したシードを Random に渡すと最初の小さい範囲の抽選が偏るため）。
     * 同じマスターシード・同じ階数なら常に同じシードを返し、
     * 同じ階に戻ると同じマップ・同じ敵／アイテム配置になる。
     */
    public static long floorSeed(long masterSeed, int floorNumber) {
        return masterSeed + (long) floorNumber * ATTEMPT_SEED_MIX;
    }

    /**
     * ボスの強さの揺らぎ倍率（0.95〜1.05、HP・攻撃に同じ倍率）。
     * フロアシード（マスターシード派生）から決定的に決めるため、
     * 同じ世界線の同じボスは常時同じ強さになる。
     * 範囲±5%はシミュレーション調整前提の出発点（2026-12-13決定）。
     */
    public static double bossFluctuation(long floorSeed) {
        return 0.95 + 0.10 * new Random(floorSeed ^ 0xB0555EEDL).nextDouble();
    }

    /** 指定した階数のフロアを生成する。到達可能性を検証し、ダメなら生成し直す。 */
    public static Floor generate(int floorNumber) {
        return generate(floorNumber, new Random().nextLong());
    }

    /**
     * 指定したシードでフロアを生成する（再現用）。
     * 試行ごとにシードを混ぜるので、生成し直しても同じ試行回数で同じフロアになる。
     * 採用された試行のシードを floor.seed に入れる。敵・アイテムの配置も
     * floor.seed から派生するため、seed が同じなら同じフロアが再現される。
     */
    public static Floor generate(int floorNumber, long seed) {
        Floor last = null;
        for (int attempt = 0; attempt < 50; attempt++) {
            long attemptSeed = seed + attempt * ATTEMPT_SEED_MIX;
            Floor floor = generateOnce(floorNumber, attemptSeed);
            floor.seed = attemptSeed;
            last = floor;
            if (isPlayable(floor)) {
                return floor;
            }
        }
        return last;
    }

    /**
     * フロアが遊べるかどうかの検証。スタート地点から両方の階段に到達でき、
     * 歩行可能タイルのすべてに到達できること。
     * （95%基準では入口を棚に塞がれた部屋がすり抜けていた。Issue #1）
     */
    private static boolean isPlayable(Floor floor) {
        int[][] dist = floor.distancesFrom(floor.startX, floor.startY);
        if (dist[floor.escX][floor.escY] < 0) {
            return false;
        }
        if (dist[floor.stairX][floor.stairY] < 0) {
            return false;
        }
        int walkable = 0;
        int reachable = 0;
        for (int x = 0; x < floor.w; x++) {
            for (int y = 0; y < floor.h; y++) {
                if (floor.tiles[x][y].isWalkable()) {
                    walkable++;
                    if (dist[x][y] >= 0) {
                        reachable++;
                    }
                }
            }
        }
        return walkable > 0 && reachable == walkable;
    }

    private static Floor generateOnce(int floorNumber, long seed) {
        Random random = new Random(seed);
        FloorType type = selectType(floorNumber, random);
        Floor floor;
        switch (type) {
            case SUPERMARKET:
                floor = buildSupermarket(random);
                break;
            case EVENT:
                floor = buildEvent(random);
                break;
            case TENANT:
            default:
                floor = buildTenant(random);
                break;
        }
        int[] start = floor.nearestWalkable(2, 2);
        floor.startX = start[0];
        floor.startY = start[1];
        placeStairs(floor, random);
        placeFacilities(floor, seed);
        return floor;
    }

    private static void borderWalls(Floor f) {
        for (int x = 0; x < f.w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][f.h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < f.h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[f.w - 1][y] = Floor.Tile.WALL;
        }
    }

    // ---- テナントフロア：部屋＝テナント区画、通路＝モール通路 ----

    private static Floor buildTenant(Random random) {
        int w = 40;
        int h = 30;
        Floor f = new Floor(FloorType.TENANT, w, h);
        borderWalls(f);
        int roomW = 8;
        int roomH = 7;
        int gapX = 2;
        int gapY = 3;
        for (int rx = 1; rx + roomW <= w - 1; rx += roomW + gapX) {
            for (int ry = 1; ry + roomH <= h - 1; ry += roomH + gapY) {
                buildRoom(f, rx, ry, rx + roomW - 1, ry + roomH - 1, random);
            }
        }
        return f;
    }

    /** テナント区画を1部屋作る。壁で囲み、通路側に1〜2か所の入口を開け、中に棚を置く。 */
    private static void buildRoom(Floor f, int x0, int y0, int x1, int y1, Random random) {
        // 部屋として登録する（未入室の間は暗く表示し、中身を見せない。
        // 2026-12-13決定）。ドアのタイルは後で roomId を -1 に戻す。
        f.addRoom(x0, y0, x1, y1);
        for (int x = x0; x <= x1; x++) {
            f.tiles[x][y0] = Floor.Tile.WALL;
            f.tiles[x][y1] = Floor.Tile.WALL;
        }
        for (int y = y0; y <= y1; y++) {
            f.tiles[x0][y] = Floor.Tile.WALL;
            f.tiles[x1][y] = Floor.Tile.WALL;
        }
        // ドア：ランダムな辺に1〜2か所。ただし外壁に面した辺には開けない
        // （外壁側にドアを開けると部屋が密閉されてしまうため）。
        List<Integer> edges = new ArrayList<Integer>();
        if (y0 > 1) {
            edges.add(0); // 下辺：下の通路に開く
        }
        if (y1 < f.h - 2) {
            edges.add(1); // 上辺：上の通路に開く
        }
        if (x0 > 1) {
            edges.add(2); // 左辺：左の通路に開く
        }
        if (x1 < f.w - 2) {
            edges.add(3); // 右辺：右の通路に開く
        }
        List<int[]> doors = new ArrayList<int[]>();
        int doorCount = 1 + random.nextInt(2);
        for (int i = 0; i < doorCount; i++) {
            int edge = edges.get(random.nextInt(edges.size()));
            int dx;
            int dy;
            if (edge == 0) {
                dx = x0 + 1 + random.nextInt(x1 - x0 - 1);
                dy = y0;
            } else if (edge == 1) {
                dx = x0 + 1 + random.nextInt(x1 - x0 - 1);
                dy = y1;
            } else if (edge == 2) {
                dx = x0;
                dy = y0 + 1 + random.nextInt(y1 - y0 - 1);
            } else {
                dx = x1;
                dy = y0 + 1 + random.nextInt(y1 - y0 - 1);
            }
            f.tiles[dx][dy] = Floor.Tile.FLOOR;
            // ドアは廊下側のタイルとして扱う（入口は見えるが、部屋の中は
            // 入るまで暗いまま）。
            f.roomId[dx][dy] = -1;
            // タスク44：ドアの位置を記録する（描画で目立たせるため）。
            f.doors[dx][dy] = true;
            doors.add(new int[]{dx, dy});
        }
        int shelfCount = 1 + random.nextInt(2);
        for (int i = 0; i < shelfCount; i++) {
            int sx = x0 + 1 + random.nextInt(x1 - x0 - 1);
            // 棚は北側の壁際にだけ置く（正面の画像しかないため。南を向いて部屋の中に向く）。
            int sy = y0 + 1;
            if (f.tiles[sx][sy] != Floor.Tile.FLOOR) {
                continue;
            }
            // 棚は2マス組になることがある。組の全マスがドアに隣接しないこと
            // （2マス目だけがドアの真内側を塞いで部屋が密閉される事故があった。
            // Issue #1）。
            int[][] pair;
            if (random.nextBoolean() && sx + 1 <= x1 - 1 && f.tiles[sx + 1][sy] == Floor.Tile.FLOOR) {
                pair = new int[][]{{sx, sy}, {sx + 1, sy}};
            } else if (sy + 1 <= y1 - 1 && f.tiles[sx][sy + 1] == Floor.Tile.FLOOR) {
                pair = new int[][]{{sx, sy}, {sx, sy + 1}};
            } else {
                pair = new int[][]{{sx, sy}};
            }
            boolean nearDoor = false;
            for (int[] t : pair) {
                for (int[] d : doors) {
                    if (Math.abs(d[0] - t[0]) + Math.abs(d[1] - t[1]) <= 1) {
                        nearDoor = true;
                        break;
                    }
                }
            }
            if (nearDoor) {
                continue;
            }
            for (int[] t : pair) {
                f.tiles[t[0]][t[1]] = Floor.Tile.SHELF;
            }
        }
    }

    // ---- スーパーフロア：陳列棚の列で通路が格子状 ----

    private static Floor buildSupermarket(Random random) {
        int w = 44;
        int h = 30;
        Floor f = new Floor(FloorType.SUPERMARKET, w, h);
        borderWalls(f);
        for (int y = 6; y <= h - 6; y += 4) {
            for (int x = 3; x <= w - 4; x++) {
                if ((x - 3) % 6 < 4) {
                    f.tiles[x][y] = Floor.Tile.SHELF;
                }
            }
        }
        // 生鮮コーナー：上部（北側）にカウンターを並べる。
        // 北側の壁際に置くことで正面が南（売り場側）を向く。y=h-3 は南側で向きが逆だったため修正。
        for (int x = 4; x <= w - 5; x++) {
            if ((x - 4) % 7 < 4) {
                f.tiles[x][1] = Floor.Tile.COUNTER;
            }
        }
        return f;
    }

    // ---- イベントフロア：何もない広い部屋、またはステージ＋観客席 ----

    private static Floor buildEvent(Random random) {
        int w = 44;
        int h = 32;
        Floor f = new Floor(FloorType.EVENT, w, h);
        borderWalls(f);
        if (random.nextBoolean()) {
            int cx = w / 2;
            for (int x = cx - 6; x <= cx + 5; x++) {
                for (int y = h - 6; y <= h - 4; y++) {
                    f.tiles[x][y] = Floor.Tile.STAGE;
                }
            }
            for (int row = 0; row < 3; row++) {
                int y = h - 9 - row * 2;
                // 第3段階（マルチタイル、2026-11-30）：ベンチは2タイル幅の
                // 長椅子にする。2タイル分を並べると、1タイルずつの描画でも
                // 長椅子に見える（タイル単位に切り分ける方式）。ベンチ5脚、
                // 各2タイル、間は1タイル空ける。
                for (int bx = 0; bx < 5; bx++) {
                    int x = cx - 7 + bx * 3;
                    f.tiles[x][y] = Floor.Tile.SEAT;
                    f.tiles[x + 1][y] = Floor.Tile.SEAT;
                }
            }
        }
        return f;
    }

    // ---- 敵の配置（M3）：スタート地点の近く（3マス以内）には配置しない ----
    // ボスフロア（Q14・Q19決定の12階）にボス1体、フロアごとに10%でモンスターハウスを追加。

    /**
     * フロアに敵を配置する。数は階数に応じて増やす（1階で4〜6体）。
     * スタート地点の近く（3マス以内）や階段の上には配置しない。
     * ボスフロア（Q14・Q19決定の12階）にはその階のボスを1体追加する。
     * 10%の確率でモンスターハウス（ランダムな場所に敵6〜10体）を作る。
     */
    public static List<Enemy> spawnEnemies(Floor floor, int floorNumber) {
        // floor.seed から派生させる（同じ seed なら同じ配置が再現される）。
        Random random = new Random(floor.seed + 1);
        List<Enemy> enemies = new ArrayList<Enemy>();
        // モンスターハウスを先に決める（通常の敵がその範囲に入らないようにするため）。
        // 10%の確率で、ランダムな場所に敵6〜10体を詰め込む。
        if (random.nextDouble() < 0.10) {
            spawnMonsterHouse(floor, floorNumber, enemies, random);
        }
        int houseCount = enemies.size();
        // 通常の敵の数：階数によらないランダムな密度（4〜6体）。
        // 旧式は 4 + (階数-1) + 0〜2 で、89Fでは92〜94体になっていた。
        // 密度は階数でほとんど変わらない（Q16・2026-12-03決定）。
        int count = 4 + random.nextInt(3);
        int tries = 0;
        while (enemies.size() < houseCount + count && tries < 500) {
            tries++;
            int[] pos = randomFreeTile(floor, enemies, random);
            if (pos == null) {
                break;
            }
            enemies.add(Enemy.spawnMob(Enemy.pickKind(floorNumber, random), pos[0], pos[1], floorNumber, random));
        }
        // ボスフロア：その階のボスを1体配置する（Q14・Q19決定のボス階）。
        if (Enemy.isBossFloor(floorNumber)) {
            int[] pos = randomFreeTile(floor, enemies, random);
            if (pos != null) {
                enemies.add(new Enemy(Enemy.bossKind(floorNumber), pos[0], pos[1],
                        floorNumber, Enemy.bossRank(floorNumber), false,
                        bossFluctuation(floor.seed)));
            }
        }
        return enemies;
    }

    /**
     * 配置条件を満たすランダムな歩行可能タイルを1つ選ぶ。
     * スタート地点の近く（3マス以内）・階段の上・他の敵の位置・
     * モンスターハウスの範囲は避ける。見つからなければ null。
     */
    private static int[] randomFreeTile(Floor floor, List<Enemy> enemies, Random random) {
        for (int tries = 0; tries < 100; tries++) {
            int x = 1 + random.nextInt(floor.w - 2);
            int y = 1 + random.nextInt(floor.h - 2);
            if (!floor.isWalkable(x, y)) {
                continue;
            }
            if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= 3) {
                continue;
            }
            if ((x == floor.escX && y == floor.escY) || (x == floor.stairX && y == floor.stairY)) {
                continue;
            }
            if (floor.hasMonsterHouse && x >= floor.mhX0 && x <= floor.mhX1
                    && y >= floor.mhY0 && y <= floor.mhY1) {
                continue;
            }
            boolean occupied = false;
            for (Enemy e : enemies) {
                if (e.x == x && e.y == y) {
                    occupied = true;
                    break;
                }
            }
            if (occupied) {
                continue;
            }
            return new int[]{x, y};
        }
        return null;
    }


    /** モンスターハウスを作る。ランダムな場所を中心に5x5〜7x7の範囲を決め、敵を詰め込む。 */
    private static void spawnMonsterHouse(Floor floor, int floorNumber,
                                          List<Enemy> enemies, Random random) {
        int cx = 1 + random.nextInt(floor.w - 2);
        int cy = 1 + random.nextInt(floor.h - 2);
        int hw = 2 + random.nextInt(2); // 半幅2〜3（5x5〜7x7）
        int hh = 2 + random.nextInt(2);
        int x0 = Math.max(1, cx - hw);
        int x1 = Math.min(floor.w - 2, cx + hw);
        int y0 = Math.max(1, cy - hh);
        int y1 = Math.min(floor.h - 2, cy + hh);
        List<int[]> tiles = new ArrayList<int[]>();
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (!floor.isWalkable(x, y)) {
                    continue;
                }
                if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= 3) {
                    continue;
                }
                if ((x == floor.escX && y == floor.escY) || (x == floor.stairX && y == floor.stairY)) {
                    continue;
                }
                boolean occupied = false;
                for (Enemy e : enemies) {
                    if (e.x == x && e.y == y) {
                        occupied = true;
                        break;
                    }
                }
                if (!occupied) {
                    tiles.add(new int[]{x, y});
                }
            }
        }
        if (tiles.size() < 3) {
            return;
        }
        int count = Math.min(tiles.size(), 6 + random.nextInt(5));
        for (int i = 0; i < count; i++) {
            int[] pos = tiles.remove(random.nextInt(tiles.size()));
            enemies.add(Enemy.spawnMob(Enemy.pickKind(floorNumber, random), pos[0], pos[1], floorNumber, random));
        }
        floor.hasMonsterHouse = true;
        floor.mhX0 = x0;
        floor.mhY0 = y0;
        floor.mhX1 = x1;
        floor.mhY1 = y1;
    }

    // ---- アイテムの配置（M4）：スタート地点の近く（3マス以内）や階段の上には配置しない ----

    /**
     * フロアにアイテムを配置する。数は階数によらないランダムな密度（4〜6個）。
     * 旧式は 4 + (階数-1) + 0〜2 で、89Fでは約92個になっていた（Q16・2026-12-03決定）。
     * スタート地点の近く（3マス以内）や階段の上には配置しない。
     * アイテム同士・敵との重なりなし。
     */
    public static List<Item> spawnItems(Floor floor, int floorNumber, List<Enemy> enemies) {
        // floor.seed から派生させる（同じ seed なら同じ配置が再現される）。
        Random random = new Random(floor.seed + 2);
        List<Item> items = new ArrayList<Item>();
        // アイテムの数：階数によらないランダムな密度（4〜6個）。
        int count = 4 + random.nextInt(3);
        int tries = 0;
        while (items.size() < count && tries < 500) {
            tries++;
            int x = 1 + random.nextInt(floor.w - 2);
            int y = 1 + random.nextInt(floor.h - 2);
            if (!floor.isWalkable(x, y)) {
                continue;
            }
            if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= 3) {
                continue;
            }
            if ((x == floor.escX && y == floor.escY) || (x == floor.stairX && y == floor.stairY)) {
                continue;
            }
            boolean occupied = false;
            for (Enemy e : enemies) {
                if (e.x == x && e.y == y) {
                    occupied = true;
                    break;
                }
            }
            if (occupied) {
                continue;
            }
            for (Item it : items) {
                if (it.x == x && it.y == y) {
                    occupied = true;
                    break;
                }
            }
            if (occupied) {
                continue;
            }
            items.add(new Item(Item.pickKind(random, floorNumber), x, y));
        }
        return items;
    }

    private static void placeStairs(Floor f, Random random) {
        int[][] dist = f.distancesFrom(f.startX, f.startY);
        int maxDist = 0;
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                if (dist[x][y] > maxDist) {
                    maxDist = dist[x][y];
                }
            }
        }
        int[] esc = farthestTile(f, dist, maxDist, -1, -1, random);
        f.escX = esc[0];
        f.escY = esc[1];
        f.tiles[esc[0]][esc[1]] = Floor.Tile.ESCALATOR;
        int[] st = farthestTile(f, dist, maxDist, esc[0], esc[1], random);
        f.stairX = st[0];
        f.stairY = st[1];
        f.tiles[st[0]][st[1]] = Floor.Tile.STAIRS;
    }

    /**
     * 距離が最大の70%以上の到達可能タイルの中から、avoid から最も遠いものを選ぶ。
     * avoid が (-1, -1) のときはスタートから最も遠いタイルを選ぶ。
     */
    private static int[] farthestTile(Floor f, int[][] dist, int maxDist,
                                      int avoidX, int avoidY, Random random) {
        // フォールバックはスタート地点（必ず歩行可能）。
        int bestX = f.startX;
        int bestY = f.startY;
        int bestScore = -1;
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                if (dist[x][y] < maxDist * 0.7) {
                    continue;
                }
                if (x == avoidX && y == avoidY) {
                    continue;
                }
                int dAvoid = (avoidX < 0) ? 0 : Math.abs(x - avoidX) + Math.abs(y - avoidY);
                int score = dAvoid * 100 + dist[x][y] + random.nextInt(10);
                if (score > bestScore) {
                    bestScore = score;
                    bestX = x;
                    bestY = y;
                }
            }
        }
        return new int[]{bestX, bestY};
    }

    // ---- 施設の配置（Q15決定：毎階1〜2施設をランダムで） ----

    /**
     * 施設を配置する。6施設（案内所・トイレ・フードコート・ゲームセンター・
     * 倉庫・警備室）から重複なしで1〜2個選び、空いている床の範囲に部屋として置く。
     * seed に黄金比定数を掛けて混ぜた Random（+3）を使うので、同じ seed なら
     * 同じ配置が再現される。連番シードをそのまま使うと最初の nextInt(2) が
     * 偏るため、掛け算で拡散する（generate() の試行シードと同じ手法）。
     * 施設の振る舞いは MallScreen 側（案内所の階段案内など）。ここでは配置のみ。
     */
    private static void placeFacilities(Floor floor, long seed) {
        Random random = new Random(seed * ATTEMPT_SEED_MIX + 3);
        int count = 1 + random.nextInt(2);
        List<Facility> kinds = new ArrayList<Facility>();
        for (Facility k : Facility.values()) {
            kinds.add(k);
        }
        Collections.shuffle(kinds, random);
        for (int i = 0; i < count; i++) {
            placeFacility(floor, kinds.get(i), random);
        }
    }

    /**
     * 施設1つを空いている床の範囲に置く。置ける場所が見つからなければ置かない。
     * 部屋の広さは幅4〜6・高さ3〜5。範囲内はすべて床で、スタート・階段・
     * エスカレーターから離れ、既存の施設と重ならないこと。家具は部屋の端に沿って置く
     * （中央の通路を空ける）。フードコートはテーブルの隣に椅子も置く。
     */
    private static void placeFacility(Floor floor, Facility kind, Random random) {
        for (int tries = 0; tries < 80; tries++) {
            int w = 4 + random.nextInt(3);
            int h = 3 + random.nextInt(3);
            int x0 = 1 + random.nextInt(floor.w - 2 - w);
            int y0 = 1 + random.nextInt(floor.h - 2 - h);
            int x1 = x0 + w - 1;
            int y1 = y0 + h - 1;
            boolean ok = true;
            for (int x = x0; x <= x1 && ok; x++) {
                for (int y = y0; y <= y1 && ok; y++) {
                    if (floor.tiles[x][y] != Floor.Tile.FLOOR || floor.doors[x][y]) {
                        // ドアのタイルに施設を重ねると家具で入口を塞ぎかねない。
                        ok = false;
                    }
                    if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= 3) {
                        ok = false;
                    }
                    if ((x == floor.escX && y == floor.escY)
                            || (x == floor.stairX && y == floor.stairY)) {
                        ok = false;
                    }
                }
            }
            if (!ok) {
                continue;
            }
            for (FacilityPlacement p : floor.facilities) {
                if (x0 <= p.x1 + 1 && x1 >= p.x0 - 1 && y0 <= p.y1 + 1 && y1 >= p.y0 - 1) {
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                continue;
            }
            // 家具を置く。向きのある家具（筐体・棚・カウンター）は正面の画像しかないため、
            // 部屋の北側の辺（y=y0）にだけ置く — 北側に置けば正面が部屋の中を向く。
            // テーブルは向きが気にならないので、部屋の端ならどこでも置く。
            // フードコートの椅子はテーブルの北側に置く（南向きに座ってテーブルに向く）。
            int furniture = kind.furnitureCount();
            for (int i = 0; i < furniture; i++) {
                int fx;
                int fy;
                if (kind.furnitureTile == Floor.Tile.TABLE) {
                    // テーブル：部屋の端に沿ってランダムに。
                    fx = x0 + random.nextInt(w);
                    fy = (random.nextBoolean() || h <= 3) ? y0 : y1;
                    if (random.nextBoolean()) {
                        fx = random.nextBoolean() ? x0 : x1;
                        fy = y0 + random.nextInt(h);
                    }
                } else {
                    // 向きのある家具：北側の辺にだけ置く。
                    fx = x0 + random.nextInt(w);
                    fy = y0;
                }
                if (floor.tiles[fx][fy] != Floor.Tile.FLOOR) {
                    continue;
                }
                floor.tiles[fx][fy] = kind.furnitureTile;
                // フードコート：テーブルの北側に椅子を置く。
                if (kind == Facility.FOOD_COURT) {
                    int sx = fx;
                    int sy = fy - 1;
                    if (sy >= y0 && floor.tiles[sx][sy] == Floor.Tile.FLOOR) {
                        floor.tiles[sx][sy] = Floor.Tile.SEAT;
                    }
                }
            }
            floor.facilities.add(new FacilityPlacement(kind, x0, y0, x1, y1));
            return;
        }
    }
}
