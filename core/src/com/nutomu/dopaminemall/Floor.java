package com.nutomu.dopaminemall;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** 1フロア分のタイルデータ。 */
public class Floor {
    /** タイルの種類。 */
    public enum Tile {
        FLOOR, WALL, SHELF, MACHINE, TABLE, COUNTER, STAGE, SEAT, ESCALATOR, STAIRS;

        /** 歩いて通れるかどうか。 */
        public boolean isWalkable() {
            return this == FLOOR || this == ESCALATOR || this == STAIRS;
        }
    }

    public final FloorType type;
    public final int w;
    public final int h;
    public final Tile[][] tiles;
    /** 行ったことのあるタイル（ミニマップ・敵・アイテム表示に使う）。
     * 画面内の明暗は visited ではなく部屋単位で決める（2026-12-13決定：
     * 到達済みエリアは画面内すべて明るく、未入室の部屋だけ暗くする）。 */
    public final boolean[][] visited;
    /** 部屋ID（テナント区画などの壁で囲まれた部屋。-1 は廊下・開けた場所。
     * ドアのタイルは廊下側として -1 にする）。未入室の部屋を暗く表示し、
     * 中身（敵・アイテム・家具）が見えないようにするために使う。 */
    public final int[][] roomId;
    /** 部屋に入ったことがあるか（roomId の添字で引く）。入室した部屋は
     * 全体が明るくなり、ミニマップにも表示される。 */
    public boolean[] roomEntered = new boolean[0];
    /** ドアのタイル（タスク44：部屋の出入口。buildRoom がドアを開ける際に
     * 記録する。描画で目立たせ、ミニマップにも表示するために使う）。 */
    public final boolean[][] doors;
    /** 滑る床のタイル（2026-12-08実装：清掃員が通った跡が滑る床になる。
     * フロアごとに持つので、階が変わればリセットされる）。 */
    public final boolean[][] slippery;
    public int startX;
    public int startY;
    public int escX, escY;
    public int stairX, stairY;
    /** モンスターハウス（M5）：ある場合、敵が詰まった部屋の範囲。 */
    public boolean hasMonsterHouse = false;
    public int mhX0, mhY0, mhX1, mhY1;
    /** このフロアの施設（Q15決定：毎階1〜2施設をランダムで配置）。 */
    public final List<FacilityPlacement> facilities = new ArrayList<FacilityPlacement>();
    /** このフロアを生成したシード（再現用。FloorGenerator.generate が設定する）。
     * 敵・アイテムの配置もこのシードから派生する。 */
    public long seed = 0;

    public Floor(FloorType type, int w, int h) {
        this.type = type;
        this.w = w;
        this.h = h;
        tiles = new Tile[w][h];
        visited = new boolean[w][h];
        roomId = new int[w][h];
        doors = new boolean[w][h];
        slippery = new boolean[w][h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                tiles[x][y] = Tile.FLOOR;
                roomId[x][y] = -1;
            }
        }
    }

    /**
     * 矩形範囲を1つの部屋として登録し、部屋IDを返す。壁タイルも含めて
     * 登録するので、未入室の間は部屋全体（壁ごと）が暗く表示される。
     * ドアを開けたタイルは、開けた側で roomId を -1 に戻すこと
     * （入口は廊下側から見えるようにするため）。
     */
    public int addRoom(int x0, int y0, int x1, int y1) {
        int id = roomEntered.length;
        boolean[] grown = new boolean[id + 1];
        System.arraycopy(roomEntered, 0, grown, 0, id);
        roomEntered = grown;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (inBounds(x, y)) {
                    roomId[x][y] = id;
                }
            }
        }
        return id;
    }

    /** そのタイルが、まだ入ったことのない部屋の中（壁含む）かどうか。 */
    public boolean isInUnenteredRoom(int x, int y) {
        if (!inBounds(x, y)) {
            return false;
        }
        int id = roomId[x][y];
        return id >= 0 && !roomEntered[id];
    }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h;
    }

    public boolean isWalkable(int x, int y) {
        return inBounds(x, y) && tiles[x][y].isWalkable();
    }

    /**
     * スタート地点から歩いて到達できるタイルまでの距離（BFS、8方向）。
     * 斜め移動も1ターンでできるため、視界・到達可能性も8方向で数える。
     * 到達不能なタイルは -1。
     */
    public int[][] distancesFrom(int sx, int sy) {
        int[][] dist = new int[w][h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                dist[x][y] = -1;
            }
        }
        if (!isWalkable(sx, sy)) {
            return dist;
        }
        ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
        dist[sx][sy] = 0;
        queue.add(new int[]{sx, sy});
        int[] dx = {1, 1, 0, -1, -1, -1, 0, 1};
        int[] dy = {1, 0, 1, 1, -1, 0, -1, -1};
        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            for (int i = 0; i < 8; i++) {
                int nx = cur[0] + dx[i];
                int ny = cur[1] + dy[i];
                if (isWalkable(nx, ny) && dist[nx][ny] < 0) {
                    dist[nx][ny] = dist[cur[0]][cur[1]] + 1;
                    queue.add(new int[]{nx, ny});
                }
            }
        }
        return dist;
    }

    /** (x, y) に最も近い歩行可能タイルを探す（スタート地点決め用）。 */
    public int[] nearestWalkable(int x, int y) {
        int bestDist = Integer.MAX_VALUE;
        int bx = 1;
        int by = 1;
        for (int ix = 0; ix < w; ix++) {
            for (int iy = 0; iy < h; iy++) {
                if (isWalkable(ix, iy)) {
                    int d = Math.abs(ix - x) + Math.abs(iy - y);
                    if (d < bestDist) {
                        bestDist = d;
                        bx = ix;
                        by = iy;
                    }
                }
            }
        }
        return new int[]{bx, by};
    }
}
