package com.niuqu.e33chat;

import com.niuqu.e33chat.render.CommandPanel;
import com.niuqu.e33chat.render.ComposerLayout;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommandPanelTest {
    @Test void cursorNearRightEdgeKeepsLastRowInsideChatAndClearOfTools() {
        var composer = new ComposerLayout(140, 220, 184);
        var panel = CommandPanel.fit(composer, 320, 500, 60);
        assertEquals(composer.field().x(), panel.x());
        assertEquals(composer.field().w(), panel.width());
        assertTrue(panel.y() + panel.height() < composer.top());
        assertEquals(7, panel.hit(200, panel.top(8) - 1));
        assertEquals(-1, panel.hit(200, panel.top(8)));
    }

    @Test void marginConsumesClickWithoutApplyingAnEntry() {
        var panel = CommandPanel.fit(new ComposerLayout(0, 164, 182), 0, 30, 3);
        assertTrue(panel.contains(panel.x(), panel.top(1)));
        assertEquals(-1, panel.hit(panel.x(), panel.top(1)));
        assertEquals(-1, panel.hit(30, panel.top(0)-1));
        assertEquals(0, panel.hit(30, panel.top(1)-1));
        assertEquals(1, panel.hit(30, panel.top(1)));
        assertEquals(-1, panel.hit(30, panel.top(3)));
    }
}
