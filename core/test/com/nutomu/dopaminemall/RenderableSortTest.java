package com.nutomu.dopaminemall;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * {@link MallScreen#sortRenderables()} の回帰テスト（Issue #621）。
 */
public class RenderableSortTest {

    private static MallScreen.Renderable make(float footY, int kind, float footX, int id, int marker) {
        MallScreen.Renderable r = new MallScreen.Renderable();
        r.footY = footY;
        r.kind = kind;
        r.footX = footX;
        r.id = id;
        r.x = marker;
        return r;
    }

    @Test
    public void sortRenderablesMatchesCollectionsSortAndPreservesStability() {
        MallScreen screen = new MallScreen(null);
        List<MallScreen.Renderable> expected = new ArrayList<MallScreen.Renderable>();

        MallScreen.Renderable[] samples = new MallScreen.Renderable[] {
                make(10f, 1, 5f, 2, 100),
                make(20f, 2, 3f, 1, 101),
                make(10f, 1, 5f, 2, 102), // 完全同値（安定ソート確認）
                make(10f, 0, 9f, 9, 103),
                make(10f, 1, 2f, 8, 104),
                make(10f, 1, 5f, 1, 105),
                make(10f, 1, 5f, 2, 106)  // 完全同値（安定ソート確認）
        };

        for (int i = 0; i < samples.length; i++) {
            expected.add(samples[i]);
            screen.renderables.add(samples[i]);
        }

        Collections.sort(expected, MallScreen.RENDERABLE_ORDER);
        screen.sortRenderables();

        assertEquals(expected.size(), screen.renderables.size());
        for (int i = 0; i < expected.size(); i++) {
            assertSame("index " + i + " の順序・安定性が Collections.sort と一致すること",
                    expected.get(i), screen.renderables.get(i));
        }

        for (int i = 0; i < screen.renderableSortBuf.length; i++) {
            assertNull("書き戻し後はソートバッファの参照を null クリアすること",
                    screen.renderableSortBuf[i]);
        }
    }

    @Test
    public void sortRenderablesGrowsBufferBeyondInitialCapacity() {
        MallScreen screen = new MallScreen(null);
        int initialCap = screen.renderableSortBuf.length;
        int count = initialCap + 25;
        List<MallScreen.Renderable> expected = new ArrayList<MallScreen.Renderable>(count);

        for (int i = 0; i < count; i++) {
            float footY = (i * 17) % 100;
            MallScreen.Renderable r = make(footY, i % 3, i % 11, i, i);
            expected.add(r);
            screen.renderables.add(r);
        }

        Collections.sort(expected, MallScreen.RENDERABLE_ORDER);
        screen.sortRenderables();

        assertTrue("初期容量を超えた場合にバッファが動的拡張されること",
                screen.renderableSortBuf.length >= count);
        for (int i = 0; i < count; i++) {
            assertSame(expected.get(i), screen.renderables.get(i));
            assertNull(screen.renderableSortBuf[i]);
        }
    }
}
