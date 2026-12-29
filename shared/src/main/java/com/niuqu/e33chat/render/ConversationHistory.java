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

    // ArrayList counts structural changes, but an echo, reply or merge replaces a row in place.
    @Override public T set(int index, T line) {
        T old = super.set(index, line);
        indexedAt = modCount - 1;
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
