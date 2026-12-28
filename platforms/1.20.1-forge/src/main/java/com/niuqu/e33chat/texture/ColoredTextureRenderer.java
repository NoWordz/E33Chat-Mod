package com.niuqu.e33chat.texture;
import com.niuqu.e33chat.render.UiTokens;

import com.mojang.blaze3d.systems.RenderSystem;
import com.niuqu.e33chat.render.GlassMaterial;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * 带整体透明度的纹理渲染：纹理色 × 白 (1,1,1,alpha)。
 * 用于动态 alpha 的元素（面板开屏淡入、滚动条淡入淡出）——普通 blit 无法携带运行时透明度。
 */
public final class ColoredTextureRenderer {

    // A user pack above the bundled fallback takes precedence. Cache only UI ids.
    private static final java.util.Map<ResourceLocation, Boolean> OVERRIDES = new java.util.concurrent.ConcurrentHashMap<>();

    public static void resetOverrides() { OVERRIDES.clear(); }

    private static boolean overridden(ResourceLocation tex) {
        return OVERRIDES.computeIfAbsent(tex, id -> net.minecraft.client.Minecraft.getInstance()
            .getResourceManager().getResourceStack(id).size() > 1);
    }

    private static boolean glass(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, float alpha) {
        if (!tex.getNamespace().equals("e33chat")) return false;
        var m = GlassMaterial.resolve(tex.getPath(), UiTextureManager.currentTheme());
        if (m == null || overridden(tex)) return false;
        // Stock title is already part of the dock. Only resource packs add an overlay.
        if (tex.getPath().endsWith("/title_bar.png")) return true;
        int color = ChatBubbleTheme.alphaBlend(m.color(), Math.round((m.color() >>> 24) * alpha));
        if (!RoundRectRenderer.available()) return false;
        if (tex.getPath().endsWith("/input_bg.png"))
            RoundRectRenderer.control(g, x, y, x+w, y+h, m.radius(), color);
        else RoundRectRenderer.fill(g, x, y, x+w, y+h, m.radius(), color);
        return true;
    }

    private ColoredTextureRenderer() {}

