package com.unique.select.notes;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Android host for the offline Notes & File Manager hybrid application (API 19-37). */
public class MainActivity extends Activity {
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final int REQUEST_ATTACHMENT = 4301;
    private static final int REQUEST_BACKUP = 4302;
    private static final int REQUEST_SAVE_EXPORT = 4303;
    private static final int REQUEST_DEVICE_CREDENTIAL = 4304;
    private static final int REQUEST_SAVE_ATTACHMENT = 4305;
    private static final int REQUEST_NOTIF_PERM = 4306;
    private static final int REQUEST_CAMERA = 4307;
    private static final int REQUEST_FOLDER_TREE = 4308;
    private static final int REQUEST_STORAGE_PERMS = 4309;
    private static final int REQUEST_MANAGE_ALL_FILES = 4310;

    private static volatile WeakReference<MainActivity> liveRef = new WeakReference<>(null);

    private WebView webView;
    private NotesBridge bridge;
    final ExecutorService fileExecutor = Executors.newSingleThreadExecutor();
    private String pickerKind = "image";
    private char[] backupPassword;
    private boolean pageReady;
    private boolean internalActivityPending;
    private boolean wasInBackground;
    private volatile boolean biometricPromptActive;
    private boolean fullscreenEnabled;
    private boolean totalTheatreFullscreen;
    private File pendingSaveFile;
    private String pendingAttachmentPath;
    private File cameraCaptureFile;
    private View customVideoView;
    private WebChromeClient.CustomViewCallback customVideoCallback;
    private FrameLayout rootContainer;
    private NativeTheatreMediaView nativeTheatreView;

    NativeTheatreMediaView getNativeTheatreView() {
        return nativeTheatreView;
    }

    static void notifyLiveUpdate(String script) {
        MainActivity act = liveRef.get();
        if (act != null && !act.isFinishing()) {
            act.evalJs(script);
        }
    }

    static void handleMediaNotificationAction(final Context ctx, final String action) {
        final MainActivity act = liveRef.get();
        if (act == null || act.isFinishing()) {
            if (NoteNotificationHelper.ACTION_MEDIA_STOP.equals(action)) {
                NoteNotificationHelper.cancelMediaNotification(ctx);
            }
            return;
        }
        act.runOnUiThread(new Runnable() {
            @Override public void run() {
                NativeTheatreMediaView v = act.getNativeTheatreView();
                if (v == null || NoteNotificationHelper.ACTION_MEDIA_STOP.equals(action)) {
                    if (v != null) v.releasePlayer();
                    NoteNotificationHelper.cancelMediaNotification(ctx);
                    act.evalJs("window.onNativeMtEvent&&window.onNativeMtEvent('{\"type\":\"action\",\"action\":\"notif-stop\"}')");
                    return;
                }
                if (NoteNotificationHelper.ACTION_MEDIA_PREV.equals(action)) {
                    act.evalJs("window.onNativeMtEvent&&window.onNativeMtEvent('{\"type\":\"action\",\"action\":\"notif-prev\"}')");
                } else if (NoteNotificationHelper.ACTION_MEDIA_NEXT.equals(action)) {
                    act.evalJs("window.onNativeMtEvent&&window.onNativeMtEvent('{\"type\":\"action\",\"action\":\"notif-next\"}')");
                } else if (NoteNotificationHelper.ACTION_MEDIA_REW.equals(action)) {
                    v.seekBy(-10000L);
                } else if (NoteNotificationHelper.ACTION_MEDIA_FWD.equals(action)) {
                    v.seekBy(10000L);
                } else if (NoteNotificationHelper.ACTION_MEDIA_TOGGLE.equals(action)) {
                    v.togglePlayPause();
                }
            }
        });
    }

