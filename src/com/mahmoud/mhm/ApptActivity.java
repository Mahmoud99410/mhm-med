package com.mahmoud.mhm;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Calendar;

/** Add or edit a clinic / hospital appointment. */
public class ApptActivity extends BaseActivity implements OcrEngine.Listener {
    public static final String EXTRA_ID = "id";
    private static final int RC_VIEW = 60;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FilePicker picker = new FilePicker(this);
    private Appt a;
    private boolean isNew, saved;
    private String origPhoto = "";

    private EditText etClinic, etPlace, etNotes, etDoctor, etPatient, etQuestions, etLabs;
    private android.widget.Switch swLabs;
    private TextView tvPrev, scanState;
    private FrameLayout root;
    private OcrEngine engine;
    private TextView tvDate, tvTime, tvDays, tvRem, tvMorning, tvTone;
    private LinearLayout dayInfo;
    private android.widget.EditText etAfter;
    private boolean settingAfter;
    private Switch swMorning;
    private LinearLayout plan, remRow;
    private FrameLayout photoBox;
    private MediaPlayer preview;
    private final Runnable stopPreview = this::stopPreview;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        picker.restore(b);
        int id = getIntent().getIntExtra(EXTRA_ID, -1);
        Appt ex = id >= 0 ? Store.appt(this, id) : null;
        isNew = ex == null;
        if (isNew) {
            a = Store.newAppt(this);
            Calendar c = Calendar.getInstance();
            c.add(Calendar.DAY_OF_MONTH, 7);
            a.y = c.get(Calendar.YEAR); a.mo = c.get(Calendar.MONTH); a.d = c.get(Calendar.DAY_OF_MONTH);
        } else a = copy(ex);
        if (b != null) { a.photo = b.getString("photo", a.photo); origPhoto = b.getString("orig", a.photo); }
        else origPhoto = a.photo;
        build();
        refresh();
    }

    private static Appt copy(Appt s) {
        Appt a = new Appt();
        a.id = s.id; a.clinic = s.clinic; a.place = s.place; a.notes = s.notes;
        a.y = s.y; a.mo = s.mo; a.d = s.d; a.h = s.h; a.mi = s.mi;
        a.daysBefore = s.daysBefore; a.remH = s.remH; a.remM = s.remM;
        a.morningOn = s.morningOn; a.morningH = s.morningH; a.morningM = s.morningM;
        a.tone = s.tone; a.toneName = s.toneName; a.photo = s.photo; a.nextAt = s.nextAt; a.createdAt = s.createdAt;
        a.doctor = s.doctor; a.patient = s.patient; a.py = s.py; a.pmo = s.pmo; a.pd = s.pd;
        return a;
    }

    private void build() {
        FrameLayout[] rt = new FrameLayout[1];
        LinearLayout col = scrollPage(rt);
        root = rt[0];
        View[] h = Ui.header(this, p, isNew ? L.t("مراجعة جديدة") : L.t("تعديل المراجعة"), L.t("🏥 عيادة أو مستشفى"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);

        // ---- smart reading of the appointment slip ----
        LinearLayout c0 = Ui.card(this, p);
        LinearLayout sh = Ui.row(this);
        TextView se = Ui.text(this, "🧾", 26, p.ink);
        se.setGravity(Gravity.CENTER);
        se.setBackground(Ui.oval(p.accentSoft));
        sh.addView(se, Ui.lp(dp(48), dp(48)));
        LinearLayout st = Ui.col(this);
        st.addView(Ui.bold(this, L.p("قراءة ورقة المراجعة تلقائياً", "Read the appointment slip"), 16, p.ink));
        st.addView(Ui.text(this, L.p("صورة أو PDF — نستخرج الموعد والساعة والعيادة والطبيب واسم المريض والمراجعة السابقة (عربي أو إنجليزي).",
                "Photo or PDF — we pick out the date, time, clinic, doctor, patient name and previous visit (Arabic or English)."), 12, p.muted));
        LinearLayout.LayoutParams stl = Ui.lpw(1);
        stl.setMarginStart(dp(12));
        sh.addView(st, stl);
        c0.addView(sh);
        TextView scan = Ui.button(this, p, L.p("📷  تصوير الورقة أو اختيار PDF", "📷  Photograph slip or pick PDF"));
        scan.setOnClickListener(v -> { snapshot(); picker.ask("apptscan", L.p("ورقة المراجعة", "Appointment slip"), true); });
        Ui.add(c0, scan, 12);
        scanState = Ui.text(this, "", 12.5f, p.muted);
        c0.addView(scanState);
        Ui.addCard(body, c0);

        LinearLayout c1 = Ui.card(this, p);
        c1.addView(Ui.label(this, p, L.t("اسم العيادة")));
        etClinic = Ui.field(this, p, L.t("مثال: عيادة القلب"));
        etClinic.setText(a.clinic);
        c1.addView(etClinic);
        c1.addView(Ui.label(this, p, L.t("المستشفى أو المركز — اختياري")));
        etPlace = Ui.field(this, p, L.t("مثال: مستشفى الملك المؤسس"));
        etPlace.setText(a.place);
        c1.addView(etPlace);
        c1.addView(Ui.label(this, p, L.p("الطبيب — اختياري", "Doctor — optional")));
        etDoctor = Ui.field(this, p, L.p("مثال: د. سامي يوسف", "e.g. Dr. Sami Youssef"));
        etDoctor.setText(a.doctor);
        c1.addView(etDoctor);
        c1.addView(Ui.label(this, p, L.p("اسم المريض — اختياري", "Patient name — optional")));
        etPatient = Ui.field(this, p, L.p("لمن هذا الموعد؟", "Who is this appointment for?"));
        etPatient.setText(a.patient);
        c1.addView(etPatient);
        c1.addView(Ui.label(this, p, L.t("تاريخ وساعة المراجعة")));
        LinearLayout dr = Ui.row(this);
        tvDate = Ui.pickerField(this, p, "");
        tvDate.setOnClickListener(v -> new DatePickerDialog(this, p.dialogTheme(), (dp, y, mo, d) -> { a.y = y; a.mo = mo; a.d = d; syncAfter(); refresh(); }, a.y, a.mo, a.d).show());
        dr.addView(tvDate, Ui.lpw(1.5f));
        tvTime = Ui.pickerField(this, p, "");
        tvTime.setOnClickListener(v -> new TimePickerDialog(this, p.dialogTheme(), (tp, hh, mm) -> { a.h = hh; a.mi = mm; refresh(); }, a.h, a.mi, false).show());
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(8));
        dr.addView(tvTime, tl);
        c1.addView(dr);
        // or: "after how many days?" — e.g. the doctor said come back in 28 days
        c1.addView(Ui.label(this, p, L.p("⏳ أو اكتب بعد كم يوم المراجعة (من اليوم)", "⏳ Or type in how many days (from today)")));
        LinearLayout ar = Ui.row(this);
        etAfter = Ui.numberField(this, p, L.p("مثال: 28", "e.g. 28"), false);
        etAfter.addTextChangedListener(new OnboardingActivity.Watch(() -> {
            if (settingAfter) return;
            int n = (int) Ui.parse(etAfter, -1);
            if (n >= 0 && n <= 3650) setAfterDays(n);
        }));
        ar.addView(etAfter, Ui.lpw(1));
        Ui.add(c1, ar, 0);
        int[] quick = {7, 14, 21, 28, 30, 60, 90};
        String[] ql = new String[quick.length];
        for (int i = 0; i < quick.length; i++) ql[i] = L.p(quick[i] + " يوم", quick[i] + " d");
        Ui.add(c1, Ui.chips(this, p, ql, -1, v -> { settingAfter = true; etAfter.setText(String.valueOf(quick[v])); settingAfter = false; setAfterDays(quick[v]); }), 6);
        dayInfo = Ui.col(this);
        Ui.add(c1, dayInfo, 8);
        c1.addView(Ui.label(this, p, L.p("المراجعة السابقة — اختياري", "Previous visit — optional")));
        tvPrev = Ui.pickerField(this, p, "");
        tvPrev.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            int y = a.py > 0 ? a.py : c.get(Calendar.YEAR), mo = a.py > 0 ? a.pmo : c.get(Calendar.MONTH), d = a.py > 0 ? a.pd : c.get(Calendar.DAY_OF_MONTH);
            DatePickerDialog dlg = new DatePickerDialog(this, p.dialogTheme(), (dp, yy, mm, dd) -> { a.py = yy; a.pmo = mm; a.pd = dd; refresh(); }, y, mo, d);
            dlg.setButton(DatePickerDialog.BUTTON_NEUTRAL, L.p("مسح", "Clear"), (di, w) -> { a.py = -1; refresh(); });
            dlg.show();
        });
        c1.addView(tvPrev);
        Ui.addCard(body, c1);

        LinearLayout c2 = Ui.card(this, p);
        c2.addView(Ui.bold(this, L.t("🔔 التذكيرات"), 16, p.ink));
        c2.addView(Ui.label(this, p, L.t("ذكّرني قبل المراجعة بـ")));
        tvDays = Ui.bold(this, "", 19, p.ink);
        c2.addView(Ui.stepper(this, p, tvDays, () -> { if (a.daysBefore < 14) a.daysBefore++; refresh(); }, () -> { if (a.daysBefore > 0) a.daysBefore--; refresh(); }));
        remRow = Ui.row(this);
        remRow.setPadding(0, dp(8), 0, 0);
        remRow.addView(Ui.text(this, L.t("ساعة التذكير في كل يوم"), 14.5f, p.ink), Ui.lpw(1));
        tvRem = Ui.ghost(this, p, "");
        tvRem.setOnClickListener(v -> new TimePickerDialog(this, p.dialogTheme(), (tp, hh, mm) -> { a.remH = hh; a.remM = mm; refresh(); }, a.remH, a.remM, false).show());
        remRow.addView(tvRem);
        c2.addView(remRow);
        swMorning = Ui.toggle(this, p, L.t("ذكّرني صباح يوم المراجعة"), a.morningOn, v -> { a.morningOn = v; refresh(); });
        Ui.add(c2, swMorning, 6);
        LinearLayout mr = Ui.row(this);
        mr.addView(Ui.text(this, L.t("الساعة"), 14, p.muted), Ui.lpw(1));
        tvMorning = Ui.ghost(this, p, "");
        tvMorning.setOnClickListener(v -> new TimePickerDialog(this, p.dialogTheme(), (tp, hh, mm) -> { a.morningH = hh; a.morningM = mm; refresh(); }, a.morningH, a.morningM, false).show());
        mr.addView(tvMorning);
        c2.addView(mr);
        LinearLayout tr = Ui.row(this);
        tr.setPadding(0, dp(10), 0, 0);
        tvTone = Ui.text(this, "", 14, p.ink);
        tr.addView(tvTone, Ui.lpw(1));
        TextView ch = Ui.ghost(this, p, L.t("♪ تغيير"));
        ch.setOnClickListener(v -> chooseTone());
        tr.addView(ch);
        c2.addView(tr);
        c2.addView(Ui.label(this, p, L.t("مواعيد التذكير")));
        plan = Ui.tinted(this, Pal.withAlpha(0xFF5B6CF0, p.night ? 0x26 : 0x14), 16);
        c2.addView(plan);
        Ui.addCard(body, c2);

        LinearLayout c3 = Ui.card(this, p);
        c3.addView(Ui.bold(this, L.p("📎 ورقة المراجعة (صورة أو PDF) — اختياري", "📎 Appointment slip (photo or PDF) — optional"), 15, p.ink));
        photoBox = new FrameLayout(this);
        photoBox.setBackground(Ui.roundedStroke(p.field, dp(18), dp(2), Pal.withAlpha(p.accent, 0x66)));
        photoBox.setClipToOutline(true);
        photoBox.setOnClickListener(v -> onPhoto());
        Ui.pressable(photoBox);
        LinearLayout.LayoutParams pl = Ui.lp(Ui.MATCH, dp(170));
        pl.topMargin = dp(10);
        c3.addView(photoBox, pl);
        c3.addView(Ui.label(this, p, L.t("ملاحظات — اختياري")));
        etNotes = Ui.multiline(this, p, L.t("مثال: إحضار التحاليل، الصيام قبل الموعد…"));
        etNotes.setText(a.notes);
        c3.addView(etNotes);
        c3.addView(Ui.label(this, p, L.p("❓ أسئلة أريد طرحها على الطبيب — اختياري", "❓ Questions for the doctor — optional")));
        etQuestions = Ui.multiline(this, p, L.p("مثال: هل أستمر على الدواء؟ ما سبب الحكة ليلاً؟ (سطر لكل سؤال)", "e.g. Should I keep taking the medicine? Why the night itching? (one per line)"));
        etQuestions.setText(a.questions);
        c3.addView(etQuestions);
        c3.addView(Ui.text(this, L.p("تظهر لك في تذكير يوم المراجعة حتى لا تنساها.", "They show in the visit-day reminder so you don't forget."), 11.5f, p.muted));
        swLabs = Ui.toggle(this, p, L.p("🧪 مطلوب إجراء تحاليل قبل المراجعة (تذكير قبلها بيومين)", "🧪 Lab tests needed before the visit (reminder 2 days before)"), a.labsBefore, on -> etLabs.setVisibility(on ? View.VISIBLE : View.GONE));
        Ui.add(c3, swLabs, 10);
        etLabs = Ui.field(this, p, L.p("أي تحاليل؟ مثال: صورة دم، سكر صائم", "Which tests? e.g. CBC, fasting glucose"));
        etLabs.setText(a.labsNote);
        etLabs.setVisibility(a.labsBefore ? View.VISIBLE : View.GONE);
        c3.addView(etLabs);
        Ui.addCard(body, c3);

        LinearLayout c4 = Ui.card(this, p);
        TextView save = Ui.button(this, p, L.t("✓  حفظ المراجعة"));
        save.setOnClickListener(v -> { if (saveInternal(true)) finish(); });
        c4.addView(save);
        if (!isNew) {
            TextView test = Ui.ghost(this, p, L.t("🔔 تجربة شكل التذكير"));
            test.setOnClickListener(v -> { if (saveInternal(false)) RingService.ring(this, RingService.KIND_APPT, a.id, false, true); });
            Ui.add(c4, test, 8);
            TextView del = Ui.outline(this, p, L.t("🗑  حذف المراجعة"), p.bad);
            del.setOnClickListener(v -> Ui.dialog(this).setTitle(L.t("حذف مراجعة ") + a.clinic + L.t("؟")).setMessage(L.t("سيتم حذف الموعد وصورته وتذكيراته."))
                    .setPositiveButton(L.t("حذف"), (d, w) -> {
                        if (!a.photo.equals(origPhoto)) Files.delete(this, a.photo);
                        Store.deleteAppt(this, a.id);
                        saved = true;
                        finish();
                    }).setNegativeButton(L.t("إلغاء"), null).show());
            Ui.add(c4, del, 8);
        }
        Ui.addCard(body, c4);
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }

    /** Visit date = today + n days. */
    private void setAfterDays(int n) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, n);
        a.y = c.get(Calendar.YEAR); a.mo = c.get(Calendar.MONTH); a.d = c.get(Calendar.DAY_OF_MONTH);
        refresh();
    }

    private static final String[] WD_AR = {"الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
    private static final String[] WD_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};

    private static String wdDate(Calendar c) {
        int w = c.get(Calendar.DAY_OF_WEEK) - 1;
        return (L.en() ? WD_EN[w] : WD_AR[w]) + " " + c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1) + "/" + c.get(Calendar.YEAR);
    }

    /** The visit's weekday and date, how far away it is, and a warning if it falls on the weekend (Friday/Saturday). */
    private void renderDayInfo() {
        dayInfo.removeAllViews();
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(a.y, a.mo, a.d, 12, 0, 0);
        Calendar t = Calendar.getInstance();
        long today = Med.dayStart(t.getTimeInMillis());
        int days = (int) Math.round((Med.dayStart(c.getTimeInMillis()) - today) / (double) Med.DAY);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        boolean weekend = dow == Calendar.FRIDAY || dow == Calendar.SATURDAY;
        int tone = weekend ? p.warn : p.accent;
        LinearLayout box = Ui.tinted(this, Pal.withAlpha(tone, p.night ? 0x26 : 0x16), 16);
        String rel = days == 0 ? L.p("اليوم", "today") : days == 1 ? L.p("غداً", "tomorrow") : days > 1 ? L.p("بعد " + days + " يوم", "in " + days + " days")
                : L.p("قبل " + (-days) + " يوم", (-days) + " days ago");
        box.addView(Ui.bold(this, "📅 " + wdDate(c), 16, weekend ? p.warn : p.ink));
        box.addView(Ui.text(this, rel, 12.5f, p.muted));
        if (weekend) {
            TextView w = Ui.bold(this, L.p("⚠️ يصادف يوم " + (dow == Calendar.FRIDAY ? "جمعة" : "سبت") + " (عطلة) — عدّل الموعد أو أخبر الطبيب.",
                    "⚠️ It falls on a " + (dow == Calendar.FRIDAY ? "Friday" : "Saturday") + " (weekend) — change it or tell the doctor."), 13, p.warn);
            w.setPadding(0, dp(6), 0, 0);
            box.addView(w);
            LinearLayout br = Ui.row(this);
            Calendar before = (Calendar) c.clone();
            while (before.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY || before.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY) before.add(Calendar.DAY_OF_MONTH, -1);
            Calendar after = (Calendar) c.clone();
            while (after.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY || after.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY) after.add(Calendar.DAY_OF_MONTH, 1);
            TextView b1 = Ui.ghost(this, p, "↩ " + wdDate(before).replaceAll("/\\d{4}$", ""));
            b1.setTextSize(12.5f);
            b1.setOnClickListener(v -> { a.y = before.get(Calendar.YEAR); a.mo = before.get(Calendar.MONTH); a.d = before.get(Calendar.DAY_OF_MONTH); syncAfter(); refresh(); });
            br.addView(b1, Ui.lpw(1));
            TextView b2 = Ui.ghost(this, p, "↪ " + wdDate(after).replaceAll("/\\d{4}$", ""));
            b2.setTextSize(12.5f);
            b2.setOnClickListener(v -> { a.y = after.get(Calendar.YEAR); a.mo = after.get(Calendar.MONTH); a.d = after.get(Calendar.DAY_OF_MONTH); syncAfter(); refresh(); });
            LinearLayout.LayoutParams l2 = Ui.lpw(1);
            l2.setMarginStart(dp(8));
            br.addView(b2, l2);
            Ui.add(box, br, 8);
        }
        dayInfo.addView(box);
    }

    /** Keep the "after N days" box in step with a date picked another way. */
    private void syncAfter() {
        if (etAfter == null) return;
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(a.y, a.mo, a.d, 12, 0, 0);
        int days = (int) Math.round((Med.dayStart(c.getTimeInMillis()) - Med.dayStart(System.currentTimeMillis())) / (double) Med.DAY);
        settingAfter = true;
        etAfter.setText(days >= 0 ? String.valueOf(days) : "");
        settingAfter = false;
    }

    private void refresh() {
        long now = System.currentTimeMillis(), when = a.when();
        if (dayInfo != null) renderDayInfo();
        tvDate.setText("📅 " + Store.dateLong(when));
        tvTime.setText("⏰ " + Store.clock(when));
        tvDays.setText(a.daysBefore == 0 ? L.t("بدون تذكير مسبق") : a.daysBefore == 1 ? L.t("يوم واحد") : a.daysBefore == 2 ? L.t("يومين") : a.daysBefore <= 10 ? a.daysBefore + L.t(" أيام") : a.daysBefore + L.t(" يوماً"));
        remRow.setVisibility(a.daysBefore > 0 ? View.VISIBLE : View.GONE);
        tvRem.setText(Store.clockHM(a.remH, a.remM));
        tvMorning.setText(Store.clockHM(a.morningH, a.morningM));
        ((View) tvMorning.getParent()).setVisibility(a.morningOn ? View.VISIBLE : View.GONE);
        tvTone.setText(L.t("نغمة التذكير: ") + L.t(a.toneName));
        if (a.py > 0) {
            Calendar pc = Calendar.getInstance();
            pc.clear();
            pc.set(a.py, a.pmo, a.pd, 12, 0, 0);
            tvPrev.setText("🗓 " + Store.dateLong(pc.getTimeInMillis()));
        } else tvPrev.setText(L.p("🗓 غير محدد", "🗓 Not set"));
        plan.removeAllViews();
        int ink = p.night ? 0xFFB9C1FA : 0xFF27318A;
        for (long r : a.reminders()) {
            boolean past = r <= now;
            int d = a.daysUntil(r);
            String label = d == 0 ? L.t("يوم المراجعة") : d == 1 ? L.t("قبلها بيوم") : d == 2 ? L.t("قبلها بيومين") : L.p("قبلها بـ " + d + " أيام", d + " days before");
            TextView t = Ui.text(this, (past ? "✕  " : "🔔  ") + Store.dateShort(r) + " — " + Store.clock(r) + "  (" + label + ")" + (past ? L.t(" • فات") : ""), 13.5f, past ? p.muted : ink);
            t.setPadding(0, dp(3), 0, dp(3));
            plan.addView(t);
        }
        if (plan.getChildCount() == 0) plan.addView(Ui.text(this, L.t("لا توجد تذكيرات — زِد عدد الأيام أو فعّل تذكير الصباح"), 13, p.muted));
        if (when < now) plan.addView(Ui.bold(this, L.t("⚠️ هذا الموعد في الماضي"), 13, p.bad));
        photoBox.removeAllViews();
        Bitmap bmp = Files.isPdf(a.photo) ? null : Files.thumb(this, a.photo, 900);
        if (Files.isPdf(a.photo) && Files.exists(this, a.photo)) {
            TextView pdf = Ui.bold(this, L.p("📄 ملف PDF\nاضغط للعرض", "📄 PDF file\nTap to open"), 15, p.ink);
            pdf.setGravity(Gravity.CENTER);
            photoBox.addView(pdf, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(bmp);
            photoBox.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else {
            LinearLayout e = Ui.col(this);
            e.setGravity(Gravity.CENTER);
            TextView em = Ui.text(this, "📷", 34, p.ink);
            em.setGravity(Gravity.CENTER);
            e.addView(em);
            TextView t = Ui.bold(this, L.t("صوّر ورقة المراجعة أو اخترها من المعرض"), 13.5f, p.night ? p.accentLight : p.accentDark);
            t.setGravity(Gravity.CENTER);
            e.addView(t);
            photoBox.addView(e, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        }
    }

    private void onPhoto() {
        if (Files.isPdf(a.photo) && Files.exists(this, a.photo)) {
            Ui.dialog(this).setItems(new String[]{L.p("📄 عرض الملف", "📄 Open file"), L.p("🔄 استبدال", "🔄 Replace"), L.p("🗑 حذف", "🗑 Delete")}, (d, w) -> {
                if (w == 0) Files.openPdf(this, a.photo);
                else if (w == 1) picker.ask("appt", L.t("صورة ورقة المراجعة"), true);
                else { drop(); refresh(); }
            }).show();
            return;
        }
        if (Files.exists(this, a.photo))
            startActivityForResult(new Intent(this, PhotoActivity.class).putExtra(PhotoActivity.EXTRA_FILE, a.photo).putExtra(PhotoActivity.EXTRA_TITLE, L.t("ورقة المراجعة")), RC_VIEW);
        else picker.ask("appt", L.t("صورة ورقة المراجعة"), true);
    }

    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        if (rc == RC_VIEW) {
            if (result == PhotoActivity.RESULT_DELETE) { drop(); refresh(); }
            else if (result == PhotoActivity.RESULT_REPLACE) picker.ask("appt", L.t("صورة ورقة المراجعة"), false);
            return;
        }
        boolean scanIt = "apptscan".equals(picker.pendingKey);
        String name = picker.handle(rc, result, data);
        if (name != null) {
            drop();
            a.photo = name;
            refresh();
            if (scanIt) startScan(name);
        }
    }

    // ================================================================ smart slip reading
    private void snapshot() {
        if (etClinic == null) return;
        a.clinic = etClinic.getText().toString().trim();
        a.place = etPlace.getText().toString().trim();
        a.notes = etNotes.getText().toString().trim();
        if (etQuestions != null) { a.questions = etQuestions.getText().toString().trim(); a.labsBefore = swLabs.isChecked(); a.labsNote = etLabs.getText().toString().trim(); }
        a.doctor = etDoctor.getText().toString().trim();
        a.patient = etPatient.getText().toString().trim();
        a.doctor = etDoctor.getText().toString().trim();
        a.patient = etPatient.getText().toString().trim();
    }

    private void startScan(String file) {
        scanState.setTextColor(p.muted);
        scanState.setText(L.p("🔍 جارٍ قراءة الورقة…", "🔍 Reading the slip…"));
        if (engine != null) engine.destroy();
        engine = new OcrEngine(this, root, this);
        java.util.ArrayList<String> one = new java.util.ArrayList<>();
        one.add(file);
        engine.read(one, L.p("ورقة المراجعة", "Slip"), "ara+eng");
    }

    @Override public void onProgress(String msg) { if (scanState != null) scanState.setText("🔍 " + msg); }

    @Override
    public void onError(String msg) {
        if (engine != null) { engine.destroy(); engine = null; }
        scanState.setTextColor(p.bad);
        scanState.setText(L.p("⚠️ تعذّرت قراءة الورقة — أدخل الموعد يدوياً (الصورة محفوظة).", "⚠️ Couldn't read the slip — enter the appointment manually (file kept)."));
    }

    @Override
    public void onDone(String text) {
        if (engine != null) { engine.destroy(); engine = null; }
        ApptScan.Result r = ApptScan.parse(text);
        if (!r.any()) {
            scanState.setTextColor(p.warn);
            scanState.setText(L.p("⚠️ لم نجد موعداً واضحاً في الورقة — أدخله يدوياً. الصورة محفوظة مع الموعد.", "⚠️ No clear appointment found — enter it manually. The file is kept with the appointment."));
            return;
        }
        snapshot();
        StringBuilder found = new StringBuilder();
        if (r.hasDate()) {
            a.y = r.y; a.mo = r.mo; a.d = r.d;
            if (r.h >= 0) { a.h = r.h; a.mi = r.mi; }
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(a.y, a.mo, a.d, a.h, a.mi, 0);
            found.append("📅 ").append(Store.dateLong(c.getTimeInMillis())).append(r.h >= 0 ? " • ⏰ " + Store.clock(c.getTimeInMillis()) : L.p(" • (لم نجد الساعة)", " • (no time found)")).append('\n');
        }
        if (!r.clinic.isEmpty()) { a.clinic = r.clinic; found.append("🏥 ").append(r.clinic).append('\n'); }
        if (!r.place.isEmpty() && a.place.isEmpty()) { a.place = r.place; found.append("📍 ").append(r.place).append('\n'); }
        if (!r.doctor.isEmpty()) { a.doctor = r.doctor; found.append("👨‍⚕️ ").append(r.doctor).append('\n'); }
        if (!r.patient.isEmpty()) { a.patient = r.patient; found.append("👤 ").append(r.patient).append('\n'); }
        if (r.py > 0) {
            a.py = r.py; a.pmo = r.pmo; a.pd = r.pd;
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(r.py, r.pmo, r.pd, 12, 0, 0);
            found.append(L.p("🗓 المراجعة السابقة: ", "🗓 Previous visit: ")).append(Store.dateNum(c.getTimeInMillis())).append('\n');
        }
        // refresh the form with what was read
        etClinic.setText(a.clinic); etPlace.setText(a.place); etDoctor.setText(a.doctor); etPatient.setText(a.patient);
        refresh();
        scanState.setTextColor(p.good);
        scanState.setText(L.p("✓ تمت القراءة — راجع البيانات أدناه", "✓ Done — check the details below"));
        askReminder(found.toString().trim(), r.hasDate());
    }

    /** Asks how to be reminded, after reading a slip. */
    private void askReminder(String found, boolean hasDate) {
        LinearLayout box = Ui.col(this);
        LinearLayout fb = Ui.tinted(this, p.accentSoft, 14);
        fb.addView(Ui.text(this, found, 14, p.ink));
        box.addView(fb);
        if (!hasDate) Ui.add(box, Ui.bold(this, L.p("⚠️ لم نجد تاريخ الموعد — اختره من الحقل بعد الإغلاق.", "⚠️ No date found — pick it after closing."), 13, p.warn), 8);
        Ui.add(box, Ui.bold(this, L.p("🔔 متى نذكّرك؟", "🔔 When should we remind you?"), 15, p.ink), 14);
        String[] opts = {L.p("قبل الموعد بيوم واحد", "1 day before"), L.p("قبل الموعد بيومين", "2 days before"),
                L.p("كل يوم لمدة 3 أيام حتى يوم المراجعة", "Every day for 3 days until the visit")};
        int sel = a.daysBefore <= 1 ? 0 : a.daysBefore == 2 ? 1 : 2;
        int[] choice = {sel};
        box.addView(Ui.chips(this, p, opts, sel, i -> choice[0] = i));
        android.widget.Switch morning = Ui.toggle(this, p, L.p("وذكّرني صباح يوم المراجعة أيضاً", "Also remind me on the morning of the visit"), true, v -> { });
        Ui.add(box, morning, 8);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(Ui.padded(this, box));
        Ui.dialog(this).setTitle(L.p("🧾 ما قرأناه من الورقة", "🧾 What we read")).setView(sv)
                .setPositiveButton(L.p("✓ حفظ الموعد", "✓ Save appointment"), (d, w) -> {
                    a.daysBefore = choice[0] + 1;
                    a.morningOn = morning.isChecked();
                    refresh();
                    if (!a.clinic.isEmpty() && hasDate && saveInternal(true)) finish();
                    else { swMorning.setChecked(a.morningOn); Ui.toast(this, L.p("أكمل البيانات ثم اضغط حفظ", "Complete the details, then tap Save")); }
                })
                .setNegativeButton(L.p("تعديل أولاً", "Edit first"), (d, w) -> {
                    a.daysBefore = choice[0] + 1;
                    a.morningOn = morning.isChecked();
                    swMorning.setChecked(a.morningOn);
                    refresh();
                }).show();
    }

    private void drop() {
        if (!a.photo.isEmpty() && !a.photo.equals(origPhoto)) Files.delete(this, a.photo);
        a.photo = "";
    }

    private void chooseTone() {
        int n = Tones.BUILTIN.length, checked = -1;
        String[] items = new String[n];
        for (int i = 0; i < n; i++) { items[i] = "♪  " + L.t(Tones.BUILTIN_NAMES[i]); if (("raw:" + Tones.BUILTIN[i]).equals(a.tone)) checked = i; }
        Ui.dialog(this).setTitle(L.t("نغمة تذكير المراجعة")).setSingleChoiceItems(items, checked, (d, w) -> {
            a.tone = "raw:" + Tones.BUILTIN[w];
            a.toneName = Tones.BUILTIN_NAMES[w];
            refresh();
            stopPreview();
            preview = Tones.player(this, a.tone, true);
            if (preview != null) { preview.start(); handler.postDelayed(stopPreview, 5000); }
        }).setPositiveButton(L.t("تم"), (d, w) -> stopPreview()).setOnDismissListener(d -> stopPreview()).show();
    }

    private void stopPreview() {
        handler.removeCallbacks(stopPreview);
        if (preview != null) { try { preview.stop(); } catch (Exception ignored) { } preview.release(); preview = null; }
    }

    private boolean saveInternal(boolean announce) {
        String clinic = etClinic.getText().toString().trim();
        if (clinic.isEmpty()) { etClinic.setError(L.t("اكتب اسم العيادة")); etClinic.requestFocus(); return false; }
        a.clinic = clinic;
        a.place = etPlace.getText().toString().trim();
        a.notes = etNotes.getText().toString().trim();
        if (etQuestions != null) { a.questions = etQuestions.getText().toString().trim(); a.labsBefore = swLabs.isChecked(); a.labsNote = etLabs.getText().toString().trim(); }
        a.doctor = etDoctor.getText().toString().trim();
        a.patient = etPatient.getText().toString().trim();
        a.plan(System.currentTimeMillis());
        if (!origPhoto.isEmpty() && !origPhoto.equals(a.photo)) Files.delete(this, origPhoto);
        origPhoto = a.photo;
        Store.saveAppt(this, a);
        saved = true;
        isNew = false;
        if (announce) Ui.toast(this, a.nextAt > 0 ? L.t("✓ تم الحفظ — أول تذكير ") + Store.dateShort(a.nextAt) + " " + Store.clock(a.nextAt) : L.t("✓ تم الحفظ"));
        return true;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        picker.save(out);
        out.putString("photo", a.photo);
        out.putString("orig", origPhoto);
    }

    @Override protected void onPause() { stopPreview(); super.onPause(); }

    @Override
    protected void onDestroy() {
        if (engine != null) engine.destroy();
        if (isFinishing() && !saved && !a.photo.isEmpty() && !a.photo.equals(origPhoto)) Files.delete(this, a.photo);
        super.onDestroy();
    }
}
