package com.niuqu.e33chat.render;

public enum ChatBubbleTheme {
    DARK(0xff191c22, 0xfff1f3f7, 0xff579aff),
    LIGHT(0xfffff6e4, 0xff372b20, 0xffae601e),
    WHITE(0xfffafbfd, 0xff192331, 0xff2866cc),
    NAVY(0xff16263b, 0xffebf4ff, 0xff51b6ed);

    public boolean light() { return luminance(palette.panelBg()) > .5; }
    public int incomingBubble(int configured) {
        return configured == 0xff4a4a4a ? palette.incoming() : configured;
    }
    public String assets() { return light() ? "light" : "dark"; }
    public ChatBubbleTheme next() { return values()[(ordinal() + 1) % values().length]; }
    public static ChatBubbleTheme preset(String key) {
        for (var theme : values()) if (theme.name().equalsIgnoreCase(key)) return theme;
        return DARK;
    }

    /** All card states are opaque material colors. The renderer applies glass once. */
    public record CardStates(int rest, int hover, int down, int current, int currentHover, int currentDown) {
        public int color(boolean selected, float level) {
            if (level > 1) return UiFeedback.tint(selected ? currentHover : hover, selected ? currentDown : down, UiFeedback.pressHighlight(level));
            return selected ? UiFeedback.tint(current, currentHover, level) : UiFeedback.tint(rest, hover, level);
        }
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
        int bannerBg, int bannerText, int bannerBar, int accentFill,
        int railBg, int buttonBg, int incoming, int quoteBg, int focusRing, int selection,
        int sliderTrack, int switchOff, int scrim, CardStates cards
    ) {
        public int dangerSurface(float level) {
            return UiFeedback.tint(popupBg, redDot, .12f + .14f * Math.min(1, level));
        }
        public int dangerText(int background) {
            int endpoint = luminance(background) > .179 ? 0xff000000 : 0xffffffff;
            for (int step = 0; step <= 100; step += 5) {
                int ink = UiFeedback.tint(redDot, endpoint, step / 100f);
                if (contrast(ink, background) >= 4.5) return ink;
            }
            return endpoint;
        }
        /** Selection persists independently of the pointer entering or leaving a row. */
        public int navigation(float selected, float hover, float alpha) {
            if (hover == 0) return navigation(true, 0, alpha * selected);
            return UiFeedback.tint(navigation(false, hover, alpha), navigation(true, hover, alpha), selected);
        }
        public int navigation(boolean current, float hover, float alpha) {
            if (!current) return emphasis(sidebarItemHover, hover, alpha);
            return fade(cards.color(true, hover), alpha);
        }
        public int conversation(boolean current, float hover, float alpha) {
            return fade(cards.color(current, hover), alpha);
        }
        public int popupItem(boolean current, float level, float alpha) {
            return current ? fade(state(selection, sidebarItemSelected, level), alpha)
                    : emphasis(popupHover, level, alpha);
        }
        public int emphasis(int color, float level, float alpha) {
            float pressure = UiFeedback.pressHighlight(level);
            color = UiFeedback.highlight(UiFeedback.tint(color, bannerBar, .055f * pressure), .09f * pressure);
            return alphaBlend(color, Math.round(255 * alpha * Math.min(1, level)));
        }
        private static int state(int rest, int hover, float level) {
            return level <= 1f ? UiFeedback.tint(rest, hover, level)
                : UiFeedback.highlight(hover, .055f * UiFeedback.pressHighlight(level));
        }
        public static int brandedAction(int color, float level) {
            return state(color, UiFeedback.highlight(color, .09f), level);
        }
        public int field(float level) { return cards.color(false, level); }
        public int editor(float level) {
            return UiFeedback.tint(UiFeedback.tint(inputBg, panelBg, .58f), sidebarItemSelected, .38f * level);
        }
        public int tool(float level, boolean active) { return state(active ? sidebarItemSelected : inputBg, active ? selection : iconHover, level); }
        public int row(boolean hot) { return row(hot ? 1f : 0f); }
        public int row(float level) { return state(panelBg, sidebarItemHover, level); }
        public int action(float level, boolean selected) {
            return selected ? state(selection, sidebarItemSelected, level) : action(level);
        }
        public int action(float level) { return state(buttonBg, UiFeedback.tint(UiFeedback.tint(buttonBg, textPrimary, .09f), bannerBar, .07f), level); }
        public int send(float level) { return UiFeedback.highlight(accentFill, .055f * level); }
        public int switchTrack(float position, float level) {
            return UiFeedback.highlight(UiFeedback.tint(switchOff, accentFill, position), .09f * level);
        }
        public int outgoing(int configured) { return configured == ACCENT ? accentFill : configured; }
    }

