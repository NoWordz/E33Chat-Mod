package com.niuqu.e33chat.render;
import com.niuqu.e33chat.ui.ChatSearchPanel;

import com.niuqu.e33chat.render.Appearance;
import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLayout;
import com.niuqu.e33chat.image.BracketCodec;
import com.niuqu.e33chat.render.MessageHeights;
import com.niuqu.e33chat.image.ImageEntry;
import com.niuqu.e33chat.image.ImageLoader;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.FormattedCharSequence;

import java.time.format.DateTimeFormatter;
import java.util.*;

public final class ChatMessageRenderer {

    public static final int BUBBLE_PAD_X = UiTokens.BUBBLE_PAD_X;
    public static final int BUBBLE_PAD_Y = UiTokens.BUBBLE_PAD_Y;
    static final int NAME_H = BubbleLayout.NAME_HEIGHT;
    static final int TIME_SEP_H = 14;

    // ---- Bubble size (px: target text height, 5-14, default 10) ----
    // Scales the bubble text and its frame; the sender-name row and the avatar
    // keep their size, so only the bubble content grows/shrinks.

    /** Current bubble text height in px from config, clamped to 5-14. */
    public static int bubbleSizePx() {
        return Math.max(5, Math.min(14, ChatBubbleConfig.BUBBLE_SIZE.get()));
    }

    /** Scale factor for a target text height vs the actual line height (pure, testable). */
    public static float scaleFor(int sizePx, int lineHeight) {
        return Math.max(5, Math.min(14, sizePx)) / (float) lineHeight;
    }

    /** Current bubble scale factor (target text height / vanilla-ish line height). */
    public static float bubbleScale(int lineHeight) {
        return scaleFor(bubbleSizePx(), lineHeight);
    }

    /** Wrap width in design units for a given scale (bigger bubbles wrap earlier; clamped to stay legible). */
    public static int scaledWrapWidth(int bubbleMaxW, float scale) {
        return Math.max(16, (int) (bubbleMaxW / scale));
    }

    /** Max bubble text width in design units for the current scale. */
    public static int bubbleWrapWidth(int bubbleMaxW, int lineHeight) {
        return scaledWrapWidth(bubbleMaxW, bubbleScale(lineHeight));
    }

    // Bubble-less image rendering: long-edge clamped to the panel width so
    // narrow windows/guiScale never push images off-screen; small images keep
    // their real size (never upscaled).
    public static final int EMOTE_MAX_SIZE = 32;

    private ChatMessageRenderer() {}

    // ---- Pure computation (testable) ----

    /** 组内时间窗：同一发送者间隔超过 5 分钟视为新组（07 §1.2 惯例）。 */
    static final long GROUP_TIME_MS = 5 * 60_000L;

    /** 两条消息是否同组：同一发送者（rawPlayerName 优先）+ 5 分钟窗口内 + 非系统消息。 */
    public static boolean isSameGroup(ChatMessageStore.ChatMessage prev, ChatMessageStore.ChatMessage msg) {
        if (prev == null || msg == null) return false;
        if (prev.isSystem() || msg.isSystem()) return false;
        String a = prev.rawPlayerName() != null && !prev.rawPlayerName().isEmpty()
            ? prev.rawPlayerName() : prev.senderName().getString();
        String b = msg.rawPlayerName() != null && !msg.rawPlayerName().isEmpty()
            ? msg.rawPlayerName() : msg.senderName().getString();
        if (!a.equals(b)) return false;
        return msg.time() - prev.time() <= GROUP_TIME_MS;
    }


    public static int msgHeight(ChatMessageStore.ChatMessage msg, Font font, int bubbleMaxW, int panelW) {
        return measure(msg, font, bubbleMaxW, panelW, null);
    }

    static int measure(ChatMessageStore.ChatMessage msg, Font font, int bubbleMaxW, int panelW,
                       MessageHeights<ChatMessageStore.ChatMessage, BracketCodec.ImageRef> cache) {
        int height = measureContent(msg, font, bubbleMaxW, panelW, cache);
        if (cache != null && cache.get(msg) == null) cache.put(msg, height);
        return height;
    }

    private static int measureContent(ChatMessageStore.ChatMessage msg, Font font, int bubbleMaxW, int panelW,
                                      MessageHeights<ChatMessageStore.ChatMessage, BracketCodec.ImageRef> cache) {
        if (msg.isSystem()) {
            // 与 renderBubble 系统分支同宽（panelW - PAD*2 - MESSAGE_RESERVE）：宽度不一致会让
            // 长系统消息高度算 1 行、实际画多行 → 下一条消息重叠
            List<FormattedCharSequence> lines = wrapContent(msg.content(), font, panelW - ChatLayout.PAD * 2 - UiTokens.MESSAGE_RESERVE);
            return lines.size() * font.lineHeight + UiTokens.SM;
        }
        BracketCodec.ParseResult parsed = parseImages(msg.content());
        if (msg.replyContent() == null && parsed.images().size() == 1
                && parsed.images().stream().allMatch(BracketCodec.ImageRef::emote)
                && parsed.textWithoutImages().getString().isBlank()) {
            return NAME_H + font.lineHeight + UiTokens.XS + EMOTE_MAX_SIZE + UiTokens.XS;
        }
        if (!parsed.images().isEmpty()) {
            int textH = 0;
            for (var block : parsed.blocks()) {
                if (!block.getString().isEmpty()) textH += wrapContent(block, font, bubbleMaxW).size() * font.lineHeight;
            }
            int fixed = NAME_H + textH + parsed.images().size() * UiTokens.XS;
            if (msg.replyContent() != null) fixed += font.lineHeight + UiTokens.QUOTE_EXTRA;
            if (cache != null) {
                return cache.putImages(msg, fixed, parsed.images(),
                    ref -> imageEdgeHeight(ref.url(), ref.name(), ref.emote(), panelW));
            }
            for (var ref : parsed.images()) fixed += imageEdgeHeight(ref.url(), ref.name(), ref.emote(), panelW);
            return fixed;
        }
        float s = bubbleScale(font.lineHeight);
        List<FormattedCharSequence> lines = wrapContent(parsed.textWithoutImages(), font, bubbleWrapWidth(bubbleMaxW, font.lineHeight));
        double contentH = lines.size() * font.lineHeight + BUBBLE_PAD_Y * 2;
        int replyH = msg.replyContent() == null ? 0 : UiTokens.HAIRLINE + UiTokens.quoteHeight(font.lineHeight, s);
        return NAME_H + (int) (contentH * s) + replyH;
    }

