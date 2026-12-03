package com.mahmoud.mhm;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Circular progress ring with a gradient sweep and a glowing head dot; animates its first fill. */
public class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float progress = 0f, shown = 0f, stroke;
    private int accent = 0xFF7B5CE6, accentDark = 0xFF4A2FB0, trackColor = 0x22000000;
    private boolean first = true;

    public RingView(Context c) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        dot.setColor(Color.WHITE);
    }

    public void setColors(int main, int dark, int trackC) {
        accent = main; accentDark = dark; trackColor = trackC;
        build(getWidth(), getHeight());
        invalidate();
    }

    public void setProgress(float p) {
        p = Math.max(0f, Math.min(1f, p));
        progress = p;
        if (first && Ui.motion) {
            first = false;
            ValueAnimator va = ValueAnimator.ofFloat(0f, p);
            va.setDuration(900);
            va.setInterpolator(new DecelerateInterpolator(2f));
            va.addUpdateListener(an -> { shown = (float) an.getAnimatedValue(); invalidate(); });
            va.start();
            return;
        }
        first = false;
        if (Math.abs(shown - p) > 0.0005f) { shown = p; invalidate(); }
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { build(w, h); }

    private void build(int w, int h) {
        if (w == 0 || h == 0) return;
        stroke = Math.min(w, h) * 0.10f;
        float pad = stroke / 2f + 2;
        box.set(pad, pad, w - pad, h - pad);
        track.setStrokeWidth(stroke);
        arc.setStrokeWidth(stroke);
        track.setColor(trackColor);
        halo.setColor(accentDark);
        SweepGradient g = new SweepGradient(w / 2f, h / 2f, new int[]{Pal.withAlpha(accent, 0x77), accent, accentDark, accentDark},
                new float[]{0f, 0.5f, 0.97f, 1f});
        Matrix m = new Matrix();
        m.setRotate(-90, w / 2f, h / 2f);
        g.setLocalMatrix(m);
        arc.setShader(g);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = box.width() / 2f;
        c.drawArc(box, -90, 360, false, track);
        float sweep = 360f * shown;
        if (sweep > 0.5f) {
            c.drawArc(box, -90, sweep, false, arc);
            double ang = Math.toRadians(sweep - 90);
            float x = cx + (float) Math.cos(ang) * r, y = cy + (float) Math.sin(ang) * r;
            c.drawCircle(x, y, stroke * 0.62f, halo);
            c.drawCircle(x, y, stroke * 0.28f, dot);
        }
    }
}
