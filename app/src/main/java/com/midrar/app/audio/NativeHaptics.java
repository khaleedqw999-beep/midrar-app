package com.midrar.app.audio;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

public class NativeHaptics {
    private static NativeHaptics instance;
    private final Vibrator vibrator;
    private boolean enabled = true;

    private NativeHaptics(Context context) {
        Context appContext = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            vibrator = vm != null ? vm.getDefaultVibrator() : null;
        } else {
            vibrator = (Vibrator) appContext.getSystemService(Context.VIBRATOR_SERVICE);
        }
    }

    public static synchronized NativeHaptics getInstance(Context context) {
        if (instance == null) {
            instance = new NativeHaptics(context);
        }
        return instance;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled && vibrator != null) {
            try {
                vibrator.cancel();
            } catch (Exception ignored) {}
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void gentleTick() {
        lightTap();
    }

    // Ultra-light 12ms tick on regular tap
    public void lightTap() {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK));
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(12);
            }
        } catch (Exception ignored) {}
    }

    // Medium pulse on 33 counts
    public void mediumPulse() {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK));
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(45, 220));
            } else {
                vibrator.vibrate(45);
            }
        } catch (Exception ignored) {}
    }

    // Distinct double-pulse every 100 counts (noticeable without looking at the screen)
    public void hundredMilestonePattern() {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            long[] timings = {0, 85, 95, 135};
            int[] amplitudes = {0, 220, 0, 255};
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1));
            } else {
                vibrator.vibrate(timings, -1);
            }
        } catch (Exception ignored) {}
    }

    // Unmistakable 3-pulse escalating celebration when Daily Goal, Adhkar, or Wird is completed (eyes-free safe!)
    public void goalCompletedPattern() {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            long[] timings = {0, 140, 100, 190, 100, 320};
            int[] amplitudes = {0, 220, 0, 255, 0, 255};
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1));
            } else {
                vibrator.vibrate(timings, -1);
            }
        } catch (Exception ignored) {}
    }

    // Celebratory pulse on stage up or cycle complete
    public void celebrationPulse() {
        goalCompletedPattern();
    }

    public void celebrate() {
        goalCompletedPattern();
    }
}
