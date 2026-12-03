package com.midrar.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.content.ContextCompat;
import com.midrar.app.R;
import com.midrar.app.audio.NativeHaptics;
import com.midrar.app.data.AppState;
import com.midrar.app.data.HabitTrackerManager;
import com.midrar.app.data.QuranRepository;
import com.midrar.app.data.StorageManager;

/**
 * QuranReaderDialog V4.2 - Instant 0ms Mushaf reader with horizontal Swipe page-turning,
 * solid full-screen status bar coverage (zero bleed-through), font controls, and Wird sync.
 */
public class QuranReaderDialog {

    private final Context context;
    private final Runnable onWirdUpdated;
    private Dialog dialog;
    private int currentPage;
    private float fontSizeSp;

    private TextView tvHeaderSurah;
    private TextView tvHeaderPage;
    private TextView tvWirdBanner;
    private TextView tvQuranBody;
    private ProgressBar progressBar;
    private ScrollView scrollView;
    private TextView btnPrevPage;
    private TextView btnNextPage;
    private TextView btnCompletePage;
    private QuranRepository.PageContent currentPageContent;

    // Horizontal swipe tracking for natural Mushaf page turning
    private float touchDownX = 0f;
    private float touchDownY = 0f;

    public static void show(Context context, int startPage, Runnable onWirdUpdated) {
        new QuranReaderDialog(context, startPage, onWirdUpdated).open();
    }

    private QuranReaderDialog(Context context, int startPage, Runnable onWirdUpdated) {
        this.context = context;
        this.onWirdUpdated = onWirdUpdated;
        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();
        this.currentPage = Math.max(1, Math.min(604, startPage));
        int swDp = context.getResources().getConfiguration().smallestScreenWidthDp;
        float adaptiveDefault = (swDp >= 600) ? 23f : (swDp <= 360 ? 18.5f : 20f);
        this.fontSizeSp = (state != null && state.settings != null && state.settings.quranFontSizeSp >= 16f && state.settings.quranFontSizeSp <= 28f)
                ? Math.min(state.settings.quranFontSizeSp, adaptiveDefault + 4f) : adaptiveDefault;
    }

