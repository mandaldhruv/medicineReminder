package com.family.medicinereminder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class ReminderSchedule {
    static final class Occurrence {
        final Medicine medicine;
        final LocalDate date;
        final LocalTime time;
        final Instant instant;

        Occurrence(Medicine medicine, LocalDate date, LocalTime time, ZoneId zone) {
            this.medicine = medicine;
            this.date = date;
            this.time = time;
            this.instant = date.atTime(time).atZone(zone).toInstant();
        }

        String key() {
            return medicine.id + "/" + date + "/" + time;
        }
    }

    private static final Comparator<Occurrence> BY_WALL_TIME =
            Comparator.comparing((Occurrence occurrence) -> occurrence.time)
                    .thenComparing(occurrence -> occurrence.medicine.name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(occurrence -> occurrence.medicine.id);

    static List<Occurrence> onDate(List<Medicine> medicines, LocalDate date, ZoneId zone) {
        List<Occurrence> occurrences = new ArrayList<>();
        for (Medicine medicine : medicines) {
            if (!date.equals(nextDate(medicine, date))) continue;
            for (LocalTime time : medicine.times) {
                occurrences.add(new Occurrence(medicine, date, time, zone));
            }
        }
        occurrences.sort(BY_WALL_TIME);
        return occurrences;
    }

    static List<Occurrence> atInstant(List<Medicine> medicines, Instant instant, ZoneId zone) {
        LocalDate date = instant.atZone(zone).toLocalDate();
        List<Occurrence> occurrences = onDate(medicines, date, zone);
        // A zone transition can move a late wall time onto the following calendar date.
        occurrences.addAll(onDate(medicines, date.minusDays(1), zone));
        occurrences.removeIf(occurrence -> !occurrence.instant.equals(instant));
        return occurrences;
    }

    static Instant next(List<Medicine> medicines, Instant from, ZoneId zone) {
        LocalDate today = from.atZone(zone).toLocalDate();
        Instant next = null;
        for (Medicine medicine : medicines) {
            if (medicine.times.isEmpty()) continue;
            LocalDate date = nextDate(medicine, today.minusDays(1));
            Instant candidate = null;
            // Compare the previous, current and next eligible dates in instant order, including
            // dates whose wall times cross midnight because of an offset transition.
            while (date != null && (candidate == null
                    || !date.isAfter(candidate.atZone(zone).toLocalDate()))) {
                for (LocalTime time : medicine.times) {
                    Instant instant = date.atTime(time).atZone(zone).toInstant();
                    if (!instant.isBefore(from) && (candidate == null || instant.isBefore(candidate))) {
                        candidate = instant;
                    }
                }
                date = nextDate(medicine, date.plusDays(1));
            }
            if (candidate != null && (next == null || candidate.isBefore(next))) next = candidate;
        }
        return next;
    }

    static List<LocalDate> previewDates(Medicine medicine, LocalDate earliest, int limit) {
        List<LocalDate> dates = new ArrayList<>();
        LocalDate date = nextDate(medicine, earliest);
        while (date != null && dates.size() < limit) {
            dates.add(date);
            date = nextDate(medicine, date.plusDays(1));
        }
        return dates;
    }

    private static LocalDate nextDate(Medicine medicine, LocalDate earliest) {
        if (medicine.paused) return null;
        LocalDate date = earliest.isBefore(medicine.start) ? medicine.start : earliest;
        if (medicine.repeat == Medicine.Repeat.INTERVAL) {
            long days = ChronoUnit.DAYS.between(medicine.start, date);
            long offset = (medicine.interval - days % medicine.interval) % medicine.interval;
            date = date.plusDays(offset);
        } else if (medicine.repeat == Medicine.Repeat.WEEKDAYS) {
            if (medicine.weekdays == 0) return null;
            while ((medicine.weekdays & (1 << (date.getDayOfWeek().getValue() - 1))) == 0) {
                date = date.plusDays(1);
            }
        }
        return medicine.end != null && date.isAfter(medicine.end) ? null : date;
    }
}
