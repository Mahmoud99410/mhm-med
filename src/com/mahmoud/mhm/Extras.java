package com.mahmoud.mhm;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.Calendar;

/**
 * v9 background features: emergency card on the lock screen, caregiver SMS for missed doses,
 * water reminders, urticaria-diary reminder, and the daily step baseline.
 */
final class Extras {
    private Extras() {}

    static final String A_CARE = "com.mahmoud.mhm.CARE", A_WATER = "com.mahmoud.mhm.WATER", A_WATER_ADD = "com.mahmoud.mhm.WATER_ADD",
            A_DIARY = "com.mahmoud.mhm.DIARY", A_MIDNIGHT = "com.mahmoud.mhm.MIDNIGHT";
    static final String CH_EMG = "mhm_emergency", CH_CARE = "mhm_care";
    static final int N_EMG = 7001, N_WATER = 7002, N_DIARY = 7003, N_CARE = 7100;

    static SharedPreferences sp(Context c) { return Store.prefs(c); }

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel e = new NotificationChannel(CH_EMG, L.p("بطاقة الطوارئ", "Emergency card"), NotificationManager.IMPORTANCE_LOW);
        e.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        e.setShowBadge(false);
        nm.createNotificationChannel(e);
        NotificationChannel k = new NotificationChannel(CH_CARE, L.p("تذكيرات الماء والمفكرة والمرافق", "Water, diary & caregiver"), NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(k);
    }

    /** Re-arms everything (app start, boot, settings change). */
    static void rearm(Context c) {
        channels(c);
        emergency(c);
        scheduleWater(c);
        scheduleDiary(c);
        scheduleMidnight(c);
    }

