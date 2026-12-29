package com.nutomu.dopaminemall;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GameOverCauseTest {

    private Localization.Language prevLang;

    @Before
    public void setUp() {
        prevLang = Localization.getLanguage();
    }

    @After
    public void tearDown() {
        Localization.setLanguage(prevLang);
    }

    @Test
    public void formatsAllCausesInJapanese() {
        Localization.setLanguage(Localization.Language.JAPANESE);

        assertEquals("バイト田中の攻撃で倒れた（12ダメージ）",
                GameOverCause.ENEMY_ATTACK.format("バイト田中", 12));
        assertEquals("混乱した店員の攻撃で倒れた（7ダメージ）",
                GameOverCause.CONFUSED_ENEMY_ATTACK.format("店員", 7));
        assertEquals("ゲーセン店員のメダル投げで倒れた（9ダメージ）",
                GameOverCause.MEDAL_THROW.format("ゲーセン店員", 9));
        assertEquals("麒麟の雷撃で倒れた（15ダメージ）",
                GameOverCause.LIGHTNING.format("麒麟", 15));
        assertEquals("地雷の爆発で倒れた（20ダメージ）",
                GameOverCause.LANDMINE.format("", 20));
        assertEquals("毒で倒れた（3ダメージ）",
                GameOverCause.POISON.format("", 3));
        assertEquals("ドーパミン切れで倒れた（1ダメージ）",
                GameOverCause.DOPAMINE_DEPLETED.format("", 1));
        assertEquals("力尽きた",
                GameOverCause.UNKNOWN.format("", 0));
    }

    @Test
    public void formatsAllCausesInEnglishAndHandlesMissingSource() {
        Localization.setLanguage(Localization.Language.ENGLISH);

        assertEquals("Defeated by Tanaka (12 dmg)",
                GameOverCause.ENEMY_ATTACK.format("Tanaka", 12));
        assertEquals("Defeated by An enemy (5 dmg)",
                GameOverCause.ENEMY_ATTACK.format("", 5));
        assertEquals("Defeated by confused An enemy (0 dmg)",
                GameOverCause.CONFUSED_ENEMY_ATTACK.format(null, -4));
        assertEquals("Defeated by Clerk's medal throw (8 dmg)",
                GameOverCause.MEDAL_THROW.format("Clerk", 8));
        assertEquals("Defeated by Kirin's lightning (14 dmg)",
                GameOverCause.LIGHTNING.format("Kirin", 14));
        assertEquals("Defeated by a landmine blast (18 dmg)",
                GameOverCause.LANDMINE.format(null, 18));
        assertEquals("Succumbed to poison (2 dmg)",
                GameOverCause.POISON.format(null, 2));
        assertEquals("Collapsed from 0% dopamine (1 dmg)",
                GameOverCause.DOPAMINE_DEPLETED.format(null, 1));
        assertEquals("Defeated",
                GameOverCause.UNKNOWN.format(null, 0));
    }

    @Test
    public void gameOverRenderCacheInvalidatesOnCauseAndLanguageChange() {
        MallOverlayRenderer.GameOverRenderCache cache = new MallOverlayRenderer.GameOverRenderCache();
        MallOverlayRenderer.TextWidthMeasurer measurer = s -> s.length() * 10f;

        Localization.setLanguage(Localization.Language.JAPANESE);
        cache.updateAssets(Localization.Language.JAPANESE, null, 1f, 1f, null, 1f, 1f, null, 1f, 1f);
        cache.updateCause(GameOverCause.POISON, "", 3, measurer);
        assertEquals("毒で倒れた（3ダメージ）", cache.causeText);
        assertTrue(cache.causeWidth > 0f);

        cache.updateCause(GameOverCause.LANDMINE, "", 20, measurer);
        assertEquals("地雷の爆発で倒れた（20ダメージ）", cache.causeText);

        Localization.setLanguage(Localization.Language.ENGLISH);
        cache.updateAssets(Localization.Language.ENGLISH, null, 1f, 1f, null, 1f, 1f, null, 1f, 1f);
        cache.updateCause(GameOverCause.LANDMINE, "", 20, measurer);
        assertEquals("Defeated by a landmine blast (20 dmg)", cache.causeText);
        assertFalse(cache.causeText.isEmpty());
    }
}