    /** Vertical gap between grouped (compact) messages: tight (gap/3), never below 2px. */
    public static int groupedGap(int messageGap) {
        return Math.max(2, messageGap / 3);
    }

    /** Grouped (compact) variant: the name row is not rendered, so its height goes.
     * System messages are never grouped (isSameGroup returns false for them). */
    public static int msgHeight(ChatMessageStore.ChatMessage msg, Font font, int bubbleMaxW, int panelW, boolean grouped) {
        int h = msgHeight(msg, font, bubbleMaxW, panelW);
        return grouped && !msg.isSystem() ? h - NAME_H : h;
    }

    /** Bubble-side parse: bracket codes stripped (or placeholder when receiving is off). */
    public static BracketCodec.ParseResult parseImages(Component c) {
        if (!ChatBubbleConfig.RECEIVE_IMAGES.get()) {
            // Receiving disabled: bracket codes render as a plain-text
            // placeholder, never downloaded (the flood limiter stays untouched).
            return new BracketCodec.ParseResult(
                BracketCodec.toPlaceholderText(c), java.util.List.of());
        }
        return BracketCodec.parseOrExtract(c);
    }

    /** Animated entry for a URL: extension-gated; content-probe only for the
     *  extension-less server media transport (e33chat://media/<id>).
     *
     *  The probe is a real download and the server rate-limits those per player,
     *  so it is paid only when the line leaves any doubt: a CICode carries the
     *  original file name, and a name ending in .jpg/.jpeg/.bmp can only come
     *  back static. Probing those burned a download slot per ordinary image —
     *  twice the quota cost — which is what made the sender's own images fail
     *  once a couple had been pasted in a row. */
    static com.niuqu.e33chat.image.AnimatedImageLoader.Entry animatedEntry(String url, String nameHint) {
        var entry = com.niuqu.e33chat.image.AnimatedImageLoader.getOrLoad(url, nameHint);
        if (entry != null) return entry;
        if (url == null || !url.startsWith("e33chat://media/")) return null;
        if (com.niuqu.e33chat.image.AnimatedImageLoader.definitivelyStill(url, nameHint)) return null;
        return com.niuqu.e33chat.image.AnimatedImageLoader.getOrLoadAny(url, nameHint);
    }

    /** Still decoding: the static ImageLoader must not win the race yet, or the
     *  GIF would freeze on its first frame forever. */
    static boolean animatedPending(
            com.niuqu.e33chat.image.AnimatedImageLoader.Entry animated) {
        return animated != null && !animated.ready() && !animated.failed() && !animated.staticImage();
    }

    /** Current animated texture + logical size, or null to fall back to the static path. */
    private static com.niuqu.e33chat.image.AnimatedImageLoader.FrameTex animatedTex(
            com.niuqu.e33chat.image.AnimatedImageLoader.Entry animated) {
        if (animated == null || !animated.ready()) return null;
        var tex = animated.texture();
        return tex == null ? null
            : new com.niuqu.e33chat.image.AnimatedImageLoader.FrameTex(tex, animated.width(), animated.height());
    }

    /** Height in px for one bubble-less image (state-dependent, panel-clamped, never upscaled). */
    public static int imageEdgeHeight(String url, String nameHint, boolean emote, int panelW) {
        int maxW = emote ? EMOTE_MAX_SIZE : BubbleLayout.imageLimit(panelW - Appearance.avatarSize() - ChatLayout.PAD * 2 - UiTokens.FRAME);
        int maxH = emote ? EMOTE_MAX_SIZE : BubbleLayout.IMAGE_HEIGHT;
        var animated = com.niuqu.e33chat.image.AnimatedImageLoader.peek(url, nameHint);
        if (animated != null && animated.ready() && animated.width() > 0 && animated.height() > 0) {
            float ratio = Math.min((float) maxW / animated.width(),
                (float) maxH / animated.height());
            ratio = Math.min(1f, ratio);
            return Math.max(1, (int) (animated.height() * ratio));
        }
        ImageEntry entry = animatedPending(animated) ? null : ImageLoader.peek(url);
        if (entry != null && entry.state() == ImageEntry.State.LOADED
                && entry.width() > 0 && entry.height() > 0) {
            float ratio = Math.min((float) maxW / entry.width(),
                (float) maxH / entry.height());
            ratio = Math.min(1f, ratio);
            return Math.max(1, (int) (entry.height() * ratio));
        }
        return maxH;
    }

    /** Truncated sender-name sequence shared by bubble and bubble-less paths. */
    private static FormattedCharSequence nameSequence(Font font, Component sn, int maxNameW) {
        var names = BodyText.wrap(sn, font, maxNameW);
        return names.size() == 1 ? names.get(0) : BodyText.quote(sn.getString(), font, maxNameW);
    }

