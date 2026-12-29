package com.niuqu.e33chat.config;

import java.awt.Color;
import java.util.Locale;
import java.util.function.Consumer;

/** Local draft. Only accept() writes to the settings screen's pending edits. */
final class ColorPicker {
    enum Result { OPEN, ACCEPT, CANCEL }
    private enum Drag { NONE, FIELD, HUE }
    private Drag drag = Drag.NONE;
    private final Consumer<String> commit;
    final int original;
    final String title;
    private float hue, saturation, brightness;
    static final int[] PRESETS = {0xffffffff, 0xff000000, 0xffff5555, 0xffffaa00,
            0xff55ff55, 0xff5555ff, 0xffff55ff, 0xff1e90ff};

    ColorPicker(String title, int initial, Consumer<String> commit) {
        this.title = title;
        original = initial;
        this.commit = commit;
        select(initial);
    }

    private void select(int rgb) {
        float[] hsv = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        if (hsv[1] > 0) hue = hsv[0];
        saturation = hsv[1];
        brightness = hsv[2];
    }

    int rgb() { return Color.HSBtoRGB(hue, saturation, brightness); }
    int hueColor() { return Color.HSBtoRGB(hue, 1, 1); }
    String hex() { return String.format(Locale.ROOT, "#%06X", rgb() & 0xffffff); }
    void accept() { if (rgb() != original) commit.accept(hex()); }
    void paste(String value) {
        if (value != null && value.matches("#?[0-9a-fA-F]{6}"))
            select(0xff000000 | Integer.parseInt(value.substring(value.length()-6), 16));
    }

    record Bounds(int x, int y, int w, int h) {
        int left() { return x + 8; }
        int right() { return x + w - 8; }
        int top() { return y + 21; }
        int bottom() { return y + h - 50; }
        int fieldEnd() { return right() - 20; }
        int chipY() { return bottom() + 5; }
        int buttonY() { return y + h - 27; }
        int split() { return x + w / 2; }
        int chipX(int i) { return left() + (right()-left()+2) * i / PRESETS.length; }
        boolean inside(double mx, double my) { return mx >= x && mx < x+w && my >= y && my < y+h; }
    }
    static Bounds bounds(int width, int height) {
        int w = Math.min(width - 8, 184), h = Math.min(height - 8, 144);
        return new Bounds((width-w)/2, (height-h)/2, w, h);
    }
    int markerX(Bounds b) { return b.left()+Math.round(saturation*(b.fieldEnd()-b.left()-1)); }
    int markerY(Bounds b) { return b.top()+Math.round((1-brightness)*(b.bottom()-b.top()-1)); }
    int hueY(Bounds b) { return b.top()+Math.round(hue*(b.bottom()-b.top()-1)); }
    static String controlAt(Bounds b, double x, double y) {
        if (x < b.left() || x >= b.right()) return null;
        if (y >= b.buttonY() && y < b.buttonY()+19) {
            if (x < b.split()-2) return "picker.action.0";
            if (x >= b.split()+2) return "picker.action.1";
        }
        if (y >= b.chipY() && y < b.chipY()+14) {
            for (int i=0; i<PRESETS.length; i++)
                if (x >= b.chipX(i) && x < b.chipX(i+1)-2) return "picker.chip." + i;
        }
        return null;
    }

    Result click(Bounds b, double x, double y) {
        release();
        if (!b.inside(x,y)) return Result.CANCEL;
        if (x < b.left() || x >= b.right()) return Result.OPEN;
        if (y >= b.buttonY() && y < b.buttonY()+19) {
            if (x < b.split()-2) return Result.CANCEL;
            if (x >= b.split()+2) return Result.ACCEPT;
        }
        if (y >= b.chipY() && y < b.chipY()+14) {
            for (int i=0; i<PRESETS.length; i++) {
                if (x >= b.chipX(i) && x < b.chipX(i+1)-2) select(PRESETS[i]);
            }
        }
        if (y >= b.top() && y < b.bottom()) {
            if (x < b.fieldEnd()) drag = Drag.FIELD;
            else if (x >= b.right()-13) drag = Drag.HUE;
            drag(b,x,y);
        }
        return Result.OPEN;
    }
    void release() { drag = Drag.NONE; }
    void drag(Bounds b, double x, double y) {
        float vertical = fraction(y, b.top(), b.bottom());
        if (drag == Drag.HUE) hue = vertical;
        if (drag == Drag.FIELD) {
            saturation = fraction(x, b.left(), b.fieldEnd());
            brightness = 1 - vertical;
        }
    }
    private static float fraction(double at, int start, int end) {
        return (float)Math.max(0, Math.min(1, (at-start)/Math.max(1,end-start-1)));
    }
}
