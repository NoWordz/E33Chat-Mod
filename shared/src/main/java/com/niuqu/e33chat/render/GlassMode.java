package com.niuqu.e33chat.render;

/** Opacity belongs to a material, never to the whole screen or its labels. */
public enum GlassMode {
    DEFAULT(1f, 1f, 1f, 1f, 1f),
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
    private static final ThreadLocal<GlassMode> CURRENT = ThreadLocal.withInitial(() -> DEFAULT);
    public static GlassMode current() { return CURRENT.get(); }
    public GlassMode enter() {
        GlassMode previous = current();
        CURRENT.set(this);
        return previous;
    }
    public static void restore(GlassMode previous) { CURRENT.set(previous); }
    public int chromeAlpha(int original) {
        return this == DEFAULT ? original : Math.round(255 * chrome);
    }
    // The shell already covers the conversation. Composite to the target once.
    public float conversationLayer(float opacity) {
        if (this == DEFAULT) return opacity;
        float target = Math.max(chrome, Math.min(.90f, canvas + opacity - .80f));
        return (target - chrome) / (1f - chrome);
    }
    public int surface(int color) { return ChatBubbleTheme.alphaBlend(color, chromeAlpha(color >>> 24)); }
    public int content(int color) { return ChatBubbleTheme.fade(color, canvas); }
}
