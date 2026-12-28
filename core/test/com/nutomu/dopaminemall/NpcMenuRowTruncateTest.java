package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #490: 転売ヤー・鍛冶屋・カスタム屋のアイテム一覧行および効果選択ステップの
 * 幅省略（truncateToWidth / 後置タグ保護）の単体テスト。
 */
public class NpcMenuRowTruncateTest {

    /** 1文字=10px の等幅計測器（幅計算を厳密に検証するためのテスト用）。 */
    private static final MallOverlayRenderer.TextWidthMeasurer MONO_10PX =
            new MallOverlayRenderer.TextWidthMeasurer() {
                @Override
                public float measure(String s) {
                    return s == null ? 0f : s.length() * 10f;
                }
            };

    @After
    public void restoreLanguage() {
        Localization.setLanguage(Localization.Language.JAPANESE);
    }

    @Test
    public void fitsWithinWidthMatchesDepositNpcFormatExactly() {
        for (Localization.Language lang : Localization.Language.values()) {
            Localization.setLanguage(lang);
            Item weapon = new Item(Item.Kind.UMBRELLA, 0, 0);
            weapon.enhanceLevel = Item.MAX_ENHANCE;
            String maxTag = Localization.t("npc.tag_max");

            String row = MallOverlayRenderer.formatNpcItemRowText(weapon, maxTag, 1000f, MONO_10PX);
            assertEquals(DepositNpc.formatItemName(weapon) + maxTag, row);
        }
    }

    @Test
    public void longEnglishNamePreservesEnhanceAndMaxTag() {
        Localization.setLanguage(Localization.Language.ENGLISH);
        Item.Kind longest = null;
        for (Item.Kind k : Item.Kind.values()) {
            if (k.type == Item.Type.WEAPON || k.type == Item.Type.ARMOR) {
                if (longest == null || k.label().length() > longest.label().length()) {
                    longest = k;
                }
            }
        }
        Item item = new Item(longest, 0, 0);
        item.enhanceLevel = Item.MAX_ENHANCE;
        String maxTag = Localization.t("npc.tag_max"); // " [MAX]"
        String enhTag = Item.formatEnhanceTag(item.enhanceLevel); // "+5"
        String full = DepositNpc.formatItemName(item) + maxTag;

        float maxW = (full.length() - 4) * 10f;
        String row = MallOverlayRenderer.formatNpcItemRowText(item, maxTag, maxW, MONO_10PX);

        assertTrue("結果幅が上限内に収まること: " + row, MONO_10PX.measure(row) <= maxW);
        assertTrue("後置の強化値と[MAX]タグが欠損せず保持されること: " + row,
                row.endsWith(enhTag + maxTag));
        assertTrue("本体が省略記号で切られていること: " + row,
                row.contains(MallOverlayRenderer.ELLIPSIS + enhTag + maxTag));
    }

    @Test
    public void longEnglishNamePreservesInvalidAndBaseTags() {
        Localization.setLanguage(Localization.Language.ENGLISH);
        String invalidTag = Localization.t("npc.tag_invalid"); // " [N/A]"
        String baseTag = Localization.t("custom.tag_base");    // " (base)"

        String truncatedInvalid = MallOverlayRenderer.truncateWithPreservedSuffix(
                "Extraordinary Limited Edition Beverage", invalidTag, 220f, MONO_10PX);
        assertTrue(MONO_10PX.measure(truncatedInvalid) <= 220f);
        assertTrue(truncatedInvalid.endsWith(invalidTag));
        assertTrue(truncatedInvalid.contains(MallOverlayRenderer.ELLIPSIS + invalidTag));

        String truncatedBase = MallOverlayRenderer.truncateWithPreservedSuffix(
                "Extraordinary Limited Edition Sword", "+4" + baseTag, 240f, MONO_10PX);
        assertTrue(MONO_10PX.measure(truncatedBase) <= 240f);
        assertTrue(truncatedBase.endsWith("+4" + baseTag));
        assertTrue(truncatedBase.contains(MallOverlayRenderer.ELLIPSIS + "+4" + baseTag));
    }

    @Test
    public void japaneseItemWithCountAndMinusEnhancePreservesSuffix() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        Item.Kind longest = null;
        for (Item.Kind k : Item.Kind.values()) {
            if (longest == null || k.label().length() > longest.label().length()) {
                longest = k;
            }
        }
        Item item = new Item(longest, 0, 0);
        item.enhanceLevel = -2;
        item.count = 3;
        String baseTag = Localization.t("custom.tag_base"); // "（ベース）"
        String full = DepositNpc.formatItemName(item) + baseTag;

        float maxW = (full.length() - 2) * 10f;
        String row = MallOverlayRenderer.formatNpcItemRowText(item, baseTag, maxW, MONO_10PX);

