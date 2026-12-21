package com.mahmoud.mhm;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;

/**
 * Home (v10): medicine stock (what's left, when it runs out, as charts), one blood-pressure card
 * (latest, comparison, trend, PDF), and optional blocks the user can show below (labs, doses, …).
 */
final class HomeView {
    private HomeView() {}

    /** One indicator for the dashboard. */
    static final class Ind {
        String emoji, title, value, unit, when;
        Health.Assess a;
        Ind(String emoji, String title) { this.emoji = emoji; this.title = title; }
    }

    static void build(MainActivity a, LinearLayout body) {
        Pal p = a.p;
        long now = System.currentTimeMillis();
        Labs.female = Store.sex(a) == Health.FEMALE;
        View pendingHalf = null;
        for (Sections.S s : Sections.load(a, def(a))) {
            if (s.hidden) continue;
            View v;
            boolean tile = false;
            switch (s.id) {
                case "stock": v = stockCard(a, p, now, s.big); break;
                case "bp": v = bpCard(a, p, now, s.big); break;
                case "labs": v = LabsView.card(a, p, s.big); break;
                case "today": v = today(a, p, now, s.big); break;
                case "water": v = waterTile(a, p); tile = true; break;
                case "steps": v = stepsTile(a, p); tile = true; break;
                case "adherence": v = adherenceTile(a, p, now); tile = true; break;
                case "diary": if (!Care.hivesOn(a)) continue; v = diaryTile(a, p, now); tile = true; break;
                case "emergency": v = emergencyTile(a, p); tile = true; break;
                case "profile": v = profileCard(a, p, s.big); break;
                default: continue;
            }
            if (tile && !s.big) {           // small tiles sit two per row
                if (pendingHalf == null) { pendingHalf = v; continue; }
                LinearLayout row = Ui.row(a);
                row.addView(pendingHalf, Ui.lpw(1));
                row.addView(gap(a));
                row.addView(v, Ui.lpw(1));
                grid(a, body, row);
                pendingHalf = null;
                continue;
            }
            if (pendingHalf != null) { flushHalf(a, body, pendingHalf); pendingHalf = null; }
            if (tile) grid(a, body, v); else Ui.addCard(body, v);
        }
        if (pendingHalf != null) flushHalf(a, body, pendingHalf);
        body.addView(Sections.button(a, p, def(a), a::refresh));
    }

    /** Home blocks: id, name, default size, default hidden. Key "home10": v10 starts from the new layout. */
    /** The hives diary block only exists for people who added urticaria to their allergies/conditions. */
    static Sections.Def def(android.content.Context c) {
        Sections.Def d = defAll();
        if (Care.hivesOn(c)) return d;
        ArrayList<Integer> keep = new ArrayList<>();
        for (int i = 0; i < d.ids.length; i++) if (!d.ids[i].equals("diary")) keep.add(i);
        String[] ids = new String[keep.size()], names = new String[keep.size()];
        boolean[] big = new boolean[keep.size()], hid = new boolean[keep.size()];
        for (int k = 0; k < keep.size(); k++) { int i = keep.get(k); ids[k] = d.ids[i]; names[k] = d.names[i]; big[k] = d.big[i]; hid[k] = d.hidden[i]; }
        return new Sections.Def(d.key, ids, names, big, hid);
    }

    private static Sections.Def defAll() { return new Sections.Def("home10",
            new String[]{"stock", "bp", "labs", "today", "water", "steps", "diary", "emergency", "profile"},
            new String[]{L.p("💊 مخزون أدويتي", "💊 My medicine stock"), L.p("🩺 ضغط الدم", "🩺 Blood pressure"),
                    L.p("🧪 التحاليل والمقارنات", "🧪 Lab tests & comparisons"), L.p("⏰ جرعات اليوم", "⏰ Today's doses"),
                    L.p("💧 الماء", "💧 Water"), L.p("👣 الخطوات", "👣 Steps"),
                    L.p("📔 مفكرة الشرى", "📔 Hives diary"), L.p("🚑 بطاقة الطوارئ", "🚑 Emergency card"), L.p("📋 ملفي الطبي", "📋 Medical profile")},
            new boolean[]{true, true, false, false, false, false, false, false, false},
            new boolean[]{false, false, false, true, true, true, true, true, true}); }

    // =====================================================================================
    // Medicine stock: what's left of each medicine and when it runs out
    // =====================================================================================

    private static int urgency(Pal p, Med m, int d) {
        if (d < 0) return p.muted;
        if (d <= Math.max(1, m.alertDays)) return p.bad;
        if (d <= Math.max(7, m.alertDays * 2)) return p.warn;
        return p.good;
    }

    /** Medicines chosen to appear on the home screen (all by default). */
    static boolean onHome(android.content.Context c, Med m) {
        return !Store.prefs(c).getStringSet("home_hide_meds", new java.util.HashSet<String>()).contains(String.valueOf(m.id));
    }

    private static ArrayList<Med> homeMeds(MainActivity a) {
        ArrayList<Med> out = new ArrayList<>();
        for (Med m : Store.meds(a)) if (onHome(a, m)) out.add(m);
        return out;
    }