    private static PendingIntent pi(Context c, String action, int rc, int id, long at) {
        Intent i = new Intent(c, ExtrasReceiver.class).setAction(action).putExtra("id", id).putExtra("at", at);
        return PendingIntent.getBroadcast(c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void at(Context c, long when, PendingIntent p) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p); } catch (Exception e) { am.set(AlarmManager.RTC_WAKEUP, when, p); }
    }

    private static void cancel(Context c, PendingIntent p) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(p);
    }

    // ================================================================ emergency card
    static boolean emgOnLock(Context c) { return sp(c).getBoolean("emg_lock", false); }

    /** Bilingual emergency summary (also used for the QR code and sharing). */
    static String emergencyText(Context c, boolean forQr) {
        StringBuilder b = new StringBuilder();
        b.append("🚑 ").append(L.p("بطاقة طوارئ طبية", "MEDICAL EMERGENCY CARD")).append('\n');
        String name = Store.name(c);
        if (!name.isEmpty()) b.append(L.p("الاسم: ", "Name: ")).append(name).append('\n');
        int age = Store.age(c);
        String bg = Store.bloodGroup(c);
        b.append(Store.sex(c) == Health.FEMALE ? L.p("أنثى", "Female") : L.p("ذكر", "Male"));
        if (age > 0) b.append(" • ").append(L.p(age + " سنة", age + " yrs"));
        if (!bg.isEmpty()) b.append(" • 🩸 ").append(bg);
        b.append('\n');
        ArrayList<Profile.Item> items = Store.conditions(c);
        String[] heads = {L.p("أمراض مزمنة: ", "Conditions: "), L.p("⚠️ حساسية: ", "⚠️ ALLERGIES: "), L.p("أدوية دائمة: ", "Long-term meds: ")};
        for (int t = 0; t < 3; t++) {
            StringBuilder s = new StringBuilder();
            for (Profile.Item it : items) if (it.type == t) s.append(s.length() > 0 ? ", " : "").append(forQr ? Profile.toEn(it.name) + (L.en() ? "" : " (" + it.name + ")") : it.name);
            if (t == 1 && s.length() == 0) s.append(L.p("لا يوجد مسجّل", "none recorded"));
            if (s.length() > 0) b.append(heads[t]).append(s).append('\n');
        }
        StringBuilder meds = new StringBuilder();
        for (Med m : Store.meds(c)) if (m.active && m.person.isEmpty() && m.kind == Med.KIND_MED)
            meds.append(meds.length() > 0 ? ", " : "").append(m.title()).append(m.strength.isEmpty() ? "" : " " + m.strength);
        if (meds.length() > 0) b.append(L.p("أدوية حالية: ", "Current meds: ")).append(meds).append('\n');
        String note = sp(c).getString("emg_note", "");
        if (!note.isEmpty()) b.append("📝 ").append(note).append('\n');
        String en = sp(c).getString("emg_name", ""), ep = sp(c).getString("emg_phone", "");
        if (!ep.isEmpty()) b.append("📞 ").append(L.p("للطوارئ: ", "Emergency contact: ")).append(en.isEmpty() ? "" : en + " ").append(ep);
        return b.toString().trim();
    }

    /** Ongoing, public notification so paramedics can read it on the lock screen. */
    static void emergency(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!emgOnLock(c)) { nm.cancel(N_EMG); return; }
        channels(c);
        String text = emergencyText(c, false);
        PendingIntent open = PendingIntent.getActivity(c, 71, new Intent(c, EmergencyActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_EMG) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFFD8344B).setOngoing(true).setShowWhen(false)
                .setContentTitle(L.p("🚑 بطاقة طوارئ طبية", "🚑 Medical emergency card"))
                .setContentText(text.replace("\n", " • "))
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_LOW);
        Notification n = b.build();
        n.publicVersion = n;
        try { nm.notify(N_EMG, n); } catch (Exception ignored) { }
    }

    // ================================================================ caregiver SMS
    /** Phone to text when a dose of this medicine is not confirmed (family member's or my emergency contact), or "". */
    static String caregiverPhone(Context c, Med m) {
        if (!m.person.isEmpty()) {
            Store.Person p = Store.person(c, m.person);
            return p != null && p.notify ? p.phone : "";
        }
        return sp(c).getBoolean("emg_sms", false) ? sp(c).getString("emg_phone", "") : "";
    }

    /** Called when a dose is marked missed: checks again in 60 minutes. */
    static void onMissed(Context c, Med m, long doseAt) {
        if (caregiverPhone(c, m).isEmpty()) return;
        at(c, System.currentTimeMillis() + 60 * Med.MIN, pi(c, A_CARE, 800000 + m.id, m.id, doseAt));
    }

    static void careCheck(Context c, int id, long doseAt) {
        Med m = Store.med(c, id);
        if (m == null) return;
        for (Med.Entry e : m.log) if (e.s == Med.TAKEN && e.a >= doseAt - Med.MIN) return;   // taken meanwhile
        String phone = caregiverPhone(c, m);
        if (phone.isEmpty()) return;
        String who = m.person.isEmpty() ? Store.name(c) : m.person;
        String msg = L.p("تنبيه من تطبيق MHM: لم يؤكّد " + who + " أخذ دواء «" + m.title() + "» (موعده " + Store.clock(doseAt) + "). يرجى الاطمئنان عليه.",
                "MHM alert: " + who + " has not confirmed taking “" + m.title() + "” (due " + Store.clock(doseAt) + "). Please check on them.");
        boolean sent = false;
        if (Build.VERSION.SDK_INT < 23 || c.checkSelfPermission(android.Manifest.permission.SEND_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                android.telephony.SmsManager sm = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(android.telephony.SmsManager.class) : android.telephony.SmsManager.getDefault();
                sm.sendMultipartTextMessage(phone, null, sm.divideMessage(msg), null, null);
                sent = true;
            } catch (Exception ignored) { }
        }
        channels(c);
        Intent sms = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + phone)).putExtra("sms_body", msg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent p = PendingIntent.getActivity(c, 72, sms, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_CARE) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFFE09A1F).setAutoCancel(true)
                .setContentTitle(sent ? L.p("📩 أُرسل تنبيه للمرافق", "📩 Caregiver alerted") : L.p("📩 أرسل تنبيهاً للمرافق؟", "📩 Alert the caregiver?"))
                .setContentText(sent ? phone + " — " + m.title() : L.p("اضغط لإرسال رسالة إلى ", "Tap to text ") + phone)
                .setContentIntent(p);
        try { c.getSystemService(NotificationManager.class).notify(N_CARE + m.id, b.build()); } catch (Exception ignored) { }
    }

    // ================================================================ water
    static boolean waterOn(Context c) { return sp(c).getBoolean("water_rem", false); }

    /** Next reminder: every 2 hours from 9:00 to 21:00. */
    static void scheduleWater(Context c) {
        PendingIntent p = pi(c, A_WATER, 810000, 0, 0);
        if (!waterOn(c)) { cancel(c, p); return; }
        Calendar k = Calendar.getInstance();
        k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        int next = k.get(Calendar.HOUR_OF_DAY) + 1;   // odd hours 9, 11 … 21
        if (next % 2 == 0) next++;
        if (next < 9) next = 9;
        if (next > 21) { k.add(Calendar.DAY_OF_MONTH, 1); next = 9; }
        k.set(Calendar.HOUR_OF_DAY, next);
        at(c, k.getTimeInMillis(), p);
    }

    static void waterReminder(Context c) {
        scheduleWater(c);
        long now = System.currentTimeMillis();
        int n = Store.water(c, now), goal = Store.waterGoal(c);
        if (n >= goal) return;
        channels(c);
        Intent add = new Intent(c, ExtrasReceiver.class).setAction(A_WATER_ADD);
        PendingIntent pa = PendingIntent.getBroadcast(c, 811, add, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(c, 812, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_CARE) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFF3A8DDE).setAutoCancel(true).setContentIntent(open)
                .setContentTitle(L.p("💧 وقت كوب ماء", "💧 Time for a glass of water"))
                .setContentText(L.p("شربت " + n + " من " + goal + " أكواب اليوم", n + " of " + goal + " glasses today"))
                .addAction(new Notification.Action.Builder(null, L.p("＋ شربت كوباً", "＋ I drank one"), pa).build());
        try { c.getSystemService(NotificationManager.class).notify(N_WATER, b.build()); } catch (Exception ignored) { }
    }

    // ================================================================ urticaria diary reminder
    static boolean diaryOn(Context c) { return sp(c).getBoolean("diary_rem", false); }

    static void scheduleDiary(Context c) {
        PendingIntent p = pi(c, A_DIARY, 820000, 0, 0);
        if (!diaryOn(c)) { cancel(c, p); return; }
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, 21); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0);
        if (k.getTimeInMillis() <= System.currentTimeMillis()) k.add(Calendar.DAY_OF_MONTH, 1);
        at(c, k.getTimeInMillis(), p);
    }

    static void diaryReminder(Context c) {
        scheduleDiary(c);
        if (!Care.hivesOn(c)) return;
        Care.Day d = Care.find(Store.diary(c), Care.ymd(System.currentTimeMillis()));
        if (d != null && d.filled()) return;
        channels(c);
        PendingIntent open = PendingIntent.getActivity(c, 821, new Intent(c, DiaryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_CARE) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFFE5484D).setAutoCancel(true).setContentIntent(open)
                .setContentTitle(L.p("📔 مفكرة الشرى", "📔 Hives diary"))
                .setContentText(L.p("كيف كانت الحكة والطفح اليوم؟ سجّلها في ثوانٍ.", "How were the itch and hives today? Log it in seconds."));
        try { c.getSystemService(NotificationManager.class).notify(N_DIARY, b.build()); } catch (Exception ignored) { }
    }

    // ================================================================ midnight: steps baseline & cleanup
    static void scheduleMidnight(Context c) {
        Calendar k = Calendar.getInstance();
        k.add(Calendar.DAY_OF_MONTH, 1);
        k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 3); k.set(Calendar.SECOND, 0);
        at(c, k.getTimeInMillis(), pi(c, A_MIDNIGHT, 830000, 0, 0));
    }

    static void midnight(Context c, android.content.BroadcastReceiver.PendingResult pr) {
        scheduleMidnight(c);
        // forget water counts older than 60 days
        SharedPreferences.Editor e = sp(c).edit();
        int cut = Care.ymd(System.currentTimeMillis() - 60 * Med.DAY);
        for (String k : sp(c).getAll().keySet())
            if (k.startsWith("water_2")) try { if (Integer.parseInt(k.substring(6)) < cut) e.remove(k); } catch (Exception ignored) { }
        e.apply();
        readSteps(c, raw -> { if (pr != null) pr.finish(); });
    }

    // ================================================================ steps (phone's step-counter sensor)
    interface StepCb { void on(long stepsToday); }

    static boolean stepsAvailable(Context c) {
        SensorManager sm = c.getSystemService(SensorManager.class);
        return sm != null && sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;
    }

    static boolean stepsAllowed(Context c) {
        return Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** Last known steps today (without reading the sensor). */
    static long stepsToday(Context c) {
        SharedPreferences s = sp(c);
        if (s.getInt("steps_day", 0) != Care.ymd(System.currentTimeMillis())) return 0;
        return s.getLong("steps_extra", 0) + Math.max(0, s.getLong("steps_last", 0) - s.getLong("steps_base", 0));
    }

    /** Reads the step counter once (it counts since the phone started) and updates today's total. */
    static void readSteps(Context c, StepCb cb) {
        SensorManager sm = c.getSystemService(SensorManager.class);
        Sensor st = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (st == null || !stepsAllowed(c)) { cb.on(-1); return; }
        Reader r = new Reader(c.getApplicationContext(), sm, cb);
        sm.registerListener(r, st, SensorManager.SENSOR_DELAY_NORMAL);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r::timeout, 6000);
    }

    static final class Reader implements SensorEventListener {
        final Context c; final SensorManager sm; final StepCb cb; boolean done;
        Reader(Context c, SensorManager sm, StepCb cb) { this.c = c; this.sm = sm; this.cb = cb; }

        @Override public void onSensorChanged(SensorEvent e) {
            if (done) return;
            done = true;
            sm.unregisterListener(this);
            cb.on(record(c, (long) e.values[0]));
        }

        void timeout() { if (done) return; done = true; sm.unregisterListener(this); cb.on(stepsToday(c)); }

        @Override public void onAccuracyChanged(Sensor s, int a) { }
    }

    static long record(Context c, long raw) {
        SharedPreferences s = sp(c);
        int today = Care.ymd(System.currentTimeMillis());
        long base = s.getLong("steps_base", 0), last = s.getLong("steps_last", 0), extra = s.getLong("steps_extra", 0);
        SharedPreferences.Editor e = s.edit();
        if (s.getInt("steps_day", 0) != today) {
            // new day: start counting from the last known value if the phone wasn't restarted, else from now
            base = raw >= last && s.getInt("steps_day", 0) == Care.ymd(System.currentTimeMillis() - Med.DAY) ? last : raw;
            extra = 0;
            e.putInt("steps_day", today);
        } else if (raw < last) {   // phone restarted: the counter began again from 0
            extra += Math.max(0, last - base);
            base = 0;
        }
        e.putLong("steps_base", base).putLong("steps_last", raw).putLong("steps_extra", extra).apply();
        return extra + Math.max(0, raw - base);
    }
}
