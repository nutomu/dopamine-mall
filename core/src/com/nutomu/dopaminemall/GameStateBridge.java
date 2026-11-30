package com.nutomu.dopaminemall;

/**
 * ゲーム状態スナップショットの公開先（Web版だけが登録する）。
 * core はこのインタフェース越しに JSON を渡すだけで、JS には直接触らない。
 * Android／デスクトップ版は橋を登録しないので、公開は行われない。
 */
public interface GameStateBridge {
    /** ゲーム状態の JSON スナップショットを公開する。 */
    void publish(String json);
}
