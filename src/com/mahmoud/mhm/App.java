package com.mahmoud.mhm;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;

/** Sets the app language (Arabic / English / device) before any screen, alarm or service runs. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        apply(this);
        registerActivityLifecycleCallbacks(new Guard());
        try { Extras.rearm(this); } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- app lock
    static boolean lockOn(Context c) { return Store.prefs(c).getBoolean("app_lock", false); }
    /** Unlocked until the app has been in the background for more than a minute. */
    static long unlockedUntil = 0;
    static int started = 0;

    /** Shows the lock screen over any screen except the alarm (alarms must always be reachable). */
    static final class Guard implements ActivityLifecycleCallbacks {
        @Override public void onActivityStarted(android.app.Activity a) {
            started++;
            if (!lockOn(a) || a instanceof LockActivity || a instanceof AlarmActivity || a instanceof EmergencyActivity) return;
            if (System.currentTimeMillis() < unlockedUntil) return;
            a.startActivity(new Intent(a, LockActivity.class));
            a.overridePendingTransition(0, 0);
        }
        @Override public void onActivityStopped(android.app.Activity a) {
            started = Math.max(0, started - 1);
            if (started == 0 && System.currentTimeMillis() < unlockedUntil + 1) unlockedUntil = System.currentTimeMillis() + 60_000L;
        }
        @Override public void onActivityCreated(android.app.Activity a, android.os.Bundle b) { }
        @Override public void onActivityResumed(android.app.Activity a) { if (unlockedUntil > 0 && !(a instanceof LockActivity) && System.currentTimeMillis() < unlockedUntil) unlockedUntil = Long.MAX_VALUE / 2; }
        @Override public void onActivityPaused(android.app.Activity a) { }
        @Override public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) { }
        @Override public void onActivityDestroyed(android.app.Activity a) { }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        apply(this);   // "phone language" follows a change of the device language
    }

    /** Saved choice: {@link L#AUTO}, {@link L#AR} or {@link L#EN}. */
    public static int lang(Context c) {
        SharedPreferences sp = Store.prefs(c);
        // people who used the app before languages existed keep Arabic
        if (!sp.contains("lang") && sp.getBoolean("onboarded", false)) sp.edit().putInt("lang", L.AR).apply();
        return sp.getInt("lang", L.AUTO);
    }

    /** Device language is Arabic? (anything else → English). */
    public static boolean deviceArabic() {
        try {
            Locale d = Resources.getSystem().getConfiguration().getLocales().get(0);
            return d != null && "ar".equals(d.getLanguage());
        } catch (Exception e) {
            return "ar".equals(Locale.getDefault().getLanguage());
        }
    }

    public static void apply(Context c) {
        int lang = lang(c);
        boolean en = lang == L.EN || (lang == L.AUTO && !deviceArabic());
        L.setEnglish(en);
        if (L.size() == 0) L.load(readAsset(c, "i18n/en.tsv"));
        try { Labs.female = Store.sex(c) == Health.FEMALE; } catch (Exception ignored) { }
    }

    /** Saves a new language and restarts the screens in it. */
    public static void setLang(android.app.Activity a, int lang) {
        Store.prefs(a).edit().putInt("lang", lang).commit();
        apply(a.getApplicationContext());
        try { RingService.ensureChannels(a.getApplicationContext()); } catch (Exception ignored) { }
        a.startActivity(new Intent(a, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        a.finish();
        a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private static String readAsset(Context c, String name) {
        try (InputStream in = c.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }
}
