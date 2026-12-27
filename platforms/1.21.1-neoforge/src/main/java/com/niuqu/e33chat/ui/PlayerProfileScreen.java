package com.niuqu.e33chat.ui;

import com.niuqu.e33chat.render.*;

import com.niuqu.e33chat.render.Appearance;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.SkinResolver;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;

import java.util.UUID;

/**
 * 玩家资料卡（2.4.10）：右键头像菜单"查看资料"打开。展示头像（face+hat）、
 * 名称、在线状态、UUID、延迟、游戏模式，带 私聊 / 复制UUID 快捷操作。
 * Esc 或点遮罩返回聊天界面。纯客户端（tab 列表信息），零服务器依赖。
 */
public class PlayerProfileScreen extends EcScreen {

    private static final int PANEL_W = 220;
    private static final int PANEL_H = 196;
    private static final int BTN_H = 20;

    private final Screen parent;
    private final String playerName;

    // Layout (computed in init/relocated on resize)
    private int panelX, panelY;
    private int btnWhisperX, btnCopyX, btnY, btnW;

    public PlayerProfileScreen(Screen parent, String playerName) {
        super(Component.translatable("e33chat.profile.title"));
        this.parent = parent;
        this.playerName = playerName;
    }

    @Override
    protected void layoutScreen() {
        panelX = (width - PANEL_W) / 2;
        panelY = (height - PANEL_H) / 2;
        btnW = (PANEL_W - UiTokens.MARGIN - UiTokens.LG) / 2;
        btnWhisperX = panelX + UiTokens.XL;
        btnCopyX = btnWhisperX + btnW + UiTokens.LG;
        btnY = panelY + PANEL_H - UiTokens.XL - BTN_H;
    }

    private PlayerInfo info() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        PlayerInfo exact = mc.player.connection.getPlayerInfo(playerName);
        if (exact != null) return exact;
        for (PlayerInfo p : mc.player.connection.getOnlinePlayers()) {
            if (p.getProfile().getName().equalsIgnoreCase(playerName)) return p;
        }
        return null;
    }

    @Override
    public void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        ChatBubbleTheme.Colors c = Appearance.snapshot();

        // Panel (SDF 圆角：阴影 + 底色，与气泡同画法)
        RoundRectRenderer.floatingPanel(g, panelX, panelY, PANEL_W, PANEL_H, c.popupBg(), 1f);

        PlayerInfo info = info();
        boolean online = info != null;
        boolean isSelf = Minecraft.getInstance().player != null
            && Minecraft.getInstance().player.getName().getString().equalsIgnoreCase(playerName);
        UUID uuid = online ? info.getProfile().getId() : null;

        // Hero: head (face + hat layer)
        int headS = 40;
        int headX = panelX + (PANEL_W - headS) / 2;
        int headY = panelY + UiTokens.FIELD_INSET;
        ResourceLocation skin = SkinResolver.getSkin(uuid, playerName);
        ColoredTextureRenderer.drawWithAlpha(g, skin,
            headX, headY, headS, headS, 8.0F, 8.0F, 8, 8, 64, 64, 1f);
        ColoredTextureRenderer.drawWithAlpha(g, skin,
            headX - UiTokens.TIGHT, headY - UiTokens.TIGHT, headS + UiTokens.MD, headS + UiTokens.MD, 40.0F, 8.0F, 8, 8, 64, 64, 1f);

        // Name + badge
        String badge = Component.translatable(isSelf ? "e33chat.profile.self"
            : online ? "e33chat.profile.online" : "e33chat.profile.offline").getString();
        int nameY = headY + headS + UiTokens.LG;
        UiLabel.centered(g, playerName, DesktopLabels.Style.HEADING, width/2, nameY+UiTokens.TIGHT, PANEL_W-UiTokens.MARGIN, c.textPrimary());
        UiLabel.centered(g, badge, DesktopLabels.Style.META, width/2, nameY+UiTokens.FRAME, PANEL_W-UiTokens.MARGIN, c.textSecondary());

        int fieldX = panelX + UiTokens.FRAME;
        int fieldY = nameY + UiTokens.MARGIN + UiTokens.MD;
        int lineH = font.lineHeight + UiTokens.SM;
        fieldY = drawField(g, Component.translatable("e33chat.profile.uuid").getString(),
            uuid != null ? uuid.toString() : "—", fieldX, fieldY, lineH, c);
        fieldY = drawField(g, Component.translatable("e33chat.profile.latency").getString(),
            online ? info.getLatency() + " ms" : "—", fieldX, fieldY, lineH, c);
        GameType gt = online ? info.getGameMode() : null;
        drawField(g, Component.translatable("e33chat.profile.gamemode").getString(),
            gt != null ? gt.getName() : "—", fieldX, fieldY, lineH, c);

        // Buttons
        boolean hoverW = over(mouseX, mouseY, btnWhisperX, btnY, btnW, BTN_H);
        boolean hoverC = over(mouseX, mouseY, btnCopyX, btnY, btnW, BTN_H);
        String whisperLabel = Component.translatable("e33chat.context.whisper").getString();
        String copyLabel = Component.translatable("e33chat.profile.copy_uuid").getString();
        action(g, c, "whisper", whisperLabel, btnWhisperX, btnY, btnW, BTN_H, hoverW, true);
        action(g, c, "copy", copyLabel, btnCopyX, btnY, btnW, BTN_H, hoverC, false);
    }

    private int drawField(GuiGraphics g, String label, String value, int x, int y, int lineH,
                          ChatBubbleTheme.Colors c) {
        UiLabel.draw(g, label, DesktopLabels.Style.META, x, y+lineH/2, 56, c.textSecondary(), false);
        UiLabel.draw(g, value, DesktopLabels.Style.META, x+56+UiTokens.SM, y+lineH/2, PANEL_W-2*UiTokens.FRAME-56-UiTokens.SM, c.textPrimary(), false);
        return y + lineH;
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean logicalClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (over(mouseX, mouseY, btnWhisperX, btnY, btnW, BTN_H)) {
                Minecraft mc = Minecraft.getInstance();
                var chat = parent instanceof com.niuqu.e33chat.render.ChatBubbleScreen previous ? previous : new com.niuqu.e33chat.render.ChatBubbleScreen("");
                mc.setScreen(chat);
                chat.openWhisper(playerName);
                return true;
            }
            if (over(mouseX, mouseY, btnCopyX, btnY, btnW, BTN_H)) {
                PlayerInfo info = info();
                String text = info != null ? info.getProfile().getId().toString() : playerName;
                Minecraft.getInstance().keyboardHandler.setClipboard(text);
                return true;
            }
            // Click outside the panel closes (WeChat-style dismiss)
            if (!over(mouseX, mouseY, panelX, panelY, PANEL_W, PANEL_H)) {
                onClose();
                return true;
            }
        }
        return super.logicalClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
