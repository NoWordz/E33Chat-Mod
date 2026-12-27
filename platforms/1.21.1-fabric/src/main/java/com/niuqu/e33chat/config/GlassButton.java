package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.UiTokens;

import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import java.util.function.Supplier;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Retain vanilla focus, narration and activation with a flat EC face. */
public final class GlassButton extends ButtonWidget {
    private final UiFeedback.Track position = new UiFeedback.Track();
    private boolean initialized;
    private final UiFeedback.Track hover = new UiFeedback.Track();

    private final Supplier<ChatBubbleTheme.Colors> colors;

    public GlassButton(Text label, PressAction action, int x, int y, int width, int height) {
        this(null, label, action, x, y, width, height);
    }

    GlassButton(Supplier<ChatBubbleTheme.Colors> colors, Text label, PressAction action, int x, int y, int width, int height) {
        super(x, y, width, height, label, button -> {
            ((GlassButton) button).hover.press(net.minecraft.util.Util.getMeasuringTimeMs());
            action.onPress(button);
        }, DEFAULT_NARRATION_SUPPLIER);
        this.colors = colors;
    }

    private ChatBubbleTheme swatch;
    GlassButton swatch(ChatBubbleTheme preset) {
        swatch = preset;
        return this;
    }

    @Override public void renderWidget(DrawContext g, int mx, int my, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = active && (isHovered() || isFocused());
        float level = hover.sample(UiFeedback.Family.ACTION, hot, false, net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        boolean on = getMessage() == net.minecraft.screen.ScreenTexts.ON;
        if (on || getMessage() == net.minecraft.screen.ScreenTexts.OFF) {
            var palette = colors == null ? ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors() : colors.get();
            float t = position.sample(UiFeedback.Family.ACTION, on, false, net.minecraft.util.Util.getMeasuringTimeMs(), initialized && com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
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
                c.action(level, getMessage() == net.minecraft.screen.ScreenTexts.ON));
            UiLabel.centered(g, getMessage().getString(), x+w/2, y+h/2, w-UiTokens.MD,
                active ? c.textPrimary() : c.textMuted());
            return;
        }
        RoundRectRenderer.control(g, x, y, x+w, y+h, UiFeedback.Family.ACTION.radius, ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors().action(level, getMessage() == net.minecraft.screen.ScreenTexts.ON));
        int ink = active ? ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors().textPrimary() : ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors().textMuted();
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
