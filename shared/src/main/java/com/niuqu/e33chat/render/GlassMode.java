package com.niuqu.e33chat.render;

/** Opacity belongs to a material, never to the whole screen or its labels. */
public enum GlassMode {
    DEFAULT(.80f, .92f, 1f, .90f, 1f),
    HALF(.90f, .82f, .99f, 1f, .96f),
    FULL(.80f, .72f, .96f, .90f, .89f);

    public final float canvas, chrome, popup, control, rail;
    GlassMode(float canvas, float chrome, float popup, float control, float rail) {
        this.rail = rail;
        this.canvas = canvas;
        this.chrome = chrome;
        this.popup = popup;
        this.control = control;
    }
    public String key() { return "e33chat.config.glass." + name().toLowerCase(java.util.Locale.ROOT); }
    public GlassMode next() { return values()[(ordinal()+1)%values().length]; }
    public record Layers(float canvas, float chrome, float popup, float control, float rail) {
        public static Layers percent(int canvas, int chrome, int popup, int control, int rail) {
            return new Layers(canvas / 100f, chrome / 100f, popup / 100f, control / 100f, rail / 100f);
        }

        public GlassMode nextPreset(GlassMode fallback) {
            for (GlassMode mode : values()) if (equals(mode.layers())) return mode.next();
            return fallback;
        }

        public String key() {
            for (GlassMode mode : values()) if (equals(mode.layers())) return mode.key();
            return "e33chat.config.glass.custom";
        }

        public Layers enter() {
            Layers previous = current();
            CURRENT.set(this);
            return previous;
        }

        public int chromeAlpha() { return Math.round(255 * chrome); }
        public int surface(int color) { return ChatBubbleTheme.alphaBlend(color, chromeAlpha()); }
        public int content(int color) { return ChatBubbleTheme.fade(color, canvas); }
    }

    /** Legacy per-control settings remain readable, but no longer override the material families. */
    public static Layers chat(int panelOpacity) {
        return new Layers(panelOpacity / 100f, DEFAULT.chrome, DEFAULT.popup, DEFAULT.control, DEFAULT.rail);
    }

    public Layers layers() { return new Layers(canvas, chrome, popup, control, rail); }
    private static final ThreadLocal<Layers> CURRENT = ThreadLocal.withInitial(DEFAULT::layers);
    public static Layers current() { return CURRENT.get(); }
    public static void restore(Layers previous) { CURRENT.set(previous); }
}
