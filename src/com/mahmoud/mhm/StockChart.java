package com.mahmoud.mhm;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * "Runway" chart: one horizontal bar per medicine, its length = days of stock left on a shared
 * scale, with guide lines at 7 / 14 / 30 days. Bars grow in on first show. Mirrors for RTL.
 */
public class StockChart extends View {
    private String[] names = new String[0], labels = new String[0];
    private int[] days = new int[0], colors = new int[0];
    private int scale = 30;
    private float reveal = 1f;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint name = new Paint(Paint.ANTI_ALIAS_FLAG), val = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG), guideTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;

    public StockChart(Context c) {
        super(c);
        d = Ui.dp(c, 1);
        name.setTextSize(12.5f * d);
        name.setFakeBoldText(true);
        val.setTextSize(11.5f * d);
        val.setFakeBoldText(true);
        guide.setStyle(Paint.Style.STROKE);
        guide.setStrokeWidth(d);
        guide.setPathEffect(new DashPathEffect(new float[]{4 * d, 4 * d}, 0));
        guideTxt.setTextSize(10 * d);
    }

    /** days[i] = days left (-1 = unknown); labels[i] = text drawn at the bar's end. */
    public void set(String[] names, int[] days, int[] colors, String[] labels, Pal p) {
        this.names = names; this.days = days; this.colors = colors; this.labels = labels;
        int max = 0;
        for (int v : days) max = Math.max(max, v);
        scale = max <= 30 ? 30 : max <= 60 ? 60 : max <= 90 ? 90 : Math.min(180, ((max + 29) / 30) * 30);
        track.setColor(p.night ? 0x22FFFFFF : 0x12000000);
        name.setColor(p.ink);
        guide.setColor(p.line);
        guideTxt.setColor(p.muted);
        requestLayout();
        if (Ui.motion) {
            reveal = 0f;
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(1100);
            va.setStartDelay(150);
            va.setInterpolator(new DecelerateInterpolator(2.2f));
            va.addUpdateListener(an -> { reveal = (float) an.getAnimatedValue(); invalidate(); });
            va.start();
        } else { reveal = 1f; invalidate(); }
    }

    private float rowH() { return 44 * d; }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        int height = (int) (22 * d + rowH() * Math.max(1, names.length) + 4 * d);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float w = getWidth();
        float left = 4 * d, right = w - 4 * d, top = 20 * d;
        float span = right - left;
        // guide lines
        int[] marks = scale <= 30 ? new int[]{7, 14, 30} : scale <= 60 ? new int[]{7, 30, 60} : new int[]{30, 60, scale};
        for (int m : marks) {
            float x = left + span * m / (float) scale;
            if (rtl) x = w - x;
            c.drawLine(x, top - 2 * d, x, getHeight() - 2 * d, guide);
            String t = m + (L.ar() ? " ي" : "d");
            float tw = guideTxt.measureText(t);
            float tx = Math.max(0, Math.min(w - tw, x - tw / 2));
            c.drawText(t, tx, 12 * d, guideTxt);
        }
        for (int i = 0; i < names.length; i++) {
            float y = top + i * rowH();
            // name above the bar
            String nm = names[i];
            float maxW = span * 0.62f;
            if (name.measureText(nm) > maxW) {
                while (nm.length() > 2 && name.measureText(nm + "…") > maxW) nm = nm.substring(0, nm.length() - 1);
                nm = nm + "…";
            }
            float nw = name.measureText(nm);
            c.drawText(nm, rtl ? right - nw : left, y + 13 * d, name);
            // track
            float by = y + 20 * d, bh = 12 * d;
            r.set(left, by, right, by + bh);
            c.drawRoundRect(r, bh / 2, bh / 2, track);
            int dl = days[i];
            float frac = dl < 0 ? 0 : Math.max(0.03f, Math.min(1f, dl / (float) scale)) * reveal;
            float len = span * frac;
            if (len > 0) {
                if (rtl) r.set(right - len, by, right, by + bh); else r.set(left, by, left + len, by + bh);
                int col = colors[i];
                bar.setShader(new LinearGradient(r.left, 0, r.right, 0,
                        rtl ? new int[]{col, Pal.withAlpha(col, 0xB0)} : new int[]{Pal.withAlpha(col, 0xB0), col}, null, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, bh / 2, bh / 2, bar);
            }
            // value
            String lb = labels[i];
            val.setColor(colors[i]);
            float lw = val.measureText(lb);
            c.drawText(lb, rtl ? left : right - lw, y + 13 * d, val);
        }
    }
}
