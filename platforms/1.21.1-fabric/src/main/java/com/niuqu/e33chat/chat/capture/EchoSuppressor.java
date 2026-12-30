package com.niuqu.e33chat.chat.capture;

import com.niuqu.e33chat.chat.WhisperSignal;
import com.niuqu.e33chat.store.ChatMessageStore;

/**
 * Outgoing whisper-echo suppression decision (the text-path branch that runs
 * on the system channel when the translation key is gone — NCR-converted
 * servers). The key-path branch stays inside ChatClassifier.classifyByKey for
 * now; both share the same store state machine.
 *
 * Extracted from ChatListenerMixin during the 2.3.14 restructure; behaviour
 * unchanged.
 */
public final class EchoSuppressor {
    private EchoSuppressor() {}

    /** @return true when sysText is our own outgoing whisper echo and was suppressed. */
    public static boolean trySuppressOutgoingEcho(String sysText) {
        if (!ChatMessageStore.hasPendingWhisperEcho()) return false;
        var out = WhisperSignal.outgoing(sysText.replaceAll("§.", "").trim());
        if (out == null) return false;
        net.minecraft.client.network.PlayerListEntry info = ChatClassifier.resolveOnlinePlayer(out.target());
        return com.niuqu.e33chat.store.EchoTracker.suppressOutgoing(
            info == null ? out.target() : info.getProfile().getName(), out.body());
    }
}
