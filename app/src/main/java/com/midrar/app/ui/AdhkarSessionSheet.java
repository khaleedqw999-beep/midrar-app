package com.midrar.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.midrar.app.R;
import java.util.ArrayList;
import java.util.List;

/**
 * AdhkarSessionSheet V4.3 - Sequential Morning, Evening, and Sleep Adhkar Companion.
 * Supports Previous/Next navigation, authentic repetition counts, and Oasis watering on every tap.
 */
public class AdhkarSessionSheet extends Dialog {

    public static final int MODE_MORNING = 0;
    public static final int MODE_EVENING = 1;
    public static final int MODE_SLEEP   = 2;

    public interface OnAdhkarTapCallback {
        void onAdhkarTapped();
        void onSessionCompleted(boolean isMorning);
    }

    private static final class AdhkarEntry {
        final String text;
        final String virtue;
        final int targetCount;

        AdhkarEntry(String text, String virtue, int targetCount) {
            this.text = text;
            this.virtue = virtue;
            this.targetCount = targetCount;
        }
    }

    private final int sessionMode;
    private final boolean isMorning;
    private final boolean isFemale;
    private final OnAdhkarTapCallback callback;
    private final List<AdhkarEntry> items = new ArrayList<>();

    private int currentIndex = 0;
    private int remaining = 1;

    private TextView tvIndex, tvBody, tvVirtue, tvBadge, btnPrev;
    private ProgressBar progressBar;
    private View tapCard;

    public AdhkarSessionSheet(@NonNull Context context, boolean isMorning, boolean isFemale, @Nullable OnAdhkarTapCallback callback) {
        this(context, isMorning ? MODE_MORNING : MODE_EVENING, isFemale, callback);
    }

    public AdhkarSessionSheet(@NonNull Context context, int sessionMode, boolean isFemale, @Nullable OnAdhkarTapCallback callback) {
        super(context);
        this.sessionMode = sessionMode;
        this.isMorning = (sessionMode == MODE_MORNING);
        this.isFemale = isFemale;
        this.callback = callback;
        populateAuthenticAdhkar();
    }

