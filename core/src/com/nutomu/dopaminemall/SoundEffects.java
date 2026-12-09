package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;

/**
 * 効果音（SE）管理。BGM とは別に、短い効果音を鳴らす。
 * - bump.ogg：壁にぶつかったときの「ドン」という音（タスク25）。
 * - levelup.wav：レベルアップの上昇アルペジオのジングル（手順4、2026-12-09）。
 * アセットが読めない環境でも例外を握りつぶし、無音でゲームを続ける。
 * ミュートは BGM と共通の N キーで切り替える（MallScreen が同期する）。
 */
public class SoundEffects {
    /** 効果音の音量。BGM（0.35）より少し大きめに聞こえるよう設定。 */
    private static final float VOLUME = 0.6f;

    private Sound bump;
    private Sound levelup;
    private boolean enabled = false;
    private boolean muted = false;

    /** 効果音を読み込む。1つが読めなくても、もう一方は鳴るように個別に読み込む。 */
    public void load() {
        try {
            bump = Gdx.audio.newSound(Gdx.files.internal("sounds/bump.ogg"));
        } catch (Exception e) {
            Gdx.app.log("SoundEffects", "SE could not be loaded (bump): " + e.getMessage());
            bump = null;
        }
        try {
            levelup = Gdx.audio.newSound(Gdx.files.internal("sounds/levelup.wav"));
        } catch (Exception e) {
            Gdx.app.log("SoundEffects", "SE could not be loaded (levelup): " + e.getMessage());
            levelup = null;
        }
        enabled = bump != null || levelup != null;
    }

    /** 壁にぶつかったときの音を鳴らす。 */
    public void playBump() {
        if (!enabled || bump == null || muted) {
            return;
        }
        bump.play(VOLUME);
    }

    /** レベルアップのジングルを鳴らす（シレン式の上昇アルペジオ）。 */
    public void playLevelUp() {
        if (!enabled || levelup == null || muted) {
            return;
        }
        levelup.play(VOLUME);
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
        if (levelup != null) {
            levelup.dispose();
        }
    }
}
