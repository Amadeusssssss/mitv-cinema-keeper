package com.amadeus.mitvcinemakeeper;

import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;

/**
 * 通知监听复活钩子：在系统重连监听时拉活 GuardService，并在无障碍服务被系统抹掉时自动补回。
 */
public class CinemaRevivalListener extends NotificationListenerService {

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        ensureAccessibilityEnabled();
        Intent serviceIntent = new Intent(this, GuardService.class);
        serviceIntent.putExtra("trigger", "通知监听复活");
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception ignored) {
        }
    }

    private void ensureAccessibilityEnabled() {
        if (!GuardPrefs.hasWriteSecureSettings(this)) {
            return;
        }
        String target = getPackageName() + "/" + CinemaAccessibilityService.class.getName();
        try {
            String current = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (current == null || current.trim().isEmpty() || "null".equalsIgnoreCase(current.trim())) {
                Settings.Secure.putString(
                        getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, target);
                Settings.Secure.putInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            } else if (!current.contains(target)) {
                Settings.Secure.putString(
                        getContentResolver(),
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                        current + ":" + target);
                Settings.Secure.putInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            }
        } catch (Exception ignored) {
        }
    }
}
