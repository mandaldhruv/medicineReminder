package com.family.medicinereminder;

import java.time.Duration;
import java.time.Instant;

final class ReminderCountdown {
    static String label(Instant now, Instant next) {
        if (!now.isBefore(next)) return "Due now";
        Duration remaining = Duration.between(now, next);
        long minutes = remaining.toMinutes();
        if (minutes == 0) return "In less than 1 minute";
        if (remaining.getSeconds() % 60 != 0 || remaining.getNano() != 0) minutes++;

        StringBuilder text = new StringBuilder("In");
        append(text, minutes / (24 * 60), "day");
        append(text, minutes / 60 % 24, "hour");
        append(text, minutes % 60, "minute");
        return text.toString();
    }

    private static void append(StringBuilder text, long count, String unit) {
        if (count == 0) return;
        text.append(' ').append(count).append(' ').append(unit);
        if (count != 1) text.append('s');
    }
}
