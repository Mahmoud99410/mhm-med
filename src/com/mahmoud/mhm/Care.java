package com.mahmoud.mhm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/**
 * Follow-up helpers: the urticaria (hives) diary with the UAS7 score, medicine interaction / allergy
 * warnings, and dose adherence. Logic is pure Java.
 */
public final class Care {
    private Care() {}

    // ================================================================ urticaria diary (UAS7)

    /** The diary is optional: it shows only for someone who added urticaria (hives) to their allergies or conditions. */
    public static boolean hivesOn(android.content.Context c) {
        for (Profile.Item it : Store.conditions(c)) if (Profile.isUrticaria(it.name)) return true;
        return false;
    }
    /** One day: wheals 0–3, itch 0–3 (UAS), triggers, antihistamine taken, notes. */
    public static final class Day {
        public int ymd;            // 20261117
        public int wheals = -1, itch = -1;
        public boolean antihist, angio;
        public String triggers = "", notes = "";
        public int score() { return Math.max(0, wheals) + Math.max(0, itch); }
        public boolean filled() { return wheals >= 0 && itch >= 0; }
    }

    public static int ymd(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }

    public static long ymdToMillis(int ymd) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(ymd / 10000, ymd / 100 % 100 - 1, ymd % 100, 12, 0, 0);
        return c.getTimeInMillis();
    }

    public static Day find(ArrayList<Day> l, int ymd) { for (Day d : l) if (d.ymd == ymd) return d; return null; }

    /** UAS7 = sum of the daily scores of the last 7 days (0–42). Returns -1 when fewer than 4 days are filled. */
    public static int uas7(ArrayList<Day> l, long endDay) {
        int sum = 0, filled = 0;
        for (int i = 0; i < 7; i++) {
            Day d = find(l, ymd(endDay - i * 86_400_000L));
            if (d != null && d.filled()) { sum += d.score(); filled++; }
        }
        if (filled < 4) return -1;
        return filled == 7 ? sum : Math.round(sum * 7f / filled);   // estimate for a partly filled week
    }

    public static int filledDays(ArrayList<Day> l, long endDay) {
        int n = 0;
        for (int i = 0; i < 7; i++) { Day d = find(l, ymd(endDay - i * 86_400_000L)); if (d != null && d.filled()) n++; }
        return n;
    }

    /** UAS7 category: 0 free, 1–6 well controlled, 7–15 mild, 16–27 moderate, 28–42 severe. */
    public static int uasLevel(int s) { return s < 0 ? -1 : s == 0 ? 0 : s <= 6 ? 1 : s <= 15 ? 2 : s <= 27 ? 3 : 4; }

    public static String uasLabel(int s) {
        switch (uasLevel(s)) {
            case 0: return L.p("بدون أعراض", "Itch- and hive-free");
            case 1: return L.p("مسيطر عليه جيداً", "Well controlled");
            case 2: return L.p("نشاط خفيف", "Mild activity");
            case 3: return L.p("نشاط متوسط", "Moderate activity");
            case 4: return L.p("نشاط شديد", "Severe activity");
            default: return L.p("سجّل 4 أيام على الأقل", "Log at least 4 days");
        }
    }

    public static final String[] TRIGGERS_AR = {"طعام", "حرارة/تعرق", "برد", "ضغط على الجلد", "توتر/ضغط نفسي", "دواء مسكّن", "عدوى/زكام", "قلة نوم", "رياضة", "عطور/منظفات"};
    public static final String[] TRIGGERS_EN = {"Food", "Heat/sweat", "Cold", "Pressure on skin", "Stress", "Painkiller", "Infection/cold", "Poor sleep", "Exercise", "Perfume/detergent"};

    public static String[] triggers() { return L.en() ? TRIGGERS_EN : TRIGGERS_AR; }

    /** Stored trigger (Arabic or English) → shown in the app language. */
    public static String trigShow(String t) {
        for (int i = 0; i < TRIGGERS_AR.length; i++) if (TRIGGERS_AR[i].equals(t) || TRIGGERS_EN[i].equals(t)) return triggers()[i];
        return t;
    }

    /** Shown trigger → stored form (Arabic). */
    public static String trigKey(String t) {
        for (int i = 0; i < TRIGGERS_AR.length; i++) if (TRIGGERS_AR[i].equals(t) || TRIGGERS_EN[i].equals(t)) return TRIGGERS_AR[i];
        return t;
    }

    public static ArrayList<Day> parseDays(String json) {
        ArrayList<Day> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Day d = new Day();
                d.ymd = o.optInt("d"); d.wheals = o.optInt("w", -1); d.itch = o.optInt("i", -1);
                d.antihist = o.optBoolean("ah"); d.angio = o.optBoolean("ae");
                d.triggers = o.optString("t"); d.notes = o.optString("n");
                out.add(d);
            }
        } catch (Exception ignored) { }
        java.util.Collections.sort(out, (x, y) -> y.ymd - x.ymd);
        return out;
    }

    public static String daysJson(ArrayList<Day> l) {
        JSONArray a = new JSONArray();
        try {
            for (Day d : l) a.put(new JSONObject().put("d", d.ymd).put("w", d.wheals).put("i", d.itch).put("ah", d.antihist).put("ae", d.angio)
                    .put("t", d.triggers).put("n", d.notes));
        } catch (Exception ignored) { }
        return a.toString();
    }

    /** Triggers counted over the last n days, most frequent first: "Food ×3, Heat ×2". */
    public static String topTriggers(ArrayList<Day> l, int n, long today) {
        java.util.LinkedHashMap<String, Integer> cnt = new java.util.LinkedHashMap<>();
        int from = ymd(today - (n - 1) * 86_400_000L);
        for (Day d : l) {
            if (d.ymd < from || d.triggers.isEmpty()) continue;
            for (String t : d.triggers.split("\\|")) if (!t.trim().isEmpty()) cnt.put(trigShow(t.trim()), cnt.getOrDefault(trigShow(t.trim()), 0) + 1);
        }
        ArrayList<java.util.Map.Entry<String, Integer>> es = new ArrayList<>(cnt.entrySet());
        java.util.Collections.sort(es, (x, y) -> y.getValue() - x.getValue());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(4, es.size()); i++) sb.append(i > 0 ? L.p("، ", ", ") : "").append(es.get(i).getKey()).append(" ×").append(es.get(i).getValue());
        return sb.toString();
    }

    // ================================================================ interactions & allergies
    /** Drug groups (generic names / common brands, lower case). */
    static final String[][] GROUPS = {
            {"penicillin", "penicillin", "amoxicillin", "amoxil", "augmentin", "ampicillin", "flucloxacillin", "piperacillin", "تازوسين", "أوجمنتين", "اموكسيل", "بنسلين"},
            {"ceph", "cefalexin", "cephalexin", "cefuroxime", "zinnat", "ceftriaxone", "cefixime", "cefdinir", "cefadroxil"},
            {"sulfa", "sulfamethoxazole", "co-trimoxazole", "septrin", "bactrim", "sulfasalazine"},
            {"nsaid", "ibuprofen", "brufen", "advil", "diclofenac", "voltaren", "cataflam", "naproxen", "naprosyn", "ketoprofen", "meloxicam", "mobic",
                    "celecoxib", "celebrex", "etoricoxib", "arcoxia", "indomethacin", "piroxicam", "ketorolac", "mefenamic", "ponstan", "بروفين", "فولتارين", "كتافلام", "آركوكسيا"},
            {"aspirin", "aspirin", "acetylsalicylic", "aspocid", "jusprin", "أسبرين", "اسبرين", "أسبوسيد"},
            {"opioid", "codeine", "tramadol", "morphine", "tramal", "oxycodone", "fentanyl", "كودايين", "ترامادول"},
            {"warfarin", "warfarin", "coumadin", "marevan", "وارفارين"},
            {"doac", "rivaroxaban", "xarelto", "apixaban", "eliquis", "dabigatran", "pradaxa", "edoxaban"},
            {"antiplatelet", "clopidogrel", "plavix", "ticagrelor", "brilinta", "prasugrel"},
            {"acei", "lisinopril", "enalapril", "captopril", "ramipril", "perindopril", "zestril", "renitec", "tritace", "coversyl"},
            {"arb", "valsartan", "losartan", "irbesartan", "candesartan", "telmisartan", "olmesartan", "diovan", "cozaar", "aprovel", "atacand", "micardis", "exforge", "co-diovan"},
            {"ksparing", "spironolactone", "aldactone", "eplerenone", "amiloride", "potassium chloride", "slow-k"},
            {"statin_cyp", "simvastatin", "atorvastatin", "lipitor", "zocor"},
            {"macrolide", "clarithromycin", "klacid", "erythromycin"},
            {"ppi", "omeprazole", "esomeprazole", "nexium", "pantoprazole", "lansoprazole", "rabeprazole", "losec", "controloc"},
            {"metformin", "metformin", "glucophage", "janumet", "galvus met", "glucovance"},
            {"ssri", "sertraline", "escitalopram", "citalopram", "fluoxetine", "paroxetine", "cipralex", "lustral", "prozac"},
            {"triptan", "sumatriptan", "rizatriptan", "zolmitriptan", "imigran", "maxalt"},
            {"sedating_ah", "chlorpheniramine", "hydroxyzine", "atarax", "diphenhydramine", "promethazine", "ketotifen"},
            {"benzo", "alprazolam", "xanax", "diazepam", "valium", "clonazepam", "rivotril", "lorazepam"},
            {"levothyroxine", "levothyroxine", "euthyrox", "eltroxin", "thyroxine"},
            {"calcium_iron", "calcium", "iron", "ferrous", "ferrograd", "feroglobin", "حديد", "كالسيوم"},
            {"quinolone", "ciprofloxacin", "ciprobay", "levofloxacin", "tavanic", "moxifloxacin"},
            {"beta_blocker", "bisoprolol", "concor", "atenolol", "metoprolol", "propranolol", "inderal", "carvedilol", "nebivolol"},
    };

    static String group(String name) {
        String n = name.toLowerCase(Locale.US);
        for (String[] g : GROUPS) for (int i = 1; i < g.length; i++) if (has(n, g[i])) return g[0];
        return null;
    }

    /** term at the start of a word ("iron" must not match "spironolactone"). */
    static boolean has(String text, String term) {
        int i = text.indexOf(term);
        while (i >= 0) {
            if (i == 0 || !Character.isLetter(text.charAt(i - 1))) return true;
            i = text.indexOf(term, i + 1);
        }
        return false;
    }

    /** Group names for one medicine (brand + generic). */
    static ArrayList<String> groups(String name, String generic) {
        ArrayList<String> out = new ArrayList<>();
        for (String s : new String[]{name, generic}) {
            if (s == null || s.isEmpty()) continue;
            String n = s.toLowerCase(Locale.US);
            for (String[] g : GROUPS) for (int i = 1; i < g.length; i++) if (has(n, g[i]) && !out.contains(g[0])) out.add(g[0]);
        }
        return out;
    }

    /** Pair rules: groupA, groupB, Arabic warning, English warning. */
    static final String[][] PAIRS = {
            {"warfarin", "nsaid", "الوارفارين مع مسكنات NSAIDs يزيد خطر النزيف.", "Warfarin with NSAID painkillers raises bleeding risk."},
            {"warfarin", "aspirin", "الوارفارين مع الأسبرين يزيد خطر النزيف — فقط بإشراف الطبيب.", "Warfarin with aspirin raises bleeding risk — only under a doctor's care."},
            {"doac", "nsaid", "مميّعات الدم مع مسكنات NSAIDs تزيد خطر النزيف.", "Blood thinners with NSAIDs raise bleeding risk."},
            {"doac", "aspirin", "مميّعات الدم مع الأسبرين تزيد خطر النزيف.", "Blood thinners with aspirin raise bleeding risk."},
            {"antiplatelet", "nsaid", "مضادات الصفائح مع NSAIDs تزيد خطر نزيف المعدة.", "Antiplatelets with NSAIDs raise stomach-bleeding risk."},
            {"warfarin", "macrolide", "الكلاريثرومايسين يرفع تأثير الوارفارين — يلزم فحص INR.", "Clarithromycin boosts warfarin — INR check needed."},
            {"warfarin", "quinolone", "السيبروفلوكساسين قد يرفع تأثير الوارفارين — يلزم فحص INR.", "Ciprofloxacin may boost warfarin — INR check needed."},
            {"acei", "arb", "الجمع بين ACE وARB لا يُنصح به عادةً (البوتاسيوم والكلى).", "ACE inhibitor + ARB together is usually not advised (potassium, kidneys)."},
            {"acei", "ksparing", "مع حافظات البوتاسيوم قد يرتفع البوتاسيوم — يلزم تحليل دوري.", "With potassium-sparing drugs potassium may rise — check it regularly."},
            {"arb", "ksparing", "مع حافظات البوتاسيوم قد يرتفع البوتاسيوم — يلزم تحليل دوري.", "With potassium-sparing drugs potassium may rise — check it regularly."},
            {"acei", "nsaid", "مسكنات NSAIDs تضعف أدوية الضغط وقد تؤثر على الكلى.", "NSAIDs weaken BP medicines and can affect the kidneys."},
            {"arb", "nsaid", "مسكنات NSAIDs تضعف أدوية الضغط وقد تؤثر على الكلى.", "NSAIDs weaken BP medicines and can affect the kidneys."},
            {"statin_cyp", "macrolide", "الكلاريثرومايسين مع بعض الستاتينات يزيد خطر آلام وتلف العضلات.", "Clarithromycin with some statins raises the risk of muscle damage."},
            {"ssri", "triptan", "مضادات الاكتئاب SSRI مع أدوية الشقيقة (تريبتان) قد تسبب متلازمة السيروتونين.", "SSRIs with triptans can cause serotonin syndrome."},
            {"ssri", "nsaid", "SSRI مع NSAIDs يزيد خطر نزيف المعدة.", "SSRIs with NSAIDs raise stomach-bleeding risk."},
            {"benzo", "opioid", "المهدئات مع الأفيونات تبطئ التنفس — خطر.", "Sedatives with opioids slow breathing — dangerous."},
            {"sedating_ah", "benzo", "مضادات الهستامين المنوّمة مع المهدئات تزيد النعاس.", "Sedating antihistamines with sedatives increase drowsiness."},
            {"levothyroxine", "calcium_iron", "خذ الكالسيوم أو الحديد بعد الثيروكسين بـ 4 ساعات (يقلّل امتصاصه).", "Take calcium/iron 4 hours after levothyroxine (they block its absorption)."},
            {"levothyroxine", "ppi", "أدوية المعدة (PPI) قد تقلّل امتصاص الثيروكسين.", "PPIs may reduce levothyroxine absorption."},
            {"quinolone", "calcium_iron", "خذ السيبروفلوكساسين قبل الكالسيوم/الحديد بساعتين على الأقل.", "Take ciprofloxacin at least 2 hours before calcium/iron."},
    };

    /** Allergy text → groups it forbids. */
    static final String[][] ALLERGY_GROUPS = {
            {"penicillin|amoxicillin|بنسلين|البنسلين|أموكس", "penicillin", "ceph"},
            {"sulfa|سلفا", "sulfa"},
            {"aspirin|أسبرين|الأسبرين|اسبرين", "aspirin", "nsaid"},
            {"nsaid|ibuprofen|بروفين|مسكنات", "nsaid", "aspirin"},
            {"codeine|opioid|كودايين|الأفيونات|tramadol", "opioid"},
            {"cephalosporin|سيفالوسبورين", "ceph"},
    };

    /** Warnings for a medicine against the other medicines, the allergies and chronic conditions. */
    public static ArrayList<String> warnings(String name, String generic, ArrayList<Med> others, ArrayList<Profile.Item> profile, int skipId) {
        ArrayList<String> out = new ArrayList<>();
        ArrayList<String> mine = groups(name, generic);
        if (mine.isEmpty() && name.trim().isEmpty()) return out;
        // allergies
        for (Profile.Item it : profile) {
            if (it.type != Profile.ALLERGY) continue;
            String a = (it.name + " " + it.notes).toLowerCase(Locale.US);
            for (String[] ag : ALLERGY_GROUPS) {
                if (!java.util.regex.Pattern.compile(ag[0]).matcher(a).find()) continue;
                for (int i = 1; i < ag.length; i++)
                    if (mine.contains(ag[i])) {
                        String w = (i == 1 ? L.p("⛔ لديك حساسية مسجّلة من «" + it.name + "» وهذا الدواء من نفس العائلة.", "⛔ You have a recorded allergy to “" + it.name + "” and this medicine is in the same family.")
                                : L.p("⚠️ لديك حساسية من «" + it.name + "» — هذا الدواء قريب منه وقد يسبب تحسساً عند بعض المرضى.", "⚠️ You're allergic to “" + it.name + "” — this medicine is related and may cross-react."));
                        if (!out.contains(w)) out.add(w);
                    }
            }
        }
        // chronic conditions
        for (Profile.Item it : profile) {
            if (it.type != Profile.CHRONIC) continue;
            String c = it.name.toLowerCase(Locale.US);
            boolean urticaria = c.contains("urticaria") || c.contains("hives") || c.contains("الشر") || c.contains("ارتكاريا") || c.contains("الأرتكاريا");
            boolean asthma = c.contains("asthma") || c.contains("ربو");
            boolean kidney = c.contains("kidney") || c.contains("الكلى") || c.contains("كلوي");
            if (urticaria && (mine.contains("nsaid") || mine.contains("aspirin")))
                out.add(L.p("⚠️ مسكنات الأسبرين وNSAIDs قد تثير نوبات الشرى (الأرتكاريا) — الباراسيتامول عادةً أأمن، استشر طبيبك.",
                        "⚠️ Aspirin and NSAIDs can trigger urticaria flares — paracetamol is usually safer; ask your doctor."));
            if (urticaria && mine.contains("opioid"))
                out.add(L.p("⚠️ الكودايين والأفيونات قد تزيد الحكة والشرى.", "⚠️ Codeine and opioids can worsen itching and hives."));
            if (urticaria && (mine.contains("acei")))
                out.add(L.p("⚠️ أدوية ACE قد تسبب تورّماً (وذمة وعائية) عند مرضى الشرى — راقب أي تورّم في الوجه أو الشفاه.", "⚠️ ACE inhibitors can cause swelling (angioedema) in people with urticaria — watch for face or lip swelling."));
            if (asthma && (mine.contains("nsaid") || mine.contains("aspirin")))
                out.add(L.p("⚠️ عند بعض مرضى الربو تثير NSAIDs والأسبرين نوبة ضيق نفس.", "⚠️ In some people with asthma NSAIDs/aspirin trigger breathing attacks."));
            if (asthma && mine.contains("beta_blocker"))
                out.add(L.p("⚠️ حاصرات بيتا قد تزيد ضيق النفس عند مرضى الربو.", "⚠️ Beta-blockers can worsen asthma."));
            if (kidney && mine.contains("nsaid"))
                out.add(L.p("⚠️ مسكنات NSAIDs تضر الكلى — تجنّبها مع أمراض الكلى إلا بإشراف الطبيب.", "⚠️ NSAIDs can harm the kidneys — avoid with kidney disease unless your doctor says so."));
        }
        // other medicines
        for (Med o : others) {
            if (o.id == skipId) continue;
            ArrayList<String> og = groups(o.name, o.generic);
            for (String[] pr : PAIRS)
                if ((mine.contains(pr[0]) && og.contains(pr[1])) || (mine.contains(pr[1]) && og.contains(pr[0]))) {
                    String w = "💊 " + o.title() + ": " + L.p(pr[2], pr[3]);
                    if (!out.contains(w)) out.add(w);
                }
            // same generic twice (e.g. two paracetamol brands)
            if (!generic.trim().isEmpty() && generic.trim().equalsIgnoreCase(o.generic.trim()))
                out.add(L.p("💊 «" + o.title() + "» فيه نفس المادة الفعالة — انتبه من الجرعة المضاعفة.", "💊 “" + o.title() + "” has the same active ingredient — watch for a double dose."));
            else for (String g : mine) if (og.contains(g) && !g.equals("calcium_iron")) {
                String w = L.p("💊 «" + o.title() + "» من نفس عائلة هذا الدواء — تأكد من الطبيب أنهما ليسا تكراراً.", "💊 “" + o.title() + "” is in the same drug family — check with your doctor it isn't a duplicate.");
                if (!out.contains(w)) out.add(w);
            }
        }
        return out;
    }

    // ================================================================ adherence
    /** {taken, missed} over the last n days for one medicine (log entries with a schedule time). */
    public static int[] adherence(Med m, int days, long now) {
        long from = Med.dayStart(now) - (days - 1) * Med.DAY;
        int taken = 0, missed = 0;
        for (Med.Entry e : m.log) {
            long t = e.s == Med.TAKEN && e.a > 0 ? e.a : e.t;
            if (t < from || t > now) continue;
            if (e.s == Med.TAKEN) taken++; else if (e.s == Med.MISSED) missed++;
        }
        return new int[]{taken, missed};
    }

    /** Percentage of confirmed doses over all meds (-1 when nothing was due). */
    public static int adherencePct(ArrayList<Med> meds, int days, long now) {
        int t = 0, m = 0;
        for (Med x : meds) { int[] a = adherence(x, days, now); t += a[0]; m += a[1]; }
        return t + m == 0 ? -1 : Math.round(t * 100f / (t + m));
    }

    /** Per day (oldest first): -1 nothing due, 0..100 % taken. */
    public static int[] daily(ArrayList<Med> meds, int days, long now) {
        int[] taken = new int[days], missed = new int[days];
        long start = Med.dayStart(now) - (days - 1) * Med.DAY;
        for (Med x : meds)
            for (Med.Entry e : x.log) {
                long t = e.s == Med.TAKEN && e.a > 0 ? e.a : e.t;
                int i = (int) ((Med.dayStart(t) - start) / Med.DAY);
                if (i < 0 || i >= days) continue;
                if (e.s == Med.TAKEN) taken[i]++; else if (e.s == Med.MISSED) missed[i]++;
            }
        int[] out = new int[days];
        for (int i = 0; i < days; i++) out[i] = taken[i] + missed[i] == 0 ? -1 : Math.round(taken[i] * 100f / (taken[i] + missed[i]));
        return out;
    }
}
