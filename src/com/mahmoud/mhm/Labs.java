package com.mahmoud.mhm;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lab tests: a catalogue of common tests, a parser that turns OCR / PDF text into results
 * (value, unit, reference range, test date, blood group) and trend verdicts.
 * Pure Java so it can be unit-tested on a desktop JVM.
 */
public final class Labs {
    private Labs() {}

    public static final int RANGE = 0, LOWER = 1, HIGHER = 2;   // which direction is "better"

    /** A unit with its usual reference range (female range when it differs). */
    public static final class Unit {
        public final String name; public final double low, high, fLow, fHigh;
        public final String[] tokens;   // how it appears in reports (lower case)
        Unit(String name, double low, double high, double fLow, double fHigh, String... tokens) {
            this.name = name; this.low = low; this.high = high; this.fLow = fLow; this.fHigh = fHigh; this.tokens = tokens;
        }
        public double lo() { return female && !Double.isNaN(fLow) ? fLow : low; }
        public double hi() { return female && !Double.isNaN(fHigh) ? fHigh : high; }
    }

    /** Set from the profile so default ranges follow the user's sex. */
    public static boolean female = false;

    public static final class Test {
        public final String key, code, en, ar, group;
        public final int better;
        public final Pattern alias;
        public final Unit[] units;
        Test(String key, String code, String en, String ar, String group, int better, String aliasRegex, Unit... units) {
            this.key = key; this.code = code; this.en = en; this.ar = ar; this.group = group; this.better = better;
            this.alias = Pattern.compile("(?<![a-z0-9])(?:" + aliasRegex + ")(?![a-z])", Pattern.CASE_INSENSITIVE);
            this.units = units;
        }
        /** Name in the app language. */
        public String name() { return L.en() ? en : ar; }
        /** The other language plus the short code, e.g. "HbA1c • Glycated Hemoglobin" or "HbA1c • السكر التراكمي". */
        public String other() {
            String o = L.en() ? ar : en;
            return code.isEmpty() || o.contains(code) ? o : code + " • " + o;
        }
    }

    private static final double N = Double.NaN;
    private static Unit u(String n, double lo, double hi, String... t) { return new Unit(n, lo, hi, N, N, t); }
    /** Unit with separate female range. */
    private static Unit uf(String n, double lo, double hi, double flo, double fhi, String... t) { return new Unit(n, lo, hi, flo, fhi, t); }

    private static final String[] MGDL = {"mg/dl", "mg %", "mg%"}, MMOL = {"mmol/l", "meq/l"}, UMOL = {"umol/l", "µmol/l", "μmol/l"},
            UL = {"u/l", "iu/l", "units/l"}, NGML = {"ng/ml", "ug/l", "µg/l", "mcg/l"}, PGML = {"pg/ml", "ng/l"}, UGDL = {"ug/dl", "µg/dl", "mcg/dl", "μg/dl"},
            K3 = {"x10^3", "10^3", "10*3", "10³", "k/ul", "k/µl", "x 10", "x10", "/ul", "/µl", "/cmm", "/mm3", "10e3", "giga/l", "10^9", "10*9", "10⁹"},
            PCT = {"%"}, MIU = {"miu/l", "uiu/ml", "µiu/ml", "μiu/ml", "mu/l", "miu/ml", "uu/ml"}, SEC = {"sec", "seconds", " s "};

