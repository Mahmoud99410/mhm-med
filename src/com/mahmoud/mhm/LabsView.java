package com.mahmoud.mhm;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;

/** Lab results inside "صحتي": medical info (blood group, hemoglobin), smart summary, latest values, history. */
public final class LabsView {
    public interface TestCb { void on(String key, String name); }

    private LabsView() {}

    /** Blood group + latest hemoglobin card. */
    static View medicalInfo(MainActivity a, Pal p) {
        LinearLayout c = Ui.card(a, p);
        c.addView(Ui.bold(a, L.t("🩺 معلوماتي الطبية"), 17, p.ink));
        LinearLayout r = Ui.row(a);
        String bg = Store.bloodGroup(a);
        View bt = tile(a, p, L.t("🩸 فصيلة الدم"), bg.isEmpty() ? L.t("اضغط للتحديد") : bg, bg.isEmpty() ? p.muted : p.bad);
        bt.setOnClickListener(v -> chooseBlood(a, p, a::refresh));
        r.addView(bt, Ui.lpw(1));
        View g = new View(a);
        r.addView(g, Ui.lp(Ui.dp(a, 10), 1));
        Labs.Result hb = latest(Store.labs(a), "hb");
        String hv = hb == null ? L.t("لا توجد قراءة") : Labs.fmt(hb.value) + " " + hb.unit;
        int hc = hb == null ? p.muted : hb.status() == 0 ? p.good : p.bad;
        View ht = tile(a, p, L.t("💪 قوة الدم (Hb)"), hv, hc);
        ht.setOnClickListener(v -> { if (hb != null) history(a, p, "hb", null); else manual(a, p, "hb", a::refresh); });
        r.addView(ht, Ui.lpw(1));
        Ui.add(c, r, 10);
        if (hb != null) c.addView(Ui.text(a, L.t("آخر قراءة للهيموغلوبين: ") + Store.dateShort(hb.date) + " — " + Labs.statusAr(hb), 12, p.muted));
        return c;
    }

    private static View tile(MainActivity a, Pal p, String label, String value, int color) {
        LinearLayout t = Ui.tinted(a, Pal.withAlpha(color, p.night ? 0x22 : 0x12), 16);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView l = Ui.text(a, label, 12, p.muted);
        l.setGravity(Gravity.CENTER);
        t.addView(l);
        TextView v = Ui.black(a, value, 17, color);
        v.setGravity(Gravity.CENTER);
        t.addView(v);
        Ui.pressable(t);
        return t;
    }

