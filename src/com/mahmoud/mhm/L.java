package com.mahmoud.mhm;

import java.util.HashMap;

/**
 * App language. Arabic is the source language: UI code calls {@code L.t("نص")} and gets the English
 * text when the app runs in English. Pure Java (the dictionary is loaded by {@link App}).
 * Lookups also work backwards (English → Arabic) so stored data written in either language displays right.
 */
public final class L {
    private L() {}

    public static final int AUTO = 0, AR = 1, EN = 2;
    private static boolean en = false;
    private static final HashMap<String, String> AR_EN = new HashMap<>();
    private static final HashMap<String, String> EN_AR = new HashMap<>();

    public static boolean en() { return en; }
    public static boolean ar() { return !en; }
    public static void setEnglish(boolean e) { en = e; }

    /** Loads "arabic<TAB>english" lines. */
    public static void load(String tsv) {
        AR_EN.clear(); EN_AR.clear();
        for (String line : tsv.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String a = unesc(line.substring(0, tab)), e = unesc(line.substring(tab + 1).replace("\r", ""));
            AR_EN.put(a, e);
            if (!EN_AR.containsKey(e)) EN_AR.put(e, a);
        }
    }

    private static String unesc(String s) { return s.replace("\\n", "\n").replace("\\t", "\t"); }

    public static String t(String s) {
        if (s == null || s.isEmpty()) return s;
        if (en) {
            String r = AR_EN.get(s);
            if (r != null) return r;
            // tolerate surrounding spaces / emoji prefixes that were not part of the key
            String tr = s.trim();
            if (!tr.equals(s)) { r = AR_EN.get(tr); if (r != null) return s.replace(tr, r); }
            return s;
        }
        String r = EN_AR.get(s);
        return r != null ? r : s;
    }

    /** English text for an Arabic label regardless of the app language (for English-only exports). */
    public static String toEn(String s) {
        if (s == null) return "";
        String r = AR_EN.get(s);
        return r != null ? r : s;
    }

    /** Pick by language. */
    public static String p(String ar, String en) { return L.en ? en : ar; }

    /** Translated copy of an array of Arabic labels. */
    public static String[] tr(String[] a) {
        String[] o = new String[a.length];
        for (int i = 0; i < a.length; i++) o[i] = t(a[i]);
        return o;
    }

    public static int size() { return AR_EN.size(); }
}
