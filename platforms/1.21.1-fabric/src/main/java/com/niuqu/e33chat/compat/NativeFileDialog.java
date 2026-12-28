package com.niuqu.e33chat.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;

import java.io.File;

public final class NativeFileDialog {
    private static boolean open;

    private NativeFileDialog() {}

    /** Opens a modal image picker; the result (or null on cancel) is delivered on the render thread. */
    public static void pickImage(java.util.function.Consumer<File> callback) {
        if (open) return;
        var mc = MinecraftClient.getInstance();
        var screen = mc.currentScreen;
        long owner = SystemImagePicker.owner(mc.getWindow().getHandle());
        String title = net.minecraft.text.Text.translatable("e33chat.image.choose").getString();
        open = true;
        KeyBinding.unpressAll();
        // MC keeps thinking the button is held while the dialog grabs input;
        // clear it so release state restores cleanly after the dialog closes
        if (mc.mouse != null) ((com.niuqu.e33chat.mixin.MouseHandlerAccessor) mc.mouse).e33chat$setActiveButton(-1);

        Thread t = new Thread(() -> {
            File picked = null;
            try {
                picked = SystemImagePicker.choose(owner, title);
            } catch (RuntimeException | LinkageError e) {
                com.mojang.logging.LogUtils.getLogger().warn("[e33chat] System image dialog failed", e);
            }
            File result = picked;
            mc.execute(() -> {
                open = false;
                if (mc.currentScreen == screen) callback.accept(result);
            });
        }, "e33chat-file-dialog");
        t.setDaemon(true);
        t.start();
    }
}
