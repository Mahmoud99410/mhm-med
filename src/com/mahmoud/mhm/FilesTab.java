package com.mahmoud.mhm;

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

/** "ملفاتي": health-insurance card photos + medical reports. */
public final class FilesTab {
    private static final int RC_VIEW = 70;
    private final MainActivity a;
    private String viewingKey = "";

    FilesTab(MainActivity a) { this.a = a; }
    private int dp(float v) { return Ui.dp(a, v); }

    void save(Bundle b) { b.putString("ft_view", viewingKey); }
    void restore(Bundle b) { viewingKey = b.getString("ft_view", ""); }

    void build(LinearLayout content) {
        Pal p = a.p;
        ArrayList<Files.Report> reports = Files.reports(a);
        LinearLayout body = a.header(L.t("ملفاتي الطبية"), L.t("التأمين الصحي • ") + reports.size() + L.t(" تقرير"), true);

        // ---- insurance ----
        LinearLayout ins = Ui.card(a, p);
        ins.addView(Ui.bold(a, L.t("🪪  بطاقة التأمين الصحي"), 17, p.ink));
        ins.addView(Ui.text(a, L.t("تُحفظ الصور داخل هاتفك فقط، وتدخل في النسخة الاحتياطية."), 12.5f, p.muted));
        LinearLayout slots = Ui.row(a);
        slots.addView(slot(Files.INS_FRONT, L.t("الوجه الأمامي")), Ui.lpw(1));
        View g = new View(a);
        slots.addView(g, Ui.lp(dp(10), 1));
        slots.addView(slot(Files.INS_BACK, L.t("الوجه الخلفي")), Ui.lpw(1));
        Ui.add(ins, slots, 12);
        String co = Files.insuranceInfo(a, "company"), num = Files.insuranceInfo(a, "number");
        LinearLayout info = Ui.row(a);
        TextView it = Ui.text(a, (co.isEmpty() ? L.t("شركة التأمين: —") : "🏢 " + co) + "\n" + (num.isEmpty() ? L.t("رقم البطاقة: —") : "🔢 " + num), 13, p.muted);
        info.addView(it, Ui.lpw(1));
        TextView ed = Ui.ghost(a, p, L.t("✎ تعديل"));
        ed.setOnClickListener(v -> editInfo());
        info.addView(ed);
        Ui.add(ins, info, 12);
        Ui.addCard(body, ins);

        // ---- glasses & chronic conditions (own sections) ----
        LinearLayout prof = Ui.row(a);
        prof.setBaselineAligned(false);
        ArrayList<Profile.Rx> rx = Store.glasses(a);
        ArrayList<Profile.Item> conds = Store.conditions(a);
        int nc = 0, na = 0, nm = 0;
        for (Profile.Item ci : conds) { if (ci.type == Profile.CHRONIC) nc++; else if (ci.type == Profile.ALLERGY) na++; else nm++; }
        View g1 = sectionTile("👓", L.p("عيارات النظارة", "Glasses"), rx.isEmpty() ? L.p("أضف وصفة النظارة", "Add your prescription")
                : "R " + Profile.diopter(rx.get(0).odSph) + " • L " + Profile.diopter(rx.get(0).osSph), 0xFF3A8DDE);
        g1.setOnClickListener(v -> a.startActivity(new android.content.Intent(a, GlassesActivity.class)));
        prof.addView(g1, Ui.lpw(1));
        View sp = new View(a);
        prof.addView(sp, Ui.lp(dp(10), 1));
        View g2 = sectionTile("🩺", L.p("الأمراض والحساسية", "Conditions"), conds.isEmpty() ? L.p("الأمراض المزمنة والأدوية الدائمة", "Chronic conditions & long-term meds")
                : L.p(nc + " مرض • " + na + " حساسية • " + nm + " دواء", nc + " cond. • " + na + " allergy • " + nm + " meds"), 0xFFE5484D);
        g2.setOnClickListener(v -> a.startActivity(new android.content.Intent(a, ConditionsActivity.class)));
        prof.addView(g2, Ui.lpw(1));
        LinearLayout.LayoutParams pl = Ui.lp(Ui.MATCH, Ui.WRAP);
        pl.setMargins(dp(16), dp(7), dp(16), dp(7));
        body.addView(prof, pl);

        // ---- reports ----
        body.addView(Ui.sectionTitle(a, p, L.t("    التقارير الطبية")));
        if (reports.isEmpty()) Ui.addCard(body, a.empty("📋", L.t("لا توجد تقارير بعد"), L.t("احفظ تقاريرك الطبية والتحاليل والأشعة والوصفات\nبالتصوير أو من ملف PDF.")));
        for (Files.Report r : reports) Ui.addCard(body, reportCard(r));
    }

