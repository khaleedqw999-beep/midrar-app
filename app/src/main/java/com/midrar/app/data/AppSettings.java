package com.midrar.app.data;

public class AppSettings {
    public boolean soundEnabled = true;
    public boolean rainAmbienceEnabled = true;
    public boolean hapticsEnabled = true;
    public boolean volumeButtonMode = false;
    public boolean autoVolumeInEyesFree = true;
    public String skyMode = "auto"; // auto, dawn, day, sunset, night

    // App Theme & User-Selectable Color Identity
    public String themeMode = "light"; // light (نهاري أبيض), dark (ليلي), auto (تلقائي)
    public String accentTheme = "auto"; // auto (زيتوني للذكر / وردي للأنثى), olive, blue, rose, sand
    public boolean gyroParallaxEnabled = true;
    public int rainVisualLevel = 2; // 1=هادئ, 2=متوسط, 3=مدرار
    public boolean voiceDhikrAutoStart = false;
    public boolean reactiveDhikrEffects = true;
    public String userCity = "لحج";

    // Auto GPS + Live Online Prayer Times Cache (V4.4)
    public boolean autoLocationPrayerTimes = true;
    public double userLat = 0.0;
    public double userLon = 0.0;
    public String detectedLocationName = "";
    public String cachedPrayerDate = "";
    public int cachedFajrMin = -1;
    public int cachedSunriseMin = -1;
    public int cachedDhuhrMin = -1;
    public int cachedAsrMin = -1;
    public int cachedMaghribMin = -1;
    public int cachedIshaMin = -1;
    public boolean hasPromptedLocation = false;

    // Daily Quran Wird & Mushaf Settings (V4.0)
    public int quranDailyPages = 4;
    public int quranCurrentPage = 1;
    public int quranPagesReadToday = 0;
    public String quranLastReadDate = "";
    public boolean quranWirdReminderEnabled = true;
    public int quranWirdHour = 21;
    public int quranWirdMinute = 0;
    public float quranFontSizeSp = 22f;

    public int quietHoursStart = 23;
    public int quietHoursEnd = 6;
    public boolean smartReminders = true;
    public boolean habitRemindersEnabled = true;
    public boolean notifyWilt = true;
    public boolean notifyStreak = true;
    public boolean notifyBlessed = true;
    public boolean hasSeenDedication = false;
    public boolean hasPromptedNotifications = false;

    public AppSettings() {}
}
