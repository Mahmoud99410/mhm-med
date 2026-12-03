package com.mahmoud.mhm;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** Chronic conditions, allergies and long-term medicines — entered by hand or read from a medical report. */
public class ConditionsActivity extends BaseActivity implements OcrEngine.Listener {
    private final FilePicker picker = new FilePicker(this);
    private FrameLayout root;
    private OcrEngine engine;
    private TextView scanState;
    private String scannedFile = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        picker.restore(b);
        build();
    }

    private void build() {
        FrameLayout[] r = new FrameLayout[1];
        LinearLayout col = scrollPage(r);
        root = r[0];
        ArrayList<Profile.Item> items = Store.conditions(this);
        View[] h = Ui.header(this, p, L.p("🩺 الأمراض المزمنة والحساسية", "🩺 Conditions & allergies"),
                L.p("والأدوية التي تؤخذ باستمرار", "and long-term medicines"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);

        LinearLayout sc = Ui.card(this, p);
        sc.addView(Ui.bold(this, L.p("📷 قراءة تلقائية من تقرير طبي", "📷 Read from a medical report"), 16, p.ink));
        sc.addView(Ui.text(this, L.p("صوّر تقريراً أو وصفة أو ملخص خروج (أو اختر PDF)، وسيقترح التطبيق الأمراض والحساسية والأدوية الدائمة المكتوبة فيه لتختار ما تريد حفظه.",
                "Photograph a report, prescription or discharge summary (or pick a PDF) and the app suggests the conditions, allergies and long-term medicines it mentions."), 12.5f, p.muted));
        TextView scan = Ui.button(this, p, L.p("📷  اختيار صورة أو PDF", "📷  Choose photo or PDF"));
        scan.setOnClickListener(v -> picker.ask("cond", L.p("تقرير طبي", "Medical report"), true));
        Ui.add(sc, scan, 10);
        scanState = Ui.text(this, "", 12.5f, p.muted);
        sc.addView(scanState);
        Ui.addCard(body, sc);

        for (int type = 0; type < 3; type++) Ui.addCard(body, section(type, items));
        // warnings: my medicines vs allergies, conditions and each other
        java.util.ArrayList<Med> mine = new java.util.ArrayList<>();
        for (Med m : Store.meds(this)) if (m.person.isEmpty() && m.kind == Med.KIND_MED) mine.add(m);
        java.util.ArrayList<String> warn = new java.util.ArrayList<>();
        for (Med m : mine) for (String w : Care.warnings(m.name, m.generic, mine, items, m.id)) {
            String line = "«" + m.title() + "» — " + w;
            boolean dup = false;
            for (String x : warn) if (x.endsWith(w.substring(Math.min(4, w.length())))) dup = true;
            if (!dup) warn.add(line);
        }
        if (!warn.isEmpty()) {
            LinearLayout wc = Ui.card(this, p);
            wc.addView(Ui.bold(this, L.p("⚠️ تنبيهات على أدويتك الحالية", "⚠️ Warnings about your current medicines"), 16, p.bad));
            for (String w : warn) Ui.add(wc, Ui.text(this, w, 13, p.ink), 8);
            Ui.add(wc, Ui.text(this, L.p("ℹ️ فحص آلي للمساعدة — لا تغيّر أو توقف أي دواء دون استشارة طبيبك.", "ℹ️ Automatic check — don't change or stop any medicine without your doctor."), 11.5f, p.muted), 8);
            Ui.addCard(body, wc);
        }
        Ui.add(body, padText(L.p("💡 تظهر هذه المعلومات في صفحتك الرئيسية، وتُحفظ في النسخة الاحتياطية — مفيدة عند زيارة أي طبيب أو في الطوارئ.",
                "💡 This shows on your home screen and is included in backups — handy for any doctor visit or emergency.")), 4);
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }

    private TextView padText(String s) {
        TextView t = Ui.text(this, s, 12, p.muted);
        t.setPadding(dp(24), dp(4), dp(24), dp(10));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private View section(int type, ArrayList<Profile.Item> items) {
        LinearLayout c = Ui.card(this, p);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.bold(this, Profile.typeEmoji(type) + "  " + Profile.typeName(type), 16.5f, type == Profile.ALLERGY ? p.bad : p.ink), Ui.lpw(1));
        TextView add = Ui.roundIcon(this, p, "＋", 40);
        add.setOnClickListener(v -> edit(type, null));
        top.addView(add);
        c.addView(top);
        int n = 0;
        for (Profile.Item it : items) {
            if (it.type != type) continue;
            n++;
            LinearLayout r = Ui.tinted(this, type == Profile.ALLERGY ? Pal.withAlpha(p.bad, p.night ? 0x22 : 0x12) : p.accentSoft, 16);
            LinearLayout rr = Ui.row(this);
            LinearLayout tc = Ui.col(this);
            tc.addView(Ui.bold(this, it.name, 15, p.ink));
            String sub = (it.since.isEmpty() ? "" : L.p("منذ ", "Since ") + it.since) + (it.notes.isEmpty() ? "" : (it.since.isEmpty() ? "" : " • ") + it.notes);
            if (!sub.isEmpty()) tc.addView(Ui.text(this, sub, 12.5f, p.muted));
            rr.addView(tc, Ui.lpw(1));
            if (type == Profile.LONG_MED) {
                TextView rem = Ui.ghost(this, p, L.p("🔔 تذكير", "🔔 Remind"));
                rem.setOnClickListener(v -> startActivity(new Intent(this, EditActivity.class).putExtra(EditActivity.EXTRA_NAME, it.name)));
                rr.addView(rem);
            }
            if (Profile.isUrticaria(it.name)) {
                TextView dy = Ui.ghost(this, p, L.p("📔 المفكرة", "📔 Diary"));
                dy.setOnClickListener(v -> startActivity(new Intent(this, DiaryActivity.class)));
                rr.addView(dy);
            }
            r.addView(rr);
            r.setOnClickListener(v -> edit(type, it));
            r.setOnLongClickListener(v -> { delete(it); return true; });
            Ui.pressable(r);
            Ui.add(c, r, 8);
        }
        if (n == 0) Ui.add(c, Ui.text(this, type == Profile.CHRONIC ? L.p("مثال: السكري، ارتفاع الضغط، الربو، قصور الغدة الدرقية…", "e.g. diabetes, hypertension, asthma, hypothyroidism…")
                : type == Profile.ALLERGY ? L.p("مثال: البنسلين، الأسبرين، المكسرات، الغبار…", "e.g. penicillin, aspirin, nuts, dust…")
                : L.p("الأدوية التي تؤخذ دائماً دون انقطاع، مثل: ميتفورمين، أملوديبين، ليفوثيروكسين…", "Medicines taken continuously, e.g. metformin, amlodipine, levothyroxine…"), 12.5f, p.muted), 8);
        else Ui.add(c, Ui.text(this, L.p("اضغط للتعديل • اضغط مطولاً للحذف", "Tap to edit • long-press to delete"), 11, p.muted), 8);
        return c;
    }

    private void edit(int type, Profile.Item existing) {
        LinearLayout box = Ui.col(this);
        box.addView(Ui.label(this, p, type == Profile.ALLERGY ? L.p("الحساسية من…", "Allergic to…") : type == Profile.LONG_MED ? L.p("اسم الدواء", "Medicine name") : L.p("اسم المرض", "Condition")));
        EditText name = Ui.field(this, p, "");
        if (existing != null) name.setText(existing.name);
        box.addView(name);
        if (existing == null) {
            // quick picks
            String[] picks = quick(type);
            box.addView(Ui.chips(this, p, picks, -1, i -> name.setText(picks[i])));
        }
        box.addView(Ui.label(this, p, type == Profile.LONG_MED ? L.p("الجرعة / منذ متى — اختياري", "Dose / since when — optional") : L.p("منذ متى — اختياري", "Since when — optional")));
        EditText since = Ui.field(this, p, L.p("مثال: 2019", "e.g. 2019"));
        if (existing != null) since.setText(existing.since);
        box.addView(since);
        box.addView(Ui.label(this, p, L.p("ملاحظات — اختياري", "Notes — optional")));
        EditText notes = Ui.field(this, p, type == Profile.ALLERGY ? L.p("مثال: طفح جلدي، ضيق نفس", "e.g. rash, shortness of breath") : "");
        if (existing != null) notes.setText(existing.notes);
        box.addView(notes);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(Ui.padded(this, box));
        Ui.dialog(this).setTitle(Profile.typeEmoji(type) + " " + Profile.typeName(type)).setView(sv)
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) { Ui.toast(this, L.p("اكتب الاسم", "Enter a name")); return; }
                    ArrayList<Profile.Item> all = Store.conditions(this);
                    Profile.Item it = existing != null ? existing : new Profile.Item(type, n);
                    it.name = n;
                    it.since = since.getText().toString().trim();
                    it.notes = notes.getText().toString().trim();
                    boolean found = false;
                    for (int i = 0; i < all.size(); i++) if (all.get(i).id == it.id) { all.set(i, it); found = true; }
                    if (!found) all.add(it);
                    Store.saveConditions(this, all);
                    build();
                }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    private static String[] quick(int type) {
        ArrayList<String> out = new ArrayList<>();
        if (type == Profile.CHRONIC) {
            String[] keys = {"rhinitis", "eczema", "dm2", "dm1", "htn", "lipid", "asthma", "hypothyroid", "anemia", "g6pd", "migraine", "gerd", "cad", "ckd", "osteoporosis", "pcos"};
            for (String k : keys) for (String[] c : Profile.CONDITIONS) if (c[0].equals(k)) out.add(L.en() ? c[1] : c[2]);
        } else if (type == Profile.ALLERGY) {
            for (String[] c : Profile.CONDITIONS) if (c[0].equals("urticaria")) out.add(L.en() ? c[1] : c[2]);   // optional — adds the hives diary
            for (int i = 0; i < Math.min(12, Profile.ALLERGENS.length); i++) out.add(L.en() ? Profile.ALLERGENS[i][0] : Profile.ALLERGENS[i][1]);
        } else {
            String[] m = {"Metformin", "Amlodipine", "Valsartan", "Atorvastatin", "Levothyroxine", "Aspirin", "Bisoprolol", "Omeprazole", "Insulin", "Salbutamol"};
            for (String s : m) out.add(s);
        }
        return out.toArray(new String[0]);
    }

    private void delete(Profile.Item it) {
        Ui.dialog(this).setTitle(L.p("حذف «", "Delete “") + it.name + L.p("»؟", "”?")).setPositiveButton(L.t("حذف"), (d, w) -> {
            ArrayList<Profile.Item> all = Store.conditions(this);
            for (int i = 0; i < all.size(); i++) if (all.get(i).id == it.id) { all.remove(i); break; }
            Store.saveConditions(this, all);
            build();
        }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    // ================================================================ OCR
    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        String name = picker.handle(rc, result, data);
        if (name == null) return;
        scannedFile = name;
        scanState.setText(L.p("🔍 جارٍ قراءة التقرير…", "🔍 Reading the report…"));
        if (engine != null) engine.destroy();
        engine = new OcrEngine(this, root, this);
        ArrayList<String> one = new ArrayList<>();
        one.add(name);
        engine.read(one, L.p("التقرير", "Report"), "ara+eng");
    }

    @Override public void onProgress(String msg) { if (scanState != null) scanState.setText("🔍 " + msg); }

    @Override
    public void onError(String msg) {
        if (engine != null) { engine.destroy(); engine = null; }
        scanState.setText(L.p("⚠️ تعذّرت قراءة الملف — جرّب صورة أوضح أو أضف المعلومات يدوياً.", "⚠️ Couldn't read the file — try a clearer photo or add them manually."));
        if (scannedFile != null) { Files.delete(this, scannedFile); scannedFile = null; }
    }

    @Override
    public void onDone(String text) {
        if (engine != null) { engine.destroy(); engine = null; }
        Profile.Found f = Profile.scan(text);
        ArrayList<Profile.Item> have = Store.conditions(this);
        LinearLayout box = Ui.col(this);
        ArrayList<CheckBox> checks = new ArrayList<>();
        ArrayList<Profile.Item> cands = new ArrayList<>();
        int[] types = {Profile.CHRONIC, Profile.ALLERGY, Profile.LONG_MED};
        @SuppressWarnings("unchecked")
        ArrayList<String>[] lists = new ArrayList[]{f.chronic, f.allergy, f.meds};
        for (int t = 0; t < 3; t++) {
            if (lists[t].isEmpty()) continue;
            box.addView(Ui.label(this, p, Profile.typeEmoji(types[t]) + " " + Profile.typeName(types[t])));
            for (String s : lists[t]) {
                boolean dup = false;
                for (Profile.Item it : have) if (it.type == types[t] && it.name.equalsIgnoreCase(s)) dup = true;
                CheckBox cb = new CheckBox(this);
                cb.setText(s + (dup ? L.p("  (محفوظ)", "  (saved)") : ""));
                cb.setTextColor(p.ink);
                cb.setChecked(!dup);
                cb.setEnabled(!dup);
                box.addView(cb);
                checks.add(cb);
                cands.add(new Profile.Item(types[t], s));
            }
        }
        CheckBox keep = new CheckBox(this);
        keep.setText(L.p("📋 احفظ الملف أيضاً في التقارير الطبية", "📋 Also keep the file in medical reports"));
        keep.setTextColor(p.ink);
        keep.setChecked(true);
        if (cands.isEmpty()) {
            box.addView(Ui.text(this, L.p("لم نجد أمراضاً أو حساسية أو أدوية معروفة في هذا الملف. يمكنك إضافتها يدوياً.",
                    "No known conditions, allergies or medicines were found. You can add them manually."), 13.5f, p.muted));
        }
        Ui.add(box, keep, 12);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(Ui.padded(this, box));
        scanState.setText("");
        final String file = scannedFile;
        scannedFile = null;
        Ui.dialog(this).setTitle(cands.isEmpty() ? L.p("نتيجة القراءة", "Scan result") : L.p("✓ وجدنا في التقرير", "✓ Found in the report")).setView(sv).setCancelable(false)
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    ArrayList<Profile.Item> all = Store.conditions(this);
                    int added = 0;
                    for (int i = 0; i < cands.size(); i++) if (checks.get(i).isChecked() && checks.get(i).isEnabled()) { all.add(cands.get(i)); added++; }
                    Store.saveConditions(this, all);
                    keepFile(file, keep.isChecked());
                    Ui.toast(this, L.p("✓ تمت إضافة " + added, "✓ Added " + added));
                    build();
                })
                .setNegativeButton(L.t("إلغاء"), (d, w) -> keepFile(file, keep.isChecked())).show();
    }

    private void keepFile(String file, boolean keep) {
        if (file == null) return;
        if (!keep) { Files.delete(this, file); return; }
        Files.Report r = new Files.Report();
        r.id = Files.newReportId(this);
        r.type = 0;
        r.date = System.currentTimeMillis();
        r.title = L.p("تقرير الأمراض والحساسية", "Conditions & allergies report");
        r.files.add(file);
        Files.saveReport(this, r);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        picker.save(out);
    }

    @Override
    protected void onDestroy() {
        if (engine != null) engine.destroy();
        super.onDestroy();
    }
}
