package com.glowup.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.text.NumberFormat;
import java.util.Locale;

public final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ReminderScheduler.ACTION_TASK.equals(action)) {
            showTaskReminder(context, intent == null ? null : intent.getStringExtra("task_id"));
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences("glowup", Context.MODE_PRIVATE);
        boolean gym = ReminderScheduler.ACTION_GYM.equals(action);
        if (gym && prefs.getBoolean("gym_enabled", true)) show(context, true, false, 0, 0);
        if (!gym && ReminderScheduler.ACTION_WATER.equals(action)
                && prefs.getBoolean("water_enabled", true)) {
            int goal = Math.max(1, prefs.getInt("goal_ml", 5000));
            int drank = readTodayWater(context);
            if (drank < goal) show(context, false, false, drank, goal);
        }
        ReminderScheduler.scheduleNext(context, prefs, action);
    }

    static void sendTestWater(Context context) { show(context, false, true, 0, 0); }

    private static void showTaskReminder(Context context, String taskId) {
        if (taskId == null || taskId.isEmpty()) return;
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        GlowDb db = new GlowDb(context);
        GlowDb.DailyTask task;
        try { task = db.getTask(taskId); }
        finally { db.close(); }
        if (task == null || task.done) return;
        ReminderScheduler.createChannels(context);
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, ReminderScheduler.taskRequestCode(taskId), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(context, ReminderScheduler.CHANNEL_TASK)
                .setSmallIcon(R.drawable.ic_stat_glowup)
                .setContentTitle(task.title)
                .setContentText("A task you planned for " + task.dayKey + ".")
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(ReminderScheduler.taskNotificationId(taskId), builder.build());
    }

    private static int readTodayWater(Context context) {
        try {
            GlowDb db = new GlowDb(context);
            try { return db.getTodayWater(); }
            finally { db.close(); }
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    private static void show(Context context, boolean gym, boolean test, int drank, int goal) {
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        ReminderScheduler.createChannels(context);
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, gym ? 19002 : 60002, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String channel = gym ? ReminderScheduler.CHANNEL_GYM : ReminderScheduler.CHANNEL_WATER;
        String title = test ? "Water reminder test" : gym ? "Gym session in 30 minutes" : "Hydration check";
        String body;
        if (test) body = "GlowUp can send water reminders to this phone.";
        else if (gym) body = "Your daily session starts at " + String.format(Locale.getDefault(), "%02d:%02d",
                context.getSharedPreferences("glowup", Context.MODE_PRIVATE).getInt("gym_hour", 19),
                context.getSharedPreferences("glowup", Context.MODE_PRIVATE).getInt("gym_minute", 0)) + ".";
        else body = "You've logged " + formatMl(drank) + " of " + formatMl(goal)
                + " ml today. " + formatMl(goal - drank) + " ml to your daily goal.";
        Notification.Builder builder = new Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_stat_glowup)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(gym ? 19003 : 60003, builder.build());
    }

    private static String formatMl(int amount) {
        return NumberFormat.getIntegerInstance(Locale.getDefault()).format(Math.max(0, amount));
    }
}
