package com.glowup.app;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import java.util.Calendar;

final class ReminderScheduler {
    static final String ACTION_GYM = "com.glowup.app.reminder.GYM";
    static final String ACTION_WATER = "com.glowup.app.reminder.WATER";
    static final String CHANNEL_GYM = "glowup_gym";
    static final String CHANNEL_WATER = "glowup_water";
    private static final int GYM_ID = 19001;
    private static final int WATER_ID = 60001;

    private ReminderScheduler() { }

    static void scheduleAll(Context context, SharedPreferences prefs) {
        createChannels(context);
        if (prefs.getBoolean("gym_enabled", true)) scheduleGym(context, prefs);
        else cancel(context, GYM_ID, ACTION_GYM);
        if (prefs.getBoolean("water_enabled", true)) scheduleWater(context, prefs);
        else cancel(context, WATER_ID, ACTION_WATER);
    }

    static void scheduleNext(Context context, SharedPreferences prefs, String action) {
        if (ACTION_GYM.equals(action) && prefs.getBoolean("gym_enabled", true)) scheduleGym(context, prefs);
        else if (ACTION_WATER.equals(action) && prefs.getBoolean("water_enabled", true)) scheduleWater(context, prefs);
    }

    private static void scheduleGym(Context context, SharedPreferences prefs) {
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, prefs.getInt("gym_hour", 19));
        next.set(Calendar.MINUTE, prefs.getInt("gym_minute", 0));
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis()) next.add(Calendar.DAY_OF_YEAR, 1);
        schedule(context, GYM_ID, ACTION_GYM, next.getTimeInMillis());
    }

    private static void scheduleWater(Context context, SharedPreferences prefs) {
        int interval = Math.max(15, Math.min(180, prefs.getInt("water_interval", 60)));
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, prefs.getInt("water_start_hour", 8));
        start.set(Calendar.MINUTE, prefs.getInt("water_start_minute", 0));
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        Calendar end = (Calendar) start.clone();
        end.set(Calendar.HOUR_OF_DAY, prefs.getInt("water_end_hour", 22));
        end.set(Calendar.MINUTE, prefs.getInt("water_end_minute", 0));
        if (!end.after(start)) end.add(Calendar.DAY_OF_YEAR, 1);

        Calendar now = Calendar.getInstance();
        if (!now.before(end)) {
            start.add(Calendar.DAY_OF_YEAR, 1);
            end.add(Calendar.DAY_OF_YEAR, 1);
        }
        Calendar next;
        if (now.before(start)) {
            next = (Calendar) start.clone();
            next.add(Calendar.MINUTE, interval);
        } else {
            long elapsed = now.getTimeInMillis() - start.getTimeInMillis();
            int steps = (int) (elapsed / (interval * 60_000L)) + 1;
            next = (Calendar) start.clone();
            next.add(Calendar.MINUTE, steps * interval);
            if (next.after(end)) {
                start.add(Calendar.DAY_OF_YEAR, 1);
                next = (Calendar) start.clone();
                next.add(Calendar.MINUTE, interval);
            }
        }
        if (!next.after(now)) next.add(Calendar.MINUTE, interval);
        schedule(context, WATER_ID, ACTION_WATER, next.getTimeInMillis());
    }

    private static void schedule(Context context, int id, String action, long time) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(action);
        intent.setData(Uri.parse("glowup://reminder/" + id));
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending);
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending);
            }
        } catch (SecurityException e) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending);
        }
    }

    private static void cancel(Context context, int id, String action) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(action);
        intent.setData(Uri.parse("glowup://reminder/" + id));
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager != null) manager.cancel(pending);
        pending.cancel();
    }

    static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel gym = new NotificationChannel(CHANNEL_GYM, "Gym reminders", NotificationManager.IMPORTANCE_DEFAULT);
        gym.setDescription("Your scheduled training reminder.");
        NotificationChannel water = new NotificationChannel(CHANNEL_WATER, "Water reminders", NotificationManager.IMPORTANCE_DEFAULT);
        water.setDescription("Hydration reminders during your active hours.");
        manager.createNotificationChannel(gym);
        manager.createNotificationChannel(water);
    }
}
