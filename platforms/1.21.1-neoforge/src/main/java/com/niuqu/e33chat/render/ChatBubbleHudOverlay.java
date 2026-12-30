package com.niuqu.e33chat.render;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.render.ChatBubbleScreen;
import com.niuqu.e33chat.ChatBubbleMod;
import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.Appearance;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.niuqu.e33chat.chat.notification.MentionNotificationBanner;

public class ChatBubbleHudOverlay {

    private static final int ICON_S = 16;

    public static void render(GuiGraphics g) {
        var viewport = hudViewport();
        var previous = viewport.enter();
        var matrices = g.pose();
        matrices.pushPose();
        try {
            matrices.scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderLogical(g, viewport);
        } finally {
            matrices.popPose();
            UiViewport.restore(previous);
        }
    }

    private static void renderLogical(GuiGraphics g, UiViewport viewport) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options == null) return;
        // F1 hides through vanilla hideGui (Gui.render is skipped entirely).
        // F3 does not toggle hideGui, so mirror the same "no E33Chat HUD while
        // the debug screen is open" behavior here.
        if (mc.gui.getDebugOverlay().showDebugScreen()) return;

        g.pose().pushPose();
        g.pose().translate(0, 0, 300);

        MentionNotificationBanner.INSTANCE.tick();
        if (mc.screen == null) {
            MentionNotificationBanner.INSTANCE.render(g,
                viewport.width(),
                viewport.height());
        }

        if (mc.screen != null) { g.pose().popPose(); return; }

        String keyName = mc.options.keyChat.getTranslatedKeyMessage().getString();
        int screenH = viewport.height();
        int x = ChatBubbleConfig.HUD_ICON_X.get();
        int iconY = screenH - ICON_S - ChatBubbleConfig.HUD_ICON_Y.get();

        // Chat bubble icon (hidden if hide_chat_icon enabled)
        if (!ChatBubbleConfig.HIDE_CHAT_ICON.get()) {
            RoundRectRenderer.inset(g, x, iconY, x + ICON_S, iconY + ICON_S, -SvgIcons.id("chat_icon"), 0xffffffff);
            if (!mc.options.keyChat.isUnbound()) {
                int labelX = x + ICON_S + 4;
                UiLabel.draw(g, keyName, DesktopLabels.Style.LABEL, labelX, iconY + ICON_S / 2,
                        viewport.width() - labelX, 0xffffffff, false);
            }
        }

        g.pose().popPose();
    }

    // On 1.21.1 screens draw over the HUD pass, so when a screen is open this is
    // invoked from ScreenEvent.Render.Post to keep the banner visible on top
    public static void renderBannerForScreen(GuiGraphics g) {
        if (!(Minecraft.getInstance().screen instanceof ChatBubbleScreen chat)) return;
        var viewport = chat.chatViewport();
        var previous = viewport.enter();
        var matrices = g.pose();
        matrices.pushPose();
        try {
            matrices.scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderBannerForScreenLogical(g, viewport);
        } finally {
            matrices.popPose();
            UiViewport.restore(previous);
        }
    }

    private static void renderBannerForScreenLogical(GuiGraphics g, UiViewport viewport) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options == null) return;
        if (mc.gui.getDebugOverlay().showDebugScreen()) return;
        if (mc.screen instanceof ChatBubbleScreen) {
            MentionNotificationBanner.INSTANCE.render(g,
                viewport.width(),
                viewport.height());
        }
    }

    public static UiViewport hudViewport() {
        var w = Minecraft.getInstance().getWindow();
        return new UiViewport(w.getGuiScaledWidth(), w.getGuiScaledHeight(), w.getGuiScale(), 1f);
    }

    public static boolean isMouseOverIcon(double mx, double my) {
        var viewport = hudViewport();
        mx = viewport.logical(mx);
        my = viewport.logical(my);
        if (ChatBubbleConfig.HIDE_CHAT_ICON.get()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return false;
        int screenH = viewport.height();
        int iconY = screenH - ICON_S - ChatBubbleConfig.HUD_ICON_Y.get();
        int x = ChatBubbleConfig.HUD_ICON_X.get();
        int label = mc.options.keyChat.isUnbound() ? 0 : 4 + UiLabel.bodyWidth(mc.options.keyChat.getTranslatedKeyMessage().getString());
        return mx >= x && mx < x + ICON_S + label && my >= iconY && my < iconY + ICON_S;
    }
}
