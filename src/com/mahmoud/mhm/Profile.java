package com.mahmoud.mhm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Medical profile: chronic diseases, allergies, long-term medicines and eyeglass prescriptions,
 * plus the readers that pick them out of OCR / PDF text. Parsers are pure Java.
 */
public final class Profile {
    private Profile() {}

    // ================================================================ conditions / allergies / long-term meds
    public static final int CHRONIC = 0, ALLERGY = 1, LONG_MED = 2;

    public static final class Item {
        public long id;
        public int type;
        public String name = "", since = "", notes = "";
        public Item() {}
        public Item(int type, String name) { this.type = type; this.name = name; this.id = System.nanoTime(); }
    }

    /** Known chronic conditions: key, English, Arabic, regex (English + Arabic). */
    static final String[][] CONDITIONS = {
            {"dm2", "Type 2 diabetes", "السكري من النوع الثاني", "type\\s*(?:2|ii|two)\\s*diabet\\w*|t2dm|niddm|السكري\\s*(?:من\\s*)?النوع\\s*(?:الثاني|2)"},
            {"dm1", "Type 1 diabetes", "السكري من النوع الأول", "type\\s*(?:1|i|one)\\s*diabet\\w*|t1dm|iddm|السكري\\s*(?:من\\s*)?النوع\\s*(?:الأول|الاول|1)"},
            {"dm", "Diabetes", "السكري", "diabetes(?:\\s*mellitus)?|\\bdm\\b|مرض\\s*السكري|داء\\s*السكري|مريض\\s*سكري"},
            {"prediabetes", "Prediabetes", "مقدمات السكري", "pre\\s*-?\\s*diabet\\w*|مقدمات\\s*السكري"},
            {"htn", "Hypertension", "ارتفاع ضغط الدم", "hypertension|\\bhtn\\b|high\\s*blood\\s*pressure|ارتفاع\\s*(?:في\\s*)?ضغط\\s*الدم|ارتفاع\\s*الضغط"},
            {"lipid", "High cholesterol (dyslipidemia)", "ارتفاع الكوليسترول والدهون", "dyslipid\\w*|hyperlipid\\w*|hypercholesterol\\w*|high\\s*cholesterol|ارتفاع\\s*(?:الكوليسترول|الدهون)"},
            {"cad", "Coronary artery disease", "مرض الشرايين التاجية", "coronary\\s*artery\\s*disease|\\bcad\\b|ischemic\\s*heart|angina|myocardial\\s*infarction|الشرايين\\s*التاجية|الذبحة\\s*الصدرية|جلطة\\s*(?:في\\s*)?القلب"},
            {"hf", "Heart failure", "قصور القلب", "heart\\s*failure|\\bchf\\b|قصور\\s*(?:في\\s*)?القلب|ضعف\\s*عضلة\\s*القلب"},
            {"af", "Atrial fibrillation", "الرجفان الأذيني", "atrial\\s*fibrillation|\\ba\\s*-?\\s*fib\\b|الرجفان\\s*الأذيني"},
            {"asthma", "Asthma", "الربو", "asthma|الربو|ربو"},
            {"urticaria", "Chronic urticaria (hives)", "الشرى المزمن (الأرتكاريا)", "(?:chronic\\s*(?:spontaneous\\s*|idiopathic\\s*)?)?urticaria|\\bcsu\\b|\\bciu\\b|hives|الشر[ىي](?![\\u0600-\\u06FF])|الأرتكاريا|الارتكاريا|ارتكاريا|أرتيكاريا"},
            {"rhinitis", "Allergic rhinitis", "التهاب الأنف التحسسي", "allergic\\s*rhinitis|hay\\s*fever|التهاب\\s*الأنف\\s*التحسسي|حساسية\\s*(?:ال)?أنف|حساسية\\s*الانف"},
            {"eczema", "Eczema (atopic dermatitis)", "الإكزيما", "eczema|atopic\\s*dermatitis|الإكزيما|الاكزيما|اكزيما"},
            {"angioedema", "Angioedema", "الوذمة الوعائية", "angio\\s*-?\\s*o?edema|الوذمة\\s*الوعائية"},
            {"copd", "COPD", "الانسداد الرئوي المزمن", "\\bcopd\\b|chronic\\s*obstructive|الانسداد\\s*الرئوي"},
            {"hypothyroid", "Hypothyroidism", "قصور الغدة الدرقية", "hypothyroid\\w*|hashimoto|قصور\\s*(?:في\\s*)?الغدة\\s*الدرقية|خمول\\s*الغدة"},
            {"hyperthyroid", "Hyperthyroidism", "فرط نشاط الغدة الدرقية", "hyperthyroid\\w*|graves|فرط\\s*نشاط\\s*الغدة|نشاط\\s*زائد\\s*(?:في\\s*)?الغدة"},
            {"ckd", "Chronic kidney disease", "مرض الكلى المزمن", "chronic\\s*kidney|\\bckd\\b|renal\\s*(?:failure|insufficiency)|قصور\\s*(?:في\\s*)?الكلى|الفشل\\s*الكلوي"},
            {"fattyliver", "Fatty liver", "الكبد الدهني", "fatty\\s*liver|nafld|masld|steatosis|الكبد\\s*الدهني|دهون\\s*على\\s*الكبد"},
            {"hepb", "Hepatitis B", "التهاب الكبد B", "hepatitis\\s*b|\\bhbv\\b|التهاب\\s*الكبد\\s*(?:الوبائي\\s*)?(?:ب|b)\\b"},
            {"hepc", "Hepatitis C", "التهاب الكبد C", "hepatitis\\s*c|\\bhcv\\b|التهاب\\s*الكبد\\s*(?:الوبائي\\s*)?(?:سي|c)\\b"},
            {"anemia", "Anaemia", "فقر الدم", "an(?:a)?emia|فقر\\s*(?:ال)?دم|أنيميا|انيميا"},
            {"ida", "Iron-deficiency anaemia", "فقر الدم بنقص الحديد", "iron\\s*deficiency|نقص\\s*(?:ال)?حديد"},
            {"thal", "Thalassemia", "الثلاسيميا", "thalass(?:a)?emia|ثلاسيميا|الثلاسيميا"},
            {"sickle", "Sickle cell disease", "فقر الدم المنجلي", "sickle\\s*cell|المنجلي"},
            {"g6pd", "G6PD deficiency", "نقص إنزيم G6PD (الفول)", "g6pd|favism|التفول|نقص\\s*إنزيم"},
            {"epilepsy", "Epilepsy", "الصرع", "epilep\\w*|seizure\\s*disorder|الصرع|صرع"},
            {"migraine", "Migraine", "الشقيقة (الصداع النصفي)", "migraine|الشقيقة|الصداع\\s*النصفي"},
            {"ra", "Rheumatoid arthritis", "التهاب المفاصل الروماتويدي", "rheumatoid\\s*arthritis|الروماتويد|الروماتيزم"},
            {"oa", "Osteoarthritis", "خشونة المفاصل", "osteoarthritis|خشونة\\s*(?:في\\s*)?(?:المفاصل|الركب?ة)"},
            {"gout", "Gout", "النقرس", "\\bgout\\b|النقرس"},
            {"osteoporosis", "Osteoporosis", "هشاشة العظام", "osteoporosis|هشاشة\\s*(?:ال)?عظام"},
            {"lupus", "Lupus (SLE)", "الذئبة الحمراء", "lupus|\\bsle\\b|الذئبة"},
            {"psoriasis", "Psoriasis", "الصدفية", "psoriasis|الصدفية"},
            {"crohn", "Crohn's disease", "داء كرون", "crohn|كرون"},
            {"uc", "Ulcerative colitis", "التهاب القولون التقرحي", "ulcerative\\s*colitis|القولون\\s*التقرحي"},
            {"ibs", "Irritable bowel syndrome", "القولون العصبي", "irritable\\s*bowel|\\bibs\\b|القولون\\s*العصبي"},
            {"gerd", "GERD (acid reflux)", "ارتجاع المريء", "\\bgerd\\b|reflux|ارتجاع|الارتداد\\s*المريئي"},
            {"celiac", "Celiac disease", "حساسية القمح (السيلياك)", "c(?:o)?eliac|السيلياك|حساسية\\s*(?:ال)?قمح"},
            {"ms", "Multiple sclerosis", "التصلب اللويحي", "multiple\\s*sclerosis|التصلب\\s*(?:اللويحي|المتعدد)"},
            {"parkinson", "Parkinson's disease", "باركنسون", "parkinson|باركنسون|الشلل\\s*الرعاش"},
            {"dementia", "Dementia / Alzheimer's", "الخرف / ألزهايمر", "dementia|alzheimer|الزهايمر|ألزهايمر|الخرف"},
            {"depression", "Depression", "الاكتئاب", "depress(?:ion|ive\\s*disorder)|الاكتئاب|اكتئاب"},
            {"anxiety", "Anxiety disorder", "اضطراب القلق", "anxiety\\s*disorder|generali[sz]ed\\s*anxiety|اضطراب\\s*القلق"},
            {"pcos", "Polycystic ovary syndrome", "تكيس المبايض", "polycystic\\s*ovar\\w*|\\bpcos\\b|تكيس\\s*(?:ال)?مبايض"},
            {"bph", "Enlarged prostate (BPH)", "تضخم البروستاتا", "\\bbph\\b|benign\\s*prostatic|prostatic\\s*hyperplasia|تضخم\\s*(?:ال)?بروستات"},
            {"glaucoma", "Glaucoma", "الزرق (الجلوكوما)", "glaucoma|الجلوكوما|الزرق|المياه\\s*الزرقاء"},
            {"vitd_def", "Vitamin D deficiency", "نقص فيتامين د", "vitamin\\s*d\\s*deficien\\w*|نقص\\s*فيتامين\\s*(?:د|دي)"},
            {"b12_def", "Vitamin B12 deficiency", "نقص فيتامين ب12", "b12\\s*deficien\\w*|نقص\\s*فيتامين\\s*(?:ب|بي)\\s*12"},
    };

