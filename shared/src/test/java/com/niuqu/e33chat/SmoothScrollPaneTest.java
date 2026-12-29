package com.niuqu.e33chat;

import com.niuqu.e33chat.render.SmoothScrollPane;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SmoothScrollPaneTest {
    private long now;
    private final SmoothScrollPane pane = new SmoothScrollPane(() -> now);

    @Test void wheelUsesViewportPitchAndCanStopOnAPartialLastRow() {
        for (int pitch : new int[]{9, 18, 22, 26, 36, 40}) {
            pane.setOffset(0);
            pane.wheel(-.25, pitch, 43, 120);
            pane.wheel(-.75, pitch, 43, 120);
            now += 40;
            pane.tick(43, true);
            assertTrue(pane.offset() > 0 && pane.offset() < pitch);
            now += 80;
            pane.tick(43, true);
            assertEquals(pitch, pane.offset());
            pane.wheel(-6, pitch, 43, 120);
            pane.tick(43, false);
            assertEquals(43, pane.offset());
            pane.wheel(1, pitch, 43, 120);
            pane.tick(43, false);
            assertEquals(43 - pitch, pane.offset());
        }
    }

    @Test void wheelBurstsAccumulateAndReversalStartsAtTheVisiblePosition() {
        pane.wheel(-1, 20, 200, 120);
        pane.wheel(-1, 20, 200, 120);
        now = 120;
        pane.tick(200, true);
        assertEquals(40, pane.offset());
        pane.wheel(-3, 20, 200, 120);
        now += 30;
        pane.tick(200, true);
        int visible = pane.offset();
        assertTrue(visible > 40 && visible < 100);
        pane.wheel(1, 20, 200, 120);
        pane.tick(200, false);
        assertEquals(visible - 20, pane.offset());
    }

    @Test void thumbTracksPointerImmediatelyAndOwnsInputUntilRelease() {
        pane.wheel(-1, 20, 100, 120);
        pane.dragStart(10);
        pane.dragTo(35, 100, 200, 100);
        assertEquals(50, pane.offset());
        pane.wheel(-1, 20, 100, 120);
        now = 150;
        pane.tick(100, true);
        assertEquals(50, pane.offset());
        pane.dragEnd();
        pane.wheel(-1, 20, 100, 0);
        assertEquals(70, pane.offset());
        pane.animateTo(90, 100, 120);
        pane.setOffset(0);
        now += 120;
        pane.tick(100, true);
        assertEquals(0, pane.offset());
    }
}
