package com.midrar.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.content.ContextCompat;
import com.midrar.app.R;
import com.midrar.app.data.AppState;
import com.midrar.app.data.HabitTrackerManager;
import com.midrar.app.sync.MidrarAiClient;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.Locale;

/**
 * MidrarAiDialog V5.4 - Liquid Glass UI for all 3 Spiritual AI Helpers:
 * 1. «مُعين القلب» (Heart & Mood Dhikr/Dua Helper)
 * 2. «تأمّل الآية» (Instant Cached Quran Ayah Reflection)
 * 3. «مرشد العبادات الأسبوعي» (Weekly Worship Coach)
 */
public final class MidrarAiDialog {

    public interface OnApplyDhikrListener {
        void onApplyDhikr(String dhikrText);
    }

    private static final String[] QUICK_MOODS = {
            "أحس بضيق وهم",
            "متوتر قبل اختبار أو عمل",
            "فتور وكسل عن العبادة",
            "دعاء للوالدين",
            "طلب الرزق والتوفيق",
            "شكر وامتنان لله"
    };

    public static void showHeartHelper(Context context, AppState state, OnApplyDhikrListener onApplyDhikr) {
        if (context == null) return;
        float d = context.getResources().getDisplayMetrics().density;
        int accent = ContextCompat.getColor(context, R.color.emerald_400);
        String deviceId = (state != null && state.userId != null && !state.userId.isEmpty()) ? state.userId : "android";

        Dialog dialog = createFullscreenDialog(context);
        LinearLayout root = createRootContainer(context, d);
        addHeader(context, root, d, accent, "✨ مُعين القلب", "مساعد روحاني للذكر ومواساة القلب فقط", dialog);

        // Quick Mood Chips
        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chipsRow = new LinearLayout(context);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        chipsRow.setPadding(0, (int) (10 * d), 0, (int) (10 * d));
        hsv.addView(chipsRow);
        root.addView(hsv);

        // Input Box + Send Button
        LinearLayout inputRow = new LinearLayout(context);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irLp.topMargin = (int) (4 * d);
        inputRow.setLayoutParams(irLp);

        EditText etPrompt = new EditText(context);
        etPrompt.setHint("اكتب ما يشغل قلبك بكلمات بسيطة...");
        etPrompt.setHintTextColor(Color.parseColor("#6E8B81"));
        etPrompt.setTextColor(Color.WHITE);
        etPrompt.setTextSize(14f);
        etPrompt.setMaxLines(3);
        etPrompt.setPadding((int) (14 * d), (int) (12 * d), (int) (14 * d), (int) (12 * d));
        GradientDrawable etBg = new GradientDrawable();
        etBg.setCornerRadius(16 * d);
        etBg.setColor(Color.parseColor("#11211B"));
        etBg.setStroke((int) (1f * d), Color.parseColor("#244237"));
        etPrompt.setBackground(etBg);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etLp.setMarginEnd((int) (8 * d));
        etPrompt.setLayoutParams(etLp);
        inputRow.addView(etPrompt);

        TextView btnSend = new TextView(context);
        btnSend.setText("إرسال");
        btnSend.setTextColor(Color.WHITE);
        btnSend.setTextSize(14f);
        btnSend.setTypeface(null, Typeface.BOLD);
        btnSend.setPadding((int) (16 * d), (int) (12 * d), (int) (16 * d), (int) (12 * d));
        GradientDrawable sendBg = new GradientDrawable();
        sendBg.setCornerRadius(16 * d);
        sendBg.setColor(Color.parseColor("#059669"));
        btnSend.setBackground(sendBg);
        inputRow.addView(btnSend);
        root.addView(inputRow);

        // Result Scroll Area
        ScrollView sv = new ScrollView(context);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        svLp.topMargin = (int) (14 * d);
        sv.setLayoutParams(svLp);
        LinearLayout resultBox = new LinearLayout(context);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(resultBox);
        root.addView(sv);

        // Initial welcome state
        addInfoPlaceholder(context, resultBox, d,
                "اختر حالتك من الأزرار بالأعلى أو اكتب ما في قلبك، وسيقترح لك «مُعين مِدْرَار» آية ودعاءً وذكراً يمكنك البدء به فوراً في الواحة 🌿");

        // Footer guardrail notice
        addGuardrailFooter(context, root, d);

        final Runnable[] submitAction = new Runnable[1];
        submitAction[0] = () -> {
            String msg = etPrompt.getText().toString().trim();
            if (msg.isEmpty()) {
                Toast.makeText(context, "اكتب جملة قصيرة أو اختر حالة من الأعلى", Toast.LENGTH_SHORT).show();
                return;
            }
            hideKeyboard(context, etPrompt);
            showLoading(context, resultBox, d, "جاري تحضير رسالة دافئة لقلبك...");
            btnSend.setEnabled(false);
            btnSend.setAlpha(0.55f);

            MidrarAiClient.askHeartHelper(context, deviceId, msg, new MidrarAiClient.Callback() {
                @Override
                public void onSuccess(MidrarAiClient.AiReply res) {
                    if (!dialog.isShowing()) return;
                    btnSend.setEnabled(true);
                    btnSend.setAlpha(1f);
                    renderAiCard(context, resultBox, d, accent, res, dialog, onApplyDhikr);
                }

                @Override
                public void onError(String friendlyMessage) {
                    if (!dialog.isShowing()) return;
                    btnSend.setEnabled(true);
                    btnSend.setAlpha(1f);
                    addInfoPlaceholder(context, resultBox, d, friendlyMessage);
                }
            });
        };

        btnSend.setOnClickListener(v -> submitAction[0].run());

        for (String mood : QUICK_MOODS) {
            TextView chip = new TextView(context);
            chip.setText(mood);
            chip.setTextColor(Color.parseColor("#CBE2D9"));
            chip.setTextSize(12.5f);
            chip.setPadding((int) (13 * d), (int) (8 * d), (int) (13 * d), (int) (8 * d));
            GradientDrawable cBg = new GradientDrawable();
            cBg.setCornerRadius(18 * d);
            cBg.setColor(Color.parseColor("#13261F"));
            cBg.setStroke((int) (1f * d), Color.parseColor("#24483B"));
            chip.setBackground(cBg);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.setMarginEnd((int) (8 * d));
            chip.setLayoutParams(cLp);
            chip.setOnClickListener(v -> {
                etPrompt.setText(mood);
                submitAction[0].run();
            });
            chipsRow.addView(chip);
        }

        dialog.setContentView(root);
        dialog.show();
    }

