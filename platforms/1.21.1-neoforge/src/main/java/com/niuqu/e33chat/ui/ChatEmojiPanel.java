package com.niuqu.e33chat.ui;
import com.niuqu.e33chat.render.SmoothScrollPane;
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
    private int panelHeight(int barTop) {
        return ComposerLayout.gridHeight(barTop, TAB_H + UiTokens.HAIRLINE + UiTokens.SM,
                tab == 2 ? EMOTE_SLOT : SLOT, tab == 2 ? 4 : 6);
    }
    private static final int TAB_H = 24;
    private static final int SLOT = 18;
    private static final int KAO_ITEM_H = 18;
    private static final int KAO_COLS = 2;
    private static final int KAO_COL_W = 90;
    private static final int EMOTE_SLOT = 26;

    private static boolean overDelete(int mx, int my, int x, int y) {
        return mx >= x + EMOTE_SLOT - UiTokens.SECTION && mx < x + EMOTE_SLOT
                && my >= y && my < y + UiTokens.SECTION;
    }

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


    private static int panelWidth(int panelW) {
        return ComposerLayout.popupWidth(KAO_COLS * KAO_COL_W + UiTokens.LG, panelW);
    }

    private static int kaomojiCols(int pw) {
        return pw - UiTokens.LG < 2 * 68 ? 1 : KAO_COLS;
    }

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
    private final SmoothScrollPane pane = new SmoothScrollPane(net.minecraft.Util::getMillis);
    public void resetScroll() { pane.setOffset(0); }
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
        int pw = panelWidth(panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, panelHeight(barTop));

        // Tab bar
        String[] tabLabels = {
            Component.translatable("e33chat.emoji.tab_emoji").getString(),
            Component.translatable("e33chat.emoji.tab_kaomoji").getString(),
            Component.translatable("e33chat.emoji.tab_custom").getString()
        };
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        RoundRectRenderer.floatingPanel(g, px, py, pw, panelHeight(barTop), c.popupBg(), alpha);
        for (int t = 0; t < tabLabels.length; t++) {
            int left = px + t * pw / 3, right = px + (t + 1) * pw / 3;
            boolean hot = mouseX >= left && mouseX < right && mouseY >= py && mouseY < py + TAB_H;
            float level = feedback.level(-1-t, UiFeedback.Family.ACTION, hot, false);
            RoundRectRenderer.inset(g, left+UiTokens.TIGHT, py+UiTokens.TIGHT, right-UiTokens.TIGHT, py+TAB_H-UiTokens.TIGHT, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, UiTokens.TIGHT),
                    c.popupItem(tab == t, level, alpha));
            int limit = right - left - UiTokens.MD;
            String label = tabLabels[t];
            if (UiLabel.labelWidth(label, com.niuqu.e33chat.render.DesktopLabels.Style.META) > limit) {
                label = switch (t) { case 0 -> "\uD83D\uDE0A"; case 1 -> "^_^"; default -> "\uD83D\uDDBC\uFE0F"; };
            }
            UiLabel.centered(g, label, (left + right) / 2, py + TAB_H / 2, limit,
                    ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
        }
        int cy = py + TAB_H + UiTokens.HAIRLINE;
        int ch = panelHeight(barTop) - TAB_H - UiTokens.HAIRLINE;
        RoundRectRenderer.fill(g, px+UiTokens.COMPACT, cy-UiTokens.HAIRLINE, px+pw-UiTokens.COMPACT, cy, 0, ChatBubbleTheme.fade(c.divider(), alpha));

        if (isKaomoji) {
            renderKaomojiList(g, mouseX, mouseY, font, c, px, cy, pw, ch, alpha);
        } else if (isCustom) {
            renderEmoteGrid(g, mouseX, mouseY, font, c, px, cy, pw, ch, alpha);
        } else {
            renderEmojiGrid(g, mouseX, mouseY, font, c, px, cy, pw, ch, gridCols(pw), alpha);
        }
    }

    private void beginGrid(GuiGraphics g, ChatBubbleTheme.Colors c, int px, int cy, int pw, int ch,
                           int totalH, float alpha) {
        int maxScroll = Math.max(0, totalH - ch);
        pane.tick(maxScroll, com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        RoundRectRenderer.popupThumb(g, px + pw - UiTokens.TIGHT, cy + UiTokens.XS, ch - UiTokens.SM,
                pane.offset(), maxScroll, ChatBubbleTheme.fade(c.scrollbar(), alpha));
        RoundRectRenderer.clip(g, px + UiTokens.SM, cy + UiTokens.XS, px + pw - UiTokens.SM, cy + ch - UiTokens.XS);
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
        beginGrid(g, c, px, cy, pw, ch, totalH, alpha);
        int sy = cy + UiTokens.XS - pane.offset();
        for (int i = 0; i < n; i++) {
            int col = i % cols;
            int row = i / cols;
            int ex = px + UiTokens.edge(pw, cols * EMOTE_SLOT) + col * EMOTE_SLOT;
            int ey = sy + row * EMOTE_SLOT;
            if (ey + EMOTE_SLOT <= cy || ey >= cy + ch) continue;
            boolean hover = mouseX >= ex && mouseX < ex + EMOTE_SLOT
                    && mouseY >= ey && mouseY < ey + EMOTE_SLOT
                    && mouseY >= cy + UiTokens.XS && mouseY < cy + ch - UiTokens.XS;
            float level = feedback.level(i * 3 + tab, UiFeedback.Family.TOOL, hover, false);
            RoundRectRenderer.inset(g, ex, ey, ex+EMOTE_SLOT-UiTokens.HAIRLINE, ey+EMOTE_SLOT-UiTokens.HAIRLINE, UiFeedback.Family.TOOL.radius,
                    c.emphasis(c.popupHover(), level, alpha));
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
                    boolean overDelete = overDelete(mouseX, mouseY, ex, ey);
                    int deleteBg = overDelete ? c.dangerSurface(1f) : c.popupBg();
                    RoundRectRenderer.inset(g, ex+EMOTE_SLOT-UiTokens.SECTION, ey, ex+EMOTE_SLOT, ey+UiTokens.SECTION, UiFeedback.Family.TOOL.radius,
                            ChatBubbleTheme.fade(deleteBg, alpha));
                    RoundRectRenderer.inset(g, ex+EMOTE_SLOT-UiTokens.SECTION, ey, ex+EMOTE_SLOT, ey+UiTokens.SECTION,
                            -com.niuqu.e33chat.render.SvgIcons.id("close"), ChatBubbleTheme.alphaBlend(overDelete ? c.dangerText(deleteBg) : c.textSecondary(), a255));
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
        beginGrid(g, c, px, cy, pw, ch, totalH, alpha);
        int sy = cy + UiTokens.XS - pane.offset();
        for (int i = 0; i < EMOTES.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int ex = px + UiTokens.edge(pw, cols * SLOT) + col * SLOT;
            int ey = sy + row * SLOT;
            if (ey + SLOT <= cy || ey >= cy + ch) continue;
            float level = feedback.level(i * 3 + tab, UiFeedback.Family.TOOL,
                    mouseX >= ex && mouseX < ex + SLOT && mouseY >= ey && mouseY < ey + SLOT
                            && mouseY >= cy + UiTokens.XS && mouseY < cy + ch - UiTokens.XS, false);
            RoundRectRenderer.inset(g, ex, ey, ex+SLOT-UiTokens.HAIRLINE, ey+SLOT-UiTokens.HAIRLINE, UiFeedback.Family.TOOL.radius,
                    c.emphasis(c.popupHover(), level, alpha));
            String emoji = EMOTES[i];
            UiLabel.centered(g, emoji, com.niuqu.e33chat.render.DesktopLabels.Style.EMOJI, ex+SLOT/2, ey+SLOT/2, SLOT-UiTokens.SM,
                    ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
        }
        g.disableScissor();
    }

    private void renderKaomojiList(GuiGraphics g, int mouseX, int mouseY,
            net.minecraft.client.gui.Font font, ChatBubbleTheme.Colors c,
            int px, int cy, int pw, int ch, float alpha) {
        int a255 = (int) (255 * alpha);
        int kCols = kaomojiCols(pw);
        int kColW = (pw - UiTokens.LG) / kCols;
        int totalH = ((KAO.length + kCols - 1) / kCols) * KAO_ITEM_H + UiTokens.SM;
        beginGrid(g, c, px, cy, pw, ch, totalH, alpha);
        int sy = cy + UiTokens.XS - pane.offset();
        for (int i = 0; i < KAO.length; i++) {
            int col = i % kCols;
            int row = i / kCols;
            int ex = px + UiTokens.edge(pw, kCols * kColW) + col * kColW;
            int ey = sy + row * KAO_ITEM_H;
            if (ey + KAO_ITEM_H <= cy || ey >= cy + ch) continue;
            float level = feedback.level(i * 3 + tab, UiFeedback.Family.TOOL,
                    mouseX >= ex && mouseX < ex + kColW && mouseY >= ey && mouseY < ey + KAO_ITEM_H
                            && mouseY >= cy + UiTokens.XS && mouseY < cy + ch - UiTokens.XS, false);
            RoundRectRenderer.inset(g, ex, ey, ex+kColW-UiTokens.HAIRLINE, ey+KAO_ITEM_H-UiTokens.HAIRLINE, UiFeedback.Family.TOOL.radius,
                    c.emphasis(c.popupHover(), level, alpha));
            UiLabel.centered(g, KAO[i], ex+kColW/2, ey+KAO_ITEM_H/2, kColW-UiTokens.XS,
                    ChatBubbleTheme.alphaBlend(c.textPrimary(), a255));
        }
        g.disableScissor();
    }

    public boolean contains(double x, double y, int panelX, int panelW, int barTop) {
        return visible && new ComposerLayout.Box(ComposerLayout.popupLeft(panelX),
            ComposerLayout.popupTop(barTop, panelHeight(barTop)), panelWidth(panelW), panelHeight(barTop)).contains(x, y);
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
        int pw = panelWidth(panelW);
        int px = ComposerLayout.popupLeft(panelX);
        int py = ComposerLayout.popupTop(barTop, panelHeight(barTop));

        if (mx < px || mx >= px + pw || my < py || my >= py + panelHeight(barTop)) {
            requestClose();
            return null;
        }

        if (my < py + TAB_H) {
            int t = ((mx - px + 1) * 3 - 1) / pw;
            feedback.press(-1 - t, net.minecraft.Util.getMillis());
            tab = t;
            resetScroll();
            return "";
        }

        int cy = py + TAB_H + UiTokens.HAIRLINE;
        if (my < cy + UiTokens.XS || my >= py + panelHeight(barTop) - UiTokens.XS) return "";
        if (isKaomoji) {
            int cols = kaomojiCols(pw);
            int cw = (pw - UiTokens.LG) / cols;
            int col = gridColumn(mx, px + UiTokens.edge(pw, cols * cw) - UiTokens.SM, cw, cols);
            if (col < 0) return null;
            int row = (my - cy - UiTokens.XS + pane.offset()) / KAO_ITEM_H;
            int idx = row * cols + col;
            if (idx >= 0 && idx < KAO.length) {
                feedback.press(idx * 3 + tab, net.minecraft.Util.getMillis());
                return KAO[idx];
            }
        } else if (isCustom) {
            int cols = Math.max(1, (pw - UiTokens.LG) / EMOTE_SLOT);
            java.util.List<java.io.File> emotes = EmoteStore.list();
            int col = gridColumn(mx, px + UiTokens.edge(pw, cols * EMOTE_SLOT) - UiTokens.SM, EMOTE_SLOT, cols);
            if (col < 0) return null;
            int row = (my - cy - UiTokens.XS + pane.offset()) / EMOTE_SLOT;
            int idx = row * cols + col;
            if (idx < 0) return null;
            if (idx < emotes.size()) {
                java.io.File f = emotes.get(idx);
                int ex = px + UiTokens.edge(pw, cols * EMOTE_SLOT) + col * EMOTE_SLOT;
                int ey = cy + UiTokens.XS - pane.offset() + row * EMOTE_SLOT;
                if (overDelete(mx, my, ex, ey))
                    return "@EMOTE_DEL:" + f.getAbsolutePath();
                return "@EMOTE:" + f.getAbsolutePath();
            }
            if (idx == emotes.size()) return "@EMOTE_ADD";
            return null;
        } else {
            int cols = gridCols(pw);
            int col = gridColumn(mx, px + UiTokens.edge(pw, cols * SLOT) - UiTokens.SM, SLOT, cols);
            if (col < 0) return null;
            int row = (my - cy - UiTokens.XS + pane.offset()) / SLOT;
            int idx = row * cols + col;
            if (idx >= 0 && idx < EMOTES.length) {
                feedback.press(idx * 3 + tab, net.minecraft.Util.getMillis());
                return EMOTES[idx];
            }
        }
        return null;
    }

    /** @param panelW real panel width — the grid column count shrinks with it,
     *  and scroll math derived from a hardcoded width never reached the
     *  bottom of the list on narrow panels. */
    public void handleScroll(double scrollY, int panelW, int barTop) {
        boolean isKaomoji = tab == 1;
        boolean isCustom = tab == 2;
        int totalH;
        if (isKaomoji) {
            int cols = kaomojiCols(panelWidth(panelW));
            totalH = ((KAO.length + cols - 1) / cols) * KAO_ITEM_H + UiTokens.SM;
        } else if (isCustom) {
            int cols = Math.max(1, (panelWidth(panelW) - UiTokens.LG) / EMOTE_SLOT);
            int rows = (EmoteStore.list().size() + 1 + cols - 1) / cols;
            totalH = rows * EMOTE_SLOT + UiTokens.SM;
        } else {
            int cols = gridCols(panelWidth(panelW));
            int rows = (EMOTES.length + cols - 1) / cols;
            totalH = rows * SLOT + UiTokens.SM;
        }
        int ch = panelHeight(barTop) - TAB_H - UiTokens.HAIRLINE;
        int maxScroll = Math.max(0, totalH - ch);
        int pitch = isCustom ? EMOTE_SLOT : isKaomoji ? KAO_ITEM_H : SLOT;
        pane.wheel(scrollY, pitch, maxScroll, 120);
    }
}
