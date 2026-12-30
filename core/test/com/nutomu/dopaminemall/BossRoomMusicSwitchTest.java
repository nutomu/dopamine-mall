package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #753（ボス BGM はボス部屋入室時に切り替える）の単体テスト。
 */
public class BossRoomMusicSwitchTest {

    @Test
    public void bossMusicPlaysOnlyAfterEnteringBossRoomWhenRoomExists() {
        // ボス部屋あり・未入室 → 通常BGM
        assertFalse(MallScreen.shouldPlayBossMusic(true, true, true, false));
        // ボス部屋あり・入室済み・ボス生存 → ボスBGM
        assertTrue(MallScreen.shouldPlayBossMusic(true, true, true, true));
        // ボス撃破後は通常BGMに戻る
        assertFalse(MallScreen.shouldPlayBossMusic(true, false, true, true));
        assertFalse(MallScreen.shouldPlayBossMusic(true, false, true, false));
        // 通常フロアでは鳴らない
        assertFalse(MallScreen.shouldPlayBossMusic(false, true, true, true));
        assertFalse(MallScreen.shouldPlayBossMusic(false, true, false, false));
    }

    @Test
    public void fallbackToBossMusicImmediatelyWhenNoBossRoom() {
        // hasBossRoom=false の階は従来どおり入場時点でボスBGM
        assertTrue(MallScreen.shouldPlayBossMusic(true, true, false, false));
        assertTrue(MallScreen.shouldPlayBossMusic(true, true, false, true));
        // 撃破後は通常BGMに戻る
        assertFalse(MallScreen.shouldPlayBossMusic(true, false, false, false));
    }

    @Test
    public void serializedBossRoomActivatedFlagMatchesMusicDecision() {
        GameStateSerializer serializer = new GameStateSerializer();
        Floor floor = new Floor(FloorType.TENANT, 10, 10);
        floor.hasBossRoom = true;
        floor.bossRoomX0 = 1;
        floor.bossRoomY0 = 1;
        floor.bossRoomX1 = 4;
        floor.bossRoomY1 = 4;

        GameStateSerializer.Snapshot beforeEntry = new GameStateSerializer.Snapshot();
        beforeEntry.floor = floor;
        beforeEntry.bossRoomActivated = false;
        String jsonBefore = serializer.serialize(beforeEntry);
        assertTrue(jsonBefore.contains("\"activated\":false"));
        assertFalse(MallScreen.shouldPlayBossMusic(true, true, floor.hasBossRoom, beforeEntry.bossRoomActivated));

        GameStateSerializer.Snapshot afterEntry = new GameStateSerializer.Snapshot();
        afterEntry.floor = floor;
        afterEntry.bossRoomActivated = true;
        String jsonAfter = serializer.serialize(afterEntry);
        assertTrue(jsonAfter.contains("\"activated\":true"));
        assertTrue(MallScreen.shouldPlayBossMusic(true, true, floor.hasBossRoom, afterEntry.bossRoomActivated));
    }
}
