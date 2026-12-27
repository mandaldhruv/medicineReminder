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
                    medicines.add(new Medicine(row.getString("id"), row.getString("name"),
                            row.optString("instructions"), LocalDate.parse(row.getString("start")),
                            end.isEmpty() ? null : LocalDate.parse(end),
                            Medicine.Repeat.valueOf(row.getString("repeat")),
                            row.optInt("weekdays"), Math.max(1, row.optInt("interval", 1)),
                            times, row.optBoolean("paused"), row.optString("sound", AlarmAudio.DEFAULT),
                            row.optString("soundLabel", AlarmAudio.DEFAULT_LABEL)));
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
        return write(medicines);
    }

    boolean delete(String id) {
        List<Medicine> medicines = all();
        medicines.removeIf(medicine -> medicine.id.equals(id));
        return write(medicines);
    }

    private boolean write(List<Medicine> medicines) {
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
                rows.put(row);
            }
        } catch (JSONException error) {
            Log.e("MedicineStore", "Could not encode medicines", error);
            return false;
        }
        return preferences.edit().putString("medicines", rows.toString()).commit();
    }

    long planned() {
        return preferences.getLong("planned_alarm", 0);
    }

    void planned(long time) {
        preferences.edit().putLong("planned_alarm", time).commit();
    }
}
