package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * {@link MallHudRenderer.LowFreqHudCache} の2分割キャッシュ挙動（キャッシュヒット・DP境界・
 * 装備のインプレース変更・フロア/最近のアイテム変化・言語切替）を検証するテスト（Issue #596）。
 */
public class MallHudCacheTest {

    private static MallHudRenderer.HudState baseState() {
        MallHudRenderer.HudState s = new MallHudRenderer.HudState();
        s.floor = new Floor(FloorType.TENANT, 20, 20);
        s.floorNumber = 5;
        s.bossFloor = false;
        s.playerHp = 30;
        s.playerMaxHp = 50;
        s.dopamine = 80f;
        s.playerStatus = new StatusEffect.Holder();
        s.playerLevel = 4;
        s.baseAttack = 6;
        s.baseDefense = 2;
        s.debugAttackOverride = null;
        s.debugDefenseOverride = null;

        Item weapon = new Item(Item.Kind.FRYING_PAN, 0, 0);
        weapon.effects.clear();
        weapon.enhanceLevel = 1;
        s.equippedWeapon = weapon;

        Item armor = new Item(Item.Kind.APRON, 0, 0);
        armor.effects.clear();
        armor.enhanceLevel = 0;
        s.equippedArmor = armor;

        s.turn = 10;
        s.playerGold = 250;
        s.inventorySize = 3;
        s.recentActivityKinds = new ArrayList<Item.Kind>();
        s.recentActivityActions = new ArrayList<String>();
        s.recentActivityKinds.add(Item.Kind.ONIGIRI);
        s.recentActivityActions.add("picked");
        return s;
    }

    @Test
    public void unchangedOrHighFrequencyOnlyChangesHitCache() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();

            assertTrue("Initial update must rebuild cache", cache.update(s));
            assertEquals(1, cache.rebuildCount());
            GameRules.StatusBreakdown firstBd = cache.statusBreakdown;
            String firstFloorHeader = cache.floorHeaderLine;
            String firstWeaponLine = cache.weaponLine;

            // 同一状態での連続フレーム呼び出しはキャッシュヒット
            assertFalse("Identical frame must hit cache", cache.update(s));
            assertEquals(1, cache.rebuildCount());
            assertSame(firstBd, cache.statusBreakdown);
            assertSame(firstFloorHeader, cache.floorHeaderLine);
            assertSame(firstWeaponLine, cache.weaponLine);

            // 高頻度行（HP / 同一補正帯内のDP / ターン / 所持金 / 持ち物数 / 状態異常）のみ変化してもヒット
            s.playerHp = 22;
            s.playerMaxHp = 55;
            s.dopamine = 99.9f; // dopamineBoostPercent は 80f と同じ 0%
            s.turn = 11;
            s.playerGold = 400;
            s.inventorySize = 5;
            s.playerStatus.apply(StatusEffect.Kind.POISON, 3, false);

            assertFalse("High-frequency only changes must not invalidate low-freq cache", cache.update(s));
            assertEquals(1, cache.rebuildCount());
            assertSame(firstBd, cache.statusBreakdown);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void dopamineBoostBoundaryInvalidatesEvenWhenRoundedPercentMatches() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();
            s.dopamine = 100.0f;

            assertTrue(cache.update(s));
            assertEquals(100, Math.round(s.dopamine));
            assertEquals(0, cache.statusBreakdown.dopamineBoostPercent);
            GameRules.StatusBreakdown bdAt100 = cache.statusBreakdown;

            // 100.0% -> 100.4%: 丸め表示は同じ "100%" だが dopamineBoostPercent が 0% -> +10% へ変化
            s.dopamine = 100.4f;
            assertEquals(100, Math.round(s.dopamine));
            assertTrue("DP 100.0 -> 100.4 crosses boost boundary and must rebuild", cache.update(s));
            assertEquals(2, cache.rebuildCount());
            assertNotSame(bdAt100, cache.statusBreakdown);
            assertEquals(10, cache.statusBreakdown.dopamineBoostPercent);
            assertTrue("Attack breakdown should reflect DP boost",
                    cache.atkLines.size() >= 3 && cache.atkLines.get(2).startsWith("DP効果 +"));

            // 同じ +10% 帯内（100.4% -> 149.0%）はキャッシュヒット
            s.dopamine = 149.0f;
            assertFalse("DP within same boost tier must hit cache", cache.update(s));
            assertEquals(2, cache.rebuildCount());

            // 149.0% -> 150.0%（+10% -> +25%）で再構築
            s.dopamine = 150.0f;
            assertTrue("DP 149 -> 150 crosses boost boundary and must rebuild", cache.update(s));
            assertEquals(3, cache.rebuildCount());
            assertEquals(20, cache.statusBreakdown.dopamineBoostPercent);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void inPlaceEquipmentMutationsInvalidateCache() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();

