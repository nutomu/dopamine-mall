package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

import java.util.ArrayList;
import java.util.List;

/**
 * デバッグメニュー・{@code __gameState} 状態オーバーレイ・スプライト確認デバッグ画面の描画を担当するクラス。
 * {@link MallScreen} の描画責務を段階的に分離するために作成（Issue #56）。
 */
final class MallDebugRenderer {

    /** スプライト確認画面で方向・行・フレームからスプライト名を解決するコールバック。 */
    interface SpriteNameProvider {
        String spriteName(int dir, int row, int frame);
    }

    /** デバッグメニュー描画用の再利用データ。 */
    static final class DebugMenuState {
        List<String> rows;
        int debugMenuIndex;
        int floorNumber;
        int turn;
        int inventorySize;
        long masterSeed;
        Floor floor;
        float dopamine;
        int dopamineBoostPercent;
        float fpsAvg;
        float fpsMin;
        float frameMsMax;
    }

    /** {@code __gameState} 画面オーバーレイ描画用の再利用データ。 */
    static final class StateOverlayData {
        String buildVersion;
        boolean titleScreen;
        boolean gameOver;
        String subScreen;
        boolean japanese;
        int floorNumber;
        int turn;
        Floor floor;
        long masterSeed;
        int playerX;
        int playerY;
        int playerFacing;
        int playerLevel;
        int playerExp;
        int playerHp;
        int playerMaxHp;
        int playerAttack;
        int playerDefense;
        int playerGold;
        float dopamine;
        List<Enemy> enemies;
        int inventorySize;
        Item equippedWeapon;
        Item equippedArmor;
        List<String> menuOptions;
        int menuFocus;
        boolean animating;
        String lastAction;
        boolean lastActionAccepted;
        List<String> recentEvents;
        String message;
        String announcement;
    }

    private final OrthographicCamera camera;
    private final SpriteBatch batch;
    private final ShapeRenderer shapes;
    private final GlyphLayout layout;

    /** 再利用バッファ（デバッグ表示時の毎フレーム割り当てを抑制）。 */
    private final List<String> overlayLines = new ArrayList<String>(16);
    private final StringBuilder sb = new StringBuilder(128);

    MallDebugRenderer(OrthographicCamera camera, SpriteBatch batch,
                      ShapeRenderer shapes, GlyphLayout layout) {
        this.camera = camera;
        this.batch = batch;
        this.shapes = shapes;
        this.layout = layout;
    }

