package com.glowup.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent != null && intent.getAction() != null) {
            ReminderScheduler.scheduleAll(context, context.getSharedPreferences("glowup", Context.MODE_PRIVATE));
        }
    }
}
