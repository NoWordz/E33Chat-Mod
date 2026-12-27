package com.niuqu.e33chat;

import com.niuqu.e33chat.render.DesktopLabels;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DesktopLabelsTest {
    @Test void composedEmojiKeepTheirColourAndOccupyOneEditorCell() {
        var labels = new DesktopLabels<BufferedImage>(image -> image, image -> {});
        for (String value : new String[]{"\ud83d\udc69\u200d\ud83d\udcbb", "\ud83c\udde8\ud83c\uddf3",
                "\ud83d\udc4d\ud83c\udffd", "1\ufe0f\u20e3", "\ud83d\udc68\u200d\ud83d\udc69\u200d\ud83d\udc67"}) {
            assertTrue(DesktopLabels.composed(value));
            assertEquals(8, labels.editorCluster(value), .01);
            var image = labels.get(value, DesktopLabels.Style.BODY, 40, 4).texture();
            assertTrue(Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()))
                    .anyMatch(c -> (c >>> 24) > 200 && Math.abs((c & 255) - ((c >>> 16) & 255)) > 40));
            String mixed = "A" + value + "B";
            var red = labels.run(mixed, DesktopLabels.Style.BODY, 80, 4, 0xffff0000);
            var blue = labels.run(mixed, DesktopLabels.Style.BODY, 80, 4, 0xff0000ff);
            assertNotSame(red.quads().get(0).texture(), blue.quads().get(0).texture());
            assertEquals(0xff123456, DesktopLabels.tint("a".repeat(520) + value, 0xff123456));
        }
    }

    @Test void narrowEmojiCellsFitTheOutlineInsteadOfDrawingIdenticalEllipses() {
        var labels = new DesktopLabels<BufferedImage>(image -> image, image -> {});
        for (int scale = 1; scale <= 4; scale++) {
            // Wide, portable glyphs force overflow even without a platform emoji face.
            int[] first = pixels(labels, "W", scale);
            int[] second = pixels(labels, "M", scale);
            assertFalse(Arrays.equals(first, second));
        }
    }

    @Test void missingPrivateGlyphDoesNotDiscardTheWholeStyledRun() {
        var labels = new DesktopLabels<BufferedImage>(image -> image, image -> {});
        assertTrue(labels.advance(0xe001, false) >= 0);
        var tile = labels.get("Hello \ue001 World", DesktopLabels.Style.ITALIC, 120, 4);
        assertNotNull(tile);
        assertTrue(tile.width() > labels.editorCluster("Hello World"));
    }

    private int[] pixels(DesktopLabels<BufferedImage> labels, String glyph, int scale) {
        var tile = labels.get(glyph, DesktopLabels.Style.EMOJI, 10, scale);
        assertNotNull(tile);
        var image = tile.texture();
        int size = 10 * scale;
        int[] pixels = image.getRGB(0, 0, size, size, null, 0, size);
        assertTrue(Arrays.stream(pixels).anyMatch(pixel -> (pixel >>> 24) > 32));
        for (int i = 0; i < size; i++) {
            assertEquals(0, pixels[i] | pixels[size*(size-1)+i] | pixels[i*size] | pixels[i*size+size-1]);
        }
        return pixels;
    }
}
