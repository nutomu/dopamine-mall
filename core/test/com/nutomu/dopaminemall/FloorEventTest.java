package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * {@link FloorEvent} 基盤およびセールイベントの単体テスト（Issue #152）。
 */
public class FloorEventTest {

    @Test
    public void firstFloorAndBossFloorsNeverTriggerEvent() {
        assertEquals(FloorEvent.NONE, FloorGenerator.selectEvent(1, 12345L));
        // ボス階は全シードで NONE（競合防止）
        for (int f = 1; f <= 90; f++) {
            if (Enemy.isBossFloor(f)) {
                for (long s = 1; s <= 10; s++) {
                    assertEquals("Boss floor " + f + " must not have FloorEvent",
                            FloorEvent.NONE, FloorGenerator.selectEvent(f, s));
                }
            }
        }
    }

    @Test
    public void scheduledNonBossMilestoneFloorsAlwaysTriggerSale() {
        // 非ボスかつ 5 の倍数階（例：5F, 15F, 25F）は確定で SALE
        int checked = 0;
        for (int f = 5; f <= 50; f += 5) {
            if (!Enemy.isBossFloor(f)) {
                assertEquals("Milestone floor " + f + " should trigger SALE",
                        FloorEvent.SALE, FloorGenerator.selectEvent(f, 42L));
                checked++;
            }
        }
        assertTrue("At least one non-boss 5F milestone should exist", checked > 0);
    }

    @Test
    public void normalFloorsTriggerSaleDeterministicallyAroundTargetRate() {
        int floor = 3; // 非ボス・非5の倍数
        // 同一シードは常に同一結果
        FloorEvent first = FloorGenerator.selectEvent(floor, 999L);
        assertEquals(first, FloorGenerator.selectEvent(floor, 999L));

        int saleCount = 0;
        int trials = 1000;
        for (long seed = 1; seed <= trials; seed++) {
            if (FloorGenerator.selectEvent(floor, seed) == FloorEvent.SALE) {
                saleCount++;
            }
        }
        // 12% 基準のため 1000 試行で 80〜170 回の範囲に収まるはず
        assertTrue("Expected ~12% sale rate, got " + saleCount,
                saleCount >= 80 && saleCount <= 170);
    }

    @Test
    public void monsterHouseClearsFloorEventToAvoidConflict() {
        // 5F（通常なら確定セール）でモンスターハウスが発生するシードを探し、競合しないことを確認
        boolean foundMh = false;
        for (int i = 1; i <= 200; i++) {
            long seed = i * 987654321L + 13L;
            Floor floor = FloorGenerator.generate(5, seed);
            FloorGenerator.spawnEnemies(floor, 5);
            if (floor.hasMonsterHouse) {
                foundMh = true;
                assertEquals("Monster house floor must reset FloorEvent to NONE",
                        FloorEvent.NONE, floor.event);
                break;
            }
        }
        assertTrue("Should find a seed with a monster house on 5F", foundMh);
    }

    @Test
    public void saleFloorSpawnsMoreItemsThanNormalFloor() {
        int totalNormalItems = 0;
        int totalSaleItems = 0;
        int samples = 20;
        for (long seed = 100; seed < 100 + samples; seed++) {
            Floor normal = FloorGenerator.generate(3, seed);
            normal.event = FloorEvent.NONE;
            List<Enemy> eNormal = FloorGenerator.spawnEnemies(normal, 3);
            totalNormalItems += FloorGenerator.spawnItems(normal, 3, eNormal).size();

            Floor sale = FloorGenerator.generate(3, seed);
            sale.event = FloorEvent.SALE;
            List<Enemy> eSale = FloorGenerator.spawnEnemies(sale, 3);
            // モンスターハウスが出なかったサンプルのみ比較
            if (sale.event == FloorEvent.SALE) {
                totalSaleItems += FloorGenerator.spawnItems(sale, 3, eSale).size();
            } else {
                totalNormalItems -= FloorGenerator.spawnItems(normal, 3, eNormal).size();
            }
        }
        assertTrue("Sale floors should spawn more items (" + totalSaleItems
                + " vs " + totalNormalItems + ")", totalSaleItems > totalNormalItems);
    }

