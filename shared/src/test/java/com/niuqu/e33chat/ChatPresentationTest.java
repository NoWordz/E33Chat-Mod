package com.niuqu.e33chat;

import com.niuqu.e33chat.render.AnimationStyle;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.ControlPaint;
import com.niuqu.e33chat.render.MessageHeights;
import com.niuqu.e33chat.render.LegacyRuns;
import com.niuqu.e33chat.render.UiFeedback;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatPresentationTest {
    @Test void sidebarStripsOnlyValidFormatting() {
        assertEquals("CustomNpcs installed. Click here", LegacyRuns.plain("§2CustomNpcs§f installed. §9§nClick here"));
        assertEquals("a§?b§", LegacyRuns.plain("a§?b§"));
    }

    @Test void legacyRunsKeepComponentEventsAndMalformedInput() {
        var output = new StringBuilder();
        var decoder = new LegacyRuns<String>((index, style, cp) -> {
            output.append(style).append(':').appendCodePoint(cp).append(' ');
            return true;
        }, (base, code) -> base + code);
        assertTrue(decoder.append("msg", "\u00a72C\u00a7fN\u00a7"));
        assertTrue(decoder.append("link", "9\u00a7nL\u00a7rR\u00a7x\u00a7"));
        assertTrue(decoder.finish());
        assertEquals("msg2:C msgf:N link9n:L link:R link:\u00a7 link:x link:\u00a7 ", output.toString());
    }

    @Test void motionAndHitTestFollowTheSameCurve() {
        assertEquals(0, UiFeedback.rise(-1));
        assertEquals(.6875f, UiFeedback.rise(.5f));
        assertEquals(1, UiFeedback.rise(2));
        var track = new UiFeedback.Track();
        track.press(100);
        assertEquals(1.5f, track.sample(UiFeedback.Family.TOOL, false, false, 160, true));
        assertEquals(0, track.sample(UiFeedback.Family.TOOL, false, false, 260, true));
    }

    @Test void screenReversesFromCurrentPositionAndContextDropsDown() {
        var slide = new UiFeedback.ScreenSlide();
        assertEquals(400, slide.frame(0, 400, true));
        int mid = slide.frame(150, 400, true);
        assertTrue(mid > 0 && mid < 200);
        slide.close(150);
        assertEquals(mid, slide.frame(150, 400, true));
        assertEquals(400, slide.frame(350, 400, true));
        assertTrue(slide.finished(350));
        var feedback = new UiFeedback();
        feedback.frame(145, true);
        var pose = feedback.context(100, 0);
        assertTrue(pose.dy() < 0);
        assertEquals(12, pose.y(12 + pose.dy()), .001);
        feedback.frame(300, true);
        assertEquals(0f, feedback.context(100, 0).dy());
    }

    @Test void pressReturnsToRestAndMessageStylesStayIndependent() {
        var feedback = new UiFeedback();
        feedback.frame(100, true);
        feedback.press("menu", 100);
        feedback.frame(160, true);
        assertEquals(2, feedback.depression("menu"));
        assertEquals(0, feedback.depression("send"));
        feedback.frame(260, true);
        assertEquals(0, feedback.depression("menu"));
        assertEquals(18, UiFeedback.message(AnimationStyle.SLIDE, 0, true).offset());
        assertEquals(-18, UiFeedback.message(AnimationStyle.SLIDE, 0, false).offset());
        assertEquals(.75f, UiFeedback.message(AnimationStyle.SLIDE, 110, true).alpha());
        assertTrue(UiFeedback.message(AnimationStyle.SLIDE, 110, true).offset() < 0);
        assertEquals(1f, UiFeedback.message(AnimationStyle.SLIDE, 220, true).alpha());
        assertEquals(0, UiFeedback.message(AnimationStyle.FADE, 50, true).offset());
        assertEquals(1f, UiFeedback.message(AnimationStyle.NONE, 0, true).alpha());
    }

    @Test void onlyEdgesWithHiddenMessagesFade() {
        assertEquals(0, UiFeedback.edgeDepth(0, 600, 3));
        assertEquals(6, UiFeedback.edgeDepth(2, 600, 3));
        assertEquals(42, UiFeedback.edgeDepth(200, 600, 3));
        assertEquals(15, UiFeedback.edgeDepth(200, 31, 3));
    }

    @Test void largePanelCornersClearAvatarAndComposer() {
        assertEquals(10, ComposerLayout.CONVERSATION_RADIUS);
        assertEquals(4, ComposerLayout.messageInset(ComposerLayout.CONVERSATION_RADIUS));
        assertEquals(0, ComposerLayout.bottomInset(ComposerLayout.CONVERSATION_RADIUS));
        for (int radius = 0; radius <= 30; radius++) {
            int x = ComposerLayout.MESSAGE_PAD - ComposerLayout.INSET;
            int y = ComposerLayout.messageInset(radius);
            assertTrue(Math.hypot(Math.max(0, radius - x), Math.max(0, radius - y)) <= radius);
            int bottom = ComposerLayout.GUTTER + ComposerLayout.bottomInset(radius);
            assertTrue(Math.hypot(Math.max(0, radius - ComposerLayout.GUTTER), Math.max(0, radius - bottom)) <= radius);
        }
    }

    @Test void dragUsesPhysicalPixelsAndStopsAtWindowEdge() {
        assertEquals(1004, ComposerLayout.draggedPanelWidth(250, 1, 400, 4));
        assertEquals(1200, ComposerLayout.draggedPanelWidth(250, 100, 300, 4));
        assertEquals(400, ComposerLayout.draggedPanelWidth(250, -220, 400, 4));
        assertTrue(ComposerLayout.slide(.25f) < .15f);
        assertEquals(1f, ComposerLayout.slide(.25f) + ComposerLayout.slide(.75f));
    }

    @Test void pressBrightensContinuouslyAndReleasesWithoutExtraLayers() {
        var track = new UiFeedback.Track();
        var family = UiFeedback.Family.ACTION;
        track.sample(family, true, false, 0, true);
        track.press(200);
        float last = 0;
        for (int ms = 0; ms <= UiFeedback.PRESS_MS; ms++) {
            float level = track.sample(family, true, false, 200 + ms, true);
            float sheen = ControlPaint.sheen(level);
            if (ms == 0 || ms == UiFeedback.PRESS_MS) assertEquals(0, sheen);
            else if (ms <= UiFeedback.PRESS_PEAK_MS) assertTrue(sheen >= last);
            else assertTrue(sheen <= last);
            if (ms == 30) assertTrue(sheen > .0525f && sheen < .105f);
            last = sheen;
        }
        var layers = new java.util.ArrayList<Float>();
        ControlPaint.button((g, x, y, right, bottom, radius, color) -> g.add(0f),
            (g, box, radius, color, sheen) -> g.add(sheen), layers,
            new ComposerLayout.Box(0, 0, 20, 20), 4, 0xff303030, 1, 1.5f);
        assertEquals(java.util.List.of(0f, .105f), layers);
    }

    @Test void timeBucketsKeepTheFirstSeparatorAndMinuteBoundaries() {
        assertEquals(0, MessageHeights.timeBucket(Long.MAX_VALUE, 0));
        for (long time : new long[]{Long.MIN_VALUE, -1, 0, 299999, 300000, Long.MAX_VALUE}) {
            assertEquals(time / 300000L, MessageHeights.timeBucket(time, 5));
            assertNotEquals(Long.MIN_VALUE, MessageHeights.timeBucket(time, 5));
        }
    }

    @Test void sliderTracksThePointerAndEasesKeyboardChangesFromTheReleasePosition() {
        var motion = new UiFeedback.Track();
        var feedback = new UiFeedback();
        feedback.frame(100, true);
        assertEquals(0f, feedback.sliderPosition(motion, 0, false));
        feedback.frame(116, true);
        assertEquals(.25f, feedback.sliderPosition(motion, .25f, true));
        feedback.frame(132, true);
        assertEquals(.75f, feedback.sliderPosition(motion, .75f, true));
        feedback.frame(148, true);
        assertEquals(.75f, feedback.sliderPosition(motion, .75f, false));
        assertEquals(.75f, feedback.sliderPosition(motion, 1, false));
        feedback.frame(193, true);
        float halfway = feedback.sliderPosition(motion, 1, false);
        assertTrue(halfway > .875f && halfway < 1);
    }

    @Test void screensAndPopupsShareTheSameEasedPose() {
        var slide = new UiFeedback.ScreenSlide();
        var feedback = new UiFeedback();
        for (int ms = 0; ms <= 240; ms += 10) {
            feedback.frame(100 + ms, true);
            slide.frame(100 + ms, 12, true);
            if (ms == 80) slide.close(180);
            var popup = feedback.popup(AnimationStyle.SLIDE, 100, ms < 80 ? 0 : 180, 400, 300);
            assertEquals(popup.alpha(), slide.alpha(), .0001);
            assertEquals(Math.round(popup.dy()), slide.offset());
        }
        assertTrue(slide.finished(340));
    }
}
