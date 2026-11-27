package com.midrar.app.sync;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.midrar.app.R;
import com.midrar.app.notifications.MidrarAlarmReceiver;
import com.midrar.app.notifications.NotificationScheduler;
import com.midrar.app.ui.MainActivity;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.lang.reflect.Type;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * RemoteConfigManager V5.3 - Khaled's Remote Admin Panel powered by Supabase (`public.app_config`).
 *
 * Features:
 * 1. Persistent In-App Update Card whenever `latest_version_code > installedVersionCode`:
 *    - Shows every time the user enters the app until they install the new version.
 *    - Side-by-side buttons: "تحديث الآن" (direct download link) and "تذكيري لاحقاً" (15-min snooze + real alarm notification).
 *    - Automatically cancels all reminders & never shows again once installedVersionCode >= latest_version_code.
 * 2. One-time Remote Broadcast Announcements via `announcement_id`.
 */
public class RemoteConfigManager {

    private static final String TAG = "MidrarRemoteAdmin";
    private static final String PREFS = "midrar_remote_admin_v1";
    private static final String KEY_LAST_ANN_ID = "last_seen_announcement_id";
    private static final String KEY_CACHED_DOWNLOAD_URL = "cached_download_url";
    private static final int NOTIF_UPDATE_ID = 8900;
    private static final int RC_UPDATE_SNOOZE = 8915;
    private static final long SNOOZE_INTERVAL_MS = 15L * 60L * 1000L; // 15 minutes

    public static final class AppConfig {
        public int id;
        public int latest_version_code;
        public String latest_version_name;
        public String update_url;
        public String update_message;
        public int announcement_id;
        public String announcement_title;
        public String announcement_body;
    }

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final Gson gson = new Gson();

    private static WeakReference<Dialog> activeUpdateDialogRef = new WeakReference<>(null);
    private static Runnable pendingInAppSnoozeRunnable = null;
    private static long lastCheckMs = 0L;

