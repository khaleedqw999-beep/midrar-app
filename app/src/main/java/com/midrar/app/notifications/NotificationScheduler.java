package com.midrar.app.notifications;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import com.midrar.app.R;
import com.midrar.app.data.AppState;
import com.midrar.app.data.PrayerTimeCalculator;
import com.midrar.app.data.StorageManager;
import java.util.Calendar;

/**
 * NotificationScheduler - Personalized Spiritual Reminder Engine.
 *
 * Schedules touching, name- and gender-personalized Arabic notifications:
 * 1. After all 5 daily prayers (Fajr, Dhuhr, Asr, Maghrib, Isha)
 * 2. Morning Adhkar (07:30)
 * 3. Every 2 hours during waking hours (09:00, 11:00, 13:00, 15:00, 17:00, 19:00, 21:00)
 * 4. Gentle wilting & Suhoor reminders
 */
public class NotificationScheduler {
    public static final String CHANNEL_WILT_ID = "midrar_wilt_alerts";
    public static final String CHANNEL_STREAK_ID = "midrar_streak_guard";
    public static final String CHANNEL_BLESSED_ID = "midrar_blessed_times";

    private static final int RC_WILT_18H = 1018;
    private static final int RC_WILT_36H = 1036;
    private static final int RC_WILT_48H = 1048;
    private static final int RC_WILT_72H = 1072;
    private static final int RC_WILT_7D  = 1007;
    private static final int RC_STREAK   = 2000;
    private static final int RC_SUHOOR   = 3000;
    private static final int RC_MORNING  = 3100;

    // 5 Post-Prayer Request Codes
    private static final int[] RC_PRAYERS = {3201, 3202, 3203, 3204, 3205};
    private static final int[][] PRAYER_TIMES = {
            {5, 15},  // بعد الفجر
            {12, 45}, // بعد الظهر
            {16, 5},  // بعد العصر
            {18, 30}, // بعد المغرب
            {20, 5}   // بعد العشاء
    };

    // Every-2-Hours Waking Slots (09:00 .. 21:00)
    private static final int[] RC_BIHOURLY = {3301, 3302, 3303, 3304, 3305, 3306, 3307};
    private static final int[] BIHOURLY_HOURS = {9, 11, 13, 15, 17, 19, 21};

    private static final int RC_HABIT_DUHA  = 3401;
    private static final int RC_HABIT_NIGHT = 3402;
    private static final int RC_HABIT_FAST  = 3403;
    private static final int RC_QURAN_WIRD  = 3450;
    private static final int RC_TEST = 9999;

    public static void initChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            NotificationChannel chWilt = new NotificationChannel(
                    CHANNEL_WILT_ID,
                    context.getString(R.string.channel_wilt_name),
                    NotificationManager.IMPORTANCE_HIGH
            );
            chWilt.setDescription(context.getString(R.string.channel_wilt_desc));
            chWilt.enableVibration(true);
            nm.createNotificationChannel(chWilt);

