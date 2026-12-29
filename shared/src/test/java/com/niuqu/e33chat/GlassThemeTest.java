package com.niuqu.e33chat;

import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.GlassMode;
import com.niuqu.e33chat.render.ControlPaint;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.UiFeedback;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlassThemeTest {
    @Test void shellListAndCanvasHaveDifferentCoverage() {
        for (var mode : GlassMode.values()) {
            var layers = mode.layers();
            assertEquals(mode.key(), layers.key());
            assertTrue(layers.chrome() < layers.rail());
            assertNotEquals(layers.rail(), layers.canvas(), .005f);
            assertNotEquals(layers.chrome(), layers.canvas(), .005f);
        }
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            for (float state : new float[]{0f,1f,1.5f}) {
                int bg = c.dangerSurface(state);
                assertTrue(ChatBubbleTheme.contrast(c.dangerText(bg), bg) >= 4.5);
                assertTrue(ChatBubbleTheme.contrast(c.textPrimary(), c.popupItem(true,state,1)) >= 4.5);
            }
        }
    }

    @Test void cardsKeepSixReadableStatesAndPreservePressOrigin() {
        var feedback = new com.niuqu.e33chat.render.UiFeedback();
        feedback.frame(0, false);
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            var states = new java.util.HashSet<Integer>();
            for (boolean current : new boolean[]{false, true}) {
                int rest = feedback.conversation(c, "public", current, false, 1);
                int hot = feedback.conversation(c, "public", current, true, 1);
                feedback.holdConversation("public", current);
                int down = feedback.conversation(c, "public", true, true, 1);
                feedback.releaseConversation();
                assertEquals(rest, feedback.conversation(c, "public", current, false, 1));
                assertTrue(ChatBubbleTheme.contrast(rest, hot) > 1.15, theme.name());
                for (int color : new int[]{rest, hot, down}) {
                    assertTrue(states.add(color));
                    assertTrue(ChatBubbleTheme.contrast(c.textMuted(), color) >= 4.5, theme.name());
                }
            }
        }
    }

    @Test void selectedConversationRetainsItsAccentAndRespondsToHover() {
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            int selected = c.conversation(true, 0, 1);
            int hot = c.conversation(true, 1, 1);
            assertEquals(c.sidebarItemSelected(), selected);
            assertNotEquals(c.conversation(false, 1, 1), hot);
            assertNotEquals(selected, hot);
            assertEquals(c.field(0), c.conversation(false, 0, 1));
            assertNotEquals(c.conversation(false, 0, 1), c.conversation(false, 1, 1));
            assertTrue(ChatBubbleTheme.contrast(c.textMuted(), hot) >= 4.5, theme.name());
        }
    }

    @Test void manualOpacityOverridesEveryTemplate() {
        var custom = GlassMode.Layers.percent(0, 25, 56, 75, 100);
        assertEquals("e33chat.config.glass.custom", custom.key());
        assertEquals(0, custom.content(0xffffffff) >>> 24);
        assertEquals(64, custom.chromeAlpha());
        assertEquals(.56f, custom.popup());
        assertEquals(.75f, custom.control());
        assertEquals(1f, custom.rail());
        assertEquals(GlassMode.FULL.key(), GlassMode.Layers.percent(80, 72, 96, 90, 89).key());
    }

    @Test void glassCompositesOnceAndLightBubblesStayDistinct() {
        for (var mode : new GlassMode[]{GlassMode.HALF, GlassMode.FULL}) {
            float combined = (mode.layers().content(0xffffffff) >>> 24) / 255f;
            assertEquals(mode == GlassMode.HALF ? .9f : .8f, combined, .003f);
        }
        for (var theme : ChatBubbleTheme.values()) if (theme.light()) {
            var c = theme.colors();
            assertTrue(ChatBubbleTheme.contrast(c.panelBg(), c.incoming()) >= 1.3);
            assertTrue(ChatBubbleTheme.contrast(c.textPrimary(), c.incoming()) >= 4.5);
        }
    }

    @Test void glassIsScopedAndPreservesSurfaceHierarchyAcrossThemes() {
        var previous = GlassMode.HALF.layers().enter();
        try {
            var outer = GlassMode.FULL.layers().enter();
            try {
                for (var theme : ChatBubbleTheme.values()) {
                    int bg = theme.colors().panelBg();
                    assertEquals(bg, GlassMode.Layers.percent(100, 0, 0, 0, 0).content(bg));
                    assertTrue((GlassMode.current().content(bg) >>> 24) < (outer.content(bg) >>> 24));
                    assertTrue((outer.content(bg) >>> 24) < (bg >>> 24));
                    assertEquals(bg & 0xffffff, GlassMode.current().content(bg) & 0xffffff);
                    assertTrue(GlassMode.current().popup() > GlassMode.current().control());
                }
            } finally { GlassMode.restore(outer); }
            assertEquals(GlassMode.HALF.layers(), GlassMode.current());
        } finally { GlassMode.restore(previous); }
        assertEquals(GlassMode.DEFAULT.layers(), GlassMode.current());
    }

    @Test void familiesShareChromeButKeepInputAndActionsDistinct() {
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            assertEquals(c.sidebarBg(), c.titleBg());
            assertNotEquals(c.panelBg(), c.sidebarBg() | 0xff000000);
            assertNotEquals(c.action(0), c.field(0));
            assertEquals(c.popupBg(), c.contextBg());
            assertEquals(0xff773355, c.outgoing(0xff773355));
            assertEquals(0xff773355, theme.incomingBubble(0xff773355));
            assertTrue(ChatBubbleTheme.contrast(0xffffffff, c.outgoing(ChatBubbleTheme.ACCENT)) >= 4.5);
            for (int bg : new int[]{c.panelBg(), c.sidebarBg(), c.inputBg(), c.popupBg(), c.buttonBg(), c.selection()}) {
                assertTrue(ChatBubbleTheme.contrast(c.textMuted(), bg) >= 4.5, theme.name());
                assertTrue(ChatBubbleTheme.contrast(c.textSecondary(), bg) >= 4.5, theme.name());
            }
        }
    }

    @Test void floatingMenusMaskUnderlyingTextAndThumbKeepsItsOwnOpacity() {
        for (var preset : ChatBubbleTheme.values()) {
            var colors = preset.colors();
            assertEquals(255, colors.popupBg() >>> 24);
            assertEquals(255, colors.contextBg() >>> 24);
            assertEquals(colors.scrollbar(), ChatBubbleTheme.fade(colors.scrollbar(), 1));
            assertEquals(45, ChatBubbleTheme.fade(colors.scrollbar(), .5f) >>> 24);
        }
    }

    @Test void warningsRemainReadableOnBothRowsAndSurfaces() {
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            for (int bg : new int[]{c.panelBg(), c.sidebarItemHover(), c.popupBg()}) {
                assertTrue(ChatBubbleTheme.contrast(c.dangerText(bg), bg) >= 4.5);
            }
        }
    }

    @Test void sendRetainsWhiteIconContrastAndPressedControlsInheritAccent() {
        for (int accent : new int[]{0xffffff80, 0xff2255cc, 0xffff4400, ChatBubbleTheme.ACCENT}) {
            var c = ChatBubbleTheme.derive(0xff141518, 0xffffffff, accent);
            for (float level : new float[]{0, .72f, 1, 1.5f})
                assertTrue(ChatBubbleTheme.contrast(0xffffffff, c.send(level)) >= 4.5);
            assertNotEquals(c.send(0), c.send(1));
            assertNotEquals(c.send(1), c.send(1.5f));
        }
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            for (float level : new float[]{0, .72f, 1, 1.5f})
                for (int bg : new int[]{c.action(level), c.action(level,true), c.editor(level), c.tool(level,false), c.field(level)})
                    assertTrue(ChatBubbleTheme.contrast(c.textPrimary(), bg) >= 4.5, theme.name());
        }
    }

    @Test void derivedControlsFollowPalette() {
        var a = ChatBubbleTheme.derive(0xff141518, 0xffffffff, 0xff123456);
        var b = ChatBubbleTheme.derive(0xff141518, 0xffffffff, 0xffff7700);
        assertNotEquals(a.action(1), b.action(1));
        assertNotEquals(a.emphasis(0xff555555, 1.5f, 1), b.emphasis(0xff555555, 1.5f, 1));
        assertEquals(a.emphasis(0xff555555, 1, 1), b.emphasis(0xff555555, 1, 1));
        assertEquals(a.action(0), b.action(0));
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            for (int bg : new int[]{c.row(false), c.row(true), c.action(0), c.action(1), c.action(1, true), c.inputBg()})
                assertTrue(ChatBubbleTheme.contrast(c.textPrimary(), bg) >= 4.5);
        }
    }
    @Test void presetsSelectMaterialIndependentlyOfAssetFolder() {
        assertSame(ChatBubbleTheme.DARK, ChatBubbleTheme.preset("unknown"));
        assertSame(ChatBubbleTheme.LIGHT, ChatBubbleTheme.preset("light"));
        for (var theme : ChatBubbleTheme.values()) {
            assertSame(theme, ChatBubbleTheme.preset(theme.name().toLowerCase(java.util.Locale.ROOT)));
            var c = theme.colors();
            var surface = com.niuqu.e33chat.render.GlassMaterial.resolve("textures/gui/" + theme.assets() + "/panel_bg.png", theme);
            assertEquals(c.panelBg(), surface.color());
            String path = "textures/gui/" + theme.assets() + "/";
            assertEquals(com.niuqu.e33chat.render.GlassMaterial.resolve(path + "sidebar_bg.png", theme),
                    com.niuqu.e33chat.render.GlassMaterial.resolve(path + "title_bar.png", theme));
            assertNotEquals(c.sidebarBg() & 0xffffff, c.railBg() & 0xffffff);
            assertTrue(ChatBubbleTheme.contrast(c.textPrimary(), c.railBg()) >= 4.5);
        }
    }
    @Test void clockBoundaries() {
        var midnight = java.time.LocalDateTime.of(2026, 1, 1, 0, 5);
        var day = midnight.toLocalDate();
        assertEquals("00:05", com.niuqu.e33chat.render.ChatClock.stamp(midnight, day, false));
        assertEquals("12:05 AM", com.niuqu.e33chat.render.ChatClock.stamp(midnight, day, true));
        assertEquals("01-01 12:05 PM", com.niuqu.e33chat.render.ChatClock.stamp(midnight.plusHours(12), day.plusDays(1), true));
        assertEquals("2026-01-01 1:05 PM", com.niuqu.e33chat.render.ChatClock.stamp(midnight.plusHours(13), day.plusYears(1), true));
    }
    @Test void contrastAndFallback() {
        assertEquals(21, ChatBubbleTheme.contrast(0, 0xffffff), 1e-8);
        assertEquals(4.478, ChatBubbleTheme.contrast(0x777777, 0xffffff), .001);
        for (int bg : new int[]{0, 0xffffff, 0x777777, 0x4a4a4a, ChatBubbleTheme.ACCENT}) {
            assertTrue(ChatBubbleTheme.contrast(ChatBubbleTheme.readable(bg, bg), bg) >= 4.5);
        }
        assertEquals(0xffffff, ChatBubbleTheme.readable(0xffffff, 0x4a4a4a));
        for (var theme : ChatBubbleTheme.values()) {
            var c = theme.colors();
            assertTrue(ChatBubbleTheme.contrast(c.textMuted(), c.sidebarItemSelected()) >= 4.5);
            assertTrue(ChatBubbleTheme.contrast(c.textPrimary(), c.inputBg()) >= 4.5);
        }
    }

    @Test void transparentFieldClearsFaceShadowAndEditor() {
        var outer = new ComposerLayout.Box(0, 0, 100, 22);
        var fills = new java.util.ArrayList<Integer>();
        ControlPaint.field((g, l, t, r, b, radius, color) -> fills.add(color >>> 24), null,
                outer, outer.inset(3), ChatBubbleTheme.values()[0].colors(), 1, 1, 0, 10);
        assertEquals(java.util.List.of(0, 0, 0), fills);
    }

    @Test void presetCyclesFromDisplayedValues() {
        assertEquals(GlassMode.FULL, GlassMode.HALF.layers().nextPreset(GlassMode.DEFAULT));
        assertEquals(GlassMode.HALF, GlassMode.Layers.percent(15, 20, 30, 40, 50).nextPreset(GlassMode.HALF));
    }

    @Test void sliderStartsAtValueAndReversesWithoutJump() {
        var track = new UiFeedback.Track();
        assertEquals(.25f, track.position(.25f, 0, true));
        assertEquals(.25f, track.position(1, 10, true));
        float moving = track.position(1, 50, true);
        assertTrue(moving > .25f && moving < 1);
        assertEquals(moving, track.position(0, 50, true));
        assertEquals(0, track.position(0, 200, true));
        assertEquals(1, track.position(1, 201, false));
    }
}
