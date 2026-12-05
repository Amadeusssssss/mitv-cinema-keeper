package com.amadeus.mitvcinemakeeper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * 接收系统开机、STR 待机唤醒与升级替换广播，自动拉起 GuardService。
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent != null && intent.getAction() != null
                ? intent.getAction()
                : "开机广播";
        Intent serviceIntent = new Intent(context, GuardService.class);
        serviceIntent.putExtra("trigger", action);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
        } catch (Exception ignored) {
        }
    }
}
