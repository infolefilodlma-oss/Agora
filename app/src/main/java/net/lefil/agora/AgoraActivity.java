package net.lefil.agora;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.view.Gravity;

import java.util.Arrays;

public final class AgoraActivity extends Activity {
    private static final String HOME = "https://agora.le-fil.net/";
    private static final int CHOOSE_FILE = 1;

    private WebView web;
    private Button retry;
    private ValueCallback<Uri[]> fileSelection;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        retry = new Button(this);
        retry.setText("Réessayer");
        retry.setVisibility(Button.GONE);
        retry.setOnClickListener(view -> {
            retry.setVisibility(Button.GONE);
            web.reload();
        });
        root.addView(retry, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        setContentView(root);

        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (!request.isForMainFrame() || isAgora(url)) {
                    return false;
                }
                openExternally(url);
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    retry.setVisibility(Button.VISIBLE);
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (!isAgora(Uri.parse(view.getUrl() == null ? "" : view.getUrl()))) {
                    return false;
                }
                if (fileSelection != null) {
                    fileSelection.onReceiveValue(null);
                }
                fileSelection = callback;
                try {
                    startActivityForResult(params.createIntent(), CHOOSE_FILE);
                } catch (ActivityNotFoundException error) {
                    fileSelection = null;
                    callback.onReceiveValue(null);
                }
                return true;
            }
        });
        web.setDownloadListener((url, agent, disposition, type, length) ->
                download(url, agent, disposition, type));
        if (state == null || web.restoreState(state) == null) {
            web.loadUrl(getIntent().getBooleanExtra(MessageNotifications.OPEN_MESSAGES, false)
                    ? HOME + "message" : HOME);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        MessageNotifications.schedule(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("notifications_prompted", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notifications_prompted", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
    }

    private static boolean isAgora(Uri url) {
        return "https".equals(url.getScheme()) && "agora.le-fil.net".equalsIgnoreCase(url.getHost())
                && (url.getPort() == -1 || url.getPort() == 443);
    }

    private void openExternally(Uri url) {
        if (!Arrays.asList("https", "http", "mailto", "tel").contains(url.getScheme())) {
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, url));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "Ce lien ne peut pas être ouvert.", Toast.LENGTH_SHORT).show();
        }
    }

    private void download(String url, String agent, String disposition, String type) {
        Uri uri = Uri.parse(url);
        if (!isAgora(uri)) {
            openExternally(uri);
            return;
        }
        String filename = URLUtil.guessFileName(url, disposition, type);
        DownloadManager.Request request = new DownloadManager.Request(uri)
                .setTitle(filename)
                .addRequestHeader("User-Agent", agent)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, filename);
        String cookies = CookieManager.getInstance().getCookie(url);
        if (cookies != null) {
            request.addRequestHeader("Cookie", cookies);
        }
        try {
            getSystemService(DownloadManager.class).enqueue(request);
        } catch (RuntimeException error) {
            Toast.makeText(this, "Le téléchargement n’a pas démarré.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CHOOSE_FILE && fileSelection != null) {
            Uri[] files = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            if (files != null && Arrays.stream(files).anyMatch(uri -> !"content".equals(uri.getScheme()))) {
                files = null;
            }
            fileSelection.onReceiveValue(files);
            fileSelection = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        web.saveState(state);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onPause() {
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (fileSelection != null) {
            fileSelection.onReceiveValue(null);
            fileSelection = null;
        }
        ((FrameLayout) web.getParent()).removeView(web);
        web.destroy();
        super.onDestroy();
    }
}
