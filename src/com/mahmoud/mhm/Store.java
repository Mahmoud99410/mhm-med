package com.mahmoud.mhm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Persistence (JSON in SharedPreferences) + alarm scheduling + Arabic formatting helpers. */
public final class Store {
    public static final String ACTION_DOSE = "com.mahmoud.mhm.DOSE";
    public static final String ACTION_SNOOZE = "com.mahmoud.mhm.SNOOZE";
    public static final String ACTION_APPT = "com.mahmoud.mhm.APPT";
    public static final String ACTION_DAILY = "com.mahmoud.mhm.DAILY";
    public static final String EXTRA_ID = "id", EXTRA_AT = "at";
    public static final int SNOOZE_MINUTES = 5;

    private static final Object LOCK = new Object();
    private static ArrayList<Med> meds;
    private static ArrayList<Appt> appts;

    private Store() {}

    /** Device-protected storage so alarms work right after a reboot, before the first unlock. */
    public static SharedPreferences prefs(Context c) {
        Context dc = c;
        if (Build.VERSION.SDK_INT >= 24) dc = c.createDeviceProtectedStorageContext();
        return dc.getSharedPreferences("mhm", Context.MODE_PRIVATE);
    }

    // =============================== profile ===============================
    public static String name(Context c) { return prefs(c).getString("name", ""); }
    public static int sex(Context c) { return prefs(c).getInt("sex", Health.MALE); }
    public static double height(Context c) { return prefs(c).getFloat("height", 0); }
    public static int birthYear(Context c) { return prefs(c).getInt("birth_year", 0); }
    /** Age in years (0 = not set). */
    public static int age(Context c) { return Health.age(birthYear(c), Calendar.getInstance().get(Calendar.YEAR)); }
    public static boolean onboarded(Context c) { return prefs(c).getBoolean("onboarded", false); }

    /** "يا محمود، " or "" — for personal reminders. */
    public static String callName(Context c) {
        String n = name(c).trim();
        if (n.isEmpty()) return "";
        int sp = n.indexOf(' ');
        return L.t("يا ") + (sp > 0 ? n.substring(0, sp) : n) + L.t("، ");
    }

    public static String firstName(Context c) {
        String n = name(c).trim();
        int sp = n.indexOf(' ');
        return sp > 0 ? n.substring(0, sp) : n;
    }

    // =============================== medicines ===============================
    public static ArrayList<Med> meds(Context c) {
        synchronized (LOCK) {
            if (meds == null) meds = loadMeds(c);
            return new ArrayList<>(meds);
        }
    }

    public static ArrayList<Med> meds(Context c, int kind) {
        ArrayList<Med> out = new ArrayList<>();
        for (Med m : meds(c)) if (m.kind == kind) out.add(m);
        return out;
    }

    public static Med med(Context c, int id) {
        for (Med m : meds(c)) if (m.id == id) return m;
        return null;
    }

    public static Med medByPreset(Context c, String preset) {
        for (Med m : meds(c)) if (preset.equals(m.preset)) return m;
        return null;
    }

    public static Med newMed(Context c, int kind) {
        Med m = new Med();
        SharedPreferences p = prefs(c);
        m.id = p.getInt("next_id", 1);
        p.edit().putInt("next_id", m.id + 1).commit();
        m.kind = kind;
        m.color = (m.id - 1) % PALETTE.length;
        int t = (m.id - 1) % Tones.BUILTIN.length;
        m.tone = "raw:" + Tones.BUILTIN[t];
        m.toneName = Tones.BUILTIN_NAMES[t];
        return m;
    }

    public static void saveMed(Context c, Med m) {
        synchronized (LOCK) {
            if (meds == null) meds = loadMeds(c);
            boolean found = false;
            for (int i = 0; i < meds.size(); i++) if (meds.get(i).id == m.id) { meds.set(i, m); found = true; break; }
            if (!found) meds.add(m);
            persistMeds(c);
        }
        schedule(c, m);
        MedWidget.update(c);
    }

    public static void deleteMed(Context c, int id) {
        Med m = med(c, id);
        if (m != null) { m.stop(); cancel(c, m); Files.delete(c, m.photo); }
        synchronized (LOCK) {
            for (int i = 0; i < meds.size(); i++) if (meds.get(i).id == id) { meds.remove(i); break; }
            persistMeds(c);
        }
    }

    public static void reload(Context c) {
        synchronized (LOCK) { meds = loadMeds(c); appts = loadAppts(c); }
    }

