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

import com.niuqu.e33chat.render.EditorLine;
import com.niuqu.e33chat.mixin.EditorAccessor;

public class DesktopField extends TextFieldWidget {
    private int start;
    private float popupAlpha = 1f;

    public void renderPopup(DrawContext g, int mx, int my, float opacity, float delta) {
        popupAlpha = opacity;
        try { render(g, mx, my, delta); }
        finally { popupAlpha = 1f; }
    }

    private int ink(int color) {
        return ChatBubbleTheme.alphaBlend(color, Math.round(255 * popupAlpha));
    }

    public DesktopField(TextRenderer font, int x, int y, int w, int h, Text label) {
        super(font, x, y, w, h, label);
    }

    private EditorLine line() {
        var line = UiLabel.position(EditorLine.desktop(getText(), getCursor(), getWidth(), start, UiLabel::editorAdvance, UiLabel::editorCluster));
        start = line == null ? 0 : line.start();
        return line;
    }

    @Override public void onClick(net.minecraft.client.gui.Click click, boolean doubled) {
        double x = click.x();
        var line = line();
        if (line == null) { super.onClick(click, doubled); return; }
        int index = line.hit(x-getX());
        setCursor(index, click.hasShift());
    }

    @Override public void renderWidget(DrawContext g, int mx, int my, float delta) {
        paintLine(g, mx, my, delta, getY() + (getHeight() == com.niuqu.e33chat.render.ComposerLayout.SEARCH_HEIGHT ? getHeight()/2 : UiTokens.SM), ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors());
    }

    protected void paintLine(DrawContext g, int mx, int my, float delta, int cy, ChatBubbleTheme.Colors c) {
        var line = line();
        if (line == null) return;
        int x = getX(), caret = x + line.x(getCursor());
        int anchor = x + line.x(((EditorAccessor)this).e33chat$anchor());
        if (isFocused() && anchor != caret)
            RoundRectRenderer.rect(g, Math.min(anchor, caret), cy-UiTokens.COMPACT, Math.max(anchor, caret), cy+UiTokens.COMPACT, ink(c.selection()));
        UiLabel.draw(g, line.text().substring(line.start(), line.end()), DesktopLabels.Style.EDITOR,
                x, cy, getWidth()+UiTokens.TIGHT, ink(c.textPrimary()), false);
        if (isFocused() && System.currentTimeMillis()%1000 < 550)
            RoundRectRenderer.rect(g, caret, cy-UiTokens.COMPACT, caret+1, cy+UiTokens.COMPACT, ink(c.textPrimary()));
    }
}
