package com.niuqu.e33chat.render;

import com.niuqu.e33chat.render.ComposerLayout.Box;
import java.lang.reflect.Field;
import java.util.List;

/** Quark registers a draw-time click handler, not a Screen widget. */
final class QuarkEmotes {
    private static final String CLIENT = "org.violetmoon.quark.content.tweaks.module.EmotesModule$Client";
    private Field toggle, buttons, visible, x, y, width, height;
    private boolean unavailable;

    record Placement(int dx, int dy, Box anchor, List<Box> items) {
        boolean contains(double mx, double my) {
            if (anchor.contains(mx - dx, my - dy)) return true;
            for (Box item : items) if (item.contains(mx - dx, my - dy)) return true;
            return false;
        }
    }

    static Placement place(ComposerLayout layout, Box anchor, List<Box> items) {
        return place(layout, anchor, items, true);
    }

    static Placement place(ComposerLayout layout, Box anchor, List<Box> items, boolean expanded) {
        Box emoji = layout.tool(ComposerLayout.Tool.EMOJI);
        Box field = layout.field();
        int left = emoji.x() + emoji.w() + ComposerLayout.GAP;
        int top = emoji.y() + (emoji.h() - anchor.h()) / 2;
        if (left + anchor.w() > field.x() + field.w()) {
            left = field.x() + field.w() - anchor.w();
            top = emoji.y() - ComposerLayout.GAP - anchor.h();
        }
        // With subtitles on Quark expands downwards. Keep the last row above the editor.
        int bottom = anchor.y() + anchor.h();
        for (Box item : items) bottom = Math.max(bottom, item.y() + item.h());
        return new Placement(left - anchor.x(), top + anchor.h() - bottom, anchor, expanded ? items : List.of());
    }

    Placement locate(Object renderer, ComposerLayout layout) {
        Class<?> type = renderer.getClass();
        if (unavailable || !type.getName().startsWith(CLIENT + "$$Lambda")) return null;
        try {
            if (toggle == null) {
                Class<?> client = Class.forName(CLIENT, false, type.getClassLoader());
                toggle = field(client, "emoteToggleButton");
                buttons = field(client, "emoteButtons");
                visible = field(client, "emotesVisible");
                Class<?> button = toggle.getType();
                x = field(button, "x");
                y = field(button, "y");
                width = field(button, "width");
                height = field(button, "height");
            }
            Object button = toggle.get(null);
            if (button == null) return null;
            List<Box> items = List.of();
            if (buttons.get(null) instanceof List<?> active) {
                items = new java.util.ArrayList<>(active.size());
                for (Object item : active) items.add(bounds(item));
            }
            return place(layout, bounds(button), items, visible.getBoolean(null));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            unavailable = true;
            com.mojang.logging.LogUtils.getLogger().warn("Using Quark's original emote position", ex);
            return null;
        }
    }

    private Box bounds(Object button) throws IllegalAccessException {
        return new Box(x.getInt(button), y.getInt(button), width.getInt(button), height.getInt(button));
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                Field field = owner.getDeclaredField(name);
                if (!field.trySetAccessible()) throw new IllegalAccessException(name);
                return field;
            } catch (NoSuchFieldException missing) {
                // Some Quark versions inherit the button bounds.
            }
        }
        throw new NoSuchFieldException(name);
    }
}
