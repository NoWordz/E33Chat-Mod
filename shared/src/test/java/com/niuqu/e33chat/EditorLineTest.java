package com.niuqu.e33chat;

import com.niuqu.e33chat.render.EditorLine;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EditorLineTest {
    @Test void desktopHitAndScrollDoNotSplitEmojiSequences() {
        for (String emoji : new String[]{"\u2764\ufe0f", "\ud83d\udc69\u200d\ud83d\udcbb", "e\u0301"}) {
            var narrow = EditorLine.desktop(emoji, emoji.length(), 6, 0, cp -> 4, cluster -> 10);
            assertEquals(0, narrow.start());
            assertEquals(emoji.length(), narrow.end());
            String text = "a" + emoji + "b";
            var line = EditorLine.desktop(text, 0, 40, 0, cp -> 4, cluster -> 10);
            assertEquals(1, line.hit(6));
            assertEquals(1 + emoji.length(), line.hit(12));
            var tail = EditorLine.desktop(text, text.length(), 12, 0, cp -> 4, cluster -> 10);
            assertEquals(1 + emoji.length(), tail.start());
            assertEquals(1, tail.hit(-1));
        }
    }

    @Test void mouseMapsToUtf16BoundariesAndScrollsPastVisibleEdges() {
        String text = "a\ud83d\ude00\u4e2db";
        var line = EditorLine.layout(text, 3, 14, cp -> cp < 128 ? 4 : 8);
        assertEquals(1, line.hit(6));
        assertEquals(3, line.hit(11));
        assertEquals(4, line.hit(18));
        var tail = EditorLine.layout(text, text.length(), 14, cp -> cp < 128 ? 4 : 8);
        assertEquals(3, tail.start());
        assertEquals(1, tail.hit(-2));
        assertEquals(12, tail.x(text.length()));
        assertNull(EditorLine.layout("/tp", 3, 40, cp -> 5));
    }

    @Test void clickingInsideScrolledTextKeepsTheSameViewport() {
        var tail = EditorLine.layout("abcdefghij", 10, 22, cp -> 4);
        int cursor = tail.hit(8);
        var clicked = EditorLine.layout(tail.text(), cursor, 22, tail.start(), cp -> 4);
        assertEquals(8, clicked.x(cursor));
        assertEquals(5, clicked.start());
        assertEquals(2, EditorLine.layout("abcdefg", 7, 22, clicked.start(), cp -> 4).start());
    }

    @Test void rightToLeftCaretAndMouseUseTheSameVisualRun() {
        var labels = new com.niuqu.e33chat.render.DesktopLabels<>(image -> image, image -> {});
        var line = labels.position(EditorLine.desktop("\u05d0\u05d1", 2, 60, 0, labels::editorAdvance, labels::editorCluster));
        assertTrue(line.x(0) > line.x(2));
        assertEquals(2, line.hit(0));
        assertEquals(0, line.hit(line.x(0)));
    }

    @Test void complexRunsUseNativeEditing() {
        for (String text : new String[]{"e\u0301", "\u0915\u093f", "\u05d0", "a\u200db"})
            assertNull(EditorLine.layout(text, text.length(), 40, cp -> 4));
    }
}
