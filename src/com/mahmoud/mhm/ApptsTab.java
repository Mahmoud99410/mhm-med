package com.mahmoud.mhm;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/** "المراجعات": upcoming and past clinic appointments. */
public final class ApptsTab {
    private final MainActivity a;
    ApptsTab(MainActivity a) { this.a = a; }
    private int dp(float v) { return Ui.dp(a, v); }

    void build(LinearLayout content) {
        Pal p = a.p;
        long now = System.currentTimeMillis();
        ArrayList<Appt> up = new ArrayList<>(), past = new ArrayList<>();
        for (Appt x : Store.appts(a)) (x.past(now) ? past : up).add(x);
        Collections.sort(up, (x, y) -> Long.compare(x.when(), y.when()));
        Collections.sort(past, (x, y) -> Long.compare(y.when(), x.when()));
        LinearLayout body = a.header(L.t("المراجعات"), up.isEmpty() ? L.t("تذكير قبل المراجعة بأيام وصباح يومها") : (up.size() == 1 ? L.t("مراجعة قادمة واحدة") : up.size() + L.t(" مراجعات قادمة")), true);
        if (up.isEmpty()) Ui.addCard(body, a.empty("🏥", L.t("لا توجد مراجعات"), L.t("أضف موعد مراجعة العيادة أو المستشفى،\nوسنذكّرك قبلها بأيام وصباح يوم الموعد.")));
        for (Appt x : up) Ui.addCard(body, card(x, now, false));
        if (!past.isEmpty()) {
            body.addView(Ui.sectionTitle(a, p, L.t("    مراجعات سابقة")));
            for (int i = 0; i < past.size() && i < 10; i++) Ui.addCard(body, card(past.get(i), now, true));
        }
    }

