package com.mahmoud.mhm;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;

/** First launch (and "edit profile"): name, sex, height → ideal weight; the sex picks the colour theme. */
public class OnboardingActivity extends BaseActivity {
    public static final String EXTRA_EDIT = "edit";
    private int sex = -1;
    private String nameText = "", heightText = "", weightText = "", ageText = "";
    private EditText heightF, weightF, ageF;
    private boolean edit;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        edit = getIntent().getBooleanExtra(EXTRA_EDIT, false);
        if (edit || Store.onboarded(this)) {
            sex = Store.sex(this);
            nameText = Store.name(this);
            double h = Store.height(this);
            heightText = h > 0 ? Ui.num(h) : "";
            int ag = Store.age(this);
            ageText = ag > 0 ? String.valueOf(ag) : "";
        }
        build();
    }

    private void build() {
        int accent = sex == Health.FEMALE ? Pal.PINK : sex == Health.MALE ? Pal.VIOLET : Pal.defaultAccent(this);
        p = Pal.of(Pal.isNight(this), edit ? Pal.defaultAccent(this) : accent);
        if (!edit && sex >= 0) p = Pal.of(Pal.isNight(this), accent);
        LinearLayout col = scrollPage(null);
        getWindow().setNavigationBarColor(p.bg);

        // ---- hero ----
        LinearLayout hero = Ui.col(this);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(24), Ui.statusBar(this) + dp(28), dp(24), dp(56));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TR_BL, new int[]{p.accent, p.accentDark});
        float r = dp(40);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        hero.setBackground(g);
        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(Ui.oval(0x33FFFFFF));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        logo.addView(icon, new FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER));
        hero.addView(logo, Ui.lp(dp(108), dp(108)));
        logo.setScaleX(0.4f); logo.setScaleY(0.4f);
        logo.animate().scaleX(1f).scaleY(1f).setDuration(650).setInterpolator(new OvershootInterpolator(2.4f)).start();
        TextView t1 = Ui.black(this, edit ? L.t("ملفي الشخصي") : L.t("أهلاً بك في MHM"), 26, 0xFFFFFFFF);
        t1.setGravity(Gravity.CENTER);
        Ui.add(hero, t1, 14);
        TextView t2 = Ui.text(this, edit ? L.t("عدّل بياناتك في أي وقت") : L.t("رفيقك اليومي للدواء والفيتامينات والصحة"), 14.5f, 0xE6FFFFFF);
        t2.setGravity(Gravity.CENTER);
        hero.addView(t2);
        if (!edit) {
            // language switch: the app follows the phone by default
            TextView lang = Ui.bold(this, L.en() ? "🌐  العربية" : "🌐  English", 13.5f, 0xFFFFFFFF);
            lang.setBackground(Ui.ripple(Ui.rounded(0x33FFFFFF, dp(18)), 0x55FFFFFF));
            lang.setPadding(dp(16), dp(7), dp(16), dp(7));
            lang.setOnClickListener(v -> {
                Store.prefs(this).edit().putInt("lang", L.en() ? L.AR : L.EN).commit();
                App.apply(getApplicationContext());
                recreate();
            });
            LinearLayout.LayoutParams ll = Ui.lp(Ui.WRAP, Ui.WRAP);
            ll.topMargin = dp(14);
            hero.addView(lang, ll);
        }
        col.addView(hero);

        LinearLayout card = Ui.card(this, p);
        LinearLayout.LayoutParams clp = Ui.lp(Ui.MATCH, Ui.WRAP);
        clp.setMargins(dp(16), -dp(34), dp(16), 0);
        col.addView(card, clp);

        card.addView(Ui.label(this, p, L.t("ما اسمك؟")));
        EditText name = Ui.field(this, p, L.t("مثال: محمود"));
        name.setText(nameText);
        card.addView(name);

        card.addView(Ui.label(this, p, L.t("الجنس")));
        LinearLayout sexRow = Ui.row(this);
        sexRow.addView(sexCard("👨", L.t("ذكر"), Health.MALE, name), Ui.lpw(1));
        View gap = new View(this);
        sexRow.addView(gap, Ui.lp(dp(12), 1));
        sexRow.addView(sexCard("👩", L.t("أنثى"), Health.FEMALE, name), Ui.lpw(1));
        card.addView(sexRow);
        TextView themeHint = Ui.text(this, sex < 0 ? L.t("سيتغير لون التطبيق حسب اختيارك — ويمكنك تغييره لاحقاً من الإعدادات")
                : L.t("لون التطبيق: ") + L.t(Pal.ACCENT_NAMES[p.accentIdx]) + L.t(" — يمكنك تغييره من الإعدادات"), 12.5f, p.muted);
        themeHint.setPadding(dp(4), dp(8), dp(4), 0);
        card.addView(themeHint);

        card.addView(Ui.label(this, p, L.t("طولك (سم)")));
        EditText height = Ui.numberField(this, p, L.t("مثال: 172"), true);
        height.setText(heightText);
        card.addView(height);
        heightF = height;

        card.addView(Ui.label(this, p, L.p("عمرك (سنة) — لتقييم النبض والضغط وقوة الدم حسب العمر", "Your age (years) — for age-based pulse, BP and hemoglobin")));
        EditText age = Ui.numberField(this, p, L.p("مثال: 34", "e.g. 34"), false);
        age.setText(ageText);
        card.addView(age);
        ageF = age;

        EditText weight = null;
        if (!edit) {
            card.addView(Ui.label(this, p, L.t("وزنك الحالي (كغ) — اختياري")));
            weight = Ui.numberField(this, p, L.t("مثال: 78"), true);
            weight.setText(weightText);
            card.addView(weight);
            weightF = weight;
        }

        LinearLayout ideal = Ui.tinted(this, p.accentSoft, 18);
        TextView idealT = Ui.bold(this, "", 14.5f, p.night ? p.accentLight : p.accentDark);
        ideal.addView(idealT);
        Ui.add(card, ideal, 16);
        final EditText wf = weight;
        Runnable upd = () -> {
            double h = Ui.parse(height, 0);
            if (h < 100 || h > 230) { idealT.setText(L.t("💡 أدخل طولك لنحسب وزنك المثالي")); return; }
            double[] rg = Health.healthyRange(h);
            int sx = sex < 0 ? Health.MALE : sex;
            String s = L.t("💡 الوزن المثالي لطولك ≈ ") + Math.round(Health.idealWeight(h, sx)) + L.t(" كغ\nالمدى الصحي: ")
                    + Math.round(rg[0]) + " – " + Math.round(rg[1]) + L.t(" كغ");
            double w = wf != null ? Ui.parse(wf, 0) : 0;
            if (w > 20) {
                double bmi = Health.bmi(w, h);
                s += L.t("\nمؤشر كتلة الجسم: ") + String.format(java.util.Locale.US, "%.1f", bmi) + " (" + Health.bmiLabel(bmi) + ")";
            }
            idealT.setText(s);
        };
        height.addTextChangedListener(new Watch(upd));
        if (weight != null) weight.addTextChangedListener(new Watch(upd));
        upd.run();

        TextView go = Ui.button(this, p, edit ? L.t("✓  حفظ") : L.p("ابدأ الآن  ←", "Get started  →"));
        Ui.add(card, go, 20);
        go.setOnClickListener(v -> save(name, height, wf, age));
        if (!edit) {
            TextView restore = Ui.ghost(this, p, L.t("☁️ لديك نسخة احتياطية؟ استعادة بياناتك"));
            restore.setOnClickListener(v -> {
                try { startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*"), 81); }
                catch (Exception e) { Ui.toast(this, L.t("تعذّر فتح الملفات")); }
            });
            Ui.add(card, restore, 10);
        }
        Ui.enter(card, 1);
    }

    private View sexCard(String emoji, String label, int value, EditText name) {
        LinearLayout c = Ui.col(this);
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, dp(14), 0, dp(14));
        boolean on = sex == value;
        int col = value == Health.FEMALE ? Pal.accentOf(Pal.PINK) : Pal.accentOf(Pal.VIOLET);
        c.setBackground(Ui.ripple(on ? Ui.gradient(col, Pal.darker(col, 0.25f), GradientDrawable.Orientation.TR_BL, dp(20))
                : Ui.roundedStroke(p.field, dp(20), dp(1.5f), p.line), Pal.withAlpha(col, 0x44)));
        TextView e = Ui.text(this, emoji, 34, p.ink);
        e.setGravity(Gravity.CENTER);
        TextView l = Ui.bold(this, label, 15, on ? 0xFFFFFFFF : p.ink);
        l.setGravity(Gravity.CENTER);
        c.addView(e);
        c.addView(l);
        Ui.pressable(c);
        c.setOnClickListener(v -> { nameText = name.getText().toString(); keepFields(); sex = value; build(); });
        return c;
    }

    private void keepFields() {
        // capture typed values before rebuilding the page
        if (heightF != null) heightText = heightF.getText().toString();
        if (weightF != null) weightText = weightF.getText().toString();
        if (ageF != null) ageText = ageF.getText().toString();
    }

    private static void collect(View v, ArrayList<EditText> out) {
        if (v instanceof EditText) { out.add((EditText) v); return; }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private void save(EditText name, EditText height, EditText weight, EditText ageField) {
        String n = name.getText().toString().trim();
        if (n.isEmpty()) { name.setError(L.t("اكتب اسمك")); name.requestFocus(); return; }
        if (sex < 0) { Ui.toast(this, L.t("اختر الجنس")); return; }
        double h = Ui.parse(height, 0);
        if (h != 0 && (h < 50 || h > 250)) { height.setError(L.t("طول غير صحيح")); return; }
        int ag = (int) Ui.parse(ageField, 0);
        if (ag != 0 && (ag < 1 || ag > 115)) { ageField.setError(L.p("عمر غير صحيح", "Invalid age")); return; }
        android.content.SharedPreferences.Editor ed = Store.prefs(this).edit()
                .putString("name", n).putInt("sex", sex).putInt("birth_year", ag > 0 ? Calendar.getInstance().get(Calendar.YEAR) - ag : Store.birthYear(this)).putFloat("height", (float) h).putBoolean("onboarded", true);
        if (!edit || Store.prefs(this).getInt("accent", -1) < 0) ed.putInt("accent", sex == Health.FEMALE ? Pal.PINK : Pal.VIOLET);
        if (!Store.prefs(this).contains("lang")) ed.putInt("lang", L.AUTO);
        ed.commit();
        App.apply(getApplicationContext());
        double w = weight != null ? Ui.parse(weight, 0) : 0;
        if (w > 20 && w < 400) {
            ArrayList<Health.Weight> l = Store.weights(this);
            l.add(0, new Health.Weight(System.currentTimeMillis(), w));
            Store.saveWeights(this, l);
        }
        if (!edit) startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    @Override
    protected void onActivityResult(int rc, int result, android.content.Intent data) {
        super.onActivityResult(rc, result, data);
        if (rc != 81 || result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri u = data.getData();
        Ui.toast(this, L.t("جارٍ الاستعادة…"));
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            String err = Backup.restore(getApplicationContext(), u);
            ui.post(() -> {
                if (err != null) { Ui.toast(this, err); return; }
                android.content.SharedPreferences.Editor e2 = Store.prefs(this).edit().putBoolean("onboarded", true);
                if (!Store.prefs(this).contains("lang")) e2.putInt("lang", L.en() ? L.EN : L.AR);
                e2.commit();
                App.apply(getApplicationContext());
                Ui.toast(this, L.t("✓ تمت استعادة بياناتك"));
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
            });
        }).start();
    }

    static final class Watch implements TextWatcher {
        private final Runnable r;
        Watch(Runnable r) { this.r = r; }
        public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
        public void onTextChanged(CharSequence s, int a, int b, int c) {}
        public void afterTextChanged(Editable e) { r.run(); }
    }
}
