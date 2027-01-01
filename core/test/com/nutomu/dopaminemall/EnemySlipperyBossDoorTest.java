package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #854: 敵の {@link Floor#markEnemySlippery(int, int, int)} が
 * ボス部屋の入口ドア・奥扉・封鎖扉を滑る床にしないことの検証テスト。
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
}