    /** Common allergens: English, Arabic, regex. */
    static final String[][] ALLERGENS = {
            {"Penicillin", "البنسلين", "penicillin|البنسلين|بنسلين"},
            {"Amoxicillin", "أموكسيسيلين", "amoxicillin|augmentin|أموكسيسيلين|اموكسيل"},
            {"Cephalosporins", "السيفالوسبورينات", "cephalosporin\\w*|cefalexin|ceftriaxone"},
            {"Sulfa drugs", "أدوية السلفا", "sulfa\\w*|sulphonamide|sulfonamide|سلفا"},
            {"Aspirin", "الأسبرين", "aspirin|الأسبرين|اسبرين"},
            {"NSAIDs (ibuprofen…)", "مسكنات NSAIDs (بروفين…)", "nsaids?|ibuprofen|diclofenac|naproxen|بروفين|ايبوبروفين|فولتارين"},
            {"Codeine / opioids", "الكودايين / الأفيونات", "codeine|morphine|opioid\\w*|tramadol|كودايين|كوديين"},
            {"Iodine / contrast dye", "اليود / الصبغة", "iodine|contrast\\s*(?:dye|media)|اليود|الصبغة"},
            {"Latex", "اللاتكس", "latex|اللاتكس"},
            {"Peanuts / nuts", "الفول السوداني والمكسرات", "peanuts?|tree\\s*nuts?|\\bnuts\\b|المكسرات|الفول\\s*السوداني"},
            {"Eggs", "البيض", "\\beggs?\\b|البيض"},
            {"Milk / lactose", "الحليب / اللاكتوز", "\\bmilk\\b|lactose|dairy|الحليب|اللاكتوز|الألبان"},
            {"Seafood / shellfish", "المأكولات البحرية", "shellfish|seafood|shrimp|المأكولات\\s*البحرية|الروبيان|القريدس"},
            {"Fish", "السمك", "\\bfish\\b|السمك"},
            {"Wheat / gluten", "القمح / الغلوتين", "wheat|gluten|الغلوتين|الجلوتين"},
            {"Pollen", "حبوب اللقاح", "pollen|hay\\s*fever|حبوب\\s*اللقاح"},
            {"Dust mites", "عث الغبار", "dust\\s*mites?|house\\s*dust|عث\\s*الغبار|الغبار"},
            {"Bee / insect stings", "لسع النحل والحشرات", "bee\\s*stings?|insect\\s*stings?|wasp|لسع"},
            {"Pet dander", "وبر الحيوانات", "pet\\s*dander|cat\\s*dander|dog\\s*dander|وبر|القطط"},
    };

