package com.mahmoud.mhm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarms and notification buttons of the v9 features (see {@link Extras}). */
public class ExtrasReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (a == null) return;
        switch (a) {
            case Extras.A_CARE: Extras.careCheck(c, i.getIntExtra("id", -1), i.getLongExtra("at", 0)); break;
            case Extras.A_WATER: Extras.waterReminder(c); break;
            case Extras.A_WATER_ADD:
                Store.addWater(c, 1);
                c.getSystemService(android.app.NotificationManager.class).cancel(Extras.N_WATER);
                MedWidget.update(c);
                break;
            case Extras.A_DIARY: Extras.diaryReminder(c); break;
            case Extras.A_MIDNIGHT: Extras.midnight(c, goAsync()); break;
            case MedWidget.A_TAKE: MedWidget.take(c, i.getIntExtra("id", -1)); break;
        }
    }
}
