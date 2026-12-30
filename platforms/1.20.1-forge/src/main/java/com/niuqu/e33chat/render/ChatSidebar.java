package com.niuqu.e33chat.render;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.DesktopLabels;
import com.niuqu.e33chat.render.ChatBubbleScreen;

import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.image.BracketCodec;
import com.niuqu.e33chat.ui.PlayerProfileScreen;
import net.minecraft.client.gui.screens.Screen;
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
                              String whisperPartner,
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
            drawChatIcon(g, ComposerLayout.HEAD_X, y + UiTokens.MD, ComposerLayout.HEAD, c.textPrimary(), alpha);
            String publicLabel = Component.translatable("e33chat.sidebar.public").getString();
            ChatMessageStore.ChatMessage latestPub = ChatMessageStore.getLatestPublicMessage();
            cardTitle(g, publicLabel, latestPub, listWidth, y, ink, muted);
            if (latestPub != null) {
                int previewMaxW = ComposerLayout.nameWidth(listWidth, false);
                String preview = preview(latestPub);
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

                drawNoPlayers(g, listWidth, startY, visibleBottom, muted);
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
                                ComposerLayout.HEAD, ComposerLayout.HEAD + 2 * UiTokens.AVATAR_OUTSET, alpha);

                        var latest = ChatMessageStore.getLatestWhisperWith(name);
                        cardTitle(g, name, latest, listWidth, scrollY, ink, muted);
                        int count = ChatMessageStore.unreadWhispers(name);
                        int center = scrollY + ComposerLayout.PREVIEW_CENTER;
                        int previewWidth = ComposerLayout.nameWidth(listWidth, false);
                        if (count > 0) {
                            String badge = count > 99 ? "99+" : Integer.toString(count);
                            int h = UiTokens.XL;
                            int w = Math.max(h, UiLabel.labelWidth(badge, DesktopLabels.Style.STRONG) + UiTokens.SM);
                            int right = listWidth - ComposerLayout.HEAD_X;
                            RoundRectRenderer.circular(g, right-w, center-h/2, right, center+h/2, h/2f,
                                    ChatBubbleTheme.alphaBlend(0xffe33843, Math.round(255 * alpha)));
                            UiLabel.centered(g, badge, DesktopLabels.Style.STRONG, right-w/2, center, w,
                                    ChatBubbleTheme.alphaBlend(0xffffffff, Math.round(255 * alpha)));
                            previewWidth -= w + UiTokens.SM;
                        }
                        if (latest != null) {
                            String preview = preview(latest, rows.contacts());
                            UiLabel.draw(g, preview, DesktopLabels.Style.META, nameX, center, previewWidth, muted, false);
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

    public static void drawChatIcon(GuiGraphics g, int x, int y, int size, int color, float alpha) {
        RoundRectRenderer.inset(g, x, y, x + size, y + size, -SvgIcons.id("chat_icon"),
                ChatBubbleTheme.fade(color, alpha));
    }

    public static void drawNoPlayers(GuiGraphics g, int width, int top, int bottom, int muted) {
        int center = (top + bottom) / 2;
        int size = Math.min(ComposerLayout.HEAD, bottom - top - UiTokens.SM - UiTokens.XL);
        if (size > 0) {
            int x = (width - size) / 2;
            int y = center - (size + UiTokens.SM + UiTokens.XL) / 2;
            RoundRectRenderer.inset(g, x, y, x + size, y + size, -SvgIcons.id("no_online"), muted);
            center = y + size + UiTokens.SM + UiTokens.XL / 2;
        }
        UiLabel.centered(g, Component.translatable("e33chat.sidebar.no_players").getString(),
                width / 2, center, width - 2 * UiFeedback.INSET, muted);
    }

    public static String preview(ChatMessageStore.ChatMessage message) {
        return preview(message, false);
    }

    public static String preview(ChatMessageStore.ChatMessage message, boolean contact) {
        String body = BracketCodec.preview(message.content().getString(),
                Component.translatable("e33chat.image.placeholder").getString());
        if (contact) return LegacyRuns.plain(ChatMessageStore.singleLine(body));
        return previewText(message.isSystem(), message.rawPlayerName(),
                message.senderName() == null ? "" : message.senderName().getString(), body);
    }

    static String previewText(boolean system, String player, String display, String body) {
        String text = LegacyRuns.plain(ChatMessageStore.singleLine(body));
        if (system) return text;
        String name = player == null || player.isBlank() ? display : player;
        name = LegacyRuns.plain(ChatMessageStore.singleLine(name)).strip();
        return name.isEmpty() ? text : name + ": " + text;
    }

    // Coordinates are relative to the sliding sidebar, including its navigation rail.
    static String avatarAt(SidebarRows rows, double x, double y, int scroll, String self) {
        if (new ComposerLayout.Box(6, ComposerLayout.HEADER_CENTER - UiTokens.LG, 16, 16).contains(x, y)) return self;
        double headX = x - ComposerLayout.RAIL - ComposerLayout.HEAD_X;
        if (headX < 0 || headX >= ComposerLayout.HEAD) return null;
        String name = rows.hit(y, scroll);
        if (name == null) return null;
        double headY = (y - rows.top() + scroll) % SidebarRows.STEP - (ComposerLayout.ROW - ComposerLayout.HEAD) / 2;
        return headY >= 0 && headY < ComposerLayout.HEAD ? name : null;
    }

    public static boolean openProfileAt(Screen parent, SidebarRows rows, double x, double y, int scroll) {
        var client = Minecraft.getInstance();
        if (client.player == null) return false;
        String name = avatarAt(rows, x, y, scroll, client.player.getName().getString());
        if (name == null) return false;
        client.setScreen(new PlayerProfileScreen(parent, name));
        return true;
    }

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

    private static void cardTitle(GuiGraphics g, String name, ChatMessageStore.ChatMessage latest,
                                  int width, int y, int ink, int muted) {
        int available = ComposerLayout.nameWidth(width, false);
        int center = y + (latest == null ? ComposerLayout.ROW / 2 : UiTokens.SECTION);
        if (latest != null) {
            String clock = com.niuqu.e33chat.render.ChatClock.cardTime(latest.time(), ChatBubbleConfig.TWELVE_HOUR.get());
            int timeWidth = UiLabel.labelWidth(clock, DesktopLabels.Style.META);
            UiLabel.draw(g, clock, DesktopLabels.Style.META, width - ComposerLayout.HEAD_X, center, timeWidth, muted, true);
            available -= timeWidth + UiTokens.SM;
        }
        UiLabel.draw(g, name, DesktopLabels.Style.CARD_NAME, ComposerLayout.NAME_OFFSET, center, available, ink, false);
    }
}
