package com.glowup.app;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if(intent==null||intent.getAction()==null)return;
        ReminderScheduler.scheduleAll(context,context.getSharedPreferences("glowup",Context.MODE_PRIVATE));
        String action=intent.getAction();
        if(!Intent.ACTION_BOOT_COMPLETED.equals(action)&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))return;
        if(!context.getSharedPreferences("glowup",Context.MODE_PRIVATE).getBoolean("steps_enabled",false))return;
        if(Build.VERSION.SDK_INT>=29&&context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)!=PackageManager.PERMISSION_GRANTED)return;
        Intent service=new Intent(context,StepTrackingService.class);
        try{if(Build.VERSION.SDK_INT>=26)context.startForegroundService(service);else context.startService(service);}
        catch(RuntimeException ignored){ }
    }
}