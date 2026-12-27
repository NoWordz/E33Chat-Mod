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

import com.niuqu.e33chat.render.EditorLine;
import com.niuqu.e33chat.mixin.EditorAccessor;

public class DesktopField extends EditBox {
    private int start;
    private float popupAlpha = 1f;

    public void renderPopup(GuiGraphics g, int mx, int my, float opacity, float delta) {
        popupAlpha = opacity;
        try { render(g, mx, my, delta); }
        finally { popupAlpha = 1f; }
    }

    private int ink(int color) {
        return ChatBubbleTheme.alphaBlend(color, Math.round(255 * popupAlpha));
    }

    public DesktopField(Font font, int x, int y, int w, int h, Component label) {
        super(font, x, y, w, h, label);
    }

    private EditorLine line() {
        var line = UiLabel.position(EditorLine.desktop(getValue(), getCursorPosition(), getWidth(), start, UiLabel::editorAdvance, UiLabel::editorCluster));
        start = line == null ? 0 : line.start();
        return line;
    }

    @Override public void onClick(double x, double y) {
        var line = line();
        if (line == null) { super.onClick(x, y); return; }
        int index = line.hit(x-getX());
        setCursorPosition(index);
        if (!net.minecraft.client.gui.screens.Screen.hasShiftDown()) setHighlightPos(index);
    }

    @Override public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        paintLine(g, mx, my, delta, getY() + (getHeight() == com.niuqu.e33chat.render.ComposerLayout.SEARCH_HEIGHT ? getHeight()/2 : UiTokens.SM), ChatBubbleConfig.THEME.get().colors());
    }

    protected void paintLine(GuiGraphics g, int mx, int my, float delta, int cy, ChatBubbleTheme.Colors c) {
        var line = line();
        if (line == null) return;
        int x = getX(), caret = x + line.x(getCursorPosition());
        int anchor = x + line.x(((EditorAccessor)this).e33chat$anchor());
        if (isFocused() && anchor != caret)
            RoundRectRenderer.rect(g, Math.min(anchor, caret), cy-UiTokens.COMPACT, Math.max(anchor, caret), cy+UiTokens.COMPACT, ink(c.sidebarItemSelected()));
        UiLabel.draw(g, line.text().substring(line.start(), line.end()), DesktopLabels.Style.EDITOR,
                x, cy, getWidth()+UiTokens.TIGHT, ink(c.textPrimary()), false);
        if (isFocused() && System.currentTimeMillis()%1000 < 550)
            RoundRectRenderer.rect(g, caret, cy-UiTokens.COMPACT, caret+1, cy+UiTokens.COMPACT, ink(c.textPrimary()));
    }
}
