package com.niuqu.e33chat.render;

/** One owner per screen. Draw and hit-test the same box; emphasis never changes geometry. */
public final class UiFeedback {
    public enum Family {
        TOOL(UiTokens.CONTROL_RADIUS, 90, 120), ACTION(UiTokens.CONTROL_RADIUS, 90, 120), ROW(UiTokens.CONTROL_RADIUS, 90, 120), FIELD(UiTokens.CONTROL_RADIUS, 100, 140),
        SELECTION(UiTokens.CONTROL_RADIUS, 200, 200),
        SURFACE(UiTokens.SURFACE_RADIUS, UiTokens.POPUP_OPEN_MS, UiTokens.POPUP_CLOSE_MS);
        public final int radius, enterMs, exitMs;
        Family(int radius, int enter, int exit) {
            this.radius = radius; enterMs = enter; exitMs = exit;
        }
    }
    public static final int CHAT_MS = 300, PANEL_MS = 200, SIDEBAR_MS = 320, MESSAGE_MS = 220, STAGGER_MS = 40;
    public static final int PRESS_PEAK_MS = 60, PRESS_MS = 160;
    public static final int POPUP_TRAVEL = 12;
    private static float opacity = 1;
    public static float opacity() { return opacity; }
    public static void opacity(float value) { opacity = value; }

    /** Child screens slide in from below. Reverse from the last painted position. */
    public static final class ScreenSlide {
        private long opened = -1, closed = -1;
        private float progress, closeFrom;
        private int offset;

        public boolean closing() { return closed >= 0; }
        public int offset() { return offset; }
        public float alpha() { return progress; }

        public int frame(long now, int travel, boolean enabled) {
            if (opened < 0) opened = now;
            if (!enabled) progress = closing() ? 0 : 1;
            else if (closing()) progress = closeFrom * exit(now - closed);
            else progress = enter(now - opened);
            offset = Math.round(travel * (1 - progress));
            return offset;
        }

        public void close(long now) {
            if (closing()) return;
            closeFrom = progress;
            closed = now;
        }

        public int backdrop(int strength) {
            return Math.round(strength * progress);
        }

        public boolean finished(long now) {
            return closing() && (closeFrom == 0 || now - closed >= UiTokens.POPUP_CLOSE_MS);
        }
    }

    public record MessagePose(float alpha, int offset, float scale) {}

    private static final MessagePose REST = new MessagePose(1, 0, 1);

    // AtomChat MessageListView: start on first paint, never animate pre-open history.
    private final long opened = System.currentTimeMillis();
    private final java.util.IdentityHashMap<Object, Long> firstPaint = new java.util.IdentityHashMap<>();
    private long lastPrune;

    public MessagePose entrance(Object row, long timestamp, long now, boolean own, boolean system, AnimationStyle style) {
        if (now - lastPrune >= 1000) {
            firstPaint.values().removeIf(start -> now - start > 5000);
            lastPrune = now;
        }
        if (style == AnimationStyle.NONE || timestamp < opened || timestamp > now || now - timestamp > 5000) return REST;
        Long start = firstPaint.get(row);
        if (start == null) firstPaint.put(row, start = now);
        return message(system ? AnimationStyle.FADE : style, now - start, own);
    }

    public static MessagePose message(AnimationStyle style, long age, boolean own) {
        if (style == AnimationStyle.NONE || age >= MESSAGE_MS) return REST;
        float t = Math.max(0, age) / (float) MESSAGE_MS;
        float u = 1f - t;
        float fade = 1f - u * u;
        float travel = u * u * (u + 1.6f * (u - 1f));
        int offset = style == AnimationStyle.SLIDE ? Math.round(travel * 17.5f) * (own ? 1 : -1) : 0;
        float scale = style == AnimationStyle.ZOOM ? .8f + .2f * AnimationCurves.easeOutBack(t) : 1;
        return new MessagePose(fade, offset, scale);
    }

    public static int edgeDepth(int remaining, int heightPixels, double scale) {
        return Math.max(0, Math.min(heightPixels / 2, (int) Math.round(Math.min(14, remaining) * scale)));
    }

