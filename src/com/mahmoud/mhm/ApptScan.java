package com.mahmoud.mhm;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a follow-up appointment slip (Arabic or English, photo OCR or PDF text): the next appointment
 * date and time, clinic, doctor, hospital, patient name and the previous visit date. Pure Java.
 */
public final class ApptScan {
    private ApptScan() {}

    public static final class Result {
        public int y = -1, mo, d, h = -1, mi;          // next appointment (mo 0-based)
        public int py = -1, pmo, pd;                    // previous visit
        public String clinic = "", doctor = "", place = "", patient = "";
        public boolean hasDate() { return y > 0; }
        public boolean any() { return hasDate() || !clinic.isEmpty() || !doctor.isEmpty() || !patient.isEmpty(); }
    }

    /** A date found in the text with its position. */
    static final class Hit {
        final int y, mo, d, line, pos;
        Hit(int y, int mo, int d, int line, int pos) { this.y = y; this.mo = mo; this.d = d; this.line = line; this.pos = pos; }
        long millis() { Calendar c = Calendar.getInstance(); c.clear(); c.set(y, mo, d, 12, 0, 0); return c.getTimeInMillis(); }
    }

    private static final String EN_M = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec";
    private static final String[][] AR_M = {
            {"كانون الثاني", "يناير", "جانفي"}, {"شباط", "فبراير", "فيفري"}, {"آذار", "اذار", "مارس"}, {"نيسان", "أبريل", "ابريل"},
            {"أيار", "ايار", "مايو"}, {"حزيران", "يونيو", "يونيه"}, {"تموز", "يوليو", "يوليه"}, {"آب", "اب", "أغسطس", "اغسطس"},
            {"أيلول", "ايلول", "سبتمبر"}, {"تشرين الأول", "تشرين الاول", "أكتوبر", "اكتوبر"}, {"تشرين الثاني", "نوفمبر"}, {"كانون الأول", "كانون الاول", "ديسمبر"}};

