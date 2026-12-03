package com.mahmoud.mhm;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * Horizontal scale split into coloured zones (e.g. low / normal / high) with a marker at the reading.
 * Always drawn left→right (numbers grow to the right) so it reads the same in Arabic and English.
 */
public class RangeBarView extends View {
    private final Paint seg = new Paint(Paint.ANTI_ALIAS_FLAG), mark = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private double min = 0, max = 1, value = Double.NaN;
    private double[] edges = {};
    private int[] colors = {};
    private float shown = 0;
    private int ringColor = 0xFFFFFFFF;

    public RangeBarView(Context c) {
        super(c);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        ring.setStyle(Paint.Style.STROKE);
    }

    /** edges: zone boundaries between min and max (n-1 values for n colours). */
    public void set(double min, double max, double[] edges, int[] colors, double value, int ringColor) {
        this.min = min; this.max = max; this.edges = edges; this.colors = colors; this.value = value; this.ringColor = ringColor;
        if (Ui.motion && !Double.isNaN(value)) {
            ValueAnimator va = ValueAnimator.ofFloat(0, 1);
            va.setDuration(900);
            va.setStartDelay(150);
            va.setInterpolator(new OvershootInterpolator(1.4f));
            va.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
            va.start();
        } else { shown = 1; invalidate(); }
    }

    private float xOf(double v, float w, float pad) {
        double f = (Math.max(min, Math.min(max, v)) - min) / (max - min);
        return (float) (pad + f * (w - 2 * pad));
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth(), h = getHeight();
        float pad = 7 * d, bh = 7 * d, cy = h / 2f;
        float gap = 2 * d;
        double prev = min;
        for (int i = 0; i < colors.length; i++) {
            double next = i < edges.length ? edges[i] : max;
            float x0 = xOf(prev, w, pad) + (i == 0 ? 0 : gap / 2), x1 = xOf(next, w, pad) - (i == colors.length - 1 ? 0 : gap / 2);
            seg.setColor(colors[i]);
            r.set(x0, cy - bh / 2, Math.max(x0 + 1, x1), cy + bh / 2);
            c.drawRoundRect(r, bh / 2, bh / 2, seg);
            prev = next;
        }
        if (!Double.isNaN(value)) {
            float target = xOf(value, w, pad);
            float x = pad + (target - pad) * shown;
            int zone = colors.length - 1;
            for (int i = 0; i < edges.length; i++) if (value < edges[i]) { zone = i; break; }
            mark.setColor(colors.length > 0 ? colors[Math.max(0, zone)] | 0xFF000000 : 0xFF000000);
            c.drawCircle(x, cy, 7.5f * d, mark);
            ring.setColor(ringColor);
            ring.setStrokeWidth(2.6f * d);
            c.drawCircle(x, cy, 7.5f * d, ring);
        }
    }
}
