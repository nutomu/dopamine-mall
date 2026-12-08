package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;

/**
 * 効果音（SE）管理。BGM とは別に、短い効果音を鳴らす。
 * - bump.ogg：壁にぶつかったときの「ドン」という音（タスク25）。
 * アセットが読めない環境でも例外を握りつぶし、無音でゲームを続ける。
 * ミュートは BGM と共通の N キーで切り替える（MallScreen が同期する）。
 */
public class SoundEffects {
    /** 効果音の音量。BGM（0.35）より少し大きめに聞こえるよう設定。 */
    private static final float VOLUME = 0.6f;

    private Sound bump;
    private boolean enabled = false;
    private boolean muted = false;

    /** 効果音を読み込む。失敗した場合は無音モードになる。 */
    public void load() {
        try {
            bump = Gdx.audio.newSound(Gdx.files.internal("sounds/bump.ogg"));
            enabled = true;
        } catch (Exception e) {
            Gdx.app.log("SoundEffects", "SE could not be loaded: " + e.getMessage());
            enabled = false;
        }
    }

    /** 壁にぶつかったときの音を鳴らす。 */
    public void playBump() {
        if (!enabled || bump == null || muted) {
            return;
        }
        bump.play(VOLUME);
    }

    /** ミュート切替（デバッグメニューで BGM と同期する）。 */
    public void setMuted(boolean muted) {
        this.muted = muted;
    }

    public boolean isMuted() {
        return muted;
    }

    public void dispose() {
        if (bump != null) {
            bump.dispose();
        }
    }
}