    private static final Pattern NUM_DATE = Pattern.compile("(?<!\\d)(\\d{1,4})\\s*[/.\\-]\\s*(\\d{1,2})\\s*[/.\\-]\\s*(\\d{2,4})(?!\\d)");
    private static final Pattern TXT_DATE = Pattern.compile("(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?[\\s\\-/.,]*(" + EN_M + ")[a-z]*\\.?[\\s\\-/.,]*(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern TXT_DATE2 = Pattern.compile("(" + EN_M + ")[a-z]*\\.?[\\s\\-/.]*(\\d{1,2})(?:st|nd|rd|th)?[\\s,\\-/.]*(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("(?<![\\d/.\\-])([01]?\\d|2[0-3])\\s*[:٫.]\\s*([0-5]\\d)(?![\\d/.\\-])\\s*(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?|ص(?:باحاً|باحا|باح)?|م(?:ساءً|ساء|ساءا)?|ظهراً|ظهرا|عصراً|عصرا)?", Pattern.CASE_INSENSITIVE);

    private static final Pattern NEXT = Pattern.compile("next\\s*(?:appointment|visit|follow)|follow\\s*-?\\s*up\\s*(?:date|appointment|on)?|appointment\\s*(?:date|time|on)?|return\\s*(?:date|visit)|revisit|re-?visit|"
            + "الموعد\\s*القادم|موعد\\s*المراجعة|موعد\\s*مراجعة|تاريخ\\s*المراجعة|المراجعة\\s*القادمة|موعد\\s*العودة|تاريخ\\s*الموعد|موعد\\s*الزيارة|الزيارة\\s*القادمة|موعدك|الموعد|موعد", Pattern.CASE_INSENSITIVE);
    private static final Pattern PREV = Pattern.compile("last\\s*visit|previous\\s*visit|prev\\.?\\s*visit|visit\\s*date|date\\s*of\\s*visit|today'?s?\\s*visit|seen\\s*on|"
            + "المراجعة\\s*السابقة|الزيارة\\s*السابقة|آخر\\s*مراجعة|اخر\\s*مراجعة|تاريخ\\s*الزيارة|تاريخ\\s*آخر|المراجعة\\s*الحالية|تاريخ\\s*الكشف", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOISE = Pattern.compile("birth|dob|d\\.o\\.b|الميلاد|print|طباعة|issued|الإصدار|الاصدار|expiry|انتهاء|تاريخ\\s*الطلب", Pattern.CASE_INSENSITIVE);

    private static final Pattern L_PATIENT = Pattern.compile("(?:patient'?s?\\s*name|name\\s*of\\s*patient|اسم\\s*المري[ضظ]|اسم\\s*المراجع|المراجع(?=\\s*[:：])|(?<![a-z])patient(?![a-z])|المري[ضظ]|^\\s*(?:الاسم|name))\\s*[:：\\-]?\\s*(.*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern L_DOCTOR = Pattern.compile("(?:doctor'?s?\\s*name|physician|consultant|doctor|dr\\.|dr\\s|اسم\\s*الطبيب|الطبيب\\s*المعالج|الطبيب|الدكتور|الدكتورة|د\\s*\\.)\\s*[:：\\-]?\\s*(.*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern L_CLINIC = Pattern.compile("(?:clinic|department|dept\\.?|speciality|specialty|العيادة|عيادة|القسم|الاختصاص|التخصص)\\s*[:：\\-]?\\s*(.*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern L_PLACE = Pattern.compile("((?:مستشفى|مركز|مدينة\\s*الحسين\\s*الطبية|الخدمات\\s*الطبية)[^\\n:：]{0,45}|[A-Za-z .'\\-]{2,40}(?:hospital|medical\\s*cent(?:er|re)|medical\\s*city|health\\s*cent(?:er|re)))", Pattern.CASE_INSENSITIVE);

    /** Stops a captured value at the next label on the same line. */
    private static final Pattern NEXT_LABEL = Pattern.compile("\\s{2,}|\\s[|]\\s|(?:patient|doctor|clinic|date|time|age|sex|file|mrn|id|no\\.?|رقم|التاريخ|تاريخ|الوقت|الساعة|العمر|الجنس|الطبيب|العيادة|عيادة|المريض|الموعد|موعد)\\s*[:：]", Pattern.CASE_INSENSITIVE);

    public static Result parse(String text) {
        Result r = new Result();
        if (text == null) return r;
        String[] lines = Labs.latinDigits(text).replace('\r', '\n').split("\n");
        ArrayList<Hit> hits = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) hits.addAll(dates(lines[i], i));

        // ---- next appointment date ----
        Hit next = null, prev = null;
        for (Hit h : hits) {
            String line = lines[h.line];
            String before = line.substring(0, Math.min(line.length(), h.pos));
            String ctx = (h.line > 0 ? lines[h.line - 1] + " " : "") + before;
            if (NOISE.matcher(before).find()) continue;
            boolean isPrev = PREV.matcher(before).find() || (before.trim().isEmpty() && h.line > 0 && PREV.matcher(lines[h.line - 1]).find() && !NEXT.matcher(lines[h.line - 1]).find());
            boolean isNext = !isPrev && (NEXT.matcher(before).find() || (before.trim().isEmpty() && h.line > 0 && NEXT.matcher(ctx).find()));
            if (isPrev && prev == null) prev = h;
            if (isNext && next == null) next = h;
        }
        long today = startOfToday();
        if (next == null) {   // no label: the nearest future date is the appointment
            for (Hit h : hits) {
                if (NOISE.matcher(lines[h.line]).find()) continue;
                if (h.millis() >= today && (next == null || h.millis() < next.millis())) next = h;
            }
        }
        if (prev == null) {   // latest past date that isn't the birth date
            for (Hit h : hits) {
                if (h == next || NOISE.matcher(lines[h.line]).find()) continue;
                if (h.millis() < today && h.millis() > today - 3L * 365 * 86_400_000L && (prev == null || h.millis() > prev.millis())) prev = h;
            }
        }
        if (next != null) {
            r.y = next.y; r.mo = next.mo; r.d = next.d;
            // time: same line after the date, else nearby lines mentioning time / الساعة
            int[] t = timeIn(lines[next.line].substring(next.pos));
            if (t == null) t = timeIn(lines[next.line]);
            for (int k = 1; t == null && k <= 2; k++) {
                if (next.line + k < lines.length) t = timeIn(lines[next.line + k]);
                if (t == null && next.line - k >= 0) t = timeIn(lines[next.line - k]);
            }
            if (t != null) { r.h = t[0]; r.mi = t[1]; }
        }
        if (prev != null && (next == null || prev.millis() < next.millis())) { r.py = prev.y; r.pmo = prev.mo; r.pd = prev.d; }

        // ---- names ----
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i].trim();
            if (ln.isEmpty()) continue;
            if (r.patient.isEmpty()) r.patient = value(L_PATIENT, ln, lines, i, true);
            if (r.doctor.isEmpty()) r.doctor = value(L_DOCTOR, ln, lines, i, true);
            if (r.clinic.isEmpty()) r.clinic = value(L_CLINIC, ln, lines, i, false);
            if (r.place.isEmpty()) {
                Matcher m = L_PLACE.matcher(ln);
                if (m.find()) r.place = clean(m.group(1));
            }
        }
        if (!r.doctor.isEmpty() && !r.doctor.matches("(?i)^(?:dr\\.?\\s|د\\s*[.\\s]|دكتور|الدكتور).*")) r.doctor = (isArabic(r.doctor) ? "د. " : "Dr. ") + r.doctor;
        if (r.clinic.isEmpty() && !r.place.isEmpty() && r.place.matches(".*(?:عيادة|clinic).*")) r.clinic = r.place;
        return r;
    }

