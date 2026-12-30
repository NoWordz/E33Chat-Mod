package com.niuqu.e33chat.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Rendering and screen transitions still require an in-game check.
 *
 * History note (2.2.0 audit): this file used to hold easing/screenX cases
 * that were tautologies — they asserted hand-copied formulas of animation
 * code that no longer lives in ChatSidebar (state moved back to
 * ChatBubbleScreen in v2.2.0). Fake coverage is worse than none; deleted.
 * Real easing coverage now lives in AnimationTest against the actual
 * Animation class.
 */
class ChatSidebarTest {
    @Test
    void previewUsesPlayerNameAndKeepsSystemMessagesAnonymous() {
        assertEquals("Alex: hi there", ChatSidebar.previewText(false, "Alex", "Nick", "hi\nthere"));
        assertEquals("Nick: hi", ChatSidebar.previewText(false, null, "§aNick", "hi"));
        assertEquals("hi", ChatSidebar.previewText(false, " ", "", "hi"));
        assertEquals("notice", ChatSidebar.previewText(true, "Alex", "Server", "notice"));
    }

    @Test
    void onlyVisibleAvatarsOpenProfiles() {
        var rows = new SidebarRows(false, true, java.util.List.of("Alex", "Sam"), java.util.Map.of());
        int x = ComposerLayout.RAIL + ComposerLayout.HEAD_X;
        int y = rows.top() + 6;
        assertEquals("Self", ChatSidebar.avatarAt(rows, 14, 12, 0, "Self"));
        assertNull(ChatSidebar.avatarAt(rows, 14, 24, 0, "Self"));
        assertNull(ChatSidebar.avatarAt(rows, x, SidebarRows.TOP + 10, 0, "Self"));
        assertEquals("Alex", ChatSidebar.avatarAt(rows, x, y, 0, "Self"));
        assertNull(ChatSidebar.avatarAt(rows, x + ComposerLayout.HEAD, y, 0, "Self"));
        assertNull(ChatSidebar.avatarAt(rows, x, y - 0.1, 0, "Self"));
        assertNull(ChatSidebar.avatarAt(rows, x, y + ComposerLayout.HEAD, 0, "Self"));
        assertEquals("Sam", ChatSidebar.avatarAt(rows, x, rows.top(), SidebarRows.STEP + 10, "Self"));
        assertNull(ChatSidebar.avatarAt(rows, x, rows.top() - 1, SidebarRows.STEP + 10, "Self"));
    }

    @Test
    void width_constant() {
        assertEquals(112, ComposerLayout.LIST);
        assertEquals(112, ComposerLayout.listWidth(400, ComposerLayout.LIST));
        assertEquals(88, ComposerLayout.listWidth(400, 40));
        assertEquals(172, ComposerLayout.listWidth(300, 200));
        assertEquals(200, ComposerLayout.listWidth(400, 200));
        assertEquals(400, ComposerLayout.listClip(200, 10, 80, 2, 2, 4, 0).w());
    }
}
