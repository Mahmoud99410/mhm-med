package com.mahmoud.mhm;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** Family members whose medicines are managed here, and who gets a text if a dose is missed. */
public class FamilyActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    private void build() {
        LinearLayout col = scrollPage(null);
        View[] h = Ui.header(this, p, L.p("👨‍👩‍👧 العائلة", "👨‍👩‍👧 Family"), L.p("أدوية الوالدين والأطفال في نفس التطبيق", "Parents' and children's medicines in the same app"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);
        ArrayList<Store.Person> fam = Store.family(this);
        LinearLayout c = Ui.card(this, p);
        c.addView(Ui.text(this, L.p("أضف أفراد العائلة، ثم اختر «لمن هذا الدواء؟» عند إضافة أي دواء. تظهر التنبيهات باسم الشخص، ويمكن إرسال رسالة SMS لمرافقه إذا لم يؤكد أخذ الجرعة خلال ساعة.",
                "Add family members, then pick “Who is it for?” when adding a medicine. Alerts show the person's name, and a caregiver can get a text if a dose isn't confirmed within an hour."), 12.5f, p.muted));
        if (fam.isEmpty()) Ui.add(c, Ui.bold(this, L.p("لا يوجد أفراد بعد", "No family members yet"), 14, p.ink), 10);
        for (int i = 0; i < fam.size(); i++) {
            Store.Person pr = fam.get(i);
            final int idx = i;
            int meds = 0;
            for (Med m : Store.meds(this)) if (m.person.equals(pr.name)) meds++;
            LinearLayout r = Ui.tinted(this, p.accentSoft, 16);
            LinearLayout rr = Ui.row(this);
            TextView av = Ui.black(this, pr.name.isEmpty() ? "?" : pr.name.substring(0, 1), 18, 0xFFFFFFFF);
            av.setGravity(Gravity.CENTER);
            av.setBackground(Ui.oval(p.accent));
            rr.addView(av, Ui.lp(dp(42), dp(42)));
            LinearLayout tc = Ui.col(this);
            tc.addView(Ui.bold(this, pr.name, 15.5f, p.ink));
            tc.addView(Ui.text(this, L.p(meds + " دواء", meds + " medicine(s)") + (pr.phone.isEmpty() ? "" : " • 📞 " + pr.phone)
                    + (pr.notify && !pr.phone.isEmpty() ? L.p(" • 📩 تنبيه المرافق مفعّل", " • 📩 caregiver alerts on") : ""), 12, p.muted));
            LinearLayout.LayoutParams tl = Ui.lpw(1);
            tl.setMarginStart(dp(10));
            rr.addView(tc, tl);
            r.addView(rr);
            r.setOnClickListener(v -> edit(idx));
            Ui.pressable(r);
            Ui.add(c, r, 8);
        }
        TextView add = Ui.button(this, p, L.p("＋  إضافة فرد", "＋  Add a person"));
        add.setOnClickListener(v -> edit(-1));
        Ui.add(c, add, 12);
        Ui.addCard(body, c);
    }

    private void edit(int idx) {
        ArrayList<Store.Person> fam = Store.family(this);
        Store.Person pr = idx >= 0 ? fam.get(idx) : new Store.Person();
        String oldName = pr.name;
        LinearLayout box = Ui.col(this);
        box.addView(Ui.label(this, p, L.p("الاسم", "Name")));
        EditText n = Ui.field(this, p, L.p("مثال: أبي، أمي، ابني سامي", "e.g. Dad, Mum, my son Sami"));
        n.setText(pr.name);
        box.addView(n);
        box.addView(Ui.label(this, p, L.p("هاتف المرافق (من يُبلَّغ إذا فاتت جرعة)", "Caregiver phone (who's told if a dose is missed)")));
        EditText ph = Ui.field(this, p, "07XXXXXXXX");
        ph.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        ph.setText(pr.phone);
        box.addView(ph);
        android.widget.Switch sw = Ui.toggle(this, p, L.p("📩 أرسل رسالة SMS إذا لم تُؤكَّد الجرعة خلال ساعة", "📩 Send a text if a dose isn't confirmed within an hour"), pr.notify, v -> { });
        Ui.add(box, sw, 8);
        android.app.AlertDialog.Builder d = Ui.dialog(this).setTitle(idx >= 0 ? pr.name : L.p("فرد جديد", "New person")).setView(Ui.padded(this, box))
                .setPositiveButton(L.t("حفظ"), (x, w) -> {
                    String nm = n.getText().toString().trim();
                    if (nm.isEmpty()) return;
                    pr.name = nm;
                    pr.phone = Ui.toLatinDigits(ph.getText().toString().trim()).replaceAll("[^0-9+]", "");
                    pr.notify = sw.isChecked() && !pr.phone.isEmpty();
                    if (idx >= 0) fam.set(idx, pr); else fam.add(pr);
                    Store.saveFamily(this, fam);
                    if (idx >= 0 && !oldName.equals(nm)) for (Med m : Store.meds(this)) if (m.person.equals(oldName)) { m.person = nm; Store.saveMed(this, m); }
                    if (pr.notify && Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{Manifest.permission.SEND_SMS}, 52);
                    build();
                }).setNegativeButton(L.t("إلغاء"), null);
        if (idx >= 0) d.setNeutralButton(L.t("حذف"), (x, w) -> {
            fam.remove(idx);
            Store.saveFamily(this, fam);
            build();   // their medicines keep the name, so nothing moves to you by mistake
        });
        d.show();
    }
}
