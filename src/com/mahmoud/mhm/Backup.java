package com.mahmoud.mhm;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Iterator;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Backup = one .zip file: data.json (all settings, medicines, vitamins, stock, appointments, vitals,
 * reports index) + every saved photo/PDF. The user picks the file location once (e.g. Google Drive);
 * a scheduled job then overwrites that file daily / weekly / every 2 weeks / monthly.
 */
public final class Backup {
    public static final int JOB_ID = 4242;
    public static final int[] FREQ_DAYS = {0, 1, 7, 14, 30};
    public static final String[] FREQ_NAMES = {"متوقف", "يومياً", "أسبوعياً", "كل أسبوعين", "شهرياً"};
    private static final String DOCS = "mhm_docs";

    private Backup() {}

    public static String uri(Context c) { return Store.prefs(c).getString("backup_uri", ""); }
    public static String tree(Context c) { return Store.prefs(c).getString("backup_tree", ""); }
    /** Second cloud file (pCloud, OneDrive, Dropbox, MEGA… — any app that offers storage in the system file picker). */
    public static String uri2(Context c) { return Store.prefs(c).getString("backup_uri2", ""); }
    public static void setTarget2(Context c, Uri u, String label) {
        Store.prefs(c).edit().putString("backup_uri2", u == null ? "" : u.toString()).putString("backup_label2", label).commit();
    }
    public static boolean hasTarget(Context c) { return !uri(c).isEmpty() || !tree(c).isEmpty() || !uri2(c).isEmpty(); }

