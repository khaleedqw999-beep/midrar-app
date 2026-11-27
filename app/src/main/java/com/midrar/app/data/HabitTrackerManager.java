package com.midrar.app.data;

import android.icu.util.IslamicCalendar;
import android.os.Build;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * HabitTrackerManager - Clean Worship & Daily Habit Tracking Engine («متابعة العبادات»).
 *
 * Weighted Daily Completion Score (100%):
 * - الصلوات الخمس: 50% (10% each)
 * - الأذكار (الصباح، المساء، النوم): 10%
 * - القرآن الكريم (الورد اليومي): 10%
 * - عبادات يومية (صلاة الضحى): 10%
 * - سنن رواتب ونوافل (7 عبادات): 10%
 * - الصيام: 10%
 */
public class HabitTrackerManager {

    public static final String[] PRAYERS = {"fajr", "dhuhr", "asr", "maghrib", "isha"};
    public static final String[] ADHKAR = {"adhkar_morning", "adhkar_evening", "adhkar_sleep"};
    public static final String[] QURAN = {"quran_daily"};
    public static final String[] DAILY_WORSHIP = {"duha"};
    public static final String[] SUNNAH = {
            "sunnah_fajr", "sunnah_dhuhr_pre", "sunnah_dhuhr_post",
            "sunnah_maghrib", "sunnah_isha", "qiyam", "witr"
    };
    public static final String[] FASTING = {"fasting"};

    public static final class DaySlot {
        public final String dateKey;
        public final String shortArabicDay;
        public final String fullArabicDay;
        public final int dayOfMonth;
        public final boolean isToday;
        public final int scorePct;

        public DaySlot(String dateKey, String shortArabicDay, String fullArabicDay,
                       int dayOfMonth, boolean isToday, int scorePct) {
            this.dateKey = dateKey;
            this.shortArabicDay = shortArabicDay;
            this.fullArabicDay = fullArabicDay;
            this.dayOfMonth = dayOfMonth;
            this.isToday = isToday;
            this.scorePct = scorePct;
        }
    }

    public static String getTodayKey() {
        return formatDateKey(Calendar.getInstance());
    }

    public static String formatDateKey(Calendar cal) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    public static boolean isDone(AppState state, String dateKey, String habitKey) {
        if (state == null || state.dailyHabitsLog == null) return false;
        Map<String, Boolean> dayMap = state.dailyHabitsLog.get(dateKey);
        return dayMap != null && Boolean.TRUE.equals(dayMap.get(habitKey));
    }

    public static boolean toggle(AppState state, String dateKey, String habitKey) {
        if (state == null) return false;
        if (state.dailyHabitsLog == null) {
            state.dailyHabitsLog = new HashMap<>();
        }
        Map<String, Boolean> dayMap = state.dailyHabitsLog.get(dateKey);
        if (dayMap == null) {
            dayMap = new HashMap<>();
            state.dailyHabitsLog.put(dateKey, dayMap);
        }
        boolean next = !Boolean.TRUE.equals(dayMap.get(habitKey));
        dayMap.put(habitKey, next);
        return next;
    }

    public static void setDone(AppState state, String dateKey, String habitKey, boolean done) {
        if (state == null) return;
        if (state.dailyHabitsLog == null) {
            state.dailyHabitsLog = new HashMap<>();
        }
        Map<String, Boolean> dayMap = state.dailyHabitsLog.get(dateKey);
        if (dayMap == null) {
            dayMap = new HashMap<>();
            state.dailyHabitsLog.put(dateKey, dayMap);
        }
        dayMap.put(habitKey, done);
    }

    public static int countDone(AppState state, String dateKey, String[] keys) {
        int c = 0;
        for (String k : keys) {
            if (isDone(state, dateKey, k)) c++;
        }
        return c;
    }

    public static int computeDailyScorePercent(AppState state, String dateKey) {
        double score = 0.0;
        score += (countDone(state, dateKey, PRAYERS) / (double) PRAYERS.length) * 50.0;
        score += (countDone(state, dateKey, ADHKAR) / (double) ADHKAR.length) * 15.0;
        score += (countDone(state, dateKey, QURAN) / (double) QURAN.length) * 15.0;
        score += (countDone(state, dateKey, DAILY_WORSHIP) / (double) DAILY_WORSHIP.length) * 10.0;
        score += (countDone(state, dateKey, SUNNAH) / (double) SUNNAH.length) * 10.0;
        return Math.min(100, Math.max(0, (int) Math.round(score)));
    }

    public static List<DaySlot> buildCurrentWeek(AppState state) {
        List<DaySlot> slots = new ArrayList<>();
        Calendar now = Calendar.getInstance();
        String todayKey = formatDateKey(now);

        Calendar start = (Calendar) now.clone();
        // Start from Monday (like the reference UI: إثنين .. أحد)
        int dow = start.get(Calendar.DAY_OF_WEEK);
        int offsetFromMonday = (dow == Calendar.SUNDAY) ? 6 : (dow - Calendar.MONDAY);
        start.add(Calendar.DAY_OF_MONTH, -offsetFromMonday);

        String[] shortDays = {"إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت", "أحد"};
        String[] fullDays = {"الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد"};

        for (int i = 0; i < 7; i++) {
            String key = formatDateKey(start);
            int pct = computeDailyScorePercent(state, key);
            slots.add(new DaySlot(
                    key,
                    shortDays[i],
                    fullDays[i],
                    start.get(Calendar.DAY_OF_MONTH),
                    key.equals(todayKey),
                    pct
            ));
            start.add(Calendar.DAY_OF_MONTH, 1);
        }
        return slots;
    }

    public static String getArabicDayNameForKey(String dateKey) {
        try {
            Calendar cal = Calendar.getInstance();
            cal.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey));
            switch (cal.get(Calendar.DAY_OF_WEEK)) {
                case Calendar.SATURDAY: return "السبت";
                case Calendar.SUNDAY: return "الأحد";
                case Calendar.MONDAY: return "الإثنين";
                case Calendar.TUESDAY: return "الثلاثاء";
                case Calendar.WEDNESDAY: return "الأربعاء";
                case Calendar.THURSDAY: return "الخميس";
                case Calendar.FRIDAY: return "الجمعة";
                default: return "اليوم";
            }
        } catch (Exception e) {
            return "اليوم";
        }
    }

    public static String getHijriDateString(String dateKey) {
        try {
            Calendar greg = Calendar.getInstance();
            greg.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                IslamicCalendar hijri = new IslamicCalendar();
                hijri.setTimeInMillis(greg.getTimeInMillis());
                int y = hijri.get(IslamicCalendar.YEAR);
                int m = hijri.get(IslamicCalendar.MONTH) + 1;
                int d = hijri.get(IslamicCalendar.DAY_OF_MONTH);
                return String.format(Locale.US, "%04d-%02d-%02d", y, m, d);
            }
        } catch (Exception ignored) {}
        return "";
    }

    public static String getFastingBadge(String dateKey) {
        try {
            Calendar greg = Calendar.getInstance();
            greg.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                IslamicCalendar hijri = new IslamicCalendar();
                hijri.setTimeInMillis(greg.getTimeInMillis());
                int hDay = hijri.get(IslamicCalendar.DAY_OF_MONTH);
                if (hDay >= 13 && hDay <= 15) {
                    return "الأيام البيض";
                }
            }
            int dow = greg.get(Calendar.DAY_OF_WEEK);
            if (dow == Calendar.MONDAY || dow == Calendar.THURSDAY) {
                return "سنة الإثنين والخميس";
            }
        } catch (Exception ignored) {}
        return "صيام التطوع";
    }
}
