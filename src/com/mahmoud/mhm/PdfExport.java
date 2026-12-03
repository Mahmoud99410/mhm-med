package com.mahmoud.mhm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** English blood-pressure report for the doctor (A4, multi-page), with optional medication list. */
public final class PdfExport {
    private PdfExport() {}

    private static final int W = 595, H = 842, M = 40;
    private static final String[] LEVEL_EN = {"Normal", "Elevated", "Stage 1", "Stage 2", "Crisis"};
    private static final int[] LEVEL_COL = {0xFF23945C, 0xFFC9820E, 0xFFE0703A, 0xFFD8344B, 0xFF9B1028};

    public static final class Options {
        public long from, to;            // inclusive day range
        public boolean meds = true, labs = false, patient = true, glasses = false, adherence = false, diary = false, visit = false;
        /** Shown to the doctor; empty = profile name. */
        public String patientName = "";
        public boolean age = true;
        /** Conditions / allergies chosen to print (null = all of them). */
        public java.util.HashSet<Long> conditions = null;
        public String note = "";
    }

    /** Readings inside the range, oldest first. */
    public static ArrayList<Health.Bp> select(Context c, Options o) {
        ArrayList<Health.Bp> out = new ArrayList<>();
        long from = Med.dayStart(o.from), to = Med.dayStart(o.to) + 86_400_000L;
        for (Health.Bp b : Store.bps(c)) if (b.t >= from && b.t < to) out.add(0, b);
        return out;
    }

