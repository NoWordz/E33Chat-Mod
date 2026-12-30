package com.niuqu.e33chat.texture;
import com.niuqu.e33chat.render.UiTokens;

import com.mojang.blaze3d.systems.RenderSystem;
import com.niuqu.e33chat.render.GlassMaterial;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/**
 * 带整体透明度的纹理渲染：纹理色 × 白 (1,1,1,alpha)。
 * 用于动态 alpha 的元素（面板开屏淡入、滚动条淡入淡出）——普通 drawTexture 无法携带运行时透明度。
 */
public final class ColoredTextureRenderer {
    // Render thread only. Individual draws still enable blending after vanilla buffer flushes.
    private static int interfaceDepth;
    public static boolean blendEnabled() {
        return interfaceDepth > 0 || org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
    }
    public static boolean beginInterface() {
        boolean previous = blendEnabled();
        interfaceDepth++;
        return previous;
    }
    public static void endInterface(boolean previous) {
        interfaceDepth--;
        if (previous) RenderSystem.enableBlend();
        else RenderSystem.disableBlend();
    }


    // A user pack above the bundled fallback takes precedence. Cache only UI ids.
    private static final java.util.Map<Identifier, Boolean> OVERRIDES = new java.util.concurrent.ConcurrentHashMap<>();

    public static void resetOverrides() { OVERRIDES.clear(); }

    public static boolean overridden(Identifier tex) {
        return OVERRIDES.computeIfAbsent(tex, id -> net.minecraft.client.MinecraftClient.getInstance()
            .getResourceManager().getAllResources(id).size() > 1);
    }

    private static boolean glass(DrawContext g, Identifier tex, int x, int y, int w, int h, float alpha) {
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

    public static void drawWithAlpha(DrawContext g, Identifier tex,
                                     int x, int y, int w, int h, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.003f) return;
        if (glass(g, tex, x, y, w, h, alpha)) return;
        g.draw();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        boolean blendEnabled = blendEnabled();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f pose = g.getMatrices().peek().getPositionMatrix();
        BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        bb.vertex(pose, x, y, 0).texture(0f, 0f).color(1f, 1f, 1f, alpha);
        bb.vertex(pose, x, y + h, 0).texture(0f, 1f).color(1f, 1f, 1f, alpha);
        bb.vertex(pose, x + w, y + h, 0).texture(1f, 1f).color(1f, 1f, 1f, alpha);
        bb.vertex(pose, x + w, y, 0).texture(1f, 0f).color(1f, 1f, 1f, alpha);
        BufferRenderer.drawWithGlobalProgram(bb.end());
        if (!blendEnabled) RenderSystem.disableBlend();
    }

