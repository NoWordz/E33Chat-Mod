package com.niuqu.e33chat.ui;

import com.niuqu.e33chat.render.*;

import com.niuqu.e33chat.chat.GroupChannelState;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.texture.UiElement;
import com.niuqu.e33chat.texture.UiTextureManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * [+] group browser popup (2.4.10): lists the server's groups (up to
 * MAX_ROWS per viewport, wheel to scroll), lets the
 * player join by clicking a row, leave joined ones, and create new groups.
 *
 * The panel only paints and hit-tests; actions are returned encoded
 * (ACT_*) with the group name in {@link #actionGroup} so the screen owns the
 * packet dispatch — same contract as ChatSettingsMenu.handleQuickAction.
 */
public class GroupBrowserPanel {
    public static final int ACT_NONE = 0;
    public static final int ACT_OPEN = 100;
    public static final int ACT_JOIN = 101;
    public static final int ACT_LEAVE = 102;
    public static final int ACT_CREATE = 103;

    static final int PANEL_W = 230;
    static final int ROW_H = 16;
    static final int INPUT_H = 18;
    static final int TITLE_H = 16;
    static final int MAX_ROWS = 6;

    public boolean visible;

    /** Group name of the last returned action (join/leave/create). */
    public String actionGroup;

    private int px, py, w, h, maxFirst;
    private final SmoothScrollPane pane = new SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);
    private static final int PITCH = ROW_H + UiTokens.XS;

    public void resetScroll() { pane.setOffset(0); }

    public void scroll(double delta) {
        pane.wheel(delta, PITCH, maxFirst * PITCH, 120);
    }
    private final List<int[]> rowRects = new ArrayList<>();
    private final List<String> rowGroups = new ArrayList<>();
    private final UiFeedback feedback = new UiFeedback();
    private final java.util.Map<Integer, int[]> leaveButtons = new java.util.HashMap<>();
    private int[] createBtn = null;

    /** Visible row cap keeps the popup fixed-size; more groups → scroll hint. */
    private static int visibleRows(int groupCount) {
        return Math.min(groupCount, MAX_ROWS);
    }

    public static int panelHeight(int groupCount) {
        int rows = visibleRows(groupCount) + (groupCount > MAX_ROWS ? 1 : 0);
        return TITLE_H + 2 * UiTokens.SM + rows * (ROW_H + UiTokens.XS) + UiTokens.SM + INPUT_H + UiTokens.SM;
    }

    public void render(DrawContext g, int mouseX, int mouseY, TextRenderer font, ChatBubbleTheme.Colors c,
                       int panelX, int panelW, int barTop, TextFieldWidget createInput, float alpha) {
        if (!visible) return;
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int a255 = (int) (255 * alpha);
        w = ComposerLayout.popupWidth(PANEL_W, panelW);
        var groups = List.copyOf(GroupChannelState.knownGroups);
        int available = barTop - ComposerLayout.HEADER_HEIGHT - ComposerLayout.GAP - panelHeight(0);
        int slots = Math.max(1, available / PITCH);
        int rows = Math.min(visibleRows(groups.size()), groups.size() > slots ? Math.max(1, slots - 1) : slots);
        maxFirst = Math.max(0, groups.size() - rows);
        pane.tick(maxFirst * PITCH, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int firstRow = pane.offset() / PITCH;
        h = panelHeight(0) + (rows + (groups.size() > rows && slots > 1 ? 1 : 0)) * (ROW_H + UiTokens.XS);
        px = panelX + (panelW - w) / 2;
        py = ComposerLayout.popupTop(barTop, h);

        RoundRectRenderer.floatingPanel(g, px, py, w, h, c.popupBg(), alpha);
        int y = py + UiTokens.SM;
        UiLabel.draw(g, Text.translatable("e33chat.group.browser_title").getString(), DesktopLabels.Style.LABEL,
                px+UiTokens.MD, y+TITLE_H/2, w/2-UiTokens.LG, ChatBubbleTheme.alphaBlend(c.textPrimary(), a255), false);
        String hint = Text.translatable("e33chat.group.browser_hint").getString();
        UiLabel.draw(g, hint, DesktopLabels.Style.META, px+w-UiTokens.MD, y+TITLE_H/2, w/2-UiTokens.MD,
                ChatBubbleTheme.alphaBlend(c.textMuted(), a255), true);
        y += TITLE_H + UiTokens.SM;

        int bw = Math.min(48, w / 3);
        rowRects.clear();
        rowGroups.clear();
        leaveButtons.clear();
        int listBottom = y + rows * PITCH;
        int shift = pane.offset() % PITCH;
        int drawnRows = rows + (shift > 0 ? 1 : 0);
        RoundRectRenderer.popupThumb(g, px + w - UiTokens.TIGHT, y, rows * PITCH, pane.offset(),
                maxFirst * PITCH, ChatBubbleTheme.fade(c.scrollbar(), alpha));
        RoundRectRenderer.clip(g, px, y, px + w, listBottom);
        for (int i = 0; i < drawnRows; i++) {
            String name = groups.get(firstRow + i);
            boolean joined = GroupChannelState.myGroups.contains(name);
            int rowY = y + i * PITCH - shift;
            boolean inside = mouseY >= y && mouseY < listBottom;
            int bx = px + w - bw - UiTokens.COMPACT;
            boolean overLeave = inside && joined && mouseX >= bx && mouseX < bx + bw
                    && mouseY >= rowY + UiTokens.HAIRLINE && mouseY < rowY + ROW_H - UiTokens.HAIRLINE;
            boolean hover = inside && !overLeave && mouseX >= px + UiTokens.SM && mouseX < px + w - UiTokens.SM
                && mouseY >= rowY && mouseY < rowY + ROW_H;
            float level = feedback.level("group:" + name, UiFeedback.Family.ROW, hover, false);
            RoundRectRenderer.inset(g, px+UiTokens.SM, rowY, px+w-UiTokens.SM, rowY+ROW_H, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, UiTokens.SM),
                    c.popupItem(joined, level, alpha));
            UiLabel.draw(g, name, DesktopLabels.Style.LABEL, px+UiTokens.MD+UiTokens.HAIRLINE, rowY+ROW_H/2, w - 2 * UiTokens.ICON_INSET - (joined ? bw : 0),
                    ChatBubbleTheme.alphaBlend(c.textPrimary(), a255), false);
            rowRects.add(new int[]{px + UiTokens.SM, Math.max(y, rowY), px + w - UiTokens.SM, Math.min(listBottom, rowY + ROW_H)});
            rowGroups.add(name);
            if (joined) {
                String leave = Text.translatable("e33chat.group.leave_btn").getString();
                int leaveBg = c.dangerSurface(feedback.level("leave:" + name, UiFeedback.Family.ACTION, overLeave, false));
                RoundRectRenderer.inset(g, bx, rowY+UiTokens.HAIRLINE, bx+bw, rowY+ROW_H-UiTokens.HAIRLINE, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, UiTokens.SM),
                        ChatBubbleTheme.fade(leaveBg, alpha));
                UiLabel.centered(g, leave, bx+bw/2, rowY+ROW_H/2, bw-UiTokens.SM, ChatBubbleTheme.alphaBlend(c.dangerText(leaveBg), a255));
                leaveButtons.put(i, new int[]{bx, Math.max(y, rowY + UiTokens.HAIRLINE), bx + bw, Math.min(listBottom, rowY + ROW_H - UiTokens.HAIRLINE)});
            }
        }
        g.disableScissor();
        y = listBottom;
        if (groups.size() > rows && slots > 1) {
            UiLabel.draw(g, Text.translatable("e33chat.group.scroll_hint", firstRow + (shift >= ROW_H ? 2 : 1), firstRow + drawnRows, groups.size()).getString(),
                    DesktopLabels.Style.META, px+UiTokens.MD, y+ROW_H/2, w-UiTokens.XL, ChatBubbleTheme.alphaBlend(c.textMuted(), a255), false);
            y += ROW_H + UiTokens.XS;
        }

        y += UiTokens.SM;
        int inputW = w - 3 * UiTokens.SM - bw;
        boolean inputHover = mouseX >= px + UiTokens.SM && mouseX < px + UiTokens.SM + inputW
            && mouseY >= y && mouseY < y + INPUT_H;
        RoundRectRenderer.card(g, px+UiTokens.SM, y, px+UiTokens.SM+inputW, y+INPUT_H, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, UiTokens.SM),
                ChatBubbleTheme.fade(c.field(feedback.level("input", UiFeedback.Family.FIELD, inputHover, createInput.isFocused())), alpha));
        createInput.setX(px + UiTokens.MD);
        createInput.setY(y + UiTokens.COMPACT);
        createInput.setWidth(inputW - UiTokens.SM);
        createInput.setHeight(INPUT_H - 2 * UiTokens.COMPACT);
        createInput.setVisible(true);
        if (createInput.getText().isEmpty()) {
            UiLabel.draw(g, Text.translatable("e33chat.group.create_placeholder").getString(), DesktopLabels.Style.META,
                    px+UiTokens.MD+UiTokens.HAIRLINE, y+INPUT_H/2, inputW-UiTokens.MD, ChatBubbleTheme.alphaBlend(c.textMuted(), a255), false);
        }
        String create = Text.translatable("e33chat.group.create_btn").getString();
        int bx = px + w - bw - UiTokens.SM;
        boolean ready = !createInput.getText().trim().isEmpty();
        boolean btnHover = ready && mouseX >= bx && mouseX < bx + bw && mouseY >= y && mouseY < y + INPUT_H;
        RoundRectRenderer.control(g, bx, y, bx+bw, y+INPUT_H, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, UiTokens.SM),
                ChatBubbleTheme.alphaBlend(c.action(feedback.level("create", UiFeedback.Family.ACTION, btnHover, false), ready), a255));
        UiLabel.centered(g, create, bx+bw/2, y+INPUT_H/2, bw-UiTokens.SM, ChatBubbleTheme.alphaBlend(ready ? c.textPrimary() : c.textMuted(), a255));
        createBtn = new int[]{bx, y, bx + bw, y + INPUT_H};
    }

    /** Encoded action, or ACT_NONE. Clicks inside the panel are consumed (returns -1). */
    public int handleClick(double mx, double my, TextRenderer font,
                           int panelX, int panelW, int barTop, TextFieldWidget createInput) {
        if (!isClickOnPanel(mx, my)) return ACT_NONE;
        if (createBtn != null && over(mx, my, createBtn)) {
            actionGroup = createInput.getText().trim();
            if (!actionGroup.isEmpty()) {
                createInput.setText("");
                feedback.press("create", net.minecraft.util.Util.getMeasuringTimeMs());
                return ACT_CREATE;
            }
            return -1;
        }
        for (var entry : leaveButtons.entrySet()) {
            if (over(mx, my, entry.getValue())) {
                actionGroup = rowGroups.get(entry.getKey());
                feedback.press("leave:" + actionGroup, net.minecraft.util.Util.getMeasuringTimeMs());
                return ACT_LEAVE;
            }
        }
        for (int i = 0; i < rowRects.size(); i++) {
            int[] r = rowRects.get(i);
            if (over(mx, my, r)) {
                actionGroup = rowGroups.get(i);
                feedback.press("group:" + actionGroup, net.minecraft.util.Util.getMeasuringTimeMs());
                return GroupChannelState.myGroups.contains(actionGroup) ? ACT_OPEN : ACT_JOIN;
            }
        }
        return -1;
    }

    public boolean overInput(double x, double y) {
        return createBtn != null && x >= px + UiTokens.SM && x < createBtn[0] - UiTokens.SM
                && y >= createBtn[1] && y < createBtn[3];
    }

    public boolean isClickOnPanel(double mx, double my) {
        return visible && mx >= px && mx < px + w && my >= py && my < py + h;
    }

    private static boolean over(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3];
    }
}
