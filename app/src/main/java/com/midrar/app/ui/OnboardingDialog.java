package com.midrar.app.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.midrar.app.R;
import com.midrar.app.data.AppState;
import java.io.File;

/**
 * OnboardingDialog - Cinematic 60fps Full-Screen Welcome, Verses, Feature Tour & Profile Setup.
 *
 * Uses hardware-accelerated layers, smooth 60fps motion-blur-style transitions, and real GPU
 * RenderEffect Gaussian blur on Android 12+ (API 31+).
 */
public class OnboardingDialog extends Dialog {

    public interface OnProfileSavedListener {
        void onProfileSaved(String name, int age, String gender);
    }

    public interface OnPhotoPickRequested {
        void onRequestPickPhoto(ImageView targetPreview);
    }

    private final AppState state;
    private final OnProfileSavedListener saveListener;
    private final OnPhotoPickRequested photoListener;
    private final boolean cancelableMode;

    private String selectedGender = "male";
    private ImageView ivAvatar;
    private View[] slides;
    private LinearLayout llDots;
    private Button btnNextOrStart;
    private TextView btnSkip;
    private int currentSlide = 0;

    public OnboardingDialog(@NonNull Context context,
                            @NonNull AppState state,
                            boolean cancelableMode,
                            @Nullable OnPhotoPickRequested photoListener,
                            @Nullable OnProfileSavedListener saveListener) {
        super(context, android.R.style.Theme_Translucent_NoTitleBar);
        this.state = state;
        this.cancelableMode = cancelableMode;
        this.photoListener = photoListener;
        this.saveListener = saveListener;
        if (state.userGender != null && !state.userGender.isEmpty()) {
            this.selectedGender = state.userGender;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_onboarding);
        setCancelable(cancelableMode);

        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            getWindow().setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
            );
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        // Apply real GPU Gaussian Blur to ambient backdrop orbs on Android 12+
        View sheetCard = findViewById(R.id.sheet_onboarding_card);
        if (sheetCard != null) {
            sheetCard.setTranslationY(80f * getContext().getResources().getDisplayMetrics().density);
            sheetCard.setAlpha(0.85f);
            sheetCard.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(340)
                    .setInterpolator(new DecelerateInterpolator(2.2f))
                    .start();
        }
        View blurBg = findViewById(R.id.fl_onboard_blur_bg);
        if (blurBg != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurBg.setRenderEffect(RenderEffect.createBlurEffect(42f, 42f, Shader.TileMode.CLAMP));
        }
        startAmbientOrbMotion(findViewById(R.id.orb_top), 26f, 4200);
        startAmbientOrbMotion(findViewById(R.id.orb_bottom), -22f, 5100);

        slides = new View[]{
                findViewById(R.id.slide_0),
                findViewById(R.id.slide_1),
                findViewById(R.id.slide_2),
                findViewById(R.id.slide_3),
                findViewById(R.id.slide_4)
        };
        llDots = findViewById(R.id.ll_onboard_dots);
        btnSkip = findViewById(R.id.btn_onboard_skip);
        btnNextOrStart = findViewById(R.id.btn_onboard_start);

        ivAvatar = findViewById(R.id.iv_onboard_avatar);
        TextView tvPickPhoto = findViewById(R.id.tv_onboard_pick_photo);
        EditText etName = findViewById(R.id.et_onboard_name);
        EditText etAge = findViewById(R.id.et_onboard_age);
        TextView btnMale = findViewById(R.id.btn_gender_male);
        TextView btnFemale = findViewById(R.id.btn_gender_female);

        if (state.userName != null && !state.userName.isEmpty()) {
            etName.setText(state.userName);
        }
        if (state.userAge > 0) {
            etAge.setText(String.valueOf(state.userAge));
        }
        loadAvatarPreview(state.profilePhotoPath);

        Runnable updateGenderUi = () -> {
            boolean isFemale = "female".equals(selectedGender);
            btnMale.setBackgroundResource(isFemale ? R.drawable.bg_pill_dark : R.drawable.bg_pill_emerald);
            btnMale.setTextColor(isFemale ? ContextCompat.getColor(getContext(), R.color.text_primary) : Color.WHITE);

            btnFemale.setBackgroundResource(isFemale ? R.drawable.bg_pill_rose : R.drawable.bg_pill_dark);
            btnFemale.setTextColor(isFemale ? Color.WHITE : ContextCompat.getColor(getContext(), R.color.text_primary));

            if (currentSlide == slides.length - 1) {
                btnNextOrStart.setBackgroundResource(isFemale ? R.drawable.bg_pill_rose : R.drawable.bg_pill_emerald);
                btnNextOrStart.setText(isFemale ? "ابدئي رحلة الغيث 🌸" : "ابدأ رحلة الغيث ✨");
            }
        };

        btnMale.setOnClickListener(v -> {
            selectedGender = "male";
            updateGenderUi.run();
        });
        btnFemale.setOnClickListener(v -> {
            selectedGender = "female";
            updateGenderUi.run();
        });

        View.OnClickListener pickClick = v -> {
            if (photoListener != null) {
                photoListener.onRequestPickPhoto(ivAvatar);
            }
        };
        ivAvatar.setOnClickListener(pickClick);
        tvPickPhoto.setOnClickListener(pickClick);

