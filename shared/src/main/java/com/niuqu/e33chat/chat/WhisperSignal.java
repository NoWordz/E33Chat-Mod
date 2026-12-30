package com.niuqu.e33chat.chat;

import java.util.regex.Pattern;

/**
 * Whisper-signal keywords — the single constant source for the message
 * pipeline's whisper detection (was duplicated across ChatListenerMixin and
 * MessagePresentation, with drift between the copies).
 *
 * Consumers keep their own matching semantics: the system-chat echo check uses
 * plain substring/word-boundary matching on the whole line, while
 * hasWhisperKeywordBeforeColon adds bracket-stripping and a trailing-token
 * gate. Only the word DATA is shared here.
 */
public final class WhisperSignal {
    private WhisperSignal() {}

    /** Chinese keywords matched by plain contains(); "whisper" also covers "whispers". */
    public static final String[] ZH = {
        "悄悄", "whisper", "对你说", "私聊", "密语", "密聊", "私信", "密谈"
    };

    /** Short English words need word boundaries ("Msg: hi" is a name, "PM to X: hi" is a whisper). */
    public static final Pattern EN = Pattern.compile("\\b(?:pm|message|msg|tell)\\b");

    public static boolean containsZh(String text) {
        if (text == null) return false;
        for (String w : ZH) {
            if (text.contains(w)) return true;
        }
        return false;
    }

    private static final Pattern OUT = Pattern.compile(
        "(?i)^(?:you\\s+whisper(?:ed)?\\s+to|(?:pm|msg|tell|message)\\s+to|你悄悄地?对|你对)\\s*(.+?)(?:悄悄地?说|说)?\\s*[:：]\\s?(.*)$");

    public record Outgoing(String target, String body) {}

    public static Outgoing outgoing(String text) {
        var match = OUT.matcher(text);
        return match.matches() ? new Outgoing(match.group(1), match.group(2)) : null;
    }

    /** Separate the localized verb from names without splitting Chinese player names. */
    public static String senderZone(String header) {
        return header.strip().replaceFirst("(?i)(?:悄悄地?对你说|对你悄悄地?说|对你说|\\s+whispers(?: to you)?|\\s*-> (?:you|你)|\\s*→ (?:you|你))$", "");
    }

    /** Only an explicit sender in the header can claim a flattened private line. */
    public static String incomingHeader(String text) {
        int end = 0;
        while (end < text.length() && text.charAt(end) != ':' && text.charAt(end) != '：') end++;
        if (end == text.length() || end == 0 || text.startsWith("<")) return null;
        String header = text.substring(0, end).strip().toLowerCase(java.util.Locale.ROOT);
        if (!MessagePresentation.hasWhisperKeywordBeforeColon(header) || outgoing(text) != null) return null;
        header = header.replace("→", "->");
        if (header.contains("->") && !header.endsWith("-> you") && !header.endsWith("-> 你")) return null;
        if (header.contains("whispers to ") && !header.endsWith("whispers to you")) return null;
        return text.substring(0, end);
    }
}
