package com.mahmoud.mhm;

import java.util.ArrayList;
import java.util.Collections;

/** Profile maths and vital-sign logs. Pure Java. */
public final class Health {
    private Health() {}

    // ---------------- profile ----------------
    public static final int MALE = 0, FEMALE = 1;

    public static double bmi(double kg, double cm) {
        if (kg <= 0 || cm <= 0) return 0;
        double m = cm / 100.0;
        return kg / (m * m);
    }

    /** Healthy weight range for a height (BMI 18.5 – 24.9). */
    public static double[] healthyRange(double cm) {
        double m = cm / 100.0;
        return new double[]{18.5 * m * m, 24.9 * m * m};
    }

    /** Ideal body weight by the Devine formula (by sex), never below the healthy range. */
    public static double idealWeight(double cm, int sex) {
        if (cm <= 0) return 0;
        double inchesOver5ft = (cm - 152.4) / 2.54;
        double w = (sex == FEMALE ? 45.5 : 50.0) + 2.3 * inchesOver5ft;
        double[] r = healthyRange(cm);
        return Math.max(r[0], Math.min(r[1], w));
    }

    public static String bmiLabel(double b) {
        if (b <= 0) return "";
        if (b < 18.5) return L.t("نقص في الوزن");
        if (b < 25) return L.t("وزن صحي");
        if (b < 30) return L.t("زيادة في الوزن");
        return L.t("سمنة");
    }

    // ---------------- logs ----------------
    public static final class Weight {
        public long t; public double kg;
        public Weight(long t, double kg) { this.t = t; this.kg = kg; }
    }

    public static final class Bp {
        public long t; public int sys, dia, pulse, spo2;   // pulse / spo2: 0 = not entered
        public Bp(long t, int sys, int dia, int pulse, int spo2) { this.t = t; this.sys = sys; this.dia = dia; this.pulse = pulse; this.spo2 = spo2; }
    }

    /** 0 normal, 1 elevated, 2 stage 1, 3 stage 2, 4 crisis (AHA categories). */
    public static int bpLevel(int sys, int dia) {
        if (sys > 180 || dia > 120) return 4;
        if (sys >= 140 || dia >= 90) return 3;
        if (sys >= 130 || dia >= 80) return 2;
        if (sys >= 120) return 1;
        return 0;
    }

    public static final String[] BP_LABELS = {"طبيعي", "مرتفع قليلاً", "ارتفاع درجة 1", "ارتفاع درجة 2", "مرتفع جداً — راجع الطبيب"};

    public static String spo2Label(int s) {
        if (s <= 0) return "";
        if (s >= 95) return L.t("طبيعي");
        if (s >= 90) return L.t("منخفض قليلاً");
        return L.t("منخفض — راجع الطبيب");
    }

    public static String pulseLabel(int p) {
        if (p <= 0) return "";
        if (p < 60) return L.t("بطيء");
        if (p <= 100) return L.t("طبيعي");
        return L.t("سريع");
    }

    /** Sort newest first. */
    public static void sortWeights(ArrayList<Weight> l) { Collections.sort(l, (a, b) -> Long.compare(b.t, a.t)); }
    public static void sortBp(ArrayList<Bp> l) { Collections.sort(l, (a, b) -> Long.compare(b.t, a.t)); }

    /** Removes the newest `n` readings (list is newest-first). Returns how many were removed. */
    public static <T> int removeNewest(ArrayList<T> newestFirst, int n) {
        int k = Math.min(n, newestFirst.size());
        for (int i = 0; i < k; i++) newestFirst.remove(0);
        return k;
    }

