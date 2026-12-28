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
    public void statusBreakdownRenderCacheReusesOnStaticFrameAndInvalidatesOnMutations() {
        MallOverlayRenderer.StatusBreakdownRenderCache cache = new MallOverlayRenderer.StatusBreakdownRenderCache();
        BitmapFont hudFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont hudFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont smallFontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);

        final int[] smallCalls = new int[1];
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
            Item weapon = new Item(Item.Kind.FRYING_PAN, 0, 0);
            weapon.effects.clear();
            weapon.enhanceLevel = 1;
            weapon.effects.add(ItemEffect.attackUp(50));
            weapon.effects.add(ItemEffect.doubleAttack());
            weapon.effects.add(ItemEffect.crit(20));
            Item armor = new Item(Item.Kind.APRON, 0, 0);
            armor.effects.clear();
            armor.enhanceLevel = 1;

            GameRules.StatusBreakdown bd1 = GameRules.computeStatusBreakdown(
                    6, 2, 4, weapon, armor, 120f, null, null);

            // 初回フレーム
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bd1, weapon, armor, 40, 50, 120f, 580f, smallM);
            int callsAfter1 = smallCalls[0];
            assertTrue("初回は幅計測が実行されること", callsAfter1 > 0);
            assertEquals("初回は条件付き効果リストが1回構築されること", 1, cache.condRebuildCount);
            assertEquals("HP 40/50  DP 120%", cache.metaText);
            assertEquals(cache.metaText.length() * 8f, cache.metaWidth, 1e-4f);
            assertEquals(1, cache.condLineCount);

            String title1 = cache.titleText;
            String meta1 = cache.metaText;
            String atkHeader1 = cache.atkHeaderText;
            String atkBase1 = cache.atkBaseLine;
            String atkUp1 = cache.atkUpLine;
            String atkDp1 = cache.atkDpLine;
            String dbl1 = cache.doubleAttackLine;
            String defHeader1 = cache.defHeaderText;
            String defBase1 = cache.defBaseLine;
            String defDp1 = cache.defDpLine;
            String condTitle1 = cache.conditionalTitleText;
            String[] condArr1 = cache.condLines;
            String condLine0_1 = cache.condLines[0];
            String condHint1 = cache.conditionalHintText;
            String closeHint1 = cache.closeHintText;

            // 静止フレーム（同値の新規 StatusBreakdown インスタンスでも再計算・再計測・List確保 0回）
            GameRules.StatusBreakdown bdSame = GameRules.computeStatusBreakdown(
                    6, 2, 4, weapon, armor, 120f, null, null);
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdSame, weapon, armor, 40, 50, 120f, 580f, smallM);
            assertEquals("静止フレームで再計測0回", callsAfter1, smallCalls[0]);
            assertEquals("静止フレームでformatStatusBreakdownConditionalLines再実行0回", 1, cache.condRebuildCount);
            assertSame(title1, cache.titleText);
            assertSame(meta1, cache.metaText);
            assertSame(atkHeader1, cache.atkHeaderText);
            assertSame(atkBase1, cache.atkBaseLine);
            assertSame(atkUp1, cache.atkUpLine);
            assertSame(atkDp1, cache.atkDpLine);
            assertSame(dbl1, cache.doubleAttackLine);
            assertSame(defHeader1, cache.defHeaderText);
            assertSame(defBase1, cache.defBaseLine);
            assertSame(defDp1, cache.defDpLine);
            assertSame(condTitle1, cache.conditionalTitleText);
            assertSame("condLines配列参照が再利用されること", condArr1, cache.condLines);
            assertSame(condLine0_1, cache.condLines[0]);
            assertSame(condHint1, cache.conditionalHintText);
            assertSame(closeHint1, cache.closeHintText);

            // HP / DP 変化で meta と metaWidth のみ更新され、breakdown / condLines は維持
            int callsBeforeMeta = smallCalls[0];
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdSame, weapon, armor, 35, 50, 125f, 580f, smallM);
            assertEquals("HP 35/50  DP 125%", cache.metaText);
            assertEquals(cache.metaText.length() * 8f, cache.metaWidth, 1e-4f);
            assertTrue("meta変化でmetaWidthが再計測されること", smallCalls[0] > callsBeforeMeta);
            assertEquals("metaのみの変化でcondLinesは再構築されないこと", 1, cache.condRebuildCount);
            assertSame("metaのみの変化でatkBaseLineは再利用されること", atkBase1, cache.atkBaseLine);

            // StatusBreakdown 数値変化で breakdown のみ更新
            GameRules.StatusBreakdown bdChanged = GameRules.computeStatusBreakdown(
                    8, 10, 5, weapon, armor, 150f, null, null);
            int callsBeforeBd = smallCalls[0];
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdChanged, weapon, armor, 35, 50, 125f, 580f, smallM);
            assertTrue("StatusBreakdown変化で再計測されること", smallCalls[0] > callsBeforeBd);
            assertFalse("攻撃ヘッダが更新されること", atkHeader1.equals(cache.atkHeaderText));
            assertFalse("防御ヘッダが更新されること", defHeader1.equals(cache.defHeaderText));
            assertEquals("StatusBreakdown変化のみでcondLinesは再構築されないこと", 1, cache.condRebuildCount);

            // 武器 effects を同一 List 参照のまま要素変更 → condLines 無効化
            List<ItemEffect> weaponEffectsRef = weapon.effects;
            weapon.effects.set(2, ItemEffect.crit(80));
            assertSame(weaponEffectsRef, weapon.effects);
            int callsBeforeFxEdit = smallCalls[0];
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdChanged, weapon, armor, 35, 50, 125f, 580f, smallM);
            assertEquals("同一List参照の要素置換でcondLinesが再構築されること", 2, cache.condRebuildCount);
            assertTrue("要素置換で再計測が走ること", smallCalls[0] > callsBeforeFxEdit);
            assertFalse("critレアリティ変化でcondLines[0]が更新されること", condLine0_1.equals(cache.condLines[0]));

            // 武器 effects を同一 List 参照のまま追加 → condLines 件数増加
            weapon.effects.add(ItemEffect.slayer(Enemy.Category.CUSTOMER));
            assertSame(weaponEffectsRef, weapon.effects);
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdChanged, weapon, armor, 35, 50, 125f, 580f, smallM);
            assertEquals("同一List参照の要素追加でcondLinesが再構築されること", 3, cache.condRebuildCount);
            assertEquals(2, cache.condLineCount);

            // 防具 effects を同一 List 参照のまま追加 & comboEffect 設定 → 無効化
            List<ItemEffect> armorEffectsRef = armor.effects;
            armor.effects.add(ItemEffect.crit(10));
            assertSame(armorEffectsRef, armor.effects);
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdChanged, weapon, armor, 35, 50, 125f, 580f, smallM);
            assertEquals("防具effectsの同一List変更でも無効化されること", 4, cache.condRebuildCount);

            armor.comboEffect = new ComboEffect(ComboEffect.Kind.ARMOR_IRON_WALL, 80);
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdChanged, weapon, armor, 35, 50, 125f, 580f, smallM);
            assertEquals("防具comboEffect追加でcondLinesが再構築されること", 5, cache.condRebuildCount);
            assertEquals(3, cache.condLineCount);

            // textMaxW 変化で無効化
            int callsBeforeW = smallCalls[0];
            cache.update(Localization.getLanguage(), hudFontA, smallFontA,
                    bdChanged, weapon, armor, 35, 50, 125f, 200f, smallM);
            assertTrue("textMaxW変化で再計測されること", smallCalls[0] > callsBeforeW);
            assertEquals("textMaxW変化でcondLinesも再構築されること", 6, cache.condRebuildCount);

            // smallFont 参照変化で無効化
            int callsBeforeSmallFont = smallCalls[0];
            cache.update(Localization.getLanguage(), hudFontA, smallFontB,
                    bdChanged, weapon, armor, 35, 50, 125f, 200f, smallM);
            assertTrue("smallFont参照変化で再計測されること", smallCalls[0] > callsBeforeSmallFont);
            assertEquals("smallFont参照変化でcondLinesが再構築されること", 7, cache.condRebuildCount);

            // hudFont 参照変化で無効化
            int callsBeforeHudFont = smallCalls[0];
            cache.update(Localization.getLanguage(), hudFontB, smallFontB,
                    bdChanged, weapon, armor, 35, 50, 125f, 200f, smallM);
            assertTrue("hudFont参照変化でbreakdownが再構築されること", smallCalls[0] > callsBeforeHudFont);

            // 言語切替で全項目無効化
            String titleBeforeLang = cache.titleText;
            String atkHeaderBeforeLang = cache.atkHeaderText;
            String condHintBeforeLang = cache.conditionalHintText;
            String closeHintBeforeLang = cache.closeHintText;
            Localization.setLanguage(Localization.Language.ENGLISH);
            cache.update(Localization.getLanguage(), hudFontB, smallFontB,
                    bdChanged, weapon, armor, 35, 50, 125f, 580f, smallM);
            assertFalse("言語切替でtitleTextが切り替わること", titleBeforeLang.equals(cache.titleText));
            assertFalse("言語切替でatkHeaderTextが切り替わること", atkHeaderBeforeLang.equals(cache.atkHeaderText));
            assertFalse("言語切替でconditionalHintTextが切り替わること", condHintBeforeLang.equals(cache.conditionalHintText));
            assertFalse("言語切替でcloseHintTextが切り替わること", closeHintBeforeLang.equals(cache.closeHintText));
            assertEquals("言語切替でcondLinesも再構築されること", 8, cache.condRebuildCount);
        } finally {
            Localization.setLanguage(prevLang);
        }
    }
}
