package com.nutomu.dopaminemall;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Issue #821（第1段階）：敵スキル全20種および主人公スキルの2層演出対応表
 * （発動演出 × 結果演出）、実装優先順位、演出軽減モードフックの単一参照元。
 *
 * <p>チーム合意（4人全員賛成）:
 * <ul>
 *   <li>状態異常付与を排他分類にせず、<b>発動演出</b>（{@link TriggerCategory}）と
 *       <b>結果演出</b>（{@link ResultEffect}）の2層で組み合わせる。</li>
 *   <li>結果演出は色だけでなくアイコン／形でも区別し、敵HPバー・頭上ダメージポップは復活させない。</li>
 *   <li>既存の動き演出（体当たり・ヒットアンドアウェイ・投擲・カート押し・盗み後の高速逃走）は
 *       {@link TriggerVariant#REUSE_EXISTING} として活かし、不足部分のみを補う。</li>
 *   <li>演出軽減モード（{@link CombatEffectSystem#isReducedEffects()}）への追従フックを
 *       最初から備え、以降の「1分類1PR」実装での漏れを防ぐ。</li>
 *   <li>GWT（HTML5）ビルド互換のため、Java 8 標準 API のみを使用する。</li>
 * </ul>
 */
public final class SkillEffectCatalog {

    private SkillEffectCatalog() {
    }

    /** 発動演出の分類（第1層）。 */
    public enum TriggerCategory {
        /** 発動演出なし（通常攻撃に付随する純粋な状態異常付与など）。 */
        NONE(0),
        /** 叫び・威嚇系（音波の輪＋叫びSE）。 */
        SHOUT(1),
        /** 視線・光線系（直線型／落下・柱型バリアント）。 */
        GAZE_BEAM(3),
        /** 吸収・回復系（対象から使用者へ光の粒＋吸収SE）。 */
        DRAIN(4),
        /** 床変化系（床が変わる瞬間のきらめき＋SE）。 */
        FLOOR_CHANGE(4),
        /** 盗み・付与系（盗んだ瞬間の小アイコン／シール貼付＋SE）。 */
        STEAL_OR_MARK(4),
        /** 投擲系（既存 ThrowAnim / ThrowImpactEffect の共通化）。 */
        THROW(5),
        /** 移動・離脱系（残像・吹っ飛び・高速逃走・蝙蝠化など既存動きの共通化）。 */
        MOVEMENT(5),
        /** 索敵・受動系（気づいた瞬間の「！」等、または無演出）。 */
        PASSIVE_NOTICE(6);

        /** Issue #821 で合意した実装優先順位（小さいほど優先、0は発動側なし）。 */
        public final int implementationPriority;

        TriggerCategory(int implementationPriority) {
            this.implementationPriority = implementationPriority;
        }
    }

    /** 発動演出のバリアント。 */
    public enum TriggerVariant {
        /** 標準。 */
        DEFAULT,
        /** 直線型（石化視線など）。 */
        LINEAR,
        /** 落下・柱型（雷撃など）。 */
        PILLAR_DROP,
        /** 既存アニメーション・動き演出をそのまま活かす／共通化する。 */
        REUSE_EXISTING
    }

    /** 結果演出（第2層）。色だけでなくアイコン／形でも区別する。 */
    public enum ResultEffect {
        /** 毒（紫＋泡／ドクロ系アイコン）。 */
        POISON,
        /** 麻痺／石化（黄・灰＋稲妻／石アイコン）。 */
        PARALYSIS,
        /** 鈍足（青灰＋時計／足枷系アイコン）。 */
        SLOW,
        /** 混乱／魅了（桃・黄＋渦／星・ハート系アイコン）。 */
        CONFUSION,
        /** 睡眠（青＋Z字アイコン）。 */
        SLEEP,
        /** 倍速（シアン＋上向き二重矢印アイコン）。 */
        HASTE,
        /** DP減少（数値ポップは出さず、色・小アイコン・SEで表現）。 */
        DP_DRAIN,
        /** アイテム盗難（盗まれた瞬間の小アイコン）。 */
        ITEM_TAKEN,
        /** 割引シール貼付。 */
        STICKER_APPLIED,
        /** 使用者のHP回復。 */
        HP_RECOVERED
    }

    /** 主人公側のスキル・共通演出対象アクション。 */
    public enum PlayerAction {
        /** DPスキル：ヒットアンドアウェイ（{@link QuickActionSelector#DP_SKILL_HIT_AND_AWAY}）。 */
        DP_HIT_AND_AWAY,
        /** DPスキル：体当たり（{@link QuickActionSelector#DP_SKILL_TACKLE}）。 */
        DP_TACKLE,
        /** 遠距離投擲（既存 ThrowAnim / ThrowImpactEffect）。 */
        THROW,
        /** カート押し（既存 CartPushAnim / CartImpactEffect）。 */
        CART_PUSH
    }

    /** 1つのスキルに対応する2層演出プロファイル（不変）。 */
    public static final class Profile {
        public final TriggerCategory trigger;
        public final TriggerVariant variant;
        public final List<ResultEffect> results;
        /** 既存の動き演出・アニメーションを活かすべきか。 */
        public final boolean reusesExistingAnimation;
        /**
         * 発動・結果のうち最も早い（＝数値が小さい）着手優先順位。
         * <p>結果演出（{@link #RESULT_IMPLEMENTATION_PRIORITY} = 2）を持つスキルは
         * すべて {@code 2} 以下になるため、発動側フェーズの並び順には
         * {@code trigger.implementationPriority} を参照すること。
         */
        public final int implementationPriority;

        private Profile(TriggerCategory trigger, TriggerVariant variant,
                        boolean reusesExistingAnimation, ResultEffect... results) {
            this.trigger = trigger;
            this.variant = variant;
            this.reusesExistingAnimation = reusesExistingAnimation;
            if (results == null || results.length == 0) {
                this.results = Collections.emptyList();
            } else {
                ResultEffect[] copy = new ResultEffect[results.length];
                for (int i = 0; i < results.length; i++) {
                    copy[i] = results[i];
                }
                this.results = Collections.unmodifiableList(Arrays.asList(copy));
            }
            int priority = trigger.implementationPriority > 0 ? trigger.implementationPriority : Integer.MAX_VALUE;
            if (!this.results.isEmpty() && RESULT_IMPLEMENTATION_PRIORITY < priority) {
                priority = RESULT_IMPLEMENTATION_PRIORITY;
            }
            this.implementationPriority = priority == Integer.MAX_VALUE ? 6 : priority;
        }

        public boolean hasTriggerEffect() {
            return trigger != TriggerCategory.NONE;
        }

        public boolean hasResultEffect() {
            return !results.isEmpty();
        }
    }

    /** 結果演出（状態異常など）の実装優先順位（Issue #821 合意：2番目）。 */
    public static final int RESULT_IMPLEMENTATION_PRIORITY = 2;

    /**
     * 演出軽減モード適用後の実行方針（不変）。
     * ターン進行や入力をブロックしない非同期オーバーレイ前提。
     */
    public static final class EffectPlan {
        public final Profile profile;
        public final boolean reducedEffects;
        /** 粒子・リング等の強度倍率（通常 1.0、軽減時 0.45）。 */
        public final float intensityScale;
        /** オーバーレイ再生時間倍率（通常 1.0、軽減時 0.75）。 */
        public final float durationScale;
        /** 画面シェイク・ヒットストップを許可するか（軽減時は false）。 */
        public final boolean allowShakeAndHitStop;
        /** 結果アイコン／形状表示を維持するか（可読性維持のため軽減時も true）。 */
        public final boolean showResultIcon;
        /** 効果音再生を許可するか（可読性維持のため軽減時も true）。 */
        public final boolean playSound;

        private EffectPlan(Profile profile, boolean reducedEffects) {
            this.profile = profile;
            this.reducedEffects = reducedEffects;
            this.intensityScale = reducedEffects ? 0.45f : 1.0f;
            this.durationScale = reducedEffects ? 0.75f : 1.0f;
            this.allowShakeAndHitStop = !reducedEffects;
            this.showResultIcon = profile.hasResultEffect();
            this.playSound = profile.hasTriggerEffect() || profile.hasResultEffect();
        }
    }

    private static final Profile[] ENEMY_PROFILES = buildEnemyProfiles();
    private static final Profile[] PLAYER_PROFILES = buildPlayerProfiles();
    private static final ResultEffect[] STATUS_RESULTS = buildStatusResults();
    private static final Profile[] STATUS_PROFILES = buildStatusProfiles();

    private static Profile[] buildEnemyProfiles() {
        Profile[] table = new Profile[EnemySkill.values().length];
        // 移動・離脱系（既存動きを活かす／共通化）
        table[EnemySkill.DOUBLE_SPEED.ordinal()] = new Profile(
                TriggerCategory.MOVEMENT, TriggerVariant.REUSE_EXISTING, true);
        table[EnemySkill.HIT_AND_RUN.ordinal()] = new Profile(
                TriggerCategory.MOVEMENT, TriggerVariant.REUSE_EXISTING, true);
        table[EnemySkill.CHARM_BAT.ordinal()] = new Profile(
                TriggerCategory.MOVEMENT, TriggerVariant.REUSE_EXISTING, true,
                ResultEffect.CONFUSION);

        // 盗み・付与系（盗み＋逃走の高速移動は既存演出を活かし、瞬間アイコン／SEを補う）
        table[EnemySkill.STEAL_AND_FLEE.ordinal()] = new Profile(
                TriggerCategory.STEAL_OR_MARK, TriggerVariant.REUSE_EXISTING, true,
                ResultEffect.ITEM_TAKEN);
        table[EnemySkill.STEAL_AND_FLEE_ENHANCED.ordinal()] = new Profile(
                TriggerCategory.STEAL_OR_MARK, TriggerVariant.REUSE_EXISTING, true,
                ResultEffect.ITEM_TAKEN);
        table[EnemySkill.DISCOUNT_STICKER.ordinal()] = new Profile(
                TriggerCategory.STEAL_OR_MARK, TriggerVariant.DEFAULT, false,
                ResultEffect.STICKER_APPLIED);

        // 投擲系
        table[EnemySkill.MEDAL_THROW.ordinal()] = new Profile(
                TriggerCategory.THROW, TriggerVariant.REUSE_EXISTING, true);

        // 索敵・受動系
        table[EnemySkill.WIDE_CHASE.ordinal()] = new Profile(
                TriggerCategory.PASSIVE_NOTICE, TriggerVariant.DEFAULT, false);
        table[EnemySkill.SUPER_WIDE_CHASE.ordinal()] = new Profile(
                TriggerCategory.PASSIVE_NOTICE, TriggerVariant.DEFAULT, false);
        table[EnemySkill.INDISCRIMINATE_JUSTICE.ordinal()] = new Profile(
                TriggerCategory.PASSIVE_NOTICE, TriggerVariant.DEFAULT, false);
        table[EnemySkill.SLACK_OFF.ordinal()] = new Profile(
                TriggerCategory.PASSIVE_NOTICE, TriggerVariant.DEFAULT, false);

        // 床変化系
        table[EnemySkill.SLIPPERY_TRAIL.ordinal()] = new Profile(
                TriggerCategory.FLOOR_CHANGE, TriggerVariant.DEFAULT, false);
        table[EnemySkill.SLIPPERY_SPREAD.ordinal()] = new Profile(
                TriggerCategory.FLOOR_CHANGE, TriggerVariant.DEFAULT, false);

        // 通常攻撃に付随する純粋な状態異常付与（結果演出のみ）
        table[EnemySkill.POISON_BITE.ordinal()] = new Profile(
                TriggerCategory.NONE, TriggerVariant.DEFAULT, false,
                ResultEffect.POISON);
        table[EnemySkill.POISON_OR_PARALYSIS.ordinal()] = new Profile(
                TriggerCategory.NONE, TriggerVariant.DEFAULT, false,
                ResultEffect.POISON, ResultEffect.PARALYSIS);
        table[EnemySkill.CURSE_SLOW.ordinal()] = new Profile(
                TriggerCategory.NONE, TriggerVariant.DEFAULT, false,
                ResultEffect.SLOW);

        // 叫び・威嚇系（最優先）
        table[EnemySkill.DP_DRAIN_SHOUT.ordinal()] = new Profile(
                TriggerCategory.SHOUT, TriggerVariant.DEFAULT, false,
                ResultEffect.DP_DRAIN, ResultEffect.CONFUSION);

        // 視線・光線系（直線型／落下・柱型）
        table[EnemySkill.PETRIFY_GAZE.ordinal()] = new Profile(
                TriggerCategory.GAZE_BEAM, TriggerVariant.LINEAR, false,
                ResultEffect.PARALYSIS);
        table[EnemySkill.LIGHTNING_BOLT.ordinal()] = new Profile(
                TriggerCategory.GAZE_BEAM, TriggerVariant.PILLAR_DROP, false,
                ResultEffect.PARALYSIS);

        // 吸収・回復系
        table[EnemySkill.LIFE_DRAIN.ordinal()] = new Profile(
                TriggerCategory.DRAIN, TriggerVariant.DEFAULT, false,
                ResultEffect.HP_RECOVERED);
        return table;
    }

    private static Profile[] buildPlayerProfiles() {
        Profile[] table = new Profile[PlayerAction.values().length];
        table[PlayerAction.DP_HIT_AND_AWAY.ordinal()] = new Profile(
                TriggerCategory.MOVEMENT, TriggerVariant.REUSE_EXISTING, true);
        table[PlayerAction.DP_TACKLE.ordinal()] = new Profile(
                TriggerCategory.MOVEMENT, TriggerVariant.REUSE_EXISTING, true);
        table[PlayerAction.THROW.ordinal()] = new Profile(
                TriggerCategory.THROW, TriggerVariant.REUSE_EXISTING, true);
        table[PlayerAction.CART_PUSH.ordinal()] = new Profile(
                TriggerCategory.MOVEMENT, TriggerVariant.REUSE_EXISTING, true);
        return table;
    }

    private static ResultEffect[] buildStatusResults() {
        ResultEffect[] table = new ResultEffect[StatusEffect.Kind.values().length];
        table[StatusEffect.Kind.SLEEP.ordinal()] = ResultEffect.SLEEP;
        table[StatusEffect.Kind.PARALYSIS.ordinal()] = ResultEffect.PARALYSIS;
        table[StatusEffect.Kind.CONFUSION.ordinal()] = ResultEffect.CONFUSION;
        table[StatusEffect.Kind.POISON.ordinal()] = ResultEffect.POISON;
        table[StatusEffect.Kind.HASTE.ordinal()] = ResultEffect.HASTE;
        table[StatusEffect.Kind.SLOW.ordinal()] = ResultEffect.SLOW;
        return table;
    }

    private static Profile[] buildStatusProfiles() {
        StatusEffect.Kind[] kinds = StatusEffect.Kind.values();
        Profile[] table = new Profile[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            table[i] = new Profile(TriggerCategory.NONE, TriggerVariant.DEFAULT, false,
                    STATUS_RESULTS[i]);
        }
        return table;
    }

    /** 敵スキルの2層演出プロファイルを返す（割り当てゼロ）。 */
    public static Profile profileOf(EnemySkill skill) {
        if (skill == null) {
            return null;
        }
        return ENEMY_PROFILES[skill.ordinal()];
    }

    /** 主人公アクションの2層演出プロファイルを返す（割り当てゼロ）。 */
    public static Profile profileOf(PlayerAction action) {
        if (action == null) {
            return null;
        }
        return PLAYER_PROFILES[action.ordinal()];
    }

    /**
     * {@link QuickActionSelector} の DP スキル定数からプロファイルを返す。
     * 未対応のインデックスなら {@code null}。
     */
    public static Profile profileForDpSkill(int dpSkillIndex) {
        if (dpSkillIndex == QuickActionSelector.DP_SKILL_HIT_AND_AWAY) {
            return profileOf(PlayerAction.DP_HIT_AND_AWAY);
        }
        if (dpSkillIndex == QuickActionSelector.DP_SKILL_TACKLE) {
            return profileOf(PlayerAction.DP_TACKLE);
        }
        return null;
    }

    /** 演出軽減フラグを反映した実行方針を作成する。 */
    public static EffectPlan resolve(Profile profile, boolean reducedEffects) {
        if (profile == null) {
            return null;
        }
        return new EffectPlan(profile, reducedEffects);
    }

    /** 状態異常に対応する結果演出種別を返す（割り当てゼロ）。 */
    public static ResultEffect resultEffectOf(StatusEffect.Kind kind) {
        if (kind == null) {
            return null;
        }
        return STATUS_RESULTS[kind.ordinal()];
    }

    /** 状態異常の結果演出プロファイルを返す（割り当てゼロ）。 */
    public static Profile profileOf(StatusEffect.Kind kind) {
        if (kind == null) {
            return null;
        }
        return STATUS_PROFILES[kind.ordinal()];
    }

    /** {@link CombatEffectSystem} の演出軽減設定を参照して実行方針を作成する。 */
    public static EffectPlan resolve(Profile profile, CombatEffectSystem combatEffects) {
        boolean reduced = combatEffects != null && combatEffects.isReducedEffects();
        return resolve(profile, reduced);
    }

    /** 状態異常の結果演出に対する実行方針を作成する。 */
    public static EffectPlan resolveStatus(StatusEffect.Kind kind, CombatEffectSystem combatEffects) {
        return resolve(profileOf(kind), combatEffects);
    }
}
