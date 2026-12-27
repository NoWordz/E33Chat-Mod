package com.niuqu.e33chat;

import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.UiFeedback;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ComposerInteractionTest {
    @Test void clickIsDistinctFromHoverAndReturnsToHoverWithoutMovingThePointer() {
        var track = new UiFeedback.Track();
        var family = UiFeedback.Family.ACTION;
        track.sample(family, true, false, 0, true);
        float hover = track.sample(family, true, false, 200, true);
        track.press(200);
        float pressed = track.sample(family, true, false, 201, true);
        assertNotEquals(UiFeedback.tint(0, 0xffeeeeee, hover), UiFeedback.tint(0, 0xffeeeeee, pressed));
        assertEquals(hover, track.sample(family, true, false, 200 + UiFeedback.PRESS_MS, true));
        track.press(400);
        assertEquals(0f, track.sample(family, false, false, 401, false));
    }

    @Test void sidebarClipIncludesUnreadBadgeDuringSlideAndZoom() {
        for (float scale : new float[]{1f, .8f, 1.02f}) {
            for (int slide : new int[]{0, -20, -90}) {
                float x = 268*(1-scale) + (ComposerLayout.RAIL+slide)*scale;
                float y = 180*(1-scale);
                var clip = ComposerLayout.listClip(61, 310, scale, scale, x, y);
                assertTrue(clip.contains(x + 109*scale, y + 77*scale));
                assertFalse(clip.contains(x - 2, y + 77*scale));
                assertFalse(clip.contains(x + 20, y + 57*scale));
            }
        }
    }

    @Test void reversingHoverPreservesBrightnessAndDisablingMotionSettlesImmediately() {
        var track = new UiFeedback.Track();
        var family = UiFeedback.Family.TOOL;
        assertEquals(0f, track.sample(family,true,false,0,true));
        float mid = track.sample(family,true,false,45,true);
        assertTrue(mid > 0 && mid < 1);
        assertEquals(mid, track.sample(family,false,false,45,true));
        assertTrue(track.sample(family,false,false,90,true) < mid);
        assertEquals(1f, track.sample(family,true,false,91,false));
        assertEquals(0f, track.sample(family,false,false,92,false));
    }

    @Test void headerAndComposerShareAxesEvenAtMinimumWidth() {
        for (int w : new int[]{100, 241, 400}) {
            var layout = new ComposerLayout(140, 310, w);
            var more = layout.tool(ComposerLayout.Tool.MORE);
            var emoji = layout.tool(ComposerLayout.Tool.EMOJI);
            assertEquals(ComposerLayout.popupLeft(140), more.x());
            assertEquals(more.x(), layout.field().x());
            assertEquals(ComposerLayout.GAP, emoji.x()-more.x()-more.w());
            assertEquals(ComposerLayout.GAP, layout.field().y()-more.y()-more.h());
            assertEquals(ComposerLayout.GAP, more.y()-ComposerLayout.popupTop(more.y(), 90)-90);
            assertEquals(layout.editorY()+4, layout.send().y()+layout.send().h()/2);
            var menu = ComposerLayout.menu(140);
            var close = ComposerLayout.close(140, w);
            assertEquals(menu.x()+menu.w()/2, more.x()+more.w()/2);
            assertEquals(close.x()+close.w()/2, layout.send().x()+layout.send().w()/2);
            assertEquals(menu.y()+menu.h()/2, ComposerLayout.HEADER_CENTER);
            assertEquals(ComposerLayout.PUBLIC_Y + 8, ComposerLayout.SEARCH_Y + ComposerLayout.SEARCH_HEIGHT/2);
            assertFalse(close.contains(close.x()+close.w(), close.y()));
        }
    }

    @Test void rejectedGroupOrWhisperCannotMatchTheNextPublicLine() {
        String world = QuoteRoute.key(null, null, "OK");
        String group = QuoteRoute.key(null, "builders", "OK");
        String whisper = QuoteRoute.key("builders", null, "OK");
        assertNotEquals(world, group);
        assertNotEquals(world, whisper);
        assertNotEquals(group, whisper);
        assertNotEquals(group, QuoteRoute.key(null, "other", "OK"));
        assertNotEquals(whisper, QuoteRoute.key("other", null, "OK"));
        assertNotEquals(world, QuoteRoute.key(null, null, "another line"));
    }

    @Test void minimumWidthHasSeparateTargetsAndContinuousReversal() {
        for (int x = 0; x <= 112; x++) {
            var layout = new ComposerLayout(x, 200, 100);
            for (var tool : ComposerLayout.Tool.values()) {
                var button = layout.tool(tool);
                assertTrue(button.x() + button.w() <= x + 100);
                for (var other : ComposerLayout.Tool.values()) {
                    if (other != tool) assertFalse(layout.tool(other).contains(button.x(), button.y()));
                }
            }
            assertTrue(layout.inputX() + layout.inputWidth() < layout.send().x());
            float t = x / 112f;
            assertEquals(ComposerLayout.slide(t), 1 - ComposerLayout.slide(1 - t), 0.00001f);
        }
    }
}