    private View slot(String key, String label) {
        Pal p = a.p;
        String file = Files.insurance(a, key);
        boolean has = Files.exists(a, file);
        LinearLayout c = Ui.col(a);
        FrameLayout box = new FrameLayout(a);
        box.setBackground(Ui.roundedStroke(p.field, dp(18), dp(2), Pal.withAlpha(p.accent, 0x66)));
        box.setClipToOutline(true);
        if (has) {
            ImageView img = new ImageView(a);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageBitmap(Files.thumb(a, file, 500));
            box.addView(img, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else {
            LinearLayout e = Ui.col(a);
            e.setGravity(Gravity.CENTER);
            TextView em = Ui.text(a, "📷", 26, p.ink);
            em.setGravity(Gravity.CENTER);
            e.addView(em);
            TextView t = Ui.bold(a, L.t("إضافة صورة"), 13, p.night ? p.accentLight : p.accentDark);
            t.setGravity(Gravity.CENTER);
            e.addView(t);
            box.addView(e, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        }
        Ui.pressable(box);
        box.setOnClickListener(v -> {
            if (has) {
                viewingKey = key;
                a.startActivityForResult(new Intent(a, PhotoActivity.class).putExtra(PhotoActivity.EXTRA_FILE, file)
                        .putExtra(PhotoActivity.EXTRA_TITLE, L.t("التأمين الصحي — ") + label), RC_VIEW);
            } else a.picker.ask(key, L.t("صورة بطاقة التأمين — ") + label, false);
        });
        c.addView(box, Ui.lp(Ui.MATCH, dp(110)));
        TextView l = Ui.bold(a, label, 13.5f, p.ink);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(6), 0, 0);
        c.addView(l);
        return c;
    }

    private void editInfo() {
        Pal p = a.p;
        LinearLayout box = Ui.col(a);
        box.addView(Ui.label(a, p, L.t("شركة التأمين")));
        EditText co = Ui.field(a, p, L.t("مثال: الشركة الأردنية للتأمين"));
        co.setText(Files.insuranceInfo(a, "company"));
        box.addView(co);
        box.addView(Ui.label(a, p, L.t("رقم البطاقة / الرقم التأميني")));
        EditText num = Ui.field(a, p, "");
        num.setText(Files.insuranceInfo(a, "number"));
        box.addView(num);
        Ui.dialog(a).setTitle(L.t("بيانات التأمين")).setView(Ui.padded(a, box))
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    Files.setInsuranceInfo(a, "company", co.getText().toString().trim());
                    Files.setInsuranceInfo(a, "number", num.getText().toString().trim());
                    a.refresh();
                }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    private View reportCard(Files.Report r) {
        Pal p = a.p;
        LinearLayout c = Ui.card(a, p);
        LinearLayout row = Ui.row(a);
        String first = r.files.isEmpty() ? "" : r.files.get(0);
        FrameLayout th = new FrameLayout(a);
        th.setBackground(Ui.rounded(p.accentSoft, dp(14)));
        th.setClipToOutline(true);
        if (Files.exists(a, first) && !Files.isPdf(first)) {
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(Files.thumb(a, first, 220));
            th.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else {
            TextView em = Ui.text(a, Files.isPdf(first) ? "📄" : Files.REPORT_EMOJI[Math.min(r.type, 5)], 28, p.ink);
            em.setGravity(Gravity.CENTER);
            th.addView(em, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        }
        row.addView(th, Ui.lp(dp(64), dp(64)));
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.bold(a, r.title, 16, p.ink));
        tc.addView(Ui.text(a, Files.REPORT_EMOJI[Math.min(r.type, 5)] + " " + L.t(Files.REPORT_TYPES[Math.min(r.type, 5)]) + " • " + Store.dateShort(r.date), 12.5f, p.night ? p.accentLight : p.accentDark));
        int linked = 0;
        for (Labs.Result lr : Store.labs(a)) if (lr.reportId == r.id) linked++;
        tc.addView(Ui.text(a, (r.place.isEmpty() ? "" : r.place + " • ") + r.files.size() + (r.files.size() == 1 ? L.t(" صفحة") : L.t(" صفحات"))
                + (linked > 0 ? " • 🧪 " + linked + L.t(" نتيجة محفوظة") : ""), 12, linked > 0 ? p.good : p.muted));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(12));
        row.addView(tc, tl);
        row.addView(Ui.text(a, "‹", 24, p.muted));
        c.addView(row);
        Ui.pressable(c);
        c.setOnClickListener(v -> a.startActivity(new Intent(a, ReportActivity.class).putExtra(ReportActivity.EXTRA_ID, r.id)));
        return c;
    }

    /** Handles results for this tab (camera/gallery for the insurance card, viewer delete/replace). */
    boolean onResult(int rc, int result, Intent data) {
        if (rc == RC_VIEW) {
            if (result == PhotoActivity.RESULT_DELETE) { Files.setInsurance(a, viewingKey, ""); return true; }
            if (result == PhotoActivity.RESULT_REPLACE) { a.picker.ask(viewingKey, L.t("صورة بطاقة التأمين"), false); }
            return false;
        }
        String name = a.picker.handle(rc, result, data);
        if (name != null && (a.picker.pendingKey.equals(Files.INS_FRONT) || a.picker.pendingKey.equals(Files.INS_BACK))) {
            Files.setInsurance(a, a.picker.pendingKey, name);
            Ui.toast(a, L.t("✓ تم حفظ صورة البطاقة"));
            return true;
        }
        return false;
    }

    private View sectionTile(String emoji, String title, String sub, int color) {
        Pal p = a.p;
        LinearLayout t = Ui.card(a, p);
        TextView e = Ui.text(a, emoji, 24, p.ink);
        e.setGravity(Gravity.CENTER);
        e.setBackground(Ui.oval(Pal.withAlpha(color, 0x26)));
        t.addView(e, Ui.lp(dp(48), dp(48)));
        Ui.add(t, Ui.bold(a, title, 15, p.ink), 8);
        TextView s = Ui.text(a, sub, 12, p.muted);
        s.setMaxLines(2);
        t.addView(s);
        Ui.pressable(t);
        return t;
    }
}
