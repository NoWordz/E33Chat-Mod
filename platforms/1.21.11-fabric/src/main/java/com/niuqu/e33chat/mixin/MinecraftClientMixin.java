package com.niuqu.e33chat.mixin;

import com.niuqu.e33chat.ui.BedScreen;
import com.niuqu.e33chat.ChatBubbleClientSetup;
import com.niuqu.e33chat.ChatBubbleScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SleepingChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void onSetScreen(Screen screen, CallbackInfo ci) {
        var cfg = ChatBubbleClientSetup.config();
        if (cfg == null || !cfg.enabled()) return;

        if (screen instanceof SleepingChatScreen) {
            ci.cancel();
            BedScreen.setScreenBeforeSleep(MinecraftClient.getInstance().currentScreen);
            MinecraftClient.getInstance().setScreen(new BedScreen());
        }
    }

    @Inject(method = "openChatScreen", at = @At("HEAD"), cancellable = true)
    private void e33chat$openChatScreen(net.minecraft.client.gui.hud.ChatHud.ChatMethod method, CallbackInfo ci) {
        var cfg = ChatBubbleClientSetup.config();
        if (cfg == null || !cfg.enabled()) return;
        var client = (MinecraftClient)(Object)this;
        client.inGameHud.getChatHud().setClientScreen(method, (text, draft) -> new ChatBubbleScreen(text));
        ci.cancel();
    }
}
