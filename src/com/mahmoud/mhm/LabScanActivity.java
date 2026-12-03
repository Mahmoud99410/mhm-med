package com.mahmoud.mhm;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;

/**
 * Reads one or more lab reports (photos or PDFs) on the phone, extracts tests, values, the sample date
 * and the blood group, groups files that belong to the same test date, and lets the user check and
 * correct everything before saving it as health data.
 */
public class LabScanActivity extends BaseActivity implements OcrEngine.Listener {
    public static final String EXTRA_REPORT = "report";
    public static final String EXTRA_REPORTS = "reports";

    /** One analysis date: one or more reports/files and the results read from them. */
    static final class Batch {
        final ArrayList<Files.Report> reports = new ArrayList<>();
        String text = "", error = null;
        Labs.Parsed parsed = new Labs.Parsed();
        long date;
        boolean dateFound;
        final ArrayList<EditText> fields = new ArrayList<>();
        final ArrayList<CheckBox> checks = new ArrayList<>();
    }

    private final ArrayList<Batch> batches = new ArrayList<>();
    private ArrayList<Batch> groups = new ArrayList<>();
    private int reading = 0;
    private OcrEngine engine;
    private LinearLayout body;
    private TextView progress, step;
    private String bloodGroup = "";
    private CheckBox bloodCheck;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Labs.female = Store.sex(this) == Health.FEMALE;
        int[] ids = getIntent().getIntArrayExtra(EXTRA_REPORTS);
        if (ids == null) ids = new int[]{getIntent().getIntExtra(EXTRA_REPORT, -1)};
        for (int id : ids) {
            Files.Report r = Files.report(this, id);
            if (r == null || r.files.isEmpty()) continue;
            Batch bt = new Batch();
            bt.reports.add(r);
            batches.add(bt);
        }
        FrameLayout[] root = new FrameLayout[1];
        LinearLayout col = scrollPage(root);
        String sub = batches.size() == 1 ? batches.get(0).reports.get(0).title
                : L.p(batches.size() + L.t(" ملفات"), batches.size() + " files");
        View[] h = Ui.header(this, p, L.t("قراءة التحاليل"), sub, true);
        col.addView(h[0]);
        body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);
        if (batches.isEmpty()) {
            Ui.addCard(body, msgCard("📄", L.t("لا توجد صفحات في هذا التقرير"), L.t("أضف صورة أو ملف PDF للتقرير أولاً.")));
            return;
        }
        // progress card
        LinearLayout pc = Ui.card(this, p);
        pc.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView icon = Ui.text(this, "🔍", 44, p.ink);
        icon.setGravity(Gravity.CENTER);
        pc.addView(icon);
        ObjectAnimator spin = ObjectAnimator.ofFloat(icon, View.ROTATION, -12f, 12f);
        spin.setDuration(600);
        spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setRepeatMode(ValueAnimator.REVERSE);
        spin.start();
        TextView t = Ui.bold(this, L.t("جارٍ قراءة التحاليل على هاتفك…"), 16, p.ink);
        t.setGravity(Gravity.CENTER);
        Ui.add(pc, t, 8);
        step = Ui.bold(this, "", 13.5f, p.night ? p.accentLight : p.accentDark);
        step.setGravity(Gravity.CENTER);
        pc.addView(step);
        progress = Ui.text(this, L.t("قد يستغرق ذلك من ثوانٍ إلى دقيقة حسب عدد الصفحات"), 13, p.muted);
        progress.setGravity(Gravity.CENTER);
        pc.addView(progress);
        TextView priv = Ui.text(this, L.t("🔒 القراءة تتم داخل الهاتف ولا يُرسل أي شيء للإنترنت"), 12, p.muted);
        priv.setGravity(Gravity.CENTER);
        Ui.add(pc, priv, 10);
        Ui.addCard(body, pc);
        engine = new OcrEngine(this, root[0], this);
        readNext();
    }

    private void readNext() {
        Batch bt = batches.get(reading);
        String label = batches.size() > 1 ? L.p("الملف " + (reading + 1) + L.t(" من ") + batches.size(), "File " + (reading + 1) + " of " + batches.size()) : L.t("الملف");
        if (step != null) step.setText(label);
        engine.read(bt.reports.get(0).files, label);
    }

    @Override public void onProgress(String msg) { if (progress != null) progress.setText(msg); }

    @Override
    public void onError(String msg) {
        batches.get(reading).error = msg;
        advance();
    }

    @Override
    public void onDone(String text) {
        batches.get(reading).text = text == null ? "" : text;
        advance();
    }

    private void advance() {
        reading++;
        if (reading < batches.size()) { readNext(); return; }
        if (engine != null) { engine.destroy(); engine = null; }
        boolean anyText = false;
        for (Batch bt : batches) if (bt.error == null) anyText = true;
        if (!anyText) { showError(batches.get(0).error); return; }
        group();
        showReview();
    }

    private void showError(String msg) {
        body.removeAllViews();
        Ui.addCard(body, msgCard("⚠️", L.t("تعذّرت قراءة الملف"), L.t("قد تكون الصورة غير واضحة. جرّب صورة أوضح بإضاءة جيدة، أو أدخل النتائج يدوياً.") + "\n(" + msg + ")"));
        LinearLayout c = Ui.card(this, p);
        TextView manual = Ui.button(this, p, L.t("✍️ إدخال النتائج يدوياً"));
        manual.setOnClickListener(v -> {
            groups = new ArrayList<>();
            Batch bt = batches.get(0);
            bt.parsed = new Labs.Parsed();
            bt.date = bt.reports.get(0).date;
            groups.add(bt);
            showReview();
        });
        c.addView(manual);
        Ui.addCard(body, c);
    }

    /** Parses every file and merges files of the same test date (a file without a date joins the one before it). */
    private void group() {
        groups = new ArrayList<>();
        Batch last = null;
        for (Batch bt : batches) {
            bt.parsed = bt.error == null ? Labs.parse(bt.text) : new Labs.Parsed();
            bt.dateFound = bt.parsed.date != 0;
            bt.date = bt.dateFound ? bt.parsed.date : bt.reports.get(0).date;
            if (bloodGroup.isEmpty()) bloodGroup = bt.parsed.bloodGroup;
            Batch target = null;
            if (bt.dateFound) {
                for (Batch g : groups) if (g.dateFound && Med.dayStart(g.date) == Med.dayStart(bt.date)) { target = g; break; }
            } else if (last != null && batches.size() > 1 && bt.error == null) target = last;
            if (target == null) { groups.add(bt); last = bt; continue; }
            target.reports.addAll(bt.reports);
            target.text += "\n" + bt.text;
            for (Labs.Result r : bt.parsed.results) {
                boolean dup = false;
                for (Labs.Result o : target.parsed.results) if (o.key.equals(r.key)) { dup = true; break; }
                if (!dup) target.parsed.results.add(r);
            }
            last = target;
        }
        // oldest first, so the newest analysis is compared with the older ones in this same batch
        Collections.sort(groups, (x, y) -> Long.compare(x.date, y.date));
    }

    private View msgCard(String emoji, String title, String text) {
        LinearLayout c = Ui.card(this, p);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView e = Ui.text(this, emoji, 40, p.ink);
        e.setGravity(Gravity.CENTER);
        c.addView(e);
        TextView t = Ui.bold(this, title, 17, p.ink);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView s = Ui.text(this, text, 13.5f, p.muted);
        s.setGravity(Gravity.CENTER);
        c.addView(s);
        return c;
    }

    // ================================================================ review
    private void showReview() {
        body.removeAllViews();
        int total = 0, failed = 0;
        for (Batch g : groups) total += g.parsed.results.size();
        for (Batch bt : batches) if (bt.error != null) failed++;

        LinearLayout top = Ui.card(this, p);
        String found = total == 0 ? L.t("لم يتم التعرف على فحوصات معروفة")
                : L.p("✓ تم العثور على " + total + (total == 1 ? L.t(" فحص") : total <= 10 ? L.t(" فحوصات") : L.t(" فحصاً")), "✓ Found " + total + (total == 1 ? " test" : " tests"));
        top.addView(Ui.bold(this, found, 17, total > 0 ? p.good : p.warn));
        if (groups.size() > 1)
            top.addView(Ui.text(this, L.p("في " + groups.size() + L.t(" تحاليل بتواريخ مختلفة — كل تحليل يُحفظ بتاريخه، وتتم مقارنة الأحدث بالأقدم تلقائياً."),
                    "In " + groups.size() + " analyses with different dates — each is saved with its own date and the newer ones are compared with the older ones."), 13, p.ink));
        top.addView(Ui.text(this, L.t("راجع القيم وصحّح أي رقم قبل الحفظ — القراءة الآلية قد تخطئ أحياناً."), 13, p.muted));
        if (failed > 0) top.addView(Ui.text(this, L.p("⚠️ تعذّرت قراءة " + failed + L.t(" من الملفات"), "⚠️ " + failed + " file(s) could not be read"), 12.5f, p.warn));
        if (!bloodGroup.isEmpty()) {
            LinearLayout bg = Ui.tinted(this, Pal.withAlpha(p.bad, 0x1A), 14);
            bloodCheck = new CheckBox(this);
            bloodCheck.setChecked(true);
            String cur = Store.bloodGroup(this);
            bloodCheck.setText(L.t("🩸 فصيلة الدم: ") + bloodGroup + L.t(" — حفظها في ملفي") + (cur.isEmpty() ? "" : " (" + L.t("الحالية: ") + cur + ")"));
            bloodCheck.setTextColor(p.ink);
            bg.addView(bloodCheck);
            Ui.add(top, bg, 12);
        }
        Ui.addCard(body, top);

        for (int gi = 0; gi < groups.size(); gi++) Ui.addCard(body, groupCard(gi));

        LinearLayout act = Ui.card(this, p);
        TextView save = Ui.button(this, p, L.t("✓  حفظ النتائج في ملفي الصحي"));
        save.setOnClickListener(v -> save());
        act.addView(save);
        StringBuilder raw = new StringBuilder();
        for (Batch bt : batches) if (!bt.text.trim().isEmpty()) raw.append(raw.length() > 0 ? "\n\n────────\n\n" : "").append(bt.text.trim());
        if (raw.length() > 0) {
            TextView rv = Ui.ghost(this, p, L.t("عرض النص المقروء من التقرير"));
            rv.setOnClickListener(v -> {
                TextView tv = Ui.text(this, raw.toString(), 12, p.ink);
                tv.setTextIsSelectable(true);
                tv.setTextDirection(View.TEXT_DIRECTION_LTR);
                android.widget.ScrollView sv = new android.widget.ScrollView(this);
                sv.addView(Ui.padded(this, tv));
                Ui.dialog(this).setTitle(L.t("النص المقروء")).setView(sv).setPositiveButton(L.t("إغلاق"), null).show();
            });
            Ui.add(act, rv, 8);
        }
        TextView note = Ui.text(this, L.t("ℹ️ المقارنات في التطبيق مساعدة للمتابعة فقط وليست تشخيصاً طبياً — راجع طبيبك دائماً."), 12, p.muted);
        Ui.add(act, note, 10);
        Ui.addCard(body, act);
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }

    private View groupCard(int gi) {
        Batch g = groups.get(gi);
        g.fields.clear();
        g.checks.clear();
        LinearLayout card = Ui.card(this, p);
        LinearLayout head = Ui.row(this);
        String title = groups.size() > 1 ? L.p("🧪 التحليل " + (gi + 1), "🧪 Analysis " + (gi + 1)) : L.t("🧪 النتائج");
        head.addView(Ui.bold(this, title, 16, p.ink), Ui.lpw(1));
        int files = 0;
        for (Files.Report r : g.reports) files += r.files.size();
        head.addView(Ui.text(this, files == 1 ? L.p("ملف واحد", "1 file") : L.p(files + L.t(" ملفات"), files + " files"), 12, p.muted));
        card.addView(head);
        card.addView(Ui.label(this, p, g.dateFound ? L.t("تاريخ التحليل (تم استخراجه من التقرير)") : L.t("تاريخ التحليل (لم يُعثر عليه — اختره)")));
        TextView dt = Ui.pickerField(this, p, "📅 " + Store.dateLong(g.date));
        dt.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(g.date);
            new DatePickerDialog(this, p.dialogTheme(), (dp, y, mo, d) -> {
                Calendar cc = Calendar.getInstance();
                cc.set(y, mo, d, 9, 0, 0);
                snapshotValues();
                g.date = cc.getTimeInMillis();
                g.dateFound = true;
                showReview();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        card.addView(dt);
        if (g.parsed.results.isEmpty()) {
            Ui.add(card, Ui.text(this, L.t("لم يتم التعرف على فحوصات في هذا الملف — يمكنك إضافتها يدوياً."), 12.5f, p.warn), 8);
        }
        ArrayList<Labs.Result> pool = comparePool(g);
        String lastGroup = null;
        for (Labs.Result r : sortedByGroup(g.parsed.results)) {
            Labs.Test t = Labs.test(r.key);
            String grp = t != null ? t.group : "أخرى";
            if (!grp.equals(lastGroup)) {
                TextView h = Ui.bold(this, L.t(grp), 12, p.night ? p.accentLight : p.accentDark);
                h.setPadding(0, dp(12), 0, 0);
                card.addView(h);
                lastGroup = grp;
            }
            card.addView(row(g, r, pool));
        }
        TextView add = Ui.ghost(this, p, L.t("＋ إضافة فحص يدوياً"));
        add.setOnClickListener(v -> LabsView.chooseTest(this, p, (key, name) -> {
            Labs.Result r = new Labs.Result();
            r.key = key;
            r.name = name;
            Labs.Test t = Labs.test(key);
            if (t != null) { r.unit = t.units[0].name; r.low = t.units[0].lo(); r.high = t.units[0].hi(); if (t.better == Labs.LOWER && r.low == 0) r.low = Double.NaN; }
            r.value = 0;
            r.include = true;
            snapshotValues();
            g.parsed.results.add(r);
            showReview();
        }));
        Ui.add(card, add, 10);
        return card;
    }

    /** Keeps the review list in the same body-system order as the rest of the app (fields are filled in this order too). */
    private static ArrayList<Labs.Result> sortedByGroup(ArrayList<Labs.Result> in) {
        ArrayList<Labs.Result> out = new ArrayList<>();
        for (String g : Labs.GROUPS)
            for (Labs.Result r : in) {
                Labs.Test t = Labs.test(r.key);
                if ((t != null ? t.group : "أخرى").equals(g)) out.add(r);
            }
        for (Labs.Result r : in) if (!out.contains(r)) out.add(r);
        in.clear();
        in.addAll(out);
        return in;
    }

    /** Saved history plus the other analyses being read now (with their current dates), newest first. */
    private ArrayList<Labs.Result> comparePool(Batch self) {
        ArrayList<Labs.Result> pool = new ArrayList<>(Store.labs(this));
        for (Batch o : groups) {
            if (o == self) continue;
            for (Labs.Result r : o.parsed.results) {
                if (r.value <= 0) continue;
                Labs.Result c = copy(r);
                c.date = o.date;
                pool.add(c);
            }
        }
        Collections.sort(pool, (x, y) -> Long.compare(y.date, x.date));
        return pool;
    }

    private static Labs.Result copy(Labs.Result r) {
        Labs.Result c = new Labs.Result();
        c.key = r.key; c.name = r.name; c.value = r.value; c.unit = r.unit; c.low = r.low; c.high = r.high; c.date = r.date;
        return c;
    }

    private View row(Batch g, Labs.Result r, ArrayList<Labs.Result> pool) {
        LinearLayout row = Ui.col(this);
        row.setPadding(0, dp(8), 0, dp(8));
        LinearLayout r1 = Ui.row(this);
        CheckBox cb = new CheckBox(this);
        cb.setChecked(r.include);
        g.checks.add(cb);
        r1.addView(cb);
        LinearLayout names = Ui.col(this);
        names.addView(Ui.bold(this, r.displayName(), 15, p.ink));
        String other = r.otherName();
        String range = Labs.rangeText(r);
        names.addView(Ui.text(this, other + (range.isEmpty() ? "" : (other.isEmpty() ? "" : "  •  ") + L.t("الطبيعي: ") + range), 12, p.muted));
        r1.addView(names, Ui.lpw(1));
        EditText v = Ui.numberField(this, p, "0", true);
        v.setText(r.value == 0 ? "" : Labs.fmt(r.value));
        v.setMinHeight(dp(44));
        g.fields.add(v);
        r1.addView(v, Ui.lp(dp(86), dp(46)));
        TextView unit = Ui.text(this, " " + r.unit, 12, p.muted);
        unit.setTextDirection(View.TEXT_DIRECTION_LTR);
        r1.addView(unit, Ui.lp(dp(64), Ui.WRAP));
        row.addView(r1);
        int st = r.status();
        int col = st == 0 ? p.good : st == 2 ? p.muted : p.bad;
        String verdict = Labs.statusAr(r);
        String pt = Labs.pctText(r);
        if (!pt.isEmpty()) verdict = pt;
        Labs.Result prev = null;
        for (Labs.Result o : pool) if (o.key.equals(r.key) && ("custom".equals(r.key) ? o.name.equals(r.name) : true) && o.date < g.date - 3_600_000L) { prev = o; break; }
        String cmp = "";
        if (prev != null) {
            int c = Labs.compare(r, prev);
            double ch = Labs.change(r, prev);
            cmp = L.t("السابق ") + Labs.fmt(prev.value) + " (" + Store.dateNum(prev.date) + ")"
                    + (Double.isNaN(ch) ? "" : "  " + (ch > 0 ? "+" : ch < 0 ? "−" : "") + Labs.pct(Math.abs(ch)))
                    + (c != 0 ? (L.en() ? " → " : " ← ") + Labs.verdict(c) : "");
        }
        if (!verdict.isEmpty()) {
            TextView vt = Ui.bold(this, "● " + verdict, 12, col);
            vt.setPaddingRelative(dp(40), 0, 0, 0);
            row.addView(vt);
        }
        if (!cmp.isEmpty()) {
            int c = Labs.compare(r, prev);
            TextView ct = Ui.text(this, "↔ " + cmp, 12, c > 0 ? p.good : c < 0 ? p.bad : p.muted);
            ct.setPaddingRelative(dp(40), 0, 0, 0);
            row.addView(ct);
        }
        return row;
    }

    private void snapshotValues() {
        for (Batch g : groups)
            for (int i = 0; i < g.parsed.results.size() && i < g.fields.size(); i++) {
                g.parsed.results.get(i).value = Ui.parse(g.fields.get(i), g.parsed.results.get(i).value);
                g.parsed.results.get(i).include = g.checks.get(i).isChecked();
            }
    }

    private void save() {
        snapshotValues();
        ArrayList<Labs.Result> keep = new ArrayList<>();
        for (Batch g : groups) {
            int rid = g.reports.isEmpty() ? -1 : g.reports.get(0).id;
            for (Labs.Result r : g.parsed.results) {
                if (!r.include || r.value <= 0) continue;
                r.date = g.date;
                r.reportId = rid;
                keep.add(r);
            }
        }
        if (keep.isEmpty() && (bloodCheck == null || !bloodCheck.isChecked())) { Ui.toast(this, L.t("لا توجد نتائج محددة للحفظ")); return; }
        Store.addLabs(this, keep);
        if (bloodCheck != null && bloodCheck.isChecked()) Store.setBloodGroup(this, bloodGroup);
        for (Batch g : groups)
            for (Files.Report rep : g.reports) {
                Files.Report fresh = Files.report(this, rep.id);
                if (fresh == null) continue;
                if (g.dateFound) fresh.date = g.date;
                if (fresh.type == 0 || fresh.type == 5) fresh.type = 1;   // lab test
                Files.saveReport(this, fresh);
            }
        Ui.toast(this, L.p("✓ تم حفظ " + keep.size() + L.t(" نتيجة في ملفك الصحي"), "✓ Saved " + keep.size() + " results to your health file"));
        setResult(RESULT_OK);
        finish();
    }

    @Override
    protected void onDestroy() {
        if (engine != null) engine.destroy();
        super.onDestroy();
    }
}
