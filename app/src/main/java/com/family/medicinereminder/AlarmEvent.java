package com.family.medicinereminder;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

final class AlarmEvent {
    final Medicine medicine;
    final String key;
    final LocalTime time;
    final FollowUpSchedule.Dose followUp;

    private AlarmEvent(Medicine medicine, String key, LocalTime time, FollowUpSchedule.Dose followUp) {
        this.medicine = medicine;
        this.key = key;
        this.time = time;
        this.followUp = followUp;
    }

    static List<AlarmEvent> events(List<Medicine> medicines, List<ReminderSchedule.Occurrence> primary,
                                  List<FollowUpSchedule.Dose> followUps, ZoneId zone) {
        List<AlarmEvent> events = new ArrayList<>();
        for (ReminderSchedule.Occurrence occurrence : primary) {
            events.add(new AlarmEvent(occurrence.medicine, occurrence.key(), occurrence.time, null));
        }
        for (FollowUpSchedule.Dose dose : followUps) {
            if (dose.status != FollowUpSchedule.Status.SENT) continue;
            Medicine medicine = Medicine.find(medicines, dose.medicineId);
            if (medicine != null && medicine.followUp != null && !medicine.paused) {
                LocalTime time = Instant.ofEpochMilli(dose.dueAt).atZone(zone).toLocalTime();
                events.add(new AlarmEvent(medicine, dose.alarmKey(), time, dose));
            }
        }
        return events;
    }

    String title() {
        return followUp == null ? medicine.name : "Follow-up: " + medicine.name;
    }

    String sound() {
        return followUp == null ? medicine.sound : medicine.followUp.sound;
    }
}
