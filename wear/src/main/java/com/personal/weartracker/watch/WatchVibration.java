package com.personal.weartracker.watch;

import android.app.AlarmManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

final class WatchVibration {
    static final String ACTION = "com.personal.weartracker.PERIODIC_VIBRATION";
    static final int DEFAULT_MINUTES = 30;
    static final int MAX_MINUTES = 180;
    private static final int REQUEST_CODE = 34;
    private static final long MINUTE = 60_000L;
    private static final String NEXT = "nextElapsed";

    enum Pattern {
        SHORT("Kısa", 0, 150),
        DOUBLE("Çift", 0, 150, 120, 150),
        LONG("Uzun", 0, 500);

        final String label;
        private final long[] timings;

        Pattern(String label, long... timings) {
            this.label = label;
            this.timings = timings;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("watch_vibration", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean("enabled", false);
    }

    static int minutes(Context context) {
        return Math.max(1, Math.min(MAX_MINUTES, prefs(context).getInt("minutes", DEFAULT_MINUTES)));
    }

    static Pattern pattern(Context context) {
        try {
            return Pattern.valueOf(prefs(context).getString("pattern", Pattern.DOUBLE.name()));
        } catch (IllegalArgumentException e) {
            return Pattern.DOUBLE;
        }
    }

    static boolean configure(Context context, boolean enabled, int minutes) {
        SharedPreferences preferences = prefs(context);
        // Reapplying the current interval should leave the upcoming pulse in place.
        if (enabled == enabled(context) && minutes == minutes(context)) return true;
        SharedPreferences.Editor edit = preferences.edit().putBoolean("enabled", enabled)
                .putInt("minutes", minutes);
        if (enabled) edit.putLong(NEXT, SystemClock.elapsedRealtime() + minutes * MINUTE);
        else edit.remove(NEXT);
        if (!edit.commit()) return false;
        schedule(context);
        return true;
    }

    static boolean setPattern(Context context, Pattern pattern) {
        return prefs(context).edit().putString("pattern", pattern.name()).commit();
    }

    static boolean canScheduleExactly(Context context) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        return alarms != null && (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms());
    }

    static void schedule(Context context) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        var alarm = WatchAlerts.alarm(context, ACTION, REQUEST_CODE);
        if (!enabled(context)) {
            alarms.cancel(alarm);
            return;
        }

        long now = SystemClock.elapsedRealtime();
        long interval = minutes(context) * MINUTE;
        SharedPreferences preferences = prefs(context);
        long due = preferences.getLong(NEXT, 0);
        if (due <= 0 || due > now + interval) {
            due = now + interval;
            preferences.edit().putLong(NEXT, due).apply();
        }
        long trigger = Math.max(now + 1, due);
        if (canScheduleExactly(context)) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, alarm);
                return;
            } catch (SecurityException ignored) {
                // The permission may have changed while scheduling.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, alarm);
    }

    static void restartAfterBoot(Context context) {
        prefs(context).edit().remove(NEXT).apply();
        schedule(context);
    }

    // The UI ticker and the alarm receiver both run on the main looper.
    static boolean deliverIfDue(Context context) {
        if (!enabled(context)) return false;
        SharedPreferences preferences = prefs(context);
        long due = preferences.getLong(NEXT, 0);
        long now = SystemClock.elapsedRealtime();
        if (due <= 0 || now < due) return false;

        long interval = minutes(context) * MINUTE;
        preferences.edit().putLong(NEXT, nextAfter(due, now, interval)).apply();
        schedule(context);
        vibrate(context, pattern(context));
        return true;
    }

    // Skip missed slots while keeping the cadence established when enabled.
    static long nextAfter(long due, long now, long interval) {
        return due + ((now - due) / interval + 1) * interval;
    }

    static boolean vibrate(Context context, Pattern pattern) {
        Vibrator vibrator;
        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager manager = context.getSystemService(VibratorManager.class);
            vibrator = manager == null ? null : manager.getDefaultVibrator();
        } else {
            vibrator = context.getSystemService(Vibrator.class);
        }
        if (vibrator == null || !vibrator.hasVibrator()) return false;

        VibrationEffect effect = VibrationEffect.createWaveform(pattern.timings, -1);
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, new VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_NOTIFICATION).build());
        } else {
            vibrator.vibrate(effect, new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        }
        return true;
    }
}
