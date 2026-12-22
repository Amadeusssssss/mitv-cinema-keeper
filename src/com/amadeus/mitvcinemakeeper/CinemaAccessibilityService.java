package com.amadeus.mitvcinemakeeper;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;

/**
 * 极简空壳无障碍守护服务：不截屏、不拦截按键、零界面开销。
 * 唯一作用是让 system_server 在开机、唤醒或被强杀后自动重新绑定并拉活 GuardService。
 */
public class CinemaAccessibilityService extends AccessibilityService {

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        Intent serviceIntent = new Intent(this, GuardService.class);
        serviceIntent.putExtra("trigger", "无障碍保活绑定");
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }
}
