package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #388: 主人公の倍速（HASTE）中における敵ターン実行／スキップと
 * 状態異常持続・毒ダメージ・フロア滞在ターン・HASTEトグルリセットの単体テスト。
 */
public class HasteEnemyTurnTickTest {

    @Test
    public void skippedEnemyTurnUnderHasteDoesNotTickEnemyStatusPoisonOrTurnsOnFloor() {
        StatusEffect.Holder playerStatus = new StatusEffect.Holder();
        playerStatus.apply(StatusEffect.Kind.HASTE, 5, false);
        Enemy enemy = new Enemy(Enemy.Kind.PART_TIMER, 5, 5, 100, 10, 5);
        enemy.status.apply(StatusEffect.Kind.SLEEP, 3, false);
        enemy.status.apply(StatusEffect.Kind.POISON, 4, false);

        int turnsOnFloor = 10;
        boolean hasteToggle = false;

        // 1行動目：敵ターン実行（toggle: false -> true）
        boolean hasHaste = playerStatus.has(StatusEffect.Kind.HASTE);
        hasteToggle = MallScreen.nextPlayerHasteToggle(hasHaste, hasteToggle);
        assertTrue("First HASTE action should execute enemy turn",
                MallScreen.shouldExecuteEnemyTurn(hasHaste, hasteToggle));
        turnsOnFloor = MallScreen.advanceTurnsOnFloor(turnsOnFloor, true);
        MallScreen.EnemyStatusTickResult firstEnemyTick = MallScreen.tickEnemyStatusOnce(enemy);
        assertEquals(2, firstEnemyTick.poisonDamage);
        assertEquals(98, enemy.hp);
        assertEquals(2, enemy.status.remaining(StatusEffect.Kind.SLEEP));
        assertEquals(3, enemy.status.remaining(StatusEffect.Kind.POISON));
        assertEquals(11, turnsOnFloor);
        MallScreen.PlayerStatusTickResult firstPlayerTick =
                MallScreen.tickPlayerStatusOnce(playerStatus, 100, 100, hasteToggle);
        hasteToggle = firstPlayerTick.nextHasteToggle;
        assertEquals(4, playerStatus.remaining(StatusEffect.Kind.HASTE));

        // 2行動目：敵ターンスキップ（toggle: true -> false）
        hasHaste = playerStatus.has(StatusEffect.Kind.HASTE);
        hasteToggle = MallScreen.nextPlayerHasteToggle(hasHaste, hasteToggle);
        boolean executeEnemyTurn = MallScreen.shouldExecuteEnemyTurn(hasHaste, hasteToggle);
        assertFalse("Second HASTE action should skip enemy turn", executeEnemyTurn);
        turnsOnFloor = MallScreen.advanceTurnsOnFloor(turnsOnFloor, executeEnemyTurn);
        if (executeEnemyTurn) {
            MallScreen.tickEnemyStatusOnce(enemy);
        }
        // スキップ回では敵の状態異常持続・毒ダメージ・フロア滞在ターンがいずれも進まない
        assertEquals(98, enemy.hp);
        assertEquals(2, enemy.status.remaining(StatusEffect.Kind.SLEEP));
        assertEquals(3, enemy.status.remaining(StatusEffect.Kind.POISON));
        assertEquals(11, turnsOnFloor);

        // 一方、主人公側の HASTE 持続は毎行動進む
        MallScreen.PlayerStatusTickResult secondPlayerTick =
                MallScreen.tickPlayerStatusOnce(playerStatus, 100, 100, hasteToggle);
        hasteToggle = secondPlayerTick.nextHasteToggle;
        assertEquals(3, playerStatus.remaining(StatusEffect.Kind.HASTE));
        assertFalse(hasteToggle);
    }

