package com.mahmoud.mhm;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Applies the accent theme, forced light/dark mode and right-to-left layout to every screen. */
public abstract class BaseActivity extends Activity {
    protected Pal p;
    private int font;

    @Override
    protected void attachBaseContext(Context base) {
        int m = Pal.mode(base);
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        if (m != Pal.MODE_SYSTEM)
            cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | (m == Pal.MODE_DARK ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        // the app's own language (Arabic / English) for system widgets such as date & time pickers
        java.util.Locale loc = L.en() ? java.util.Locale.US : java.util.Locale.forLanguageTag("ar-u-nu-latn");
        cfg.setLocale(loc);
        cfg.setLayoutDirection(loc);
        super.attachBaseContext(base.createConfigurationContext(cfg));
    }

    @Override
    protected void onCreate(Bundle b) {
        p = Pal.get(this);
        font = Ui.fontMode(this);
        setTheme(p.theme());
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(L.en() ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        Ui.edgeToEdge(this, p, true);
    }

    /** Standard screen: scrolling column on the app background. Returns the column to fill. */
    protected LinearLayout scrollPage(FrameLayout[] rootOut) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(p.bg);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        LinearLayout col = Ui.col(this);
        col.setPadding(0, 0, 0, Ui.dp(this, 40));
        sv.addView(col);
        root.addView(sv);
        Ui.statusScrim(root, sv, p);
        setContentView(root);
        if (rootOut != null) rootOut[0] = root;
        return col;
    }

    /** Re-create when theme settings changed elsewhere. */
    protected boolean themeChanged() {
        Pal now = Pal.get(this);
        return now.night != p.night || now.accentIdx != p.accentIdx || font != Ui.fontMode(this);
    }

    protected int dp(float v) { return Ui.dp(this, v); }
}
