package com.nutomu.dopaminemall;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.ApplicationLogger;
import com.badlogic.gdx.Audio;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Net;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.utils.Clipboard;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #442（称号統計カウンタの永続保存漏れ・解放ID保存順序・LAUNCH突破／投擲撃破の計測漏れ）の回帰テスト。
 */
public class TitleStatsPersistenceTest {

    private static final class InMemoryPreferences implements Preferences {
        final Map<String, Object> data = new HashMap<String, Object>();
        int flushCount = 0;

        @Override
        public Preferences putBoolean(String key, boolean val) {
            data.put(key, Boolean.valueOf(val));
            return this;
        }

        @Override
        public Preferences putInteger(String key, int val) {
            data.put(key, Integer.valueOf(val));
            return this;
        }

        @Override
        public Preferences putLong(String key, long val) {
            data.put(key, Long.valueOf(val));
            return this;
        }

        @Override
        public Preferences putFloat(String key, float val) {
            data.put(key, Float.valueOf(val));
            return this;
        }

        @Override
        public Preferences putString(String key, String val) {
            data.put(key, val);
            return this;
        }

        @Override
        public Preferences put(Map<String, ?> vals) {
            data.putAll(vals);
            return this;
        }

        @Override
        public boolean getBoolean(String key) {
            return getBoolean(key, false);
        }

        @Override
        public int getInteger(String key) {
            return getInteger(key, 0);
        }

        @Override
        public long getLong(String key) {
            return getLong(key, 0L);
        }

        @Override
        public float getFloat(String key) {
            return getFloat(key, 0f);
        }

        @Override
        public String getString(String key) {
            return getString(key, "");
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            Object v = data.get(key);
            return v instanceof Boolean ? ((Boolean) v).booleanValue() : defValue;
        }

        @Override
        public int getInteger(String key, int defValue) {
            Object v = data.get(key);
            return v instanceof Number ? ((Number) v).intValue() : defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            Object v = data.get(key);
            return v instanceof Number ? ((Number) v).longValue() : defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            Object v = data.get(key);
            return v instanceof Number ? ((Number) v).floatValue() : defValue;
        }

        @Override
        public String getString(String key, String defValue) {
            Object v = data.get(key);
            return v instanceof String ? (String) v : defValue;
        }

        @Override
        public Map<String, ?> get() {
            return data;
        }

        @Override
        public boolean contains(String key) {
            return data.containsKey(key);
        }

        @Override
        public void clear() {
            data.clear();
        }

        @Override
        public void remove(String key) {
            data.remove(key);
        }

        @Override
        public void flush() {
            flushCount++;
        }
    }

    private static final class StubApp implements Application {
        final InMemoryPreferences prefs;

        StubApp(InMemoryPreferences prefs) {
            this.prefs = prefs;
        }

        @Override public ApplicationListener getApplicationListener() { return null; }
        @Override public Graphics getGraphics() { return null; }
        @Override public Audio getAudio() { return null; }
        @Override public Input getInput() { return null; }
        @Override public Files getFiles() { return null; }
        @Override public Net getNet() { return null; }
        @Override public void log(String tag, String message) {}
        @Override public void log(String tag, String message, Throwable exception) {}
        @Override public void error(String tag, String message) {}
        @Override public void error(String tag, String message, Throwable exception) {}
        @Override public void debug(String tag, String message) {}
        @Override public void debug(String tag, String message, Throwable exception) {}
        @Override public void setLogLevel(int logLevel) {}
        @Override public int getLogLevel() { return LOG_NONE; }
        @Override public void setApplicationLogger(ApplicationLogger applicationLogger) {}
        @Override public ApplicationLogger getApplicationLogger() { return null; }
        @Override public ApplicationType getType() { return ApplicationType.HeadlessDesktop; }
        @Override public int getVersion() { return 0; }
        @Override public long getJavaHeap() { return 0; }
        @Override public long getNativeHeap() { return 0; }
        @Override public Preferences getPreferences(String name) { return prefs; }
        @Override public Clipboard getClipboard() { return null; }
        @Override public void postRunnable(Runnable runnable) { if (runnable != null) runnable.run(); }
        @Override public void exit() {}
        @Override public void addLifecycleListener(com.badlogic.gdx.LifecycleListener listener) {}
        @Override public void removeLifecycleListener(com.badlogic.gdx.LifecycleListener listener) {}
    }

