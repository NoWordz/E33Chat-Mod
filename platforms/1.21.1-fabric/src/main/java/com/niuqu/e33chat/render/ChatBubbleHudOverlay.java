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

    private static ChatBubbleConfig cfg() { return ChatBubbleClientSetup.config(); }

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

        if (!cfg().hideChatIcon()) {
            RoundRectRenderer.inset(g, x, iconY, x + ICON_S, iconY + ICON_S, -SvgIcons.id("chat_icon"), 0xffffffff);
            if (!mc.options.chatKey.isUnbound()) {
                int labelX = x + ICON_S + 4;
                UiLabel.draw(g, keyName, DesktopLabels.Style.LABEL, labelX, iconY + ICON_S / 2,
                        viewport.width() - labelX, 0xffffffff, false);
            }
        }

        g.getMatrices().pop();
    }

    // Fabric's HUD layer draws behind the screen batch; screens that render over
    // it re-invoke this so the banner stays visible on top
    public static void renderBannerForScreen(DrawContext g) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatBubbleScreen chat)) return;
        var viewport = chat.chatViewport();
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
        return new UiViewport(w.getScaledWidth(), w.getScaledHeight(), w.getScaleFactor(), 1f);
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
        int x = cfg().hudIconX();
        int label = mc.options.chatKey.isUnbound() ? 0 : 4 + UiLabel.bodyWidth(mc.options.chatKey.getBoundKeyLocalizedText().getString());
        return mx >= x && mx < x + ICON_S + label && my >= iconY && my < iconY + ICON_S;
    }
}
