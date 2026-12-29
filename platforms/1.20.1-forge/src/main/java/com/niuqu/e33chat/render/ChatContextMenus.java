package com.niuqu.e33chat.render;

import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.texture.UiElement;
import com.niuqu.e33chat.texture.UiTextureManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class ChatContextMenus {

    public static final int CTX_ITEM_H = UiFeedback.MENU_ROW;

    private ChatContextMenus() {}

    public static int menuX(int contextX, int panelX, int panelW) {
        return ComposerLayout.menuLeft(contextX, panelX, panelW);
    }

    public static int menuY(int contextY, int menuH, int msgTop, boolean above) {
        int y = above ? contextY - menuH : contextY;
        if (y < msgTop) y = contextY + UiTokens.SM;
        return y;
    }

    /** Compatibility overload for callers using the original menu layout. */
    public static final int CTX_W = ComposerLayout.MENU_WIDTH;
    public static boolean isOverItem(double x, double y, int left, int top, int height) {
        return isOverItem(x, y, CTX_W, left, top, height);
    }

    public static boolean isOverItem(double mouseX, double mouseY, int width,
                                     int menuX, int itemY, int itemH) {
        return mouseX >= menuX && mouseX < menuX + width
            && mouseY >= itemY && mouseY < itemY + itemH;
    }

    public static void renderMessageMenu(GuiGraphics g, Font font, int mouseX, int mouseY,
                                          ChatBubbleTheme.Colors c, int panelX, int panelW,
                                          int msgTop, int height, UiFeedback feedback, int width, ResourceLocation copyIcon,
                                          ResourceLocation quoteIcon,
                                          int contextX, int contextY, float alpha) {
        int menuH = CTX_ITEM_H * 2 + UiTokens.MESSAGE_MENU_GAP;
        int mx = ComposerLayout.menuLeft(contextX, panelX, panelW, width);
        int my = ComposerLayout.menuTop(contextY, menuH, msgTop, height);

        RoundRectRenderer.floatingPanel(g, mx, my, width, menuH, c.contextBg(), alpha);
        contextRow(g, feedback, width, c, mx, my, mouseX, mouseY, "copy", "copy", alpha);
        contextRow(g, feedback, width, c, mx, my + 1 * (CTX_ITEM_H + UiTokens.MESSAGE_MENU_GAP), mouseX, mouseY, "quote", "quote", alpha);
    }

    public static void renderAvatarMenu(GuiGraphics g, Font font, int mouseX, int mouseY,
                                         ChatBubbleTheme.Colors c, int panelX, int panelW,
                                         int msgTop, int height, UiFeedback feedback, int width, ResourceLocation profileIcon,
                                         ResourceLocation tpIcon,
                                         ResourceLocation whisperIcon,
                                         ResourceLocation blockIcon,
                                         boolean isBlocked,
                                         int contextAvatarX, int contextAvatarY,
                                         boolean useTpa, float alpha) {
        int menuH = CTX_ITEM_H * 4 + 3 * UiTokens.AVATAR_MENU_GAP;
        int mx = ComposerLayout.menuLeft(contextAvatarX, panelX, panelW, width);
        int my = ComposerLayout.menuTop(contextAvatarY, menuH, msgTop, height);

        RoundRectRenderer.floatingPanel(g, mx, my, width, menuH, c.contextBg(), alpha);
        contextRow(g, feedback, width, c, mx, my, mouseX, mouseY, "tp", useTpa ? "tpa" : "tp", alpha);
        contextRow(g, feedback, width, c, mx, my + 1 * (CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP), mouseX, mouseY, "whisper", "whisper", alpha);
        contextRow(g, feedback, width, c, mx, my + 2 * (CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP), mouseX, mouseY, "block", isBlocked ? "unblock" : "block", alpha);
        contextRow(g, feedback, width, c, mx, my + 3 * (CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP), mouseX, mouseY, "profile", "profile", alpha);
    }

    private static void contextRow(GuiGraphics g, UiFeedback feedback, int width, ChatBubbleTheme.Colors c, int x, int y,
                                   int mouseX, int mouseY, String icon, String key, float alpha) {
        int cy = y + CTX_ITEM_H / 2;
        int opacity = (int)(alpha * 255);
        boolean hot = new ComposerLayout.Box(x, y, width, CTX_ITEM_H).contains(mouseX, mouseY);
        float level = feedback.level("context:" + key, UiFeedback.Family.ROW, hot, false);
        RoundRectRenderer.inset(g, x+UiTokens.XS, y+UiTokens.XS, x+width-UiTokens.XS, y+CTX_ITEM_H-UiTokens.XS, UiFeedback.Family.ROW.radius,
                c.emphasis(c.popupHover(), level, alpha));
        boolean blocking = "block".equals(key);
        int ink = ChatBubbleTheme.alphaBlend(blocking ? c.dangerText(hot ? c.popupHover() : c.contextBg()) : c.textPrimary(), opacity);
        RoundRectRenderer.fill(g, x+UiTokens.ICON_INSET, cy-UiTokens.MD, x+UiTokens.ICON_INSET+UiFeedback.ICON, cy+UiTokens.MD, -com.niuqu.e33chat.render.SvgIcons.id(icon), ink);
        String label = Component.translatable("e33chat.context." + key).getString();
        int available = width - UiTokens.MENU_TEXT_RESERVE;
        if (hot && alpha >= .99f && UiLabel.labelWidth(label, DesktopLabels.Style.LABEL) > available) {
            feedback.clippedMenuLabel(label);
        }
        UiLabel.draw(g, label, DesktopLabels.Style.LABEL, x+UiTokens.MENU_LABEL, cy, available, ink, false);
    }
}
