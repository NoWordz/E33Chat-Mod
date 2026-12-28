package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.UiTokens;

import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import java.util.function.Supplier;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.DesktopLabels;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

final class GlassField extends DesktopField {
    private final UiFeedback.Track hover = new UiFeedback.Track();
    private final Supplier<ChatBubbleTheme.Colors> colors;

    GlassField(Font font, int x, int y, int w, int h, Component label) {
        this(null, font, x, y, w, h, label);
    }

    GlassField(Supplier<ChatBubbleTheme.Colors> colors, Font font, int x, int y, int w, int h, Component label) {
        super(font, x+UiTokens.SM, y, w-UiTokens.LG, h, label);
        this.colors = colors;
        setBordered(false);
    }

    private String hint;
    GlassField hint(String text) {
        hint = text;
        return this;
    }

    @Override public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        int x = getX()-UiTokens.SM, y = getY(), end = getX()+getWidth()+UiTokens.SM;
        var c = colors == null ? ChatBubbleConfig.THEME.get().colors() : colors.get();
        setTextColor(c.textPrimary());
        float level = hover.sample(UiFeedback.Family.FIELD, isHovered(), isFocused(), net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        int radius = UiFeedback.Family.FIELD.radius;
        RoundRectRenderer.card(g, x, y, end, y+getHeight(), radius,
                isFocused() ? c.focusRing() : UiFeedback.tint(c.divider(), c.focusRing(), level));
        RoundRectRenderer.fill(g, x+UiTokens.HAIRLINE, y+UiTokens.HAIRLINE, end-UiTokens.HAIRLINE, y+getHeight()-UiTokens.HAIRLINE, radius-1, c.field(level));
        if (hint != null && !isFocused() && getValue().isEmpty()) {
            UiLabel.draw(g, hint, DesktopLabels.Style.META, getX(), y + getHeight()/2, getWidth(), c.textMuted(), false);
        } else {
            paintLine(g, mx, my, delta, y + getHeight()/2, c);
        }
    }
}
