package com.niuqu.e33chat.ui;

import com.niuqu.e33chat.render.*;

import com.niuqu.e33chat.render.Appearance;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.SkinResolver;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;

import java.util.UUID;

/**
 * 玩家资料卡（2.4.10）：右键头像菜单"查看资料"打开。展示头像（face+hat）、
 * 名称、在线状态、UUID、延迟、游戏模式，带 私聊 / 复制UUID 快捷操作。
 * Esc 或点遮罩返回聊天界面。纯客户端（tab 列表信息），零服务器依赖。
 */
public class PlayerProfileScreen extends EcScreen {

    private int panelWidth, panelHeight;
    private static final int BTN_H = 20;

    private final Screen parent;
    private final String playerName;

    // Layout (computed in init/relocated on resize)
    private int panelX, panelY;
    private int btnWhisperX, btnCopyX, btnY, btnW;

    public PlayerProfileScreen(Screen parent, String playerName) {
        super(Text.translatable("e33chat.profile.title"));
        this.parent = parent;
        this.playerName = playerName;
    }

    @Override
    protected void layoutScreen() {
        panelWidth = Math.min(264, width - 2 * UiTokens.SM) & ~1;
        panelHeight = Math.min(176, height - 2 * UiTokens.SM);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        btnW = (panelWidth - UiTokens.MARGIN - UiTokens.LG) / 2;
        btnWhisperX = panelX + UiTokens.XL;
        btnCopyX = btnWhisperX + btnW + UiTokens.LG;
        btnY = panelY + panelHeight - UiTokens.XL - BTN_H;
    }

