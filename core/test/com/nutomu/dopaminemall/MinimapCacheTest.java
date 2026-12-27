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

    @Test
    public void minimapCacheHitChecksFloorOverlayVersionAndSize() {
        Floor floor = new Floor(FloorType.TENANT, 6, 4);
        floor.tiles[1][1] = Floor.Tile.FLOOR;
        int v0 = floor.minimapVersion();

        // 同一フロア・同一表示モード・同一バージョン・同一サイズはキャッシュヒット
        assertTrue(MallOverlayRenderer.isMinimapCacheHit(floor, false, v0, 6, 4, floor, false));

        // 1) markVisited: 初回は version が進みミス、2回目は変化なし
        floor.markVisited(1, 1);
        assertEquals(v0 + 1, floor.minimapVersion());
        assertFalse(MallOverlayRenderer.isMinimapCacheHit(floor, false, v0, 6, 4, floor, false));
        int v1 = floor.minimapVersion();
        floor.markVisited(1, 1);
        assertEquals(v1, floor.minimapVersion());
        assertTrue(MallOverlayRenderer.isMinimapCacheHit(floor, false, v1, 6, 4, floor, false));

        // 2) slippery 動的更新（設置で dirty、延長のみは維持、期限切れ解除で dirty）
        floor.markEnemySlippery(1, 1, 2);
        int v2 = floor.minimapVersion();
        assertEquals(v1 + 1, v2);
        floor.markEnemySlippery(1, 1, 2);
        assertEquals(v2, floor.minimapVersion());
        assertEquals(0, floor.tickTemporarySlippery());
        assertEquals(v2, floor.minimapVersion());
        assertEquals(1, floor.tickTemporarySlippery());
        int v3 = floor.minimapVersion();
        assertEquals(v2 + 1, v3);

        // 3) blockedByObject 更新経路（addSpanningSprite / clearSpanningSprites）
        assertTrue(floor.addSpanningSprite(
                new Floor.SpanningSprite("obj", 1, 1, 1, 1, true)));
        int v4 = floor.minimapVersion();
        assertEquals(v3 + 1, v4);
        floor.clearSpanningSprites();
        int v5 = floor.minimapVersion();
        assertTrue(v5 > v4);

        // 4) markMinimapDirty（地雷・スイッチ等の無効化通知用）
        floor.markMinimapDirty();
        assertEquals(v5 + 1, floor.minimapVersion());

        // 5) fullOverlay 切替・サイズ不一致でミス
        assertFalse(MallOverlayRenderer.isMinimapCacheHit(floor, false, floor.minimapVersion(), 6, 4, floor, true));
        assertFalse(MallOverlayRenderer.isMinimapCacheHit(floor, false, floor.minimapVersion(), 5, 4, floor, false));
        assertFalse(MallOverlayRenderer.isMinimapCacheHit(floor, false, floor.minimapVersion(), 6, 5, floor, false));

        // 6) 直接書き換えで markMinimapDirty() を呼び忘れても、フロア切替（参照不一致）で必ず再同期対象になる
        Floor otherFloor = new Floor(FloorType.TENANT, 6, 4);
        otherFloor.visited[1][1] = true; // markMinimapDirty() 未呼び出し
        assertEquals(0, otherFloor.minimapVersion());
        assertFalse(MallOverlayRenderer.isMinimapCacheHit(floor, false, 0, 6, 4, otherFloor, false));
    }

    @Test
    public void facilityDiscoveredCacheTracksVisitedTiles() {
        Floor floor = new Floor(FloorType.TENANT, 6, 6);
        floor.facilities.add(new FacilityPlacement(Facility.INFO_DESK, 1, 1, 2, 2));
        floor.facilities.add(new FacilityPlacement(Facility.FOOD_COURT, 4, 4, 5, 5));
        boolean[] discovered = new boolean[2];

        MallOverlayRenderer.syncFacilityDiscoveredCache(floor, discovered);
        assertFalse(discovered[0]);
        assertFalse(discovered[1]);

        floor.markVisited(2, 2);
        MallOverlayRenderer.syncFacilityDiscoveredCache(floor, discovered);
        assertTrue(discovered[0]);
        assertFalse(discovered[1]);
    }
}
