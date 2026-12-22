package com.mahmoud.mhm;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Small toolkit that builds the app's themed views in code. */
public final class Ui {
    private Ui() {}

    public interface IntCb { void on(int v); }
    public interface BoolCb { void on(boolean v); }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    // ---------------- layout ----------------
    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public static LinearLayout.LayoutParams lpw(float weight) {
        return new LinearLayout.LayoutParams(0, WRAP, weight);
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, Context c, int s, int t, int e, int b) {
        p.setMargins(dp(c, s), dp(c, t), dp(c, e), dp(c, b));
        p.setMarginStart(dp(c, s));
        p.setMarginEnd(dp(c, e));
        return p;
    }

    public static View space(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(lp(MATCH, dp(c, h)));
        return v;
    }

    public static void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = lp(MATCH, WRAP);
        p.topMargin = dp(parent.getContext(), top);
        parent.addView(child, p);
    }

    // ---------------- drawables ----------------
    public static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable roundedStroke(int color, float radiusPx, int strokePx, int strokeColor) {
        GradientDrawable g = rounded(color, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    public static GradientDrawable gradient(int c1, int c2, GradientDrawable.Orientation o, float radiusPx) {
        GradientDrawable g = new GradientDrawable(o, new int[]{c1, c2});
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    // ---------------- fonts ----------------
    private static final Typeface[] FACES = new Typeface[3];
    private static final String[] FACE_FILES = {"fonts/plex_regular.ttf", "fonts/plex_medium.ttf", "fonts/plex_bold.ttf"};
    private static final String[] SYSTEM_FACES = {"sans-serif", "sans-serif-medium", "sans-serif-black"};

    /** 0 = the app's own Arabic font, 1 = the phone's font. */
    public static int fontMode(Context c) { return Store.prefs(c).getInt("font", 0); }

    /** weight: 0 regular, 1 medium, 2 bold. */
    public static Typeface face(Context c, int weight) {
        if (fontMode(c) == 0) {
            if (FACES[weight] == null) {
                try { FACES[weight] = Typeface.createFromAsset(c.getAssets(), FACE_FILES[weight]); } catch (RuntimeException ignored) { }
            }
            if (FACES[weight] != null) return FACES[weight];
        }
        return Typeface.create(SYSTEM_FACES[weight], Typeface.NORMAL);
    }

    /**
     * Text that starts at the screen's own start side whatever language it is written in: without this an
     * English medicine name sits at the far left of an Arabic row. Centered text keeps its gravity.
     */
    static class Txt extends TextView {
        Txt(Context c) { super(c); setTextAlignment(TEXT_ALIGNMENT_VIEW_START); }
        @Override public void setGravity(int g) {
            super.setGravity(g);
            int h = g & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK;
            setTextAlignment(h == 0 || h == Gravity.START ? TEXT_ALIGNMENT_VIEW_START : TEXT_ALIGNMENT_GRAVITY);
        }
    }

    // ---------------- text ----------------
    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new Txt(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(face(c, 0));
        if (fontMode(c) == 0) t.setIncludeFontPadding(false);   // this font already has room above and below
        else t.setLineSpacing(dp(c, 2), 1f);
        return t;
    }

    public static TextView bold(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(face(c, 1));
        return t;
    }

    public static TextView black(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(face(c, 2));
        return t;
    }

    public static TextView sectionTitle(Context c, Pal p, String s) {
        TextView t = bold(c, s, 17, p.ink);
        t.setPadding(dp(c, 6), dp(c, 18), dp(c, 6), dp(c, 8));
        return t;
    }

    public static TextView label(Context c, Pal p, String s) {
        TextView t = bold(c, s, 13.5f, p.muted);
        t.setPadding(dp(c, 2), dp(c, 14), dp(c, 2), dp(c, 6));
        return t;
    }

    // ---------------- cards ----------------
    public static LinearLayout card(Context c, Pal p) {
        LinearLayout l = col(c);
        int pad = dp(c, 16);
        l.setPadding(pad, pad, pad, pad);
        if (p.night) l.setBackground(roundedStroke(p.surface, dp(c, 24), dp(c, 1), p.line));
        else {
            l.setBackground(rounded(p.surface, dp(c, 24)));
            l.setElevation(dp(c, 3));
        }
        return l;
    }

    public static LinearLayout tinted(Context c, int bg, float radiusDp) {
        LinearLayout l = col(c);
        l.setBackground(rounded(bg, dp(c, radiusDp)));
        int pad = dp(c, 12);
        l.setPadding(pad, pad, pad, pad);
        return l;
    }

    /** Lays a card out full width with standard outer margins. */
    public static void addCard(LinearLayout parent, View card) {
        Context c = parent.getContext();
        LinearLayout.LayoutParams p = lp(MATCH, WRAP);
        p.setMargins(dp(c, 16), dp(c, 7), dp(c, 16), dp(c, 7));
        parent.addView(card, p);
    }

    // ---------------- buttons ----------------
    public static TextView button(Context c, Pal p, String s) {
        TextView b = bold(c, s, 16, p.onAccent);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        b.setBackground(ripple(gradient(p.accent, p.accentDark, GradientDrawable.Orientation.RIGHT_LEFT, dp(c, 18)), 0x40FFFFFF));
        b.setElevation(dp(c, 2));
        pressable(b);
        return b;
    }

    public static TextView ghost(Context c, Pal p, String s) {
        TextView b = bold(c, s, 14.5f, p.night ? p.accentLight : p.accentDark);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 46));
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        b.setBackground(ripple(rounded(p.accentSoft, dp(c, 16)), Pal.withAlpha(p.accent, 0x44)));
        pressable(b);
        return b;
    }

    public static TextView outline(Context c, Pal p, String s, int color) {
        TextView b = bold(c, s, 14.5f, color);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        b.setBackground(ripple(roundedStroke(0x00000000, dp(c, 16), dp(c, 1.5f), Pal.withAlpha(color, 0x88)), Pal.withAlpha(color, 0x33)));
        pressable(b);
        return b;
    }

    public static TextView roundIcon(Context c, Pal p, String glyph, int sizeDp) {
        TextView b = bold(c, glyph, sizeDp * 0.42f, p.night ? p.accentLight : p.accentDark);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(oval(p.accentSoft), Pal.withAlpha(p.accent, 0x44)));
        b.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        pressable(b);
        return b;
    }

    /** A crisp drawn icon in one colour. */
    public static ImageView icon(Context c, int res, int color, int sizeDp) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(color);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /** Round soft button with a drawn icon; `say` is read out by screen readers. */
    public static ImageView iconButton(Context c, Pal p, int res, int sizeDp, String say) {
        ImageView v = icon(c, res, p.night ? p.accentLight : p.accentDark, sizeDp);
        int pad = Math.round(dp(c, sizeDp) * 0.24f);
        v.setPadding(pad, pad, pad, pad);
        v.setBackground(ripple(oval(p.accentSoft), Pal.withAlpha(p.accent, 0x44)));
        v.setContentDescription(say);
        pressable(v);
        return v;
    }

    /** Springy scale on press. */
    public static void pressable(View v) {
        v.setClickable(true);
        v.setOnTouchListener((view, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new OvershootInterpolator(2.2f)).start();
            return false;
        });
    }

    // ---------------- inputs ----------------
    public static EditText field(Context c, Pal p, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextColor(p.ink);
        e.setHintTextColor(Pal.withAlpha(p.muted, 0xAA));
        e.setTextSize(16);
        e.setTypeface(face(c, 0));
        e.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setBackground(roundedStroke(p.field, dp(c, 16), dp(c, 1), p.line));
        e.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        e.setMinHeight(dp(c, 52));
        e.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        return e;
    }

    public static EditText numberField(Context c, Pal p, String hint, boolean decimal) {
        EditText e = field(c, p, hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        e.setGravity(Gravity.CENTER);
        return e;
    }

    public static EditText multiline(Context c, Pal p, String hint) {
        EditText e = field(c, p, hint);
        e.setSingleLine(false);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setMinLines(3);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        return e;
    }

    /** A tappable row that looks like a field (for date/time pickers). */
    public static TextView pickerField(Context c, Pal p, String s) {
        TextView t = bold(c, s, 15, p.ink);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 52));
        t.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        t.setBackground(ripple(roundedStroke(p.field, dp(c, 16), dp(c, 1), p.line), Pal.withAlpha(p.accent, 0x33)));
        pressable(t);
        return t;
    }

    public static double parse(EditText e, double def) {
        try {
            String s = e.getText().toString().trim().replace(',', '.');
            s = toLatinDigits(s);
            return s.isEmpty() ? def : Double.parseDouble(s);
        } catch (Exception ex) { return def; }
    }

    /** Arabic-Indic / Persian digits typed on some keyboards → 0-9. */
    public static String toLatinDigits(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch >= '٠' && ch <= '٩') b.append((char) ('0' + ch - '٠'));
            else if (ch >= '۰' && ch <= '۹') b.append((char) ('0' + ch - '۰'));
            else if (ch == '٫') b.append('.');
            else b.append(ch);
        }
        return b.toString();
    }

    public static String num(double v) {
        if (Math.abs(v - Math.round(v)) < 1e-9) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    public static Switch toggle(Context c, Pal p, String s, boolean on, BoolCb cb) {
        Switch w = new Switch(c);
        w.setText(s);
        w.setTextColor(p.ink);
        w.setTextSize(15);
        w.setTypeface(face(c, 0));
        w.setChecked(on);
        w.setMinHeight(dp(c, 50));
        int[][] states = {{android.R.attr.state_checked}, {}};
        w.setThumbTintList(new ColorStateList(states, new int[]{p.accent, p.night ? 0xFFB7C2C6 : 0xFFF7F9FA}));
        w.setTrackTintList(new ColorStateList(states, new int[]{Pal.withAlpha(p.accent, 0x88), p.night ? 0xFF3A464C : 0xFFC9D3D6}));
        if (cb != null) w.setOnCheckedChangeListener((b, v) -> cb.on(v));
        return w;
    }

    /** Segmented control. Returns the container; tap calls cb with the index. */
    public static LinearLayout segmented(Context c, Pal p, String[] items, int selected, IntCb cb) {
        LinearLayout box = row(c);
        box.setBackground(rounded(p.night ? p.surface2 : Pal.blend(p.field, p.accent, 0.06f), dp(c, 16)));
        box.setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView t = bold(c, items[i], 13.5f, p.muted);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(c, 42));
            t.setPadding(dp(c, 6), 0, dp(c, 6), 0);
            t.setOnClickListener(v -> { styleSeg(box, p, idx); cb.on(idx); });
            box.addView(t, lpw(1));
        }
        styleSeg(box, p, selected);
        return box;
    }

    public static void styleSeg(LinearLayout box, Pal p, int selected) {
        Context c = box.getContext();
        for (int i = 0; i < box.getChildCount(); i++) {
            TextView t = (TextView) box.getChildAt(i);
            boolean on = i == selected;
            t.setTextColor(on ? p.onAccent : p.muted);
            t.setBackground(on ? gradient(p.accent, p.accentDark, GradientDrawable.Orientation.RIGHT_LEFT, dp(c, 13)) : null);
            t.setElevation(on ? dp(c, 2) : 0);
        }
    }

    /** Horizontal scroll of selectable chips. */
    public static HorizontalScrollView chips(Context c, Pal p, String[] items, int selected, IntCb cb) {
        HorizontalScrollView h = new HorizontalScrollView(c);
        h.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row(c);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView t = bold(c, items[i], 13.5f, p.ink);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(c, 38));
            t.setPadding(dp(c, 14), 0, dp(c, 14), 0);
            t.setOnClickListener(v -> { styleChips(r, p, idx); cb.on(idx); });
            pressable(t);
            LinearLayout.LayoutParams lp = lp(WRAP, WRAP);
            lp.setMarginEnd(dp(c, 8));
            r.addView(t, lp);
        }
        styleChips(r, p, selected);
        h.addView(r);
        return h;
    }

    public static void styleChips(LinearLayout r, Pal p, int selected) {
        Context c = r.getContext();
        for (int i = 0; i < r.getChildCount(); i++) {
            TextView t = (TextView) r.getChildAt(i);
            boolean on = i == selected;
            t.setTextColor(on ? p.onAccent : p.ink);
            t.setBackground(on ? rounded(p.accent, dp(c, 14)) : roundedStroke(p.surface, dp(c, 14), dp(c, 1), p.line));
        }
    }

    /** "+ value −" stepper. */
    public static LinearLayout stepper(Context c, Pal p, TextView value, Runnable plus, Runnable minus) {
        LinearLayout r = row(c);
        r.setBackground(roundedStroke(p.field, dp(c, 16), dp(c, 1), p.line));
        r.setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 6));
        TextView bp = roundIcon(c, p, "+", 42), bm = roundIcon(c, p, "−", 42);
        bp.setOnClickListener(v -> { plus.run(); bump(value); });
        bm.setOnClickListener(v -> { minus.run(); bump(value); });
        value.setGravity(Gravity.CENTER);
        r.addView(bp);
        r.addView(value, lpw(1));
        r.addView(bm);
        return r;
    }

    public static void bump(View v) {
        v.animate().cancel();
        v.setScaleX(1.18f);
        v.setScaleY(1.18f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new OvershootInterpolator(3f)).start();
    }

    // ---------------- header ----------------
    /** Gradient header with rounded bottom corners; returns {header, titleView, subView}. */
    public static View[] header(Activity a, Pal p, String title, String sub, boolean back) {
        LinearLayout h = col(a);
        int top = statusBar(a) + dp(a, 14);
        h.setPadding(dp(a, 20), top, dp(a, 20), dp(a, 44));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TR_BL, new int[]{p.accent, p.accentDark});
        float r = dp(a, 34);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        h.setBackground(g);
        LinearLayout r1 = row(a);
        if (back) {
            TextView b = bold(a, L.en() ? "←" : "→", 22, 0xFFFFFFFF);
            b.setGravity(Gravity.CENTER);
            b.setBackground(ripple(oval(0x33FFFFFF), 0x55FFFFFF));
            b.setOnClickListener(v -> a.onBackPressed());
            r1.addView(b, lp(dp(a, 42), dp(a, 42)));
        }
        LinearLayout tc = col(a);
        TextView t = black(a, title, 25, 0xFFFFFFFF);
        TextView s = text(a, sub, 14, 0xDDFFFFFF);
        tc.addView(t);
        if (sub != null && !sub.isEmpty()) tc.addView(s);
        LinearLayout.LayoutParams tl = lpw(1);
        tl.setMarginStart(back ? dp(a, 12) : 0);
        r1.addView(tc, tl);
        h.addView(r1);
        return new View[]{h, t, s, r1};
    }

    public static int statusBar(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 24);
    }

    /** Coloured strip that fades in behind the status bar once the page is scrolled, so the clock stays readable. */
    public static void statusScrim(FrameLayout root, View scroll, Pal p) {
        Context c = root.getContext();
        View bar = new View(c);
        bar.setBackgroundColor(p.accentDark);
        bar.setAlpha(0f);
        root.addView(bar, new FrameLayout.LayoutParams(MATCH, statusBar(c), Gravity.TOP));
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> bar.setAlpha(Math.max(0f, Math.min(1f, (y - dp(c, 24)) / (float) dp(c, 40)))));
    }

    /** Draw content behind a transparent status bar with light icons. */
    public static void edgeToEdge(Activity a, Pal p, boolean lightNavIcons) {
        android.view.Window w = a.getWindow();
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | (Build.VERSION.SDK_INT >= 26 && !p.night && lightNavIcons ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(p.surface);
        w.setBackgroundDrawable(new ColorDrawable(p.bg));
    }

    // ---------------- motion ----------------
    /** Fade + rise, staggered by index. */
    public static void enter(View v, int index) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 22));
        v.animate().alpha(1f).translationY(0).setStartDelay(Math.min(index, 10) * 55L).setDuration(380)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    /** When false (background refreshes), entrance animations are skipped. */
    public static boolean motion = true;

    public static void countUp(TextView t, double to, int decimals, String suffix) {
        if (!motion) { t.setText((decimals == 0 ? String.valueOf(Math.round(to)) : String.format(java.util.Locale.US, "%." + decimals + "f", to)) + suffix); return; }
        ValueAnimator va = ValueAnimator.ofFloat(0f, (float) to);
        va.setDuration(700);
        va.setInterpolator(new DecelerateInterpolator(2f));
        va.addUpdateListener(an -> {
            float v = (float) an.getAnimatedValue();
            t.setText((decimals == 0 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.US, "%." + decimals + "f", v)) + suffix);
        });
        va.start();
    }

    // ---------------- dialogs ----------------
    public static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c, Pal.get(c).dialogTheme());
    }

    public static FrameLayout padded(Context c, View v) {
        FrameLayout f = new FrameLayout(c);
        f.setPadding(dp(c, 22), dp(c, 10), dp(c, 22), 0);
        f.addView(v);
        return f;
    }

    public static void toast(Context c, String s) { android.widget.Toast.makeText(c, s, android.widget.Toast.LENGTH_LONG).show(); }
}
