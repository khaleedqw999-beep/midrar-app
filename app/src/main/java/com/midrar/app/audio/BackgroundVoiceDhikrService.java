package com.midrar.app.audio;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import com.midrar.app.R;
import com.midrar.app.data.AppState;
import com.midrar.app.data.StorageManager;
import com.midrar.app.sync.LeaderboardManager;
import com.midrar.app.ui.MainActivity;
import com.midrar.app.widget.MidrarOasisWidgetProvider;

/**
 * BackgroundVoiceDhikrService - Runs VoiceDhikrEngine in a microphone ForegroundService
 * with a quiet persistent counter notification and PARTIAL_WAKE_LOCK.
 */
public class BackgroundVoiceDhikrService extends Service {

    public static final String ACTION_START = "com.midrar.app.audio.ACTION_START_BG_VOICE";
    public static final String ACTION_STOP = "com.midrar.app.audio.ACTION_STOP_BG_VOICE";
    public static final String ACTION_VOICE_DHIKR_COUNTED = "com.midrar.app.audio.ACTION_VOICE_DHIKR_COUNTED";
    public static final String ACTION_BG_VOICE_STATE_CHANGED = "com.midrar.app.audio.ACTION_BG_VOICE_STATE_CHANGED";
    public static final String EXTRA_TODAY_COUNT = "today_count";
    public static final String EXTRA_IS_RUNNING = "is_running";

    private static final String CHANNEL_ID = "midrar_bg_voice";
    private static final int NOTIFICATION_ID = 5501;

    private static volatile boolean running = false;

    private VoiceDhikrEngine voiceEngine;
    private PowerManager.WakeLock wakeLock;
    private long lastSyncMs = 0L;

    public static boolean isRunning() {
        return running;
    }

    public static void startService(Context context) {
        Intent intent = new Intent(context, BackgroundVoiceDhikrService.class);
        intent.setAction(ACTION_START);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void stopService(Context context) {
        if (!running) return;
        Intent intent = new Intent(context, BackgroundVoiceDhikrService.class);
        intent.setAction(ACTION_STOP);
        try {
            context.startService(intent);
        } catch (Exception e) {
            context.stopService(new Intent(context, BackgroundVoiceDhikrService.class));
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopAndCleanup();
            return START_NOT_STICKY;
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            stopAndCleanup();
            return START_NOT_STICKY;
        }

        StorageManager sm = StorageManager.getInstance(this);
        AppState state = sm.getState();
        int todayCount = state != null ? state.todayCount : 0;
        int dailyGoal = state != null ? state.dailyGoal : 500;
        Notification notif = buildNotification(todayCount, dailyGoal);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, notif);
        }

        acquireWakeLock();
        startVoiceEngine();

        running = true;
        broadcastStateChanged(true);
        MidrarOasisWidgetProvider.updateAllWidgets(this);
        return START_STICKY;
    }

    private void startVoiceEngine() {
        if (voiceEngine == null) {
            voiceEngine = new VoiceDhikrEngine(this);
        }
        voiceEngine.setListener(new VoiceDhikrEngine.VoiceDhikrListener() {
            @Override
            public void onDhikrSpoken(int effectType, String matchedPhrase) {
                onBackgroundDhikrDetected();
            }

            @Override
            public void onListeningStateChanged(boolean isListening, @Nullable String statusHint) {
                if (!isListening && running) {
                    stopAndCleanup();
                }
            }
        });
        if (!voiceEngine.isRunning()) {
            voiceEngine.start();
        }
    }

    private void onBackgroundDhikrDetected() {
        StorageManager sm = StorageManager.getInstance(this);
        AppState prev = sm.getState();
        int beforeCount = prev != null ? prev.todayCount : 0;
        boolean counted = sm.performIstighfar(System.currentTimeMillis(), false);
        if (!counted) return;

        sm.saveStateSync();
        AppState cur = sm.getState();
        int todayCount = cur != null ? cur.todayCount : beforeCount + 1;
        int dailyGoal = cur != null ? cur.dailyGoal : 500;

        if (cur != null && cur.settings != null && cur.settings.hapticsEnabled) {
            NativeHaptics h = NativeHaptics.getInstance(this);
            if (dailyGoal > 0 && beforeCount < dailyGoal && todayCount >= dailyGoal) {
                h.goalCompletedPattern();
            } else if (todayCount % 100 == 0) {
                h.hundredMilestonePattern();
            } else {
                h.lightTap();
            }
        }

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIFICATION_ID, buildNotification(todayCount, dailyGoal));
        }

        MidrarOasisWidgetProvider.updateAllWidgets(this);

        Intent countedIntent = new Intent(ACTION_VOICE_DHIKR_COUNTED);
        countedIntent.setPackage(getPackageName());
        countedIntent.putExtra(EXTRA_TODAY_COUNT, todayCount);
        sendBroadcast(countedIntent);

        long now = System.currentTimeMillis();
        if (now - lastSyncMs >= 5000L) {
            lastSyncMs = now;
            LeaderboardManager.syncUserScoreQuietly(this, cur);
        }
    }

    private void acquireWakeLock() {
        if (wakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Midrar:VoiceDhikrWakeLock");
                wakeLock.setReferenceCounted(false);
            }
        }
        if (wakeLock != null && !wakeLock.isHeld()) {
            wakeLock.acquire();
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {}
        }
    }

    private void stopAndCleanup() {
        running = false;
        if (voiceEngine != null) {
            voiceEngine.destroy();
            voiceEngine = null;
        }
        releaseWakeLock();
        broadcastStateChanged(false);
        MidrarOasisWidgetProvider.updateAllWidgets(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        stopSelf();
    }

    private void broadcastStateChanged(boolean isRunningNow) {
        Intent intent = new Intent(ACTION_BG_VOICE_STATE_CHANGED);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_IS_RUNNING, isRunningNow);
        sendBroadcast(intent);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "الذكر الصوتي في الخلفية",
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription("إشعار هادئ لحساب الذكر بالصوت أثناء إغلاق التطبيق");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification buildNotification(int todayCount, int dailyGoal) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(
                this, 551, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, BackgroundVoiceDhikrService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(
                this, 552, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_app)
                .setContentTitle("🎙️ الذكر الصوتي يعمل في الخلفية")
                .setContentText("عداد اليوم: " + todayCount + " / " + dailyGoal)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(contentPi)
                .addAction(0, "إيقاف", stopPi)
                .build();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (voiceEngine != null) {
            voiceEngine.destroy();
            voiceEngine = null;
        }
        releaseWakeLock();
        broadcastStateChanged(false);
        MidrarOasisWidgetProvider.updateAllWidgets(this);
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
