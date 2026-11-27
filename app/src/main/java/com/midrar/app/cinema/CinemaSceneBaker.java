package com.midrar.app.cinema;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

/**
 * CinemaSceneBaker - Dual-mode 9:16 Scene Plate & Material Mask Generator.
 *
 * 1. Photorealistic Asset Drop-in Support:
 *    Automatically loads ultra-HD 9:16 plates from:
 *      app/src/main/assets/cinema/stage_1.webp .. stage_7.webp (also .png / .jpg)
 *    and optional matching material masks:
 *      app/src/main/assets/cinema/stage_1_mask.png .. stage_7_mask.png
 *
 * 2. High-Craft Built-in Multi-Layer Texture Synthesizer (Zero External Files Needed):
 *    Dynamically bakes rich 1080x1920 desert-to-lush-oasis plates alongside exact
 *    540x960 raw RGBA material masks (uploaded via glTexImage2D to avoid premultiplied
 *    alpha corruption across the 4 independent shader channels).
 */
public final class CinemaSceneBaker {

    public static final int PLATE_WIDTH = 1080;
    public static final int PLATE_HEIGHT = 1920;
    public static final int MASK_WIDTH = 540;
    public static final int MASK_HEIGHT = 960;

    private static final String[] SUPPORTED_EXTS = {".webp", ".png", ".jpg"};

    public static final class BakedStage {
        public final int stage;
        public final Bitmap colorPlate;
        public final ByteBuffer maskRgba;
        public final int maskWidth;
        public final int maskHeight;

        public BakedStage(int stage, Bitmap colorPlate, ByteBuffer maskRgba, int maskWidth, int maskHeight) {
            this.stage = stage;
            this.colorPlate = colorPlate;
            this.maskRgba = maskRgba;
            this.maskWidth = maskWidth;
            this.maskHeight = maskHeight;
        }

        public void recycleColor() {
            if (colorPlate != null && !colorPlate.isRecycled()) {
                colorPlate.recycle();
            }
        }
    }

    private CinemaSceneBaker() {}

    /**
     * Bakes or loads a stage (1..7). Safe to call on a background thread.
     */
    public static BakedStage bakeStage(Context context, int stage) {
        int clampedStage = (stage < 0) ? Math.max(-3, stage) : Math.max(1, Math.min(CinemaRenderer.MAX_STAGE, stage));

        // 1. Attempt Photorealistic Asset Drop-in from assets/cinema/
        Bitmap externalPlate = tryLoadExternalPlate(context, clampedStage);
        if (externalPlate != null) {
            ByteBuffer externalMask = tryLoadExternalMask(context, clampedStage);
            if (externalMask == null) {
                externalMask = synthesizeHeuristicMask(externalPlate);
            }
            return new BakedStage(clampedStage, externalPlate, externalMask, MASK_WIDTH, MASK_HEIGHT);
        }

        // 2. Built-in High-Craft Multi-Layer Texture Synthesizer
        return synthesizeProceduralStage(Math.max(1, Math.min(7, clampedStage)));
    }

