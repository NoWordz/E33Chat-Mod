package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.SmoothScrollPane;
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

import java.util.ArrayList;
import java.util.List;
import com.niuqu.e33chat.texture.UiElement;

public class ChatQuickChatPanel {
    private static final int MAX_WIDTH = 172;
    private static final int ROW_H = ComposerLayout.BUTTON;

    private final UiFeedback feedback = new UiFeedback();
    public boolean visible;
    private final SmoothScrollPane pane = new SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);
    public void resetScroll() { pane.setOffset(0); }

    /** Screen 注入的关闭请求钩子（播放关闭动画，含输入框隐藏）；null 时直接隐藏（D07-6）。 */
    public Runnable closeRequest;

    public static ComposerLayout.Box bounds(int panelX, int panelW, int barTop, int rows) {
        int h = ComposerLayout.quickChatHeight(rows * ROW_H, rows > 0 ? UiTokens.SM : 0);
        return ComposerLayout.popup(panelX, panelW, barTop, MAX_WIDTH, h);
    }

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
        int visiblePhrases = ComposerLayout.quickChatRows(phrases.size(), barTop);
        pane.tick((phrases.size() - visiblePhrases) * ROW_H, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int listH = visiblePhrases * ROW_H;
        int separatorH = visiblePhrases > 0 ? UiTokens.SM : 0;
        var box = bounds(panelX, panelW, barTop, visiblePhrases);
        int px = box.x(), py = box.y(), W = box.w(), panelH = box.h();

        com.niuqu.e33chat.render.RoundRectRenderer.floatingPanel(g, px, py, W, panelH, c.popupBg(), alpha);

        int totalPhrases = phrases.size();
        boolean hasScrollbar = totalPhrases > visiblePhrases;
        int textMaxW = (hasScrollbar ? W - UiTokens.FRAME - UiTokens.SM : W - UiTokens.FRAME) - UiFeedback.ICON - UiTokens.XS;
        int hoverRight = hasScrollbar ? px + W - UiTokens.LG : px + W - UiTokens.SM;
        int listY = py + UiTokens.SM;
        RoundRectRenderer.popupThumb(g, px + W - UiTokens.SM, listY, listH, pane.offset(),
                totalPhrases * ROW_H - listH, ChatBubbleTheme.fade(c.scrollbar(), alpha));
        boolean insideList = mouseY >= listY && mouseY < listY + listH;
        RoundRectRenderer.clip(g, px, listY, px + W, listY + listH);
        int startIdx = pane.offset() / ROW_H;
        int endIdx = Math.min(startIdx + visiblePhrases + 1, phrases.size());
        for (int i = startIdx; i < endIdx; i++) {
            String phrase = phrases.get(i);
            int rowY = listY + i * ROW_H - pane.offset();
            int delX = hoverRight - UiFeedback.ICON - UiTokens.edge(ROW_H, UiFeedback.ICON);
            int delY = rowY + (ROW_H-UiTokens.XL)/2;
            boolean hoverDel = insideList && mouseX >= delX && mouseX < delX + UiTokens.XL && mouseY >= delY && mouseY < delY + UiTokens.XL;
            boolean hover = insideList && !hoverDel && mouseX >= px + UiTokens.SM && mouseX < hoverRight
                && mouseY >= rowY && mouseY < rowY + ROW_H;
            float level = feedback.level(i, UiFeedback.Family.ROW, hover, false);
            RoundRectRenderer.inset(g, px+UiTokens.SM, rowY, hoverRight, rowY+ROW_H, UiFeedback.Family.ROW.radius,
                    c.emphasis(c.popupHover(), level, alpha));
            UiLabel.draw(g, phrase, Style.META, px+7, rowY+ROW_H/2, textMaxW, ChatBubbleTheme.alphaBlend(c.textPrimary(), a255), false);
            float close = feedback.level(-1-i, UiFeedback.Family.TOOL, hoverDel, false);
            int deleteBg = c.dangerSurface(close);
            RoundRectRenderer.inset(g, delX, delY, delX+UiTokens.XL, delY+UiTokens.XL, UiFeedback.Family.TOOL.radius,
                    c.emphasis(deleteBg, close, alpha));
            RoundRectRenderer.inset(g, delX+UiTokens.XS, delY+UiTokens.XS, delX+UiTokens.SECTION, delY+UiTokens.SECTION, -com.niuqu.e33chat.render.SvgIcons.id("close"),
                    ChatBubbleTheme.fade(hoverDel ? c.dangerText(deleteBg) : c.textSecondary(), alpha * (hover || hoverDel ? 1f : .55f)));
        }

        g.disableScissor();
        int inputY = py + UiTokens.SM + listH + separatorH;
        int inputX = px + UiTokens.SM;
        int inputW = W - UiTokens.LG;
        int inputH = ComposerLayout.FIELD;
        boolean hoverInput = mouseX >= inputX && mouseX < inputX + inputW
            && mouseY >= inputY && mouseY < inputY + inputH;
        com.niuqu.e33chat.render.RoundRectRenderer.field(g, inputX, inputY, inputW, inputH, c,
                feedback.level("edit", UiFeedback.Family.FIELD, hoverInput, input.isFocused()), alpha);
        if (input.getText().isEmpty() && !input.isFocused())
            UiLabel.draw(g, Text.translatable("e33chat.quick_chat.placeholder").getString(), Style.META,
                    inputX+UiTokens.MD, inputY+inputH/2, inputW-UiTokens.MD, ChatBubbleTheme.alphaBlend(c.textMuted(), a255), false);

        input.setX(inputX + UiTokens.MD);
        input.setWidth(inputW - 2*UiTokens.MD);
        input.setY(inputY + UiTokens.MD);
        input.setHeight(inputH - UiTokens.LG);
        input.setVisible(true);
    }

    // 输入框几何判定（与 render/handleClick 同款公式）：点击在输入框区域内直接聚焦，
    // 不依赖 widget 点击命中链路（yarn/1.21.1 TextFieldWidget 点击不自动聚焦）
    public static boolean isInsideInput(int mx, int my, int panelX, int panelW, int barTop, int totalPhrases) {
        int visiblePhrases = ComposerLayout.quickChatRows(totalPhrases, barTop);
        int listH = visiblePhrases * ROW_H;
        int separatorH = visiblePhrases > 0 ? UiTokens.SM : 0;
        var box = bounds(panelX, panelW, barTop, visiblePhrases);
        int px = box.x(), py = box.y(), W = box.w(), panelH = box.h();
        int inputX = px + UiTokens.SM;
        int inputY = py + UiTokens.SM + listH + separatorH;
        return mx >= inputX && mx < inputX + W - UiTokens.LG && my >= inputY && my < inputY + ComposerLayout.FIELD;
    }

    public int handleClick(int mx, int my,
            TextRenderer font, ChatBubbleTheme.Colors c,
            int panelX, int panelW, int barTop,
            TextFieldWidget input) {
        if (!visible) return -1;
        var phrases = ChatBubbleClientSetup.config().quickChatPhrases();
        int visiblePhrases = ComposerLayout.quickChatRows(phrases.size(), barTop);
        int listH = visiblePhrases * ROW_H;
        int separatorH = visiblePhrases > 0 ? UiTokens.SM : 0;
        var box = bounds(panelX, panelW, barTop, visiblePhrases);
        int px = box.x(), py = box.y(), W = box.w(), panelH = box.h();

        if (mx < px || mx >= px + W || my < py || my >= py + panelH) {
            requestClose();
            return -1;
        }

        int hoverRight = phrases.size() > visiblePhrases ? px + W - UiTokens.LG : px + W - UiTokens.SM;
        int listY = py + UiTokens.SM;
        if (my < listY || my >= listY + listH) return input.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(mx, my, 0), false) ? -2 : -1;
        int startIdx = pane.offset() / ROW_H;
        int endIdx = Math.min(startIdx + visiblePhrases + 1, phrases.size());
        for (int i = startIdx; i < endIdx; i++) {
            int rowY = listY + i * ROW_H - pane.offset();
            int delX = hoverRight - UiFeedback.ICON - UiTokens.edge(ROW_H, UiFeedback.ICON);
            int delY = rowY + (ROW_H-UiTokens.XL)/2;
            if (mx >= delX && mx < delX + UiTokens.XL && my >= delY && my < delY + UiTokens.XL) {
                var list = new ArrayList<>(phrases);
                list.remove(i);
                if (!ChatBubbleClientSetup.saveConfig(ChatBubbleClientSetup.config().withQuickChatPhrases(list))) return -1;
                pane.setOffset(Math.min(pane.offset(), (list.size() - visiblePhrases) * ROW_H));
                return -1;
            }
            if (mx >= px + UiTokens.SM && mx < hoverRight
                && my >= rowY && my < rowY + ROW_H) {
                feedback.press(i, net.minecraft.util.Util.getMeasuringTimeMs());
                requestClose();
                return i;
            }
        }

        return -1;
    }

    public void handleScroll(double scrollY, int barTop) {
        var phrases = ChatBubbleClientSetup.config().quickChatPhrases();
        int maxScroll = phrases.size() - ComposerLayout.quickChatRows(phrases.size(), barTop);
        pane.wheel(scrollY, ROW_H, maxScroll * ROW_H, 120);
    }
}
