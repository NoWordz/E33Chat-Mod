package com.niuqu.e33chat.render;
import com.niuqu.e33chat.ChatBubbleClientSetup;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.ChatBubbleScreen;
import com.niuqu.e33chat.ChatBubbleMod;
import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.Appearance;

import com.mojang.blaze3d.systems.RenderSystem;
import com.niuqu.e33chat.chat.notification.MentionNotificationBanner;
import com.niuqu.e33chat.config.ChatBubbleConfig;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public class ChatBubbleHudOverlay {

    private static final int ICON_S = 16;
    private static final int SRC_U = 6;
    private static final int SRC_V = 6;
    private static final int SRC_S = 4;
    private static final int TIP_DISP = 4;

    private static ChatBubbleConfig cfg() { return ChatBubbleClientSetup.config(); }

    private static Identifier chatIconTex() {
        String theme = theme().assets();
        return Identifier.of("e33chat", "textures/gui/" + theme + "/chat_icon.png");
    }

    private static ChatBubbleTheme theme() {
        return ChatBubbleTheme.preset(cfg().theme());
    }

    private static ChatBubbleTheme.Colors c() { return Appearance.snapshot(); }

    public static void render(DrawContext g) {
        var viewport = hudViewport();
        var previous = viewport.enter();
        var matrices = g.getMatrices();
        matrices.push();
        try {
            matrices.scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderLogical(g, viewport);
        } finally {
            matrices.pop();
            UiViewport.restore(previous);
        }
    }

    private static void renderLogical(DrawContext g, UiViewport viewport) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options == null) return;
        // F1 hides through vanilla hudHidden (InGameHud is skipped entirely).
        // F3 does not toggle hudHidden, so mirror the same "no E33Chat HUD while
        // the debug screen is open" behavior here.
        if (mc.inGameHud.getDebugHud().shouldShowDebugHud()) return;

        g.getMatrices().push();
        g.getMatrices().translate(0, 0, 300);

        MentionNotificationBanner.INSTANCE.tick();
        if (mc.currentScreen == null) {
            MentionNotificationBanner.INSTANCE.render(g,
                viewport.width(),
                viewport.height());
        }

        if (mc.currentScreen != null) { g.getMatrices().pop(); return; }

        String keyName = mc.options.chatKey.getBoundKeyLocalizedText().getString();
        int screenH = viewport.height();
        int x = cfg().hudIconX();
        int iconY = screenH - ICON_S - cfg().hudIconY();
        int textY = iconY + ICON_S + UiTokens.HAIRLINE;

        if (!cfg().hideChatIcon()) {
            drawIcon(g, x, iconY);

            if (cfg().redDotEnabled() && ChatMessageStore.getUnreadCount() > 0) {
                double wave = Math.abs(Math.sin(System.currentTimeMillis() / 300.0)) * 3;
                int tipX = x + ICON_S - TIP_DISP / 2;
                int tipY = iconY - TIP_DISP / 2 + (int) wave;
                drawScaledTip(g, tipX, tipY, TIP_DISP);
            }

            String keyDisplay = "[" + keyName + "]";
            UiLabel.centered(g, keyDisplay, x + ICON_S/2, textY+UiTokens.SM, ICON_S*3, 0xFFFFFFFF);
        }

        g.getMatrices().pop();
    }

    // Fabric's HUD layer draws behind the screen batch; screens that render over
    // it re-invoke this so the banner stays visible on top
    public static void renderBannerForScreen(DrawContext g) {
        var viewport = hudViewport();
        var previous = viewport.enter();
        var matrices = g.getMatrices();
        matrices.push();
        try {
            matrices.scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderBannerForScreenLogical(g, viewport);
        } finally {
            matrices.pop();
            UiViewport.restore(previous);
        }
    }

    private static void renderBannerForScreenLogical(DrawContext g, UiViewport viewport) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options == null) return;
        if (mc.inGameHud.getDebugHud().shouldShowDebugHud()) return;
        if (mc.currentScreen instanceof ChatBubbleScreen) {
            MentionNotificationBanner.INSTANCE.render(g,
                viewport.width(),
                viewport.height());
        }
    }

    public static UiViewport hudViewport() {
        var w = MinecraftClient.getInstance().getWindow();
        return UiViewport.fit(w.getFramebufferWidth(), w.getFramebufferHeight(), w.getScaleFactor(), cfg().uiScale());
    }

    public static boolean isMouseOverIcon(double mx, double my) {
        var viewport = hudViewport();
        mx = viewport.logical(mx);
        my = viewport.logical(my);
        if (cfg().hideChatIcon()) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen != null) return false;
        int screenH = viewport.height();
        int iconY = screenH - ICON_S - cfg().hudIconY();
        return mx >= cfg().hudIconX() && mx <= cfg().hudIconX() + ICON_S && my >= iconY && my <= iconY + ICON_S + mc.textRenderer.fontHeight + UiTokens.XS;
    }


    private static void drawIcon(DrawContext g, int x, int y) {
        // getTexture 无缓存时自动 new ResourceTexture 懒加载（资源包可覆盖，F3+T 即时生效）
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, chatIconTex(), x, y, ICON_S, ICON_S, 1f);
    }

    private static void drawScaledTip(DrawContext g, int x, int y, int disp) {
        Identifier tex = ChatBubbleScreen.iconTex("private_tip");
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, tex, x, y, disp, disp, 1f);
    }
}
