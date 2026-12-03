package com.mahmoud.mhm;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** App lock: fingerprint / face, or the phone's PIN / pattern. */
public class LockActivity extends Activity {
    private static final int RC_CRED = 41;
    private boolean asking;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Pal p = Pal.get(this);
        LinearLayout c = Ui.col(this);
        c.setGravity(Gravity.CENTER);
        c.setBackgroundColor(p.bg);
        c.setLayoutDirection(L.en() ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        TextView lock = Ui.text(this, "🔒", 64, p.ink);
        lock.setGravity(Gravity.CENTER);
        c.addView(lock);
        TextView t = Ui.black(this, "MHM", 26, p.ink);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView s = Ui.text(this, L.p("بياناتك الصحية محمية", "Your health data is protected"), 14, p.muted);
        s.setGravity(Gravity.CENTER);
        c.addView(s);
        TextView go = Ui.button(this, p, L.p("🔓  فتح القفل", "🔓  Unlock"));
        go.setOnClickListener(v -> ask());
        LinearLayout.LayoutParams l = Ui.lp(Ui.dp(this, 240), Ui.WRAP);
        l.topMargin = Ui.dp(this, 28);
        c.addView(go, l);
        setContentView(c);
        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!asking) ask();
    }

    private void ask() {
        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km == null || !km.isDeviceSecure()) {   // no screen lock on the phone: nothing to check against
            Ui.toast(this, L.p("فعّل قفل الشاشة في الهاتف لتعمل حماية التطبيق", "Set a screen lock on the phone for the app lock to work"));
            unlocked();
            return;
        }
        asking = true;
        if (Build.VERSION.SDK_INT >= 29) {
            BiometricPrompt.Builder bb = new BiometricPrompt.Builder(this)
                    .setTitle(L.p("فتح MHM", "Unlock MHM")).setSubtitle(L.p("البصمة أو رمز الهاتف", "Fingerprint or phone PIN"));
            if (Build.VERSION.SDK_INT >= 30)
                bb.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
                        | android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            else bb.setDeviceCredentialAllowed(true);
            try {
                bb.build().authenticate(new CancellationSignal(), getMainExecutor(), new Cb(this));
                return;
            } catch (Exception ignored) { }
        }
        // Android 7–9: the phone's own lock screen check
        Intent i = km.createConfirmDeviceCredentialIntent(L.p("فتح MHM", "Unlock MHM"), L.p("أدخل رمز الهاتف أو البصمة", "Enter your phone PIN or fingerprint"));
        if (i != null) startActivityForResult(i, RC_CRED);
        else unlocked();
    }

    static final class Cb extends BiometricPrompt.AuthenticationCallback {
        final LockActivity a;
        Cb(LockActivity a) { this.a = a; }
        @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { a.unlocked(); }
        @Override public void onAuthenticationError(int code, CharSequence msg) { a.asking = false; }
    }

    @Override
    protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        asking = false;
        if (rc == RC_CRED && result == RESULT_OK) unlocked();
    }

    void unlocked() {
        App.unlockedUntil = Long.MAX_VALUE / 2;
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }
}
