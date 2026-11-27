package com.midrar.app.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.SoundPool;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

public class ProceduralAudioEngine {
    private static final String TAG = "ProceduralAudioEngine";
    private static ProceduralAudioEngine instance;
    private static final int SAMPLE_RATE = 22050;
    private final Random random = new Random();

    private SoundPool soundPool;
    private int dropSoundId = -1;
    private int chimeSoundId = -1;
    private boolean isLoaded = false;
    private boolean isMuted = false;

    private AudioTrack rainTrack = null;
    private boolean isRainPlaying = false;

    private ProceduralAudioEngine() {}

    public static synchronized ProceduralAudioEngine getInstance() {
        if (instance == null) {
            instance = new ProceduralAudioEngine();
        }
        return instance;
    }

    public synchronized void init(Context context) {
        if (soundPool != null) return;

        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();

            soundPool = new SoundPool.Builder()
                    .setMaxStreams(8)
                    .setAudioAttributes(attrs)
                    .build();

            soundPool.setOnLoadCompleteListener((sp, sampleId, status) -> {
                if (status == 0) {
                    isLoaded = true;
                }
            });

            File cacheDir = context.getCacheDir();
            File dropFile = new File(cacheDir, "drop_sound_v2.wav");
            File chimeFile = new File(cacheDir, "chime_sound_v2.wav");

            // Synthesize drop sound WAV if needed
            if (!dropFile.exists() || dropFile.length() < 100) {
                generateDropWav(dropFile);
            }
            // Synthesize harmonic chime WAV if needed
            if (!chimeFile.exists() || chimeFile.length() < 100) {
                generateChimeWav(chimeFile);
            }

            if (dropFile.exists()) {
                dropSoundId = soundPool.load(dropFile.getAbsolutePath(), 1);
            }
            if (chimeFile.exists()) {
                chimeSoundId = soundPool.load(chimeFile.getAbsolutePath(), 1);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed to init SoundPool", t);
        }
    }

    public void setMuted(boolean muted) {
        this.isMuted = muted;
        if (muted && isRainPlaying) {
            stopRainAmbience();
        }
    }

    public boolean isMuted() {
        return isMuted;
    }

    // Play crisp, delicate water droplet with zero latency and random pitch
    public void playDropSound() {
        if (isMuted || soundPool == null || dropSoundId == -1) return;
        try {
            float pitch = 0.92f + random.nextFloat() * 0.20f; // Organic variation
            // Ultra-soft, gentle, soothing whisper droplet
            soundPool.play(dropSoundId, 0.16f, 0.16f, 1, 0, pitch);
        } catch (Throwable ignored) {}
    }

    // Play warm pentatonic spiritual chime
    public void playHarmonicChime() {
        playChime(true);
    }

    public void playChime(boolean celebrate) {
        if (isMuted || soundPool == null || chimeSoundId == -1) return;
        try {
            soundPool.play(chimeSoundId, 0.45f, 0.45f, 2, 0, celebrate ? 1.02f : 0.95f);
        } catch (Throwable ignored) {}
    }

