package com.family.medicinereminder;

import android.content.Intent;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

final class MedicineEditor {
    private static final int PICK_SOUND = 20;
    private static final int PICK_FILE = 21;
    private static final int NUMBER = InputType.TYPE_CLASS_NUMBER;
    private final MainActivity activity;
    private final GlassUi ui;
    private final Medicine original;
    private final String id;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<LocalTime> times = new ArrayList<>();
    private final Runnable endPreview = this::stopPreview;
    private LocalDate start;
    private LocalDate end;
    private Medicine.Repeat repeat;
    private int weekdays;
    private String intervalText;
    private String sound;
    private String soundLabel;
    private final String initialName;
    private final String initialInstructions;
    private EditText name;
    private EditText instructions;
    private TextView soundStatus;
    private TextView previewDates;
    private TextView error;
    private Button startButton;
    private Button endButton;
    private Button saveButton;
    private LinearLayout schedule;
    private LinearLayout timeRows;
    private boolean importing;
    private MediaPlayer preview;
    private Button previewControl;
    private int previewGeneration;

    MedicineEditor(MainActivity activity, Medicine original, Bundle draft) {
        this.activity = activity;
        this.ui = activity.ui;
        this.original = original;
        id = original == null ? UUID.randomUUID().toString() : original.id;
        start = original == null ? LocalDate.now() : original.start;
        end = original == null ? null : original.end;
        repeat = original == null ? Medicine.Repeat.DAILY : original.repeat;
        weekdays = original == null ? 31 : original.weekdays;
        intervalText = original == null ? "2" : String.valueOf(original.interval);
        sound = original == null ? AlarmAudio.DEFAULT : original.sound;
        soundLabel = original == null ? AlarmAudio.DEFAULT_LABEL : original.soundLabel;
        times.addAll(original == null ? Collections.singletonList(LocalTime.of(8, 0)) : original.times);
        if (draft != null) {
            start = LocalDate.parse(draft.getString("start"));
            String endValue = draft.getString("end", "");
            end = endValue.isEmpty() ? null : LocalDate.parse(endValue);
            repeat = Medicine.Repeat.valueOf(draft.getString("repeat"));
            weekdays = draft.getInt("weekdays");
            intervalText = draft.getString("interval", "2");
            sound = draft.getString("sound", AlarmAudio.DEFAULT);
            soundLabel = draft.getString("soundLabel", AlarmAudio.DEFAULT_LABEL);
            times.clear();
            for (String value : draft.getStringArrayList("times")) times.add(LocalTime.parse(value));
        }
        initialName = draft != null ? draft.getString("name", "") : original == null ? "" : original.name;
        initialInstructions = draft != null ? draft.getString("instructions", "")
                : original == null ? "" : original.instructions;
    }

    void show() {
        LinearLayout layout = ui.column();
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(17), ui.dp(11), ui.dp(17), ui.dp(14));
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        content.addView(ui.heading(original == null ? "Add Medicine" : "Edit Medicine", 26));