            assertTrue(cache.update(s));
            assertEquals(1, cache.rebuildCount());
            assertTrue(cache.weaponEffectLines.isEmpty());

            // 1. 同一インスタンスの強化値変更
            s.equippedWeapon.enhanceLevel = 3;
            assertTrue("In-place enhanceLevel change must rebuild", cache.update(s));
            assertEquals(2, cache.rebuildCount());
            assertTrue(cache.weaponLine.contains("+3"));

            // 2. 同一インスタンスへの効果後付け（ATTACK_UP は攻撃内訳、CRIT は装備効果行へ反映）
            s.equippedWeapon.effects.add(ItemEffect.attackUp(50));
            assertTrue("In-place ATTACK_UP effect addition must rebuild", cache.update(s));
            assertEquals(3, cache.rebuildCount());
            assertTrue("Attack breakdown must include attackUpDelta",
                    cache.statusBreakdown.attackUpDelta > 0);

            s.equippedWeapon.effects.add(ItemEffect.crit(40));
            assertTrue("In-place CRIT effect addition must rebuild", cache.update(s));
            assertEquals(4, cache.rebuildCount());
            assertEquals(1, cache.weaponEffectLines.size());
            assertTrue(cache.weaponEffectLines.get(0).contains("クリティカル"));

            // 3. 同一インスタンスの comboEffect / comboBonusPercent 変更
            Item material = new Item(Item.Kind.ONIGIRI, 0, 0);
            s.equippedWeapon.comboEffect = ComboEffect.fromCustomization(s.equippedWeapon, material);
            assertTrue("In-place comboEffect assignment must rebuild", cache.update(s));
            assertEquals(5, cache.rebuildCount());
            assertEquals(2, cache.weaponEffectLines.size());

            s.equippedWeapon.comboBonusPercent = 10;
            assertTrue("In-place comboBonusPercent change must rebuild", cache.update(s));
            assertEquals(6, cache.rebuildCount());

            // 4. 変更なしで再呼び出しはヒット
            assertFalse(cache.update(s));
            assertEquals(6, cache.rebuildCount());
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void languageSwitchUpdatesAllCachedStringsImmediately() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();
            s.bossFloor = true;
            s.equippedWeapon.effects.add(ItemEffect.doubleAttack());

            assertTrue(cache.update(s));
            String jpFloor = cache.floorHeaderLine;
            String jpTheme = cache.floorThemeLine;
            String jpAtkTitle = cache.atkTitle;
            String jpWeapon = cache.weaponLine;
            String jpRecent = cache.recentLines[0];
            assertTrue(jpFloor.contains("テナント"));
            assertTrue(jpTheme.contains("BOSS") || jpTheme.contains("ボス"));

            Localization.setLanguage(Localization.Language.ENGLISH);
            assertTrue("Language switch must invalidate cache", cache.update(s));
            assertEquals(2, cache.rebuildCount());
            assertTrue("English floor header expected: " + cache.floorHeaderLine,
                    cache.floorHeaderLine.contains("TENANT FLOOR"));
            assertFalse(jpAtkTitle.equals(cache.atkTitle));
            assertFalse(jpWeapon.equals(cache.weaponLine));
            assertFalse(jpRecent.equals(cache.recentLines[0]));
            assertEquals(Localization.t("hud.recent"), cache.recentHeader);
            assertEquals(Localization.t("inv.empty"), cache.invEmptyLabel);
            assertEquals(Localization.t("hud.start_menu"), cache.startMenuHint);

            // 英語のまま再呼び出しはキャッシュヒット
            assertFalse(cache.update(s));
            assertEquals(2, cache.rebuildCount());
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void recentActivityTopFourTrackedAndFifthIgnored() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();
            s.recentActivityKinds.clear();
            s.recentActivityActions.clear();

            List<Item.Kind> kinds = s.recentActivityKinds;
            List<String> actions = s.recentActivityActions;
            kinds.add(Item.Kind.ONIGIRI); actions.add("picked");
            kinds.add(Item.Kind.FRYING_PAN); actions.add("equipped");
            kinds.add(Item.Kind.APRON); actions.add("equipped");
            kinds.add(Item.Kind.ONIGIRI); actions.add("used");

            assertTrue(cache.update(s));
            assertEquals(4, cache.recentCount);
            assertEquals(1, cache.rebuildCount());

            // 5件目の追加は表示対象外（先頭4件不変）なのでキャッシュヒット
            kinds.add(Item.Kind.KITCHEN_KNIFE);
            actions.add("picked");
            assertFalse("5th recent entry beyond top 4 must not invalidate cache", cache.update(s));
            assertEquals(1, cache.rebuildCount());

            // 先頭要素の action 変化は再構築
            actions.set(0, "used");
            assertTrue("Action change in top 4 must invalidate cache", cache.update(s));
            assertEquals(2, cache.rebuildCount());
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
