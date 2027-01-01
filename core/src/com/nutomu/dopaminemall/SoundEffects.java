package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;

/**
 * 効果音（SE）管理。BGM とは別に、短い効果音を鳴らす。
 * 2026-12-17採用の19件（SE IDはダッシュボード／対応表の体系：
 * SE＋上2桁=目的、下2桁=目的内連番）を android/assets/sounds/ の
 * OGG で読み込む。旧 bump.ogg / levelup.wav は SE1508 / SE0701 に
 * 差し替え済みのため削除した。
 * アセットが読めない環境でも例外を握りつぶし、無音でゲームを続ける。
 * ミュートは BGM と共通で切り替える（MallScreen が同期する）。
 * プラットフォーム固有コードは持たず、core 共通で完結する。
 */
public class SoundEffects {
    /** 効果音の基準音量。BGM（0.35）より少し大きめに聞こえるよう設定。 */
    private static final float VOLUME = 0.6f;

    /**
     * 採用SE一覧。volumeFactor は波形測定（RMS）に基づく音量ならし係数。
     * RMS -16dB を基準に、差の半分だけ補正し、最大±6dB・係数1.6までに
     * 抑えた保守的な値（実聴での微調整前提）。
     */
    public enum Se {
        SELECT("se0007_select.ogg", 1.00f),
        CANCEL("se0107_cancel.ogg", 1.23f),
        ATTACK("se0207_attack.ogg", 1.22f),
        DAMAGE("se0301_damage.ogg", 0.57f),
        STAIRS("se0409_stairs.ogg", 1.36f),
        ITEM_GET("se0501_item_get.ogg", 0.84f),
        ENEMY_DEFEAT("se0607_enemy_defeat.ogg", 1.58f),
        LEVEL_UP("se0701_level_up.ogg", 0.78f),
        ITEM_DRINK("se0808_item_drink.ogg", 1.04f),
        ITEM_EAT("se0914_item_eat.ogg", 0.77f),
        ITEM_THROW("se1009_item_throw.ogg", 1.60f),
        EQUIP("se1109_equip.ogg", 1.50f),
        SLIPPERY("se1201_slippery.ogg", 0.81f),
        MINE("se1301_mine.ogg", 0.83f),
        WARP("se1408_warp.ogg", 1.30f),
        WALL_HIT("se1508_wall_hit.ogg", 1.04f),
        DOPAMINE_WARNING("se1601_dopamine_warning.ogg", 0.77f),
        GAME_OVER("se1736_game_over.ogg", 1.17f),
        BOSS_APPEAR("se1801_boss_appear.ogg", 0.60f);

        final String fileName;
        final float volumeFactor;

        Se(String fileName, float volumeFactor) {
            this.fileName = fileName;
            this.volumeFactor = volumeFactor;
        }
    }

    private final Sound[] sounds = new Sound[Se.values().length];
    private boolean muted = false;

    /** 効果音を読み込む。1つが読めなくても他は鳴るように個別に読み込む。 */
    public void load() {
        for (Se se : Se.values()) {
            try {
                sounds[se.ordinal()] = Gdx.audio.newSound(
                        Gdx.files.internal("sounds/" + se.fileName));
            } catch (Exception e) {
                Gdx.app.log("SoundEffects",
                        "SE could not be loaded (" + se.fileName + "): "
                                + e.getMessage());
                sounds[se.ordinal()] = null;
            }
        }
    }

    /** 指定した効果音を鳴らす。 */
    public void play(Se se) {
        if (se == null) {
            return;
        }
        Sound sound = sounds[se.ordinal()];
        if (sound == null || muted) {
            return;
        }
        sound.play(Math.min(1f, VOLUME * se.volumeFactor));
    }

