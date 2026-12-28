package com.family.medicinereminder;

import android.content.Intent;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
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
    private static final int PICK_FOLLOW_UP_SOUND = 22;
    private static final int PICK_FOLLOW_UP_FILE = 23;
    private static final int NUMBER = InputType.TYPE_CLASS_NUMBER;
    private static final int DEFAULT_FOLLOW_UP_MINUTES = 20;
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
    private final SoundSelection mainSound;
    private final SoundSelection followUpSound;
    private boolean followUpEnabled;
    private int followUpMinutes;
    private final String initialName;
    private final String initialInstructions;
    private EditText name;
    private EditText instructions;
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

    private static final class SoundSelection {
        final String savedSound;
        String value;
        String label;
        TextView status;

        SoundSelection(String value, String label, Bundle draft, String key) {
            savedSound = value;
            this.value = draft == null ? value : draft.getString(key, value);
            this.label = draft == null ? label : draft.getString(key + "Label", label);
        }
    }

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
        mainSound = new SoundSelection(original == null ? AlarmAudio.DEFAULT : original.sound,
                original == null ? AlarmAudio.DEFAULT_LABEL : original.soundLabel, draft, "sound");
        Medicine.FollowUpSettings savedFollowUp = original == null ? null : original.followUp;
        followUpSound = new SoundSelection(savedFollowUp == null ? AlarmAudio.BUILT_IN : savedFollowUp.sound,
                savedFollowUp == null ? AlarmAudio.BUILT_IN_LABEL : savedFollowUp.soundLabel,
                draft, "followUpSound");
        followUpEnabled = savedFollowUp != null;
        followUpMinutes = savedFollowUp == null ? DEFAULT_FOLLOW_UP_MINUTES : savedFollowUp.minutes;
        times.addAll(original == null ? Collections.singletonList(LocalTime.of(8, 0)) : original.times);
        if (draft != null) {
            start = LocalDate.parse(draft.getString("start"));
            String endValue = draft.getString("end", "");
            end = endValue.isEmpty() ? null : LocalDate.parse(endValue);
            repeat = Medicine.Repeat.valueOf(draft.getString("repeat"));
            weekdays = draft.getInt("weekdays");
            intervalText = draft.getString("interval", "2");
            followUpEnabled = draft.getBoolean("followUpEnabled", followUpEnabled);
            followUpMinutes = draft.getInt("followUpMinutes", followUpMinutes);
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
        LinearLayout title = ui.row();
        title.addView(ui.backButton(this::cancel), new LinearLayout.LayoutParams(ui.dp(49), ui.dp(49)));
        ui.weight(title, ui.heading(original == null ? "Add Medicine" : "Edit Medicine", 26), 10);
        content.addView(title);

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
        sounds.addView(ui.heading("Main alarm sound", 19));
        addSoundControls(sounds, mainSound, "Choose sound");
        ui.gap(content, sounds, 9);
        ui.gap(content, followUpPanel(), 9);

        layout.addView(ui.scroll(content), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout footer = ui.column();
        ui.frostTray(footer);
        error = ui.copy("", 14, ui.danger, true);
        error.setVisibility(TextView.GONE);
        error.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        footer.addView(error);
        LinearLayout actions = ui.row();
        ui.weight(actions, ui.button("Cancel", "secondary", this::cancel), 0);
        saveButton = ui.button("Save medicine", "primary", this::save);
        ui.weight(actions, saveButton, 8);
        footer.addView(actions);
        LinearLayout.LayoutParams tray = new LinearLayout.LayoutParams(-1, -2);
        tray.setMargins(ui.dp(16), ui.dp(2), ui.dp(16), ui.dp(10));
        layout.addView(footer, tray);
        activity.setContentView(ui.screen(layout));
        ui.animate(content);
    }

    private LinearLayout followUpPanel() {
        LinearLayout panel = ui.glass();
        LinearLayout header = ui.row();
        ui.weight(header, ui.heading("Follow-up alarm", 19), 0);
        Switch enable = new Switch(activity);
        enable.setContentDescription("Follow-up alarm");
        enable.setMinHeight(ui.dp(48));
        enable.setMinWidth(ui.dp(52));
        enable.setChecked(followUpEnabled);
        header.addView(enable);
        panel.addView(header);

        LinearLayout options = ui.column();
        Button delay = ui.button(delayLabel(), "secondary", () -> { });
        delay.setOnClickListener(view -> chooseFollowUpDelay(delay));
        ui.label(options, "Follow up after", delay);
        ui.gap(options, ui.heading("Follow-up sound", 16), 12);
        addSoundControls(options, followUpSound, "Choose follow-up sound");
        options.setVisibility(followUpEnabled ? LinearLayout.VISIBLE : LinearLayout.GONE);
        panel.addView(options);
        enable.setOnCheckedChangeListener((button, enabled) -> {
            followUpEnabled = enabled;
            if (!enabled) stopPreview();
            options.setVisibility(enabled ? LinearLayout.VISIBLE : LinearLayout.GONE);
        });
        return panel;
    }

    private String delayLabel() {
        return followUpMinutes + (followUpMinutes == 1 ? " minute" : " minutes");
    }

    private void chooseFollowUpDelay(Button delay) {
        GlassUi.Sheet sheet = ui.sheet("Follow up after");
        ui.gap(sheet.content, ui.copy("0–59 minutes after the main alarm. Choose 0 for the same time.",
                15, ui.muted, false), 2);
        EditText minutes = numberField(followUpMinutes);
        minutes.setContentDescription("Follow-up delay in minutes");
        minutes.setGravity(android.view.Gravity.CENTER);
        LinearLayout stepper = ui.row();
        Button less = ui.button("−", "secondary", () -> stepDelay(minutes, -1));
        less.setContentDescription("Decrease follow-up delay");
        stepper.addView(less, new LinearLayout.LayoutParams(ui.dp(56), -2));
        ui.weight(stepper, minutes, 8);
        Button more = ui.button("+", "secondary", () -> stepDelay(minutes, 1));
        more.setContentDescription("Increase follow-up delay");
        LinearLayout.LayoutParams moreLayout = new LinearLayout.LayoutParams(ui.dp(56), -2);
        moreLayout.leftMargin = ui.dp(8);
        stepper.addView(more, moreLayout);
        ui.gap(sheet.content, stepper, 12);
        TextView feedback = ui.copy("", 14, ui.danger, true);
        ui.gap(sheet.content, feedback, 2);
        ui.gap(sheet.content, ui.button("Done", "primary", () -> {
            int value = integer(minutes.getText().toString());
            if (value < 0 || value > 59) {
                feedback.setText("Enter a number from 0 to 59.");
                return;
            }
            followUpMinutes = value;
            delay.setText(delayLabel());
            sheet.close();
        }), 6);
        sheet.show();
    }

    private void stepDelay(EditText field, int step) {
        int value = integer(field.getText().toString());
        field.setText(String.valueOf(Math.max(0, Math.min(59, value + step))));
    }

    private void addSoundControls(LinearLayout panel, SoundSelection sound, String chooser) {
        sound.status = ui.copy(sound.label, 15, ui.muted, false);
        ui.gap(panel, sound.status, 2);
        ui.gap(panel, ui.button(chooser, "secondary", () -> chooseSound(sound)), 8);
        ui.gap(panel, previewButton(sound), 3);
    }

    private void updateDates() {
        startButton.setText(MainActivity.date(start));
        endButton.setText(end == null ? "Set end date" : MainActivity.date(end));
        ((Button) endButton.getTag()).setVisibility(end == null ? Button.GONE : Button.VISIBLE);
        updatePreviewDates();
    }

    private void updateSchedule() {
        schedule.removeAllViews();
        Button choose = ui.button(MainActivity.repeatLabel(repeat, Math.max(1, interval())),
                "secondary", this::chooseRepeat);
        Drawable chevron = activity.getDrawable(R.drawable.ic_chevron_right);
        if (chevron != null) {
            chevron.setTint(ui.accent);
            choose.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, chevron, null);
        }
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
            ui.gap(schedule, ui.copy(intervalHelp(interval()), 14, ui.muted, false), 4);
            ui.gap(schedule, ui.heading("Upcoming reminder dates", 15), 12);
            previewDates = ui.copy("", 14, ui.muted, false);
            previewDates.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
            ui.gap(schedule, previewDates, 2);
            updatePreviewDates();
        }
    }

    private void chooseRepeat() {
        GlassUi.Sheet sheet = ui.sheet("Repeat schedule");
        RadioGroup options = new RadioGroup(activity);
        Medicine.Repeat[] repeats = Medicine.Repeat.values();
        for (int index = 0; index < repeats.length; index++) {
            Medicine.Repeat option = repeats[index];
            RadioButton radio = new RadioButton(activity);
            radio.setId(android.view.View.generateViewId());
            radio.setTag(option);
            radio.setText(option == Medicine.Repeat.INTERVAL ? "Custom interval" : MainActivity.repeatLabel(option, 1));
            radio.setTextColor(ui.text);
            radio.setTypeface(name.getTypeface());
            radio.setTextSize(16);
            radio.setMinHeight(ui.dp(50));
            options.addView(radio, new RadioGroup.LayoutParams(-1, -2));
            if (option == repeat) options.check(radio.getId());
        }
        ui.gap(sheet.content, options, 5);
        LinearLayout custom = ui.column();
        LinearLayout phrase = ui.row();
        phrase.addView(ui.copy("Every", 17, ui.text, true));
        EditText days = ui.input("2", NUMBER);
        days.setGravity(android.view.Gravity.CENTER);
        days.setContentDescription("Repeat interval in days");
        days.setFilters(new InputFilter[]{new InputFilter.LengthFilter(10)});
        days.setSelectAllOnFocus(true);
        days.setText(intervalText);
        ui.weight(phrase, days, 12);
        TextView unit = ui.copy("days", 17, ui.text, true);
        LinearLayout.LayoutParams unitLayout = new LinearLayout.LayoutParams(-2, -2);
        unitLayout.leftMargin = ui.dp(12);
        phrase.addView(unit, unitLayout);
        ui.gap(custom, phrase, 8);
        TextView helper = ui.copy(intervalHelp(interval()), 14, ui.muted, false);
        ui.gap(custom, helper, 4);
        custom.setVisibility(repeat == Medicine.Repeat.INTERVAL ? LinearLayout.VISIBLE : LinearLayout.GONE);
        ui.gap(sheet.content, custom, 4);
        options.setOnCheckedChangeListener((group, selected) -> {
            Medicine.Repeat choice = (Medicine.Repeat) group.findViewById(selected).getTag();
            custom.setVisibility(choice == Medicine.Repeat.INTERVAL ? LinearLayout.VISIBLE : LinearLayout.GONE);
        });
        days.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                int interval = integer(value.toString());
                unit.setText(interval == 1 ? "day" : "days");
                helper.setText(intervalHelp(interval));
            }
            @Override public void afterTextChanged(Editable value) { }
        });
        unit.setText(interval() == 1 ? "day" : "days");
        ui.gap(sheet.content, ui.button("Done", "primary", () -> {
            Medicine.Repeat choice = (Medicine.Repeat) options.findViewById(options.getCheckedRadioButtonId()).getTag();
            if (choice == Medicine.Repeat.INTERVAL) {
                int interval = integer(days.getText().toString());
                if (interval < 1) {
                    days.setError("Enter a number of days greater than zero.");
                    return;
                }
                intervalText = String.valueOf(interval);
            }
            repeat = choice;
            updateSchedule();
            sheet.close();
        }), 12);
        sheet.show();
    }

    private String intervalHelp(int interval) {
        if (interval < 1) return "Enter a number of days greater than zero.";
        if (interval == 1) return "Reminds you every day";
        if (interval == 2) return "Skips one day between reminders";
        return "Skips " + (interval - 1) + " days between reminders";
    }

    private void updatePreviewDates() {
        if (previewDates == null) return;
        int interval = interval();
        if (interval <= 0) {
            previewDates.setText("Enter a number of days to preview the schedule.");
            return;
        }
        Medicine example = new Medicine(id, "", "", start, end, repeat, weekdays, interval,
                times, false, mainSound.value, mainSound.label);
        ZoneId zone = ZoneId.systemDefault();
        LocalDate earliest = LocalDate.now();
        Instant now = Instant.now();
        if (!times.isEmpty() && times.stream().noneMatch(time ->
                !LocalDate.now(zone).atTime(time).atZone(zone).toInstant().isBefore(now))) {
            earliest = earliest.plusDays(1);
        }
        List<LocalDate> dates = ReminderSchedule.previewDates(example, earliest, 5);
        if (dates.isEmpty()) {
            previewDates.setText("No upcoming dates in this range.");
            return;
        }
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault());
        StringBuilder preview = new StringBuilder();
        for (LocalDate date : dates) {
            if (preview.length() > 0) preview.append('\n');
            preview.append(date.format(formatter));
        }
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

    private Button previewButton(SoundSelection sound) {
        Button button = ui.button("Preview sound", "flat", () -> { });
        button.setOnClickListener(view -> togglePreview(button, sound.value));
        return button;
    }

    private void chooseSound(SoundSelection sound) {
        if (importing) return;
        stopPreview();
        boolean followUp = sound == followUpSound;
        GlassUi.Sheet sheet = ui.sheet(followUp ? "Follow-up sound" : "Alarm sound");
        ui.gap(sheet.content, ui.copy("Selected sound", 14, ui.accent, true), 4);
        ui.gap(sheet.content, ui.copy(sound.label, 16, ui.text, false), 0);
        ui.gap(sheet.content, previewButton(sound), 4);
        soundOption(sheet, sound, AlarmAudio.DEFAULT, AlarmAudio.DEFAULT_LABEL);
        soundOption(sheet, sound, AlarmAudio.BUILT_IN, AlarmAudio.BUILT_IN_LABEL);
        ui.gap(sheet.content, ui.button("Browse phone alarm sounds", "secondary", () -> {
            sheet.close();
            Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false);
            if (sound.value.startsWith("content:")) {
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(sound.value));
            }
            launchPicker(intent, followUp ? PICK_FOLLOW_UP_SOUND : PICK_SOUND);
        }), 6);
        ui.gap(sheet.content, ui.button("Choose audio file", "secondary", () -> {
            sheet.close();
            launchPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY, true),
                    followUp ? PICK_FOLLOW_UP_FILE : PICK_FILE);
        }), 6);
        ui.gap(sheet.content, ui.button("Done", "flat", sheet::close), 5);
        sheet.dialog.setOnDismissListener(dialog -> stopPreview());
        sheet.show();
    }

    private void soundOption(GlassUi.Sheet sheet, SoundSelection sound, String value, String label) {
        ui.gap(sheet.content, ui.button(label, sound.value.equals(value) ? "selected" : "secondary", () -> {
            sheet.close();
            setSound(sound, value, label);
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
        SoundSelection sound = request == PICK_FOLLOW_UP_SOUND || request == PICK_FOLLOW_UP_FILE
                ? followUpSound : mainSound;
        if (request == PICK_SOUND || request == PICK_FOLLOW_UP_SOUND) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            if (uri != null) {
                Ringtone ringtone = RingtoneManager.getRingtone(activity, uri);
                String label = ringtone == null ? "Phone alarm sound" : ringtone.getTitle(activity);
                setSound(sound, uri.toString(), label);
            }
        } else if ((request == PICK_FILE || request == PICK_FOLLOW_UP_FILE) && data.getData() != null) {
            importSound(sound, data.getData());
        }
    }

    private void importSound(SoundSelection sound, Uri uri) {
        importing = true;
        saveButton.setEnabled(false);
        sound.status.setText("Checking audio file…");
        new Thread(() -> {
            try {
                AlarmAudio.Choice choice = AlarmAudio.importFile(activity, uri);
                activity.runOnUiThread(() -> {
                    if (activity.editorActive(this)) setSound(sound, choice.value, choice.label);
                    else AlarmAudio.removeFile(activity, choice.value);
                    finishImport();
                });
            } catch (IOException | RuntimeException failure) {
                activity.runOnUiThread(() -> {
                    sound.status.setText(sound.label);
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

    private void setSound(SoundSelection sound, String value, String label) {
        stopPreview();
        if (!sound.value.equals(value)) removeDraftSound(sound);
        sound.value = value;
        sound.label = label;
        sound.status.setText(label);
    }

    private void togglePreview(Button control, String selection) {
        if (previewControl != null) {
            stopPreview();
            return;
        }
        if (importing) return;
        previewControl = control;
        control.setText("Stop preview");
        int generation = ++previewGeneration;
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
        Medicine.FollowUpSettings followUp = followUpEnabled
                ? new Medicine.FollowUpSettings(followUpMinutes, followUpSound.value, followUpSound.label) : null;
        Medicine medicine = new Medicine(id, value, dose, start, end, repeat, weekdays,
                Math.max(1, interval()), times, original != null && original.paused,
                mainSound.value, mainSound.label, followUp);
        if (!activity.store.save(medicine)) {
            showError("Couldn’t save this medicine. Try again.");
            return;
        }
        activity.updateAlarms(medicine.id);
        if (!mainSound.savedSound.equals(mainSound.value)) AlarmAudio.removeFile(activity, mainSound.savedSound);
        if (!followUpEnabled || !followUpSound.savedSound.equals(followUpSound.value)) {
            AlarmAudio.removeFile(activity, followUpSound.savedSound);
        }
        if (!followUpEnabled) removeDraftSound(followUpSound);
        activity.closeEditor(true);
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(TextView.VISIBLE);
    }

    void cancel() {
        stopPreview();
        if (!hasChanges()) {
            removeDraftSounds();
            activity.closeEditor(false);
            return;
        }
        GlassUi.Sheet sheet = ui.sheet("Discard changes?");
        ui.gap(sheet.content, ui.copy("Any unsaved changes to this medicine will be lost.",
                15, ui.muted, false), 4);
        ui.gap(sheet.content, ui.button("Keep editing", "primary", sheet::close), 7);
        ui.gap(sheet.content, ui.button("Discard changes", "danger", () -> {
            removeDraftSounds();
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
                    || !mainSound.value.equals(AlarmAudio.DEFAULT) || followUpEnabled;
        }
        Medicine.FollowUpSettings savedFollowUp = original.followUp;
        return !name.getText().toString().equals(original.name)
                || !instructions.getText().toString().equals(original.instructions)
                || !start.equals(original.start) || !java.util.Objects.equals(end, original.end)
                || repeat != original.repeat || weekdays != original.weekdays
                || interval() != original.interval || !times.equals(original.times)
                || !mainSound.value.equals(original.sound) || followUpEnabled != (savedFollowUp != null)
                || (followUpEnabled && savedFollowUp != null
                    && (followUpMinutes != savedFollowUp.minutes || !followUpSound.value.equals(savedFollowUp.sound)));
    }

    private void removeDraftSounds() {
        removeDraftSound(mainSound);
        removeDraftSound(followUpSound);
    }

    private void removeDraftSound(SoundSelection sound) {
        if (!sound.value.equals(sound.savedSound)) AlarmAudio.removeFile(activity, sound.value);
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
        result.putString("sound", mainSound.value);
        result.putString("soundLabel", mainSound.label);
        result.putBoolean("followUpEnabled", followUpEnabled);
        result.putInt("followUpMinutes", followUpMinutes);
        result.putString("followUpSound", followUpSound.value);
        result.putString("followUpSoundLabel", followUpSound.label);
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
