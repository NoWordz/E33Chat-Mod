package com.niuqu.e33chat.render;

import java.util.function.LongSupplier;

/** One scrollable viewport. A drag owns the thumb until release; wheel events accumulate by direction. */
public final class SmoothScrollPane {
    private final LongSupplier clock;
    private int offset, from, duration;
    private double target;
    private long start;
    private boolean dragging;
    private int anchorY, anchorOffset;

    public SmoothScrollPane(LongSupplier clock) { this.clock = clock; }
    public int offset() { return offset; }
    public boolean dragging() { return dragging; }

    public void setOffset(int value) {
        duration = 0;
        dragging = false;
        offset = Math.max(0, value);
        target = offset;
    }

    public void animateTo(double value, int max, int millis) {
        if (dragging) return;
        target = Math.max(0, Math.min(value, max));
        if (millis <= 0) {
            setOffset((int) Math.round(target));
            return;
        }
        start = clock.getAsLong();
        from = offset;
        duration = millis;
    }

    public void tick(int max, boolean motion) {
        if (duration > 0) {
            target = Math.min(target, max);
            double remaining = motion ? Math.max(0, 1 - (clock.getAsLong() - start) / (double) duration) : 0;
            offset = (int) Math.round(target + (from - target) * remaining * remaining * remaining);
            if (remaining == 0) duration = 0;
        }
        offset = Math.max(0, Math.min(offset, max));
    }

    public void dragStart(int mouseY) {
        duration = 0;
        dragging = true;
        anchorY = mouseY;
        anchorOffset = offset;
    }

    public void dragTo(int mouseY, int trackH, int totalH, int max) {
        if (!dragging || max <= 0) return;
        int travel = trackH - ChatScrollbar.thumbHeight(trackH, totalH);
        if (travel <= 0) return;
        int delta = Math.round((mouseY - anchorY) * (float) max / travel);
        offset = Math.max(0, Math.min(max, anchorOffset + delta));
    }

    public void dragEnd() { dragging = false; }

    public static double wheelTarget(int offset, double target, boolean moving, double distance, int max) {
        double base = moving && (target - offset) * distance < 0 ? target : offset;
        return Math.max(0, Math.min(base - distance, max));
    }

    public void wheel(double delta, int rowPitch, int max, int millis) {
        if (delta == 0 || dragging) return;
        animateTo(wheelTarget(offset, target, duration > 0, delta * rowPitch, max), max, millis);
    }
}
