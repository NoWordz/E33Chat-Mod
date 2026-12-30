package com.niuqu.e33chat.chat.notification;

import com.niuqu.e33chat.ChatBubbleClientSetup;
import com.niuqu.e33chat.ChatBubbleScreen;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.chat.MentionDetector;
import com.niuqu.e33chat.chat.notification.MentionNotificationBanner.NotificationType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

import java.util.*;

public class MentionNotificationController {
    public static final MentionNotificationController INSTANCE = new MentionNotificationController();

    private final Map<String, Long> recentFingerprints = new LinkedHashMap<>() {
        protected boolean removeEldestEntry(Map.Entry<String, Long> e) {
            return size() > 32;
        }
    };

    private MentionNotificationController() {}

    public void onMessageCaptured(Text content, ChatMessageStore.SenderMeta meta,
                                   int messageIndex, String replySender) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;

        String localName = mc.player.getName().getString();
        boolean requireAt = ChatBubbleClientSetup.config().mentionRequireAt();
        String text = content.getString();

        if (!MentionDetector.isMentioned(text, localName, requireAt, replySender)) return;

        boolean isOwn = (meta.senderUUID() != null && meta.senderUUID().equals(mc.player.getUuid()))
            || (meta.rawPlayerName() != null && meta.rawPlayerName().equals(localName));
        boolean chatOpen = mc.currentScreen instanceof ChatBubbleScreen;
        NotificationType type = (replySender != null && replySender.equals(localName))
            ? NotificationType.QUOTE : NotificationType.MENTION;
        boolean selfNotify = isOwn && (type == NotificationType.QUOTE
            ? ChatBubbleClientSetup.config().ownQuoteNotify()
            : ChatBubbleClientSetup.config().ownMentionNotify());

        ChatMessageStore.debugLog(() -> "[e33chat] Mention | sender="
            + (meta.rawPlayerName() != null ? meta.rawPlayerName() : "?")
            + " | chatOpen=" + chatOpen
            + " | own=" + isOwn
            + " | type=" + type
            + " | sound=" + ChatBubbleClientSetup.config().mentionSoundEnabled()
            + " | banner=" + ChatBubbleClientSetup.config().mentionBannerEnabled()
            + " | selfNotify=" + selfNotify
            + " | preview=" + text.substring(0, Math.min(40, text.length())));

        if ((!isOwn || selfNotify) && ChatBubbleClientSetup.config().mentionSoundEnabled()) {
            NotificationSoundGate.tryPlay(() -> mc.getSoundManager().play(PositionedSoundInstance.master(
                SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.25f,
                0.25f * ChatBubbleClientSetup.config().soundVolume() / 100f)));
        }

        if ((!isOwn || selfNotify) && ChatBubbleClientSetup.config().mentionBannerEnabled()) {
            enqueueDeduped(meta.senderUUID(), meta.senderName(), content, messageIndex, type);
        }
    }

    public void onWhisperReceived(UUID senderUUID, Text senderName, Text content,
                                   int messageIndex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;

        boolean chatOpen = mc.currentScreen instanceof ChatBubbleScreen;
        String senderStr = senderName.getString().replaceAll("§.", "");
        boolean isOwn = (senderUUID != null && senderUUID.equals(mc.player.getUuid()))
            || ((senderUUID == null || senderUUID.equals(new UUID(0, 0)))
                && mc.player.getName().getString().equals(senderStr));

        ChatMessageStore.debugLog(() -> "[e33chat] Whisper banner | sender=" + senderStr
            + " | chatOpen=" + chatOpen
            + " | own=" + isOwn
            + " | soundWhisper=" + ChatBubbleClientSetup.config().soundWhisper()
            + " | banner=" + ChatBubbleClientSetup.config().mentionWhisperBanner());

        boolean selfNotify = isOwn && ChatBubbleClientSetup.config().ownWhisperNotify();
        if ((!isOwn || selfNotify) && ChatBubbleClientSetup.config().soundWhisper()) {
            NotificationSoundGate.tryPlay(() -> mc.getSoundManager().play(PositionedSoundInstance.master(
                SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.25f,
                0.25f * ChatBubbleClientSetup.config().soundVolume() / 100f)));
        }

        if ((!isOwn || selfNotify) && ChatBubbleClientSetup.config().mentionWhisperBanner()) {
            enqueueDeduped(senderUUID, senderName, content, messageIndex, NotificationType.WHISPER);
        }
    }

    // System messages (server broadcasts/deaths/joins) pop the same banner as
    // @/whisper/quote; no sender name — the [系统] label is the name row.
    static boolean isCommandCursor(Text part) {
        if (part.getContent() instanceof net.minecraft.text.TranslatableTextContent tr
                && "command.context.here".equals(tr.getKey())) return true;
        for (var sibling : part.getSiblings()) if (isCommandCursor(sibling)) return true;
        return false;
    }

    public void onSystemMessage(Text content, int messageIndex) {
        if (MinecraftClient.getInstance().player == null) return;
        if (!ChatBubbleClientSetup.config().systemBannerEnabled()) return;
        // Brigadier sends the command cursor as a second component after the error.
        // Preserve both in history; only the diagnostic itself belongs in banners.
        if (isCommandCursor(content)) return;
        enqueueDeduped(new UUID(0, 0), Text.empty(), content, messageIndex,
            NotificationType.SYSTEM);
    }

    private void enqueueDeduped(UUID uuid, Text name, Text content, int index,
                                 NotificationType type) {
        String fp = type + "\0" + uuid + "\0" + name.getString() + "\0" + content.getString();
        long now = System.currentTimeMillis();
        Long last = recentFingerprints.get(fp);
        if (last != null && now - last < 1000) {
            ChatMessageStore.debugLog(() -> "[e33chat] Banner deduped | fp="
                + fp.substring(0, Math.min(40, fp.length())));
            return;
        }
        recentFingerprints.put(fp, now);
        MentionNotificationBanner.INSTANCE.enqueue(uuid, name, content, index, type);
        ChatMessageStore.debugLog(() -> "[e33chat] Banner enqueued | queueSize="
            + MentionNotificationBanner.INSTANCE.pendingCount());
    }
}