    static void handleMediaNotificationSeek(final Context ctx, final long posMs) {
        final MainActivity act = liveRef.get();
        if (act == null || act.isFinishing()) return;
        act.runOnUiThread(new Runnable() {
            @Override public void run() {
                NativeTheatreMediaView v = act.getNativeTheatreView();
                if (v != null) {
                    v.seekTo(posMs);
                }
            }
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        liveRef = new WeakReference<>(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.rgb(12, 15, 20)));
        setSystemBars(Color.rgb(12, 15, 20), false);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(12, 15, 20));
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        if (Build.VERSION.SDK_INT >= 21) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        settings.setDefaultTextEncodingName("UTF-8");
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        if (Build.VERSION.SDK_INT >= 17) {
            settings.setMediaPlaybackRequiresUserGesture(false);
        }

        bridge = new NotesBridge(this);
        webView.addJavascriptInterface(bridge, "NativeNotes");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public Bitmap getDefaultVideoPoster() {
                Bitmap poster = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
                poster.eraseColor(Color.rgb(8, 16, 30));
                return poster;
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customVideoView != null) {
                    onHideCustomView();
                    return;
                }
                if (rootContainer == null || view == null) {
                    if (callback != null) callback.onCustomViewHidden();
                    return;
                }
                customVideoView = view;
                customVideoCallback = callback;
                customVideoView.setBackgroundColor(Color.BLACK);
                rootContainer.addView(customVideoView, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
                webView.setVisibility(View.GONE);
            }

            @Override
            public void onHideCustomView() {
                if (customVideoView == null) return;
                if (rootContainer != null) rootContainer.removeView(customVideoView);
                customVideoView = null;
                webView.setVisibility(View.VISIBLE);
                if (customVideoCallback != null) {
                    try { customVideoCallback.onCustomViewHidden(); } catch (Exception ignored) { }
                    customVideoCallback = null;
                }
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (Build.VERSION.SDK_INT >= 21) return intercept(request.getUrl(), request.getRequestHeaders());
                return null;
            }

            @SuppressWarnings("deprecation")
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
                if (Build.VERSION.SDK_INT < 21 && url != null) return intercept(Uri.parse(url), null);
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (Build.VERSION.SDK_INT >= 21) return handleUrl(request.getUrl());
                return false;
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return url != null && handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                dispatchNativeIntent();
                if (NotesWidgetStorage.hasPendingOps(MainActivity.this)
                        || NoteNotificationHelper.hasPendingItems(MainActivity.this)) {
                    evalJs("window.onWidgetPendingSync&&window.onWidgetPendingSync()");
                }
            }
        });

        final FrameLayout root = new FrameLayout(this);
        rootContainer = root;
        root.setBackgroundColor(Color.rgb(12, 15, 20));
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        nativeTheatreView = new NativeTheatreMediaView(this, new NativeTheatreMediaView.Callback() {
            @Override public void onAction(String action, JSONObject payload) {
                try {
                    JSONObject msg = payload != null ? new JSONObject(payload.toString()) : new JSONObject();
                    msg.put("type", "action").put("action", action);
                    evalJs("window.onNativeMtEvent&&window.onNativeMtEvent(" + JSONObject.quote(msg.toString()) + ")");
                } catch (Exception ignored) { }
            }
            @Override public void onProgress(String mediaKey, long posMs, long durMs, boolean playing) {
                try {
                    JSONObject msg = new JSONObject()
                            .put("type", "progress")
                            .put("mediaKey", mediaKey)
                            .put("positionMs", posMs)
                            .put("durationMs", durMs)
                            .put("playing", playing);
                    evalJs("window.onNativeMtEvent&&window.onNativeMtEvent(" + JSONObject.quote(msg.toString()) + ")");
                } catch (Exception ignored) { }
            }
            @Override public void onTracksReady(JSONObject info) {
                try {
                    JSONObject msg = new JSONObject(info.toString());
                    msg.put("type", "tracks");
                    evalJs("window.onNativeMtEvent&&window.onNativeMtEvent(" + JSONObject.quote(msg.toString()) + ")");
                } catch (Exception ignored) { }
            }
            @Override public void onError(String message) {
                try {
                    JSONObject msg = new JSONObject().put("type", "error").put("error", message == null ? "Playback error" : message);
                    evalJs("window.onNativeMtEvent&&window.onNativeMtEvent(" + JSONObject.quote(msg.toString()) + ")");
                } catch (Exception ignored) { }
            }
            @Override public void onTotalFullscreenChanged(boolean active, int orientMode) {
                applyTotalTheatreFullscreen(active, orientMode);
                try {
                    JSONObject msg = new JSONObject()
                            .put("type", "total-fullscreen")
                            .put("active", active)
                            .put("orientMode", orientMode);
                    evalJs("window.onNativeMtEvent&&window.onNativeMtEvent(" + JSONObject.quote(msg.toString()) + ")");
                } catch (Exception ignored) { }
            }
        });
        root.addView(nativeTheatreView, new FrameLayout.LayoutParams(1, 1));
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    if (totalTheatreFullscreen) {
                        v.setPadding(0, 0, 0, 0);
                        return WindowInsets.CONSUMED;
                    }
                    android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                    int topPad = fullscreenEnabled ? 0 : bars.top;
                    int botPad = Math.max(bars.bottom, ime.bottom);
                    v.setPadding(bars.left, topPad, bars.right, botPad);
                    return WindowInsets.CONSUMED;
                }
            });
        }
        setContentView(root);
        applyStealthPresentation();
        webView.loadUrl("https://" + ASSET_HOST + "/assets/notes/index.html");
        if (!NotesStealthManager.isWidgetsSuppressed(this)) {
            if (NoteNotificationHelper.isQuickEnabled(this)) {
                requestNotificationPermissionIfNeeded();
                NoteNotificationHelper.showQuickCapture(this);
            }
        }
    }

    @SuppressWarnings("deprecation")
    void applyStealthPresentation() {
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                boolean calc = NotesStealthManager.isCalculatorDisguised(this);
                String customTitle = NotesStealthManager.getCustomTitle(this);
                String customIconPath = NotesStealthManager.getCustomIconPath(this);
                String title = calc ? "Calculator" : ((customTitle == null || customTitle.trim().isEmpty()) ? getString(R.string.app_name) : customTitle.trim());
                Bitmap bmp = null;
                if (!calc && customIconPath != null && !customIconPath.isEmpty()) {
                    try (InputStream in = WebAttachmentStorage.openPlainStream(this, customIconPath)) {
                        Bitmap raw = BitmapFactory.decodeStream(in);
                        if (raw != null) {
                            bmp = Bitmap.createScaledBitmap(raw, 192, 192, true);
                            if (raw != bmp) raw.recycle();
                        }
                    } catch (Exception ignored) { }
                }
                if (bmp == null) {
                    bmp = BitmapFactory.decodeResource(getResources(), calc ? R.mipmap.ic_calc_launcher : R.mipmap.ic_notes_launcher);
                }
                int c = calc ? Color.rgb(20, 20, 20) : Color.rgb(12, 15, 20);
                setTaskDescription(new ActivityManager.TaskDescription(title, bmp, c));
            } catch (Exception ignored) { }
        }
    }

    private boolean handleUrl(Uri uri) {
        if ("https".equals(uri.getScheme()) && ASSET_HOST.equals(uri.getHost())) return false;
        if ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) openExternalUrl(uri.toString());
        return true;
    }

    void openExternalUrl(String url) {
        try {
            internalActivityPending = true;
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) { }
    }

    void setSystemBars(int color, boolean lightTheme) {
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                Window w = getWindow();
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(fullscreenEnabled ? Color.TRANSPARENT : color);
                w.setNavigationBarColor(color);
                if (Build.VERSION.SDK_INT >= 23) {
                    int flags = w.getDecorView().getSystemUiVisibility();
                    if (lightTheme) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    w.getDecorView().setSystemUiVisibility(flags);
                }
            } catch (Exception ignored) { }
        }
    }

    @SuppressWarnings("deprecation")
    void setFullscreen(final boolean enabled) {
        fullscreenEnabled = enabled;
        try {
            Window w = getWindow();
            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.layoutInDisplayCutoutMode = enabled
                        ? (Build.VERSION.SDK_INT >= 30
                            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES)
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
                w.setAttributes(lp);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(!enabled);
                if (enabled) w.setStatusBarColor(Color.TRANSPARENT);
                WindowInsetsController wic = w.getInsetsController();
                if (wic != null) {
                    if (enabled) {
                        wic.hide(WindowInsets.Type.statusBars());
                        wic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    } else {
                        wic.show(WindowInsets.Type.statusBars());
                    }
                }
                if (webView != null && webView.getParent() instanceof View) {
                    ((View) webView.getParent()).requestApplyInsets();
                }
            } else {
                w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                if (Build.VERSION.SDK_INT >= 21 && enabled) {
                    w.setStatusBarColor(Color.TRANSPARENT);
                }
                int flags = w.getDecorView().getSystemUiVisibility();
                if (enabled) {
                    flags |= View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_FULLSCREEN;
                    if (Build.VERSION.SDK_INT >= 19) flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
                } else {
                    flags &= ~(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
                w.getDecorView().setSystemUiVisibility(flags);
            }
        } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    void applyTotalTheatreFullscreen(final boolean active, final int orientMode) {
        totalTheatreFullscreen = active;
        try {
            if (active) {
                int reqOrient = ActivityInfo.SCREEN_ORIENTATION_SENSOR;
                if (orientMode == 1) reqOrient = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
                else if (orientMode == 2) reqOrient = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
                setRequestedOrientation(reqOrient);
            } else {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }
        } catch (Exception ignored) { }
        try {
            Window w = getWindow();
            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.layoutInDisplayCutoutMode = (active || fullscreenEnabled)
                        ? (Build.VERSION.SDK_INT >= 30
                            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES)
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
                w.setAttributes(lp);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(!(active || fullscreenEnabled));
                WindowInsetsController wic = w.getInsetsController();
                if (wic != null) {
                    if (active) {
                        wic.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                        wic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    } else if (fullscreenEnabled) {
                        wic.show(WindowInsets.Type.navigationBars());
                        wic.hide(WindowInsets.Type.statusBars());
                    } else {
                        wic.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    }
                }
            } else {
                int flags = w.getDecorView().getSystemUiVisibility();
                if (active) {
                    flags |= View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN;
                    if (Build.VERSION.SDK_INT >= 19) flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
                } else {
                    flags &= ~(View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
                }
                w.getDecorView().setSystemUiVisibility(flags);
            }
            if (active) {
                w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
                if (Build.VERSION.SDK_INT >= 21) {
                    w.setStatusBarColor(Color.TRANSPARENT);
                    w.setNavigationBarColor(Color.TRANSPARENT);
                }
            } else {
                w.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            }
            if (rootContainer != null) {
                if (active) {
                    rootContainer.setBackgroundColor(Color.BLACK);
                    rootContainer.setPadding(0, 0, 0, 0);
                    rootContainer.requestLayout();
                } else {
                    rootContainer.setBackgroundColor(Color.rgb(12, 15, 20));
                    if (Build.VERSION.SDK_INT >= 30) rootContainer.requestApplyInsets();
                }
            }
            if (nativeTheatreView != null) {
                nativeTheatreView.refreshFullscreenSurfaceBg();
                if (active) {
                    FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT);
                    fp.leftMargin = 0;
                    fp.topMargin = 0;
                    nativeTheatreView.setLayoutParams(fp);
                    nativeTheatreView.setVisibility(View.VISIBLE);
                    nativeTheatreView.bringToFront();
                } else {
                    setFullscreen(fullscreenEnabled);
                }
            }
        } catch (Exception ignored) { }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && totalTheatreFullscreen && nativeTheatreView != null) {
            applyTotalTheatreFullscreen(true, nativeTheatreView.getTotalOrientMode());
        } else if (hasFocus && fullscreenEnabled) {
            setFullscreen(true);
        }
    }

    void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                internalActivityPending = true;
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIF_PERM);
            }
        }
    }

    boolean hasAllStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try { return Environment.isExternalStorageManager(); } catch (Exception ignored) { return false; }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    void requestAllStorageAccess() {
        if (hasAllStorageAccess()) {
            evalJs("window.onStoragePermissionChanged&&window.onStoragePermissionChanged(true)");
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                internalActivityPending = true;
                startActivityForResult(intent, REQUEST_MANAGE_ALL_FILES);
                return;
            } catch (Exception ignored) {
                try {
                    Intent fallback = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    internalActivityPending = true;
                    startActivityForResult(fallback, REQUEST_MANAGE_ALL_FILES);
                    return;
                } catch (Exception ignored2) { }
            }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            internalActivityPending = true;
            requestPermissions(new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQUEST_STORAGE_PERMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIF_PERM) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) NoteNotificationHelper.showQuickCapture(this);
            evalJs("window.onNotifPermissionResult&&window.onNotifPermissionResult(" + granted + ")");
        } else if (requestCode == REQUEST_STORAGE_PERMS) {
            evalJs("window.onStoragePermissionChanged&&window.onStoragePermissionChanged(" + hasAllStorageAccess() + ")");
        }
    }

    void chooseAttachment(String kind) {
        pickerKind = kind == null ? "image" : kind;
        boolean isMtRef = pickerKind.startsWith("mt-");
        boolean isGif = "bg-gif".equals(pickerKind);
        boolean isImage = "image".equals(pickerKind) || "mt-image".equals(pickerKind) || "cover".equals(pickerKind) || "bulk-cover".equals(pickerKind) || "feature".equals(pickerKind) || "bg-image".equals(pickerKind) || "shortcut-icon".equals(pickerKind) || "custom-app-icon".equals(pickerKind) || "trackball-img".equals(pickerKind) || "cursor-img".equals(pickerKind) || "watermark-logo".equals(pickerKind);
        boolean isVideo = "video".equals(pickerKind) || "mt-video".equals(pickerKind) || "bg-video".equals(pickerKind);
        boolean isAudio = "audio".equals(pickerKind) || "mt-audio".equals(pickerKind) || "mt-ext-audio".equals(pickerKind) || "bg-audio".equals(pickerKind) || "theme-audio".equals(pickerKind);
        boolean isSubtitle = "subtitle".equals(pickerKind);
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType(isGif ? "image/gif" : (isSubtitle ? "*/*" : (isImage ? "image/*" : (isVideo ? "video/*" : (isAudio ? "audio/*" : "*/*")))));
        if (!isMtRef && ("folder-file".equals(pickerKind) || "standalone-file".equals(pickerKind) || "file".equals(pickerKind) || "video".equals(pickerKind))) {
            picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= 19) picker.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        internalActivityPending = true;
        startActivityForResult(picker, REQUEST_ATTACHMENT);
    }

    void chooseExternalFiles() {
        pickerKind = "standalone-file";
        Intent picker = new Intent(Intent.ACTION_GET_CONTENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        if (Build.VERSION.SDK_INT >= 18) picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        internalActivityPending = true;
        startActivityForResult(Intent.createChooser(picker, "Import Files (Storage / File Manager)"), REQUEST_ATTACHMENT);
    }

    void chooseFolderTree() {
        if (Build.VERSION.SDK_INT < 21) {
            evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote("Folder tree import requires Android 5.0+.") + ")");
            return;
        }
        pickerKind = "folder-tree";
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        internalActivityPending = true;
        startActivityForResult(intent, REQUEST_FOLDER_TREE);
    }

    void chooseCameraImage(String kind) {
        pickerKind = kind == null ? "image" : kind;
        try {
            File dir = new File(getCacheDir(), "camera");
            dir.mkdirs();
            cameraCaptureFile = new File(dir, "cam-" + System.currentTimeMillis() + ".jpg");
            Uri outUri = NativeFileProvider.exposeWritable(this, cameraCaptureFile);
            Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            cam.putExtra(MediaStore.EXTRA_OUTPUT, outUri);
            cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            internalActivityPending = true;
            startActivityForResult(cam, REQUEST_CAMERA);
        } catch (Exception e) {
            evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote("Camera unavailable on this device.") + ")");
        }
    }

    void chooseBackup(String password) {
        pickerKind = "backup";
        NoteNotificationHelper.cancelMediaNotification(this);
        if (nativeTheatreView != null) {
            nativeTheatreView.destroyCompletely();
            nativeTheatreView = null;
        }
        clearBackupPassword();
        backupPassword = password == null || password.isEmpty() ? null : password.toCharArray();
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        internalActivityPending = true;
        startActivityForResult(picker, REQUEST_BACKUP);
    }

    void saveExportToDevice(File archiveFile, String mimeType) {
        pendingSaveFile = archiveFile;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType == null ? "application/octet-stream" : mimeType);
        intent.putExtra(Intent.EXTRA_TITLE, archiveFile.getName());
        internalActivityPending = true;
        startActivityForResult(intent, REQUEST_SAVE_EXPORT);
    }

    void saveAttachmentToDevice(String path, String name, String mimeType) {
        pendingAttachmentPath = path;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType == null || mimeType.isEmpty() ? "application/octet-stream" : mimeType);
        intent.putExtra(Intent.EXTRA_TITLE, (name == null || name.trim().isEmpty()) ? "attachment" : name);
        internalActivityPending = true;
        startActivityForResult(intent, REQUEST_SAVE_ATTACHMENT);
    }

    @SuppressWarnings("deprecation")
    boolean isBiometricAvailable() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                BiometricManager bm = (BiometricManager) getSystemService(Context.BIOMETRIC_SERVICE);
                if (bm != null) {
                    int bio = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.BIOMETRIC_WEAK);
                    if (bio == BiometricManager.BIOMETRIC_SUCCESS) return true;
                    int dev = bm.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                    if (dev == BiometricManager.BIOMETRIC_SUCCESS) return true;
                }
            } catch (Exception ignored) { }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                BiometricManager bm = (BiometricManager) getSystemService(Context.BIOMETRIC_SERVICE);
                if (bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS) return true;
            } catch (Exception ignored) { }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                Object fm = getSystemService("fingerprint");
                if (fm != null) {
                    boolean hw = (Boolean) fm.getClass().getMethod("isHardwareDetected").invoke(fm);
                    boolean enr = (Boolean) fm.getClass().getMethod("hasEnrolledFingerprints").invoke(fm);
                    if (hw && enr) return true;
                }
            } catch (Exception ignored) { }
        }
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardSecure()) return true;
            } catch (Exception ignored) { }
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    void authenticateBiometric(final String title, final String subtitle, final boolean hasInAppFallback) {
        if (biometricPromptActive) return;
        final String t = (title == null || title.isEmpty()) ? "Unlock Notes" : title;
        final String s = (subtitle == null || subtitle.isEmpty()) ? "Verify your identity" : subtitle;

        // API 28+: BiometricPrompt — ask ONCE cleanly; on cancel/ignore immediately fall back to PIN/Password
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                BiometricPrompt.Builder builder = new BiometricPrompt.Builder(this)
                        .setTitle(t)
                        .setSubtitle(s);

                if (Build.VERSION.SDK_INT >= 30) {
                    BiometricManager bm = (BiometricManager) getSystemService(Context.BIOMETRIC_SERVICE);
                    boolean bioReady = bm != null && bm.canAuthenticate(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.BIOMETRIC_WEAK)
                            == BiometricManager.BIOMETRIC_SUCCESS;
                    if (bioReady && hasInAppFallback) {
                        builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK);
                        builder.setNegativeButton("Use PIN / Password", getMainExecutor(), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                biometricPromptActive = false;
                                notifyBiometric(false, "fallback");
                            }
                        });
                    } else if (bioReady) {
                        builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                    } else {
                        builder.setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                    }
                } else {
                    builder.setNegativeButton("Use PIN / Password", getMainExecutor(), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) {
                            biometricPromptActive = false;
                            notifyBiometric(false, "fallback");
                        }
                    });
                }

                BiometricPrompt prompt = builder.build();
                CancellationSignal signal = new CancellationSignal();
                biometricPromptActive = true;
                prompt.authenticate(signal, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        biometricPromptActive = false;
                        notifyBiometric(true, "ok");
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        biometricPromptActive = false;
                        String reason = (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS
                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT
                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE)
                                ? "unavailable" : "fallback";
                        notifyBiometric(false, reason);
                    }
                });
                return;
            } catch (Exception ignored) {
                biometricPromptActive = false;
            }
        }

        // API 21-27 only (no BiometricPrompt): single device credential prompt
        if (tryDeviceCredentialFallback(t, s)) return;
        notifyBiometric(false, "unavailable");
    }

    @SuppressWarnings("deprecation")
    private boolean tryDeviceCredentialFallback(String title, String subtitle) {
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardSecure()) {
                    Intent intent = km.createConfirmDeviceCredentialIntent(title, subtitle);
                    if (intent != null) {
                        internalActivityPending = true;
                        startActivityForResult(intent, REQUEST_DEVICE_CREDENTIAL);
                        return true;
                    }
                }
            } catch (Exception ignored) { }
        }
        return false;
    }

    private void notifyBiometric(final boolean ok, final String reason) {
        evalJs("window.onBiometricResult&&window.onBiometricResult(" + ok + "," + JSONObject.quote(reason) + ")");
    }

    void evalJs(final String script) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(script, null);
                }
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_DEVICE_CREDENTIAL) {
            notifyBiometric(resultCode == RESULT_OK, resultCode == RESULT_OK ? "ok" : "cancelled");
            return;
        }
        if (requestCode == REQUEST_MANAGE_ALL_FILES) {
            evalJs("window.onStoragePermissionChanged&&window.onStoragePermissionChanged(" + hasAllStorageAccess() + ")");
            return;
        }
        if (requestCode == REQUEST_SAVE_EXPORT) {
            final File src = pendingSaveFile;
            pendingSaveFile = null;
            if (resultCode != RESULT_OK || data == null || data.getData() == null || src == null) return;
            final Uri destUri = data.getData();
            fileExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try (InputStream in = new FileInputStream(src);
                         OutputStream out = getContentResolver().openOutputStream(destUri)) {
                        if (out == null) throw new IllegalStateException("Could not write to selected location.");
                        byte[] buf = new byte[32 * 1024];
                        int n;
                        while ((n = in.read(buf)) >= 0) if (n > 0) out.write(buf, 0, n);
                        evalJs("window.onNativeToast&&window.onNativeToast(" + JSONObject.quote("Saved " + src.getName()) + ")");
                    } catch (Exception error) {
                        evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote(message(error)) + ")");
                    }
                }
            });
            return;
        }
        if (requestCode == REQUEST_SAVE_ATTACHMENT) {
            final String attPath = pendingAttachmentPath;
            pendingAttachmentPath = null;
            if (resultCode != RESULT_OK || data == null || data.getData() == null || attPath == null) return;
            final Uri destUri = data.getData();
            fileExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        String safe = bridge.safeAttachmentPathPublic(attPath);
                        try (OutputStream out = getContentResolver().openOutputStream(destUri)) {
                            if (out == null) throw new IllegalStateException("Could not open destination file.");
                            WebAttachmentStorage.copyPlainToStream(MainActivity.this, new File(safe), out);
                        }
                        evalJs("window.onNativeToast&&window.onNativeToast(" + JSONObject.quote("File saved to device.") + ")");
                    } catch (Exception error) {
                        evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote(message(error)) + ")");
                    }
                }
            });
            return;
        }
        if (requestCode == REQUEST_CAMERA) {
            final File photo = cameraCaptureFile;
            cameraCaptureFile = null;
            final String kind = pickerKind;
            if (resultCode != RESULT_OK || photo == null || !photo.isFile() || photo.length() == 0) {
                if (photo != null) photo.delete();
                return;
            }
            fileExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        String output = bridge.savePickedAttachment(kind, Uri.fromFile(photo)).toString();
                        evalJs("window.onNativeAttachment&&window.onNativeAttachment(" + JSONObject.quote(output) + ")");
                    } catch (Exception error) {
                        evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote(message(error)) + ")");
                    } finally {
                        photo.delete();
                    }
                }
            });
            return;
        }
        if (requestCode == REQUEST_FOLDER_TREE) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
            final Uri treeUri = data.getData();
            fileExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        String out = bridge.savePickedTree(treeUri).toString();
                        evalJs("window.onNativeFolderTree&&window.onNativeFolderTree(" + JSONObject.quote(out) + ")");
                    } catch (Exception error) {
                        evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote(message(error)) + ")");
                    }
                }
            });
            return;
        }
        if (requestCode != REQUEST_ATTACHMENT && requestCode != REQUEST_BACKUP) return;
        if (resultCode != RESULT_OK || data == null) {
            NoteNotificationHelper.cancelMediaNotification(this);
        if (nativeTheatreView != null) {
            nativeTheatreView.destroyCompletely();
            nativeTheatreView = null;
        }
        clearBackupPassword();
            return;
        }

        final List<Uri> uris = new ArrayList<>();
        ClipData clip = Build.VERSION.SDK_INT >= 16 ? data.getClipData() : null;
        if (clip != null && clip.getItemCount() > 0) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri u = clip.getItemAt(i).getUri();
                if (u != null) uris.add(u);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            NoteNotificationHelper.cancelMediaNotification(this);
        if (nativeTheatreView != null) {
            nativeTheatreView.destroyCompletely();
            nativeTheatreView = null;
        }
        clearBackupPassword();
            return;
        }

        final boolean backup = requestCode == REQUEST_BACKUP;
        final String kind = pickerKind;
        final char[] password = backupPassword;
        backupPassword = null;

        fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (backup) {
                        String output = bridge.readBackup(uris.get(0), password);
                        String token = bridge.stageBackupPayload(output);
                        evalJs("window.beginBackupImport&&window.beginBackupImport("
                                + JSONObject.quote(token) + "," + output.length() + ")");
                    } else if (kind != null && kind.startsWith("mt-")) {
                        Uri refUri = uris.get(0);
                        if (Build.VERSION.SDK_INT >= 19) {
                            try { getContentResolver().takePersistableUriPermission(refUri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
                        }
                        String output = bridge.resolvePickedReference(kind, refUri).toString();
                        evalJs("window.onNativeAttachment&&window.onNativeAttachment(" + JSONObject.quote(output) + ")");
                    } else if (uris.size() == 1) {
                        String output = bridge.savePickedAttachment(kind, uris.get(0)).toString();
                        evalJs("window.onNativeAttachment&&window.onNativeAttachment(" + JSONObject.quote(output) + ")");
                    } else {
                        JSONArray arr = new JSONArray();
                        for (Uri uri : uris) arr.put(bridge.savePickedAttachment(kind, uri));
                        JSONObject batch = new JSONObject().put("ok", true).put("batch", arr);
                        evalJs("window.onNativeAttachment&&window.onNativeAttachment(" + JSONObject.quote(batch.toString()) + ")");
                    }
                } catch (Exception error) {
                    evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote(message(error)) + ")");
                } finally {
                    if (password != null) java.util.Arrays.fill(password, '\0');
                }
            }
        });
    }

    private void clearBackupPassword() {
        if (backupPassword != null) {
            java.util.Arrays.fill(backupPassword, '\0');
            backupPassword = null;
        }
    }

    private void dispatchNativeIntent() {
        if (!pageReady || getIntent() == null) return;
        if (getIntent().getBooleanExtra("dialer_unlocked", false)) {
            evalJs("window.unlockCalculatorDisguiseFromNative&&window.unlockCalculatorDisguiseFromNative()");
            getIntent().removeExtra("dialer_unlocked");
        }
        String remId = getIntent().getStringExtra("open_reminder_id");
        if (remId != null && !remId.isEmpty()) {
            String remKind = getIntent().getStringExtra("open_reminder_kind");
            boolean remPriv = getIntent().getBooleanExtra("open_reminder_priv", false);
            evalJs("window.openReminderTarget&&window.openReminderTarget("
                    + JSONObject.quote(remId) + ","
                    + JSONObject.quote(remKind == null ? "note" : remKind) + ","
                    + remPriv + ")");
            getIntent().removeExtra("open_reminder_id");
            getIntent().removeExtra("open_reminder_kind");
            getIntent().removeExtra("open_reminder_priv");
            return;
        }
        String openMtNoteId = getIntent().getStringExtra("open_mt_note_id");
        if (openMtNoteId != null) {
            String mtKind = getIntent().getStringExtra("open_mt_kind");
            boolean mtPriv = getIntent().getBooleanExtra("open_mt_priv", false);
            evalJs("window.openNoteFromMediaNotif&&window.openNoteFromMediaNotif("
                    + JSONObject.quote(openMtNoteId) + ","
                    + JSONObject.quote(mtKind == null ? "note" : mtKind) + ","
                    + mtPriv + ")");
            getIntent().removeExtra("open_mt_note_id");
            getIntent().removeExtra("open_mt_kind");
            getIntent().removeExtra("open_mt_priv");
            return;
        }
        String openNoteId = getIntent().getStringExtra("open_note_id");
        if (openNoteId != null && !openNoteId.isEmpty()) {
            evalJs("window.openNoteById&&window.openNoteById(" + JSONObject.quote(openNoteId) + ")");
            getIntent().removeExtra("open_note_id");
            return;
        }
        String openFolderId = getIntent().getStringExtra("open_folder_id");
        if (openFolderId != null && !openFolderId.isEmpty()) {
            evalJs("window.openFolderById&&window.openFolderById(" + JSONObject.quote(openFolderId) + ")");
            getIntent().removeExtra("open_folder_id");
            return;
        }
        String action = getIntent().getStringExtra("native_action");
        String actName = getIntent().getAction();
        if ("quick_capture".equals(action)) {
            evalJs("window.openNewNoteFromNotif&&window.openNewNoteFromNotif()");
        } else if (action != null && !action.isEmpty()) {
            evalJs("window.onNativeWidgetAction&&window.onNativeWidgetAction(" + JSONObject.quote(action) + ")");
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(actName)) {
            final ArrayList<Uri> streams = getIntent().getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            CharSequence cs = getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
            final String extraText = cs == null ? "" : cs.toString();
            setIntent(new Intent(this, MainActivity.class));
            if (streams != null && !streams.isEmpty()) {
                fileExecutor.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            String res = bridge.saveSharedUris(streams, extraText).toString();
                            evalJs("window.onNativeSharedImport&&window.onNativeSharedImport(" + JSONObject.quote(res) + ")");
                        } catch (Exception error) {
                            evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote(message(error)) + ")");
                        }
                    }
                });
            }
        } else if (Intent.ACTION_SEND.equals(actName)) {
            final Uri streamUri = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
            CharSequence shared = getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
            final String extraText = shared == null ? "" : shared.toString();
            setIntent(new Intent(this, MainActivity.class));
            if (streamUri != null) {
                fileExecutor.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            ArrayList<Uri> one = new ArrayList<>();
                            one.add(streamUri);
                            String res = bridge.saveSharedUris(one, extraText).toString();
                            evalJs("window.onNativeSharedImport&&window.onNativeSharedImport(" + JSONObject.quote(res) + ")");
                        } catch (Exception error) {
                            evalJs("window.onNativeError&&window.onNativeError(" + JSONObject.quote(message(error)) + ")");
                        }
                    }
                });
            } else if (!extraText.isEmpty()) {
                evalJs("window.receiveSharedText&&window.receiveSharedText(" + JSONObject.quote(extraText) + ")");
            }
        }
        getIntent().removeExtra("native_action");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        dispatchNativeIntent();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!internalActivityPending && !biometricPromptActive && !isChangingConfigurations()) {
            wasInBackground = true;
            evalJs("window.onStealthBackgroundReset&&window.onStealthBackgroundReset()");
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            if (NativeFileProvider.syncAllWritableChanges(this) && pageReady) {
                evalJs("window.onExternalFileSynced&&window.onExternalFileSynced()");
            }
        } catch (Throwable ignored) { }
        if (internalActivityPending) {
            internalActivityPending = false;
            return;
        }
        if (biometricPromptActive) return;
        if (wasInBackground && pageReady) {
            wasInBackground = false;
            evalJs("window.onAppResumeLockCheck&&window.onAppResumeLockCheck()");
        }
        if (pageReady) {
            evalJs("window.onStoragePermissionChanged&&window.onStoragePermissionChanged(" + hasAllStorageAccess() + ")");
            if (NotesWidgetStorage.hasPendingOps(this) || NoteNotificationHelper.hasPendingItems(this)) {
                evalJs("window.onWidgetPendingSync&&window.onWidgetPendingSync()");
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!NotesStealthManager.isWidgetsSuppressed(this) && NoteNotificationHelper.isQuickEnabled(this)) {
            if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                NoteNotificationHelper.showQuickCapture(this);
            }
        }
        if (pageReady) {
            evalJs("window.onStoragePermissionChanged&&window.onStoragePermissionChanged(" + hasAllStorageAccess() + ")");
            if (NotesWidgetStorage.hasPendingOps(this) || NoteNotificationHelper.hasPendingItems(this)) {
                evalJs("window.onWidgetPendingSync&&window.onWidgetPendingSync()");
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (nativeTheatreView != null && nativeTheatreView.isTotalFullscreen()) {
            nativeTheatreView.exitTotalFullscreen();
            return;
        }
        if (webView == null) {
            super.onBackPressed();
            return;
        }
        webView.evaluateJavascript("window.handleBackFromAndroid?window.handleBackFromAndroid():false", value -> {
            if (!"true".equals(value)) MainActivity.this.finish();
        });
    }

    private static final class BoundedRafInputStream extends InputStream {
        private final RandomAccessFile raf;
        private long remaining;

        BoundedRafInputStream(RandomAccessFile raf, long start, long length) throws IOException {
            this.raf = raf;
            this.remaining = length;
            raf.seek(start);
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) return -1;
            int b = raf.read();
            if (b >= 0) remaining--;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int toRead = (int) Math.min(len, remaining);
            int n = raf.read(b, off, toRead);
            if (n > 0) remaining -= n;
            return n;
        }

        @Override
        public void close() throws IOException {
            raf.close();
        }
    }

    private static final class BoundedStream extends InputStream {
        private final InputStream in;
        private final java.io.Closeable extraCloseable;
        private long remaining;

        BoundedStream(InputStream in, long length, java.io.Closeable extraCloseable) {
            this.in = in;
            this.remaining = length;
            this.extraCloseable = extraCloseable;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) return -1;
            int v = in.read();
            if (v >= 0) remaining--;
            return v;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int toRead = (int) Math.min(len, remaining);
            int n = in.read(b, off, toRead);
            if (n > 0) remaining -= n;
            return n;
        }

        @Override
        public void close() throws IOException {
            try { in.close(); } finally {
                if (extraCloseable != null) {
                    try { extraCloseable.close(); } catch (Exception ignored) { }
                }
            }
        }
    }

    private static long[] parseByteRange(Map<String, String> reqHeaders, long total) {
        if (total <= 0 || reqHeaders == null) return new long[]{0L, total - 1L, 0L};
        String rangeHdr = null;
        for (Map.Entry<String, String> e : reqHeaders.entrySet()) {
            if ("range".equalsIgnoreCase(e.getKey())) { rangeHdr = e.getValue(); break; }
        }
        if (rangeHdr == null || !rangeHdr.trim().toLowerCase().startsWith("bytes=")) {
            return new long[]{0L, total - 1L, 0L};
        }
        String spec = rangeHdr.trim().substring(6).split(",")[0].trim();
        String[] parts = spec.split("-", -1);
        long start = 0, end = total - 1;
        try {
            if (parts[0].isEmpty() && parts.length > 1 && !parts[1].isEmpty()) {
                start = Math.max(0, total - Long.parseLong(parts[1]));
            } else {
                if (!parts[0].isEmpty()) start = Long.parseLong(parts[0]);
                if (parts.length > 1 && !parts[1].isEmpty()) end = Math.min(total - 1, Long.parseLong(parts[1]));
            }
        } catch (NumberFormatException ignored) { start = 0; end = total - 1; }
        if (start >= total || end < start) return null;
        return new long[]{start, end, 1L};
    }

    private static WebResourceResponse buildRangeResponse(String finalMime, String enc, long total, long[] range, InputStream stream) {
        if (Build.VERSION.SDK_INT < 21) return new WebResourceResponse(finalMime, enc, stream);
        if (range == null) {
            Map<String, String> hdr416 = new HashMap<>();
            hdr416.put("Content-Range", "bytes */" + total);
            return new WebResourceResponse("text/plain", "UTF-8", 416, "Range Not Satisfiable", hdr416, new ByteArrayInputStream(new byte[0]));
        }
        Map<String, String> hdrs = new HashMap<>();
        if (total > 0) hdrs.put("Accept-Ranges", "bytes");
        if (range[2] == 1L) {
            long contentLen = (range[1] - range[0]) + 1;
            hdrs.put("Content-Range", "bytes " + range[0] + "-" + range[1] + "/" + total);
            hdrs.put("Content-Length", String.valueOf(contentLen));
            return new WebResourceResponse(finalMime, enc, 206, "Partial Content", hdrs, stream);
        }
        if (total > 0) hdrs.put("Content-Length", String.valueOf(total));
        return new WebResourceResponse(finalMime, enc, 200, "OK", hdrs, stream);
    }

    private static WebResourceResponse serveSeekableFile(File target, String finalMime, Map<String, String> reqHeaders) throws IOException {
        String enc = finalMime.startsWith("text/") || "application/json".equals(finalMime) ? "UTF-8" : null;
        long total = target.length();
        long[] range = parseByteRange(reqHeaders, total);
        if (range == null) return buildRangeResponse(finalMime, enc, total, null, new ByteArrayInputStream(new byte[0]));
        if (Build.VERSION.SDK_INT >= 21 && range[2] == 1L) {
            RandomAccessFile raf = new RandomAccessFile(target, "r");
            return buildRangeResponse(finalMime, enc, total, range, new BoundedRafInputStream(raf, range[0], (range[1] - range[0]) + 1));
        }
        return buildRangeResponse(finalMime, enc, total, range, new FileInputStream(target));
    }

    private String resolveExactMediaMime(String rawMime, Uri contentUri, String nameHint) {
        String m = rawMime == null ? "" : rawMime.trim().toLowerCase();
        boolean isWildcard = m.isEmpty() || "application/octet-stream".equals(m) || m.endsWith("/*");
        if (!isWildcard) return rawMime.trim();
        if (contentUri != null) {
            try {
                String cr = getContentResolver().getType(contentUri);
                if (cr != null && !cr.trim().isEmpty() && !"application/octet-stream".equalsIgnoreCase(cr) && !cr.endsWith("/*")) {
                    return cr.trim();
                }
            } catch (Exception ignored) { }
            try (android.database.Cursor cur = getContentResolver().query(contentUri,
                    new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cur != null && cur.moveToFirst() && !cur.isNull(0)) {
                    String dn = cur.getString(0);
                    if (dn != null && !dn.trim().isEmpty()) {
                        String dm = mimeType(dn);
                        if (!"application/octet-stream".equals(dm)) return dm;
                    }
                }
            } catch (Exception ignored) { }
        }
        if (nameHint != null && !nameHint.trim().isEmpty()) {
            String hm = mimeType(nameHint);
            if (!"application/octet-stream".equals(hm)) return hm;
        }
        if (contentUri != null && contentUri.getLastPathSegment() != null) {
            String lm = mimeType(contentUri.getLastPathSegment());
            if (!"application/octet-stream".equals(lm)) return lm;
        }
        if ("video/*".equals(m)) return "video/mp4";
        if ("audio/*".equals(m)) return "audio/mpeg";
        if ("image/*".equals(m)) return "image/jpeg";
        return m.isEmpty() ? "application/octet-stream" : m;
    }

    private WebResourceResponse serveContentUri(Uri contentUri, String finalMime, Map<String, String> reqHeaders) throws IOException {
        finalMime = resolveExactMediaMime(finalMime, contentUri, null);
        String directLocal = bridge.tryResolveLocalFilePathPublic(contentUri);
        if (directLocal != null) {
            File localFile = new File(directLocal);
            if (localFile.isFile() && localFile.canRead()) {
                return serveSeekableFile(localFile, resolveExactMediaMime(finalMime, null, localFile.getName()), reqHeaders);
            }
        }
        boolean isStreamMedia = finalMime.startsWith("video/") || finalMime.startsWith("audio/");
        String enc = finalMime.startsWith("text/") || "application/json".equals(finalMime) ? "UTF-8" : null;
        AssetFileDescriptor afd = null;
        try { afd = getContentResolver().openAssetFileDescriptor(contentUri, "r"); } catch (Exception ignored) { }
        long total = afd != null ? afd.getLength() : -1L;
        if (afd != null && total <= 0) {
            try { total = afd.getParcelFileDescriptor().getStatSize(); } catch (Exception ignored) { }
        }
        if (total <= 0) {
            try (android.database.Cursor cur = getContentResolver().query(contentUri,
                    new String[]{android.provider.OpenableColumns.SIZE}, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    int idx = cur.getColumnIndex(android.provider.OpenableColumns.SIZE);
                    if (idx >= 0 && !cur.isNull(idx)) total = cur.getLong(idx);
                }
            } catch (Exception ignored) { }
        }
        if (isStreamMedia && (afd == null || total <= 0)) {
            if (afd != null) try { afd.close(); } catch (Exception ignored) { }
            File seekable = NotesBridge.copyUriToMediaCacheStatic(this, contentUri, finalMime, null);
            if (seekable != null && seekable.isFile() && seekable.length() > 0) {
                return serveSeekableFile(seekable, finalMime, reqHeaders);
            }
        }
        if (afd == null) {
            InputStream fallback = getContentResolver().openInputStream(contentUri);
            if (fallback == null) throw new IOException("Unable to open content URI.");
            return buildRangeResponse(finalMime, enc, -1L, new long[]{0L, 0L, 0L}, fallback);
        }
        long[] range = parseByteRange(reqHeaders, total);
        if (range == null) {
            try { afd.close(); } catch (Exception ignored) { }
            return buildRangeResponse(finalMime, enc, total, null, new ByteArrayInputStream(new byte[0]));
        }
        if (Build.VERSION.SDK_INT >= 21 && range[2] == 1L && total > 0) {
            try {
                FileInputStream fis = afd.createInputStream();
                long baseOffset = afd.getStartOffset();
                fis.getChannel().position(baseOffset + range[0]);
                return buildRangeResponse(finalMime, enc, total, range, new BoundedStream(fis, (range[1] - range[0]) + 1, afd));
            } catch (Exception seekErr) {
                try { afd.close(); } catch (Exception ignored) { }
                if (isStreamMedia) {
                    File seekable = NotesBridge.copyUriToMediaCacheStatic(this, contentUri, finalMime, null);
                    if (seekable != null && seekable.isFile() && seekable.length() > 0) {
                        return serveSeekableFile(seekable, finalMime, reqHeaders);
                    }
                }
                InputStream fallback = getContentResolver().openInputStream(contentUri);
                if (fallback == null) throw new IOException("Unable to stream content URI.");
                long toSkip = range[0];
                byte[] skipBuf = new byte[8192];
                while (toSkip > 0) {
                    int n = fallback.read(skipBuf, 0, (int) Math.min(skipBuf.length, toSkip));
                    if (n < 0) break;
                    toSkip -= n;
                }
                return buildRangeResponse(finalMime, enc, total, range, new BoundedStream(fallback, (range[1] - range[0]) + 1, null));
            }
        }
        InputStream in = afd.createInputStream();
        return buildRangeResponse(finalMime, enc, total, new long[]{0L, Math.max(0L, total - 1L), 0L}, new BoundedStream(in, total > 0 ? total : Long.MAX_VALUE, afd));
    }

    private WebResourceResponse intercept(Uri uri, Map<String, String> reqHeaders) {
        if (uri == null || !"https".equals(uri.getScheme()) || !ASSET_HOST.equals(uri.getHost())) return null;
        if ("/content-uri".equals(uri.getPath())) {
            try {
                String rawUri = uri.getQueryParameter("uri");
                if (rawUri == null || rawUri.trim().isEmpty()) return notFound();
                String mime = uri.getQueryParameter("mime");
                String finalMime = resolveExactMediaMime(mime, Uri.parse(rawUri), null);
                return serveContentUri(Uri.parse(rawUri), finalMime, reqHeaders);
            } catch (Exception error) {
                return notFound();
            }
        }
        if ("/local-attachment".equals(uri.getPath())) {
            try {
                String path = uri.getQueryParameter("path");
                String mime = uri.getQueryParameter("mime");
                String finalMime = resolveExactMediaMime(mime, null, path == null ? "" : path);
                if (Build.VERSION.SDK_INT >= 21 && (finalMime.startsWith("video/") || finalMime.startsWith("audio/") || "application/pdf".equals(finalMime))) {
                    File seekable = bridge.resolveAttachmentToSeekableTemp(path, NotesBridge.extFromMimeStatic(finalMime, path));
                    if (seekable != null && seekable.isFile()) return serveSeekableFile(seekable, finalMime, reqHeaders);
                }
                InputStream stream = bridge.attachmentStream(path);
                return new WebResourceResponse(finalMime, null, stream);
            } catch (Exception error) {
                return notFound();
            }
        }
        if ("/device-file".equals(uri.getPath())) {
            try {
                String path = uri.getQueryParameter("path");
                File target = bridge.resolveReadableDeviceFile(path);
                if (target == null || !target.isFile()) return notFound();
                String mime = uri.getQueryParameter("mime");
                String finalMime = resolveExactMediaMime(mime, null, target.getName());
                return serveSeekableFile(target, finalMime, reqHeaders);
            } catch (Exception error) {
                return notFound();
            }
        }
        String pluginPrefix = "/plugin/";
        String pPath = uri.getPath();
        if (pPath != null && pPath.startsWith(pluginPrefix)) {
            String rest = pPath.substring(pluginPrefix.length());
            int slash = rest.indexOf('/');
            if (slash <= 0 || slash >= rest.length() - 1) return notFound();
            String plugId = rest.substring(0, slash).replaceAll("[^a-zA-Z0-9_-]", "");
            String rel = rest.substring(slash + 1);
            if (plugId.isEmpty() || rel.isEmpty() || rel.contains("..")) return notFound();
            try {
                File plugRoot = new File(new File(getFilesDir(), "plugins"), plugId).getCanonicalFile();
                File target = new File(plugRoot, rel).getCanonicalFile();
                if (!target.getPath().startsWith(plugRoot.getPath() + File.separator) || !target.isFile()) return notFound();
                return new WebResourceResponse(mimeType(target.getName()), "html".equalsIgnoreCase(extOf(target.getName())) || "js".equalsIgnoreCase(extOf(target.getName())) || "css".equalsIgnoreCase(extOf(target.getName())) ? "UTF-8" : null, new FileInputStream(target));
            } catch (Exception ignored) {
                return notFound();
            }
        }
        String prefix = "/assets/notes/";
        String path = uri.getPath();
        if (path == null || !path.startsWith(prefix)) return null;
        String relative = path.substring(prefix.length());
        if (relative.isEmpty() || relative.contains("..") || relative.startsWith("/")) return notFound();
        try {
            InputStream input = getAssets().open("web/notes/" + relative);
            return new WebResourceResponse(mimeType(relative), "UTF-8", input);
        } catch (Exception error) {
            return notFound();
        }
    }

    private static String extOf(String path) {
        int dot = path.lastIndexOf('.');
        return dot >= 0 ? path.substring(dot + 1).toLowerCase() : "";
    }

    private static String mimeType(String path) {
        String extension = extOf(path);
        if ("html".equals(extension) || "htm".equals(extension)) return "text/html";
        if ("css".equals(extension)) return "text/css";
        if ("js".equals(extension) || "mjs".equals(extension)) return "application/javascript";
        if ("json".equals(extension)) return "application/json";
        if ("wasm".equals(extension)) return "application/wasm";
        if ("svg".equals(extension)) return "image/svg+xml";
        if ("png".equals(extension)) return "image/png";
        if ("jpg".equals(extension) || "jpeg".equals(extension)) return "image/jpeg";
        if ("gif".equals(extension)) return "image/gif";
        if ("webp".equals(extension)) return "image/webp";
        if ("mp3".equals(extension)) return "audio/mpeg";
        if ("m4a".equals(extension) || "aac".equals(extension)) return "audio/mp4";
        if ("wav".equals(extension)) return "audio/wav";
        if ("ogg".equals(extension) || "oga".equals(extension)) return "audio/ogg";
        if ("opus".equals(extension)) return "audio/opus";
        if ("flac".equals(extension)) return "audio/flac";
        if ("mp4".equals(extension) || "m4v".equals(extension)) return "video/mp4";
        if ("webm".equals(extension)) return "video/webm";
        if ("mkv".equals(extension)) return "video/x-matroska";
        if ("3gp".equals(extension)) return "video/3gpp";
        if ("mov".equals(extension)) return "video/quicktime";
        if ("avi".equals(extension)) return "video/x-msvideo";
        if ("pdf".equals(extension)) return "application/pdf";
        if ("txt".equals(extension) || "md".equals(extension) || "csv".equals(extension) || "log".equals(extension)) return "text/plain";
        if ("woff2".equals(extension)) return "font/woff2";
        if ("woff".equals(extension)) return "font/woff";
        if ("ttf".equals(extension)) return "font/ttf";
        return "application/octet-stream";
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
    }

    private static String message(Exception error) {
        return error.getMessage() == null ? "Something went wrong." : error.getMessage();
    }

    @Override
    protected void onDestroy() {
        NoteNotificationHelper.cancelMediaNotification(this);
        if (nativeTheatreView != null) {
            nativeTheatreView.destroyCompletely();
            nativeTheatreView = null;
        }
        clearBackupPassword();
        if (liveRef.get() == this) liveRef = new WeakReference<>(null);
        if (webView != null) {
            webView.removeJavascriptInterface("NativeNotes");
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        fileExecutor.shutdownNow();
        super.onDestroy();
    }
}
