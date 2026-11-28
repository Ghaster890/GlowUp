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

final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        SharedPreferences prefs = context.getSharedPreferences("glowup", Context.MODE_PRIVATE);
        boolean gym = ReminderScheduler.ACTION_GYM.equals(action);
        if (gym && prefs.getBoolean("gym_enabled", true)) show(context, true);
        if (!gym && ReminderScheduler.ACTION_WATER.equals(action) && prefs.getBoolean("water_enabled", true)) show(context, false);
        ReminderScheduler.scheduleNext(context, prefs, action);
    }

    private void show(Context context, boolean gym) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        ReminderScheduler.createChannels(context);
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, gym ? 19002 : 60002, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String channel = gym ? ReminderScheduler.CHANNEL_GYM : ReminderScheduler.CHANNEL_WATER;
        String title = gym ? "Gym time" : "Hydration check";
        String body = gym ? "Your machine workout is ready when you are."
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
