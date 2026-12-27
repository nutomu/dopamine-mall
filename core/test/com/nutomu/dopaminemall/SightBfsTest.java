package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayDeque;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #612: MallScreen.updateSightVisited() の局所固定バッファ＋世代スタンプBFSが、
 * 従来の全フロア走査 sightDistances() 相当の可視判定と完全一致することを検証する。
 */
public class SightBfsTest {

    private static void applyReferenceSightVisited(Floor floor, int playerX, int playerY) {
        int[][] dist = new int[floor.w][floor.h];
        for (int x = 0; x < floor.w; x++) {
            for (int y = 0; y < floor.h; y++) {
                dist[x][y] = -1;
            }
        }
        if (floor.isWalkable(playerX, playerY)) {
            ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
            dist[playerX][playerY] = 0;
            queue.add(new int[]{playerX, playerY});
            int[] dx = {1, 1, 0, -1, -1, -1, 0, 1};
            int[] dy = {1, 0, 1, 1, -1, 0, -1, -1};
            while (!queue.isEmpty()) {
                int[] cur = queue.poll();
                int d = dist[cur[0]][cur[1]];
                if (d >= MallScreen.SIGHT) {
                    continue;
                }
                for (int i = 0; i < 8; i++) {
                    int nx = cur[0] + dx[i];
                    int ny = cur[1] + dy[i];
                    if (!floor.isWalkable(nx, ny) || dist[nx][ny] >= 0) {
                        continue;
                    }
                    if (floor.isInUnenteredRoom(nx, ny)) {
                        continue;
                    }
                    dist[nx][ny] = d + 1;
                    queue.add(new int[]{nx, ny});
                }
            }
        }
        for (int x = 0; x < floor.w; x++) {
            for (int y = 0; y < floor.h; y++) {
                if (dist[x][y] >= 0 && dist[x][y] <= MallScreen.SIGHT) {
                    floor.markVisited(x, y);
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dy = -1; dy <= 1; dy++) {
                            int nx = x + dx;
                            int ny = y + dy;
                            if (!floor.inBounds(nx, ny)) {
                                continue;
                            }
                            if (floor.isInUnenteredRoom(nx, ny)
                                    && floor.tiles[nx][ny] != Floor.Tile.WALL) {
                                continue;
                            }
                            floor.markVisited(nx, ny);
                        }
                    }
                }
            }
        }
    }

    private static Floor buildFixtureFloor() {
        Floor f = new Floor(FloorType.TENANT, 30, 24);
        // 外壁
        for (int x = 0; x < f.w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][f.h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < f.h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[f.w - 1][y] = Floor.Tile.WALL;
        }
        // 未入室の部屋（壁＋内部フロア、入口ドアのみ roomId = -1）
        int unenteredId = f.addRoom(10, 4, 18, 10);
        for (int x = 10; x <= 18; x++) {
            f.tiles[x][4] = Floor.Tile.WALL;
            f.tiles[x][10] = Floor.Tile.WALL;
        }
        for (int y = 4; y <= 10; y++) {
            f.tiles[10][y] = Floor.Tile.WALL;
            f.tiles[18][y] = Floor.Tile.WALL;
        }
        f.tiles[14][10] = Floor.Tile.FLOOR;
        f.roomId[14][10] = -1;
        f.doors[14][10] = true;
        assertFalse(f.roomEntered[unenteredId]);

        // 入室済みの部屋
        int enteredId = f.addRoom(2, 13, 8, 19);
        f.roomEntered[enteredId] = true;
        for (int x = 2; x <= 8; x++) {
            f.tiles[x][13] = Floor.Tile.WALL;
            f.tiles[x][19] = Floor.Tile.WALL;
        }
        for (int y = 13; y <= 19; y++) {
            f.tiles[2][y] = Floor.Tile.WALL;
            f.tiles[8][y] = Floor.Tile.WALL;
        }
        f.tiles[5][13] = Floor.Tile.FLOOR;
        f.roomId[5][13] = -1;

        return f;
    }

    private static void assertVisitedMatchesReference(int playerX, int playerY, int initialStamp) {
        Floor ref = buildFixtureFloor();
        Floor actual = buildFixtureFloor();

        applyReferenceSightVisited(ref, playerX, playerY);

        int[] stampBuf = new int[MallScreen.SIGHT_GRID_LEN];
        int[] qx = new int[MallScreen.SIGHT_GRID_LEN];
        int[] qy = new int[MallScreen.SIGHT_GRID_LEN];
        int[] qd = new int[MallScreen.SIGHT_GRID_LEN];
        int nextStamp = MallScreen.updateSightVisited(actual, playerX, playerY, stampBuf, initialStamp, qx, qy, qd);

        assertTrue(nextStamp > 0);
        for (int x = 0; x < ref.w; x++) {
            for (int y = 0; y < ref.h; y++) {
                assertEquals("mismatch at (" + x + "," + y + ") from (" + playerX + "," + playerY + ")",
                        ref.visited[x][y], actual.visited[x][y]);
            }
        }
    }

    @Test
    public void matchesReferenceInCorridorNearRoomsAndEdges() {
        // 未入室部屋のドア前（廊下側）：外壁は見えて内部非壁は暗いまま
        assertVisitedMatchesReference(14, 11, 0);
        // 未入室部屋のドア上
        assertVisitedMatchesReference(14, 10, 1);
        // 入室済み部屋の中
        assertVisitedMatchesReference(5, 16, 2);
        // フロア左上端・右下端付近
        assertVisitedMatchesReference(1, 1, 3);
        assertVisitedMatchesReference(28, 22, 4);
        // 歩行不可タイル（壁上）
        assertVisitedMatchesReference(0, 0, 5);
    }

    @Test
    public void handlesStampOverflowAndMultipleSteps() {
        Floor f = buildFixtureFloor();
        int[] stampBuf = new int[MallScreen.SIGHT_GRID_LEN];
        int[] qx = new int[MallScreen.SIGHT_GRID_LEN];
        int[] qy = new int[MallScreen.SIGHT_GRID_LEN];
        int[] qd = new int[MallScreen.SIGHT_GRID_LEN];

        // MAX_VALUE から次の呼び出しで 1 に巻き戻って正しく動作すること
        int stamp = MallScreen.updateSightVisited(f, 14, 11, stampBuf, Integer.MAX_VALUE, qx, qy, qd);
        assertEquals(1, stamp);
        assertTrue(f.visited[14][11]);
        assertTrue(f.visited[10][10]); // 未入室部屋の外壁は記録される
        assertFalse(f.visited[14][9]); // 未入室部屋の内部非壁は記録されない

        // 連続呼び出しでもバッファが正しく分離されること
        Floor ref = buildFixtureFloor();
        applyReferenceSightVisited(ref, 14, 11);
        applyReferenceSightVisited(ref, 14, 10);
        int stamp2 = MallScreen.updateSightVisited(f, 14, 10, stampBuf, stamp, qx, qy, qd);
        assertEquals(2, stamp2);
        for (int x = 0; x < ref.w; x++) {
            for (int y = 0; y < ref.h; y++) {
                assertEquals("mismatch after 2 steps at (" + x + "," + y + ")",
                        ref.visited[x][y], f.visited[x][y]);
            }
        }
    }
}
