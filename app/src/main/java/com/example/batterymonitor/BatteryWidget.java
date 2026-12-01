package com.example.batterymonitor;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.widget.RemoteViews;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * 桌面小组件 - 玻璃拟态风格（紫蓝渐变背景 + 圆角卡片 + 电量进度条）
 * 系统每 30 秒自动更新，点击可打开主界面
 */
public class BatteryWidget extends AppWidgetProvider {

    private static final String B = "/sys/class/power_supply/battery/";
    private static final String U = "/sys/class/power_supply/usb/";

    static String read(String p) {
        try {
            BufferedReader r = new BufferedReader(new FileReader(p));
            String s = r.readLine();
            r.close();
            return s == null ? "" : s.trim();
        } catch (Exception e) { return ""; }
    }

    static float num(String p) {
        try { return Float.parseFloat(read(p)); } catch (Exception e) { return 0; }
    }

    static void updateAppWidget(Context context, AppWidgetManager mgr, int[] ids) {
        int capacity = (int) num(B + "capacity");
        String type = read(B + "charge_type");
        String status = read(B + "status");
        float powerW = num(B + "power_now") / 1000000f;
        float usbMa = num(U + "current_now") / 1000f;
        boolean charging = "Charging".equals(status);
        boolean fast = type.toLowerCase().contains("fast") || type.toLowerCase().contains("turbo");

        // 点击打开主界面
        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_layout);
        views.setOnClickPendingIntent(R.id.widget_root, pi);

        views.setTextViewText(R.id.widget_pct, capacity + "%");
        views.setProgressBar(R.id.widget_bar, 100, capacity, false);

        String state = !charging ? "🔋 未充电" : (fast ? "⚡ 快充中" : "↻ 充电中");
        views.setTextViewText(R.id.widget_state, state);

        String detail = charging
                ? String.format(java.util.Locale.getDefault(), "%.1fW · %.0fmA · %s", powerW, usbMa, type)
                : "未连接充电器";
        views.setTextViewText(R.id.widget_detail, detail);

        for (int id : ids) mgr.updateAppWidget(id, views);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        updateAppWidget(context, mgr, ids);
    }

    @Override
    public void onEnabled(Context context) {
        // 小组件被添加时刷新一次
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, BatteryWidget.class));
        updateAppWidget(context, mgr, ids);
    }
}
