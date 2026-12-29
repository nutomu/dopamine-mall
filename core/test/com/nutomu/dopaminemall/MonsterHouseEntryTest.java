package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #709: モンスターハウス演出は入り口ではなく一歩部屋に入ってから開始することの検証。
 */
public class MonsterHouseEntryTest {

    /**
     * 外周壁＋中央に1部屋（x=6..12, y=6..12、入り口ドア=(6,9)）を持つテスト用フロアを作成する。
     */
    private static Floor floorWithRoomAndDoor() {
        Floor f = new Floor(FloorType.TENANT, 20, 20);
        for (int x = 0; x < f.w; x++) {
            f.tiles[x][0] = Floor.Tile.WALL;
            f.tiles[x][f.h - 1] = Floor.Tile.WALL;
        }
        for (int y = 0; y < f.h; y++) {
            f.tiles[0][y] = Floor.Tile.WALL;
            f.tiles[f.w - 1][y] = Floor.Tile.WALL;
        }
        f.addRoom(6, 6, 12, 12);
        for (int x = 6; x <= 12; x++) {
            f.tiles[x][6] = Floor.Tile.WALL;
            f.tiles[x][12] = Floor.Tile.WALL;
        }
        for (int y = 6; y <= 12; y++) {
            f.tiles[6][y] = Floor.Tile.WALL;
            f.tiles[12][y] = Floor.Tile.WALL;
        }
        // 入り口（ドア）マスは roomId = -1、doors = true
        f.tiles[6][9] = Floor.Tile.FLOOR;
        f.roomId[6][9] = -1;
        f.doors[6][9] = true;
        return f;
    }

    private static Enemy mobAt(int x, int y) {
        return new Enemy(Enemy.Kind.GUARD_YOUNG, x, y, 1, Enemy.BossRank.NONE, false, 1.0);
    }

