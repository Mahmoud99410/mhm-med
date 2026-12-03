package com.mahmoud.mhm;

/** Ready-made main vitamins and supplements the user can switch on. Doses are common examples only. */
public final class Vitamins {
    private Vitamins() {}

    public static final class Preset {
        public final String key, name, strength, desc, emoji, unit;
        public final int mode, periodN, periodUnit, hour, color, color2;
        Preset(String key, String name, String strength, String unit, String desc, String emoji,
               int mode, int periodN, int periodUnit, int hour, int color, int color2) {
            this.key = key; this.name = name; this.strength = strength; this.unit = unit; this.desc = desc; this.emoji = emoji;
            this.mode = mode; this.periodN = periodN; this.periodUnit = periodUnit; this.hour = hour; this.color = color; this.color2 = color2;
        }
    }

    private static final int D = Med.MODE_DAILY, P = Med.MODE_PERIODIC, W = Med.UNIT_WEEK, M = Med.UNIT_MONTH, DY = Med.UNIT_DAY;

    public static final Preset[] ALL = {
            new Preset("vit_d", "فيتامين د (D3)", "50,000 وحدة", "كبسولة", "جرعة وقائية كل 3 أسابيع — لصحة العظام والمناعة", "☀️", P, 3, W, 10, 8, -1),
            new Preset("vit_b12", "فيتامين ب12 (B12)", "1000 ميكروغرام", "حبة", "للأعصاب وتكوين الدم والطاقة", "🔴", D, 1, DY, 9, 10, -1),
            new Preset("vit_c", "فيتامين ج (C)", "1000 ملغ", "حبة", "للمناعة وامتصاص الحديد", "🍊", D, 1, DY, 9, 9, -1),
            new Preset("iron", "الحديد", "65 ملغ", "حبة", "لعلاج ووقاية فقر الدم", "🩸", D, 1, DY, 11, 12, -1),
            new Preset("folic", "حمض الفوليك", "400 ميكروغرام", "حبة", "مهم قبل وأثناء الحمل", "🌱", D, 1, DY, 9, 16, -1),
            new Preset("calcium", "الكالسيوم", "600 ملغ", "حبة", "لصحة العظام والأسنان", "🦴", D, 1, DY, 14, 6, -1),
            new Preset("magnesium", "المغنيسيوم", "250 ملغ", "حبة", "للعضلات والنوم — يفضّل مساءً", "🌙", D, 1, DY, 21, 13, -1),
            new Preset("zinc", "الزنك", "25 ملغ", "حبة", "للمناعة والجلد والشعر", "🛡️", D, 1, DY, 13, 18, -1),
            new Preset("omega3", "أوميغا 3", "1000 ملغ", "كبسولة", "لصحة القلب والدماغ", "🐟", D, 1, DY, 14, 3, 8),
            new Preset("vit_e", "فيتامين هـ (E)", "400 وحدة", "كبسولة", "مضاد أكسدة للجلد", "✨", D, 1, DY, 14, 8, 3),
            new Preset("vit_bcomplex", "مجموعة فيتامين ب", "B-Complex", "حبة", "للطاقة والأعصاب", "⚡", D, 1, DY, 9, 4, -1),
            new Preset("multi", "فيتامينات متعددة", "Multivitamin", "حبة", "مكمّل شامل يومي", "🌈", D, 1, DY, 9, 1, 14),
            new Preset("vit_d_daily", "فيتامين د اليومي", "1000 وحدة", "حبة", "بديل يومي لجرعة د الأسبوعية", "🌤️", D, 1, DY, 10, 8, -1),
            new Preset("b12_inj", "حقنة ب12", "1000 ميكروغرام", "حقنة", "حقنة شهرية حسب وصف الطبيب", "💉", P, 1, M, 10, 10, 6),
    };

    public static Preset find(String key) {
        for (Preset p : ALL) if (p.key.equals(key)) return p;
        return null;
    }

    /** Fills a new Med from a preset. */
    public static void apply(Preset p, Med m, int y, int mo, int d) {
        m.kind = Med.KIND_VITAMIN;
        m.preset = p.key;
        m.name = L.t(p.name);
        m.strength = L.t(p.strength);
        m.unit = p.unit;
        m.perDose = 1;
        m.notes = L.t(p.desc);
        m.mode = p.mode;
        m.periodN = p.periodN;
        m.periodUnit = p.periodUnit;
        m.dailyH = p.hour;
        m.dailyM = 0;
        m.anchorY = y; m.anchorMo = mo; m.anchorD = d;
        m.color = p.color;
        m.color2 = p.color2;
        m.perDay = p.mode == Med.MODE_DAILY ? 1 : 0;
    }
}
