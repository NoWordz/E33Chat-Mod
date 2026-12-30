package com.niuqu.e33chat;

import com.niuqu.e33chat.render.DesktopLabels;
import com.niuqu.e33chat.render.EmojiResources;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DesktopLabelsTest {
    @Test void rasterScaleHandlesFractionalBubbleSizesAndMatrixNoise() {
        assertEquals(3, DesktopLabels.rasterScale(3.0000002));
        assertEquals(4, DesktopLabels.rasterScale(3.25));
        assertEquals(7, DesktopLabels.rasterScale(4 * 14 / 9.0));
    }

    @org.junit.jupiter.api.BeforeEach void installPack() throws Exception {
        var image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) image.setRGB(x, y, 0xff1234ab);
        var png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", png);
        var pack = new EmojiResources();
        for (String id : new String[]{"1f469_200d_1f4bb", "1f1e8_1f1f3", "1f44d_1f3fd", "0031_20e3",
                "1f468_200d_1f469_200d_1f467", "1f600", "2764", "2b50", "2615", "1f437", "00a9"}) {
            pack.add("emoji/" + id + ".png", () -> new java.io.ByteArrayInputStream(png.toByteArray()));
        }
        pack.apply();
    }

    @org.junit.jupiter.api.AfterEach void clearPack() { new EmojiResources().apply(); }

    @Test void noPackUsesFontsAndShipsNoEmojiArchive() {
        clearPack();
        assertNull(DesktopLabels.class.getResource("sequences.zip"));
        assertFalse(DesktopLabels.composed("😀"));
        assertFalse(DesktopLabels.composed("👩‍💻"));
        var labels = new DesktopLabels<BufferedImage>(image -> image, image -> {});
        assertNotNull(labels.get("A😀B", DesktopLabels.Style.BODY, 80, 4));
    }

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

    @Test void singleEmojiKeepColourWithoutRepaintingDigitsOrTextSymbols() {
        var labels = new DesktopLabels<BufferedImage>(image -> image, image -> {});
        for (String text : new String[]{"😀", "❤️", "⭐", "☕", "🐷"}) {
            assertTrue(DesktopLabels.composed(text), text);
            assertEquals(8, labels.editorCluster(text), .01);
            for (var style : new DesktopLabels.Style[]{DesktopLabels.Style.EMOJI, DesktopLabels.Style.EDITOR, DesktopLabels.Style.BODY}) {
                var image = labels.get(text, style, 16, 4).texture();
                assertTrue(Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()))
                        .anyMatch(c -> (c >>> 24) > 200 && Math.abs((c & 255) - ((c >>> 16) & 255)) > 40), text + style);
            }
        }
        assertFalse(DesktopLabels.composed("#123 * © ↔"));
        assertTrue(DesktopLabels.composed("©️"));
        assertEquals(8, labels.advance(0x1f600, false));
    }

    @Test void resourceReloadReplacesEmojiAndFallsBackAfterRemoval() throws Exception {
        var labels = new DesktopLabels<BufferedImage>(image -> image, image -> {});
        var resources = new EmojiResources();
        var png = new java.io.ByteArrayOutputStream();
        var test = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) test.setRGB(x, y, 0xff12ab45);
        javax.imageio.ImageIO.write(test, "png", png);
        resources.add("emoji/1f600.png", () -> new java.io.ByteArrayInputStream(png.toByteArray()));
        String wrestlers = "\ud83e\udd3c\ud83c\udffb";
        resources.add("emoji/1f93c_1f3fb.png", () -> new java.io.ByteArrayInputStream(png.toByteArray()));
        resources.add("emoji/0031.png", () -> fail("Plain digits must never load emoji images"));
        try {
            var broken = new EmojiResources();
            var attempts = new java.util.concurrent.atomic.AtomicInteger();
            broken.add("emoji/1f600.png", () -> {
                attempts.incrementAndGet();
                return new java.io.ByteArrayInputStream(new byte[]{1, 2, 3});
            });
            broken.add("emoji/1f93c_1f3fb.png", () -> new java.io.ByteArrayInputStream(new byte[0]));
            clearPack();
            var fallback = new DesktopLabels<BufferedImage>(image -> image, image -> {});
            var reference = new java.util.HashMap<Integer, int[]>();
            for (int size : new int[]{16, 20}) {
                int side = size * 4;
                var image = fallback.get("😀", DesktopLabels.Style.EMOJI, size, 4).texture();
                reference.put(size, image.getRGB(0, 0, side, side, null, 0, side));
            }
            fallback.clear();
            broken.apply();
            assertDoesNotThrow(() -> { labels.get(wrestlers, DesktopLabels.Style.EMOJI, 16, 4); });
            assertFalse(DesktopLabels.composed(wrestlers));
            for (int size : new int[]{16, 20}) {
                // The system glyph can have a transparent center. Compare the entire fallback raster.
                int side = size * 4;
                var image = labels.get("😀", DesktopLabels.Style.EMOJI, size, 4).texture();
                int[] pixels = image.getRGB(0, 0, side, side, null, 0, side);
                assertArrayEquals(reference.get(size), pixels);
                assertTrue(Arrays.stream(pixels).anyMatch(pixel -> (pixel >>> 24) == 255));
                assertTrue(Arrays.stream(pixels).noneMatch(pixel -> pixel == 0xff12ab45));
            }
            assertEquals(1, attempts.get());
            labels.clear();
            resources.apply();
            assertTrue(DesktopLabels.composed(wrestlers));
            assertEquals(0xff12ab45, labels.get(wrestlers, DesktopLabels.Style.EMOJI, 16, 4).texture().getRGB(32, 32));
            assertEquals(0xff12ab45, labels.get("😀", DesktopLabels.Style.EMOJI, 16, 4).texture().getRGB(32, 32));
            assertFalse(DesktopLabels.composed("1"));
        } finally {
            new EmojiResources().apply();
            labels.clear();
        }
        assertNotEquals(0xff12ab45, labels.get("😀", DesktopLabels.Style.EMOJI, 16, 4).texture().getRGB(32, 32));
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
