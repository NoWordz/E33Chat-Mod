package com.niuqu.e33chat;

import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.AnimationStyle;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ComposerInteractionTest {
    @Test void movingPopupUsesRenderedRowRatherThanFinalRow() {
        var feedback = new UiFeedback();
        feedback.frame(120, true);
        var slide = feedback.popup(AnimationStyle.SLIDE, 100, 0, 960, 540);
        assertTrue(slide.visible());
        assertTrue(slide.y(103) < 100); // Still on the row above the final boundary.
        var zoom = feedback.popup(AnimationStyle.ZOOM, 100, 0, 960, 540);
        assertEquals(480, zoom.x(480), .001);
        assertEquals(slide, zoom);
        assertEquals(270, zoom.y(270 + zoom.dy()), .001);
        assertEquals(140, zoom.x(480 + (140 - 480) * zoom.scale()), .001);
        assertEquals(420, zoom.y(420 + zoom.dy()), .001);
        feedback.frame(120, false);
        assertEquals(103, feedback.popup(AnimationStyle.SLIDE, 100, 0, 960, 540).y(103));
    }

    @Test void onlyYieldClockWhenThatMakesTheAlertFit() {
        var compact = ComposerLayout.header(0, 240, 40, 24, 109, 19, 0);
        assertNotNull(compact.banner());
        assertEquals(0, compact.clockSpace());
        var wide = ComposerLayout.header(0, 500, 40, 24, 109, 19, 0);
        assertNotNull(wide.banner());
        assertTrue(wide.clockSpace() > 24);
        var stack = ComposerLayout.header(0, 240, 40, 24, 109, 38, 0);
        assertNull(stack.banner());
        assertEquals(wide.clockSpace(), stack.clockSpace());
    }

    @Test void zoomHitsUseThePaintedButtonEvenDuringOvershoot() {
        var close = ComposerLayout.close(140, 240);
        for (float scale : new float[]{.8f, 1f, 1.02f}) {
            var pose = new ComposerLayout.PanelPose(0, scale, 190, 180);
            double x = 190 + (close.x() + .5 - 190) * scale;
            double y = 180 + (close.y() + .5 - 180) * scale;
            assertTrue(close.contains(pose.unzoomX(x), pose.unzoomY(y)));
            assertFalse(close.contains(pose.unzoomX(x - scale), pose.unzoomY(y)));
        }
    }

    @Test void slideTravelsTheEntireWidthIncludingTheDock() {
        int right = ComposerLayout.RAIL + ComposerLayout.LIST + 500;
        assertEquals(0, right + ComposerLayout.panelOffset(right, 0));
        assertEquals(right / 2, right + ComposerLayout.panelOffset(right, .5f));
        assertEquals(0, ComposerLayout.panelOffset(right, 1));
    }

    @Test void headerOnlyAcceptsBannersBetweenTheTitleAndClock() {
        var box = ComposerLayout.headerBanner(140, 500, 52, 38, 140, 19, 0);
        assertNotNull(box);
        assertTrue(box.x() > 140 + ComposerLayout.HEADER_INSET + 52);
        assertTrue(box.y() + box.h() <= ComposerLayout.HEADER_HEIGHT);
        assertNull(ComposerLayout.headerBanner(140, 180, 52, 38, 140, 19, 0));
        assertNull(ComposerLayout.headerBanner(140, 500, 52, 38, 140, 36, 0));
    }

    @Test void quickChatKeepsTheEditorAndLastRowAboveTools() {
        assertEquals(0, ComposerLayout.quickChatRows(0, 110));
        assertEquals(2, ComposerLayout.quickChatRows(10, 110));
        assertEquals(6, ComposerLayout.quickChatRows(10, 490));
        for (int top = 60; top < 300; top++) {
            int rows = ComposerLayout.quickChatRows(10, top);
            int height = ComposerLayout.quickChatHeight(rows * ComposerLayout.BUTTON, ComposerLayout.GAP);
            assertTrue(rows > 0 && ComposerLayout.popupTop(top, height) + height <= top - ComposerLayout.GAP);
        }
    }

    @Test void notificationsAvoidHeaderAtBothSidesOfTheWidthBoundary() {
        var wide = ComposerLayout.banner(420, 240, 120, 150);
        assertTrue(wide.x() > 240);
        assertEquals(0, wide.y());
        var narrow = ComposerLayout.banner(240, 240, 120, 60);
        assertEquals(60, narrow.x());
        assertTrue(narrow.y() > 2 * ComposerLayout.HEADER_CENTER);
        assertEquals(300, ComposerLayout.banner(420, 240, 120, 500).x());
    }

    @Test void railRemainsSeparatedOnShortScreens() {
        for (int height = 80; height <= 320; height++) {
            int bottom = ComposerLayout.HEADER_HEIGHT;
            for (int index = 0; index < 5; index++) {
                var button = ComposerLayout.railButton(height, index);
                if (index == 2 && height < ComposerLayout.HEADER_HEIGHT + 5 * UiFeedback.ICON) {
                    assertEquals(0, button.w());
                    continue;
                }
                assertTrue(button.y() >= bottom);
                assertTrue(button.w() >= UiFeedback.ICON);
                assertFalse(button.contains(0, button.y()));
                assertFalse(button.contains(button.x(), button.y() + button.h()));
                bottom = button.y() + button.h();
            }
            assertTrue(bottom <= height);
        }
    }

    @Test void pickerUsesWholeRowsWithoutCoveringComposer() {
        for (int top = 64; top < 240; top++) {
            for (int size : new int[]{18, 26}) {
                int h = ComposerLayout.gridHeight(top, 29, size, 6);
                assertEquals(0, (h - 29) % size);
                assertTrue(h >= 29 + size);
                assertTrue(ComposerLayout.popupTop(top, h) + h <= top - ComposerLayout.GAP);
            }
        }
    }

    @Test void interruptingPopupDoesNotJumpToFullOpacity() {
        var feedback = new UiFeedback();
        feedback.frame(150, true);
        float before = feedback.popupPhase(100, 0);
        assertEquals(50f / 190, before);
        assertEquals(before, feedback.popupPhase(100, 150));
        assertEquals(0f, feedback.popupPhase(150, 150));
        feedback.frame(230, true);
        assertEquals(before / 2, feedback.popupPhase(100, 150));
        feedback.frame(310, true);
        assertEquals(0f, feedback.popupPhase(100, 150));
    }

    @Test void turningMotionBackOnDoesNotReplayOldPress() {
        var f = new UiFeedback();
        f.frame(20, true);
        f.press("send", 20);
        f.frame(25, false);
        assertEquals(1f, f.level("send", UiFeedback.Family.ACTION, true, false));
        f.frame(30, true);
        assertEquals(1f, f.level("send", UiFeedback.Family.ACTION, true, false));
    }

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

    @Test void backdropAndInputStayContinuousWhenReplyOpens() {
        var normal = new ComposerLayout(140, 270 - ComposerLayout.HEIGHT, 250);
        var reply = new ComposerLayout(140, normal.top() - ComposerLayout.CHIP, 250, true);
        assertEquals(normal.conversation(), reply.conversation());
        assertEquals(normal.field(), reply.field());
        for (var layout : new ComposerLayout[]{normal, reply}) {
            var bg = layout.conversation();
            assertEquals(270, bg.y() + bg.h());
            var input = layout.inputSurface();
            int bottom = bg.y()+bg.h()-input.y()-input.h();
            assertEquals(ComposerLayout.GUTTER, bottom);
            assertEquals(bottom, input.x()-bg.x());
            assertEquals(bottom, bg.x()+bg.w()-input.x()-input.w());
            assertEquals(layout.replying() ? ComposerLayout.CHIP : 0, input.h()-layout.field().h());
            var surface = layout.surface();
            for (var tool : ComposerLayout.Tool.values()) {
                var box = layout.tool(tool);
                assertEquals(ComposerLayout.GAP, input.y()-box.y()-box.h());
                assertTrue(surface.contains(box.x(), box.y()));
                assertTrue(surface.contains(box.x()+box.w()-1, box.y()+box.h()-1));
            }
            assertEquals(layout.field().y()+layout.field().h(), surface.y()+surface.h());
        }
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
            var first = ComposerLayout.railButton(320, 0);
            assertTrue(ComposerLayout.SEARCH_Y >= ComposerLayout.HEADER_HEIGHT + ComposerLayout.GAP);
            assertEquals(first.y() + first.h()/2, ComposerLayout.SEARCH_Y + ComposerLayout.SEARCH_HEIGHT/2);
            assertFalse(close.contains(close.x()+close.w(), close.y()));
        }
    }

    @Test void rejectedGroupOrWhisperCannotMatchTheNextPublicLine() {
        assertNotEquals(QuoteRoute.key(null, "A", "B:C"), QuoteRoute.key(null, "A:B", "C"));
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

    @Test void nestedControlsShareTheSameInsetAtAnyWidth() {
        for (int width : new int[]{100, 101, 390, 961}) {
            for (boolean replying : new boolean[]{false, true}) {
                var layout = new ComposerLayout(17, 99, width, replying);
                var field = layout.field();
                var editor = layout.editor();
                var send = layout.send();
                int edge = editor.x() - field.x();
                assertEquals(edge, editor.y() - field.y());
                assertEquals(edge, field.y()+field.h()-editor.y()-editor.h());
                assertEquals(edge, field.x()+field.w()-send.x()-send.w());
                assertEquals(edge, send.x()-editor.x()-editor.w());
                assertEquals(editor.y(), send.y());
                assertEquals(editor.h(), send.h());
                assertEquals(editor.h(), send.w());
                assertEquals(editor.x()+editor.w()-layout.inputX()-layout.inputWidth(), layout.inputX()-editor.x());
            }
        }
        assertEquals(0, com.niuqu.e33chat.render.UiTokens.innerRadius(0, 4));
        assertEquals(3, com.niuqu.e33chat.render.UiTokens.innerRadius(6, 3));
    }

    @Test void previewReversesAtItsCurrentPosition() {
        var feedback = new UiFeedback();
        feedback.frame(100, true);
        assertEquals(12f, feedback.preview(AnimationStyle.SLIDE, 100, 0).dy());
        feedback.frame(200, true);
        var partial = feedback.preview(AnimationStyle.SLIDE, 100, 0);
        assertEquals(12 * (1 - UiFeedback.rise(100f / 190)), partial.dy());
        assertEquals(feedback.popup(AnimationStyle.SLIDE, 100, 0, 960, 540), partial);
        assertEquals(partial, feedback.preview(AnimationStyle.SLIDE, 100, 200));
        feedback.frame(350, true);
        assertTrue(feedback.preview(AnimationStyle.SLIDE, 100, 200).dy() > partial.dy());
        feedback.frame(400, true);
        assertEquals(0f, feedback.preview(AnimationStyle.SLIDE, 100, 200).alpha());
    }

    @Test void unreadIconHasItsOwnSpaceAtMinimumWidth() {
        int width = ComposerLayout.MIN_LIST;
        assertEquals(6, ComposerLayout.NAME_OFFSET - ComposerLayout.HEAD_X - ComposerLayout.HEAD);
        int end = ComposerLayout.NAME_OFFSET + ComposerLayout.nameWidth(width, true);
        assertTrue(end < ComposerLayout.statusX(width));
        assertEquals(ComposerLayout.HEAD_X, width - ComposerLayout.statusX(width) - ComposerLayout.STATUS);
    }

    @Test void stackedNotificationsStayInsideChatWhenTheyFit() {
        var box = com.niuqu.e33chat.render.ComposerLayout.stackedBanner(350, 173, 347, 112, 119);
        assertTrue(box.x() >= 173);
        assertTrue(box.x() + box.w() <= 347);
    }

    @Test void menuTooltipResetsAfterLeavingTheRow() {
        var feedback = new UiFeedback();
        feedback.frame(0, true);
        feedback.clippedMenuLabel("Long label");
        assertNull(feedback.menuTooltip());
        feedback.frame(350, true);
        feedback.clippedMenuLabel("Long label");
        assertEquals("Long label", feedback.menuTooltip());
        feedback.frame(351, true);
        assertNull(feedback.menuTooltip());
        feedback.frame(400, true);
        feedback.clippedMenuLabel("Long label");
        assertNull(feedback.menuTooltip());
    }
}