    /** デバッグメニューの描画（中央パネル。持ち物一覧と同じ様式）。 */
    void drawDebugMenu(DebugMenuState s) {
        float cx = camera.position.x;
        float cy = camera.position.y;
        float panelW = 700;
        float lineH = 30;
        List<String> rows = s.rows;
        // 行：見出し＋状態5行＋案内1行＋項目行。
        int lines = 7 + rows.size();
        float panelH = 30 + lines * lineH + 16;
        float x0 = cx - panelW / 2f;
        float y0 = cy + panelH / 2f;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.85f);
        shapes.rect(x0, y0 - panelH, panelW, panelH);
        // 選んでいる項目のハイライト（項目行の背景を薄い黄色にする）。
        float selBaseline = y0 - 26 - (7 + s.debugMenuIndex) * lineH;
        shapes.setColor(1f, 0.85f, 0.2f, 0.25f);
        shapes.rect(x0 + 8, selBaseline - 21, panelW - 16, lineH);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        BitmapFont hudFont = Fonts.hudFont;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        float ty = y0 - 26;
        hudFont.setColor(Color.YELLOW);
        hudFont.draw(batch, "DEBUG MENU  (N/Esc: close)", x0 + 16, ty);
        ty -= lineH;
        hudFont.setColor(Color.WHITE);
        hudFont.draw(batch, "floor " + s.floorNumber + "  turn " + s.turn
                + "  inv " + s.inventorySize + "/" + MallScreen.MAX_INVENTORY, x0 + 16, ty);
        ty -= lineH;
        hudFont.draw(batch, "masterSeed: " + s.masterSeed, x0 + 16, ty);
        ty -= lineH;
        hudFont.draw(batch, "floorSeed: " + (s.floor != null ? String.valueOf(s.floor.seed) : "null"),
                x0 + 16, ty);
        ty -= lineH;
        // ドーパミン（現在値と100%超え補正。調整確認用）。
        hudFont.draw(batch, "dopamine " + GameStateSerializer.fmt1(s.dopamine) + "%"
                + "  boost +" + s.dopamineBoostPercent + "% ATK / -"
                + s.dopamineBoostPercent + "% DEF", x0 + 16, ty);
        ty -= lineH;
        // FPS（直近約5秒の平均・最低・最遅フレーム。著しい低下の確認用）。
        hudFont.draw(batch, "fps " + GameStateSerializer.fmt1(s.fpsAvg)
                + "  min " + GameStateSerializer.fmt1(s.fpsMin)
                + "  worst " + GameStateSerializer.fmt1(s.frameMsMax) + "ms", x0 + 16, ty);
        ty -= lineH;
        hudFont.setColor(Color.LIGHT_GRAY);
        hudFont.draw(batch, "Up/Down: select  Left/Right: change  Enter: apply", x0 + 16, ty);
        for (int i = 0; i < rows.size(); i++) {
            ty -= lineH;
            if (i == s.debugMenuIndex) {
                hudFont.setColor(Color.YELLOW);
                hudFont.draw(batch, "> " + rows.get(i), x0 + 16, ty);
            } else {
                hudFont.setColor(Color.WHITE);
                hudFont.draw(batch, "  " + rows.get(i), x0 + 16, ty);
            }
        }
        batch.end();
    }

    /** {@code __gameState} の画面オーバーレイ（O で切替）。スナップショットと同じ項目を
     * 人間が読める行で表示する。スクリーンショットから状態を読めるようにする
     * デバッグ表示で、表示のみ。HUD の下の左側に半透明のパネルで出す。 */
    void drawStateOverlay(StateOverlayData s) {
        overlayLines.clear();
        overlayLines.add("__gameState  (O: hide)");
        overlayLines.add("build: " + s.buildVersion);
        overlayLines.add("screen: " + (s.titleScreen ? "title" : (s.gameOver ? "gameover" : "playing"))
                + "  sub: " + s.subScreen
                + "  lang: " + (s.japanese ? "ja" : "en"));
        overlayLines.add("floor: " + s.floorNumber + "  turn: " + s.turn
                + "  seed: " + (s.floor != null ? String.valueOf(s.floor.seed) : "null")
                + "  masterSeed: " + s.masterSeed);
        overlayLines.add("player: (" + s.playerX + "," + s.playerY + ") facing " + s.playerFacing
                + "  lv " + s.playerLevel + " exp " + s.playerExp
                + "  hp " + s.playerHp + "/" + s.playerMaxHp
                + "  atk " + s.playerAttack + "  def " + s.playerDefense + "  gold " + s.playerGold
                + "  dopamine " + GameStateSerializer.fmt1(s.dopamine) + "%");
        sb.setLength(0);
        sb.append("enemies: ").append(s.enemies.size()).append("  ");
        int shown = Math.min(3, s.enemies.size());
        for (int i = 0; i < shown; i++) {
            Enemy e = s.enemies.get(i);
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(e.kind.name()).append('(').append(e.x).append(',').append(e.y)
                    .append(")hp").append(e.hp);
        }
        if (s.enemies.size() > shown) {
            sb.append(" ...");
        }
        overlayLines.add(sb.toString());
        overlayLines.add("inventory: " + s.inventorySize
                + "  weapon: " + (s.equippedWeapon != null ? s.equippedWeapon.kind.label() : "-")
                + "  armor: " + (s.equippedArmor != null ? s.equippedArmor.kind.label() : "-"));
        sb.setLength(0);
        sb.append("menu: ");
        if (s.menuOptions.isEmpty()) {
            sb.append('-');
        } else {
            sb.append('[');
            for (int i = 0; i < s.menuOptions.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(s.menuOptions.get(i));
            }
            sb.append(']');
        }
        sb.append("  focus: ").append(s.menuFocus);
        overlayLines.add(sb.toString());
        if (s.floor != null) {
            overlayLines.add("stairs: (" + s.floor.stairX + "," + s.floor.stairY + ")"
                    + "  escalator: (" + s.floor.escX + "," + s.floor.escY + ")");
        } else {
            overlayLines.add("stairs: null  escalator: null");
        }
        overlayLines.add("animating: " + s.animating + "  gameOver: " + s.gameOver);
        overlayLines.add("lastAction: " + (s.lastAction.isEmpty() ? "-" : s.lastAction)
                + "  accepted: " + s.lastActionAccepted);
        sb.setLength(0);
        sb.append("recentEvents: ");
        if (s.recentEvents.isEmpty()) {
            sb.append('-');
        } else {
            for (int i = 0; i < s.recentEvents.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(s.recentEvents.get(i));
            }
        }
        overlayLines.add(sb.toString());
        overlayLines.add("msg: " + (s.message.isEmpty() ? "-" : s.message));
        overlayLines.add("announce: " + (s.announcement.isEmpty() ? "-" : s.announcement));

        float topY = camera.position.y + MallScreen.VIEW_H / 2f;
        float leftX = camera.position.x - MallScreen.VIEW_W / 2f;
        float panelLeft = leftX + 16;
        // Q40：上部HUD帯は廃止されたので、パネルは画面の上端から8px空けて置く。
        float panelTop = topY - 8;
        float panelWidth = 1000;
        float lineH = 28;
        float panelHeight = 16 + overlayLines.size() * lineH;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.75f);
        shapes.rect(panelLeft - 12, panelTop - panelHeight, panelWidth + 24, panelHeight);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        BitmapFont hudFont = Fonts.hudFont;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        float y = panelTop - 24;
        for (int i = 0; i < overlayLines.size(); i++) {
            hudFont.setColor(i == 0 ? Color.YELLOW : Color.WHITE);
            hudFont.draw(batch, fitLine(hudFont, overlayLines.get(i), panelWidth), panelLeft, y);
            y -= lineH;
        }
        batch.end();
    }

    /** スプライト確認デバッグモードの画面。 */
    void drawSpriteDebug(Sprites sprites, float debugTime, float baseH, int frames,
                         String debugName, int debugKindIndex, int debugEntryCount,
                         SpriteNameProvider nameProvider) {
        float cx = camera.position.x;
        float cy = camera.position.y;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0.02f, 0.02f, 0.05f, 1f);
        shapes.rect(cx - MallScreen.VIEW_W / 2f, cy - MallScreen.VIEW_H / 2f,
                MallScreen.VIEW_W, MallScreen.VIEW_H);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        float colW = MallScreen.VIEW_W / 8f;
        // 歩行フレーム（0.15秒ごとに切り替える）と攻撃の進行度（0〜1を繰り返す）。
        int walkFrame = (int) (debugTime / 0.15f) % Math.max(1, frames);
        float attackPhase = (debugTime * 1.2f) % 1f;

        BitmapFont hudFont = Fonts.hudFont;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // タイトルと種別名・番号
        hudFont.setColor(Color.YELLOW);
        drawCentered(hudFont, Localization.t("debug.title"), cx, cy + 350);
        hudFont.setColor(Color.WHITE);
        drawCentered(hudFont, debugName + "  (" + (debugKindIndex + 1)
                + " / " + debugEntryCount + ")", cx, cy + 315);
        // 方向ごとの表示倍率（正規化の確認用）
        sb.setLength(0);
        sb.append(Localization.t("debug.scales"));
        for (int d = 0; d < 8; d++) {
            String name = nameProvider.spriteName(d, 0, 0);
            Sprites.Norm n = sprites.normOf(name);
            sb.append(" ").append(n != null ? fmt2(n.scale) : "-");
        }
        hudFont.setColor(Color.LIGHT_GRAY);
        drawCentered(hudFont, sb.toString(), cx, cy + 288);
        // 方向ラベル
        for (int d = 0; d < 8; d++) {
            float colCx = cx - MallScreen.VIEW_W / 2f + colW * (d + 0.5f);
            drawCentered(hudFont, Localization.t("debug.dir" + d), colCx, cy + 262);
        }
        // 3段の行ラベルと各セル
        String[] rowKeys = {"debug.idle", "debug.walk", "debug.attack"};
        float[] rowFeet = {cy + 165, cy + 35, cy - 95};
        float[] rowLabelY = {cy + 245, cy + 115, cy - 15};
        for (int row = 0; row < 3; row++) {
            hudFont.setColor(Color.CYAN);
            hudFont.draw(batch, Localization.t(rowKeys[row]),
                    cx - MallScreen.VIEW_W / 2f + 12, rowLabelY[row]);
            for (int d = 0; d < 8; d++) {
                float colCx = cx - MallScreen.VIEW_W / 2f + colW * (d + 0.5f);
                float feetY = rowFeet[row];
                // 武器使用の行：攻撃方向へ突進する（ゲーム内の攻撃アニメーションと同じ）
                float drawX = colCx;
                float drawY = feetY;
                if (row == 2) {
                    float mag = (float) Math.sin(attackPhase * Math.PI) * 0.35f * MallScreen.TILE;
                    int[] dir = MallScreen.DIR_DXY[d];
                    drawX += dir[0] * mag;
                    drawY += -dir[1] * mag;
                }
                // 歩行の行：1フレームしかない敵は小さく跳ねて歩行中を示す
                if (row == 1 && frames <= 1) {
                    drawY += (float) Math.abs(Math.sin(debugTime * 6f)) * 3f;
                }
                int frame = row == 1 ? walkFrame : 0;
                String name = nameProvider.spriteName(d, row, frame);
                sprites.drawShadow(batch, drawX, feetY, baseH * 0.62f);
                sprites.drawCharacter(batch, name, drawX, drawY, baseH);
                // 武器使用の行：斬撃エフェクトとフラッシュ（攻撃対象の位置に描く）
                if (row == 2) {
                    int[] dir = MallScreen.DIR_DXY[d];
                    float tx = colCx + dir[0] * MallScreen.TILE * 0.62f;
                    float ty = feetY - dir[1] * MallScreen.TILE * 0.62f;
                    float alpha = 1f - attackPhase;
                    batch.setColor(1f, 1f, 1f, alpha);
                    batch.draw(sprites.slash, tx - MallScreen.TILE / 2f, ty - MallScreen.TILE / 2f,
                            MallScreen.TILE, MallScreen.TILE);
                    batch.setColor(1f, 1f, 0.6f, alpha);
                    batch.draw(sprites.hitstar, tx - MallScreen.TILE * 0.375f,
                            ty - MallScreen.TILE * 0.375f,
                            MallScreen.TILE * 0.75f, MallScreen.TILE * 0.75f);
                    batch.setColor(1f, 1f, 1f, 1f);
                }
                // セルの下に実寸（幅×高さ）とフレーム数を表示する
                Sprites.Norm n = sprites.normOf(name);
                String size;
                if (n != null && n.w > 0) {
                    size = Localization.t("debug.cell", n.w, n.h, frames);
                } else {
                    size = Localization.t("debug.cell", 0, 0, frames);
                }
                hudFont.setColor(Color.LIGHT_GRAY);
                drawCentered(hudFont, size, colCx, feetY - 18);
            }
        }
        hudFont.setColor(Color.WHITE);
        drawCentered(hudFont, Localization.t("debug.hint"), cx, cy - 170);
        batch.end();
    }

    /** 行をパネルの幅に収まるように切り詰める（"..." を付ける）。 */
    private String fitLine(BitmapFont f, String s, float maxWidth) {
        layout.setText(f, s);
        if (layout.width <= maxWidth) {
            return s;
        }
        String cut = s;
        while (cut.length() > 1) {
            cut = cut.substring(0, cut.length() - 1);
            layout.setText(f, cut + "...");
            if (layout.width <= maxWidth) {
                return cut + "...";
            }
        }
        return "...";
    }

    /** 小数を小数第2位まで表示する（String.format は GWT 非対応のため自前で整形）。 */
    private static String fmt2(float v) {
        boolean neg = v < 0;
        int n = Math.round(Math.abs(v) * 100f);
        return (neg ? "-" : "") + (n / 100) + "." + (n % 100 < 10 ? "0" : "") + (n % 100);
    }

    private void drawCentered(BitmapFont f, String text, float cx, float y) {
        layout.setText(f, text);
        f.draw(batch, text, cx - layout.width / 2f, y);
    }
}
