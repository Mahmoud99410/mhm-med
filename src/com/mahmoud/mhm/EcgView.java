package com.mahmoud.mhm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Live heart-beat (ECG) trace that scrolls at the given beats per minute, with a glowing head dot. */
public class EcgView extends View {
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int color = 0xFFE5484D, bpm = 72;
    private boolean running = true, showGrid = true;
    private final long start = SystemClock.uptimeMillis();

    public EcgView(Context c) {
        super(c);
        float d = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.4f * d);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(7f * d);
        glow.setStrokeJoin(Paint.Join.ROUND);
        grid.setStrokeWidth(1f);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void set(int color, int bpm) {
        this.color = color;
        this.bpm = bpm <= 0 ? 72 : Math.max(35, Math.min(200, bpm));
        invalidate();
    }

    public void setGrid(boolean g) { showGrid = g; invalidate(); }

    /** Height of the trace at phase x (0..1 of one beat), from -1 (down) to 1 (up). */
    static float beat(float x) {
        if (x < 0.10f) return 0;
        if (x < 0.20f) return 0.14f * (float) Math.sin((x - 0.10f) / 0.10f * Math.PI);            // P
        if (x < 0.26f) return 0;
        if (x < 0.29f) return -0.16f * (x - 0.26f) / 0.03f;                                        // Q
        if (x < 0.32f) return -0.16f + 1.16f * (x - 0.29f) / 0.03f;                                // R up
        if (x < 0.355f) return 1f - 1.38f * (x - 0.32f) / 0.035f;                                  // R down to S
        if (x < 0.39f) return -0.38f + 0.38f * (x - 0.355f) / 0.035f;                              // S back
        if (x < 0.48f) return 0;
        if (x < 0.66f) return 0.26f * (float) Math.sin((x - 0.48f) / 0.18f * Math.PI);           // T
        return 0;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float d = getResources().getDisplayMetrics().density;
        if (showGrid) {
            grid.setColor(Pal.withAlpha(color, 0x14));
            float step = 12 * d;
            for (float x = 0; x < w; x += step) c.drawLine(x, 0, x, h, grid);
            for (float y = 0; y < h; y += step) c.drawLine(0, y, w, y, grid);
        }
        float beatsOnScreen = 2.6f;
        float beatW = w / beatsOnScreen;
        float secPerBeat = 60f / bpm;
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        float head = (t / secPerBeat * beatW) % (w + beatW * 0.4f);   // sweeping cursor like a monitor
        float mid = h * 0.58f, amp = h * 0.42f;
        path.reset();
        boolean first = true;
        for (float x = 0; x <= Math.min(head, w); x += 1.5f) {
            float ph = (x / beatW) % 1f;
            float y = mid - beat(ph) * amp;
            if (first) { path.moveTo(x, y); first = false; } else path.lineTo(x, y);
        }
        Shader fade = new LinearGradient(Math.max(0, head - w * 0.9f), 0, head, 0, Pal.withAlpha(color, 0x10), color, Shader.TileMode.CLAMP);
        line.setShader(fade);
        glow.setShader(new LinearGradient(Math.max(0, head - w * 0.5f), 0, head, 0, Pal.withAlpha(color, 0x00), Pal.withAlpha(color, 0x40), Shader.TileMode.CLAMP));
        c.drawPath(path, glow);
        c.drawPath(path, line);
        if (head <= w) {
            float ph = (head / beatW) % 1f;
            float y = mid - beat(ph) * amp;
            dot.setColor(Pal.withAlpha(color, 0x55));
            c.drawCircle(head, y, 6.5f * d, dot);
            dot.setColor(color);
            c.drawCircle(head, y, 3.2f * d, dot);
        }
        if (running && Ui.motion) postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() { running = false; super.onDetachedFromWindow(); }

    @Override
    protected void onAttachedToWindow() { super.onAttachedToWindow(); running = true; invalidate(); }
}
