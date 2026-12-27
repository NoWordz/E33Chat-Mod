package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.UiViewport;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.texture.UiTextureManager;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.ChatBubbleScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public class ChatEmojiPanel {
    private final UiFeedback feedback = new UiFeedback();
    private int panelHeight() { return TAB_H + UiTokens.HAIRLINE + 2 * UiTokens.XS + (tab == 2 ? 4 * EMOTE_SLOT : 6 * SLOT); }
    private static final int TAB_H = 24;
    private static final int COLS = 9;
    private static final int SLOT = 18;
    private static final int KAO_ITEM_H = 18;
    private static final int KAO_COLS = 2;
    private static final int KAO_COL_W = 90;
    private static final int EMOTE_SLOT = 26;
    private static final int EMOTE_COLS = 5;

    /**
     * Emotes whose file name says they are animated, so the grid can mark them.
     * Keyed by path + last-modified because a replacement file reuses the name;
     * resolved from the extension rather than a content probe, which would
     * download every emote just to draw a badge.
     */
    private static final java.util.Map<String, Boolean> EMOTE_ANIMATED = new java.util.HashMap<>();

    private static boolean isAnimatedEmote(java.io.File f) {
        String key = f.getPath() + "|" + f.lastModified();
        Boolean cached = EMOTE_ANIMATED.get(key);
        if (cached != null) return cached;
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        boolean animated = n.endsWith(".gif") || n.endsWith(".webp") || n.endsWith(".apng");
        if (EMOTE_ANIMATED.size() > 256) EMOTE_ANIMATED.clear();
        EMOTE_ANIMATED.put(key, animated);
        return animated;
    }


    // 面板宽度自适应：聊天面板按固定物理宽设计（6x 时 panelW 收缩到 ~166），
    // 表情面板若固定 170 逻辑宽会反超面板 → clamp 边界反转 → 溢出屏幕左边。
    // 收缩到 panelW-4（保证 clamp 右界 ≥ 左界），最小 100。
    private static int fitWidth(int natural, int panelW) {
        return ComposerLayout.popupWidth(natural, panelW);
    }

    // 表情列数随实际宽度收缩（SLOT 不变）
    private static int gridCols(int pw) {
        return Math.max(1, (pw - UiTokens.LG) / SLOT);
    }

    /** Grid column for a click, or -1 when the point lands in the panel's own
     *  padding band on either edge. Plain integer division maps that band onto
     *  column 0 or onto the next row's first cell, which inserted the wrong
     *  emote on narrow panels. */
    static int gridColumn(int mx, int px, int cellSize, int cols) {
        if (cellSize <= 0 || cols <= 0) return -1;
        int col = Math.floorDiv(mx - px - UiTokens.SM, cellSize);
        return (col < 0 || col >= cols) ? -1 : col;
    }

    // 弹层 x 夹在聊天面板内且不超屏幕左右（表情/快捷/搜索共用模式）

    private static final String[] EMOTES = {
        "😀","😃","😄","😁","😆","😅","🤣","😂",
        "🙂","😉","😊","😇","🥰","😍","🤩","😘",
        "😋","😛","😜","🤪","😎","🤗","🤔","😐",
        "😢","😭","😤","😡","🥺","😴","😷","🤒",
        "🐱","🐶","🐼","🐨","🐰","🦊","🐸","🐵",
        "🐭","🐹","🐮","🦁","🐯","🐻","🐧","🐤",
        "🐴","🦄","🐝","🐞","🦋","🐙","🦀","🐠",
        "🐷","🐖",
        "❤️","🧡","💛","💚","💙","💜","🖤","💔",
        "💕","💖","💗","💘","💝","💟","❣️","💌",
        "👍","👎","👏","🙌","💪","🤝","👋","✌️",
        "🎮","🎯","🎨","🎵","🎶","🎤","🎧","🎼",
        "⭐","🌟","🔥","💧","🌈","❄️","🎉","🎊",
        "🍕","🍔","🌮","🍩","🍪","🎂","☕","🍺",
        "⬆️","⬇️","✅","❌","❓","❗","💤","💡",
        "💀","🗿","🤡","👀","💯","💢","💬","💭",
    };

    private static final String[] KAO = {
        "(｡•̀ᴗ-)✧","(๑˃̵ᴗ˂̵)و","(๑•̀ㅂ•́)و✧","(◍•ᴗ•◍)",
        "╰(*°▽°*)╯","(≧∇≦)ﾉ","(＾▽＾)","✧٩(ˊωˋ*)و✧",
        "ฅ^•ﻌ•^ฅ","(•ω•)","(￣▽￣*)","(⌒▽⌒)☆",
        "(o゜▽゜)o☆","＼(￣▽￣)／","(◔◡◔)","／(=✪ x ✪=)＼",
        "¯\\_(ツ)_/¯","(ー_ー゛)","(￢_￢)","(¬_¬)",
        "(⇀‸↼‶)","(｡ŏ_ŏ)","(・∀・)","_(:з」∠)_",
        "(╯°□°）╯︵ ┻━┻","(´;ω;｀)","Σ(°△°|||)","(◎ロ◎)",
        "(∪.∪ )...zzz",
    };

    public boolean visible;
    public int scroll;
    public int tab;

    /** Screen 注入的关闭请求钩子（播放关闭动画）；null 时直接隐藏（D07-6）。 */
    public Runnable closeRequest;

    private void requestClose() {
        if (closeRequest != null) closeRequest.run();
        else visible = false;
    }

    public void render(GuiGraphics g, int mouseX, int mouseY,
            net.minecraft.client.gui.Font font, ChatBubbleTheme.Colors c,
            int panelX, int panelW, int barTop, int iconS, int pad, float alpha) {
        if (!visible) return;
        int a255 = (int) (255 * alpha);
        boolean isKaomoji = tab == 1;
        boolean isCustom = tab == 2;
        int natural = isKaomoji ? KAO_COLS * KAO_COL_W + UiTokens.LG
            : isCustom ? EMOTE_COLS * EMOTE_SLOT + UiTokens.LG : COLS * SLOT + UiTokens.LG;
        int pw = fitWidth(natural, panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, panelHeight());

        // Tab bar
        String[] tabLabels = {
            Component.translatable("e33chat.emoji.tab_emoji").getString(),
            Component.translatable("e33chat.emoji.tab_kaomoji").getString(),
            Component.translatable("e33chat.emoji.tab_custom").getString()
        };
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        RoundRectRenderer.floatingPanel(g, px, py, pw, panelHeight(), c.popupBg(), alpha);
        for (int t = 0; t < tabLabels.length; t++) {
            int left = px + t * pw / 3, right = px + (t + 1) * pw / 3;
            boolean hot = mouseX >= left && mouseX < right && mouseY >= py && mouseY < py + TAB_H;
            float level = feedback.level(-1-t, UiFeedback.Family.ACTION, hot, tab == t);
            RoundRectRenderer.fill(g, left+UiTokens.XS, py+UiTokens.TIGHT, right-UiTokens.XS, py+TAB_H-UiTokens.TIGHT, UiFeedback.Family.ACTION.radius,
                    UiFeedback.emphasis(tab == t ? c.sidebarItemSelected() : c.sidebarItemHover(), level, alpha));
            UiLabel.centered(g, tabLabels[t], (left+right)/2, py+TAB_H/2, right-left-UiTokens.MD,
                    ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
        }
        int cy = py + TAB_H + UiTokens.HAIRLINE;
        int ch = panelHeight() - TAB_H - UiTokens.HAIRLINE;
        RoundRectRenderer.fill(g, px+UiTokens.COMPACT, cy-UiTokens.HAIRLINE, px+pw-UiTokens.COMPACT, cy, 0, ChatBubbleTheme.alphaBlend(c.divider(), a255));

        if (isKaomoji) {
            renderKaomojiList(g, mouseX, mouseY, font, c, px, cy, pw, ch, alpha);
        } else if (isCustom) {
            renderEmoteGrid(g, mouseX, mouseY, font, c, px, cy, pw, ch, alpha);
        } else {
            renderEmojiGrid(g, mouseX, mouseY, font, c, px, cy, pw, ch, gridCols(pw), alpha);
        }
    }

    private void renderEmoteGrid(GuiGraphics g, int mouseX, int mouseY,
            net.minecraft.client.gui.Font font, ChatBubbleTheme.Colors c,
            int px, int cy, int pw, int ch, float alpha) {
        int a255 = (int) (255 * alpha);
        java.util.List<java.io.File> emotes = EmoteStore.list();
        int cols = Math.max(1, (pw - UiTokens.LG) / EMOTE_SLOT);
        int n = emotes.size() + 1; // +1 add slot
        int rows = (n + cols - 1) / cols;
        int totalH = rows * EMOTE_SLOT + UiTokens.SM;
        int maxScroll = Math.max(0, totalH - ch);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        RoundRectRenderer.clip(g, px + UiTokens.HAIRLINE, cy + UiTokens.HAIRLINE, px + pw - UiTokens.HAIRLINE, cy + ch - UiTokens.HAIRLINE);
        int sy = cy + UiTokens.XS - scroll;
        for (int i = 0; i < n; i++) {
            int col = i % cols;
            int row = i / cols;
            int ex = px + UiTokens.SM + col * EMOTE_SLOT;
            int ey = sy + row * EMOTE_SLOT;
            if (ey + EMOTE_SLOT <= cy || ey >= cy + ch) continue;
            boolean hover = mouseX >= ex && mouseX <= ex + EMOTE_SLOT - 1
                && mouseY >= ey && mouseY <= ey + EMOTE_SLOT - 1;
            float level = feedback.level(i * 3 + tab, UiFeedback.Family.TOOL,
                    mouseX >= ex && mouseX < ex + EMOTE_SLOT && mouseY >= ey && mouseY < ey + EMOTE_SLOT
                            && mouseY >= cy + UiTokens.XS && mouseY < cy + ch - UiTokens.XS, false);
            RoundRectRenderer.fill(g, ex, ey, ex+EMOTE_SLOT-UiTokens.HAIRLINE, ey+EMOTE_SLOT-UiTokens.HAIRLINE, UiFeedback.Family.TOOL.radius,
                    UiFeedback.emphasis(c.sidebarItemHover(), level, alpha));
            if (i < emotes.size()) {
                java.io.File f = emotes.get(i);
                // The panel shows a still thumbnail, not the animation. A 26px
                // slot is far too small to read a GIF in, and with the frame cap
                // now at 120 an animating 32-slot grid would cost real frame time
                // and GPU memory for something nobody is looking at. Sending the
                // emote still animates in the message, where the frame is big
                // enough to matter.
                net.minecraft.resources.ResourceLocation tex = EmoteStore.texture(f);
                if (tex != null)
                    com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, tex,
                        ex + UiTokens.SM, ey + UiTokens.SM, EMOTE_SLOT - UiTokens.LG, EMOTE_SLOT - UiTokens.LG, alpha);
                else
                    UiLabel.centered(g, "?", ex+EMOTE_SLOT/2, ey+EMOTE_SLOT/2, EMOTE_SLOT-UiTokens.SM, ChatBubbleTheme.alphaBlend(c.textMuted(), a255));
                if (isAnimatedEmote(f)) {
                    UiLabel.centered(g, "GIF", com.niuqu.e33chat.render.DesktopLabels.Style.META,
                            ex+EMOTE_SLOT/2, ey+EMOTE_SLOT-UiTokens.COMPACT, EMOTE_SLOT-UiTokens.XS, ChatBubbleTheme.alphaBlend(c.textSecondary(), a255));
                }
                if (hover) {
                    RoundRectRenderer.fill(g, ex+EMOTE_SLOT-UiTokens.SECTION, ey, ex+EMOTE_SLOT, ey+UiTokens.SECTION, UiFeedback.Family.TOOL.radius,
                            ChatBubbleTheme.alphaBlend(c.popupBg(), a255));
                    RoundRectRenderer.fill(g, ex+EMOTE_SLOT-UiTokens.SECTION, ey, ex+EMOTE_SLOT, ey+UiTokens.SECTION,
                            -com.niuqu.e33chat.render.SvgIcons.id("close"), ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
                }
            } else {
                int cx = ex+EMOTE_SLOT/2, mid = ey+EMOTE_SLOT/2;
                RoundRectRenderer.fill(g, cx-UiTokens.MD, mid-UiTokens.MD, cx+UiTokens.MD, mid+UiTokens.MD,
                        -com.niuqu.e33chat.render.SvgIcons.id("plus"), ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
            }
        }
        g.disableScissor();
    }

    private void renderEmojiGrid(GuiGraphics g, int mouseX, int mouseY,
            net.minecraft.client.gui.Font font, ChatBubbleTheme.Colors c,
            int px, int cy, int pw, int ch, int cols, float alpha) {
        int a255 = (int) (255 * alpha);
        int rows = (EMOTES.length + cols - 1) / cols;
        int totalH = rows * SLOT + UiTokens.SM;
        int maxScroll = Math.max(0, totalH - ch);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        RoundRectRenderer.clip(g, px + UiTokens.HAIRLINE, cy + UiTokens.HAIRLINE, px + pw - UiTokens.HAIRLINE, cy + ch - UiTokens.HAIRLINE);
        int sy = cy + UiTokens.XS - scroll;
        for (int i = 0; i < EMOTES.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int ex = px + UiTokens.SM + col * SLOT;
            int ey = sy + row * SLOT;
            if (ey + SLOT <= cy || ey >= cy + ch) continue;
            float level = feedback.level(i * 3 + tab, UiFeedback.Family.TOOL,
                    mouseX >= ex && mouseX < ex + SLOT && mouseY >= ey && mouseY < ey + SLOT
                            && mouseY >= cy + UiTokens.XS && mouseY < cy + ch - UiTokens.XS, false);
            RoundRectRenderer.fill(g, ex, ey, ex+SLOT-UiTokens.HAIRLINE, ey+SLOT-UiTokens.HAIRLINE, UiFeedback.Family.TOOL.radius,
                    UiFeedback.emphasis(c.sidebarItemHover(), level, alpha));
            String emoji = EMOTES[i];
            UiLabel.centered(g, emoji, com.niuqu.e33chat.render.DesktopLabels.Style.EMOJI, ex+SLOT/2, ey+SLOT/2, SLOT-UiTokens.XS,
                    ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
        }
        g.disableScissor();
    }

    private void renderKaomojiList(GuiGraphics g, int mouseX, int mouseY,
            net.minecraft.client.gui.Font font, ChatBubbleTheme.Colors c,
            int px, int cy, int pw, int ch, float alpha) {
        int a255 = (int) (255 * alpha);
        int kCols = 2;
        int kColW = (pw - UiTokens.LG) / kCols;
        int totalH = ((KAO.length + kCols - 1) / kCols) * KAO_ITEM_H + UiTokens.SM;
        int maxScroll = Math.max(0, totalH - ch);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        RoundRectRenderer.clip(g, px + UiTokens.HAIRLINE, cy + UiTokens.HAIRLINE, px + pw - UiTokens.HAIRLINE, cy + ch - UiTokens.HAIRLINE);
        int sy = cy + UiTokens.XS - scroll;
        for (int i = 0; i < KAO.length; i++) {
            int col = i % kCols;
            int row = i / kCols;
            int ex = px + UiTokens.SM + col * kColW;
            int ey = sy + row * KAO_ITEM_H;
            if (ey + KAO_ITEM_H <= cy || ey >= cy + ch) continue;
            float level = feedback.level(i * 3 + tab, UiFeedback.Family.TOOL,
                    mouseX >= ex && mouseX < ex + kColW && mouseY >= ey && mouseY < ey + KAO_ITEM_H
                            && mouseY >= cy + UiTokens.XS && mouseY < cy + ch - UiTokens.XS, false);
            RoundRectRenderer.fill(g, ex, ey, ex+kColW-UiTokens.HAIRLINE, ey+KAO_ITEM_H-UiTokens.HAIRLINE, UiFeedback.Family.TOOL.radius,
                    UiFeedback.emphasis(c.sidebarItemHover(), level, alpha));
            UiLabel.centered(g, KAO[i], ex+kColW/2, ey+KAO_ITEM_H/2, kColW-UiTokens.XS,
                    ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
        }
        g.disableScissor();
    }

    public boolean contains(double x, double y, int panelX, int panelW, int barTop) {
        int natural = tab == 1 ? KAO_COLS * KAO_COL_W : tab == 2 ? EMOTE_COLS * EMOTE_SLOT : COLS * SLOT;
        return visible && new ComposerLayout.Box(ComposerLayout.popupLeft(panelX),
            ComposerLayout.popupTop(barTop, panelHeight()), fitWidth(natural + UiTokens.LG, panelW), panelHeight()).contains(x, y);
    }

    public String handleClick(int mx, int my,
            net.minecraft.client.gui.Font font, ChatBubbleTheme.Colors c,
            int panelX, int panelW, int barTop, int iconS, int pad) {
        if (!visible) return null;
        var anchor = new ComposerLayout(panelX, barTop, panelW).tool(ComposerLayout.Tool.EMOJI);

        if (anchor.contains(mx, my)) {
            requestClose();
            return "";
        }

        boolean isKaomoji = tab == 1;
        boolean isCustom = tab == 2;
        int natural = isKaomoji ? KAO_COLS * KAO_COL_W + UiTokens.LG
            : isCustom ? EMOTE_COLS * EMOTE_SLOT + UiTokens.LG : COLS * SLOT + UiTokens.LG;
        int pw = fitWidth(natural, panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, panelHeight());

        if (mx < px || mx >= px + pw || my < py || my >= py + panelHeight()) {
            requestClose();
            return null;
        }

        if (my < py + TAB_H) {
            int t = ((mx - px + 1) * 3 - 1) / pw;
            if (t >= 0 && t <= 2) { tab = t; scroll = 0; }
            return "";
        }

        int cy = py + TAB_H + UiTokens.HAIRLINE;
        if (my < cy + UiTokens.XS || my >= py + panelHeight() - UiTokens.XS) return "";
        if (isKaomoji) {
            int cw = (pw - UiTokens.LG) / KAO_COLS;
            int col = gridColumn(mx, px, cw, KAO_COLS);
            if (col < 0) return null;
            int row = (my - cy - UiTokens.XS + scroll) / KAO_ITEM_H;
            int idx = row * KAO_COLS + col;
            if (idx >= 0 && idx < KAO.length) return KAO[idx];
        } else if (isCustom) {
            int cols = Math.max(1, (pw - UiTokens.LG) / EMOTE_SLOT);
            java.util.List<java.io.File> emotes = EmoteStore.list();
            int col = gridColumn(mx, px, EMOTE_SLOT, cols);
            if (col < 0) return null;
            int row = (my - cy - UiTokens.XS + scroll) / EMOTE_SLOT;
            int idx = row * cols + col;
            if (idx < 0) return null;
            if (idx < emotes.size()) {
                java.io.File f = emotes.get(idx);
                int ex = px + UiTokens.SM + col * EMOTE_SLOT;
                int ey = cy + UiTokens.XS - scroll + row * EMOTE_SLOT;
                if (mx >= ex + EMOTE_SLOT - UiTokens.SECTION && mx <= ex + EMOTE_SLOT
                    && my >= ey && my <= ey + UiTokens.SECTION)
                    return "@EMOTE_DEL:" + f.getAbsolutePath();
                return "@EMOTE:" + f.getAbsolutePath();
            }
            if (idx == emotes.size()) return "@EMOTE_ADD";
            return null;
        } else {
            int cols = gridCols(pw);
            int col = gridColumn(mx, px, SLOT, cols);
            if (col < 0) return null;
            int row = (my - cy - UiTokens.XS + scroll) / SLOT;
            int idx = row * cols + col;
            if (idx >= 0 && idx < EMOTES.length) return EMOTES[idx];
        }
        return null;
    }

    /** @param panelW real panel width — the grid column count shrinks with it,
     *  and scroll math derived from a hardcoded width never reached the
     *  bottom of the list on narrow panels. */
    public void handleScroll(double scrollY, int panelW) {
        boolean isKaomoji = tab == 1;
        boolean isCustom = tab == 2;
        int totalH;
        if (isKaomoji) {
            totalH = ((KAO.length + KAO_COLS - 1) / KAO_COLS) * KAO_ITEM_H + UiTokens.SM;
        } else if (isCustom) {
            int cols = Math.max(1, (fitWidth(EMOTE_COLS * EMOTE_SLOT + UiTokens.LG, panelW) - UiTokens.LG) / EMOTE_SLOT);
            int rows = (EmoteStore.list().size() + 1 + cols - 1) / cols;
            totalH = rows * EMOTE_SLOT + UiTokens.SM;
        } else {
            int cols = gridCols(fitWidth(COLS * SLOT + UiTokens.LG, panelW));
            int rows = (EMOTES.length + cols - 1) / cols;
            totalH = rows * SLOT + UiTokens.SM;
        }
        int ch = panelHeight() - TAB_H - UiTokens.HAIRLINE;
        int maxScroll = Math.max(0, totalH - ch);
        scroll = Mth.clamp(scroll - (int) Math.copySign(Math.ceil(Math.abs(scrollY)), scrollY) * (isCustom ? EMOTE_SLOT : SLOT), 0, maxScroll);
    }
}
