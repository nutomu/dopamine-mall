package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * {@link RunRecord} およびゲームオーバー表示ヘルパー（Issue #289）のユニットテスト。
 */
public class RunRecordTest {

    @Before
    public void setUp() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @After
    public void tearDown() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void itemFirstAcquisitionIsTrackedOnceAcrossRuns() {
        RunRecord record = new RunRecord();
        assertFalse(record.isItemDiscovered(Item.Kind.DRINK));
        assertFalse(record.hasRunDiscoveries());

        assertTrue(record.recordItemAcquired(Item.Kind.DRINK));
        assertTrue(record.isItemDiscovered(Item.Kind.DRINK));
        assertEquals(1, record.firstAcquiredItems().size());
        assertEquals(Item.Kind.DRINK, record.firstAcquiredItems().get(0));
        assertTrue(record.hasRunDiscoveries());

        // 同じ挑戦内で再入手しても重複しない
        assertFalse(record.recordItemAcquired(Item.Kind.DRINK));
        assertEquals(1, record.firstAcquiredItems().size());

        // 別アイテムの初入手は順序を保持して追加される
        assertTrue(record.recordItemAcquired(Item.Kind.UMBRELLA));
        assertEquals(Arrays.asList(Item.Kind.DRINK, Item.Kind.UMBRELLA), record.firstAcquiredItems());

        // 次の挑戦へリセットしても永続記録は残り、既入手アイテムは初入手にならない
        record.resetRun();
        assertTrue(record.firstAcquiredItems().isEmpty());
        assertFalse(record.hasRunDiscoveries());
        assertTrue(record.isItemDiscovered(Item.Kind.DRINK));
        assertFalse(record.recordItemAcquired(Item.Kind.DRINK));
        assertTrue(record.firstAcquiredItems().isEmpty());
        assertTrue(record.recordItemAcquired(Item.Kind.SWEETS));
        assertEquals(Arrays.asList(Item.Kind.SWEETS), record.firstAcquiredItems());
    }

    @Test
    public void bossFirstDefeatUsesEncyclopediaFlagWithoutDuplication() {
        RunRecord record = new RunRecord();
        Encyclopedia enc = new Encyclopedia();

        // 通常敵：討伐数のみ増え、初討伐ボスには入らない
        boolean wasFirstMob = enc.defeatsOf(Enemy.Kind.DOPAKID_MALE) == 0;
        enc.recordDefeat(Enemy.Kind.DOPAKID_MALE, null);
        assertFalse(record.recordEnemyDefeat(Enemy.Kind.DOPAKID_MALE, false, wasFirstMob));
        assertEquals(1, record.runDefeats());
        assertTrue(record.firstDefeatedBosses().isEmpty());

        // ボス初討伐：図鑑で未撃破だったため初討伐ボスに記録される
        boolean wasFirstBoss = enc.defeatsOf(Enemy.Kind.MANAGER) == 0;
        enc.recordDefeat(Enemy.Kind.MANAGER, null);
        assertTrue(record.recordEnemyDefeat(Enemy.Kind.MANAGER, true, wasFirstBoss));
        assertEquals(2, record.runDefeats());
        assertEquals(Arrays.asList(Enemy.Kind.MANAGER), record.firstDefeatedBosses());

        // 次の挑戦で同じボスを再討伐しても図鑑上すでに撃破済みなので初討伐に入らない
        record.resetRun();
        assertEquals(0, record.runDefeats());
        boolean wasFirstBossAgain = enc.defeatsOf(Enemy.Kind.MANAGER) == 0;
        assertFalse(wasFirstBossAgain);
        enc.recordDefeat(Enemy.Kind.MANAGER, null);
        assertFalse(record.recordEnemyDefeat(Enemy.Kind.MANAGER, true, wasFirstBossAgain));
        assertEquals(1, record.runDefeats());
        assertTrue(record.firstDefeatedBosses().isEmpty());
    }

    @Test
    public void newTitlesRowShownAfterIssue265Enabled() {
        RunRecord record = new RunRecord();
        assertTrue(RunRecord.ENABLE_NEW_TITLES_DISPLAY);

        record.recordTitleUnlocked(Encyclopedia.Title.MALL_EXPLORER);
        assertEquals(1, record.newlyUnlockedTitlesForDisplay().size());
        assertTrue(record.hasRunDiscoveries());
        assertFalse(MallOverlayRenderer.buildGameOverGainedRows(record).isEmpty());
    }

