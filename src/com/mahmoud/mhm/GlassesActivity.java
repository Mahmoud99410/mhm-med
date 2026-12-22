package com.mahmoud.mhm;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;

/** Eyeglass prescriptions: right / left eye (SPH, CYL, AXIS) + ADD / PD, read from a photo or PDF, with history and comparison. */
public class GlassesActivity extends BaseActivity implements OcrEngine.Listener {
    private final FilePicker picker = new FilePicker(this);
    private FrameLayout root;
    private LinearLayout col;
    private OcrEngine engine;
    private Profile.Rx editing;       // null = list mode
    private boolean editingNew;
    private EditText[] f = new EditText[8];   // odSph odCyl odAxis osSph osCyl osAxis add pd
    private EditText doctor, notes;
    private TextView dateTv, ocrState;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        picker.restore(b);
        list();
    }

    @Override
    public void onBackPressed() {
        if (editing != null) { if (editingNew && !editing.file.isEmpty()) Files.delete(this, editing.file); editing = null; list(); return; }
        super.onBackPressed();
    }

    // ================================================================ list
    private void list() {
        FrameLayout[] r = new FrameLayout[1];
        col = scrollPage(r);
        root = r[0];
        engine = null;
        ArrayList<Profile.Rx> all = Store.glasses(this);
        View[] h = Ui.header(this, p, L.p("👓 عيارات النظارة", "👓 Glasses prescription"),
                all.isEmpty() ? L.p("للعين اليمنى واليسرى", "Right and left eye") : L.p(all.size() + " وصفة محفوظة", all.size() + " saved"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);
        if (all.isEmpty()) {
            LinearLayout c = Ui.card(this, p);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView e = Ui.text(this, "👓", 48, p.ink);
            e.setGravity(Gravity.CENTER);
            c.addView(e);
            TextView t = Ui.bold(this, L.p("لا توجد وصفة نظارة بعد", "No glasses prescription yet"), 17, p.ink);
            t.setGravity(Gravity.CENTER);
            c.addView(t);
            TextView s = Ui.text(this, L.p("أدخل العيارات يدوياً، أو صوّر وصفة الطبيب (أو اختر PDF) وسيقرأها التطبيق تلقائياً.",
                    "Enter the values, or photograph the prescription (or pick a PDF) and the app reads it for you."), 13, p.muted);
            s.setGravity(Gravity.CENTER);
            c.addView(s);
            Ui.addCard(body, c);
        } else {
            Ui.addCard(body, rxCard(all.get(0), all.size() > 1 ? all.get(1) : null, true));
            if (all.size() > 1) {
                body.addView(Ui.sectionTitle(this, p, L.p("    الوصفات السابقة", "    Previous prescriptions")));
                for (int i = 1; i < all.size(); i++) Ui.addCard(body, rxCard(all.get(i), i + 1 < all.size() ? all.get(i + 1) : null, false));
            }
        }
        LinearLayout act = Ui.card(this, p);
        TextView scan = Ui.button(this, p, L.p("📷  تصوير الوصفة أو اختيار PDF", "📷  Photograph prescription or pick PDF"));
        scan.setOnClickListener(v -> { startEdit(null); picker.ask("rx", L.p("وصفة النظارة", "Glasses prescription"), true); });
        act.addView(scan);
        TextView man = Ui.ghost(this, p, L.p("✍️ إدخال العيارات يدوياً", "✍️ Enter values manually"));
        man.setOnClickListener(v -> startEdit(null));
        Ui.add(act, man, 8);
        Ui.add(act, Ui.text(this, L.p("💡 SPH = قوة العدسة (− قصر نظر، + طول نظر) • CYL = الاستجماتيزم • AXIS = محور الاستجماتيزم (0–180°) • ADD = إضافة القراءة • PD = المسافة بين الحدقتين.",
                "💡 SPH = lens power (− short-sighted, + long-sighted) • CYL = astigmatism • AXIS = its angle (0–180°) • ADD = reading addition • PD = pupil distance."), 12, p.muted), 10);
        Ui.addCard(body, act);
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }

    private View rxCard(Profile.Rx rx, Profile.Rx prev, boolean current) {
        LinearLayout c = Ui.card(this, p);
        LinearLayout top = Ui.row(this);
        LinearLayout tc = Ui.col(this);
        tc.addView(Ui.bold(this, current ? L.p("الوصفة الحالية", "Current prescription") : L.p("وصفة", "Prescription"), 16, p.ink));
        tc.addView(Ui.text(this, "📅 " + Store.dateLong(rx.date) + (rx.doctor.isEmpty() ? "" : " • " + rx.doctor), 12.5f, p.muted));
        top.addView(tc, Ui.lpw(1));
        View ed = Ui.iconButton(this, p, R.drawable.ic_edit, 40, L.t("تعديل"));
        ed.setOnClickListener(v -> startEdit(rx));
        top.addView(ed);
        c.addView(top);
        // table (always left→right, as written on prescriptions)
        LinearLayout tbl = Ui.col(this);
        tbl.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        tbl.setBackground(Ui.rounded(p.accentSoft, dp(16)));
        tbl.setPadding(dp(10), dp(8), dp(10), dp(8));
        tbl.addView(tRow("", "SPH", "CYL", "AXIS", true));
        tbl.addView(tRow(L.p("يمين R", "Right R"), Profile.diopter(rx.odSph), Profile.diopter(rx.odCyl), Profile.axis(rx.odAxis), false));
        tbl.addView(tRow(L.p("يسار L", "Left L"), Profile.diopter(rx.osSph), Profile.diopter(rx.osCyl), Profile.axis(rx.osAxis), false));
        Ui.add(c, tbl, 10);
        String extra = (Double.isNaN(rx.add) ? "" : "ADD " + Profile.diopter(rx.add) + "   ") + (Double.isNaN(rx.pd) ? "" : "PD " + Ui.num(rx.pd) + " mm");
        if (!extra.isEmpty()) {
            TextView ex = Ui.bold(this, extra, 13, p.ink);
            ex.setTextDirection(View.TEXT_DIRECTION_LTR);
            Ui.add(c, ex, 8);
        }
        Ui.add(c, Ui.text(this, "👁 " + L.p("اليمنى: ", "Right: ") + Profile.sightType(rx.odSph, rx.odCyl) + "   👁 " + L.p("اليسرى: ", "Left: ") + Profile.sightType(rx.osSph, rx.osCyl), 12.5f, p.muted), 6);
        if (prev != null) {
            String ch = change(L.p("اليمنى", "Right"), prev.odSph, rx.odSph) + change(L.p("اليسرى", "Left"), prev.osSph, rx.osSph);
            if (!ch.isEmpty()) {
                LinearLayout box = Ui.tinted(this, Pal.withAlpha(p.warn, p.night ? 0x22 : 0x14), 14);
                box.addView(Ui.bold(this, L.p("📊 مقارنة بالوصفة السابقة (", "📊 Compared with ") + Store.dateNum(prev.date) + L.p(")", ""), 12.5f, p.ink));
                box.addView(Ui.text(this, ch.trim(), 12.5f, p.ink));
                Ui.add(c, box, 8);
            }
        }
        if (!rx.notes.isEmpty()) Ui.add(c, Ui.text(this, "📝 " + rx.notes, 12.5f, p.muted), 6);
        if (!rx.file.isEmpty() && Files.exists(this, rx.file)) {
            TextView open = Ui.ghost(this, p, Files.isPdf(rx.file) ? L.p("📄 عرض ملف الوصفة", "📄 Open prescription file") : L.p("🖼 عرض صورة الوصفة", "🖼 View prescription photo"));
            open.setOnClickListener(v -> openFile(rx.file));
            Ui.add(c, open, 8);
        }
        return c;
    }

    private String change(String eye, double before, double now) {
        if (Double.isNaN(before) || Double.isNaN(now) || Math.abs(now - before) < 0.01) return "";
        double d = now - before;
        boolean worse = Math.abs(now) > Math.abs(before);
        return eye + ": " + Profile.diopter(before) + " → " + Profile.diopter(now) + " (" + (d > 0 ? "+" : "−") + String.format(java.util.Locale.US, "%.2f", Math.abs(d)) + ") "
                + (worse ? L.p("زاد العيار", "stronger") : L.p("قلّ العيار", "weaker")) + "\n";
    }

    private View tRow(String eye, String a, String b, String c, boolean head) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, dp(5), 0, dp(5));
        int col = head ? p.muted : p.ink;
        float sz = head ? 12 : 15.5f;
        TextView e = Ui.bold(this, eye, 13, p.night ? p.accentLight : p.accentDark);
        r.addView(e, Ui.lpw(1.2f));
        for (String s : new String[]{a, b, c}) {
            TextView t = head ? Ui.bold(this, s, sz, col) : Ui.black(this, s, sz, col);
            t.setGravity(Gravity.CENTER);
            r.addView(t, Ui.lpw(1));
        }
        return r;
    }

    private void openFile(String file) {
        if (Files.isPdf(file)) Files.openPdf(this, file);
        else startActivity(new Intent(this, PhotoActivity.class).putExtra(PhotoActivity.EXTRA_FILE, file)
                .putExtra(PhotoActivity.EXTRA_TITLE, L.p("وصفة النظارة", "Glasses prescription")).putExtra(PhotoActivity.EXTRA_EDITABLE, false));
    }

    // ================================================================ editor
    private void startEdit(Profile.Rx rx) {
        editingNew = rx == null;
        if (rx == null) { rx = new Profile.Rx(); rx.id = System.currentTimeMillis(); rx.date = System.currentTimeMillis(); }
        editing = rx;
        editor();
    }

    private void editor() {
        Profile.Rx rx = editing;
        FrameLayout[] r = new FrameLayout[1];
        col = scrollPage(r);
        root = r[0];
        engine = null;
        View[] h = Ui.header(this, p, editingNew ? L.p("وصفة نظارة جديدة", "New prescription") : L.p("تعديل الوصفة", "Edit prescription"),
                L.p("أدخل العيارات كما في الوصفة", "Enter values as on the prescription"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);

        LinearLayout sc = Ui.card(this, p);
        TextView pick = Ui.ghost(this, p, rx.file.isEmpty() ? L.p("📷 قراءة تلقائية من صورة أو PDF", "📷 Read automatically from photo or PDF")
                : L.p("📷 تغيير ملف الوصفة", "📷 Change prescription file"));
        pick.setOnClickListener(v -> { snapshot(); picker.ask("rx", L.p("وصفة النظارة", "Glasses prescription"), true); });
        sc.addView(pick);
        ocrState = Ui.text(this, rx.file.isEmpty() ? "" : "📎 " + (Files.isPdf(rx.file) ? "PDF" : L.p("صورة مرفقة", "Photo attached")), 12.5f, p.muted);
        Ui.add(sc, ocrState, 6);
        if (!rx.file.isEmpty() && !Files.isPdf(rx.file) && Files.exists(this, rx.file)) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(Files.thumb(this, rx.file, 700));
            iv.setBackground(Ui.rounded(p.field, dp(14)));
            iv.setClipToOutline(true);
            iv.setOnClickListener(v -> openFile(rx.file));
            LinearLayout.LayoutParams il = Ui.lp(Ui.MATCH, dp(150));
            il.topMargin = dp(8);
            sc.addView(iv, il);
        }
        Ui.addCard(body, sc);

        LinearLayout c = Ui.card(this, p);
        LinearLayout grid = Ui.col(this);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout hr = Ui.row(this);
        { LinearLayout.LayoutParams sp = Ui.lp(0, 1); sp.weight = 1.1f; hr.addView(new View(this), sp); }
        for (String s : new String[]{"SPH", "CYL", "AXIS"}) {
            TextView t = Ui.bold(this, s, 12.5f, p.muted);
            t.setGravity(Gravity.CENTER);
            hr.addView(t, Ui.lpw(1));
        }
        grid.addView(hr);
        grid.addView(eyeRow(L.p("👁 يمين\nR / OD", "👁 Right\nR / OD"), 0, rx.odSph, rx.odCyl, rx.odAxis));
        grid.addView(eyeRow(L.p("👁 يسار\nL / OS", "👁 Left\nL / OS"), 3, rx.osSph, rx.osCyl, rx.osAxis));
        c.addView(grid);
        LinearLayout ex = Ui.row(this);
        LinearLayout c1 = Ui.col(this), c2 = Ui.col(this);
        c1.addView(Ui.label(this, p, L.p("ADD (للقراءة) — اختياري", "ADD (reading) — optional")));
        f[6] = signed("+2.00", rx.add, false);
        c1.addView(f[6]);
        c2.addView(Ui.label(this, p, L.p("PD (ملم) — اختياري", "PD (mm) — optional")));
        f[7] = signed("63", rx.pd, false);
        c2.addView(f[7]);
        ex.addView(c1, Ui.lpw(1));
        View g = new View(this);
        ex.addView(g, Ui.lp(dp(10), 1));
        ex.addView(c2, Ui.lpw(1));
        c.addView(ex);
        c.addView(Ui.label(this, p, L.p("تاريخ الوصفة", "Prescription date")));
        dateTv = Ui.pickerField(this, p, "📅 " + Store.dateLong(rx.date));
        dateTv.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(rx.date);
            new DatePickerDialog(this, p.dialogTheme(), (dp, y, mo, d) -> {
                Calendar cc = Calendar.getInstance();
                cc.set(y, mo, d, 12, 0, 0);
                rx.date = cc.getTimeInMillis();
                dateTv.setText("📅 " + Store.dateLong(rx.date));
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });
        c.addView(dateTv);
        c.addView(Ui.label(this, p, L.p("الطبيب أو المركز — اختياري", "Doctor or optician — optional")));
        doctor = Ui.field(this, p, "");
        doctor.setText(rx.doctor);
        c.addView(doctor);
        c.addView(Ui.label(this, p, L.p("ملاحظات — اختياري", "Notes — optional")));
        notes = Ui.multiline(this, p, L.p("مثال: نظارة للقراءة، عدسات لاصقة…", "e.g. reading glasses, contact lenses…"));
        notes.setText(rx.notes);
        c.addView(notes);
        Ui.addCard(body, c);

        LinearLayout act = Ui.card(this, p);
        TextView save = Ui.button(this, p, L.p("✓  حفظ الوصفة", "✓  Save prescription"));
        save.setOnClickListener(v -> save());
        act.addView(save);
        if (!editingNew) {
            TextView del = Ui.outline(this, p, L.p("🗑  حذف الوصفة", "🗑  Delete prescription"), p.bad);
            del.setOnClickListener(v -> Ui.dialog(this).setTitle(L.p("حذف الوصفة؟", "Delete prescription?"))
                    .setPositiveButton(L.t("حذف"), (d, w) -> {
                        ArrayList<Profile.Rx> all = Store.glasses(this);
                        for (int i = 0; i < all.size(); i++) if (all.get(i).id == rx.id) { all.remove(i); break; }
                        Store.saveGlasses(this, all);
                        if (!rx.file.isEmpty()) Files.delete(this, rx.file);
                        editing = null;
                        list();
                    }).setNegativeButton(L.t("إلغاء"), null).show());
            Ui.add(act, del, 8);
        }
        Ui.addCard(body, act);
    }

    private View eyeRow(String label, int base, double sph, double cyl, int axis) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, dp(6), 0, dp(6));
        TextView l = Ui.bold(this, label, 12.5f, p.ink);
        r.addView(l, Ui.lpw(1.1f));
        f[base] = signed("-1.25", sph, true);
        f[base + 1] = signed("-0.50", cyl, true);
        f[base + 2] = signed("180", axis < 0 ? Double.NaN : axis, false);
        f[base + 2].setInputType(InputType.TYPE_CLASS_NUMBER);
        for (int i = 0; i < 3; i++) {
            LinearLayout.LayoutParams lp = Ui.lpw(1);
            lp.setMarginStart(dp(4));
            r.addView(f[base + i], lp);
        }
        return r;
    }

    private EditText signed(String hint, double v, boolean diopter) {
        EditText e = Ui.numberField(this, p, hint, true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setGravity(Gravity.CENTER);
        e.setTextDirection(View.TEXT_DIRECTION_LTR);
        if (!Double.isNaN(v)) e.setText(diopter ? String.format(java.util.Locale.US, "%+.2f", v) : Ui.num(v));
        return e;
    }

    private static double val(EditText e) {
        String s = Ui.toLatinDigits(e.getText().toString().trim()).replace('−', '-').replace(',', '.');
        if (s.isEmpty() || s.equals("-") || s.equals("+")) return Double.NaN;
        if (s.equalsIgnoreCase("pl") || s.equalsIgnoreCase("plano")) return 0;
        try { return Double.parseDouble(s); } catch (Exception x) { return Double.NaN; }
    }

    /** Keeps what was typed in the editing object (before a rebuild). */
    private void snapshot() {
        if (editing == null || f[0] == null) return;
        Profile.Rx rx = editing;
        rx.odSph = val(f[0]); rx.odCyl = val(f[1]); double a1 = val(f[2]); rx.odAxis = Double.isNaN(a1) ? -1 : (int) a1;
        rx.osSph = val(f[3]); rx.osCyl = val(f[4]); double a2 = val(f[5]); rx.osAxis = Double.isNaN(a2) ? -1 : (int) a2;
        rx.add = val(f[6]); rx.pd = val(f[7]);
        rx.doctor = doctor.getText().toString().trim();
        rx.notes = notes.getText().toString().trim();
    }

    private void save() {
        snapshot();
        Profile.Rx rx = editing;
        if (rx.empty()) { Ui.toast(this, L.p("أدخل عيار عين واحدة على الأقل", "Enter at least one eye")); return; }
        for (double d : new double[]{rx.odSph, rx.osSph, rx.odCyl, rx.osCyl})
            if (!Double.isNaN(d) && Math.abs(d) > 25) { Ui.toast(this, L.p("قيمة SPH/CYL غير منطقية", "SPH/CYL value looks wrong")); return; }
        if (rx.odAxis > 180 || rx.osAxis > 180) { Ui.toast(this, L.p("المحور بين 0 و180", "Axis must be 0–180")); return; }
        ArrayList<Profile.Rx> all = Store.glasses(this);
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) if (all.get(i).id == rx.id) { all.set(i, rx); replaced = true; }
        if (!replaced) all.add(rx);
        Store.saveGlasses(this, all);
        Ui.toast(this, L.p("✓ تم حفظ وصفة النظارة", "✓ Prescription saved"));
        editing = null;
        list();
    }

    // ================================================================ OCR
    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        String name = picker.handle(rc, result, data);
        if (name == null || editing == null) return;
        if (editingNew && !editing.file.isEmpty() && !editing.file.equals(name)) Files.delete(this, editing.file);
        editing.file = name;
        editor();
        ocrState.setText(L.p("🔍 جارٍ قراءة العيارات…", "🔍 Reading the prescription…"));
        engine = new OcrEngine(this, root, this);
        ArrayList<String> one = new ArrayList<>();
        one.add(name);
        engine.read(one, L.p("الوصفة", "Prescription"));
    }

    @Override public void onProgress(String msg) { if (ocrState != null) ocrState.setText("🔍 " + msg); }

    @Override
    public void onDone(String text) {
        if (engine != null) { engine.destroy(); engine = null; }
        Profile.Rx got = Profile.parseRx(text);
        if (editing == null) return;
        if (got == null) {
            editor();
            ocrState.setText(L.p("⚠️ لم نتمكن من قراءة العيارات — أدخلها يدوياً (الصورة محفوظة).", "⚠️ Couldn't read the values — enter them manually (photo kept)."));
            return;
        }
        snapshot();
        Profile.Rx rx = editing;
        rx.odSph = got.odSph; rx.odCyl = got.odCyl; rx.odAxis = got.odAxis;
        rx.osSph = got.osSph; rx.osCyl = got.osCyl; rx.osAxis = got.osAxis;
        if (!Double.isNaN(got.add)) rx.add = got.add;
        if (!Double.isNaN(got.pd)) rx.pd = got.pd;
        if (got.date != 0) rx.date = got.date;
        editor();
        ocrState.setText(L.p("✓ تمت قراءة العيارات — راجعها قبل الحفظ.", "✓ Values read — check them before saving."));
        ocrState.setTextColor(p.good);
    }

    @Override
    public void onError(String msg) {
        if (engine != null) { engine.destroy(); engine = null; }
        if (editing == null) return;
        editor();
        ocrState.setText(L.p("⚠️ تعذّرت القراءة — أدخل العيارات يدوياً.", "⚠️ Couldn't read it — enter the values manually."));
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
