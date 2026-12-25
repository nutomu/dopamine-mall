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
                    break;
                case UPPER:
                    upper++;
                    break;
                case INFINITE:
                    infinite++;
                    break;
                case GENERAL:
                    general++;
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
        persisted.deserialize("", "lower_boss_9f", "", "lower_boss_9f;legacy_explorer;middle_boss_59f");
        assertTrue(persisted.isTitleUnlocked(Encyclopedia.Title.LOWER_BOSS_9F));
        assertTrue(persisted.isTitleUnlocked(Encyclopedia.Title.MALL_EXPLORER));
        assertEquals(Encyclopedia.Title.LOWER_BOSS_9F, persisted.selectedTitle());
        // 将来の未実装IDも壊さず保持される
        assertTrue(persisted.serializeUnlockedTitleIds().contains("middle_boss_59f"));

        // 3. 統計カウンタのラウンドトリップと壊れた入力耐性
        Encyclopedia withStats = new Encyclopedia();
        TitleStats st = withStats.titleStats();
        st.onRunStarted();
        st.onFloorEntered(10, 100f);
        st.recordEnemyDefeated(9, true, 160f, false);
        st.recordGoldGained(10, 35000);
        for (int i = 0; i < 5; i++) {
            st.recordCustomShopUse();
            st.recordResellerUse();
        }
        assertTrue(withStats.selectTitle(Encyclopedia.Title.LOWER_BOSS_9F));

        Encyclopedia restored = new Encyclopedia();
        restored.deserialize(
                withStats.serializeEntries(),
                withStats.serializeSelectedTitleId(),
                withStats.serializeTitleStats(),
                withStats.serializeUnlockedTitleIds());
        assertEquals(10, restored.titleStats().maxFloorReached());
        assertTrue(restored.titleStats().hasDefeatedBossFloor(9));
        assertEquals(35000L, restored.titleStats().lowerGold());
        assertEquals(5, restored.titleStats().customShopUses());
        assertEquals(5, restored.titleStats().resellerUses());
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_BOSS_9F));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_FLOOR_10F));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_GOLD_30K));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_CUSTOM_5));
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_RESELLER_5));
        assertEquals(Encyclopedia.Title.LOWER_BOSS_9F, restored.selectedTitle());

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
            assertEquals(36, total);
            assertEquals(0, enc.unlockedTitleCount());
            assertEquals(36, enc.lockedTitleCount());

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
            assertTrue(summaryBefore.contains("0 / 36"));
            assertTrue(summaryBefore.contains("36"));

            // 1件解放すると一覧が2件になり、未解放個数が35へ減る
            enc.titleStats().onFloorEntered(10, 100f);
            assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.LOWER_FLOOR_10F));
            assertEquals(1, enc.unlockedTitleCount());
            assertEquals(35, enc.lockedTitleCount());
            List<String> rowsAfter = MallOverlayRenderer.buildTitleTabVisibleRows(enc);
            assertEquals(2, rowsAfter.size());
            assertTrue(rowsAfter.get(1).contains(Encyclopedia.Title.LOWER_FLOOR_10F.label()));
            String summaryAfter = enc.formatTitleSummary();
            assertTrue(summaryAfter.contains("1 / 36"));
            assertTrue(summaryAfter.contains("35"));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void allThirtyLowerFloorTitlesUnlockOnExactConditions() {
        Encyclopedia enc = new Encyclopedia();
        TitleStats st = enc.titleStats();

        // 1-5. 下層ボス撃破（9/19/29/44/49F）
        int[] bossFloors = {9, 19, 29, 44, 49};
        Encyclopedia.Title[] bossTitles = {
                Encyclopedia.Title.LOWER_BOSS_9F,
                Encyclopedia.Title.LOWER_BOSS_19F,
                Encyclopedia.Title.LOWER_BOSS_29F,
                Encyclopedia.Title.LOWER_BOSS_44F,
                Encyclopedia.Title.LOWER_BOSS_49F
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
}
