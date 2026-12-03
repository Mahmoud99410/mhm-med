package com.mahmoud.mhm;

import android.content.Context;
import android.content.res.Configuration;

/**
 * The app's colour palette: one of four accents (pink, violet, teal, blue) on a light or dark
 * surface. Dark follows the phone's setting unless the user forced light or dark.
 */
public final class Pal {
    public static final int PINK = 0, VIOLET = 1, TEAL = 2, BLUE = 3;
    public static final String[] ACCENT_NAMES = {"وردي", "بنفسجي", "فيروزي", "أزرق"};
    // {accent, accentDark, accentLight}
    private static final int[][] ACCENTS = {
            {0xFFE4508A, 0xFFA8235F, 0xFFF59CBF},
            {0xFF7B5CE6, 0xFF4A2FB0, 0xFFB7A4F5},
            {0xFF14958C, 0xFF0B5A5C, 0xFF7DD3C9},
            {0xFF2F74E0, 0xFF173E8F, 0xFF8DB6F5},
    };
    private static final int[] THEMES = {R.style.App_Pink, R.style.App_Violet, R.style.App_Teal, R.style.App_Blue};
    private static final int[] DIALOGS = {R.style.Dlg_Pink, R.style.Dlg_Violet, R.style.Dlg_Teal, R.style.Dlg_Blue};

    public static final int MODE_SYSTEM = 0, MODE_LIGHT = 1, MODE_DARK = 2;

    public final boolean night;
    public final int accentIdx;
    public final int accent, accentDark, accentLight, accentSoft, onAccent;
    public final int bg, surface, surface2, ink, muted, line, field, shadow;
    public final int good, warn, bad, info;

    private Pal(boolean night, int idx) {
        this.night = night;
        this.accentIdx = idx;
        int[] a = ACCENTS[idx];
        accent = night ? blend(a[0], 0xFFFFFFFF, 0.12f) : a[0];
        accentDark = night ? a[0] : a[1];
        accentLight = a[2];
        onAccent = 0xFFFFFFFF;
        if (night) {
            bg = 0xFF0E1215; surface = 0xFF182025; surface2 = 0xFF1F292F;
            ink = 0xFFEAF0F2; muted = 0xFF8FA0A7; line = 0xFF2A353B; field = 0xFF1D262B; shadow = 0x00000000;
            accentSoft = withAlpha(a[0], 0x33);
            good = 0xFF4CC38A; warn = 0xFFF2B045; bad = 0xFFF26D7D; info = 0xFF6FA8F5;
        } else {
            bg = blend(0xFFF4F6F8, a[0], 0.035f); surface = 0xFFFFFFFF; surface2 = blend(0xFFF6F8F9, a[0], 0.05f);
            ink = 0xFF15232A; muted = 0xFF6B7E85; line = 0xFFE4EAEC; field = blend(0xFFF3F6F7, a[0], 0.03f); shadow = 0x22000000;
            accentSoft = withAlpha(a[0], 0x1F);
            good = 0xFF23945C; warn = 0xFFC9820E; bad = 0xFFD8344B; info = 0xFF2F6FD0;
        }
    }

    public int theme() { return THEMES[accentIdx]; }
    public int dialogTheme() { return DIALOGS[accentIdx]; }

    public static int mode(Context c) { return Store.prefs(c).getInt("dark_mode", MODE_SYSTEM); }
    public static int accentIdx(Context c) { return Store.prefs(c).getInt("accent", -1); }

    /** Default accent from the user's sex: pink for women, violet for men. */
    public static int defaultAccent(Context c) {
        int a = accentIdx(c);
        if (a >= 0 && a < ACCENTS.length) return a;
        return Store.prefs(c).getInt("sex", Health.MALE) == Health.FEMALE ? PINK : VIOLET;
    }

    public static boolean isNight(Context c) {
        int m = mode(c);
        if (m == MODE_DARK) return true;
        if (m == MODE_LIGHT) return false;
        int ui = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    public static Pal get(Context c) { return new Pal(isNight(c), defaultAccent(c)); }

    public static Pal of(boolean night, int idx) { return new Pal(night, idx); }

    public static int accentOf(int idx) { return ACCENTS[idx][0]; }

    // ---------------- colour maths ----------------
    public static int withAlpha(int c, int alpha) { return (c & 0x00FFFFFF) | (alpha << 24); }

    public static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    public static int darker(int c, float f) { return blend(c, 0xFF000000, f); }
}
