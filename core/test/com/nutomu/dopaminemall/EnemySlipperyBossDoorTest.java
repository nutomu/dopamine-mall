package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #854, #895: 敵の {@link Floor#markEnemySlippery(int, int, int)} が
 * ボス部屋の入口ドア・奥扉・封鎖扉およびボス部屋・奥の小部屋の内側を滑る床にしないことの検証テスト。
 */
public class EnemySlipperyBossDoorTest {

    @Test
    public void markEnemySlipperyIgnoresBossEntranceExitAndSealedDoors() {
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        f.hasBossRoom = true;
        f.bossDoorX = 4;
        f.bossDoorY = 5;
        f.hasBossExitRoom = true;
        f.bossExitDoorX = 8;
        f.bossExitDoorY = 5;

        f.markEnemySlippery(f.bossDoorX, f.bossDoorY);
        f.markEnemySlippery(f.bossExitDoorX, f.bossExitDoorY);
        assertFalse("ボス部屋入口ドアは滑る床にならないこと",
                f.slippery[f.bossDoorX][f.bossDoorY]);
        assertFalse("ボス部屋奥扉は滑る床にならないこと",
                f.slippery[f.bossExitDoorX][f.bossExitDoorY]);

        // 封鎖状態でも滑る床にならないこと
        f.bossEntranceSealed = true;
        f.bossExitDoorLocked = true;
        f.markEnemySlippery(f.bossDoorX, f.bossDoorY, 10);
        f.markEnemySlippery(f.bossExitDoorX, f.bossExitDoorY, 10);
        assertFalse("封鎖中のボス入口ドアは滑る床にならないこと",
                f.slippery[f.bossDoorX][f.bossDoorY]);
        assertFalse("施錠中のボス奥扉は滑る床にならないこと",
                f.slippery[f.bossExitDoorX][f.bossExitDoorY]);

        // 隣接する通常の床は従来どおり滑る床になること
        f.markEnemySlippery(f.bossDoorX - 1, f.bossDoorY);
        assertTrue("入口ドア外の通常床は滑る床になること",
                f.slippery[f.bossDoorX - 1][f.bossDoorY]);
    }

    @Test
    public void markEnemySlipperyIgnoresBossRoomAndBossExitRoomInteriorIssue895() {
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        f.hasBossRoom = true;
        f.bossRoomX0 = 5;
        f.bossRoomY0 = 3;
        f.bossRoomX1 = 7;
        f.bossRoomY1 = 7;
        f.bossDoorX = 4;
        f.bossDoorY = 5;
        f.hasBossExitRoom = true;
        f.bossExitX0 = 9;
        f.bossExitY0 = 4;
        f.bossExitX1 = 10;
        f.bossExitY1 = 6;
        f.bossExitDoorX = 8;
        f.bossExitDoorY = 5;

        // ボス部屋内側（入口直後・中央・四隅）および奥の小部屋内側はいずれも滑る床にならないこと
        int[][] protectedTiles = {
                {5, 5}, {6, 5}, {5, 3}, {7, 7},
                {9, 5}, {10, 4}, {10, 6}
        };
        for (int[] tile : protectedTiles) {
            f.markEnemySlippery(tile[0], tile[1]);
            f.markEnemySlippery(tile[0], tile[1], 10);
            assertFalse("ボス部屋／奥の小部屋内側 (" + tile[0] + "," + tile[1] + ") は滑る床にならないこと",
                    f.slippery[tile[0]][tile[1]]);
            assertEquals("ボス部屋／奥の小部屋内側の残りターンは0のままであること",
                    0, f.slipperyRemainingTurns[tile[0]][tile[1]]);
        }

        // 歪み清掃員が入口ドア上から4方向拡散（SLIPPERY_SPREAD）してもボス部屋内側へ漏れないこと
        int[][] spread = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        f.markEnemySlippery(f.bossDoorX, f.bossDoorY);
        for (int[] d : spread) {
            f.markEnemySlippery(f.bossDoorX + d[0], f.bossDoorY + d[1]);
        }
        assertFalse("入口ドア上は滑る床にならないこと", f.slippery[f.bossDoorX][f.bossDoorY]);
        assertFalse("入口ドア直後のボス部屋内側へ滑る床が漏れないこと", f.slippery[5][5]);
        assertTrue("入口ドア外の通常床は従来どおり滑る床になること", f.slippery[3][5]);
    }
}