    /**
     * 指定した効果音を音量倍率・ピッチ付きで鳴らす（GWT/Android/Desktop共通API）。
     *
     * @param se 再生する効果音
     * @param volumeScale 基準音量に対する追加倍率（0以上）
     * @param pitch 再生ピッチ（libGDX仕様に従い 0.5〜2.0 にクランプ）
     */
    public void play(Se se, float volumeScale, float pitch) {
        if (se == null || muted || volumeScale <= 0f) {
            return;
        }
        Sound sound = sounds[se.ordinal()];
        if (sound == null) {
            return;
        }
        float vol = Math.max(0f, Math.min(1f, VOLUME * se.volumeFactor * volumeScale));
        float clampedPitch = Math.max(0.5f, Math.min(2.0f, pitch));
        sound.play(vol, clampedPitch, 0f);
    }

    /**
     * 叫び・威嚇系スキル用の効果音を鳴らす（Issue #821 第2段階）。
     * 専用の叫びSEが追加されるまでは、既存の警告系SEを高めピッチで代用して識別性を確保する。
     */
    public void playSkillShout() {
        play(Se.DOPAMINE_WARNING, 0.90f, 1.25f);
    }

    /**
     * 吸収・回復系スキル用の効果音を鳴らす（Issue #821 第5段階）。
     * 専用の吸収SEが追加されるまでは、既存の飲用・回復系SEを高めピッチで代用し、
     * 後から単一箇所で差し替え可能にする。
     */
    public void playSkillDrain() {
        play(Se.ITEM_DRINK, 0.85f, 1.25f);
    }

    /**
     * 床変化系スキル（滑る床の生成・拡散）用の効果音を鳴らす（Issue #821 第6段階）。
     * 専用の床変化SEが追加されるまでは、既存の滑る床SEを高めピッチ・控えめ音量で代用し、
     * プレイヤーが滑ったときの標準音と聴き分けられるようにしつつ単一箇所で差し替え可能にする。
     *
     * @param spread 十字拡散（{@link EnemySkill#SLIPPERY_SPREAD}）の場合は {@code true}
     */
    public void playSkillFloorChange(boolean spread) {
        if (spread) {
            play(Se.SLIPPERY, 0.65f, 1.25f);
        } else {
            play(Se.SLIPPERY, 0.52f, 1.38f);
        }
    }

    /** 単一タイルの床変化系スキル用効果音を鳴らす。 */
    public void playSkillFloorChange() {
        playSkillFloorChange(false);
    }

    /**
     * 盗み・付与系（アイテム盗難：{@link EnemySkill#STEAL_AND_FLEE}／
     * {@link EnemySkill#STEAL_AND_FLEE_ENHANCED}）用の効果音を鳴らす（Issue #821 第7段階）。
     * 専用の盗難SEが追加されるまでは、投擲系SEを高めピッチで代用して被弾音・拾得音と聴き分けつつ、
     * 後から単一箇所で差し替え可能にする。
     */
    public void playSkillSteal() {
        play(Se.ITEM_THROW, 0.85f, 1.45f);
    }

    /**
     * 盗み・付与系（割引シール貼付：{@link EnemySkill#DISCOUNT_STICKER}）用の効果音を鳴らす（Issue #821 第7段階）。
     * 専用の貼付SEが追加されるまでは、装備系SEを低めピッチで代用して弱体付与感を出しつつ、
     * 後から単一箇所で差し替え可能にする。
     */
    public void playSkillSticker() {
        play(Se.EQUIP, 0.85f, 0.82f);
    }

    /**
     * 投擲系（{@link EnemySkill#MEDAL_THROW}／{@link SkillEffectCatalog.PlayerAction#THROW}）用の
     * 効果音を鳴らす（Issue #821 第8段階）。
     * 主人公投擲は既存の {@link Se#ITEM_THROW} をそのまま鳴らし、敵のメダル投げは高めピッチで
     * 聴き分けられるようにしつつ、後から単一箇所で専用SEへ差し替え可能にする。
     */
    public void playSkillThrow(boolean enemyThrow) {
        if (enemyThrow) {
            play(Se.ITEM_THROW, 0.92f, 1.18f);
        } else {
            play(Se.ITEM_THROW);
        }
    }

