package com.nutomu.dopaminemall;

import com.badlogic.gdx.Input;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #775（巨大ボスの部位色分け表示をデバッグモードで切り替え可能にする）の検証テスト。
 */
public class GiantPartMarkerToggleTest {

    private static final class ToggleTestScreen extends MallScreen {
        ToggleTestScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
            this.floorNumber = 1;
            loadFloorWithSeed(20261231L);
            this.enemies.clear();
            this.floor.gimmicks.clear();
            clearWorldShapeEffectsForTest();
            for (int y = 0; y < this.floor.visited.length; y++) {
                for (int x = 0; x < this.floor.visited[y].length; x++) {
                    this.floor.visited[y][x] = false;
                }
            }
        }
    }

    @Test
    public void defaultOffHidesGiantPartMarkersAndSkipsShapePass() {
        ToggleTestScreen screen = new ToggleTestScreen();
        assertFalse("デフォルトでは巨大ボス部位マーカー表示は OFF", screen.showGiantPartMarkers);

        Enemy giant = new Enemy(Enemy.Kind.GIANT_MASCOT, 5, 5, 50, true);
        screen.enemies.add(giant);
        screen.floor.visited[5][5] = true;

        assertFalse("デフォルト OFF 時は可視巨大ボスでも isGiantPartMarkerVisible が false",
                screen.isGiantPartMarkerVisible(giant));
        assertFalse("デフォルト OFF 時は hasVisibleGiantPartMarker が false",
                screen.hasVisibleGiantPartMarker());
        assertFalse("デフォルト OFF 時は ShapeRenderer パスもスキップ可能",
                screen.needsWorldShapePass());
    }

    @Test
    public void debugMenuTogglesGiantPartMarkersByLeftRightAndEnter() {
        ToggleTestScreen screen = new ToggleTestScreen();
        screen.debugMenu = true;
        screen.debugMenuIndex = 11;

        List<String> initialRows = screen.debugMenuOptions();
        assertEquals("行 11 は Giant part markers: OFF",
                "Giant part markers: OFF", initialRows.get(11));
        assertEquals("行 12 は Close", "Close", initialRows.get(12));

        // 右キーで ON
        screen.keyDown(Input.Keys.RIGHT);
        screen.keyUp(Input.Keys.RIGHT);
        assertTrue("右キーで ON に切り替わる", screen.showGiantPartMarkers);
        assertEquals("Giant part markers: ON", screen.debugMenuOptions().get(11));

        // 左キーで OFF
        screen.keyDown(Input.Keys.LEFT);
        screen.keyUp(Input.Keys.LEFT);
        assertFalse("左キーで OFF に切り替わる", screen.showGiantPartMarkers);
        assertEquals("Giant part markers: OFF", screen.debugMenuOptions().get(11));

        // Enter（決定）で ON
        screen.keyDown(Input.Keys.ENTER);
        screen.keyUp(Input.Keys.ENTER);
        assertTrue("Enter で ON に切り替わる", screen.showGiantPartMarkers);
        assertEquals("Giant part markers: ON", screen.debugMenuOptions().get(11));

        // Space（決定）で OFF
        screen.keyDown(Input.Keys.SPACE);
        screen.keyUp(Input.Keys.SPACE);
        assertFalse("Space で OFF に切り替わる", screen.showGiantPartMarkers);

        // Close 行（12）でメニューが閉じる
        screen.debugMenuIndex = 12;
        screen.keyDown(Input.Keys.ENTER);
        screen.keyUp(Input.Keys.ENTER);
        assertFalse("行 12 の Close でデバッグメニューが閉じる", screen.debugMenu);
    }

    @Test
    public void enabledFlagShowsOnlyVisibleGiantBossesAndKeepsRotationLogic() {
        ToggleTestScreen screen = new ToggleTestScreen();
        Enemy mob = new Enemy(Enemy.Kind.SHOPLIFTER, 2, 2, 1, false);
        Enemy giant = new Enemy(Enemy.Kind.GIANT_MASCOT, 5, 5, 50, true);
        screen.enemies.add(mob);
        screen.enemies.add(giant);
        screen.floor.visited[2][2] = true;

        screen.showGiantPartMarkers = true;
        assertFalse("通常敵は ON 時でも対象外", screen.isGiantPartMarkerVisible(mob));
        assertFalse("未訪問の巨大ボスは ON 時でも非表示", screen.isGiantPartMarkerVisible(giant));
        assertFalse("可視巨大ボスがいない場合は hasVisibleGiantPartMarker が false",
                screen.hasVisibleGiantPartMarker());

        // 巨大ボスを可視化
        screen.floor.visited[6][6] = true;
        assertTrue("ON かつ可視の巨大ボスは isGiantPartMarkerVisible が true",
                screen.isGiantPartMarkerVisible(giant));
        assertTrue("ON かつ可視の巨大ボスがいれば hasVisibleGiantPartMarker が true",
                screen.hasVisibleGiantPartMarker());
        assertTrue("ON かつ可視の巨大ボスがいれば needsWorldShapePass が true",
                screen.needsWorldShapePass());

        // OFF に戻すと再び非表示になる（向き回転・部位判定ロジック自体は不変）
        giant.facing = 6;
        Enemy.Part partWhenOn = giant.partAt(giant.x, giant.y);
        screen.showGiantPartMarkers = false;
        assertFalse("OFF に戻すと isGiantPartMarkerVisible が false",
                screen.isGiantPartMarkerVisible(giant));
        assertEquals("表示フラグ OFF でも部位判定ロジックは変わらない",
                partWhenOn, giant.partAt(giant.x, giant.y));
    }

    @Test
    public void helpTextRemovesColorDescriptionsAndKeepsMechanics() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            String ja1 = Localization.t("help.sys.giant1");
            String ja2 = Localization.t("help.sys.giant2");
            assertFalse("日本語ヘルプ1に色の説明（赤）を含まない", ja1.contains("赤"));
            assertFalse("日本語ヘルプ1に色の説明（金）を含まない", ja1.contains("金"));
            assertFalse("日本語ヘルプ1に色の説明（青灰）を含まない", ja1.contains("青灰"));
            assertTrue("日本語ヘルプ1に武器・弱点・無敵の説明がある",
                    ja1.contains("武器") && ja1.contains("弱点") && ja1.contains("無敵"));
            assertTrue("日本語ヘルプ2に武器部位攻撃とメッセージ手がかりがある",
                    ja2.contains("武器部位") && ja2.contains("メッセージ"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            String en1 = Localization.t("help.sys.giant1");
            String en2 = Localization.t("help.sys.giant2");
            assertFalse("英語ヘルプ1に Red を含まない", en1.contains("Red"));
            assertFalse("英語ヘルプ1に Gold を含まない", en1.contains("Gold"));
            assertFalse("英語ヘルプ1に Blue-Gray を含まない", en1.contains("Blue-Gray"));
            assertTrue("英語ヘルプ1に Weapon/Weak Point/Invincible の説明がある",
                    en1.contains("Weapon") && en1.contains("Weak Point") && en1.contains("Invincible"));
            assertTrue("英語ヘルプ2に weapon/messages の説明がある",
                    en2.contains("weapon") && en2.contains("messages"));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }
}
