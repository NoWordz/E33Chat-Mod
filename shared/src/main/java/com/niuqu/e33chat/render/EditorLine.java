package com.niuqu.e33chat.render;

import java.util.function.IntToDoubleFunction;

/** Map native UTF-16 cursor offsets to the same desktop glyph advances used for drawing. */
public record EditorLine(String text, float[] offsets, int start, int end, java.awt.font.TextLayout visual) {
    private EditorLine(String text, float[] offsets, int start, int end) {
        this(text, offsets, start, end, null);
    }
    EditorLine position(java.awt.font.TextLayout layout) {
        return new EditorLine(text, offsets, start, end, layout);
    }

    public static EditorLine layout(String text, int cursor, int width, IntToDoubleFunction advance) {
        return layout(text, cursor, width, 0, advance);
    }

    public static EditorLine layout(String text, int cursor, int width, int previousStart, IntToDoubleFunction advance) {
        return text.isEmpty() || text.startsWith("/") ? null : plain(text, cursor, width, previousStart, advance);
    }

    private static final java.util.regex.Pattern CLUSTER = java.util.regex.Pattern.compile("\\X");

    /** Keep UTF-16 for the native editor, but never split a grapheme in the viewport or a hit. */
    public static EditorLine desktop(String text, int cursor, int width, int previousStart,
                                     IntToDoubleFunction advance, java.util.function.ToDoubleFunction<String> measure) {
        var simple = plain(text, cursor, width, previousStart, advance);
        if (simple != null && (text.isEmpty() || simple.start() < simple.end()) && text.codePoints().noneMatch(cp -> cp >= 0x1f1e6 && cp <= 0x1f1ff)) return simple;
        width = Math.max(width, 4);
        var matcher = CLUSTER.matcher(text);
        int[] boundaries = new int[text.length()+1];
        float[] offsets = new float[text.length()+1];
        int n = 0, focus = 0, first = 0;
        while (matcher.find()) {
            int a = matcher.start(), z = matcher.end();
            double step = z - a == 1 ? advance.applyAsDouble(text.charAt(a)) : measure.applyAsDouble(matcher.group());
            if (step < 0) return null;
            java.util.Arrays.fill(offsets, a+1, z, offsets[a]);
            offsets[z] = offsets[a] + (float)step;
            boundaries[++n] = z;
            if (z <= cursor) focus = n;
            if (z <= Math.min(previousStart, cursor)) first = n;
        }
        int last = focus;
        while (first < focus && offsets[boundaries[focus]] - offsets[boundaries[first]] > width-2) first++;
        while (last < n && offsets[boundaries[last+1]] - offsets[boundaries[first]] <= width-2) last++;
        while (last == n && first > 0 && offsets[text.length()] - offsets[boundaries[first-1]] <= width-2) first--;
        if (first == last && n > 0) {
            if (first > 0) first--;
            else last++;
        }
        return new EditorLine(text, offsets, boundaries[first], boundaries[last]);
    }

    public static EditorLine plain(String text, int cursor, int width, int previousStart, IntToDoubleFunction advance) {
        if (width < 4) return null;
        float[] offsets = new float[text.length()+1];
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            int type = Character.getType(cp);
            if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK || type == Character.FORMAT
                    || (cp >= 0x1F3FB && cp <= 0x1F3FF)) return null;
            if (cp >= 0x300 && cp <= 0xFFFF && java.awt.Font.textRequiresLayout(Character.toChars(cp), 0, 1)) return null;
            double step = advance.applyAsDouble(cp);
            if (step < 0 || cp == 167 || Character.getDirectionality(cp) == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                    || Character.getDirectionality(cp) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return null;
            int next = i + Character.charCount(cp);
            if (next > i+1) offsets[i+1] = offsets[i];
            offsets[next] = offsets[i] + (float)step;
            i = next;
        }
        int start = Math.min(previousStart, cursor), end = cursor;
        if (start > 0 && start < text.length() && Character.isLowSurrogate(text.charAt(start))) start--;
        while (start < cursor && offsets[cursor]-offsets[start] > width-2) start = text.offsetByCodePoints(start, 1);
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            if (offsets[next]-offsets[start] > width-2) break;
            end = next;
        }
        while (end == text.length() && start > 0) {
            int prev = text.offsetByCodePoints(start, -1);
            if (offsets[end]-offsets[prev] > width-2) break;
            start = prev;
        }
        return new EditorLine(text, offsets, start, end);
    }
    public int x(int index) {
        int i = Math.max(start, Math.min(index, end));
        if (visual != null) return Math.round(visual.getCaretInfo(java.awt.font.TextHitInfo.leading(i-start))[0]);
        return Math.round(offsets[i] - offsets[start]);
    }
    public int hit(double dx) {
        if (visual != null) {
            int i = start + visual.hitTestChar((float)dx, 0).getInsertionIndex();
            while (i > start && offsets[i] == offsets[i-1]) i--;
            return i;
        }
        if (dx < 0 && start > 0) {
            int prev = start - 1;
            while (prev > 0 && offsets[prev-1] == offsets[prev]) prev--;
            return prev;
        }
        for (int i = start; i < end;) {
            int next = i + 1;
            while (next < end && offsets[next] == offsets[i]) next++;
            if (dx < (x(i)+x(next))*.5) return i;
            i = next;
        }
        if (dx > x(end)+3 && end < text.length()) {
            int next = end + 1;
            while (next < text.length() && offsets[next] == offsets[end]) next++;
            return next;
        }
        return end;
    }
}
