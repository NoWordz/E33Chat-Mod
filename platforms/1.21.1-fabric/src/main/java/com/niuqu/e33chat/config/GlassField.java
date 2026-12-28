package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.UiTokens;

import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import java.util.function.Supplier;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.DesktopLabels;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

final class GlassField extends DesktopField {
    private final UiFeedback.Track hover = new UiFeedback.Track();
    private final Supplier<ChatBubbleTheme.Colors> colors;

    GlassField(TextRenderer font, int x, int y, int w, int h, Text label) {
        this(null, font, x, y, w, h, label);
    }

    GlassField(Supplier<ChatBubbleTheme.Colors> colors, TextRenderer font, int x, int y, int w, int h, Text label) {
        super(font, x+UiTokens.SM, y, w-UiTokens.LG, h, label);
        this.colors = colors;
        setDrawsBackground(false);
    }

    private String hint;
    GlassField hint(String text) {
        hint = text;
        return this;
    }

    @Override public void renderWidget(DrawContext g, int mx, int my, float delta) {
        int x = getX()-UiTokens.SM, y = getY(), end = getX()+getWidth()+UiTokens.SM;
        var c = colors == null ? ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors() : colors.get();
        setEditableColor(c.textPrimary());
        float level = hover.sample(UiFeedback.Family.FIELD, isHovered(), isFocused(), net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int radius = UiFeedback.Family.FIELD.radius;
        RoundRectRenderer.card(g, x, y, end, y+getHeight(), radius,
                isFocused() ? c.focusRing() : UiFeedback.tint(c.divider(), c.focusRing(), level));
        RoundRectRenderer.fill(g, x+UiTokens.HAIRLINE, y+UiTokens.HAIRLINE, end-UiTokens.HAIRLINE, y+getHeight()-UiTokens.HAIRLINE, radius-1, c.field(level));
        if (hint != null && !isFocused() && getText().isEmpty()) {
            UiLabel.draw(g, hint, DesktopLabels.Style.META, getX(), y + getHeight()/2, getWidth(), c.textMuted(), false);
        } else {
            paintLine(g, mx, my, delta, y + getHeight()/2, c);
        }
    }
}