    /** Common long-term medicines (generic names) recognised in reports. */
    static final String[] LONG_MEDS = {
            "metformin", "glimepiride", "gliclazide", "sitagliptin", "empagliflozin", "dapagliflozin", "insulin", "liraglutide", "semaglutide",
            "amlodipine", "valsartan", "losartan", "irbesartan", "candesartan", "telmisartan", "lisinopril", "enalapril", "ramipril", "perindopril",
            "bisoprolol", "atenolol", "metoprolol", "carvedilol", "nebivolol", "hydrochlorothiazide", "indapamide", "furosemide", "spironolactone",
            "atorvastatin", "rosuvastatin", "simvastatin", "ezetimibe", "fenofibrate", "aspirin", "clopidogrel", "warfarin", "rivaroxaban", "apixaban",
            "levothyroxine", "thyroxine", "carbimazole", "methimazole", "omeprazole", "esomeprazole", "pantoprazole", "lansoprazole",
            "salbutamol", "budesonide", "fluticasone", "montelukast", "tiotropium", "prednisolone", "prednisone", "methotrexate", "hydroxychloroquine",
            "allopurinol", "febuxostat", "colchicine", "levetiracetam", "valproate", "carbamazepine", "lamotrigine", "sertraline", "escitalopram",
            "fluoxetine", "pregabalin", "gabapentin", "tamsulosin", "finasteride", "alendronate", "folic acid", "ferrous", "vitamin d", "cholecalciferol",
            "cetirizine", "loratadine", "desloratadine", "fexofenadine", "latanoprost", "timolol",
    };

