package com.tieba.multi.client;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

/** 内置浏览器：话题页/图片大图（不跳外部浏览器，支持显示图片） */
public class WebActivity extends Activity {
    private WebView web;
    private TextView title;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web);
        web = findViewById(R.id.wWeb);
        title = findViewById(R.id.wTitle);
        String url = getIntent().getStringExtra("url");
        String t = getIntent().getStringExtra("title");
        title.setText(t == null ? "网页" : t);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
        web.setWebViewClient(new WebViewClient());
        if (url != null) web.loadUrl(url);
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
