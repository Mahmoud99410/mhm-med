package com.mahmoud.mhm;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** "Camera, gallery or PDF?" flow shared by the screens that store files. */
public final class FilePicker {
    public static final int RC_CAMERA = 50, RC_GALLERY = 51, RC_PDF = 52;
    private final Activity a;
    public String pendingName = "", pendingKey = "";
    /** When true, the gallery / PDF pickers allow choosing several files at once (see {@link #handleAll}). */
    public boolean multi = false;

    public FilePicker(Activity a) { this.a = a; }

    public void ask(String key, String title, boolean allowPdf) { ask(key, title, allowPdf, false); }

    public void ask(String key, String title, boolean allowPdf, boolean multiple) {
        pendingKey = key;
        multi = multiple;
        String[] items = allowPdf ? new String[]{L.t("📷  التصوير بالكاميرا"), L.t("🖼  اختيار صورة من المعرض"), L.t("📄  اختيار ملف PDF")}
                : new String[]{L.t("📷  التصوير بالكاميرا"), L.t("🖼  اختيار صورة من المعرض")};
        Ui.dialog(a).setTitle(title).setItems(items, (d, w) -> {
            boolean ok;
            if (w == 0) { pendingName = Files.newName(key, ".jpg"); ok = Files.camera(a, pendingName, RC_CAMERA); }
            else if (w == 1) { pendingName = Files.newName(key, ".jpg"); ok = Files.pick(a, "image/*", RC_GALLERY, multi); }
            else { pendingName = Files.newName(key, ".pdf"); ok = Files.pick(a, "application/pdf", RC_PDF, multi); }
            if (!ok) Ui.toast(a, L.t("لا يوجد تطبيق مناسب على الهاتف"));
        }).show();
    }

    /** Returns the saved file name if this result was a successful pick, otherwise null. */
    public String handle(int rc, int result, Intent data) {
        if (rc != RC_CAMERA && rc != RC_GALLERY && rc != RC_PDF) return null;
        if (result != Activity.RESULT_OK) { Files.delete(a, pendingName); return null; }
        boolean ok;
        if (rc == RC_CAMERA) ok = Files.normalize(a, pendingName);
        else if (rc == RC_GALLERY) ok = data != null && data.getData() != null && Files.copyIn(a, data.getData(), pendingName) && Files.normalize(a, pendingName);
        else ok = data != null && data.getData() != null && Files.copyIn(a, data.getData(), pendingName);
        if (!ok) {
            Files.delete(a, pendingName);
            Ui.toast(a, L.t("تعذّر حفظ الملف، حاول مرة أخرى"));
            return null;
        }
        return pendingName;
    }

    /** Like {@link #handle} but returns every chosen file (several when {@link #multi}); null when not a picker result. */
    public java.util.ArrayList<String> handleAll(int rc, int result, Intent data) {
        if (rc != RC_CAMERA && rc != RC_GALLERY && rc != RC_PDF) return null;
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (rc == RC_CAMERA || result != Activity.RESULT_OK || data == null) {
            String one = handle(rc, result, data);
            if (one != null) out.add(one);
            return out;
        }
        java.util.ArrayList<android.net.Uri> uris = new java.util.ArrayList<>();
        android.content.ClipData clip = data.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) { android.net.Uri u = clip.getItemAt(i).getUri(); if (u != null && !uris.contains(u)) uris.add(u); }
        if (uris.isEmpty() && data.getData() != null) uris.add(data.getData());
        String ext = rc == RC_PDF ? ".pdf" : ".jpg";
        int failed = 0;
        for (int i = 0; i < uris.size() && i < 20; i++) {
            String name = i == 0 ? pendingName : pendingKey.replaceAll("[^a-z0-9_]", "") + "_" + System.currentTimeMillis() + "_" + i + ext;
            boolean ok = Files.copyIn(a, uris.get(i), name) && (rc == RC_PDF || Files.normalize(a, name));
            if (ok) out.add(name); else { Files.delete(a, name); failed++; }
        }
        if (failed > 0) Ui.toast(a, L.t("تعذّر حفظ بعض الملفات") + " (" + failed + ")");
        return out;
    }

    public void save(Bundle out) { out.putString("fp_name", pendingName); out.putString("fp_key", pendingKey); out.putBoolean("fp_multi", multi); }

    public void restore(Bundle in) {
        if (in == null) return;
        pendingName = in.getString("fp_name", "");
        pendingKey = in.getString("fp_key", "");
        multi = in.getBoolean("fp_multi", false);
    }
}
