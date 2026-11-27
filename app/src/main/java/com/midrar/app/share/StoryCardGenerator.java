package com.midrar.app.share;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import com.midrar.app.data.AppState;
import java.io.File;
import java.io.FileOutputStream;

public class StoryCardGenerator {

    // Backwards-compatible overload (uses fallback gradient if no live OpenGL frame is supplied)
    public static void generateAndShareStory(Context context, AppState state) {
        generateAndShareStory(context, state, null);
    }

    // Generates a crisp 1080x1920 (9:16) Story Image using the live OpenGL ES Oasis frame
    public static void generateAndShareStory(Context context, AppState state, @Nullable Bitmap liveOasisFrame) {
        int width = 1080;
        int height = 1920;

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 1. Live OpenGL ES Cinema Frame Background (or fallback gradient)
        if (liveOasisFrame != null && !liveOasisFrame.isRecycled()) {
            Rect src = new Rect(0, 0, liveOasisFrame.getWidth(), liveOasisFrame.getHeight());
            Rect dst = new Rect(0, 0, width, height);
            canvas.drawBitmap(liveOasisFrame, src, dst, paint);

            // Cinematic vertical scrim for crisp Liquid Glass typography contrast
            LinearGradient scrim = new LinearGradient(
                    0, 0, 0, height,
                    new int[]{Color.argb(175, 4, 14, 12), Color.argb(95, 4, 14, 12), Color.argb(205, 4, 14, 12)},
                    new float[]{0.0f, 0.48f, 1.0f},
                    Shader.TileMode.CLAMP
            );
            paint.setShader(scrim);
            canvas.drawRect(0, 0, width, height, paint);
            paint.setShader(null);
        } else {
            LinearGradient bgGrad = new LinearGradient(
                    0, 0, 0, height,
                    Color.rgb(5, 17, 15), Color.rgb(10, 35, 30),
                    Shader.TileMode.CLAMP
            );
            paint.setShader(bgGrad);
            canvas.drawRect(0, 0, width, height, paint);
            paint.setShader(null);

            paint.setColor(Color.argb(120, 255, 255, 255));
            for (int i = 0; i < 40; i++) {
                float sx = (float) (Math.random() * width);
                float sy = (float) (Math.random() * (height * 0.45));
                canvas.drawCircle(sx, sy, 2.0f + (float) (Math.random() * 2.5), paint);
            }
        }

        // 2. Header Branding
        textPaint.setShadowLayer(10f, 0f, 3f, Color.argb(160, 0, 0, 0));
        textPaint.setColor(Color.rgb(251, 191, 36));
        textPaint.setTextSize(50.0f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        canvas.drawText("مِـدْرَارْ 🌧️", width * 0.5f, 175, textPaint);

        textPaint.setColor(Color.rgb(226, 232, 240));
        textPaint.setTextSize(32.0f);
        textPaint.setFakeBoldText(false);
        canvas.drawText("واحة الاستغفار وسُقيا الروح", width * 0.5f, 235, textPaint);

        // 3. Liquid Glass Quranic Verse Card
        RectF cardRect = new RectF(72, 310, width - 72, 680);
        paint.setColor(Color.argb(185, 8, 22, 20));
        canvas.drawRoundRect(cardRect, 36, 36, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.0f);
        paint.setColor(Color.argb(125, 255, 255, 255));
        canvas.drawRoundRect(cardRect, 36, 36, paint);
        paint.setStyle(Paint.Style.FILL);

        textPaint.setColor(Color.rgb(253, 230, 138));
        textPaint.setTextSize(37.0f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("﴿فَقُلْتُ اسْتَغْفِرُوا رَبَّكُمْ إِنَّهُ كَانَ غَفَّارًا﴾", width * 0.5f, 425, textPaint);
        canvas.drawText("﴿يُرْسِلِ السَّمَاءَ عَلَيْكُم مِّدْرَارًا﴾", width * 0.5f, 505, textPaint);
        canvas.drawText("﴿وَيُمْدِدْكُم بِأَمْوَالٍ وَبَنِينَ وَيَجْعَل لَّكُمْ جَنَّاتٍ وَيَجْعَل لَّكُمْ أَنْهَارًا﴾", width * 0.5f, 585, textPaint);

        // 4. Frosted Progress Badge
        float centerY = 1040;
        paint.setColor(Color.argb(190, 6, 78, 59));
        canvas.drawCircle(width * 0.5f, centerY, 194, paint);
        paint.setColor(Color.argb(215, 16, 185, 129));
        canvas.drawCircle(width * 0.5f, centerY, 170, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4.0f);
        paint.setColor(Color.argb(160, 255, 255, 255));
        canvas.drawCircle(width * 0.5f, centerY, 194, paint);
        paint.setStyle(Paint.Style.FILL);

        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(86.0f);
        textPaint.setFakeBoldText(true);
        canvas.drawText(String.valueOf(state.todayCount), width * 0.5f, centerY + 18, textPaint);

        textPaint.setTextSize(34.0f);
        textPaint.setColor(Color.rgb(209, 250, 229));
        textPaint.setFakeBoldText(false);
        canvas.drawText("استغفار اليوم", width * 0.5f, centerY + 78, textPaint);

        // 5. Streak & Stage Details
        textPaint.setColor(Color.rgb(251, 191, 36));
        textPaint.setTextSize(40.0f);
        textPaint.setFakeBoldText(true);
        canvas.drawText("🔥 سلسلة " + state.currentStreak + " يوم متواصل", width * 0.5f, 1340, textPaint);

        textPaint.setColor(Color.rgb(241, 245, 249));
        textPaint.setTextSize(36.0f);
        textPaint.setFakeBoldText(false);
        canvas.drawText("المرحلة " + state.oasisStage + " — " + com.midrar.app.data.StorageManager.getStageName(state.oasisStage), width * 0.5f, 1410, textPaint);
        canvas.drawText("إجمالي السقيا: " + state.totalIstighfar + " استغفار", width * 0.5f, 1475, textPaint);

        if (state.plantedDate != null && !state.plantedDate.isEmpty()) {
            long ageDays = 1;
            try {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
                ageDays = Math.max(0, (System.currentTimeMillis() - f.parse(state.plantedDate).getTime()) / 86400000L) + 1;
            } catch (Exception ignored) { }
            canvas.drawText("🌳 عمر الشجرة " + ageDays + " يوم · سُقيت " + state.activeDaysCount + " يوم", width * 0.5f, 1540, textPaint);
        }

        // 6. Dedication & Footer
        textPaint.setColor(Color.rgb(203, 213, 225));
        textPaint.setTextSize(30.0f);
        canvas.drawText(state.anonymousAlias, width * 0.5f, 1685, textPaint);

        textPaint.setColor(Color.rgb(110, 231, 183));
        textPaint.setTextSize(28.0f);
        canvas.drawText("صدقة جارية.. اللهم اغفر لموتانا وموتى المسلمين", width * 0.5f, 1755, textPaint);

        // Save Bitmap and share
        try {
            File cacheDir = new File(context.getCacheDir(), "stories");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            File storyFile = new File(cacheDir, "midrar_story_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream fos = new FileOutputStream(storyFile)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
                fos.flush();
            }

            Uri contentUri = FileProvider.getUriForFile(context, "com.midrar.app.fileprovider", storyFile);

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("image/png");
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.putExtra(Intent.EXTRA_TEXT, "واحة الاستغفار — تطبيق مدرار 🌧️\n﴿وَيُرْسِلِ السَّمَاءَ عَلَيْكُم مِّدْرَارًا﴾");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);

            context.startActivity(Intent.createChooser(shareIntent, "مشاركة قصة واحة مدرار"));
        } catch (Exception ignored) {
        } finally {
            bitmap.recycle();
        }
    }
}
