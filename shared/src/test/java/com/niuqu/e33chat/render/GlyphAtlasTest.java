package com.niuqu.e33chat.render;

import java.awt.image.BufferedImage;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.niuqu.e33chat.render.DesktopLabels.Style.*;

class GlyphAtlasTest {
    private final HashSet<BufferedImage> live = new HashSet<>();
    private int writes, released;
    private final DesktopLabels<BufferedImage> labels = new DesktopLabels<>(image -> {
        assertTrue(live.add(image));
        return image;
    }, image -> {
        assertTrue(live.remove(image));
        released++;
    }, (page, x, y, tile) -> {
        writes++;
        assertTrue(live.contains(page));
        int w = tile.getWidth(), h = tile.getHeight();
        page.setRGB(x, y, w, h, tile.getRGB(0, 0, w, h, null, 0, w), 0, w);
    });

    @Test void matchesWholeLabelPixels() {
        for (int scale = 1; scale <= 4; scale++) for (var style : new DesktopLabels.Style[]{BODY, STRONG, LABEL, HEADING}) {
            for (String text : new String[]{"AV Wi.gj 123", "中文聊天", "Ellipsis overflow example"}) {
                int limit = text.startsWith("Ell") ? 55 : 160;
                var run = labels.run(text, style, limit, scale);
                if (run == null && text.startsWith("中")) continue; // no CJK font installed
                assertNotNull(run);
                assertTrue(run.quads().size() > 1);
                var expected = labels.get(text, style, limit, scale).texture();
                int w = run.width()*scale, h = run.height()*scale;
                var actual = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                var g = actual.createGraphics();
                try {
                    for (var q : run.quads()) {
                        int x = Math.round(q.x()*scale), y = Math.round(q.y()*scale);
                        int size = q.texture().getWidth();
                        g.drawImage(q.texture(), x, y, x+Math.round(q.w()*scale), y+Math.round(q.h()*scale),
                                Math.round(q.u0()*size), Math.round(q.v0()*size), Math.round(q.u1()*size), Math.round(q.v1()*size), null);
                    }
                } finally { g.dispose(); }
                assertArrayEquals(expected.getRGB(0,0,w,h,null,0,w), actual.getRGB(0,0,w,h,null,0,w), text+style+scale);
            }
        }
    }

    @Test void reuseAndClear() {
        var a = labels.run("abba", BODY, 100, 2);
        assertEquals(2, writes);
        assertSame(a, labels.run("abba", BODY, 100, 2));
        labels.run("ba", BODY, 60, 2);
        assertEquals(2, writes);
        labels.run("ba", STRONG, 60, 2);
        labels.run("ba", BODY, 60, 3);
        assertEquals(6, writes);
        labels.clear();
        labels.clear();
        assertTrue(live.isEmpty());
        assertNotSame(a, labels.run("abba", BODY, 100, 2));
        assertEquals(8, writes);
    }

    @Test void complexAndEmojiStayWhole() {
        assertEquals(1, labels.run("ábc", BODY, 100, 2).quads().size());
        assertEquals(1, labels.run("W", EMOJI, 10, 2).quads().size());
        assertEquals(0, writes);
        labels.clear();
        assertTrue(live.isEmpty());
    }

    @Test void evictionInvalidatesRuns() {
        String text = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        for (int scale = 4; scale <= 16; scale++) {
            var run = labels.run(text, HEADING, 600, scale);
            for (var q : run.quads()) assertTrue(live.contains(q.texture()));
            assertTrue(live.size() <= GlyphAtlas.MAX_PAGES);
        }
        assertTrue(released > 0);
        for (var q : labels.run(text, HEADING, 600, 4).quads()) assertTrue(live.contains(q.texture()));
        labels.clear();
        assertTrue(live.isEmpty());
    }
}