    @Test
    public void standingOnDoorTileDoesNotTriggerMonsterHouse() {
        Floor f = floorWithRoomAndDoor();
        f.hasMonsterHouse = true;
        // 入り口マス (6, 9) を含む範囲にモンスターハウスが重なっているケース
        f.mhX0 = 6;
        f.mhX1 = 11;
        f.mhY0 = 7;
        f.mhY1 = 11;
        List<Enemy> enemies = Collections.singletonList(mobAt(8, 9));

        // 入り口マスではまだ部屋が未入室（暗闇）であり演出を開始しない
        assertTrue(f.doors[6][9]);
        assertTrue(f.isInUnenteredRoom(7, 9));
        assertFalse("入り口マスに立っただけではモンスターハウス演出を開始しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 6, 9, false));

        // 入り口から通路側へ引き返しても誤発火しない
        assertFalse("入り口から引き返しても発火しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 5, 9, false));

        // 一歩部屋の中 (7, 9) へ入ると部屋が可視化され演出を開始する
        f.roomEntered[f.roomId[7][9]] = true;
        assertFalse(f.isInUnenteredRoom(7, 9));
        assertTrue("一歩部屋の中へ入ったタイミングで演出を開始する",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 7, 9, false));
    }

    @Test
    public void corridorOutsideDarkMonsterHouseRoomDoesNotPrematurelyTrigger() {
        Floor f = floorWithRoomAndDoor();
        f.hasMonsterHouse = true;
        // 範囲が部屋の壁・入り口をまたいで通路 (5, 9) まで張り出しているが、敵は未入室の暗い部屋内のみ
        f.mhX0 = 5;
        f.mhX1 = 11;
        f.mhY0 = 7;
        f.mhY1 = 11;
        f.markVisited(5, 9);
        List<Enemy> enemies = Collections.singletonList(mobAt(9, 9));

        assertTrue(MallScreen.hasUnenteredRoomInMonsterHouse(f));
        assertFalse("未入室の暗い部屋の外の通路では先行発火しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 5, 9, false));
        assertFalse("入り口マスでも発火しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 6, 9, false));

        // 一歩部屋の中に入れば発火する
        f.roomEntered[f.roomId[7][9]] = true;
        assertTrue("一歩部屋へ入ると発火する",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 7, 9, false));
    }

    @Test
    public void steppingOneTileIntoRoomTriggersEvenIfMhRectStartsDeeperInSameRoom() {
        Floor f = floorWithRoomAndDoor();
        f.hasMonsterHouse = true;
        // 部屋の奥側 (8..11, 7..11) にモンスターハウス領域があり、入り口直後 (7, 9) は矩形の1マス手前
        f.mhX0 = 8;
        f.mhX1 = 11;
        f.mhY0 = 7;
        f.mhY1 = 11;
        List<Enemy> enemies = Collections.singletonList(mobAt(9, 9));

        assertFalse("入り口マスでは発火しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 6, 9, false));

        // 一歩部屋に入った瞬間に部屋全体が可視化されるため、同室内にMH敵がいれば即開始
        f.roomEntered[f.roomId[7][9]] = true;
        assertTrue("一歩部屋に入った瞬間に同室内のモンスターハウスを検知して開始する",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 7, 9, false));
    }

    @Test
    public void reEnteringAfterAnnouncedDoesNotDoubleTrigger() {
        Floor f = floorWithRoomAndDoor();
        f.hasMonsterHouse = true;
        f.mhX0 = 6;
        f.mhX1 = 11;
        f.mhY0 = 7;
        f.mhY1 = 11;
        List<Enemy> enemies = Collections.singletonList(mobAt(8, 9));
        f.roomEntered[f.roomId[7][9]] = true;

        assertTrue(MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 7, 9, false));
        // 一度発火後にドアへ戻って再入室しても二重発火しない
        assertFalse("発火済みなら入り口でも再発火しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 6, 9, true));
        assertFalse("発火済みなら部屋へ再入室しても二重発火しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 7, 9, true));
    }

    @Test
    public void directWarpIntoRoomTriggersImmediately() {
        Floor f = floorWithRoomAndDoor();
        f.hasMonsterHouse = true;
        f.mhX0 = 7;
        f.mhX1 = 11;
        f.mhY0 = 7;
        f.mhY1 = 11;
        List<Enemy> enemies = Collections.singletonList(mobAt(10, 10));

        // ワープで部屋の中央 (9, 9) へ直接着地した場合（updateVisibility で入室済みになる）
        f.roomEntered[f.roomId[9][9]] = true;
        assertTrue("ワープで部屋内へ直接入った場合は入室時点で演出を開始する",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 9, 9, false));
    }

    @Test
    public void openFloorMonsterHouseStillTriggersOnEntry() {
        Floor f = new Floor(FloorType.SUPERMARKET, 20, 20);
        f.hasMonsterHouse = true;
        f.mhX0 = 8;
        f.mhX1 = 12;
        f.mhY0 = 8;
        f.mhY1 = 12;
        List<Enemy> enemies = Collections.singletonList(mobAt(10, 10));

        assertFalse("範囲外では発火しない",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 7, 10, false));
        assertTrue("未入室部屋を含まないオープンエリアでは範囲内に入った時点で発火する",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 8, 10, false));
    }

    @Test
    public void corridorWithVisibleMonsterHouseEnemyTriggersEvenIfUnenteredRoomOverlaps() {
        Floor f = floorWithRoomAndDoor();
        f.hasMonsterHouse = true;
        f.mhX0 = 4;
        f.mhX1 = 10;
        f.mhY0 = 7;
        f.mhY1 = 11;
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(mobAt(9, 9)); // 未入室部屋内
        enemies.add(mobAt(4, 9)); // 通路側（可視）
        f.markVisited(4, 9);
        f.markVisited(5, 9);

        assertTrue("通路側に可視済みのモンスターハウス敵がいる場合は通路侵入時に発火する",
                MallScreen.shouldTriggerMonsterHouseEntry(f, enemies, 5, 9, false));
    }
}