    public static void drawWithAlpha(GuiGraphics g, ResourceLocation tex,
                                     int x, int y, int w, int h, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.003f) return;
        if (glass(g, tex, x, y, w, h, alpha)) return;
        g.flush();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        // 保存调用前 blend 状态，绘制后恢复——保持调用方 blend 状态不变（GL 状态卫生）
        boolean blendEnabled = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        bb.vertex(pose, x, y, 0).color(1f, 1f, 1f, alpha).uv(0f, 0f).endVertex();
        bb.vertex(pose, x, y + h, 0).color(1f, 1f, 1f, alpha).uv(0f, 1f).endVertex();
        bb.vertex(pose, x + w, y + h, 0).color(1f, 1f, 1f, alpha).uv(1f, 1f).endVertex();
        bb.vertex(pose, x + w, y, 0).color(1f, 1f, 1f, alpha).uv(1f, 0f).endVertex();
        BufferUploader.drawWithShader(bb.end());
        if (!blendEnabled) RenderSystem.disableBlend();
    }

    /** 带整体 tint 色的纹理渲染：纹理色 × tint(r,g,b,a)。用于白色默认纹理 × 主题色动态着色。 */
    public static void drawTinted(GuiGraphics g, ResourceLocation tex,
                                  int x, int y, int w, int h, int argb) {
        if (w <= 0 || h <= 0) return;
        if (tex.getNamespace().equals("e33chat") && GlassMaterial.resolve(tex.getPath(), UiTextureManager.currentTheme()) != null && !overridden(tex)) {
            RoundRectRenderer.fill(g, x, y, x+w, y+h, UiTokens.HAIRLINE_RADIUS, argb);
            return;
        }
        float a = (argb >>> 24) / 255f;
        float r = (argb >> 16 & 0xFF) / 255f;
        float gr = (argb >> 8 & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        g.flush();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        // 保存调用前 blend 状态，绘制后恢复——保持调用方 blend 状态不变（GL 状态卫生）
        boolean blendEnabled = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        bb.vertex(pose, x, y, 0).color(r, gr, b, a).uv(0f, 0f).endVertex();
        bb.vertex(pose, x, y + h, 0).color(r, gr, b, a).uv(0f, 1f).endVertex();
        bb.vertex(pose, x + w, y + h, 0).color(r, gr, b, a).uv(1f, 1f).endVertex();
        bb.vertex(pose, x + w, y, 0).color(r, gr, b, a).uv(1f, 0f).endVertex();
        BufferUploader.drawWithShader(bb.end());
        if (!blendEnabled) RenderSystem.disableBlend();
    }

    public static <T> void drawGlyphs(GuiGraphics g, java.util.List<com.niuqu.e33chat.render.GlyphAtlas.Quad<T>> quads,
                                      java.util.function.Function<T, ResourceLocation> id, int left, int top, int argb) {
        if (quads.isEmpty()) return;
        float a = (argb >>> 24) / 255f;
        float r = (argb >> 16 & 0xFF) / 255f;
        float gr = (argb >> 8 & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        // 保存调用前 blend 状态，绘制后恢复——保持调用方 blend 状态不变（GL 状态卫生）
        boolean blendEnabled = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f pose = g.pose().last().pose();
        try {
            for (int i = 0; i < quads.size();) {
                T texture = quads.get(i).texture();
                RenderSystem.setShaderTexture(0, id.apply(texture));
                BufferBuilder bb = Tesselator.getInstance().getBuilder();
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                do {
                    var q = quads.get(i++);
                    float x = left + q.x(), y = top + q.y();
                    bb.vertex(pose, x, y, 0).color(r, gr, b, a).uv(q.u0(), q.v0()).endVertex();
                    bb.vertex(pose, x, y + q.h(), 0).color(r, gr, b, a).uv(q.u0(), q.v1()).endVertex();
                    bb.vertex(pose, x + q.w(), y + q.h(), 0).color(r, gr, b, a).uv(q.u1(), q.v1()).endVertex();
                    bb.vertex(pose, x + q.w(), y, 0).color(r, gr, b, a).uv(q.u1(), q.v0()).endVertex();
                } while (i < quads.size() && quads.get(i).texture() == texture);
                BufferUploader.drawWithShader(bb.end());
            }
        } finally {
            if (!blendEnabled) RenderSystem.disableBlend();
        }
    }

    /**
     * 带整体透明度 + UV 采样的纹理渲染：等价 blit 的
     * (u,v,regionWidth,regionHeight,textureWidth,textureHeight) 语义，但带动态 alpha。
     * 图标/带采样区域的元素淡入用（blit 走 POSITION_TEX 不吃 setShaderColor）。
     */
    public static void drawWithAlpha(GuiGraphics g, ResourceLocation tex,
                                     int x, int y, int w, int h,
                                     float u, float v, int regionW, int regionH,
                                     int texW, int texH, float alpha) {
        drawRoundedRegion(g, tex, x, y, w, h, u, v, regionW, regionH, texW, texH, alpha, 0);
    }

    public static void drawRoundedRegion(GuiGraphics g, ResourceLocation tex,
                                     int x, int y, int w, int h,
                                     float u, float v, int regionW, int regionH,
                                     int texW, int texH, float alpha, int radius) {
        drawRegion(g, tex, x, y, w, h, u, v, regionW, regionH, texW, texH, alpha, radius, 1f);
    }

    public static void drawRegion(GuiGraphics g, ResourceLocation tex,
                                     int x, int y, int w, int h,
                                     float u, float v, int regionW, int regionH,
                                     int texW, int texH, float alpha, int radius, float gain) {
        if (w <= 0 || h <= 0 || alpha <= 0.003f) return;
        if (glass(g, tex, x, y, w, h, alpha)) return;
        g.flush();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        // 保存调用前 blend 状态，绘制后恢复——保持调用方 blend 状态不变（GL 状态卫生）
        boolean blendEnabled = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float u1 = u / texW, u2 = (u + regionW) / texW;
        float v1 = v / texH, v2 = (v + regionH) / texH;
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        // Trapezoids in a single batch; UVs follow the same arc as the silhouette.
        int r = Math.min(radius, Math.min(w, h) / 2);
        for (int i = 0; i <= 2 * r; i++) {
            int top = i <= r ? i : h - 2*r + i - 1;
            int bottom = i == r ? h - r : top + 1;
            if (bottom <= top) continue;
            float a = com.niuqu.e33chat.render.UiTokens.cornerInset(r, Math.min(top, h-top));
            float b = com.niuqu.e33chat.render.UiTokens.cornerInset(r, Math.min(bottom, h-bottom));
            float du = (u2-u1)/w, dv = (v2-v1)/h;
            bb.vertex(pose, x+a, y+top, 0).color(gain, gain, gain, alpha).uv(u1+a*du, v1+top*dv).endVertex();
            bb.vertex(pose, x+b, y+bottom, 0).color(gain, gain, gain, alpha).uv(u1+b*du, v1+bottom*dv).endVertex();
            bb.vertex(pose, x+w-b, y+bottom, 0).color(gain, gain, gain, alpha).uv(u2-b*du, v1+bottom*dv).endVertex();
            bb.vertex(pose, x+w-a, y+top, 0).color(gain, gain, gain, alpha).uv(u2-a*du, v1+top*dv).endVertex();
        }
        BufferUploader.drawWithShader(bb.end());
        if (!blendEnabled) RenderSystem.disableBlend();
    }
}
