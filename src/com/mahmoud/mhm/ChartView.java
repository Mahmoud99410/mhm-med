package com.mahmoud.mhm;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Small animated line chart (1 or 2 series, oldest → newest left to right in time order). */
public class ChartView extends View {
    private double[][] series = new double[0][];
    private int[] colors = new int[0];
    private String[] xLabels = new String[0];
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float reveal = 0f;
    private int surface = 0xFFFFFFFF;

    public ChartView(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        grid.setStrokeWidth(Ui.dp(c, 1));
        txt.setTextSize(Ui.dp(c, 10.5f));
    }

    /** series[s][i] values in chronological order; 0 = missing. */
    public void set(double[][] series, int[] colors, String[] xLabels, Pal p) {
        this.series = series;
        this.colors = colors;
        this.xLabels = xLabels;
        grid.setColor(p.line);
        txt.setColor(p.muted);
        surface = p.surface;
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(900);
        va.setInterpolator(new DecelerateInterpolator(1.6f));
        va.addUpdateListener(an -> { reveal = (float) an.getAnimatedValue(); invalidate(); });
        if (Ui.motion) va.start(); else { reveal = 1f; invalidate(); }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (series.length == 0 || series[0].length == 0) return;
        int n = series[0].length;
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (double[] s : series) for (double v : s) if (v > 0) { min = Math.min(min, v); max = Math.max(max, v); }
        if (min == Double.MAX_VALUE) return;
        double pad = Math.max(1, (max - min) * 0.18);
        min -= pad; max += pad;
        float d = Ui.dp(getContext(), 1);
        float left = 34 * d, right = getWidth() - 10 * d, top = 10 * d, bottom = getHeight() - 20 * d;
        for (int g = 0; g <= 3; g++) {
            float y = top + (bottom - top) * g / 3f;
            c.drawLine(left, y, right, y, grid);
            double val = max - (max - min) * g / 3.0;
            c.drawText(String.valueOf(Math.round(val)), 2 * d, y + 4 * d, txt);
        }
        if (xLabels.length > 0) {
            c.drawText(xLabels[0], left, getHeight() - 4 * d, txt);
            String last = xLabels[xLabels.length - 1];
            c.drawText(last, right - txt.measureText(last), getHeight() - 4 * d, txt);
        }
        line.setStrokeWidth(3 * d);
        for (int s = 0; s < series.length; s++) {
            Path path = new Path(), area = new Path();
            boolean started = false;
            float lastX = left, firstX = left;
            int visible = Math.max(1, Math.round(n * reveal));
            for (int i = 0; i < visible; i++) {
                double v = series[s][i];
                if (v <= 0) continue;
                float x = n == 1 ? (left + right) / 2 : left + (right - left) * i / (float) (n - 1);
                float y = (float) (bottom - (v - min) / (max - min) * (bottom - top));
                if (!started) { path.moveTo(x, y); area.moveTo(x, bottom); area.lineTo(x, y); firstX = x; started = true; }
                else { path.lineTo(x, y); area.lineTo(x, y); }
                lastX = x;
            }
            if (!started) continue;
            area.lineTo(lastX, bottom);
            area.lineTo(firstX, bottom);
            area.close();
            fill.setShader(new LinearGradient(0, top, 0, bottom, Pal.withAlpha(colors[s], 0x55), Pal.withAlpha(colors[s], 0x00), Shader.TileMode.CLAMP));
            c.drawPath(area, fill);
            line.setColor(colors[s]);
            c.drawPath(path, line);
            for (int i = 0; i < visible; i++) {
                double v = series[s][i];
                if (v <= 0) continue;
                float x = n == 1 ? (left + right) / 2 : left + (right - left) * i / (float) (n - 1);
                float y = (float) (bottom - (v - min) / (max - min) * (bottom - top));
                dot.setColor(surface);
                c.drawCircle(x, y, 4.5f * d, dot);
                dot.setColor(colors[s]);
                c.drawCircle(x, y, 3 * d, dot);
            }
        }
    }
}
