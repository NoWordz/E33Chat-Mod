package com.niuqu.e33chat.render;
import com.niuqu.e33chat.ChatBubbleMod;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.slf4j.LoggerFactory;

public class RoundRectRenderer {
    private static ShaderProgram shader;
    private static boolean loadAttempted;

    private static ShaderProgram getShader() {
        if (!loadAttempted) {
            loadAttempted = true;
            try {
                shader = new ShaderProgram(
                    MinecraftClient.getInstance().getResourceManager(),
                    "rendertype_round_rect",
                    VertexFormats.POSITION_COLOR);
            } catch (Exception e) {
                LoggerFactory.getLogger("e33chat")
                    .warn("[e33chat] round rect shader failed to load, falling back to square corners", e);
            }
        }
        return shader;
    }

    public static void resetShader() {
        loadAttempted = false;
        shader = null;
    }

    public static void rect(DrawContext g, int x, int y, int right, int bottom, int color) {
        fill(g, x, y, right, bottom, 0, color);
    }

    public static void outline(DrawContext g, int x, int y, int w, int h, int color) {
        rect(g, x, y, x+w, y+1, color);
        rect(g, x, y+h-1, x+w, y+h, color);
        rect(g, x, y+1, x+1, y+h-1, color);
        rect(g, x+w-1, y+1, x+w, y+h-1, color);
    }

    public static boolean available() { return getShader() != null; }

    public static void reply(DrawContext g, int x, int center, int slot, int color) {
        int side = Math.max(1, slot - UiTokens.XS);
        int top = center - side / 2;
        draw(g, x, top, x + side, top + side, -1024, color, false);
    }

    // Current pose includes both EC zoom and the panel transition.
    public static void clip(DrawContext g, int left, int top, int right, int bottom) {
        var m = g.getMatrices().peek().getPositionMatrix();
        g.enableScissor(Math.round(left*m.m00()+m.m30()), Math.round(top*m.m11()+m.m31()),
                Math.round(right*m.m00()+m.m30()), Math.round(bottom*m.m11()+m.m31()));
    }

    public static void fill(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, argb, false);
    }

    public static void floatingPanel(DrawContext g, int x, int y, int w, int h, int color, float alpha) {
        floatingPanel(g, x, y, w, h, color, alpha, UiFeedback.Family.SURFACE.radius);
    }

    public static void floatingPanel(DrawContext g, int x, int y, int w, int h, int color, float alpha, int radius) {
        surface(g, x, y, x+w, y+h, radius, ChatBubbleTheme.fade(color, alpha * GlassMode.current().popup), alpha);
    }

    private static void surface(DrawContext g, int x, int y, int right, int bottom, float radius, int face, float alpha) {
        int lift = UiTokens.SHADOW_OFFSET_PANEL;
        int shadow = (int)(UiTokens.SHADOW_ALPHA_PANEL * alpha) << 24;
        fill(g, x, y + lift, right, bottom + lift, radius, shadow);
        draw(g, x, y, right, bottom, radius, face, true);
    }

    public static void currentRow(DrawContext g, int x, int y, int height, int color) {
        int cy = y + height / 2;
        fill(g, x+2, cy-5, x+4, cy+5, 1, color);
    }

    /** Chat cards have their own opacity, independent of the shell and action controls. */
    public static void card(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        float opacity = com.niuqu.e33chat.ChatBubbleClientSetup.config().cardOpacity() / 100f;
        int face = ChatBubbleTheme.fade(argb, opacity);
        surface(g, x1, y1, x2, y2, radius, face, (face >>> 24) / 255f);
    }

    public static void control(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, ChatBubbleTheme.fade(argb, GlassMode.current().control), true);
    }

    /** Inset items share the edge lighting but do not cast a second shadow. */
    public static void inset(DrawContext g, int x1, int y1, int x2, int y2, float radius, int color) {
        draw(g, x1, y1, x2, y2, radius, color, true);
    }

    public static void circular(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb) {
        draw(g, x1, y1, x2, y2, radius, argb, false, true);
    }

    private static void draw(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge) {
        draw(g, x1, y1, x2, y2, radius, argb, edge, false);
    }

    private static void draw(DrawContext g, int x1, int y1, int x2, int y2, float radius, int argb, boolean edge, boolean circular) {
        ShaderProgram sh = getShader();
        if (x2 <= x1 || y2 <= y1 || (argb >>> 24) == 0) return;
        radius = Math.min(radius, Math.min(x2 - x1, y2 - y1) / 2f);
        if (sh == null) {
            if (radius < 0) return;
            g.fill(x1, y1, x2, y2, argb);
            return;
        }
        g.draw();

        Matrix4f pose = g.getMatrices().peek().getPositionMatrix();
        // Vertices are pre-multiplied by the pose (vertex() below), so the SDF rect must
        // follow the pose's uniform scale too — message ZOOM animation and bubble_size
        // callers may scale. GUI poses never rotate, m00 is the scale.
        float poseScale = Math.abs(pose.m00());
        Vector4f center = pose.transform(new Vector4f((x1 + x2) / 2f, (y1 + y2) / 2f, 0f, 1f));

        GlUniform uRect = sh.getUniform("u_Rect");
        GlUniform uRadius = sh.getUniform("u_Radius");
        if (uRect == null || uRadius == null) {
            if (radius < 0) return;
            g.fill(x1, y1, x2, y2, argb);
            return;
        }
        uRect.set(0, center.x);
        uRect.set(1, center.y);
        uRect.set(2, (x2 - x1) / 2f * poseScale);
        uRect.set(3, (y2 - y1) / 2f * poseScale);
        uRadius.set(0, radius < 0 ? radius : radius * poseScale);

        GlUniform arc = sh.getUniform("u_Circular");
        if (arc != null) arc.set(0, circular ? 1f : 0f);
        GlUniform uEdge = sh.getUniform("u_Edge");
        if (uEdge != null) uEdge.set(0, edge ? 1f : 0f);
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

        BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        bb.vertex(pose, x1, y1, 0).color(r, gr, b, a);
        bb.vertex(pose, x1, y2, 0).color(r, gr, b, a);
        bb.vertex(pose, x2, y2, 0).color(r, gr, b, a);
        bb.vertex(pose, x2, y1, 0).color(r, gr, b, a);
        BufferRenderer.drawWithGlobalProgram(bb.end());

        if (!blendWasEnabled) RenderSystem.disableBlend();
    }

}