    private View card(Appt x, long now, boolean isPast) {
        Pal p = a.p;
        LinearLayout c = Ui.card(a, p);
        long when = x.when();
        int days = x.daysUntil(now);
        int accent = isPast ? 0xFF9AA3A8 : days <= 1 ? p.bad : days <= 3 ? 0xFFE0903A : 0xFF5B6CF0;
        LinearLayout r = Ui.row(a);
        LinearLayout date = Ui.col(a);
        date.setGravity(Gravity.CENTER);
        date.setBackground(Ui.gradient(accent, Pal.darker(accent, 0.3f), GradientDrawable.Orientation.TL_BR, dp(18)));
        TextView dd = Ui.black(a, new SimpleDateFormat("d", Locale.US).format(new Date(when)), 26, 0xFFFFFFFF);
        dd.setGravity(Gravity.CENTER);
        TextView mm = Ui.text(a, Store.monthName(when), 11.5f, 0xE6FFFFFF);
        mm.setGravity(Gravity.CENTER);
        date.addView(dd);
        date.addView(mm);
        r.addView(date, Ui.lp(dp(68), dp(76)));
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.bold(a, x.clinic, 17, p.ink));
        if (!x.place.isEmpty()) tc.addView(Ui.text(a, x.place, 13, p.muted));
        String who = (x.doctor.isEmpty() ? "" : "👨‍⚕️ " + x.doctor) + (x.patient.isEmpty() ? "" : (x.doctor.isEmpty() ? "" : "   ") + "👤 " + x.patient);
        if (!who.isEmpty()) tc.addView(Ui.text(a, who, 12.5f, p.muted));
        tc.addView(Ui.bold(a, "📅 " + Store.dateShort(when) + "  •  ⏰ " + Store.clock(when), 13, p.night ? 0xFF9FAAF8 : 0xFF27318A));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(12));
        r.addView(tc, tl);
        TextView badge = Ui.bold(a, isPast ? L.t("انتهت") : Appt.daysWords(days), 11.5f, isPast ? p.muted : accent);
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        badge.setBackground(Ui.rounded(Pal.withAlpha(accent, 0x22), dp(12)));
        r.addView(badge);
        c.addView(r);
        if (!isPast) {
            String plan = (x.nextAt > 0 ? L.t("🔔 التذكير القادم: ") + Store.dateShort(x.nextAt) + " " + Store.clock(x.nextAt) : L.t("🔔 لا توجد تذكيرات متبقية")) + "\n" + plan(x);
            LinearLayout pl = Ui.tinted(a, Pal.withAlpha(0xFF5B6CF0, p.night ? 0x26 : 0x14), 14);
            pl.addView(Ui.text(a, plan, 12.5f, p.night ? 0xFFB9C1FA : 0xFF27318A));
            Ui.add(c, pl, 10);
        }
        if (!x.notes.isEmpty()) Ui.add(c, Ui.text(a, "📝 " + x.notes, 12.5f, p.muted), 8);
        if (x.labsBefore) Ui.add(c, Ui.bold(a, L.p("🧪 تحاليل قبل المراجعة", "🧪 Lab tests before the visit") + (x.labsNote.isEmpty() ? "" : ": " + x.labsNote), 12.5f, p.warn), 6);
        if (!x.questions.isEmpty()) {
            TextView q = Ui.text(a, "❓ " + x.questions.replace("\n", "\n❓ "), 12.5f, p.ink);
            q.setBackground(Ui.rounded(p.accentSoft, dp(12)));
            q.setPadding(dp(10), dp(8), dp(10), dp(8));
            Ui.add(c, q, 6);
        }
        LinearLayout act = Ui.row(a);
        if (Files.exists(a, x.photo)) {
            ImageView th = new ImageView(a);
            th.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (Files.isPdf(x.photo)) th.setImageResource(android.R.drawable.ic_menu_agenda);
            else th.setImageBitmap(Files.thumb(a, x.photo, 200));
            th.setBackground(Ui.rounded(p.field, dp(12)));
            th.setClipToOutline(true);
            act.addView(th, Ui.lp(dp(64), dp(46)));
            TextView view = Ui.ghost(a, p, L.t("📄 عرض ورقة المراجعة"));
            View.OnClickListener open = v -> {
                if (Files.isPdf(x.photo)) Files.openPdf(a, x.photo);
                else a.startActivity(new Intent(a, PhotoActivity.class).putExtra(PhotoActivity.EXTRA_FILE, x.photo)
                        .putExtra(PhotoActivity.EXTRA_TITLE, L.t("ورقة مراجعة ") + x.clinic).putExtra(PhotoActivity.EXTRA_EDITABLE, false));
            };
            th.setOnClickListener(open);
            view.setOnClickListener(open);
            LinearLayout.LayoutParams vl = Ui.lpw(1);
            vl.setMarginStart(dp(8));
            act.addView(view, vl);
        } else {
            TextView add = Ui.ghost(a, p, L.t("📷 إضافة صورة الورقة"));
            add.setOnClickListener(v -> open(x.id));
            act.addView(add, Ui.lpw(1));
        }
        View ed = Ui.iconButton(a, p, R.drawable.ic_edit, 46, L.t("تعديل"));
        LinearLayout.LayoutParams el = Ui.lp(dp(46), dp(46));
        el.setMarginStart(dp(8));
        ed.setLayoutParams(el);
        ed.setOnClickListener(v -> open(x.id));
        act.addView(ed);
        Ui.add(c, act, 12);
        if (isPast) c.setAlpha(0.75f);
        return c;
    }

    static String plan(Appt x) {
        StringBuilder sb = new StringBuilder();
        if (x.daysBefore > 0) sb.append(L.t("قبلها ")).append(x.daysBefore == 1 ? L.t("بيوم") : x.daysBefore == 2 ? L.t("بيومين") : L.p("بـ " + x.daysBefore + " أيام", x.daysBefore + " days before"))
                .append(L.t(" الساعة ")).append(Store.clockHM(x.remH, x.remM));
        if (x.morningOn) sb.append(sb.length() > 0 ? " + " : "").append(L.t("صباح الموعد ")).append(Store.clockHM(x.morningH, x.morningM));
        return sb.length() == 0 ? L.t("بدون تذكير") : sb.toString();
    }

    private void open(int id) { a.startActivity(new Intent(a, ApptActivity.class).putExtra(ApptActivity.EXTRA_ID, id)); }
}
