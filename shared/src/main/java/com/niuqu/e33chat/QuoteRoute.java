package com.niuqu.e33chat;

/** Bind a one-shot quote to the intended destination and outgoing line. */
public final class QuoteRoute {
    private QuoteRoute() {}

    public static String key(String partner, String group, String text) {
        // Keep ordinary routes compatible. A colon in a group needs a distinct,
        // length-prefixed namespace so it cannot be confused with the body.
        if (partner == null && group != null && group.indexOf(':') >= 0)
            return "group2:" + group.length() + ":" + group + ":" + text;
        String route = partner != null ? "dm:" + partner : group != null ? "group:" + group : "world";
        return route + ":" + text;
    }
}
