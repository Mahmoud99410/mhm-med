package com.mahmoud.mhm;

import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

/** A medicine / vitamin card: schedule, countdown, stock, actions, today's log. */
public final class MedCard {
    final MainActivity a;
    final Pal p;
    final Med m;
    View root;
    private FrameLayout ringBox;
    /** Small one-glance card (user setting "compact medicine cards"). */
    boolean compact;
    RingView ring;
    TextView badge, pct, caption, countdown, next;

    MedCard(MainActivity a, Pal p, Med m) { this.a = a; this.p = p; this.m = m; x = zoomed(a, p); }

    /** Same as {@link #a} but scaled by the zoom: use it for views, and `a` for screens and dialogs. */
    private final Context x;

    private int dp(float v) { return Ui.dp(x, v); }

    /** View chosen on the medicines tab (the numbers are saved, so they stay fixed). */
    static final int V_LIST = 0, V_SMALL = 1, V_LARGE = 2, V_LINE = 3, V_GRID = 4;
    static int sizeMode(Context c) { return Store.prefs(c).getInt("meds_size", V_LIST); }

    /** Zoom of the medicines tab in percent. */
    static final int ZOOM_MIN = 70, ZOOM_MAX = 150;
    static int zoom(Context c) { return Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, Store.prefs(c).getInt("meds_zoom", 100))); }

    /** A context whose dp and text sizes are scaled by the chosen zoom; everything built with it grows or shrinks together. */
    static Context zoomed(MainActivity a, Pal p) {
        int z = zoom(a);
        if (z == 100) return a;
        android.content.res.Configuration cfg = new android.content.res.Configuration(a.getResources().getConfiguration());
        cfg.densityDpi = Math.round(cfg.densityDpi * z / 100f);
        android.view.ContextThemeWrapper w = new android.view.ContextThemeWrapper(a, p.theme());
        w.applyOverrideConfiguration(cfg);
        return w;
    }

    private int accent() {
        int c = Store.ui(m.color);
        return p.night ? Pal.blend(c, 0xFFFFFFFF, 0.25f) : c;
    }

    /** The box photo, whole and on white, or a pill drawn in the medicine's colours. */
    private View picture(int size, int radius) {
        FrameLayout f = new FrameLayout(x);
        android.graphics.Bitmap ph = Files.thumb(a, m.photo, Math.max(120, dp(size)));
        if (ph != null) {
            f.setBackground(Ui.rounded(0xFFFFFFFF, dp(radius)));
            f.setForeground(Ui.roundedStroke(0x00000000, dp(radius), Math.max(1, dp(1)), p.line));   // over the photo, so its corners stay whole
            f.setClipToOutline(true);
            android.widget.ImageView iv = new android.widget.ImageView(x);
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            iv.setImageBitmap(ph);
            int pad = dp(3);
            iv.setPadding(pad, pad, pad, pad);
            f.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else {
            int pc = Store.pal(m.color)[0];
            f.setBackground(Ui.rounded(Store.isLight(pc) ? (p.night ? 0xFF2C3438 : 0xFFE6ECEB) : Pal.withAlpha(pc, p.night ? 0x40 : 0x2E), dp(radius)));
            PillView pill = new PillView(x);
            pill.setColors(m.color, m.color2);
            f.addView(pill, new FrameLayout.LayoutParams(dp(size * 0.72f), dp(size * 0.72f), Gravity.CENTER));
        }
        f.setLayoutParams(Ui.lp(dp(size), dp(size)));
        return f;
    }

    private int statusColor;

    /** What matters now, in a few words; sets {@link #statusColor}. `brief` = one-line view. */
    private String status(long now, boolean brief) {
        if (RingService.isRinging(RingService.KIND_MED, m.id)) { statusColor = p.bad; return L.t("🔔 يرن الآن"); }
        if (m.stockOut(now)) { statusColor = p.bad; return L.p("نفدت الكمية", "Out of stock"); }
        if (!m.active) { statusColor = p.muted; return brief ? L.p("متوقف", "Off") : L.p("التذكير متوقف", "Reminders off"); }
        if (m.finished()) { statusColor = p.good; return L.t("✓ مكتمل"); }
        if (m.nextAt > 0) { statusColor = accent(); return Store.dayName(m.nextAt) + " " + Store.clock(m.nextAt); }
        statusColor = p.muted;
        return "";
    }

    /** "12 حبة • 6 أيام" or "" when the stock isn't tracked or is finished. */
    private String stockShort(long now) {
        if (!m.stockOn || m.stockOut(now)) return "";
        int d = m.daysLeft(now);
        return Ui.num(Math.round(m.remaining(now) * 2) / 2.0) + " " + L.t(m.unit) + (d < 0 ? "" : " • " + (d == 0 ? L.p("ينفد اليوم", "ends today") : Store.days(d)));
    }

    private TextView one(String s, float sp, int color, boolean bold) {
        TextView t = bold ? Ui.bold(x, s, sp, color) : Ui.text(x, s, sp, color);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private String title() { return (m.kind == Med.KIND_VITAMIN ? "🌿 " : "") + m.title(); }

    /** The one round button of a row or tile: take / refill / start. */
    private View action(int size, long now) {
        TextView real = Ui.button(x, p, "");
        bindTake(real, now);
        char g = real.getText().length() > 0 ? real.getText().charAt(0) : '✓';
        android.widget.ImageView b = Ui.iconButton(x, p, g == '↻' ? R.drawable.ic_refresh : g == '▶' ? R.drawable.ic_play : R.drawable.ic_check, size, real.getText().toString());
        if (g == '✓') {
            b.setBackground(Ui.ripple(Ui.gradient(Store.ui(m.color), Store.uiDark(m.color), GradientDrawable.Orientation.RIGHT_LEFT, dp(size / 2f)), 0x40FFFFFF));
            b.setColorFilter(0xFFFFFFFF);
        }
        b.setAlpha(real.getAlpha());
        b.setOnClickListener(v -> real.performClick());
        return b;
    }

    private View handle(View row, int h) {
        android.widget.ImageView v = Ui.icon(x, R.drawable.ic_drag, Pal.withAlpha(p.muted, 0x99), h);
        v.setContentDescription(L.p("اسحب لترتيب الدواء", "Drag to reorder"));
        v.setOnTouchListener((w, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) { a.startMedDrag(row); return true; }
            return false;
        });
        v.setLayoutParams(Ui.lp(dp(22), dp(h)));
        return v;
    }

    private View finishRow(View r, int index) {
        r.setTag(m.id);
        r.setOnClickListener(v -> a.toggleExpanded(m.id));
        r.setOnLongClickListener(v -> { a.startMedDrag(r); return true; });
        Ui.pressable(r);
        if (Ui.motion) {
            r.setAlpha(0f);
            r.setTranslationY(dp(10));
            r.animate().alpha(1f).translationY(0).setStartDelay(40L + Math.min(index, 10) * 45L).setDuration(320).start();
        }
        root = r;
        return r;
    }

    /** Smallest view: everything on a single line. */
    View buildLine(int index) {
        long now = System.currentTimeMillis();
        LinearLayout r = Ui.row(x);
        r.setPadding(dp(2), dp(5), dp(4), dp(5));
        r.addView(handle(r, 30));
        r.addView(picture(28, 8));
        LinearLayout.LayoutParams nl = Ui.lpw(1);
        nl.setMarginStart(dp(8));
        r.addView(one(title(), 13.5f, p.ink, true), nl);
        String st = status(now, true);
        LinearLayout.LayoutParams sl = Ui.lp(Ui.WRAP, Ui.WRAP);
        sl.setMarginStart(dp(6));
        sl.setMarginEnd(dp(8));
        r.addView(one(st, 11.5f, statusColor, true), sl);
        r.addView(action(30, now));
        return finishRow(r, index);
    }

    /** List view: picture, name, dose, and a line with what's next and what's left. */
    View buildRow(int index) {
        long now = System.currentTimeMillis();
        LinearLayout r = Ui.row(x);
        r.setPadding(dp(2), dp(8), dp(4), dp(8));
        r.addView(handle(r, 40));
        r.addView(picture(44, 12));
        LinearLayout tc = Ui.col(x);
        tc.addView(one(title(), 15, p.ink, true));
        tc.addView(one((m.person.isEmpty() ? "" : "👤 " + m.person + " • ") + Store.doseText(m), 12, p.muted, false));
        tc.addView(statusLine(now));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(10));
        tl.setMarginEnd(dp(8));
        r.addView(tc, tl);
        r.addView(action(38, now));
        return finishRow(r, index);
    }

    /** Status in its colour, then what's left (red when low). */
    private View statusLine(long now) {
        String st = status(now, false), sk = stockShort(now);
        if (zoom(a) > 110 && !st.isEmpty() && !sk.isEmpty()) {      // enlarged: no room for both on one line
            LinearLayout two = Ui.col(x);
            two.addView(one(st, 12, statusColor, true));
            two.addView(one(sk, 12, m.stockLow(now) ? p.bad : p.muted, false));
            return two;
        }
        LinearLayout line = Ui.row(x);
        if (!st.isEmpty()) line.addView(one(st, 12, statusColor, true));
        if (!sk.isEmpty()) line.addView(one((st.isEmpty() ? "" : "  •  ") + sk, 12, m.stockLow(now) ? p.bad : p.muted, false), Ui.lpw(1));
        return line;
    }

    /** Grid view: a tile with a larger picture. */
    View buildTile(int index) {
        long now = System.currentTimeMillis();
        LinearLayout t = Ui.card(x, p);
        t.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout top = Ui.row(x);
        top.addView(picture(52, 14));
        // fixed height: a plain View with WRAP height swallows all the room when the page is shorter than the screen
        LinearLayout.LayoutParams sp = Ui.lp(0, 1);
        sp.weight = 1;
        top.addView(new View(x), sp);
        top.addView(action(36, now));
        t.addView(top);
        Ui.add(t, one(title(), 14.5f, p.ink, true), 8);
        t.addView(one((m.person.isEmpty() ? "" : "👤 " + m.person + " • ") + Store.doseText(m), 11.5f, p.muted, false));
        String st = status(now, false);
        Ui.add(t, one(st, 12, statusColor, true), 4);
        String sk = stockShort(now);
        t.addView(one(sk.isEmpty() ? " " : sk, 11.5f, m.stockLow(now) ? p.bad : p.muted, false));
        return finishRow(t, index);
    }

    View build(boolean expanded) {
        compact = sizeMode(a) == V_SMALL && !expanded;
        LinearLayout card = Ui.card(x, p);
        if (compact) card.setPadding(dp(14), dp(12), dp(14), dp(12));
        root = card;
        int[] mc = {Store.ui(m.color), Store.uiDark(m.color)};
        int medAccent = p.night ? Pal.blend(mc[0], 0xFFFFFFFF, 0.25f) : mc[0];

        // ---- head ----
        LinearLayout head = Ui.row(x);
        View icon = picture(compact ? 44 : 56, compact ? 12 : 16);
        if (Files.exists(a, m.photo)) icon.setOnClickListener(v -> a.startActivity(new Intent(a, PhotoActivity.class).putExtra(PhotoActivity.EXTRA_FILE, m.photo)
                .putExtra(PhotoActivity.EXTRA_TITLE, m.title()).putExtra(PhotoActivity.EXTRA_EDITABLE, false)));
        head.addView(icon);
        LinearLayout tc = Ui.col(x);
        TextView name = Ui.bold(x, (m.kind == Med.KIND_VITAMIN ? "🌿 " : "") + m.title(), compact ? 15.5f : 17.5f, p.ink);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tc.addView(name);
        if (!m.generic.isEmpty() && !compact) tc.addView(Ui.text(x, m.generic, 12, p.muted));
        tc.addView(Ui.text(x, (m.person.isEmpty() ? "" : "👤 " + m.person + " • ") + Store.doseText(m), compact ? 12 : 13, medAccent));
        if (!compact) tc.addView(Ui.text(x, Store.schedLabel(m), 12.5f, p.muted));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(12));
        head.addView(tc, tl);
        badge = Ui.bold(x, "", 11.5f, p.ink);
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams bgl = Ui.lp(Ui.WRAP, Ui.WRAP);
        bgl.setMarginStart(dp(8));
        head.addView(badge, bgl);
        card.addView(head);

        // ---- countdown ----
        LinearLayout body = Ui.row(x);
        FrameLayout rf = new FrameLayout(x);
        ring = new RingView(x);
        ring.setColors(medAccent, mc[1], Pal.withAlpha(mc[0], p.night ? 0x33 : 0x22));
        rf.addView(ring, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        pct = Ui.bold(x, "", 12.5f, p.ink);
        rf.addView(pct, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        ringBox = rf;
        body.addView(rf, Ui.lp(dp(compact ? 40 : 76), dp(compact ? 40 : 76)));
        if (compact) pct.setTextSize(9);
        LinearLayout cc = Ui.col(x);
        caption = Ui.text(x, "", 12.5f, p.muted);
        countdown = Ui.text(x, "", 28, p.ink);
        countdown.setTextDirection(View.TEXT_DIRECTION_LTR);
        countdown.setGravity(Gravity.START);
        next = Ui.bold(x, "", 13.5f, medAccent);
        cc.addView(caption);
        cc.addView(countdown);
        cc.addView(next);
        LinearLayout.LayoutParams cl = Ui.lpw(1);
        cl.setMarginStart(dp(compact ? 0 : 14));
        cl.setMarginEnd(dp(compact ? 8 : 0));
        body.addView(cc, cl);
        if (compact) ((LinearLayout.LayoutParams) rf.getLayoutParams()).setMarginEnd(dp(10));
        long now = System.currentTimeMillis();
        if (compact) {
            caption.setVisibility(View.GONE);
            countdown.setTextSize(19);
            cc.setGravity(Gravity.CENTER_VERTICAL);
            TextView take = Ui.button(x, p, "");
            take.setBackground(Ui.ripple(Ui.gradient(mc[0], mc[1], GradientDrawable.Orientation.RIGHT_LEFT, dp(14)), 0x40FFFFFF));
            take.setTextSize(13);
            take.setMinHeight(dp(40));
            take.setPadding(dp(12), 0, dp(12), 0);
            bindTake(take, now);
            String tl0 = take.getText().toString();
            if (tl0.length() > 14) take.setText(tl0.startsWith("↻") ? L.p("↻ جدّدت", "↻ Refill") : tl0.startsWith("▶") ? L.p("▶ بدء", "▶ Start") : "✓");
            body.addView(take, Ui.lp(Ui.WRAP, dp(40)));
            View ex = Ui.iconButton(x, p, R.drawable.ic_down, 40, L.p("التفاصيل", "Details"));
            ex.setOnClickListener(v -> a.toggleExpanded(m.id));
            LinearLayout.LayoutParams el = Ui.lp(dp(40), dp(40));
            el.setMarginStart(dp(6));
            body.addView(ex, el);
            Ui.add(card, body, 8);
            if (m.stockOut(now)) Ui.add(card, Ui.bold(x, L.p("⛔ نفدت الكمية — لا يوجد مخزون", "⛔ Out of stock"), 12, p.bad), 8);
            else if (m.stockOn) Ui.add(card, Ui.bold(x, (m.stockLow(now) ? L.p("⚠️ قارب على النفاد — ", "⚠️ Running low — ") : "📦 ") + stockShort(now), 12, m.stockLow(now) ? p.bad : p.muted), 8);
            card.setOnClickListener(v -> a.toggleExpanded(m.id));
            tick(now);
            return card;
        }
        Ui.add(card, body, 12);

        // ---- stock ----
        if (m.stockOn) Ui.add(card, stockBox(now), 12);
        if (m.refillOn && m.refillY > 0) Ui.add(card, refillBox(now), 8);
        if (m.restMask != 0 && m.mode != Med.MODE_PERIODIC) {
            TextView rest = Ui.text(x, L.t("😌 أيام الاستراحة: ") + Store.restLabel(m.restMask) + (m.isRestDay(now) ? L.t(" — اليوم استراحة") : ""), 12.5f, p.muted);
            Ui.add(card, rest, 8);
        }
        if (!m.notes.isEmpty()) Ui.add(card, Ui.text(x, "📝 " + L.t(m.notes), 12.5f, p.muted), 6);

        // ---- actions ----
        LinearLayout act = Ui.row(x);
        TextView take = Ui.button(x, p, "");
        take.setBackground(Ui.ripple(Ui.gradient(mc[0], mc[1], GradientDrawable.Orientation.RIGHT_LEFT, dp(16)), 0x40FFFFFF));
        take.setTextSize(14);
        take.setMinHeight(dp(46));
        bindTake(take, now);
        act.addView(take, Ui.lpw(1));
        View tog = Ui.iconButton(x, p, m.active ? R.drawable.ic_pause : R.drawable.ic_play, 46, m.active ? L.p("إيقاف التذكير", "Pause reminders") : L.p("تشغيل التذكير", "Start reminders"));
        tog.setOnClickListener(v -> { if (m.active) confirmStop(); else startFlow(); });
        act.addView(gapped(tog));
        View ed = Ui.iconButton(x, p, R.drawable.ic_edit, 46, L.t("تعديل"));
        ed.setOnClickListener(v -> a.startActivity(new Intent(a, EditActivity.class).putExtra(EditActivity.EXTRA_ID, m.id)));
        act.addView(gapped(ed));
        View ex = Ui.iconButton(x, p, expanded ? R.drawable.ic_up : R.drawable.ic_down, 46, L.p("التفاصيل", "Details"));
        ex.setOnClickListener(v -> a.toggleExpanded(m.id));
        act.addView(gapped(ex));
        Ui.add(card, act, 14);

        if (expanded) Ui.add(card, schedule(now), 12);
        tick(now);
        return card;
    }

    private View gapped(View v) {
        LinearLayout.LayoutParams l = Ui.lp(dp(46), dp(46));
        l.setMarginStart(dp(8));
        v.setLayoutParams(l);
        return v;
    }

    // ---------------- stock ----------------
    private View stockBox(long now) {
        boolean low = m.stockLow(now), noStock = m.stockOut(now);
        int tone = low || noStock ? p.bad : p.good;
        LinearLayout box = Ui.tinted(x, Pal.withAlpha(tone, p.night ? 0x26 : 0x16), 16);
        LinearLayout r1 = Ui.row(x);
        double left = m.remaining(now);
        TextView t = Ui.bold(x, noStock ? L.p("⛔ نفدت الكمية", "⛔ Out of stock") + (left > 0 ? " (" + Ui.num(left) + " " + L.t(m.unit) + ")" : "")
                : (low ? "⚠️ " : "📦 ") + L.t("المتبقي: ") + Ui.num(left) + " " + L.t(m.unit), 14, low || noStock ? p.bad : p.ink);
        r1.addView(t, Ui.lpw(1));
        TextView refill = Ui.ghost(x, p, L.t("↻ تجديد"));
        refill.setMinHeight(dp(36));
        refill.setTextSize(13);
        refill.setOnClickListener(v -> refillDialog(a, p, m, a::refresh));
        TextView log = Ui.ghost(x, p, m.stockManual ? L.p("＋ سجّل كمية", "＋ Log amount") : L.p("➕ جرعة إضافية", "➕ Extra dose"));
        log.setMinHeight(dp(36));
        log.setTextSize(13);
        log.setOnClickListener(v -> intakeDialog(a, p, m, a::refresh));
        r1.addView(log);
        LinearLayout.LayoutParams rl = Ui.lp(Ui.WRAP, Ui.WRAP);
        rl.setMarginStart(dp(6));
        r1.addView(refill, rl);
        box.addView(r1);
        if (m.stockManual) {
            double td = m.intakeToday(now);
            TextView tt = Ui.text(x, "✍️ " + L.p("عدّ يدوي • اليوم: ", "Manual count • today: ") + Ui.num(td) + " " + L.t(m.unit), 12, p.muted);
            tt.setPadding(0, dp(4), 0, 0);
            box.addView(tt);
        }
        // bar
        double full = Math.max(m.refillQty, Math.max(m.stockQty, 1));
        float frac = (float) Math.max(0, Math.min(1, left / full));
        FrameLayout bar = new FrameLayout(x);
        bar.setBackground(Ui.rounded(Pal.withAlpha(tone, 0x30), dp(6)));
        View fill = new View(x);
        fill.setBackground(Ui.rounded(tone, dp(6)));
        bar.addView(fill, new FrameLayout.LayoutParams(0, Ui.MATCH));
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, dp(8));
        bl.topMargin = dp(8);
        box.addView(bar, bl);
        bar.post(() -> {
            int w = Math.round(bar.getWidth() * frac);
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(0, w);
            va.setDuration(800);
            va.addUpdateListener(an -> { fill.getLayoutParams().width = (int) an.getAnimatedValue(); fill.requestLayout(); });
            va.start();
        });
        int d = m.daysLeft(now);
        long out = m.lastDay(now);
        String info;
        if (noStock) info = L.p("لا يوجد مخزون لهذا الدواء — اضغط «تجديد» بعد شرائه", "No stock left — tap “Refill” after buying it")
                + (m.outPaused(now) ? L.p(". تذكير الجرعات متوقف حتى التجديد.", ". Dose reminders are paused until then.") : "");
        else if (d < 0) info = m.perDay <= 0 && m.mode != Med.MODE_PERIODIC && !m.stockManual ? L.t("حدّد عدد الحبات اليومية لحساب موعد النفاد")
                : m.stockManual ? L.p("سجّل ما تأخذه ليُحسب موعد النفاد", "Log what you take to estimate the run-out date") : "";
        else if (d == 0) info = L.t("ينفد اليوم — جدّد الدواء");
        else info = L.t("يكفي ") + Store.days(d) + L.t(" (حتى ") + Store.dateShort(out) + ")" + (low ? L.t(" — اقترب موعد التجديد") : "");
        if (!info.isEmpty()) {
            TextView it = Ui.text(x, info, 12.5f, low ? p.bad : p.muted);
            it.setPadding(0, dp(6), 0, 0);
            box.addView(it);
        }
        return box;
    }

    private View refillBox(long now) {
        int d = m.refillDaysLeft(now);
        boolean due = m.refillDue(now);
        int tone = due ? (d < 0 ? p.bad : p.warn) : p.info;
        LinearLayout box = Ui.tinted(x, Pal.withAlpha(tone, p.night ? 0x26 : 0x14), 16);
        LinearLayout r = Ui.row(x);
        String when = d < 0 ? L.t("تأخّر ") + Store.days(-d) : d == 0 ? L.t("اليوم") : L.t("بعد ") + Store.days(d);
        LinearLayout tc = Ui.col(x);
        tc.addView(Ui.bold(x, L.t("🗓 موعد إحضار الدواء: ") + when, 13.5f, due ? tone : p.ink));
        tc.addView(Ui.text(x, Store.dateLong(m.refillDate()) + (m.refillEvery > 0 ? L.t(" • يتكرر") : ""), 12, p.muted));
        r.addView(tc, Ui.lpw(1));
        TextView done = Ui.ghost(x, p, L.t("✓ أحضرته"));
        done.setMinHeight(dp(36));
        done.setTextSize(13);
        done.setOnClickListener(v -> {
            Med fresh = Store.med(a, m.id);
            if (fresh == null) return;
            if (fresh.stockOn) { refillDialog(a, p, fresh, a::refresh); return; }
            fresh.refillDone();
            Store.saveMed(a, fresh);
            Ui.toast(a, fresh.refillOn ? L.t("✓ الموعد القادم ") + Store.dateShort(fresh.refillDate()) : L.t("✓ تم"));
            a.refresh();
        });
        r.addView(done);
        box.addView(r);
        return box;
    }

    /**
     * Record an amount taken (any time, with or without reminders).
     * Manual counting: it goes into the intake log. Automatic: it is an extra use on top of the schedule.
     */
    static void intakeDialog(BaseActivity a, Pal p, Med m, Runnable done) {
        long now = System.currentTimeMillis();
        LinearLayout box = Ui.col(a);
        box.addView(Ui.text(a, L.t("المتبقي الآن: ") + Ui.num(Math.round(m.remaining(now) * 2) / 2.0) + " " + L.t(m.unit)
                + (m.stockManual ? "\n" + L.p("سجّلت اليوم: ", "Logged today: ") + Ui.num(m.intakeToday(now)) + " " + L.t(m.unit) : ""), 14, p.muted));
        box.addView(Ui.label(a, p, m.stockManual ? L.p("كم أخذت؟", "How much did you take?")
                : L.p("كم أخذت إضافةً لجرعتك المعتادة؟", "How much extra did you take (on top of the usual dose)?")));
        EditText q = Ui.numberField(a, p, "1", true);
        q.setText(Ui.num(m.perDose > 0 ? m.perDose : 1));
        box.addView(q);
        double base = m.perDose > 0 ? m.perDose : 1;
        double[] quick = {base / 2, base, base * 2, base * 3};
        LinearLayout chips = Ui.row(a);
        for (double v : quick) {
            if (v <= 0 || (v < 1 && v != 0.5)) continue;
            TextView c = Ui.ghost(a, p, Ui.num(v));
            c.setMinHeight(dp(a, 36));
            c.setTextSize(13);
            c.setOnClickListener(x -> q.setText(Ui.num(v)));
            LinearLayout.LayoutParams cl = Ui.lpw(1);
            cl.setMarginEnd(dp(a, 6));
            chips.addView(c, cl);
        }
        Ui.add(box, chips, 8);
        String[] whenItems = {L.p("الآن", "Now"), L.p("قبل ساعة", "1 h ago"), L.p("صباح اليوم", "This morning")};
        final int[] when = {0};
        Ui.add(box, Ui.segmented(a, p, whenItems, 0, v -> when[0] = v), 10);
        if (!m.stockManual) Ui.add(box, Ui.text(a, L.p("الجرعات المعتادة تُخصم تلقائياً في أوقاتها؛ الجرعة الإضافية تُحفظ في سجل الدواء وتُخصم من المخزون.",
                "Usual doses are taken off automatically at their times; an extra dose is saved in the medicine's log and taken off the stock."), 12, p.muted), 8);
        android.app.AlertDialog.Builder d = Ui.dialog(a).setTitle((m.stockManual ? "✍️ " : L.p("➕ جرعة إضافية • ", "➕ Extra dose • ")) + m.title()).setView(Ui.padded(a, box))
                .setPositiveButton(L.t("حفظ"), (x, w) -> {
                    double amount = Ui.parse(q, 0);
                    Med fresh = Store.med(a, m.id);
                    if (fresh == null || amount <= 0) return;
                    long n = System.currentTimeMillis();
                    long t = when[0] == 0 ? n : when[0] == 1 ? n - 3_600_000L : Math.min(n, Med.dayStart(n) + 9 * 3_600_000L);
                    fresh.addIntake(t, amount);   // automatic counting: an extra dose on top of the schedule
                    Store.saveMed(a, fresh);
                    int dl = fresh.daysLeft(n);
                    Ui.toast(a, L.p("✓ سُجّل — المتبقي ", "✓ Logged — left ") + Ui.num(Math.round(fresh.remaining(n) * 2) / 2.0) + " " + L.t(fresh.unit)
                            + (dl >= 0 ? L.p(" • يكفي ", " • lasts ") + Store.days(dl) : ""));
                    done.run();
                })
                .setNegativeButton(L.t("إلغاء"), null);
        if (!m.intakes.isEmpty()) d.setNeutralButton(L.p("↶ تراجع عن آخر تسجيل", "↶ Undo last"), (x, w) -> {
            Med fresh = Store.med(a, m.id);
            if (fresh == null) return;
            fresh.undoIntake();
            Store.saveMed(a, fresh);
            Ui.toast(a, L.p("تم التراجع", "Undone"));
            done.run();
        });
        d.show();
    }

    private static int dp(android.content.Context c, int v) { return Ui.dp(c, v); }

    /** Refill dialog: amount bought, added to what is left (or replacing it). */
    static void refillDialog(BaseActivity a, Pal p, Med m, Runnable done) {
        LinearLayout box = Ui.col(a);
        long now = System.currentTimeMillis();
        TextView info = Ui.text(a, L.t("المتبقي الآن: ") + Ui.num(m.remaining(now)) + " " + L.t(m.unit), 14, p.muted);
        box.addView(info);
        box.addView(Ui.label(a, p, L.t("الكمية التي أحضرتها")));
        EditText q = Ui.numberField(a, p, "30", true);
        q.setText(Ui.num(m.refillQty));
        box.addView(q);
        android.widget.Switch add = Ui.toggle(a, p, L.t("إضافتها إلى المتبقي"), true, null);
        box.addView(add);
        Ui.dialog(a).setTitle(L.t("↻ تجديد ") + m.title()).setView(Ui.padded(a, box))
                .setPositiveButton(L.t("تجديد"), (d, w) -> {
                    double amount = Ui.parse(q, m.refillQty);
                    Med fresh = Store.med(a, m.id);
                    if (fresh == null) return;
                    fresh.refill(amount, add.isChecked(), System.currentTimeMillis());
                    if (fresh.refillOn && fresh.refillDue(System.currentTimeMillis())) fresh.refillDone();
                    if (amount > 0) fresh.refillQty = amount;
                    Store.saveMed(a, fresh);
                    long n = System.currentTimeMillis();
                    Ui.toast(a, L.t("✓ تم التجديد — المتبقي ") + Ui.num(fresh.remaining(n)) + " " + L.t(fresh.unit)
                            + (fresh.daysLeft(n) > 0 ? L.t(" ويكفي ") + Store.days(fresh.daysLeft(n)) : ""));
                    done.run();
                })
                .setNegativeButton(L.t("إلغاء"), null).show();
    }

    // ---------------- take button ----------------
    private void bindTake(TextView take, long now) {
        boolean ringingNow = RingService.isRinging(RingService.KIND_MED, m.id);
        if (!ringingNow && m.stockOn && m.stockOut(now)) {
            take.setText(L.p("↻  جدّدت الدواء", "↻  I refilled it"));
            take.setOnClickListener(v -> refillDialog(a, p, m, a::refresh));
        } else if (!m.active) {
            take.setText(L.t("▶  بدء التذكير"));
            take.setOnClickListener(v -> startFlow());
        } else if (m.finished()) {
            take.setText(L.t("↻  بدء يوم جديد"));
            take.setOnClickListener(v -> startFlow());
        } else if (m.isCalendar() && doneForNow() && m.latestPending() == null && !ringingNow) {
            take.setText(m.mode == Med.MODE_DAILY ? L.t("✓  أُخذت اليوم") : L.t("✓  أُخذت الجرعة"));
            take.setAlpha(0.6f);
            take.setOnClickListener(v -> Ui.toast(a, L.t("تم تسجيل الجرعة. الموعد القادم ") + Store.dayName(m.nextAt) + " " + Store.clock(m.nextAt)));
        } else {
            Med.Entry target = m.takeTarget(now);
            if (ringingNow) take.setText(L.t("✓  أخذتها (يرن الآن)"));
            else if (target != null) take.setText(L.t("✓  أخذت جرعة ") + (m.mode == Med.MODE_PERIODIC ? Store.dayName(target.t) + " " : "") + Store.clock(target.t));
            else take.setText(L.t("✓  أخذتها الآن"));
            take.setOnClickListener(v -> { takeNow(); celebrate(take); });
        }
    }

    private void celebrate(View v) {
        v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).withEndAction(() ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new android.view.animation.OvershootInterpolator(3)).start()).start();
    }

    private boolean doneForNow() {
        if (m.nextAt == 0 || m.log.isEmpty()) return false;
        Med.Entry e = m.log.get(m.log.size() - 1);
        return e.s == Med.TAKEN && e.a >= m.prevCal(m.nextAt) - m.earlyGap() && m.nextAt - System.currentTimeMillis() > m.earlyGap();
    }

    private void takeNow() {
        Med fresh = Store.med(a, m.id);
        if (fresh == null) return;
        if (RingService.isRinging(RingService.KIND_MED, fresh.id)) {
            RingService.send(a, RingService.ACTION_TAKEN, RingService.KIND_MED, fresh.id);
            a.refreshSoon();
            return;
        }
        long now = System.currentTimeMillis();
        fresh.taken(now, now);
        Store.saveMed(a, fresh);
        Ui.toast(a, "✓ " + (Store.firstName(a).isEmpty() ? "" : L.t("أحسنت يا ") + Store.firstName(a) + " — ")
                + (fresh.nextAt > 0 ? L.t("الجرعة التالية ") + Store.dayName(fresh.nextAt) + " " + Store.clock(fresh.nextAt) : L.t("اكتملت جرعات اليوم")));
        a.refresh();
    }

    void startFlow() {
        if (m.isCalendar()) {
            Med fresh = Store.med(a, m.id);
            long now = System.currentTimeMillis();
            fresh.start(now, now);
            Store.saveMed(a, fresh);
            Ui.toast(a, L.t("✓ تم التشغيل — التنبيه ") + Store.dayName(fresh.nextAt) + " " + Store.clock(fresh.nextAt));
            a.refresh();
            return;
        }
        Ui.dialog(a).setTitle(L.t("بدء تذكير ") + m.title())
                .setMessage(L.t("متى الجرعة الأولى؟ سيُحسب كل تنبيه بعدها كل ") + Store.intervalWords(m.interval) + ".")
                .setPositiveButton(L.t("أخذتها الآن"), (d, w) -> startAt(System.currentTimeMillis()))
                .setNeutralButton(L.t("اختيار وقت…"), (d, w) -> {
                    Calendar cal = Calendar.getInstance();
                    new TimePickerDialog(a, p.dialogTheme(), (tp, hh, mm) -> {
                        Calendar c = Calendar.getInstance();
                        c.set(Calendar.HOUR_OF_DAY, hh); c.set(Calendar.MINUTE, mm); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
                        startAt(c.getTimeInMillis());
                    }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show();
                })
                .setNegativeButton(L.t("إلغاء"), null).show();
    }

    private void startAt(long t) {
        Med fresh = Store.med(a, m.id);
        if (fresh == null) return;
        long now = System.currentTimeMillis();
        fresh.start(t, now);
        Store.saveMed(a, fresh);
        Ui.toast(a, fresh.nextAt > 0 ? L.t("✓ تم التشغيل — التنبيه القادم ") + Store.clock(fresh.nextAt) : L.t("كل مواعيد اليوم مرّت — اختر وقتاً أحدث"));
        a.refresh();
    }

    private void confirmStop() {
        Ui.dialog(a).setTitle(L.t("إيقاف تذكير ") + m.title() + L.t("؟"))
                .setMessage(L.t("سيبقى محفوظاً ويمكنك تشغيله لاحقاً. حساب المخزون يستمر."))
                .setPositiveButton(L.t("إيقاف"), (d, w) -> {
                    Med fresh = Store.med(a, m.id);
                    if (fresh == null) return;
                    fresh.stop();
                    Store.saveMed(a, fresh);
                    a.refresh();
                })
                .setNegativeButton(L.t("إلغاء"), null).show();
    }

    // ---------------- per-second update ----------------
    void tick(long now) {
        boolean ringingNow = RingService.isRinging(RingService.KIND_MED, m.id);
        int[] mc = {Store.ui(m.color), Store.uiDark(m.color)};
        boolean outPaused = !ringingNow && m.outPaused(now);
        if (ringingNow) badge(badge, L.t("🔔 يرن الآن"), Pal.withAlpha(p.bad, 0x26), p.bad);
        else if (outPaused) badge(badge, L.p("⛔ نفدت الكمية", "⛔ Out of stock"), Pal.withAlpha(p.bad, 0x22), p.bad);
        else if (!m.active) badge(badge, L.t("متوقف"), p.night ? 0xFF2A3338 : 0xFFEFF2F2, p.muted);
        else if (m.finished()) badge(badge, L.t("✓ مكتمل"), Pal.withAlpha(p.good, 0x22), p.good);
        else if (m.isRestDay(now) && m.mode == Med.MODE_DAILY) badge(badge, L.t("😌 استراحة"), Pal.withAlpha(p.info, 0x22), p.info);
        else badge(badge, L.t("● نشط"), Pal.withAlpha(mc[0], 0x22), p.night ? Pal.blend(mc[0], 0xFFFFFFFF, 0.3f) : mc[1]);

        boolean noStock = !ringingNow && m.stockOut(now);
        boolean idle = noStock && (outPaused || !m.active) || !m.active;
        ringBox.setVisibility(idle ? View.GONE : View.VISIBLE);           // nothing to count down: just say why
        countdown.setVisibility(idle ? View.GONE : View.VISIBLE);
        if (idle) {
            caption.setText(noStock ? L.p("لا يوجد مخزون", "No stock left") : L.t("التذكير متوقف"));
            next.setText(noStock ? (outPaused ? L.p("جدّد الكمية ليعود التذكير", "Refill to resume reminders") : L.p("جدّد الكمية بعد شرائه", "Refill after buying it"))
                    : L.t("اضغط «بدء التذكير» للتشغيل"));
        } else if (m.finished()) {
            ring.setProgress(1);
            pct.setText("✓");
            caption.setText(L.t("أحسنت!"));
            countdown.setText(L.t("اكتمل اليوم"));
            countdown.setTextSize(compact ? 16 : 22);
            int taken = 0;
            for (Med.Entry e : m.log) if (e.s == Med.TAKEN) taken++;
            next.setText(L.t("أُخذت ") + taken + L.t(" من ") + (m.count + 1) + L.t(" جرعات"));
        } else {
            long target = m.nextAt;
            long prev = m.isCalendar() ? m.prevCal(target) : (m.lastDoseAt > 0 && m.lastDoseAt < target ? m.lastDoseAt : target - m.ivMs());
            float pr = (float) (now - prev) / Math.max(1f, target - prev);
            ring.setProgress(pr);
            pct.setText(Math.round(Math.max(0, Math.min(1, pr)) * 100) + "%");
            String cd = Store.countdown(target - now);
            countdown.setTextSize(compact ? (cd.length() > 9 ? 15 : 19) : cd.length() > 9 ? 21 : 28);
            countdown.setText(cd);
            if (m.mode == Med.MODE_PERIODIC) {
                caption.setText(L.t("الجرعة القادمة بعد"));
                next.setText("⏰ " + Store.dateShort(target) + " • " + Store.clock(target));
            } else if (m.mode == Med.MODE_DAILY) {
                caption.setText(L.t("الجرعة اليومية بعد"));
                next.setText("⏰ " + Store.dayName(target) + " " + Store.clock(target));
            } else {
                caption.setText(m.nextK == 0 ? L.t("الجرعة الأولى بعد") : L.t("الجرعة التالية بعد"));
                next.setText("⏰ " + Store.clock(target) + "  •  " + Store.doseLabel(m, m.nextK));
            }
        }
    }

    private void badge(TextView t, String s, int bg, int fg) {
        t.setText(s);
        t.setTextColor(fg);
        t.setBackground(Ui.rounded(bg, dp(12)));
    }

    // ---------------- schedule (expanded) ----------------
    private View schedule(long now) {
        LinearLayout box = Ui.col(x);
        View div = new View(x);
        div.setBackgroundColor(p.line);
        box.addView(div, Ui.lp(Ui.MATCH, dp(1)));
        int[] mc = {Store.ui(m.color), Store.uiDark(m.color)};
        if (m.isCalendar()) {
            box.addView(Ui.sectionTitle(x, p, L.t("آخر الجرعات")));
            if (m.log.isEmpty()) row(box, mc, 0, L.t("لم تُسجَّل جرعات بعد"), "", "");
            for (int i = m.log.size() - 1; i >= 0 && i >= m.log.size() - 7; i--) {
                Med.Entry e = m.log.get(i);
                row(box, mc, e.s == Med.TAKEN ? 1 : e.s == Med.MISSED ? 3 : 2, Store.dateShort(e.t), Store.clock(e.t),
                        e.s == Med.TAKEN ? L.t("أُخذت ") + Store.clock(e.a) : e.s == Med.MISSED ? L.t("لم تُؤكَّد") : L.t("بانتظارك"));
            }
            if (m.active && m.nextAt > 0) {
                row(box, mc, 2, L.t("القادمة • ") + Store.dayName(m.nextAt), Store.clock(m.nextAt), "");
                long n2 = m.nextCal(m.nextAt + Med.MIN), n3 = m.nextCal(n2 + Med.MIN);
                row(box, mc, 0, Store.dateShort(n2), Store.clock(n2), "");
                row(box, mc, 0, Store.dateShort(n3), Store.clock(n3), "");
            }
        } else {
            box.addView(Ui.sectionTitle(x, p, L.t("جدول اليوم")));
            for (Med.Entry e : m.log) {
                String sub = e.s == Med.TAKEN ? (e.a != e.t ? L.t("أُخذت ") + Store.clock(e.a) : L.t("أُخذت")) : e.s == Med.MISSED ? L.t("لم تُؤكَّد") : L.t("بانتظارك");
                row(box, mc, e.s == Med.TAKEN ? 1 : e.s == Med.MISSED ? 3 : 2, e.k == 0 ? L.t("الجرعة الأولى") : L.t("التنبيه ") + e.k, Store.clock(e.t), sub);
            }
            if (m.active) for (int k = m.nextK; k <= m.count; k++) {
                long t = m.plannedTime(k);
                if (t == 0) break;
                row(box, mc, k == m.nextK ? 2 : 0, k == 0 ? L.t("الجرعة الأولى") : L.t("التنبيه ") + k, Store.clock(t), k == m.nextK ? L.t("التالية") : "");
            }
            if (m.active && m.resync && !m.finished()) {
                TextView h = Ui.text(x, L.t("المواعيد القادمة تتحرك تلقائياً حسب وقت أخذك للجرعة."), 12, p.muted);
                h.setPadding(dp(4), dp(6), dp(4), 0);
                box.addView(h);
            }
        }
        // extra doses (automatic counting) / every logged dose (manual counting)
        box.addView(Ui.sectionTitle(x, p, m.stockManual ? L.p("الكميات المسجّلة", "Logged amounts") : L.p("الجرعات الإضافية", "Extra doses")));
        if (m.intakes.isEmpty()) row(box, mc, 0, m.stockManual ? L.p("لم تسجّل شيئاً بعد", "Nothing logged yet") : L.p("لا توجد جرعات إضافية", "No extra doses"), "", "");
        for (int i = m.intakes.size() - 1; i >= 0 && i >= m.intakes.size() - 5; i--) {
            long[] e = m.intakes.get(i);
            double q = e[1] / 1000.0;
            row(box, mc, q < 0 ? 3 : 1, Store.dateShort(e[0]),
                    Store.clock(e[0]), (q > 0 && !m.stockManual ? "+" : "") + Ui.num(q) + " " + L.t(m.unit)
                            + (m.stockManual ? "" : q < 0 ? L.p(" (أقل من المعتاد)", " (less than usual)") : L.p(" جرعة إضافية", " extra")));
        }
        TextView extra = Ui.ghost(x, p, m.stockManual ? L.p("✍️ سجّل كمية أخذتها", "✍️ Log an amount") : L.p("➕ أخذت جرعة إضافية", "➕ I took an extra dose"));
        extra.setTextSize(13);
        extra.setOnClickListener(v -> intakeDialog(a, p, m, a::refresh));
        Ui.add(box, extra, 8);
        LinearLayout r = Ui.row(x);
        if (m.active) {
            TextView fix = Ui.ghost(x, p, L.t("🕒 أخذتها في وقت آخر…"));
            fix.setTextSize(13);
            fix.setOnClickListener(v -> fixLastDose());
            r.addView(fix, Ui.lpw(1));
        }
        TextView test = Ui.ghost(x, p, L.t("🔔 تجربة النغمة"));
        test.setTextSize(13);
        test.setOnClickListener(v -> RingService.ring(a, RingService.KIND_MED, m.id, false, true));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        if (m.active) tl.setMarginStart(dp(8));
        r.addView(test, tl);
        Ui.add(box, r, 10);
        return box;
    }

    /** state: 0 future, 1 taken, 2 next/pending, 3 missed */
    private void row(LinearLayout box, int[] mc, int state, String label, String time, String sub) {
        LinearLayout row = Ui.row(x);
        row.setPadding(dp(10), dp(6), dp(10), dp(6));
        row.setBackground(state == 2 ? Ui.rounded(Pal.withAlpha(mc[0], 0x1F), dp(12)) : null);
        TextView dot = Ui.bold(x, state == 1 ? "✓" : state == 2 ? "●" : state == 3 ? "!" : "", 11, 0xFFFFFFFF);
        dot.setGravity(Gravity.CENTER);
        GradientDrawable d = Ui.oval(state == 1 ? mc[0] : state == 2 ? mc[1] : state == 3 ? p.bad : 0x00000000);
        if (state == 0) d.setStroke(dp(2), p.line);
        dot.setBackground(d);
        row.addView(dot, Ui.lp(dp(22), dp(22)));
        LinearLayout tx = Ui.col(x);
        tx.addView(Ui.text(x, label, 14, state == 1 ? p.muted : p.ink));
        if (!sub.isEmpty()) tx.addView(Ui.text(x, sub, 11.5f, state == 3 ? p.bad : p.muted));
        LinearLayout.LayoutParams l = Ui.lpw(1);
        l.setMarginStart(dp(10));
        row.addView(tx, l);
        row.addView(Ui.text(x, time, 14, state == 2 ? (p.night ? p.ink : mc[1]) : p.muted));
        box.addView(row);
    }

    private void fixLastDose() {
        Calendar cal = Calendar.getInstance();
        TimePickerDialog d = new TimePickerDialog(a, p.dialogTheme(), (tp, hh, mm) -> {
            Med fresh = Store.med(a, m.id);
            if (fresh == null) return;
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, hh); c.set(Calendar.MINUTE, mm); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            long now = System.currentTimeMillis(), t = c.getTimeInMillis();
            if (t > now) t -= Med.DAY;
            if (fresh.log.isEmpty()) fresh.taken(t, now); else fresh.setLastTaken(t, now);
            Store.saveMed(a, fresh);
            Ui.toast(a, fresh.nextAt > 0 ? L.t("✓ تم تعديل المواعيد — الجرعة التالية ") + Store.clock(fresh.nextAt) : L.t("✓ تم التعديل"));
            a.refresh();
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false);
        d.setTitle(L.t("متى أخذت آخر جرعة من ") + m.title() + L.t("؟"));
        d.show();
    }
}