    public static void write(Context c, Options o, OutputStream out) throws Exception {
        ArrayList<Health.Bp> list = select(c, o);
        PdfDocument doc = new PdfDocument();
        Ctx x = new Ctx(doc);
        x.newPage();

        // ---------------- title ----------------
        Paint title = x.paint(20, true, 0xFF1B2A33);
        x.cv.drawText("Blood Pressure Report", M, x.y + 20, title);
        Paint small = x.paint(9, false, 0xFF6B7E85);
        x.cv.drawText("Generated " + fmt("EEE, d MMM yyyy  h:mm a", System.currentTimeMillis()) + " by MHM", M, x.y + 36, small);
        x.y += 52;
        x.rule();

        // ---------------- patient ----------------
        if (o.patient) {
            Paint k = x.paint(10, true, 0xFF1B2A33), v = x.paint(10, false, 0xFF1B2A33);
            String name = o.patientName.trim().isEmpty() ? Store.name(c) : o.patientName.trim();
            double h = Store.height(c);
            ArrayList<Health.Weight> ws = Store.weights(c);
            String[][] info = {
                    {"Patient", name.isEmpty() ? "-" : name},
                    {"Sex", Store.sex(c) == Health.FEMALE ? "Female" : "Male"},
                    {"Height", h > 0 ? Ui.num(h) + " cm" : "-"},
                    {"Weight", ws.isEmpty() ? "-" : Ui.num(ws.get(0).kg) + " kg (" + fmt("d MMM yyyy", ws.get(0).t) + ")"},
                    {"Blood group", Store.bloodGroup(c).isEmpty() ? "-" : Store.bloodGroup(c)},
                    {"Age", o.age && Store.age(c) > 0 ? Store.age(c) + " years" : "-"},
            };
            float col2 = M + 270;
            for (int i = 0; i < info.length; i++) {
                float xx = i % 2 == 0 ? M : col2;
                if (i % 2 == 0 && i > 0) x.y += 15;
                x.cv.drawText(info[i][0] + ":", xx, x.y + 12, k);
                x.cv.drawText(info[i][1], xx + 78, x.y + 12, v);
            }
            x.y += 26;
            ArrayList<Profile.Item> conds = Store.conditions(c);
            String[] heads = {"Chronic conditions", "Allergies", "Long-term medicines"};
            for (int t = 0; t < 3; t++) {
                StringBuilder sb = new StringBuilder();
                for (Profile.Item it : conds) if (it.type == t && (o.conditions == null || o.conditions.contains(it.id))) sb.append(sb.length() > 0 ? ", " : "").append(Profile.toEn(it.name));
                if (sb.length() == 0) continue;
                Paint kk = t == 1 ? x.paint(10, true, 0xFFD8344B) : k;
                x.cv.drawText(heads[t] + ":", M, x.y + 12, kk);
                x.cv.drawText(clip(sb.toString(), v, W - 2 * M - 130), M + 130, x.y + 12, v);
                x.y += 15;
            }
            if (!o.note.trim().isEmpty()) {
                x.cv.drawText("Notes:", M, x.y + 12, k);
                x.cv.drawText(clip(o.note.trim(), v, W - 2 * M - 130), M + 130, x.y + 12, v);
                x.y += 15;
            }
            x.y += 4;
            x.rule();
        }

        // ---------------- summary ----------------
        Paint hd = x.paint(13, true, 0xFF1B2A33);
        x.cv.drawText("Period: " + fmt("d MMM yyyy", o.from) + "  to  " + fmt("d MMM yyyy", o.to), M, x.y + 14, hd);
        x.y += 24;
        Paint body = x.paint(10, false, 0xFF1B2A33);
        if (list.isEmpty()) {
            x.cv.drawText("No readings were recorded in this period.", M, x.y + 12, body);
            x.y += 24;
        } else {
            int n = list.size();
            double sS = 0, sD = 0; int minS = 999, maxS = 0, minD = 999, maxD = 0, pc = 0, oc = 0; double sP = 0, sO = 0;
            int[] lv = new int[5];
            java.util.HashSet<Long> days = new java.util.HashSet<>();
            for (Health.Bp b : list) {
                sS += b.sys; sD += b.dia;
                minS = Math.min(minS, b.sys); maxS = Math.max(maxS, b.sys); minD = Math.min(minD, b.dia); maxD = Math.max(maxD, b.dia);
                if (b.pulse > 0) { sP += b.pulse; pc++; }
                if (b.spo2 > 0) { sO += b.spo2; oc++; }
                lv[Health.bpLevel(b.sys, b.dia)]++;
                days.add(Med.dayStart(b.t));
            }
            String[] lines = {
                    "Readings: " + n + " on " + days.size() + (days.size() == 1 ? " day" : " days") + String.format(Locale.US, "  (average %.1f per day)", n / (double) days.size()),
                    String.format(Locale.US, "Average BP: %d/%d mmHg     Systolic range: %d-%d     Diastolic range: %d-%d", Math.round(sS / n), Math.round(sD / n), minS, maxS, minD, maxD),
                    (pc > 0 ? String.format(Locale.US, "Average pulse: %d bpm (%d readings)", Math.round(sP / pc), pc) : "Pulse: not recorded")
                            + "     " + (oc > 0 ? String.format(Locale.US, "Average SpO2: %d%% (%d readings)", Math.round(sO / oc), oc) : "SpO2: not recorded"),
                    "Categories: Normal " + lv[0] + "  •  Elevated " + lv[1] + "  •  Stage 1 " + lv[2] + "  •  Stage 2 " + lv[3] + "  •  Crisis " + lv[4],
            };
            for (String s : lines) { x.cv.drawText(s, M, x.y + 12, body); x.y += 16; }
            x.y += 8;

            // ---------------- table ----------------
            boolean hasO2 = false;
            for (Health.Bp b : list) if (b.spo2 > 0) hasO2 = true;
            final boolean o2 = hasO2;
            float[] cols = o2 ? new float[]{M, M + 22, M + 84, M + 146, M + 228, M + 284, M + 344, M + 388, M + 432}
                    : new float[]{M, M + 22, M + 90, M + 158, M + 246, M + 310, M + 376, M + 376, M + 426};
            String[] head = {"#", "Day", "Date", "Time", "Systolic", "Diastolic", "Pulse", o2 ? "SpO2" : "", "Category"};
            // legend for the smart highlight
            java.util.HashMap<Long, Integer> countByDay = new java.util.HashMap<>();
            for (Health.Bp b : list) countByDay.merge(Med.dayStart(b.t), 1, Integer::sum);
            boolean anyMulti = false;
            for (int cnt : countByDay.values()) if (cnt >= 3) anyMulti = true;
            if (anyMulti) {
                Paint lg = new Paint();
                lg.setColor(0xFFFFE9B8);
                x.cv.drawRoundRect(new RectF(M - 4, x.y, M + 10, x.y + 12), 3, 3, lg);
                lg.setColor(0xFFE0A21B);
                x.cv.drawRect(M - 4, x.y, M - 1, x.y + 12, lg);
                x.cv.drawText("Highlighted = days with 3 or more readings (the day's average follows them)", M + 16, x.y + 10, x.paint(9, false, 0xFF6B4E00));
                x.y += 18;
            }
            Paint th = x.paint(9.5f, true, 0xFFFFFFFF), td = x.paint(9.5f, false, 0xFF1B2A33), tdb = x.paint(9.5f, true, 0xFF1B2A33);
            Runnable header = () -> {
                Paint bg = new Paint();
                bg.setColor(0xFF4A2FB0);
                x.cv.drawRoundRect(new RectF(M - 4, x.y, W - M + 4, x.y + 20), 4, 4, bg);
                for (int i = 0; i < head.length; i++) x.cv.drawText(head[i], cols[i], x.y + 14, th);
                x.y += 24;
            };
            header.run();
            long lastDay = -1;
            int dayIdx = 0;
            int[] perDay = new int[list.size()];
            // reading number within its day (k of n)
            for (int i = 0; i < list.size(); i++) {
                long d = Med.dayStart(list.get(i).t);
                if (d != lastDay) { lastDay = d; dayIdx = 0; }
                perDay[i] = ++dayIdx;
            }
            Paint zebra = new Paint();
            zebra.setColor(0xFFF3F1FB);
            Paint multi = new Paint();
            multi.setColor(0xFFFFF1D2);
            Paint multiBar = new Paint();
            multiBar.setColor(0xFFE0A21B);
            int dayNo = 0;
            long prevDay = -1;
            for (int i = 0; i < list.size(); i++) {
                if (x.y > H - 70) { x.footer(); x.newPage(); header.run(); }
                Health.Bp b = list.get(i);
                long d = Med.dayStart(b.t);
                int ofDay = countByDay.get(d);
                if (d != prevDay) { dayNo++; prevDay = d; }
                if (ofDay >= 3) {
                    x.cv.drawRect(M - 4, x.y - 2, W - M + 4, x.y + 14, multi);
                    x.cv.drawRect(M - 4, x.y - 2, M - 1, x.y + 14, multiBar);
                } else if (dayNo % 2 == 0) x.cv.drawRect(M - 4, x.y - 2, W - M + 4, x.y + 14, zebra);
                int lvl = Health.bpLevel(b.sys, b.dia);
                x.cv.drawText(String.valueOf(i + 1), cols[0], x.y + 10, td);
                x.cv.drawText(fmt("EEEE", b.t), cols[1], x.y + 10, td);
                x.cv.drawText(fmt("dd/MM/yyyy", b.t), cols[2], x.y + 10, td);
                x.cv.drawText(fmt("h:mm a", b.t) + (ofDay > 1 ? " (" + perDay[i] + "/" + ofDay + ")" : ""), cols[3], x.y + 10, td);
                x.cv.drawText(String.valueOf(b.sys), cols[4] + 10, x.y + 10, tdb);
                x.cv.drawText(String.valueOf(b.dia), cols[5] + 10, x.y + 10, tdb);
                x.cv.drawText(b.pulse > 0 ? String.valueOf(b.pulse) : "-", cols[6] + 6, x.y + 10, td);
                if (o2) x.cv.drawText(b.spo2 > 0 ? b.spo2 + "%" : "-", cols[7] + 4, x.y + 10, td);
                Paint lp = x.paint(9.5f, true, LEVEL_COL[lvl]);
                x.cv.drawText(LEVEL_EN[lvl], cols[8], x.y + 10, lp);
                x.y += 16;
                // after the last reading of a busy day: its average
                boolean lastOfDay = i == list.size() - 1 || Med.dayStart(list.get(i + 1).t) != d;
                if (ofDay >= 3 && lastOfDay) {
                    double as = 0, ad = 0, ap = 0; int apc = 0;
                    for (Health.Bp q : list) if (Med.dayStart(q.t) == d) { as += q.sys; ad += q.dia; if (q.pulse > 0) { ap += q.pulse; apc++; } }
                    int ms = (int) Math.round(as / ofDay), md = (int) Math.round(ad / ofDay);
                    int al = Health.bpLevel(ms, md);
                    if (x.y > H - 60) { x.footer(); x.newPage(); header.run(); }
                    Paint avgBg = new Paint();
                    avgBg.setColor(0xFFFFE2A6);
                    x.cv.drawRect(M - 4, x.y - 2, W - M + 4, x.y + 14, avgBg);
                    x.cv.drawRect(M - 4, x.y - 2, M - 1, x.y + 14, multiBar);
                    Paint ab = x.paint(9.5f, true, 0xFF6B4E00);
                    x.cv.drawText("Daily average (" + ofDay + " readings)", cols[1], x.y + 10, ab);
                    x.cv.drawText(String.valueOf(ms), cols[4] + 10, x.y + 10, ab);
                    x.cv.drawText(String.valueOf(md), cols[5] + 10, x.y + 10, ab);
                    x.cv.drawText(apc > 0 ? String.valueOf(Math.round(ap / apc)) : "-", cols[6] + 6, x.y + 10, ab);
                    x.cv.drawText(LEVEL_EN[al], cols[8], x.y + 10, x.paint(9.5f, true, LEVEL_COL[al]));
                    x.y += 18;
                }
            }
            x.y += 10;
            Paint note = x.paint(8.5f, false, 0xFF6B7E85);
            if (x.y > H - 60) { x.footer(); x.newPage(); }
            x.cv.drawText("Categories follow the AHA guideline: Normal <120/80, Elevated 120-129/<80, Stage 1 130-139 or 80-89, Stage 2 >=140 or >=90, Crisis >180 or >120.", M, x.y + 8, note);
            x.y += 18;
        }

        // ---------------- medications ----------------
        if (o.meds) {
            ArrayList<Med> meds = Store.meds(c);
            if (!meds.isEmpty()) {
                if (x.y > H - 120) { x.footer(); x.newPage(); }
                x.rule();
                x.cv.drawText("Current Medications", M, x.y + 14, hd);
                x.y += 24;
                float[] mc = {M, M + 140, M + 270, M + 355, M + 425};
                String[] mh = {"Trade name", "Generic (scientific) name", "Strength", "Dose", "Schedule"};
                Paint th = x.paint(9.5f, true, 0xFFFFFFFF), td = x.paint(9.5f, false, 0xFF1B2A33);
                Paint bg = new Paint();
                bg.setColor(0xFF14958C);
                x.cv.drawRoundRect(new RectF(M - 4, x.y, W - M + 4, x.y + 20), 4, 4, bg);
                for (int i = 0; i < mh.length; i++) x.cv.drawText(mh[i], mc[i], x.y + 14, th);
                x.y += 24;
                for (Med m : meds) {
                    if (!m.person.isEmpty()) continue;   // family members' medicines are not the patient's
                    if (x.y > H - 60) { x.footer(); x.newPage(); }
                    x.cv.drawText(clip(L.toEn(m.name) + (m.kind == Med.KIND_VITAMIN ? " (supplement)" : ""), td, 132), mc[0], x.y + 10, td);
                    x.cv.drawText(clip(m.generic.isEmpty() ? "-" : m.generic, td, 124), mc[1], x.y + 10, td);
                    x.cv.drawText(clip(m.strength.isEmpty() ? "-" : L.toEn(m.strength), td, 80), mc[2], x.y + 10, td);
                    x.cv.drawText(clip(Ui.num(m.perDose) + " " + unitEn(m.unit), td, 66), mc[3], x.y + 10, td);
                    x.cv.drawText(clip(scheduleEn(m), td, W - M - mc[4]), mc[4], x.y + 10, td);
                    x.y += 17;
                }
            }
        }

        // ---------------- latest labs (optional) ----------------
        if (o.labs) {
            ArrayList<Labs.Result> all = Store.labs(c);
            if (!all.isEmpty()) {
                if (x.y > H - 120) { x.footer(); x.newPage(); }
                x.y += 6;
                x.rule();
                x.cv.drawText("Latest Lab Results", M, x.y + 14, hd);
                x.y += 24;
                Paint td = x.paint(9.5f, false, 0xFF1B2A33), tb = x.paint(9.5f, true, 0xFF1B2A33);
                java.util.HashSet<String> seen = new java.util.HashSet<>();
                for (Labs.Result r : all) {
                    String k = r.key + ":" + r.name;
                    if (!seen.add(k)) continue;
                    if (x.y > H - 60) { x.footer(); x.newPage(); }
                    x.cv.drawText(clip(r.enName(), td, 170), M, x.y + 10, td);
                    Paint vp = r.status() == 0 || r.status() == 2 ? tb : x.paint(9.5f, true, 0xFFD8344B);
                    x.cv.drawText(Labs.fmt(r.value) + " " + r.unit, M + 180, x.y + 10, vp);
                    double po = Labs.pctOutside(r);
                    String flag = Double.isNaN(po) || po == 0 ? "" : (po > 0 ? "  (+" : "  (-") + Labs.pct(Math.abs(po)) + (po > 0 ? " above)" : " below)");
                    x.cv.drawText(clip(Labs.rangeText(r).replace("–", "-") + flag, td, 105), M + 300, x.y + 10, td);
                    x.cv.drawText(fmt("dd/MM/yyyy", r.date), M + 410, x.y + 10, td);
                    x.y += 16;
                }
            }
        }
        // ---------------- full doctor file (optional sections) ----------------
        Paint hd2 = x.paint(13, true, 0xFF1B2A33), td2 = x.paint(9.5f, false, 0xFF1B2A33), tb2 = x.paint(9.5f, true, 0xFF1B2A33);
        long now = System.currentTimeMillis();
        if (o.adherence) {
            ArrayList<Med> ms = new ArrayList<>();
            for (Med m : Store.meds(c)) if (m.person.isEmpty() && m.kind == Med.KIND_MED) ms.add(m);
            int p7 = Care.adherencePct(ms, 7, now), p30 = Care.adherencePct(ms, 30, now);
            section(x, "Medication Adherence (confirmed doses)", hd2);
            line(x, "Last 7 days", p7 < 0 ? "-" : p7 + "%", tb2, td2);
            line(x, "Last 30 days", p30 < 0 ? "-" : p30 + "%", tb2, td2);
            for (Med m : ms) {
                int[] a = Care.adherence(m, 30, now);
                if (a[0] + a[1] == 0) continue;
                line(x, clip(L.toEn(m.name), td2, 150), a[0] + " taken, " + a[1] + " missed (30 days)", tb2, td2);
            }
        }
        if (o.diary) {
            ArrayList<Care.Day> days = Store.diary(c);
            if (!days.isEmpty()) {
                int u = Care.uas7(days, now);
                section(x, "Urticaria Diary (UAS7)", hd2);
                boolean was = L.en(); L.setEnglish(true);
                line(x, "UAS7 (last 7 days)", u < 0 ? "not enough days logged" : u + " / 42  -  " + Care.uasLabel(u), tb2, td2);
                String trig = Care.topTriggers(days, 30, now);
                if (!trig.isEmpty()) line(x, "Top triggers (30 d)", trig, tb2, td2);
                L.setEnglish(was);
                int n = 0;
                for (Care.Day d : days) {
                    if (!d.filled() || n++ >= 14) continue;
                    line(x, fmt("EEE dd/MM", Care.ymdToMillis(d.ymd)), "wheals " + d.wheals + ", itch " + d.itch + " = " + d.score() + "/6"
                            + (d.antihist ? ", antihistamine taken" : "") + (d.angio ? ", ANGIOEDEMA" : ""), td2, td2);
                }
            }
        }
        if (o.glasses) {
            ArrayList<Profile.Rx> rx = Store.glasses(c);
            if (!rx.isEmpty()) {
                Profile.Rx g = rx.get(0);
                section(x, "Glasses Prescription (" + fmt("dd/MM/yyyy", g.date) + ")", hd2);
                line(x, "Right (OD)", "SPH " + Profile.diopter(g.odSph).replace('−', '-') + "   CYL " + Profile.diopter(g.odCyl).replace('−', '-') + "   AXIS " + Profile.axis(g.odAxis), tb2, td2);
                line(x, "Left (OS)", "SPH " + Profile.diopter(g.osSph).replace('−', '-') + "   CYL " + Profile.diopter(g.osCyl).replace('−', '-') + "   AXIS " + Profile.axis(g.osAxis), tb2, td2);
                if (!Double.isNaN(g.add) || !Double.isNaN(g.pd)) line(x, "ADD / PD", Profile.diopter(g.add).replace('−', '-') + " / " + (Double.isNaN(g.pd) ? "-" : Ui.num(g.pd) + " mm"), tb2, td2);
            }
        }
        if (o.visit) {
            Appt next = null;
            for (Appt a : Store.appts(c)) if (!a.past(now) && (next == null || a.when() < next.when())) next = a;
            if (next != null) {
                section(x, "Upcoming Visit", hd2);
                line(x, "Date", fmt("EEEE dd/MM/yyyy  h:mm a", next.when()), tb2, td2);
                line(x, "Clinic", next.clinic + (next.doctor.isEmpty() ? "" : "  -  " + next.doctor), tb2, td2);
                if (next.py > 0) {
                    Calendar pc = Calendar.getInstance();
                    pc.clear();
                    pc.set(next.py, next.pmo, next.pd, 12, 0, 0);
                    line(x, "Previous visit", fmt("dd/MM/yyyy", pc.getTimeInMillis()), tb2, td2);
                }
                if (!next.questions.isEmpty()) for (String q : next.questions.split("\n")) if (!q.trim().isEmpty()) line(x, "Question", q.trim(), tb2, td2);
            }
        }
        x.footer();
        doc.writeTo(out);
        doc.close();
    }

