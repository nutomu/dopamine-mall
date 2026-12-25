package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #354: キャラ足元影の専用影パス（(a4) {@code drawRenderableShadows()}）分離および
 * {@code drawThrowAnimBatchEffects()} の影・本体2ループ分離を検証する単体テスト。
 */
public class ShadowPassSeparationTest {

    private static final float EPS = 1e-4f;

    @Test
    public void shadowWidthForRenderableMatchesAllEntityKinds() {
        // 通常敵
        Enemy mob = new Enemy(Enemy.Kind.SHOPLIFTER, 3, 3, 1, false);
        MallScreen.Renderable rMob = new MallScreen.Renderable();
        rMob.kind = MallScreen.Renderable.KIND_ENEMY;
        rMob.enemy = mob;
        assertEquals(MallScreen.TILE * 0.625f, MallScreen.shadowWidthForRenderable(rMob), EPS);

        // 通常ボス（非巨大）
        Enemy boss = new Enemy(Enemy.Kind.MANAGER, 4, 4, 10, true);
        MallScreen.Renderable rBoss = new MallScreen.Renderable();
        rBoss.kind = MallScreen.Renderable.KIND_ENEMY;
        rBoss.enemy = boss;
        assertEquals(MallScreen.TILE * 0.875f, MallScreen.shadowWidthForRenderable(rBoss), EPS);

        // 巨大ボス（2x2）
        Enemy giant = new Enemy(Enemy.Kind.GIANT_MASCOT, 5, 5, 50, true);
        MallScreen.Renderable rGiant = new MallScreen.Renderable();
        rGiant.kind = MallScreen.Renderable.KIND_ENEMY;
        rGiant.enemy = giant;
        assertEquals(MallScreen.TILE * 1.6f, MallScreen.shadowWidthForRenderable(rGiant), EPS);

        Enemy archangel = new Enemy(Enemy.Kind.ARCHANGEL, 6, 6, 89, true);
        MallScreen.Renderable rArchangel = new MallScreen.Renderable();
        rArchangel.kind = MallScreen.Renderable.KIND_ENEMY;
        rArchangel.enemy = archangel;
        assertEquals(MallScreen.TILE * 1.6f, MallScreen.shadowWidthForRenderable(rArchangel), EPS);

        // NPC
        MallScreen.Renderable rNpc = new MallScreen.Renderable();
        rNpc.kind = MallScreen.Renderable.KIND_NPC;
        rNpc.npc = new DepositNpc.FloorNpc(DepositNpc.NpcKind.BLACKSMITH, 2, 2, false);
        assertEquals(MallScreen.TILE * 0.625f, MallScreen.shadowWidthForRenderable(rNpc), EPS);

        // 主人公
        MallScreen.Renderable rPlayer = new MallScreen.Renderable();
        rPlayer.kind = MallScreen.Renderable.KIND_PLAYER;
        assertEquals(MallScreen.TILE * 0.625f, MallScreen.shadowWidthForRenderable(rPlayer), EPS);
    }

    @Test
    public void shadowWidthForNonCharacterAndNullRenderablesIsZero() {
        assertEquals(0f, MallScreen.shadowWidthForRenderable(null), EPS);

        int[] nonShadowKinds = {
                MallScreen.Renderable.KIND_ITEM,
                MallScreen.Renderable.KIND_WALL,
                MallScreen.Renderable.KIND_TERRAIN,
                MallScreen.Renderable.KIND_CART
        };
        for (int kind : nonShadowKinds) {
            MallScreen.Renderable r = new MallScreen.Renderable();
            r.kind = kind;
            assertEquals("kind=" + kind + " should not draw character shadow",
                    0f, MallScreen.shadowWidthForRenderable(r), EPS);
        }

        MallScreen.Renderable nullEnemy = new MallScreen.Renderable();
        nullEnemy.kind = MallScreen.Renderable.KIND_ENEMY;
        nullEnemy.enemy = null;
        assertEquals(0f, MallScreen.shadowWidthForRenderable(nullEnemy), EPS);

        MallScreen.Renderable nullNpc = new MallScreen.Renderable();
        nullNpc.kind = MallScreen.Renderable.KIND_NPC;
        nullNpc.npc = null;
        assertEquals(0f, MallScreen.shadowWidthForRenderable(nullNpc), EPS);
    }

