package com.mahmoud.mhm;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.provider.OpenableColumns;

/** Tone references: "raw:<name>" for built-in tones, otherwise a content:// URI string. */
public final class Tones {
    public static final String[] BUILTIN = {"tone_bell", "tone_melody", "tone_beeps", "tone_chime", "tone_digital", "tone_pulse"};
    public static final String[] BUILTIN_NAMES = {"جرس كلاسيكي", "لحن صاعد", "نبضات سريعة", "رنّة هادئة", "رنين رقمي", "نغمة دافئة"};
    private static final int[] RAW = {R.raw.tone_bell, R.raw.tone_melody, R.raw.tone_beeps, R.raw.tone_chime, R.raw.tone_digital, R.raw.tone_pulse};

    private Tones() {}

    public static Uri alarmUri() {
        Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        return u;
    }

    public static Uri uri(Context c, String tone) {
        if (tone != null && tone.startsWith("raw:")) {
            String n = tone.substring(4);
            for (int i = 0; i < BUILTIN.length; i++) if (BUILTIN[i].equals(n))
                return Uri.parse(ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + c.getPackageName() + "/" + RAW[i]);
        } else if (tone != null && !tone.isEmpty()) return Uri.parse(tone);
        return alarmUri();
    }

    /** Looping alarm-stream player; falls back to the system alarm sound, then the first built-in tone. */
    public static MediaPlayer player(Context c, String tone, boolean loop) {
        Uri[] candidates = {uri(c, tone), alarmUri(), uri(c, "raw:" + BUILTIN[0])};
        for (Uri u : candidates) {
            if (u == null) continue;
            MediaPlayer p = new MediaPlayer();
            try {
                p.setDataSource(c, u);
                p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                p.setLooping(loop);
                p.prepare();
                return p;
            } catch (Exception e) { p.release(); }
        }
        return null;
    }

    public static String titleOf(Context c, Uri u) {
        try {
            Ringtone r = RingtoneManager.getRingtone(c, u);
            if (r != null) { String t = r.getTitle(c); if (t != null && !t.isEmpty()) return t; }
        } catch (Exception ignored) { }
        try (Cursor cur = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String n = cur.getString(0);
                int dot = n.lastIndexOf('.');
                return dot > 0 ? n.substring(0, dot) : n;
            }
        } catch (Exception ignored) { }
        return L.t("نغمة مخصصة");
    }
}
