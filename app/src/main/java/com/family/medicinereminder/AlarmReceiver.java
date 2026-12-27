package com.family.medicinereminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        long slot = intent.getLongExtra(AlarmScheduler.SLOT, 0);
        MedicineStore store = new MedicineStore(context);
        long now = System.currentTimeMillis();
        if (slot <= 0 || slot != store.planned() || slot > now) return;
        boolean canNotify = AlarmNotifications.allowed(context);
        ZoneId zone = ZoneId.systemDefault();
        List<Medicine> medicines = store.all();
        List<ReminderSchedule.Occurrence> primary = canNotify && intent.getBooleanExtra(AlarmScheduler.PRIMARY, true)
                ? ReminderSchedule.atInstant(medicines, Instant.ofEpochMilli(slot), zone)
                : Collections.emptyList();
        FollowUpSchedule.Delivery delivery = FollowUpSchedule.deliver(store.followUps(), primary, now);
        store.delivered(delivery.saved);
        AlarmScheduler.refresh(context, true);
        if (!canNotify) return;
        List<AlarmEvent> events = AlarmEvent.events(medicines, primary, delivery.due, zone);
        if (events.isEmpty()) return;
        ArrayList<String> keys = new ArrayList<>();
        for (AlarmEvent event : events) keys.add(event.key);
        try {
            context.startForegroundService(new Intent(context, RingingService.class)
                    .putExtra(AlarmScheduler.SLOT, slot).putStringArrayListExtra(RingingService.EVENTS, keys));
        } catch (IllegalStateException | SecurityException error) {
            Log.w("AlarmReceiver", "Foreground audio was unavailable", error);
            AlarmNotifications.deliver(context, events, false);
        }
    }
}
