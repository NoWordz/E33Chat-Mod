package com.niuqu.e33chat.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Client-thread history. Cache the public timeline and each DM in chronological order. */
public final class ConversationHistory<T extends ConversationHistory.Line> extends ArrayList<T> {
    public interface Line {
        boolean whisper();
        String whisperPartner();
        String group();
    }

    private int indexedAt = -1;
    private final Map<String, List<T>> timelines = new HashMap<>();
    private Set<String> recent = Set.of();

    // Copy only the changed timeline. Existing layout snapshots must stay immutable.
    @Override public boolean add(T line) {
        boolean valid = indexedAt == modCount;
        super.add(line);
        if (valid) {
            if (indexed(line)) {
                String key = line.whisper() ? line.whisperPartner() : null;
                var old = timelines.getOrDefault(key, List.of());
                var rows = new ArrayList<T>(old.size() + 1);
                rows.addAll(old);
                rows.add(line);
                timelines.put(key, Collections.unmodifiableList(rows));
                if (key != null && (recent.isEmpty() || !key.equals(recent.iterator().next()))) {
                    var names = new LinkedHashSet<String>();
                    names.add(key);
                    names.addAll(recent);
                    recent = Collections.unmodifiableSet(names);
                }
            }
            indexedAt = modCount;
        }
        return true;
    }

    private static boolean indexed(Line line) {
        return line.whisper() ? line.whisperPartner() != null : line.group() == null || line.group().isEmpty();
    }

    // ArrayList counts structural changes, but an echo, reply or merge replaces a row in place.
    @Override public T set(int index, T line) {
        T old = super.set(index, line);
        if (indexedAt == modCount && index == size() - 1 && indexed(old) && indexed(line)
                && old.whisper() == line.whisper() && java.util.Objects.equals(old.whisperPartner(), line.whisperPartner())) {
            String key = line.whisper() ? line.whisperPartner() : null;
            var rows = new ArrayList<>(timelines.get(key));
            rows.set(rows.size() - 1, line);
            timelines.put(key, Collections.unmodifiableList(rows));
        } else {
            indexedAt = modCount - 1;
        }
        return old;
    }

    @Override public void clear() {
        super.clear();
        timelines.clear();
        recent = Set.of();
    }

    private void refresh() {
        if (indexedAt == modCount) return;
        timelines.clear();
        var names = new LinkedHashSet<String>();
        for (int i = size() - 1; i >= 0; i--) {
            T line = get(i);
            String partner = null;
            if (line.whisper()) {
                partner = line.whisperPartner();
                if (partner == null) continue;
                names.add(partner);
            } else if (line.group() != null && !line.group().isEmpty()) {
                continue;
            }
            timelines.computeIfAbsent(partner, key -> new ArrayList<>()).add(line);
        }
        timelines.replaceAll((key, rows) -> {
            Collections.reverse(rows);
            return Collections.unmodifiableList(rows);
        });
        recent = Collections.unmodifiableSet(names);
        indexedAt = modCount;
    }

    public Set<String> recent() {
        refresh();
        return recent;
    }

    public List<T> visible(String partner) {
        refresh();
        return timelines.getOrDefault(partner, List.of());
    }

    public T latest(String partner) {
        var rows = visible(partner);
        return rows.isEmpty() ? null : rows.get(rows.size() - 1);
    }
}