    /** Writes a dated backup zip into the share cache; returns its provider name (for sending to any app). */
    public static String exportForShare(Context c) throws Exception {
        java.io.File dir = new java.io.File(c.getCacheDir(), "exports");
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) if (f.getName().startsWith("x_MHM-backup")) f.delete();
        String name = "x_MHM-backup-" + new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date()) + ".zip";
        try (OutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name))) { write(c, out); }
        return name;
    }

    /** One backup place only: a folder (phone / SD card / cloud folder) — replaces any other place. */
    public static void setTree(Context c, Uri t, String label) {
        Store.prefs(c).edit().putString("backup_tree", t.toString()).putString("backup_tree_label", label)
                .remove("backup_uri").remove("backup_label").remove("backup_uri2").remove("backup_label2").commit();
    }

    /** Older versions could keep several places; keep just one (the newest kind the user added). */
    public static void migrate(Context c) {
        android.content.SharedPreferences sp = Store.prefs(c);
        int n = (uri(c).isEmpty() ? 0 : 1) + (uri2(c).isEmpty() ? 0 : 1) + (tree(c).isEmpty() ? 0 : 1);
        if (n <= 1 && uri2(c).isEmpty()) return;
        android.content.SharedPreferences.Editor e = sp.edit();
        if (!uri2(c).isEmpty()) {
            e.putString("backup_uri", uri2(c)).putString("backup_label", sp.getString("backup_label2", ""))
                    .remove("backup_uri2").remove("backup_label2").remove("backup_tree").remove("backup_tree_label");
        } else if (!uri(c).isEmpty()) e.remove("backup_tree").remove("backup_tree_label");
        e.commit();
    }

    /** "file" (one file in a cloud app, replaced each time), "tree" (dated file in a folder) or "". */
    public static String kind(Context c) { return !tree(c).isEmpty() ? "tree" : !uri(c).isEmpty() || !uri2(c).isEmpty() ? "file" : ""; }

    public static String label(Context c) {
        android.content.SharedPreferences sp = Store.prefs(c);
        if (!tree(c).isEmpty()) return sp.getString("backup_tree_label", "");
        return sp.getString("backup_label", "");
    }
    public static int days(Context c) { return Store.prefs(c).getInt("backup_days", 0); }
    public static long last(Context c) { return Store.prefs(c).getLong("backup_last", 0); }
    public static String error(Context c) { return Store.prefs(c).getString("backup_err", ""); }

    /** One backup place only: a file in any storage / cloud app (Google Drive, pCloud, OneDrive…) — replaces any other place. */
    public static void setTarget(Context c, Uri u, String label) {
        Store.prefs(c).edit().putString("backup_uri", u.toString()).putString("backup_label", label)
                .remove("backup_tree").remove("backup_tree_label").remove("backup_uri2").remove("backup_label2").commit();
    }

    public static void setDays(Context c, int d) {
        Store.prefs(c).edit().putInt("backup_days", d).commit();
        schedule(c);
    }

    public static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!Store.prefs(c).getBoolean("backup_manual_v11", false))   // v11: backups are manual (share / save a file)
            Store.prefs(c).edit().putInt("backup_days", 0).putBoolean("backup_manual_v11", true).commit();
        int d = days(c);
        if (d <= 0 || !hasTarget(c)) { js.cancel(JOB_ID); return; }
        JobInfo.Builder b = new JobInfo.Builder(JOB_ID, new ComponentName(c, BackupJob.class))
                .setPeriodic(d * 86_400_000L)
                .setPersisted(true);
        try { js.schedule(b.build()); } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- write
    /** Writes the backup to the chosen file. Returns null on success, or an Arabic error message. */
    public static String run(Context c) {
        if (!hasTarget(c)) return L.t("لم يتم اختيار مكان حفظ النسخة الاحتياطية");
        StringBuilder err = new StringBuilder();
        boolean any = false;
        migrate(c);
        // 1) build the new backup completely on the phone first
        File tmp = new File(c.getCacheDir(), "backup-new.zip");
        try (OutputStream out = new java.io.FileOutputStream(tmp)) { write(c, out); }
        catch (Exception e) { tmp.delete(); return L.p("تعذّر تجهيز النسخة الاحتياطية", "Couldn't prepare the backup"); }
        if (!validZip(tmp)) { tmp.delete(); return L.p("تعذّر تجهيز النسخة الاحتياطية", "Couldn't prepare the backup"); }
        // 2) then put it in place and remove the old one
        String u = uri(c).isEmpty() ? uri2(c) : uri(c);
        if (!tree(c).isEmpty()) {
            try { writeLocal(c, tmp); any = true; } catch (Exception e) { err.append(L.p("تعذّر الحفظ في المجلد المختار — أعد اختيار مكان النسخ.", "Couldn't save to the chosen folder — choose the backup place again.")); }
        } else if (!u.isEmpty()) {
            try (OutputStream raw = open(c, Uri.parse(u)); InputStream in = new FileInputStream(tmp)) {
                if (raw == null) throw new Exception("no stream");
                copy(in, raw);
                raw.flush();
                any = true;
            } catch (Exception e) { err.append(L.p("تعذّر الحفظ في مكان النسخ — أعد اختياره من الإعدادات.", "Couldn't save to the backup place — choose it again in Settings.")); }
        }
        tmp.delete();
        android.content.SharedPreferences.Editor ed = Store.prefs(c).edit().putString("backup_err", err.toString().trim());
        if (any) ed.putLong("backup_last", System.currentTimeMillis());
        ed.commit();
        return err.length() == 0 ? null : err.toString().trim();
    }

    /** New dated copy in the chosen folder, then the older MHM backups there are deleted (only the newest stays). */
    private static void writeLocal(Context c, File tmp) throws Exception {
        android.content.ContentResolver cr = c.getContentResolver();
        Uri t = Uri.parse(tree(c));
        String root = android.provider.DocumentsContract.getTreeDocumentId(t);
        Uri parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(t, root);
        String name = "MHM-backup-" + new java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(new java.util.Date()) + ".zip";
        Uri doc = android.provider.DocumentsContract.createDocument(cr, parent, "application/zip", name);
        if (doc == null) throw new Exception("create failed");
        try (OutputStream out = cr.openOutputStream(doc); InputStream in = new FileInputStream(tmp)) {
            if (out == null) throw new Exception("no stream");
            copy(in, out);
        }
        String newId = android.provider.DocumentsContract.getDocumentId(doc);
        for (String[] k : children(cr, t, root)) {
            if (k[0].equals(newId) || !k[1].startsWith("MHM-backup")) continue;
            try { android.provider.DocumentsContract.deleteDocument(cr, android.provider.DocumentsContract.buildDocumentUriUsingTree(t, k[0])); } catch (Exception ignored) { }
        }
    }

    /** The zip opens and holds data.json. */
    private static boolean validZip(File f) {
        if (f.length() < 50) return false;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) { return z.getEntry("data.json") != null; }
        catch (Exception e) { return false; }
    }

    private static java.util.ArrayList<String[]> children(android.content.ContentResolver cr, Uri t, String root) {
        java.util.ArrayList<String[]> out = new java.util.ArrayList<>();
        Uri kids = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(t, root);
        try (android.database.Cursor cur = cr.query(kids, new String[]{android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (cur != null && cur.moveToNext()) out.add(new String[]{cur.getString(0), cur.getString(1)});
        } catch (Exception ignored) { }
        return out;
    }

    /** Some providers refuse truncate mode ("wt"); fall back to plain write ("w"). */
    private static OutputStream open(Context c, Uri u) throws Exception {
        try {
            OutputStream o = c.getContentResolver().openOutputStream(u, "wt");
            if (o != null) return o;
        } catch (Exception ignored) { }
        return c.getContentResolver().openOutputStream(u, "w");
    }

    public static void write(Context c, OutputStream raw) throws Exception {
        ZipOutputStream zip = new ZipOutputStream(raw);
        JSONObject root = new JSONObject();
        root.put("app", "MHM").put("version", 4).put("created", System.currentTimeMillis());
        root.put("prefs", dump(Store.prefs(c), true));
        root.put("docs", dump(c.getSharedPreferences(DOCS, Context.MODE_PRIVATE), false));
        JSONArray names = new JSONArray();
        File[] files = Files.dir(c).listFiles();
        if (files != null) for (File f : files) names.put(f.getName());
        root.put("files", names);
        zip.putNextEntry(new ZipEntry("data.json"));
        zip.write(root.toString().getBytes("UTF-8"));
        zip.closeEntry();
        if (files != null) for (File f : files) {
            zip.putNextEntry(new ZipEntry("files/" + f.getName()));
            try (InputStream in = new FileInputStream(f)) { copy(in, zip); }
            zip.closeEntry();
        }
        zip.finish();
        zip.flush();
    }

    private static JSONObject dump(SharedPreferences p, boolean skipBackupKeys) throws Exception {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            String k = e.getKey();
            if (skipBackupKeys && k.startsWith("backup_")) continue;
            Object v = e.getValue();
            JSONObject t = new JSONObject();
            if (v instanceof String) t.put("s", v);
            else if (v instanceof Integer) t.put("i", v);
            else if (v instanceof Long) t.put("l", v);
            else if (v instanceof Float) t.put("f", ((Float) v).doubleValue());
            else if (v instanceof Boolean) t.put("b", v);
            else continue;
            o.put(k, t);
        }
        return o;
    }

    // ---------------------------------------------------------------- restore
    /** Restores from a backup file. Returns null on success, or an Arabic error message. */
    public static String restore(Context c, Uri src) {
        JSONObject root = null;
        File tmp = new File(c.getCacheDir(), "restore");
        deleteDir(tmp);
        tmp.mkdirs();
        try (InputStream in = c.getContentResolver().openInputStream(src); ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String n = e.getName();
                if (n.equals("data.json")) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    copy(zip, bo);
                    root = new JSONObject(bo.toString("UTF-8"));
                } else if (n.startsWith("files/")) {
                    String name = n.substring(6);
                    if (name.isEmpty() || name.contains("/") || name.contains("..")) continue;
                    try (OutputStream out = new FileOutputStream(new File(tmp, name))) { copy(zip, out); }
                }
            }
        } catch (Exception ex) {
            return L.t("تعذّر قراءة الملف — تأكد أنه نسخة احتياطية من تطبيق MHM");
        }
        if (root == null || !"MHM".equals(root.optString("app"))) return L.t("هذا الملف ليس نسخة احتياطية من تطبيق MHM");
        try {
            load(Store.prefs(c), root.getJSONObject("prefs"), true);
            load(c.getSharedPreferences(DOCS, Context.MODE_PRIVATE), root.optJSONObject("docs"), false);
            File[] got = tmp.listFiles();
            if (got != null) for (File f : got) {
                File dst = Files.file(c, f.getName());
                if (!f.renameTo(dst)) try (InputStream in = new FileInputStream(f); OutputStream out = new FileOutputStream(dst)) { copy(in, out); }
            }
        } catch (Exception ex) {
            return L.t("تعذّرت الاستعادة: الملف تالف");
        } finally {
            deleteDir(tmp);
        }
        Store.reload(c);
        App.apply(c);
        Store.rescheduleAll(c);
        schedule(c);
        return null;
    }

    private static void load(SharedPreferences p, JSONObject o, boolean keepBackupKeys) throws Exception {
        SharedPreferences.Editor ed = p.edit();
        for (String k : p.getAll().keySet()) if (!(keepBackupKeys && k.startsWith("backup_")) && !k.equals("lang")) ed.remove(k);
        if (o != null) {
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (keepBackupKeys && k.startsWith("backup_")) continue;
                JSONObject t = o.getJSONObject(k);
                if (t.has("s")) ed.putString(k, t.getString("s"));
                else if (t.has("i")) ed.putInt(k, t.getInt("i"));
                else if (t.has("l")) ed.putLong(k, t.getLong("l"));
                else if (t.has("f")) ed.putFloat(k, (float) t.getDouble("f"));
                else if (t.has("b")) ed.putBoolean(k, t.getBoolean("b"));
            }
        }
        ed.commit();
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    private static void deleteDir(File d) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) f.delete();
        d.delete();
    }

    static void notifyFailure(Context c, String msg) {
        RingService.ensureChannels(c);
        PendingIntent pi = PendingIntent.getActivity(c, 25, new Intent(c, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, RingService.CH_BACKUP) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setContentTitle(L.t("☁️ لم يتم النسخ الاحتياطي")).setContentText(msg).setAutoCancel(true).setContentIntent(pi);
        try { c.getSystemService(NotificationManager.class).notify(7001, b.build()); } catch (Exception ignored) { }
    }
}
