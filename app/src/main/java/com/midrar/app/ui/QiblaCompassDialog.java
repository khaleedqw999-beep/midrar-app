package com.midrar.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import com.midrar.app.R;
import com.midrar.app.data.AppSettings;
import com.midrar.app.data.AppState;
import com.midrar.app.data.PrayerTimeCalculator;

/**
 * QiblaCompassDialog V5.3 - Precision Offline Qibla Compass for Android.
 *
 * Uses Sensor.TYPE_ROTATION_VECTOR (with Accelerometer + Magnetometer fallback),
 * corrects Magnetic North to True North via android.hardware.GeomagneticField,
 * applies circular sin/cos low-pass filtering for rock-solid smoothness,
 * and computes exact great-circle azimuth to the Holy Kaaba (21.422487° N, 39.826206° E).
 */
public final class QiblaCompassDialog implements SensorEventListener {

    private static final double KAABA_LAT = 21.422487;
    private static final double KAABA_LON = 39.826206;

    private final Context context;
    private final Dialog dialog;
    private final SensorManager sensorManager;
    private final Sensor rotationSensor;
    private final Sensor accelSensor;
    private final Sensor magnetSensor;

    private final double qiblaBearing;
    private final float magneticDeclination;
    private final int accentColor;

    private final float[] rotMatrix = new float[9];
    private final float[] orientAngles = new float[3];
    private final float[] lastAccel = new float[3];
    private final float[] lastMagnet = new float[3];
    private boolean hasAccel = false;
    private boolean hasMagnet = false;

    private double sinAvg = 0.0;
    private double cosAvg = 1.0;
    private boolean hasInitialHeading = false;
    private float smoothedTrueHeading = 0f;
    private boolean didVibrateAligned = false;

    private CompassDialView dialView;
    private TextView tvGuidance;
    private TextView tvCalibrationWarn;

    public static void show(Context context, AppState state) {
        if (context == null) return;
        new QiblaCompassDialog(context, state).open();
    }

    private QiblaCompassDialog(Context context, AppState state) {
        this.context = context;
        this.accentColor = ContextCompat.getColor(context, R.color.emerald_400);

        // Resolve best coordinates (real GPS if available, else selected city)
        AppSettings s = (state != null) ? state.settings : null;
        double lat;
        double lon;
        String label;
        if (s != null && s.autoLocationPrayerTimes && (Math.abs(s.userLat) > 0.001 || Math.abs(s.userLon) > 0.001)) {
            lat = s.userLat;
            lon = s.userLon;
            label = (s.detectedLocationName != null && !s.detectedLocationName.isEmpty())
                    ? s.detectedLocationName
                    : (s.userCity != null && !s.userCity.isEmpty() ? s.userCity : "موقعك المباشر GPS");
        } else {
            String cityName = (s != null && s.userCity != null && !s.userCity.isEmpty()) ? s.userCity : "لحج";
            PrayerTimeCalculator.CityCoords city = PrayerTimeCalculator.getCity(cityName);
            lat = city.lat;
            lon = city.lon;
            label = city.arabicName;
        }

        this.qiblaBearing = computeQiblaBearing(lat, lon);
        GeomagneticField geoField = new GeomagneticField(
                (float) lat, (float) lon, 0f, System.currentTimeMillis()
        );
        this.magneticDeclination = geoField.getDeclination();

        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            this.rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            this.accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            this.magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        } else {
            this.rotationSensor = null;
            this.accelSensor = null;
            this.magnetSensor = null;
        }

