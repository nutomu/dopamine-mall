package com.nutomu.dopaminemall;

import com.badlogic.gdx.Game;

/** ドパミン・モール：永遠に登れるショッピングモールがダンジョンのローグライクRPG。 */
public class DopamineMallGame extends Game {
    /** ゲーム状態スナップショットの公開先。Web版だけが登録する。未登録なら公開しない。 */
    private static GameStateBridge gameStateBridge;

    public static void setGameStateBridge(GameStateBridge bridge) {
        gameStateBridge = bridge;
    }

    /** ゲーム状態の JSON スナップショットを公開する。橋が未登録なら何もしない。 */
    public static void publishGameState(String json) {
        if (gameStateBridge != null) {
            gameStateBridge.publish(json);
        }
    }

    @Override
    public void create() {
        setScreen(new MallScreen(this));
    }
}
