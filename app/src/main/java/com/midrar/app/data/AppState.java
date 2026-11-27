package com.midrar.app.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AppState {
    public long totalIstighfar = 0;
    public int todayCount = 0;
    public int dailyGoal = 100;
    public int currentStreak = 1;
    public int longestStreak = 1;
    public String lastActiveDate = "";
    public long lastTapTimestamp = 0;
    public int raindropsCurrency = 0;

    // Gentle thirst revival progress (0..33 taps to wash away dry-amber state)
    public int revivalTapProgress = 0;
    public boolean isThirsty = false;

    // Tree memory: when it was planted and how many distinct days it was watered
    public String plantedDate = "";
    public long firstTapTimestamp = 0;
    public int activeDaysCount = 0;

    public String selectedFormulaId = "istighfar_1";
    public List<String> unlockedFormulaIds = new ArrayList<>();

    // Expanded Open Dhikr Library & Individual Tracking
    public String activeDhikrId = "istighfar_1";
    public Map<String, Long> dhikrLifetimeCounts = new HashMap<>();
    public List<DhikrItem> customDhikrs = new ArrayList<>();

    // Daily Worship & Habit Tracker Log: yyyy-MM-dd -> (habitKey -> done)
    public Map<String, Map<String, Boolean>> dailyHabitsLog = new HashMap<>();

    public int oasisStage = 1;
    public long oasisCycleStartTotal = 0;
    public int completedCyclesCount = 0;
    public boolean hasClaimedCurrentCycleMedal = false;
    public boolean hasUnlockedMosqueChapter = false;
    public int seasonVersion = 0;
    public List<String> unlockedItemIds = new ArrayList<>();
    public List<String> activeItemIds = new ArrayList<>();

    public List<QuestItem> dailyQuests = new ArrayList<>();
    public List<String> unlockedAchievementIds = new ArrayList<>();
    public Map<String, Integer> historyLog = new HashMap<>();

    public List<DuaItem> duas = new ArrayList<>();
    public String anonymousAlias = "";
    public String userId = "";
    public String userName = "";
    public int userAge = 0;
    public String userGender = "male"; // "male" or "female"
    public String profilePhotoPath = "";
    public boolean hasCompletedOnboarding = false;
    public int grandOasisContributions = 0;

    public AppSettings settings = new AppSettings();

    public AppState() {
        unlockedFormulaIds.add("astaghfirullah");
    }
}
