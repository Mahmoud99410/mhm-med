package com.mahmoud.mhm;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Settings: profile, colour theme, light/dark, Google Drive backup & restore, alerts, data retention. */
public class SettingsActivity extends BaseActivity {
    private static final int RC_CREATE = 80, RC_RESTORE = 81, RC_TREE = 82, RC_CREATE2 = 83;
    private final FilePicker picker = new FilePicker(this);
    private static final int[] KEEP_DAYS = {0, 30, 90, 180, 365};
    private static final String[] KEEP_NAMES = {"دائماً", "شهر", "3 أشهر", "6 أشهر", "سنة"};
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        picker.restore(b);
        build();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); picker.save(out); }

    @Override
    protected void onResume() {
        super.onResume();
        if (themeChanged()) recreate();
    }

    private void build() {
        LinearLayout col = scrollPage(null);
        View[] h = Ui.header(this, p, L.t("الإعدادات"), L.t("MHM • الإصدار 19.0"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);

        // ---------- profile ----------
        LinearLayout pc = Ui.card(this, p);
        LinearLayout pr = Ui.row(this);
        View av = Avatar.view(this, p, 54);
        av.setOnClickListener(v -> {
            if (Files.exists(this, Store.profilePhoto(this)))
                Ui.dialog(this).setTitle(L.t("الصورة الشخصية")).setItems(new String[]{L.t("📷 تغيير الصورة"), L.t("🗑 حذف الصورة")}, (d, w) -> {
                    if (w == 0) picker.ask("profile", L.t("صورتك الشخصية"), false);
                    else { Store.setProfilePhoto(this, ""); recreate(); }
                }).show();
            else picker.ask("profile", L.t("صورتك الشخصية"), false);
        });
        pr.addView(av, Ui.lp(dp(54), dp(54)));
        LinearLayout tc = Ui.col(this);
        tc.addView(Ui.bold(this, Store.name(this), 17, p.ink));
        double ht = Store.height(this);
        tc.addView(Ui.text(this, (Store.sex(this) == Health.FEMALE ? L.t("أنثى") : L.t("ذكر")) + (ht > 0 ? " • " + Ui.num(ht) + L.t(" سم • الوزن المثالي ≈ ")
                + Math.round(Health.idealWeight(ht, Store.sex(this))) + L.t(" كغ") : ""), 13, p.muted));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(12));
        pr.addView(tc, tl);
        TextView ed = Ui.ghost(this, p, L.t("تعديل"));
        ed.setOnClickListener(v -> startActivity(new Intent(this, OnboardingActivity.class).putExtra(OnboardingActivity.EXTRA_EDIT, true)));
        pr.addView(ed);
        pc.addView(pr);
        Ui.addCard(body, pc);

        // ---------- appearance ----------
        LinearLayout ap = Ui.card(this, p);
        ap.addView(Ui.bold(this, L.t("🎨 المظهر"), 16, p.ink));
        ap.addView(Ui.label(this, p, L.t("لون التطبيق")));
        LinearLayout colors = Ui.row(this);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout c = Ui.col(this);
            c.setGravity(Gravity.CENTER);
            View dot = new View(this);
            android.graphics.drawable.GradientDrawable g = Ui.oval(Pal.accentOf(i));
            if (i == p.accentIdx) g.setStroke(dp(4), p.night ? 0xFFFFFFFF : Pal.darker(Pal.accentOf(i), 0.3f));
            dot.setBackground(g);
            c.addView(dot, Ui.lp(dp(44), dp(44)));
            TextView n = Ui.bold(this, L.t(Pal.ACCENT_NAMES[i]), 12.5f, i == p.accentIdx ? p.ink : p.muted);
            n.setGravity(Gravity.CENTER);
            n.setPadding(0, dp(4), 0, 0);
            c.addView(n);
            c.setOnClickListener(v -> { Store.prefs(this).edit().putInt("accent", idx).commit(); recreate(); });
            Ui.pressable(c);
            colors.addView(c, Ui.lpw(1));
        }
        ap.addView(colors);
        ap.addView(Ui.label(this, p, L.t("الوضع")));
        ap.addView(Ui.segmented(this, p, new String[]{L.t("📱 حسب الهاتف"), L.t("☀️ فاتح"), L.t("🌙 داكن")}, Pal.mode(this), v -> {
            Store.prefs(this).edit().putInt("dark_mode", v).commit();
            ui.postDelayed(this::recreate, 180);
        }));
        ap.addView(Ui.label(this, p, L.p("🔤 الخط", "🔤 Font")));
        ap.addView(Ui.segmented(this, p, new String[]{L.p("خط التطبيق", "App font"), L.p("خط الهاتف", "Phone font")}, Ui.fontMode(this), v -> {
            Store.prefs(this).edit().putInt("font", v).commit();
            ui.postDelayed(this::recreate, 180);
        }));
        ap.addView(Ui.label(this, p, "🌐 اللغة • Language"));
        ap.addView(Ui.segmented(this, p, new String[]{L.p("📱 لغة الهاتف", "📱 Phone language"), "العربية", "English"}, App.lang(this), v -> {
            if (v == App.lang(this)) return;
            ui.postDelayed(() -> App.setLang(this, v), 180);
        }));
        ap.addView(Ui.text(this, L.p("«لغة الهاتف»: عربي إذا كان الهاتف بالعربية، وإلا إنجليزي.", "“Phone language”: Arabic if your phone is in Arabic, otherwise English."), 12, p.muted));
        Ui.addCard(body, ap);

        // ---------- backup (manual: make a file, share it anywhere, restore it later) ----------
        LinearLayout bk = Ui.card(this, p);
        if (!Store.prefs(this).getBoolean("backup_manual_v11", false)) {
            Backup.setDays(this, 0);          // automatic backups are off from v11 — you decide when
            Store.prefs(this).edit().putBoolean("backup_manual_v11", true).apply();
        }
        bk.addView(Ui.bold(this, L.p("💾 النسخ الاحتياطي", "💾 Backup"), 16, p.ink));
        bk.addView(Ui.text(this, L.p("أنشئ ملف نسخة احتياطية (يحتوي الأدوية والكميات والمراجعات والقراءات والتقارير والصور) وشاركه إلى Google Drive أو أي تخزين سحابي أو واتساب أو البريد. لاستعادته: نزّل الملف على الهاتف ثم اضغط «استعادة من ملف».",
                "Create a backup file (medicines, stock, visits, readings, reports and photos) and share it to Google Drive, any cloud, WhatsApp or email. To restore: download the file to the phone, then tap “Restore from file”."), 12.5f, p.muted));
        long last = Backup.last(this);
        TextView lt = Ui.bold(this, last > 0 ? L.t("آخر نسخة: ") + Store.dayName(last) + " " + Store.clock(last) : L.t("لم تُؤخذ نسخة بعد"), 13, last > 0 ? p.good : p.muted);
        lt.setBackground(Ui.rounded(last > 0 ? Pal.withAlpha(p.good, 0x1F) : p.accentSoft, dp(12)));
        lt.setPadding(dp(12), dp(8), dp(12), dp(8));
        Ui.add(bk, lt, 10);
        TextView shareB = Ui.button(this, p, L.p("📤 إنشاء نسخة ومشاركتها (Drive / سحابة)", "📤 Create & share a backup (Drive / cloud)"));
        shareB.setOnClickListener(v -> shareBackup());
        Ui.add(bk, shareB, 12);
        LinearLayout br = Ui.row(this);
        TextView save = Ui.ghost(this, p, L.p("💾 حفظ في الهاتف", "💾 Save to phone"));
        save.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                    .putExtra(Intent.EXTRA_TITLE, "MHM-backup-" + new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date()) + ".zip");
            try { startActivityForResult(i, RC_CREATE2); } catch (Exception e) { Ui.toast(this, L.t("تعذّر فتح شاشة اختيار المكان")); }
        });
        br.addView(save, Ui.lpw(1));
        TextView rs = Ui.ghost(this, p, L.p("📥 استعادة من ملف", "📥 Restore from file"));
        rs.setOnClickListener(v -> Ui.dialog(this).setTitle(L.t("استعادة نسخة احتياطية"))
                .setMessage(L.p("سيتم استبدال كل البيانات الحالية بمحتوى النسخة. اختر ملف النسخة (MHM-backup…zip) من التنزيلات أو من Drive.", "All current data will be replaced with the backup. Pick the MHM-backup…zip file from Downloads or Drive."))
                .setPositiveButton(L.t("اختيار الملف"), (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    try { startActivityForResult(i, RC_RESTORE); } catch (Exception e) { Ui.toast(this, L.t("تعذّر فتح الملفات")); }
                }).setNegativeButton(L.t("إلغاء"), null).show());
        LinearLayout.LayoutParams rl = Ui.lpw(1);
        rl.setMarginStart(dp(8));
        br.addView(rs, rl);
        Ui.add(bk, br, 10);
        Ui.addCard(body, bk);

        // ---------- alerts ----------
        LinearLayout al = Ui.card(this, p);
        al.addView(Ui.bold(this, L.t("🔔 التنبيهات"), 16, p.ink));
        LinearLayout sr = Ui.row(this);
        sr.setPadding(0, dp(8), 0, 0);
        sr.addView(Ui.text(this, L.t("ساعة تنبيه «اقتراب نفاد الدواء»"), 14.5f, p.ink), Ui.lpw(1));
        int sh = Store.prefs(this).getInt("stock_hour", 10);
        TextView shv = Ui.ghost(this, p, Store.clockHM(sh, 0));
        shv.setOnClickListener(v -> new TimePickerDialog(this, p.dialogTheme(), (tp, hh, mm) -> {
            Store.prefs(this).edit().putInt("stock_hour", hh).commit();
            Store.scheduleDaily(this);
            shv.setText(Store.clockHM(hh, 0));
        }, sh, 0, false).show());
        sr.addView(shv);
        al.addView(sr);
        TextView perm = Ui.ghost(this, p, L.t("⚙️ أذونات التطبيق في الهاتف"));
        perm.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) { }
        });
        Ui.add(al, perm, 10);
        Ui.addCard(body, al);

        // ---------- privacy & extras ----------
        LinearLayout pv = Ui.card(this, p);
        pv.addView(Ui.bold(this, L.p("🔒 الخصوصية والمزايا", "🔒 Privacy & extras"), 16, p.ink));
        pv.addView(Ui.toggle(this, p, L.p("🔒 قفل التطبيق بالبصمة أو رمز الهاتف", "🔒 Lock the app with fingerprint or phone PIN"), App.lockOn(this), on -> {
            Store.prefs(this).edit().putBoolean("app_lock", on).commit();
            App.unlockedUntil = Long.MAX_VALUE / 2;
            Ui.toast(this, on ? L.p("✓ سيُطلب فتح القفل عند العودة للتطبيق بعد دقيقة", "✓ Unlock will be asked when you return after a minute") : L.p("تم إيقاف القفل", "App lock off"));
        }));
        pv.addView(Ui.text(this, L.p("تنبيهات الأدوية تظهر دائماً حتى مع القفل.", "Medicine alarms always show, even when locked."), 11.5f, p.muted));
        TextView emg = Ui.ghost(this, p, L.p("🚑 بطاقة الطوارئ وجهة الاتصال", "🚑 Emergency card & contact"));
        emg.setOnClickListener(v -> startActivity(new Intent(this, EmergencyActivity.class)));
        Ui.add(pv, emg, 10);
        TextView fam = Ui.ghost(this, p, L.p("👨‍👩‍👧 العائلة والمرافق (تنبيه SMS)", "👨‍👩‍👧 Family & caregiver (SMS alert)"));
        fam.setOnClickListener(v -> startActivity(new Intent(this, FamilyActivity.class)));
        Ui.add(pv, fam, 8);
        TextView diary = Ui.ghost(this, p, L.p("📔 مفكرة الشرى (الأرتكاريا)", "📔 Hives (urticaria) diary"));
        diary.setOnClickListener(v -> startActivity(new Intent(this, DiaryActivity.class)));
        if (Care.hivesOn(this)) Ui.add(pv, diary, 8);   // only for those who added urticaria
        pv.addView(Ui.text(this, L.p("💡 أضف ودجت MHM للشاشة الرئيسية: اضغط مطولاً على خلفية الهاتف ← الأدوات (Widgets) ← MHM.", "💡 Add the MHM widget: long-press your home screen → Widgets → MHM."), 11.5f, p.muted));
        Ui.addCard(body, pv);

        // ---------- data ----------
        LinearLayout dc = Ui.card(this, p);
        dc.addView(Ui.bold(this, L.t("🧹 قراءات الوزن والضغط"), 16, p.ink));
        dc.addView(Ui.text(this, L.t("احذف القراءات القديمة تلقائياً حتى لا تزدحم الذاكرة:"), 12.5f, p.muted));
        int keep = Store.prefs(this).getInt("vitals_keep_days", 0), ks = 0;
        for (int i = 0; i < KEEP_DAYS.length; i++) if (KEEP_DAYS[i] == keep) ks = i;
        LinearLayout.LayoutParams kl = Ui.lp(Ui.MATCH, Ui.WRAP);
        kl.topMargin = dp(10);
        dc.addView(Ui.chips(this, p, L.tr(KEEP_NAMES), ks, v -> {
            Store.prefs(this).edit().putInt("vitals_keep_days", KEEP_DAYS[v]).commit();
            Store.applyRetention(this);
            Ui.toast(this, v == 0 ? L.t("سيتم الاحتفاظ بكل القراءات") : L.t("سيتم الاحتفاظ بقراءات آخر ") + L.t(KEEP_NAMES[v]) + L.t(" فقط"));
        }), kl);
        Ui.addCard(body, dc);

        TextView about = Ui.text(this, L.t("MHM — رفيقك للدواء والصحة\nكل البيانات محفوظة على هاتفك فقط."), 12.5f, p.muted);
        about.setGravity(Gravity.CENTER);
        about.setPadding(dp(20), dp(16), dp(20), dp(10));
        body.addView(about);
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }

    private void createTarget() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE, "MHM-backup.zip");
        try { startActivityForResult(i, RC_CREATE); } catch (Exception e) { Ui.toast(this, L.t("تعذّر فتح شاشة اختيار المكان")); }
    }

    /** One setting for the backup place: a cloud app (any storage app on the phone) or a folder on the phone / SD card. */
    private void choosePlace() {
        String[] items = {
                L.p("☁️  سحابة — Google Drive، pCloud، OneDrive، Dropbox…", "☁️  Cloud — Google Drive, pCloud, OneDrive, Dropbox…"),
                L.p("📱  مجلد على الهاتف أو بطاقة الذاكرة", "📱  Folder on the phone or SD card")};
        Ui.dialog(this).setTitle(L.p("أين نحفظ النسخة الاحتياطية؟", "Where should backups go?")).setItems(items, (d, w) -> {
            if (w == 0) Ui.dialog(this).setTitle(items[0].trim())
                    .setMessage(L.p("في الشاشة التالية افتح القائمة ☰ واختر الخدمة (Drive أو pCloud أو OneDrive…)، ثم المجلد، واضغط «حفظ».\n\nلتظهر الخدمة يجب أن يكون تطبيقها مثبتاً ومسجلاً فيه.",
                            "On the next screen open the ☰ menu and pick the service (Drive, pCloud, OneDrive…), then a folder, and tap “Save”.\n\nThe service's app must be installed and signed in to appear."))
                    .setPositiveButton(L.t("متابعة"), (d2, w2) -> createTarget()).setNegativeButton(L.t("إلغاء"), null).show();
            else Ui.dialog(this).setTitle(items[1].trim())
                    .setMessage(L.p("اختر مجلداً (مثل Documents أو أنشئ مجلداً باسم MHM)، أو بطاقة الذاكرة من القائمة ☰، ثم اضغط «استخدام هذا المجلد».",
                            "Pick a folder (e.g. Documents, or create one named MHM) or the SD card from the ☰ menu, then tap “Use this folder”."))
                    .setPositiveButton(L.t("متابعة"), (d2, w2) -> {
                        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), RC_TREE); } catch (Exception e) { Ui.toast(this, L.t("تعذّر فتح الملفات")); }
                    }).setNegativeButton(L.t("إلغاء"), null).show();
        }).show();
    }

    /** Builds the backup zip and opens the share sheet (Drive, any cloud app, WhatsApp, email…). */
    private void shareBackup() {
        Ui.toast(this, L.p("جارٍ إنشاء النسخة…", "Creating the backup…"));
        new Thread(() -> {
            try {
                String name = Backup.exportForShare(getApplicationContext());
                Store.prefs(this).edit().putLong("backup_last", System.currentTimeMillis()).apply();
                ui.post(() -> Files.share(this, name, "MHM backup"));
            } catch (Exception e) {
                ui.post(() -> Ui.toast(this, L.p("تعذّر إنشاء النسخة", "Couldn't create the backup")));
            }
        }).start();
    }

    private void backupNow() {
        if (!Backup.hasTarget(this)) { Ui.toast(this, L.t("اختر مكان الحفظ أولاً")); return; }
        Ui.toast(this, L.t("☁️ جارٍ حفظ النسخة الاحتياطية…"));
        new Thread(() -> {
            String err = Backup.run(getApplicationContext());
            ui.post(() -> {
                Ui.toast(this, err == null ? L.t("✓ تم حفظ النسخة الاحتياطية") : err);
                recreate();
            });
        }).start();
    }

    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        String pic = picker.handle(rc, result, data);
        if (pic != null) { Store.setProfilePhoto(this, pic); Ui.toast(this, L.t("✓ تم حفظ صورتك")); recreate(); return; }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        if (rc == RC_TREE) {
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) { }
            String label = "";
            try {
                String id = android.provider.DocumentsContract.getTreeDocumentId(u);
                label = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
                if (label.isEmpty()) label = L.t("الذاكرة الداخلية");
            } catch (Exception ignored) { }
            Backup.setTree(this, u, label);
            if (Backup.days(this) == 0) Backup.setDays(this, 7);
            backupNow();
            return;
        }
        if (rc == RC_CREATE) {
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) { }
            String name = "MHM-backup.zip";
            try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            } catch (Exception ignored) { }
            String auth = u.getAuthority() == null ? "" : u.getAuthority().toLowerCase(java.util.Locale.US);
            String where = auth.contains("pcloud") ? " (pCloud)" : auth.contains("onedrive") || auth.contains("skydrive") ? " (OneDrive)"
                    : auth.contains("dropbox") ? " (Dropbox)" : auth.contains("mega") ? " (MEGA)" : auth.contains("google") ? " (Google Drive)"
                    : auth.contains("externalstorage") ? L.p(" (الهاتف)", " (phone)") : "";
            Backup.setTarget(this, u, name + where);
            if (Backup.days(this) == 0) Backup.setDays(this, 7);
            backupNow();
        } else if (rc == RC_CREATE2) {
            Ui.toast(this, L.p("جارٍ إنشاء النسخة…", "Creating the backup…"));
            new Thread(() -> {
                String msg;
                try (java.io.OutputStream out = getContentResolver().openOutputStream(u)) {
                    Backup.write(getApplicationContext(), out);
                    Store.prefs(this).edit().putLong("backup_last", System.currentTimeMillis()).apply();
                    msg = L.p("✓ تم حفظ النسخة في الهاتف", "✓ Backup saved to the phone");
                } catch (Exception e) { msg = L.t("تعذّر حفظ الملف"); }
                String m2 = msg;
                ui.post(() -> { Ui.toast(this, m2); recreate(); });
            }).start();
        } else if (rc == RC_RESTORE) {
            Ui.toast(this, L.t("جارٍ الاستعادة…"));
            new Thread(() -> {
                String err = Backup.restore(getApplicationContext(), u);
                ui.post(() -> {
                    if (err != null) { Ui.toast(this, err); return; }
                    Ui.toast(this, L.t("✓ تمت استعادة بياناتك"));
                    startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
                    finish();
                });
            }).start();
        }
    }
}
