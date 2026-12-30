package com.niuqu.e33chat.image;

import com.niuqu.e33chat.render.ImagePreview;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImagePreviewTest {
    @Test void previewKeepsTextAndUnknownTags() {
        String code = "[[CICode,url=https://example.invalid/a.png,name=a.png]]";
        assertEquals("a[图片]b[[broken]]c[图片]", BracketCodec.preview("a" + code + "b[[broken]]c" + code, "[图片]"));
    }

    @Test void boundsTrackZoomAndClampPan() {
        var preview = new ImagePreview<BracketCodec.ImageRef>();
        var source = new BracketCodec.ImageRef("e33chat://media/example", "photo.png");
        preview.open(source);
        assertSame(source, preview.source());
        var first = preview.layout(224, 160, 40, 20);
        assertEquals(200, first.w());
        assertEquals(100, first.h());
        assertTrue(preview.contains(12, 30));
        assertFalse(preview.contains(212, 130));
        preview.scroll(4);
        preview.drag(500, -500);
        var zoom = preview.layout(224, 160, 40, 20);
        assertTrue(zoom.w() > first.w());
        assertEquals(0, zoom.x());
        assertEquals(160, zoom.y() + zoom.h());
        preview.close();
        assertFalse(preview.active());
        assertFalse(preview.contains(100, 100));
        preview.open(source);
        assertEquals(first, preview.layout(224, 160, 40, 20));
    }

    private static final class Source implements Flow.Subscription {
        boolean cancelled;
        public void request(long count) {}
        public void cancel() { cancelled = true; }
    }

    @Test void streamedChunksStopBeforeOverflow() {
        var source = new Source();
        var body = new BoundedImageBodySubscriber(4);
        body.onSubscribe(source);
        body.onNext(List.of(ByteBuffer.allocate(2)));
        var excess = ByteBuffer.allocate(2);
        body.onNext(List.of(ByteBuffer.allocate(1), excess));
        assertTrue(source.cancelled);
        assertEquals(0, excess.position());
        body.onComplete();
        assertThrows(CompletionException.class, () -> body.getBody().toCompletableFuture().join());
    }

    @Test void exactlyAtLimitRemainsReadable() {
        var body = new BoundedImageBodySubscriber(3);
        body.onSubscribe(new Source());
        body.onNext(List.of(ByteBuffer.wrap(new byte[]{1, 2}), ByteBuffer.wrap(new byte[]{3})));
        body.onComplete();
        assertArrayEquals(new byte[]{1, 2, 3}, body.getBody().toCompletableFuture().join());
    }
}
