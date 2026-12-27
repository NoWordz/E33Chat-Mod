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

    public static String stamp(LocalDateTime date, LocalDate today, boolean twelve) {
        String prefix = date.toLocalDate().equals(today) ? "" : date.getYear() == today.getYear()
            ? date.format(MONTH) : date.toLocalDate() + " ";
        return prefix + time(date.toLocalTime(), twelve);
    }
}
