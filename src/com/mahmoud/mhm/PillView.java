package com.mahmoud.mhm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** A two-tone capsule drawn in the medicine's real colours, tilted 45°. */
public class PillView extends View {
    private final Paint a = new Paint(Paint.ANTI_ALIAS_FLAG), b = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG), shine = new Paint(Paint.ANTI_ALIAS_FLAG), seam = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF(), hl = new RectF();
    private final Path clip = new Path();

    public PillView(Context c) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        seam.setStyle(Paint.Style.STROKE);
        shine.setColor(0x66FFFFFF);
        setColors(0, -1);
    }

    public void setColors(int c1, int c2) {
        int[] p1 = Store.pal(c1), p2 = Store.pal(c2 < 0 ? c1 : c2);
        a.setColor(p1[0]);
        b.setColor(p2[0]);
        boolean light = Store.isLight(p1[0]) || Store.isLight(p2[0]);
        stroke.setColor(light ? 0xFF8F8D86 : 0x33000000);
        seam.setColor(0x40000000);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float len = Math.min(w, h) * 0.92f, th = len * 0.40f;
        stroke.setStrokeWidth(Math.max(1.5f, len * 0.025f));
        seam.setStrokeWidth(Math.max(1f, len * 0.015f));
        c.save();
        c.rotate(-45, w / 2, h / 2);
        r.set(w / 2 - len / 2, h / 2 - th / 2, w / 2 + len / 2, h / 2 + th / 2);
        float rad = th / 2;
        clip.reset();
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawRect(r.left, r.top, w / 2, r.bottom, a);
        c.drawRect(w / 2, r.top, r.right, r.bottom, b);
        c.drawLine(w / 2, r.top, w / 2, r.bottom, seam);
        hl.set(r.left + th * 0.35f, r.top + th * 0.16f, r.right - th * 0.35f, r.top + th * 0.36f);
        c.drawRoundRect(hl, th * 0.1f, th * 0.1f, shine);
        c.restore();
        c.drawRoundRect(r, rad, rad, stroke);
        c.restore();
    }
}
