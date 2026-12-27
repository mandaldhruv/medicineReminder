package com.family.medicinereminder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

final class Medicine {
    enum Repeat { DAILY, WEEKDAYS, INTERVAL }

    final String id;
    final String name;
    final String instructions;
    final LocalDate start;
    final LocalDate end;
    final Repeat repeat;
    final int weekdays;
    final int interval;
    final List<LocalTime> times;
    final boolean paused;
    final String sound;
    final String soundLabel;

    Medicine(String id, String name, String instructions, LocalDate start, LocalDate end,
             Repeat repeat, int weekdays, int interval, List<LocalTime> times, boolean paused,
             String sound, String soundLabel) {
        this.id = id;
        this.name = name;
        this.instructions = instructions;
        this.start = start;
        this.end = end;
        this.repeat = repeat;
        this.weekdays = weekdays;
        this.interval = interval;
        this.times = Collections.unmodifiableList(new ArrayList<>(new TreeSet<>(times)));
        this.paused = paused;
        this.sound = sound;
        this.soundLabel = soundLabel;
    }

    Medicine withPaused(boolean paused) {
        return new Medicine(id, name, instructions, start, end, repeat, weekdays, interval,
                times, paused, sound, soundLabel);
    }
}
