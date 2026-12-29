package com.nutomu.dopaminemall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import org.junit.Test;

/**
 * Issue #534: 複数マスにまたがる画像（SpanningSprite）基盤の単体テスト。
 * 通行不可フラグ、配置制約（階段・出入口保護）、経路探索、ミニマップ反映、
 * セーブ／ロード時の占有フラグ再構築、画面端カリング、visited／未入室暗色化、
 * 南端基準 Y ソート前後関係、描画矩形計算を検証する。
 */
public class SpanningSpriteTest {

    private static final float EPS = 1e-4f;

    @Test
    public void solidPlacementBlocksFootprintAndNonSolidKeepsWalkable() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        Floor.SpanningSprite solid = new Floor.SpanningSprite("fountain_3x2", 2, 3, 3, 2, true);
        assertTrue(f.addSpanningSprite(solid));

        for (int ty = 3; ty <= 4; ty++) {
            for (int tx = 2; tx <= 4; tx++) {
                assertTrue("footprint should be blocked", f.isBlockedByObject(tx, ty));
                assertFalse("footprint should not be walkable", f.isWalkable(tx, ty));
            }
        }
        // 隣接マスは通行可能なまま
        assertTrue(f.isWalkable(1, 3));
        assertTrue(f.isWalkable(5, 3));
        assertTrue(f.isWalkable(2, 2));
        assertTrue(f.isWalkable(2, 5));

