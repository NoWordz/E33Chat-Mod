package com.niuqu.e33chat.render;

import com.niuqu.e33chat.render.ComposerLayout.Box;

/** Shared geometry and materials. Platforms supply the rounded fill primitive. */
public final class ControlPaint {
    private ControlPaint() {}
    public static final int EMBEDDED = 16, TOOL = 18, STANDARD = 20, FIELD = 22;
    public static final int INSET = (FIELD - EMBEDDED) / 2;
    public static final int TEXT_PAD = UiTokens.MD;

    @FunctionalInterface
    public interface Canvas<G> {
        void fill(G graphics, int left, int top, int right, int bottom, float radius, int color);
    }

    public static float radius(float nominal, int preference, int width, int height) {
        // Small controls have a fixed text inset. Keep their corners out of that inset.
        float scaled = nominal * Math.min(preference, 10) / 10f;
        if (preference > 10) scaled += Math.min(nominal / 2, UiTokens.SM) * (preference - 10) / 20f;
        return Math.max(0, Math.min(scaled, Math.min(width, height) / 2f));
    }

    @FunctionalInterface
    public interface Face<G> {
        void paint(G graphics, Box box, float radius, int color, float sheen);
    }

    public static <G> void button(Canvas<G> canvas, Face<G> paint, G g, Box box, float radius, int color, float opacity, float level) {
        int face = ChatBubbleTheme.fade(color, opacity);
        shadow(canvas, g, box, radius, face);
        paint.paint(g, box, radius, face, sheen(level));
    }

    public static <G> void button(Canvas<G> canvas, G g, Box box, float radius, int color, float opacity) {
        int face = ChatBubbleTheme.fade(color, opacity);
        shadow(canvas, g, box, radius, face);
        canvas.fill(g, box.x(), box.y(), box.x()+box.w(), box.y()+box.h(), radius, face);
    }

    private static <G> void shadow(Canvas<G> canvas, G g, Box box, float radius, int face) {
        int shadow = Math.round(UiTokens.SHADOW_ALPHA_PANEL * (face >>> 24) / 255f) << 24;
        int lift = UiTokens.SHADOW_OFFSET_PANEL;
        canvas.fill(g, box.x(), box.y()+lift, box.x()+box.w(), box.y()+box.h()+lift, radius, shadow);
    }

    /** The GPU interpolates the two edge colors inside the same rounded face. */
    public static float sheen(float level) {
        return .105f * UiFeedback.pressHighlight(level);
    }

    public static <G> void field(Canvas<G> canvas, G g, Box outer, Box editor, ChatBubbleTheme.Colors colors,
                                 float focus, float alpha, float opacity, int preference) {
        float radius = radius(UiTokens.SURFACE_RADIUS, preference, outer.w(), outer.h());
        button(canvas, g, outer, radius, ChatBubbleTheme.fade(colors.inputBg(), alpha), opacity);
        canvas.fill(g, editor.x(), editor.y(), editor.x()+editor.w(), editor.y()+editor.h(),
                Math.max(0, radius - INSET), ChatBubbleTheme.alphaBlend(colors.editor(focus), Math.round(235 * alpha * opacity)));
    }
}
