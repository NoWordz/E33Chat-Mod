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
    public static final int SIDEBAR_ALPHA = 235, RAIL_ALPHA = 255;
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
            if (!animate) { pressedUntil = 0; duration = 0; target = next; }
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
    private String tooltip;
    private long tooltipSince;
    public boolean tooltipReady(String key, long now) {
        if (!java.util.Objects.equals(key, tooltip)) {
            tooltip = key;
            tooltipSince = now;
        }
        return key != null && now - tooltipSince >= 350;
    }

    private long time, pressedAt;
    private Object pressed;
    private String heldConversation;
    private boolean wasCurrent;

    // Conversation switching is immediate; keep the pressed origin until pointer release.
    public void holdConversation(String key, boolean current) {
        heldConversation = key;
        wasCurrent = current;
    }
    public void releaseConversation() { heldConversation = null; }
    public int conversation(ChatBubbleTheme.Colors colors, String key, boolean current, boolean hot, float alpha) {
        float hover = level(key, Family.ROW, hot, false);
        return hot && key.equals(heldConversation) ? colors.conversation(wasCurrent, 1.5f, alpha)
                : colors.conversation(current, hover, alpha);
    }
    private boolean animate;
    public void frame(long now, boolean enabled) { time = now; animate = enabled; if (!enabled) pressed = null; }
    public void press(Object key, long now) { if (animate) { pressed = key; pressedAt = now; } }
    public float level(Object key, Family family, boolean hot, boolean active) {
        float value = tracks.computeIfAbsent(key, k -> new Track()).sample(family, hot, active, time, animate);
        if (animate && key.equals(pressed) && time - pressedAt < PRESS_MS) return 1.5f;
        return value;
    }
    /** Closing starts at the phase reached at dismissal, even within the first frame. */
    public float popupPhase(long opened, long closed) {
        boolean closing = closed > 0 && closed >= opened;
        if (!animate) return closing ? 0f : 1f;
        long stop = closing ? closed : time;
        float phase = Math.min(1f, Math.max(0, stop - opened) / (float) Family.SURFACE.enterMs);
        if (!closing) return phase;
        float exit = Math.min(1f, Math.max(0, time - closed) / (float) Family.SURFACE.exitMs);
        return phase * (1f - exit);
    }

    /** The exact transform used for both rendering and pointer input until the next frame. */
    public record PopupPose(float alpha, float scale, float dx, float dy) {
        public static final PopupPose HIDDEN = new PopupPose(0, 1, 0, 0);
        public double x(double screenX) { return (screenX - dx) / scale; }
        public double y(double screenY) { return (screenY - dy) / scale; }
        public boolean visible() { return alpha > .02f; }
    }

    public PopupPose popup(AnimationStyle style, long opened, long closed, int width, int height) {
        float phase = style == AnimationStyle.NONE ? 1f : popupPhase(opened, closed);
        float alpha = AnimationCurves.styleCurve(style, phase);
        float scale = style == AnimationStyle.ZOOM ? .85f + .15f * AnimationCurves.easeOutBack(alpha) : 1f;
        float slide = style == AnimationStyle.SLIDE ? (1 - alpha) * 10 : 0;
        return new PopupPose(alpha, scale, (1 - scale) * width / 2, (1 - scale) * height / 2 + slide);
    }

    public static int tint(int from, int to, float t) {
        if (t > 1f) return tint(to, from, Math.min(.42f, (t - 1f) * .84f));
        t = Math.max(0,t);
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            result |= Math.round(a + (b-a)*t) << shift;
        }
        return result;
    }
}
