package com.mahmoud.mhm;

import java.util.ArrayList;
import java.util.Calendar;

/**
 * One medicine or vitamin, its schedule, its stock and its dose log.
 * Pure Java (no Android APIs) so all rules can be unit-tested on a desktop JVM.
 *
 * Interval mode: dose 0 at cycleStart, then `count` reminders each `interval` minutes after the
 *   previous dose. With `resync`, the next one is measured from when the user actually took it.
 * Daily mode: every day at dailyH:dailyM, skipping weekly rest days.
 * Periodic mode: every periodN days / weeks / months at dailyH:dailyM from the anchor date.
 *
 * Stock: quantity on the refill day, minus the daily use on every non-rest day since then
 *   (periodic: minus one dose per occurrence). Alerts `alertDays` before it runs out.
 */
public final class Med {
    public static final int MODE_INTERVAL = 0, MODE_DAILY = 1, MODE_PERIODIC = 2;
    public static final int UNIT_DAY = 0, UNIT_WEEK = 1, UNIT_MONTH = 2;
    public static final int KIND_MED = 0, KIND_VITAMIN = 1;
    public static final int PENDING = 0, TAKEN = 1, MISSED = 2;

    public static final long MIN = 60_000L;
    public static final long DAY = 24 * 60 * MIN;

    /** One dose in the log. */
    public static final class Entry {
        public int k;        // dose index (interval mode); -1 otherwise
        public long t;       // scheduled time
        public long a;       // actual time taken (0 if not taken)
        public int s;        // PENDING / TAKEN / MISSED
        public Entry(int k, long t, long a, int s) { this.k = k; this.t = t; this.a = a; this.s = s; }
    }

    // ---- identity & look ----
    public int id;
    public int kind = KIND_MED;
    public String preset = "";      // vitamin preset key, "" for custom
    public String name = "";        // trade (brand) name
    public String generic = "";     // scientific / generic name (optional)
    public String photo = "";       // photo of the box (optional)
    public String person = "";      // family member this medicine is for ("" = me)
    public String strength = "";    // e.g. "500 ملغ"
    /** Name for display (preset vitamin names follow the app language). */
    public String title() { return L.t(name); }

    public String unit = "حبة";     // حبة / كبسولة / حقنة / ...
    public double perDose = 1;      // units per dose
    public String notes = "";       // e.g. بعد الأكل
    public int color = 0, color2 = -1;

    // ---- schedule ----
    public int mode = MODE_INTERVAL;
    public int interval = 120;      // minutes
    public int count = 6;           // reminders after the first dose
    public int dailyH = 9, dailyM = 0;
    public int periodN = 1, periodUnit = UNIT_WEEK;
    public int anchorY = 0, anchorMo = 0, anchorD = 0;
    public int restMask = 0;        // bit (Calendar.DAY_OF_WEEK) set = rest day, no dose and no stock use
    public boolean sound = true, vibrate = true, resync = true;
    public String tone = "", toneName = "";

    // ---- stock ----
    public boolean stockOn = false;
    public double stockQty = 0;     // amount on the refill day
    /** Doses of the refill day whose time was still to come but which were already taken before the refill. */
    public int stockSkip = 0;
    public long stockAt = 0;        // refill day (any time on that day)
    public double refillQty = 30;   // usual amount bought (e.g. monthly)
    public double perDay = 1;       // units used per (non-rest) day
    public int alertDays = 4;
    public long stockAlertedDay = 0;
    /** Manual counting: the remaining amount follows what the user records, not the schedule. */
    public boolean stockManual = false;
    /** Times of day the stock is used (minutes, e.g. "480,1200" = 8:00 and 20:00); empty = from the schedule. */
    public String stockTimes = "";
    /** Pause the dose reminders while there is no stock left (they come back after a refill). */
    public boolean pauseWhenOut = true;
    /** How many run-out alerts to send: 0 = none, -1 = every day until refilled, n = at most n (one a day). */
    public int stockAlertMax = -1;
    /** Run-out alerts sent since the last refill. */
    public int stockAlertCount = 0;
    /**
     * Recorded intakes (time, amount), newest last, the last 90 days.
     * Manual counting: every dose taken. Automatic counting: only extra doses beyond the schedule
     * (negative = took less than the usual dose).
     */
    public final ArrayList<long[]> intakes = new ArrayList<>();   // {t, amount * 1000}