    // Group labels are Arabic and translated for display. Order matters: more specific names come first
    // (e.g. MCHC before MCH before Hemoglobin, HbA1c before Hb, VLDL/non-HDL before LDL/HDL, CA-125 before Calcium).
    public static final Test[] TESTS = {
            // ---- kidney ----
            new Test("acr", "ACR", "Urine Albumin/Creatinine Ratio (Microalbumin)", "الألبومين الدقيق في البول", "الكلى", LOWER,
                    "albumin\\s*/\\s*creatinine|\\bu?acr\\b|micro\\s*-?\\s*albumin(?:uria)?|\\bmalb\\b|الألبومين\\s*الدقيق|ميكرو\\s*ألبومين",
                    u("mg/g", 0, 30, "mg/g"), u("mg/mmol", 0, 3, "mg/mmol"), u("mg/L", 0, 20, "mg/l")),
            new Test("creatinine", "Cr", "Creatinine", "الكرياتينين", "الكلى", RANGE,
                    "s(?:erum)?\\.?\\s*creatinine|creatinine(?!\\s*(?:clearance|kinase|ratio))|creat\\b|كرياتينين|الكرياتنين",
                    uf("mg/dL", 0.7, 1.3, 0.5, 1.1, MGDL), uf("µmol/L", 62, 115, 44, 97, UMOL)),
            new Test("bun", "BUN", "Blood Urea Nitrogen", "نيتروجين اليوريا", "الكلى", RANGE,
                    "\\bb\\.?u\\.?n\\b(?!.*ratio)|urea\\s*nitrogen",
                    u("mg/dL", 7, 20, MGDL), u("mmol/L", 2.5, 7.1, MMOL)),
            new Test("urea", "Urea", "Urea", "اليوريا", "الكلى", RANGE,
                    "(?:blood|serum|s\\.)?\\s*urea(?!\\s*nitrogen)|يوريا|اليوريا",
                    u("mg/dL", 15, 45, MGDL), u("mmol/L", 2.5, 7.5, MMOL)),
            new Test("uric", "UA", "Uric Acid", "حمض اليوريك (النقرس)", "الكلى", RANGE,
                    "uric\\s*acid|حمض\\s*(?:ال)?يوريك",
                    uf("mg/dL", 3.5, 7.2, 2.6, 6.0, MGDL), uf("µmol/L", 200, 430, 155, 360, UMOL)),
            new Test("egfr", "eGFR", "Estimated GFR", "معدل تصفية الكلى", "الكلى", HIGHER,
                    "e\\s*gfr|estimated\\s*gfr|glomerular\\s*filtration|معدل\\s*(?:ال)?تصفية",
                    u("mL/min/1.73m²", 90, 200, "ml/min")),
            // ---- diabetes ----
            new Test("hba1c", "HbA1c", "Glycated Hemoglobin", "السكر التراكمي", "السكري", LOWER,
                    "hb\\s*a[1il|]\\s*c|\\ba[1il|]c\\b|glycated\\s*ha?emoglobin|glycosylated|\\bghb\\b|(?:ال)?سكر\\s*(?:ال)?تراكمي|الهيموجلوبين\\s*السكري",
                    u("%", 4, 5.6, PCT), u("mmol/mol", 20, 38, "mmol/mol")),
            new Test("pp2", "2h-PP", "2-Hour Post-Prandial Glucose", "سكر بعد الأكل بساعتين", "السكري", RANGE,
                    "(?:2\\s*-?\\s*h(?:ou)?r?s?\\.?\\s*)?post\\s*-?\\s*prandial(?:\\s*(?:blood\\s*)?(?:glucose|sugar))?|\\bpp\\s*b?s\\b|\\bppbs\\b|\\b2\\s*-?\\s*h(?:ou)?r?s?\\s*(?:pp|glucose|sugar)|سكر\\s*بعد\\s*(?:الأكل|الاكل)",
                    u("mg/dL", 70, 140, MGDL), u("mmol/L", 3.9, 7.8, MMOL)),
            new Test("fbs", "FBS", "Fasting Glucose", "سكر صائم", "السكري", RANGE,
                    "fasting\\s*(?:blood\\s*|plasma\\s*)?(?:glucose|sugar)|\\bfbs\\b|\\bfbg\\b|\\bfpg\\b|glucose[,\\s(]*fasting|سكر\\s*(?:ال)?صا[ئي]م",
                    u("mg/dL", 70, 100, MGDL), u("mmol/L", 3.9, 5.6, MMOL)),
            new Test("rbs", "RBS", "Random Glucose", "سكر عشوائي", "السكري", RANGE,
                    "random\\s*(?:blood\\s*)?(?:glucose|sugar)|\\brbs\\b|(?<!average\\s)(?<!mean\\s)(?<!urine\\s)\\bglucose\\b(?![,\\s(]*fasting)|سكر\\s*(?:ال)?عشوائي",
                    u("mg/dL", 70, 140, MGDL), u("mmol/L", 3.9, 7.8, MMOL)),
            new Test("insulin", "Insulin", "Insulin (Fasting)", "الإنسولين", "السكري", RANGE,
                    "insulin(?![-\\s]*like)|إنسولين|انسولين",
                    u("µIU/mL", 2.6, 24.9, MIU), u("pmol/L", 18, 173, "pmol/l")),
            new Test("cpep", "C-Pep", "C-Peptide", "الببتيد سي", "السكري", RANGE,
                    "c\\s*-?\\s*peptide|ببتيد",
                    u("ng/mL", 1.1, 4.4, NGML), u("nmol/L", 0.37, 1.47, "nmol/l")),
            new Test("homa", "HOMA-IR", "Insulin Resistance (HOMA-IR)", "مقاومة الإنسولين", "السكري", LOWER,
                    "homa\\s*-?\\s*(?:ir)?|مقاومة\\s*(?:ال)?[إا]نسولين",
                    u("", N, 2.5)),
            // ---- complete blood count ----
            new Test("mchc", "MCHC", "Mean Corpuscular Hemoglobin Concentration", "تركيز الهيموغلوبين في الكرية", "صورة الدم", RANGE,
                    "\\bmchc\\b|mean\\s*corpuscular\\s*ha?emoglobin\\s*conc\\w*|mean\\s*cell\\s*ha?emoglobin\\s*conc\\w*",
                    u("g/dL", 32, 36, "g/dl", "gm/dl", "%"), u("g/L", 320, 360, "g/l")),
            new Test("mch", "MCH", "Mean Corpuscular Hemoglobin", "متوسط الهيموغلوبين في الكرية", "صورة الدم", RANGE,
                    "\\bmch\\b|mean\\s*corpuscular\\s*ha?emoglobin|mean\\s*cell\\s*ha?emoglobin",
                    u("pg", 27, 33, "pg")),
            new Test("rdw", "RDW", "Red Cell Distribution Width", "تباين حجم الكريات الحمراء", "صورة الدم", RANGE,
                    "\\brdw\\b(?:\\s*-?\\s*(?:cv|sd))?|red\\s*(?:blood\\s*)?cell\\s*distribution",
                    u("%", 11.5, 14.5, PCT), u("fL", 39, 46, "fl")),
            new Test("mcv", "MCV", "Mean Corpuscular Volume", "متوسط حجم الكرية الحمراء", "صورة الدم", RANGE,
                    "\\bmcv\\b|mean\\s*(?:corpuscular|cell)\\s*volume", u("fL", 80, 100, "fl", "µm3", "um3", "cu")),
            new Test("hb", "Hb", "Hemoglobin", "الهيموغلوبين (قوة الدم)", "صورة الدم", RANGE,
                    "ha?emoglobin(?!\\s*a[1il]c)|\\bhgb\\b|\\bhb\\b(?!\\s*a[1il]c)|هيموغلوبين|هيموجلوبين|خضاب",
                    uf("g/dL", 13.5, 17.5, 12, 15.5, "g/dl", "gm/dl", "g %", "gm%", "g%"), uf("g/L", 135, 175, 120, 155, "g/l")),
            new Test("hct", "HCT", "Hematocrit", "الهيماتوكريت", "صورة الدم", RANGE,
                    "ha?ematocrit|\\bhct\\b|\\bpcv\\b|packed\\s*cell\\s*volume|هيماتوكريت",
                    uf("%", 41, 53, 36, 46, PCT), uf("L/L", 0.41, 0.53, 0.36, 0.46, "l/l")),
            new Test("rbc", "RBC", "Red Blood Cells", "كريات الدم الحمراء", "صورة الدم", RANGE,
                    "\\brbcs?\\b(?!\\s*morph)|red\\s*blood\\s*cells?(?:\\s*count)?|red\\s*cell\\s*count|erythrocytes?|كريات\\s*(?:الدم\\s*)?الحمراء|الكريات\\s*الحمر",
                    uf("×10⁶/µL", 4.5, 5.9, 4.0, 5.2, "x10^6", "10^6", "10*6", "10⁶", "mil", "x10^12", "10^12", "10*12", "/ul", "/µl", "x 10", "x10")),
            new Test("wbc", "WBC", "White Blood Cells", "كريات الدم البيضاء", "صورة الدم", RANGE,
                    "\\bwbcs?\\b|white\\s*blood\\s*cells?(?:\\s*count)?|total\\s*leu[ck]ocyte\\s*count|\\btlc\\b|leu[ck]ocytes|كريات\\s*(?:الدم\\s*)?البيضاء|الكريات\\s*البيض",
                    u("×10³/µL", 4, 11, K3)),
            new Test("neut", "NEUT", "Neutrophils", "العدلات", "صورة الدم", RANGE,
                    "neutrophils?|\\bneut?\\b|\\bneu\\s*#?|segmented|polymorphs?|\\bpmn\\b|العدلات|المتعادلة",
                    u("%", 40, 75, PCT), u("×10³/µL", 2, 7.5, K3)),
            new Test("lymph", "LYM", "Lymphocytes", "الخلايا اللمفاوية", "صورة الدم", RANGE,
                    "lymphocytes?|\\blymph?s?\\b|\\blym\\s*#?|اللمفاويات|اللمفاوية",
                    u("%", 20, 45, PCT), u("×10³/µL", 1, 4, K3)),
            new Test("mono", "MONO", "Monocytes", "الخلايا الوحيدة", "صورة الدم", RANGE,
                    "monocytes?|\\bmono\\b|\\bmon\\s*#?|الوحيدات|وحيدة\\s*النواة",
                    u("%", 2, 10, PCT), u("×10³/µL", 0.2, 1, K3)),
            new Test("eos", "EOS", "Eosinophils", "الحمضات (الخلايا الحمضية)", "صورة الدم", RANGE,
                    "eosinophils?|\\beos?\\b|\\beo\\s*#?|الحمضات|اليوزينية",
                    u("%", 1, 6, PCT), u("×10³/µL", 0.02, 0.5, K3)),
            new Test("baso", "BASO", "Basophils", "القعدات (الخلايا القاعدية)", "صورة الدم", RANGE,
                    "basophils?|\\bbaso\\b|\\bbas\\s*#?|القعدات|القاعدية",
                    u("%", 0, 2, PCT), u("×10³/µL", 0, 0.1, K3)),
            new Test("mpv", "MPV", "Mean Platelet Volume", "متوسط حجم الصفائح", "صورة الدم", RANGE,
                    "\\bmpv\\b|mean\\s*platelet\\s*volume", u("fL", 7.5, 11.5, "fl")),
            new Test("plt", "PLT", "Platelets", "الصفائح الدموية", "صورة الدم", RANGE,
                    "platelets?(?:\\s*count)?|\\bplt\\b|thrombocytes?|الصفائح|الصفيحات",
                    u("×10³/µL", 150, 450, K3)),
            new Test("retic", "Retic", "Reticulocytes", "الخلايا الشبكية", "صورة الدم", RANGE,
                    "reticulocytes?(?:\\s*count)?|\\bretic\\b|الشبكية", u("%", 0.5, 2.5, PCT)),
            // ---- iron studies ----
            new Test("ferritin", "Ferritin", "Ferritin (Iron Stores)", "مخزون الحديد (الفيريتين)", "الحديد", RANGE,
                    "(?:serum\\s*|s\\.\\s*)?ferritin|iron\\s*stores?|فيريتين|فيرتين|مخزون\\s*(?:ال)?حديد",
                    uf("ng/mL", 30, 400, 15, 150, NGML), uf("pmol/L", 67, 900, 34, 337, "pmol/l")),
            new Test("tibc", "TIBC", "Total Iron Binding Capacity", "السعة الكلية لربط الحديد", "الحديد", RANGE,
                    "\\btibc\\b|total\\s*iron\\s*binding|السعة\\s*الكلية",
                    u("µg/dL", 250, 450, UGDL), u("µmol/L", 45, 80, UMOL)),
            new Test("uibc", "UIBC", "Unsaturated Iron Binding Capacity", "السعة غير المشبعة لربط الحديد", "الحديد", RANGE,
                    "\\buibc\\b|unsaturated\\s*iron\\s*binding|السعة\\s*غير\\s*المشبعة",
                    u("µg/dL", 110, 370, UGDL), u("µmol/L", 20, 66, UMOL)),
            new Test("tsat", "TSAT", "Transferrin Saturation", "نسبة تشبع الترانسفيرين", "الحديد", RANGE,
                    "transferrin\\s*saturation|\\btsat\\b|\\btfs\\b|iron\\s*saturation|%\\s*saturation|saturation\\s*(?:%|of\\s*transferrin|\\(%\\))|نسبة\\s*(?:ال)?تشبع",
                    u("%", 20, 50, PCT)),
            new Test("transferrin", "TRF", "Transferrin", "الترانسفيرين", "الحديد", RANGE,
                    "transferrin(?!\\s*sat)|ترانسفيرين",
                    u("mg/dL", 200, 360, MGDL), u("g/L", 2.0, 3.6, "g/l")),
            new Test("iron", "Fe", "Serum Iron", "الحديد في الدم", "الحديد", RANGE,
                    "serum\\s*iron|s\\.?\\s*iron\\b|\\biron\\b(?:\\s*\\(fe\\))?(?!\\s*(?:binding|saturation|stores?|sat\\b))|\\bfe\\b|الحديد\\s*في\\s*(?:ال)?دم|حديد\\s*(?:ال)?(?:دم|مصل)",
                    uf("µg/dL", 65, 175, 50, 170, UGDL), uf("µmol/L", 11.6, 31.3, 9, 30.4, UMOL)),
            // ---- vitamins ----
            new Test("vitd", "25(OH)D", "Vitamin D (25-OH)", "فيتامين د", "الفيتامينات", RANGE,
                    "(?:25\\s*[-(]?\\s*oh\\s*\\)?\\s*[-]?\\s*)?vit(?:amin)?\\.?\\s*-?\\s*d(?:\\s?[23](?![\\d.,]))?(?:\\s*,?\\s*total)?(?:\\s*,?\\s*\\(?\\s*25\\s*[-\\s]*(?:oh|hydroxy)\\s*\\)?)?|25\\s*[-\\s]*hydroxy\\s*(?:vit(?:amin)?\\.?\\s*)?d(?:\\s?[23](?![\\d.,]))?|25\\s*\\(?oh\\)?\\s*-?\\s*d(?:\\s?[23](?![\\d.,]))?|cholecalciferol|calcidiol|فيتامين\\s*(?:دي|د)",
                    u("ng/mL", 30, 100, NGML), u("nmol/L", 75, 250, "nmol/l")),
            new Test("b12", "B12", "Vitamin B12", "فيتامين ب12", "الفيتامينات", RANGE,
                    "vit(?:amin)?\\.?\\s*-?\\s*b\\s*-?\\s*[1l]\\s*[2z]|\\bb\\s*-?[1l][2z]\\b|(?:cyano)?cobalamin|holo\\s*-?\\s*tc|فيتامين\\s*(?:ب|بي)\\s*-?\\s*12|ب\\s*12",
                    u("pg/mL", 200, 900, "pg/ml", "ng/l"), u("pmol/L", 148, 664, "pmol/l")),
            new Test("folate", "FA", "Folate (Folic Acid)", "حمض الفوليك", "الفيتامينات", HIGHER,
                    "(?:serum\\s*)?folate|folic\\s*acid|vit(?:amin)?\\.?\\s*b\\s*9|فوليك|الفولات",
                    u("ng/mL", 4, 20, NGML), u("nmol/L", 9, 45, "nmol/l")),
            // ---- thyroid ----
            new Test("tsh", "TSH", "Thyroid Stimulating Hormone", "هرمون الغدة الدرقية المحفّز", "الغدة الدرقية", RANGE,
                    "\\btsh\\b|thyroid\\s*stimulating|thyrotropin|الهرمون\\s*المحفز\\s*للدرقية",
                    u("mIU/L", 0.4, 4.0, MIU)),
            new Test("ft4", "FT4", "Free T4 (Free Thyroxine)", "هرمون الثيروكسين الحر T4", "الغدة الدرقية", RANGE,
                    "free\\s*t\\s*4|\\bft\\s*4\\b|free\\s*thyroxine",
                    u("ng/dL", 0.8, 1.8, "ng/dl"), u("pmol/L", 10, 23, "pmol/l")),
            new Test("ft3", "FT3", "Free T3", "هرمون T3 الحر", "الغدة الدرقية", RANGE,
                    "free\\s*t\\s*3|\\bft\\s*3\\b|free\\s*triiodothyronine",
                    u("pg/mL", 2.3, 4.2, "pg/ml"), u("pmol/L", 3.1, 6.8, "pmol/l")),
            new Test("t4", "T4", "Total T4 (Thyroxine)", "هرمون الثيروكسين الكلي T4", "الغدة الدرقية", RANGE,
                    "total\\s*t\\s*4|\\bt\\s*4\\b|thyroxine",
                    u("µg/dL", 5, 12, UGDL), u("nmol/L", 66, 155, "nmol/l")),
            new Test("t3", "T3", "Total T3", "هرمون T3 الكلي", "الغدة الدرقية", RANGE,
                    "total\\s*t\\s*3|\\bt\\s*3\\b(?!\\s*uptake)|triiodothyronine",
                    u("ng/dL", 80, 200, "ng/dl"), u("nmol/L", 1.2, 3.1, "nmol/l")),
            new Test("antitpo", "Anti-TPO", "Thyroid Peroxidase Antibodies", "أجسام مضادة للغدة الدرقية (TPO)", "الغدة الدرقية", LOWER,
                    "anti\\s*-?\\s*tpo|tpo\\s*-?\\s*ab|thyroid\\s*peroxidase|\\batpo\\b|anti\\s*-?\\s*microsomal",
                    u("IU/mL", N, 34, "iu/ml", "u/ml", "ku/l")),
            new Test("antitg", "Anti-Tg", "Thyroglobulin Antibodies", "أجسام مضادة للثايروغلوبيولين", "الغدة الدرقية", LOWER,
                    "anti\\s*-?\\s*(?:tg|thyroglobulin)|\\btgab\\b|thyroglobulin\\s*anti",
                    u("IU/mL", N, 115, "iu/ml", "u/ml", "ku/l")),
            // ---- lipids ----
            new Test("vldl", "VLDL", "VLDL Cholesterol", "الكوليسترول منخفض الكثافة جداً", "الدهون", LOWER,
                    "\\bvldl\\b(?:[-\\s]*c(?:holesterol)?)?|very\\s*low\\s*density",
                    u("mg/dL", N, 30, MGDL), u("mmol/L", N, 0.77, MMOL)),
            new Test("nonhdl", "Non-HDL", "Non-HDL Cholesterol", "الكوليسترول غير النافع (Non-HDL)", "الدهون", LOWER,
                    "non\\s*-?\\s*hdl(?:[-\\s]*c(?:holesterol)?)?",
                    u("mg/dL", N, 130, MGDL), u("mmol/L", N, 3.4, MMOL)),
            new Test("ldl", "LDL-C", "LDL Cholesterol", "الكوليسترول الضار", "الدهون", LOWER,
                    "\\bldl\\b(?:[-\\s]*c(?:holesterol)?)?(?!.*ratio)|low\\s*density|الكوليسترول\\s*الضار|كوليسترول\\s*ضار",
                    u("mg/dL", N, 100, MGDL), u("mmol/L", N, 2.6, MMOL)),
            new Test("hdl", "HDL-C", "HDL Cholesterol", "الكوليسترول النافع", "الدهون", HIGHER,
                    "\\bhdl\\b(?:[-\\s]*c(?:holesterol)?)?(?!.*ratio)|high\\s*density|الكوليسترول\\s*(?:النافع|الجيد)|كوليسترول\\s*(?:نافع|جيد)",
                    uf("mg/dL", 40, N, 50, N, MGDL), uf("mmol/L", 1.0, N, 1.3, N, MMOL)),
            new Test("tg", "TG", "Triglycerides", "الدهون الثلاثية", "الدهون", LOWER,
                    "triglycerides?|\\btg\\b|\\btrig\\b|الدهون\\s*الثلاثية|ثلاثي\\s*الغليسريد",
                    u("mg/dL", N, 150, MGDL), u("mmol/L", N, 1.7, MMOL)),
            new Test("chol", "TC", "Total Cholesterol", "الكوليسترول الكلي", "الدهون", LOWER,
                    "total\\s*cholesterol|(?:serum\\s*)?cholesterol(?:,?\\s*total)?(?!\\s*(?:hdl|ldl|ratio|/))|\\bchol\\b|\\btc\\b|الكوليسترول\\s*الكلي|كوليسترول",
                    u("mg/dL", N, 200, MGDL), u("mmol/L", N, 5.2, MMOL)),
            new Test("lpa", "Lp(a)", "Lipoprotein (a)", "البروتين الدهني (أ)", "الدهون", LOWER,
                    "lp\\s*\\(\\s*a\\s*\\)|lipoprotein\\s*\\(?\\s*a\\s*\\)?|\\blpa\\b",
                    u("mg/dL", N, 30, MGDL), u("nmol/L", N, 75, "nmol/l")),
            // ---- liver ----
            new Test("alt", "ALT", "ALT (SGPT)", "إنزيم الكبد ALT", "الكبد", RANGE,
                    "\\balt\\b|\\bsgpt\\b|\\bgpt\\b|alanine\\s*(?:amino)?\\s*transferase|alanine\\s*(?:amino)?transaminase",
                    uf("U/L", 7, 55, 7, 45, UL)),
            new Test("ast", "AST", "AST (SGOT)", "إنزيم الكبد AST", "الكبد", RANGE,
                    "\\bast\\b|\\bsgot\\b|\\bgot\\b|aspartate\\s*(?:amino)?\\s*transferase|aspartate\\s*(?:amino)?transaminase",
                    uf("U/L", 8, 48, 8, 40, UL)),
            new Test("ggt", "GGT", "Gamma-Glutamyl Transferase", "إنزيم الكبد GGT", "الكبد", RANGE,
                    "\\bg\\s*-?\\s*gtp?\\b|gamma\\s*-?\\s*g(?:lutamyl)?\\s*-?\\s*t(?:ransferase|ranspeptidase)?|γ\\s*-?\\s*gt",
                    uf("U/L", 8, 61, 5, 36, UL)),
            new Test("alp", "ALP", "Alkaline Phosphatase", "الفوسفاتاز القلوي", "الكبد", RANGE,
                    "\\balp\\b|alk(?:aline)?\\.?\\s*phos(?:phatase)?|phosphatase[,\\s]*alk(?:aline)?|الفوسفاتاز",
                    u("U/L", 40, 129, UL)),
            new Test("ibili", "I.Bil", "Indirect Bilirubin", "البيليروبين غير المباشر", "الكبد", RANGE,
                    "indirect\\s*bilirubin|bilirubin[,\\s-]*\\(?indirect|unconjugated\\s*bilirubin|\\bi\\s*\\.?\\s*bil\\b|بيليروبين\\s*غير\\s*مباشر",
                    u("mg/dL", 0.2, 0.8, MGDL), u("µmol/L", 3.4, 13.7, UMOL)),
            new Test("dbili", "D.Bil", "Direct Bilirubin", "البيليروبين المباشر", "الكبد", RANGE,
                    "direct\\s*bilirubin|bilirubin[,\\s-]*\\(?direct|conjugated\\s*bilirubin|\\bd\\s*\\.?\\s*bil\\b|بيليروبين\\s*مباشر",
                    u("mg/dL", 0, 0.3, MGDL), u("µmol/L", 0, 5.1, UMOL)),
            new Test("bili", "T.Bil", "Total Bilirubin", "البيليروبين الكلي", "الكبد", RANGE,
                    "(?:total\\s*)?bilirubin(?:,?\\s*total)?|\\bt\\s*\\.?\\s*bil\\b|بيليروبين|البيليروبين",
                    u("mg/dL", 0.1, 1.2, MGDL), u("µmol/L", 2, 21, UMOL)),
            new Test("tp", "TP", "Total Protein", "البروتين الكلي", "الكبد", RANGE,
                    "total\\s*proteins?|serum\\s*proteins?|البروتين\\s*الكلي",
                    u("g/dL", 6.0, 8.3, "g/dl", "gm/dl"), u("g/L", 60, 83, "g/l")),
            new Test("albumin", "ALB", "Albumin", "الألبومين", "الكبد", RANGE,
                    "(?:serum\\s*)?albumin(?!\\s*/)|ألبومين|الالبومين",
                    u("g/dL", 3.5, 5.0, "g/dl", "gm/dl"), u("g/L", 35, 50, "g/l")),
            new Test("glob", "GLOB", "Globulin", "الغلوبيولين", "الكبد", RANGE,
                    "globulins?(?!\\s*/)|غلوبيولين|جلوبيولين",
                    u("g/dL", 2.0, 3.5, "g/dl", "gm/dl"), u("g/L", 20, 35, "g/l")),
            new Test("ldh", "LDH", "Lactate Dehydrogenase", "إنزيم LDH", "الكبد", RANGE,
                    "\\bldh\\b|lact(?:ate|ic)\\s*de\\s*-?\\s*hydrogenase",
                    u("U/L", 140, 280, UL)),
            // ---- tumour markers (before calcium: "CA 125") ----
            new Test("cea", "CEA", "Carcinoembryonic Antigen", "المستضد السرطاني المضغي", "دلالات الأورام", LOWER,
                    "\\bcea\\b|carcino\\s*-?\\s*embryonic", u("ng/mL", N, 5, NGML)),
            new Test("ca125", "CA-125", "Cancer Antigen 125", "دلالة الأورام CA-125", "دلالات الأورام", LOWER,
                    "ca\\s*-?\\s*125", u("U/mL", N, 35, "u/ml", "ku/l")),
            new Test("ca199", "CA 19-9", "Cancer Antigen 19-9", "دلالة الأورام CA 19-9", "دلالات الأورام", LOWER,
                    "ca\\s*-?\\s*19\\s*[-.\\s]\\s*9", u("U/mL", N, 37, "u/ml", "ku/l")),
            new Test("ca153", "CA 15-3", "Cancer Antigen 15-3", "دلالة الأورام CA 15-3", "دلالات الأورام", LOWER,
                    "ca\\s*-?\\s*15\\s*[-.\\s]\\s*3", u("U/mL", N, 30, "u/ml", "ku/l")),
            new Test("afp", "AFP", "Alpha-Fetoprotein", "ألفا فيتوبروتين", "دلالات الأورام", LOWER,
                    "\\bafp\\b|alpha\\s*-?\\s*feto\\s*-?\\s*protein", u("ng/mL", N, 10, NGML), u("IU/mL", N, 8, "iu/ml")),
            new Test("fpsa", "fPSA", "Free PSA", "مستضد البروستاتا الحر", "دلالات الأورام", RANGE,
                    "free\\s*psa|\\bf\\s*-?\\s*psa\\b", u("ng/mL", N, N, NGML)),
            new Test("psa", "PSA", "Prostate Specific Antigen", "مستضد البروستاتا PSA", "دلالات الأورام", LOWER,
                    "(?:total\\s*)?\\bpsa\\b|prostate\\s*specific", u("ng/mL", N, 4, NGML)),
            // ---- electrolytes & minerals ----
            new Test("na", "Na", "Sodium", "الصوديوم", "الأملاح والمعادن", RANGE,
                    "sodium|\\bna\\b\\s*\\+?(?=\\s*[:\\-]?\\s*\\d)|صوديوم", u("mmol/L", 135, 145, MMOL)),
            new Test("k", "K", "Potassium", "البوتاسيوم", "الأملاح والمعادن", RANGE,
                    "potassium|\\bk\\b\\s*\\+?(?=\\s*[:\\-]?\\s*\\d)|بوتاسيوم", u("mmol/L", 3.5, 5.1, MMOL)),
            new Test("cl", "Cl", "Chloride", "الكلورايد", "الأملاح والمعادن", RANGE,
                    "chloride|\\bcl\\b\\s*-?(?=\\s*[:\\-]?\\s*\\d)|كلورايد|الكلوريد", u("mmol/L", 98, 107, MMOL)),
            new Test("hco3", "HCO3", "Bicarbonate (CO2)", "البيكربونات", "الأملاح والمعادن", RANGE,
                    "bicarbonate|\\bhco\\s*3\\b|total\\s*co\\s*2|\\bco\\s*2\\b(?!\\s*pressure)|بيكربونات", u("mmol/L", 22, 29, MMOL)),
            new Test("ca", "Ca", "Calcium", "الكالسيوم", "الأملاح والمعادن", RANGE,
                    "(?:total\\s*|serum\\s*)?calcium|\\bca\\b(?=\\s*\\+*\\s*[:\\-]?\\s*\\d)|كالسيوم",
                    u("mg/dL", 8.5, 10.5, MGDL), u("mmol/L", 2.1, 2.6, MMOL)),
            new Test("mg", "Mg", "Magnesium", "المغنيسيوم", "الأملاح والمعادن", RANGE,
                    "magnesium|\\bmg\\b\\s*\\+*(?=\\s*[:\\-]?\\s*\\d)|مغنيسيوم|المغنيزيوم",
                    u("mg/dL", 1.7, 2.2, MGDL), u("mmol/L", 0.7, 1.0, MMOL)),
            new Test("phos", "PO4", "Phosphorus", "الفوسفور", "الأملاح والمعادن", RANGE,
                    "phosph(?:orus|ate)|inorganic\\s*phos\\w*|\\bphos\\b|\\bpo\\s*4\\b|فوسفور",
                    u("mg/dL", 2.5, 4.5, MGDL), u("mmol/L", 0.81, 1.45, MMOL)),
            new Test("zinc", "Zn", "Zinc", "الزنك", "الأملاح والمعادن", RANGE,
                    "zinc|\\bzn\\b|زنك", u("µg/dL", 60, 120, UGDL), u("µmol/L", 9, 18, UMOL)),
            // ---- heart ----
            new Test("trop", "cTn", "Troponin", "التروبونين (إنزيم القلب)", "القلب", LOWER,
                    "troponin(?:\\s*[it])?|\\bhs\\s*-?\\s*c?tn\\s*[it]\\b|\\bc?tn\\s*[it]\\b|تروبونين",
                    u("ng/L", N, 14, "ng/l", "pg/ml"), u("ng/mL", N, 0.04, "ng/ml", "ug/l")),
            new Test("ckmb", "CK-MB", "CK-MB", "إنزيم القلب CK-MB", "القلب", LOWER,
                    "\\bck\\s*-?\\s*mb\\b|cpk\\s*-?\\s*mb", u("U/L", N, 25, UL), u("ng/mL", N, 5, NGML)),
            new Test("ck", "CK", "Creatine Kinase (CPK)", "إنزيم العضلات CK", "القلب", RANGE,
                    "\\bck\\b(?![-\\s]*mb)|\\bcpk\\b(?![-\\s]*mb)|creatine\\s*(?:phospho)?\\s*kinase(?![-\\s]*mb)",
                    uf("U/L", 39, 308, 26, 192, UL)),
            new Test("ntbnp", "NT-proBNP", "NT-proBNP", "هرمون إجهاد القلب NT-proBNP", "القلب", LOWER,
                    "nt\\s*-?\\s*pro\\s*-?\\s*bnp", u("pg/mL", N, 125, "pg/ml", "ng/l")),
            new Test("bnp", "BNP", "B-type Natriuretic Peptide", "هرمون إجهاد القلب BNP", "القلب", LOWER,
                    "\\bbnp\\b|natriuretic", u("pg/mL", N, 100, "pg/ml", "ng/l")),
            new Test("hcy", "Hcy", "Homocysteine", "الهوموسيستين", "القلب", LOWER,
                    "homocyste(?:i)?ne|\\bhcy\\b|هوموسيستين", u("µmol/L", N, 15, UMOL)),
            // ---- hormones ----
            new Test("ftesto", "Free T", "Free Testosterone", "التستوستيرون الحر", "الهرمونات", RANGE,
                    "free\\s*testosterone|testosterone[,\\s(]*free", u("pg/mL", N, N, "pg/ml"), u("pmol/L", N, N, "pmol/l")),
            new Test("testo", "Testo", "Testosterone (Total)", "هرمون التستوستيرون", "الهرمونات", RANGE,
                    "(?:total\\s*)?testosterone(?:[,\\s(]*total)?|تستوستيرون",
                    uf("ng/mL", 2.8, 8.0, 0.06, 0.82, "ng/ml"), uf("ng/dL", 280, 800, 6, 82, "ng/dl"), uf("nmol/L", 9.7, 27.8, 0.2, 2.9, "nmol/l")),
            new Test("e2", "E2", "Estradiol", "هرمون الإستراديول", "الهرمونات", RANGE,
                    "o?estradiol|\\be\\s*2\\b|إستراديول|استراديول", u("pg/mL", N, N, "pg/ml"), u("pmol/L", N, N, "pmol/l")),
            new Test("prl", "PRL", "Prolactin", "هرمون الحليب (البرولاكتين)", "الهرمونات", RANGE,
                    "prolactin|\\bprl\\b|برولاكتين|هرمون\\s*الحليب",
                    uf("ng/mL", 4, 15.2, 4.8, 23.3, NGML), uf("mIU/L", 86, 324, 102, 496, MIU)),
            new Test("fsh", "FSH", "Follicle Stimulating Hormone", "الهرمون المنبه للجريب", "الهرمونات", RANGE,
                    "\\bfsh\\b|follicle\\s*stimulating", u("mIU/mL", N, N, MIU)),
            new Test("lh", "LH", "Luteinizing Hormone", "الهرمون الملوتن", "الهرمونات", RANGE,
                    "\\blh\\b|luteini[sz]ing", u("mIU/mL", N, N, MIU)),
            new Test("prog", "P4", "Progesterone", "هرمون البروجسترون", "الهرمونات", RANGE,
                    "progesterone|بروجسترون|بروجيسترون", u("ng/mL", N, N, NGML), u("nmol/L", N, N, "nmol/l")),
            new Test("hcg", "β-hCG", "Beta hCG", "هرمون الحمل (β-hCG)", "الهرمونات", RANGE,
                    "(?:beta|β|b)\\s*-?\\s*h?\\s*cg|\\bhcg\\b|هرمون\\s*الحمل", u("mIU/mL", N, N, MIU)),
            new Test("amh", "AMH", "Anti-Müllerian Hormone", "هرمون مخزون المبيض AMH", "الهرمونات", RANGE,
                    "\\bamh\\b|anti\\s*-?\\s*m[uü]ll?erian", u("ng/mL", N, N, NGML), u("pmol/L", N, N, "pmol/l")),
            new Test("cortisol", "Cortisol", "Cortisol", "هرمون الكورتيزول", "الهرمونات", RANGE,
                    "cortisol|كورتيزول", u("µg/dL", 6.2, 19.4, UGDL), u("nmol/L", 170, 540, "nmol/l")),
            new Test("pth", "PTH", "Parathyroid Hormone", "هرمون الغدة الجار درقية", "الهرمونات", RANGE,
                    "\\bi?pth\\b|parathyroid\\s*hormone|parathormone|جار\\s*الدرقية|الجار\\s*درقية",
                    u("pg/mL", 15, 65, "pg/ml", "ng/l"), u("pmol/L", 1.6, 6.9, "pmol/l")),
            new Test("dheas", "DHEA-S", "DHEA Sulfate", "هرمون DHEA-S", "الهرمونات", RANGE,
                    "dhea\\s*-?\\s*s(?:o\\s*4|ulph?fate)?\\b", u("µg/dL", N, N, UGDL), u("µmol/L", N, N, UMOL)),
            // ---- inflammation & immunity ----
            new Test("crp", "CRP", "C-Reactive Protein", "بروتين الالتهاب CRP", "الالتهاب والمناعة", LOWER,
                    "\\bc\\s*[-\\s]*reactive\\s*protein|\\bh?s?\\s*-?\\s*crp\\b|بروتين\\s*سي\\s*التفاعلي",
                    u("mg/L", N, 5, "mg/l"), u("mg/dL", N, 0.5, MGDL)),
            new Test("esr", "ESR", "Erythrocyte Sedimentation Rate", "سرعة الترسيب", "الالتهاب والمناعة", LOWER,
                    "\\besr\\b|sedimentation\\s*rate|سرعة\\s*(?:ال)?ترسيب", uf("mm/hr", N, 15, N, 20, "mm/h", "mm/hr", "mm/1st", "mm/ 1")),
            new Test("pct", "PCT", "Procalcitonin", "البروكالسيتونين", "الالتهاب والمناعة", LOWER,
                    "procalcitonin|بروكالسيتونين", u("ng/mL", N, 0.5, NGML)),
            new Test("rf", "RF", "Rheumatoid Factor", "عامل الروماتويد", "الالتهاب والمناعة", LOWER,
                    "rheumatoid\\s*factor|\\bra\\s*factor|\\bra\\s*test|\\brf\\b(?=[\\s:(\\-]*(?:quant\\w*[\\s:)\\-]*)?(?:\\d|<))|عامل\\s*الروماتويد",
                    u("IU/mL", N, 14, "iu/ml", "u/ml")),
            new Test("aso", "ASO", "Anti-Streptolysin O", "أجسام مضادة للستربتوكوكس ASO", "الالتهاب والمناعة", LOWER,
                    "\\baso\\b|\\basot\\b|anti\\s*-?\\s*streptolysin", u("IU/mL", N, 200, "iu/ml", "u/ml", "todd")),
            // ---- coagulation ----
            new Test("pt", "PT", "Prothrombin Time", "زمن البروثرومبين", "تخثر الدم", RANGE,
                    "prothrombin\\s*time|\\bpt\\b(?=\\s*(?:\\(\\s*sec\\w*\\s*\\)|:|-)?\\s*\\d)", u("sec", 11, 13.5, SEC)),
            new Test("inr", "INR", "INR", "سيولة الدم INR", "تخثر الدم", RANGE, "\\binr\\b", u("", 0.8, 1.2)),
            new Test("aptt", "aPTT", "Activated Partial Thromboplastin Time", "زمن الثرومبوبلاستين الجزئي", "تخثر الدم", RANGE,
                    "\\ba?\\s*ptt\\b|partial\\s*thromboplastin|\\bkptt\\b", u("sec", 25, 35, SEC)),
            new Test("ddimer", "D-Dimer", "D-Dimer", "دي دايمر (D-Dimer)", "تخثر الدم", LOWER,
                    "d\\s*-?\\s*dimer|دي\\s*دايمر", u("µg/mL FEU", N, 0.5, "ug/ml", "µg/ml", "mg/l"), u("ng/mL", N, 500, "ng/ml", "ug/l")),
            new Test("fib", "FIB", "Fibrinogen", "الفيبرينوجين", "تخثر الدم", RANGE,
                    "fibrinogen|فيبرينوجين", u("mg/dL", 200, 400, MGDL), u("g/L", 2, 4, "g/l")),
            // ---- pancreas ----
            new Test("amylase", "AMY", "Amylase", "إنزيم الأميليز", "البنكرياس", RANGE,
                    "amylase|أميليز|اميلاز", u("U/L", 28, 100, UL)),
            new Test("lipase", "LPS", "Lipase", "إنزيم الليباز", "البنكرياس", RANGE,
                    "lipase|ليباز", u("U/L", 13, 60, UL)),
    };

