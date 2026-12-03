package com.mahmoud.mhm;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** ImageView with pinch-zoom, pan and double-tap zoom. */
public class ZoomImageView extends ImageView implements ScaleGestureDetector.OnScaleGestureListener,
        GestureDetector.OnGestureListener, GestureDetector.OnDoubleTapListener {
    private final Matrix base = new Matrix(), m = new Matrix();
    private final ScaleGestureDetector scaler;
    private final GestureDetector gestures;
    private float scale = 1f;

    public ZoomImageView(Context c) {
        super(c);
        setScaleType(ScaleType.MATRIX);
        scaler = new ScaleGestureDetector(c, this);
        gestures = new GestureDetector(c, this);
        gestures.setOnDoubleTapListener(this);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); fit(); }
    @Override public void setImageDrawable(Drawable d) { super.setImageDrawable(d); fit(); }

    private void fit() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0) return;
        float dw = d.getIntrinsicWidth(), dh = d.getIntrinsicHeight();
        float s = Math.min(getWidth() / dw, getHeight() / dh);
        base.reset();
        base.postScale(s, s);
        base.postTranslate((getWidth() - dw * s) / 2f, (getHeight() - dh * s) / 2f);
        m.set(base);
        scale = 1f;
        setImageMatrix(m);
    }

    private void clamp() {
        Drawable d = getDrawable();
        if (d == null) return;
        RectF r = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        m.mapRect(r);
        float dx = 0, dy = 0;
        if (r.width() <= getWidth()) dx = (getWidth() - r.width()) / 2f - r.left;
        else if (r.left > 0) dx = -r.left;
        else if (r.right < getWidth()) dx = getWidth() - r.right;
        if (r.height() <= getHeight()) dy = (getHeight() - r.height()) / 2f - r.top;
        else if (r.top > 0) dy = -r.top;
        else if (r.bottom < getHeight()) dy = getHeight() - r.bottom;
        m.postTranslate(dx, dy);
        setImageMatrix(m);
    }

    @Override public boolean onTouchEvent(MotionEvent e) { scaler.onTouchEvent(e); gestures.onTouchEvent(e); return true; }

    @Override public boolean onScale(ScaleGestureDetector d) {
        float ns = Math.max(1f, Math.min(6f, scale * d.getScaleFactor()));
        float f = ns / scale;
        scale = ns;
        m.postScale(f, f, d.getFocusX(), d.getFocusY());
        clamp();
        return true;
    }
    @Override public boolean onScaleBegin(ScaleGestureDetector d) { return true; }
    @Override public void onScaleEnd(ScaleGestureDetector d) { }
    @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) { if (scale > 1f) { m.postTranslate(-dx, -dy); clamp(); } return true; }
    @Override public boolean onDoubleTap(MotionEvent e) {
        if (scale > 1.2f) { m.set(base); scale = 1f; setImageMatrix(m); }
        else { scale = 2.5f; m.postScale(2.5f, 2.5f, e.getX(), e.getY()); clamp(); }
        return true;
    }
    @Override public boolean onDown(MotionEvent e) { return true; }
    @Override public void onShowPress(MotionEvent e) { }
    @Override public boolean onSingleTapUp(MotionEvent e) { return false; }
    @Override public void onLongPress(MotionEvent e) { }
    @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) { return false; }
    @Override public boolean onSingleTapConfirmed(MotionEvent e) { return performClick(); }
    @Override public boolean onDoubleTapEvent(MotionEvent e) { return false; }
}