    @Test
    public void collectRenderablesExtractsExpectedShadowTargetsAndGroundCoords() {
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.loadFloorWithSeed(20261225L);
        screen.enemies.clear();

        // 探索済みタイルに通常敵・ボス・巨大ボスを配置
        int px = screen.playerX;
        int py = screen.playerY;
        Floor f = screen.floor;
        for (int y = Math.max(0, py - 3); y <= Math.min(f.h - 1, py + 3); y++) {
            for (int x = Math.max(0, px - 3); x <= Math.min(f.w - 1, px + 3); x++) {
                f.visited[x][y] = true;
            }
        }

        Enemy mob = new Enemy(Enemy.Kind.SHOPLIFTER, px, py, 1, false);
        Enemy boss = new Enemy(Enemy.Kind.MANAGER, px, py, 10, true);
        Enemy giant = new Enemy(Enemy.Kind.GIANT_MASCOT, px, py, 50, true);
        screen.enemies.add(mob);
        screen.enemies.add(boss);
        screen.enemies.add(giant);

        screen.collectRenderables(0, f.w - 1, 0, f.h - 1);

        List<MallScreen.Renderable> shadowTargets = new ArrayList<MallScreen.Renderable>();
        for (int i = 0; i < screen.renderables.size(); i++) {
            MallScreen.Renderable r = screen.renderables.get(i);
            if (MallScreen.shadowWidthForRenderable(r) > 0f) {
                shadowTargets.add(r);
            }
        }

        // 主人公1 + 敵3（＋フロアにNPCがいればその分）が抽出される
        boolean foundPlayer = false;
        boolean foundMob = false;
        boolean foundBoss = false;
        boolean foundGiant = false;
        for (MallScreen.Renderable r : shadowTargets) {
            if (r.kind == MallScreen.Renderable.KIND_PLAYER) {
                foundPlayer = true;
                assertEquals(px * MallScreen.TILE, r.footX, EPS);
                assertEquals(-py * MallScreen.TILE, r.footY, EPS);
                assertEquals(MallScreen.TILE * 0.625f, MallScreen.shadowWidthForRenderable(r), EPS);
            } else if (r.kind == MallScreen.Renderable.KIND_ENEMY && r.enemy == mob) {
                foundMob = true;
                assertEquals(mob.rx * MallScreen.TILE, r.footX, EPS);
                assertEquals(-mob.ry * MallScreen.TILE, r.footY, EPS);
                assertEquals(MallScreen.TILE * 0.625f, MallScreen.shadowWidthForRenderable(r), EPS);
            } else if (r.kind == MallScreen.Renderable.KIND_ENEMY && r.enemy == boss) {
                foundBoss = true;
                assertEquals(MallScreen.TILE * 0.875f, MallScreen.shadowWidthForRenderable(r), EPS);
            } else if (r.kind == MallScreen.Renderable.KIND_ENEMY && r.enemy == giant) {
                foundGiant = true;
                // 巨大ボスは2x2の横中央・南端行が足元座標
                assertEquals((giant.rx + 0.5f) * MallScreen.TILE, r.footX, EPS);
                assertEquals(-(giant.ry + 1f) * MallScreen.TILE, r.footY, EPS);
                assertEquals(MallScreen.TILE * 1.6f, MallScreen.shadowWidthForRenderable(r), EPS);
            }
        }
        assertTrue("player shadow should be collected", foundPlayer);
        assertTrue("mob shadow should be collected", foundMob);
        assertTrue("boss shadow should be collected", foundBoss);
        assertTrue("giant boss shadow should be collected", foundGiant);
    }