    public static void showAyahReflection(Context context, String deviceId, String ayahKey,
                                          String surahName, int ayahNumber, String ayahText) {
        if (context == null) return;
        float d = context.getResources().getDisplayMetrics().density;
        int accent = ContextCompat.getColor(context, R.color.emerald_400);

        Dialog dialog = createFullscreenDialog(context);
        LinearLayout root = createRootContainer(context, d);
        addHeader(context, root, d, accent, "📖 تأمّل الآية", "سورة " + surahName + " · آية " + ayahNumber, dialog);

        // Ayah quote card
        TextView tvAyah = new TextView(context);
        tvAyah.setText("﴿ " + ayahText + " ﴾");
        tvAyah.setTextColor(Color.parseColor("#F5E9C8"));
        tvAyah.setTextSize(17f);
        tvAyah.setLineSpacing(6 * d, 1.2f);
        tvAyah.setGravity(Gravity.CENTER);
        tvAyah.setPadding((int) (16 * d), (int) (16 * d), (int) (16 * d), (int) (16 * d));
        GradientDrawable aBg = new GradientDrawable();
        aBg.setCornerRadius(18 * d);
        aBg.setColor(Color.parseColor("#12241D"));
        aBg.setStroke((int) (1.2f * d), Color.parseColor("#355E4E"));
        tvAyah.setBackground(aBg);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = (int) (14 * d);
        tvAyah.setLayoutParams(aLp);
        root.addView(tvAyah);

        ScrollView sv = new ScrollView(context);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        svLp.topMargin = (int) (14 * d);
        sv.setLayoutParams(svLp);
        LinearLayout resultBox = new LinearLayout(context);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(resultBox);
        root.addView(sv);

        showLoading(context, resultBox, d, "جاري جلب التأمّل المبسّط للآية...");
        addGuardrailFooter(context, root, d);

        dialog.setContentView(root);
        dialog.show();

        MidrarAiClient.askAyahReflection(context, deviceId, ayahKey, surahName, ayahNumber, ayahText,
                new MidrarAiClient.Callback() {
                    @Override
                    public void onSuccess(MidrarAiClient.AiReply res) {
                        if (!dialog.isShowing()) return;
                        renderAiCard(context, resultBox, d, accent, res, dialog, null);
                    }

                    @Override
                    public void onError(String friendlyMessage) {
                        if (!dialog.isShowing()) return;
                        addInfoPlaceholder(context, resultBox, d, friendlyMessage);
                    }
                });
    }

