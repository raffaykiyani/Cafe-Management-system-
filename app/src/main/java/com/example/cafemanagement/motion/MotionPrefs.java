package com.example.cafemanagement.motion;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;

/**
 * Respects system reduced-motion settings, battery level, and thermal throttling
 * so 2.5D/3D animations never degrade CameraX/YOLOv8 FPS or battery during long sessions.
 */
public final class MotionPrefs {

    private MotionPrefs() {}

    public static void applyCameraDistance(View view) {
        if (view == null) return;
        float scale = view.getResources().getDisplayMetrics().density;
        view.setCameraDistance(8000f * scale);
    }

    public static boolean shouldReduceMotion(Context context) {
        if (context == null) return false;
        try {
            float animScale = Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f
            );
            if (animScale <= 0.01f) return true;
        } catch (Exception ignored) {}

        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            if (pm.isPowerSaveMode()) return true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                int thermal = pm.getCurrentThermalStatus();
                if (thermal >= PowerManager.THERMAL_STATUS_MODERATE) {
                    return true;
                }
            }
        }

        try {
            Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
                if (!charging && level >= 0 && scale > 0 && (level * 100f / scale) <= 15f) {
                    return true;
                }
            }
        } catch (Exception ignored) {}

        return false;
    }
}
