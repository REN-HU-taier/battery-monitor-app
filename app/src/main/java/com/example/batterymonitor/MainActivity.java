package com.example.batterymonitor;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 充电监测器 - C 玻璃拟态风格
 * 实时读取 sysfs 电池数据，1 秒刷新，带功率历史曲线
 */
public class MainActivity extends Activity {

    private static final String B = "/sys/class/power_supply/battery/";
    private static final String U = "/sys/class/power_supply/usb/";

    private Handler handler;
    private Runnable tick;
    private final List<Float> history = new ArrayList<>();

    private GradientView gradient;
    private TextView tvTime, tvStatus, tvPct, tvEta;
    private TextView tvPower, tvUv, tvTemp, tvCycle, tvType;
    private CurveView curve;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 根布局：渐变背景 + 玻璃卡片（自定义绘制）
        gradient = new GradientView(this);
        setContentView(gradient);

        // 用代码构建玻璃拟态界面
        buildUI();

        handler = new Handler(Looper.getMainLooper());
        tick = new Runnable() {
            public void run() {
                refresh();
                handler.postDelayed(this, 1000);
            }
        };
        handler.post(tick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(tick);
    }

    // ============ 数据读取 ============
    private static String read(String path) {
        try {
            BufferedReader r = new BufferedReader(new FileReader(path));
            String s = r.readLine();
            r.close();
            return s == null ? null : s.trim();
        } catch (Exception e) { return null; }
    }

    private static float num(String path) {
        String v = read(path);
        if (v == null) return 0;
        try { return Float.parseFloat(v); } catch (Exception e) { return 0; }
    }

    static class Data {
        int capacity;
        String status, chargeType;
        float powerW, currentMa, voltageV;
        float tempC, healthPct, usbV, usbMa;
        int cycles;
        int timeFullMin;
    }

    private Data collect() {
        Data d = new Data();
        d.capacity = (int) num(B + "capacity");
        d.status = read(B + "status");
        d.chargeType = read(B + "charge_type");
        if (d.chargeType == null) d.chargeType = "-";
        d.powerW = num(B + "power_now") / 1000000f;
        d.currentMa = num(B + "current_now") / 1000f;
        d.voltageV = num(B + "voltage_now") / 1000000f;
        d.tempC = num(B + "temp") / 10f;
        float full = num(B + "charge_full");
        float design = num(B + "charge_full_design");
        d.healthPct = design > 0 ? (full / design) * 100f : 0;
        d.cycles = (int) num(B + "cycle_count");
        d.usbV = num(U + "voltage_now") / 1000000f;
        d.usbMa = num(U + "current_now") / 1000f;
        d.timeFullMin = (int) (num(B + "time_to_full_now") / 60f);
        return d;
    }

    // ============ 刷新界面 ============
    private void refresh() {
        Data d = collect();
        boolean charging = "Charging".equals(d.status);
        boolean fast = d.chargeType.toLowerCase().contains("fast")
                || d.chargeType.toLowerCase().contains("turbo");

        tvTime.setText(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()));
        if (!charging) {
            tvStatus.setText("🔋 未充电");
            tvEta.setText("未连接充电器");
        } else if (fast) {
            tvStatus.setText("⚡ 快速充电中");
            tvEta.setText(d.timeFullMin > 0 ? "预计 " + d.timeFullMin + " 分钟充满" : "快速充电");
        } else {
            tvStatus.setText("↻ 普通充电中");
            tvEta.setText("低电量预充阶段 / 普通充电");
        }

        tvPct.setText(d.capacity + "%");
        tvPower.setText(String.format(Locale.getDefault(), "%.1f W", d.powerW));
        tvUv.setText(String.format(Locale.getDefault(), "%.2fV · %.0fmA", d.usbV, d.usbMa));
        tvTemp.setText(String.format(Locale.getDefault(), "%.1f°C · %.0f%%", d.tempC, d.healthPct));
        tvCycle.setText(d.cycles + "次 · " + d.chargeType);

