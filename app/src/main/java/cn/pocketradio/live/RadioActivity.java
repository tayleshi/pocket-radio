package cn.pocketradio.live;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.Collections;

public final class RadioActivity extends Activity {
    private static final String HOME = "https://pocket-radio.invalid/index.html";
    private static final Uri DIRECTORY = Uri.parse("https://www.radio-browser.info/");
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private RadioService radio;
    private boolean bound, ready, closed, visible;
    private final Runnable clock = new Runnable() {
        @Override public void run() {
            if (visible) { sendState(); handler.postDelayed(this, 1000); }
        }
    };
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            radio = ((RadioService.LocalBinder) binder).service();
            radio.observer = RadioActivity.this::sendState;
            sendState();
        }
        @Override public void onServiceDisconnected(ComponentName name) { radio = null; sendState(); }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new Commands(), "Radio");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                String path = request.getUrl().getPath();
                if ("https".equals(request.getUrl().getScheme()) && "pocket-radio.invalid".equals(request.getUrl().getHost())
                        && Arrays.asList("/index.html", "/radio.css", "/radio.js").contains(path)) {
                    String mime = path.endsWith(".css") ? "text/css" : path.endsWith(".js") ? "text/javascript"
                        : "text/html";
                    try {
                        return new WebResourceResponse(mime, "UTF-8", 200, "OK", Collections.singletonMap(
                            "Content-Security-Policy", "default-src 'self'; object-src 'none'; frame-src 'none'; base-uri 'none'"),
                            getAssets().open(path.substring(1)));
                    } catch (Exception ignored) { }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                    Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (HOME.equals(url)) { ready = true; applyAppearance(); sendState(); }
            }
        });
        setContentView(web);
        applyAppearance();
        web.loadUrl(HOME);
        bound = bindService(new Intent(this, RadioService.class).setAction(RadioService.LOCAL_BIND), connection, BIND_AUTO_CREATE);
    }

    private void applyAppearance() {
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
        boolean focus = isLandscape();
        int background = Color.parseColor(night ? "#181F1B" : "#EEF2E8");
        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);
        int bars = focus ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            : night ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(bars);
        web.setBackgroundColor(background);
        web.getSettings().setTextZoom(Math.round(100 * getResources().getConfiguration().fontScale));
        if (ready) {
            runJs("window.setTheme&&setTheme(" + night + ")");
            runJs("window.setRadioFocus&&setRadioFocus(" + focus + ")");
        }
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        applyAppearance();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && web != null) applyAppearance();
    }

    private void runJs(String script) { if (ready && !closed) web.evaluateJavascript(script, null); }

    private void sendState() {
        if (radio == null) runJs("window.setRadioState&&setRadioState({status:'unavailable',remaining:0})");
        else runJs("window.setRadioState&&setRadioState(" + radio.status() + ")");
    }

    private final class Commands {
        @JavascriptInterface public void state() { handler.post(RadioActivity.this::sendState); }
        @JavascriptInterface public void play(String json) {
            if (json == null || json.length() > 4200) return;
            handler.post(() -> {
                if (radio == null || closed) return;
                try { radio.play(new JSONObject(json)); } catch (Exception ignored) { }
            });
        }
        @JavascriptInterface public void pause() { handler.post(() -> { if (radio != null) radio.pause(); }); }
        @JavascriptInterface public void focus() {
            handler.post(() -> {
                if (closed) return;
                setRequestedOrientation(isLandscape() ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            });
        }
        @JavascriptInterface public void timer(int result) {
            handler.post(() -> { if (radio != null && result >= 0 && result <= 180) radio.setTimer(result); });
        }
        @JavascriptInterface public void openDirectory() {
            handler.post(() -> {
                if (closed) return;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, DIRECTORY));
                } catch (ActivityNotFoundException ignored) {
                    Toast.makeText(RadioActivity.this, "请安装浏览器后打开电台目录", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    @Override public void onBackPressed() {
        if (!ready) { super.onBackPressed(); return; }
        web.evaluateJavascript("window.radioBack&&radioBack()", result -> {
            if (!"true".equals(result) && !closed) {
                if (isLandscape()) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                else super.onBackPressed();
            }
        });
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        handler.post(clock);
    }

    @Override protected void onStop() {
        visible = false;
        handler.removeCallbacks(clock);
        super.onStop();
    }

    @Override protected void onDestroy() {
        closed = true;
        handler.removeCallbacksAndMessages(null);
        if (radio != null) radio.observer = null;
        if (bound) unbindService(connection);
        web.removeJavascriptInterface("Radio");
        web.destroy();
        super.onDestroy();
    }
}
