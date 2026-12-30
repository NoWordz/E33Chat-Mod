package com.niuqu.e33chat.render;
import com.niuqu.e33chat.render.UiViewport;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.client.gui.DrawContext;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.render.DesktopLabels.Style;

public final class UiLabel {
    private record Texture(Identifier id, NativeImageBackedTexture handle) {}
    private static int nativePixel(int argb) {
        return (argb & 0xff00ff00) | ((argb & 0xff) << 16) | ((argb >>> 16) & 0xff);
    }
    private static int serial;
    private static final DesktopLabels<Texture> CACHE = new DesktopLabels<>(image -> {
        int w = image.getWidth(), h = image.getHeight();
        NativeImage pixels = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
            pixels.setColor(x, y, nativePixel(image.getRGB(x,y)));
        var id = Identifier.of("e33chat", "labels/" + serial++);
        var texture = new NativeImageBackedTexture(pixels);
        texture.setFilter(true, false);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
        return new Texture(id, texture);
    }, page -> MinecraftClient.getInstance().getTextureManager().destroyTexture(page.id()),
        (page, x, y, tile) -> {
            NativeImage pixels = page.handle().getImage();
            int w = tile.getWidth(), h = tile.getHeight();
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++)
                pixels.setColor(x+i, y+j, tile.getRGB(i,j) | 0xFFFFFF);
            page.handle().bindTexture();
            pixels.upload(0, x, y, x, y, w, h, true, false, false, false);
        });

    public static void centered(DrawContext g, String text, int centerX, int centerY, int limit, int argb) {
        centered(g, text, Style.META, centerX, centerY, limit, argb);
    }
    public static void centered(DrawContext g, String text, Style style, int centerX, int centerY, int limit, int argb) {
        var mc = MinecraftClient.getInstance();
        int scale = DesktopLabels.rasterScale(Math.abs(g.getMatrices().peek().getPositionMatrix().m00()) * mc.getWindow().getScaleFactor());
        var label = CACHE.run(text, style, limit, scale, argb);
        if (label != null) {
            ColoredTextureRenderer.drawGlyphs(g, label.quads(), Texture::id,
                    centerX-label.width()/2, centerY-label.height()/2, DesktopLabels.tint(text, argb), !DesktopLabels.composed(text));
        }
    }
    public static int labelWidth(String text, Style style) { return CACHE.labelWidth(text, style); }
    public static int bodyWidth(String value) {
        if (DesktopLabels.composed(value)) return (int)Math.ceil(editorCluster(value));
        double width = 0;
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            float step = UiLabel.advance(cp, false);
            width += step;
            i += Character.charCount(cp);
        }
        return (int)Math.ceil(width);
    }

    public static String fit(String text, int limit) {
        double width = 0;
        int end = 0;
        for (int next : BodyLayout.boundaries(text, 512)) {
            if (next == 0) continue;
            width += next == end+1 ? advance(text.charAt(end), false) : editorCluster(text.substring(end, next));
            if (width > limit) break;
            end = next;
        }
        return text.substring(0, end);
    }

    public static EditorLine position(EditorLine line) { return CACHE.position(line); }
    public static double editorCluster(String text) { return CACHE.editorCluster(text); }
    public static float editorAdvance(int cp) { return CACHE.editorAdvance(cp); }
    public static float advance(int cp, boolean bold) { return CACHE.advance(cp, bold); }
    public static void clear() { CACHE.clear(); }
    public static void draw(DrawContext g, String text, Style style, int x, int centerY, int limit, int argb, boolean right) {
        draw(g, text, style, x, centerY, limit, argb, right, true);
    }

    public static void draw(DrawContext g, String text, Style style, int x, int centerY, int limit, int argb, boolean right, boolean shadow) {
        if (limit < 3 || text.isBlank() || (argb >>> 24) < 4) return;
        var mc = MinecraftClient.getInstance();
        int scale = DesktopLabels.rasterScale(Math.abs(g.getMatrices().peek().getPositionMatrix().m00()) * mc.getWindow().getScaleFactor());
        var label = CACHE.run(text, style, limit, scale, argb);
        if (label != null) {
            ColoredTextureRenderer.drawGlyphs(g, label.quads(), Texture::id,
                    right ? x-label.width()+1 : x-1, centerY-label.height()/2, DesktopLabels.tint(text, argb), shadow && !DesktopLabels.composed(text));
        }
    }

    public static void tooltip(DrawContext g, java.util.List<net.minecraft.text.OrderedText> content,
                               int x, int bottom, int left, int right) {
        int pad = UiTokens.MD, row = UiTokens.XL;
        int limit = Math.min(240, right - left - 2*pad);
        if (content.isEmpty() || limit < row) return;
        var lines = new java.util.ArrayList<BodyText>();
        int width = 0;
        var window = MinecraftClient.getInstance().getWindow();
        int height = (int)(window.getHeight() / UiViewport.pixels(window.getScaleFactor()));
        outer: for (var item : content) {
            for (var part : BodyText.wrapLine(item, limit)) {
                var line = BodyText.desktop(part);
                lines.add(line);
                width = Math.max(width, line.layout().prefix(Integer.MAX_VALUE));
                if ((lines.size()+1)*row + 2*pad > height) break outer;
            }
        }
        int h = lines.size()*row + 2*pad;
        int y = bottom >= h ? bottom-h : Math.min(height-h, bottom+2*pad);
        x = Math.max(left, Math.min(x, right-width-2*pad));
        var colors = Appearance.snapshot();
        RoundRectRenderer.floatingPanel(g, x, y, width+2*pad, h, colors.popupBg(), 1f);
        for (var line : lines) {
            line.tooltip(g, x+pad, y+pad+UiTokens.XS, colors.textPrimary(), colors.popupBg());
            y += row;
        }
    }
}
