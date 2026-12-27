package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.ChatBubbleScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import org.lwjgl.glfw.GLFW;

public class BedScreen extends com.niuqu.e33chat.render.EcScreen {

    public BedScreen() {
        super(Component.translatable("multiplayer.stopSleeping"));
    }

    @Override
    protected void layoutScreen() {
        addRenderableWidget(new com.niuqu.e33chat.config.GlassButton(Component.translatable("multiplayer.stopSleeping"), b -> sendWakeUp(), width / 2 - 100, height - 2 * UiFeedback.MENU_ROW, 200, UiFeedback.MENU_ROW));
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // No blur/dim over the sleeping view — vanilla's in-bed screen doesn't apply it either
    }

    @Override
    protected void renderContent(net.minecraft.client.gui.GuiGraphics g, int x, int y, float tick) {
        renderWidgets(g, x, y, tick);
    }

    @Override
    public void tick() {
        if (minecraft.player == null || !minecraft.player.isSleeping()) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Like vanilla InBedChatScreen: ESC requests wake-up but keeps the screen
        // until the server confirms (tick() closes it once no longer sleeping)
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            sendWakeUp();
            return true;
        }
        if (keyCode == minecraft.options.keyChat.getKey().getValue()) {
            minecraft.setScreen(new ChatBubbleScreen(""));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void sendWakeUp() {
        if (minecraft.player != null) {
            minecraft.player.connection.send(new ServerboundPlayerCommandPacket(
                minecraft.player, ServerboundPlayerCommandPacket.Action.STOP_SLEEPING));
        }
    }
}