    @Test
    public void executedEnemyTurnUnderHasteTicksEnemyStatusPoisonAndDefeat() {
        Enemy enemy = new Enemy(Enemy.Kind.PART_TIMER, 5, 5, 100, 10, 5);
        enemy.status.apply(StatusEffect.Kind.PARALYSIS, 1, false);
        enemy.status.apply(StatusEffect.Kind.POISON, 2, false);
        enemy.hp = 2; // maxHp=100 の毒ダメージ2で撃破される境界

        MallScreen.EnemyStatusTickResult fatalTick = MallScreen.tickEnemyStatusOnce(enemy);
        assertEquals(2, fatalTick.poisonDamage);
        assertTrue(fatalTick.defeatedByPoison);
        assertFalse(enemy.isAlive());

        // 生存敵では状態異常期限切れも通常どおり返る
        Enemy survivor = new Enemy(Enemy.Kind.PART_TIMER, 6, 5, 100, 10, 5);
        survivor.status.apply(StatusEffect.Kind.PARALYSIS, 1, false);
        survivor.status.apply(StatusEffect.Kind.POISON, 2, false);
        MallScreen.EnemyStatusTickResult normalTick = MallScreen.tickEnemyStatusOnce(survivor);
        assertEquals(2, normalTick.poisonDamage);
        assertFalse(normalTick.defeatedByPoison);
        assertEquals(98, survivor.hp);
        assertFalse(survivor.status.has(StatusEffect.Kind.PARALYSIS));
        assertEquals(1, survivor.status.remaining(StatusEffect.Kind.POISON));
        assertTrue(normalTick.expired.contains(StatusEffect.Kind.PARALYSIS));
    }

    @Test
    public void playerHastePoisonAndDopamineAdvanceEveryActionAndToggleResetsOnExpiry() {
        StatusEffect.Holder playerStatus = new StatusEffect.Holder();
        playerStatus.apply(StatusEffect.Kind.HASTE, 5, false);
        playerStatus.apply(StatusEffect.Kind.POISON, 5, false);

        int playerHp = 100;
        int playerMaxHp = 100;
        float dopamine = 100f;
        boolean hasteToggle = false;
        int enemyTurnsExecuted = 0;
        int turnsOnFloor = 0;

        // 5ターンの倍速を全行動ぶん進める（1,3,5回目が敵ターン実行、2,4回目が敵ターンスキップ）
        for (int step = 1; step <= 5; step++) {
            boolean hasHaste = playerStatus.has(StatusEffect.Kind.HASTE);
            hasteToggle = MallScreen.nextPlayerHasteToggle(hasHaste, hasteToggle);
            boolean executeEnemy = MallScreen.shouldExecuteEnemyTurn(hasHaste, hasteToggle);
            if (executeEnemy) {
                enemyTurnsExecuted++;
            }
            turnsOnFloor = MallScreen.advanceTurnsOnFloor(turnsOnFloor, executeEnemy);

            MallScreen.PlayerStatusTickResult pRes =
                    MallScreen.tickPlayerStatusOnce(playerStatus, playerHp, playerMaxHp, hasteToggle);
            assertEquals(2, pRes.poisonDamage);
            assertFalse(pRes.fatalPoison);
            playerHp = pRes.nextHp;
            hasteToggle = pRes.nextHasteToggle;
            dopamine -= GameRules.dopamineDecayPerTurn(dopamine);
        }

        // 主人公の毒とDP減衰は5行動すべてで進む
        assertEquals(90, playerHp);
        assertTrue("Dopamine should decay on every player action", dopamine < 100f);
        assertFalse(playerStatus.has(StatusEffect.Kind.HASTE));
        assertFalse(playerStatus.has(StatusEffect.Kind.POISON));
        // 敵ターン実行回数およびフロア滞在ターンは5行動中3回のみ
        assertEquals(3, enemyTurnsExecuted);
        assertEquals(3, turnsOnFloor);
        // 5回目終了時に HASTE が解除されたため、トグルは false にリセットされている
        assertFalse("playerHasteToggle must reset to false when HASTE expires", hasteToggle);

        // 再付与時もトグルを持ち越さず 1回目実行 -> 2回目スキップになる
        playerStatus.apply(StatusEffect.Kind.HASTE, 5, false);
        hasteToggle = MallScreen.nextPlayerHasteToggle(true, hasteToggle);
        assertTrue(MallScreen.shouldExecuteEnemyTurn(true, hasteToggle));
        hasteToggle = MallScreen.nextPlayerHasteToggle(true, hasteToggle);
        assertFalse(MallScreen.shouldExecuteEnemyTurn(true, hasteToggle));
    }

    @Test
    public void nonHasteResetsToggleAndAlwaysExecutesEnemyTurn() {
        // 例えば SLOW 上書き等で HASTE が消えた直後にトグルが true のままでも、
        // 非倍速時は false へリセットされ敵ターンが実行される
        boolean nextToggle = MallScreen.nextPlayerHasteToggle(false, true);
        assertFalse(nextToggle);
        assertTrue(MallScreen.shouldExecuteEnemyTurn(false, nextToggle));
    }