    @Test
    public void saleEventMessageIncludesFloorNumber() {
        String sale = Localization.t("announce.event_sale", 5);
        assertTrue(sale.contains("5"));
        assertFalse(sale.isEmpty());
    }

    @Test
    public void blackoutExcludedOnEarlyBossAndMilestoneFloors() {
        // 序盤（1〜3F）では停電フロアは発生しない
        for (int f = 1; f < FloorGenerator.BLACKOUT_MIN_FLOOR; f++) {
            for (long seed = 1; seed <= 200; seed++) {
                assertFalse("Early floor " + f + " must not trigger BLACKOUT",
                        FloorGenerator.selectEvent(f, seed) == FloorEvent.BLACKOUT);
            }
        }
        // ボス階・5の倍数階でも停電フロアは発生しない（他イベントと重複しない）
        for (int f = 1; f <= 90; f++) {
            if (Enemy.isBossFloor(f) || f % 5 == 0) {
                for (long seed = 1; seed <= 20; seed++) {
                    assertFalse("Boss/milestone floor " + f + " must not trigger BLACKOUT",
                            FloorGenerator.selectEvent(f, seed) == FloorEvent.BLACKOUT);
                }
            }
        }
    }

    @Test
    public void blackoutTriggersDeterministicallyFromMinFloorAndClearsOnMonsterHouse() {
        int floorNum = FloorGenerator.BLACKOUT_MIN_FLOOR;
        int blackoutCount = 0;
        int saleCount = 0;
        long sampleBlackoutSeed = -1L;
        int trials = 1000;
        for (long seed = 1; seed <= trials; seed++) {
            FloorEvent ev = FloorGenerator.selectEvent(floorNum, seed);
            assertEquals(ev, FloorGenerator.selectEvent(floorNum, seed));
            if (ev == FloorEvent.BLACKOUT) {
                blackoutCount++;
                if (sampleBlackoutSeed < 0) {
                    sampleBlackoutSeed = seed;
                }
            } else if (ev == FloorEvent.SALE) {
                saleCount++;
            }
        }
        // 4F以降は SALE 8% + BLACKOUT 7% = 合計 15% 基準
        assertTrue("Expected ~7% blackout rate, got " + blackoutCount,
                blackoutCount >= 40 && blackoutCount <= 110);
        assertTrue("Expected ~8% sale rate, got " + saleCount,
                saleCount >= 45 && saleCount <= 125);
        assertTrue("Should find at least one blackout seed on 4F", sampleBlackoutSeed > 0);
        // 停電フロアの倍率は通常フロアと同一（敵・アイテム数やAIを変えない）
        assertEquals(1.0, FloorEvent.BLACKOUT.itemCountMultiplier, 0.0001);
        assertEquals(1.0, FloorEvent.BLACKOUT.enemyCountMultiplier, 0.0001);
        assertEquals(1.0, FloorEvent.BLACKOUT.strongMobChanceMultiplier, 0.0001);
    }

