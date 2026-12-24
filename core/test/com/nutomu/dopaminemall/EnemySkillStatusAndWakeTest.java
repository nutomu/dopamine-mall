package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue #396:
 * 1. 敵スキルによる状態異常付与（歪みクレーマーの混乱、逃げ出した蛇の毒、本物の怪人の毒・麻痺）が
 *    共通ヘルパー経由で状態アクセントカラー付き通知・ログ記録・{@code status_applied_player} 記録を行うこと。
 * 2. 歪んだ戦隊ヒーロー（{@code INDISCRIMINATE_JUSTICE}）の味方誤爆ダメージで睡眠中の敵の睡眠が解除され、
 *    視界内のみ {@code msg.status_woke} を通知する前提の判定が正しく動くこと。
 */
public class EnemySkillStatusAndWakeTest {

    @Test
    public void enemySkillConfusionAppliesAccentColorLogAndEvent() {
        StatusEffect.Holder status = new StatusEffect.Holder();
        NotificationBanner banner = new NotificationBanner();
        MessageLog log = new MessageLog();
        List<String> recentEvents = new ArrayList<String>();
        String msg = Localization.t("msg.complainer_shout_confuse", "歪みクレーマー", 15);

        String shown = MallScreen.applyPlayerStatusWithNotification(
                status, StatusEffect.Kind.CONFUSION, StatusEffect.Kind.CONFUSION.defaultDuration,
                msg, banner, log, 25, recentEvents);

        assertTrue("混乱が付与されること", status.has(StatusEffect.Kind.CONFUSION));
        assertEquals(StatusEffect.Kind.CONFUSION.defaultDuration, status.remaining(StatusEffect.Kind.CONFUSION));
        assertEquals(msg, shown);
        assertEquals(msg, banner.statusMessage());

        float[] expected = NotificationBanner.statusBorderColor(StatusEffect.Kind.CONFUSION);
        assertEquals(expected[0], banner.statusAccentR(), 1e-4f);
        assertEquals(expected[1], banner.statusAccentG(), 1e-4f);
        assertEquals(expected[2], banner.statusAccentB(), 1e-4f);

        assertEquals(1, log.size());
        MessageLog.Entry entry = log.get(0);
        assertEquals(25, entry.floorNumber);
        assertEquals(msg, entry.text);
        assertEquals(expected[0], entry.r, 1e-4f);
        assertEquals(expected[1], entry.g, 1e-4f);
        assertEquals(expected[2], entry.b, 1e-4f);

        assertEquals(1, recentEvents.size());
        assertEquals("status_applied_player", recentEvents.get(0));
    }

    @Test
    public void enemySkillPoisonAndParalysisApplyRespectiveAccentColorsAndEvents() {
        StatusEffect.Holder status = new StatusEffect.Holder();
        NotificationBanner banner = new NotificationBanner();
        MessageLog log = new MessageLog();
        List<String> recentEvents = new ArrayList<String>();

        // 逃げ出した蛇：毒
        String poisonMsg = Localization.t("msg.enemy_status_inflict",
                "逃げ出した蛇", StatusEffect.Kind.POISON.label());
        MallScreen.applyPlayerStatusWithNotification(
                status, StatusEffect.Kind.POISON, StatusEffect.Kind.POISON.defaultDuration,
                poisonMsg, banner, log, 32, recentEvents);

        assertTrue(status.has(StatusEffect.Kind.POISON));
        float[] poisonColor = NotificationBanner.statusBorderColor(StatusEffect.Kind.POISON);
        assertEquals(poisonMsg, banner.statusMessage());
        assertEquals(poisonColor[0], banner.statusAccentR(), 1e-4f);
        assertEquals(poisonColor[1], banner.statusAccentG(), 1e-4f);
        assertEquals(poisonColor[2], banner.statusAccentB(), 1e-4f);

        // 本物の怪人：麻痺
        String paralysisMsg = Localization.t("msg.enemy_status_inflict",
                "本物の怪人", StatusEffect.Kind.PARALYSIS.label());
        MallScreen.applyPlayerStatusWithNotification(
                status, StatusEffect.Kind.PARALYSIS, StatusEffect.Kind.PARALYSIS.defaultDuration,
                paralysisMsg, banner, log, 32, recentEvents);

        assertTrue(status.has(StatusEffect.Kind.PARALYSIS));
        float[] paralysisColor = NotificationBanner.statusBorderColor(StatusEffect.Kind.PARALYSIS);
        assertEquals(2, log.size());
        assertEquals(paralysisMsg, log.get(1).text);
        assertEquals(paralysisColor[0], log.get(1).r, 1e-4f);
        assertEquals(paralysisColor[1], log.get(1).g, 1e-4f);
        assertEquals(paralysisColor[2], log.get(1).b, 1e-4f);

        assertEquals(2, recentEvents.size());
        assertEquals("status_applied_player", recentEvents.get(0));
        assertEquals("status_applied_player", recentEvents.get(1));
    }

