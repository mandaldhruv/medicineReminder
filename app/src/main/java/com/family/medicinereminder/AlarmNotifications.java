package com.family.medicinereminder;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.text.format.DateFormat;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Locale;

final class AlarmNotifications {
    static final int FOREGROUND_ID = 100;
    private static final int REMINDER_ID = 101;
    static final String CHANNEL = "medicine_alarms";
    private static final String GROUP = "medicine_alarms";

    static NotificationManager manager(Context context) {
        return context.getSystemService(NotificationManager.class);
    }

    static void configure(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Medicine alarms",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Scheduled medicine reminders and controls to stop the alarm.");
        // The playback service supplies each medicine's own alarm audio.
        channel.setSound(null, null);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager(context).createNotificationChannel(channel);
    }

    static boolean permissionGranted(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean allowed(Context context) {
        configure(context);
        NotificationManager manager = manager(context);
        return permissionGranted(context) && manager.areNotificationsEnabled()
                && manager.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static String time(Context context, LocalTime time) {
        return time.format(DateTimeFormatter.ofPattern(
                DateFormat.is24HourFormat(context) ? "HH:mm" : "h:mm a", Locale.getDefault()));
    }

    static Notification summary(Context context, Collection<AlarmEvent> reminders) {
        int count = reminders.size();
        AlarmEvent first = reminders.iterator().next();
        String title = count == 1 ? first.title() : count + " medicine reminders";
        String body = count == 1 ? detail(context, first) : "Open to see all medicines due.";
        Notification.InboxStyle lines = new Notification.InboxStyle();
        for (AlarmEvent reminder : reminders) {
            lines.addLine(reminder.title() + "  •  " + detail(context, reminder));
        }
        Notification.Builder builder = base(context).setContentTitle(title).setContentText(body)
                .setStyle(lines).setGroupSummary(true).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Stop all sounds", stop(context, "")).build());
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return builder.build();
    }

    static void deliver(Context context, Collection<AlarmEvent> reminders, boolean ringing) {
        for (AlarmEvent reminder : reminders) {
            String body = detail(context, reminder);
            Notification.Builder builder = base(context).setContentTitle(reminder.title())
                    .setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
                    .setOngoing(ringing).setAutoCancel(!ringing);
            if (ringing) {
                PendingIntent stop = stop(context, reminder.key);
                builder.setDeleteIntent(stop)
                        .addAction(new Notification.Action.Builder(null, "Stop sound", stop).build());
            } else {
                builder.setGroup(null);
            }
            manager(context).notify(reminder.key, REMINDER_ID, builder.build());
        }
    }

    static void remove(Context context, String key) {
        manager(context).cancel(key, REMINDER_ID);
    }

    static Notification ending(Context context) {
        configure(context);
        return base(context).setContentTitle("Medicine Reminder").setGroup(null).build();
    }

    private static Notification.Builder base(Context context) {
        PendingIntent open = PendingIntent.getActivity(context, 1,
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification).setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setShowWhen(false).setOnlyAlertOnce(true).setGroup(GROUP)
                .setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY);
    }

    private static PendingIntent stop(Context context, String key) {
        Intent intent = new Intent(context, RingingService.class).setAction(RingingService.STOP)
                .setData(Uri.parse("medicine-reminder://stop").buildUpon().appendPath(key).build())
                .putExtra(RingingService.KEY, key);
        return PendingIntent.getService(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String detail(Context context, AlarmEvent reminder) {
        String time = time(context, reminder.time);
        String instructions = reminder.medicine.instructions;
        return instructions.isEmpty() ? time : time + "  •  " + instructions;
    }
}
