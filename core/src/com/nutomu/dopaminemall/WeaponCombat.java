package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 武器の通常攻撃ダメージ解決（Issue #199）。
 * 「1打ごとのダメージ計算（特効・クリティカル・スタンガン追加固定ダメージ）」と
 * 「攻撃アクション末尾の1ターン1回判定（#201 組み合わせ効果のフック）」を分離し、
 * OpenGL 非依存・GWT 互換で単体テスト可能にする。
 */
public final class WeaponCombat {

    private WeaponCombat() {
    }

    /** 1打分の結果。 */
    public static final class HitOutcome {
        public final int damage;
        public final boolean critical;
        public final boolean slayer;
        public final int specialProcDamage;

        public HitOutcome(int damage, boolean critical, boolean slayer, int specialProcDamage) {
            this.damage = damage;
            this.critical = critical;
            this.slayer = slayer;
            this.specialProcDamage = specialProcDamage;
        }
    }

    /** 1回の攻撃アクション全体（通常1打／2回攻撃は最大2打）の結果。 */
    public static final class ActionOutcome {
        public final List<HitOutcome> hits;
        public final int totalDamage;
        public final int landedHits;
        public final boolean anyCritical;
        public final boolean anySlayer;
        public final int totalSpecialProcDamage;
        /** 攻撃アクション末尾の1ターン1回判定フックが実行された回数（0 または 1）。 */
        public final int postActionRollCount;

        public ActionOutcome(List<HitOutcome> hits, int totalDamage, int landedHits,
                             boolean anyCritical, boolean anySlayer,
                             int totalSpecialProcDamage, int postActionRollCount) {
            this.hits = Collections.unmodifiableList(hits);
            this.totalDamage = totalDamage;
            this.landedHits = landedHits;
            this.anyCritical = anyCritical;
            this.anySlayer = anySlayer;
            this.totalSpecialProcDamage = totalSpecialProcDamage;
            this.postActionRollCount = postActionRollCount;
        }
    }

    /**
     * 1打あたりの実効攻撃力を算出する（Issue #203）。
     * <ul>
     *   <li>2回攻撃効果（固有または魔改造による転移）を持つ武器は、
     *       基礎攻撃力＋レベルボーナス＋武器ボーナス（強化・割引込み）にドーパミン補正を掛けた
     *       {@code playerAttack} 全体へ {@link ItemEffect#DOUBLE_ATTACK_BASE_SCALE}（0.625）を掛ける。
     *       （レベルボーナス・強化値・ドーパミン補正はすべて係数の内側に入る）</li>
     *   <li>端数は1打攻撃力の段階では丸めず小数（double）のまま保持する
     *       （例：素の傘は 8×0.625＝5.0 で2打合計10.0、素のバットは 12×0.625＝7.5 で2打合計15.0）。
     *       実ダメージの整数化は各ヒットの {@link Enemy#calcDamage} 内 {@code Math.round} で行う。</li>
     * </ul>
     */
    public static double perHitAttack(double playerAttack, Item weapon) {
        if (weapon != null && weapon.hasDoubleAttack()) {
            return playerAttack * ItemEffect.DOUBLE_ATTACK_BASE_SCALE;
        }
        return playerAttack;
    }

    /**
     * 1打分のダメージを計算して敵 HP に適用する。
     * 順序: 1打攻撃力（2回攻撃なら全体に0.625倍）→ 防御後ダメージ × 部位倍率
     * → 特効(1.5倍) → クリティカル(2倍・係数適用後の1打攻撃力25%を下限保証)
     * → 生存時にスタンガン追加固定ダメージ。
     */
    public static HitOutcome resolveSingleHit(double playerAttack, Item weapon,
                                              Enemy target, double partMult, Random rng) {
        if (partMult <= 0.0 || !target.isAlive()) {
            return new HitOutcome(0, false, false, 0);
        }
        double hitAttack = perHitAttack(playerAttack, weapon);
        int postDef = Enemy.calcDamage(hitAttack, target.defense, rng);
        int dmg = Math.max(1, (int) Math.round(postDef * partMult));

        boolean slayer = weapon != null && weapon.hasSlayerAgainst(target.kind.category());
        if (slayer) {
            dmg = ItemEffect.applySlayerDamage(dmg);
        }

        double critChance = weapon != null ? weapon.critChance() : 0.0;
        boolean critical = critChance > 0.0 && rng != null && rng.nextDouble() < critChance;
        if (critical) {
            // クリティカル25%下限保証は、2回攻撃係数適用後の1打攻撃力（hitAttack）を基準とする（Issue #203）。
            dmg = ItemEffect.applyCritDamage(dmg, hitAttack);
        }

        target.hp = Math.max(0, target.hp - dmg);

        int extra = 0;
        if (dmg > 0 && target.isAlive() && weapon != null
                && weapon.kind.specialWeapon
                && rng != null && rng.nextDouble() < weapon.kind.procChance()) {
            extra = target.takeFixedDamage(weapon.kind.procFixedDamage(), partMult);
            dmg += extra;
        }
        return new HitOutcome(dmg, critical, slayer, extra);
    }

    /**
     * 1回の通常攻撃アクションを解決する。
     * 2回攻撃武器は1打目で敵が倒れなければ2打目を行う。
     * 攻撃アクション末尾の判定（#201 組み合わせ効果用）は、1発以上命中した場合に1ターン1回だけ実行する。
     */
    public static ActionOutcome resolveAttackAction(double playerAttack, Item weapon,
                                                    Enemy target, double partMult, Random rng) {
        int baseHits = (weapon != null && weapon.hasDoubleAttack()) ? 2 : 1;
        int comboHits = 1;
        if (weapon != null && weapon.comboEffect != null
                && weapon.comboEffect.kind == ComboEffect.Kind.WEAPON_FOLLOW_UP) {
            comboHits = ComboEffect.rollFollowUpHitCount(weapon.comboEffect.effectiveTier(), rng);
        }
        int maxHits = Math.max(baseHits, comboHits);
        List<HitOutcome> hits = new ArrayList<HitOutcome>(maxHits);
        int totalDamage = 0;
        int landedHits = 0;
        boolean anyCritical = false;
        boolean anySlayer = false;
        int totalSpecial = 0;

        for (int i = 0; i < maxHits; i++) {
            if (!target.isAlive()) {
                break;
            }
            HitOutcome hit = resolveSingleHit(playerAttack, weapon, target, partMult, rng);
            hits.add(hit);
            totalDamage += hit.damage;
            if (hit.damage > 0) {
                landedHits++;
            }
            if (hit.critical) {
                anyCritical = true;
            }
            if (hit.slayer) {
                anySlayer = true;
            }
            totalSpecial += hit.specialProcDamage;
            if (partMult <= 0.0) {
                break;
            }
        }

        // 第3段階（Issue #201 組み合わせ効果）の1ターン1回判定フック。
        // 2回攻撃でも1発以上命中していれば判定回数は必ず1回に留める。
        int postActionRolls = 0;
        if (landedHits > 0) {
            postActionRolls = resolvePostAttackAction(weapon, target, landedHits, rng);
        }

        return new ActionOutcome(hits, totalDamage, landedHits,
                anyCritical, anySlayer, totalSpecial, postActionRolls);
    }

    /**
     * 攻撃アクション末尾の1ターン1回判定フック（Issue #201 組み合わせ効果の拡張ポイント）。
     * 現段階（#199）では判定機会の発生回数（1）のみを返す。
     */
    static int resolvePostAttackAction(Item weapon, Enemy target, int landedHits, Random rng) {
        return landedHits > 0 ? 1 : 0;
    }
}
