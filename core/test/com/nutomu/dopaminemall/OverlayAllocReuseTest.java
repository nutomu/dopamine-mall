package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * オーバーレイ描画ループ内の毎フレームオブジェクト生成削減（Issue #491）の回帰テスト。
 */
public class OverlayAllocReuseTest {

    @Test
    public void fontWidthMeasurerCachesPerFontInstanceAndClearsOnDispose() {
        MallOverlayRenderer renderer = new MallOverlayRenderer(null, null, null, null);
        BitmapFont fontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont fontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        MallOverlayRenderer.TextWidthMeasurer mA1 = renderer.fontWidthMeasurer(fontA);
        MallOverlayRenderer.TextWidthMeasurer mA2 = renderer.fontWidthMeasurer(fontA);
        MallOverlayRenderer.TextWidthMeasurer mB1 = renderer.fontWidthMeasurer(fontB);
        MallOverlayRenderer.TextWidthMeasurer mB2 = renderer.fontWidthMeasurer(fontB);

        assertSame("同一BitmapFontは同じTextWidthMeasurerを再利用すること", mA1, mA2);
        assertSame("別フォントも自身のTextWidthMeasurerを再利用すること", mB1, mB2);
        assertNotSame("異なるBitmapFontには別のTextWidthMeasurerを返すこと", mA1, mB1);

        renderer.dispose();
        MallOverlayRenderer.TextWidthMeasurer mA3 = renderer.fontWidthMeasurer(fontA);
        assertNotSame("dispose()後はキャッシュがクリアされること", mA1, mA3);
    }

    @Test
    public void computeQuickActionLayoutReusesBufferAndMatchesFreshAllocation() {
        MallOverlayRenderer.QuickActionLayout buf = new MallOverlayRenderer.QuickActionLayout();
        float[] origSlotX = buf.slotX;
        float[] origSlotY = buf.slotY;
        float[] origSlotW = buf.slotW;
        float[] origSlotH = buf.slotH;

        float[][] centers = new float[][] {
            { 640f, 360f },
            { 900f, 512.5f },
            { 120f, 240f }
        };
        for (int i = 0; i < centers.length; i++) {
            float cx = centers[i][0];
            float cy = centers[i][1];
            MallOverlayRenderer.QuickActionLayout expected =
                    MallOverlayRenderer.computeQuickActionLayout(cx, cy);
            MallOverlayRenderer.QuickActionLayout actual =
                    MallOverlayRenderer.computeQuickActionLayout(cx, cy, buf);

            assertSame(buf, actual);
            assertSame(origSlotX, actual.slotX);
            assertSame(origSlotY, actual.slotY);
            assertSame(origSlotW, actual.slotW);
            assertSame(origSlotH, actual.slotH);

            assertEquals(expected.panelX, actual.panelX, 0.001f);
            assertEquals(expected.panelY, actual.panelY, 0.001f);
            assertEquals(expected.panelW, actual.panelW, 0.001f);
            assertEquals(expected.panelH, actual.panelH, 0.001f);
            assertEquals(expected.leftX, actual.leftX, 0.001f);
            assertEquals(expected.leftY, actual.leftY, 0.001f);
            assertEquals(expected.rightX, actual.rightX, 0.001f);
            assertEquals(expected.rightY, actual.rightY, 0.001f);
            assertEquals(expected.bottomX, actual.bottomX, 0.001f);
            assertEquals(expected.bottomY, actual.bottomY, 0.001f);
            assertEquals(expected.crossCx, actual.crossCx, 0.001f);
            assertEquals(expected.crossCy, actual.crossCy, 0.001f);
            assertArrayEquals(expected.slotX, actual.slotX, 0.001f);
            assertArrayEquals(expected.slotY, actual.slotY, 0.001f);
            assertArrayEquals(expected.slotW, actual.slotW, 0.001f);
            assertArrayEquals(expected.slotH, actual.slotH, 0.001f);
            assertEquals(expected.skillBoxX, actual.skillBoxX, 0.001f);
            assertEquals(expected.skillBoxY, actual.skillBoxY, 0.001f);
            assertEquals(expected.detailLeftX, actual.detailLeftX, 0.001f);
            assertEquals(expected.detailMidX, actual.detailMidX, 0.001f);
            assertEquals(expected.confirmCx, actual.confirmCx, 0.001f);
            assertEquals(expected.confirmCy, actual.confirmCy, 0.001f);
            assertEquals(expected.confirmR, actual.confirmR, 0.001f);
        }
    }

    @Test
    public void fillBeltIndicesMatchesBuildBeltIndicesAcrossEdgeCases() {
        int[] buf = new int[3];
        for (int size = 0; size <= 4; size++) {
            for (int sel = -1; sel <= 4; sel++) {
                MallOverlayRenderer.fillItemBeltIndices(size, sel, false, buf);
                assertArrayEquals(
                        MallOverlayRenderer.buildItemBeltIndices(size, sel, false), buf);
                MallOverlayRenderer.fillItemBeltIndices(size, sel, true, buf);
                assertArrayEquals(
                        MallOverlayRenderer.buildItemBeltIndices(size, sel, true), buf);

                MallOverlayRenderer.fillSkillBeltIndices(size, sel, false, buf);
                assertArrayEquals(
                        MallOverlayRenderer.buildSkillBeltIndices(size, sel, false), buf);
                MallOverlayRenderer.fillSkillBeltIndices(size, sel, true, buf);
                assertArrayEquals(
                        MallOverlayRenderer.buildSkillBeltIndices(size, sel, true), buf);
            }
        }
    }

    @Test
    public void fillItemsForSlotSelectedFromListAndCountKindMatchLegacyApi() {
        Item equipped = new Item(Item.Kind.FRYING_PAN, 0, 0);
        Item spareWeapon = new Item(Item.Kind.UMBRELLA, 0, 0);
        Item darts1 = new Item(Item.Kind.DARTS, 0, 0);
        darts1.count = 3;
        Item darts2 = new Item(Item.Kind.DARTS, 0, 0);
        darts2.count = 2;
        Item potion = new Item(Item.Kind.DRINK, 0, 0);
        Item gadget = new Item(Item.Kind.BUZZER, 0, 0);
        Item armor = new Item(Item.Kind.APRON, 0, 0);

        List<Item> inv = Arrays.asList(equipped, spareWeapon, darts1, darts2, potion, gadget, armor);
        List<Item> buf = new ArrayList<Item>();
        buf.add(armor); // 事前ゴミ要素が clear() されることも検証

        for (int slot = 0; slot < QuickActionSelector.SLOT_COUNT; slot++) {
            QuickActionSelector.fillItemsForSlot(slot, inv, equipped, buf);
            assertEquals(QuickActionSelector.itemsForSlot(slot, inv, equipped), buf);
        }

        // countKindInSlot が装備中武器除外・スタック合算・別カテゴリ0を正しく返すこと
        assertEquals(0, QuickActionSelector.countKindInSlot(
                QuickActionSelector.DIR_UP, Item.Kind.FRYING_PAN, inv, equipped));
        assertEquals(1, QuickActionSelector.countKindInSlot(
                QuickActionSelector.DIR_UP, Item.Kind.UMBRELLA, inv, equipped));
        assertEquals(5, QuickActionSelector.countKindInSlot(
                QuickActionSelector.DIR_RIGHT, Item.Kind.DARTS, inv, equipped));
        assertEquals(0, QuickActionSelector.countKindInSlot(
                QuickActionSelector.DIR_UP, Item.Kind.DARTS, inv, equipped));

        // selectedItemFromSlotList が selectedItem と一致すること
        QuickActionSelector selector = new QuickActionSelector();
        assertNull(selector.selectedItemFromSlotList(buf));
        selector.open();
        selector.onDirection(1, 0, inv, equipped);
        QuickActionSelector.fillItemsForSlot(QuickActionSelector.DIR_RIGHT, inv, equipped, buf);
        assertSame(selector.selectedItem(inv, equipped), selector.selectedItemFromSlotList(buf));
    }

    @Test
    public void mallOverlayRendererHasNoAnonymousTextWidthMeasurerAllocations() throws Exception {
        Path path = Paths.get("src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        if (!Files.exists(path)) {
            path = Paths.get("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        }
        String source = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        assertFalse("MallOverlayRenderer に無名 TextWidthMeasurer 生成が残っていないこと",
                source.contains("new TextWidthMeasurer()"));
    }

    @Test
    public void fitStatusLineCachesWidthPerSlotWithoutThrashing() {
        MallOverlayRenderer renderer = new MallOverlayRenderer(null, null, null, null);
        final int[] calls = new int[1];
        MallOverlayRenderer.TextWidthMeasurer measurer = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                calls[0]++;
                return text.length() * 10f;
            }
        };

        String line0 = "ABCDEFGH";
        String line1 = "12345678";
        float normalMaxW = 100f;
        float bottomMaxW = 82f;

        // 1フレーム目：異なる幅が交互に渡っても各スロットで計測される
        String f0 = renderer.fitStatusLine(0, line0, normalMaxW, measurer);
        String f1 = renderer.fitStatusLine(1, line1, bottomMaxW, measurer);
        assertEquals(line0, f0);
        assertEquals(line1, f1);
        int afterFirstFrame = calls[0];
        assertEquals(2, afterFirstFrame);

        // 2フレーム目：同じスロット・同じ幅なら交互呼び出しでも計測0回（キャッシュヒット）
        assertSame(f0, renderer.fitStatusLine(0, line0, normalMaxW, measurer));
        assertSame(f1, renderer.fitStatusLine(1, line1, bottomMaxW, measurer));
        assertEquals("2フレーム目は幅違いの交互呼び出しでも計測0回であること", afterFirstFrame, calls[0]);

        // スロット1の幅だけ変化した場合：スロット1のみ再計測され、スロット0はキャッシュヒット維持
        String f1Narrow = renderer.fitStatusLine(1, line1, 50f, measurer);
        assertFalse("狭い幅では省略されること", line1.equals(f1Narrow));
        int afterSlot1Change = calls[0];
        assertSame(f0, renderer.fitStatusLine(0, line0, normalMaxW, measurer));
        assertEquals("他スロットの幅変更でスロット0が破棄されないこと", afterSlot1Change, calls[0]);
    }

