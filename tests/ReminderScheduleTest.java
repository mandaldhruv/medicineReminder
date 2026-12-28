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
        followUpResponses();
        simultaneousFollowUps();
        followUpBoundaries();
        System.out.println("Passed " + checks + " schedule, countdown, and follow-up checks.");
    }

    private static void followUpResponses() {
        Medicine vitamin = followUpMedicine("Vitamin D", 20, LocalTime.of(10, 0));
        List<Medicine> medicines = Collections.singletonList(vitamin);
        Instant ten = Instant.parse("2026-12-27T10:00:00Z");
        Instant followTime = Instant.parse("2026-12-27T10:20:00Z");
        List<ReminderSchedule.Occurrence> main = ReminderSchedule.atInstant(medicines, ten, UTC);
        equal(ten, FollowUpSchedule.next(medicines, Collections.emptyList(), ten.minusSeconds(1), UTC),
                "next reminder is the primary before it rings");
        FollowUpSchedule.Delivery started = FollowUpSchedule.deliver(Collections.emptyList(),
                main, ten.toEpochMilli());
        equal(0, started.due.size(), "positive follow-up waits for selected time");
        equal(1, started.saved.size(), "main alarm creates one follow-up");
        FollowUpSchedule.Dose waiting = started.saved.get(0);
        equal(FollowUpSchedule.Status.WAITING, waiting.status, "main alarm opens confirmation window");
        equal(followTime.toEpochMilli(), waiting.dueAt, "20-minute delay starts at main alarm time");
        equal(followTime, FollowUpSchedule.next(medicines, started.saved, ten.plusSeconds(1), UTC),
                "pending follow-up is the next reminder");
        equal(null, waiting.answer(true, ten.toEpochMilli()), "Yes is blocked when the main alarm starts");
        equal(null, waiting.answer(false, ten.plusSeconds(119).toEpochMilli()),
                "No is blocked before the two-minute window");
        equal(null, waiting.answer(true, ten.plusSeconds(120).toEpochMilli() - 1),
                "Yes stays blocked until the exact two-minute boundary");
        FollowUpSchedule.Dose no = waiting.answer(false, ten.plusSeconds(120).toEpochMilli());
        equal(FollowUpSchedule.Status.NOT_TAKEN, no.status, "No is recorded without canceling the follow-up");
        equal(followTime, FollowUpSchedule.next(medicines, Collections.singletonList(no), ten, UTC),
                "No keeps the original due time");
        for (FollowUpSchedule.Dose unanswered : Arrays.asList(waiting, no)) {
            equal(null, unanswered.answer(true, followTime.toEpochMilli()),
                    "Yes is blocked once the follow-up is due");
            FollowUpSchedule.Delivery ringing = FollowUpSchedule.deliver(Collections.singletonList(unanswered),
                    Collections.emptyList(), followTime.toEpochMilli());
            equal(1, ringing.due.size(), "follow-up rings for No and no answer");
            List<AlarmEvent> alarms = AlarmEvent.events(medicines, main, ringing.due, UTC);
            equal("main-sound", alarms.get(0).sound(), "main alarm uses its own tune");
            equal("follow-up-sound", alarms.get(1).sound(), "follow-up uses its separate tune");
            equal("Follow-up: Vitamin D", alarms.get(1).title(), "follow-up notification identifies the dose");
            equal(LocalTime.of(10, 20), alarms.get(1).time, "follow-up shows its own alarm time");
            equal(0, FollowUpSchedule.deliver(ringing.saved, Collections.emptyList(),
                    followTime.toEpochMilli()).due.size(), "received follow-up plays only once");
        }
        FollowUpSchedule.Dose yes = no.answer(true, ten.plusSeconds(300).toEpochMilli());
        equal(FollowUpSchedule.Status.TAKEN, yes.status, "Yes after No takes effect");
        List<FollowUpSchedule.Dose> confirmed = Collections.singletonList(yes);
        equal(0, FollowUpSchedule.pending(confirmed, ten.toEpochMilli()).size(), "Yes closes the question");
        equal(Instant.parse("2026-12-28T10:00:00Z"), FollowUpSchedule.next(medicines, confirmed, ten, UTC),
                "Yes removes its follow-up and keeps the next daily dose");
        equal(0, FollowUpSchedule.deliver(confirmed, main, followTime.toEpochMilli()).due.size(),
                "a repeated primary callback does not undo Yes");
        Medicine legacy = medicine("Legacy", Medicine.Repeat.DAILY, 0, 1, null, LocalTime.of(10, 0));
        equal(0, FollowUpSchedule.deliver(Collections.emptyList(), ReminderSchedule.atInstant(
                Collections.singletonList(legacy), ten, UTC), ten.toEpochMilli()).saved.size(),
                "older medicine without settings has follow-up off");
    }

    private static void simultaneousFollowUps() {
        Medicine first = followUpMedicine("First", 20, LocalTime.of(10, 0), LocalTime.of(10, 5));
        Medicine other = followUpMedicine("Other", 20, LocalTime.of(10, 0));
        List<Medicine> medicines = Arrays.asList(first, other);
        Instant ten = Instant.parse("2026-12-27T10:00:00Z");
        FollowUpSchedule.Delivery started = FollowUpSchedule.deliver(Collections.emptyList(),
                ReminderSchedule.atInstant(medicines, ten, UTC), ten.toEpochMilli());
        equal(2, started.saved.size(), "simultaneous main alarms create separate questions");
        Instant fiveAfter = ten.plusSeconds(300);
        List<FollowUpSchedule.Dose> overlapping = FollowUpSchedule.deliver(started.saved,
                ReminderSchedule.atInstant(medicines, fiveAfter, UTC), fiveAfter.toEpochMilli()).saved;
        equal(3, overlapping.size(), "same medicine can have overlapping dose windows");
        overlapping.set(0, overlapping.get(0).answer(true, fiveAfter.toEpochMilli()));
        FollowUpSchedule.Delivery due = FollowUpSchedule.deliver(overlapping, Collections.emptyList(),
                ten.plusSeconds(1200).toEpochMilli());
        equal(1, due.due.size(), "Yes does not cancel another medicine due at the same minute");
        equal("Other", due.due.get(0).medicineId, "the other medicine still rings");
        equal(1, FollowUpSchedule.pending(due.saved, ten.plusSeconds(1200).toEpochMilli()).size(),
                "Yes does not cancel the second dose of the same medicine");
    }

    private static void followUpBoundaries() {
        Medicine zero = followUpMedicine("Zero", 0, LocalTime.of(10, 0));
        List<Medicine> medicines = Collections.singletonList(zero);
        Instant ten = Instant.parse("2026-12-27T10:00:00Z");
        List<ReminderSchedule.Occurrence> primary = ReminderSchedule.atInstant(medicines, ten, UTC);
        FollowUpSchedule.Delivery started = FollowUpSchedule.deliver(Collections.emptyList(), primary, ten.toEpochMilli());
        equal(1, started.due.size(), "0 minutes delivers at the main alarm");
        List<AlarmEvent> alarms = AlarmEvent.events(medicines, primary, started.due, UTC);
        equal(2, alarms.size(), "0 minutes still includes both alarms");
        equal(false, alarms.get(0).key.equals(alarms.get(1).key), "0-minute alarms have different identities");
        FollowUpSchedule.Dose zeroDose = started.due.get(0);
        equal(null, zeroDose.answer(true, ten.toEpochMilli()), "0-minute follow-up has no confirmation window");
        for (int delay : new int[]{1, 2}) {
            Medicine early = followUpMedicine("Early", delay, LocalTime.of(10, 0));
            List<ReminderSchedule.Occurrence> morning = ReminderSchedule.atInstant(
                    Collections.singletonList(early), ten, UTC);
            List<FollowUpSchedule.Dose> waiting = FollowUpSchedule.deliver(Collections.emptyList(),
                    morning, ten.toEpochMilli()).saved;
            long due = ten.plusSeconds(delay * 60L).toEpochMilli();
            equal(false, waiting.get(0).canAnswer(due - 1), "short delay has no time to confirm");
            equal(1, FollowUpSchedule.deliver(waiting, Collections.emptyList(), due).due.size(),
                    "short follow-up keeps its chosen time");
        }

        Medicine late = followUpMedicine("Late", 59, LocalTime.of(23, 45));
        Instant main = Instant.parse("2026-12-27T23:45:00Z");
        List<FollowUpSchedule.Dose> pending = FollowUpSchedule.deliver(Collections.emptyList(),
                ReminderSchedule.atInstant(Collections.singletonList(late), main, UTC),
                main.toEpochMilli()).saved;
        Instant nextDay = Instant.parse("2026-12-28T00:44:00Z");
        equal(nextDay, FollowUpSchedule.next(Collections.emptyList(), pending, main, UTC),
                "59-minute follow-up crosses local midnight");
        equal(nextDay, FollowUpSchedule.next(Collections.emptyList(), pending, main.plusSeconds(5), NEW_YORK),
                "time-zone change keeps the elapsed follow-up delay");
        equal(0, FollowUpSchedule.deliver(pending, Collections.emptyList(),
                nextDay.plusSeconds(180).toEpochMilli()).due.size(),
                "long-expired follow-up is not replayed after a restart");
    }

    private static Medicine followUpMedicine(String name, int minutes, LocalTime... times) {
        return new Medicine(name, name, "", SUNDAY, null, Medicine.Repeat.DAILY, 0, 1,
                Arrays.asList(times), false, "main-sound", "Main sound",
                new Medicine.FollowUpSettings(minutes, "follow-up-sound", "Follow-up sound"));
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
