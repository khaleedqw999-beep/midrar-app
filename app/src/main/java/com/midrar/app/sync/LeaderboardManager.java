package com.midrar.app.sync;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.midrar.app.data.AppState;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Type;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * LeaderboardManager - Offline-First Top-30 Global Dhikr Leaderboard backed by Supabase.
 *
 * - Online: upserts the user's latest score, fetches Top 30 real competitors from Supabase,
 *   and caches them locally in SharedPreferences.
 * - Offline: loads the cached Top 30 competitors, updates the current user's live offline
 *   score inside the list, re-sorts descending, and displays the live Top 30 ranking even
 *   without internet! Automatically syncs back to Supabase as soon as internet returns.
 */
public class LeaderboardManager {

    private static final String TAG = "MidrarLeaderboard";
    private static final String CACHE_PREFS = "midrar_leaderboard_cache_v1";
    private static final String KEY_CACHED_TOP30 = "cached_top30_json";
    private static final int TOP_LIMIT = 30;

    public static final String SUPABASE_URL = "https://gcpthkkccbmmqmgwarja.supabase.co";
    public static final String SUPABASE_ANON_KEY = "sb_publishable_qUUItu1qGnpOGqKNg9xhdA_z3_KXMYw";

    public static final class LeaderboardEntry {
        public String user_id;
        public String display_name;
        public String gender;
        public long total_istighfar;
        public int current_streak;
        public int oasis_stage;
    }

    public interface LeaderboardCallback {
        void onResult(boolean onlineSynced, List<LeaderboardEntry> entries, @Nullable String statusMessage);
    }

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final Gson gson = new Gson();

    public static boolean isServerConfigured() {
        return SUPABASE_URL != null && !SUPABASE_URL.trim().isEmpty()
                && SUPABASE_ANON_KEY != null && !SUPABASE_ANON_KEY.trim().isEmpty();
    }

