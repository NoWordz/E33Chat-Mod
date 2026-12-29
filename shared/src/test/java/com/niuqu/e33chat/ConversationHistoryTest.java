package com.niuqu.e33chat;

import com.niuqu.e33chat.render.ConversationHistory;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConversationHistoryTest {
    record Line(boolean whisper, String whisperPartner, String group, String body)
            implements ConversationHistory.Line {}

    @Test void snapshotsFollowEditsBackfillTrimAndWorldChange() {
        var history = new ConversationHistory<Line>();
        var publicLine = new Line(false, null, null, "world");
        var first = new Line(true, "A", null, "first");
        var last = new Line(true, "A", null, "last");
        history.addAll(List.of(publicLine, first, new Line(true, "B", null, "middle"), last,
                new Line(false, null, "hidden", "private group")));
        assertEquals(List.of(publicLine), history.visible(null));
        assertSame(publicLine, history.latest(null));
        assertEquals(List.of("A", "B"), List.copyOf(history.recent()));
        assertEquals(List.of(first, last), history.visible("A"));
        assertSame(history.visible("A"), history.visible("A"));
        var replacement = new Line(true, "B", null, "merged");
        history.set(3, replacement);
        assertSame(replacement, history.latest("B"));
        assertEquals(List.of("B", "A"), List.copyOf(history.recent()));
        history.addAll(0, List.of(first));
        assertEquals(2, history.visible("A").size());
        history.removeIf(line -> line == first);
        assertNull(history.latest("A"));
        history.clear();
        assertTrue(history.recent().isEmpty());
        assertNull(history.latest(null));
    }
}