    @Test
    public void fitStatusLineInvalidatesCacheWhenFontReferenceChanges() {
        MallOverlayRenderer renderer = new MallOverlayRenderer(null, null, null, null);
        final int[] calls = new int[1];
        final float[] charWidth = new float[] { 10f };
        MallOverlayRenderer.TextWidthMeasurer measurer = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                calls[0]++;
                return text.length() * charWidth[0];
            }
        };

        Object fontA = new Object();
        Object fontB = new Object();
        String line = "ABCDEFGH";
        float maxW = 100f;

        // 1回目: fontA では 8 * 10 = 80 <= 100 でそのまま収まる
        String first = renderer.fitStatusLine(0, fontA, line, maxW, measurer);
        assertEquals(line, first);
        assertEquals(1, calls[0]);

        // 2回目: 同一 slot / fontA / raw / maxW はキャッシュヒット（再計測なし）
        assertSame(first, renderer.fitStatusLine(0, fontA, line, maxW, measurer));
        assertEquals("同一フォント参照では再計測されないこと", 1, calls[0]);

        // 別スロットも fontA で保持しておく
        String slot1 = renderer.fitStatusLine(1, fontA, line, maxW, measurer);
        assertEquals(line, slot1);
        int beforeReload = calls[0];

        // フォント参照が fontB に差し替わった場合（幅が広くなった想定）: 同一 raw / maxW でも再計測される
        charWidth[0] = 20f;
        String reloaded = renderer.fitStatusLine(0, fontB, line, maxW, measurer);
        assertTrue("フォント参照変化時は再計測されること", calls[0] > beforeReload);
        assertFalse("広いフォントでは省略結果へ更新されること", line.equals(reloaded));
        int afterReload = calls[0];

        // 差し替え後の静止フレーム（fontB 維持）ではキャッシュヒット
        assertSame(reloaded, renderer.fitStatusLine(0, fontB, line, maxW, measurer));
        assertEquals("差し替え後の同一フォント参照では再計測されないこと", afterReload, calls[0]);

        // 他スロット（slot 1）のキャッシュは fontA のまま影響を受けない
        assertSame(slot1, renderer.fitStatusLine(1, fontA, line, maxW, measurer));
        assertEquals("他スロットのフォント変化でスロット1が破棄されないこと", afterReload, calls[0]);
    }

    @Test
    public void inventoryRenderCacheReusesUnchangedRowsAndInvalidatesOnChangeOrLanguage() {
        MallOverlayRenderer.InventoryRenderCache cache = new MallOverlayRenderer.InventoryRenderCache();
        BitmapFont font = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        final int[] listCalls = new int[1];
        final int[] smallCalls = new int[1];
        MallOverlayRenderer.TextWidthMeasurer listM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                listCalls[0]++;
                return text.length() * 10f;
            }
        };
        MallOverlayRenderer.TextWidthMeasurer smallM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                smallCalls[0]++;
                return text.length() * 8f;
            }
        };

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            List<Item> inv = new ArrayList<Item>();
            Item bat = new Item(Item.Kind.BAT, 0, 0);
            Item drink = new Item(Item.Kind.DRINK, 0, 0);
            drink.count = 2;
            inv.add(bat);
            inv.add(drink);

            // 初回フレーム
            cache.updateLanguageAssets(Localization.getLanguage(), font, font, listM, smallM);
            String title1 = cache.titleText(2);
            cache.updateHp(50, 100, smallM);
            String sort1 = cache.sortHintText(240f, smallM);
            cache.updateRowBodies(inv, 200f, listM);
            String row0_1 = cache.rowBodies[0];
            String row1_1 = cache.rowBodies[1];
            int listAfter1 = listCalls[0];
            int smallAfter1 = smallCalls[0];

            // 2フレーム目（無変化）：再計測0回・同一参照再利用
            cache.updateLanguageAssets(Localization.getLanguage(), font, font, listM, smallM);
            assertSame(title1, cache.titleText(2));
            cache.updateHp(50, 100, smallM);
            assertSame(sort1, cache.sortHintText(240f, smallM));
            cache.updateRowBodies(inv, 200f, listM);
            assertSame(row0_1, cache.rowBodies[0]);
            assertSame(row1_1, cache.rowBodies[1]);
            assertEquals("静止フレームでは一覧幅計測0回", listAfter1, listCalls[0]);
            assertEquals("静止フレームでは小文字幅計測0回", smallAfter1, smallCalls[0]);

            // 行1の個数のみ変更：行1だけ更新され、行0は再利用
            drink.count = 3;
            cache.updateRowBodies(inv, 200f, listM);
            assertSame(row0_1, cache.rowBodies[0]);
            assertFalse("個数変化した行1は再計算されること", row1_1.equals(cache.rowBodies[1]));

            // 同一言語でも smallFont 参照が変わったら statusBadge / hp / sortHint を無効化
            BitmapFont reloadedSmallFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            int smallBeforeFontReload = smallCalls[0];
            cache.updateLanguageAssets(Localization.getLanguage(), font, reloadedSmallFont, listM, smallM);
            assertEquals("smallFont変更でstatusBadgeが再計測されること", smallBeforeFontReload + 1, smallCalls[0]);
            cache.updateHp(50, 100, smallM);
            assertEquals("smallFont変更後はHP不変でもhpWが再計測されること", smallBeforeFontReload + 2, smallCalls[0]);
            cache.sortHintText(240f, smallM);
            org.junit.Assert.assertTrue("smallFont変更後は幅不変でもsortHintが再計測されること", smallCalls[0] > smallBeforeFontReload + 2);

            // 言語切替：バッジ・装備タグ・行・タイトル・ソートヒントが無効化される
            Localization.setLanguage(Localization.Language.ENGLISH);
            int smallBeforeLang = smallCalls[0];
            cache.updateLanguageAssets(Localization.getLanguage(), font, reloadedSmallFont, listM, smallM);
            assertFalse("言語切替でstatusBadgeが再計測されること", smallBeforeLang == smallCalls[0]);
            cache.updateRowBodies(inv, 200f, listM);
            assertFalse("言語切替で行テキストが更新されること", row0_1.equals(cache.rowBodies[0]));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void resetQuickActionAnimStatePreventsStaleScrollAndBlinkOnReopen() {
        MallOverlayRenderer renderer = new MallOverlayRenderer(null, null, null, null);
        QuickActionSelector selector = new QuickActionSelector();
        List<Item> inv = new ArrayList<Item>();
        inv.add(new Item(Item.Kind.FRYING_PAN, 0, 0));
        inv.add(new Item(Item.Kind.DRINK, 0, 0));

        // 1回目オープン → DPスキル選択 → 切替でスクロール方向・タイマー・経過時間を進める
        selector.open();
        renderer.updateQuickActionAnimState(selector, 0.016f);
        selector.onCycleDpSkill(1);
        renderer.updateQuickActionAnimState(selector, 0.016f);
        selector.onCycleDpSkill(-1);
        renderer.updateQuickActionAnimState(selector, 0.016f);
        assertEquals(QuickActionSelector.Mode.DP_SKILL, renderer.quickPrevMode);
        assertFalse(renderer.quickSkillScrollDir == 0);
        assertFalse(renderer.quickAnimTime == 0f);

        // クローズ（または showPlayOverlays == false）時のリセット
        selector.cancel();
        renderer.resetQuickActionAnimState();
        assertEquals(QuickActionSelector.Mode.NONE, renderer.quickPrevMode);
        assertEquals(-1, renderer.quickPrevSlot);
        assertEquals(-1, renderer.quickPrevItemIndex);
        assertEquals(-1, renderer.quickPrevSkill);
        assertEquals(0f, renderer.quickAnimTime, 0.0001f);
        assertEquals(0f, renderer.quickItemScrollTimer, 0.0001f);
        assertEquals(0f, renderer.quickSkillScrollTimer, 0.0001f);
        assertEquals(0, renderer.quickSkillScrollDir);

        // 2回目オープン（別モード: ITEM）で帯スクロールタイマー誤発火なし・quickAnimTime == 0f
        selector.open();
        selector.onDirection(0, -1, inv, null);
        renderer.updateQuickActionAnimState(selector, 0.016f);
        assertEquals(QuickActionSelector.Mode.ITEM, renderer.quickPrevMode);
        assertEquals(0f, renderer.quickAnimTime, 0.0001f);
        assertEquals(0f, renderer.quickItemScrollTimer, 0.0001f);
        assertEquals(0f, renderer.quickSkillScrollTimer, 0.0001f);
        assertEquals(0, renderer.quickSkillScrollDir);
    }

    @Test
    public void inventoryDetailCacheReusesOnStaticFrameAndInvalidatesOnMutations() {
        MallOverlayRenderer.InventoryRenderCache cache = new MallOverlayRenderer.InventoryRenderCache();
        BitmapFont listFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        final int[] listCalls = new int[1];
        final int[] smallCalls = new int[1];
        final float[] charW = new float[] { 8f };
        MallOverlayRenderer.TextWidthMeasurer listM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                listCalls[0]++;
                return text.length() * 10f;
            }
        };
        MallOverlayRenderer.TextWidthMeasurer smallM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                smallCalls[0]++;
                return text.length() * charW[0];
            }
        };

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Item weapon = new Item(Item.Kind.BAT, 1, 0);
            weapon.effects.clear();
            weapon.effects.add(ItemEffect.crit(20));
            weapon.effects.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));

            float descMaxW = 600f;
            cache.updateLanguageAssets(Localization.getLanguage(), listFont, smallFontA, listM, smallM);
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            String base1 = cache.detailBaseLine;
            String eff0_1 = cache.detailEffectLines[0];
            String eff1_1 = cache.detailEffectLines[1];
            assertEquals(2, cache.detailEffectLineCount);
            int callsAfterFirst = smallCalls[0];
            assertTrue(callsAfterFirst > 0);

            // 静止フレーム：再計測0回・同一参照再利用
            cache.updateLanguageAssets(Localization.getLanguage(), listFont, smallFontA, listM, smallM);
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            assertEquals("静止フレームでは再計測0回であること", callsAfterFirst, smallCalls[0]);
            assertSame(base1, cache.detailBaseLine);
            assertSame(eff0_1, cache.detailEffectLines[0]);
            assertSame(eff1_1, cache.detailEffectLines[1]);

            // count のみ変更：詳細行未使用のためキャッシュヒット
            weapon.count = 5;
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            assertEquals("count変更のみでは詳細キャッシュが再計測されないこと", callsAfterFirst, smallCalls[0]);
            assertSame(base1, cache.detailBaseLine);

            // effects の要素差し替え（powerRarity変化・同一リスト参照）：無効化されて再計測
            weapon.effects.set(0, ItemEffect.crit(80));
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            assertTrue("effects要素変更で再計測されること", smallCalls[0] > callsAfterFirst);
            assertFalse("crit率変化が詳細行へ反映されること", eff0_1.equals(cache.detailEffectLines[0]));
            int callsAfterFxReplace = smallCalls[0];

            // effects の追加（4行以上）：3行目へ " / " 連結され、配列も拡張されて再計測
            weapon.effects.add(ItemEffect.attackUp(10));
            weapon.effects.add(ItemEffect.slayer(Enemy.Category.STAFF));
            weapon.effects.add(ItemEffect.crit(50));
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            assertTrue("effects追加で再計測されること", smallCalls[0] > callsAfterFxReplace);
            assertEquals(3, cache.detailEffectLineCount);
            assertTrue("4行以上は3行目に連結されること", cache.detailEffectLines[2].contains(" / "));
            int callsAfterFxAdd = smallCalls[0];

            // comboEffect 変更：無効化されて再計測
            weapon.comboEffect = ComboEffect.fromCustomization(weapon, new Item(Item.Kind.BAT, 0, 0));
            weapon.comboBonusPercent = 15;
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            assertTrue("comboEffect変更で再計測されること", smallCalls[0] > callsAfterFxAdd);
            int callsAfterCombo = smallCalls[0];

            // 同一言語でも smallFont 参照変化：無効化されて再計測
            charW[0] = 20f;
            cache.updateLanguageAssets(Localization.getLanguage(), listFont, smallFontB, listM, smallM);
            int beforeDetailAfterReload = smallCalls[0];
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            assertTrue("smallFont参照変化で詳細が再計測されること", smallCalls[0] > beforeDetailAfterReload);
            assertTrue(smallCalls[0] > callsAfterCombo);

            // 言語切替：無効化されて英語表記へ更新
            Localization.setLanguage(Localization.Language.ENGLISH);
            String baseJa = cache.detailBaseLine;
            cache.updateLanguageAssets(Localization.getLanguage(), listFont, smallFontB, listM, smallM);
            int beforeDetailAfterLang = smallCalls[0];
            cache.updateSelectedDetail(weapon, descMaxW, smallM);
            assertTrue("言語切替で詳細が再計測されること", smallCalls[0] > beforeDetailAfterLang);
            assertFalse("言語切替で基本行テキストが更新されること", baseJa.equals(cache.detailBaseLine));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void quickActionRenderCacheReusesOnStaticFrameAndInvalidatesOnMutations() {
        MallOverlayRenderer.QuickActionRenderCache cache = new MallOverlayRenderer.QuickActionRenderCache();
        BitmapFont titleFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont titleFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont headFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont headFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        final int[] titleCalls = new int[1];
        final int[] headCalls = new int[1];
        final int[] smallCalls = new int[1];
        final float[] titleCharW = new float[] { 12f };
        MallOverlayRenderer.TextWidthMeasurer titleM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                titleCalls[0]++;
                return text.length() * titleCharW[0];
            }
        };
        MallOverlayRenderer.TextWidthMeasurer headM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                headCalls[0]++;
                return text.length() * 10f;
            }
        };
        MallOverlayRenderer.TextWidthMeasurer smallM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                smallCalls[0]++;
                return text.length() * 8f;
            }
        };

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Item drink = new Item(Item.Kind.DRINK, 0, 0);
            Item pan = new Item(Item.Kind.FRYING_PAN, 2, 0);
            String hitAway = Localization.t("quick.dp.hit_and_away");

            // 初回フレーム
            cache.updateAssets(Localization.getLanguage(), titleFontA, headFontA, smallFontA);
            String slot0_1 = cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, headFontA, 160f, headM);
            String slot1_1 = cache.slotLabel(QuickActionSelector.DIR_UP, 1, pan, smallFontA, 180f, smallM);
            String skill1_1 = cache.skillLabel(1, QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, headFontA, 180f, headM);
            String empty1 = cache.emptyTitle(200f, titleM);
            cache.updateItemTitle(pan, titleFontA, headFontA, 220f, titleM, headM);
            assertSame("幅が収まる場合はtitleFont選択", titleFontA, cache.itemTitleFont);
            String itemTitle1 = cache.itemTitleText;
            String owned1 = cache.ownedText(2, true);
            cache.updateSkillTitle(QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, titleFontA, headFontA, 220f, titleM, headM);
            String cost1 = cache.skillCostText(20, true);
            String unsel1 = cache.unselectedTitle(220f, headM);

            int tAfter1 = titleCalls[0];
            int hAfter1 = headCalls[0];
            int sAfter1 = smallCalls[0];

            // 静止フレーム：全エントリ再計測0回・同一参照再利用
            cache.updateAssets(Localization.getLanguage(), titleFontA, headFontA, smallFontA);
            assertSame(slot0_1, cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, headFontA, 160f, headM));
            assertSame(slot1_1, cache.slotLabel(QuickActionSelector.DIR_UP, 1, pan, smallFontA, 180f, smallM));
            assertSame(skill1_1, cache.skillLabel(1, QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, headFontA, 180f, headM));
            assertSame(empty1, cache.emptyTitle(200f, titleM));
            cache.updateItemTitle(pan, titleFontA, headFontA, 220f, titleM, headM);
            assertSame(itemTitle1, cache.itemTitleText);
            assertSame(owned1, cache.ownedText(2, true));
            cache.updateSkillTitle(QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, titleFontA, headFontA, 220f, titleM, headM);
            assertSame(cost1, cache.skillCostText(20, true));
            assertSame(unsel1, cache.unselectedTitle(220f, headM));
            assertEquals("静止フレームでtitle再計測0回", tAfter1, titleCalls[0]);
            assertEquals("静止フレームでhead再計測0回", hAfter1, headCalls[0]);
            assertEquals("静止フレームでsmall再計測0回", sAfter1, smallCalls[0]);

            // 空スロット・空スキルクリアで古い文字列を残さない
            cache.clearSlotLabel(QuickActionSelector.DIR_UP, 1);
            cache.clearSkillLabel(1);
            assertEquals(null, cache.slotTexts[QuickActionSelector.DIR_UP * MallOverlayRenderer.QuickActionRenderCache.SLOT_BELT_LEN + 1]);
            assertEquals(null, cache.skillTexts[1]);

            // スロット帯のフォント・幅切替（UP/DOWN k=0 の選択↔非選択）で無効化
            int sBeforeSwitch = smallCalls[0];
            cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, smallFontA, 180f, smallM);
            assertTrue("k=0のフォント・幅切替で再計測されること", smallCalls[0] > sBeforeSwitch);

            // enhanceLevel 変更でスロット帯・下帯タイトル無効化
            int hBeforeEnh = headCalls[0];
            pan.enhanceLevel = 3;
            cache.slotLabel(QuickActionSelector.DIR_UP, 1, pan, headFontA, 180f, headM);
            assertTrue("enhanceLevel変更でスロット再計測", headCalls[0] > hBeforeEnh);

            // アイテムタイトルの幅超過による headFont フォールバック
            titleCharW[0] = 60f;
            cache.updateItemTitle(pan, titleFontA, headFontA, 120f, titleM, headM);
            assertSame("幅超過時はheadFontへフォールバック", headFontA, cache.itemTitleFont);

            // 所持数・使用可否変化で ownedText / skillCostText 無効化
            assertFalse(owned1.equals(cache.ownedText(3, true)));
            assertFalse(cache.ownedText(3, true).equals(cache.ownedText(3, false)));
            assertFalse(cost1.equals(cache.skillCostText(20, false)));

            // フォント参照差し替えで関連エントリ無効化
            cache.updateAssets(Localization.getLanguage(), titleFontB, headFontB, smallFontB);
            int hBeforeFontReload = headCalls[0];
            cache.slotLabel(QuickActionSelector.DIR_UP, 1, pan, headFontB, 180f, headM);
            assertTrue("headFont参照変化でスロット再計測", headCalls[0] > hBeforeFontReload);
            int tBeforeEmptyReload = titleCalls[0];
            cache.emptyTitle(200f, titleM);
            assertTrue("titleFont参照変化でemptyTitle再計測", titleCalls[0] > tBeforeEmptyReload);

            // 言語切替で無効化
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), titleFontB, headFontB, smallFontB);
            int hBeforeLang = headCalls[0];
            String unselEn = cache.unselectedTitle(220f, headM);
            assertTrue("言語切替でunselectedTitle再計測", headCalls[0] > hBeforeLang);
            assertFalse("言語切替で文言が切り替わること", unsel1.equals(unselEn));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void quickActionRenderCacheCachesGroupChipsAndFixedLabels() {
        MallOverlayRenderer.QuickActionRenderCache cache = new MallOverlayRenderer.QuickActionRenderCache();
        BitmapFont titleFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont headFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        final int[] smallCalls = new int[1];
        final float[] charW = new float[] { 8f };
        MallOverlayRenderer.TextWidthMeasurer smallM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                smallCalls[0]++;
                return text.length() * charW[0];
            }
        };

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            cache.updateAssets(Localization.getLanguage(), titleFont, headFont, smallFontA);
            cache.updateGroupChips(smallM);

            assertEquals("初回で4スロット分の幅計測", 4, smallCalls[0]);
            String[] jpGroupLabels = new String[QuickActionSelector.SLOT_COUNT];
            float[] jpChipW = new float[QuickActionSelector.SLOT_COUNT];
            for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
                jpGroupLabels[s] = cache.groupLabels[s];
                jpChipW[s] = cache.chipW[s];
                assertEquals(MallOverlayRenderer.quickActionSlotGroupLabel(s), jpGroupLabels[s]);
                assertEquals(jpGroupLabels[s].length() * 8f + 26f, jpChipW[s], 0.001f);
            }
            String jpAreaItem = cache.areaItemTitle;
            String jpAreaSkill = cache.areaSkillTitle;
            String jpSkill0 = cache.skillLabels[0];
            String jpSkill1 = cache.skillLabels[1];
            String jpSkillDesc0 = cache.skillDescs[0];
            String jpSkillDesc1 = cache.skillDescs[1];
            String jpCancel = cache.cancelLabel;
            String jpConfirm = cache.confirmLabel;
            assertEquals(Localization.t("quick.area.item"), jpAreaItem);
            assertEquals(Localization.t("quick.area.skill"), jpAreaSkill);
            assertEquals(Localization.t("quick.dp.hit_and_away"), jpSkill0);
            assertEquals(Localization.t("quick.dp.tackle"), jpSkill1);
            assertEquals(Localization.t("quick.dp.hit_and_away_desc"), jpSkillDesc0);
            assertEquals(Localization.t("quick.dp.tackle_desc"), jpSkillDesc1);
            assertEquals(Localization.t("quick.unselected.cancel"), jpCancel);
            assertEquals(Localization.t("quick.confirm"), jpConfirm);

            // 静止フレーム：再計測0回・参照再利用
            cache.updateAssets(Localization.getLanguage(), titleFont, headFont, smallFontA);
            cache.updateGroupChips(smallM);
            assertEquals("静止フレームで再計測0回", 4, smallCalls[0]);
            for (int s = 0; s < QuickActionSelector.SLOT_COUNT; s++) {
                assertSame(jpGroupLabels[s], cache.groupLabels[s]);
            }
            assertSame(jpAreaItem, cache.areaItemTitle);
            assertSame(jpConfirm, cache.confirmLabel);

            // smallFont差し替え：グループチップのみ再計測、固定ラベルは維持
            charW[0] = 10f;
            cache.updateAssets(Localization.getLanguage(), titleFont, headFont, smallFontB);
            cache.updateGroupChips(smallM);
            assertEquals("smallFont差し替えで4スロット再計測", 8, smallCalls[0]);
            assertEquals(jpGroupLabels[0].length() * 10f + 26f, cache.chipW[0], 0.001f);
            assertSame(jpAreaItem, cache.areaItemTitle);
            assertSame(jpCancel, cache.cancelLabel);

            // 言語切替：グループチップ・固定ラベルともに無効化＆更新
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), titleFont, headFont, smallFontB);
            cache.updateGroupChips(smallM);
            assertEquals("言語切替で4スロット再計測", 12, smallCalls[0]);
            assertEquals(MallOverlayRenderer.quickActionSlotGroupLabel(0), cache.groupLabels[0]);
            assertEquals(Localization.t("quick.area.item"), cache.areaItemTitle);
            assertEquals(Localization.t("quick.area.skill"), cache.areaSkillTitle);
            assertEquals(Localization.t("quick.dp.hit_and_away"), cache.skillLabels[0]);
            assertEquals(Localization.t("quick.dp.tackle"), cache.skillLabels[1]);
            assertEquals(Localization.t("quick.dp.hit_and_away_desc"), cache.skillDescs[0]);
            assertEquals(Localization.t("quick.dp.tackle_desc"), cache.skillDescs[1]);
            assertEquals(Localization.t("quick.unselected.cancel"), cache.cancelLabel);
            assertEquals(Localization.t("quick.confirm"), cache.confirmLabel);
            assertFalse("言語切替でareaItemTitleが変化", jpAreaItem.equals(cache.areaItemTitle));
            assertFalse("言語切替でconfirmLabelが変化", jpConfirm.equals(cache.confirmLabel));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void quickActionRenderCacheCachesLabelAndBadgeWidths() {
        MallOverlayRenderer.QuickActionRenderCache cache = new MallOverlayRenderer.QuickActionRenderCache();
        BitmapFont titleFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont headFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont headFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        final int[] headCalls = new int[1];
        final int[] smallCalls = new int[1];
        final float[] headCharW = new float[] { 10f };
        final float[] smallCharW = new float[] { 8f };
        MallOverlayRenderer.TextWidthMeasurer headM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                headCalls[0]++;
                return text.length() * headCharW[0];
            }
        };
        MallOverlayRenderer.TextWidthMeasurer smallM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                smallCalls[0]++;
                return text.length() * smallCharW[0];
            }
        };

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Item drink = new Item(Item.Kind.DRINK, 0, 0);
            String hitAway = Localization.t("quick.dp.hit_and_away");

            // 初回フレーム：バッジ幅 X/Y/A とスロット/スキル幅を計測
            cache.updateAssets(Localization.getLanguage(), titleFont, headFontA, smallFontA);
            cache.updateBadgeWidths(headM);
            assertEquals("初回でバッジ3件(X/Y/A)の幅計測", 3, headCalls[0]);
            assertEquals(10f, cache.badgeWidthX, 0.001f);
            assertEquals(10f, cache.badgeWidthY, 0.001f);
            assertEquals(10f, cache.badgeWidthA, 0.001f);

            String slotTxt = cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, headFontA, 200f, headM);
            assertEquals(slotTxt.length() * 10f, cache.slotLabelWidth(QuickActionSelector.DIR_UP, 0), 0.001f);
            String skillTxt = cache.skillLabel(1, QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, smallFontA, 200f, smallM);
            assertEquals(skillTxt.length() * 8f, cache.skillLabelWidth(1), 0.001f);

            int hAfter1 = headCalls[0];
            int sAfter1 = smallCalls[0];

            // 静止フレーム：バッジ幅・スロット幅・スキル幅とも再計測0回
            cache.updateAssets(Localization.getLanguage(), titleFont, headFontA, smallFontA);
            cache.updateBadgeWidths(headM);
            assertSame(slotTxt, cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, headFontA, 200f, headM));
            assertSame(skillTxt, cache.skillLabel(1, QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, smallFontA, 200f, smallM));
            assertEquals("静止フレームでhead再計測0回", hAfter1, headCalls[0]);
            assertEquals("静止フレームでsmall再計測0回", sAfter1, smallCalls[0]);

            // clearSlotLabel / clearSkillLabel で幅も 0f にリセットされること
            cache.clearSlotLabel(QuickActionSelector.DIR_UP, 0);
            cache.clearSkillLabel(1);
            assertEquals(0f, cache.slotLabelWidth(QuickActionSelector.DIR_UP, 0), 0.001f);
            assertEquals(0f, cache.skillLabelWidth(1), 0.001f);

            // 再登録
            cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, headFontA, 200f, headM);
            cache.skillLabel(1, QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, smallFontA, 200f, smallM);

            // headFont差し替え：バッジ幅とheadFontスロットが再計測され、smallFontスキルは維持されること
            headCharW[0] = 14f;
            int sBeforeHeadSwap = smallCalls[0];
            cache.updateAssets(Localization.getLanguage(), titleFont, headFontB, smallFontA);
            cache.updateBadgeWidths(headM);
            assertEquals(14f, cache.badgeWidthX, 0.001f);
            assertEquals(14f, cache.badgeWidthY, 0.001f);
            assertEquals(14f, cache.badgeWidthA, 0.001f);
            String slotTxt2 = cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, headFontB, 200f, headM);
            assertEquals(slotTxt2.length() * 14f, cache.slotLabelWidth(QuickActionSelector.DIR_UP, 0), 0.001f);
            assertEquals("headFont差し替えのみではsmall再計測0回", sBeforeHeadSwap, smallCalls[0]);

            // smallFont差し替え：smallFontスキル幅が再計測されること
            smallCharW[0] = 11f;
            cache.updateAssets(Localization.getLanguage(), titleFont, headFontB, smallFontB);
            String skillTxt2 = cache.skillLabel(1, QuickActionSelector.DP_SKILL_HIT_AND_AWAY, hitAway, smallFontB, 200f, smallM);
            assertEquals(skillTxt2.length() * 11f, cache.skillLabelWidth(1), 0.001f);

            // 言語切替：スロット/スキル幅はリセット＆再計測、バッジ幅(X/Y/A)は言語非依存で再計測0回
            int hBeforeLang = headCalls[0];
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), titleFont, headFontB, smallFontB);
            cache.updateBadgeWidths(headM);
            assertEquals("言語切替のみではバッジ幅再計測0回", hBeforeLang, headCalls[0]);
            String slotEn = cache.slotLabel(QuickActionSelector.DIR_UP, 0, drink, headFontB, 200f, headM);
            assertTrue("言語切替でスロット幅再計測", headCalls[0] > hBeforeLang);
            assertEquals(slotEn.length() * 14f, cache.slotLabelWidth(QuickActionSelector.DIR_UP, 0), 0.001f);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void encyclopediaRenderCacheReusesOnStaticFrameAndInvalidatesOnMutations() {
        MallOverlayRenderer.EncyclopediaRenderCache cache = new MallOverlayRenderer.EncyclopediaRenderCache();
        BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        final int[] hudCalls = new int[1];
        final int[] smallCalls = new int[1];
        MallOverlayRenderer.TextWidthMeasurer hudM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                hudCalls[0]++;
                return text.length() * 10f;
            }
        };
        MallOverlayRenderer.TextWidthMeasurer smallM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                smallCalls[0]++;
                return text.length() * 8f;
            }
        };

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            Encyclopedia enc = new Encyclopedia();
            Enemy.Kind kind = Encyclopedia.activeEnemyKinds()[0];
            enc.recordSeen(kind);

            // 初回フレーム
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updateTabs(hudM);
            String tab0_1 = cache.tabLabels[0];
            String enemyRow0_1 = cache.enemyRowText(0, kind, enc.stageOf(kind), 240f, hudM);
            cache.updateDetail(enc, kind, enc.stageOf(kind), 320f, hudFontA, smallFontA);
            List<String> detail1 = cache.detailLines;
            String badge1 = cache.badgeText(120f, smallM);
            String tName1 = cache.titleNameText(0, Encyclopedia.Title.NONE, 200f, hudM);
            String tEff1 = cache.titleEffectText(0, Encyclopedia.Title.NONE, 220f, smallM);
            String tCond1 = cache.titleCondText(0, Encyclopedia.Title.NONE, 260f, smallM);
            String sum1 = cache.summaryText(enc, 0);
            cache.updateNote(smallM);
            String note1 = cache.noteText;

            int hAfter1 = hudCalls[0];
            int sAfter1 = smallCalls[0];
            assertTrue(hAfter1 > 0);
            assertTrue(sAfter1 > 0);

            // 静止フレーム：全エントリ再計測0回・同一参照再利用
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updateTabs(hudM);
            assertSame(tab0_1, cache.tabLabels[0]);
            assertSame(enemyRow0_1, cache.enemyRowText(0, kind, enc.stageOf(kind), 240f, hudM));
            cache.updateDetail(enc, kind, enc.stageOf(kind), 320f, hudFontA, smallFontA);
            assertSame("静止フレームではdetailLinesリストが再生成されないこと", detail1, cache.detailLines);
            assertSame(badge1, cache.badgeText(120f, smallM));
            assertSame(tName1, cache.titleNameText(0, Encyclopedia.Title.NONE, 200f, hudM));
            assertSame(tEff1, cache.titleEffectText(0, Encyclopedia.Title.NONE, 220f, smallM));
            assertSame(tCond1, cache.titleCondText(0, Encyclopedia.Title.NONE, 260f, smallM));
            assertSame(sum1, cache.summaryText(enc, 0));
            cache.updateNote(smallM);
            assertSame(note1, cache.noteText);
            assertEquals("静止フレームでhud再計測0回", hAfter1, hudCalls[0]);
            assertEquals("静止フレームでsmall再計測0回", sAfter1, smallCalls[0]);

            // 討伐数・ステージ変化で敵詳細キャッシュ無効化
            enc.recordDefeat(kind, new java.util.Random(1L));
            cache.updateDetail(enc, kind, enc.stageOf(kind), 320f, hudFontA, smallFontA);
            assertNotSame("討伐・段階変化でdetailLinesが更新されること", detail1, cache.detailLines);
            List<String> detailDefeated = cache.detailLines;
            assertTrue("段階2以上は討伐数行を含むこと", detailDefeated.size() >= 5);

            // 列幅変化で該当セルだけ無効化
            int hBeforeW = hudCalls[0];
            cache.titleNameText(0, Encyclopedia.Title.NONE, 140f, hudM);
            assertTrue("幅変化で称号名が再計測されること", hudCalls[0] > hBeforeW);

            // 解放数変化でサマリー無効化
            String sum2 = cache.summaryText(enc, 3);
            assertFalse("解放数変化でサマリーが更新されること", sum1.equals(sum2));

            // smallFont 参照差し替えで smallFont 依存のみ無効化（タブ・敵詳細も更新）
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontB);
            int sBeforeSmallReload = smallCalls[0];
            cache.updateNote(smallM);
            cache.badgeText(120f, smallM);
            assertTrue("smallFont参照変化でnote/badgeが再計測されること", smallCalls[0] > sBeforeSmallReload);
            int hBeforeTabAfterSmall = hudCalls[0];
            cache.updateTabs(hudM);
            assertEquals("smallFontのみの変化でタブ幅は再計測されないこと", hBeforeTabAfterSmall, hudCalls[0]);

            // hudFont 参照差し替えで hudFont 依存（タブ・敵一覧・称号名・敵詳細）を無効化
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            int hBeforeHudReload = hudCalls[0];
            cache.updateTabs(hudM);
            cache.enemyRowText(0, kind, enc.stageOf(kind), 240f, hudM);
            cache.titleNameText(0, Encyclopedia.Title.NONE, 140f, hudM);
            assertTrue("hudFont参照変化でtab/enemy/titleNameが再計測されること", hudCalls[0] > hBeforeHudReload);
            cache.updateDetail(enc, kind, enc.stageOf(kind), 320f, hudFontB, smallFontB);
            assertNotSame("hudFont参照変化でdetailLinesも無効化されること", detailDefeated, cache.detailLines);

            // 言語切替で全項目無効化
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            cache.updateTabs(hudM);
            assertFalse("言語切替でタブ見出しが切り替わること", tab0_1.equals(cache.tabLabels[0]));
            cache.updateNote(smallM);
            assertFalse("言語切替でnoteが切り替わること", note1.equals(cache.noteText));
            String sumEn = cache.summaryText(enc, 3);
            assertFalse("言語切替でサマリーが切り替わること", sum2.equals(sumEn));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void statusBreakdownRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.StatusBreakdownRenderCache cache =
                    new MallOverlayRenderer.StatusBreakdownRenderCache();
            BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] calls = {0};
            MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
                calls[0]++;
                return s.length() * 8f;
            };

            Item weapon = new Item(Item.Kind.BAT, 0, 0);
            weapon.effects.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));
            Item armor = new Item(Item.Kind.APRON, 0, 0);
            GameRules.StatusBreakdown bd1 = GameRules.computeStatusBreakdown(
                    5, 4, 2, weapon, armor, 42.4f, null, null);

            // 初回フレーム
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updateConditionalLines(weapon, armor, 580f, smallM);
            cache.updateMeta(80, 100, 42.4f, smallM);
            cache.updateStats(bd1, weapon, armor, 580f, smallM);
            String condHint1 = cache.condHintText(580f, smallM);

            String atkBase1 = cache.atkBaseLine;
            String meta1 = cache.metaText;
            float metaW1 = cache.metaWidth;
            String[] condArr1 = cache.condLines;
            String cond0_1 = cache.condLines[0];
            int condCount1 = cache.condLineCount;
            int after1 = calls[0];
            assertTrue(after1 > 0);
            assertEquals("HP 80/100  DP 42%", meta1);
            assertTrue(metaW1 > 0f);
            assertTrue(condCount1 >= 1);

            // 静止フレーム：再計測0回・同一配列／文字列参照再利用
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updateConditionalLines(weapon, armor, 580f, smallM);
            cache.updateMeta(80, 100, 42.4f, smallM);
            cache.updateStats(bd1, weapon, armor, 580f, smallM);
            assertSame(condHint1, cache.condHintText(580f, smallM));
            assertSame(atkBase1, cache.atkBaseLine);
            assertSame(meta1, cache.metaText);
            assertSame(condArr1, cache.condLines);
            assertSame(cond0_1, cache.condLines[0]);
            assertEquals("静止フレームで再計測0回", after1, calls[0]);

            // 可変 List のまま weapon.effects を変更 → 要素比較で確実に無効化されること
            weapon.effects.add(ItemEffect.crit(50));
            int beforeEffects = calls[0];
            cache.updateConditionalLines(weapon, armor, 580f, smallM);
            assertTrue("effects変更でcondLinesが再計測されること", calls[0] > beforeEffects);
            assertEquals(condCount1 + 1, cache.condLineCount);

            // HP/DP 変化で meta と幅が無効化されること
            int beforeMeta = calls[0];
            cache.updateMeta(5, 100, 60.0f, smallM);
            assertTrue("meta変化で再計測されること", calls[0] > beforeMeta);
            assertEquals("HP 5/100  DP 60%", cache.metaText);
            assertTrue("meta幅が更新されること", Math.abs(metaW1 - cache.metaWidth) > 0.001f);

            // StatusBreakdown 数値変化で stats が無効化されること
            weapon.effects.add(ItemEffect.doubleAttack());
            GameRules.StatusBreakdown bd2 = GameRules.computeStatusBreakdown(
                    10, 4, 10, weapon, armor, 60.0f, null, null);
            int beforeStats = calls[0];
            cache.updateStats(bd2, weapon, armor, 580f, smallM);
            assertTrue("bd変化でstatsが再計測されること", calls[0] > beforeStats);
            assertFalse(atkBase1.equals(cache.atkBaseLine));
            assertFalse(cache.doubleAttackLine.isEmpty());

            // textMaxW 変化で無効化されること
            int beforeW = calls[0];
            cache.updateStats(bd2, weapon, armor, 300f, smallM);
            assertTrue("textMaxW変化でstatsが再計測されること", calls[0] > beforeW);

            // smallFont 参照変化で meta/stats/cond/condHint が無効化されること
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontB);
            int beforeSmall = calls[0];
            cache.updateMeta(75, 100, 60.0f, smallM);
            cache.updateConditionalLines(weapon, armor, 300f, smallM);
            cache.updateStats(bd2, weapon, armor, 300f, smallM);
            cache.condHintText(300f, smallM);
            assertTrue("smallFont参照変化で再計測されること", calls[0] > beforeSmall);

            // hudFont 参照変化で無効化されること
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            int beforeHud = calls[0];
            cache.updateStats(bd2, weapon, armor, 300f, smallM);
            assertTrue("hudFont参照変化でstatsが再計測されること", calls[0] > beforeHud);

            // 言語切替で全項目無効化されること
            Localization.setLanguage(Localization.Language.ENGLISH);
            String titleJa = cache.titleText;
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            assertFalse("言語切替でtitleが切り替わること", titleJa.equals(cache.titleText));
            int beforeLang = calls[0];
            cache.updateConditionalLines(weapon, armor, 300f, smallM);
            cache.updateStats(bd2, weapon, armor, 300f, smallM);
            assertTrue("言語切替で再計測されること", calls[0] > beforeLang);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void shopMenuRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.ShopMenuRenderCache cache =
                    new MallOverlayRenderer.ShopMenuRenderCache();
            BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] calls = {0};
            MallOverlayRenderer.TextWidthMeasurer hudM = s -> {
                calls[0]++;
                return s.length() * 9f;
            };

            List<ShopMenu.Entry> vending = ShopMenu.entriesFor(ShopMenu.Kind.VENDING);
            List<ShopMenu.Entry> foodCourt = ShopMenu.entriesFor(ShopMenu.Kind.FOOD_COURT);

            // 初回フレーム
            cache.updateAssets(Localization.getLanguage(), hudFontA);
            cache.updateHeader(500, 3);
            cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.NONE, vending, hudM);

            String title1 = cache.titleText;
            String header1 = cache.headerText;
            String row0_1 = cache.rowTexts[0];
            String priceText0_1 = cache.rowPriceTexts[0];
            int price0_1 = cache.rowPrices[0];
            float priceW0_1 = cache.rowPriceWidths[0];
            String[] rowArr1 = cache.rowTexts;
            int after1 = calls[0];
            assertEquals(vending.size(), cache.rowCount);
            assertEquals(vending.size(), after1);
            assertTrue(priceW0_1 > 0f);

            // 静止フレーム：再計測0回・同一参照再利用
            cache.updateAssets(Localization.getLanguage(), hudFontA);
            cache.updateHeader(500, 3);
            cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.NONE, vending, hudM);
            assertSame(title1, cache.titleText);
            assertSame(header1, cache.headerText);
            assertSame(rowArr1, cache.rowTexts);
            assertSame(row0_1, cache.rowTexts[0]);
            assertSame(priceText0_1, cache.rowPriceTexts[0]);
            assertEquals("静止フレームで価格幅再計測0回", after1, calls[0]);

            // 所持金・持ち物数のみ変化（購入後想定）：ヘッダーだけ更新し、行データ部は再計測0回
            cache.updateHeader(400, 4);
            cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.NONE, vending, hudM);
            assertFalse("所持金・持ち物数変化でヘッダーが更新されること", header1.equals(cache.headerText));
            assertSame(row0_1, cache.rowTexts[0]);
            assertEquals("ヘッダー更新のみで行データの再計測0回", after1, calls[0]);

            // floorEvent 変化（SALE）：タイトル（セール表記）と価格・価格幅が更新されること
            int beforeSale = calls[0];
            cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.SALE, vending, hudM);
            assertTrue("SALE切替で価格幅が再計測されること", calls[0] > beforeSale);
            assertFalse("SALE切替でタイトルが更新されること", title1.equals(cache.titleText));
            assertTrue("SALE価格が元価格以下であること", cache.rowPrices[0] <= price0_1);

            // kind 変化（VENDING -> FOOD_COURT）
            int beforeKind = calls[0];
            cache.updateContent(ShopMenu.Kind.FOOD_COURT, FloorEvent.NONE, foodCourt, hudM);
            assertEquals(foodCourt.size(), cache.rowCount);
            assertTrue("kind切替で再計測されること", calls[0] > beforeKind);
            assertFalse("kind切替でタイトルが変わること", title1.equals(cache.titleText));

            // entries 要素差し替え（同じ件数でも要素参照が違えば無効化）
            java.util.List<ShopMenu.Entry> swapped = new java.util.ArrayList<>(vending);
            if (swapped.size() >= 2) {
                ShopMenu.Entry first = swapped.get(0);
                swapped.set(0, swapped.get(1));
                swapped.set(1, first);
                cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.NONE, vending, hudM);
                String firstBeforeSwap = cache.rowTexts[0];
                int beforeSwap = calls[0];
                cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.NONE, swapped, hudM);
                assertTrue("entries要素差し替えで再計測されること", calls[0] > beforeSwap);
                assertFalse("entries要素差し替えで行テキストが更新されること",
                        firstBeforeSwap.equals(cache.rowTexts[0]));
            }

            // hudFont 参照変化でコンテンツ無効化
            cache.updateAssets(Localization.getLanguage(), hudFontB);
            int beforeFont = calls[0];
            cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.NONE, vending, hudM);
            assertTrue("hudFont参照変化で再計測されること", calls[0] > beforeFont);

            // 言語切替でヘッダー・タイトル・行テキスト・価格幅がすべて無効化
            Localization.setLanguage(Localization.Language.ENGLISH);
            String titleJa = cache.titleText;
            String headerJa = cache.headerText;
            cache.updateAssets(Localization.getLanguage(), hudFontB);
            cache.updateHeader(400, 4);
            int beforeLang = calls[0];
            cache.updateContent(ShopMenu.Kind.VENDING, FloorEvent.NONE, vending, hudM);
            assertTrue("言語切替で再計測されること", calls[0] > beforeLang);
            assertFalse("言語切替でタイトルが切り替わること", titleJa.equals(cache.titleText));
            assertFalse("言語切替でヘッダーが切り替わること", headerJa.equals(cache.headerText));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void customShopRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.CustomShopRenderCache cache =
                    new MallOverlayRenderer.CustomShopRenderCache();
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] calls = {0};
            MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
                calls[0]++;
                return s.length() * 8f;
            };

            // 初回フレーム：フローチャート＋バッジを計算
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateFlowchart(640f, "フライパン", "", null, null, smallM);
            cache.updateCustomizedBadge(smallM);

            String title0_1 = cache.stepTitles[0];
            String val0_1 = cache.stepVals[0];
            String val1_1 = cache.stepVals[1];
            String val2_1 = cache.stepVals[2];
            String badge1 = cache.badgeText;
            float titleW0_1 = cache.stepTitleWidths[0];
            float badgeW1 = cache.badgeTextWidth;
            int after1 = calls[0];
            assertEquals("-", val1_1);
            assertEquals("-", val2_1);
            assertTrue(titleW0_1 > 0f);
            assertTrue(badgeW1 > 0f);
            assertTrue(after1 > 0);

            // 静止フレーム：再計測0回・同一参照再利用（null / "" 表現揺れも正規化されて再計測0回）
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateFlowchart(640f, "フライパン", null, "", "", smallM);
            cache.updateCustomizedBadge(smallM);
            assertSame(title0_1, cache.stepTitles[0]);
            assertSame(val0_1, cache.stepVals[0]);
            assertSame(badge1, cache.badgeText);
            assertEquals("静止フレーム・null/空文字揺れで再計測0回", after1, calls[0]);

            // val1〜val4 変化：フローチャートだけ無効化され、バッジは再計測されない
            int beforeVal = calls[0];
            cache.updateFlowchart(640f, "フライパン", "ドリンク", "", "", smallM);
            assertTrue("val変化でフローチャートが再計測されること", calls[0] > beforeVal);
            assertEquals("ドリンク", cache.stepVals[1]);
            int afterVal = calls[0];
            cache.updateCustomizedBadge(smallM);
            assertSame(badge1, cache.badgeText);
            assertEquals("val変化でバッジは再計測0回", afterVal, calls[0]);

            // panelW 変化：フローチャートだけ無効化され、バッジは再計測されない
            int beforeW = calls[0];
            cache.updateFlowchart(420f, "フライパン", "ドリンク", "", "", smallM);
            assertTrue("panelW変化でフローチャートが再計測されること", calls[0] > beforeW);
            int afterW = calls[0];
            cache.updateCustomizedBadge(smallM);
            assertSame(badge1, cache.badgeText);
            assertEquals("panelW変化でバッジは再計測0回", afterW, calls[0]);

            // smallFont 参照変化：フローチャート＋バッジ両方が無効化される
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            int beforeFontFlow = calls[0];
            cache.updateFlowchart(420f, "フライパン", "ドリンク", "", "", smallM);
            assertTrue("smallFont参照変化でフローチャートが再計測されること", calls[0] > beforeFontFlow);
            int beforeFontBadge = calls[0];
            cache.updateCustomizedBadge(smallM);
            assertTrue("smallFont参照変化でバッジが再計測されること", calls[0] > beforeFontBadge);

            // 言語切替：フローチャート＋バッジ両方が無効化され、表示文言が切り替わる
            Localization.setLanguage(Localization.Language.ENGLISH);
            String titleJa = cache.stepTitles[0];
            String badgeJa = cache.badgeText;
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            int beforeLangFlow = calls[0];
            cache.updateFlowchart(420f, "フライパン", "ドリンク", "", "", smallM);
            assertTrue("言語切替でフローチャートが再計測されること", calls[0] > beforeLangFlow);
            assertFalse("言語切替でフローチャート見出しが切り替わること", titleJa.equals(cache.stepTitles[0]));
            int beforeLangBadge = calls[0];
            cache.updateCustomizedBadge(smallM);
            assertTrue("言語切替でバッジが再計測されること", calls[0] > beforeLangBadge);
            assertFalse("言語切替でバッジ文言が切り替わること", badgeJa.equals(cache.badgeText));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void customShopDetailBoxCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.CustomShopRenderCache cache =
                    new MallOverlayRenderer.CustomShopRenderCache();
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] calls = {0};
            MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
                calls[0]++;
                return s.length() * 8f;
            };

            Item weapon = new Item(Item.Kind.BAT, 1, 0);
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateDetailBox(640f, false, weapon, smallM);
            String prefix1 = cache.detailHeaderPrefix;
            String name1 = cache.detailName;
            String stats1 = cache.detailStatsLine;
            String fx1 = cache.detailEffectsLine;
            String combo1 = cache.detailComboLine;
            assertEquals("", cache.detailMetaLine);
            assertTrue(cache.detailHeaderPrefixWidth > 0f);
            int after1 = calls[0];
            assertTrue(after1 > 0);

            // 静止フレーム: 再計測0回・同一参照再利用
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateDetailBox(640f, false, weapon, smallM);
            assertSame(prefix1, cache.detailHeaderPrefix);
            assertSame(name1, cache.detailName);
            assertSame(stats1, cache.detailStatsLine);
            assertSame(fx1, cache.detailEffectsLine);
            assertSame(combo1, cache.detailComboLine);
            assertEquals("静止フレームで再計測0回", after1, calls[0]);

            // showLine5 切替: 無効化され5行目が生成される
            int beforeLine5 = calls[0];
            cache.updateDetailBox(640f, true, weapon, smallM);
            assertTrue("showLine5切替で再計測されること", calls[0] > beforeLine5);
            assertFalse("showLine5=true で5行目が生成されること", cache.detailMetaLine.isEmpty());

            // panelW 変更: 無効化されて再計測
            int beforeW = calls[0];
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertTrue("panelW変更で再計測されること", calls[0] > beforeW);

            // enhanceLevel 変更: 無効化されて再計測
            int beforeEnh = calls[0];
            weapon.enhanceLevel = 3;
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertTrue("enhanceLevel変更で再計測されること", calls[0] > beforeEnh);
            assertTrue(cache.detailStatsLine.contains("+3"));

            // effects 追加（同一 List 参照の in-place 変更）: スナップショット比較で無効化される
            int beforeFxAdd = calls[0];
            weapon.effects.add(ItemEffect.attackUp(10));
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertTrue("effects追加で再計測されること", calls[0] > beforeFxAdd);
            int afterFxAdd = calls[0];
            // 再び静止フレームなら再計測0回
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertEquals("effectsスナップショット一致で再計測0回", afterFxAdd, calls[0]);

            // effects の要素差し替え: スナップショット比較で無効化される
            weapon.effects.set(0, ItemEffect.crit(50));
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertTrue("effects要素差し替えで再計測されること", calls[0] > afterFxAdd);

            // comboEffect 変更: 無効化されて再計測
            int beforeCombo = calls[0];
            weapon.comboEffect = ComboEffect.fromCustomization(weapon, new Item(Item.Kind.BAT, 0, 0));
            weapon.comboBonusPercent = 15;
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertTrue("comboEffect変更で再計測されること", calls[0] > beforeCombo);

            // smallFont 参照変更: 無効化されて再計測
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            int beforeFont = calls[0];
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertTrue("smallFont参照変化で再計測されること", calls[0] > beforeFont);

            // 言語切替: 無効化されて表示文言が切り替わる
            String prefixJa = cache.detailHeaderPrefix;
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            int beforeLang = calls[0];
            cache.updateDetailBox(420f, true, weapon, smallM);
            assertTrue("言語切替で再計測されること", calls[0] > beforeLang);
            assertFalse("言語切替で1行目見出しが切り替わること", prefixJa.equals(cache.detailHeaderPrefix));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void customShopRepairCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.CustomShopRenderCache cache =
                    new MallOverlayRenderer.CustomShopRenderCache();
            BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] hudCalls = {0};
            final int[] smallCalls = {0};
            MallOverlayRenderer.TextWidthMeasurer hudM = s -> {
                hudCalls[0]++;
                return s.length() * 10f;
            };
            MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
                smallCalls[0]++;
                return s.length() * 8f;
            };

            Item weapon = new Item(Item.Kind.BAT, 1, 0);
            weapon.enhanceLevel = -2;
            List<Item> repairable = Arrays.asList(weapon);

            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateHudFont(hudFontA);
            cache.updateRepairPrefix(hudM);
            cache.updateRepairRows(640f, repairable, 0, repairable.size(), hudM);
            cache.updateRepairCost(150, 150, false, 500, weapon.enhanceLevel, hudM, smallM);

            String tag1 = cache.repairEquippedTag;
            String row1 = cache.repairRowTexts[0];
            String fee1 = cache.repairFeeStr;
            String note1 = cache.repairRestoreNote;
            String gold1 = cache.repairGoldStr;
            assertTrue(cache.repairPrefixW > 0f);
            assertTrue(cache.repairGoldWidth > 0f);
            assertTrue(row1.contains("-2"));
            int hudAfter1 = hudCalls[0];
            int smallAfter1 = smallCalls[0];
            assertTrue(hudAfter1 > 0);
            assertTrue(smallAfter1 > 0);

            // 静止フレーム: 再計測0回・同一参照再利用
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateHudFont(hudFontA);
            cache.updateRepairPrefix(hudM);
            cache.updateRepairRows(640f, repairable, 0, repairable.size(), hudM);
            cache.updateRepairCost(150, 150, false, 500, weapon.enhanceLevel, hudM, smallM);
            assertSame(tag1, cache.repairEquippedTag);
            assertSame(row1, cache.repairRowTexts[0]);
            assertSame(fee1, cache.repairFeeStr);
            assertSame(note1, cache.repairRestoreNote);
            assertSame(gold1, cache.repairGoldStr);
            assertEquals("静止フレームでhud再計測0回", hudAfter1, hudCalls[0]);
            assertEquals("静止フレームでsmall再計測0回", smallAfter1, smallCalls[0]);

            // enhanceLevel 変更: 行・補足テキストが無効化されて更新される
            weapon.enhanceLevel = -1;
            cache.updateRepairRows(640f, repairable, 0, repairable.size(), hudM);
            cache.updateRepairCost(150, 150, false, 500, weapon.enhanceLevel, hudM, smallM);
            assertTrue("enhanceLevel変更で行テキストが再計測されること", hudCalls[0] > hudAfter1);
            assertTrue(cache.repairRowTexts[0].contains("-1"));
            assertTrue(cache.repairRestoreNote.contains("-1"));

            // count 変更: 行が無効化される
            int hudBeforeCount = hudCalls[0];
            weapon.count = 2;
            cache.updateRepairRows(640f, repairable, 0, repairable.size(), hudM);
            assertTrue("count変更で行テキストが再計測されること", hudCalls[0] > hudBeforeCount);
            assertTrue(cache.repairRowTexts[0].contains("x2"));

            // customized 変更: maxBodyW が変わるため無効化される
            int hudBeforeCustom = hudCalls[0];
            weapon.comboEffect = ComboEffect.fromCustomization(weapon, new Item(Item.Kind.BAT, 0, 0));
            cache.updateRepairRows(640f, repairable, 0, repairable.size(), hudM);
            assertTrue("customized変化で行テキストが再計測されること", hudCalls[0] > hudBeforeCustom);

            // セール状態切替: fee 幅・定価文字列・打ち消し線幅が計測される
            int hudBeforeSale = hudCalls[0];
            int smallBeforeSale = smallCalls[0];
            cache.updateRepairCost(100, 200, true, 500, weapon.enhanceLevel, hudM, smallM);
            assertTrue("セール時にfee幅が計測されること", hudCalls[0] > hudBeforeSale);
            assertTrue("セール時に定価幅が計測されること", smallCalls[0] > smallBeforeSale);
            assertTrue(cache.repairFeeWidth > 0f);
            assertFalse(cache.repairRegText.isEmpty());
            assertTrue(cache.repairRegPriceWidth > 0f);

            // panelW 変更: 行が無効化される
            int hudBeforeW = hudCalls[0];
            cache.updateRepairRows(420f, repairable, 0, repairable.size(), hudM);
            assertTrue("panelW変更で行テキストが再計測されること", hudCalls[0] > hudBeforeW);

            // hudFont 参照変更: prefix・行・費用すべて無効化
            cache.updateHudFont(hudFontB);
            int hudBeforeFont = hudCalls[0];
            cache.updateRepairPrefix(hudM);
            cache.updateRepairRows(420f, repairable, 0, repairable.size(), hudM);
            cache.updateRepairCost(100, 200, true, 500, weapon.enhanceLevel, hudM, smallM);
            assertTrue("hudFont参照変化で再計測されること", hudCalls[0] > hudBeforeFont);

            // smallFont 参照変更: 費用部が再計測される
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            int smallBeforeFont = smallCalls[0];
            cache.updateRepairCost(100, 200, true, 500, weapon.enhanceLevel, hudM, smallM);
            assertTrue("smallFont参照変化で再計測されること", smallCalls[0] > smallBeforeFont);

            // 言語切替: 装備タグ・行・費用が更新される
            String noteJa = cache.repairRestoreNote;
            int hudBeforeLang = hudCalls[0];
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            cache.updateRepairPrefix(hudM);
            cache.updateRepairRows(420f, repairable, 0, repairable.size(), hudM);
            cache.updateRepairCost(100, 200, true, 500, weapon.enhanceLevel, hudM, smallM);
            assertTrue("言語切替でhud再計測されること", hudCalls[0] > hudBeforeLang);
            assertFalse("言語切替で補足文言が切り替わること", noteJa.equals(cache.repairRestoreNote));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void npcDepositRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.NpcDepositRenderCache cache =
                    new MallOverlayRenderer.NpcDepositRenderCache();
            BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] hudCalls = {0};
            final int[] smallCalls = {0};
            MallOverlayRenderer.TextWidthMeasurer hudM = s -> {
                hudCalls[0]++;
                return s.length() * 10f;
            };
            MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
                smallCalls[0]++;
                return s.length() * 8f;
            };

            Item weapon = new Item(Item.Kind.BAT, 1, 0);
            weapon.enhanceLevel = 1;
            List<Item> items = Arrays.asList(weapon);

            // 預けメニュー初回フレーム
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updateDepositHeader(DepositNpc.NpcKind.BLACKSMITH, 640f, smallM);
            cache.updateDepositNoGold(smallM);
            cache.updateDepositPrefix(hudM);
            cache.updateDepositFee(120, 200, true, hudM, smallM);
            cache.updateDepositRows(DepositNpc.NpcKind.BLACKSMITH, 640f, items, 0, items.size(), hudM);

            String row1 = cache.depositRowTexts[0];
            String fee1 = cache.depositFeeStr;
            String noGold1 = cache.depositNoGoldText;
            int hudAfterDep = hudCalls[0];
            int smallAfterDep = smallCalls[0];
            assertTrue(hudAfterDep > 0);
            assertTrue(smallAfterDep > 0);
            assertTrue(cache.depositFeeWidth > 0f);
            assertTrue(cache.depositRegPriceWidth > 0f);
            assertTrue(cache.depositNoGoldWidth > 0f);

            // 静止フレーム：再計測0回・同一参照再利用
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updateDepositHeader(DepositNpc.NpcKind.BLACKSMITH, 640f, smallM);
            cache.updateDepositNoGold(smallM);
            cache.updateDepositPrefix(hudM);
            cache.updateDepositFee(120, 200, true, hudM, smallM);
            cache.updateDepositRows(DepositNpc.NpcKind.BLACKSMITH, 640f, items, 0, items.size(), hudM);
            assertSame(row1, cache.depositRowTexts[0]);
            assertSame(fee1, cache.depositFeeStr);
            assertSame(noGold1, cache.depositNoGoldText);
            assertEquals("預けメニュー静止フレームでhud再計測0回", hudAfterDep, hudCalls[0]);
            assertEquals("預けメニュー静止フレームでsmall再計測0回", smallAfterDep, smallCalls[0]);

            // enhanceLevel 変更：行テキスト無効化（MAX_ENHANCED 等への elig 変化含む）
            int hudBeforeEnh = hudCalls[0];
            weapon.enhanceLevel = 3;
            cache.updateDepositRows(DepositNpc.NpcKind.BLACKSMITH, 640f, items, 0, items.size(), hudM);
            assertTrue("enhanceLevel変更で行テキストが再計測されること", hudCalls[0] > hudBeforeEnh);
            assertTrue(cache.depositRowTexts[0].contains("+3"));

            // count 変更：行テキスト無効化
            int hudBeforeCnt = hudCalls[0];
            weapon.count = 2;
            cache.updateDepositRows(DepositNpc.NpcKind.BLACKSMITH, 640f, items, 0, items.size(), hudM);
            assertTrue("count変更で行テキストが再計測されること", hudCalls[0] > hudBeforeCnt);
            assertTrue(cache.depositRowTexts[0].contains("x2"));

            // customized 変更：maxBodyW 変化で行テキスト無効化
            int hudBeforeCust = hudCalls[0];
            weapon.comboEffect = ComboEffect.fromCustomization(weapon, new Item(Item.Kind.BAT, 0, 0));
            cache.updateDepositRows(DepositNpc.NpcKind.BLACKSMITH, 640f, items, 0, items.size(), hudM);
            assertTrue("customized変化で行テキストが再計測されること", hudCalls[0] > hudBeforeCust);

            // kind / panelW 変更：ヘッダと行が無効化
            int smallBeforeKind = smallCalls[0];
            int hudBeforeKind = hudCalls[0];
            cache.updateDepositHeader(DepositNpc.NpcKind.TRADER, 500f, smallM);
            cache.updateDepositRows(DepositNpc.NpcKind.TRADER, 500f, items, 0, items.size(), hudM);
            assertTrue("kind/panelW変更でヘッダ再計測", smallCalls[0] > smallBeforeKind);
            assertTrue("kind/panelW変更で行再計測", hudCalls[0] > hudBeforeKind);

            // 費用変化：費用部のみ再計測
            int hudBeforeFee = hudCalls[0];
            int smallBeforeFee = smallCalls[0];
            cache.updateDepositFee(180, 180, false, hudM, smallM);
            assertEquals("通常費用時はhud計測0回", hudBeforeFee, hudCalls[0]);
            assertEquals("通常費用時はsmall計測0回", smallBeforeFee, smallCalls[0]);
            assertEquals(0f, cache.depositFeeWidth, 0.001f);

            // 受取メニュー初回フレーム
            Item dep = new Item(Item.Kind.BAT, 1, 0);
            Item res = new Item(Item.Kind.FRYING_PAN, 1, 0);
            List<Item.Kind> hist = Arrays.asList(Item.Kind.BAT, Item.Kind.FRYING_PAN);
            DepositNpc.DepositOrder order = new DepositNpc.DepositOrder(
                    DepositNpc.NpcKind.TRADER, dep, 3, 5, 100, res, hist);

            int hudBeforeClaim = hudCalls[0];
            int smallBeforeClaim = smallCalls[0];
            cache.updateClaimHeader(DepositNpc.NpcKind.TRADER, 640f, smallM);
            cache.updateClaimOrder(order, 640f, 320f, hudM);
            cache.updateClaimHold(ShopMenu.PurchaseStatus.INVENTORY_FULL, 640f, smallM);
            assertTrue(hudCalls[0] > hudBeforeClaim);
            assertTrue(smallCalls[0] > smallBeforeClaim);
            assertEquals(2, cache.claimHistoryCount);

            int hudAfterClaim = hudCalls[0];
            int smallAfterClaim = smallCalls[0];
            String depLine1 = cache.claimDepositedLine;
            String resLine1 = cache.claimResultLine;
            String holdMsg1 = cache.claimHoldMsg;

            // 受取メニュー静止フレーム：再計測0回
            cache.updateClaimHeader(DepositNpc.NpcKind.TRADER, 640f, smallM);
            cache.updateClaimOrder(order, 640f, 320f, hudM);
            cache.updateClaimHold(ShopMenu.PurchaseStatus.INVENTORY_FULL, 640f, smallM);
            assertSame(depLine1, cache.claimDepositedLine);
            assertSame(resLine1, cache.claimResultLine);
            assertSame(holdMsg1, cache.claimHoldMsg);
            assertEquals("受取メニュー静止フレームでhud再計測0回", hudAfterClaim, hudCalls[0]);
            assertEquals("受取メニュー静止フレームでsmall再計測0回", smallAfterClaim, smallCalls[0]);

            // depositedItem の可変属性変更：スナップショット比較で無効化
            int hudBeforeDepMut = hudCalls[0];
            dep.enhanceLevel = 2;
            cache.updateClaimOrder(order, 640f, 320f, hudM);
            assertTrue("depositedItem変更で受取メニュー再計測", hudCalls[0] > hudBeforeDepMut);
            assertTrue(cache.claimDepositedLine.contains("+2"));

            // effectiveFit 変化（INVENTORY_FULL -> MAX_CARRY）：警告枠のみ再計測
            int smallBeforeFit = smallCalls[0];
            cache.updateClaimHold(ShopMenu.PurchaseStatus.MAX_CARRY, 640f, smallM);
            assertTrue("effectiveFit変化で警告枠再計測", smallCalls[0] > smallBeforeFit);
            assertFalse("MAX_CARRYで警告文言が切り替わること", holdMsg1.equals(cache.claimHoldMsg));

            // フォント参照変化（hudFontB / smallFontB）
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            int hudBeforeFont = hudCalls[0];
            int smallBeforeFont = smallCalls[0];
            cache.updateDepositPrefix(hudM);
            cache.updateDepositRows(DepositNpc.NpcKind.TRADER, 500f, items, 0, items.size(), hudM);
            cache.updateClaimOrder(order, 640f, 320f, hudM);
            cache.updateDepositNoGold(smallM);
            cache.updateClaimHold(ShopMenu.PurchaseStatus.MAX_CARRY, 640f, smallM);
            assertTrue("hudFont参照変化で再計測されること", hudCalls[0] > hudBeforeFont);
            assertTrue("smallFont参照変化で再計測されること", smallCalls[0] > smallBeforeFont);

            // 言語切替で全キャッシュ無効化
            String titleJa = cache.claimTitle;
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            int hudBeforeLang = hudCalls[0];
            int smallBeforeLang = smallCalls[0];
            cache.updateDepositHeader(DepositNpc.NpcKind.TRADER, 500f, smallM);
            cache.updateDepositNoGold(smallM);
            cache.updateDepositPrefix(hudM);
            cache.updateDepositRows(DepositNpc.NpcKind.TRADER, 500f, items, 0, items.size(), hudM);
            cache.updateClaimHeader(DepositNpc.NpcKind.TRADER, 640f, smallM);
            cache.updateClaimOrder(order, 640f, 320f, hudM);
            cache.updateClaimHold(ShopMenu.PurchaseStatus.MAX_CARRY, 640f, smallM);
            assertTrue("言語切替でhud再計測", hudCalls[0] > hudBeforeLang);
            assertTrue("言語切替でsmall再計測", smallCalls[0] > smallBeforeLang);
            assertFalse("言語切替で受取タイトルが切り替わること", titleJa.equals(cache.claimTitle));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void startMenuCommonRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.StartMenuCommonRenderCache cache =
                    new MallOverlayRenderer.StartMenuCommonRenderCache();
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] calls = {0};
            MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
                calls[0]++;
                return s.length() * 8f;
            };

            // 1. タブバー: 初回計測・静止フレーム再計測0回
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateTabBar(smallM);
            String tab0Ja = cache.tabLabels[0];
            assertEquals("タブバー初回は [R1] + 7タブ = 8回計測", 8, calls[0]);
            assertTrue(cache.tabR1Width > 0f);
            assertTrue(cache.tabLabelWidths[0] > 0f);

            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateTabBar(smallM);
            assertSame(tab0Ja, cache.tabLabels[0]);
            assertEquals("タブバー静止フレームで再計測0回", 8, calls[0]);

            // 2. ログ履歴: 初回計測・静止フレーム0回・追加/スクロール/clear()検証
            MessageLog log = new MessageLog(3);
            log.add(1, "テストメッセージ1", 1f, 1f, 1f);
            log.add(2, "テストメッセージ2", 0.5f, 1f, 0.5f);
            int beforeLog = calls[0];
            cache.updateLog(log, log.size(), log.capacity(), 0, 500f, smallM);
            int afterLog = calls[0];
            assertTrue(afterLog > beforeLog);
            String logTitle1 = cache.logTitleText;
            String logRange1 = cache.logRangeText;
            String logTag0 = cache.logFloorTags[0];
            String logFit0 = cache.logFittedTexts[0];

            cache.updateLog(log, log.size(), log.capacity(), 0, 500f, smallM);
            assertSame(logTitle1, cache.logTitleText);
            assertSame(logRange1, cache.logRangeText);
            assertSame(logTag0, cache.logFloorTags[0]);
            assertSame(logFit0, cache.logFittedTexts[0]);
            assertEquals("ログ静止フレームで再計測0回", afterLog, calls[0]);

            // ログ追加（容量超過で押し出し: Entry参照変化）
            log.add(3, "テストメッセージ3", 1f, 0.5f, 0.5f);
            log.add(4, "テストメッセージ4", 1f, 1f, 0.5f);
            cache.updateLog(log, log.size(), log.capacity(), 0, 500f, smallM);
            assertTrue("ログ押し出しで再計測されること", calls[0] > afterLog);
            assertEquals("[2F]", cache.logFloorTags[0]);

            // clear() 時は古い Entry 参照を解放する
            log.clear();
            cache.updateLog(log, log.size(), log.capacity(), 0, 500f, smallM);
            assertNull("clear()後はEntry参照を保持しないこと", cache.logEntryRefs[0]);
            assertEquals("", cache.logRangeText);

            // 3. ヘルプ: タブ見出しと本文のキー分離検証
            int beforeHelp = calls[0];
            cache.updateHelpTabs(smallM);
            cache.updateHelpPage(0, smallM);
            cache.updateHelpBody(0, GamepadSettings.Layout.NINTENDO, 520f, smallM);
            int afterHelp = calls[0];
            assertTrue(afterHelp > beforeHelp);
            String helpTab0 = cache.helpTabLabels[0];
            String helpPage0 = cache.helpPageLabel;
            String helpHeading0 = cache.helpHeading;

            // 静止フレームで再計測0回
            cache.updateHelpTabs(smallM);
            cache.updateHelpPage(0, smallM);
            cache.updateHelpBody(0, GamepadSettings.Layout.NINTENDO, 520f, smallM);
            assertSame(helpTab0, cache.helpTabLabels[0]);
            assertSame(helpPage0, cache.helpPageLabel);
            assertSame(helpHeading0, cache.helpHeading);
            assertEquals("ヘルプ静止フレームで再計測0回", afterHelp, calls[0]);

            // null レイアウトは NINTENDO に正規化されるため再計測されない
            cache.updateHelpBody(0, null, 520f, smallM);
            assertEquals("nullとNINTENDOの往復で再計測0回", afterHelp, calls[0]);

            // セクション切替: page/body のみ更新され、tabLabels 参照は維持される
            cache.updateHelpTabs(smallM);
            cache.updateHelpPage(1, smallM);
            cache.updateHelpBody(1, GamepadSettings.Layout.XBOX, 520f, smallM);
            assertTrue("セクション切替で再計測されること", calls[0] > afterHelp);
            assertSame("タブ見出し配列はセクション切替で再計測されない", helpTab0, cache.helpTabLabels[0]);
            assertTrue(cache.helpPageLabel.contains("2 /"));

            // フォント参照変化で全キャッシュ無効化
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            int beforeFont = calls[0];
            cache.updateTabBar(smallM);
            cache.updateHelpTabs(smallM);
            cache.updateHelpPage(1, smallM);
            cache.updateHelpBody(1, GamepadSettings.Layout.XBOX, 520f, smallM);
            assertTrue("フォント参照変化で再計測されること", calls[0] > beforeFont);

            // 言語切替で文言が切り替わる
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            int beforeLang = calls[0];
            cache.updateTabBar(smallM);
            cache.updateLog(log, log.size(), log.capacity(), 0, 500f, smallM);
            cache.updateHelpTabs(smallM);
            cache.updateHelpBody(1, GamepadSettings.Layout.XBOX, 520f, smallM);
            assertTrue("言語切替で再計測されること", calls[0] > beforeLang);
            assertFalse("言語切替でタブ見出しが切り替わること", tab0Ja.equals(cache.tabLabels[0]));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void centerBannerRenderCacheReusesAndInvalidates() {
        MallOverlayRenderer.CenterBannerRenderCache cache =
                new MallOverlayRenderer.CenterBannerRenderCache();
        BitmapFont titleFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont titleFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont subFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont subFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        final int[] titleCalls = {0};
        final int[] subCalls = {0};
        MallOverlayRenderer.CenterTitleMeasurer titleM = (t, out) -> {
            titleCalls[0]++;
            out[0] = 24f;
            out[1] = t.length() * 14f;
        };
        MallOverlayRenderer.TextWidthMeasurer subM = s -> {
            subCalls[0]++;
            return s.length() * 9f;
        };

        // 初回計測
        cache.updateTitle(titleFontA, 1f, 1f, "1F", titleM);
        cache.updateSubtitle(subFontA, 1f, 1f, "エントランス", subM);
        assertEquals(1, titleCalls[0]);
        assertEquals(1, subCalls[0]);
        assertEquals(24f, cache.titleHeight, 0.001f);
        assertEquals(28f, cache.trackedTitleWidth, 0.001f);
        assertTrue(cache.subtitleWidth > 0f);

        // 静止フレーム: 再計測0回
        cache.updateTitle(titleFontA, 1f, 1f, "1F", titleM);
        cache.updateSubtitle(subFontA, 1f, 1f, "エントランス", subM);
        assertEquals(1, titleCalls[0]);
        assertEquals(1, subCalls[0]);

        // title のみ変化: title だけ再計測
        cache.updateTitle(titleFontA, 1f, 1f, "2F", titleM);
        cache.updateSubtitle(subFontA, 1f, 1f, "エントランス", subM);
        assertEquals(2, titleCalls[0]);
        assertEquals(1, subCalls[0]);

        // title スケール変化: title だけ再計測
        cache.updateTitle(titleFontA, 1.5f, 1f, "2F", titleM);
        assertEquals(3, titleCalls[0]);
        assertEquals(1, subCalls[0]);

        // subtitle の null / "" 正規化: 往復しても再計測0回
        cache.updateSubtitle(subFontA, 1f, 1f, null, subM);
        assertEquals(1, subCalls[0]);
        assertEquals(0f, cache.subtitleWidth, 0.001f);
        cache.updateSubtitle(subFontA, 1f, 1f, "", subM);
        assertEquals(1, subCalls[0]);

        // subtitle 文言・スケール・フォント参照変化
        cache.updateSubtitle(subFontA, 1f, 1f, "フードコート", subM);
        assertEquals(2, subCalls[0]);
        cache.updateSubtitle(subFontA, 1f, 1.25f, "フードコート", subM);
        assertEquals(3, subCalls[0]);
        cache.updateSubtitle(subFontB, 1f, 1.25f, "フードコート", subM);
        assertEquals(4, subCalls[0]);
        assertEquals("subtitle側の変更でtitleは再計測されない", 3, titleCalls[0]);

        // title フォント参照変化
        cache.updateTitle(titleFontB, 1.5f, 1f, "2F", titleM);
        assertEquals(4, titleCalls[0]);
        assertEquals(4, subCalls[0]);
    }

    @Test
    public void storyRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.StoryRenderCache cache =
                    new MallOverlayRenderer.StoryRenderCache();
            BitmapFont bodyFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont bodyFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont bannerFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont bannerFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

            final int[] pageCalls = {0};
            final int[] browseCalls = {0};
            final int[] wrapCalls = {0};
            MallOverlayRenderer.TextWidthMeasurer pageM = s -> {
                pageCalls[0]++;
                return s.length() * 8f;
            };
            MallOverlayRenderer.TextWidthMeasurer browseM = s -> {
                browseCalls[0]++;
                return s.length() * 9f;
            };
            MallOverlayRenderer.StoryBodyLayoutBuilder builder = (target, text, maxW) -> {
                wrapCalls[0]++;
                target.reset();
                target.colors.add(0);
                target.colors.add(com.badlogic.gdx.graphics.Color.toIntBits(0x1C, 0x1C, 0x22, 0xFF));
            };

            cache.updateAssets(Localization.getLanguage(), bodyFontA, bannerFontA);

            // ページ表示: 初回・静止・行変更
            cache.updatePage(0, 3, pageM);
            String page0 = cache.pageStr;
            assertEquals("1 / 3", page0);
            assertEquals(1, pageCalls[0]);
            cache.updatePage(0, 3, pageM);
            assertSame(page0, cache.pageStr);
            assertEquals(1, pageCalls[0]);
            cache.updatePage(1, 3, pageM);
            assertEquals("2 / 3", cache.pageStr);
            assertEquals(2, pageCalls[0]);

            // 閲覧インジケータ: 1フレーム内2重計測解消・null/""正規化・タイトル変化
            cache.updateBrowse("1 / 5  10F", browseM);
            assertEquals(2, browseCalls[0]);
            cache.updateBrowse("1 / 5  10F", browseM);
            assertEquals("静止フレームで閲覧インジケータ再計測0回", 2, browseCalls[0]);
            cache.updateBrowse("2 / 5  20F", browseM);
            assertEquals(4, browseCalls[0]);
            cache.updateBrowse(null, browseM);
            assertEquals(6, browseCalls[0]);
            cache.updateBrowse("", browseM);
            assertEquals("nullと空文字の往復で再計測0回", 6, browseCalls[0]);

            // 本文2スロット: 行送りクロスフェード時の再折り返し0回とアルファ更新
            MallOverlayRenderer.StoryRenderCache.BodySlot s0 =
                    cache.getOrBuildBodySlot("主人公", "一行目のテキスト", 400f, builder);
            assertEquals(1, wrapCalls[0]);
            // 静止フレーム
            assertSame(s0, cache.getOrBuildBodySlot("主人公", "一行目のテキスト", 400f, builder));
            assertEquals(1, wrapCalls[0]);

            // クロスフェード開始（前行: line0、現在行: line1）
            assertSame(s0, cache.getOrBuildBodySlot("主人公", "一行目のテキスト", 400f, builder));
            MallOverlayRenderer.StoryRenderCache.BodySlot s1 =
                    cache.getOrBuildBodySlot("ボス", "二行目のテキスト", 400f, builder);
            assertNotSame(s0, s1);
            assertEquals(2, wrapCalls[0]);

            // クロスフェード継続フレーム: 両方とも再折り返し0回
            assertSame(s0, cache.getOrBuildBodySlot("主人公", "一行目のテキスト", 400f, builder));
            assertSame(s1, cache.getOrBuildBodySlot("ボス", "二行目のテキスト", 400f, builder));
            assertEquals("クロスフェード継続フレームで再折り返し0回", 2, wrapCalls[0]);

            // アルファ更新: RGBを保ったまま a のみ更新される
            int origRgb = s1.layout.colors.get(1) & 0x00FFFFFF;
            MallOverlayRenderer.StoryRenderCache.applyAlpha(s1.layout, 0.35f);
            int updatedAbgr = s1.layout.colors.get(1);
            assertEquals("RGBビットが保持されること", origRgb, updatedAbgr & 0x00FFFFFF);
            assertEquals("Aビットが更新されること", (int) (0.35f * 255f), (updatedAbgr >>> 24) & 0xFF);

            // line1 → line2 クロスフェード: line1はそのまま再利用、line2のみ1回折り返し
            assertSame(s1, cache.getOrBuildBodySlot("ボス", "二行目のテキスト", 400f, builder));
            MallOverlayRenderer.StoryRenderCache.BodySlot s2 =
                    cache.getOrBuildBodySlot("主人公", "三行目のテキスト", 400f, builder);
            assertEquals(3, wrapCalls[0]);
            assertNotSame(s1, s2);

            // textW 変更で再折り返し
            cache.getOrBuildBodySlot("主人公", "三行目のテキスト", 320f, builder);
            assertEquals(4, wrapCalls[0]);

            // bannerFont のみ差し替え: browse だけ無効化され、page/body は維持される
            cache.updateAssets(Localization.getLanguage(), bodyFontA, bannerFontB);
            cache.updateBrowse("", browseM);
            assertEquals(8, browseCalls[0]);
            cache.updatePage(1, 3, pageM);
            assertEquals(2, pageCalls[0]);
            cache.getOrBuildBodySlot("主人公", "三行目のテキスト", 320f, builder);
            assertEquals(4, wrapCalls[0]);

            // bodyFont のみ差し替え: page/body だけ無効化され、browse は維持される
            cache.updateAssets(Localization.getLanguage(), bodyFontB, bannerFontB);
            cache.updateBrowse("", browseM);
            assertEquals(8, browseCalls[0]);
            cache.updatePage(1, 3, pageM);
            assertEquals(3, pageCalls[0]);
            cache.getOrBuildBodySlot("主人公", "三行目のテキスト", 320f, builder);
            assertEquals(5, wrapCalls[0]);

            // 言語切替で全項目無効化
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), bodyFontB, bannerFontB);
            cache.updatePage(1, 3, pageM);
            cache.updateBrowse("", browseM);
            cache.getOrBuildBodySlot("主人公", "三行目のテキスト", 320f, builder);
            assertEquals(4, pageCalls[0]);
            assertEquals(10, browseCalls[0]);
            assertEquals(6, wrapCalls[0]);

            // clearSlots() で参照解放・無効化
            cache.clearSlots();
            assertFalse(cache.currentSlot.valid);
            assertFalse(cache.prevSlot.valid);
            assertEquals("", cache.currentSlot.text);
            assertEquals("", cache.pageStr);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void customShopStepsAndConfirmCacheReuseAndInvalidateIndependently() {
        MallOverlayRenderer.CustomShopRenderCache cache = new MallOverlayRenderer.CustomShopRenderCache();
        BitmapFont headingFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont headingFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        final int[] headingCalls = new int[1];
        final int[] hudCalls = new int[1];
        final int[] smallCalls = new int[1];
        MallOverlayRenderer.TextWidthMeasurer headingM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                headingCalls[0]++;
                return text.length() * 14f;
            }
        };
        MallOverlayRenderer.TextWidthMeasurer hudM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                hudCalls[0]++;
                return text.length() * 10f;
            }
        };
        MallOverlayRenderer.TextWidthMeasurer smallM = new MallOverlayRenderer.TextWidthMeasurer() {
            @Override
            public float measure(String text) {
                smallCalls[0]++;
                return text.length() * 8f;
            }
        };

        Item baseItem = new Item(Item.Kind.BAT, 0, 0);
        Item matItemA = new Item(Item.Kind.APRON, 0, 0);
        Item matItemB = new Item(Item.Kind.FRYING_PAN, 0, 0);
        ComboEffect existingCombo = ComboEffect.fromCustomization(baseItem, matItemA);
        ComboEffect existingComboClone = ComboEffect.fromCustomization(baseItem, matItemA);
        ComboEffect candidateCombo = ComboEffect.fromCustomization(baseItem, matItemB);
        ItemEffect fx1 = ItemEffect.slayer(Enemy.Category.CUSTOMER);
        ItemEffect fx2 = ItemEffect.attackUp(20);
        List<CustomShop.EffectCandidate> cands = new ArrayList<CustomShop.EffectCandidate>();
        cands.add(new CustomShop.EffectCandidate(fx1, "バット", true));
        cands.add(new CustomShop.EffectCandidate(fx2, "フライパン", false));
        List<ItemEffect> selectedFx = Arrays.asList(fx1, fx2);

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateHudFont(hudFontA);
            cache.updateHeadingFont(headingFontA);

            // --- ステップ3: 合成効果選択 ---
            cache.updateComboStep(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    true, false, existingCombo, 16, candidateCombo, 18, hudM, smallM);
            assertEquals(2, cache.comboStepRadioCount);
            assertTrue(cache.comboStepHasEffect[0]);
            assertTrue(cache.comboStepHasEffect[1]);
            String comboBase0 = cache.comboStepBaseVal;
            String comboTitle0 = cache.comboStepTitles[0];
            int hudAfterCombo1 = hudCalls[0];
            int smallAfterCombo1 = smallCalls[0];

            // 静止フレーム（別インスタンスでも equals ならヒット）: 計測0回・同一参照
            cache.updateComboStep(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    true, false, existingComboClone, 16, candidateCombo, 18, hudM, smallM);
            assertSame(comboBase0, cache.comboStepBaseVal);
            assertSame(comboTitle0, cache.comboStepTitles[0]);
            assertEquals("ステップ3静止フレームでhud計測0回", hudAfterCombo1, hudCalls[0]);
            assertEquals("ステップ3静止フレームでsmall計測0回", smallAfterCombo1, smallCalls[0]);

            // replace 切替で再計算
            cache.updateComboStep(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    true, true, existingCombo, 16, candidateCombo, 18, hudM, smallM);
            assertTrue("replace切替で再計算されること", hudCalls[0] > hudAfterCombo1);

            // --- ステップ4: 付与効果選択（候補リストと選択状態の分離） ---
            int hudBeforeEff = hudCalls[0];
            int smallBeforeEff = smallCalls[0];
            cache.updateEffectsState(Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    true, true, existingCombo, candidateCombo, 2, 1, 2);
            cache.updateEffectsCandidates(520f, cands, hudM, smallM);
            String rowText0 = cache.effectsCandRowTexts[0];
            String rowDesc0 = cache.effectsCandRowDescs[0];
            String countText1 = cache.effectsCountText;
            String flowVal1 = cache.effectsFlowVal;
            int hudAfterEff1 = hudCalls[0];
            int smallAfterEff1 = smallCalls[0];
            assertTrue(hudAfterEff1 > hudBeforeEff);
            assertTrue(smallAfterEff1 > smallBeforeEff);

            // 選択件数のみ変更（チェック切替想定）: 候補リストは再計測0回
            cache.updateEffectsState(Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    true, true, existingCombo, candidateCombo, 2, 2, 2);
            cache.updateEffectsCandidates(520f, cands, hudM, smallM);
            assertFalse(countText1.equals(cache.effectsCountText));
            assertFalse(flowVal1.equals(cache.effectsFlowVal));
            assertSame(rowText0, cache.effectsCandRowTexts[0]);
            assertSame(rowDesc0, cache.effectsCandRowDescs[0]);
            assertEquals("選択件数変更で候補ラベル再計測0回", hudAfterEff1, hudCalls[0]);
            assertEquals("選択件数変更で候補説明再計測0回", smallAfterEff1, smallCalls[0]);

            // --- 確認画面: 6行テーブルと費用・所持金の分離 ---
            int hudBeforeConfirm = hudCalls[0];
            cache.updateConfirmRows(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    false, 2, 2, true, true, existingCombo, candidateCombo, selectedFx, hudM);
            cache.updateConfirmCost(400, 500, true, 1000, headingM, smallM);
            String confirmVal0 = cache.confirmValues[0];
            String confirmGold1 = cache.confirmGoldStr;
            int hudAfterConfirm1 = hudCalls[0];
            int headingAfterConfirm1 = headingCalls[0];
            int smallAfterConfirm1 = smallCalls[0];
            assertTrue(hudAfterConfirm1 > hudBeforeConfirm);
            assertEquals(1, headingAfterConfirm1);

            // playerGold のみ変更: 6行テーブル再計測0回、所持金のみ更新
            cache.updateConfirmRows(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    false, 2, 2, true, true, existingComboClone, candidateCombo, selectedFx, hudM);
            cache.updateConfirmCost(400, 500, true, 250, headingM, smallM);
            assertSame(confirmVal0, cache.confirmValues[0]);
            assertFalse(confirmGold1.equals(cache.confirmGoldStr));
            assertEquals("playerGold変更で6行再計測0回", hudAfterConfirm1, hudCalls[0]);
            assertTrue(smallCalls[0] > smallAfterConfirm1);

            // headingFont 差し替え: 費用のみ無効化され、6行は維持
            int headingBeforeSwap = headingCalls[0];
            cache.updateHeadingFont(headingFontB);
            cache.updateConfirmRows(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    false, 2, 2, true, true, existingComboClone, candidateCombo, selectedFx, hudM);
            cache.updateConfirmCost(400, 500, true, 250, headingM, smallM);
            assertEquals("headingFont差し替えで6行再計測0回", hudAfterConfirm1, hudCalls[0]);
            assertTrue("headingFont差し替えで費用再計測", headingCalls[0] > headingBeforeSwap);

            // hudFont 差し替え: 6行・コンボ・候補リストが無効化され、費用は維持
            int headingBeforeHudSwap = headingCalls[0];
            int hudBeforeHudSwap = hudCalls[0];
            cache.updateHudFont(hudFontB);
            cache.updateConfirmRows(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    false, 2, 2, true, true, existingComboClone, candidateCombo, selectedFx, hudM);
            cache.updateConfirmCost(400, 500, true, 250, headingM, smallM);
            assertTrue("hudFont差し替えで6行再計測", hudCalls[0] > hudBeforeHudSwap);
            assertEquals("hudFont差し替えで費用再計測0回", headingBeforeHudSwap, headingCalls[0]);

            // smallFont 差し替え: 費用・コンボ・候補説明が無効化
            int smallBeforeSmallSwap = smallCalls[0];
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            cache.updateConfirmCost(400, 500, true, 250, headingM, smallM);
            assertTrue("smallFont差し替えで費用再計測", smallCalls[0] > smallBeforeSmallSwap);

            // 言語切替: 全項目無効化
            int hudBeforeLang = hudCalls[0];
            int smallBeforeLang = smallCalls[0];
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            cache.updateConfirmRows(520f, Item.Kind.BAT, Item.Kind.FRYING_PAN,
                    false, 2, 2, true, true, existingComboClone, candidateCombo, selectedFx, hudM);
            cache.updateConfirmCost(400, 500, true, 250, headingM, smallM);
            assertTrue("言語切替で6行再計測", hudCalls[0] > hudBeforeLang);
            assertTrue("言語切替で費用再計測", smallCalls[0] > smallBeforeLang);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void customShopItemSelectFooterButtonAndEntryCacheReuseAndInvalidate() {
        MallOverlayRenderer.CustomShopRenderCache cache = new MallOverlayRenderer.CustomShopRenderCache();
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        final int[] smallCalls = {0};
        final int[] hudCalls = {0};
        MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
            smallCalls[0]++;
            return s.length() * 8f;
        };
        MallOverlayRenderer.TextWidthMeasurer hudM = s -> {
            hudCalls[0]++;
            return s.length() * 10f;
        };

        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            cache.updateAssets(Localization.getLanguage(), smallFontA);
            cache.updateHudFont(hudFontA);

            // --- 共通フッター ---
            String footer1 = cache.updateFooter("決定: Enter / 戻る: Esc", 300f, smallM);
            int smallAfterFooter1 = smallCalls[0];
            assertTrue(smallAfterFooter1 > 0);
            assertSame(footer1, cache.updateFooter("決定: Enter / 戻る: Esc", 300f, smallM));
            assertEquals("静止フレームでフッター再計測0回", smallAfterFooter1, smallCalls[0]);

            // --- ボタンラベル幅（単一スロット） ---
            float btnW1 = cache.updateButtonLabelWidth("修理する", hudM);
            int hudAfterBtn1 = hudCalls[0];
            assertEquals(1, hudAfterBtn1);
            assertEquals(btnW1, cache.updateButtonLabelWidth("修理する", hudM), 0.001f);
            assertEquals("静止フレームでボタン幅再計測0回", hudAfterBtn1, hudCalls[0]);
            cache.updateButtonLabelWidth("決定する", hudM);
            assertEquals("ラベル変更でボタン幅再計測", hudAfterBtn1 + 1, hudCalls[0]);

            // --- 入口画面固定ラベル ---
            cache.updateEntryLabels();
            String entryTitleJp = cache.entryTitleNormal;
            String entrySaleJp = cache.entryTitleSale;
            String entryOpt0Jp = cache.entryOptionLabels[0];
            assertEquals(DepositNpc.NpcKind.BLACKSMITH.label() + Localization.t("shop.sale_tag"), entrySaleJp);
            cache.updateEntryLabels();
            assertSame(entryTitleJp, cache.entryTitleNormal);
            assertSame(entryOpt0Jp, cache.entryOptionLabels[0]);

            // --- ステップ1/2固定ラベル・prefix・一覧行 ---
            cache.updateItemSelectLabels();
            String titleJp = cache.itemSelectTitle;
            String prompt1Jp = cache.itemSelectPromptStep1;
            cache.updateItemSelectPrefix(hudM);
            String equippedJp = cache.itemSelectEquippedTag;

            Item bat = new Item(Item.Kind.BAT, 1, 0);
            List<Item> singleList = new ArrayList<Item>();
            singleList.add(bat);
            cache.updateItemSelectRows(520f, false, -1, singleList, 0, 1, hudM);
            assertFalse("items.size()==1 の場合はベース選択不可", cache.itemSelectRowSelectable[0]);
            String rowSingle = cache.itemSelectRowTexts[0];
            int hudAfterSingle = hudCalls[0];

            // 静止フレーム: 再計測0回・同一参照
            cache.updateItemSelectPrefix(hudM);
            cache.updateItemSelectRows(520f, false, -1, singleList, 0, 1, hudM);
            assertSame(rowSingle, cache.itemSelectRowTexts[0]);
            assertEquals("静止フレームで行再計測0回", hudAfterSingle, hudCalls[0]);

            // items.size() が 1 → 2 に増えると selectable が true に更新される
            Item pan = new Item(Item.Kind.FRYING_PAN, 0, 0);
            List<Item> twoItems = new ArrayList<Item>();
            twoItems.add(bat);
            twoItems.add(pan);
            cache.updateItemSelectRows(520f, false, -1, twoItems, 0, 2, hudM);
            assertTrue("items.size()>=2 でベース選択可に更新", cache.itemSelectRowSelectable[0]);
            assertTrue("items.size()>=2 で2行目も選択可", cache.itemSelectRowSelectable[1]);
            int hudAfterTwo = hudCalls[0];
            assertTrue(hudAfterTwo > hudAfterSingle);

            // step2 で baseIdx==0 は選択不可（[元]タグ）
            cache.updateItemSelectRows(520f, true, 0, twoItems, 0, 2, hudM);
            assertFalse("step2のベース行は選択不可", cache.itemSelectRowSelectable[0]);
            assertTrue("step2の素材行は選択可", cache.itemSelectRowSelectable[1]);
            int hudAfterStep2 = hudCalls[0];
            assertTrue(hudAfterStep2 > hudAfterTwo);

            // enhanceLevel 変更で無効化
            bat.enhanceLevel = 2;
            cache.updateItemSelectRows(520f, true, 0, twoItems, 0, 2, hudM);
            int hudAfterEnh = hudCalls[0];
            assertTrue("enhanceLevel変更で行再計測", hudAfterEnh > hudAfterStep2);

            // smallFont 差し替え: フッターのみ再計測、ステップ1/2行とボタン幅は維持
            int smallBeforeSmallSwap = smallCalls[0];
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            cache.updateFooter("決定: Enter / 戻る: Esc", 300f, smallM);
            assertTrue("smallFont差し替えでフッター再計測", smallCalls[0] > smallBeforeSmallSwap);
            cache.updateButtonLabelWidth("決定する", hudM);
            cache.updateItemSelectRows(520f, true, 0, twoItems, 0, 2, hudM);
            assertEquals("smallFont差し替えでhud再計測0回", hudAfterEnh, hudCalls[0]);

            // hudFont 差し替え: prefix・行・ボタン幅が再計測、フッターは維持
            int smallAfterSmallSwap = smallCalls[0];
            cache.updateHudFont(hudFontB);
            cache.updateButtonLabelWidth("決定する", hudM);
            cache.updateItemSelectPrefix(hudM);
            cache.updateItemSelectRows(520f, true, 0, twoItems, 0, 2, hudM);
            assertTrue("hudFont差し替えでhud再計測", hudCalls[0] > hudAfterEnh);
            cache.updateFooter("決定: Enter / 戻る: Esc", 300f, smallM);
            assertEquals("hudFont差し替えでフッター再計測0回", smallAfterSmallSwap, smallCalls[0]);

            // 言語切替: 固定ラベル・prefix・行・フッター・ボタン幅がすべて無効化
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), smallFontB);
            cache.updateEntryLabels();
            cache.updateItemSelectLabels();
            cache.updateItemSelectPrefix(hudM);
            cache.updateItemSelectRows(520f, true, 0, twoItems, 0, 2, hudM);
            assertFalse("言語切替で入口タイトル変化", entryTitleJp.equals(cache.entryTitleNormal));
            assertFalse("言語切替で入口選択肢変化", entryOpt0Jp.equals(cache.entryOptionLabels[0]));
            assertFalse("言語切替でタイトル変化", titleJp.equals(cache.itemSelectTitle));
            assertFalse("言語切替でプロンプト変化", prompt1Jp.equals(cache.itemSelectPromptStep1));
            assertEquals("言語切替で装備タグ更新", Localization.t("npc.tag_equipped"), cache.itemSelectEquippedTag);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void startMenuPanelsRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.StartMenuPanelsRenderCache cache =
                    new MallOverlayRenderer.StartMenuPanelsRenderCache();
            BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] hudCalls = {0};
            final int[] smallCalls = {0};
            MallOverlayRenderer.TextWidthMeasurer hudM = s -> {
                hudCalls[0]++;
                return s.length() * 10f;
            };
            MallOverlayRenderer.TextWidthMeasurer smallM = s -> {
                smallCalls[0]++;
                return s.length() * 8f;
            };

            // 初回フレーム: 全3画面をキャッシュ構築
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updatePauseStatic(hudM);
            cache.updatePauseStatus(3, 65.2f, 500, smallM);
            cache.updateSkillsStatic();
            cache.updateSkillsDpHeader(25.4f, smallM);
            cache.updateSkillsStatusRow(0, 0, 20, smallM);
            cache.updateSkillsStatusRow(1, 2, 30, smallM);
            cache.updateSettingsLabels();
            cache.updateSettingsValues(GamepadSettings.Layout.NINTENDO, false, false, true, false, hudM);

            int hudAfterInit = hudCalls[0];
            int smallAfterInit = smallCalls[0];
            assertEquals(2, hudAfterInit - 5); // pauseTitle + pauseConfirmTitle + settings 5行
            assertEquals(4, smallAfterInit);   // pauseStatus + skillsDpHeader + skillsRow x2
            assertTrue(cache.pauseTitleWidth > 0f);
            assertTrue(cache.pauseConfirmTitleWidth > 0f);
            assertTrue(cache.pauseStatusWidth > 0f);
            assertTrue(cache.skillsDpHeaderWidth > 0f);
            assertTrue(cache.skillsRightWidths[0] > 0f);
            assertTrue(cache.skillsRightWidths[1] > 0f);
            assertEquals(2, cache.pauseConfirmLinesWithSave.length);
            assertEquals(2, cache.pauseConfirmLinesNoSave.length);
            assertFalse(cache.pauseHint.isEmpty());
            assertFalse(cache.pauseConfirmHint.isEmpty());
            assertFalse(cache.skillsTitle.isEmpty());
            assertFalse(cache.skillsHint.isEmpty());
            assertFalse(cache.settingsTitle.isEmpty());
            assertFalse(cache.settingsHint.isEmpty());
            assertFalse(cache.settingsReducedEffectsDesc.isEmpty());
            assertFalse(cache.settingsLayoutXboxDesc.isEmpty());
            assertFalse(cache.settingsLayoutNintendoDesc.isEmpty());

            String pauseRow0 = cache.pauseRows[0];
            String pauseStatus1 = cache.pauseStatusLine;
            String skillsName0 = cache.skillsNames[0];
            String skillsDp1 = cache.skillsDpHeader;
            String skillsRight0 = cache.skillsRightTexts[0];
            String skillsRight1 = cache.skillsRightTexts[1];
            String settingsLabel0 = cache.settingsLabels[0];
            String settingsVal0 = cache.settingsValTexts[0];

            // 静止フレーム（playTimeSeconds の小数変化のみ含む）: 再計測0回・同一参照再利用
            cache.updateAssets(Localization.getLanguage(), hudFontA, smallFontA);
            cache.updatePauseStatic(hudM);
            cache.updatePauseStatus(3, 65.9f, 500, smallM);
            cache.updateSkillsStatic();
            cache.updateSkillsDpHeader(25.1f, smallM);
            cache.updateSkillsStatusRow(0, 0, 20, smallM);
            cache.updateSkillsStatusRow(1, 2, 30, smallM);
            cache.updateSettingsLabels();
            cache.updateSettingsValues(GamepadSettings.Layout.NINTENDO, false, false, true, false, hudM);

            assertEquals("静止フレームでhud再計測0回", hudAfterInit, hudCalls[0]);
            assertEquals("静止フレームでsmall再計測0回", smallAfterInit, smallCalls[0]);
            assertSame(pauseRow0, cache.pauseRows[0]);
            assertSame(pauseStatus1, cache.pauseStatusLine);
            assertSame(skillsName0, cache.skillsNames[0]);
            assertSame(skillsDp1, cache.skillsDpHeader);
            assertSame(skillsRight0, cache.skillsRightTexts[0]);
            assertSame(skillsRight1, cache.skillsRightTexts[1]);
            assertSame(settingsLabel0, cache.settingsLabels[0]);
            assertSame(settingsVal0, cache.settingsValTexts[0]);

            // Pause: 秒の整数繰り上がりでステータス行のみ再計測
            cache.updatePauseStatus(3, 66.0f, 500, smallM);
            assertEquals("秒繰り上がりでステータス行のみ再計測", smallAfterInit + 1, smallCalls[0]);
            assertFalse(pauseStatus1.equals(cache.pauseStatusLine));

            // Skills: row0 の状態のみ変更（usable -> need_dp）で row0 のみ再計測、row1 は維持
            int smallBeforeSkillRow = smallCalls[0];
            cache.updateSkillsStatusRow(0, 1, 20, smallM);
            cache.updateSkillsStatusRow(1, 2, 30, smallM);
            assertEquals("row0状態変化で1回のみ再計測", smallBeforeSkillRow + 1, smallCalls[0]);
            assertFalse(skillsRight0.equals(cache.skillsRightTexts[0]));
            assertSame(skillsRight1, cache.skillsRightTexts[1]);

            // Skills: row1 のコスト変更で row1 のみ再計測
            int smallBeforeCost = smallCalls[0];
            cache.updateSkillsStatusRow(0, 1, 20, smallM);
            cache.updateSkillsStatusRow(1, 2, 45, smallM);
            assertEquals("row1コスト変化で1回のみ再計測", smallBeforeCost + 1, smallCalls[0]);
            assertTrue(cache.skillsRightTexts[1].contains("45"));

            // Settings: 設定値変更で settingsValTexts のみ再計測
            int hudBeforeSet = hudCalls[0];
            cache.updateSettingsValues(GamepadSettings.Layout.XBOX, false, false, true, false, hudM);
            assertEquals("設定値変更で5行のみ再計測", hudBeforeSet + 5, hudCalls[0]);
            assertFalse(settingsVal0.equals(cache.settingsValTexts[0]));

            // hudFont 差し替え: pauseStatic と settingsValues が再計測、smallFont 側は0回
            int hudBeforeHudSwap = hudCalls[0];
            int smallBeforeHudSwap = smallCalls[0];
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontA);
            cache.updatePauseStatic(hudM);
            cache.updatePauseStatus(3, 66.0f, 500, smallM);
            cache.updateSkillsDpHeader(25.1f, smallM);
            cache.updateSkillsStatusRow(0, 1, 20, smallM);
            cache.updateSkillsStatusRow(1, 2, 45, smallM);
            cache.updateSettingsValues(GamepadSettings.Layout.XBOX, false, false, true, false, hudM);
            assertEquals("hudFont差し替えでpauseStatic+settingsValues再計測", hudBeforeHudSwap + 7, hudCalls[0]);
            assertEquals("hudFont差し替えでsmallFont側再計測0回", smallBeforeHudSwap, smallCalls[0]);

            // smallFont 差し替え: pauseStatus・skillsDpHeader・skillsRows が再計測、hudFont 側は0回
            int hudBeforeSmallSwap = hudCalls[0];
            int smallBeforeSmallSwap = smallCalls[0];
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            cache.updatePauseStatic(hudM);
            cache.updatePauseStatus(3, 66.0f, 500, smallM);
            cache.updateSkillsDpHeader(25.1f, smallM);
            cache.updateSkillsStatusRow(0, 1, 20, smallM);
            cache.updateSkillsStatusRow(1, 2, 45, smallM);
            cache.updateSettingsValues(GamepadSettings.Layout.XBOX, false, false, true, false, hudM);
            assertEquals("smallFont差し替えでhudFont側再計測0回", hudBeforeSmallSwap, hudCalls[0]);
            assertEquals("smallFont差し替えでsmallFont側再計測4回", smallBeforeSmallSwap + 4, smallCalls[0]);

            // 言語切替: 全セクション無効化・英語切替
            String pauseTitleJa = cache.pauseTitle;
            String settingsLabelJa = cache.settingsLabels[0];
            int hudBeforeLang = hudCalls[0];
            int smallBeforeLang = smallCalls[0];
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), hudFontB, smallFontB);
            cache.updatePauseStatic(hudM);
            cache.updatePauseStatus(3, 66.0f, 500, smallM);
            cache.updateSkillsStatic();
            cache.updateSkillsDpHeader(25.1f, smallM);
            cache.updateSkillsStatusRow(0, 1, 20, smallM);
            cache.updateSkillsStatusRow(1, 2, 45, smallM);
            cache.updateSettingsLabels();
            cache.updateSettingsValues(GamepadSettings.Layout.XBOX, false, false, false, false, hudM);
            assertEquals("言語切替でhud再計測7回", hudBeforeLang + 7, hudCalls[0]);
            assertEquals("言語切替でsmall再計測4回", smallBeforeLang + 4, smallCalls[0]);
            assertFalse("言語切替でpauseTitleが変わること", pauseTitleJa.equals(cache.pauseTitle));
            assertFalse("言語切替でsettingsLabelsが変わること", settingsLabelJa.equals(cache.settingsLabels[0]));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void gameOverRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.GameOverRenderCache cache =
                    new MallOverlayRenderer.GameOverRenderCache();
            BitmapFont titleFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont titleFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont labelFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont labelFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

            final int[] titleCalls = {0};
            final int[] labelCalls = {0};
            final int[] hudCalls = {0};
            MallOverlayRenderer.CenterTitleMeasurer titleM = (t, out) -> {
                titleCalls[0]++;
                out[0] = 48f;
                out[1] = t.length() * 20f;
            };
            MallOverlayRenderer.TextWidthMeasurer labelM = s -> {
                labelCalls[0]++;
                return s.length() * 8f;
            };
            MallOverlayRenderer.TextWidthMeasurer hudM = s -> {
                hudCalls[0]++;
                return s.length() * 10f;
            };

            RunRecord rec = new RunRecord();
            rec.recordItemAcquired(Item.Kind.ONIGIRI);

            // 初回フレーム
            cache.updateAssets(Localization.getLanguage(),
                    titleFontA, 1f, 1f, hudFontA, 1f, 1f, labelFontA, 1f, 1f);
            cache.updateTitle(titleM);
            cache.updateStatsLabels(labelM);
            cache.updateStatsValues(5, 120, 14, 3500, hudM);
            cache.updateGained(rec, hudM, hudM);
            cache.updatePrompt(hudM);

            assertEquals(1, titleCalls[0]);
            assertEquals(4, labelCalls[0]);
            assertTrue(hudCalls[0] >= 8);
            assertEquals(1, cache.gainedRowCount);

            String title1 = cache.titleText;
            String val0_1 = cache.statValues[0];
            String gainedPrefix0_1 = cache.gainedPrefixes[0];
            String prompt1 = cache.promptText;
            int tAfter1 = titleCalls[0];
            int lAfter1 = labelCalls[0];
            int hAfter1 = hudCalls[0];

            // 静止フレーム（再計測0回・同一参照再利用）
            cache.updateAssets(Localization.getLanguage(),
                    titleFontA, 1f, 1f, hudFontA, 1f, 1f, labelFontA, 1f, 1f);
            cache.updateTitle(titleM);
            cache.updateStatsLabels(labelM);
            cache.updateStatsValues(5, 120, 14, 3500, hudM);
            cache.updateGained(rec, hudM, hudM);
            cache.updatePrompt(hudM);
            assertEquals("静止フレームでtitle再計測0回", tAfter1, titleCalls[0]);
            assertEquals("静止フレームでlabel再計測0回", lAfter1, labelCalls[0]);
            assertEquals("静止フレームでhud再計測0回", hAfter1, hudCalls[0]);
            assertSame(title1, cache.titleText);
            assertSame(val0_1, cache.statValues[0]);
            assertSame(gainedPrefix0_1, cache.gainedPrefixes[0]);
            assertSame(prompt1, cache.promptText);

            // 同一 RunRecord インスタンスのままリスト更新 → 内容スナップショット比較で無効化
            int hBeforeRec = hudCalls[0];
            rec.recordEnemyDefeat(Enemy.Kind.MANAGER, true, true);
            cache.updateGained(rec, hudM, hudM);
            assertTrue("RunRecord更新でgained再計測されること", hudCalls[0] > hBeforeRec);
            assertEquals(2, cache.gainedRowCount);

            // 戦績値変化 → statsValues のみ再計測
            int tBeforeStats = titleCalls[0];
            int lBeforeStats = labelCalls[0];
            int hBeforeStats = hudCalls[0];
            cache.updateStatsValues(6, 120, 14, 3500, hudM);
            assertEquals("値変化でtitle再計測0回", tBeforeStats, titleCalls[0]);
            assertEquals("値変化でlabel再計測0回", lBeforeStats, labelCalls[0]);
            assertEquals("値変化でstatsValues 4項目再計測", hBeforeStats + 4, hudCalls[0]);
            assertEquals("6F", cache.statValues[0]);

            // titleFont 差し替え → title のみ再計測
            int tBeforeTitleSwap = titleCalls[0];
            int lBeforeTitleSwap = labelCalls[0];
            int hBeforeTitleSwap = hudCalls[0];
            cache.updateAssets(Localization.getLanguage(),
                    titleFontB, 1f, 1f, hudFontA, 1f, 1f, labelFontA, 1f, 1f);
            cache.updateTitle(titleM);
            cache.updateStatsLabels(labelM);
            cache.updateStatsValues(6, 120, 14, 3500, hudM);
            cache.updateGained(rec, hudM, hudM);
            cache.updatePrompt(hudM);
            assertEquals("titleFont差し替えでtitle再計測", tBeforeTitleSwap + 1, titleCalls[0]);
            assertEquals("titleFont差し替えでlabel再計測0回", lBeforeTitleSwap, labelCalls[0]);
            assertEquals("titleFont差し替えでhud再計測0回", hBeforeTitleSwap, hudCalls[0]);

            // titleScale 変化 → title のみ再計測
            int tBeforeTitleScale = titleCalls[0];
            cache.updateAssets(Localization.getLanguage(),
                    titleFontB, 1.5f, 1.5f, hudFontA, 1f, 1f, labelFontA, 1f, 1f);
            cache.updateTitle(titleM);
            assertEquals("titleScale変化でtitle再計測", tBeforeTitleScale + 1, titleCalls[0]);

            // labelFont 差し替え → statsLabels のみ再計測
            int tBeforeLabelSwap = titleCalls[0];
            int lBeforeLabelSwap = labelCalls[0];
            int hBeforeLabelSwap = hudCalls[0];
            cache.updateAssets(Localization.getLanguage(),
                    titleFontB, 1.5f, 1.5f, hudFontA, 1f, 1f, labelFontB, 1f, 1f);
            cache.updateTitle(titleM);
            cache.updateStatsLabels(labelM);
            cache.updateStatsValues(6, 120, 14, 3500, hudM);
            cache.updateGained(rec, hudM, hudM);
            cache.updatePrompt(hudM);
            assertEquals("labelFont差し替えでtitle再計測0回", tBeforeLabelSwap, titleCalls[0]);
            assertEquals("labelFont差し替えでlabel再計測4回", lBeforeLabelSwap + 4, labelCalls[0]);
            assertEquals("labelFont差し替えでhud再計測0回", hBeforeLabelSwap, hudCalls[0]);

            // hudFont 差し替え → statsValues / gained / prompt のみ再計測
            int tBeforeHudSwap = titleCalls[0];
            int lBeforeHudSwap = labelCalls[0];
            int hBeforeHudSwap = hudCalls[0];
            cache.updateAssets(Localization.getLanguage(),
                    titleFontB, 1.5f, 1.5f, hudFontB, 1f, 1f, labelFontB, 1f, 1f);
            cache.updateTitle(titleM);
            cache.updateStatsLabels(labelM);
            cache.updateStatsValues(6, 120, 14, 3500, hudM);
            cache.updateGained(rec, hudM, hudM);
            cache.updatePrompt(hudM);
            assertEquals("hudFont差し替えでtitle再計測0回", tBeforeHudSwap, titleCalls[0]);
            assertEquals("hudFont差し替えでlabel再計測0回", lBeforeHudSwap, labelCalls[0]);
            assertTrue("hudFont差し替えでhud側再計測", hudCalls[0] > hBeforeHudSwap);

            // 言語切替 → 全セクション無効化
            String titleJa = cache.titleText;
            String promptJa = cache.promptText;
            int tBeforeLang = titleCalls[0];
            int lBeforeLang = labelCalls[0];
            int hBeforeLang = hudCalls[0];
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(),
                    titleFontB, 1.5f, 1.5f, hudFontB, 1f, 1f, labelFontB, 1f, 1f);
            cache.updateTitle(titleM);
            cache.updateStatsLabels(labelM);
            cache.updateStatsValues(6, 120, 14, 3500, hudM);
            cache.updateGained(rec, hudM, hudM);
            cache.updatePrompt(hudM);
            assertEquals("言語切替でtitle再計測", tBeforeLang + 1, titleCalls[0]);
            assertEquals("言語切替でlabel再計測4回", lBeforeLang + 4, labelCalls[0]);
            assertTrue("言語切替でhud再計測", hudCalls[0] > hBeforeLang);
            assertFalse("言語切替でtitleが変わること", titleJa.equals(cache.titleText));
            assertFalse("言語切替でpromptが変わること", promptJa.equals(cache.promptText));

            // null RunRecord への切替 → gainedRowCount = 0
            cache.updateGained(null, hudM, hudM);
            assertEquals(0, cache.gainedRowCount);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void titleRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.TitleRenderCache cache = new MallOverlayRenderer.TitleRenderCache();
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

            final int[] measureCalls = {0};
            MallOverlayRenderer.TextWidthMeasurer measurer = s -> {
                measureCalls[0]++;
                return s.length() * 8f;
            };

            // 初回フレーム
            cache.updateMenu(Localization.getLanguage());
            cache.updateMeta(smallFontA, "abc1234", 42L, measurer);
            assertEquals(2, measureCalls[0]);
            String item0Ja = cache.menuItems[0];
            String build1 = cache.buildText;
            String seed1 = cache.seedText;
            assertEquals("build abc1234", build1);
            assertEquals("seed 42", seed1);

            // 静止フレーム・カーソル移動相当 → 再計測0回・同一参照再利用
            cache.updateMenu(Localization.getLanguage());
            cache.updateMeta(smallFontA, "abc1234", 42L, measurer);
            assertEquals("静止フレームでmeta再計測0回", 2, measureCalls[0]);
            assertSame(item0Ja, cache.menuItems[0]);
            assertSame(build1, cache.buildText);
            assertSame(seed1, cache.seedText);

            // 言語切替 → メニュー4件のみ更新、meta 再計測0回
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateMenu(Localization.getLanguage());
            cache.updateMeta(smallFontA, "abc1234", 42L, measurer);
            assertEquals("言語切替でmeta再計測0回", 2, measureCalls[0]);
            assertFalse("言語切替でメニュー文字列が変わること", item0Ja.equals(cache.menuItems[0]));
            String item0En = cache.menuItems[0];

            // smallFont 差し替え → meta のみ再計測
            cache.updateMenu(Localization.getLanguage());
            cache.updateMeta(smallFontB, "abc1234", 42L, measurer);
            assertEquals("smallFont差し替えでmeta再計測", 4, measureCalls[0]);
            assertSame(item0En, cache.menuItems[0]);

            // buildVersion 変化 → meta 再計測（null 含む）
            cache.updateMeta(smallFontB, "def5678", 42L, measurer);
            assertEquals("buildVersion変化でmeta再計測", 6, measureCalls[0]);
            assertEquals("build def5678", cache.buildText);
            cache.updateMeta(smallFontB, null, 42L, measurer);
            assertEquals("buildVersion=nullでmeta再計測", 8, measureCalls[0]);
            assertEquals("build null", cache.buildText);

            // masterSeed 変化 → meta 再計測
            cache.updateMeta(smallFontB, null, 99L, measurer);
            assertEquals("masterSeed変化でmeta再計測", 10, measureCalls[0]);
            assertEquals("seed 99", cache.seedText);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void npcDialogBarRenderCacheReusesAndInvalidates() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.NpcDialogBarRenderCache cache =
                    new MallOverlayRenderer.NpcDialogBarRenderCache();
            BitmapFont bodyFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont bodyFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

            final int[] measureCalls = {0};
            final String[] lastMeasuredText = {""};
            MallOverlayRenderer.NpcDialogBodyMeasurer measurer = (target, text, wrapW) -> {
                measureCalls[0]++;
                lastMeasuredText[0] = text;
                target.colors.clear();
                target.colors.add(0);
                // 0xFF221C1C (ABGR: alpha=FF, RGB=#1C1C22)
                target.colors.add(0xFF221C1C);
            };

            // 初回フレーム
            cache.update(Localization.getLanguage(), bodyFontA,
                    DepositNpc.NpcKind.BLACKSMITH, NpcDialog.Stage.CUSTOM_ENTRY, 480f, measurer);
            assertEquals(1, measureCalls[0]);
            String speakerJa = cache.speakerLabel;
            String textJa = lastMeasuredText[0];
            assertEquals(DepositNpc.NpcKind.BLACKSMITH.label(), speakerJa);

            // フェード中（alpha変化のみ）→ 再折り返し計測0回、RGB維持でalphaのみ更新
            MallOverlayRenderer.StoryRenderCache.applyAlpha(cache.bodyLayout, 0.5f);
            cache.update(Localization.getLanguage(), bodyFontA,
                    DepositNpc.NpcKind.BLACKSMITH, NpcDialog.Stage.CUSTOM_ENTRY, 480f, measurer);
            MallOverlayRenderer.StoryRenderCache.applyAlpha(cache.bodyLayout, 0.25f);
            cache.update(Localization.getLanguage(), bodyFontA,
                    DepositNpc.NpcKind.BLACKSMITH, NpcDialog.Stage.CUSTOM_ENTRY, 480f, measurer);
            assertEquals("フェード中で再計測0回", 1, measureCalls[0]);
            assertSame(speakerJa, cache.speakerLabel);
            int abgr = cache.bodyLayout.colors.get(1);
            assertEquals("RGBが維持されること", 0x00221C1C, abgr & 0x00FFFFFF);
            assertEquals("alphaのみ更新されること", (int) (0.25f * 255f), (abgr >>> 24) & 0xFF);

            // bodyFont 差し替え → 再計測
            cache.update(Localization.getLanguage(), bodyFontB,
                    DepositNpc.NpcKind.BLACKSMITH, NpcDialog.Stage.CUSTOM_ENTRY, 480f, measurer);
            assertEquals("bodyFont差し替えで再計測", 2, measureCalls[0]);

            // kind 変化 → 再計測
            cache.update(Localization.getLanguage(), bodyFontB,
                    DepositNpc.NpcKind.TRADER, NpcDialog.Stage.CUSTOM_ENTRY, 480f, measurer);
            assertEquals("kind変化で再計測", 3, measureCalls[0]);
            assertEquals(DepositNpc.NpcKind.TRADER.label(), cache.speakerLabel);

            // stage 変化 → 再計測
            cache.update(Localization.getLanguage(), bodyFontB,
                    DepositNpc.NpcKind.TRADER, NpcDialog.Stage.CUSTOM_DONE, 480f, measurer);
            assertEquals("stage変化で再計測", 4, measureCalls[0]);

            // textW 変化 → 再計測
            cache.update(Localization.getLanguage(), bodyFontB,
                    DepositNpc.NpcKind.TRADER, NpcDialog.Stage.CUSTOM_DONE, 520f, measurer);
            assertEquals("textW変化で再計測", 5, measureCalls[0]);

            // 言語切替 → 再計測
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.update(Localization.getLanguage(), bodyFontB,
                    DepositNpc.NpcKind.TRADER, NpcDialog.Stage.CUSTOM_DONE, 520f, measurer);
            assertEquals("言語切替で再計測", 6, measureCalls[0]);
            assertFalse("言語切替で本文が変わること", textJa.equals(lastMeasuredText[0]));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void switchFloorLabelCacheReusesMeasurementPerFont() {
        final int[] setTextCalls = {0};
        com.badlogic.gdx.graphics.g2d.GlyphLayout countingLayout =
                new com.badlogic.gdx.graphics.g2d.GlyphLayout() {
                    @Override
                    public void setText(BitmapFont font, CharSequence str) {
                        setTextCalls[0]++;
                        width = (str == null ? 0f : str.length() * 10f);
                        height = 14f;
                    }
                };
        BitmapFont fontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont fontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        MallScreen.SwitchFloorLabelCache cache = new MallScreen.SwitchFloorLabelCache();
        cache.ensureMeasured(fontA, countingLayout);
        assertEquals(1, setTextCalls[0]);
        assertEquals(10f, cache.width(), 0.001f);
        assertEquals(14f, cache.height(), 0.001f);

        // 同一フォントなら再計測しない
        cache.ensureMeasured(fontA, countingLayout);
        assertEquals(1, setTextCalls[0]);

        // フォント差し替えなら再計測する
        cache.ensureMeasured(fontB, countingLayout);
        assertEquals(2, setTextCalls[0]);
    }

    @Test
    public void infoDeskAndStairsConfirmCachesReuseArraysAndUpdateOnLanguageChange() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            MallOverlayRenderer.InfoDeskMenuRenderCache infoCache =
                    new MallOverlayRenderer.InfoDeskMenuRenderCache();
            infoCache.update(Localization.getLanguage());
            String jaTitle = infoCache.title;
            String[] unused1 = infoCache.options(false);
            String[] used1 = infoCache.options(true);
            assertEquals(3, unused1.length);
            assertEquals(3, used1.length);
            assertFalse("broadcast未使用/使用済みで2行目文言が異なること", unused1[1].equals(used1[1]));

            infoCache.update(Localization.getLanguage());
            assertSame("同一言語で配列を再利用", unused1, infoCache.options(false));
            assertSame("同一言語で配列を再利用", used1, infoCache.options(true));

            MallOverlayRenderer.StairsConfirmRenderCache stairsCache =
                    new MallOverlayRenderer.StairsConfirmRenderCache();
            stairsCache.update(Localization.getLanguage());
            String jaStairsTitle = stairsCache.title;
            String[] stairsOpts1 = stairsCache.options;
            assertEquals(2, stairsOpts1.length);
            stairsCache.update(Localization.getLanguage());
            assertSame(stairsOpts1, stairsCache.options);

            Localization.setLanguage(Localization.Language.ENGLISH);
            infoCache.update(Localization.getLanguage());
            stairsCache.update(Localization.getLanguage());
            assertFalse("言語切替で案内所タイトルが更新されること", jaTitle.equals(infoCache.title));
            assertFalse("言語切替で階段確認タイトルが更新されること", jaStairsTitle.equals(stairsCache.title));
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void encyclopediaTitleColumnsAndBadgeSizeCacheRefreshOnAssetChange() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            BitmapFont hudFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] setTextCalls = {0};
            com.badlogic.gdx.graphics.g2d.GlyphLayout countingLayout =
                    new com.badlogic.gdx.graphics.g2d.GlyphLayout() {
                        @Override
                        public void setText(BitmapFont font, CharSequence str) {
                            setTextCalls[0]++;
                            width = (str == null ? 0f : str.length() * 8f);
                            height = 12f;
                        }
                    };
            MallOverlayRenderer.TextWidthMeasurer smallMeasurer = s -> s == null ? 0f : s.length() * 8f;

            MallOverlayRenderer.EncyclopediaRenderCache cache =
                    new MallOverlayRenderer.EncyclopediaRenderCache();
            cache.updateAssets(Localization.getLanguage(), hudFont, smallFontA);
            cache.updateTitleColumns();
            String jaEquip = cache.titleColEquip;
            String jaName = cache.titleColName;
            assertEquals("E", jaEquip);
            assertFalse(cache.titleColName.isEmpty());
            assertFalse(cache.titleColEffect.isEmpty());
            assertFalse(cache.titleColCond.isEmpty());

            String badgeText = cache.badgeText(80f, smallMeasurer);
            cache.updateBadgeSize(smallFontA, countingLayout, badgeText);
            assertEquals(1, setTextCalls[0]);
            cache.updateBadgeSize(smallFontA, countingLayout, badgeText);
            assertEquals("同一フォント・同一バッジ文言は再計測しない", 1, setTextCalls[0]);

            // smallFont差し替え → 再計測
            cache.updateAssets(Localization.getLanguage(), hudFont, smallFontB);
            cache.updateBadgeSize(smallFontB, countingLayout, badgeText);
            assertEquals("smallFont差し替えで再計測", 2, setTextCalls[0]);

            // 言語切替 → 列見出し・バッジとも無効化（E / [E] は日英共通）
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), hudFont, smallFontB);
            cache.updateTitleColumns();
            assertEquals("E", cache.titleColEquip);
            assertFalse("言語切替で列見出しが更新されること", jaName.equals(cache.titleColName));
            String enBadgeText = cache.badgeText(80f, smallMeasurer);
            assertEquals("[E]", enBadgeText);
            cache.updateBadgeSize(smallFontB, countingLayout, enBadgeText);
            assertEquals("言語切替でバッジ寸法を再計測", 3, setTextCalls[0]);

            // 新オーバーロードがnullグラフィックスで例外を出さないこと
            UiTheme.drawEquippedBadge(null, null, null, 0f, 0f, 80f, 22f, "装備中", 48f, 12f);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }

    @Test
    public void quickActionBadgeWidthsInvalidatedWhenLangAndHeadFontChangeTogether() {
        Localization.Language prevLang = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            BitmapFont titleFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont headFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont headFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            BitmapFont smallFont = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
            final int[] measureCalls = {0};
            MallOverlayRenderer.TextWidthMeasurer headMeasurer = s -> {
                measureCalls[0]++;
                return s == null ? 0f : s.length() * 10f;
            };

            MallOverlayRenderer.QuickActionRenderCache cache =
                    new MallOverlayRenderer.QuickActionRenderCache();
            cache.updateAssets(Localization.getLanguage(), titleFont, headFontA, smallFont);
            cache.updateBadgeWidths(headMeasurer);
            assertEquals("初回計測でX/Y/Aの3回", 3, measureCalls[0]);

            cache.updateBadgeWidths(headMeasurer);
            assertEquals("静止フレームは再計測0回", 3, measureCalls[0]);

            // 言語切替と headFont 差し替えが同一フレームで発生
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.updateAssets(Localization.getLanguage(), titleFont, headFontB, smallFont);
            cache.updateBadgeWidths(headMeasurer);
            assertEquals("langChanged && headFontChanged同時発生時もbadgeWidthsが再計測されること",
                    6, measureCalls[0]);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }
}
