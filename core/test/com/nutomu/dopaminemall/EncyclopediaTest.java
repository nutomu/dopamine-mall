package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 図鑑基盤（3段階登録）＋称号（達成率段階制・小さなバフ）のテスト（Issue #150）。
 */
public class EncyclopediaTest {

    /** 常に指定値を返す決定論的 Random。 */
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
    public void threeStageProgressionAndRandomDetailUnlock() {
        Encyclopedia enc = new Encyclopedia();
        Enemy.Kind kind = Enemy.Kind.DOPAKID_MALE;

        assertEquals(Encyclopedia.Stage.UNSEEN, enc.stageOf(kind));
        assertEquals(0, enc.defeatsOf(kind));

        // ①目撃
        assertTrue(enc.recordSeen(kind));
        assertFalse(enc.recordSeen(kind));
        assertEquals(Encyclopedia.Stage.SEEN, enc.stageOf(kind));

        // ②撃破（抽選ハズレ: 0.99 >= 0.20）
        assertFalse(enc.recordDefeat(kind, new FixedRandom(0.99)));
        assertEquals(Encyclopedia.Stage.DEFEATED, enc.stageOf(kind));
        assertEquals(1, enc.defeatsOf(kind));

        // ③詳細解明（抽選アタリ: 0.19 < 0.20）
        assertTrue(enc.recordDefeat(kind, new FixedRandom(0.19)));
        assertEquals(Encyclopedia.Stage.MASTERED, enc.stageOf(kind));
        assertEquals(2, enc.defeatsOf(kind));

        // 解明済みの再撃破は撃破数のみ増加し、新規解明は false
        assertFalse(enc.recordDefeat(kind, new FixedRandom(0.0)));
        assertEquals(3, enc.defeatsOf(kind));
    }

    @Test
    public void pityUnlockAtTenKillsIncludingBosses() {
        Encyclopedia enc = new Encyclopedia();
        Random alwaysMiss = new FixedRandom(0.99);

        Enemy.Kind[] targets = {Enemy.Kind.DOPAKID_MALE, Enemy.Kind.MANAGER, Enemy.Kind.ARCHANGEL};
        for (Enemy.Kind kind : targets) {
            for (int i = 1; i < Encyclopedia.DETAIL_PITY_KILLS; i++) {
                assertFalse("Should not unlock before pity on kill " + i + " for " + kind,
                        enc.recordDefeat(kind, alwaysMiss));
                assertEquals(Encyclopedia.Stage.DEFEATED, enc.stageOf(kind));
            }
            assertTrue("Must unlock on 10th kill for " + kind,
                    enc.recordDefeat(kind, alwaysMiss));
            assertEquals(Encyclopedia.Stage.MASTERED, enc.stageOf(kind));
            assertEquals(Encyclopedia.DETAIL_PITY_KILLS, enc.defeatsOf(kind));
        }
    }