    public static void showWeeklyCoach(Context context, AppState state, OnApplyDhikrListener onApplyDhikr) {
        if (context == null) return;
        float d = context.getResources().getDisplayMetrics().density;
        int accent = ContextCompat.getColor(context, R.color.emerald_400);
        String deviceId = (state != null && state.userId != null && !state.userId.isEmpty()) ? state.userId : "android";

        Calendar cal = Calendar.getInstance();
        String weekKey = cal.get(Calendar.YEAR) + "-W" + cal.get(Calendar.WEEK_OF_YEAR);

        JSONObject stats = new JSONObject();
        try {
            int prayers7 = 0;
            int adhkar7 = 0;
            int quranDays7 = 0;
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            for (int i = 0; i < 7; i++) {
                Calendar c = Calendar.getInstance();
                c.add(Calendar.DAY_OF_YEAR, -i);
                String dk = sdf.format(c.getTime());
                prayers7 += HabitTrackerManager.countDone(state, dk, HabitTrackerManager.PRAYERS);
                adhkar7 += HabitTrackerManager.countDone(state, dk, HabitTrackerManager.ADHKAR);
                if (HabitTrackerManager.isDone(state, dk, "quran_daily")) quranDays7++;
            }
            stats.put("prayers_last_7_days", prayers7 + "/35");
            stats.put("adhkar_sessions_last_7_days", adhkar7 + "/21");
            stats.put("quran_days_last_7_days", quranDays7 + "/7");
            stats.put("current_streak_days", state != null ? state.currentStreak : 0);
            stats.put("total_istighfar", state != null ? state.totalIstighfar : 0);
        } catch (Exception ignored) {}

        Dialog dialog = createFullscreenDialog(context);
        LinearLayout root = createRootContainer(context, d);
        addHeader(context, root, d, accent, "📊 مرشد العبادات الأسبوعي", "قراءة إيمانية مشجّعة لتقدّمك هذا الأسبوع", dialog);

        ScrollView sv = new ScrollView(context);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        svLp.topMargin = (int) (14 * d);
        sv.setLayoutParams(svLp);
        LinearLayout resultBox = new LinearLayout(context);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(resultBox);
        root.addView(sv);

        addGuardrailFooter(context, root, d);
        dialog.setContentView(root);
        dialog.show();

        showLoading(context, resultBox, d, "جاري تحليل وردك الأسبوعي...");
        MidrarAiClient.askWeeklyCoach(context, deviceId, weekKey, stats, false, new MidrarAiClient.Callback() {
            @Override
            public void onSuccess(MidrarAiClient.AiReply res) {
                if (!dialog.isShowing()) return;
                renderAiCard(context, resultBox, d, accent, res, dialog, onApplyDhikr);
            }

            @Override
            public void onError(String friendlyMessage) {
                if (!dialog.isShowing()) return;
                addInfoPlaceholder(context, resultBox, d, friendlyMessage);
            }
        });
    }

    private static void renderAiCard(Context context, LinearLayout container, float d, int accent,
                                     MidrarAiClient.AiReply res, Dialog dialog, OnApplyDhikrListener onApplyDhikr) {
        container.removeAllViews();

        // Main Reply Card
        if (!res.reply.isEmpty()) {
            addSectionCard(context, container, d, res.allowed ? "🌿 رسالة لقلبك" : "تنبيه لطيف",
                    res.reply, "#11211B", res.allowed ? "#244D3E" : "#5A3A1E", Color.WHITE);
        }

        if (res.allowed) {
            if (!res.verse.isEmpty()) {
                String verseFull = "﴿ " + res.verse + " ﴾" + (!res.verseRef.isEmpty() ? ("\n— " + res.verseRef) : "");
                addSectionCard(context, container, d, "📖 آية تطمئن بها", verseFull,
                        "#13261E", "#2D634F", Color.parseColor("#F5E9C8"));
            }
            if (!res.practicalTip.isEmpty()) {
                addSectionCard(context, container, d, "✨ خطوة عملية اليوم", res.practicalTip,
                        "#11211B", "#244237", Color.parseColor("#D5E7E0"));
            }
            if (!res.dua.isEmpty()) {
                addSectionCard(context, container, d, "🤲 دعاء مقترح", res.dua,
                        "#11211B", "#244237", Color.parseColor("#E3EFEA"));
            }
            if (!res.suggestedDhikr.isEmpty() && onApplyDhikr != null) {
                TextView btnApply = new TextView(context);
                btnApply.setText("🌿 ابدأ «" + res.suggestedDhikr + "» في الواحة الآن");
                btnApply.setTextColor(Color.WHITE);
                btnApply.setTextSize(14f);
                btnApply.setTypeface(null, Typeface.BOLD);
                btnApply.setGravity(Gravity.CENTER);
                btnApply.setPadding((int) (16 * d), (int) (14 * d), (int) (16 * d), (int) (14 * d));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(16 * d);
                bg.setColor(Color.parseColor("#059669"));
                btnApply.setBackground(bg);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = (int) (6 * d);
                lp.bottomMargin = (int) (12 * d);
                btnApply.setLayoutParams(lp);
                btnApply.setOnClickListener(v -> {
                    dialog.dismiss();
                    onApplyDhikr.onApplyDhikr(res.suggestedDhikr);
                });
                container.addView(btnApply);
            }
        }
    }

