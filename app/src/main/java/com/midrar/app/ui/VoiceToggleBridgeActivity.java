package com.midrar.app.ui;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.midrar.app.audio.BackgroundVoiceDhikrService;
import com.midrar.app.widget.MidrarOasisWidgetProvider;

/**
 * VoiceToggleBridgeActivity - Transparent trampoline Activity used by the home-screen widget
 * so starting the microphone ForegroundService complies with Android 14+ FGS launch rules.
 */
public class VoiceToggleBridgeActivity extends Activity {

    private static final int REQ_BRIDGE_AUDIO = 201;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        if (BackgroundVoiceDhikrService.isRunning()) {
            BackgroundVoiceDhikrService.stopService(this);
            MidrarOasisWidgetProvider.updateAllWidgets(this);
            finish();
            overridePendingTransition(0, 0);
            return;
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            BackgroundVoiceDhikrService.startService(this);
            MidrarOasisWidgetProvider.updateAllWidgets(this);
            finish();
            overridePendingTransition(0, 0);
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_BRIDGE_AUDIO);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_BRIDGE_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                BackgroundVoiceDhikrService.startService(this);
                MidrarOasisWidgetProvider.updateAllWidgets(this);
            } else {
                Toast.makeText(this, "يلزم السماح بالميكروفون لتشغيل الذكر بالخلفية 🎙️", Toast.LENGTH_LONG).show();
            }
            finish();
            overridePendingTransition(0, 0);
        }
    }
}