    @Test
    public void applyPlayerStatusTrimsRecentEventsToTen() {
        StatusEffect.Holder status = new StatusEffect.Holder();
        NotificationBanner banner = new NotificationBanner();
        MessageLog log = new MessageLog();
        List<String> recentEvents = new ArrayList<String>();
        for (int i = 0; i < 10; i++) {
            recentEvents.add("event_" + i);
        }

        MallScreen.applyPlayerStatusWithNotification(
                status, StatusEffect.Kind.POISON, 5,
                Localization.t("msg.status_applied_player", StatusEffect.Kind.POISON.label()),
                banner, log, 1, recentEvents);

        assertEquals(10, recentEvents.size());
        assertEquals("event_1", recentEvents.get(0));
        assertEquals("status_applied_player", recentEvents.get(9));
    }

    @Test
    public void wakeEnemyFromDamageClearsSleepOnSurvivingDamagedEnemy() {
        Enemy sleepingEnemy = new Enemy(Enemy.Kind.PART_TIMER, 5, 5, 10);
        sleepingEnemy.status.apply(StatusEffect.Kind.SLEEP, 4, false);
        assertTrue(sleepingEnemy.isAlive());
        assertTrue(sleepingEnemy.status.has(StatusEffect.Kind.SLEEP));

        boolean woke = MallScreen.wakeEnemyFromDamage(sleepingEnemy, 5);

        assertTrue("生存中の睡眠敵がダメージを受けたら睡眠解除されること", woke);
        assertFalse("SLEEPが解除されていること", sleepingEnemy.status.has(StatusEffect.Kind.SLEEP));
        assertNotNull(Localization.t("msg.status_woke", sleepingEnemy.label()));
    }

    @Test
    public void wakeEnemyFromDamageDoesNotWakeWhenDeadOrZeroDamageOrNotSleeping() {
        // 撃破済み（HP <= 0）
        Enemy defeated = new Enemy(Enemy.Kind.PART_TIMER, 5, 5, 1);
        defeated.hp = 0;
        defeated.status.apply(StatusEffect.Kind.SLEEP, 4, false);
        assertFalse("撃破済み敵には睡眠解除を行わないこと",
                MallScreen.wakeEnemyFromDamage(defeated, 10));

        // 0ダメージ
        Enemy zeroDmg = new Enemy(Enemy.Kind.PART_TIMER, 5, 5, 10);
        zeroDmg.status.apply(StatusEffect.Kind.SLEEP, 4, false);
        assertFalse("0ダメージでは睡眠解除しないこと",
                MallScreen.wakeEnemyFromDamage(zeroDmg, 0));
        assertTrue(zeroDmg.status.has(StatusEffect.Kind.SLEEP));

        // 睡眠以外の状態異常（毒・混乱）のみ
        Enemy poisoned = new Enemy(Enemy.Kind.PART_TIMER, 5, 5, 10);
        poisoned.status.apply(StatusEffect.Kind.POISON, 5, false);
        poisoned.status.apply(StatusEffect.Kind.CONFUSION, 3, false);
        assertFalse("睡眠していない敵はfalseを返すこと",
                MallScreen.wakeEnemyFromDamage(poisoned, 5));
        assertTrue("他状態異常（毒）が維持されること", poisoned.status.has(StatusEffect.Kind.POISON));
        assertTrue("他状態異常（混乱）が維持されること", poisoned.status.has(StatusEffect.Kind.CONFUSION));

        // null安全
        assertFalse(MallScreen.wakeEnemyFromDamage(null, 5));
    }
}
