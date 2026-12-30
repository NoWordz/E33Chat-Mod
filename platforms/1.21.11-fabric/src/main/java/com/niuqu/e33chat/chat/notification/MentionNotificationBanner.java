package com.niuqu.e33chat.chat.notification;

import com.niuqu.e33chat.render.UiLabel;
import com.mojang.authlib.GameProfile;
import com.niuqu.e33chat.render.BannerMotion;
import com.niuqu.e33chat.render.AnimationStyle;
import com.niuqu.e33chat.render.Appearance;
import com.niuqu.e33chat.ChatBubbleClientSetup;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.ChatBubbleScreen;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.render.BodyText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.*;

public class MentionNotificationBanner {
    public static final MentionNotificationBanner INSTANCE = new MentionNotificationBanner();

    public enum NotificationType { MENTION, QUOTE, WHISPER, SYSTEM }

    private static final long VISIBLE_MS_PERIOD = 1000;
    private static final int AVATAR = 24;
    private static final int AVATAR_HAT = AVATAR + 2 * UiTokens.AVATAR_OUTSET;
    private static final int AVATAR_X = UiTokens.COMPACT + UiTokens.edge(AVATAR_HAT, AVATAR);
    private static final int TEXT_X = AVATAR_X + AVATAR + UiTokens.MD;
    private static final int TEXT_X_PLAIN = UiTokens.COMPACT;   // no-avatar banners (system) start text flush left
    private static final int MAX_TEXT_W = 170;   // fixed content-area width cap for every banner
    private static final int BANNER_H = 36;
    private static final int MAX_MSG_LINES = 2;
    private static final float COMPACT_SCALE = 0.75f;
    // Mobile-style overlap: each newer banner covers the top half of the banner
    // below it, so older banners peek out from behind like a notification stack.
    private static final float STACK_OVERLAP = 0.5f;
    private static final UUID NIL_UUID = new UUID(0, 0);

    /** Newest first. */
    private final List<ActiveBanner> banners = new ArrayList<>();
    private final List<ExitingBanner> exiting = new ArrayList<>();