    static void chooseBlood(BaseActivity a, Pal p, Runnable done) {
        String cur = Store.bloodGroup(a);
        int sel = -1;
        for (int i = 0; i < Labs.BLOOD_GROUPS.length; i++) if (Labs.BLOOD_GROUPS[i].equals(cur)) sel = i;
        Ui.dialog(a).setTitle(L.t("🩸 فصيلة الدم")).setSingleChoiceItems(Labs.BLOOD_GROUPS, sel, (d, w) -> {
            Store.setBloodGroup(a, Labs.BLOOD_GROUPS[w]);
            d.dismiss();
            done.run();
        }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    static Labs.Result latest(ArrayList<Labs.Result> all, String key) {
        for (Labs.Result r : all) if (r.key.equals(key)) return r;   // list is newest first
        return null;
    }

    /** Main labs card. */
    static View card(MainActivity a, Pal p) { return card(a, p, true); }

    static View card(MainActivity a, Pal p, boolean big) {
        LinearLayout c = Ui.card(a, p);
        LinearLayout top = Ui.row(a);
        top.addView(Ui.bold(a, L.t("🧪 التحاليل الطبية"), 17, p.ink), Ui.lpw(1));
        TextView man = Ui.roundIcon(a, p, "✍", 40);
        man.setOnClickListener(v -> chooseTest(a, p, (key, name) -> manualNamed(a, p, key, name, a::refresh)));
        top.addView(man);
        c.addView(top);
        TextView scan = Ui.button(a, p, L.t("📷  قراءة تحليل من صورة أو PDF"));
        scan.setOnClickListener(v -> a.picker.ask("lab", L.t("قراءة تحاليل جديدة — يمكنك اختيار عدة صور أو ملفات PDF"), true, true));
        Ui.add(c, scan, 10);

        ArrayList<Labs.Result> all = Store.labs(a);
        if (all.isEmpty()) {
            Ui.add(c, Ui.text(a, L.t("صوّر ورقة التحليل أو اختر ملف PDF، وسيقرأ التطبيق الفحوصات وتاريخها تلقائياً، ثم يقارنها بالتحاليل السابقة (مثل الكرياتينين، قوة الدم، السكر التراكمي، فيتامين د…)."), 13, p.muted), 10);
            return c;
        }
        // latest per test, in order of recency
        LinkedHashMap<String, Labs.Result> latest = new LinkedHashMap<>();
        LinkedHashMap<String, Labs.Result> previous = new LinkedHashMap<>();
        for (Labs.Result r : all) {
            String k = key(r);
            if (!latest.containsKey(k)) latest.put(k, r);
            else if (!previous.containsKey(k) && Med.dayStart(r.date) != Med.dayStart(latest.get(k).date)) previous.put(k, r);
        }
        // smart summary
        ArrayList<String> worse = new ArrayList<>(), better = new ArrayList<>(), abnormal = new ArrayList<>();
        for (String k : latest.keySet()) {
            Labs.Result now = latest.get(k), prev = previous.get(k);
            int cmp = Labs.compare(now, prev);
            String nm = now.displayName();
            String pt = Labs.pctText(now);
            if (prev != null && cmp < 0) worse.add(nm + ": " + Labs.fmt(prev.value) + arrow() + Labs.fmt(now.value) + " " + now.unit + " (" + since(prev.date, now.date) + ")" + (pt.isEmpty() ? "" : " • " + pt));
            else if (prev != null && cmp > 0) better.add(nm + ": " + Labs.fmt(prev.value) + arrow() + Labs.fmt(now.value) + " " + now.unit);
            else if (now.status() == 1 || now.status() == -1) abnormal.add(nm + ": " + Labs.fmt(now.value) + " " + now.unit + (pt.isEmpty() ? " (" + Labs.statusAr(now) + ")" : " • " + pt));
        }
        if (!worse.isEmpty() || !better.isEmpty() || !abnormal.isEmpty()) {
            LinearLayout s = Ui.tinted(a, p.accentSoft, 16);
            s.addView(Ui.bold(a, L.t("💡 الخلاصة الذكية"), 14.5f, p.night ? p.accentLight : p.accentDark));
            int cap = big ? 99 : 3, k = 0;
            for (String w : worse) if (k++ < cap) s.addView(Ui.text(a, L.t("🔻 أسوأ من قبل — ") + w, 12.5f, p.bad));
            for (String w : better) if (k++ < cap) s.addView(Ui.text(a, L.t("✅ تحسّن — ") + w, 12.5f, p.good));
            for (String w : abnormal) if (k++ < cap) s.addView(Ui.text(a, "⚠️ " + w, 12.5f, p.warn));
            if (k > cap) s.addView(Ui.text(a, L.p("… و" + (k - cap) + " غيرها", "… and " + (k - cap) + " more"), 12, p.muted));
            s.addView(Ui.text(a, L.t("مقارنة آلية للمتابعة وليست تشخيصاً — ناقش النتائج مع طبيبك."), 11, p.muted));
            Ui.add(c, s, 12);
        }
        // old vs new
        int comparable = 0;
        for (String k : latest.keySet()) if (previous.containsKey(k)) comparable++;
        if (comparable > 0 && !big) {
            TextView allCmp = Ui.ghost(a, p, L.t("📊 مقارنة القديم بالجديد") + " (" + comparable + ")");
            allCmp.setOnClickListener(v -> comparisons(a, p));
            Ui.add(c, allCmp, 10);
        }
        if (comparable > 0 && big) {
            Ui.add(c, Ui.bold(a, L.t("📊 مقارنة القديم بالجديد"), 14, p.ink), 14);
            int n = 0;
            for (String k : latest.keySet()) {
                Labs.Result now = latest.get(k), prev = previous.get(k);
                if (prev == null) continue;
                c.addView(compareRow(a, p, now, prev));
                if (++n >= 3) break;
            }
            TextView allCmp = Ui.ghost(a, p, L.t("عرض كل المقارنات") + " (" + comparable + ")");
            allCmp.setOnClickListener(v -> comparisons(a, p));
            Ui.add(c, allCmp, 6);
        }
        // results list: newest analysis only / all / hidden (remembered)
        int mode = Store.prefs(a).getInt("labs_view", 0);
        LinearLayout rh = Ui.row(a);
        rh.addView(Ui.bold(a, L.t("🧾 آخر النتائج"), 14, p.ink), Ui.lpw(1));
        rh.addView(Ui.segmented(a, p, new String[]{L.p("الأحدث", "Newest"), L.p("الكل", "All"), L.p("إخفاء", "Hide")}, mode, v -> {
            Store.prefs(a).edit().putInt("labs_view", v).apply();
            a.refresh();
        }), Ui.lp(Ui.dp(a, 200), Ui.WRAP));
        Ui.add(c, rh, 14);
        if (mode == 2) return c;
        long newest = 0;
        for (Labs.Result r : latest.values()) newest = Math.max(newest, Med.dayStart(r.date));
        if (mode == 0) c.addView(Ui.text(a, L.p("نتائج آخر تحليل (" + Store.dateNum(newest) + ") — اضغط «الكل» لعرض كل الفحوصات", "Results of the latest analysis (" + Store.dateNum(newest) + ") — tap “All” for every test"), 11.5f, p.muted));
        // grouped by body system
        ArrayList<String> keys = new ArrayList<>(latest.keySet());
        if (mode == 0) { ArrayList<String> only = new ArrayList<>(); for (String k : keys) if (Med.dayStart(latest.get(k).date) == newest) only.add(k); keys = only; }
        int shown = 0;
        for (String g : Labs.GROUPS) {
            boolean header = false;
            for (String k : keys) {
                Labs.Result r = latest.get(k);
                Labs.Test t = Labs.test(r.key);
                String grp = t != null ? t.group : "أخرى";
                if (!grp.equals(g)) continue;
                if (!header) {
                    TextView h = Ui.bold(a, L.t(g), 12, p.night ? p.accentLight : p.accentDark);
                    h.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 2));
                    c.addView(h);
                    header = true;
                }
                c.addView(resultRow(a, p, r, previous.get(k)));
                if (++shown >= 60) break;
            }
        }
        return c;
    }

