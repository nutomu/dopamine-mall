package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 魔改造の組み合わせ効果テーブル（14セル・カテゴリ判定・発動率・端数・専用1枠・素材ボーナス合算）の
 * 単体テスト（Issue #201 / #195分割3/3）。
 */
public class ComboEffectTest {

    @Test
    public void allFourteenCellsAreReachableAndDistinct() {
        Set<ComboEffect.Kind> seen = new HashSet<ComboEffect.Kind>();
        Item.Type[] baseTypes = {Item.Type.WEAPON, Item.Type.ARMOR};
        ComboEffect.MaterialCategory[] cats = ComboEffect.MaterialCategory.values();
        assertEquals(7, cats.length);

        for (int b = 0; b < baseTypes.length; b++) {
            for (int c = 0; c < cats.length; c++) {
                ComboEffect.Kind k = ComboEffect.Kind.lookup(baseTypes[b], cats[c]);
                assertNotNull("Missing cell for " + baseTypes[b] + " + " + cats[c], k);
                assertTrue("Duplicate cell: " + k, seen.add(k));
            }
        }
        assertEquals(14, seen.size());
    }

    @Test
    public void materialClassificationFollowsConsensusPriorityDpBeforeHeal() {
        // 武器・防具
        assertEquals(ComboEffect.MaterialCategory.WEAPON, ComboEffect.classifyMaterial(Item.Kind.UMBRELLA));
        assertEquals(ComboEffect.MaterialCategory.WEAPON, ComboEffect.classifyMaterial(Item.Kind.STUN_GUN));
        assertEquals(ComboEffect.MaterialCategory.ARMOR, ComboEffect.classifyMaterial(Item.Kind.APRON));
        assertEquals(ComboEffect.MaterialCategory.ARMOR, ComboEffect.classifyMaterial(Item.Kind.PROTECTOR));
        // DP系 ＞ 回復系（ドリンク・スイーツはDP系、おにぎりは回復系）
        assertEquals(ComboEffect.MaterialCategory.DP, ComboEffect.classifyMaterial(Item.Kind.DRINK));
        assertEquals(ComboEffect.MaterialCategory.DP, ComboEffect.classifyMaterial(Item.Kind.SWEETS));
        assertEquals(ComboEffect.MaterialCategory.HEAL, ComboEffect.classifyMaterial(Item.Kind.ONIGIRI));
        // ガジェット（状態異常・花火・爆竹・カフェイン）
        assertEquals(ComboEffect.MaterialCategory.GADGET, ComboEffect.classifyMaterial(Item.Kind.BUZZER));
        assertEquals(ComboEffect.MaterialCategory.GADGET, ComboEffect.classifyMaterial(Item.Kind.TEAR_SPRAY));
        assertEquals(ComboEffect.MaterialCategory.GADGET, ComboEffect.classifyMaterial(Item.Kind.CAFFEINE));
        assertEquals(ComboEffect.MaterialCategory.GADGET, ComboEffect.classifyMaterial(Item.Kind.SPARKLER));
        assertEquals(ComboEffect.MaterialCategory.GADGET, ComboEffect.classifyMaterial(Item.Kind.FIRECRACKER));
        // 投げ物（通常投擲）
        assertEquals(ComboEffect.MaterialCategory.THROWING, ComboEffect.classifyMaterial(Item.Kind.DARTS));
        assertEquals(ComboEffect.MaterialCategory.THROWING, ComboEffect.classifyMaterial(Item.Kind.MARBLE));
        assertEquals(ComboEffect.MaterialCategory.THROWING, ComboEffect.classifyMaterial(Item.Kind.BOWLING_BALL));
        // その他（フォールバック）
        assertEquals(ComboEffect.MaterialCategory.OTHER, ComboEffect.classifyMaterial(Item.Kind.POLISHING_AGENT));
    }

    @Test
    public void triggerRateFormulasAndCapsMatchConsensus() {
        // 通常枠: 10% + R*0.15% + bonus (max 40%)
        ComboEffect normalLowR = new ComboEffect(ComboEffect.Kind.WEAPON_GUARD_BREAK, 0);
        assertEquals(10.0, normalLowR.triggerRatePercent(0), 1e-6);
        assertEquals(25.0, normalLowR.triggerRatePercent(15), 1e-6);

        ComboEffect normalHighR = new ComboEffect(ComboEffect.Kind.WEAPON_VAMPIRISM, 100);
        assertEquals(25.0, normalHighR.triggerRatePercent(0), 1e-6);
        assertEquals(40.0, normalHighR.triggerRatePercent(15), 1e-6);
        assertEquals(40.0, normalHighR.triggerRatePercent(50), 1e-6);

        // 低確率枠: 5% + R*0.10% + bonus (max 30%)
        ComboEffect lowLowR = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 0);
        assertEquals(5.0, lowLowR.triggerRatePercent(0), 1e-6);
        assertEquals(20.0, lowLowR.triggerRatePercent(15), 1e-6);

        // 武器低確率枠の上限確認
        ComboEffect weaponLowHighR = new ComboEffect(ComboEffect.Kind.WEAPON_PARALYZE, 100);
        assertEquals(15.0, weaponLowHighR.triggerRatePercent(0), 1e-6);
        assertEquals(30.0, weaponLowHighR.triggerRatePercent(15), 1e-6);
        assertEquals(30.0, weaponLowHighR.triggerRatePercent(30), 1e-6);

        // 防具段階別発動率（Issue #522）: 高R帯限定（竹8%/松14% + bonus max 30%）
        ComboEffect dodgeTake = new ComboEffect(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 75);
        assertEquals(8.0, dodgeTake.triggerRatePercent(0), 1e-6);
        assertEquals(23.0, dodgeTake.triggerRatePercent(15), 1e-6);
        ComboEffect dodgeMatsu = new ComboEffect(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 100);
        assertEquals(14.0, dodgeMatsu.triggerRatePercent(0), 1e-6);
        assertEquals(29.0, dodgeMatsu.triggerRatePercent(15), 1e-6);
        assertEquals(29.0, dodgeMatsu.triggerRatePercent(30), 1e-6);

