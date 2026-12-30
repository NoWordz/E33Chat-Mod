package com.niuqu.e33chat.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

public record BodyText(FormattedCharSequence delegate, BodyLayout<Style> layout) implements FormattedCharSequence {
    public boolean accept(FormattedCharSink sink) { return delegate.accept(sink); }

    public static List<FormattedCharSequence> wrap(Component p, Font font, int width) {
        return wrapLine(sink -> {
            var decoder = new LegacyRuns<Style>(sink::accept, (style, code) ->
                    style.applyLegacyFormat(net.minecraft.ChatFormatting.getByCode(code)));
            return p.visit((style, text) -> decoder.append(style, text)
                    ? java.util.Optional.<Boolean>empty() : java.util.Optional.of(false), Style.EMPTY)
                    .orElse(true) && decoder.finish();
        }, width);
    }

    public static BodyText desktop(FormattedCharSequence line) {
        if (line instanceof BodyText body) return body;
        var glyphs = new ArrayList<BodyLayout.Glyph<Style>>();
        line.accept((i, st, cp) -> {
            int visible = st.isObfuscated() && !Character.isWhitespace(cp) ? 0x2022 : cp;
            glyphs.add(new BodyLayout.Glyph<>(visible, st, UiLabel.advance(visible, st.isBold())));
            return true;
        });
        BodyLayout.clusters(glyphs, UiLabel::editorCluster);
        int[] offsets = new int[glyphs.size()+1];
        float x = 0;
        for (int i = 0; i < glyphs.size(); i++) offsets[i+1] = Math.round(x += glyphs.get(i).advance());
        return new BodyText(line, new BodyLayout<>(glyphs, offsets));
    }

    public static List<FormattedCharSequence> wrapLine(FormattedCharSequence line, int width) {
        var body = desktop(line);
        var glyphs = body.layout.glyphs();
        if (glyphs.isEmpty()) return List.of(body);
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (var layout : BodyLayout.wrap(glyphs, width)) {
            lines.add(new BodyText(sink -> {
                int index = 0;
                for (var glyph : layout.glyphs()) {
                    if (!sink.accept(index, glyph.style(), glyph.cp())) return false;
                    index += Character.charCount(glyph.cp());
                }
                return true;
            }, layout));
        }
        return lines;
    }

    /** Ellipsize before drawing, using the same advances as selection and layout. */
    public static FormattedCharSequence quote(String value, Font font, int limit) {
        String text = value.replace('\n', ' ').replace('\r', ' ');
        if (text.length() <= 512) {
            var full = wrap(Component.literal(text), font, limit);
            if (full.size() == 1 && width(full.get(0), font) <= limit) return full.get(0);
        }
        int[] cuts = BodyLayout.boundaries(text, 512);
        int low = 0, high = Math.min(256, cuts.length - 1);
        while (low < high) {
            int mid = (low + high + 1) / 2;
            int cut = cuts[mid];
            String candidate = text.substring(0, cut) + (cut < text.length() ? "..." : "");
            var lines = wrap(Component.literal(candidate), font, limit);
            if (lines.size() == 1 && width(lines.get(0), font) <= limit) low = mid;
            else high = mid - 1;
        }
        int cut = cuts[low];
        var result = wrap(Component.literal(text.substring(0, cut) + (cut < text.length() ? "..." : "")), font, limit);
        return result.isEmpty() ? Component.empty().getVisualOrderText() : result.get(0);
    }

    public static int width(FormattedCharSequence line, Font font) {
        return desktop(line).layout.prefix(Integer.MAX_VALUE);
    }

    public void tooltip(GuiGraphics g, int x, int y, int ink, int background) {
        draw(g, this, x, y, ink);
    }

    public void draw(GuiGraphics g, FormattedCharSequence decorated, int x, int y, int color) {
        draw(g, decorated, x, y, color, true);
    }

    public void draw(GuiGraphics g, FormattedCharSequence decorated, int x, int y, int color, boolean shadow) {
        var glyphs = layout.glyphs();
        List<Style> styles = decorated == this ? null : new ArrayList<>(glyphs.size());
        if (styles != null) decorated.accept((i, st, cp) -> styles.add(st));
        for (int start = 0; start < glyphs.size();) {
            Style st = styles == null ? glyphs.get(start).style() : styles.get(start);
            int end = start;
            StringBuilder run = new StringBuilder();
            do {
                run.appendCodePoint(glyphs.get(end++).cp());
            } while (end < glyphs.size() && (glyphs.get(end).continuation()
                    || st.equals(styles == null ? glyphs.get(end).style() : styles.get(end))));
            int ink = st.getColor() == null ? color : (color & 0xff000000) | (st.getColor().getValue() & 0xffffff);
            int left = x + layout.prefix(start);
            UiLabel.draw(g, run.toString(), st.isItalic() ? (st.isBold() ? DesktopLabels.Style.BOLD_ITALIC : DesktopLabels.Style.ITALIC)
                : st.isBold() ? DesktopLabels.Style.STRONG : DesktopLabels.Style.BODY,
                left, y + 4, 4096, ink, false, shadow);
            if (st.isStrikethrough()) RoundRectRenderer.rect(g, left, y + 4, x + layout.prefix(end), y + 5, ink);
            if (st.isUnderlined()) RoundRectRenderer.rect(g, left, y + 8, x + layout.prefix(end), y + 9, ink);
            start = end;
        }
    }
}
