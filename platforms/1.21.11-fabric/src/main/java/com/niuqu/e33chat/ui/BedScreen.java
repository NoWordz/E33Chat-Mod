package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.ChatBubbleScreen;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.text.Text;

public class BedScreen extends com.niuqu.e33chat.render.EcScreen {

    private static Screen screenBeforeSleep;

    public BedScreen() {
        super(Text.translatable("multiplayer.stopSleeping"));
    }

    public static void setScreenBeforeSleep(Screen screen) {
        screenBeforeSleep = screen;
    }

    @Override
    protected void layoutScreen() {
        addDrawableChild(new com.niuqu.e33chat.config.GlassButton(Text.translatable("multiplayer.stopSleeping"), b -> sendWakeUp(), width / 2 - 100, height - 2 * UiFeedback.MENU_ROW, 200, UiFeedback.MENU_ROW));
    }

    @Override
    public void renderBackground(DrawContext g, int mouseX, int mouseY, float delta) {
    }

    @Override
    protected void renderContent(DrawContext g, int x, int y, float tick) {
        renderWidgets(g, x, y, tick);
    }

    @Override
    public void tick() {
        if (client == null || client.player == null || !client.player.isSleeping()) {
            client.setScreen(null);
            if (screenBeforeSleep instanceof ChatBubbleScreen) {
                client.setScreen(screenBeforeSleep);
            }
            screenBeforeSleep = null;
        }
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        int keyCode = input.key(), scanCode = input.scancode(), modifiers = input.modifiers();
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            sendWakeUp();
            return true;
        }
        if (client.options.chatKey.matchesKey(input)) {
            client.setScreen(new ChatBubbleScreen(""));
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void sendWakeUp() {
        if (client != null && client.player != null) {
            client.player.networkHandler.sendPacket(
                new ClientCommandC2SPacket(client.player, ClientCommandC2SPacket.Mode.STOP_SLEEPING));
        }
    }
}
