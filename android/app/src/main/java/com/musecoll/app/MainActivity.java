// GitHub 경로: android/app/src/main/java/com/musecoll/app/MainActivity.java
package com.musecoll.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    static final String HOST = "proj-muscol.leejeh0116.workers.dev";
    static final String HOME = "https://" + HOST;
    static WebView web;
    ValueCallback<Uri[]> fileCb;

    /** 알림창/이어폰 버튼 → 웹 화면의 JS로 전달 */
    static void js(final String code) {
        final WebView w = web;
        if (w != null) w.post(() -> { w.resumeTimers(); w.evaluateJavascript(code, null); });
    }

    /** 웹 화면(index.html)이 부르는 연결 통로: window.MuseNative */
    class Bridge {
        @JavascriptInterface
        public void meta(String title, String artist, String art) {
            MediaService.setMeta(getApplicationContext(), title == null ? "" : title, artist == null ? "" : artist, art == null ? "" : art);
        }

        @JavascriptInterface
        public void state(boolean playing, double posMs) {
            MediaService.setState(getApplicationContext(), playing, (long) posMs);
        }

        @JavascriptInterface
        public void pos(double durMs, double posMs) {
            MediaService.setPos(getApplicationContext(), (long) durMs, (long) posMs);
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#0E0E11"));
        getWindow().setNavigationBarColor(Color.parseColor("#0E0E11"));
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }

        WebView w = new WebView(this);
        w.setBackgroundColor(Color.parseColor("#0E0E11"));
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false); // 백그라운드에서 다음 곡 자동 재생에 필요
        s.setAllowFileAccess(false);
        w.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false); // 화면에 안 보여도 웹 화면 프로세스를 얼리지 않게        
        w.addJavascriptInterface(new Bridge(), "MuseNative");

        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
        });

        w.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    startActivityForResult(p.createIntent(), 7);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });

        web = w;
        setContentView(w);
        w.loadUrl(HOME);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 7 && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCb = null;
        }
    }

    /** 뒤로 가기를 눌러도 앱을 끝내지 않고 뒤로 보내서 음악이 계속 나오게 함 */
    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        MediaService.stop();
        if (web != null) {
            web.destroy();
            web = null;
        }
    }
}
