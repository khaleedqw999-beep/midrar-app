package com.midrar.app.data;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;
import com.midrar.app.notifications.NotificationScheduler;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * PrayerTimeCalculator V4.4 - Automatic GPS + Live Online Prayer Times (Aladhan API)
 * with reverse geocoding (e.g. لحج, عدن, صنعاء, الرياض) and seamless offline astronomical fallback.
 */
public final class PrayerTimeCalculator {

    public static final class CityCoords {
        public final String arabicName;
        public final double lat;
        public final double lon;
        public final double tzHours;

        public CityCoords(String arabicName, double lat, double lon, double tzHours) {
            this.arabicName = arabicName;
            this.lat = lat;
            this.lon = lon;
            this.tzHours = tzHours;
        }
    }

    public static final class DailyPrayers {
        public final int fajrMin;
        public final int sunriseMin;
        public final int dhuhrMin;
        public final int asrMin;
        public final int maghribMin;
        public final int ishaMin;

        public DailyPrayers(int fajrMin, int sunriseMin, int dhuhrMin, int asrMin, int maghribMin, int ishaMin) {
            this.fajrMin = fajrMin;
            this.sunriseMin = sunriseMin;
            this.dhuhrMin = dhuhrMin;
            this.asrMin = asrMin;
            this.maghribMin = maghribMin;
            this.ishaMin = ishaMin;
        }
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final Map<String, CityCoords> CITIES = new LinkedHashMap<>();

    static {
        add("لحج", 13.0567, 44.8819, 3.0);
        add("عدن", 12.7855, 45.0187, 3.0);
        add("صنعاء", 15.3694, 44.1910, 3.0);
        add("تعز", 13.5789, 44.0219, 3.0);
        add("المكلا", 14.5425, 49.1242, 3.0);
        add("مكة المكرمة", 21.3891, 39.8579, 3.0);
        add("المدينة المنورة", 24.5247, 39.5692, 3.0);
        add("الرياض", 24.7136, 46.6753, 3.0);
        add("جدة", 21.4858, 39.1925, 3.0);
        add("القاهرة", 30.0444, 31.2357, 2.0);
        add("دبي", 25.2048, 55.2708, 4.0);
        add("الكويت", 29.3759, 47.9774, 3.0);
        add("الدوحة", 25.2854, 51.5310, 3.0);
        add("مسقط", 23.5880, 58.3829, 4.0);
        add("عمّان", 31.9454, 35.9284, 3.0);
        add("القدس", 31.7683, 35.2137, 2.0);
        add("بغداد", 33.3152, 44.3661, 3.0);
        add("الخرطوم", 15.5007, 32.5599, 2.0);
        add("الدار البيضاء", 33.5731, -7.5898, 1.0);
        add("الجزائر", 36.7538, 3.0588, 1.0);
        add("تونس", 36.8065, 10.1815, 1.0);
    }

    private static void add(String name, double lat, double lon, double tz) {
        CITIES.put(name, new CityCoords(name, lat, lon, tz));
    }

    public static String[] getCityNames() {
        return CITIES.keySet().toArray(new String[0]);
    }

    public static CityCoords getCity(String name) {
        if (name != null && CITIES.containsKey(name)) {
            return CITIES.get(name);
        }
        return CITIES.get("لحج");
    }

    /**
     * Returns today's best available prayer times:
     * 1) Live online Aladhan API cache for today's date (if fetched)
     * 2) Offline astronomical calculation for user's real GPS (lat, lon)
     * 3) Offline astronomical calculation for selected city
     */
    public static DailyPrayers getActivePrayers(AppSettings settings) {
        String todayKey = HabitTrackerManager.getTodayKey();
        if (settings != null && todayKey.equals(settings.cachedPrayerDate)
                && settings.cachedFajrMin >= 0 && settings.cachedIshaMin >= 0) {
            return new DailyPrayers(
                    settings.cachedFajrMin,
                    settings.cachedSunriseMin >= 0 ? settings.cachedSunriseMin : settings.cachedFajrMin + 75,
                    settings.cachedDhuhrMin,
                    settings.cachedAsrMin,
                    settings.cachedMaghribMin,
                    settings.cachedIshaMin
            );
        }
        if (settings != null && settings.autoLocationPrayerTimes
                && (Math.abs(settings.userLat) > 0.001 || Math.abs(settings.userLon) > 0.001)) {
            double tzHours = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3600000.0;
            return computeForCoordinates(settings.userLat, settings.userLon, tzHours);
        }
        String city = (settings != null && settings.userCity != null) ? settings.userCity : "لحج";
        return computeForToday(city);
    }

