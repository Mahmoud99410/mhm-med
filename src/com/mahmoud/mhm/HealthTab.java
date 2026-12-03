package com.mahmoud.mhm;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/** "صحتي": profile + ideal weight, weight log, blood-pressure log (with optional pulse & SpO2). */
public final class HealthTab {
    private final MainActivity a;
    private boolean showAllW = false, showAllB = false;

    HealthTab(MainActivity a) { this.a = a; }

    private Pal p() { return a.p; }
    private int dp(float v) { return Ui.dp(a, v); }

    /** Health tab blocks (user can hide / resize / reorder them). */
    static Sections.Def def() { return new Sections.Def("health",
            new String[]{"profile", "bp", "labs", "weight"},
            new String[]{L.p("👤 ملفي (الفصيلة، قوة الدم، الوزن المثالي)", "👤 Profile (blood group, Hb, ideal weight)"), L.p("🩺 الضغط والنبض والأكسجين والحرارة", "🩺 BP, pulse, oxygen & temperature"),
                    L.p("🧪 التحاليل الطبية", "🧪 Lab tests"), L.p("⚖️ الوزن", "⚖️ Weight")},
            new boolean[]{false, true, true, false},
            new boolean[]{false, false, false, false}); }

    void build(LinearLayout content) {
        Pal p = p();
        ArrayList<Health.Weight> ws = Store.weights(a);
        ArrayList<Health.Bp> bs = Store.bps(a);
        LinearLayout body = a.header(L.t("صحتي"), ws.size() + L.t(" قراءة وزن • ") + bs.size() + L.t(" قراءة ضغط"), true);
        long now = System.currentTimeMillis();
        for (Sections.S sec : Sections.load(a, def())) {
            if (sec.hidden) continue;
            switch (sec.id) {
                case "profile": Ui.addCard(body, profileSec(p, ws, sec.big)); break;
                case "weight": Ui.addCard(body, weightSec(p, ws, sec.big)); break;
                case "bp": Ui.addCard(body, bpSec(p, bs, sec.big, now)); break;
                case "labs": Ui.addCard(body, LabsView.card(a, p, sec.big)); break;
            }
        }
        body.addView(Sections.button(a, p, def(), a::refresh));
        int keep = Store.prefs(a).getInt("vitals_keep_days", 0);
        TextView ret = Ui.text(a, keep > 0 ? L.t("🧹 الحذف التلقائي مفعّل: يُحتفظ بقراءات آخر ") + Store.days(keep) + L.t(" فقط (من الإعدادات)")
                : L.t("💡 يمكنك تفعيل الحذف التلقائي للقراءات القديمة من الإعدادات"), 12, p.muted);
        ret.setGravity(Gravity.CENTER);
        ret.setPadding(dp(20), dp(6), dp(20), 0);
        body.addView(ret);
    }

