package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #265 称号基盤（安定ID永続化・統計カウンタ・段階制200個定義・未解放個数表示・下層30称号）の回帰テスト。
 */
public class TitleFoundationTest {

    private static final class FixedRandom extends Random {
        private final double value;

        FixedRandom(double value) {
            this.value = value;
        }

        @Override
        public double nextDouble() {
            return value;
        }
    }

    @Test
    public void plannedCatalogHas200UniqueIdsAcrossFiveTiers() {
        List<Encyclopedia.TitleSpec> catalog = Encyclopedia.plannedTitleCatalog();
        assertEquals(200, catalog.size());

        int lower = 0;
        int middle = 0;
        int upper = 0;
        int infinite = 0;
        int general = 0;
        Set<String> seenIds = new HashSet<String>();
        for (Encyclopedia.TitleSpec spec : catalog) {
            assertTrue("Duplicate spec id: " + spec.id, seenIds.add(spec.id));
            switch (spec.tier) {
                case LOWER:
                    lower++;
                    assertTrue("Lower tier titles should be enabled", spec.enabled);
                    break;
                case MIDDLE:
                    middle++;
                    assertTrue("Middle tier titles should be enabled", spec.enabled);
                    break;
                case UPPER:
                    upper++;
                    assertTrue("Upper tier titles should be enabled", spec.enabled);
                    break;
                case INFINITE:
                    infinite++;
                    assertTrue("Infinite tier titles should be enabled", spec.enabled);
                    break;
                case GENERAL:
                    general++;
                    assertTrue("General tier titles should be enabled", spec.enabled);
                    break;
                default:
                    break;
            }
        }
        assertEquals(30, lower);
        assertEquals(20, middle);
        assertEquals(10, upper);
        assertEquals(100, infinite);
        assertEquals(40, general);

        // Title enum の全安定IDも一意かつ非空であること
        Set<String> enumIds = new HashSet<String>();
        for (Encyclopedia.Title t : Encyclopedia.Title.values()) {
            assertTrue("Title id must be non-empty", t.id != null && !t.id.isEmpty());
            assertTrue("Duplicate Title id: " + t.id, enumIds.add(t.id));
        }
    }

