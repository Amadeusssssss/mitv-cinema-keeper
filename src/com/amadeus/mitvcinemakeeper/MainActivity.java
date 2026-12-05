package com.amadeus.mitvcinemakeeper;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 适配电视遥控器 D-pad 导航的极简控制面板。
 */
public class MainActivity extends Activity {

    private TextView statusView;
    private Button earcToggleBtn;
    private Button lightToggleBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ensureServiceRunning();
        setContentView(buildUi());
        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
    }

    private void ensureServiceRunning() {
        Intent serviceIntent = new Intent(this, GuardService.class);
        serviceIntent.putExtra("trigger", "打开面板");
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception ignored) {
        }
    }

    private ScrollView buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0B1120"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(36);
        root.setPadding(pad, dp(28), pad, dp(28));

        TextView title = new TextView(this);
        title.setText("影院守护 · MiTV Cinema Keeper");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("纯离线零联网权限 · 适配小米澎湃OS 3 (eARC 透传锁 + 幻彩随影唤醒)");
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sub.setPadding(0, dp(6), 0, dp(18));
        root.addView(sub);

        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#E2E8F0"));
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        statusView.setLineSpacing(dp(4), 1.15f);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#111827"));
        cardBg.setCornerRadius(dp(10));
        cardBg.setStroke(dp(1), Color.parseColor("#334155"));
        statusView.setBackground(cardBg);
        statusView.setPadding(dp(20), dp(16), dp(20), dp(16));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(20);
        root.addView(statusView, cardLp);

        earcToggleBtn = createTvButton();
        earcToggleBtn.setOnClickListener(v -> {
            boolean next = !GuardPrefs.isEarcLockEnabled(this);
            GuardPrefs.setEarcLockEnabled(this, next);
            if (next) {
                GuardPrefs.enforceEarcPassthrough(this, "手动开启锁定");
            }
            refreshUi();
        });
        root.addView(earcToggleBtn, buttonParams());

        lightToggleBtn = createTvButton();
        lightToggleBtn.setOnClickListener(v -> {
            boolean next = !GuardPrefs.isLightGuardEnabled(this);
            GuardPrefs.setLightGuardEnabled(this, next);
            if (next) {
                GuardPrefs.wakeAmbientLight(this, "手动开启唤醒");
            }
            refreshUi();
        });
        root.addView(lightToggleBtn, buttonParams());

        Button fixNowBtn = createTvButton();
        fixNowBtn.setText("立即检测并执行一次修复（透传校准 + 幻彩随影唤醒）");
        fixNowBtn.setOnClickListener(v -> {
            GuardPrefs.enforceEarcPassthrough(this, "手动触发");
            GuardPrefs.wakeAmbientLight(this, "手动触发");
            refreshUi();
        });
        root.addView(fixNowBtn, buttonParams());

        Button refreshBtn = createTvButton();
        refreshBtn.setText("刷新当前实时状态");
        refreshBtn.setOnClickListener(v -> refreshUi());
        root.addView(refreshBtn, buttonParams());

        scroll.addView(root);
        earcToggleBtn.requestFocus();
        return scroll;
    }

    private void refreshUi() {
        boolean earcOn = GuardPrefs.isEarcLockEnabled(this);
        boolean lightOn = GuardPrefs.isLightGuardEnabled(this);
        earcToggleBtn.setText("eARC 透传自动锁定： " + (earcOn ? "已开启" : "已关闭") + " （点击切换）");
        lightToggleBtn.setText("开机/唤醒拉活幻彩随影： " + (lightOn ? "已开启" : "已关闭") + " （点击切换）");
        statusView.setText(GuardPrefs.buildStatusSummary(this));
    }

    private Button createTvButton() {
        Button btn = new Button(this);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(true);
        btn.setAllCaps(false);
        btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        btn.setTextColor(Color.parseColor("#F8FAFC"));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        btn.setPadding(dp(20), dp(14), dp(20), dp(14));

        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor("#1D4ED8"));
        focused.setCornerRadius(dp(8));
        focused.setStroke(dp(2), Color.parseColor("#93C5FD"));

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor("#1E293B"));
        normal.setCornerRadius(dp(8));
        normal.setStroke(dp(1), Color.parseColor("#334155"));

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] { android.R.attr.state_focused }, focused);
        states.addState(new int[] { android.R.attr.state_pressed }, focused);
        states.addState(new int[] {}, normal);
        btn.setBackground(states);
        return btn;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        return lp;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
