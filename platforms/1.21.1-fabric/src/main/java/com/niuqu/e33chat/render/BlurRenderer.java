package com.niuqu.e33chat.render;

public final class BlurRenderer {
    private BlurRenderer() {}
    public static void blurPanel(int width, int height) {
        blurPanel(width, height, com.niuqu.e33chat.ChatBubbleClientSetup.config().blurStrength());
    }
    public static void blurPanel(int width, int height, int strength) {
        if (strength == 0) return;
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var target = mc.getFramebuffer();
        int w = target.textureWidth, h = target.textureHeight;
        double scale = UiViewport.pixels(mc.getWindow().getScaleFactor());
        KawaseBackdrop.draw(target.fbo, w, h, Math.min(w, (int)Math.round(width*scale)),
                Math.min(h, (int)Math.round(height*scale)), strength);
    }
}
