package com.mahmoud.mhm;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Ring gauge (270°) with a gradient arc, a big centred value and a small caption — used for SpO₂ and the health score. */
public class GaugeView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float frac = 0, shown = 0, sweepAll = 270f;
    private int c1 = 0xFF2E9B4E, c2 = 0xFF14857F, trackC = 0x22000000, textC = 0xFF111111, subC = 0xFF777777;
    private String value = "", caption = "";
    private float strokeDp = 10, bigSp = 26;

    public GaugeView(Context c) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        big.setTextAlign(Paint.Align.CENTER);
        big.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        small.setTextAlign(Paint.Align.CENTER);
        small.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    public GaugeView style(float strokeDp, float bigSp, float sweep) { this.strokeDp = strokeDp; this.bigSp = bigSp; this.sweepAll = sweep; invalidate(); return this; }

    public void set(float fraction, String value, String caption, int c1, int c2, int track, int text, int sub) {
        this.value = value; this.caption = caption; this.c1 = c1; this.c2 = c2; trackC = track; textC = text; subC = sub;
        float f = Math.max(0, Math.min(1, fraction));
        frac = f;
        if (Ui.motion) {
            ValueAnimator va = ValueAnimator.ofFloat(0, f);
            va.setDuration(1100);
            va.setInterpolator(new DecelerateInterpolator(2.2f));
            va.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
            va.start();
        } else { shown = f; invalidate(); }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density, sd = getResources().getDisplayMetrics().scaledDensity;
        float st = strokeDp * d;
        float size = Math.min(w, h) - st - 2 * d;
        box.set((w - size) / 2f, (h - size) / 2f, (w + size) / 2f, (h + size) / 2f);
        float startA = 90 + (360 - sweepAll) / 2f;
        track.setStrokeWidth(st);
        track.setColor(trackC);
        c.drawArc(box, startA, sweepAll, false, track);
        arc.setStrokeWidth(st);
        SweepGradient sg = new SweepGradient(w / 2f, h / 2f, new int[]{c2, c1, c1, c2}, new float[]{0f, sweepAll / 720f, sweepAll / 360f, 1f});
        Matrix m = new Matrix();
        m.setRotate(startA - 4, w / 2f, h / 2f);
        sg.setLocalMatrix(m);
        arc.setShader(sg);
        if (shown > 0.002f) c.drawArc(box, startA, sweepAll * shown, false, arc);
        if (shown > 0.002f) {
            double a = Math.toRadians(startA + sweepAll * shown);
            float x = (float) (w / 2f + Math.cos(a) * size / 2), y = (float) (h / 2f + Math.sin(a) * size / 2);
            dot.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, st * 0.32f, dot);
        }
        big.setColor(textC);
        big.setTextSize(bigSp * sd);
        float cy = h / 2f + (caption.isEmpty() ? big.getTextSize() * 0.35f : big.getTextSize() * 0.15f);
        c.drawText(value, w / 2f, cy, big);
        if (!caption.isEmpty()) {
            small.setColor(subC);
            small.setTextSize(Math.max(10, bigSp * 0.42f) * sd);
            c.drawText(caption, w / 2f, cy + small.getTextSize() * 1.35f, small);
        }
    }
}