    /** 带整体 tint 色的纹理渲染：纹理色 × tint(r,g,b,a)。用于白色默认纹理 × 主题色动态着色。 */
    public static void drawTinted(DrawContext g, Identifier tex,
                                  int x, int y, int w, int h, int argb) {
        if (w <= 0 || h <= 0) return;
        if (tex.getNamespace().equals("e33chat") && GlassMaterial.resolve(tex.getPath(), UiTextureManager.currentTheme()) != null && !overridden(tex)) {
            RoundRectRenderer.fill(g, x, y, x+w, y+h, UiTokens.HAIRLINE_RADIUS, argb);
            return;
        }
        float a = (argb >>> 24) / 255f * com.niuqu.e33chat.render.UiFeedback.opacity();
        float r = (argb >> 16 & 0xFF) / 255f;
        float gr = (argb >> 8 & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        g.draw();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        boolean blendEnabled = blendEnabled();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f pose = g.getMatrices().peek().getPositionMatrix();
        BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        bb.vertex(pose, x, y, 0).texture(0f, 0f).color(r, gr, b, a);
        bb.vertex(pose, x, y + h, 0).texture(0f, 1f).color(r, gr, b, a);
        bb.vertex(pose, x + w, y + h, 0).texture(1f, 1f).color(r, gr, b, a);
        bb.vertex(pose, x + w, y, 0).texture(1f, 0f).color(r, gr, b, a);
        BufferRenderer.drawWithGlobalProgram(bb.end());
        if (!blendEnabled) RenderSystem.disableBlend();
    }

    public static <T> void drawGlyphs(DrawContext g, java.util.List<com.niuqu.e33chat.render.GlyphAtlas.Quad<T>> quads,
                                      java.util.function.Function<T, Identifier> id, int left, int top, int argb, boolean shadow) {
        if (quads.isEmpty()) return;
        float a = (argb >>> 24) / 255f * com.niuqu.e33chat.render.UiFeedback.opacity();
        float r = (argb >> 16 & 0xFF) / 255f;
        float gr = (argb >> 8 & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        g.draw();
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        boolean blendEnabled = blendEnabled();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f pose = g.getMatrices().peek().getPositionMatrix();
        float gui = (float) net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaleFactor();
        float pixelX = 1f / Math.max(.001f, gui * Math.abs(pose.m00()));
        float pixelY = 1f / Math.max(.001f, gui * Math.abs(pose.m11()));
        int shadowPixels = Math.max(1, Math.round(.55f / pixelY));
        float originX = Math.round((left * pose.m00() + pose.m30()) * gui) * pixelX - pose.m30() * gui * pixelX;
        float originY = Math.round((top * pose.m11() + pose.m31()) * gui) * pixelY - pose.m31() * gui * pixelY;
        try {
            for (int i = 0; i < quads.size();) {
                T texture = quads.get(i).texture();
                RenderSystem.setShaderTexture(0, id.apply(texture));
                BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
                int first = i;
                while (i < quads.size() && quads.get(i).texture() == texture) i++;
                for (int pass = shadow ? 0 : 1; pass <= 1; pass++) {
                    float opacity = pass == 0 ? a * (r + gr + b > 1.5f ? .24f : .14f) : a;
                    for (int index = first; index < i; index++) {
                        var q = quads.get(index);
                        float x = originX + (Math.round(q.x() / pixelX) + (1 - pass) * shadowPixels) * pixelX;
                        float y = originY + (Math.round(q.y() / pixelY) + (1 - pass) * shadowPixels) * pixelY;
                            bb.vertex(pose, x, y, 0).texture(q.u0(), q.v0()).color(r * pass, gr * pass, b * pass, opacity);
                            bb.vertex(pose, x, y + q.h(), 0).texture(q.u0(), q.v1()).color(r * pass, gr * pass, b * pass, opacity);
                            bb.vertex(pose, x + q.w(), y + q.h(), 0).texture(q.u1(), q.v1()).color(r * pass, gr * pass, b * pass, opacity);
                            bb.vertex(pose, x + q.w(), y, 0).texture(q.u1(), q.v0()).color(r * pass, gr * pass, b * pass, opacity);
                    }
                }
                BufferRenderer.drawWithGlobalProgram(bb.end());
            }
        } finally {
            if (!blendEnabled) RenderSystem.disableBlend();
        }
    }

    /**
     * 带整体透明度 + UV 采样的纹理渲染：等价 drawTexture 的
     * (u,v,regionWidth,regionHeight,textureWidth,textureHeight) 语义，但带动态 alpha。
     * 图标/带采样区域的元素淡入用（drawTexture 走 POSITION_TEXTURE 不吃 setShaderColor）。
     */
    public static void drawWithAlpha(DrawContext g, Identifier tex,
                                     int x, int y, int w, int h,
                                     float u, float v, int regionW, int regionH,
                                     int texW, int texH, float alpha) {
        drawRoundedRegion(g, tex, x, y, w, h, u, v, regionW, regionH, texW, texH, alpha, 0);
    }

    public static void drawRoundedRegion(DrawContext g, Identifier tex,
                                     int x, int y, int w, int h,
                                     float u, float v, int regionW, int regionH,
                                     int texW, int texH, float alpha, int radius) {
        drawRegion(g, tex, x, y, w, h, u, v, regionW, regionH, texW, texH, alpha, radius, 1f);
    }

    public static void drawRegion(DrawContext g, Identifier tex,
                                     int x, int y, int w, int h,
                                     float u, float v, int regionW, int regionH,
                                     int texW, int texH, float alpha, int radius, float gain) {
        if (w <= 0 || h <= 0 || alpha <= 0.003f) return;
        if (glass(g, tex, x, y, w, h, alpha)) return;
        g.draw();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        boolean blendEnabled = blendEnabled();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float u1 = u / texW, u2 = (u + regionW) / texW;
        float v1 = v / texH, v2 = (v + regionH) / texH;
        Matrix4f pose = g.getMatrices().peek().getPositionMatrix();
        BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        // Trapezoids in a single batch; UVs follow the same arc as the silhouette.
        int r = Math.min(radius, Math.min(w, h) / 2);
        for (int i = 0; i <= 2 * r; i++) {
            int top = i <= r ? i : h - 2*r + i - 1;
            int bottom = i == r ? h - r : top + 1;
            if (bottom <= top) continue;
            float a = com.niuqu.e33chat.render.UiTokens.cornerInset(r, Math.min(top, h-top));
            float b = com.niuqu.e33chat.render.UiTokens.cornerInset(r, Math.min(bottom, h-bottom));
            float du = (u2-u1)/w, dv = (v2-v1)/h;
            bb.vertex(pose, x+a, y+top, 0).texture(u1+a*du, v1+top*dv).color(gain, gain, gain, alpha);
            bb.vertex(pose, x+b, y+bottom, 0).texture(u1+b*du, v1+bottom*dv).color(gain, gain, gain, alpha);
            bb.vertex(pose, x+w-b, y+bottom, 0).texture(u2-b*du, v1+bottom*dv).color(gain, gain, gain, alpha);
            bb.vertex(pose, x+w-a, y+top, 0).texture(u2-a*du, v1+top*dv).color(gain, gain, gain, alpha);
        }
        BufferRenderer.drawWithGlobalProgram(bb.end());
        if (!blendEnabled) RenderSystem.disableBlend();
    }
}
