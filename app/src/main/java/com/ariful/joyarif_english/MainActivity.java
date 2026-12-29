package com.ariful.joyarif_english;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    static final String HOST = "appassets.androidplatform.net";
    static final String HOME = "https://" + HOST + "/home.html";
    private static final int REQ_SAVE = 1, REQ_OPEN = 2;

    /** Sends the page's "Download" link to Android; the web files stay unchanged. */
    private static final String DOWNLOAD_HOOK =
        "if(!window.__dl){window.__dl=1;document.addEventListener('click',function(e){"
        + "var a=e.target;if(!a||a.tagName!=='A'||!a.download||a.href.indexOf('blob:')!==0)return;"
        + "e.preventDefault();var n=a.download;"
        + "fetch(a.href).then(function(r){return r.text()}).then(function(t){AndroidFiles.save(n,t)});"
        + "},true);}";

    WebView web;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#080d19"));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#080d19"));
        root.addView(web);
        // Keep content clear of status bar, navigation bar and keyboard (Android 15+).
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Files(), "AndroidFiles");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return serve(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !HOST.equals(request.getUrl().getHost());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(DOWNLOAD_HOOK, null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this).setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setOnCancelListener(d -> result.cancel()).show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this).setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel()).show();
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                // */* because many phones do not label .json files correctly.
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try {
                    startActivityForResult(i, REQ_OPEN);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        if (state == null || web.restoreState(state) == null) web.loadUrl(HOME);
    }

    /** Serves the bundled files. Nothing is ever fetched from the network. */
    private WebResourceResponse serve(Uri url) {
        String scheme = url.getScheme();
        if (!"https".equals(scheme) && !"http".equals(scheme)) return null;
        String host = url.getHost(), path = url.getPath();
        String asset = null;
        if (HOST.equals(host)) {
            if (path.startsWith("/fonts/")) asset = path.substring(1);
            else asset = "www" + (path.endsWith("/") ? path + "index.html" : path);
        } else if ("fonts.googleapis.com".equals(host)) {
            String q = String.valueOf(url.getQuery());
            asset = q.contains("500") ? "fonts/quiz.css" : "fonts/bakko.css";
        }
        if (asset != null) {
            try {
                return new WebResourceResponse(mime(asset), "utf-8", getAssets().open(asset));
            } catch (IOException ignored) { }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null,
                new ByteArrayInputStream(new byte[0]));
    }

    private static String mime(String f) {
        if (f.endsWith(".html")) return "text/html";
        if (f.endsWith(".css")) return "text/css";
        if (f.endsWith(".js")) return "text/javascript";
        if (f.endsWith(".json")) return "application/json";
        if (f.endsWith(".png")) return "image/png";
        if (f.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    private File pendingFile() {
        return new File(getCacheDir(), "pending-download.json");
    }

    private class Files {
        @JavascriptInterface
        public void save(String name, String content) {
            runOnUiThread(() -> {
                try (OutputStream out = new FileOutputStream(pendingFile())) {
                    out.write(content.getBytes(StandardCharsets.UTF_8));
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/json")
                            .putExtra(Intent.EXTRA_TITLE, name), REQ_SAVE);
                } catch (Exception e) {
                    toast("ফাইল সেভ করা যায়নি।");
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (request == REQ_OPEN && fileCallback != null) {
            fileCallback.onReceiveValue(uri == null ? null : new Uri[]{uri});
            fileCallback = null;
        } else if (request == REQ_SAVE && uri != null) {
            try (InputStream in = new FileInputStream(pendingFile());
                 OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                toast("ফাইল সেভ হয়েছে।");
            } catch (Exception e) {
                toast("ফাইল সেভ করা যায়নি।");
            }
        }
    }

    private void toast(String m) {
        Toast.makeText(this, m, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
