package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.DesktopLabels.Style;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.ChatBubbleClientSetup;
import com.niuqu.e33chat.texture.UiTextureManager;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.config.ChatBubbleConfig;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;
import com.niuqu.e33chat.texture.UiElement;

public class ChatQuickChatPanel {
    private static final int MAX_WIDTH = 172;
    private static final int ROW_H = 18;
    private static final int MAX_VISIBLE = 6;

    private final UiFeedback feedback = new UiFeedback();
    public boolean visible;
    public int scrollOffset;

    /** Screen 注入的关闭请求钩子（播放关闭动画，含输入框隐藏）；null 时直接隐藏（D07-6）。 */
    public Runnable closeRequest;

    private void requestClose() {
        if (closeRequest != null) closeRequest.run();
        else visible = false;
    }

    public void render(DrawContext g, int mouseX, int mouseY,
            TextRenderer font, ChatBubbleTheme.Colors c,
            int panelX, int panelW, int barTop,
            TextFieldWidget input, float alpha) {
        if (!visible) return;
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int a255 = (int) (255 * alpha);
        var phrases = ChatBubbleClientSetup.config().quickChatPhrases();
        int visiblePhrases = Math.min(phrases.size(), MAX_VISIBLE);
        int listH = visiblePhrases * ROW_H;
        int separatorH = visiblePhrases > 0 ? 4 : 0;
        int panelH = ComposerLayout.quickChatHeight(listH, separatorH);

        // 高 GUI 缩放（6x）时 panelW 收缩到 ~100 < 固定宽 140 → 居中会左溢出屏幕。
        // clamp 到面板内：min>max 时 Mth.clamp 返回下限（panelX+2），不会反转溢出
        int W = ComposerLayout.popupWidth(MAX_WIDTH, panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, panelH);

        com.niuqu.e33chat.render.RoundRectRenderer.floatingPanel(g, px, py, W, panelH, c.popupBg(), alpha);

        int totalPhrases = phrases.size();
        int phraseAreaRight = px + W - UiTokens.SM;
        boolean hasScrollbar = totalPhrases > MAX_VISIBLE;
        int textMaxW = (hasScrollbar ? W - UiTokens.FRAME - UiTokens.SM : W - UiTokens.FRAME) - UiFeedback.ICON - UiTokens.XS;
        int hoverRight = hasScrollbar ? px + W - UiTokens.LG : px + W - UiTokens.SM;
        if (hasScrollbar) {
            int trackX = phraseAreaRight;
            int trackTop = py + UiTokens.SM;
            int trackBottom = py + UiTokens.SM + listH;
            RoundRectRenderer.fill(g, trackX, trackTop, trackX+UiTokens.XS, trackBottom, 1, c.divider());
            int thumbH = Math.max(6, listH * MAX_VISIBLE / totalPhrases);
            int maxScrollOff = totalPhrases - MAX_VISIBLE;
            int travelRange = listH - thumbH;
            int thumbY = trackTop + (maxScrollOff > 0 ? scrollOffset * travelRange / maxScrollOff : 0);
            RoundRectRenderer.fill(g, trackX, thumbY, trackX+UiTokens.XS, thumbY+thumbH, 1, c.scrollbar());
        }

        int listY = py + UiTokens.SM;
        int startIdx = scrollOffset;
        int endIdx = Math.min(startIdx + MAX_VISIBLE, phrases.size());
        for (int i = startIdx; i < endIdx; i++) {
            String phrase = phrases.get(i);
            int rowY = listY + (i - startIdx) * ROW_H;
            boolean hover = mouseX >= px + UiTokens.SM && mouseX <= hoverRight
                && mouseY >= rowY && mouseY < rowY + ROW_H;
            float level = feedback.level(i, UiFeedback.Family.ROW, hover, false);
            RoundRectRenderer.fill(g, px+UiTokens.SM, rowY, hoverRight, rowY+ROW_H, UiFeedback.Family.ROW.radius,
                    UiFeedback.emphasis(c.sidebarItemHover(), level, alpha));
            UiLabel.draw(g, phrase, Style.META, px+7, rowY+ROW_H/2, textMaxW, ChatBubbleTheme.alphaBlend(c.textPrimary(), a255), false);
            int delX = hoverRight - UiFeedback.ICON - UiTokens.HAIRLINE;
            int delY = rowY + (ROW_H-UiTokens.XL)/2;
            boolean hoverDel = mouseX >= delX && mouseX < delX + UiTokens.XL && mouseY >= delY && mouseY < delY + UiTokens.XL;
            float close = feedback.level(-1-i, UiFeedback.Family.TOOL, hoverDel, false);
            RoundRectRenderer.fill(g, delX, delY, delX+UiTokens.XL, delY+UiTokens.XL, UiFeedback.Family.TOOL.radius,
                    UiFeedback.emphasis(c.sidebarItemSelected(), close, alpha));
            RoundRectRenderer.fill(g, delX+UiTokens.XS, delY+UiTokens.XS, delX+UiTokens.SECTION, delY+UiTokens.SECTION, -com.niuqu.e33chat.render.SvgIcons.id("close"),
                    ChatBubbleTheme.alphaBlend(c.textSecondary(), a255));
        }

        int inputY = py + UiTokens.SM + listH + separatorH + UiTokens.SM;
        int inputX = px + UiTokens.SM;
        int inputW = W - UiTokens.SECTION;
        int inputH = 14;
        boolean hoverInput = mouseX >= inputX && mouseX < inputX + inputW
            && mouseY >= inputY && mouseY < inputY + inputH;
        com.niuqu.e33chat.render.RoundRectRenderer.fill(g, inputX, inputY, inputX + inputW, inputY + inputH, 4,
            ChatBubbleTheme.alphaBlend(c.field(feedback.level("edit", UiFeedback.Family.FIELD, hoverInput, input.isFocused())), a255));
        if (input.getText().isEmpty() && !input.isFocused())
            UiLabel.draw(g, Text.translatable("e33chat.quick_chat.placeholder").getString(), Style.META,
                    inputX+UiTokens.TIGHT, inputY+inputH/2, inputW-UiTokens.MD, ChatBubbleTheme.alphaBlend(c.textMuted(), a255), false);

        input.setX(inputX + UiTokens.XS);
        input.setWidth(inputW - UiTokens.SM);
        input.setY(inputY + UiTokens.TIGHT);
        input.setHeight(inputH - UiTokens.XS);
        input.setVisible(true);
    }

