package com.midrar.app.cinema;

import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * CinemaRenderer - Locked 60fps OpenGL ES 2.0 Atmospheric & Cinematic Renderer.
 *
 * Manages multi-layer stage textures + raw RGBA material masks, seamless stage crossfading
 * across 7 growth tiers (0 -> 25 -> 120 -> 500 -> 2,000 -> 8,000 -> 25,000+), real-time
 * 24-hour astronomical uniforms, rain-on-lens physics, radial tap ripples, gentle thirst
 * & emerald-gold revival wave, and glReadPixels live frame capture for 9:16 Story Cards.
 */
public class CinemaRenderer implements GLSurfaceView.Renderer {

    private static final String TAG = "MidrarCinema";

    public interface FrameCaptureCallback {
        void onFrameCaptured(Bitmap frame);
    }

    // Continuous 7-stage Dhikr progression thresholds
    public static final int MAX_STAGE = 1192;
    public static final long TOTAL_CYCLE_DHIKR = 100000L; // 100K Journey: 0..15K Oasis (598 frames) + 15K..100K Blessed Mosque (600 frames)

    // Full-screen quad: (x, y, u, v)
    private static final float[] QUAD_VERTICES = {
            -1f, -1f, 0f, 1f,
             1f, -1f, 1f, 1f,
            -1f,  1f, 0f, 0f,
             1f,  1f, 1f, 0f
    };

    private final Context appContext;
    private final FloatBuffer quadBuffer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bakeExecutor = Executors.newSingleThreadExecutor();

    // GL handles
    private int programId = 0;
    private int aPositionLoc, aTexCoordLoc;
    private int uTexStageALoc, uTexStageBLoc, uMaskStageALoc, uMaskStageBLoc;
    private int uStageBlendLoc, uTimeLoc, uResolutionLoc, uTimeOfDayLoc;
    private int uParallaxLoc, uRainIntensityLoc, uTapImpulseLoc;
    private int uTapPosLoc, uTapTimeLoc, uVitalityLoc, uReviveWaveLoc, uMicroZoomLoc;
    private int uDhikrEffectTypeLoc, uRainScaleLoc, uStageSubProgressLoc, uFridayBoostLoc;

    private final int[] textures = new int[4]; // 0=texA, 1=texB, 2=maskA, 3=maskB
    private int loadedStageA = 0;
    private int loadedStageB = 0;
    private int requestedStageA = 0;
    private int requestedStageB = 0;

    private final AtomicReference<CinemaSceneBaker.BakedStage> pendingUploadA = new AtomicReference<>();
    private final AtomicReference<CinemaSceneBaker.BakedStage> pendingUploadB = new AtomicReference<>();
    private final AtomicReference<FrameCaptureCallback> pendingCapture = new AtomicReference<>();

    private int viewWidth = 1080;
    private int viewHeight = 1920;

    // Simulation state (updated on GL thread via queueEvent)
    private long lastFrameNanos = 0L;
    private float elapsedTime = 0f;

    private int desiredStage = 1;            // Discrete locked stage (1..7)
    private int activeStage = 1;             // Currently displayed solid stage (1..7)
    private int transitioningToStage = 0;   // Target stage during organic wave reveal
    private float stageTransitionT = 0f;     // 0.0 = solid activeStage, (0..1) = organic reveal
    private float targetSubProgress = 0f;    // 0.0..1.0 richness within current stage
    private float currentSubProgress = 0f;

    private String skyMode = "auto";
    private float currentTimeOfDay = 12.5f;
    private boolean timeOfDayInitialized = false;

    private float targetParallaxX = 0f;
    private float targetParallaxY = 0f;
    private float currentParallaxX = 0f;
    private float currentParallaxY = 0f;

    private boolean isFlowState = false;
    private float currentRainIntensity = 0.05f;
    private float tapImpulse = 0f;
    private float tapX = 0.5f;
    private float tapY = 0.65f;
    private float tapElapsed = 10f;

    private float targetVitality = 1.0f;
    private float currentVitality = 1.0f;
    private float reviveWaveProgress = 0f; // 0 = idle, (0..1) = active sweeping wave
    private float tapZoomPulse = 0f;
    private float dhikrEffectType = 0f;
    private float rainScale = 1.0f;

