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
 * StoryManager（Issue #169 / #238：導入・戦闘前掛け合い・ボス撃破後の表示制御、
 * 1行送り、既読スキップ設定、75F 狂った副店長通貨ボーナス）の単体テスト。
 */
public class StoryManagerTest {

    @Test
    public void defaultAlwaysShowsEvenWhenAlreadyRead() {
        StoryManager sm = new StoryManager();
        assertFalse(sm.isSkipRead());
        assertFalse(sm.isShowing());
        assertFalse(sm.isRead(StoryManager.Event.GAME_START));

        // 初回表示
        assertTrue(sm.triggerGameStart());
        assertTrue(sm.isShowing());
        assertEquals(StoryManager.Event.GAME_START, sm.activeEvent());
        assertTrue(sm.isRead(StoryManager.Event.GAME_START));
        assertFalse(sm.advance());
        assertFalse(sm.isShowing());
        assertNull(sm.activeEvent());

        // 既定（skipRead=false）では既読でも2回目も表示される
        assertTrue(sm.triggerGameStart());
        assertTrue(sm.isShowing());
        assertEquals(StoryManager.Event.GAME_START, sm.activeEvent());
        assertEquals(1, sm.readCount());
    }

    @Test
    public void skipReadSettingSkipsOnlyWhenEnabled() {
        StoryManager sm = new StoryManager();
        sm.setSkipRead(true);
        assertTrue(sm.isSkipRead());

        // 未読は1回目表示される
        assertTrue(sm.triggerGameStart());
        assertTrue(sm.isShowing());
        sm.dismiss();

        // 既読かつ skipRead=true なら2回目はスキップ
        assertFalse(sm.triggerGameStart());
        assertFalse(sm.isShowing());

        // skipRead=false に戻すと既読でも再び表示される
        sm.setSkipRead(false);
        assertTrue(sm.triggerGameStart());
        assertTrue(sm.isShowing());
    }

    @Test
    public void preBattleDialogueAdvancesLineByLineAndIgnoresNonBoss() {
        StoryManager sm = new StoryManager();
        assertFalse(sm.triggerBossPreBattle(Enemy.Kind.DOPAKID_MALE));
        assertFalse(sm.triggerBossPreBattle(null));
        assertFalse(sm.isShowing());

        assertTrue(sm.triggerBossPreBattle(Enemy.Kind.PART_TIMER));
        assertTrue(sm.isShowing());
        assertEquals(StoryManager.Event.PRE_BOSS_PART_TIMER, sm.activeEvent());
        assertTrue(sm.activeEvent().isFaceOff());
        assertEquals(0, sm.currentLineIndex());
        assertEquals(StoryManager.Speaker.BOSS, sm.currentLine().speaker);
        assertTrue(sm.hasNextLine());

        // 1回目 advance で2行目（主人公）へ進む
        assertTrue(sm.advance());
        assertTrue(sm.isShowing());
        assertEquals(1, sm.currentLineIndex());
        assertEquals(StoryManager.Speaker.HERO, sm.currentLine().speaker);
        assertFalse(sm.hasNextLine());

        // 2回目 advance で閉じる
        assertFalse(sm.advance());
        assertFalse(sm.isShowing());
        assertNull(sm.currentLine());
    }