    /** What a scanned report suggests: chronic conditions, allergies and long-term medicines (display names). */
    public static final class Found {
        public final ArrayList<String> chronic = new ArrayList<>(), allergy = new ArrayList<>(), meds = new ArrayList<>();
    }

    public static Found scan(String text) {
        Found f = new Found();
        if (text == null) return f;
        String low = Labs.latinDigits(text).toLowerCase(Locale.US);
        java.util.HashSet<String> keys = new java.util.HashSet<>();
        for (String[] c : CONDITIONS) {
            if (!find(c[3], low)) continue;
            if (c[0].equals("dm") && (keys.contains("dm1") || keys.contains("dm2"))) continue;
            if (c[0].equals("anemia") && keys.contains("ida")) continue;
            if (negated(c[3], low)) continue;
            keys.add(c[0]);
            f.chronic.add(L.en() ? c[1] : c[2]);
        }
        // allergies: only when the text talks about allergy (to avoid "milk" in a diet note)
        Matcher am = Pattern.compile("(?:allerg\\w*|sensitivity|intoleran\\w*|حساسية|تحسس)[^\\n]{0,140}", Pattern.CASE_INSENSITIVE).matcher(low);
        StringBuilder allergyText = new StringBuilder();
        while (am.find()) allergyText.append(am.group()).append('\n');
        String at = allergyText.toString();
        if (!at.matches("(?s).*(?:no\\s*known|nkda|nka\\b|لا\\s*يوجد|لا\\s*توجد).*") || at.length() > 60)
            for (String[] a : ALLERGENS) if (find(a[2], at)) f.allergy.add(L.en() ? a[0] : a[1]);
        for (String m : LONG_MEDS) if (find("\\b" + Pattern.quote(m) + "\\b", low)) {
            String cap = m.substring(0, 1).toUpperCase(Locale.US) + m.substring(1);
            if (!f.meds.contains(cap)) f.meds.add(cap);
        }
        // anything just after "known case of" / "history of" that isn't in the dictionary
        return f;
    }

