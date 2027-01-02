package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #886: {@link DepositNpc#pickSpawnTile} がドア・ボスドア・ドア直前および
 * 4方向到達性を分断する橋マスを避けて配置することを検証する。
 */
public class DepositNpcSpawnConnectivityTest {

    private static final int[] DX4 = {1, -1, 0, 0};
    private static final int[] DY4 = {0, 0, 1, -1};

    /** 静的歩行可能マス（既存NPC除く）でのスタート地点からの4方向到達可能マス数を数える。 */
    private static int countReachable4Dir(Floor f, List<DepositNpc.FloorNpc> npcs) {
        if (!f.inBounds(f.startX, f.startY) || !f.isWalkable(f.startX, f.startY)) {
            return 0;
        }
        boolean[][] blocked = new boolean[f.w][f.h];
        if (npcs != null) {
            for (int i = 0; i < npcs.size(); i++) {
                DepositNpc.FloorNpc npc = npcs.get(i);
                if (f.inBounds(npc.x, npc.y)) {
                    blocked[npc.x][npc.y] = true;
                }
            }
        }
        if (blocked[f.startX][f.startY]) {
            return 0;
        }
        boolean[][] seen = new boolean[f.w][f.h];
        int[] qx = new int[f.w * f.h];
        int[] qy = new int[f.w * f.h];
        int head = 0;
        int tail = 0;
        seen[f.startX][f.startY] = true;
        qx[tail] = f.startX;
        qy[tail] = f.startY;
        tail++;
        while (head < tail) {
            int cx = qx[head];
            int cy = qy[head];
            head++;
            for (int d = 0; d < 4; d++) {
                int nx = cx + DX4[d];
                int ny = cy + DY4[d];
                if (!f.inBounds(nx, ny) || seen[nx][ny] || blocked[nx][ny] || !f.isWalkable(nx, ny)) {
                    continue;
                }
                seen[nx][ny] = true;
                qx[tail] = nx;
                qy[tail] = ny;
                tail++;
            }
        }
        return tail;
    }

    private static boolean isDoorOrBossDoor(Floor f, int x, int y) {
        if (f.doors[x][y]) {
            return true;
        }
        return (f.hasBossRoom && x == f.bossDoorX && y == f.bossDoorY)
                || (f.hasBossExitRoom && x == f.bossExitDoorX && y == f.bossExitDoorY)
                || f.isSealedBossDoor(x, y);
    }