    private PlayerListEntry info() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return null;
        PlayerListEntry exact = mc.getNetworkHandler().getPlayerListEntry(playerName);
        if (exact != null) return exact;
        for (PlayerListEntry p : mc.getNetworkHandler().getPlayerList()) {
            if (p.getProfile().getName().equalsIgnoreCase(playerName)) return p;
        }
        return null;
    }

    @Override
    public void renderContent(DrawContext g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        ChatBubbleTheme.Colors c = Appearance.snapshot();

        // Panel (SDF 圆角：阴影 + 底色，与气泡同画法)
        RoundRectRenderer.floatingPanel(g, panelX, panelY, panelWidth, panelHeight, c.popupBg(), 1f);

        PlayerListEntry info = info();
        boolean online = info != null;
        boolean isSelf = self();
        UUID uuid = online ? info.getProfile().getId() : null;

        // Hero: head (face + hat layer)
        int headS = Math.max(12, panelHeight - 136);
        int headX = panelX + (panelWidth - headS) / 2;
        int headY = panelY + UiTokens.XL + UiTokens.TIGHT;
        Identifier skin = SkinResolver.getSkin(uuid, playerName);
        ColoredTextureRenderer.drawWithAlpha(g, skin,
            headX, headY, headS, headS, 8.0F, 8.0F, 8, 8, 64, 64, 1f);
        ColoredTextureRenderer.drawWithAlpha(g, skin,
            headX - UiTokens.TIGHT, headY - UiTokens.TIGHT, headS + UiTokens.MD, headS + UiTokens.MD, 40.0F, 8.0F, 8, 8, 64, 64, 1f);

        // Name + badge
        String badge = Text.translatable(isSelf ? "e33chat.profile.self"
            : online ? "e33chat.profile.online" : "e33chat.profile.offline").getString();
        int nameY = headY + headS + UiTokens.LG;
        UiLabel.centered(g, playerName, DesktopLabels.Style.HEADING, width/2, nameY+UiTokens.TIGHT, panelWidth-UiTokens.MARGIN, c.textPrimary());
        UiLabel.centered(g, badge, DesktopLabels.Style.META, width/2, nameY+UiTokens.FRAME, panelWidth-UiTokens.MARGIN, c.textSecondary());

        int fieldX = panelX + UiTokens.XL;
        int fieldY = nameY + UiTokens.MARGIN + UiTokens.MD;
        int lineH = textRenderer.fontHeight + UiTokens.SM;
        fieldY = drawField(g, Text.translatable("e33chat.profile.uuid").getString(),
            uuid != null ? uuid.toString() : "—", fieldX, fieldY, lineH, c);
        fieldY = drawField(g, Text.translatable("e33chat.profile.latency").getString(),
            online ? info.getLatency() + " ms" : "—", fieldX, fieldY, lineH, c);
        GameMode gt = online ? info.getGameMode() : null;
        drawField(g, Text.translatable("e33chat.profile.gamemode").getString(),
            gt != null ? gt.getName() : "—", fieldX, fieldY, lineH, c);

        // Buttons
        boolean hoverW = over(mouseX, mouseY, btnWhisperX, btnY, btnW, BTN_H);
        boolean hoverC = over(mouseX, mouseY, self() ? btnWhisperX : btnCopyX, btnY, self() ? panelWidth - UiTokens.MARGIN : btnW, BTN_H);
        String whisperLabel = Text.translatable("e33chat.context.whisper").getString();
        String copyLabel = Text.translatable(online ? "e33chat.profile.copy_uuid" : "e33chat.profile.copy_name").getString();
        if (!isSelf) action(g, c, "whisper", whisperLabel, btnWhisperX, btnY, btnW, BTN_H, hoverW, true);
        action(g, c, "copy", copyLabel, isSelf ? btnWhisperX : btnCopyX, btnY, isSelf ? panelWidth - UiTokens.MARGIN : btnW, BTN_H, hoverC, false);
    }

    private int drawField(DrawContext g, String label, String value, int x, int y, int lineH,
                          ChatBubbleTheme.Colors c) {
        UiLabel.draw(g, label, DesktopLabels.Style.META, x, y+lineH/2, 40, c.textSecondary(), false);
        UiLabel.draw(g, value, DesktopLabels.Style.META, x+40+UiTokens.SM, y+lineH/2, panelWidth-2*UiTokens.XL-40-UiTokens.SM, c.textPrimary(), false);
        return y + lineH;
    }

    private boolean self() {
        return MinecraftClient.getInstance().player != null
            && MinecraftClient.getInstance().player.getName().getString().equalsIgnoreCase(playerName);
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean logicalClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (!self() && over(mouseX, mouseY, btnWhisperX, btnY, btnW, BTN_H)) armedAction = "whisper";
            else if (over(mouseX, mouseY, self() ? btnWhisperX : btnCopyX, btnY, self() ? panelWidth - UiTokens.MARGIN : btnW, BTN_H)) armedAction = "copy";
            if (armedAction != null) return true;
            // Click outside the panel closes (WeChat-style dismiss)
            if (!over(mouseX, mouseY, panelX, panelY, panelWidth, panelHeight)) {
                close();
                return true;
            }
        }
        return super.logicalClicked(mouseX, mouseY, button);
    }

    @Override public boolean logicalReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            String target = armedAction;
            armedAction = null;
            if ("whisper".equals(target) && !self() && over(mouseX, mouseY, btnWhisperX, btnY, btnW, BTN_H)) {
                MinecraftClient mc = MinecraftClient.getInstance();
                var chat = parent instanceof com.niuqu.e33chat.ChatBubbleScreen previous ? previous : new com.niuqu.e33chat.ChatBubbleScreen("");
                mc.setScreen(chat);
                chat.openWhisper(playerName);
                return true;
            }
            if ("copy".equals(target) && over(mouseX, mouseY, self() ? btnWhisperX : btnCopyX, btnY, self() ? panelWidth - UiTokens.MARGIN : btnW, BTN_H)) {
                feedback.press("copy", net.minecraft.util.Util.getMeasuringTimeMs());
                PlayerListEntry info = info();
                String text = info != null ? info.getProfile().getId().toString() : playerName;
                MinecraftClient.getInstance().keyboard.setClipboard(text);
                return true;
            }
        }
        return super.logicalReleased(mouseX, mouseY, button);
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
