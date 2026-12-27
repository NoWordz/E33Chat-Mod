package com.niuqu.e33chat.render;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.DesktopLabels;
import com.niuqu.e33chat.render.Animation;

import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.UiLayout;
import com.niuqu.e33chat.texture.UiElement;
import com.niuqu.e33chat.texture.UiTextureManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class ChatBars {

    public static final int ICON_S = 14;

    private ChatBars() {}

    public static void renderTitleBar(GuiGraphics g, Font font, int mouseX, int mouseY,
                                       ChatBubbleTheme.Colors c,
                                       int panelX, int panelW,
                                       String title, String time,
                                       ResourceLocation menuIcon, float alpha, float contentAlpha, UiFeedback feedback) {
        int a255 = (int) (255 * alpha);
        // Content (icons/text) follows only the open/close animation; panelOpacity
        // must not tint it (2.3.7 regression: permanent 80% opacity made icons
        // lighter than their PNG colour on light themes).
        int c255 = (int) (255 * contentAlpha);
        int ty = 0;
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.TITLE_BAR), panelX, ty, panelW, ChatLayout.TITLE_H, alpha * 0.65f);
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.DIVIDER), panelX, ty + ChatLayout.TITLE_H, panelW, 1, alpha);

        var menuBox = ComposerLayout.menu(panelX);
        int menuX = menuBox.x(), menuY = menuBox.y();
        float hoverMenu = feedback.level("menu", UiFeedback.Family.TOOL, menuBox.contains(mouseX, mouseY), false);
        if (hoverMenu > 0) com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.HOVER_BG), menuX - UiTokens.HAIRLINE, menuY - UiTokens.HAIRLINE, ICON_S + 2 * UiTokens.HAIRLINE, ICON_S + 2 * UiTokens.HAIRLINE, alpha * hoverMenu);
        drawIcon(g, menuIcon, menuX + UiTokens.HAIRLINE, menuY + UiTokens.HAIRLINE, 12, contentAlpha);

        int clockSpace = panelW >= 156 ? (time.length() > 5 ? 56 : 38) : 0;
        UiLabel.draw(g, title, DesktopLabels.Style.HEADING, panelX + ComposerLayout.HEADER_INSET, ComposerLayout.HEADER_CENTER,
            panelW - 2 * ComposerLayout.HEADER_INSET - clockSpace, ChatBubbleTheme.alphaBlend(c.textPrimary(), c255), false);
        if (clockSpace > 0) UiLabel.draw(g, time, DesktopLabels.Style.META, panelX + panelW - ComposerLayout.HEADER_INSET - UiTokens.XS,
            ComposerLayout.HEADER_CENTER, clockSpace - UiTokens.SM, ChatBubbleTheme.alphaBlend(c.timeColor(), c255), true);

        var closeBox = ComposerLayout.close(panelX, panelW);
        int closeX = closeBox.x(), closeY = closeBox.y();
        float hoverClose = feedback.level("close", UiFeedback.Family.TOOL, closeBox.contains(mouseX, mouseY), false);
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.CLOSE_BG), closeX, closeY, 12, 12, alpha);
        if (hoverClose > 0) com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.CLOSE_HOVER),
            closeX, closeY, 12, 12, alpha * hoverClose);
        ChatBubbleScreen.drawTextureIconAlpha(g, ChatBubbleScreen.iconTex("close"), closeX, closeY, 12, c255 / 255f);
    }

    private static void drawIcon(GuiGraphics g, ResourceLocation tex, int x, int y, int size, float alpha) {
        ChatBubbleScreen.drawTextureIconAlpha(g, tex, x, y, size, alpha);
    }
}