    private static final class TitleTestScreen extends MallScreen {
        TitleTestScreen() {
            super(null);
            this.titleScreen = false;
            this.gameOver = false;
            this.floorNumber = 1;
            loadFloorWithSeed(20261226L);
            this.enemies.clear();
            this.floor.gimmicks.clear();
            this.floor.gimmickAt(0, 0);
            this.floor.carts.clear();
            this.depositNpcs.reset();
            this.storyManager.dismiss();
        }
    }

    @Test
    public void dirtyFlagTracksOnlyPersistentMutationsAndAvoidsRedundantFlushes() {
        Encyclopedia enc = new Encyclopedia();
        TitleStats st = enc.titleStats();
        InMemoryPreferences prefs = new InMemoryPreferences();

        assertFalse("初期状態はdirtyではない", st.isDirty());
        assertFalse(enc.saveIfTitleStatsDirty(prefs));
        assertEquals(0, prefs.flushCount);

        // 一時フラグ変更や通常DP変動ではdirtyにならない（毎歩flush防止）
        st.onPlayerDamaged();
        st.onDopamineChanged(1, 120f);
        st.onDopamineChanged(1, 0f);
        st.onDopamineChanged(1, 199.9f);
        assertFalse("一時フラグ・200%未満DP変動でdirtyにならないこと", st.isDirty());
        assertFalse(enc.saveIfTitleStatsDirty(prefs));
        assertEquals(0, prefs.flushCount);

        // 永続カウンタが変化した場合のみdirtyになり、保存後にクリアされる
        st.recordGoldGained(1, 1200);
        assertTrue(st.isDirty());
        assertTrue(enc.saveIfTitleStatsDirty(prefs));
        assertEquals(1, prefs.flushCount);
        assertFalse("保存後にdirtyがクリアされること", st.isDirty());
        assertFalse(enc.saveIfTitleStatsDirty(prefs));
        assertEquals(1, prefs.flushCount);

        // DP200%到達でdirty
        st.onDopamineChanged(1, 200f);
        assertTrue(st.isDirty());
        assertTrue(enc.saveIfTitleStatsDirty(prefs));
        assertEquals(2, prefs.flushCount);

        // deserialize後もdirtyはfalse
        st.deserialize(st.serialize());
        assertFalse(st.isDirty());
    }