    private static Bitmap tryLoadExternalPlate(Context context, int stage) {
        if (context == null) return null;
        AssetManager assets = context.getAssets();
        for (String ext : SUPPORTED_EXTS) {
            String path = (stage < 0) ? ("cinema/wilted_" + (-stage) + ext) : ("cinema/stage_" + stage + ext);
            try (InputStream is = assets.open(path)) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap decoded = BitmapFactory.decodeStream(is, null, opts);
                if (decoded != null) {
                    if (decoded.getWidth() > PLATE_WIDTH || decoded.getHeight() > PLATE_HEIGHT) {
                        Bitmap scaled = Bitmap.createScaledBitmap(decoded, PLATE_WIDTH, PLATE_HEIGHT, true);
                        decoded.recycle();
                        return scaled;
                    }
                    return decoded;
                }
            } catch (Exception ignored) {
                // Asset not present, try next extension or fall back to synthesizer
            }
        }
        return null;
    }

    private static ByteBuffer tryLoadExternalMask(Context context, int stage) {
        if (context == null) return null;
        AssetManager assets = context.getAssets();
        for (String ext : SUPPORTED_EXTS) {
            String path = "cinema/stage_" + stage + "_mask" + ext;
            try (InputStream is = assets.open(path)) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                opts.inPremultiplied = false;
                Bitmap decoded = BitmapFactory.decodeStream(is, null, opts);
                if (decoded != null) {
                    Bitmap scaled = (decoded.getWidth() == MASK_WIDTH && decoded.getHeight() == MASK_HEIGHT)
                            ? decoded
                            : Bitmap.createScaledBitmap(decoded, MASK_WIDTH, MASK_HEIGHT, true);
                    if (scaled != decoded) decoded.recycle();
                    ByteBuffer buf = bitmapToRawRgba(scaled);
                    scaled.recycle();
                    return buf;
                }
            } catch (Exception ignored) {
                // Optional mask not present
            }
        }
        return null;
    }

    /**
     * Generates a smart heuristic material mask (R=depth, G=foliage, B=water, A=lanterns)
     * when a user drops in custom photorealistic stage_N.webp images without a separate mask.
     */
    private static ByteBuffer synthesizeHeuristicMask(Bitmap plate) {
        Bitmap small = Bitmap.createScaledBitmap(plate, MASK_WIDTH, MASK_HEIGHT, true);
        int count = MASK_WIDTH * MASK_HEIGHT;
        int[] pixels = new int[count];
        small.getPixels(pixels, 0, MASK_WIDTH, 0, 0, MASK_WIDTH, MASK_HEIGHT);
        small.recycle();

        ByteBuffer buf = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder());
        for (int y = 0; y < MASK_HEIGHT; y++) {
            float yn = y / (float) MASK_HEIGHT;
            for (int x = 0; x < MASK_WIDTH; x++) {
                int c = pixels[y * MASK_WIDTH + x];
                int r = (c >> 16) & 0xFF;
                int g = (c >> 8) & 0xFF;
                int b = c & 0xFF;

                // Depth / sky heuristic (includes pastel blue sky AND soft white clouds above curved horizon)
                int depth;
                boolean isGreenCanopy = (g > r + 6 && g > b + 4);
                boolean isWarmTreeOrFruit = (r > b + 28 && r < 228 && g < 210);
                boolean isAboveHorizon = (yn < 0.495f);
                if (isAboveHorizon && !isGreenCanopy && !isWarmTreeOrFruit && (r + g + b) > 540) {
                    depth = 0;
                } else {
                    float d = Math.max(0.18f, Math.min(1f, (yn - 0.28f) / 0.72f));
                    depth = (int) (d * 255f);
                }

                // Foliage heuristic (green dominant below upper sky)
                int foliage = 0;
                if (yn > 0.16f && g > r + 5 && g > b + 4) {
                    foliage = Math.min(255, (g - Math.max(r, b)) * 4);
                }

                // Water heuristic (blue/teal in lower-mid oasis basin)
                int water = 0;
                if (yn > 0.52f && yn < 0.96f && b > r + 15 && g > r + 10) {
                    water = Math.min(255, (b - r) * 4);
                }

                // Warm lantern glow heuristic
                int emissive = 0;
                if (yn > 0.42f && yn < 0.86f && r > 225 && g > 155 && b < 110) {
                    emissive = 240;
                }

                buf.put((byte) depth);
                buf.put((byte) foliage);
                buf.put((byte) water);
                buf.put((byte) emissive);
            }
        }
        buf.position(0);
        return buf;
    }

    private static ByteBuffer bitmapToRawRgba(Bitmap bmp) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        for (int c : px) {
            buf.put((byte) ((c >> 16) & 0xFF));
            buf.put((byte) ((c >> 8) & 0xFF));
            buf.put((byte) (c & 0xFF));
            buf.put((byte) ((c >>> 24) & 0xFF));
        }
        buf.position(0);
        return buf;
    }

    // =========================================================================
    // BUILT-IN MULTI-LAYER PAINTERLY-PHOTOREALISTIC SYNTHESIZER (1080x1920)
    // =========================================================================

    private static BakedStage synthesizeProceduralStage(int stage) {
        Bitmap plate = Bitmap.createBitmap(PLATE_WIDTH, PLATE_HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(plate);

        // 4 independent single-channel mask bitmaps (drawn opaque into red channel to avoid alpha premultiply loss)
        Bitmap depthBmp = Bitmap.createBitmap(MASK_WIDTH, MASK_HEIGHT, Bitmap.Config.ARGB_8888);
        Bitmap foliageBmp = Bitmap.createBitmap(MASK_WIDTH, MASK_HEIGHT, Bitmap.Config.ARGB_8888);
        Bitmap waterBmp = Bitmap.createBitmap(MASK_WIDTH, MASK_HEIGHT, Bitmap.Config.ARGB_8888);
        Bitmap emissiveBmp = Bitmap.createBitmap(MASK_WIDTH, MASK_HEIGHT, Bitmap.Config.ARGB_8888);

        Canvas cDepth = new Canvas(depthBmp);
        Canvas cFoliage = new Canvas(foliageBmp);
        Canvas cWater = new Canvas(waterBmp);
        Canvas cEmissive = new Canvas(emissiveBmp);

        cDepth.drawColor(Color.BLACK);
        cFoliage.drawColor(Color.BLACK);
        cWater.drawColor(Color.BLACK);
        cEmissive.drawColor(Color.BLACK);

        // Scale mask canvases to match PLATE_WIDTH x PLATE_HEIGHT coordinate space!
        float sx = MASK_WIDTH / (float) PLATE_WIDTH;
        float sy = MASK_HEIGHT / (float) PLATE_HEIGHT;
        cDepth.scale(sx, sy);
        cFoliage.scale(sx, sy);
        cWater.scale(sx, sy);
        cEmissive.scale(sx, sy);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random rng = new Random(1337L + stage * 9973L);

        // 1. Neutral Sky Backdrop (dynamically replaced by GLSL 24h sky dome via depth=0)
        p.setShader(new LinearGradient(0, 0, 0, PLATE_HEIGHT * 0.56f,
                Color.rgb(92, 138, 178), Color.rgb(218, 198, 172), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, PLATE_WIDTH, PLATE_HEIGHT * 0.58f, p);
        p.setShader(null);

        // 2. Distant Layered Mountain Ridges (Depth = 0.25 -> 64)
        drawMountainRange(c, cDepth, p, mPaint, PLATE_HEIGHT * 0.48f, 120f,
                Color.rgb(122, 102, 108), Color.rgb(168, 134, 114), 56, 17L);
        drawMountainRange(c, cDepth, p, mPaint, PLATE_HEIGHT * 0.53f, 88f,
                Color.rgb(148, 112, 92), Color.rgb(186, 146, 108), 88, 43L);

        // 3. Sweeping Wind-Sculpted Desert Dunes (Depth = 0.45..0.68)
        float lushFactor = (stage - 1) / 6.0f; // 0.0 (desert) .. 1.0 (paradise)
        drawDesertDunes(c, cDepth, p, mPaint, lushFactor);

        // 4. Fertile Oasis Basin & Meadow Banks (Stages 2..7)
        if (stage >= 2) {
            drawFertileMeadow(c, cDepth, cFoliage, p, mPaint, stage, rng);
        } else {
            // Stage 1: Dormant seed mound in cracked desert basin
            drawSeedMound(c, cDepth, cEmissive, p, mPaint);
        }

        // 5. Reflective Oasis Spring Pond & Winding Stream (Stages 3..7)
        if (stage >= 3) {
            drawOasisWater(c, cDepth, cWater, p, mPaint, stage);
        }

        // 6. Palms, Sidr/Olive Shade Trees & Botanical Groves (Stages 2..7)
        if (stage == 2) {
            drawYoungSprout(c, cDepth, cFoliage, p, mPaint, PLATE_WIDTH * 0.50f, PLATE_HEIGHT * 0.72f);
        } else if (stage >= 3) {
            drawBotanicalSanctuary(c, cDepth, cFoliage, p, mPaint, stage, rng);
        }

        // 7. Wildflower Meadows & Foreground Grass Silhouettes (Stages 3..7)
        if (stage >= 3) {
            drawWildflowersAndGrass(c, cDepth, cFoliage, cEmissive, p, mPaint, stage, rng);
        }

        // 8. Warm Arabian Glass Lanterns (Stages 4..7)
        if (stage >= 4) {
            drawArabianLanterns(c, cDepth, cEmissive, p, mPaint, stage);
        }

        // Pack the 4 independent channels into raw RGBA ByteBuffer
        ByteBuffer packedMask = packMaskChannels(depthBmp, foliageBmp, waterBmp, emissiveBmp);
        depthBmp.recycle();
        foliageBmp.recycle();
        waterBmp.recycle();
        emissiveBmp.recycle();

        return new BakedStage(stage, plate, packedMask, MASK_WIDTH, MASK_HEIGHT);
    }

    private static void drawMountainRange(Canvas c, Canvas cDepth, Paint p, Paint mPaint,
                                          float baseY, float amp, int topCol, int botCol,
                                          int depthByte, long seed) {
        Path path = new Path();
        path.moveTo(0, PLATE_HEIGHT);
        path.lineTo(0, baseY);
        int steps = 28;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float x = t * PLATE_WIDTH;
            float ridge = (float) (Math.sin(t * 7.2 + seed) * 0.55
                    + Math.sin(t * 15.8 + seed * 2.1) * 0.28
                    + Math.cos(t * 27.0 + seed * 0.7) * 0.17);
            float y = baseY - Math.abs(ridge) * amp;
            path.lineTo(x, y);
        }
        path.lineTo(PLATE_WIDTH, PLATE_HEIGHT);
        path.close();

        p.setShader(new LinearGradient(0, baseY - amp, 0, baseY + 180f,
                topCol, botCol, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);

        mPaint.setColor(Color.rgb(depthByte, 0, 0));
        cDepth.drawPath(path, mPaint);
    }

    private static void drawDesertDunes(Canvas c, Canvas cDepth, Paint p, Paint mPaint, float lush) {
        // Mid dune layer
        Path dune1 = new Path();
        dune1.moveTo(0, PLATE_HEIGHT);
        dune1.lineTo(0, PLATE_HEIGHT * 0.57f);
        dune1.cubicTo(PLATE_WIDTH * 0.28f, PLATE_HEIGHT * 0.52f,
                PLATE_WIDTH * 0.62f, PLATE_HEIGHT * 0.61f,
                PLATE_WIDTH, PLATE_HEIGHT * 0.55f);
        dune1.lineTo(PLATE_WIDTH, PLATE_HEIGHT);
        dune1.close();

        int sandLight = blendColor(Color.rgb(226, 182, 128), Color.rgb(206, 174, 122), lush);
        int sandMid   = blendColor(Color.rgb(196, 144, 88), Color.rgb(168, 132, 82), lush);
        int sandDeep  = blendColor(Color.rgb(152, 102, 58), Color.rgb(112, 88, 56), lush);

        p.setShader(new LinearGradient(0, PLATE_HEIGHT * 0.52f, PLATE_WIDTH, PLATE_HEIGHT * 0.75f,
                sandLight, sandMid, Shader.TileMode.CLAMP));
        c.drawPath(dune1, p);
        p.setShader(null);
        mPaint.setColor(Color.rgb(128, 0, 0));
        cDepth.drawPath(dune1, mPaint);

        // Foreground dune basin
        Path dune2 = new Path();
        dune2.moveTo(0, PLATE_HEIGHT);
        dune2.lineTo(0, PLATE_HEIGHT * 0.64f);
        dune2.cubicTo(PLATE_WIDTH * 0.34f, PLATE_HEIGHT * 0.69f,
                PLATE_WIDTH * 0.70f, PLATE_HEIGHT * 0.61f,
                PLATE_WIDTH, PLATE_HEIGHT * 0.67f);
        dune2.lineTo(PLATE_WIDTH, PLATE_HEIGHT);
        dune2.close();

        p.setShader(new LinearGradient(0, PLATE_HEIGHT * 0.62f, 0, PLATE_HEIGHT,
                sandMid, sandDeep, Shader.TileMode.CLAMP));
        c.drawPath(dune2, p);
        p.setShader(null);
        mPaint.setColor(Color.rgb(185, 0, 0));
        cDepth.drawPath(dune2, mPaint);

        // Fine wind-sculpted sand ripple striations
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.0f);
        for (int i = 0; i < 36; i++) {
            float ry = PLATE_HEIGHT * (0.58f + i * 0.0115f);
            p.setColor(Color.argb(32, 255, 232, 195));
            Path ripple = new Path();
            ripple.moveTo(0, ry);
            ripple.quadTo(PLATE_WIDTH * 0.35f, ry + (float) Math.sin(i * 0.7) * 18f,
                    PLATE_WIDTH * 0.72f, ry - 10f);
            ripple.quadTo(PLATE_WIDTH * 0.88f, ry - 14f, PLATE_WIDTH, ry + 6f);
            c.drawPath(ripple, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawSeedMound(Canvas c, Canvas cDepth, Canvas cEmissive, Paint p, Paint mPaint) {
        float cx = PLATE_WIDTH * 0.50f;
        float cy = PLATE_HEIGHT * 0.73f;
        // Soft moist soil depression
        p.setShader(new RadialGradient(cx, cy, 170f,
                Color.rgb(92, 62, 38), Color.argb(0, 92, 62, 38), Shader.TileMode.CLAMP));
        c.drawOval(new RectF(cx - 170f, cy - 48f, cx + 170f, cy + 56f), p);
        p.setShader(null);

        // Glowing dormant seed
        p.setColor(Color.rgb(168, 134, 72));
        c.drawOval(new RectF(cx - 22f, cy - 14f, cx + 22f, cy + 12f), p);
        mPaint.setColor(Color.rgb(225, 0, 0));
        cDepth.drawCircle(cx, cy, 60f, mPaint);
        mPaint.setColor(Color.rgb(110, 0, 0));
        cEmissive.drawCircle(cx, cy, 24f, mPaint);
    }

    private static void drawFertileMeadow(Canvas c, Canvas cDepth, Canvas cFoliage,
                                          Paint p, Paint mPaint, int stage, Random rng) {
        float spread = 0.26f + (stage - 2) * 0.145f; // expands from center basin to full oasis
        float cx = PLATE_WIDTH * 0.50f;
        float cy = PLATE_HEIGHT * 0.76f;
        float rx = PLATE_WIDTH * Math.min(0.85f, spread);
        float ry = PLATE_HEIGHT * (0.11f + (stage - 2) * 0.032f);

        int lushTop = Color.rgb(66, 138, 72);
        int lushBot = Color.rgb(26, 72, 42);
        p.setShader(new RadialGradient(cx, cy - ry * 0.25f, rx,
                lushTop, lushBot, Shader.TileMode.CLAMP));
        c.drawOval(new RectF(cx - rx, cy - ry, cx + rx, cy + ry * 1.4f), p);
        p.setShader(null);

        // Soft moss/grass texture patches
        int patches = 18 + stage * 14;
        for (int i = 0; i < patches; i++) {
            float angle = rng.nextFloat() * (float) (Math.PI * 2.0);
            float dist = (float) Math.sqrt(rng.nextFloat());
            float px = cx + (float) Math.cos(angle) * rx * 0.85f * dist;
            float py = cy + (float) Math.sin(angle) * ry * 0.85f * dist;
            float rad = 26f + rng.nextFloat() * 58f;
            p.setColor(Color.argb(65, 84 + rng.nextInt(45), 148 + rng.nextInt(45), 68 + rng.nextInt(30)));
            c.drawOval(new RectF(px - rad, py - rad * 0.35f, px + rad, py + rad * 0.35f), p);
        }

        // Write into depth & subtle foliage wind mask for meadow edges
        mPaint.setColor(Color.rgb(210, 0, 0));
        cDepth.drawOval(new RectF(cx - rx * 0.92f, cy - ry * 0.85f, cx + rx * 0.92f, cy + ry * 1.3f), mPaint);
        mPaint.setColor(Color.rgb(85, 0, 0));
        cFoliage.drawOval(new RectF(cx - rx * 0.88f, cy - ry * 0.75f, cx + rx * 0.88f, cy + ry * 1.15f), mPaint);
    }

    private static void drawOasisWater(Canvas c, Canvas cDepth, Canvas cWater,
                                       Paint p, Paint mPaint, int stage) {
        float cx = PLATE_WIDTH * 0.52f;
        float cy = PLATE_HEIGHT * 0.77f;
        float rx = PLATE_WIDTH * (0.18f + (stage - 3) * 0.068f);
        float ry = PLATE_HEIGHT * (0.042f + (stage - 3) * 0.015f);

        Path pond = new Path();
        pond.moveTo(cx - rx, cy);
        pond.cubicTo(cx - rx * 0.7f, cy - ry * 1.25f, cx + rx * 0.45f, cy - ry * 1.15f, cx + rx, cy - ry * 0.1f);
        pond.cubicTo(cx + rx * 1.05f, cy + ry * 1.1f, cx - rx * 0.55f, cy + ry * 1.25f, cx - rx, cy);
        pond.close();

        // Winding spring stream feeding the pond (Stages 5..7)
        if (stage >= 5) {
            Path stream = new Path();
            stream.moveTo(cx - rx * 0.15f, cy - ry * 0.7f);
            stream.cubicTo(cx - 120f, cy - ry * 2.2f, cx + 110f, cy - ry * 3.1f, cx + 30f, PLATE_HEIGHT * 0.62f);
            stream.lineTo(cx + 70f, PLATE_HEIGHT * 0.62f);
            stream.cubicTo(cx + 150f, cy - ry * 3.0f, cx - 40f, cy - ry * 2.0f, cx + rx * 0.25f, cy - ry * 0.6f);
            stream.close();
            pond.addPath(stream);
        }

        // Shallow turquoise shoreline
        p.setShader(new RadialGradient(cx, cy, rx * 1.1f,
                Color.rgb(28, 126, 134), Color.rgb(14, 68, 86), Shader.TileMode.CLAMP));
        c.drawPath(pond, p);
        p.setShader(null);

        // Write pure water mask (B=255) & depth
        mPaint.setColor(Color.rgb(255, 0, 0));
        cWater.drawPath(pond, mPaint);
        mPaint.setColor(Color.rgb(205, 0, 0));
        cDepth.drawPath(pond, mPaint);
    }

    private static void drawYoungSprout(Canvas c, Canvas cDepth, Canvas cFoliage,
                                        Paint p, Paint mPaint, float x, float y) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(10f);
        p.setColor(Color.rgb(74, 152, 68));
        Path stem = new Path();
        stem.moveTo(x, y);
        stem.quadTo(x - 10f, y - 48f, x + 4f, y - 92f);
        c.drawPath(stem, p);
        p.setStyle(Paint.Style.FILL);

        // Two tender sunlit leaves
        p.setColor(Color.rgb(104, 194, 86));
        c.save();
        c.translate(x + 2f, y - 84f);
        c.rotate(-34f);
        c.drawOval(new RectF(-46f, -16f, 0f, 16f), p);
        c.rotate(68f);
        c.drawOval(new RectF(0f, -16f, 48f, 16f), p);
        c.restore();

        mPaint.setColor(Color.rgb(220, 0, 0));
        cDepth.drawCircle(x, y - 60f, 65f, mPaint);
        mPaint.setColor(Color.rgb(235, 0, 0));
        cFoliage.drawCircle(x, y - 82f, 58f, mPaint);
    }

    private static void drawBotanicalSanctuary(Canvas c, Canvas cDepth, Canvas cFoliage,
                                               Paint p, Paint mPaint, int stage, Random rng) {
        // Flanking Date Palms (grow taller & more numerous with stage)
        if (stage >= 3) {
            drawDatePalm(c, cDepth, cFoliage, p, mPaint,
                    PLATE_WIDTH * 0.22f, PLATE_HEIGHT * 0.72f, 260f + stage * 42f, -0.22f, rng);
        }
        if (stage >= 4) {
            drawDatePalm(c, cDepth, cFoliage, p, mPaint,
                    PLATE_WIDTH * 0.80f, PLATE_HEIGHT * 0.71f, 290f + stage * 45f, 0.24f, rng);
        }
        if (stage >= 6) {
            drawDatePalm(c, cDepth, cFoliage, p, mPaint,
                    PLATE_WIDTH * 0.11f, PLATE_HEIGHT * 0.76f, 340f + stage * 36f, -0.14f, rng);
            drawDatePalm(c, cDepth, cFoliage, p, mPaint,
                    PLATE_WIDTH * 0.90f, PLATE_HEIGHT * 0.75f, 330f + stage * 38f, 0.18f, rng);
        }

        // Majestic Central Sidr / Olive Tree
        float treeScale = 0.55f + (stage - 3) * 0.16f;
        drawHeroShadeTree(c, cDepth, cFoliage, p, mPaint,
                PLATE_WIDTH * 0.44f, PLATE_HEIGHT * 0.70f, treeScale, stage >= 6, rng);

        // Secondary grove tree on right bank (Stages 5..7)
        if (stage >= 5) {
            drawHeroShadeTree(c, cDepth, cFoliage, p, mPaint,
                    PLATE_WIDTH * 0.72f, PLATE_HEIGHT * 0.69f, treeScale * 0.72f, stage >= 6, rng);
        }
    }

    private static void drawDatePalm(Canvas c, Canvas cDepth, Canvas cFoliage,
                                     Paint p, Paint mPaint, float baseX, float baseY,
                                     float height, float lean, Random rng) {
        float topX = baseX + lean * height;
        float topY = baseY - height;
        float ctrlX = baseX + lean * height * 0.32f;
        float ctrlY = baseY - height * 0.55f;

        // Segmented textured palm trunk
        int segs = 18;
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float x0 = quadBez(baseX, ctrlX, topX, t0);
            float y0 = quadBez(baseY, ctrlY, topY, t0);
            float x1 = quadBez(baseX, ctrlX, topX, t1);
            float y1 = quadBez(baseY, ctrlY, topY, t1);
            float w = (28f - t0 * 14f);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(w);
            p.setColor(i % 2 == 0 ? Color.rgb(104, 72, 46) : Color.rgb(86, 58, 36));
            c.drawLine(x0, y0, x1, y1, p);

            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(w + 6f);
            mPaint.setColor(Color.rgb(218, 0, 0));
            cDepth.drawLine(x0, y0, x1, y1, mPaint);
        }
        p.setStyle(Paint.Style.FILL);
        mPaint.setStyle(Paint.Style.FILL);

        // Multi-tone arched palm fronds
        int fronds = 11;
        for (int i = 0; i < fronds; i++) {
            double ang = -Math.PI * 0.92 + (i / (double) (fronds - 1)) * Math.PI * 1.15;
            float len = height * (0.36f + rng.nextFloat() * 0.14f);
            float endX = topX + (float) Math.cos(ang) * len;
            float endY = topY + (float) Math.sin(ang) * len * 0.72f + len * 0.28f;
            float midX = (topX + endX) * 0.5f;
            float midY = Math.min(topY, endY) - len * 0.24f;

            Path frond = new Path();
            frond.moveTo(topX, topY);
            frond.quadTo(midX, midY - 18f, endX, endY);
            frond.quadTo(midX, midY + 14f, topX, topY);
            frond.close();

            int tone = (i % 3 == 0) ? Color.rgb(34, 102, 54)
                    : (i % 3 == 1 ? Color.rgb(58, 138, 66) : Color.rgb(92, 168, 78));
            p.setColor(tone);
            c.drawPath(frond, p);

            mPaint.setColor(Color.rgb(225, 0, 0));
            cDepth.drawPath(frond, mPaint);
            mPaint.setColor(Color.rgb(255, 0, 0));
            cFoliage.drawPath(frond, mPaint);
        }
    }

    private static void drawHeroShadeTree(Canvas c, Canvas cDepth, Canvas cFoliage,
                                          Paint p, Paint mPaint, float baseX, float baseY,
                                          float scale, boolean withFruit, Random rng) {
        float trunkH = 260f * scale;
        float topX = baseX - 12f * scale;
        float topY = baseY - trunkH;

        // Grounded trunk & roots
        Path trunk = new Path();
        trunk.moveTo(baseX - 38f * scale, baseY + 16f);
        trunk.quadTo(baseX - 18f * scale, baseY - trunkH * 0.45f, topX - 16f * scale, topY);
        trunk.lineTo(topX + 16f * scale, topY);
        trunk.quadTo(baseX + 18f * scale, baseY - trunkH * 0.45f, baseX + 42f * scale, baseY + 16f);
        trunk.close();

        p.setShader(new LinearGradient(baseX - 40f * scale, baseY, baseX + 40f * scale, topY,
                Color.rgb(66, 44, 28), Color.rgb(112, 78, 48), Shader.TileMode.CLAMP));
        c.drawPath(trunk, p);
        p.setShader(null);
        mPaint.setColor(Color.rgb(222, 0, 0));
        cDepth.drawPath(trunk, mPaint);

        // Layered volumetric foliage clusters (shadow -> mid -> sunlit crown)
        int clusters = 24;
        for (int i = 0; i < clusters; i++) {
            float angle = rng.nextFloat() * (float) (Math.PI * 2.0);
            float dist = (float) Math.sqrt(rng.nextFloat());
            float cx = topX + (float) Math.cos(angle) * 190f * scale * dist;
            float cy = topY - 35f * scale + (float) Math.sin(angle) * 115f * scale * dist;
            float r = (52f + rng.nextFloat() * 48f) * scale;

            int col;
            if (cy > topY - 10f * scale) {
                col = Color.rgb(22, 76, 44);   // deep shaded under-canopy
            } else if (cy > topY - 80f * scale) {
                col = Color.rgb(44, 122, 62);  // rich emerald mid-foliage
            } else {
                col = Color.rgb(92, 166, 82);  // sunlit upper leaves
            }
            p.setColor(col);
            c.drawCircle(cx, cy, r, p);

            mPaint.setColor(Color.rgb(230, 0, 0));
            cDepth.drawCircle(cx, cy, r, mPaint);
            mPaint.setColor(Color.rgb(245, 0, 0));
            cFoliage.drawCircle(cx, cy, r, mPaint);

            if (withFruit && i % 4 == 0) {
                p.setColor(Color.rgb(245, 188, 66));
                c.drawCircle(cx + r * 0.3f, cy + r * 0.25f, 8f * scale, p);
            }
        }
    }

    private static void drawWildflowersAndGrass(Canvas c, Canvas cDepth, Canvas cFoliage, Canvas cEmissive,
                                                Paint p, Paint mPaint, int stage, Random rng) {
        int blades = 75 + stage * 28;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < blades; i++) {
            float bx = rng.nextFloat() * PLATE_WIDTH;
            float by = PLATE_HEIGHT * (0.76f + rng.nextFloat() * 0.23f);
            float h = 28f + rng.nextFloat() * 68f;
            float lean = (rng.nextFloat() - 0.5f) * 34f;

            p.setStrokeWidth(3.5f + rng.nextFloat() * 2.5f);
            p.setColor(Color.rgb(36 + rng.nextInt(45), 112 + rng.nextInt(65), 48 + rng.nextInt(30)));
            Path blade = new Path();
            blade.moveTo(bx, by);
            blade.quadTo(bx + lean * 0.4f, by - h * 0.55f, bx + lean, by - h);
            c.drawPath(blade, p);

            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(10f);
            mPaint.setColor(Color.rgb(245, 0, 0));
            cDepth.drawPath(blade, mPaint);
            mPaint.setColor(Color.rgb(255, 0, 0));
            cFoliage.drawPath(blade, mPaint);

            // Wildflower blossoms (Stages 4..7)
            if (stage >= 4 && i % 5 == 0) {
                p.setStyle(Paint.Style.FILL);
                int fCol = (i % 3 == 0) ? Color.rgb(252, 211, 77)
                        : (i % 3 == 1 ? Color.rgb(249, 168, 212) : Color.rgb(255, 251, 235));
                p.setColor(fCol);
                c.drawCircle(bx + lean, by - h, 6.5f + rng.nextFloat() * 4.5f, p);
                mPaint.setStyle(Paint.Style.FILL);
                mPaint.setColor(Color.rgb(115, 0, 0));
                cEmissive.drawCircle(bx + lean, by - h, 9f, mPaint);
                p.setStyle(Paint.Style.STROKE);
            }
        }
        p.setStyle(Paint.Style.FILL);
        mPaint.setStyle(Paint.Style.FILL);
    }

    private static void drawArabianLanterns(Canvas c, Canvas cDepth, Canvas cEmissive,
                                            Paint p, Paint mPaint, int stage) {
        float[][] positions = {
                {0.29f, 0.72f},
                {0.71f, 0.71f},
                {0.42f, 0.62f},
                {0.58f, 0.67f},
                {0.17f, 0.79f},
                {0.84f, 0.78f}
        };
        int count = Math.min(positions.length, (stage - 3) * 2);
        for (int i = 0; i < count; i++) {
            float lx = PLATE_WIDTH * positions[i][0];
            float ly = PLATE_HEIGHT * positions[i][1];

            // Warm soft ambient halo baked into plate
            p.setShader(new RadialGradient(lx, ly, 58f,
                    Color.argb(115, 255, 196, 86), Color.argb(0, 255, 160, 40), Shader.TileMode.CLAMP));
            c.drawCircle(lx, ly, 58f, p);
            p.setShader(null);

            // Brass lantern body
            p.setColor(Color.rgb(148, 102, 42));
            c.drawRoundRect(new RectF(lx - 11f, ly - 18f, lx + 11f, ly + 18f), 6f, 6f, p);
            // Warm glowing glass core
            p.setColor(Color.rgb(255, 232, 164));
            c.drawOval(new RectF(lx - 7f, ly - 11f, lx + 7f, ly + 11f), p);

            mPaint.setColor(Color.rgb(235, 0, 0));
            cDepth.drawCircle(lx, ly, 24f, mPaint);
            // High emissive channel (A = 255) ignites automatically at Dusk/Night in GLSL
            mPaint.setShader(new RadialGradient(lx, ly, 46f,
                    Color.rgb(255, 0, 0), Color.rgb(0, 0, 0), Shader.TileMode.CLAMP));
            cEmissive.drawCircle(lx, ly, 46f, mPaint);
            mPaint.setShader(null);
        }
    }

    private static ByteBuffer packMaskChannels(Bitmap depthBmp, Bitmap foliageBmp,
                                               Bitmap waterBmp, Bitmap emissiveBmp) {
        int count = MASK_WIDTH * MASK_HEIGHT;
        int[] dPx = new int[count];
        int[] fPx = new int[count];
        int[] wPx = new int[count];
        int[] ePx = new int[count];
        depthBmp.getPixels(dPx, 0, MASK_WIDTH, 0, 0, MASK_WIDTH, MASK_HEIGHT);
        foliageBmp.getPixels(fPx, 0, MASK_WIDTH, 0, 0, MASK_WIDTH, MASK_HEIGHT);
        waterBmp.getPixels(wPx, 0, MASK_WIDTH, 0, 0, MASK_WIDTH, MASK_HEIGHT);
        emissiveBmp.getPixels(ePx, 0, MASK_WIDTH, 0, 0, MASK_WIDTH, MASK_HEIGHT);

        ByteBuffer buf = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder());
        for (int i = 0; i < count; i++) {
            buf.put((byte) ((dPx[i] >> 16) & 0xFF));
            buf.put((byte) ((fPx[i] >> 16) & 0xFF));
            buf.put((byte) ((wPx[i] >> 16) & 0xFF));
            buf.put((byte) ((ePx[i] >> 16) & 0xFF));
        }
        buf.position(0);
        return buf;
    }

    private static float quadBez(float p0, float p1, float p2, float t) {
        float u = 1.0f - t;
        return u * u * p0 + 2.0f * u * t * p1 + t * t * p2;
    }

    private static int blendColor(int c1, int c2, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int r = (int) (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * clamped);
        int g = (int) (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * clamped);
        int b = (int) (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * clamped);
        return Color.rgb(r, g, b);
    }
}