    @Test
    public void bossDefeatSkipReadAndManagerPostDialogueAndHeavenBackdrop() {
        StoryManager sm = new StoryManager();
        sm.setSkipRead(true);
        assertFalse(sm.triggerBossDefeated(Enemy.Kind.DOPAKID_MALE));
        assertFalse(sm.triggerBossDefeated(null));

        // 10F 撃破後は1行モノローグ
        assertTrue(sm.triggerBossDefeated(Enemy.Kind.PART_TIMER));
        assertEquals(StoryManager.Event.BOSS_PART_TIMER, sm.activeEvent());
        assertFalse(sm.activeEvent().isFaceOff());
        assertEquals(1, sm.activeEvent().lineCount());
        assertFalse(sm.advance());
        // skipRead=true なので2回目はスキップ
        assertFalse(sm.triggerBossDefeated(Enemy.Kind.PART_TIMER));

        // 50F 店長撃破後は掛け合い2行（対峙レイアウト）
        assertTrue(sm.triggerBossDefeated(Enemy.Kind.MANAGER));
        assertEquals(StoryManager.Event.BOSS_MANAGER, sm.activeEvent());
        assertTrue(sm.activeEvent().isFaceOff());
        assertEquals(2, sm.activeEvent().lineCount());
        assertEquals(StoryManager.Speaker.BOSS, sm.currentLine().speaker);
        assertTrue(sm.advance());
        assertEquals(StoryManager.Speaker.HERO, sm.currentLine().speaker);
        assertFalse(sm.advance());

        // 90F 大天使撃破後は天界背景枠フラグが立つ
        assertTrue(sm.triggerBossDefeated(Enemy.Kind.ARCHANGEL));
        assertTrue(sm.activeEvent().heavenBackdrop);
        assertEquals(3, sm.readCount());
    }

    @Test
    public void allBossFloorsHaveDistinctPreAndPostStoryEvents() {
        int[] bossFloors = {10, 20, 30, 40, 50, 60, 65, 70, 75, 80, 85, 90};
        Set<StoryManager.Event> preSeen = new HashSet<StoryManager.Event>();
        Set<StoryManager.Event> postSeen = new HashSet<StoryManager.Event>();
        for (int floor : bossFloors) {
            Enemy.Kind kind = Enemy.bossKind(floor);
            assertNotNull("Boss kind should exist for floor " + floor, kind);

            StoryManager.Event pre = StoryManager.Event.forBossPreBattle(kind);
            assertNotNull("Pre-battle story event should exist for boss " + kind, pre);
            assertTrue("Pre-battle event should be face-off for " + kind, pre.isFaceOff());
            // 40F・75F は状況説明のナレーション行を含む3行、その他は掛け合い2行
            int expectedPreLines = (floor == 40 || floor == 75) ? 3 : 2;
            assertEquals("Pre-battle line count for " + kind, expectedPreLines, pre.lineCount());
            assertTrue("Duplicate pre-battle event for floor " + floor, preSeen.add(pre));

            StoryManager.Event post = StoryManager.Event.forBoss(kind);
            assertNotNull("Post-battle story event should exist for boss " + kind, post);
            assertTrue("Duplicate post-battle event for floor " + floor, postSeen.add(post));
        }
        assertEquals(bossFloors.length, preSeen.size());
        assertEquals(bossFloors.length, postSeen.size());
    }

    @Test
    public void assistantManagerPreBattleStartsWithNarration() {
        // 40F・75F は話者名・立ち絵なしの状況説明（ナレーション）から始まる
        for (StoryManager.Event event : new StoryManager.Event[]{
                StoryManager.Event.PRE_BOSS_ASSISTANT_MANAGER,
                StoryManager.Event.PRE_BOSS_MAD_ASSISTANT_MANAGER}) {
            StoryManager.Line first = event.lineAt(0);
            assertEquals(StoryManager.Speaker.NARRATION, first.speaker);
            assertTrue(first.isNarration());
            assertNull(first.speakerKey);
            assertEquals("", first.speakerName());
            assertFalse(event.lineAt(1).isNarration());
        }
        // ナレーション行はローカライズキー一覧に話者キーを含めない
        assertFalse(StoryManager.allLocalizedKeys().contains(null));
    }

