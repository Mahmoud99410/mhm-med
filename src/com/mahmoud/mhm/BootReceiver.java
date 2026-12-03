package com.mahmoud.mhm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-arms every reminder after reboot, app update, or clock changes. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Store.reload(c);
        long now = System.currentTimeMillis();
        for (Med m : Store.meds(c)) {
            if (!m.active) continue;
            if (m.isCalendar() && m.nextAt > 0 && m.nextAt < now - Med.MIN && now - m.nextAt > m.earlyGap()) m.nextAt = m.nextCal(now);
            Store.saveMed(c, m);
        }
        for (Appt a : Store.appts(c)) {
            if (a.nextAt > 0 && a.nextAt < now - 30 * Med.MIN) { a.plan(now); Store.saveAppt(c, a); }
            else Store.scheduleAppt(c, a);
        }
        Store.scheduleDaily(c);
        Backup.schedule(c);
        Extras.rearm(c);
        MedWidget.update(c);
    }
}
