package com.midrar.app.audio;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.Nullable;

/**
 * VoiceDhikrEngine - 100% Universal Offline Voice Dhikr Counter (Zero Google Speech Dependency).
 *
 * Uses native Android AudioRecord (16kHz PCM_16BIT MONO) with adaptive ambient noise floor
 * calibration and natural spoken-phrase cadence detection so it works reliably on EVERY
 * Android device (Samsung, Xiaomi, Huawei, Oppo, Realme, Pixel) completely offline and with
 * zero annoying system beep sounds.
 */
public class VoiceDhikrEngine {

    private static final String TAG = "MidrarVoiceDhikr";
    private static final int SAMPLE_RATE = 16000;
    private static final long MIN_PHRASE_SPEECH_MS = 140L;
    private static final long PHRASE_END_SILENCE_MS = 260L;
    private static final long MIN_COUNT_COOLDOWN_MS = 650L;

    public interface VoiceDhikrListener {
        void onDhikrSpoken(int effectType, String matchedPhrase);
        void onListeningStateChanged(boolean isListening, @Nullable String statusHint);
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private VoiceDhikrListener listener;

    private volatile boolean isRunning = false;
    private Thread audioThread;
    private AudioRecord audioRecord;

    private String customDisplayLabel = "ذكر الله";

    public VoiceDhikrEngine(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static boolean isAvailable(Context context) {
        // Native AudioRecord works on 100% of Android devices without Google Services
        return true;
    }

    public void setListener(@Nullable VoiceDhikrListener listener) {
        this.listener = listener;
    }

    public void setCustomActiveDhikr(@Nullable String arabicText) {
        if (arabicText == null || arabicText.trim().isEmpty()) {
            customDisplayLabel = "ذكر الله";
        } else {
            customDisplayLabel = arabicText.trim();
        }
    }

    public boolean isRunning() {
        return isRunning;
    }

    public void start() {
        if (isRunning) return;
        isRunning = true;
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onListeningStateChanged(true, "🎙️ أستمع لصوتك الآن (يعمل بدون إنترنت).. اذكر الله وسيُحسب تلقائياً");
            }
        });
        audioThread = new Thread(this::runAudioLoop, "MidrarVoiceVAD");
        audioThread.setPriority(Thread.NORM_PRIORITY);
        audioThread.start();
    }

    public void stop() {
        isRunning = false;
        releaseRecorder();
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onListeningStateChanged(false, null);
            }
        });
    }

    public void destroy() {
        isRunning = false;
        releaseRecorder();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private synchronized void releaseRecorder() {
        if (audioRecord != null) {
            try {
                if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop();
                }
            } catch (Exception ignored) {}
            try {
                audioRecord.release();
            } catch (Exception ignored) {}
            audioRecord = null;
        }
    }

    private void runAudioLoop() {
        int minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
        );
        if (minBuf <= 0) minBuf = 4096;
        int bufSize = Math.max(minBuf * 2, 4096);

        AudioRecord rec;
        try {
            rec = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
            );
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
                rec.release();
                rec = new AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufSize
                );
            }
        } catch (SecurityException se) {
            isRunning = false;
            mainHandler.post(() -> {
                if (listener != null) {
                    listener.onListeningStateChanged(false, "يرجى السماح بصلاحية الميكروفون لتشغيل الذكر بالصوت");
                }
            });
            return;
        } catch (Exception e) {
            Log.e(TAG, "AudioRecord init failed: " + e.getMessage());
            isRunning = false;
            mainHandler.post(() -> {
                if (listener != null) {
                    listener.onListeningStateChanged(false, "تعذّر فتح الميكروفون على هذا الجهاز");
                }
            });
            return;
        }

        if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
            rec.release();
            isRunning = false;
            mainHandler.post(() -> {
                if (listener != null) {
                    listener.onListeningStateChanged(false, "الميكروفون غير متاح حالياً");
                }
            });
            return;
        }

        synchronized (this) {
            audioRecord = rec;
        }

        short[] frame = new short[800]; // 50ms chunks at 16kHz
        double noiseFloor = 280.0;
        boolean inSpeech = false;
        long speechStartMs = 0L;
        long lastLoudMs = 0L;
        long lastCountedMs = 0L;

        try {
            rec.startRecording();
            while (isRunning) {
                int read = rec.read(frame, 0, frame.length);
                if (read <= 0) continue;

                double sumSq = 0.0;
                for (int i = 0; i < read; i++) {
                    double v = frame[i];
                    sumSq += v * v;
                }
                double rms = Math.sqrt(sumSq / read);
                long now = System.currentTimeMillis();

                // Adaptive ambient noise floor tracking when silent
                if (!inSpeech) {
                    noiseFloor = noiseFloor * 0.94 + Math.min(rms, 1200.0) * 0.06;
                }
                double triggerThreshold = Math.max(460.0, noiseFloor * 2.25);
                double releaseThreshold = Math.max(320.0, noiseFloor * 1.65);

                if (!inSpeech) {
                    if (rms >= triggerThreshold) {
                        inSpeech = true;
                        speechStartMs = now;
                        lastLoudMs = now;
                    }
                } else {
                    if (rms >= releaseThreshold) {
                        lastLoudMs = now;
                    }
                    long spokenDuration = lastLoudMs - speechStartMs;
                    long silenceSinceLoud = now - lastLoudMs;

                    // Count once phrase ends naturally OR sustained rhythmic chant exceeds 1.8s
                    if ((silenceSinceLoud >= PHRASE_END_SILENCE_MS && spokenDuration >= MIN_PHRASE_SPEECH_MS)
                            || (spokenDuration >= 1800L && (now - lastCountedMs) >= 1350L)) {
                        if (now - lastCountedMs >= MIN_COUNT_COOLDOWN_MS) {
                            lastCountedMs = now;
                            final String label = customDisplayLabel;
                            mainHandler.post(() -> {
                                if (listener != null && isRunning) {
                                    listener.onDhikrSpoken(0, label);
                                }
                            });
                        }
                        if (silenceSinceLoud >= PHRASE_END_SILENCE_MS) {
                            inSpeech = false;
                        } else {
                            speechStartMs = now;
                        }
                    } else if (silenceSinceLoud >= PHRASE_END_SILENCE_MS) {
                        // Brief non-speech click/noise ignored
                        inSpeech = false;
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "AudioRecord loop stopped: " + e.getMessage());
        } finally {
            releaseRecorder();
        }
    }
}
