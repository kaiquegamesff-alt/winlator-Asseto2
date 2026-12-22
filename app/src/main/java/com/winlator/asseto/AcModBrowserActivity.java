package com.winlator.asseto;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class AcModBrowserActivity extends AppCompatActivity {
    public static final String EXTRA_AC_ROOT = "ac_root";
    private static final String URL_CARS = "https://www.overtake.gg/downloads/categories/ac-cars.6/";
    private static final String URL_TRACKS = "https://www.overtake.gg/downloads/categories/ac-tracks.8/";
    private static final String URL_ASSETTOWORLD = "https://www.assettoworld.com/";
    private static final String HOME_URL = URL_CARS;

    private WebView webView;
    private ProgressBar progressBar;
    private TextView titleView;
    private File acRoot;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String rootPath = getIntent().getStringExtra(EXTRA_AC_ROOT);
        acRoot = (rootPath != null && !rootPath.trim().isEmpty()) ? new File(rootPath.trim()) : null;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B0D12"));

        // Barra superior compacta tema AC
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.parseColor("#141822"));
        int pad = (int) (8 * getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad, pad, pad);

        Button backBtn = makeBarButton("‹");
        Button homeBtn = makeBarButton("⌂");
        Button closeBtn = makeBarButton("✕");

        titleView = new TextView(this);
        titleView.setText("overtake.gg — Mods AC");
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(14);
        titleView.setSingleLine(true);
        titleView.setPadding(pad, 0, pad, 0);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleView.setLayoutParams(titleLp);

        bar.addView(backBtn);
        bar.addView(homeBtn);
        bar.addView(titleView);
        bar.addView(closeBtn);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (int) (3 * getResources().getDisplayMetrics().density)));

        webView = new WebView(this);
        webView.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout catBar = new LinearLayout(this);
        catBar.setOrientation(LinearLayout.HORIZONTAL);
        catBar.setBackgroundColor(Color.parseColor("#0F131B"));
        int cp = (int) (4 * getResources().getDisplayMetrics().density);
        catBar.setPadding(cp, cp, cp, cp);

        Button carsTab = makeCatButton("Carros (OT)");
        Button tracksTab = makeCatButton("Pistas (OT)");
        Button awTab = makeCatButton("AssettoWorld");
        carsTab.setOnClickListener(v -> webView.loadUrl(URL_CARS));
        tracksTab.setOnClickListener(v -> webView.loadUrl(URL_TRACKS));
        awTab.setOnClickListener(v -> webView.loadUrl(URL_ASSETTOWORLD));

        catBar.addView(carsTab);
        catBar.addView(tracksTab);
        catBar.addView(awTab);

        root.addView(bar);
        root.addView(catBar);
        root.addView(progressBar);
        root.addView(webView);
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                String t = view.getTitle();
                if (t != null && !t.isEmpty()) titleView.setText(t);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress >= 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                }
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            if (acRoot == null || !new File(acRoot, "acs.exe").exists()) {
                Toast.makeText(this, "Pasta do Assetto Corsa inválida.", Toast.LENGTH_LONG).show();
                return;
            }
            String cookie = CookieManager.getInstance().getCookie(url);
            downloadAndInstall(url, userAgent, cookie);
        });

        backBtn.setOnClickListener(v -> {
            if (webView.canGoBack()) webView.goBack();
            else finish();
        });
        homeBtn.setOnClickListener(v -> webView.loadUrl(HOME_URL));
        closeBtn.setOnClickListener(v -> finish());

        webView.loadUrl(HOME_URL);
    }

    private Button makeCatButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#1D2330"));
        int m = (int) (3 * getResources().getDisplayMetrics().density);
        int h = (int) (34 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, h, 1f);
        lp.setMargins(m, 0, m, 0);
        b.setLayoutParams(lp);
        b.setPadding(0, 0, 0, 0);
        return b;
    }

    private Button makeBarButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#E10600"));
        int w = (int) (40 * getResources().getDisplayMetrics().density);
        int h = (int) (36 * getResources().getDisplayMetrics().density);
        int m = (int) (4 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(m, 0, m, 0);
        b.setLayoutParams(lp);
        b.setPadding(0, 0, 0, 0);
        return b;
    }

    private void downloadAndInstall(String urlStr, String userAgent, String cookie) {
        Toast.makeText(this, "Baixando mod...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            File tmp = new File(getCacheDir(), "ac_browser_download.tmp");
            String msg;
            boolean ok = false;
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(60000);
                if (userAgent != null && !userAgent.isEmpty()) conn.setRequestProperty("User-Agent", userAgent);
                if (cookie != null && !cookie.isEmpty()) conn.setRequestProperty("Cookie", cookie);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 400) {
                    throw new Exception("HTTP " + code);
                }
                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
                }
                AcModInstaller.InstallResult res = AcModInstaller.installFromUri(this, Uri.fromFile(tmp), acRoot);
                msg = res.message;
                ok = res.filesExtracted > 0;
            } catch (Exception e) {
                msg = "Erro ao baixar/instalar: " + e.getMessage();
            } finally {
                if (tmp.exists()) tmp.delete();
            }
            final String finalMsg = msg;
            final boolean finalOk = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, finalMsg, Toast.LENGTH_LONG).show();
                if (finalOk) setResult(RESULT_OK);
            });
        }).start();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
