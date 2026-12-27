package com.family.medicinereminder;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

final class MedicineStore {
    private final SharedPreferences preferences;

    MedicineStore(Context context) {
        preferences = context.createDeviceProtectedStorageContext()
                .getSharedPreferences("medicine_reminder", Context.MODE_PRIVATE);
    }

    List<Medicine> all() {
        List<Medicine> medicines = new ArrayList<>();
        try {
            JSONArray rows = new JSONArray(preferences.getString("medicines", "[]"));
            for (int index = 0; index < rows.length(); index++) {
                try {
                    JSONObject row = rows.getJSONObject(index);
                    List<LocalTime> times = new ArrayList<>();
                    JSONArray timeRows = row.getJSONArray("times");
                    for (int timeIndex = 0; timeIndex < timeRows.length(); timeIndex++) {
                        times.add(LocalTime.parse(timeRows.getString(timeIndex)));
                    }
                    String end = row.optString("end");
                    int delay = row.optInt("followUpMinutes", -1);
                    Medicine.FollowUpSettings followUp = delay < 0 || delay > 59 ? null
                            : new Medicine.FollowUpSettings(delay,
                                    row.optString("followUpSound", AlarmAudio.BUILT_IN),
                                    row.optString("followUpSoundLabel", AlarmAudio.BUILT_IN_LABEL));
                    medicines.add(new Medicine(row.getString("id"), row.getString("name"),
                            row.optString("instructions"), LocalDate.parse(row.getString("start")),
                            end.isEmpty() ? null : LocalDate.parse(end),
                            Medicine.Repeat.valueOf(row.getString("repeat")),
                            row.optInt("weekdays"), Math.max(1, row.optInt("interval", 1)),
                            times, row.optBoolean("paused"), row.optString("sound", AlarmAudio.DEFAULT),
                            row.optString("soundLabel", AlarmAudio.DEFAULT_LABEL), followUp));
                } catch (JSONException | RuntimeException error) {
                    Log.w("MedicineStore", "Could not read one medicine", error);
                }
            }
        } catch (JSONException error) {
            Log.e("MedicineStore", "Could not read saved medicines", error);
        }
        return medicines;
    }

    boolean save(Medicine medicine) {
        List<Medicine> medicines = all();
        medicines.removeIf(existing -> existing.id.equals(medicine.id));
        medicines.add(medicine);
        return write(medicines, medicine.id);
    }

    boolean delete(String id) {
        List<Medicine> medicines = all();
        medicines.removeIf(medicine -> medicine.id.equals(id));
        return write(medicines, id);
    }

    private boolean write(List<Medicine> medicines, String editedId) {
        JSONArray rows = new JSONArray();
        try {
            for (Medicine medicine : medicines) {
                JSONObject row = new JSONObject();
                row.put("id", medicine.id);
                row.put("name", medicine.name);
                row.put("instructions", medicine.instructions);
                row.put("start", medicine.start.toString());
                row.put("end", medicine.end == null ? "" : medicine.end.toString());
                row.put("repeat", medicine.repeat.name());
                row.put("weekdays", medicine.weekdays);
                row.put("interval", medicine.interval);
                JSONArray times = new JSONArray();
                for (LocalTime time : medicine.times) times.put(time.toString());
                row.put("times", times);
                row.put("paused", medicine.paused);
                row.put("sound", medicine.sound);
                row.put("soundLabel", medicine.soundLabel);
                if (medicine.followUp != null) {
                    row.put("followUpMinutes", medicine.followUp.minutes);
                    row.put("followUpSound", medicine.followUp.sound);
                    row.put("followUpSoundLabel", medicine.followUp.soundLabel);
                }
                rows.put(row);
            }
            SharedPreferences.Editor editor = preferences.edit().putString("medicines", rows.toString());
            List<FollowUpSchedule.Dose> followUps = followUps();
            if (followUps.removeIf(dose -> dose.medicineId.equals(editedId))) {
                writeFollowUps(editor, followUps);
            }
            return editor.commit();
        } catch (JSONException error) {
            Log.e("MedicineStore", "Could not encode medicines", error);
            return false;
        }
    }

    List<FollowUpSchedule.Dose> followUps() {
        List<FollowUpSchedule.Dose> doses = new ArrayList<>();
        try {
            JSONArray rows = new JSONArray(preferences.getString("follow_ups", "[]"));
            for (int index = 0; index < rows.length(); index++) {
                JSONObject row = rows.getJSONObject(index);
                doses.add(new FollowUpSchedule.Dose(row.getString("key"), row.getString("medicine"),
                        row.getLong("mainAt"), row.getLong("dueAt"),
                        FollowUpSchedule.Status.valueOf(row.getString("status"))));
            }
        } catch (JSONException | IllegalArgumentException error) {
            Log.e("MedicineStore", "Could not read saved follow-ups", error);
        }
        return doses;
    }

    private void writeFollowUps(SharedPreferences.Editor editor, List<FollowUpSchedule.Dose> doses)
            throws JSONException {
        JSONArray rows = new JSONArray();
        for (FollowUpSchedule.Dose dose : doses) {
            JSONObject row = new JSONObject();
            row.put("key", dose.key);
            row.put("medicine", dose.medicineId);
            row.put("mainAt", dose.mainAt);
            row.put("dueAt", dose.dueAt);
            row.put("status", dose.status.name());
            rows.put(row);
        }
        editor.putString("follow_ups", rows.toString()).putLong("follow_up_revision", followUpRevision() + 1);
    }

    void delivered(List<FollowUpSchedule.Dose> doses) {
        SharedPreferences.Editor editor = preferences.edit().putLong("planned_alarm", 0);
        try {
            writeFollowUps(editor, doses);
        } catch (JSONException error) {
            Log.e("MedicineStore", "Could not encode delivered follow-ups", error);
        }
        if (!editor.commit()) Log.e("MedicineStore", "Could not persist alarm delivery");
    }

    FollowUpSchedule.Dose answer(String key, boolean taken, long now) {
        List<FollowUpSchedule.Dose> doses = followUps();
        for (int index = 0; index < doses.size(); index++) {
            FollowUpSchedule.Dose dose = doses.get(index);
            if (!dose.key.equals(key)) continue;
            FollowUpSchedule.Dose answered = dose.answer(taken, now);
            if (answered == null) return null;
            doses.set(index, answered);
            try {
                SharedPreferences.Editor editor = preferences.edit();
                writeFollowUps(editor, doses);
                return editor.commit() ? answered : null;
            } catch (JSONException error) {
                Log.e("MedicineStore", "Could not update the follow-up", error);
                return null;
            }
        }
        return null;
    }

    long followUpRevision() {
        return preferences.getLong("follow_up_revision", 0);
    }

    long planned() {
        return preferences.getLong("planned_alarm", 0);
    }

    void planned(long time) {
        preferences.edit().putLong("planned_alarm", time).commit();
    }
}
