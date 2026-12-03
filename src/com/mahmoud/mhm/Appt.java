package com.mahmoud.mhm;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;

/**
 * A hospital / clinic follow-up appointment. Pure Java so the reminder plan can be unit-tested.
 * Reminders: one on each of the `daysBefore` days before at remH:remM, plus (optionally) one on the
 * day itself at morningH:morningM — or one hour before if the morning time is too close.
 */
public final class Appt {
    public int id;
    public String clinic = "", place = "", notes = "", doctor = "", patient = "";
    /** Previous visit (optional, py < 0 = not set). */
    public int py = -1, pmo, pd;
    /** Questions to ask the doctor; lab tests to do before the visit (reminded 2 days before). */
    public String questions = "";
    public boolean labsBefore;
    public String labsNote = "";
    public int y, mo, d, h = 9, mi = 0;      // month 0-based
    public int daysBefore = 3;
    public int remH = 10, remM = 0;
    public boolean morningOn = true;
    public int morningH = 7, morningM = 0;
    public String tone = "raw:tone_chime", toneName = L.t("رنّة هادئة");
    public String photo = "";
    public long nextAt = 0, createdAt = 0;

    public static final long MIN = 60_000L, HOUR = 60 * MIN, DAY = 24 * HOUR;

    public long when() {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo, d, h, mi, 0);
        return c.getTimeInMillis();
    }

    private long dayAt(int off, int hh, int mm) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo, d, hh, mm, 0);
        c.add(Calendar.DAY_OF_MONTH, off);
        return c.getTimeInMillis();
    }

    public ArrayList<Long> reminders() {
        ArrayList<Long> out = new ArrayList<>();
        long appt = when();
        for (int k = daysBefore; k >= 1; k--) out.add(dayAt(-k, remH, remM));
        if (labsBefore && daysBefore < 2) out.add(dayAt(-2, remH, remM));
        if (morningOn) {
            long morning = dayAt(0, morningH, morningM);
            out.add(morning <= appt - HOUR ? morning : appt - HOUR);
        }
        Collections.sort(out);
        return out;
    }

    public long nextAfter(long t) {
        for (long r : reminders()) if (r > t) return r;
        return 0;
    }

    public void plan(long now) { nextAt = nextAfter(now); }
    public void onFire(long at) { nextAt = nextAfter(at); }
    public boolean past(long now) { return now > when() + 3 * HOUR; }

    public int daysUntil(long now) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(now);
        b.clear();
        b.set(y, mo, d);
        a.set(Calendar.HOUR_OF_DAY, 0); a.set(Calendar.MINUTE, 0); a.set(Calendar.SECOND, 0); a.set(Calendar.MILLISECOND, 0);
        return (int) Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / (double) DAY);
    }

    public static String daysWords(int n) {
        if (L.en()) return n < 0 ? "Appointment passed" : n == 0 ? "Today" : n == 1 ? "Tomorrow" : "In " + n + " days";
        //<ar>
        if (n < 0) return "انتهى الموعد";
        if (n == 0) return "اليوم";
        if (n == 1) return "غداً";
        if (n == 2) return "بعد يومين";
        if (n <= 10) return "بعد " + n + " أيام";
        return "بعد " + n + " يوماً";
        //</ar>
    }
}
