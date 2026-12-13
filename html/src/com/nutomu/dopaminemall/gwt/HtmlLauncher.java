package com.nutomu.dopaminemall.gwt;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.backends.gwt.GwtApplication;
import com.badlogic.gdx.backends.gwt.GwtApplicationConfiguration;
import com.nutomu.dopaminemall.DopamineMallGame;

/** ドパミン・モールの Web（HTML5）起動クラス。 */
public class HtmlLauncher extends GwtApplication {
    @Override
    public GwtApplicationConfiguration getConfig() {
        // デスクトップ版と同じ 1280x720 のキャンバス。
        // ゲーム内部は FitViewport(1280x720) で描画される（Q40・16:9）。
        GwtApplicationConfiguration config = new GwtApplicationConfiguration(1280, 720);
        return config;
    }

    @Override
    public ApplicationListener createApplicationListener() {
        // ゲーム状態のスナップショットを window.__gameState に公開する（Web版・読み取り専用）。
        DopamineMallGame.setGameStateBridge(new GwtGameStateBridge());
        // デバッグ操作を window.__gameDebug に公開する（Web版のみ。状態を変える）。
        GwtGameDebugBridge.install();
        // マスターシード指定（?seed=<値>）があれば、その世界線で開始する
        // （デバッグの再現用。2026-12-13決定）。
        String seedParam = seedQueryParam();
        if (seedParam != null) {
            try {
                DopamineMallGame.setInitialMasterSeed(Long.valueOf(Long.parseLong(seedParam)));
            } catch (NumberFormatException e) {
                // 読めない指定は無視してランダム開始（クラッシュしない）。
            }
        }
        return new DopamineMallGame();
    }

    /** URL クエリ ?seed=<値> の値を返す。なければ null。 */
    private static native String seedQueryParam() /*-{
        var m = /[?&]seed=([^&]+)/.exec($wnd.location.search || "");
        return m ? decodeURIComponent(m[1]) : null;
    }-*/;
}
