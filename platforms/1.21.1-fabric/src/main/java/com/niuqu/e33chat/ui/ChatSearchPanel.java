package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.DesktopLabels.Style;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiViewport;
import com.niuqu.e33chat.texture.UiTextureManager;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.List;
import com.niuqu.e33chat.texture.UiElement;

public class ChatSearchPanel {
    static final int PANEL_W = 180;
    static final int PANEL_H = 22;
    static final int INPUT_H = 14;
    public static final int HIGHLIGHT = 0xFFFFFF55;

    private final UiFeedback feedback = new UiFeedback();
    public boolean visible;

    // 弹层 x 夹在聊天面板内且不超屏幕左右（与表情面板同一模式）——6x 时
    // panelW 收缩到 ~166 < 180，固定居中会溢出屏幕左边
    static int clampX(int px, int pw, int panelX, int panelW) {
        int screenW = panelX + panelW;
        int max = Math.min(panelX + panelW - pw - UiTokens.XS, screenW - pw - UiTokens.XS);
        return net.minecraft.util.math.MathHelper.clamp(px, Math.min(panelX + UiTokens.XS, max), max);
    }

    // 宽度也随聊天面板收缩（仅 clamp 不收缩时，180 > 166 依然左溢出 16px）
    private static int fitW(int panelWidth) {
        return ComposerLayout.popupWidth(PANEL_W, panelWidth);
    }

    public void render(DrawContext g, int mouseX, int mouseY,
            TextRenderer font, ChatBubbleTheme.Colors c,
            int panelX, int panelW, int barTop,
            TextFieldWidget searchInput,
            List<Integer> searchMatches, int searchMatchIdx, float alpha) {
        if (!visible) return;
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int a255 = (int) (255 * alpha);
        int w = fitW(panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, PANEL_H);

        com.niuqu.e33chat.render.RoundRectRenderer.floatingPanel(g, px, py, w, PANEL_H, c.popupBg(), alpha);

        int inputX = px + UiTokens.SM;
        int inputY = py + UiTokens.SM;
        int inputW = w - UiTokens.LG;

        String counter = "";
        int counterW = 0;
        if (!searchInput.getText().isEmpty()) {
            if (searchMatches.isEmpty())
                counter = Text.translatable("e33chat.search.no_match").getString();
            else
                counter = (searchMatchIdx + 1) + "/" + searchMatches.size();
            counterW = Math.min(inputW / 2, UiLabel.labelWidth(counter, Style.META) + UiTokens.MD);
        }

        boolean hoverInput = mouseX >= inputX && mouseX < inputX + inputW
            && mouseY >= inputY && mouseY < inputY + INPUT_H;
        com.niuqu.e33chat.render.RoundRectRenderer.card(g, inputX, inputY, inputX + inputW, inputY + INPUT_H, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, UiTokens.SM),
            ChatBubbleTheme.fade(c.field(feedback.level("edit", UiFeedback.Family.FIELD, hoverInput, searchInput.isFocused())), alpha));

        if (!counter.isEmpty()) {
            int cc = searchMatches.isEmpty() ? c.textMuted() : c.textSecondary();
            UiLabel.draw(g, counter, Style.META, inputX+inputW-UiTokens.XS, inputY+INPUT_H/2, counterW, ChatBubbleTheme.alphaBlend(cc, a255), true);
        }

        int editW = inputW - UiTokens.SM - counterW;
        searchInput.setX(inputX + UiTokens.XS);
        searchInput.setWidth(editW - UiTokens.SM);
        searchInput.setY(inputY + UiTokens.TIGHT);
        searchInput.setHeight(INPUT_H - UiTokens.XS);
        searchInput.setVisible(true);

        if (searchInput.getText().isEmpty()) {
            String ph = Text.translatable("e33chat.search.placeholder").getString();
            UiLabel.draw(g, ph, Style.META, inputX+UiTokens.XS, inputY+INPUT_H/2, editW-UiTokens.COMPACT, ChatBubbleTheme.alphaBlend(c.textMuted(), a255), false);
        }
    }

    public boolean isClickOnPanel(int mx, int my, int panelX, int panelW, int barTop) {
        if (!visible) return false;
        int w = fitW(panelW);
        int sx = ComposerLayout.popupLeft(panelX);
        int sy = ComposerLayout.popupTop(barTop, PANEL_H);
        return mx >= sx && mx < sx + w && my >= sy && my < sy + PANEL_H;
    }
}
