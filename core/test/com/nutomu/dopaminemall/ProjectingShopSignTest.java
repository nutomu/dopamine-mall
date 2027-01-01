package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #481: 店舗看板の袖看板突出（入口脇から入口開口の上部へ横突出＋上層オーバーレイパス）の単体テスト。
 */
public class ProjectingShopSignTest {

    @Test
    public void projectDirectionFollowsAdjacentDoorSide() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        f.doors[5][4] = true;

        // 西側の壁 (4, 4) → 東隣 (5, 4) がドアなので右突出 (+1)
        assertEquals(1, MallScreen.shopSignProjectDirection(f, 4, 4));
        // 東側の壁 (6, 4) → 西隣 (5, 4) がドアなので左突出 (-1)
        assertEquals(-1, MallScreen.shopSignProjectDirection(f, 6, 4));
        // ドアに隣接しない壁 (2, 4) → 0（フォールバック）
        assertEquals(0, MallScreen.shopSignProjectDirection(f, 2, 4));
        // 範囲外・null 安全性
        assertEquals(0, MallScreen.shopSignProjectDirection(null, 4, 4));
        assertEquals(0, MallScreen.shopSignProjectDirection(f, -1, 4));
        assertEquals(0, MallScreen.shopSignProjectDirection(f, 10, 4));
    }

    @Test
    public void overlayGateAppliesOnlyToShopSignsAdjacentToDoor() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        f.doors[5][4] = true;

        int[] shopSigns = {
            MallScreen.DECAL_SIGN_BOUTIQUE,
            MallScreen.DECAL_SIGN_GENERAL,
            MallScreen.DECAL_SIGN_CAFE,
            MallScreen.DECAL_SIGN_BOOKSTORE
        };
        for (int sign : shopSigns) {
            assertTrue("Shop sign adjacent to east door must use overlay pass",
                    MallScreen.shouldDrawShopSignAsOverlay(f, 4, 4, sign));
            assertTrue("Shop sign adjacent to west door must use overlay pass",
                    MallScreen.shouldDrawShopSignAsOverlay(f, 6, 4, sign));
            assertFalse("Shop sign with no adjacent door must fall back to flat wall draw",
                    MallScreen.shouldDrawShopSignAsOverlay(f, 2, 4, sign));
        }

        // 汎用看板・ポスター・ショーウィンドウは通常壁デカールパスのまま
        int[] nonShopSigns = {
            -1,
            MallScreen.DECAL_POSTER,
            MallScreen.DECAL_SIGN,
            MallScreen.DECAL_WINDOW,
            MallScreen.DECAL_WINDOW_BOUTIQUE,
            MallScreen.DECAL_POSTER_BOUTIQUE
        };
        for (int decal : nonShopSigns) {
            assertFalse("Non-shop-sign decal must not use projecting overlay pass",
                    MallScreen.shouldDrawShopSignAsOverlay(f, 4, 4, decal));
        }
    }

    @Test
    public void projectingBoundsAnchorToWallEdgeAndExtendOverDoorwaySymmetrically() {
        float px = 500f;
        float py = 300f;
        float expectedW = MallScreen.TILE * MallScreen.SHOP_SIGN_DECAL_SCALE;
        float expectedH = MallScreen.WALL_DECO_H * MallScreen.SHOP_SIGN_DECAL_SCALE;
        float expectedY = (py - MallScreen.TILE / 2f) + MallScreen.WALL_DECO_H - expectedH;
        float wallLeft = px - MallScreen.TILE / 2f;
        float wallRight = px + MallScreen.TILE / 2f;

        float[] rightRect = new float[4];
        MallScreen.computeProjectingShopSignBounds(px, py, 1, rightRect);
        assertEquals(wallRight - MallScreen.SHOP_SIGN_BRACKET_INSET, rightRect[0], 0.001f);
        assertEquals(expectedY, rightRect[1], 0.001f);
        assertEquals(expectedW, rightRect[2], 0.001f);
        assertEquals(expectedH, rightRect[3], 0.001f);
        // 東隣の入口開口 [wallRight .. wallRight + TILE] 内に収まり、反対側の壁まで届かない
        float rightProtrusion = (rightRect[0] + rightRect[2]) - wallRight;
        assertTrue("Right projection must extend into east doorway", rightProtrusion > 0f);
        assertTrue("Right projection must stay within doorway opening", rightProtrusion < MallScreen.TILE);

        float[] leftRect = new float[4];
        MallScreen.computeProjectingShopSignBounds(px, py, -1, leftRect);
        assertEquals(wallLeft - expectedW + MallScreen.SHOP_SIGN_BRACKET_INSET, leftRect[0], 0.001f);
        assertEquals(expectedY, leftRect[1], 0.001f);
        assertEquals(expectedW, leftRect[2], 0.001f);
        assertEquals(expectedH, leftRect[3], 0.001f);
        // 西隣の入口開口 [wallLeft - TILE .. wallLeft] 内に収まり、左右の突出量が一致する
        float leftProtrusion = wallLeft - leftRect[0];
        assertEquals("Left and right doorway protrusion distances must match",
                rightProtrusion, leftProtrusion, 0.001f);
        assertTrue("Left projection must stay within doorway opening", leftProtrusion < MallScreen.TILE);
    }

    @Test
    public void generatedLowerMallShopSignsAlwaysProjectIntoAdjacentDoorway() {
        int shopSignCount = 0;
        for (int floorNum = 1; floorNum <= 30; floorNum++) {
            Floor f = FloorGenerator.generate(floorNum, 4810L + floorNum * 31L);
            int[][] decoKind = new int[f.w][f.h];
            int[][] decoSlice = new int[f.w][f.h];
            int[][] decalKind = new int[f.w][f.h];
            MallScreen.computeWallDeco(f, decoKind, decoSlice);
            MallScreen.computeWallDecals(f, decoKind, decalKind);

            for (int x = 0; x < f.w; x++) {
                for (int y = 0; y < f.h; y++) {
                    int decal = decalKind[x][y];
                    if (LowerMallStyle.isShopSignDecal(decal)) {
                        shopSignCount++;
                        assertTrue("Placed shop sign must render via projecting overlay on floor "
                                + floorNum + " at (" + x + "," + y + ")",
                                MallScreen.shouldDrawShopSignAsOverlay(f, x, y, decal));
                        int dir = MallScreen.shopSignProjectDirection(f, x, y);
                        assertTrue("Project direction must be +1 or -1", dir == 1 || dir == -1);
                        int doorX = x + dir;
                        assertTrue("Sign must project toward an actual door tile at ("
                                + doorX + "," + y + ")",
                                f.inBounds(doorX, y) && f.doors[doorX][y]);
                    }
                }
            }
        }
        assertTrue("Expected shop signs across generated lower-mall floors", shopSignCount > 0);
    }
}