        this.dialog = new Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        if (dialog.getWindow() != null) {
            dialog.getWindow().requestFeature(Window.FEATURE_NO_TITLE);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.parseColor("#081310")));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                dialog.getWindow().setStatusBarColor(Color.parseColor("#081310"));
                dialog.getWindow().setNavigationBarColor(Color.parseColor("#081310"));
            }
        }
        dialog.setContentView(buildRootView(label));
        dialog.setOnDismissListener(d -> stopSensors());
    }

    private void open() {
        dialog.show();
        startSensors();
    }

    private void startSensors() {
        if (sensorManager == null) return;
        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
        } else if (accelSensor != null && magnetSensor != null) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI);
        } else {
            if (tvGuidance != null) {
                tvGuidance.setText("هذا الهاتف لا يحتوي على مستشعر بوصلة مغناطيسية");
            }
        }
    }

    private void stopSensors() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    private View buildRootView(String locationLabel) {
        float d = context.getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.parseColor("#081310"));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding((int) (20 * d), (int) (22 * d), (int) (20 * d), (int) (24 * d));

        // Header Row
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tvTitle = new TextView(context);
        tvTitle.setText("بوصلة القبلة");
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(21f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(tvTitle);

        TextView btnClose = new TextView(context);
        btnClose.setText("إغلاق");
        btnClose.setTextColor(accentColor);
        btnClose.setTextSize(14.5f);
        btnClose.setTypeface(null, Typeface.BOLD);
        btnClose.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setCornerRadius(14 * d);
        closeBg.setColor(Color.parseColor("#162822"));
        btnClose.setBackground(closeBg);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        header.addView(btnClose);
        root.addView(header);

        // Location + Bearing subtitle
        TextView tvLoc = new TextView(context);
        tvLoc.setText("موقعك: " + locationLabel);
        tvLoc.setTextColor(accentColor);
        tvLoc.setTextSize(14.5f);
        tvLoc.setTypeface(null, Typeface.BOLD);
        tvLoc.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams locLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        locLp.topMargin = (int) (16 * d);
        tvLoc.setLayoutParams(locLp);
        root.addView(tvLoc);

        TextView tvBearing = new TextView(context);
        tvBearing.setText("زاوية القبلة: " + Math.round(qiblaBearing) + "° نحو مكة المكرمة • الشمال الحقيقي ✓");
        tvBearing.setTextColor(Color.parseColor("#9FB3AC"));
        tvBearing.setTextSize(12.5f);
        tvBearing.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = (int) (4 * d);
        tvBearing.setLayoutParams(brLp);
        root.addView(tvBearing);

        // Calibration warning pill (shown only when magnetometer accuracy is low)
        tvCalibrationWarn = new TextView(context);
        tvCalibrationWarn.setText("⚠️ حرّك الهاتف على شكل رقم 8 بعيداً عن المعادن لمعايرة البوصلة");
        tvCalibrationWarn.setTextColor(Color.parseColor("#F5B942"));
        tvCalibrationWarn.setTextSize(11.5f);
        tvCalibrationWarn.setGravity(Gravity.CENTER);
        tvCalibrationWarn.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
        GradientDrawable warnBg = new GradientDrawable();
        warnBg.setCornerRadius(20 * d);
        warnBg.setColor(Color.parseColor("#2A2210"));
        tvCalibrationWarn.setBackground(warnBg);
        LinearLayout.LayoutParams warnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        warnLp.topMargin = (int) (10 * d);
        tvCalibrationWarn.setLayoutParams(warnLp);
        tvCalibrationWarn.setVisibility(View.GONE);
        root.addView(tvCalibrationWarn);

        // Flexible spacer
        View spTop = new View(context);
        spTop.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        root.addView(spTop);

        // Custom Precision Compass Dial View
        dialView = new CompassDialView(context, (float) qiblaBearing, accentColor);
        int dialSize = (int) (300 * d);
        LinearLayout.LayoutParams dialLp = new LinearLayout.LayoutParams(dialSize, dialSize);
        dialView.setLayoutParams(dialLp);
        root.addView(dialView);

        // Live directional guidance pill
        tvGuidance = new TextView(context);
        tvGuidance.setText("أدِر الهاتف بهدوء حتى يتطابق سهم الكعبة مع المثلث العلوي");
        tvGuidance.setTextColor(Color.parseColor("#D5E3DE"));
        tvGuidance.setTextSize(14f);
        tvGuidance.setTypeface(null, Typeface.BOLD);
        tvGuidance.setGravity(Gravity.CENTER);
        tvGuidance.setPadding((int) (18 * d), (int) (11 * d), (int) (18 * d), (int) (11 * d));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(24 * d);
        pillBg.setColor(Color.parseColor("#13231D"));
        tvGuidance.setBackground(pillBg);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gLp.topMargin = (int) (20 * d);
        tvGuidance.setLayoutParams(gLp);
        root.addView(tvGuidance);

        View spBottom = new View(context);
        spBottom.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        root.addView(spBottom);

        TextView tvFooter = new TextView(context);
        tvFooter.setText("تعمل بدون إنترنت • أمسك الهاتف مستوياً وبعيداً عن المغناطيس");
        tvFooter.setTextColor(Color.parseColor("#7D948C"));
        tvFooter.setTextSize(11.5f);
        tvFooter.setGravity(Gravity.CENTER);
        root.addView(tvFooter);

        return root;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null) return;
        float rawMagneticDeg;

        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values);
            SensorManager.getOrientation(rotMatrix, orientAngles);
            rawMagneticDeg = (float) Math.toDegrees(orientAngles[0]);
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, lastAccel, 0, 3);
            hasAccel = true;
            if (!hasMagnet) return;
            if (!SensorManager.getRotationMatrix(rotMatrix, null, lastAccel, lastMagnet)) return;
            SensorManager.getOrientation(rotMatrix, orientAngles);
            rawMagneticDeg = (float) Math.toDegrees(orientAngles[0]);
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, lastMagnet, 0, 3);
            hasMagnet = true;
            if (!hasAccel) return;
            if (!SensorManager.getRotationMatrix(rotMatrix, null, lastAccel, lastMagnet)) return;
            SensorManager.getOrientation(rotMatrix, orientAngles);
            rawMagneticDeg = (float) Math.toDegrees(orientAngles[0]);
        } else {
            return;
        }

        // Convert Magnetic North -> True North using local GeomagneticField declination
        float trueDeg = (rawMagneticDeg + magneticDeclination + 360f) % 360f;
        double rad = Math.toRadians(trueDeg);
        final double alpha = 0.16;
        if (!hasInitialHeading) {
            sinAvg = Math.sin(rad);
            cosAvg = Math.cos(rad);
            hasInitialHeading = true;
        } else {
            sinAvg = sinAvg * (1.0 - alpha) + Math.sin(rad) * alpha;
            cosAvg = cosAvg * (1.0 - alpha) + Math.cos(rad) * alpha;
        }
        double filtered = Math.toDegrees(Math.atan2(sinAvg, cosAvg));
        if (filtered < 0) filtered += 360.0;
        smoothedTrueHeading = (float) filtered;

        double diff = qiblaBearing - smoothedTrueHeading;
        while (diff > 180.0) diff -= 360.0;
        while (diff < -180.0) diff += 360.0;
        boolean aligned = Math.abs(diff) <= 3.5;

        if (dialView != null) {
            dialView.updateHeading(smoothedTrueHeading, aligned);
        }

        if (tvGuidance != null) {
            if (aligned) {
                tvGuidance.setText("أنت الآن باتجاه القبلة تماماً ✓");
                tvGuidance.setTextColor(accentColor);
                if (!didVibrateAligned) {
                    didVibrateAligned = true;
                    triggerGentleHaptic();
                }
            } else {
                didVibrateAligned = false;
                int absDeg = (int) Math.round(Math.abs(diff));
                tvGuidance.setText(diff > 0
                        ? "أدِر الهاتف قليلاً لليمين (" + absDeg + "°)"
                        : "أدِر الهاتف قليلاً لليسار (" + absDeg + "°)");
                tvGuidance.setTextColor(Color.parseColor("#D5E3DE"));
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (tvCalibrationWarn == null) return;
        boolean low = (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
                || accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW);
        tvCalibrationWarn.setVisibility(low ? View.VISIBLE : View.GONE);
    }

    private void triggerGentleHaptic() {
        try {
            Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(35);
            }
        } catch (Exception ignored) {}
    }

    public static double computeQiblaBearing(double latDeg, double lonDeg) {
        double lat1 = Math.toRadians(latDeg);
        double lon1 = Math.toRadians(lonDeg);
        double lat2 = Math.toRadians(KAABA_LAT);
        double lon2 = Math.toRadians(KAABA_LON);
        double dLon = lon2 - lon1;
        double y = Math.sin(dLon) * Math.cos(lat2);
        double x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLon);
        double deg = Math.toDegrees(Math.atan2(y, x));
        return (deg + 360.0) % 360.0;
    }

    private static final class CompassDialView extends View {
        private final float qiblaBearing;
        private final int accentColor;
        private float headingDeg = 0f;
        private boolean aligned = false;

        private final Paint ringFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint northTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint needlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint kaabaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint kaabaGoldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path topNotch = new Path();

        CompassDialView(Context ctx, float qiblaBearing, int accentColor) {
            super(ctx);
            this.qiblaBearing = qiblaBearing;
            this.accentColor = accentColor;
            float d = ctx.getResources().getDisplayMetrics().density;

            ringFill.setStyle(Paint.Style.FILL);
            ringFill.setColor(Color.parseColor("#11211B"));

            ringStroke.setStyle(Paint.Style.STROKE);
            ringStroke.setStrokeWidth(2.5f * d);
            ringStroke.setColor(Color.parseColor("#244237"));

            tickPaint.setStyle(Paint.Style.STROKE);
            tickPaint.setStrokeCap(Paint.Cap.ROUND);
            tickPaint.setColor(Color.parseColor("#547066"));

            northTickPaint.setStyle(Paint.Style.STROKE);
            northTickPaint.setStrokeCap(Paint.Cap.ROUND);
            northTickPaint.setStrokeWidth(3f * d);
            northTickPaint.setColor(Color.parseColor("#E05A4F"));

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(14f * d);
            textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            needlePaint.setStyle(Paint.Style.STROKE);
            needlePaint.setStrokeCap(Paint.Cap.ROUND);
            needlePaint.setStrokeWidth(5f * d);

            kaabaPaint.setStyle(Paint.Style.FILL);
            kaabaPaint.setColor(Color.parseColor("#111111"));

            kaabaGoldPaint.setStyle(Paint.Style.STROKE);
            kaabaGoldPaint.setStrokeWidth(2f * d);
            kaabaGoldPaint.setColor(Color.parseColor("#E5B454"));
        }

        void updateHeading(float newHeading, boolean isAligned) {
            this.headingDeg = newHeading;
            this.aligned = isAligned;
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f + 8f * d;
            float r = Math.min(w, h) * 0.44f;

            // Fixed top alignment notch (exact 12 o'clock center of phone)
            int activeCol = aligned ? accentColor : Color.parseColor("#D99B38");
            topNotch.reset();
            topNotch.moveTo(cx, cy - r - 3f * d);
            topNotch.lineTo(cx - 8f * d, cy - r - 16f * d);
            topNotch.lineTo(cx + 8f * d, cy - r - 16f * d);
            topNotch.close();
            Paint notchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            notchPaint.setStyle(Paint.Style.FILL);
            notchPaint.setColor(activeCol);
            canvas.drawPath(topNotch, notchPaint);

            // Outer circle
            ringStroke.setColor(aligned ? accentColor : Color.parseColor("#244237"));
            ringStroke.setStrokeWidth((aligned ? 4f : 2f) * d);
            canvas.drawCircle(cx, cy, r, ringFill);
            canvas.drawCircle(cx, cy, r, ringStroke);

            // Rotate entire North-up dial + locked Qibla needle by -headingDeg
            canvas.save();
            canvas.rotate(-headingDeg, cx, cy);

            for (int i = 0; i < 36; i++) {
                canvas.save();
                canvas.rotate(i * 10f, cx, cy);
                boolean cardinal = (i % 9 == 0);
                float len = cardinal ? 13f * d : 6f * d;
                if (i == 0) {
                    canvas.drawLine(cx, cy - r + 8f * d, cx, cy - r + 8f * d + len, northTickPaint);
                } else {
                    tickPaint.setStrokeWidth((cardinal ? 2.5f : 1.1f) * d);
                    tickPaint.setColor(cardinal ? accentColor : Color.parseColor("#476258"));
                    canvas.drawLine(cx, cy - r + 8f * d, cx, cy - r + 8f * d + len, tickPaint);
                }
                canvas.restore();
            }

            // Cardinal letters (always upright? Keep dial-aligned for clean compass feel)
            float labelR = r - 32f * d;
            textPaint.setColor(Color.parseColor("#E05A4F"));
            canvas.drawText("ش", cx, cy - labelR + 5f * d, textPaint);
            textPaint.setColor(Color.parseColor("#8CA69C"));
            canvas.drawText("ج", cx, cy + labelR + 5f * d, textPaint);
            canvas.drawText("ق", cx + labelR, cy + 5f * d, textPaint);
            canvas.drawText("غ", cx - labelR, cy + 5f * d, textPaint);

            // Qibla Needle locked at exact qiblaBearing on the dial
            canvas.save();
            canvas.rotate(qiblaBearing, cx, cy);
            needlePaint.setColor(activeCol);
            canvas.drawLine(cx, cy, cx, cy - r + 42f * d, needlePaint);

            // Stylized Kaaba cube icon at needle tip
            float ky = cy - r + 28f * d;
            float ks = 10f * d;
            canvas.drawRoundRect(cx - ks, ky - ks, cx + ks, ky + ks, 3f * d, 3f * d, kaabaPaint);
            canvas.drawRoundRect(cx - ks, ky - ks, cx + ks, ky + ks, 3f * d, 3f * d, kaabaGoldPaint);
            canvas.drawLine(cx - ks, ky - 3f * d, cx + ks, ky - 3f * d, kaabaGoldPaint);
            canvas.restore();

            canvas.restore();

            // Center pivot dot
            Paint pivot = new Paint(Paint.ANTI_ALIAS_FLAG);
            pivot.setStyle(Paint.Style.FILL);
            pivot.setColor(activeCol);
            canvas.drawCircle(cx, cy, 7f * d, pivot);
        }
    }
}
