package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.ControlPaint;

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
        super(font, x+ControlPaint.TEXT_PAD, y, w-2*ControlPaint.TEXT_PAD, ControlPaint.FIELD, label);
        this.colors = colors;
        setDrawsBackground(false);
    }

    private String hint;
    GlassField hint(String text) {
        hint = text;
        return this;
    }

    @Override public void renderWidget(DrawContext g, int mx, int my, float delta) {
        int x = getX()-ControlPaint.TEXT_PAD, y = getY(), end = getX()+getWidth()+ControlPaint.TEXT_PAD;
        var c = colors == null ? ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors() : colors.get();
        setEditableColor(c.textPrimary());
        float level = hover.sample(UiFeedback.Family.FIELD, isHovered(), isFocused(), net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        RoundRectRenderer.field(g, x, y, end-x, getHeight(), c, level, 1f);
        if (hint != null && !isFocused() && getText().isEmpty()) {
            UiLabel.draw(g, hint, DesktopLabels.Style.LABEL, getX(), y + getHeight()/2, getWidth(), c.textMuted(), false);
        } else {
            paintLine(g, mx, my, delta, y + getHeight()/2, c);
        }
    }
}
