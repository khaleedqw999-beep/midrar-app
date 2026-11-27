package com.midrar.app.cinema;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.opengl.GLSurfaceView;
import android.util.AttributeSet;
import android.view.MotionEvent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.midrar.app.data.AppState;
import com.midrar.app.data.StorageManager;

/**
 * CinemaGLSurfaceView - Hardware-Accelerated OpenGL ES 2.0 Full-Bleed Cinema Surface.
 *
 * Features:
 * - EGL RGBA8888 continuous 60fps rendering via CinemaRenderer.
 * - Native Gyroscope (Sensor.TYPE_ROTATION_VECTOR) 2.5D depth parallax with low-pass smoothing.
 * - Clean touch disambiguation: crisp Dhikr taps trigger rain + radial water ripple without
 *   ever showing reset popups, while gentle drags offer subtle camera look-around.
 * - 100% thread-safe state forwarding via GLSurfaceView.queueEvent().
 */
public class CinemaGLSurfaceView extends GLSurfaceView implements SensorEventListener {

    public interface OnOasisTapListener {
        void onOasisTapped(float x, float y);
    }

    private final CinemaRenderer renderer;
    private OnOasisTapListener tapListener;

    // Gyroscope / Rotation Vector Sensor for 2.5D depth parallax
    private final SensorManager sensorManager;
    private final Sensor rotationSensor;
    private final float[] rotationMatrix = new float[9];
    private final float[] orientationAngles = new float[3];
    private boolean hasBaselineOrientation = false;
    private float basePitch = 0f;
    private float baseRoll = 0f;
    private float gyroParallaxX = 0f;
    private float gyroParallaxY = 0f;
    private boolean gyroParallaxEnabled = true;

    // Touch disambiguation (Dhikr tap vs subtle camera look-around)
    private final float tapThresholdPx;
    private float downX, downY;
    private long downTime;
    private boolean isDraggingCamera = false;
    private float touchLookX = 0f;
    private float touchLookY = 0f;

    public CinemaGLSurfaceView(@NonNull Context context) {
        this(context, null);
    }