    /** Display order of groups. */
    public static final String[] GROUPS = {"السكري", "الدهون", "الكلى", "الكبد", "صورة الدم", "الحديد", "الفيتامينات", "الغدة الدرقية",
            "الأملاح والمعادن", "القلب", "الهرمونات", "الالتهاب والمناعة", "تخثر الدم", "البنكرياس", "دلالات الأورام", "أخرى"};

    public static Test test(String key) {
        for (Test t : TESTS) if (t.key.equals(key)) return t;
        return null;
    }

    // ======================================================== results
    public static final class Result {
        public long id;
        public String key;          // test key, or "custom"
        public String name;         // display name for custom tests
        public double value;
        public String unit = "";
        public double low = Double.NaN, high = Double.NaN;
        public long date;           // when the sample was taken
        public int reportId = -1;
        public boolean include = true;   // review screen checkbox

        /** Name in the app language. */
        public String displayName() {
            Test t = test(key);
            return t != null ? t.name() : name;
        }

        /** Code + name in the other language (empty for custom tests). */
        public String otherName() {
            Test t = test(key);
            return t != null ? t.other() : "";
        }

        public String enName() {
            Test t = test(key);
            return t != null ? t.en + (t.en.contains(t.code) ? "" : " (" + t.code + ")") : name;
        }