    // ---- refill-date reminder (works even when the medicine is not at home) ----
    public boolean refillOn = false;
    public int refillY = 0, refillMo = 0, refillD = 0;   // next pickup / purchase date
    public int refillEvery = 1;     // months between pickups, 0 = once
    public int refillBefore = 3;    // remind this many days before
    public long refillAlertedDay = 0;

    // ---- state ----
    public boolean active = false;
    public long cycleStart = 0;
    public int nextK = 0;
    public long nextAt = 0;
    public long lastDoseAt = 0;
    public long snoozeAt = 0;
    public final ArrayList<Entry> log = new ArrayList<>();

    public long ivMs() { return Math.max(1, interval) * MIN; }
    public boolean isCalendar() { return mode != MODE_INTERVAL; }

    public boolean finished() {
        return active && mode == MODE_INTERVAL && (nextK > count || nextAt == 0);
    }

    public boolean isRestDay(long t) {
        if (restMask == 0) return false;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return (restMask & (1 << c.get(Calendar.DAY_OF_WEEK))) != 0;
    }

    /** Doses per day implied by the schedule (used as the default daily use). */
    public double dosesPerDay() {
        if (mode == MODE_INTERVAL) return count + 1;
        if (mode == MODE_DAILY) return 1;
        return 0;
    }

    // ======================= state transitions =======================

    public void start(long startAt, long now) {
        log.clear();
        snoozeAt = 0;
        active = true;
        if (isCalendar()) {
            cycleStart = now;
            nextAt = nextCal(now + 30_000L);
            long prev = prevCal(nextAt);
            lastDoseAt = prev;
            if (mode == MODE_PERIODIC && prev >= occ(0) && prev <= now) log.add(new Entry(-1, prev, prev, TAKEN));
            return;
        }
        cycleStart = startAt;
        if (startAt > now + 30_000L) {
            nextK = 0;
            nextAt = startAt;
            lastDoseAt = now;
            return;
        }
        log.add(new Entry(0, startAt, startAt, TAKEN));
        lastDoseAt = startAt;
        nextK = 1;
        nextAt = startAt + ivMs();
        skipPast(now);
    }

    private void skipPast(long now) {
        while (nextK <= count && nextAt <= now) {
            log.add(new Entry(nextK, nextAt, 0, MISSED));
            lastDoseAt = nextAt;
            nextK++;
            nextAt += ivMs();
        }
        if (nextK > count) nextAt = 0;
    }

    public void onFire(long scheduled, long now) {
        if (isCalendar()) {
            log.add(new Entry(-1, scheduled, 0, PENDING));
            while (log.size() > 14) log.remove(0);
            lastDoseAt = scheduled;
            nextAt = nextCal(Math.max(now, scheduled) + MIN);
            return;
        }
        int k = nextK;
        log.add(new Entry(k, scheduled, 0, PENDING));
        lastDoseAt = scheduled;
        nextK = k + 1;
        if (nextK <= count) {
            nextAt = scheduled + ivMs();
            skipPast(now);
        } else {
            nextAt = 0;
        }
    }

    public Entry latestPending() {
        for (int i = log.size() - 1; i >= 0; i--) if (log.get(i).s == PENDING) return log.get(i);
        return null;
    }

    public Entry takeTarget(long T) {
        Entry p = latestPending();
        if (p != null) return p;
        if (log.isEmpty()) return null;
        Entry last = log.get(log.size() - 1);
        if (last.s != MISSED) return null;
        long gap = isCalendar() ? earlyGap() : ivMs() / 2;
        return T - last.t < gap ? last : null;
    }

    public void taken(long T, long now) {
        snoozeAt = 0;
        if (stockOn && stockManual) addIntake(T, perDose);
        Entry p = takeTarget(T);
        if (isCalendar()) {
            if (p != null) { p.s = TAKEN; p.a = T; return; }
            log.add(new Entry(-1, T, T, TAKEN));
            while (log.size() > 14) log.remove(0);
            lastDoseAt = T;
            if (nextAt > 0 && nextAt - T < earlyGap()) nextAt = nextCal(nextAt + MIN);
            return;
        }
        if (p != null) {
            p.s = TAKEN;
            p.a = T;
            if (isLastScheduled(p)) {
                long base = resync ? T : p.t;
                lastDoseAt = base;
                if (nextK <= count) nextAt = base + ivMs();
            }
            return;
        }
        if (nextK > count) return;
        long sched = nextAt > 0 ? nextAt : T;
        log.add(new Entry(nextK, sched, T, TAKEN));
        long base = resync ? T : sched;
        lastDoseAt = base;
        nextK++;
        nextAt = nextK <= count ? base + ivMs() : 0;
    }

