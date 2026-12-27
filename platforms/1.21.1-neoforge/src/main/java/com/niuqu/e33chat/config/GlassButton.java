package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.UiTokens;

import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import java.util.function.Supplier;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Retain vanilla focus, narration and activation with a flat EC face. */
public final class GlassButton extends Button {
    private final UiFeedback.Track position = new UiFeedback.Track();
    private boolean initialized;
    private final UiFeedback.Track hover = new UiFeedback.Track();

    private final Supplier<ChatBubbleTheme.Colors> colors;

    public GlassButton(Component label, OnPress action, int x, int y, int width, int height) {
        this(null, label, action, x, y, width, height);
    }

    GlassButton(Supplier<ChatBubbleTheme.Colors> colors, Component label, OnPress action, int x, int y, int width, int height) {
        super(x, y, width, height, label, button -> {
            ((GlassButton) button).hover.press(net.minecraft.Util.getMillis());
            action.onPress(button);
        }, DEFAULT_NARRATION);
        this.colors = colors;
    }

    private ChatBubbleTheme swatch;
    GlassButton swatch(ChatBubbleTheme preset) {
        swatch = preset;
        return this;
    }

    @Override public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = active && (isHovered() || isFocused());
        float level = hover.sample(UiFeedback.Family.ACTION, hot, false, net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        boolean on = getMessage() == net.minecraft.network.chat.CommonComponents.OPTION_ON;
        if (on || getMessage() == net.minecraft.network.chat.CommonComponents.OPTION_OFF) {
            var palette = colors == null ? ChatBubbleConfig.THEME.get().colors() : colors.get();
            float t = position.sample(UiFeedback.Family.ACTION, on, false, net.minecraft.Util.getMillis(), initialized && com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
            initialized = true;
            int radius = UiTokens.SWITCH_H / 2, cy = y+h/2;
            int center = x + radius + Math.round((w-2*radius)*t);
            int off = UiFeedback.tint(palette.field(level), palette.textPrimary(), .33f);
            int track = UiFeedback.tint(off, ChatBubbleTheme.ACCENT, t);
            RoundRectRenderer.fill(g, x, cy-radius, x+w, cy+radius, radius, UiFeedback.tint(track, palette.textPrimary(), level*.16f));
            int knob = radius-2;
            RoundRectRenderer.fill(g, center-knob, cy-knob, center+knob, cy+knob, knob, 0xffffffff);
            return;
        }
        if (colors != null) {
            var c = colors.get();
            if (swatch != null) {
                boolean selected = c == swatch.colors();
                RoundRectRenderer.fill(g, x, y, x+w, y+h, UiFeedback.Family.ACTION.radius, selected ? UiFeedback.tint(c.configSection(), c.textPrimary(), .24f * level) : UiFeedback.tint(c.divider(), c.textPrimary(), level));
                int inset = selected ? 2 : 1;
                RoundRectRenderer.fill(g, x+inset, y+inset, x+w-inset, y+h-inset, UiTokens.CONTROL_RADIUS, swatch.colors().panelBg() | 0xff000000);
                if (w >= 31) UiLabel.centered(g, getMessage().getString(), x+w/2, y+h/2, w-UiTokens.SM, swatch.colors().textPrimary());
                else if (selected) RoundRectRenderer.fill(g, x+w/2-2, y+UiTokens.LG, x+w/2+2, y+UiTokens.XL, UiTokens.DOT_RADIUS, swatch.colors().textPrimary());
                return;
            }
            RoundRectRenderer.control(g, x, y, x+w, y+h, UiFeedback.Family.ACTION.radius,
                c.action(level, getMessage() == net.minecraft.network.chat.CommonComponents.OPTION_ON));
            UiLabel.centered(g, getMessage().getString(), x+w/2, y+h/2, w-UiTokens.MD,
                active ? c.textPrimary() : c.textMuted());
            return;
        }
        RoundRectRenderer.control(g, x, y, x+w, y+h, UiFeedback.Family.ACTION.radius, ChatBubbleConfig.THEME.get().colors().action(level, getMessage() == net.minecraft.network.chat.CommonComponents.OPTION_ON));
        int ink = active ? ChatBubbleConfig.THEME.get().colors().textPrimary() : ChatBubbleConfig.THEME.get().colors().textMuted();
        String icon = switch (getMessage().getString()) {
            case "✕" -> "close";
            case "+" -> "plus";
            default -> null;
        };
        if (icon != null) {
            int cx = x+w/2, cy = y+h/2;
            RoundRectRenderer.fill(g, cx-UiTokens.MD, cy-UiTokens.MD, cx+UiTokens.MD, cy+UiTokens.MD,
                    -com.niuqu.e33chat.render.SvgIcons.id(icon), ink);
        } else {
            UiLabel.centered(g, getMessage().getString(), x+w/2, y+h/2, w-UiTokens.SM, ink);
        }
    }
}
