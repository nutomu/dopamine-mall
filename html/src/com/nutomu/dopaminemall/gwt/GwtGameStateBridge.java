package com.nutomu.dopaminemall.gwt;

import com.nutomu.dopaminemall.GameStateBridge;

/** ゲーム状態スナップショットの Web 版への公開（読み取り専用）。
 * JSON.parse で毎回新しいプレーンな JS オブジェクトを作るので、
 * window.__gameState を書き換えてもゲーム本体の状態には触れない。
 * 同じ JSON を DOM の <pre id="__gameState"> にも書き込むので、
 * ブラウザは Canvas のスクリーンショットではなくテキストとして
 * 正確かつ低コストで状態を読める。内容が変わったときだけ更新する。 */
public class GwtGameStateBridge implements GameStateBridge {
    @Override
    public void publish(String json) {
        setGameState(json);
    }

    private static native void setGameState(String json) /*-{
        $wnd.__gameState = JSON.parse(json);
        var el = $doc.getElementById('__gameState');
        if (el && el.textContent !== json) {
            el.textContent = json;
        }
    }-*/;
}
