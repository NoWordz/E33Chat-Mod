package com.niuqu.e33chat.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Identifier;

public class RoundRectRenderer {
    private static final Identifier SHADER = Identifier.ofVanilla("core/rendertype_round_rect");
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of("e33chat", "pipeline/round_rect"))
            .withVertexShader(SHADER).withFragmentShader(SHADER)
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false)
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build();

    public static void rect(DrawContext g, int x, int y, int right, int bottom, int color) {
        fill(g, x, y, right, bottom, 0, color);
    }

    public static void outline(DrawContext g, int x, int y, int w, int h, int color) {
        rect(g, x, y, x+w, y+1, color);
        rect(g, x, y+h-1, x+w, y+h, color);
        rect(g, x, y+1, x+1, y+h-1, color);
        rect(g, x+w-1, y+1, x+w, y+h-1, color);
    }

    public static boolean available() { return true; }

    public static void reply(DrawContext g, int x, int center, int slot, int color) {
        int side = Math.max(1, slot - UiTokens.XS);
        int top = center - side / 2;
        draw(g, x, top, x + side, top + side, -SvgIcons.id("quote"), color, false);
    }

    // Current pose includes both EC zoom and the panel transition.
    public static void clip(DrawContext g, int left, int top, int right, int bottom) {
        g.enableScissor(left, top, right, bottom);
    }

    public static void fill(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, argb, false);
    }

    public static void popupThumb(DrawContext g, int x, int top, int height, int offset, int max, int color) {
        if (max <= 0 || height <= 0) return;
        int thumb = ChatScrollbar.thumbHeight(height, height + max);
        int y = ChatScrollbar.thumbY(top, height, thumb, offset, max);
        fill(g, x, y, x + UiTokens.XS, y + thumb, UiTokens.HAIRLINE, color);
    }

    public static void floatingPanel(DrawContext g, int x, int y, int w, int h, int color, float alpha) {
        floatingPanel(g, x, y, w, h, color, alpha, UiFeedback.Family.SURFACE.radius);
    }

    public static void floatingPanel(DrawContext g, int x, int y, int w, int h, int color, float alpha, int radius) {
        surface(g, x, y, x+w, y+h, radius, color, alpha * GlassMode.current().popup());
    }

    public static void configPanel(DrawContext g, int x, int y, int w, int h, int color, int radius) {
        surface(g, x, y, x+w, y+h, radius, color, GlassMode.current().chrome());
    }

    public static void surface(DrawContext g, int x, int y, int right, int bottom, float radius, int color, float alpha) {
        int face = ChatBubbleTheme.fade(color, alpha);
        int lift = UiTokens.SHADOW_OFFSET_PANEL;
        int shadow = (int)(UiTokens.SHADOW_ALPHA_PANEL * alpha) << 24;
        float corner = ControlPaint.radius(radius, cornerPreference(), right-x, bottom-y);
        fill(g, x, y + lift, right, bottom + lift, corner, shadow);
        fill(g, x, y, right, bottom, corner, face);
    }

    public static void currentRow(DrawContext g, int x, int y, int height, int color) {
        int cy = y + height / 2;
        inset(g, x+2, cy-5, x+4, cy+5, 1, color);
    }

    /** Cards and controls share the same material. */
    public static void flatCard(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        float opacity = GlassMode.current().control();
        inset(g, x1, y1, x2, y2, radius, ChatBubbleTheme.fade(argb, opacity));
    }

    private static Integer previewRadius;

    public static void previewRadius(Integer radius) { previewRadius = radius; }

    private static int cornerPreference() {
        if (previewRadius != null) return previewRadius;
        return com.niuqu.e33chat.ChatBubbleClientSetup.config().uiRadius();
    }


    public static void field(DrawContext g, int x, int y, int w, int h, ChatBubbleTheme.Colors colors, float focus, float alpha) {
        var outer = new ComposerLayout.Box(x, y, w, h);
        field(g, outer, outer.inset(ControlPaint.INSET), colors, focus, alpha);
    }

    public static void field(DrawContext g, ComposerLayout.Box outer, ComposerLayout.Box editor,
                             ChatBubbleTheme.Colors colors, float focus, float alpha) {
        ControlPaint.field(RoundRectRenderer::fill, g, outer, editor, colors, focus, alpha, GlassMode.current().control(), cornerPreference());
    }

    public static void card(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        var box = new ComposerLayout.Box(x1, y1, x2-x1, y2-y1);
        float corner = ControlPaint.radius(radius, cornerPreference(), box.w(), box.h());
        ControlPaint.button(RoundRectRenderer::fill, g, box, corner, argb, GlassMode.current().control());
    }

    public static void control(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        control(g, x1, y1, x2, y2, radius, argb, 0);
    }
    public static void control(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb, float level) {
        var box = new ComposerLayout.Box(x1, y1, x2-x1, y2-y1);
        float corner = ControlPaint.radius(radius, cornerPreference(), box.w(), box.h());
        ControlPaint.button(RoundRectRenderer::fill, (ctx, bounds, curve, face, sheen) ->
                draw(ctx, bounds.x(), bounds.y(), bounds.x()+bounds.w(), bounds.y()+bounds.h(), curve, face,
                        false, 0, 0, sheen), g, box, corner, argb, GlassMode.current().control(), level);
    }

    /** Inset items share the parent shadow. */
    public static void inset(DrawContext g, int x1, int y1, int x2, int y2, float radius, int color) {
        float corner = radius < 0 ? radius : ControlPaint.radius(radius, cornerPreference(), x2-x1, y2-y1);
        fill(g, x1, y1, x2, y2, corner, color);
    }

    public static void bubble(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb, float mode) {
        draw(g, x1, y1, x2, y2, radius, argb, false, mode, 0, 0);
    }

    public static void circular(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, argb, false, true);
    }

    private static void draw(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge) {
        draw(g, x1, y1, x2, y2, radius, argb, edge, false);
    }

    public static void conversation(DrawContext g, ComposerLayout.Box body, int color, int shell) {
        float radius = ComposerLayout.CONVERSATION_RADIUS;
        draw(g, body.x(), body.y(), body.x()+body.w(), body.y()+body.h(), radius, color, false, 0, shell, 0);
    }

    private static void draw(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge, boolean circular) {
        draw(g, x1, y1, x2, y2, radius, argb, edge, circular ? 1f : 0f, 0, 0);
    }

    private static void draw(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge, float mode, int shell, float sheen) {
        if (x2 <= x1 || y2 <= y1 || ((argb | shell) >>> 24) == 0) return;
        int width = x2 - x1, height = y2 - y1;
        float scale = Math.abs(g.getMatrices().m00());
        float corner = Math.min(radius, Math.min(width, height) / 2f);
        // Negative radii select icons. Store the signed radius as 1/16 px and keep icon IDs unscaled.
        int encodedRadius = Math.round((corner < 0 ? corner : corner * scale) * 16);
        int flags = Math.round(mode * 16) * 2 + (edge ? 1 : 0);
        int scaledWidth = Math.round(width * scale * 16), scaledHeight = Math.round(height * scale * 16);
        float a = (argb >>> 24) / 255f * UiFeedback.opacity();
        float r = (argb >> 16 & 0xFF) / 255f;
        float gr = (argb >> 8 & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        float topR = r + (1 - r) * sheen;
        float topG = gr + (1 - gr) * sheen;
        float topB = b + (1 - b) * sheen;

        GuiBatch.submit(g, PIPELINE, TextureSetup.empty(), new ScreenRect(x1, y1, width, height), (vertices, pose) -> {
            for (int i = 0; i < 4; i++) {
                boolean left = i < 2, top = i == 0 || i == 3;
                vertices.vertex(pose, left ? x1 : x2, top ? y1 : y2)
                        .color(top ? topR : r, top ? topG : gr, top ? topB : b, a)
                        .texture(shell & 65535, shell >>> 16)
                        .overlay(scaledWidth, scaledHeight).light(encodedRadius, flags)
                        .normal(left ? -1 : 1, top ? -1 : 1, 0);
            }
        });
    }
}