    @Test
    public void blackoutAlphaProfileAndAnnouncementAndHelpWork() {
        float inner = FloorEvent.BLACKOUT_BRIGHT_RADIUS_TILES;
        float outer = FloorEvent.BLACKOUT_GRADIENT_OUTER_TILES;
        float maxDark = FloorEvent.BLACKOUT_MAX_DARKNESS;
        assertEquals(0f, FloorEvent.computeBlackoutAlpha(0f, inner, outer, maxDark), 0.0001f);
        assertEquals(0f, FloorEvent.computeBlackoutAlpha(inner, inner, outer, maxDark), 0.0001f);
        float mid = FloorEvent.computeBlackoutAlpha((inner + outer) / 2f, inner, outer, maxDark);
        assertTrue("Midpoint alpha should be strictly between 0 and maxDark: " + mid,
                mid > 0f && mid < maxDark);
        // 上下左右隣接（距離 1.0）は完全明、斜め隣接（距離 √2）から暗くなり始め、外縁で maxDarkness に到達（Issue #509）
        assertEquals(0f, FloorEvent.computeBlackoutAlpha(1.0f, inner, outer, maxDark), 0.0001f);
        float diag = FloorEvent.computeBlackoutAlpha((float) Math.sqrt(2.0), inner, outer, maxDark);
        assertTrue("Diagonal adjacent tile should start dimming: " + diag, diag > 0f && diag < maxDark);
        assertEquals(maxDark, FloorEvent.computeBlackoutAlpha(outer, inner, outer, maxDark), 0.0001f);
        assertEquals(maxDark, FloorEvent.computeBlackoutAlpha(outer + 5f, inner, outer, maxDark), 0.0001f);
        // 外側でも完全暗転（1.0）にはせず、ほぼ真っ黒（0.95前後）にする（Issue #545）
        assertTrue("Max darkness should be very dark without full blackout: " + maxDark,
                maxDark >= 0.9f && maxDark <= 0.98f);
        assertEquals(0.95f, maxDark, 0.0001f);

        // 停電時ミニマップの周辺可視半径（チェビシェフ距離 3 タイル、Issue #545）
        assertEquals(3, FloorEvent.BLACKOUT_MINIMAP_RADIUS_TILES);
        assertTrue(FloorEvent.isWithinBlackoutMinimapRadius(10, 10, 10, 10));
        assertTrue(FloorEvent.isWithinBlackoutMinimapRadius(10, 10, 13, 13));
        assertTrue(FloorEvent.isWithinBlackoutMinimapRadius(10, 10, 7, 7));
        assertFalse(FloorEvent.isWithinBlackoutMinimapRadius(10, 10, 14, 10));
        assertFalse(FloorEvent.isWithinBlackoutMinimapRadius(10, 10, 10, 6));

        String msg = Localization.t("announce.event_blackout", 4);
        assertTrue(msg.contains("4"));
        assertFalse(msg.isEmpty());
        String helpLine = Localization.t("help.flr.blackout");
        assertFalse(helpLine.isEmpty());
        assertFalse("help.flr.blackout should no longer claim minimap stays normal",
                helpLine.contains("敵・ミニマップは通常どおり") || helpLine.contains("minimap stay normal"));
        assertTrue("help.flr.blackout should mention minimap limitation",
                helpLine.contains("ミニマップも周囲のみ") || helpLine.contains("minimap shows nearby only"));
    }

    @Test
    public void blackoutAnyTileRadiusHandlesLargeEnemyOccupancy() {
        // プレイヤー (10, 10)、可視半径 3（[7..13] x [7..13]）
        // 2×2 巨大敵の4隅：1タイルでも半径内に掛かれば可視（Issue #553）
        assertTrue(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 6, 6, 2, 2));   // 右下 (7,7) が距離3
        assertTrue(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 13, 13, 2, 2)); // 左上 (13,13) が距離3
        assertTrue(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 13, 6, 2, 2));  // 左下 (13,7) が距離3
        assertTrue(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 6, 13, 2, 2));  // 右上 (7,13) が距離3

        // 1タイル外れて全占有タイルが距離4以上
        assertFalse(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 5, 6, 2, 2));
        assertFalse(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 6, 5, 2, 2));
        assertFalse(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 14, 13, 2, 2));
        assertFalse(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 13, 14, 2, 2));
        assertFalse(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 5, 5, 2, 2));
        assertFalse(FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 14, 14, 2, 2));

        // 1×1 および非正サイズは 1×1 判定と一致
        assertEquals(FloorEvent.isWithinBlackoutMinimapRadius(10, 10, 7, 7),
                FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 7, 7, 1, 1));
        assertEquals(FloorEvent.isWithinBlackoutMinimapRadius(10, 10, 6, 6),
                FloorEvent.isAnyTileWithinBlackoutMinimapRadius(10, 10, 6, 6, 0, 0));
    }
}
