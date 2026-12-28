package com.niuqu.e33chat.render;

final class AnimationCurves {
    private AnimationCurves() {}

    public static float easeOutCubic(float t) {
        return 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
    }

    public static float easeOutQuad(float t) {
        return 1.0f - (1.0f - t) * (1.0f - t);
    }

    /**
     * Overshooting ease-out (goes past 1 then settles back), used by the banner
     * slide-in and the ZOOM scale.
     */
    public static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1.0f;
        return 1.0f + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    /**
     * Entrance curve for an animation style: maps raw progress t in [0,1] to an
     * eased progress in [0,1]. NONE always returns 1 (no animation). Callers
     * that need the ZOOM overshoot use {@link #easeOutBack(float)} directly.
     */
    public static float styleCurve(AnimationStyle style, float t) {
        t = Math.max(0f, Math.min(1f, t));
        if (style == null || style == AnimationStyle.NONE) return 1f;
        if (style == AnimationStyle.FADE) return easeOutQuad(t);
        return easeOutCubic(t); // SLIDE / ZOOM
    }
}
