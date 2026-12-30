package com.niuqu.e33chat.mixin;

import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.ChatBubbleScreen;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftClientMixin {
    // Other mods open their own ChatScreen subclasses directly through setScreen.
    @Inject(method = "openChatScreen", at = @At("HEAD"), cancellable = true)
    private void e33chat$openChatScreen(String text, CallbackInfo ci) {
        if (!ChatBubbleConfig.ENABLED.get()) return;
        ((Minecraft) (Object) this).setScreen(new ChatBubbleScreen(text));
        ci.cancel();
    }
}
