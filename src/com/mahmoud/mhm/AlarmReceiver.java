package com.mahmoud.mhm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        int id = intent.getIntExtra(Store.EXTRA_ID, -1);
        long at = intent.getLongExtra(Store.EXTRA_AT, 0);
        long now = System.currentTimeMillis();

        if (Store.ACTION_DAILY.equals(action)) { dailyCheck(c, now); Store.scheduleDaily(c); return; }

        if (Store.ACTION_APPT.equals(action)) {
            Appt a = Store.appt(c, id);
            if (a == null) return;
            if (a.nextAt == 0 || Math.abs(a.nextAt - at) > 1000) { Store.scheduleAppt(c, a); return; }
            a.onFire(at);
            Store.saveAppt(c, a);
            if (!a.past(now)) RingService.ring(c, RingService.KIND_APPT, a.id, false, false);
            return;
        }

        Med m = Store.med(c, id);
        if (m == null || !m.active) return;
        if (Store.ACTION_DOSE.equals(action)) {
            if (m.nextAt == 0 || Math.abs(m.nextAt - at) > 1000) { Store.schedule(c, m); return; }
            m.onFire(at, now);
            if (m.outPaused(now)) {
                // no stock: don't ring — keep the schedule moving so reminders resume after a refill
                Med.Entry pe = m.latestPending();
                if (pe != null) m.log.remove(pe);
                if (m.stockAlertAllowed() && m.stockAlertedDay != Med.dayStart(now)) {
                    RingService.postStockLow(c, m, now);
                    m.stockAlertedDay = Med.dayStart(now);
                    m.stockAlertCount++;
                }
                Store.saveMed(c, m);
                return;
            }
            Store.saveMed(c, m);
            RingService.ring(c, RingService.KIND_MED, m.id, false, false);
        } else if (Store.ACTION_SNOOZE.equals(action)) {
            m.snoozeAt = 0;
            Store.saveMed(c, m);
            if (m.outPaused(now)) return;
            RingService.ring(c, RingService.KIND_MED, m.id, true, false);
        }
    }

    /** Once a day: warn about medicines running out, and apply the vitals retention setting. */
    static void dailyCheck(Context c, long now) {
        long today = Med.dayStart(now);
        for (Med m : Store.meds(c)) {
            if (!m.stockLow(now) || m.stockAlertedDay == today || !m.stockAlertAllowed()) continue;
            RingService.postStockLow(c, m, now);
            m.stockAlertedDay = today;
            m.stockAlertCount++;
            Store.saveMed(c, m);
        }
        for (Med m : Store.meds(c)) {
            if (!m.refillDue(now) || m.refillAlertedDay == today) continue;
            RingService.postRefillDue(c, m, now);
            m.refillAlertedDay = today;
            Store.saveMed(c, m);
        }
        Store.applyRetention(c);
    }
}
