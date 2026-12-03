package com.mahmoud.mhm;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** Daily urticaria (hives) diary with the weekly UAS7 score, a 4-week calendar and trigger counts. */
public class DiaryActivity extends BaseActivity {
    private long day = System.currentTimeMillis();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) day = b.getLong("day", day);
        build();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putLong("day", day); }

    private void build() {
        LinearLayout col = scrollPage(null);
        View[] h = Ui.header(this, p, L.p("📔 مفكرة الشرى", "📔 Hives diary"), L.p("الأرتكاريا • مقياس UAS7 الذي يستخدمه أطباء الجلدية", "Urticaria • the UAS7 score dermatologists use"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);
        ArrayList<Care.Day> all = Store.diary(this);
        long now = System.currentTimeMillis();

        // ---------- weekly score ----------
        int u = Care.uas7(all, now), lvl = Care.uasLevel(u);
        int[] cols = {p.good, p.good, 0xFF7BB661, p.warn, 0xFFE0703A, p.bad};
        int col1 = lvl < 0 ? p.muted : cols[lvl + 1];
        LinearLayout sc = Ui.card(this, p);
        LinearLayout sr = Ui.row(this);
        GaugeView g = new GaugeView(this).style(10, 24, 270);
        g.set(u < 0 ? 0 : u / 42f, u < 0 ? "—" : String.valueOf(u), L.p("من 42", "of 42"), Pal.blend(col1, 0xFFFFFFFF, 0.15f), Pal.darker(col1, 0.25f),
                Pal.withAlpha(col1, p.night ? 0x30 : 0x1C), col1, p.muted);
        sr.addView(g, Ui.lp(dp(110), dp(110)));
        LinearLayout st = Ui.col(this);
        st.addView(Ui.text(this, L.p("نشاط الشرى خلال آخر 7 أيام (UAS7)", "Hives activity over the last 7 days (UAS7)"), 12.5f, p.muted));
        st.addView(Ui.black(this, Care.uasLabel(u), 20, col1));
        st.addView(Ui.text(this, L.p("أيام مسجّلة: " + Care.filledDays(all, now) + " من 7", "Days logged: " + Care.filledDays(all, now) + " of 7"), 12.5f, p.muted));
        String trig = Care.topTriggers(all, 30, now);
        if (!trig.isEmpty()) st.addView(Ui.text(this, L.p("أكثر المحفّزات (30 يوماً): ", "Top triggers (30 days): ") + trig, 12.5f, p.ink));
        LinearLayout.LayoutParams stl = Ui.lpw(1);
        stl.setMarginStart(dp(12));
        sr.addView(st, stl);
        sc.addView(sr);
        // 4-week calendar strip
        Ui.add(sc, Ui.bold(this, L.p("آخر 28 يوماً", "Last 28 days"), 13, p.ink), 12);
        LinearLayout grid = Ui.col(this);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int w = 0; w < 4; w++) {
            LinearLayout r = Ui.row(this);
            for (int d = 0; d < 7; d++) {
                long t = now - (27 - (w * 7 + d)) * Med.DAY;
                Care.Day cd = Care.find(all, Care.ymd(t));
                int s = cd == null || !cd.filled() ? -1 : cd.score();
                TextView cell = Ui.bold(this, String.valueOf(Care.ymd(t) % 100), 11, s < 0 ? p.muted : 0xFFFFFFFF);
                cell.setGravity(Gravity.CENTER);
                int bgc = s < 0 ? (p.night ? 0x22FFFFFF : 0x0F000000) : s == 0 ? p.good : s <= 2 ? 0xFF7BB661 : s <= 4 ? p.warn : p.bad;
                cell.setBackground(Ui.rounded(bgc, dp(8)));
                final long tt = t;
                cell.setOnClickListener(v -> { day = tt; build(); });
                LinearLayout.LayoutParams l = Ui.lp(0, dp(30));
                l.weight = 1;
                l.setMargins(dp(2), dp(2), dp(2), dp(2));
                r.addView(cell, l);
            }
            grid.addView(r);
        }
        Ui.add(sc, grid, 6);
        sc.addView(Ui.text(this, L.p("الألوان: أخضر = بدون أعراض، أصفر = متوسط، أحمر = شديد. اضغط يوماً لتعديله.", "Green = clear, yellow = moderate, red = severe. Tap a day to edit it."), 11, p.muted));
        Ui.addCard(body, sc);

        // ---------- the selected day ----------
        int ymd = Care.ymd(day);
        Care.Day d = Care.find(all, ymd);
        if (d == null) { d = new Care.Day(); d.ymd = ymd; }
        final Care.Day cur = d;
        LinearLayout dc = Ui.card(this, p);
        LinearLayout nav = Ui.row(this);
        TextView prev = Ui.roundIcon(this, p, L.en() ? "‹" : "›", 38);
        prev.setOnClickListener(v -> { day -= Med.DAY; build(); });
        nav.addView(prev);
        TextView dt = Ui.bold(this, Store.dayName(day) + (Care.ymd(day) == Care.ymd(now) ? "" : ""), 16, p.ink);
        dt.setGravity(Gravity.CENTER);
        nav.addView(dt, Ui.lpw(1));
        TextView next = Ui.roundIcon(this, p, L.en() ? "›" : "‹", 38);
        next.setAlpha(Care.ymd(day) >= Care.ymd(now) ? 0.3f : 1f);
        next.setOnClickListener(v -> { if (Care.ymd(day) < Care.ymd(now)) { day += Med.DAY; build(); } });
        nav.addView(next);
        dc.addView(nav);

        dc.addView(Ui.label(this, p, L.p("🔴 الطفح / الحبوب (خلال 24 ساعة)", "🔴 Wheals / hives (in 24 hours)")));
        String[] wh = {L.p("لا يوجد", "None"), L.p("خفيف (أقل من 20)", "Mild (<20)"), L.p("متوسط (20–50)", "Moderate (20–50)"), L.p("شديد (أكثر من 50)", "Intense (>50)")};
        dc.addView(Ui.chips(this, p, wh, cur.wheals, v -> cur.wheals = v));
        dc.addView(Ui.label(this, p, L.p("🤚 الحكة", "🤚 Itch")));
        String[] it = {L.p("لا توجد", "None"), L.p("خفيفة", "Mild"), L.p("متوسطة ومزعجة", "Moderate, bothersome"), L.p("شديدة تمنع النوم أو العمل", "Intense, disturbs sleep/work")};
        dc.addView(Ui.chips(this, p, it, cur.itch, v -> cur.itch = v));
        CheckBox ah = new CheckBox(this);
        ah.setText(L.p("💊 أخذت مضاد الهستامين اليوم", "💊 I took my antihistamine today"));
        ah.setTextColor(p.ink);
        ah.setChecked(cur.antihist);
        Ui.add(dc, ah, 8);
        CheckBox ae = new CheckBox(this);
        ae.setText(L.p("😮 تورّم في الشفاه أو الجفون (وذمة وعائية)", "😮 Swelling of lips or eyelids (angioedema)"));
        ae.setTextColor(p.ink);
        ae.setChecked(cur.angio);
        dc.addView(ae);
        dc.addView(Ui.label(this, p, L.p("⚡ ما الذي قد يكون أثار النوبة؟ (اختياري)", "⚡ What may have triggered it? (optional)")));
        ArrayList<String> sel = new ArrayList<>();
        for (String t : cur.triggers.split("\\|")) if (!t.trim().isEmpty()) sel.add(Care.trigShow(t.trim()));
        dc.addView(multiChips(Care.triggers(), sel));
        dc.addView(Ui.label(this, p, L.p("ملاحظات", "Notes")));
        EditText notes = Ui.field(this, p, L.p("مثال: أكلت مأكولات بحرية، يوم حار…", "e.g. ate seafood, hot day…"));
        notes.setText(cur.notes);
        dc.addView(notes);
        TextView save = Ui.button(this, p, L.p("✓  حفظ اليوم", "✓  Save the day"));
        save.setOnClickListener(v -> {
            if (cur.wheals < 0 || cur.itch < 0) { Ui.toast(this, L.p("اختر درجة الطفح والحكة", "Choose the wheals and itch levels")); return; }
            cur.antihist = ah.isChecked();
            cur.angio = ae.isChecked();
            StringBuilder tb = new StringBuilder();
            for (String s : sel) tb.append(tb.length() > 0 ? "|" : "").append(Care.trigKey(s));
            cur.triggers = tb.toString();
            cur.notes = notes.getText().toString().trim();
            ArrayList<Care.Day> l = Store.diary(this);
            Care.Day old = Care.find(l, cur.ymd);
            if (old != null) l.remove(old);
            l.add(cur);
            java.util.Collections.sort(l, (x, y) -> y.ymd - x.ymd);
            Store.saveDiary(this, l);
            if (cur.angio) Ui.dialog(this).setTitle(L.p("⚠️ تورّم", "⚠️ Swelling"))
                    .setMessage(L.p("إذا صاحب التورّم صعوبة في التنفس أو البلع فاطلب الإسعاف فوراً.", "If swelling comes with trouble breathing or swallowing, call emergency services now."))
                    .setPositiveButton(L.p("فهمت", "OK"), null).show();
            Ui.toast(this, L.p("✓ تم الحفظ — درجة اليوم ", "✓ Saved — today's score ") + cur.score() + "/6");
            build();
        });
        Ui.add(dc, save, 12);
        Ui.addCard(body, dc);

        // ---------- reminder ----------
        LinearLayout rc = Ui.card(this, p);
        rc.addView(Ui.toggle(this, p, L.p("🔔 ذكّرني كل يوم الساعة 9 مساءً إن لم أسجّل", "🔔 Remind me daily at 9 pm if I haven't logged"), Extras.diaryOn(this), on -> {
            Extras.sp(this).edit().putBoolean("diary_rem", on).commit();
            Extras.scheduleDiary(this);
        }));
        rc.addView(Ui.text(this, L.p("ℹ️ UAS7 = مجموع درجات الطفح والحكة لآخر 7 أيام (0–42): 0 بدون أعراض، 1–6 مسيطر عليه، 7–15 خفيف، 16–27 متوسط، 28–42 شديد. يُضاف إلى تقرير الطبيب.",
                "ℹ️ UAS7 = sum of daily wheal + itch scores over 7 days (0–42): 0 free, 1–6 controlled, 7–15 mild, 16–27 moderate, 28–42 severe. Included in the doctor report."), 11.5f, p.muted));
        Ui.addCard(body, rc);
    }

    /** Toggle chips (multi-select). */
    private View multiChips(String[] items, ArrayList<String> sel) {
        LinearLayout wrap = Ui.col(this);
        LinearLayout row = null;
        int inRow = 0;
        for (String s : items) {
            if (row == null || inRow == 3) { row = Ui.row(this); wrap.addView(row); inRow = 0; }
            TextView t = Ui.bold(this, s, 12.5f, p.ink);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(6), dp(8), dp(6), dp(8));
            Runnable paint = () -> {
                boolean on = sel.contains(s);
                t.setBackground(Ui.rounded(on ? p.accent : p.field, dp(12)));
                t.setTextColor(on ? 0xFFFFFFFF : p.ink);
            };
            paint.run();
            t.setOnClickListener(v -> { if (sel.contains(s)) sel.remove(s); else sel.add(s); paint.run(); });
            LinearLayout.LayoutParams l = Ui.lp(0, Ui.WRAP);
            l.weight = 1;
            l.setMargins(dp(3), dp(3), dp(3), dp(3));
            row.addView(t, l);
            inRow++;
        }
        if (row != null) while (inRow++ < 3) { View sp = new View(this); LinearLayout.LayoutParams l = Ui.lp(0, 1); l.weight = 1; row.addView(sp, l); }
        return wrap;
    }
}
