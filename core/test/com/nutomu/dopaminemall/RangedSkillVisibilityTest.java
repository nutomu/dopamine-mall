package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #857: 未入室の暗い部屋内にいる敵（{@code enemyVisible == false}）が
 * 視界外から遠距離直線スキル（メダル投げ・石化視線・雷撃）を発動できないことの検証テスト。
 */
public class RangedSkillVisibilityTest {

    private static Floor makeOpenFloorWithUnenteredRoom() {
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        for (int x = 0; x < 12; x++) {
            for (int y = 0; y < 12; y++) {
                boolean border = (x == 0 || y == 0 || x == 11 || y == 11);
                f.tiles[x][y] = border ? Floor.Tile.WALL : Floor.Tile.FLOOR;
            }
        }
        // 未入室部屋 (5..9, 4..8): visited は false のまま
        f.addRoom(5, 4, 9, 8);
        return f;
    }

    @Test
    public void rangedStraightSkillBlockedWhenEnemyNotVisibleAndAllowedWhenVisible() {
        Floor f = makeOpenFloorWithUnenteredRoom();
        int playerX = 2;
        int playerY = 6;
        Enemy e = new Enemy(Enemy.Kind.BASILISK, 6, 6, 5);
        List<Enemy> enemies = Collections.singletonList(e);

        // 幾何的には直線距離4で射程内・遮蔽なし
        assertTrue(ProjectileAndCartLogic.canThrowStraightTo(
                f, e.x, e.y, playerX, playerY, 2, MallScreen.PETRIFY_GAZE_RANGE, enemies, e));

        // 未入室で視認されていない状態（enemyVisible == false）では3スキル射程すべて不発
        assertFalse("MEDAL_THROW は視界外で発動しないこと",
                MallScreen.canUseRangedStraightSkill(
                        f, e, playerX, playerY, Item.Kind.MEDAL.throwRange, enemies, false));
        assertFalse("PETRIFY_GAZE は視界外で発動しないこと",
                MallScreen.canUseRangedStraightSkill(
                        f, e, playerX, playerY, MallScreen.PETRIFY_GAZE_RANGE, enemies, false));
        assertFalse("LIGHTNING_BOLT は視界外で発動しないこと",
                MallScreen.canUseRangedStraightSkill(
                        f, e, playerX, playerY, MallScreen.LIGHTNING_BOLT_RANGE, enemies, false));

        // 視認済み（enemyVisible == true）であれば従来どおり発動可能
        assertTrue("MEDAL_THROW は視界内で発動できること",
                MallScreen.canUseRangedStraightSkill(
                        f, e, playerX, playerY, Item.Kind.MEDAL.throwRange, enemies, true));
        assertTrue("PETRIFY_GAZE は視界内で発動できること",
                MallScreen.canUseRangedStraightSkill(
                        f, e, playerX, playerY, MallScreen.PETRIFY_GAZE_RANGE, enemies, true));
        assertTrue("LIGHTNING_BOLT は視界内で発動できること",
                MallScreen.canUseRangedStraightSkill(
                        f, e, playerX, playerY, MallScreen.LIGHTNING_BOLT_RANGE, enemies, true));
    }

    @Test
    public void rangedStraightSkillStillRespectsWallObstructionWhenVisible() {
        Floor f = makeOpenFloorWithUnenteredRoom();
        int playerX = 2;
        int playerY = 6;
        Enemy e = new Enemy(Enemy.Kind.BASILISK, 6, 6, 5);
        List<Enemy> enemies = Collections.singletonList(e);
        f.tiles[4][6] = Floor.Tile.WALL;

        assertFalse("視界内でも壁で遮られていれば発動しないこと",
                MallScreen.canUseRangedStraightSkill(
                        f, e, playerX, playerY, MallScreen.PETRIFY_GAZE_RANGE, enemies, true));
    }
}
