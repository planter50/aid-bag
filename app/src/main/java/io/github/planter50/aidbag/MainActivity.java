package io.github.planter50.aidbag;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class MainActivity extends Activity {
    // Not a real site. The app answers every request to it from the APK, and it has no internet permission.
    private static final String HOST = "aidbag.invalid", HOME = "https://" + HOST + "/app/index.html";
    private static Future<Index> index; private static Future<Wiki> wiki;
    private WebView web; private FrameLayout root; private Api api;

    private static synchronized void load(final android.content.Context c) {
        if (index != null) return;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        wiki = pool.submit((Callable<Wiki>) () -> new Zim(c.getAssets().openFd("wiki.zim")));
        index = pool.submit((Callable<Index>) () -> { try (InputStream in = new BufferedInputStream(c.getAssets().open("index.bin"), 1 << 16)) { return new Index(in); } });
        pool.shutdown();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); load(getApplicationContext());
        api = new Api(new Api.Source() { @Override public Index index() throws Exception { return index.get(); } @Override public Wiki wiki() throws Exception { return wiki.get(); } });
        root = new FrameLayout(this); web = new WebView(this); web.setBackgroundColor(Color.TRANSPARENT); root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)); setContentView(root); bars("#333d33");
        root.setOnApplyWindowInsetsListener((v, i) -> {
            if (Build.VERSION.SDK_INT >= 30) { Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()); v.setPadding(s.left, s.top, s.right, s.bottom); return WindowInsets.CONSUMED; }
            v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom()); return i.consumeSystemWindowInsets();
        });
        WebSettings s = web.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setTextZoom(Math.round(100 * getResources().getConfiguration().fontScale)); s.setSupportZoom(false);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER); web.setWebChromeClient(new WebChromeClient()); web.addJavascriptInterface(new Bridge(), "Phone");
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0);
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return answer(r.getUrl()); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !HOST.equals(r.getUrl().getHost()); }
        });
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        if (state != null && web.restoreState(state) != null) return;
        web.loadUrl(HOME + start(getIntent()));
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); String s = start(i); if (!s.isEmpty()) web.evaluateJavascript("location.hash=" + quote(s), null); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }
    @Override protected void onDestroy() { root.removeAllViews(); web.destroy(); super.onDestroy(); }
    @SuppressWarnings("deprecation") @Override public void onBackPressed() { back(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); web.getSettings().setTextZoom(Math.round(100 * c.fontScale)); web.evaluateJavascript("window.dispatchEvent(new Event('themechange'))", null); }

    /** The page closes its own sheets first, and then goes back by itself. WebView's own history can skip screens. */
    private void back() { web.evaluateJavascript("window.goBack?window.goBack():false", r -> { if (!"true".equals(r)) moveTaskToBack(true); }); }

    /** Text selected in another app, or shared to this one, becomes a search. */
    private static String start(Intent i) {
        CharSequence t = null; if (Intent.ACTION_PROCESS_TEXT.equals(i.getAction())) t = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT); else if (Intent.ACTION_SEND.equals(i.getAction())) t = i.getStringExtra(Intent.EXTRA_TEXT);
        if (t == null) return ""; String s = t.toString().trim(); if (s.length() > 120) s = s.substring(0, 120); return "#/search?q=" + Uri.encode(s);
    }
    private static String quote(String s) { return org.json.JSONObject.quote(s); }

    private WebResourceResponse answer(Uri u) {
        if (!HOST.equals(u.getHost())) return reply(403, "text/plain", new ByteArrayInputStream(new byte[0]), null);
        String p = u.getPath() == null ? "/" : u.getPath();
        if (p.startsWith("/app/")) {
            try { String x = MimeTypeMap.getFileExtensionFromUrl(p.replace(' ', '_')), t = "js".equals(x) ? "text/javascript" : "json".equals(x) ? "application/json" : "woff2".equals(x) ? "font/woff2" : MimeTypeMap.getSingleton().getMimeTypeFromExtension(x); return reply(200, t == null ? "application/octet-stream" : t, getAssets().open(p.substring(1)), null); }
            catch (IOException e) { return reply(404, "text/plain", new ByteArrayInputStream(new byte[0]), null); }
        }
        Map<String, String> q = new HashMap<>(); for (String k : u.getQueryParameterNames()) q.put(k, u.getQueryParameter(k));
        Api.Reply r = api.answer(p, q); return reply(r.status, r.type, new ByteArrayInputStream(r.body), p.startsWith("/wiki/") && r.type.startsWith("text/html") ? Api.POLICY : null);
    }
    private static WebResourceResponse reply(int status, String type, InputStream body, String policy) {
        Map<String, String> h = new HashMap<>(); h.put("Cache-Control", "no-store"); if (policy != null) h.put("Content-Security-Policy", policy);
        int c = type.indexOf(';'); boolean text = type.startsWith("text/") || type.contains("json") || type.contains("javascript") || type.contains("svg");
        return new WebResourceResponse(c < 0 ? type : type.substring(0, c), text ? "utf-8" : null, status, status == 200 ? "OK" : "Error", h, body);
    }

    private void bars(String color) {
        int c = Color.parseColor(color); root.setBackgroundColor(c); getWindow().setStatusBarColor(c); getWindow().setNavigationBarColor(c);
        boolean light = Color.luminance(c) > .4; View d = getWindow().getDecorView(); int f = d.getSystemUiVisibility(), m = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; d.setSystemUiVisibility(light ? f | m : f & ~m);
    }

    private final class Bridge {
        @JavascriptInterface public void open(String url) {
            Uri u = Uri.parse(url); if (!"https".equals(u.getScheme()) && !"http".equals(u.getScheme())) return;
            runOnUiThread(() -> { try { startActivity(new Intent(Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE)); } catch (android.content.ActivityNotFoundException e) { /* no browser on this phone */ } });
        }
        @JavascriptInterface public void share(String title, String text) { runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text), null))); }
        @JavascriptInterface public void bars(String color) { runOnUiThread(() -> MainActivity.this.bars(color)); }
        @JavascriptInterface public void tick() { runOnUiThread(() -> web.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)); }
        @JavascriptInterface public String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }
        @JavascriptInterface public boolean night() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
    }
}
