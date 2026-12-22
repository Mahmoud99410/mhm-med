package com.mahmoud.mhm;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

/** Add or edit a medicine or vitamin. */
public class EditActivity extends BaseActivity implements OcrEngine.Listener {
    public static final String EXTRA_ID = "id", EXTRA_KIND = "kind", EXTRA_PRESET = "preset", EXTRA_NAME = "name";
    private static final int RC_RINGTONE = 1, RC_FILE = 2;
    private static final String[] UNITS = {"حبة", "كبسولة", "حقنة", "ملعقة", "قطرة", "ملل", "كيس", "بخة"};
    private static final int[] IV_MIN = {30, 60, 120, 180, 240, 360, 480, 720};
    private static final String[] IV_TXT = {"30 د", "1 س", "2 س", "3 س", "4 س", "6 س", "8 س", "12 س"};
    private static final int[][] PERIOD_PRESETS = {{1, Med.UNIT_WEEK}, {2, Med.UNIT_WEEK}, {3, Med.UNIT_WEEK}, {1, Med.UNIT_MONTH}, {2, Med.UNIT_MONTH}, {3, Med.UNIT_MONTH}, {6, Med.UNIT_MONTH}};
    private static final int[] WEEK_ORDER = {Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Med m;
    private boolean isNew;

    // working copy of the settings
    private int mode, count, color, color2, dailyH, dailyM, periodN, periodUnit, aY, aMo, aD, restMask, alertDays, unitIdx;
    private double perDose, perDay;
    private boolean perDayEdited, internalSet, stockManual;
    private TextView tvManualHint;
    private LinearLayout timesBox, timesSec;
    private String stockTimes = "";
    private boolean pauseWhenOut = true;
    private int stockAlertMax = -1;
    private String tone, toneName;
    private long firstDoseAt = 0;

    // views
    private EditText etName, etStrength, etNotes, etQty, etRefill, etPerDay;
    private NumberPicker npH, npM;
    private TextView tvPerDose, tvCount, tvIv, tvFirst, tvDaily, tvPeriodN, tvPeriodWords, tvAnchor, tvPTime, tvTone, tvPlay, tvSummary, tvStockInfo, tvColorName, tvAlert;
    private Switch swTwo, swResync, swSound, swVib, swStock, swActive;
    private LinearLayout secInterval, secDaily, secPeriodic, secRest, secStock, colors1, colors2, firstBlock, ivChips, pChips, unitSeg, restRow;
    private LinearLayout modeSeg;
    private PillView pillPreview;
    private EditText etGeneric;
    private boolean warnedOk;
    private String photo = "", origPhoto = "";
    private final FilePicker picker = new FilePicker(this);
    private FrameLayout photoBox, rootFrame;
    private LinearLayout suggestBox;
    private OcrEngine ocr;
    private boolean saved;
    // refill-date reminder
    private boolean refillOn;
    private int rfY, rfMo, rfD, rfEvery, rfBefore;
    private Switch swRefill;
    private LinearLayout secRefill;
    private TextView tvRefillDate, tvRefillBefore, tvRefillInfo;
    private LinearLayout rfEverySeg;
    private MediaPlayer preview;
    private final Runnable stopPreview = this::stopPreview;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int id = getIntent().getIntExtra(EXTRA_ID, -1);
        m = id >= 0 ? Store.med(this, id) : null;
        isNew = m == null;
        if (isNew) {
            m = Store.newMed(this, getIntent().getIntExtra(EXTRA_KIND, Med.KIND_MED));
            Calendar c = Calendar.getInstance();
            m.anchorY = c.get(Calendar.YEAR); m.anchorMo = c.get(Calendar.MONTH); m.anchorD = c.get(Calendar.DAY_OF_MONTH);
            String pk = getIntent().getStringExtra(EXTRA_PRESET);
            Vitamins.Preset pr = pk != null ? Vitamins.find(pk) : null;
            if (pr != null) Vitamins.apply(pr, m, m.anchorY, m.anchorMo, m.anchorD);
            String nm = getIntent().getStringExtra(EXTRA_NAME);
            if (nm != null && !nm.isEmpty()) { m.name = nm; m.mode = Med.MODE_DAILY; }
            if (m.kind == Med.KIND_VITAMIN && pr == null) { m.mode = Med.MODE_DAILY; m.unit = "حبة"; }
        }
        mode = m.mode; count = m.count; color = m.color; color2 = m.color2;
        dailyH = m.dailyH; dailyM = m.dailyM; periodN = m.periodN; periodUnit = m.periodUnit;
        if (m.anchorY == 0) { Calendar c = Calendar.getInstance(); aY = c.get(Calendar.YEAR); aMo = c.get(Calendar.MONTH); aD = c.get(Calendar.DAY_OF_MONTH); }
        else { aY = m.anchorY; aMo = m.anchorMo; aD = m.anchorD; }
        restMask = m.restMask; alertDays = m.alertDays; perDose = m.perDose; perDay = m.perDay;
        perDayEdited = !isNew && m.stockOn;
        tone = m.tone; toneName = m.toneName;
        photo = m.photo; origPhoto = m.photo;
        picker.restore(b);
        if (b != null) photo = b.getString("photo", photo);
        refillOn = m.refillOn; rfEvery = m.refillEvery; rfBefore = m.refillBefore;
        if (m.refillY > 0) { rfY = m.refillY; rfMo = m.refillMo; rfD = m.refillD; }
        else { Calendar c = Calendar.getInstance(); c.add(Calendar.DAY_OF_MONTH, 30); rfY = c.get(Calendar.YEAR); rfMo = c.get(Calendar.MONTH); rfD = c.get(Calendar.DAY_OF_MONTH); }
        unitIdx = 0;
        for (int i = 0; i < UNITS.length; i++) if (UNITS[i].equals(m.unit)) unitIdx = i;
        build();
        refresh();
    }

    private boolean vit() { return m.kind == Med.KIND_VITAMIN; }