        history.add(d.powerW);
        if (history.size() > 60) history.remove(0);
        curve.setData(history);
        gradient.setProgress(d.capacity, fast);
    }

    // ============ 构建 UI ============
    private void buildUI() {
        int pad = dp(24);
        gradient.setPadding(pad, dp(40), pad, dp(40));

        tvTime = addText(13, Color.parseColor("#DDE8FF"), false);
        tvStatus = addText(17, Color.WHITE, true);

        tvPct = addText(64, Color.WHITE, true);
        tvEta = addText(13, Color.parseColor("#E0E8FF"), false);

        // 四个玻璃数据卡（两行两列）
        View row1 = glassRow();
        tvPower = glassCell(row1, "充电功率", 26, Color.parseColor("#7DF9FF"));
        tvUv = glassCell(row1, "输入电压 / 电流", 20, Color.WHITE);
        gradient.addView(row1, lpMatch(dp(190)));

        View row2 = glassRow();
        tvTemp = glassCell(row2, "电池温度 / 健康", 20, Color.WHITE);
        tvCycle = glassCell(row2, "循环 / 充电类型", 18, Color.WHITE);
        gradient.addView(row2, lpMatch(dp(190)));

        curve = new CurveView(this);
        gradient.addView(curve, lpMatch(dp(90)));
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView addText(int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(android.view.Gravity.CENTER);
        gradient.addView(t, lpMatch(android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private View glassRow() {
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        return row;
    }

    private TextView glassCell(View row, String label, int size, int color) {
        android.widget.LinearLayout r = (android.widget.LinearLayout) row;
        GlassCard card = new GlassCard(this);
        android.widget.LinearLayout.LayoutParams cp = new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.MATCH_PARENT, 1);
        int m = dp(6);
        // 用索引区分左右
        boolean left = r.getChildCount() == 0;
        cp.setMargins(0, 0, left ? m : 0, left ? 0 : m);
        r.addView(card, cp);

        android.widget.LinearLayout inner = new android.widget.LinearLayout(this);
        inner.setOrientation(android.widget.LinearLayout.VERTICAL);
        inner.setGravity(android.view.Gravity.CENTER);
        card.addView(inner, new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextSize(12);
        lbl.setTextColor(Color.parseColor("#E0E8FF"));
        inner.addView(lbl);

        TextView val = new TextView(this);
        val.setTextSize(size);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        val.setTextColor(color);
        inner.addView(val);
        return val;
    }

    private android.view.ViewGroup.LayoutParams lpMatch(int h) {
        return new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, h);
    }

    // ============ 自定义视图 ============

    /** 渐变背景 + 环形电量（主视图容器） */
    static class GradientView extends android.widget.LinearLayout {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int progress;
        private boolean fast;

        GradientView(android.content.Context c) {
            super(c);
            setOrientation(VERTICAL);
            ringBg.setStyle(Paint.Style.STROKE);
            ringBg.setStrokeWidth(dp2(c, 10));
            ringBg.setColor(Color.parseColor("#38FFFFFF"));
            ringFg.setStyle(Paint.Style.STROKE);
            ringFg.setStrokeWidth(dp2(c, 10));
            ringFg.setStrokeCap(Paint.Cap.ROUND);
        }

        static int dp2(android.content.Context c, int v) {
            return (int) (v * c.getResources().getDisplayMetrics().density);
        }

        void setProgress(int p, boolean f) { this.progress = p; this.fast = f; invalidate(); }

        @Override
        protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            Shader g = new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#5B6EF5"), Color.parseColor("#7C5CFF"), Color.parseColor("#B06AB3")},
                    null, Shader.TileMode.CLAMP);
            bg.setShader(g);
            cv.drawRect(0, 0, w, h, bg);

            // 环形电量表（画在顶部文字区域背后）
            float cx = w / 2f, cy = dp2(getContext(), 300);
            float r = dp2(getContext(), 60);
            cv.drawCircle(cx, cy, r, ringBg);
            float sweep = 360f * Math.max(2, progress) / 100f;
            ringFg.setColor(fast ? Color.parseColor("#7DF9FF") : Color.WHITE);
            cv.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -90, sweep, false, ringFg);

            super.onDraw(cv);
        }
    }

    /** 毛玻璃卡片 */
    static class GlassCard extends android.widget.LinearLayout {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        GlassCard(android.content.Context c) { super(c); setOrientation(VERTICAL); }
        @Override
        protected void onDraw(Canvas cv) {
            rect.set(0, 0, getWidth(), getHeight());
            p.setColor(Color.parseColor("#29FFFFFF"));
            cv.drawRoundRect(rect, 24, 24, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(Color.parseColor("#4DFFFFFF"));
            p.setStrokeWidth(2);
            cv.drawRoundRect(rect, 24, 24, p);
            p.setStyle(Paint.Style.FILL);
            super.onDraw(cv);
        }
    }

    /** 功率曲线 */
    static class CurveView extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Float> data = new ArrayList<>();

        CurveView(android.content.Context c) {
            super(c);
            line.setColor(Color.WHITE);
            line.setStrokeWidth(5);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeJoin(Paint.Join.ROUND);
            txt.setColor(Color.parseColor("#CCFFFFFF"));
            txt.setTextSize(24);
        }

        void setData(List<Float> d) { data = new ArrayList<>(d); invalidate(); }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            bg.setColor(Color.parseColor("#1FFFFFFF"));
            cv.drawRoundRect(new RectF(0, 0, w, h), 22, 22, bg);
            cv.drawText("功率曲线", 20, 34, txt);
            if (data.size() < 2) { super.onDraw(cv); return; }
            float max = 25f;
            for (float v : data) if (v > max) max = v;
            float top = 44, bottom = h - 14;
            float prevX = 0, prevY = 0;
            for (int i = 0; i < data.size(); i++) {
                float x = (i / (float) (data.size() - 1)) * (w - 40) + 20;
                float y = bottom - (data.get(i) / max) * (bottom - top);
                if (i > 0) cv.drawLine(prevX, prevY, x, y, line);
                prevX = x; prevY = y;
            }
            super.onDraw(cv);
        }
    }
}