    private void populateAuthenticAdhkar() {
        if (sessionMode == MODE_SLEEP) {
            items.add(new AdhkarEntry(
                    "اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ ۚ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ ۚ لَّهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ ۗ مَن ذَا الَّذِي يَشْفَعُ عِندَهُ إِلَّا بِإِذْنِهِ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَيْءٍ مِّنْ عِلْمِهِ إِلَّا بِمَا شَاءَ ۚ وَسِعَ كُرْسِيُّهُ السَّمَاوَاتِ وَالْأَرْضَ ۖ وَلَا يَئُودُهُ حِفْظُهُمَا ۚ وَهُوَ الْعَلِيُّ الْعَظِيمُ",
                    "آية الكرسي — لا يزال عليك من الله حافظ ولا يقربك شيطان حتى تصبح", 1));
            items.add(new AdhkarEntry(
                    "آمَنَ الرَّسُولُ بِمَا أُنزِلَ إِلَيْهِ مِن رَّبِّهِ وَالْمُؤْمِنُونَ ۚ كُلٌّ آمَنَ بِاللَّهِ وَمَلَائِكَتِهِ وَكُتُبِهِ وَرُسُلِهِ لَا نُفَرِّقُ بَيْنَ أَحَدٍ مِّن رُّسُلِهِ ۚ وَقَالُوا سَمِعْنَا وَأَطَعْنَا ۖ غُفْرَانَكَ رَبَّنَا وَإِلَيْكَ الْمَصِيرُ",
                    "آخر آيتين من سورة البقرة — من قرأهما في ليلة كفتاه", 1));
            items.add(new AdhkarEntry(
                    "قُلْ هُوَ اللَّهُ أَحَدٌ ۝ اللَّهُ الصَّمَدُ ۝ لَمْ يَلِدْ وَلَمْ يُولَدْ ۝ وَلَمْ يَكُن لَّهُ كُفُوًا أَحَدٌ",
                    "سورة الإخلاص — يُنفث في الكفين ويمسح بهما الجسد (٣ مرات)", 3));
            items.add(new AdhkarEntry(
                    "قُلْ أَعُوذُ بِرَبِّ الْفَلَقِ ۝ مِن شَرِّ مَا خَلَقَ ۝ وَمِن شَرِّ غَاسِقٍ إِذَا وَقَبَ ۝ وَمِن شَرِّ النَّفَّاثَاتِ فِي الْعُقَدِ ۝ وَمِن شَرِّ حَاسِدٍ إِذَا حَسَدَ",
                    "سورة الفلق — حرز وأمان في الليل (٣ مرات)", 3));
            items.add(new AdhkarEntry(
                    "قُلْ أَعُوذُ بِرَبِّ النَّاسِ ۝ مَلِكِ النَّاسِ ۝ إِلَٰهِ النَّاسِ ۝ مِن شَرِّ الْوَسْوَاسِ الْخَنَّاسِ ۝ الَّذِي يُوَسْوِسُ فِي صُدُورِ النَّاسِ ۝ مِنَ الْجِنَّةِ وَالنَّاسِ",
                    "سورة الناس — حفظ من كل سوء ووسواس (٣ مرات)", 3));
            items.add(new AdhkarEntry(
                    "بِاسْمِكَ رَبِّي وَضَعْتُ جَنْبِي وَبِكَ أَرْفَعُهُ، فَإِنْ أَمْسَكْتَ نَفْسِي فَارْحَمْهَا، وَإِنْ أَرْسَلْتَهَا فَاحْفَظْهَا بِمَا تَحْفَظُ بِهِ عِبَادَكَ الصَّالِحِينَ",
                    "دعاء وضع الجنب للنوم في حفظ الله", 1));
            items.add(new AdhkarEntry(
                    "اللَّهُمَّ قِنِي عَذَابَكَ يَوْمَ تَبْعَثُ عِبَادَكَ",
                    "كان النبي ﷺ يقولها ثلاث مرات إذا أراد أن ينام", 3));
            items.add(new AdhkarEntry(
                    "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا",
                    "ختام أذكار النوم بالتوكل على الله", 1));
            items.add(new AdhkarEntry(
                    "سُبْحَانَ اللَّهِ",
                    "تسبيح قبل النوم (٣٣ مرة)", 33));
            items.add(new AdhkarEntry(
                    "الْحَمْدُ لِلَّهِ",
                    "تحميد قبل النوم (٣٣ مرة)", 33));
            items.add(new AdhkarEntry(
                    "اللَّهُ أَكْبَرُ",
                    "تكبير قبل النوم (٣٤ مرة) — خير من خادم", 34));
            return;
        }

        items.add(new AdhkarEntry(
                "اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ ۚ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ ۚ لَّهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ ۗ مَن ذَا الَّذِي يَشْفَعُ عِندَهُ إِلَّا بِإِذْنِهِ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَيْءٍ مِّنْ عِلْمِهِ إِلَّا بِمَا شَاءَ ۚ وَسِعَ كُرْسِيُّهُ السَّمَاوَاتِ وَالْأَرْضَ ۖ وَلَا يَئُودُهُ حِفْظُهُمَا ۚ وَهُوَ الْعَلِيُّ الْعَظِيمُ",
                "آية الكرسي — من قالها أُجير من الجن حتى يمسي أو يصبح", 1));
        items.add(new AdhkarEntry(
                "قُلْ هُوَ اللَّهُ أَحَدٌ ۝ اللَّهُ الصَّمَدُ ۝ لَمْ يَلِدْ وَلَمْ يُولَدْ ۝ وَلَمْ يَكُن لَّهُ كُفُوًا أَحَدٌ",
                "سورة الإخلاص — تكفيك من كل شيء", 3));
        items.add(new AdhkarEntry(
                "قُلْ أَعُوذُ بِرَبِّ الْفَلَقِ ۝ مِن شَرِّ مَا خَلَقَ ۝ وَمِن شَرِّ غَاسِقٍ إِذَا وَقَبَ ۝ وَمِن شَرِّ النَّفَّاثَاتِ فِي الْعُقَدِ ۝ وَمِن شَرِّ حَاسِدٍ إِذَا حَسَدَ",
                "سورة الفلق — حرز وأمان بإذن الله", 3));
        items.add(new AdhkarEntry(
                "قُلْ أَعُوذُ بِرَبِّ النَّاسِ ۝ مَلِكِ النَّاسِ ۝ إِلَٰهِ النَّاسِ ۝ مِن شَرِّ الْوَسْوَاسِ الْخَنَّاسِ ۝ الَّذِي يُوَسْوِسُ فِي صُدُورِ النَّاسِ ۝ مِنَ الْجِنَّةِ وَالنَّاسِ",
                "سورة الناس — حفظ من كل سوء ووسواس", 3));

        if (isMorning) {
            items.add(new AdhkarEntry(
                    "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
                    "ذكر استفتاح الصباح بالبركة والتوكّل", 1));
        } else {
            items.add(new AdhkarEntry(
                    "أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
                    "ذكر استفتاح المساء بالسكينة والطمأنينة", 1));
        }

        items.add(new AdhkarEntry(
                "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ وَأَبُوءُ بِذَنْبِي فَاغْفِرْ لِي فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ",
                "سيد الاستغفار — من قالها موقناً بها فهو من أهل الجنة", 1));
        items.add(new AdhkarEntry(
                "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ",
                "لم يضره شيء بإذن الله", 3));
        items.add(new AdhkarEntry(
                "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ ﷺ نَبِيًّا",
                "كان حقاً على الله أن يرضيه يوم القيامة", 3));
        items.add(new AdhkarEntry(
                "حَسْبِيَ اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ ۖ عَلَيْهِ تَوَكَّلْتُ ۖ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ",
                "كفاه الله ما أهمّه من أمر الدنيا والآخرة", 7));
        items.add(new AdhkarEntry(
                "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
                "أدركته شفاعة النبي ﷺ يوم القيامة", 10));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_adhkar_session);

        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            getWindow().setLayout(
                    (int) (getContext().getResources().getDisplayMetrics().widthPixels * 0.92f),
                    WindowManager.LayoutParams.WRAP_CONTENT
            );
        }

        TextView tvTitle = findViewById(R.id.tv_adhkar_session_title);
        tvIndex = findViewById(R.id.tv_adhkar_session_index);
        tvBody = findViewById(R.id.tv_adhkar_body);
        tvVirtue = findViewById(R.id.tv_adhkar_virtue);
        tvBadge = findViewById(R.id.tv_adhkar_remaining_badge);
        progressBar = findViewById(R.id.pb_adhkar_session);
        tapCard = findViewById(R.id.card_adhkar_tap_area);
        btnPrev = findViewById(R.id.btn_adhkar_prev);
        TextView btnNext = findViewById(R.id.btn_adhkar_next);
        TextView btnClose = findViewById(R.id.btn_adhkar_close);

        int accent = ContextCompat.getColor(getContext(), isFemale ? R.color.rose_400 : R.color.emerald_400);
        int pillRes = isFemale ? R.drawable.bg_pill_rose : R.drawable.bg_pill_emerald;

        if (sessionMode == MODE_SLEEP) {
            tvTitle.setText("🌙 أذكار النوم");
        } else {
            tvTitle.setText(isMorning ? "☀️ أذكار الصباح" : "🌇 أذكار المساء");
        }
        tvTitle.setTextColor(accent);
        tvBadge.setBackgroundResource(pillRes);
        btnNext.setTextColor(accent);

        remaining = items.get(0).targetCount;
        renderCurrent();

        tapCard.setOnClickListener(v -> {
            if (callback != null) callback.onAdhkarTapped();
            remaining--;
            if (remaining <= 0) {
                advanceToNext();
            } else {
                renderCurrent();
                tapCard.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80)
                        .withEndAction(() -> tapCard.animate().scaleX(1f).scaleY(1f).setDuration(110).start())
                        .start();
            }
        });

        if (btnPrev != null) btnPrev.setOnClickListener(v -> goToPrevious());
        btnNext.setOnClickListener(v -> advanceToNext());
        btnClose.setOnClickListener(v -> dismiss());
    }

    private void goToPrevious() {
        if (currentIndex <= 0) return;
        currentIndex--;
        remaining = items.get(currentIndex).targetCount;
        tapCard.setAlpha(0f);
        renderCurrent();
        tapCard.animate().alpha(1f).setDuration(220).start();
    }

    private void advanceToNext() {
        currentIndex++;
        if (currentIndex >= items.size()) {
            dismiss();
            String msg;
            if (sessionMode == MODE_SLEEP) {
                msg = isFemale ? "تقبّل الله أذكار النوم وحفظكِ حتى الصباح 🌙" : "تقبّل الله أذكار النوم وحفظك حتى الصباح 🌙";
            } else {
                msg = isFemale
                        ? (isMorning ? "تقبّل الله أذكار الصباح وحفظكِ طوال يومكِ 🌸" : "تقبّل الله أذكار المساء وحفظكِ في ليلكِ 🌸")
                        : (isMorning ? "تقبّل الله أذكار الصباح وحفظك طوال يومك 🌿" : "تقبّل الله أذكار المساء وحفظك في ليلك 🌿");
            }
            Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
            if (callback != null) callback.onSessionCompleted(isMorning);
            return;
        }
        remaining = items.get(currentIndex).targetCount;
        tapCard.setAlpha(0f);
        renderCurrent();
        tapCard.animate().alpha(1f).setDuration(220).start();
    }

    private void renderCurrent() {
        AdhkarEntry e = items.get(currentIndex);
        tvIndex.setText(toArabic(currentIndex + 1) + " / " + toArabic(items.size()));
        tvBody.setText(e.text);
        tvVirtue.setText(e.virtue);
        tvBadge.setText((isFemale ? "انقري للعدّ · المتبقي " : "انقر للعدّ · المتبقي ") + toArabic(remaining));
        int pct = (int) (((currentIndex + 1) / (float) items.size()) * 100f);
        progressBar.setProgress(pct);
        if (btnPrev != null) {
            btnPrev.setEnabled(currentIndex > 0);
            btnPrev.setAlpha(currentIndex > 0 ? 1.0f : 0.38f);
        }
    }

    private static String toArabic(int n) {
        String s = String.valueOf(n);
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '0' && c <= '9') sb.append((char) (c - '0' + '٠'));
            else sb.append(c);
        }
        return sb.toString();
    }
}