    private final Colors palette;
    ChatBubbleTheme(int base, int ink, int accent) { palette = derive(base, ink, accent); }
    public Colors colors() { return palette; }

    /** The canvas owns neutral surfaces. Accent belongs to selection, focus and primary actions. */
    public static Colors derive(int base, int ink, int accent) {
        base |= 0xff000000;
        boolean light = luminance(base) > .5;
        int primary = readable(ink, base);
        int shell = UiFeedback.tint(base, 0xff000000, light ? .085f : .31f);
        int rail = UiFeedback.tint(shell, 0xff000000, light ? .065f : .34f);
        int railEdge = UiFeedback.tint(UiFeedback.tint(rail, shell, .5f), primary, light ? .18f : .14f);
        int overlay = UiFeedback.tint(base, light ? 0xffffffff : primary, light ? .80f : .095f);
        int field = light ? 0xffffffff : UiFeedback.tint(base, primary, .12f);
        int button = UiFeedback.tint(base, primary, light ? .085f : .14f);
        int hover = UiFeedback.tint(base, primary, light ? .10f : .115f);
        int edge = UiFeedback.tint(base, primary, .19f);
        int selected = UiFeedback.tint(base, accent, light ? .32f : .36f);
        int selectedHot = UiFeedback.tint(selected, accent, .23f);
        // Neutral hover follows the foreground, not the accent (navy on blue can disappear).
        int fieldHot = UiFeedback.tint(field, primary, light ? .105f : .13f);
        int fieldDown = UiFeedback.highlight(fieldHot, light ? .48f : .06f);
        int selectedDown = UiFeedback.highlight(selectedHot, light ? .18f : .035f);
        var cards = new CardStates(field, fieldHot, fieldDown, selected, selectedHot, selectedDown);
        int active = UiFeedback.tint(overlay, accent, light ? .24f : .20f);
        int menuHover = UiFeedback.tint(overlay, primary, light ? .115f : .12f);
        int focus = legible(accent, primary, field, base);
        int secondary = legible(UiFeedback.tint(primary, base, .19f), primary, button, selected, selectedHot, selectedDown, fieldDown, shell);
        int muted = legible(UiFeedback.tint(primary, base, .36f), primary, button, selected, selectedHot, selectedDown, fieldDown, shell);
        int danger = light ? 0xffb52639 : 0xffff7886;
        int incoming = UiFeedback.tint(base, primary, light ? .31f : .125f);
        int quote = UiFeedback.tint(base, primary, light ? .135f : .085f);
        int track = UiFeedback.tint(field, primary, .28f);
        int off = UiFeedback.tint(base, primary, light ? .45f : .32f);
        int chrome = alphaBlend(shell, UiFeedback.SIDEBAR_ALPHA);
        return new Colors(base, chrome, base, chrome, hover, selected, railEdge,
            edge, field, primary, secondary, muted, focus, muted,
            overlay, menuHover, primary, overlay, menuHover, primary, UiFeedback.tint(button, primary, .065f),
            focus, selected, alphaBlend(overlay, 248), primary,
            alphaBlend(primary, 90), alphaBlend(primary, 150), shell, UiFeedback.tint(shell, danger, .28f), primary,
            muted, focus, focus, danger, danger, primary, focus, primary, overlay,
            alphaBlend(overlay, 248), primary, accent, onWhite(accent),
            rail, button, incoming, quote, focus, active, track, off, light ? 0x550b1420 : 0x8004070d, cards);
    }

    private static int legible(int preferred, int primary, int... surfaces) {
        for (int step = 0; step < 20; step++) {
            int candidate = UiFeedback.tint(preferred, primary, step / 20f);
            boolean valid = true;
            for (int surface : surfaces) if (contrast(candidate, surface) < 4.5) { valid = false; break; }
            if (valid) return candidate;
        }
        return primary;
    }

    // Keep the icon white and retain the hue even for a very pale custom accent.
    private static int onWhite(int accent) {
        for (int step = 0; step <= 100; step++) {
            int fill = UiFeedback.tint(accent, 0xff000000, step / 100f);
            // Reserve enough luminance for the brightest edge at peak pressure.
            int peak = UiFeedback.highlight(UiFeedback.highlight(fill, .055f * 1.5f), ControlPaint.sheen(1.5f));
            if (contrast(0xffffffff, peak) >= 4.5) return fill;
        }
        return 0xff000000;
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

    /** Fade the material without replacing its resting opacity. */
    public static int fade(int color, float opacity) {
        return alphaBlend(color, Math.round((color >>> 24) * Math.max(0f, Math.min(1f, opacity))));
    }

    public static int alphaBlend(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }
}
