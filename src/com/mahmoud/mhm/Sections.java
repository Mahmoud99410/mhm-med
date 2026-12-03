package com.mahmoud.mhm;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** User layout of a screen: which blocks show, their order and size (small / large). Saved per screen. */
final class Sections {
    private Sections() {}

    static final class S {
        final String id;
        boolean hidden, big;
        S(String id, boolean big, boolean hidden) { this.id = id; this.big = big; this.hidden = hidden; }
    }

    /** A screen's blocks: ids, names (shown in the editor) and defaults. */
    static final class Def {
        final String key;
        final String[] ids, names;
        final boolean[] big, hidden;
        Def(String key, String[] ids, String[] names, boolean[] big, boolean[] hidden) { this.key = key; this.ids = ids; this.names = names; this.big = big; this.hidden = hidden; }
        String name(String id) { for (int i = 0; i < ids.length; i++) if (ids[i].equals(id)) return names[i]; return id; }
    }

    static ArrayList<S> load(Context c, Def d) {
        ArrayList<S> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Store.prefs(c).getString("layout_" + d.key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String id = o.optString("id");
                boolean known = false;
                for (String k : d.ids) if (k.equals(id)) known = true;
                if (known && find(out, id) == null) out.add(new S(id, o.optBoolean("big"), o.optBoolean("hidden")));
            }
        } catch (Exception ignored) { }
        // blocks added in a newer version go where the default order puts them
        for (int i = 0; i < d.ids.length; i++) if (find(out, d.ids[i]) == null) out.add(Math.min(i, out.size()), new S(d.ids[i], d.big[i], d.hidden[i]));
        return out;
    }

    static S find(ArrayList<S> l, String id) { for (S s : l) if (s.id.equals(id)) return s; return null; }

    static void save(Context c, Def d, ArrayList<S> l) {
        JSONArray a = new JSONArray();
        try { for (S s : l) a.put(new JSONObject().put("id", s.id).put("big", s.big).put("hidden", s.hidden)); } catch (Exception ignored) { }
        Store.prefs(c).edit().putString("layout_" + d.key, a.toString()).apply();
    }

    static void reset(Context c, Def d) { Store.prefs(c).edit().remove("layout_" + d.key).apply(); }

    /** Editor: show / hide, small / large and move up / down for every block. */
    static void edit(BaseActivity a, Pal p, Def d, Runnable done) {
        ArrayList<S> l = load(a, d);
        LinearLayout box = Ui.col(a);
        ScrollView sv = new ScrollView(a);
        sv.addView(Ui.padded(a, box));
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            box.removeAllViews();
            box.addView(Ui.text(a, L.p("اختر ما يظهر وحجمه وترتيبه.", "Choose what shows, its size and order."), 12.5f, p.muted));
            for (int i = 0; i < l.size(); i++) {
                S s = l.get(i);
                final int idx = i;
                LinearLayout r = Ui.row(a);
                r.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
                CheckBox cb = new CheckBox(a);
                cb.setChecked(!s.hidden);
                cb.setText(d.name(s.id));
                cb.setTextColor(s.hidden ? p.muted : p.ink);
                cb.setOnCheckedChangeListener((v, on) -> { s.hidden = !on; fill[0].run(); });
                r.addView(cb, Ui.lpw(1));
                TextView size = Ui.bold(a, s.big ? L.p("كبير", "Large") : L.p("صغير", "Small"), 12, s.hidden ? p.muted : (p.night ? p.accentLight : p.accentDark));
                size.setGravity(Gravity.CENTER);
                size.setBackground(Ui.rounded(p.accentSoft, Ui.dp(a, 10)));
                size.setPadding(Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10), Ui.dp(a, 6));
                size.setOnClickListener(v -> { s.big = !s.big; fill[0].run(); });
                r.addView(size);
                TextView up = arrow(a, p, "▲", idx > 0);
                up.setOnClickListener(v -> { if (idx > 0) { l.remove(idx); l.add(idx - 1, s); fill[0].run(); } });
                r.addView(up);
                TextView dn = arrow(a, p, "▼", idx < l.size() - 1);
                dn.setOnClickListener(v -> { if (idx < l.size() - 1) { l.remove(idx); l.add(idx + 1, s); fill[0].run(); } });
                r.addView(dn);
                box.addView(r);
            }
        };
        fill[0].run();
        Ui.dialog(a).setTitle(L.p("✏️ تخصيص الصفحة", "✏️ Customise page")).setView(sv)
                .setPositiveButton(L.t("حفظ"), (x, w) -> { save(a, d, l); done.run(); })
                .setNeutralButton(L.p("الافتراضي", "Default"), (x, w) -> { reset(a, d); done.run(); })
                .setNegativeButton(L.t("إلغاء"), null).show();
    }

    private static TextView arrow(BaseActivity a, Pal p, String s, boolean on) {
        TextView t = Ui.bold(a, s, 14, on ? p.ink : Pal.withAlpha(p.muted, 0x55));
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams l = Ui.lp(Ui.dp(a, 34), Ui.dp(a, 34));
        l.setMarginStart(Ui.dp(a, 4));
        t.setLayoutParams(l);
        t.setBackground(Ui.oval(p.night ? 0x22FFFFFF : 0x0F000000));
        return t;
    }

    /** "✏️ Customise" link placed at the end of a page. */
    static View button(BaseActivity a, Pal p, Def d, Runnable done) {
        TextView t = Ui.ghost(a, p, L.p("✏️ تخصيص هذه الصفحة (إظهار، إخفاء، حجم، ترتيب)", "✏️ Customise this page (show, hide, size, order)"));
        t.setOnClickListener(v -> edit(a, p, d, done));
        LinearLayout w = Ui.col(a);
        w.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 4));
        w.addView(t);
        return w;
    }
}
