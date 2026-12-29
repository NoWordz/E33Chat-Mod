package com.niuqu.e33chat;

import com.niuqu.e33chat.image.ImageBounds;
import com.niuqu.e33chat.image.UploadDraft;
import com.niuqu.e33chat.render.MessageHeights;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImagePipelineTest {
    @Test void validateEachFrameAgainstRemainingBudget() {
        assertTrue(ImageBounds.fits(4096, 4096, 4096, 16777216));
        assertFalse(ImageBounds.fits(4097, 1, 4096, 16777216));
        assertFalse(ImageBounds.fits(512, 512, 512, 262143));
        assertFalse(ImageBounds.fits(0, 1, 512, 262144));
        assertFalse(ImageBounds.fits(65536, 65536, 65536, Integer.MAX_VALUE));
    }

    @Test void lateUploadCannotReplaceAnotherLocalTagOrTruncateNewText() {
        String next = "new [[CICode,url=file://second.png]]";
        String first = "[[CICode,url=https://example.invalid/$1.png]]";
        assertEquals(next + " " + first, UploadDraft.append(next, first));
        assertEquals(first, UploadDraft.append("", first));
        assertNull(UploadDraft.append("x".repeat(256), first));
    }
    @Test void imageResizeKeepsTextAndCountsRepeatedImagesByIdentity() {
        var heights = new MessageHeights<String, String>();
        String plain = new String("same");
        String mixed = new String("same");
        heights.put(plain, 32);
        heights.putImages(mixed, 26, java.util.List.of("a", "b", "a"), url -> 120);
        assertEquals(386, heights.get(mixed));
        heights.refreshImages(url -> url.equals("a") ? 25 : 120);
        assertEquals(196, heights.get(mixed));
        assertEquals(32, heights.get(plain));
        var live = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<String, Boolean>());
        live.add(plain);
        heights.retainAll(live);
        heights.refreshImages(url -> fail("removed image"));
        assertNull(heights.get(mixed));
        heights.clear();
        assertEquals(0, heights.size());
    }

    @Test void resizedImageAboveViewportKeepsTheNextRowInPlace() {
        var anchor = new com.niuqu.e33chat.render.ReadingAnchor<Object>();
        Object partial = new Object();
        Object next = new Object();
        anchor.record(partial, 42, 135);
        anchor.record(next, 149, 135);
        anchor.measure(partial, 42);
        anchor.measure(next, 89);
        assertEquals(-60, anchor.shift());
        assertEquals(14, 89 - (135 + anchor.shift()));
        anchor.reset();
        anchor.jumpTo(next);
        anchor.measure(partial, 42);
        assertEquals(-1, anchor.jumpOffset());
        anchor.measure(next, 89);
        assertEquals(69, anchor.jumpOffset());
        assertEquals(0, anchor.shift());
    }

    @Test void largePhotoStillUsesTheOriginalAspectRatio(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        var photo = new java.awt.image.BufferedImage(5120, 640, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var file = dir.resolve("photo.jpg").toFile();
        assertTrue(javax.imageio.ImageIO.write(photo, "jpeg", file));
        var prepared = assertInstanceOf(com.niuqu.e33chat.image.LocalImageSource.Prep.Ok.class,
            com.niuqu.e33chat.image.LocalImageSource.prepare(file));
        assertFalse(prepared.animated());
        var decoded = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(prepared.image().bytes()));
        assertEquals(1280, decoded.getWidth());
        assertEquals(160, decoded.getHeight());
    }
}
