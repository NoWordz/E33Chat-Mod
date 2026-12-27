package com.niuqu.e33chat;

import com.niuqu.e33chat.render.ChatBubbleTheme;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlassThemeTest {
    @Test void derivedControlsFollowPalette() {
        var a = ChatBubbleTheme.derive(0xff141518, 0xffffffff, 0xff123456);
        var b = ChatBubbleTheme.derive(0xff141518, 0xffffffff, 0xffff7700);
        assertNotEquals(a.action(1), b.action(1));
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
}
