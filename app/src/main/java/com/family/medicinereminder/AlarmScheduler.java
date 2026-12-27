package com.family.medicinereminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

final class AlarmScheduler {
    static final String SLOT = "slot";
    static final String PRIMARY = "primary";

    static boolean allowed(Context context) {
        return Build.VERSION.SDK_INT < 31
                || context.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static void refresh(Context context, boolean reset) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        MedicineStore store = new MedicineStore(context);
        Intent intent = new Intent(context, AlarmReceiver.class);
        int immutable = PendingIntent.FLAG_IMMUTABLE;
        PendingIntent existing = PendingIntent.getBroadcast(context, 0, intent,
                immutable | PendingIntent.FLAG_NO_CREATE);
        long previous = store.planned();
        if (!allowed(context)) {
            cancel(alarms, existing, store);
            return;
        }

        ZoneId zone = ZoneId.systemDefault();
        Instant now = Instant.now();
        List<Medicine> medicines = store.all();
        List<FollowUpSchedule.Dose> followUps = store.followUps();
        Instant next = FollowUpSchedule.next(medicines, followUps, now, zone);
        // Keep a just-due alarm that Android may already be delivering, if its slot still exists.
        if (!reset && existing != null && previous > 0 && previous >= now.toEpochMilli() - 60_000
                && (next == null || previous <= next.toEpochMilli())
                && ((next != null && previous == next.toEpochMilli())
                    || !ReminderSchedule.atInstant(medicines, Instant.ofEpochMilli(previous), zone).isEmpty())) {
            return;
        }
        if (next == null) {
            cancel(alarms, existing, store);
            return;
        }

        long slot = next.toEpochMilli();
        intent.putExtra(SLOT, slot).putExtra(PRIMARY, !next.isBefore(now));
        PendingIntent delivery = PendingIntent.getBroadcast(context, 0, intent,
                immutable | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class),
                immutable | PendingIntent.FLAG_UPDATE_CURRENT);
        store.planned(slot);
        try {
            alarms.setAlarmClock(new AlarmManager.AlarmClockInfo(slot, open), delivery);
        } catch (SecurityException error) {
            cancel(alarms, delivery, store);
            Log.w("AlarmScheduler", "Exact alarm permission changed", error);
        }
    }

    private static void cancel(AlarmManager alarms, PendingIntent pending, MedicineStore store) {
        store.planned(0);
        if (pending != null) {
            alarms.cancel(pending);
            pending.cancel();
        }
    }
}
