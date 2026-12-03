package com.glowup.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import java.text.NumberFormat;
import java.util.Locale;

public final class StepTrackingService extends Service implements SensorEventListener {
    static final String ACTION_STOP="com.glowup.app.action.STOP_STEP_TRACKING";
    static final String ACTION_REFRESH="com.glowup.app.action.REFRESH_STEP_TRACKING";
    static final String ACTION_STEPS_UPDATED="com.glowup.app.action.STEPS_UPDATED";
    private static final String CHANNEL_ID="step_tracking";
    private static final int NOTIFICATION_ID=2401;
    private android.content.SharedPreferences prefs;
    private GlowDb db;
    private SensorManager sensorManager;
    private Sensor stepSensor;
    private HandlerThread sensorThread;
    private Handler sensorHandler;
    private boolean usingStepDetector;
    private int bootCount=-1;
    private boolean tracking;
    private int lastNotificationSteps=-1;

    @Override public void onCreate(){
        super.onCreate(); prefs=getSharedPreferences("glowup",MODE_PRIVATE); db=new GlowDb(this); createNotificationChannel();
        try{bootCount=Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,-1);}catch(Exception ignored){bootCount=-1;}
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?null:intent.getAction();
        if(ACTION_STOP.equals(action)){prefs.edit().putBoolean("steps_enabled",false).apply();stopTracking();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();sendStepUpdate();return START_NOT_STICKY;}
        if(ACTION_REFRESH.equals(action)){if(tracking)updateNotification(db.getTodayStepCount());return START_STICKY;}
        if(tracking){updateNotification(db.getTodayStepCount());return START_STICKY;}
        if(!prefs.getBoolean("steps_enabled",false)||!hasRecognitionPermission()){stopSelf();return START_NOT_STICKY;}
        startAsForeground(db.getTodayStepCount());
        sensorManager=getSystemService(SensorManager.class);
        Sensor detector=sensorManager==null?null:sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
        stepSensor=detector!=null?detector:(sensorManager==null?null:sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER));
        usingStepDetector=detector!=null;
        if(stepSensor==null){failTracking();return START_NOT_STICKY;}
        sensorThread=new HandlerThread("GlowUpStepSensor");sensorThread.start();sensorHandler=new Handler(sensorThread.getLooper());
        try{tracking=sensorManager.registerListener(this,stepSensor,SensorManager.SENSOR_DELAY_NORMAL,sensorHandler);}catch(SecurityException e){tracking=false;}
        if(!tracking){failTracking();return START_NOT_STICKY;}
        sendStepUpdate();return START_STICKY;
    }
    private boolean hasRecognitionPermission(){return Build.VERSION.SDK_INT<29||checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)==PackageManager.PERMISSION_GRANTED;}
    private void startAsForeground(int steps){
        Notification n=buildNotification(steps);
        lastNotificationSteps=steps;
        if(Build.VERSION.SDK_INT>=34)startForeground(NOTIFICATION_ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH);
        else startForeground(NOTIFICATION_ID,n);
    }
    private Notification buildNotification(int steps){
        int goal=prefs.getInt("step_goal",10000);
        PendingIntent content=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String count=NumberFormat.getIntegerInstance(Locale.getDefault()).format(steps),target=NumberFormat.getIntegerInstance(Locale.getDefault()).format(goal);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL_ID).setSmallIcon(R.drawable.ic_stat_glowup)
                .setContentTitle("GlowUp is tracking steps").setContentText(count+" / "+target+" steps today")
                .setStyle(new Notification.BigTextStyle().bigText(count+" / "+target+" steps today"))
                .setContentIntent(content).setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).setOngoing(true);
        if(Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }
    private void createNotificationChannel(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(manager!=null&&Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL_ID,"Step tracking",NotificationManager.IMPORTANCE_LOW);c.setDescription("Keeps an ongoing step total visible while background tracking is on.");c.setShowBadge(false);manager.createNotificationChannel(c);}
    }
    private void updateNotification(int steps){NotificationManager m=getSystemService(NotificationManager.class);if(m!=null)m.notify(NOTIFICATION_ID,buildNotification(steps));lastNotificationSteps=steps;}
    @Override public void onSensorChanged(SensorEvent event){
        if(!tracking||event==null||event.values.length==0)return;
        long now=System.currentTimeMillis();
        long since=Math.max(0,SystemClock.elapsedRealtimeNanos()-event.timestamp);long eventTime=Math.max(0,now-since/1000000L);
        int today;
        if(usingStepDetector){
            int detectedSteps=Math.max(0,Math.round(event.values[0]));
            if(detectedSteps==0)return;
            today=db.recordDetectedSteps(detectedSteps,GlowDb.stepDateKey(eventTime),GlowDb.stepDateKey(now));
        }else{
            int total=Math.max(0,Math.round(event.values[0]));
            today=db.recordSensorSteps(total,bootCount,GlowDb.stepDateKey(eventTime),GlowDb.stepDateKey(now));
        }
        sendStepUpdate();if(today!=lastNotificationSteps)updateNotification(today);
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    private void failTracking(){prefs.edit().putBoolean("steps_enabled",false).apply();stopTracking();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();sendStepUpdate();}
    private void stopTracking(){if(sensorManager!=null)sensorManager.unregisterListener(this);tracking=false;if(sensorThread!=null){sensorThread.quitSafely();sensorThread=null;sensorHandler=null;}}
    private void sendStepUpdate(){Intent i=new Intent(ACTION_STEPS_UPDATED);i.setPackage(getPackageName());sendBroadcast(i);}
    @Override public void onDestroy(){stopTracking();if(db!=null)db.close();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