    public static int removeWeightsOlderThan(ArrayList<Weight> l, int days, long now) {
        long cut = now - days * 86_400_000L;
        int before = l.size();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).t < cut) l.remove(i);
        return before - l.size();
    }

    public static int removeBpOlderThan(ArrayList<Bp> l, int days, long now) {
        long cut = now - days * 86_400_000L;
        int before = l.size();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).t < cut) l.remove(i);
        return before - l.size();
    }

    // ================================================================ v7: vitals & smart assessment
    /** A quick vital-signs reading (any field may be 0 = not entered). */
    public static final class Vital {
        public long t; public int pulse, spo2; public double temp;
        public Vital(long t, int pulse, int spo2, double temp) { this.t = t; this.pulse = pulse; this.spo2 = spo2; this.temp = temp; }
    }

    public static void sortVitals(ArrayList<Vital> l) { Collections.sort(l, (a, b) -> Long.compare(b.t, a.t)); }

    public static int removeVitalsOlderThan(ArrayList<Vital> l, int days, long now) {
        long cut = now - days * 86_400_000L;
        int before = l.size();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).t < cut) l.remove(i);
        return before - l.size();
    }

    /** Severity of one indicator: 0 normal, 1 mild, 2 abnormal, 3 urgent. */
    public static final class Assess {
        public final int level; public final String label, detail;
        public final double low, high;   // normal range used (NaN when not applicable)
        Assess(int level, String label, String detail, double low, double high) { this.level = level; this.label = label; this.detail = detail; this.low = low; this.high = high; }
    }

    /** Normal resting heart rate for an age (age ≤ 0 = adult). */
    public static int[] hrRange(int age) {
        if (age <= 0 || age >= 18) return new int[]{60, 100};
        if (age < 1) return new int[]{100, 160};
        if (age < 3) return new int[]{90, 150};
        if (age < 6) return new int[]{80, 140};
        if (age < 12) return new int[]{70, 120};
        return new int[]{60, 100};
    }

    public static int maxHr(int age) { return age > 0 ? 220 - age : 0; }

    public static Assess pulse(int bpm, int age) {
        int[] r = hrRange(age);
        String rng = r[0] + "–" + r[1];
        String forAge = age > 0 ? L.p(" لعمرك (" + age + " سنة)", " for your age (" + age + ")") : "";
        if (bpm < r[0] - 15 || bpm > r[1] + 30)
            return new Assess(3, bpm < r[0] ? L.p("بطيء جداً", "Very slow") : L.p("سريع جداً", "Very fast"),
                    L.p("النبض بعيد عن الطبيعي" + forAge + " (" + rng + ") — إذا صاحبه دوخة أو ألم في الصدر راجع الطبيب فوراً.",
                        "Far from normal" + forAge + " (" + rng + ") — with dizziness or chest pain, see a doctor now."), r[0], r[1]);
        if (bpm < r[0])
            return new Assess(1, L.p("أبطأ من المعتاد", "Slower than usual"),
                    L.p("أقل من الطبيعي" + forAge + " (" + rng + "). قد يكون طبيعياً عند الرياضيين.", "Below normal" + forAge + " (" + rng + "). Can be normal for athletes."), r[0], r[1]);
        if (bpm > r[1])
            return new Assess(2, L.p("سريع", "Fast"),
                    L.p("أعلى من الطبيعي" + forAge + " (" + rng + "). أعد القياس بعد 5 دقائق راحة.", "Above normal" + forAge + " (" + rng + "). Re-check after 5 minutes of rest."), r[0], r[1]);
        return new Assess(0, L.p("طبيعي", "Normal"), L.p("ضمن الطبيعي" + forAge + " (" + rng + ")", "Normal" + forAge + " (" + rng + ")"), r[0], r[1]);
    }

    public static Assess spo2(int s) {
        if (s >= 95) return new Assess(0, L.p("ممتاز", "Excellent"), L.p("تشبّع الأكسجين طبيعي (95–100%)", "Oxygen saturation is normal (95–100%)"), 95, 100);
        if (s >= 92) return new Assess(1, L.p("منخفض قليلاً", "Slightly low"), L.p("أقل بقليل من الطبيعي (95–100%) — أعد القياس واليد دافئة.", "A bit below normal (95–100%) — re-measure with a warm hand."), 95, 100);
        if (s >= 88) return new Assess(2, L.p("منخفض", "Low"), L.p("نقص في الأكسجين — راجع الطبيب.", "Low oxygen — see a doctor."), 95, 100);
        return new Assess(3, L.p("منخفض جداً", "Very low"), L.p("نقص شديد في الأكسجين — اطلب المساعدة الطبية فوراً.", "Severely low oxygen — get medical help now."), 95, 100);
    }

    /** Blood pressure by AHA categories; notes for older adults and children. */
    public static Assess bp(int sys, int dia, int age) {
        if (age > 0 && age < 18)
            return new Assess(sys >= 130 || dia >= 85 ? 2 : 0, sys >= 130 || dia >= 85 ? L.p("مرتفع لعمرك", "High for age") : L.p("يُقيَّم حسب العمر", "Age-based"),
                    L.p("ضغط الأطفال والمراهقين يُقيَّم بجداول حسب العمر والطول — استشر الطبيب.", "Children's BP is judged by age/height charts — ask the doctor."), Double.NaN, Double.NaN);
        if (sys < 90 || dia < 60)
            return new Assess(sys < 80 ? 2 : 1, L.p("منخفض", "Low"), L.p("ضغط منخفض (أقل من 90/60) — اشرب سوائل، وراجع الطبيب إذا شعرت بدوخة.", "Low BP (under 90/60) — drink fluids; see a doctor if dizzy."), 90, 120);
        int lv = bpLevel(sys, dia);
        String old = age >= 65 ? L.p(" • لمن تجاوز 65 يُنصح عادةً بأن يكون أقل من 130/80.", " • Over 65, a target under 130/80 is usually advised.") : "";
        switch (lv) {
            case 0: return new Assess(0, L.p("طبيعي", "Normal"), L.p("أقل من 120/80 — ممتاز.", "Under 120/80 — excellent.") + old, 90, 120);
            case 1: return new Assess(1, L.p("مرتفع قليلاً", "Elevated"), L.p("الانقباضي 120–129 — قلّل الملح وتابع القياس.", "Systolic 120–129 — cut down salt and keep measuring.") + old, 90, 120);
            case 2: return new Assess(2, L.p("ارتفاع درجة 1", "Stage 1"), L.p("130–139 / 80–89 — تابع مع الطبيب.", "130–139 / 80–89 — follow up with your doctor.") + old, 90, 120);
            case 3: return new Assess(2, L.p("ارتفاع درجة 2", "Stage 2"), L.p("140/90 أو أكثر — راجع الطبيب لضبط الضغط.", "140/90 or higher — see your doctor to control it.") + old, 90, 120);
            default: return new Assess(3, L.p("مرتفع جداً", "Crisis"), L.p("أعلى من 180/120 — أعد القياس، وإذا استمر أو صاحبه ألم/صداع شديد اطلب الإسعاف.", "Above 180/120 — re-measure; if it stays or with pain/severe headache, call emergency."), 90, 120);
        }
    }

    /** Hemoglobin normal range by sex and age (g/dL). */
    public static double[] hbRange(int sex, int age) {
        if (age > 0 && age < 12) return new double[]{11.5, 15.5};
        if (age > 0 && age < 18) return sex == FEMALE ? new double[]{12, 16} : new double[]{13, 16};
        return sex == FEMALE ? new double[]{12, 15.5} : new double[]{13.5, 17.5};
    }

    public static Assess hb(double v, String unit, int sex, int age) {
        double g = unit != null && unit.equalsIgnoreCase("g/L") ? v / 10 : v;
        double[] r = hbRange(sex, age);
        String who = (sex == FEMALE ? L.p("للإناث", "for women") : L.p("للذكور", "for men")) + (age > 0 && age < 18 ? L.p(" بعمرك", " your age") : "");
        String rng = Labs.fmt(r[0]) + "–" + Labs.fmt(r[1]) + " g/dL";
        if (g < r[0]) {
            double pct = (r[0] - g) / r[0] * 100;
            int lvl = g < 8 ? 3 : g < 10 ? 2 : 1;
            return new Assess(lvl, L.p("منخفض (فقر دم)", "Low (anaemia)"), L.p("أقل من الطبيعي " + who + " (" + rng + ") بنسبة " + Labs.pct(pct) + " — راجع الحديد وB12 والفيريتين.",
                    Labs.pct(pct) + " below normal " + who + " (" + rng + ") — check iron, B12 and ferritin."), r[0], r[1]);
        }
        if (g > r[1]) return new Assess(1, L.p("مرتفع", "High"), L.p("أعلى من الطبيعي " + who + " (" + rng + ") — قد يرتبط بالجفاف أو التدخين.", "Above normal " + who + " (" + rng + ") — can relate to dehydration or smoking."), r[0], r[1]);
        return new Assess(0, L.p("طبيعي", "Normal"), L.p("ضمن الطبيعي " + who + " (" + rng + ")", "Normal " + who + " (" + rng + ")"), r[0], r[1]);
    }

    public static Assess temp(double c) {
        if (c < 35) return new Assess(3, L.p("انخفاض حرارة", "Hypothermia"), L.p("أقل من 35° — دفّئ الجسم واطلب المساعدة.", "Below 35° — warm up and get help."), 36.1, 37.2);
        if (c < 36.1) return new Assess(1, L.p("منخفضة قليلاً", "Slightly low"), L.p("أقل من المعتاد (36.1–37.2°).", "Lower than usual (36.1–37.2°)."), 36.1, 37.2);
        if (c <= 37.2) return new Assess(0, L.p("طبيعية", "Normal"), L.p("حرارة طبيعية (36.1–37.2°)", "Normal temperature (36.1–37.2°)"), 36.1, 37.2);
        if (c < 38) return new Assess(1, L.p("ارتفاع خفيف", "Low-grade fever"), L.p("ارتفاع بسيط — اشرب سوائل وراقب الحرارة.", "Slightly raised — drink fluids and keep checking."), 36.1, 37.2);
        if (c < 39.5) return new Assess(2, L.p("حمّى", "Fever"), L.p("حمّى — خافض حرارة حسب إرشاد الطبيب، وراجع إن استمرت أكثر من يومين.", "Fever — use a fever reducer as advised; see a doctor if it lasts over 2 days."), 36.1, 37.2);
        return new Assess(3, L.p("حمّى شديدة", "High fever"), L.p("39.5° أو أكثر — راجع الطبيب سريعاً.", "39.5° or more — see a doctor soon."), 36.1, 37.2);
    }

    public static Assess bmiAssess(double b) {
        if (b <= 0) return null;
        int lv = b < 16 ? 2 : b < 18.5 ? 1 : b < 25 ? 0 : b < 30 ? 1 : b < 35 ? 2 : 3;
        return new Assess(lv, bmiLabel(b), L.p("مؤشر كتلة الجسم " + String.format(java.util.Locale.US, "%.1f", b) + " (الصحي 18.5–24.9)",
                "BMI " + String.format(java.util.Locale.US, "%.1f", b) + " (healthy 18.5–24.9)"), 18.5, 24.9);
    }

    /** 0–100 overall score from the indicators that have readings (null entries are skipped). */
    public static int score(Assess... items) {
        int n = 0; double sum = 0;
        for (Assess a : items) {
            if (a == null) continue;
            n++;
            sum += a.level == 0 ? 100 : a.level == 1 ? 72 : a.level == 2 ? 45 : 15;
        }
        return n == 0 ? -1 : (int) Math.round(sum / n);
    }

    public static String scoreLabel(int s) {
        if (s < 0) return L.p("أضف قياساتك", "Add your readings");
        if (s >= 90) return L.p("ممتازة", "Excellent");
        if (s >= 75) return L.p("جيدة", "Good");
        if (s >= 55) return L.p("تحتاج متابعة", "Needs attention");
        return L.p("راجع الطبيب", "See your doctor");
    }

    /** Age from a birth year (0 when unknown). */
    public static int age(int birthYear, int thisYear) { return birthYear > 1900 && birthYear <= thisYear ? thisYear - birthYear : 0; }
}
