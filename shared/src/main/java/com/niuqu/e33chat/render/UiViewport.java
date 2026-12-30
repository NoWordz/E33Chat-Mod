package com.niuqu.e33chat.render;

/** Immutable conversion at the Minecraft/EC boundary. One design unit is two pixels at 100%. */
public record UiViewport(int width, int height, double pixels, float poseScale) {
    public static final int DEFAULT_PERCENT = 200;
    private static final int MIN_PERCENT = 75, MAX_PERCENT = 250;
    private static final ThreadLocal<UiViewport> CURRENT = new ThreadLocal<>();
    // Keep on-disk percentages compatible. The editor displays framebuffer pixels per unit.
    public static String multiplier(int percent) {
        return java.math.BigDecimal.valueOf(percent * 2L, 2).stripTrailingZeros().toPlainString() + "x";
    }
    public static int percent(String value) {
        String number = value.endsWith("x") ? value.substring(0, value.length()-1) : value;
        double scale = Double.parseDouble(number);
        return scale >= MIN_PERCENT / 50.0 && scale <= MAX_PERCENT / 50.0 ? (int)Math.round(scale * 50) : -1;
    }
    public static UiViewport fit(int w, int h, double gameScale, int percent) {
        // Only EC preferences set density. Window dimensions affect visible space only.
        double pixels = Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, percent)) / 50.0;
        return new UiViewport((int)Math.ceil(w / pixels), (int)Math.ceil(h / pixels), pixels, (float)(pixels / gameScale));
    }
    public double logical(double coordinate) { return coordinate / poseScale; }
    public int pointer(int coordinate) { return (int)Math.floor(logical(coordinate)); }
    public UiViewport enter() {
        UiViewport previous = CURRENT.get();
        CURRENT.set(this);
        return previous;
    }
    public static void restore(UiViewport previous) {
        if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
    }
    public static double pixels(double fallback) {
        var v = CURRENT.get();
        return v == null ? fallback : v.pixels;
    }
    public static int width(int fallback) {
        var v = CURRENT.get();
        return v == null ? fallback : v.width;
    }
    // GuiGraphics 1.20.1 scissor coordinates are absolute, independent of the pose stack.
    public static int clip(int coordinate) {
        var v = CURRENT.get();
        return v == null ? coordinate : Math.round(coordinate * v.poseScale);
    }
}
