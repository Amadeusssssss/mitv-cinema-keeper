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
 * 持久化配置与核心守护动作：eARC 透传锁定、幻彩随影唤醒、防强杀状态汇总。
 */
public final class GuardPrefs {

    private static final String PREFS_NAME = "mitv_cinema_keeper_prefs";
    private static final String KEY_EARC_LOCK = "earc_lock_enabled";
    private static final String KEY_LIGHT_GUARD = "light_guard_enabled";
    private static final String KEY_FIX_COUNT = "fix_count";
    private static final String KEY_LAST_LOG = "last_log";

    public static final String KEY_OUTPUT_DEVICE = "mitv.settings.db.sound.device.output_device";
    public static final String KEY_DIGITAL_OUTPUT = "sound_digital_output";
    public static final String KEY_DIGITAL_OUT_MODE3 = "mitv.settings.sound.digitaloutmode3";
    public static final String KEY_EXT_SURROUND = "external_surround_sound_enabled";
    public static final String KEY_NRDP_EXT_SURROUND = "nrdp_external_surround_sound_enabled";
    public static final String KEY_LIGHT_SWITCH = "light_flow_switcher";

    private static final int OUTPUT_DEVICE_EARC = 3;
    private static final int TARGET_DIGITAL_OUTPUT = 4;
    private static final int TARGET_MODE3 = 2;
    private static final int TARGET_EXT_SURROUND = 1;
    private static final int TARGET_NRDP_EXT_SURROUND = 1;

    private static final String VERIFIED_LIGHT_WAKE_ACTION = "mitv.action.SCREEN_TURN_ON";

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

    public static boolean isAccessibilityGuardEnabled(Context context) {
        String current = Settings.Secure.getString(
                context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        String target = context.getPackageName() + "/" + CinemaAccessibilityService.class.getName();
        return current != null && current.contains(target);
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
     * 当当前输出设备为 HDMI ARC/eARC (3) 时，检测并拉回实机透传基准键值 (4/2/1/1)。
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
        int mode3 = Settings.Global.getInt(cr, KEY_DIGITAL_OUT_MODE3, -1);
        int extSur = Settings.Global.getInt(cr, KEY_EXT_SURROUND, -1);
        int nrdpSur = Settings.Global.getInt(cr, KEY_NRDP_EXT_SURROUND, -1);

        if (digOut == TARGET_DIGITAL_OUTPUT
                && mode3 == TARGET_MODE3
                && extSur == TARGET_EXT_SURROUND
                && nrdpSur == TARGET_NRDP_EXT_SURROUND) {
            return false;
        }

        try {
            boolean ok1 = Settings.Global.putInt(cr, KEY_DIGITAL_OUTPUT, TARGET_DIGITAL_OUTPUT);
            boolean ok2 = Settings.Global.putInt(cr, KEY_DIGITAL_OUT_MODE3, TARGET_MODE3);
            boolean ok3 = Settings.Global.putInt(cr, KEY_EXT_SURROUND, TARGET_EXT_SURROUND);
            boolean ok4 = Settings.Global.putInt(cr, KEY_NRDP_EXT_SURROUND, TARGET_NRDP_EXT_SURROUND);
            if (ok1 && ok2 && ok3 && ok4) {
                appendLog(context,
                        trigger + "：已将 eARC 由 (" + digOut + "/" + mode3 + "/" + extSur + "/" + nrdpSur
                                + ") 拉回透传 (4/2/1/1)",
                        true);
                return true;
            }
            appendLog(context, trigger + "：写入系统设置部分失败 (" + ok1 + "/" + ok2 + "/" + ok3 + "/" + ok4 + ")", false);
        } catch (SecurityException e) {
            appendLog(context, trigger + "：写入被系统拒绝（请检查 WRITE_SECURE_SETTINGS）", false);
        }
        return false;
    }

    /**
     * 若系统幻彩随影开关已开启 (light_flow_switcher=1)，发送实机验证有效的 SCREEN_TURN_ON 显式广播唤醒 TvLightService。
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
            Intent intent = new Intent(VERIFIED_LIGHT_WAKE_ACTION);
            intent.setComponent(new ComponentName(
                    "com.xiaomi.mitv.light",
                    "com.xiaomi.mitv.light.receiver.UsbReceiver"));
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            context.sendBroadcast(intent);
            appendLog(context, trigger + "：已发送幻彩随影冷启动唤醒广播 (" + VERIFIED_LIGHT_WAKE_ACTION + ")", false);
            return true;
        } catch (Exception e) {
            appendLog(context, trigger + "：唤醒幻彩随影异常：" + e.getMessage(), false);
            return false;
        }
    }

    public static String buildStatusSummary(Context context) {
        ContentResolver cr = context.getContentResolver();
        boolean perm = hasWriteSecureSettings(context);
        boolean acc = isAccessibilityGuardEnabled(context);
        int outDev = Settings.Global.getInt(cr, KEY_OUTPUT_DEVICE, -1);
        int digOut = Settings.Global.getInt(cr, KEY_DIGITAL_OUTPUT, -1);
        int mode3 = Settings.Global.getInt(cr, KEY_DIGITAL_OUT_MODE3, -1);
        int extSur = Settings.Global.getInt(cr, KEY_EXT_SURROUND, -1);
        int nrdpSur = Settings.Global.getInt(cr, KEY_NRDP_EXT_SURROUND, -1);
        int lightSwitch = Settings.System.getInt(cr, KEY_LIGHT_SWITCH, -1);

        boolean isPassthrough = (outDev == OUTPUT_DEVICE_EARC)
                && (digOut == TARGET_DIGITAL_OUTPUT)
                && (mode3 == TARGET_MODE3)
                && (extSur == TARGET_EXT_SURROUND)
                && (nrdpSur == TARGET_NRDP_EXT_SURROUND);

        String outLabel = (outDev == OUTPUT_DEVICE_EARC) ? "HDMI ARC/eARC (3)" : "设备代码 " + outDev;
        String modeLabel;
        if (isPassthrough) {
            modeLabel = "透传正常 (4 / 2 / 1 / 1)";
        } else if (digOut == 2 && mode3 == 1 && extSur == 0 && nrdpSur == 0) {
            modeLabel = "已偏离为 PCM (2 / 1 / 0 / 0)";
        } else {
            modeLabel = "非透传值 (" + digOut + " / " + mode3 + " / " + extSur + " / " + nrdpSur + ")";
        }

        return "授权状态 (WRITE_SECURE_SETTINGS)：" + (perm ? "已授予 (永久离线生效)" : "未授予，请通过 ADB 授权") + "\n"
                + "防强杀无障碍保活：" + (acc ? "已启用 (免疫 FORCE STOP)" : "未启用") + "\n"
                + "音频输出设备：" + outLabel + "\n"
                + "数字音频模式：" + modeLabel + "\n"
                + "幻彩随影系统开关：" + (lightSwitch == 1 ? "开启 (1)" : "关闭/未知 (" + lightSwitch + ")") + "\n"
                + "累计自动修复透传次数：" + getFixCount(context) + "\n"
                + "最近记录：" + getLastLog(context);
    }
}
