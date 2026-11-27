package com.midrar.app.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * QuranRepository V4.2 - Instant 0ms Offline Mushaf (604 pages, 6,236 ayahs) + Full-Text Ayah Search.
 * Loads bundled `assets/quran_uthmani_full.json` once into RAM for zero-latency swiping & diacritic-insensitive Arabic verse search,
 * with automatic permanent disk-cache fallback if the bundled asset is absent.
 */
public class QuranRepository {

    public static class SurahMeta {
        public final int number;
        public final String name;
        public final int ayahCount;
        public final int startPage;
        public final boolean isMeccan;

        public SurahMeta(int number, String name, int ayahCount, int startPage, boolean isMeccan) {
            this.number = number;
            this.name = name;
            this.ayahCount = ayahCount;
            this.startPage = startPage;
            this.isMeccan = isMeccan;
        }
    }

    public static class AyahItem {
        public final int surahNumber;
        public final String surahName;
        public final int numberInSurah;
        public final String text;
        public final int juz;
        public final int page;
        public final String normalizedText;

        public AyahItem(int surahNumber, String surahName, int numberInSurah, String text, int juz, int page) {
            this.surahNumber = surahNumber;
            this.surahName = surahName;
            this.numberInSurah = numberInSurah;
            this.text = text;
            this.juz = juz;
            this.page = page;
            this.normalizedText = normalizeArabic(text);
        }
    }

    public static class PageContent {
        public final int pageNumber;
        public final int juzNumber;
        public final String primarySurahName;
        public final List<AyahItem> ayahs;
        public final boolean fromCache;

        public PageContent(int pageNumber, int juzNumber, String primarySurahName, List<AyahItem> ayahs, boolean fromCache) {
            this.pageNumber = pageNumber;
            this.juzNumber = juzNumber;
            this.primarySurahName = primarySurahName;
            this.ayahs = ayahs;
            this.fromCache = fromCache;
        }
    }

    public interface PageCallback {
        void onSuccess(PageContent content);
        void onError(String message);
    }

    public interface SearchCallback {
        void onResults(List<AyahItem> results);
    }

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static volatile boolean fullQuranLoaded = false;
    private static volatile boolean fullQuranAttempted = false;
    private static final Map<Integer, PageContent> PAGE_CACHE = new HashMap<>();
    private static final List<AyahItem> ALL_AYAHS = new ArrayList<>();
    private static final Object LOCK = new Object();

