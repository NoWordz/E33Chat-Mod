package com.niuqu.e33chat.render;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/** ConversationHistory supplies a new immutable view on every mutation, including echo replacement. */
public final class MessageLayout<M> {
    private List<M> view;
    private final IdentityHashMap<M, Integer> positions = new IdentityHashMap<>();
    private int[] tops, ends, separators, indices;
    private boolean[] grouped;
    private int gap, interval;
    private boolean compact;

    public void invalidate() { view = null; positions.clear(); }
    public int measure(List<M> messages, List<M> all, int spacing, int minutes, boolean hideRepeated,
                       int compactGap, int nameHeight, int separatorHeight, ToLongFunction<M> bucket,
                       BiPredicate<M, M> sameGroup, ToIntFunction<M> height) {
        if (view != messages || gap != spacing || interval != minutes || compact != hideRepeated) {
            invalidate();
            int n = messages.size();
            if (tops == null || tops.length < n) {
                int capacity = n + n / 4;
                tops = new int[capacity]; ends = new int[capacity]; separators = new int[capacity];
                indices = new int[capacity]; grouped = new boolean[capacity];
            }
            int y = 0, index = 0;
            long last = Long.MIN_VALUE;
            M previous = null;
            for (int i = 0; i < n; i++) {
                M message = messages.get(i);
                while (index < all.size() && all.get(index) != message) index++;
                indices[i] = index++;
                long key = bucket.applyAsLong(message);
                separators[i] = -1;
                if (key != Long.MIN_VALUE && key != last) {
                    last = key;
                    separators[i] = y;
                    y += separatorHeight + spacing;
                    previous = null;
                }
                grouped[i] = hideRepeated && previous != null && sameGroup.test(previous, message);
                if (previous != null) y += grouped[i] ? compactGap : spacing;
                positions.put(message, y);
                tops[i] = y;
                y += height.applyAsInt(message) - (grouped[i] ? nameHeight : 0);
                ends[i] = y;
                previous = message;
            }
            view = messages; gap = spacing; interval = minutes; compact = hideRepeated;
        }
        return messages.isEmpty() ? 0 : ends[messages.size() - 1] + gap;
    }
    // Cold history uses an estimate outside the viewport. Resolve nearby rows before
    // painting and preserve the first visible row (or the bottom) when heights change.
    public int refine(int offset, int viewport, int maximum, int nameHeight, ToIntFunction<M> height) {
        int anchor = first(offset);
        int start = Math.max(0, anchor - (offset >= maximum ? viewport / 4 + 10 : 8));
        int stop = Math.min(view.size(), anchor + viewport / 4 + 10);
        int delta = 0, shift = 0;
        for (int i = start; i < view.size(); i++) {
            if (i >= stop && delta == 0) break;
            int old = ends[i] - tops[i];
            int actual = i < stop ? height.applyAsInt(view.get(i)) - (grouped[i] ? nameHeight : 0) : old;
            if (i == anchor) shift = delta;
            if (delta != 0) {
                tops[i] += delta;
                if (separators[i] >= 0) separators[i] += delta;
                positions.put(view.get(i), tops[i]);
            }
            delta += actual - old;
            ends[i] += delta;
        }
        return offset + (offset >= maximum ? delta : shift);
    }
    public int totalHeight() { return ends[view.size() - 1] + gap; }

    public Integer position(M message) { return positions.get(message); }
    public int first(int offset) {
        int left = 0, right = view.size();
        while (left < right) {
            int mid = (left + right) >>> 1;
            if (ends[mid] <= offset) left = mid + 1;
            else right = mid;
        }
        return left;
    }
    public int top(int i) { return tops[i]; }
    public int separator(int i) { return separators[i]; }
    public int index(int i) { return indices[i]; }
    public boolean grouped(int i) { return i < view.size() && grouped[i]; }
}
