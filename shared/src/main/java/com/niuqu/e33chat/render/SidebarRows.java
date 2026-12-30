package com.niuqu.e33chat.render;

import java.util.*;
import java.util.function.Predicate;

/** One snapshot drives drawing, scrolling and pointer selection, including offline DMs. */
public record SidebarRows(boolean contacts, boolean world, List<String> names, Map<String, UUID> skins) {
    public static final SidebarRows EMPTY = new SidebarRows(false, true, List.of(), Map.of());
    public static final int STEP = ComposerLayout.ROW + ComposerLayout.ROW_GAP;
    public static final int TOP = ComposerLayout.SEARCH_Y + ComposerLayout.SEARCH_HEIGHT + ComposerLayout.ROW_GAP;

    /** Screen-local. Compare the roster in place, including skin IDs and the ordered DM snapshot. */
    public static final class Cache {
        private SidebarRows rows;
        private Set<String> recent;
        private String self, query, worldName;
        private List<String> hidden;

        public <T> SidebarRows resolve(boolean contacts, Collection<T> roster,
                java.util.function.Function<T, String> name, java.util.function.Function<T, UUID> id,
                Set<String> recent, String self, List<String> patterns, Predicate<String> filter,
                String query, String worldName) {
            if (rows != null && contacts == rows.contacts() && this.recent == recent
                    && self.equals(this.self) && query.equals(this.query) && worldName.equals(this.worldName)
                    && Objects.equals(hidden, patterns) && roster.size() == rows.skins().size()) {
                boolean same = true;
                for (var player : roster) {
                    if (!Objects.equals(id.apply(player), rows.skins().get(name.apply(player)))) {
                        same = false;
                        break;
                    }
                }
                if (same) return rows;
            }
            var online = new HashMap<String, UUID>();
            for (var player : roster) online.put(name.apply(player), id.apply(player));
            this.recent = recent;
            this.self = self;
            this.query = query;
            this.worldName = worldName;
            hidden = patterns == null ? null : new ArrayList<>(patterns);
            return rows = collect(contacts, online, recent, self, filter, query, worldName);
        }
    }

    public static SidebarRows collect(boolean contacts, Map<String, UUID> online, Collection<String> recent,
                                      String self, Predicate<String> hidden, String query, String worldName) {
        String filter = query.strip().toLowerCase(Locale.ROOT);
        boolean world = !contacts && worldName.toLowerCase(Locale.ROOT).contains(filter);
        var names = new ArrayList<String>();
        for (String name : contacts ? online.keySet() : recent) {
            if (!name.equals(self) && !hidden.test(name) && name.toLowerCase(Locale.ROOT).contains(filter)) names.add(name);
        }
        if (contacts) names.sort(String.CASE_INSENSITIVE_ORDER);
        return new SidebarRows(contacts, world, names, online);
    }

    public int top() { return TOP + (world ? STEP : 0); }
    public int height() { return names.size() * STEP + (contacts ? 0 : 20); }
    public String hit(double y, int scroll) {
        if (y < top()) return null;
        int offset = (int)(y - top()) + scroll;
        int index = offset / STEP;
        return offset % STEP < ComposerLayout.ROW && index < names.size() ? names.get(index) : null;
    }
}
