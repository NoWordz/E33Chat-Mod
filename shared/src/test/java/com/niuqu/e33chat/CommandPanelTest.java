package com.niuqu.e33chat;

import com.niuqu.e33chat.render.CommandPanel;
import com.niuqu.e33chat.render.ComposerLayout;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommandPanelTest {
    @Test void shortWindowReservesTitleAndKeepsKeyboardSelectionVisible() {
        var composer = new ComposerLayout(0, 108, 182);
        var panel = CommandPanel.fit(composer, 0, 30, 20);
        assertEquals(4, panel.rows());
        assertTrue(panel.y() >= ComposerLayout.HEADER_HEIGHT);
        assertTrue(panel.y() + panel.height() < composer.top());
        assertEquals(1, panel.reveal(0, 4));
        assertEquals(16, panel.reveal(0, 19));
        assertEquals(0, panel.reveal(16, 0));
        assertEquals(5, panel.reveal(5, 7));
    }

    @Test void partiallyScrolledRowsMatchWhatIsVisible() {
        var panel = new CommandPanel(0, 10, 100, 8);
        int offset = CommandPanel.ROW + 3;
        assertEquals(1, panel.hit(30, panel.top(0), offset));
        assertEquals(2, panel.hit(30, panel.top(1) - 3, offset));
        assertEquals(9, panel.hit(30, panel.top(8) - 1, offset));
        assertEquals(-1, panel.hit(30, panel.top(8), offset));
    }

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
