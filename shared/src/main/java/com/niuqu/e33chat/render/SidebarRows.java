package com.niuqu.e33chat.render;

import java.util.*;
import java.util.function.Predicate;

/** One snapshot drives drawing, scrolling and pointer selection, including offline DMs. */
public record SidebarRows(boolean contacts, boolean world, List<String> names, Map<String, UUID> skins) {
    public static final SidebarRows EMPTY = new SidebarRows(false, true, List.of(), Map.of());
    public static final int STEP = ComposerLayout.ROW + ComposerLayout.ROW_GAP;
    public static final int TOP = ComposerLayout.SEARCH_Y + ComposerLayout.SEARCH_HEIGHT + ComposerLayout.ROW_GAP;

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
