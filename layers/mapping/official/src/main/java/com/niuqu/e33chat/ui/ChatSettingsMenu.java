package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.DesktopLabels;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.texture.UiTextureManager;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.ChatBubbleScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class ChatSettingsMenu {
    private static final int ROW_H = UiFeedback.MENU_ROW;
    public static final int ACTION_IMAGE = 2;
    private static final int COUNT = 4;
    /** Row index of the clear-history item. */
    private static final int CLEAR_ROW = COUNT - 1;
    /** handleClick return: clear-history confirmed (second click). */
    public static final int ACTION_CLEAR = 4;
    /** handleClick return: clear-history first click on an empty history. */
    public static final int ACTION_CLEAR_EMPTY = -2;
    /** Window in ms between the first click (arm) and the confirming second click. */
    private static final long ARM_MS = 1000;

    public boolean visible;

    /** Screen 注入的关闭请求钩子（播放关闭动画）；null 时直接隐藏（D07-6）。 */
    public Runnable closeRequest;

    /** Screen 注入：判断当前是否有可清空的历史；null 时视为有（跳过空态分支）。 */
    public java.util.function.BooleanSupplier hasHistory;

    // Two-click confirm state: first click on the clear row arms it and the label
    // turns red; a second click within ARM_MS executes, anything else cancels.
    private boolean clearArmed;
    private long clearArmedAt;

    private String[] labels() {
        return new String[] {
            Component.translatable("e33chat.menu.search").getString(),
            Component.translatable("e33chat.menu.quick_chat").getString(),
            Component.translatable("e33chat.menu.image").getString(),
            Component.translatable(clearArmed
                ? "e33chat.menu.clear_confirm" : "e33chat.menu.clear_history").getString()
        };
    }

    public ComposerLayout.Box bounds(int panelX, int panelW, int barTop) {
        int width = ComposerLayout.menuWidth(panelW, label -> UiLabel.labelWidth(label, DesktopLabels.Style.LABEL), labels());
        return ComposerLayout.popup(panelX, panelW, barTop, width, COUNT * ROW_H + UiTokens.LG);
    }

    private void requestClose() {
        if (closeRequest != null) closeRequest.run();
        else visible = false;
    }

    public void resetClearArmed() {
        clearArmed = false;
    }

    /** Expires the armed state after ARM_MS without a confirming click. */
    public void maybeExpire(long now) {
        if (clearArmed && now - clearArmedAt >= ARM_MS) clearArmed = false;
    }

    public void render(GuiGraphics g, int mouseX, int mouseY,
            net.minecraft.client.gui.Font font, ChatBubbleTheme.Colors c,
            int panelX, int panelW, int barTop,
            java.util.function.Function<String, ResourceLocation> iconTex, float alpha, UiFeedback feedback) {
        if (!visible) return;
        int a255 = (int) (255 * alpha);
        var box = bounds(panelX, panelW, barTop);
        int px = box.x(), py = box.y(), w = box.w(), menuH = box.h();

        com.niuqu.e33chat.render.RoundRectRenderer.floatingPanel(g, px, py, w, menuH, c.popupBg(), alpha);

        ResourceLocation[] icons = {
            iconTex.apply("search"), iconTex.apply("quick_chat"),
            iconTex.apply("image"), iconTex.apply("trash")
        };
        String[] labels = labels();

        for (int i = 0; i < COUNT; i++) {
            int ry = py + UiTokens.SM + i * ROW_H;
            boolean hover = mouseX >= px+UiTokens.SM && mouseX < px+w-UiTokens.SM
                && mouseY >= ry && mouseY < ry + ROW_H;
            boolean armed = i == CLEAR_ROW && clearArmed;
            float level = feedback.level("tools." + i, UiFeedback.Family.ROW, hover, false);
            if (armed || level > 0) com.niuqu.e33chat.render.RoundRectRenderer.inset(g,
                    px+UiTokens.SM, ry, px+w-UiTokens.SM, ry+ROW_H, UiFeedback.Family.ROW.radius,
                    armed ? ChatBubbleTheme.fade(c.dangerSurface(level), alpha) : c.popupItem(false, level, alpha));
            ChatBubbleScreen.drawTextureIconAlpha(g, icons[i], px + UiTokens.MD, ry + (ROW_H-UiFeedback.ICON)/2, UiFeedback.ICON, alpha);
            int maxTextW = w - UiTokens.MENU_TEXT_RESERVE;
            int color = clearArmed && i == CLEAR_ROW
                ? ChatBubbleTheme.alphaBlend(c.dangerText(c.dangerSurface(level)), a255)
                : ChatBubbleTheme.alphaBlend(c.textPrimary(), a255);
            if (hover && alpha >= .99f && UiLabel.labelWidth(labels[i], DesktopLabels.Style.LABEL) > maxTextW) {
                feedback.clippedMenuLabel(labels[i]);
            }
            UiLabel.draw(g, labels[i], DesktopLabels.Style.LABEL, px + UiTokens.MENU_LABEL, ry + ROW_H / 2, maxTextW, color, false);
        }
    }

    /** @param now same monotonic clock the screen feeds to {@link #maybeExpire}
     *  (Util.getMillis / getMeasuringTimeMs) — arming with the wall clock made
     *  the ARM_MS window uncomparable and the confirm unexpired forever. */
    public int handleClick(int mx, int my, int panelX, int panelW, int barTop, int iconS, long now, UiFeedback feedback) {
        if (!visible) return -1;
        var more = new com.niuqu.e33chat.render.ComposerLayout(panelX, barTop, panelW)
            .tool(com.niuqu.e33chat.render.ComposerLayout.Tool.MORE);
        if (more.contains(mx, my)) {
            resetClearArmed();
            requestClose();
            return -1;
        }

        var box = bounds(panelX, panelW, barTop);
        int px = box.x(), py = box.y(), w = box.w(), menuH = box.h();

        if (mx < px+UiTokens.SM || mx >= px+w-UiTokens.SM || my < py + UiTokens.SM || my >= py + menuH - UiTokens.SM) {
            resetClearArmed();
            requestClose();
            return -1;
        }

        int row = Math.floorDiv(my - py - UiTokens.SM, ROW_H);
        if (row >= 0 && row < COUNT) {
            feedback.press("tools." + row, now);
            if (row == CLEAR_ROW) {
                long armedFor = now - clearArmedAt;
                if (clearArmed && armedFor >= 0 && armedFor <= ARM_MS) {
                    // Confirming second click inside the window — close and execute.
                    resetClearArmed();
                    requestClose();
                    return ACTION_CLEAR;
                }
                if (hasHistory != null && !hasHistory.getAsBoolean()) {
                    // Nothing to clear: keep the menu open, tell the screen to toast.
                    return ACTION_CLEAR_EMPTY;
                }
                // Arm (or re-arm after an expired window); the menu stays open.
                clearArmed = true;
                clearArmedAt = now;
                return -1;
            }
            resetClearArmed();
            requestClose();
            return row; // 0=search, 1=quick_chat, 2=image
        }
        return -1;
    }
}
