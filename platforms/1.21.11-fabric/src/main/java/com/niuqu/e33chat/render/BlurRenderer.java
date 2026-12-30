package com.niuqu.e33chat.render;

public final class BlurRenderer {
    private BlurRenderer() {}
    private static Runnable pending;

    public static void blurPanel(net.minecraft.client.gui.DrawContext g, int width, int height) {
        blurPanel(g, width, height, com.niuqu.e33chat.ChatBubbleClientSetup.config().blurStrength());
    }

    public static void blurPanel(net.minecraft.client.gui.DrawContext g, int width, int height, int strength) {
        if (strength == 0) return;
        // The HUD is queued too. Run the blur between the HUD and the panel batches.
        var state = ((com.niuqu.e33chat.mixin.DrawContextAccessor) g).e33chat$state();
        if (((com.niuqu.e33chat.mixin.GuiRenderStateAccessor) state).e33chat$blurLayer() == Integer.MAX_VALUE) {
            g.createNewRootLayer();
            g.applyBlur();
        }
        double scale = UiViewport.pixels(net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaleFactor());
        pending = () -> draw((int) Math.round(width * scale), (int) Math.round(height * scale), strength);
    }

    public static boolean drawPending() {
        if (pending == null) return false;
        pending.run();
        pending = null;
        return true;
    }

    public static void clearPending() {
        pending = null;
    }

    private static void draw(int width, int height, int strength) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var target = mc.getFramebuffer();
        int w = target.textureWidth, h = target.textureHeight;
        if (!(com.mojang.blaze3d.systems.RenderSystem.getDevice() instanceof net.minecraft.client.gl.GlBackend backend)
                || !(target.getColorAttachment() instanceof net.minecraft.client.texture.GlTexture color)) return;
        int fbo = color.getOrCreateFramebuffer(backend.getBufferManager(), target.getDepthAttachment());
        // The GUI pipeline can leave a mipmapped sampler on unit zero.
        // Kawase uses single-level textures with their own linear filtering.
        int sampler = org.lwjgl.opengl.GL30.glGetIntegeri(org.lwjgl.opengl.GL33.GL_SAMPLER_BINDING, 0);
        org.lwjgl.opengl.GL33.glBindSampler(0, 0);
        try {
            KawaseBackdrop.draw(fbo, w, h, Math.min(w, width),
                    Math.min(h, height), strength);
        } finally {
            org.lwjgl.opengl.GL33.glBindSampler(0, sampler);
        }
    }
}
