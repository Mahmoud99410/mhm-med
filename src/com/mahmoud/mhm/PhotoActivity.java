package com.mahmoud.mhm;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen, zoomable photo with share / replace / delete. */
public class PhotoActivity extends Activity {
    public static final String EXTRA_FILE = "file", EXTRA_TITLE = "title", EXTRA_EDITABLE = "editable";
    public static final int RESULT_DELETE = RESULT_FIRST_USER + 1, RESULT_REPLACE = RESULT_FIRST_USER + 2;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(L.en() ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(0xFF0E1416);
        getWindow().setNavigationBarColor(0xFF0E1416);
        String file = getIntent().getStringExtra(EXTRA_FILE);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        boolean editable = getIntent().getBooleanExtra(EXTRA_EDITABLE, true);
        Bitmap bmp = Files.thumb(this, file, 2600);
        if (bmp == null) { Ui.toast(this, L.t("تعذّر فتح الصورة")); finish(); return; }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0E1416);
        ZoomImageView img = new ZoomImageView(this);
        img.setImageBitmap(bmp);
        root.addView(img, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        LinearLayout top = Ui.row(this);
        top.setBackgroundColor(0xB30E1416);
        top.setPadding(Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        TextView back = Ui.bold(this, L.en() ? "←" : "→", 22, Color.WHITE);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Ui.oval(0x33FFFFFF));
        back.setOnClickListener(v -> finish());
        top.addView(back, Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
        TextView t = Ui.bold(this, title, 17, Color.WHITE);
        t.setPadding(Ui.dp(this, 12), 0, 0, 0);
        t.setMaxLines(1);
        top.addView(t, Ui.lpw(1));
        root.addView(top, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP));

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(0xB30E1416);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 14));
        bar.addView(btn(L.t("↗  مشاركة"), Color.WHITE, v -> Files.share(this, file, title)), Ui.lpw(1));
        if (editable) {
            bar.addView(btn(L.t("📷  استبدال"), Color.WHITE, v -> { setResult(RESULT_REPLACE); finish(); }), Ui.lpw(1));
            bar.addView(btn(L.t("🗑  حذف"), 0xFFFF9AAE, v -> Ui.dialog(this).setTitle(L.t("حذف الصورة؟"))
                    .setPositiveButton(L.t("حذف"), (d, w) -> { setResult(RESULT_DELETE); finish(); }).setNegativeButton(L.t("إلغاء"), null).show()), Ui.lpw(1));
        }
        root.addView(bar, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));
        TextView hint = Ui.text(this, L.t("قرّب بإصبعين أو اضغط مرتين للتكبير"), 12, 0x80FFFFFF);
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hl.bottomMargin = Ui.dp(this, 84);
        root.addView(hint, hl);
        setContentView(root);
    }

    private View btn(String s, int color, View.OnClickListener l) {
        TextView b = Ui.bold(this, s, 14, color);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(Ui.dp(this, 48));
        b.setBackground(Ui.ripple(Ui.roundedStroke(0x1FFFFFFF, Ui.dp(this, 24), Ui.dp(this, 1.5f), 0x55FFFFFF), 0x33FFFFFF));
        b.setOnClickListener(l);
        LinearLayout wrap = Ui.col(this);
        wrap.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        wrap.addView(b);
        return wrap;
    }
}
