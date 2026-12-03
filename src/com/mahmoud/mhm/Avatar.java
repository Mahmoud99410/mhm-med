package com.mahmoud.mhm;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** Round profile picture (or a 👨/👩 placeholder). */
public final class Avatar {
    private Avatar() {}

    public static View view(Activity a, Pal p, int sizeDp) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Ui.oval(p.accentSoft));
        f.setClipToOutline(true);
        Bitmap b = Files.thumb(a, Store.profilePhoto(a), Ui.dp(a, sizeDp * 2));
        if (b != null) {
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(b);
            f.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else {
            TextView t = Ui.text(a, Store.sex(a) == Health.FEMALE ? "👩" : "👨", sizeDp * 0.45f, p.ink);
            t.setGravity(Gravity.CENTER);
            f.addView(t, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            TextView cam = Ui.text(a, "📷", Math.max(9, sizeDp * 0.18f), p.ink);
            cam.setGravity(Gravity.CENTER);
            f.addView(cam, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        }
        Ui.pressable(f);
        return f;
    }
}
