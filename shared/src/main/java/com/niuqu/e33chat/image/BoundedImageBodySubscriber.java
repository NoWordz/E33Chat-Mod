package com.niuqu.e33chat.image;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Limit the actual byte stream even for chunked responses and missing lengths. */
final class BoundedImageBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
    private final HttpResponse.BodySubscriber<byte[]> collector = HttpResponse.BodySubscribers.ofByteArray();
    private Flow.Subscription subscription;
    private long remaining;
    private boolean finished;

    BoundedImageBodySubscriber(long limit) {
        remaining = limit;
    }

    @Override public CompletionStage<byte[]> getBody() { return collector.getBody(); }

    @Override public void onSubscribe(Flow.Subscription incoming) {
        if (subscription != null) {
            incoming.cancel();
            return;
        }
        subscription = incoming;
        collector.onSubscribe(incoming);
    }

    @Override public void onNext(List<ByteBuffer> buffers) {
        if (finished) return;
        for (ByteBuffer buffer : buffers) {
            remaining -= buffer.remaining();
            if (remaining < 0) {
                subscription.cancel();
                onError(new IOException("Image exceeds receive limit"));
                return;
            }
        }
        collector.onNext(buffers);
    }

    @Override public void onError(Throwable error) {
        if (finished) return;
        finished = true;
        collector.onError(error);
    }

    @Override public void onComplete() {
        if (finished) return;
        finished = true;
        collector.onComplete();
    }
}