    private static String arrow() { return L.en() ? " → " : " ← "; }

    private static String key(Labs.Result r) { return "custom".equals(r.key) ? "c:" + r.name : r.key; }

    private static String since(long from, long to) {
        long days = Math.max(0, (to - from) / 86_400_000L);
        if (L.en()) {
            if (days < 1) return "same day";
            if (days < 30) return "in " + Store.days((int) days);
            long months = Math.round(days / 30.0);
            return months <= 1 ? "in a month" : "in " + months + " months";
        }
        if (days < 1) return L.t("نفس اليوم");
        if (days < 30) return L.t("خلال ") + Store.days((int) days);
        long months = Math.round(days / 30.0);
        return months <= 1 ? L.t("خلال شهر") : months == 2 ? L.t("خلال شهرين") : L.t("خلال ") + months + L.t(" أشهر");
    }

    /** Name block: app-language name + the other language / code. */
    private static LinearLayout names(BaseActivity a, Pal p, Labs.Result r, float size) {
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.bold(a, r.displayName(), size, p.ink));
        String o = r.otherName();
        if (!o.isEmpty()) {
            TextView ot = Ui.text(a, o, 11, p.muted);
            ot.setMaxLines(1);
            ot.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tc.addView(ot);
        }
        return tc;
    }

    private static View resultRow(MainActivity a, Pal p, Labs.Result r, Labs.Result prev) {
        LinearLayout row = Ui.row(a);
        row.setPadding(Ui.dp(a, 2), Ui.dp(a, 8), Ui.dp(a, 2), Ui.dp(a, 8));
        int st = r.status();
        int col = st == 0 ? p.good : st == 2 ? p.muted : p.bad;
        View dot = new View(a);
        dot.setBackground(Ui.oval(col));
        row.addView(dot, Ui.lp(Ui.dp(a, 10), Ui.dp(a, 10)));
        LinearLayout tc = names(a, p, r, 14.5f);
        String sub = Store.dateShort(r.date) + (Labs.rangeText(r).isEmpty() ? "" : L.t(" • الطبيعي ") + Labs.rangeText(r));
        tc.addView(Ui.text(a, sub, 11.5f, p.muted));
        String pt = Labs.pctText(r);
        if (!pt.isEmpty()) tc.addView(Ui.bold(a, pt, 11.5f, p.bad));
        LinearLayout.LayoutParams l = Ui.lpw(1);
        l.setMarginStart(Ui.dp(a, 10));
        row.addView(tc, l);
        LinearLayout vc = Ui.col(a);
        vc.setGravity(Gravity.END);
        TextView v = Ui.black(a, Labs.fmt(r.value) + " " + r.unit, 14.5f, col);
        v.setTextDirection(View.TEXT_DIRECTION_LTR);
        vc.addView(v);
        if (prev != null) {
            int c = Labs.compare(r, prev);
            String arrow = r.value > prev.value ? "▲" : r.value < prev.value ? "▼" : "＝";
            TextView pv = Ui.bold(a, arrow + " " + Labs.fmt(prev.value) + (c != 0 ? " • " + Labs.verdict(c) : ""), 11.5f, c > 0 ? p.good : c < 0 ? p.bad : p.muted);
            vc.addView(pv);
        }
        row.addView(vc);
        row.setOnClickListener(x -> history(a, p, r.key, "custom".equals(r.key) ? r.name : null));
        Ui.pressable(row);
        return row;
    }

    /** Old → new comparison row: dates, values, % change and verdict. */
    private static View compareRow(BaseActivity a, Pal p, Labs.Result now, Labs.Result prev) {
        int c = Labs.compare(now, prev);
        int col = c > 0 ? p.good : c < 0 ? p.bad : p.muted;
        LinearLayout box = Ui.tinted(a, Pal.withAlpha(col, p.night ? 0x1E : 0x10), 14);
        LinearLayout top = Ui.row(a);
        top.addView(names(a, p, now, 13.5f), Ui.lpw(1));
        TextView vd = Ui.bold(a, (c > 0 ? "✅ " : c < 0 ? "🔻 " : "＝ ") + Labs.verdict(c), 12.5f, col);
        top.addView(vd);
        box.addView(top);
        LinearLayout vals = Ui.row(a);
        vals.setPadding(0, Ui.dp(a, 6), 0, 0);
        vals.addView(cell(a, p, L.t("السابق"), Labs.fmt(prev.value) + " " + prev.unit, Store.dateNum(prev.date), prev.status()), Ui.lpw(1));
        TextView arr = Ui.bold(a, L.en() ? "→" : "←", 18, p.muted);
        arr.setGravity(Gravity.CENTER);
        vals.addView(arr, Ui.lp(Ui.dp(a, 28), Ui.WRAP));
        vals.addView(cell(a, p, L.t("الحالي"), Labs.fmt(now.value) + " " + now.unit, Store.dateNum(now.date), now.status()), Ui.lpw(1));
        box.addView(vals);
        double ch = Labs.change(now, prev);
        String line = Double.isNaN(ch) ? "" : L.t("التغيّر: ") + (ch > 0 ? "+" : ch < 0 ? "−" : "") + Labs.pct(Math.abs(ch));
        String pt = Labs.pctText(now);
        if (!pt.isEmpty()) line += (line.isEmpty() ? "" : "  •  ") + pt;
        else if (now.status() == 0) line += (line.isEmpty() ? "" : "  •  ") + L.t("ضمن الطبيعي");
        if (!line.isEmpty()) {
            TextView lt = Ui.text(a, line, 11.5f, p.ink);
            lt.setPadding(0, Ui.dp(a, 4), 0, 0);
            box.addView(lt);
        }
        LinearLayout wrap = Ui.col(a);
        wrap.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
        wrap.addView(box);
        final String k = now.key, cn = "custom".equals(now.key) ? now.name : null;
        if (a instanceof MainActivity) {
            box.setOnClickListener(x -> history((MainActivity) a, p, k, cn));
            Ui.pressable(box);
        }
        return wrap;
    }

    private static View cell(BaseActivity a, Pal p, String label, String value, String date, int st) {
        LinearLayout c = Ui.col(a);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView l = Ui.text(a, label + " • " + date, 10.5f, p.muted);
        l.setGravity(Gravity.CENTER);
        c.addView(l);
        TextView v = Ui.black(a, value, 14, st == 0 ? p.good : st == 2 ? p.ink : p.bad);
        v.setGravity(Gravity.CENTER);
        v.setTextDirection(View.TEXT_DIRECTION_LTR);
        c.addView(v);
        return c;
    }

    /** All old-vs-new comparisons, grouped by body system; also first-ever vs latest when there are 3+ readings. */
    static void comparisons(MainActivity a, Pal p) {
        ArrayList<Labs.Result> all = Store.labs(a);
        LinkedHashMap<String, ArrayList<Labs.Result>> by = new LinkedHashMap<>();
        for (Labs.Result r : all) {
            String k = key(r);
            ArrayList<Labs.Result> l = by.get(k);
            if (l == null) { l = new ArrayList<>(); by.put(k, l); }
            if (l.isEmpty() || Med.dayStart(l.get(l.size() - 1).date) != Med.dayStart(r.date)) l.add(r);   // newest first, one per day
        }
        LinearLayout box = Ui.col(a);
        int better = 0, worse = 0, same = 0;
        for (ArrayList<Labs.Result> l : by.values()) if (l.size() > 1) {
            int c = Labs.compare(l.get(0), l.get(1));
            if (c > 0) better++; else if (c < 0) worse++; else same++;
        }
        box.addView(Ui.bold(a, "✅ " + better + " " + L.t("تحسّن") + "   🔻 " + worse + " " + L.t("أسوأ") + "   ＝ " + same + " " + L.t("مستقر"), 13.5f, p.ink));
        for (String g : Labs.GROUPS) {
            boolean header = false;
            for (String k : by.keySet()) {
                ArrayList<Labs.Result> l = by.get(k);
                if (l.size() < 2) continue;
                Labs.Test t = Labs.test(l.get(0).key);
                if (!(t != null ? t.group : "أخرى").equals(g)) continue;
                if (!header) {
                    TextView h = Ui.bold(a, L.t(g), 13, p.night ? p.accentLight : p.accentDark);
                    h.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 2));
                    box.addView(h);
                    header = true;
                }
                box.addView(compareRow(a, p, l.get(0), l.get(1)));
                if (l.size() > 2) {
                    Labs.Result first = l.get(l.size() - 1);
                    double ch = Labs.change(l.get(0), first);
                    int c = Labs.compare(l.get(0), first);
                    String s = L.t("منذ أول تحليل") + " (" + Store.dateNum(first.date) + ", " + Labs.fmt(first.value) + "): "
                            + (Double.isNaN(ch) ? "" : (ch > 0 ? "+" : ch < 0 ? "−" : "") + Labs.pct(Math.abs(ch)) + " • ") + Labs.verdict(c)
                            + "  —  " + l.size() + " " + L.t("قراءات");
                    TextView ft = Ui.text(a, s, 11.5f, c > 0 ? p.good : c < 0 ? p.bad : p.muted);
                    ft.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), Ui.dp(a, 4));
                    box.addView(ft);
                }
            }
        }
        box.addView(Ui.text(a, L.t("مقارنة آلية للمتابعة وليست تشخيصاً — ناقش النتائج مع طبيبك."), 11, p.muted));
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(Ui.padded(a, box));
        Ui.dialog(a).setTitle(L.t("📊 مقارنة التحاليل")).setView(sv).setPositiveButton(L.t("إغلاق"), null).show();
    }

    /** History of one test: chart + list, delete or add. */
    static void history(MainActivity a, Pal p, String key, String customName) {
        ArrayList<Labs.Result> list = new ArrayList<>();
        for (Labs.Result r : Store.labs(a)) if (r.key.equals(key) && (customName == null || customName.equals(r.name))) list.add(r);
        if (list.isEmpty()) return;
        LinearLayout box = Ui.col(a);
        Labs.Result last = list.get(0);
        String o = last.otherName();
        if (!o.isEmpty()) box.addView(Ui.bold(a, o, 12.5f, p.ink));
        if (!Labs.rangeText(last).isEmpty()) box.addView(Ui.text(a, L.t("الطبيعي: ") + Labs.rangeText(last) + " " + last.unit, 12.5f, p.muted));
        if (list.size() > 1) {
            int n = Math.min(12, list.size());
            double[] v = new double[n];
            String[] lb = new String[n];
            for (int i = 0; i < n; i++) { Labs.Result r = list.get(n - 1 - i); v[i] = r.value; lb[i] = Store.dateNum(r.date); }
            ChartView ch = new ChartView(a);
            ch.set(new double[][]{v}, new int[]{p.accent}, lb, p);
            box.addView(ch, Ui.lp(Ui.MATCH, Ui.dp(a, 150)));
        }
        for (int i = 0; i < list.size(); i++) {
            Labs.Result r = list.get(i), prev = i + 1 < list.size() ? list.get(i + 1) : null;
            LinearLayout row = Ui.row(a);
            row.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
            int st = r.status();
            LinearLayout lc = Ui.col(a);
            lc.addView(Ui.text(a, Store.dateNum(r.date), 13, p.ink));
            String pt = Labs.pctText(r);
            if (!pt.isEmpty()) lc.addView(Ui.text(a, pt, 11, p.bad));
            row.addView(lc, Ui.lpw(1));
            int c = Labs.compare(r, prev);
            LinearLayout rc = Ui.col(a);
            rc.setGravity(Gravity.END);
            TextView vt = Ui.bold(a, Labs.fmt(r.value) + " " + r.unit, 13.5f, st == 0 ? p.good : st == 2 ? p.ink : p.bad);
            vt.setTextDirection(View.TEXT_DIRECTION_LTR);
            rc.addView(vt);
            if (prev != null) {
                double ch = Labs.change(r, prev);
                String cs = (Double.isNaN(ch) ? "" : (ch > 0 ? "+" : ch < 0 ? "−" : "") + Labs.pct(Math.abs(ch)) + " • ") + Labs.verdict(c);
                rc.addView(Ui.text(a, (c > 0 ? "✅ " : c < 0 ? "🔻 " : "") + cs, 11, c > 0 ? p.good : c < 0 ? p.bad : p.muted));
            }
            row.addView(rc);
            final long id = r.id;
            row.setOnLongClickListener(x -> {
                Ui.dialog(a).setTitle(L.t("حذف هذه النتيجة؟")).setPositiveButton(L.t("حذف"), (d, w) -> {
                    ArrayList<Labs.Result> all = Store.labs(a);
                    for (int k = 0; k < all.size(); k++) if (all.get(k).id == id) { all.remove(k); break; }
                    Store.saveLabs(a, all);
                    a.refresh();
                }).setNegativeButton(L.t("إلغاء"), null).show();
                return true;
            });
            box.addView(row);
        }
        box.addView(Ui.text(a, L.t("اضغط مطولاً على نتيجة لحذفها"), 11, p.muted));
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(Ui.padded(a, box));
        Ui.dialog(a).setTitle("🧪 " + last.displayName()).setView(sv)
                .setPositiveButton(L.t("إغلاق"), null)
                .setNeutralButton(L.t("＋ نتيجة جديدة"), (d, w) -> manualNamed(a, p, key, customName, a::refresh)).show();
    }

    /** Pick a test from the catalogue (searchable, Arabic / English / code) or "other". */
    static void chooseTest(BaseActivity a, Pal p, TestCb cb) {
        LinearLayout box = Ui.col(a);
        EditText q = Ui.field(a, p, L.t("🔍 ابحث: فيتامين، B12، Ferritin، سكر…"));
        box.addView(q);
        LinearLayout list = Ui.col(a);
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(list);
        box.addView(sv, Ui.lp(Ui.MATCH, Ui.dp(a, 380)));
        android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        Runnable fill = () -> {
            list.removeAllViews();
            String f = q.getText().toString().trim().toLowerCase(java.util.Locale.US);
            for (String g : Labs.GROUPS) {
                boolean header = false;
                for (Labs.Test t : Labs.TESTS) {
                    if (!t.group.equals(g)) continue;
                    if (!f.isEmpty() && !(t.ar.toLowerCase(java.util.Locale.US).contains(f) || t.en.toLowerCase(java.util.Locale.US).contains(f)
                            || t.code.toLowerCase(java.util.Locale.US).contains(f) || t.key.contains(f))) continue;
                    if (!header) {
                        TextView h = Ui.bold(a, L.t(g), 12, p.night ? p.accentLight : p.accentDark);
                        h.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 2));
                        list.addView(h);
                        header = true;
                    }
                    LinearLayout row = Ui.col(a);
                    row.setPadding(Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8));
                    row.addView(Ui.bold(a, t.name(), 14, p.ink));
                    row.addView(Ui.text(a, t.other(), 11.5f, p.muted));
                    final String k = t.key;
                    row.setOnClickListener(v -> { if (dlg[0] != null) dlg[0].dismiss(); cb.on(k, null); });
                    Ui.pressable(row);
                    list.addView(row);
                }
            }
            TextView other = Ui.ghost(a, p, L.t("➕ فحص آخر غير موجود في القائمة…"));
            other.setOnClickListener(v -> {
                if (dlg[0] != null) dlg[0].dismiss();
                EditText n = Ui.field(a, p, L.t("اسم الفحص"));
                n.setText(q.getText());
                Ui.dialog(a).setTitle(L.t("اسم الفحص")).setView(Ui.padded(a, n)).setPositiveButton(L.t("التالي"), (dd, ww) -> {
                    String s = n.getText().toString().trim();
                    if (!s.isEmpty()) cb.on("custom", s);
                }).setNegativeButton(L.t("إلغاء"), null).show();
            });
            Ui.add(list, other, 8);
        };
        q.addTextChangedListener(new OnboardingActivity.Watch(fill));
        fill.run();
        dlg[0] = Ui.dialog(a).setTitle(L.t("اختر الفحص")).setView(Ui.padded(a, box)).setNegativeButton(L.t("إلغاء"), null).show();
    }

    static void manual(MainActivity a, Pal p, String key, Runnable done) { manualNamed(a, p, key, null, done); }

    /** Manual entry of one result. */
    static void manualNamed(BaseActivity a, Pal p, String key, String customName, Runnable done) {
        Labs.Test t = Labs.test(key);
        LinearLayout box = Ui.col(a);
        box.addView(Ui.label(a, p, L.t("القيمة")));
        EditText v = Ui.numberField(a, p, "", true);
        box.addView(v);
        box.addView(Ui.label(a, p, L.t("الوحدة")));
        String[] units = t != null ? new String[t.units.length] : new String[0];
        for (int i = 0; i < units.length; i++) units[i] = t.units[i].name.isEmpty() ? "—" : t.units[i].name;
        int[] unitSel = {0};
        EditText customUnit = Ui.field(a, p, L.t("مثال: mg/dL"));
        if (units.length > 0) box.addView(Ui.chips(a, p, units, 0, i -> unitSel[0] = i));
        else box.addView(customUnit);
        box.addView(Ui.label(a, p, L.t("التاريخ")));
        long[] date = {System.currentTimeMillis()};
        TextView dt = Ui.pickerField(a, p, "📅 " + Store.dateShort(date[0]));
        dt.setOnClickListener(x -> {
            Calendar c = Calendar.getInstance();
            new DatePickerDialog(a, p.dialogTheme(), (dp, y, mo, d) -> {
                Calendar cc = Calendar.getInstance();
                cc.set(y, mo, d, 9, 0, 0);
                date[0] = cc.getTimeInMillis();
                dt.setText("📅 " + Store.dateShort(date[0]));
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        box.addView(dt);
        String title = t != null ? t.name() : customName;
        Ui.dialog(a).setTitle("🧪 " + title).setView(Ui.padded(a, box)).setPositiveButton(L.t("حفظ"), (d, w) -> {
            double val = Ui.parse(v, 0);
            if (val <= 0) { Ui.toast(a, L.t("أدخل قيمة صحيحة")); return; }
            Labs.Result r = new Labs.Result();
            r.key = key;
            r.name = customName == null ? "" : customName;
            r.value = val;
            r.date = date[0];
            if (t != null) {
                Labs.Unit u = t.units[unitSel[0]];
                r.unit = u.name;
                r.low = u.lo();
                r.high = u.hi();
                if (t.better == Labs.LOWER && r.low == 0) r.low = Double.NaN;
            } else r.unit = customUnit.getText().toString().trim();
            ArrayList<Labs.Result> one = new ArrayList<>();
            one.add(r);
            Store.addLabs(a, one);
            Ui.toast(a, L.t("✓ تم الحفظ"));
            done.run();
        }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    /** Called after picking a lab photo/PDF: creates a report and opens the reader. */
    /** One report per chosen file; the scan screen reads them all and groups them by test date. */
    static void startScan(MainActivity a, java.util.List<String> files) {
        int[] ids = new int[files.size()];
        long now = System.currentTimeMillis();
        for (int i = 0; i < files.size(); i++) {
            Files.Report r = new Files.Report();
            r.id = Files.newReportId(a);
            r.type = 1;
            r.date = now;
            r.title = L.t("تحليل مخبري");
            r.files.add(files.get(i));
            Files.saveReport(a, r);
            ids[i] = r.id;
        }
        a.startActivity(new Intent(a, LabScanActivity.class).putExtra(LabScanActivity.EXTRA_REPORTS, ids));
    }
}