    /** avatarSize head + hat (hat = size + 2 * AVATAR_OUTSET), direction-independent (mirrors the bubble avatar). */
    private static void drawAvatar(GuiGraphics g, ResourceLocation skin, int avatarX, int avatarY, float alpha) {
        if (alpha > 0.003f) {
            int size = Appearance.avatarSize();
            com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, skin, avatarX, avatarY, size, size,
                8.0F, 8.0F, 8, 8, 64, 64, alpha);
            int hatSize = size + 2 * UiTokens.AVATAR_OUTSET;
            int hatOff = (hatSize - size) / 2;
            com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, skin, avatarX - hatOff, avatarY - hatOff, hatSize, hatSize,
                40.0F, 8.0F, 8, 8, 64, 64, alpha);
        }
    }

    /** Bubble-less image message: name + avatar + optional text + images
     * (110 × 70 GUI units, aspect preserved, stacked vertically, direction-aligned). */
    public static void renderNoBubbleMessage(GuiGraphics g, Font font,
            ChatMessageStore.ChatMessage msg, int index, int baseY, boolean own, float alpha,
            BracketCodec.ParseResult parsed, int bubbleMaxW,
            ChatBubbleTheme.Colors c, ResourceLocation skin, int panelX, int panelW,
            List<int[]> bubbleRects, List<ClickableSpan> clickableSpans,
            List<TextSpan> textSpans, ChatTextSelection selection, boolean showAvatar) {
        int avatarX = own ? panelX + panelW - ChatLayout.PAD - Appearance.avatarSize() : panelX + ChatLayout.PAD;

        if (showAvatar && !msg.senderName().getString().isEmpty()) {
            int maxNameW = panelW - Appearance.avatarSize() - ChatLayout.PAD * 2 - UiTokens.MESSAGE_RESERVE;
            FormattedCharSequence nameSeq = nameSequence(font, msg.senderName(), maxNameW);
            int nameW = BodyText.width(nameSeq, font);
            int startX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - nameW) : (avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP);
            renderLineWithClicks(g, font, nameSeq, startX, baseY,
                ChatBubbleTheme.alphaBlend(c.textPrimary(), (int)(255 * alpha)), null,
                index, 0, TextSpan.KIND_NAME, 1f, c.panelBg(), clickableSpans, textSpans, selection, false);
        }

        // 头像顶与名字行顶对齐（2.3.16 曾改气泡顶对齐，实测回退老锚点）
        if (showAvatar) drawAvatar(g, skin, avatarX, baseY, alpha);

        int y = baseY + (showAvatar ? NAME_H : 0);
        if (msg.replyContent() != null) {
            int quoteMaxW = panelW - ChatLayout.PAD * 2 - Appearance.avatarSize() - UiTokens.MARGIN;
            String quoteText = msg.replySender() + ": " + msg.replyContent();
            var quoteDisplay = BodyText.quote(quoteText, font, quoteMaxW - UiTokens.QUOTE_RESERVE);
            int quoteW = Math.min(BodyText.width(quoteDisplay, font) + UiTokens.QUOTE_RESERVE, quoteMaxW);
            int quoteX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - quoteW) : (avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP);
            if (quoteX < panelX + ChatLayout.PAD) quoteX = panelX + ChatLayout.PAD;
            if (quoteX + quoteW > panelX + panelW - ChatLayout.PAD)
                quoteW = panelX + panelW - ChatLayout.PAD - quoteX;
            RoundRectRenderer.fill(g, quoteX, y, quoteX + quoteW, y + font.lineHeight + UiTokens.SM, ChatBubbleConfig.BUBBLE_CORNER_RADIUS.get(),
                ChatBubbleTheme.alphaBlend(c.quoteBg(), (int)(255 * alpha)));
            RoundRectRenderer.reply(g, quoteX + UiTokens.TIGHT, y + UiTokens.XS + (UiTokens.QUOTE_ICON)/2, (UiTokens.QUOTE_ICON)+UiTokens.XS, ChatBubbleTheme.alphaBlend(c.textSecondary(), (int)(255 * alpha)));
            renderLineWithClicks(g, font, quoteDisplay,
                quoteX + UiTokens.QUOTE_LABEL, y + UiTokens.XS, ChatBubbleTheme.alphaBlend(c.textSecondary(), (int)(255 * alpha)),
                null, index, 0, TextSpan.KIND_QUOTE, 1f, c.quoteBg(), clickableSpans, textSpans, selection);
            y += font.lineHeight + UiTokens.QUOTE_EXTRA;
        }
        int contentWidth = 0;
        int lineOffset = 0;
        for (int part = 0; part < parsed.blocks().size(); part++) {
            var block = parsed.blocks().get(part);
            List<FormattedCharSequence> lines = block.getString().isEmpty() ? List.of() : wrapContent(block, font, bubbleMaxW);
            int maxTextW = 0;
            for (var line : lines) maxTextW = Math.max(maxTextW, BodyText.width(line, font));
            int textX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - maxTextW) : (avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP);

            if (!lines.isEmpty()) {
                int fg = own
                    ? ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OWN_TEXT_COLOR.get(), 0xFFFFFFFF)
                    : ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OTHER_TEXT_COLOR.get(), c.textPrimary());
                Style fb = findRootClickStyle(block);
                int fgA = ChatBubbleTheme.alphaBlend(fg, (int)(255 * alpha));
                for (int li = 0; li < lines.size(); li++)
                    renderLineWithClicks(g, font, lines.get(li), textX, y + li * font.lineHeight, fgA, fb,
                        index, lineOffset + li, TextSpan.KIND_CONTENT, 1f, c.panelBg(), clickableSpans, textSpans, selection);
                y += lines.size() * font.lineHeight;
            }
            contentWidth = Math.max(contentWidth, maxTextW);
            lineOffset += lines.size();
            if (part == parsed.images().size()) break;
            var ref = parsed.images().get(part);
            int maxImgW = ref.emote() ? EMOTE_MAX_SIZE : BubbleLayout.imageLimit(panelW - Appearance.avatarSize() - ChatLayout.PAD * 2 - UiTokens.FRAME);
            int maxImgH = ref.emote() ? EMOTE_MAX_SIZE : BubbleLayout.IMAGE_HEIGHT;
            int w = maxImgW, h = maxImgH;
            var animated = animatedEntry(ref.url(), ref.name());
            var animatedFrame = animatedTex(animated);
            if (animatedFrame != null && animatedFrame.width() > 0 && animatedFrame.height() > 0) {
                float ratio = Math.min((float) maxImgW / animatedFrame.width(),
                    (float) maxImgH / animatedFrame.height());
                ratio = Math.min(1f, ratio);
                w = Math.max(1, (int) (animatedFrame.width() * ratio));
                h = Math.max(1, (int) (animatedFrame.height() * ratio));
            } else {
                ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
                if (entry != null && entry.state() == ImageEntry.State.LOADED
                        && entry.width() > 0 && entry.height() > 0) {
                    float ratio = Math.min((float) maxImgW / entry.width(),
                        (float) maxImgH / entry.height());
                    ratio = Math.min(1f, ratio); // never upscale
                    w = Math.max(1, (int) (entry.width() * ratio));
                    h = Math.max(1, (int) (entry.height() * ratio));
                }
            }
            contentWidth = Math.max(contentWidth, w);
            int imgX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - w) : (avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP);
            if (animatedFrame != null) {
                g.blit(animatedFrame.texture(), imgX, y, w, h, 0, 0,
                    animatedFrame.width(), animatedFrame.height(), animatedFrame.width(), animatedFrame.height());
            } else {
                ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
                if (entry != null && entry.state() == ImageEntry.State.LOADED && entry.textureId() != null) {
                    g.blit(entry.textureId(), imgX, y, w, h, 0, 0,
                        entry.width(), entry.height(), entry.width(), entry.height());
                } else {
                    boolean limited = entry != null && entry.state() == ImageEntry.State.FAILED
                        && entry.failure() != null && entry.failure().contains("rate limited");
                    String txt = limited
                        ? Component.translatable("e33chat.image.ratelimited").getString()
                        : entry != null && entry.state() == ImageEntry.State.FAILED
                            ? Component.translatable("e33chat.image.failed").getString()
                            : Component.translatable("e33chat.image.loading").getString();
                    UiLabel.draw(g, txt, DesktopLabels.Style.BODY, imgX, y+UiTokens.SM, w,
                        ChatBubbleTheme.alphaBlend(limited ? c.dangerText(c.panelBg()) : c.textSecondary(), (int)(255 * alpha)), false);
                }
            }
            Style st = Style.EMPTY
                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, ref.url()))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(ref.url())));
            clickableSpans.add(new ClickableSpan(imgX, y, w, h, st, ref));
            y += h + UiTokens.XS;
        }

        if (msg.duplicateCount() > 1) {
            String label = "x" + msg.duplicateCount();
            int labelW = UiLabel.bodyWidth(label);
            int lx = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - labelW - UiTokens.TIGHT) : (avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP + UiTokens.TIGHT);
            UiLabel.draw(g, label, DesktopLabels.Style.BODY, lx, baseY + NAME_H + UiTokens.XS+UiTokens.SM, UiLabel.bodyWidth(label)+UiTokens.TIGHT, ChatBubbleTheme.alphaBlend(c.duplicateLabel(), (int)(255 * alpha)), false);
        }



        // Hit-test region for avatar clicks / context menus: the message span.
        bubbleRects.add(new int[]{own ? avatarX - UiTokens.AVATAR_NAME_GAP - contentWidth             : avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP,
            baseY, contentWidth, y - baseY, index, avatarX, baseY, 0});
    }

    /** QQ-style emote: bubble-less image, max 32px, aligned by direction. */
    public static void renderEmoteMessage(GuiGraphics g, Font font,
            ChatMessageStore.ChatMessage msg, int index, int baseY, boolean own, float alpha,
            ChatBubbleTheme.Colors c, ResourceLocation skin, int panelX, int panelW,
            List<int[]> bubbleRects, List<ClickableSpan> clickableSpans,
            List<TextSpan> textSpans, ChatTextSelection selection, boolean showAvatar) {
        BracketCodec.ParseResult parsed = parseImages(msg.content());
        if (parsed.images().isEmpty()) return;
        BracketCodec.ImageRef ref = parsed.images().get(0);

        int avatarX = own ? panelX + panelW - ChatLayout.PAD - Appearance.avatarSize() : panelX + ChatLayout.PAD;
        if (showAvatar && !msg.senderName().getString().isEmpty()) {
            int maxNameW = panelW - Appearance.avatarSize() - ChatLayout.PAD * 2 - UiTokens.MESSAGE_RESERVE;
            FormattedCharSequence nameSeq = nameSequence(font, msg.senderName(), maxNameW);
            int nameW = BodyText.width(nameSeq, font);
            int startX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - nameW) : (avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP);
            renderLineWithClicks(g, font, nameSeq, startX, baseY,
                ChatBubbleTheme.alphaBlend(c.textPrimary(), (int)(255 * alpha)), null,
                index, 0, TextSpan.KIND_NAME, 1f, c.panelBg(), clickableSpans, textSpans, selection, false);
        }

        if (showAvatar) drawAvatar(g, skin, avatarX, baseY, alpha);

        int emoteY = baseY + (showAvatar ? NAME_H + UiTokens.XS : UiTokens.XS);
        int maxE = Math.max(16, Math.min(EMOTE_MAX_SIZE, panelW - Appearance.avatarSize() - ChatLayout.PAD * 2 - UiTokens.FRAME));
        int w = maxE, h = maxE;
        var animated = animatedEntry(ref.url(), ref.name());
        var animatedFrame = animatedTex(animated);
        if (animatedFrame != null && animatedFrame.width() > 0 && animatedFrame.height() > 0) {
            float ratio = Math.min((float) maxE / animatedFrame.width(), (float) maxE / animatedFrame.height());
            ratio = Math.min(1f, ratio); // never upscale
            w = Math.max(1, (int) (animatedFrame.width() * ratio));
            h = Math.max(1, (int) (animatedFrame.height() * ratio));
        } else {
            ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
            if (entry != null && entry.state() == ImageEntry.State.LOADED
                    && entry.width() > 0 && entry.height() > 0) {
                float ratio = Math.min((float) maxE / entry.width(), (float) maxE / entry.height());
                ratio = Math.min(1f, ratio); // never upscale
                w = Math.max(1, (int) (entry.width() * ratio));
                h = Math.max(1, (int) (entry.height() * ratio));
            }
        }
        int emoteX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - w) : (avatarX + Appearance.avatarSize() + UiTokens.AVATAR_GAP);
        if (animatedFrame != null) {
            g.blit(animatedFrame.texture(), emoteX, emoteY, w, h, 0, 0,
                animatedFrame.width(), animatedFrame.height(), animatedFrame.width(), animatedFrame.height());
        } else {
            ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
            if (entry != null && entry.state() == ImageEntry.State.LOADED && entry.textureId() != null) {
                g.blit(entry.textureId(), emoteX, emoteY, w, h, 0, 0,
                    entry.width(), entry.height(), entry.width(), entry.height());
            } else {
                boolean limited = entry != null && entry.state() == ImageEntry.State.FAILED
                    && entry.failure() != null && entry.failure().contains("rate limited");
                String txt = limited
                    ? Component.translatable("e33chat.image.ratelimited").getString()
                    : entry != null && entry.state() == ImageEntry.State.FAILED
                        ? Component.translatable("e33chat.image.failed").getString()
                        : Component.translatable("e33chat.image.loading").getString();
                UiLabel.draw(g, txt, DesktopLabels.Style.BODY, emoteX, emoteY+UiTokens.SM, w,
                    ChatBubbleTheme.alphaBlend(limited ? c.dangerText(c.panelBg()) : c.textSecondary(), (int)(255 * alpha)), false);
            }
        }
        Style st = Style.EMPTY
            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, ref.url()))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(ref.url())));
        clickableSpans.add(new ClickableSpan(emoteX, emoteY, w, h, st, ref));
        bubbleRects.add(new int[]{emoteX, emoteY, w, h, index, avatarX, baseY, 0});
    }

    public static String timeKey(long timeMillis, int interval) {
        if (interval <= 0) return "";
        // Epoch-minute bucket: carries the date, so a message crossing midnight
        // gets a new key and its own separator automatically
        return String.valueOf(timeMillis / (interval * 60_000L));
    }

    // WeChat-style separator: same day "15:30", other day "07-31 15:30",
    // other year "2025-12-31 15:30"
    public static String formatTime(long timeMillis) {
        return formatTime(timeMillis, false);
    }

    public static String formatTime(long timeMillis, boolean twelveHour) {
        var dt = java.time.Instant.ofEpochMilli(timeMillis)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
        java.time.LocalDate today = java.time.LocalDate.now();
        return com.niuqu.e33chat.render.ChatClock.stamp(dt, today, twelveHour);
    }

    public static Style findRootClickStyle(Component c) {
        // Only a click event on the root/wrapper style is a true "parent-level"
        // fallback. A click event buried in one sibling must NOT underline or
        // make clickable unrelated lines/segments; per-character styles already
        // carry inherited parent styles, so the recursive search is unnecessary
        // and caused whole-line underlines on system messages.
        Style s = c.getStyle();
        return s != null && s.getClickEvent() != null ? s : null;
    }

    public static int prefixWidth(FormattedCharSequence line, int count, Font font) {
        return BodyText.desktop(line).layout().prefix(count);
    }

    public static List<FormattedCharSequence> wrapContent(Component c, Font font, int width) {

        List<Component> paras = new ArrayList<>();
        MutableComponent[] cur = {Component.empty()};
        c.visit((style, text) -> {
            int start = 0;
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) == '\n') {
                    if (i > start) cur[0].append(Component.literal(text.substring(start, i)).withStyle(style));
                    paras.add(cur[0]);
                    cur[0] = Component.empty();
                    start = i + 1;
                }
            }
            if (start < text.length()) cur[0].append(Component.literal(text.substring(start)).withStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        paras.add(cur[0]);
        while (!paras.isEmpty() && paras.get(0).getString().isEmpty()) paras.remove(0);
        while (!paras.isEmpty() && paras.get(paras.size() - 1).getString().isEmpty())
            paras.remove(paras.size() - 1);
        List<FormattedCharSequence> out = new ArrayList<>();
        for (Component p : paras) out.addAll(BodyText.wrap(p, font, width));
        if (out.isEmpty()) out.addAll(BodyText.wrap(c, font, width));
        return out;
    }

    // ---- Rendering ----

    public record ClickableSpan(int x, int y, int w, int h, Style style, BracketCodec.ImageRef image) {
        ClickableSpan(int x, int y, int w, int h, Style style) {
            this(x, y, w, h, style, null);
        }

        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public static void renderLineWithClicks(GuiGraphics g, Font font, FormattedCharSequence line,
                                             int x, int y, int color,
                                             List<ClickableSpan> clickableSpans) {
        renderLineWithClicks(g, font, line, x, y, color, null, -1, -1,
            TextSpan.KIND_CONTENT, 1f, 0, clickableSpans, null, null);
    }

    public static void renderLineWithClicks(GuiGraphics g, Font font, FormattedCharSequence line,
                                             int x, int y, int color,
                                             Style fallback,
                                             List<ClickableSpan> clickableSpans) {
        renderLineWithClicks(g, font, line, x, y, color, fallback, -1, -1,
            TextSpan.KIND_CONTENT, 1f, 0, clickableSpans, null, null);
    }

    public static void renderLineWithClicks(GuiGraphics g, Font font, FormattedCharSequence line,
                                             int x, int y, int color, Style fallback,
                                             int messageIndex, int lineIndex, int kind, float scale,
                                             int backgroundRgb,
                                             List<ClickableSpan> clickableSpans,
                                             List<TextSpan> textSpans,
                                             ChatTextSelection selection) {
        renderLineWithClicks(g, font, line, x, y, color, fallback, messageIndex, lineIndex, kind,
            scale, backgroundRgb, clickableSpans, textSpans, selection, true);
    }

    /**
     * @param clickable false for lines that must never underline or register click
     *                  targets even when their styles carry a ClickEvent (the
     *                  sender-name row: the server attaches /tell click events to
     *                  names, and since c5104c40 routed names through this method
     *                  they showed an underline nobody asked for). Text selection
     *                  still works — that is the reason names go through here.
     */
    public static void renderLineWithClicks(GuiGraphics g, Font font, FormattedCharSequence source,
                                             int x, int y, int color, Style fallback,
                                             int messageIndex, int lineIndex, int kind, float scale,
                                             int backgroundRgb,
                                             List<ClickableSpan> clickableSpans,
                                             List<TextSpan> textSpans,
                                             ChatTextSelection selection, boolean clickable) {
        renderLineWithClicks(g, font, source, x, y, color, fallback, messageIndex, lineIndex, kind,
            scale, backgroundRgb, clickableSpans, textSpans, selection, clickable, true);
    }

    private static void renderLineWithClicks(GuiGraphics g, Font font, FormattedCharSequence source,
                                             int x, int y, int color, Style fallback,
                                             int messageIndex, int lineIndex, int kind, float scale,
                                             int backgroundRgb,
                                             List<ClickableSpan> clickableSpans,
                                             List<TextSpan> textSpans,
                                             ChatTextSelection selection, boolean clickable, boolean shadow) {
        FormattedCharSequence line = source;
        List<Style> styles = new ArrayList<>();
        StringBuilder textBuilder = new StringBuilder();
        line.accept((i, st, cp) -> {
            styles.add(st);
            textBuilder.appendCodePoint(cp);
            return true;
        });
        String text = textBuilder.toString();

        int[] range = null;
        int selBg = 0;
        int selFg = 0;
        if (textSpans != null && messageIndex >= 0) {
            int w = BodyText.width(line, font);
            selBg = ChatTextSelection.selectionBg();
            selFg = ChatTextSelection.selectionFg();
            textSpans.add(new TextSpan(messageIndex, lineIndex, kind,
                x, y, w, font.lineHeight, text, scale, line));
            if (selection != null) {
                range = selection.rangeFor(textSpans.get(textSpans.size() - 1));
                if (range != null) {
                    int hx = x + prefixWidth(line, range[0], font);
                    int hw = Math.max(1, prefixWidth(line, range[1], font) - prefixWidth(line, range[0], font));
                    com.niuqu.e33chat.render.RoundRectRenderer.rect(g, hx, y, hx + hw, y + font.lineHeight, selBg);
                }
            }
        }

        if (!clickable) {
            // No underline, no click target: draw the line as-is except for the
            // selection recolor, which is why the name row still comes through here.
            if (range == null) {
                BodyText.desktop(line).draw(g, line, x, y, color);
                return;
            }
            int[] idxPlain = {0};
            int[] plainRange = range;
            final int plainFg = selFg;
            FormattedCharSequence recolored = sink -> line.accept((i, st, cp) -> {
                int pos = idxPlain[0]++;
                Style out = pos >= plainRange[0] && pos < plainRange[1]
                    ? st.withColor(net.minecraft.network.chat.TextColor.fromRgb(plainFg)) : st;
                return sink.accept(i, out, cp);
            });
            BodyText.desktop(line).draw(g, recolored, x, y, color);
            return;
        }

        int beforeCount = clickableSpans.size();
        int runStart = -1;
        Style runStyle = null;
        List<int[]> clickableCharRanges = new ArrayList<>();
        for (int idx = 0; idx <= styles.size(); idx++) {
            Style st = idx < styles.size() ? styles.get(idx) : null;
            boolean runClickable = st != null && (st.getClickEvent() != null || st.getHoverEvent() != null);
            if (runStyle == null) {
                if (runClickable) { runStart = idx; runStyle = st; }
            } else if (!runClickable || !st.equals(runStyle)) {
                int x0 = prefixWidth(line, runStart, font);
                int x1 = prefixWidth(line, idx, font);
                clickableSpans.add(new ClickableSpan(x + x0, y, x1 - x0, font.lineHeight, runStyle));
                clickableCharRanges.add(new int[]{runStart, idx});
                runStart = runClickable ? idx : -1;
                runStyle = runClickable ? st : null;
            }
        }

        // 父级 ClickEvent 合并：整行无可点击 span 时全行继承；已有 span 时，把缺
        // ClickEvent 的（仅 hover）span 补上父级 ClickEvent（issue #9，Mod 消息兼容）
        if (fallback != null && fallback.getClickEvent() != null) {
            if (clickableSpans.size() == beforeCount) {
                clickableSpans.add(new ClickableSpan(x, y, BodyText.width(line, font), font.lineHeight,
                    fallback.withUnderlined(true)));
                clickableCharRanges.add(new int[]{0, styles.size()});
            } else {
                for (int i = beforeCount; i < clickableSpans.size(); i++) {
                    ClickableSpan s = clickableSpans.get(i);
                    if (s.style().getClickEvent() == null) {
                        clickableSpans.set(i, new ClickableSpan(s.x(), s.y(), s.w(), s.h(),
                            s.style().withClickEvent(fallback.getClickEvent())));
                    }
                }
            }
        }

        // 下划线按“字符级是否有 ClickEvent”逐字标注。line.accept 的 i 是每个
        // 样式段内部的字符下标（会重复从 0 开始），不能直接当 styles 下标；
        // 用运行序号 idx 映射到 hasClickEvent，避免错位/整行下划线。
        if (range == null && clickableCharRanges.isEmpty()) {
            BodyText.desktop(line).draw(g, line, x, y, color, shadow);
            return;
        }
        int styleLen = styles.size();
        boolean[] hasClickEvent = new boolean[styleLen];
        for (int ri = 0; ri < clickableCharRanges.size(); ri++) {
            int spanIdx = beforeCount + ri;
            if (spanIdx < clickableSpans.size()
                && clickableSpans.get(spanIdx).style().getClickEvent() != null) {
                int[] r = clickableCharRanges.get(ri);
                for (int i = r[0]; i < r[1]; i++) hasClickEvent[i] = true;
            }
        }

        int[] idx = {0};
        int[] selectionRange = range;
        int selectionFg = selFg;
        FormattedCharSequence decorated = sink -> line.accept((i, st, cp) -> {
            int pos = Math.min(idx[0]++, styleLen);
            boolean underline = pos < styleLen ? hasClickEvent[pos] : st.getClickEvent() != null;
            Style out = underline && !st.isUnderlined() ? st.withUnderlined(true) : st;
            if (selectionRange != null && pos >= selectionRange[0] && pos < selectionRange[1]) {
                out = out.withColor(net.minecraft.network.chat.TextColor.fromRgb(selectionFg));
            }
            return sink.accept(i, out, cp);
        });
        BodyText.desktop(line).draw(g, decorated, x, y, color, shadow);
    }

    public static void renderTimeSeparator(GuiGraphics g, Font font, long timeMillis, int y,
                                            int panelX, int panelW,
                                            ChatBubbleTheme.Colors c) {
        String text = formatTime(timeMillis, ChatBubbleConfig.TWELVE_HOUR.get());
        UiLabel.centered(g, text, panelX + panelW/2, y + TIME_SEP_H/2, panelW - UiTokens.FRAME, c.timeColor());
    }

    public static void renderBubble(GuiGraphics g, Font font,
                                     ChatMessageStore.ChatMessage msg, int index,
                                     int baseY, int mouseX, int mouseY,
                                     int panelX, int panelW,
                                     int ownBubbleColor, int otherBubbleColor,
                                     int ownTextColor, int otherTextColor,
                                     boolean own, int cornerRadius,
                                     ChatBubbleTheme.Colors c,
                                     ResourceLocation skin,
                                     int searchHighlightIndex,
                                     int bubbleMaxW,
                                     List<int[]> bubbleRects,
                                     List<ClickableSpan> clickableSpans,
                                     List<TextSpan> textSpans,
                                     ChatTextSelection selection,
                                     float alpha, boolean showAvatar, boolean groupedNext) {
        if (msg.isSystem()) {
            List<FormattedCharSequence> lines = wrapContent(msg.content(), font, panelW - ChatLayout.PAD * 2 - UiTokens.MESSAGE_RESERVE);
            int yy = baseY + UiTokens.XS;
            Style fb = findRootClickStyle(msg.content());
            int sysColor = ChatBubbleTheme.alphaBlend(c.textMuted(), (int)(255 * alpha));
            int beforeSys = clickableSpans.size();
            for (int li = 0; li < lines.size(); li++) {
                FormattedCharSequence line = lines.get(li);
                int lw = BodyText.width(line, font);
                renderLineWithClicks(g, font, line, panelX + (panelW - lw) / 2, yy, sysColor, fb,
                    index, li, TextSpan.KIND_CONTENT, 1f, c.panelBg(), clickableSpans, textSpans, selection);
                yy += font.lineHeight;
            }
            for (int i = beforeSys; i < clickableSpans.size(); i++) {
                net.minecraft.network.chat.HoverEvent h = clickableSpans.get(i).style().getHoverEvent();
                if (h != null && h.getAction() == net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM) {
                    try {
                        net.minecraft.network.chat.HoverEvent.ItemStackInfo info = h.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM);
                        if (info == null) continue;
                        ItemStack stack = info.getItemStack();
                        if (!stack.isEmpty()) {
                            float iconX = clickableSpans.get(i).x();
                            float iconY = clickableSpans.get(i).y();
                            g.pose().pushPose();
                            g.pose().translate(iconX, iconY, 0);
                            g.pose().scale(0.5f, 0.5f, 0.5f);
                            g.renderItem(stack, 0, 0);
                            g.pose().popPose();
                        }
                    } catch (Exception ignored) {}
                }
            }
            return;
        }

        BracketCodec.ParseResult parsed = parseImages(msg.content());

        // E33Emote-only messages render bubble-less: max 32px, aligned by direction.
        if (msg.replyContent() == null && parsed.images().size() == 1
                && parsed.images().stream().allMatch(BracketCodec.ImageRef::emote)
                && parsed.textWithoutImages().getString().isBlank()) {
            renderEmoteMessage(g, font, msg, index, baseY, own, alpha, c, skin,
                panelX, panelW, bubbleRects, clickableSpans, textSpans, selection, showAvatar);
            return;
        }
        // Any message carrying images renders bubble-less too (110 × 70 GUI units,
        // aspect preserved, stacked vertically, direction-aligned).
        if (!parsed.images().isEmpty()) {
            renderNoBubbleMessage(g, font, msg, index, baseY, own, alpha, parsed, bubbleMaxW, c, skin,
                panelX, panelW, bubbleRects, clickableSpans, textSpans, selection, showAvatar);
            return;
        }

        float s = bubbleScale(font.lineHeight);
        List<FormattedCharSequence> lines = wrapContent(parsed.textWithoutImages(), font, scaledWrapWidth(bubbleMaxW, s));
        int textW = 0;
        for (var line : lines) textW = Math.max(textW, BodyText.width(line, font));
        int bubbleW = (int) ((textW + BUBBLE_PAD_X * 2) * s);
        int bubbleH = (int) ((lines.size() * font.lineHeight + BUBBLE_PAD_Y * 2) * s);

        int avatarX, bubbleX;
        if (own) {
            avatarX = panelX + panelW - ChatLayout.PAD - Appearance.avatarSize();
            bubbleX = avatarX - BubbleLayout.AVATAR_GAP - bubbleW;
        } else {
            avatarX = panelX + ChatLayout.PAD;
            bubbleX = avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP;
        }

        int nameY = baseY;

        // Grouped (compact) message: showAvatar=false means the name row and the
        // avatar are omitted and the bubble starts at the row top (2.4.6).
        if (showAvatar && !msg.senderName().getString().isEmpty()) {
            int maxNameW = panelW - Appearance.avatarSize() - ChatLayout.PAD * 2 - UiTokens.MESSAGE_RESERVE;
            FormattedCharSequence nameSeq = nameSequence(font, msg.senderName(), maxNameW);
            int nameW = BodyText.width(nameSeq, font);
            int startX = own ? (bubbleX + bubbleW - nameW) : bubbleX;
            renderLineWithClicks(g, font, nameSeq, startX, nameY,
                ChatBubbleTheme.alphaBlend(c.textPrimary(), (int)(255 * alpha)), null,
                index, 0, TextSpan.KIND_NAME, 1f, c.panelBg(), clickableSpans, textSpans, selection, false);
        }

        int quoteTop = baseY + (showAvatar ? NAME_H - (msg.replyContent() == null ? 0 : UiTokens.HAIRLINE) : 0);
        int bubbleY = quoteTop + (msg.replyContent() == null ? 0 : UiTokens.HAIRLINE + UiTokens.quoteHeight(font.lineHeight, s));
        int avatarY = baseY;

        int bg = own ? ownBubbleColor : otherBubbleColor;
        int fg = own ? ownTextColor : otherTextColor;

        // 气泡背景：SDF 圆角（shader 数学，任何半径平滑；配置实时生效，不可被资源包覆盖）
        // 坐标已含 bubble_size 缩放，圆角半径同样按比例缩放，否则放大后圆角相对变小
        if (index == searchHighlightIndex) bg = UiFeedback.tint(bg, c.focusRing(), .25f);
        RoundRectRenderer.bubble(g, bubbleX, bubbleY, bubbleX + bubbleW, bubbleY + bubbleH,
            cornerRadius * s, ChatBubbleTheme.alphaBlend(bg, (int)(255 * alpha)),
            BubbleLayout.mode(own, !showAvatar, groupedNext, cornerRadius));

        Style fb = findRootClickStyle(msg.content());
        int fgA = ChatBubbleTheme.alphaBlend(fg, (int)(255 * alpha));
        for (int li = 0; li < lines.size(); li++) {
            // Bubble text is drawn at the pose origin; the translate must be unconditional
            // (s == 1 still needs the offset, only the scale is skipped), and clickable spans
            // are recorded in origin space then transformed back to screen space so
            // hit-testing and the visual position stay in sync at every bubble size.
            int textSX = bubbleX + Math.round((bubbleW - textW * s) / 2f);
            int textSY = bubbleY + Math.round((bubbleH - lines.size() * font.lineHeight * s) / 2f + li * font.lineHeight * s);
            int beforeLine = clickableSpans.size();
            int beforeText = textSpans.size();
            g.pose().pushPose();
            g.pose().translate(textSX, textSY, 0);
            if (s != 1f) g.pose().scale(s, s, 1f);
            renderLineWithClicks(g, font, lines.get(li), 0, 0, fgA, fb,
                index, li, TextSpan.KIND_CONTENT, s, bg, clickableSpans, textSpans, selection, true, false);
            g.pose().popPose();
            for (int i = beforeLine; i < clickableSpans.size(); i++) {
                ClickableSpan sp = clickableSpans.get(i);
                clickableSpans.set(i, new ClickableSpan(
                    textSX + (int)(sp.x() * s),
                    textSY + (int)(sp.y() * s),
                    Math.max(1, (int)(sp.w() * s)),
                    Math.max(1, (int)(sp.h() * s)),
                    sp.style()));
            }
            for (int i = beforeText; i < textSpans.size(); i++) {
                TextSpan sp = textSpans.get(i);
                textSpans.set(i, sp.withPosition(
                    textSX + (int)(sp.x() * s),
                    textSY + (int)(sp.y() * s),
                    Math.max(1, (int)(sp.w() * s)),
                    Math.max(1, (int)(sp.h() * s))));
            }
        }

        // Draw avatar (per-element alpha: vanilla blit ignores setShaderColor)
        if (showAvatar) drawAvatar(g, skin, avatarX, avatarY, alpha);

        if (msg.duplicateCount() > 1) {
            String label = "x" + msg.duplicateCount();
            int labelW = (int)(UiLabel.bodyWidth(label) * s);
            int labelX, labelY = bubbleY + (bubbleH - (int)(font.lineHeight * s)) / 2;
            if (own) labelX = bubbleX - labelW - UiTokens.TIGHT;
            else labelX = bubbleX + bubbleW + UiTokens.TIGHT;
            g.pose().pushPose();
            g.pose().translate(labelX, labelY, 0);
            if (s != 1f) g.pose().scale(s, s, 1f);
            UiLabel.draw(g, label, DesktopLabels.Style.BODY, 0, UiTokens.SM, UiLabel.bodyWidth(label)+UiTokens.TIGHT, ChatBubbleTheme.alphaBlend(c.duplicateLabel(), (int)(255 * alpha)), false);
            g.pose().popPose();
        }

        if (msg.replyContent() != null) {
            int quoteMaxW = panelW - ChatLayout.PAD * 2 - Appearance.avatarSize() - UiTokens.MARGIN;
            String quoteText = msg.replySender() + ": " + msg.replyContent();
            var quoteDisplay = BodyText.quote(quoteText, font, Math.max(8, (int)((quoteMaxW / s - UiTokens.QUOTE_RESERVE))));
            int quoteTextW = (int)(BodyText.width(quoteDisplay, font) * s);
            int quoteW = Math.min(quoteTextW + (int)(UiTokens.QUOTE_RESERVE * s), quoteMaxW);
            int quoteH = UiTokens.quoteHeight(font.lineHeight, s);
            int quoteY = quoteTop;
            int quoteX = own ? (bubbleX + bubbleW - quoteW) : bubbleX;
            if (quoteX < panelX + ChatLayout.PAD) quoteX = panelX + ChatLayout.PAD;
            if (quoteX + quoteW > panelX + panelW - ChatLayout.PAD)
                quoteW = panelX + panelW - ChatLayout.PAD - quoteX;
            // 引用块：SDF 圆角（随 bubble_size 缩放）
            RoundRectRenderer.inset(g, quoteX, quoteY, quoteX + quoteW, quoteY + quoteH, cornerRadius * s, ChatBubbleTheme.alphaBlend(c.quoteBg(), (int)(255 * alpha)));
            RoundRectRenderer.reply(g, quoteX + (int)(UiTokens.TIGHT*s), quoteY + (int)(UiTokens.XS*s) + (Math.max(1,(int)(UiTokens.QUOTE_ICON*s)))/2, (Math.max(1,(int)(UiTokens.QUOTE_ICON*s)))+UiTokens.XS, ChatBubbleTheme.alphaBlend(c.textSecondary(), (int)(255 * alpha)));
            int beforeText = textSpans.size();
            g.pose().pushPose();
            g.pose().translate(quoteX + (int)(UiTokens.QUOTE_LABEL * s), quoteY + (int)(UiTokens.XS * s), 0);
            if (s != 1f) g.pose().scale(s, s, 1f);
            renderLineWithClicks(g, font, quoteDisplay,
                0, 0, ChatBubbleTheme.alphaBlend(c.textSecondary(), (int)(255 * alpha)), null,
                index, 0, TextSpan.KIND_QUOTE, s, c.quoteBg(), clickableSpans, textSpans, selection);
            g.pose().popPose();
            for (int i = beforeText; i < textSpans.size(); i++) {
                TextSpan sp = textSpans.get(i);
                textSpans.set(i, sp.withPosition(
                    quoteX + (int)(UiTokens.QUOTE_LABEL * s) + (int)(sp.x() * s),
                    quoteY + (int)(UiTokens.XS * s) + (int)(sp.y() * s),
                    Math.max(1, (int)(sp.w() * s)),
                    Math.max(1, (int)(sp.h() * s))));
            }
        }

        bubbleRects.add(new int[]{bubbleX, bubbleY, bubbleW, bubbleH, index, avatarX, baseY, 0});


    }
}
