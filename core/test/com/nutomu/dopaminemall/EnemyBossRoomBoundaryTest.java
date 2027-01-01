package com.nutomu.dopaminemall;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #876: 敵側の近接攻撃判定がボス部屋境界をまたがないこと（
 * 入口ドア越しにボスや通常敵から一方的に殴られないこと）の検証テスト。
 */
public class EnemyBossRoomBoundaryTest {

    private static Floor makeBossRoomFloor() {
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        f.hasBossRoom = true;
        f.bossRoomX0 = 5;
        f.bossRoomY0 = 3;
        f.bossRoomX1 = 9;
        f.bossRoomY1 = 7;
        f.bossDoorX = 4;
        f.bossDoorY = 5;
        return f;
    }

    @Test
    public void isSameBossRoomSideBlocksCrossBoundaryAndAllowsSameSide() {
        Floor f = makeBossRoomFloor();
        Enemy.Kind anyKind = Enemy.Kind.values()[0];

        // ボス部屋直内側 (5,5) にいる敵と、入口ドア (4,5) 上のプレイヤー
        Enemy innerEnemy = new Enemy(anyKind, 5, 5, 10, true);
        assertTrue(f.isInBossRoom(innerEnemy.x, innerEnemy.y));
        assertFalse(f.isInBossRoom(f.bossDoorX, f.bossDoorY));
        assertFalse("ボス部屋内の敵から入口ドア上への近接攻撃は遮断されること",
                MallScreen.isSameBossRoomSide(f, innerEnemy, f.bossDoorX, f.bossDoorY));

        // 入口ドア (4,5) 上の通常敵と、ボス部屋内縁 (5,5) のプレイヤー
        Enemy doorEnemy = new Enemy(anyKind, f.bossDoorX, f.bossDoorY, 10, false);
        assertFalse("入口ドア上の敵からボス部屋内縁への近接攻撃は遮断されること",
                MallScreen.isSameBossRoomSide(f, doorEnemy, 5, 5));

        // 同一領域内（両方部屋内／両方部屋外）は許可
        assertTrue("両方ボス部屋内なら近接攻撃を許可すること",
                MallScreen.isSameBossRoomSide(f, innerEnemy, 6, 5));
        assertTrue("両方ボス部屋外なら近接攻撃を許可すること",
                MallScreen.isSameBossRoomSide(f, doorEnemy, 3, 5));

        // ボス部屋なしフロア / null フロアは許可
        Floor normal = new Floor(FloorType.TENANT, 12, 12);
        normal.hasBossRoom = false;
        assertTrue("ボス部屋なしフロアでは常に許可すること",
                MallScreen.isSameBossRoomSide(normal, innerEnemy, f.bossDoorX, f.bossDoorY));
        assertTrue("null フロアでは常に許可すること",
                MallScreen.isSameBossRoomSide(null, innerEnemy, f.bossDoorX, f.bossDoorY));
    }

    @Test
    public void mallScreenGuardsAllThreeEnemyMeleeSitesWithIsSameBossRoomSide() throws Exception {
        Path p = Paths.get("src/com/nutomu/dopaminemall/MallScreen.java");
        if (!Files.exists(p)) {
            p = Paths.get("core/src/com/nutomu/dopaminemall/MallScreen.java");
        }
        String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);

        int count = 0;
        int idx = 0;
        while ((idx = src.indexOf("isSameBossRoomSide(floor, e, playerX, playerY)", idx)) >= 0) {
            count++;
            idx += 10;
        }
        assertEquals("fastEnemyTurn / confusedEnemyAct / enemyAct の3か所すべてが isSameBossRoomSide でガードされること",
                3, count);
    }
}