    public static float rise(float phase) {
        float t = Math.max(0, Math.min(1, phase));
        float u = 1 - t;
        return 1 - u * u * u * (1 + 3 * t);
    }

    private static float pulse(float base, long elapsed) {
        if (elapsed < 0 || elapsed >= PRESS_MS) return base;
        float amount = elapsed < PRESS_PEAK_MS ? AnimationCurves.easeOutCubic(elapsed / (float) PRESS_PEAK_MS)
                : 1 - rise((elapsed - PRESS_PEAK_MS) / (float) (PRESS_MS - PRESS_PEAK_MS));
        return base + (1.5f - base) * amount;
    }
    public static final int SIDEBAR_ALPHA = 235, RAIL_ALPHA = 255;
    public static final int ICON = 12, TARGET = ControlPaint.EMBEDDED, INSET = UiTokens.MD, STEP = 24, MENU_ROW = ControlPaint.STANDARD;

    /** State is keyed by control identity, never by screen coordinates. */
    public static final class Track {
        private float start, target;
        private Track hold;
        private long pressedUntil;
        public void press(long now) { pressedUntil = now + PRESS_MS; }
        private long changed;
        private int duration;
        private float value(long now) {
            if (duration == 0 || now - changed >= duration) return target;
            float t = Math.max(0, now - changed) / (float)duration;
            return start + (target - start) * (slide ? rise(t) : 1 - (1 - t) * (1 - t) * (1 - t));
        }
        private boolean initialized, slide;

        public float position(float next, long now, boolean animate) {
            return position(next, Family.ACTION, now, animate);
        }

        private float position(float next, Family family, long now, boolean animate) {
            float result = interpolate(next, family, now, initialized && animate);
            initialized = true;
            return result;
        }

        private float interpolate(float next, Family family, long now, boolean animate) {
            if (!animate) {
                duration = 0;
                target = next;
            } else if (target != next) {
                start = value(now);
                slide = family == Family.SELECTION;
                changed = now;
                target = next;
                duration = next > start ? family.enterMs : family.exitMs;
            }
            return value(now);
        }

