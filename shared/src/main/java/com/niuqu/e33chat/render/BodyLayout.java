package com.niuqu.e33chat.render;

import java.util.ArrayList;
import java.util.List;

/** Keep one code point per selection index. Round only cumulative distances. */
public record BodyLayout<S>(List<Glyph<S>> glyphs, int[] offsets) {
    public record Glyph<S>(int cp, S style, float advance, boolean continuation) {
        public Glyph(int cp, S style, float advance) { this(cp, style, advance, false); }
    }

    private static final java.util.regex.Pattern CLUSTER = java.util.regex.Pattern.compile("\\X");

    public static int[] boundaries(String text, int limit) {
        var matcher = CLUSTER.matcher(text);
        int[] offsets = new int[Math.min(limit, text.length())+1];
        int n = 0;
        while (matcher.find() && matcher.end() <= limit) offsets[++n] = matcher.end();
        return java.util.Arrays.copyOf(offsets, n+1);
    }

    /** Keep selection indices in code points but never break a line inside a grapheme. */
    public static <S> void clusters(List<Glyph<S>> glyphs, java.util.function.ToDoubleFunction<String> measure) {
        var text = new StringBuilder();
        for (var glyph : glyphs) text.appendCodePoint(glyph.cp);
        var matcher = CLUSTER.matcher(text);
        int index = 0;
        while (matcher.find()) {
            int count = text.codePointCount(matcher.start(), matcher.end());
            if (count > 1) {
                float width = (float)measure.applyAsDouble(matcher.group());
                for (int j = 0; j < count; j++) {
                    var g = glyphs.get(index+j);
                    glyphs.set(index+j, new Glyph<>(g.cp, g.style, j == 0 ? width : 0, j != 0));
                }
            }
            index += count;
        }
    }

    public int prefix(int count) {
        return offsets[Math.max(0, Math.min(count, offsets.length - 1))];
    }

    public static <S> List<BodyLayout<S>> wrap(List<Glyph<S>> input, int limit) {
        List<BodyLayout<S>> lines = new ArrayList<>();
        for (int start = 0; start < input.size();) {
            int end = start, boundary = start;
            float w = 0;
            while (end < input.size() && (end - start < 256 || input.get(end).continuation)) {
                var glyph = input.get(end);
                if (glyph.cp == 10) break;
                if (!glyph.continuation && end > start && w + glyph.advance > limit) {
                    if (boundary > start && !Character.isIdeographic(glyph.cp)) end = boundary;
                    break;
                }
                w += glyph.advance;
                end++;
                if ((Character.isWhitespace(glyph.cp) || Character.isIdeographic(glyph.cp))
                    && (end == input.size() || !input.get(end).continuation)) boundary = end;
            }
            int[] offsets = new int[end - start + 1];
            w = 0;
            for (int i = start; i < end; i++) {
                w += input.get(i).advance;
                offsets[i - start + 1] = Math.round(w);
            }
            lines.add(new BodyLayout<>(List.copyOf(input.subList(start, end)), offsets));
            start = end < input.size() && input.get(end).cp == 10 ? end + 1 : end;
        }
        return lines;
    }
}