    private void open() {
        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();
        boolean isDark = state != null && state.settings != null && "dark".equals(state.settings.themeMode);
        int bgColor = isDark ? Color.parseColor("#0D120F") : Color.parseColor("#FBF8F1");
        int cardColor = isDark ? Color.parseColor("#161E19") : Color.parseColor("#F3EDE0");
        int textColor = isDark ? Color.parseColor("#F1F5F2") : Color.parseColor("#1E241F");
        int mutedColor = isDark ? Color.parseColor("#9CA9A0") : Color.parseColor("#6B726C");
        int accentColor = ContextCompat.getColor(context, R.color.emerald_500);

        dialog = new Dialog(context, android.R.style.Theme_DeviceDefault_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(bgColor);

        // Top Bar (solid opaque surface — completely covers status bar & prevents any background screen bleed-through)
        LinearLayout topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(cardColor);
        topBar.setPadding(dp(16), getStatusBarHeight() + dp(10), dp(16), dp(12));

        TextView btnClose = makePillBtn("إغلاق ✕", mutedColor, bgColor);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        topBar.addView(btnClose);

        LinearLayout titleBox = new LinearLayout(context);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setGravity(Gravity.CENTER);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvHeaderSurah = new TextView(context);
        tvHeaderSurah.setTextColor(textColor);
        tvHeaderSurah.setTextSize(16);
        tvHeaderSurah.setTypeface(Typeface.DEFAULT_BOLD);
        tvHeaderSurah.setGravity(Gravity.CENTER);
        titleBox.addView(tvHeaderSurah);

        tvHeaderPage = new TextView(context);
        tvHeaderPage.setTextColor(mutedColor);
        tvHeaderPage.setTextSize(12);
        tvHeaderPage.setGravity(Gravity.CENTER);
        titleBox.addView(tvHeaderPage);
        topBar.addView(titleBox);

        TextView btnFontMinus = makePillBtn("أ-", textColor, bgColor);
        btnFontMinus.setOnClickListener(v -> changeFontSize(-2f));
        topBar.addView(btnFontMinus);

        TextView btnFontPlus = makePillBtn("أ+", textColor, bgColor);
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plusLp.setMarginStart(dp(6));
        btnFontPlus.setLayoutParams(plusLp);
        btnFontPlus.setOnClickListener(v -> changeFontSize(2f));
        topBar.addView(btnFontPlus);

        root.addView(topBar);

        // Daily Wird Status + Swipe Hint Strip
        tvWirdBanner = new TextView(context);
        tvWirdBanner.setGravity(Gravity.CENTER);
        tvWirdBanner.setTextColor(accentColor);
        tvWirdBanner.setTextSize(12f);
        tvWirdBanner.setTypeface(Typeface.DEFAULT_BOLD);
        tvWirdBanner.setPadding(dp(14), dp(7), dp(14), dp(7));
        LinearLayout wirdRow = new LinearLayout(context);
        wirdRow.setOrientation(LinearLayout.HORIZONTAL);
        wirdRow.setGravity(Gravity.CENTER_VERTICAL);
        wirdRow.setPadding(dp(12), dp(4), dp(12), dp(4));
        tvWirdBanner.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wirdRow.addView(tvWirdBanner);

        TextView btnReflectAyah = makePillBtn("✨ تأمّل آية", accentColor, cardColor);
        btnReflectAyah.setOnClickListener(v -> openAyahReflectionPicker());
        wirdRow.addView(btnReflectAyah);
        root.addView(wirdRow);

        // Loading indicator (hidden immediately when bundled offline Quran is active)
        progressBar = new ProgressBar(context);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        pbLp.gravity = Gravity.CENTER;
        pbLp.topMargin = dp(24);
        progressBar.setLayoutParams(pbLp);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar);

        // Scrollable Mushaf Body with Natural Horizontal Swipe Page Turning
        scrollView = new ScrollView(context) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        touchDownX = ev.getX();
                        touchDownY = ev.getY();
                        break;
                    case MotionEvent.ACTION_UP:
                        float dx = ev.getX() - touchDownX;
                        float dy = ev.getY() - touchDownY;
                        float minSwipe = dp(72);
                        if (Math.abs(dx) > minSwipe && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                            if (dx > 0) {
                                // Natural Arabic Mushaf swipe left-to-right -> Next Page
                                turnPageWithAnimation(currentPage + 1, 1);
                            } else {
                                // Natural Arabic Mushaf swipe right-to-left -> Previous Page
                                turnPageWithAnimation(currentPage - 1, -1);
                            }
                            return true;
                        }
                        break;
                }
                return super.dispatchTouchEvent(ev);
            }
        };
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scrollView.setFillViewport(true);

        tvQuranBody = new TextView(context);
        tvQuranBody.setTextColor(textColor);
        tvQuranBody.setTextSize(fontSizeSp);
        tvQuranBody.setLineSpacing(dp(18), 1.85f);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            tvQuranBody.setLetterSpacing(0f);
        }
        try {
            tvQuranBody.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/UthmanTahaNaskhBold.ttf"));
        } catch (Exception e1) {
            try {
                tvQuranBody.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/quran_mushaf.ttf"));
            } catch (Exception ignored) {}
        }
        int swDpPad = context.getResources().getConfiguration().smallestScreenWidthDp;
        int qSidePad = (swDpPad >= 600)
                ? Math.max(dp(22), (context.getResources().getDisplayMetrics().widthPixels - dp(600)) / 2)
                : dp(22);
        tvQuranBody.setPadding(qSidePad, dp(10), qSidePad, dp(28));
        tvQuranBody.setGravity(Gravity.CENTER_HORIZONTAL);
        tvQuranBody.setTextDirection(View.TEXT_DIRECTION_RTL);
        scrollView.addView(tvQuranBody);
        root.addView(scrollView);

        // Bottom Navigation Bar
        LinearLayout bottomBar = new LinearLayout(context);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(cardColor);
        bottomBar.setPadding(dp(14), dp(12), dp(14), dp(20));

        btnPrevPage = makePillBtn("‹ السابقة", textColor, bgColor);
        btnPrevPage.setOnClickListener(v -> turnPageWithAnimation(currentPage - 1, -1));
        bottomBar.addView(btnPrevPage);

        btnCompletePage = makePillBtn("أتممت الصفحة ✓", Color.WHITE, accentColor);
        LinearLayout.LayoutParams compLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        compLp.setMarginStart(dp(8));
        compLp.setMarginEnd(dp(8));
        btnCompletePage.setLayoutParams(compLp);
        btnCompletePage.setGravity(Gravity.CENTER);
        btnCompletePage.setOnClickListener(v -> markCurrentPageCompleted());
        bottomBar.addView(btnCompletePage);

        btnNextPage = makePillBtn("التالية ›", textColor, bgColor);
        btnNextPage.setOnClickListener(v -> turnPageWithAnimation(currentPage + 1, 1));
        bottomBar.addView(btnNextPage);

        root.addView(bottomBar);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setBackgroundDrawable(new ColorDrawable(bgColor));
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
            w.setStatusBarColor(cardColor);
            w.setNavigationBarColor(cardColor);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                w.setAttributes(lp);
            }
            if (!isDark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        }

        dialog.show();
        updateWirdBanner();
        loadPage(currentPage, 0);
    }

    private void turnPageWithAnimation(int targetPage, int direction) {
        if (targetPage < 1 || targetPage > 604) return;
        NativeHaptics.getInstance(context).lightTap();
        loadPage(targetPage, direction);
    }

    private void loadPage(int page, int slideDirection) {
        currentPage = Math.max(1, Math.min(604, page));
        tvHeaderPage.setText("صفحة " + QuranRepository.toArabicDigits(currentPage) + " من ٦٠٤");
        btnPrevPage.setAlpha(currentPage > 1 ? 1f : 0.38f);
        btnNextPage.setAlpha(currentPage < 604 ? 1f : 0.38f);

        StorageManager sm = StorageManager.getInstance(context);
        if (sm.getState() != null && sm.getState().settings != null) {
            sm.getState().settings.quranCurrentPage = currentPage;
            sm.saveStateAsync();
        }

        // Instant 0ms path if page is in RAM
        QuranRepository.PageContent immediate = QuranRepository.getPageImmediate(currentPage);
        if (immediate != null) {
            renderPageContent(immediate, slideDirection);
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        tvQuranBody.setVisibility(View.GONE);
        QuranRepository.loadPage(context, currentPage, new QuranRepository.PageCallback() {
            @Override
            public void onSuccess(QuranRepository.PageContent content) {
                if (dialog == null || !dialog.isShowing()) return;
                renderPageContent(content, slideDirection);
            }

            @Override
            public void onError(String message) {
                if (dialog == null || !dialog.isShowing()) return;
                progressBar.setVisibility(View.GONE);
                tvQuranBody.setVisibility(View.VISIBLE);
                tvQuranBody.setText(message);
            }
        });
    }

    private void renderPageContent(QuranRepository.PageContent content, int slideDirection) {
        this.currentPageContent = content;
        progressBar.setVisibility(View.GONE);
        tvQuranBody.setVisibility(View.VISIBLE);
        tvHeaderSurah.setText(content.primarySurahName.isEmpty() ? "المصحف الشريف" : content.primarySurahName);
        tvHeaderPage.setText("الجزء " + QuranRepository.toArabicDigits(content.juzNumber)
                + " • صفحة " + QuranRepository.toArabicDigits(content.pageNumber) + " من ٦٠٤");

        int accentColor = ContextCompat.getColor(context, R.color.emerald_500);
        SpannableStringBuilder ssb = new SpannableStringBuilder();
        int lastSurah = -1;

        for (QuranRepository.AyahItem a : content.ayahs) {
            if (a.surahNumber != lastSurah && a.numberInSurah == 1) {
                if (ssb.length() > 0) ssb.append("\n\n");
                int headerStart = ssb.length();
                ssb.append("۞ ").append(a.surahName).append(" ۞\n");
                ssb.setSpan(new ForegroundColorSpan(accentColor), headerStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StyleSpan(Typeface.BOLD), headerStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new RelativeSizeSpan(0.88f), headerStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                if (a.surahNumber != 1 && a.surahNumber != 9) {
                    String basmala = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ";
                    if (true) {
                        int bStart = ssb.length();
                        ssb.append(basmala).append("\n");
                        ssb.setSpan(new RelativeSizeSpan(0.92f), bStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            }
            lastSurah = a.surahNumber;
            String cleanAyah = a.text;
            if (a.numberInSurah == 1 && a.surahNumber != 1 && a.surahNumber != 9) {
                String[] ws = cleanAyah.trim().split("\\s+");
                if (ws.length >= 5) {
                    String[] exp = {"بسم", "الله", "الرحمن", "الرحيم"};
                    boolean match = true;
                    for (int wi = 0; wi < 4; wi++) {
                        String norm = ws[wi]
                                .replaceAll("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]", "")
                                .replace('ٱ', 'ا');
                        if (!exp[wi].equals(norm)) { match = false; break; }
                    }
                    if (match) {
                        StringBuilder rem = new StringBuilder();
                        for (int wi = 4; wi < ws.length; wi++) {
                            if (wi > 4) rem.append(" ");
                            rem.append(ws[wi]);
                        }
                        cleanAyah = rem.toString();
                    }
                }
            }
            ssb.append(cleanAyah).append(" ");
            int numStart = ssb.length();
            ssb.append("﴿").append(QuranRepository.toArabicDigits(a.numberInSurah)).append("﴾ ");
            ssb.setSpan(new ForegroundColorSpan(accentColor), numStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.setSpan(new RelativeSizeSpan(0.78f), numStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        tvQuranBody.setText(ssb);
        scrollView.scrollTo(0, 0);
        if (slideDirection != 0) {
            tvQuranBody.setAlpha(0.35f);
            tvQuranBody.setTranslationX(slideDirection * -dp(28));
            tvQuranBody.animate().alpha(1f).translationX(0f).setDuration(170).start();
        }
    }

    private void markCurrentPageCompleted() {
        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();
        if (state == null || state.settings == null) return;

        String today = HabitTrackerManager.getTodayKey();
        if (!today.equals(state.settings.quranLastReadDate)) {
            state.settings.quranLastReadDate = today;
            state.settings.quranPagesReadToday = 0;
        }
        state.settings.quranPagesReadToday++;
        int goal = Math.max(1, state.settings.quranDailyPages);
        boolean justFinishedWird = (state.settings.quranPagesReadToday == goal);

        if (state.settings.quranPagesReadToday >= goal) {
            HabitTrackerManager.setDone(state, today, "quran_daily", true);
        }

        int nextPage = currentPage < 604 ? currentPage + 1 : 1;
        state.settings.quranCurrentPage = nextPage;
        sm.saveStateAsync();

        if (justFinishedWird) {
            NativeHaptics.getInstance(context).goalCompletedPattern();
            Toast.makeText(context, "تقبل الله! أتممت وردك اليومي من القرآن الكريم 📖✨", Toast.LENGTH_LONG).show();
        } else {
            NativeHaptics.getInstance(context).mediumPulse();
            Toast.makeText(context, "تم حفظ الصفحة (" + state.settings.quranPagesReadToday + " / " + goal + " من ورد اليوم)", Toast.LENGTH_SHORT).show();
        }

        updateWirdBanner();
        if (onWirdUpdated != null) onWirdUpdated.run();
        loadPage(nextPage, 1);
    }

    private void updateWirdBanner() {
        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();
        if (state == null || state.settings == null) return;
        String today = HabitTrackerManager.getTodayKey();
        int read = today.equals(state.settings.quranLastReadDate) ? state.settings.quranPagesReadToday : 0;
        int goal = Math.max(1, state.settings.quranDailyPages);
        if (read >= goal) {
            tvWirdBanner.setText("✓ أتممت وردك اليومي (" + QuranRepository.toArabicDigits(read) + " / " + QuranRepository.toArabicDigits(goal) + ") • اسحب يميناً أو يساراً للتقليب");
        } else {
            tvWirdBanner.setText("وردك اليومي: " + QuranRepository.toArabicDigits(read) + " من " + QuranRepository.toArabicDigits(goal) + " • اسحب يميناً أو يساراً للتقليب");
        }
    }

    private void changeFontSize(float delta) {
        fontSizeSp = Math.max(16f, Math.min(34f, fontSizeSp + delta));
        tvQuranBody.setTextSize(fontSizeSp);
        StorageManager sm = StorageManager.getInstance(context);
        if (sm.getState() != null && sm.getState().settings != null) {
            sm.getState().settings.quranFontSizeSp = fontSizeSp;
            sm.saveStateAsync();
        }
    }

    private TextView makePillBtn(String text, int txtColor, int bg) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(txtColor);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(18));
        tv.setBackground(gd);
        return tv;
    }

    private int getStatusBarHeight() {
        int resId = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? context.getResources().getDimensionPixelSize(resId) : dp(28);
    }

    private int dp(int v) {
        return Math.round(v * context.getResources().getDisplayMetrics().density);
    }

    private void openAyahReflectionPicker() {
        if (currentPageContent == null || currentPageContent.ayahs == null || currentPageContent.ayahs.isEmpty()) {
            Toast.makeText(context, "انتظر تحميل الصفحة أولاً", Toast.LENGTH_SHORT).show();
            return;
        }
        final java.util.List<QuranRepository.AyahItem> ayahs = currentPageContent.ayahs;
        String[] labels = new String[ayahs.size()];
        for (int i = 0; i < ayahs.size(); i++) {
            QuranRepository.AyahItem a = ayahs.get(i);
            String snippet = a.text.length() > 48 ? a.text.substring(0, 48) + "..." : a.text;
            labels[i] = "﴿" + QuranRepository.toArabicDigits(a.numberInSurah) + "﴾ " + snippet;
        }
        StorageManager sm = StorageManager.getInstance(context);
        String uid = (sm.getState() != null && sm.getState().userId != null) ? sm.getState().userId : "android";
        new androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle("✨ اختر آية للتأمّل المبسّط")
                .setItems(labels, (d, which) -> {
                    QuranRepository.AyahItem sel = ayahs.get(which);
                    String key = sel.surahNumber + ":" + sel.numberInSurah;
                    MidrarAiDialog.showAyahReflection(context, uid, key, sel.surahName, sel.numberInSurah, sel.text);
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

}
