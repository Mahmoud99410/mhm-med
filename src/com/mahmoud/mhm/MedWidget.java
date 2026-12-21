package com.mahmoud.mhm;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.util.ArrayList;

/** Home-screen widget: next dose with a "Taken" button, plus the latest BP / water. */
public class MedWidget extends AppWidgetProvider {
    static final String A_TAKE = "com.mahmoud.mhm.WIDGET_TAKE";

    @Override
    public void onUpdate(Context c, AppWidgetManager wm, int[] ids) { update(c); }

    /** Refreshes every placed widget (cheap no-op when none). */
    static void update(Context c) {
        try {
            AppWidgetManager wm = AppWidgetManager.getInstance(c);
            int[] ids = wm.getAppWidgetIds(new ComponentName(c, MedWidget.class));
            if (ids == null || ids.length == 0) return;
            wm.updateAppWidget(ids, views(c));
        } catch (Exception ignored) { }
    }

    private static RemoteViews views(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_med);
        long now = System.currentTimeMillis();
        Med next = null;
        for (Med m : Store.meds(c)) if (m.active && m.nextAt > 0 && !m.outPaused(now) && (next == null || m.nextAt < next.nextAt)) next = m;
        PendingIntent open = PendingIntent.getActivity(c, 91, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.w_root, open);
        if (next == null) {
            v.setTextViewText(R.id.w_head, "MHM");
            v.setTextViewText(R.id.w_name, L.p("لا توجد جرعات قادمة", "No upcoming doses"));
            v.setTextViewText(R.id.w_time, L.p("اضغط لفتح التطبيق", "Tap to open the app"));
            v.setTextViewText(R.id.w_take, L.p("فتح", "Open"));
            v.setOnClickPendingIntent(R.id.w_take, open);
        } else {
            v.setTextViewText(R.id.w_head, L.p("💊 الجرعة القادمة", "💊 Next dose") + (next.person.isEmpty() ? "" : " • " + next.person));
            v.setTextViewText(R.id.w_name, next.title() + (next.strength.isEmpty() ? "" : "  " + next.strength));
            v.setTextViewText(R.id.w_time, Store.dayName(next.nextAt) + " " + Store.clock(next.nextAt) + " • " + Store.doseText(next));
            boolean soon = next.nextAt - now < 2 * 60 * Med.MIN || next.latestPending() != null;
            v.setTextViewText(R.id.w_take, soon ? L.p("✓ أخذتها", "✓ Taken") : L.p("فتح", "Open"));
            Intent take = new Intent(c, ExtrasReceiver.class).setAction(A_TAKE).putExtra("id", next.id);
            v.setOnClickPendingIntent(R.id.w_take, soon ? PendingIntent.getBroadcast(c, 92, take, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE) : open);
        }
        StringBuilder s = new StringBuilder();
        ArrayList<Health.Bp> bps = Store.bps(c);
        if (!bps.isEmpty()) s.append("🩺 ").append(bps.get(0).sys).append("/").append(bps.get(0).dia);
        int goal = Store.waterGoal(c), w = Store.water(c, now);
        if (Extras.waterOn(c) || w > 0) s.append(s.length() > 0 ? "   " : "").append("💧 ").append(w).append("/").append(goal);
        v.setTextViewText(R.id.w_vitals, s.toString());
        return v;
    }

    /** "Taken" from the widget — same as the button in the app. */
    static void take(Context c, int id) {
        Med m = Store.med(c, id);
        if (m == null) return;
        if (RingService.isRinging(RingService.KIND_MED, id)) RingService.send(c, RingService.ACTION_TAKEN, RingService.KIND_MED, id);
        else {
            long now = System.currentTimeMillis();
            m.taken(now, now);
            Store.saveMed(c, m);
        }
        android.widget.Toast.makeText(c, "✓ " + m.title(), android.widget.Toast.LENGTH_SHORT).show();
        update(c);
    }
}