            NotificationChannel chStreak = new NotificationChannel(
                    CHANNEL_STREAK_ID,
                    context.getString(R.string.channel_streak_name),
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            chStreak.setDescription(context.getString(R.string.channel_streak_desc));
            nm.createNotificationChannel(chStreak);

            NotificationChannel chBlessed = new NotificationChannel(
                    CHANNEL_BLESSED_ID,
                    context.getString(R.string.channel_blessed_name),
                    NotificationManager.IMPORTANCE_HIGH
            );
            chBlessed.setDescription(context.getString(R.string.channel_blessed_desc));
            nm.createNotificationChannel(chBlessed);
        }
    }

    public static void rescheduleAll(Context context) {
        initChannels(context);
        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();
        if (state == null) return;

        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        if (!state.settings.smartReminders) {
            cancelAll(context, am);
            return;
        }

        boolean isFemale = "female".equals(state.userGender);
        String name = (state.userName != null && !state.userName.trim().isEmpty())
                ? state.userName.trim().split("\\s+")[0] : "";
        String yaName = name.isEmpty() ? "" : ("يا " + name + "، ");

        long now = System.currentTimeMillis();
        long lastTap = state.lastTapTimestamp > 0 ? state.lastTapTimestamp : now;

        // 1. Morning Adhkar (07:30)
        String morningTitle = isFemale ? "صباح النور والسكينة 🌸" : "صباح الخير والبركة ☀️";
        String morningMsg = isFemale
                ? yaName + "ابدئي يومكِ بالاستغفار وأذكار الصباح ليبارك الله في رزقكِ ووقتكِ وقلبكِ 🌿"
                : yaName + "ابدأ يومك بالاستغفار وأذكار الصباح ليبارك الله في رزقك ووقتك وقلبك 🌿";
        scheduleDailyTime(context, am, 7, 30, RC_MORNING, CHANNEL_BLESSED_ID, morningTitle, morningMsg, now);

        // 2. After Every Prayer (5 Daily Post-Prayer Touching Reminders)
        String[] prayerTitles = {
                "أذكار بعد صلاة الفجر 🌅",
                "سكينة بعد صلاة الظهر ☀️",
                "نفحة ذكر بعد العصر 🌤️",
                "طمأنينة بعد المغرب 🌇",
                "ختام يومك بعد العشاء 🌙"
        };
        String[] prayerMsgsMale = {
                yaName + "بعد الفجر تُقسَّم الأرزاق.. استغفر ربك الآن واسقِ واحتك ببركة البكور 💧",
                yaName + "دقائق من الاستغفار بعد الظهر تُذهب تعب النهار وتشرح الصدر 🌿",
                yaName + "لا تنسَ أذكار المساء والاستغفار بعد العصر.. أبواب الخير مفتوحة ✨",
                yaName + "مع غروب الشمس ارفع قلبك بالاستغفار والتسبيح.. واحتك تنتظرك 🌧️",
                yaName + "اختم يومك بعد العشاء باستغفار يغسل الهموم وتنام به مطمئناً 🌙"
        };
        String[] prayerMsgsFemale = {
                yaName + "بعد الفجر تُقسَّم الأرزاق.. استغفري ربكِ الآن واسقي واحتكِ ببركة البكور 🌸",
                yaName + "دقائق من الاستغفار بعد الظهر تُذهب تعب النهار وتشرح صدركِ 🌿",
                yaName + "لا تنسي أذكار المساء والاستغفار بعد العصر.. أبواب الخير مفتوحة لكِ ✨",
                yaName + "مع غروب الشمس ارفعي قلبكِ بالاستغفار والتسبيح.. واحتكِ تنتظركِ 🌧️",
                yaName + "اختمي يومكِ بعد العشاء باستغفار يغسل الهموم وتنامين به مطمئنةً 🌙"
        };
        String city = (state.settings != null && state.settings.userCity != null) ? state.settings.userCity : "عدن";
        PrayerTimeCalculator.DailyPrayers prayers = PrayerTimeCalculator.getActivePrayers(state.settings);
        int[] prayerMinsAfter = {
                prayers.fajrMin + 15,
                prayers.dhuhrMin + 15,
                prayers.asrMin + 15,
                prayers.maghribMin + 12,
                prayers.ishaMin + 15
        };
        for (int i = 0; i < RC_PRAYERS.length; i++) {
            int mins = ((prayerMinsAfter[i] % 1440) + 1440) % 1440;
            scheduleDailyTime(context, am, mins / 60, mins % 60,
                    RC_PRAYERS[i], CHANNEL_BLESSED_ID,
                    prayerTitles[i], isFemale ? prayerMsgsFemale[i] : prayerMsgsMale[i], now);
        }

        // 3. Every 2 Hours Touching Spiritual Reminders (09:00 .. 21:00)
        String[] biTitles = {
                "وقفة ذكر لطيفة 💧",
                "لا تغفل عن ذكر الله 🌿",
                "لحظة سكينة لقلبك ✨",
                "استغفر يفرج همّك 🌧️",
                "صلِّ على النبي ﷺ 💛",
                "غرسة جديدة في الجنة 🌱",
                "قبل أن ينتهي يومك 🌙"
        };
        String[] biMsgsMale = {
                yaName + "لو ضاقت بك الدنيا فمفتاح الفرج في لسانك: أستغفر الله العظيم وأتوب إليه 💧",
                yaName + "ثوانٍ معدودة تقول فيها «سبحان الله وبحمده» تُحط بها خطاياك ولو كانت مثل زبد البحر 🌿",
                yaName + "قلبك يحتاج راحة وسط زحمة اليوم.. خذ نفساً واستغفر الله عشر مرات ✨",
                yaName + "﴿فَقُلْتُ اسْتَغْفِرُوا رَبَّكُمْ إِنَّهُ كَانَ غَفَّارًا﴾ — استغفر الآن ولن يخيب رجاءك 🌧️",
                yaName + "أكثر من الصلاة على النبي ﷺ؛ بها يُكفى همّك ويُغفر ذنبك 💛",
                yaName + "كل «لا حول ولا قوة إلا بالله» كنز يُدّخر لك في الجنة.. اغرس كنزك الآن 🌱",
                yaName + "لا تنم قبل أن تسقي واحتك اليوم.. ولو بـ ٣٣ استغفارة تشفع لك 🌙"
        };
        String[] biMsgsFemale = {
                yaName + "لو ضاقت بكِ الدنيا فمفتاح الفرج في لسانكِ: أستغفر الله العظيم وأتوب إليه 🌸",
                yaName + "ثوانٍ معدودة تقولين فيها «سبحان الله وبحمده» تُحط بها خطاياكِ ولو كانت مثل زبد البحر 🌿",
                yaName + "قلبكِ يحتاج راحة وسط زحمة اليوم.. خذي نفساً واستغفري الله عشر مرات ✨",
                yaName + "﴿فَقُلْتُ اسْتَغْفِرُوا رَبَّكُمْ إِنَّهُ كَانَ غَفَّارًا﴾ — استغفري الآن ولن يخيب رجاؤكِ 🌧️",
                yaName + "أكثري من الصلاة على النبي ﷺ؛ بها يُكفى همّكِ ويُغفر ذنبكِ 💛",
                yaName + "كل «لا حول ولا قوة إلا بالله» كنز يُدّخر لكِ في الجنة.. اغرسي كنزكِ الآن 🌱",
                yaName + "لا تنامي قبل أن تسقي واحتكِ اليوم.. ولو بـ ٣٣ استغفارة تشفع لكِ 🌙"
        };
        for (int i = 0; i < RC_BIHOURLY.length; i++) {
            scheduleDailyTime(context, am, BIHOURLY_HOURS[i], 0,
                    RC_BIHOURLY[i], CHANNEL_STREAK_ID,
                    biTitles[i], isFemale ? biMsgsFemale[i] : biMsgsMale[i], now);
        }

                // 3b. Worship & Habit Tracker Linked Reminders (Duha, Sleep Adhkar/Witr, Fasting)
        if (state.settings.habitRemindersEnabled) {
            int duhaMin = ((prayers.sunriseMin + 25) % 1440 + 1440) % 1440;
            scheduleDailyTime(context, am, duhaMin / 60, duhaMin % 60,
                    RC_HABIT_DUHA, CHANNEL_BLESSED_ID,
                    "وقت صلاة الضحى ☀️",
                    isFemale
                            ? yaName + "أشرقت الشمس وحان وقت صلاة الضحى (ركعتان صدقة عن كل مفصل) 🌿"
                            : yaName + "أشرقت الشمس وحان وقت صلاة الضحى (ركعتان صدقة عن كل مفصل) 🌿",
                    now);

            scheduleDailyTime(context, am, 22, 15,
                    RC_HABIT_NIGHT, CHANNEL_BLESSED_ID,
                    "أذكار النوم وصلاة الوتر 🌙",
                    isFemale
                            ? yaName + "لا تنسي أذكار النوم وركعة الوتر وسجّلي إنجازكِ اليومي في متابعة العبادات ✨"
                            : yaName + "لا تنسَ أذكار النوم وركعة الوتر وسجّل إنجازك اليومي في متابعة العبادات ✨",
                    now);

            scheduleDailyTime(context, am, 20, 30,
                    RC_HABIT_FAST, CHANNEL_STREAK_ID,
                    "متابعة عباداتك اليوم 🌿",
                    isFemale
                            ? yaName + "راجعي جدول عباداتكِ اليوم (الصلوات، القرآن، والسنن) قبل النوم لتكتمل حلقة إنجازكِ"
                            : yaName + "راجع جدول عباداتك اليوم (الصلوات، القرآن، والسنن) قبل النوم لتكتمل حلقة إنجازك",
                    now);
        }


        // 3c. Daily Quran Wird Custom Time Notification (V4.0)
        if (state.settings.quranWirdReminderEnabled) {
            int pages = Math.max(1, state.settings.quranDailyPages);
            int startP = Math.max(1, Math.min(604, state.settings.quranCurrentPage));
            int endP = Math.min(604, startP + pages - 1);
            String wirdMsg = isFemale
                    ? yaName + "ابدئي وردكِ اليومي من القرآن الكريم الآن (" + pages + " صفحات: من صفحة " + startP + " إلى " + endP + ") 📖🌿"
                    : yaName + "ابدأ وردك اليومي من القرآن الكريم الآن (" + pages + " صفحات: من صفحة " + startP + " إلى " + endP + ") 📖🌿";
            scheduleDailyTime(context, am,
                    state.settings.quranWirdHour,
                    state.settings.quranWirdMinute,
                    RC_QURAN_WIRD, CHANNEL_BLESSED_ID,
                    "حان وقت وردك اليومي من القرآن 📖",
                    wirdMsg, now);
        } else {
            cancelAlarm(context, am, RC_QURAN_WIRD);
        }

        // 4. Gentle Wilting Chain
        if (state.settings.notifyWilt) {
            scheduleWiltReminder(context, am, RC_WILT_18H, lastTap + 18L * 3600 * 1000,
                    isFemale ? "واحتكِ تنتظر الغيث 🌸" : "واحتك تنتظر الغيث 💧",
                    isFemale ? yaName + "دقيقة واحدة من الاستغفار تكفي لتبقي أرضكِ خضراء يانعة"
                             : yaName + "دقيقة واحدة من الاستغفار تكفي لتبقي أرضك خضراء يانعة");
            scheduleWiltReminder(context, am, RC_WILT_36H, lastTap + 36L * 3600 * 1000,
                    isFemale ? "واحتكِ تشتاق للغيث 🍂" : "واحتك تشتاق للغيث 🍂",
                    isFemale ? yaName + "مضى أكثر من يوم بدون غيث.. استغفري الآن لتحيي واحتكِ من جديد"
                             : yaName + "مضى أكثر من يوم بدون غيث.. استغفر الآن لتحيي واحتك من جديد");
        }

        // 5. Blessed Suhoor (04:00)
        if (state.settings.notifyBlessed) {
            scheduleDailyTime(context, am, 4, 0, RC_SUHOOR, CHANNEL_BLESSED_ID,
                    "وَبِالْأَسْحَارِ هُمْ يَسْتَغْفِرُونَ 🌙",
                    isFemale ? yaName + "وقت التنزل الإلهي وساعة الإجابة.. استغفري وادعي ربكِ بيقين"
                             : yaName + "وقت التنزل الإلهي وساعة الإجابة.. استغفر وادعُ ربك بيقين", now);
        }
    }

    private static void cancelAll(Context context, AlarmManager am) {
        cancelAlarm(context, am, RC_WILT_18H);
        cancelAlarm(context, am, RC_WILT_36H);
        cancelAlarm(context, am, RC_WILT_48H);
        cancelAlarm(context, am, RC_WILT_72H);
        cancelAlarm(context, am, RC_WILT_7D);
        cancelAlarm(context, am, RC_STREAK);
        cancelAlarm(context, am, RC_SUHOOR);
        cancelAlarm(context, am, RC_MORNING);
        cancelAlarm(context, am, RC_HABIT_DUHA);
        cancelAlarm(context, am, RC_HABIT_NIGHT);
        cancelAlarm(context, am, RC_HABIT_FAST);
        cancelAlarm(context, am, RC_QURAN_WIRD);
        for (int rc : RC_PRAYERS) cancelAlarm(context, am, rc);
        for (int rc : RC_BIHOURLY) cancelAlarm(context, am, rc);
    }

    private static void scheduleDailyTime(Context context, AlarmManager am, int hour, int minute,
                                          int rc, String channelId, String title, String msg, long now) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= now + 15000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        scheduleExactAlarm(context, am, cal.getTimeInMillis(), rc, channelId, title, msg);
    }

    private static void scheduleWiltReminder(Context context, AlarmManager am, int rc, long targetTime, String title, String msg) {
        long adjustedTime = adjustForQuietHours(targetTime);
        if (adjustedTime > System.currentTimeMillis()) {
            scheduleExactAlarm(context, am, adjustedTime, rc, CHANNEL_WILT_ID, title, msg);
        }
    }

    private static long adjustForQuietHours(long triggerTime) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(triggerTime);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (hour >= 23 || hour < 6) {
            if (hour >= 23) cal.add(Calendar.DAY_OF_YEAR, 1);
            cal.set(Calendar.HOUR_OF_DAY, 7);
            cal.set(Calendar.MINUTE, 30);
            cal.set(Calendar.SECOND, 0);
            return cal.getTimeInMillis();
        }
        return triggerTime;
    }

    public static void scheduleExactAlarm(Context context, AlarmManager am, long triggerAtMillis, int rc, String channelId, String title, String msg) {
        Intent intent = new Intent(context, MidrarAlarmReceiver.class);
        intent.putExtra(MidrarAlarmReceiver.EXTRA_CHANNEL_ID, channelId);
        intent.putExtra(MidrarAlarmReceiver.EXTRA_TITLE, title);
        intent.putExtra(MidrarAlarmReceiver.EXTRA_MESSAGE, msg);
        intent.putExtra(MidrarAlarmReceiver.EXTRA_NOTIFICATION_ID, rc);

        PendingIntent pi = PendingIntent.getBroadcast(
                context, rc, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
            }
        } catch (SecurityException se) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        }
    }

    public static void cancelAlarm(Context context, AlarmManager am, int rc) {
        Intent intent = new Intent(context, MidrarAlarmReceiver.class);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, rc, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
    }

    public static void testNotificationIn5Seconds(Context context) {
        initChannels(context);
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long trigger = System.currentTimeMillis() + 5000;
        scheduleExactAlarm(context, am, trigger, RC_TEST, CHANNEL_WILT_ID,
                "تجربة تنبيه مدرار ✨",
                "نظام التنبيهات يعمل بامتياز.. واحتك تشتاق لغيث استغفارك!");
    }
}
