package com.niuqu.e33chat.render;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class ChatClock {
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM-dd ", Locale.ROOT);

    public static String time(LocalTime time, boolean twelve) {
        return time.format(twelve ? SHORT : FULL);
    }

    // The same cards are painted every frame. Cache only the displayed minute.
    private static final String[][] MINUTES = new String[2][24 * 60];

    public static String cardTime(long millis, boolean twelve) {
        var instant = Instant.ofEpochMilli(millis);
        int offset = ZoneId.systemDefault().getRules().getOffset(instant).getTotalSeconds();
        int minute = Math.floorMod(instant.getEpochSecond() + offset, 86400) / 60;
        String[] row = MINUTES[twelve ? 1 : 0];
        if (row[minute] == null) row[minute] = time(LocalTime.ofSecondOfDay(minute * 60L), twelve);
        return row[minute];
    }

    public static String stamp(LocalDateTime date, LocalDate today, boolean twelve) {
        String prefix = date.toLocalDate().equals(today) ? "" : date.getYear() == today.getYear()
            ? date.format(MONTH) : date.toLocalDate() + " ";
        return prefix + time(date.toLocalTime(), twelve);
    }
}
