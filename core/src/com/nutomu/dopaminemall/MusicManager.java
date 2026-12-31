package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;

/**
 * M6：BGM 管理。チップチューンの OGG ループを再生する（WAV から変換済み）。
 * - タイトル画面（オープニング）は無音（2026-12-16決定。開店前の静けさから
 *   ゲーム開始と同時に下層BGMが鳴り出す対比を狙う。旧 title.ogg は未使用で残置）
 * - lower.ogg：下層（1〜50F）フロアの煽りチップチューン「Hyper Arcade Rush」
 *   （180BPM・32小節ループ。2026-12-16にオープニング候補から下層BGMへ変更）
 * - middle.ogg：中層（51〜80F）フロアBGM「Mall Fog」（BGM0401、60.16秒、
 *   原曲単純ループ。2027-01-01採用）
 * - dungeon.ogg：上層（81F〜）のダンジョンの控えめな環境音楽
 *   （上層BGMは未決定のため当面のフォールバック）
 * - boss.ogg：ボス戦BGM「Glitch Break Boss」（BGM0313、60.14秒、原曲単純ループ。
 *   2027-01-01採用、Issue #796）
 * アセットが読めない環境でも例外を握りつぶし、無音でゲームを続ける。
 */
public class MusicManager {
    /** BGM の音量（控えめ）。 */
    private static final float VOLUME = 0.35f;

    private Music lower;
    private Music middle;
    private Music dungeon;
    private Music boss;
    private Music current;
    private boolean enabled = false;
    private boolean muted = false;

    /** 4曲を読み込む。失敗した場合は無音モードになる。 */
    public void load() {
        try {
            lower = Gdx.audio.newMusic(Gdx.files.internal("music/lower.ogg"));
            middle = Gdx.audio.newMusic(Gdx.files.internal("music/middle.ogg"));
            dungeon = Gdx.audio.newMusic(Gdx.files.internal("music/dungeon.ogg"));
            boss = Gdx.audio.newMusic(Gdx.files.internal("music/boss.ogg"));
            lower.setLooping(true);
            middle.setLooping(true);
            dungeon.setLooping(true);
            boss.setLooping(true);
            enabled = true;
        } catch (Exception e) {
            Gdx.app.log("MusicManager", "BGM could not be loaded: " + e.getMessage());
            enabled = false;
        }
    }

    /** タイトル画面は無音。再生中のBGMがあれば止める。 */
    public void stop() {
        if (current != null) {
            current.stop();
            current = null;
        }
    }

    /** 下層（1〜50F）フロアBGM。 */
    public void playLower() {
        play(lower);
    }

    /** 中層（51〜80F）フロアBGM。 */
    public void playMiddle() {
        play(middle);
    }

    public void playDungeon() {
        play(dungeon);
    }

    public void playBoss() {
        play(boss);
    }

    private void play(Music next) {
        if (!enabled || next == null) {
            return;
        }
        if (current == next) {
            return;
        }
        if (current != null) {
            current.stop();
        }
        current = next;
        current.setVolume(muted ? 0f : VOLUME);
        current.play();
    }

    /** ミュート切替（デバッグメニュー）。再生中の曲の音量だけを変える。 */
    public void setMuted(boolean muted) {
        this.muted = muted;
        if (current != null) {
            current.setVolume(muted ? 0f : VOLUME);
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public void dispose() {
        if (lower != null) {
            lower.dispose();
        }
        if (middle != null) {
            middle.dispose();
        }
        if (dungeon != null) {
            dungeon.dispose();
        }
        if (boss != null) {
            boss.dispose();
        }
    }
}
