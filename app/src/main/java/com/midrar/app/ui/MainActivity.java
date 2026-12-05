package com.midrar.app.ui;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Switch;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import com.midrar.app.R;
import com.midrar.app.audio.BackgroundVoiceDhikrService;
import com.midrar.app.audio.NativeHaptics;
import com.midrar.app.audio.ProceduralAudioEngine;
import com.midrar.app.audio.VoiceDhikrEngine;
import com.midrar.app.cinema.CinemaGLSurfaceView;
import com.midrar.app.data.AppState;
import com.midrar.app.data.DhikrItem;
import com.midrar.app.data.DhikrLibrary;
import com.midrar.app.data.DuaItem;
import com.midrar.app.data.FormulaItem;
import com.midrar.app.data.OasisItem;
import com.midrar.app.data.HabitTrackerManager;
import com.midrar.app.data.PrayerTimeCalculator;
import com.midrar.app.data.StorageManager;
import com.midrar.app.notifications.NotificationScheduler;
import com.midrar.app.share.StoryCardGenerator;
import com.midrar.app.sync.LeaderboardManager;
import com.midrar.app.sync.RemoteConfigManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.app.TimePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.text.Editable;
import android.text.TextWatcher;
import com.midrar.app.data.QuranRepository;
import com.midrar.app.widget.MidrarOasisWidgetProvider;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private StorageManager storageManager;
    private ProceduralAudioEngine audioEngine;
    private NativeHaptics haptics;
    private VoiceDhikrEngine voiceDhikrEngine;
    private static final int REQ_RECORD_AUDIO = 102;
    private static final int REQ_LOCATION = 104;
    private static final int REQ_BG_VOICE_PERMS = 105;
    private AppState state;

    // Main UI Containers & Overlays
    private FrameLayout flTabContent;
    private FrameLayout flEyesFreeOverlay;
    private View flPostRainDuaOverlay;
    private TextView tvEyesFreeCounter;
    private TextView tvPostRainDuaText;
    private Button btnPostRainDuaDone;

    // Bottom Navigation Elements
    private LinearLayout btnNavOasis;
    private LinearLayout btnNavQuests;
    private LinearLayout btnNavLeaderboard;
    private LinearLayout btnNavImpact;
    private LinearLayout btnNavStats;
    private ImageView ivNavOasis, ivNavQuests, ivNavLeaderboard, ivNavImpact, ivNavStats;
    private TextView tvNavOasis, tvNavQuests, tvNavLeaderboard, tvNavImpact, tvNavStats;

    // Tab Views (Cached in memory for instant switching)
    private View tabOasisView;
    private View tabQuestsView;
    private View tabLeaderboardView;
    private View tabImpactView;
    private View tabStatsView;
    private int currentTabIndex = 0;
    private String selectedHabitDateKey = HabitTrackerManager.getTodayKey();
    private boolean showingDhikrSubTab = false;
    private int lastTabIndex = -1;

    // Oasis Tab Views
    private CinemaGLSurfaceView cinemaGlView;
    private View topHudBar;
    private View topCounterIsland;
    private View bottomNavBar;
    private ImageButton fabMidrarAi;
    private ImageView pendingAvatarPreview;
    private ActivityResultLauncher<String> photoPickerLauncher;
    private View llCounterBadge;
    private boolean isGlResumed = false;
    private Bitmap cachedOasisFrame;
    private int systemTopInsetPx = 0;
    private int systemBottomInsetPx = 0;
    private TextView tvHudStreak, tvHudRaindrops, tvHudGoal;
    private ImageButton btnToggleAudio;
    private TextView btnToggleVolumeMode, btnEnterEyesFree, btnToggleVoiceDhikr, btnBgVoiceDhikr, tvVoiceDhikrBanner, tvFridaySalawatPill;
    private boolean bgVoiceReceiverRegistered = false;
    private final BroadcastReceiver bgVoiceReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            if (BackgroundVoiceDhikrService.ACTION_VOICE_DHIKR_COUNTED.equals(intent.getAction())) {
                state = storageManager.getState();
                updateOasisTab();
            } else if (BackgroundVoiceDhikrService.ACTION_BG_VOICE_STATE_CHANGED.equals(intent.getAction())) {
                updateBgVoiceButton();
            }
        }
    };
    private TextView tvMindfulSpamPill, tvWiltedBanner, tvFlowStateBanner, tvActiveIntentionPill;
    private TextView tvSelectedFormulaPill, tvBtnDhikrInfo, tvOasisCounter, tvStageProgressLabel;

    // Flow State & Inactivity Engine
    private final Handler flowHandler = new Handler(Looper.getMainLooper());
    private boolean isFlowStateActive = false;
    private long flowStateStartTime = 0;
    private int consecutiveSteadyTaps = 0;
    private long lastTapTimestamp = 0;

    // Auto-Focus Zen Mode Engine
    private final Handler zenHandler = new Handler(Looper.getMainLooper());
    private boolean isZenModeActive = false;
    private int continuousTapCount = 0;
    private final Runnable exitZenRunnable = this::exitZenMode;

    // Eyes-Free double tap detector
    private long lastEyesFreeTapTime = 0;

    @Override
    protected void attachBaseContext(Context newBase) {
        android.content.res.Configuration config = new android.content.res.Configuration(
                newBase.getResources().getConfiguration());
        // Clamp Android system fontScale so phones set to Large/Huge system text
        // (Huawei, Samsung, Redmi, etc.) stay balanced, readable, and never overflow cards or Mushaf.
        if (config.fontScale > 1.05f) {
            config.fontScale = 1.05f;
        } else if (config.fontScale < 0.92f) {
            config.fontScale = 0.92f;
        }
        super.attachBaseContext(newBase.createConfigurationContext(config));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }

        // Core singletons (loaded early so Day/Night theme applies cleanly before inflation)
        storageManager = StorageManager.getInstance(this);
        state = storageManager.getState();
        applySavedThemeMode(state.settings != null ? state.settings.themeMode : "light");
        String effTheme = getEffectiveAccentTheme();
        if ("rose".equals(effTheme)) {
            setTheme(R.style.Theme_Midrar_Female);
        } else if ("blue".equals(effTheme)) {
            setTheme(R.style.Theme_Midrar_Blue);
        } else if ("sand".equals(effTheme)) {
            setTheme(R.style.Theme_Midrar_Sand);
        }
        LeaderboardManager.ensureUserId(state);
        LeaderboardManager.syncUserScoreQuietly(this, state);
        RemoteConfigManager.checkRemoteAdminUpdates(this);

        photoPickerLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) {
                String savedPath = saveAvatarLocally(uri);
                if (savedPath != null) {
                    state.profilePhotoPath = savedPath;
                    storageManager.saveStateSync();
                    if (pendingAvatarPreview != null) {
                        applyAvatarToView(pendingAvatarPreview, savedPath);
                    }
                    updateStatsTab();
                }
            }
        });

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_main);

        audioEngine = ProceduralAudioEngine.getInstance();
        audioEngine.init(this);
        haptics = NativeHaptics.getInstance(this);
        haptics.setEnabled(state.settings == null || state.settings.hapticsEnabled);
        initVoiceDhikrEngine();

        initChannelsAndWidgets();
        QuranRepository.preloadAsync(this);
        checkAndShowMosqueChapterTransition();
        if (storageManager.consumeSeasonResetNotice()) {
            Toast.makeText(this, "🕌 بدأ الموسم الجديد لرحلة الـ ١٠٠,٠٠٠ وبناء المسجد المبارك — بالتوفيق للجميع!", Toast.LENGTH_LONG).show();
        }
        requestOrRefreshAutoLocation(false);
        initMainViews();
        setupBottomNavigation();
        initTabViews();
        setupEdgeToEdgeInsets();

        // Show Oasis Tab by default
        selectTab(0);

        // First launch onboarding (Welcome, Verses, Feature Tour, Profile Setup)
        if (!state.hasCompletedOnboarding) {
            showProfileDialog(false, null);
        }
    }

    private void initChannelsAndWidgets() {
        NotificationScheduler.initChannels(this);
        NotificationScheduler.rescheduleAll(this);
        MidrarOasisWidgetProvider.updateAllWidgets(this);
    }

    private void initMainViews() {
        flTabContent = findViewById(R.id.fl_tab_content);
        flEyesFreeOverlay = findViewById(R.id.fl_eyes_free_overlay);
        flPostRainDuaOverlay = findViewById(R.id.fl_post_rain_dua_overlay);
        tvEyesFreeCounter = findViewById(R.id.tv_eyes_free_counter);
        tvPostRainDuaText = findViewById(R.id.tv_post_rain_dua_text);
        btnPostRainDuaDone = findViewById(R.id.btn_post_rain_dua_done);

        bottomNavBar = findViewById(R.id.bottom_nav_bar);
        fabMidrarAi = findViewById(R.id.fab_midrar_ai);
        if (fabMidrarAi != null) {
            float fd = getResources().getDisplayMetrics().density;
            GradientDrawable fabBg = new GradientDrawable();
            fabBg.setShape(GradientDrawable.OVAL);
            fabBg.setColor(Color.parseColor("#E610261F"));
            fabBg.setStroke((int) (1.5f * fd), Color.parseColor("#34D399"));
            fabMidrarAi.setBackground(fabBg);
            fabMidrarAi.setOnClickListener(v -> {
                haptics.gentleTick();
                MidrarAiDialog.showHeartHelper(MainActivity.this, state, suggestedDhikr -> {
                    Toast.makeText(MainActivity.this, "🌿 ذكرك المقترح: " + suggestedDhikr, Toast.LENGTH_LONG).show();
                    selectTab(0);
                });
            });
        }
        btnNavOasis = findViewById(R.id.btn_nav_oasis);
        btnNavQuests = findViewById(R.id.btn_nav_quests);
        btnNavLeaderboard = findViewById(R.id.btn_nav_leaderboard);
        btnNavImpact = findViewById(R.id.btn_nav_impact);
        btnNavStats = findViewById(R.id.btn_nav_stats);

        ivNavOasis = findViewById(R.id.iv_nav_oasis);
        ivNavQuests = findViewById(R.id.iv_nav_quests);
        ivNavLeaderboard = findViewById(R.id.iv_nav_leaderboard);
        ivNavImpact = findViewById(R.id.iv_nav_impact);
        ivNavStats = findViewById(R.id.iv_nav_stats);

        tvNavOasis = findViewById(R.id.tv_nav_oasis);
        tvNavQuests = findViewById(R.id.tv_nav_quests);
        tvNavLeaderboard = findViewById(R.id.tv_nav_leaderboard);
        tvNavImpact = findViewById(R.id.tv_nav_impact);
        tvNavStats = findViewById(R.id.tv_nav_stats);

        // Eyes Free Overlay Tap Listeners
        flEyesFreeOverlay.setOnClickListener(v -> {
            long now = System.currentTimeMillis();
            if (now - lastEyesFreeTapTime < 400) {
                // Double tap detected: Exit eyes-free mode
                exitEyesFreeMode();
                return;
            }
            lastEyesFreeTapTime = now;
            handleIstighfarTap(-1, -1);
        });

        // Post-Rain Dua Done Button
        btnPostRainDuaDone.setOnClickListener(v -> {
            flPostRainDuaOverlay.setVisibility(View.GONE);
            haptics.lightTap();
        });
    }

    private void setupBottomNavigation() {
        btnNavOasis.setOnClickListener(v -> { wakeGlassChrome(); animateSpringBounce(v, 0.92f); selectTab(0); });
        btnNavQuests.setOnClickListener(v -> { wakeGlassChrome(); animateSpringBounce(v, 0.92f); selectTab(1); });
        btnNavLeaderboard.setOnClickListener(v -> { wakeGlassChrome(); animateSpringBounce(v, 0.92f); selectTab(2); });
        btnNavImpact.setOnClickListener(v -> { wakeGlassChrome(); animateSpringBounce(v, 0.92f); selectTab(3); });
        btnNavStats.setOnClickListener(v -> { wakeGlassChrome(); animateSpringBounce(v, 0.92f); selectTab(4); });
    }

    private boolean tabsMountedInContainer = false;

    private void ensureAllTabsMounted() {
        if (tabsMountedInContainer || flTabContent == null) return;
        tabsMountedInContainer = true;
        flTabContent.removeAllViews();
        View[] allTabs = {tabOasisView, tabQuestsView, tabLeaderboardView, tabImpactView, tabStatsView};
        for (int t = 0; t < allTabs.length; t++) {
            View v = allTabs[t];
            if (v != null) {
                if (v.getParent() instanceof ViewGroup) {
                    ((ViewGroup) v.getParent()).removeView(v);
                }
                v.setVisibility(t == 0 ? View.VISIBLE : View.GONE);
                flTabContent.addView(v, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }
    }

    private void selectTab(int index) {
        ensureAllTabsMounted();
        currentTabIndex = index;
        lastTabIndex = index;

        int activeColor = getAccentColor();
        int inactiveColor = ContextCompat.getColor(this, R.color.text_secondary);

        ivNavOasis.setColorFilter(index == 0 ? activeColor : inactiveColor);
        tvNavOasis.setTextColor(index == 0 ? activeColor : inactiveColor);

        ivNavQuests.setColorFilter(index == 1 ? activeColor : inactiveColor);
        tvNavQuests.setTextColor(index == 1 ? activeColor : inactiveColor);

        ivNavLeaderboard.setColorFilter(index == 2 ? activeColor : inactiveColor);
        tvNavLeaderboard.setTextColor(index == 2 ? activeColor : inactiveColor);

        ivNavImpact.setColorFilter(index == 3 ? activeColor : inactiveColor);
        tvNavImpact.setTextColor(index == 3 ? activeColor : inactiveColor);

        ivNavStats.setColorFilter(index == 4 ? activeColor : inactiveColor);
        tvNavStats.setTextColor(index == 4 ? activeColor : inactiveColor);

        // Keep tabOasisView ALWAYS VISIBLE underneath so GLSurfaceView NEVER destroys its surface (0ms return, zero black frame!)
        if (tabOasisView != null) tabOasisView.setVisibility(View.VISIBLE);
        if (tabQuestsView != null) tabQuestsView.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        if (tabLeaderboardView != null) tabLeaderboardView.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        if (tabImpactView != null) tabImpactView.setVisibility(index == 3 ? View.VISIBLE : View.GONE);
        if (tabStatsView != null) tabStatsView.setVisibility(index == 4 ? View.VISIBLE : View.GONE);
        applyTabletSideMargins();
        if (fabMidrarAi != null) fabMidrarAi.setVisibility((index == 0 || index == 1 || index == 3) ? View.VISIBLE : View.GONE);

        if (cinemaGlView != null) {
            cinemaGlView.setRenderMode(index == 0
                    ? android.opengl.GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    : android.opengl.GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        }

        if (index != 0) {
            zenHandler.removeCallbacks(exitZenRunnable);
            if (bottomNavBar != null) bottomNavBar.animate().alpha(1.0f).setDuration(150).start();
        }

        switch (index) {
            case 0:
                updateOasisTab();
                scheduleOasisFrameSnapshot(1200);
                scheduleZenGlassSleep();
                break;
            case 1:
                updateQuestsTab();
                break;
            case 2:
                updateLeaderboardTab();
                break;
            case 3:
                updateImpactTab();
                break;
            case 4:
                updateStatsTab();
                break;
        }
    }

    // =========================================================================
    // TAB INITIALIZATION
    // =========================================================================

    private void initTabViews() {
        LayoutInflater inflater = LayoutInflater.from(this);

        // Tab 1: Oasis
        tabOasisView = inflater.inflate(R.layout.view_tab_oasis, flTabContent, false);
        cinemaGlView = tabOasisView.findViewById(R.id.cinema_gl_view);
        topHudBar = tabOasisView.findViewById(R.id.top_hud_bar);
        topCounterIsland = tabOasisView.findViewById(R.id.top_counter_island);
        llCounterBadge = tabOasisView.findViewById(R.id.ll_counter_badge);
        if (topCounterIsland != null) topCounterIsland.setOnClickListener(v -> wakeGlassChrome());
        tvHudStreak = tabOasisView.findViewById(R.id.tv_hud_streak);
        tvHudRaindrops = tabOasisView.findViewById(R.id.tv_hud_raindrops);
        tvHudGoal = tabOasisView.findViewById(R.id.tv_hud_goal);
        btnToggleAudio = tabOasisView.findViewById(R.id.btn_toggle_audio);
        btnToggleVolumeMode = tabOasisView.findViewById(R.id.btn_toggle_volume_mode);
        btnEnterEyesFree = tabOasisView.findViewById(R.id.btn_enter_eyes_free);
        btnToggleVoiceDhikr = tabOasisView.findViewById(R.id.btn_toggle_voice_dhikr);
        btnBgVoiceDhikr = tabOasisView.findViewById(R.id.btn_bg_voice_dhikr);
        tvVoiceDhikrBanner = tabOasisView.findViewById(R.id.tv_voice_dhikr_banner);
        tvFridaySalawatPill = tabOasisView.findViewById(R.id.tv_friday_salawat_pill);
        tvMindfulSpamPill = tabOasisView.findViewById(R.id.tv_mindful_spam_pill);
        tvWiltedBanner = tabOasisView.findViewById(R.id.tv_wilted_banner);
        tvFlowStateBanner = tabOasisView.findViewById(R.id.tv_flow_state_banner);
        tvActiveIntentionPill = tabOasisView.findViewById(R.id.tv_active_intention_pill);
        tvSelectedFormulaPill = tabOasisView.findViewById(R.id.tv_selected_formula_pill);
        tvBtnDhikrInfo = tabOasisView.findViewById(R.id.tv_btn_dhikr_info);
        tvOasisCounter = tabOasisView.findViewById(R.id.tv_oasis_counter);
        tvStageProgressLabel = tabOasisView.findViewById(R.id.tv_stage_progress_label);

        // Hardware-Accelerated OpenGL ES 2.0 Cinema Engine Interaction
        if (cinemaGlView != null) {
            cinemaGlView.setOnOasisTapListener(this::handleIstighfarTap);
        }

        // Tap on giant counter in pod also counts
        if (tvOasisCounter != null) {
            tvOasisCounter.setOnClickListener(v -> handleIstighfarTap(-1, -1));
        }

        btnToggleAudio.setOnClickListener(v -> {
            wakeGlassChrome();
            boolean nextMute = !audioEngine.isMuted();
            audioEngine.setMuted(nextMute);
            state.settings.soundEnabled = !nextMute;
            storageManager.saveState();
            updateAudioToggleIcon(nextMute);
            Toast.makeText(this, nextMute ? "تم كتم الصوت 🔇" : "تم تشغيل الصوت 🔊", Toast.LENGTH_SHORT).show();
        });

        btnToggleVolumeMode.setOnClickListener(v -> {
            state.settings.volumeButtonMode = !state.settings.volumeButtonMode;
            storageManager.saveState();
            btnToggleVolumeMode.setText(state.settings.volumeButtonMode ? "زر الصوت: مفعل 🟢" : "زر الصوت: معطل");
            Toast.makeText(this, state.settings.volumeButtonMode ? "يمكنك الآن الاستغفار عبر أزرار رفع وخفض الصوت" : "تم تعطيل الاستغفار بأزرار الصوت", Toast.LENGTH_SHORT).show();
        });

        btnEnterEyesFree.setOnClickListener(v -> enterEyesFreeMode());
        if (btnToggleVoiceDhikr != null) {
            btnToggleVoiceDhikr.setOnClickListener(v -> toggleVoiceDhikrListening());
        }
        if (btnBgVoiceDhikr != null) {
            btnBgVoiceDhikr.setOnClickListener(v -> toggleBgVoiceDhikr());
            updateBgVoiceButton();
        }

        tvSelectedFormulaPill.setOnClickListener(v -> {
            wakeGlassChrome();
            FormulaBottomSheet.show(this, formula -> updateOasisTab());
        });

        if (tvBtnDhikrInfo != null) {
            tvBtnDhikrInfo.setOnClickListener(v -> {
                String activeId = state.activeDhikrId != null ? state.activeDhikrId : "istighfar_1";
                DhikrVirtueBottomSheet.show(this, activeId);
            });
        }

        tvActiveIntentionPill.setOnClickListener(v -> {
            wakeGlassChrome();
            DuaBottomSheet.show(this, this::updateOasisTab);
        });

        // Stage progress label is purely informative (NO reset prompt during dhikr!)

        // Tab 2: Quests & Dhikr Library
        tabQuestsView = inflater.inflate(R.layout.view_tab_quests, flTabContent, false);

        // Tab 3 (Center): Global Leaderboard
        tabLeaderboardView = inflater.inflate(R.layout.view_tab_leaderboard, flTabContent, false);

        // Tab 4: Impact & Dua Corner
        tabImpactView = inflater.inflate(R.layout.view_tab_impact, flTabContent, false);

        // Tab 4: Stats & Settings
        tabStatsView = inflater.inflate(R.layout.view_tab_stats, flTabContent, false);
    }

    // =========================================================================
    // CORE TAP LOGIC & FLOW STATE & ZEN MODE
    // =========================================================================

    private void handleIstighfarTap(float tapX, float tapY) {
        int effect = (state != null && state.settings != null && state.settings.reactiveDhikrEffects)
                ? resolveDhikrEffectType(state.activeDhikrId) : 0;
        handleIstighfarTap(tapX, tapY, effect);
    }

    private void handleIstighfarTap(float tapX, float tapY, int effectType) {
        long now = System.currentTimeMillis();
        boolean success = storageManager.performIstighfar(now, isFlowStateActive);

        if (!success) {
            // Anti-spam rhythm warning triggered (< 280ms)
            tvMindfulSpamPill.setVisibility(View.VISIBLE);
            flowHandler.removeCallbacks(hideSpamPillRunnable);
            flowHandler.postDelayed(hideSpamPillRunnable, 2200);
            return;
        }

        tvMindfulSpamPill.setVisibility(View.GONE);

        // Audio and haptic feedback (with distinct eyes-free completion vibrations)
        audioEngine.playDropSound();
        if (state.dailyGoal > 0 && state.todayCount == state.dailyGoal) {
            haptics.goalCompletedPattern();
            audioEngine.playChime(true);
            Toast.makeText(this, isFemaleMode()
                    ? "تقبل الله! أتممتِ هدف الاستغفار اليومي (" + state.dailyGoal + ") ✨"
                    : "تقبل الله! أتممت هدف الاستغفار اليومي (" + state.dailyGoal + ") ✨", Toast.LENGTH_LONG).show();
        } else if (state.todayCount > 0 && state.todayCount % 100 == 0) {
            haptics.hundredMilestonePattern();
            audioEngine.playHarmonicChime();
        } else if (state.todayCount > 0 && state.todayCount % 33 == 0) {
            haptics.mediumPulse();
            audioEngine.playHarmonicChime();
        } else {
            haptics.lightTap();
        }

        // OpenGL ES Cinema Engine rain-on-lens impulse & radial water ripple
        if (cinemaGlView != null) {
            cinemaGlView.onValidTap(tapX, tapY, effectType);
        }
        if (llCounterBadge != null) {
            animateSpringBounce(llCounterBadge, 1.12f);
        }
        if (state.todayCount % 5 == 0) {
            scheduleOasisFrameSnapshot(350);
        }

        // Stage-up / 33-tap revival emerald-gold light wave
        int stageUp = storageManager.consumeStageUp();
        boolean revived = storageManager.consumeRevive();
        if (stageUp > 0 || revived) {
            int shownStage = stageUp > 0 ? stageUp : storageManager.getState().oasisStage;
            if (revived) {
                haptics.goalCompletedPattern();
                audioEngine.playChime(true);
            }
            if (revived || stageUp == 36 || stageUp == 81 || stageUp == 136 || stageUp == 196 || stageUp == 251 || stageUp == 311 || stageUp == 386 || stageUp == 466 || stageUp == 546 || stageUp == 598 || stageUp == 599 || stageUp == 749 || stageUp == 899 || stageUp == 1049 || stageUp == 1192) {
                String msg = stageUp > 0
                        ? "🌳 " + StorageManager.getStageName(stageUp)
                        : "🌿 عادت الحياة لواحتك.. بارك الله فيك";
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        }

        // Chapter 2 Transition Celebration at 15,000 Dhikr -> Building the Blessed Mosque
        checkAndShowMosqueChapterTransition();

        // 100,000-Dhikr Mosque Completion Golden Medal (🏅) & Summary Share
        if (storageManager.consumeCycleComplete()) {
            haptics.celebrationPulse();
            audioEngine.playChime(true);
            LeaderboardManager.syncUserScoreQuietly(this, state);
            String title = "🕌🏅 أتممت رحلة الـ ١٠٠,٠٠٠ ذكر وبناء المسجد المبارك!";
            String msg = isFemaleMode()
                    ? "مبارك لكِ! أتممتِ ١٠٠,٠٠٠ ذكر واكتمل بناء المسجد المبارك وسط واحتكِ وحصلتِ على وسام 🏅" + formatArabic(state.completedCyclesCount) + " في بروفايلكِ والتصنيف العالمي ✨"
                    : "مبارك لك! أتممت ١٠٠,٠٠٠ ذكر واكتمل بناء المسجد المبارك وسط واحتك وحصلت على وسام 🏅" + formatArabic(state.completedCyclesCount) + " في بروفايلك والتصنيف العالمي ✨";
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage(msg)
                    .setPositiveButton("شارك ملخص الشهر في الستوري 📸", (d, w) -> {
                        if (cinemaGlView != null) {
                            cinemaGlView.captureFrame(frame -> StoryCardGenerator.generateAndShareStory(this, state, frame));
                        } else {
                            StoryCardGenerator.generateAndShareStory(this, state, cachedOasisFrame);
                        }
                    })
                    .setNeutralButton("بدء شهر جديد من الصحراء 🏜️", (d, w) -> {
                        storageManager.startNewDesertCycle();
                        updateOasisTab();
                    })
                    .setNegativeButton("حسناً", null)
                    .show();
        }

        // Auto-Focus Zen Glass Mode: fade chrome to translucent glass during Dhikr
        continuousTapCount++;
        if (continuousTapCount >= 2 && !isZenModeActive) {
            enterZenGlassSleep();
        }
        if (state.totalIstighfar % 10 == 0) {
            LeaderboardManager.syncUserScoreQuietly(this, state);
        RemoteConfigManager.checkRemoteAdminUpdates(this);
        }

        // Flow State detection (steady taps within 2.5s for >= 20s or 15 continuous taps)
        if (lastTapTimestamp != 0 && (now - lastTapTimestamp) <= 2500) {
            consecutiveSteadyTaps++;
            if (flowStateStartTime == 0) flowStateStartTime = now;

            if (consecutiveSteadyTaps >= 15 || (now - flowStateStartTime) >= 20000) {
                if (!isFlowStateActive) {
                    isFlowStateActive = true;
                    tvFlowStateBanner.setVisibility(View.VISIBLE);
                    audioEngine.startRainAmbience();
                    haptics.celebrationPulse();
                }
            }
        } else {
            consecutiveSteadyTaps = 1;
            flowStateStartTime = now;
        }
        lastTapTimestamp = now;

        // Reset flow state auto-exit timer (4 seconds of inactivity)
        flowHandler.removeCallbacks(exitFlowStateRunnable);
        flowHandler.postDelayed(exitFlowStateRunnable, 4000);

        // Daily Goal Completion celebration & Post-Rain Dua reveal
        if (state.todayCount == state.dailyGoal) {
            haptics.celebrationPulse();
            audioEngine.playHarmonicChime();
            showPostRainDuaIfPresent();
        }

        // Update UI counters
        updateOasisTab();

        // Notification permission prompt on Android 13+ after 10 taps
        if (state.totalIstighfar >= 10 && !state.settings.hasPromptedNotifications) {
            requestNotificationPermissionIfNeeded();
        }
    }

    private void enterZenGlassSleep() {
        if (currentTabIndex != 0) return;
        isZenModeActive = true;
        float idleAlpha = 0.70f;
        if (topHudBar != null) topHudBar.animate().alpha(idleAlpha).setDuration(360).start();
        if (topCounterIsland != null) topCounterIsland.animate().alpha(0.76f).setDuration(360).start();
        // Bottom bar stays permanently visible & anchored flush to screen bottom
        if (tvActiveIntentionPill != null) tvActiveIntentionPill.animate().alpha(idleAlpha).setDuration(450).start();
    }

    private void wakeGlassChrome() {
        isZenModeActive = false;
        continuousTapCount = 0;
        if (topHudBar != null) topHudBar.animate().alpha(1.0f).setDuration(180).start();
        if (topCounterIsland != null) topCounterIsland.animate().alpha(1.0f).setDuration(180).start();
        if (bottomNavBar != null) bottomNavBar.animate().alpha(1.0f).setDuration(180).start();
        if (tvActiveIntentionPill != null) tvActiveIntentionPill.animate().alpha(1.0f).setDuration(180).start();
        scheduleZenGlassSleep();
    }

    private void scheduleZenGlassSleep() {
        zenHandler.removeCallbacks(exitZenRunnable);
        if (currentTabIndex == 0) {
            zenHandler.postDelayed(this::enterZenGlassSleep, 3500);
        }
    }

    private void exitZenMode() {
        wakeGlassChrome();
    }

    private final Runnable hideSpamPillRunnable = () -> {
        if (tvMindfulSpamPill != null) {
            tvMindfulSpamPill.setVisibility(View.GONE);
        }
    };

    private final Runnable exitFlowStateRunnable = () -> {
        if (isFlowStateActive) {
            isFlowStateActive = false;
            tvFlowStateBanner.setVisibility(View.GONE);
            audioEngine.stopRainAmbience();
            if (cinemaGlView != null) {
                cinemaGlView.updateState(state, false, storageManager.isWilted());
            }
        }
        consecutiveSteadyTaps = 0;
        flowStateStartTime = 0;
    };

    private void showPostRainDuaIfPresent() {
        DuaItem pinned = storageManager.getPinnedDua();
        if (pinned != null) {
            tvPostRainDuaText.setText("﴿" + pinned.text + "﴾");
            flPostRainDuaOverlay.setVisibility(View.VISIBLE);
        }
    }

    // =========================================================================
    // TAB UPDATES
    // =========================================================================

    private void updateOasisTab() {
        if (tvHudStreak == null) return;

        state = storageManager.getState();
        boolean isWilted = storageManager.isWilted();

        tvHudStreak.setText("🔥 " + formatArabic(state.currentStreak) + " يوم");
        tvHudGoal.setText("🌱 " + formatArabic(state.todayCount) + " / " + formatArabic(state.dailyGoal));
        tvOasisCounter.setText(formatArabic(state.todayCount));
        tvEyesFreeCounter.setText(formatArabic(state.todayCount));

        if (isWilted) {
            int rem = Math.max(1, 33 - state.revivalTapProgress);
            tvWiltedBanner.setText((isFemaleMode() ? "واحتكِ تشتاق للغيث.. لا تنسي ذكر الله، متبقي " : "واحتك تشتاق للغيث.. متبقي ") + formatArabic(rem) + " استغفارة لإحيائها");
            tvWiltedBanner.setVisibility(View.VISIBLE);
        } else {
            tvWiltedBanner.setVisibility(View.GONE);
        }
        tvFlowStateBanner.setVisibility(isFlowStateActive ? View.VISIBLE : View.GONE);

        // Active Dhikr from 100% Unlocked Library
        String activeId = state.activeDhikrId != null ? state.activeDhikrId : "istighfar_1";
        DhikrItem activeDhikr = DhikrLibrary.getDhikrById(this, activeId);
        tvSelectedFormulaPill.setText(activeDhikr.arabicText + " ▾");

        // Active intention dua text
        DuaItem pinned = storageManager.getPinnedDua();
        if (pinned != null) {
            tvActiveIntentionPill.setText("نية الجلسة: " + pinned.text + " 🤲");
            tvActiveIntentionPill.setTextColor(getAccentColor());
        } else {
            tvActiveIntentionPill.setText(isFemaleMode() ? "انوي دعوة لهذه الجلسة 🤲" : getString(R.string.intention_pill));
            tvActiveIntentionPill.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }

        // Volume mode button state
        btnToggleVolumeMode.setText(state.settings.volumeButtonMode ? "زر الصوت: مفعل 🟢" : "زر الصوت: معطل");

        // Audio speaker icon & female/male accent pills
        updateAudioToggleIcon(audioEngine.isMuted());
        tvSelectedFormulaPill.setBackgroundResource(getAccentPillRes());
        tvHudGoal.setTextColor(getAccentColor());
        tvStageProgressLabel.setTextColor(getAccentColor());

        // Blessed Friday Salawat Golden Pill
        if (tvFridaySalawatPill != null) {
            boolean isFriday = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY;
            if (isFriday) {
                tvFridaySalawatPill.setText(isFemaleMode()
                        ? "✨ جمعة مباركة — أكثري من الصلاة على النبي ﷺ"
                        : "✨ جمعة مباركة — أكثر من الصلاة على النبي ﷺ");
                tvFridaySalawatPill.setVisibility(View.VISIBLE);
                tvFridaySalawatPill.setOnClickListener(v -> {
                    storageManager.setActiveDhikr("salat_nabi");
                    haptics.lightTap();
                    updateOasisTab();
                    Toast.makeText(this, "تم تفعيل الصلاة على النبي ﷺ 💛", Toast.LENGTH_SHORT).show();
                });
            } else {
                tvFridaySalawatPill.setVisibility(View.GONE);
            }
        }

        // Clean 1-line stage progress (zero clutter)
        tvStageProgressLabel.setText(getStageDescription(state.oasisStage, storageManager.getOasisCycleProgress()));
        if (voiceDhikrEngine != null && activeDhikr != null) {
            voiceDhikrEngine.setCustomActiveDhikr(activeDhikr.arabicText);
        }

        // Update OpenGL ES 2.0 Cinema Engine
        if (cinemaGlView != null) {
            cinemaGlView.updateState(state, isFlowStateActive, isWilted);
        }
    }

    private void updateQuestsTab() {
        bindHabitSubTabListeners();
        updateHabitSubTabs();
        updateHabitTrackerUI();
        if (tabQuestsView == null) return;
        state = storageManager.getState();

        // 0. Sequential Morning & Evening Adhkar Buttons (Auto-highlighted by time of day)
        TextView btnMorning = tabQuestsView.findViewById(R.id.btn_open_morning_adhkar);
        TextView btnEvening = tabQuestsView.findViewById(R.id.btn_open_evening_adhkar);
        int curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        boolean morningNow = (curHour >= 4 && curHour < 15);
        if (btnMorning != null && btnEvening != null) {
            btnMorning.setBackgroundResource(morningNow ? getAccentPillRes() : R.drawable.bg_pill_dark);
            btnMorning.setTextColor(morningNow ? Color.WHITE : ContextCompat.getColor(this, R.color.text_primary));
            btnEvening.setBackgroundResource(!morningNow ? getAccentPillRes() : R.drawable.bg_pill_dark);
            btnEvening.setTextColor(!morningNow ? Color.WHITE : ContextCompat.getColor(this, R.color.text_primary));

            AdhkarSessionSheet.OnAdhkarTapCallback adhkarCb = new AdhkarSessionSheet.OnAdhkarTapCallback() {
                @Override public void onAdhkarTapped() {
                    audioEngine.playDropSound();
                    haptics.lightTap();
                    storageManager.performIstighfar(System.currentTimeMillis(), false);
                    updateOasisTab();
                }
                @Override public void onSessionCompleted(boolean isMorning) {
                    haptics.celebrationPulse();
                    audioEngine.playHarmonicChime();
                    LeaderboardManager.syncUserScoreQuietly(MainActivity.this, state);
                    updateOasisTab();
                }
            };
            btnMorning.setOnClickListener(v -> new AdhkarSessionSheet(this, true, isFemaleMode(), adhkarCb).show());
            btnEvening.setOnClickListener(v -> new AdhkarSessionSheet(this, false, isFemaleMode(), adhkarCb).show());
        }

        // 1. Add Custom Dhikr Button
        Button btnAddCustom = tabQuestsView.findViewById(R.id.btn_tab_add_custom_dhikr);
        if (btnAddCustom != null) {
            btnAddCustom.setBackgroundResource(getAccentPillRes());
            btnAddCustom.setOnClickListener(v -> showAddCustomDhikrDialog());
        }

        // 2. Populate 100% Unlocked Arabic Dhikr Library
        LinearLayout dhikrContainer = tabQuestsView.findViewById(R.id.ll_dhikr_library_container);
        if (dhikrContainer != null) {
            dhikrContainer.removeAllViews();

            List<DhikrItem> allDhikrs = DhikrLibrary.getAllDefaultDhikrs();
            if (state.customDhikrs != null) {
                allDhikrs.addAll(state.customDhikrs);
            }

            float d = getResources().getDisplayMetrics().density;
            int cardPadH = (int) (14 * d);
            int cardPadV = (int) (11 * d);
            int cardIndex = 0;

            String currentCat = "";
            for (DhikrItem dhikr : allDhikrs) {
                if (!dhikr.category.equals(currentCat)) {
                    currentCat = dhikr.category;
                    TextView tvCat = new TextView(this);
                    tvCat.setText("✨ " + currentCat);
                    tvCat.setTextColor(ContextCompat.getColor(this, R.color.gold_400));
                    tvCat.setTextSize(12.5f);
                    tvCat.setTypeface(null, Typeface.BOLD);
                    tvCat.setPadding(0, (int) (12 * d), 0, (int) (4 * d));
                    dhikrContainer.addView(tvCat);
                }

                boolean isActive = dhikr.id.equals(state.activeDhikrId);
                long lifetime = state.dhikrLifetimeCounts.containsKey(dhikr.id) ? state.dhikrLifetimeCounts.get(dhikr.id) : 0L;

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundResource(isActive ? getAccentPillRes() : R.drawable.bg_card_rounded);
                card.setPadding(cardPadH, cardPadV, cardPadH, cardPadV);
                card.setTag("dhikr_card");

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, (int) (4 * d), 0, (int) (5 * d));
                card.setLayoutParams(lp);

                // Row: Compact Arabic Dhikr Text + Compact (ⓘ وقفة نور)
                LinearLayout rowTop = new LinearLayout(this);
                rowTop.setOrientation(LinearLayout.HORIZONTAL);
                rowTop.setGravity(Gravity.CENTER_VERTICAL);

                TextView tvDhikrText = new TextView(this);
                tvDhikrText.setText(dhikr.arabicText);
                tvDhikrText.setTextColor(isActive ? Color.WHITE : ContextCompat.getColor(this, R.color.text_primary));
                tvDhikrText.setTextSize(14f);
                tvDhikrText.setTypeface(null, Typeface.BOLD);
                tvDhikrText.setPadding(0, 0, (int) (8 * d), 0);
                LinearLayout.LayoutParams lpTitle = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
                tvDhikrText.setLayoutParams(lpTitle);
                rowTop.addView(tvDhikrText);

                TextView tvInfoBtn = new TextView(this);
                tvInfoBtn.setText("ⓘ فضل");
                tvInfoBtn.setTextColor(isActive ? ContextCompat.getColor(this, R.color.hud_gold) : ContextCompat.getColor(this, R.color.gold_400));
                tvInfoBtn.setTextSize(10.5f);
                tvInfoBtn.setTypeface(null, Typeface.BOLD);
                tvInfoBtn.setBackgroundResource(isActive ? R.drawable.bg_oasis_hud_pill : R.drawable.bg_pill_dark);
                tvInfoBtn.setPadding((int) (10 * d), (int) (4 * d), (int) (10 * d), (int) (4 * d));
                tvInfoBtn.setOnClickListener(v -> DhikrVirtueBottomSheet.show(this, dhikr.id));
                rowTop.addView(tvInfoBtn);

                card.addView(rowTop);

                // Bottom Row: Lifetime count + Compact Activate Pill (no stacking bloat)
                LinearLayout rowBot = new LinearLayout(this);
                rowBot.setOrientation(LinearLayout.HORIZONTAL);
                rowBot.setGravity(Gravity.CENTER_VERTICAL);
                rowBot.setPadding(0, (int) (7 * d), 0, 0);

                TextView tvCount = new TextView(this);
                tvCount.setText("💧 " + formatArabic(lifetime) + " مرة");
                tvCount.setTextColor(isActive ? ContextCompat.getColor(this, R.color.hud_emerald) : ContextCompat.getColor(this, R.color.emerald_400));
                tvCount.setTextSize(11f);
                tvCount.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
                rowBot.addView(tvCount);

                if (isActive) {
                    TextView activeBadge = new TextView(this);
                    activeBadge.setGravity(Gravity.CENTER);
                    activeBadge.setTextSize(11f);
                    activeBadge.setTypeface(null, Typeface.BOLD);
                    activeBadge.setPadding((int) (12 * d), (int) (5 * d), (int) (12 * d), (int) (5 * d));
                    activeBadge.setText("✓ مفعل حالياً");
                    activeBadge.setBackgroundResource(R.drawable.bg_oasis_hud_pill);
                    activeBadge.setTextColor(ContextCompat.getColor(this, R.color.hud_emerald));
                    rowBot.addView(activeBadge);
                }
                card.addView(rowBot);

                // Tapping the entire Dhikr card activates it directly (no separate Activate button needed)
                card.setOnClickListener(v -> {
                    if (!dhikr.id.equals(state.activeDhikrId)) {
                        animateSpringBounce(card, 0.96f);
                        storageManager.setActiveDhikr(dhikr.id);
                        haptics.lightTap();
                        Toast.makeText(this, "تم اختيار: " + dhikr.arabicText + " 🌿", Toast.LENGTH_SHORT).show();
                        updateQuestsTab();
                        updateOasisTab();
                    }
                });

                // Staggered smooth entrance motion
                if (cardIndex < 10) {
                    card.setAlpha(0f);
                    card.setTranslationY(24f * d);
                    card.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setStartDelay(cardIndex * 28L)
                            .setDuration(280)
                            .setInterpolator(new DecelerateInterpolator(2.0f))
                            .start();
                }
                cardIndex++;
                dhikrContainer.addView(card);
            }

            // Smooth scroll-linked scale & gentle motion as user flips through Dhikr cards
            ScrollView svQuests = tabQuestsView.findViewById(R.id.sv_quests_scroll);
            if (svQuests != null) {
                svQuests.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    int viewH = v.getHeight();
                    if (viewH <= 0) return;
                    for (int i = 0; i < dhikrContainer.getChildCount(); i++) {
                        View child = dhikrContainer.getChildAt(i);
                        if (!"dhikr_card".equals(child.getTag())) continue;
                        int childCenter = (child.getTop() + child.getHeight() / 2) - scrollY;
                        float distFromCenter = Math.abs(childCenter - viewH * 0.48f) / (viewH * 0.65f);
                        float clamped = Math.max(0f, Math.min(1f, distFromCenter));
                        float targetScale = 1.0f - clamped * 0.045f;
                        float targetAlpha = 1.0f - clamped * 0.22f;
                        child.setScaleX(targetScale);
                        child.setScaleY(targetScale);
                        child.setAlpha(targetAlpha);
                    }
                });
            }
        }
    }

    private void showAddCustomDhikrDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("➕ إضافة ذكر أو وِرد خاص بك");

        final EditText input = new EditText(this);
        input.setHint("مثال: لا حول ولا قوة إلا بالله العلي العظيم");
        input.setPadding(32, 24, 32, 24);
        builder.setView(input);

        builder.setPositiveButton("إضافة وتفعيل", (dialog, which) -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) {
                storageManager.addCustomDhikr(text, "وِرد مبارك غُرِس في واحتك الخاصة");
                haptics.celebrationPulse();
                audioEngine.playHarmonicChime();
                Toast.makeText(this, "تمت إضافة وتفعيل وِردك المبارك ✨", Toast.LENGTH_SHORT).show();
                updateQuestsTab();
                updateOasisTab();
            }
        });
        builder.setNegativeButton("إلغاء", null);
        builder.show();
    }

    private void updateImpactTab() {
        if (tabImpactView == null) return;
        state = storageManager.getState();

        Button btnShareStory = tabImpactView.findViewById(R.id.btn_share_story_card);
        Button btnOpenDuaSheet = tabImpactView.findViewById(R.id.btn_open_dua_sheet);
        Button btnShareAppLink = tabImpactView.findViewById(R.id.btn_share_app_link);
        if (btnShareAppLink != null) {
            btnShareAppLink.setOnClickListener(v -> {
                haptics.lightTap();
                String dlUrl = RemoteConfigManager.getCachedDownloadUrl(this);
                String shareMsg = "أنصحك بتطبيق «مدرار» للاستغفار والأذكار ومتابعة العبادات اليومية — صدقة جارية لوالد صانع التطبيق رحمه الله.";
                if (!dlUrl.isEmpty()) {
                    shareMsg += "\n\nرابط التحميل المباشر:\n" + dlUrl;
                }
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("text/plain");
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, "تطبيق مدرار — واحة الاستغفار والعبادات");
                shareIntent.putExtra(Intent.EXTRA_TEXT, shareMsg);
                startActivity(Intent.createChooser(shareIntent, "مشاركة تطبيق مدرار"));
            });
        }
        LinearLayout duasContainer = tabImpactView.findViewById(R.id.ll_impact_duas_container);
        TextView tvImpactHeader = tabImpactView.findViewById(R.id.tv_impact_header);
        TextView tvShareDesc = tabImpactView.findViewById(R.id.tv_share_story_desc);
        if (tvImpactHeader != null) tvImpactHeader.setTextColor(getAccentColor());
        if (btnShareStory != null) {
            btnShareStory.setBackgroundResource(getAccentPillRes());
            btnShareStory.setTextColor(Color.WHITE);
            btnShareStory.setText(isFemaleMode() ? "شاركي تقدمكِ في الستوري 📸" : "شارك تقدمك في الستوري 📸");
        }
        if (tvShareDesc != null && isFemaleMode()) {
            tvShareDesc.setText("شاركي ثمرة ذكركِ اليوم في ستوري إنستغرام أو واتساب لتُلهمي غيركِ وتُحيي سنة الذكر 🌿");
        }
        if (btnOpenDuaSheet != null) {
            btnOpenDuaSheet.setBackgroundResource(R.drawable.bg_pill_dark);
            btnOpenDuaSheet.setTextColor(getAccentColor());
        }
        if (btnShareAppLink != null) {
            btnShareAppLink.setBackgroundResource(R.drawable.bg_pill_dark);
            btnShareAppLink.setTextColor(getAccentColor());
        }



        btnShareStory.setOnClickListener(v -> {
            haptics.lightTap();
            if (currentTabIndex == 0 && cinemaGlView != null) {
                cinemaGlView.captureFrame(frame -> StoryCardGenerator.generateAndShareStory(this, state, frame));
            } else {
                StoryCardGenerator.generateAndShareStory(this, state, cachedOasisFrame);
            }
        });

        btnOpenDuaSheet.setOnClickListener(v -> {
            DuaBottomSheet.show(this, this::updateImpactTab);
        });

        // Populate genuine private duas (100% authentic, zero fake competition)
        duasContainer.removeAllViews();
        if (state.duas.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("لا توجد دعوات مسجلة بعد؛ أضف دعوتك الأولى لتثبيتها في جلسات الذكر 🤲");
            emptyTv.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            emptyTv.setTextSize(12);
            emptyTv.setPadding(8, 12, 8, 12);
            duasContainer.addView(emptyTv);
        } else {
            for (DuaItem dua : state.duas) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setBackgroundResource(dua.isPinned ? R.drawable.bg_pill_emerald : R.drawable.bg_pill_dark);
                row.setPadding(16, 12, 16, 12);

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 6, 0, 6);
                row.setLayoutParams(lp);

                TextView tvText = new TextView(this);
                tvText.setText(dua.text);
                tvText.setTextColor(dua.isPinned ? Color.WHITE : ContextCompat.getColor(this, R.color.text_primary));
                tvText.setTextSize(14);
                tvText.setTypeface(null, Typeface.BOLD);
                row.addView(tvText);

                LinearLayout bottomRow = new LinearLayout(this);
                bottomRow.setOrientation(LinearLayout.HORIZONTAL);
                bottomRow.setPadding(0, 6, 0, 0);

                TextView tvTag = new TextView(this);
                tvTag.setText(dua.isAnswered ? "✨ مستجاب بفضل الله" : (dua.isPinned ? "📌 مثبتة كنية حالية" : "🏷️ " + dua.category));
                tvTag.setTextColor(dua.isAnswered ? ContextCompat.getColor(this, R.color.gold_400) : ContextCompat.getColor(this, R.color.emerald_300));
                tvTag.setTextSize(11);
                bottomRow.addView(tvTag);

                View sp = new View(this);
                bottomRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1.0f));

                if (!dua.isAnswered) {
                    TextView tvPinBtn = new TextView(this);
                    tvPinBtn.setText(dua.isPinned ? "إلغاء التثبيت" : "تثبيت نية");
                    tvPinBtn.setTextColor(ContextCompat.getColor(this, R.color.water_blue));
                    tvPinBtn.setTextSize(12);
                    tvPinBtn.setOnClickListener(v -> {
                        storageManager.togglePinDua(dua.id);
                        haptics.lightTap();
                        updateImpactTab();
                        updateOasisTab();
                    });
                    bottomRow.addView(tvPinBtn);
                }

                row.addView(bottomRow);
                duasContainer.addView(row);
            }
        }
    }

    private void updateStatsTab() {
        setupAccentPaletteButtons();
        if (tabStatsView == null) return;
        state = storageManager.getState();

        // Personal Profile Card
        ImageView ivProfileAvatar = tabStatsView.findViewById(R.id.iv_profile_avatar);
        TextView tvProfileName = tabStatsView.findViewById(R.id.tv_profile_name);
        TextView tvProfileMeta = tabStatsView.findViewById(R.id.tv_profile_meta);
        TextView btnEditProfile = tabStatsView.findViewById(R.id.btn_edit_profile);
        View cardUserProfile = tabStatsView.findViewById(R.id.card_user_profile);

        String shownName = (state.userName != null && !state.userName.trim().isEmpty())
                ? state.userName.trim() : state.anonymousAlias;
        if (tvProfileName != null) {
            String medalTag = (state.completedCyclesCount > 0) ? (" 🏅" + formatArabic(state.completedCyclesCount)) : "";
            tvProfileName.setText((isFemaleMode() ? "أهلاً بكِ يا " : "أهلاً بك يا ") + shownName + medalTag);
        }
        if (tvProfileMeta != null) {
            String ageText = (state.userAge > 0) ? ("العمر: " + formatArabic(state.userAge) + " سنة · ") : "";
            String reminder = isFemaleMode() ? "لا تنسي ذكر الله 🌸" : "لا تنسَ ذكر الله 🌿";
            tvProfileMeta.setText(ageText + reminder);
        }
        if (ivProfileAvatar != null) {
            applyAvatarToView(ivProfileAvatar, state.profilePhotoPath);
            ivProfileAvatar.setOnClickListener(v -> {
                pendingAvatarPreview = ivProfileAvatar;
                photoPickerLauncher.launch("image/*");
            });
        }
        if (btnEditProfile != null) {
            btnEditProfile.setTextColor(getAccentColor());
            btnEditProfile.setOnClickListener(v -> showProfileDialog(true, null));
        }
        if (cardUserProfile != null) {
            cardUserProfile.setOnClickListener(v -> showProfileDialog(true, null));
        }

        // Creator Contact Links (Khaled Al-Fakih: Instagram 9.uk00 & Email khaled.we@icloud.com)
        TextView btnInsta = tabStatsView.findViewById(R.id.btn_contact_instagram);
        TextView btnEmail = tabStatsView.findViewById(R.id.btn_contact_email);
        if (btnInsta != null) {
            btnInsta.setTextColor(getAccentColor());
            btnInsta.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://instagram.com/9.uk00")));
                } catch (Exception e) {
                    Toast.makeText(this, "حساب انستغرام: 9.uk00", Toast.LENGTH_SHORT).show();
                }
            });
        }
        if (btnEmail != null) {
            btnEmail.setOnClickListener(v -> {
                try {
                    Intent emailIntent = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:khaled.we@icloud.com"));
                    emailIntent.putExtra(Intent.EXTRA_SUBJECT, "تطبيق مدرار — تواصل");
                    startActivity(Intent.createChooser(emailIntent, "إرسال بريد إلكتروني"));
                } catch (Exception e) {
                    Toast.makeText(this, "البريد الإلكتروني: khaled.we@icloud.com", Toast.LENGTH_LONG).show();
                }
            });
        }

        // City & Offline Astronomical Prayer Times Card
        TextView tvSelectedCity = tabStatsView.findViewById(R.id.tv_selected_city);
        TextView tvPrayerSummary = tabStatsView.findViewById(R.id.tv_prayer_times_summary);
        TextView btnPickCity = tabStatsView.findViewById(R.id.btn_pick_city);
        String activeCity = (state.settings != null && state.settings.userCity != null) ? state.settings.userCity : "عدن";
        PrayerTimeCalculator.DailyPrayers pt = PrayerTimeCalculator.getActivePrayers(state.settings);
        if (tvSelectedCity != null) tvSelectedCity.setText("🕌 مواقيت الصلاة — " + activeCity);
        if (tvPrayerSummary != null) {
            tvPrayerSummary.setText("الفجر " + PrayerTimeCalculator.formatMinutesArabic(pt.fajrMin)
                    + " · الظهر " + PrayerTimeCalculator.formatMinutesArabic(pt.dhuhrMin)
                    + " · العصر " + PrayerTimeCalculator.formatMinutesArabic(pt.asrMin)
                    + " · المغرب " + PrayerTimeCalculator.formatMinutesArabic(pt.maghribMin)
                    + " · العشاء " + PrayerTimeCalculator.formatMinutesArabic(pt.ishaMin));
        }
        if (btnPickCity != null) {
            btnPickCity.setTextColor(getAccentColor());
            btnPickCity.setOnClickListener(v -> {
                String[] rawCities = PrayerTimeCalculator.getCityNames();
                String[] options = new String[rawCities.length + 1];
                options[0] = "📍 تحديد تلقائي حسب موقعي (GPS + إنترنت)";
                System.arraycopy(rawCities, 0, options, 1, rawCities.length);
                new AlertDialog.Builder(this)
                        .setTitle("مواقيت الصلاة حسب موقعك 🕌")
                        .setItems(options, (dialog, which) -> {
                            if (which == 0) {
                                state.settings.autoLocationPrayerTimes = true;
                                state.settings.cachedPrayerDate = "";
                                storageManager.saveStateSync();
                                requestOrRefreshAutoLocation(true);
                            } else {
                                String chosenCity = rawCities[which - 1];
                                state.settings.autoLocationPrayerTimes = false;
                                state.settings.userCity = chosenCity;
                                state.settings.cachedPrayerDate = "";
                                storageManager.saveStateSync();
                                NotificationScheduler.rescheduleAll(this);
                                updateStatsTab();
                                updateHabitTrackerUI();
                                Toast.makeText(this, "تم ضبط مواقيت الصلاة على " + chosenCity + " ✓", Toast.LENGTH_SHORT).show();
                            }
                        })
                        .show();
            });
        }

        TextView tvLifetime = tabStatsView.findViewById(R.id.tv_stats_total_lifetime);
        TextView tvStreak = tabStatsView.findViewById(R.id.tv_stats_longest_streak);
        TextView tvStage = tabStatsView.findViewById(R.id.tv_stats_current_stage);

        tvLifetime.setText(formatArabic(state.totalIstighfar));
        tvStreak.setText(formatArabic(state.longestStreak));
        tvStage.setText(formatArabic(state.oasisStage));

        // 30-Day Activity Heatmap Grid (5 rows of 6 days)
        LinearLayout heatmapGrid = tabStatsView.findViewById(R.id.ll_activity_heatmap_grid);
        heatmapGrid.removeAllViews();

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar cal = Calendar.getInstance();
        List<String> last30Days = new ArrayList<>();
        for (int i = 29; i >= 0; i--) {
            Calendar day = (Calendar) cal.clone();
            day.add(Calendar.DAY_OF_YEAR, -i);
            last30Days.add(sdf.format(day.getTime()));
        }

        // Render 5 rows of 6 cells
        for (int r = 0; r < 5; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            row.setPadding(0, 4, 0, 4);

            for (int c = 0; c < 6; c++) {
                int dayIndex = r * 6 + c;
                String dateKey = last30Days.get(dayIndex);
                int dayCount = state.historyLog.containsKey(dateKey) ? state.historyLog.get(dateKey) : 0;

                View cell = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(40, 40);
                lp.setMargins(6, 0, 6, 0);
                cell.setLayoutParams(lp);

                // Intensity color mapping
                if (dayCount == 0) {
                    cell.setBackgroundColor(Color.parseColor("#1E293B"));
                } else if (dayCount < 100) {
                    cell.setBackgroundColor(Color.parseColor("#065F46"));
                } else if (dayCount < 300) {
                    cell.setBackgroundColor(Color.parseColor("#059669"));
                } else {
                    cell.setBackgroundColor(Color.parseColor("#10B981"));
                }

                row.addView(cell);
            }
            heatmapGrid.addView(row);
        }

        // Apple-Style Master Switch: Smart Notifications
        SwitchCompat switchSmart = tabStatsView.findViewById(R.id.switch_smart_notifications);
        if (switchSmart != null) {
            switchSmart.setOnCheckedChangeListener(null);
            switchSmart.setChecked(state.settings.smartReminders);
            switchSmart.setOnCheckedChangeListener((bv, isChecked) -> {
                state.settings.smartReminders = isChecked;
                storageManager.saveState();
                NotificationScheduler.rescheduleAll(this);
                Toast.makeText(this, isChecked ? "تم تفعيل التنبيهات الذكية اللطيفة 🔔" : "تم تعطيل التنبيهات", Toast.LENGTH_SHORT).show();
            });
        }

        // Apple-Style Switch: Hardware Volume Button Mode
        SwitchCompat switchVol = tabStatsView.findViewById(R.id.switch_volume_mode);
        if (switchVol != null) {
            switchVol.setOnCheckedChangeListener(null);
            switchVol.setChecked(state.settings.volumeButtonMode);
            switchVol.setOnCheckedChangeListener((bv, isChecked) -> {
                state.settings.volumeButtonMode = isChecked;
                storageManager.saveState();
                btnToggleVolumeMode.setText(isChecked ? "زر الصوت: مفعل 🟢" : "زر الصوت: معطل");
            });
        }

        // Apple-Style Switch: Sound Effects
        SwitchCompat switchSound = tabStatsView.findViewById(R.id.switch_sound_effects);
        if (switchSound != null) {
            switchSound.setOnCheckedChangeListener(null);
            switchSound.setChecked(state.settings.soundEnabled);
            switchSound.setOnCheckedChangeListener((bv, isChecked) -> {
                state.settings.soundEnabled = isChecked;
                audioEngine.setMuted(!isChecked);
                storageManager.saveState();
                updateAudioToggleIcon(!isChecked);
            });
        }

        // Apple-Style Switch: Haptics
        SwitchCompat switchHap = tabStatsView.findViewById(R.id.switch_haptics);
        if (switchHap != null) {
            switchHap.setOnCheckedChangeListener(null);
            switchHap.setChecked(state.settings.hapticsEnabled);
            switchHap.setOnCheckedChangeListener((bv, isChecked) -> {
                state.settings.hapticsEnabled = isChecked;
                haptics.setEnabled(isChecked);
                storageManager.saveState();
            });
        }

        // Daily Goal Pickers
        Button btnG100 = tabStatsView.findViewById(R.id.btn_goal_100);
        Button btnG300 = tabStatsView.findViewById(R.id.btn_goal_300);
        Button btnG500 = tabStatsView.findViewById(R.id.btn_goal_500);
        Button btnG1000 = tabStatsView.findViewById(R.id.btn_goal_1000);

        View.OnClickListener goalClick = v -> {
            int g = 100;
            if (v.getId() == R.id.btn_goal_300) g = 300;
            else if (v.getId() == R.id.btn_goal_500) g = 500;
            else if (v.getId() == R.id.btn_goal_1000) g = 1000;

            state.dailyGoal = g;
            storageManager.saveState();
            haptics.lightTap();
            Toast.makeText(this, "تم تحديد سُقيا اليوم بـ " + formatArabic(g) + " استغفارة 🎯", Toast.LENGTH_SHORT).show();
            updateStatsTab();
        };

        if (btnG100 != null) btnG100.setOnClickListener(goalClick);
        if (btnG300 != null) btnG300.setOnClickListener(goalClick);
        if (btnG500 != null) btnG500.setOnClickListener(goalClick);
        if (btnG1000 != null) btnG1000.setOnClickListener(goalClick);

        if (btnG100 != null) highlightGoalButton(btnG100, state.dailyGoal == 100);
        if (btnG300 != null) highlightGoalButton(btnG300, state.dailyGoal == 300);
        if (btnG500 != null) highlightGoalButton(btnG500, state.dailyGoal == 500);
        if (btnG1000 != null) highlightGoalButton(btnG1000, state.dailyGoal == 1000);

        // App Theme Picker: Day White / Night Dark / Auto
        TextView btnThemeLight = tabStatsView.findViewById(R.id.btn_theme_light);
        TextView btnThemeDark = tabStatsView.findViewById(R.id.btn_theme_dark);
        TextView btnThemeAuto = tabStatsView.findViewById(R.id.btn_theme_auto);
        String curTheme = (state.settings.themeMode != null) ? state.settings.themeMode : "light";
        highlightSkyButton(btnThemeLight, "light".equals(curTheme));
        highlightSkyButton(btnThemeDark, "dark".equals(curTheme));
        highlightSkyButton(btnThemeAuto, "auto".equals(curTheme));

        View.OnClickListener themeClick = v -> {
            String nextTheme = "light";
            if (v.getId() == R.id.btn_theme_dark) nextTheme = "dark";
            else if (v.getId() == R.id.btn_theme_auto) nextTheme = "auto";
            if (!nextTheme.equals(state.settings.themeMode)) {
                state.settings.themeMode = nextTheme;
                storageManager.saveStateSync();
                haptics.lightTap();
                applySavedThemeMode(nextTheme);
            }
        };
        if (btnThemeLight != null) btnThemeLight.setOnClickListener(themeClick);
        if (btnThemeDark != null) btnThemeDark.setOnClickListener(themeClick);
        if (btnThemeAuto != null) btnThemeAuto.setOnClickListener(themeClick);

        // Rain Visual Density Picker
        TextView btnRainLow = tabStatsView.findViewById(R.id.btn_rain_low);
        TextView btnRainMed = tabStatsView.findViewById(R.id.btn_rain_med);
        TextView btnRainHigh = tabStatsView.findViewById(R.id.btn_rain_high);
        int curRain = state.settings.rainVisualLevel;
        highlightSkyButton(btnRainLow, curRain <= 1);
        highlightSkyButton(btnRainMed, curRain == 2);
        highlightSkyButton(btnRainHigh, curRain >= 3);

        View.OnClickListener rainClick = v -> {
            int lvl = 2;
            if (v.getId() == R.id.btn_rain_low) lvl = 1;
            else if (v.getId() == R.id.btn_rain_high) lvl = 3;
            state.settings.rainVisualLevel = lvl;
            storageManager.saveState();
            haptics.lightTap();
            highlightSkyButton(btnRainLow, lvl == 1);
            highlightSkyButton(btnRainMed, lvl == 2);
            highlightSkyButton(btnRainHigh, lvl == 3);
            if (cinemaGlView != null) {
                cinemaGlView.updateState(state, isFlowStateActive, storageManager.isWilted());
            }
        };
        if (btnRainLow != null) btnRainLow.setOnClickListener(rainClick);
        if (btnRainMed != null) btnRainMed.setOnClickListener(rainClick);
        if (btnRainHigh != null) btnRainHigh.setOnClickListener(rainClick);

        // Switch: 2.5D Gyroscope Parallax
        SwitchCompat switchGyro = tabStatsView.findViewById(R.id.switch_gyro_parallax);
        if (switchGyro != null) {
            switchGyro.setOnCheckedChangeListener(null);
            switchGyro.setChecked(state.settings.gyroParallaxEnabled);
            switchGyro.setOnCheckedChangeListener((bv, isChecked) -> {
                state.settings.gyroParallaxEnabled = isChecked;
                storageManager.saveState();
                if (cinemaGlView != null) {
                    cinemaGlView.updateState(state, isFlowStateActive, storageManager.isWilted());
                }
            });
        }

        // Switch: Reactive Dhikr Effects
        SwitchCompat switchReactive = tabStatsView.findViewById(R.id.switch_reactive_dhikr);
        if (switchReactive != null) {
            switchReactive.setOnCheckedChangeListener(null);
            switchReactive.setChecked(state.settings.reactiveDhikrEffects);
            switchReactive.setOnCheckedChangeListener((bv, isChecked) -> {
                state.settings.reactiveDhikrEffects = isChecked;
                storageManager.saveState();
            });
        }

        // Switch: Hands-Free Voice Dhikr Auto-Start
        SwitchCompat switchVoiceAuto = tabStatsView.findViewById(R.id.switch_voice_auto_start);
        if (switchVoiceAuto != null) {
            switchVoiceAuto.setOnCheckedChangeListener(null);
            switchVoiceAuto.setChecked(state.settings.voiceDhikrAutoStart);
            switchVoiceAuto.setOnCheckedChangeListener((bv, isChecked) -> {
                state.settings.voiceDhikrAutoStart = isChecked;
                storageManager.saveState();
                if (isChecked) {
                    ensureAudioPermissionAndStartVoice();
                } else if (voiceDhikrEngine != null) {
                    voiceDhikrEngine.stop();
                }
            });
        }

        // Sky selection pills
        TextView btnSkyAuto = tabStatsView.findViewById(R.id.btn_sky_auto);
        TextView btnSkyDawn = tabStatsView.findViewById(R.id.btn_sky_dawn);
        TextView btnSkyDay = tabStatsView.findViewById(R.id.btn_sky_day);
        TextView btnSkySunset = tabStatsView.findViewById(R.id.btn_sky_sunset);
        TextView btnSkyNight = tabStatsView.findViewById(R.id.btn_sky_night);

        String currentSky = state.settings.skyMode != null ? state.settings.skyMode : "auto";
        updateSkyPills(btnSkyAuto, btnSkyDawn, btnSkyDay, btnSkySunset, btnSkyNight, currentSky);

        View.OnClickListener skyClick = v -> {
            String sky = "auto";
            if (v.getId() == R.id.btn_sky_dawn) sky = "dawn";
            else if (v.getId() == R.id.btn_sky_day) sky = "day";
            else if (v.getId() == R.id.btn_sky_sunset) sky = "sunset";
            else if (v.getId() == R.id.btn_sky_night) sky = "night";

            state.settings.skyMode = sky;
            storageManager.saveState();
            haptics.lightTap();
            updateSkyPills(btnSkyAuto, btnSkyDawn, btnSkyDay, btnSkySunset, btnSkyNight, sky);
            if (cinemaGlView != null) {
                cinemaGlView.updateState(state, isFlowStateActive, storageManager.isWilted());
            }
        };

        if (btnSkyAuto != null) btnSkyAuto.setOnClickListener(skyClick);
        if (btnSkyDawn != null) btnSkyDawn.setOnClickListener(skyClick);
        if (btnSkyDay != null) btnSkyDay.setOnClickListener(skyClick);
        if (btnSkySunset != null) btnSkySunset.setOnClickListener(skyClick);
        if (btnSkyNight != null) btnSkyNight.setOnClickListener(skyClick);

        // Backup Export / Import
        Button btnExport = tabStatsView.findViewById(R.id.btn_export_backup);
        Button btnImport = tabStatsView.findViewById(R.id.btn_import_backup);

        if (btnExport != null) {
            btnExport.setOnClickListener(v -> {
                String backup = storageManager.exportBackupBase64();
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Midrar Backup", backup));
                    Toast.makeText(this, "تم نسخ كود النسخ الاحتياطي إلى الحافظة بنجاح 📋", Toast.LENGTH_LONG).show();
                }
            });
        }

        if (btnImport != null) {
            btnImport.setOnClickListener(v -> showImportBackupDialog());
        }

        // Dedication Card click
        View cardDedication = tabStatsView.findViewById(R.id.card_view_dedication);
        if (cardDedication != null) {
            cardDedication.setOnClickListener(v -> new DedicationDialog(this, null).show());
        }

        // Discreet Intentional Reset Option (Buried in Settings)
        TextView btnPinWidget = tabStatsView.findViewById(R.id.btn_pin_home_widget);
        if (btnPinWidget != null) {
            btnPinWidget.setBackgroundResource(getAccentPillRes());
            btnPinWidget.setOnClickListener(v -> {
                haptics.lightTap();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    AppWidgetManager awm = AppWidgetManager.getInstance(this);
                    ComponentName provider = new ComponentName(this, MidrarOasisWidgetProvider.class);
                    if (awm != null && awm.isRequestPinAppWidgetSupported()) {
                        awm.requestPinAppWidget(provider, null, null);
                        Toast.makeText(this, "اختر «إضافة» لتثبيت ويدجت أذكار مدرار على شاشتك الرئيسية ✨", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "اضغط مطولاً على الشاشة الرئيسية ← التطبيقات المصغّرة (Widgets) ← مدرار", Toast.LENGTH_LONG).show();
                    }
                } else {
                    Toast.makeText(this, "اضغط مطولاً على الشاشة الرئيسية ← التطبيقات المصغّرة (Widgets) ← مدرار", Toast.LENGTH_LONG).show();
                }
            });
        }

        TextView btnReset = tabStatsView.findViewById(R.id.btn_settings_reset_progress);
        if (btnReset != null) {
            btnReset.setOnClickListener(v -> {
                new AlertDialog.Builder(this)
                        .setTitle("🌱 غرس جديد في الواحة")
                        .setMessage("هل تود بدء سُقيا جديدة لمشاهدة نمو البذرة إلى شجرة ومزرعة من جديد؟\n\n(ملاحظة: استغفارك الكلي وسلسلة أيامك محفوظة دائماً)")
                        .setPositiveButton("نعم، ابدأ من الصحراء", (dialog, which) -> {
                            storageManager.startNewDesertCycle();
                            updateOasisTab();
                            updateStatsTab();
                            selectTab(0);
                            Toast.makeText(this, "بدأت واحتك دورة غرس جديدة من الصحراء مع حفظ إجمالي ذكرك 🏜️", Toast.LENGTH_LONG).show();
                        })
                        .setNegativeButton("إلغاء", null)
                        .show();
            });
        }
    }

    private void updateSkyPills(TextView btnAuto, TextView btnDawn, TextView btnDay, TextView btnSunset, TextView btnNight, String activeSky) {
        highlightSkyButton(btnAuto, "auto".equals(activeSky));
        highlightSkyButton(btnDawn, "dawn".equals(activeSky));
        highlightSkyButton(btnDay, "day".equals(activeSky));
        highlightSkyButton(btnSunset, "sunset".equals(activeSky));
        highlightSkyButton(btnNight, "night".equals(activeSky));
    }

    private void highlightSkyButton(TextView btn, boolean selected) {
        if (btn == null) return;
        btn.setBackgroundResource(selected ? getAccentPillRes() : R.drawable.bg_pill_dark);
        btn.setTextColor(selected ? ContextCompat.getColor(this, R.color.white) : ContextCompat.getColor(this, R.color.text_secondary));
        btn.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void highlightGoalButton(Button btn, boolean selected) {
        btn.setBackgroundResource(selected ? getAccentPillRes() : R.drawable.bg_pill_dark);
        btn.setTextColor(selected ? Color.WHITE : ContextCompat.getColor(this, R.color.text_primary));
        btn.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void showImportBackupDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("استعادة كود الحفظ والتقدم");

        final EditText input = new EditText(this);
        input.setHint("الصق كود النسخ الاحتياطي هنا...");
        input.setSingleLine(false);
        input.setLines(4);
        builder.setView(input);

        builder.setPositiveButton("استعادة التقدم", (dialog, which) -> {
            String code = input.getText().toString();
            boolean success = storageManager.importBackupBase64(code);
            if (success) {
                haptics.celebrationPulse();
                audioEngine.playHarmonicChime();
                Toast.makeText(this, getString(R.string.backup_success), Toast.LENGTH_LONG).show();
                selectTab(0);
            } else {
                Toast.makeText(this, getString(R.string.backup_invalid), Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("إلغاء", null);
        builder.show();
    }

    // =========================================================================
    // EYES-FREE OLED MODE & HARDWARE VOLUME BUTTONS
    // =========================================================================

    private void enterEyesFreeMode() {
        flEyesFreeOverlay.setVisibility(View.VISIBLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        haptics.mediumPulse();
    }

    private void exitEyesFreeMode() {
        flEyesFreeOverlay.setVisibility(View.GONE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        haptics.lightTap();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (state != null && state.settings.volumeButtonMode) {
            int keyCode = event.getKeyCode();
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    handleIstighfarTap(-1, -1);
                    return true;
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (flEyesFreeOverlay.getVisibility() == View.VISIBLE) {
            exitEyesFreeMode();
            return;
        }
        if (flPostRainDuaOverlay.getVisibility() == View.VISIBLE) {
            flPostRainDuaOverlay.setVisibility(View.GONE);
            return;
        }
        if (currentTabIndex != 0) {
            selectTab(0);
            return;
        }
        super.onBackPressed();
    }

    // =========================================================================
    // LIFECYCLE & BACKGROUND SAFEGUARDS
    // =========================================================================

    @Override
    protected void onResume() {
        super.onResume();
        storageManager.checkDailyReset();
        state = storageManager.getState();
        selectTab(currentTabIndex);
        if (!bgVoiceReceiverRegistered) {
            IntentFilter f = new IntentFilter();
            f.addAction(BackgroundVoiceDhikrService.ACTION_VOICE_DHIKR_COUNTED);
            f.addAction(BackgroundVoiceDhikrService.ACTION_BG_VOICE_STATE_CHANGED);
            ContextCompat.registerReceiver(this, bgVoiceReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED);
            bgVoiceReceiverRegistered = true;
        }
        updateBgVoiceButton();
        if (!BackgroundVoiceDhikrService.isRunning()
                && state != null && state.settings != null && state.settings.voiceDhikrAutoStart
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                && voiceDhikrEngine != null && !voiceDhikrEngine.isRunning()) {
            voiceDhikrEngine.start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (bgVoiceReceiverRegistered) {
            try {
                unregisterReceiver(bgVoiceReceiver);
            } catch (Exception ignored) {}
            bgVoiceReceiverRegistered = false;
        }
        pauseCinemaGl();
        storageManager.saveStateSync();
        LeaderboardManager.syncUserScoreQuietly(this, state);
        RemoteConfigManager.checkRemoteAdminUpdates(this);
        NotificationScheduler.rescheduleAll(this);
        MidrarOasisWidgetProvider.updateAllWidgets(this);
        audioEngine.stopRainAmbience();
        if (voiceDhikrEngine != null && voiceDhikrEngine.isRunning()) {
            voiceDhikrEngine.stop();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        storageManager.saveStateSync();
        NotificationScheduler.rescheduleAll(this);
        MidrarOasisWidgetProvider.updateAllWidgets(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pauseCinemaGl();
        flowHandler.removeCallbacksAndMessages(null);
        zenHandler.removeCallbacksAndMessages(null);
        if (voiceDhikrEngine != null) {
            voiceDhikrEngine.destroy();
        }
        if (cachedOasisFrame != null && !cachedOasisFrame.isRecycled()) {
            cachedOasisFrame.recycle();
            cachedOasisFrame = null;
        }
    }

    private void applySavedThemeMode(String themeMode) {
        if ("dark".equals(themeMode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else if ("auto".equals(themeMode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        }
    }

    private void initVoiceDhikrEngine() {
        voiceDhikrEngine = new VoiceDhikrEngine(this);
        voiceDhikrEngine.setListener(new VoiceDhikrEngine.VoiceDhikrListener() {
            @Override
            public void onDhikrSpoken(int effectType, String matchedPhrase) {
                int eff = (state != null && state.settings != null && state.settings.reactiveDhikrEffects) ? effectType : 0;
                handleIstighfarTap(-1, -1, eff);
                if (tvVoiceDhikrBanner != null) {
                    tvVoiceDhikrBanner.setText("🎙️ تم تسجيل: " + matchedPhrase + " ✓");
                    tvVoiceDhikrBanner.setVisibility(View.VISIBLE);
                    animateSpringBounce(tvVoiceDhikrBanner, 1.08f);
                }
            }

            @Override
            public void onListeningStateChanged(boolean isListening, String statusHint) {
                if (btnToggleVoiceDhikr != null) {
                    btnToggleVoiceDhikr.setBackgroundResource(
                            isListening ? R.drawable.bg_pill_emerald : R.drawable.bg_oasis_hud_pill);
                }
                if (tvVoiceDhikrBanner != null) {
                    if (isListening) {
                        tvVoiceDhikrBanner.setText(statusHint != null ? statusHint : "🎙️ أستمع للذكر.. تكلّم وسيُحسب تلقائياً");
                        tvVoiceDhikrBanner.setVisibility(View.VISIBLE);
                    } else {
                        tvVoiceDhikrBanner.setVisibility(View.GONE);
                        if (statusHint != null) {
                            Toast.makeText(MainActivity.this, statusHint, Toast.LENGTH_SHORT).show();
                        }
                    }
                }
            }
        });
    }

    private void toggleVoiceDhikrListening() {
        if (voiceDhikrEngine == null) return;
        haptics.lightTap();
        if (voiceDhikrEngine.isRunning()) {
            voiceDhikrEngine.stop();
            Toast.makeText(this, "تم إيقاف الذكر الصوتي التلقائي", Toast.LENGTH_SHORT).show();
        } else {
            ensureAudioPermissionAndStartVoice();
        }
    }

    private void ensureAudioPermissionAndStartVoice() {
        if (BackgroundVoiceDhikrService.isRunning()) {
            BackgroundVoiceDhikrService.stopService(this);
            updateBgVoiceButton();
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
            return;
        }
        if (voiceDhikrEngine != null) {
            voiceDhikrEngine.start();
        }
    }

    private void toggleBgVoiceDhikr() {
        haptics.lightTap();
        if (BackgroundVoiceDhikrService.isRunning()) {
            BackgroundVoiceDhikrService.stopService(this);
            updateBgVoiceButton();
            Toast.makeText(this, "تم إيقاف الذكر الصوتي في الخلفية", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_BG_VOICE_PERMS);
            return;
        }
        startBgVoiceServiceNow();
    }

    private void startBgVoiceServiceNow() {
        if (voiceDhikrEngine != null && voiceDhikrEngine.isRunning()) {
            voiceDhikrEngine.stop();
        }
        BackgroundVoiceDhikrService.startService(this);
        updateBgVoiceButton();
        Toast.makeText(this, "🟢 الذكر الصوتي يعمل الآن في الخلفية", Toast.LENGTH_SHORT).show();
    }

    private void updateBgVoiceButton() {
        if (btnBgVoiceDhikr == null) return;
        boolean running = BackgroundVoiceDhikrService.isRunning();
        btnBgVoiceDhikr.setText(running ? "🟢 يعمل بالخلفية" : "🎙️ الذكر بالخلفية");
        btnBgVoiceDhikr.setBackgroundResource(running ? R.drawable.bg_pill_emerald : R.drawable.bg_oasis_hud_pill);
    }

    private void checkAndShowMosqueChapterTransition() {
        if (state == null || state.totalIstighfar < 15000L || state.hasUnlockedMosqueChapter) return;
        state.hasUnlockedMosqueChapter = true;
        storageManager.saveStateSync();
        haptics.goalCompletedPattern();
        audioEngine.playChime(true);
        String title = "🕌 مبارك! أتممت المرحلة الأولى بنجاح";
        String msg = isFemaleMode()
                ? "بارك الله في عملكِ وثبّت أجركِ! أتممتِ ١٥,٠٠٠ ذكر واكتملت واحتكِ الخضراء، وانتقلتِ الآن إلى المرحلة الثانية: بناء المسجد المبارك خطوةً بخطوة حتى ١٠٠,٠٠٠ ذكر 🌿✨"
                : "بارك الله في عملك وثبّت أجرك! أتممت ١٥,٠٠٠ ذكر واكتملت واحتك الخضراء، وانتقلت الآن إلى المرحلة الثانية: بناء المسجد المبارك خطوةً بخطوة حتى ١٠٠,٠٠٠ ذكر 🌿✨";
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("ابدأ بناء المسجد المبارك 🕌", (d, w) -> {
                    haptics.lightTap();
                    updateOasisTab();
                })
                .setCancelable(false)
                .show();
    }

    private void requestOrRefreshAutoLocation(boolean userTriggered) {
        if (state == null || state.settings == null) return;
        if (!userTriggered && !state.settings.autoLocationPrayerTimes) return;

        boolean hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;

        if (hasCoarse || hasFine) {
            String today = HabitTrackerManager.getTodayKey();
            if (userTriggered || !today.equals(state.settings.cachedPrayerDate) || state.settings.cachedFajrMin < 0) {
                fetchGpsAndOnlinePrayerTimes(userTriggered);
            }
        } else if (userTriggered || (state.hasCompletedOnboarding && !state.settings.hasPromptedLocation)) {
            state.settings.hasPromptedLocation = true;
            storageManager.saveStateAsync();
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION},
                    REQ_LOCATION);
        }
    }

    @SuppressWarnings("MissingPermission")
    private void fetchGpsAndOnlinePrayerTimes(boolean showToast) {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return;
            Location best = null;
            for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
                try {
                    if (!lm.isProviderEnabled(provider)) continue;
                    Location loc = lm.getLastKnownLocation(provider);
                    if (loc != null && (best == null || loc.getTime() > best.getTime())) {
                        best = loc;
                    }
                } catch (Exception ignored) {}
            }
            if (best != null) {
                syncPrayerTimesFromCoords(best.getLatitude(), best.getLongitude(), showToast);
                return;
            }
            // Request a fresh single network/GPS fix if no cached location exists
            String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                    ? LocationManager.NETWORK_PROVIDER
                    : (lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null);
            if (provider != null) {
                if (showToast) {
                    Toast.makeText(this, "جاري تحديد موقعك وجلب مواقيت الصلاة... 📍", Toast.LENGTH_SHORT).show();
                }
                lm.requestSingleUpdate(provider, new LocationListener() {
                    @Override public void onLocationChanged(@NonNull Location location) {
                        syncPrayerTimesFromCoords(location.getLatitude(), location.getLongitude(), showToast);
                    }
                    @Override public void onProviderEnabled(@NonNull String p) {}
                    @Override public void onProviderDisabled(@NonNull String p) {}
                }, getMainLooper());
            } else if (showToast) {
                Toast.makeText(this, "فعّل خدمة الموقع (GPS) في جوالك ثم حاول مرة أخرى 📍", Toast.LENGTH_LONG).show();
            }
        } catch (Exception ignored) {}
    }

    private void syncPrayerTimesFromCoords(double lat, double lon, boolean showToast) {
        PrayerTimeCalculator.fetchOnlineByLocation(this, lat, lon, (locationLabel, fromInternet) -> {
            state = storageManager.getState();
            updateStatsTab();
            updateHabitTrackerUI();
            if (showToast) {
                String src = fromInternet ? "من الإنترنت" : "فلكياً";
                Toast.makeText(this, "تم ضبط مواقيت الصلاة تلقائياً (" + src + ") لموقعك: " + locationLabel + " 📍", Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (voiceDhikrEngine != null) {
                    voiceDhikrEngine.start();
                }
            } else {
                Toast.makeText(this, "يلزم السماح بالميكروفون لتفعيل الذكر الصوتي التلقائي 🎙️", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_BG_VOICE_PERMS) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startBgVoiceServiceNow();
            } else {
                Toast.makeText(this, "يلزم السماح بالميكروفون لتفعيل الذكر الصوتي بالخلفية 🎙️", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                fetchGpsAndOnlinePrayerTimes(true);
            } else {
                Toast.makeText(this, "يمكنك اختيار مدينتك يدوياً من الإعدادات في أي وقت 🕌", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static int resolveDhikrEffectType(String dhikrId) {
        if (dhikrId == null || dhikrId.startsWith("istighfar")) return 0; // Rain & Water
        if ("salat_nabi".equals(dhikrId)) return 2;                       // Arabian Lanterns & Fireflies
        if (dhikrId.startsWith("hawqalah")) return 3;                     // Volumetric God-Rays
        return 1;                                                         // Botanical Vitality & Light
    }

    private void resumeCinemaGl() {
        if (cinemaGlView != null && !isGlResumed) {
            cinemaGlView.onResume();
            isGlResumed = true;
        }
    }

    private void pauseCinemaGl() {
        if (cinemaGlView != null && isGlResumed) {
            cinemaGlView.onPause();
            isGlResumed = false;
        }
    }

    private void scheduleOasisFrameSnapshot(long delayMs) {
        flowHandler.postDelayed(() -> {
            if (currentTabIndex == 0 && isGlResumed && cinemaGlView != null) {
                cinemaGlView.captureFrame(frame -> {
                    if (frame != null) {
                        Bitmap old = cachedOasisFrame;
                        cachedOasisFrame = frame;
                        if (old != null && !old.isRecycled()) {
                            old.recycle();
                        }
                    }
                });
            }
        }, delayMs);
    }

    private void setupEdgeToEdgeInsets() {
        View root = findViewById(R.id.root_main);
        if (root == null) return;
        float density = getResources().getDisplayMetrics().density;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            systemTopInsetPx = bars.top;
            systemBottomInsetPx = bars.bottom;

            if (topHudBar != null) {
                int side = (int) (16 * density);
                topHudBar.setPadding(side, systemTopInsetPx + (int) (10 * density), side, 0);
            }
            if (bottomNavBar != null) {
                int basePad = (int) (8 * density);
                bottomNavBar.setPadding(0, basePad, 0, systemBottomInsetPx + basePad);
            }
            if (tvActiveIntentionPill != null) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) tvActiveIntentionPill.getLayoutParams();
                lp.bottomMargin = systemBottomInsetPx + (int) (88 * density);
                tvActiveIntentionPill.setLayoutParams(lp);
            }
            int tabBottomPad = systemBottomInsetPx + (int) (90 * density);
            if (tabQuestsView != null) {
                tabQuestsView.setPadding(0, systemTopInsetPx, 0, tabBottomPad);
            }
            if (tabLeaderboardView != null) {
                tabLeaderboardView.setPadding(0, systemTopInsetPx, 0, tabBottomPad);
            }
            if (tabImpactView != null) {
                tabImpactView.setPadding(0, systemTopInsetPx, 0, tabBottomPad);
            }
            if (tabStatsView != null) {
                tabStatsView.setPadding(0, systemTopInsetPx, 0, tabBottomPad);
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private void animateSpringBounce(View view, float startScale) {
        if (view == null) return;
        view.setScaleX(startScale);
        view.setScaleY(startScale);
        SpringAnimation sx = new SpringAnimation(view, DynamicAnimation.SCALE_X, 1.0f);
        SpringAnimation sy = new SpringAnimation(view, DynamicAnimation.SCALE_Y, 1.0f);
        sx.getSpring().setStiffness(SpringForce.STIFFNESS_MEDIUM).setDampingRatio(0.48f);
        sy.getSpring().setStiffness(SpringForce.STIFFNESS_MEDIUM).setDampingRatio(0.48f);
        sx.start();
        sy.start();
    }

    // =========================================================================
    // NOTIFICATION PERMISSION
    // =========================================================================

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                state.settings.hasPromptedNotifications = true;
                storageManager.saveState();
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    // =========================================================================
    // HELPERS & CATALOGS
    // =========================================================================

    private String getStageDescription(int stage, long c) {
        int clamped = Math.max(1, Math.min(com.midrar.app.cinema.CinemaRenderer.MAX_STAGE, stage));
        String name = StorageManager.getStageName(clamped);
        if (clamped >= com.midrar.app.cinema.CinemaRenderer.MAX_STAGE) {
            return "✨ " + name;
        }
        return (clamped >= 599 ? "🕌 " : "🌱 ") + name;
    }

    private String formatArabic(long num) {
        String s = String.valueOf(num);
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '0' && c <= '9') {
                sb.append((char) (c - '0' + '٠'));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // =========================================================================
    // PROFILE, FEMALE ROSE THEME, AUDIO ICON & LEADERBOARD HELPERS
    // =========================================================================

    private boolean isFemaleMode() {
        return state != null && "female".equals(state.userGender);
    }

    private String getEffectiveAccentTheme() {
        String chosen = (state != null && state.settings != null && state.settings.accentTheme != null)
                ? state.settings.accentTheme : "auto";
        if ("olive".equals(chosen) || "blue".equals(chosen) || "rose".equals(chosen) || "sand".equals(chosen)) {
            return chosen;
        }
        return isFemaleMode() ? "rose" : "olive";
    }

    private int getAccentColor() {
        String t = getEffectiveAccentTheme();
        if ("rose".equals(t)) return ContextCompat.getColor(this, R.color.rose_400);
        if ("blue".equals(t)) return ContextCompat.getColor(this, R.color.theme_blue_primary);
        if ("sand".equals(t)) return ContextCompat.getColor(this, R.color.theme_sand_primary);
        return ContextCompat.getColor(this, R.color.emerald_400);
    }

    private int getAccentPillRes() {
        String t = getEffectiveAccentTheme();
        if ("rose".equals(t)) return R.drawable.bg_pill_rose;
        if ("blue".equals(t)) return R.drawable.bg_pill_blue;
        if ("sand".equals(t)) return R.drawable.bg_pill_sand;
        return R.drawable.bg_pill_emerald;
    }

    private void updateAudioToggleIcon(boolean isMuted) {
        if (btnToggleAudio == null) return;
        btnToggleAudio.setImageResource(isMuted ? R.drawable.ic_sound_off : R.drawable.ic_sound_on);
        btnToggleAudio.setColorFilter(isMuted
                ? ContextCompat.getColor(this, R.color.text_muted)
                : ContextCompat.getColor(this, R.color.gold_400));
    }

    private void showProfileDialog(boolean cancelable, Runnable onDone) {
        String oldGender = state.userGender;
        new OnboardingDialog(
                this,
                state,
                cancelable,
                preview -> {
                    pendingAvatarPreview = preview;
                    photoPickerLauncher.launch("image/*");
                },
                (name, age, gender) -> {
                    state.userName = name;
                    state.userAge = age;
                    state.userGender = gender;
                    state.hasCompletedOnboarding = true;
                    storageManager.saveStateSync();
                    NotificationScheduler.rescheduleAll(this);
                    MidrarOasisWidgetProvider.updateAllWidgets(this);
                    LeaderboardManager.syncUserScoreQuietly(this, state);
        RemoteConfigManager.checkRemoteAdminUpdates(this);

                    boolean female = "female".equals(gender);
                    String welcome = female
                            ? "أهلاً بكِ يا " + name + " في مدرار.. لا تنسي ذكر الله 🌸"
                            : "أهلاً بك يا " + name + " في مدرار.. لا تنسَ ذكر الله 🌿";
                    Toast.makeText(this, welcome, Toast.LENGTH_LONG).show();

                    if (oldGender == null || !oldGender.equals(gender)) {
                        recreate();
                        return;
                    }
                    updateOasisTab();
                    updateStatsTab();
                    if (onDone != null) onDone.run();
                }
        ).show();
    }

    private String saveAvatarLocally(Uri sourceUri) {
        try (InputStream is = getContentResolver().openInputStream(sourceUri)) {
            if (is == null) return null;
            Bitmap decoded = BitmapFactory.decodeStream(is);
            if (decoded == null) return null;
            int size = Math.min(decoded.getWidth(), decoded.getHeight());
            int x = (decoded.getWidth() - size) / 2;
            int y = (decoded.getHeight() - size) / 2;
            Bitmap square = Bitmap.createBitmap(decoded, x, y, size, size);
            Bitmap scaled = Bitmap.createScaledBitmap(square, 256, 256, true);
            if (square != decoded) square.recycle();
            decoded.recycle();

            File outFile = new File(getFilesDir(), "user_avatar.jpg");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos);
                fos.flush();
            }
            scaled.recycle();
            return outFile.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private void applyAvatarToView(ImageView iv, String path) {
        if (iv == null) return;
        if (path != null && !path.isEmpty()) {
            File f = new File(path);
            if (f.exists()) {
                Bitmap bmp = BitmapFactory.decodeFile(path);
                if (bmp != null) {
                    iv.setPadding(0, 0, 0, 0);
                    iv.setColorFilter(null);
                    iv.setImageBitmap(bmp);
                    return;
                }
            }
        }
        iv.setImageResource(R.drawable.ic_nav_stats);
        iv.setColorFilter(getAccentColor());
    }

    private void updateLeaderboardTab() {
        if (tabLeaderboardView == null) return;
        state = storageManager.getState();
        TextView tvTitle = tabLeaderboardView.findViewById(R.id.tv_lb_page_title);
        LinearLayout lbContainer = tabLeaderboardView.findViewById(R.id.ll_leaderboard_container);
        TextView tvLbStatus = tabLeaderboardView.findViewById(R.id.tv_leaderboard_status);
        TextView btnRefreshLb = tabLeaderboardView.findViewById(R.id.btn_refresh_leaderboard);

        if (tvTitle != null) tvTitle.setTextColor(getAccentColor());
        if (btnRefreshLb != null) {
            btnRefreshLb.setTextColor(getAccentColor());
            btnRefreshLb.setOnClickListener(v -> {
                haptics.lightTap();
                if (tvLbStatus != null) tvLbStatus.setText("جاري التحديث من السيرفر... ↻");
                loadLeaderboardInto(lbContainer, tvLbStatus);
            });
        }
        loadLeaderboardInto(lbContainer, tvLbStatus);
    }

    private void setPodiumSlot(TextView tvName, TextView tvScore, LeaderboardManager.LeaderboardEntry entry) {
        if (tvName == null || tvScore == null) return;
        if (entry == null) {
            tvName.setText("—");
            tvScore.setText("٠ 💧");
            return;
        }
        String nm = (entry.display_name != null && !entry.display_name.isEmpty()) ? entry.display_name : "مستغفر";
        tvName.setText(nm);
        tvScore.setText(formatArabic(entry.total_istighfar) + " 💧");
    }

    private void loadLeaderboardInto(LinearLayout container, TextView tvStatus) {
        if (container == null) return;
        LeaderboardManager.syncAndFetchTop(this, state, (onlineSynced, entries, statusMsg) -> {
            if (tvStatus != null && statusMsg != null) {
                tvStatus.setText(statusMsg);
            }
            // Update Weekly Collective Community Challenge Progress Bar
            long communitySum = 0L;
            for (LeaderboardManager.LeaderboardEntry e : entries) {
                communitySum += Math.max(0L, e.total_istighfar);
            }
            if (tabLeaderboardView != null) {
                // Populate Top-3 Podium
                TextView p1n = tabLeaderboardView.findViewById(R.id.tv_podium_1_name);
                TextView p1s = tabLeaderboardView.findViewById(R.id.tv_podium_1_score);
                TextView p2n = tabLeaderboardView.findViewById(R.id.tv_podium_2_name);
                TextView p2s = tabLeaderboardView.findViewById(R.id.tv_podium_2_score);
                TextView p3n = tabLeaderboardView.findViewById(R.id.tv_podium_3_name);
                TextView p3s = tabLeaderboardView.findViewById(R.id.tv_podium_3_score);
                setPodiumSlot(p1n, p1s, entries.size() > 0 ? entries.get(0) : null);
                setPodiumSlot(p2n, p2s, entries.size() > 1 ? entries.get(1) : null);
                setPodiumSlot(p3n, p3s, entries.size() > 2 ? entries.get(2) : null);

                // Populate Weekly Collective Challenge
                TextView tvChallenge = tabLeaderboardView.findViewById(R.id.tv_weekly_challenge_count);
                ProgressBar pbChallenge = tabLeaderboardView.findViewById(R.id.pb_weekly_challenge);
                long weeklyGoal = 100000L;
                int pct = (int) Math.min(100L, (communitySum * 100L) / weeklyGoal);
                if (tvChallenge != null) {
                    tvChallenge.setText("مجموع ذكر المجتمع حتى الآن: " + formatArabic(communitySum) + " / ١٠٠,٠٠٠ 💧 (" + formatArabic(pct) + "%)");
                }
                if (pbChallenge != null) {
                    pbChallenge.setProgress(Math.max(communitySum > 0 ? 2 : 0, pct));
                }
            }

            container.removeAllViews();
            float d = getResources().getDisplayMetrics().density;
            int rank = 1;
            for (LeaderboardManager.LeaderboardEntry e : entries) {
                boolean isMe = state.userId != null && state.userId.equals(e.user_id);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundResource(isMe ? getAccentPillRes() : R.drawable.bg_pill_dark);
                row.setPadding((int) (12 * d), (int) (8 * d), (int) (12 * d), (int) (8 * d));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, (int) (3 * d), 0, (int) (3 * d));
                row.setLayoutParams(lp);

                TextView tvRank = new TextView(this);
                String medal = (rank == 1) ? "🥇" : (rank == 2 ? "🥈" : (rank == 3 ? "🥉" : "#" + formatArabic(rank)));
                tvRank.setText(medal);
                tvRank.setTextSize(13f);
                tvRank.setTypeface(null, Typeface.BOLD);
                tvRank.setTextColor(isMe ? Color.WHITE : ContextCompat.getColor(this, R.color.gold_400));
                tvRank.setPadding(0, 0, (int) (8 * d), 0);
                row.addView(tvRank);

                TextView tvName = new TextView(this);
                String label = (e.display_name != null && !e.display_name.isEmpty()) ? e.display_name : "مستغفر";
                if (isMe) label += " (أنت)";
                tvName.setText(label);
                tvName.setTextSize(12.5f);
                tvName.setTypeface(null, isMe ? Typeface.BOLD : Typeface.NORMAL);
                tvName.setTextColor(isMe ? Color.WHITE : ContextCompat.getColor(this, R.color.text_primary));
                tvName.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
                row.addView(tvName);

                TextView tvScore = new TextView(this);
                tvScore.setText("💧 " + formatArabic(e.total_istighfar));
                tvScore.setTextSize(12f);
                tvScore.setTypeface(null, Typeface.BOLD);
                tvScore.setTextColor(isMe ? Color.WHITE : getAccentColor());
                row.addView(tvScore);

                container.addView(row);
                rank++;
            }
        });
    }

    // =========================================================================
    // V3 MINIMALIST WORSHIP & HABIT TRACKER + COLOR PALETTE PICKER
    // =========================================================================

    private boolean habitSubTabsBound = false;
    private int activeQuestsSubTab = 0; // 0=المتابعة, 1=المصحف والورد, 2=مكتبة الأذكار
    private boolean quranPanelBound = false;

    private void bindHabitSubTabListeners() {
        if (habitSubTabsBound || tabQuestsView == null) return;
        habitSubTabsBound = true;
        View btnSubTracker = tabQuestsView.findViewById(R.id.btn_subtab_tracker);
        View btnSubQuran = tabQuestsView.findViewById(R.id.btn_subtab_quran);
        View btnSubDhikr = tabQuestsView.findViewById(R.id.btn_subtab_dhikr);
        if (btnSubTracker != null) {
            btnSubTracker.setOnClickListener(v -> {
                activeQuestsSubTab = 0;
                showingDhikrSubTab = false;
                updateHabitSubTabs();
            });
        }
        if (btnSubQuran != null) {
            btnSubQuran.setOnClickListener(v -> {
                activeQuestsSubTab = 1;
                showingDhikrSubTab = false;
                updateHabitSubTabs();
            });
        }
        if (btnSubDhikr != null) {
            btnSubDhikr.setOnClickListener(v -> {
                activeQuestsSubTab = 2;
                showingDhikrSubTab = true;
                updateHabitSubTabs();
            });
        }
    }

    private void setupAccentPaletteButtons() {
        if (tabStatsView == null) return;
        int[] ids = {R.id.btn_accent_olive, R.id.btn_accent_blue, R.id.btn_accent_rose, R.id.btn_accent_sand};
        String[] keys = {"olive", "blue", "rose", "sand"};
        String current = getEffectiveAccentTheme();
        for (int i = 0; i < ids.length; i++) {
            final String key = keys[i];
            TextView btn = tabStatsView.findViewById(ids[i]);
            if (btn == null) continue;
            btn.setAlpha(key.equals(current) ? 1.0f : 0.62f);
            btn.setOnClickListener(v -> {
                if (state.settings == null) state.settings = new com.midrar.app.data.AppSettings();
                state.settings.accentTheme = key;
                storageManager.saveStateSync();
                haptics.gentleTick();
                recreate();
            });
        }
    }

    private void updateHabitSubTabs() {
        if (tabQuestsView == null) return;
        View panelTracker = tabQuestsView.findViewById(R.id.ll_panel_tracker);
        View panelQuran = tabQuestsView.findViewById(R.id.ll_panel_quran);
        View panelDhikr = tabQuestsView.findViewById(R.id.ll_panel_dhikr);
        TextView tvTracker = tabQuestsView.findViewById(R.id.tv_subtab_tracker);
        TextView tvQuran = tabQuestsView.findViewById(R.id.tv_subtab_quran);
        TextView tvDhikr = tabQuestsView.findViewById(R.id.tv_subtab_dhikr);
        View lineTracker = tabQuestsView.findViewById(R.id.view_subtab_tracker_line);
        View lineQuran = tabQuestsView.findViewById(R.id.view_subtab_quran_line);
        View lineDhikr = tabQuestsView.findViewById(R.id.view_subtab_dhikr_line);
        int accent = getAccentColor();
        int muted = ContextCompat.getColor(this, R.color.text_secondary);

        if (panelTracker != null) {
            panelTracker.setVisibility(activeQuestsSubTab == 0 ? View.VISIBLE : View.GONE);
            if (activeQuestsSubTab == 0) { panelTracker.setAlpha(0.85f); panelTracker.animate().alpha(1f).setDuration(200).start(); }
        }
        if (panelQuran != null) {
            panelQuran.setVisibility(activeQuestsSubTab == 1 ? View.VISIBLE : View.GONE);
            if (activeQuestsSubTab == 1) {
                panelQuran.setAlpha(0.85f);
                panelQuran.animate().alpha(1f).setDuration(200).start();
                refreshQuranWirdPanel();
            }
        }
        if (panelDhikr != null) {
            panelDhikr.setVisibility(activeQuestsSubTab == 2 ? View.VISIBLE : View.GONE);
            if (activeQuestsSubTab == 2) { panelDhikr.setAlpha(0.85f); panelDhikr.animate().alpha(1f).setDuration(200).start(); }
        }
        if (tvTracker != null) tvTracker.setTextColor(activeQuestsSubTab == 0 ? accent : muted);
        if (tvQuran != null) tvQuran.setTextColor(activeQuestsSubTab == 1 ? accent : muted);
        if (tvDhikr != null) tvDhikr.setTextColor(activeQuestsSubTab == 2 ? accent : muted);
        if (lineTracker != null) lineTracker.setBackgroundColor(activeQuestsSubTab == 0 ? accent : Color.TRANSPARENT);
        if (lineQuran != null) lineQuran.setBackgroundColor(activeQuestsSubTab == 1 ? accent : Color.TRANSPARENT);
        if (lineDhikr != null) lineDhikr.setBackgroundColor(activeQuestsSubTab == 2 ? accent : Color.TRANSPARENT);
    }

    private void refreshQuranWirdPanel() {
        if (tabQuestsView == null) return;
        state = storageManager.getState();
        if (state == null) return;
        if (state.settings == null) state.settings = new com.midrar.app.data.AppSettings();

        String today = HabitTrackerManager.getTodayKey();
        if (!today.equals(state.settings.quranLastReadDate)) {
            state.settings.quranPagesReadToday = 0;
        }
        int dailyPages = Math.max(1, state.settings.quranDailyPages);
        int curPage = Math.max(1, Math.min(604, state.settings.quranCurrentPage));
        int readToday = Math.max(0, state.settings.quranPagesReadToday);
        int khatmahDays = (int) Math.ceil(604.0 / dailyPages);

        TextView tvKhatmah = tabQuestsView.findViewById(R.id.tv_wird_khatmah_est);
        TextView tvStatus = tabQuestsView.findViewById(R.id.tv_wird_today_status);
        ProgressBar pbWird = tabQuestsView.findViewById(R.id.pb_wird_progress);
        TextView tvPagesVal = tabQuestsView.findViewById(R.id.tv_wird_pages_value);
        TextView btnTime = tabQuestsView.findViewById(R.id.btn_wird_pick_time);
        Switch swReminder = tabQuestsView.findViewById(R.id.switch_wird_reminder);
        TextView btnStart = tabQuestsView.findViewById(R.id.btn_start_quran_wird);

        if (tvKhatmah != null) {
            tvKhatmah.setText("ختمة في " + QuranRepository.toArabicDigits(khatmahDays) + " يوماً");
            tvKhatmah.setTextColor(getAccentColor());
        }
        if (tvStatus != null) {
            tvStatus.setText("قرأت " + QuranRepository.toArabicDigits(readToday) + " من "
                    + QuranRepository.toArabicDigits(dailyPages) + " صفحات اليوم • الموضع الحالي: صفحة "
                    + QuranRepository.toArabicDigits(curPage));
        }
        if (pbWird != null) {
            int pct = Math.min(100, (int) ((readToday * 100f) / dailyPages));
            pbWird.setProgress(pct);
        }
        if (tvPagesVal != null) {
            tvPagesVal.setText(QuranRepository.toArabicDigits(dailyPages) + (dailyPages == 1 ? " صفحة" : " صفحات"));
            tvPagesVal.setTextColor(getAccentColor());
        }
        if (btnTime != null) {
            int h = state.settings.quranWirdHour;
            int m = state.settings.quranWirdMinute;
            int h12 = (h % 12 == 0) ? 12 : (h % 12);
            String ampm = (h >= 12) ? "م" : "ص";
            String minStr = (m < 10 ? "0" : "") + m;
            btnTime.setText("⏰ " + QuranRepository.toArabicDigits(h12) + ":" + minStr + " " + ampm);
            btnTime.setTextColor(getAccentColor());
        }
        if (swReminder != null) {
            swReminder.setOnCheckedChangeListener(null);
            swReminder.setChecked(state.settings.quranWirdReminderEnabled);
            swReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
                state.settings.quranWirdReminderEnabled = isChecked;
                storageManager.saveStateAsync();
                NotificationScheduler.rescheduleAll(this);
                haptics.lightTap();
                Toast.makeText(this, isChecked ? "تم تفعيل إشعار الورد اليومي 📖" : "تم إيقاف إشعار الورد اليومي", Toast.LENGTH_SHORT).show();
            });
        }
        if (btnStart != null) {
            btnStart.setBackgroundResource(getAccentPillRes());
            btnStart.setText("افتح المصحف وابدأ ورد اليوم (صفحة " + QuranRepository.toArabicDigits(curPage) + ") 📖");
        }

        if (!quranPanelBound) {
            quranPanelBound = true;
            View btnMinus = tabQuestsView.findViewById(R.id.btn_wird_pages_minus);
            View btnPlus = tabQuestsView.findViewById(R.id.btn_wird_pages_plus);
            if (btnMinus != null) {
                btnMinus.setOnClickListener(v -> {
                    if (state.settings.quranDailyPages > 1) {
                        state.settings.quranDailyPages--;
                        storageManager.saveStateAsync();
                        NotificationScheduler.rescheduleAll(this);
                        haptics.lightTap();
                        refreshQuranWirdPanel();
                    }
                });
            }
            if (btnPlus != null) {
                btnPlus.setOnClickListener(v -> {
                    if (state.settings.quranDailyPages < 30) {
                        state.settings.quranDailyPages++;
                        storageManager.saveStateAsync();
                        NotificationScheduler.rescheduleAll(this);
                        haptics.lightTap();
                        refreshQuranWirdPanel();
                    }
                });
            }
            if (btnTime != null) {
                btnTime.setOnClickListener(v -> {
                    haptics.lightTap();
                    new TimePickerDialog(this, (view, hourOfDay, minute) -> {
                        state.settings.quranWirdHour = hourOfDay;
                        state.settings.quranWirdMinute = minute;
                        state.settings.quranWirdReminderEnabled = true;
                        storageManager.saveStateAsync();
                        NotificationScheduler.rescheduleAll(this);
                        refreshQuranWirdPanel();
                        Toast.makeText(this, "تم ضبط تذكير «ابدأ وردك اليومي» بنجاح ⏰", Toast.LENGTH_SHORT).show();
                    }, state.settings.quranWirdHour, state.settings.quranWirdMinute, false).show();
                });
            }
            if (btnStart != null) {
                btnStart.setOnClickListener(v -> {
                    haptics.lightTap();
                    int pStart = Math.max(1, Math.min(604, state.settings.quranCurrentPage));
                    QuranReaderDialog.show(this, pStart, () -> {
                        refreshQuranWirdPanel();
                        updateQuestsTab();
                    });
                });
            }
            EditText etSearch = tabQuestsView.findViewById(R.id.et_quran_surah_search);
            if (etSearch != null) {
                etSearch.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        populateQuranSurahList(s != null ? s.toString() : "");
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
            }
            populateQuranSurahList("");
        }
    }

    private void populateQuranSurahList(String query) {
        if (tabQuestsView == null) return;
        LinearLayout container = tabQuestsView.findViewById(R.id.ll_quran_surahs_container);
        if (container == null) return;
        container.removeAllViews();

        String q = query != null ? query.trim() : "";
        int accent = getAccentColor();
        int primary = ContextCompat.getColor(this, R.color.text_primary);
        int secondary = ContextCompat.getColor(this, R.color.text_secondary);
        float d = getResources().getDisplayMetrics().density;

        // If user typed a valid Mushaf page number (1..604), show quick jump button
        try {
            int pNum = Integer.parseInt(q);
            if (pNum >= 1 && pNum <= 604) {
                TextView jumpRow = new TextView(this);
                jumpRow.setText("📖 الانتقال مباشرة إلى صفحة " + QuranRepository.toArabicDigits(pNum));
                jumpRow.setTextColor(Color.WHITE);
                jumpRow.setTextSize(14);
                jumpRow.setTypeface(Typeface.DEFAULT_BOLD);
                jumpRow.setBackgroundResource(getAccentPillRes());
                jumpRow.setPadding((int)(16*d), (int)(12*d), (int)(16*d), (int)(12*d));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = (int)(8*d);
                jumpRow.setLayoutParams(lp);
                jumpRow.setOnClickListener(v -> {
                    haptics.lightTap();
                    QuranReaderDialog.show(this, pNum, () -> {
                        refreshQuranWirdPanel();
                        updateQuestsTab();
                    });
                });
                container.addView(jumpRow);
            }
        } catch (NumberFormatException ignored) {}

        for (QuranRepository.SurahMeta surah : QuranRepository.SURAHS) {
            if (!q.isEmpty() && !surah.name.contains(q) && !String.valueOf(surah.number).equals(q)) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card_surface);
            row.setPadding((int)(14*d), (int)(12*d), (int)(14*d), (int)(12*d));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = (int)(8*d);
            row.setLayoutParams(rlp);

            TextView tvNum = new TextView(this);
            tvNum.setText(QuranRepository.toArabicDigits(surah.number));
            tvNum.setTextColor(accent);
            tvNum.setTextSize(13);
            tvNum.setTypeface(Typeface.DEFAULT_BOLD);
            tvNum.setGravity(android.view.Gravity.CENTER);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams((int)(34*d), (int)(34*d));
            tvNum.setLayoutParams(nlp);
            row.addView(tvNum);

            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            mlp.setMarginStart((int)(10*d));
            mid.setLayoutParams(mlp);

            TextView tvName = new TextView(this);
            tvName.setText("سورة " + surah.name);
            tvName.setTextColor(primary);
            tvName.setTextSize(15);
            tvName.setTypeface(Typeface.DEFAULT_BOLD);
            mid.addView(tvName);

            TextView tvSub = new TextView(this);
            tvSub.setText((surah.isMeccan ? "مكية" : "مدنية") + " • " + QuranRepository.toArabicDigits(surah.ayahCount) + " آية");
            tvSub.setTextColor(secondary);
            tvSub.setTextSize(11.5f);
            mid.addView(tvSub);
            row.addView(mid);

            TextView tvPage = new TextView(this);
            tvPage.setText("ص " + QuranRepository.toArabicDigits(surah.startPage));
            tvPage.setTextColor(accent);
            tvPage.setTextSize(12);
            tvPage.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(tvPage);

            final int targetPage = surah.startPage;
            row.setOnClickListener(v -> {
                haptics.lightTap();
                QuranReaderDialog.show(this, targetPage, () -> {
                    refreshQuranWirdPanel();
                    updateQuestsTab();
                });
            });
            container.addView(row);
        }

        // Full-text Ayah search across all 6,236 verses (e.g. "يا ايها الكافرون")
        if (q.length() >= 2 && !q.matches("\\d+")) {
            QuranRepository.searchAyahs(this, q, matches -> {
                if (tabQuestsView == null || matches == null || matches.isEmpty()) return;
                EditText etNow = tabQuestsView.findViewById(R.id.et_quran_surah_search);
                String curQ = (etNow != null && etNow.getText() != null) ? etNow.getText().toString().trim() : "";
                if (!curQ.equals(q)) return;

                TextView tvAyahHeader = new TextView(this);
                tvAyahHeader.setText("✨ نتائج البحث في الآيات الكريمة (" + QuranRepository.toArabicDigits(matches.size()) + ")");
                tvAyahHeader.setTextColor(accent);
                tvAyahHeader.setTextSize(13.5f);
                tvAyahHeader.setTypeface(Typeface.DEFAULT_BOLD);
                tvAyahHeader.setPadding(0, (int)(10*d), 0, (int)(8*d));
                container.addView(tvAyahHeader, 0);

                int insertIdx = 1;
                for (QuranRepository.AyahItem ayah : matches) {
                    LinearLayout aCard = new LinearLayout(this);
                    aCard.setOrientation(LinearLayout.VERTICAL);
                    aCard.setBackgroundResource(R.drawable.bg_card_surface);
                    aCard.setPadding((int)(14*d), (int)(12*d), (int)(14*d), (int)(12*d));
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    alp.bottomMargin = (int)(8*d);
                    aCard.setLayoutParams(alp);

                    TextView tvAyahTxt = new TextView(this);
                    tvAyahTxt.setText("﴿ " + ayah.text + " ﴾");
                    tvAyahTxt.setTextColor(primary);
                    tvAyahTxt.setTextSize(15);
                    tvAyahTxt.setTypeface(Typeface.DEFAULT_BOLD);
                    aCard.addView(tvAyahTxt);

                    TextView tvMeta = new TextView(this);
                    tvMeta.setText(ayah.surahName + " • الآية " + QuranRepository.toArabicDigits(ayah.numberInSurah)
                            + " • صفحة " + QuranRepository.toArabicDigits(ayah.page));
                    tvMeta.setTextColor(accent);
                    tvMeta.setTextSize(11.5f);
                    tvMeta.setPadding(0, (int)(5*d), 0, 0);
                    aCard.addView(tvMeta);

                    final int ayahPage = ayah.page;
                    aCard.setOnClickListener(v -> {
                        haptics.lightTap();
                        QuranReaderDialog.show(this, ayahPage, () -> {
                            refreshQuranWirdPanel();
                            updateQuestsTab();
                        });
                    });
                    container.addView(aCard, insertIdx++);
                }
            });
        }
    }

    private void updateHabitTrackerUI() {
        if (tabQuestsView == null) return;
        if (selectedHabitDateKey == null || selectedHabitDateKey.isEmpty()) {
            selectedHabitDateKey = HabitTrackerManager.getTodayKey();
        }
        int accent = getAccentColor();
        float d = getResources().getDisplayMetrics().density;

        TextView tvDayName = tabQuestsView.findViewById(R.id.tv_habit_day_name);
        TextView tvDates = tabQuestsView.findViewById(R.id.tv_habit_dates);
        TextView tvPct = tabQuestsView.findViewById(R.id.tv_habit_daily_pct);
        ProgressBar pbRing = tabQuestsView.findViewById(R.id.pb_habit_daily_ring);

        int pct = HabitTrackerManager.computeDailyScorePercent(state, selectedHabitDateKey);
        if (tvDayName != null) tvDayName.setText(HabitTrackerManager.getArabicDayNameForKey(selectedHabitDateKey));
        String hijri = HabitTrackerManager.getHijriDateString(selectedHabitDateKey);
        if (tvDates != null) {
            tvDates.setText(hijri.isEmpty() ? selectedHabitDateKey : (hijri + "  •  " + selectedHabitDateKey));
        }
        if (tvPct != null) tvPct.setText(pct + "%");
        if (pbRing != null) {
            pbRing.setProgress(pct);
            pbRing.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        }

        LinearLayout weekStrip = tabQuestsView.findViewById(R.id.ll_habit_week_strip);
        if (weekStrip != null) {
            weekStrip.removeAllViews();
            List<HabitTrackerManager.DaySlot> week = HabitTrackerManager.buildCurrentWeek(state);
            for (HabitTrackerManager.DaySlot slot : week) {
                LinearLayout col = new LinearLayout(this);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(android.view.Gravity.CENTER);
                col.setPadding(0, (int) (4 * d), 0, (int) (4 * d));

                boolean isSel = slot.dateKey.equals(selectedHabitDateKey);
                TextView tvD = new TextView(this);
                tvD.setText(slot.shortArabicDay);
                tvD.setTextSize(10.5f);
                tvD.setTextColor(isSel ? Color.WHITE : Color.parseColor("#8A9AA5"));
                col.addView(tvD);

                View dot = new View(this);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams((int) (18 * d), (int) (18 * d));
                dlp.topMargin = (int) (6 * d);
                dot.setLayoutParams(dlp);
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                if (slot.scorePct >= 70) {
                    gd.setColor(accent);
                } else if (slot.scorePct > 0) {
                    gd.setColor(Color.parseColor("#354752"));
                    gd.setStroke((int) (2 * d), accent);
                } else {
                    gd.setColor(Color.parseColor("#2A363E"));
                }
                dot.setBackground(gd);
                col.addView(dot);

                TextView tvNum = new TextView(this);
                tvNum.setText(String.valueOf(slot.dayOfMonth));
                tvNum.setTextSize(11f);
                tvNum.setPadding(0, (int) (4 * d), 0, 0);
                tvNum.setTextColor(isSel ? accent : Color.parseColor("#9AA9B3"));
                if (isSel) tvNum.setTypeface(null, android.graphics.Typeface.BOLD);
                col.addView(tvNum);

                col.setOnClickListener(v -> {
                    selectedHabitDateKey = slot.dateKey;
                    haptics.gentleTick();
                    updateHabitTrackerUI();
                });
                weekStrip.addView(col);
            }
        }

        String city = (state.settings != null && state.settings.userCity != null) ? state.settings.userCity : "عدن";
        PrayerTimeCalculator.DailyPrayers prayers = PrayerTimeCalculator.getActivePrayers(state.settings);
        String[] pNames = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
        int[] pIcons = {R.drawable.ic_line_fajr, R.drawable.ic_line_dhuhr, R.drawable.ic_line_asr, R.drawable.ic_line_maghrib, R.drawable.ic_line_isha};
        String[] pTimes = {
                PrayerTimeCalculator.formatTime12h(prayers.fajrMin),
                PrayerTimeCalculator.formatTime12h(prayers.dhuhrMin),
                PrayerTimeCalculator.formatTime12h(prayers.asrMin),
                PrayerTimeCalculator.formatTime12h(prayers.maghribMin),
                PrayerTimeCalculator.formatTime12h(prayers.ishaMin)
        };
        // V5.3: Next-Prayer Live Countdown + Offline Qibla Compass Button
        TextView tvNextPrayerTitle = tabQuestsView.findViewById(R.id.tv_next_prayer_title);
        TextView tvNextPrayerCountdown = tabQuestsView.findViewById(R.id.tv_next_prayer_countdown);
        TextView btnOpenQibla = tabQuestsView.findViewById(R.id.btn_open_qibla);
        if (tvNextPrayerCountdown != null) {
            java.util.Calendar nowCal = java.util.Calendar.getInstance();
            int nowMin = nowCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + nowCal.get(java.util.Calendar.MINUTE);
            int[] pMins = {prayers.fajrMin, prayers.dhuhrMin, prayers.asrMin, prayers.maghribMin, prayers.ishaMin};
            int nextIdx = 0;
            int diffMin = (pMins[0] + 1440) - nowMin;
            for (int pi = 0; pi < pMins.length; pi++) {
                if (pMins[pi] > nowMin) {
                    nextIdx = pi;
                    diffMin = pMins[pi] - nowMin;
                    break;
                }
            }
            int remH = Math.max(0, diffMin / 60);
            int remM = Math.max(0, diffMin % 60);
            String hhmm = String.format(java.util.Locale.US, "%02d:%02d", remH, remM);
            StringBuilder arTime = new StringBuilder();
            for (char ch : hhmm.toCharArray()) {
                arTime.append((ch >= '0' && ch <= '9') ? (char) (ch - '0' + '٠') : ch);
            }
            tvNextPrayerCountdown.setText("باقي على صلاة " + pNames[nextIdx] + " " + arTime);
            if (tvNextPrayerTitle != null) {
                tvNextPrayerTitle.setText("الصلاة القادمة (" + PrayerTimeCalculator.formatMinutesArabic(pMins[nextIdx]) + ") · " + city);
            }
        }
        if (btnOpenQibla != null) {
            GradientDrawable qBg = new GradientDrawable();
            qBg.setCornerRadius(14 * d);
            qBg.setColor(Color.parseColor("#163329"));
            qBg.setStroke((int) (1.2f * d), accent);
            btnOpenQibla.setBackground(qBg);
            btnOpenQibla.setOnClickListener(v -> {
                haptics.gentleTick();
                QiblaCompassDialog.show(MainActivity.this, state);
            });
        }

        // V5.4: Midrar Weekly Worship Coach ("مرشد الأسبوع" — Heart Helper moved to floating sparkle button)
        TextView btnAiWeekly = tabQuestsView.findViewById(R.id.btn_ai_weekly_coach);
        if (btnAiWeekly != null) {
            GradientDrawable wBg = new GradientDrawable();
            wBg.setCornerRadius(16 * d);
            wBg.setColor(ContextCompat.getColor(this, R.color.bg_habit_surface));
            wBg.setStroke((int) (1f * d), ContextCompat.getColor(this, R.color.bg_card_border));
            btnAiWeekly.setBackground(wBg);
            btnAiWeekly.setOnClickListener(v -> {
                haptics.gentleTick();
                MidrarAiDialog.showWeeklyCoach(MainActivity.this, state, suggestedDhikr -> {
                    Toast.makeText(MainActivity.this, "🌿 ذكرك المقترح: " + suggestedDhikr, Toast.LENGTH_LONG).show();
                    selectTab(0);
                });
            });
        }

        TextView tvPrayersCount = tabQuestsView.findViewById(R.id.tv_habit_prayers_count);
        if (tvPrayersCount != null) {
            tvPrayersCount.setText(HabitTrackerManager.countDone(state, selectedHabitDateKey, HabitTrackerManager.PRAYERS) + "/5");
        }
        LinearLayout prayersRow = tabQuestsView.findViewById(R.id.ll_habit_prayers_row);
        if (prayersRow != null) {
            prayersRow.removeAllViews();
            for (int i = 0; i < HabitTrackerManager.PRAYERS.length; i++) {
                final String pKey = HabitTrackerManager.PRAYERS[i];
                boolean done = HabitTrackerManager.isDone(state, selectedHabitDateKey, pKey);

                LinearLayout card = new LinearLayout(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i < 4) lp.setMarginEnd((int) (6 * d));
                card.setLayoutParams(lp);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(android.view.Gravity.CENTER);
                card.setPadding((int) (4 * d), (int) (10 * d), (int) (4 * d), (int) (10 * d));

                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(16 * d);
                bg.setColor(ContextCompat.getColor(this, R.color.bg_habit_surface));
                bg.setStroke((int) ((done ? 1.8f : 1f) * d), done ? accent : ContextCompat.getColor(this, R.color.bg_card_border));
                card.setBackground(bg);

                TextView tvName = new TextView(this);
                tvName.setText(pNames[i]);
                tvName.setTextSize(11.5f);
                tvName.setTextColor(done ? accent : ContextCompat.getColor(this, R.color.text_secondary));
                if (done) tvName.setTypeface(null, android.graphics.Typeface.BOLD);
                card.addView(tvName);

                ImageView ivIc = new ImageView(this);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams((int) (22 * d), (int) (22 * d));
                ilp.topMargin = (int) (6 * d);
                ilp.bottomMargin = (int) (6 * d);
                ivIc.setLayoutParams(ilp);
                ivIc.setImageResource(pIcons[i]);
                ivIc.setColorFilter(done ? accent : ContextCompat.getColor(this, R.color.text_secondary));
                card.addView(ivIc);

                TextView tvTm = new TextView(this);
                tvTm.setText(pTimes[i].replace(" ص", "").replace(" م", ""));
                tvTm.setTextSize(11f);
                tvTm.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
                tvTm.setTypeface(null, android.graphics.Typeface.BOLD);
                card.addView(tvTm);

                card.setOnClickListener(v -> {
                    HabitTrackerManager.toggle(state, selectedHabitDateKey, pKey);
                    storageManager.saveState();
                    haptics.gentleTick();
                    animateSpringBounce(card, 0.93f);
                    updateHabitTrackerUI();
                });
                prayersRow.addView(card);
            }
        }

        LinearLayout adhkarBox = tabQuestsView.findViewById(R.id.ll_habit_adhkar_container);
        if (adhkarBox != null) {
            adhkarBox.removeAllViews();
            addHabitRow(adhkarBox, "adhkar_morning", "أذكار الصباح", "افتح الورد المتسلسل أو اضغط للتعليم", R.drawable.ic_line_fajr, true, true);
            addHabitRow(adhkarBox, "adhkar_evening", "أذكار المساء", "افتح الورد المتسلسل أو اضغط للتعليم", R.drawable.ic_line_maghrib, true, false);
            addHabitRow(adhkarBox, "adhkar_sleep", "أذكار النوم", "افتح الورد المتسلسل أو اضغط للتعليم", R.drawable.ic_line_sleep, true, false);
        }

        LinearLayout quranBox = tabQuestsView.findViewById(R.id.ll_habit_quran_container);
        if (quranBox != null) {
            quranBox.removeAllViews();
            addHabitRow(quranBox, "quran_daily", "قراءة القرآن", "ورد يومي من القرآن الكريم", R.drawable.ic_line_quran, false, false);
        }

        TextView tvDailyCnt = tabQuestsView.findViewById(R.id.tv_habit_daily_count);
        if (tvDailyCnt != null) {
            tvDailyCnt.setText(HabitTrackerManager.countDone(state, selectedHabitDateKey, HabitTrackerManager.DAILY_WORSHIP) + "/1");
        }
        LinearLayout dailyBox = tabQuestsView.findViewById(R.id.ll_habit_daily_container);
        if (dailyBox != null) {
            dailyBox.removeAllViews();
            addHabitRow(dailyBox, "duha", "صلاة الضحى", "من ٢ إلى ٨ ركعات بعد شروق الشمس", R.drawable.ic_line_dhuhr, false, false);
        }

        TextView tvSunnahCnt = tabQuestsView.findViewById(R.id.tv_habit_sunnah_count);
        if (tvSunnahCnt != null) {
            tvSunnahCnt.setText(HabitTrackerManager.countDone(state, selectedHabitDateKey, HabitTrackerManager.SUNNAH) + "/7");
        }
        LinearLayout sunnahBox = tabQuestsView.findViewById(R.id.ll_habit_sunnah_container);
        if (sunnahBox != null) {
            sunnahBox.removeAllViews();
            addHabitRow(sunnahBox, "sunnah_fajr", "سنة الفجر", "ركعتان قبل صلاة الفجر", R.drawable.ic_line_kaaba, false, false);
            addHabitRow(sunnahBox, "sunnah_dhuhr_pre", "سنة الظهر القبلية", "٤ ركعات قبل صلاة الظهر", R.drawable.ic_line_kaaba, false, false);
            addHabitRow(sunnahBox, "sunnah_dhuhr_post", "سنة الظهر البعدية", "ركعتان بعد صلاة الظهر", R.drawable.ic_line_kaaba, false, false);
            addHabitRow(sunnahBox, "sunnah_maghrib", "سنة المغرب", "ركعتان بعد صلاة المغرب", R.drawable.ic_line_kaaba, false, false);
            addHabitRow(sunnahBox, "sunnah_isha", "سنة العشاء", "ركعتان بعد صلاة العشاء", R.drawable.ic_line_kaaba, false, false);
            addHabitRow(sunnahBox, "qiyam", "قيام الليل", "من بعد صلاة العشاء حتى طلوع الفجر", R.drawable.ic_line_isha, false, false);
            addHabitRow(sunnahBox, "witr", "صلاة الوتر", "ركعة أو ثلاث أو خمس أو سبع أو إحدى عشرة", R.drawable.ic_line_dua, false, false);
        }


    }

    private void addHabitRow(LinearLayout parent, String habitKey, String title, String subtitle,
                             int iconResId, boolean launchAdhkarSheet, boolean isMorningSheet) {
        float d = getResources().getDisplayMetrics().density;
        boolean done = HabitTrackerManager.isDone(state, selectedHabitDateKey, habitKey);
        int accent = getAccentColor();

        LinearLayout row = new LinearLayout(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = (int) (8 * d);
        row.setLayoutParams(rlp);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding((int) (14 * d), (int) (13 * d), (int) (14 * d), (int) (13 * d));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(18 * d);
        bg.setColor(ContextCompat.getColor(this, R.color.bg_habit_surface));
        bg.setStroke((int) ((done ? 1.6f : 1f) * d), done ? accent : ContextCompat.getColor(this, R.color.bg_card_border));
        row.setBackground(bg);

        ImageView ivIc = new ImageView(this);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams((int) (22 * d), (int) (22 * d));
        ilp.setMarginEnd((int) (12 * d));
        ivIc.setLayoutParams(ilp);
        ivIc.setImageResource(iconResId);
        ivIc.setColorFilter(done ? accent : ContextCompat.getColor(this, R.color.text_secondary));
        row.addView(ivIc);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(14f);
        tvTitle.setTextColor(done ? accent : ContextCompat.getColor(this, R.color.text_primary));
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextSize(11.5f);
        tvSub.setPadding(0, (int) (2 * d), 0, 0);
        tvSub.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        textCol.addView(tvSub);

        row.addView(textCol);

        TextView tvCheck = new TextView(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams((int) (28 * d), (int) (28 * d));
        tvCheck.setLayoutParams(clp);
        tvCheck.setGravity(android.view.Gravity.CENTER);
        tvCheck.setText(done ? "✓" : "");
        tvCheck.setTextColor(Color.WHITE);
        tvCheck.setTextSize(14f);
        tvCheck.setTypeface(null, android.graphics.Typeface.BOLD);

        GradientDrawable checkBg = new GradientDrawable();
        checkBg.setShape(GradientDrawable.OVAL);
        if (done) {
            checkBg.setColor(accent);
        } else {
            checkBg.setColor(Color.TRANSPARENT);
            checkBg.setStroke((int) (1.5f * d), ContextCompat.getColor(this, R.color.text_muted));
        }
        tvCheck.setBackground(checkBg);
        row.addView(tvCheck);

        row.setOnClickListener(v -> {
            if (launchAdhkarSheet && !done) {
                int mode = "adhkar_sleep".equals(habitKey)
                        ? AdhkarSessionSheet.MODE_SLEEP
                        : (isMorningSheet ? AdhkarSessionSheet.MODE_MORNING : AdhkarSessionSheet.MODE_EVENING);
                new AdhkarSessionSheet(this, mode, isFemaleMode(), new AdhkarSessionSheet.OnAdhkarTapCallback() {
                    @Override
                    public void onAdhkarTapped() {
                        handleIstighfarTap(-1, -1);
                    }

                    @Override
                    public void onSessionCompleted(boolean morning) {
                        HabitTrackerManager.setDone(state, selectedHabitDateKey, habitKey, true);
                        storageManager.saveState();
                        updateHabitTrackerUI();
                    }
                }).show();
            } else {
                HabitTrackerManager.toggle(state, selectedHabitDateKey, habitKey);
                storageManager.saveState();
                haptics.gentleTick();
                animateSpringBounce(row, 0.97f);
                updateHabitTrackerUI();
            }
        });

        parent.addView(row);
    }


    private void applyTabletSideMargins() {
        int swDp = getResources().getConfiguration().smallestScreenWidthDp;
        if (swDp < 600) return;
        float d = getResources().getDisplayMetrics().density;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int maxContentPx = (int) (600 * d);
        int sidePad = Math.max(0, (screenW - maxContentPx) / 2);
        View[] tabs = {tabQuestsView, tabLeaderboardView, tabImpactView, tabStatsView};
        for (View v : tabs) {
            if (v != null && v.getPaddingLeft() != sidePad) {
                v.setPadding(sidePad, v.getPaddingTop(), sidePad, v.getPaddingBottom());
            }
        }
    }

}
