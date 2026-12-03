package com.mahmoud.mhm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Offline text reader. Hosts a tiny invisible page (assets/ocr) that runs Tesseract (images) and
 * pdf.js (PDFs) inside the WebView. Everything is served from the app itself under a private
 * https origin, so nothing leaves the phone.
 */
public final class OcrEngine {
    public interface Listener {
        void onProgress(String msg);
        void onDone(String text);
        void onError(String msg);
    }

    private static final String HOST = "mhm.local";
    private final Activity a;
    private final Listener l;
    private final Handler main = new Handler(Looper.getMainLooper());
    private WebView web;
    private boolean ready = false;
    private String pending = null;

    public OcrEngine(Activity a, ViewGroup host, Listener l) {
        this.a = a;
        this.l = l;
        create(host);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void create(ViewGroup host) {
        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setDomStorageEnabled(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        web.addJavascriptInterface(new Bridge(this), "Android");
        web.setWebViewClient(new Client(a));
        web.setAlpha(0.01f);
        host.addView(web, new ViewGroup.LayoutParams(2, 2));
        web.loadUrl("https://" + HOST + "/ocr/ocr.html");
    }

    /** Reads the given private files (photos / PDFs) and returns all text through the listener. */
    public void read(List<String> files) { read(files, L.t("الملف")); }

    public void read(List<String> files, String label) { read(files, label, "eng"); }

    /** lang: "eng" for lab reports, "ara+eng" for Arabic papers such as appointment slips. */
    public void read(List<String> files, String label, String lang) {
        try {
            JSONArray jobs = new JSONArray();
            int i = 1;
            for (String f : files) {
                String lb = files.size() > 1 ? label + " • " + L.p("صفحة " + i + L.t(" من ") + files.size(), "page " + i + " of " + files.size()) : label;
                jobs.put(new JSONObject().put("url", "https://" + HOST + "/file/" + f).put("type", Files.isPdf(f) ? "pdf" : "image").put("label", lb));
                i++;
            }
            String js = "MHM.run(" + jobs + ", '" + lang + "')";
            if (ready) web.evaluateJavascript(js, null); else pending = js;
        } catch (Exception e) {
            l.onError(L.t("تعذّر بدء القراءة"));
        }
    }

    /** Progress tokens from ocr.js → text in the app language. */
    static String progressText(String msg) {
        String[] f = msg.split("\t");
        switch (f[0]) {
            case "init": return L.t("تجهيز محرك القراءة…");
            case "page": return f[1] + " — " + L.p("صفحة " + f[2] + L.t(" من ") + f[3], "page " + f[2] + " of " + f[3]);
            case "ocrpage": return f[1] + " — " + L.p("قراءة صفحة " + f[2] + L.t(" بالصور…"), "scanning page " + f[2] + "…");
            case "read": return f[1] + " — " + L.t("جارٍ القراءة…");
            default: return msg;
        }
    }

    public void destroy() {
        if (web != null) {
            ViewGroup p = (ViewGroup) web.getParent();
            if (p != null) p.removeView(web);
            web.destroy();
            web = null;
        }
    }

    void onProgress(String msg) {
        main.post(() -> {
            if ("ready".equals(msg)) {
                ready = true;
                if (pending != null && web != null) { web.evaluateJavascript(pending, null); pending = null; }
                return;
            }
            try { l.onProgress(progressText(msg)); } catch (Exception ex) { l.onProgress(msg); }
        });
    }

    void onDone(String text) { main.post(() -> l.onDone(text)); }
    void onError(String msg) { main.post(() -> l.onError(msg)); }

    /** JavaScript → Java. */
    static final class Bridge {
        private final OcrEngine e;
        Bridge(OcrEngine e) { this.e = e; }
        @JavascriptInterface public void progress(String s) { e.onProgress(s); }
        @JavascriptInterface public void done(String s) { e.onDone(s); }
        @JavascriptInterface public void fail(String s) { e.onError(s); }
    }

    /** Serves the OCR page + engine from assets and the user's private files, nothing from the network. */
    static final class Client extends WebViewClient {
        private final Activity a;
        Client(Activity a) { this.a = a; }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            if (!HOST.equals(req.getUrl().getHost())) return deny();
            String path = req.getUrl().getPath();
            if (path == null) return deny();
            try {
                InputStream in;
                String mime;
                if (path.startsWith("/ocr/")) {
                    String name = path.substring(5);
                    if (name.contains("..")) return deny();
                    in = a.getAssets().open("ocr/" + name);
                    mime = mime(name);
                } else if (path.startsWith("/file/")) {
                    String name = path.substring(6);
                    if (name.contains("/") || name.contains("..")) return deny();
                    in = new FileInputStream(Files.file(a, name));
                    mime = Files.isPdf(name) ? "application/pdf" : "image/jpeg";
                } else return deny();
                Map<String, String> h = new HashMap<>();
                h.put("Access-Control-Allow-Origin", "https://" + HOST);
                h.put("Cache-Control", "no-store");
                return new WebResourceResponse(mime, mime.startsWith("text/") ? "UTF-8" : null, 200, "OK", h, in);
            } catch (Exception e) {
                return deny();
            }
        }

        private static WebResourceResponse deny() {
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", new HashMap<>(), new java.io.ByteArrayInputStream(new byte[0]));
        }

        private static String mime(String n) {
            if (n.endsWith(".html")) return "text/html";
            if (n.endsWith(".js") || n.endsWith(".mjs")) return "text/javascript";
            if (n.endsWith(".wasm")) return "application/wasm";
            return "application/octet-stream";
        }
    }
}
