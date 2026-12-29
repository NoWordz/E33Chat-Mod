package com.niuqu.e33chat.render;

import java.util.function.BiFunction;

/** One decoder per component visit. Keep formatting separate from the source events. */
public final class LegacyRuns<S> {
    @FunctionalInterface public interface Sink<S> { boolean accept(int index, S style, int cp); }
    private final Sink<S> sink;
    private final BiFunction<S, Character, S> apply;
    private final StringBuilder codes = new StringBuilder();
    private S pending;
    private int offset;

    public LegacyRuns(Sink<S> sink, BiFunction<S, Character, S> apply) {
        this.sink = sink;
        this.apply = apply;
    }

    public static String plain(String text) {
        if (text.indexOf('§') < 0) return text;
        StringBuilder out = new StringBuilder(text.length());
        var decoder = new LegacyRuns<Boolean>((index, style, cp) -> {
            out.appendCodePoint(cp);
            return true;
        }, (style, code) -> style);
        decoder.append(true, text);
        decoder.finish();
        return out.toString();
    }

    private S decorated(S base) {
        for (int i = 0; i < codes.length(); i++) base = apply.apply(base, codes.charAt(i));
        return base;
    }

    public boolean append(S base, String text) {
        S style = decorated(base);
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (pending != null) {
                int code = cp < 128 ? Character.toLowerCase(cp) : -1;
                int index = "0123456789abcdefklmnor".indexOf(code);
                if (index >= 0) {
                    pending = null;
                    if (index < 16 || code == 'r') codes.setLength(0);
                    if (code != 'r' && codes.indexOf(String.valueOf((char)code)) < 0) codes.append((char)code);
                    style = decorated(base);
                    continue;
                }
                if (!finish()) return false;
            }
            if (cp == '\u00a7') pending = style;
            else {
                if (!sink.accept(offset, style, cp)) return false;
                offset += Character.charCount(cp);
            }
        }
        return true;
    }

    public boolean finish() {
        S style = pending;
        pending = null;
        return style == null || sink.accept(offset++, style, '\u00a7');
    }
}