        LinearLayout identification = ui.glass();
        name = ui.input("Enter medicine name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        name.setText(initialName);
        ui.label(identification, "Medicine name", name);
        instructions = ui.input("Optional instructions", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        instructions.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        instructions.setText(initialInstructions);
        ui.label(identification, "Dose or instructions (optional)", instructions);
        ui.gap(content, identification, 9);

        LinearLayout dates = ui.glass();
        dates.addView(ui.heading("Dates and repeat", 19));
        startButton = ui.button(MainActivity.date(start), "secondary",
                () -> chooseDate("Start date", start, date -> {
                    start = date;
                    updateDates();
                }));
        ui.label(dates, "Start date", startButton);
        endButton = ui.button(end == null ? "Set end date" : MainActivity.date(end), "secondary",
                () -> chooseDate("End date", end == null ? start : end, date -> {
                    end = date;
                    updateDates();
                }));
        ui.label(dates, "End date (optional)", endButton);
        Button clearEnd = ui.button("Clear end date", "flat", () -> {
            end = null;
            updateDates();
        });
        endButton.setTag(clearEnd);
        clearEnd.setVisibility(end == null ? Button.GONE : Button.VISIBLE);
        ui.gap(dates, clearEnd, 2);
        schedule = ui.column();
        ui.gap(dates, schedule, 4);
        updateSchedule();
        ui.gap(content, dates, 9);

        LinearLayout reminders = ui.glass();
        reminders.addView(ui.heading("Reminder times", 19));
        timeRows = ui.column();
        reminders.addView(timeRows);
        updateTimeRows();
        ui.gap(reminders, ui.button("Add time", "secondary",
                () -> chooseTime(null)), 7);
        ui.gap(content, reminders, 9);

        LinearLayout sounds = ui.glass();
        sounds.addView(ui.heading("Alarm sound", 19));
        soundStatus = ui.copy(soundLabel, 15, ui.muted, false);
        ui.gap(sounds, soundStatus, 2);
        ui.gap(sounds, ui.button("Choose sound", "secondary", this::chooseSound), 8);
        Button previewButton = ui.button("Preview sound", "flat", () -> {
        });
        previewButton.setOnClickListener(view -> togglePreview(previewButton));
        ui.gap(sounds, previewButton, 3);
        ui.gap(content, sounds, 9);

        layout.addView(ui.scroll(content), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout footer = ui.column();
        footer.setPadding(ui.dp(14), 0, ui.dp(14), ui.dp(8));
        error = ui.copy("", 14, ui.danger, true);
        error.setVisibility(TextView.GONE);
        error.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        footer.addView(error);
        LinearLayout actions = ui.row();
        ui.weight(actions, ui.button("Cancel", "secondary", this::cancel), 0);
        saveButton = ui.button("Save medicine", "primary", this::save);
        ui.weight(actions, saveButton, 8);
        footer.addView(actions);
        layout.addView(footer);
        activity.setContentView(ui.screen(layout));
        ui.animate(content);
    }

    private void updateDates() {
        startButton.setText(MainActivity.date(start));
        endButton.setText(end == null ? "Set end date" : MainActivity.date(end));
        ((Button) endButton.getTag()).setVisibility(end == null ? Button.GONE : Button.VISIBLE);
        updatePreviewDates();
    }

    private void updateSchedule() {
        schedule.removeAllViews();
        Button choose = ui.button(MainActivity.repeatLabel(repeat, interval() < 1 ? 2 : interval()),
                "secondary", this::chooseRepeat);
        ui.label(schedule, "Repeat schedule", choose);
        previewDates = null;
        if (repeat == Medicine.Repeat.WEEKDAYS) {
            LinearLayout row = null;
            for (DayOfWeek day : DayOfWeek.values()) {
                int index = day.getValue() - 1;
                if (index % 4 == 0) {
                    row = ui.row();
                    ui.gap(schedule, row, 5);
                }
                boolean selected = (weekdays & (1 << index)) != 0;
                Button dayButton = ui.button(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        selected ? "selected" : "secondary", () -> {
                            weekdays ^= 1 << index;
                            updateSchedule();
                        });
                dayButton.setContentDescription(day.getDisplayName(TextStyle.FULL, Locale.getDefault()));
                ui.weight(row, dayButton, index % 4 == 0 ? 0 : 4);
            }
        } else if (repeat == Medicine.Repeat.INTERVAL) {
            EditText interval = ui.input("2", NUMBER);
            interval.setFilters(new InputFilter[]{new InputFilter.LengthFilter(10)});
            interval.setText(intervalText);
            ui.label(schedule, "Number of days between reminders", interval);
            previewDates = ui.copy("", 14, ui.muted, false);
            previewDates.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
            ui.gap(schedule, previewDates, 8);
            interval.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                    intervalText = text.toString();
                    choose.setText(MainActivity.repeatLabel(repeat, Math.max(1, interval())));
                    updatePreviewDates();
                }
                @Override public void afterTextChanged(Editable text) { }
            });
            updatePreviewDates();
        }
    }

    private void chooseRepeat() {
        GlassUi.Sheet sheet = ui.sheet("Repeat schedule");
        for (Medicine.Repeat option : Medicine.Repeat.values()) {
            String label = option == Medicine.Repeat.INTERVAL ? "Every N days"
                    : MainActivity.repeatLabel(option, 1);
            ui.gap(sheet.content, ui.button(label, option == repeat ? "selected" : "secondary", () -> {
                repeat = option;
                updateSchedule();
                sheet.close();
            }), 5);
        }
        ui.gap(sheet.content, ui.button("Cancel", "flat", sheet::close), 5);
        sheet.show();
    }

    private void updatePreviewDates() {
        if (previewDates == null) return;
        int interval = interval();
        if (interval <= 0) {
            previewDates.setText("Enter a number of days to preview the schedule.");
            return;
        }
        Medicine example = new Medicine(id, "", "", start, end, repeat, weekdays, interval,
                times, false, sound, soundLabel);
        ZoneId zone = ZoneId.systemDefault();
        LocalDate earliest = LocalDate.now();
        Instant now = Instant.now();
        if (!times.isEmpty() && times.stream().noneMatch(time ->
                !LocalDate.now(zone).atTime(time).atZone(zone).toInstant().isBefore(now))) {
            earliest = earliest.plusDays(1);
        }
        List<LocalDate> dates = ReminderSchedule.previewDates(example, earliest, 5);
        StringBuilder preview = new StringBuilder("Upcoming reminder dates");
        if (dates.isEmpty()) preview.append("\nNo upcoming dates in this range.");
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault());
        for (LocalDate date : dates) preview.append("\n").append(date.format(formatter));
        previewDates.setText(preview);
    }

    private void chooseDate(String title, LocalDate initial, Consumer<LocalDate> picked) {
        GlassUi.Sheet sheet = ui.sheet(title);
        DayOfWeek weekStart = WeekFields.of(Locale.getDefault()).getFirstDayOfWeek();
        showMonth(sheet, YearMonth.from(initial), initial, weekStart, picked);
        sheet.show();
    }

    private void showMonth(GlassUi.Sheet sheet, YearMonth month, LocalDate selected,
                           DayOfWeek weekStart, Consumer<LocalDate> picked) {
        sheet.content.removeAllViews();
        TextView heading = ui.copy(month.format(DateTimeFormatter.ofPattern("MMMM yyyy",
                Locale.getDefault())), 17, ui.text, true);
        sheet.content.addView(heading);
        LinearLayout navigation = ui.row();
        ui.weight(navigation, ui.button("Previous month", "flat",
                () -> showMonth(sheet, month.minusMonths(1), selected, weekStart, picked)), 0);
        ui.weight(navigation, ui.button("Next month", "flat",
                () -> showMonth(sheet, month.plusMonths(1), selected, weekStart, picked)), 3);
        sheet.content.addView(navigation);
        LinearLayout weekdaysRow = ui.row();
        for (int index = 0; index < 7; index++) {
            TextView label = ui.copy(weekStart.plus(index).getDisplayName(TextStyle.NARROW,
                    Locale.getDefault()), 13, ui.muted, true);
            label.setGravity(android.view.Gravity.CENTER);
            ui.weight(weekdaysRow, label, 0);
        }
        sheet.content.addView(weekdaysRow);
        int offset = (month.atDay(1).getDayOfWeek().getValue() - weekStart.getValue() + 7) % 7;
        int slots = ((offset + month.lengthOfMonth() + 6) / 7) * 7;
        LinearLayout week = null;
        for (int index = 0; index < slots; index++) {
            if (index % 7 == 0) {
                week = ui.row();
                sheet.content.addView(week);
            }
            int number = index - offset + 1;
            if (number < 1 || number > month.lengthOfMonth()) {
                ui.weight(week, new android.view.View(activity), 0);
                continue;
            }
            LocalDate date = month.atDay(number);
            Button day = ui.button(String.valueOf(number), date.equals(selected) ? "selected" : "flat", () -> {
                picked.accept(date);
                sheet.close();
            });
            day.setPadding(0, 0, 0, 0);
            day.setContentDescription(MainActivity.date(date));
            ui.weight(week, day, 0);
        }
        LinearLayout actions = ui.row();
        ui.weight(actions, ui.button("Today", "secondary", () -> {
            picked.accept(LocalDate.now());
            sheet.close();
        }), 0);
        ui.weight(actions, ui.button("Cancel", "flat", sheet::close), 4);
        ui.gap(sheet.content, actions, 5);
    }

    private void updateTimeRows() {
        timeRows.removeAllViews();
        Collections.sort(times);
        for (LocalTime time : times) {
            Button timeButton = ui.button(AlarmNotifications.time(activity, time), "secondary",
                    () -> chooseTime(time));
            timeButton.setContentDescription("Edit " + AlarmNotifications.time(activity, time));
            ui.gap(timeRows, timeButton, 6);
        }
        updatePreviewDates();
    }

    private void chooseTime(LocalTime existing) {
        GlassUi.Sheet sheet = ui.sheet(existing == null ? "Add reminder time" : "Edit reminder time");
        LocalTime initial = existing == null ? LocalTime.of(8, 0) : existing;
        boolean clock24 = android.text.format.DateFormat.is24HourFormat(activity);
        boolean[] afternoon = {initial.getHour() >= 12};
        int initialHour = clock24 ? initial.getHour() : (initial.getHour() + 11) % 12 + 1;
        EditText hours = numberField(initialHour);
        EditText minutes = numberField(initial.getMinute());
        LinearLayout fields = ui.row();
        LinearLayout hourColumn = ui.column();
        LinearLayout minuteColumn = ui.column();
        ui.label(hourColumn, "Hour", hours);
        ui.label(minuteColumn, "Minute", minutes);
        ui.weight(fields, hourColumn, 0);
        ui.weight(fields, minuteColumn, 8);
        sheet.content.addView(fields);
        if (!clock24) {
            LinearLayout period = ui.row();
            periodButtons(period, afternoon);
            ui.gap(sheet.content, period, 8);
        }
        TextView feedback = ui.copy("", 14, ui.danger, true);
        sheet.content.addView(feedback);
        ui.gap(sheet.content, ui.button("Save time", "primary", () -> {
            int hour = integer(hours.getText().toString());
            int minute = integer(minutes.getText().toString());
            if (minute < 0 || minute > 59 || (clock24 ? hour < 0 || hour > 23 : hour < 1 || hour > 12)) {
                feedback.setText(clock24 ? "Use hours 0–23 and minutes 0–59." : "Use hours 1–12 and minutes 0–59.");
                return;
            }
            LocalTime time = LocalTime.of(clock24 ? hour : hour % 12 + (afternoon[0] ? 12 : 0), minute);
            if (times.contains(time) && !time.equals(existing)) {
                feedback.setText("This time is already on the schedule.");
                return;
            }
            times.remove(existing);
            times.add(time);
            updateTimeRows();
            sheet.close();
        }), 5);
        if (existing != null) ui.gap(sheet.content, ui.button("Remove time", "danger", () -> {
            times.remove(existing);
            updateTimeRows();
            sheet.close();
        }), 5);
        ui.gap(sheet.content, ui.button("Cancel", "flat", sheet::close), 4);
        sheet.show();
    }

    private EditText numberField(int value) {
        EditText field = ui.input("", NUMBER);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        field.setSelectAllOnFocus(true);
        field.setText(String.format(Locale.getDefault(), "%02d", value));
        return field;
    }

    private void periodButtons(LinearLayout period, boolean[] afternoon) {
        period.removeAllViews();
        ui.weight(period, ui.button("AM", afternoon[0] ? "secondary" : "selected", () -> {
            afternoon[0] = false;
            periodButtons(period, afternoon);
        }), 0);
        ui.weight(period, ui.button("PM", afternoon[0] ? "selected" : "secondary", () -> {
            afternoon[0] = true;
            periodButtons(period, afternoon);
        }), 7);
    }

    private void chooseSound() {
        if (importing) return;
        stopPreview();
        GlassUi.Sheet sheet = ui.sheet("Alarm sound");
        ui.gap(sheet.content, ui.copy("Selected sound", 14, ui.accent, true), 4);
        ui.gap(sheet.content, ui.copy(soundLabel, 16, ui.text, false), 0);
        Button previewButton = ui.button("Preview sound", "flat", () -> {
        });
        previewButton.setOnClickListener(view -> togglePreview(previewButton));
        ui.gap(sheet.content, previewButton, 4);
        soundOption(sheet, AlarmAudio.DEFAULT, AlarmAudio.DEFAULT_LABEL);
        soundOption(sheet, AlarmAudio.BUILT_IN, AlarmAudio.BUILT_IN_LABEL);
        ui.gap(sheet.content, ui.button("Browse phone alarm sounds", "secondary", () -> {
            sheet.close();
            Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false);
            if (sound.startsWith("content:")) {
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(sound));
            }
            launchPicker(intent, PICK_SOUND);
        }), 6);
        ui.gap(sheet.content, ui.button("Choose audio file", "secondary", () -> {
            sheet.close();
            launchPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY, true), PICK_FILE);
        }), 6);
        ui.gap(sheet.content, ui.button("Done", "flat", sheet::close), 5);
        sheet.dialog.setOnDismissListener(dialog -> stopPreview());
        sheet.show();
    }

    private void soundOption(GlassUi.Sheet sheet, String value, String label) {
        ui.gap(sheet.content, ui.button(label, sound.equals(value) ? "selected" : "secondary", () -> {
            sheet.close();
            setSound(value, label);
        }), 6);
    }

    private void launchPicker(Intent intent, int request) {
        try {
            activity.startActivityForResult(intent, request);
        } catch (android.content.ActivityNotFoundException error) {
            activity.message("There’s no picker for this sound on your phone.");
        }
    }

    void handlePicker(int request, Intent data) {
        if (request == PICK_SOUND) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            if (uri != null) {
                Ringtone ringtone = RingtoneManager.getRingtone(activity, uri);
                String label = ringtone == null ? "Phone alarm sound" : ringtone.getTitle(activity);
                setSound(uri.toString(), label);
            }
        } else if (request == PICK_FILE && data.getData() != null) {
            importSound(data.getData());
        }
    }

    private void importSound(Uri uri) {
        importing = true;
        saveButton.setEnabled(false);
        soundStatus.setText("Checking audio file…");
        new Thread(() -> {
            try {
                AlarmAudio.Choice choice = AlarmAudio.importFile(activity, uri);
                activity.runOnUiThread(() -> {
                    if (activity.editorActive(this)) setSound(choice.value, choice.label);
                    else AlarmAudio.removeFile(activity, choice.value);
                    finishImport();
                });
            } catch (IOException | RuntimeException failure) {
                activity.runOnUiThread(() -> {
                    soundStatus.setText(soundLabel);
                    if (activity.editorActive(this)) activity.message("Choose a playable audio file under 50 MB.");
                    finishImport();
                });
            }
        }, "import-alarm-sound").start();
    }

    private void finishImport() {
        importing = false;
        saveButton.setEnabled(true);
    }

    private void setSound(String value, String label) {
        stopPreview();
        if (!sound.equals(value)) removeDraftSound();
        sound = value;
        soundLabel = label;
        soundStatus.setText(label);
    }

    private void togglePreview(Button control) {
        if (previewControl != null) {
            stopPreview();
            return;
        }
        if (importing) return;
        previewControl = control;
        control.setText("Stop preview");
        int generation = ++previewGeneration;
        String selection = sound;
        new Thread(() -> {
            MediaPlayer loaded;
            try {
                loaded = AlarmAudio.prepare(activity, selection, false);
            } catch (IOException | RuntimeException failure) {
                activity.runOnUiThread(() -> {
                    if (generation != previewGeneration) return;
                    stopPreview();
                    activity.message("This sound couldn’t be played. Choose another sound.");
                });
                return;
            }
            activity.runOnUiThread(() -> {
                if (generation != previewGeneration || !activity.editorActive(this)) {
                    loaded.release();
                    return;
                }
                preview = loaded;
                loaded.setOnCompletionListener(player -> stopPreview());
                loaded.start();
                handler.postDelayed(endPreview, 12_000);
            });
        }, "preview-alarm-sound").start();
    }

    void stopPreview() {
        previewGeneration++;
        handler.removeCallbacks(endPreview);
        if (preview != null) {
            preview.release();
            preview = null;
        }
        if (previewControl != null) {
            previewControl.setText("Preview sound");
            previewControl = null;
        }
    }

    private void save() {
        String value = name.getText().toString().trim();
        String dose = instructions.getText().toString().trim();
        if (value.isEmpty()) {
            showError("Enter a medicine name.");
            name.requestFocus();
            return;
        }
        if (end != null && end.isBefore(start)) {
            showError("Choose an end date on or after the start date.");
            return;
        }
        if (repeat == Medicine.Repeat.WEEKDAYS && weekdays == 0) {
            showError("Choose at least one weekday.");
            return;
        }
        if (repeat == Medicine.Repeat.INTERVAL && interval() < 1) {
            showError("Enter a number of days greater than zero.");
            return;
        }
        if (times.isEmpty()) {
            showError("Add at least one reminder time.");
            return;
        }
        Medicine medicine = new Medicine(id, value, dose, start, end, repeat, weekdays,
                Math.max(1, interval()), times, original != null && original.paused, sound, soundLabel);
        if (!activity.store.save(medicine)) {
            showError("Couldn’t save this medicine. Try again.");
            return;
        }
        activity.updateAlarms(medicine.id);
        if (original != null && !original.sound.equals(sound)) AlarmAudio.removeFile(activity, original.sound);
        activity.closeEditor(true);
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(TextView.VISIBLE);
    }

    void cancel() {
        stopPreview();
        if (!hasChanges()) {
            activity.closeEditor(false);
            return;
        }
        GlassUi.Sheet sheet = ui.sheet("Discard changes?");
        ui.gap(sheet.content, ui.copy("Any unsaved changes to this medicine will be lost.",
                15, ui.muted, false), 4);
        ui.gap(sheet.content, ui.button("Keep editing", "primary", sheet::close), 7);
        ui.gap(sheet.content, ui.button("Discard changes", "danger", () -> {
            removeDraftSound();
            sheet.close();
            activity.closeEditor(false);
        }), 5);
        sheet.show();
    }

    private boolean hasChanges() {
        if (importing) return true;
        if (original == null) {
            return name.length() > 0 || instructions.length() > 0 || !start.equals(LocalDate.now())
                    || end != null || repeat != Medicine.Repeat.DAILY
                    || !times.equals(Collections.singletonList(LocalTime.of(8, 0)))
                    || !sound.equals(AlarmAudio.DEFAULT);
        }
        return !name.getText().toString().equals(original.name)
                || !instructions.getText().toString().equals(original.instructions)
                || !start.equals(original.start) || !java.util.Objects.equals(end, original.end)
                || repeat != original.repeat || weekdays != original.weekdays
                || interval() != original.interval || !times.equals(original.times) || !sound.equals(original.sound);
    }

    private void removeDraftSound() {
        if (original == null || !sound.equals(original.sound)) AlarmAudio.removeFile(activity, sound);
    }

    Bundle draft() {
        Bundle result = new Bundle();
        result.putString("id", id);
        result.putString("name", name.getText().toString());
        result.putString("instructions", instructions.getText().toString());
        result.putString("start", start.toString());
        result.putString("end", end == null ? "" : end.toString());
        result.putString("repeat", repeat.name());
        result.putInt("weekdays", weekdays);
        result.putString("interval", intervalText);
        result.putString("sound", sound);
        result.putString("soundLabel", soundLabel);
        ArrayList<String> values = new ArrayList<>();
        for (LocalTime time : times) values.add(time.toString());
        result.putStringArrayList("times", values);
        return result;
    }

    private int interval() {
        return integer(intervalText);
    }

    private static int integer(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException failure) {
            return -1;
        }
    }
}