        public float sample(Family family, boolean hot, boolean active, long now, boolean animate) {
            if (!animate) pressedUntil = 0;
            float level = interpolate(hot ? 1f : active ? .72f : 0f, family, now, animate);
            return pulse(level, now - pressedUntil + PRESS_MS);
        }
    }
    private final java.util.Map<Object, Track> tracks = new java.util.LinkedHashMap<>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Object, Track> entry) {
            return size() > 256;
        }
    };
    private final java.util.Map<Object, Track> selections = new java.util.LinkedHashMap<>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Object, Track> entry) {
            return size() > 256;
        }
    };
    public float selection(Object key, boolean selected) {
        return selections.computeIfAbsent(key, k -> new Track()).position(selected ? 1 : 0, time, animate);
    }
    private String clippedMenuLabel;

    public void clippedMenuLabel(String text) { clippedMenuLabel = text; }

    public String menuTooltip() {
        return tooltipReady(clippedMenuLabel, time) ? clippedMenuLabel : null;
    }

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
        press(key, time);
        wasCurrent = current;
    }
    public void releaseConversation() { heldConversation = null; }
    public int conversation(ChatBubbleTheme.Colors colors, String key, boolean current, boolean hot, float alpha) {
        float hover = level(key, Family.ROW, hot, false);
        boolean held = hot && key.equals(heldConversation);
        float selected = selection(key, held ? wasCurrent : current);
        hover = heldLevel(key, hover, held);
        return tint(colors.conversation(false, hover, alpha), colors.conversation(true, hover, alpha), selected);
    }
    private boolean animate;
    public void frame(long now, boolean enabled) {
        time = now;
        animate = enabled;
        clippedMenuLabel = null;
        if (!enabled) pressed = null;
    }
    public void press(Object key, long now) { if (animate) { pressed = key; pressedAt = now; } }
    public float selectionPosition(Track track, int index) {
        return track.position(index, Family.SELECTION, time, animate);
    }
    public float scrollbarOpacity(boolean hovering, boolean dragging) {
        float hover = level("message-scrollbar", Family.TOOL, hovering || dragging, false);
        return dragging ? 170 : 102 + 34 * hover;
    }
    public float sliderPosition(Track track, float value, boolean dragging) {
        return track.position(value, time, animate && !dragging);
    }
    public int depression(Object key) {
        if (!animate || !key.equals(pressed)) return 0;
        Track track = tracks.get(key);
        return pressOffset(pulse(track == null ? 0 : track.value(time), time - pressedAt));
    }

    public static int pressOffset(float level) {
        return Math.round(Math.max(0, level - 1) * 4);
    }

    /** Strength of the shared press sheen. Hover and selection stay below it. */
    public static float pressHighlight(float level) {
        return Math.max(0, Math.min(1, (level - 1f) / .5f));
    }

    public float heldLevel(Object key, float level, boolean held) {
        Track track = tracks.computeIfAbsent(key, k -> new Track());
        if (held && track.hold == null) track.hold = new Track();
        if (track.hold == null) return level;
        float pressure = track.hold.sample(Family.ACTION, held, false, time, animate);
        return level + (1.5f - level) * pressure;
    }

    public float level(Object key, Family family, boolean hot, boolean active) {
        float value = tracks.computeIfAbsent(key, k -> new Track()).sample(family, hot, active, time, animate);
        if (animate && key.equals(pressed)) return pulse(value, time - pressedAt);
        return value;
    }
    /** Closing starts at the phase reached at dismissal, even within the first frame. */
    public float popupPhase(long opened, long closed) {
        return phase(opened, closed, Family.SURFACE.enterMs, Family.SURFACE.exitMs);
    }

    private float phase(long opened, long closed, int enterMs, int exitMs) {
        boolean closing = closed > 0 && closed >= opened;
        if (!animate) return closing ? 0f : 1f;
        long stop = closing ? closed : time;
        float phase = Math.min(1f, Math.max(0, stop - opened) / (float) enterMs);
        if (!closing) return phase;
        float exit = Math.min(1f, Math.max(0, time - closed) / (float) exitMs);
        return phase * (1f - exit);
    }

    /** The exact transform used for both rendering and pointer input until the next frame. */
    public record PopupPose(float alpha, float scale, float dx, float dy) {
        public static final PopupPose HIDDEN = new PopupPose(0, 1, 0, 0);
        public double x(double screenX) { return (screenX - dx) / scale; }
        public double y(double screenY) { return (screenY - dy) / scale; }
        public boolean visible() { return alpha > .02f; }
    }

    private static float enter(long elapsed) {
        return rise(elapsed / (float) UiTokens.POPUP_OPEN_MS);
    }

    private static float exit(long elapsed) {
        return 1 - ComposerLayout.slide(elapsed / (float) UiTokens.POPUP_CLOSE_MS);
    }

    private float popupAlpha(long opened, long closed) {
        boolean closing = closed > 0 && closed >= opened;
        if (!animate) return closing ? 0 : 1;
        return closing ? enter(closed - opened) * exit(time - closed) : enter(time - opened);
    }

    public PopupPose preview(AnimationStyle style, long opened, long closed) {
        return popup(style, opened, closed, 0, 0);
    }

    public PopupPose context(long opened, long closed) {
        float alpha = popupAlpha(opened, closed);
        return new PopupPose(alpha, 1, 0, (alpha - 1) * POPUP_TRAVEL);
    }

    public PopupPose popup(AnimationStyle style, long opened, long closed, int width, int height) {
        float alpha = style == AnimationStyle.NONE ? 1f : popupAlpha(opened, closed);
        return new PopupPose(alpha, 1, 0, (1 - alpha) * POPUP_TRAVEL);
    }

    public static int highlight(int color, float amount) {
        return tint(color, color | 0xffffff, amount);
    }

    public static int tint(int from, int to, float t) {
        if (t > 1f) {
            float pressure = pressHighlight(t);
            return highlight(to, .15f * (float) Math.sqrt(pressure));
        }
        t = Math.max(0,t);
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            result |= Math.round(a + (b-a)*t) << shift;
        }
        return result;
    }
}
