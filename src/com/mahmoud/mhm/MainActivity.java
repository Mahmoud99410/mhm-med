package com.mahmoud.mhm;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;

public class MainActivity extends BaseActivity {
    public static final String EXTRA_TAB = "tab";
    public static final int TAB_HOME = 0, TAB_MEDS = 1, TAB_HEALTH = 2, TAB_APPTS = 3, TAB_FILES = 4;
    private static final String[] TAB_ICONS = {"🏠", "💊", "❤️", "🏥", "📁"};
    private static final String[] TAB_NAMES = {"الرئيسية", "أدويتي", "صحتي", "المراجعات", "ملفاتي"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    final FilePicker picker = new FilePicker(this);
    private int tab = TAB_HOME;
    int medsSeg = 0;              // 0 medicines, 1 vitamins
    private boolean setupHidden = false;
    private final HashSet<Integer> expanded = new HashSet<>();
    private final ArrayList<MedCard> cards = new ArrayList<>();
    private LinearLayout content, navBar;
    private ScrollView scroll;
    private TextView fab;
    private String signature = "";
    TextView heroCountdown;
    Med heroMed;
    final HealthTab health = new HealthTab(this);
    final ApptsTab apptsTab = new ApptsTab(this);
    final FilesTab files = new FilesTab(this);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Store.onboarded(this)) {
            startActivity(new Intent(this, OnboardingActivity.class));
            finish();
            return;
        }
        picker.restore(b);
        if (b != null) { tab = b.getInt("tab", TAB_HOME); medsSeg = b.getInt("seg", 0); files.restore(b); }
        tab = getIntent().getIntExtra(EXTRA_TAB, tab);
        RingService.ensureChannels(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        buildShell();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.hasExtra(EXTRA_TAB)) setTab(i.getIntExtra(EXTRA_TAB, TAB_HOME), true);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        picker.save(out);
        out.putInt("tab", tab);
        out.putInt("seg", medsSeg);
        files.save(out);
    }

    // =========================================================== shell
    private void buildShell() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(p.bg);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = Ui.col(this);
        content.setPadding(0, 0, 0, dp(170));
        scroll.addView(content);
        root.addView(scroll);

        LinearLayout bottom = Ui.col(this);
        fab = Ui.button(this, p, "");
        fab.setElevation(dp(8));
        LinearLayout.LayoutParams fl = Ui.lp(Ui.MATCH, dp(54));
        fl.setMargins(dp(18), 0, dp(18), dp(10));
        bottom.addView(fab, fl);
        fab.setOnClickListener(v -> onFab());

        navBar = Ui.row(this);
        navBar.setBackground(roundedTop(p.surface));
        navBar.setElevation(dp(14));
        navBar.setPadding(dp(6), dp(6), dp(6), dp(6) + navInset());
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int idx = i;
            LinearLayout t = Ui.col(this);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(6), 0, dp(6));
            TextView ic = Ui.text(this, TAB_ICONS[i], 19, p.ink);
            ic.setGravity(Gravity.CENTER);
            TextView nm = Ui.bold(this, L.t(TAB_NAMES[i]), 11, p.muted);
            nm.setGravity(Gravity.CENTER);
            t.addView(ic);
            t.addView(nm);
            t.setOnClickListener(v -> setTab(idx, true));
            Ui.pressable(t);
            navBar.addView(t, Ui.lpw(1));
        }
        bottom.addView(navBar, Ui.lp(Ui.MATCH, Ui.WRAP));
        root.addView(bottom, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));
        setContentView(root);
        getWindow().setNavigationBarColor(p.surface);
        setTab(tab, false);
    }

    private int navInset() {
        int id = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return 0 * (id > 0 ? 1 : 0);
    }

    private GradientDrawable roundedTop(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        float r = dp(26);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        if (p.night) g.setStroke(dp(1), p.line);
        return g;
    }

    void setTab(int t, boolean animate) {
        tab = t;
        for (int i = 0; i < navBar.getChildCount(); i++) {
            LinearLayout v = (LinearLayout) navBar.getChildAt(i);
            boolean on = i == t;
            ((TextView) v.getChildAt(1)).setTextColor(on ? (p.night ? p.accentLight : p.accent) : p.muted);
            v.setBackground(on ? Ui.rounded(p.accentSoft, dp(18)) : null);
            if (on && animate) Ui.bump(v.getChildAt(0));
        }
        scroll.scrollTo(0, 0);
        render(animate);
    }

    void refresh() { render(false); }

    void refreshSoon() { handler.postDelayed(this::refresh, 450); }

    void toggleExpanded(int id) {
        if (!expanded.remove(id)) expanded.add(id);
        refresh();
    }

    private void render(boolean animate) {
        Ui.motion = animate;
        content.removeAllViews();
        cards.clear();
        heroCountdown = null;
        heroMed = null;
        if (tab == TAB_HOME) buildHome();
        else if (tab == TAB_MEDS) buildMeds();
        else if (tab == TAB_HEALTH) health.build(content);
        else if (tab == TAB_APPTS) apptsTab.build(content);
        else files.build(content);
        String f = tab == TAB_HOME ? L.p("＋  قراءة ضغط", "＋  BP reading") : tab == TAB_MEDS ? (medsSeg == 0 ? L.t("＋  إضافة دواء") : L.t("＋  إضافة فيتامين آخر"))
                : tab == TAB_HEALTH ? L.t("＋  تسجيل قراءة") : tab == TAB_APPTS ? L.t("＋  إضافة مراجعة") : L.t("＋  إضافة تقرير طبي");
        fab.setText(f);
        if (animate && content.getChildCount() > 1 && content.getChildAt(1) instanceof LinearLayout) {
            LinearLayout body = (LinearLayout) content.getChildAt(1);
            for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
        }
        signature = signature();
        Ui.motion = true;
    }

    private void onFab() {
        if (tab == TAB_HOME) health.addReading();
        else if (tab == TAB_MEDS && medsSeg == 0) startActivity(new Intent(this, EditActivity.class));
        else if (tab == TAB_MEDS) startActivity(new Intent(this, EditActivity.class).putExtra(EditActivity.EXTRA_KIND, Med.KIND_VITAMIN));
        else if (tab == TAB_HEALTH) health.addReading();
        else if (tab == TAB_APPTS) startActivity(new Intent(this, ApptActivity.class));
        else startActivity(new Intent(this, ReportActivity.class));
    }

    // =========================================================== header
    /** Page header; returns the column under it (overlapping the header's rounded bottom). */
    LinearLayout header(String title, String sub, boolean showSettings) { return header(title, sub, showSettings, false); }

    LinearLayout header(String title, String sub, boolean showSettings, boolean avatar) {
        LinearLayout h = Ui.col(this);
        h.setPadding(dp(20), Ui.statusBar(this) + dp(16), dp(20), dp(54));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TR_BL, new int[]{p.accent, p.accentDark});
        float r = dp(36);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        h.setBackground(g);
        LinearLayout r1 = Ui.row(this);
        if (avatar) {
            View av = Avatar.view(this, p, 52);
            av.setBackground(Ui.oval(0x33FFFFFF));
            av.setOnClickListener(v -> picker.ask("profile", L.t("صورتك الشخصية"), false));
            LinearLayout.LayoutParams al = Ui.lp(dp(52), dp(52));
            al.setMarginEnd(dp(12));
            r1.addView(av, al);
        }
        LinearLayout tc = Ui.col(this);
        tc.addView(Ui.black(this, title, 24, 0xFFFFFFFF));
        if (sub != null && !sub.isEmpty()) tc.addView(Ui.text(this, sub, 13.5f, 0xE0FFFFFF));
        r1.addView(tc, Ui.lpw(1));
        if (showSettings) {
            TextView gear = Ui.text(this, "⚙️", 20, 0xFFFFFFFF);
            gear.setGravity(Gravity.CENTER);
            gear.setBackground(Ui.ripple(Ui.oval(0x33FFFFFF), 0x55FFFFFF));
            gear.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
            Ui.pressable(gear);
            r1.addView(gear, Ui.lp(dp(44), dp(44)));
        }
        h.addView(r1);
        content.addView(h);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(40);
        content.addView(body, bl);
        return body;
    }

    static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 5) return L.t("طابت ليلتك");
        if (h < 12) return L.t("صباح الخير");
        if (h < 18) return L.t("مساء الخير");
        return L.t("مساء الخير");
    }

    // =========================================================== HOME
    private void buildHome() {
        String fn = Store.firstName(this);
        long now = System.currentTimeMillis();
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        LinearLayout body = header(greeting() + (fn.isEmpty() ? "" : L.t("، ") + fn) + (h >= 5 && h < 18 ? " ☀️" : " 🌙"),
                Store.dateLong(now), true, true);

        View setup = setupCard();
        if (setup != null) Ui.addCard(body, setup);
        HomeView.build(this, body);
    }

    /** Opens the medicines tab with this card expanded. */
    void openMed(Med m) {
        medsSeg = m.kind == Med.KIND_VITAMIN ? 1 : 0;
        expanded.add(m.id);
        setTab(TAB_MEDS, true);
    }

    int bpColor(int level) {
        return level == 0 ? p.good : level == 1 ? p.warn : level == 2 ? 0xFFE0703A : p.bad;
    }

    private View gap() {
        View v = new View(this);
        v.setLayoutParams(Ui.lp(dp(10), 1));
        return v;
    }

    private View statTile(String emoji, String value, String label, int color) {
        LinearLayout t = Ui.card(this, p);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(dp(8), dp(12), dp(8), dp(12));
        TextView e = Ui.text(this, emoji, 18, p.ink);
        e.setGravity(Gravity.CENTER);
        t.addView(e);
        TextView v = Ui.black(this, value, 22, color);
        v.setGravity(Gravity.CENTER);
        t.addView(v);
        TextView l = Ui.text(this, label, 11.5f, p.muted);
        l.setGravity(Gravity.CENTER);
        t.addView(l);
        try { Ui.countUp(v, Double.parseDouble(value), 0, ""); } catch (Exception ignored) { }
        return t;
    }

    View vitalTile(String emoji, String title, String value, String sub, int color) {
        LinearLayout t = Ui.card(this, p);
        LinearLayout r = Ui.row(this);
        r.addView(Ui.text(this, emoji, 18, p.ink));
        TextView tt = Ui.bold(this, title, 13.5f, p.muted);
        tt.setPadding(dp(6), 0, 0, 0);
        r.addView(tt);
        t.addView(r);
        TextView v = Ui.black(this, value, 22, color);
        v.setTextDirection(View.TEXT_DIRECTION_LTR);
        v.setGravity(Gravity.START);
        Ui.add(t, v, 6);
        t.addView(Ui.text(this, sub, 12, p.muted));
        Ui.pressable(t);
        return t;
    }

    // =========================================================== MEDS
    private void buildMeds() {
        ArrayList<Med> all = Store.meds(this);
        int nMeds = 0, nVit = 0;
        for (Med m : all) if (m.kind == Med.KIND_VITAMIN) nVit++; else nMeds++;
        LinearLayout body = header(L.t("أدويتي وفيتاميناتي"), nMeds + L.t(" دواء • ") + nVit + L.t(" فيتامين"), true);
        LinearLayout segBox = Ui.col(this);
        segBox.addView(Ui.segmented(this, p, new String[]{L.t("💊 الأدوية"), L.t("🌿 الفيتامينات")}, medsSeg, v -> { medsSeg = v; render(true); }));
        int size = MedCard.sizeMode(this);
        LinearLayout sz = Ui.row(this);
        sz.setGravity(Gravity.CENTER_VERTICAL);
        sz.setPadding(0, dp(8), 0, 0);
        sz.addView(Ui.text(this, L.p("حجم العرض", "View size"), 13, p.muted), Ui.lpw(1));
        sz.addView(Ui.segmented(this, p, new String[]{L.p("☰ قائمة", "☰ List"), L.p("⊟ صغيرة", "⊟ Small"), L.p("⊞ كبيرة", "⊞ Large")}, size, v -> {
            Store.prefs(this).edit().putInt("meds_size", v).apply();
            expanded.clear();
            render(false);
        }), Ui.lp(dp(240), Ui.WRAP));
        segBox.addView(sz);
        // family filter
        ArrayList<Store.Person> fam = Store.family(this);
        ArrayList<String> people = new ArrayList<>();
        for (Med m : all) if (!m.person.isEmpty() && !people.contains(m.person)) people.add(m.person);
        for (Store.Person f : fam) if (!people.contains(f.name)) people.add(f.name);
        if (!people.isEmpty()) {
            String[] who = new String[people.size() + 2];
            who[0] = L.p("الكل", "All");
            who[1] = L.p("أنا", "Me");
            for (int i = 0; i < people.size(); i++) who[i + 2] = people.get(i);
            int sel = personFilter == null ? 0 : personFilter.isEmpty() ? 1 : Math.max(0, people.indexOf(personFilter) + 2);
            Ui.add(segBox, Ui.chips(this, p, who, sel, v -> { personFilter = v == 0 ? null : v == 1 ? "" : who[v]; render(false); }), 8);
        }
        TextView famBtn = Ui.ghost(this, p, L.p("👨‍👩‍👧 أدوية العائلة والمرافق", "👨‍👩‍👧 Family medicines & caregiver"));
        famBtn.setOnClickListener(v -> startActivity(new Intent(this, FamilyActivity.class)));
        Ui.add(segBox, famBtn, 8);
        Ui.addCard(body, wrapPlain(segBox));
        long now = System.currentTimeMillis();
        if (medsSeg == 0) {
            ArrayList<Med> meds = filter(Store.meds(this, Med.KIND_MED));
            if (meds.isEmpty()) Ui.addCard(body, empty("💊", L.t("لا توجد أدوية بعد"), L.t("أضف دواءك وحدد موعده وكميته،\nوسنذكّرك بالجرعة وقبل نفاد الدواء.")));
            addMedList(body, sortByOrder(meds));
        } else {
            ArrayList<Med> vits = filter(Store.meds(this, Med.KIND_VITAMIN));
            ArrayList<Med> activeV = new ArrayList<>();
            for (Med m : vits) if (m.active || m.preset.isEmpty()) activeV.add(m);
            if (!activeV.isEmpty()) {
                body.addView(Ui.sectionTitle(this, p, L.t("    فيتاميناتي")));
                addMedList(body, sortByOrder(activeV));
            }
            body.addView(Ui.sectionTitle(this, p, L.t("    الفيتامينات الرئيسية")));
            LinearLayout list = Ui.card(this, p);
            TextView note = Ui.text(this, L.t("فعّل التذكير لما تحتاجه. الجرعات المقترحة أمثلة شائعة — اتبع إرشادات طبيبك أو الصيدلي."), 12.5f, p.muted);
            list.addView(note);
            for (Vitamins.Preset pr : Vitamins.ALL) list.addView(presetRow(pr, now));
            Ui.addCard(body, list);
        }
    }

    /** null = everyone, "" = me, otherwise a family member's name. */
    String personFilter = null;

    private ArrayList<Med> filter(ArrayList<Med> l) {
        if (personFilter == null) return l;
        ArrayList<Med> out = new ArrayList<>();
        for (Med m : l) if (m.person.equals(personFilter)) out.add(m);
        return out;
    }

    /** Adherence: % of confirmed doses (7 and 30 days) and a 30-day calendar strip. */
    private View adherenceCard(ArrayList<Med> meds, long now) {
        LinearLayout c = Ui.card(this, p);
        int p7 = Care.adherencePct(meds, 7, now), p30 = Care.adherencePct(meds, 30, now);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.bold(this, L.p("📈 الالتزام بالأدوية", "📈 Medicine adherence"), 15.5f, p.ink), Ui.lpw(1));
        int col = p7 < 0 ? p.muted : p7 >= 90 ? p.good : p7 >= 70 ? p.warn : p.bad;
        top.addView(Ui.black(this, p7 < 0 ? "—" : p7 + "%", 22, col));
        c.addView(top);
        c.addView(Ui.text(this, L.p("آخر 7 أيام" + (p30 >= 0 ? " • آخر 30 يوماً: " + p30 + "%" : ""), "Last 7 days" + (p30 >= 0 ? " • last 30 days: " + p30 + "%" : "")), 12, p.muted));
        int[] d = Care.daily(meds, 30, now);
        LinearLayout strip = Ui.row(this);
        strip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int v : d) {
            View dot = new View(this);
            int cc = v < 0 ? (p.night ? 0x22FFFFFF : 0x12000000) : v >= 100 ? p.good : v >= 50 ? p.warn : p.bad;
            dot.setBackground(Ui.rounded(cc, dp(3)));
            LinearLayout.LayoutParams l = Ui.lp(0, dp(16));
            l.weight = 1;
            l.setMargins(dp(1), 0, dp(1), 0);
            strip.addView(dot, l);
        }
        Ui.add(c, strip, 10);
        c.addView(Ui.text(this, L.p("كل مربع يوم (الأقدم يساراً): أخضر = كل الجرعات، أصفر = بعضها، أحمر = فاتت.", "Each box is a day (oldest on the left): green = all doses, yellow = some, red = missed."), 11, p.muted));
        return c;
    }

    private View wrapPlain(View v) {
        LinearLayout l = Ui.col(this);
        l.addView(v);
        return l;
    }

    /** Medicines in the order the user dragged them into (shared with the home screen). */
    private ArrayList<Med> sortByOrder(ArrayList<Med> l) {
        String saved = Store.prefs(this).getString("home_med_order", "");
        if (saved.isEmpty()) return l;
        ArrayList<Med> out = new ArrayList<>();
        for (String id : saved.split(",")) for (Med m : l) if (String.valueOf(m.id).equals(id) && !out.contains(m)) out.add(m);
        for (Med m : l) if (!out.contains(m)) out.add(m);
        return out;
    }

    /** List mode: one card with slim rows; small/large: one card each. Either way they can be dragged to reorder. */
    private void addMedList(LinearLayout body, ArrayList<Med> meds) {
        if (meds.isEmpty()) return;
        int size = MedCard.sizeMode(this);
        LinearLayout list = Ui.col(this);
        if (size == 0) {
            LinearLayout card = Ui.card(this, p);
            card.setPadding(dp(8), dp(6), dp(8), dp(6));
            if (meds.size() > 1) {
                TextView hint = Ui.text(this, L.p("اضغط على الدواء لفتح تفاصيله • اسحب ⠿ لترتيبه", "Tap a medicine for details • drag ⠿ to reorder"), 11, p.muted);
                hint.setPadding(dp(8), dp(4), dp(8), dp(2));
                card.addView(hint);
            }
            card.addView(list);
            for (int i = 0; i < meds.size(); i++) {
                Med m = meds.get(i);
                MedCard c = new MedCard(this, p, m);
                View v;
                if (expanded.contains(m.id)) {
                    v = c.build(true);
                    v.setTag(m.id);
                    cards.add(c);
                } else v = c.buildRow(i);
                if (list.getChildCount() > 0) {
                    View div = new View(this);
                    div.setBackgroundColor(p.line);
                    div.setTag("div");
                    list.addView(div, Ui.lp(Ui.MATCH, 1));
                }
                list.addView(v);
            }
            Ui.addCard(body, card);
        } else {
            for (Med m : meds) {
                MedCard c = new MedCard(this, p, m);
                View v = c.build(expanded.contains(m.id));
                v.setTag(m.id);
                v.setOnLongClickListener(x -> { startMedDrag(v); return true; });
                LinearLayout.LayoutParams l = Ui.lp(Ui.MATCH, Ui.WRAP);
                l.bottomMargin = dp(14);
                list.addView(v, l);
                cards.add(c);
            }
            if (meds.size() > 1) {
                TextView hint = Ui.text(this, L.p("اضغط مطولاً على بطاقة واسحبها لترتيب الأدوية", "Long-press a card and drag it to reorder"), 11, p.muted);
                hint.setGravity(Gravity.CENTER);
                list.addView(hint);
            }
            body.addView(list);
        }
        enableMedDrag(list);
    }

    private void enableMedDrag(LinearLayout list) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (!(row.getTag() instanceof Integer)) continue;
            row.setOnDragListener((target, e) -> {
                View dragged = (View) e.getLocalState();
                if (dragged == null || dragged.getParent() != list) return false;
                switch (e.getAction()) {
                    case android.view.DragEvent.ACTION_DRAG_ENTERED:
                        if (target != dragged) {
                            int to = list.indexOfChild(target);
                            list.removeView(dragged);
                            list.addView(dragged, to);
                            fixDividers(list);
                        }
                        return true;
                    case android.view.DragEvent.ACTION_DRAG_ENDED:
                        dragged.setAlpha(1f);
                        if (target == dragged) saveMedOrder(list);
                        return true;
                    default: return true;
                }
            });
        }
    }

    /** Dividers between rows only (after a move they may end up next to each other). */
    private void fixDividers(LinearLayout list) {
        ArrayList<View> rows = new ArrayList<>();
        ArrayList<View> divs = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) { View v = list.getChildAt(i); if ("div".equals(v.getTag())) divs.add(v); else rows.add(v); }
        if (divs.isEmpty()) return;
        list.removeAllViews();
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0 && i - 1 < divs.size()) list.addView(divs.get(i - 1));
            list.addView(rows.get(i));
        }
    }

    private void saveMedOrder(LinearLayout list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.getChildCount(); i++) {
            Object tag = list.getChildAt(i).getTag();
            if (tag instanceof Integer) sb.append(sb.length() > 0 ? "," : "").append(tag);
        }
        String now = "," + sb + ",";
        for (String id : Store.prefs(this).getString("home_med_order", "").split(","))
            if (!id.isEmpty() && !now.contains("," + id + ",")) sb.append(",").append(id);
        Store.prefs(this).edit().putString("home_med_order", sb.toString()).apply();
    }

    void startMedDrag(View row) {
        android.content.ClipData data = android.content.ClipData.newPlainText("med", String.valueOf(row.getTag()));
        View.DragShadowBuilder shadow = new View.DragShadowBuilder(row);
        row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        row.startDragAndDrop(data, shadow, row, 0);
        row.setAlpha(0.35f);
    }

    private void addMedCard(LinearLayout body, Med m) {
        MedCard c = new MedCard(this, p, m);
        Ui.addCard(body, c.build(expanded.contains(m.id)));
        cards.add(c);
    }

    private View presetRow(Vitamins.Preset pr, long now) {
        Med existing = Store.medByPreset(this, pr.key);
        LinearLayout r = Ui.row(this);
        r.setPadding(0, dp(10), 0, dp(10));
        TextView em = Ui.text(this, pr.emoji, 20, p.ink);
        em.setGravity(Gravity.CENTER);
        em.setBackground(Ui.oval(p.accentSoft));
        r.addView(em, Ui.lp(dp(44), dp(44)));
        LinearLayout tc = Ui.col(this);
        tc.addView(Ui.bold(this, L.t(pr.name), 15, p.ink));
        String sched = pr.mode == Med.MODE_PERIODIC ? Store.periodWords(pr.periodN, pr.periodUnit) : L.t("يومياً");
        tc.addView(Ui.text(this, L.t(pr.strength) + " • " + sched + " • " + Store.clockHM(pr.hour, 0), 12.5f, p.night ? p.accentLight : p.accentDark));
        tc.addView(Ui.text(this, L.t(pr.desc), 12, p.muted));
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(12));
        r.addView(tc, tl);
        Switch sw = Ui.toggle(this, p, "", existing != null && existing.active, null);
        sw.setOnCheckedChangeListener((b, on) -> toggleVitamin(pr, on));
        r.addView(sw);
        r.setOnClickListener(v -> {
            Med ex = Store.medByPreset(this, pr.key);
            Intent i = new Intent(this, EditActivity.class);
            if (ex != null) i.putExtra(EditActivity.EXTRA_ID, ex.id);
            else i.putExtra(EditActivity.EXTRA_KIND, Med.KIND_VITAMIN).putExtra(EditActivity.EXTRA_PRESET, pr.key);
            startActivity(i);
        });
        return r;
    }

    private void toggleVitamin(Vitamins.Preset pr, boolean on) {
        Med m = Store.medByPreset(this, pr.key);
        long now = System.currentTimeMillis();
        if (on) {
            if (m == null) {
                m = Store.newMed(this, Med.KIND_VITAMIN);
                Calendar c = Calendar.getInstance();
                Vitamins.apply(pr, m, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            }
            m.start(now, now);
            Store.saveMed(this, m);
            Ui.toast(this, L.t("✓ تم تفعيل ") + pr.name + L.t(" — التذكير ") + Store.dayName(m.nextAt) + " " + Store.clock(m.nextAt) + L.t(". اضغط عليه للتعديل"));
        } else if (m != null) {
            m.stop();
            Store.saveMed(this, m);
            Ui.toast(this, L.t("تم إيقاف تذكير ") + pr.name);
        }
        handler.postDelayed(this::refresh, 250);
    }

    View empty(String emoji, String title, String text) {
        LinearLayout c = Ui.card(this, p);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(20), dp(26), dp(20), dp(26));
        TextView e = Ui.text(this, emoji, 40, p.ink);
        e.setGravity(Gravity.CENTER);
        e.setBackground(Ui.oval(p.accentSoft));
        c.addView(e, Ui.lp(dp(90), dp(90)));
        TextView t = Ui.bold(this, title, 18, p.ink);
        t.setGravity(Gravity.CENTER);
        Ui.add(c, t, 12);
        TextView s = Ui.text(this, text, 13.5f, p.muted);
        s.setGravity(Gravity.CENTER);
        c.addView(s);
        return c;
    }

    // =========================================================== setup checklist
    private View setupCard() {
        if (setupHidden) return null;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        String pkg = "package:" + getPackageName();
        LinearLayout c = Ui.card(this, p);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.bold(this, L.t("⚠️ لكي يظهر التنبيه بملء الشاشة"), 15, p.warn), Ui.lpw(1));
        TextView hide = Ui.text(this, L.t("إخفاء"), 13, p.muted);
        hide.setPadding(dp(10), dp(6), dp(4), dp(6));
        hide.setOnClickListener(v -> { setupHidden = true; refresh(); });
        top.addView(hide);
        c.addView(top);
        c.addView(Ui.text(this, L.t("فعّل هذه الأذونات مرة واحدة فقط:"), 12.5f, p.muted));
        int missing = 0;
        missing += setupRow(c, nm.areNotificationsEnabled(), L.t("السماح بالإشعارات"), () -> {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            else safeStart(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        });
        if (Build.VERSION.SDK_INT >= 31)
            missing += setupRow(c, am.canScheduleExactAlarms(), L.t("المنبهات الدقيقة"), () -> safeStart(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse(pkg))));
        missing += setupRow(c, Settings.canDrawOverlays(this), L.t("الظهور فوق التطبيقات (لفتح شاشة التنبيه كاملة)"),
                () -> safeStart(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse(pkg))));
        if (Build.VERSION.SDK_INT >= 34)
            missing += setupRow(c, nm.canUseFullScreenIntent(), L.t("التنبيه بملء الشاشة على شاشة القفل"),
                    () -> safeStart(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse(pkg))));
        missing += setupRow(c, pm.isIgnoringBatteryOptimizations(getPackageName()), L.t("استثناء التطبيق من توفير البطارية"),
                () -> safeStart(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse(pkg))));
        String brand = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.US);
        if (brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")) {
            boolean done = Store.prefs(this).getBoolean("xiaomi_popup_done", false);
            missing += setupRow(c, done, L.t("شاومي: «النوافذ المنبثقة في الخلفية» و«التشغيل التلقائي»"), () -> {
                Store.prefs(this).edit().putBoolean("xiaomi_popup_done", true).apply();
                try { startActivity(new Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", getPackageName())); }
                catch (Exception e) { safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse(pkg))); }
            });
        }
        return missing > 0 ? c : null;
    }

    private int setupRow(LinearLayout parent, boolean ok, String title, Runnable fix) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(6), 0, dp(2));
        TextView mark = Ui.bold(this, ok ? "✓" : "✕", 12, 0xFFFFFFFF);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(Ui.oval(ok ? p.good : 0xFFE0703A));
        row.addView(mark, Ui.lp(dp(22), dp(22)));
        TextView t = Ui.text(this, title, 13.5f, ok ? p.muted : p.ink);
        LinearLayout.LayoutParams tl = Ui.lpw(1);
        tl.setMarginStart(dp(10));
        row.addView(t, tl);
        if (!ok) {
            TextView b = Ui.button(this, p, L.t("تفعيل"));
            b.setTextSize(13);
            b.setMinHeight(dp(34));
            b.setOnClickListener(v -> fix.run());
            row.addView(b);
        }
        parent.addView(row);
        return ok ? 0 : 1;
    }

    void safeStart(Intent i) {
        try { startActivity(i); } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
            catch (Exception ignored) { }
        }
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] perms, int[] r) { refresh(); }

    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        if (rc == HealthTab.RC_EXPORT) {
            if (result == RESULT_OK && data != null) health.saveExport(data.getData());
            return;
        }
        boolean pickerRc = rc == FilePicker.RC_CAMERA || rc == FilePicker.RC_GALLERY || rc == FilePicker.RC_PDF;
        if (pickerRc && ("lab".equals(picker.pendingKey) || "profile".equals(picker.pendingKey))) {
            String key = picker.pendingKey;
            if ("lab".equals(key)) {
                java.util.ArrayList<String> names = picker.handleAll(rc, result, data);
                if (names != null && !names.isEmpty()) LabsView.startScan(this, names);
                return;
            }
            String name = picker.handle(rc, result, data);
            if (name == null) return;
            { Store.setProfilePhoto(this, name); Ui.toast(this, L.t("✓ تم حفظ صورتك الشخصية")); refresh(); }
            return;
        }
        if (files.onResult(rc, result, data)) refresh();
    }

    // =========================================================== lifecycle
    private String signature() {
        StringBuilder sb = new StringBuilder();
        RingService.Item h = RingService.head();
        sb.append(h != null ? h.kind + ":" + h.id : "-").append(RingService.ringing).append('|');
        for (Med m : Store.meds(this))
            sb.append(m.id).append(m.active).append(m.nextAt).append(m.nextK).append(m.log.size())
                    .append(m.log.isEmpty() ? 0 : m.log.get(m.log.size() - 1).s).append(m.stockQty).append(';');
        sb.append(System.currentTimeMillis() / Med.MIN);
        return sb.toString();
    }

    private final Runnable ticker = () -> {
        if (tab == TAB_HOME || tab == TAB_MEDS) {
            String s = signature();
            if (!s.equals(signature)) { int y = scroll.getScrollY(); render(false); scroll.post(() -> scroll.scrollTo(0, y)); }
            else {
                long now = System.currentTimeMillis();
                for (MedCard c : cards) c.tick(now);
                if (heroCountdown != null && heroMed != null) heroCountdown.setText(Store.countdown(heroMed.nextAt - now));
            }
        }
        handler.postDelayed(this.ticker, 1000);
    };

    @Override
    protected void onResume() {
        super.onResume();
        if (themeChanged()) { recreate(); return; }
        if (content == null) return;
        Store.rescheduleAll(this);
        Backup.schedule(this);
        int y = scroll.getScrollY();
        render(y == 0);
        scroll.post(() -> scroll.scrollTo(0, y));
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }
}
