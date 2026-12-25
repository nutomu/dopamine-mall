package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.Color;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * {@link MallOverlayRenderer} のミニマップ静的レイヤーキャッシュ同期ロジックの単体テスト（Issue #305）。
 * タイル色の判定・未探索の透明扱い・変化なしフレームでの再転送スキップ・
 * 探索拡大／ドア／ギミック／滑る床／表示モード切替時の dirty 検知を検証する。
 */
public class MinimapCacheTest {

    @Test
    public void tileRgbaMatchesExpectedCategoriesAndPriority() {
        Floor floor = new Floor(FloorType.TENANT, 6, 4);
        floor.tiles[0][0] = Floor.Tile.FLOOR;
        floor.tiles[1][0] = Floor.Tile.WALL;
        floor.tiles[2][0] = Floor.Tile.STAIRS;
        floor.tiles[3][0] = Floor.Tile.ESCALATOR;
        floor.tiles[4][0] = Floor.Tile.FLOOR;
        floor.doors[4][0] = true;
        floor.tiles[5][0] = Floor.Tile.FLOOR;
        Floor.Gimmick mine = new Floor.Gimmick(Floor.GimmickKind.MINE, 5, 0);
        floor.gimmicks.add(mine);
        floor.tiles[0][1] = Floor.Tile.FLOOR;
        floor.slippery[0][1] = true;

        // 未探索タイルは常に 0（完全透明）
        assertEquals(0, MallOverlayRenderer.minimapTileRgba(floor, 0, 0, false));
        assertEquals(0, MallOverlayRenderer.minimapTileRgba(floor, 1, 0, true));

        for (int x = 0; x < 6; x++) {
            floor.visited[x][0] = true;
        }
        floor.visited[0][1] = true;

        assertEquals(Color.rgba8888(0.78f, 0.86f, 0.96f, 0.50f),
                MallOverlayRenderer.minimapTileRgba(floor, 0, 0, false));
        assertEquals(Color.rgba8888(0.78f, 0.86f, 0.96f, 0.42f),
                MallOverlayRenderer.minimapTileRgba(floor, 0, 0, true));
        assertEquals(Color.rgba8888(0.45f, 0.42f, 0.58f, 0.60f),
                MallOverlayRenderer.minimapTileRgba(floor, 1, 0, false));
        // Issue #455: 旧 STAIRS タイルもエスカレーターと同一色（緑）へ統一
        assertEquals(Color.rgba8888(0.2f, 0.9f, 0.35f, 0.92f),
                MallOverlayRenderer.minimapTileRgba(floor, 2, 0, false));
        assertEquals(Color.rgba8888(0.2f, 0.9f, 0.35f, 0.90f),
                MallOverlayRenderer.minimapTileRgba(floor, 3, 0, true));
        assertEquals(Color.rgba8888(1f, 0.8f, 0.2f, 0.85f),
                MallOverlayRenderer.minimapTileRgba(floor, 4, 0, false));

        float[] mineColor = MallScreen.gimmickColor(mine);
        assertEquals(Color.rgba8888(mineColor[0], mineColor[1], mineColor[2], 0.92f),
                MallOverlayRenderer.minimapTileRgba(floor, 5, 0, false));
        assertEquals(Color.rgba8888(0.45f, 0.85f, 1f, 0.55f),
                MallOverlayRenderer.minimapTileRgba(floor, 0, 1, false));
    }

    @Test
    public void syncBufferDetectsChangesAndSkipsUnchangedFrames() {
        Floor floor = new Floor(FloorType.TENANT, 5, 4);
        floor.tiles[1][1] = Floor.Tile.FLOOR;
        floor.tiles[2][1] = Floor.Tile.FLOOR;
        floor.tiles[3][1] = Floor.Tile.FLOOR;
        Floor.Gimmick mine = new Floor.Gimmick(Floor.GimmickKind.MINE, 3, 1);
        floor.gimmicks.add(mine);
        floor.visited[1][1] = true;

        int[] cache = new int[floor.w * floor.h];

        // 初回同期（forceFull = true）
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, true));
        // 変化なしフレームでは dirty にならない（GPU再転送スキップ）
        assertFalse(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));

        // 1) 新規タイル探索
        floor.visited[2][1] = true;
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));
        assertFalse(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));

        // 2) 滑る床の発生と消滅
        floor.slippery[2][1] = true;
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));
        assertFalse(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));

        floor.slippery[2][1] = false;
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));
        assertFalse(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));

        // 3) ギミック探索と無効化（地雷爆発など）
        floor.visited[3][1] = true;
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));
        mine.active = false;
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));
        assertEquals(MallOverlayRenderer.minimapTileRgba(floor, 3, 1, false), cache[1 * floor.w + 3]);

        // 4) ドア開閉
        floor.doors[1][1] = true;
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));
        floor.doors[1][1] = false;
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, false, cache, null, false));

        // 5) コンパクト表示 ↔ 全体図オーバーレイ切替（アルファ変化）
        assertTrue(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, true, cache, null, false));
        assertFalse(MallOverlayRenderer.syncMinimapRgbaBuffer(floor, true, cache, null, false));
    }
}
