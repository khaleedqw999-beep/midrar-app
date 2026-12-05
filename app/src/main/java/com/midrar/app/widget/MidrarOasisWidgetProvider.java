package com.midrar.app.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;
import com.midrar.app.R;
import com.midrar.app.audio.BackgroundVoiceDhikrService;
import com.midrar.app.audio.NativeHaptics;
import com.midrar.app.data.AppState;
import com.midrar.app.data.StorageManager;
import com.midrar.app.sync.LeaderboardManager;
import com.midrar.app.ui.MainActivity;

public class MidrarOasisWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_QUICK_DHIKR = "com.midrar.app.widget.ACTION_QUICK_DHIKR";
    public static final String ACTION_NEXT_DHIKR = "com.midrar.app.widget.ACTION_NEXT_DHIKR";
    public static final String ACTION_TOGGLE_BG_VOICE = "com.midrar.app.widget.ACTION_TOGGLE_BG_VOICE";

    private static final String PREFS_WIDGET = "midrar_widget_prefs";
    private static final String KEY_DHIKR_IDX = "widget_dhikr_idx";

    private static final String[] WIDGET_DHIKRS = {
            "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ وَأَتُوبُ إِلَيْهِ",
            "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
            "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ ﷺ",
            "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ الْعَلِيِّ الْعَظِيمِ",
            "لَا إِلَهَ إِلَّا أَنْتَ سُبْحَانَكَ إِنِّي كُنْتُ مِنَ الظَّالِمِينَ",
            "سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ"
    };

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent == null || intent.getAction() == null) return;

        if (ACTION_QUICK_DHIKR.equals(intent.getAction())) {
            StorageManager sm = StorageManager.getInstance(context);
            AppState prev = sm.getState();
            int beforeCount = prev != null ? prev.todayCount : 0;
            boolean counted = sm.performIstighfar(System.currentTimeMillis(), false);
            if (counted) {
                sm.saveStateSync();
                AppState cur = sm.getState();
                if (cur != null && cur.settings != null && cur.settings.hapticsEnabled) {
                    NativeHaptics h = NativeHaptics.getInstance(context);
                    if (cur.dailyGoal > 0 && beforeCount < cur.dailyGoal && cur.todayCount >= cur.dailyGoal) {
                        h.goalCompletedPattern();
                    } else if (cur.todayCount % 100 == 0) {
                        h.hundredMilestonePattern();
                    } else {
                        h.lightTap();
                    }
                }
                LeaderboardManager.syncUserScoreQuietly(context, sm.getState());
            }
            updateAllWidgets(context);
        } else if (ACTION_NEXT_DHIKR.equals(intent.getAction())) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE);
            int idx = (prefs.getInt(KEY_DHIKR_IDX, 0) + 1) % WIDGET_DHIKRS.length;
            prefs.edit().putInt(KEY_DHIKR_IDX, idx).apply();
            updateAllWidgets(context);
        } else if (ACTION_TOGGLE_BG_VOICE.equals(intent.getAction())) {
            if (BackgroundVoiceDhikrService.isRunning()) {
                BackgroundVoiceDhikrService.stopService(context);
            } else {
                Intent bridge = new Intent(context, com.midrar.app.ui.VoiceToggleBridgeActivity.class);
                bridge.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(bridge);
            }
            updateAllWidgets(context);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAllWidgets(Context context) {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        int[] appWidgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, MidrarOasisWidgetProvider.class));
        for (int id : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, id);
        }
    }

    private static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();
        if (state == null) return;

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_midrar_oasis);

        SharedPreferences prefs = context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE);
        int idx = prefs.getInt(KEY_DHIKR_IDX, 0) % WIDGET_DHIKRS.length;
        views.setTextViewText(R.id.tv_widget_dhikr_text, WIDGET_DHIKRS[idx]);

        boolean isWilted = sm.isWilted();
        boolean isGoalMet = state.todayCount >= state.dailyGoal;
        boolean isFemale = "female".equals(state.userGender);

        if (isWilted) {
            views.setTextViewText(R.id.tv_widget_status, isFemale ? "واحتكِ تشتاق للغيث 🍂" : "واحتك تشتاق للغيث 🍂");
            views.setImageViewResource(R.id.iv_widget_icon, R.drawable.ic_widget_wilted);
        } else if (isGoalMet) {
            views.setTextViewText(R.id.tv_widget_status, isFemale ? "أتممتِ ورد اليوم 🌸" : "أتممت ورد اليوم ✨");
            views.setImageViewResource(R.id.iv_widget_icon, R.drawable.ic_widget_bloom);
        } else {
            int remaining = state.dailyGoal - state.todayCount;
            views.setTextViewText(R.id.tv_widget_status, "مِدْرَار • متبقي " + remaining);
            views.setImageViewResource(R.id.iv_widget_icon, R.drawable.ic_widget_tree);
        }

        views.setTextViewText(R.id.tv_widget_streak, "🔥 " + state.currentStreak);
        views.setTextViewText(R.id.tv_widget_progress, state.todayCount + " / " + state.dailyGoal);
        views.setTextViewText(R.id.tv_widget_stage, StorageManager.getStageName(state.oasisStage));
        views.setTextViewText(R.id.btn_widget_quick_dhikr, isFemale ? "سبّحي +١ 💧" : "سبّح +١ 💧");

        int progressPercent = state.dailyGoal > 0 ? (int) ((state.todayCount / (float) state.dailyGoal) * 100) : 0;
        views.setProgressBar(R.id.pb_widget_progress, 100, Math.min(100, progressPercent), false);

        // Quick +1 Dhikr button directly from Home Screen
        Intent quickIntent = new Intent(context, MidrarOasisWidgetProvider.class);
        quickIntent.setAction(ACTION_QUICK_DHIKR);
        PendingIntent quickPi = PendingIntent.getBroadcast(
                context, 701, quickIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.btn_widget_quick_dhikr, quickPi);

        // Cycle Dhikr button directly from Home Screen
        Intent nextIntent = new Intent(context, MidrarOasisWidgetProvider.class);
        nextIntent.setAction(ACTION_NEXT_DHIKR);
        PendingIntent nextPi = PendingIntent.getBroadcast(
                context, 702, nextIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.btn_widget_next_dhikr, nextPi);

        // Background Voice Dhikr toggle button on Home Screen
        boolean bgRunning = BackgroundVoiceDhikrService.isRunning();
        views.setTextViewText(R.id.btn_widget_bg_voice, bgRunning ? "🟢 يستمع.." : "🎙️ بالخلفية");
        views.setInt(R.id.btn_widget_bg_voice, "setBackgroundResource",
                bgRunning ? R.drawable.bg_pill_emerald : R.drawable.bg_oasis_hud_pill);
        Intent bgVoiceIntent = new Intent(context, MidrarOasisWidgetProvider.class);
        bgVoiceIntent.setAction(ACTION_TOGGLE_BG_VOICE);
        PendingIntent bgVoicePi = PendingIntent.getBroadcast(
                context, 703, bgVoiceIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.btn_widget_bg_voice, bgVoicePi);

        // Tap anywhere else on widget opens MainActivity directly
        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(
                context, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, openPi);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }
}