    private View profileSec(Pal p, ArrayList<Health.Weight> ws, boolean big) {
        // ================= profile & ideal weight =================
        double h = Store.height(a);
        int sex = Store.sex(a);
        LinearLayout prof = Ui.card(a, p);
        LinearLayout pr = Ui.row(a);
        View av = Avatar.view(a, p, 56);
        av.setOnClickListener(v -> a.picker.ask("profile", L.t("صورتك الشخصية"), false));
        pr.addView(av, Ui.lp(dp(56), dp(56)));
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.bold(a, Store.name(a).isEmpty() ? L.t("ملفي") : Store.name(a), 17, p.ink));
        int age = Store.age(a);
        tc.addView(Ui.text(a, (sex == Health.FEMALE ? L.t("أنثى") : L.t("ذكر")) + (age > 0 ? L.p(" • " + age + " سنة", " • " + age + " yrs") : "") + (h > 0 ? L.t(" • الطول ") + Ui.num(h) + L.t(" سم") : L.t(" • أضف طولك")), 13, p.muted));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(12));
        pr.addView(tc, tl);
        TextView edit = Ui.roundIcon(a, p, "✎", 42);
        edit.setOnClickListener(v -> a.startActivity(new Intent(a, OnboardingActivity.class).putExtra(OnboardingActivity.EXTRA_EDIT, true)));
        pr.addView(edit);
        prof.addView(pr);
        // blood group & hemoglobin as small chips
        LinearLayout chips = Ui.row(a);
        String bg = Store.bloodGroup(a);
        TextView bgc = chip(p, "🩸 " + (bg.isEmpty() ? L.p("الفصيلة؟", "Blood group?") : bg), bg.isEmpty() ? p.muted : p.bad);
        bgc.setOnClickListener(v -> LabsView.chooseBlood(a, p, a::refresh));
        chips.addView(bgc);
        Labs.Result hb = LabsView.latest(Store.labs(a), "hb");
        TextView hbc = chip(p, "💪 Hb " + (hb == null ? "—" : Labs.fmt(hb.value)), hb == null ? p.muted : hb.status() == 0 ? p.good : p.bad);
        hbc.setOnClickListener(v -> { if (hb != null) LabsView.history(a, p, "hb", null); else LabsView.manual(a, p, "hb", a::refresh); });
        chips.addView(hbc);
        if (h > 0 && !ws.isEmpty()) chips.addView(chip(p, L.p("كتلة ", "BMI ") + String.format(Locale.US, "%.1f", Health.bmi(ws.get(0).kg, h)), p.accent));
        Ui.add(prof, chips, 10);
        if (h > 0 && big) {
            double ideal = Health.idealWeight(h, sex);
            double[] rg = Health.healthyRange(h);
            LinearLayout row = Ui.row(a);
            row.addView(miniStat(L.t("الوزن المثالي"), Math.round(ideal) + L.t(" كغ"), p.accent), Ui.lpw(1));
            row.addView(miniStat(L.t("المدى الصحي"), Math.round(rg[0]) + "–" + Math.round(rg[1]), p.good), Ui.lpw(1));
            if (!ws.isEmpty()) {
                double bmi = Health.bmi(ws.get(0).kg, h);
                row.addView(miniStat(L.t("مؤشر الكتلة"), String.format(Locale.US, "%.1f", bmi), bmi >= 18.5 && bmi < 25 ? p.good : p.warn), Ui.lpw(1));
            }
            Ui.add(prof, row, 12);
            if (!ws.isEmpty()) {
                double diff = ws.get(0).kg - ideal;
                String s;
                if (Math.abs(diff) < 1) s = L.t("🎯 وزنك قريب جداً من الوزن المثالي — أحسنت!");
                else if (diff > 0) s = L.t("وزنك أعلى من المثالي بـ ") + Ui.num(Math.round(diff * 10) / 10.0) + L.t(" كغ")
                        + (ws.get(0).kg <= rg[1] ? L.t(" (لكنه ضمن المدى الصحي)") : "");
                else s = L.t("وزنك أقل من المثالي بـ ") + Ui.num(Math.round(-diff * 10) / 10.0) + L.t(" كغ")
                        + (ws.get(0).kg >= rg[0] ? L.t(" (لكنه ضمن المدى الصحي)") : "");
                TextView st = Ui.text(a, s + "\n" + Health.bmiLabel(Health.bmi(ws.get(0).kg, h)), 13, p.muted);
                Ui.add(prof, st, 10);
            }
        }
        return prof;
    }

    private TextView chip(Pal p, String s, int col) {
        TextView t = Ui.bold(a, s, 12.5f, col);
        t.setBackground(Ui.rounded(Pal.withAlpha(col, p.night ? 0x26 : 0x16), dp(12)));
        t.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams l = Ui.lp(Ui.WRAP, Ui.WRAP);
        l.setMarginEnd(dp(6));
        t.setLayoutParams(l);
        Ui.pressable(t);
        return t;
    }

    private View weightSec(Pal p, ArrayList<Health.Weight> ws, boolean large) {
        // ================= weight =================
        LinearLayout wc = Ui.card(a, p);
        wc.addView(titleRow(L.t("⚖️  الوزن"), v -> addWeight(), v -> cleanup(true)));
        if (ws.isEmpty()) wc.addView(Ui.text(a, L.t("لا توجد قراءات بعد — أضف وزنك الأول."), 13.5f, p.muted));
        else {
            Health.Weight last = ws.get(0);
            LinearLayout big = Ui.row(a);
            TextView val = Ui.black(a, "", 34, p.ink);
            Ui.countUp(val, last.kg, last.kg % 1 == 0 ? 0 : 1, "");
            val.setTextDirection(View.TEXT_DIRECTION_LTR);
            big.addView(val);
            TextView unit = Ui.bold(a, L.t(" كغ"), 16, p.muted);
            big.addView(unit);
            if (ws.size() > 1) {
                double d = last.kg - ws.get(1).kg;
                String arrow = Math.abs(d) < 0.05 ? L.t("＝ ثابت") : (d > 0 ? "▲ " : "▼ ") + Ui.num(Math.round(Math.abs(d) * 10) / 10.0) + L.t(" كغ");
                TextView ch = Ui.bold(a, arrow, 13, Math.abs(d) < 0.05 ? p.muted : d > 0 ? p.warn : p.good);
                ch.setPadding(dp(10), dp(4), dp(10), dp(4));
                ch.setBackground(Ui.rounded(Pal.withAlpha(Math.abs(d) < 0.05 ? p.muted : d > 0 ? p.warn : p.good, 0x22), dp(12)));
                LinearLayout.LayoutParams cl = Ui.lp(Ui.WRAP, Ui.WRAP);
                cl.setMarginStart(dp(12));
                big.addView(ch, cl);
            }
            wc.addView(big);
            wc.addView(Ui.text(a, L.t("آخر قراءة: ") + Store.dateShort(last.t) + " • " + Store.clock(last.t)
                    + (ws.size() > 1 ? L.t("\nالقراءة السابقة: ") + Ui.num(ws.get(1).kg) + L.t(" كغ (") + Store.dateShort(ws.get(1).t) + ")" : ""), 12.5f, p.muted));
            if (!large) return wc;
            if (ws.size() > 1) Ui.add(wc, weightChart(ws), 12);
            Ui.add(wc, Ui.bold(a, L.t("السجل"), 14, p.ink), 12);
            int n = showAllW ? ws.size() : Math.min(6, ws.size());
            for (int i = 0; i < n; i++) wc.addView(weightRow(ws, i));
            if (ws.size() > 6) {
                TextView more = Ui.ghost(a, p, showAllW ? L.t("عرض أقل") : L.t("عرض كل السجل (") + ws.size() + ")");
                more.setOnClickListener(v -> { showAllW = !showAllW; a.refresh(); });
                Ui.add(wc, more, 8);
            }
        }
        return wc;
    }

    private View bpSec(Pal p, ArrayList<Health.Bp> bs, boolean large, long now) {
        // ================= blood pressure =================
        LinearLayout bc = Ui.card(a, p);
        bc.addView(titleRow(L.p("🩺  الضغط والنبض والأكسجين", "🩺  BP, pulse & oxygen"), v -> addBp(), v -> cleanup(false)));
        if (!bs.isEmpty()) {
            TextView ex = Ui.ghost(a, p, L.t("📄 تصدير تقرير PDF للطبيب (بالإنجليزية)"));
            ex.setOnClickListener(v -> exportDialog());
            bc.addView(ex);
            bc.addView(Ui.space(a, 8));
        }
        // latest temperature / pulse / oxygen logged without BP (no chart — just the values)
        Health.Vital tv = Store.latestTemp(a);
        long[] lp = Store.latestPulse(a), lo = Store.latestSpo2(a);
        StringBuilder vs = new StringBuilder();
        if (tv != null) vs.append("🌡️ ").append(String.format(Locale.US, "%.1f°", tv.temp)).append(" ").append(Health.temp(tv.temp).label).append("   ");
        if (bs.isEmpty() || (lp[0] > 0 && lp[1] > bs.get(0).t)) { if (lp[0] > 0) vs.append("❤️ ").append(lp[0]).append("   "); }
        if (bs.isEmpty() || (lo[0] > 0 && lo[1] > bs.get(0).t)) { if (lo[0] > 0) vs.append("🫁 ").append(lo[0]).append("%"); }
        if (vs.length() > 0) {
            TextView vt = Ui.bold(a, vs.toString().trim(), 13, p.ink);
            vt.setBackground(Ui.rounded(p.accentSoft, dp(12)));
            vt.setPadding(dp(12), dp(7), dp(12), dp(7));
            bc.addView(vt);
            bc.addView(Ui.space(a, 8));
        }
        if (bs.isEmpty()) bc.addView(Ui.text(a, L.t("لا توجد قراءات بعد — سجّل قراءة الضغط الأولى."), 13.5f, p.muted));
        else {
            Health.Bp last = bs.get(0);
            int lvl = Health.bpLevel(last.sys, last.dia);
            LinearLayout big = Ui.row(a);
            TextView val = Ui.black(a, last.sys + "/" + last.dia, 34, a.bpColor(lvl));
            val.setTextDirection(View.TEXT_DIRECTION_LTR);
            big.addView(val);
            big.addView(Ui.bold(a, L.t(" ملم زئبق"), 13, p.muted));
            bc.addView(big);
            TextView cat = Ui.bold(a, L.t(Health.BP_LABELS[lvl]), 13, a.bpColor(lvl));
            cat.setPadding(dp(10), dp(4), dp(10), dp(4));
            cat.setBackground(Ui.rounded(Pal.withAlpha(a.bpColor(lvl), 0x22), dp(12)));
            LinearLayout cr = Ui.row(a);
            cr.addView(cat);
            bc.addView(cr);
            LinearLayout extras = Ui.row(a);
            if (last.pulse > 0) extras.addView(miniStat(L.t("❤️ النبض"), last.pulse + " • " + Health.pulseLabel(last.pulse), p.bad), Ui.lpw(1));
            if (last.spo2 > 0) extras.addView(miniStat(L.t("🫁 الأكسجين"), last.spo2 + "% • " + Health.spo2Label(last.spo2), last.spo2 >= 95 ? p.good : p.warn), Ui.lpw(1));
            if (extras.getChildCount() > 0) Ui.add(bc, extras, 10);
            Ui.add(bc, Ui.text(a, L.t("آخر قراءة: ") + Store.dateShort(last.t) + L.t(" • الساعة ") + Store.clock(last.t), 12.5f, p.muted), 8);
            if (bs.size() > 1 && large) Ui.add(bc, bpChart(bs), 12);
            Ui.add(bc, Ui.bold(a, L.t("السجل"), 14, p.ink), 12);
            int n = showAllB ? bs.size() : Math.min(large ? 6 : 3, bs.size());
            for (int i = 0; i < n; i++) bc.addView(bpRow(bs, i));
            if (bs.size() > 6) {
                TextView more = Ui.ghost(a, p, showAllB ? L.t("عرض أقل") : L.t("عرض كل السجل (") + bs.size() + ")");
                more.setOnClickListener(v -> { showAllB = !showAllB; a.refresh(); });
                Ui.add(bc, more, 8);
            }
        }
        return bc;
    }

    private View titleRow(String title, View.OnClickListener add, View.OnClickListener clean) {
        Pal p = p();
        LinearLayout r = Ui.row(a);
        r.addView(Ui.bold(a, title, 17, p.ink), Ui.lpw(1));
        TextView c = Ui.roundIcon(a, p, "🧹", 40);
        c.setOnClickListener(clean);
        r.addView(c);
        TextView ad = Ui.roundIcon(a, p, "+", 40);
        LinearLayout.LayoutParams l = Ui.lp(dp(40), dp(40));
        l.setMarginStart(dp(8));
        ad.setLayoutParams(l);
        ad.setOnClickListener(add);
        r.addView(ad);
        r.setPadding(0, 0, 0, dp(8));
        return r;
    }

    private View miniStat(String label, String value, int color) {
        Pal p = p();
        LinearLayout c = Ui.col(a);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(4), dp(8), dp(4), dp(8));
        c.setBackground(Ui.rounded(Pal.withAlpha(color, p.night ? 0x22 : 0x14), dp(14)));
        TextView v = Ui.black(a, value, 15, color);
        v.setGravity(Gravity.CENTER);
        TextView l = Ui.text(a, label, 11, p.muted);
        l.setGravity(Gravity.CENTER);
        c.addView(v);
        c.addView(l);
        LinearLayout wrap = Ui.col(a);
        wrap.setPadding(dp(3), 0, dp(3), 0);
        wrap.addView(c);
        return wrap;
    }

    private View weightChart(ArrayList<Health.Weight> ws) {
        int n = Math.min(14, ws.size());
        double[] v = new double[n];
        String[] lbl = new String[n];
        for (int i = 0; i < n; i++) { Health.Weight w = ws.get(n - 1 - i); v[i] = w.kg; lbl[i] = Store.dateNum(w.t).replaceAll("/\\d{4}$", ""); }
        ChartView c = new ChartView(a);
        c.set(new double[][]{v}, new int[]{p().accent}, lbl, p());
        c.setLayoutParams(Ui.lp(Ui.MATCH, dp(150)));
        return c;
    }

    View bpChart(ArrayList<Health.Bp> bs) {
        int n = Math.min(14, bs.size());
        double[] s = new double[n], d = new double[n];
        String[] lbl = new String[n];
        for (int i = 0; i < n; i++) { Health.Bp b = bs.get(n - 1 - i); s[i] = b.sys; d[i] = b.dia; lbl[i] = Store.dateNum(b.t).replaceAll("/\\d{4}$", ""); }
        ChartView c = new ChartView(a);
        c.set(new double[][]{s, d}, new int[]{p().bad, p().info}, lbl, p());
        LinearLayout box = Ui.col(a);
        box.addView(c, Ui.lp(Ui.MATCH, dp(160)));
        LinearLayout leg = Ui.row(a);
        leg.setGravity(Gravity.CENTER);
        leg.addView(Ui.bold(a, L.t("● الانقباضي   "), 12, p().bad));
        leg.addView(Ui.bold(a, L.t("● الانبساطي"), 12, p().info));
        box.addView(leg);
        return box;
    }

    private View weightRow(ArrayList<Health.Weight> ws, int i) {
        Pal p = p();
        Health.Weight w = ws.get(i);
        LinearLayout r = Ui.row(a);
        r.setPadding(dp(4), dp(8), dp(4), dp(8));
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.bold(a, Ui.num(w.kg) + L.t(" كغ"), 15, p.ink));
        tc.addView(Ui.text(a, Store.dateShort(w.t) + " • " + Store.clock(w.t), 12, p.muted));
        r.addView(tc, Ui.lpw(1));
        if (i + 1 < ws.size()) {
            double d = w.kg - ws.get(i + 1).kg;
            if (Math.abs(d) >= 0.05) r.addView(Ui.bold(a, (d > 0 ? "▲ " : "▼ ") + Ui.num(Math.round(Math.abs(d) * 10) / 10.0), 12.5f, d > 0 ? p.warn : p.good));
        }
        r.setOnLongClickListener(v -> { confirmDeleteOne(true, w.t); return true; });
        return r;
    }

    View bpRow(ArrayList<Health.Bp> bs, int i) {
        Pal p = p();
        Health.Bp b = bs.get(i);
        int lvl = Health.bpLevel(b.sys, b.dia);
        LinearLayout r = Ui.row(a);
        r.setPadding(dp(4), dp(8), dp(4), dp(8));
        View dot = new View(a);
        dot.setBackground(Ui.oval(a.bpColor(lvl)));
        r.addView(dot, Ui.lp(dp(10), dp(10)));
        LinearLayout tc = Ui.col(a);
        TextView v = Ui.bold(a, b.sys + "/" + b.dia + (b.pulse > 0 ? "   ❤️ " + b.pulse : "") + (b.spo2 > 0 ? "   🫁 " + b.spo2 + "%" : ""), 15, p.ink);
        tc.addView(v);
        tc.addView(Ui.text(a, Store.dateShort(b.t) + " • " + Store.clock(b.t), 12, p.muted));
        LinearLayout.LayoutParams l = Ui.lpw(1);
        l.setMarginStart(dp(10));
        r.addView(tc, l);
        r.addView(Ui.text(a, L.t(Health.BP_LABELS[lvl]).split(" — ")[0], 12, a.bpColor(lvl)));
        r.setOnLongClickListener(x -> { confirmDeleteOne(false, b.t); return true; });
        return r;
    }

    private void confirmDeleteOne(boolean weight, long t) {
        Ui.dialog(a).setTitle(L.t("حذف هذه القراءة؟"))
                .setPositiveButton(L.t("حذف"), (d, w) -> {
                    if (weight) { ArrayList<Health.Weight> l = Store.weights(a); for (int i = 0; i < l.size(); i++) if (l.get(i).t == t) { l.remove(i); break; } Store.saveWeights(a, l); }
                    else { ArrayList<Health.Bp> l = Store.bps(a); for (int i = 0; i < l.size(); i++) if (l.get(i).t == t) { l.remove(i); break; } Store.saveBps(a, l); }
                    a.refresh();
                }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    // ================= add readings =================
    /** One screen for all readings: blood pressure + optional pulse, oxygen and temperature. */
    void addReading() { addBp(); }

    void addVitals() { addBp(); }

    /** Date/time row inside the add dialogs; t[0] holds the chosen time. */
    private TextView whenPicker(long[] t) {
        Pal p = p();
        TextView tv = Ui.pickerField(a, p, "🕒 " + Store.dateShort(t[0]) + " • " + Store.clock(t[0]));
        tv.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(t[0]);
            new DatePickerDialog(a, p.dialogTheme(), (dp, y, mo, dd) -> {
                Calendar cc = Calendar.getInstance();
                cc.setTimeInMillis(t[0]);
                cc.set(y, mo, dd);
                new TimePickerDialog(a, p.dialogTheme(), (tp, hh, mm) -> {
                    cc.set(Calendar.HOUR_OF_DAY, hh);
                    cc.set(Calendar.MINUTE, mm);
                    t[0] = Math.min(cc.getTimeInMillis(), System.currentTimeMillis());
                    tv.setText("🕒 " + Store.dateShort(t[0]) + " • " + Store.clock(t[0]));
                }, cc.get(Calendar.HOUR_OF_DAY), cc.get(Calendar.MINUTE), false).show();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        return tv;
    }

    void addWeight() {
        Pal p = p();
        LinearLayout box = Ui.col(a);
        ArrayList<Health.Weight> ws = Store.weights(a);
        if (!ws.isEmpty()) box.addView(Ui.text(a, L.t("آخر قراءة: ") + Ui.num(ws.get(0).kg) + L.t(" كغ — ") + Store.dateShort(ws.get(0).t), 13, p.muted));
        box.addView(Ui.label(a, p, L.t("الوزن (كغ)")));
        EditText kg = Ui.numberField(a, p, L.t("مثال: 76.5"), true);
        box.addView(kg);
        box.addView(Ui.label(a, p, L.t("التاريخ والوقت")));
        long[] t = {System.currentTimeMillis()};
        box.addView(whenPicker(t));
        Ui.dialog(a).setTitle(L.t("⚖️ تسجيل الوزن")).setView(Ui.padded(a, box))
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    double v = Ui.parse(kg, 0);
                    if (v < 2 || v > 400) { Ui.toast(a, L.t("أدخل وزناً صحيحاً")); return; }
                    ArrayList<Health.Weight> l = Store.weights(a);
                    l.add(new Health.Weight(t[0], v));
                    Health.sortWeights(l);
                    Store.saveWeights(a, l);
                    Ui.toast(a, L.t("✓ تم حفظ الوزن ") + Ui.num(v) + L.t(" كغ"));
                    a.refresh();
                }).setNegativeButton(L.t("إلغاء"), null).show();
        kg.requestFocus();
    }

    void addBp() {
        Pal p = p();
        LinearLayout box = Ui.col(a);
        LinearLayout r = Ui.row(a);
        LinearLayout c1 = Ui.col(a), c2 = Ui.col(a);
        box.addView(Ui.text(a, L.p("أدخل الانقباضي والانبساطي — معدل ضربات القلب اختياري.", "Enter systolic and diastolic — heart rate is optional."), 12.5f, p.muted));
        c1.addView(Ui.label(a, p, L.t("الانقباضي (العالي)")));
        EditText sys = Ui.numberField(a, p, "120", false);
        c1.addView(sys);
        c2.addView(Ui.label(a, p, L.t("الانبساطي (الواطي)")));
        EditText dia = Ui.numberField(a, p, "80", false);
        c2.addView(dia);
        r.addView(c1, Ui.lpw(1));
        View g = new View(a);
        r.addView(g, Ui.lp(dp(10), 1));
        r.addView(c2, Ui.lpw(1));
        box.addView(r);
        LinearLayout r2 = Ui.row(a);
        LinearLayout c3 = Ui.col(a), c4 = Ui.col(a);
        c3.addView(Ui.label(a, p, L.p("❤️ معدل ضربات القلب — اختياري", "❤️ Heart rate — optional")));
        EditText pulse = Ui.numberField(a, p, "72", false);
        c3.addView(pulse);
        c4.addView(Ui.label(a, p, L.t("الأكسجين % — اختياري")));
        EditText spo2 = Ui.numberField(a, p, "98", false);
        c4.addView(spo2);
        r2.addView(c3, Ui.lpw(1));
        box.addView(r2);
        EditText temp = Ui.numberField(a, p, "", true);   // oxygen / temperature are no longer asked (old data is kept)
        // show the previous reading for comparison while typing
        ArrayList<Health.Bp> prevL = Store.bps(a);
        if (!prevL.isEmpty()) {
            Health.Bp pv = prevL.get(0);
            TextView pt = Ui.text(a, L.p("القراءة السابقة: ", "Previous reading: ") + pv.sys + "/" + pv.dia + (pv.pulse > 0 ? "  ❤️ " + pv.pulse : "") + "  •  " + Store.dayName(pv.t) + " " + Store.clock(pv.t), 12.5f, p.muted);
            Ui.add(box, pt, 8);
        }
        box.addView(Ui.label(a, p, L.t("التاريخ والساعة")));
        long[] t = {System.currentTimeMillis()};
        box.addView(whenPicker(t));
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(Ui.padded(a, box));
        Ui.dialog(a).setTitle(L.p("🩺 تسجيل قياس", "🩺 Log a reading")).setView(sv)
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    int s = (int) Ui.parse(sys, 0), di = (int) Ui.parse(dia, 0), pu = (int) Ui.parse(pulse, 0), o = (int) Ui.parse(spo2, 0);
                    double tc = Ui.parse(temp, 0);
                    if (tc > 80) tc = (tc - 32) * 5 / 9;   // typed in °F
                    if (tc != 0 && (tc < 30 || tc > 44)) tc = 0;
                    if (pu != 0 && (pu < 25 || pu > 250)) pu = 0;
                    if (o != 0 && (o < 50 || o > 100)) o = 0;
                    boolean hasBp = s > 0 || di > 0;
                    if (hasBp && (s < 50 || s > 260 || di < 30 || di > 180 || di >= s)) { Ui.toast(a, L.t("أدخل قراءة ضغط صحيحة (الانقباضي أكبر من الانبساطي)")); return; }
                    if (!hasBp) { Ui.toast(a, L.p("أدخل قراءة الضغط (الانقباضي والانبساطي)", "Enter the BP reading (systolic and diastolic)")); return; }
                    StringBuilder msg = new StringBuilder("✓ ");
                    if (hasBp) {
                        ArrayList<Health.Bp> l = Store.bps(a);
                        l.add(new Health.Bp(t[0], s, di, pu, o));
                        Health.sortBp(l);
                        Store.saveBps(a, l);
                        msg.append(s).append("/").append(di).append(" — ").append(L.t(Health.BP_LABELS[Health.bpLevel(s, di)]));
                    }
                    // temperature (and pulse/oxygen without BP) go to the vitals log with the same time
                    if (tc > 0 || (!hasBp && (pu > 0 || o > 0))) {
                        ArrayList<Health.Vital> vl = Store.vitals(a);
                        vl.add(new Health.Vital(t[0], hasBp ? 0 : pu, hasBp ? 0 : o, Math.round(tc * 10) / 10.0));
                        Health.sortVitals(vl);
                        Store.saveVitals(a, vl);
                    }
                    if (!hasBp && pu > 0) msg.append("❤️ ").append(pu).append("  ");
                    if (!hasBp && o > 0) msg.append("🫁 ").append(o).append("%  ");
                    if (tc > 0) msg.append("  🌡️ ").append(String.format(Locale.US, "%.1f°", tc)).append(" ").append(Health.temp(tc).label);
                    Ui.toast(a, msg.toString().trim());
                    a.refresh();
                }).setNegativeButton(L.t("إلغاء"), null).show();
        sys.requestFocus();
    }

    // ================= cleanup =================
    /** Delete the newest N readings, readings older than N days, or all. */
    void cleanup(boolean weight) {
        Pal p = p();
        int total = weight ? Store.weights(a).size() : Store.bps(a).size();
        if (total == 0) { Ui.toast(a, L.t("لا توجد قراءات")); return; }
        LinearLayout box = Ui.col(a);
        box.addView(Ui.text(a, L.t("عدد القراءات المحفوظة: ") + total, 13.5f, p.muted));
        int[] mode = {0};
        TextView hint = Ui.label(a, p, L.t("عدد القراءات"));
        EditText n = Ui.numberField(a, p, "7", false);
        n.setText("7");
        box.addView(Ui.space(a, 8));
        box.addView(Ui.segmented(a, p, new String[]{L.t("آخر قراءات"), L.t("أقدم من أيام"), L.t("الكل")}, 0, v -> {
            mode[0] = v;
            hint.setText(v == 0 ? L.t("عدد القراءات الأخيرة التي ستُحذف") : v == 1 ? L.t("احذف القراءات الأقدم من (يوم)") : L.t("سيتم حذف كل القراءات"));
            n.setVisibility(v == 2 ? View.GONE : View.VISIBLE);
            if (v == 1) n.setText("8");
            if (v == 0) n.setText("7");
        }));
        box.addView(hint);
        hint.setText(L.t("عدد القراءات الأخيرة التي ستُحذف"));
        box.addView(n);
        Ui.dialog(a).setTitle(weight ? L.t("🧹 حذف قراءات الوزن") : L.t("🧹 حذف قراءات الضغط")).setView(Ui.padded(a, box))
                .setPositiveButton(L.t("حذف"), (d, w) -> {
                    int k = (int) Ui.parse(n, 0);
                    long now = System.currentTimeMillis();
                    int removed;
                    if (weight) {
                        ArrayList<Health.Weight> l = Store.weights(a);
                        if (mode[0] == 0) removed = Health.removeNewest(l, Math.max(0, k));
                        else if (mode[0] == 1) removed = Health.removeWeightsOlderThan(l, Math.max(0, k), now);
                        else { removed = l.size(); l.clear(); }
                        Store.saveWeights(a, l);
                    } else {
                        ArrayList<Health.Bp> l = Store.bps(a);
                        if (mode[0] == 0) removed = Health.removeNewest(l, Math.max(0, k));
                        else if (mode[0] == 1) removed = Health.removeBpOlderThan(l, Math.max(0, k), now);
                        else { removed = l.size(); l.clear(); }
                        Store.saveBps(a, l);
                    }
                    Ui.toast(a, L.t("تم حذف ") + removed + L.t(" قراءة"));
                    a.refresh();
                }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    // ================= PDF export =================
    static final int RC_EXPORT = 90;
    PdfExport.Options pendingExport;

    void exportDialog() {
        Pal p = p();
        PdfExport.Options o = new PdfExport.Options();
        ArrayList<Health.Bp> bs = Store.bps(a);
        long now = System.currentTimeMillis();
        o.to = now;
        o.from = Math.max(bs.isEmpty() ? now : bs.get(bs.size() - 1).t, now - 30 * 86_400_000L);
        LinearLayout box = Ui.col(a);
        box.addView(Ui.label(a, p, L.t("من تاريخ")));
        TextView fromT = Ui.pickerField(a, p, "📅 " + Store.dateShort(o.from) + "/" + PdfExport.fmt("yyyy", o.from));
        box.addView(fromT);
        box.addView(Ui.label(a, p, L.t("إلى تاريخ")));
        TextView toT = Ui.pickerField(a, p, "📅 " + Store.dateShort(o.to) + "/" + PdfExport.fmt("yyyy", o.to));
        box.addView(toT);
        TextView count = Ui.bold(a, "", 13.5f, p.night ? p.accentLight : p.accentDark);
        count.setPadding(0, dp(10), 0, 0);
        Runnable upd = () -> {
            int n = PdfExport.select(a, o).size();
            count.setText(L.t("📊 عدد القراءات في هذه الفترة: ") + n);
        };
        fromT.setOnClickListener(v -> pickDay(o.from, t -> { o.from = t; fromT.setText("📅 " + Store.dateShort(t) + "/" + PdfExport.fmt("yyyy", t)); upd.run(); }));
        toT.setOnClickListener(v -> pickDay(o.to, t -> { o.to = t; toT.setText("📅 " + Store.dateShort(t) + "/" + PdfExport.fmt("yyyy", t)); upd.run(); }));
        box.addView(count);
        TextView hint = Ui.text(a, L.p("💡 الأيام التي قيس فيها الضغط ٣ مرات أو أكثر تُلوَّن بالأصفر مع متوسط اليوم، ليميّزها الطبيب بسهولة.",
                "💡 Days with 3 or more readings are shaded amber with the day's average, so the doctor spots them easily."), 12, p.muted);
        Ui.add(box, hint, 6);
        // report type: everything chosen below, or the pressure table only
        LinearLayout extras = Ui.col(a);
        android.widget.Switch onlyBp = Ui.toggle(a, p, L.p("🩺 تقرير الضغط فقط (التاريخ والوقت والقراءات)", "🩺 Blood pressure only (dates, times, readings)"), false, v -> extras.setVisibility(v ? View.GONE : View.VISIBLE));
        Ui.add(box, onlyBp, 8);
        box.addView(extras);
        // patient: name (editable) and age
        android.widget.Switch swPat = Ui.toggle(a, p, L.p("👤 اسم المريض", "👤 Patient name"), true, v -> { });
        extras.addView(swPat);
        EditText nameF = Ui.field(a, p, L.p("الاسم كما سيظهر للطبيب", "Name as the doctor will see it"));
        nameF.setText(Store.name(a));
        extras.addView(nameF);
        android.widget.Switch swAge = Ui.toggle(a, p, L.p("🎂 العمر", "🎂 Age") + (Store.age(a) > 0 ? " (" + Store.age(a) + ")" : ""), Store.age(a) > 0, v -> { });
        extras.addView(swAge);
        android.widget.Switch swMeds = Ui.toggle(a, p, L.p("💊 الأدوية التي أتناولها", "💊 Medicines I take"), true, v -> { });
        extras.addView(swMeds);
        // conditions: tick which ones are copied into the report
        ArrayList<Profile.Item> conds = Store.conditions(a);
        java.util.HashSet<Long> chosen = new java.util.HashSet<>();
        if (!conds.isEmpty()) {
            extras.addView(Ui.label(a, p, L.p("🩹 الأمراض والحساسية التي تريد إضافتها", "🩹 Conditions and allergies to include")));
            for (Profile.Item it : conds) {
                if (it.type == Profile.LONG_MED) { chosen.add(it.id); continue; }
                chosen.add(it.id);
                android.widget.CheckBox cb = new android.widget.CheckBox(a);
                cb.setText((it.type == Profile.ALLERGY ? "⚠️ " : "• ") + L.t(it.name));
                cb.setTextColor(p.ink);
                cb.setChecked(true);
                cb.setOnCheckedChangeListener((bt, on) -> { if (on) chosen.add(it.id); else chosen.remove(it.id); });
                extras.addView(cb);
            }
        }
        EditText noteF = Ui.field(a, p, L.p("ملاحظة للطبيب (اختياري)", "Note for the doctor (optional)"));
        Ui.add(extras, noteF, 6);
        android.widget.Switch swLabs = Ui.toggle(a, p, L.t("إضافة آخر نتائج التحاليل"), false, v -> { });
        extras.addView(swLabs);
        extras.addView(Ui.label(a, p, L.p("📋 إضافات أخرى", "📋 More")));
        extras.addView(Ui.toggle(a, p, L.p("نسبة الالتزام بالأدوية", "Medication adherence"), false, v -> o.adherence = v));
        if (Care.hivesOn(a) && !Store.diary(a).isEmpty()) extras.addView(Ui.toggle(a, p, L.p("مفكرة الشرى (UAS7)", "Hives diary (UAS7)"), false, v -> o.diary = v));
        if (!Store.glasses(a).isEmpty()) extras.addView(Ui.toggle(a, p, L.p("عيارات النظارة", "Glasses prescription"), false, v -> o.glasses = v));
        extras.addView(Ui.toggle(a, p, L.p("المراجعة القادمة وأسئلتي للطبيب", "Next visit and my questions"), false, v -> o.visit = v));
        Runnable collect = () -> {
            boolean only = onlyBp.isChecked();
            o.patient = !only && (swPat.isChecked() || swAge.isChecked() || !chosen.isEmpty());
            o.patientName = swPat.isChecked() ? nameF.getText().toString().trim() : "-";
            o.age = swAge.isChecked();
            o.conditions = chosen;
            o.note = only ? "" : noteF.getText().toString();
            o.meds = !only && swMeds.isChecked();
            o.labs = !only && swLabs.isChecked();
            if (only) { o.adherence = false; o.diary = false; o.glasses = false; o.visit = false; }
        };
        upd.run();
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(Ui.padded(a, box));
        Ui.dialog(a).setTitle(L.p("📄 تقرير PDF للطبيب", "📄 PDF report for the doctor")).setView(sv)
                .setPositiveButton(L.t("↗ مشاركة"), (d, w) -> { collect.run(); share(o); })
                .setNeutralButton(L.t("💾 حفظ في الهاتف"), (d, w) -> {
                    collect.run();
                    pendingExport = o;
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("application/pdf")
                            .putExtra(android.content.Intent.EXTRA_TITLE, "BP-Report-" + PdfExport.fmt("yyyy-MM-dd", System.currentTimeMillis()) + ".pdf");
                    try { a.startActivityForResult(i, RC_EXPORT); } catch (Exception e) { Ui.toast(a, L.t("تعذّر فتح شاشة الحفظ")); }
                })
                .setNegativeButton(L.t("إلغاء"), null).show();
    }

    interface LongCb { void on(long t); }

    private void pickDay(long t, LongCb cb) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        new DatePickerDialog(a, p().dialogTheme(), (dp, y, mo, d) -> {
            Calendar cc = Calendar.getInstance();
            cc.set(y, mo, d, 12, 0, 0);
            cb.on(cc.getTimeInMillis());
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void share(PdfExport.Options o) {
        try {
            java.io.File dir = new java.io.File(a.getCacheDir(), "exports");
            dir.mkdirs();
            String name = "x_BP-Report-" + PdfExport.fmt("yyyy-MM-dd", System.currentTimeMillis()) + ".pdf";
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name))) { PdfExport.write(a, o, out); }
            Files.share(a, name, "Blood Pressure Report");
        } catch (Exception e) { Ui.toast(a, L.t("تعذّر إنشاء ملف PDF")); }
    }

    /** Writes the pending export to the file the user chose. */
    void saveExport(android.net.Uri u) {
        if (pendingExport == null || u == null) return;
        try (java.io.OutputStream out = a.getContentResolver().openOutputStream(u)) {
            PdfExport.write(a, pendingExport, out);
            Ui.toast(a, L.t("✓ تم حفظ التقرير في الهاتف"));
        } catch (Exception e) { Ui.toast(a, L.t("تعذّر حفظ الملف")); }
        pendingExport = null;
    }
}