    public static final SurahMeta[] SURAHS = new SurahMeta[]{
        new SurahMeta(1, "الفاتحة", 7, 1, true),
        new SurahMeta(2, "البقرة", 286, 2, false),
        new SurahMeta(3, "آل عمران", 200, 50, false),
        new SurahMeta(4, "النساء", 176, 77, false),
        new SurahMeta(5, "المائدة", 120, 106, false),
        new SurahMeta(6, "الأنعام", 165, 128, true),
        new SurahMeta(7, "الأعراف", 206, 151, true),
        new SurahMeta(8, "الأنفال", 75, 177, false),
        new SurahMeta(9, "التوبة", 129, 187, false),
        new SurahMeta(10, "يونس", 109, 208, true),
        new SurahMeta(11, "هود", 123, 221, true),
        new SurahMeta(12, "يوسف", 111, 235, true),
        new SurahMeta(13, "الرعد", 43, 249, false),
        new SurahMeta(14, "إبراهيم", 52, 255, true),
        new SurahMeta(15, "الحجر", 99, 262, true),
        new SurahMeta(16, "النحل", 128, 267, true),
        new SurahMeta(17, "الإسراء", 111, 282, true),
        new SurahMeta(18, "الكهف", 110, 293, true),
        new SurahMeta(19, "مريم", 98, 305, true),
        new SurahMeta(20, "طه", 135, 312, true),
        new SurahMeta(21, "الأنبياء", 112, 322, true),
        new SurahMeta(22, "الحج", 78, 332, false),
        new SurahMeta(23, "المؤمنون", 118, 342, true),
        new SurahMeta(24, "النور", 64, 350, false),
        new SurahMeta(25, "الفرقان", 77, 359, true),
        new SurahMeta(26, "الشعراء", 227, 367, true),
        new SurahMeta(27, "النمل", 93, 377, true),
        new SurahMeta(28, "القصص", 88, 385, true),
        new SurahMeta(29, "العنكبوت", 69, 396, true),
        new SurahMeta(30, "الروم", 60, 404, true),
        new SurahMeta(31, "لقمان", 34, 411, true),
        new SurahMeta(32, "السجدة", 30, 415, true),
        new SurahMeta(33, "الأحزاب", 73, 418, false),
        new SurahMeta(34, "سبأ", 54, 428, true),
        new SurahMeta(35, "فاطر", 45, 434, true),
        new SurahMeta(36, "يس", 83, 440, true),
        new SurahMeta(37, "الصافات", 182, 446, true),
        new SurahMeta(38, "ص", 88, 453, true),
        new SurahMeta(39, "الزمر", 75, 458, true),
        new SurahMeta(40, "غافر", 85, 467, true),
        new SurahMeta(41, "فصلت", 54, 477, true),
        new SurahMeta(42, "الشورى", 53, 483, true),
        new SurahMeta(43, "الزخرف", 89, 489, true),
        new SurahMeta(44, "الدخان", 59, 496, true),
        new SurahMeta(45, "الجاثية", 37, 499, true),
        new SurahMeta(46, "الأحقاف", 35, 502, true),
        new SurahMeta(47, "محمد", 38, 507, false),
        new SurahMeta(48, "الفتح", 29, 511, false),
        new SurahMeta(49, "الحجرات", 18, 515, false),
        new SurahMeta(50, "ق", 45, 518, true),
        new SurahMeta(51, "الذاريات", 60, 520, true),
        new SurahMeta(52, "الطور", 49, 523, true),
        new SurahMeta(53, "النجم", 62, 526, true),
        new SurahMeta(54, "القمر", 55, 528, true),
        new SurahMeta(55, "الرحمن", 78, 531, false),
        new SurahMeta(56, "الواقعة", 96, 534, true),
        new SurahMeta(57, "الحديد", 29, 537, false),
        new SurahMeta(58, "المجادلة", 22, 542, false),
        new SurahMeta(59, "الحشر", 24, 545, false),
        new SurahMeta(60, "الممتحنة", 13, 549, false),
        new SurahMeta(61, "الصف", 14, 551, false),
        new SurahMeta(62, "الجمعة", 11, 553, false),
        new SurahMeta(63, "المنافقون", 11, 554, false),
        new SurahMeta(64, "التغابن", 18, 556, false),
        new SurahMeta(65, "الطلاق", 12, 558, false),
        new SurahMeta(66, "التحريم", 12, 560, false),
        new SurahMeta(67, "الملك", 30, 562, true),
        new SurahMeta(68, "القلم", 52, 564, true),
        new SurahMeta(69, "الحاقة", 52, 566, true),
        new SurahMeta(70, "المعارج", 44, 568, true),
        new SurahMeta(71, "نوح", 28, 570, true),
        new SurahMeta(72, "الجن", 28, 572, true),
        new SurahMeta(73, "المزمل", 20, 574, true),
        new SurahMeta(74, "المدثر", 56, 575, true),
        new SurahMeta(75, "القيامة", 40, 577, true),
        new SurahMeta(76, "الإنسان", 31, 578, false),
        new SurahMeta(77, "المرسلات", 50, 580, true),
        new SurahMeta(78, "النبأ", 40, 582, true),
        new SurahMeta(79, "النازعات", 46, 583, true),
        new SurahMeta(80, "عبس", 42, 585, true),
        new SurahMeta(81, "التكوير", 29, 586, true),
        new SurahMeta(82, "الانفطار", 19, 587, true),
        new SurahMeta(83, "المطففين", 36, 587, true),
        new SurahMeta(84, "الانشقاق", 25, 589, true),
        new SurahMeta(85, "البروج", 22, 590, true),
        new SurahMeta(86, "الطارق", 17, 591, true),
        new SurahMeta(87, "الأعلى", 19, 591, true),
        new SurahMeta(88, "الغاشية", 26, 592, true),
        new SurahMeta(89, "الفجر", 30, 593, true),
        new SurahMeta(90, "البلد", 20, 594, true),
        new SurahMeta(91, "الشمس", 15, 595, true),
        new SurahMeta(92, "الليل", 21, 595, true),
        new SurahMeta(93, "الضحى", 11, 596, true),
        new SurahMeta(94, "الشرح", 8, 596, true),
        new SurahMeta(95, "التين", 8, 597, true),
        new SurahMeta(96, "العلق", 19, 597, true),
        new SurahMeta(97, "القدر", 5, 598, true),
        new SurahMeta(98, "البينة", 8, 598, false),
        new SurahMeta(99, "الزلزلة", 8, 599, false),
        new SurahMeta(100, "العاديات", 11, 599, true),
        new SurahMeta(101, "القارعة", 11, 600, true),
        new SurahMeta(102, "التكاثر", 8, 600, true),
        new SurahMeta(103, "العصر", 3, 601, true),
        new SurahMeta(104, "الهمزة", 9, 601, true),
        new SurahMeta(105, "الفيل", 5, 601, true),
        new SurahMeta(106, "قريش", 4, 602, true),
        new SurahMeta(107, "الماعون", 7, 602, true),
        new SurahMeta(108, "الكوثر", 3, 602, true),
        new SurahMeta(109, "الكافرون", 6, 603, true),
        new SurahMeta(110, "النصر", 3, 603, false),
        new SurahMeta(111, "المسد", 5, 603, true),
        new SurahMeta(112, "الإخلاص", 4, 604, true),
        new SurahMeta(113, "الفلق", 5, 604, true),
        new SurahMeta(114, "الناس", 6, 604, true)
    };

