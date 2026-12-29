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

    private static final int ITEM_H = ComposerLayout.ROW;
    private static final int ICON_S = 20;
    private static final int SEARCH_H = ComposerLayout.SEARCH_HEIGHT;
    private ChatSidebar() {}

    // ---- Rendering (called from ChatBubbleScreen) ----

    public static int render(GuiGraphics g, Font font, int mouseX, int mouseY,
                              ChatBubbleTheme.Colors c, int panelW, int msgBottom,
                              String whisperPartner, ResourceLocation publicIcon,
                              ResourceLocation privateTipIcon,
                              EditBox searchBox, int scrollOffset, int prevMaxScroll, float alpha,
                              int screenH, UiFeedback feedback, SidebarRows rows, int listWidth) {
        Minecraft mc = Minecraft.getInstance();
        int y = 2;

        // Search box
        int ink = ChatBubbleTheme.alphaBlend(c.textPrimary(), Math.round(255*alpha));
        int muted = ChatBubbleTheme.alphaBlend(c.textMuted(), Math.round(255*alpha));
        UiLabel.draw(g, Component.translatable(rows.contacts() ? "e33chat.sidebar.contacts" : "e33chat.sidebar.chats").getString(), DesktopLabels.Style.HEADING,
            9, ComposerLayout.HEADER_CENTER, listWidth - 18, ink, false);
        int sbx = UiFeedback.INSET;
        int sby = ComposerLayout.SEARCH_Y;
        int sbw = listWidth - 2 * sbx;
        boolean hoverSearch = mouseX >= sbx && mouseX < sbx + sbw
            && mouseY >= sby && mouseY < sby + SEARCH_H;
        float focus = feedback.level("filter", UiFeedback.Family.FIELD, hoverSearch, searchBox.isFocused());
        RoundRectRenderer.field(g, sbx, sby, sbw, SEARCH_H, c, focus, alpha);
        if (searchBox.getValue().isEmpty() && !searchBox.isFocused()) {
            UiLabel.draw(g, Component.translatable(rows.contacts() ? "e33chat.sidebar.search" : "e33chat.sidebar.search_chats").getString(), DesktopLabels.Style.LABEL,
                sbx + UiTokens.MD, sby + ComposerLayout.FIELD/2, sbw - 2*UiTokens.MD, muted, false);
        }
        y = sby + SEARCH_H + ComposerLayout.ROW_GAP;

        // Public tab
        int nameX = ComposerLayout.NAME_OFFSET;
        if (rows.world()) {
            boolean isPublic = whisperPartner == null;
            boolean hoverTab = mouseX >= 0 && mouseX < listWidth && mouseY >= y && mouseY < y + ITEM_H;
            RoundRectRenderer.flatCard(g, sbx, y, sbx+sbw, y+ITEM_H, UiTokens.SURFACE_RADIUS,
                    feedback.conversation(c, "public", isPublic, hoverTab, alpha));
            drawIcon(g, publicIcon, ComposerLayout.HEAD_X, y + UiTokens.MD, ComposerLayout.HEAD, alpha);
            String publicLabel = Component.translatable("e33chat.sidebar.public").getString();
            ChatMessageStore.ChatMessage latestPub = ChatMessageStore.getLatestPublicMessage();
            UiLabel.draw(g, publicLabel, DesktopLabels.Style.LABEL, nameX, y + (latestPub == null ? ComposerLayout.ROW / 2 : UiTokens.SECTION), ComposerLayout.nameWidth(listWidth, false), ink, false);
            if (latestPub != null) {
                int previewMaxW = ComposerLayout.nameWidth(listWidth, false);
                String preview = LegacyRuns.plain(ChatMessageStore.singleLine(com.niuqu.e33chat.image.BracketCodec.preview(latestPub.content().getString(), net.minecraft.network.chat.Component.translatable("e33chat.image.placeholder").getString())));
                UiLabel.draw(g, preview, DesktopLabels.Style.META, nameX, y + ComposerLayout.PREVIEW_CENTER, previewMaxW, muted, false);
            }
            y += ITEM_H + ComposerLayout.ROW_GAP;
        }
        y = rows.top();

        int newMaxScroll = 0;
        if (mc.player != null && mc.player.connection != null) {
            int startY = y;
            int visibleBottom = screenH;
            int totalH = rows.height();
            if (visibleBottom <= startY) return 0;
            if (totalH == 0) {

                String noPlayers = Component.translatable(rows.contacts() ? "e33chat.sidebar.no_players" : "e33chat.sidebar.end").getString();
                UiLabel.draw(g, noPlayers, DesktopLabels.Style.META, sbx + UiTokens.SM, startY + UiTokens.XL + UiTokens.HAIRLINE, sbw - UiTokens.LG, muted, false);
            } else {
                newMaxScroll = Math.max(0, totalH - (visibleBottom - startY));
                // Clamp so a shrinking player list can't leave the view scrolled
                // into empty space until the next scroll input (parity with NeoForge)
                int clampedOffset = Math.min(scrollOffset, newMaxScroll);

                // Scissors are in screen space; the rail, slide and zoom are in the pose.
                var pose = g.pose().last().pose();
                var clip = ComposerLayout.listClip(listWidth, startY, visibleBottom, pose.m00(), pose.m11(), pose.m30(), pose.m31());
                g.enableScissor(clip.x(), clip.y(), clip.x() + clip.w(), clip.y() + clip.h());
                int scrollY = startY - clampedOffset;
                for (String name : rows.names()) {
                    if (scrollY + ITEM_H > startY && scrollY < visibleBottom) {
                        boolean sel = name.equals(whisperPartner);
                        boolean hoverRow = mouseY >= startY && mouseY < visibleBottom && mouseX >= 0 && mouseX < listWidth
                            && mouseY >= scrollY && mouseY < scrollY + ITEM_H;
                        RoundRectRenderer.flatCard(g, sbx, scrollY, sbx+sbw, scrollY+ITEM_H, UiTokens.SURFACE_RADIUS,
                                feedback.conversation(c, "player:" + name, sel, hoverRow, alpha));

                        ResourceLocation skin = SkinResolver.getSkin(rows.skins().get(name), name);
                        drawPlayerHead(g, skin, ComposerLayout.HEAD_X, scrollY + (ComposerLayout.ROW - ComposerLayout.HEAD) / 2,
                                ComposerLayout.HEAD, ComposerLayout.HEAD, alpha);

                        boolean unread = ChatMessageStore.hasUnreadWhisper(name);
                        int maxNameW = ComposerLayout.nameWidth(listWidth, unread);
                        ChatMessageStore.ChatMessage latest = rows.contacts() ? null : ChatMessageStore.getLatestWhisperWith(name);
                        UiLabel.draw(g, name, DesktopLabels.Style.LABEL, nameX, scrollY + (latest == null ? ComposerLayout.ROW / 2 : UiTokens.SECTION), maxNameW, ink, false);
                        if (latest != null) {
                            String preview = LegacyRuns.plain(ChatMessageStore.singleLine(com.niuqu.e33chat.image.BracketCodec.preview(latest.content().getString(), net.minecraft.network.chat.Component.translatable("e33chat.image.placeholder").getString())));
                            UiLabel.draw(g, preview, DesktopLabels.Style.META, nameX, scrollY + ComposerLayout.PREVIEW_CENTER, maxNameW, muted, false);
                        }

                        if (unread) {
                            int tipX = ComposerLayout.statusX(listWidth);
                            int tipY = scrollY + (ComposerLayout.ROW - ComposerLayout.STATUS) / 2;
                            drawIcon(g, privateTipIcon, tipX, tipY, ComposerLayout.STATUS, alpha);
                        }
                    }
                    scrollY += ITEM_H + ComposerLayout.ROW_GAP;
                }
                if (!rows.contacts()) {
                    UiLabel.centered(g, Component.translatable(rows.world() || !rows.names().isEmpty() ? "e33chat.sidebar.end" : "e33chat.sidebar.no_chats").getString(),
                            sbx + sbw / 2, scrollY + 10, sbw, muted);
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
