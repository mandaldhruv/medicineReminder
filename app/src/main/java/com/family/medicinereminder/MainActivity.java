package com.family.medicinereminder;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 10;
    private static final String[] TABS = {"Today", "Medicines", "Settings"};
    private static final int[] TAB_ICONS = {
            R.drawable.ic_calendar_outline, R.drawable.ic_capsule_outline, R.drawable.ic_sliders
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::checkToday;
    GlassUi ui;
    MedicineStore store;
    private SharedPreferences settings;
    private int tab;
    private ScrollView scroller;
    private MedicineEditor editor;
    private String todayState = "";
    private String takenName;
    private long takenUntil;

    @Override
    protected void onCreate(Bundle state) {
        settings = getSharedPreferences("appearance", MODE_PRIVATE);
        String theme = settings.getString("theme", "system");
        boolean systemDark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = "dark".equals(theme) || ("system".equals(theme) && systemDark);
        setTheme(dark ? R.style.AppThemeDark : R.style.AppTheme);
        super.onCreate(state);
        ui = new GlassUi(this, dark);
        store = new MedicineStore(this);
        AlarmNotifications.configure(this);
        if (state != null) tab = state.getInt("tab");
        Bundle draft = state == null ? null : state.getBundle("draft");
        if (draft != null) {
            Medicine original = null;
            for (Medicine medicine : store.all()) {
                if (medicine.id.equals(draft.getString("id"))) original = medicine;
            }
            edit(original, draft);
        } else {
            showTab(tab, false, false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AlarmScheduler.refresh(this, false);
        if (editor == null) showTab(tab, false, true);
        handler.postDelayed(tick, 1000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        if (editor != null) editor.stopPreview();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("tab", tab);
        if (editor != null) state.putBundle("draft", editor.draft());
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (editor != null && result == RESULT_OK && data != null) editor.handlePicker(request, data);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == REQUEST_NOTIFICATIONS && editor == null) showTab(tab, false, true);
    }

    @Override
    public void onBackPressed() {
        if (editor != null) editor.cancel();
        else if (tab != 0) showTab(0, true, false);
        else super.onBackPressed();
    }

    private void checkToday() {
        if (editor == null && tab == 0 && !todayState.equals(todayState())) showTab(0, false, true);
        handler.postDelayed(tick, 1000);
    }

    private String todayState() {
        return Instant.now().getEpochSecond() / 60 + "/" + ZoneId.systemDefault()
                + "/" + RingingService.revision() + "/" + store.followUpRevision() + "/" + showTaken();
    }

    private boolean showTaken() {
        return takenName != null && SystemClock.uptimeMillis() < takenUntil;
    }

    private void showTab(int selection, boolean animate, boolean keepScroll) {
        int oldScroll = keepScroll && scroller != null ? scroller.getScrollY() : 0;
        tab = selection;
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(17), ui.dp(12), ui.dp(17), ui.dp(16));
        if (tab == 0) today(content);
        else if (tab == 1) medicines(content);
        else settings(content);
        scroller = ui.scroll(content);
        FrameLayout screen = ui.screen(scroller);
        FrameLayout.LayoutParams page = (FrameLayout.LayoutParams) scroller.getLayoutParams();
        page.bottomMargin = ui.dp(85);
        scroller.setLayoutParams(page);

        LinearLayout navigation = ui.row();
        ui.frostTray(navigation);
        for (int index = 0; index < TABS.length; index++) {
            final int destination = index;
            android.widget.Button button = ui.iconButton(TABS[index], TAB_ICONS[index],
                    index == tab ? "selected" : "flat", () -> {
                        if (destination != tab) showTab(destination, true, false);
                    });
            ui.weight(navigation, button, index == 0 ? 0 : 4);
        }
        FrameLayout.LayoutParams dock = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        dock.setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(10));
        screen.addView(navigation, dock);
        ScrollView pageScroll = scroller;
        navigation.addOnLayoutChangeListener((view, left, top, right, bottom, previousLeft,
                                              previousTop, previousRight, previousBottom) -> {
            int clearance = bottom - top + ui.dp(14);
            if (page.bottomMargin != clearance) {
                page.bottomMargin = clearance;
                pageScroll.setLayoutParams(page);
            }
        });
        setContentView(screen);
        if (oldScroll > 0) scroller.post(() -> scroller.scrollTo(0, oldScroll));
        if (animate) ui.animate(content);
    }

    private void today(LinearLayout content) {
        todayState = todayState();
        LocalDate date = LocalDate.now();
        content.addView(ui.heading("Medicine Reminder", 25));
        ui.gap(content, ui.copy(date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d",
                Locale.getDefault())), 15, ui.muted, false), 0);

        List<Medicine> list = store.all();
        Instant now = Instant.now();
        ZoneId zone = ZoneId.systemDefault();
        List<FollowUpSchedule.Dose> pending = FollowUpSchedule.pending(store.followUps(), now.toEpochMilli());
        List<AlarmEvent> alarms = RingingService.currentAlarms();
        List<AlarmEvent> mainAlarms = new ArrayList<>();
        for (AlarmEvent alarm : alarms) {
            if (alarm.followUp == null) mainAlarms.add(alarm);
        }
        if (!mainAlarms.isEmpty()) showMainAlarms(content, mainAlarms);
        if (showTaken()) {
            LinearLayout card = ui.glass();
            card.addView(ui.heading(takenName + " marked as taken", 19));
            ui.gap(card, ui.copy("Follow-up canceled", 15, ui.muted, false), 3);
            ui.gap(content, card, 9);
        }
        for (AlarmEvent event : alarms) {
            if (event.followUp != null) showRingingFollowUp(content, event);
        }
        for (FollowUpSchedule.Dose dose : pending) {
            if (!dose.canAnswer(now.toEpochMilli()) || RingingService.mainAlarmRinging(dose.key)) continue;
            Medicine medicine = Medicine.find(list, dose.medicineId);
            if (medicine != null) showFollowUpQuestion(content, medicine, dose, zone);
        }
        showNext(content, list, pending, date, now, zone);
        ui.gap(content, ui.button("Add Medicine", "primary", () -> edit(null, null)), 12);
        if (!AlarmScheduler.allowed(this) || !AlarmNotifications.allowed(this)) permissionCard(content);

        ui.gap(content, ui.heading("Today’s reminders", 20), 16);
        List<ReminderSchedule.Occurrence> reminders = ReminderSchedule.onDate(list, date, ZoneId.systemDefault());
        if (reminders.isEmpty()) {
            LinearLayout empty = ui.glass();
            empty.addView(ui.copy(list.isEmpty() ? "No medicines added yet" : "No reminders today",
                    17, ui.text, true));
            ui.gap(empty, ui.copy(list.isEmpty() ? "Add a medicine and choose its reminder times."
                    : "You can review schedules in Medicines.", 14, ui.muted, false), 2);
            ui.gap(content, empty, 6);
        }
        for (ReminderSchedule.Occurrence reminder : reminders) {
            showMedicineRow(content, reminder.medicine, AlarmNotifications.time(this, reminder.time), "");
        }
    }

    private void showMainAlarms(LinearLayout content, List<AlarmEvent> alarms) {
        LinearLayout card = ui.glass();
        ui.hero(card);
        card.addView(ui.markedHeading("Alarm ringing"));
        for (AlarmEvent event : alarms) {
            ui.gap(card, ui.copy(event.medicine.name + " • " + AlarmNotifications.time(this, event.time),
                    18, ui.text, true), 4);
        }
        ui.gap(card, ui.stopAlarm(() -> {
            RingingService.stopMainAlarms();
            showTab(0, false, true);
        }), 10);
        ui.gap(content, card, 10);
    }

    private void showFollowUpQuestion(LinearLayout content, Medicine medicine,
                                      FollowUpSchedule.Dose dose, ZoneId zone) {
        LinearLayout card = ui.glass();
        ui.hero(card);
        card.addView(ui.heading("Kya aapne " + medicine.name + " le li?", 20));
        String followTime = AlarmNotifications.time(this, Instant.ofEpochMilli(dose.dueAt).atZone(zone).toLocalTime());
        String mainTime = AlarmNotifications.time(this, Instant.ofEpochMilli(dose.mainAt).atZone(zone).toLocalTime());
        String detail = dose.status == FollowUpSchedule.Status.NOT_TAKEN ? "Follow-up kept for " + followTime
                : "Follow-up at " + followTime;
        ui.gap(card, ui.copy(detail, 15, ui.muted, false), 3);
        if (medicine.times.size() > 1) {
            ui.gap(card, ui.copy("From the " + mainTime + " reminder", 14, ui.muted, false), 1);
        }
        LinearLayout actions = ui.row();
        android.widget.Button yes = ui.button("Yes", "primary", () -> answerFollowUp(medicine, dose, true));
        yes.setContentDescription("Yes, I took " + medicine.name + " for " + mainTime);
        ui.weight(actions, yes, 0);
        android.widget.Button no = ui.button("No", dose.status == FollowUpSchedule.Status.NOT_TAKEN
                ? "selected" : "secondary", () -> answerFollowUp(medicine, dose, false));
        no.setContentDescription("No, keep the follow-up for " + medicine.name + " at " + mainTime);
        ui.weight(actions, no, 8);
        ui.gap(card, actions, 9);
        ui.gap(content, card, 9);
    }

    private void answerFollowUp(Medicine medicine, FollowUpSchedule.Dose dose, boolean taken) {
        FollowUpSchedule.Dose answered = RingingService.mainAlarmRinging(dose.key) ? null
                : store.answer(dose.key, taken, System.currentTimeMillis());
        if (answered == null) {
            message("Couldn’t update this follow-up.");
        } else if (taken) {
            RingingService.stopAlarm(answered.key);
            RingingService.stopAlarm(answered.alarmKey());
            AlarmNotifications.remove(this, answered.alarmKey());
            AlarmScheduler.refresh(this, false);
            takenName = medicine.name;
            takenUntil = SystemClock.uptimeMillis() + 12_000;
        }
        showTab(0, false, false);
    }

    private void showRingingFollowUp(LinearLayout content, AlarmEvent event) {
        LinearLayout card = ui.glass();
        ui.hero(card);
        card.addView(ui.heading("Follow-up alarm", 20));
        ui.gap(card, ui.copy(event.medicine.name, 18, ui.text, true), 3);
        ui.gap(card, ui.copy(AlarmNotifications.time(this, event.time), 32, ui.text, true), 2);
        ui.gap(card, ui.copy(event.medicine.followUp.soundLabel, 15, ui.muted, false), 2);
        ui.gap(card, ui.button("Stop sound", "primary", () -> {
            RingingService.stopAlarm(event.key);
            showTab(0, false, true);
        }), 8);
        ui.gap(content, card, 9);
    }

    private void showNext(LinearLayout content, List<Medicine> medicines, List<FollowUpSchedule.Dose> pending,
                          LocalDate today, Instant now, ZoneId zone) {
        LinearLayout card = ui.glass();
        ui.hero(card);
        Instant next = FollowUpSchedule.next(medicines, pending, now, zone);
        card.addView(ui.markedHeading("Next Reminder", next != null));
        if (next == null) {
            ui.gap(card, ui.copy("No upcoming reminders", 22, ui.text, true), 4);
        } else {
            List<ReminderSchedule.Occurrence> due = ReminderSchedule.atInstant(medicines, next, zone);
            java.time.ZonedDateTime local = next.atZone(zone);
            LocalDate nextDate = due.isEmpty() ? local.toLocalDate() : due.get(0).date;
            java.time.LocalTime nextTime = due.isEmpty() ? local.toLocalTime() : due.get(0).time;
            String day = nextDate.equals(today) ? "Today"
                    : nextDate.equals(today.plusDays(1)) ? "Tomorrow" : date(nextDate);
            ui.gap(card, ui.copy(AlarmNotifications.time(this, nextTime), 37, ui.text, true), 2);
            card.addView(ui.copy(day, 15, ui.muted, false));
            ui.gap(card, ui.copy(ReminderCountdown.label(now, next), 15, ui.accent, true), 3);
            for (ReminderSchedule.Occurrence reminder : due) addMedicineDetails(card, reminder.medicine);
            for (FollowUpSchedule.Dose dose : pending) {
                if (dose.dueAt != next.toEpochMilli()) continue;
                Medicine medicine = Medicine.find(medicines, dose.medicineId);
                if (medicine != null) {
                    ui.gap(card, ui.copy(medicine.name + " follow-up", 18, ui.text, true), 2);
                }
            }
        }
        ui.gap(content, card, 12);
    }

    private void addMedicineDetails(LinearLayout card, Medicine medicine) {
        ui.gap(card, ui.copy(medicine.name, 18, ui.text, true), 2);
        if (!medicine.instructions.isEmpty()) {
            ui.gap(card, ui.copy(medicine.instructions, 15, ui.muted, false), 1);
        }
    }

    private void medicines(LinearLayout content) {
        content.addView(ui.heading("Medicines", 27));
        ui.gap(content, ui.button("Add Medicine", "primary", () -> edit(null, null)), 10);
        List<Medicine> medicines = store.all();
        medicines.sort(Comparator.comparing(medicine -> medicine.name, String.CASE_INSENSITIVE_ORDER));
        if (medicines.isEmpty()) {
            LinearLayout empty = ui.glass();
            empty.addView(ui.copy("No medicines yet", 19, ui.text, true));
            ui.gap(empty, ui.copy("Add a medicine to set up its schedule and alarm sound.",
                    15, ui.muted, false), 3);
            ui.gap(content, empty, 12);
        }
        for (Medicine medicine : medicines) {
            String status = medicine.paused ? "Paused"
                    : medicine.end != null && medicine.end.isBefore(LocalDate.now()) ? "Ended" : "";
            String repeat = repeatLabel(medicine.repeat, medicine.interval);
            String schedule = status.isEmpty() ? repeat : status + " • " + repeat;
            if (medicine.followUp != null) {
                int minutes = medicine.followUp.minutes;
                schedule += "\nFollow-up in " + minutes + (minutes == 1 ? " minute" : " minutes");
            }
            StringBuilder times = new StringBuilder();
            for (java.time.LocalTime time : medicine.times) {
                if (times.length() > 0) times.append("  •  ");
                times.append(AlarmNotifications.time(this, time));
            }
            showMedicineRow(content, medicine, times.toString(), schedule);
        }
    }

    private void showMedicineRow(LinearLayout content, Medicine medicine, String times, String schedule) {
        LinearLayout card = ui.glass();
        LinearLayout row = ui.row();
        row.addView(ui.rowIcon(R.drawable.ic_capsule_outline, true),
                new LinearLayout.LayoutParams(ui.dp(43), ui.dp(43)));
        LinearLayout detail = ui.column();
        detail.addView(ui.copy(medicine.name, 18, ui.text, true));
        if (!times.isEmpty()) ui.gap(detail, ui.copy(times, 15, ui.accent, true), 1);
        if (!schedule.isEmpty()) ui.gap(detail, ui.copy(schedule, 14, ui.muted, false), 2);
        if (!medicine.instructions.isEmpty()) {
            ui.gap(detail, ui.copy(medicine.instructions, 14, ui.muted, false), 2);
        }
        ui.weight(row, detail, 12);
        row.addView(ui.rowIcon(R.drawable.ic_chevron_right, false),
                new LinearLayout.LayoutParams(ui.dp(24), ui.dp(40)));
        card.addView(row);
        String description = "Manage " + medicine.name;
        if (!times.isEmpty()) description += ", " + times;
        if (!schedule.isEmpty()) description += ", " + schedule;
        if (!medicine.instructions.isEmpty()) description += ", " + medicine.instructions;
        ui.rowAction(card, description, () -> manage(medicine));
        ui.gap(content, card, 8);
    }

    private void manage(Medicine medicine) {
        GlassUi.Sheet sheet = ui.sheet(medicine.name);
        ui.gap(sheet.content, ui.button("Edit medicine", "primary", () -> {
            sheet.close();
            edit(medicine, null);
        }), 4);
        ui.gap(sheet.content, ui.button(medicine.paused ? "Resume reminders" : "Pause reminders",
                "secondary", () -> {
                    if (!store.save(medicine.withPaused(!medicine.paused))) {
                        message("Couldn’t save the change. Try again.");
                        return;
                    }
                    sheet.close();
                    updateAlarms(medicine.id);
                    showTab(1, false, true);
                }), 7);
        ui.gap(sheet.content, ui.button("Delete medicine", "danger", () -> {
            sheet.close();
            confirmDelete(medicine);
        }), 7);
        ui.gap(sheet.content, ui.button("Done", "flat", sheet::close), 5);
        sheet.show();
    }

    private void confirmDelete(Medicine medicine) {
        GlassUi.Sheet sheet = ui.sheet("Delete " + medicine.name + "?");
        ui.gap(sheet.content, ui.copy("This removes the medicine and cancels its reminders.",
                15, ui.muted, false), 4);
        ui.gap(sheet.content, ui.button("Delete medicine", "danger", () -> {
            if (!store.delete(medicine.id)) {
                message("Couldn’t delete the medicine. Try again.");
                return;
            }
            updateAlarms(medicine.id);
            AlarmAudio.removeFile(this, medicine.sound);
            if (medicine.followUp != null) AlarmAudio.removeFile(this, medicine.followUp.sound);
            sheet.close();
            showTab(1, false, true);
        }), 10);
        ui.gap(sheet.content, ui.button("Keep medicine", "secondary", sheet::close), 7);
        sheet.show();
    }

    private void settings(LinearLayout content) {
        content.addView(ui.heading("Settings", 27));
        LinearLayout appearance = ui.glass();
        appearance.addView(ui.heading("Appearance", 19));
        String theme = settings.getString("theme", "system");
        String[] values = {"system", "light", "dark"};
        String[] labels = {"System", "Light", "Dark"};
        int[] icons = {R.drawable.ic_theme_system, R.drawable.ic_theme_light, R.drawable.ic_theme_dark};
        LinearLayout themes = ui.row();
        for (int index = 0; index < values.length; index++) {
            String value = values[index];
            android.widget.Button button = ui.iconButton(labels[index], icons[index],
                    value.equals(theme) ? "selected" : "secondary",
                    () -> {
                        if (value.equals(theme)) return;
                        settings.edit().putString("theme", value).apply();
                        recreate();
                    });
            if (index == 0) button.setContentDescription("Follow phone theme");
            ui.weight(themes, button, index == 0 ? 0 : 6);
        }
        ui.gap(appearance, themes, 8);
        ui.gap(content, appearance, 10);
        permissionCard(content);
        LinearLayout volume = ui.glass();
        volume.addView(ui.heading("Alarm volume", 19));
        AudioManager audio = getSystemService(AudioManager.class);
        boolean silent = audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0;
        ui.gap(volume, ui.copy(silent ? "Your alarm volume is off. Turn it up to hear reminders."
                : "Reminders use your phone’s alarm volume.", 15, ui.muted, false), 3);
        ui.gap(volume, ui.button("Open sound settings", "secondary",
                () -> openSettings(new Intent(Settings.ACTION_SOUND_SETTINGS))), 8);
        ui.gap(content, volume, 10);
    }

    private void permissionCard(LinearLayout content) {
        LinearLayout card = ui.glass();
        card.addView(ui.heading("Reminder permissions", 19));
        if (AlarmScheduler.allowed(this)) {
            permissionStatus(card, "Exact alarms");
        } else {
            ui.gap(card, ui.copy("Allow exact alarms so reminders can ring at the times you choose.",
                    15, ui.muted, false), 3);
            ui.gap(card, ui.button("Allow exact alarms", "secondary", () -> openSettings(
                    new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName())))), 7);
        }
        if (AlarmNotifications.allowed(this)) {
            permissionStatus(card, "Notifications");
        } else {
            ui.gap(card, ui.copy("Allow notifications to see each reminder and stop its sound.",
                    15, ui.muted, false), 8);
            ui.gap(card, ui.button("Allow notifications", "secondary", this::requestNotifications), 7);
        }
        ui.gap(content, card, 11);
    }

    private void permissionStatus(LinearLayout card, String label) {
        LinearLayout row = ui.row();
        ui.weight(row, ui.copy(label, 15, ui.text, true), 0);
        row.addView(ui.copy("Allowed", 14, ui.accent, false));
        ui.gap(card, row, 8);
    }

    private void requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !AlarmNotifications.permissionGranted(this)
                && (!settings.getBoolean("notification_requested", false)
                || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            settings.edit().putBoolean("notification_requested", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
            return;
        }
        boolean appEnabled = AlarmNotifications.manager(this).areNotificationsEnabled();
        Intent intent = new Intent(appEnabled ? Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                : Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        if (appEnabled) intent.putExtra(Settings.EXTRA_CHANNEL_ID, AlarmNotifications.CHANNEL);
        openSettings(intent);
    }

    private void openSettings(Intent intent) {
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException error) {
            message("Open Medicine Reminder in your phone’s app settings.");
        }
    }

    private void edit(Medicine medicine, Bundle draft) {
        editor = new MedicineEditor(this, medicine, draft);
        editor.show();
    }

    boolean editorActive(MedicineEditor candidate) {
        return editor == candidate && !isFinishing() && !isDestroyed();
    }

    void closeEditor(boolean saved) {
        editor.stopPreview();
        editor = null;
        showTab(saved && tab == 0 ? 0 : tab, true, false);
    }

    void updateAlarms(String id) {
        RingingService.invalidate(id);
        AlarmScheduler.refresh(this, false);
    }

    void message(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }

    static String date(LocalDate date) {
        return date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
    }

    static String repeatLabel(Medicine.Repeat repeat, int interval) {
        if (repeat == Medicine.Repeat.WEEKDAYS) return "Selected weekdays";
        if (repeat == Medicine.Repeat.DAILY) return "Daily";
        return interval == 1 ? "Every day" : "Every " + interval + " days";
    }
}
