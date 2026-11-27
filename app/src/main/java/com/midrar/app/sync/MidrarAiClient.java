package com.midrar.app.sync;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * MidrarAiClient V5.4 - Connects to Supabase Edge Function `midrar-ai`
 * (Google Gemini Primary + Cloudflare Workers AI Fallback) with local offline caching.
 */
public final class MidrarAiClient {

    private static final String EDGE_FUNCTION_URL =
            LeaderboardManager.SUPABASE_URL.trim() + "/functions/v1/midrar-ai";
    private static final String CACHE_PREFS = "midrar_ai_cache_v1";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final class AiReply {
        public boolean allowed = true;
        public boolean rateLimited = false;
        public boolean cached = false;
        public String provider = "";
        public String reply = "";
        public String practicalTip = "";
        public String verse = "";
        public String verseRef = "";
        public String dua = "";
        public String suggestedDhikr = "";
        public int suggestedCount = 33;
    }

    public interface Callback {
        void onSuccess(AiReply result);
        void onError(String friendlyMessage);
    }

    public static void askHeartHelper(Context context, String deviceId, String userMessage, Callback callback) {
        try {
            JSONObject body = new JSONObject();
            body.put("mode", "heart");
            body.put("device_id", deviceId != null ? deviceId : "android");
            body.put("message", userMessage);
            sendRequest(context, null, body, callback);
        } catch (Exception e) {
            MAIN.post(() -> callback.onError("تعذّر تجهيز الطلب، حاول مرة أخرى."));
        }
    }

    public static void askAyahReflection(Context context, String deviceId, String ayahKey,
                                         String surahName, int ayahNumber, String ayahText, Callback callback) {
        String cacheKey = "ayah_" + ayahKey;
        AiReply local = loadCached(context, cacheKey);
        if (local != null) {
            local.cached = true;
            MAIN.post(() -> callback.onSuccess(local));
            return;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("mode", "ayah");
            body.put("device_id", deviceId != null ? deviceId : "android");
            body.put("ayah_key", ayahKey);
            body.put("surah_name", surahName);
            body.put("ayah_number", String.valueOf(ayahNumber));
            body.put("ayah_text", ayahText);
            sendRequest(context, cacheKey, body, callback);
        } catch (Exception e) {
            MAIN.post(() -> callback.onError("تعذّر تجهيز تأمّل الآية، حاول مرة أخرى."));
        }
    }

    public static void askWeeklyCoach(Context context, String deviceId, String weekKey,
                                      JSONObject statsJson, boolean forceRefresh, Callback callback) {
        String cacheKey = "weekly_" + weekKey;
        if (!forceRefresh) {
            AiReply local = loadCached(context, cacheKey);
            if (local != null) {
                local.cached = true;
                MAIN.post(() -> callback.onSuccess(local));
                return;
            }
        }
        try {
            JSONObject body = new JSONObject();
            body.put("mode", "weekly");
            body.put("device_id", deviceId != null ? deviceId : "android");
            body.put("stats", statsJson);
            sendRequest(context, cacheKey, body, callback);
        } catch (Exception e) {
            MAIN.post(() -> callback.onError("تعذّر تجهيز ملخص الأسبوع."));
        }
    }

    private static void sendRequest(Context context, String cacheKey, JSONObject payload, Callback callback) {
        final Context appCtx = context.getApplicationContext();
        if (!LeaderboardManager.isOnline(appCtx)) {
            MAIN.post(() -> callback.onError("يرجى الاتصال بالإنترنت للتحدث مع «مُعين مِدْرَار» 🌿"));
            return;
        }

        EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(EDGE_FUNCTION_URL).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(22000);
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                String key = LeaderboardManager.SUPABASE_ANON_KEY.trim();
                conn.setRequestProperty("apikey", key);
                if (key.startsWith("eyJ")) {
                    conn.setRequestProperty("Authorization", "Bearer " + key);
                }
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty("Accept", "application/json");

                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }

                int code = conn.getResponseCode();
                InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String raw = readStream(stream);
                conn.disconnect();

                if (raw == null || raw.trim().isEmpty()) {
                    MAIN.post(() -> callback.onError("لم يصل رد من السيرفر، حاول مرة أخرى بعد قليل."));
                    return;
                }

                JSONObject obj = new JSONObject(raw);
                AiReply res = parseReply(obj);
                if (code >= 200 && code < 300 && cacheKey != null && res.allowed && !res.reply.isEmpty()) {
                    saveCached(appCtx, cacheKey, raw);
                }
                MAIN.post(() -> callback.onSuccess(res));
            } catch (Exception e) {
                if (conn != null) conn.disconnect();
                MAIN.post(() -> callback.onError("تعذّر الاتصال مؤقتاً بـ «مُعين مِدْرَار»، جرّب مرة أخرى بعد لحظات 🌿"));
            }
        });
    }

    private static AiReply parseReply(JSONObject obj) {
        AiReply r = new AiReply();
        r.allowed = obj.optBoolean("allowed", true);
        r.rateLimited = obj.optBoolean("rate_limited", false);
        r.cached = obj.optBoolean("cached", false);
        r.provider = obj.optString("provider", "");
        r.reply = obj.optString("reply", "").trim();
        r.practicalTip = obj.optString("practical_tip", "").trim();
        r.verse = obj.optString("verse", "").trim();
        r.verseRef = obj.optString("verse_ref", "").trim();
        r.dua = obj.optString("dua", "").trim();
        r.suggestedDhikr = obj.optString("suggested_dhikr", "").trim();
        r.suggestedCount = obj.optInt("suggested_count", 33);
        return r;
    }

    private static AiReply loadCached(Context ctx, String key) {
        try {
            SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
            String json = sp.getString(key, null);
            if (json != null && !json.isEmpty()) {
                return parseReply(new JSONObject(json));
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static void saveCached(Context ctx, String key, String json) {
        try {
            SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
            sp.edit().putString(key, json).apply();
        } catch (Exception ignored) {}
    }

    private static String readStream(InputStream is) {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        } catch (Exception ignored) {}
        return sb.toString();
    }
}