        // If editing profile later, jump straight to profile step
        currentSlide = cancelableMode ? (slides.length - 1) : 0;
        for (int i = 0; i < slides.length; i++) {
            slides[i].setVisibility(i == currentSlide ? View.VISIBLE : View.GONE);
        }
        updateStepChrome(updateGenderUi);
        animateSlideEntrance(slides[currentSlide]);

        btnSkip.setOnClickListener(v -> {
            if (cancelableMode) {
                dismiss();
            } else {
                transitionToSlide(slides.length - 1, updateGenderUi);
            }
        });

        btnNextOrStart.setOnClickListener(v -> {
            if (currentSlide < slides.length - 1) {
                transitionToSlide(currentSlide + 1, updateGenderUi);
                return;
            }
            String name = etName.getText().toString().trim();
            String ageStr = etAge.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(getContext(), "يرجى كتابة الاسم مع اللقب أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            int age = 0;
            if (!ageStr.isEmpty()) {
                try {
                    age = Integer.parseInt(ageStr);
                } catch (Exception ignored) {}
            }
            if (age <= 0 || age > 120) {
                Toast.makeText(getContext(), "يرجى إدخال عمر صحيح", Toast.LENGTH_SHORT).show();
                return;
            }
            dismiss();
            if (saveListener != null) {
                saveListener.onProfileSaved(name, age, selectedGender);
            }
        });
    }

    private void transitionToSlide(int targetIndex, Runnable updateGenderUi) {
        if (targetIndex == currentSlide || targetIndex < 0 || targetIndex >= slides.length) return;
        final View outgoing = slides[currentSlide];
        final View incoming = slides[targetIndex];
        currentSlide = targetIndex;

        float travel = getContext().getResources().getDisplayMetrics().density * 56f;
        outgoing.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        incoming.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        // Motion-blur-style 60fps horizontal glide + subtle scale & fade
        outgoing.animate()
                .alpha(0f)
                .translationX(travel)
                .scaleX(0.95f)
                .scaleY(0.95f)
                .setDuration(240)
                .setInterpolator(new DecelerateInterpolator(2.0f))
                .withEndAction(() -> {
                    outgoing.setVisibility(View.GONE);
                    outgoing.setTranslationX(0f);
                    outgoing.setScaleX(1f);
                    outgoing.setScaleY(1f);
                    outgoing.setAlpha(1f);
                    outgoing.setLayerType(View.LAYER_TYPE_NONE, null);
                })
                .start();

        incoming.setVisibility(View.VISIBLE);
        incoming.setAlpha(0f);
        incoming.setTranslationX(-travel);
        incoming.setScaleX(0.94f);
        incoming.setScaleY(0.94f);
        incoming.animate()
                .alpha(1f)
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(360)
                .setStartDelay(60)
                .setInterpolator(new DecelerateInterpolator(2.4f))
                .withEndAction(() -> incoming.setLayerType(View.LAYER_TYPE_NONE, null))
                .start();

        updateStepChrome(updateGenderUi);
    }

    private void animateSlideEntrance(View slide) {
        if (slide == null) return;
        slide.setAlpha(0f);
        slide.setTranslationY(24f);
        slide.setScaleX(0.96f);
        slide.setScaleY(0.96f);
        slide.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(420)
                .setInterpolator(new DecelerateInterpolator(2.2f))
                .start();
    }

    private void startAmbientOrbMotion(@Nullable View orb, float deltaY, long durationMs) {
        if (orb == null) return;
        ObjectAnimator anim = ObjectAnimator.ofFloat(orb, "translationY", 0f, deltaY);
        anim.setDuration(durationMs);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setRepeatMode(ValueAnimator.REVERSE);
        anim.setInterpolator(new AccelerateDecelerateInterpolator());
        anim.start();
    }

    private void updateStepChrome(Runnable updateGenderUi) {
        boolean isLast = (currentSlide == slides.length - 1);
        btnSkip.setText(cancelableMode ? "إغلاق" : (isLast ? "" : "تخطي"));
        btnSkip.setVisibility(isLast && !cancelableMode ? View.INVISIBLE : View.VISIBLE);

        if (isLast) {
            updateGenderUi.run();
        } else {
            btnNextOrStart.setBackgroundResource(R.drawable.bg_pill_emerald);
            btnNextOrStart.setText("التالي");
        }

        // Rebuild smooth pill progress dots
        llDots.removeAllViews();
        float d = getContext().getResources().getDisplayMetrics().density;
        int activeColor = ContextCompat.getColor(getContext(), R.color.emerald_400);
        int idleColor = ContextCompat.getColor(getContext(), R.color.bg_card_border);

        for (int i = 0; i < slides.length; i++) {
            View dot = new View(getContext());
            boolean active = (i == currentSlide);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    (int) ((active ? 24 : 8) * d),
                    (int) (7 * d)
            );
            lp.setMarginEnd((int) (6 * d));
            dot.setLayoutParams(lp);
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(99f * d);
            gd.setColor(active ? activeColor : idleColor);
            dot.setBackground(gd);
            llDots.addView(dot);
        }
    }

    public void loadAvatarPreview(@Nullable String path) {
        if (ivAvatar == null || path == null || path.isEmpty()) return;
        File f = new File(path);
        if (f.exists()) {
            Bitmap bmp = BitmapFactory.decodeFile(path);
            if (bmp != null) {
                ivAvatar.setPadding(0, 0, 0, 0);
                ivAvatar.setColorFilter(null);
                ivAvatar.setImageBitmap(bmp);
            }
        }
    }
}