        // 非solidは通行可能のまま
        Floor.SpanningSprite passable = new Floor.SpanningSprite(
                "carpet_2x2", 6, 3, 2, 2, false, Floor.SpanningLayer.FLOOR, 0f);
        assertTrue(f.addSpanningSprite(passable));
        for (int ty = 3; ty <= 4; ty++) {
            for (int tx = 6; tx <= 7; tx++) {
                assertFalse(f.isBlockedByObject(tx, ty));
                assertTrue(f.isWalkable(tx, ty));
            }
        }
    }

    @Test
    public void placementRejectsStairsEscalatorDoorsWallsFurnitureOverlapAndOutOfBounds() {
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        f.tiles[2][2] = Floor.Tile.WALL;
        f.tiles[4][2] = Floor.Tile.SHELF;
        f.tiles[6][2] = Floor.Tile.STAIRS;
        f.stairX = 6;
        f.stairY = 2;
        f.tiles[8][2] = Floor.Tile.ESCALATOR;
        f.escX = 8;
        f.escY = 2;
        f.doors[3][5] = true;
        f.hasBossRoom = true;
        f.bossDoorX = 7;
        f.bossDoorY = 5;

        // 壁・家具に重なる配置は拒否
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", 1, 1, 2, 2, true)));
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", 4, 2, 2, 2, true)));
        // 階段・エスカレーターを塞ぐ配置は拒否
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", 5, 2, 2, 2, true)));
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", 8, 1, 2, 2, true)));
        // ドア・ボス部屋入口を塞ぐ配置は拒否
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", 2, 5, 2, 2, true)));
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", 7, 5, 2, 2, true)));
        // 範囲外は拒否
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", 11, 10, 2, 2, true)));
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj", -1, 8, 2, 2, true)));

        // 正常配置後の重複 solid は拒否
        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("obj_ok", 2, 8, 2, 2, true)));
        assertFalse(f.addSpanningSprite(new Floor.SpanningSprite("obj_dup", 3, 9, 2, 2, true)));
        assertEquals(1, f.spanningSprites.size());
    }

    @Test
    public void pathfindingRoutesAroundSolidSpanningSpriteAndBlocksImpassableWall() {
        Floor f = new Floor(FloorType.TENANT, 7, 5);
        // x=3 の y=1..3 を 1x3 の大型オブジェクトで塞ぐ（y=0 と y=4 のみ迂回可能）
        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("pillar_1x3", 3, 1, 1, 3, true)));

        int[][] dist = f.distancesFrom(1, 2);
        assertEquals(-1, dist[3][1]);
        assertEquals(-1, dist[3][2]);
        assertEquals(-1, dist[3][3]);
        assertTrue("right side should still be reachable via detour", dist[5][2] > 0);
        // 直線距離(4)より遠回りになっていること（斜め移動込みでも中央を通り抜けられない）
        assertTrue(dist[4][2] >= 3);

        // さらに y=0 と y=4 も塞ぐと右側が完全に到達不能になる
        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("top_cap", 3, 0, 1, 1, true)));
        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("bot_cap", 3, 4, 1, 1, true)));
        int[][] blockedDist = f.distancesFrom(1, 2);
        assertEquals(-1, blockedDist[5][2]);
    }

    @Test
    public void minimapReflectsSolidSpanningSpriteAsObstacle() {
        Floor f = new Floor(FloorType.TENANT, 6, 6);
        f.visited[2][2] = true;
        f.visited[4][4] = true;
        int floorColor = MallOverlayRenderer.minimapTileRgba(f, 2, 2, false);

        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("kiosk_2x2", 2, 2, 2, 2, true)));
        int blockedColor = MallOverlayRenderer.minimapTileRgba(f, 2, 2, false);
        int openFloorColor = MallOverlayRenderer.minimapTileRgba(f, 4, 4, false);

        assertNotEquals("solid spanning sprite should render as obstacle color on minimap",
                floorColor, blockedColor);
        assertEquals(floorColor, openFloorColor);
    }

    @Test
    public void saveLoadJsonRoundTripRebuildsBlockedFlagsAndHandlesLegacyEmpty() {
        Floor src = new Floor(FloorType.TENANT, 10, 10);
        assertTrue(src.addSpanningSprite(
                new Floor.SpanningSprite("boutique_rack_3x2", 2, 3, 3, 2, true,
                        Floor.SpanningLayer.OBJECT, -4.5f)));
        assertTrue(src.addSpanningSprite(
                new Floor.SpanningSprite("welcome_rug_2x1", 6, 7, 2, 1, false,
                        Floor.SpanningLayer.FLOOR, 0f)));

        String json = src.serializeSpanningSpritesJson();
        assertTrue(json.contains("boutique_rack_3x2"));
        assertTrue(json.contains("welcome_rug_2x1"));

        // 別フロアへ復元したとき占有フラグが自動再構築されること
        Floor restored = new Floor(FloorType.TENANT, 10, 10);
        restored.restoreSpanningSpritesJson(json);

        assertEquals(2, restored.spanningSprites.size());
        Floor.SpanningSprite r0 = restored.spanningSprites.get(0);
        assertEquals("boutique_rack_3x2", r0.spriteKey);
        assertEquals(2, r0.x);
        assertEquals(3, r0.y);
        assertEquals(3, r0.tileW);
        assertEquals(2, r0.tileH);
        assertTrue(r0.solid);
        assertEquals(Floor.SpanningLayer.OBJECT, r0.layer);
        assertEquals(-4.5f, r0.footOffsetY, EPS);

        Floor.SpanningSprite r1 = restored.spanningSprites.get(1);
        assertEquals("welcome_rug_2x1", r1.spriteKey);
        assertFalse(r1.solid);
        assertEquals(Floor.SpanningLayer.FLOOR, r1.layer);

        // 復元後の通行判定・経路探索が一致
        for (int ty = 3; ty <= 4; ty++) {
            for (int tx = 2; tx <= 4; tx++) {
                assertFalse(restored.isWalkable(tx, ty));
                assertTrue(restored.isBlockedByObject(tx, ty));
            }
        }
        assertTrue(restored.isWalkable(6, 7));
        assertTrue(restored.isWalkable(7, 7));
        int[][] dist = restored.distancesFrom(1, 3);
        assertEquals(-1, dist[3][3]);
        assertTrue(dist[6][7] > 0);

        // 旧セーブ互換（null / 空文字 / 空配列）で例外が出ずクリアされること
        restored.restoreSpanningSpritesJson(null);
        assertEquals(0, restored.spanningSprites.size());
        assertTrue(restored.isWalkable(3, 3));

        restored.restoreSpanningSpritesJson("[]");
        assertEquals(0, restored.spanningSprites.size());
    }

    @Test
    public void gameStateSerializerIncludesSpanningSprites() {
        Floor f = new Floor(FloorType.TENANT, 8, 8);
        assertTrue(f.addSpanningSprite(new Floor.SpanningSprite("display_2x2", 2, 2, 2, 2, true)));

        GameStateSerializer.Snapshot snap = new GameStateSerializer.Snapshot();
        snap.floor = f;
        snap.floorNumber = 1;
        String json = new GameStateSerializer().serialize(snap);
        assertTrue(json.contains("\"spanningSprites\":[{\"spriteKey\":\"display_2x2\""));
    }

    @Test
    public void viewCullingUsesFullFootprintRect() {
        // x=2..4, y=3..4 を占有する 3x2 画像
        Floor.SpanningSprite s = new Floor.SpanningSprite("banner_3x2", 2, 3, 3, 2, true);

        // アンカー (2,3) はビュー左外だが東端 x=4 が rx0=4 に掛かる → 可視
        assertTrue(MallScreen.isSpanningSpriteInView(s, 4, 10, 4, 10));
        // 東端 x=4 が rx0=5 より左 → 不可視
        assertFalse(MallScreen.isSpanningSpriteInView(s, 5, 10, 3, 10));
        // 南端 y=4 が ry0=5 より北 → 不可視
        assertFalse(MallScreen.isSpanningSpriteInView(s, 2, 10, 5, 10));
        // 北端 y=3 が ry1=2 より南 → 不可視
        assertFalse(MallScreen.isSpanningSpriteInView(s, 2, 10, 0, 2));
        // 西端 x=2 が rx1=1 より東 → 不可視
        assertFalse(MallScreen.isSpanningSpriteInView(s, 0, 1, 3, 10));
    }

    @Test
    public void visitedAndUnenteredRoomShadeRulesMatchFootprintConsensus() {
        Floor f = new Floor(FloorType.TENANT, 10, 10);
        int roomId = f.addRoom(2, 2, 5, 5); // 未入室部屋
        Floor.SpanningSprite inside = new Floor.SpanningSprite("inside_2x2", 3, 3, 2, 2, true);

        // 全マス未踏 → 非表示
        assertFalse(MallScreen.isSpanningSpriteVisited(f, inside));
        // 1マスだけ既踏 → 表示
        f.visited[4][4] = true;
        assertTrue(MallScreen.isSpanningSpriteVisited(f, inside));

        // 全マス未入室 → 暗色化 (0.05f)
        assertEquals(0.05f, MallScreen.spanningSpriteRoomShade(f, inside), EPS);

        // 入室済みになると通常明度 (1f)
        f.roomEntered[roomId] = true;
        assertEquals(1f, MallScreen.spanningSpriteRoomShade(f, inside), EPS);

        // 部屋境界をまたぐ場合（一部が廊下＝未入室でない）→ 通常明度 (1f)
        f.roomEntered[roomId] = false;
        Floor.SpanningSprite straddling = new Floor.SpanningSprite("straddle_2x1", 5, 3, 2, 1, true);
        assertEquals(1f, MallScreen.spanningSpriteRoomShade(f, straddling), EPS);
    }

    @Test
    public void collectRenderablesSortsBySouthEdgeAndSkipsFloorLayer() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        Floor f = new Floor(FloorType.TENANT, 12, 12);
        for (int x = 0; x < f.w; x++) {
            for (int y = 0; y < f.h; y++) {
                f.visited[x][y] = true;
            }
        }
        screen.floor = f;
        screen.enemies.clear();
        screen.playerX = 5;
        screen.playerY = 7; // 南端(y=6)より手前
        screen.playerRx = 5f;
        screen.playerRy = 7f;

        // x=4..6, y=5..6（南端行 y=6）のオブジェクト層画像と、床層画像を配置
        Floor.SpanningSprite obj = new Floor.SpanningSprite("sculpture_3x2", 4, 5, 3, 2, true);
        Floor.SpanningSprite rug = new Floor.SpanningSprite(
                "rug_2x2", 1, 1, 2, 2, false, Floor.SpanningLayer.FLOOR, 0f);
        assertTrue(f.addSpanningSprite(obj));
        assertTrue(f.addSpanningSprite(rug));

        Enemy northEnemy = new Enemy(Enemy.Kind.SHOPLIFTER, 5, 5, 1, false); // 南端より奥(y=5)
        Enemy sameRowEnemy = new Enemy(Enemy.Kind.SHOPLIFTER, 7, 6, 1, false); // 南端と同じ行(y=6)
        screen.enemies.add(northEnemy);
        screen.enemies.add(sameRowEnemy);

        screen.collectRenderables(0, f.w - 1, 0, f.h - 1);
        Collections.sort(screen.renderables, MallScreen.RENDERABLE_ORDER);

        int idxObj = -1;
        int idxNorth = -1;
        int idxSameRow = -1;
        int idxPlayer = -1;
        int spanningCount = 0;
        for (int i = 0; i < screen.renderables.size(); i++) {
            MallScreen.Renderable r = screen.renderables.get(i);
            if (r.kind == MallScreen.Renderable.KIND_SPANNING_SPRITE) {
                spanningCount++;
                idxObj = i;
                assertEquals(MallScreen.tileX(5f), r.footX, EPS);
                assertEquals(MallScreen.tileY(6f), r.footY, EPS);
                assertEquals(0f, MallScreen.shadowWidthForRenderable(r), EPS);
            } else if (r.kind == MallScreen.Renderable.KIND_ENEMY && r.enemy == northEnemy) {
                idxNorth = i;
            } else if (r.kind == MallScreen.Renderable.KIND_ENEMY && r.enemy == sameRowEnemy) {
                idxSameRow = i;
            } else if (r.kind == MallScreen.Renderable.KIND_PLAYER) {
                idxPlayer = i;
            }
        }

        // FLOOR レイヤーはオブジェクトパスへ入らない
        assertEquals(1, spanningCount);
        assertTrue(idxObj >= 0 && idxNorth >= 0 && idxSameRow >= 0 && idxPlayer >= 0);
        // 奥の敵(y=5) -> 複数マス画像(南端y=6) -> 同行の敵(y=6, KIND_ENEMY > KIND_SPANNING_SPRITE) -> 手前のプレイヤー(y=7)
        assertTrue("north enemy should draw behind spanning sprite", idxNorth < idxObj);
        assertTrue("same-south-row enemy should draw in front of spanning sprite", idxObj < idxSameRow);
        assertTrue("south player should draw in front of spanning sprite", idxObj < idxPlayer);
    }

    @Test
    public void computeDrawRectMatchesFootprintWidthAndPreservesAspectRatio() {
        Floor.SpanningSprite s = new Floor.SpanningSprite("tall_arch_2x2", 3, 4, 2, 2, true,
                Floor.SpanningLayer.OBJECT, 5f);
        float[] rect = new float[4];
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(s, 200, 300, rect));

        float expectedW = 2f * MallScreen.TILE;
        float expectedH = expectedW * 1.5f;
        float expectedX = MallScreen.tileX(3f) - MallScreen.TILE / 2f;
        float expectedY = MallScreen.tileY(5f) - MallScreen.TILE / 2f + 5f;
        assertEquals(expectedX, rect[0], EPS);
        assertEquals(expectedY, rect[1], EPS);
        assertEquals(expectedW, rect[2], EPS);
        assertEquals(expectedH, rect[3], EPS);

        assertFalse(MallScreen.computeSpanningSpriteDrawRect(null, 100, 100, rect));
        assertFalse(MallScreen.computeSpanningSpriteDrawRect(s, 0, 100, rect));
        assertNotNull(rect);
    }

    @Test
    public void computeDrawRectAppliesOptionAMaxHeightAndPreservesAspectRatio() {
        float[] rect = new float[4];

        // boutique_curtain (2T, 408x347 -> 素では1.70T) は案A上限 1.25T で縮小され、足元中央基準を維持
        Floor.SpanningSprite curtain = new Floor.SpanningSprite("boutique_curtain", 3, 4, 2, 1, true,
                Floor.SpanningLayer.OBJECT, 0f);
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(curtain, 408, 347, rect));
        float expectedCurtainH = 1.25f * MallScreen.TILE;
        float expectedCurtainW = expectedCurtainH * 408f / 347f;
        assertEquals(expectedCurtainH, rect[3], EPS);
        assertEquals(expectedCurtainW, rect[2], EPS);
        assertEquals(MallScreen.spanningSpriteFootX(curtain) - expectedCurtainW / 2f, rect[0], EPS);
        assertEquals(MallScreen.spanningSpriteFootY(curtain) - MallScreen.TILE / 2f, rect[1], EPS);

        // 棚・ラック・マネキン・書店・雑貨系 9種はすべて 1.05T 上限
        String[] tallKeys = {
                "boutique_mannequin", "boutique_rack", "boutique_bag_shelf", "boutique_shoe_shelf",
                "bookstore_shelf", "bookstore_magazine",
                "general_plush", "general_stationery", "general_shelf"
        };
        for (String key : tallKeys) {
            assertEquals("maxHeightFactor for " + key, 1.05f,
                    MallScreen.spanningSpriteMaxHeightFactor(key), EPS);
        }
        Floor.SpanningSprite bookShelf = new Floor.SpanningSprite("bookstore_shelf", 2, 2, 1, 1, true);
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(bookShelf, 204, 326, rect));
        assertEquals(1.05f * MallScreen.TILE, rect[3], EPS);
        assertEquals(1.05f * MallScreen.TILE * 204f / 326f, rect[2], EPS);

        // カフェ系 2T 家具（幅が痩せすぎない上限帯）
        Floor.SpanningSprite cakeCase = new Floor.SpanningSprite("cafe_cake_case", 1, 1, 2, 1, true);
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(cakeCase, 408, 290, rect));
        assertEquals(0.95f * MallScreen.TILE, rect[3], EPS);
        assertTrue("cafe_cake_case width should stay readable", rect[2] > 1.3f * MallScreen.TILE);

        Floor.SpanningSprite cafeCounter = new Floor.SpanningSprite("cafe_counter", 1, 1, 2, 1, true);
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(cafeCounter, 408, 245, rect));
        assertEquals(0.85f * MallScreen.TILE, rect[3], EPS);
        assertTrue("cafe_counter width should stay readable", rect[2] > 1.4f * MallScreen.TILE);

        // テーブル系 2T 家具
        Floor.SpanningSprite cafeTable = new Floor.SpanningSprite("cafe_table", 1, 1, 2, 1, true);
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(cafeTable, 408, 224, rect));
        assertEquals(0.80f * MallScreen.TILE, rect[3], EPS);

        Floor.SpanningSprite bookTable = new Floor.SpanningSprite("bookstore_table", 1, 1, 2, 1, true);
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(bookTable, 408, 173, rect));
        assertEquals(0.80f * MallScreen.TILE, rect[3], EPS);

        // 上限より低いスプライトは拡大されず幅基準を維持
        Floor.SpanningSprite lowRack = new Floor.SpanningSprite("boutique_rack", 1, 1, 2, 1, true);
        assertTrue(MallScreen.computeSpanningSpriteDrawRect(lowRack, 400, 100, rect));
        assertEquals(2f * MallScreen.TILE, rect[2], EPS);
        assertEquals(0.5f * MallScreen.TILE, rect[3], EPS);

        // 未知キー・null は上限なし（0f）
        assertEquals(0f, MallScreen.spanningSpriteMaxHeightFactor("unknown_sprite"), EPS);
        assertEquals(0f, MallScreen.spanningSpriteMaxHeightFactor(null), EPS);
    }

    @Test
    public void restoreSpanningSpritesJsonHandlesMalformedJsonSafely() {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite("display_2x2", 3, 3, 2, 2, true)));
        assertFalse(floor.isWalkable(3, 3));

        // 不正JSON文字列でも例外を投げず空一覧＋占有解除へ安全に復帰する
        floor.restoreSpanningSpritesJson("{broken json[");
        assertTrue(floor.spanningSprites.isEmpty());
        assertTrue(floor.isWalkable(3, 3));
        assertTrue(floor.isWalkable(4, 4));
    }

    @Test
    public void canPushCartRejectsBlockedSpanningSpriteTile() {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite("rack_2x1", 5, 5, 2, 1, true)));
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite(
                "rug_1x1", 5, 3, 1, 1, false, Floor.SpanningLayer.FLOOR, 1.0f)));
        Floor.Cart cart = new Floor.Cart(4, 5);
        floor.carts.add(cart);

        // solid な SpanningSprite 占有マス (5, 5) へは押し込めない
        assertFalse(GimmickLogic.canPushCart(floor, cart, 1, 0, 3, 5, null));
        // 通常床 (4, 4) へは押し込める
        assertTrue(GimmickLogic.canPushCart(floor, cart, 0, -1, 3, 5, null));
        // 非solid の SpanningSprite マス (5, 3) へは押し込める
        Floor.Cart cart2 = new Floor.Cart(4, 3);
        floor.carts.add(cart2);
        assertTrue(GimmickLogic.canPushCart(floor, cart2, 1, 0, 3, 3, null));
    }

    @Test
    public void markEnemySlipperyIgnoresBlockedSpanningSpriteTile() {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite("mannequin_1x1", 4, 4, 1, 1, true)));
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite(
                "rug_1x1", 5, 4, 1, 1, false, Floor.SpanningLayer.FLOOR, 1.0f)));

        floor.markEnemySlippery(4, 4, 5);
        floor.markEnemySlippery(5, 4, 5);
        floor.markEnemySlippery(6, 4, 5);

        assertFalse(floor.slippery[4][4]);
        assertEquals(0, floor.slipperyRemainingTurns[4][4]);
        assertTrue(floor.slippery[5][4]);
        assertEquals(5, floor.slipperyRemainingTurns[5][4]);
        assertTrue(floor.slippery[6][4]);
    }

    @Test
    public void isSuitableLowerPropTileRejectsBlockedSpanningSpriteTile() {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        floor.tiles[4][2] = Floor.Tile.WALL;
        assertTrue(LowerMallStyle.isSuitableLowerPropTile(floor, 4, 3, false));
        assertTrue(LowerMallStyle.isSuitableLowerPropTile(floor, 4, 3, true));

        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite("shelf_2x1", 4, 3, 2, 1, true)));
        assertFalse(LowerMallStyle.isSuitableLowerPropTile(floor, 4, 3, false));
        assertFalse(LowerMallStyle.isSuitableLowerPropTile(floor, 4, 3, true));
        assertFalse(LowerMallStyle.isSuitableLowerPropTile(floor, 5, 3, false));
    }

    @Test
    public void generatedFloorGimmicksAndCartsDoNotOverlapBlockedSpanningSprites() {
        int floorsWithSpanning = 0;
        for (int seed = 1; seed <= 40; seed++) {
            Floor floor = FloorGenerator.generate(1, 1000L + seed);
            boolean hasSolid = false;
            for (Floor.SpanningSprite s : floor.spanningSprites) {
                if (s.solid) {
                    hasSolid = true;
                    break;
                }
            }
            if (hasSolid) {
                floorsWithSpanning++;
            }
            for (Floor.Gimmick g : floor.gimmicks) {
                assertFalse("gimmick overlaps blocked SpanningSprite at seed=" + seed,
                        floor.isBlockedByObject(g.x, g.y));
            }
            for (Floor.Cart c : floor.carts) {
                assertFalse("cart overlaps blocked SpanningSprite at seed=" + seed,
                        floor.isBlockedByObject(c.x, c.y));
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = c.x + dx;
                        int ny = c.y + dy;
                        if (floor.inBounds(nx, ny)) {
                            assertFalse("cart adjacent to blocked SpanningSprite at seed=" + seed,
                                    floor.isBlockedByObject(nx, ny));
                        }
                    }
                }
            }
        }
        assertTrue("expected at least one generated floor with solid SpanningSprites", floorsWithSpanning > 0);
    }

    @Test
    public void bumpMessageKeyAtReturnsBumpObjectForBlockedSpanningSprite() {
        Floor floor = new Floor(FloorType.TENANT, 12, 12);
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite("rack_2x1", 5, 5, 2, 1, true)));
        assertTrue(floor.addSpanningSprite(new Floor.SpanningSprite(
                "rug_1x1", 5, 3, 1, 1, false, Floor.SpanningLayer.FLOOR, 1.0f)));
        floor.tiles[3][3] = Floor.Tile.WALL;

        // solid な SpanningSprite の全占有マスで msg.bump_object を返す
        String key0 = floor.bumpMessageKeyAt(5, 5);
        String key1 = floor.bumpMessageKeyAt(6, 5);
        assertEquals("msg.bump_object", key0);
        assertEquals("msg.bump_object", key1);

        // 壁衝突の3回抑制対象外であること
        assertFalse(NotificationBanner.isWallBumpKey(key0));

        // Localization に登録済みであること（実行順依存を避けて両言語を検証）
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("物があって通れない。", Localization.tOrNull(key0));
            Localization.setLanguage(Localization.Language.ENGLISH);
            assertEquals("Something blocks the way.", Localization.tOrNull(key0));
        } finally {
            Localization.setLanguage(prevLang);
        }

        // 非solid の SpanningSprite・壁・範囲外は従来どおり
        assertEquals("msg.wall_bump", floor.bumpMessageKeyAt(5, 3));
        assertEquals("msg.wall_bump", floor.bumpMessageKeyAt(3, 3));
        assertEquals("msg.wall_bump", floor.bumpMessageKeyAt(-1, 0));
        assertEquals("msg.wall_bump", floor.bumpMessageKeyAt(12, 0));
    }
}