        assertTrue("結果幅が上限内に収まること: " + row, MONO_10PX.measure(row) <= maxW);
        assertTrue("強化値・個数・ベースタグが保持されること: " + row,
                row.endsWith("-2 x3" + baseTag));
        assertTrue("本体が省略記号で切られていること: " + row,
                row.contains(MallOverlayRenderer.ELLIPSIS + "-2 x3" + baseTag));
    }

    @Test
    public void noSuffixFallsBackToStandardTruncation() {
        String result = MallOverlayRenderer.truncateWithPreservedSuffix(
                "VeryLongWeaponNameWithoutAnyTag", "", 150f, MONO_10PX);
        assertTrue(MONO_10PX.measure(result) <= 150f);
        assertTrue(result.endsWith(MallOverlayRenderer.ELLIPSIS));
        assertEquals(15, result.length());
    }

    @Test
    public void extremeNarrowWidthNeverExceedsMaxWidth() {
        // suffix自体は収まる(60px)が "…" + suffix (70px) が収まらない幅
        String suffixOnly = MallOverlayRenderer.truncateWithPreservedSuffix(
                "LongItemName", " [MAX]", 60f, MONO_10PX);
        assertTrue(MONO_10PX.measure(suffixOnly) <= 60f);
        assertEquals(" [MAX]", suffixOnly);

        // suffix自体すら収まらない極端な幅でもフォールバックで上限内に収まる
        String tiny = MallOverlayRenderer.truncateWithPreservedSuffix(
                "LongItemName", " [MAX]", 40f, MONO_10PX);
        assertTrue(MONO_10PX.measure(tiny) <= 40f);
    }

    @Test
    public void customShopEffectSelectionLinesTruncateWithinPanelWidth() {
        Localization.setLanguage(Localization.Language.ENGLISH);
        float panelW = 520f;
        float fullLineMaxW = MallOverlayRenderer.npcMenuFullLineMaxWidth(panelW);
        float choiceRowMaxW = MallOverlayRenderer.npcMenuBodyMaxWidth(panelW, 0f);

        String longCombo = Localization.t("custom.preview_combo_replace",
                "Thunderstorm Overload", 35, "Critical Strike Mastery", 25);
        String fittedCombo = MallOverlayRenderer.truncateToWidth(longCombo, fullLineMaxW, MONO_10PX);
        assertTrue(MONO_10PX.measure(fittedCombo) <= fullLineMaxW);
        assertTrue(fittedCombo.endsWith(MallOverlayRenderer.ELLIPSIS));

        String longChoice = Localization.t("custom.choice_single",
                "Critical Boost +30% / Life Steal +20% / Shockwave Guard");
        String fittedChoice = MallOverlayRenderer.truncateToWidth(longChoice, choiceRowMaxW, MONO_10PX);
        assertTrue(MONO_10PX.measure(fittedChoice) <= choiceRowMaxW);
        assertTrue(fittedChoice.endsWith(MallOverlayRenderer.ELLIPSIS));
    }

    @Test
    public void npcAndCustomMenusUseWidthTruncationHelpers() throws Exception {
        Path path = Paths.get("src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        if (!Files.exists(path)) {
            path = Paths.get("core/src/com/nutomu/dopaminemall/MallOverlayRenderer.java");
        }
        String src = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);

        int cacheIdx = src.indexOf("static final class NpcDepositRenderCache {");
        int depositIdx = src.indexOf("void drawNpcDepositMenu(");
        int claimIdx = src.indexOf("void drawNpcClaimMenu(");
        String depositCacheBody = cacheIdx >= 0 ? src.substring(cacheIdx, depositIdx) : "";
        String depositBody = src.substring(depositIdx, claimIdx);
        assertTrue("drawNpcDepositMenu または NpcDepositRenderCache が formatNpcItemRowText を使うこと",
                depositBody.contains("formatNpcItemRowText(") || depositCacheBody.contains("formatNpcItemRowText("));
        assertFalse("drawNpcDepositMenu で未省略の line.toString() を直接描画しないこと",
                depositBody.contains("hudFont.draw(batch, line.toString()"));

        int customCacheIdx = src.indexOf("static final class CustomShopRenderCache {");
        int customIdx = src.indexOf("void drawCustomShopMenu(");
        int shopDescIdx = src.indexOf("private static String shopEntryDescription(");
        String customCacheBody = (customCacheIdx >= 0 && cacheIdx > customCacheIdx)
                ? src.substring(customCacheIdx, cacheIdx) : "";
        String customBody = src.substring(customIdx, shopDescIdx);
        assertTrue("drawCustomShopMenu または CustomShopRenderCache が formatNpcItemRowText を使うこと",
                customBody.contains("formatNpcItemRowText(")
                        || customCacheBody.contains("formatNpcItemRowText("));
        assertTrue("drawCustomShopMenu / CustomShopRenderCache のコンボ選択で truncateToWidth を使うこと",
                customBody.contains("truncateToWidth(comboLine,")
                        || customCacheBody.contains("truncateToWidth(radioTitle,"));
        assertTrue("drawCustomShopMenu / CustomShopRenderCache の効果選択で rowText に truncateToWidth を使うこと",
                customBody.contains("truncateToWidth(rowText,")
                        || customCacheBody.contains("truncateToWidth(rowText,"));
        assertFalse("drawCustomShopMenu で未省略の line.toString() を直接描画しないこと",
                customBody.contains("hudFont.draw(batch, line.toString()"));
    }
}