    public interface LocationSyncCallback {
        void onSynced(String locationLabel, boolean fromInternet);
    }

    /**
     * Fetches exact today's prayer times from Aladhan API for GPS (lat, lon),
     * resolves Arabic city/governorate name via Geocoder, caches locally, and reschedules notifications.
     */
    public static void fetchOnlineByLocation(Context context, double lat, double lon, LocationSyncCallback callback) {
        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            StorageManager sm = StorageManager.getInstance(appCtx);
            AppState state = sm.getState();
            if (state == null) return;
            if (state.settings == null) state.settings = new AppSettings();

            state.settings.autoLocationPrayerTimes = true;
            state.settings.userLat = lat;
            state.settings.userLon = lon;

            // 1. Reverse-geocode Arabic city/governorate name (e.g. لحج)
            String detectedName = resolveArabicLocationName(appCtx, lat, lon);
            if (detectedName != null && !detectedName.isEmpty()) {
                state.settings.detectedLocationName = detectedName;
                state.settings.userCity = detectedName;
            }

            // 2. Fetch live prayer times from Aladhan API (method=4: Umm Al-Qura, key-free)
            boolean onlineOk = false;
            HttpURLConnection conn = null;
            try {
                String dateStr = new SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Calendar.getInstance().getTime());
                String apiUrl = String.format(Locale.US,
                        "https://api.aladhan.com/v1/timings/%s?latitude=%.5f&longitude=%.5f&method=4",
                        dateStr, lat, lon);
                conn = (HttpURLConnection) new URL(apiUrl).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept", "application/json");

                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();

                    JSONObject root = new JSONObject(sb.toString());
                    JSONObject data = root.optJSONObject("data");
                    JSONObject timings = data != null ? data.optJSONObject("timings") : null;
                    if (timings != null) {
                        int fajr = parseHmToMin(timings.optString("Fajr", ""));
                        int sunrise = parseHmToMin(timings.optString("Sunrise", ""));
                        int dhuhr = parseHmToMin(timings.optString("Dhuhr", ""));
                        int asr = parseHmToMin(timings.optString("Asr", ""));
                        int maghrib = parseHmToMin(timings.optString("Maghrib", ""));
                        int isha = parseHmToMin(timings.optString("Isha", ""));
                        if (fajr >= 0 && dhuhr >= 0 && asr >= 0 && maghrib >= 0 && isha >= 0) {
                            state.settings.cachedPrayerDate = HabitTrackerManager.getTodayKey();
                            state.settings.cachedFajrMin = fajr;
                            state.settings.cachedSunriseMin = sunrise >= 0 ? sunrise : (fajr + 75);
                            state.settings.cachedDhuhrMin = dhuhr;
                            state.settings.cachedAsrMin = asr;
                            state.settings.cachedMaghribMin = maghrib;
                            state.settings.cachedIshaMin = isha;
                            onlineOk = true;
                        }
                    }
                }
            } catch (Exception ignored) {
                // Offline fallback automatically uses computeForCoordinates(lat, lon, tz)
            } finally {
                if (conn != null) conn.disconnect();
            }

            sm.saveStateSync();
            try {
                NotificationScheduler.rescheduleAll(appCtx);
            } catch (Exception ignored) {}

