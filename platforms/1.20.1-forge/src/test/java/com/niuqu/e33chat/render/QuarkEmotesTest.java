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

    @Test void tallGridFitsAboveTheEditorAndUsesScaledHitboxes() {
        var layout = new ComposerLayout(0, 70, 213, false);
        var top = new Box(351, 50, 24, 24);
        var toggle = new Box(350, 200, 75, 20);
        var p = QuarkEmotes.place(layout, toggle, List.of(top));
        assertTrue(p.scale() < 1);
        assertTrue(p.dy() + top.y() * p.scale() >= 0);
        assertTrue(p.contains(p.dx() + 360 * p.scale(), p.dy() + 60 * p.scale()));
        assertTrue(p.contains(p.dx() + 360 * p.scale(), p.dy() + 210 * p.scale()));
        assertFalse(p.contains(p.dx() + 360 * p.scale(), p.dy() + 120 * p.scale()));
    }

    @Test void fractionalMouseCoordinatesMatchQuarkRenderPixels() {
        var p = new QuarkEmotes.Placement(-100, -20, .5f, new Box(350, 200, 75, 20),
                List.of(new Box(351, 50, 24, 24)));
        assertEquals(350, p.localX(75.75));
        assertFalse(p.contains(75.75, 6));
        assertTrue(p.contains(76, 6));
        assertFalse(p.contains(88, 6));
    }
}
