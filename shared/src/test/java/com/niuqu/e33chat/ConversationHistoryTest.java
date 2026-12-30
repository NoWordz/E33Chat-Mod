package com.niuqu.e33chat;

import com.niuqu.e33chat.render.ConversationHistory;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConversationHistoryTest {
    record Line(boolean whisper, String whisperPartner, String group, String body)
            implements ConversationHistory.Line {}

    @Test void selectingAContactDoesNotCreateHistoryOrBorrowAnotherPreview() {
        var history = new ConversationHistory<Line>();
        var online = java.util.Map.of("River", java.util.UUID.randomUUID(), "Sky", java.util.UUID.randomUUID());
        var contacts = com.niuqu.e33chat.render.SidebarRows.collect(true, online, history.recent(), "Robin", n -> false, "", "World");
        assertEquals(List.of("River", "Sky"), contacts.names());
        assertTrue(history.visible("Sky").isEmpty());
        assertTrue(history.recent().isEmpty());
        history.add(new Line(true, "River", null, "bridge"));
        history.add(new Line(false, null, null, "torch"));
        history.add(new Line(true, null, null, "unassigned"));
        var chats = com.niuqu.e33chat.render.SidebarRows.collect(false, online, history.recent(), "Robin", n -> false, "", "World");
        assertEquals(List.of("River"), chats.names());
        assertNull(history.latest("Sky"));
        assertEquals("torch", history.latest(null).body());
        assertEquals("bridge", history.latest("River").body());
        history.add(new Line(true, "Sky", null, "map"));
        assertEquals("map", history.latest("Sky").body());
        assertEquals("bridge", history.latest("River").body());
        assertEquals(1, history.visible(null).size());
    }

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
    @Test void snapshotsAndRosterChanges() {
        var h = new ConversationHistory<Line>();
        h.add(new Line(true, "River", null, "one"));
        var old = h.visible("River");
        h.add(new Line(false, null, null, "world"));
        assertSame(old, h.visible("River"));
        h.add(new Line(true, "River", null, "two"));
        assertEquals(1, old.size());
        var cache = new com.niuqu.e33chat.render.SidebarRows.Cache();
        var roster = new java.util.HashMap<String, java.util.UUID>();
        roster.put("River", java.util.UUID.randomUUID());
        var hidden = new java.util.ArrayList<String>();
        java.util.function.Function<String, com.niuqu.e33chat.render.SidebarRows> rows = query ->
            cache.resolve(true, roster.keySet(), n -> n, roster::get, h.recent(), "Me", hidden, hidden::contains, query, "World");
        var first = rows.apply("");
        assertSame(first, rows.apply(""));
        roster.put("River", java.util.UUID.randomUUID());
        assertNotSame(first, rows.apply(""));
        assertTrue(rows.apply("Sky").names().isEmpty());
        assertEquals(List.of("River"), rows.apply("").names());
        hidden.add("River");
        assertTrue(rows.apply("").names().isEmpty());
    }
}