    private static boolean find(String regex, String text) {
        return Pattern.compile("(?<![a-z])(?:" + regex + ")(?![a-z])", Pattern.CASE_INSENSITIVE).matcher(text).find();
    }

    /** "no diabetes", "denies hypertension", "لا يعاني من السكري". */
    private static boolean negated(String regex, String text) {
        Matcher m = Pattern.compile("(?<![a-z])(?:" + regex + ")(?![a-z])", Pattern.CASE_INSENSITIVE).matcher(text);
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 22), m.start());
            if (!before.matches("(?s).*(?:\\bno\\b|\\bnot\\b|denies|negative\\s*for|without|free\\s*of|لا\\s*يعاني|لا\\s*يوجد|سلبي|ينفي)\\s*(?:\\w+\\s*){0,2}$")) return false;
        }
        return true;
    }

    /** English name for a dictionary condition / allergen written in Arabic (others unchanged). */
    public static boolean isUrticaria(String name) {
        if (name == null) return false;
        for (String[] c : CONDITIONS) if (c[0].equals("urticaria")) return find(c[3], name.toLowerCase(java.util.Locale.ROOT));
        return false;
    }

    public static String toEn(String name) {
        for (String[] c : CONDITIONS) if (c[2].equals(name)) return c[1];
        for (String[] a : ALLERGENS) if (a[1].equals(name)) return a[0];
        return L.toEn(name);
    }

    public static String typeName(int t) {
        return t == CHRONIC ? L.p("الأمراض المزمنة", "Chronic conditions") : t == ALLERGY ? L.p("الحساسية", "Allergies") : L.p("الأدوية الدائمة", "Long-term medicines");
    }

    public static String typeEmoji(int t) { return t == CHRONIC ? "🩺" : t == ALLERGY ? "⚠️" : "💊"; }

    public static ArrayList<Item> parseItems(String json) {
        ArrayList<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.id = o.optLong("id"); it.type = o.optInt("type"); it.name = o.optString("name"); it.since = o.optString("since"); it.notes = o.optString("notes");
                out.add(it);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static String itemsJson(ArrayList<Item> l) {
        JSONArray a = new JSONArray();
        try { for (Item it : l) a.put(new JSONObject().put("id", it.id).put("type", it.type).put("name", it.name).put("since", it.since).put("notes", it.notes)); }
        catch (Exception ignored) { }
        return a.toString();
    }

    // ================================================================ eyeglass prescription
    public static final double NONE = Double.NaN;

    public static final class Rx {
        public long id, date;
        public double odSph = NONE, odCyl = NONE, osSph = NONE, osCyl = NONE, add = NONE, pd = NONE;
        public int odAxis = -1, osAxis = -1;
        public String notes = "", file = "", doctor = "";

        public boolean empty() { return Double.isNaN(odSph) && Double.isNaN(osSph) && Double.isNaN(odCyl) && Double.isNaN(osCyl); }
    }

    /** "-1.25" / "+0.50" / "0.00" (plano). */
    public static String diopter(double v) {
        if (Double.isNaN(v)) return "—";
        if (Math.abs(v) < 0.001) return "0.00";
        return (v > 0 ? "+" : "−") + String.format(Locale.US, "%.2f", Math.abs(v));
    }

    public static String axis(int a) { return a < 0 ? "—" : a + "°"; }

    /** Short type of vision problem from the sphere. */
    public static String sightType(double sph, double cyl) {
        String s = Double.isNaN(sph) || Math.abs(sph) < 0.01 ? "" : sph < 0 ? L.p("قصر نظر", "Short-sighted") : L.p("طول نظر", "Long-sighted");
        if (!Double.isNaN(cyl) && Math.abs(cyl) >= 0.25) s += (s.isEmpty() ? "" : " + ") + L.p("استجماتيزم", "Astigmatism");
        return s.isEmpty() ? L.p("نظر سليم", "Normal") : s;
    }

    private static final Pattern NUMTOK = Pattern.compile("(?<![\\d.])([+\\-−–]?)\\s?(\\d{1,3}(?:[.,]\\d{1,2})?|\\.\\d{2})(?![\\d])|(?<![a-z])(pl(?:ano)?|sph|ds)(?![a-z])", Pattern.CASE_INSENSITIVE);
    private static final Pattern RIGHT = Pattern.compile("(?<![a-z])(?:o\\.?\\s?d\\.?|r(?:ight)?|re|r\\.e\\.?)(?![a-z])|يمين|اليمنى|العين\\s*اليمنى", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEFT = Pattern.compile("(?<![a-z])(?:o\\.?\\s?s\\.?|l(?:eft)?|le|l\\.e\\.?)(?![a-z])|يسار|اليسرى|العين\\s*اليسرى", Pattern.CASE_INSENSITIVE);

    /** Reads a prescription out of OCR / PDF text. Returns null when nothing was found. */
    public static Rx parseRx(String text) {
        if (text == null) return null;
        Rx rx = new Rx();
        String[] lines = Labs.latinDigits(text).replace('\r', '\n').split("\n");
        boolean gotR = false, gotL = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].replace('|', ' ').replace('×', 'x').replaceAll("\\s+", " ").trim();
            if (line.length() < 3) continue;
            String low = line.toLowerCase(Locale.US);
            Matcher rm = RIGHT.matcher(low), lm = LEFT.matcher(low);
            boolean r = rm.find(), l = lm.find();
            if (r && l) { // "R: -1.00 ... L: -1.25" on one line → split
                int cut = Math.max(rm.start(), lm.start());
                String a = low.substring(0, cut), b = low.substring(cut);
                boolean rightFirst = rm.start() < lm.start();
                if (!gotR) gotR = eye(rx, true, rightFirst ? a : b);
                if (!gotL) gotL = eye(rx, false, rightFirst ? b : a);
                continue;
            }
            if (r && !gotR) gotR = eye(rx, true, low.substring(rm.end()));
            else if (l && !gotL) gotL = eye(rx, false, low.substring(lm.end()));
            Matcher add = Pattern.compile("(?<![a-z])(?:add(?:ition)?|near\\s*add|الإضافة)\\s*[:=]?\\s*([+]?\\d(?:[.,]\\d{2})?)", Pattern.CASE_INSENSITIVE).matcher(low);
            if (add.find() && Double.isNaN(rx.add)) { double v = n(add.group(1)); if (v >= 0.5 && v <= 4) rx.add = v; }
            Matcher pd = Pattern.compile("(?<![a-z])(?:p\\.?d\\.?|pupil(?:lary)?\\s*distance|المسافة\\s*بين\\s*الحدقتين)\\s*[:=]?\\s*(\\d{2}(?:[.,]\\d)?)", Pattern.CASE_INSENSITIVE).matcher(low);
            if (pd.find() && Double.isNaN(rx.pd)) { double v = n(pd.group(1)); if (v >= 45 && v <= 80) rx.pd = v; }
        }
        rx.date = Labs.findDate(text);
        return rx.empty() ? null : rx;
    }

    /** Fills one eye from "-1.25 -0.50 x 180" style text. */
    private static boolean eye(Rx rx, boolean right, String s) {
        s = s.replaceAll("(?i)\\b(?:sph|cyl|ax(?:is)?|va|6/\\d+)\\b", " ");
        // axis written as "x 180" / "@180" / "ax 90"
        int axis = -1;
        Matcher ax = Pattern.compile("[x@°]\\s*(\\d{1,3})(?!\\d)").matcher(s);
        if (ax.find()) { int a = Integer.parseInt(ax.group(1)); if (a <= 180) { axis = a; s = s.substring(0, ax.start()) + " " + s.substring(ax.end()); } }
        ArrayList<Double> nums = new ArrayList<>();
        ArrayList<Boolean> decimal = new ArrayList<>();
        Matcher m = NUMTOK.matcher(s);
        while (m.find()) {
            if (m.group(3) != null) { if (m.group(3).startsWith("pl")) { nums.add(0.0); decimal.add(true); } continue; }
            String t = m.group(2);
            double v = n(t);
            boolean neg = m.group(1) != null && !m.group(1).isEmpty() && !m.group(1).equals("+");
            boolean dec = t.contains(".") || t.contains(",") || (m.group(1) != null && !m.group(1).isEmpty());
            nums.add(neg ? -v : v);
            decimal.add(dec);
        }
        double sph = NONE, cyl = NONE;
        int k = 0;
        for (int i = 0; i < nums.size(); i++) {
            double v = nums.get(i);
            if (decimal.get(i) && Math.abs(v) <= 25) {
                if (k == 0) sph = v; else if (k == 1) cyl = v;
                k++;
            } else if (axis < 0 && !decimal.get(i) && v >= 0 && v <= 180 && k >= 1) axis = (int) v;
        }
        if (Double.isNaN(sph)) return false;
        if (right) { rx.odSph = sph; rx.odCyl = cyl; rx.odAxis = axis; }
        else { rx.osSph = sph; rx.osCyl = cyl; rx.osAxis = axis; }
        return true;
    }

    private static double n(String s) { return Double.parseDouble(s.replace(',', '.')); }

    public static ArrayList<Rx> parseRxList(String json) {
        ArrayList<Rx> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Rx r = new Rx();
                r.id = o.optLong("id"); r.date = o.optLong("date");
                r.odSph = d(o, "odSph"); r.odCyl = d(o, "odCyl"); r.odAxis = o.optInt("odAxis", -1);
                r.osSph = d(o, "osSph"); r.osCyl = d(o, "osCyl"); r.osAxis = o.optInt("osAxis", -1);
                r.add = d(o, "add"); r.pd = d(o, "pd");
                r.notes = o.optString("notes"); r.file = o.optString("file"); r.doctor = o.optString("doctor");
                out.add(r);
            }
        } catch (Exception ignored) { }
        java.util.Collections.sort(out, (x, y) -> Long.compare(y.date, x.date));
        return out;
    }

    private static double d(JSONObject o, String k) { return o.has(k) && !o.isNull(k) ? o.optDouble(k, NONE) : NONE; }

    public static String rxJson(ArrayList<Rx> l) {
        JSONArray a = new JSONArray();
        try {
            for (Rx r : l) {
                JSONObject o = new JSONObject().put("id", r.id).put("date", r.date).put("odAxis", r.odAxis).put("osAxis", r.osAxis)
                        .put("notes", r.notes).put("file", r.file).put("doctor", r.doctor);
                put(o, "odSph", r.odSph); put(o, "odCyl", r.odCyl); put(o, "osSph", r.osSph); put(o, "osCyl", r.osCyl); put(o, "add", r.add); put(o, "pd", r.pd);
                a.put(o);
            }
        } catch (Exception ignored) { }
        return a.toString();
    }

    private static void put(JSONObject o, String k, double v) throws Exception { if (!Double.isNaN(v)) o.put(k, v); }
}
