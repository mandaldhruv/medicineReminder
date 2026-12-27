package com.family.medicinereminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.time.Instant;
import java.time.ZoneId;

public final class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        long slot = intent.getLongExtra(AlarmScheduler.SLOT, 0);
        MedicineStore store = new MedicineStore(context);
        if (slot <= 0 || slot != store.planned() || slot > System.currentTimeMillis()) return;
        store.planned(0);
        AlarmScheduler.refresh(context, true);
        if (!AlarmNotifications.allowed(context)
                || ReminderSchedule.atInstant(store.all(), Instant.ofEpochMilli(slot),
                        ZoneId.systemDefault()).isEmpty()) return;
        try {
            context.startForegroundService(new Intent(context, RingingService.class)
                    .putExtra(AlarmScheduler.SLOT, slot));
        } catch (IllegalStateException | SecurityException error) {
            Log.w("AlarmReceiver", "Foreground audio was unavailable", error);
            AlarmNotifications.deliver(context, ReminderSchedule.atInstant(store.all(),
                    Instant.ofEpochMilli(slot), ZoneId.systemDefault()), false);
        }
    }
}