    @Test
    public void titleUnlockThresholdsSelectionAndSmallBuffCaps() {
        Encyclopedia enc = new Encyclopedia();
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.NONE));
        assertEquals(Encyclopedia.Title.NONE, enc.selectedTitle());
        assertFalse(enc.isTitleUnlocked(Encyclopedia.Title.MALL_EXPLORER));
        assertFalse(enc.selectTitle(Encyclopedia.Title.MALL_EXPLORER));
        assertEquals(Encyclopedia.Title.NONE, enc.selectedTitle());

        // バフは +5〜10% 相当の小さな範囲に抑えられていること
        for (Encyclopedia.Title t : Encyclopedia.Title.values()) {
            assertTrue("bonusStartGold cap for " + t, t.bonusStartGold >= 0 && t.bonusStartGold <= 200);
            assertTrue("bonusMaxHp cap for " + t, t.bonusMaxHp >= 0 && t.bonusMaxHp <= 3);
            assertTrue("bonusStartDopamine cap for " + t,
                    t.bonusStartDopamine >= 0f && t.bonusStartDopamine <= 10f);
        }

        // 20%以上の敵を目撃 → MALL_EXPLORER が解放される
        Enemy.Kind[] all = Enemy.Kind.values();
        int needed20 = (int) Math.ceil(all.length * 0.20);
        for (int i = 0; i < needed20; i++) {
            enc.recordSeen(all[i]);
        }
        assertTrue(enc.seenPercent() >= 20);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MALL_EXPLORER));
        assertTrue(enc.selectTitle(Encyclopedia.Title.MALL_EXPLORER));
        assertEquals(Encyclopedia.Title.MALL_EXPLORER, enc.selectedTitle());

        // 選ばない選択（NONE）にもいつでも戻せる
        assertTrue(enc.selectTitle(Encyclopedia.Title.NONE));
        assertEquals(Encyclopedia.Title.NONE, enc.selectedTitle());

        // 20%以上を撃破・詳細解明 → MALL_REGULAR と MALL_CONNOISSEUR が解放される
        Random alwaysHit = new FixedRandom(0.0);
        for (int i = 0; i < needed20; i++) {
            enc.recordDefeat(all[i], alwaysHit);
        }
        assertTrue(enc.defeatedPercent() >= 20);
        assertTrue(enc.masteredPercent() >= 15);
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MALL_REGULAR));
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MALL_CONNOISSEUR));
    }

    @Test
    public void serializeDeserializeRoundTripAndCorruptDataResilience() {
        Encyclopedia enc = new Encyclopedia();
        Enemy.Kind[] all = Enemy.Kind.values();
        int needed20 = (int) Math.ceil(all.length * 0.20);
        for (int i = 0; i < needed20; i++) {
            enc.recordSeen(all[i]);
        }
        enc.recordDefeat(all[0], new FixedRandom(0.99));
        enc.recordDefeat(all[1], new FixedRandom(0.0));
        assertTrue(enc.selectTitle(Encyclopedia.Title.MALL_EXPLORER));

        String savedEntries = enc.serializeEntries();
        String savedTitle = enc.selectedTitle().name();

        Encyclopedia restored = new Encyclopedia();
        restored.deserialize(savedEntries, savedTitle);
        assertEquals(enc.seenCount(), restored.seenCount());
        assertEquals(enc.defeatedCount(), restored.defeatedCount());
        assertEquals(enc.masteredCount(), restored.masteredCount());
        assertEquals(Encyclopedia.Stage.DEFEATED, restored.stageOf(all[0]));
        assertEquals(1, restored.defeatsOf(all[0]));
        assertEquals(Encyclopedia.Stage.MASTERED, restored.stageOf(all[1]));
        assertEquals(Encyclopedia.Title.MALL_EXPLORER, restored.selectedTitle());

        // 壊れたデータ・未知種別・負数・未解放称号で落ちずに安全に復元されること
        Encyclopedia resilient = new Encyclopedia();
        resilient.deserialize(null, null);
        assertEquals(0, resilient.seenCount());
        assertEquals(Encyclopedia.Title.NONE, resilient.selectedTitle());

        resilient.deserialize(
                "GARBAGE;;UNKNOWN_ENEMY:2:5;DOPAKID_MALE:-1:3;DOPAKID_MALE:abc:def;"
                        + "MANAGER:1:10;PART_TIMER:0:2;INCOMPLETE:1",
                "MALL_MASTER");
        // MANAGER は撃破数10なので自動で MASTERED、PART_TIMER は撃破数2なので DEFEATED
        assertEquals(Encyclopedia.Stage.MASTERED, resilient.stageOf(Enemy.Kind.MANAGER));
        assertEquals(10, resilient.defeatsOf(Enemy.Kind.MANAGER));
        assertEquals(Encyclopedia.Stage.DEFEATED, resilient.stageOf(Enemy.Kind.PART_TIMER));
        assertEquals(2, resilient.defeatsOf(Enemy.Kind.PART_TIMER));
        // 達成率が足りない MALL_MASTER は安全に NONE へフォールバック
        assertEquals(Encyclopedia.Title.NONE, resilient.selectedTitle());
    }

    @Test
    public void allEncyclopediaJapaneseGlyphsExistInPrebakedFonts() throws Exception {
        String[] fontNames = {"font16.fnt", "font24.fnt", "font32.fnt"};
        String[] keys = {
                "title.menu_encyclopedia",
                "enc.title",
                "enc.tab_records",
                "enc.tab_titles",
                "enc.progress",
                "enc.hint",
                "enc.unseen",
                "enc.floor_range",
                "enc.seen_hint",
                "enc.stats",
                "enc.defeat_hint",
                "enc.mastered_detail",
                "enc.detail_unlocked",
                "enc.equipped",
                "enc.locked",
                "enc.title_locked_msg",
                "enc.title_unlocked_msg",
                "enc.title_equipped_msg",
                "enc.title_cleared_msg",
                "enc.title_next_run_note",
                "title.none",
                "title.none_cond",
                "title.none_buff",
                "title.explorer",
                "title.explorer_cond",
                "title.explorer_buff",
                "title.guide",
                "title.guide_cond",
                "title.guide_buff",
                "title.regular",
                "title.regular_cond",
                "title.regular_buff",
                "title.fighter",
                "title.fighter_cond",
                "title.fighter_buff",
                "title.connoisseur",
                "title.connoisseur_cond",
                "title.connoisseur_buff",
                "title.master",
                "title.master_cond",
                "title.master_buff",
        };
        for (String fontName : fontNames) {
            File fontFile = resolveAssetFont(fontName);
            assertTrue("Font file must exist: " + fontFile.getAbsolutePath(), fontFile.exists());
            Set<Integer> glyphs = loadFontCodepoints(fontFile);
            for (String key : keys) {
                String text = Localization.t(key);
                for (int i = 0; i < text.length(); i++) {
                    char c = text.charAt(i);
                    if (c == '%' || c == 'd' || c == 's' || c == ' ' || c == '\n') {
                        continue;
                    }
                    assertTrue("Missing glyph '" + c + "' (U+"
                                    + Integer.toHexString(c).toUpperCase()
                                    + ") in " + fontName + " for key " + key + " (" + text + ")",
                            glyphs.contains((int) c));
                }
            }
        }
    }

    private static File resolveAssetFont(String name) {
        File direct = new File("android/assets/fonts/" + name);
        if (direct.exists()) {
            return direct;
        }
        return new File("../android/assets/fonts/" + name);
    }

    private static Set<Integer> loadFontCodepoints(File fontFile) throws Exception {
        Set<Integer> set = new HashSet<Integer>();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(fontFile), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("char id=")) {
                    int start = "char id=".length();
                    int end = line.indexOf(' ', start);
                    String idStr = end > start ? line.substring(start, end) : line.substring(start);
                    set.add(Integer.parseInt(idStr.trim()));
                }
            }
        } finally {
            br.close();
        }
        return set;
    }

    @Test
    public void menuOptionsForTabMasksUnseenEnemiesAndListsTitles() {
        Encyclopedia enc = new Encyclopedia();
        Enemy.Kind first = Enemy.Kind.values()[0];
        Enemy.Kind second = Enemy.Kind.values()[1];
        enc.recordSeen(first);

        java.util.List<String> recordOpts = enc.menuOptionsForTab(0);
        assertEquals(Enemy.Kind.values().length, recordOpts.size());
        assertEquals(first.label(), recordOpts.get(0));
        assertEquals("???", recordOpts.get(1));

        java.util.List<String> titleOpts = enc.menuOptionsForTab(1);
        assertEquals(Encyclopedia.Title.values().length, titleOpts.size());
        assertEquals(Encyclopedia.Title.NONE.label(), titleOpts.get(0));
        assertEquals("???", titleOpts.get(Encyclopedia.Title.MALL_EXPLORER.ordinal()));

        boolean[] before = enc.titleUnlockSnapshot();
        Enemy.Kind[] all = Enemy.Kind.values();
        int needed20 = (int) Math.ceil(all.length * 0.20);
        for (int i = 0; i < needed20; i++) {
            enc.recordSeen(all[i]);
        }
        java.util.List<Encyclopedia.Title> newly = enc.newlyUnlockedSince(before);
        assertTrue(newly.contains(Encyclopedia.Title.MALL_EXPLORER));
        java.util.List<String> titleOptsAfter = enc.menuOptionsForTab(1);
        assertEquals(Encyclopedia.Title.MALL_EXPLORER.label(),
                titleOptsAfter.get(Encyclopedia.Title.MALL_EXPLORER.ordinal()));

        assertEquals(0, Encyclopedia.clampCursorForTab(0, -5));
        assertEquals(Enemy.Kind.values().length - 1, Encyclopedia.clampCursorForTab(0, 999));
        assertEquals(0, Encyclopedia.clampCursorForTab(1, -1));
        assertEquals(Encyclopedia.Title.values().length - 1, Encyclopedia.clampCursorForTab(1, 999));
        assertEquals(second.ordinal(), Encyclopedia.clampCursorForTab(0, second.ordinal()));
    }
}
