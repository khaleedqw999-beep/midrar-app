package com.midrar.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class StorageManager {
    private static final String PREF_NAME = "midrar_core_state_v1";
    private static final String KEY_STATE_JSON = "app_state_json";

    private static StorageManager instance;
    private final SharedPreferences prefs;
    private final Gson gson;
    private AppState state;

    private long lastTapTime = 0;
    public static final int CURRENT_SEASON_VERSION = 2;
    private boolean pendingSeasonResetNotice = false;
    private int rapidTapCounter = 0;
    private long spamCooldownUntil = 0L;
    private final long[] recentIntervals = new long[6];
    private int intervalIdx = 0;
    private int intervalCount = 0;
    private long minuteWindowStart = 0L;
    private int tapsInCurrentMinute = 0;

    private final android.os.Handler saveHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable saveRunnable;

    private StorageManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        gson = new Gson();
        saveRunnable = () -> {
            synchronized (StorageManager.this) {
                if (state != null) {
                    prefs.edit().putString(KEY_STATE_JSON, gson.toJson(state)).apply();
                }
            }
        };
        loadState();
    }

    public static synchronized StorageManager getInstance(Context context) {
        if (instance == null) {
            instance = new StorageManager(context);
        }
        return instance;
    }

    public synchronized AppState getState() {
        return state;
    }

    private void loadState() {
        String json = prefs.getString(KEY_STATE_JSON, null);
        if (json != null) {
            try {
                state = gson.fromJson(json, AppState.class);
            } catch (Exception e) {
                state = null;
            }
        }
        if (state == null) {
            state = new AppState();
            state.lastActiveDate = getTodayDate();
            state.lastTapTimestamp = System.currentTimeMillis();
            state.anonymousAlias = generateArabicAlias();
            initDefaultQuests();
            saveStateSync();
        } else {
            if (state != null && state.seasonVersion < CURRENT_SEASON_VERSION) {
            if (state.totalIstighfar > 15000L) {
                state.totalIstighfar = 14000L;
                state.oasisStage = calculateStage(state.totalIstighfar);
                state.hasClaimedCurrentCycleMedal = false;
                state.hasUnlockedMosqueChapter = false;
                pendingSeasonResetNotice = true;
            }
            state.seasonVersion = CURRENT_SEASON_VERSION;
            saveStateSync();
        }
        checkDailyReset();
        }
    }

    public synchronized void saveState() {
        saveHandler.removeCallbacks(saveRunnable);
        saveHandler.postDelayed(saveRunnable, 400);
    }

    public synchronized void saveStateAsync() {
        saveState();
    }

    public synchronized void saveStateSync() {
        saveHandler.removeCallbacks(saveRunnable);
        if (state != null) {
            prefs.edit().putString(KEY_STATE_JSON, gson.toJson(state)).commit();
        }
    }

    // One-shot events consumed by the UI after a tap
    private int pendingStageUp = 0;
    private boolean pendingRevive = false;
    private boolean pendingCycleComplete = false;

    /** Returns the new stage if the last tap unlocked one, else 0. Clears the flag. */
    public synchronized int consumeStageUp() {
        int v = pendingStageUp;
        pendingStageUp = 0;
        return v;
    }

    /** True once if the last tap revived a wilting tree. Clears the flag. */
    public synchronized boolean consumeCycleComplete() {
        boolean v = pendingCycleComplete;
        pendingCycleComplete = false;
        return v;
    }

    public synchronized boolean consumeRevive() {
        boolean v = pendingRevive;
        pendingRevive = false;
        return v;
    }

    public synchronized void checkDailyReset() {
        String today = getTodayDate();
        if (!today.equals(state.lastActiveDate)) {
            // Check streak
            if (state.lastActiveDate != null && !state.lastActiveDate.isEmpty()) {
                long diffDays = getDaysDifference(state.lastActiveDate, today);
                if (diffDays == 1) {
                    state.currentStreak++;
                    if (state.currentStreak > state.longestStreak) {
                        state.longestStreak = state.currentStreak;
                    }
                } else if (diffDays > 1) {
                    state.currentStreak = 1;
                }
            } else {
                state.currentStreak = 1;
            }

            state.todayCount = 0;
            state.lastActiveDate = today;
            initDefaultQuests();
            saveState();
        }
        if (!state.historyLog.containsKey(today)) {
            state.historyLog.put(today, state.todayCount);
        }
        if ((state.plantedDate == null || state.plantedDate.isEmpty()) && state.totalIstighfar > 0) {
            state.plantedDate = today;
            if (state.activeDaysCount < 1) state.activeDaysCount = 1;
        }
    }

    public synchronized boolean performIstighfar(long now, boolean isFlowState) {
        // 1. Active calm-down pause if user was button-mashing or using an auto-clicker
        if (now < spamCooldownUntil) {
            rapidTapCounter++;
            return false;
        }

        long interval = now - lastTapTime;
        // 2. Human speech cadence guard: < 580ms is faster than mindful recitation of "أستغفر الله"
        if (lastTapTime != 0 && interval < 400) {
            rapidTapCounter++;
            if (rapidTapCounter >= 4) {
                spamCooldownUntil = now + 4000L; // 4-second calm pause on rapid mashing
            }
            return false;
        }

        // 3. Auto-clicker robotic rhythm detector (6 consecutive machine-identical intervals < 900ms)
        if (lastTapTime != 0 && interval < 3000) {
            recentIntervals[intervalIdx] = interval;
            intervalIdx = (intervalIdx + 1) % recentIntervals.length;
            if (intervalCount < recentIntervals.length) intervalCount++;
            if (intervalCount == recentIntervals.length) {
                long minIv = Long.MAX_VALUE, maxIv = 0, sumIv = 0;
                for (long iv : recentIntervals) {
                    if (iv < minIv) minIv = iv;
                    if (iv > maxIv) maxIv = iv;
                    sumIv += iv;
                }
                if ((maxIv - minIv) < 18 && (sumIv / recentIntervals.length) < 900) {
                    rapidTapCounter = 5;
                    spamCooldownUntil = now + 6000L; // Block auto-clicker burst
                    intervalCount = 0;
                    return false;
                }
            }
        }

        // 4. Realistic per-minute human recitation cap (max 95 valid Dhikr/min)
        if (minuteWindowStart == 0L || (now - minuteWindowStart) >= 60000L) {
            minuteWindowStart = now;
            tapsInCurrentMinute = 0;
        }
        if (tapsInCurrentMinute >= 130) {
            rapidTapCounter = 4;
            return false;
        }
        tapsInCurrentMinute++;

        rapidTapCounter = 0;
        lastTapTime = now;

        checkDailyReset();

        // Check 36h gentle thirst state before updating lastTapTimestamp
        boolean thirstyNow = isWilted();
        int previousStage = state.oasisStage;

        state.totalIstighfar++;
        state.todayCount++;
        state.lastTapTimestamp = now;

        // Tree memory
        if (state.plantedDate == null || state.plantedDate.isEmpty()) {
            state.plantedDate = getTodayDate();
            state.firstTapTimestamp = now;
        }
        if (state.todayCount == 1) {
            state.activeDaysCount++;
        }
        if (thirstyNow) {
            state.isThirsty = true;
            state.revivalTapProgress++;
            if (state.revivalTapProgress >= 33) {
                state.isThirsty = false;
                state.revivalTapProgress = 0;
                pendingRevive = true;
            }
        }

        // Individual lifetime count per Dhikr
        String activeId = state.activeDhikrId != null ? state.activeDhikrId : "istighfar_1";
        long currentDhikrCount = state.dhikrLifetimeCounts.containsKey(activeId) 
                ? state.dhikrLifetimeCounts.get(activeId) : 0L;
        state.dhikrLifetimeCounts.put(activeId, currentDhikrCount + 1);

        if (state.totalIstighfar % 3 == 0) {
            state.raindropsCurrency++;
        }

        // Territory Stage calculation (1 to 598 frames in current cycle)
        int newStage = calculateStage(getOasisCycleProgress());
        if (newStage > previousStage) pendingStageUp = newStage;
        state.oasisStage = newStage;
        if (newStage >= com.midrar.app.cinema.CinemaRenderer.MAX_STAGE && !state.hasClaimedCurrentCycleMedal) {
            state.hasClaimedCurrentCycleMedal = true;
            state.completedCyclesCount++;
            pendingCycleComplete = true;
        }

        // Update Daily Quests
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        boolean isSuhoorOrFajr = (hour >= 3 && hour <= 6);

        for (QuestItem quest : state.dailyQuests) {
            if ("quest_daily_goal".equals(quest.id)) {
                quest.current = Math.min(quest.target, state.todayCount);
                quest.isCompleted = (quest.current >= quest.target);
            } else if ("quest_suhoor_fajr".equals(quest.id) && isSuhoorOrFajr) {
                quest.current = Math.min(quest.target, quest.current + 1);
                quest.isCompleted = (quest.current >= quest.target);
            } else if ("quest_flow_state".equals(quest.id) && isFlowState) {
                quest.current = 1;
                quest.isCompleted = true;
            }
        }

        // Update History Log
        String today = getTodayDate();
        state.historyLog.put(today, state.todayCount);

        saveState();
        return true;
    }

    public synchronized boolean consumeSeasonResetNotice() {
        boolean v = pendingSeasonResetNotice;
        pendingSeasonResetNotice = false;
        return v;
    }

    public synchronized int getRapidTapCounter() {
        return rapidTapCounter;
    }

    public static int calculateStage(long count) {
        float cont = com.midrar.app.cinema.CinemaRenderer.computeContinuousStageProgress(count);
        return Math.max(1, Math.min(com.midrar.app.cinema.CinemaRenderer.MAX_STAGE, (int) Math.floor(cont) + 1));
    }

    /** Returns Dhikr progress within the current Oasis cycle. */
    public synchronized long getOasisCycleProgress() {
        return Math.max(0L, state.totalIstighfar - state.oasisCycleStartTotal);
    }

    /** Restarts the visual desert growth cycle while preserving lifetime Dhikr and medals. */
    public synchronized void startNewDesertCycle() {
        state.oasisCycleStartTotal = state.totalIstighfar;
        state.oasisStage = 1;
        state.hasClaimedCurrentCycleMedal = false;
        state.isThirsty = false;
        state.revivalTapProgress = 0;
        saveStateSync();
    }

    /**
     * Tree health from 1.0 (thriving) down to 0.15 (nearly dry).
     * Full health for 30h after the last tap, then fades smoothly over ~5 days.
     * Never goes fully to zero: the seed always survives and returns when watered.
     */
    public synchronized float getVitality() {
        if (isWilted()) {
            float progress = Math.min(1.0f, state.revivalTapProgress / 33.0f);
            return 0.35f + 0.55f * progress;
        }
        return vitalityFor(state.lastTapTimestamp);
    }

    public static float vitalityFor(long lastTapTimestamp) {
        if (lastTapTimestamp == 0) return 1.0f;
        float hours = (System.currentTimeMillis() - lastTapTimestamp) / 3600000.0f;
        if (hours <= 12.0f) return 1.0f;
        float t = Math.min(1.0f, (hours - 12.0f) / 36.0f);
        t = t * t * (3.0f - 2.0f * t);
        return 1.0f - 0.85f * t;
    }

    /** Age of the tree in days (planting day counts as day 1). */
    public synchronized int getTreeAgeDays() {
        if (state.plantedDate == null || state.plantedDate.isEmpty()) return 0;
        long d = getDaysDifference(state.plantedDate, getTodayDate());
        return (int) Math.max(0, d) + 1;
    }

    public static String getStageName(int stage) {
        if (stage <= 35)  return "أرض تنتظر الغيث";
        if (stage <= 80)  return "بذرة ترتوي بالماء";
        if (stage <= 135) return "انشقاق البذرة وبزوغ البرعم";
        if (stage <= 195) return "نبتة خضراء وأوراق ندية";
        if (stage <= 250) return "شجرة وارفة وأزهار برية";
        if (stage <= 310) return "شجرة مثمرة بالتفاح والبرتقال";
        if (stage <= 385) return "توسّع الخضرة في الصحراء";
        if (stage <= 465) return "غرس البساتين وتدفّق الأنهار";
        if (stage <= 545) return "واحة كبرى عامرة بالزهور";
        if (stage <= 598) return "جنات وعيون مباركة (١٥ ألف)";
        if (stage <= 670) return "المرحلة ٢: وضع أساسات المسجد المبارك 🕌";
        if (stage <= 748) return "المرحلة ٢: تشييد الصحن الرخامي والأعمدة 🏛️";
        if (stage <= 825) return "المرحلة ٢: بناء الأقواس العربية والجدران";
        if (stage <= 898) return "المرحلة ٢: ارتفاع المئذنة العربية والشرفات";
        if (stage <= 975) return "المرحلة ٢: تشييد القبة البيضاء والقباب";
        if (stage <= 1048) return "المرحلة ٢: رفع الهلال الذهبي وازدهار الصحن ✨";
        if (stage <= 1160) return "المرحلة ٢: إطلالة المسجد وسط الواحة والنهر 🌿";
        return "اكتمال المسجد المبارك — إنجاز ١٠٠,٠٠٠ ذكر 🕌🏅";
    }

    public synchronized boolean isWilted() {
        if (state.isThirsty) return true;
        if (state.lastTapTimestamp == 0) return false;
        long elapsedHours = (System.currentTimeMillis() - state.lastTapTimestamp) / (1000L * 3600L);
        if (elapsedHours >= 12) {
            state.isThirsty = true;
            return true;
        }
        return false;
    }

    public synchronized void addDua(String text, String category) {
        String id = "dua_" + System.currentTimeMillis();
        DuaItem item = new DuaItem(id, text, category, System.currentTimeMillis());
        if (state.duas.isEmpty()) {
            item.isPinned = true;
        }
        state.duas.add(0, item);
        saveState();
    }

    public synchronized void togglePinDua(String duaId) {
        for (DuaItem item : state.duas) {
            if (item.id.equals(duaId)) {
                item.isPinned = !item.isPinned;
            } else {
                item.isPinned = false; // Only one active pinned intention
            }
        }
        saveState();
    }

    public synchronized void markDuaAnswered(String duaId) {
        for (DuaItem item : state.duas) {
            if (item.id.equals(duaId)) {
                item.isAnswered = true;
                item.answeredAt = System.currentTimeMillis();
                item.isPinned = false;
                break;
            }
        }
        saveState();
    }

    public synchronized void deleteDua(String duaId) {
        state.duas.removeIf(d -> d.id.equals(duaId));
        saveState();
    }

    public synchronized DuaItem getPinnedDua() {
        for (DuaItem item : state.duas) {
            if (item.isPinned && !item.isAnswered) {
                return item;
            }
        }
        if (!state.duas.isEmpty()) {
            for (DuaItem item : state.duas) {
                if (!item.isAnswered) return item;
            }
        }
        return null;
    }

    public synchronized void setActiveDhikr(String dhikrId) {
        state.activeDhikrId = dhikrId;
        state.selectedFormulaId = dhikrId;
        saveState();
    }

    public synchronized void addCustomDhikr(String text, String meaning) {
        String id = "custom_" + System.currentTimeMillis();
        DhikrItem item = new DhikrItem(id, DhikrLibrary.CAT_CUSTOM, text, "«دعاء وذكر خاص بك.. أخلص فيه النية وتضرع لربك»", meaning, "ذكر شخصي", 100, true);
        if (state.customDhikrs == null) state.customDhikrs = new ArrayList<>();
        state.customDhikrs.add(item);
        state.activeDhikrId = id;
        state.selectedFormulaId = id;
        saveState();
    }

    public synchronized boolean unlockOasisItem(String itemId, int cost) {
        if (state.raindropsCurrency >= cost && !state.unlockedItemIds.contains(itemId)) {
            state.raindropsCurrency -= cost;
            state.unlockedItemIds.add(itemId);
            state.activeItemIds.add(itemId);
            saveState();
            return true;
        }
        return false;
    }

    public synchronized void toggleOasisItem(String itemId) {
        if (!state.unlockedItemIds.contains(itemId)) return;
        if (state.activeItemIds.contains(itemId)) {
            state.activeItemIds.remove(itemId);
        } else {
            state.activeItemIds.add(itemId);
        }
        saveState();
    }

    public synchronized void claimQuestReward(String questId) {
        for (QuestItem q : state.dailyQuests) {
            if (q.id.equals(questId) && q.isCompleted && !q.isClaimed) {
                q.isClaimed = true;
                state.raindropsCurrency += q.rewardRaindrops;
                saveState();
                break;
            }
        }
    }

    public synchronized void contributeGrandOasis(int amount) {
        state.grandOasisContributions += amount;
        saveState();
    }

    public synchronized String exportBackupBase64() {
        String json = gson.toJson(state);
        return Base64.encodeToString(json.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    public synchronized boolean importBackupBase64(String encoded) {
        try {
            byte[] bytes = Base64.decode(encoded.trim(), Base64.NO_WRAP);
            String json = new String(bytes, StandardCharsets.UTF_8);
            AppState imported = gson.fromJson(json, AppState.class);
            if (imported != null && imported.totalIstighfar >= 0) {
                state = imported;
                saveStateSync();
                return true;
            }
        } catch (Exception e) {
            // failed
        }
        return false;
    }

    public synchronized void resetAll() {
        state = new AppState();
        state.lastActiveDate = getTodayDate();
        state.lastTapTimestamp = System.currentTimeMillis();
        state.anonymousAlias = generateArabicAlias();
        state.settings.hasSeenDedication = true;
        initDefaultQuests();
        saveStateSync();
    }

    private void initDefaultQuests() {
        state.dailyQuests.clear();
        state.dailyQuests.add(new QuestItem("quest_daily_goal", "سُقيا اليوم المبارك", "أكمل وردك اليومي المحدد من الاستغفار", state.dailyGoal, 50));
        state.dailyQuests.add(new QuestItem("quest_suhoor_fajr", "استغفار الأسحار والفجر", "استغفر في وقت التنزل الإلهي (بين ٣:٠٠ ص و ٦:٣٠ ص)", 33, 40));
        state.dailyQuests.add(new QuestItem("quest_flow_state", "غيث مدرار بحضور قلب", "ادخل في حالة الغيث المدرار لمدة ٢٠ ثانية متواصلة", 1, 60));
    }

    public static String getTodayDate() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        return sdf.format(new Date());
    }

    private static long getDaysDifference(String dateStr1, String dateStr2) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date d1 = sdf.parse(dateStr1);
            Date d2 = sdf.parse(dateStr2);
            if (d1 != null && d2 != null) {
                long diff = d2.getTime() - d1.getTime();
                return diff / (1000 * 60 * 60 * 24);
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private static String generateArabicAlias() {
        String[] titles = {
            "مستغفر بالأسحار", "غارس النور", "ساقي الواحة", "راجي عفو ربه",
            "مسبح بالغداة", "صاحب السكينة", "عابد أوّاه", "منيب إلى ربه", "مبتغي الغيث"
        };
        int randIdx = (int) (Math.random() * titles.length);
        int randNum = 100 + (int) (Math.random() * 899);
        return titles[randIdx] + " #" + randNum;
    }
}
