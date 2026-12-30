package com.niuqu.e33chat.render;

import com.niuqu.e33chat.image.BracketCodec;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.ui.PlayerProfileScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public final class ChatSidebar {
    private ChatSidebar() {}

    public static void drawChatIcon(DrawContext g, int x, int y, int size, int color, float alpha) {
        RoundRectRenderer.inset(g, x, y, x + size, y + size, -SvgIcons.id("chat_icon"),
                ChatBubbleTheme.fade(color, alpha));
    }

    public static void drawNoPlayers(DrawContext g, int width, int top, int bottom, int muted) {
        int center = (top + bottom) / 2;
        int size = Math.min(ComposerLayout.HEAD, bottom - top - UiTokens.SM - UiTokens.XL);
        if (size > 0) {
            int x = (width - size) / 2;
            int y = center - (size + UiTokens.SM + UiTokens.XL) / 2;
            RoundRectRenderer.inset(g, x, y, x + size, y + size, -SvgIcons.id("no_online"), muted);
            center = y + size + UiTokens.SM + UiTokens.XL / 2;
        }
        UiLabel.centered(g, Text.translatable("e33chat.sidebar.no_players").getString(),
                width / 2, center, width - 2 * UiFeedback.INSET, muted);
    }

    public static String preview(ChatMessageStore.ChatMessage message) {
        return preview(message, false);
    }

    public static String preview(ChatMessageStore.ChatMessage message, boolean contact) {
        String body = BracketCodec.preview(message.content().getString(),
                Text.translatable("e33chat.image.placeholder").getString());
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
        var client = MinecraftClient.getInstance();
        if (client.player == null) return false;
        String name = avatarAt(rows, x, y, scroll, client.player.getName().getString());
        if (name == null) return false;
        client.setScreen(new PlayerProfileScreen(parent, name));
        return true;
    }
}
