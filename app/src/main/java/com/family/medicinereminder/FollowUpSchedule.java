package com.family.medicinereminder;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class FollowUpSchedule {
    private static final long CONFIRMATION_DELAY_MS = 120_000;
    private static final long DELIVERY_GRACE_MS = 120_000;
    private static final long RETAIN_MS = 86_400_000;

    enum Status { WAITING, NOT_TAKEN, SENT, TAKEN }

    static final class Dose {
        final String key;
        final String medicineId;
        final long mainAt;
        final long dueAt;
        final Status status;

        Dose(String key, String medicineId, long mainAt, long dueAt, Status status) {
            this.key = key;
            this.medicineId = medicineId;
            this.mainAt = mainAt;
            this.dueAt = dueAt;
            this.status = status;
        }

        boolean pending(long now) {
            return (status == Status.WAITING || status == Status.NOT_TAKEN)
                    && dueAt >= now - DELIVERY_GRACE_MS;
        }

        String alarmKey() {
            return key + "/follow-up";
        }

        boolean canAnswer(long now) {
            return now >= mainAt + CONFIRMATION_DELAY_MS && now < dueAt && pending(now);
        }

        Dose answer(boolean taken, long now) {
            if (!canAnswer(now)) return null;
            return withStatus(taken ? Status.TAKEN : Status.NOT_TAKEN);
        }

        private Dose withStatus(Status value) {
            return new Dose(key, medicineId, mainAt, dueAt, value);
        }
    }

    static final class Delivery {
        final List<Dose> saved;
        final List<Dose> due;

        Delivery(List<Dose> saved, List<Dose> due) {
            this.saved = saved;
            this.due = due;
        }
    }

    static Delivery deliver(List<Dose> saved, List<ReminderSchedule.Occurrence> primary, long now) {
        Map<String, Dose> byKey = new LinkedHashMap<>();
        for (Dose dose : saved) {
            if (dose.dueAt >= now - RETAIN_MS) byKey.put(dose.key, dose);
        }
        for (ReminderSchedule.Occurrence occurrence : primary) {
            Medicine.FollowUpSettings settings = occurrence.medicine.followUp;
            if (settings == null) continue;
            long mainAt = occurrence.instant.toEpochMilli();
            byKey.putIfAbsent(occurrence.key(), new Dose(occurrence.key(), occurrence.medicine.id,
                    mainAt, mainAt + settings.minutes * 60_000L, Status.WAITING));
        }
        List<Dose> due = new ArrayList<>();
        for (Map.Entry<String, Dose> entry : byKey.entrySet()) {
            Dose dose = entry.getValue();
            if (dose.pending(now) && dose.dueAt <= now) {
                Dose sent = dose.withStatus(Status.SENT);
                entry.setValue(sent);
                due.add(sent);
            }
        }
        return new Delivery(new ArrayList<>(byKey.values()), due);
    }

    static List<Dose> pending(List<Dose> saved, long now) {
        List<Dose> pending = new ArrayList<>();
        for (Dose dose : saved) {
            if (dose.pending(now)) pending.add(dose);
        }
        pending.sort(Comparator.comparingLong(dose -> dose.dueAt));
        return pending;
    }

    static Instant next(List<Medicine> medicines, List<Dose> followUps, Instant now, ZoneId zone) {
        Instant next = ReminderSchedule.next(medicines, now.plusNanos(1), zone);
        long nowMillis = now.toEpochMilli();
        for (Dose dose : followUps) {
            if (dose.pending(nowMillis) && (next == null || dose.dueAt < next.toEpochMilli())) {
                next = Instant.ofEpochMilli(dose.dueAt);
            }
        }
        return next;
    }
}
