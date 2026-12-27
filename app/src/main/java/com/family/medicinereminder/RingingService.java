package com.family.medicinereminder;

import android.app.Service;
import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RingingService extends Service {
    static final String STOP = "stop";
    static final String KEY = "key";
    private static final long SOUND_TURN_MS = 9_000;
    private static final long AUTO_STOP_MS = 120_000;
    private static RingingService active;

    private final Map<String, ReminderSchedule.Occurrence> ringing = new LinkedHashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService audioWorker = Executors.newSingleThreadExecutor();
    private final Runnable rotateSound = this::playNext;
    private final Runnable timeout = () -> stopAll(true);
    private MediaPlayer player;
    private String playingKey;
    private int playbackGeneration;

    static boolean isRinging() {
        return active != null && !active.ringing.isEmpty();
    }

    static void silence() {
        if (active != null) active.stopAll(false);
    }

    static void invalidate(String medicineId) {
        if (active == null) return;
        RingingService service = active;
        for (ReminderSchedule.Occurrence reminder : new ArrayList<>(service.ringing.values())) {
            if (reminder.medicine.id.equals(medicineId)) service.remove(reminder.key());
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            String key = intent.getStringExtra(KEY);
            if (key == null || key.isEmpty()) stopAll(false);
            else remove(key);
            return START_NOT_STICKY;
        }

        long slot = intent == null ? 0 : intent.getLongExtra(AlarmScheduler.SLOT, 0);
        List<ReminderSchedule.Occurrence> due = ReminderSchedule.atInstant(new MedicineStore(this).all(),
                Instant.ofEpochMilli(slot), ZoneId.systemDefault());
        if (slot <= 0 || due.isEmpty() || !AlarmNotifications.allowed(this)) {
            if (ringing.isEmpty()) stopSelf();
            return START_NOT_STICKY;
        }
        for (ReminderSchedule.Occurrence reminder : due) ringing.put(reminder.key(), reminder);
        active = this;
        updateForeground();
        AlarmNotifications.deliver(this, due, true);
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, AUTO_STOP_MS);
        if (playingKey == null) playNext();
        else if (ringing.size() > 1) scheduleRotation();
        return START_NOT_STICKY;
    }

    private void remove(String key) {
        AlarmNotifications.remove(this, key);
        ringing.remove(key);
        if (ringing.isEmpty()) {
            stopAll(false);
            return;
        }
        updateForeground();
        if (key.equals(playingKey)) playNext();
    }

    private void updateForeground() {
        startForeground(AlarmNotifications.FOREGROUND_ID, AlarmNotifications.summary(this, ringing.values()));
    }

    private void playNext() {
        List<String> keys = new ArrayList<>(ringing.keySet());
        if (keys.isEmpty()) return;
        int nextIndex = (keys.indexOf(playingKey) + 1) % keys.size();
        String nextKey = keys.get(nextIndex);
        if (!nextKey.equals(playingKey) || player == null) {
            releasePlayer();
            playingKey = nextKey;
            load(ringing.get(nextKey).medicine.sound, ++playbackGeneration);
        }
        scheduleRotation();
    }

    private void scheduleRotation() {
        handler.removeCallbacks(rotateSound);
        if (ringing.size() > 1) handler.postDelayed(rotateSound, SOUND_TURN_MS);
    }

    private void load(String sound, int generation) {
        audioWorker.execute(() -> {
            MediaPlayer loaded;
            try {
                loaded = AlarmAudio.prepare(this, sound, true);
            } catch (IOException | RuntimeException error) {
                Log.w("RingingService", "Could not open alarm sound", error);
                if (!AlarmAudio.BUILT_IN.equals(sound)) {
                    handler.post(() -> {
                        if (generation == playbackGeneration) load(AlarmAudio.BUILT_IN, generation);
                    });
                }
                return;
            }
            handler.post(() -> {
                if (generation != playbackGeneration) {
                    loaded.release();
                    return;
                }
                player = loaded;
                loaded.setOnErrorListener((failedPlayer, what, extra) -> {
                    if (generation == playbackGeneration && !AlarmAudio.BUILT_IN.equals(sound)) {
                        releasePlayer();
                        load(AlarmAudio.BUILT_IN, generation);
                    }
                    return true;
                });
                try {
                    loaded.start();
                } catch (IllegalStateException error) {
                    Log.w("RingingService", "Could not start alarm sound", error);
                }
            });
        });
    }

    private void stopAll(boolean retainNotifications) {
        List<ReminderSchedule.Occurrence> previous = new ArrayList<>(ringing.values());
        clearPlayback();
        if (retainNotifications) AlarmNotifications.deliver(this, previous, false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void clearPlayback() {
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(rotateSound);
        playbackGeneration++;
        releasePlayer();
        playingKey = null;
        for (String key : ringing.keySet()) AlarmNotifications.remove(this, key);
        ringing.clear();
        if (active == this) active = null;
    }

    private void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    @Override
    public void onDestroy() {
        clearPlayback();
        audioWorker.shutdown();
        super.onDestroy();
    }
}