    private static void addSectionCard(Context ctx, LinearLayout parent, float d, String label,
                                       String text, String fillHex, String strokeHex, int textColor) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding((int) (16 * d), (int) (14 * d), (int) (16 * d), (int) (14 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(18 * d);
        bg.setColor(Color.parseColor(fillHex));
        bg.setStroke((int) (1.2f * d), Color.parseColor(strokeHex));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = (int) (10 * d);
        card.setLayoutParams(lp);

        TextView tvLbl = new TextView(ctx);
        tvLbl.setText(label);
        tvLbl.setTextColor(Color.parseColor("#34D399"));
        tvLbl.setTextSize(12f);
        tvLbl.setTypeface(null, Typeface.BOLD);
        card.addView(tvLbl);

        TextView tvTxt = new TextView(ctx);
        tvTxt.setText(text);
        tvTxt.setTextColor(textColor);
        tvTxt.setTextSize(14.5f);
        tvTxt.setLineSpacing(5 * d, 1.15f);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = (int) (6 * d);
        tvTxt.setLayoutParams(tLp);
        card.addView(tvTxt);

        parent.addView(card);
    }

    private static void showLoading(Context ctx, LinearLayout container, float d, String text) {
        container.removeAllViews();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding((int) (20 * d), (int) (36 * d), (int) (20 * d), (int) (36 * d));

        ProgressBar pb = new ProgressBar(ctx);
        box.addView(pb);

        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#9FB3AC"));
        tv.setTextSize(13.5f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (12 * d);
        tv.setLayoutParams(lp);
        box.addView(tv);
        container.addView(box);
    }

    private static void addInfoPlaceholder(Context ctx, LinearLayout container, float d, String text) {
        container.removeAllViews();
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#9FB3AC"));
        tv.setTextSize(13.5f);
        tv.setLineSpacing(5 * d, 1.15f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding((int) (18 * d), (int) (28 * d), (int) (18 * d), (int) (28 * d));
        container.addView(tv);
    }

    private static Dialog createFullscreenDialog(Context ctx) {
        Dialog dialog = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        if (dialog.getWindow() != null) {
            dialog.getWindow().requestFeature(Window.FEATURE_NO_TITLE);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.parseColor("#081310")));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                dialog.getWindow().setStatusBarColor(Color.parseColor("#081310"));
                dialog.getWindow().setNavigationBarColor(Color.parseColor("#081310"));
            }
        }
        return dialog;
    }

    private static LinearLayout createRootContainer(Context ctx, float d) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#081310"));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding((int) (18 * d), (int) (20 * d), (int) (18 * d), (int) (18 * d));
        return root;
    }

    private static void addHeader(Context ctx, LinearLayout root, float d, int accent,
                                  String title, String subtitle, Dialog dialog) {
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(ctx);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvT = new TextView(ctx);
        tvT.setText(title);
        tvT.setTextColor(Color.WHITE);
        tvT.setTextSize(20f);
        tvT.setTypeface(null, Typeface.BOLD);
        titles.addView(tvT);

        TextView tvS = new TextView(ctx);
        tvS.setText(subtitle);
        tvS.setTextColor(Color.parseColor("#8CA69C"));
        tvS.setTextSize(12f);
        titles.addView(tvS);
        header.addView(titles);

        TextView btnClose = new TextView(ctx);
        btnClose.setText("إغلاق");
        btnClose.setTextColor(accent);
        btnClose.setTextSize(14f);
        btnClose.setTypeface(null, Typeface.BOLD);
        btnClose.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
        GradientDrawable cBg = new GradientDrawable();
        cBg.setCornerRadius(14 * d);
        cBg.setColor(Color.parseColor("#162822"));
        btnClose.setBackground(cBg);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        header.addView(btnClose);

        root.addView(header);
    }

    private static void addGuardrailFooter(Context ctx, LinearLayout root, float d) {
        TextView tv = new TextView(ctx);
        tv.setText("«مُعين مِدْرَار» مساعد روحاني للذكر والقرآن فقط ولا يُصدر فتاوى شرعية");
        tv.setTextColor(Color.parseColor("#627B72"));
        tv.setTextSize(11f);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (8 * d);
        tv.setLayoutParams(lp);
        root.addView(tv);
    }

    private static void hideKeyboard(Context ctx, View v) {
        try {
            InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        } catch (Exception ignored) {}
    }
}
