package com.niuqu.e33chat.render;

/** The 2.4.17 banner curves, sampled in real time between client ticks. */
public final class BannerMotion {
    private BannerMotion() {}
    public static final int EXIT_MS = 150;
    private static final int ENTER_MS = 250, PUSH_MS = 200;

    public record Frame(float y, float scale, float alpha) {}

    public static Frame enter(AnimationStyle style, long elapsed, float y, int height) {
        if (elapsed >= ENTER_MS || style == AnimationStyle.NONE) return new Frame(y, 1, 1);
        float t = Math.max(0, elapsed) / (float) ENTER_MS;
        if (style == AnimationStyle.SLIDE) {
            float c = 1.70158f;
            float slide = 1f + c * (float) Math.pow(t - 1, 3) + c * (float) Math.pow(t - 1, 2);
            return new Frame(y - height + slide * height, 1, Math.min(1, t / .6f));
        }
        float scale = style == AnimationStyle.ZOOM ? .8f + .2f * AnimationCurves.easeOutBack(t) : 1;
        return new Frame(y, scale, AnimationCurves.easeOutQuad(t));
    }

    public static Frame push(long elapsed, float fromY, float fromScale, float y, float scale) {
        float t = AnimationCurves.easeOutCubic(Math.min(1f, elapsed / (float) PUSH_MS));
        return new Frame(fromY + (y - fromY) * t, fromScale + (scale - fromScale) * t, 1);
    }

    public static Frame exit(AnimationStyle style, long elapsed, float y, float scale, int height) {
        float t = Math.min(1f, elapsed / (float) EXIT_MS);
        if (style == AnimationStyle.SLIDE) y -= height * scale * (t * t);
        if (style == AnimationStyle.ZOOM) scale *= 1f - .5f * t;
        return new Frame(y, scale, style == AnimationStyle.NONE ? 0 : AnimationCurves.easeOutQuad(1 - t));
    }
}
