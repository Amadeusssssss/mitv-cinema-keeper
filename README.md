# MiTV Cinema Keeper（影院守护）

纯离线、无网络权限、零第三方依赖的小米澎湃OS 3 电视本机守护工具（适配 `MiTV-MFTR0` / MT9653 等机型）。

## 功能
1. **双重防强杀自复活（v2.0.0）**：内置极简空壳无障碍守护（`CinemaAccessibilityService`，不截屏不拦键）与通知监听复活钩子（`CinemaRevivalListener`），免疫澎湃OS 3 待机 `FORCE STOP` 与 `stopped=true`，强杀后自动由系统框架重新绑定并拉活。
2. **eARC 透传防重置锁定**：通过 `ContentObserver` 实时监听 + 开机/唤醒错峰校准（+2s / +10s / +20s）+ 60s 周期轻检，当输出设备为 HDMI ARC/eARC（`3`）且数字音频偏离透传基准值（`sound_digital_output=4`, `mitv.settings.sound.digitaloutmode3=2`, `external_surround_sound_enabled=1`, `nrdp_external_surround_sound_enabled=1`）时，自动写回并触发 `com.mediatek.tv.service` 切换回透传。
3. **幻彩随影冷启动无感拉活**：当 `light_flow_switcher=1` 时，在开机、唤醒与服务复活后拉起透明的 `com.xiaomi.mitv.light/.BootActivity`，直接初始化 CH340 USB 串口与取色引擎并点亮灯带。

## 安装与一次性授权（授权后可关闭 ADB）
```bash
adb install -r mitv-cinema-keeper.apk
adb shell pm grant com.amadeus.mitvcinemakeeper android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.amadeus.mitvcinemakeeper SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener com.amadeus.mitvcinemakeeper/com.amadeus.mitvcinemakeeper.CinemaRevivalListener
adb shell settings put secure enabled_accessibility_services com.amadeus.mitvcinemakeeper/com.amadeus.mitvcinemakeeper.CinemaAccessibilityService
adb shell settings put secure accessibility_enabled 1
adb shell dumpsys deviceidle whitelist +com.amadeus.mitvcinemakeeper
adb shell appops set com.amadeus.mitvcinemakeeper RUN_ANY_IN_BACKGROUND allow
adb shell appops set com.amadeus.mitvcinemakeeper RUN_IN_BACKGROUND allow
adb shell am set-standby-bucket com.amadeus.mitvcinemakeeper active
adb shell am start -n com.amadeus.mitvcinemakeeper/.MainActivity
```

## 云端编译
每次推送到 `main` 分支或手动触发 GitHub Actions 时，工作流会使用 Ubuntu 运行器自带的 JDK 17 与 Android SDK（`aapt2` + `javac` + `d8` + `zipalign` + `apksigner`）自动构建、签名并发布 `mitv-cinema-keeper.apk`。
