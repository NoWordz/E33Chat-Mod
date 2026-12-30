package com.niuqu.e33chat.render;
import com.niuqu.e33chat.ChatBubbleMod;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

@OnlyIn(Dist.CLIENT)
public class RoundRectRenderer {
    private static ShaderInstance shader;
    private static com.mojang.blaze3d.shaders.AbstractUniform uRect, uRadius, arc, uEdge, backing;

    private static void bindUniforms(ShaderInstance program) {
        uRect = program.safeGetUniform("u_Rect");
        uRadius = program.safeGetUniform("u_Radius");
        arc = program.safeGetUniform("u_Circular");
        uEdge = program.safeGetUniform("u_Edge");
        backing = program.safeGetUniform("u_Shell");
    }

    public static void registerShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation(ChatBubbleMod.MODID, "rendertype_round_rect"),
                DefaultVertexFormat.POSITION_COLOR), s -> {
                    shader = s;
                    bindUniforms(s);
                });
        } catch (Exception e) {
            LogUtils.getLogger().error("[e33chat] round rect shader failed to load, falling back to square corners", e);
        }
    }

    public static void rect(GuiGraphics g, int x, int y, int right, int bottom, int color) {
        fill(g, x, y, right, bottom, 0, color);
    }

    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        rect(g, x, y, x+w, y+1, color);
        rect(g, x, y+h-1, x+w, y+h, color);
        rect(g, x, y+1, x+1, y+h-1, color);
        rect(g, x+w-1, y+1, x+w, y+h-1, color);
    }

    public static boolean available() { return shader != null; }

    public static void reply(GuiGraphics g, int x, int center, int slot, int color) {
        int side = Math.max(1, slot - UiTokens.XS);
        int top = center - side / 2;
        draw(g, x, top, x + side, top + side, -SvgIcons.id("quote"), color, false);
    }

    // Current pose includes both EC zoom and the panel transition.
    public static void clip(GuiGraphics g, int left, int top, int right, int bottom) {
        var m = g.pose().last().pose();
        g.enableScissor(Math.round(left*m.m00()+m.m30()), Math.round(top*m.m11()+m.m31()),
                Math.round(right*m.m00()+m.m30()), Math.round(bottom*m.m11()+m.m31()));
    }

    public static void fill(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, argb, false);
    }

    public static void popupThumb(GuiGraphics g, int x, int top, int height, int offset, int max, int color) {
        if (max <= 0 || height <= 0) return;
        int thumb = ChatScrollbar.thumbHeight(height, height + max);
        int y = ChatScrollbar.thumbY(top, height, thumb, offset, max);
        fill(g, x, y, x + UiTokens.XS, y + thumb, UiTokens.HAIRLINE, color);
    }

    public static void floatingPanel(GuiGraphics g, int x, int y, int w, int h, int color, float alpha) {
        floatingPanel(g, x, y, w, h, color, alpha, UiFeedback.Family.SURFACE.radius);
    }

    public static void floatingPanel(GuiGraphics g, int x, int y, int w, int h, int color, float alpha, int radius) {
        surface(g, x, y, x+w, y+h, radius, color, alpha * GlassMode.current().popup());
    }

    public static void configPanel(GuiGraphics g, int x, int y, int w, int h, int color, int radius) {
        surface(g, x, y, x+w, y+h, radius, color, GlassMode.current().chrome());
    }

    public static void surface(GuiGraphics g, int x, int y, int right, int bottom, float radius, int color, float alpha) {
        int face = ChatBubbleTheme.fade(color, alpha);
        int lift = UiTokens.SHADOW_OFFSET_PANEL;
        int shadow = (int)(UiTokens.SHADOW_ALPHA_PANEL * alpha) << 24;
        float corner = ControlPaint.radius(radius, cornerPreference(), right-x, bottom-y);
        fill(g, x, y + lift, right, bottom + lift, corner, shadow);
        fill(g, x, y, right, bottom, corner, face);
    }

    public static void currentRow(GuiGraphics g, int x, int y, int height, int color) {
        int cy = y + height / 2;
        inset(g, x+2, cy-5, x+4, cy+5, 1, color);
    }

    /** Cards and controls share the same material. */
    public static void flatCard(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        float opacity = GlassMode.current().control();
        inset(g, x1, y1, x2, y2, radius, ChatBubbleTheme.fade(argb, opacity));
    }

    private static int cornerPreference() {
        return com.niuqu.e33chat.config.ChatBubbleConfig.UI_RADIUS.get();
    }


    public static void field(GuiGraphics g, int x, int y, int w, int h, ChatBubbleTheme.Colors colors, float focus, float alpha) {
        var outer = new ComposerLayout.Box(x, y, w, h);
        field(g, outer, outer.inset(ControlPaint.INSET), colors, focus, alpha);
    }

    public static void field(GuiGraphics g, ComposerLayout.Box outer, ComposerLayout.Box editor,
                             ChatBubbleTheme.Colors colors, float focus, float alpha) {
        ControlPaint.field(RoundRectRenderer::fill, g, outer, editor, colors, focus, alpha, GlassMode.current().control(), cornerPreference());
    }

    public static void card(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        var box = new ComposerLayout.Box(x1, y1, x2-x1, y2-y1);
        float corner = ControlPaint.radius(radius, cornerPreference(), box.w(), box.h());
        ControlPaint.button(RoundRectRenderer::fill, g, box, corner, argb, GlassMode.current().control());
    }

    public static void control(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        control(g, x1, y1, x2, y2, radius, argb, 0);
    }
    public static void control(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb, float level) {
        var box = new ComposerLayout.Box(x1, y1, x2-x1, y2-y1);
        float corner = ControlPaint.radius(radius, cornerPreference(), box.w(), box.h());
        ControlPaint.button(RoundRectRenderer::fill, (ctx, bounds, curve, face, sheen) ->
                draw(ctx, bounds.x(), bounds.y(), bounds.x()+bounds.w(), bounds.y()+bounds.h(), curve, face,
                        false, 0, 0, sheen), g, box, corner, argb, GlassMode.current().control(), level);
    }

    /** Inset items share the parent shadow. */
    public static void inset(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int color) {
        float corner = radius < 0 ? radius : ControlPaint.radius(radius, cornerPreference(), x2-x1, y2-y1);
        fill(g, x1, y1, x2, y2, corner, color);
    }

    public static void bubble(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb, float mode) {
        draw(g, x1, y1, x2, y2, radius, argb, false, mode, 0, 0);
    }

    public static void circular(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, argb, false, true);
    }

    private static void draw(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge) {
        draw(g, x1, y1, x2, y2, radius, argb, edge, false);
    }

    public static void conversation(GuiGraphics g, ComposerLayout.Box body, int color, int shell) {
        float radius = ComposerLayout.CONVERSATION_RADIUS;
        draw(g, body.x(), body.y(), body.x()+body.w(), body.y()+body.h(), radius, color, false, 0, shell, 0);
    }

    private static void draw(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge, boolean circular) {
        draw(g, x1, y1, x2, y2, radius, argb, edge, circular ? 1f : 0f, 0, 0);
    }

    private static void draw(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge, float mode, int shell, float sheen) {
        ShaderInstance sh = shader;
        if (x2 <= x1 || y2 <= y1 || ((argb | shell) >>> 24) == 0) return;
        radius = Math.min(radius, Math.min(x2 - x1, y2 - y1) / 2f);
        if (sh == null) {
            if (radius < 0) return;
            g.fill(x1, y1, x2, y2, argb);
            return;
        }
        g.flush();

        Matrix4f pose = g.pose().last().pose();
        // u_Rect must be in the same space as the baked vertex positions. Vertices are
        // pre-multiplied by the pose (addVertex below), so the SDF rect must follow the
        // pose's uniform scale too — translation-only was the old assumption, but message
        // ZOOM animation and future callers may scale. GUI poses never rotate, m00 is the scale.
        float poseScale = Math.abs(pose.m00());
        Vector4f center = pose.transform(new Vector4f((x1 + x2) / 2f, (y1 + y2) / 2f, 0f, 1f));
        uRect.set(center.x(), center.y(),
            (x2 - x1) / 2f * poseScale, (y2 - y1) / 2f * poseScale);
        uRadius.set(radius < 0 ? radius : radius * poseScale);

        arc.set(mode);
        uEdge.set(edge ? 1f : 0f);
        backing.set((shell >> 16 & 255) / 255f, (shell >> 8 & 255) / 255f,
                (shell & 255) / 255f, (shell >>> 24) / 255f);
        float a = (argb >>> 24) / 255f * UiFeedback.opacity();
        float r = (argb >> 16 & 0xFF) / 255f;
        float gr = (argb >> 8 & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        float topR = r + (1 - r) * sheen;
        float topG = gr + (1 - gr) * sheen;
        float topB = b + (1 - b) * sheen;

        // Save/restore the caller's blend state (GL hygiene, same as
        // ColoredTextureRenderer): an unconditional disableBlend at the end
        // would corrupt a caller that renders inside blend-off.
        boolean blendWasEnabled = com.niuqu.e33chat.texture.ColoredTextureRenderer.blendEnabled();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> sh);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.vertex(pose, x1, y1, 0).color(topR, topG, topB, a).endVertex();
        bb.vertex(pose, x1, y2, 0).color(r, gr, b, a).endVertex();
        bb.vertex(pose, x2, y2, 0).color(r, gr, b, a).endVertex();
        bb.vertex(pose, x2, y1, 0).color(topR, topG, topB, a).endVertex();
        BufferUploader.drawWithShader(bb.end());
        if (!blendWasEnabled) RenderSystem.disableBlend();
    }

}
