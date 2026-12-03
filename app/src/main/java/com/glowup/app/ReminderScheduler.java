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
    static final String ACTION_TASK = "com.glowup.app.reminder.TASK";
    static final String CHANNEL_GYM = "glowup_gym";
    static final String CHANNEL_WATER = "glowup_water";
    static final String CHANNEL_TASK = "glowup_tasks";
    private static final int GYM_ID = 19001;
    private static final int WATER_ID = 60001;
    private static final int REMINDER_RULES_VERSION = 2;

    private ReminderScheduler() { }

    static void migrateSettings(SharedPreferences prefs) {
        if (prefs.getInt("reminder_rules_version", 0) >= REMINDER_RULES_VERSION) return;
        SharedPreferences.Editor edit = prefs.edit();
        boolean hasQuietStart = prefs.contains("water_start_hour") || prefs.contains("water_start_minute");
        boolean hasQuietEnd = prefs.contains("water_end_hour") || prefs.contains("water_end_minute");
        if (!hasQuietStart) edit.putInt("water_start_hour", 22).putInt("water_start_minute", 0);
        else {
            if (!prefs.contains("water_start_hour")) edit.putInt("water_start_hour", 22);
            if (!prefs.contains("water_start_minute")) edit.putInt("water_start_minute", 0);
        }
        if (!hasQuietEnd) edit.putInt("water_end_hour", 8).putInt("water_end_minute", 0);
        else {
            if (!prefs.contains("water_end_hour")) edit.putInt("water_end_hour", 8);
            if (!prefs.contains("water_end_minute")) edit.putInt("water_end_minute", 0);
        }
        edit.putInt("reminder_rules_version", REMINDER_RULES_VERSION).apply();
    }

    static void scheduleAll(Context context, SharedPreferences prefs) {
        migrateSettings(prefs);
        createChannels(context);
        if (prefs.getBoolean("gym_enabled", true)) scheduleGym(context, prefs);
        else cancel(context, GYM_ID, ACTION_GYM);
        if (prefs.getBoolean("water_enabled", true)) scheduleWater(context, prefs);
        else cancel(context, WATER_ID, ACTION_WATER);
        scheduleTaskReminders(context);
    }

    static void scheduleNext(Context context, SharedPreferences prefs, String action) {
        if (ACTION_GYM.equals(action) && prefs.getBoolean("gym_enabled", true)) scheduleGym(context, prefs);
        else if (ACTION_WATER.equals(action) && prefs.getBoolean("water_enabled", true)) scheduleWater(context, prefs);
    }

    private static void scheduleTaskReminders(Context context) {
        GlowDb db = new GlowDb(context);
        try {
            for (GlowDb.DailyTask task : db.getPendingTaskReminders(System.currentTimeMillis()))
                scheduleTaskReminder(context, task);
        } finally { db.close(); }
    }

    static void scheduleTaskReminder(Context context, GlowDb.DailyTask task) {
        if (task == null) return;
        if (task.done || task.reminderAt <= System.currentTimeMillis()) {
            cancelTaskReminder(context, task.id); return;
        }
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_TASK); intent.putExtra("task_id", task.id);
        intent.setData(Uri.parse("glowup://task/" + Uri.encode(task.id)));
        PendingIntent pending = PendingIntent.getBroadcast(context, taskRequestCode(task.id), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms())
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.reminderAt, pending);
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.reminderAt, pending);
        } catch (SecurityException e) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.reminderAt, pending);
        }
    }

    static void cancelTaskReminder(Context context, String taskId) {
        if (taskId == null || taskId.isEmpty()) return;
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_TASK); intent.setData(Uri.parse("glowup://task/" + Uri.encode(taskId)));
        PendingIntent pending = PendingIntent.getBroadcast(context, taskRequestCode(taskId), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager != null) manager.cancel(pending);
        pending.cancel();
        NotificationManager notifications=context.getSystemService(NotificationManager.class);
        if(notifications!=null)notifications.cancel(taskNotificationId(taskId));
    }

    static int taskRequestCode(String taskId) { return 72000 + (taskId == null ? 0 : (taskId.hashCode() & 0x00ffffff)); }
    static int taskNotificationId(String taskId) { return 92000 + (taskId == null ? 0 : (taskId.hashCode() & 0x00ffffff)); }

    private static void scheduleGym(Context context, SharedPreferences prefs) {
        Calendar now = Calendar.getInstance();
        Calendar next = (Calendar) now.clone();
        next.set(Calendar.HOUR_OF_DAY, prefs.getInt("gym_hour", 19));
        next.set(Calendar.MINUTE, prefs.getInt("gym_minute", 0));
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        next.add(Calendar.MINUTE, -30);
        if (!next.after(now)) next.add(Calendar.DAY_OF_YEAR, 1);
        schedule(context, GYM_ID, ACTION_GYM, next.getTimeInMillis());
    }

    private static void scheduleWater(Context context, SharedPreferences prefs) {
        int interval = Math.max(15, Math.min(180, prefs.getInt("water_interval", 60)));
        Calendar now = Calendar.getInstance();
        Calendar activeStart = (Calendar) now.clone();
        activeStart.set(Calendar.HOUR_OF_DAY, prefs.getInt("water_end_hour", 8));
        activeStart.set(Calendar.MINUTE, prefs.getInt("water_end_minute", 0));
        activeStart.set(Calendar.SECOND, 0);
        activeStart.set(Calendar.MILLISECOND, 0);
        Calendar activeEnd = (Calendar) now.clone();
        activeEnd.set(Calendar.HOUR_OF_DAY, prefs.getInt("water_start_hour", 22));
        activeEnd.set(Calendar.MINUTE, prefs.getInt("water_start_minute", 0));
        activeEnd.set(Calendar.SECOND, 0);
        activeEnd.set(Calendar.MILLISECOND, 0);
        if (!activeEnd.after(activeStart)) activeEnd.add(Calendar.DAY_OF_YEAR, 1);

        if (now.before(activeStart)) {
            if (activeEnd.get(Calendar.DAY_OF_YEAR) != activeStart.get(Calendar.DAY_OF_YEAR)) {
                Calendar previousEnd = (Calendar) activeEnd.clone();
                previousEnd.add(Calendar.DAY_OF_YEAR, -1);
                if (now.before(previousEnd)) {
                    activeStart.add(Calendar.DAY_OF_YEAR, -1);
                    activeEnd.add(Calendar.DAY_OF_YEAR, -1);
                }
            }
        } else if (!now.before(activeEnd)) {
            activeStart.add(Calendar.DAY_OF_YEAR, 1);
            activeEnd.add(Calendar.DAY_OF_YEAR, 1);
        }

        Calendar next;
        if (now.before(activeStart)) next = (Calendar) activeStart.clone();
        else {
            long elapsed = now.getTimeInMillis() - activeStart.getTimeInMillis();
            int intervals = (int) (elapsed / (interval * 60_000L)) + 1;
            next = (Calendar) activeStart.clone();
            next.add(Calendar.MINUTE, intervals * interval);
        }
        if (!next.before(activeEnd)) {
            activeStart.add(Calendar.DAY_OF_YEAR, 1);
            next = activeStart;
        }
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
        water.setDescription("Hydration reminders outside your quiet hours.");
        manager.createNotificationChannel(gym);
        manager.createNotificationChannel(water);
        NotificationChannel tasks = new NotificationChannel(CHANNEL_TASK, "Task reminders", NotificationManager.IMPORTANCE_DEFAULT);
        tasks.setDescription("Alerts for tasks in your daily notes.");
        manager.createNotificationChannel(tasks);
    }
}