    // Gentle Pink Noise Rain Ambience during Flow State (whisper soft volume)
    public synchronized void startRainAmbience() {
        if (isMuted || isRainPlaying) return;
        isRainPlaying = true;

        new Thread(() -> {
            try {
                int loopSamples = SAMPLE_RATE * 2;
                short[] buffer = new short[loopSamples];

                double b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0;
                for (int i = 0; i < loopSamples; i++) {
                    double white = random.nextDouble() * 2.0 - 1.0;
                    b0 = 0.99886 * b0 + white * 0.0555179;
                    b1 = 0.99332 * b1 + white * 0.0750759;
                    b2 = 0.96900 * b2 + white * 0.1538520;
                    b3 = 0.86650 * b3 + white * 0.3104856;
                    b4 = 0.55000 * b4 + white * 0.5329522;
                    b5 = -0.7616 * b5 - white * 0.0168980;
                    // Ultra-gentle whisper rain ambience
                    double pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.0018;
                    b6 = white * 0.115926;
                    buffer[i] = (short) (pink * 32767);
                }

                synchronized (this) {
                    if (!isRainPlaying) return;
                    rainTrack = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_GAME)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                    .build())
                            .setAudioFormat(new AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(SAMPLE_RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build())
                            .setBufferSizeInBytes(buffer.length * 2)
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .build();

                    rainTrack.write(buffer, 0, buffer.length);
                    rainTrack.setLoopPoints(0, buffer.length, -1);
                    rainTrack.setVolume(0.08f); // Ultra-quiet whisper-soft volume
                    rainTrack.play();
                }
            } catch (Throwable ignored) {
                isRainPlaying = false;
            }
        }, "MidrarRainAmbience").start();
    }

    public synchronized void stopRainAmbience() {
        isRainPlaying = false;
        if (rainTrack != null) {
            try {
                rainTrack.stop();
                rainTrack.release();
            } catch (Throwable ignored) {}
            rainTrack = null;
        }
    }

    // --- Procedural WAV Generation Helpers ---

    private void generateDropWav(File file) {
        int numSamples = (int) (SAMPLE_RATE * 0.14);
        short[] buffer = new short[numSamples];
        double baseFreq = 720.0;

        for (int i = 0; i < numSamples; i++) {
            double t = (double) i / SAMPLE_RATE;
            double currentFreq = baseFreq * (1.0 + 0.35 * Math.sin(Math.PI * t / 0.07));
            double envelope = Math.sin(Math.PI * Math.min(1.0, t / 0.015)) * Math.exp(-t * 30.0);
            double sample = Math.sin(2.0 * Math.PI * currentFreq * t) * envelope;
            buffer[i] = (short) (sample * 24000);
        }

        writeWav(file, buffer, SAMPLE_RATE);
    }

    private void generateChimeWav(File file) {
        int durationMs = 850;
        int numSamples = (int) (SAMPLE_RATE * (durationMs / 1000.0));
        short[] buffer = new short[numSamples];
        double[] freqs = new double[]{349.23, 440.0, 523.25, 659.25, 783.99};

        for (int i = 0; i < numSamples; i++) {
            double t = (double) i / SAMPLE_RATE;
            double combined = 0.0;

            for (int n = 0; n < freqs.length; n++) {
                double noteStart = n * 0.075;
                if (t >= noteStart) {
                    double noteT = t - noteStart;
                    double env = Math.sin(Math.PI * Math.min(1.0, noteT / 0.02)) * Math.exp(-noteT * 5.0);
                    combined += Math.sin(2.0 * Math.PI * freqs[n] * noteT) * env * 0.28;
                }
            }
            buffer[i] = (short) (Math.max(-1.0, Math.min(1.0, combined)) * 26000);
        }

        writeWav(file, buffer, SAMPLE_RATE);
    }

    private static void writeWav(File file, short[] pcmSamples, int sampleRate) {
        try {
            int dataLength = pcmSamples.length * 2;
            int totalLength = 36 + dataLength;

            ByteBuffer buf = ByteBuffer.allocate(44 + dataLength).order(ByteOrder.LITTLE_ENDIAN);
            buf.put("RIFF".getBytes());
            buf.putInt(totalLength);
            buf.put("WAVE".getBytes());
            buf.put("fmt ".getBytes());
            buf.putInt(16);
            buf.putShort((short) 1); // PCM format
            buf.putShort((short) 1); // Mono
            buf.putInt(sampleRate);
            buf.putInt(sampleRate * 2); // Byte rate
            buf.putShort((short) 2); // Block align
            buf.putShort((short) 16); // 16-bit
            buf.put("data".getBytes());
            buf.putInt(dataLength);

            for (short s : pcmSamples) {
                buf.putShort(s);
            }

            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(buf.array());
            }
        } catch (IOException e) {
            Log.e(TAG, "Error writing WAV: " + file.getName(), e);
        }
    }
}
