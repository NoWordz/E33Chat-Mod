package com.niuqu.e33chat.compat;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.io.File;

public final class NativeFileDialog {
    private static boolean open;

    private NativeFileDialog() {}

    /** Opens a modal image picker; the result (or null on cancel) is delivered on the render thread. */
    public static void pickImage(java.util.function.Consumer<File> callback) {
        if (open) return;
        var mc = Minecraft.getInstance();
        var screen = mc.screen;
        long owner = SystemImagePicker.owner(mc.getWindow().getWindow());
        String title = net.minecraft.network.chat.Component.translatable("e33chat.image.choose").getString();
        open = true;
        KeyMapping.releaseAll();
        // MC keeps thinking the button is held while the dialog grabs input;
        // clear it so release state restores cleanly after the dialog closes
        if (mc.mouseHandler != null) ((com.niuqu.e33chat.mixin.MouseHandlerAccessor) mc.mouseHandler).e33chat$setActiveButton(-1);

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
                if (mc.screen == screen) callback.accept(result);
            });
        }, "e33chat-file-dialog");
        t.setDaemon(true);
        t.start();
    }
}