    /** Preload bundled full offline Quran into RAM in background so every page flip & Ayah search is 0ms */
    public static void preloadAsync(Context context) {
        if (fullQuranLoaded || fullQuranAttempted) return;
        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(() -> ensureFullQuranLoaded(appCtx));
    }

    private static void ensureFullQuranLoaded(Context appCtx) {
        if (fullQuranLoaded || fullQuranAttempted) return;
        synchronized (LOCK) {
            if (fullQuranLoaded || fullQuranAttempted) return;
            fullQuranAttempted = true;
            try {
                InputStream is = appCtx.getAssets().open("quran_uthmani_full.json");
                BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder(1800000);
                char[] buf = new char[16384];
                int n;
                while ((n = br.read(buf)) != -1) sb.append(buf, 0, n);
                br.close();

                JSONObject root = new JSONObject(sb.toString());
                JSONObject data = root.optJSONObject("data");
                JSONArray surahs = data != null ? data.optJSONArray("surahs") : null;
                if (surahs == null) return;

                Map<Integer, List<AyahItem>> byPage = new HashMap<>(610);
                for (int i = 0; i < surahs.length(); i++) {
                    JSONObject s = surahs.getJSONObject(i);
                    int sNum = s.optInt("number", i + 1);
                    String sName = s.optString("name", "");
                    JSONArray ayahs = s.optJSONArray("ayahs");
                    if (ayahs == null) continue;
                    for (int j = 0; j < ayahs.length(); j++) {
                        JSONObject a = ayahs.getJSONObject(j);
                        int numInSurah = a.optInt("numberInSurah", j + 1);
                        String text = a.optString("text", "").trim();
                        int juz = a.optInt("juz", 1);
                        int page = a.optInt("page", 1);
                        AyahItem item = new AyahItem(sNum, sName, numInSurah, text, juz, page);
                        ALL_AYAHS.add(item);
                        List<AyahItem> pList = byPage.get(page);
                        if (pList == null) {
                            pList = new ArrayList<>();
                            byPage.put(page, pList);
                        }
                        pList.add(item);
                    }
                }
                for (Map.Entry<Integer, List<AyahItem>> entry : byPage.entrySet()) {
                    List<AyahItem> list = entry.getValue();
                    if (!list.isEmpty()) {
                        AyahItem first = list.get(0);
                        PAGE_CACHE.put(entry.getKey(), new PageContent(entry.getKey(), first.juz, first.surahName, list, true));
                    }
                }
                fullQuranLoaded = !PAGE_CACHE.isEmpty();
            } catch (Exception ignored) {
                // Bundled asset not present; will use disk cache + API fallback
            }
        }
    }

    /** Instant RAM page lookup if preloaded; returns null if not yet in memory */
    public static PageContent getPageImmediate(int rawPage) {
        int page = Math.max(1, Math.min(604, rawPage));
        synchronized (LOCK) {
            return PAGE_CACHE.get(page);
        }
    }