    @Test
    public void skippedEnemyTurnUnderHasteTicksPlayerHealFloorOnlyNotEnemyHealOrTemporarySlippery() {
        Floor floor = new Floor(FloorType.TENANT, 10, 10);
        floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 2, 2));
        floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 4, 2));
        floor.markEnemySlippery(6, 2, 2);

        Enemy enemy = new Enemy(Enemy.Kind.PART_TIMER, 4, 2, 100, 10, 5);
        enemy.hp = 50;
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(enemy);

        MallScreen.FloorGimmickTickResult res = MallScreen.tickFloorGimmicksOnce(
                floor, 2, 2, 60, 100, enemies, false);

        int expectedPlayerHeal = GimmickLogic.healFloorAmount(
                100, MallScreen.HEAL_FLOOR_FRACTION_PER_TURN);
        assertEquals(expectedPlayerHeal, res.playerHeal);
        assertEquals(0f, res.playerDpGain, 0.0001f);
        // スキップ回では敵の回復床回復・一時滑る床カウントダウンは進まない
        assertEquals(0, res.enemiesHealed);
        assertEquals(50, enemy.hp);
        assertEquals(0, res.expiredSlipperyTiles);
        assertTrue(floor.slippery[6][2]);
        assertEquals(2, floor.slipperyRemainingTurns[6][2]);
    }

    @Test
    public void skippedEnemyTurnUnderHasteTicksPlayerDpFloorOnly() {
        Floor floor = new Floor(FloorType.TENANT, 10, 10);
        floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.DP, 2, 2));
        floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 4, 2));
        floor.markEnemySlippery(6, 2, 1);

        Enemy enemy = new Enemy(Enemy.Kind.PART_TIMER, 4, 2, 100, 10, 5);
        enemy.hp = 50;
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(enemy);

        MallScreen.FloorGimmickTickResult res = MallScreen.tickFloorGimmicksOnce(
                floor, 2, 2, 80, 100, enemies, false);

        assertEquals(0, res.playerHeal);
        assertEquals(MallScreen.DP_FLOOR_PER_TURN, res.playerDpGain, 0.0001f);
        assertEquals(0, res.enemiesHealed);
        assertEquals(50, enemy.hp);
        assertEquals(0, res.expiredSlipperyTiles);
        assertTrue(floor.slippery[6][2]);
        assertEquals(1, floor.slipperyRemainingTurns[6][2]);
    }

    @Test
    public void executedEnemyTurnTicksPlayerAndEnemyHealFloorAndTemporarySlippery() {
        Floor floor = new Floor(FloorType.TENANT, 10, 10);
        floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 2, 2));
        floor.gimmicks.add(new Floor.Gimmick(Floor.GimmickKind.HEAL, 4, 2));
        floor.markEnemySlippery(6, 2, 2);

        Enemy enemy = new Enemy(Enemy.Kind.PART_TIMER, 4, 2, 100, 10, 5);
        enemy.hp = 50;
        List<Enemy> enemies = new ArrayList<Enemy>();
        enemies.add(enemy);

        int expectedHeal = GimmickLogic.healFloorAmount(
                100, MallScreen.HEAL_FLOOR_FRACTION_PER_TURN);

        // 1回目の敵ターン実行回：主人公回復・敵回復・一時滑る床カウントダウン（2 -> 1）
        MallScreen.FloorGimmickTickResult first = MallScreen.tickFloorGimmicksOnce(
                floor, 2, 2, 60, 100, enemies, true);
        assertEquals(expectedHeal, first.playerHeal);
        assertEquals(1, first.enemiesHealed);
        assertEquals(50 + expectedHeal, enemy.hp);
        assertEquals(0, first.expiredSlipperyTiles);
        assertTrue(floor.slippery[6][2]);
        assertEquals(1, floor.slipperyRemainingTurns[6][2]);

        // 2回目の敵ターン実行回：敵再回復・一時滑る床カウントダウン（1 -> 0 で解除）
        MallScreen.FloorGimmickTickResult second = MallScreen.tickFloorGimmicksOnce(
                floor, 2, 2, 60 + expectedHeal, 100, enemies, true);
        assertEquals(expectedHeal, second.playerHeal);
        assertEquals(1, second.enemiesHealed);
        assertEquals(50 + expectedHeal * 2, enemy.hp);
        assertEquals(1, second.expiredSlipperyTiles);
        assertFalse(floor.slippery[6][2]);
        assertEquals(0, floor.slipperyRemainingTurns[6][2]);
    }
}