    private boolean isLastScheduled(Entry p) {
        for (int i = log.size() - 1; i >= 0; i--) {
            Entry e = log.get(i);
            if (e.s != MISSED) return e == p;
        }
        return false;
    }

    public void missed() {
        Entry p = latestPending();
        if (p != null) p.s = MISSED;
    }

    public void setLastTaken(long T, long now) {
        if (log.isEmpty()) return;
        Entry last = log.get(log.size() - 1);
        for (int i = log.size() - 1; i >= 0; i--) {
            if (log.get(i).s != MISSED) { last = log.get(i); break; }
        }
        last.s = TAKEN;
        last.a = T;
        if (mode == MODE_INTERVAL) {
            if (last.k == 0) cycleStart = T;
            lastDoseAt = T;
            if (nextK <= count) {
                nextAt = T + ivMs();
                skipPast(now);
            }
        }
    }

    public void replan(long now) {
        if (!active) return;
        snoozeAt = 0;
        if (isCalendar()) { nextAt = nextCal(now); lastDoseAt = prevCal(nextAt); return; }
        if (nextK > count) { nextAt = 0; return; }
        if (nextK == 0) return;
        nextAt = lastDoseAt + ivMs();
        if (nextAt <= now) nextAt = now + MIN;
    }

    public void stop() {
        active = false;
        snoozeAt = 0;
    }

    // ======================= calendar (daily / periodic) =======================

