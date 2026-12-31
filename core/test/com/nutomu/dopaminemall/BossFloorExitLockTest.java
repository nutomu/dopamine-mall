package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #487（ボスフロアでボス未撃破のままエスカレーター／跳ね上げ床で次階へ進めない制御）の単体テスト。
 */
public class BossFloorExitLockTest {

    private static final int[] ALL_BOSS_FLOORS = {
            10, 20, 30, 40, 50, 60, 65, 70, 75, 80, 85, 90
    };

    @Test
    public void exitLockedWhileBossAliveOnBossFloorAndUnlockedAfterDefeat() {
        Enemy boss = new Enemy(Enemy.Kind.PART_TIMER, 5, 5, 9, true);
        Enemy mob = new Enemy(Enemy.Kind.SHOPLIFTER, 2, 2, 9);
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(mob);
        enemies.add(boss);

        // ボスフロアでボス生存中は封鎖される
        assertTrue(MallScreen.hasAliveBoss(enemies));
        assertTrue(MallScreen.isExitLockedByBoss(true, enemies));

        // 通常フロアでは封鎖されない
        assertFalse(MallScreen.isExitLockedByBoss(false, enemies));

        // ボスのHPが0になった状態（撃破済み）では開放される
        boss.hp = 0;
        assertFalse(MallScreen.hasAliveBoss(enemies));
        assertFalse(MallScreen.isExitLockedByBoss(true, enemies));

        // ボスがリストから除去され通常敵のみ残っている状態でも開放される
        enemies.remove(boss);
        assertFalse(MallScreen.isExitLockedByBoss(true, enemies));
        assertFalse(MallScreen.isExitLockedByBoss(true, Collections.<Enemy>emptyList()));
        assertFalse(MallScreen.isExitLockedByBoss(true, null));
    }

    @Test
    public void escalatorRenderTintDarkensWhenLockedAndRestoresWhenUnlocked() {
        float[] lockedLower = MallScreen.escalatorRenderTint(9, true);
        float[] unlockedLower = MallScreen.escalatorRenderTint(9, false);
        assertTrue("Locked escalator tint should be darker than lower tier",
                lockedLower[0] < unlockedLower[0] && lockedLower[1] < unlockedLower[1]);

        float[] lockedMid = MallScreen.escalatorRenderTint(59, true);
        assertEquals(lockedLower[0], lockedMid[0], 0.001f);
        assertEquals(lockedLower[1], lockedMid[1], 0.001f);
        assertEquals(lockedLower[2], lockedMid[2], 0.001f);

        float[] unlockedMid = MallScreen.escalatorRenderTint(59, false);
        float[] tierMid = MallScreen.escalatorTierTint(59);
        assertEquals(tierMid[0], unlockedMid[0], 0.001f);
        assertEquals(tierMid[1], unlockedMid[1], 0.001f);
        assertEquals(tierMid[2], unlockedMid[2], 0.001f);

        float[] unlockedUpper = MallScreen.escalatorRenderTint(89, false);
        float[] tierUpper = MallScreen.escalatorTierTint(89);
        assertEquals(tierUpper[0], unlockedUpper[0], 0.001f);
        assertEquals(tierUpper[1], unlockedUpper[1], 0.001f);
        assertEquals(tierUpper[2], unlockedUpper[2], 0.001f);
    }

    @Test
    public void bossFloorsNeverSpawnLaunchGimmickAcrossAllTwelveBossFloors() {
        long[] seeds = {1L, 42L, 123L, 999L, 7777L, 314159L};
        for (int floorNum : ALL_BOSS_FLOORS) {
            assertTrue("Expected boss floor: " + floorNum, Enemy.isBossFloor(floorNum));
            for (long masterSeed : seeds) {
                Floor floor = FloorGenerator.generate(floorNum, FloorGenerator.floorSeed(masterSeed, floorNum));
                for (Floor.Gimmick g : floor.gimmicks) {
                    assertNotEquals("LAUNCH gimmick must not spawn on boss floor " + floorNum
                            + " (seed=" + masterSeed + ")",
                            Floor.GimmickKind.LAUNCH, g.kind);
                }
            }
        }
    }

    @Test
    public void localizationContainsBossLockAndUnlockMessagesInBothLanguages() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String lockedJa = Localization.t("msg.stairs_boss_locked");
            String unlockedJa = Localization.t("msg.boss_defeated_exit_unlocked");
            String launchLockedJa = Localization.t("msg.gimmick_launch_boss_locked");
            assertTrue(lockedJa.contains("エスカレーター") && lockedJa.contains("ボス"));
            assertTrue(unlockedJa.contains("エスカレーター"));
            assertTrue(launchLockedJa.contains("ボス") && launchLockedJa.contains("跳ね上げ床"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            String lockedEn = Localization.t("msg.stairs_boss_locked");
            String unlockedEn = Localization.t("msg.boss_defeated_exit_unlocked");
            String launchLockedEn = Localization.t("msg.gimmick_launch_boss_locked");
            assertTrue(lockedEn.toLowerCase().contains("escalator") && lockedEn.toLowerCase().contains("boss"));
            assertTrue(unlockedEn.toLowerCase().contains("escalator"));
            assertTrue(launchLockedEn.toLowerCase().contains("boss"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void mallScreenSourceEnforcesBossExitLockAcrossAllAscentPaths() throws IOException {
        File root = resolveRepoRoot();
        String src = readUtf8(new File(root, "core/src/com/nutomu/dopaminemall/MallScreen.java"));
        assertTrue("openStairsConfirm/ascendStairs/LAUNCH must guard with isExitLockedByBoss()",
                src.contains("if (isExitLockedByBoss())"));
        assertTrue("Boss defeat should announce escalator unlock",
                src.contains("msg.boss_defeated_exit_unlocked"));
        assertTrue("drawTerrain should use escalatorRenderTint",
                src.contains("escalatorRenderTint(floorNumber, isExitLockedByBoss())"));
    }

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, "core/src/com/nutomu/dopaminemall/MallScreen.java").isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, "core/src/com/nutomu/dopaminemall/MallScreen.java").isFile()) {
            return parent;
        }
        throw new IllegalStateException("Could not locate repo root from " + cwd);
    }

    private static String readUtf8(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            br.close();
        }
        return sb.toString();
    }
}
