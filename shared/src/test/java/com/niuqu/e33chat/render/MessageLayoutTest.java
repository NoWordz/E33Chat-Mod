package com.niuqu.e33chat.render;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MessageLayoutTest {
    record Row(int minute, String whisperPartner) implements ConversationHistory.Line {
        public String group() { return null; }
        public boolean whisper() { return whisperPartner != null; }
    }
    final ConversationHistory<Row> history = new ConversationHistory<>();
    final MessageLayout<Row> layout = new MessageLayout<>();
    int measured, height = 40;
    int measure(boolean compact) {
        return layout.measure(history.visible(null), history, 6, 1, compact, 2, 12, 10,
                Row::minute, (a, b) -> true, row -> { measured++; return height; });
    }
    @Test void coldHistoryWrapsOnlyViewportAndPreservesBottomAndReadingPosition() {
        for (int i = 0; i < 10000; i++) history.add(new Row(i, null));
        int limit = measure(false) - 400;
        measured = 0;
        int end = layout.refine(limit, 400, limit, 12, row -> { measured++; return 17; });
        assertEquals(layout.totalHeight() - 400, end);
        assertTrue(measured < 250);
        assertEquals(17, layout.top(9999) - layout.top(9998) - 10 - 6);
        int middle = layout.top(4000) + 3;
        int corrected = layout.refine(middle, 400, end, 12, row -> 85);
        assertEquals(layout.top(4000) + 3, corrected);
        assertEquals(4000, layout.first(corrected));
        assertEquals(layout.top(4000), layout.position(history.get(4000)));
        assertEquals(85, layout.separator(4001) - layout.top(4000));
    }

    @Test void imageLimitFitsNarrowPanelsAndCapsBothDimensions() {
        assertEquals(1, BubbleLayout.imageLimit(-4));
        assertEquals(97, BubbleLayout.imageLimit(97));
        assertEquals(70, BubbleLayout.IMAGE_HEIGHT);
        assertEquals(110, BubbleLayout.imageLimit(1200));
        assertTrue(SvgIcons.id("image") > 0);
        assertNotEquals(SvgIcons.id("trash"), SvgIcons.id("image"));
    }
    @Test void skipsOffscreenRowsAndRetainsStoreIndices() {
        assertEquals(0, measure(true));
        assertEquals(0, layout.first(0));
        history.addAll(List.of(new Row(1,null), new Row(1,"Sky"), new Row(1,null), new Row(2,null)));
        assertEquals(148, measure(true));
        assertEquals(0, layout.separator(0));
        assertEquals(-1, layout.separator(1));
        assertEquals(86, layout.separator(2));
        assertEquals(2, layout.index(1));
        assertTrue(layout.grouped(1));
        assertFalse(layout.grouped(2));
        assertFalse(layout.grouped(3));
        assertEquals(0, layout.first(55));
        assertEquals(1, layout.first(56));
        assertEquals(2, layout.first(90));
        assertEquals(3, layout.first(142));
        assertEquals(148, measure(true));
        assertEquals(3, measured);
        assertEquals(164, measure(false));
    }
    @Test void echoReplacementAndImageResizeUpdateJumpAndAnchor() {
        Row a = new Row(1,null), b = new Row(1,null);
        history.add(a);
        measure(true);
        history.add(b);
        measure(true);
        assertEquals(58, layout.position(b));
        Row echo = new Row(1,null);
        history.set(1, echo);
        measure(true);
        assertNull(layout.position(b));
        var anchor = new ReadingAnchor<Row>();
        anchor.record(echo, layout.top(1), 40);
        anchor.jumpTo(echo);
        height += 30;
        layout.invalidate();
        measure(true);
        anchor.measure(layout);
        assertEquals(30, anchor.shift());
        assertEquals(68, anchor.jumpOffset());
    }
    @Test void singleTipAndCompactJoinsMirrorAcrossSenders() {
        for (boolean own : new boolean[]{true,false}) {
            int sign = own ? 1 : -1;
            assertEquals(2f * sign, BubbleLayout.mode(own,false,false,30));
            assertEquals(3f * sign, BubbleLayout.mode(own,false,true,30));
            assertEquals(2f * sign, BubbleLayout.mode(own,true,false,30));
            float middle = sign * BubbleLayout.mode(own,true,true,30);
            assertTrue(middle > 4 && middle < 5);
        }
    }
    @Test void panelOpacityOnlyChangesTheCanvas() {
        var layers = GlassMode.chat(25);
        assertEquals(.25f, layers.canvas());
        assertEquals(GlassMode.DEFAULT.popup, layers.popup());
        assertEquals(GlassMode.DEFAULT.control, layers.control());
        assertEquals(GlassMode.DEFAULT.chrome, layers.chrome());
        assertEquals(GlassMode.DEFAULT.rail, layers.rail());
    }

    @Test void avatarFollowsPaintedRowAndAnimation() {
        int[] rect = {198, 74, 40, 17, 2, 170, 61, 0};
        BubbleLayout.position(rect, false, 20, 0, 1f, 0, 0);
        assertTrue(BubbleLayout.hitsAvatar(rect, 176, 67));
        BubbleLayout.position(rect, false, 20, 10, .5f, 200, 71);
        assertTrue(BubbleLayout.hitsAvatar(rect, 195, 66));
        assertFalse(BubbleLayout.hitsAvatar(rect, 205, 66));
        BubbleLayout.position(rect, true, 20, 0, 1f, 0, 0);
        assertFalse(BubbleLayout.hitsAvatar(rect, 195, 66));
    }
}
