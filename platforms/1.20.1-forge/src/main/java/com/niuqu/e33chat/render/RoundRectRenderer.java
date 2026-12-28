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

    public static void registerShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation(ChatBubbleMod.MODID, "rendertype_round_rect"),
                DefaultVertexFormat.POSITION_COLOR), s -> shader = s);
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
        draw(g, x, top, x + side, top + side, -1024, color, false);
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

    public static void floatingPanel(GuiGraphics g, int x, int y, int w, int h, int color, float alpha) {
        floatingPanel(g, x, y, w, h, color, alpha, UiFeedback.Family.SURFACE.radius);
    }

    public static void floatingPanel(GuiGraphics g, int x, int y, int w, int h, int color, float alpha, int radius) {
        surface(g, x, y, x+w, y+h, radius, ChatBubbleTheme.fade(color, alpha * GlassMode.current().popup), alpha);
    }

    private static void surface(GuiGraphics g, int x, int y, int right, int bottom, float radius, int face, float alpha) {
        int lift = UiTokens.SHADOW_OFFSET_PANEL;
        int shadow = (int)(UiTokens.SHADOW_ALPHA_PANEL * alpha) << 24;
        fill(g, x, y + lift, right, bottom + lift, radius, shadow);
        draw(g, x, y, right, bottom, radius, face, true);
    }

    public static void currentRow(GuiGraphics g, int x, int y, int height, int color) {
        int cy = y + height / 2;
        fill(g, x+2, cy-5, x+4, cy+5, 1, color);
    }

    /** Chat cards have their own opacity, independent of the shell and action controls. */
    public static void card(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        float opacity = com.niuqu.e33chat.config.ChatBubbleConfig.CARD_OPACITY.get() / 100f;
        int face = ChatBubbleTheme.fade(argb, opacity);
        surface(g, x1, y1, x2, y2, radius, face, (face >>> 24) / 255f);
    }

    public static void control(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, ChatBubbleTheme.fade(argb, GlassMode.current().control), true);
    }

    /** Inset items share the edge lighting but do not cast a second shadow. */
    public static void inset(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int color) {
        draw(g, x1, y1, x2, y2, radius, color, true);
    }

    public static void circular(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, argb, false, true);
    }

    private static void draw(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge) {
        draw(g, x1, y1, x2, y2, radius, argb, edge, false);
    }

    private static void draw(GuiGraphics g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge, boolean circular) {
        ShaderInstance sh = shader;
        if (x2 <= x1 || y2 <= y1 || (argb >>> 24) == 0) return;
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
        sh.safeGetUniform("u_Rect").set(center.x(), center.y(),
            (x2 - x1) / 2f * poseScale, (y2 - y1) / 2f * poseScale);
        sh.safeGetUniform("u_Radius").set(radius < 0 ? radius : radius * poseScale);

        sh.safeGetUniform("u_Circular").set(circular ? 1f : 0f);
        sh.safeGetUniform("u_Edge").set(edge ? 1f : 0f);
        float a = (argb >>> 24) / 255f;
        float r = (argb >> 16 & 0xFF) / 255f;
        float gr = (argb >> 8 & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;

        // Save/restore the caller's blend state (GL hygiene, same as
        // ColoredTextureRenderer): an unconditional disableBlend at the end
        // would corrupt a caller that renders inside blend-off.
        boolean blendWasEnabled = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> sh);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.vertex(pose, x1, y1, 0).color(r, gr, b, a).endVertex();
        bb.vertex(pose, x1, y2, 0).color(r, gr, b, a).endVertex();
        bb.vertex(pose, x2, y2, 0).color(r, gr, b, a).endVertex();
        bb.vertex(pose, x2, y1, 0).color(r, gr, b, a).endVertex();
        BufferUploader.drawWithShader(bb.end());
        if (!blendWasEnabled) RenderSystem.disableBlend();
    }

}
