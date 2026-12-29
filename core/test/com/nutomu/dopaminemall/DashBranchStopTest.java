package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #712（直進ダッシュで通路の十字路・T字路などの分岐で止まらない問題の修正）の検証テスト。
 */
public class DashBranchStopTest {

    /** 全面 WALL で初期化したテスト用フロアを返す（roomId はすべて -1＝通路側）。 */
    private static Floor walledFloor(int w, int h) {
        Floor floor = new Floor(FloorType.TENANT, w, h);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                floor.tiles[x][y] = Floor.Tile.WALL;
            }
        }
        return floor;
    }

    @Test
    public void stopsAtCorridorCrossroadHorizontalAndVertical() {
        // 横方向の1マス通路 (y=4) と縦方向の1マス通路 (x=4) が交差する十字路
        Floor floor = walledFloor(9, 9);
        for (int i = 1; i <= 7; i++) {
            floor.tiles[i][4] = Floor.Tile.FLOOR;
            floor.tiles[4][i] = Floor.Tile.FLOOR;
        }

        // 東向き (3,4) -> (4,4) で十字路に到達
        assertTrue("1マス通路から十字路に入ったとき停止すること（横移動）",
                MallScreen.isDashBranch(floor, 4, 4, 1, 0, 3, 4));
        // 北向き (4,5) -> (4,4) で十字路に到達
        assertTrue("1マス通路から十字路に入ったとき停止すること（縦移動）",
                MallScreen.isDashBranch(floor, 4, 4, 0, -1, 4, 5));
    }

    @Test
    public void stopsAtCorridorBothSidesTJunction() {
        // 西から東へ進み (4,4) で突き当たり、上下両側に開いているT字路
        Floor floor = walledFloor(9, 9);
        for (int x = 1; x <= 4; x++) {
            floor.tiles[x][4] = Floor.Tile.FLOOR;
        }
        for (int y = 2; y <= 6; y++) {
            floor.tiles[4][y] = Floor.Tile.FLOOR;
        }

        assertTrue("1マス通路から両側開口T字路に入ったとき停止すること",
                MallScreen.isDashBranch(floor, 4, 4, 1, 0, 3, 4));
    }

    @Test
    public void stopsAtCorridorSingleSideOpeningAndCorner() {
        // 横通路 (y=4) の (4,4) で上側 (4,3) だけが開いている片側分岐
        Floor floor = walledFloor(9, 9);
        for (int x = 1; x <= 7; x++) {
            floor.tiles[x][4] = Floor.Tile.FLOOR;
        }
        floor.tiles[4][3] = Floor.Tile.FLOOR;

        assertTrue("1マス通路で片側に新規開口が現れたら停止すること",
                MallScreen.isDashBranch(floor, 4, 4, 1, 0, 3, 4));
        // 分岐のない直進区間では止まらない
        assertFalse("分岐のない1マス通路直進では停止しないこと",
                MallScreen.isDashBranch(floor, 3, 4, 1, 0, 2, 4));
    }

    @Test
    public void stopsWhenOppositeSideOpensInCorridorAfterOneSideAlreadyOpen() {
        // 通路側で、前マス (3,4) では上側だけ開いており、現マス (4,4) で下側も新規に開いたケース
        Floor floor = walledFloor(9, 9);
        for (int x = 1; x <= 6; x++) {
            floor.tiles[x][4] = Floor.Tile.FLOOR;
        }
        floor.tiles[3][3] = Floor.Tile.FLOOR;
        floor.tiles[4][3] = Floor.Tile.FLOOR;
        floor.tiles[4][5] = Floor.Tile.FLOOR;

        assertTrue("通路側で片側開口済みから逆側も新規開口したら停止すること",
                MallScreen.isDashBranch(floor, 4, 4, 1, 0, 3, 4));
    }

    @Test
    public void doesNotStopInWideCorridorWhereBothSidesWereAlreadyOpen() {
        // 3マス幅の通路（roomId = -1）の中央行 (y=4) を直進
        Floor floor = walledFloor(9, 9);
        for (int x = 1; x <= 7; x++) {
            for (int y = 3; y <= 5; y++) {
                floor.tiles[x][y] = Floor.Tile.FLOOR;
            }
        }

        assertFalse("前マスから両側とも開いている広い通路の直進では停止しないこと",
                MallScreen.isDashBranch(floor, 4, 4, 1, 0, 3, 4));
    }

    @Test
    public void doesNotStopInsideRoomOpenSpaceOrLeavingPillar() {
        // 部屋 (1..7, 1..7) 内の移動と、柱 (3,3) の横を通過した直後
        Floor floor = walledFloor(9, 9);
        for (int x = 1; x <= 7; x++) {
            for (int y = 1; y <= 7; y++) {
                floor.tiles[x][y] = Floor.Tile.FLOOR;
            }
        }
        floor.addRoom(1, 1, 7, 7);
        // 部屋内の柱（通行不可）
        floor.tiles[3][3] = Floor.Tile.WALL;

        // 部屋内の開けた空間直進 (5,4) -> (6,4)
        assertFalse("部屋内の開けた空間移動では停止しないこと",
                MallScreen.isDashBranch(floor, 6, 4, 1, 0, 5, 4));
        // 柱 (3,3) の横 (3,4) から離れた瞬間 (4,4): prev=(false,true) -> side=(true,true) だが部屋内なので止めない
        assertFalse("部屋内で柱の横から離れた瞬間（両側開口）では誤停止しないこと",
                MallScreen.isDashBranch(floor, 4, 4, 1, 0, 3, 4));
    }

    @Test
    public void doesNotTreatBlockedFurnitureAsOpening() {
        // 1マス通路の横 (4,3) が SHELF、(4,5) が blockedByObject で塞がれているケース
        Floor floor = walledFloor(9, 9);
        for (int x = 1; x <= 7; x++) {
            floor.tiles[x][4] = Floor.Tile.FLOOR;
        }
        floor.tiles[4][3] = Floor.Tile.SHELF;
        floor.tiles[4][5] = Floor.Tile.FLOOR;
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite("test_obj", 4, 5, 1, 1, true)));

        assertFalse("開口先が通行不可の家具・什器で塞がれている場合は開口扱いにしないこと",
                MallScreen.isDashBranch(floor, 4, 4, 1, 0, 3, 4));
    }

    @Test
    public void diagonalDashIsNeverTreatedAsBranch() {
        Floor floor = walledFloor(9, 9);
        for (int i = 1; i <= 7; i++) {
            floor.tiles[i][4] = Floor.Tile.FLOOR;
            floor.tiles[4][i] = Floor.Tile.FLOOR;
        }
        floor.tiles[3][3] = Floor.Tile.FLOOR;

        assertFalse("斜めダッシュは分岐判定の対象外であること",
                MallScreen.isDashBranch(floor, 4, 4, 1, 1, 3, 3));
        assertFalse("斜めダッシュ（右上）も分岐判定の対象外であること",
                MallScreen.isDashBranch(floor, 4, 4, 1, -1, 3, 5));
    }
}