    public CinemaRenderer(Context context) {
        this.appContext = context.getApplicationContext();
        ByteBuffer bb = ByteBuffer.allocateDirect(QUAD_VERTICES.length * 4)
                .order(ByteOrder.nativeOrder());
        quadBuffer = bb.asFloatBuffer();
        quadBuffer.put(QUAD_VERTICES);
        quadBuffer.position(0);
    }

    // -------------------------------------------------------------------------
    // State Setters (Called on GL thread via GLSurfaceView.queueEvent)
    // -------------------------------------------------------------------------

    public void setOasisState(long cycleDhikr, String mode, boolean flowState, float vitality, float rainVisualScale, boolean isWilted) {
        float cont = computeContinuousStageProgress(cycleDhikr);
        int stageIdx = Math.max(1, Math.min(MAX_STAGE, (int) Math.floor(cont) + 1));
        if (isWilted && stageIdx >= 4) {
            this.desiredStage = (stageIdx <= 150) ? -1 : (stageIdx <= 320 ? -2 : -3);
        } else {
            this.desiredStage = stageIdx;
        }
        this.targetSubProgress = (stageIdx >= MAX_STAGE) ? 1.0f : (cont - (float) Math.floor(cont));
        this.rainScale = Math.max(0.35f, Math.min(1.6f, rainVisualScale));
        this.skyMode = (mode != null && !mode.isEmpty()) ? mode : "auto";
        this.isFlowState = flowState;
        this.targetVitality = Math.max(0.15f, Math.min(1.0f, vitality));
    }

    public void setParallax(float px, float py) {
        this.targetParallaxX = Math.max(-1f, Math.min(1f, px));
        this.targetParallaxY = Math.max(-1f, Math.min(1f, py));
    }

    public void triggerTap(float normalizedX, float normalizedY, int effectType) {
        this.dhikrEffectType = (float) Math.max(0, Math.min(3, effectType));
        this.tapX = Math.max(0.05f, Math.min(0.95f, normalizedX));
        this.tapY = Math.max(0.05f, Math.min(0.95f, normalizedY));
        this.tapElapsed = 0f;
        this.tapImpulse = Math.min(1.0f, this.tapImpulse + 0.68f);
        this.tapZoomPulse = Math.min(0.018f, this.tapZoomPulse + 0.008f);
        this.currentRainIntensity = Math.min(1.0f, this.currentRainIntensity + 0.14f);
    }

    public void triggerCelebrationWave() {
        this.reviveWaveProgress = 0.002f;
        this.tapImpulse = 1.0f;
    }

    public void requestFrameCapture(FrameCaptureCallback callback) {
        pendingCapture.set(callback);
    }

