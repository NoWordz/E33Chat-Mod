package com.niuqu.e33chat.render;

public enum ChatBubbleTheme {
    DARK(0xff1d1e21, 0xffffffff),
    LIGHT(0xfffff3d6, 0xff312719),
    WHITE(0xfffafbfc, 0xff171b22),
    NAVY(0xff172742, 0xfff0f6ff);

    public boolean light() { return luminance(palette.panelBg()) > .5; }
    public int incomingBubble(int configured) {
        if (configured != 0xff4a4a4a) return configured;
        return switch (this) {
            case DARK -> configured;
            case LIGHT -> 0xfffffefa;
            case WHITE -> 0xffffffff;
            case NAVY -> UiFeedback.tint(palette.panelBg(), palette.textPrimary(), .14f);
        };
    }
    public String assets() { return light() ? "light" : "dark"; }
    public ChatBubbleTheme next() { return values()[(ordinal() + 1) % values().length]; }
    public static ChatBubbleTheme preset(String key) {
        for (var theme : values()) if (theme.name().equalsIgnoreCase(key)) return theme;
        return DARK;
    }

    public record Colors(
        int panelBg, int titleBg, int barBg,
        int sidebarBg, int sidebarItemHover, int sidebarItemSelected, int sidebarDivider,
        int divider, int inputBg,
        int textPrimary, int textSecondary, int textMuted,
        int nameColor, int timeColor,
        int popupBg, int popupHover, int popupText,
        int contextBg, int contextHover, int contextText,
        int iconHover,
        int notificationText, int whisperBar,
        int toastBg, int toastText,
        int scrollbar, int scrollbarHover,
        int closeBg, int closeHoverBg, int closeText,
        int systemText, int quoteBar, int duplicateLabel,
        int redDot, int redDotMention,
        int configTitle, int configSection, int configLabel, int configBg,
        int bannerBg, int bannerText, int bannerBar
    ) {
        public int railBg() { return UiFeedback.tint(sidebarBg, 0xff000000, luminance(panelBg) > .5 ? .10f : .55f); }
        public int field(float level) { return UiFeedback.tint(inputBg, sidebarItemSelected, .42f * level); }
        public int row(boolean hot) { return row(hot ? 1f : 0f); }
        public int row(float level) { return UiFeedback.tint(panelBg | 0xff000000, sidebarItemHover, level); }
        public int action(float state, boolean selected) {
            return selected ? UiFeedback.tint(sidebarItemSelected, textPrimary, .08f * state) : action(state);
        }
        public int action(float state) { return UiFeedback.tint(popupHover, sidebarItemHover, state); }
    }

    private final Colors palette;
    ChatBubbleTheme(int base, int ink) {
        palette = derive(base, ink, ACCENT);
    }
    public Colors colors() { return palette; }

    /** Surfaces share one elevation ramp. Selected controls inherit the theme accent. */
    public static Colors derive(int base, int ink, int accent) {
        boolean light = luminance(base) > .5;
        int primary = readable(ink, base);
        int raised = UiFeedback.tint(base, primary, .045f);
        int hover = UiFeedback.tint(UiFeedback.tint(base, primary, .095f), accent, .085f);
        int control = UiFeedback.tint(base, primary, .135f);
        int edge = UiFeedback.tint(base, primary, .16f);
        int selected = UiFeedback.tint(base, accent, light ? .19f : .25f);
        int field = light ? 0xffffffff : UiFeedback.tint(base, primary, .12f);
        int secondary = readable(UiFeedback.tint(primary, base, .17f), control);
        int muted = readable(UiFeedback.tint(primary, base, .32f), selected);
        int focus = readable(accent, raised);
        int danger = light ? 0xffbb2222 : 0xffff6262;
        return new Colors(base | 0xff000000, alphaBlend(raised, 240), raised,
            alphaBlend(UiFeedback.tint(base, 0xff000000, light ? .09f : .44f), UiFeedback.SIDEBAR_ALPHA), hover, selected, edge,
            edge, field, primary, secondary, muted, secondary, muted,
            alphaBlend(raised, 250), control, readable(primary, control),
            alphaBlend(raised, 251), control, readable(primary, control), hover,
            focus, alphaBlend(selected, 220), alphaBlend(base, 238), primary,
            alphaBlend(primary, 90), alphaBlend(primary, 150), edge, control, secondary,
            muted, focus, focus, danger, danger, primary, focus, primary, alphaBlend(base, 220),
            alphaBlend(raised, 245), readable(primary, raised), accent);
    }

    private static double linear(int value) {
        double v = (value & 255) / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static double luminance(int color) {
        return 0.2126 * linear(color >>> 16) + 0.7152 * linear(color >>> 8) + 0.0722 * linear(color);
    }

    public static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x,y) + 0.05) / (Math.min(x,y) + 0.05);
    }

    public static final int ACCENT = 0xFF1E90FF;

    public static int readable(int fg, int bg) {
        if (contrast(fg, bg) >= 4.5) return fg;
        if (contrast(0xFF08121D, bg) >= 4.5) return 0xFF08121D;
        return contrast(0xFFFFFFFF, bg) >= 4.5 ? 0xFFFFFFFF : 0xFF000000;
    }

    public static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int alphaBlend(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }
}