    private static void section(Ctx x, String title, Paint hd) {
        if (x.y > H - 110) { x.footer(); x.newPage(); }
        x.y += 6;
        x.rule();
        x.cv.drawText(title, M, x.y + 14, hd);
        x.y += 24;
    }

    /** Label + value; long values wrap onto more lines. */
    private static void line(Ctx x, String label, String value, Paint lp, Paint vp) {
        float max = W - 2 * M - 140;
        ArrayList<String> parts = new ArrayList<>();
        String rest = value;
        while (vp.measureText(rest) > max && rest.length() > 10) {
            int cut = rest.length();
            while (cut > 1 && vp.measureText(rest.substring(0, cut)) > max) cut--;
            int sp = rest.lastIndexOf(' ', cut);
            if (sp > cut / 2) cut = sp;
            parts.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        parts.add(rest);
        for (int i = 0; i < parts.size(); i++) {
            if (x.y > H - 50) { x.footer(); x.newPage(); }
            if (i == 0) x.cv.drawText(label, M, x.y + 10, lp);
            x.cv.drawText(parts.get(i), M + 140, x.y + 10, vp);
            x.y += 14;
        }
        x.y += 2;
    }

    private static String clip(String s, Paint p, float max) {
        if (p.measureText(s) <= max) return s;
        while (s.length() > 1 && p.measureText(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    static String unitEn(String u) {
        switch (u) {
            case "حبة": return "tablet";
            case "كبسولة": return "capsule";
            case "حقنة": return "injection";
            case "ملعقة": return "spoon";
            case "قطرة": return "drop";
            case "ملل": return "ml";
            case "كيس": return "sachet";
            case "بخة": return "puff";
            default: return u;
        }
    }

    static String scheduleEn(Med m) {
        String t = clockEn(m.dailyH, m.dailyM);
        if (m.mode == Med.MODE_DAILY) return "Daily at " + t + (m.restMask != 0 ? ", rest days" : "");
        if (m.mode == Med.MODE_PERIODIC) {
            String u = m.periodUnit == Med.UNIT_MONTH ? "month" : m.periodUnit == Med.UNIT_WEEK ? "week" : "day";
            return (m.periodN == 1 ? "Every " + u : "Every " + m.periodN + " " + u + "s") + " at " + t;
        }
        int h = m.interval / 60, mi = m.interval % 60;
        String every = h > 0 ? h + "h" + (mi > 0 ? " " + mi + "m" : "") : mi + "m";
        return "Every " + every + ", " + (m.count + 1) + "x/day";
    }

    private static String clockEn(int h, int m) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        return fmt("h:mm a", c.getTimeInMillis());
    }

    static String fmt(String pattern, long t) { return new SimpleDateFormat(pattern, Locale.US).format(new Date(t)); }

    /** Page cursor. */
    static final class Ctx {
        final PdfDocument doc;
        PdfDocument.Page page;
        Canvas cv;
        float y;
        int pageNo = 0;
        Ctx(PdfDocument d) { doc = d; }

        void newPage() {
            pageNo++;
            page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
            cv = page.getCanvas();
            Paint band = new Paint();
            band.setColor(0xFF7B5CE6);
            cv.drawRect(0, 0, W, 6, band);
            y = M;
        }

        void footer() {
            Paint f = paint(8.5f, false, 0xFF8A9A9C);
            cv.drawText("MHM health app  •  Page " + pageNo, M, H - 22, f);
            cv.drawText("Readings recorded by the patient at home", W - M - f.measureText("Readings recorded by the patient at home"), H - 22, f);
            doc.finishPage(page);
        }

        void rule() {
            Paint l = new Paint();
            l.setColor(0xFFE1E6E8);
            l.setStrokeWidth(1);
            cv.drawLine(M, y + 4, W - M, y + 4, l);
            y += 12;
        }

        Paint paint(float size, boolean bold, int color) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTextSize(size);
            p.setColor(color);
            p.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL));
            return p;
        }
    }
}