    public long occ(int k) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(anchorY, anchorMo, anchorD, dailyH, dailyM, 0);
        int n = Math.max(1, periodN) * k;
        if (periodUnit == UNIT_MONTH) c.add(Calendar.MONTH, n);
        else c.add(Calendar.DAY_OF_MONTH, periodUnit == UNIT_WEEK ? n * 7 : n);
        return c.getTimeInMillis();
    }

    public long periodApproxMs() {
        if (mode == MODE_DAILY) return DAY;
        int n = Math.max(1, periodN);
        if (periodUnit == UNIT_MONTH) return n * 30L * DAY;
        if (periodUnit == UNIT_WEEK) return n * 7L * DAY;
        return n * DAY;
    }

    public long earlyGap() { return Math.min(periodApproxMs() / 2, 3 * DAY); }

    private int nextIndexAfter(long from) {
        long first = occ(0);
        if (from < first) return 0;
        int k = (int) Math.max(0, (from - first) / periodApproxMs() - 2);
        for (int guard = 0; guard < 100_000 && occ(k) <= from; guard++) k++;
        return k;
    }

    public long nextCal(long from) {
        if (mode == MODE_DAILY) return nextDaily(from);
        return occ(nextIndexAfter(from));
    }

    public long prevCal(long t) {
        if (mode == MODE_DAILY) {
            long p = t - DAY;
            for (int i = 0; i < 7 && isRestDay(p); i++) p -= DAY;
            return p;
        }
        int k = nextIndexAfter(t - 1);
        return k > 0 ? occ(k - 1) : t - periodApproxMs();
    }

    /** Next daily time after `from`, skipping rest days. */
    public long nextDaily(long from) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(from);
        c.set(Calendar.HOUR_OF_DAY, dailyH);
        c.set(Calendar.MINUTE, dailyM);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= from) c.add(Calendar.DAY_OF_MONTH, 1);
        for (int i = 0; i < 7 && isRestDay(c.getTimeInMillis()); i++) c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    public long plannedTime(int k) {
        if (nextAt == 0 || k < nextK) return 0;
        return nextAt + (long) (k - nextK) * ivMs();
    }

    public Entry todayEntry(long now) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(now);
        for (int i = log.size() - 1; i >= 0; i--) {
            Entry e = log.get(i);
            b.setTimeInMillis(e.s == TAKEN && e.a > 0 ? e.a : e.t);
            if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)) return e;
        }
        return null;
    }

    // ======================= stock =======================

    public static long dayStart(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static long addDays(long dayStart, int n) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStart);
        c.add(Calendar.DAY_OF_MONTH, n);
        return c.getTimeInMillis();
    }

    /** Non-rest days in [fromDay, toDay) — both are day starts. */
    public int useDaysBetween(long fromDay, long toDay) {
        int n = 0;
        for (long d = fromDay; d < toDay; d = addDays(d, 1)) if (!isRestDay(d + 12 * 60 * MIN)) n++;
        return n;
    }

    // ---- manual intake log ----

    /** Record that `amount` units were taken at time t. */
    public void addIntake(long t, double amount) {
        if (Math.abs(amount) < 1e-9 || (stockManual && amount < 0)) return;
        int i = intakes.size();
        while (i > 0 && intakes.get(i - 1)[0] > t) i--;
        intakes.add(i, new long[]{t, Math.round(amount * 1000)});
        long keep = t - 90 * DAY;
        while (!intakes.isEmpty() && intakes.get(0)[0] < keep && intakes.size() > 1) {
            long[] old = intakes.remove(0);
            // automatic counting: keep an old extra dose's effect when it leaves the log
            if (!stockManual && old[0] >= stockAt) stockQty -= old[1] / 1000.0;
        }
        stockAlertedDay = 0;
        stockAlertCount = 0;
    }

    /** Remove the most recent intake (undo). */
    public boolean undoIntake() {
        if (intakes.isEmpty()) return false;
        intakes.remove(intakes.size() - 1);
        return true;
    }

    /** Units recorded in [from, to). */
    public double intakeBetween(long from, long to) {
        double s = 0;
        for (long[] e : intakes) if (e[0] >= from && e[0] < to) s += e[1] / 1000.0;
        return s;
    }

    public double intakeToday(long now) {
        long d = dayStart(now);
        return intakeBetween(d, addDays(d, 1));
    }

    /**
     * Average daily use from the record (the last 14 days, or since the first record if newer),
     * falling back to the planned daily use when nothing has been recorded yet.
     */
    public double dailyRate(long now) {
        if (!stockManual) return mode == MODE_PERIODIC ? 0 : perDay;
        long today = dayStart(now);
        long from = addDays(today, -13);
        long first = intakes.isEmpty() ? 0 : dayStart(intakes.get(0)[0]);
        if (first == 0) return perDay;
        if (first > from) from = first;
        int days = (int) Math.round((today - from) / (double) DAY) + 1;
        double used = intakeBetween(from, addDays(today, 1));
        // a single day with nothing recorded yet should not halve the estimate
        if (days > 1 && intakeToday(now) == 0) { days--; used = intakeBetween(from, today); }
        double r = used / Math.max(1, days);
        return r > 0 ? r : perDay;
    }

    // ---- automatic counting: each dose is subtracted at its time of day ----

    /** Minutes of the day at which the stock is used, sorted. */
    public int[] slotTimes() {
        ArrayList<Integer> l = new ArrayList<>();
        if (stockTimes != null && !stockTimes.trim().isEmpty()) {
            for (String x : stockTimes.split(",")) {
                try { int v = Integer.parseInt(x.trim()); if (v >= 0 && v < 1440 && !l.contains(v)) l.add(v); } catch (Exception ignored) { }
            }
        }
        if (l.isEmpty()) {
            if (mode == MODE_DAILY) l.add(dailyH * 60 + dailyM);
            else {
                int start = 8 * 60;
                if (cycleStart > 0) {
                    Calendar c = Calendar.getInstance();
                    c.setTimeInMillis(cycleStart);
                    start = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
                }
                for (int k = 0; k <= Math.max(0, count); k++) {
                    long v = start + (long) k * Math.max(1, interval);
                    if (v >= 1440) break;
                    l.add((int) v);
                }
            }
        }
        java.util.Collections.sort(l);
        int[] out = new int[l.size()];
        for (int i = 0; i < out.length; i++) out[i] = l.get(i);
        return out;
    }

    private static long at(long day, int minutes) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(day);
        c.set(Calendar.HOUR_OF_DAY, minutes / 60);
        c.set(Calendar.MINUTE, minutes % 60);
        return c.getTimeInMillis();
    }

    /** Units used per dose time. */
    public double slotAmount() {
        int n = slotTimes().length;
        return n == 0 ? 0 : perDay / n;
    }

    /** Call when the stock count is (re)entered at `now`. */
    public void stockEntered(long now) {
        stockAt = now;
        stockSkip = 0;
        if (stockManual || mode == MODE_PERIODIC) return;
        long day = dayStart(now);
        int passed = 0, open = 0, taken = 0;
        for (int s : slotTimes()) if (at(day, s) <= now) passed++; else open++;
        for (Entry e : log) if (e.s == TAKEN && e.a >= day && e.a <= now) taken++;
        stockSkip = Math.max(0, Math.min(open, taken - passed));
    }

    /** Dose times of `day` that use the stock (those after it was entered, minus any taken before that). */
    private int openSlots(long day) {
        int n = 0;
        for (int s : slotTimes()) if (at(day, s) > stockAt) n++;
        return day == dayStart(stockAt) ? Math.max(0, n - stockSkip) : n;
    }

    /** Dose times of today (after the stock was entered) already used: passed, or confirmed early with «Taken». */
    private int usedSlotsToday(long now) {
        long today = dayStart(now);
        if (isRestDay(today + 12 * 60 * MIN)) return 0;
        int passed = 0, open = openSlots(today);
        for (int s : slotTimes()) {
            long t = at(today, s);
            if (t > stockAt && t <= now) passed++;
        }
        if (today == dayStart(stockAt)) passed = Math.max(0, passed - stockSkip);
        int taken = 0;
        long from = Math.max(stockAt, today);
        for (Entry e : log) if (e.s == TAKEN && e.a > from && e.a <= now) taken++;
        return Math.max(passed, Math.min(open, taken));
    }

    /** Units used from when the stock was entered until now. */
    public double usedSinceRefill(long now) {
        if (!stockOn || stockAt == 0) return 0;
        if (stockManual) return intakeBetween(stockAt, Long.MAX_VALUE);
        double extra = intakeBetween(stockAt, now + 1);
        long from = dayStart(stockAt), today = dayStart(now);
        if (mode == MODE_PERIODIC) {
            int n = 0;
            long lastPassed = 0;
            for (int k = nextIndexAfter(stockAt); k < 10_000; k++) {
                long t = occ(k);
                if (t > now) {
                    // taken early for the coming dose
                    for (Entry e : log) if (e.s == TAKEN && e.a > Math.max(stockAt, lastPassed) && e.a <= now && t - e.a < earlyGap()) { n++; break; }
                    break;
                }
                n++;
                lastPassed = t;
            }
            return n * perDose + extra;
        }
        int[] slots = slotTimes();
        if (slots.length == 0 || perDay <= 0) return extra;
        int used = 0;
        for (long d = from; d < today; d = addDays(d, 1)) {
            if (isRestDay(d + 12 * 60 * MIN)) continue;
            used += openSlots(d);
        }
        used += usedSlotsToday(now);
        return used * (perDay / slots.length) + extra;
    }

    /**
     * Data from v11 or older: stock was counted per whole day (and extra doses were already taken
     * off stockQty). Re-base to "left at the start of today" so nothing jumps after the update.
     */
    public void migrateStock(long now) {
        if (!stockOn || stockAt == 0 || stockManual) return;
        intakes.clear();
        long from = dayStart(stockAt), today = dayStart(now);
        if (today <= from) return;   // entered today: keep the time it was entered
        double used;
        if (mode == MODE_PERIODIC) {
            int n = 0;
            for (int k = nextIndexAfter(from - 1); k < 10_000; k++) { if (occ(k) >= today) break; n++; }
            used = n * perDose;
        } else used = useDaysBetween(from, today) * perDay;
        stockQty = Math.max(0, stockQty - used);
        stockAt = today;
        stockSkip = 0;
    }

    /** Units left right now. */
    public double remaining(long now) {
        return Math.max(0, stockQty - usedSinceRefill(now));
    }

    /**
     * The first day (day start) on which there is not enough left for a dose of that day,
     * or 0 if stock tracking is off or use is zero.
     */
    public long runOutDay(long now) {
        if (!stockOn) return 0;
        double left = remaining(now);
        long today = dayStart(now);
        if (stockManual) {
            double rate = dailyRate(now);
            if (rate <= 0) return 0;
            double need = Math.max(0, rate - intakeToday(now));   // what today still uses
            if (left + 1e-9 < need) return today;
            left -= need;
            return addDays(today, 1 + (int) Math.floor((left + 1e-9) / rate));
        }
        if (mode == MODE_PERIODIC) {
            if (perDose <= 0) return 0;
            for (int k = nextIndexAfter(now), i = 0; i < 1000; k++, i++) {
                long t = occ(k);
                if (left + 1e-9 < perDose) return dayStart(t);
                left -= perDose;
            }
            return 0;
        }
        int[] slots = slotTimes();
        if (perDay <= 0 || slots.length == 0) return 0;
        double each = perDay / slots.length;
        // what today still needs
        if (!isRestDay(today + 12 * 60 * MIN)) {
            int open = openSlots(today);
            for (int i = usedSlotsToday(now); i < open; i++) {
                if (left + 1e-9 < each) return today;
                left -= each;
            }
        }
        long d = addDays(today, 1);
        for (int i = 0; i < 3660; i++, d = addDays(d, 1)) {
            if (isRestDay(d + 12 * 60 * MIN)) continue;
            for (int k = 0; k < slots.length; k++) {
                if (left + 1e-9 < each) return d;
                left -= each;
            }
        }
        return 0;
    }

    /**
     * How many days the stock still covers, counting today only if a dose of today is still to come.
     * Example: 6 pills, 2 a day, today's dose already taken -> 3 (tomorrow and the two days after).
     * 0 = runs out today, -1 = unknown.
     */
    public int daysLeft(long now) {
        long out = runOutDay(now);
        if (out == 0) return -1;
        long today = dayStart(now);
        if (out <= today) return 0;
        int days = (int) Math.round((out - today) / (double) DAY) - 1;   // full days after today
        if (todayPending(now)) days++;
        return Math.max(0, days);
    }

    /** The last day the stock still covers (the day before it runs out), or 0 if unknown. */
    public long lastDay(long now) {
        long out = runOutDay(now);
        return out == 0 ? 0 : addDays(out, -1);
    }

    /** Is a dose of today still to be taken (so today counts as a day the stock covers)? */
    private boolean todayPending(long now) {
        long today = dayStart(now);
        if (stockManual) return intakeToday(now) + 1e-9 < dailyRate(now);
        if (mode == MODE_PERIODIC) {
            long t = occ(nextIndexAfter(now));
            return t > now && dayStart(t) == today;
        }
        if (isRestDay(today + 12 * 60 * MIN)) return false;
        return usedSlotsToday(now) < openSlots(today);
    }

    public boolean stockLow(long now) {
        int d = daysLeft(now);
        return stockOn && d >= 0 && d <= alertDays;
    }

    /** Units one dose uses (for "is anything left for the next dose?"). */
    public double doseNeed() {
        double need = stockManual || mode == MODE_PERIODIC ? perDose : slotAmount();
        return need > 0 ? need : perDose > 0 ? perDose : 1e-6;
    }

    /** Nothing (or not enough for one dose) left. */
    public boolean stockOut(long now) {
        return stockOn && stockQty >= 0 && remaining(now) + 1e-9 < doseNeed();
    }

    /** Reminders are on but paused because the stock ran out. */
    public boolean outPaused(long now) {
        return active && stockOn && pauseWhenOut && stockOut(now);
    }

    /** May one more run-out alert be sent? */
    public boolean stockAlertAllowed() {
        return stockAlertMax < 0 || stockAlertCount < stockAlertMax;
    }

    public long refillDate() {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(refillY, refillMo, refillD, 0, 0, 0);
        return c.getTimeInMillis();
    }

    /** Whole days until the pickup date (negative = overdue). */
    public int refillDaysLeft(long now) {
        return (int) Math.round((refillDate() - dayStart(now)) / (double) DAY);
    }

    /** True when the pickup reminder should show (from `refillBefore` days before, until done). */
    public boolean refillDue(long now) {
        return refillOn && refillY > 0 && refillDaysLeft(now) <= refillBefore;
    }

    /** Pickup done: move to the next date (or switch off for a one-time reminder). */
    public void refillDone() {
        refillAlertedDay = 0;
        if (refillEvery <= 0) { refillOn = false; return; }
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(refillY, refillMo, refillD);
        c.add(Calendar.MONTH, refillEvery);
        refillY = c.get(Calendar.YEAR); refillMo = c.get(Calendar.MONTH); refillD = c.get(Calendar.DAY_OF_MONTH);
    }

    /** Medicine bought: add `amount` to what is left now (or set it exactly). */
    public void refill(double amount, boolean addToRemaining, long now) {
        double base = addToRemaining ? remaining(now) : 0;
        stockQty = base + amount;
        stockEntered(now);
        stockOn = true;
        stockAlertedDay = 0;
        stockAlertCount = 0;
    }
}