    // =============================== appointments ===============================
    public static ArrayList<Appt> appts(Context c) {
        synchronized (LOCK) {
            if (appts == null) appts = loadAppts(c);
            return new ArrayList<>(appts);
        }
    }

    public static Appt appt(Context c, int id) {
        for (Appt a : appts(c)) if (a.id == id) return a;
        return null;
    }

    public static Appt newAppt(Context c) {
        Appt a = new Appt();
        SharedPreferences p = prefs(c);
        a.id = p.getInt("next_appt_id", 1);
        p.edit().putInt("next_appt_id", a.id + 1).commit();
        a.createdAt = System.currentTimeMillis();
        return a;
    }

    public static void saveAppt(Context c, Appt a) {
        synchronized (LOCK) {
            if (appts == null) appts = loadAppts(c);
            boolean found = false;
            for (int i = 0; i < appts.size(); i++) if (appts.get(i).id == a.id) { appts.set(i, a); found = true; break; }
            if (!found) appts.add(a);
            persistAppts(c);
        }
        scheduleAppt(c, a);
    }

    public static void deleteAppt(Context c, int id) {
        Appt a = appt(c, id);
        if (a != null) {
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pendingAppt(c, id, 0));
            Files.delete(c, a.photo);
        }
        synchronized (LOCK) {
            for (int i = 0; i < appts.size(); i++) if (appts.get(i).id == id) { appts.remove(i); break; }
            persistAppts(c);
        }
    }

    // =============================== vitals ===============================
    public static ArrayList<Health.Weight> weights(Context c) {
        ArrayList<Health.Weight> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("weights", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONArray e = a.getJSONArray(i); out.add(new Health.Weight(e.getLong(0), e.getDouble(1))); }
        } catch (Exception ignored) { }
        Health.sortWeights(out);
        return out;
    }

    public static void saveWeights(Context c, ArrayList<Health.Weight> l) {
        JSONArray a = new JSONArray();
        try { for (Health.Weight w : l) a.put(new JSONArray().put(w.t).put(w.kg)); } catch (Exception ignored) { }
        prefs(c).edit().putString("weights", a.toString()).commit();
    }

    public static ArrayList<Health.Bp> bps(Context c) {
        ArrayList<Health.Bp> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("bp", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONArray e = a.getJSONArray(i);
                out.add(new Health.Bp(e.getLong(0), e.getInt(1), e.getInt(2), e.optInt(3), e.optInt(4)));
            }
        } catch (Exception ignored) { }
        Health.sortBp(out);
        return out;
    }

    public static void saveBps(Context c, ArrayList<Health.Bp> l) {
        JSONArray a = new JSONArray();
        try { for (Health.Bp b : l) a.put(new JSONArray().put(b.t).put(b.sys).put(b.dia).put(b.pulse).put(b.spo2)); } catch (Exception ignored) { }
        prefs(c).edit().putString("bp", a.toString()).commit();
        MedWidget.update(c);
    }

    public static ArrayList<Health.Vital> vitals(Context c) {
        ArrayList<Health.Vital> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("vitals", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONArray e = a.getJSONArray(i);
                out.add(new Health.Vital(e.getLong(0), e.optInt(1), e.optInt(2), e.optDouble(3, 0)));
            }
        } catch (Exception ignored) { }
        Health.sortVitals(out);
        return out;
    }

    public static void saveVitals(Context c, ArrayList<Health.Vital> l) {
        JSONArray a = new JSONArray();
        try { for (Health.Vital v : l) a.put(new JSONArray().put(v.t).put(v.pulse).put(v.spo2).put(v.temp)); } catch (Exception ignored) { }
        prefs(c).edit().putString("vitals", a.toString()).commit();
    }

    /** Latest pulse / SpO2 from either the BP log or the quick vitals log: {value, time}. */
    public static long[] latestPulse(Context c) { return latestOf(c, true); }
    public static long[] latestSpo2(Context c) { return latestOf(c, false); }

    private static long[] latestOf(Context c, boolean pulse) {
        long v = 0, t = 0;
        for (Health.Bp b : bps(c)) { int x = pulse ? b.pulse : b.spo2; if (x > 0) { v = x; t = b.t; break; } }
        for (Health.Vital q : vitals(c)) { int x = pulse ? q.pulse : q.spo2; if (x > 0) { if (q.t > t) { v = x; t = q.t; } break; } }
        return new long[]{v, t};
    }

    /** Latest temperature reading or null. */
    public static Health.Vital latestTemp(Context c) {
        for (Health.Vital q : vitals(c)) if (q.temp > 0) return q;
        return null;
    }

    // =============================== v9: diary, family, emergency, water, steps ===============================
    public static ArrayList<Care.Day> diary(Context c) { return Care.parseDays(prefs(c).getString("uas", "[]")); }
    public static void saveDiary(Context c, ArrayList<Care.Day> l) { prefs(c).edit().putString("uas", Care.daysJson(l)).commit(); }

    /** Family members: name + caregiver phone + notify on missed dose. */
    public static final class Person { public String name = "", phone = ""; public boolean notify; }

    public static ArrayList<Person> family(Context c) {
        ArrayList<Person> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("family", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Person p = new Person();
                p.name = o.optString("name"); p.phone = o.optString("phone"); p.notify = o.optBoolean("notify");
                out.add(p);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static void saveFamily(Context c, ArrayList<Person> l) {
        JSONArray a = new JSONArray();
        try { for (Person p : l) a.put(new JSONObject().put("name", p.name).put("phone", p.phone).put("notify", p.notify)); } catch (Exception ignored) { }
        prefs(c).edit().putString("family", a.toString()).commit();
    }

    public static Person person(Context c, String name) { for (Person p : family(c)) if (p.name.equals(name)) return p; return null; }

    public static int waterGoal(Context c) { return prefs(c).getInt("water_goal", 8); }
    public static int water(Context c, long day) { return prefs(c).getInt("water_" + Care.ymd(day), 0); }
    public static void addWater(Context c, int delta) {
        long now = System.currentTimeMillis();
        prefs(c).edit().putInt("water_" + Care.ymd(now), Math.max(0, water(c, now) + delta)).commit();
    }

    // =============================== medical profile: conditions & glasses ===============================
    public static ArrayList<Profile.Item> conditions(Context c) { return Profile.parseItems(prefs(c).getString("conditions", "[]")); }
    public static void saveConditions(Context c, ArrayList<Profile.Item> l) { prefs(c).edit().putString("conditions", Profile.itemsJson(l)).commit(); }
    public static ArrayList<Profile.Rx> glasses(Context c) { return Profile.parseRxList(prefs(c).getString("glasses", "[]")); }
    public static void saveGlasses(Context c, ArrayList<Profile.Rx> l) { prefs(c).edit().putString("glasses", Profile.rxJson(l)).commit(); }

    /** Auto-delete readings older than the retention setting (0 = keep forever). */
    public static void applyRetention(Context c) {
        int days = prefs(c).getInt("vitals_keep_days", 0);
        if (days <= 0) return;
        long now = System.currentTimeMillis();
        ArrayList<Health.Bp> b = bps(c);
        if (Health.removeBpOlderThan(b, days, now) > 0) saveBps(c, b);
        ArrayList<Health.Weight> w = weights(c);
        if (Health.removeWeightsOlderThan(w, days, now) > 0) saveWeights(c, w);
        ArrayList<Health.Vital> q = vitals(c);
        if (Health.removeVitalsOlderThan(q, days, now) > 0) saveVitals(c, q);
    }

    // =============================== medical info & labs ===============================
    public static String bloodGroup(Context c) { return prefs(c).getString("blood_group", ""); }
    public static void setBloodGroup(Context c, String g) { prefs(c).edit().putString("blood_group", g).commit(); }
    public static String profilePhoto(Context c) { return prefs(c).getString("profile_photo", ""); }

    public static void setProfilePhoto(Context c, String f) {
        String old = profilePhoto(c);
        if (!old.isEmpty() && !old.equals(f)) Files.delete(c, old);
        prefs(c).edit().putString("profile_photo", f).commit();
    }

    public static ArrayList<Labs.Result> labs(Context c) {
        ArrayList<Labs.Result> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("labs", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Labs.Result r = new Labs.Result();
                r.id = o.optLong("id");
                r.key = o.optString("key", "custom");
                r.name = o.optString("name", "");
                r.value = o.optDouble("v", 0);
                r.unit = o.optString("u", "");
                r.low = o.has("lo") ? o.getDouble("lo") : Double.NaN;
                r.high = o.has("hi") ? o.getDouble("hi") : Double.NaN;
                r.date = o.optLong("d");
                r.reportId = o.optInt("rep", -1);
                out.add(r);
            }
        } catch (Exception ignored) { }
        java.util.Collections.sort(out, (x, y) -> Long.compare(y.date, x.date));
        return out;
    }

    public static void saveLabs(Context c, ArrayList<Labs.Result> l) {
        JSONArray a = new JSONArray();
        try {
            for (Labs.Result r : l) {
                JSONObject o = new JSONObject().put("id", r.id).put("key", r.key).put("name", r.name == null ? "" : r.name)
                        .put("v", r.value).put("u", r.unit).put("d", r.date).put("rep", r.reportId);
                if (!Double.isNaN(r.low)) o.put("lo", r.low);
                if (!Double.isNaN(r.high)) o.put("hi", r.high);
                a.put(o);
            }
        } catch (Exception ignored) { }
        prefs(c).edit().putString("labs", a.toString()).commit();
    }

    /** Adds results, replacing an earlier entry for the same test on the same day. */
    public static void addLabs(Context c, ArrayList<Labs.Result> add) {
        ArrayList<Labs.Result> all = labs(c);
        long seq = System.currentTimeMillis();
        for (Labs.Result r : add) {
            long day = Med.dayStart(r.date);
            for (int i = all.size() - 1; i >= 0; i--) {
                Labs.Result o = all.get(i);
                if (o.key.equals(r.key) && ("custom".equals(r.key) ? o.name.equals(r.name) : true) && Med.dayStart(o.date) == day) all.remove(i);
            }
            r.id = seq++;
            all.add(r);
        }
        saveLabs(c, all);
    }

    // =============================== alarms ===============================
    public static void rescheduleAll(Context c) {
        for (Med m : meds(c)) schedule(c, m);
        for (Appt a : appts(c)) scheduleAppt(c, a);
        scheduleDaily(c);
    }

    public static void schedule(Context c, Med m) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pending(c, ACTION_DOSE, m.id, 0));
        am.cancel(pending(c, ACTION_SNOOZE, m.id, 0));
        if (!m.active) return;
        if (m.nextAt > 0) setExact(c, am, m.nextAt, pending(c, ACTION_DOSE, m.id, m.nextAt));
        if (m.snoozeAt > System.currentTimeMillis()) setExact(c, am, m.snoozeAt, pending(c, ACTION_SNOOZE, m.id, m.snoozeAt));
    }

    static void cancel(Context c, Med m) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pending(c, ACTION_DOSE, m.id, 0));
        am.cancel(pending(c, ACTION_SNOOZE, m.id, 0));
    }

    public static void snooze(Context c, Med m) {
        m.snoozeAt = System.currentTimeMillis() + SNOOZE_MINUTES * Med.MIN;
        saveMed(c, m);
    }

    public static void scheduleAppt(Context c, Appt a) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pendingAppt(c, a.id, 0));
        if (a.nextAt > 0) setExact(c, am, a.nextAt, pendingAppt(c, a.id, a.nextAt));
    }

    /** One daily check (stock alerts, log retention) at the chosen hour. */
    public static void scheduleDaily(Context c) {
        int h = prefs(c).getInt("stock_hour", 10);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, h);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_MONTH, 1);
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_DAILY);
        PendingIntent pi = PendingIntent.getBroadcast(c, 900000, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pi);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
    }

    private static void setExact(Context c, AlarmManager am, long at, PendingIntent pi) {
        boolean exactOk = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        try {
            if (exactOk) {
                Intent show = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                PendingIntent showPi = PendingIntent.getActivity(c, 7, show, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPi), pi);
                return;
            }
        } catch (SecurityException ignored) { }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    private static PendingIntent pending(Context c, String action, int id, long at) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action).putExtra(EXTRA_ID, id).putExtra(EXTRA_AT, at);
        int rc = 1000 + id * 2 + (ACTION_SNOOZE.equals(action) ? 1 : 0);
        return PendingIntent.getBroadcast(c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent pendingAppt(Context c, int id, long at) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_APPT).putExtra(EXTRA_ID, id).putExtra(EXTRA_AT, at);
        return PendingIntent.getBroadcast(c, 500000 + id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // =============================== JSON ===============================
    static ArrayList<Med> loadMeds(Context c) {
        ArrayList<Med> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("meds", "[]"));
            for (int i = 0; i < arr.length(); i++) out.add(medFromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) { }
        return out;
    }

    private static void persistMeds(Context c) {
        JSONArray arr = new JSONArray();
        try { for (Med m : meds) arr.put(medToJson(m)); } catch (Exception ignored) { }
        prefs(c).edit().putString("meds", arr.toString()).commit();
    }

    static JSONObject medToJson(Med m) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", m.id).put("kind", m.kind).put("preset", m.preset).put("name", m.name).put("strength", m.strength)
                .put("unit", m.unit).put("generic", m.generic).put("photo", m.photo).put("person", m.person)
                .put("rfOn", m.refillOn).put("rfY", m.refillY).put("rfM", m.refillMo).put("rfD", m.refillD)
                .put("rfEvery", m.refillEvery).put("rfBefore", m.refillBefore).put("rfAlerted", m.refillAlertedDay).put("perDose", m.perDose).put("notes", m.notes).put("color", m.color).put("color2", m.color2)
                .put("mode", m.mode).put("interval", m.interval).put("count", m.count).put("dh", m.dailyH).put("dm", m.dailyM)
                .put("pN", m.periodN).put("pU", m.periodUnit).put("aY", m.anchorY).put("aM", m.anchorMo).put("aD", m.anchorD)
                .put("rest", m.restMask).put("sound", m.sound).put("vib", m.vibrate).put("resync", m.resync)
                .put("tone", m.tone).put("toneName", m.toneName)
                .put("stockOn", m.stockOn).put("stockQty", m.stockQty).put("stockAt", m.stockAt).put("refillQty", m.refillQty)
                .put("perDay", m.perDay).put("alertDays", m.alertDays).put("stockAlerted", m.stockAlertedDay)
                .put("active", m.active).put("cycleStart", m.cycleStart).put("nextK", m.nextK)
                .put("nextAt", m.nextAt).put("lastDoseAt", m.lastDoseAt).put("snoozeAt", m.snoozeAt);
        JSONArray log = new JSONArray();
        for (Med.Entry e : m.log) log.put(new JSONArray().put(e.k).put(e.t).put(e.a).put(e.s));
        o.put("log", log);
        o.put("stockManual", m.stockManual);
        JSONArray in = new JSONArray();
        for (long[] e : m.intakes) in.put(new JSONArray().put(e[0]).put(e[1]));
        o.put("intakes", in);
        o.put("stockTimes", m.stockTimes);
        o.put("stockSkip", m.stockSkip);
        o.put("pauseOut", m.pauseWhenOut).put("stockAlertMax", m.stockAlertMax).put("stockAlertCount", m.stockAlertCount);
        o.put("sv", 12);
        return o;
    }

    static Med medFromJson(JSONObject o) throws Exception {
        Med m = new Med();
        m.id = o.getInt("id");
        m.kind = o.optInt("kind", Med.KIND_MED);
        m.preset = o.optString("preset", "");
        m.name = o.optString("name", "");
        m.strength = o.optString("strength", "");
        m.unit = o.optString("unit", "حبة");
        m.generic = o.optString("generic", "");
        m.person = o.optString("person", "");
        m.photo = o.optString("photo", "");
        m.refillOn = o.optBoolean("rfOn", false);
        m.refillY = o.optInt("rfY", 0); m.refillMo = o.optInt("rfM", 0); m.refillD = o.optInt("rfD", 0);
        m.refillEvery = o.optInt("rfEvery", 1); m.refillBefore = o.optInt("rfBefore", 3); m.refillAlertedDay = o.optLong("rfAlerted", 0);
        m.perDose = o.optDouble("perDose", 1);
        m.notes = o.optString("notes", "");
        m.color = o.optInt("color", 0);
        m.color2 = o.optInt("color2", -1);
        m.mode = o.optInt("mode", Med.MODE_INTERVAL);
        m.interval = o.optInt("interval", 120);
        m.count = o.optInt("count", 6);
        m.dailyH = o.optInt("dh", 9);
        m.dailyM = o.optInt("dm", 0);
        m.periodN = o.optInt("pN", 1);
        m.periodUnit = o.optInt("pU", Med.UNIT_WEEK);
        m.anchorY = o.optInt("aY", 0); m.anchorMo = o.optInt("aM", 0); m.anchorD = o.optInt("aD", 0);
        m.restMask = o.optInt("rest", 0);
        m.sound = o.optBoolean("sound", true);
        m.vibrate = o.optBoolean("vib", true);
        m.resync = o.optBoolean("resync", true);
        m.tone = o.optString("tone", "");
        m.toneName = o.optString("toneName", "");
        m.stockOn = o.optBoolean("stockOn", false);
        m.stockQty = o.optDouble("stockQty", 0);
        m.stockAt = o.optLong("stockAt", 0);
        m.refillQty = o.optDouble("refillQty", 30);
        m.perDay = o.optDouble("perDay", 1);
        m.alertDays = o.optInt("alertDays", 4);
        m.stockAlertedDay = o.optLong("stockAlerted", 0);
        m.stockManual = o.optBoolean("stockManual", false);
        JSONArray in = o.optJSONArray("intakes");
        if (in != null) for (int q = 0; q < in.length(); q++) {
            JSONArray e = in.optJSONArray(q);
            if (e != null) m.intakes.add(new long[]{e.optLong(0), e.optLong(1)});
        }
        m.stockTimes = o.optString("stockTimes", "");
        m.stockSkip = o.optInt("stockSkip", 0);
        m.pauseWhenOut = o.optBoolean("pauseOut", true);
        m.stockAlertMax = o.optInt("stockAlertMax", -1);
        m.stockAlertCount = o.optInt("stockAlertCount", 0);
        if (o.optInt("sv", 0) < 12) m.migrateStock(System.currentTimeMillis());
        m.active = o.optBoolean("active", false);
        m.cycleStart = o.optLong("cycleStart", 0);
        m.nextK = o.optInt("nextK", 0);
        m.nextAt = o.optLong("nextAt", 0);
        m.lastDoseAt = o.optLong("lastDoseAt", 0);
        m.snoozeAt = o.optLong("snoozeAt", 0);
        JSONArray log = o.optJSONArray("log");
        if (log != null) for (int i = 0; i < log.length(); i++) {
            JSONArray e = log.getJSONArray(i);
            m.log.add(new Med.Entry(e.getInt(0), e.getLong(1), e.getLong(2), e.getInt(3)));
        }
        return m;
    }

    static ArrayList<Appt> loadAppts(Context c) {
        ArrayList<Appt> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("appts", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Appt a = new Appt();
                a.id = o.getInt("id");
                a.clinic = o.optString("clinic", ""); a.place = o.optString("place", ""); a.notes = o.optString("notes", "");
                a.y = o.optInt("y"); a.mo = o.optInt("mo"); a.d = o.optInt("d"); a.h = o.optInt("h", 9); a.mi = o.optInt("mi", 0);
                a.daysBefore = o.optInt("daysBefore", 3); a.remH = o.optInt("remH", 10); a.remM = o.optInt("remM", 0);
                a.morningOn = o.optBoolean("morningOn", true); a.morningH = o.optInt("morningH", 7); a.morningM = o.optInt("morningM", 0);
                a.tone = o.optString("tone", a.tone); a.toneName = o.optString("toneName", a.toneName);
                a.photo = o.optString("photo", ""); a.nextAt = o.optLong("nextAt", 0); a.createdAt = o.optLong("createdAt", 0);
                a.doctor = o.optString("doctor", ""); a.patient = o.optString("patient", "");
                a.py = o.optInt("py", -1); a.pmo = o.optInt("pmo", 0); a.pd = o.optInt("pd", 0);
                a.questions = o.optString("q", ""); a.labsBefore = o.optBoolean("labs", false); a.labsNote = o.optString("labsNote", "");
                out.add(a);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static void persistAppts(Context c) {
        JSONArray arr = new JSONArray();
        try {
            for (Appt a : appts) arr.put(new JSONObject().put("id", a.id).put("clinic", a.clinic).put("place", a.place).put("notes", a.notes)
                    .put("doctor", a.doctor).put("patient", a.patient).put("py", a.py).put("pmo", a.pmo).put("pd", a.pd)
                    .put("q", a.questions).put("labs", a.labsBefore).put("labsNote", a.labsNote)
                    .put("y", a.y).put("mo", a.mo).put("d", a.d).put("h", a.h).put("mi", a.mi)
                    .put("daysBefore", a.daysBefore).put("remH", a.remH).put("remM", a.remM)
                    .put("morningOn", a.morningOn).put("morningH", a.morningH).put("morningM", a.morningM)
                    .put("tone", a.tone).put("toneName", a.toneName).put("photo", a.photo)
                    .put("nextAt", a.nextAt).put("createdAt", a.createdAt));
        } catch (Exception ignored) { }
        prefs(c).edit().putString("appts", arr.toString()).commit();
    }

    // =============================== pill colours ===============================
    public static final int[][] PALETTE = {
            {0xFF14857F, 0xFF0B4F5C}, {0xFFF2496B, 0xFF8E1F3A}, {0xFF5B6CF0, 0xFF27318A}, {0xFFF29A1F, 0xFF8A4B07},
            {0xFF8E54E9, 0xFF45207E}, {0xFF2E9B4E, 0xFF14532A}, {0xFFF7F6F1, 0xFF8F8D86}, {0xFFEBD9B4, 0xFF8C7550},
            {0xFFF7D23E, 0xFF8F7300}, {0xFFF57C22, 0xFF8A3A00}, {0xFFD92D2D, 0xFF7A1010}, {0xFFF59AC0, 0xFF9C3A66},
            {0xFF8E2342, 0xFF4A0F20}, {0xFFC3A6F0, 0xFF6A4C9C}, {0xFF7CC4F2, 0xFF25628C}, {0xFF1E5BD8, 0xFF0E2C70},
            {0xFF9BCB3C, 0xFF4F6E12}, {0xFF8B5A3C, 0xFF4A2C1A}, {0xFF9AA3A8, 0xFF4B5357}, {0xFF2B2B2E, 0xFF000000},
    };
    public static final String[] COLOR_NAMES = {
            "فيروزي", "وردي غامق", "نيلي", "كهرماني", "بنفسجي", "أخضر", "أبيض", "بيج", "أصفر", "برتقالي",
            "أحمر", "زهري", "خمري", "ليلكي", "سماوي", "أزرق", "أخضر فاتح", "بني", "رمادي", "أسود"};

    public static int[] pal(int idx) { return PALETTE[Math.max(0, idx) % PALETTE.length]; }

    public static boolean isLight(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return (0.299 * r + 0.587 * g + 0.114 * b) > 170;
    }

    /** Readable accent for a pill colour (light colours use their dark shade). */
    public static int ui(int idx) { int[] p = pal(idx); return isLight(p[0]) ? p[1] : p[0]; }

    public static int uiDark(int idx) {
        int[] p = pal(idx);
        return isLight(p[0]) ? Pal.darker(p[1], 0.4f) : p[1];
    }

    // =============================== formatting ===============================
    private static final Locale AR = Locale.forLanguageTag("ar-u-nu-latn");
    private static Locale loc() { return L.en() ? Locale.US : AR; }

    //<ar>
    public static String clock(long t) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(t);
        boolean am = cal.get(Calendar.AM_PM) == Calendar.AM;
        return new SimpleDateFormat("h:mm", Locale.US).format(new Date(t)) + (L.en() ? (am ? " AM" : " PM") : (am ? " ص" : " م"));
    }

    public static String clockHM(int h, int m) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, h);
        cal.set(Calendar.MINUTE, m);
        return clock(cal.getTimeInMillis());
    }

    public static String dateShort(long t) { return new SimpleDateFormat(L.en() ? "EEE d/M" : "EEEE d/M", loc()).format(new Date(t)); }
    public static String dateLong(long t) { return new SimpleDateFormat(L.en() ? "EEEE, d MMMM yyyy" : "EEEE d MMMM yyyy", loc()).format(new Date(t)); }
    public static String dateNum(long t) { return new SimpleDateFormat("d/M/yyyy", Locale.US).format(new Date(t)); }
    public static String monthName(long t) { return new SimpleDateFormat("MMMM", loc()).format(new Date(t)); }

    public static String dayName(long t) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        b.setTimeInMillis(t);
        if (a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR) && a.get(Calendar.YEAR) == b.get(Calendar.YEAR)) return L.p("اليوم", "Today");
        a.add(Calendar.DAY_OF_YEAR, 1);
        if (a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR) && a.get(Calendar.YEAR) == b.get(Calendar.YEAR)) return L.p("غداً", "Tomorrow");
        a.add(Calendar.DAY_OF_YEAR, -2);
        if (a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR) && a.get(Calendar.YEAR) == b.get(Calendar.YEAR)) return L.p("أمس", "Yesterday");
        return dateShort(t);
    }

    public static String interval(int minutes) { return String.format(Locale.US, "%d:%02d", minutes / 60, minutes % 60); }

    private static String en(int n, String one) { return n + " " + one + (n == 1 ? "" : "s"); }

    public static String intervalWords(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        if (L.en()) {
            String hs = h == 0 ? "" : en(h, "hour"), ms = m == 0 ? "" : en(m, "minute");
            return hs.isEmpty() ? ms : ms.isEmpty() ? hs : hs + " " + ms;
        }
        String hs = h == 0 ? "" : h == 1 ? "ساعة" : h == 2 ? "ساعتين" : h <= 10 ? h + " ساعات" : h + " ساعة";
        String ms = m == 0 ? "" : m == 1 ? "دقيقة" : m == 2 ? "دقيقتين" : m <= 10 ? m + " دقائق" : m + " دقيقة";
        if (hs.isEmpty()) return ms;
        if (ms.isEmpty()) return hs;
        return hs + " و" + ms;
    }

    public static String times(int n) {
        if (L.en()) return n == 1 ? "once" : n == 2 ? "twice" : n + " times";
        if (n == 1) return "مرة واحدة";
        if (n == 2) return "مرتين";
        return n <= 10 ? n + " مرات" : n + " مرة";
    }

    public static String days(int n) {
        if (L.en()) return n == 0 ? "today" : en(n, "day");
        if (n == 0) return "اليوم";
        if (n == 1) return "يوم واحد";
        if (n == 2) return "يومان";
        return n <= 10 ? n + " أيام" : n + " يوماً";
    }

    /** Arabic counting: 1 "دواء واحد", 2 "دواءان", 3–10 "٣ أدوية", 11+ "١١ دواءً". */
    public static String count(int n, String one, String two, String few, String many, String enOne, String enMany) {
        if (L.en()) return n + " " + (n == 1 ? enOne : enMany);
        if (n == 1) return one;
        if (n == 2) return two;
        int r = n % 100;
        return n + " " + (n == 0 || (r >= 3 && r <= 10) ? few : many);
    }

    public static String periodWords(int n, int unit) {
        if (L.en()) {
            String u = unit == Med.UNIT_MONTH ? "month" : unit == Med.UNIT_WEEK ? "week" : "day";
            return n == 1 ? "every " + u : "every " + n + " " + u + "s";
        }
        if (unit == Med.UNIT_MONTH) return n == 1 ? "كل شهر" : n == 2 ? "كل شهرين" : n <= 10 ? "كل " + n + " أشهر" : "كل " + n + " شهراً";
        if (unit == Med.UNIT_WEEK) return n == 1 ? "كل أسبوع" : n == 2 ? "كل أسبوعين" : n <= 10 ? "كل " + n + " أسابيع" : "كل " + n + " أسبوعاً";
        return n == 1 ? "كل يوم" : n == 2 ? "كل يومين" : n <= 10 ? "كل " + n + " أيام" : "كل " + n + " يوماً";
    }

    /** "حبة واحدة" / "2 حبة" / "نصف حبة" — or "1 tablet" / "2 tablets" / "½ tablet". */
    public static String amount(double q, String unit) {
        if (L.en()) {
            String u = L.t(unit);
            boolean one = Math.abs(q - 1) < 1e-9 || q < 1;
            String us = one || u.endsWith("s") || u.equals("ml") ? u : u.endsWith("h") ? u + "es" : u + "s";
            if (Math.abs(q - 0.5) < 1e-9) return "½ " + u;
            return Ui.num(q) + " " + us;
        }
        if (Math.abs(q - 0.5) < 1e-9) return "نصف " + unit;
        if (Math.abs(q - 1) < 1e-9) return unit + " واحدة";
        return Ui.num(q) + " " + unit;
    }

    public static String countdown(long ms) {
        long s = Math.max(0, ms) / 1000;
        if (s < 48 * 3600) return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
        long d = s / 86400, h = (s % 86400) / 3600;
        if (L.en()) return d + "d" + (h > 0 ? " " + h + "h" : "");
        String ds = d == 2 ? "يومان" : (d <= 10 ? d + " أيام" : d + " يوماً");
        return h > 0 ? ds + " و " + h + " س" : ds;
    }

    public static String schedLabel(Med m) {
        if (m.mode == Med.MODE_PERIODIC) return periodWords(m.periodN, m.periodUnit) + " • " + clockHM(m.dailyH, m.dailyM);
        if (m.mode == Med.MODE_DAILY) return L.p("مرة يومياً • ", "Once daily • ") + clockHM(m.dailyH, m.dailyM);
        return L.en() ? "Every " + interval(m.interval) + " • " + times(m.count) + " a day"
                : "كل " + interval(m.interval) + " • " + times(m.count) + " في اليوم";
    }

    public static String doseLabel(Med m, int k) {
        if (m.mode == Med.MODE_PERIODIC) return L.p("الجرعة الدورية • ", "Periodic dose • ") + periodWords(m.periodN, m.periodUnit);
        if (m.mode == Med.MODE_DAILY) return L.p("جرعة اليوم", "Today's dose");
        if (L.en()) return k == 0 ? "First dose" : "Reminder " + k + " of " + m.count;
        return k == 0 ? "الجرعة الأولى" : "التنبيه " + k + " من " + m.count;
    }

    /** "حبة واحدة • 500 ملغ". */
    public static String doseText(Med m) {
        String s = amount(m.perDose, m.unit);
        if (!m.strength.isEmpty()) s += " • " + L.t(m.strength);
        return s;
    }
    //</ar>

    public static final String[] WEEKDAYS = {"", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};

    public static String restLabel(int mask) {
        StringBuilder b = new StringBuilder();
        int[] order = {Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY};
        for (int d : order) if ((mask & (1 << d)) != 0) b.append(b.length() > 0 ? L.p("، ", ", ") : "").append(L.t(WEEKDAYS[d]));
        return b.toString();
    }
}
