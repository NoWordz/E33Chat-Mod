package com.niuqu.e33chat.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatBubbleScreenLayoutTest {


    @Test
    void integerScale_exactPhysicalWidth() {
        assertEquals(400, ChatBubbleScreen.computePanelWidth(800, 2.0, 1200, 0, false));
    }


    @Test
    void fractionalScale_keepsPhysicalWidth() {
        assertEquals(533, ChatBubbleScreen.computePanelWidth(800, 1.5, 1400, 0, false));
    }

    @Test
    void fractionalScale25_exact() {
        assertEquals(400, ChatBubbleScreen.computePanelWidth(1000, 2.5, 1024, 0, false));
    }

    @Test
    void fractionalScale2_8_rounds() {
        assertEquals(286, ChatBubbleScreen.computePanelWidth(800, 2.8, 1200, 0, false));
    }


    @Test
    void windowedMode_keepsConfiguredWidth() {
        assertEquals(200, ChatBubbleScreen.computePanelWidth(1000, 5.0, 437, 0, false));
    }

    @Test
    void physicalWidth_isScaleInvariant() {
        assertEquals(800, ChatBubbleScreen.computePanelWidth(1600, 2.0, 1000, 0, false));
        assertEquals(400, ChatBubbleScreen.computePanelWidth(1600, 4.0, 500, 0, false));
    }

    @Test
    void physicalWidth_leaves2560FullscreenPanelIntact() {
        assertEquals(250, ChatBubbleScreen.computePanelWidth(1000, 4.0, 640, 0, false));
    }

    @Test
    void fullscreen_ignoresWindowFraction() {
        assertEquals(500, ChatBubbleScreen.computePanelWidth(1000, 2.0, 500, 0, true));
    }


    @Test
    void smallWindow_usesAvailableSpace() {
        assertEquals(640, ChatBubbleScreen.computePanelWidth(800, 1.0, 640, 0, false));
    }

    @Test
    void smallWindow_withSidebar_clampsToRemaining() {
        assertEquals(550, ChatBubbleScreen.computePanelWidth(800, 1.0, 640, 90, false));
    }

    @Test
    void sidebarOffset_doesNotShrinkWideEnoughPanel() {
        assertEquals(400, ChatBubbleScreen.computePanelWidth(800, 2.0, 1200, 90, false));
    }


    @Test
    void fullscreen_fillsWholeWidth() {
        assertEquals(960, ChatBubbleScreen.computePanelWidth(1000, 2.0, 960, 0, true));
    }

    @Test
    void fullscreen_keepsSidebarSpace() {
        assertEquals(870, ChatBubbleScreen.computePanelWidth(1000, 2.0, 960, 90, true));
    }

    @Test
    void fullscreen_ignoresPanelWidth() {
        // panel_width irrelevant in fullscreen: even a tiny 400 gives full width
        assertEquals(960, ChatBubbleScreen.computePanelWidth(400, 2.0, 960, 0, true));
    }

    // ---- safety floor and degenerate input ----

    @Test
    void floor_atLeast100() {
        // 400 / 5 = 80 → floor 100
        assertEquals(100, ChatBubbleScreen.computePanelWidth(400, 5.0, 1920, 0, false));
    }

    @Test
    void narrowWindowUsesAvailableSpaceUntilSafetyFloor() {
        assertEquals(200, ChatBubbleScreen.computePanelWidth(800, 1.0, 200, 0, false));
        assertEquals(100, ChatBubbleScreen.computePanelWidth(800, 1.0, 200, 120, false));
    }

    @Test
    void degenerateGuiScale_treatedAsOne() {
        // guiScale <= 0 is a broken window state; fall back to scale 1.0.
        // Window 2000 logical: cap 800 = panel width → cap not binding.
        assertEquals(800, ChatBubbleScreen.computePanelWidth(800, 0.0, 2000, 0, false));
    }

    // ---- message-height cache key: invalidation semantics (2.5.0 open hitch) ----
    //
    // The cache is dropped only when the key changes, so a missed input would
    // serve a stale height after a config/theme/font change. These lock the
    // contract that EVERY input getMsgHeight reads is part of the key.

    private static ChatBubbleScreen.HeightKey hk(int panelW, Object font, int avatar,
                                                 int bubble, boolean recv, int img) {
        return hk(panelW, font, avatar, bubble, recv, img, 0L);
    }

    private static ChatBubbleScreen.HeightKey hk(int panelW, Object font, int avatar,
                                                 int bubble, boolean recv, int img, long reloadGen) {
        return new ChatBubbleScreen.HeightKey(panelW, font, avatar, bubble, recv, img, reloadGen);
    }

    @Test
    void heightKey_equalWhenAllInputsEqual() {
        Object font = new Object();
        assertEquals(hk(400, font, 20, 9, true, 3), hk(400, font, 20, 9, true, 3));
    }

    @Test
    void heightKey_differsOnEachLayoutInput() {
        Object font = new Object();
        ChatBubbleScreen.HeightKey base = hk(400, font, 20, 9, true, 3);
        assertNotEquals(base, hk(401, font, 20, 9, true, 3));            // panel width
        assertNotEquals(base, hk(400, new Object(), 20, 9, true, 3));    // font identity
        assertNotEquals(base, hk(400, font, 21, 9, true, 3));            // avatar size
        assertNotEquals(base, hk(400, font, 20, 10, true, 3));           // bubble size
        assertNotEquals(base, hk(400, font, 20, 9, false, 3));           // receive images
        assertNotEquals(base, hk(400, font, 20, 9, true, 4));            // image version
        assertNotEquals(base, hk(400, font, 20, 9, true, 3, 1L));        // resource reload
    }

    @Test
    void heightKey_identityComparesFontInstance() {
        // A different Font instance (its own glyph metrics) must count as a change.
        // A resource reload that mutates the same instance in place is NOT covered
        // here — that is what reloadGen is for.
        assertEquals(hk(400, null, 20, 9, true, 3), hk(400, null, 20, 9, true, 3));
        assertNotEquals(hk(400, null, 20, 9, true, 3), hk(400, new Object(), 20, 9, true, 3));
    }
}