    public static boolean isOnline(Context context) {
        if (context == null) return false;
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network active = cm.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(active);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    public static void ensureUserId(AppState state) {
        if (state != null && (state.userId == null || state.userId.isEmpty())) {
            state.userId = UUID.randomUUID().toString();
        }
    }

    public static void syncUserScoreQuietly(Context context, AppState state) {
        if (state == null || !isServerConfigured() || !isOnline(context)) return;
        ensureUserId(state);
        final String payload = buildUpsertJson(state);
        executor.execute(() -> {
            try {
                upsertScoreSync(payload);
            } catch (Exception e) {
                Log.w(TAG, "Background score sync deferred: " + e.getMessage());
            }
        });
    }

    /**
     * Loads live Top-30 leaderboard.
     * - Offline: merges current user's latest score into locally cached Top-30 and re-ranks live!
     * - Online: syncs user's score to Supabase, fetches fresh Top-30, and updates the offline cache.
     */
    public static void syncAndFetchTop(Context context, AppState state, @NonNull LeaderboardCallback callback) {
        ensureUserId(state);
        final Context appCtx = context.getApplicationContext();
        final LeaderboardEntry localSelf = buildSelfEntry(state);

        if (!isOnline(appCtx)) {
            List<LeaderboardEntry> offlineTop30 = mergeAndRankTop30(loadCachedTop30(appCtx), localSelf);
            saveCachedTop30(appCtx, offlineTop30);
            String msg = "وضع بدون إنترنت 📡 — نقاطك تُحسب وترتيبك يتحدّث مباشرة مع أفضل ٣٠ متنافساً، وسيُرفع تلقائياً عند الاتصال";
            mainHandler.post(() -> callback.onResult(false, offlineTop30, msg));
            return;
        }

        final String payload = gson.toJson(localSelf);
        executor.execute(() -> {
            try {
                upsertScoreSync(payload);
            } catch (Exception e) {
                Log.w(TAG, "Upsert warning: " + e.getMessage());
            }

            try {
                List<LeaderboardEntry> remoteTop = fetchTop30Sync();
                List<LeaderboardEntry> merged = mergeAndRankTop30(remoteTop, localSelf);
                saveCachedTop30(appCtx, merged);

                String msg = (merged.size() <= 1)
                        ? "متصل بالسيرفر 🟢 — أنت أول المتنافسين في قائمة أفضل ٣٠!"
                        : "متصل ومُحدّث لحظياً 🟢 · أفضل " + merged.size() + " متنافساً في الذكر";
                mainHandler.post(() -> callback.onResult(true, merged, msg));
            } catch (Exception e) {
                Log.w(TAG, "Leaderboard fetch error: " + e.getMessage());
                List<LeaderboardEntry> fallbackTop30 = mergeAndRankTop30(loadCachedTop30(appCtx), localSelf);
                saveCachedTop30(appCtx, fallbackTop30);
                String err = e.getMessage() != null ? e.getMessage() : "";
                String friendly;
                if (err.contains("404") || err.contains("PGRST205") || err.contains("does not exist")) {
                    friendly = "جدول leaderboard غير مُنشأ بعد في Supabase SQL Editor ⚙️";
                } else {
                    friendly = "عرض آخر قائمة محفوظة لأفضل ٣٠ متنافساً — سيتم التحديث فور عودة الاتصال ☁️";
                }
                mainHandler.post(() -> callback.onResult(false, fallbackTop30, friendly));
            }
        });
    }

    private static List<LeaderboardEntry> mergeAndRankTop30(List<LeaderboardEntry> base, LeaderboardEntry self) {
        List<LeaderboardEntry> list = new ArrayList<>();
        boolean updatedSelf = false;
        if (base != null) {
            for (LeaderboardEntry e : base) {
                if (e == null) continue;
                if (self.user_id != null && self.user_id.equals(e.user_id)) {
                    // Always keep the higher/fresher score for the current user
                    if (self.total_istighfar >= e.total_istighfar) {
                        list.add(self);
                    } else {
                        list.add(e);
                    }
                    updatedSelf = true;
                } else {
                    list.add(e);
                }
            }
        }
        if (!updatedSelf) {
            list.add(self);
        }
        Collections.sort(list, (a, b) -> Long.compare(b.total_istighfar, a.total_istighfar));
        if (list.size() > TOP_LIMIT) {
            return new ArrayList<>(list.subList(0, TOP_LIMIT));
        }
        return list;
    }

    private static List<LeaderboardEntry> loadCachedTop30(Context context) {
        try {
            SharedPreferences sp = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
            String json = sp.getString(KEY_CACHED_TOP30, null);
            if (json != null && !json.isEmpty()) {
                Type listType = new TypeToken<List<LeaderboardEntry>>() {}.getType();
                List<LeaderboardEntry> parsed = gson.fromJson(json, listType);
                if (parsed != null) return parsed;
            }
        } catch (Exception ignored) {}
        return new ArrayList<>();
    }

    private static void saveCachedTop30(Context context, List<LeaderboardEntry> entries) {
        try {
            SharedPreferences sp = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
            sp.edit().putString(KEY_CACHED_TOP30, gson.toJson(entries)).apply();
        } catch (Exception ignored) {}
    }

    private static LeaderboardEntry buildSelfEntry(AppState state) {
        LeaderboardEntry entry = new LeaderboardEntry();
        entry.user_id = state.userId;
        String baseName = (state.userName != null && !state.userName.trim().isEmpty())
                ? state.userName.trim() : state.anonymousAlias;
        entry.display_name = (state.completedCyclesCount > 0) ? (baseName + " 🏅" + state.completedCyclesCount) : baseName;
        entry.gender = (state.userGender != null) ? state.userGender : "male";
        entry.total_istighfar = state.totalIstighfar;
        entry.current_streak = state.currentStreak;
        entry.oasis_stage = state.oasisStage;
        return entry;
    }

    private static String buildUpsertJson(AppState state) {
        return gson.toJson(buildSelfEntry(state));
    }

    private static void applyAuthHeaders(HttpURLConnection conn) {
        String key = SUPABASE_ANON_KEY.trim();
        conn.setRequestProperty("apikey", key);
        if (key.startsWith("eyJ")) {
            conn.setRequestProperty("Authorization", "Bearer " + key);
        }
    }

    private static String readStreamSafe(@Nullable InputStream is) {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        } catch (Exception ignored) {}
        return sb.toString();
    }

    private static void upsertScoreSync(String jsonBody) throws Exception {
        URL url = new URL(SUPABASE_URL.trim() + "/rest/v1/leaderboard?on_conflict=user_id");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        applyAuthHeaders(conn);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal");
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            String errBody = readStreamSafe(conn.getErrorStream());
            conn.disconnect();
            throw new IllegalStateException("HTTP " + code + " " + errBody);
        }
        conn.disconnect();
    }

    private static List<LeaderboardEntry> fetchTop30Sync() throws Exception {
        URL url = new URL(SUPABASE_URL.trim()
                + "/rest/v1/leaderboard?select=user_id,display_name,gender,total_istighfar,current_streak,oasis_stage&order=total_istighfar.desc&limit=" + TOP_LIMIT);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestMethod("GET");
        applyAuthHeaders(conn);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            String errBody = readStreamSafe(conn.getErrorStream());
            conn.disconnect();
            throw new IllegalStateException("HTTP " + code + " " + errBody);
        }
        String body = readStreamSafe(conn.getInputStream());
        conn.disconnect();
        Type listType = new TypeToken<List<LeaderboardEntry>>() {}.getType();
        List<LeaderboardEntry> parsed = gson.fromJson(body, listType);
        return (parsed != null) ? parsed : new ArrayList<>();
    }
}
