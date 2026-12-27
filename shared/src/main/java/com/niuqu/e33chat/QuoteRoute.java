package com.niuqu.e33chat;

/** Bind a one-shot quote to the intended destination and outgoing line. */
public final class QuoteRoute {
    private QuoteRoute() {}

    public static String key(String partner, String group, String text) {
        String route = partner != null ? "dm:" + partner : group != null ? "group:" + group : "world";
        return route + ":" + text;
    }
}
