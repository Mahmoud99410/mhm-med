package com.mahmoud.mhm;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;

/** Add / edit a medical report with one or more pages (photos or PDFs). */
public class ReportActivity extends BaseActivity {
    public static final String EXTRA_ID = "id";
    private static final int RC_VIEW = 61;

    private final FilePicker picker = new FilePicker(this);
    private Files.Report r;
    private boolean isNew, saved;
    private final ArrayList<String> original = new ArrayList<>();
    private EditText etTitle, etPlace, etNotes;
    private TextView tvDate;
    private LinearLayout pages;
    private int viewing = -1, replaceIdx = -1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        picker.restore(b);
        int id = getIntent().getIntExtra(EXTRA_ID, -1);
        Files.Report ex = id >= 0 ? Files.report(this, id) : null;
        isNew = ex == null;
        if (isNew) { r = new Files.Report(); r.id = Files.newReportId(this); r.date = System.currentTimeMillis(); }
        else { r = ex; original.addAll(ex.files); }
        if (b != null) {
            ArrayList<String> f = b.getStringArrayList("files");
            if (f != null) { r.files.clear(); r.files.addAll(f); }
            viewing = b.getInt("viewing", -1);
            replaceIdx = b.getInt("replace", -1);
        }
        build();
    }

    private void build() {
        LinearLayout col = scrollPage(null);
        View[] h = Ui.header(this, p, isNew ? L.t("تقرير طبي جديد") : L.t("التقرير الطبي"), L.t("📋 تقارير • تحاليل • أشعة • وصفات"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);

        LinearLayout c1 = Ui.card(this, p);
        c1.addView(Ui.label(this, p, L.t("عنوان التقرير")));
        etTitle = Ui.field(this, p, L.t("مثال: تحليل دم شامل"));
        etTitle.setText(r.title);
        c1.addView(etTitle);
        c1.addView(Ui.label(this, p, L.t("النوع")));
        String[] types = new String[Files.REPORT_TYPES.length];
        for (int i = 0; i < types.length; i++) types[i] = Files.REPORT_EMOJI[i] + " " + L.t(Files.REPORT_TYPES[i]);
        c1.addView(Ui.chips(this, p, types, r.type, v -> r.type = v));
        c1.addView(Ui.label(this, p, L.t("التاريخ")));
        tvDate = Ui.pickerField(this, p, "");
        tvDate.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(r.date);
            new DatePickerDialog(this, p.dialogTheme(), (dp, y, mo, d) -> {
                Calendar cc = Calendar.getInstance();
                cc.set(y, mo, d, 12, 0, 0);
                r.date = cc.getTimeInMillis();
                tvDate.setText("📅 " + Store.dateLong(r.date));
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        tvDate.setText("📅 " + Store.dateLong(r.date));
        c1.addView(tvDate);
        c1.addView(Ui.label(this, p, L.t("الطبيب أو المستشفى أو المختبر — اختياري")));
        etPlace = Ui.field(this, p, "");
        etPlace.setText(r.place);
        c1.addView(etPlace);
        c1.addView(Ui.label(this, p, L.t("ملاحظات — اختياري")));
        etNotes = Ui.multiline(this, p, L.t("مثال: نتيجة فيتامين د منخفضة…"));
        etNotes.setText(r.notes);
        c1.addView(etNotes);
        Ui.addCard(body, c1);

        LinearLayout c2 = Ui.card(this, p);
        c2.addView(Ui.bold(this, L.t("📎 الصفحات والملفات"), 16, p.ink));
        c2.addView(Ui.text(this, L.t("صوّر كل صفحة، أو اختر عدة صور أو ملفات PDF معاً."), 12.5f, p.muted));
        pages = Ui.col(this);
        Ui.add(c2, pages, 8);
        TextView add = Ui.ghost(this, p, L.t("＋ إضافة صفحة / ملف"));
        add.setOnClickListener(v -> picker.ask("rep", L.t("إضافة إلى التقرير"), true, true));
        Ui.add(c2, add, 10);
        Ui.addCard(body, c2);

        LinearLayout c3 = Ui.card(this, p);
        TextView scan = Ui.ghost(this, p, L.t("🔍 قراءة نتائج التحاليل من هذا التقرير وحفظها"));
        scan.setOnClickListener(v -> {
            if (r.files.isEmpty()) { Ui.toast(this, L.t("أضف صورة أو ملف PDF أولاً")); return; }
            saveQuiet();
            startActivity(new Intent(this, LabScanActivity.class).putExtra(LabScanActivity.EXTRA_REPORT, r.id));
            finish();
        });
        c3.addView(scan);
        int linked = 0;
        for (Labs.Result lr : Store.labs(this)) if (lr.reportId == r.id) linked++;
        if (linked > 0) c3.addView(Ui.text(this, L.t("🧪 تم حفظ ") + linked + L.t(" نتيجة من هذا التقرير في ملفك الصحي"), 12.5f, p.good));
        TextView save = Ui.button(this, p, L.t("✓  حفظ التقرير"));
        save.setOnClickListener(v -> save());
        Ui.add(c3, save, 10);
        if (!isNew) {
            TextView del = Ui.outline(this, p, L.t("🗑  حذف التقرير"), p.bad);
            del.setOnClickListener(v -> Ui.dialog(this).setTitle(L.t("حذف التقرير؟")).setMessage(L.t("سيتم حذف التقرير وكل صفحاته."))
                    .setPositiveButton(L.t("حذف"), (d, w) -> {
                        for (String f : r.files) if (!original.contains(f)) Files.delete(this, f);
                        Files.deleteReport(this, r.id);
                        saved = true;
                        finish();
                    }).setNegativeButton(L.t("إلغاء"), null).show());
            Ui.add(c3, del, 8);
        }
        Ui.addCard(body, c3);
        renderPages();
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }

    private void renderPages() {
        pages.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < r.files.size(); i++) {
            if (i % 3 == 0) { row = Ui.row(this); pages.addView(row, Ui.lp(Ui.MATCH, dp(116))); }
            final int idx = i;
            String f = r.files.get(i);
            FrameLayout t = new FrameLayout(this);
            t.setBackground(Ui.roundedStroke(p.field, dp(14), dp(1), p.line));
            t.setClipToOutline(true);
            if (Files.isPdf(f)) {
                TextView pdf = Ui.bold(this, "📄\nPDF", 16, p.ink);
                pdf.setGravity(Gravity.CENTER);
                t.addView(pdf, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            } else {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageBitmap(Files.thumb(this, f, 300));
                t.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            }
            TextView num = Ui.bold(this, String.valueOf(i + 1), 11, 0xFFFFFFFF);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.oval(Pal.withAlpha(0xFF000000, 0x88)));
            FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP | Gravity.START);
            nl.setMargins(dp(6), dp(6), dp(6), dp(6));
            t.addView(num, nl);
            t.setOnClickListener(v -> openPage(idx));
            t.setOnLongClickListener(v -> { removePage(idx); return true; });
            Ui.pressable(t);
            LinearLayout.LayoutParams l = Ui.lp(0, Ui.MATCH);
            l.weight = 1;
            l.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(t, l);
        }
        if (row != null) while (row.getChildCount() < 3) {
            View sp = new View(this);
            LinearLayout.LayoutParams l = Ui.lp(0, Ui.MATCH);
            l.weight = 1;
            l.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(sp, l);
        }
        if (r.files.isEmpty()) pages.addView(Ui.text(this, L.t("لا توجد صفحات بعد."), 13, p.muted));
        else pages.addView(Ui.text(this, L.t("اضغط على الصفحة لعرضها، واضغط مطولاً لحذفها."), 12, p.muted));
    }

    private void openPage(int i) {
        String f = r.files.get(i);
        if (Files.isPdf(f)) { Files.openPdf(this, f); return; }
        viewing = i;
        startActivityForResult(new Intent(this, PhotoActivity.class).putExtra(PhotoActivity.EXTRA_FILE, f)
                .putExtra(PhotoActivity.EXTRA_TITLE, (etTitle.getText().length() > 0 ? etTitle.getText() : L.t("التقرير")) + L.t(" — صفحة ") + (i + 1)), RC_VIEW);
    }

    private void removePage(int i) {
        Ui.dialog(this).setTitle(L.t("حذف الصفحة ") + (i + 1) + L.t("؟")).setPositiveButton(L.t("حذف"), (d, w) -> {
            String f = r.files.remove(i);
            if (!original.contains(f)) Files.delete(this, f);
            renderPages();
        }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        if (rc == RC_VIEW) {
            if (viewing >= 0 && viewing < r.files.size()) {
                if (result == PhotoActivity.RESULT_DELETE) {
                    String f = r.files.remove(viewing);
                    if (!original.contains(f)) Files.delete(this, f);
                    renderPages();
                } else if (result == PhotoActivity.RESULT_REPLACE) { replaceIdx = viewing; picker.ask("rep", L.t("استبدال الصفحة"), true); }
            }
            return;
        }
        ArrayList<String> names = picker.handleAll(rc, result, data);
        if (names != null && !names.isEmpty()) {
            if (replaceIdx >= 0 && replaceIdx < r.files.size()) {
                String old = r.files.set(replaceIdx, names.get(0));
                if (!original.contains(old)) Files.delete(this, old);
                for (int i = 1; i < names.size(); i++) r.files.add(names.get(i));
            } else r.files.addAll(names);
            replaceIdx = -1;
            renderPages();
        }
    }

    private void save() {
        saveQuiet();
        Ui.toast(this, L.t("✓ تم حفظ التقرير"));
        finish();
    }

    private void saveQuiet() {
        String t = etTitle.getText().toString().trim();
        if (t.isEmpty()) t = L.t(Files.REPORT_TYPES[Math.min(r.type, 5)]);
        r.title = t;
        r.place = etPlace.getText().toString().trim();
        r.notes = etNotes.getText().toString().trim();
        for (String f : original) if (!r.files.contains(f)) Files.delete(this, f);
        Files.saveReport(this, r);
        saved = true;
        original.clear();
        original.addAll(r.files);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        picker.save(out);
        out.putStringArrayList("files", new ArrayList<>(r.files));
        out.putInt("viewing", viewing);
        out.putInt("replace", replaceIdx);
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && !saved) for (String f : r.files) if (!original.contains(f)) Files.delete(this, f);
        super.onDestroy();
    }
}