    /** Pick which medicines / vitamins show on the home screen. */
    static void chooseHomeMeds(MainActivity a) {
        ArrayList<Med> all = Store.meds(a);
        if (all.isEmpty()) return;
        String[] items = new String[all.size()];
        boolean[] on = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            Med m = all.get(i);
            items[i] = (m.kind == Med.KIND_VITAMIN ? "🍊 " : "💊 ") + m.title() + (m.person.isEmpty() ? "" : "  👤 " + m.person);
            on[i] = onHome(a, m);
        }
        Ui.dialog(a).setTitle(L.p("ما يظهر في الشاشة الرئيسية", "Shown on the home screen"))
                .setMultiChoiceItems(items, on, (d, w, v) -> on[w] = v)
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    java.util.HashSet<String> hide = new java.util.HashSet<>();
                    for (int i = 0; i < all.size(); i++) if (!on[i]) hide.add(String.valueOf(all.get(i).id));
                    Store.prefs(a).edit().putStringSet("home_hide_meds", hide).commit();
                    a.refresh();
                })
                .setNeutralButton(L.p("الأدوية فقط", "Medicines only"), (d, w) -> {
                    java.util.HashSet<String> hide = new java.util.HashSet<>();
                    for (Med m : all) if (m.kind == Med.KIND_VITAMIN) hide.add(String.valueOf(m.id));
                    Store.prefs(a).edit().putStringSet("home_hide_meds", hide).commit();
                    a.refresh();
                })
                .setNegativeButton(L.t("إلغاء"), null).show();
    }

    /** Order chosen by dragging (ids); medicines not in it go after, by days left. */
    private static ArrayList<Med> trackedSorted(MainActivity a, ArrayList<Med> meds, long now) {
        ArrayList<Med> t = new ArrayList<>();
        for (Med m : meds) if (m.stockOn) t.add(m);
        java.util.Collections.sort(t, (x, y) -> {
            int dx = x.daysLeft(now), dy = y.daysLeft(now);
            if (dx < 0) dx = Integer.MAX_VALUE;
            if (dy < 0) dy = Integer.MAX_VALUE;
            return Integer.compare(dx, dy);
        });
        String saved = Store.prefs(a).getString("home_med_order", "");
        if (saved.isEmpty()) return t;
        ArrayList<Med> out = new ArrayList<>();
        for (String id : saved.split(","))
            for (Med m : t) if (String.valueOf(m.id).equals(id) && !out.contains(m)) out.add(m);
        for (Med m : t) if (!out.contains(m)) out.add(m);
        return out;
    }

    private static final String[] DAYS_AR = {"الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
    private static final String[] DAYS_EN = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};

    /** "السبت 20/12" — weekday, then day/month. */
    static String dayDate(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        int w = c.get(Calendar.DAY_OF_WEEK) - 1;
        return (L.en() ? DAYS_EN[w] : DAYS_AR[w]) + " " + c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1);
    }

    /** One card: per medicine a ring for what's left and a ring for the days left, with the run-out day. Drag to reorder. */
    private static View stockCard(MainActivity a, Pal p, long now, boolean big) {
        LinearLayout c = Ui.card(a, p);
        ArrayList<Med> all = Store.meds(a), shown = homeMeds(a);
        ArrayList<Med> tracked = trackedSorted(a, shown, now);
        LinearLayout tr = Ui.row(a);
        tr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.bold(a, L.p("💊 مخزون أدويتي", "💊 My medicine stock"), 17, p.ink));
        int low = 0;
        int outN = 0;
        for (Med m : tracked) { if (m.stockOut(now)) outN++; else if (m.stockLow(now)) low++; }
        tc.addView(Ui.text(a, all.isEmpty() ? L.p("لم تُسجّل أي دواء بعد", "No medicines yet")
                : L.p(tracked.size() + " متابَع", tracked.size() + " tracked")
                + (outN > 0 ? L.p(" • ⛔ " + outN + " نفدت كميته", " • ⛔ " + outN + " out of stock") : "")
                + (low > 0 ? L.p(" • ⚠️ " + low + " قارب على النفاد", " • ⚠️ " + low + " running low") : "")
                + (outN == 0 && low == 0 ? L.p(" • ✓ المخزون جيد", " • ✓ stock is fine") : ""), 12, outN + low > 0 ? p.bad : p.muted));
        tr.addView(tc, Ui.lpw(1));
        if (!all.isEmpty()) {
            TextView pick = Ui.roundIcon(a, p, "☰", 36);
            pick.setOnClickListener(v -> chooseHomeMeds(a));
            tr.addView(pick);
            tr.addView(gap(a));
        }
        TextView add = Ui.roundIcon(a, p, "+", 36);
        add.setOnClickListener(v -> a.startActivity(new Intent(a, EditActivity.class)));
        tr.addView(add);
        c.addView(tr);

        if (all.isEmpty()) {
            Ui.add(c, Ui.text(a, L.p("أضف دواءك الأول، وفعّل «تتبّع الكمية» لترى هنا كم بقي منه ومتى سينفد.",
                    "Add your first medicine and turn on “Track quantity” to see here how much is left and when it runs out."), 13, p.muted), 10);
            TextView b = Ui.button(a, p, L.t("＋  إضافة دواء"));
            b.setOnClickListener(v -> a.startActivity(new Intent(a, EditActivity.class)));
            Ui.add(c, b, 12);
            return c;
        }
        if (!tracked.isEmpty()) {
            // legend
            LinearLayout lg = Ui.row(a);
            lg.addView(Ui.text(a, L.p("💊 الحبات المتبقية   •   📅 الأيام المتبقية", "💊 Pills left   •   📅 Days left")
                    + (tracked.size() > 1 ? L.p("   •   اسحب ⠿ للترتيب", "   •   drag ⠿ to reorder") : ""), 11, p.muted));
            Ui.add(c, lg, 8);
            LinearLayout list = Ui.col(a);
            int n = big ? tracked.size() : Math.min(8, tracked.size());
            for (int i = 0; i < n; i++) {
                View row = medRow(a, p, tracked.get(i), now, i);
                LinearLayout.LayoutParams rl = Ui.lp(Ui.MATCH, Ui.WRAP);
                rl.topMargin = Ui.dp(a, 6);
                list.addView(row, rl);
            }
            c.addView(list);
            enableDrag(a, p, list);
            if (n < tracked.size()) {
                TextView more = Ui.ghost(a, p, L.p("عرض الكل (" + tracked.size() + ")", "Show all (" + tracked.size() + ")"));
                more.setTextSize(12.5f);
                more.setOnClickListener(v -> a.setTab(MainActivity.TAB_MEDS, true));
                Ui.add(c, more, 6);
            }
        }
        ArrayList<Med> untracked = new ArrayList<>();
        for (Med m : shown) if (!m.stockOn) untracked.add(m);
        if (!untracked.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Med m : untracked) sb.append(sb.length() > 0 ? "، " : "").append(m.title());
            TextView u = Ui.text(a, "📦 " + L.p("بدون تتبّع كمية: ", "Not tracked: ") + sb + L.p(" — اضغط للتفعيل", " — tap to turn on"), 11.5f, p.muted);
            u.setBackground(Ui.rounded(p.accentSoft, Ui.dp(a, 12)));
            u.setPadding(Ui.dp(a, 12), Ui.dp(a, 7), Ui.dp(a, 12), Ui.dp(a, 7));
            u.setOnClickListener(v -> {
                if (untracked.size() == 1) a.startActivity(new Intent(a, EditActivity.class).putExtra(EditActivity.EXTRA_ID, untracked.get(0).id));
                else {
                    String[] items = new String[untracked.size()];
                    for (int k = 0; k < items.length; k++) items[k] = untracked.get(k).title();
                    Ui.dialog(a).setTitle(L.p("اختر الدواء", "Choose a medicine")).setItems(items, (d, w) ->
                            a.startActivity(new Intent(a, EditActivity.class).putExtra(EditActivity.EXTRA_ID, untracked.get(w).id))).show();
                }
            });
            Ui.add(c, u, 10);
        }
        return c;
    }

    /** Drag rows by the ⠿ handle (or a long press) to reorder; the order is remembered. */
    private static void enableDrag(MainActivity a, Pal p, LinearLayout list) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            row.setOnDragListener((target, e) -> {
                View dragged = (View) e.getLocalState();
                if (dragged == null || dragged.getParent() != list) return false;
                switch (e.getAction()) {
                    case android.view.DragEvent.ACTION_DRAG_STARTED: return true;
                    case android.view.DragEvent.ACTION_DRAG_ENTERED:
                        if (target != dragged) {
                            int to = list.indexOfChild(target);
                            list.removeView(dragged);
                            list.addView(dragged, to);
                        }
                        return true;
                    case android.view.DragEvent.ACTION_DROP: return true;
                    case android.view.DragEvent.ACTION_DRAG_ENDED:
                        dragged.setAlpha(1f);
                        if (target == dragged) saveOrder(a, list);
                        return true;
                    default: return true;
                }
            });
        }
    }

    private static void saveOrder(MainActivity a, LinearLayout list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.getChildCount(); i++) {
            Object tag = list.getChildAt(i).getTag();
            if (tag != null) sb.append(sb.length() > 0 ? "," : "").append(tag);
        }
        // keep medicines not shown right now (hidden / beyond the first rows) after these
        String old = Store.prefs(a).getString("home_med_order", "");
        String now = "," + sb + ",";
        for (String id : old.split(",")) if (!id.isEmpty() && !now.contains("," + id + ",")) sb.append(",").append(id);
        Store.prefs(a).edit().putString("home_med_order", sb.toString()).apply();
    }

    private static void startDrag(View row) {
        android.content.ClipData data = android.content.ClipData.newPlainText("med", String.valueOf(row.getTag()));
        View.DragShadowBuilder shadow = new View.DragShadowBuilder(row);
        row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        if (android.os.Build.VERSION.SDK_INT >= 24) row.startDragAndDrop(data, shadow, row, 0);
        else row.startDrag(data, shadow, row, 0);
        row.setAlpha(0.35f);
    }

    /** A small ring with a number in the middle and a caption under it. */
    private static View ring(MainActivity a, Pal p, float frac, int col, String value, String caption) {
        LinearLayout box = Ui.col(a);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout f = new FrameLayout(a);
        RingView ring = new RingView(a);
        ring.setColors(col, Pal.darker(col, 0.25f), Pal.withAlpha(col, 0x26));
        ring.setProgress(Math.max(0f, Math.min(1f, frac)));
        f.addView(ring, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        TextView v = Ui.black(a, value, value.length() > 3 ? 10 : 12, col);
        v.setGravity(Gravity.CENTER);
        f.addView(v, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        box.addView(f, Ui.lp(Ui.dp(a, 44), Ui.dp(a, 44)));
        TextView cap = Ui.text(a, caption, 9.5f, p.muted);
        cap.setGravity(Gravity.CENTER);
        cap.setSingleLine(true);
        box.addView(cap, Ui.lp(Ui.dp(a, 52), Ui.WRAP));
        return box;
    }

    private static View medRow(MainActivity a, Pal p, Med m, long now, int index) {
        int d = m.daysLeft(now);
        int col = urgency(p, m, d);
        double left = m.remaining(now);
        double full = Math.max(m.refillQty, Math.max(m.stockQty, 1));
        LinearLayout r = Ui.row(a);
        r.setTag(m.id);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(a, 4), Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6));
        r.setBackground(Ui.rounded(Pal.withAlpha(col, p.night ? 0x1E : 0x10), Ui.dp(a, 16)));
        // drag handle
        TextView h = Ui.bold(a, "⠿", 18, p.muted);
        h.setGravity(Gravity.CENTER);
        h.setOnTouchListener((v, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) { startDrag(r); return true; }
            return false;
        });
        r.addView(h, Ui.lp(Ui.dp(a, 24), Ui.dp(a, 44)));
        // two rings: pills left, days left
        String pills = Ui.num(Math.round(left * 2) / 2.0);
        r.addView(ring(a, p, (float) (left / full), col, pills, L.t(m.unit)));
        r.addView(ring(a, p, d < 0 ? 0f : Math.min(1f, d / 30f), col, d < 0 ? "—" : String.valueOf(d), L.p("يوم", d == 1 ? "day" : "days")));
        // name + run-out day
        LinearLayout tc = Ui.col(a);
        TextView nm = Ui.bold(a, m.title(), 14, p.ink);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tc.addView(nm);
        if (!m.person.isEmpty()) {
            TextView ps = Ui.text(a, "👤 " + m.person, 11, p.muted);
            ps.setSingleLine(true);
            tc.addView(ps);
        }
        String when = d < 0 ? (m.stockManual ? L.p("سجّل ما تأخذه", "Log intake") : L.p("حدّد الاستهلاك", "Set daily use"))
                : m.stockOut(now) ? L.p("⛔ نفدت الكمية", "⛔ Out of stock")
                : d == 0 ? L.p("⚠️ ينفد اليوم", "⚠️ Runs out today")
                : L.p("يكفي حتى ", "Lasts until ") + dayDate(m.lastDay(now));
        TextView wt = Ui.bold(a, when, 12, d >= 0 && d <= Math.max(7, m.alertDays * 2) ? col : p.muted);
        wt.setSingleLine(true);
        wt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tc.addView(wt);
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(Ui.dp(a, 8));
        r.addView(tc, tl);
        // quick actions
        LinearLayout act = Ui.col(a);
        TextView log = Ui.roundIcon(a, p, "✍", 30);
        log.setOnClickListener(v -> MedCard.intakeDialog(a, p, m, a::refresh));
        act.addView(log);
        TextView ref = Ui.roundIcon(a, p, "↻", 30);
        LinearLayout.LayoutParams rl = Ui.lp(Ui.dp(a, 30), Ui.dp(a, 30));
        rl.topMargin = Ui.dp(a, 4);
        ref.setLayoutParams(rl);
        ref.setOnClickListener(v -> MedCard.refillDialog(a, p, m, a::refresh));
        act.addView(ref);
        r.addView(act);
        r.setOnClickListener(v -> a.openMed(m));
        r.setOnLongClickListener(v -> { startDrag(r); return true; });
        Ui.pressable(r);
        if (Ui.motion) {
            r.setAlpha(0f);
            r.setTranslationY(Ui.dp(a, 12));
            r.animate().alpha(1f).translationY(0).setStartDelay(80L + index * 60L).setDuration(380).start();
        }
        return r;
    }

    // =====================================================================================
    // Blood pressure: one card — latest, comparison, chart, recent readings, PDF
    // =====================================================================================

    private static View bpCard(MainActivity a, Pal p, long now, boolean big) {
        LinearLayout c = Ui.card(a, p);
        ArrayList<Health.Bp> bs = new ArrayList<>();
        for (Health.Bp b : Store.bps(a)) if (b.sys > 0 && b.dia > 0) bs.add(b);
        LinearLayout tr = Ui.row(a);
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.bold(a, L.p("🩺 ضغط الدم", "🩺 Blood pressure"), 18, p.ink));
        tc.addView(Ui.text(a, bs.isEmpty() ? L.p("لا توجد قراءات بعد", "No readings yet") : L.p(bs.size() + " قراءة محفوظة", bs.size() + " saved readings"), 12.5f, p.muted));
        tr.addView(tc, Ui.lpw(1));
        TextView add = Ui.roundIcon(a, p, "+", 40);
        add.setOnClickListener(v -> a.health.addBp());
        tr.addView(add);
        c.addView(tr);

        if (bs.isEmpty()) {
            Ui.add(c, Ui.text(a, L.p("سجّل الانقباضي والانبساطي (ومعدل ضربات القلب اختيارياً). تُحفظ كل قراءة في السجل وتُقارن بما قبلها، ويمكنك طباعة تقرير PDF للطبيب.",
                    "Log systolic and diastolic (heart rate optional). Every reading is saved, compared with the previous ones, and can be printed as a PDF for the doctor."), 13, p.muted), 10);
            TextView b = Ui.button(a, p, L.p("＋  قراءة جديدة", "＋  New reading"));
            b.setOnClickListener(v -> a.health.addBp());
            Ui.add(c, b, 12);
            return c;
        }

        Health.Bp last = bs.get(0);
        int lvl = Health.bpLevel(last.sys, last.dia);
        int lc = a.bpColor(lvl);
        // latest reading: big numbers + category
        LinearLayout hero = Ui.tinted(a, Pal.withAlpha(lc, p.night ? 0x22 : 0x12), 20);
        LinearLayout hr = Ui.row(a);
        hr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout vc = Ui.col(a);
        LinearLayout nums = Ui.row(a);
        nums.setGravity(Gravity.BOTTOM);
        nums.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView sys = Ui.black(a, "", 38, lc);
        TextView slash = Ui.black(a, "/", 30, Pal.withAlpha(lc, 0x99));
        TextView dia = Ui.black(a, "", 38, lc);
        nums.addView(sys);
        nums.addView(slash);
        nums.addView(dia);
        Ui.countUp(sys, last.sys, 0, "");
        Ui.countUp(dia, last.dia, 0, "");
        vc.addView(nums);
        vc.addView(Ui.text(a, "mmHg" + (last.pulse > 0 ? "   ❤️ " + last.pulse + L.p(" نبضة/د", " bpm") : ""), 12.5f, p.muted));
        hr.addView(vc, Ui.lpw(1));
        LinearLayout rc = Ui.col(a);
        rc.setGravity(Gravity.END);
        rc.addView(pill(a, L.t(Health.BP_LABELS[lvl]), lc));
        TextView when = Ui.text(a, Store.dateShort(last.t) + " • " + Store.clock(last.t), 11.5f, p.muted);
        when.setPadding(0, Ui.dp(a, 6), 0, 0);
        rc.addView(when);
        hr.addView(rc);
        hero.addView(hr);
        c.addView(hero, topLp(a, 12));

        // comparison with the previous reading and the 7-day average
        LinearLayout cmp = Ui.row(a);
        if (bs.size() > 1) {
            Health.Bp prev = bs.get(1);
            cmp.addView(compareTile(a, p, L.p("عن القراءة السابقة", "vs previous"), last.sys - prev.sys, last.dia - prev.dia,
                    prev.sys + "/" + prev.dia + " • " + ago(prev.t, now)), Ui.lpw(1));
        }
        double s7 = 0, d7 = 0; int n7 = 0;
        for (Health.Bp b : bs) if (now - b.t <= 7 * Med.DAY) { s7 += b.sys; d7 += b.dia; n7++; }
        if (n7 >= 2) {
            if (cmp.getChildCount() > 0) cmp.addView(gap(a));
            int as = (int) Math.round(s7 / n7), ad = (int) Math.round(d7 / n7);
            cmp.addView(compareTile(a, p, L.p("عن متوسط ٧ أيام", "vs 7-day average"), last.sys - as, last.dia - ad,
                    as + "/" + ad + L.p(" • " + n7 + " قراءات", " • " + n7 + " readings")), Ui.lpw(1));
        }
        if (cmp.getChildCount() > 0) c.addView(cmp, topLp(a, 10));

        // trend chart
        if (bs.size() > 1) c.addView(a.health.bpChart(bs), topLp(a, 12));

        // recent readings (days with 3+ readings are marked, like in the PDF)
        java.util.HashMap<Long, Integer> perDay = new java.util.HashMap<>();
        for (Health.Bp b : bs) perDay.merge(Med.dayStart(b.t), 1, Integer::sum);
        LinearLayout list = Ui.col(a);
        list.addView(Ui.bold(a, L.p("آخر القراءات", "Recent readings"), 14, p.ink));
        int n = Math.min(big ? 6 : 3, bs.size());
        for (int i = 0; i < n; i++) {
            Health.Bp b = bs.get(i);
            int bl = Health.bpLevel(b.sys, b.dia);
            int cnt = perDay.get(Med.dayStart(b.t));
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 10), Ui.dp(a, 8));
            if (cnt >= 3) row.setBackground(Ui.rounded(Pal.withAlpha(0xFFE0A21B, p.night ? 0x30 : 0x22), Ui.dp(a, 12)));
            View dot = new View(a);
            dot.setBackground(Ui.oval(a.bpColor(bl)));
            row.addView(dot, Ui.lp(Ui.dp(a, 10), Ui.dp(a, 10)));
            TextView t = Ui.text(a, Store.dateShort(b.t) + " • " + Store.clock(b.t) + (cnt >= 3 ? L.p("  • " + cnt + " قراءات", "  • " + cnt + "×") : ""), 12.5f, p.muted);
            LinearLayout.LayoutParams tl = Ui.lpw(1);
            tl.setMarginStart(Ui.dp(a, 10));
            row.addView(t, tl);
            TextView v = Ui.bold(a, b.sys + "/" + b.dia + (b.pulse > 0 ? "  ❤️" + b.pulse : ""), 14, a.bpColor(bl));
            v.setTextDirection(View.TEXT_DIRECTION_LTR);
            row.addView(v);
            list.addView(row, topLp(a, 4));
        }
        c.addView(list, topLp(a, 14));

        // actions
        LinearLayout act = Ui.row(a);
        TextView nw = Ui.button(a, p, L.p("＋ قراءة جديدة", "＋ New reading"));
        nw.setTextSize(14);
        nw.setOnClickListener(v -> a.health.addBp());
        act.addView(nw, Ui.lpw(1.2f));
        act.addView(gap(a));
        TextView pdf = Ui.ghost(a, p, L.p("📄 PDF للطبيب", "📄 Doctor PDF"));
        pdf.setTextSize(13.5f);
        pdf.setOnClickListener(v -> a.health.exportDialog());
        act.addView(pdf, Ui.lpw(1));
        c.addView(act, topLp(a, 14));
        TextView hist = Ui.ghost(a, p, L.p("📋 السجل الكامل والمقارنة", "📋 Full history & comparison"));
        hist.setTextSize(13);
        hist.setOnClickListener(v -> a.setTab(MainActivity.TAB_HEALTH, true));
        c.addView(hist, topLp(a, 6));
        return c;
    }

    /** "+8 / +3" (up = red, down = green) with what it was compared to. */
    private static View compareTile(MainActivity a, Pal p, String title, int ds, int dd, String base) {
        LinearLayout t = Ui.tinted(a, p.night ? p.surface2 : Pal.blend(p.field, p.accent, 0.05f), 16);
        t.addView(Ui.text(a, title, 11.5f, p.muted));
        int worse = Math.max(ds, dd), better = Math.min(ds, dd);
        int col = ds == 0 && dd == 0 ? p.muted : worse >= 5 ? p.bad : better <= -5 && worse <= 0 ? p.good : p.warn;
        String arrow = ds > 0 || dd > 0 ? (ds < 0 || dd < 0 ? "↕ " : "↑ ") : ds == 0 && dd == 0 ? "＝ " : "↓ ";
        TextView v = Ui.black(a, arrow + sign(ds) + " / " + sign(dd), 17, col);
        v.setTextDirection(View.TEXT_DIRECTION_LTR);
        t.addView(v);
        t.addView(Ui.text(a, base, 11, p.muted));
        return t;
    }

    private static String sign(int v) { return v > 0 ? "+" + v : String.valueOf(v); }

    private static LinearLayout.LayoutParams topLp(MainActivity a, int dp) {
        LinearLayout.LayoutParams l = Ui.lp(Ui.MATCH, Ui.WRAP);
        l.topMargin = Ui.dp(a, dp);
        return l;
    }

    private static void flushHalf(MainActivity a, LinearLayout body, View v) {
        LinearLayout row = Ui.row(a);
        row.addView(v, Ui.lpw(1));
        row.addView(gap(a));
        View empty = new View(a);
        row.addView(empty, Ui.lpw(1));
        grid(a, body, row);
    }

    /** "78 bpm" in one text view: big value + small unit (no nested rows, so nothing gets clipped). */
    static TextView valueText(MainActivity a, String value, String unit, float sp, int color, int unitColor) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(value);
        if (unit != null && !unit.isEmpty()) {
            int st = sb.length();
            sb.append(" ").append(unit);
            sb.setSpan(new android.text.style.RelativeSizeSpan(0.42f), st, sb.length(), 0);
            sb.setSpan(new android.text.style.ForegroundColorSpan(unitColor), st, sb.length(), 0);
        }
        TextView t = Ui.black(a, sb, sp, color);
        t.setIncludeFontPadding(true);
        t.setSingleLine(true);
        t.setTextDirection(View.TEXT_DIRECTION_LTR);
        return t;
    }

    // ================================================================ pieces
    private static View hero(MainActivity a, Pal p, int score, Ind[] all, int age, int sex, boolean big) {
        LinearLayout c = Ui.col(a);
        int pad = Ui.dp(a, 18);
        c.setPadding(pad, pad, pad, pad);
        int base = score < 0 ? p.accent : score >= 75 ? 0xFF1E9E6A : score >= 55 ? 0xFFE09A1F : 0xFFD8344B;
        GradientDrawable g = Ui.gradient(Pal.blend(base, 0xFF000000, 0.05f), Pal.blend(base, 0xFF000000, 0.42f), GradientDrawable.Orientation.TL_BR, Ui.dp(a, 26));
        c.setBackground(g);
        c.setElevation(Ui.dp(a, 5));
        LinearLayout r = Ui.row(a);
        GaugeView gv = new GaugeView(a).style(big ? 11 : 8, big ? 30 : 20, 270);
        gv.set(score < 0 ? 0 : score / 100f, score < 0 ? "—" : String.valueOf(score), L.p("من 100", "of 100"),
                0xFFFFFFFF, 0xCCFFFFFF, 0x33FFFFFF, 0xFFFFFFFF, 0xCCFFFFFF);
        r.addView(gv, Ui.lp(Ui.dp(a, big ? 116 : 76), Ui.dp(a, big ? 116 : 76)));
        if (!big) c.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 12));
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.text(a, L.p("حالتك الصحية العامة", "Your overall health"), 13, 0xDDFFFFFF));
        tc.addView(Ui.black(a, Health.scoreLabel(score), big ? 24 : 19, 0xFFFFFFFF));
        int n = 0;
        for (Ind i : all) if (i.a != null) n++;
        tc.addView(Ui.text(a, n == 0 ? L.p("سجّل النبض والأكسجين والضغط لنقيّم حالتك", "Log pulse, oxygen and BP to get your score")
                : L.p("بناءً على " + n + " من 6 مؤشرات", "Based on " + n + " of 6 indicators"), 12, 0xCCFFFFFF));
        // who: age • sex • blood group
        StringBuilder who = new StringBuilder();
        if (age > 0) who.append(L.p(age + " سنة", age + " yrs"));
        who.append(who.length() > 0 ? " • " : "").append(sex == Health.FEMALE ? L.p("أنثى", "Female") : L.p("ذكر", "Male"));
        String bg = Store.bloodGroup(a);
        if (!bg.isEmpty()) who.append(" • 🩸 ").append(bg);
        TextView wt = Ui.bold(a, who.toString(), 12, 0xFFFFFFFF);
        wt.setBackground(Ui.rounded(0x26FFFFFF, Ui.dp(a, 12)));
        wt.setPadding(Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10), Ui.dp(a, 4));
        LinearLayout.LayoutParams wl = Ui.lp(Ui.WRAP, Ui.WRAP);
        wl.topMargin = Ui.dp(a, 8);
        tc.addView(wt, wl);
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(Ui.dp(a, 14));
        r.addView(tc, tl);
        c.addView(r);
        if (!big) return c;
        // mini status dots for each indicator
        LinearLayout dots = Ui.row(a);
        dots.setGravity(Gravity.CENTER);
        for (Ind i : all) {
            LinearLayout d = Ui.col(a);
            d.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView e = Ui.text(a, i.emoji, 17, 0xFFFFFFFF);
            e.setGravity(Gravity.CENTER);
            d.addView(e);
            View dot = new View(a);
            dot.setBackground(Ui.oval(i.a == null ? 0x55FFFFFF : i.a.level == 0 ? 0xFF7CF2B0 : i.a.level == 1 ? 0xFFFFD166 : 0xFFFF7A85));
            LinearLayout.LayoutParams dl = Ui.lp(Ui.dp(a, 8), Ui.dp(a, 8));
            dl.topMargin = Ui.dp(a, 4);
            d.addView(dot, dl);
            dots.addView(d, Ui.lpw(1));
        }
        Ui.add(c, dots, 14);
        if (age <= 0) {
            TextView ag = Ui.bold(a, L.p("🎂 أضف عمرك لتقييم أدق حسب العمر ←", "🎂 Add your age for an age-based assessment →"), 12.5f, 0xFFFFFFFF);
            ag.setOnClickListener(v -> a.startActivity(new Intent(a, OnboardingActivity.class).putExtra(OnboardingActivity.EXTRA_EDIT, true)));
            Ui.add(c, ag, 10);
        }
        return c;
    }

    private static View heartCard(MainActivity a, Pal p, Ind i, int age, boolean big) {
        LinearLayout c = Ui.card(a, p);
        int col = colorOf(p, i.a, 0xFFE5484D);
        LinearLayout top = Ui.row(a);
        top.addView(Ui.bold(a, "❤️  " + i.title, 14.5f, p.muted), Ui.lpw(1));
        if (i.a != null) top.addView(pill(a, i.a.label, col));
        c.addView(top);
        LinearLayout mid = Ui.row(a);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        TextView v = valueText(a, i.value == null ? "—" : i.value, i.value == null ? "" : L.p("نبضة/د", "bpm"), big ? 38 : 28, i.a == null ? p.muted : col, p.muted);
        LinearLayout.LayoutParams vl = Ui.lp(Ui.WRAP, Ui.WRAP);
        mid.addView(v, vl);
        TextView when = Ui.text(a, i.when == null ? L.p("اضغط لإضافة قياس", "Tap to add a reading") : i.when, 11.5f, p.muted);
        when.setGravity(Gravity.END);
        mid.addView(when, Ui.lpw(1));
        LinearLayout.LayoutParams ml = Ui.lp(Ui.MATCH, Ui.WRAP);
        ml.topMargin = Ui.dp(a, 4);
        c.addView(mid, ml);
        EcgView ecg = new EcgView(a);
        ecg.set(col, i.a == null ? 72 : (int) Double.parseDouble(i.value));
        LinearLayout.LayoutParams el = Ui.lp(Ui.MATCH, Ui.dp(a, big ? 70 : 40));
        el.topMargin = Ui.dp(a, 4);
        c.addView(ecg, el);
        if (big) {
            int[] r = Health.hrRange(age);
            String sub = L.p("الطبيعي" + (age > 0 ? " لعمرك" : " للبالغين") + ": " + r[0] + "–" + r[1] + " نبضة/د",
                    "Normal" + (age > 0 ? " for your age" : " for adults") + ": " + r[0] + "–" + r[1] + " bpm");
            if (age > 0) sub += L.p("  •  الحد الأقصى أثناء الجهد ≈ " + Health.maxHr(age), "  •  Max during exercise ≈ " + Health.maxHr(age));
            Ui.add(c, Ui.text(a, sub, 11.5f, p.muted), 6);
        }
        c.setOnClickListener(x -> a.health.addBp());
        Ui.pressable(c);
        return c;
    }

    private static View o2Tile(MainActivity a, Pal p, Ind i, boolean big) {
        LinearLayout t = tileBase(a, p, i);
        int col = colorOf(p, i.a, 0xFF3A8DDE);
        GaugeView g = new GaugeView(a).style(9, 22, 270);
        int v = i.a == null ? 0 : Integer.parseInt(i.value.replace("%", ""));
        // 80% → empty, 100% → full: small drops in SpO₂ are visible
        g.set(i.a == null ? 0 : (v - 80) / 20f, i.a == null ? "—" : i.value, "O₂", Pal.blend(col, 0xFFFFFFFF, 0.15f), Pal.darker(col, 0.25f),
                Pal.withAlpha(col, p.night ? 0x30 : 0x1C), col, p.muted);
        LinearLayout.LayoutParams gl = Ui.lp(Ui.MATCH, Ui.dp(a, big ? 120 : 92));
        gl.topMargin = Ui.dp(a, 4);
        t.addView(g, gl);
        tileFoot(a, p, t, i, col);
        t.setOnClickListener(x -> a.health.addBp());
        return t;
    }

    interface Tap { void on(View v); }

    private static View scaleTile(MainActivity a, Pal p, Ind i, double min, double max, double[] edges, int[] colors, double value, Tap tap, boolean big) {
        LinearLayout t = tileBase(a, p, i);
        int col = colorOf(p, i.a, p.accent);
        String unit = i.value != null && i.unit != null && !i.value.endsWith("°") ? i.unit : "";
        TextView vt = valueText(a, i.value == null ? "—" : i.value, unit, big ? 30 : 24, i.a == null && i.value == null ? p.muted : col, p.muted);
        LinearLayout.LayoutParams vl = Ui.lp(Ui.WRAP, Ui.WRAP);
        vl.topMargin = Ui.dp(a, 8);
        vl.gravity = Gravity.START;
        t.addView(vt, vl);
        RangeBarView rb = new RangeBarView(a);
        int[] soft = new int[colors.length];
        for (int k = 0; k < colors.length; k++) soft[k] = Pal.withAlpha(colors[k], p.night ? 0xB0 : 0xCC);
        rb.set(min, max, edges, soft, value, p.surface);
        LinearLayout.LayoutParams rl = Ui.lp(Ui.MATCH, Ui.dp(a, 26));
        rl.topMargin = Ui.dp(a, 6);
        t.addView(rb, rl);
        tileFoot(a, p, t, i, col);
        t.setOnClickListener(tap::on);
        return t;
    }

    // ---------------- v9 tiles ----------------
    private static LinearLayout simpleTile(MainActivity a, Pal p, String title) {
        LinearLayout t = Ui.card(a, p);
        t.setPadding(Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 12));
        t.addView(Ui.bold(a, title, 13, p.muted));
        Ui.pressable(t);
        return t;
    }

    private static View waterTile(MainActivity a, Pal p) {
        LinearLayout t = simpleTile(a, p, L.p("💧 الماء اليوم", "💧 Water today"));
        long now = System.currentTimeMillis();
        int n = Store.water(a, now), goal = Store.waterGoal(a);
        int col = n >= goal ? p.good : 0xFF3A8DDE;
        LinearLayout r = Ui.row(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView v = valueText(a, String.valueOf(n), "/ " + goal + L.p(" أكواب", " glasses"), 24, col, p.muted);
        r.addView(v, Ui.lpw(1));
        TextView plus = Ui.roundIcon(a, p, "＋", 40);
        plus.setOnClickListener(x -> { Store.addWater(a, 1); MedWidget.update(a); a.refresh(); });
        r.addView(plus);
        LinearLayout.LayoutParams rl = Ui.lp(Ui.MATCH, Ui.WRAP);
        rl.topMargin = Ui.dp(a, 6);
        t.addView(r, rl);
        RangeBarView rb = new RangeBarView(a);
        rb.set(0, goal, new double[]{goal * 0.5, goal}, new int[]{Pal.withAlpha(0xFF3A8DDE, 0x66), Pal.withAlpha(0xFF3A8DDE, 0xAA), Pal.withAlpha(p.good, 0xCC)}, Math.min(n, goal), p.surface);
        t.addView(rb, Ui.lp(Ui.MATCH, Ui.dp(a, 24)));
        TextView rem = Ui.text(a, Extras.waterOn(a) ? L.p("🔔 التذكير مفعّل", "🔔 Reminders on") : L.p("اضغط لضبط الهدف والتذكير", "Tap to set goal & reminders"), 11, p.muted);
        t.addView(rem);
        t.setOnClickListener(x -> waterSettings(a, p));
        return t;
    }

    static void waterSettings(MainActivity a, Pal p) {
        LinearLayout box = Ui.col(a);
        box.addView(Ui.label(a, p, L.p("الهدف اليومي (أكواب)", "Daily goal (glasses)")));
        int[] goal = {Store.waterGoal(a)};
        String[] opts = {"6", "8", "10", "12", "14"};
        int sel = java.util.Arrays.asList(opts).indexOf(String.valueOf(goal[0]));
        box.addView(Ui.chips(a, p, opts, sel, v -> goal[0] = Integer.parseInt(opts[v])));
        android.widget.Switch sw = Ui.toggle(a, p, L.p("🔔 ذكّرني كل ساعتين (9 صباحاً – 9 مساءً)", "🔔 Remind me every 2 hours (9 am – 9 pm)"), Extras.waterOn(a), v -> { });
        Ui.add(box, sw, 10);
        Ui.dialog(a).setTitle(L.p("💧 شرب الماء", "💧 Drinking water")).setView(Ui.padded(a, box))
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    Store.prefs(a).edit().putInt("water_goal", goal[0]).putBoolean("water_rem", sw.isChecked()).commit();
                    Extras.scheduleWater(a);
                    a.refresh();
                })
                .setNeutralButton(L.p("－ كوب", "－ glass"), (d, w) -> { Store.addWater(a, -1); a.refresh(); })
                .setNegativeButton(L.t("إلغاء"), null).show();
    }

    private static View stepsTile(MainActivity a, Pal p) {
        LinearLayout t = simpleTile(a, p, L.p("👣 الخطوات اليوم", "👣 Steps today"));
        TextView v = valueText(a, "—", "", 24, p.accent, p.muted);
        LinearLayout.LayoutParams vl = Ui.lp(Ui.WRAP, Ui.WRAP);
        vl.topMargin = Ui.dp(a, 8);
        t.addView(v, vl);
        TextView sub = Ui.text(a, "", 11, p.muted);
        t.addView(sub);
        if (!Extras.stepsAvailable(a)) {
            sub.setText(L.p("هاتفك لا يحتوي عدّاد خطوات", "Your phone has no step counter"));
            return t;
        }
        if (!Extras.stepsAllowed(a)) {
            sub.setText(L.p("اضغط للسماح بقراءة الخطوات", "Tap to allow step counting"));
            t.setOnClickListener(x -> { if (android.os.Build.VERSION.SDK_INT >= 29) a.requestPermissions(new String[]{android.Manifest.permission.ACTIVITY_RECOGNITION}, 61); });
            return t;
        }
        long known = Extras.stepsToday(a);
        v.setText(String.format(java.util.Locale.US, "%,d", known));
        sub.setText(L.p("الهدف 8,000 • من عدّاد الهاتف", "Goal 8,000 • phone's counter"));
        Extras.readSteps(a, n -> {
            if (n < 0) return;
            v.setText(String.format(java.util.Locale.US, "%,d", n));
            v.setTextColor(n >= 8000 ? p.good : p.accent);
        });
        return t;
    }

    private static View adherenceTile(MainActivity a, Pal p, long now) {
        LinearLayout t = simpleTile(a, p, L.p("📈 الالتزام بالأدوية", "📈 Adherence"));
        ArrayList<Med> ms = new ArrayList<>();
        for (Med m : Store.meds(a)) if (m.person.isEmpty()) ms.add(m);
        int p7 = Care.adherencePct(ms, 7, now);
        int col = p7 < 0 ? p.muted : p7 >= 90 ? p.good : p7 >= 70 ? p.warn : p.bad;
        LinearLayout.LayoutParams vl = Ui.lp(Ui.WRAP, Ui.WRAP);
        vl.topMargin = Ui.dp(a, 8);
        t.addView(valueText(a, p7 < 0 ? "—" : p7 + "%", L.p("آخر 7 أيام", "last 7 days"), 24, col, p.muted), vl);
        t.addView(Ui.text(a, p7 < 0 ? L.p("لا توجد جرعات بعد", "No doses yet") : p7 >= 90 ? L.p("ممتاز — استمر", "Excellent — keep it up") : L.p("حاول ألا تفوّت جرعاتك", "Try not to miss doses"), 11, p.muted));
        t.setOnClickListener(x -> a.setTab(MainActivity.TAB_MEDS, true));
        return t;
    }

    private static View diaryTile(MainActivity a, Pal p, long now) {
        LinearLayout t = simpleTile(a, p, L.p("📔 الشرى (UAS7)", "📔 Hives (UAS7)"));
        ArrayList<Care.Day> days = Store.diary(a);
        int u = Care.uas7(days, now), lvl = Care.uasLevel(u);
        int col = lvl < 0 ? p.muted : lvl <= 1 ? p.good : lvl == 2 ? p.warn : p.bad;
        LinearLayout.LayoutParams vl = Ui.lp(Ui.WRAP, Ui.WRAP);
        vl.topMargin = Ui.dp(a, 8);
        t.addView(valueText(a, u < 0 ? "—" : String.valueOf(u), "/ 42", 24, col, p.muted), vl);
        Care.Day today = Care.find(days, Care.ymd(now));
        t.addView(Ui.text(a, (u < 0 ? Care.uasLabel(u) : Care.uasLabel(u)) + (today != null && today.filled() ? "" : L.p(" • سجّل اليوم", " • log today")), 11, p.muted));
        t.setOnClickListener(x -> a.startActivity(new android.content.Intent(a, DiaryActivity.class)));
        return t;
    }

    private static View emergencyTile(MainActivity a, Pal p) {
        LinearLayout t = simpleTile(a, p, L.p("🚑 بطاقة الطوارئ", "🚑 Emergency card"));
        String bg = Store.bloodGroup(a);
        int allergies = 0;
        for (Profile.Item it : Store.conditions(a)) if (it.type == Profile.ALLERGY) allergies++;
        LinearLayout.LayoutParams vl = Ui.lp(Ui.WRAP, Ui.WRAP);
        vl.topMargin = Ui.dp(a, 8);
        t.addView(valueText(a, "🩸 " + (bg.isEmpty() ? "?" : bg), "", 22, p.bad, p.muted), vl);
        t.addView(Ui.text(a, (allergies > 0 ? L.p("⚠️ " + allergies + " حساسية", "⚠️ " + allergies + " allergy") : L.p("لا حساسية مسجّلة", "No allergies recorded"))
                + (Extras.emgOnLock(a) ? L.p(" • 📌 على القفل", " • 📌 on lock screen") : ""), 11, p.muted));
        t.setOnClickListener(x -> a.startActivity(new android.content.Intent(a, EmergencyActivity.class)));
        return t;
    }

    private static View idealTile(MainActivity a, Pal p, double height, int sex, double kg) {
        LinearLayout t = Ui.card(a, p);
        t.setPadding(Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14));
        t.addView(Ui.bold(a, "🎯 " + L.p("الوزن المثالي", "Ideal weight"), 13, p.muted));
        if (height <= 0) {
            Ui.add(t, Ui.black(a, "—", 24, p.muted), 8);
            t.addView(Ui.text(a, L.p("أضف طولك", "Add your height"), 11.5f, p.muted));
        } else {
            double ideal = Health.idealWeight(height, sex);
            TextView v = Ui.black(a, Math.round(ideal) + " " + L.p("كغ", "kg"), 24, p.accent);
            Ui.add(t, v, 8);
            double[] rg = Health.healthyRange(height);
            t.addView(Ui.text(a, L.p("الصحي ", "Healthy ") + Math.round(rg[0]) + "–" + Math.round(rg[1]), 11.5f, p.muted));
            if (kg > 0) {
                double diff = kg - ideal;
                String s = Math.abs(diff) < 2 ? L.p("✓ وزنك مثالي", "✓ You're at your ideal weight")
                        : diff > 0 ? L.p("أعلى بـ " + Math.round(diff) + " كغ", Math.round(diff) + " kg above") : L.p("أقل بـ " + Math.round(-diff) + " كغ", Math.round(-diff) + " kg below");
                addWrap(t, pill(a, s, Math.abs(diff) < 2 ? p.good : kg >= Health.healthyRange(height)[0] && kg <= Health.healthyRange(height)[1] ? p.warn : p.bad), 6);
            }
        }
        t.setOnClickListener(v -> a.startActivity(new Intent(a, OnboardingActivity.class).putExtra(OnboardingActivity.EXTRA_EDIT, true)));
        Ui.pressable(t);
        return t;
    }

    private static LinearLayout tileBase(MainActivity a, Pal p, Ind i) {
        LinearLayout t = Ui.card(a, p);
        t.setPadding(Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 12));
        t.addView(Ui.bold(a, i.emoji + " " + i.title, 13, p.muted));
        Ui.pressable(t);
        return t;
    }

    private static void tileFoot(MainActivity a, Pal p, LinearLayout t, Ind i, int col) {
        if (i.a != null) addWrap(t, pill(a, i.a.label, col), 6);
        TextView w = Ui.text(a, i.when == null ? L.p("اضغط للإضافة", "Tap to add") : i.when, 11, p.muted);
        w.setPadding(0, Ui.dp(a, 4), 0, 0);
        t.addView(w);
    }

    private static TextView pill(MainActivity a, String s, int col) {
        TextView t = Ui.bold(a, s, 11.5f, col);
        t.setBackground(Ui.rounded(Pal.withAlpha(col, 0x22), Ui.dp(a, 10)));
        t.setPadding(Ui.dp(a, 9), Ui.dp(a, 3), Ui.dp(a, 9), Ui.dp(a, 3));
        t.setLayoutParams(Ui.lp(Ui.WRAP, Ui.WRAP));
        return t;
    }

    private static int colorOf(Pal p, Health.Assess as, int def) {
        if (as == null) return def;
        return as.level == 0 ? p.good : as.level == 1 ? p.warn : as.level == 2 ? 0xFFE0703A : p.bad;
    }

    private static View insights(MainActivity a, Pal p, Ind[] all, int age, int sex, boolean big) {
        LinearLayout c = Ui.card(a, p);
        c.addView(Ui.bold(a, L.p("🧠 التشخيص الذكي", "🧠 Smart assessment"), 17, p.ink));
        c.addView(Ui.text(a, L.p("تقييم حسب " + (age > 0 ? "عمرك (" + age + ") و" : "") + "جنسك (" + (sex == Health.FEMALE ? "أنثى" : "ذكر") + ")",
                "Assessed for " + (age > 0 ? "your age (" + age + ") and " : "") + "sex (" + (sex == Health.FEMALE ? "female" : "male") + ")"), 12.5f, p.muted));
        // most important first
        ArrayList<Ind> list = new ArrayList<>();
        for (Ind i : all) if (i.a != null) list.add(i);
        java.util.Collections.sort(list, (x, y) -> y.a.level - x.a.level);
        if (list.isEmpty()) {
            Ui.add(c, Ui.text(a, L.p("لا توجد قياسات بعد. سجّل النبض والأكسجين والحرارة والضغط، أو اقرأ تحليل الدم، وسيظهر هنا تقييم ذكي لكل مؤشر.",
                    "No readings yet. Log pulse, oxygen, temperature and BP, or scan a blood test, to see a smart assessment of each indicator."), 13, p.muted), 10);
        }
        if (!big) {   // small: only what needs attention, one line each
            int shown = 0;
            for (Ind i : list) {
                if (i.a.level == 0 && shown > 0) continue;
                int col = colorOf(p, i.a, p.ink);
                TextView t = Ui.text(a, i.emoji + "  " + i.title + ": " + i.value + "  — " + i.a.label, 13.5f, col);
                t.setPadding(0, Ui.dp(a, 6), 0, 0);
                c.addView(t);
                if (++shown >= 3) break;
            }
            return c;
        }
        for (Ind i : list) {
            int col = colorOf(p, i.a, p.ink);
            LinearLayout r = Ui.row(a);
            r.setPadding(0, Ui.dp(a, 10), 0, 0);
            r.setGravity(Gravity.TOP);
            TextView e = Ui.text(a, i.emoji, 17, p.ink);
            e.setGravity(Gravity.CENTER);
            e.setBackground(Ui.oval(Pal.withAlpha(col, 0x22)));
            r.addView(e, Ui.lp(Ui.dp(a, 38), Ui.dp(a, 38)));
            LinearLayout tc = Ui.col(a);
            LinearLayout h = Ui.row(a);
            h.addView(Ui.bold(a, i.title + "  ", 14, p.ink));
            TextView v = Ui.bold(a, i.value + (i.value.endsWith("%") || i.value.endsWith("°") || i.unit == null ? "" : " " + i.unit), 13, col);
            v.setTextDirection(View.TEXT_DIRECTION_LTR);
            h.addView(v);
            tc.addView(h);
            tc.addView(Ui.bold(a, "● " + i.a.label, 12.5f, col));
            tc.addView(Ui.text(a, i.a.detail, 12.5f, p.muted));
            LinearLayout.LayoutParams tl = Ui.lpw(1);
            tl.setMarginStart(Ui.dp(a, 10));
            r.addView(tc, tl);
            c.addView(r);
        }
        // lab results outside the range (sex-adjusted defaults)
        ArrayList<Labs.Result> labs = Store.labs(a);
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        int abnormal = 0;
        StringBuilder names = new StringBuilder();
        for (Labs.Result r : labs) {
            if (!seen.add(r.key + r.name)) continue;
            int st = r.status();
            if ((st == 1 || st == -1) && !r.key.equals("hb")) {
                abnormal++;
                if (abnormal <= 4) names.append(names.length() > 0 ? L.p("، ", ", ") : "").append(r.displayName()).append(st == 1 ? " ↑" : " ↓");
            }
        }
        if (abnormal > 0) {
            LinearLayout box = Ui.tinted(a, Pal.withAlpha(p.warn, p.night ? 0x22 : 0x16), 14);
            box.addView(Ui.bold(a, L.p("🧪 " + abnormal + " نتيجة تحليل خارج الطبيعي", "🧪 " + abnormal + " lab result(s) out of range"), 13.5f, p.ink));
            box.addView(Ui.text(a, names + (abnormal > 4 ? "…" : ""), 12.5f, p.muted));
            box.setOnClickListener(v -> a.setTab(MainActivity.TAB_HEALTH, true));
            Ui.pressable(box);
            Ui.add(c, box, 12);
        }
        Ui.add(c, Ui.text(a, L.p("⚧ النطاقات الطبيعية للتحاليل مضبوطة حسب جنسك" + (age > 0 ? "، والنبض والضغط وقوة الدم حسب عمرك" : "") + ".  ℹ️ تقييم إرشادي وليس تشخيصاً طبياً.",
                "⚧ Normal lab ranges follow your sex" + (age > 0 ? "; pulse, BP and hemoglobin also follow your age" : "") + ".  ℹ️ Guidance only, not a medical diagnosis."), 11, p.muted), 12);
        return c;
    }

    private static View today(MainActivity a, Pal p, long now, boolean big) {
        LinearLayout c = Ui.card(a, p);
        LinearLayout top = Ui.row(a);
        top.addView(Ui.bold(a, L.p("💊 أدويتي اليوم", "💊 Today's medicines"), 16, p.ink), Ui.lpw(1));
        TextView all = Ui.bold(a, L.p("الكل ←", "All →"), 13, p.night ? p.accentLight : p.accentDark);
        all.setOnClickListener(v -> a.setTab(MainActivity.TAB_MEDS, true));
        top.addView(all);
        c.addView(top);
        ArrayList<Med> meds = Store.meds(a);
        Med soon = null;
        for (Med m : meds) if (m.active && m.nextAt > 0 && !m.outPaused(now) && (soon == null || m.nextAt < soon.nextAt)) soon = m;
        int taken = 0, missed = 0, active = 0;
        long today = Med.dayStart(now);
        for (Med m : meds) {
            if (m.active) active++;
            for (Med.Entry e : m.log) {
                if (e.s == Med.TAKEN && e.a >= today) taken++;
                if (e.s == Med.MISSED && e.t >= today) missed++;
            }
        }
        if (soon != null) {
            a.heroMed = soon;
            LinearLayout r = Ui.tinted(a, Pal.withAlpha(Store.ui(soon.color), p.night ? 0x26 : 0x14), 18);
            LinearLayout rr = Ui.row(a);
            PillView pv = new PillView(a);
            pv.setColors(soon.color, soon.color2);
            rr.addView(pv, Ui.lp(Ui.dp(a, 38), Ui.dp(a, 38)));
            LinearLayout tc = Ui.col(a);
            tc.addView(Ui.bold(a, soon.title(), 15, p.ink));
            tc.addView(Ui.text(a, L.p("القادمة ", "Next ") + Store.dayName(soon.nextAt) + " " + Store.clock(soon.nextAt) + " • " + Store.doseText(soon), 12, p.muted));
            LinearLayout.LayoutParams tl = Ui.lpw(1);
            tl.setMarginStart(Ui.dp(a, 10));
            rr.addView(tc, tl);
            a.heroCountdown = Ui.black(a, Store.countdown(soon.nextAt - now), 17, p.night ? Pal.blend(Store.ui(soon.color), 0xFFFFFFFF, 0.3f) : Store.ui(soon.color));
            a.heroCountdown.setTextDirection(View.TEXT_DIRECTION_LTR);
            rr.addView(a.heroCountdown);
            r.addView(rr);
            final Med fm = soon;
            r.setOnClickListener(v -> a.openMed(fm));
            Ui.pressable(r);
            Ui.add(c, r, 10);
            if (!big) return c;
        } else {
            Ui.add(c, Ui.text(a, meds.isEmpty() ? L.p("لم تُضف أدوية بعد — اضغط «＋ إضافة دواء».", "No medicines yet — tap “＋ Add medicine”.")
                    : L.p("لا توجد جرعات قادمة الآن.", "No upcoming doses right now."), 13, p.muted), 8);
        }
        LinearLayout st = Ui.row(a);
        st.addView(mini(a, p, "✅", String.valueOf(taken), L.p("أُخذت", "Taken"), p.good), Ui.lpw(1));
        st.addView(mini(a, p, "⏰", String.valueOf(missed), L.p("فائتة", "Missed"), missed > 0 ? p.bad : p.muted), Ui.lpw(1));
        st.addView(mini(a, p, "🔔", String.valueOf(active), L.p("نشطة", "Active"), p.accent), Ui.lpw(1));
        Ui.add(c, st, 10);
        int low = 0;
        for (Med m : meds) if (m.stockLow(now)) low++;
        if (low > 0) {
            TextView lt = Ui.bold(a, L.p("⚠️ " + low + " دواء قارب على النفاد — اضغط للتجديد", "⚠️ " + low + " medicine(s) running low — tap to refill"), 12.5f, p.bad);
            lt.setOnClickListener(v -> a.setTab(MainActivity.TAB_MEDS, true));
            Ui.add(c, lt, 8);
        }
        Appt next = null;
        for (Appt ap : Store.appts(a)) if (!ap.past(now) && (next == null || ap.when() < next.when())) next = ap;
        if (next != null) {
            LinearLayout ar = Ui.row(a);
            ar.addView(Ui.text(a, "🏥", 16, p.ink));
            TextView at = Ui.text(a, " " + next.clinic + " • " + Appt.daysWords(next.daysUntil(now)) + " • " + Store.clock(next.when()), 12.5f, p.ink);
            ar.addView(at, Ui.lpw(1));
            ar.setOnClickListener(v -> a.setTab(MainActivity.TAB_APPTS, true));
            Ui.add(c, ar, 8);
        }
        return c;
    }

    private static View mini(MainActivity a, Pal p, String e, String v, String label, int col) {
        LinearLayout t = Ui.col(a);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView vt = Ui.black(a, e + " " + v, 16, col);
        vt.setGravity(Gravity.CENTER);
        t.addView(vt);
        TextView l = Ui.text(a, label, 11, p.muted);
        l.setGravity(Gravity.CENTER);
        t.addView(l);
        return t;
    }

    private static View profileCard(MainActivity a, Pal p, boolean big) {
        LinearLayout c = Ui.card(a, p);
        c.addView(Ui.bold(a, L.p("📋 ملفي الطبي", "📋 My medical profile"), 16, p.ink));
        ArrayList<Profile.Item> items = Store.conditions(a);
        for (int type = 0; type < 3; type++) {
            StringBuilder sb = new StringBuilder();
            for (Profile.Item it : items) if (it.type == type) sb.append(sb.length() > 0 ? " • " : "").append(it.name);
            if (sb.length() == 0) continue;
            LinearLayout r = Ui.row(a);
            r.setPadding(0, Ui.dp(a, 8), 0, 0);
            r.addView(Ui.text(a, Profile.typeEmoji(type) + " ", 15, p.ink));
            LinearLayout tc = Ui.col(a);
            tc.addView(Ui.bold(a, Profile.typeName(type), 12.5f, type == Profile.ALLERGY ? p.bad : p.muted));
            tc.addView(Ui.text(a, sb.toString(), 13.5f, p.ink));
            r.addView(tc, Ui.lpw(1));
            c.addView(r);
        }
        ArrayList<Profile.Rx> rx = Store.glasses(a);
        if (!rx.isEmpty()) {
            Profile.Rx g = rx.get(0);
            LinearLayout r = Ui.row(a);
            r.setPadding(0, Ui.dp(a, 8), 0, 0);
            r.addView(Ui.text(a, "👓 ", 15, p.ink));
            LinearLayout tc = Ui.col(a);
            tc.addView(Ui.bold(a, L.p("النظارة", "Glasses") + " • " + Store.dateNum(g.date), 12.5f, p.muted));
            TextView v = Ui.text(a, "R " + Profile.diopter(g.odSph) + "  " + Profile.diopter(g.odCyl) + "  " + Profile.axis(g.odAxis)
                    + "   |   L " + Profile.diopter(g.osSph) + "  " + Profile.diopter(g.osCyl) + "  " + Profile.axis(g.osAxis), 13, p.ink);
            v.setTextDirection(View.TEXT_DIRECTION_LTR);
            tc.addView(v);
            r.addView(tc, Ui.lpw(1));
            r.setOnClickListener(x -> a.startActivity(new Intent(a, GlassesActivity.class)));
            c.addView(r);
        }
        if (items.isEmpty() && rx.isEmpty())
            Ui.add(c, Ui.text(a, L.p("أضف أمراضك المزمنة وحساسيتك وأدويتك الدائمة وعيارات نظارتك — ليكون ملفك جاهزاً لأي طبيب.",
                    "Add your chronic conditions, allergies, long-term medicines and glasses prescription — ready for any doctor."), 12.5f, p.muted), 6);
        if (!big) {
            c.setOnClickListener(v -> a.startActivity(new Intent(a, ConditionsActivity.class)));
            Ui.pressable(c);
            return c;
        }
        LinearLayout btns = Ui.row(a);
        TextView b1 = Ui.ghost(a, p, L.p("🩺 الأمراض والحساسية", "🩺 Conditions"));
        b1.setOnClickListener(v -> a.startActivity(new Intent(a, ConditionsActivity.class)));
        btns.addView(b1, Ui.lpw(1));
        btns.addView(gap(a));
        TextView b2 = Ui.ghost(a, p, L.p("👓 النظارة", "👓 Glasses"));
        b2.setOnClickListener(v -> a.startActivity(new Intent(a, GlassesActivity.class)));
        btns.addView(b2, Ui.lpw(1));
        Ui.add(c, btns, 12);
        return c;
    }

    // ================================================================ helpers
    private static void grid(MainActivity a, LinearLayout body, View row) {
        LinearLayout.LayoutParams l = Ui.lp(Ui.MATCH, Ui.WRAP);
        l.setMargins(Ui.dp(a, 16), Ui.dp(a, 7), Ui.dp(a, 16), Ui.dp(a, 7));
        body.addView(row, l);
        if (row instanceof LinearLayout) ((LinearLayout) row).setBaselineAligned(false);
    }

    private static View gap(MainActivity a) {
        View v = new View(a);
        v.setLayoutParams(Ui.lp(Ui.dp(a, 12), 1));
        return v;
    }

    static String ago(long t, long now) {
        long m = Math.max(0, (now - t) / 60000);
        if (m < 1) return L.p("الآن", "just now");
        if (m < 60) return L.p("قبل " + m + " د", m + " min ago");
        if (m < 24 * 60) return L.p("قبل " + (m / 60) + " س", (m / 60) + " h ago");
        return Store.dayName(t) + " " + Store.clock(t);
    }

    private static void addWrap(LinearLayout parent, View v, int topDp) {
        LinearLayout.LayoutParams l = Ui.lp(Ui.WRAP, Ui.WRAP);
        l.topMargin = Ui.dp(parent.getContext(), topDp);
        parent.addView(v, l);
    }
}
