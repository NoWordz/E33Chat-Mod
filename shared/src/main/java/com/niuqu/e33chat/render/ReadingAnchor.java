package com.niuqu.e33chat.render;

/** Preserve the first visible row start across image resizes. An explicit jump wins. */
public final class ReadingAnchor<M> {
    private M visible;
    private int previousTop;
    private M target;
    private int jumpOffset = -1;
    private int shift;

    public void jumpTo(M message) {
        target = message;
    }

    public void measure(MessageLayout<M> layout) {
        Integer jump = target == null ? null : layout.position(target);
        Integer top = visible == null ? null : layout.position(visible);
        if (jump != null) measure(target, jump);
        if (top != null) measure(visible, top);
    }

    public void measure(M message, int top) {
        if (message == target) jumpOffset = Math.max(0, top - 20);
        if (message == visible) shift = top - previousTop;
    }

    public int jumpOffset() { return jumpOffset; }
    public int shift() { return shift; }

    public void reset() {
        visible = target = null;
        shift = 0;
        jumpOffset = -1;
    }

    public void record(M message, int top, int scrollOffset) {
        if (visible == null && top >= scrollOffset) {
            visible = message;
            previousTop = top;
        }
    }
}
