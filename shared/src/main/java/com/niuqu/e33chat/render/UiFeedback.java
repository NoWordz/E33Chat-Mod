package com.niuqu.e33chat.render;

/** One owner per screen. Draw and hit-test the same box; emphasis never changes geometry. */
public final class UiFeedback {
    public enum Family {
        TOOL(UiTokens.CONTROL_RADIUS, 90, 120), ACTION(UiTokens.CONTROL_RADIUS, 90, 120), ROW(UiTokens.CONTROL_RADIUS, 90, 120), FIELD(UiTokens.CONTROL_RADIUS, 100, 140),
        SURFACE(UiTokens.SURFACE_RADIUS, UiTokens.POPUP_OPEN_MS, UiTokens.POPUP_CLOSE_MS);
        public final int radius, enterMs, exitMs;
        Family(int radius, int enter, int exit) {
            this.radius = radius; enterMs = enter; exitMs = exit;
        }
    }
    public static final int PANEL_MS = 150, SIDEBAR_MS = 260, MESSAGE_MS = 250, STAGGER_MS = 40;
    public static final int PRESS_MS = 100;
    public static final int SIDEBAR_ALPHA = 243, RAIL_ALPHA = 249;
    public static final int ICON = 12, TARGET = 16, INSET = UiTokens.MD, STEP = 24, MENU_ROW = 20;

    /** State is keyed by control identity, never by screen coordinates. */
    public static final class Track {
        private float start, target;
        private long pressedUntil;
        public void press(long now) { pressedUntil = now + PRESS_MS; }
        private long changed;
        private int duration;
        private float value(long now) {
            if (duration == 0 || now - changed >= duration) return target;
            float t = Math.max(0, now - changed) / (float)duration;
            return start + (target - start) * t * (2 - t);
        }
        public float sample(Family family, boolean hot, boolean active, long now, boolean animate) {
            float next = hot ? 1f : active ? .72f : 0f;
            if (!animate) { duration = 0; target = next; }
            else if (target != next) {
                start = value(now); changed = now; target = next;
                duration = next > start ? family.enterMs : family.exitMs;
            }
            return animate && now < pressedUntil ? 1.5f : value(now);
        }
    }
    private final java.util.Map<Object, Track> tracks = new java.util.LinkedHashMap<>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Object, Track> entry) {
            return size() > 256;
        }
    };
    private long time, pressedAt;
    private Object pressed;
    private boolean animate;
    public void frame(long now, boolean enabled) { time = now; animate = enabled; }
    public void press(Object key, long now) { pressed = key; pressedAt = now; }
    public float level(Object key, Family family, boolean hot, boolean active) {
        float value = tracks.computeIfAbsent(key, k -> new Track()).sample(family, hot, active, time, animate);
        if (animate && key.equals(pressed) && time - pressedAt < PRESS_MS) return 1.5f;
        return value;
    }
    public static int tint(int from, int to, float t) {
        if (t > 1f) return tint(to, ChatBubbleTheme.ACCENT, Math.min(.42f, (t - 1f) * .84f));
        t = Math.max(0,t);
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            result |= Math.round(a + (b-a)*t) << shift;
        }
        return result;
    }
    public static int emphasis(int color, float level, float alpha) {
        if (level > 1) color = tint(color, ChatBubbleTheme.ACCENT, .42f);
        return ChatBubbleTheme.alphaBlend(color, Math.round(255 * alpha * Math.min(1, level)));
    }
}