    @Test
    public void saveToPreferencesSyncsUnlockedStableIdsImmediatelyAfterBossDefeat() {
        Encyclopedia enc = new Encyclopedia();
        InMemoryPreferences prefs = new InMemoryPreferences();

        // 10Fボス撃破の統計のみ更新し、newlyUnlockedSinceを呼ばずに直接saveToPreferences
        enc.titleStats().recordEnemyDefeated(10, true, 100f, false);
        enc.saveToPreferences(prefs);

        String savedUnlocks = prefs.getString(Encyclopedia.KEY_TITLE_UNLOCKS, "");
        assertTrue("保存時点でlower_boss_part_timerの安定IDが書き出されていること: " + savedUnlocks,
                savedUnlocks.contains(Encyclopedia.Title.LOWER_BOSS_PART_TIMER.id));

        // 別インスタンスへ復元して解放状態が維持されること
        Encyclopedia restored = new Encyclopedia();
        restored.deserialize(
                prefs.getString(Encyclopedia.KEY_ENTRIES, ""),
                prefs.getString(Encyclopedia.KEY_TITLE, ""),
                prefs.getString(Encyclopedia.KEY_TITLE_STATS, ""),
                savedUnlocks);
        assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_BOSS_PART_TIMER));
        assertTrue(restored.titleStats().hasDefeatedBossFloor(10));
    }

    @Test
    public void incrementalStatsWithoutImmediateUnlockSurviveGameOverAndPause() {
        InMemoryPreferences prefs = new InMemoryPreferences();
        Application prevApp = Gdx.app;
        Gdx.app = new StubApp(prefs);
        try {
            TitleTestScreen screen = new TitleTestScreen();
            screen.encyclopedia.clear();
            prefs.clear();
            prefs.flushCount = 0;

            // 即時解放に達しない累計統計を更新（カスタム屋1回・転売ヤー1回・所持金500円）
            screen.encyclopedia.titleStats().recordCustomShopUse();
            screen.encyclopedia.titleStats().recordResellerUse();
            screen.encyclopedia.titleStats().recordGoldGained(1, 500);
            assertTrue(screen.encyclopedia.titleStats().isDirty());

            // pause()で未保存統計が保存されること
            screen.pause();
            assertEquals(1, prefs.flushCount);
            assertFalse(screen.encyclopedia.titleStats().isDirty());

            // さらに加算してtriggerGameOver()でも保存されること
            screen.encyclopedia.titleStats().recordTimeSalePurchase();
            assertTrue(screen.encyclopedia.titleStats().isDirty());
            screen.triggerGameOver();
            assertEquals(2, prefs.flushCount);
            assertFalse(screen.encyclopedia.titleStats().isDirty());

            Encyclopedia restored = new Encyclopedia();
            restored.loadFromPreferences();
            assertEquals(1, restored.titleStats().customShopUses());
            assertEquals(1, restored.titleStats().resellerUses());
            assertEquals(500L, restored.titleStats().lowerGold());
            assertEquals(1, restored.titleStats().timeSalePurchases());
        } finally {
            Gdx.app = prevApp;
        }
    }

    @Test
    public void onEnemyDefeatedPersistsBossTitleIdAndCountsThrowKills() {
        InMemoryPreferences prefs = new InMemoryPreferences();
        Application prevApp = Gdx.app;
        Gdx.app = new StubApp(prefs);
        try {
            TitleTestScreen screen = new TitleTestScreen();
            screen.encyclopedia.clear();
            prefs.clear();
            prefs.flushCount = 0;

            // 10Fボス撃破：saveToPreferences()時点でlower_boss_part_timerの安定IDが保存されること
            screen.floorNumber = 10;
            Enemy boss9 = new Enemy(Enemy.Kind.PART_TIMER, screen.playerX + 1, screen.playerY,
                    10, Enemy.BossRank.MID, false, 1.0);
            screen.enemies.add(boss9);
            screen.onEnemyDefeated(boss9, 999, false);

            String savedUnlocks = prefs.getString(Encyclopedia.KEY_TITLE_UNLOCKS, "");
            assertTrue("ボス撃破直後の保存にlower_boss_part_timerが含まれること: " + savedUnlocks,
                    savedUnlocks.contains(Encyclopedia.Title.LOWER_BOSS_PART_TIMER.id));
            assertEquals(0, screen.encyclopedia.titleStats().throwKills());

            // 投擲撃破：isThrowKill=trueでthrowKillsが加算・保存されること
            screen.floorNumber = 1;
            Enemy mob = new Enemy(Enemy.Kind.PART_TIME_WORKER, screen.playerX + 1, screen.playerY,
                    1, Enemy.BossRank.NONE, false, 1.0);
            screen.enemies.add(mob);
            screen.onEnemyDefeated(mob, 50, true);
            assertEquals(1, screen.encyclopedia.titleStats().throwKills());

            Encyclopedia restored = new Encyclopedia();
            restored.loadFromPreferences();
            assertEquals(1, restored.titleStats().throwKills());
            assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_BOSS_PART_TIMER));
        } finally {
            Gdx.app = prevApp;
        }
    }

    @Test
    public void launchGimmickRecordsFloorClearedAndPersistsStats() {
        InMemoryPreferences prefs = new InMemoryPreferences();
        Application prevApp = Gdx.app;
        Gdx.app = new StubApp(prefs);
        try {
            TitleTestScreen screen = new TitleTestScreen();
            screen.encyclopedia.clear();
            prefs.clear();
            prefs.flushCount = 0;

            screen.floorNumber = 1;
            screen.dopamine = 100f;
            screen.encyclopedia.titleStats().onFloorEntered(1, 100f);
            screen.encyclopedia.titleStats().clearDirty();

            int gx = screen.playerX;
            int gy = screen.playerY;
            screen.floor.tiles[gx][gy] = Floor.Tile.FLOOR;
            screen.floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.LAUNCH, gx, gy));

            assertTrue(screen.processPlayerGimmickOnEnter(1, 0));
            assertEquals("LAUNCHバネ床で2Fへ移動すること", 2, screen.floorNumber);
            assertEquals("LAUNCH突破で下層ノーダメ突破が記録されること",
                    1, screen.encyclopedia.titleStats().lowerNoDamageClears());
            assertEquals("LAUNCH突破でDP100%連続突破が記録されること",
                    1, screen.encyclopedia.titleStats().maxDp100ClearStreak());

            Encyclopedia restored = new Encyclopedia();
            restored.loadFromPreferences();
            assertEquals(1, restored.titleStats().lowerNoDamageClears());
            assertEquals(1, restored.titleStats().maxDp100ClearStreak());
            assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.LOWER_NO_DAMAGE));
        } finally {
            Gdx.app = prevApp;
        }
    }

    @Test
    public void gadgetUseViaSelfAndThrowRecordsStatsAndUnlocksTitle() {
        InMemoryPreferences prefs = new InMemoryPreferences();
        Application prevApp = Gdx.app;
        Gdx.app = new StubApp(prefs);
        try {
            TitleTestScreen screen = new TitleTestScreen();
            screen.encyclopedia.clear();
            prefs.clear();
            prefs.flushCount = 0;

            // 1. 自己付与ガジェット（カフェイン錠）使用で gadgetUses が加算されること
            screen.inventory.clear();
            screen.inventory.add(new Item(Item.Kind.CAFFEINE, 0, 0));
            assertTrue(screen.useItem(0));
            assertEquals(1, screen.encyclopedia.titleStats().gadgetUses());

            // 2. 投擲ガジェット（痴漢ブザー）使用で gadgetUses が加算されること
            screen.inventory.clear();
            screen.inventory.add(new Item(Item.Kind.BUZZER, 0, 0));
            assertTrue(screen.throwDartAt(0, true));
            assertEquals(2, screen.encyclopedia.titleStats().gadgetUses());

            // 3. 通常遠距離（ダーツ）はガジェットではないため加算されないこと
            screen.inventory.clear();
            screen.inventory.add(new Item(Item.Kind.DARTS, 0, 0));
            assertTrue(screen.throwDartAt(0, true));
            assertEquals(2, screen.encyclopedia.titleStats().gadgetUses());

            // 4. 50回到達時に GEN_GADGET_50 が即座に解放・保存されること
            for (int i = 0; i < 47; i++) {
                screen.encyclopedia.titleStats().recordGadgetUse();
            }
            screen.inventory.clear();
            screen.inventory.add(new Item(Item.Kind.CAFFEINE, 0, 0));
            assertTrue(screen.useItem(0));
            assertEquals(50, screen.encyclopedia.titleStats().gadgetUses());
            assertTrue(screen.encyclopedia.isTitleUnlocked(Encyclopedia.Title.GEN_GADGET_50));

            Encyclopedia restored = new Encyclopedia();
            restored.loadFromPreferences();
            assertEquals(50, restored.titleStats().gadgetUses());
            assertTrue(restored.isTitleUnlocked(Encyclopedia.Title.GEN_GADGET_50));
        } finally {
            Gdx.app = prevApp;
        }
    }
}