    // ============================================================ build
    private void build() {
        FrameLayout[] rf = new FrameLayout[1];
        LinearLayout col = scrollPage(rf);
        rootFrame = rf[0];
        View[] h = Ui.header(this, p, isNew ? (vit() ? L.t("فيتامين جديد") : L.t("دواء جديد")) : (vit() ? L.t("تعديل الفيتامين") : L.t("تعديل الدواء")),
                vit() ? L.t("🌿 فيتامينات ومكمّلات") : L.t("💊 كل دواء له مواعيده ونغمته ومخزونه"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);

        // ---------------- basics ----------------
        LinearLayout c1 = Ui.card(this, p);
        c1.addView(Ui.label(this, p, vit() ? L.t("اسم الفيتامين") : L.t("اسم الدواء (الاسم التجاري)")));
        etName = Ui.field(this, p, vit() ? L.t("مثال: فيتامين د") : L.t("مثال: بنادول"));
        etName.setText(m.name);
        c1.addView(etName);
        c1.addView(Ui.label(this, p, L.t("الاسم العلمي — اختياري")));
        etGeneric = Ui.field(this, p, L.t("مثال: Paracetamol"));
        etGeneric.setText(m.generic);
        c1.addView(etGeneric);
        // who is it for? (family)
        java.util.ArrayList<Store.Person> fam = Store.family(this);
        if (!fam.isEmpty() || !m.person.isEmpty()) {
            c1.addView(Ui.label(this, p, L.p("👨‍👩‍👧 لمن هذا الدواء؟", "👨‍👩‍👧 Who is it for?")));
            java.util.ArrayList<String> who = new java.util.ArrayList<>();
            who.add(L.p("أنا", "Me"));
            for (Store.Person f : fam) who.add(f.name);
            if (!m.person.isEmpty() && !who.contains(m.person)) who.add(m.person);
            int sel = m.person.isEmpty() ? 0 : who.indexOf(m.person);
            String[] arr = who.toArray(new String[0]);
            c1.addView(Ui.chips(this, p, arr, sel, v -> m.person = v == 0 ? "" : arr[v]));
        }
        // ---- photo of the medicine ----
        c1.addView(Ui.label(this, p, L.t("📷 صورة علبة الدواء — اختياري (تسهّل التعرّف عليه)")));
        LinearLayout pr0 = Ui.row(this);
        photoBox = new FrameLayout(this);
        photoBox.setBackground(Ui.roundedStroke(p.field, dp(16), dp(2), Pal.withAlpha(p.accent, 0x66)));
        photoBox.setClipToOutline(true);
        photoBox.setOnClickListener(v -> onPhotoTap());
        Ui.pressable(photoBox);
        pr0.addView(photoBox, Ui.lp(dp(96), dp(96)));
        LinearLayout pinfo = Ui.col(this);
        pinfo.addView(Ui.text(this, L.t("صوّر العلبة وسيحاول التطبيق قراءة اسم الدواء منها لتختاره بلمسة."), 12.5f, p.muted));
        suggestBox = Ui.col(this);
        pinfo.addView(suggestBox);
        LinearLayout.LayoutParams pil = Ui.lpw(1);
        pil.setMarginStart(dp(12));
        pr0.addView(pinfo, pil);
        c1.addView(pr0);
        c1.addView(Ui.label(this, p, L.t("العيار / التركيز — اختياري")));
        etStrength = Ui.field(this, p, L.t("مثال: 500 ملغ"));
        etStrength.setText(m.strength);
        c1.addView(etStrength);
        c1.addView(Ui.label(this, p, L.t("الشكل")));
        c1.addView(Ui.chips(this, p, L.tr(UNITS), unitIdx, v -> { unitIdx = v; refresh(); }));
        c1.addView(Ui.label(this, p, L.t("الكمية في كل جرعة")));
        tvPerDose = Ui.bold(this, "", 20, p.ink);
        c1.addView(Ui.stepper(this, p, tvPerDose, () -> { perDose = Math.min(20, perDose + 0.5); refresh(); }, () -> { perDose = Math.max(0.5, perDose - 0.5); refresh(); }));
        c1.addView(Ui.label(this, p, L.t("تعليمات — اختياري")));
        etNotes = Ui.field(this, p, L.t("مثال: بعد الأكل مع كوب ماء"));
        etNotes.setText(m.notes);
        c1.addView(etNotes);
        Ui.addCard(body, c1);

        // ---------------- colour ----------------
        LinearLayout c2 = Ui.card(this, p);
        LinearLayout pr = Ui.row(this);
        pillPreview = new PillView(this);
        FrameLayout pf = new FrameLayout(this);
        pf.setBackground(Ui.oval(p.night ? p.surface2 : 0xFFEFF3F4));
        pf.addView(pillPreview, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
        pr.addView(pf, Ui.lp(dp(72), dp(72)));
        LinearLayout pt = Ui.col(this);
        pt.addView(Ui.bold(this, L.t("لون الحبة أو الكبسولة"), 15, p.ink));
        tvColorName = Ui.text(this, "", 13, p.muted);
        pt.addView(tvColorName);
        LinearLayout.LayoutParams ptl = Ui.lpw(1);
        ptl.setMarginStart(dp(12));
        pr.addView(pt, ptl);
        c2.addView(pr);
        colors1 = swatches(false);
        Ui.add(c2, colors1, 8);
        swTwo = Ui.toggle(this, p, L.t("كبسولة بلونين"), color2 >= 0, v -> {
            if (v && color2 < 0) color2 = color == 6 ? 10 : 6;
            if (!v) color2 = -1;
            refresh();
        });
        c2.addView(swTwo);
        colors2 = swatches(true);
        c2.addView(colors2);
        Ui.addCard(body, c2);

        // ---------------- schedule ----------------
        LinearLayout c3 = Ui.card(this, p);
        swActive = Ui.toggle(this, p, L.t("تفعيل التذكير بالمواعيد"), isNew || m.active, v -> refresh());
        c3.addView(swActive);
        c3.addView(Ui.label(this, p, L.t("طريقة التذكير")));
        modeSeg = Ui.segmented(this, p, new String[]{L.t("كل عدة ساعات"), L.t("مرة يومياً"), L.t("أسبوعي / شهري")}, mode, v -> { mode = v; hideKb(); refresh(); });
        c3.addView(modeSeg);

        // interval
        secInterval = Ui.col(this);
        LinearLayout ivTitle = Ui.row(this);
        ivTitle.addView(Ui.label(this, p, L.t("التنبيه كل")), Ui.lpw(1));
        tvIv = Ui.black(this, "", 17, p.accent);
        ivTitle.addView(tvIv);
        secInterval.addView(ivTitle);
        LinearLayout pick = Ui.row(this);
        pick.setGravity(Gravity.CENTER);
        pick.setBackground(Ui.rounded(p.accentSoft, dp(18)));
        npH = new NumberPicker(this);
        npM = new NumberPicker(this);
        npH.setMinValue(0); npH.setMaxValue(24);
        npM.setMinValue(0); npM.setMaxValue(59);
        NumberPicker.Formatter two = v -> String.format(Locale.US, "%02d", v);
        npH.setFormatter(two);
        npM.setFormatter(two);
        npH.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        npM.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        if (Build.VERSION.SDK_INT >= 29) { npH.setTextColor(p.ink); npM.setTextColor(p.ink); npH.setTextSize(dp(22)); npM.setTextSize(dp(22)); }
        npH.setValue(Math.min(24, m.interval / 60));
        npM.setValue(m.interval % 60);
        npH.setOnValueChangedListener((x, o, n) -> refresh());
        npM.setOnValueChangedListener((x, o, n) -> refresh());
        pick.addView(npH, Ui.lp(dp(70), dp(130)));
        pick.addView(Ui.bold(this, L.t(" ساعة    "), 14, p.night ? p.accentLight : p.accentDark));
        pick.addView(npM, Ui.lp(dp(70), dp(130)));
        pick.addView(Ui.bold(this, L.t(" دقيقة"), 14, p.night ? p.accentLight : p.accentDark));
        secInterval.addView(pick);
        ivChips = Ui.row(this);
        android.widget.HorizontalScrollView hs = Ui.chips(this, p, L.tr(IV_TXT), -1, v -> { npH.setValue(IV_MIN[v] / 60); npM.setValue(IV_MIN[v] % 60); refresh(); });
        ivChips = (LinearLayout) hs.getChildAt(0);
        Ui.add(secInterval, hs, 10);
        secInterval.addView(Ui.label(this, p, L.t("عدد مرات التنبيه خلال اليوم (بعد الجرعة الأولى)")));
        tvCount = Ui.bold(this, "", 20, p.ink);
        secInterval.addView(Ui.stepper(this, p, tvCount, () -> { if (count < 48) count++; refresh(); }, () -> { if (count > 1) count--; refresh(); }));
        firstBlock = Ui.col(this);
        firstBlock.addView(Ui.label(this, p, L.t("وقت الجرعة الأولى")));
        tvFirst = Ui.pickerField(this, p, "");
        tvFirst.setOnClickListener(v -> pickFirst());
        firstBlock.addView(tvFirst);
        secInterval.addView(firstBlock);
        swResync = Ui.toggle(this, p, L.t("ضبط المواعيد حسب وقت أخذ الجرعة"), m.resync, v -> refresh());
        Ui.add(secInterval, swResync, 8);
        c3.addView(secInterval);

        // daily
        secDaily = Ui.col(this);
        secDaily.addView(Ui.label(this, p, L.t("ساعة الجرعة اليومية")));
        tvDaily = Ui.pickerField(this, p, "");
        tvDaily.setTextSize(22);
        tvDaily.setMinHeight(dp(64));
        tvDaily.setOnClickListener(v -> pickDaily());
        secDaily.addView(tvDaily);
        c3.addView(secDaily);

        // periodic
        secPeriodic = Ui.col(this);
        LinearLayout ptRow = Ui.row(this);
        ptRow.addView(Ui.label(this, p, L.t("يؤخذ")), Ui.lpw(1));
        tvPeriodWords = Ui.black(this, "", 16, p.accent);
        ptRow.addView(tvPeriodWords);
        secPeriodic.addView(ptRow);
        String[] pw = new String[PERIOD_PRESETS.length];
        for (int i = 0; i < pw.length; i++) pw[i] = Store.periodWords(PERIOD_PRESETS[i][0], PERIOD_PRESETS[i][1]);
        android.widget.HorizontalScrollView phs = Ui.chips(this, p, pw, -1, v -> { periodN = PERIOD_PRESETS[v][0]; periodUnit = PERIOD_PRESETS[v][1]; refresh(); });
        pChips = (LinearLayout) phs.getChildAt(0);
        secPeriodic.addView(phs);
        tvPeriodN = Ui.bold(this, "", 20, p.ink);
        Ui.add(secPeriodic, Ui.stepper(this, p, tvPeriodN, () -> { if (periodN < 99) periodN++; refresh(); }, () -> { if (periodN > 1) periodN--; refresh(); }), 10);
        unitSeg = Ui.segmented(this, p, new String[]{L.t("أيام"), L.t("أسابيع"), L.t("أشهر")}, periodUnit, v -> { periodUnit = v; refresh(); });
        Ui.add(secPeriodic, unitSeg, 8);
        secPeriodic.addView(Ui.label(this, p, L.t("تاريخ الجرعة الأولى (أو آخر جرعة أخذتها)")));
        LinearLayout ar = Ui.row(this);
        tvAnchor = Ui.pickerField(this, p, "");
        tvAnchor.setOnClickListener(v -> new DatePickerDialog(this, p.dialogTheme(), (dp, y, mo, d) -> { aY = y; aMo = mo; aD = d; refresh(); }, aY, aMo, aD).show());
        ar.addView(tvAnchor, Ui.lpw(1.5f));
        tvPTime = Ui.pickerField(this, p, "");
        tvPTime.setOnClickListener(v -> pickDaily());
        LinearLayout.LayoutParams ptl2 = Ui.lpw(1);
        ptl2.setMarginStart(dp(8));
        ar.addView(tvPTime, ptl2);
        secPeriodic.addView(ar);
        c3.addView(secPeriodic);

        // rest days
        secRest = Ui.col(this);
        secRest.addView(Ui.label(this, p, L.t("😌 أيام الاستراحة من الدواء كل أسبوع — اختياري")));
        restRow = Ui.row(this);
        for (int d : WEEK_ORDER) {
            final int day = d;
            TextView t = Ui.bold(this, (L.en() ? L.t(Store.WEEKDAYS[d]).substring(0, 3) : Store.WEEKDAYS[d].replace("ال", "")), 12, p.ink);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(40));
            t.setOnClickListener(v -> { restMask ^= (1 << day); refresh(); });
            Ui.pressable(t);
            LinearLayout.LayoutParams l = Ui.lpw(1);
            l.setMargins(dp(2), 0, dp(2), 0);
            restRow.addView(t, l);
        }
        secRest.addView(restRow);
        TextView rh = Ui.text(this, L.t("في أيام الاستراحة لا يرن التذكير اليومي ولا يُخصم شيء من المخزون."), 12, p.muted);
        rh.setPadding(dp(2), dp(6), dp(2), 0);
        secRest.addView(rh);
        c3.addView(secRest);
        Ui.addCard(body, c3);

        // ---------------- stock ----------------
        LinearLayout c4 = Ui.card(this, p);
        swStock = Ui.toggle(this, p, L.t("📦 تتبّع الكمية والتنبيه قبل النفاد"), isNew || m.stockOn, v -> refresh());
        c4.addView(swStock);
        secStock = Ui.col(this);
        stockManual = m.stockManual;
        secStock.addView(Ui.label(this, p, L.p("طريقة حساب المتبقي", "How the remaining amount is counted")));
        secStock.addView(Ui.segmented(this, p, new String[]{L.p("⏱ تلقائي حسب الجدول", "⏱ Automatic (schedule)"), L.p("✍️ يدوي بما أسجّله", "✍️ Manual (what I log)")},
                stockManual ? 1 : 0, v -> { stockManual = v == 1; refresh(); }));
        tvManualHint = Ui.text(this, "", 12, p.muted);
        tvManualHint.setPadding(dp(2), dp(6), dp(2), 0);
        secStock.addView(tvManualHint);
        long now = System.currentTimeMillis();
        LinearLayout q = Ui.row(this);
        LinearLayout qa = Ui.col(this), qb = Ui.col(this);
        qa.addView(Ui.label(this, p, L.t("الكمية المتوفرة الآن")));
        etQty = Ui.numberField(this, p, "30", true);
        etQty.setText(m.stockOn ? Ui.num(Math.round(m.remaining(now) * 2) / 2.0) : "");
        qa.addView(etQty);
        qb.addView(Ui.label(this, p, L.t("الكمية الشهرية (عند التجديد)")));
        etRefill = Ui.numberField(this, p, "30", true);
        etRefill.setText(Ui.num(m.refillQty));
        qb.addView(etRefill);
        q.addView(qa, Ui.lpw(1));
        View g = new View(this);
        q.addView(g, Ui.lp(dp(10), 1));
        q.addView(qb, Ui.lpw(1));
        secStock.addView(q);
        secStock.addView(Ui.label(this, p, L.t("كم تأخذ في اليوم؟ (العدد الكلي)")));
        etPerDay = Ui.numberField(this, p, "1", true);
        etPerDay.setText(Ui.num(perDay));
        etPerDay.addTextChangedListener(new OnboardingActivity.Watch(() -> { if (!internalSet) perDayEdited = true; refreshStockInfo(); }));
        etQty.addTextChangedListener(new OnboardingActivity.Watch(this::refreshStockInfo));
        secStock.addView(etPerDay);
        // the times of day each dose is taken: the stock goes down at these times (even with no reminder)
        stockTimes = m.stockTimes == null ? "" : m.stockTimes;
        timesSec = Ui.col(this);
        timesSec.addView(Ui.label(this, p, L.p("⏰ أوقات أخذ الدواء (يُخصم المخزون عندها)", "⏰ Dose times (the stock goes down at these times)")));
        timesBox = Ui.col(this);
        timesSec.addView(timesBox);
        secStock.addView(timesSec);
        secStock.addView(Ui.label(this, p, L.t("نبّهني قبل النفاد بـ")));
        tvAlert = Ui.bold(this, "", 20, p.ink);
        secStock.addView(Ui.stepper(this, p, tvAlert, () -> { if (alertDays < 30) alertDays++; refresh(); }, () -> { if (alertDays > 1) alertDays--; refresh(); }));
        // how many run-out alerts, and whether dose reminders pause when nothing is left
        pauseWhenOut = m.pauseWhenOut;
        stockAlertMax = m.stockAlertMax;
        secStock.addView(Ui.label(this, p, L.p("🔔 تنبيهات النفاد — كم مرة؟", "🔔 Run-out alerts — how many?")));
        final int[] alertVals = {0, 1, 3, 5, -1};
        int sel = 4;
        for (int i = 0; i < alertVals.length; i++) if (alertVals[i] == stockAlertMax) sel = i;
        secStock.addView(Ui.chips(this, p, new String[]{L.p("🔕 إيقاف", "🔕 Off"), L.p("مرة واحدة", "Once"), L.p("3 مرات", "3 times"), L.p("5 مرات", "5 times"), L.p("كل يوم حتى التجديد", "Daily until refilled")},
                sel, v -> stockAlertMax = alertVals[v]));
        TextView ah = Ui.text(this, L.p("تنبيه واحد في اليوم كحد أقصى، ويبدأ العد من جديد بعد كل تجديد.", "At most one alert a day; the count restarts after each refill."), 11.5f, p.muted);
        ah.setPadding(dp(2), dp(4), dp(2), 0);
        secStock.addView(ah);
        Ui.add(secStock, Ui.toggle(this, p, L.p("⏸ إيقاف تذكير الجرعات عند نفاد الكمية (يعود بعد التجديد)", "⏸ Pause dose reminders when out of stock (resume after refill)"), pauseWhenOut, v -> pauseWhenOut = v), 8);
        LinearLayout si = Ui.tinted(this, p.accentSoft, 16);
        tvStockInfo = Ui.bold(this, "", 13.5f, p.night ? p.accentLight : p.accentDark);
        si.addView(tvStockInfo);
        Ui.add(secStock, si, 12);
        c4.addView(secStock);
        Ui.addCard(body, c4);

        // ---------------- pickup / purchase date reminder ----------------
        LinearLayout c4b = Ui.card(this, p);
        swRefill = Ui.toggle(this, p, L.t("🗓 تذكير بموعد إحضار الدواء"), refillOn, v -> { refillOn = v; refresh(); });
        c4b.addView(swRefill);
        c4b.addView(Ui.text(this, L.t("يذكّرك قبل موعد شراء الدواء أو استلامه من الصيدلية — حتى لو لم يكن الدواء موجوداً عندك الآن."), 12.5f, p.muted));
        secRefill = Ui.col(this);
        secRefill.addView(Ui.label(this, p, L.t("موعد الإحضار القادم")));
        tvRefillDate = Ui.pickerField(this, p, "");
        tvRefillDate.setOnClickListener(v -> new DatePickerDialog(this, p.dialogTheme(), (dp, y, mo, d) -> { rfY = y; rfMo = mo; rfD = d; refresh(); }, rfY, rfMo, rfD).show());
        secRefill.addView(tvRefillDate);
        secRefill.addView(Ui.label(this, p, L.t("يتكرر")));
        int everySel = rfEvery <= 0 ? 0 : Math.min(rfEvery, 3);
        rfEverySeg = Ui.segmented(this, p, new String[]{L.t("مرة واحدة"), L.t("كل شهر"), L.t("كل شهرين"), L.t("كل 3 أشهر")}, everySel, v -> { rfEvery = v; refresh(); });
        secRefill.addView(rfEverySeg);
        secRefill.addView(Ui.label(this, p, L.t("ذكّرني قبله بـ")));
        tvRefillBefore = Ui.bold(this, "", 20, p.ink);
        secRefill.addView(Ui.stepper(this, p, tvRefillBefore, () -> { if (rfBefore < 14) rfBefore++; refresh(); }, () -> { if (rfBefore > 0) rfBefore--; refresh(); }));
        LinearLayout ri = Ui.tinted(this, p.accentSoft, 16);
        tvRefillInfo = Ui.bold(this, "", 13.5f, p.night ? p.accentLight : p.accentDark);
        ri.addView(tvRefillInfo);
        Ui.add(secRefill, ri, 10);
        c4b.addView(secRefill);
        Ui.addCard(body, c4b);

        // ---------------- tone ----------------
        LinearLayout c5 = Ui.card(this, p);
        c5.addView(Ui.bold(this, L.t("🔔 نغمة التنبيه"), 15, p.ink));
        LinearLayout tr = Ui.row(this);
        tr.setBackground(Ui.ripple(Ui.roundedStroke(p.field, dp(16), dp(1), p.line), Pal.withAlpha(p.accent, 0x33)));
        tr.setPadding(dp(14), dp(6), dp(8), dp(6));
        tr.addView(Ui.bold(this, "♪", 20, p.accent));
        tvTone = Ui.bold(this, "", 15, p.ink);
        LinearLayout.LayoutParams ttl = Ui.lpw(1);
        ttl.setMarginStart(dp(10));
        tr.addView(tvTone, ttl);
        tvPlay = Ui.roundIcon(this, p, "▶", 42);
        tvPlay.setOnClickListener(v -> { if (preview != null) stopPreview(); else playPreview(); });
        tr.addView(tvPlay);
        tr.setOnClickListener(v -> chooseTone());
        Ui.add(c5, tr, 8);
        swSound = Ui.toggle(this, p, L.t("تشغيل النغمة"), m.sound, null);
        swVib = Ui.toggle(this, p, L.t("اهتزاز"), m.vibrate, null);
        c5.addView(swSound);
        c5.addView(swVib);
        Ui.addCard(body, c5);

        // ---------------- summary & save ----------------
        LinearLayout c6 = Ui.card(this, p);
        LinearLayout sb = Ui.tinted(this, p.accentSoft, 16);
        tvSummary = Ui.text(this, "", 13.5f, p.night ? p.accentLight : p.accentDark);
        sb.addView(tvSummary);
        c6.addView(sb);
        TextView save = Ui.button(this, p, L.t("✓  حفظ"));
        save.setOnClickListener(v -> save());
        Ui.add(c6, save, 14);
        if (!isNew) {
            TextView del = Ui.outline(this, p, L.t("🗑  حذف ") + (vit() ? L.t("الفيتامين") : L.t("الدواء")), p.bad);
            del.setOnClickListener(v -> Ui.dialog(this).setTitle(L.t("حذف ") + m.title() + L.t("؟")).setMessage(L.t("سيتم حذفه وإلغاء جميع تنبيهاته."))
                    .setPositiveButton(L.t("حذف"), (d, w) -> { saved = true; Store.deleteMed(this, m.id); finish(); }).setNegativeButton(L.t("إلغاء"), null).show());
            Ui.add(c6, del, 10);
        }
        Ui.addCard(body, c6);
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }

    private LinearLayout swatches(boolean second) {
        LinearLayout box = Ui.col(this);
        LinearLayout row = null;
        for (int i = 0; i < Store.PALETTE.length; i++) {
            if (i % 5 == 0) {
                row = Ui.row(this);
                box.addView(row, Ui.lp(Ui.MATCH, dp(52)));
            }
            final int idx = i;
            View f = new View(this);
            f.setTag(i);
            f.setContentDescription(L.t(Store.COLOR_NAMES[i]));
            f.setOnClickListener(v -> { if (second) color2 = idx; else color = idx; refresh(); });
            LinearLayout.LayoutParams lp = Ui.lp(0, dp(38));
            lp.weight = 1;
            lp.setMargins(dp(6), 0, dp(6), 0);
            row.addView(f, lp);
        }
        return box;
    }

    private void paint(LinearLayout box, int sel) {
        for (int r = 0; r < box.getChildCount(); r++) {
            LinearLayout row = (LinearLayout) box.getChildAt(r);
            for (int k = 0; k < row.getChildCount(); k++) {
                View f = row.getChildAt(k);
                int i = (Integer) f.getTag();
                int c = Store.PALETTE[i][0];
                GradientDrawable g = Ui.oval(c);
                boolean on = i == sel;
                if (on) g.setStroke(dp(4), p.night ? 0xFFFFFFFF : p.accent);
                else if (Store.isLight(c)) g.setStroke(dp(1), 0xFFB8BDBA);
                f.setBackground(g);
                f.setScaleX(on ? 1.15f : 1f);
                f.setScaleY(on ? 1.15f : 1f);
            }
        }
    }

    // ============================================================ refresh
    private int ivMinutes() { return npH.getValue() * 60 + npM.getValue(); }

    private void refresh() {
        long now = System.currentTimeMillis();
        tvPerDose.setText(Store.amount(perDose, UNITS[unitIdx]));
        paint(colors1, color);
        paint(colors2, color2);
        boolean two = swTwo.isChecked();
        colors2.setVisibility(two ? View.VISIBLE : View.GONE);
        pillPreview.setColors(color, two ? color2 : -1);
        tvColorName.setText(L.t(Store.COLOR_NAMES[color]) + (two && color2 >= 0 && color2 != color ? L.p(" و", " & ") + L.t(Store.COLOR_NAMES[color2]) : ""));

        boolean act = swActive.isChecked();
        modeSeg.setAlpha(act ? 1f : 0.5f);
        secInterval.setVisibility(mode == Med.MODE_INTERVAL ? View.VISIBLE : View.GONE);
        secDaily.setVisibility(mode == Med.MODE_DAILY ? View.VISIBLE : View.GONE);
        secPeriodic.setVisibility(mode == Med.MODE_PERIODIC ? View.VISIBLE : View.GONE);
        secRest.setVisibility(mode == Med.MODE_PERIODIC ? View.GONE : View.VISIBLE);

        int iv = ivMinutes();
        tvIv.setText(Store.interval(iv));
        for (int i = 0; i < ivChips.getChildCount(); i++) { if (IV_MIN[i] == iv) Ui.styleChips(ivChips, p, i); }
        boolean anyIv = false;
        for (int v : IV_MIN) if (v == iv) anyIv = true;
        if (!anyIv) Ui.styleChips(ivChips, p, -1);
        tvCount.setText(Store.times(count));
        boolean running = !isNew && m.active && m.mode == mode;
        firstBlock.setVisibility(running ? View.GONE : View.VISIBLE);
        tvFirst.setText(firstDoseAt == 0 ? L.t("⏱ الآن — عند الحفظ") : L.t("⏱ اليوم ") + Store.clock(firstDoseAt) + L.t("   (اضغط للتغيير)"));
        tvDaily.setText("⏰ " + Store.clockHM(dailyH, dailyM));
        tvPTime.setText("⏰ " + Store.clockHM(dailyH, dailyM));
        tvPeriodWords.setText(Store.periodWords(periodN, periodUnit));
        String un = periodUnit == Med.UNIT_MONTH ? (periodN == 1 ? L.t("شهر") : periodN == 2 ? L.t("شهران") : periodN <= 10 ? L.t("أشهر") : L.t("شهراً"))
                : periodUnit == Med.UNIT_WEEK ? (periodN == 1 ? L.t("أسبوع") : periodN == 2 ? L.t("أسبوعان") : periodN <= 10 ? L.t("أسابيع") : L.t("أسبوعاً"))
                : (periodN == 1 ? L.t("يوم") : periodN == 2 ? L.t("يومان") : periodN <= 10 ? L.t("أيام") : L.t("يوماً"));
        tvPeriodN.setText(periodN + " " + un);
        Ui.styleSeg(unitSeg, p, periodUnit);
        int sel = -1;
        for (int i = 0; i < PERIOD_PRESETS.length; i++) if (PERIOD_PRESETS[i][0] == periodN && PERIOD_PRESETS[i][1] == periodUnit) sel = i;
        Ui.styleChips(pChips, p, sel);
        Calendar ac = Calendar.getInstance();
        ac.clear();
        ac.set(aY, aMo, aD, dailyH, dailyM);
        tvAnchor.setText("📅 " + Store.dateShort(ac.getTimeInMillis()) + "/" + aY);
        for (int i = 0; i < restRow.getChildCount(); i++) {
            TextView t = (TextView) restRow.getChildAt(i);
            boolean on = (restMask & (1 << WEEK_ORDER[i])) != 0;
            t.setTextColor(on ? p.onAccent : p.ink);
            t.setBackground(on ? Ui.rounded(p.info, dp(12)) : Ui.roundedStroke(p.field, dp(12), dp(1), p.line));
        }
        swResync.setVisibility(mode == Med.MODE_INTERVAL ? View.VISIBLE : View.GONE);

        // stock
        secStock.setVisibility(swStock.isChecked() ? View.VISIBLE : View.GONE);
        renderTimes();
        if (!perDayEdited) {
            int customN = stockTimes.trim().isEmpty() ? 0 : preview(now).slotTimes().length;
            double auto = mode == Med.MODE_PERIODIC ? 0 : customN > 0 ? perDose * customN : mode == Med.MODE_INTERVAL ? perDose * (count + 1) : perDose;
            if (auto > 0 && etPerDay != null && Math.abs(Ui.parse(etPerDay, -1) - auto) > 1e-9) { perDay = auto; internalSet = true; etPerDay.setText(Ui.num(auto)); internalSet = false; }
        }
        tvAlert.setText(Store.days(alertDays));
        etPerDay.setVisibility(mode == Med.MODE_PERIODIC ? View.GONE : View.VISIBLE);
        refreshStockInfo();

        tvTone.setText(toneName == null || toneName.isEmpty() ? L.t("نغمة المنبّه الافتراضية") : toneName);
        // photo
        photoBox.removeAllViews();
        android.graphics.Bitmap bmp = Files.thumb(this, photo, 300);
        if (bmp != null) {
            android.widget.ImageView pv = new android.widget.ImageView(this);
            pv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            pv.setImageBitmap(bmp);
            photoBox.addView(pv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else {
            TextView cam = Ui.text(this, "📷", 30, p.ink);
            cam.setGravity(Gravity.CENTER);
            photoBox.addView(cam, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        }
        // refill-date reminder
        secRefill.setVisibility(refillOn ? View.VISIBLE : View.GONE);
        Calendar rc = Calendar.getInstance();
        rc.clear();
        rc.set(rfY, rfMo, rfD, 9, 0);
        tvRefillDate.setText("📅 " + Store.dateLong(rc.getTimeInMillis()));
        Ui.styleSeg(rfEverySeg, p, rfEvery <= 0 ? 0 : Math.min(rfEvery, 3));
        tvRefillBefore.setText(rfBefore == 0 ? L.t("في نفس اليوم") : Store.days(rfBefore));
        Calendar warn = (Calendar) rc.clone();
        warn.add(Calendar.DAY_OF_MONTH, -rfBefore);
        tvRefillInfo.setText(L.t("🔔 سنذكّرك ابتداءً من ") + Store.dateShort(warn.getTimeInMillis()) + L.t(" حتى تضغط «أحضرته»")
                + (rfEvery > 0 ? L.t("، ثم يتجدد الموعد تلقائياً ") + (rfEvery == 1 ? L.t("كل شهر") : rfEvery == 2 ? L.t("كل شهرين") : L.t("كل 3 أشهر")) : "") + ".");
        tvSummary.setText(summary(now));
    }

    private Med preview(long now) {
        Med t = new Med();
        t.mode = mode; t.interval = Math.max(1, ivMinutes()); t.count = count; t.dailyH = dailyH; t.dailyM = dailyM;
        t.periodN = periodN; t.periodUnit = periodUnit; t.anchorY = aY; t.anchorMo = aMo; t.anchorD = aD; t.restMask = mode == Med.MODE_PERIODIC ? 0 : restMask;
        t.perDose = perDose; t.perDay = Ui.parse(etPerDay, perDay); t.alertDays = alertDays;
        t.stockOn = true; t.stockQty = Ui.parse(etQty, 0); t.stockAt = now;
        t.stockManual = stockManual;
        t.stockTimes = stockTimes;
        t.cycleStart = m.cycleStart;
        return t;
    }

    /** Chips for the dose times: tap = change, ✕ = remove, «＋» = add, «تلقائي» = back to the schedule. */
    private void renderTimes() {
        if (timesBox == null) return;
        timesSec.setVisibility(stockManual || mode == Med.MODE_PERIODIC ? View.GONE : View.VISIBLE);
        timesBox.removeAllViews();
        Med t = preview(System.currentTimeMillis());
        int[] slots = t.slotTimes();
        boolean custom = !stockTimes.trim().isEmpty();
        LinearLayout row = Ui.row(this);
        int inRow = 0;
        for (int i = 0; i < slots.length; i++) {
            int v = slots[i];
            TextView chip = Ui.bold(this, "🕒 " + Store.clockHM(v / 60, v % 60) + (custom && slots.length > 1 ? "  ✕" : ""), 13.5f, p.night ? p.accentLight : p.accentDark);
            chip.setBackground(Ui.rounded(p.accentSoft, dp(14)));
            chip.setPadding(dp(12), dp(8), dp(12), dp(8));
            chip.setOnClickListener(x -> new TimePickerDialog(this, p.dialogTheme(), (tp, hh, mm) -> {
                setTimes(replace(slots, v, hh * 60 + mm));
            }, v / 60, v % 60, false).show());
            if (custom && slots.length > 1) chip.setOnLongClickListener(x -> { setTimes(replace(slots, v, -1)); return true; });
            LinearLayout.LayoutParams cl = Ui.lp(Ui.WRAP, Ui.WRAP);
            cl.setMarginEnd(dp(6));
            row.addView(chip, cl);
            if (++inRow == 3) { Ui.add(timesBox, row, 6); row = Ui.row(this); inRow = 0; }
        }
        TextView add = Ui.bold(this, L.p("＋ وقت", "＋ Time"), 13.5f, p.accent);
        add.setPadding(dp(12), dp(8), dp(12), dp(8));
        add.setOnClickListener(x -> new TimePickerDialog(this, p.dialogTheme(), (tp, hh, mm) -> {
            int[] n = java.util.Arrays.copyOf(slots, slots.length + 1);
            n[slots.length] = hh * 60 + mm;
            setTimes(n);
        }, 20, 0, false).show());
        row.addView(add);
        Ui.add(timesBox, row, 6);
        String hint = L.p("المثال: صباحاً ومساءً ← أضف وقتين. يُخصم ", "e.g. morning and evening → add two times. ")
                + L.p(Ui.num(Math.round(t.slotAmount() * 100) / 100.0) + " " + L.t(UNITS[unitIdx]) + " في كل وقت عند حلوله، أو فور ضغطك «أخذتها» إن أخذتها مبكراً — حتى لو كان التذكير متوقفاً.",
                Ui.num(Math.round(t.slotAmount() * 100) / 100.0) + " " + L.t(UNITS[unitIdx]) + " is taken off at each time, or as soon as you tap “Taken” if earlier — even with reminders off.")
                + (custom ? L.p(" (اضغط مطولاً على وقت لحذفه)", " (long-press a time to remove it)") : "");
        TextView h = Ui.text(this, hint, 11.5f, p.muted);
        h.setPadding(dp(2), dp(4), dp(2), 0);
        timesBox.addView(h);
        if (custom) {
            TextView reset = Ui.text(this, L.p("↺ الرجوع لأوقات التذكير", "↺ Use the reminder times"), 12, p.accent);
            reset.setPadding(dp(2), dp(6), dp(2), 0);
            reset.setOnClickListener(x -> { stockTimes = ""; perDayEdited = false; refresh(); });
            timesBox.addView(reset);
        }
    }

    private static int[] replace(int[] a, int old, int nw) {
        java.util.ArrayList<Integer> l = new java.util.ArrayList<>();
        for (int v : a) if (v != old) l.add(v);
        if (nw >= 0 && !l.contains(nw)) l.add(nw);
        int[] out = new int[l.size()];
        for (int i = 0; i < out.length; i++) out[i] = l.get(i);
        return out;
    }

    private void setTimes(int[] t) {
        StringBuilder sb = new StringBuilder();
        java.util.Arrays.sort(t);
        for (int v : t) sb.append(sb.length() > 0 ? "," : "").append(v);
        stockTimes = sb.toString();
        perDayEdited = false;   // the daily total follows the number of times
        refresh();
    }

    private void refreshStockInfo() {
        if (tvStockInfo == null || etQty == null) return;
        long now = System.currentTimeMillis();
        if (tvManualHint != null) tvManualHint.setText(stockManual
                ? L.p("يُخصم من المخزون فقط ما تسجّله أنت: عند الضغط على «أخذته» في التنبيه، أو بإدخال الكمية يدوياً من بطاقة الدواء أو الشاشة الرئيسية — يعمل مع التذكير أو بدونه. يُقدَّر موعد النفاد من متوسط استهلاكك الفعلي.",
                        "Only what you record is subtracted: tapping “Taken” on an alert, or entering an amount from the medicine card or the home screen — with or without reminders. The run-out date is estimated from your real average use.")
                : L.p("تُخصم كل جرعة من المخزون في وقتها المحدد (صباحاً/مساءً…) أو فور ضغطك «أخذتها» — حتى لو كان التذكير متوقفاً.", "Each dose is taken off the stock at its time (morning/evening…) or as soon as you tap “Taken” — even with reminders off."));
        Med t = preview(now);
        String u = UNITS[unitIdx];
        if (t.stockQty <= 0) { tvStockInfo.setText(L.t("أدخل الكمية المتوفرة لحساب موعد النفاد تلقائياً")); return; }
        int d = t.daysLeft(now);
        if (d < 0) { tvStockInfo.setText(L.t("أدخل كم تأخذ في اليوم")); return; }
        long out = t.lastDay(now);
        Calendar warn = Calendar.getInstance();
        warn.setTimeInMillis(Med.dayStart(now));
        warn.add(Calendar.DAY_OF_MONTH, Math.max(0, d - alertDays));
        tvStockInfo.setText("📦 " + Ui.num(t.stockQty) + " " + L.t(u) + L.t(" تكفي ") + Store.days(d) + L.t(" — حتى ") + Store.dateShort(out)
                + L.t("\n🔔 سننبّهك ابتداءً من ") + Store.dateShort(warn.getTimeInMillis()) + (restMask != 0 && mode != Med.MODE_PERIODIC ? L.t("\n😌 أيام الاستراحة لا تُحتسب") : ""));
    }

    private String summary(long now) {
        if (!swActive.isChecked()) return L.t("التذكير بالمواعيد متوقف — سيُحفظ ") + (vit() ? L.t("الفيتامين") : L.t("الدواء")) + (swStock.isChecked() ? L.t(" مع متابعة المخزون فقط.")
                + (stockManual ? "" : L.p(" ويُخصم الاستهلاك اليومي من المخزون تلقائياً حتى بدون تذكير.", " The daily use is still subtracted from the stock automatically.")) : ".");
        Med t = preview(now);
        if (mode == Med.MODE_PERIODIC) {
            long n1 = t.nextCal(now + 30_000L), n2 = t.nextCal(n1 + 60_000L), n3 = t.nextCal(n2 + 60_000L);
            return "🔔 " + Store.periodWords(periodN, periodUnit) + L.t(" الساعة ") + Store.clockHM(dailyH, dailyM)
                    + L.t("\nالتذكير القادم: ") + Store.dateLong(n1) + L.t("\nثم: ") + Store.dateShort(n2) + L.t("، ") + Store.dateShort(n3) + " …";
        }
        if (mode == Med.MODE_DAILY) {
            long n1 = t.nextDaily(now);
            return L.t("🔔 كل يوم الساعة ") + Store.clockHM(dailyH, dailyM) + (restMask != 0 ? L.t(" ما عدا ") + Store.restLabel(restMask) : "")
                    + L.t("\nأول تذكير: ") + Store.dayName(n1) + " " + Store.clock(n1);
        }
        int iv = ivMinutes();
        if (iv <= 0) return L.t("⚠️ اختر مدة التكرار (دقيقة على الأقل).");
        boolean running = !isNew && m.active && m.mode == mode;
        if (running) return L.t("التذكير يعمل الآن. عند الحفظ يُعاد حساب الموعد القادم من آخر جرعة (") + Store.clock(m.lastDoseAt) + ") + " + Store.interval(iv) + ".";
        long start = firstDoseAt == 0 ? now : firstDoseAt;
        return (firstDoseAt == 0 ? L.t("الجرعة الأولى الآن") : L.t("الجرعة الأولى ") + Store.clock(start)) + L.t("، ثم يرنّ ") + Store.times(count)
                + L.t(" — كل ") + Store.intervalWords(iv) + L.t(".\nأول تنبيه: ") + Store.clock(start + iv * Med.MIN) + L.t("   •   آخر تنبيه: ") + Store.clock(start + (long) count * iv * Med.MIN);
    }

    // ============================================================ pickers
    private void pickFirst() {
        Calendar cal = Calendar.getInstance();
        if (firstDoseAt != 0) cal.setTimeInMillis(firstDoseAt);
        TimePickerDialog d = new TimePickerDialog(this, p.dialogTheme(), (tp, h, mi) -> {
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, mi); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            firstDoseAt = c.getTimeInMillis();
            refresh();
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false);
        d.setTitle(L.t("متى أخذت (أو ستأخذ) الجرعة الأولى؟"));
        d.setButton(TimePickerDialog.BUTTON_NEUTRAL, L.t("الآن"), (x, w) -> { firstDoseAt = 0; refresh(); });
        d.show();
    }

    private void pickDaily() {
        new TimePickerDialog(this, p.dialogTheme(), (tp, h, mi) -> { dailyH = h; dailyM = mi; refresh(); }, dailyH, dailyM, false).show();
    }

    private void chooseTone() {
        stopPreview();
        int n = Tones.BUILTIN.length, checked = -1;
        String[] items = new String[n + 2];
        for (int i = 0; i < n; i++) {
            items[i] = "♪  " + L.t(Tones.BUILTIN_NAMES[i]);
            if (("raw:" + Tones.BUILTIN[i]).equals(tone)) checked = i;
        }
        items[n] = L.t("📱  نغمات الهاتف…");
        items[n + 1] = L.t("📁  ملف صوتي من جهازك…");
        Ui.dialog(this).setTitle(L.t("اختر نغمة ") + (etName.getText().length() > 0 ? etName.getText() : ""))
                .setSingleChoiceItems(items, checked, (dlg, w) -> {
                    if (w < n) { tone = "raw:" + Tones.BUILTIN[w]; toneName = Tones.BUILTIN_NAMES[w]; refresh(); playPreview(); }
                    else if (w == n) {
                        dlg.dismiss();
                        Intent i = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
                        try { startActivityForResult(i, RC_RINGTONE); } catch (Exception e) { Ui.toast(this, L.t("تعذّر فتح نغمات الهاتف")); }
                    } else {
                        dlg.dismiss();
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
                        try { startActivityForResult(i, RC_FILE); } catch (Exception e) { Ui.toast(this, L.t("تعذّر فتح الملفات")); }
                    }
                })
                .setPositiveButton(L.t("تم"), (d, w) -> stopPreview()).setOnDismissListener(d -> stopPreview()).show();
    }

    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        String pic = picker.handle(rc, result, data);
        if (pic != null) { dropPhoto(); photo = pic; refresh(); readNames(); return; }
        if (rc == FilePicker.RC_CAMERA || rc == FilePicker.RC_GALLERY || rc == FilePicker.RC_PDF) return;
        if (result != RESULT_OK || data == null) return;
        Uri u = null;
        if (rc == RC_RINGTONE) u = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        else if (rc == RC_FILE) {
            u = data.getData();
            if (u != null) try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
        }
        if (u == null) return;
        tone = u.toString();
        toneName = Tones.titleOf(this, u);
        refresh();
        playPreview();
    }

    private void playPreview() {
        stopPreview();
        preview = Tones.player(this, tone, true);
        if (preview == null) { Ui.toast(this, L.t("تعذّر تشغيل هذه النغمة")); return; }
        preview.start();
        tvPlay.setText("■");
        handler.postDelayed(stopPreview, 6000);
    }

    private void stopPreview() {
        handler.removeCallbacks(stopPreview);
        if (preview != null) {
            try { preview.stop(); } catch (Exception ignored) { }
            preview.release();
            preview = null;
        }
        if (tvPlay != null) tvPlay.setText("▶");
    }

    // ============================================================ save
    private void save() {
        String name = etName.getText().toString().trim();
        if (name.isEmpty()) { etName.setError(L.t("اكتب الاسم")); etName.requestFocus(); return; }
        int iv = ivMinutes();
        if (mode == Med.MODE_INTERVAL && iv <= 0) { Ui.toast(this, L.t("اختر مدة التكرار أولاً")); return; }
        // interactions with other medicines, allergies and chronic conditions
        if (!warnedOk && m.kind == Med.KIND_MED) {
            java.util.ArrayList<Med> others = new java.util.ArrayList<>();
            for (Med o : Store.meds(this)) if (o.person.equals(m.person)) others.add(o);
            java.util.ArrayList<Profile.Item> prof = m.person.isEmpty() ? Store.conditions(this) : new java.util.ArrayList<>();
            java.util.ArrayList<String> w = Care.warnings(name, etGeneric.getText().toString().trim(), others, prof, isNew ? -1 : m.id);
            if (!w.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (String x : w) sb.append(x).append("\n\n");
                sb.append(L.p("ℹ️ تنبيه آلي للمساعدة فقط — استشر طبيبك أو الصيدلي.", "ℹ️ Automatic check for guidance only — ask your doctor or pharmacist."));
                Ui.dialog(this).setTitle(L.p("⚠️ انتبه قبل الحفظ", "⚠️ Check before saving")).setMessage(sb.toString())
                        .setPositiveButton(L.p("حفظ على أي حال", "Save anyway"), (d, x) -> { warnedOk = true; save(); })
                        .setNegativeButton(L.p("مراجعة", "Review"), null).show();
                return;
            }
        }
        hideKb();
        stopPreview();
        long now = System.currentTimeMillis();
        boolean wantActive = swActive.isChecked();
        boolean wasRunningSameMode = !isNew && m.active && m.mode == mode;
        boolean scheduleChanged = m.interval != iv || m.count != count || m.dailyH != dailyH || m.dailyM != dailyM
                || m.periodN != periodN || m.periodUnit != periodUnit || m.anchorY != aY || m.anchorMo != aMo || m.anchorD != aD || m.restMask != restMask;

        m.name = name;
        m.strength = etStrength.getText().toString().trim();
        m.generic = etGeneric.getText().toString().trim();
        if (!origPhoto.isEmpty() && !origPhoto.equals(photo)) Files.delete(this, origPhoto);
        m.photo = photo;
        boolean rfChanged = m.refillY != rfY || m.refillMo != rfMo || m.refillD != rfD || m.refillBefore != rfBefore;
        m.refillOn = refillOn;
        m.refillY = rfY; m.refillMo = rfMo; m.refillD = rfD; m.refillEvery = rfEvery; m.refillBefore = rfBefore;
        if (rfChanged) m.refillAlertedDay = 0;
        saved = true;
        m.notes = etNotes.getText().toString().trim();
        m.unit = UNITS[unitIdx];
        m.perDose = perDose;
        m.color = color;
        m.color2 = swTwo.isChecked() ? color2 : -1;
        m.mode = mode;
        if (mode == Med.MODE_INTERVAL) m.interval = iv;
        m.count = count;
        m.dailyH = dailyH; m.dailyM = dailyM;
        m.periodN = periodN; m.periodUnit = periodUnit;
        m.anchorY = aY; m.anchorMo = aMo; m.anchorD = aD;
        m.restMask = mode == Med.MODE_PERIODIC ? 0 : restMask;
        m.resync = swResync.isChecked();
        m.sound = swSound.isChecked();
        m.vibrate = swVib.isChecked();
        m.tone = tone; m.toneName = toneName;

        // stock
        boolean wasStock = m.stockOn;
        boolean manualChanged = m.stockManual != stockManual;
        m.stockOn = swStock.isChecked();
        m.refillQty = Math.max(0, Ui.parse(etRefill, m.refillQty));
        m.perDay = mode == Med.MODE_PERIODIC ? 0 : Math.max(0, Ui.parse(etPerDay, perDay));
        m.alertDays = alertDays;
        // tracking is optional: with no quantity entered it simply stays off
        if (m.stockOn && !wasStock && Ui.parse(etQty, 0) <= 0) m.stockOn = false;
        if (m.stockOn) {
            double entered = Ui.parse(etQty, 0);
            double current = wasStock ? m.remaining(now) : -1;
            m.stockManual = stockManual;
            m.stockTimes = stockTimes;
            m.pauseWhenOut = pauseWhenOut;
            if (m.stockAlertMax != stockAlertMax) m.stockAlertCount = 0;
            m.stockAlertMax = stockAlertMax;
            // a new schedule must not re-count the days already gone: keep the number shown and count on from here
            Med old = isNew ? null : Store.med(this, m.id);
            boolean useChanged = old == null || old.mode != m.mode || old.perDay != m.perDay || old.perDose != m.perDose || old.restMask != m.restMask
                    || !java.util.Arrays.equals(old.slotTimes(), m.slotTimes());
            if (!wasStock || manualChanged || useChanged || Math.abs(entered - Math.round(current * 2) / 2.0) > 1e-6) {
                m.stockQty = entered;
                m.stockEntered(now);
                m.stockAlertedDay = 0;
                m.stockAlertCount = 0;
            }
        }

        if (!wantActive) m.stop();
        else if (wasRunningSameMode) { if (scheduleChanged) { if (m.isCalendar()) m.start(now, now); else m.replan(now); } }
        else m.start(firstDoseAt == 0 ? now : firstDoseAt, now);
        Store.saveMed(this, m);

        String msg = L.t("✓ تم الحفظ");
        if (m.active && m.nextAt > 0) msg += L.t(" — التنبيه القادم ") + Store.dayName(m.nextAt) + " " + Store.clock(m.nextAt);
        Ui.toast(this, msg);
        finish();
    }

    // ============================================================ medicine photo + name suggestions
    private void onPhotoTap() {
        if (Files.exists(this, photo)) {
            Ui.dialog(this).setTitle(L.t("صورة الدواء")).setItems(new String[]{L.t("📷 تصوير من جديد"), L.t("🗑 حذف الصورة")}, (d, w) -> {
                if (w == 0) picker.ask("med", L.t("صورة علبة الدواء"), false);
                else { dropPhoto(); refresh(); suggestBox.removeAllViews(); }
            }).show();
        } else picker.ask("med", L.t("صورة علبة الدواء"), false);
    }

    private void dropPhoto() {
        if (!photo.isEmpty() && !photo.equals(origPhoto)) Files.delete(this, photo);
        photo = "";
    }

    private void readNames() {
        suggestBox.removeAllViews();
        TextView t = Ui.text(this, L.t("🔍 جارٍ قراءة اسم الدواء من الصورة…"), 12.5f, p.accent);
        suggestBox.addView(t);
        if (ocr != null) ocr.destroy();
        ocr = new OcrEngine(this, rootFrame, this);
        java.util.ArrayList<String> one = new java.util.ArrayList<>();
        one.add(photo);
        ocr.read(one);
    }

    @Override public void onProgress(String msg) { }

    @Override
    public void onDone(String text) {
        if (ocr != null) { ocr.destroy(); ocr = null; }
        suggestBox.removeAllViews();
        java.util.ArrayList<String> names = Labs.nameCandidates(text);
        if (names.isEmpty()) { suggestBox.addView(Ui.text(this, L.t("لم نتمكن من قراءة الاسم — اكتبه يدوياً."), 12.5f, p.muted)); return; }
        suggestBox.addView(Ui.bold(this, L.t("اضغط على الاسم لاستخدامه:"), 12.5f, p.ink));
        android.widget.HorizontalScrollView hs = Ui.chips(this, p, names.toArray(new String[0]), -1, i -> {
            String w = names.get(i);
            Ui.dialog(this).setTitle(w).setItems(new String[]{L.t("استخدامه كاسم تجاري"), L.t("استخدامه كاسم علمي")}, (d, which) -> {
                if (which == 0) etName.setText(w); else etGeneric.setText(w);
            }).show();
        });
        suggestBox.addView(hs);
    }

    @Override
    public void onError(String msg) {
        if (ocr != null) { ocr.destroy(); ocr = null; }
        suggestBox.removeAllViews();
        suggestBox.addView(Ui.text(this, L.t("تعذّرت قراءة الصورة — اكتب الاسم يدوياً."), 12.5f, p.muted));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        picker.save(out);
        out.putString("photo", photo);
    }

    @Override
    protected void onDestroy() {
        if (ocr != null) ocr.destroy();
        if (isFinishing() && !saved && !photo.isEmpty() && !photo.equals(origPhoto)) Files.delete(this, photo);
        super.onDestroy();
    }

    private void hideKb() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && etName != null) imm.hideSoftInputFromWindow(etName.getWindowToken(), 0);
    }

    @Override
    protected void onPause() { stopPreview(); super.onPause(); }
}
