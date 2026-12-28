package com.nutomu.dopaminemall;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;

/**
 * {@link MallScreen.WorldLabelRenderCache} の単体テスト（Issue #653）。
 */
public class WorldLabelRenderCacheTest {

    private final Localization.Language originalLang = Localization.getLanguage();

    @After
    public void restoreLanguage() {
        Localization.setLanguage(originalLang);
    }

    private static final class CountingMeasurer implements MallOverlayRenderer.TextWidthMeasurer {
        int calls = 0;

        @Override
        public float measure(String text) {
            calls++;
            return text.length() * 8f;
        }
    }

    @Test
    public void cachesNpcAndReceptionistLabelsAcrossStationaryFrames() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        BitmapFont font = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        CountingMeasurer measurer = new CountingMeasurer();
        MallScreen.WorldLabelRenderCache cache = new MallScreen.WorldLabelRenderCache();

        cache.updateContext(Localization.Language.JAPANESE, font);
        String bsNormal1 = cache.getNpcText(DepositNpc.NpcKind.BLACKSMITH, false, measurer);
        float bsNormalW1 = cache.getNpcWidth(DepositNpc.NpcKind.BLACKSMITH, false, measurer);
        String bsReady1 = cache.getNpcText(DepositNpc.NpcKind.BLACKSMITH, true, measurer);
        float bsReadyW1 = cache.getNpcWidth(DepositNpc.NpcKind.BLACKSMITH, true, measurer);
        String trNormal1 = cache.getNpcText(DepositNpc.NpcKind.TRADER, false, measurer);
        String trReady1 = cache.getNpcText(DepositNpc.NpcKind.TRADER, true, measurer);
        String rc1 = cache.getReceptionistText(measurer);
        float rcW1 = cache.getReceptionistWidth(measurer);
        assertEquals(5, measurer.calls);
        assertEquals(bsNormal1.length() * 8f, bsNormalW1, 0.001f);
        assertEquals(bsReady1.length() * 8f, bsReadyW1, 0.001f);
        assertEquals(rc1.length() * 8f, rcW1, 0.001f);
        assertEquals(DepositNpc.NpcKind.TRADER.label() + " " + Localization.t("npc.tag_ready"), trReady1);
        assertEquals(DepositNpc.NpcKind.TRADER.label(), trNormal1);

        // 静止フレームでは再計測・String再生成が起きないこと
        cache.updateContext(Localization.Language.JAPANESE, font);
        assertSame(bsNormal1, cache.getNpcText(DepositNpc.NpcKind.BLACKSMITH, false, measurer));
        assertSame(bsReady1, cache.getNpcText(DepositNpc.NpcKind.BLACKSMITH, true, measurer));
        assertSame(trNormal1, cache.getNpcText(DepositNpc.NpcKind.TRADER, false, measurer));
        assertSame(trReady1, cache.getNpcText(DepositNpc.NpcKind.TRADER, true, measurer));
        assertSame(rc1, cache.getReceptionistText(measurer));
        assertEquals(bsNormalW1, cache.getNpcWidth(DepositNpc.NpcKind.BLACKSMITH, false, measurer), 0.001f);
        assertEquals(bsReadyW1, cache.getNpcWidth(DepositNpc.NpcKind.BLACKSMITH, true, measurer), 0.001f);
        assertEquals(rcW1, cache.getReceptionistWidth(measurer), 0.001f);
        assertEquals(5, measurer.calls);
    }

    @Test
    public void cachesEnemyStatusWidthsAndInvalidatesOnLanguageOrFontChange() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        BitmapFont fontA = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        BitmapFont fontB = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        CountingMeasurer measurer = new CountingMeasurer();
        MallScreen.WorldLabelRenderCache cache = new MallScreen.WorldLabelRenderCache();

        cache.updateContext(Localization.Language.JAPANESE, fontA);
        float w1 = cache.getEnemyStatusWidth("睡眠3", measurer);
        float w2 = cache.getEnemyStatusWidth("睡眠3", measurer);
        assertEquals(w1, w2, 0.001f);
        assertEquals(0f, cache.getEnemyStatusWidth("", measurer), 0.001f);
        assertEquals(0f, cache.getEnemyStatusWidth(null, measurer), 0.001f);
        assertEquals(1, measurer.calls);
        assertEquals(1, cache.enemyStatusCacheSize());

        // 言語切替で NPC ラベル・敵状態異常幅の両方を無効化
        String jaReceptionist = cache.getReceptionistText(measurer);
        assertEquals(2, measurer.calls);

        Localization.setLanguage(Localization.Language.ENGLISH);
        cache.updateContext(Localization.Language.ENGLISH, fontA);
        assertEquals(0, cache.enemyStatusCacheSize());
        String enReceptionist = cache.getReceptionistText(measurer);
        assertNotEquals(jaReceptionist, enReceptionist);
        cache.getEnemyStatusWidth("Sleep3", measurer);
        assertEquals(4, measurer.calls);
        assertEquals(1, cache.enemyStatusCacheSize());

        // フォント参照変化で両方無効化
        cache.updateContext(Localization.Language.ENGLISH, fontB);
        assertEquals(0, cache.enemyStatusCacheSize());
        cache.getReceptionistText(measurer);
        cache.getEnemyStatusWidth("Sleep3", measurer);
        assertEquals(6, measurer.calls);
        assertEquals(1, cache.enemyStatusCacheSize());
    }

    @Test
    public void clearsEnemyStatusCacheWhenMaxCapacityReached() {
        Localization.setLanguage(Localization.Language.JAPANESE);
        BitmapFont font = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        CountingMeasurer measurer = new CountingMeasurer();
        MallScreen.WorldLabelRenderCache cache = new MallScreen.WorldLabelRenderCache();

        cache.updateContext(Localization.Language.JAPANESE, font);
        int cap = MallScreen.WorldLabelRenderCache.MAX_ENEMY_STATUS_WIDTH_ENTRIES;
        for (int i = 0; i < cap; i++) {
            cache.getEnemyStatusWidth("status_" + i, measurer);
        }
        assertEquals(cap, cache.enemyStatusCacheSize());
        assertEquals(cap, measurer.calls);

        // 上限超過前の既存キーはヒットする
        cache.getEnemyStatusWidth("status_0", measurer);
        assertEquals(cap, measurer.calls);

        // 新規キーで上限に達したマップをクリアしてから登録（無制限成長防止）
        cache.getEnemyStatusWidth("status_overflow", measurer);
        assertEquals(1, cache.enemyStatusCacheSize());
        assertEquals(cap + 1, measurer.calls);
    }
}
