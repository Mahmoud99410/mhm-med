package com.mahmoud.mhm;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;

/**
 * Private file storage for photos and PDFs (appointment papers, insurance card, medical reports).
 * The camera writes into these files through {@link DocProvider}.
 */
public final class Files {
    public static final String AUTH = "com.mahmoud.mhm.files";
    public static final String INS_FRONT = "ins_front", INS_BACK = "ins_back";

    private Files() {}

    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), "photos");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File file(Context c, String name) { return new File(dir(c), name); }

    public static boolean exists(Context c, String name) {
        return name != null && !name.isEmpty() && file(c, name).length() > 0;
    }

    public static boolean isPdf(String name) { return name != null && name.toLowerCase(java.util.Locale.US).endsWith(".pdf"); }

    public static String newName(String prefix, String ext) {
        return prefix.replaceAll("[^a-z0-9_]", "") + "_" + System.currentTimeMillis() + ext;
    }

    public static Uri uri(String name) { return Uri.parse("content://" + AUTH + "/" + name); }

    public static void delete(Context c, String name) {
        if (name != null && !name.isEmpty()) file(c, name).delete();
    }

    // -------- capture / import --------
    public static boolean camera(Activity a, String name, int rc) {
        Uri out = uri(name);
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, out)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("photo", out));
        try { a.startActivityForResult(i, rc); return true; } catch (Exception e) { return false; }
    }

    public static boolean pick(Activity a, String mime, int rc) { return pick(a, mime, rc, false); }

    public static boolean pick(Activity a, String mime, int rc, boolean multiple) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE);
        if (multiple) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { a.startActivityForResult(Intent.createChooser(i, L.t("اختر ملفاً")), rc); return true; } catch (Exception e) { return false; }
    }

    public static boolean copyIn(Context c, Uri src, String name) {
        try (InputStream in = c.getContentResolver().openInputStream(src); OutputStream out = new FileOutputStream(file(c, name))) {
            if (in == null) return false;
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return true;
        } catch (Exception e) { return false; }
    }

    /** Downscales to ≤ 2400 px, applies EXIF rotation and re-saves as JPEG. */
    public static boolean normalize(Context c, String name) {
        File f = file(c, name);
        if (f.length() == 0) return false;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 2400) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
            if (b == null) return false;
            int rot = 0;
            try {
                int or = new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (or == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
                else if (or == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
                else if (or == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
            } catch (Exception ignored) { }
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                if (r != b) b.recycle();
                b = r;
            }
            try (FileOutputStream out = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 88, out); }
            b.recycle();
            return true;
        } catch (Throwable t) {
            return f.length() > 0;
        }
    }

    public static Bitmap thumb(Context c, String name, int max) {
        if (!exists(c, name) || isPdf(name)) return null;
        File f = file(c, name);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= max) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        try { return BitmapFactory.decodeFile(f.getPath(), o); } catch (Throwable t) { return null; }
    }

    public static void share(Activity a, String name, String title) {
        Uri u = uri(name);
        Intent i = new Intent(Intent.ACTION_SEND).setType(name.endsWith(".zip") ? "application/zip" : isPdf(name) ? "application/pdf" : "image/jpeg").putExtra(Intent.EXTRA_STREAM, u)
                .putExtra(Intent.EXTRA_SUBJECT, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(title, u));
        try { a.startActivity(Intent.createChooser(i, L.t("مشاركة"))); } catch (Exception ignored) { }
    }

    /** Opens a PDF in the phone's PDF viewer. */
    public static void openPdf(Activity a, String name) {
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri(name), "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { a.startActivity(i); } catch (Exception e) { Ui.toast(a, L.t("لا يوجد تطبيق لعرض ملفات PDF على الهاتف")); }
    }

    // ======================= insurance card =======================
    private static SharedPreferences docPrefs(Context c) { return c.getSharedPreferences("mhm_docs", Context.MODE_PRIVATE); }

    public static String insurance(Context c, String key) { return docPrefs(c).getString(key, ""); }

    public static void setInsurance(Context c, String key, String file) {
        String old = insurance(c, key);
        if (!old.isEmpty() && !old.equals(file)) delete(c, old);
        docPrefs(c).edit().putString(key, file).commit();
    }

    public static String insuranceInfo(Context c, String field) { return docPrefs(c).getString("ins_" + field, ""); }
    public static void setInsuranceInfo(Context c, String field, String v) { docPrefs(c).edit().putString("ins_" + field, v).commit(); }

    // ======================= medical reports =======================
    public static final String[] REPORT_TYPES = {"تقرير طبي", "تحليل مخبري", "أشعة", "وصفة طبية", "تقرير خروج", "أخرى"};
    public static final String[] REPORT_EMOJI = {"📋", "🧪", "🩻", "💊", "🏥", "📄"};

    public static final class Report {
        public int id, type;
        public String title = "", place = "", notes = "";
        public long date;
        public final ArrayList<String> files = new ArrayList<>();
    }

    public static ArrayList<Report> reports(Context c) {
        ArrayList<Report> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(docPrefs(c).getString("reports", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Report r = new Report();
                r.id = o.getInt("id");
                r.type = o.optInt("type", 0);
                r.title = o.optString("title");
                r.place = o.optString("place");
                r.notes = o.optString("notes");
                r.date = o.optLong("date");
                JSONArray f = o.optJSONArray("files");
                if (f != null) for (int k = 0; k < f.length(); k++) r.files.add(f.getString(k));
                out.add(r);
            }
        } catch (Exception ignored) { }
        java.util.Collections.sort(out, (x, y) -> Long.compare(y.date, x.date));
        return out;
    }

    public static Report report(Context c, int id) {
        for (Report r : reports(c)) if (r.id == id) return r;
        return null;
    }

    public static int newReportId(Context c) {
        int id = docPrefs(c).getInt("next_report", 1);
        docPrefs(c).edit().putInt("next_report", id + 1).commit();
        return id;
    }

    public static void saveReport(Context c, Report r) {
        ArrayList<Report> all = reports(c);
        boolean found = false;
        for (int i = 0; i < all.size(); i++) if (all.get(i).id == r.id) { all.set(i, r); found = true; break; }
        if (!found) all.add(r);
        persistReports(c, all);
    }

    public static void deleteReport(Context c, int id) {
        ArrayList<Report> all = reports(c);
        for (int i = 0; i < all.size(); i++) if (all.get(i).id == id) {
            for (String f : all.get(i).files) delete(c, f);
            all.remove(i);
            break;
        }
        persistReports(c, all);
    }

    private static void persistReports(Context c, ArrayList<Report> all) {
        JSONArray arr = new JSONArray();
        try {
            for (Report r : all) {
                JSONArray f = new JSONArray();
                for (String s : r.files) f.put(s);
                arr.put(new JSONObject().put("id", r.id).put("type", r.type).put("title", r.title).put("place", r.place)
                        .put("notes", r.notes).put("date", r.date).put("files", f));
            }
        } catch (Exception ignored) { }
        docPrefs(c).edit().putString("reports", arr.toString()).commit();
    }
}
