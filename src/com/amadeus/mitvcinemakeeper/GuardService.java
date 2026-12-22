package com.amadeus.mitvcinemakeeper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

/**
 * 静默前台守护服务：监听数字音频设置变动并自动锁回透传；在开机/唤醒/复活后错峰校准透传与唤醒幻彩随影，并每60秒轻检透传。
 */
public class GuardService extends Service {

    private static final String CHANNEL_ID = "mitv_guard_silent";
    private static final int NOTI_ID = 1001;
    private static final long PERIODIC_CHECK_MS = 60_000L;
    private static final String ACTION_SCREEN_TURN_ON = "mitv.action.SCREEN_TURN_ON";
    private static final String ACTION_STR_BOOT = "mitv.action.STR_BOOT_COMPLETED";

    private Handler handler;
    private ContentObserver settingsObserver;
    private BroadcastReceiver powerReceiver;

    private final Runnable debouncedEnforceTask = new Runnable() {
        @Override
        public void run() {
            GuardPrefs.enforceEarcPassthrough(GuardService.this, "设置变更监听");
        }
    };

    private final Runnable periodicAuditTask = new Runnable() {
        @Override
        public void run() {
            GuardPrefs.enforceEarcPassthrough(GuardService.this, "周期巡检");
            if (handler != null) {
                handler.postDelayed(this, PERIODIC_CHECK_MS);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        startSilentForeground();
        registerAudioObserver();
        registerWakeReceiver();
        scheduleRecoverySequence("服务启动");
        handler.postDelayed(periodicAuditTask, PERIODIC_CHECK_MS);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String trigger = (intent != null && intent.getStringExtra("trigger") != null)
                ? intent.getStringExtra("trigger")
                : "主动启动";
        scheduleRecoverySequence(trigger);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }
        if (settingsObserver != null) {
            getContentResolver().unregisterContentObserver(settingsObserver);
        }
        if (powerReceiver != null) {
            try {
                unregisterReceiver(powerReceiver);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startSilentForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "影院守护后台服务",
                    NotificationManager.IMPORTANCE_MIN);
            channel.setShowBadge(false);
            channel.setSound(null, null);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("影院守护运行中")
                .setContentText("已开启 eARC 透传与幻彩随影防强杀守护")
                .setOngoing(true)
                .build();
        startForeground(NOTI_ID, notification);
    }

    private void registerAudioObserver() {
        settingsObserver = new ContentObserver(handler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                handler.removeCallbacks(debouncedEnforceTask);
                handler.postDelayed(debouncedEnforceTask, 800L);
            }
        };
        ContentResolver cr = getContentResolver();
        String[] keys = new String[] {
                GuardPrefs.KEY_DIGITAL_OUTPUT,
                GuardPrefs.KEY_DIGITAL_OUT_MODE3,
                GuardPrefs.KEY_EXT_SURROUND,
                GuardPrefs.KEY_NRDP_EXT_SURROUND,
                GuardPrefs.KEY_OUTPUT_DEVICE
        };
        for (String key : keys) {
            Uri uri = Settings.Global.getUriFor(key);
            if (uri != null) {
                cr.registerContentObserver(uri, false, settingsObserver);
            }
        }
    }

    private void registerWakeReceiver() {
        powerReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent != null ? intent.getAction() : "";
                scheduleRecoverySequence("唤醒事件:" + action);
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(ACTION_SCREEN_TURN_ON);
        filter.addAction(ACTION_STR_BOOT);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(powerReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(powerReceiver, filter);
        }
    }

    /**
     * 对抗三星回音壁开机 CEC 握手延迟：在 +2s、+10s、+20s 错峰校验透传，并在 +3s 唤醒幻彩随影。
     */
    private void scheduleRecoverySequence(final String trigger) {
        handler.postDelayed(() -> GuardPrefs.enforceEarcPassthrough(GuardService.this, trigger + "(2s)"), 2000L);
        handler.postDelayed(() -> GuardPrefs.wakeAmbientLight(GuardService.this, trigger + "(3s)"), 3000L);
        handler.postDelayed(() -> GuardPrefs.enforceEarcPassthrough(GuardService.this, trigger + "(10s)"), 10000L);
        handler.postDelayed(() -> GuardPrefs.enforceEarcPassthrough(GuardService.this, trigger + "(20s)"), 20000L);
    }
}