        /** -1 low, 0 normal, 1 high, 2 unknown. */
        public int status() {
            if (Double.isNaN(low) && Double.isNaN(high)) return 2;
            Test t = test(key);
            int better = t != null ? t.better : RANGE;
            if (!Double.isNaN(low) && value < low && better != LOWER) return -1;
            if (!Double.isNaN(high) && value > high && better != HIGHER) return 1;
            return 0;
        }
    }

    public static final class Parsed {
        public final ArrayList<Result> results = new ArrayList<>();
        public long date = 0;          // detected sample date (0 = not found)
        public String bloodGroup = ""; // e.g. "O+"
    }

    private static final Pattern NUM = Pattern.compile("(?<![a-z0-9.])([<>≤≥]?)\\s*(\\d{1,5}(?:[.,]\\d{1,3})?)(?![\\d])", Pattern.CASE_INSENSITIVE);
    private static final Pattern RANGE_P = Pattern.compile("(\\d{1,5}(?:[.,]\\d{1,3})?)\\s*(?:-|–|—|to)\\s*(\\d{1,5}(?:[.,]\\d{1,3})?)");
    private static final Pattern LT_P = Pattern.compile("(?:<|less than|up to|≤)\\s*(\\d{1,5}(?:[.,]\\d{1,3})?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GT_P = Pattern.compile("(?:>|more than|greater than|≥)\\s*(\\d{1,5}(?:[.,]\\d{1,3})?)", Pattern.CASE_INSENSITIVE);

    private static final Pattern RATIO = Pattern.compile("(?<![a-z])ratio(?![a-z])|\\s/\\s*hdl|/\\s*hdl\\b|\\ba\\s*/\\s*g\\b");

    private static double num(String s) { return Double.parseDouble(s.replace(',', '.')); }

    /** Parses free text from a lab report. */
    public static Parsed parse(String text) {
        Parsed out = new Parsed();
        if (text == null) return out;
        text = latinDigits(text);
        String[] lines = text.replace('\r', '\n').split("\n");
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int li = 0; li < lines.length; li++) {
            String raw = lines[li].replace('|', ' ').replace('\t', ' ').replaceAll("\\s+", " ").trim();
            if (raw.length() < 3) continue;
            String low = raw.toLowerCase(Locale.US);
            boolean ratio = RATIO.matcher(low).find() && !low.contains("normalized");
            for (Test t : TESTS) {
                if (seen.contains(t.key)) continue;
                if (ratio && !t.key.equals("acr") && !t.key.equals("tsat")) continue;
                Matcher am = t.alias.matcher(low);
                if (!am.find()) continue;
                // the value: first number after the name; if none on this line, try the next line
                String rest = fixDigits(low.substring(am.end()));
                Result r = valueFrom(t, rest);
                if (r == null && li + 1 < lines.length) r = valueFrom(t, fixDigits(lines[li + 1].toLowerCase(Locale.US)));
                if (r == null) continue;
                seen.add(t.key);
                out.results.add(r);
                break;   // one test per line
            }
        }
        out.date = findDate(text);
        out.bloodGroup = findBloodGroup(text);
        return out;
    }

