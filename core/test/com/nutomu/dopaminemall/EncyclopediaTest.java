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
                "enc.defeats_line",
                "enc.base_hp_line",
                "enc.base_atk_line",
                "enc.drop_line",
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
        assertEquals(Encyclopedia.activeEnemyKinds().length, recordOpts.size());
        assertEquals(first.label(), recordOpts.get(0));
        assertEquals("???", recordOpts.get(1));

        // Issue #265: 未解放称号は一覧へ並べず NONE＋解放済みのみ表示（未解放は個数のみ）
        java.util.List<String> titleOpts = enc.menuOptionsForTab(1);
        assertEquals(1, titleOpts.size());
        assertEquals(Encyclopedia.Title.NONE.label(), titleOpts.get(0));
        assertEquals(enc.totalUnlockableTitles(), enc.lockedTitleCount());

        boolean[] before = enc.titleUnlockSnapshot();
        Enemy.Kind[] all = Enemy.Kind.values();
        int needed20 = (int) Math.ceil(all.length * 0.20);
        for (int i = 0; i < needed20; i++) {
            enc.recordSeen(all[i]);
        }
        java.util.List<Encyclopedia.Title> newly = enc.newlyUnlockedSince(before);
        assertTrue(newly.contains(Encyclopedia.Title.MALL_EXPLORER));
        java.util.List<String> titleOptsAfter = enc.menuOptionsForTab(1);
        assertTrue(titleOptsAfter.contains(Encyclopedia.Title.MALL_EXPLORER.label()));
        assertFalse(titleOptsAfter.contains("???"));

        assertEquals(0, Encyclopedia.clampCursorForTab(0, -5));
        assertEquals(Encyclopedia.activeEnemyKinds().length - 1, Encyclopedia.clampCursorForTab(0, 999));
        assertEquals(0, Encyclopedia.clampCursorForTab(1, -1));
        assertEquals(Encyclopedia.Title.values().length - 1, Encyclopedia.clampCursorForTab(1, 999));
        assertEquals(second.ordinal(), Encyclopedia.clampCursorForTab(0, second.ordinal()));
    }

    @Test
    public void listRowFormattingUsesThreeDigitZeroPaddedIdWithoutBracketsOrCounts() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            assertEquals("001", Encyclopedia.formatEntryId(1));
            assertEquals("009", Encyclopedia.formatEntryId(9));
            assertEquals("010", Encyclopedia.formatEntryId(10));
            assertEquals("100", Encyclopedia.formatEntryId(100));

            Enemy.Kind first = Enemy.Kind.values()[0];
            Enemy.Kind third = Enemy.Kind.values()[2];
            assertEquals("001 " + first.label(),
                    Encyclopedia.formatListRowLabel(first, Encyclopedia.Stage.SEEN));
            assertEquals("001 " + first.label(),
                    Encyclopedia.formatListRowLabel(first, Encyclopedia.Stage.DEFEATED));
            assertEquals("001 " + first.label(),
                    Encyclopedia.formatListRowLabel(first, Encyclopedia.Stage.MASTERED));
            assertEquals("003 ???",
                    Encyclopedia.formatListRowLabel(third, Encyclopedia.Stage.UNSEEN));
            assertFalse(Encyclopedia.formatListRowLabel(first, Encyclopedia.Stage.MASTERED).contains("["));
            assertFalse(Encyclopedia.formatListRowLabel(first, Encyclopedia.Stage.MASTERED).contains("("));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void detailStagesAndArtModeRevealProgressivelyAndOmitEmptyLore() {
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Encyclopedia enc = new Encyclopedia();
            Enemy.Kind kind = Enemy.Kind.DOPAKID_MALE;

            // 段階0（未発見）: 立ち絵なし、情報は「未発見」のみ
            assertEquals(Encyclopedia.ArtMode.NONE, Encyclopedia.artModeFor(enc.stageOf(kind)));
            java.util.List<String> unseen = MallOverlayRenderer.buildEncyclopediaDetailLines(enc, kind);
            assertEquals(1, unseen.size());
            assertEquals(Localization.t("enc.unseen"), unseen.get(0));

            // 段階1（目撃）: シルエット＋系統・出現フロアのみ
            enc.recordSeen(kind);
            assertEquals(Encyclopedia.ArtMode.SILHOUETTE, Encyclopedia.artModeFor(enc.stageOf(kind)));
            java.util.List<String> seen = MallOverlayRenderer.buildEncyclopediaDetailLines(enc, kind);
            assertEquals(2, seen.size());
            assertTrue(seen.get(0).contains(kind.category().label()));
            assertTrue(seen.get(1).contains(kind.minFloor + "F"));

            // 段階2（撃破）: フルカラー＋討伐数・基礎HP・攻撃力（ドロップはまだ出ない）
            enc.recordDefeat(kind, new FixedRandom(0.99));
            assertEquals(Encyclopedia.ArtMode.FULL, Encyclopedia.artModeFor(enc.stageOf(kind)));
            java.util.List<String> defeated = MallOverlayRenderer.buildEncyclopediaDetailLines(enc, kind);
            assertEquals(5, defeated.size());
            assertTrue(defeated.get(2).contains("1"));
            assertTrue(defeated.get(3).contains(String.valueOf(Encyclopedia.baseHpFor(kind))));
            assertTrue(defeated.get(4).contains(String.valueOf(Encyclopedia.baseAttackFor(kind))));

            // 段階3（詳細解明）: 段階2＋ドロップ（背景未整備の敵は背景欄を出さない）
            enc.recordDefeat(kind, new FixedRandom(0.0));
            assertEquals(Encyclopedia.Stage.MASTERED, enc.stageOf(kind));
            assertEquals(Encyclopedia.ArtMode.FULL, Encyclopedia.artModeFor(enc.stageOf(kind)));
            java.util.List<String> mastered = MallOverlayRenderer.buildEncyclopediaDetailLines(enc, kind);
            assertEquals(Encyclopedia.loreFor(kind) == null ? 6 : 7, mastered.size());
            assertTrue(mastered.get(5).contains(Item.relatedDropKind(kind).label()));

            // ボス専用種はボス戦利品3種が表示される
            assertEquals(3, Encyclopedia.dropItemsFor(Enemy.Kind.MANAGER).length);
            String bossDrop = Encyclopedia.formatDropItems(Enemy.Kind.MANAGER);
            assertTrue(bossDrop.contains(Item.Kind.FRYING_PAN.label()));
            assertTrue(bossDrop.contains(Item.Kind.JACKET.label()));
            assertTrue(bossDrop.contains(Item.Kind.SWEETS.label()));
        } finally {
            Localization.setLanguage(prev);
        }
    }

    @Test
    public void splashPathCandidatesAndSplitLayoutGeometryFitViewportWithoutOverlap() {
        String[] bossPaths = Encyclopedia.splashPathCandidatesFor(Enemy.Kind.MANAGER);
        assertTrue(bossPaths.length >= 2);
        assertEquals("splash/boss_manager.png", bossPaths[0]);

        String[] mobPaths = Encyclopedia.splashPathCandidatesFor(Enemy.Kind.DOPAKID_MALE);
        assertTrue(mobPaths.length >= 2);
        assertEquals("splash/enemy_dopakid_male.png", mobPaths[0]);

        float[] panel = MallOverlayRenderer.computeEncyclopediaGeometry(
                MallScreen.VIEW_W / 2f, MallScreen.VIEW_H / 2f, new float[5]);
        float x0 = panel[0];
        float y0 = panel[1];
        float panelW = panel[2];
        float panelH = panel[3];
        assertTrue("Panel left inside viewport", x0 >= 0f);
        assertTrue("Panel right inside viewport", x0 + panelW <= MallScreen.VIEW_W);
        assertTrue("Panel top below start tab bar", y0 <= MallScreen.VIEW_H - MallOverlayRenderer.ENCYCLOPEDIA_HEADER_H + 0.001f);
        assertTrue("Panel bottom inside viewport", y0 - panelH >= 0f);

        float[] art = MallOverlayRenderer.computeEncyclopediaArtRect(x0, y0, panelH, new float[4]);
        float[] info = MallOverlayRenderer.computeEncyclopediaInfoRect(x0, y0, panelW, panelH, new float[4]);
        // 左一覧・中央立ち絵・右詳細が互いに重ならずパネル内に収まる
        assertTrue("Art starts right of list column", art[0] > x0 + MallOverlayRenderer.ENCYCLOPEDIA_LIST_W);
        assertTrue("Info starts right of art box", info[0] > art[0] + art[2]);
        assertTrue("Info fits inside panel right edge", info[0] + info[2] <= x0 + panelW);
        assertTrue("Art fits vertically inside body",
                art[1] >= y0 - panelH && art[1] + art[3] <= y0 - MallOverlayRenderer.ENCYCLOPEDIA_HEADER_H);

        // 図鑑タブは左列のみ一覧タップ対象、称号タブは全幅対象
        assertTrue(MallOverlayRenderer.isInEncyclopediaListColumn(x0, panelW, 0, x0 + 100f));
        assertFalse(MallOverlayRenderer.isInEncyclopediaListColumn(x0, panelW, 0, art[0] + 10f));
        assertTrue(MallOverlayRenderer.isInEncyclopediaListColumn(x0, panelW, 1, art[0] + 10f));
    }

    @Test
    public void debugSetAllStagesSwitchesAllEnemiesAcross0To3AndPersistsRoundTrip() {
        Encyclopedia enc = new Encyclopedia();
        Enemy.Kind[] all = Enemy.Kind.values();
        Enemy.Kind[] active = Encyclopedia.activeEnemyKinds();
        Enemy.Kind sample = Enemy.Kind.DOPAKID_MALE;

        // 初期状態は全員 UNSEEN (0)
        assertEquals(Encyclopedia.Stage.UNSEEN, enc.uniformStageOrNull());
        assertFalse(enc.setAllStages(-1));
        assertFalse(enc.setAllStages(4));
        assertEquals(Encyclopedia.Stage.UNSEEN, enc.uniformStageOrNull());

        // 段階1（目撃）: 全敵 SEEN、黒シルエット＋カテゴリ・出現階のみ
        assertTrue(enc.setAllStages(1));
        assertEquals(Encyclopedia.Stage.SEEN, enc.uniformStageOrNull());
        assertEquals(active.length, enc.seenCount());
        assertEquals(0, enc.defeatedCount());
        assertEquals(0, enc.masteredCount());
        for (Enemy.Kind k : all) {
            assertEquals(Encyclopedia.Stage.SEEN, enc.stageOf(k));
            assertEquals(0, enc.defeatsOf(k));
        }
        assertEquals(Encyclopedia.ArtMode.SILHOUETTE, Encyclopedia.artModeFor(enc.stageOf(sample)));
        assertEquals(2, MallOverlayRenderer.buildEncyclopediaDetailLines(enc, sample).size());
        assertEquals("001 " + sample.label(), Encyclopedia.formatListRowLabel(sample, enc.stageOf(sample)));

        // 段階2（撃破）: 全敵 DEFEATED、フルカラー＋討伐数1・基礎HP・攻撃力
        assertTrue(enc.setAllStages(2));
        assertEquals(Encyclopedia.Stage.DEFEATED, enc.uniformStageOrNull());
        assertEquals(active.length, enc.defeatedCount());
        assertEquals(0, enc.masteredCount());
        for (Enemy.Kind k : all) {
            assertEquals(Encyclopedia.Stage.DEFEATED, enc.stageOf(k));
            assertEquals(1, enc.defeatsOf(k));
        }
        assertEquals(Encyclopedia.ArtMode.FULL, Encyclopedia.artModeFor(enc.stageOf(sample)));
        assertEquals(5, MallOverlayRenderer.buildEncyclopediaDetailLines(enc, sample).size());

        // 段階3（コンプ）: 全敵 MASTERED、ドロップ解放＋全称号解放
        assertTrue(enc.setAllStages(3));
        assertEquals(Encyclopedia.Stage.MASTERED, enc.uniformStageOrNull());
        assertEquals(active.length, enc.masteredCount());
        for (Enemy.Kind k : all) {
            assertEquals(Encyclopedia.Stage.MASTERED, enc.stageOf(k));
            assertEquals(Encyclopedia.DETAIL_PITY_KILLS, enc.defeatsOf(k));
        }
        assertTrue(enc.selectTitle(Encyclopedia.Title.MALL_MASTER));
        assertEquals(Encyclopedia.Title.MALL_MASTER, enc.selectedTitle());
        assertEquals(Encyclopedia.loreFor(sample) == null ? 6 : 7,
                MallOverlayRenderer.buildEncyclopediaDetailLines(enc, sample).size());

        // 段階3 → 段階2 へ下げた後も永続化ラウンドトリップで DEFEATED が維持され、未解放称号は NONE へ戻る
        assertTrue(enc.setAllStages(2));
        assertEquals(Encyclopedia.Title.NONE, enc.selectedTitle());
        Encyclopedia restored2 = new Encyclopedia();
        restored2.deserialize(enc.serializeEntries(), enc.selectedTitle().name());
        assertEquals(Encyclopedia.Stage.DEFEATED, restored2.uniformStageOrNull());
        assertEquals(active.length, restored2.defeatedCount());
        assertEquals(0, restored2.masteredCount());

        // 段階0（初期化）: 全敵 UNSEEN、一覧は ???、右ペインは未発見表示
        assertTrue(enc.setAllStages(0));
        assertEquals(Encyclopedia.Stage.UNSEEN, enc.uniformStageOrNull());
        assertEquals(0, enc.seenCount());
        assertEquals(0, enc.defeatedCount());
        assertEquals(0, enc.masteredCount());
        assertEquals("", enc.serializeEntries());
        assertEquals(Encyclopedia.ArtMode.NONE, Encyclopedia.artModeFor(enc.stageOf(sample)));
        assertEquals("001 ???", Encyclopedia.formatListRowLabel(sample, enc.stageOf(sample)));
        assertEquals(1, MallOverlayRenderer.buildEncyclopediaDetailLines(enc, sample).size());

        // 混在状態では uniformStageOrNull() が null を返す
        enc.recordSeen(sample);
        if (all.length > 1) {
            assertEquals(null, enc.uniformStageOrNull());
        }
    }

    @Test
    public void debugActionsHelpAndStageLabelsCoverEncyclopedia0To3() {
        assertTrue(Encyclopedia.isValidStageCode(0));
        assertTrue(Encyclopedia.isValidStageCode(1));
        assertTrue(Encyclopedia.isValidStageCode(2));
        assertTrue(Encyclopedia.isValidStageCode(3));
        assertFalse(Encyclopedia.isValidStageCode(-1));
        assertFalse(Encyclopedia.isValidStageCode(4));

        assertEquals("0 (Reset)", Encyclopedia.debugStageLabel(0));
        assertEquals("1 (Seen)", Encyclopedia.debugStageLabel(1));
        assertEquals("2 (Defeated)", Encyclopedia.debugStageLabel(2));
        assertEquals("3 (Mastered)", Encyclopedia.debugStageLabel(3));

        String help = DebugActions.help();
        assertTrue(help.contains("setEncyclopediaStage(n)"));
        assertTrue(help.contains("0=unseen, 1=seen, 2=defeated, 3=mastered"));
    }

    @Test
    public void excludedSpawnEnemiesAreOmittedFromActiveListAndCompletionDenominator() {
        Enemy.Kind[] all = Enemy.Kind.values();
        Enemy.Kind[] active = Encyclopedia.activeEnemyKinds();
        assertEquals(all.length - 2, active.length);

        // 若警備員・老警備員は spawnWeight=0 の特別抽選で実際に出現するため、
        // 図鑑一覧・称号母数に含まれる（Issue #465 レビューで意図的変更として確認）
        assertTrue(Encyclopedia.isCountableForTitles(Enemy.Kind.GUARD_YOUNG));
        assertTrue(Encyclopedia.isCountableForTitles(Enemy.Kind.GUARD_OLD));
        assertTrue(java.util.Arrays.asList(active).contains(Enemy.Kind.GUARD_YOUNG));
        assertTrue(java.util.Arrays.asList(active).contains(Enemy.Kind.GUARD_OLD));

        Encyclopedia enc = new Encyclopedia();
        assertEquals(active.length, enc.totalKinds());
        assertEquals(active.length, enc.menuOptionsForTab(0).size());
        assertEquals(active.length - 1, Encyclopedia.clampCursorForTab(0, 999));
        assertEquals(active.length - 1, enc.clampCursorForTabInstance(0, 999));

        for (int i = 0; i < active.length; i++) {
            Enemy.Kind k = active[i];
            assertFalse("Excluded enemy must not appear in activeEnemyKinds: " + k,
                    k.isExcludedFromSpawn());
            assertTrue("activeEnemyKinds must match isCountableForTitles: " + k,
                    Encyclopedia.isCountableForTitles(k));
            assertEquals("Entry ID should be contiguous 1-based without gaps",
                    Encyclopedia.formatEntryId(i + 1), Encyclopedia.formatEntryId(k));
        }
        assertFalse(Encyclopedia.isCountableForTitles(Enemy.Kind.TSUCHINOKO));
        assertFalse(Encyclopedia.isCountableForTitles(Enemy.Kind.YETI));

        // 出現可能な全敵種のみを登録し、TSUCHINOKO / YETI は UNSEEN のままでも 100%・uniformStageOrNull 一致となること
        for (Enemy.Kind k : active) {
            enc.recordSeen(k);
        }
        assertEquals(Encyclopedia.Stage.UNSEEN, enc.stageOf(Enemy.Kind.TSUCHINOKO));
        assertEquals(Encyclopedia.Stage.UNSEEN, enc.stageOf(Enemy.Kind.YETI));
        assertEquals(active.length, enc.seenCount());
        assertEquals(100, enc.seenPercent());
        assertEquals(Encyclopedia.Stage.SEEN, enc.uniformStageOrNull());

        java.util.List<String> opts = enc.menuOptionsForTab(0);
        assertFalse(opts.contains(Enemy.Kind.TSUCHINOKO.label()));
        assertFalse(opts.contains(Enemy.Kind.YETI.label()));
        assertFalse("All active enemies seen should leave no ??? entries", opts.contains("???"));

        Random alwaysMiss = new FixedRandom(0.99);
        for (Enemy.Kind k : active) {
            enc.recordDefeat(k, alwaysMiss);
        }
        assertEquals(active.length, enc.defeatedCount());
        assertEquals(100, enc.defeatedPercent());
        assertEquals(Encyclopedia.Stage.DEFEATED, enc.uniformStageOrNull());

        Random alwaysHit = new FixedRandom(0.0);
        for (Enemy.Kind k : active) {
            enc.recordDefeat(k, alwaysHit);
        }
        assertEquals(active.length, enc.masteredCount());
        assertEquals(100, enc.masteredPercent());
        assertEquals(Encyclopedia.Stage.MASTERED, enc.uniformStageOrNull());
        assertTrue(enc.isTitleUnlocked(Encyclopedia.Title.MALL_MASTER));
    }

    @Test
    public void excludedEnemiesPreserveSaveCompatibilityWithoutAffectingCounts() {
        Encyclopedia enc = new Encyclopedia();
        enc.deserialize("TSUCHINOKO:3:10;YETI:2:1;DOPAKID_MALE:1:0", "NONE");

        // 既存セーブの内部状態と再シリアライズ互換は維持される
        assertEquals(Encyclopedia.Stage.MASTERED, enc.stageOf(Enemy.Kind.TSUCHINOKO));
        assertEquals(10, enc.defeatsOf(Enemy.Kind.TSUCHINOKO));
        assertEquals(Encyclopedia.Stage.DEFEATED, enc.stageOf(Enemy.Kind.YETI));
        assertEquals(1, enc.defeatsOf(Enemy.Kind.YETI));
        String reserialized = enc.serializeEntries();
        assertTrue(reserialized.contains("TSUCHINOKO:3:10"));
        assertTrue(reserialized.contains("YETI:2:1"));

        // 一方で図鑑達成集計には含まれない（DOPAKID_MALE の 1 種目撃のみカウント）
        assertEquals(1, enc.seenCount());
        assertEquals(0, enc.defeatedCount());
        assertEquals(0, enc.masteredCount());
    }

    @Test
    public void rendererAndScreenUseActiveEnemyKindsForEncyclopedia() throws Exception {
        java.nio.file.Path root = java.nio.file.Paths.get("").toAbsolutePath();
        java.nio.file.Path rendererPath = root.resolve("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        if (!java.nio.file.Files.exists(rendererPath)) {
            rendererPath = root.resolve("src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        }
        String renderer = new String(java.nio.file.Files.readAllBytes(rendererPath), "UTF-8");
        int encStart = renderer.indexOf("void drawEncyclopedia(");
        assertTrue(encStart >= 0);
        int encEnd = renderer.indexOf("void draw", encStart + 10);
        String encBody = encEnd > encStart ? renderer.substring(encStart, encEnd) : renderer.substring(encStart);
        assertTrue("drawEncyclopedia must use Encyclopedia.activeEnemyKinds()",
                encBody.contains("Encyclopedia.activeEnemyKinds()"));
        assertFalse("drawEncyclopedia must not directly iterate Enemy.Kind.values()",
                encBody.contains("Enemy.Kind.values()"));

        java.nio.file.Path screenPath = rendererPath.getParent().resolve("MallScreen.java");
        String screen = new String(java.nio.file.Files.readAllBytes(screenPath), "UTF-8");
        int moveStart = screen.indexOf("private void moveEncyclopediaCursor(");
        assertTrue(moveStart >= 0);
        String moveBody = screen.substring(moveStart, moveStart + 350);
        assertTrue("moveEncyclopediaCursor must use Encyclopedia.activeEnemyKinds().length",
                moveBody.contains("Encyclopedia.activeEnemyKinds().length"));
    }

    @Test
    public void titleUnlockSnapshotIntoReusesBufferAndNewlyUnlockedReturnsEmptyList() {
        Encyclopedia enc = new Encyclopedia();
        boolean[] snap = enc.titleUnlockSnapshotInto(null);
        assertEquals(Encyclopedia.Title.values().length, snap.length);
        org.junit.Assert.assertSame(snap, enc.titleUnlockSnapshotInto(snap));

        // 短いバッファを渡された場合は新規確保して返す
        boolean[] grown = enc.titleUnlockSnapshotInto(new boolean[1]);
        assertEquals(Encyclopedia.Title.values().length, grown.length);
        org.junit.Assert.assertNotSame(snap, grown);

        // 新規解放がないときは Collections.emptyList() を返す（不要な ArrayList 確保なし）
        java.util.List<Encyclopedia.Title> none = enc.newlyUnlockedSince(snap);
        org.junit.Assert.assertSame(java.util.Collections.emptyList(), none);

        // 解放が発生したときは従来どおり差分のみを返す
        boolean[] before = enc.titleUnlockSnapshot();
        enc.titleStats().recordGoldGained(1, 100);
        java.util.List<Encyclopedia.Title> unlocked = enc.newlyUnlockedSince(before);
        assertEquals(enc.titleUnlockSnapshot().length, snap.length);
        org.junit.Assert.assertSame(snap, enc.titleUnlockSnapshotInto(snap));
        boolean[] expected = enc.titleUnlockSnapshot();
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], snap[i]);
        }
        assertTrue(unlocked != null);
    }
}
