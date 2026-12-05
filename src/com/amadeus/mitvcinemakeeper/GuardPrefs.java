package com.amadeus.mitvcinemakeeper;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 持久化配置与核心守护动作：eARC 透传锁定、幻彩随影唤醒、状态汇总。
 */
public final class GuardPrefs {

    private static final String PREFS_NAME = "mitv_cinema_keeper_prefs";
    private static final String KEY_EARC_LOCK = "earc_lock_enabled";
    private static final String KEY_LIGHT_GUARD = "light_guard_enabled";
    private static final String KEY_FIX_COUNT = "fix_count";
    private static final String KEY_LAST_LOG = "last_log";

    public static final String KEY_OUTPUT_DEVICE = "mitv.settings.db.sound.device.output_device";
    public static final String KEY_DIGITAL_OUTPUT = "sound_digital_output";
    public static final String KEY_SPDIF_TYPE = "sound_spdif_type";
    public static final String KEY_DIGITAL_OUT_MODE3 = "mitv.settings.sound.digitaloutmode3";
    public static final String KEY_LIGHT_SWITCH = "light_flow_switcher";

    private static final int OUTPUT_DEVICE_EARC = 3;
    private static final int TARGET_DIGITAL_OUTPUT = 2;
    private static final int TARGET_SPDIF_TYPE = 2;
    private static final int TARGET_MODE3 = 1;

    private GuardPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isEarcLockEnabled(Context context) {
        return prefs(context).getBoolean(KEY_EARC_LOCK, true);
    }

