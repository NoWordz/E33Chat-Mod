package com.niuqu.e33chat.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;

import java.io.File;
import org.lwjgl.glfw.GLFW;

public final class NativeFileDialog {
    private static boolean open;

    private static long suspendedWindow;

    private NativeFileDialog() {}

    /** GLFW minimizes exclusive fullscreen on focus loss. Restore the original setting only after focus returns. */
    public static void tick(long window) {
        if (open || suspendedWindow == 0) return;
        if (window != suspendedWindow) {
            suspendedWindow = 0;
        } else if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE) {
            GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_AUTO_ICONIFY, GLFW.GLFW_TRUE);
            suspendedWindow = 0;
        }
    }

    /** Opens a modal image picker; the result (or null on cancel) is delivered on the render thread. */
    public static void pickImage(java.util.function.Consumer<File> callback) {
        if (open) return;
        var mc = MinecraftClient.getInstance();
        var screen = mc.currentScreen;
        long window = mc.getWindow().getHandle();
        long owner = SystemImagePicker.owner(window);
        String title = net.minecraft.text.Text.translatable("e33chat.image.choose").getString();
        open = true;
        KeyBinding.unpressAll();
        // MC keeps thinking the button is held while the dialog grabs input;
        // clear it so release state restores cleanly after the dialog closes
        if (mc.mouse != null) ((com.niuqu.e33chat.mixin.MouseHandlerAccessor) mc.mouse).e33chat$setActiveButton(null);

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
        if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_AUTO_ICONIFY) == GLFW.GLFW_TRUE) {
            GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_AUTO_ICONIFY, GLFW.GLFW_FALSE);
            suspendedWindow = window;
        }
        try {
            t.start();
        } catch (RuntimeException | Error failure) {
            open = false;
            tick(window);
            throw failure;
        }
    }
}
