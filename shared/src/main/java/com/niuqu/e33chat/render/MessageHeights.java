package com.niuqu.e33chat.render;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/** Render-thread measurements. Only the image portion can change between layout revisions. */
public final class MessageHeights<M, R> {
    /** A zero interval groups all messages under the first separator. */
    public static long timeBucket(long millis, int minutes) {
        return minutes <= 0 ? 0 : millis / (minutes * 60_000L);
    }

    private record Media<R>(int fixedHeight, List<R> refs) {
        int measure(ToIntFunction<R> height) {
            int total = fixedHeight;
            for (R ref : refs) total += height.applyAsInt(ref);
            return total;
        }
    }

    private final IdentityHashMap<M, Integer> heights = new IdentityHashMap<>();
    private final IdentityHashMap<M, Media<R>> media = new IdentityHashMap<>();

    public Integer get(M message) { return heights.get(message); }
    public int size() { return heights.size(); }

    public void put(M message, int height) {
        media.remove(message);
        heights.put(message, height);
    }

    public int putImages(M message, int fixedHeight, List<R> refs, ToIntFunction<R> height) {
        Media<R> row = new Media<>(fixedHeight, List.copyOf(refs));
        media.put(message, row);
        int total = row.measure(height);
        heights.put(message, total);
        return total;
    }

    public void refreshImages(ToIntFunction<R> height) {
        media.forEach((message, row) -> {
            int current = row.measure(height);
            if (current != heights.get(message)) heights.put(message, current);
        });
    }

    public void retainAll(Set<M> live) {
        heights.keySet().retainAll(live);
        media.keySet().retainAll(live);
    }

    public void clear() {
        heights.clear();
        media.clear();
    }
}
