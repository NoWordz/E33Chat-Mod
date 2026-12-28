package com.niuqu.e33chat.render;

public final class BlurRenderer {
    private BlurRenderer() {}
    public static void blurPanel(int width, int height) {
        blurPanel(width, height, com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_STRENGTH.get());
    }
    public static void blurPanel(int width, int height, int strength) {
        if (strength == 0) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var target = mc.getMainRenderTarget();
        int w = target.width, h = target.height;
        double scale = UiViewport.pixels(mc.getWindow().getGuiScale());
        KawaseBackdrop.draw(target.frameBufferId, w, h, Math.min(w, (int)Math.round(width*scale)),
                Math.min(h, (int)Math.round(height*scale)), strength);
    }
}