    @Test
    public void serializeAndDeserializeRoundTripAndIgnoreCorruptTokens() {
        StoryManager sm = new StoryManager();
        sm.triggerGameStart();
        sm.triggerBossPreBattle(Enemy.Kind.PART_TIMER);
        sm.triggerBossDefeated(Enemy.Kind.PART_TIMER);
        sm.triggerBossDefeated(Enemy.Kind.ARCHANGEL);

        String saved = sm.serialize();
        assertEquals("intro,pre_boss_part_timer,boss_part_timer,boss_archangel", saved);

        StoryManager loaded = new StoryManager();
        loaded.deserialize(" ,unknown_event," + saved + ",bad_token, ");
        assertEquals(4, loaded.readCount());
        assertTrue(loaded.isRead(StoryManager.Event.GAME_START));
        assertTrue(loaded.isRead(StoryManager.Event.PRE_BOSS_PART_TIMER));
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
                for (String key : StoryManager.allLocalizedKeys()) {
                    String val = Localization.t(key);
                    assertFalse("Missing localization for " + key + " in " + lang, val.equals(key));
                    assertTrue("Empty localization for " + key + " in " + lang, !val.isEmpty());
                }
            }
            // 確定稿（ヌトム修正反映分）のピン留め確認
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("ぶちのめしたら、ちょっと楽しくなってきた",
                    StoryManager.Event.BOSS_PART_TIMER.lineAt(0).text());
            assertEquals("お前か、暴れてる客ってのは？",
                    StoryManager.Event.PRE_BOSS_SHIFT_LEADER.lineAt(0).text());
            assertEquals("だから、暴れてないって。。。あぁ、楽しい",
                    StoryManager.Event.BOSS_SHIFT_LEADER.lineAt(0).text());
            assertEquals("金庫が開いている。男が金をバッグに詰めている。",
                    StoryManager.Event.PRE_BOSS_ASSISTANT_MANAGER.lineAt(0).text());
            assertEquals("副店長のくせに。。。",
                    StoryManager.Event.BOSS_ASSISTANT_MANAGER.lineAt(0).text());
            assertEquals("金庫が開いている。金が散らばっている。",
                    StoryManager.Event.PRE_BOSS_MAD_ASSISTANT_MANAGER.lineAt(0).text());
            assertEquals("やっば、超広いじゃん。ここには何がいるの？何が起こるの？上がる⤴",
                    StoryManager.Event.BOSS_ARCHANGEL.lineAt(0).text());
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void madAssistantManager75fDropsGenerousVaultBonusGold() {
        int normalBossGold = MallScreen.calculateEnemyGoldDrop(Enemy.Kind.MAD_MANAGER, true, 75, 0);
        int madAsstGold = MallScreen.calculateEnemyGoldDrop(Enemy.Kind.MAD_ASSISTANT_MANAGER, true, 75, 0);
        assertEquals(normalBossGold + MallScreen.MAD_ASSISTANT_MANAGER_VAULT_BONUS_GOLD, madAsstGold);
        assertTrue("75F Mad Assistant Manager should drop >= 10000 bonus gold",
                MallScreen.MAD_ASSISTANT_MANAGER_VAULT_BONUS_GOLD >= 10000);
    }

    @Test
    public void browsePlaylistCoversAllEventsInChronologicalOrder() {
        int count = StoryManager.browseCount();
        assertEquals(StoryManager.Event.values().length, count);
        assertEquals(25, count);
        assertEquals(StoryManager.Event.GAME_START, StoryManager.browseEventAt(0));
        assertEquals(StoryManager.Event.PRE_BOSS_PART_TIMER, StoryManager.browseEventAt(1));
        assertEquals(StoryManager.Event.BOSS_PART_TIMER, StoryManager.browseEventAt(2));
        assertEquals(StoryManager.Event.PRE_BOSS_MANAGER, StoryManager.browseEventAt(9));
        assertEquals(StoryManager.Event.BOSS_MANAGER, StoryManager.browseEventAt(10));
        assertEquals(StoryManager.Event.PRE_BOSS_ARCHANGEL, StoryManager.browseEventAt(23));
        assertEquals(StoryManager.Event.BOSS_ARCHANGEL, StoryManager.browseEventAt(24));
        assertNull(StoryManager.browseEventAt(-1));
        assertNull(StoryManager.browseEventAt(count));

        Set<StoryManager.Event> seen = new HashSet<StoryManager.Event>();
        for (int i = 0; i < count; i++) {
            StoryManager.Event e = StoryManager.browseEventAt(i);
            assertNotNull(e);
            assertTrue("Duplicate event in browse playlist: " + e, seen.add(e));
        }
        assertEquals(StoryManager.Event.values().length, seen.size());
    }

