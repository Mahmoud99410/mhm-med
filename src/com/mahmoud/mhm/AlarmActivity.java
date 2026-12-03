package com.mahmoud.mhm;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Full-screen alarm shown over the lock screen, for a dose or an appointment reminder. */
public class AlarmActivity extends BaseActivity {
    private static WeakReference<AlarmActivity> open = new WeakReference<>(null);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView time, date, headline, name, info, notes, more, taken, second, other;
    private PillView pill;
    private TextView apptIcon;
    private android.widget.ImageView photo;
    private String shownKey = "";

    static void closeIfOpen() { AlarmActivity a = open.get(); if (a != null) a.runOnUiThread(a::finish); }
    static void refreshIfOpen() { AlarmActivity a = open.get(); if (a != null) a.runOnUiThread(a::bindHead); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON);
        open = new WeakReference<>(this);
        build();
        bindHead();
        tick.run();
    }

    private void build() {
        root = Ui.col(this);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(26), Ui.statusBar(this) + dp(36), dp(26), dp(36));
        time = Ui.text(this, "", 62, 0xFFFFFFFF);
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL));
        time.setTextDirection(View.TEXT_DIRECTION_LTR);
        root.addView(time);
        date = Ui.text(this, "", 15, 0xB3FFFFFF);
        root.addView(date);

        FrameLayout mid = new FrameLayout(this);
        View glow = new View(this);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        gd.setGradientRadius(dp(135));
        gd.setColors(new int[]{0x55FFFFFF, 0x00FFFFFF});
        glow.setBackground(gd);
        mid.addView(glow, new FrameLayout.LayoutParams(dp(270), dp(270), Gravity.CENTER));
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(Ui.oval(Color.WHITE));
        circle.setElevation(dp(12));
        pill = new PillView(this);
        circle.addView(pill, new FrameLayout.LayoutParams(dp(104), dp(104), Gravity.CENTER));
        circle.setClipToOutline(true);
        photo = new android.widget.ImageView(this);
        photo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        photo.setVisibility(View.GONE);
        circle.addView(photo, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        apptIcon = Ui.text(this, "🏥", 60, 0xFF000000);
        apptIcon.setGravity(Gravity.CENTER);
        circle.addView(apptIcon, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        mid.addView(circle, new FrameLayout.LayoutParams(dp(156), dp(156), Gravity.CENTER));
        root.addView(mid, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
        pulse(circle, 1f, 1.08f, 900);
        pulse(glow, 0.85f, 1.15f, 1400);

        headline = Ui.text(this, "", 17, 0xDDFFFFFF);
        headline.setGravity(Gravity.CENTER);
        root.addView(headline);
        name = Ui.black(this, "", 32, 0xFFFFFFFF);
        name.setGravity(Gravity.CENTER);
        root.addView(name);
        info = Ui.bold(this, "", 13.5f, 0xFFFFFFFF);
        info.setGravity(Gravity.CENTER);
        info.setPadding(dp(14), dp(6), dp(14), dp(6));
        info.setBackground(Ui.rounded(0x33FFFFFF, dp(14)));
        LinearLayout.LayoutParams il = Ui.lp(Ui.WRAP, Ui.WRAP);
        il.topMargin = dp(10);
        root.addView(info, il);
        notes = Ui.text(this, "", 14, 0xE6FFFFFF);
        notes.setGravity(Gravity.CENTER);
        notes.setPadding(0, dp(8), 0, 0);
        root.addView(notes);
        more = Ui.text(this, "", 14, 0xE6FFFFFF);
        more.setPadding(0, dp(8), 0, 0);
        root.addView(more);

        taken = Ui.bold(this, "", 19, 0xFF000000);
        taken.setGravity(Gravity.CENTER);
        taken.setBackground(Ui.ripple(Ui.rounded(Color.WHITE, dp(32)), 0x33000000));
        taken.setElevation(dp(6));
        Ui.pressable(taken);
        LinearLayout.LayoutParams tl = Ui.lp(Ui.MATCH, dp(64));
        tl.topMargin = dp(30);
        root.addView(taken, tl);
        second = Ui.bold(this, "", 16, 0xFFFFFFFF);
        second.setGravity(Gravity.CENTER);
        second.setBackground(Ui.ripple(Ui.roundedStroke(0x1FFFFFFF, dp(32), dp(1.5f), 0x66FFFFFF), 0x33FFFFFF));
        Ui.pressable(second);
        LinearLayout.LayoutParams sl = Ui.lp(Ui.MATCH, dp(56));
        sl.topMargin = dp(12);
        root.addView(second, sl);
        other = Ui.bold(this, L.p("✍️  أدخل عدد الحبات التي أخذتها", "✍️  Enter how many you took"), 14.5f, 0xE6FFFFFF);
        other.setGravity(Gravity.CENTER);
        other.setPadding(0, dp(14), 0, dp(6));
        root.addView(other, Ui.lp(Ui.MATCH, Ui.WRAP));
        other.setOnClickListener(v -> otherAmount());
        taken.setOnClickListener(v -> answer(RingService.ACTION_TAKEN));
        second.setOnClickListener(v -> onSecond());
        setContentView(root);
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); bindHead(); }

    private void answer(String action) {
        RingService.Item h = RingService.head();
        if (h == null) { finish(); return; }
        RingService.send(this, action, h.kind, h.id);
        if (RingService.queued() <= 1) finish();
    }

    private void otherAmount() {
        RingService.Item h = RingService.head();
        if (h == null || h.kind != RingService.KIND_MED) return;
        Med m = Store.med(this, h.id);
        if (m == null) return;
        LinearLayout box = Ui.col(this);
        box.addView(Ui.label(this, p, L.p("الكمية التي أخذتها", "Amount you took") + " (" + L.t(m.unit) + ")"));
        android.widget.EditText q = Ui.numberField(this, p, Ui.num(m.perDose), true);
        q.setText(Ui.num(m.perDose));
        box.addView(q);
        int id = h.id;
        Ui.dialog(this).setTitle(m.title()).setView(Ui.padded(this, box))
                .setPositiveButton(L.t("حفظ"), (d, w) -> {
                    double amt = Ui.parse(q, m.perDose);
                    if (amt <= 0) return;
                    RingService.sendTaken(this, id, amt);
                    if (RingService.queued() <= 1) finish();
                }).setNegativeButton(L.t("إلغاء"), null).show();
    }

    private void onSecond() {
        RingService.Item h = RingService.head();
        if (h == null) { finish(); return; }
        if (h.kind == RingService.KIND_APPT) {
            Appt a = Store.appt(this, h.id);
            if (a == null || !Files.exists(this, a.photo)) return;
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) km.requestDismissKeyguard(this, null);
            RingService.send(this, RingService.ACTION_TAKEN, h.kind, h.id);
            startActivity(new Intent(this, PhotoActivity.class).putExtra(PhotoActivity.EXTRA_FILE, a.photo)
                    .putExtra(PhotoActivity.EXTRA_TITLE, L.t("ورقة مراجعة ") + a.clinic).putExtra(PhotoActivity.EXTRA_EDITABLE, false));
            finish();
        } else answer(RingService.ACTION_SNOOZE_BTN);
    }

    void bindHead() {
        RingService.Item h = RingService.head();
        if (h == null) { if (!RingService.ringing) finish(); return; }
        shownKey = h.kind + ":" + h.id;
        String who = Store.callName(this);
        int c1, c2;
        if (h.kind == RingService.KIND_APPT) {
            Appt a = Store.appt(this, h.id);
            if (a == null) return;
            c1 = 0xFF5B6CF0; c2 = 0xFF27318A;
            pill.setVisibility(View.GONE);
            photo.setVisibility(View.GONE);
            apptIcon.setVisibility(View.VISIBLE);
            headline.setText(h.test ? L.t("تجربة تذكير المراجعة") : who + L.t("لا تنسَ موعد المراجعة"));
            name.setText(a.clinic);
            info.setText(RingService.describeAppt(a, System.currentTimeMillis()));
            notes.setText((a.notes.isEmpty() ? "" : "📝 " + a.notes) + (a.questions.isEmpty() ? "" : (a.notes.isEmpty() ? "" : "\n") + "❓ " + a.questions.replace("\n", "\n❓ ")));
            taken.setText(L.t("✓  حسناً، تذكّرت"));
            other.setVisibility(View.GONE);
            second.setVisibility(Files.exists(this, a.photo) ? View.VISIBLE : View.GONE);
            second.setText(L.t("📄  عرض ورقة المراجعة"));
        } else {
            Med m = Store.med(this, h.id);
            if (m == null) return;
            c1 = Store.ui(m.color); c2 = Store.uiDark(m.color);
            android.graphics.Bitmap ph = Files.thumb(this, m.photo, 400);
            photo.setVisibility(ph != null ? View.VISIBLE : View.GONE);
            if (ph != null) photo.setImageBitmap(ph);
            pill.setVisibility(ph != null ? View.GONE : View.VISIBLE);
            apptIcon.setVisibility(View.GONE);
            pill.setColors(m.color, m.color2);
            headline.setText(who + (m.kind == Med.KIND_VITAMIN ? L.t("حان وقت الفيتامين") : L.t("حان وقت الدواء")));
            name.setText(m.title() + (m.person.isEmpty() ? "" : "  •  👤 " + m.person));
            info.setText(h.test ? L.t("هذه تجربة — هكذا سيظهر التنبيه") : Store.doseText(m) + " • " + RingService.describe(m, h.snoozed));
            notes.setText(m.notes.isEmpty() ? "" : "📝 " + L.t(m.notes));
            taken.setText(L.t("✓  أخذتها"));
            other.setVisibility(!h.test ? View.VISIBLE : View.GONE);
            second.setVisibility(h.test ? View.GONE : View.VISIBLE);
            second.setText(L.t("ذكّرني بعد ") + Store.SNOOZE_MINUTES + L.t(" دقائق"));
        }
        taken.setTextColor(c2);
        notes.setVisibility(notes.getText().length() > 0 ? View.VISIBLE : View.GONE);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{c1, c2, Pal.darker(c2, 0.4f)}));
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Pal.darker(c2, 0.4f));
        int others = RingService.queued() - 1;
        more.setVisibility(others > 0 ? View.VISIBLE : View.GONE);
        if (others > 0) more.setText(L.t("🔔 و") + (others == 1 ? L.t("تنبيه آخر") : others + L.t(" تنبيهات أخرى")) + L.t(" بانتظارك بعد هذا"));
    }

    private void pulse(View v, float from, float to, long ms) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(v, PropertyValuesHolder.ofFloat(View.SCALE_X, from, to), PropertyValuesHolder.ofFloat(View.SCALE_Y, from, to));
        a.setDuration(ms);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.setInterpolator(new AccelerateDecelerateInterpolator());
        a.start();
    }

    private final Runnable tick = () -> {
        long now = System.currentTimeMillis();
        time.setText(new SimpleDateFormat("h:mm", Locale.US).format(new Date(now)));
        date.setText(Store.dateLong(now));
        RingService.Item h = RingService.head();
        if (h != null && !shownKey.equals(h.kind + ":" + h.id)) bindHead();
        else if (h == null && !RingService.ringing) finish();
        handler.postDelayed(this.tick, 1000);
    };

    @Override public void onBackPressed() { }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(tick);
        if (open.get() == this) open = new WeakReference<>(null);
        super.onDestroy();
    }
}