            final String label = (state.settings.detectedLocationName != null && !state.settings.detectedLocationName.isEmpty())
                    ? state.settings.detectedLocationName
                    : "موقعك الحالي";
            final boolean isOnline = onlineOk;
            if (callback != null) {
                MAIN_HANDLER.post(() -> callback.onSynced(label, isOnline));
            }
        });
    }

    private static String resolveArabicLocationName(Context ctx, double lat, double lon) {
        try {
            if (!Geocoder.isPresent()) return "";
            Geocoder geocoder = new Geocoder(ctx, new Locale("ar"));
            List<Address> list = geocoder.getFromLocation(lat, lon, 1);
            if (list != null && !list.isEmpty()) {
                Address a = list.get(0);
                String locality = a.getLocality();
                String subAdmin = a.getSubAdminArea();
                String admin = a.getAdminArea();
                if (locality != null && !locality.trim().isEmpty()) return locality.trim();
                if (subAdmin != null && !subAdmin.trim().isEmpty()) return subAdmin.trim();
                if (admin != null && !admin.trim().isEmpty()) return admin.trim();
            }
        } catch (Exception ignored) {}
        return "";
    }

    private static int parseHmToMin(String raw) {
        if (raw == null || raw.isEmpty()) return -1;
        // Aladhan returns strings like "04:49" or "04:49 (+03)"
        String clean = raw.trim().split("\\s+")[0];
        String[] parts = clean.split(":");
        if (parts.length < 2) return -1;
        try {
            int h = Integer.parseInt(parts[0].replaceAll("[^0-9]", ""));
            int m = Integer.parseInt(parts[1].replaceAll("[^0-9]", ""));
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }

    public static DailyPrayers computeForToday(String cityName) {
        CityCoords c = getCity(cityName);
        return computeForCoordinates(c.lat, c.lon, c.tzHours);
    }

    public static DailyPrayers computeForCoordinates(double lat, double lon, double tzHours) {
        Calendar cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);

        double jd = julianDate(year, month, day) - lon / (15.0 * 24.0);
        double d = jd - 2451545.0;

        double g = fixAngle(357.529 + 0.98560028 * d);
        double q = fixAngle(280.459 + 0.98564736 * d);
        double L = fixAngle(q + 1.915 * sinD(g) + 0.020 * sinD(2.0 * g));
        double e = 23.439 - 0.00000036 * d;
        double ra = Math.toDegrees(Math.atan2(cosD(e) * sinD(L), cosD(L))) / 15.0;
        ra = fixHour(ra);
        double decl = Math.toDegrees(Math.asin(sinD(e) * sinD(L)));
        double eqTime = (q / 15.0) - ra;

        double dhuhr = fixHour(12.0 + tzHours - (lon / 15.0) - eqTime);
        double sunriseAngle = 0.833;
        double sunriseDiff = hourAngle(lat, decl, -sunriseAngle);
        double sunrise = dhuhr - sunriseDiff;
        double maghrib = dhuhr + sunriseDiff;

        double fajr = dhuhr - hourAngle(lat, decl, -18.5);
        double isha = dhuhr + hourAngle(lat, decl, -17.5);
        double asrAngle = Math.toDegrees(Math.atan(1.0 / (1.0 + Math.tan(Math.toRadians(Math.abs(lat - decl))))));
        double asr = dhuhr + hourAngle(lat, decl, asrAngle);

        return new DailyPrayers(
                hoursToMin(fajr),
                hoursToMin(sunrise),
                hoursToMin(dhuhr),
                hoursToMin(asr),
                hoursToMin(maghrib),
                hoursToMin(isha)
        );
    }

    public static String formatTime12h(int totalMinutes) {
        int m = ((totalMinutes % 1440) + 1440) % 1440;
        int h24 = m / 60;
        int min = m % 60;
        int h12 = h24 % 12;
        if (h12 == 0) h12 = 12;
        return h12 + ":" + (min < 10 ? "0" + min : String.valueOf(min));
    }

    public static String formatMinutesArabic(int totalMinutes) {
        int m = ((totalMinutes % 1440) + 1440) % 1440;
        int h24 = m / 60;
        int min = m % 60;
        String suffix = (h24 < 12) ? "ص" : "م";
        int h12 = h24 % 12;
        if (h12 == 0) h12 = 12;
        String raw = h12 + ":" + (min < 10 ? "0" + min : String.valueOf(min)) + " " + suffix;
        StringBuilder sb = new StringBuilder();
        for (char ch : raw.toCharArray()) {
            if (ch >= '0' && ch <= '9') sb.append((char) (ch - '0' + '٠'));
            else sb.append(ch);
        }
        return sb.toString();
    }

    private static int hoursToMin(double h) {
        int mins = (int) Math.round(fixHour(h) * 60.0);
        return ((mins % 1440) + 1440) % 1440;
    }

    private static double hourAngle(double lat, double decl, double elevationDeg) {
        double cosH = (sinD(elevationDeg) - sinD(lat) * sinD(decl)) / (cosD(lat) * cosD(decl));
        cosH = Math.max(-1.0, Math.min(1.0, cosH));
        return Math.toDegrees(Math.acos(cosH)) / 15.0;
    }

    private static double julianDate(int y, int m, int d) {
        if (m <= 2) { y -= 1; m += 12; }
        int A = y / 100;
        int B = 2 - A + (A / 4);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + B - 1524.5;
    }

    private static double sinD(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double cosD(double deg) { return Math.cos(Math.toRadians(deg)); }
    private static double fixAngle(double a) { a = a - 360.0 * Math.floor(a / 360.0); return a < 0 ? a + 360.0 : a; }
    private static double fixHour(double h) { h = h - 24.0 * Math.floor(h / 24.0); return h < 0 ? h + 24.0 : h; }
}