    private static final Map<UUID, Identifier> skinCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Identifier> eldest) {
            return size() > 256;
        }
    };

    private MentionNotificationBanner() {}

    public void enqueue(UUID senderUUID, Text senderName, Text content,
                        int messageIndex, NotificationType type) {
        MinecraftClient mc = MinecraftClient.getInstance();

        var prefix = switch (type) {
            case MENTION -> Text.translatable("e33chat.banner.mention");
            case QUOTE -> Text.translatable("e33chat.banner.quote");
            case WHISPER -> Text.translatable("e33chat.banner.whisper");
            case SYSTEM -> Text.translatable("e33chat.banner.system");
        };
        // Keep the label separate so the sender retains its own style.
        var labelStyle = net.minecraft.text.Style.EMPTY.withBold(true).withColor(Appearance.snapshot().focusRing() & 0xffffff);
        Text labeledName = Text.empty().append(prefix.setStyle(labelStyle)).append(senderName);

        // System banners carry no sender — plain text, no avatar, flush text start.
        // [系统] 标签与第一行内容同行，内容宽度预算扣掉标签宽，避免同行溢出横幅
        boolean hasAvatar = type != NotificationType.SYSTEM;
        int textOriginX = hasAvatar ? TEXT_X : TEXT_X_PLAIN;
        int maxTextW = Math.min(MAX_TEXT_W, com.niuqu.e33chat.render.ChatBubbleHudOverlay.hudViewport().width() - textOriginX - UiTokens.COMPACT);
        var nameSeq = preview(BodyText.wrap(labeledName, mc.textRenderer, maxTextW), maxTextW, 1).get(0);
        int contentMaxW = hasAvatar ? maxTextW : Math.max(40, maxTextW - BodyText.width(nameSeq, mc.textRenderer));
        var msgLines = preview(BodyText.wrap(content, mc.textRenderer, contentMaxW), contentMaxW, MAX_MSG_LINES);

        int textW = BodyText.width(nameSeq, mc.textRenderer);
        for (var line : msgLines) textW = Math.max(textW, BodyText.width(line, mc.textRenderer));
        if (!hasAvatar && !msgLines.isEmpty()) {
            // 纯文本：[系统] 与第一行内容并排，横幅宽度按合并行算
            textW = Math.max(textW, BodyText.width(nameSeq, mc.textRenderer) + BodyText.width(msgLines.get(0), mc.textRenderer));
        }
        int bannerW = textOriginX + textW + UiTokens.COMPACT;
        // 高度：头像横幅固定 36（装名字+内容+头像）；纯文本系统横幅按行数紧凑
        // （上下各 5px 边距），1 行 ~20 / 2 行 ~30，不再留大片空白
        int bannerH = hasAvatar ? BANNER_H
            : mc.textRenderer.fontHeight * msgLines.size() + UiTokens.SECTION;

        PendingBanner pb = new PendingBanner(senderUUID, senderName, content, messageIndex,
            type, hasAvatar, nameSeq, msgLines, textW, bannerW, bannerH);
        addBanner(pb);
    }

    public int pendingCount() { return banners.size() + exiting.size(); }

    public void tick() {
        long now = net.minecraft.util.Util.getMeasuringTimeMs();

        // Natural expiry: snapshot every current position, remove expired banners,
        // then let the remaining ones push up to fill the gaps.
        List<ActiveBanner> expired = new ArrayList<>();
        for (ActiveBanner b : banners) {
            if (now >= b.totalVisibleMs) expired.add(b);
        }
        if (!expired.isEmpty()) {
            for (ActiveBanner b : banners) {
                var frame = current(b, now);
                b.fromY = frame.y();
                b.fromScale = frame.scale();
            }
            for (ActiveBanner b : expired) {
                float y = b.fromY;
                float scale = b.fromScale;
                banners.remove(b);
                exiting.add(new ExitingBanner(b.data, now, y, scale));
            }
            for (ActiveBanner b : banners) {
                b.enterStartMs = -1;
                b.pushStartMs = now;
            }
        }

        if (style() != AnimationStyle.NONE) exiting.removeIf(e -> now - e.startMs >= BannerMotion.EXIT_MS);
        else exiting.clear();

        if (!banners.isEmpty() || !exiting.isEmpty()) {
            ChatMessageStore.debugLog(() -> "[e33chat] Banner stack | visible=" + banners.size()
                + " | exiting=" + exiting.size());
        }
    }

    public void render(DrawContext g, int screenW, int screenH) {
        if (!ChatBubbleClientSetup.config().mentionBannerEnabled()) return;
        if (banners.isEmpty() && exiting.isEmpty()) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        long now = net.minecraft.util.Util.getMeasuringTimeMs();

        for (ExitingBanner e : exiting) {
            var frame = BannerMotion.exit(style(), now - e.startMs, e.y, e.scale, e.data.bannerH);
            renderBanner(g, e.data, screenW, frame.y(), frame.scale(), frame.alpha());
        }

        // Draw oldest first so newer banners render on top and can overlap them.
        for (int i = banners.size() - 1; i >= 0; i--) {
            ActiveBanner b = banners.get(i);
            var frame = current(b, now);
            renderBanner(g, b.data, screenW, frame.y(), frame.scale(), frame.alpha());
        }
    }

    public ComposerLayout.Header header(ChatBubbleScreen chat, int screenW, int x) {
        if (ChatBubbleClientSetup.config().mentionBannerEnabled() && banners.size() + exiting.size() == 1 && ChatBubbleClientSetup.config().bannerOffsetY() == 0) {
            PendingBanner b = banners.isEmpty() ? exiting.get(0).data : banners.get(0).data;
            if (chat.panelRight() + ComposerLayout.GAP + b.bannerW > screenW)
                return chat.headerLayout(b.bannerW, b.bannerH, x);
        }
        return chat.headerLayout(0, 0, x);
    }

    private ComposerLayout.Box placement(ChatBubbleScreen chat, int screenW, PendingBanner b, int x) {
        int widest = b.bannerW;
        for (var item : banners) widest = Math.max(widest, item.data.bannerW);
        for (var item : exiting) widest = Math.max(widest, item.data.bannerW);
        if (chat.panelRight() + ComposerLayout.GAP + widest <= screenW) {
            return ComposerLayout.banner(screenW, chat.panelRight(), b.bannerW, x);
        }
        var header = header(chat, screenW, x).banner();
        if (header != null) return header;
        return ComposerLayout.stackedBanner(screenW, chat.panelLeft(), chat.panelRight(), b.bannerW, x);
    }

    /** Reserve the settled stack once, including its exit, without chasing animated positions. */
    public int messageStart(ChatBubbleScreen chat, int screenW, int top, int bottom) {
        if (!ChatBubbleClientSetup.config().mentionBannerEnabled() || banners.isEmpty() && exiting.isEmpty()) return top;
        PendingBanner first = banners.isEmpty() ? exiting.get(0).data : banners.get(0).data;
        int origin = placement(chat, screenW, first, 0).y();
        if (origin < ComposerLayout.HEADER_HEIGHT) return top;
        float edge = 0;
        for (int i = 0; i < banners.size(); i++) {
            var item = banners.get(i);
            edge = Math.max(edge, targetY(i, item) + item.data.bannerH * targetScale(i));
        }
        for (var item : exiting) edge = Math.max(edge, item.y + item.data.bannerH * item.scale);
        return Math.max(top, Math.min(bottom - ComposerLayout.ROW, origin + (int) Math.ceil(edge) + ComposerLayout.GAP));
    }

    public int currentMessageIndex() {
        return banners.isEmpty() ? -1 : banners.get(0).data.messageIndex;
    }

    private void addBanner(PendingBanner pb) {
        long now = net.minecraft.util.Util.getMeasuringTimeMs();
        int maxStack = maxStack();

        // New messages always win: drop any banners that are already exiting.
        exiting.clear();

        // Snapshot current render state before mutating the list.
        for (ActiveBanner b : banners) {
            var frame = current(b, now);
            b.fromY = frame.y();
            b.fromScale = frame.scale();
        }

        // Full stack: evict the oldest (bottom) banner.
        if (banners.size() >= maxStack && !banners.isEmpty()) {
            ActiveBanner oldest = banners.get(banners.size() - 1);
            exiting.add(new ExitingBanner(oldest.data, now, oldest.fromY, oldest.fromScale));
            banners.remove(banners.size() - 1);
        }

        ActiveBanner nb = new ActiveBanner(pb, now, now + visibleDurationMs(), now);
        banners.add(0, nb);

        // Every previously visible banner is now pushed down / compacted.
        for (ActiveBanner b : banners) {
            if (b != nb) {
                b.enterStartMs = -1;
                b.pushStartMs = now;
            }
        }
    }

    private long visibleDurationMs() {
        return (long) ChatBubbleClientSetup.config().mentionBannerDuration() * VISIBLE_MS_PERIOD;
    }

    private int maxStack() {
        Integer v = ChatBubbleClientSetup.config().bannerMaxStack();
        int value = v != null ? v : 3;
        return Math.max(1, Math.min(5, value));
    }

    private float targetY(int index, ActiveBanner b) {
        float y = ChatBubbleClientSetup.config().bannerOffsetY();
        for (int i = 0; i < index; i++) {
            ActiveBanner prev = banners.get(i);
            float prevScale = i == 0 ? 1f : COMPACT_SCALE;
            y += prev.data.bannerH * prevScale * STACK_OVERLAP;
        }
        return y;
    }

    private float targetScale(int index) {
        return index == 0 ? 1f : COMPACT_SCALE;
    }

    private static AnimationStyle style() {
        return AnimationStyle.parse(ChatBubbleClientSetup.config().bannerAnimStyle());
    }

    private BannerMotion.Frame current(ActiveBanner b, long now) {
        int index = banners.indexOf(b);
        float y = targetY(index, b);
        float scale = targetScale(index);
        if (b.pushStartMs >= 0)
            return BannerMotion.push(now - b.pushStartMs, b.fromY, b.fromScale, y, scale);
        if (index == 0 && b.enterStartMs >= 0)
            return BannerMotion.enter(style(), now - b.enterStartMs, y, b.data.bannerH);
        return new BannerMotion.Frame(y, scale, 1);
    }

    private static void drawLine(DrawContext g, OrderedText line, int x, int y, int color, boolean shadow) {
        BodyText.desktop(line).draw(g, line, x, y, color);
    }

    private void renderBanner(DrawContext g, PendingBanner b, int screenW,
                              float y, float scale, float alpha) {
        if (alpha <= 0.003f) return;
        MinecraftClient mc = MinecraftClient.getInstance();

        float bgAlphaMul = alpha * (ChatBubbleClientSetup.config().bannerOpacity() / 100f);

        var theme = Appearance.snapshot();
        int bg = theme.bannerBg();
        int cornerRadius = ChatBubbleClientSetup.config().bannerCornerRadius();

        int bannerW = b.bannerW;
        int bannerH = b.bannerH;
        int x = (screenW - bannerW) / 2 + ChatBubbleClientSetup.config().bannerOffsetX();
        if (mc.currentScreen instanceof ChatBubbleScreen chat) {
            var placement = placement(chat, screenW, b, x);
            x = placement.x();
            y += placement.y();
        }
        int iy = (int) y;

        if (scale != 1f) {
            g.getMatrices().pushMatrix();
            g.getMatrices().translate(x + bannerW / 2f, y + bannerH / 2f);
            g.getMatrices().scale(scale, scale);
            g.getMatrices().translate(-(x + bannerW / 2f), -(y + bannerH / 2f));
        }

        // Banner opacity is independent of menu glass and applies once to the material.
        RoundRectRenderer.surface(g, x, iy, x + bannerW, iy + bannerH, cornerRadius, bg | 0xff000000, bgAlphaMul);

        int textX = x + (b.hasAvatar ? TEXT_X : TEXT_X_PLAIN);
        // Compact banners show only the first content line, matching the mobile
        // notification style: avatar + title + one-line preview.
        List<OrderedText> drawLines = scale < 1f && b.msgLines.size() > 1
            ? b.msgLines.subList(0, 1) : b.msgLines;
        int nameColor, msgColor;
        if (b.hasAvatar) {
            int avatarY = iy + UiTokens.edge(bannerH, AVATAR);
            Identifier skin = getSkin(b.senderUUID, b.senderName.getString());
            drawPlayerHead(g, skin, x + AVATAR_X, avatarY, AVATAR, AVATAR_HAT, alpha);

            // Name (prefix already baked into nameSeq in enqueue)
            int nameY = iy + UiTokens.edge(bannerH, (1 + drawLines.size()) * mc.textRenderer.fontHeight + UiTokens.XS);
            int nameAlpha = (int) ((theme.textPrimary() >>> 24) * alpha);
            nameColor = (nameAlpha << 24) | (theme.textPrimary() & 0x00FFFFFF);
            drawLine(g, b.nameSeq, textX, nameY, nameColor, false);

            // Message lines
            int msgAlpha = (int) ((theme.textSecondary() >>> 24) * alpha);
            msgColor = (msgAlpha << 24) | (theme.textSecondary() & 0x00FFFFFF);
            int msgY = nameY + mc.textRenderer.fontHeight + UiTokens.XS;
            for (int i = 0; i < drawLines.size(); i++)
                drawLine(g, drawLines.get(i), textX,
                    msgY + i * mc.textRenderer.fontHeight, msgColor, false);
        } else {
            // Plain-text banner: [系统] label + content vertically centered, single row
            int nameAlpha = (int) ((theme.textPrimary() >>> 24) * alpha);
            nameColor = (nameAlpha << 24) | (theme.textPrimary() & 0x00FFFFFF);
            int msgAlpha = (int) ((theme.textSecondary() >>> 24) * alpha);
            msgColor = (msgAlpha << 24) | (theme.textSecondary() & 0x00FFFFFF);
            int lineH = mc.textRenderer.fontHeight;
            int totalH = lineH * drawLines.size();
            int textY = iy + (bannerH - totalH) / 2;
            drawLine(g, b.nameSeq, textX, textY, nameColor, false);
            int contentX = textX + BodyText.width(b.nameSeq, mc.textRenderer);
            drawLine(g, drawLines.get(0), contentX, textY, msgColor, false);
            for (int i = 1; i < drawLines.size(); i++)
                drawLine(g, drawLines.get(i), textX,
                    textY + i * lineH, msgColor, false);
        }

        if (scale != 1f) g.getMatrices().popMatrix();
    }

    private Identifier getSkin(UUID uuid, String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null && uuid != null && !uuid.equals(NIL_UUID)) {
            var info = mc.getNetworkHandler().getPlayerListEntry(uuid);
            if (info != null) return info.getSkinTextures().body().texturePath();
        }
        if (uuid != null && !uuid.equals(NIL_UUID)) {
            Identifier cached = skinCache.get(uuid);
            if (cached != null) return cached;
            SkinTextures skin = mc.getSkinProvider().supplySkinTextures(
                new GameProfile(uuid, name != null ? name : ""), false).get();
            if (skin != null && skin.body().texturePath() != null) {
                skinCache.put(uuid, skin.body().texturePath());
                return skin.body().texturePath();
            }
        }
        return DefaultSkinHelper.getSkinTextures(uuid != null ? uuid : NIL_UUID).body().texturePath();
    }

    private void drawPlayerHead(DrawContext g, Identifier skin, int x, int y,
                                 int baseSize, int hatSize, float alpha) {
        if (alpha <= 0.003f) return;
        ColoredTextureRenderer.drawWithAlpha(g, skin, x, y, baseSize, baseSize, 8.0F, 8.0F, 8, 8, 64, 64, alpha);
        int hatOff = (hatSize - baseSize) / 2;
        ColoredTextureRenderer.drawWithAlpha(g, skin, x - hatOff, y - hatOff, hatSize, hatSize, 40.0F, 8.0F, 8, 8, 64, 64, alpha);
    }



    // Clip after line breaking. Preserve colors, legacy formatting and whole graphemes.
    private static List<OrderedText> preview(List<OrderedText> lines, int width, int limit) {
        var result = new java.util.ArrayList<OrderedText>(limit);
        for (int i = 0; i < Math.min(limit, lines.size()); i++) {
            var layout = BodyText.desktop(lines.get(i)).layout();
            var glyphs = layout.glyphs();
            boolean clipped = i == limit - 1 && lines.size() > limit;
            int end = glyphs.size();
            if (clipped) {
                int budget = width - UiLabel.bodyWidth("...");
                while (end > 0 && (layout.prefix(end) > budget || (end < glyphs.size() && glyphs.get(end).continuation()))) end--;
            }
            int count = end;
            result.add(BodyText.desktop(sink -> {
                int index = 0;
                for (int k = 0; k < count; k++) {
                    var glyph = glyphs.get(k);
                    var style = glyph.style();
                    if (style.getClickEvent() != null) style = style.withUnderline(true);
                    if (!sink.accept(index, style, glyph.cp())) return false;
                    index += Character.charCount(glyph.cp());
                }
                if (clipped) for (int k = 0; k < 3; k++)
                    if (!sink.accept(index++, net.minecraft.text.Style.EMPTY, '.')) return false;
                return true;
            }));
        }
        return result;
    }

    private static final class ActiveBanner {
        final PendingBanner data;
        final long bornMs;
        final long totalVisibleMs;
        long enterStartMs;
        long pushStartMs = -1;
        float fromY;
        float fromScale;

        ActiveBanner(PendingBanner data, long bornMs, long totalVisibleMs, long enterStartMs) {
            this.data = data;
            this.bornMs = bornMs;
            this.totalVisibleMs = totalVisibleMs;
            this.enterStartMs = enterStartMs;
        }
    }

    private static final class ExitingBanner {
        final PendingBanner data;
        final long startMs;
        final float y;
        final float scale;

        ExitingBanner(PendingBanner data, long startMs, float y, float scale) {
            this.data = data;
            this.startMs = startMs;
            this.y = y;
            this.scale = scale;
        }
    }

    private record PendingBanner(UUID senderUUID, Text senderName, Text content,
                                  int messageIndex, NotificationType type, boolean hasAvatar,
                                  OrderedText nameSeq, List<OrderedText> msgLines,
                                  int textW, int bannerW, int bannerH) {}
}