    private static Result valueFrom(Test t, String rest) {
        Matcher nm = NUM.matcher(rest);
        while (nm.find()) {
            double v;
            try { v = num(nm.group(2)); } catch (Exception e) { continue; }
            String after = rest.substring(nm.end());
            // skip things that are clearly not the result: a range start "x - y" right here
            if (after.matches("^\\s*(?:-|–|to)\\s*\\d.*")) continue;
            // "25-OH", "25(OH)", "1st hour", "10^3" are labels, not results
            if (after.matches("^\\s*[-(]?\\s*(?:oh|hydroxy)\\b.*") || after.matches("^(?:st|nd|rd|th)\\b.*") || after.matches("^\\s*[\\^*]\\s*\\d.*")) continue;
            Result r = new Result();
            r.key = t.key;
            r.value = v;
            Unit unit = pickUnit(t, after, v);
            r.unit = unit.name;
            Matcher rm = RANGE_P.matcher(after);
            if (rm.find()) {
                double a = num(rm.group(1)), b = num(rm.group(2));
                if (a < b && plausibleRange(v, a, b)) { r.low = a; r.high = b; }
            }
            if (Double.isNaN(r.low) && Double.isNaN(r.high)) {
                Matcher lt = LT_P.matcher(after);
                Matcher gt = GT_P.matcher(after);
                if (lt.find()) { r.low = Double.NaN; r.high = num(lt.group(1)); }
                else if (gt.find()) { r.low = num(gt.group(1)); r.high = Double.NaN; }
                else { r.low = unit.lo(); r.high = unit.hi(); }
            }
            if (t.better == LOWER && r.low == 0) r.low = Double.NaN;
            return r;
        }
        return null;
    }