    // 输入框几何判定（与 render/handleClick 同款公式）：点击在输入框区域内直接聚焦，
    // 不依赖 widget 点击命中链路（yarn/1.21.1 TextFieldWidget 点击不自动聚焦）
    public static boolean isInsideInput(int mx, int my, int panelX, int panelW, int barTop, int totalPhrases) {
        int visiblePhrases = Math.min(totalPhrases, MAX_VISIBLE);
        int listH = visiblePhrases * ROW_H;
        int separatorH = visiblePhrases > 0 ? 4 : 0;
        int panelH = ComposerLayout.quickChatHeight(listH, separatorH);
        int W = ComposerLayout.popupWidth(MAX_WIDTH, panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, panelH);
        int inputX = px + UiTokens.SM;
        int inputY = py + UiTokens.SM + listH + separatorH + UiTokens.SM;
        return mx >= inputX && mx < inputX + W - UiTokens.SECTION && my >= inputY && my < inputY + 14;
    }

    public int handleClick(int mx, int my,
            TextRenderer font, ChatBubbleTheme.Colors c,
            int panelX, int panelW, int barTop,
            TextFieldWidget input) {
        if (!visible) return -1;
        var phrases = ChatBubbleClientSetup.config().quickChatPhrases();
        int visiblePhrases = Math.min(phrases.size(), MAX_VISIBLE);
        int listH = visiblePhrases * ROW_H;
        int separatorH = visiblePhrases > 0 ? 4 : 0;
        int panelH = ComposerLayout.quickChatHeight(listH, separatorH);

        // 高 GUI 缩放（6x）时 panelW 收缩到 ~100 < 固定宽 140 → 居中会左溢出屏幕。
        // clamp 到面板内：min>max 时 Mth.clamp 返回下限（panelX+2），不会反转溢出
        int W = ComposerLayout.popupWidth(MAX_WIDTH, panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, panelH);

        if (mx < px || mx >= px + W || my < py || my >= py + panelH) {
            requestClose();
            return -1;
        }

        int hoverRight = phrases.size() > MAX_VISIBLE ? px + W - UiTokens.LG : px + W - UiTokens.SM;
        int listY = py + UiTokens.SM;
        int startIdx = scrollOffset;
        int endIdx = Math.min(startIdx + MAX_VISIBLE, phrases.size());
        for (int i = startIdx; i < endIdx; i++) {
            int rowY = listY + (i - startIdx) * ROW_H;
            int delX = hoverRight - UiFeedback.ICON - UiTokens.HAIRLINE;
            int delY = rowY + (ROW_H-UiTokens.XL)/2;
            if (mx >= delX && mx < delX + UiTokens.XL && my >= delY && my < delY + UiTokens.XL) {
                var list = new ArrayList<>(phrases);
                list.remove(i);
                ChatBubbleClientSetup.saveConfig(ChatBubbleClientSetup.config().withQuickChatPhrases(list));
                scrollOffset = Math.min(scrollOffset, Math.max(0, list.size() - MAX_VISIBLE));
                return -1;
            }
            if (mx >= px + UiTokens.SM && mx <= hoverRight
                && my >= rowY && my < rowY + ROW_H) {
                requestClose();
                return i;
            }
        }

        if (input.mouseClicked(mx, my, 0))
            return -2;
        return -1;
    }

    public void handleScroll(double scrollY) {
        var phrases = ChatBubbleClientSetup.config().quickChatPhrases();
        int maxScroll = Math.max(0, phrases.size() - MAX_VISIBLE);
        scrollOffset = MathHelper.clamp(scrollOffset - (int) scrollY, 0, maxScroll);
    }
}
