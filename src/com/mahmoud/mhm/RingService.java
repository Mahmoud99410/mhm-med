package com.mahmoud.mhm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

import java.util.ArrayList;

/**
 * Foreground service that rings for medicines/vitamins and appointment reminders. Each item plays its
 * own tone; several due at once queue up. It opens the full-screen alarm and wakes the display.
 */
public class RingService extends Service {
    public static final String ACTION_RING = "ring", ACTION_TAKEN = "taken", ACTION_SNOOZE_BTN = "snooze_btn", ACTION_DISMISS = "dismiss";
    public static final String EXTRA_SNOOZED = "snoozed", EXTRA_TEST = "test", EXTRA_KIND = "kind";
    public static final int KIND_MED = 0, KIND_APPT = 1;

    static final String CH_ALARM = "mhm_alarm", CH_FALLBACK = "mhm_fallback", CH_MISSED = "mhm_missed", CH_APPT = "mhm_appt", CH_STOCK = "mhm_stock", CH_BACKUP = "mhm_backup";
    static final int NOTIF_RING = 42;
    private static final long RING_TIMEOUT_MS = 2 * 60_000L;

    public static final class Item {
        public final int kind, id; public final boolean test, snoozed;
        Item(int kind, int id, boolean test, boolean snoozed) { this.kind = kind; this.id = id; this.test = test; this.snoozed = snoozed; }
    }

    private static final ArrayList<Item> queue = new ArrayList<>();
    static volatile boolean ringing = false;

    public static synchronized Item head() { return queue.isEmpty() ? null : queue.get(0); }
    public static synchronized int queued() { return queue.size(); }

    public static boolean isRinging(int kind, int id) {
        Item h = head();
        return ringing && h != null && h.kind == kind && h.id == id;
    }

    private MediaPlayer player;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock, screenLock;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::onTimeout;
    private String playingKey = "";

