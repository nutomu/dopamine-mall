package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * StoryManager（Issue #169：ゲーム開始＋ボス撃破の最小限ストーリー表示と既読管理）の単体テスト。
 */
public class StoryManagerTest {

    @Test
    public void gameStartShowsOnceAndSkipsSecondTime() {
        StoryManager sm = new StoryManager();
        assertFalse(sm.isShowing());
        assertFalse(sm.isRead(StoryManager.Event.GAME_START));

        assertTrue(sm.triggerGameStart());
        assertTrue(sm.isShowing());
        assertEquals(StoryManager.Event.GAME_START, sm.activeEvent());
        assertTrue(sm.isRead(StoryManager.Event.GAME_START));

        sm.dismiss();
        assertFalse(sm.isShowing());
        assertNull(sm.activeEvent());
        assertTrue(sm.isRead(StoryManager.Event.GAME_START));

        // 2回目以降は表示しない
        assertFalse(sm.triggerGameStart());
        assertFalse(sm.isShowing());
    }

    @Test
    public void bossDefeatTriggersOncePerBossAndIgnoresNonBoss() {
        StoryManager sm = new StoryManager();
        assertFalse(sm.triggerBossDefeated(Enemy.Kind.DOPAKID_MALE));
        assertFalse(sm.triggerBossDefeated(null));
        assertFalse(sm.isShowing());

        assertTrue(sm.triggerBossDefeated(Enemy.Kind.PART_TIMER));
        assertEquals(StoryManager.Event.BOSS_PART_TIMER, sm.activeEvent());
        sm.dismiss();

        // 同じボスの2回目撃破は表示しない
        assertFalse(sm.triggerBossDefeated(Enemy.Kind.PART_TIMER));
        assertFalse(sm.isShowing());

        // 別ボスは初回のみ表示される
        assertTrue(sm.triggerBossDefeated(Enemy.Kind.MANAGER));
        assertEquals(StoryManager.Event.BOSS_MANAGER, sm.activeEvent());
        assertEquals(2, sm.readCount());
    }

    @Test
    public void allBossFloorsHaveDistinctStoryEvents() {
        int[] bossFloors = {9, 19, 29, 44, 49, 59, 64, 69, 74, 79, 84, 89};
        Set<StoryManager.Event> seen = new HashSet<StoryManager.Event>();
        for (int floor : bossFloors) {
            Enemy.Kind kind = Enemy.bossKind(floor);
            assertNotNull("Boss kind should exist for floor " + floor, kind);
            StoryManager.Event event = StoryManager.Event.forBoss(kind);
            assertNotNull("Story event should exist for boss " + kind, event);
            assertTrue("Duplicate story event for floor " + floor, seen.add(event));
        }
        assertEquals(bossFloors.length, seen.size());
    }

    @Test
    public void serializeAndDeserializeRoundTripAndIgnoreCorruptTokens() {
        StoryManager sm = new StoryManager();
        sm.triggerGameStart();
        sm.triggerBossDefeated(Enemy.Kind.PART_TIMER);
        sm.triggerBossDefeated(Enemy.Kind.ARCHANGEL);

        String saved = sm.serialize();
        assertEquals("intro,boss_part_timer,boss_archangel", saved);

        StoryManager loaded = new StoryManager();
        loaded.deserialize(" ,unknown_event," + saved + ",bad_token, ");
        assertEquals(3, loaded.readCount());
        assertTrue(loaded.isRead(StoryManager.Event.GAME_START));
        assertTrue(loaded.isRead(StoryManager.Event.BOSS_PART_TIMER));
        assertTrue(loaded.isRead(StoryManager.Event.BOSS_ARCHANGEL));
        assertFalse(loaded.isRead(StoryManager.Event.BOSS_MANAGER));
        assertFalse(loaded.isShowing());
    }

    @Test
    public void allStoryEventsHaveLocalizedJapaneseAndEnglishText() {
        Localization.Language prev = Localization.getLanguage();
        try {
            for (Localization.Language lang : Localization.Language.values()) {
                Localization.setLanguage(lang);
                assertFalse("story.hint missing in " + lang,
                        Localization.t("story.hint").equals("story.hint"));
                for (StoryManager.Event e : StoryManager.Event.values()) {
                    assertFalse("Missing title for " + e + " in " + lang,
                            e.title().equals(e.titleKey()));
                    assertFalse("Missing body for " + e + " in " + lang,
                            e.body().equals(e.bodyKey()));
                    assertTrue("Empty title for " + e, !e.title().isEmpty());
                    assertTrue("Empty body for " + e, !e.body().isEmpty());
                }
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
