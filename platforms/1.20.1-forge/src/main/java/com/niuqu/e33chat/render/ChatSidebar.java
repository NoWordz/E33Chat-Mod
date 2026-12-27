package com.niuqu.e33chat.render;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.DesktopLabels;
import com.niuqu.e33chat.render.ChatBubbleScreen;

import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.texture.UiElement;
import com.niuqu.e33chat.texture.UiTextureManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class ChatSidebar {

    public static final int WIDTH = ComposerLayout.LIST;
    private static final int ITEM_H = ComposerLayout.ROW;
    private static final int ICON_S = 20;
    private static final int SEARCH_H = ComposerLayout.SEARCH_HEIGHT;
    private ChatSidebar() {}

    // ---- Hit testing (called from ChatBubbleScreen) ----

    public static boolean handleMouseClicked(double mouseX, double mouseY,
                                              String whisperPartner, Font font,
                                              int screenX, boolean visible,
                                              EditBox searchBox, int scrollOffset) {
        if (!visible) return false;
        int localX = (int)mouseX - screenX;
        if (localX < 0 || localX > WIDTH) return false;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.connection == null) return false;

        // Search box
        if (mouseY >= ComposerLayout.SEARCH_Y && mouseY < ComposerLayout.SEARCH_Y + SEARCH_H) return true;
        // Public tab
        int y = ComposerLayout.SEARCH_Y + SEARCH_H + ComposerLayout.ROW_GAP;
        if (mouseY >= y && mouseY < y + ITEM_H) return true;
        // Player list
        y += ITEM_H + UiTokens.XS;
        var players = new ArrayList<>(mc.player.connection.getOnlinePlayers());
        String selfName = mc.player.getName().getString();
        String filter = searchBox.getValue().toLowerCase().trim();
        int scrollY = y - scrollOffset;
        for (var info : players) {
            String name = info.getProfile().getName();
            if (name.equals(selfName)) continue;
            if (ChatBubbleConfig.isSidebarHidden(name)) continue;
            if (!filter.isEmpty() && !name.toLowerCase().contains(filter)) continue;
            if (mouseY >= scrollY && mouseY < scrollY + ITEM_H) return true;
            scrollY += ITEM_H + UiTokens.XS;
        }
        return false;
    }

    // ---- Rendering (called from ChatBubbleScreen) ----

    public static int render(GuiGraphics g, Font font, int mouseX, int mouseY,
                              ChatBubbleTheme.Colors c, int panelW, int msgBottom,
                              String whisperPartner, ResourceLocation publicIcon,
                              ResourceLocation privateTipIcon,
                              EditBox searchBox, int scrollOffset, int prevMaxScroll, float alpha,
                              int screenH, UiFeedback feedback) {
        // Background/divider span the real screen height: a hardcoded cap
        // disappears below y=999 on large GUIs (scale 1 at 1080p+).
        RoundRectRenderer.fill(g, 0, 0, 0+WIDTH, 0+screenH, 0,
                    ChatBubbleTheme.alphaBlend(c.sidebarBg(), Math.round(UiFeedback.SIDEBAR_ALPHA * alpha)));
        RoundRectRenderer.fill(g, WIDTH - UiTokens.HAIRLINE, 0, WIDTH, screenH, 0,
                    ChatBubbleTheme.alphaBlend(c.sidebarDivider(), Math.round(255 * alpha)));

        Minecraft mc = Minecraft.getInstance();
        int y = 2;

        // Search box
        int ink = ChatBubbleTheme.alphaBlend(c.textPrimary(), Math.round(255*alpha));
        int muted = ChatBubbleTheme.alphaBlend(c.textMuted(), Math.round(255*alpha));
        UiLabel.draw(g, Component.translatable("e33chat.sidebar.chats").getString(), DesktopLabels.Style.HEADING,
            9, ComposerLayout.HEADER_CENTER, ComposerLayout.LIST - 18, ink, false);
        int sbx = UiFeedback.INSET;
        int sby = ComposerLayout.SEARCH_Y;
        int sbw = WIDTH - 2 * sbx;
        RoundRectRenderer.fill(g, sbx, sby, sbx+sbw, sby+SEARCH_H, UiFeedback.Family.FIELD.radius,
                    ChatBubbleTheme.alphaBlend(c.inputBg(), Math.round(255 * alpha)));
        boolean hoverSearch = mouseX >= sbx && mouseX < sbx + sbw
            && mouseY >= sby && mouseY < sby + SEARCH_H;
        float focus = feedback.level("filter", UiFeedback.Family.FIELD, hoverSearch, searchBox.isFocused());
        if (focus > 0) RoundRectRenderer.fill(g, sbx, sby, sbx + sbw, sby + SEARCH_H, UiFeedback.Family.FIELD.radius,
            ChatBubbleTheme.alphaBlend(ChatBubbleTheme.ACCENT, Math.round(44 * focus * alpha)));
        if (searchBox.getValue().isEmpty() && !searchBox.isFocused()) {
            UiLabel.draw(g, Component.translatable("e33chat.sidebar.search").getString(), DesktopLabels.Style.LABEL,
                sbx + UiTokens.SM, sby + 9, sbw - UiTokens.LG, muted, false);
        }
        y = sby + SEARCH_H + ComposerLayout.ROW_GAP;

        // Public tab
        boolean isPublic = whisperPartner == null;
        boolean hoverTab = mouseX >= 0 && mouseX < WIDTH && mouseY >= y && mouseY < y + ITEM_H;
        if (isPublic)
            RoundRectRenderer.fill(g, sbx, y, sbx+sbw, y+ITEM_H, UiFeedback.Family.ROW.radius,
                    ChatBubbleTheme.alphaBlend(c.sidebarItemSelected(), Math.round(255 * alpha)));
        float hoverTabLevel = feedback.level("public", UiFeedback.Family.ROW, hoverTab && !isPublic, false);
            if (!isPublic && hoverTabLevel > 0)
                RoundRectRenderer.fill(g, sbx, y, sbx+sbw, y+ITEM_H, UiFeedback.Family.ROW.radius,
                    ChatBubbleTheme.alphaBlend(c.sidebarItemHover(), Math.round(255 * alpha * hoverTabLevel)));
        drawIcon(g, publicIcon, UiTokens.SECTION, y + UiTokens.LG, UiFeedback.TARGET, alpha);
        int nameX = ComposerLayout.NAME_OFFSET;
        String publicLabel = Component.translatable("e33chat.sidebar.public").getString();
        UiLabel.draw(g, publicLabel, DesktopLabels.Style.LABEL, nameX, y + UiTokens.SECTION, sbw - nameX, ink, false);
        ChatMessageStore.ChatMessage latestPub = ChatMessageStore.getLatestPublicMessage();
        if (latestPub != null) {
            int previewMaxW = WIDTH - nameX - UiTokens.SECTION;
            String preview = ChatMessageStore.singleLine(latestPub.content().getString());
            UiLabel.draw(g, preview, DesktopLabels.Style.META, nameX, y + ComposerLayout.PREVIEW_CENTER, previewMaxW, muted, false);
        }
        y += ITEM_H + UiTokens.XS;

        int newMaxScroll = prevMaxScroll;
        if (mc.player != null && mc.player.connection != null) {
            var players = new ArrayList<>(mc.player.connection.getOnlinePlayers());
            String selfName = mc.player.getName().getString();
            String filter = searchBox.getValue().toLowerCase().trim();

            int startY = y;
            int visibleBottom = msgBottom > 0 ? msgBottom : 300;
            int totalH = 0;
            for (var info : players) {
                String name = info.getProfile().getName();
                if (name.equals(selfName)) continue;
                if (ChatBubbleConfig.isSidebarHidden(name)) continue;
                if (!filter.isEmpty() && !name.toLowerCase().contains(filter)) continue;
                totalH += ITEM_H + UiTokens.XS;
            }

            if (totalH == 0) {

                String noPlayers = Component.translatable("e33chat.sidebar.no_players").getString();
                UiLabel.draw(g, noPlayers, DesktopLabels.Style.META, sbx + UiTokens.SM, startY + UiTokens.XL + UiTokens.HAIRLINE, sbw - UiTokens.LG, muted, false);
            } else {
                newMaxScroll = Math.max(0, totalH - (visibleBottom - startY));
                // Clamp so a shrinking player list can't leave the view scrolled
                // into empty space until the next scroll input (parity with NeoForge)
                int clampedOffset = Math.min(scrollOffset, newMaxScroll);

                // Scissors are in screen space; the rail, slide and zoom are in the pose.
                var pose = g.pose().last().pose();
                var clip = ComposerLayout.listClip(startY, visibleBottom, pose.m00(), pose.m11(), pose.m30(), pose.m31());
                g.enableScissor(clip.x(), clip.y(), clip.x() + clip.w(), clip.y() + clip.h());
                int scrollY = startY - clampedOffset;
                for (var info : players) {
                    String name = info.getProfile().getName();
                    if (name.equals(selfName)) continue;
                    if (ChatBubbleConfig.isSidebarHidden(name)) continue;
                    if (!filter.isEmpty() && !name.toLowerCase().contains(filter)) continue;

                    if (scrollY + ITEM_H > startY && scrollY < visibleBottom) {
                        boolean sel = name.equals(whisperPartner);
                        boolean hoverRow = mouseX >= 0 && mouseX < WIDTH
                            && mouseY >= scrollY && mouseY < scrollY + ITEM_H;
                        if (sel)
                            RoundRectRenderer.fill(g, sbx, scrollY, sbx+sbw, scrollY+ITEM_H, UiFeedback.Family.ROW.radius,
                    ChatBubbleTheme.alphaBlend(c.sidebarItemSelected(), Math.round(255 * alpha)));
                        float hoverRowLevel = feedback.level("player:" + name, UiFeedback.Family.ROW, hoverRow && !sel, false);
                            if (!sel && hoverRowLevel > 0)
                                RoundRectRenderer.fill(g, sbx, scrollY, sbx+sbw, scrollY+ITEM_H, UiFeedback.Family.ROW.radius,
                    ChatBubbleTheme.alphaBlend(c.sidebarItemHover(), Math.round(255 * alpha * hoverRowLevel)));

                        ResourceLocation skin = SkinResolver.getSkin(info.getProfile().getId(), name);
                        drawPlayerHead(g, skin, 10, scrollY + UiTokens.LG, 16, 18, alpha);

                        int tipW = ChatMessageStore.hasUnreadWhisper(name) ? 16 : 0;
                        int maxNameW = WIDTH - nameX - UiTokens.SECTION - tipW - UiTokens.XS;
                        UiLabel.draw(g, name, DesktopLabels.Style.LABEL, nameX, scrollY + UiTokens.SECTION, maxNameW, ink, false);

                        ChatMessageStore.ChatMessage latest = ChatMessageStore.getLatestWhisperWith(name);
                        if (latest != null) {
                            String preview = ChatMessageStore.singleLine(latest.content().getString());
                            UiLabel.draw(g, preview, DesktopLabels.Style.META, nameX, scrollY + ComposerLayout.PREVIEW_CENTER, maxNameW, muted, false);
                        }

                        if (ChatMessageStore.hasUnreadWhisper(name)) {
                            int tipX = WIDTH - UiTokens.FRAME - UiTokens.XS;
                            double wave = Math.abs(Math.sin(System.currentTimeMillis() / 300.0)) * 3;
                            int tipY = scrollY + UiTokens.TIGHT + (int) wave;
                            drawIcon(g, privateTipIcon, tipX, tipY, 16, alpha);
                        }
                    }
                    scrollY += ITEM_H + UiTokens.XS;
                }
                g.disableScissor();
            }
        }
        return newMaxScroll;
    }

    // ---- Helpers ----

    static void drawPlayerHead(GuiGraphics g, ResourceLocation skin, int x, int y,
                                       int baseSize, int hatSize, float alpha) {
        if (alpha <= 0.003f) return;
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, skin, x, y, baseSize, baseSize,
            8.0F, 8.0F, 8, 8, 64, 64, alpha);
        int hatOff = (hatSize - baseSize) / 2;
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, skin, x - hatOff, y - hatOff, hatSize, hatSize,
            40.0F, 8.0F, 8, 8, 64, 64, alpha);
    }

    private static void drawIcon(GuiGraphics g, ResourceLocation tex, int x, int y, int size, float alpha) {
        ChatBubbleScreen.drawTextureIconAlpha(g, tex, x, y, size, alpha);
    }
}
