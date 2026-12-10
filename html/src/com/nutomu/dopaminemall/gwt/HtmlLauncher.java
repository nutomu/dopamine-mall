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
        return new DopamineMallGame();
    }
}
