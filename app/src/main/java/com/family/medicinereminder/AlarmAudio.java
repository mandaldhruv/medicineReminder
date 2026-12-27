package com.family.medicinereminder;

import android.content.Context;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

final class AlarmAudio {
    static final String DEFAULT = "default";
    static final String DEFAULT_LABEL = "Phone’s default alarm";
    static final String BUILT_IN = "built-in";
    static final String BUILT_IN_LABEL = "Medicine Reminder tone";
    private static final String FILE = "file:";
    private static final long MAX_BYTES = 50L * 1024 * 1024;

    static final class Choice {
        final String value;
        final String label;

        Choice(String value, String label) {
            this.value = value;
            this.label = label;
        }
    }

    static Choice importFile(Context context, Uri uri) throws IOException {
        File target = new File(directory(context), UUID.randomUUID().toString());
        if (!target.getParentFile().isDirectory() && !target.getParentFile().mkdirs()) {
            throw new IOException("Audio directory is unavailable");
        }
        boolean ready = false;
        try {
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                 FileOutputStream output = new FileOutputStream(target)) {
                if (input == null) throw new IOException("Audio file is unavailable");
                byte[] buffer = new byte[32 * 1024];
                long total = 0;
                int length;
                while ((length = input.read(buffer)) != -1) {
                    total += length;
                    if (total > MAX_BYTES) throw new IOException("Choose a file under 50 MB");
                    output.write(buffer, 0, length);
                }
            }
            Choice choice = new Choice(FILE + target.getName(), fileLabel(context, uri));
            MediaPlayer player = prepare(context, choice.value, false);
            player.release();
            ready = true;
            return choice;
        } finally {
            if (!ready) target.delete();
        }
    }

    static void removeFile(Context context, String sound) {
        if (sound.startsWith(FILE)) audioFile(context, sound).delete();
    }

    static MediaPlayer prepare(Context context, String sound, boolean alarm) throws IOException {
        MediaPlayer player = new MediaPlayer();
        boolean prepared = false;
        try {
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            if (alarm) player.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
            if (sound.startsWith(FILE)) {
                try (FileInputStream input = new FileInputStream(audioFile(context, sound))) {
                    player.setDataSource(input.getFD());
                }
            } else if (BUILT_IN.equals(sound)) {
                try (android.content.res.AssetFileDescriptor asset =
                             context.getResources().openRawResourceFd(R.raw.reminder_tone)) {
                    player.setDataSource(asset.getFileDescriptor(), asset.getStartOffset(), asset.getLength());
                }
            } else {
                Uri uri = DEFAULT.equals(sound) ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        : Uri.parse(sound);
                player.setDataSource(context, uri);
            }
            player.setLooping(alarm);
            player.prepare();
            prepared = true;
            return player;
        } finally {
            if (!prepared) player.release();
        }
    }

    private static String fileLabel(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) return name;
            }
        } catch (RuntimeException ignored) {
            // Some providers supply the file but omit its display name.
        }
        return "Audio file";
    }

    private static File directory(Context context) {
        return new File(context.createDeviceProtectedStorageContext().getFilesDir(), "alarm_sounds");
    }

    private static File audioFile(Context context, String sound) {
        return new File(directory(context), sound.substring(FILE.length()));
    }
}