    private static String value(Pattern label, String line, String[] lines, int i, boolean person) {
        Matcher m = label.matcher(line);
        if (!m.find()) return "";
        String v = m.group(1);
        String lab = line.substring(m.start(), m.start(1)).trim();
        boolean clinicWord = lab.equals("عيادة") || lab.equalsIgnoreCase("clinic");
        Matcher stop = NEXT_LABEL.matcher(v);
        if (stop.find() && stop.start() > 1) v = v.substring(0, stop.start());
        v = clean(v);
        if (v.isEmpty() && i + 1 < lines.length) v = clean(lines[i + 1]);     // label alone, value on the next line
        if (v.length() < 2 || v.length() > 45) return "";
        if (clinicWord && !v.contains("عيادة") && !v.toLowerCase(Locale.US).contains("clinic")) v = isArabic(v) ? "عيادة " + v : v + " Clinic";
        if (person && v.matches(".*\\d{3,}.*")) v = v.replaceAll("[\\d/\\-.:]+", " ").replaceAll("\\s+", " ").trim();
        if (v.length() < 2) return "";
        // a label word alone is not a value
        if (v.matches("(?i)^(?:name|date|time|clinic|doctor|patient|الاسم|التاريخ|الوقت|العيادة|الطبيب|المريض)$")) return "";
        return v;
    }

    private static String clean(String s) {
        if (s == null) return "";
        s = s.replaceAll("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]", "");
        s = s.replaceAll("[|_*~•:：=#]+", " ").replaceAll("\\s+", " ").trim();
        // an Arabic value with stray Latin letters from OCR noise: keep the Arabic words
        int ar = s.replaceAll("[^\\u0600-\\u06FF]", "").length(), la = s.replaceAll("[^A-Za-z]", "").length();
        if (ar > 0 && la > 0) {   // mixed scripts from OCR noise: keep the main one
            if (ar >= la) s = s.replaceAll("\\b[A-Za-z]{2,}\\b", " ");
            else s = s.replaceAll("[\\u0600-\\u06FF]+", " ");
            s = s.replaceAll("\\s+", " ").trim();
        }
        s = s.replaceAll("^[\\-–.,،]+|[\\-–.,،]+$", "").trim();
        return s;
    }

    private static boolean isArabic(String s) { return s.matches(".*[\\u0600-\\u06FF].*"); }

    static ArrayList<Hit> dates(String line, int idx) {
        ArrayList<Hit> out = new ArrayList<>();
        Matcher m = NUM_DATE.matcher(line);
        while (m.find()) {
            int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2)), c = Integer.parseInt(m.group(3));
            int y, mo, d;
            if (m.group(1).length() == 4) { y = a; mo = b; d = c; }
            else { y = c < 100 ? 2000 + c : c; if (a > 12 && b <= 12) { d = a; mo = b; } else if (b > 12 && a <= 12) { d = b; mo = a; } else { d = a; mo = b; } }
            add(out, y, mo, d, idx, m.start());
        }
        m = TXT_DATE.matcher(line);
        while (m.find()) add(out, Integer.parseInt(m.group(3)), enMonth(m.group(2)), Integer.parseInt(m.group(1)), idx, m.start());
        m = TXT_DATE2.matcher(line);
        while (m.find()) add(out, Integer.parseInt(m.group(3)), enMonth(m.group(1)), Integer.parseInt(m.group(2)), idx, m.start());
        // Arabic month names: "12 كانون الأول 2026" / "12 ديسمبر 2026"
        for (int k = 0; k < 12; k++)
            for (String name : AR_M[k]) {
                Matcher am = Pattern.compile("(?<!\\d)(\\d{1,2})\\s*(?:من\\s*)?(?:شهر\\s*)?" + Pattern.quote(name) + "[\\s،,/\\-]*(?:\\(\\d{1,2}\\)\\s*)?(\\d{4})").matcher(line);
                while (am.find()) add(out, Integer.parseInt(am.group(2)), k + 1, Integer.parseInt(am.group(1)), idx, am.start());
            }
        return out;
    }

    private static void add(ArrayList<Hit> out, int y, int mo, int d, int line, int pos) {
        int thisYear = Calendar.getInstance().get(Calendar.YEAR);
        if (y < thisYear - 5 || y > thisYear + 3 || mo < 1 || mo > 12 || d < 1 || d > 31) return;
        for (Hit h : out) if (h.pos == pos) return;
        out.add(new Hit(y, mo - 1, d, line, pos));
    }

    private static int enMonth(String s) {
        String[] ms = EN_M.split("\\|");
        s = s.toLowerCase(Locale.US).substring(0, 3);
        for (int i = 0; i < 12; i++) if (ms[i].equals(s)) return i + 1;
        return 0;
    }

    /** {hour 0-23, minute} or null. Times without am/pm between 1 and 6 are read as afternoon (clinics rarely open at 3 am). */
    static int[] timeIn(String s) {
        Matcher m = TIME.matcher(s);
        while (m.find()) {
            int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2));
            String ap = m.group(3) == null ? "" : m.group(3).toLowerCase(Locale.US).replace(".", "").replace(" ", "");
            boolean pm = ap.startsWith("p") || ap.startsWith("م") || ap.startsWith("ظ") || ap.startsWith("ع");
            boolean am = ap.startsWith("a") || ap.startsWith("ص");
            if (pm && h < 12) h += 12;
            if (am && h == 12) h = 0;
            if (!pm && !am && h >= 1 && h <= 6) h += 12;
            if (h < 6 && !am) continue;
            return new int[]{h, mi};
        }
        return null;
    }

    private static long startOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
