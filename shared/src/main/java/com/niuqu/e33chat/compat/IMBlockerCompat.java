package com.niuqu.e33chat.compat;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import org.slf4j.Logger;

/**
 * Bridge to reserveword's IMBlocker mod. IMBlocker normally listens to vanilla
 * ChatScreen.onChatFieldUpdate to flip the IME to English while typing a
 * command, but e33chat replaces the chat field's change listener with its own
 * onInputEdited, so that injection never fires.
 *
 * This class mirrors the same hook by reflection: it calls
 * MinecraftTextFieldWidget#setPreferredEnglishState(boolean) on the chat field
 * whenever the text changes. Nothing here compiles against IMBlocker classes —
 * when the mod is absent the lookup fails and this becomes a no-op.
 */
public final class IMBlockerCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean resolved = false;
    private static boolean available = false;
    private static Method setPreferredEnglishState, bounds, caret, pointX, scale;
    private static Class<?> widget;

    private IMBlockerCompat() {}

    private static void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            try {
                widget = Class.forName("io.github.reserveword.imblocker.common.gui.mc.MinecraftTextFieldWidget");
            } catch (ClassNotFoundException older) {
                widget = Class.forName("io.github.reserveword.imblocker.common.gui.MinecraftTextFieldWidget");
            }
            Class<?> iface = widget;
            setPreferredEnglishState = iface.getMethod("setPreferredEnglishState", boolean.class);
            bounds = iface.getMethod("imblocker$onBoundsChanged");
            caret = iface.getMethod("getCaretPos");
            scale = iface.getMethod("getGuiScale");
            pointX = caret.getReturnType().getMethod("x");
            available = true;
        } catch (Throwable t) {
            // IMBlocker is not installed — degrade to no-op
            LOGGER.debug("[e33chat] IMBlocker not present, IME state sync disabled: {}", t.toString());
        }
    }

    public static boolean active(Object field) {
        resolve();
        return available && widget.isInstance(field);
    }

    public static void boundsChanged(Object field) {
        try {
            bounds.invoke(field);
        } catch (ReflectiveOperationException failure) {
            LOGGER.debug("[e33chat] Cannot refresh IMBlocker bounds", failure);
        }
    }

    public static final class Caret {
        private Object editor;
        private String text;
        private int cursor, width, advance;
        private double pixels;

        // IMBlocker adds its own vanilla text advance to the widget's screen position.
        public int left(Object field, int x, float pose, double density, String value, int index, int size) {
            if (field != editor || text != value || index != cursor || width != size || pixels != density / pose) {
                try {
                    double gui = ((Number)scale.invoke(field)).doubleValue();
                    advance = (int)Math.round(((Number)pointX.invoke(caret.invoke(field))).doubleValue() / gui);
                    editor = field;
                    text = value;
                    cursor = index;
                    width = size;
                    pixels = density / pose;
                } catch (ReflectiveOperationException failure) {
                    LOGGER.debug("[e33chat] Cannot query IMBlocker caret", failure);
                    advance = 0;
                }
            }
            return Math.round(x * pose) - advance;
        }
    }

    /**
     * Asks IMBlocker (if installed) to set the IME conversion state of the
     * chat field: English while typing a command, native otherwise. No-op when
     * IMBlocker is absent or the call fails.
     */
    public static void setCommandMode(Object textField, boolean command) {
        resolve();
        if (setPreferredEnglishState == null || !widget.isInstance(textField)) return;
        try {
            setPreferredEnglishState.invoke(textField, command);
        } catch (Throwable t) {
            LOGGER.debug("[e33chat] IMBlocker sync failed: {}", t.toString());
        }
    }
}