    @Test
    public void browseModeAdvancesAcrossScenesAndDoesNotPolluteReadFlags() {
        StoryManager sm = new StoryManager();
        // 既読スキップ ON＋GAME_START のみ既読の状態で開始
        sm.setSkipRead(true);
        assertTrue(sm.triggerGameStart());
        sm.dismiss();
        assertEquals(1, sm.readCount());
        assertTrue(sm.isRead(StoryManager.Event.GAME_START));
        assertFalse(sm.isRead(StoryManager.Event.PRE_BOSS_PART_TIMER));

        assertTrue(sm.startBrowseAll(0));
        assertTrue(sm.isShowing());
        assertTrue(sm.isBrowsing());
        assertEquals(0, sm.browseIndex());
        assertEquals(StoryManager.Event.GAME_START, sm.activeEvent());

        // 全25場面の全行を最後まで送り切る
        int totalSteps = 0;
        int expectedLines = 0;
        for (int i = 0; i < StoryManager.browseCount(); i++) {
            expectedLines += StoryManager.browseEventAt(i).lineCount();
        }
        while (sm.advanceBrowse()) {
            totalSteps++;
            assertTrue("Browse should not exceed total line count", totalSteps < expectedLines + 5);
        }
        assertEquals(expectedLines - 1, totalSteps);
        assertFalse(sm.isShowing());
        assertFalse(sm.isBrowsing());
        assertEquals(-1, sm.browseIndex());

        // 既読フラグが一切汚れていないこと
        assertEquals(1, sm.readCount());
        assertTrue(sm.isRead(StoryManager.Event.GAME_START));
        assertFalse(sm.isRead(StoryManager.Event.PRE_BOSS_PART_TIMER));
        assertFalse(sm.isRead(StoryManager.Event.BOSS_ARCHANGEL));
    }

    @Test
    public void browseModeJumpWrapsIndicatorAndStopClosesCleanly() {
        StoryManager sm = new StoryManager();
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertTrue(sm.startBrowseAll(0));
            assertEquals("[1/25] ドーパミン・モールへ", sm.formatBrowseIndicator());

            // 左ジャンプで末尾へラップ
            assertTrue(sm.jumpBrowse(-1));
            assertEquals(24, sm.browseIndex());
            assertEquals(StoryManager.Event.BOSS_ARCHANGEL, sm.activeEvent());
            assertEquals("[25/25] 大天使 撃破", sm.formatBrowseIndicator());

            // 右ジャンプで先頭へラップ
            assertTrue(sm.jumpBrowse(1));
            assertEquals(0, sm.browseIndex());
            assertEquals(StoryManager.Event.GAME_START, sm.activeEvent());

            // advance() も閲覧モード時は次場面へ連続遷移する
            assertTrue(sm.advance());
            assertEquals(1, sm.browseIndex());
            assertEquals(StoryManager.Event.PRE_BOSS_PART_TIMER, sm.activeEvent());
            assertEquals(0, sm.currentLineIndex());

            // 中断で閉じて既読フラグは 0 のまま
            sm.stopBrowse();
            assertFalse(sm.isShowing());
            assertFalse(sm.isBrowsing());
            assertEquals(-1, sm.browseIndex());
            assertEquals("", sm.formatBrowseIndicator());
            assertEquals(0, sm.readCount());
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