    @Test
    public void throwAnimShadowWidthMatchesRollingAndFlyingSizes() {
        assertEquals(MallScreen.TILE * 0.56f, MallScreen.throwAnimDrawSize(true), EPS);
        assertEquals(MallScreen.TILE * 0.48f, MallScreen.throwAnimDrawSize(false), EPS);
        assertEquals(MallScreen.TILE * 0.56f * 0.72f, MallScreen.throwAnimShadowWidth(true), EPS);
        assertEquals(MallScreen.TILE * 0.48f * 0.72f, MallScreen.throwAnimShadowWidth(false), EPS);
    }

    @Test
    public void renderPassesDrawShadowsBeforeBodiesAndNoPerCharacterShadowCallRemains()
            throws IOException {
        File srcFile = new File("core/src/com/nutomu/dopaminemall/MallScreen.java");
        if (!srcFile.exists()) {
            srcFile = new File("src/com/nutomu/dopaminemall/MallScreen.java");
        }
        assertTrue("MallScreen.java should be locatable for pass-order verification", srcFile.exists());
        String src = new String(Files.readAllBytes(srcFile.toPath()), StandardCharsets.UTF_8);

        // render() 内で collectRenderables -> drawRenderableShadows -> drawRenderable の順に呼ばれる
        int collectIdx = src.indexOf("collectRenderables(x0, x1, y0, y1);");
        int shadowPassIdx = src.indexOf("drawRenderableShadows();", collectIdx);
        int bodyPassIdx = src.indexOf("drawRenderable(renderables.get(i), bob);", shadowPassIdx);
        assertTrue("collectRenderables call not found", collectIdx >= 0);
        assertTrue("drawRenderableShadows should run after collectRenderables",
                shadowPassIdx > collectIdx);
        assertTrue("drawRenderable loop should run after drawRenderableShadows",
                bodyPassIdx > shadowPassIdx);

        // drawCharacter / drawNpc / drawPlayer 内に個別の sprites.drawShadow 呼び出しが残っていない
        String drawCharacterBody = extractMethodBody(src, "private void drawCharacter(Enemy e)");
        String drawNpcBody = extractMethodBody(src, "private void drawNpc(DepositNpc.FloorNpc npc)");
        String drawPlayerBody = extractMethodBody(src, "private void drawPlayer(float bob)");
        assertFalse("drawCharacter should not call sprites.drawShadow directly",
                drawCharacterBody.contains("sprites.drawShadow("));
        assertFalse("drawNpc should not call sprites.drawShadow directly",
                drawNpcBody.contains("sprites.drawShadow("));
        assertFalse("drawPlayer should not call sprites.drawShadow directly",
                drawPlayerBody.contains("sprites.drawShadow("));

        // drawThrowAnimBatchEffects 内で影ループの後にアイテム本体ループが分離されている
        String throwBody = extractMethodBody(src, "private void drawThrowAnimBatchEffects()");
        int firstFor = throwBody.indexOf("for (int i = 0; i < activeThrowAnims.size(); i++)");
        int secondFor = throwBody.indexOf("for (int i = 0; i < activeThrowAnims.size(); i++)",
                firstFor + 1);
        assertTrue("drawThrowAnimBatchEffects should separate shadow and item loops",
                firstFor >= 0 && secondFor > firstFor);
        String shadowLoop = throwBody.substring(firstFor, secondFor);
        String itemLoop = throwBody.substring(secondFor);
        assertTrue("first throw loop should draw shadows", shadowLoop.contains("sprites.drawShadow("));
        assertFalse("first throw loop should not fetch itemTexture",
                shadowLoop.contains("sprites.itemTexture("));
        assertTrue("second throw loop should draw item textures",
                itemLoop.contains("sprites.itemTexture("));
        assertFalse("second throw loop should not draw shadows",
                itemLoop.contains("sprites.drawShadow("));
    }

    private static String extractMethodBody(String src, String signature) {
        int start = src.indexOf(signature);
        assertTrue("method not found: " + signature, start >= 0);
        int braceStart = src.indexOf('{', start);
        assertTrue("opening brace not found: " + signature, braceStart >= 0);
        int depth = 0;
        for (int i = braceStart; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return src.substring(braceStart, i + 1);
                }
            }
        }
        throw new AssertionError("unclosed method body: " + signature);
    }
}
