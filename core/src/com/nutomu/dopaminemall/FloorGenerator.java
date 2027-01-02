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
    /** 序盤階（2〜3F）でのタイムセール発生率（Issue #152：12%）。 */
    private static final double NORMAL_FLOOR_EVENT_CHANCE = 0.12;
    /** 停電フロアが発生し始める最小階層（序盤1〜3Fを除外。Issue #266）。 */
    public static final int BLACKOUT_MIN_FLOOR = 4;
    /** 4F以降の通常階でのタイムセール発生率（8%。停電7%と合わせて総イベント率15%に抑制）。 */
    private static final double LATE_NORMAL_SALE_CHANCE = 0.08;
    /** 4F以降の通常階での停電フロア発生率（7%。Issue #266）。 */
    private static final double BLACKOUT_EVENT_CHANCE = 0.07;

    /**
     * フロアごとの特別イベントを決定論的に抽選する（Issue #152 / #266）。
     * 1F（導入階）およびボス階では競合防止のため {@link FloorEvent#NONE} とする。
     * 非ボスかつ 5 の倍数階では確定で {@link FloorEvent#SALE}。
     * それ以外の通常階では 2〜3F は 12% で {@link FloorEvent#SALE}、
     * 4F 以降は 8% で {@link FloorEvent#SALE}・7% で {@link FloorEvent#BLACKOUT}（計15%）を発生させる。
     */
    public static FloorEvent selectEvent(int floorNumber, long seed) {
        if (floorNumber <= 1 || Enemy.isBossFloor(floorNumber)) {
            return FloorEvent.NONE;
        }
        if (floorNumber % 5 == 0) {
            return FloorEvent.SALE;
        }
        Random eventRng = new Random(seed * 0x9E3779B97F4A7C15L ^ (floorNumber * 0x517CC1B727220A95L));
        double roll = eventRng.nextDouble();
        if (floorNumber < BLACKOUT_MIN_FLOOR) {
            return roll < NORMAL_FLOOR_EVENT_CHANCE ? FloorEvent.SALE : FloorEvent.NONE;
        }
        if (roll < LATE_NORMAL_SALE_CHANCE) {
            return FloorEvent.SALE;
        }
        if (roll < LATE_NORMAL_SALE_CHANCE + BLACKOUT_EVENT_CHANCE) {
            return FloorEvent.BLACKOUT;
        }
        return FloorEvent.NONE;
    }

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
        int[][] dist = floor.distancesFrom4Dir(floor.startX, floor.startY);
        // Issue #800: 奥の小部屋のエスカレーターは施錠中は到達できないのが正しい形。
        // その場合は「奥の扉がボス部屋内側に隣接し、エスカレーターが小部屋内にある」
        // ことを代わりに検証し、小部屋内タイルは到達可能性の対象から除く。
        if (floor.hasBossExitRoom) {
            if (!floor.isInBossExitRoom(floor.escX, floor.escY)
                    || floor.tiles[floor.escX][floor.escY] != Floor.Tile.ESCALATOR) {
                return false;
            }
            boolean doorTouchesBossRoom = false;
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : dirs) {
                if (floor.isInBossRoom(floor.bossExitDoorX + d[0],
                        floor.bossExitDoorY + d[1])) {
                    doorTouchesBossRoom = true;
                }
            }
            if (!doorTouchesBossRoom) {
                return false;
            }
        } else {
            if (dist[floor.escX][floor.escY] < 0) {
                return false;
            }
            if (dist[floor.stairX][floor.stairY] < 0) {
                return false;
            }
        }
        int walkable = 0;
        int reachable = 0;
        for (int x = 0; x < floor.w; x++) {
            for (int y = 0; y < floor.h; y++) {
                if (floor.isInBossExitRoom(x, y)) {
                    continue;
                }
                if (floor.isWalkable(x, y)) {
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
        int[] start = floor.nearestWalkableCommonArea(2, 2);
        floor.startX = start[0];
        floor.startY = start[1];
        // ボス部屋（2026-12-13決定）：ボスフロアには専用部屋を彫る。
        // 階段・施設・ギミック配置より先に彫り、それらが部屋の中に
        // 入らないようにする。入口は安全な準備空間で、ボスは出られない。
        if (Enemy.isBossFloor(floorNumber)) {
            carveBossRoom(floor, floorNumber, seed);
        }
        placeStairs(floor, floorNumber, random);
        placeFacilities(floor, seed);
        // スーパーの専用オブジェクト（エンドキャップ・冷蔵ケース・青果平台）は、
        // ボス部屋・階段・施設部屋の確定後に置くことで、それらを塞いだり
        // 上書きされたりしないようにする（ギミック・カートより先に置き、
        // そちらが占有マスを避けられるようにする）。
        if (floor.type == FloorType.SUPERMARKET) {
            decorateSupermarketObjects(floor, seed);
        }
        placeGimmicks(floor, floorNumber, seed);
        placeCarts(floor, seed);
        floor.event = selectEvent(floorNumber, seed);
        return floor;
    }

    // ---- ボス部屋（2026-12-13決定） ----
    // ボスフロアに専用部屋を彫る。ボスは部屋から出られず、入口の外は
    // 安全な準備空間になる（ボスは主人公が入室するまで動かない。
    // MallScreen 側）。部屋の中にはギミックを1つだけ置く
    // （placeGimmicks。下層は滑る床／吸着床／地雷／回復床／DP床、
    // 中層以上は2点ワープ（部屋内限定）が加わる。落とし穴・
    // 跳ね上げ床はボス部屋には置かない）。

    /** ボス部屋の外形（壁込み）の幅・高さ。内側は9x7。 */
    private static final int BOSS_ROOM_W = 11;
    private static final int BOSS_ROOM_H = 9;

    /**
     * ボス部屋を彫る。スタートから遠い候補を順に試し、入口ドアの外側が
     * 歩行可能で、彫った後も全ての歩行可能タイルに到達できる候補を採用する。
     * 候補が全てダメなら部屋なし（従来通りボスが通常配置になる）。
     * 位置・入口はフロアシード（マスターシード派生）から決定的に決まる。
     */
    private static void carveBossRoom(Floor floor, int floorNumber, long seed) {
        Random random = new Random(seed ^ 0xB0550001L);
        List<int[]> candidates = new ArrayList<int[]>();
        for (int x0 = 1; x0 + BOSS_ROOM_W <= floor.w - 1; x0++) {
            for (int y0 = 1; y0 + BOSS_ROOM_H <= floor.h - 1; y0++) {
                int cx = x0 + BOSS_ROOM_W / 2;
                int cy = y0 + BOSS_ROOM_H / 2;
                int dist = Math.abs(cx - floor.startX) + Math.abs(cy - floor.startY);
                candidates.add(new int[]{x0, y0, dist});
            }
        }
        Collections.shuffle(candidates, random);
        // スタートから遠い順に試す（ボス部屋は目的地らしく奥に置く）。
        // 距離のしきい値を段階的に下げて、置ける場所を探す。
        // Issue #800: 入口×奥扉の組み合わせ試行が増えるため、全体の試行数に
        // 上限を設けて生成時間を抑える（通常は上限前に見つかる。
        // 上限に達したら部屋なしフォールバックになる）。
        int[] attemptBudget = {2000};
        boolean[] tried = new boolean[candidates.size()];
        int[] minDists = {20, 15, 10, 0};
        for (int minDist : minDists) {
            for (int i = 0; i < candidates.size(); i++) {
                int[] cand = candidates.get(i);
                // 同じ位置を段階ごとに再試行せず、新しい位置へ予算を使う。
                if (tried[i] || cand[2] < minDist || attemptBudget[0] <= 0) {
                    continue;
                }
                tried[i] = true;
                if (tryCarveBossRoom(floor, floorNumber, cand[0], cand[1],
                        random, attemptBudget)) {
                    return;
                }
            }
        }
    }

    /**
     * 指定位置にボス部屋を彫れるか試す。彫れたら true（floor を変更する）。
     * Issue #800 案A：入口の反対側の壁に奥の扉を開け、その先に小部屋
     * （内側3x2、壁込み5x3）を生成時に確保する。入口は4辺ランダムのため、
     * doorCandidates の検証時に反対側へ小部屋分の境界マージン
     * （壁込みで外側3マス）が残っている候補だけを採用する。
     * 奥の小部屋を確保できない候補は採用せず、別の入口・位置を探す。
     * どの候補でも確保できなければ部屋なしとなり、出口は
     * {@link #placeStairs} の部屋なしフォールバック（1か所）になる。
     */
    private static boolean tryCarveBossRoom(Floor floor, int floorNumber,
            int x0, int y0, Random random, int[] attemptBudget) {
        int x1 = x0 + BOSS_ROOM_W - 1;
        int y1 = y0 + BOSS_ROOM_H - 1;
        // スタート地点を部屋（壁込み）で潰さない。
        if (floor.startX >= x0 && floor.startX <= x1
                && floor.startY >= y0 && floor.startY <= y1) {
            return false;
        }
        // 入口ドアの候補：4辺の角でない位置。外側が歩行可能なものだけ。
        List<int[]> doorCandidates = new ArrayList<int[]>();
        for (int x = x0 + 1; x <= x1 - 1; x++) {
            doorCandidates.add(new int[]{x, y0, x, y0 - 1}); // 北辺
            doorCandidates.add(new int[]{x, y1, x, y1 + 1}); // 南辺
        }
        for (int y = y0 + 1; y <= y1 - 1; y++) {
            doorCandidates.add(new int[]{x0, y, x0 - 1, y}); // 西辺
            doorCandidates.add(new int[]{x1, y, x1 + 1, y}); // 東辺
        }
        Collections.shuffle(doorCandidates, random);
        for (int[] door : doorCandidates) {
            int dx = door[0];
            int dy = door[1];
            int ox = door[2];
            int oy = door[3];
            if (!floor.isWalkable(ox, oy)) {
                continue;
            }
            if (Math.abs(ox - floor.startX) + Math.abs(oy - floor.startY) <= 3) {
                continue;
            }
            // 奥の扉＋小部屋の候補（入口の反対側）。境界マージンが
            // 足りない辺では候補自体が空になる。
            List<int[]> exitCandidates = bossExitCandidates(
                    floor, x0, y0, x1, y1, dx, dy);
            Collections.shuffle(exitCandidates, random);
            // 1つの入口につき奥扉候補は最大4つまで試す（生成時間対策）。
            int exitTries = Math.min(4, exitCandidates.size());
            for (int i = 0; i < exitTries; i++) {
                if (attemptBudget[0]-- <= 0) {
                    return false;
                }
                if (tryCarveBossRoomWithExit(floor, floorNumber, x0, y0, x1, y1,
                        dx, dy, ox, oy, exitCandidates.get(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 入口の反対側に置ける奥の扉＋小部屋の候補一覧を返す（Issue #800）。
     * 各候補は {奥扉x, 奥扉y, 小部屋内側x0, y0, x1, y1, 小部屋外形x0, y0, x1, y1}。
     * 小部屋は内側3x2・壁込み5x3で、ボス部屋の壁の外側3マスを使う。
     * 外形がマップ内側（外周壁の内側）に収まらず、またはスタート地点を
     * 潰す候補は除く。
     */
    private static List<int[]> bossExitCandidates(Floor floor,
            int x0, int y0, int x1, int y1, int dx, int dy) {
        List<int[]> candidates = new ArrayList<int[]>();
        if (dy == y0 || dy == y1) {
            // 入口が北辺／南辺：奥の扉は反対側の辺、小部屋はその外側。
            int exitY = dy == y0 ? y1 : y0;
            int dir = dy == y0 ? 1 : -1;
            int innerY0 = Math.min(exitY + dir, exitY + 2 * dir);
            int innerY1 = Math.max(exitY + dir, exitY + 2 * dir);
            int footY0 = Math.min(exitY + dir, exitY + 3 * dir);
            int footY1 = Math.max(exitY + dir, exitY + 3 * dir);
            if (footY0 < 1 || footY1 > floor.h - 2) {
                return candidates;
            }
            for (int ex = x0 + 2; ex <= x1 - 2; ex++) {
                candidates.add(new int[]{ex, exitY,
                        ex - 1, innerY0, ex + 1, innerY1,
                        ex - 2, footY0, ex + 2, footY1});
            }
        } else {
            // 入口が西辺／東辺：奥の扉は反対側の辺、小部屋はその外側。
            int exitX = dx == x0 ? x1 : x0;
            int dir = dx == x0 ? 1 : -1;
            int innerX0 = Math.min(exitX + dir, exitX + 2 * dir);
            int innerX1 = Math.max(exitX + dir, exitX + 2 * dir);
            int footX0 = Math.min(exitX + dir, exitX + 3 * dir);
            int footX1 = Math.max(exitX + dir, exitX + 3 * dir);
            if (footX0 < 1 || footX1 > floor.w - 2) {
                return candidates;
            }
            for (int ey = y0 + 2; ey <= y1 - 2; ey++) {
                candidates.add(new int[]{exitX, ey,
                        innerX0, ey - 1, innerX1, ey + 1,
                        footX0, ey - 2, footX1, ey + 2});
            }
        }
        // スタート地点を小部屋の外形で潰す候補と、既存の部屋のドアを
        // 外形で潰す候補（その部屋が到達不能になりやすい）を除く。
        for (int i = candidates.size() - 1; i >= 0; i--) {
            int[] c = candidates.get(i);
            boolean bad = floor.startX >= c[6] && floor.startX <= c[8]
                    && floor.startY >= c[7] && floor.startY <= c[9];
            for (int x = c[6]; x <= c[8] && !bad; x++) {
                for (int y = c[7]; y <= c[9]; y++) {
                    if (floor.doors[x][y]) {
                        bad = true;
                        break;
                    }
                }
            }
            if (bad) {
                candidates.remove(i);
            }
        }
        return candidates;
    }

    /** 入口・奥の扉の組み合わせで実際に彫ってみて、到達可能性まで検証する。 */
    private static boolean tryCarveBossRoomWithExit(Floor floor, int floorNumber,
            int x0, int y0, int x1, int y1, int dx, int dy, int ox, int oy,
            int[] exit) {
        int exitDoorX = exit[0];
        int exitDoorY = exit[1];
        // 彫る前の状態を控えて、ダメなら戻す。対象はボス部屋と奥の小部屋の
        // 外形を含む矩形だけに絞る（試行回数が多いため全マップ複製は避ける）。
        int bakX0 = Math.min(x0, exit[6]);
        int bakY0 = Math.min(y0, exit[7]);
        int bakX1 = Math.max(x1, exit[8]);
        int bakY1 = Math.max(y1, exit[9]);
        int bakW = bakX1 - bakX0 + 1;
        int bakH = bakY1 - bakY0 + 1;
        Floor.Tile[][] tilesBak = new Floor.Tile[bakW][bakH];
        int[][] roomIdBak = new int[bakW][bakH];
        boolean[][] doorsBak = new boolean[bakW][bakH];
        boolean[][] slipperyBak = new boolean[bakW][bakH];
        for (int x = 0; x < bakW; x++) {
            for (int y = 0; y < bakH; y++) {
                tilesBak[x][y] = floor.tiles[bakX0 + x][bakY0 + y];
                roomIdBak[x][y] = floor.roomId[bakX0 + x][bakY0 + y];
                doorsBak[x][y] = floor.doors[bakX0 + x][bakY0 + y];
                slipperyBak[x][y] = floor.slippery[bakX0 + x][bakY0 + y];
            }
        }
        boolean[] roomEnteredBak = copyBooleans1d(floor.roomEntered);
        int roomId = floor.addRoom(x0, y0, x1, y1);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                boolean perimeter = x == x0 || x == x1 || y == y0 || y == y1;
                floor.tiles[x][y] = perimeter ? Floor.Tile.WALL : Floor.Tile.FLOOR;
                floor.doors[x][y] = false;
                floor.slippery[x][y] = false;
            }
        }
        floor.tiles[dx][dy] = Floor.Tile.FLOOR;
        floor.roomId[dx][dy] = -1;
        floor.doors[dx][dy] = true;
        // 奥の小部屋：外形（壁込み5x3）を彫り、内側3x2を床にする。
        // 部屋IDはボス部屋と共通にし、入室するまで暗く、入室後は
        // 奥の扉とその先が見えるようにする。
        for (int x = exit[6]; x <= exit[8]; x++) {
            for (int y = exit[7]; y <= exit[9]; y++) {
                boolean inner = x >= exit[2] && x <= exit[4]
                        && y >= exit[3] && y <= exit[5];
                floor.tiles[x][y] = inner ? Floor.Tile.FLOOR : Floor.Tile.WALL;
                floor.roomId[x][y] = roomId;
                floor.doors[x][y] = false;
                floor.slippery[x][y] = false;
            }
        }
        floor.tiles[exitDoorX][exitDoorY] = Floor.Tile.FLOOR;
        floor.roomId[exitDoorX][exitDoorY] = roomId;
        floor.doors[exitDoorX][exitDoorY] = true;
        floor.slippery[exitDoorX][exitDoorY] = false;
        // 検証中から施錠状態にしておく（奥の扉は通行不可、小部屋内は到達対象外）。
        floor.hasBossExitRoom = true;
        floor.bossExitDoorX = exitDoorX;
        floor.bossExitDoorY = exitDoorY;
        floor.bossExitX0 = exit[2];
        floor.bossExitY0 = exit[3];
        floor.bossExitX1 = exit[4];
        floor.bossExitY1 = exit[5];
        floor.bossExitDoorLocked = true;
        floor.bossEntranceSealed = false;
        // 到達可能性：入口の外・部屋の中・奥の小部屋以外の全ての歩行可能タイル（Issue #850: 4方向基準）。
        int[][] dist = floor.distancesFrom4Dir(floor.startX, floor.startY);
        boolean ok = dist[ox][oy] >= 0
                && dist[x0 + BOSS_ROOM_W / 2][y0 + BOSS_ROOM_H / 2] >= 0;
        if (ok) {
            for (int x = 0; x < floor.w && ok; x++) {
                for (int y = 0; y < floor.h; y++) {
                    if (floor.isInBossExitRoom(x, y)) {
                        continue;
                    }
                    if (floor.isWalkable(x, y) && dist[x][y] < 0) {
                        ok = false;
                        break;
                    }
                }
            }
        }
        if (!ok) {
            // 配列は final なので中身を書き戻す（控えた矩形の範囲だけ）。
            for (int x = 0; x < bakW; x++) {
                for (int y = 0; y < bakH; y++) {
                    floor.tiles[bakX0 + x][bakY0 + y] = tilesBak[x][y];
                    floor.roomId[bakX0 + x][bakY0 + y] = roomIdBak[x][y];
                    floor.doors[bakX0 + x][bakY0 + y] = doorsBak[x][y];
                    floor.slippery[bakX0 + x][bakY0 + y] = slipperyBak[x][y];
                }
            }
            floor.roomEntered = roomEnteredBak;
            floor.hasBossExitRoom = false;
            floor.bossExitDoorX = -1;
            floor.bossExitDoorY = -1;
            floor.bossExitDoorLocked = false;
            floor.bossEntranceSealed = false;
            return false;
        }
        floor.hasBossRoom = true;
        floor.bossRoomId = roomId;
        floor.bossRoomX0 = x0 + 1;
        floor.bossRoomY0 = y0 + 1;
        floor.bossRoomX1 = x1 - 1;
        floor.bossRoomY1 = y1 - 1;
        floor.bossDoorX = dx;
        floor.bossDoorY = dy;
        floor.rooms.add(new RoomInfo(roomId, x0, y0, x1, y1, 1, true));
        Enemy.Kind spawnKind = Enemy.bossKind(floorNumber);
        floor.bossSpawnW = spawnKind == null ? 1 : spawnKind.tileWidth();
        floor.bossSpawnH = spawnKind == null ? 1 : spawnKind.tileHeight();
        // ボスの初期位置は入口から最も遠い内側タイル（奥で待ち構える）。
        // 巨大ボス（2026-12-13決定）は2×2全体が部屋の内側に収まる
        // アンカー（北西マス）の中で、体の中心が入口から最も遠いものを選ぶ。
        Enemy.Kind bossKind = Enemy.bossKind(floorNumber);
        int bw = bossKind == null ? 1 : bossKind.tileWidth();
        int bh = bossKind == null ? 1 : bossKind.tileHeight();
        int bestDist = -1;
        for (int x = floor.bossRoomX0; x + bw - 1 <= floor.bossRoomX1; x++) {
            for (int y = floor.bossRoomY0; y + bh - 1 <= floor.bossRoomY1; y++) {
                int d = Math.abs(x + bw - 1 - dx) + Math.abs(y + bh - 1 - dy)
                        + Math.abs(x - dx) + Math.abs(y - dy);
                if (d > bestDist) {
                    bestDist = d;
                    floor.bossSpawnX = x;
                    floor.bossSpawnY = y;
                }
            }
        }
        return true;
    }

    // 配列コピーは手動ループで書く（GWT は配列の clone() に対応していない）。
    private static Floor.Tile[][] copyTiles(Floor.Tile[][] src) {
        Floor.Tile[][] copy = new Floor.Tile[src.length][];
        for (int i = 0; i < src.length; i++) {
            copy[i] = new Floor.Tile[src[i].length];
            System.arraycopy(src[i], 0, copy[i], 0, src[i].length);
        }
        return copy;
    }

    private static int[][] copyInts(int[][] src) {
        int[][] copy = new int[src.length][];
        for (int i = 0; i < src.length; i++) {
            copy[i] = new int[src[i].length];
            System.arraycopy(src[i], 0, copy[i], 0, src[i].length);
        }
        return copy;
    }

    private static boolean[][] copyBooleans(boolean[][] src) {
        boolean[][] copy = new boolean[src.length][];
        for (int i = 0; i < src.length; i++) {
            copy[i] = copyBooleans1d(src[i]);
        }
        return copy;
    }

    private static boolean[] copyBooleans1d(boolean[] src) {
        boolean[] copy = new boolean[src.length];
        System.arraycopy(src, 0, copy, 0, src.length);
        return copy;
    }

    // ---- 床ギミックの配置（2026-12-13決定） ----
    // 通常フロアには控えめに0〜2個。ボス部屋には1つ（ワープは2点）。
    // 落とし穴・跳ね上げ床・ワープ3種（2点／一方通行トンネル／
    // ランダム）は中層（51F）以上のみ（天界の秩序が混じりだす表現）。
    // ボス部屋のワープは2点ワープ（部屋内限定）のみ。
    // スイッチ床（2026-12-14決定）は通常フロアのみ（ボス部屋の
    // プールには入れない）。色もシード派生で決定的に選ぶ。
    // 配置はフロアシード（マスターシード派生）から
    // 決定的に決まるので、同じ階に戻ると同じ配置になる。

    private static void placeGimmicks(Floor floor, int floorNumber, long seed) {
        Random random = new Random(seed ^ 0x61111C4L);
        if (floor.hasBossRoom) {
            placeBossRoomGimmick(floor, floorNumber, random);
        }
        // 通常エリアのギミック数：0個25%・1個50%・2個25%（平均1個）。
        double r = random.nextDouble();
        int count = r < 0.25 ? 0 : (r < 0.75 ? 1 : 2);
        List<Floor.GimmickKind> pool = new ArrayList<Floor.GimmickKind>();
        boolean bossFloor = Enemy.isBossFloor(floorNumber);
        for (Floor.GimmickKind kind : Floor.GimmickKind.values()) {
            if (kind.middleTierOnly() && floorNumber < 51) {
                continue;
            }
            // Issue #487: ボスフロアではボス撃破前の強制昇階・素通りを防ぐため跳ね上げ床を置かない
            if (bossFloor && kind == Floor.GimmickKind.LAUNCH) {
                continue;
            }
            pool.add(kind);
        }
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            Floor.GimmickKind kind = pool.remove(random.nextInt(pool.size()));
            placeNormalGimmick(floor, kind, random);
        }
    }

    /** ショッピングカートを置く（2026-12-15決定）。
     * フロア配置で持ち物にはしない。0個35%・1個50%・2個15%。
     * ボス部屋の中・ギミックの上・施設の中・ドア・スタート近くには
     * 置かない。配置はフロアシード派生で決定的。 */
    private static void placeCarts(Floor floor, long seed) {
        Random random = new Random(seed ^ 0xCA27L);
        double r = random.nextDouble();
        int count = r < 0.35 ? 0 : (r < 0.85 ? 1 : 2);
        for (int i = 0; i < count; i++) {
            for (int tries = 0; tries < 200; tries++) {
                int x = 1 + random.nextInt(floor.w - 2);
                int y = 1 + random.nextInt(floor.h - 2);
                if (canPlaceCart(floor, x, y)) {
                    floor.carts.add(new Floor.Cart(x, y));
                    break;
                }
            }
        }
    }

    /**
     * ショッピングカートの安全な配置判定（Refs #24）。
     * 1マス幅の通路・L字角・ドア前・壁際を塞がないよう、
     * 周囲8マスすべてが障害物・ドア・ボス部屋入口・他カートのない
     * 開けた床（FLOOR）である位置のみを許可する（スーパー／イベント階でも機能する）。
     */
    private static boolean canPlaceCart(Floor floor, int x, int y) {
        if (!canPlaceGimmick(floor, x, y) || floor.cartAt(x, y) != null) {
            return false;
        }
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int nx = x + dx;
                int ny = y + dy;
                if (!floor.inBounds(nx, ny)
                        || floor.tiles[nx][ny] != Floor.Tile.FLOOR
                        || floor.isBlockedByObject(nx, ny)
                        || floor.doors[nx][ny]
                        || floor.isInBossRoom(nx, ny) || floor.isInBossExitRoom(nx, ny)
                        || (nx == floor.bossDoorX && ny == floor.bossDoorY)
                        || (nx == floor.bossExitDoorX && ny == floor.bossExitDoorY)
                        || floor.cartAt(nx, ny) != null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** ボス部屋のギミックを1つ置く（種類はシード派生で決定的）。 */
    private static void placeBossRoomGimmick(Floor floor, int floorNumber, Random random) {
        List<Floor.GimmickKind> pool = new ArrayList<Floor.GimmickKind>();
        pool.add(Floor.GimmickKind.SLIPPERY);
        pool.add(Floor.GimmickKind.ADHESIVE);
        pool.add(Floor.GimmickKind.MINE);
        pool.add(Floor.GimmickKind.HEAL);
        pool.add(Floor.GimmickKind.DP);
        if (floorNumber >= 51) {
            pool.add(Floor.GimmickKind.WARP);
        }
        Floor.GimmickKind kind = pool.get(random.nextInt(pool.size()));
        floor.bossGimmick = kind;
        List<int[]> tiles = bossRoomGimmickTiles(floor);
        if (tiles.isEmpty()) {
            return;
        }
        if (kind == Floor.GimmickKind.WARP) {
            // 部屋内限定の2点ワープ：離れた2点を選ぶ。
            for (int tries = 0; tries < 100; tries++) {
                int[] a = tiles.get(random.nextInt(tiles.size()));
                int[] b = tiles.get(random.nextInt(tiles.size()));
                if (Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) >= 5) {
                    addWarpPair(floor, a, b);
                    return;
                }
            }
            // 離れた2点が取れなければ滑る床に替える（部屋が狭い場合の保険）。
            floor.bossGimmick = Floor.GimmickKind.SLIPPERY;
            int[] pos = tiles.get(random.nextInt(tiles.size()));
            addGimmick(floor, Floor.GimmickKind.SLIPPERY, pos[0], pos[1]);
            return;
        }
        int[] pos = tiles.get(random.nextInt(tiles.size()));
        addGimmick(floor, kind, pos[0], pos[1]);
    }

    /** ボス部屋の中でギミックを置けるタイル（ボスの初期位置と、
     * 入口ドアのすぐ内側は除く。入った瞬間に地雷等を踏まないため）。 */
    private static List<int[]> bossRoomGimmickTiles(Floor floor) {
        List<int[]> tiles = new ArrayList<int[]>();
        for (int x = floor.bossRoomX0; x <= floor.bossRoomX1; x++) {
            for (int y = floor.bossRoomY0; y <= floor.bossRoomY1; y++) {
                // ボスの体全体（巨大ボスは2×2）の上には置かない。
                if (x >= floor.bossSpawnX
                        && x < floor.bossSpawnX + floor.bossSpawnW
                        && y >= floor.bossSpawnY
                        && y < floor.bossSpawnY + floor.bossSpawnH) {
                    continue;
                }
                if (Math.max(Math.abs(x - floor.bossDoorX),
                        Math.abs(y - floor.bossDoorY)) <= 1) {
                    continue;
                }
                // 奥の扉のすぐ内側も除く（撃破後に扉へ向かう導線で踏まないため）。
                if (floor.hasBossExitRoom
                        && Math.max(Math.abs(x - floor.bossExitDoorX),
                                Math.abs(y - floor.bossExitDoorY)) <= 1) {
                    continue;
                }
                tiles.add(new int[]{x, y});
            }
        }
        return tiles;
    }

    /** 通常エリアにギミックを1つ置く（置ける場所がなければ置かない）。 */
    private static void placeNormalGimmick(Floor floor, Floor.GimmickKind kind, Random random) {
        if (kind == Floor.GimmickKind.WARP
                || kind == Floor.GimmickKind.WARP_ONEWAY) {
            for (int tries = 0; tries < 200; tries++) {
                int[] a = randomGimmickTile(floor, random);
                int[] b = randomGimmickTile(floor, random);
                if (a == null || b == null) {
                    continue;
                }
                if (Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) >= 8) {
                    if (kind == Floor.GimmickKind.WARP) {
                        addWarpPair(floor, a, b);
                    } else {
                        // 一方通行トンネル：入口だけが発動し、出口は
                        // ただの床（ギミックとして記録しない）。
                        Floor.Gimmick g = new Floor.Gimmick(kind, a[0], a[1]);
                        g.linkX = b[0];
                        g.linkY = b[1];
                        floor.gimmicks.add(g);
                    }
                    return;
                }
            }
            return;
        }
        int[] pos = randomGimmickTile(floor, random);
        if (pos != null) {
            Floor.Gimmick g = new Floor.Gimmick(kind, pos[0], pos[1]);
            if (kind == Floor.GimmickKind.SWITCH) {
                // スイッチ床の色は5色からシード派生で決定的に選ぶ。
                g.switchColor = Floor.SwitchColor.values()[
                        random.nextInt(Floor.SwitchColor.values().length)];
            }
            floor.gimmicks.add(g);
            if (kind == Floor.GimmickKind.SLIPPERY) {
                floor.slippery[pos[0]][pos[1]] = true;
            }
        }
    }

    /** ギミックを置ける通常エリアのタイルを1つ選ぶ。なければ null。 */
    private static int[] randomGimmickTile(Floor floor, Random random) {
        for (int tries = 0; tries < 200; tries++) {
            int x = 1 + random.nextInt(floor.w - 2);
            int y = 1 + random.nextInt(floor.h - 2);
            if (canPlaceGimmick(floor, x, y)) {
                return new int[]{x, y};
            }
        }
        return null;
    }

    private static boolean canPlaceGimmick(Floor floor, int x, int y) {
        if (floor.tiles[x][y] != Floor.Tile.FLOOR
                || floor.isBlockedByObject(x, y)
                || floor.doors[x][y]) {
            return false;
        }
        if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= 3) {
            return false;
        }
        if ((x == floor.escX && y == floor.escY)
                || (x == floor.stairX && y == floor.stairY)) {
            return false;
        }
        if (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)
                || (x == floor.bossDoorX && y == floor.bossDoorY)
                || (x == floor.bossExitDoorX && y == floor.bossExitDoorY)) {
            return false;
        }
        if (floor.gimmickAt(x, y) != null) {
            return false;
        }
        // ワープの出口タイルにも重ねない（一方通行の出口は記録が
        // ないため、ここで明示的に除く）。
        for (Floor.Gimmick g : floor.gimmicks) {
            if (g.linkX == x && g.linkY == y) {
                return false;
            }
        }
        for (FacilityPlacement p : floor.facilities) {
            if (x >= p.x0 && x <= p.x1 && y >= p.y0 && y <= p.y1) {
                return false;
            }
        }
        return true;
    }

    private static void addGimmick(Floor floor, Floor.GimmickKind kind, int x, int y) {
        floor.gimmicks.add(new Floor.Gimmick(kind, x, y));
        if (kind == Floor.GimmickKind.SLIPPERY) {
            // 滑る床は清掃員の跡と同じ仕組み（slippery）で効かせる。
            floor.slippery[x][y] = true;
        }
    }

    private static void addWarpPair(Floor floor, int[] a, int[] b) {
        Floor.Gimmick ga = new Floor.Gimmick(Floor.GimmickKind.WARP, a[0], a[1]);
        ga.linkX = b[0];
        ga.linkY = b[1];
        Floor.Gimmick gb = new Floor.Gimmick(Floor.GimmickKind.WARP, b[0], b[1]);
        gb.linkX = a[0];
        gb.linkY = a[1];
        floor.gimmicks.add(ga);
        floor.gimmicks.add(gb);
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

    /** テナント区画を1部屋作る。壁で囲み、通路側に1〜2か所の入口を開け、RoomInfo を登録する（Issue #447）。 */
    private static void buildRoom(Floor f, int x0, int y0, int x1, int y1, Random random) {
        // 部屋として登録する（未入室の間は暗く表示し、中身を見せない。
        // 2026-12-13決定）。ドアのタイルは後で roomId を -1 に戻す。
        int rid = f.addRoom(x0, y0, x1, y1);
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
        int doorCount = 1 + random.nextInt(2);
        int actualDoors = 0;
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
            if (!f.doors[dx][dy]) {
                f.doors[dx][dy] = true;
                actualDoors++;
            }
        }
        f.rooms.add(new RoomInfo(rid, x0, y0, x1, y1, actualDoors, false));
    }

    /** 左右に隣接する棚（SHELF）が存在するか（島配置の維持用、Issue #441）。 */
    private static boolean hasHorizontalAdjacentShelf(Floor f, int x, int y) {
        return (x - 1 >= 0 && f.tiles[x - 1][y] == Floor.Tile.SHELF)
                || (x + 1 < f.w && f.tiles[x + 1][y] == Floor.Tile.SHELF);
    }

    // ---- スーパーフロア：横島と縦島を混ぜた陳列棚配置で通路とループを構成（Issue #827 Phase 2） ----

    private static Floor buildSupermarket(Random random) {
        int w = 44;
        int h = 30;
        Floor f = new Floor(FloorType.SUPERMARKET, w, h);
        borderWalls(f);

        // 棚島エリア: x=[3, w-4] (外周2マス通路を確保), y=[5, 21]。
        // 横島ゾーンと縦島ゾーンを幅2マスの主通路で区切って混在させ、
        // 各島は長さ5〜9マス・厚み1〜2マス、島間は幅2マス基準でループ構造を作る。
        int areaX0 = 3;
        int areaX1 = w - 4;
        int areaY0 = 5;
        int areaY1 = 21;
        int layoutMode = random.nextInt(3); // 0: 左縦+右横, 1: 左横+右縦, 2: 中央縦+左右横
        if (layoutMode == 0) {
            int vertEndX = areaX0 + 9 + random.nextInt(3); // 幅10〜12
            placeVerticalShelfZone(f, areaX0, vertEndX, areaY0, areaY1, random);
            placeHorizontalShelfZone(f, vertEndX + 3, areaX1, areaY0, areaY1, random);
        } else if (layoutMode == 1) {
            int vertWidth = 10 + random.nextInt(3); // 幅10〜12
            int vertStartX = areaX1 - vertWidth + 1;
            placeHorizontalShelfZone(f, areaX0, vertStartX - 3, areaY0, areaY1, random);
            placeVerticalShelfZone(f, vertStartX, areaX1, areaY0, areaY1, random);
        } else {
            int vertWidth = 10;
            int vertStartX = areaX0 + ((areaX1 - areaX0 + 1 - vertWidth) / 2);
            int vertEndX = vertStartX + vertWidth - 1;
            placeHorizontalShelfZone(f, areaX0, vertStartX - 3, areaY0, areaY1, random);
            placeVerticalShelfZone(f, vertStartX, vertEndX, areaY0, areaY1, random);
            placeHorizontalShelfZone(f, vertEndX + 3, areaX1, areaY0, areaY1, random);
        }

        // 生鮮コーナー：上部（北側）にカウンターを並べる。
        // 北側の壁際に置くことで正面が南（売り場側）を向く。
        for (int x = 4; x <= w - 5; x++) {
            if ((x - 4) % 7 < 4) {
                f.tiles[x][1] = Floor.Tile.COUNTER;
            }
        }

        // 南側レジ列風カウンター（中央寄り）：
        // 両端（x=1..13, 30..42付近）を空けることで、placeDedicatedFacilityRoom() の
        // 南壁一致小部屋候補と入口からの主通路を圧迫しないようにする。
        int registerCount = 3 + random.nextInt(2); // 3〜4台
        int regWidth = 2;
        int regGap = 2;
        int totalRegW = registerCount * regWidth + (registerCount - 1) * regGap;
        int regStartX = (w - totalRegW) / 2 + (random.nextInt(3) - 1);
        int regY = h - 6; // y=24（y=22..23が売り場南主通路、y=25..28が入口ロビー）
        for (int i = 0; i < registerCount; i++) {
            int rx = regStartX + i * (regWidth + regGap);
            for (int dx = 0; dx < regWidth; dx++) {
                if (rx + dx >= 4 && rx + dx <= w - 5) {
                    f.tiles[rx + dx][regY] = Floor.Tile.COUNTER;
                }
            }
        }
        return f;
    }

    /** 指定範囲内に横方向の連続棚島（長さ5〜9マス・厚み1〜2マス・通路幅2マス基準）を配置する。 */
    private static void placeHorizontalShelfZone(Floor f, int zoneX0, int zoneX1,
            int areaY0, int areaY1, Random random) {
        if (zoneX1 - zoneX0 + 1 < 5) {
            return;
        }
        int y = areaY0;
        int rowIndex = 0;
        while (y <= areaY1 - 1) {
            int maxThick = Math.min(2, areaY1 - y + 1);
            int thick = (maxThick == 2 && random.nextDouble() < 0.65) ? 2 : 1;
            int rowOffset = (rowIndex % 2 == 1 && (zoneX1 - zoneX0 + 1) >= 14 && random.nextBoolean()) ? 1 : 0;
            int x = zoneX0 + rowOffset;
            while (x <= zoneX1) {
                int remaining = zoneX1 - x + 1;
                if (remaining < 3) {
                    break;
                }
                int len = 5 + random.nextInt(5); // 5〜9マス
                if (len > remaining) {
                    len = remaining;
                } else if (remaining - len > 0 && remaining - len < 4) {
                    // 末尾に細い切れ端が残らないよう最後の島へ吸収する。
                    len = remaining;
                }
                for (int dx = 0; dx < len; dx++) {
                    for (int dy = 0; dy < thick; dy++) {
                        f.tiles[x + dx][y + dy] = Floor.Tile.SHELF;
                    }
                }
                // 縦交差通路は2マス基準（カート・専用施設・逃げ道を確保）。
                x += len + 2;
            }
            // 島間横通路は2マス基準。
            y += thick + 2;
            rowIndex++;
        }
    }

    /** 指定範囲内に縦方向の連続棚島（各列2分割・長さ5〜10マス・厚み1〜2マス・通路幅2マス基準）を配置する。 */
    private static void placeVerticalShelfZone(Floor f, int zoneX0, int zoneX1,
            int areaY0, int areaY1, Random random) {
        int zoneH = areaY1 - areaY0 + 1;
        if (zoneX1 < zoneX0 || zoneH < 5) {
            return;
        }
        int x = zoneX0;
        int colIndex = 0;
        while (x <= zoneX1) {
            int remainingX = zoneX1 - x + 1;
            if (remainingX < 1) {
                break;
            }
            int maxThick = Math.min(2, remainingX);
            int thick = (maxThick == 2 && random.nextDouble() < 0.65) ? 2 : 1;
            // 各列を2つの縦島＋幅2マスの横交差通路に分けてループ動線を作る。
            int topLen;
            int maxTopLen = zoneH - 2 - 5; // 下側にも最低5マス確保
            if (maxTopLen >= 5) {
                int span = Math.min(5, maxTopLen - 5 + 1);
                topLen = 5 + random.nextInt(span);
                // 隣接列で横通路位置が少しずれると視線・動線に変化がつく。
                if (colIndex % 2 == 1 && topLen + 1 <= maxTopLen && random.nextBoolean()) {
                    topLen++;
                }
            } else {
                topLen = zoneH;
            }
            for (int dy = 0; dy < topLen; dy++) {
                for (int dx = 0; dx < thick; dx++) {
                    f.tiles[x + dx][areaY0 + dy] = Floor.Tile.SHELF;
                }
            }
            int bottomY = areaY0 + topLen + 2;
            if (bottomY <= areaY1) {
                for (int y = bottomY; y <= areaY1; y++) {
                    for (int dx = 0; dx < thick; dx++) {
                        f.tiles[x + dx][y] = Floor.Tile.SHELF;
                    }
                }
            }
            // 島間縦通路は2マス基準。
            x += thick + 2;
            colIndex++;
        }
    }

    /**
     * スーパー専用オブジェクト（エンドキャップ・冷蔵ケース・青果平台）を
     * SpanningSprite として配置する。ボス部屋・階段・施設部屋の確定後に
     * 呼ぶ前提で、ドア前・スタート・階段・エスカレーター・施設部屋内を
     * 避け、配置のたびに全歩行可能タイルの到達可能性を確認して、
     * 孤立を作る配置は取り消す。置けないものは置かない（従来表現のまま）。
     * <ul>
     *   <li>青果平台（2タイル）: 北側生鮮コーナーのカウンター列（y=1）の
     *       南側 y=2 に最大3台。南側に2マスの通路（y=3..4）が残る。</li>
     *   <li>冷蔵ケース（1タイル）: 北壁際 y=1 のカウンター列の切れ目
     *       （壁際）に最大3台。正面が南（売り場側）を向く。</li>
     *   <li>エンドキャップ（1タイル）: 棚島の端（横島の南列の東西端、
     *       縦島の南端）の棚タイルを置き換えて最大6台。占有は棚と同じ
     *       1マスなので通路幅・ループは変わらない。</li>
     * </ul>
     */
    static void decorateSupermarketObjects(Floor floor, long seed) {
        Random random = new Random(seed ^ 0x5A17E57L);

        // 青果平台：北側生鮮コーナー（y=2）。スタート付近（x<5）は避ける。
        List<Integer> produceXs = new ArrayList<Integer>();
        for (int x = 5; x + 1 <= floor.w - 5; x++) {
            produceXs.add(Integer.valueOf(x));
        }
        Collections.shuffle(produceXs, random);
        int producePlaced = 0;
        for (int i = 0; i < produceXs.size() && producePlaced < 3; i++) {
            int x = produceXs.get(i).intValue();
            if (hasSupermarketObjectNear(floor, x, 2, 4)) {
                continue;
            }
            if (tryPlaceSupermarketObject(floor, "supermarket_produce", x, 2, 2)) {
                producePlaced++;
            }
        }

        // 冷蔵ケース：北壁際（y=1）のカウンター列の切れ目。
        List<Integer> fridgeXs = new ArrayList<Integer>();
        for (int x = 4; x <= floor.w - 5; x++) {
            if (floor.tiles[x][1] == Floor.Tile.FLOOR) {
                fridgeXs.add(Integer.valueOf(x));
            }
        }
        Collections.shuffle(fridgeXs, random);
        int fridgePlaced = 0;
        for (int i = 0; i < fridgeXs.size() && fridgePlaced < 3; i++) {
            int x = fridgeXs.get(i).intValue();
            // 青果平台の真後ろ（北側）には置かない（正面が平台で隠れるため）。
            if (floor.isBlockedByObject(x, 2) || hasSupermarketObjectNear(floor, x, 1, 4)) {
                continue;
            }
            if (tryPlaceSupermarketObject(floor, "supermarket_fridge", x, 1, 1)) {
                fridgePlaced++;
            }
        }

        // エンドキャップ：棚島の端の棚タイルを置き換える。
        List<int[]> endcaps = new ArrayList<int[]>();
        for (int x = 1; x < floor.w - 1; x++) {
            for (int y = 1; y < floor.h - 1; y++) {
                if (floor.tiles[x][y] != Floor.Tile.SHELF || floor.roomId[x][y] >= 0) {
                    continue;
                }
                boolean southOpen = floor.tiles[x][y + 1] != Floor.Tile.SHELF;
                if (!southOpen) {
                    continue;
                }
                // 横島の南列の東西端（内側に棚が続き、外側は通路）。
                boolean horizontalEnd =
                        (floor.tiles[x - 1][y] == Floor.Tile.SHELF
                                && floor.tiles[x + 1][y] != Floor.Tile.SHELF)
                        || (floor.tiles[x + 1][y] == Floor.Tile.SHELF
                                && floor.tiles[x - 1][y] != Floor.Tile.SHELF);
                // 縦島の南端（北側に棚が続く。厚み2の島では両列が候補になる）。
                boolean verticalEnd = y >= 2
                        && floor.tiles[x][y - 1] == Floor.Tile.SHELF
                        && floor.tiles[x][y - 2] == Floor.Tile.SHELF;
                if (!horizontalEnd && !verticalEnd) {
                    continue;
                }
                // 置き換えで棚の連続長5マスを割らないこと（並行する棚列が
                // 残る場合はその列の連続長が維持されるので対象外）。
                int horizRun = 1;
                for (int tx = x - 1; floor.tiles[tx][y] == Floor.Tile.SHELF; tx--) {
                    horizRun++;
                }
                for (int tx = x + 1; floor.tiles[tx][y] == Floor.Tile.SHELF; tx++) {
                    horizRun++;
                }
                int vertRun = 1;
                for (int ty = y - 1; floor.tiles[x][ty] == Floor.Tile.SHELF; ty--) {
                    vertRun++;
                }
                for (int ty = y + 1; floor.tiles[x][ty] == Floor.Tile.SHELF; ty++) {
                    vertRun++;
                }
                boolean parallelRow = floor.tiles[x][y - 1] == Floor.Tile.SHELF;
                boolean parallelCol = floor.tiles[x - 1][y] == Floor.Tile.SHELF
                        || floor.tiles[x + 1][y] == Floor.Tile.SHELF;
                if (horizRun == 5 && !parallelRow) {
                    continue;
                }
                if (vertRun == 5 && !parallelCol) {
                    continue;
                }
                endcaps.add(new int[]{x, y});
            }
        }
        Collections.shuffle(endcaps, random);
        int endcapPlaced = 0;
        for (int i = 0; i < endcaps.size() && endcapPlaced < 6; i++) {
            int x = endcaps.get(i)[0];
            int y = endcaps.get(i)[1];
            if (floor.tiles[x][y] != Floor.Tile.SHELF
                    || hasSupermarketObjectNear(floor, x, y, 4)) {
                continue;
            }
            // 棚タイルを床に戻してから占有スプライトとして置く。
            // 置けなかったら棚に戻す。
            floor.tiles[x][y] = Floor.Tile.FLOOR;
            if (tryPlaceSupermarketObject(floor, "supermarket_endcap", x, y, 1)) {
                endcapPlaced++;
            } else {
                floor.tiles[x][y] = Floor.Tile.SHELF;
            }
        }
    }

    /** 既に置いたスーパー専用オブジェクトがマンハッタン距離 radius 以内にあるか。 */
    private static boolean hasSupermarketObjectNear(Floor floor, int x, int y, int radius) {
        for (int i = 0; i < floor.spanningSprites.size(); i++) {
            Floor.SpanningSprite s = floor.spanningSprites.get(i);
            if (!s.spriteKey.startsWith("supermarket_")) {
                continue;
            }
            for (int tx = s.x; tx < s.x + s.tileW; tx++) {
                if (Math.abs(tx - x) + Math.abs(s.y - y) < radius) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * スーパー専用オブジェクトを1つ置いてみる。ドア隣接・スタート・階段・
     * エスカレーター・施設部屋内（roomId>=0）を避け、配置後に全歩行可能
     * タイルへ到達できる場合だけ確定する。
     */
    private static boolean tryPlaceSupermarketObject(Floor floor, String key,
            int x, int y, int tileW) {
        for (int tx = x; tx < x + tileW; tx++) {
            if (floor.roomId[tx][y] >= 0 || isNearDoor(floor, tx, y)
                    || (tx == floor.startX && y == floor.startY)
                    || (tx == floor.escX && y == floor.escY)
                    || (tx == floor.stairX && y == floor.stairY)) {
                return false;
            }
        }
        Floor.SpanningSprite sprite = new Floor.SpanningSprite(key, x, y, tileW, 1, true);
        if (!floor.addSpanningSprite(sprite)) {
            return false;
        }
        if (!allWalkableReachable(floor)) {
            floor.spanningSprites.remove(sprite);
            floor.rebuildSpanningSpriteBlocks();
            return false;
        }
        return true;
    }

    /** スタートから全歩行可能タイル（ボス部屋奥の小部屋を除く）へ4方向で到達できるか（Issue #850）。 */
    private static boolean allWalkableReachable(Floor floor) {
        int[][] dist = floor.distancesFrom4Dir(floor.startX, floor.startY);
        for (int x = 0; x < floor.w; x++) {
            for (int y = 0; y < floor.h; y++) {
                if (floor.isInBossExitRoom(x, y)) {
                    continue;
                }
                if (floor.isWalkable(x, y) && dist[x][y] < 0) {
                    return false;
                }
            }
        }
        return true;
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
        // モンスターハウス成立時はフロアイベントと競合させない（Issue #152）。
        if (floor.hasMonsterHouse) {
            floor.event = FloorEvent.NONE;
        }
        int houseCount = enemies.size();
        // 通常の敵の数：階数によらないランダムな密度（4〜6体）。
        // 旧式は 4 + (階数-1) + 0〜2 で、89Fでは92〜94体になっていた。
        // 密度は階数でほとんど変わらない（Q16・2026-12-03決定）。
        FloorEvent event = floor.event != null ? floor.event : FloorEvent.NONE;
        int baseCount = 4 + random.nextInt(3);
        int count = (int) Math.round(baseCount * event.enemyCountMultiplier);
        int tries = 0;
        while (enemies.size() < houseCount + count && tries < 500) {
            tries++;
            int[] pos = randomFreeTile(floor, enemies, random);
            if (pos == null) {
                break;
            }
            enemies.add(Enemy.spawnMob(Enemy.pickKind(floorNumber, random),
                    pos[0], pos[1], floorNumber, random, event.strongMobChanceMultiplier));
        }
        // ボスフロア：その階のボスを1体配置する（Q14・Q19決定のボス階）。
        // ボス部屋（2026-12-13決定）がある階では部屋の奥に配置する。
        if (Enemy.isBossFloor(floorNumber)) {
            Enemy.Kind bossKind = Enemy.bossKind(floorNumber);
            int[] pos = floor.hasBossRoom
                    ? new int[]{floor.bossSpawnX, floor.bossSpawnY}
                    : randomFreeArea(floor, enemies, random,
                            bossKind.tileWidth(), bossKind.tileHeight());
            if (pos != null) {
                enemies.add(new Enemy(Enemy.bossKind(floorNumber), pos[0], pos[1],
                        floorNumber, Enemy.bossRank(floorNumber), false,
                        bossFluctuation(floor.seed)));
            }
        }
        return enemies;
    }

    /** スタート地点周辺の敵配置除外半径（マンハッタン距離、Issue #445 第1段階）。 */
    static final int ENEMY_START_SAFE_RADIUS = 7;
    /** 階段・エスカレーター周辺の優先除外半径（マンハッタン距離、Issue #445 第1段階）。 */
    static final int ENEMY_STAIR_SAFE_RADIUS = 2;
    /** 通常敵同士の優先最小間隔（マンハッタン距離、Issue #445 第1段階）。 */
    static final int ENEMY_MIN_SPACING = 5;

    /**
     * 配置条件を満たすランダムな歩行可能タイルを1つ選ぶ（Issue #445 第1段階）。
     * 第1パスではスタート安全圏・階段周辺・敵同士の最小間隔・同室重複禁止をすべて満たす
     * 位置を優先して分散配置し、極端に狭いフロアで不足する場合のみ間隔・同室制約を緩和する。
     */
    private static int[] randomFreeTile(Floor floor, List<Enemy> enemies, Random random) {
        int[] strict = findEnemyTile(floor, enemies, random, ENEMY_START_SAFE_RADIUS, true);
        if (strict != null) {
            return strict;
        }
        int[] safeOnly = findEnemyTile(floor, enemies, random, ENEMY_START_SAFE_RADIUS, false);
        if (safeOnly != null) {
            return safeOnly;
        }
        return findEnemyTile(floor, enemies, random, 3, false);
    }

    private static int[] findEnemyTile(Floor floor, List<Enemy> enemies, Random random,
                                       int startSafeRadius, boolean enforceSpread) {
        for (int tries = 0; tries < 120; tries++) {
            int x = 1 + random.nextInt(floor.w - 2);
            int y = 1 + random.nextInt(floor.h - 2);
            if (!floor.isWalkable(x, y)) {
                continue;
            }
            if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= startSafeRadius) {
                continue;
            }
            if ((x == floor.escX && y == floor.escY) || (x == floor.stairX && y == floor.stairY)) {
                continue;
            }
            if (enforceSpread) {
                if (Math.abs(x - floor.escX) + Math.abs(y - floor.escY) <= ENEMY_STAIR_SAFE_RADIUS
                        || Math.abs(x - floor.stairX) + Math.abs(y - floor.stairY) <= ENEMY_STAIR_SAFE_RADIUS) {
                    continue;
                }
            }
            // 通常敵はボス部屋の中・ボス部屋ドアやギミックの上には配置しない（2026-12-13決定、Issue #888）。
            if (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)
                    || floor.isBossDoor(x, y) || floor.gimmickAt(x, y) != null
                    || floor.cartAt(x, y) != null) {
                continue;
            }
            if (floor.hasMonsterHouse && x >= floor.mhX0 && x <= floor.mhX1
                    && y >= floor.mhY0 && y <= floor.mhY1) {
                continue;
            }
            int candRoom = floor.roomId[x][y];
            boolean conflict = false;
            for (Enemy e : enemies) {
                if (e.occupies(x, y)) {
                    conflict = true;
                    break;
                }
                if (enforceSpread) {
                    if (Math.abs(x - e.x) + Math.abs(y - e.y) < ENEMY_MIN_SPACING) {
                        conflict = true;
                        break;
                    }
                    if (candRoom >= 0 && floor.inBounds(e.x, e.y) && floor.roomId[e.x][e.y] == candRoom) {
                        conflict = true;
                        break;
                    }
                }
            }
            if (conflict) {
                continue;
            }
            return new int[]{x, y};
        }
        return null;
    }

    /** w×h の体が収まるランダムなアンカーを選ぶ（巨大ボスがボス部屋なしで
     * 配置される場合の保険。全体が歩行可能で、スタート・階段・ギミック・
     * 他の敵・モンスターハウスに重ならないこと）。見つからなければ null。 */
    private static int[] randomFreeArea(Floor floor, List<Enemy> enemies,
            Random random, int w, int h) {
        if (w == 1 && h == 1) {
            return randomFreeTile(floor, enemies, random);
        }
        for (int tries = 0; tries < 300; tries++) {
            int x = 1 + random.nextInt(Math.max(1, floor.w - 1 - w));
            int y = 1 + random.nextInt(Math.max(1, floor.h - 1 - h));
            boolean ok = true;
            for (int dx = 0; dx < w && ok; dx++) {
                for (int dy = 0; dy < h && ok; dy++) {
                    int tx = x + dx;
                    int ty = y + dy;
                    if (!floor.isWalkable(tx, ty)
                            || floor.isInBossRoom(tx, ty) || floor.isInBossExitRoom(tx, ty)
                            || floor.isBossDoor(tx, ty)
                            || floor.gimmickAt(tx, ty) != null
                            || floor.cartAt(tx, ty) != null
                            || Math.abs(tx - floor.startX)
                                    + Math.abs(ty - floor.startY) <= 3
                            || (tx == floor.escX && ty == floor.escY)
                            || (tx == floor.stairX && ty == floor.stairY)) {
                        ok = false;
                        break;
                    }
                    if (floor.hasMonsterHouse && tx >= floor.mhX0
                            && tx <= floor.mhX1 && ty >= floor.mhY0
                            && ty <= floor.mhY1) {
                        ok = false;
                        break;
                    }
                    for (Enemy e : enemies) {
                        if (e.occupies(tx, ty)) {
                            ok = false;
                            break;
                        }
                    }
                }
            }
            if (ok) {
                return new int[]{x, y};
            }
        }
        return null;
    }


    /** モンスターハウスを作る。スタート安全圏を避けた場所に5x5〜7x7の範囲を決め、敵を詰め込む。 */
    private static void spawnMonsterHouse(Floor floor, int floorNumber,
                                          List<Enemy> enemies, Random random) {
        int x0 = 0, x1 = 0, y0 = 0, y1 = 0;
        List<int[]> tiles = null;
        for (int attempt = 0; attempt < 20; attempt++) {
            int cx = 1 + random.nextInt(floor.w - 2);
            int cy = 1 + random.nextInt(floor.h - 2);
            int hw = 2 + random.nextInt(2); // 半幅2〜3（5x5〜7x7）
            int hh = 2 + random.nextInt(2);
            int tx0 = Math.max(1, cx - hw);
            int tx1 = Math.min(floor.w - 2, cx + hw);
            int ty0 = Math.max(1, cy - hh);
            int ty1 = Math.min(floor.h - 2, cy + hh);
            // スタート地点がモンスターハウス範囲内・直近にならないようにする（Issue #445 第1段階）。
            if (floor.startX >= tx0 - 1 && floor.startX <= tx1 + 1
                    && floor.startY >= ty0 - 1 && floor.startY <= ty1 + 1) {
                continue;
            }
            List<int[]> cand = new ArrayList<int[]>();
            for (int x = tx0; x <= tx1; x++) {
                for (int y = ty0; y <= ty1; y++) {
                    if (!floor.isWalkable(x, y)) {
                        continue;
                    }
                    if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= ENEMY_START_SAFE_RADIUS) {
                        continue;
                    }
                    if ((x == floor.escX && y == floor.escY) || (x == floor.stairX && y == floor.stairY)) {
                        continue;
                    }
                    if (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)
                            || floor.isBossDoor(x, y) || floor.gimmickAt(x, y) != null
                            || floor.cartAt(x, y) != null) {
                        continue;
                    }
                    boolean occupied = false;
                    for (Enemy e : enemies) {
                        if (e.occupies(x, y)) {
                            occupied = true;
                            break;
                        }
                    }
                    if (!occupied) {
                        cand.add(new int[]{x, y});
                    }
                }
            }
            if (cand.size() >= 3) {
                x0 = tx0;
                x1 = tx1;
                y0 = ty0;
                y1 = ty1;
                tiles = cand;
                break;
            }
        }
        if (tiles == null || tiles.size() < 3) {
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
        // アイテムの数：階数によらないランダムな密度（4〜6個）。セール時は倍率適用（Issue #152）。
        FloorEvent event = floor.event != null ? floor.event : FloorEvent.NONE;
        int count = (int) Math.round((4 + random.nextInt(3)) * event.itemCountMultiplier);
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
            // アイテムはボス部屋の中・ボス部屋ドアやギミックの上には配置しない（Issue #888）。
            if (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)
                    || floor.isBossDoor(x, y) || floor.gimmickAt(x, y) != null
                    || floor.cartAt(x, y) != null) {
                continue;
            }
            boolean occupied = false;
            for (Enemy e : enemies) {
                if (e.occupies(x, y)) {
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

    /**
     * 次階への出口を置く。通常フロアはエスカレーター2か所（Issue #455）。
     * ボスフロアは1か所に集約する（Issue #800）：ボス部屋がある階では
     * 奥の小部屋の中（奥の扉の正面奥）に置き、部屋が彫れなかった階では
     * フォールバックとしてスタートから遠い到達可能タイル1か所に置く
     * （未撃破ガード #487 はそのまま効く）。1か所の階では互換のため
     * stairX/stairY にも同じ座標を入れる（出口は1タイルだけ）。
     */
    private static void placeStairs(Floor f, int floorNumber, Random random) {
        if (Enemy.isBossFloor(floorNumber) && f.hasBossExitRoom) {
            // 奥の扉から最も遠い小部屋内タイル＝扉の正面奥に置く。
            int bestX = f.bossExitX0;
            int bestY = f.bossExitY0;
            int bestDist = -1;
            for (int x = f.bossExitX0; x <= f.bossExitX1; x++) {
                for (int y = f.bossExitY0; y <= f.bossExitY1; y++) {
                    int d = Math.abs(x - f.bossExitDoorX) + Math.abs(y - f.bossExitDoorY);
                    if (d > bestDist) {
                        bestDist = d;
                        bestX = x;
                        bestY = y;
                    }
                }
            }
            f.escX = bestX;
            f.escY = bestY;
            f.stairX = bestX;
            f.stairY = bestY;
            f.tiles[bestX][bestY] = Floor.Tile.ESCALATOR;
            return;
        }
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
        if (Enemy.isBossFloor(floorNumber)) {
            // 部屋なしボスフロアのフォールバック：出口はこの1か所だけ。
            f.stairX = esc[0];
            f.stairY = esc[1];
            return;
        }
        int[] st = farthestTile(f, dist, maxDist, esc[0], esc[1], random);
        f.stairX = st[0];
        f.stairY = st[1];
        // Issue #455: 次階への出口は2か所ともエスカレーターへ統一する（互換のため座標フィールドは維持）。
        f.tiles[st[0]][st[1]] = Floor.Tile.ESCALATOR;
    }

    /**
     * 指定タイルが共用部（店舗・施設・ボス部屋およびその入口ドアの外）か判定する（Issue #826）。
     */
    static boolean isCommonAreaTile(Floor f, int x, int y) {
        return f.inBounds(x, y)
                && f.roomId[x][y] < 0
                && !f.doors[x][y]
                && !f.isInBossRoom(x, y)
                && !f.isInBossExitRoom(x, y)
                && !(x == f.bossDoorX && y == f.bossDoorY)
                && !(x == f.bossExitDoorX && y == f.bossExitDoorY);
    }

    /**
     * 出口（エスカレーター）配置先の候補タイルを選ぶ（Issue #826）。
     * 共用部（店舗・施設部屋外、ドア外）を優先し、候補不足時は距離条件の緩和を先に行い、
     * それでも足りない場合のみ部屋内へフォールバックする。
     * avoid が (-1, -1) のときはスタートから最も遠い候補を選ぶ。
     */
    static int[] farthestTile(Floor f, int[][] dist, int maxDist,
                              int avoidX, int avoidY, Random random) {
        double farThreshold = maxDist * 0.7;
        int[] picked = pickFarthestCandidate(f, dist, farThreshold, true, avoidX, avoidY, random);
        if (picked != null) {
            return picked;
        }
        // 距離条件を緩和しても共用部を優先する。
        picked = pickFarthestCandidate(f, dist, 1.0, true, avoidX, avoidY, random);
        if (picked != null) {
            return picked;
        }
        // 共用部候補が一切ない場合のみ部屋内を許容する。
        picked = pickFarthestCandidate(f, dist, farThreshold, false, avoidX, avoidY, random);
        if (picked != null) {
            return picked;
        }
        picked = pickFarthestCandidate(f, dist, 1.0, false, avoidX, avoidY, random);
        if (picked != null) {
            return picked;
        }
        // 最終フォールバックはスタート地点（必ず歩行可能）。
        return new int[]{f.startX, f.startY};
    }

    private static int[] pickFarthestCandidate(Floor f, int[][] dist, double minDist,
                                               boolean commonAreaOnly,
                                               int avoidX, int avoidY, Random random) {
        int bestX = -1;
        int bestY = -1;
        int bestScore = -1;
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                if (dist[x][y] <= 0 || dist[x][y] < minDist) {
                    continue;
                }
                if (x == f.startX && y == f.startY) {
                    continue;
                }
                if (x == avoidX && y == avoidY) {
                    continue;
                }
                // 階段・エスカレーターはボス部屋の中や入口ドアには置かない
                // （ボス部屋は決着の場で、入口は準備空間。2026-12-13決定）。
                if (f.isInBossRoom(x, y) || f.isInBossExitRoom(x, y)
                        || (x == f.bossDoorX && y == f.bossDoorY)
                        || (x == f.bossExitDoorX && y == f.bossExitDoorY)) {
                    continue;
                }
                if (commonAreaOnly && (f.roomId[x][y] >= 0 || f.doors[x][y])) {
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
        return bestX >= 0 ? new int[]{bestX, bestY} : null;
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

        // 既存の閉空間（テナント区画）のうち、ボス部屋等で上書きされていない有効な部屋を収集（Issue #447）。
        List<RoomInfo> availableTenantRooms = new ArrayList<RoomInfo>();
        for (int i = 0; i < floor.rooms.size(); i++) {
            RoomInfo room = floor.rooms.get(i);
            if (!room.bossRoom && room.hasEntrance() && isIntactEnclosedRoom(floor, room)
                    && !roomContainsReservedTile(floor, room)) {
                availableTenantRooms.add(room);
            }
        }
        Collections.shuffle(availableTenantRooms, random);

        int roomCursor = 0;
        for (int i = 0; i < count; i++) {
            Facility kind = kinds.get(i);
            if (roomCursor < availableTenantRooms.size()) {
                // ゲームセンターは筐体を並べるため、残りのテナント部屋で最も広い部屋を優先する
                // （Issue #813。広い部屋がなければ小さい部屋のまま従来配置になる）。
                if (kind == Facility.GAME_CENTER) {
                    int best = roomCursor;
                    int bestArea = -1;
                    for (int r = roomCursor; r < availableTenantRooms.size(); r++) {
                        RoomInfo cand = availableTenantRooms.get(r);
                        int area = (cand.x1 - cand.x0 - 1) * (cand.y1 - cand.y0 - 1);
                        if (area > bestArea) {
                            bestArea = area;
                            best = r;
                        }
                    }
                    RoomInfo tmp = availableTenantRooms.get(roomCursor);
                    availableTenantRooms.set(roomCursor, availableTenantRooms.get(best));
                    availableTenantRooms.set(best, tmp);
                }
                RoomInfo room = availableTenantRooms.get(roomCursor++);
                assignFacilityToRoom(floor, room, kind, random);
            } else {
                placeDedicatedFacilityRoom(floor, kind, random);
            }
        }

        // 施設が割り当てられなかった残りのテナント閉空間へ少数4種の店種を割り当てて家具を配置（Issue #447）。
        TenantShopType[] shopTypes = TenantShopType.values();
        for (int i = 0; i < floor.rooms.size(); i++) {
            RoomInfo room = floor.rooms.get(i);
            if (room.bossRoom || room.facility != null || !room.hasEntrance()
                    || !isIntactEnclosedRoom(floor, room)) {
                continue;
            }
            TenantShopType shop = shopTypes[random.nextInt(shopTypes.length)];
            room.shopType = shop;
            decorateTenantShopInterior(floor, room, shop, random);
        }
    }

    /** 部屋の外周が壁またはドアで閉じられており、内側がすべてこの部屋IDのまま残っているか検証する。 */
    private static boolean isIntactEnclosedRoom(Floor floor, RoomInfo room) {
        if (room.x1 - room.x0 < 3 || room.y1 - room.y0 < 3) {
            return false;
        }
        int doorCount = 0;
        for (int x = room.x0; x <= room.x1; x++) {
            for (int y = room.y0; y <= room.y1; y++) {
                if (!floor.inBounds(x, y)) {
                    return false;
                }
                boolean perimeter = (x == room.x0 || x == room.x1 || y == room.y0 || y == room.y1);
                if (perimeter) {
                    if (floor.doors[x][y] && floor.tiles[x][y] == Floor.Tile.FLOOR) {
                        doorCount++;
                    } else if (floor.tiles[x][y] != Floor.Tile.WALL) {
                        return false;
                    }
                } else {
                    if (floor.roomId[x][y] != room.roomId || floor.isInBossRoom(x, y)
                            || floor.isInBossExitRoom(x, y)) {
                        return false;
                    }
                }
            }
        }
        return doorCount > 0;
    }

    /** 部屋の内側にスタート・階段・エスカレーターが含まれているか。 */
    private static boolean roomContainsReservedTile(Floor floor, RoomInfo room) {
        for (int x = room.x0 + 1; x <= room.x1 - 1; x++) {
            for (int y = room.y0 + 1; y <= room.y1 - 1; y++) {
                if ((x == floor.startX && y == floor.startY)
                        || (x == floor.escX && y == floor.escY)
                        || (x == floor.stairX && y == floor.stairY)
                        || floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 既存の閉空間（部屋）へ施設を割り当て、内側へ施設家具を配置する。 */
    private static void assignFacilityToRoom(Floor floor, RoomInfo room, Facility kind, Random random) {
        room.facility = kind;
        int ix0 = room.x0 + 1;
        int iy0 = room.y0 + 1;
        int ix1 = room.x1 - 1;
        int iy1 = room.y1 - 1;
        decorateFacilityInterior(floor, ix0, iy0, ix1, iy1, kind, random);
        floor.facilities.add(new FacilityPlacement(kind, ix0, iy0, ix1, iy1, room.roomId));
    }

    /**
     * スーパーやイベントなど既存テナント部屋がないフロアで、壁と入口を持つ専用部屋を彫って
     * 施設を配置する（Issue #447）。壁のない開けた空間へは配置しない。
     * ゲームセンターは筐体を並べるため、まず内寸8..12×6..8（面積48..96、従来の
     * 内寸4..6×3..4＝面積12..24の平均約4倍）を試行し、置けなければ従来サイズへ
     * フォールバックする（Issue #813）。フォールバック側も従来と同じ100回試行するので、
     * 面積拡大によって施設が置けなくなる頻度は上がらない。
     */
    static void placeDedicatedFacilityRoom(Floor floor, Facility kind, Random random) {
        if (kind == Facility.GAME_CENTER) {
            for (int tries = 0; tries < 60; tries++) {
                int iw = 8 + random.nextInt(5); // 内幅 8..12
                int ih = 6 + random.nextInt(3); // 内高 6..8
                if (tryPlaceDedicatedFacilityRoom(floor, kind, random, iw, ih, tries % 2 == 0)) {
                    return;
                }
            }
        }
        for (int tries = 0; tries < 100; tries++) {
            int iw = 4 + random.nextInt(3); // 内幅 4..6
            int ih = 3 + random.nextInt(2); // 内高 3..4
            if (tryPlaceDedicatedFacilityRoom(floor, kind, random, iw, ih, tries % 2 == 0)) {
                return;
            }
        }
    }

    /** 専用部屋を1候補だけ試行し、置けたら true を返す（候補が不適なら何も変更しない）。 */
    private static boolean tryPlaceDedicatedFacilityRoom(Floor floor, Facility kind, Random random,
            int iw, int ih, boolean attachSouthBorder) {
        int ow = iw + 2;
        int oh = ih + 2;
        if (floor.w - 2 <= ow || floor.h - 2 <= oh) {
            return false;
        }
        // スーパー等の端にも収まりやすくするため、半分は外周壁に接する候補、半分は独立小部屋候補を試す。
        int ox0;
        int oy0;
        if (attachSouthBorder) {
            ox0 = 2 + random.nextInt(Math.max(1, floor.w - 4 - ow + 1));
            oy0 = floor.h - oh; // 南壁がフロア外周壁 (h-1) と一致
        } else {
            ox0 = 2 + random.nextInt(Math.max(1, floor.w - 4 - ow + 1));
            oy0 = 2 + random.nextInt(Math.max(1, floor.h - 4 - oh + 1));
        }
        int ox1 = ox0 + ow - 1;
        int oy1 = oy0 + oh - 1;
        if (ox0 < 0 || oy0 < 0 || ox1 >= floor.w || oy1 >= floor.h) {
            return false;
        }

        // 部屋本体（外周壁と一致する辺を除く）および外側1マス余裕がすべて床であることを確認。
        // これにより部屋を彫ってもフロアの連結性を崩さず、入口の外側が必ず通路になる。
        boolean ok = true;
        for (int x = ox0 - 1; x <= ox1 + 1 && ok; x++) {
            for (int y = oy0 - 1; y <= oy1 + 1 && ok; y++) {
                if (!floor.inBounds(x, y)) {
                    continue;
                }
                boolean onSouthOuterBorder = (attachSouthBorder && y == floor.h - 1
                        && x >= ox0 && x <= ox1);
                if (onSouthOuterBorder) {
                    continue;
                }
                if (y == floor.h - 1 || y == 0 || x == 0 || x == floor.w - 1) {
                    if (x >= ox0 && x <= ox1 && y >= oy0 && y <= oy1) {
                        ok = false;
                    }
                    continue;
                }
                if (floor.tiles[x][y] != Floor.Tile.FLOOR
                        || floor.isBlockedByObject(x, y)
                        || floor.doors[x][y]
                        || floor.roomId[x][y] >= 0
                        || floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)
                        || (x == floor.bossDoorX && y == floor.bossDoorY)
                        || (x == floor.bossExitDoorX && y == floor.bossExitDoorY)) {
                    ok = false;
                }
                if (x >= ox0 && x <= ox1 && y >= oy0 && y <= oy1) {
                    if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= 3
                            || (x == floor.escX && y == floor.escY)
                            || (x == floor.stairX && y == floor.stairY)) {
                        ok = false;
                    }
                }
            }
        }
        if (!ok) {
            return false;
        }
        for (FacilityPlacement p : floor.facilities) {
            if (ox0 <= p.x1 + 2 && ox1 >= p.x0 - 2 && oy0 <= p.y1 + 2 && oy1 >= p.y0 - 2) {
                ok = false;
                break;
            }
        }
        if (!ok) {
            return false;
        }

        // ドア候補辺：通路に面している辺から1か所選ぶ。
        List<Integer> openEdges = new ArrayList<Integer>();
        if (oy0 > 1) {
            openEdges.add(0); // 北辺
        }
        if (!attachSouthBorder && oy1 < floor.h - 2) {
            openEdges.add(1); // 南辺
        }
        if (ox0 > 1) {
            openEdges.add(2); // 西辺
        }
        if (ox1 < floor.w - 2) {
            openEdges.add(3); // 東辺
        }
        if (openEdges.isEmpty()) {
            return false;
        }
        // 閉空間を彫る（壁で囲み、通路側へ入口ドアを1か所開ける）。
        int rid = floor.addRoom(ox0, oy0, ox1, oy1);
        for (int x = ox0; x <= ox1; x++) {
            floor.tiles[x][oy0] = Floor.Tile.WALL;
            floor.tiles[x][oy1] = Floor.Tile.WALL;
        }
        for (int y = oy0; y <= oy1; y++) {
            floor.tiles[ox0][y] = Floor.Tile.WALL;
            floor.tiles[ox1][y] = Floor.Tile.WALL;
        }
        int edge = openEdges.get(random.nextInt(openEdges.size()));
        int dx;
        int dy;
        if (edge == 0) {
            dx = ox0 + 1 + random.nextInt(iw);
            dy = oy0;
        } else if (edge == 1) {
            dx = ox0 + 1 + random.nextInt(iw);
            dy = oy1;
        } else if (edge == 2) {
            dx = ox0;
            dy = oy0 + 1 + random.nextInt(ih);
        } else {
            dx = ox1;
            dy = oy0 + 1 + random.nextInt(ih);
        }
        floor.tiles[dx][dy] = Floor.Tile.FLOOR;
        floor.roomId[dx][dy] = -1;
        floor.doors[dx][dy] = true;

        RoomInfo room = new RoomInfo(rid, ox0, oy0, ox1, oy1, 1, false);
        room.facility = kind;
        floor.rooms.add(room);
        int ix0 = ox0 + 1;
        int iy0 = oy0 + 1;
        int ix1 = ox1 - 1;
        int iy1 = oy1 - 1;
        decorateFacilityInterior(floor, ix0, iy0, ix1, iy1, kind, random);
        floor.facilities.add(new FacilityPlacement(kind, ix0, iy0, ix1, iy1, rid));
        return true;
    }

    /** 指定タイルがドアタイル自体またはドアに上下左右で隣接しているか（入口を塞がないための判定）。 */
    private static boolean isNearDoor(Floor floor, int x, int y) {
        if (floor.inBounds(x, y) && floor.doors[x][y]) {
            return true;
        }
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int i = 0; i < dirs.length; i++) {
            int nx = x + dirs[i][0];
            int ny = y + dirs[i][1];
            if (floor.inBounds(nx, ny) && floor.doors[nx][ny]) {
                return true;
            }
        }
        return false;
    }

    /** 施設部屋の内側 (x0..x1, y0..y1) に施設種別に応じた家具を配置する（ドア前・棚横連続・4方向分断を避ける）。 */
    static void decorateFacilityInterior(Floor floor, int x0, int y0, int x1, int y1,
            Facility kind, Random random) {
        // トイレは家具タイルではなく専用オブジェクト（便器・洗面台）を置く。
        if (kind == Facility.TOILET) {
            decorateToiletInterior(floor, x0, y0, x1, y1, random);
            return;
        }
        if (kind.furnitureTile == null) {
            return;
        }
        if (kind == Facility.GAME_CENTER) {
            decorateGameCenterInterior(floor, x0, y0, x1, y1, random);
            return;
        }
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        int furniture = kind.furnitureCount();
        int placedCount = 0;
        for (int i = 0; i < furniture; i++) {
            int fx;
            int fy;
            if (kind.furnitureTile == Floor.Tile.TABLE) {
                fx = x0 + random.nextInt(w);
                fy = (random.nextBoolean() || h <= 3) ? y0 : y1;
                if (random.nextBoolean()) {
                    fx = random.nextBoolean() ? x0 : x1;
                    fy = y0 + random.nextInt(h);
                }
            } else {
                // 向きのある家具（筐体・棚・カウンター）：北側の辺にだけ置く。
                fx = x0 + random.nextInt(w);
                fy = y0;
            }
            if (floor.tiles[fx][fy] != Floor.Tile.FLOOR || isNearDoor(floor, fx, fy)) {
                continue;
            }
            if ((fx == floor.startX && fy == floor.startY)
                    || (fx == floor.escX && fy == floor.escY)
                    || (fx == floor.stairX && fy == floor.stairY)) {
                continue;
            }
            if (kind.furnitureTile == Floor.Tile.SHELF
                    && hasHorizontalAdjacentShelf(floor, fx, fy)) {
                continue;
            }
            floor.tiles[fx][fy] = kind.furnitureTile;
            if (countWalkableInterior(floor, x0, y0, x1, y1) < 2
                    || !interiorWalkableConnected(floor, x0, y0, x1, y1)) {
                floor.tiles[fx][fy] = Floor.Tile.FLOOR;
                continue;
            }
            placedCount++;
            // フードコート：テーブルの北側に椅子を置く。椅子で4方向連結性が分断される場合は椅子のみ取り消す（Issue #880）。
            if (kind == Facility.FOOD_COURT) {
                int sx = fx;
                int sy = fy - 1;
                if (sy >= y0 && floor.tiles[sx][sy] == Floor.Tile.FLOOR
                        && !isNearDoor(floor, sx, sy)
                        && (sx != floor.startX || sy != floor.startY)
                        && (sx != floor.escX || sy != floor.escY)
                        && (sx != floor.stairX || sy != floor.stairY)) {
                    floor.tiles[sx][sy] = Floor.Tile.SEAT;
                    if (countWalkableInterior(floor, x0, y0, x1, y1) < 2
                            || !interiorWalkableConnected(floor, x0, y0, x1, y1)) {
                        floor.tiles[sx][sy] = Floor.Tile.FLOOR;
                    }
                }
            }
        }
        // 案内所は受付嬢NPCの定位置となるカウンターを必ず1個配置する（Issue #559）。
        if (kind == Facility.INFO_DESK && placedCount == 0) {
            outer:
            for (int fy = y0; fy <= y1; fy++) {
                for (int fx = x0; fx <= x1; fx++) {
                    if (floor.tiles[fx][fy] == Floor.Tile.FLOOR
                            && !isNearDoor(floor, fx, fy)
                            && (fx != floor.startX || fy != floor.startY)
                            && (fx != floor.escX || fy != floor.escY)
                            && (fx != floor.stairX || fy != floor.stairY)) {
                        floor.tiles[fx][fy] = Floor.Tile.COUNTER;
                        if (countWalkableInterior(floor, x0, y0, x1, y1) < 2
                                || !interiorWalkableConnected(floor, x0, y0, x1, y1)) {
                            floor.tiles[fx][fy] = Floor.Tile.FLOOR;
                            continue;
                        }
                        break outer;
                    }
                }
            }
        }
    }

    /**
     * トイレ部屋の内側 (x0..x1, y0..y1) の北壁沿い（y0）に洗面台1台と
     * 便器（部屋幅6以上なら2台、それ以外は1台）を SpanningSprite として
     * 配置し、置けた個数を返す。ドア前（隣接含む）・スタート・階段・
     * エスカレーターを塞がず、配置のたびに部屋内の歩行可能タイルの
     * 連結性を確認して孤立配置は取り消す。小さい部屋やドア位置の都合で
     * 置けない場合は置かない（従来通り家具なし）。
     */
    static int decorateToiletInterior(Floor floor, int x0, int y0, int x1, int y1,
            Random random) {
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        if (w <= 0 || h <= 0) {
            return 0;
        }
        String[] keys = (w >= 6)
                ? new String[]{"toilet_sink", "toilet_bowl", "toilet_bowl"}
                : new String[]{"toilet_sink", "toilet_bowl"};
        int placed = 0;
        for (int i = 0; i < keys.length; i++) {
            List<Integer> xs = new ArrayList<Integer>();
            for (int x = x0; x <= x1; x++) {
                xs.add(Integer.valueOf(x));
            }
            Collections.shuffle(xs, random);
            for (int j = 0; j < xs.size(); j++) {
                int x = xs.get(j).intValue();
                if (!canPlaceRoomObject(floor, x, y0)) {
                    continue;
                }
                Floor.SpanningSprite sprite = new Floor.SpanningSprite(
                        keys[i], x, y0, 1, 1, true);
                if (!floor.addSpanningSprite(sprite)) {
                    continue;
                }
                if (countWalkableInterior(floor, x0, y0, x1, y1) < 2
                        || !interiorWalkableConnected(floor, x0, y0, x1, y1)) {
                    floor.spanningSprites.remove(sprite);
                    floor.rebuildSpanningSpriteBlocks();
                    continue;
                }
                placed++;
                break;
            }
        }
        return placed;
    }

    /** 部屋内オブジェクトを置いてよいか（ドア隣接・スタート・階段・エスカレーターを避ける）。 */
    private static boolean canPlaceRoomObject(Floor floor, int x, int y) {
        if (!floor.canPlaceSpanningSprite(x, y, 1, 1, true)) {
            return false;
        }
        if (isNearDoor(floor, x, y)) {
            return false;
        }
        return (x != floor.startX || y != floor.startY)
                && (x != floor.escX || y != floor.escY)
                && (x != floor.stairX || y != floor.stairY);
    }

    /** テナント店舗の内側へ店種（4種）に応じた家具を配置する（Issue #447 / #882）。 */
    static void decorateTenantShopInterior(Floor floor, RoomInfo room,
            TenantShopType shop, Random random) {
        int ix0 = room.x0 + 1;
        int iy0 = room.y0 + 1;
        int ix1 = room.x1 - 1;
        int iy1 = room.y1 - 1;
        int iw = ix1 - ix0 + 1;
        int ih = iy1 - iy0 + 1;
        if (iw <= 0 || ih <= 0) {
            return;
        }
        switch (shop) {
            case CAFE: {
                // カフェ：専用オブジェクトを配置（Issue #454）。置けない小部屋は従来表現へ。
                if (decorateShopInterior(floor, ix0, iy0, ix1, iy1, random,
                        CAFE_OBJECT_KEYS, CAFE_OBJECT_WIDTHS, CAFE_OBJECT_ISLAND) == 0) {
                    int tables = 2 + random.nextInt(2);
                    for (int i = 0; i < tables; i++) {
                        int tx = ix0 + random.nextInt(iw);
                        int ty = iy0 + 1 + random.nextInt(Math.max(1, ih - 1));
                        if (!canPlaceRoomFurniture(floor, tx, ty)) {
                            continue;
                        }
                        floor.tiles[tx][ty] = Floor.Tile.TABLE;
                        if (countWalkableInterior(floor, ix0, iy0, ix1, iy1) < 2
                                || !interiorWalkableConnected(floor, ix0, iy0, ix1, iy1)) {
                            floor.tiles[tx][ty] = Floor.Tile.FLOOR;
                            continue;
                        }
                        int sy = ty - 1;
                        if (sy >= iy0 && canPlaceRoomFurniture(floor, tx, sy)) {
                            floor.tiles[tx][sy] = Floor.Tile.SEAT;
                            if (countWalkableInterior(floor, ix0, iy0, ix1, iy1) < 2
                                    || !interiorWalkableConnected(floor, ix0, iy0, ix1, iy1)) {
                                floor.tiles[tx][sy] = Floor.Tile.FLOOR;
                            }
                        }
                    }
                }
                break;
            }
            case BOUTIQUE: {
                // ブティック：専用オブジェクト（複数マス画像）を北壁沿いに配置（Issue #454）。
                // 1つも置けない小さな部屋では従来のカウンター＋棚へフォールバックする。
                if (decorateBoutiqueInterior(floor, ix0, iy0, ix1, iy1, random) == 0) {
                    placeNorthFurniture(floor, ix0, iy0, ix1, iy1, Floor.Tile.COUNTER, 1, random);
                    placeNorthFurniture(floor, ix0, iy0, ix1, iy1, Floor.Tile.SHELF, 1, random);
                }
                break;
            }
            case BOOKSTORE: {
                if (decorateShopInterior(floor, ix0, iy0, ix1, iy1, random,
                        BOOKSTORE_OBJECT_KEYS, BOOKSTORE_OBJECT_WIDTHS,
                        BOOKSTORE_OBJECT_ISLAND) == 0) {
                    placeNorthFurniture(floor, ix0, iy0, ix1, iy1, Floor.Tile.SHELF,
                            1 + random.nextInt(2), random);
                    int tx = ix0 + random.nextInt(iw);
                    int ty = iy1;
                    if (canPlaceRoomFurniture(floor, tx, ty)) {
                        floor.tiles[tx][ty] = Floor.Tile.TABLE;
                        if (countWalkableInterior(floor, ix0, iy0, ix1, iy1) < 2
                                || !interiorWalkableConnected(floor, ix0, iy0, ix1, iy1)) {
                            floor.tiles[tx][ty] = Floor.Tile.FLOOR;
                        }
                    }
                }
                break;
            }
            case GENERAL_STORE:
            default: {
                if (decorateShopInterior(floor, ix0, iy0, ix1, iy1, random,
                        GENERAL_OBJECT_KEYS, GENERAL_OBJECT_WIDTHS,
                        GENERAL_OBJECT_ISLAND) == 0) {
                    placeNorthFurniture(floor, ix0, iy0, ix1, iy1, Floor.Tile.SHELF,
                            1 + random.nextInt(2), random);
                }
                break;
            }
        }
    }

    /** 店種専用オブジェクトのスプライトキー・占有幅・島配置優先（Issue #454）。 */
    private static final String[] BOUTIQUE_OBJECT_KEYS = {
        "boutique_rack", "boutique_mannequin", "boutique_curtain",
        "boutique_bag_shelf", "boutique_shoe_shelf"
    };
    private static final int[] BOUTIQUE_OBJECT_WIDTHS = {2, 1, 2, 1, 1};
    private static final boolean[] BOUTIQUE_OBJECT_ISLAND = {false, false, false, false, false};
    private static final String[] GENERAL_OBJECT_KEYS = {
        "general_shelf", "general_stationery", "general_plush"
    };
    private static final int[] GENERAL_OBJECT_WIDTHS = {2, 1, 1};
    private static final boolean[] GENERAL_OBJECT_ISLAND = {false, false, false};
    private static final String[] CAFE_OBJECT_KEYS = {
        "cafe_counter", "cafe_cake_case", "cafe_table", "cafe_table"
    };
    private static final int[] CAFE_OBJECT_WIDTHS = {2, 2, 2, 2};
    private static final boolean[] CAFE_OBJECT_ISLAND = {false, false, true, true};
    private static final String[] BOOKSTORE_OBJECT_KEYS = {
        "bookstore_shelf", "bookstore_magazine", "bookstore_table"
    };
    private static final int[] BOOKSTORE_OBJECT_WIDTHS = {1, 1, 2};
    private static final boolean[] BOOKSTORE_OBJECT_ISLAND = {false, false, true};

    static int decorateBoutiqueInterior(Floor floor, int ix0, int iy0, int ix1, int iy1,
            Random random) {
        // 候補順：服ラックとマネキンは核なので優先。バッグ棚／靴棚は順序を入れ替える。
        // GWT は配列の clone() に対応していないため System.arraycopy で複製する（Issue #672）。
        String[] keys = new String[BOUTIQUE_OBJECT_KEYS.length];
        System.arraycopy(BOUTIQUE_OBJECT_KEYS, 0, keys, 0, keys.length);
        int[] widths = new int[BOUTIQUE_OBJECT_WIDTHS.length];
        System.arraycopy(BOUTIQUE_OBJECT_WIDTHS, 0, widths, 0, widths.length);
        if (!random.nextBoolean()) {
            String tk = keys[3]; keys[3] = keys[4]; keys[4] = tk;
            int tw = widths[3]; widths[3] = widths[4]; widths[4] = tw;
        }
        return decorateShopInterior(floor, ix0, iy0, ix1, iy1, random,
                keys, widths, BOUTIQUE_OBJECT_ISLAND);
    }

    /**
     * 店舗内側へ専用オブジェクトを複数マス画像として配置し、置けた個数を返す（Issue #454）。
     * 北壁沿いを優先し（島配置優先の物は通路を空けた行を優先）、奥行き5タイル以上では
     * 島配置行も使う。占有合計は部屋横幅程度まで。ドア隣接・スタート・階段・
     * エスカレーターを塞がず、配置ごとに連結性を確認して孤立配置は取り消す。
     */
    static int decorateShopInterior(Floor floor, int ix0, int iy0, int ix1, int iy1,
            Random random, String[] keys, int[] widths, boolean[] islandPreferred) {
        int iw = ix1 - ix0 + 1;
        int ih = iy1 - iy0 + 1;
        if (iw <= 0 || ih <= 0) {
            return 0;
        }
        int footprintBudget = Math.min(iw * ih / 2, iw + (ih >= 5 ? 2 : 0));
        int usedFootprint = 0;
        int placed = 0;
        for (int idx = 0; idx < keys.length; idx++) {
            int tileW = widths[idx];
            if (tileW > iw || usedFootprint + tileW > footprintBudget) {
                continue;
            }
            List<int[]> north = new ArrayList<int[]>();
            for (int x = ix0; x + tileW - 1 <= ix1; x++) {
                north.add(new int[]{x, iy0});
            }
            Collections.shuffle(north, random);
            List<int[]> island = new ArrayList<int[]>();
            if (ih >= 5) {
                for (int x = ix0; x + tileW - 1 <= ix1; x++) {
                    island.add(new int[]{x, iy0 + 2});
                }
                Collections.shuffle(island, random);
            }
            List<int[]> spots = new ArrayList<int[]>();
            if (islandPreferred[idx] && !island.isEmpty()) {
                spots.addAll(island);
                spots.addAll(north);
            } else {
                spots.addAll(north);
                spots.addAll(island);
            }
            for (int si = 0; si < spots.size(); si++) {
                int x = spots.get(si)[0];
                int y = spots.get(si)[1];
                if (!canPlaceBoutiqueObject(floor, x, y, tileW)) {
                    continue;
                }
                Floor.SpanningSprite sprite = new Floor.SpanningSprite(
                        keys[idx], x, y, tileW, 1, true);
                if (!floor.addSpanningSprite(sprite)) {
                    continue;
                }
                if (countWalkableInterior(floor, ix0, iy0, ix1, iy1) < 2
                        || !interiorWalkableConnected(floor, ix0, iy0, ix1, iy1)) {
                    floor.spanningSprites.remove(sprite);
                    floor.rebuildSpanningSpriteBlocks();
                    continue;
                }
                usedFootprint += tileW;
                placed++;
                break;
            }
        }
        return placed;
    }

    /** ブティックオブジェクトを置いてよいか（ドア隣接・スタート地点を避ける、Issue #454）。 */
    private static boolean canPlaceBoutiqueObject(Floor floor, int x, int y, int tileW) {
        if (!floor.canPlaceSpanningSprite(x, y, tileW, 1, true)) {
            return false;
        }
        for (int tx = x; tx < x + tileW; tx++) {
            if (isNearDoor(floor, tx, y)) {
                return false;
            }
            if (tx == floor.startX && y == floor.startY) {
                return false;
            }
        }
        return true;
    }

    private static int countWalkableInterior(Floor floor, int ix0, int iy0, int ix1, int iy1) {
        int count = 0;
        for (int x = ix0; x <= ix1; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (floor.isWalkable(x, y)) {
                    count++;
                }
            }
        }
        return count;
    }

    /** 部屋内側の歩行可能タイルがすべて1つの連結成分になっているか（Issue #454）。 */
    private static boolean interiorWalkableConnected(Floor floor, int ix0, int iy0,
            int ix1, int iy1) {
        int total = countWalkableInterior(floor, ix0, iy0, ix1, iy1);
        if (total == 0) {
            return false;
        }
        int startX = -1;
        int startY = -1;
        for (int x = ix0; x <= ix1 && startX < 0; x++) {
            for (int y = iy0; y <= iy1; y++) {
                if (floor.isWalkable(x, y)) {
                    startX = x;
                    startY = y;
                    break;
                }
            }
        }
        boolean[][] seen = new boolean[floor.w][floor.h];
        List<int[]> stack = new ArrayList<int[]>();
        stack.add(new int[]{startX, startY});
        seen[startX][startY] = true;
        int reached = 0;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] cur = stack.remove(stack.size() - 1);
            reached++;
            for (int i = 0; i < dirs.length; i++) {
                int nx = cur[0] + dirs[i][0];
                int ny = cur[1] + dirs[i][1];
                if (nx < ix0 || nx > ix1 || ny < iy0 || ny > iy1 || seen[nx][ny]) {
                    continue;
                }
                if (!floor.isWalkable(nx, ny)) {
                    continue;
                }
                seen[nx][ny] = true;
                stack.add(new int[]{nx, ny});
            }
        }
        return reached == total;
    }

    static void placeNorthFurniture(Floor floor, int ix0, int iy0, int ix1, int iy1,
            Floor.Tile tile, int count, Random random) {
        int iw = ix1 - ix0 + 1;
        if (iw <= 0 || iy1 < iy0) {
            return;
        }
        for (int i = 0; i < count; i++) {
            int fx = ix0 + random.nextInt(iw);
            int fy = iy0;
            if (!canPlaceRoomFurniture(floor, fx, fy)) {
                continue;
            }
            if (tile == Floor.Tile.SHELF && hasHorizontalAdjacentShelf(floor, fx, fy)) {
                continue;
            }
            floor.tiles[fx][fy] = tile;
            if (countWalkableInterior(floor, ix0, iy0, ix1, iy1) < 2
                    || !interiorWalkableConnected(floor, ix0, iy0, ix1, iy1)) {
                floor.tiles[fx][fy] = Floor.Tile.FLOOR;
            }
        }
    }

    private static boolean canPlaceRoomFurniture(Floor floor, int x, int y) {
        if (!floor.inBounds(x, y) || floor.tiles[x][y] != Floor.Tile.FLOOR) {
            return false;
        }
        if (isNearDoor(floor, x, y)) {
            return false;
        }
        return (x != floor.startX || y != floor.startY)
                && (x != floor.escX || y != floor.escY)
                && (x != floor.stairX || y != floor.stairY);
    }

    /** ゲームセンター専用筐体3種のスプライトキー（各1タイル、表示高さ上限1.15Tは MallScreen 側）。 */
    private static final String[] GAME_CENTER_CABINET_KEYS = {
        "gamecenter_crane", "gamecenter_medal", "gamecenter_purikura"
    };

    /**
     * ゲームセンター部屋の内側 (x0..x1, y0..y1) に筐体を壁際＋島配置で並べる
     * （Issue #813）。
     * <ul>
     *   <li>ドア前（上下左右隣接含む）・スタート・階段・エスカレーターは常に空ける。</li>
     *   <li>広い部屋（内寸6×5以上。テナント標準6×5と専用大部屋8..12×6..8が該当）では
     *       クレーン／メダル／プリクラを SpanningSprite（各1タイル）で北壁沿い＋島に
     *       配置し、既存のアーケード筐体（{@link Floor.Tile#MACHINE}）と混在させる。
     *       小さい部屋では従来通り MACHINE 数台のみ（筐体数台の小さい店もあってよい）。</li>
     *   <li>島は外周1マス（東西南北の通路）を必ず通行可能に保ち、縦通路の切れ目も入れる。</li>
     *   <li>北壁沿い（{@code y0}）にはポスター用の空きマスを最低1〜2マス残す。</li>
     *   <li>すべての配置で部屋内の通行可能マス（オブジェクト占有含む）の連結性を保証する。</li>
     * </ul>
     */
    static void decorateGameCenterInterior(Floor floor, int x0, int y0, int x1, int y1, Random random) {
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        if (w <= 0 || h <= 0) {
            return;
        }
        boolean large = (w >= 6 && h >= 5);
        int gapPhase = (w >= 4 && random != null && random.nextBoolean()) ? 2 : 1;
        int placed = 0;

        // 島の行：広い部屋は1行おき（間に通路行）、小さい部屋は従来の中央1〜2行。
        List<Integer> islandRows = new ArrayList<Integer>();
        if (large) {
            for (int y = y0 + 2; y <= y1 - 1; y += 2) {
                islandRows.add(Integer.valueOf(y));
            }
        } else if (w >= 4 && h >= 4) {
            islandRows.add(Integer.valueOf(y0 + 2));
            if (h >= 6) {
                islandRows.add(Integer.valueOf(y0 + 3));
            }
        }

        // 1. 広い部屋では専用筐体3種を先に置く（北壁沿い2台＋島1台を基本に、置けなければ他方へ）。
        if (large) {
            List<int[]> northSpots = new ArrayList<int[]>();
            for (int x = x0; x <= x1; x++) {
                if ((x - x0) % 3 != gapPhase) {
                    northSpots.add(new int[]{x, y0});
                }
            }
            List<int[]> islandSpots = new ArrayList<int[]>();
            for (int r = 0; r < islandRows.size(); r++) {
                int y = islandRows.get(r).intValue();
                for (int x = x0 + 1; x <= x1 - 1; x++) {
                    if ((x - x0) % 4 != 0) {
                        islandSpots.add(new int[]{x, y});
                    }
                }
            }
            if (random != null) {
                Collections.shuffle(northSpots, random);
                Collections.shuffle(islandSpots, random);
            }
            for (int i = 0; i < GAME_CENTER_CABINET_KEYS.length; i++) {
                List<int[]> spots = new ArrayList<int[]>();
                boolean islandFirst = (i == 1) || (i == 2 && gapPhase == 2);
                if (islandFirst) {
                    spots.addAll(islandSpots);
                    spots.addAll(northSpots);
                } else {
                    spots.addAll(northSpots);
                    spots.addAll(islandSpots);
                }
                boolean done = false;
                for (int si = 0; si < spots.size() && !done; si++) {
                    done = tryPlaceGameCenterCabinet(floor, x0, y0, x1, y1,
                            GAME_CENTER_CABINET_KEYS[i], spots.get(si)[0], spots.get(si)[1]);
                }
                // 候補で置けなければ南端の通路行を除く部屋内を走査してでも置く。
                for (int y = y0; y <= y1 - 1 && !done; y++) {
                    for (int x = x0; x <= x1 && !done; x++) {
                        if (y == y0 && (x - x0) % 3 == gapPhase) {
                            continue; // ポスター用の空きは最後まで守る
                        }
                        done = tryPlaceGameCenterCabinet(floor, x0, y0, x1, y1,
                                GAME_CENTER_CABINET_KEYS[i], x, y);
                    }
                }
                if (done) {
                    placed++;
                }
            }
        }

        // 2. 島配置（外周1マスを通路として残す）。
        int splitX = (!large && w >= 7) ? (x0 + w / 2) : -1;
        for (int r = 0; r < islandRows.size(); r++) {
            int y = islandRows.get(r).intValue();
            for (int x = x0 + 1; x <= x1 - 1; x++) {
                if (x == splitX || (large && (x - x0) % 4 == 0)) {
                    continue;
                }
                if (canPlaceGameCenterMachine(floor, x0, y0, x1, y1, x, y)) {
                    floor.tiles[x][y] = Floor.Tile.MACHINE;
                    placed++;
                }
            }
        }

        // 3. 北壁際配置（y0）。ポスターが視認できるよう空きマスを残す。
        int openNorth = 0;
        for (int x = x0; x <= x1; x++) {
            if (isOpenNorthTile(floor, x, y0) && isNearDoor(floor, x, y0)) {
                openNorth++;
            }
        }
        int minOpenNorth = (w >= 5) ? 2 : (w >= 3 ? 1 : 0);
        for (int x = x0; x <= x1; x++) {
            if ((x - x0) % 3 == gapPhase && w >= 3) {
                if (isOpenNorthTile(floor, x, y0) && !isNearDoor(floor, x, y0)) {
                    openNorth++;
                }
                continue;
            }
            if (!canPlaceGameCenterMachine(floor, x0, y0, x1, y1, x, y0)) {
                continue;
            }
            // 残りの北壁空きマスが下限を割らないよう保護
            int remainingOpen = openNorth;
            for (int rx = x + 1; rx <= x1; rx++) {
                if (isOpenNorthTile(floor, rx, y0)) {
                    remainingOpen++;
                }
            }
            if (remainingOpen < minOpenNorth) {
                openNorth++;
                continue;
            }
            floor.tiles[x][y0] = Floor.Tile.MACHINE;
            placed++;
        }

        // 4. 1台も置けなかった場合のフォールバック（連結性を保って1台配置）。
        if (placed == 0) {
            outer:
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    if (canPlaceGameCenterMachine(floor, x0, y0, x1, y1, x, y)) {
                        floor.tiles[x][y] = Floor.Tile.MACHINE;
                        break outer;
                    }
                }
            }
        }
    }

    /** 北壁沿いでポスター用に数えられる空きマスか（筐体オブジェクト占有は空きに数えない）。 */
    private static boolean isOpenNorthTile(Floor floor, int x, int y) {
        return floor.inBounds(x, y) && floor.tiles[x][y] == Floor.Tile.FLOOR
                && !floor.isBlockedByObject(x, y);
    }

    /** 専用筐体を1台置いてみて、ドア前回避と部屋内連結性を満たせば確定する。 */
    private static boolean tryPlaceGameCenterCabinet(Floor floor, int x0, int y0, int x1, int y1,
            String key, int x, int y) {
        if (!canPlaceRoomObject(floor, x, y)) {
            return false;
        }
        Floor.SpanningSprite sprite = new Floor.SpanningSprite(key, x, y, 1, 1, true);
        if (!floor.addSpanningSprite(sprite)) {
            return false;
        }
        if (countWalkableInterior(floor, x0, y0, x1, y1) < 2
                || !interiorWalkableConnected(floor, x0, y0, x1, y1)) {
            floor.spanningSprites.remove(sprite);
            floor.rebuildSpanningSpriteBlocks();
            return false;
        }
        return true;
    }

    private static boolean canPlaceGameCenterMachine(Floor floor, int x0, int y0, int x1, int y1, int x, int y) {
        if (!canPlaceRoomFurniture(floor, x, y) || floor.isBlockedByObject(x, y)) {
            return false;
        }
        // 仮置きして部屋内の全通行可能マスが連結のままであることを確認
        Floor.Tile prev = floor.tiles[x][y];
        floor.tiles[x][y] = Floor.Tile.MACHINE;
        boolean connected = isRoomWalkableConnected(floor, x0, y0, x1, y1);
        floor.tiles[x][y] = prev;
        return connected;
    }

    /** 部屋内 [x0..x1] × [y0..y1] のすべての通行可能タイル（オブジェクト占有含む）が4近傍で1つの連結成分になっているか返す。 */
    private static boolean isRoomWalkableConnected(Floor floor, int x0, int y0, int x1, int y1) {
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        int totalWalkable = 0;
        int startX = -1;
        int startY = -1;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (floor.isWalkable(x, y)) {
                    totalWalkable++;
                    if (startX < 0) {
                        startX = x;
                        startY = y;
                    }
                }
            }
        }
        if (totalWalkable <= 1) {
            return totalWalkable == 1;
        }
        boolean[][] visited = new boolean[w][h];
        int[] qx = new int[w * h];
        int[] qy = new int[w * h];
        int head = 0;
        int tail = 0;
        visited[startX - x0][startY - y0] = true;
        qx[tail] = startX;
        qy[tail] = startY;
        tail++;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (head < tail) {
            int cx = qx[head];
            int cy = qy[head];
            head++;
            for (int i = 0; i < 4; i++) {
                int nx = cx + dirs[i][0];
                int ny = cy + dirs[i][1];
                if (nx < x0 || nx > x1 || ny < y0 || ny > y1) {
                    continue;
                }
                if (visited[nx - x0][ny - y0]) {
                    continue;
                }
                if (!floor.isWalkable(nx, ny)) {
                    continue;
                }
                visited[nx - x0][ny - y0] = true;
                qx[tail] = nx;
                qy[tail] = ny;
                tail++;
            }
        }
        return tail == totalWalkable;
    }

}