    public static void setEarcLockEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_EARC_LOCK, enabled).apply();
    }

    public static boolean isLightGuardEnabled(Context context) {
        return prefs(context).getBoolean(KEY_LIGHT_GUARD, true);
    }

    public static void setLightGuardEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_LIGHT_GUARD, enabled).apply();
    }

    public static int getFixCount(Context context) {
        return prefs(context).getInt(KEY_FIX_COUNT, 0);
    }

    public static String getLastLog(Context context) {
        return prefs(context).getString(KEY_LAST_LOG, "暂无操作记录");
    }

    public static boolean hasWriteSecureSettings(Context context) {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static void appendLog(Context context, String message, boolean incrementFix) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        SharedPreferences sp = prefs(context);
        SharedPreferences.Editor ed = sp.edit().putString(KEY_LAST_LOG, "[" + time + "] " + message);
        if (incrementFix) {
            ed.putInt(KEY_FIX_COUNT, sp.getInt(KEY_FIX_COUNT, 0) + 1);
        }
        ed.apply();
    }

    /**
     * 当当前输出设备为 HDMI ARC/eARC (3) 时，检测并拉回透传基准键值 (2/2/1)。
     */
    public static boolean enforceEarcPassthrough(Context context, String trigger) {
        if (!isEarcLockEnabled(context)) {
            return false;
        }
        if (!hasWriteSecureSettings(context)) {
            appendLog(context, trigger + "：缺少 WRITE_SECURE_SETTINGS 权限，请通过 ADB 授权", false);
            return false;
        }

        ContentResolver cr = context.getContentResolver();
        int outDev = Settings.Global.getInt(cr, KEY_OUTPUT_DEVICE, -1);
        if (outDev != OUTPUT_DEVICE_EARC) {
            appendLog(context, trigger + "：当前音频输出设备=" + outDev + "（非 eARC），跳过修改", false);
            return false;
        }

        int digOut = Settings.Global.getInt(cr, KEY_DIGITAL_OUTPUT, -1);
        int spdifType = Settings.Global.getInt(cr, KEY_SPDIF_TYPE, -1);
        int mode3 = Settings.Global.getInt(cr, KEY_DIGITAL_OUT_MODE3, -1);

        if (digOut == TARGET_DIGITAL_OUTPUT
                && spdifType == TARGET_SPDIF_TYPE
                && mode3 == TARGET_MODE3) {
            return false;
        }

        try {
            boolean ok1 = Settings.Global.putInt(cr, KEY_DIGITAL_OUTPUT, TARGET_DIGITAL_OUTPUT);
            boolean ok2 = Settings.Global.putInt(cr, KEY_SPDIF_TYPE, TARGET_SPDIF_TYPE);
            boolean ok3 = Settings.Global.putInt(cr, KEY_DIGITAL_OUT_MODE3, TARGET_MODE3);
            if (ok1 && ok2 && ok3) {
                appendLog(context,
                        trigger + "：已将 eARC 由 (" + digOut + "/" + spdifType + "/" + mode3 + ") 拉回透传 (2/2/1)",
                        true);
                return true;
            }
            appendLog(context, trigger + "：写入系统设置部分失败 (" + ok1 + "/" + ok2 + "/" + ok3 + ")", false);
        } catch (SecurityException e) {
            appendLog(context, trigger + "：写入被系统拒绝（请检查 WRITE_SECURE_SETTINGS）", false);
        }
        return false;
    }

    /**
     * 若系统幻彩随影开关已开启 (light_flow_switcher=1)，通过显式广播无感唤醒其接收器。
     */
    public static boolean wakeAmbientLight(Context context, String trigger) {
        if (!isLightGuardEnabled(context)) {
            return false;
        }
        ContentResolver cr = context.getContentResolver();
        int lightSwitch = Settings.System.getInt(cr, KEY_LIGHT_SWITCH, 0);
        if (lightSwitch != 1) {
            appendLog(context, trigger + "：幻彩随影系统开关未开启 (" + lightSwitch + ")，跳过唤醒", false);
            return false;
        }
        try {
            Intent intent = new Intent("com.duokan.screensaver.end");
            intent.setComponent(new ComponentName(
                    "com.xiaomi.mitv.light",
                    "com.xiaomi.mitv.light.receiver.UsbReceiver"));
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            context.sendBroadcast(intent);
            appendLog(context, trigger + "：已发送幻彩随影无感唤醒广播", false);
            return true;
        } catch (Exception e) {
            appendLog(context, trigger + "：唤醒幻彩随影异常：" + e.getMessage(), false);
            return false;
        }
    }

    public static String buildStatusSummary(Context context) {
        ContentResolver cr = context.getContentResolver();
        boolean perm = hasWriteSecureSettings(context);
        int outDev = Settings.Global.getInt(cr, KEY_OUTPUT_DEVICE, -1);
        int digOut = Settings.Global.getInt(cr, KEY_DIGITAL_OUTPUT, -1);
        int spdifType = Settings.Global.getInt(cr, KEY_SPDIF_TYPE, -1);
        int mode3 = Settings.Global.getInt(cr, KEY_DIGITAL_OUT_MODE3, -1);
        int lightSwitch = Settings.System.getInt(cr, KEY_LIGHT_SWITCH, -1);

        boolean isPassthrough = (outDev == OUTPUT_DEVICE_EARC)
                && (digOut == TARGET_DIGITAL_OUTPUT)
                && (spdifType == TARGET_SPDIF_TYPE)
                && (mode3 == TARGET_MODE3);

        String outLabel = (outDev == OUTPUT_DEVICE_EARC) ? "HDMI ARC/eARC (3)" : "设备代码 " + outDev;
        String modeLabel = isPassthrough
                ? "透传正常 (2 / 2 / 1)"
                : "当前值 (" + digOut + " / " + spdifType + " / " + mode3 + ")";

        return "授权状态 (WRITE_SECURE_SETTINGS)：" + (perm ? "已授予 (永久离线生效)" : "未授予，请通过 ADB 授权") + "\n"
                + "音频输出设备：" + outLabel + "\n"
                + "数字音频模式：" + modeLabel + "\n"
                + "幻彩随影系统开关：" + (lightSwitch == 1 ? "开启 (1)" : "关闭/未知 (" + lightSwitch + ")") + "\n"
                + "累计自动修复透传次数：" + getFixCount(context) + "\n"
                + "最近记录：" + getLastLog(context);
    }
}