    public CinemaGLSurfaceView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 8, 0, 0);
        setPreserveEGLContextOnPause(true);

        renderer = new CinemaRenderer(context);
        setRenderer(renderer);
        setRenderMode(RENDERMODE_CONTINUOUSLY);

        tapThresholdPx = 22.0f * getResources().getDisplayMetrics().density;

        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        } else {
            rotationSensor = null;
        }
    }

    public void setOnOasisTapListener(@Nullable OnOasisTapListener listener) {
        this.tapListener = listener;
    }

    /**
     * Thread-safe update of Oasis growth, 24h sky mode, flow state, and vitality.
     */
    public void updateState(@Nullable AppState state, boolean flowState, boolean wilted) {
        final long cycleDhikr = (state != null)
                ? Math.max(0L, state.totalIstighfar - state.oasisCycleStartTotal) : 0L;
        final String mode = (state != null && state.settings != null && state.settings.skyMode != null)
                ? state.settings.skyMode : "auto";
        final float vitality = (state != null)
                ? (wilted ? Math.min(0.45f, StorageManager.vitalityFor(state.lastTapTimestamp))
                          : StorageManager.vitalityFor(state.lastTapTimestamp))
                : 1.0f;
        int rainLvl = (state != null && state.settings != null) ? state.settings.rainVisualLevel : 2;
        final float rainScale = (rainLvl <= 1) ? 0.55f : (rainLvl >= 3 ? 1.45f : 1.0f);
        this.gyroParallaxEnabled = (state == null || state.settings == null || state.settings.gyroParallaxEnabled);
        if (!this.gyroParallaxEnabled) {
            gyroParallaxX = 0f;
            gyroParallaxY = 0f;
            pushCombinedParallax();
        }

        final boolean wiltedNow = wilted;
        queueEvent(() -> renderer.setOasisState(cycleDhikr, mode, flowState, vitality, rainScale, wiltedNow));
    }

    /**
     * Triggers GPU rain-on-lens impulse + expanding radial water ripple at tap coordinates.
     */
    public void onValidTap(float tapX, float tapY) {
        onValidTap(tapX, tapY, 0);
    }

    public void onValidTap(float tapX, float tapY, int effectType) {
        final int w = Math.max(1, getWidth());
        final int h = Math.max(1, getHeight());
        final float nx = (tapX >= 0f && tapX <= w) ? (tapX / (float) w) : 0.5f;
        final float ny = (tapY >= 0f && tapY <= h) ? (tapY / (float) h) : 0.62f;

        queueEvent(() -> renderer.triggerTap(nx, ny, effectType));
    }

    /**
     * Triggers the dramatic emerald-gold light wave on stage-up or 33-tap revival.
     */
    public void celebrate(int stage, boolean revive) {
        queueEvent(renderer::triggerCelebrationWave);
    }

    /**
     * Captures the live rendered OpenGL ES frame for the 9:16 Story Card share feature.
     */
    public void captureFrame(@NonNull CinemaRenderer.FrameCaptureCallback callback) {
        queueEvent(() -> renderer.requestFrameCapture(callback));
    }

    // -------------------------------------------------------------------------
    // Lifecycle & Sensor Management
    // -------------------------------------------------------------------------

    @Override
    public void onResume() {
        super.onResume();
        hasBaselineOrientation = false;
        if (sensorManager != null && rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override
    public void onPause() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        super.onPause();
    }

    // -------------------------------------------------------------------------
    // Gyroscope 2.5D Parallax
    // -------------------------------------------------------------------------

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!gyroParallaxEnabled || event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
        SensorManager.getOrientation(rotationMatrix, orientationAngles);

        float pitch = orientationAngles[1];
        float roll = orientationAngles[2];

        if (!hasBaselineOrientation) {
            basePitch = pitch;
            baseRoll = roll;
            hasBaselineOrientation = true;
            return;
        }

        // Gently recenter baseline over time so holding angle stays comfortable
        basePitch += (pitch - basePitch) * 0.015f;
        baseRoll += (roll - baseRoll) * 0.015f;

        float dRoll = clamp((roll - baseRoll) * 2.2f, -1f, 1f);
        float dPitch = clamp((pitch - basePitch) * 2.2f, -1f, 1f);

        gyroParallaxX += (dRoll - gyroParallaxX) * 0.14f;
        gyroParallaxY += (dPitch - gyroParallaxY) * 0.14f;

        pushCombinedParallax();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Not needed
    }

    private void pushCombinedParallax() {
        final float px = clamp(gyroParallaxX * 0.65f + touchLookX * 0.55f, -1f, 1f);
        final float py = clamp(gyroParallaxY * 0.55f + touchLookY * 0.45f, -1f, 1f);
        queueEvent(() -> renderer.setParallax(px, py));
    }

    // -------------------------------------------------------------------------
    // Touch Handling: Clean Dhikr Tap vs Subtle Camera Look-Around
    // -------------------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                downTime = System.currentTimeMillis();
                isDraggingCamera = false;
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                float dist = (float) Math.hypot(dx, dy);
                if (dist > tapThresholdPx) {
                    isDraggingCamera = true;
                    float w = Math.max(1f, getWidth());
                    float h = Math.max(1f, getHeight());
                    touchLookX = clamp(dx / (w * 0.45f), -1f, 1f);
                    touchLookY = clamp(dy / (h * 0.45f), -1f, 1f);
                    pushCombinedParallax();
                }
                return true;
            }

            case MotionEvent.ACTION_UP: {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                float dist = (float) Math.hypot(dx, dy);
                long duration = System.currentTimeMillis() - downTime;

                if (!isDraggingCamera && dist <= tapThresholdPx && duration <= 450L) {
                    if (tapListener != null) {
                        tapListener.onOasisTapped(event.getX(), event.getY());
                    }
                }
                // Softly release manual camera look offset back to neutral
                touchLookX = 0f;
                touchLookY = 0f;
                isDraggingCamera = false;
                pushCombinedParallax();
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                touchLookX = 0f;
                touchLookY = 0f;
                isDraggingCamera = false;
                pushCombinedParallax();
                return true;
        }
        return super.onTouchEvent(event);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
