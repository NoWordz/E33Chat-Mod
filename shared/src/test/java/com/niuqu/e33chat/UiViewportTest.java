package com.niuqu.e33chat;

import com.niuqu.e33chat.render.UiViewport;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiViewportTest {
    @Test void defaultUsesFourPixelsPerUnit() {
        var viewport = UiViewport.fit(1920, 1080, 3, UiViewport.DEFAULT_PERCENT);
        assertEquals(480, viewport.width());
        assertEquals(270, viewport.height());
        assertEquals("4x", UiViewport.multiplier(UiViewport.DEFAULT_PERCENT));
    }

    @Test void editorRoundTripsSavedZoomIndependentlyOfGameScale() {
        for (int saved = 75; saved <= 200; saved++)
            assertEquals(saved, UiViewport.percent(UiViewport.multiplier(saved)));
        assertEquals("4x", UiViewport.multiplier(200));
        for (int gui = 1; gui <= 6; gui++)
            assertEquals(4.0, UiViewport.fit(1920, 1080, gui, 200).pixels());
        for (int[] size : new int[][]{{640,400},{1024,768},{1280,720},{1366,768},{5120,1440}})
            for (int gui = 1; gui <= 6; gui++) {
                var v = UiViewport.fit(size[0], size[1], gui, 200);
                assertEquals(4.0, v.pixels());
                assertEquals(56, 14 * v.poseScale() * gui, .001);
            }
    }
    @Test void gameScaleDoesNotChangePhysicalPlacementOrHitTests() {
        for (int scale = 1; scale <= 4; scale++) {
            var view = UiViewport.fit(1920, 1080, scale, 100);
            assertEquals(960, view.width());
            assertEquals(540, view.height());
            assertEquals(182, view.logical(364.0 / scale), .001);
            assertEquals(364, 182 * view.poseScale() * scale, .001);
        }
    }
    @Test void zoomChangesOnlyTheLocalViewport() {
        var outer = UiViewport.fit(1920, 1080, 2, 125);
        var before = outer.enter();
        try {
            assertEquals(768, outer.width());
            assertEquals(2.5, UiViewport.pixels(4));
            var inner = UiViewport.fit(640, 400, 1, 100);
            var prior = inner.enter();
            try {
                assertEquals(320, inner.width());
                assertEquals(200, inner.height());
                assertEquals(2, UiViewport.pixels(4));
            } finally { UiViewport.restore(prior); }
            assertEquals(2.5, UiViewport.pixels(4));
        } finally { UiViewport.restore(before); }
        assertEquals(4, UiViewport.pixels(4));
    }
}