    @Test
    public void legacySixTitlesAndStatsMigrateCleanlyAndStableIdsSurviveThresholdChanges() {
        // 1. 旧形式セーブ（図鑑＋enum名タイトルのみ、statsRaw/unlocksRawなし）から既存6個が引き継がれる
        Encyclopedia legacySource = new Encyclopedia();
        Enemy.Kind[] all = Enemy.Kind.values();
        int needed50 = (int) Math.ceil(all.length * 0.50);
        Random alwaysHit = new FixedRandom(0.0);
        for (int i = 0; i < needed50; i++) {
            legacySource.recordDefeat(all[i], alwaysHit);
        }
        String entriesRaw = legacySource.serializeEntries();

        Encyclopedia migrated = new Encyclopedia();
        migrated.deserialize(entriesRaw, "MALL_MASTER");
        assertTrue(migrated.isTitleUnlocked(Encyclopedia.Title.MALL_EXPLORER));
        assertTrue(migrated.isTitleUnlocked(Encyclopedia.Title.MALL_GUIDE));
        assertTrue(migrated.isTitleUnlocked(Encyclopedia.Title.MALL_REGULAR));
        assertTrue(migrated.isTitleUnlocked(Encyclopedia.Title.MALL_FIGHTER));
        assertTrue(migrated.isTitleUnlocked(Encyclopedia.Title.MALL_CONNOISSEUR));
        assertTrue(migrated.isTitleUnlocked(Encyclopedia.Title.MALL_MASTER));
        assertEquals(Encyclopedia.Title.MALL_MASTER, migrated.selectedTitle());

        // 2. 安定IDベースの永続化：後から条件数値が変わった場合（現在条件を満たさない状態）でも既解放IDが維持される
        Encyclopedia persisted = new Encyclopedia();
        persisted.deserialize("", "lower_boss_part_timer", "", "lower_boss_part_timer;legacy_explorer;middle_boss_mad_part_timer;inf_dist_90");
        assertTrue(persisted.isTitleUnlocked(Encyclopedia.Title.LOWER_BOSS_PART_TIMER));
        assertTrue(persisted.isTitleUnlocked(Encyclopedia.Title.MALL_EXPLORER));
        assertTrue(persisted.isTitleUnlocked(Encyclopedia.Title.MIDDLE_BOSS_MAD_PART_TIMER));
        assertEquals(Encyclopedia.Title.LOWER_BOSS_PART_TIMER, persisted.selectedTitle());
        // 将来の未有効化IDも壊さず保持される
        assertTrue(persisted.serializeUnlockedTitleIds().contains("inf_dist_90"));

        // 3. 統計カウンタのラウンドトリップと壊れた入力耐性
        Encyclopedia withStats = new Encyclopedia();
        TitleStats st = withStats.titleStats();
        st.onRunStarted();
        st.onFloorEntered(10, 100f);
        st.recordEnemyDefeated(10, true, 160f, false);
        st.recordGoldGained(10, 35000);
        for (int i = 0; i < 5; i++) {
            st.recordCustomShopUse();
            st.recordResellerUse();
        }
        assertTrue(withStats.selectTitle(Encyclopedia.Title.LOWER_BOSS_PART_TIMER));

        Encyclopedia restored = new Encyclopedia();
        restored.deserialize(
                withStats.serializeEntries(),
                withStats.serializeSelectedTitleId(),
                withStats.serializeTitleStats(),
                withStats.serializeUnlockedTitleIds());
        assertEquals(10, restored.titleStats().maxFloorReached());
        assertTrue(restored.titleStats().hasDefeatedBossFloor(10));
        assertEquals(35000L, restored.titleStats().lowerGold());
        assertEquals(5, restored.titleStats().customShopUses());
        assertEquals(5, restored.titleStats().resellerUses());
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_BOSS_PART_TIMER));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_FLOOR_10F));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_GOLD_30K));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_CUSTOM_5));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_RESELLER_5));
        assertEquals(Encyclopedia.Title.LOWER_BOSS_PART_TIMER, restored.selectedTitle());

        // 壊れた統計文字列でも落ちない
        Encyclopedia broken = new Encyclopedia();
        broken.deserialize("", "unknown_id", "mf=-5;lg=abc;boss=9,bad,-1;unknown=99", ";;;bad id;lower_floor_10f");
        assertEquals(0, broken.titleStats().maxFloorReached());
        assertTrue(broken.titleStats().hasDefeatedBossFloor(9));
        assertTrue(broken.isTitleUnlocked(Encyclopedia.Title.LOWER_FLOOR_10F));
        assertEquals(Encyclopedia.Title.NONE, broken.selectedTitle());
    }

    @Test
    public void lockedTitlesHideNamesAndConditionsAndExposeOnlyCount() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Encyclopedia enc = new Encyclopedia();
            int total = enc.totalUnlockableTitles();
            assertEquals(206, total);
            assertEquals(0, enc.unlockedTitleCount());
            assertEquals(206, enc.lockedTitleCount());

            // 初期状態では NONE のみ表示され、未解放の称号名・条件は一切含まれない
            List<String> rows = MallOverlayRenderer.buildTitleTabVisibleRows(enc);
            assertEquals(1, rows.size());
            assertTrue(rows.get(0).contains(Encyclopedia.Title.NONE.label()));
            for (Encyclopedia.Title t : Encyclopedia.Title.values()) {
                if (t == Encyclopedia.Title.NONE) {
                    continue;
                }
                assertFalse("Locked title name must not appear: " + t.label(),
                        rows.get(0).contains(t.label()));
                assertFalse("Locked title condition must not appear: " + t.conditionLabel(),
                        rows.get(0).contains(t.conditionLabel()));
            }
            String summaryBefore = enc.formatTitleSummary();
            assertTrue(summaryBefore.contains("0 / 206"));
            assertTrue(summaryBefore.contains("206"));

            // 1件解放すると一覧が2件になり、未解放個数が205へ減る
            enc.titleStats().onFloorEntered(10, 100f);
            assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_FLOOR_10F));
            assertEquals(1, enc.unlockedTitleCount());
            assertEquals(205, enc.lockedTitleCount());
            List<String> rowsAfter = MallOverlayRenderer.buildTitleTabVisibleRows(enc);
            assertEquals(2, rowsAfter.size());
            assertTrue(rowsAfter.get(1).contains(Encyclopedia.Title.LOWER_FLOOR_10F.label()));
            String summaryAfter = enc.formatTitleSummary();
            assertTrue(summaryAfter.contains("1 / 206"));
            assertTrue(summaryAfter.contains("205"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void allThirtyLowerFloorTitlesUnlockOnExactConditions() {
        Encyclopedia enc = new Encyclopedia();
        TitleStats st = enc.titleStats();

        // 1-5. 下層ボス撃破（10/20/30/40/50F。称号IDは安定IDとして旧表記のまま）
        int[] bossFloors = {10, 20, 30, 40, 50};
        Encyclopedia.Title[] bossTitles = {
                Encyclopedia.Title.LOWER_BOSS_PART_TIMER,
                Encyclopedia.Title.LOWER_BOSS_SHIFT_LEADER,
                Encyclopedia.Title.LOWER_BOSS_ELITE_EMPLOYEE,
                Encyclopedia.Title.LOWER_BOSS_ASSISTANT_MANAGER,
                Encyclopedia.Title.LOWER_BOSS_MANAGER
        };
        for (int i = 0; i < bossFloors.length; i++) {
            assertFalse(enc.isTitleUnlocked(bossTitles[i]));
            st.recordEnemyDefeated(bossFloors[i], true, 100f, false);
            assertTrue(enc.isTitleUnlocked(bossTitles[i]));
        }

        // 6-10. 到達階（10/20/30/40/50F）
        int[] floors = {10, 20, 30, 40, 50};
        Encyclopedia.Title[] floorTitles = {
                Encyclopedia.Title.LOWER_FLOOR_10F,
                Encyclopedia.Title.LOWER_FLOOR_20F,
                Encyclopedia.Title.LOWER_FLOOR_30F,
                Encyclopedia.Title.LOWER_FLOOR_40F,
                Encyclopedia.Title.LOWER_FLOOR_50F
        };
        for (int i = 0; i < floors.length; i++) {
            assertFalse(enc.isTitleUnlocked(floorTitles[i]));
            st.onFloorEntered(floors[i], 100f);
            assertTrue(enc.isTitleUnlocked(floorTitles[i]));
        }

        // 11-19. 下層敵の目撃・撃破・詳細登録
        Enemy.Kind[] all = Enemy.Kind.values();
        int lowerCount = enc.lowerTotalKinds();
        assertTrue("Lower enemy pool should have at least 20 kinds", lowerCount >= 20);
        Random alwaysMiss = new FixedRandom(0.99);
        Random alwaysHit = new FixedRandom(0.0);
        int seen = 0;
        for (Enemy.Kind k : all) {
            if (!Encyclopedia.isLowerFloorEnemy(k)) {
                continue;
            }
            enc.recordSeen(k);
            seen++;
            if (seen == 10) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_SEEN_10));
            }
            if (seen == 20) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_SEEN_20));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_SEEN_ALL));

        int defeated = 0;
        for (Enemy.Kind k : all) {
            if (!Encyclopedia.isLowerFloorEnemy(k)) {
                continue;
            }
            enc.recordDefeat(k, alwaysMiss);
            defeated++;
            if (defeated == 10) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_DEFEATED_10));
            }
            if (defeated == 20) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_DEFEATED_20));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_DEFEATED_ALL));

        int mastered = 0;
        for (Enemy.Kind k : all) {
            if (!Encyclopedia.isLowerFloorEnemy(k)) {
                continue;
            }
            enc.recordDefeat(k, alwaysHit);
            mastered++;
            if (mastered == 5) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_MASTERED_5));
            }
            if (mastered == 15) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_MASTERED_15));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_MASTERED_ALL));

        // 20-21. 下層累計撃破 100 / 300
        while (st.lowerKills() < 100) {
            st.recordEnemyDefeated(5, false, 100f, false);
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_KILLS_100));
        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_KILLS_300));
        while (st.lowerKills() < 300) {
            st.recordEnemyDefeated(5, false, 100f, false);
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_KILLS_300));

        // 22-23. 下層累計獲得金 30,000 / 100,000
        st.recordGoldGained(10, 30000);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_GOLD_30K));
        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_GOLD_100K));
        st.recordGoldGained(10, 70000);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_GOLD_100K));

        // 24-27. 魔改造5 / 転売5 / タイムセール10 / 自販機・注文機30
        for (int i = 0; i < 5; i++) {
            st.recordCustomShopUse();
            st.recordResellerUse();
        }
        for (int i = 0; i < 10; i++) {
            st.recordTimeSalePurchase();
        }
        for (int i = 0; i < 30; i++) {
            st.recordVendingOrTicketUse();
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_CUSTOM_5));
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_RESELLER_5));
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_TIMESALE_10));
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_VENDING_30));

        // 28. 下層でDP200%到達
        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_DP200));
        st.onFloorEntered(12, 100f);
        st.onDopamineChanged(12, 200f);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_DP200));

        // 29-30. 下層でDP0%から回復してフロア突破 & ノーダメージ突破の境界検証
        Encyclopedia enc2 = new Encyclopedia();
        TitleStats st2 = enc2.titleStats();
        st2.onRunStarted();
        st2.onFloorEntered(3, 100f);
        st2.onPlayerDamaged();
        st2.onDopamineChanged(3, 0f);
        // DP0%のまま突破してもNG、被ダメしたのでノーダメもNG
        st2.onFloorCleared(3, 0f);
        assertFalse(enc2.isTitleUnlocked(Encyclopedia.Title.LOWER_DP0_RECOVER));
        assertFalse(enc2.isTitleUnlocked(Encyclopedia.Title.LOWER_NO_DAMAGE));

        // 次フロアではフラグがリセットされ、DP0%→回復→ノーダメ突破で両方解放
        st2.onFloorEntered(4, 50f);
        st2.onDopamineChanged(4, 0f);
        st2.onDopamineChanged(4, 25f);
        st2.onFloorCleared(4, 25f);
        assertTrue(enc2.isTitleUnlocked(Encyclopedia.Title.LOWER_DP0_RECOVER));
        assertTrue(enc2.isTitleUnlocked(Encyclopedia.Title.LOWER_NO_DAMAGE));
    }

    @Test
    public void allSeventyMiddleUpperAndGeneralTitlesUnlockOnExactConditions() {
        Encyclopedia enc = new Encyclopedia();
        TitleStats st = enc.titleStats();
        Random alwaysMiss = new FixedRandom(0.99);
        Random alwaysHit = new FixedRandom(0.0);

        // --- 中層20 ---
        int[] midBossFloors = {60, 65, 70, 75, 80}; // 称号IDは安定IDとして旧表記のまま
        Encyclopedia.Title[] midBossTitles = {
                Encyclopedia.Title.MIDDLE_BOSS_MAD_PART_TIMER,
                Encyclopedia.Title.MIDDLE_BOSS_MAD_SHIFT_LEADER,
                Encyclopedia.Title.MIDDLE_BOSS_MAD_ELITE_EMPLOYEE,
                Encyclopedia.Title.MIDDLE_BOSS_MAD_ASSISTANT_MANAGER,
                Encyclopedia.Title.MIDDLE_BOSS_MAD_MANAGER
        };
        for (int i = 0; i < midBossFloors.length; i++) {
            assertFalse(enc.isTitleUnlocked(midBossTitles[i]));
            st.recordEnemyDefeated(midBossFloors[i], true, 100f, false);
            assertTrue(enc.isTitleUnlocked(midBossTitles[i]));
        }

        int[] midFloors = {60, 70, 80};
        Encyclopedia.Title[] midFloorTitles = {
                Encyclopedia.Title.MIDDLE_FLOOR_60F,
                Encyclopedia.Title.MIDDLE_FLOOR_70F,
                Encyclopedia.Title.MIDDLE_FLOOR_80F
        };
        for (int i = 0; i < midFloors.length; i++) {
            assertFalse(enc.isTitleUnlocked(midFloorTitles[i]));
            st.onFloorEntered(midFloors[i], 100f);
            assertTrue(enc.isTitleUnlocked(midFloorTitles[i]));
        }

        assertTrue("Middle enemy pool should have at least 5 kinds", enc.middleTotalKinds() >= 5);
        int midSeen = 0;
        for (Enemy.Kind k : Enemy.Kind.values()) {
            if (!Encyclopedia.isMiddleFloorEnemy(k)) {
                continue;
            }
            enc.recordSeen(k);
            midSeen++;
            if (midSeen == 5) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_SEEN_5));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_SEEN_ALL));

        int midDef = 0;
        for (Enemy.Kind k : Enemy.Kind.values()) {
            if (!Encyclopedia.isMiddleFloorEnemy(k)) {
                continue;
            }
            enc.recordDefeat(k, alwaysMiss);
            midDef++;
            if (midDef == 5) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_DEFEATED_5));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_DEFEATED_ALL));

        int midMast = 0;
        for (Enemy.Kind k : Enemy.Kind.values()) {
            if (!Encyclopedia.isMiddleFloorEnemy(k)) {
                continue;
            }
            enc.recordDefeat(k, alwaysHit);
            midMast++;
            if (midMast == 5) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_MASTERED_5));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_MASTERED_ALL));

        while (st.middleKills() < 100) {
            st.recordEnemyDefeated(55, false, 100f, false);
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_KILLS_100));
        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_KILLS_300));
        while (st.middleKills() < 300) {
            st.recordEnemyDefeated(55, false, 100f, false);
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_KILLS_300));

        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_GOLD_100K));
        st.recordGoldGained(60, 100000);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_GOLD_100K));

        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_DP200));
        st.onFloorEntered(61, 100f);
        st.onDopamineChanged(61, 200f);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_DP200));

        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_DP150_BOSS));
        st.recordEnemyDefeated(60, true, 150f, false);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_DP150_BOSS));

        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_NO_DAMAGE));
        st.onFloorEntered(62, 100f);
        st.onFloorCleared(62, 100f);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MIDDLE_NO_DAMAGE));

        // --- 上層10（上層敵の全種達成が可能であること） ---
        assertTrue("Upper enemy pool should have at least 5 kinds", enc.upperTotalKinds() >= 5);

        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_BOSS_ANGEL));
        st.recordEnemyDefeated(85, true, 100f, false);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_BOSS_ANGEL));

        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_BOSS_ARCHANGEL));
        st.recordEnemyDefeated(90, true, 100f, false);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_BOSS_ARCHANGEL));

        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_FLOOR_85F));
        st.onFloorEntered(85, 100f);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_FLOOR_85F));

        int upSeen = 0;
        for (Enemy.Kind k : Enemy.Kind.values()) {
            if (!Encyclopedia.isUpperFloorEnemy(k)) {
                continue;
            }
            enc.recordSeen(k);
            upSeen++;
            if (upSeen == 5) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_SEEN_5));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_SEEN_ALL));

        int upDef = 0;
        for (Enemy.Kind k : Enemy.Kind.values()) {
            if (!Encyclopedia.isUpperFloorEnemy(k)) {
                continue;
            }
            enc.recordDefeat(k, alwaysMiss);
            upDef++;
            if (upDef == 5) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_DEFEATED_5));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_DEFEATED_ALL));

        int upMast = 0;
        for (Enemy.Kind k : Enemy.Kind.values()) {
            if (!Encyclopedia.isUpperFloorEnemy(k)) {
                continue;
            }
            enc.recordDefeat(k, alwaysHit);
            upMast++;
            if (upMast == 5) {
                assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_MASTERED_5));
            }
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_MASTERED_ALL));

        while (st.upperKills() < 100) {
            st.recordEnemyDefeated(82, false, 100f, false);
        }
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.UPPER_KILLS_100));

        // --- 階層無関係40 ---
        Encyclopedia genEnc = new Encyclopedia();
        TitleStats gst = genEnc.titleStats();

        int[] runTargets = {1, 5, 10, 30, 50, 100};
        Encyclopedia.Title[] runTitles = {
                Encyclopedia.Title.GEN_RUNS_1,
                Encyclopedia.Title.GEN_RUNS_5,
                Encyclopedia.Title.GEN_RUNS_10,
                Encyclopedia.Title.GEN_RUNS_30,
                Encyclopedia.Title.GEN_RUNS_50,
                Encyclopedia.Title.GEN_RUNS_100
        };
        for (int i = 0; i < runTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(runTitles[i]));
            while (gst.totalRuns() < runTargets[i]) {
                gst.onRunStarted();
            }
            assertTrue(genEnc.isTitleUnlocked(runTitles[i]));
        }

        int[] killTargets = {100, 500, 1000, 3000, 10000};
        Encyclopedia.Title[] killTitles = {
                Encyclopedia.Title.GEN_KILLS_100,
                Encyclopedia.Title.GEN_KILLS_500,
                Encyclopedia.Title.GEN_KILLS_1000,
                Encyclopedia.Title.GEN_KILLS_3000,
                Encyclopedia.Title.GEN_KILLS_10000
        };
        for (int i = 0; i < killTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(killTitles[i]));
            while (gst.totalKills() < killTargets[i]) {
                gst.recordEnemyDefeated(1, false, 100f, false);
            }
            assertTrue(genEnc.isTitleUnlocked(killTitles[i]));
        }

        long[] goldTargets = {50000L, 200000L, 1000000L, 5000000L, 20000000L};
        Encyclopedia.Title[] goldTitles = {
                Encyclopedia.Title.GEN_GOLD_50000,
                Encyclopedia.Title.GEN_GOLD_200000,
                Encyclopedia.Title.GEN_GOLD_1000000,
                Encyclopedia.Title.GEN_GOLD_5000000,
                Encyclopedia.Title.GEN_GOLD_20000000
        };
        for (int i = 0; i < goldTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(goldTitles[i]));
            long diff = goldTargets[i] - gst.totalGold();
            gst.recordGoldGained(1, (int) diff);
            assertTrue(genEnc.isTitleUnlocked(goldTitles[i]));
        }

        int[] customTargets = {10, 30, 100};
        Encyclopedia.Title[] customTitles = {
                Encyclopedia.Title.GEN_CUSTOM_10,
                Encyclopedia.Title.GEN_CUSTOM_30,
                Encyclopedia.Title.GEN_CUSTOM_100
        };
        for (int i = 0; i < customTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(customTitles[i]));
            while (gst.customShopUses() < customTargets[i]) {
                gst.recordCustomShopUse();
            }
            assertTrue(genEnc.isTitleUnlocked(customTitles[i]));
        }

        int[] resellerTargets = {10, 30, 100};
        Encyclopedia.Title[] resellerTitles = {
                Encyclopedia.Title.GEN_RESELLER_10,
                Encyclopedia.Title.GEN_RESELLER_30,
                Encyclopedia.Title.GEN_RESELLER_100
        };
        for (int i = 0; i < resellerTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(resellerTitles[i]));
            while (gst.resellerUses() < resellerTargets[i]) {
                gst.recordResellerUse();
            }
            assertTrue(genEnc.isTitleUnlocked(resellerTitles[i]));
        }

        int[] saleTargets = {20, 50, 100};
        Encyclopedia.Title[] saleTitles = {
                Encyclopedia.Title.GEN_TIMESALE_20,
                Encyclopedia.Title.GEN_TIMESALE_50,
                Encyclopedia.Title.GEN_TIMESALE_100
        };
        for (int i = 0; i < saleTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(saleTitles[i]));
            while (gst.timeSalePurchases() < saleTargets[i]) {
                gst.recordTimeSalePurchase();
            }
            assertTrue(genEnc.isTitleUnlocked(saleTitles[i]));
        }

        int[] gadgetTargets = {50, 150, 300};
        Encyclopedia.Title[] gadgetTitles = {
                Encyclopedia.Title.GEN_GADGET_50,
                Encyclopedia.Title.GEN_GADGET_150,
                Encyclopedia.Title.GEN_GADGET_300
        };
        for (int i = 0; i < gadgetTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(gadgetTitles[i]));
            while (gst.gadgetUses() < gadgetTargets[i]) {
                gst.recordGadgetUse();
            }
            assertTrue(genEnc.isTitleUnlocked(gadgetTitles[i]));
        }

        int[] throwTargets = {30, 100, 300};
        Encyclopedia.Title[] throwTitles = {
                Encyclopedia.Title.GEN_THROW_30,
                Encyclopedia.Title.GEN_THROW_100,
                Encyclopedia.Title.GEN_THROW_300
        };
        for (int i = 0; i < throwTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(throwTitles[i]));
            while (gst.throwKills() < throwTargets[i]) {
                gst.recordEnemyDefeated(1, false, 100f, true);
            }
            assertTrue(genEnc.isTitleUnlocked(throwTitles[i]));
        }

        int[] dp200Targets = {1, 10, 50};
        Encyclopedia.Title[] dp200Titles = {
                Encyclopedia.Title.GEN_DP200_1,
                Encyclopedia.Title.GEN_DP200_10,
                Encyclopedia.Title.GEN_DP200_50
        };
        for (int i = 0; i < dp200Targets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(dp200Titles[i]));
            while (gst.totalDp200Count() < dp200Targets[i]) {
                gst.recordDp200Reached(1);
            }
            assertTrue(genEnc.isTitleUnlocked(dp200Titles[i]));
        }

        int[] dp150BossTargets = {1, 5, 20};
        Encyclopedia.Title[] dp150BossTitles = {
                Encyclopedia.Title.GEN_DP150_BOSS_1,
                Encyclopedia.Title.GEN_DP150_BOSS_5,
                Encyclopedia.Title.GEN_DP150_BOSS_20
        };
        for (int i = 0; i < dp150BossTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(dp150BossTitles[i]));
            while (gst.totalDp150BossKills() < dp150BossTargets[i]) {
                gst.recordEnemyDefeated(10, true, 150f, false);
            }
            assertTrue(genEnc.isTitleUnlocked(dp150BossTitles[i]));
        }

        int[] streakTargets = {10, 20, 30};
        Encyclopedia.Title[] streakTitles = {
                Encyclopedia.Title.GEN_DP100_STREAK_10,
                Encyclopedia.Title.GEN_DP100_STREAK_20,
                Encyclopedia.Title.GEN_DP100_STREAK_30
        };
        for (int i = 0; i < streakTargets.length; i++) {
            assertFalse(genEnc.isTitleUnlocked(streakTitles[i]));
            while (gst.maxDp100ClearStreak() < streakTargets[i]) {
                gst.onFloorEntered(1, 100f);
                gst.onFloorCleared(1, 100f);
            }
            assertTrue(genEnc.isTitleUnlocked(streakTitles[i]));
        }
    }

    @Test
    public void allInfiniteFloorTitleMetricsUnlockOnExactThresholds() {
        Encyclopedia enc = new Encyclopedia();
        TitleStats st = enc.titleStats();

        // 1. 到達距離（recordInfiniteDistance 接続）
        int[] distTargets = {90, 95, 100, 110, 120, 150, 200, 300, 500, 1000};
        Encyclopedia.Title[] distTitles = {
                Encyclopedia.Title.INF_DIST_90,
                Encyclopedia.Title.INF_DIST_95,
                Encyclopedia.Title.INF_DIST_100,
                Encyclopedia.Title.INF_DIST_110,
                Encyclopedia.Title.INF_DIST_120,
                Encyclopedia.Title.INF_DIST_150,
                Encyclopedia.Title.INF_DIST_200,
                Encyclopedia.Title.INF_DIST_300,
                Encyclopedia.Title.INF_DIST_500,
                Encyclopedia.Title.INF_DIST_1000
        };
        for (int i = 0; i < distTargets.length; i++) {
            assertFalse(enc.isTitleUnlocked(distTitles[i]));
            st.recordInfiniteDistance(distTargets[i]);
            assertTrue(enc.isTitleUnlocked(distTitles[i]));
        }

        // 2. 90Fの先 累計撃破
        int[] killTargets = {10, 50, 100, 300, 500, 1000, 3000, 5000, 10000, 30000};
        Encyclopedia.Title[] killTitles = {
                Encyclopedia.Title.INF_KILLS_10,
                Encyclopedia.Title.INF_KILLS_50,
                Encyclopedia.Title.INF_KILLS_100,
                Encyclopedia.Title.INF_KILLS_300,
                Encyclopedia.Title.INF_KILLS_500,
                Encyclopedia.Title.INF_KILLS_1000,
                Encyclopedia.Title.INF_KILLS_3000,
                Encyclopedia.Title.INF_KILLS_5000,
                Encyclopedia.Title.INF_KILLS_10000,
                Encyclopedia.Title.INF_KILLS_30000
        };
        for (int i = 0; i < killTargets.length; i++) {
            assertFalse(enc.isTitleUnlocked(killTitles[i]));
            while (st.infiniteKills() < killTargets[i]) {
                st.recordEnemyDefeated(91, false, 100f, false);
            }
            assertTrue(enc.isTitleUnlocked(killTitles[i]));
        }

        // 3. 同一種撃破（1種 / 5種）
        Enemy.Kind[] active = Encyclopedia.activeEnemyKinds();
        assertTrue("Need at least 5 active enemy kinds", active.length >= 5);
        Random miss = new FixedRandom(0.99);
        int[] sameTargets = {10, 30, 100, 300, 1000};
        Encyclopedia.Title[] same1Titles = {
                Encyclopedia.Title.INF_SAME1_10,
                Encyclopedia.Title.INF_SAME1_30,
                Encyclopedia.Title.INF_SAME1_100,
                Encyclopedia.Title.INF_SAME1_300,
                Encyclopedia.Title.INF_SAME1_1000
        };
        Encyclopedia.Title[] same5Titles = {
                Encyclopedia.Title.INF_SAME5_10,
                Encyclopedia.Title.INF_SAME5_30,
                Encyclopedia.Title.INF_SAME5_100,
                Encyclopedia.Title.INF_SAME5_300,
                Encyclopedia.Title.INF_SAME5_1000
        };
        for (int i = 0; i < sameTargets.length; i++) {
            assertFalse(enc.isTitleUnlocked(same1Titles[i]));
            assertFalse(enc.isTitleUnlocked(same5Titles[i]));
            int prev = i == 0 ? 0 : sameTargets[i - 1];
            int add = sameTargets[i] - prev;
            for (int c = 0; c < add; c++) {
                enc.recordDefeat(active[0], miss);
            }
            assertTrue(enc.isTitleUnlocked(same1Titles[i]));
            assertFalse(enc.isTitleUnlocked(same5Titles[i]));
            for (int k = 1; k < 5; k++) {
                for (int c = 0; c < add; c++) {
                    enc.recordDefeat(active[k], miss);
                }
            }
            assertTrue(enc.isTitleUnlocked(same5Titles[i]));
        }

        // 4. 90Fの先 累計獲得金（30億円まで long オーバーフローなし）
        long[] goldTargets = {
                100000L, 300000L, 1000000L, 3000000L, 10000000L,
                30000000L, 100000000L, 300000000L, 1000000000L, 3000000000L
        };
        Encyclopedia.Title[] goldTitles = {
                Encyclopedia.Title.INF_GOLD_100000,
                Encyclopedia.Title.INF_GOLD_300000,
                Encyclopedia.Title.INF_GOLD_1000000,
                Encyclopedia.Title.INF_GOLD_3000000,
                Encyclopedia.Title.INF_GOLD_10000000,
                Encyclopedia.Title.INF_GOLD_30000000,
                Encyclopedia.Title.INF_GOLD_100000000,
                Encyclopedia.Title.INF_GOLD_300000000,
                Encyclopedia.Title.INF_GOLD_1000000000,
                Encyclopedia.Title.INF_GOLD_3000000000
        };
        for (int i = 0; i < goldTargets.length; i++) {
            assertFalse(enc.isTitleUnlocked(goldTitles[i]));
            long diff = goldTargets[i] - st.infiniteGold();
            while (diff > 0L) {
                int chunk = diff > 1_000_000_000L ? 1_000_000_000 : (int) diff;
                st.recordGoldGained(91, chunk);
                diff -= chunk;
            }
            assertTrue(enc.isTitleUnlocked(goldTitles[i]));
        }

        // 5. 90Fの先 DP200% / ノーダメージ突破 / 到達回数
        int[] dpTargets = {1, 5, 10, 30, 50, 100, 300, 500, 1000, 3000};
        Encyclopedia.Title[] dpTitles = {
                Encyclopedia.Title.INF_DP200_1,
                Encyclopedia.Title.INF_DP200_5,
                Encyclopedia.Title.INF_DP200_10,
                Encyclopedia.Title.INF_DP200_30,
                Encyclopedia.Title.INF_DP200_50,
                Encyclopedia.Title.INF_DP200_100,
                Encyclopedia.Title.INF_DP200_300,
                Encyclopedia.Title.INF_DP200_500,
                Encyclopedia.Title.INF_DP200_1000,
                Encyclopedia.Title.INF_DP200_3000
        };
        for (int i = 0; i < dpTargets.length; i++) {
            assertFalse(enc.isTitleUnlocked(dpTitles[i]));
            while (st.infiniteDp200Count() < dpTargets[i]) {
                st.recordDp200Reached(91);
            }
            assertTrue(enc.isTitleUnlocked(dpTitles[i]));
        }

        int[] ndTargets = {1, 3, 5, 10, 20, 30, 50, 100, 200, 500};
        Encyclopedia.Title[] ndTitles = {
                Encyclopedia.Title.INF_NODMG_1,
                Encyclopedia.Title.INF_NODMG_3,
                Encyclopedia.Title.INF_NODMG_5,
                Encyclopedia.Title.INF_NODMG_10,
                Encyclopedia.Title.INF_NODMG_20,
                Encyclopedia.Title.INF_NODMG_30,
                Encyclopedia.Title.INF_NODMG_50,
                Encyclopedia.Title.INF_NODMG_100,
                Encyclopedia.Title.INF_NODMG_200,
                Encyclopedia.Title.INF_NODMG_500
        };
        Encyclopedia.Title[] entryTitles = {
                Encyclopedia.Title.INF_ENTRIES_1,
                Encyclopedia.Title.INF_ENTRIES_3,
                Encyclopedia.Title.INF_ENTRIES_5,
                Encyclopedia.Title.INF_ENTRIES_10,
                Encyclopedia.Title.INF_ENTRIES_20,
                Encyclopedia.Title.INF_ENTRIES_30,
                Encyclopedia.Title.INF_ENTRIES_50,
                Encyclopedia.Title.INF_ENTRIES_100,
                Encyclopedia.Title.INF_ENTRIES_200,
                Encyclopedia.Title.INF_ENTRIES_500
        };
        for (int i = 0; i < ndTargets.length; i++) {
            assertFalse(enc.isTitleUnlocked(ndTitles[i]));
            assertFalse(enc.isTitleUnlocked(entryTitles[i]));
            while (st.infiniteNoDamageClears() < ndTargets[i]) {
                st.onRunStarted();
                st.onFloorEntered(91, 100f);
                st.onFloorCleared(91, 100f);
            }
            assertTrue(enc.isTitleUnlocked(ndTitles[i]));
            assertTrue(enc.isTitleUnlocked(entryTitles[i]));
        }
    }

    @Test
    public void mallScreenConnectsInfiniteDistanceHook() throws Exception {
        String source = new String(
                java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("src/com/nutomu/dopaminemall/MallScreen.java")),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("MallScreen must call recordInfiniteDistance(floorNumber) beyond 90F",
                source.contains("recordInfiniteDistance(floorNumber)"));
    }
}