    @Test
    public void serializeAndDeserializeDiscoveredItemsHandlesCorruptData() {
        RunRecord record = new RunRecord();
        record.recordItemAcquired(Item.Kind.ONIGIRI);
        record.recordItemAcquired(Item.Kind.FRYING_PAN);
        String serialized = record.serializeDiscoveredItems();

        RunRecord restored = new RunRecord();
        restored.deserializeDiscoveredItems(serialized);
        assertTrue(restored.isItemDiscovered(Item.Kind.ONIGIRI));
        assertTrue(restored.isItemDiscovered(Item.Kind.FRYING_PAN));
        assertFalse(restored.isItemDiscovered(Item.Kind.DRINK));

        // 壊れたデータ・未知トークンは安全に無視される
        RunRecord resilient = new RunRecord();
        resilient.deserializeDiscoveredItems(";;UNKNOWN_ITEM;SWEETS;  ;BROKEN:123;");
        assertTrue(resilient.isItemDiscovered(Item.Kind.SWEETS));
        assertFalse(resilient.isItemDiscovered(Item.Kind.DRINK));
    }

    @Test
    public void buildGameOverGainedRowsOmitsEmptyCategoriesAndFormatsOverflow() {
        RunRecord record = new RunRecord();
        assertTrue(MallOverlayRenderer.buildGameOverGainedRows(record).isEmpty());

        // アイテムのみ該当する場合、初入手行のみ出る（ボス行・称号行は出ない）
        record.recordItemAcquired(Item.Kind.DRINK);
        record.recordItemAcquired(Item.Kind.ONIGIRI);
        record.recordItemAcquired(Item.Kind.SWEETS);
        record.recordItemAcquired(Item.Kind.UMBRELLA);
        record.recordItemAcquired(Item.Kind.FRYING_PAN);

        List<String[]> rows = MallOverlayRenderer.buildGameOverGainedRows(record);
        assertEquals(1, rows.size());
        assertEquals(Localization.t("over.gained_items"), rows.get(0)[0]);
        assertTrue(rows.get(0)[1].contains("ほか1件"));

        // ボス初討伐を追加すると2行目が出る
        record.recordEnemyDefeat(Enemy.Kind.MANAGER, true, true);
        List<String[]> rowsWithBoss = MallOverlayRenderer.buildGameOverGainedRows(record);
        assertEquals(2, rowsWithBoss.size());
        assertEquals(Localization.t("over.gained_bosses"), rowsWithBoss.get(1)[0]);
        assertEquals(Enemy.Kind.MANAGER.label(), rowsWithBoss.get(1)[1]);

        // 英語ロケールでも省略表記が切り替わる
        Localization.setLanguage(Localization.Language.ENGLISH);
        List<String[]> enRows = MallOverlayRenderer.buildGameOverGainedRows(record);
        assertEquals(2, enRows.size());
        assertTrue(enRows.get(0)[1].contains("+1 more"));
    }

    @Test
    public void gameOverAlphaCurvesAreBounded() {
        assertEquals(0f, MallOverlayRenderer.gameOverContentAlpha(0f), 0.0001f);
        float mid = MallOverlayRenderer.gameOverContentAlpha(
                MallOverlayRenderer.GAME_OVER_FADE_IN_DURATION * 0.5f);
        assertTrue(mid > 0f && mid < 1f);
        assertEquals(1f, MallOverlayRenderer.gameOverContentAlpha(
                MallOverlayRenderer.GAME_OVER_FADE_IN_DURATION), 0.0001f);

        assertEquals(0f, MallOverlayRenderer.gameOverPromptAlpha(
                MallOverlayRenderer.GAME_OVER_PROMPT_DELAY * 0.5f), 0.0001f);
        float promptAfter = MallOverlayRenderer.gameOverPromptAlpha(
                MallOverlayRenderer.GAME_OVER_PROMPT_DELAY
                        + MallOverlayRenderer.GAME_OVER_PROMPT_FADE_DURATION + 0.5f);
        assertTrue(promptAfter >= 0.5f && promptAfter <= 1.0f);
    }

    @Test
    public void gameOverLocalizationAvoidsRunWordingAndFormatsCurrency() {
        assertFalse(Localization.t("over.gained_header").contains("ラン"));
        assertEquals("今回の挑戦で得たもの", Localization.t("over.gained_header"));
        assertEquals("ボタンでタイトルへ", Localization.t("over.to_title"));
        assertEquals("12,340円", Localization.formatCurrency(12340));
    }

    @Test
    public void gameOverFontScalesAreIntegerMultiples() {
        assertEquals(2.0f, MallOverlayRenderer.GAME_OVER_TITLE_SCALE, 0.0001f);
        assertEquals(1.0f, MallOverlayRenderer.GAME_OVER_STAT_LABEL_SCALE, 0.0001f);
        assertEquals(1.0f, MallOverlayRenderer.GAME_OVER_STAT_VALUE_SCALE, 0.0001f);
        assertEquals(1.0f, MallOverlayRenderer.GAME_OVER_GAINED_HEADER_SCALE, 0.0001f);
        assertEquals(1.0f, MallOverlayRenderer.GAME_OVER_GAINED_ROW_SCALE, 0.0001f);
        assertEquals(1.0f, MallOverlayRenderer.GAME_OVER_PROMPT_SCALE, 0.0001f);
    }
}
