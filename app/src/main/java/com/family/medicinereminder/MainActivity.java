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
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 10;
    private static final String[] TABS = {"Today", "Medicines", "Settings"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::checkToday;
    GlassUi ui;
    MedicineStore store;
    private SharedPreferences settings;
    private int tab;
    private ScrollView scroller;
    private MedicineEditor editor;
    private String todayState = "";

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
                + "/" + RingingService.isRinging();
    }

    private void showTab(int selection, boolean animate, boolean keepScroll) {
        int oldScroll = keepScroll && scroller != null ? scroller.getScrollY() : 0;
        tab = selection;
        LinearLayout screen = ui.column();
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(17), ui.dp(12), ui.dp(17), ui.dp(16));
        if (tab == 0) today(content);
        else if (tab == 1) medicines(content);
        else settings(content);
        scroller = ui.scroll(content);
        screen.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout navigation = ui.row();
        navigation.setPadding(ui.dp(12), ui.dp(5), ui.dp(12), ui.dp(7));
        for (int index = 0; index < TABS.length; index++) {
            final int destination = index;
            android.widget.Button button = ui.button(TABS[index], index == tab ? "selected" : "flat",
                    () -> showTab(destination, true, false));
            button.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
            button.setSingleLine(true);
            button.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
            button.setStateListAnimator(null);
            ui.weight(navigation, button, index == 0 ? 0 : 4);
        }
        screen.addView(navigation);
        setContentView(ui.screen(screen));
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
        if (RingingService.isRinging()) {
            ui.gap(content, ui.button("Stop all alarm sounds", "danger", () -> {
                RingingService.silence();
                showTab(0, false, true);
            }), 8);
        }
        showNext(content, list, date);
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
            LinearLayout card = ui.glass();
            card.addView(ui.copy(AlarmNotifications.time(this, reminder.time), 16, ui.accent, true));
            addMedicineDetails(card, reminder.medicine);
            ui.gap(content, card, 7);
        }
    }

    private void showNext(LinearLayout content, List<Medicine> medicines, LocalDate today) {
        LinearLayout card = ui.glass();
        ui.hero(card);
        LinearLayout heading = ui.row();
        android.view.View indicator = new android.view.View(this);
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(ui.terracotta);
        indicator.setBackground(dot);
        LinearLayout.LayoutParams dotLayout = new LinearLayout.LayoutParams(ui.dp(9), ui.dp(9));
        dotLayout.rightMargin = ui.dp(8);
        heading.addView(indicator, dotLayout);
        heading.addView(ui.copy("Next Reminder", 16, ui.accent, true));
        card.addView(heading);
        ZoneId zone = ZoneId.systemDefault();
        Instant now = Instant.now();
        Instant next = ReminderSchedule.next(medicines, now, zone);
        if (next == null) {
            ui.gap(card, ui.copy("No upcoming reminders", 22, ui.text, true), 4);
        } else {
            List<ReminderSchedule.Occurrence> due = ReminderSchedule.atInstant(medicines, next, zone);
            ReminderSchedule.Occurrence first = due.get(0);
            String day = first.date.equals(today) ? "Today"
                    : first.date.equals(today.plusDays(1)) ? "Tomorrow" : date(first.date);
            ui.gap(card, ui.copy(AlarmNotifications.time(this, first.time), 37, ui.text, true), 2);
            card.addView(ui.copy(day, 15, ui.muted, false));
            ui.gap(card, ui.copy(ReminderCountdown.label(now, next), 15, ui.accent, true), 3);
            for (ReminderSchedule.Occurrence reminder : due) addMedicineDetails(card, reminder.medicine);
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
            LinearLayout card = ui.glass();
            addMedicineDetails(card, medicine);
            String status = medicine.paused ? "Paused"
                    : medicine.end != null && medicine.end.isBefore(LocalDate.now()) ? "Ended" : "";
            String repeat = repeatLabel(medicine.repeat, medicine.interval);
            ui.gap(card, ui.copy(status.isEmpty() ? repeat : status + "  •  " + repeat,
                    14, ui.accent, true), 4);
            StringBuilder times = new StringBuilder();
            for (java.time.LocalTime time : medicine.times) {
                if (times.length() > 0) times.append("  •  ");
                times.append(AlarmNotifications.time(this, time));
            }
            card.addView(ui.copy(times, 15, ui.muted, false));
            android.widget.Button options = ui.button("Manage", "flat", () -> manage(medicine));
            options.setContentDescription("Manage " + medicine.name);
            ui.gap(card, options, 4);
            ui.gap(content, card, 8);
        }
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
        String[] labels = {"Follow phone", "Light", "Dark"};
        for (int index = 0; index < values.length; index++) {
            String value = values[index];
            ui.gap(appearance, ui.button(labels[index], value.equals(theme) ? "selected" : "secondary",
                    () -> {
                        if (value.equals(theme)) return;
                        settings.edit().putString("theme", value).apply();
                        recreate();
                    }), 6);
        }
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
            ui.gap(card, ui.copy("Exact alarms are allowed.", 15, ui.muted, false), 3);
        } else {
            ui.gap(card, ui.copy("Allow exact alarms so reminders can ring at the times you choose.",
                    15, ui.muted, false), 3);
            ui.gap(card, ui.button("Allow exact alarms", "secondary", () -> openSettings(
                    new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName())))), 7);
        }
        if (AlarmNotifications.allowed(this)) {
            ui.gap(card, ui.copy("Alarm notifications are allowed.", 15, ui.muted, false), 6);
        } else {
            ui.gap(card, ui.copy("Allow notifications to see each reminder and stop its sound.",
                    15, ui.muted, false), 8);
            ui.gap(card, ui.button("Allow notifications", "secondary", this::requestNotifications), 7);
        }
        ui.gap(content, card, 11);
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