    // -------------------------------------------------------------------------
    // GLSurfaceView.Renderer Lifecycle
    // -------------------------------------------------------------------------

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.02f, 0.07f, 0.06f, 1.0f);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        programId = buildProgram(ShaderSources.VERTEX_SHADER, ShaderSources.FRAGMENT_SHADER);
        if (programId == 0) {
            Log.e(TAG, "Main cinema shader failed; switching to safe fallback shader.");
            programId = buildProgram(ShaderSources.VERTEX_SHADER, ShaderSources.FALLBACK_FRAGMENT_SHADER);
            if (programId == 0) return;
        }

        aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition");
        aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord");

        uTexStageALoc = GLES20.glGetUniformLocation(programId, "uTexStageA");
        uTexStageBLoc = GLES20.glGetUniformLocation(programId, "uTexStageB");
        uMaskStageALoc = GLES20.glGetUniformLocation(programId, "uMaskStageA");
        uMaskStageBLoc = GLES20.glGetUniformLocation(programId, "uMaskStageB");

        uStageBlendLoc = GLES20.glGetUniformLocation(programId, "uStageBlend");
        uTimeLoc = GLES20.glGetUniformLocation(programId, "uTime");
        uResolutionLoc = GLES20.glGetUniformLocation(programId, "uResolution");
        uTimeOfDayLoc = GLES20.glGetUniformLocation(programId, "uTimeOfDay");
        uParallaxLoc = GLES20.glGetUniformLocation(programId, "uParallax");
        uRainIntensityLoc = GLES20.glGetUniformLocation(programId, "uRainIntensity");
        uTapImpulseLoc = GLES20.glGetUniformLocation(programId, "uTapImpulse");
        uTapPosLoc = GLES20.glGetUniformLocation(programId, "uTapPos");
        uTapTimeLoc = GLES20.glGetUniformLocation(programId, "uTapTime");
        uVitalityLoc = GLES20.glGetUniformLocation(programId, "uVitality");
        uReviveWaveLoc = GLES20.glGetUniformLocation(programId, "uReviveWave");
        uMicroZoomLoc = GLES20.glGetUniformLocation(programId, "uMicroZoom");
        uDhikrEffectTypeLoc = GLES20.glGetUniformLocation(programId, "uDhikrEffectType");
        uRainScaleLoc = GLES20.glGetUniformLocation(programId, "uRainScale");
        uStageSubProgressLoc = GLES20.glGetUniformLocation(programId, "uStageSubProgress");
        uFridayBoostLoc = GLES20.glGetUniformLocation(programId, "uFridayBoost");

        // Allocate 4 textures with safe 1x1 fallback pixels until async baking finishes
        GLES20.glGenTextures(4, textures, 0);
        for (int i = 0; i < 4; i++) {
            initTextureParams(textures[i]);
            uploadFallbackPixel(textures[i], i < 2);
        }

        loadedStageA = 0;
        loadedStageB = 0;
        requestedStageA = 0;
        requestedStageB = 0;
        lastFrameNanos = 0L;

        ensureActiveStagesLoaded();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        viewWidth = Math.max(1, width);
        viewHeight = Math.max(1, height);
        GLES20.glViewport(0, 0, viewWidth, viewHeight);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (programId == 0) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            return;
        }

        // 1. Delta time & physics updates
        long now = System.nanoTime();
        float dt = (lastFrameNanos == 0L) ? 0.016f : (now - lastFrameNanos) / 1_000_000_000.0f;
        lastFrameNanos = now;
        dt = Math.max(0.001f, Math.min(0.05f, dt));

        elapsedTime += dt;
        if (elapsedTime > 3600f) {
            elapsedTime -= 3600f; // Keep highp float precision crisp indefinitely
        }

        // Stage-lock + Organic Light-Wave Evolution (zero ghost transparency)
        currentSubProgress += (targetSubProgress - currentSubProgress) * Math.min(1f, dt * 3.5f);
        updateStageTransitions(dt);
        processPendingTextureUploads();

        // Smooth 24-hour astronomical clock
        float targetHour = resolveTimeOfDay(skyMode);
        if (!timeOfDayInitialized) {
            currentTimeOfDay = targetHour;
            timeOfDayInitialized = true;
        } else {
            float diff = targetHour - currentTimeOfDay;
            if (diff > 12f) diff -= 24f;
            if (diff < -12f) diff += 24f;
            currentTimeOfDay = (currentTimeOfDay + diff * Math.min(1f, dt * 3.0f) + 24f) % 24f;
        }

        // Smooth gyroscope + touch parallax
        currentParallaxX += (targetParallaxX - currentParallaxX) * Math.min(1f, dt * 6.5f);
        currentParallaxY += (targetParallaxY - currentParallaxY) * Math.min(1f, dt * 6.5f);

        // Rain intensity & tap decay
        float desiredRain = isFlowState ? 0.95f : 0.04f;
        currentRainIntensity += (desiredRain - currentRainIntensity) * Math.min(1f, dt * (isFlowState ? 1.8f : 0.65f));
        tapImpulse *= (float) Math.exp(-dt * 2.4f);
        tapZoomPulse *= (float) Math.exp(-dt * 3.8f);
        if (tapElapsed < 10f) {
            tapElapsed += dt;
        }

        // Smooth vitality & revival light wave
        currentVitality += (targetVitality - currentVitality) * Math.min(1f, dt * 2.4f);
        if (reviveWaveProgress > 0f) {
            reviveWaveProgress += dt * 0.55f;
            if (reviveWaveProgress >= 1.0f) {
                reviveWaveProgress = 0f;
            }
        }

        float breathingZoom = 0.012f + 0.008f * (float) Math.sin(elapsedTime * 0.42f) + tapZoomPulse + currentSubProgress * 0.014f;
        float stageBlend = (transitioningToStage != 0 && loadedStageB == transitioningToStage) ? stageTransitionT : 0f;

        // 2. Bind shader, textures, and uniforms
        GLES20.glUseProgram(programId);

        bindTexture(GLES20.GL_TEXTURE0, textures[0], uTexStageALoc, 0);
        bindTexture(GLES20.GL_TEXTURE1, textures[1], uTexStageBLoc, 1);
        bindTexture(GLES20.GL_TEXTURE2, textures[2], uMaskStageALoc, 2);
        bindTexture(GLES20.GL_TEXTURE3, textures[3], uMaskStageBLoc, 3);

        GLES20.glUniform1f(uStageBlendLoc, stageBlend);
        GLES20.glUniform1f(uTimeLoc, elapsedTime);
        GLES20.glUniform2f(uResolutionLoc, (float) viewWidth, (float) viewHeight);
        GLES20.glUniform1f(uTimeOfDayLoc, currentTimeOfDay);
        GLES20.glUniform2f(uParallaxLoc, currentParallaxX, currentParallaxY);
        GLES20.glUniform1f(uRainIntensityLoc, currentRainIntensity);
        GLES20.glUniform1f(uTapImpulseLoc, tapImpulse);
        GLES20.glUniform2f(uTapPosLoc, tapX, tapY);
        GLES20.glUniform1f(uTapTimeLoc, tapElapsed);
        GLES20.glUniform1f(uVitalityLoc, currentVitality);
        GLES20.glUniform1f(uReviveWaveLoc, reviveWaveProgress);
        GLES20.glUniform1f(uMicroZoomLoc, breathingZoom);
        GLES20.glUniform1f(uDhikrEffectTypeLoc, dhikrEffectType);
        GLES20.glUniform1f(uRainScaleLoc, rainScale);
        GLES20.glUniform1f(uStageSubProgressLoc, currentSubProgress);
        float fridayBoost = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) ? 1.0f : 0.0f;
        GLES20.glUniform1f(uFridayBoostLoc, fridayBoost);

        // 3. Draw full-screen quad
        quadBuffer.position(0);
        GLES20.glEnableVertexAttribArray(aPositionLoc);
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer);

        quadBuffer.position(2);
        GLES20.glEnableVertexAttribArray(aTexCoordLoc);
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

        // Thermal-safe adaptive frame pacer: 30fps while actively tapping/raining, ~18fps when serene/idle (prevents overheating)
        try {
            long frameMs = (System.nanoTime() - now) / 1_000_000L;
            long targetMs = (tapElapsed < 5.0f || isFlowState || reviveWaveProgress > 0.001f) ? 33L : 55L;
            long sleepMs = targetMs - frameMs;
            if (sleepMs > 2L) {
                Thread.sleep(sleepMs);
            }
        } catch (InterruptedException ignored) {}

        GLES20.glDisableVertexAttribArray(aPositionLoc);
        GLES20.glDisableVertexAttribArray(aTexCoordLoc);

        // 4. Optional Live Frame Capture for 9:16 Story Card
        FrameCaptureCallback captureCb = pendingCapture.getAndSet(null);
        if (captureCb != null) {
            captureCurrentFramebuffer(captureCb);
        }
    }

    // -------------------------------------------------------------------------
    // Stage Baking & GPU Upload
    // -------------------------------------------------------------------------

    private void ensureActiveStagesLoaded() {
        activeStage = desiredStage;
        transitioningToStage = 0;
        stageTransitionT = 0f;
        requestSlotA(activeStage);
        int preloadNext = (activeStage > 0) ? Math.min(MAX_STAGE, activeStage + 1) : 1;
        requestSlotB(preloadNext);
    }

    private void updateStageTransitions(float dt) {
        if (loadedStageA == 0) {
            activeStage = desiredStage;
            requestSlotA(activeStage);
            return;
        }
        // Start organic growth wave when desiredStage changes
        if (transitioningToStage == 0 && desiredStage != activeStage) {
            transitioningToStage = desiredStage;
            stageTransitionT = 0f;
            if (loadedStageB != transitioningToStage) {
                requestSlotB(transitioningToStage);
            }
        }
        // Advance organic reveal once target stage is uploaded to GPU
        if (transitioningToStage != 0 && loadedStageB == transitioningToStage) {
            stageTransitionT += dt * 2.85f; // ~0.54s silky micro-frame organic growth
            if (stageTransitionT >= 1.0f) {
                // O(1) zero-glitch swap of texture slots A <-> B
                int tmpTex = textures[0]; textures[0] = textures[1]; textures[1] = tmpTex;
                int tmpMask = textures[2]; textures[2] = textures[3]; textures[3] = tmpMask;
                int prevA = loadedStageA;
                loadedStageA = loadedStageB;
                loadedStageB = prevA;
                requestedStageA = loadedStageA;
                requestedStageB = loadedStageB;

                activeStage = transitioningToStage;
                transitioningToStage = 0;
                stageTransitionT = 0f;

                // Silently preload next milestone into Slot B
                int nextPreload = (activeStage > 0) ? Math.min(MAX_STAGE, activeStage + 1) : 1;
                if (nextPreload != loadedStageB && nextPreload != activeStage) {
                    requestSlotB(nextPreload);
                }
            }
        }
    }

    private void requestSlotA(int stage) {
        if (stage == loadedStageA || stage == requestedStageA) return;
        requestedStageA = stage;
        bakeExecutor.execute(() -> {
            CinemaSceneBaker.BakedStage baked = CinemaSceneBaker.bakeStage(appContext, stage);
            CinemaSceneBaker.BakedStage prev = pendingUploadA.getAndSet(baked);
            if (prev != null) prev.recycleColor();
        });
    }

    private void requestSlotB(int stage) {
        if (stage == loadedStageB || stage == requestedStageB) return;
        requestedStageB = stage;
        bakeExecutor.execute(() -> {
            CinemaSceneBaker.BakedStage baked = CinemaSceneBaker.bakeStage(appContext, stage);
            CinemaSceneBaker.BakedStage prev = pendingUploadB.getAndSet(baked);
            if (prev != null) prev.recycleColor();
        });
    }

    private void processPendingTextureUploads() {
        CinemaSceneBaker.BakedStage a = pendingUploadA.getAndSet(null);
        if (a != null) {
            uploadStageToSlot(a, textures[0], textures[2]);
            loadedStageA = a.stage;
            a.recycleColor();
        }
        CinemaSceneBaker.BakedStage b = pendingUploadB.getAndSet(null);
        if (b != null) {
            uploadStageToSlot(b, textures[1], textures[3]);
            loadedStageB = b.stage;
            b.recycleColor();
        }
    }

    private void uploadStageToSlot(CinemaSceneBaker.BakedStage baked, int colorTexId, int maskTexId) {
        if (baked.colorPlate != null && !baked.colorPlate.isRecycled()) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTexId);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, baked.colorPlate, 0);
        }
        if (baked.maskRgba != null) {
            baked.maskRgba.position(0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexId);
            GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                    baked.maskWidth, baked.maskHeight, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, baked.maskRgba
            );
        }
    }

    // -------------------------------------------------------------------------
    // Live Framebuffer Capture (glReadPixels)
    // -------------------------------------------------------------------------

    private void captureCurrentFramebuffer(FrameCaptureCallback callback) {
        try {
            int w = viewWidth;
            int h = viewHeight;
            ByteBuffer pixelBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
            GLES20.glFinish();
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf);
            pixelBuf.rewind();

            int[] argb = new int[w * h];
            byte[] rowBytes = new byte[w * 4];
            for (int y = 0; y < h; y++) {
                pixelBuf.get(rowBytes);
                int flippedRow = (h - 1 - y) * w;
                for (int x = 0; x < w; x++) {
                    int r = rowBytes[x * 4] & 0xFF;
                    int g = rowBytes[x * 4 + 1] & 0xFF;
                    int b = rowBytes[x * 4 + 2] & 0xFF;
                    argb[flippedRow + x] = (0xFF << 24) | (r << 16) | (g << 8) | b;
                }
            }
            Bitmap captured = Bitmap.createBitmap(argb, w, h, Bitmap.Config.ARGB_8888);
            mainHandler.post(() -> callback.onFrameCaptured(captured));
        } catch (Throwable t) {
            Log.w(TAG, "Frame capture skipped: " + t.getMessage());
            mainHandler.post(() -> callback.onFrameCaptured(null));
        }
    }

    // -------------------------------------------------------------------------
    // Math & GL Helpers
    // -------------------------------------------------------------------------

    public static float computeContinuousStageProgress(long totalDhikr) {
        float c = (float) Math.max(0L, totalDhikr);
        float maxIdx = (float) (MAX_STAGE - 1); // 597.0
        if (c >= (float) TOTAL_CYCLE_DHIKR) return maxIdx;
        // Fast rewarding early sprout (0->100->500) completing full 30-day cycle (500/day) at 15,000
        if (c <= 100f) {
            return (c / 100f) * 64f; // Frames 1..65 in first 100 taps
        } else if (c <= 500f) {
            return 64f + ((c - 100f) / 400f) * 115f; // Frames 65..180 by Day 1 (500 taps)
        } else if (c <= 2500f) {
            return 179f + ((c - 500f) / 2000f) * 150f; // Frames 180..330 by 2,500 taps
        } else if (c <= 7500f) {
            return 329f + ((c - 2500f) / 5000f) * 145f; // Frames 330..475 by 7,500 taps
        } else if (c <= 15000f) {
            return 474f + ((c - 7500f) / 7500f) * 123f; // Frames 475..598 (Oasis complete at 15,000)
        } else if (c <= 35000f) {
            return 598f + ((c - 15000f) / 20000f) * 149f; // Chapter 2 Video 1: Foundations & Courtyard (599..748)
        } else if (c <= 60000f) {
            return 747f + ((c - 35000f) / 25000f) * 150f; // Chapter 2 Video 2: Arches, Walls & Minaret (749..898)
        } else if (c <= 85000f) {
            return 897f + ((c - 60000f) / 25000f) * 150f; // Chapter 2 Video 3: White Dome, Crescents & Gardens (899..1048)
        } else {
            return 1047f + ((c - 85000f) / 15000f) * (maxIdx - 1047f); // Chapter 2 Video 4: Grand Aerial Reveal (1049..1192 by 100,000)
        }
    }

    private static float resolveTimeOfDay(String mode) {
        if ("dawn".equals(mode)) return 4.85f;
        if ("sunrise".equals(mode)) return 6.15f;
        if ("day".equals(mode)) return 12.5f;
        if ("golden".equals(mode)) return 16.75f;
        if ("sunset".equals(mode)) return 18.05f;
        if ("night".equals(mode)) return 22.5f;
        Calendar cal = Calendar.getInstance();
        return cal.get(Calendar.HOUR_OF_DAY)
                + cal.get(Calendar.MINUTE) / 60.0f
                + cal.get(Calendar.SECOND) / 3600.0f;
    }

    private static void initTextureParams(int texId) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    private static void uploadFallbackPixel(int texId, boolean isColor) {
        ByteBuffer px = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder());
        if (isColor) {
            px.put((byte) 12).put((byte) 28).put((byte) 26).put((byte) 255);
        } else {
            px.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
        }
        px.position(0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px);
    }

    private static void bindTexture(int unit, int texId, int uniformLoc, int slot) {
        GLES20.glActiveTexture(unit);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
        GLES20.glUniform1i(uniformLoc, slot);
    }

    private static int buildProgram(String vertexSrc, String fragmentSrc) {
        int vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc);
        if (vs == 0) return 0;
        int fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc);
        if (fs == 0) {
            GLES20.glDeleteShader(vs);
            return 0;
        }
        int prog = GLES20.glCreateProgram();
        GLES20.glAttachShader(prog, vs);
        GLES20.glAttachShader(prog, fs);
        GLES20.glLinkProgram(prog);
        int[] linked = new int[1];
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) {
            Log.e(TAG, "Program link error: " + GLES20.glGetProgramInfoLog(prog));
            GLES20.glDeleteProgram(prog);
            prog = 0;
        }
        GLES20.glDeleteShader(vs);
        GLES20.glDeleteShader(fs);
        return prog;
    }

    private static int compileShader(int type, String src) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, src);
        GLES20.glCompileShader(shader);
        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile error: " + GLES20.glGetShaderInfoLog(shader));
            GLES20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }
}