    /**
     * 移動・離脱系（{@link EnemySkill#HIT_AND_RUN}／{@link EnemySkill#CHARM_BAT}／
     * {@link SkillEffectCatalog.PlayerAction#DP_HIT_AND_AWAY} 等）用の効果音を鳴らす（Issue #821 第8段階）。
     * 攻撃・被弾SEの邪魔にならない控えめ音量で、蝙蝠化離脱と通常離脱・疾走を音色で区別しつつ、
     * 後から単一箇所で専用SEへ差し替え可能にする。
     */
    public void playSkillMovement(boolean batShift) {
        if (batShift) {
            play(Se.WARP, 0.55f, 1.42f);
        } else {
            play(Se.ITEM_THROW, 0.50f, 1.32f);
        }
    }

    /**
     * 状態異常付与の結果演出用SEを鳴らす（Issue #821 第3段階）。
     * 専用の状態異常SEが追加されるまでは、既存SEの音色・ピッチ違いで状態種別を聴き分けられるようにし、
     * 後から単一箇所で差し替え可能にする。
     */
    public void playStatusApplied(StatusEffect.Kind kind) {
        if (kind == null) {
            return;
        }
        switch (kind) {
            case HASTE:
                play(Se.ITEM_GET, 0.75f, 1.30f);
                break;
            case PARALYSIS:
                play(Se.DOPAMINE_WARNING, 0.70f, 1.50f);
                break;
            case POISON:
                play(Se.SLIPPERY, 0.75f, 0.75f);
                break;
            case CONFUSION:
                play(Se.WARP, 0.70f, 1.35f);
                break;
            case SLOW:
                play(Se.SLIPPERY, 0.70f, 0.60f);
                break;
            case SLEEP:
                play(Se.WARP, 0.65f, 0.70f);
                break;
            default:
                break;
        }
    }

    /**
     * 視線・光線系（直線型：{@link EnemySkill#PETRIFY_GAZE}）用の効果音を鳴らす（Issue #821 第4段階）。
     * 専用の視線SEが追加されるまでは、既存ワープSEを高めピッチで代用して識別性を確保する。
     */
    public void playSkillGaze() {
        play(Se.WARP, 0.78f, 1.55f);
    }

    /**
     * 視線・光線系（落下・柱型：{@link EnemySkill#LIGHTNING_BOLT}）用の効果音を鳴らす（Issue #821 第4段階）。
     * 専用の落雷SEが追加されるまでは、既存爆発系SEを高めピッチで代用して識別性を確保する。
     */
    public void playSkillLightning() {
        play(Se.MINE, 0.85f, 1.45f);
    }

    /** 選択音（メニュー移動・決定）。 */
    public void playSelect() {
        play(Se.SELECT);
    }

    /** 待機時の控えめな効果音（Issue #332）。誤爆に気づけるよう選択音を控えめ音量で鳴らす。 */
    public void playWait() {
        Sound sound = sounds[Se.SELECT.ordinal()];
        if (sound == null || muted) {
            return;
        }
        sound.play(Math.min(1f, VOLUME * Se.SELECT.volumeFactor * 0.45f));
    }

    /** キャンセル音（メニューを閉じる・戻る）。 */
    public void playCancel() {
        play(Se.CANCEL);
    }

    /** 壁にぶつかったときの音を鳴らす（SE1508）。 */
    public void playBump() {
        play(Se.WALL_HIT);
    }

    /** レベルアップのジングルを鳴らす（SE0701）。 */
    public void playLevelUp() {
        play(Se.LEVEL_UP);
    }

    /** ミュート切替（BGM と同期する）。 */
    public void setMuted(boolean muted) {
        this.muted = muted;
    }

    public boolean isMuted() {
        return muted;
    }

    public void dispose() {
        for (int i = 0; i < sounds.length; i++) {
            if (sounds[i] != null) {
                sounds[i].dispose();
                sounds[i] = null;
            }
        }
    }
}
