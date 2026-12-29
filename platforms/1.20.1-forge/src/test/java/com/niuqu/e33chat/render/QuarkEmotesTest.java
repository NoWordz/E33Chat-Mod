package com.niuqu.e33chat.render;

import com.niuqu.e33chat.render.ComposerLayout.Box;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QuarkEmotesTest {
    @Test void toggleAndGridUsePaintedBoundsAfterResize() {
        for (int width : new int[]{105, 174, 340}) {
            var layout = new ComposerLayout(173, 115, width, false);
            var toggle = new Box(623, 290, 75, 20);
            var grid = new Box(624, 265, 24, 24);
            var p = QuarkEmotes.place(layout, toggle, List.of(grid));
            int x = toggle.x() + p.dx(), y = toggle.y() + p.dy();
            assertTrue(p.contains(x, y));
            assertTrue(p.contains(x + 1, y - 25));
            assertFalse(p.contains(x + 75, y));
            assertFalse(p.contains(623, 290));
            assertTrue(x + 75 <= layout.field().x() + layout.field().w());
            assertFalse(p.contains(layout.tool(ComposerLayout.Tool.EMOJI).x(), layout.top()));
            assertTrue(y + 20 <= layout.field().y());
        }
    }

    @Test void subtitleGridClearsTheEditor() {
        var layout = new ComposerLayout(0, 130, 240, true);
        var p = QuarkEmotes.place(layout, new Box(220, 2, 75, 20), List.of(new Box(221, 52, 24, 24)));
        var collapsed = QuarkEmotes.place(layout, p.anchor(), p.items(), false);
        assertEquals(p.dy(), collapsed.dy());
        assertFalse(collapsed.contains(221 + p.dx(), 52 + p.dy()));
        assertTrue(76 + p.dy() <= layout.field().y());
        assertTrue(p.contains(221 + p.dx(), 52 + p.dy()));
    }
}
