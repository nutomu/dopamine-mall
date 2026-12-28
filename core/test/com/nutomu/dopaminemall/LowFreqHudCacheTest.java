package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * {@link MallHudRenderer.LowFreqHudCache} のキャッシュヒット・無効化条件を検証するテスト（Issue #596）。
 */
public class LowFreqHudCacheTest {

    private static MallHudRenderer.HudState baseState() {
        MallHudRenderer.HudState s = new MallHudRenderer.HudState();
        s.floor = new Floor(FloorType.TENANT, 20, 20);
        s.floorNumber = 1;
        s.bossFloor = false;
        s.playerHp = 50;
        s.playerMaxHp = 60;
        s.dopamine = 100.0f;
        s.playerLevel = 5;
        s.baseAttack = 10;
        s.baseDefense = 4;
        s.equippedWeapon = new Item(Item.Kind.FRYING_PAN, 0, 0);
        s.equippedWeapon.effects.clear();
        s.equippedArmor = new Item(Item.Kind.APRON, 0, 0);
        s.equippedArmor.effects.clear();
        s.turn = 10;
        s.playerGold = 500;
        s.inventorySize = 3;
        s.recentActivityKinds = new ArrayList<Item.Kind>(Arrays.asList(Item.Kind.FRYING_PAN));
        s.recentActivityActions = new ArrayList<String>(Arrays.asList("picked"));
        return s;
    }

    @Test
    public void hitSkipsRebuildEvenWhenHighFrequencyFieldsChange() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();

            assertTrue(cache.update(s));
            assertEquals(1, cache.rebuildCount());
            assertEquals("5", cache.lvText);
            GameRules.StatusBreakdown firstBd = cache.breakdown;
            String firstFloor = cache.floorLine;
            String firstLv = cache.lvText;

            // 高頻度フィールド（HP・ターン・所持金・持ち物数）と補正段階が変わらないDP変更では再構築しない
            s.playerHp = 42;
            s.turn = 11;
            s.playerGold = 650;
            s.inventorySize = 4;
            s.dopamine = 99.6f;

            assertFalse(cache.update(s));
            assertEquals(1, cache.rebuildCount());
            assertSame(firstBd, cache.breakdown);
            assertSame(firstFloor, cache.floorLine);
            assertSame(firstLv, cache.lvText);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void rebuildsAtDopamineBoostBoundaryEvenWhenRoundedPercentUnchanged() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();
            s.dopamine = 100.0f;

            assertTrue(cache.update(s));
            assertEquals(0, cache.breakdown.dopamineBoostPercent);
            String beforeAtk = cache.atkTotalText;

            // 100.0% -> 100.4% は丸めると同じ 100% だが dopamineBoostPercent が 0 -> 10 に変化する
            assertEquals(100, (int) Math.round(100.4f));
            s.dopamine = 100.4f;
            assertTrue(cache.update(s));
            assertEquals(2, cache.rebuildCount());
            assertEquals(10, cache.breakdown.dopamineBoostPercent);
            assertNotEquals(beforeAtk, cache.atkTotalText);
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void rebuildsOnInPlaceEquipmentEffectAndComboMutations() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();

            assertTrue(cache.update(s));
            assertEquals(0, cache.weaponEffectLines.size());

            // 同一インスタンスへの効果後付け
            s.equippedWeapon.effects.add(ItemEffect.crit(50));
            assertTrue(cache.update(s));
            assertEquals(2, cache.rebuildCount());
            assertEquals(1, cache.weaponEffectLines.size());

            // 効果変更なしならヒット
            assertFalse(cache.update(s));
            assertEquals(2, cache.rebuildCount());

            // comboEffect / comboBonusPercent の後付け変更を検知
            Item material = new Item(Item.Kind.ONIGIRI, 0, 0);
            ComboEffect combo = ComboEffect.fromCustomization(s.equippedWeapon, material);
            if (combo != null) {
                s.equippedWeapon.comboEffect = combo;
                s.equippedWeapon.comboBonusPercent = 15;
                assertTrue(cache.update(s));
                assertEquals(3, cache.rebuildCount());
            }

            // 強化値変更を検知
            s.equippedWeapon.enhanceLevel = 2;
            assertTrue(cache.update(s));
            assertTrue(cache.weaponHeader.contains("+2"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void rebuildsOnLanguageSwitchAndRecentActivityChanges() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();

            assertTrue(cache.update(s));
            String jpTitle = cache.atkTitle;
            String jpRecent = cache.recentLines[0];

            // 言語切替
            Localization.setLanguage(Localization.Language.ENGLISH);
            assertTrue(cache.update(s));
            assertNotEquals(jpTitle, cache.atkTitle);
            assertNotEquals(jpRecent, cache.recentLines[0]);

            // 最近のアイテム変更
            s.recentActivityKinds.add(0, Item.Kind.APRON);
            s.recentActivityActions.add(0, "equipped");
            assertTrue(cache.update(s));
            assertEquals(2, cache.recentShown);
            assertTrue(cache.recentLines[0].contains(Item.Kind.APRON.label()));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void headingWidthsReuseAndInvalidateIndependentlyOfLowFreqRebuild() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallHudRenderer.LowFreqHudCache cache = new MallHudRenderer.LowFreqHudCache();
            MallHudRenderer.HudState s = baseState();
            assertTrue(cache.update(s));
            assertEquals(1, cache.rebuildCount());

            Object fontA = new Object();
            Object fontB = new Object();
            final int[] calls = {0};
            final float[] scale = {8f};
            MallHudRenderer.TextWidthMeasurer measurer = str -> {
                calls[0]++;
                return str.length() * scale[0];
            };

            float lv1 = cache.lvLabelWidth("Lv", fontA, measurer);
            float atk1 = cache.atkTitleWidth(fontA, measurer);
            float def1 = cache.defTitleWidth(fontA, measurer);
            assertEquals(3, calls[0]);
            assertEquals(2 * 8f, lv1, 0.001f);

            // 静止フレーム: 再計測0回・LowFreqHudCache再構築なし
            assertEquals(lv1, cache.lvLabelWidth("Lv", fontA, measurer), 0.001f);
            assertEquals(atk1, cache.atkTitleWidth(fontA, measurer), 0.001f);
            assertEquals(def1, cache.defTitleWidth(fontA, measurer), 0.001f);
            assertEquals(3, calls[0]);
            assertEquals(1, cache.rebuildCount());

            // フォント参照変化: LowFreqHudCache全体を再構築せずに幅だけ再計測
            scale[0] = 11f;
            float lv2 = cache.lvLabelWidth("Lv", fontB, measurer);
            float atk2 = cache.atkTitleWidth(fontB, measurer);
            float def2 = cache.defTitleWidth(fontB, measurer);
            assertEquals(6, calls[0]);
            assertEquals(1, cache.rebuildCount());
            assertEquals(2 * 11f, lv2, 0.001f);
            assertNotEquals(atk1, atk2);
            assertNotEquals(def1, def2);

            // 言語切替でタイトル文字列変化 → 幅も再計測
            Localization.setLanguage(Localization.Language.ENGLISH);
            assertTrue(cache.update(s));
            cache.atkTitleWidth(fontB, measurer);
            cache.defTitleWidth(fontB, measurer);
            assertEquals(8, calls[0]);
            // Lv は同一文字列・同一フォントなので再計測しない
            assertEquals(lv2, cache.lvLabelWidth("Lv", fontB, measurer), 0.001f);
            assertEquals(8, calls[0]);
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
