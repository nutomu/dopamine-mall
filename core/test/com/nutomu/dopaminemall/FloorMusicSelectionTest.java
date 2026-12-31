package com.nutomu.dopaminemall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * 中層フロアBGM（BGM0401 Mall Fog、51〜80F）の切り替え単体テスト。
 * 上層81F〜は上層BGM未決定のため従来の dungeon.ogg フォールバック。
 */
public class FloorMusicSelectionTest {

    @Test
    public void lowerFloorsPlayLowerTrack() {
        assertEquals(MallScreen.FloorMusicTrack.LOWER, MallScreen.floorMusicTrack(1));
        assertEquals(MallScreen.FloorMusicTrack.LOWER, MallScreen.floorMusicTrack(50));
    }

    @Test
    public void middleFloorsPlayMiddleTrack() {
        assertEquals(MallScreen.FloorMusicTrack.MIDDLE, MallScreen.floorMusicTrack(51));
        assertEquals(MallScreen.FloorMusicTrack.MIDDLE, MallScreen.floorMusicTrack(65));
        assertEquals(MallScreen.FloorMusicTrack.MIDDLE, MallScreen.floorMusicTrack(80));
    }

    @Test
    public void upperFloorsKeepDungeonFallback() {
        assertEquals(MallScreen.FloorMusicTrack.DUNGEON, MallScreen.floorMusicTrack(81));
        assertEquals(MallScreen.FloorMusicTrack.DUNGEON, MallScreen.floorMusicTrack(90));
        assertEquals(MallScreen.FloorMusicTrack.DUNGEON, MallScreen.floorMusicTrack(99));
    }
}
