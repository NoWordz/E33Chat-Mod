package com.niuqu.e33chat;

import com.niuqu.e33chat.render.BodyLayout;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.DesktopLabels;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BodyLayoutTest {
    @Test void mixedTextPreservesStylesAndCodePointHitOffsets() {
        var glyphs = java.util.stream.IntStream.of(97, 98, 99, 32, 0x4e2d, 0x1f603).mapToObj(cp ->
            new BodyLayout.Glyph<>(cp, cp > 127, cp > 127 ? 8f : 2.4f)).toList();
        var lines = BodyLayout.wrap(glyphs, 16);
        assertEquals(2, lines.size());
        assertArrayEquals(new int[]{0, 2, 5, 7, 10}, lines.get(0).offsets());
        assertArrayEquals(new int[]{0, 8, 16}, lines.get(1).offsets());
        assertEquals(glyphs, lines.stream().flatMap(line -> line.glyphs().stream()).toList());
        assertEquals(glyphs.size(), BodyLayout.wrap(glyphs, 1).size());
    }

    @Test void wrapNeverSplitsEmojiSequencesOrCombiningMarks() {
        var glyphs = new java.util.ArrayList<BodyLayout.Glyph<Integer>>();
        for (int cp : new int[]{101, 0x301, 0x1f469, 0x200d, 0x1f4bb, 10, 65})
            glyphs.add(new BodyLayout.Glyph<>(cp, 0, 5));
        String composed = "e\u0301\ud83d\udc69\u200d\ud83d\udcbb!";
        assertArrayEquals(new int[]{0, 2}, BodyLayout.boundaries(composed, 6));
        assertArrayEquals(new int[]{0, 2, 7, 8}, BodyLayout.boundaries(composed, 8));
        BodyLayout.clusters(glyphs, s -> 8);
        var lines = BodyLayout.wrap(glyphs, 7);
        assertEquals(java.util.List.of(2, 3, 1), lines.stream().map(l -> l.glyphs().size()).toList());
    }

    @Test void shortRichTextRunsDoNotEvictLabelsOnEachFrame() {
        int[] counts = new int[2];
        var labels = new DesktopLabels<Integer>(img -> ++counts[0], id -> counts[1]++);
        for (int frame = 0; frame < 2; frame++) {
            assertNotNull(labels.get("Chats", DesktopLabels.Style.HEADING, 80, 2));
            for (int i = 0; i < 250; i++) {
                assertNotNull(labels.get(Integer.toString(i), DesktopLabels.Style.BODY, 4096, 2));
            }
        }
        assertEquals(251, counts[0]);
        labels.clear();
        assertEquals(counts[0], counts[1]);
    }

    @Test void settingsStaysInsideBottomRail() {
        for (int height : new int[]{240, 360, 720}) {
            var settings = ComposerLayout.settings(height);
            assertTrue(settings.contains(14, height - 16));
            assertFalse(settings.contains(ComposerLayout.RAIL, height - 16));
            assertFalse(settings.contains(14, height));
        }
    }
}