    public static void loadPage(Context context, int rawPage, PageCallback callback) {
        final int page = Math.max(1, Math.min(604, rawPage));
        PageContent immediate = getPageImmediate(page);
        if (immediate != null) {
            callback.onSuccess(immediate);
            return;
        }

        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            ensureFullQuranLoaded(appCtx);
            PageContent fromMem = getPageImmediate(page);
            if (fromMem != null) {
                MAIN_HANDLER.post(() -> callback.onSuccess(fromMem));
                return;
            }

            // Disk cache check
            File cacheDir = new File(appCtx.getFilesDir(), "quran_cache");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            File cacheFile = new File(cacheDir, "page_" + page + ".json");
            if (cacheFile.exists() && cacheFile.length() > 30) {
                try {
                    PageContent parsed = parsePageJson(page, readFileText(cacheFile), true);
                    if (parsed != null && !parsed.ayahs.isEmpty()) {
                        synchronized (LOCK) { PAGE_CACHE.put(page, parsed); }
                        MAIN_HANDLER.post(() -> callback.onSuccess(parsed));
                        return;
                    }
                } catch (Exception ignored) {}
            }

            if (page == 1) {
                PageContent fatiha = buildOfflineFatiha();
                MAIN_HANDLER.post(() -> callback.onSuccess(fatiha));
                return;
            }
            if (page == 604) {
                PageContent p604 = buildOfflinePage604();
                MAIN_HANDLER.post(() -> callback.onSuccess(p604));
                return;
            }

            // Network fallback with permanent disk caching
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.alquran.cloud/v1/page/" + page + "/quran-uthmani");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(9000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("Accept", "application/json");
                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    String body = sb.toString();
                    PageContent parsed = parsePageJson(page, body, false);
                    if (parsed != null && !parsed.ayahs.isEmpty()) {
                        writeFileText(cacheFile, body);
                        synchronized (LOCK) { PAGE_CACHE.put(page, parsed); }
                        MAIN_HANDLER.post(() -> callback.onSuccess(parsed));
                        return;
                    }
                }
                MAIN_HANDLER.post(() -> callback.onError("تعذر تحميل الصفحة الآن. تأكد من الاتصال بالإنترنت."));
            } catch (Exception e) {
                MAIN_HANDLER.post(() -> callback.onError("لا يوجد اتصال بالإنترنت لتحميل هذه الصفحة."));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    /** Full-text diacritic-insensitive Ayah search across all 6,236 verses */
    public static void searchAyahs(Context context, String rawQuery, SearchCallback callback) {
        final String normQuery = normalizeArabic(rawQuery);
        if (normQuery.length() < 2) {
            callback.onResults(new ArrayList<>());
            return;
        }
        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            ensureFullQuranLoaded(appCtx);
            List<AyahItem> matches = new ArrayList<>();
            synchronized (LOCK) {
                for (AyahItem a : ALL_AYAHS) {
                    if (a.normalizedText.contains(normQuery)) {
                        matches.add(a);
                        if (matches.size() >= 35) break;
                    }
                }
            }
            MAIN_HANDLER.post(() -> callback.onResults(matches));
        });
    }

    /** Strips Arabic diacritics/tashkeel and normalizes Alef, Ta-Marbuta, and Ya for accurate verse search */
    public static String normalizeArabic(String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            // Skip Arabic diacritics, Quranic annotation marks, tatweel, and dagger alef
            if ((c >= '\u064B' && c <= '\u065F') || (c >= '\u0610' && c <= '\u061A')
                    || (c >= '\u06D6' && c <= '\u06ED') || c == '\u0640' || c == '\u0670') {
                continue;
            }
            switch (c) {
                case 'أ': case 'إ': case 'آ': case 'ٱ':
                    sb.append('ا'); break;
                case 'ة':
                    sb.append('ه'); break;
                case 'ى': case 'ئ':
                    sb.append('ي'); break;
                case 'ؤ':
                    sb.append('و'); break;
                default:
                    sb.append(c); break;
            }
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static PageContent parsePageJson(int page, String jsonStr, boolean fromCache) throws Exception {
        JSONObject root = new JSONObject(jsonStr);
        JSONObject data = root.optJSONObject("data");
        if (data == null) return null;
        JSONArray ayahsArr = data.optJSONArray("ayahs");
        if (ayahsArr == null) return null;

        List<AyahItem> list = new ArrayList<>();
        int juz = 1;
        String primarySurah = "";
        for (int i = 0; i < ayahsArr.length(); i++) {
            JSONObject a = ayahsArr.getJSONObject(i);
            JSONObject s = a.optJSONObject("surah");
            int sNum = s != null ? s.optInt("number", 1) : 1;
            String sName = s != null ? s.optString("name", "") : "";
            int numInSurah = a.optInt("numberInSurah", i + 1);
            String text = a.optString("text", "").trim();
            int aJuz = a.optInt("juz", juz);
            if (i == 0) {
                juz = aJuz;
                primarySurah = sName;
            }
            list.add(new AyahItem(sNum, sName, numInSurah, text, aJuz, page));
        }
        return new PageContent(page, juz, primarySurah, list, fromCache);
    }

    private static PageContent buildOfflineFatiha() {
        List<AyahItem> list = new ArrayList<>();
        String s = "سُورَةُ ٱلْفَاتِحَةِ";
        list.add(new AyahItem(1, s, 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", 1, 1));
        list.add(new AyahItem(1, s, 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ", 1, 1));
        list.add(new AyahItem(1, s, 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", 1, 1));
        list.add(new AyahItem(1, s, 4, "مَٰلِكِ يَوْمِ ٱلدِّينِ", 1, 1));
        list.add(new AyahItem(1, s, 5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", 1, 1));
        list.add(new AyahItem(1, s, 6, "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ", 1, 1));
        list.add(new AyahItem(1, s, 7, "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ ٱلْمَغْضُوبِ عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ", 1, 1));
        return new PageContent(1, 1, s, list, true);
    }

    private static PageContent buildOfflinePage604() {
        List<AyahItem> list = new ArrayList<>();
        String s112 = "سُورَةُ ٱلْإِخْلَاصِ";
        list.add(new AyahItem(112, s112, 1, "قُلْ هُوَ ٱللَّهُ أَحَدٌ", 30, 604));
        list.add(new AyahItem(112, s112, 2, "ٱللَّهُ ٱلصَّمَدُ", 30, 604));
        list.add(new AyahItem(112, s112, 3, "لَمْ يَلِدْ وَلَمْ يُولَدْ", 30, 604));
        list.add(new AyahItem(112, s112, 4, "وَلَمْ يَكُن لَّهُۥ كُفُوًا أَحَدٌۢ", 30, 604));
        String s113 = "سُورَةُ ٱلْفَلَقِ";
        list.add(new AyahItem(113, s113, 1, "قُلْ أَعُوذُ بِرَبِّ ٱلْفَلَقِ", 30, 604));
        list.add(new AyahItem(113, s113, 2, "مِن شَرِّ مَا خَلَقَ", 30, 604));
        list.add(new AyahItem(113, s113, 3, "وَمِن شَرِّ غَاسِقٍ إِذَا وَقَبَ", 30, 604));
        list.add(new AyahItem(113, s113, 4, "وَمِن شَرِّ ٱلنَّفَّٰثَٰتِ فِى ٱلْعُقَدِ", 30, 604));
        list.add(new AyahItem(113, s113, 5, "وَمِن شَرِّ حَاسِدٍ إِذَا حَسَدَ", 30, 604));
        String s114 = "سُورَةُ ٱلنَّاسِ";
        list.add(new AyahItem(114, s114, 1, "قُلْ أَعُوذُ بِرَبِّ ٱلنَّاسِ", 30, 604));
        list.add(new AyahItem(114, s114, 2, "مَلِكِ ٱلنَّاسِ", 30, 604));
        list.add(new AyahItem(114, s114, 3, "إِلَٰهِ ٱلنَّاسِ", 30, 604));
        list.add(new AyahItem(114, s114, 4, "مِن شَرِّ ٱلْوَسْوَاسِ ٱلْخَنَّاسِ", 30, 604));
        list.add(new AyahItem(114, s114, 5, "ٱلَّذِى يُوَسْوِسُ فِى صُدُورِ ٱلنَّاسِ", 30, 604));
        list.add(new AyahItem(114, s114, 6, "مِنَ ٱلْجِنَّةِ وَٱلنَّاسِ", 30, 604));
        return new PageContent(604, 30, s112, list, true);
    }

    public static String toArabicDigits(int num) {
        String s = String.valueOf(num);
        char[] ar = {'٠','١','٢','٣','٤','٥','٦','٧','٨','٩'};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') sb.append(ar[c - '0']);
            else sb.append(c);
        }
        return sb.toString();
    }

    private static String readFileText(File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        byte[] data = new byte[(int) f.length()];
        int read = fis.read(data);
        fis.close();
        return new String(data, 0, Math.max(0, read), StandardCharsets.UTF_8);
    }

    private static void writeFileText(File f, String content) {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }
}
