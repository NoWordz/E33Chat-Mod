package com.niuqu.e33chat.render;
import com.niuqu.e33chat.render.Animation;
import com.niuqu.e33chat.render.ChatBubbleScreen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ChatSidebar's rendering and hit-testing need a live Minecraft instance,
 * so only its layout contract is unit-tested here. Sidebar animation and
 * rendering behavior is verified in-game.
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
    void width_constant() {
        assertEquals(112, ComposerLayout.LIST);
        assertEquals(112, ComposerLayout.listWidth(400, ComposerLayout.LIST));
        assertEquals(88, ComposerLayout.listWidth(400, 40));
        assertEquals(172, ComposerLayout.listWidth(300, 200));
        assertEquals(200, ComposerLayout.listWidth(400, 200));
        assertEquals(400, ComposerLayout.listClip(200, 10, 80, 2, 2, 4, 0).w());
    }
}
