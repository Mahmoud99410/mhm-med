package com.mahmoud.mhm;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** Emergency card: key medical facts, a QR code paramedics can scan, emergency contact and lock-screen display. */
public class EmergencyActivity extends BaseActivity {
    private static final int RC_SMS = 51;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        build();
    }

    private void build() {
        LinearLayout col = scrollPage(null);
        View[] h = Ui.header(this, p, L.p("🚑 بطاقة الطوارئ", "🚑 Emergency card"), L.p("معلوماتك الطبية المهمة في مكان واحد", "Your key medical facts in one place"), true);
        col.addView(h[0]);
        LinearLayout body = Ui.col(this);
        LinearLayout.LayoutParams bl = Ui.lp(Ui.MATCH, Ui.WRAP);
        bl.topMargin = -dp(34);
        col.addView(body, bl);

        // ---- the card ----
        LinearLayout card = Ui.col(this);
        card.setPadding(dp(18), dp(16), dp(18), dp(18));
        card.setBackground(Ui.gradient(0xFFE5484D, 0xFF9B1C2E, android.graphics.drawable.GradientDrawable.Orientation.TL_BR, dp(24)));
        card.setElevation(dp(5));
        card.addView(Ui.black(this, L.p("🚑 بطاقة طوارئ طبية", "🚑 MEDICAL EMERGENCY CARD"), 18, Color.WHITE));
        String name = Store.name(this);
        int age = Store.age(this);
        String bg = Store.bloodGroup(this);
        card.addView(Ui.black(this, name.isEmpty() ? "—" : name, 24, Color.WHITE));
        card.addView(Ui.bold(this, (Store.sex(this) == Health.FEMALE ? L.p("أنثى", "Female") : L.p("ذكر", "Male"))
                + (age > 0 ? " • " + L.p(age + " سنة", age + " yrs") : "") + "   🩸 " + (bg.isEmpty() ? L.p("الفصيلة غير مسجلة", "blood group not set") : bg), 14, 0xEEFFFFFF));
        ArrayList<Profile.Item> items = Store.conditions(this);
        String[] heads = {L.p("🩺 أمراض مزمنة", "🩺 Chronic conditions"), L.p("⚠️ حساسية", "⚠️ Allergies"), L.p("💊 أدوية دائمة", "💊 Long-term medicines")};
        for (int t = 0; t < 3; t++) {
            StringBuilder s = new StringBuilder();
            for (Profile.Item it : items) if (it.type == t) s.append(s.length() > 0 ? " • " : "").append(it.name);
            if (s.length() == 0 && t != 1) continue;
            LinearLayout box = Ui.tinted(this, t == 1 ? 0x40FFFFFF : 0x22FFFFFF, 14);
            box.addView(Ui.bold(this, heads[t], 12.5f, 0xDDFFFFFF));
            box.addView(Ui.bold(this, s.length() == 0 ? L.p("لا توجد حساسية مسجّلة", "No allergies recorded") : s.toString(), t == 1 ? 16 : 14.5f, Color.WHITE));
            Ui.add(card, box, 8);
        }
        String ep = Extras.sp(this).getString("emg_phone", ""), en = Extras.sp(this).getString("emg_name", "");
        if (!ep.isEmpty()) {
            TextView call = Ui.black(this, "📞 " + (en.isEmpty() ? "" : en + "  ") + ep, 16, Color.WHITE);
            call.setBackground(Ui.ripple(Ui.rounded(0x33FFFFFF, dp(14)), 0x55FFFFFF));
            call.setPadding(dp(14), dp(10), dp(14), dp(10));
            call.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + ep))));
            Ui.add(card, call, 10);
        }
        LinearLayout.LayoutParams cl = Ui.lp(Ui.MATCH, Ui.WRAP);
        cl.setMargins(dp(16), dp(8), dp(16), dp(8));
        body.addView(card, cl);

        // ---- QR ----
        LinearLayout qc = Ui.card(this, p);
        qc.setGravity(Gravity.CENTER_HORIZONTAL);
        qc.addView(Ui.bold(this, L.p("📱 رمز QR للمسعف", "📱 QR code for paramedics"), 15, p.ink));
        qc.addView(Ui.text(this, L.p("يُقرأ بكاميرا أي هاتف ويعرض المعلومات أعلاه كنص.", "Scan with any phone camera to read the details above as text."), 12, p.muted));
        Bitmap qr = qrBitmap(Extras.emergencyText(this, true), dp(240));
        if (qr != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(qr);
            iv.setBackgroundColor(Color.WHITE);
            iv.setPadding(dp(10), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams il = Ui.lp(dp(250), dp(250));
            il.topMargin = dp(10);
            qc.addView(iv, il);
        }
        Ui.addCard(body, qc);

        // ---- settings ----
        LinearLayout s = Ui.card(this, p);
        s.addView(Ui.bold(this, L.p("⚙️ إعدادات البطاقة", "⚙️ Card settings"), 16, p.ink));
        s.addView(Ui.label(this, p, L.p("اسم جهة الاتصال للطوارئ", "Emergency contact name")));
        EditText n = Ui.field(this, p, L.p("مثال: أخي أحمد", "e.g. my brother Ahmad"));
        n.setText(en);
        s.addView(n);
        s.addView(Ui.label(this, p, L.p("رقم الهاتف", "Phone number")));
        EditText ph = Ui.numberField(this, p, "07XXXXXXXX", false);
        ph.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        ph.setText(ep);
        s.addView(ph);
        s.addView(Ui.label(this, p, L.p("ملاحظة للمسعف — اختياري", "Note for paramedics — optional")));
        EditText note = Ui.multiline(this, p, L.p("مثال: أستخدم بخاخ الربو، لدي دعامة في القلب…", "e.g. I use an asthma inhaler, I have a heart stent…"));
        note.setText(Extras.sp(this).getString("emg_note", ""));
        s.addView(note);
        android.widget.Switch lock = Ui.toggle(this, p, L.p("📌 إظهار البطاقة على شاشة القفل (إشعار ثابت)", "📌 Show the card on the lock screen (pinned notification)"), Extras.emgOnLock(this), v -> { });
        Ui.add(s, lock, 10);
        android.widget.Switch sms = Ui.toggle(this, p, L.p("📩 أرسل رسالة SMS لجهة الطوارئ إذا لم أؤكد جرعتي خلال ساعة", "📩 Text my emergency contact if I don't confirm a dose within an hour"),
                Extras.sp(this).getBoolean("emg_sms", false), v -> { });
        Ui.add(s, sms, 6);
        TextView save = Ui.button(this, p, L.p("✓  حفظ", "✓  Save"));
        save.setOnClickListener(v -> {
            String phone = Ui.toLatinDigits(ph.getText().toString().trim()).replaceAll("[^0-9+]", "");
            Extras.sp(this).edit().putString("emg_name", n.getText().toString().trim()).putString("emg_phone", phone)
                    .putString("emg_note", note.getText().toString().trim()).putBoolean("emg_lock", lock.isChecked())
                    .putBoolean("emg_sms", sms.isChecked() && !phone.isEmpty()).commit();
            Extras.emergency(this);
            if (sms.isChecked() && !phone.isEmpty() && Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.SEND_SMS}, RC_SMS);
            Ui.toast(this, L.p("✓ تم الحفظ", "✓ Saved"));
            recreate();
        });
        Ui.add(s, save, 12);
        TextView share = Ui.ghost(this, p, L.p("↗ مشاركة البطاقة كنص", "↗ Share the card as text"));
        share.setOnClickListener(v -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, Extras.emergencyText(this, false)), L.p("مشاركة", "Share"))));
        Ui.add(s, share, 8);
        TextView edit = Ui.ghost(this, p, L.p("🩺 تعديل الأمراض والحساسية والأدوية", "🩺 Edit conditions, allergies & medicines"));
        edit.setOnClickListener(v -> startActivity(new Intent(this, ConditionsActivity.class)));
        Ui.add(s, edit, 8);
        Ui.addCard(body, s);
    }

    /** QR as a bitmap (black on white, crisp modules). */
    static Bitmap qrBitmap(String text, int px) {
        Qr q = Qr.text(text, Qr.ECC_M);
        if (q == null) q = Qr.text(text, Qr.ECC_L);
        if (q == null) return null;
        int border = 2, n = q.size + border * 2, scale = Math.max(1, px / n);
        Bitmap b = Bitmap.createBitmap(n * scale, n * scale, Bitmap.Config.ARGB_8888);
        int[] row = new int[n * scale];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int c = q.get(x - border, y - border) ? Color.BLACK : Color.WHITE;
                for (int k = 0; k < scale; k++) row[x * scale + k] = c;
            }
            for (int k = 0; k < scale; k++) b.setPixels(row, 0, n * scale, 0, y * scale + k, n * scale, 1);
        }
        return b;
    }

    @Override
    protected void onResume() {
        super.onResume();
    }
}