    public static void checkRemoteAdminUpdates(Activity activity) {
        if (activity == null || !LeaderboardManager.isServerConfigured() || !LeaderboardManager.isOnline(activity)) {
            return;
        }
        long now = System.currentTimeMillis();
        // Avoid spamming network calls within 3 seconds of rapid lifecycle callbacks
        if (now - lastCheckMs < 3000L) {
            return;
        }
        lastCheckMs = now;

        final Context appCtx = activity.getApplicationContext();
        final WeakReference<Activity> actRef = new WeakReference<>(activity);
        executor.execute(() -> {
            try {
                AppConfig cfg = fetchConfigSync();
                if (cfg == null) return;
                mainHandler.post(() -> {
                    Activity act = actRef.get();
                    if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                        handleConfigOnUi(act, appCtx, cfg);
                    }
                });
            } catch (Exception e) {
                Log.d(TAG, "Remote config check skipped: " + e.getMessage());
            }
        });
    }

    private static void handleConfigOnUi(Activity activity, Context appCtx, AppConfig cfg) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        SharedPreferences sp = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (cfg.update_url != null && cfg.update_url.trim().startsWith("http")) {
            sp.edit().putString(KEY_CACHED_DOWNLOAD_URL, cfg.update_url.trim()).apply();
        }

        // 1. Check for Remote Broadcast Announcement (fires once per announcement_id)
        int lastAnnId = sp.getInt(KEY_LAST_ANN_ID, 0);
        if (cfg.announcement_id > lastAnnId
                && cfg.announcement_title != null && !cfg.announcement_title.trim().isEmpty()
                && cfg.announcement_body != null && !cfg.announcement_body.trim().isEmpty()) {
            sp.edit().putInt(KEY_LAST_ANN_ID, cfg.announcement_id).apply();
            postSystemNotification(appCtx, 8800 + cfg.announcement_id, cfg.announcement_title.trim(), cfg.announcement_body.trim());
            new AlertDialog.Builder(activity)
                    .setTitle(cfg.announcement_title.trim())
                    .setMessage(cfg.announcement_body.trim())
                    .setPositiveButton("حسناً ✨", null)
                    .show();
        }

        // 2. Persistent Remote App Update Prompt (shows every app entry until user updates!)
        int installedCode = getInstalledVersionCode(appCtx);
        if (cfg.latest_version_code > installedCode) {
            showStyledUpdateDialog(activity, appCtx, cfg);
        } else {
            // User is already on the latest version -> permanently stop & clear any update reminders
            cancelUpdateReminders(appCtx);
        }
    }

    private static void showStyledUpdateDialog(Activity activity, Context appCtx, AppConfig cfg) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        Dialog existing = activeUpdateDialogRef.get();
        if (existing != null && existing.isShowing()) {
            return;
        }

        String verName = (cfg.latest_version_name != null && !cfg.latest_version_name.trim().isEmpty())
                ? cfg.latest_version_name.trim()
                : String.valueOf(cfg.latest_version_code);
        String msg = (cfg.update_message != null && !cfg.update_message.trim().isEmpty())
                ? cfg.update_message.trim()
                : "يتوفر الآن تحديث جديد لتطبيق «مِدْرَار» (الإصدار " + verName + ") بمزايا وتحسينات مهمة. حدّث تطبيقك الآن للاستمتاع بآخر التطوير ✨";
        final String downloadLink = (cfg.update_url != null && cfg.update_url.trim().startsWith("http"))
                ? cfg.update_url.trim()
                : getCachedDownloadUrl(appCtx);

        float d = activity.getResources().getDisplayMetrics().density;
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setPadding((int) (22 * d), (int) (22 * d), (int) (22 * d), (int) (20 * d));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(24 * d);
        cardBg.setColor(Color.parseColor("#0E1D18"));
        cardBg.setStroke((int) (1.5f * d), Color.parseColor("#245243"));
        card.setBackground(cardBg);

        // Top Version Pill
        TextView tvBadge = new TextView(activity);
        tvBadge.setText("🚀 تحديث جديد · الإصدار " + verName);
        tvBadge.setTextColor(Color.parseColor("#34D399"));
        tvBadge.setTextSize(12f);
        tvBadge.setTypeface(null, Typeface.BOLD);
        tvBadge.setPadding((int) (12 * d), (int) (5 * d), (int) (12 * d), (int) (5 * d));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(16 * d);
        badgeBg.setColor(Color.parseColor("#163329"));
        tvBadge.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.gravity = Gravity.START;
        tvBadge.setLayoutParams(badgeLp);
        card.addView(tvBadge);

        // Title
        TextView tvTitle = new TextView(activity);
        tvTitle.setText("تحديث مهم لتطبيق مِدْرَار");
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(18.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = (int) (12 * d);
        tvTitle.setLayoutParams(titleLp);
        card.addView(tvTitle);

        // Message body
        TextView tvBody = new TextView(activity);
        tvBody.setText(msg);
        tvBody.setTextColor(Color.parseColor("#C7D8D2"));
        tvBody.setTextSize(14f);
        tvBody.setLineSpacing(4 * d, 1.0f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = (int) (10 * d);
        tvBody.setLayoutParams(bodyLp);
        card.addView(tvBody);

        // Side-by-side Action Buttons Row ("تحديث الآن" + "تذكيري لاحقاً")
        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = (int) (20 * d);
        btnRow.setLayoutParams(rowLp);

        // Primary Button: Update Now
        TextView btnUpdateNow = new TextView(activity);
        btnUpdateNow.setText("تحديث الآن");
        btnUpdateNow.setTextColor(Color.WHITE);
        btnUpdateNow.setTextSize(14.5f);
        btnUpdateNow.setTypeface(null, Typeface.BOLD);
        btnUpdateNow.setGravity(Gravity.CENTER);
        btnUpdateNow.setPadding((int) (12 * d), (int) (13 * d), (int) (12 * d), (int) (13 * d));
        GradientDrawable updateBg = new GradientDrawable();
        updateBg.setCornerRadius(14 * d);
        updateBg.setColor(Color.parseColor("#059669"));
        btnUpdateNow.setBackground(updateBg);
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        upLp.setMarginEnd((int) (8 * d));
        btnUpdateNow.setLayoutParams(upLp);
        btnUpdateNow.setOnClickListener(v -> {
            dialog.dismiss();
            if (downloadLink != null && downloadLink.startsWith("http")) {
                try {
                    activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(downloadLink)));
                } catch (Exception ignored) {}
            }
        });
        btnRow.addView(btnUpdateNow);

        // Secondary Button: Remind Me Later (15 min snooze + alarm notification)
        TextView btnRemindLater = new TextView(activity);
        btnRemindLater.setText("تذكيري لاحقاً");
        btnRemindLater.setTextColor(Color.parseColor("#B8CEC6"));
        btnRemindLater.setTextSize(13.5f);
        btnRemindLater.setTypeface(null, Typeface.BOLD);
        btnRemindLater.setGravity(Gravity.CENTER);
        btnRemindLater.setPadding((int) (10 * d), (int) (13 * d), (int) (10 * d), (int) (13 * d));
        GradientDrawable laterBg = new GradientDrawable();
        laterBg.setCornerRadius(14 * d);
        laterBg.setColor(Color.parseColor("#172A23"));
        laterBg.setStroke((int) (1f * d), Color.parseColor("#2B4A3E"));
        btnRemindLater.setBackground(laterBg);
        LinearLayout.LayoutParams laterLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnRemindLater.setLayoutParams(laterLp);
        btnRemindLater.setOnClickListener(v -> {
            dialog.dismiss();
            schedule15MinUpdateReminder(activity, appCtx, cfg, verName, msg);
            Toast.makeText(activity, "سيتم تذكيرك بالتحديث بعد ١٥ دقيقة ⏱️", Toast.LENGTH_SHORT).show();
        });
        btnRow.addView(btnRemindLater);

        card.addView(btnRow);

        // Subtle note
        TextView tvNote = new TextView(activity);
        tvNote.setText("سيختفي هذا التنبيه تلقائياً بمجرد تثبيت التحديث الجديد");
        tvNote.setTextColor(Color.parseColor("#6E8B81"));
        tvNote.setTextSize(11f);
        tvNote.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = (int) (12 * d);
        tvNote.setLayoutParams(noteLp);
        card.addView(tvNote);

        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            int widthPx = (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.90f);
            dialog.getWindow().setLayout(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        activeUpdateDialogRef = new WeakReference<>(dialog);
        dialog.show();
    }

    private static void schedule15MinUpdateReminder(Activity activity, Context appCtx, AppConfig cfg, String verName, String msg) {
        // 1. Schedule real Android system notification in 15 minutes via AlarmManager
        try {
            NotificationScheduler.initChannels(appCtx);
            AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                Intent i = new Intent(appCtx, MidrarAlarmReceiver.class);
                i.putExtra(MidrarAlarmReceiver.EXTRA_CHANNEL_ID, NotificationScheduler.CHANNEL_BLESSED_ID);
                i.putExtra(MidrarAlarmReceiver.EXTRA_TITLE, "🚀 تذكير: تحديث جديد لتطبيق مِدْرَار (" + verName + ")");
                i.putExtra(MidrarAlarmReceiver.EXTRA_MESSAGE, msg);
                i.putExtra(MidrarAlarmReceiver.EXTRA_NOTIFICATION_ID, NOTIF_UPDATE_ID);
                PendingIntent pi = PendingIntent.getBroadcast(
                        appCtx, RC_UPDATE_SNOOZE, i,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                long triggerAt = System.currentTimeMillis() + SNOOZE_INTERVAL_MS;
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Exception ignored) {}

        // 2. Also schedule an in-app popup in 15 minutes if the user stays inside Midrar
        if (pendingInAppSnoozeRunnable != null) {
            mainHandler.removeCallbacks(pendingInAppSnoozeRunnable);
        }
        final WeakReference<Activity> actRef = new WeakReference<>(activity);
        pendingInAppSnoozeRunnable = () -> {
            Activity act = actRef.get();
            if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                int currentInstalled = getInstalledVersionCode(appCtx);
                if (cfg.latest_version_code > currentInstalled) {
                    showStyledUpdateDialog(act, appCtx, cfg);
                }
            }
        };
        mainHandler.postDelayed(pendingInAppSnoozeRunnable, SNOOZE_INTERVAL_MS);
    }

    private static void cancelUpdateReminders(Context appCtx) {
        if (pendingInAppSnoozeRunnable != null) {
            mainHandler.removeCallbacks(pendingInAppSnoozeRunnable);
            pendingInAppSnoozeRunnable = null;
        }
        try {
            AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                Intent i = new Intent(appCtx, MidrarAlarmReceiver.class);
                PendingIntent pi = PendingIntent.getBroadcast(
                        appCtx, RC_UPDATE_SNOOZE, i,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                am.cancel(pi);
            }
            NotificationManagerCompat.from(appCtx).cancel(NOTIF_UPDATE_ID);
        } catch (Exception ignored) {}
    }

    private static void postSystemNotification(Context context, int id, String title, String body) {
        try {
            NotificationScheduler.initChannels(context);
            Intent openIntent = new Intent(context, MainActivity.class);
            openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context, id, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            NotificationCompat.Builder b = new NotificationCompat.Builder(context, NotificationScheduler.CHANNEL_BLESSED_ID)
                    .setSmallIcon(R.drawable.ic_widget_tree)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pi);

            NotificationManagerCompat.from(context).notify(id, b.build());
        } catch (SecurityException ignored) {}
    }

    private static int getInstalledVersionCode(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                return (int) pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Exception e) {
            return 1;
        }
    }

    private static AppConfig fetchConfigSync() throws Exception {
        URL url = new URL(LeaderboardManager.SUPABASE_URL.trim() + "/rest/v1/app_config?id=eq.1&limit=1");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(6000);
        conn.setRequestMethod("GET");
        String key = LeaderboardManager.SUPABASE_ANON_KEY.trim();
        conn.setRequestProperty("apikey", key);
        if (key.startsWith("eyJ")) {
            conn.setRequestProperty("Authorization", "Bearer " + key);
        }
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            conn.disconnect();
            return null;
        }
        StringBuilder sb = new StringBuilder();
        try (InputStream is = conn.getInputStream();
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        conn.disconnect();
        Type listType = new TypeToken<List<AppConfig>>() {}.getType();
        List<AppConfig> list = gson.fromJson(sb.toString(), listType);
        return (list != null && !list.isEmpty()) ? list.get(0) : null;
    }

    public static String getCachedDownloadUrl(Context context) {
        if (context == null) return "";
        SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String url = sp.getString(KEY_CACHED_DOWNLOAD_URL, "https://github.com/khaleedqw999-beep/midrar-app/releases/download/3.6/Midrar.apk");
        return url != null ? url.trim() : "";
    }
}
