package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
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
    public void saleAnnouncementDiffersFromDefaultWelcome() {
        String normal = Announcements.welcome(5, FloorEvent.NONE);
        String sale = Announcements.welcome(5, FloorEvent.SALE);
        assertNotEquals(normal, sale);
        assertTrue(sale.contains("5"));
    }
}
