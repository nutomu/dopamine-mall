package com.nutomu.dopaminemall.gwt;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.backends.gwt.GwtApplication;
import com.badlogic.gdx.backends.gwt.GwtApplicationConfiguration;
import com.badlogic.gdx.backends.gwt.preloader.Preloader;
import com.badlogic.gdx.backends.gwt.preloader.Preloader.PreloaderCallback;
import com.badlogic.gdx.backends.gwt.preloader.Preloader.PreloaderState;
import com.google.gwt.dom.client.Style;
import com.google.gwt.dom.client.Style.Unit;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.InlineHTML;
import com.google.gwt.user.client.ui.Panel;
import com.google.gwt.user.client.ui.SimplePanel;
import com.google.gwt.user.client.ui.VerticalPanel;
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
    public Preloader createPreloader() {
        // 1,400 件超のアセットを一斉 XHR 発行すると未キャッシュ環境で大量失敗するため、
        // 同時接続数制限・自動リトライ・失敗時の起動抑止付きプリローダーを使う（Issue #106）。
        return new ThrottledPreloader(getPreloaderBaseURL());
    }

    @Override
    public PreloaderCallback getPreloaderCallback() {
        // 初回プリロード中に暗転して見えない問題を防ぐため、進捗バーと
        // 通信失敗時の再読み込み案内を明示的に表示する（Issue #106）。
        final Panel preloaderPanel = new VerticalPanel();
        preloaderPanel.setStyleName("dm-preloader");

        final InlineHTML title = new InlineHTML("ドパミン・モール / DOPAMINE MALL");
        title.setStyleName("dm-preloader-title");
        preloaderPanel.add(title);

        final Panel barWrap = new SimplePanel();
        barWrap.setStyleName("dm-preloader-bar-wrap");
        final InlineHTML bar = new InlineHTML();
        bar.setStyleName("dm-preloader-bar");
        final Style barStyle = bar.getElement().getStyle();
        barStyle.setWidth(0, Unit.PCT);
        barWrap.add(bar);
        preloaderPanel.add(barWrap);

        final InlineHTML status = new InlineHTML("Loading... 0%");
        status.setStyleName("dm-preloader-status");
        preloaderPanel.add(status);

        final InlineHTML errorBox = new InlineHTML("");
        errorBox.setStyleName("dm-preloader-error");
        errorBox.setVisible(false);
        preloaderPanel.add(errorBox);

        final Button reloadBtn = new Button("再読み込み / Reload", new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                Window.Location.reload();
            }
        });
        reloadBtn.setStyleName("dm-preloader-reload");
        reloadBtn.setVisible(false);
        preloaderPanel.add(reloadBtn);

        getRootPanel().add(preloaderPanel);

        return new PreloaderCallback() {
            private int errorCount = 0;
            private int lastPct = -1;

            @Override
            public void error(String file) {
                errorCount++;
                errorBox.setText("アセットの読み込みに失敗しました (" + errorCount
                        + "件)。再読み込みしてください。 / Failed to load assets. Please reload.");
                errorBox.setVisible(true);
                reloadBtn.setVisible(true);
            }

            @Override
            public void update(PreloaderState state) {
                float progress = Math.max(0f, Math.min(1f, state.getProgress()));
                int pct = Math.round(progress * 100f);
                if (pct != lastPct) {
                    lastPct = pct;
                    barStyle.setWidth(progress * 100f, Unit.PCT);
                    status.setText("Loading... " + pct + "%");
                }
            }
        };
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
