package com.family.medicinereminder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ReminderScheduleTest {
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 27);
    private static int checks;

    public static void main(String[] args) {
        dailyAndEndDate();
        selectedWeekdays();
        alternateDaysAndMissedReminder();
        simultaneousMedicines();
        replacingPausingAndDeleting();
        localCalendarAcrossDaylightSaving();
        countdownLabels();
        System.out.println("Passed " + checks + " schedule and countdown checks.");
    }

    private static void countdownLabels() {
        Instant now = Instant.parse("2026-12-27T12:00:00Z");
        equal("In 39 minutes", ReminderCountdown.label(now, now.plusSeconds(39 * 60)),
                "countdown in minutes");
        equal("In 2 hours", ReminderCountdown.label(now, now.plusSeconds(2 * 3600 - 12)),
                "countdown rounded to the scheduled minute");
        equal("In 2 hours 39 minutes", ReminderCountdown.label(now, now.plusSeconds(159 * 60)),
                "countdown in hours and minutes");
        equal("In 2 days 3 hours 15 minutes",
                ReminderCountdown.label(now, now.plusSeconds((2 * 24 * 60 + 195) * 60)),
                "countdown in days, hours, and minutes");
        equal("In 1 day 1 hour 1 minute",
                ReminderCountdown.label(now, now.plusSeconds((25 * 60 + 1) * 60)),
                "singular countdown units");
        equal("In less than 1 minute", ReminderCountdown.label(now, now.plusSeconds(32)),
                "countdown during the last minute");
        equal("Due now", ReminderCountdown.label(now, now), "countdown at the due instant");
    }

    private static void dailyAndEndDate() {
        Medicine daily = medicine("Daily", Medicine.Repeat.DAILY, 0, 1,
                SUNDAY.plusDays(2), LocalTime.of(21, 15), LocalTime.of(8, 30), LocalTime.of(8, 30));
        List<Medicine> list = Collections.singletonList(daily);
        equal(0, ReminderSchedule.onDate(list, SUNDAY.minusDays(1), UTC).size(), "start date inclusive");
        List<ReminderSchedule.Occurrence> today = ReminderSchedule.onDate(list, SUNDAY, UTC);
        equal(2, today.size(), "unique configured times");
        equal(LocalTime.of(8, 30), today.get(0).time, "times in ascending order");
        equal(LocalTime.of(21, 15), today.get(1).time, "second time on the same date");
        equal(Instant.parse("2026-12-27T21:15:00Z"),
                ReminderSchedule.next(list, Instant.parse("2026-12-27T08:30:00.001Z"), UTC),
                "second time is the next alarm");
        equal(2, ReminderSchedule.onDate(list, SUNDAY.plusDays(2), UTC).size(), "end date inclusive");
        equal(null, ReminderSchedule.next(list, Instant.parse("2026-12-30T00:00:00Z"), UTC),
                "no alarms after the end date");
    }

    private static void selectedWeekdays() {
        int mondayAndThursday = 1 | (1 << 3);
        Medicine weekdays = medicine("Weekdays", Medicine.Repeat.WEEKDAYS, mondayAndThursday,
                1, null, LocalTime.NOON);
        equal(dateList("2026-12-28", "2026-12-31", "2027-01-04", "2027-01-07"),
                ReminderSchedule.previewDates(weekdays, SUNDAY, 4), "selected weekdays across years");
        equal(0, ReminderSchedule.onDate(Collections.singletonList(weekdays), SUNDAY, UTC).size(),
                "skip unselected start weekday");
        equal(Instant.parse("2026-12-31T12:00:00Z"),
                ReminderSchedule.next(Collections.singletonList(weekdays),
                        Instant.parse("2026-12-28T12:01:00Z"), UTC), "skip intervening dates");
    }

    private static void alternateDaysAndMissedReminder() {
        Medicine alternate = medicine("Alternate", Medicine.Repeat.INTERVAL, 0, 2, null,
                LocalTime.of(7, 0), LocalTime.of(17, 15));
        List<Medicine> medicines = Collections.singletonList(alternate);
        List<LocalDate> dates = dateList("2026-12-27", "2026-12-29", "2026-12-31",
                "2027-01-02", "2027-01-04", "2027-01-06");
        equal(dates, ReminderSchedule.previewDates(alternate, SUNDAY, 6),
                "Sunday, Tuesday, Thursday, Saturday, Monday, Wednesday through New Year");
        for (LocalDate date : dates) {
            equal(2, ReminderSchedule.onDate(medicines, date, UTC).size(),
                    "both times on each eligible date");
            equal(0, ReminderSchedule.onDate(medicines, date.plusDays(1), UTC).size(),
                    "no alarms on intervening dates");
        }
        equal(Instant.parse("2027-01-04T07:00:00Z"),
                ReminderSchedule.next(medicines, Instant.parse("2027-01-03T15:00:00Z"), UTC),
                "missing prior reminders leaves the start-date anchor intact");
        equal(Instant.parse("2027-01-04T17:15:00Z"),
                ReminderSchedule.next(medicines, Instant.parse("2027-01-04T07:00:00.001Z"), UTC),
                "dismissing the first alarm leaves the second scheduled");
    }

    private static void simultaneousMedicines() {
        Medicine first = medicine("A", Medicine.Repeat.DAILY, 0, 1, null, LocalTime.NOON);
        Medicine second = medicine("B", Medicine.Repeat.INTERVAL, 0, 2, null, LocalTime.NOON);
        Instant noon = Instant.parse("2026-12-27T12:00:00Z");
        List<ReminderSchedule.Occurrence> due = ReminderSchedule.atInstant(Arrays.asList(second, first), noon, UTC);
        equal(2, due.size(), "both medicines due at the same exact alarm");
        equal("A", due.get(0).medicine.name, "stable order for matching times");
        equal(false, due.get(0).key().equals(due.get(1).key()), "notifications have distinct identities");
    }

    private static void replacingPausingAndDeleting() {
        Medicine old = medicine("Edit", Medicine.Repeat.DAILY, 0, 1, null, LocalTime.of(8, 0));
        Medicine updated = medicine("Edit", Medicine.Repeat.DAILY, 0, 1, null, LocalTime.of(9, 0));
        Instant oldSlot = Instant.parse("2026-12-27T08:00:00Z");
        equal(oldSlot, ReminderSchedule.next(Collections.singletonList(old), oldSlot, UTC), "original exact slot");
        equal(0, ReminderSchedule.atInstant(Collections.singletonList(updated), oldSlot, UTC).size(),
                "previous alarm invalid after editing time");
        equal(Instant.parse("2026-12-27T09:00:00Z"),
                ReminderSchedule.next(Collections.singletonList(updated), oldSlot, UTC), "edited exact slot");
        equal(null, ReminderSchedule.next(Collections.singletonList(updated.withPaused(true)), oldSlot, UTC),
                "pause removes upcoming alarm");
        equal(Instant.parse("2026-12-27T09:00:00Z"),
                ReminderSchedule.next(Collections.singletonList(updated.withPaused(true).withPaused(false)),
                        oldSlot, UTC), "resume restores upcoming alarm");
        equal(null, ReminderSchedule.next(Collections.emptyList(), oldSlot, UTC), "delete removes pending plan");
    }

    private static void localCalendarAcrossDaylightSaving() {
        Medicine interval = new Medicine("dst", "DST", "", LocalDate.of(2026, 3, 6), null,
                Medicine.Repeat.INTERVAL, 0, 2, Collections.singletonList(LocalTime.of(8, 0)),
                false, "default", "default");
        equal(dateList("2026-03-06", "2026-03-08", "2026-03-10"),
                ReminderSchedule.previewDates(interval, interval.start, 3), "DST calendar day parity");
        equal(Instant.parse("2026-03-08T12:00:00Z"),
                ReminderSchedule.next(Collections.singletonList(interval),
                        Instant.parse("2026-03-07T00:00:00Z"), NEW_YORK), "8 am after the DST jump");
        equal(Instant.parse("2026-03-08T08:00:00Z"),
                ReminderSchedule.next(Collections.singletonList(interval),
                        Instant.parse("2026-03-07T00:00:00Z"), UTC), "time recalculated for changed time zone");
    }

    private static Medicine medicine(String name, Medicine.Repeat repeat, int weekdays, int interval,
                                     LocalDate end, LocalTime... times) {
        return new Medicine(name, name, "", SUNDAY, end, repeat, weekdays, interval,
                Arrays.asList(times), false, "default", "default");
    }

    private static List<LocalDate> dateList(String... dates) {
        return Arrays.asList(dates).stream().map(LocalDate::parse).collect(java.util.stream.Collectors.toList());
    }

    private static void equal(Object expected, Object actual, String label) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
