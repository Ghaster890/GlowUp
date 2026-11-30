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

public final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        SharedPreferences prefs = context.getSharedPreferences("glowup", Context.MODE_PRIVATE);
        boolean gym = ReminderScheduler.ACTION_GYM.equals(action);
        if (gym && prefs.getBoolean("gym_enabled", true)) show(context, true, false);
        if (!gym && ReminderScheduler.ACTION_WATER.equals(action) && prefs.getBoolean("water_enabled", true)) show(context, false, false);
        ReminderScheduler.scheduleNext(context, prefs, action);
    }

    static void sendTestWater(Context context) { show(context, false, true); }

    private static void show(Context context, boolean gym, boolean test) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        ReminderScheduler.createChannels(context);
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, gym ? 19002 : 60002, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String channel = gym ? ReminderScheduler.CHANNEL_GYM : ReminderScheduler.CHANNEL_WATER;
        String title = test ? "Water reminder test" : gym ? "Gym session in 30 minutes" : "Hydration check";
        String body = test ? "GlowUp can send water reminders to this phone."
                : gym ? "Your daily session starts at " + String.format(java.util.Locale.getDefault(), "%02d:%02d",
                context.getSharedPreferences("glowup", Context.MODE_PRIVATE).getInt("gym_hour", 19),
                context.getSharedPreferences("glowup", Context.MODE_PRIVATE).getInt("gym_minute", 0)) + "."
                : "Add a glass of water and keep your hydration goal in sight.";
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
}