    @Test
    public void avoidsDoorAndDoorAdjacentInSmallRoomWithFlankingObjects() {
        // 通路(y=1) → ドア(4,2) → 両脇を棚で挟まれた入口直後(4,3) → 奥の部屋(2..6, 4..5)
        Floor f = new Floor(FloorType.TENANT, 9, 8);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = Floor.Tile.WALL;
                f.roomId[x][y] = -1;
            }
        }
        // 外の通路とスタート
        f.tiles[4][1] = Floor.Tile.FLOOR;
        f.startX = 4;
        f.startY = 1;
        // ドア
        f.tiles[4][2] = Floor.Tile.FLOOR;
        f.doors[4][2] = true;
        // 部屋内側 (2..6, 3..5)
        for (int x = 2; x <= 6; x++) {
            for (int y = 3; y <= 5; y++) {
                f.tiles[x][y] = Floor.Tile.FLOOR;
                f.roomId[x][y] = 0;
            }
        }
        // ドア直後の両脇を棚で挟む → (4,3) にNPCが立つと8方向でも入室不可になる
        f.tiles[2][3] = Floor.Tile.SHELF;
        f.tiles[3][3] = Floor.Tile.SHELF;
        f.tiles[5][3] = Floor.Tile.SHELF;
        f.tiles[6][3] = Floor.Tile.SHELF;

        int before = countReachable4Dir(f, Collections.<DepositNpc.FloorNpc>emptyList());
        DepositNpc mgr = new DepositNpc();
        for (int seed = 0; seed < 50; seed++) {
            int[] pos = mgr.pickSpawnTile(f, Collections.<Enemy>emptyList(),
                    Collections.<Item>emptyList(), Collections.<int[]>emptyList(),
                    new Random(seed), true);
            assertNotNull("seed=" + seed, pos);
            assertFalse("must not spawn on door", pos[0] == 4 && pos[1] == 2);
            assertFalse("must not spawn on door-adjacent bottleneck (4,3)", pos[0] == 4 && pos[1] == 3);
            List<DepositNpc.FloorNpc> placed = Collections.singletonList(
                    new DepositNpc.FloorNpc(DepositNpc.NpcKind.BLACKSMITH, pos[0], pos[1], false));
            assertEquals("4-dir reachability must remain intact (seed=" + seed + ")",
                    before - 1, countReachable4Dir(f, placed));
        }
    }

    @Test
    public void avoidsBridgeTileThatDisconnectsFloor() {
        // 左右2区画を1マスの橋 (4,3) だけで接続した開放フロア（SUPERMARKET型）
        Floor f = new Floor(FloorType.SUPERMARKET, 9, 7);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = Floor.Tile.WALL;
                f.roomId[x][y] = -1;
            }
        }
        // 左区画: (1..3, 2..4)
        for (int x = 1; x <= 3; x++) {
            for (int y = 2; y <= 4; y++) {
                f.tiles[x][y] = Floor.Tile.FLOOR;
            }
        }
        // 橋マス: (4, 3)
        f.tiles[4][3] = Floor.Tile.FLOOR;
        // 右区画: (5..7, 2..4)
        for (int x = 5; x <= 7; x++) {
            for (int y = 2; y <= 4; y++) {
                f.tiles[x][y] = Floor.Tile.FLOOR;
            }
        }
        f.startX = 1;
        f.startY = 3;

        int before = countReachable4Dir(f, Collections.<DepositNpc.FloorNpc>emptyList());
        DepositNpc mgr = new DepositNpc();
        for (int seed = 0; seed < 50; seed++) {
            int[] pos = mgr.pickSpawnTile(f, Collections.<Enemy>emptyList(),
                    Collections.<Item>emptyList(), Collections.<int[]>emptyList(),
                    new Random(seed), false);
            assertNotNull("seed=" + seed, pos);
            assertFalse("must not spawn on bridge tile (4,3)", pos[0] == 4 && pos[1] == 3);
            List<DepositNpc.FloorNpc> placed = Collections.singletonList(
                    new DepositNpc.FloorNpc(DepositNpc.NpcKind.TRADER, pos[0], pos[1], false));
            assertEquals("4-dir reachability must remain intact (seed=" + seed + ")",
                    before - 1, countReachable4Dir(f, placed));
        }
    }

    @Test
    public void excludesBossDoorAndNormalDoorEvenInGuaranteeFallback() {
        Floor f = new Floor(FloorType.SUPERMARKET, 7, 7);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.tiles[x][y] = Floor.Tile.WALL;
                f.roomId[x][y] = -1;
            }
        }
        f.tiles[1][3] = Floor.Tile.FLOOR;
        f.startX = 1;
        f.startY = 3;
        // 通常ドア (2,3)、ボス入口ドア (3,3)、ボス奥扉 (4,3)、通常床 (5,3)
        f.tiles[2][3] = Floor.Tile.FLOOR;
        f.doors[2][3] = true;
        f.tiles[3][3] = Floor.Tile.FLOOR;
        f.hasBossRoom = true;
        f.bossDoorX = 3;
        f.bossDoorY = 3;
        f.tiles[4][3] = Floor.Tile.FLOOR;
        f.hasBossExitRoom = true;
        f.bossExitDoorX = 4;
        f.bossExitDoorY = 3;
        // (5,3) だけ唯一の有効マスだがアイテム占有にして最終フォールバックへ落とす
        f.tiles[5][3] = Floor.Tile.FLOOR;
        List<Item> blockingItems = Collections.singletonList(new Item(Item.Kind.DRINK, 5, 3));

        DepositNpc mgr = new DepositNpc();
        int[] pos = mgr.pickSpawnTile(f, Collections.<Enemy>emptyList(),
                blockingItems, Collections.<int[]>emptyList(), new Random(1L), true);
        assertNotNull("guarantee fallback must find non-door tile", pos);
        assertEquals(5, pos[0]);
        assertEquals(3, pos[1]);
        assertFalse(isDoorOrBossDoor(f, pos[0], pos[1]));
    }

    @Test
    public void regressionSeedsMaintain4DirReachability() {
        int[] floors = {3, 43, 46, 52, 8};
        long[] seeds = {3197992L, 43229668L, 46087126L, 52087126L, 8134640L};
        for (int i = 0; i < floors.length; i++) {
            int fl = floors[i];
            long seed = seeds[i];
            Floor floor = FloorGenerator.generate(fl, seed);
            int before = countReachable4Dir(floor, Collections.<DepositNpc.FloorNpc>emptyList());
            DepositNpc mgr = new DepositNpc();
            mgr.spawnForFloor(floor, fl, false, Collections.<Enemy>emptyList(),
                    Collections.<Item>emptyList(), Collections.<int[]>emptyList(),
                    new Random(seed ^ 0x1234567L));
            List<DepositNpc.FloorNpc> npcs = mgr.floorNpcs();
            for (int j = 0; j < npcs.size(); j++) {
                DepositNpc.FloorNpc npc = npcs.get(j);
                assertFalse("NPC must not spawn on door (" + fl + "F seed=" + seed + ")",
                        isDoorOrBossDoor(floor, npc.x, npc.y));
            }
            int after = countReachable4Dir(floor, npcs);
            assertEquals("4-dir reachability broken on " + fl + "F seed=" + seed,
                    before - npcs.size(), after);
        }
    }

    @Test
    public void multiFloorSweepPreserves4DirReachabilityAndAvoidsDoors() {
        int totalSpawned = 0;
        for (int fl = 1; fl <= 90; fl += 3) {
            for (int s = 0; s < 5; s++) {
                long seed = 1000000L * fl + s * 7919L + 17L;
                Floor floor = FloorGenerator.generate(fl, seed);
                boolean boss = floor.hasBossRoom;
                int before = countReachable4Dir(floor, Collections.<DepositNpc.FloorNpc>emptyList());
                DepositNpc mgr = new DepositNpc();
                mgr.spawnForFloor(floor, fl, boss, Collections.<Enemy>emptyList(),
                        Collections.<Item>emptyList(), Collections.<int[]>emptyList(),
                        new Random(seed ^ 0x1234567L));
                List<DepositNpc.FloorNpc> npcs = mgr.floorNpcs();
                totalSpawned += npcs.size();
                for (int j = 0; j < npcs.size(); j++) {
                    DepositNpc.FloorNpc npc = npcs.get(j);
                    assertFalse("NPC on door at " + fl + "F seed=" + seed,
                            isDoorOrBossDoor(floor, npc.x, npc.y));
                }
                int after = countReachable4Dir(floor, npcs);
                assertEquals("4-dir reachability broken at " + fl + "F seed=" + seed,
                        before - npcs.size(), after);
            }
        }
        assertTrue("Expected at least some NPCs to spawn in sweep", totalSpawned > 0);
    }
}