    /** Arabic-Indic / Persian digits and decimal separators → Latin. */
    public static String latinDigits(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            if (ch >= '\u0660' && ch <= '\u0669') b.append((char) ('0' + ch - '\u0660'));
            else if (ch >= '\u06F0' && ch <= '\u06F9') b.append((char) ('0' + ch - '\u06F0'));
            else if (ch == '\u066B') b.append('.');
            else if (ch == '\u066C') b.append(',');
            else b.append(ch);
        }
        return b.toString();
    }

    private static boolean plausibleRange(double v, double a, double b) {
        // a reference range should be in the same ballpark as the value (OCR often drops decimal points)
        return v > a / 5 && v < b * 5;
    }

    /** OCR confusions inside number-like words: "a7"→"47", "1O.2"→"10.2", "l.3"→"1.3". */
    static String fixDigits(String s) {
        StringBuilder out = new StringBuilder();
        Matcher m = Pattern.compile("[0-9oOlIi|sSaAbBzZg.,]+").matcher(s);
        int last = 0;
        while (m.find()) {
            String w = m.group();
            out.append(s, last, m.start());
            boolean hasDigit = w.matches(".*\\d.*");
            boolean isolated = (m.start() == 0 || !Character.isLetter(s.charAt(m.start() - 1)))
                    && (m.end() >= s.length() || !Character.isLetter(s.charAt(m.end())));
            if (hasDigit && isolated && w.length() <= 7) {
                StringBuilder f = new StringBuilder();
                for (char ch : w.toCharArray()) {
                    switch (ch) {
                        case 'o': case 'O': f.append('0'); break;
                        case 'l': case 'I': case 'i': case '|': f.append('1'); break;
                        case 's': case 'S': f.append('5'); break;
                        case 'a': case 'A': f.append('4'); break;
                        case 'b': case 'B': f.append('8'); break;
                        case 'z': case 'Z': f.append('2'); break;
                        case 'g': f.append('9'); break;
                        default: f.append(ch);
                    }
                }
                out.append(f);
            } else out.append(w);
            last = m.end();
        }
        out.append(s.substring(last));
        return out.toString();
    }

    private static Unit pickUnit(Test t, String after, double v) {
        String a = after.length() > 30 ? after.substring(0, 30) : after;
        for (Unit u : t.units) for (String tok : u.tokens) if (!tok.isEmpty() && a.contains(tok)) return u;
        // no unit written: choose the unit whose normal range fits the value best
        Unit best = t.units[0];
        double bestScore = Double.MAX_VALUE;
        for (Unit u : t.units) {
            double mid = (u.low + u.high) / 2;
            double score = Math.abs(Math.log((v + 0.01) / (mid + 0.01)));
            if (score < bestScore) { bestScore = score; best = u; }
        }
        return best;
    }

    // ======================================================== date
    private static final String MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec";
    private static final Pattern D_NUM = Pattern.compile("(?<!\\d)(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4}|\\d{2})(?!\\d)");
    private static final Pattern D_ISO = Pattern.compile("(?<!\\d)(\\d{4})[/.\\-](\\d{1,2})[/.\\-](\\d{1,2})(?!\\d)");
    private static final Pattern D_TXT = Pattern.compile("(?<!\\d)(\\d{1,2})[\\s\\-/.]*(" + MONTHS + ")[a-z]*[\\s\\-/.,]*(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern D_TXT2 = Pattern.compile("(" + MONTHS + ")[a-z]*[\\s\\-/.]*(\\d{1,2})(?:st|nd|rd|th)?[\\s,\\-/.]*(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern KEY = Pattern.compile("collect|sample|specimen|drawn|date|received|registered|reported|visit", Pattern.CASE_INSENSITIVE);

    /** The sample date: prefer a date on a line mentioning collection/sample/date; otherwise the earliest plausible date. */
    public static long findDate(String text) {
        if (text == null) return 0;
        long keyed = 0, any = 0;
        Pattern collect = Pattern.compile("collect|sample|specimen|drawn", Pattern.CASE_INSENSITIVE);
        for (String line : text.split("\n")) {
            Matcher cm = collect.matcher(line);
            if (cm.find()) {
                ArrayList<Long> after = datesIn(line.substring(cm.start()));
                if (!after.isEmpty()) return after.get(0);
            }
            ArrayList<Long> ds = datesIn(line);
            if (ds.isEmpty()) continue;
            Collections.sort(ds);
            if (keyed == 0 && KEY.matcher(line).find()) {
                keyed = ds.get(0);
                if (line.toLowerCase(Locale.US).matches(".*(collect|sample|specimen|drawn).*")) return keyed;
            }
            for (long d : ds) if (any == 0 || d < any) any = d;
        }
        return keyed != 0 ? keyed : any;
    }

    static ArrayList<Long> datesIn(String line) {
        ArrayList<Long> out = new ArrayList<>();
        Matcher m = D_ISO.matcher(line);
        while (m.find()) add(out, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        String rest = D_ISO.matcher(line).replaceAll(" ");
        m = D_NUM.matcher(rest);
        while (m.find()) {
            int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2)), y = Integer.parseInt(m.group(3));
            if (y < 100) y += 2000;
            if (a > 12) add(out, y, b, a);            // dd/mm
            else if (b > 12) add(out, y, a, b);       // mm/dd
            else add(out, y, b, a);                   // ambiguous: Jordan uses dd/mm
        }
        m = D_TXT.matcher(line);
        while (m.find()) add(out, Integer.parseInt(m.group(3)), month(m.group(2)), Integer.parseInt(m.group(1)));
        m = D_TXT2.matcher(line);
        while (m.find()) add(out, Integer.parseInt(m.group(3)), month(m.group(1)), Integer.parseInt(m.group(2)));
        return out;
    }

    private static int month(String s) {
        String[] ms = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
        s = s.toLowerCase(Locale.US).substring(0, 3);
        for (int i = 0; i < 12; i++) if (ms[i].equals(s)) return i + 1;
        return 0;
    }

    private static void add(ArrayList<Long> out, int y, int mo, int d) {
        int thisYear = Calendar.getInstance().get(Calendar.YEAR);
        if (y < 1990 || y > thisYear + 1 || mo < 1 || mo > 12 || d < 1 || d > 31) return;
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo - 1, d, 9, 0, 0);
        if (c.getTimeInMillis() > System.currentTimeMillis() + 86_400_000L) return;   // not in the future
        out.add(c.getTimeInMillis());
    }

    // ======================================================== blood group
    private static final Pattern BG = Pattern.compile("(?:blood\\s*group|blood\\s*type|abo(?:\\s*(?:group|grouping|type))?)[^a-z0-9]{0,20}(ab|a|b|o)\\b\\s*(\\+|-|−|pos(?:itive)?|neg(?:ative)?|rh\\s*(?:\\+|-|pos(?:itive)?|neg(?:ative)?))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern RH = Pattern.compile("(?:rh|rhesus)(?:\\s*\\(d\\))?(?:\\s*(?:factor|type|typing))?[^a-z0-9]{0,15}(pos(?:itive)?|neg(?:ative)?|\\+|-)", Pattern.CASE_INSENSITIVE);

    public static String findBloodGroup(String text) {
        if (text == null) return "";
        Matcher m = BG.matcher(text);
        if (!m.find()) return "";
        String g = m.group(1).toUpperCase(Locale.US);
        String rh = m.group(2);
        if (rh == null || rh.isEmpty()) {
            Matcher r = RH.matcher(text);
            if (r.find()) rh = r.group(1);
        }
        if (rh == null) return g;
        rh = rh.toLowerCase(Locale.US).replace("rh", "").trim();
        boolean neg = rh.startsWith("neg") || rh.startsWith("-") || rh.startsWith("−");
        return g + (neg ? "-" : "+");
    }

    public static final String[] BLOOD_GROUPS = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};

    // ======================================================== trends
    /** Distance outside the reference range (0 when inside). */
    static double outside(Result r) {
        if (!Double.isNaN(r.low) && r.value < r.low) return r.low - r.value;
        if (!Double.isNaN(r.high) && r.value > r.high) return r.value - r.high;
        return 0;
    }

    /** 1 better, -1 worse, 0 about the same — comparing `now` with the earlier `prev` (same test). */
    public static int compare(Result now, Result prev) {
        if (prev == null || !sameUnit(now, prev)) return 0;
        Test t = test(now.key);
        int better = t != null ? t.better : RANGE;
        double base = Math.max(Math.abs(prev.value), 1e-6);
        if (Math.abs(now.value - prev.value) / base < 0.03) return 0;       // < 3 % change
        double on = outside(now), op = outside(prev);
        if (better == LOWER) {
            if (on == 0 && op == 0) return now.value < prev.value ? 1 : 0;
            return now.value < prev.value ? 1 : -1;
        }
        if (better == HIGHER) {
            if (on == 0 && op == 0) return now.value > prev.value ? 1 : 0;
            return now.value > prev.value ? 1 : -1;
        }
        if (on == 0 && op == 0) return 0;
        if (on < op) return 1;
        if (on > op) return -1;
        return 0;
    }

    static boolean sameUnit(Result a, Result b) {
        return a.unit == null || b.unit == null || a.unit.isEmpty() || b.unit.isEmpty() || a.unit.equalsIgnoreCase(b.unit);
    }

    public static String statusAr(Result r) {
        int s = r.status();
        return s == -1 ? L.p("منخفض", "Low") : s == 1 ? L.p("مرتفع", "High") : s == 0 ? L.p("طبيعي", "Normal") : "";
    }

    /** Signed % outside the normal range: +23 = 23 % above the upper limit, -15 = 15 % below the lower limit, 0 inside, NaN unknown. */
    public static double pctOutside(Result r) {
        int s = r.status();
        if (s == 1 && r.high > 0) return (r.value - r.high) / r.high * 100;
        if (s == -1 && r.low > 0) return -(r.low - r.value) / r.low * 100;
        if (s == 0) return 0;
        return Double.NaN;
    }

    /** "↑ 23% above normal" / "↓ 15% below normal" / "" when normal or unknown. */
    public static String pctText(Result r) {
        double p = pctOutside(r);
        if (Double.isNaN(p) || p == 0) return "";
        String n = pct(Math.abs(p));
        return p > 0 ? L.p("↑ أعلى من الطبيعي بنسبة " + n, "↑ " + n + " above normal")
                     : L.p("↓ أقل من الطبيعي بنسبة " + n, "↓ " + n + " below normal");
    }

    /** Percentage change between two readings (now vs before). */
    public static double change(Result now, Result prev) {
        if (prev == null || Math.abs(prev.value) < 1e-9) return Double.NaN;
        return (now.value - prev.value) / Math.abs(prev.value) * 100;
    }

    public static String pct(double p) {
        if (p >= 10) return Math.round(p) + "%";
        return String.format(Locale.US, "%.1f", p).replace(".0", "") + "%";
    }

    public static String verdict(int c) {
        return c > 0 ? L.p("تحسّن", "Better") : c < 0 ? L.p("أسوأ", "Worse") : L.p("مستقر", "Stable");
    }

    public static String groupName(String g) { return L.t(g); }

    public static String rangeText(Result r) {
        if (!Double.isNaN(r.low) && !Double.isNaN(r.high)) return fmt(r.low) + " – " + fmt(r.high);
        if (!Double.isNaN(r.high)) return "< " + fmt(r.high);
        if (!Double.isNaN(r.low)) return "> " + fmt(r.low);
        return "";
    }

    public static String fmt(double v) {
        if (Math.abs(v - Math.round(v)) < 1e-9) return String.valueOf(Math.round(v));
        String s = String.format(Locale.US, "%.2f", v);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    /** Words in an OCR'd medicine box that look like a product / generic name (for suggestions). */
    public static ArrayList<String> nameCandidates(String text) {
        ArrayList<String> out = new ArrayList<>();
        if (text == null) return out;
        java.util.HashSet<String> stop = new java.util.HashSet<>(java.util.Arrays.asList(
                "tablets", "tablet", "capsules", "capsule", "film", "coated", "oral", "use", "only", "each", "contains", "store",
                "below", "keep", "reach", "children", "batch", "exp", "mfg", "date", "pharma", "pharmaceutical", "limited",
                "ltd", "made", "jordan", "with", "and", "for", "the", "dose", "dosage", "see", "leaflet", "read", "prescription", "medicine"));
        Matcher m = Pattern.compile("[A-Za-z][A-Za-z\\-]{3,}").matcher(text);
        while (m.find()) {
            String w = m.group();
            if (stop.contains(w.toLowerCase(Locale.US))) continue;
            String cap = w.substring(0, 1).toUpperCase(Locale.US) + w.substring(1).toLowerCase(Locale.US);
            if (!out.contains(cap)) out.add(cap);
            if (out.size() >= 8) break;
        }
        return out;
    }
}