    public static void ring(Context c, int kind, int id, boolean snoozed, boolean test) {
        Intent i = new Intent(c, RingService.class).setAction(ACTION_RING).putExtra(EXTRA_KIND, kind)
                .putExtra(Store.EXTRA_ID, id).putExtra(EXTRA_SNOOZED, snoozed).putExtra(EXTRA_TEST, test);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception e) { postFallback(c, kind, id); }
    }

    public static final String EXTRA_AMOUNT = "amount";

    /** "Taken", but a different amount than the usual dose (manual stock counting). */
    public static void sendTaken(Context c, int id, double amount) {
        Intent i = new Intent(c, RingService.class).setAction(ACTION_TAKEN).putExtra(EXTRA_KIND, KIND_MED).putExtra(Store.EXTRA_ID, id).putExtra(EXTRA_AMOUNT, amount);
        try { c.startService(i); } catch (Exception ignored) { }
    }

    public static void send(Context c, String action, int kind, int id) {
        Intent i = new Intent(c, RingService.class).setAction(action).putExtra(EXTRA_KIND, kind).putExtra(Store.EXTRA_ID, id);
        try { c.startService(i); } catch (Exception ignored) { }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        int id = intent != null ? intent.getIntExtra(Store.EXTRA_ID, Integer.MIN_VALUE) : Integer.MIN_VALUE;
        int kind = intent != null ? intent.getIntExtra(EXTRA_KIND, KIND_MED) : KIND_MED;

        if (ACTION_TAKEN.equals(action) || ACTION_SNOOZE_BTN.equals(action) || ACTION_DISMISS.equals(action)) {
            Item it = remove(kind, id);
            if (kind == KIND_MED) {
                Med m = id >= 0 ? Store.med(this, id) : null;
                boolean record = it != null ? !it.test : (m != null && m.latestPending() != null);
                if (record && m != null && m.active) {
                    long now = System.currentTimeMillis();
                    if (ACTION_TAKEN.equals(action)) {
                        double amt = intent.getDoubleExtra(EXTRA_AMOUNT, -1);
                        // typed straight into the notification (optional)
                        android.os.Bundle ri = android.app.RemoteInput.getResultsFromIntent(intent);
                        if (ri != null && ri.getCharSequence(EXTRA_AMOUNT) != null) {
                            String t = Ui.toLatinDigits(ri.getCharSequence(EXTRA_AMOUNT).toString()).replace('،', '.').replace(',', '.').replaceAll("[^0-9.]", "");
                            try { if (!t.isEmpty()) amt = Double.parseDouble(t); } catch (Exception ignored) { }
                        }
                        applyTaken(m, amt, now);
                        Store.saveMed(this, m);
                    }
                    else if (ACTION_SNOOZE_BTN.equals(action)) Store.snooze(this, m);
                    else { m.missed(); Store.saveMed(this, m); }
                }
            }
            advance();
            return START_NOT_STICKY;
        }
        if (!ACTION_RING.equals(action)) {
            if (!ringing) stopSelf();
            return START_NOT_STICKY;
        }

        boolean test = intent.getBooleanExtra(EXTRA_TEST, false);
        boolean snoozed = intent.getBooleanExtra(EXTRA_SNOOZED, false);
        ensureChannels(this);
        Item fresh = new Item(kind, id, test, snoozed);
        Notification n = buildNotification(fresh);
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_RING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NOTIF_RING, n);
        } catch (Exception e) {
            postFallback(this, kind, id);
            if (!ringing) stopSelf();
            return START_NOT_STICKY;
        }
        if (!exists(fresh)) { advance(); return START_NOT_STICKY; }

        synchronized (RingService.class) { remove(kind, id); queue.add(fresh); }
        ringing = true;
        acquireWake();
        wakeScreen();
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, RING_TIMEOUT_MS);
        Item h = head();
        if (h.kind == kind && h.id == id) startSound(h);
        updateNotification();
        AlarmActivity.refreshIfOpen();
        launchAlarmScreen();
        return START_NOT_STICKY;
    }

    private boolean exists(Item it) {
        return it.kind == KIND_APPT ? Store.appt(this, it.id) != null : Store.med(this, it.id) != null;
    }

    private static synchronized Item remove(int kind, int id) {
        for (int i = 0; i < queue.size(); i++) {
            Item it = queue.get(i);
            if (it.kind == kind && it.id == id) return queue.remove(i);
        }
        return null;
    }

    private void advance() {
        Item h = head();
        if (h == null) { finishRinging(); return; }
        if (!exists(h)) { remove(h.kind, h.id); advance(); return; }
        if (!playingKey.equals(h.kind + ":" + h.id)) startSound(h);
        updateNotification();
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, RING_TIMEOUT_MS);
        AlarmActivity.refreshIfOpen();
    }

    private void updateNotification() {
        Item h = head();
        if (h == null) return;
        try { getSystemService(NotificationManager.class).notify(NOTIF_RING, buildNotification(h)); } catch (Exception ignored) { }
    }

    private Notification buildNotification(Item it) {
        String title, text;
        int color;
        String who = Store.callName(this);
        if (it.kind == KIND_APPT) {
            Appt a = Store.appt(this, it.id);
            title = (it.test ? L.t("🔔 تجربة: ") : "🏥 " + who + L.t("تذكير بمراجعة: ")) + (a != null ? a.clinic : "");
            text = a != null ? describeAppt(a, System.currentTimeMillis()) : "";
            color = 0xFF5B6CF0;
        } else {
            Med m = Store.med(this, it.id);
            String noun = m != null && m.kind == Med.KIND_VITAMIN ? L.t("الفيتامين") : L.t("الدواء");
            title = (it.test ? L.t("🔔 تجربة: ") : "💊 " + who + L.t("حان وقت ") + noun + ": ") + (m != null ? m.title() : "");
            text = it.test ? L.t("هكذا سيبدو التنبيه") : (m != null ? Store.doseText(m) + " • " + describe(m, it.snoozed) : "");
            color = m != null ? Store.ui(m.color) : 0xFF7B5CE6;
        }
        int more = Math.max(0, queued() - 1);
        if (more > 0) text += L.p(" • و" + more + " تنبيه آخر", " • +" + more + " more");

        Intent full = new Intent(this, AlarmActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(this, 11, full, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH_ALARM) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_notif).setColor(color).setContentTitle(title).setContentText(text)
                .setCategory(Notification.CATEGORY_ALARM).setPriority(Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setShowWhen(true)
                .setContentIntent(fullPi).setFullScreenIntent(fullPi, true)
                .setDeleteIntent(svc(ACTION_DISMISS, it, 14));
        if (it.kind == KIND_APPT) {
            b.addAction(new Notification.Action.Builder(null, L.t("✓ حسناً"), svc(ACTION_TAKEN, it, 12)).build());
        } else {
            b.addAction(new Notification.Action.Builder(null, L.t("✓ أخذتها"), svc(ACTION_TAKEN, it, 12)).build());
            if (!it.test) b.addAction(new Notification.Action.Builder(null, L.t("بعد ") + Store.SNOOZE_MINUTES + L.t(" دقائق"), svc(ACTION_SNOOZE_BTN, it, 13)).build());
            // optional: type how many pills were taken — subtracted from the stock
            if (!it.test && Build.VERSION.SDK_INT >= 24) {
                Intent ti = new Intent(this, RingService.class).setAction(ACTION_TAKEN).putExtra(EXTRA_KIND, it.kind).putExtra(Store.EXTRA_ID, it.id);
                int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* FLAG_MUTABLE */ : 0);
                PendingIntent tpi = PendingIntent.getService(this, 15, ti, fl);
                android.app.RemoteInput in = new android.app.RemoteInput.Builder(EXTRA_AMOUNT)
                        .setLabel(L.p("كم حبة أخذت؟ (مثال: 2)", "How many did you take? (e.g. 2)")).build();
                b.addAction(new Notification.Action.Builder(null, L.p("✍️ أدخل العدد", "✍️ Enter amount"), tpi).addRemoteInput(in).build());
            }
        }
        if (Build.VERSION.SDK_INT < 26) b.setSound(null).setVibrate(null);
        return b.build();
    }

    /**
     * "Taken" with an optional amount. Manual counting logs exactly that amount; automatic counting
     * already subtracts the usual dose by schedule, so only the difference is adjusted.
     */
    public static void applyTaken(Med m, double amt, long now) {
        double usual = m.perDose;
        if (amt > 0 && amt < 1000) {
            m.perDose = amt;
            m.taken(now, now);
            m.perDose = usual;
            // automatic counting: the usual dose is subtracted at its time — only the difference is logged
            if (m.stockOn && !m.stockManual && Math.abs(amt - usual) > 1e-9) m.addIntake(now, amt - usual);
        } else m.taken(now, now);
    }

    private PendingIntent svc(String action, Item it, int rc) {
        Intent i = new Intent(this, RingService.class).setAction(action).putExtra(EXTRA_KIND, it.kind).putExtra(Store.EXTRA_ID, it.id);
        return PendingIntent.getService(this, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static String describe(Med m, boolean snoozed) {
        String s;
        if (m.mode == Med.MODE_DAILY) s = L.t("جرعة اليوم • ") + Store.clockHM(m.dailyH, m.dailyM);
        else if (m.mode == Med.MODE_PERIODIC) s = Store.doseLabel(m, 0);
        else {
            Med.Entry p = m.latestPending();
            s = Store.doseLabel(m, p != null ? p.k : Math.max(0, m.nextK - 1));
        }
        if (snoozed) s += L.t(" • تذكير مؤجل");
        if (!m.person.isEmpty()) s = "👤 " + m.person + " • " + s;
        return s;
    }

    static String describeAppt(Appt a, long now) {
        int d = a.daysUntil(now);
        String s = Appt.daysWords(d) + " • " + Store.dateShort(a.when()) + " • " + Store.clock(a.when()) + (a.place.isEmpty() ? "" : " • " + a.place);
        if (a.labsBefore && d >= 1) s += L.p(" • 🧪 لا تنسَ التحاليل المطلوبة", " • 🧪 Don't forget the lab tests") + (a.labsNote.isEmpty() ? "" : ": " + a.labsNote);
        if (!a.questions.isEmpty() && d <= 1) s += L.p(" • ❓ أسئلتك للطبيب جاهزة", " • ❓ Your questions for the doctor are ready");
        return s;
    }

    // ------------------------------- sound & screen -------------------------------
    private void startSound(Item it) {
        stopSound();
        playingKey = it.kind + ":" + it.id;
        String tone;
        boolean useSound, useVib;
        if (it.kind == KIND_APPT) {
            Appt a = Store.appt(this, it.id);
            tone = a != null ? a.tone : "";
            useSound = true; useVib = true;
        } else {
            Med m = Store.med(this, it.id);
            if (m == null) return;
            tone = m.tone;
            useSound = m.sound;
            useVib = m.vibrate || !useSound;
        }
        if (useSound) {
            player = Tones.player(this, tone, true);
            if (player != null) {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (am != null && am.getStreamVolume(AudioManager.STREAM_ALARM) == 0)
                    am.setStreamVolume(AudioManager.STREAM_ALARM, Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 2 / 3), 0);
                player.start();
            }
        }
        if (useVib) {
            vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                long[] pattern = {0, 700, 500, 700, 1200};
                if (Build.VERSION.SDK_INT >= 26)
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
                else vibrator.vibrate(pattern, 0);
            }
        }
    }

    private void launchAlarmScreen() {
        try {
            startActivity(new Intent(this, AlarmActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION));
        } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void wakeScreen() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm.isInteractive()) return;
            if (screenLock == null) {
                screenLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "mhm:screen");
                screenLock.setReferenceCounted(false);
            }
            screenLock.acquire(15_000L);
        } catch (Exception ignored) { }
    }

    private void onTimeout() {
        ArrayList<Item> left;
        synchronized (RingService.class) { left = new ArrayList<>(queue); queue.clear(); }
        for (Item it : left) {
            if (it.test) continue;
            if (it.kind == KIND_APPT) {
                Appt a = Store.appt(this, it.id);
                if (a != null) postApptInfo(this, a);
                continue;
            }
            Med m = Store.med(this, it.id);
            if (m == null) continue;
            m.missed();
            Store.saveMed(this, m);
            postMissed(this, m);
            long due = m.log.isEmpty() ? System.currentTimeMillis() : m.log.get(m.log.size() - 1).t;
            Extras.onMissed(this, m, due);
        }
        finishRinging();
    }

    private void finishRinging() {
        handler.removeCallbacks(timeout);
        stopSound();
        ringing = false;
        synchronized (RingService.class) { queue.clear(); }
        AlarmActivity.closeIfOpen();
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE); else stopForeground(true);
        releaseWake();
        stopSelf();
    }

    private void stopSound() {
        playingKey = "";
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
        if (vibrator != null) { vibrator.cancel(); vibrator = null; }
    }

    private void acquireWake() {
        if (wakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mhm:ring");
            wakeLock.setReferenceCounted(false);
        }
        wakeLock.acquire(RING_TIMEOUT_MS + 30_000L);
    }

    private void releaseWake() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (screenLock != null && screenLock.isHeld()) screenLock.release();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(timeout);
        stopSound();
        releaseWake();
        ringing = false;
        super.onDestroy();
    }

    // ------------------------- channels & secondary notifications -------------------------
    static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel alarm = new NotificationChannel(CH_ALARM, L.t("تنبيه الدواء والمراجعة"), NotificationManager.IMPORTANCE_HIGH);
        alarm.setDescription(L.t("التنبيه الرئيسي بملء الشاشة"));
        alarm.setSound(null, null);
        alarm.enableVibration(false);
        alarm.setBypassDnd(true);
        alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alarm);

        NotificationChannel fb = new NotificationChannel(CH_FALLBACK, L.t("تنبيه احتياطي"), NotificationManager.IMPORTANCE_HIGH);
        fb.setSound(Tones.alarmUri(), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        fb.enableVibration(true);
        fb.setVibrationPattern(new long[]{0, 700, 500, 700, 500, 700});
        fb.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(fb);

        nm.createNotificationChannel(new NotificationChannel(CH_MISSED, L.t("جرعات لم تُؤكَّد"), NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(CH_APPT, L.t("تذكيرات المراجعات"), NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel st = new NotificationChannel(CH_STOCK, L.t("اقتراب نفاد الدواء"), NotificationManager.IMPORTANCE_HIGH);
        st.setDescription(L.t("تنبيه قبل نفاد الدواء بعدد الأيام الذي تحدده"));
        nm.createNotificationChannel(st);
        nm.createNotificationChannel(new NotificationChannel(CH_BACKUP, L.t("النسخ الاحتياطي"), NotificationManager.IMPORTANCE_LOW));
    }

    static void postFallback(Context c, int kind, int id) {
        String title, text;
        if (kind == KIND_APPT) {
            Appt a = Store.appt(c, id);
            if (a == null) return;
            title = L.t("🏥 تذكير بمراجعة: ") + a.clinic;
            text = describeAppt(a, System.currentTimeMillis());
        } else {
            Med m = Store.med(c, id);
            if (m == null) return;
            title = "💊 " + Store.callName(c) + L.t("حان وقت: ") + m.title();
            text = Store.doseText(m);
        }
        ensureChannels(c);
        PendingIntent pi = PendingIntent.getActivity(c, 21, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_FALLBACK) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFF7B5CE6).setContentTitle(title).setContentText(text)
                .setCategory(Notification.CATEGORY_ALARM).setPriority(Notification.PRIORITY_MAX).setAutoCancel(true)
                .setContentIntent(pi).setFullScreenIntent(pi, true);
        if (Build.VERSION.SDK_INT < 26) b.setSound(Tones.alarmUri(), AudioManager.STREAM_ALARM).setVibrate(new long[]{0, 700, 500, 700});
        Notification n = b.build();
        n.flags |= Notification.FLAG_INSISTENT;
        try { c.getSystemService(NotificationManager.class).notify((kind == KIND_APPT ? 4000 : 2000) + id, n); } catch (Exception ignored) { }
    }

    static void postMissed(Context c, Med m) {
        ensureChannels(c);
        PendingIntent pi = PendingIntent.getActivity(c, 22, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_MISSED) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(Store.ui(m.color))
                .setContentTitle(Store.callName(c) + L.t("هل أخذت ") + m.title() + L.t("؟"))
                .setContentText(L.t("لم يتم تأكيد الجرعة. افتح التطبيق واضغط «أخذتها» لضبط المواعيد."))
                .setAutoCancel(true).setContentIntent(pi);
        try { c.getSystemService(NotificationManager.class).notify(3000 + m.id, b.build()); } catch (Exception ignored) { }
    }

    static void postApptInfo(Context c, Appt a) {
        ensureChannels(c);
        Intent open = new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_APPTS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 23, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_APPT) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFF5B6CF0)
                .setContentTitle(L.t("🏥 مراجعة ") + a.clinic + " " + Appt.daysWords(a.daysUntil(System.currentTimeMillis())))
                .setContentText(Store.dateShort(a.when()) + " • " + Store.clock(a.when()) + (a.place.isEmpty() ? "" : " • " + a.place))
                .setAutoCancel(true).setContentIntent(pi);
        try { c.getSystemService(NotificationManager.class).notify(5000 + a.id, b.build()); } catch (Exception ignored) { }
    }

    /** "Time to pick up / buy the medicine" notification (works without stock). */
    static void postRefillDue(Context c, Med m, long now) {
        ensureChannels(c);
        int d = m.refillDaysLeft(now);
        Intent open = new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_MEDS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 26, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String when = d < 0 ? L.t("تأخّر موعده ") + Store.days(-d) : d == 0 ? L.t("موعده اليوم") : L.t("موعده بعد ") + Store.days(d);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_STOCK) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFF2F74E0)
                .setContentTitle("🗓 " + Store.callName(c) + L.t("تذكير بإحضار ") + m.title())
                .setContentText(when + " — " + Store.dateShort(m.refillDate()))
                .setPriority(Notification.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(pi);
        try { c.getSystemService(NotificationManager.class).notify(6500 + m.id, b.build()); } catch (Exception ignored) { }
    }

    /** "Medicine running out" notification. */
    static void postStockLow(Context c, Med m, long now) {
        ensureChannels(c);
        int d = m.daysLeft(now);
        Intent open = new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_MEDS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 24, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean out = m.stockOut(now);
        String when = out ? L.p("نفدت الكمية", "is out of stock") : d <= 0 ? L.t("ينفد اليوم") : L.t("يكفي ") + Store.days(d) + L.t(" فقط");
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_STOCK) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setColor(0xFFE0703A)
                .setContentTitle("⚠️ " + Store.callName(c) + m.title() + " " + when)
                .setContentText(out ? L.p("لا يوجد مخزون — جدّد الدواء", "No stock left — refill it") + (m.outPaused(now) ? L.p("؛ تذكير الجرعات متوقف حتى التجديد", "; dose reminders are paused until then") : "")
                        : L.t("المتبقي ") + Ui.num(m.remaining(now)) + " " + L.t(m.unit) + L.t(" — جدّد الدواء قبل ") + Store.dateShort(m.runOutDay(now)))
                .setPriority(Notification.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(pi);
        try { c.getSystemService(NotificationManager.class).notify(6000 + m.id, b.build()); } catch (Exception ignored) { }
    }
}