        // 防具通常3段階（梅15%/竹22%/松30% + bonus max 40%）
        assertEquals(15.0, new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 10).triggerRatePercent(0), 1e-6);
        assertEquals(22.0, new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 50).triggerRatePercent(0), 1e-6);
        assertEquals(30.0, new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 80).triggerRatePercent(0), 1e-6);
        assertEquals(40.0, new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 80).triggerRatePercent(15), 1e-6);

        // 防具盗難防止（梅50%/竹75%/松100% + bonus max 100%）
        assertEquals(50.0, new ComboEffect(ComboEffect.Kind.ARMOR_ANTI_THEFT, 10).triggerRatePercent(0), 1e-6);
        assertEquals(75.0, new ComboEffect(ComboEffect.Kind.ARMOR_ANTI_THEFT, 50).triggerRatePercent(0), 1e-6);
        assertEquals(100.0, new ComboEffect(ComboEffect.Kind.ARMOR_ANTI_THEFT, 75).triggerRatePercent(0), 1e-6);
        assertEquals(100.0, new ComboEffect(ComboEffect.Kind.ARMOR_ANTI_THEFT, 75).triggerRatePercent(15), 1e-6);
    }

    @Test
    public void roundingAndMathRulesMatchThreeMemberConsensus() {
        // 緊急回避: 半減切り上げ（3->2, 1->1, 4->2, 5->3）
        assertEquals(1, ComboEffect.calcEmergencyDodgeDamage(1));
        assertEquals(1, ComboEffect.calcEmergencyDodgeDamage(2));
        assertEquals(2, ComboEffect.calcEmergencyDodgeDamage(3));
        assertEquals(2, ComboEffect.calcEmergencyDodgeDamage(4));
        assertEquals(3, ComboEffect.calcEmergencyDodgeDamage(5));

        // ガードブレイク: floor(DEF / 2), 最低1
        assertEquals(1, ComboEffect.calcGuardBreakBonus(0.0));
        assertEquals(1, ComboEffect.calcGuardBreakBonus(1.9));
        assertEquals(1, ComboEffect.calcGuardBreakBonus(2.0));
        assertEquals(2, ComboEffect.calcGuardBreakBonus(5.0));
        assertEquals(5, ComboEffect.calcGuardBreakBonus(11.0));

        // 吸血: 与ダメ20%、最低1・上限5
        assertEquals(0, ComboEffect.calcVampirismHeal(0));
        assertEquals(1, ComboEffect.calcVampirismHeal(1));
        assertEquals(1, ComboEffect.calcVampirismHeal(5));
        assertEquals(3, ComboEffect.calcVampirismHeal(15));
        assertEquals(5, ComboEffect.calcVampirismHeal(25));
        assertEquals(5, ComboEffect.calcVampirismHeal(100));

        // 鉄壁: 30%軽減（最低1）
        assertEquals(1, ComboEffect.calcIronWallDamage(1));
        assertEquals(7, ComboEffect.calcIronWallDamage(10));

        // トゲ反射: 25%（最低1）
        assertEquals(1, ComboEffect.calcThornsDamage(1));
        assertEquals(3, ComboEffect.calcThornsDamage(10));

        // 衝撃波 (+3..+5)・小銭拾い (10..30)
        Random rng = new Random(42L);
        for (int i = 0; i < 50; i++) {
            int sw = ComboEffect.rollShockwaveDamage(rng);
            assertTrue(sw >= 3 && sw <= 5);
            int g = ComboEffect.rollGoldDrop(rng);
            assertTrue(g >= 10 && g <= 30);
        }
    }

    @Test
    public void paralyzeBossHalvingAndPerEnemyCooldownWork() {
        ComboEffect stun = new ComboEffect(ComboEffect.Kind.WEAPON_PARALYZE, 100);
        // R100 + bonus 15 -> 30% normal, 15% boss
        assertEquals(30.0, stun.effectiveParalyzeRatePercent(15, false), 1e-6);
        assertEquals(15.0, stun.effectiveParalyzeRatePercent(15, true), 1e-6);

        Enemy enemy = new Enemy(Enemy.Kind.DOPAKID_MALE, 1, 1, 1, false);
        assertTrue(ComboEffect.canTriggerParalyzeOn(enemy, 10));
        enemy.lastComboStunTurn = 10;
        assertFalse("Same turn blocked", ComboEffect.canTriggerParalyzeOn(enemy, 10));
        assertFalse("Next consecutive turn blocked (1-turn gap)", ComboEffect.canTriggerParalyzeOn(enemy, 11));
        assertTrue("Turn after 1-turn gap allowed", ComboEffect.canTriggerParalyzeOn(enemy, 12));
    }

    @Test
    public void customShopCarriesOverMaterialComboBonusAndSupportsKeepOrReplace() {
        Item base = new Item(Item.Kind.FRYING_PAN, 0, 0);
        base.comboBonusPercent = 5;
        base.effects.clear();
        base.effects.add(ItemEffect.crit(20));
        base.effects.add(ItemEffect.doubleAttack());

        Item mat1 = new Item(Item.Kind.ONIGIRI, 0, 0);
        mat1.comboBonusPercent = 10;

        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(mat1);

        CustomShop.Preview prev1 = CustomShop.preview(base, mat1, FloorEvent.NONE);
        assertNotNull(prev1);
        assertNull(prev1.existingComboEffect);
        assertEquals(ComboEffect.Kind.WEAPON_VAMPIRISM, prev1.candidateComboEffect.kind);
        assertEquals(15, prev1.previewComboBonusPercent);
        assertFalse(prev1.canChooseComboKeepOrReplace);

        CustomShop.Result r1 = CustomShop.execute(inv, 0, 1, 0, true,
                base, null, 5000, FloorEvent.NONE, new Random(1L));
        assertEquals(CustomShop.Status.OK, r1.status);
        // 専用1枠なので既存の転移効果2枠はそのまま保持される
        assertEquals(2, base.effects.size());
        assertNotNull(base.comboEffect);
        assertEquals(ComboEffect.Kind.WEAPON_VAMPIRISM, base.comboEffect.kind);
        assertEquals(15, base.comboBonusPercent);

        // 2回目：既に組み合わせ効果があるベースへ別素材（ドリンク＝DP系→高揚）を合成
        Item mat2 = new Item(Item.Kind.DRINK, 0, 0);
        mat2.comboBonusPercent = 10; // 合算25 -> キャップ15
        inv.add(mat2);

        CustomShop.Preview prev2 = CustomShop.preview(base, mat2, FloorEvent.NONE);
        assertTrue(prev2.canChooseComboKeepOrReplace);
        assertEquals(ComboEffect.Kind.WEAPON_VAMPIRISM, prev2.existingComboEffect.kind);
        assertEquals(ComboEffect.Kind.WEAPON_ELATION, prev2.candidateComboEffect.kind);
        assertEquals(15, prev2.previewComboBonusPercent);

        // replaceComboEffect = false で既存維持
        CustomShop.Result r2 = CustomShop.execute(inv, 0, 1, 0, false,
                base, null, 5000, FloorEvent.NONE, new Random(2L));
        assertEquals(CustomShop.Status.OK, r2.status);
        assertEquals(ComboEffect.Kind.WEAPON_VAMPIRISM, base.comboEffect.kind);
        assertEquals(15, base.comboBonusPercent);

        // replaceComboEffect = true で新効果へ置換
        Item mat3 = new Item(Item.Kind.DRINK, 0, 0);
        inv.add(mat3);
        CustomShop.Result r3 = CustomShop.execute(inv, 0, 1, 0, true,
                base, null, 5000, FloorEvent.NONE, new Random(3L));
        assertEquals(CustomShop.Status.OK, r3.status);
        assertEquals(ComboEffect.Kind.WEAPON_ELATION, base.comboEffect.kind);
    }

    @Test
    public void inventoryEffectLineIncludesComboEffectNameAndRate() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item weapon = new Item(Item.Kind.FRYING_PAN, 0, 0);
        weapon.comboEffect = new ComboEffect(ComboEffect.Kind.WEAPON_VAMPIRISM, 20);
        weapon.comboBonusPercent = 5;
        String wLine = MallOverlayRenderer.formatInventoryEffectLine(weapon);
        assertTrue("Expected combo label in weapon detail: " + wLine, wLine.contains("[HP吸収（梅）(18%)]"));

        Item armor = new Item(Item.Kind.JACKET, 0, 0);
        armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 100);
        armor.comboBonusPercent = 15;
        String aLine = MallOverlayRenderer.formatInventoryEffectLine(armor);
        assertTrue("Expected combo label in armor detail: " + aLine, aLine.contains("[緊急回避（松）(29%)]"));
    }

    @Test
    public void encyclopediaKeysUseKanjiZukanNoHiragana() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        String[] keys = {
                "title.menu_encyclopedia",
                "enc.title",
                "enc.tab_records",
                "menu.tab_encyclopedia",
                "enc.detail_unlocked"
        };
        for (int i = 0; i < keys.length; i++) {
            String val = Localization.t(keys[i], "敵");
            assertTrue("Expected 図鑑 in " + keys[i] + ": " + val, val.contains("図鑑"));
            assertFalse("Unexpected ずかん in " + keys[i] + ": " + val, val.contains("ずかん"));
        }
    }

    @Test
    public void armorComboPreDamageBuffersMessageForPostHitDisplayAndRespectsTurnReset() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item armor = new Item(Item.Kind.JACKET, 0, 0);
        armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 100);
        armor.comboBonusPercent = 15; // 40% trigger rate

        // 必ず発動する乱数（nextDouble() -> 0.0）
        Random alwaysProcRng = new Random(0L) {
            @Override
            public double nextDouble() {
                return 0.0;
            }
        };

        int[] lastTurn = {-1};
        String[] msgOut = new String[1];
        String[] eventOut = new String[1];
        int reduced = MallScreen.resolveArmorComboPreDamage(
                armor, 10, 42, lastTurn, alwaysProcRng, msgOut, eventOut);

        // 鉄壁（松: R100）は40%軽減 -> 10 -> 6
        assertEquals(6, reduced);
        assertEquals(Localization.t("msg.combo_iron_wall"), msgOut[0]);
        assertEquals("combo_iron_wall", eventOut[0]);

        // 被弾メッセージ → 防具コンボメッセージの順に積まれることを検証（Issue #213）
        MessageLog log = new MessageLog(10);
        String hitMsg = Localization.t("msg.hit_by", "テスト敵", reduced);
        log.add(1, hitMsg, NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B);
        log.add(1, msgOut[0], NotificationBanner.NORMAL_R, NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B);
        assertEquals(2, log.size());
        assertEquals(hitMsg, log.get(0).text);
        assertEquals(Localization.t("msg.combo_iron_wall"), log.get(1).text);

        // 防御系（鉄壁・緊急回避）は被弾ごと抽選（Issue #522）: 同一ターン内の2回目も発動する
        String[] msgOut2 = new String[1];
        String[] eventOut2 = new String[1];
        int sameTurnDmg = MallScreen.resolveArmorComboPreDamage(
                armor, 10, 42, lastTurn, alwaysProcRng, msgOut2, eventOut2);
        assertEquals(6, sameTurnDmg);
        assertEquals(Localization.t("msg.combo_iron_wall"), msgOut2[0]);
        assertEquals("combo_iron_wall", eventOut2[0]);

        Item dodgeArmor = new Item(Item.Kind.JACKET, 0, 0);
        dodgeArmor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 100);
        dodgeArmor.comboBonusPercent = 15;
        String[] msgOut3 = new String[1];
        String[] eventOut3 = new String[1];
        int dodged = MallScreen.resolveArmorComboPreDamage(
                dodgeArmor, 10, 42, lastTurn, alwaysProcRng, msgOut3, eventOut3);
        assertEquals(5, dodged);
        assertEquals(Localization.t("msg.combo_emergency_dodge"), msgOut3[0]);
        assertEquals("combo_emergency_dodge", eventOut3[0]);
    }

    @Test
    public void resolveTierFollowsPerEffectThresholdsAndSerializerEmitsOptionalTier() {
        // 連続攻撃の王道ライン: R<35 梅 / 35..69 竹 / 70..84 松 / R>=85 特上
        assertEquals(ComboEffect.EffectTier.UME, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 0));
        assertEquals(ComboEffect.EffectTier.UME, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 34));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 35));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 69));
        assertEquals(ComboEffect.EffectTier.MATSU, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 70));
        assertEquals(ComboEffect.EffectTier.MATSU, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 84));
        assertEquals(ComboEffect.EffectTier.TOKUJOU, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 85));
        assertEquals(ComboEffect.EffectTier.TOKUJOU, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_FOLLOW_UP, 100));

        // 通常3段階: R<35 梅 / 35..69 竹 / R>=70 松
        assertEquals(ComboEffect.EffectTier.UME, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_VAMPIRISM, 34));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_VAMPIRISM, 35));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_VAMPIRISM, 69));
        assertEquals(ComboEffect.EffectTier.MATSU, ComboEffect.resolveTier(ComboEffect.Kind.WEAPON_VAMPIRISM, 70));

        // 高R帯限定（梅なし）: R<75 null / 75..84 竹 / R>=85 松
        assertNull(ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_COUNTER, 74));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_COUNTER, 75));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_COUNTER, 84));
        assertEquals(ComboEffect.EffectTier.MATSU, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_COUNTER, 85));
        assertNull(ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 0));
        assertNull(ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 74));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 75));
        assertEquals(ComboEffect.EffectTier.MATSU, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 85));

        // 盗難防止: R<35 梅(50%) / 35..74 竹(75%) / R>=75 松(100%)
        assertEquals(ComboEffect.EffectTier.UME, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_ANTI_THEFT, 34));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_ANTI_THEFT, 35));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_ANTI_THEFT, 74));
        assertEquals(ComboEffect.EffectTier.MATSU, ComboEffect.resolveTier(ComboEffect.Kind.ARMOR_ANTI_THEFT, 75));
        assertEquals(50, ComboEffect.antiTheftRatePercent(ComboEffect.EffectTier.UME));
        assertEquals(75, ComboEffect.antiTheftRatePercent(ComboEffect.EffectTier.TAKE));
        assertEquals(100, ComboEffect.antiTheftRatePercent(ComboEffect.EffectTier.MATSU));

        // GameStateSerializer: tier ありなら "tier" フィールド出力、null なら省略
        Item withTier = new Item(Item.Kind.JACKET, 0, 0);
        withTier.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_ANTI_THEFT, 74);
        StringBuilder sb1 = new StringBuilder();
        GameStateSerializer.appendComboEffect(sb1, withTier);
        assertTrue(sb1.toString().contains("\"tier\":\"TAKE\""));

        Item withoutTier = new Item(Item.Kind.JACKET, 0, 0);
        withoutTier.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_COUNTER, 50, null);
        StringBuilder sb2 = new StringBuilder();
        GameStateSerializer.appendComboEffect(sb2, withoutTier);
        assertFalse(sb2.toString().contains("\"tier\""));
    }

    @Test
    public void followUpHitCountMatchesAllSixDistributions() {
        int[][] cases = {
                // {tierOrdinal, p, expectedHits}
                {ComboEffect.EffectTier.UME.ordinal(), 0, 1},
                {ComboEffect.EffectTier.UME.ordinal(), 89, 1},
                {ComboEffect.EffectTier.UME.ordinal(), 90, 2},
                {ComboEffect.EffectTier.UME.ordinal(), 99, 2},
                {ComboEffect.EffectTier.TAKE.ordinal(), 79, 1},
                {ComboEffect.EffectTier.TAKE.ordinal(), 80, 2},
                {ComboEffect.EffectTier.MATSU.ordinal(), 79, 1},
                {ComboEffect.EffectTier.MATSU.ordinal(), 80, 2},
                {ComboEffect.EffectTier.MATSU.ordinal(), 89, 2},
                {ComboEffect.EffectTier.MATSU.ordinal(), 90, 3},
                {ComboEffect.EffectTier.TOKUJOU.ordinal(), 69, 1},
                {ComboEffect.EffectTier.TOKUJOU.ordinal(), 70, 2},
                {ComboEffect.EffectTier.TOKUJOU.ordinal(), 89, 2},
                {ComboEffect.EffectTier.TOKUJOU.ordinal(), 90, 3},
                {ComboEffect.EffectTier.UN.ordinal(), 94, 1},
                {ComboEffect.EffectTier.UN.ordinal(), 95, 4},
                {ComboEffect.EffectTier.UN.ordinal(), 98, 4},
                {ComboEffect.EffectTier.UN.ordinal(), 99, 5},
                {ComboEffect.EffectTier.RAN.ordinal(), 89, 1},
                {ComboEffect.EffectTier.RAN.ordinal(), 90, 2},
                {ComboEffect.EffectTier.RAN.ordinal(), 94, 3},
                {ComboEffect.EffectTier.RAN.ordinal(), 97, 4},
                {ComboEffect.EffectTier.RAN.ordinal(), 99, 5},
        };
        ComboEffect.EffectTier[] tiers = ComboEffect.EffectTier.values();
        for (int i = 0; i < cases.length; i++) {
            final int p = cases[i][1];
            Random fixed = new Random(0L) {
                @Override
                public int nextInt(int bound) {
                    return p;
                }
            };
            ComboEffect.EffectTier tier = tiers[cases[i][0]];
            assertEquals("tier=" + tier + " p=" + p, cases[i][2],
                    ComboEffect.rollFollowUpHitCount(tier, fixed));
        }
    }

    @Test
    public void followUpRomanTierLocksAtPreviewAndMatchesExecution() {
        // R >= 75: roll=0.05 -> RAN, roll=0.20 -> UN, roll=0.50 -> royal line
        Random ranRng = new Random(0L) {
            @Override public double nextDouble() { return 0.05; }
        };
        Random unRng = new Random(0L) {
            @Override public double nextDouble() { return 0.20; }
        };
        Random royalRng = new Random(0L) {
            @Override public double nextDouble() { return 0.50; }
        };
        assertEquals(ComboEffect.EffectTier.RAN, ComboEffect.resolveFollowUpTier(80, ranRng));
        assertEquals(ComboEffect.EffectTier.UN, ComboEffect.resolveFollowUpTier(80, unRng));
        assertEquals(ComboEffect.EffectTier.MATSU, ComboEffect.resolveFollowUpTier(80, royalRng));
        assertEquals(ComboEffect.EffectTier.TOKUJOU, ComboEffect.resolveFollowUpTier(90, royalRng));
        // R < 75: roll=0.05 -> UN, roll=0.20 -> royal line (never RAN)
        assertEquals(ComboEffect.EffectTier.UN, ComboEffect.resolveFollowUpTier(40, ranRng));
        assertEquals(ComboEffect.EffectTier.TAKE, ComboEffect.resolveFollowUpTier(40, unRng));

        // Step3 プレビューで確定した候補が実行結果と一致することを確認
        Item base = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item mat = new Item(Item.Kind.UMBRELLA, 0, 0);
        List<Item> inv = new ArrayList<Item>();
        inv.add(base);
        inv.add(mat);
        CustomShopSession session = new CustomShopSession();
        session.enterCustomize(inv);
        assertEquals(CustomShop.Status.OK, session.confirmBase(0, inv));
        assertEquals(CustomShop.Status.OK, session.confirmMaterial(1, inv, FloorEvent.NONE, ranRng));
        ComboEffect locked = session.lockedCandidateCombo();
        assertNotNull(locked);
        assertEquals(ComboEffect.Kind.WEAPON_FOLLOW_UP, locked.kind);
        assertEquals(ComboEffect.EffectTier.UN, locked.tier);

        // 何度 currentPreview を呼んでも同じ段階が返る
        CustomShop.Preview p1 = session.currentPreview(inv, FloorEvent.NONE);
        CustomShop.Preview p2 = session.currentPreview(inv, FloorEvent.NONE);
        assertEquals(locked, p1.candidateComboEffect);
        assertEquals(locked, p2.candidateComboEffect);

        // 実行時にも同じ候補（presetCandidateCombo）が適用される
        boolean[] mask = CustomShop.initialEffectSelection(p1.effectCandidates);
        CustomShop.Result res = CustomShop.executeWithSelectedEffects(
                inv, 0, 1, mask, true, locked, base, null, 5000, FloorEvent.NONE, royalRng);
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals(locked, base.comboEffect);
    }

    @Test
    public void stealPerEnemyCapAndWeaponTierLabelsWork() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Enemy enemy = new Enemy(Enemy.Kind.DOPAKID_MALE, 1, 1, 1, false);
        assertTrue(ComboEffect.canTriggerStealOn(enemy));
        enemy.comboStealCount = 1;
        assertTrue(ComboEffect.canTriggerStealOn(enemy));
        enemy.comboStealCount = ComboEffect.STEAL_MAX_PER_ENEMY;
        assertFalse(ComboEffect.canTriggerStealOn(enemy));

        ComboEffect followUp = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 90, ComboEffect.EffectTier.TOKUJOU);
        assertEquals("連続攻撃（特上）", followUp.label());
        assertEquals("連続攻撃（特上）", followUp.labelWithRate(0));

        assertEquals(0.15, ComboEffect.bonusAttackDamageRatio(ComboEffect.EffectTier.UME), 1e-6);
        assertEquals(0.25, ComboEffect.bonusAttackDamageRatio(ComboEffect.EffectTier.TAKE), 1e-6);
        assertEquals(0.35, ComboEffect.bonusAttackDamageRatio(ComboEffect.EffectTier.MATSU), 1e-6);
    }

    @Test
    public void armorTieredEffectsAndTurnLimitsMatchIssue522Consensus() {
        Localization.setLanguage(Localization.Language.JAPANESE);

        // 発動回数制限: 回復系のみ1ターン最大1回、防御・反撃・盗難防止系は被弾／盗難ごと抽選
        assertTrue(ComboEffect.isArmorTurnLimited(ComboEffect.Kind.ARMOR_AUTO_REGEN));
        assertTrue(ComboEffect.isArmorTurnLimited(ComboEffect.Kind.ARMOR_ADRENALINE));
        assertFalse(ComboEffect.isArmorTurnLimited(ComboEffect.Kind.ARMOR_COUNTER));
        assertFalse(ComboEffect.isArmorTurnLimited(ComboEffect.Kind.ARMOR_IRON_WALL));
        assertFalse(ComboEffect.isArmorTurnLimited(ComboEffect.Kind.ARMOR_THORNS));
        assertFalse(ComboEffect.isArmorTurnLimited(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE));
        assertFalse(ComboEffect.isArmorTurnLimited(ComboEffect.Kind.ARMOR_ANTI_THEFT));

        // 段階別効果量
        assertEquals(1.15, ComboEffect.counterScale(ComboEffect.EffectTier.TAKE), 1e-6);
        assertEquals(1.35, ComboEffect.counterScale(ComboEffect.EffectTier.MATSU), 1e-6);

        assertEquals(8, ComboEffect.calcIronWallDamage(10, ComboEffect.EffectTier.UME));   // 20%軽減
        assertEquals(7, ComboEffect.calcIronWallDamage(10, ComboEffect.EffectTier.TAKE));  // 30%軽減
        assertEquals(6, ComboEffect.calcIronWallDamage(10, ComboEffect.EffectTier.MATSU)); // 40%軽減

        assertEquals(2, ComboEffect.autoRegenHp(ComboEffect.EffectTier.UME));
        assertEquals(3, ComboEffect.autoRegenHp(ComboEffect.EffectTier.TAKE));
        assertEquals(5, ComboEffect.autoRegenHp(ComboEffect.EffectTier.MATSU));

        assertEquals(4, ComboEffect.adrenalineDpGain(ComboEffect.EffectTier.UME));
        assertEquals(6, ComboEffect.adrenalineDpGain(ComboEffect.EffectTier.TAKE));
        assertEquals(9, ComboEffect.adrenalineDpGain(ComboEffect.EffectTier.MATSU));

        assertEquals(2, ComboEffect.calcThornsDamage(10, ComboEffect.EffectTier.UME));   // 20%反射
        assertEquals(3, ComboEffect.calcThornsDamage(10, ComboEffect.EffectTier.TAKE));  // 25%反射
        assertEquals(4, ComboEffect.calcThornsDamage(10, ComboEffect.EffectTier.MATSU)); // 35%反射

        // 段階付きラベルと段階別説明文（日英）
        ComboEffect wallMatsu = new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 80);
        assertEquals("鉄壁（松）", wallMatsu.label());
        assertEquals("被弾時のダメージを40%軽減する", wallMatsu.description());

        ComboEffect counterTake = new ComboEffect(ComboEffect.Kind.ARMOR_COUNTER, 80);
        assertEquals("カウンター（竹）", counterTake.label());
        assertEquals("被弾時に115%威力で反撃する", counterTake.description());

        ComboEffect regenUme = new ComboEffect(ComboEffect.Kind.ARMOR_AUTO_REGEN, 10);
        assertEquals("自動再生（梅）", regenUme.label());
        assertEquals("被弾時にHPを2回復する", regenUme.description());

        // 旧セーブ互換（R < 75 の ARMOR_COUNTER で tier == null）
        ComboEffect legacyCounter = new ComboEffect(ComboEffect.Kind.ARMOR_COUNTER, 50, null);
        assertEquals("カウンター", legacyCounter.label());
        assertEquals(10.0, legacyCounter.triggerRatePercent(0), 1e-6);
    }

    @Test
    public void armorHighRarityExclusionAndReplaceGuardPreserveExistingCombo() {
        // R < 75 の武器（UMBRELLA: R=0）を素材にした防具魔改造はカウンター候補外（null）
        Item armor = new Item(Item.Kind.JACKET, 0, 0);
        Item lowWeapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        assertNull(ComboEffect.fromCustomization(armor, lowWeapon));

        // R >= 75 の武器（DUMBBELL: R=80）を素材にすればカウンター（竹）が生成される
        Item highWeapon = new Item(Item.Kind.DUMBBELL, 0, 0);
        ComboEffect highCombo = ComboEffect.fromCustomization(armor, highWeapon);
        assertNotNull(highCombo);
        assertEquals(ComboEffect.Kind.ARMOR_COUNTER, highCombo.kind);
        assertEquals(ComboEffect.EffectTier.TAKE, highCombo.tier);

        // 既存防具に鉄壁が付いている状態で R < 75 武器を素材にしても、replaceComboEffect=true で消されない（安全ガード）
        ComboEffect existingWall = new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 50);
        armor.comboEffect = existingWall;
        List<Item> inv = new ArrayList<Item>();
        inv.add(armor);
        inv.add(lowWeapon);

        CustomShop.Preview prev = CustomShop.preview(armor, lowWeapon, FloorEvent.NONE);
        assertNotNull(prev);
        assertEquals(existingWall, prev.existingComboEffect);
        assertNull(prev.candidateComboEffect);
        assertFalse(prev.canChooseComboKeepOrReplace);

        CustomShop.Result res = CustomShop.execute(inv, 0, 1, 0, true,
                null, armor, 5000, FloorEvent.NONE, new Random(1L));
        assertEquals(CustomShop.Status.OK, res.status);
        assertEquals("R<75候補外素材で既存の合成効果が消されないこと", existingWall, armor.comboEffect);

        // CustomShopSession でも candidateComboEffect == null 時は replaceCombo が false のまま遷移する
        Item mat2 = new Item(Item.Kind.UMBRELLA, 0, 0);
        inv.add(mat2);
        CustomShopSession session = new CustomShopSession();
        session.enterCustomize(inv);
        assertEquals(CustomShop.Status.OK, session.confirmBase(0, inv));
        assertEquals(CustomShop.Status.OK, session.confirmMaterial(1, inv, FloorEvent.NONE, new Random(2L)));
        assertNull(session.lockedCandidateCombo());
        assertFalse(session.replaceCombo());
        assertTrue(session.confirmComboStep(session.currentPreview(inv, FloorEvent.NONE)));
        assertFalse(session.replaceCombo());
    }

    @Test
    public void legacyNullTierWeaponFollowUpTriggersCombatAndOmitsSingleRateLabel() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        // 旧セーブ互換（tier == null）の連続攻撃でも effectiveTier() で解決されること（Issue #536）
        ComboEffect legacyMatsu = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 80, null);
        assertNull(legacyMatsu.tier);
        assertEquals(ComboEffect.EffectTier.MATSU, legacyMatsu.effectiveTier());
        assertEquals("連続攻撃（松）", legacyMatsu.label());
        assertEquals("連続攻撃（松）", legacyMatsu.labelWithRate(0));
        assertEquals("連続攻撃（松）", legacyMatsu.labelWithRate(10));
        assertFalse(legacyMatsu.labelWithRate(0).contains("%"));

        ComboEffect legacyUme = new ComboEffect(ComboEffect.Kind.WEAPON_FOLLOW_UP, 10, null);
        assertEquals(ComboEffect.EffectTier.UME, legacyUme.effectiveTier());
        assertEquals("連続攻撃（梅）", legacyUme.labelWithRate(0));

        // WeaponCombat.resolveAttackAction が effectiveTier() を使い連続攻撃を発動すること
        Item weapon = new Item(Item.Kind.BAT, 0, 0);
        weapon.effects.clear();
        weapon.comboEffect = legacyMatsu;
        boolean triggeredMultiHit = false;
        Random rng = new Random(42L);
        for (int trial = 0; trial < 200; trial++) {
            Enemy dummy = Enemy.spawnMob(Enemy.Kind.SHOPLIFTER, 1, 1, 1, new Random(1L));
            dummy.hp = 9999;
            WeaponCombat.ActionOutcome outcome = WeaponCombat.resolveAttackAction(10.0, weapon, dummy, 1.0, rng);
            if (outcome.hits.size() >= 2) {
                triggeredMultiHit = true;
                break;
            }
        }
        assertTrue("tier == null の WEAPON_FOLLOW_UP でも戦闘時に連続攻撃が発動すること", triggeredMultiHit);
    }

    @Test
    public void weaponComboSkipsZeroDamageHitAndTriggersVampirismOnPositiveHit() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.playerHp = 10;
        screen.playRng = new Random(1L) {
            @Override
            public double nextDouble() {
                return 0.0;
            }
        };

        Item weapon = new Item(Item.Kind.BAT, 0, 0);
        weapon.comboEffect = new ComboEffect(ComboEffect.Kind.WEAPON_VAMPIRISM, 80, ComboEffect.EffectTier.MATSU);
        screen.equippedWeapon = weapon;

        Enemy target = Enemy.spawnMob(Enemy.Kind.SHOPLIFTER, 1, 1, 1, new Random(1L));
        target.hp = 100;

        // 1打目0ダメージ・2打目20ダメージ（landedHits=1）でも2打目のダメージが渡りHP吸収が発動すること（Issue #537）
        WeaponCombat.ActionOutcome outcome = new WeaponCombat.ActionOutcome(
                Arrays.asList(
                        new WeaponCombat.HitOutcome(0, false, false, 0),
                        new WeaponCombat.HitOutcome(20, false, false, 0)
                ),
                20, 1, false, false, 0, 1);

        int expectedHeal = ComboEffect.calcVampirismHeal(20);
        assertTrue(expectedHeal > 0);
        int bonusDmg = screen.applyWeaponComboEffects(outcome, target, 1.0);
        assertEquals(0, bonusDmg);
        assertEquals("0ダメージ打をスキップして2打目の20ダメージでHP吸収すること",
                10 + expectedHeal, screen.playerHp);
        assertEquals(1, screen.weaponComboMessages.size());
        assertEquals(Localization.t("msg.combo_vampirism", expectedHeal), screen.weaponComboMessages.get(0));

        int beforeLog = screen.messageLog.size();
        screen.flushWeaponComboMessages();
        assertEquals(beforeLog + 1, screen.messageLog.size());
        assertEquals(Localization.t("msg.combo_vampirism", expectedHeal),
                screen.messageLog.get(screen.messageLog.size() - 1).text);
    }

    @Test
    public void weaponComboMultipleTriggersRetainAllMessagesAndReuseBuffer() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        MallScreen screen = new MallScreen(null);
        screen.titleScreen = false;
        screen.gameOver = false;
        screen.floorNumber = 1;
        screen.playerHp = 10;
        screen.playRng = new Random(1L) {
            @Override
            public double nextDouble() {
                return 0.0;
            }
        };

        Item weapon = new Item(Item.Kind.BAT, 0, 0);
        weapon.comboEffect = new ComboEffect(ComboEffect.Kind.WEAPON_VAMPIRISM, 80, ComboEffect.EffectTier.MATSU);
        screen.equippedWeapon = weapon;

        Enemy target = Enemy.spawnMob(Enemy.Kind.SHOPLIFTER, 1, 1, 1, new Random(1L));
        target.hp = 200;

        // 複数命中（20ダメージ・40ダメージ）で2回発動した際、両方のログメッセージが上書きされず保持・出力されること（Issue #537）
        WeaponCombat.ActionOutcome multiHit = new WeaponCombat.ActionOutcome(
                Arrays.asList(
                        new WeaponCombat.HitOutcome(20, false, false, 0),
                        new WeaponCombat.HitOutcome(0, false, false, 0),
                        new WeaponCombat.HitOutcome(40, false, false, 0)
                ),
                60, 2, false, false, 0, 1);

        int heal1 = ComboEffect.calcVampirismHeal(20);
        int heal2 = ComboEffect.calcVampirismHeal(40);
        assertTrue(heal1 > 0 && heal2 > heal1);

        screen.applyWeaponComboEffects(multiHit, target, 1.0);
        assertEquals(Math.min(screen.playerMaxHp(), 10 + heal1 + heal2), screen.playerHp);
        assertEquals("2回発動した全メッセージが上書きされず保持されること",
                2, screen.weaponComboMessages.size());
        assertEquals(Localization.t("msg.combo_vampirism", heal1), screen.weaponComboMessages.get(0));
        assertEquals(Localization.t("msg.combo_vampirism", heal2), screen.weaponComboMessages.get(1));

        int beforeLog = screen.messageLog.size();
        screen.flushWeaponComboMessages();
        assertEquals("flushWeaponComboMessages で2件ともメッセージログへ出力されること",
                beforeLog + 2, screen.messageLog.size());
        assertEquals(Localization.t("msg.combo_vampirism", heal1),
                screen.messageLog.get(beforeLog).text);
        assertEquals(Localization.t("msg.combo_vampirism", heal2),
                screen.messageLog.get(beforeLog + 1).text);

        // 次の攻撃で命中なしなら再利用バッファがクリアされること
        WeaponCombat.ActionOutcome noHit = new WeaponCombat.ActionOutcome(
                Arrays.asList(new WeaponCombat.HitOutcome(0, false, false, 0)),
                0, 0, false, false, 0, 0);
        screen.applyWeaponComboEffects(noHit, target, 1.0);
        assertTrue("次回の攻撃開始時に再利用バッファがクリアされること",
                screen.weaponComboMessages.isEmpty());
    }

    @Test
    public void armorComboPostDamageConsumesTurnLimitOnlyOnTriggerIssue890() {
        final double[] nextValues = {0.99, 0.0, 0.0, 0.0};
        final int[] callCount = {0};
        Random seqRng = new Random(0L) {
            @Override
            public double nextDouble() {
                int idx = Math.min(callCount[0], nextValues.length - 1);
                callCount[0]++;
                return nextValues[idx];
            }
        };

        // 1ターン制限対象（自動再生・興奮防御）: 1回目不発→2回目発動→3回目抑止→次ターン再発動
        ComboEffect.Kind[] turnLimitedKinds = {
                ComboEffect.Kind.ARMOR_AUTO_REGEN,
                ComboEffect.Kind.ARMOR_ADRENALINE
        };
        for (ComboEffect.Kind kind : turnLimitedKinds) {
            callCount[0] = 0;
            Item armor = new Item(Item.Kind.JACKET, 0, 0);
            armor.comboEffect = new ComboEffect(kind, 10, ComboEffect.EffectTier.UME);
            int[] lastTurn = {-1};

            assertFalse(kind + ": 同ターン1回目が抽選失敗なら不発",
                    MallScreen.tryTriggerArmorComboPostDamage(armor, 5, lastTurn, seqRng));
            assertEquals(kind + ": 抽選失敗時は最終発動ターンを更新しないこと", -1, lastTurn[0]);
            assertEquals(1, callCount[0]);

            assertTrue(kind + ": 同ターン2回目が抽選成功なら発動すること",
                    MallScreen.tryTriggerArmorComboPostDamage(armor, 5, lastTurn, seqRng));
            assertEquals(kind + ": 発動確定時に最終発動ターンを更新すること", 5, lastTurn[0]);
            assertEquals(2, callCount[0]);

            assertFalse(kind + ": 同ターン3回目は1ターン上限で抑止されること",
                    MallScreen.tryTriggerArmorComboPostDamage(armor, 5, lastTurn, seqRng));
            assertEquals(5, lastTurn[0]);
            assertEquals(kind + ": 抑止時は抽選自体をスキップすること", 2, callCount[0]);

            assertTrue(kind + ": 次ターンに進めば再び抽選・発動すること",
                    MallScreen.tryTriggerArmorComboPostDamage(armor, 6, lastTurn, seqRng));
            assertEquals(6, lastTurn[0]);
            assertEquals(3, callCount[0]);
        }

        // turn == 0 でも初期値 -1 により誤抑止されないこと
        callCount[0] = 0;
        Item turnZeroArmor = new Item(Item.Kind.JACKET, 0, 0);
        turnZeroArmor.comboEffect = new ComboEffect(
                ComboEffect.Kind.ARMOR_AUTO_REGEN, 10, ComboEffect.EffectTier.UME);
        int[] turnZeroRef = {-1};
        assertFalse(MallScreen.tryTriggerArmorComboPostDamage(turnZeroArmor, 0, turnZeroRef, seqRng));
        assertEquals(-1, turnZeroRef[0]);
        assertTrue(MallScreen.tryTriggerArmorComboPostDamage(turnZeroArmor, 0, turnZeroRef, seqRng));
        assertEquals(0, turnZeroRef[0]);

        // 非制限防具コンボ（カウンター・トゲ反射）: 同ターン内でも被弾ごとに抽選・発動し lastTurn を更新しない
        Random alwaysHitRng = new Random(0L) {
            @Override
            public double nextDouble() {
                return 0.0;
            }
        };
        ComboEffect.Kind[] unlimitedKinds = {
                ComboEffect.Kind.ARMOR_COUNTER,
                ComboEffect.Kind.ARMOR_THORNS
        };
        for (ComboEffect.Kind kind : unlimitedKinds) {
            Item armor = new Item(Item.Kind.JACKET, 0, 0);
            armor.comboEffect = new ComboEffect(kind, 10, ComboEffect.EffectTier.UME);
            int[] lastTurn = {-1};

            assertTrue(kind + ": 同ターン1回目発動",
                    MallScreen.tryTriggerArmorComboPostDamage(armor, 5, lastTurn, alwaysHitRng));
            assertTrue(kind + ": 同ターン2回目も制限されず発動",
                    MallScreen.tryTriggerArmorComboPostDamage(armor, 5, lastTurn, alwaysHitRng));
            assertEquals(kind + ": 非制限コンボは最終発動ターンを変更しないこと", -1, lastTurn[0]);
        }
    }

    @Test
    public void lightningBoltAppliesArmorComboPreAndPostDamageAndExcludesCounterIssue892() {
        Localization.setLanguage(Localization.Language.JAPANESE);

        // 基準（防具コンボなし）の生ダメージを取得
        int rawDamage;
        {
            MallScreen baseScreen = new MallScreen(null);
            baseScreen.titleScreen = false;
            baseScreen.gameOver = false;
            baseScreen.floorNumber = 86;
            baseScreen.playerX = 10;
            baseScreen.playerY = 10;
            baseScreen.playerHp = 200;
            baseScreen.turn = 10;
            final double[] seq = {0.5, 0.99};
            final int[] pos = {0};
            baseScreen.playRng = new Random(1L) {
                @Override
                public double nextDouble() {
                    int i = Math.min(pos[0], seq.length - 1);
                    pos[0]++;
                    return seq[i];
                }
            };
            baseScreen.equippedArmor = new Item(Item.Kind.JACKET, 0, 0);
            Enemy kirin = Enemy.spawnMob(Enemy.Kind.KIRIN, 10, 14, 86, new Random(1L));
            baseScreen.executeLightningBoltAttack(kirin);
            rawDamage = 200 - baseScreen.playerHp;
            assertTrue("基準ダメージが正であること", rawDamage > 0);
        }

        // 1. 軽減系（ARMOR_IRON_WALL）: ダメージ軽減＋軽減メッセージが雷撃メッセージの直後に出力されること
        {
            MallScreen screen = new MallScreen(null);
            screen.titleScreen = false;
            screen.gameOver = false;
            screen.floorNumber = 86;
            screen.playerX = 10;
            screen.playerY = 10;
            screen.playerHp = 200;
            screen.turn = 10;
            // calcDamage(0.5), rollTrigger(0.0 -> 発動), paralysis(0.99 -> 非麻痺)
            final double[] seq = {0.5, 0.0, 0.99};
            final int[] pos = {0};
            screen.playRng = new Random(1L) {
                @Override
                public double nextDouble() {
                    int i = Math.min(pos[0], seq.length - 1);
                    pos[0]++;
                    return seq[i];
                }
            };
            Item armor = new Item(Item.Kind.JACKET, 0, 0);
            armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 100, ComboEffect.EffectTier.MATSU);
            screen.equippedArmor = armor;

            Enemy kirin = Enemy.spawnMob(Enemy.Kind.KIRIN, 10, 14, 86, new Random(1L));
            int expectedReduced = ComboEffect.calcIronWallDamage(rawDamage, ComboEffect.EffectTier.MATSU);
            assertTrue("鉄壁テスト前提: 軽減後ダメージが軽減前より小さいこと", expectedReduced < rawDamage);

            int beforeLog = screen.messageLog.size();
            screen.executeLightningBoltAttack(kirin);

            assertEquals("鉄壁による軽減後ダメージが適用されること", 200 - expectedReduced, screen.playerHp);
            assertTrue("雷撃メッセージと鉄壁メッセージの2件が記録されること",
                    screen.messageLog.size() >= beforeLog + 2);
            assertEquals("被弾メッセージが先に出ること",
                    Localization.t("msg.lightning_bolt", kirin.label(), expectedReduced),
                    screen.messageLog.get(beforeLog).text);
            assertEquals("軽減メッセージが被弾メッセージの直後に出ること（Issue #213）",
                    Localization.t("msg.combo_iron_wall"),
                    screen.messageLog.get(beforeLog + 1).text);
        }

        // 2. 軽減系（ARMOR_EMERGENCY_DODGE）: 半減（最小1）・メッセージ順・麻痺抽選継続
        {
            MallScreen screen = new MallScreen(null);
            screen.titleScreen = false;
            screen.gameOver = false;
            screen.floorNumber = 86;
            screen.encyclopedia.titleStats().onRunStarted();
            screen.encyclopedia.titleStats().onFloorEntered(86, 100f);
            screen.playerX = 10;
            screen.playerY = 10;
            screen.playerHp = 200;
            screen.turn = 10;
            // calcDamage(0.5), rollTrigger(0.0 -> 緊急回避発動), paralysis(0.0 -> 麻痺抽選ヒット)
            final double[] seq = {0.5, 0.0, 0.0};
            final int[] pos = {0};
            screen.playRng = new Random(1L) {
                @Override
                public double nextDouble() {
                    int i = Math.min(pos[0], seq.length - 1);
                    pos[0]++;
                    return seq[i];
                }
            };
            Item armor = new Item(Item.Kind.JACKET, 0, 0);
            armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_EMERGENCY_DODGE, 100, ComboEffect.EffectTier.MATSU);
            screen.equippedArmor = armor;

            Enemy kirin = Enemy.spawnMob(Enemy.Kind.KIRIN, 10, 14, 86, new Random(1L));
            int expectedDodged = ComboEffect.calcEmergencyDodgeDamage(rawDamage);
            assertTrue("緊急回避テスト前提: 軽減後ダメージが軽減前より小さいこと", expectedDodged < rawDamage);

            int beforeLog = screen.messageLog.size();
            screen.executeLightningBoltAttack(kirin);

            assertEquals("緊急回避による半減ダメージが適用されること", 200 - expectedDodged, screen.playerHp);
            assertTrue("正ダメージなので被弾フラグが立つこと",
                    screen.encyclopedia.titleStats().tookDamageOnCurrentFloor());
            assertEquals(Localization.t("msg.lightning_bolt", kirin.label(), expectedDodged),
                    screen.messageLog.get(beforeLog).text);
            assertEquals(Localization.t("msg.combo_emergency_dodge"),
                    screen.messageLog.get(beforeLog + 1).text);
            assertTrue("現行仕様どおり麻痺抽選は継続すること",
                    screen.playerStatus.has(StatusEffect.Kind.PARALYSIS));
        }

        // 3. 被弾後発動系（ARMOR_AUTO_REGEN）: 発動して回復し、同ターン2回目は1ターン制限で抑止されること
        {
            MallScreen screen = new MallScreen(null);
            screen.titleScreen = false;
            screen.gameOver = false;
            screen.floorNumber = 86;
            screen.playerX = 10;
            screen.playerY = 10;
            screen.playerHp = 200;
            screen.turn = 10;
            final double[] seq = {0.5, 0.99, 0.0, 0.5, 0.99, 0.0};
            final int[] pos = {0};
            screen.playRng = new Random(1L) {
                @Override
                public double nextDouble() {
                    int i = Math.min(pos[0], seq.length - 1);
                    pos[0]++;
                    return seq[i];
                }
            };
            Item armor = new Item(Item.Kind.JACKET, 0, 0);
            armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_AUTO_REGEN, 100, ComboEffect.EffectTier.MATSU);
            screen.equippedArmor = armor;

            Enemy kirin = Enemy.spawnMob(Enemy.Kind.KIRIN, 10, 14, 86, new Random(1L));
            int expectedHeal = ComboEffect.autoRegenHp(ComboEffect.EffectTier.MATSU);
            int expectedHpAfterFirst = Math.min(screen.playerMaxHp(), (200 - rawDamage) + expectedHeal);

            screen.executeLightningBoltAttack(kirin);
            assertEquals("自動再生でHPが回復すること", expectedHpAfterFirst, screen.playerHp);
            assertEquals(Localization.t("msg.combo_auto_regen", expectedHeal),
                    screen.messageLog.get(screen.messageLog.size() - 1).text);

            int logAfterFirst = screen.messageLog.size();
            screen.executeLightningBoltAttack(kirin);
            assertEquals("同ターン2回目は1ターン制限により自動再生が発動しないこと",
                    expectedHpAfterFirst - rawDamage, screen.playerHp);
            assertEquals("同ターン2回目は雷撃メッセージのみ追加されること",
                    logAfterFirst + 1, screen.messageLog.size());
        }

        // 4. 被弾後発動系（ARMOR_THORNS）: 遠距離雷撃でもトゲ反射が麒麟へ返ること
        {
            MallScreen screen = new MallScreen(null);
            screen.titleScreen = false;
            screen.gameOver = false;
            screen.floorNumber = 86;
            screen.playerX = 10;
            screen.playerY = 10;
            screen.playerHp = 200;
            screen.turn = 10;
            final double[] seq = {0.5, 0.99, 0.0};
            final int[] pos = {0};
            screen.playRng = new Random(1L) {
                @Override
                public double nextDouble() {
                    int i = Math.min(pos[0], seq.length - 1);
                    pos[0]++;
                    return seq[i];
                }
            };
            Item armor = new Item(Item.Kind.JACKET, 0, 0);
            armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_THORNS, 100, ComboEffect.EffectTier.MATSU);
            screen.equippedArmor = armor;

            Enemy kirin = Enemy.spawnMob(Enemy.Kind.KIRIN, 10, 14, 86, new Random(1L));
            int kirinHpBefore = kirin.hp;
            int expectedReflect = ComboEffect.calcThornsDamage(rawDamage, ComboEffect.EffectTier.MATSU);

            screen.executeLightningBoltAttack(kirin);

            assertEquals("遠距離雷撃でもトゲ反射が麒麟へ返ること",
                    Math.max(0, kirinHpBefore - expectedReflect), kirin.hp);
            assertEquals(Localization.t("msg.combo_thorns", kirin.label(), expectedReflect),
                    screen.messageLog.get(screen.messageLog.size() - 1).text);
        }

        // 5. カウンター（ARMOR_COUNTER）は遠距離（adjacent=false）のため発動しないこと
        {
            MallScreen screen = new MallScreen(null);
            screen.titleScreen = false;
            screen.gameOver = false;
            screen.floorNumber = 86;
            screen.playerX = 10;
            screen.playerY = 10;
            screen.playerHp = 200;
            screen.turn = 10;
            final double[] seq = {0.5, 0.99, 0.0};
            final int[] pos = {0};
            screen.playRng = new Random(1L) {
                @Override
                public double nextDouble() {
                    int i = Math.min(pos[0], seq.length - 1);
                    pos[0]++;
                    return seq[i];
                }
            };
            Item armor = new Item(Item.Kind.JACKET, 0, 0);
            armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_COUNTER, 100, ComboEffect.EffectTier.MATSU);
            screen.equippedArmor = armor;

            Enemy kirin = Enemy.spawnMob(Enemy.Kind.KIRIN, 10, 14, 86, new Random(1L));
            int kirinHpBefore = kirin.hp;
            int beforeLog = screen.messageLog.size();

            screen.executeLightningBoltAttack(kirin);

            assertEquals("遠距離雷撃ではカウンターが発動せず麒麟HPが減らないこと", kirinHpBefore, kirin.hp);
            assertEquals("カウンターメッセージが記録されないこと", beforeLog + 1, screen.messageLog.size());
        }
    }
}
