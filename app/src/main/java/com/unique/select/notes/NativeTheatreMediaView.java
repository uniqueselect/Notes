package com.unique.select.notes;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.TimedText;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In-app native Mini Theatre media engine (Video & Audio) mounted inside MainActivity.
 * Supports HW (MediaPlayer), HW+ (Hardware MediaCodec + AudioTrack), and SW (Software MediaCodec + PCM SW Audio),
 * along with live brightness/volume/seek gestures, internal+external subtitles with sync offset, speed, pin, loop, and floating.
 */
public class NativeTheatreMediaView extends FrameLayout implements TextureView.SurfaceTextureListener {

    public interface Callback {
        void onAction(String action, JSONObject payload);
        void onProgress(String mediaKey, long posMs, long durMs, boolean playing);
        void onTracksReady(JSONObject info);
        void onError(String message);
        void onTotalFullscreenChanged(boolean active, int orientMode);
    }

    static final class SubCue {
        final long startMs;
        final long endMs;
        final String text;
        SubCue(long s, long e, String t) { startMs = s; endMs = e; text = t; }
    }

    private final Activity activity;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Callback callback;
    private final AudioManager audioManager;

    private TextureView textureView;
    private Surface renderSurface;
    private SurfaceTexture activeSurfaceTexture;
    private View darkVeil;
    private LinearLayout audioStageBadge;
    private ImageView audioCoverView;
    private TextView audioTitleView;
    private TextView audioMetaView;

    private LinearLayout topStrip;
    private LinearLayout bottomStrip;
    private LinearLayout gesturePill;
    private TextView gestureTextView;
    private ProgressBar gestureMeterBar;
    private LinearLayout leftGesturePill;
    private TextView leftGestureTextView;
    private VerticalLevelBar leftGestureBar;
    private LinearLayout rightGesturePill;
    private TextView rightGestureTextView;
    private VerticalLevelBar rightGestureBar;
    private TextView subtitleView;
    private HudButton unlockCornerBtn;

    // Non-blocking blue-ice translucent side panel inside player (Info / Decoder / Audio / Subtitles)
    private LinearLayout interiorPanel;
    private MaxHeightScrollView interiorScroll;
    private TextView interiorTitleView;
    private LinearLayout interiorBodyView;
    private String activeInteriorKind = "";
    private int lastInteriorCompact = -1;
    private final Runnable relayoutInteriorTask = new Runnable() {
        @Override public void run() {
            relayoutInteriorPanelNow(false);
        }
    };

    private HudButton btnInfo, btnDecoder, btnAudioTrack, btnMute, btnSub, btnSpeed, btnZoomOut, btnZoomIn, btnStream, btnSnap, btnFloat;
    private HudButton btnRew, btnPlayPause, btnFwd, btnAspect, btnRotate, btnLoop, btnPin, btnShare, btnLock, btnOrient, btnFullscreen;
    private boolean userMuted = false;
    private boolean fullscreenMode = false;
    private boolean totalAppFullscreen = false;
    private int totalOrientMode = 0; // 0=Auto Sensor, 1=Landscape, 2=Portrait
    private TextView timeText;
    private SeekBar seekBar;
    private int lastLayoutCompact = -1;

    // Explicit user-click tracking so no button starts precoloured
    private boolean userToggledDecoder = false;
    private boolean userToggledAudio = false;
    private boolean userToggledSub = false;

    // Playback state
    private String currentKey = "";
    private String currentSource = "";
    private String currentMime = "";
    private String currentTitle = "Media";
    private boolean audioOnly = false;
    private String decoderMode = "HW"; // HW, HW+, SW
    private boolean swAudioEnabled = false;
    private String currentVideoMime = "";
    private String currentAudioMime = "";
    private String selectedVideoCodecName = "";
    private String selectedAudioCodecName = "";
    private String activeVideoCodecName = "";
    private String activeAudioCodecName = "";
    private final List<CodecEntry> deviceVideoCodecs = new ArrayList<>();
    private final List<CodecEntry> deviceAudioCodecs = new ArrayList<>();
    private float subtitleSizeSp = 12f;
    private String externalAudioSource = "";
    private String externalAudioName = "";
    private long audioSyncMs = 0L;
    private ExternalAudioSyncRunner extAudioRunner;

    static final class CodecEntry {
        final String name;
        final String shortLabel;
        final boolean swOnly;
        CodecEntry(String n, String sl, boolean sw) { name = n; shortLabel = sl; swOnly = sw; }
    }
    private int themeAccentColor = Color.rgb(56, 189, 248);
    private Bitmap currentCoverArt;
    private int coverLoadGen = 0;
    private float playSpeed = 1.0f;
    private float userZoom = 1.0f;
    private int aspectMode = 0; // 0=Fit, 1=Crop, 2=Stretch
    private boolean looping = false;
    private boolean pinned = false;
    private boolean floating = false;
    private boolean locked = false;
    private boolean suppressedByOverlay = false;
    private final Map<String, Float> noteBrightnessMap = new HashMap<>();

    private int selectedAudioTrack = -1;
    private int selectedSubTrack = -1;
    private final List<SubCue> externalSubCues = new ArrayList<>();
    private String internalTimedText = "";
    private long subtitleSyncMs = 0L;

    private int videoW = 0;
    private int videoH = 0;
    private int userRotationDeg = 0;
    private int containerRotationDeg = 0;
    private long durationMs = 0L;
    private long pendingResumeMs = 0L;
    private boolean hudVisible = true;
    private boolean userSeeking = false;
    private boolean isBufferingOrPreparing = false;
    private boolean didFallbackResolve = false;
    private boolean awaitingSurfaceStart = false;
    private ResolvedMedia pendingResolvedMedia = null;
    private int loadGeneration = 0;

    // Engines: HW uses MediaPlayer; HW+ / SW / swAudio uses ExtractorCodecEngine
    private MediaPlayer hwPlayer;
    private boolean hwPrepared = false;
    private ExtractorCodecEngine codecEngine;
    private volatile File tempSeekFile;

    // Track catalog from current media
    private final JSONArray audioTracksJson = new JSONArray();
    private final JSONArray internalSubTracksJson = new JSONArray();

    // Gesture tracking
    private int touchSlop;
    private float downX, downY, downBrightness, startVolumeFloat;
    private int maxMusicVol = 15;
    private int gestureMode = 0; // 0=none, 1=brightness, 2=volume, 3=seek
    private long gestureSeekTargetMs = -1;
    private boolean longPressSpeedBoost = false;
    private float speedBeforeBoost = 1.0f;
    private GestureDetector gestureDetector;
    private ScaleGestureDetector scaleDetector;

    private final Runnable hideHudTask = new Runnable() {
        @Override public void run() { setHudVisible(false); }
    };

    private final Runnable longPressBoostTask = new Runnable() {
        @Override public void run() {
            if (gestureMode == 0 && isPlayingSafe()) {
                longPressSpeedBoost = true;
                speedBeforeBoost = playSpeed;
                applySpeedInternal(2.0f, false);
                showGestureHud("2.0x Boost");
            }
        }
    };

    private final Runnable progressTask = new Runnable() {
        @Override public void run() {
            updateProgressAndSubtitles();
            mainHandler.postDelayed(this, 160);
        }
    };

    public NativeTheatreMediaView(Activity activity, Callback callback) {
        super(activity);
        this.activity = activity;
        this.callback = callback;
        this.audioManager = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        if (this.audioManager != null) {
            this.maxMusicVol = Math.max(1, this.audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        }
        this.touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        setBackgroundColor(Color.TRANSPARENT);
        setClipChildren(true);
        setClipToPadding(true);
        buildUi();
        wireGestures();
        setVisibility(GONE);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable pillBg(int color, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) d.setStroke(Math.max(1, dp(1)), strokeColor);
        return d;
    }

    /**
     * Standalone Canvas Drawable rendering crisp vector HUD icons through ImageView (API 19-37 safe).
     */
    private final class VectorIconDrawable extends android.graphics.drawable.Drawable {
        final String kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rf = new RectF();

        VectorIconDrawable(String kind) {
            this.kind = kind == null ? "" : kind;
            p.setColor(Color.WHITE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override public int getIntrinsicWidth() { return dp(16); }
        @Override public int getIntrinsicHeight() { return dp(16); }
        @Override public void setAlpha(int alpha) { p.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { p.setColorFilter(cf); invalidateSelf(); }
        @SuppressWarnings("deprecation")
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            int bw = b.width(), bh = b.height();
            if (bw <= 2 || bh <= 2 || TextUtils.isEmpty(kind)) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float sz = Math.max(dp(10), Math.min(bw, bh) * 0.84f);
            float r = sz * 0.5f;
            float sw = Math.max(1.8f, sz * 0.12f);
            p.setColor(Color.WHITE);
            p.setStrokeWidth(sw);
            path.reset();

            if ("play".equals(kind)) {
                p.setStyle(Paint.Style.FILL);
                path.moveTo(cx - r * 0.42f, cy - r * 0.72f);
                path.lineTo(cx + r * 0.70f, cy);
                path.lineTo(cx - r * 0.42f, cy + r * 0.72f);
                path.close();
                c.drawPath(path, p);
            } else if ("pause".equals(kind)) {
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(cx - r * 0.58f, cy - r * 0.68f, cx - r * 0.14f, cy + r * 0.68f), 2f, 2f, p);
                c.drawRoundRect(new RectF(cx + r * 0.14f, cy - r * 0.68f, cx + r * 0.58f, cy + r * 0.68f), 2f, 2f, p);
            } else if ("rew".equals(kind)) {
                p.setStyle(Paint.Style.FILL);
                path.moveTo(cx, cy - r * 0.60f);
                path.lineTo(cx - r * 0.78f, cy);
                path.lineTo(cx, cy + r * 0.60f);
                path.close();
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx + r * 0.78f, cy - r * 0.60f);
                path.lineTo(cx + r * 0.02f, cy);
                path.lineTo(cx + r * 0.78f, cy + r * 0.60f);
                path.close();
                c.drawPath(path, p);
            } else if ("fwd".equals(kind)) {
                p.setStyle(Paint.Style.FILL);
                path.moveTo(cx, cy - r * 0.60f);
                path.lineTo(cx + r * 0.78f, cy);
                path.lineTo(cx, cy + r * 0.60f);
                path.close();
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx - r * 0.78f, cy - r * 0.60f);
                path.lineTo(cx - r * 0.02f, cy);
                path.lineTo(cx - r * 0.78f, cy + r * 0.60f);
                path.close();
                c.drawPath(path, p);
            } else if ("pin".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                c.drawLine(cx - r * 0.44f, cy - r * 0.72f, cx + r * 0.44f, cy - r * 0.72f, p);
                path.moveTo(cx - r * 0.30f, cy - r * 0.72f);
                path.lineTo(cx - r * 0.50f, cy + r * 0.12f);
                path.lineTo(cx + r * 0.50f, cy + r * 0.12f);
                path.lineTo(cx + r * 0.30f, cy - r * 0.72f);
                c.drawPath(path, p);
                c.drawLine(cx, cy + r * 0.12f, cx, cy + r * 0.82f, p);
            } else if ("stream".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx, cy, r * 0.78f, p);
                rf.set(cx - r * 0.38f, cy - r * 0.78f, cx + r * 0.38f, cy + r * 0.78f);
                c.drawOval(rf, p);
                c.drawLine(cx - r * 0.78f, cy, cx + r * 0.78f, cy, p);
            } else if ("audio".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                path.moveTo(cx - r * 0.24f, cy + r * 0.42f);
                path.lineTo(cx - r * 0.24f, cy - r * 0.58f);
                path.lineTo(cx + r * 0.56f, cy - r * 0.74f);
                path.lineTo(cx + r * 0.56f, cy + r * 0.28f);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - r * 0.46f, cy + r * 0.46f, r * 0.26f, p);
                c.drawCircle(cx + r * 0.34f, cy + r * 0.32f, r * 0.26f, p);
            } else if ("zoom_out".equals(kind) || "zoom_in".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx - r * 0.16f, cy - r * 0.16f, r * 0.54f, p);
                c.drawLine(cx + r * 0.24f, cy + r * 0.24f, cx + r * 0.78f, cy + r * 0.78f, p);
                c.drawLine(cx - r * 0.42f, cy - r * 0.16f, cx + r * 0.10f, cy - r * 0.16f, p);
                if ("zoom_in".equals(kind)) {
                    c.drawLine(cx - r * 0.16f, cy - r * 0.42f, cx - r * 0.16f, cy + r * 0.10f, p);
                }
            } else if ("snap".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                rf.set(cx - r * 0.80f, cy - r * 0.44f, cx + r * 0.80f, cy + r * 0.64f);
                c.drawRoundRect(rf, 3f, 3f, p);
                c.drawCircle(cx, cy + r * 0.10f, r * 0.30f, p);
                c.drawLine(cx - r * 0.30f, cy - r * 0.44f, cx - r * 0.16f, cy - r * 0.68f, p);
                c.drawLine(cx - r * 0.16f, cy - r * 0.68f, cx + r * 0.16f, cy - r * 0.68f, p);
                c.drawLine(cx + r * 0.16f, cy - r * 0.68f, cx + r * 0.30f, cy - r * 0.44f, p);
            } else if ("float".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                rf.set(cx - r * 0.80f, cy - r * 0.60f, cx + r * 0.80f, cy + r * 0.60f);
                c.drawRoundRect(rf, 2.5f, 2.5f, p);
                p.setStyle(Paint.Style.FILL);
                rf.set(cx - r * 0.02f, cy - r * 0.02f, cx + r * 0.58f, cy + r * 0.42f);
                c.drawRoundRect(rf, 1.5f, 1.5f, p);
            } else if ("aspect".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                float d = r * 0.76f, k = r * 0.34f;
                c.drawLine(cx - d, cy - d, cx - k, cy - d, p);
                c.drawLine(cx - d, cy - d, cx - d, cy - k, p);
                c.drawLine(cx + d, cy - d, cx + k, cy - d, p);
                c.drawLine(cx + d, cy - d, cx + d, cy - k, p);
                c.drawLine(cx - d, cy + d, cx - k, cy + d, p);
                c.drawLine(cx - d, cy + d, cx - d, cy + k, p);
                c.drawLine(cx + d, cy + d, cx + k, cy + d, p);
                c.drawLine(cx + d, cy + d, cx + d, cy + k, p);
            } else if ("rotate".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                rf.set(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f);
                c.drawArc(rf, -55f, 275f, false, p);
                p.setStyle(Paint.Style.FILL);
                path.moveTo(cx + r * 0.78f, cy - r * 0.14f);
                path.lineTo(cx + r * 0.30f, cy - r * 0.24f);
                path.lineTo(cx + r * 0.64f, cy - r * 0.68f);
                path.close();
                c.drawPath(path, p);
            } else if ("loop".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                rf.set(cx - r * 0.70f, cy - r * 0.48f, cx + r * 0.70f, cy + r * 0.48f);
                c.drawArc(rf, 185f, 145f, false, p);
                c.drawArc(rf, 5f, 145f, false, p);
                c.drawLine(cx + r * 0.52f, cy - r * 0.62f, cx + r * 0.74f, cy - r * 0.14f, p);
                c.drawLine(cx + r * 0.28f, cy - r * 0.22f, cx + r * 0.74f, cy - r * 0.14f, p);
                c.drawLine(cx - r * 0.52f, cy + r * 0.62f, cx - r * 0.74f, cy + r * 0.14f, p);
                c.drawLine(cx - r * 0.28f, cy + r * 0.22f, cx - r * 0.74f, cy + r * 0.14f, p);
            } else if ("lock".equals(kind) || "unlock".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                rf.set(cx - r * 0.60f, cy - r * 0.12f, cx + r * 0.60f, cy + r * 0.72f);
                c.drawRoundRect(rf, 2.5f, 2.5f, p);
                float sl = "unlock".equals(kind) ? (cx - r * 0.14f) : (cx - r * 0.38f);
                float sr = "unlock".equals(kind) ? (cx + r * 0.60f) : (cx + r * 0.38f);
                rf.set(sl, cy - r * 0.74f, sr, cy + r * 0.12f);
                c.drawArc(rf, 180f, 180f, false, p);
                c.drawLine(sl, cy - r * 0.32f, sl, cy - r * 0.12f, p);
                if ("lock".equals(kind)) {
                    c.drawLine(sr, cy - r * 0.32f, sr, cy - r * 0.12f, p);
                }
            } else if ("fullscreen".equals(kind) || "fullscreen_exit".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                float d = r * 0.72f, k = r * 0.30f;
                if ("fullscreen_exit".equals(kind)) {
                    c.drawLine(cx - d, cy - k, cx - k, cy - k, p); c.drawLine(cx - k, cy - d, cx - k, cy - k, p);
                    c.drawLine(cx + d, cy - k, cx + k, cy - k, p); c.drawLine(cx + k, cy - d, cx + k, cy - k, p);
                    c.drawLine(cx - d, cy + k, cx - k, cy + k, p); c.drawLine(cx - k, cy + d, cx - k, cy + k, p);
                    c.drawLine(cx + d, cy + k, cx + k, cy + k, p); c.drawLine(cx + k, cy + d, cx + k, cy + k, p);
                } else {
                    c.drawLine(cx - d, cy - d, cx - k, cy - d, p); c.drawLine(cx - d, cy - d, cx - d, cy - k, p);
                    c.drawLine(cx + d, cy - d, cx + k, cy - d, p); c.drawLine(cx + d, cy - d, cx + d, cy - k, p);
                    c.drawLine(cx - d, cy + d, cx - k, cy + d, p); c.drawLine(cx - d, cy + d, cx - d, cy + k, p);
                    c.drawLine(cx + d, cy + d, cx + k, cy + d, p); c.drawLine(cx + d, cy + d, cx + d, cy + k, p);
                }
            } else if ("info".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx, cy, r * 0.78f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - r * 0.36f, Math.max(1.8f, r * 0.14f), p);
                c.drawRoundRect(new RectF(cx - r * 0.11f, cy - r * 0.12f, cx + r * 0.11f, cy + r * 0.44f), 2f, 2f, p);
            } else if ("orient_auto".equals(kind) || "orient_land".equals(kind) || "orient_port".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                if ("orient_land".equals(kind)) {
                    rf.set(cx - r * 0.80f, cy - r * 0.48f, cx + r * 0.80f, cy + r * 0.48f);
                    c.drawRoundRect(rf, 2.5f, 2.5f, p);
                    c.drawLine(cx - r * 0.42f, cy, cx + r * 0.42f, cy, p);
                } else if ("orient_port".equals(kind)) {
                    rf.set(cx - r * 0.46f, cy - r * 0.78f, cx + r * 0.46f, cy + r * 0.78f);
                    c.drawRoundRect(rf, 2.5f, 2.5f, p);
                    c.drawLine(cx, cy - r * 0.40f, cx, cy + r * 0.40f, p);
                } else {
                    rf.set(cx - r * 0.70f, cy - r * 0.70f, cx + r * 0.70f, cy + r * 0.70f);
                    c.drawArc(rf, -40f, 250f, false, p);
                    rf.set(cx - r * 0.30f, cy - r * 0.42f, cx + r * 0.30f, cy + r * 0.42f);
                    c.drawRoundRect(rf, 2f, 2f, p);
                }
            } else if ("mute".equals(kind) || "unmute".equals(kind)) {
                p.setStyle(Paint.Style.FILL);
                path.moveTo(cx - r * 0.68f, cy - r * 0.28f);
                path.lineTo(cx - r * 0.30f, cy - r * 0.28f);
                path.lineTo(cx + r * 0.14f, cy - r * 0.64f);
                path.lineTo(cx + r * 0.14f, cy + r * 0.64f);
                path.lineTo(cx - r * 0.30f, cy + r * 0.28f);
                path.lineTo(cx - r * 0.68f, cy + r * 0.28f);
                path.close();
                c.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE);
                if ("mute".equals(kind)) {
                    c.drawLine(cx + r * 0.34f, cy - r * 0.28f, cx + r * 0.78f, cy + r * 0.28f, p);
                    c.drawLine(cx + r * 0.78f, cy - r * 0.28f, cx + r * 0.34f, cy + r * 0.28f, p);
                } else {
                    rf.set(cx + r * 0.14f, cy - r * 0.34f, cx + r * 0.56f, cy + r * 0.34f);
                    c.drawArc(rf, -55f, 110f, false, p);
                    rf.set(cx + r * 0.10f, cy - r * 0.58f, cx + r * 0.80f, cy + r * 0.58f);
                    c.drawArc(rf, -55f, 110f, false, p);
                }
            } else if ("share".equals(kind)) {
                p.setStyle(Paint.Style.STROKE);
                float lx = cx - r * 0.52f, rx = cx + r * 0.48f, ty = cy - r * 0.52f, by = cy + r * 0.52f;
                c.drawLine(rx, ty, lx, cy, p);
                c.drawLine(lx, cy, rx, by, p);
                p.setStyle(Paint.Style.FILL);
                float dotR = Math.max(2.2f, r * 0.22f);
                c.drawCircle(lx, cy, dotR, p);
                c.drawCircle(rx, ty, dotR, p);
                c.drawCircle(rx, by, dotR, p);
            }
        }
    }

    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeightPx = Integer.MAX_VALUE;
        MaxHeightScrollView(Context ctx) { super(ctx); }
        void setMaxHeightPx(int maxPx) {
            if (maxHeightPx != maxPx) {
                maxHeightPx = maxPx;
                requestLayout();
            }
        }
        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeightPx > 0 && maxHeightPx < Integer.MAX_VALUE) {
                int mode = MeasureSpec.getMode(heightMeasureSpec);
                int sz = MeasureSpec.getSize(heightMeasureSpec);
                int capped = (mode == MeasureSpec.UNSPECIFIED) ? maxHeightPx : Math.min(sz, maxHeightPx);
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    /**
     * Genuine composite ImageView + TextView button so vector icons render reliably across all Android builds.
     */
    private final class HudButton extends LinearLayout {
        final ImageView iconView;
        final TextView labelView;
        boolean selectedState = false;

        HudButton(Context ctx, String iconKind, String label) {
            super(ctx);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER);
            setPadding(dp(4), dp(2), dp(4), dp(2));

            iconView = new ImageView(ctx);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LayoutParams iLp = new LayoutParams(dp(15), dp(15));
            addView(iconView, iLp);

            labelView = new TextView(ctx);
            labelView.setTextColor(Color.WHITE);
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            labelView.setTypeface(Typeface.DEFAULT_BOLD);
            labelView.setSingleLine(true);
            labelView.setEllipsize(null);
            labelView.setGravity(Gravity.CENTER);
            labelView.setIncludeFontPadding(false);
            LayoutParams tLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            addView(labelView, tLp);

            setIconKind(iconKind);
            setText(label);
        }

        void setIconKind(String k) {
            if (!TextUtils.isEmpty(k)) {
                iconView.setImageDrawable(new VectorIconDrawable(k));
                iconView.setVisibility(VISIBLE);
            } else {
                iconView.setImageDrawable(null);
                iconView.setVisibility(GONE);
            }
            syncGap();
        }

        void setText(String s) {
            if (!TextUtils.isEmpty(s)) {
                labelView.setText(s);
                labelView.setVisibility(VISIBLE);
            } else {
                labelView.setText("");
                labelView.setVisibility(GONE);
            }
            syncGap();
        }

        void setTextSizeSp(float sp) {
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        }

        private void syncGap() {
            LayoutParams tLp = (LayoutParams) labelView.getLayoutParams();
            int gap = (iconView.getVisibility() == VISIBLE && labelView.getVisibility() == VISIBLE) ? dp(3) : 0;
            if (tLp.leftMargin != gap) {
                tLp.leftMargin = gap;
                labelView.setLayoutParams(tLp);
            }
        }
    }

    private void animateBtnTap(View v) {
        if (v == null) return;
        v.animate().cancel();
        v.setScaleX(0.84f);
        v.setScaleY(0.84f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(170)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void flashMomentaryBtn(final HudButton btn) {
        if (btn == null) return;
        syncBtnHighlight(btn, true);
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() { syncBtnHighlight(btn, false); }
        }, 190);
    }

    private HudButton makeBtn(String iconKind, String label, final OnClickListener listener) {
        final HudButton hb = new HudButton(activity, iconKind, label);
        hb.setBackground(pillBg(Color.argb(140, 15, 28, 48), Color.argb(85, 148, 163, 184), 8));
        hb.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                animateBtnTap(v);
                if (listener != null) listener.onClick(v);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(30), 1f);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        hb.setLayoutParams(lp);
        return hb;
    }

    private void rebuildTextureView(boolean forVideo) {
        if (!forVideo) {
            if (renderSurface != null) {
                try { renderSurface.release(); } catch (Exception ignored) { }
                renderSurface = null;
            }
            if (textureView != null) {
                try { removeView(textureView); } catch (Exception ignored) { }
                textureView = null;
            }
            return;
        }
        // Reuse healthy TextureView & Surface to prevent driver SurfaceTexture queue exhaustion on repeated loads
        if (textureView != null && textureView.getParent() == this) {
            if (textureView.isAvailable()) {
                SurfaceTexture curSt = textureView.getSurfaceTexture();
                if (curSt != null && (renderSurface == null || !renderSurface.isValid() || curSt != activeSurfaceTexture)) {
                    if (renderSurface != null) {
                        try { renderSurface.release(); } catch (Exception ignored) { }
                    }
                    activeSurfaceTexture = curSt;
                    renderSurface = new Surface(curSt);
                }
                return;
            }
        }
        if (renderSurface != null) {
            try { renderSurface.release(); } catch (Exception ignored) { }
            renderSurface = null;
        }
        if (textureView != null) {
            try { removeView(textureView); } catch (Exception ignored) { }
            textureView = null;
        }
        textureView = new TextureView(activity);
        textureView.setOpaque(false);
        textureView.setSurfaceTextureListener(this);
        textureView.addOnLayoutChangeListener(new OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if ((r - l) > 4 && (b - t) > 4) {
                    applySurfaceAspect();
                    maybeLaunchAwaitingSurface();
                }
            }
        });
        FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER);
        addView(textureView, 0, tLp);
    }

    private void buildUi() {
        rebuildTextureView(true);

        darkVeil = new View(activity);
        darkVeil.setBackgroundColor(Color.BLACK);
        darkVeil.setAlpha(0f);
        addView(darkVeil, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Audio-only clean stage card with embedded album cover art
        audioStageBadge = new LinearLayout(activity);
        audioStageBadge.setOrientation(LinearLayout.HORIZONTAL);
        audioStageBadge.setGravity(Gravity.CENTER_VERTICAL);
        audioStageBadge.setPadding(dp(10), dp(7), dp(12), dp(7));
        audioStageBadge.setBackground(pillBg(Color.argb(235, 16, 30, 52), Color.argb(175, 96, 165, 250), 12));

        audioCoverView = new ImageView(activity);
        audioCoverView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        audioCoverView.setBackground(pillBg(Color.argb(220, 30, 58, 138), Color.argb(165, 147, 197, 253), 10));
        audioCoverView.setImageDrawable(new VectorIconDrawable("audio"));
        audioCoverView.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams covLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        covLp.rightMargin = dp(10);
        audioStageBadge.addView(audioCoverView, covLp);

        LinearLayout audioTextCol = new LinearLayout(activity);
        audioTextCol.setOrientation(LinearLayout.VERTICAL);
        audioTextCol.setGravity(Gravity.CENTER_VERTICAL);
        audioTitleView = new TextView(activity);
        audioTitleView.setTextColor(Color.WHITE);
        audioTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        audioTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        audioTitleView.setMaxLines(2);
        audioTitleView.setEllipsize(TextUtils.TruncateAt.END);
        audioMetaView = new TextView(activity);
        audioMetaView.setTextColor(Color.rgb(147, 197, 253));
        audioMetaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        audioTextCol.addView(audioTitleView);
        audioTextCol.addView(audioMetaView);
        audioStageBadge.addView(audioTextCol, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        audioStageBadge.setVisibility(GONE);
        FrameLayout.LayoutParams aLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        aLp.leftMargin = dp(14);
        aLp.rightMargin = dp(14);
        aLp.bottomMargin = dp(12);
        addView(audioStageBadge, aLp);

        // Top overlay control strip: Core playback/media buttons without duplicating Mini Theatre header icons
        topStrip = new LinearLayout(activity);
        topStrip.setOrientation(LinearLayout.HORIZONTAL);
        topStrip.setGravity(Gravity.CENTER_VERTICAL);
        topStrip.setPadding(dp(4), dp(4), dp(4), dp(2));
        topStrip.setBackgroundColor(Color.TRANSPARENT);

        btnInfo = makeBtn("info", "", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                toggleInteriorPanel("info");
            }
        });
        btnInfo.setVisibility(GONE);
        btnDecoder = makeBtn("", "HW", new OnClickListener() {
            @Override public void onClick(View v) {
                userToggledDecoder = true;
                flashMomentaryBtn(btnDecoder);
                scheduleAutoHide();
                toggleInteriorPanel("decoder");
            }
        });
        btnAudioTrack = makeBtn("audio", "", new OnClickListener() {
            @Override public void onClick(View v) {
                userToggledAudio = true;
                flashMomentaryBtn(btnAudioTrack);
                scheduleAutoHide();
                toggleInteriorPanel("audio");
            }
        });
        btnMute = makeBtn("unmute", "", new OnClickListener() {
            @Override public void onClick(View v) {
                toggleUserMute();
                scheduleAutoHide();
            }
        });
        btnSub = makeBtn("", "CC", new OnClickListener() {
            @Override public void onClick(View v) {
                userToggledSub = true;
                flashMomentaryBtn(btnSub);
                scheduleAutoHide();
                toggleInteriorPanel("subtitle");
            }
        });
        btnSpeed = makeBtn("", "1.0x", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                toggleInteriorPanel("speed");
            }
        });
        btnZoomOut = makeBtn("zoom_out", "", new OnClickListener() {
            @Override public void onClick(View v) {
                flashMomentaryBtn(btnZoomOut);
                scheduleAutoHide();
                adjustZoom(-0.25f);
            }
        });
        btnZoomIn = makeBtn("zoom_in", "", new OnClickListener() {
            @Override public void onClick(View v) {
                flashMomentaryBtn(btnZoomIn);
                scheduleAutoHide();
                adjustZoom(0.25f);
            }
        });
        btnStream = makeBtn("stream", "", new OnClickListener() {
            @Override public void onClick(View v) {
                flashMomentaryBtn(btnStream);
                scheduleAutoHide();
                emitAction("streamurl", null);
            }
        });
        btnSnap = makeBtn("snap", "", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                captureVideoSnapshot();
            }
        });
        btnSnap.setVisibility(GONE);
        btnFloat = makeBtn("float", "", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                emitAction("float", null);
            }
        });
        btnFloat.setVisibility(GONE);
        btnPin = makeBtn("pin", "", new OnClickListener() {
            @Override public void onClick(View v) {
                pinned = !pinned;
                syncAllHudHighlights();
                scheduleAutoHide();
                emitAction("pin", null);
            }
        });
        btnPin.setVisibility(GONE);
        // Unique player controls (no duplicates of Mini Theatre header bar icons)
        topStrip.addView(btnDecoder);
        topStrip.addView(btnAudioTrack);
        topStrip.addView(btnMute);
        topStrip.addView(btnSub);
        topStrip.addView(btnSpeed);
        topStrip.addView(btnZoomOut);
        topStrip.addView(btnZoomIn);
        topStrip.addView(btnStream);
        topStrip.addView(btnInfo);
        topStrip.addView(btnSnap);
        addView(topStrip, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Subtitle display above bottom strip
        subtitleView = new TextView(activity);
        subtitleView.setTextColor(Color.WHITE);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        subtitleView.setTypeface(Typeface.DEFAULT_BOLD);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setShadowLayer(4f, 0f, 1.5f, Color.BLACK);
        subtitleView.setPadding(dp(8), dp(2), dp(8), dp(2));
        subtitleView.setBackground(pillBg(Color.argb(145, 0, 0, 0), 0, 6));
        subtitleView.setVisibility(GONE);
        FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        subLp.bottomMargin = dp(56);
        subLp.leftMargin = dp(12);
        subLp.rightMargin = dp(12);
        addView(subtitleView, subLp);

        // Compact top-center HUD pill ONLY for Seek / Speed (never covers center during volume/brightness)
        gesturePill = new LinearLayout(activity);
        gesturePill.setOrientation(LinearLayout.VERTICAL);
        gesturePill.setGravity(Gravity.CENTER);
        gesturePill.setPadding(dp(12), dp(5), dp(12), dp(5));
        gesturePill.setBackground(pillBg(Color.argb(210, 12, 22, 38), Color.argb(175, 147, 197, 253), 12));
        gestureTextView = new TextView(activity);
        gestureTextView.setTextColor(Color.WHITE);
        gestureTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        gestureTextView.setTypeface(Typeface.DEFAULT_BOLD);
        gestureTextView.setGravity(Gravity.CENTER);
        gesturePill.addView(gestureTextView);

        gestureMeterBar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        gestureMeterBar.setMax(100);
        gestureMeterBar.setProgress(50);
        if (gestureMeterBar.getProgressDrawable() != null) {
            gestureMeterBar.getProgressDrawable().setColorFilter(Color.rgb(96, 165, 250), PorterDuff.Mode.SRC_IN);
        }
        LinearLayout.LayoutParams gmLp = new LinearLayout.LayoutParams(dp(96), dp(4));
        gmLp.topMargin = dp(4);
        gestureMeterBar.setVisibility(GONE);
        gesturePill.addView(gestureMeterBar, gmLp);

        gesturePill.setVisibility(GONE);
        FrameLayout.LayoutParams gpLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        gpLp.topMargin = dp(38);
        addView(gesturePill, gpLp);

        // Sleek Vertical Left Edge Bar (Brightness)
        leftGesturePill = new LinearLayout(activity);
        leftGesturePill.setOrientation(LinearLayout.VERTICAL);
        leftGesturePill.setGravity(Gravity.CENTER_HORIZONTAL);
        leftGesturePill.setPadding(dp(5), dp(6), dp(5), dp(6));
        leftGesturePill.setBackground(pillBg(Color.argb(190, 10, 20, 36), Color.argb(165, 147, 197, 253), 10));
        leftGestureTextView = new TextView(activity);
        leftGestureTextView.setTextColor(Color.WHITE);
        leftGestureTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        leftGestureTextView.setTypeface(Typeface.DEFAULT_BOLD);
        leftGestureTextView.setSingleLine(true);
        leftGestureTextView.setGravity(Gravity.CENTER);
        leftGesturePill.addView(leftGestureTextView);
        leftGestureBar = new VerticalLevelBar(activity);
        LinearLayout.LayoutParams lgbLp = new LinearLayout.LayoutParams(dp(6), dp(72));
        lgbLp.topMargin = dp(4);
        leftGesturePill.addView(leftGestureBar, lgbLp);
        leftGesturePill.setVisibility(GONE);
        FrameLayout.LayoutParams lgLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL);
        lgLp.leftMargin = dp(8);
        addView(leftGesturePill, lgLp);

        // Sleek Vertical Right Edge Bar (Volume)
        rightGesturePill = new LinearLayout(activity);
        rightGesturePill.setOrientation(LinearLayout.VERTICAL);
        rightGesturePill.setGravity(Gravity.CENTER_HORIZONTAL);
        rightGesturePill.setPadding(dp(5), dp(6), dp(5), dp(6));
        rightGesturePill.setBackground(pillBg(Color.argb(190, 10, 20, 36), Color.argb(165, 147, 197, 253), 10));
        rightGestureTextView = new TextView(activity);
        rightGestureTextView.setTextColor(Color.WHITE);
        rightGestureTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        rightGestureTextView.setTypeface(Typeface.DEFAULT_BOLD);
        rightGestureTextView.setSingleLine(true);
        rightGestureTextView.setGravity(Gravity.CENTER);
        rightGesturePill.addView(rightGestureTextView);
        rightGestureBar = new VerticalLevelBar(activity);
        LinearLayout.LayoutParams rgbLp = new LinearLayout.LayoutParams(dp(6), dp(72));
        rgbLp.topMargin = dp(4);
        rightGesturePill.addView(rightGestureBar, rgbLp);
        rightGesturePill.setVisibility(GONE);
        FrameLayout.LayoutParams rgLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL);
        rgLp.rightMargin = dp(8);
        addView(rightGesturePill, rgLp);

        // Bottom overlay strip without dark gradient band (individual frosted icon pills only)
        bottomStrip = new LinearLayout(activity);
        bottomStrip.setOrientation(LinearLayout.VERTICAL);
        bottomStrip.setPadding(dp(4), dp(2), dp(4), dp(4));
        bottomStrip.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout seekRow = new LinearLayout(activity);
        seekRow.setOrientation(LinearLayout.HORIZONTAL);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);
        seekBar = new SeekBar(activity);
        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && durationMs > 0) {
                    long t = (durationMs * p) / 1000L;
                    timeText.setText(formatMs(t) + " / " + formatMs(durationMs));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {
                userSeeking = true;
                mainHandler.removeCallbacks(hideHudTask);
                if (gesturePill != null) gesturePill.setVisibility(GONE);
            }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                userSeeking = false;
                if (durationMs > 0) seekTo((durationMs * sb.getProgress()) / 1000L);
                scheduleAutoHide();
            }
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        seekRow.addView(seekBar, sbLp);
        timeText = new TextView(activity);
        timeText.setText("0:00 / 0:00");
        timeText.setTextColor(Color.rgb(240, 249, 255));
        timeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        timeText.setSingleLine(true);
        timeText.setPadding(dp(6), dp(2), dp(6), dp(2));
        timeText.setBackground(pillBg(Color.argb(145, 10, 20, 36), Color.argb(75, 148, 163, 184), 6));
        seekRow.addView(timeText);
        bottomStrip.addView(seekRow);

        LinearLayout actRow = new LinearLayout(activity);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setGravity(Gravity.CENTER_VERTICAL);
        actRow.setPadding(0, dp(2), 0, 0);

        btnPlayPause = makeBtn("play", "", new OnClickListener() {
            @Override public void onClick(View v) { togglePlayPause(); flashMomentaryBtn(btnPlayPause); scheduleAutoHide(); }
        });
        btnRew = makeBtn("rew", "", new OnClickListener() {
            @Override public void onClick(View v) { seekBy(-10000L); flashMomentaryBtn(btnRew); scheduleAutoHide(); }
        });
        btnFwd = makeBtn("fwd", "", new OnClickListener() {
            @Override public void onClick(View v) { seekBy(10000L); flashMomentaryBtn(btnFwd); scheduleAutoHide(); }
        });
        btnAspect = makeBtn("", "Fit", new OnClickListener() {
            @Override public void onClick(View v) { cycleAspect(); scheduleAutoHide(); }
        });
        btnAspect.setPadding(dp(7), dp(2), dp(7), dp(2));
        btnAspect.setMinimumWidth(dp(44));
        btnAspect.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)));
        btnRotate = makeBtn("rotate", "", new OnClickListener() {
            @Override public void onClick(View v) { rotateVideo90(); scheduleAutoHide(); }
        });
        btnLoop = makeBtn("loop", "", new OnClickListener() {
            @Override public void onClick(View v) {
                looping = !looping;
                syncBtnHighlight(btnLoop, looping);
                applyLoopInternal();
                scheduleAutoHide();
            }
        });
        btnShare = makeBtn("share", "", new OnClickListener() {
            @Override public void onClick(View v) {
                flashMomentaryBtn(btnShare);
                scheduleAutoHide();
                emitAction("share-media", null);
            }
        });
        btnLock = makeBtn("lock", "", new OnClickListener() {
            @Override public void onClick(View v) { setLocked(true); }
        });
        btnOrient = makeBtn("orient_auto", "", new OnClickListener() {
            @Override public void onClick(View v) { cycleFullscreenOrient(); scheduleAutoHide(); }
        });
        btnOrient.setVisibility(GONE);
        btnFullscreen = makeBtn("fullscreen", "", new OnClickListener() {
            @Override public void onClick(View v) {
                toggleTotalAppFullscreen();
                scheduleAutoHide();
            }
        });
        // Bottom unique player controls (Fullscreen Exit & Orient appear when totalAppFullscreen hides header bar)
        actRow.addView(btnRew);
        actRow.addView(btnPlayPause);
        actRow.addView(btnFwd);
        actRow.addView(btnAspect);
        actRow.addView(btnRotate);
        actRow.addView(btnLoop);
        actRow.addView(btnShare);
        actRow.addView(btnLock);
        actRow.addView(btnOrient);
        actRow.addView(btnFullscreen);
        bottomStrip.addView(actRow);
        addView(bottomStrip, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        buildInteriorDockUi();

        unlockCornerBtn = makeBtn("unlock", "Unlock", new OnClickListener() {
            @Override public void onClick(View v) { setLocked(false); }
        });
        LinearLayout.LayoutParams ulLp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(29));
        unlockCornerBtn.setLayoutParams(ulLp);
        unlockCornerBtn.setPadding(dp(10), dp(3), dp(10), dp(3));
        unlockCornerBtn.setVisibility(GONE);
        FrameLayout.LayoutParams uLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        uLp.leftMargin = dp(8);
        uLp.topMargin = dp(8);
        addView(unlockCornerBtn, uLp);
    }

    private void syncBtnHighlight(HudButton btn, boolean on) {
        if (btn == null) return;
        btn.selectedState = on;
        int accentFill = Color.argb(235, Color.red(themeAccentColor), Color.green(themeAccentColor), Color.blue(themeAccentColor));
        btn.setBackground(pillBg(
                on ? accentFill : Color.argb(140, 15, 28, 48),
                on ? Color.argb(245, 255, 255, 255) : Color.argb(85, 148, 163, 184),
                8));
    }

    public void setAccentHex(String hex) {
        if (TextUtils.isEmpty(hex)) return;
        try {
            themeAccentColor = Color.parseColor(hex.trim());
            syncAllHudHighlights();
        } catch (Exception ignored) { }
    }

    private void syncAllHudHighlights() {
        syncBtnHighlight(btnInfo, "info".equals(activeInteriorKind) && interiorPanel != null && interiorPanel.getVisibility() == VISIBLE);
        syncBtnHighlight(btnPin, pinned);
        syncBtnHighlight(btnStream, false);
        syncBtnHighlight(btnDecoder, userToggledDecoder && !"HW".equals(decoderMode));
        syncBtnHighlight(btnAudioTrack, swAudioEnabled || !TextUtils.isEmpty(externalAudioSource) || selectedAudioTrack >= 0);
        if (btnMute != null) {
            btnMute.setIconKind(userMuted ? "mute" : "unmute");
            syncBtnHighlight(btnMute, userMuted);
        }
        syncBtnHighlight(btnSub, !externalSubCues.isEmpty() || selectedSubTrack >= 0);
        syncBtnHighlight(btnSpeed, Math.abs(playSpeed - 1.0f) > 0.05f);
        syncBtnHighlight(btnZoomOut, userZoom < 0.98f);
        syncBtnHighlight(btnZoomIn, userZoom > 1.02f);
        syncBtnHighlight(btnShare, false);
        syncBtnHighlight(btnFloat, floating);
        boolean playingNow = isPlayingSafe();
        btnPlayPause.setIconKind(playingNow ? "pause" : "play");
        syncBtnHighlight(btnPlayPause, false);
        syncBtnHighlight(btnAspect, aspectMode != 0);
        syncBtnHighlight(btnRotate, (userRotationDeg % 360) != 0);
        syncBtnHighlight(btnLoop, looping);
        syncBtnHighlight(btnLock, locked);
        if (btnPin != null) btnPin.setVisibility(GONE);
        if (btnInfo != null) btnInfo.setVisibility(totalAppFullscreen ? VISIBLE : GONE);
        if (btnSnap != null) btnSnap.setVisibility(totalAppFullscreen ? VISIBLE : GONE);
        if (btnOrient != null) {
            btnOrient.setVisibility(totalAppFullscreen ? VISIBLE : GONE);
            String ok = totalOrientMode == 1 ? "orient_land" : (totalOrientMode == 2 ? "orient_port" : "orient_auto");
            btnOrient.setIconKind(ok);
            syncBtnHighlight(btnOrient, totalAppFullscreen && totalOrientMode != 0);
        }
        if (btnFullscreen != null) {
            boolean fsActive = totalAppFullscreen;
            btnFullscreen.setVisibility(fsActive ? VISIBLE : GONE);
            btnFullscreen.setIconKind(fsActive ? "fullscreen_exit" : "fullscreen");
            syncBtnHighlight(btnFullscreen, fsActive);
        }
    }

    public boolean isTotalFullscreen() {
        return totalAppFullscreen;
    }

    public int getTotalOrientMode() {
        return totalOrientMode;
    }

    public void refreshFullscreenSurfaceBg() {
        setBackgroundColor(totalAppFullscreen ? (audioOnly ? Color.rgb(12, 22, 38) : Color.BLACK) : (audioOnly ? Color.rgb(12, 22, 38) : Color.TRANSPARENT));
    }

    public void enterTotalFullscreen() {
        if (totalAppFullscreen) return;
        toggleTotalAppFullscreen();
    }

    public void exitTotalFullscreen() {
        if (!totalAppFullscreen) return;
        totalAppFullscreen = false;
        totalOrientMode = 0;
        refreshFullscreenSurfaceBg();
        syncAllHudHighlights();
        if (callback != null) callback.onTotalFullscreenChanged(false, 0);
        post(new Runnable() {
            @Override public void run() {
                applySurfaceAspect();
                updateInteriorPanelBounds();
            }
        });
    }

    private void toggleTotalAppFullscreen() {
        totalAppFullscreen = !totalAppFullscreen;
        if (!totalAppFullscreen) totalOrientMode = 0;
        refreshFullscreenSurfaceBg();
        syncAllHudHighlights();
        if (callback != null) callback.onTotalFullscreenChanged(totalAppFullscreen, totalOrientMode);
        showGestureHud(totalAppFullscreen ? "Fullscreen (Auto Rotate)" : "Exit Fullscreen");
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() { if (gesturePill != null) gesturePill.setVisibility(GONE); }
        }, 700);
        post(new Runnable() {
            @Override public void run() {
                applySurfaceAspect();
                updateInteriorPanelBounds();
            }
        });
    }

    private void cycleFullscreenOrient() {
        totalOrientMode = (totalOrientMode + 1) % 3; // 0=Auto, 1=Landscape, 2=Portrait
        syncAllHudHighlights();
        if (totalAppFullscreen && callback != null) {
            callback.onTotalFullscreenChanged(true, totalOrientMode);
        }
        String lbl = totalOrientMode == 1 ? "Landscape" : (totalOrientMode == 2 ? "Portrait" : "Auto Rotate");
        showGestureHud(lbl);
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() { if (gesturePill != null) gesturePill.setVisibility(GONE); }
        }, 700);
    }

    public void setFullscreenState(boolean fs) {
        fullscreenMode = fs;
        syncAllHudHighlights();
    }

    private void wireGestures() {
        gestureDetector = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (locked) {
                    unlockCornerBtn.setVisibility(unlockCornerBtn.getVisibility() == VISIBLE ? GONE : VISIBLE);
                    return true;
                }
                if (interiorPanel != null && interiorPanel.getVisibility() == VISIBLE) {
                    hideInteriorPanel();
                    return true;
                }
                setHudVisible(!hudVisible);
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (locked) return true;
                int w = Math.max(1, getWidth());
                float x = e.getX();
                if (x < w * 0.33f) {
                    seekBy(-10000L);
                    showGestureHud("-10s");
                } else if (x > w * 0.67f) {
                    seekBy(10000L);
                    showGestureHud("+10s");
                } else {
                    togglePlayPause();
                }
                return true;
            }
        });
        scaleDetector = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (locked || audioOnly) return false;
                userZoom = Math.max(0.5f, Math.min(3.0f, userZoom * d.getScaleFactor()));
                applySurfaceAspect();
                syncBtnHighlight(btnZoomOut, userZoom < 0.98f);
                syncBtnHighlight(btnZoomIn, userZoom > 1.02f);
                showGestureHud("Zoom " + Math.round(userZoom * 100f) + "%", Math.round(userZoom * 100f), 300);
                return true;
            }
        });
    }

    private String currentNoteScopeKey() {
        if (TextUtils.isEmpty(currentKey)) return "";
        int bar = currentKey.indexOf('|');
        return bar > 0 ? currentKey.substring(0, bar) : currentKey;
    }

    private float readSystemBrightnessNorm() {
        try {
            int val = Settings.System.getInt(activity.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
            return Math.max(0f, Math.min(1f, val / 255f));
        } catch (Exception e) {
            return 0.5f;
        }
    }

    private void syncWindowBrightness() {
        try {
            WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
            String scope = currentNoteScopeKey();
            boolean activeVideoHere = (!audioOnly && getVisibility() == VISIBLE && !suppressedByOverlay && (hwPlayer != null || codecEngine != null || awaitingSurfaceStart));
            if (activeVideoHere && !scope.isEmpty() && noteBrightnessMap.containsKey(scope)) {
                float nb = Math.max(0f, Math.min(1f, noteBrightnessMap.get(scope)));
                if (lp.screenBrightness != nb) {
                    lp.screenBrightness = nb;
                    activity.getWindow().setAttributes(lp);
                }
                if (darkVeil != null) {
                    darkVeil.setAlpha(nb <= 0.005f ? 0.58f : (nb < 0.16f ? (0.16f - nb) * 3.0f : 0f));
                }
            } else {
                if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
                    activity.getWindow().setAttributes(lp);
                }
                if (darkVeil != null && darkVeil.getAlpha() != 0f) darkVeil.setAlpha(0f);
            }
        } catch (Exception ignored) { }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (suppressedByOverlay || getVisibility() != VISIBLE) return false;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (suppressedByOverlay || getVisibility() != VISIBLE) return false;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        gestureDetector.onTouchEvent(ev);
        if (scaleDetector != null) scaleDetector.onTouchEvent(ev);
        if (locked) return true;

        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
            downY = ev.getY();
            gestureMode = 0;
            gestureSeekTargetMs = -1;
            String scope = currentNoteScopeKey();
            WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
            if (!scope.isEmpty() && noteBrightnessMap.containsKey(scope)) downBrightness = noteBrightnessMap.get(scope);
            else downBrightness = lp.screenBrightness < 0f ? readSystemBrightnessNorm() : lp.screenBrightness;
            if (audioManager != null) {
                startVolumeFloat = (float) audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            }
            mainHandler.postDelayed(longPressBoostTask, 460);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (ev.getPointerCount() > 1 || (scaleDetector != null && scaleDetector.isInProgress())) {
                mainHandler.removeCallbacks(longPressBoostTask);
                gestureMode = 0;
                return true;
            }
            float dx = ev.getX() - downX;
            float dy = ev.getY() - downY;
            if (gestureMode == 0 && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                mainHandler.removeCallbacks(longPressBoostTask);
                if (!longPressSpeedBoost) {
                    if (Math.abs(dx) > Math.abs(dy) * 1.15f) {
                        gestureMode = 3;
                    } else if (downX < getWidth() * 0.5f && !audioOnly) {
                        gestureMode = 1;
                    } else {
                        gestureMode = 2;
                    }
                }
            }
            if (gestureMode == 1 && !audioOnly) {
                float delta = -dy / Math.max(dp(110), getHeight() * 0.78f);
                float nextB = Math.max(0.0f, Math.min(1.0f, downBrightness + delta));
                if (nextB < 0.008f) nextB = 0.0f;
                String scope = currentNoteScopeKey();
                if (!scope.isEmpty()) noteBrightnessMap.put(scope, nextB);
                WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
                lp.screenBrightness = nextB;
                activity.getWindow().setAttributes(lp);
                darkVeil.setAlpha(nextB <= 0.005f ? 0.58f : (nextB < 0.16f ? (0.16f - nextB) * 3.0f : 0f));
                int bPct = Math.round(nextB * 100f);
                showLeftVerticalHud("☀ " + bPct + "%", bPct);
            } else if (gestureMode == 2 && audioManager != null) {
                float delta = (-dy / Math.max(dp(110), getHeight() * 0.85f)) * maxMusicVol;
                int nextV = Math.max(0, Math.min(maxMusicVol, Math.round(startVolumeFloat + delta)));
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextV, 0);
                int pct = Math.round((nextV * 100f) / maxMusicVol);
                showRightVerticalHud("♪ " + pct + "%", pct);
            } else if (gestureMode == 3 && durationMs > 0) {
                long cur = getCurrentPositionSafe();
                long offset = (long) ((dx / Math.max(dp(120), getWidth())) * Math.min(120000L, Math.max(30000L, durationMs / 3L)));
                gestureSeekTargetMs = Math.max(0L, Math.min(durationMs, cur + offset));
                String sign = offset >= 0 ? "+" : "";
                int sPct = durationMs > 0 ? (int) Math.min(1000L, (gestureSeekTargetMs * 1000L) / durationMs) : 0;
                showGestureHud(formatMs(gestureSeekTargetMs) + " (" + sign + (offset / 1000L) + "s)", sPct, 1000);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mainHandler.removeCallbacks(longPressBoostTask);
            if (longPressSpeedBoost) {
                longPressSpeedBoost = false;
                applySpeedInternal(speedBeforeBoost, false);
                showGestureHud(formatSpeed(playSpeed));
            }
            if (gestureMode == 3 && gestureSeekTargetMs >= 0) {
                seekTo(gestureSeekTargetMs);
            }
            gestureMode = 0;
            gestureSeekTargetMs = -1;
            hideGestureBarsImmediately();
            return true;
        }
        return true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 4 && h > 4) {
            applySurfaceAspect();
            if (interiorPanel != null && interiorPanel.getVisibility() == VISIBLE && !TextUtils.isEmpty(activeInteriorKind)) {
                postRelayoutInteriorPanel();
            }
            maybeLaunchAwaitingSurface();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        int w = right - left;
        int h = bottom - top;
        int compactFlag = (w < dp(340) || h < dp(215)) ? 1 : 0;
        if (lastLayoutCompact != compactFlag) {
            lastLayoutCompact = compactFlag;
            final boolean compact = (compactFlag == 1);
            post(new Runnable() {
                @Override public void run() {
                    float sp = compact ? 8.4f : 9.4f;
                    int btnH = compact ? dp(26) : dp(30);
                    HudButton[] all = {btnInfo, btnDecoder, btnAudioTrack, btnMute, btnSub, btnSpeed, btnZoomOut, btnZoomIn, btnStream, btnSnap, btnFloat,
                            btnRew, btnPlayPause, btnFwd, btnAspect, btnRotate, btnLoop, btnPin, btnShare, btnLock, btnOrient, btnFullscreen};
                    for (HudButton b : all) {
                        if (b != null) {
                            b.setTextSizeSp(sp);
                            if (b.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                                LinearLayout.LayoutParams blp = (LinearLayout.LayoutParams) b.getLayoutParams();
                                if (b == btnAspect) {
                                    blp.width = LayoutParams.WRAP_CONTENT;
                                    b.setMinimumWidth(dp(compact ? 38 : 44));
                                }
                                if (blp.height != btnH) {
                                    blp.height = btnH;
                                }
                                b.setLayoutParams(blp);
                            }
                        }
                    }
                    if (subtitleView != null) {
                        FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) subtitleView.getLayoutParams();
                        int bm = compact ? dp(44) : dp(62);
                        if (slp.bottomMargin != bm) {
                            slp.bottomMargin = bm;
                            subtitleView.setLayoutParams(slp);
                        }
                        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleSizeSp);
                    }
                    applySurfaceAspect();
                    if (interiorPanel != null && interiorPanel.getVisibility() == VISIBLE && !TextUtils.isEmpty(activeInteriorKind)) {
                        relayoutInteriorPanelNow(false);
                    }
                }
            });
        } else if (changed) {
            post(new Runnable() {
                @Override public void run() {
                    applySurfaceAspect();
                    if (interiorPanel != null && interiorPanel.getVisibility() == VISIBLE && !TextUtils.isEmpty(activeInteriorKind)) {
                        relayoutInteriorPanelNow(false);
                    }
                    maybeLaunchAwaitingSurface();
                }
            });
        }
    }

    public void setSuppressedByOverlay(boolean suppressed) {
        suppressedByOverlay = suppressed;
        setAlpha(suppressed ? 0f : 1f);
        setClickable(!suppressed);
        stopExtAudioRunner();
        syncWindowBrightness();
    }

    public void setBounds(int leftPx, int topPx, int widthPx, int heightPx, boolean visibleNow) {
        if (!visibleNow || widthPx <= 4 || heightPx <= 4) {
            if (getVisibility() != GONE) setVisibility(GONE);
            syncWindowBrightness();
            return;
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        if (lp == null) lp = new FrameLayout.LayoutParams(widthPx, heightPx);
        boolean changed = (lp.leftMargin != leftPx || lp.topMargin != topPx || lp.width != widthPx || lp.height != heightPx);
        lp.leftMargin = leftPx;
        lp.topMargin = topPx;
        lp.width = widthPx;
        lp.height = heightPx;
        lp.gravity = Gravity.TOP | Gravity.START;
        boolean becameVisible = (getVisibility() != VISIBLE);
        if (changed) setLayoutParams(lp);
        if (becameVisible) setVisibility(VISIBLE);
        if ((changed || becameVisible) && interiorPanel != null && interiorPanel.getVisibility() == VISIBLE && !TextUtils.isEmpty(activeInteriorKind)) {
            postRelayoutInteriorPanel();
        }
        syncWindowBrightness();
        if (!audioOnly && renderSurface == null && textureView != null && textureView.isAvailable()) {
            SurfaceTexture st = textureView.getSurfaceTexture();
            if (st != null) renderSurface = new Surface(st);
        }
        if (changed) {
            post(new Runnable() {
                @Override public void run() {
                    applySurfaceAspect();
                    maybeLaunchAwaitingSurface();
                }
            });
        } else if (awaitingSurfaceStart) {
            maybeLaunchAwaitingSurface();
        }
    }

    public void stopPlaybackCompletely() {
        loadGeneration++;
        pendingResolvedMedia = null;
        awaitingSurfaceStart = false;
        currentKey = "";
        currentSource = "";
        if (totalAppFullscreen) {
            totalAppFullscreen = false;
            totalOrientMode = 0;
            if (callback != null) callback.onTotalFullscreenChanged(false, 0);
        }
        releasePlayer();
        hideInteriorPanel();
        if (subtitleView != null) subtitleView.setVisibility(GONE);
        setBounds(0, 0, 0, 0, false);
    }

    public void loadMedia(final String mediaKey, final String sourcePath, final String mimeType,
                          final String title, final boolean isAudio, final long resumeMs,
                          final String mode, final boolean swAud, final boolean isPinned,
                          final boolean isFloating, final float speedVal) {
        loadGeneration++;
        pendingResolvedMedia = null;
        awaitingSurfaceStart = false;
        hideInteriorPanel();
        String newKeySafe = mediaKey == null ? "" : mediaKey;
        if (!newKeySafe.equals(currentKey)) {
            externalAudioSource = "";
            externalAudioName = "";
            audioSyncMs = 0L;
        }
        releasePlayer();
        currentKey = newKeySafe;
        currentSource = sourcePath == null ? "" : sourcePath;
        currentMime = mimeType == null ? "" : mimeType;
        currentTitle = TextUtils.isEmpty(title) ? "Media" : title;
        audioOnly = isAudio;
        pendingResumeMs = Math.max(0L, resumeMs);
        decoderMode = TextUtils.isEmpty(mode) ? "HW" : mode.toUpperCase(Locale.ROOT);
        swAudioEnabled = swAud;
        pinned = isPinned;
        floating = isFloating;
        playSpeed = speedVal > 0.1f ? speedVal : 1.0f;
        userZoom = 1.0f;
        videoW = 0;
        videoH = 0;
        userMuted = false;
        userRotationDeg = 0;
        containerRotationDeg = 0;
        aspectMode = 0;
        selectedAudioTrack = -1;
        selectedSubTrack = -1;
        externalSubCues.clear();
        userToggledDecoder = false;
        userToggledAudio = false;
        userToggledSub = false;
        didFallbackResolve = false;
        internalTimedText = "";
        durationMs = 0L;
        selectedVideoCodecName = "";
        selectedAudioCodecName = "";
        activeVideoCodecName = "";
        activeAudioCodecName = "";
        currentVideoMime = "";
        currentAudioMime = "";
        deviceVideoCodecs.clear();
        deviceAudioCodecs.clear();
        while (audioTracksJson.length() > 0) audioTracksJson.remove(0);
        while (internalSubTracksJson.length() > 0) internalSubTracksJson.remove(0);

        btnDecoder.setText(decoderMode);
        btnSpeed.setText(formatSpeed(playSpeed));
        btnAspect.setText("Fit");
        btnZoomOut.setVisibility(VISIBLE);
        btnZoomIn.setVisibility(VISIBLE);
        btnSnap.setVisibility(totalAppFullscreen ? VISIBLE : GONE);
        btnAspect.setVisibility(VISIBLE);
        btnRotate.setVisibility(VISIBLE);
        if (audioStageBadge != null) {
            audioStageBadge.setRotation(0f);
            audioStageBadge.setScaleX(1f);
            audioStageBadge.setScaleY(1f);
        }
        syncAllHudHighlights();

        rebuildTextureView(!audioOnly);
        if (textureView != null) {
            textureView.setVisibility(audioOnly ? GONE : VISIBLE);
            if (!audioOnly) {
                textureView.setScaleX(1f);
                textureView.setScaleY(1f);
                if (renderSurface == null && textureView.isAvailable()) {
                    SurfaceTexture st = textureView.getSurfaceTexture();
                    if (st != null) renderSurface = new Surface(st);
                }
                textureView.requestLayout();
                applySurfaceAspect();
            }
        }
        setBackgroundColor(totalAppFullscreen ? (audioOnly ? Color.rgb(12, 22, 38) : Color.BLACK) : (audioOnly ? Color.rgb(12, 22, 38) : Color.TRANSPARENT));
        setAlpha(suppressedByOverlay ? 0f : 1f);
        setClickable(!suppressedByOverlay);
        if (darkVeil != null) {
            darkVeil.setAlpha(0f);
            darkVeil.setVisibility(audioOnly ? GONE : VISIBLE);
        }
        if (subtitleView != null) subtitleView.setVisibility(GONE);
        audioStageBadge.setVisibility(audioOnly ? VISIBLE : GONE);
        if (audioOnly) {
            audioTitleView.setText(currentTitle);
            audioMetaView.setText(decoderMode);
            loadAudioCoverArtAsync(currentSource);
        }
        syncWindowBrightness();
        setHudVisible(true);
        startPlaybackAsync();
    }

    private boolean isVideoSurfaceReady() {
        if (audioOnly) return true;
        if (textureView == null || !textureView.isAvailable()) return false;
        if (textureView.getWidth() <= 8 || textureView.getHeight() <= 8) return false;
        if (getWidth() <= 8 || getHeight() <= 8) return false;
        if (renderSurface == null) {
            SurfaceTexture st = textureView.getSurfaceTexture();
            if (st != null) renderSurface = new Surface(st);
        }
        return renderSurface != null && renderSurface.isValid();
    }

    private void startPlaybackAsync() {
        isBufferingOrPreparing = true;
        final int gen = loadGeneration;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final ResolvedMedia rm = resolvePlayableSource(currentSource, currentMime, currentTitle);
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != loadGeneration) return;
                            if (!isVideoSurfaceReady()) {
                                pendingResolvedMedia = rm;
                                awaitingSurfaceStart = true;
                            } else {
                                startResolvedEngine(rm);
                            }
                        }
                    });
                } catch (final Exception err) {
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != loadGeneration) return;
                            isBufferingOrPreparing = false;
                            if (callback != null) callback.onError("Unable to open media: " + (err.getMessage() == null ? "unsupported source" : err.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    private void maybeLaunchAwaitingSurface() {
        if (!awaitingSurfaceStart || pendingResolvedMedia == null) return;
        if (isVideoSurfaceReady()) {
            ResolvedMedia rm = pendingResolvedMedia;
            pendingResolvedMedia = null;
            awaitingSurfaceStart = false;
            startResolvedEngine(rm);
        }
    }

    private static final class ResolvedMedia {
        String localPath;
        Uri contentUri;
        String remoteUrl;
    }

    private ResolvedMedia resolvePlayableSource(String raw, String mime, String title) throws Exception {
        ResolvedMedia rm = new ResolvedMedia();
        if (TextUtils.isEmpty(raw)) throw new IllegalArgumentException("Empty media source");
        String low = raw.trim().toLowerCase(Locale.ROOT);
        if (low.startsWith("http://") || low.startsWith("https://") || low.startsWith("rtsp://")) {
            rm.remoteUrl = raw.trim();
            return rm;
        }
        if (raw.startsWith("content://")) {
            // Codec engines (HW+/SW) require seekable FileDescriptor or cached file if stream isn't file-backed
            if (!"HW".equals(decoderMode) || didFallbackResolve) {
                File cached = NotesBridge.copyUriToMediaCacheStatic(activity, Uri.parse(raw), mime, title);
                if (cached != null && cached.isFile() && cached.length() > 0) {
                    tempSeekFile = cached;
                    rm.localPath = cached.getAbsolutePath();
                    return rm;
                }
            }
            rm.contentUri = Uri.parse(raw);
            return rm;
        }
        if (raw.startsWith("file://")) {
            File f = new File(Uri.parse(raw).getPath());
            if (f.exists()) { rm.localPath = f.getAbsolutePath(); return rm; }
        }
        File direct = new File(raw);
        if (direct.exists() && direct.canRead() && !raw.contains("/attachments/")) {
            rm.localPath = direct.getAbsolutePath();
            return rm;
        }
        // Encrypted attachment inside WebAttachmentStorage or virtual path -> copy/decrypt to temp file cleanly
        File tempDir = new File(activity.getCacheDir(), "mt_stream");
        tempDir.mkdirs();
        String ext = NotesBridge.extFromMimeStatic(mime, title);
        File out = new File(tempDir, "mt_" + Math.abs(raw.hashCode()) + ext);
        if (!out.exists() || out.length() == 0) {
            try (InputStream in = WebAttachmentStorage.openPlainStream(activity, raw);
                 java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) >= 0) if (n > 0) fos.write(buf, 0, n);
            }
        }
        rm.localPath = out.getAbsolutePath();
        return rm;
    }

    private void startResolvedEngine(ResolvedMedia rm) {
        if (rm.remoteUrl != null) {
            startHwMediaPlayer(rm);
            return;
        }
        if ("HW+".equals(decoderMode) || "SW".equals(decoderMode) || swAudioEnabled) {
            startExtractorEngine(rm, "SW".equals(decoderMode), swAudioEnabled);
        } else {
            startHwMediaPlayer(rm);
        }
    }

    private void startHwMediaPlayer(final ResolvedMedia rm) {
        try {
            final MediaPlayer mp = new MediaPlayer();
            hwPlayer = mp;
            hwPrepared = false;
            if (Build.VERSION.SDK_INT >= 21) {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(audioOnly ? AudioAttributes.CONTENT_TYPE_MUSIC : AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build());
            } else {
                mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            }
            if (!audioOnly && renderSurface != null && renderSurface.isValid()) {
                mp.setSurface(renderSurface);
            }
            if (rm.remoteUrl != null) mp.setDataSource(activity, Uri.parse(rm.remoteUrl));
            else if (rm.localPath != null) mp.setDataSource(rm.localPath);
            else if (rm.contentUri != null) mp.setDataSource(activity, rm.contentUri);
            mp.setLooping(looping);
            if (Build.VERSION.SDK_INT >= 16) {
                try { mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT); } catch (Exception ignored) { }
            }

            mp.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener() {
                @Override public void onVideoSizeChanged(MediaPlayer p, int w, int h) {
                    videoW = w; videoH = h;
                    applySurfaceAspect();
                    if (textureView != null) textureView.invalidate();
                    emitVideoSize();
                }
            });
            mp.setOnInfoListener(new MediaPlayer.OnInfoListener() {
                @Override public boolean onInfo(MediaPlayer p, int what, int extra) {
                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                        applySurfaceAspect();
                        if (textureView != null) {
                            textureView.setAlpha(1f);
                            textureView.invalidate();
                        }
                    }
                    return false;
                }
            });
            mp.setOnTimedTextListener(new MediaPlayer.OnTimedTextListener() {
                @Override public void onTimedText(MediaPlayer p, TimedText text) {
                    if (externalSubCues.isEmpty()) {
                        internalTimedText = (text != null && text.getText() != null) ? text.getText().trim() : "";
                        renderSubtitleText();
                    }
                }
            });
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    hwPrepared = true;
                    isBufferingOrPreparing = false;
                    durationMs = Math.max(0L, p.getDuration());
                    videoW = p.getVideoWidth();
                    videoH = p.getVideoHeight();
                    if (!audioOnly && renderSurface != null && renderSurface.isValid()) p.setSurface(renderSurface);
                    applySurfaceAspect();
                    emitVideoSize();
                    catalogMediaPlayerTracks(p);
                    if (rm.localPath != null || rm.contentUri != null) {
                        probeRealCodecsForHwAsync(rm);
                    }
                    if (pendingResumeMs > 800 && pendingResumeMs < durationMs - 1500) {
                        p.seekTo((int) pendingResumeMs);
                    }
                    applySpeedInternal(playSpeed, true);
                    syncEmbeddedAudioMute();
                    p.start();
                    startExtAudioIfNeeded();
                    btnPlayPause.setIconKind("pause");
                    syncAllHudHighlights();
                    syncWindowBrightness();
                    emitAction("state-changed", null);
                    mainHandler.removeCallbacks(progressTask);
                    mainHandler.post(progressTask);
                    scheduleAutoHide();
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) {
                    if (!looping) {
                        btnPlayPause.setIconKind("play");
                        syncAllHudHighlights();
                        emitAction("state-changed", null);
                        setHudVisible(true);
                    }
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p, int what, int extra) {
                    if (!didFallbackResolve) {
                        didFallbackResolve = true;
                        releasePlayer();
                        // Automatically promote to HW+ / SW decoder if standard HW MediaPlayer hits unsupported codec/URI
                        decoderMode = "HW+";
                        btnDecoder.setText("HW+");
                        startPlaybackAsync();
                        return true;
                    }
                    if (!"SW".equals(decoderMode)) {
                        releasePlayer();
                        decoderMode = "SW";
                        btnDecoder.setText("SW");
                        startPlaybackAsync();
                        return true;
                    }
                    isBufferingOrPreparing = false;
                    if (callback != null) callback.onError("Playback error (" + what + "/" + extra + ")");
                    return true;
                }
            });
            mp.prepareAsync();
        } catch (Exception e) {
            if (!didFallbackResolve) {
                didFallbackResolve = true;
                decoderMode = "HW+";
                btnDecoder.setText("HW+");
                startPlaybackAsync();
            } else if (callback != null) {
                callback.onError("Cannot start media: " + e.getMessage());
            }
        }
    }

    private void startExtractorEngine(ResolvedMedia rm, boolean forceSwVideo, boolean forceSwAudio) {
        if (rm.localPath == null) {
            if (!didFallbackResolve) {
                didFallbackResolve = true;
                startPlaybackAsync();
            }
            return;
        }
        codecEngine = new ExtractorCodecEngine(rm.localPath, audioOnly ? null : renderSurface, forceSwVideo, forceSwAudio, selectedAudioTrack, loadGeneration);
        codecEngine.start(pendingResumeMs, playSpeed, looping);
    }

    private void catalogMediaPlayerTracks(MediaPlayer mp) {
        while (audioTracksJson.length() > 0) audioTracksJson.remove(0);
        while (internalSubTracksJson.length() > 0) internalSubTracksJson.remove(0);
        try {
            MediaPlayer.TrackInfo[] info = mp.getTrackInfo();
            if (info != null) {
                for (int i = 0; i < info.length; i++) {
                    MediaPlayer.TrackInfo ti = info[i];
                    int type = ti.getTrackType();
                    String lang = TextUtils.isEmpty(ti.getLanguage()) ? "und" : ti.getLanguage();
                    if (type == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) {
                        audioTracksJson.put(new JSONObject().put("index", i).put("label", "Track " + (audioTracksJson.length() + 1) + " (" + lang + ")").put("lang", lang));
                    } else if (type == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT || type == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE) {
                        internalSubTracksJson.put(new JSONObject().put("index", i).put("label", "Sub " + (internalSubTracksJson.length() + 1) + " (" + lang + ")").put("lang", lang));
                    }
                }
            }
        } catch (Exception ignored) { }
        notifyTracksReady();
    }

    private void notifyTracksReady() {
        if (callback == null) return;
        try {
            JSONObject obj = new JSONObject()
                    .put("mediaKey", currentKey)
                    .put("decoder", decoderMode)
                    .put("durationMs", durationMs)
                    .put("audioTracks", audioTracksJson)
                    .put("subTracks", internalSubTracksJson)
                    .put("selectedAudioTrack", selectedAudioTrack)
                    .put("selectedSubTrack", selectedSubTrack);
            callback.onTracksReady(obj);
            syncAllHudHighlights();
        } catch (Exception ignored) { }
    }

    public void setDecoderMode(String mode, boolean forceReload) {
        String m = TextUtils.isEmpty(mode) ? "HW" : mode.toUpperCase(Locale.ROOT);
        if (!"HW".equals(m) && !"HW+".equals(m) && !"SW".equals(m)) m = "HW";
        boolean changed = !m.equals(decoderMode);
        decoderMode = m;
        btnDecoder.setText(m);
        syncBtnHighlight(btnDecoder, userToggledDecoder && !"HW".equals(m));
        if (audioOnly) audioMetaView.setText(decoderMode + (swAudioEnabled ? " · SW Audio" : " · HW Audio"));
        if ((changed || forceReload) && !TextUtils.isEmpty(currentSource)) {
            long resumeAt = getCurrentPositionSafe();
            loadGeneration++;
            pendingResolvedMedia = null;
            awaitingSurfaceStart = false;
            releasePlayer();
            if (textureView == null && !audioOnly) rebuildTextureView(true);
            if (textureView != null && !audioOnly) {
                textureView.setVisibility(VISIBLE);
                if (renderSurface == null && textureView.isAvailable()) {
                    SurfaceTexture st = textureView.getSurfaceTexture();
                    if (st != null) renderSurface = new Surface(st);
                }
            }
            pendingResumeMs = resumeAt;
            didFallbackResolve = false;
            startPlaybackAsync();
        }
    }

    public void setSwAudio(boolean enabled) {
        boolean changed = (swAudioEnabled != enabled);
        swAudioEnabled = enabled;
        syncAllHudHighlights();
        if (audioOnly) audioMetaView.setText(decoderMode + (swAudioEnabled ? " · SW Audio" : ""));
        if (changed && !TextUtils.isEmpty(currentSource)) {
            long resumeAt = getCurrentPositionSafe();
            loadGeneration++;
            pendingResolvedMedia = null;
            awaitingSurfaceStart = false;
            releasePlayer();
            if (!audioOnly) rebuildTextureView(true);
            if (textureView != null && !audioOnly) {
                textureView.setVisibility(VISIBLE);
                if (renderSurface == null && textureView.isAvailable()) {
                    SurfaceTexture st = textureView.getSurfaceTexture();
                    if (st != null) renderSurface = new Surface(st);
                }
            }
            pendingResumeMs = resumeAt;
            didFallbackResolve = false;
            startPlaybackAsync();
        }
    }

    private void loadAudioCoverArtAsync(final String rawSrc) {
        final int artGen = ++coverLoadGen;
        if (audioCoverView != null) {
            audioCoverView.setPadding(dp(10), dp(10), dp(10), dp(10));
            audioCoverView.setImageDrawable(new VectorIconDrawable("audio"));
        }
        if (TextUtils.isEmpty(rawSrc) || rawSrc.startsWith("http://") || rawSrc.startsWith("https://")) return;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap artBmp = null;
                String autoLrc = "";
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                try {
                    String resolvedPath = null;
                    if (rawSrc.startsWith("content://")) {
                        mmr.setDataSource(activity, Uri.parse(rawSrc));
                    } else if (rawSrc.startsWith("file://")) {
                        resolvedPath = Uri.parse(rawSrc).getPath();
                        mmr.setDataSource(resolvedPath);
                    } else {
                        ResolvedMedia rm = resolvePlayableSource(rawSrc, currentMime, currentTitle);
                        if (rm.localPath != null) { resolvedPath = rm.localPath; mmr.setDataSource(resolvedPath); }
                    }
                    byte[] art = mmr.getEmbeddedPicture();
                    if (art != null && art.length > 0) {
                        BitmapFactory.Options opts = new BitmapFactory.Options();
                        opts.inPreferredConfig = Bitmap.Config.RGB_565;
                        artBmp = BitmapFactory.decodeByteArray(art, 0, art.length, opts);
                    }
                    if (resolvedPath != null) {
                        int dot = resolvedPath.lastIndexOf('.');
                        if (dot > 0) {
                            File lrcF = new File(resolvedPath.substring(0, dot) + ".lrc");
                            if (lrcF.isFile() && lrcF.length() > 0 && lrcF.length() < 512 * 1024) {
                                try (java.io.FileInputStream fis = new java.io.FileInputStream(lrcF)) {
                                    byte[] lb = new byte[(int) lrcF.length()];
                                    int rn = fis.read(lb);
                                    if (rn > 0) autoLrc = new String(lb, 0, rn, "UTF-8");
                                } catch (Exception ignored2) { }
                            }
                        }
                    }
                } catch (Exception ignored) { } finally {
                    try { mmr.release(); } catch (Exception ignored) { }
                }
                final Bitmap finalBmp = artBmp;
                final String finalAutoLrc = autoLrc;
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        if (artGen != coverLoadGen || audioCoverView == null) {
                            if (finalBmp != null && !finalBmp.isRecycled()) finalBmp.recycle();
                            return;
                        }
                        if (currentCoverArt != null && !currentCoverArt.isRecycled()) {
                            currentCoverArt.recycle();
                        }
                        currentCoverArt = finalBmp;
                        if (finalBmp != null) {
                            audioCoverView.setPadding(0, 0, 0, 0);
                            audioCoverView.setImageBitmap(finalBmp);
                        }
                        if (!TextUtils.isEmpty(finalAutoLrc) && externalSubCues.isEmpty()) {
                            loadExternalSubtitles(finalAutoLrc, subtitleSyncMs);
                        }
                    }
                });
            }
        }, "mt-cover-art").start();
    }

    public void selectAudioTrack(int trackIndex) {
        selectedAudioTrack = trackIndex;
        if (hwPlayer != null && hwPrepared && trackIndex >= 0) {
            try { hwPlayer.selectTrack(trackIndex); } catch (Exception ignored) { }
        } else if (codecEngine != null && !TextUtils.isEmpty(currentSource)) {
            long resumeAt = getCurrentPositionSafe();
            releasePlayer();
            pendingResumeMs = resumeAt;
            startPlaybackAsync();
        }
        notifyTracksReady();
    }

    public void selectInternalSubTrack(int trackIndex) {
        selectedSubTrack = trackIndex;
        externalSubCues.clear();
        if (hwPlayer != null && hwPrepared) {
            try {
                if (trackIndex >= 0) hwPlayer.selectTrack(trackIndex);
                else subtitleView.setVisibility(GONE);
            } catch (Exception ignored) { }
        }
        notifyTracksReady();
    }

    public void loadExternalSubtitles(String textContent, long syncMs) {
        externalSubCues.clear();
        subtitleSyncMs = syncMs;
        if (!TextUtils.isEmpty(textContent)) {
            externalSubCues.addAll(parseSubtitleText(textContent));
        }
        renderSubtitleText();
    }

    public void setSubtitleSyncMs(long syncMs) {
        subtitleSyncMs = syncMs;
        renderSubtitleText();
    }

    public void setSubtitleSizeSp(float sp) {
        subtitleSizeSp = Math.max(8f, Math.min(26f, sp));
        if (subtitleView != null) {
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleSizeSp);
        }
    }

    public void loadExternalAudioTrack(String srcPath, String name, long syncMs) {
        externalAudioSource = srcPath == null ? "" : srcPath.trim();
        externalAudioName = TextUtils.isEmpty(name) ? "Custom Audio" : name;
        audioSyncMs = syncMs;
        stopExtAudioRunner();
        syncEmbeddedAudioMute();
        if (!TextUtils.isEmpty(externalAudioSource) && !audioOnly) {
            startExtAudioIfNeeded();
        }
        syncAllHudHighlights();
        if (interiorPanel != null && interiorPanel.getVisibility() == VISIBLE) renderInteriorPanelContent();
    }

    public void setAudioSyncMs(long syncMs) {
        audioSyncMs = syncMs;
        if (extAudioRunner != null) {
            extAudioRunner.syncNow(getCurrentPositionSafe() + audioSyncMs);
        }
    }

    private void toggleUserMute() {
        userMuted = !userMuted;
        syncEmbeddedAudioMute();
        syncAllHudHighlights();
        showGestureHud(userMuted ? "Muted" : "Sound On");
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() { if (gesturePill != null) gesturePill.setVisibility(GONE); }
        }, 550);
    }

    private void syncEmbeddedAudioMute() {
        boolean mute = userMuted || (!TextUtils.isEmpty(externalAudioSource) && !audioOnly);
        if (hwPlayer != null && hwPrepared) {
            try { hwPlayer.setVolume(mute ? 0f : 1f, mute ? 0f : 1f); } catch (Exception ignored) { }
        }
        if (codecEngine != null) {
            codecEngine.setMuted(mute);
        }
        if (extAudioRunner != null) {
            extAudioRunner.setMuted(userMuted);
        }
    }

    private void startExtAudioIfNeeded() {
        stopExtAudioRunner();
        if (TextUtils.isEmpty(externalAudioSource) || audioOnly) return;
        extAudioRunner = new ExternalAudioSyncRunner(externalAudioSource, loadGeneration);
        extAudioRunner.start(getCurrentPositionSafe() + audioSyncMs, !isPlayingSafe(), playSpeed);
    }

    private void stopExtAudioRunner() {
        if (extAudioRunner != null) {
            extAudioRunner.stopAndRelease();
            extAudioRunner = null;
        }
    }

    public void setPinned(boolean p) {
        pinned = p;
        syncBtnHighlight(btnPin, p);
    }

    public void setFloating(boolean f) {
        floating = f;
        syncBtnHighlight(btnFloat, f);
    }

    public void togglePlayPause() {
        if (hwPlayer != null && hwPrepared) {
            if (isPlayingSafe()) {
                hwPlayer.pause();
                if (extAudioRunner != null) extAudioRunner.setPaused(true);
                btnPlayPause.setIconKind("play");
                emitAction("state-changed", null);
            } else {
                hwPlayer.start();
                if (extAudioRunner != null) extAudioRunner.setPaused(false);
                btnPlayPause.setIconKind("pause");
                emitAction("state-changed", null);
            }
        } else if (codecEngine != null) {
            boolean nowPlaying = codecEngine.togglePause();
            if (extAudioRunner != null) extAudioRunner.setPaused(!nowPlaying);
            btnPlayPause.setIconKind(nowPlaying ? "pause" : "play");
            emitAction("state-changed", null);
        }
    }

    public void seekBy(long deltaMs) {
        long target = Math.max(0L, Math.min(durationMs > 0 ? durationMs : Long.MAX_VALUE, getCurrentPositionSafe() + deltaMs));
        seekTo(target);
    }

    public void seekTo(long posMs) {
        long p = Math.max(0L, posMs);
        if (hwPlayer != null && hwPrepared) {
            try { hwPlayer.seekTo((int) p); } catch (Exception ignored) { }
        } else if (codecEngine != null) {
            codecEngine.seekTo(p);
        }
        if (extAudioRunner != null) extAudioRunner.syncNow(p + audioSyncMs);
        updateProgressAndSubtitles();
        if (callback != null && !TextUtils.isEmpty(currentKey)) {
            callback.onProgress(currentKey, p, durationMs, isPlayingSafe());
        }
    }

    private void cycleSpeed() {
        float[] vals = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        int next = 0;
        for (int i = 0; i < vals.length; i++) {
            if (Math.abs(playSpeed - vals[i]) < 0.05f) { next = (i + 1) % vals.length; break; }
        }
        applySpeedInternal(vals[next], true);
    }

    public void setSpeed(float s) {
        applySpeedInternal(s, true);
    }

    private void applySpeedInternal(float s, boolean updateBtn) {
        playSpeed = Math.max(0.25f, Math.min(4.0f, s));
        if (updateBtn && btnSpeed != null) {
            btnSpeed.setText(formatSpeed(playSpeed));
            syncBtnHighlight(btnSpeed, Math.abs(playSpeed - 1.0f) > 0.05f);
        }
        if (hwPlayer != null && hwPrepared && Build.VERSION.SDK_INT >= 23) {
            try {
                boolean wasPlaying = isPlayingSafe();
                hwPlayer.setPlaybackParams(hwPlayer.getPlaybackParams().setSpeed(playSpeed));
                if (!wasPlaying && hwPlayer.isPlaying()) hwPlayer.pause();
            } catch (Exception e) {
                try {
                    float clampedHw = Math.max(0.5f, Math.min(2.0f, playSpeed));
                    boolean wasPlaying2 = isPlayingSafe();
                    hwPlayer.setPlaybackParams(hwPlayer.getPlaybackParams().setSpeed(clampedHw));
                    if (!wasPlaying2 && hwPlayer.isPlaying()) hwPlayer.pause();
                } catch (Exception ignored) { }
            }
        } else if (codecEngine != null) {
            codecEngine.setSpeed(playSpeed);
        }
        if (extAudioRunner != null) extAudioRunner.setSpeed(playSpeed);
    }

    private void adjustZoom(float delta) {
        userZoom = Math.max(0.5f, Math.min(3.0f, userZoom + delta));
        if (Math.abs(userZoom - 1.0f) < 0.06f) userZoom = 1.0f;
        if (audioOnly && audioStageBadge != null) {
            audioStageBadge.setScaleX(userZoom);
            audioStageBadge.setScaleY(userZoom);
        } else {
            applySurfaceAspect();
        }
        syncBtnHighlight(btnZoomOut, userZoom < 0.98f);
        syncBtnHighlight(btnZoomIn, userZoom > 1.02f);
    }

    public void captureSnapshotFromHeader() {
        captureVideoSnapshot();
    }

    private void captureVideoSnapshot() {
        final Bitmap snap;
        if (audioOnly) {
            View srcView = audioStageBadge != null ? audioStageBadge : this;
            int w = Math.max(120, srcView.getWidth()), h = Math.max(80, srcView.getHeight());
            snap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(snap);
            srcView.draw(cv);
        } else if (textureView != null && textureView.isAvailable()) {
            snap = textureView.getBitmap();
        } else {
            snap = null;
        }
        if (snap == null) {
            showGestureHud("Frame unavailable");
            return;
        }
        syncBtnHighlight(btnSnap, true);
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() { syncBtnHighlight(btnSnap, false); }
        }, 320);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    snap.compress(Bitmap.CompressFormat.PNG, 100, baos);
                    snap.recycle();
                    final String path = WebAttachmentStorage.saveBytes(activity, baos.toByteArray(), "mt-snap");
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            showGestureHud("Captured");
                            try {
                                JSONObject p = new JSONObject()
                                        .put("path", path)
                                        .put("name", "Snapshot_" + System.currentTimeMillis() + ".png")
                                        .put("mimeType", "image/png");
                                emitAction("snapshot", p);
                            } catch (Exception ignored) { }
                        }
                    });
                } catch (Exception ignored) { }
            }
        }).start();
    }

    private void applyLoopInternal() {
        if (hwPlayer != null && hwPrepared) {
            try { hwPlayer.setLooping(looping); } catch (Exception ignored) { }
        } else if (codecEngine != null) {
            codecEngine.setLooping(looping);
        }
    }

    private void rotateVideo90() {
        userRotationDeg = (userRotationDeg + 90) % 360;
        userZoom = 1.0f;
        syncAllHudHighlights();
        if (audioOnly) {
            if (audioStageBadge != null) {
                audioStageBadge.setScaleX(1f);
                audioStageBadge.setScaleY(1f);
                audioStageBadge.setRotation(userRotationDeg);
                audioStageBadge.invalidate();
            }
            return;
        }
        applySurfaceAspect();
        emitVideoSize();
    }

    private void emitVideoSize() {
        if (audioOnly || videoW <= 0 || videoH <= 0) return;
        boolean swapRawDims = (codecEngine != null && Build.VERSION.SDK_INT >= 21 && (containerRotationDeg % 180) != 0);
        int rawW = swapRawDims ? videoH : videoW;
        int rawH = swapRawDims ? videoW : videoH;
        boolean codecAutoRotates = (codecEngine != null && Build.VERSION.SDK_INT >= 21);
        int totRot = codecAutoRotates ? userRotationDeg : ((containerRotationDeg + userRotationDeg) % 360);
        int ew = (totRot % 180 != 0) ? rawH : rawW;
        int eh = (totRot % 180 != 0) ? rawW : rawH;
        try {
            emitAction("video-size", new JSONObject().put("videoW", ew).put("videoH", eh).put("rotation", totRot));
        } catch (Exception ignored) { }
    }

    private static boolean isCodecSoftwareOnly(MediaCodecInfo info) {
        if (info == null) return false;
        if (Build.VERSION.SDK_INT >= 29) return info.isSoftwareOnly();
        String n = info.getName().toLowerCase(Locale.ROOT);
        return n.startsWith("omx.google.") || n.startsWith("c2.android.") || n.contains(".sw.") || n.contains("ffmpeg");
    }

    private static String compactCodecShortName(String fullName, boolean sw) {
        if (TextUtils.isEmpty(fullName)) return sw ? "SW" : "HW";
        String tag = sw ? " [SW]" : " [HW]";
        String clean = fullName.replaceFirst("^(c2\\.android\\.|c2\\.|OMX\\.google\\.|OMX\\.)", "").replace(".decoder", "");
        if (clean.length() > 14) clean = clean.substring(0, 14);
        return clean + tag;
    }

    private void populateCodecsForMime(String mime, boolean isAudio) {
        if (TextUtils.isEmpty(mime) || Build.VERSION.SDK_INT < 21) return;
        List<CodecEntry> dest = isAudio ? deviceAudioCodecs : deviceVideoCodecs;
        dest.clear();
        try {
            MediaCodecList list = new MediaCodecList(MediaCodecList.ALL_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                if (Build.VERSION.SDK_INT >= 29 && info.isAlias()) continue;
                for (String t : info.getSupportedTypes()) {
                    if (t.equalsIgnoreCase(mime)) {
                        boolean sw = isCodecSoftwareOnly(info);
                        dest.add(new CodecEntry(info.getName(), compactCodecShortName(info.getName(), sw), sw));
                        break;
                    }
                }
            }
            Collections.sort(dest, new Comparator<CodecEntry>() {
                @Override public int compare(CodecEntry a, CodecEntry b) {
                    if (a.swOnly != b.swOnly) return a.swOnly ? 1 : -1;
                    return a.shortLabel.compareTo(b.shortLabel);
                }
            });
        } catch (Exception ignored) { }
    }

    private void probeRealCodecsForHwAsync(final ResolvedMedia rm) {
        final int gen = loadGeneration;
        new Thread(new Runnable() {
            @Override public void run() {
                MediaExtractor ex = new MediaExtractor();
                try {
                    if (rm.localPath != null) ex.setDataSource(rm.localPath);
                    else if (rm.contentUri != null) ex.setDataSource(activity, rm.contentUri, null);
                    else return;
                    String vMime = "", aMime = "";
                    for (int i = 0; i < ex.getTrackCount(); i++) {
                        MediaFormat fmt = ex.getTrackFormat(i);
                        String m = fmt.getString(MediaFormat.KEY_MIME);
                        if (m == null) continue;
                        if (m.startsWith("video/") && vMime.isEmpty()) vMime = m;
                        else if (m.startsWith("audio/") && aMime.isEmpty()) aMime = m;
                    }
                    ex.release();
                    if (gen != loadGeneration) return;
                    currentVideoMime = vMime;
                    currentAudioMime = aMime;
                    if (!vMime.isEmpty()) populateCodecsForMime(vMime, false);
                    if (!aMime.isEmpty()) populateCodecsForMime(aMime, true);
                    if (!TextUtils.isEmpty(activeInteriorKind)) {
                        mainHandler.post(new Runnable() {
                            @Override public void run() {
                                if (gen == loadGeneration && interiorPanel != null && interiorPanel.getVisibility() == VISIBLE) {
                                    renderInteriorPanelContent();
                                }
                            }
                        });
                    }
                } catch (Exception ignored) {
                    try { ex.release(); } catch (Exception ignored2) { }
                }
            }
        }, "mt-codec-probe").start();
    }

    private void cycleAspect() {
        aspectMode = (aspectMode + 1) % 3;
        String[] labels = {"Fit", "Crop", "Stretch"};
        btnAspect.setText(labels[aspectMode]);
        syncBtnHighlight(btnAspect, aspectMode != 0);
        applySurfaceAspect();
    }

    private void setLocked(boolean lock) {
        locked = lock;
        if (lock) {
            setHudVisible(false);
            if (leftGesturePill != null) leftGesturePill.setVisibility(GONE);
            if (rightGesturePill != null) rightGesturePill.setVisibility(GONE);
            if (gesturePill != null) gesturePill.setVisibility(GONE);
            unlockCornerBtn.setVisibility(VISIBLE);
        } else {
            unlockCornerBtn.setVisibility(GONE);
            setHudVisible(true);
        }
    }

    private void setHudVisible(boolean v) {
        hudVisible = v && !locked;
        topStrip.setVisibility(hudVisible ? VISIBLE : GONE);
        bottomStrip.setVisibility(hudVisible ? VISIBLE : GONE);
        if (!hudVisible) hideInteriorPanel();
        if (hudVisible) scheduleAutoHide();
        else mainHandler.removeCallbacks(hideHudTask);
    }

    private void buildInteriorDockUi() {
        interiorPanel = new LinearLayout(activity);
        interiorPanel.setOrientation(LinearLayout.VERTICAL);
        interiorPanel.setPadding(dp(5), dp(4), dp(5), dp(4));
        // Sleek balanced translucent Blue-Ice Frost panel
        interiorPanel.setBackground(pillBg(Color.argb(115, 10, 32, 62), Color.argb(145, 125, 211, 252), 11));
        interiorPanel.setClickable(true);
        interiorPanel.setVisibility(GONE);

        LinearLayout hdr = new LinearLayout(activity);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(2), 0, 0, dp(2));

        interiorTitleView = new TextView(activity);
        interiorTitleView.setTextColor(Color.rgb(224, 242, 254));
        interiorTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        interiorTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        interiorTitleView.setSingleLine(true);
        interiorTitleView.setEllipsize(TextUtils.TruncateAt.END);
        hdr.addView(interiorTitleView, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView closeX = new TextView(activity);
        closeX.setText("×");
        closeX.setTextColor(Color.WHITE);
        closeX.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        closeX.setTypeface(Typeface.DEFAULT_BOLD);
        closeX.setGravity(Gravity.CENTER);
        closeX.setPadding(dp(4), 0, dp(2), 0);
        closeX.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { hideInteriorPanel(); }
        });
        hdr.addView(closeX);
        interiorPanel.addView(hdr);

        interiorScroll = new MaxHeightScrollView(activity);
        interiorScroll.setVerticalScrollBarEnabled(false);
        interiorScroll.setOverScrollMode(OVER_SCROLL_NEVER);
        interiorBodyView = new LinearLayout(activity);
        interiorBodyView.setOrientation(LinearLayout.VERTICAL);
        interiorScroll.addView(interiorBodyView, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        interiorPanel.addView(interiorScroll, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams ipLp = new FrameLayout.LayoutParams(dp(184), LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        ipLp.leftMargin = dp(6);
        ipLp.topMargin = dp(38);
        ipLp.bottomMargin = dp(72);
        addView(interiorPanel, ipLp);
    }

    private void postRelayoutInteriorPanel() {
        mainHandler.removeCallbacks(relayoutInteriorTask);
        post(relayoutInteriorTask);
    }

    private void relayoutInteriorPanelNow(boolean forceRebuild) {
        if (interiorPanel == null || TextUtils.isEmpty(activeInteriorKind)) return;
        if (getWidth() <= 4 || getHeight() <= 4) return;
        int compactNow = (getHeight() < dp(250)) ? 1 : 0;
        updateInteriorPanelBounds();
        if (forceRebuild || lastInteriorCompact != compactNow || (interiorBodyView != null && interiorBodyView.getChildCount() == 0)) {
            renderInteriorPanelContent();
        }
        interiorPanel.animate().cancel();
        interiorPanel.setAlpha(1f);
        interiorPanel.setTranslationX(0f);
        interiorPanel.setTranslationY(0f);
        if (hudVisible && !locked && interiorPanel.getVisibility() != VISIBLE) {
            interiorPanel.setVisibility(VISIBLE);
        }
        if (interiorPanel.getVisibility() == VISIBLE) {
            interiorPanel.bringToFront();
            interiorPanel.requestLayout();
            if (interiorScroll != null) interiorScroll.requestLayout();
            interiorPanel.invalidate();
        }
    }

    private void updateInteriorPanelBounds() {
        if (interiorPanel == null) return;
        int w = getWidth(), h = getHeight();
        if (w <= 4 || h <= 4) return;
        int topH = (topStrip != null && topStrip.getHeight() > 0) ? (topStrip.getHeight() + dp(2)) : dp(34);
        int botH = (bottomStrip != null && bottomStrip.getHeight() > 0) ? (bottomStrip.getHeight() + dp(3)) : dp(60);
        if (topH + botH > h - dp(44)) {
            topH = Math.min(topH, Math.max(dp(4), Math.round(h * 0.22f)));
            botH = Math.min(botH, Math.max(dp(4), Math.round(h * 0.34f)));
        }
        boolean compactH = h < dp(250);
        int availH = Math.max(dp(38), h - topH - botH - dp(4));
        if (interiorScroll != null) {
            interiorScroll.setMaxHeightPx(Math.max(dp(30), availH - dp(22)));
        }
        FrameLayout.LayoutParams iLp = (FrameLayout.LayoutParams) interiorPanel.getLayoutParams();
        if (iLp != null) {
            int targetW = compactH ? Math.max(dp(140), w - dp(12)) : Math.min(dp(236), Math.max(dp(160), Math.round(w * 0.48f)));
            int targetGravity = compactH ? (Gravity.TOP | Gravity.CENTER_HORIZONTAL) : (Gravity.START | Gravity.CENTER_VERTICAL);
            int targetLeft = dp(6);
            int targetRight = compactH ? dp(6) : 0;
            boolean dirty = (iLp.width != targetW || iLp.gravity != targetGravity || iLp.leftMargin != targetLeft
                    || iLp.rightMargin != targetRight || iLp.topMargin != topH || iLp.bottomMargin != botH);
            if (dirty) {
                iLp.width = targetW;
                iLp.gravity = targetGravity;
                iLp.leftMargin = targetLeft;
                iLp.rightMargin = targetRight;
                iLp.topMargin = topH;
                iLp.bottomMargin = botH;
                interiorPanel.setLayoutParams(iLp);
            }
        }
    }

    private void hideInteriorPanel() {
        mainHandler.removeCallbacks(relayoutInteriorTask);
        activeInteriorKind = "";
        lastInteriorCompact = -1;
        if (interiorPanel != null && interiorPanel.getVisibility() == VISIBLE) {
            interiorPanel.animate().cancel();
            interiorPanel.setVisibility(GONE);
        }
        syncAllHudHighlights();
        scheduleAutoHide();
    }

    private void toggleInteriorPanel(String kind) {
        if (interiorPanel == null || interiorBodyView == null) return;
        if (kind.equals(activeInteriorKind) && interiorPanel.getVisibility() == VISIBLE) {
            hideInteriorPanel();
            return;
        }
        activeInteriorKind = kind;
        updateInteriorPanelBounds();
        renderInteriorPanelContent();
        syncAllHudHighlights();
        interiorPanel.animate().cancel();
        interiorPanel.setAlpha(0f);
        interiorPanel.setTranslationX(-dp(8));
        interiorPanel.setTranslationY(0f);
        interiorPanel.setVisibility(VISIBLE);
        interiorPanel.bringToFront();
        interiorPanel.animate().alpha(1f).translationX(0f).setDuration(130)
                .setInterpolator(new DecelerateInterpolator()).start();
        mainHandler.removeCallbacks(hideHudTask);
    }

    private void addInteriorHeading(String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextColor(Color.rgb(186, 230, 253));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.8f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(1);
        interiorBodyView.addView(tv, lp);
    }

    private TextView buildInteriorChip(String label, boolean active, final OnClickListener onTap) {
        TextView btn = new TextView(activity);
        btn.setText(label);
        btn.setTextColor(Color.WHITE);
        boolean tight = getHeight() < dp(240);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, tight ? 8.2f : 9.0f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        int vPad = tight ? dp(2) : dp(3);
        btn.setPadding(dp(7), vPad, dp(7), vPad);
        int accentFill = Color.argb(185, Color.red(themeAccentColor), Color.green(themeAccentColor), Color.blue(themeAccentColor));
        btn.setBackground(pillBg(
                active ? accentFill : Color.argb(96, 16, 42, 78),
                active ? Color.argb(230, 255, 255, 255) : Color.argb(95, 125, 211, 252),
                6));
        btn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                animateBtnTap(v);
                scheduleAutoHide();
                if (onTap != null) onTap.onClick(v);
            }
        });
        return btn;
    }

    private void addInteriorOption(String label, boolean active, final OnClickListener onTap) {
        TextView btn = buildInteriorChip(label, active, onTap);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(2);
        interiorBodyView.addView(btn, lp);
    }

    private void addInteriorChipRow(String[] labels, boolean[] actives, final OnClickListener[] handlers) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            TextView cb = buildInteriorChip(labels[i], actives != null && i < actives.length && actives[i],
                    handlers != null && i < handlers.length ? handlers[i] : null);
            cb.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) clp.leftMargin = dp(3);
            row.addView(cb, clp);
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(2);
        interiorBodyView.addView(row, rlp);
    }

    private void addInteriorStepBar(String[] labels, final OnClickListener[] handlers) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            TextView sb = buildInteriorChip(labels[i], false, handlers[i]);
            sb.setGravity(Gravity.CENTER);
            sb.setPadding(dp(2), dp(2), dp(2), dp(2));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) slp.leftMargin = dp(2);
            row.addView(sb, slp);
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(2);
        interiorBodyView.addView(row, rlp);
    }

    private interface InteriorSyncCallback {
        void onSyncMs(long nextMs);
    }

    private void addInteriorSyncControl(String titlePrefix, long initialMs, final long minMs, final long maxMs, final InteriorSyncCallback onChanged) {
        boolean compactInline = getHeight() < dp(250);
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(0, dp(1), 0, dp(1));

        TextView lbl = new TextView(activity);
        lbl.setText(titlePrefix);
        lbl.setTextColor(Color.rgb(186, 230, 253));
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.0f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        if (compactInline) {
            topRow.addView(lbl, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        } else {
            topRow.addView(lbl, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        }

        final int totalSteps = (int) ((maxMs - minMs) / 100L);
        final SeekBar slider = new SeekBar(activity);
        slider.setMax(totalSteps);
        long clamped = Math.max(minMs, Math.min(maxMs, initialMs));
        slider.setProgress((int) ((clamped - minMs) / 100L));

        if (compactInline) {
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            sbLp.leftMargin = dp(4);
            sbLp.rightMargin = dp(4);
            topRow.addView(slider, sbLp);
        }

        final EditText numInput = new EditText(activity);
        numInput.setText(String.format(Locale.US, "%+.1f", initialMs / 1000f));
        numInput.setHint("±s");
        numInput.setTextColor(Color.WHITE);
        numInput.setHintTextColor(Color.argb(140, 203, 213, 225));
        numInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
        numInput.setTypeface(Typeface.DEFAULT_BOLD);
        numInput.setSingleLine(true);
        numInput.setGravity(Gravity.CENTER);
        numInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        numInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        numInput.setPadding(dp(5), dp(1), dp(5), dp(1));
        numInput.setBackground(pillBg(Color.argb(155, 15, 34, 64), Color.argb(165, 125, 211, 252), 6));
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(dp(54), dp(22));
        topRow.addView(numInput, etLp);

        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        if (compactInline) trLp.bottomMargin = dp(2);
        interiorBodyView.addView(topRow, trLp);

        if (!compactInline) {
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            sbLp.bottomMargin = dp(2);
            interiorBodyView.addView(slider, sbLp);
        }

        final boolean[] syncingUi = {false};
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser || syncingUi[0]) return;
                long valMs = minMs + (progress * 100L);
                syncingUi[0] = true;
                numInput.setText(String.format(Locale.US, "%+.1f", valMs / 1000f));
                syncingUi[0] = false;
                if (onChanged != null) onChanged.onSyncMs(valMs);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { mainHandler.removeCallbacks(hideHudTask); }
            @Override public void onStopTrackingTouch(SeekBar sb) { scheduleAutoHide(); }
        });

        Runnable applyTypedSync = new Runnable() {
            @Override public void run() {
                if (syncingUi[0]) return;
                String raw = String.valueOf(numInput.getText()).trim().replace("s", "").replace("S", "").replace(',', '.');
                if (raw.isEmpty() || "+".equals(raw) || "-".equals(raw)) return;
                try {
                    double sec = Double.parseDouble(raw);
                    long valMs = Math.max(minMs, Math.min(maxMs, Math.round(sec * 1000.0)));
                    syncingUi[0] = true;
                    slider.setProgress((int) ((valMs - minMs) / 100L));
                    numInput.setText(String.format(Locale.US, "%+.1f", valMs / 1000f));
                    syncingUi[0] = false;
                    if (onChanged != null) onChanged.onSyncMs(valMs);
                } catch (Exception ignored) { }
            }
        };
        numInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    String raw = String.valueOf(numInput.getText()).trim().replace("s", "").replace("S", "").replace(',', '.');
                    try {
                        double sec = Double.parseDouble(raw);
                        long valMs = Math.max(minMs, Math.min(maxMs, Math.round(sec * 1000.0)));
                        syncingUi[0] = true;
                        slider.setProgress((int) ((valMs - minMs) / 100L));
                        numInput.setText(String.format(Locale.US, "%+.1f", valMs / 1000f));
                        syncingUi[0] = false;
                        if (onChanged != null) onChanged.onSyncMs(valMs);
                    } catch (Exception ignored) { }
                    scheduleAutoHide();
                    return true;
                }
                return false;
            }
        });
        numInput.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) {
                    String raw = String.valueOf(numInput.getText()).trim().replace("s", "").replace("S", "").replace(',', '.');
                    try {
                        double sec = Double.parseDouble(raw);
                        long valMs = Math.max(minMs, Math.min(maxMs, Math.round(sec * 1000.0)));
                        syncingUi[0] = true;
                        slider.setProgress((int) ((valMs - minMs) / 100L));
                        numInput.setText(String.format(Locale.US, "%+.1f", valMs / 1000f));
                        syncingUi[0] = false;
                        if (onChanged != null) onChanged.onSyncMs(valMs);
                    } catch (Exception ignored) { }
                }
            }
        });
    }

    private void renderInteriorPanelContent() {
        if (interiorBodyView == null || TextUtils.isEmpty(activeInteriorKind)) return;
        updateInteriorPanelBounds();
        interiorBodyView.removeAllViews();
        boolean compactH = getHeight() < dp(250);
        lastInteriorCompact = compactH ? 1 : 0;

        if ("info".equals(activeInteriorKind)) {
            interiorTitleView.setText("Media Properties");
            String[] aspectLabels = {"Fit", "Crop", "Stretch"};
            String resText = (audioOnly || videoW <= 0 || videoH <= 0) ? (audioOnly ? "Audio Only" : "Pending") : (videoW + "×" + videoH);
            String vCod = !TextUtils.isEmpty(activeVideoCodecName) ? compactCodecShortName(activeVideoCodecName, "SW".equals(decoderMode))
                    : (!TextUtils.isEmpty(currentVideoMime) ? currentVideoMime : decoderMode);
            String aCod = !TextUtils.isEmpty(activeAudioCodecName) ? compactCodecShortName(activeAudioCodecName, swAudioEnabled)
                    : (!TextUtils.isEmpty(currentAudioMime) ? currentAudioMime : (swAudioEnabled ? "SW Audio" : "HW Audio"));
            String durStr = durationMs > 0 ? formatMs(durationMs) : "Live/Unknown";
            String rotAsp = userRotationDeg + "° · " + aspectLabels[aspectMode];
            String tracksStr = audioTracksJson.length() + " Aud · " + internalSubTracksJson.length() + " Sub";
            String srcShow = TextUtils.isEmpty(currentSource) ? "-" : currentSource;
            if (srcShow.length() > 42) srcShow = "…" + srcShow.substring(srcShow.length() - 40);
            final String fullReport = "Title: " + currentTitle + "\nType: " + (audioOnly ? "Audio" : "Video")
                    + "\nDecoder: " + decoderMode + (swAudioEnabled ? " + SW Audio" : "")
                    + "\nResolution: " + resText + "\nRotation/Aspect: " + rotAsp
                    + "\nVideo Codec: " + vCod + "\nAudio Codec: " + aCod
                    + "\nDuration: " + durStr + "\nTracks: " + tracksStr
                    + "\nSource: " + currentSource;

            if (compactH) {
                addInteriorChipRow(
                        new String[]{"Title: " + currentTitle, "Dur: " + durStr + " · " + decoderMode},
                        new boolean[]{true, false}, null);
                addInteriorChipRow(
                        new String[]{"Res: " + resText + " (" + rotAsp + ")", "Tracks: " + tracksStr},
                        new boolean[]{false, false}, null);
                addInteriorChipRow(
                        new String[]{"V: " + vCod + " | A: " + aCod, "Copy Properties"},
                        new boolean[]{false, true},
                        new OnClickListener[]{null, new OnClickListener() {
                            @Override public void onClick(View v) {
                                try {
                                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Media Properties", fullReport));
                                } catch (Exception ignored) { }
                                showGestureHud("Properties Copied");
                            }
                        }});
            } else {
                addInteriorOption("Title: " + currentTitle, true, null);
                addInteriorOption("Mode: " + (audioOnly ? "Audio" : "Video") + " · " + decoderMode + " · " + durStr, false, null);
                addInteriorOption("Resolution: " + resText + " (" + rotAsp + ")", false, null);
                if (!audioOnly) addInteriorOption("Video Codec: " + vCod, false, null);
                addInteriorOption("Audio Codec: " + aCod, false, null);
                addInteriorOption("Tracks: " + tracksStr, false, null);
                addInteriorOption("Source: " + srcShow, false, null);
                addInteriorOption("Copy Info & Path", true, new OnClickListener() {
                    @Override public void onClick(View v) {
                        try {
                            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Media Properties", fullReport));
                        } catch (Exception ignored) { }
                        showGestureHud("Properties Copied");
                    }
                });
            }
        } else if ("speed".equals(activeInteriorKind)) {
            interiorTitleView.setText("Playback Speed (0.25x – 4.0x)");
            float[] spVals = {0.25f, 0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f};
            String[] spLbls = {"0.25x (4x Slow)", "0.5x", "0.75x", "1.0x", "1.5x", "2.0x", "3.0x", "4.0x (4x Fast)"};
            for (int r = 0; r < 2; r++) {
                String[] rowL = new String[4];
                boolean[] rowA = new boolean[4];
                OnClickListener[] rowC = new OnClickListener[4];
                for (int c = 0; c < 4; c++) {
                    int idx = (r * 4) + c;
                    final float sv = spVals[idx];
                    rowL[c] = compactH ? (formatSpeed(sv)) : spLbls[idx];
                    rowA[c] = Math.abs(playSpeed - sv) < 0.03f;
                    rowC[c] = new OnClickListener() {
                        @Override public void onClick(View v) {
                            applySpeedInternal(sv, true);
                            emitAction("speed-changed", null);
                            renderInteriorPanelContent();
                        }
                    };
                }
                addInteriorChipRow(rowL, rowA, rowC);
            }
            LinearLayout custRow = new LinearLayout(activity);
            custRow.setOrientation(LinearLayout.HORIZONTAL);
            custRow.setGravity(Gravity.CENTER_VERTICAL);
            custRow.setPadding(0, dp(3), 0, dp(1));
            final EditText spInput = new EditText(activity);
            spInput.setText(String.format(Locale.US, "%.2f", playSpeed));
            spInput.setHint("0.25 - 4.0");
            spInput.setTextColor(Color.WHITE);
            spInput.setHintTextColor(Color.argb(140, 203, 213, 225));
            spInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
            spInput.setTypeface(Typeface.DEFAULT_BOLD);
            spInput.setSingleLine(true);
            spInput.setGravity(Gravity.CENTER);
            spInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            spInput.setPadding(dp(6), dp(2), dp(6), dp(2));
            spInput.setBackground(pillBg(Color.argb(155, 15, 34, 64), Color.argb(165, 125, 211, 252), 6));
            custRow.addView(spInput, new LinearLayout.LayoutParams(0, dp(24), 1f));
            TextView applySp = buildInteriorChip("Set Speed", true, new OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        float parsed = Float.parseFloat(String.valueOf(spInput.getText()).trim().replace("x", "").replace("X", ""));
                        applySpeedInternal(Math.max(0.25f, Math.min(4.0f, parsed)), true);
                        emitAction("speed-changed", null);
                        renderInteriorPanelContent();
                        showGestureHud("Speed " + formatSpeed(playSpeed));
                    } catch (Exception ignored) { }
                }
            });
            LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(24));
            abLp.leftMargin = dp(4);
            custRow.addView(applySp, abLp);
            interiorBodyView.addView(custRow, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        } else if ("decoder".equals(activeInteriorKind)) {
            interiorTitleView.setText("Video Decoders");

            final String[] vModes = {"HW", "HW+", "SW"};
            final String[] vLabels = {"HW Decoder", "HW+ Decoder", "SW Decoder"};
            if (compactH) {
                boolean[] actFlags = {"HW".equals(decoderMode), "HW+".equals(decoderMode), "SW".equals(decoderMode)};
                OnClickListener[] clicks = new OnClickListener[3];
                for (int i = 0; i < 3; i++) {
                    final String m = vModes[i];
                    clicks[i] = new OnClickListener() {
                        @Override public void onClick(View v) {
                            selectedVideoCodecName = "";
                            setDecoderMode(m, false);
                            renderInteriorPanelContent();
                            try { emitAction("decoder-sync", new JSONObject().put("mode", m)); } catch (Exception ignored) { }
                        }
                    };
                }
                addInteriorChipRow(vLabels, actFlags, clicks);
            } else {
                for (int i = 0; i < vModes.length; i++) {
                    final String m = vModes[i];
                    addInteriorOption(vLabels[i], m.equals(decoderMode), new OnClickListener() {
                        @Override public void onClick(View v) {
                            selectedVideoCodecName = "";
                            setDecoderMode(m, false);
                            renderInteriorPanelContent();
                            try { emitAction("decoder-sync", new JSONObject().put("mode", m)); } catch (Exception ignored) { }
                        }
                    });
                }
            }
        } else if ("audio".equals(activeInteriorKind)) {
            interiorTitleView.setText("Audio Track");
            OnClickListener swTap = new OnClickListener() {
                @Override public void onClick(View v) {
                    setSwAudio(!swAudioEnabled);
                    try { emitAction("sw-audio-sync", new JSONObject().put("enabled", swAudioEnabled)); } catch (Exception ignored) { }
                    renderInteriorPanelContent();
                }
            };
            OnClickListener customTap = new OnClickListener() {
                @Override public void onClick(View v) {
                    hideInteriorPanel();
                    emitAction("pick-custom-audio", null);
                }
            };
            if (compactH && !audioOnly) {
                if (!TextUtils.isEmpty(externalAudioSource)) {
                    addInteriorChipRow(
                            new String[]{(swAudioEnabled ? "\u2611 " : "\u2610 ") + "SW Audio", "+ Custom", "Disable Ext"},
                            new boolean[]{swAudioEnabled, true, false},
                            new OnClickListener[]{swTap, customTap, new OnClickListener() {
                                @Override public void onClick(View v) { loadExternalAudioTrack("", "", 0L); }
                            }});
                } else {
                    addInteriorChipRow(
                            new String[]{(swAudioEnabled ? "\u2611 " : "\u2610 ") + "SW Audio Decoder", "+ Custom Audio Track"},
                            new boolean[]{swAudioEnabled, false},
                            new OnClickListener[]{swTap, customTap});
                }
                addInteriorSyncControl("Sync:", audioSyncMs, -10000L, 10000L, new InteriorSyncCallback() {
                    @Override public void onSyncMs(long nextMs) { setAudioSyncMs(nextMs); }
                });
            } else {
                addInteriorOption((swAudioEnabled ? "\u2611 " : "\u2610 ") + "SW Audio Decoder", swAudioEnabled, swTap);
                if (!audioOnly) {
                    addInteriorOption("+ Custom Audio Track", !TextUtils.isEmpty(externalAudioSource), customTap);
                    if (!TextUtils.isEmpty(externalAudioSource)) {
                        addInteriorOption("Disable Custom (" + externalAudioName + ")", false, new OnClickListener() {
                            @Override public void onClick(View v) {
                                loadExternalAudioTrack("", "", 0L);
                            }
                        });
                    }
                    addInteriorSyncControl("Sync (s):", audioSyncMs, -10000L, 10000L, new InteriorSyncCallback() {
                        @Override public void onSyncMs(long nextMs) {
                            setAudioSyncMs(nextMs);
                        }
                    });
                }
            }
            if (!compactH) addInteriorHeading("Tracks");
            if (audioTracksJson.length() == 0) {
                addInteriorOption("Default Audio Track", TextUtils.isEmpty(externalAudioSource), null);
            } else if (compactH) {
                int maxT = Math.min(3, audioTracksJson.length());
                String[] tLabs = new String[maxT];
                boolean[] tActs = new boolean[maxT];
                OnClickListener[] tClicks = new OnClickListener[maxT];
                for (int i = 0; i < maxT; i++) {
                    JSONObject tr = audioTracksJson.optJSONObject(i);
                    final int idx = tr != null ? tr.optInt("index", i) : i;
                    tLabs[i] = tr != null ? tr.optString("label", "Track " + (i + 1)) : ("Track " + (i + 1));
                    tActs[i] = TextUtils.isEmpty(externalAudioSource) && (idx == selectedAudioTrack || (selectedAudioTrack < 0 && i == 0));
                    tClicks[i] = new OnClickListener() {
                        @Override public void onClick(View v) {
                            if (!TextUtils.isEmpty(externalAudioSource)) loadExternalAudioTrack("", "", 0L);
                            selectAudioTrack(idx);
                            renderInteriorPanelContent();
                        }
                    };
                }
                addInteriorChipRow(tLabs, tActs, tClicks);
            } else {
                int maxT = Math.min(6, audioTracksJson.length());
                for (int i = 0; i < maxT; i++) {
                    JSONObject tr = audioTracksJson.optJSONObject(i);
                    if (tr == null) continue;
                    final int idx = tr.optInt("index", i);
                    boolean on = TextUtils.isEmpty(externalAudioSource) && (idx == selectedAudioTrack || (selectedAudioTrack < 0 && i == 0));
                    addInteriorOption(tr.optString("label", "Track " + (i + 1)), on, new OnClickListener() {
                        @Override public void onClick(View v) {
                            if (!TextUtils.isEmpty(externalAudioSource)) loadExternalAudioTrack("", "", 0L);
                            selectAudioTrack(idx);
                            renderInteriorPanelContent();
                        }
                    });
                }
            }
        } else if ("subtitle".equals(activeInteriorKind)) {
            interiorTitleView.setText(audioOnly ? "Lyrics / Subtitles" : "Subtitles");
            OnClickListener importTap = new OnClickListener() {
                @Override public void onClick(View v) {
                    hideInteriorPanel();
                    emitAction("pick-subtitle", null);
                }
            };
            if (compactH) {
                addInteriorChipRow(
                        new String[]{audioOnly ? "+ Lyrics" : "+ Import Sub", "Off", "A-", Math.round(subtitleSizeSp) + "sp", "A+"},
                        new boolean[]{!externalSubCues.isEmpty(), selectedSubTrack < 0 && externalSubCues.isEmpty(), false, false, false},
                        new OnClickListener[]{
                                importTap,
                                new OnClickListener() { @Override public void onClick(View v) { selectInternalSubTrack(-1); renderInteriorPanelContent(); } },
                                new OnClickListener() { @Override public void onClick(View v) { setSubtitleSizeSp(subtitleSizeSp - 2f); renderInteriorPanelContent(); } },
                                new OnClickListener() { @Override public void onClick(View v) { setSubtitleSizeSp(14f); renderInteriorPanelContent(); } },
                                new OnClickListener() { @Override public void onClick(View v) { setSubtitleSizeSp(subtitleSizeSp + 2f); renderInteriorPanelContent(); } }
                        });
                addInteriorSyncControl("Sync:", subtitleSyncMs, -10000L, 10000L, new InteriorSyncCallback() {
                    @Override public void onSyncMs(long nextMs) { setSubtitleSyncMs(nextMs); }
                });
                if (internalSubTracksJson.length() > 0) {
                    int maxS = Math.min(3, internalSubTracksJson.length());
                    String[] sLabs = new String[maxS];
                    boolean[] sActs = new boolean[maxS];
                    OnClickListener[] sClicks = new OnClickListener[maxS];
                    for (int i = 0; i < maxS; i++) {
                        JSONObject st = internalSubTracksJson.optJSONObject(i);
                        final int idx = st != null ? st.optInt("index", i) : i;
                        sLabs[i] = st != null ? st.optString("label", "Sub " + (i + 1)) : ("Sub " + (i + 1));
                        sActs[i] = (idx == selectedSubTrack && externalSubCues.isEmpty());
                        sClicks[i] = new OnClickListener() {
                            @Override public void onClick(View v) { selectInternalSubTrack(idx); renderInteriorPanelContent(); }
                        };
                    }
                    addInteriorChipRow(sLabs, sActs, sClicks);
                }
            } else {
                addInteriorOption(audioOnly ? "+ Import Lyrics (.lrc/.srt)" : "+ Import Subtitles (.srt/.lrc)", !externalSubCues.isEmpty(), importTap);
                addInteriorHeading("Size " + Math.round(subtitleSizeSp) + "sp");
                addInteriorStepBar(
                        new String[]{"A-", "14sp", "A+"},
                        new OnClickListener[]{
                                new OnClickListener() { @Override public void onClick(View v) { setSubtitleSizeSp(subtitleSizeSp - 2f); renderInteriorPanelContent(); } },
                                new OnClickListener() { @Override public void onClick(View v) { setSubtitleSizeSp(14f); renderInteriorPanelContent(); } },
                                new OnClickListener() { @Override public void onClick(View v) { setSubtitleSizeSp(subtitleSizeSp + 2f); renderInteriorPanelContent(); } }
                        }
                );
                addInteriorSyncControl("Sync (s):", subtitleSyncMs, -10000L, 10000L, new InteriorSyncCallback() {
                    @Override public void onSyncMs(long nextMs) {
                        setSubtitleSyncMs(nextMs);
                    }
                });
                addInteriorOption("Off", selectedSubTrack < 0 && externalSubCues.isEmpty(), new OnClickListener() {
                    @Override public void onClick(View v) {
                        selectInternalSubTrack(-1);
                        renderInteriorPanelContent();
                    }
                });
                int maxS = Math.min(6, internalSubTracksJson.length());
                for (int i = 0; i < maxS; i++) {
                    JSONObject st = internalSubTracksJson.optJSONObject(i);
                    if (st == null) continue;
                    final int idx = st.optInt("index", i);
                    addInteriorOption(st.optString("label", "Sub " + (i + 1)), idx == selectedSubTrack && externalSubCues.isEmpty(), new OnClickListener() {
                        @Override public void onClick(View v) {
                            selectInternalSubTrack(idx);
                            renderInteriorPanelContent();
                        }
                    });
                }
            }
        }
    }

    private void scheduleAutoHide() {
        mainHandler.removeCallbacks(hideHudTask);
        if (interiorPanel != null && interiorPanel.getVisibility() == VISIBLE) return;
        if (isPlayingSafe() && !userSeeking && !locked) {
            mainHandler.postDelayed(hideHudTask, 3200);
        }
    }

    private final class VerticalLevelBar extends View {
        private int pct = 50;
        private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        VerticalLevelBar(Context ctx) { super(ctx); }

        void setPercent(int v) {
            pct = Math.max(0, Math.min(100, v));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            pBg.setColor(Color.argb(90, 148, 163, 184));
            rf.set(0f, 0f, w, h);
            c.drawRoundRect(rf, w * 0.5f, w * 0.5f, pBg);
            float fillH = h * (pct / 100f);
            pFg.setColor(Color.argb(245, Color.red(themeAccentColor), Color.green(themeAccentColor), Color.blue(themeAccentColor)));
            rf.set(0f, Math.max(0f, h - fillH), w, h);
            c.drawRoundRect(rf, w * 0.5f, w * 0.5f, pFg);
        }
    }

    private void showLeftVerticalHud(String msg, int pct) {
        if (leftGesturePill == null || leftGestureTextView == null || leftGestureBar == null) return;
        leftGestureTextView.setText(msg);
        leftGestureBar.setPercent(pct);
        leftGesturePill.animate().cancel();
        leftGesturePill.setAlpha(1f);
        if (leftGesturePill.getVisibility() != VISIBLE) leftGesturePill.setVisibility(VISIBLE);
        if (rightGesturePill != null) rightGesturePill.setVisibility(GONE);
        if (gesturePill != null) gesturePill.setVisibility(GONE);
    }

    private void showRightVerticalHud(String msg, int pct) {
        if (rightGesturePill == null || rightGestureTextView == null || rightGestureBar == null) return;
        rightGestureTextView.setText(msg);
        rightGestureBar.setPercent(pct);
        rightGesturePill.animate().cancel();
        rightGesturePill.setAlpha(1f);
        if (rightGesturePill.getVisibility() != VISIBLE) rightGesturePill.setVisibility(VISIBLE);
        if (leftGesturePill != null) leftGesturePill.setVisibility(GONE);
        if (gesturePill != null) gesturePill.setVisibility(GONE);
    }

    private void hideGestureBarsImmediately() {
        View[] arr = {leftGesturePill, rightGesturePill, gesturePill};
        for (final View v : arr) {
            if (v != null && v.getVisibility() == VISIBLE) {
                v.animate().alpha(0f).setDuration(75).withEndAction(new Runnable() {
                    @Override public void run() {
                        v.setVisibility(GONE);
                        v.setAlpha(1f);
                    }
                }).start();
            }
        }
    }

    private void showGestureHud(String msg) {
        showGestureHud(msg, -1, 100);
    }

    private void showGestureHud(String msg, int progressVal, int progressMax) {
        if (gestureTextView == null || gesturePill == null) return;
        gestureTextView.setText(msg);
        if (gestureMeterBar != null) {
            if (progressVal >= 0 && progressMax > 0) {
                gestureMeterBar.setMax(progressMax);
                gestureMeterBar.setProgress(Math.max(0, Math.min(progressMax, progressVal)));
                gestureMeterBar.setVisibility(VISIBLE);
            } else {
                gestureMeterBar.setVisibility(GONE);
            }
        }
        if (gesturePill.getVisibility() != VISIBLE) {
            gesturePill.setAlpha(0f);
            gesturePill.setScaleX(0.9f);
            gesturePill.setScaleY(0.9f);
            gesturePill.setVisibility(VISIBLE);
            gesturePill.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(130)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            gesturePill.setAlpha(1f);
            gesturePill.setScaleX(1f);
            gesturePill.setScaleY(1f);
        }
    }

    private void emitAction(String action, JSONObject extra) {
        if (callback == null) return;
        try {
            JSONObject obj = extra != null ? extra : new JSONObject();
            obj.put("mediaKey", currentKey);
            obj.put("pinned", pinned);
            obj.put("floating", floating);
            obj.put("decoder", decoderMode);
            obj.put("playing", isPlayingSafe());
            obj.put("speed", playSpeed);
            obj.put("positionMs", getCurrentPositionSafe());
            obj.put("durationMs", durationMs);
            callback.onAction(action, obj);
        } catch (Exception ignored) { }
    }

    private long getCurrentPositionSafe() {
        try {
            if (hwPlayer != null && hwPrepared) return Math.max(0L, hwPlayer.getCurrentPosition());
            if (codecEngine != null) return Math.max(0L, codecEngine.getCurrentPositionMs());
        } catch (Exception ignored) { }
        return pendingResumeMs;
    }

    private boolean isPlayingSafe() {
        try {
            if (hwPlayer != null && hwPrepared) return hwPlayer.isPlaying();
            if (codecEngine != null) return codecEngine.isPlaying();
        } catch (Exception ignored) { }
        return false;
    }

    private void updateProgressAndSubtitles() {
        long pos = getCurrentPositionSafe();
        if (!userSeeking && timeText != null && seekBar != null) {
            timeText.setText(formatMs(pos) + " / " + formatMs(durationMs));
            if (durationMs > 0) seekBar.setProgress((int) Math.min(1000L, (pos * 1000L) / durationMs));
        }
        renderSubtitleText();
        if (callback != null && !TextUtils.isEmpty(currentKey) && isPlayingSafe()) {
            callback.onProgress(currentKey, pos, durationMs, true);
        }
    }

    private void renderSubtitleText() {
        if (subtitleView == null) return;
        if (!externalSubCues.isEmpty()) {
            long t = getCurrentPositionSafe() + subtitleSyncMs;
            String found = "";
            for (int i = 0; i < externalSubCues.size(); i++) {
                SubCue c = externalSubCues.get(i);
                if (t >= c.startMs && t <= c.endMs) {
                    found = c.text;
                    break;
                }
            }
            if (!found.isEmpty()) {
                subtitleView.setText(found);
                subtitleView.setVisibility(VISIBLE);
                return;
            }
            subtitleView.setVisibility(GONE);
            return;
        }
        if (!internalTimedText.isEmpty()) {
            subtitleView.setText(internalTimedText);
            subtitleView.setVisibility(VISIBLE);
        } else {
            subtitleView.setVisibility(GONE);
        }
    }

    private void applySurfaceAspect() {
        if (textureView == null) return;
        if (audioOnly) {
            if (audioStageBadge != null) {
                int vw = getWidth(), vh = getHeight();
                if (vw > dp(60) && vh > dp(40)) {
                    int targetPadH = Math.max(dp(12), Math.min(dp(36), Math.round(vw * 0.06f)));
                    int targetPadV = Math.max(dp(8), Math.min(dp(48), Math.round(vh * 0.14f)));
                    audioStageBadge.setPadding(targetPadH, targetPadV, targetPadH + dp(2), targetPadV);
                    FrameLayout.LayoutParams aLp = (FrameLayout.LayoutParams) audioStageBadge.getLayoutParams();
                    if (aLp != null) {
                        int desiredW = Math.max(dp(140), vw - dp(12));
                        int desiredH = (vh > dp(160)) ? Math.max(dp(96), vh - dp(12)) : LayoutParams.WRAP_CONTENT;
                        if (aLp.width != desiredW || aLp.height != desiredH) {
                            aLp.width = desiredW;
                            aLp.height = desiredH;
                            audioStageBadge.setLayoutParams(aLp);
                        }
                    }
                }
            }
            return;
        }
        int vw = textureView.getWidth() > 4 ? textureView.getWidth() : getWidth();
        int vh = textureView.getHeight() > 4 ? textureView.getHeight() : getHeight();
        if (vw <= 4 || vh <= 4) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) textureView.getLayoutParams();
        if (lp == null || lp.width != LayoutParams.MATCH_PARENT || lp.height != LayoutParams.MATCH_PARENT) {
            textureView.setLayoutParams(new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
        }
        textureView.setScaleX(1f);
        textureView.setScaleY(1f);
        Matrix m = new Matrix();
        boolean codecAutoRotates = (codecEngine != null && Build.VERSION.SDK_INT >= 21);
        int appliedRot = codecAutoRotates ? userRotationDeg : (((codecEngine != null ? containerRotationDeg : 0) + userRotationDeg) % 360);
        boolean swapRawDims = (codecEngine != null && Build.VERSION.SDK_INT >= 21 && (containerRotationDeg % 180) != 0);
        boolean swapAxes = (appliedRot % 180) != 0;
        if (videoW > 0 && videoH > 0) {
            float rawW = swapRawDims ? (float) videoH : (float) videoW;
            float rawH = swapRawDims ? (float) videoW : (float) videoH;
            float effW = swapAxes ? rawH : rawW;
            float effH = swapAxes ? rawW : rawH;
            float effRatio = effW / Math.max(1f, effH);
            float sRatio = (float) vw / Math.max(1f, (float) vh);
            float fitW = (effRatio > sRatio) ? vw : (vh * effRatio);
            float fitH = (effRatio > sRatio) ? (vw / effRatio) : vh;
            float dispW = fitW, dispH = fitH;
            if (aspectMode == 0) { // Fit: preserve full frame horizontally while stretching height seamlessly when dragged down
                if (!swapAxes && vh > fitH) {
                    dispW = fitW;
                    dispH = vh;
                }
            } else if (aspectMode == 1) { // Crop: fill container edges smoothly with ZERO excess horizontal zoom past 1.0x
                dispW = (swapAxes && effRatio < 1f) ? fitW : Math.max(fitW, vw);
                dispH = (swapAxes && effRatio >= 1f) ? fitH : Math.max(fitH, vh);
            } else if (aspectMode == 2) { // True Stretch: fill 100% vw x vh edge-to-edge regardless of drag height or rotation
                dispW = vw;
                dispH = vh;
            }
            float preX = swapAxes ? ((dispH * userZoom) / vw) : ((dispW * userZoom) / vw);
            float preY = swapAxes ? ((dispW * userZoom) / vh) : ((dispH * userZoom) / vh);
            m.setScale(preX, preY, vw * 0.5f, vh * 0.5f);
        } else {
            float preX = swapAxes ? (((float) Math.min(vw, vh) * userZoom) / vw) : userZoom;
            float preY = swapAxes ? (((float) Math.min(vw, vh) * userZoom) / vh) : userZoom;
            m.setScale(preX, preY, vw * 0.5f, vh * 0.5f);
        }
        if (appliedRot != 0) m.postRotate(appliedRot, vw * 0.5f, vh * 0.5f);
        textureView.setTransform(m);
        textureView.invalidate();
        if (Build.VERSION.SDK_INT >= 16) textureView.postInvalidateOnAnimation();
    }

    public void releasePlayer() {
        mainHandler.removeCallbacks(progressTask);
        mainHandler.removeCallbacks(hideHudTask);
        mainHandler.removeCallbacks(longPressBoostTask);
        hwPrepared = false;
        if (hwPlayer != null) {
            try { hwPlayer.setSurface(null); } catch (Exception ignored) { }
            try { hwPlayer.stop(); } catch (Exception ignored) { }
            try { hwPlayer.reset(); } catch (Exception ignored) { }
            try { hwPlayer.release(); } catch (Exception ignored) { }
            hwPlayer = null;
        }
        if (codecEngine != null) {
            codecEngine.stopAndRelease();
            codecEngine = null;
        }
        stopExtAudioRunner();
        syncWindowBrightness();
    }

    public long getDurationMs() { return durationMs; }
    public long getCurrentPositionMsPublic() { return getCurrentPositionSafe(); }
    public boolean isMediaPlaying() { return isPlayingSafe(); }

    public void destroyCompletely() {
        releasePlayer();
        if (tempSeekFile != null) {
            try { tempSeekFile.delete(); } catch (Exception ignored) { }
            tempSeekFile = null;
        }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
        activeSurfaceTexture = surface;
        if (renderSurface != null) {
            try { renderSurface.release(); } catch (Exception ignored) { }
        }
        renderSurface = new Surface(surface);
        if (hwPlayer != null && !audioOnly) {
            try { hwPlayer.setSurface(renderSurface); } catch (Exception ignored) { }
        }
        if (codecEngine != null && !audioOnly) {
            codecEngine.attachSurface(renderSurface);
        }
        applySurfaceAspect();
        maybeLaunchAwaitingSurface();
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
        activeSurfaceTexture = surface;
        applySurfaceAspect();
        maybeLaunchAwaitingSurface();
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        if (surface == activeSurfaceTexture) {
            if (hwPlayer != null) {
                try { hwPlayer.setSurface(null); } catch (Exception ignored) { }
            }
            if (renderSurface != null) {
                try { renderSurface.release(); } catch (Exception ignored) { }
                renderSurface = null;
            }
            activeSurfaceTexture = null;
        }
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) { }

    private static String formatSpeed(float s) {
        if (Math.abs(s - Math.round(s)) < 0.04f) return Math.round(s) + ".0x";
        return String.format(Locale.US, "%.2fx", s).replaceAll("0+$", "").replaceAll("\\.$", ".0") + "x";
    }

    private static String formatMs(long ms) {
        long s = Math.max(0L, ms / 1000L);
        long h = s / 3600L;
        long m = (s % 3600L) / 60L;
        long sec = s % 60L;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    public static List<SubCue> parseSubtitleText(String raw) {
        List<SubCue> out = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) return out;
        String norm = raw.replace("\r\n", "\n").replace('\r', '\n');
        Pattern timePat = Pattern.compile("(?:(\\d+):)?(\\d{2}):(\\d{2})[.,](\\d{1,3})\\s*-->\\s*(?:(\\d+):)?(\\d{2}):(\\d{2})[.,](\\d{1,3})");
        String[] blocks = norm.split("\n{2,}");
        for (String block : blocks) {
            String[] lines = block.trim().split("\n");
            int timeIdx = -1;
            Matcher m = null;
            for (int i = 0; i < Math.min(3, lines.length); i++) {
                Matcher cand = timePat.matcher(lines[i]);
                if (cand.find()) { m = cand; timeIdx = i; break; }
            }
            if (m != null && timeIdx >= 0) {
                long sMs = parseTs(m.group(1), m.group(2), m.group(3), m.group(4));
                long eMs = parseTs(m.group(5), m.group(6), m.group(7), m.group(8));
                StringBuilder txt = new StringBuilder();
                for (int i = timeIdx + 1; i < lines.length; i++) {
                    String line = lines[i].replaceAll("<[^>]+>", "").trim();
                    if (!line.isEmpty()) {
                        if (txt.length() > 0) txt.append('\n');
                        txt.append(line);
                    }
                }
                if (txt.length() > 0 && eMs >= sMs) out.add(new SubCue(sMs, eMs, txt.toString()));
            }
        }
        // Basic ASS / SSA Dialogue lines support
        if (out.isEmpty()) {
            Pattern assPat = Pattern.compile("Dialogue:[^,]*,(\\d+):(\\d{2}):(\\d{2})\\.(\\d{2}),(\\d+):(\\d{2}):(\\d{2})\\.(\\d{2}),(?:[^,]*,){6}(.*)");
            for (String line : norm.split("\n")) {
                Matcher m = assPat.matcher(line.trim());
                if (m.find()) {
                    long sMs = parseTs(m.group(1), m.group(2), m.group(3), m.group(4) + "0");
                    long eMs = parseTs(m.group(5), m.group(6), m.group(7), m.group(8) + "0");
                    String txt = m.group(9).replace("\\N", "\n").replaceAll("\\{[^}]*\\}", "").trim();
                    if (!txt.isEmpty()) out.add(new SubCue(sMs, eMs, txt));
                }
            }
        }
        // LRC timestamped lyrics ([mm:ss.xx] or [mm:ss.xxx] or [mm:ss]) + [offset:ms] support
        if (out.isEmpty()) {
            long lrcOffset = 0L;
            Pattern offPat = Pattern.compile("\\[offset:([+-]?\\d+)\\]", Pattern.CASE_INSENSITIVE);
            Matcher om = offPat.matcher(norm);
            if (om.find()) {
                try { lrcOffset = Long.parseLong(om.group(1)); } catch (Exception ignored) { }
            }
            Pattern lrcTimePat = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
            List<SubCue> lrcTemp = new ArrayList<>();
            for (String rawLine : norm.split("\n")) {
                Matcher lm = lrcTimePat.matcher(rawLine);
                List<Long> stamps = new ArrayList<>();
                int lastEnd = 0;
                while (lm.find()) {
                    long mins = Long.parseLong(lm.group(1));
                    long secs = Long.parseLong(lm.group(2));
                    String frac = lm.group(3);
                    long ms = 0L;
                    if (!TextUtils.isEmpty(frac)) {
                        String pFrac = (frac + "000").substring(0, 3);
                        ms = Long.parseLong(pFrac);
                    }
                    stamps.add(Math.max(0L, (mins * 60L + secs) * 1000L + ms + lrcOffset));
                    lastEnd = lm.end();
                }
                if (!stamps.isEmpty()) {
                    String lyricTxt = rawLine.substring(lastEnd).trim();
                    if (!lyricTxt.isEmpty()) {
                        for (long ts : stamps) lrcTemp.add(new SubCue(ts, ts + 5000L, lyricTxt));
                    }
                }
            }
            if (!lrcTemp.isEmpty()) {
                Collections.sort(lrcTemp, new Comparator<SubCue>() {
                    @Override public int compare(SubCue a, SubCue b) { return Long.compare(a.startMs, b.startMs); }
                });
                for (int i = 0; i < lrcTemp.size(); i++) {
                    SubCue cur = lrcTemp.get(i);
                    long end = (i + 1 < lrcTemp.size()) ? Math.max(cur.startMs + 400L, lrcTemp.get(i + 1).startMs - 40L) : (cur.startMs + 5000L);
                    out.add(new SubCue(cur.startMs, end, cur.text));
                }
            }
        }
        Collections.sort(out, new Comparator<SubCue>() {
            @Override public int compare(SubCue a, SubCue b) { return Long.compare(a.startMs, b.startMs); }
        });
        return out;
    }

    private static long parseTs(String h, String m, String s, String ms) {
        long hh = TextUtils.isEmpty(h) ? 0L : Long.parseLong(h);
        long mm = Long.parseLong(m);
        long ss = Long.parseLong(s);
        String padded = (ms + "000").substring(0, 3);
        long millis = Long.parseLong(padded);
        return ((hh * 3600L) + (mm * 60L) + ss) * 1000L + millis;
    }

    /**
     * Real MediaExtractor + MediaCodec + AudioTrack decoder supporting both HW+ (HW codec) and SW (Software video + SW Audio PCM).
     */
    private final class ExtractorCodecEngine {
        private final String filePath;
        private volatile Surface outSurface;
        private final boolean forceSwVideo;
        private final boolean forceSwAudio;
        private final int preferredAudioIdx;
        private final int engineGen;
        private volatile boolean stopFlag = false;
        private volatile boolean paused = false;
        private volatile boolean loop = false;
        private volatile float speed = 1.0f;
        private volatile long basePosMs = 0L;
        private volatile long seekRequestMs = -1L;
        private volatile long videoSeekPendingMs = -1L;
        private final Object pauseLock = new Object();
        private volatile long audioClockMs = 0L;
        private volatile long audioClockWallMs = System.currentTimeMillis();
        private volatile boolean muted = false;
        private AudioTrack activeAudioTrack;
        private Thread audioThread;
        private Thread videoThread;
        private int videoTrackIdx = -1;
        private int audioTrackIdx = -1;

        ExtractorCodecEngine(String path, Surface surface, boolean swVideo, boolean swAudio, int audTrackIdx, int gen) {
            this.filePath = path;
            this.outSurface = surface;
            this.forceSwVideo = swVideo;
            this.forceSwAudio = swAudio;
            this.preferredAudioIdx = audTrackIdx;
            this.engineGen = gen;
        }

        void attachSurface(Surface s) {
            this.outSurface = s;
            if (!stopFlag && engineGen == loadGeneration && !audioOnly && videoTrackIdx >= 0 && videoThread == null && s != null && s.isValid()) {
                final long startAt = getCurrentPositionMs();
                videoThread = new Thread(new Runnable() {
                    @Override public void run() { runVideoLoop(startAt); }
                }, "mt-codec-video");
                videoThread.start();
            }
        }

        void start(final long startMs, float spd, boolean lp) {
            this.basePosMs = startMs;
            this.speed = spd;
            this.loop = lp;
            new Thread(new Runnable() {
                @Override public void run() {
                    probeAndLaunch(startMs);
                }
            }, "mt-codec-init").start();
        }

        private void probeAndLaunch(long startMs) {
            if (stopFlag || engineGen != loadGeneration) return;
            MediaExtractor probe = new MediaExtractor();
            try {
                probe.setDataSource(filePath);
                int count = probe.getTrackCount();
                List<Integer> audList = new ArrayList<>();
                while (audioTracksJson.length() > 0) audioTracksJson.remove(0);
                long maxDur = 0L;
                for (int i = 0; i < count; i++) {
                    MediaFormat fmt = probe.getTrackFormat(i);
                    String mime = fmt.getString(MediaFormat.KEY_MIME);
                    if (mime == null) continue;
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        maxDur = Math.max(maxDur, fmt.getLong(MediaFormat.KEY_DURATION) / 1000L);
                    }
                    if (mime.startsWith("video/") && videoTrackIdx < 0 && !audioOnly) {
                        videoTrackIdx = i;
                        currentVideoMime = mime;
                        if (fmt.containsKey(MediaFormat.KEY_WIDTH)) videoW = fmt.getInteger(MediaFormat.KEY_WIDTH);
                        if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) videoH = fmt.getInteger(MediaFormat.KEY_HEIGHT);
                        if (Build.VERSION.SDK_INT >= 23 && fmt.containsKey(MediaFormat.KEY_ROTATION)) {
                            containerRotationDeg = fmt.getInteger(MediaFormat.KEY_ROTATION);
                        }
                        populateCodecsForMime(mime, false);
                    } else if (mime.startsWith("audio/")) {
                        audList.add(i);
                        if (TextUtils.isEmpty(currentAudioMime)) {
                            currentAudioMime = mime;
                            populateCodecsForMime(mime, true);
                        }
                        String lang = fmt.containsKey(MediaFormat.KEY_LANGUAGE) ? fmt.getString(MediaFormat.KEY_LANGUAGE) : "und";
                        audioTracksJson.put(new JSONObject().put("index", i).put("label", "Track " + audList.size() + " (" + lang + ")").put("lang", lang));
                    }
                }
                if (!audList.isEmpty()) {
                    audioTrackIdx = audList.contains(preferredAudioIdx) ? preferredAudioIdx : audList.get(0);
                    selectedAudioTrack = audioTrackIdx;
                }
                durationMs = Math.max(durationMs, maxDur);
                probe.release();
            } catch (final Exception e) {
                try { probe.release(); } catch (Exception ignored) { }
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        if (engineGen != loadGeneration) return;
                        isBufferingOrPreparing = false;
                        if (callback != null) callback.onError("Extractor failed: " + e.getMessage());
                    }
                });
                return;
            }
            if (stopFlag || engineGen != loadGeneration) return;

            mainHandler.post(new Runnable() {
                @Override public void run() {
                    if (stopFlag || engineGen != loadGeneration) return;
                    isBufferingOrPreparing = false;
                    applySurfaceAspect();
                    emitVideoSize();
                    notifyTracksReady();
                    btnPlayPause.setIconKind("pause");
                    syncAllHudHighlights();
                    startExtAudioIfNeeded();
                    emitAction("state-changed", null);
                    mainHandler.removeCallbacks(progressTask);
                    mainHandler.post(progressTask);
                    scheduleAutoHide();
                }
            });

            if (audioTrackIdx >= 0) {
                audioThread = new Thread(new Runnable() {
                    @Override public void run() { runAudioLoop(startMs); }
                }, "mt-codec-audio");
                audioThread.start();
            }
            if (videoTrackIdx >= 0 && outSurface != null && outSurface.isValid()) {
                videoThread = new Thread(new Runnable() {
                    @Override public void run() { runVideoLoop(startMs); }
                }, "mt-codec-video");
                videoThread.start();
            }
        }

        private MediaCodec openConfiguredDecoder(MediaFormat fmt, String mime, Surface s, boolean preferSoftware, String explicitName) throws Exception {
            if (Build.VERSION.SDK_INT >= 23) {
                try { fmt.setInteger(MediaFormat.KEY_PRIORITY, 0); } catch (Exception ignored) { }
            }
            if (!TextUtils.isEmpty(explicitName)) {
                try {
                    MediaCodec explicit = MediaCodec.createByCodecName(explicitName);
                    explicit.configure(fmt, s, null, 0);
                    explicit.start();
                    if (s != null) activeVideoCodecName = explicitName; else activeAudioCodecName = explicitName;
                    return explicit;
                } catch (Exception ignored) { }
            }
            String chosenName = null;
            if (Build.VERSION.SDK_INT >= 21) {
                MediaCodecList list = new MediaCodecList(MediaCodecList.ALL_CODECS);
                String fallbackMatch = null;
                for (MediaCodecInfo info : list.getCodecInfos()) {
                    if (info.isEncoder()) continue;
                    if (Build.VERSION.SDK_INT >= 29 && info.isAlias()) continue;
                    boolean isSw = isCodecSoftwareOnly(info);
                    if (preferSoftware != isSw) continue;
                    for (String t : info.getSupportedTypes()) {
                        if (t.equalsIgnoreCase(mime)) {
                            if (fallbackMatch == null) fallbackMatch = info.getName();
                            // Prefer faster modern Codec2 software decoders over legacy OMX.google when SW selected
                            if (!preferSoftware || info.getName().startsWith("c2.android.")) {
                                chosenName = info.getName();
                                break;
                            }
                        }
                    }
                    if (chosenName != null) break;
                }
                if (chosenName == null) chosenName = fallbackMatch;
            }
            if (chosenName != null) {
                try {
                    MediaCodec mc = MediaCodec.createByCodecName(chosenName);
                    mc.configure(fmt, s, null, 0);
                    mc.start();
                    if (s != null) activeVideoCodecName = chosenName; else activeAudioCodecName = chosenName;
                    return mc;
                } catch (Exception ignored) { }
            }
            MediaCodec fb = MediaCodec.createDecoderByType(mime);
            fb.configure(fmt, s, null, 0);
            fb.start();
            try {
                String actual = (Build.VERSION.SDK_INT >= 18) ? fb.getName() : mime;
                if (s != null) activeVideoCodecName = actual; else activeAudioCodecName = actual;
            } catch (Exception ignored) { }
            return fb;
        }

        private long getSmoothMasterClockMs() {
            if (paused) return audioClockMs;
            if (audioTrackIdx < 0) return audioClockMs;
            long dt = Math.max(0L, Math.min(80L, System.currentTimeMillis() - audioClockWallMs));
            return audioClockMs + Math.round(dt * speed);
        }

        private void runAudioLoop(long initialSeekMs) {
            MediaExtractor ex = new MediaExtractor();
            MediaCodec dec = null;
            AudioTrack track = null;
            try {
                ex.setDataSource(filePath);
                ex.selectTrack(audioTrackIdx);
                MediaFormat fmt = ex.getTrackFormat(audioTrackIdx);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                int sampleRate = fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
                int channels = fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
                int chConfig = channels <= 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
                int minBuf = AudioTrack.getMinBufferSize(sampleRate, chConfig, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate, chConfig,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf * 2, 16384), AudioTrack.MODE_STREAM);
                activeAudioTrack = track;
                if (muted || !TextUtils.isEmpty(externalAudioSource)) {
                    try { track.setStereoVolume(0f, 0f); } catch (Exception ignored) { }
                }
                track.play();
                dec = openConfiguredDecoder(fmt, mime, null, forceSwAudio, selectedAudioCodecName);
                if (initialSeekMs > 0) ex.seekTo(initialSeekMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                audioClockMs = initialSeekMs;
                audioClockWallMs = System.currentTimeMillis();

                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean eos = false;
                float lastSpd = -1f;
                while (!stopFlag) {
                    synchronized (pauseLock) {
                        while (paused && !stopFlag) {
                            try { pauseLock.wait(100); } catch (InterruptedException ignored) { }
                            audioClockWallMs = System.currentTimeMillis();
                        }
                    }
                    if (stopFlag) break;
                    long reqSeek = seekRequestMs;
                    if (reqSeek >= 0) {
                        seekRequestMs = -1L;
                        ex.seekTo(reqSeek * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        dec.flush();
                        track.pause();
                        track.flush();
                        track.play();
                        audioClockMs = reqSeek;
                        audioClockWallMs = System.currentTimeMillis();
                        eos = false;
                    }
                    if (Math.abs(lastSpd - speed) > 0.02f) {
                        lastSpd = speed;
                        try {
                            if (Build.VERSION.SDK_INT >= 23) track.setPlaybackParams(track.getPlaybackParams().setSpeed(lastSpd));
                            else track.setPlaybackRate(Math.round(sampleRate * lastSpd));
                        } catch (Exception e1) {
                            try {
                                track.setPlaybackRate(Math.max(4000, Math.min(sampleRate * 4, Math.round(sampleRate * lastSpd))));
                            } catch (Exception ignored) { }
                        }
                    }
                    for (int feed = 0; feed < 3 && !eos; feed++) {
                        int inIdx = dec.dequeueInputBuffer(feed == 0 ? 4000 : 0);
                        if (inIdx < 0) break;
                        ByteBuffer buf = getInputBuf(dec, inIdx);
                        int sampleSz = ex.readSampleData(buf, 0);
                        if (sampleSz < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            eos = true;
                        } else {
                            dec.queueInputBuffer(inIdx, 0, sampleSz, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                    int outIdx = dec.dequeueOutputBuffer(info, 4000);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat outFmt = dec.getOutputFormat();
                        int newRate = outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : sampleRate;
                        int newCh = outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : channels;
                        if (newRate != sampleRate || newCh != channels) {
                            sampleRate = newRate;
                            channels = newCh;
                            chConfig = channels <= 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
                            int nb = AudioTrack.getMinBufferSize(sampleRate, chConfig, AudioFormat.ENCODING_PCM_16BIT);
                            try { track.stop(); track.release(); } catch (Exception ignored) { }
                            track = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate, chConfig,
                                    AudioFormat.ENCODING_PCM_16BIT, Math.max(nb * 2, 16384), AudioTrack.MODE_STREAM);
                            track.play();
                            lastSpd = -1f;
                        }
                    } else if (outIdx >= 0) {
                        ByteBuffer outBuf = getOutputBuf(dec, outIdx);
                        if (info.size > 0 && outBuf != null) {
                            byte[] pcm = new byte[info.size];
                            outBuf.position(info.offset);
                            outBuf.get(pcm);
                            audioClockMs = info.presentationTimeUs / 1000L;
                            audioClockWallMs = System.currentTimeMillis();
                            track.write(pcm, 0, pcm.length);
                        }
                        dec.releaseOutputBuffer(outIdx, false);
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            if (loop) {
                                seekRequestMs = 0L;
                            } else {
                                paused = true;
                                mainHandler.post(new Runnable() {
                                    @Override public void run() {
                                        btnPlayPause.setIconKind("play");
                                        syncBtnHighlight(btnPlayPause, false);
                                        emitAction("state-changed", null);
                                        setHudVisible(true);
                                    }
                                });
                            }
                        }
                    }
                }
            } catch (final Exception err) {
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        if (!stopFlag && callback != null) callback.onError("Audio decode error: " + err.getMessage());
                    }
                });
            } finally {
                try { if (track != null) { track.stop(); track.release(); } } catch (Exception ignored) { }
                try { if (dec != null) { dec.stop(); dec.release(); } } catch (Exception ignored) { }
                try { ex.release(); } catch (Exception ignored) { }
            }
        }

        private void runVideoLoop(long initialSeekMs) {
            MediaExtractor ex = new MediaExtractor();
            MediaCodec dec = null;
            try {
                ex.setDataSource(filePath);
                ex.selectTrack(videoTrackIdx);
                MediaFormat fmt = ex.getTrackFormat(videoTrackIdx);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                dec = openConfiguredDecoder(fmt, mime, outSurface, forceSwVideo, selectedVideoCodecName);
                if (initialSeekMs > 0) ex.seekTo(initialSeekMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);

                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean eos = false;
                long lastVideoSyncMs = -1L;
                long lastDriftSeekWallMs = System.currentTimeMillis();
                long startWallMs = System.currentTimeMillis();
                long startPtsMs = initialSeekMs;
                int consecDrops = 0;
                while (!stopFlag && engineGen == loadGeneration) {
                    synchronized (pauseLock) {
                        while (paused && videoSeekPendingMs < 0 && !stopFlag && engineGen == loadGeneration) {
                            try { pauseLock.wait(80); } catch (InterruptedException ignored) { }
                            startWallMs = System.currentTimeMillis();
                            startPtsMs = audioTrackIdx >= 0 ? audioClockMs : lastVideoSyncMs;
                        }
                    }
                    if (stopFlag || engineGen != loadGeneration) break;
                    long vSeek = videoSeekPendingMs;
                    long nowWall = System.currentTimeMillis();
                    if (vSeek >= 0) {
                        videoSeekPendingMs = -1L;
                        ex.seekTo(vSeek * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        dec.flush();
                        lastVideoSyncMs = -1L;
                        lastDriftSeekWallMs = nowWall;
                        startWallMs = nowWall;
                        startPtsMs = vSeek;
                        consecDrops = 0;
                        eos = false;
                    } else if (audioTrackIdx >= 0 && !paused && lastVideoSyncMs >= 0
                            && (getSmoothMasterClockMs() - lastVideoSyncMs) > 2200
                            && (nowWall - lastDriftSeekWallMs) > 1500) {
                        ex.seekTo(getSmoothMasterClockMs() * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        dec.flush();
                        lastVideoSyncMs = -1L;
                        lastDriftSeekWallMs = nowWall;
                        consecDrops = 0;
                        eos = false;
                    }
                    // Keep MediaCodec input pipeline full (up to 4 packets per pass) so SW decoding never starves
                    for (int feed = 0; feed < 4 && !eos; feed++) {
                        int inIdx = dec.dequeueInputBuffer(feed == 0 ? 1500 : 0);
                        if (inIdx < 0) break;
                        ByteBuffer buf = getInputBuf(dec, inIdx);
                        int sz = ex.readSampleData(buf, 0);
                        if (sz < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            eos = true;
                        } else {
                            dec.queueInputBuffer(inIdx, 0, sz, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                    int outIdx = dec.dequeueOutputBuffer(info, 2500);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat vOutFmt = dec.getOutputFormat();
                        if (vOutFmt.containsKey(MediaFormat.KEY_WIDTH)) videoW = vOutFmt.getInteger(MediaFormat.KEY_WIDTH);
                        if (vOutFmt.containsKey(MediaFormat.KEY_HEIGHT)) videoH = vOutFmt.getInteger(MediaFormat.KEY_HEIGHT);
                        mainHandler.post(new Runnable() {
                            @Override public void run() { applySurfaceAspect(); emitVideoSize(); }
                        });
                    } else if (outIdx >= 0) {
                        long ptsMs = info.presentationTimeUs / 1000L;
                        lastVideoSyncMs = ptsMs;
                        long masterMs = (audioTrackIdx < 0)
                                ? (startPtsMs + Math.round((System.currentTimeMillis() - startWallMs) * speed))
                                : getSmoothMasterClockMs();
                        if (audioTrackIdx < 0) audioClockMs = masterMs;
                        // Feed remaining input buffers while pacing frame display in small non-starving slices
                        while (!stopFlag && !paused && ptsMs > masterMs + 14) {
                            if (!eos) {
                                int fIdx = dec.dequeueInputBuffer(0);
                                if (fIdx >= 0) {
                                    ByteBuffer fBuf = getInputBuf(dec, fIdx);
                                    int fSz = ex.readSampleData(fBuf, 0);
                                    if (fSz < 0) {
                                        dec.queueInputBuffer(fIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                        eos = true;
                                    } else {
                                        dec.queueInputBuffer(fIdx, 0, fSz, ex.getSampleTime(), 0);
                                        ex.advance();
                                    }
                                }
                            }
                            long sleepMs = Math.min(8L, Math.max(2L, (ptsMs - masterMs) / 2L));
                            try { Thread.sleep(sleepMs); } catch (InterruptedException ignored) { }
                            masterMs = (audioTrackIdx < 0)
                                    ? (startPtsMs + Math.round((System.currentTimeMillis() - startWallMs) * speed))
                                    : getSmoothMasterClockMs();
                            if (audioTrackIdx < 0) audioClockMs = masterMs;
                        }
                        boolean shouldDrop = (ptsMs < masterMs - 85L) && consecDrops < 2;
                        if (shouldDrop) consecDrops++; else consecDrops = 0;
                        dec.releaseOutputBuffer(outIdx, !shouldDrop && outSurface != null && outSurface.isValid());
                    }
                }
            } catch (final Exception err) {
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        if (!stopFlag && callback != null) callback.onError("Video decode error: " + err.getMessage());
                    }
                });
            } finally {
                try { if (dec != null) { dec.stop(); dec.release(); } } catch (Exception ignored) { }
                try { ex.release(); } catch (Exception ignored) { }
            }
        }

        @SuppressWarnings("deprecation")
        private ByteBuffer getInputBuf(MediaCodec mc, int idx) {
            return Build.VERSION.SDK_INT >= 21 ? mc.getInputBuffer(idx) : mc.getInputBuffers()[idx];
        }

        @SuppressWarnings("deprecation")
        private ByteBuffer getOutputBuf(MediaCodec mc, int idx) {
            return Build.VERSION.SDK_INT >= 21 ? mc.getOutputBuffer(idx) : mc.getOutputBuffers()[idx];
        }

        boolean togglePause() {
            paused = !paused;
            synchronized (pauseLock) { pauseLock.notifyAll(); }
            return !paused;
        }

        boolean isPlaying() { return !paused && !stopFlag; }
        long getCurrentPositionMs() { return Math.max(0L, audioClockMs); }
        void seekTo(long posMs) {
            seekRequestMs = posMs;
            videoSeekPendingMs = posMs;
            audioClockMs = posMs;
            synchronized (pauseLock) { pauseLock.notifyAll(); }
        }
        void setSpeed(float s) { speed = s; }
        void setLooping(boolean l) { loop = l; }
        void setMuted(boolean m) {
            muted = m;
            if (activeAudioTrack != null) {
                try { activeAudioTrack.setStereoVolume(m ? 0f : 1f, m ? 0f : 1f); } catch (Exception ignored) { }
            }
        }

        void stopAndRelease() {
            stopFlag = true;
            paused = false;
            synchronized (pauseLock) { pauseLock.notifyAll(); }
            if (audioThread != null) {
                audioThread.interrupt();
                try { audioThread.join(600); } catch (Exception ignored) { }
            }
            if (videoThread != null) {
                videoThread.interrupt();
                try { videoThread.join(600); } catch (Exception ignored) { }
            }
        }
    }

    /**
     * Unlimited-size external audio track streamer supporting content:// URIs & device files
     * with live Delay/Fast millisecond synchronization locked to video playback.
     */
    private final class ExternalAudioSyncRunner {
        private final String srcPath;
        private final int gen;
        private volatile boolean stopFlag = false;
        private volatile boolean paused = false;
        private volatile boolean muted = false;
        private volatile AudioTrack liveTrack = null;
        private volatile float speed = 1.0f;
        private volatile long pendingSeekMs = -1L;
        private final Object pauseLock = new Object();
        private Thread thread;

        ExternalAudioSyncRunner(String src, int generation) {
            this.srcPath = src;
            this.gen = generation;
        }

        void start(final long startMs, boolean startPaused, float spd) {
            this.paused = startPaused;
            this.speed = spd;
            this.pendingSeekMs = startMs;
            thread = new Thread(new Runnable() {
                @Override public void run() { runLoop(startMs); }
            }, "mt-ext-audio");
            thread.start();
        }

        void setPaused(boolean p) {
            paused = p;
            synchronized (pauseLock) { pauseLock.notifyAll(); }
        }

        void setSpeed(float s) { speed = s; }

        void setMuted(boolean m) {
            muted = m;
            AudioTrack tr = liveTrack;
            if (tr != null) {
                try { tr.setStereoVolume(m ? 0f : 1f, m ? 0f : 1f); } catch (Exception ignored) { }
            }
        }

        void syncNow(long targetMs) {
            pendingSeekMs = Math.max(0L, targetMs);
            synchronized (pauseLock) { pauseLock.notifyAll(); }
        }

        private void runLoop(long initialMs) {
            MediaExtractor ex = new MediaExtractor();
            MediaCodec dec = null;
            AudioTrack track = null;
            try {
                if (srcPath.startsWith("content://")) {
                    ex.setDataSource(activity, Uri.parse(srcPath), null);
                } else if (srcPath.startsWith("file://")) {
                    ex.setDataSource(Uri.parse(srcPath).getPath());
                } else {
                    ex.setDataSource(srcPath);
                }
                int aIdx = -1;
                MediaFormat aFmt = null;
                for (int i = 0; i < ex.getTrackCount(); i++) {
                    MediaFormat f = ex.getTrackFormat(i);
                    String m = f.getString(MediaFormat.KEY_MIME);
                    if (m != null && m.startsWith("audio/")) { aIdx = i; aFmt = f; break; }
                }
                if (aIdx < 0 || aFmt == null) return;
                ex.selectTrack(aIdx);
                String mime = aFmt.getString(MediaFormat.KEY_MIME);
                int rate = aFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? aFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
                int ch = aFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? aFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
                int chCfg = ch <= 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
                int minB = AudioTrack.getMinBufferSize(rate, chCfg, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, chCfg,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(minB * 2, 16384), AudioTrack.MODE_STREAM);
                liveTrack = track;
                if (muted) {
                    try { track.setStereoVolume(0f, 0f); } catch (Exception ignored) { }
                }
                dec = MediaCodec.createDecoderByType(mime);
                dec.configure(aFmt, null, null, 0);
                dec.start();
                track.play();
                if (initialMs > 0) ex.seekTo(initialMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                pendingSeekMs = -1L;

                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean eos = false;
                float lastSpd = -1f;
                long lastSyncCheckWall = System.currentTimeMillis();
                while (!stopFlag && gen == loadGeneration) {
                    synchronized (pauseLock) {
                        while (paused && !stopFlag && gen == loadGeneration) {
                            try { pauseLock.wait(80); } catch (InterruptedException ignored) { }
                        }
                    }
                    if (stopFlag || gen != loadGeneration) break;
                    long rq = pendingSeekMs;
                    if (rq >= 0) {
                        pendingSeekMs = -1L;
                        ex.seekTo(Math.max(0L, rq) * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        dec.flush();
                        track.pause();
                        track.flush();
                        track.play();
                        eos = false;
                    }
                    if (Math.abs(lastSpd - speed) > 0.02f) {
                        lastSpd = speed;
                        try {
                            if (Build.VERSION.SDK_INT >= 23) track.setPlaybackParams(track.getPlaybackParams().setSpeed(lastSpd));
                            else track.setPlaybackRate(Math.round(rate * lastSpd));
                        } catch (Exception ignored) { }
                    }
                    if (!eos) {
                        int inIdx = dec.dequeueInputBuffer(3000);
                        if (inIdx >= 0) {
                            ByteBuffer ib = Build.VERSION.SDK_INT >= 21 ? dec.getInputBuffer(inIdx) : dec.getInputBuffers()[inIdx];
                            int sz = ex.readSampleData(ib, 0);
                            if (sz < 0) {
                                dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                eos = true;
                            } else {
                                dec.queueInputBuffer(inIdx, 0, sz, ex.getSampleTime(), 0);
                                ex.advance();
                            }
                        }
                    }
                    int outIdx = dec.dequeueOutputBuffer(info, 3000);
                    if (outIdx >= 0) {
                        ByteBuffer ob = Build.VERSION.SDK_INT >= 21 ? dec.getOutputBuffer(outIdx) : dec.getOutputBuffers()[outIdx];
                        long extPtsMs = info.presentationTimeUs / 1000L;
                        long nowWall = System.currentTimeMillis();
                        if ((nowWall - lastSyncCheckWall) > 900L) {
                            lastSyncCheckWall = nowWall;
                            long expectedMs = Math.max(0L, getCurrentPositionSafe() + audioSyncMs);
                            if (Math.abs(extPtsMs - expectedMs) > 320L) {
                                dec.releaseOutputBuffer(outIdx, false);
                                pendingSeekMs = expectedMs;
                                continue;
                            }
                        }
                        if (info.size > 0 && ob != null) {
                            byte[] pcm = new byte[info.size];
                            ob.position(info.offset);
                            ob.get(pcm);
                            track.write(pcm, 0, pcm.length);
                        }
                        dec.releaseOutputBuffer(outIdx, false);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { if (track != null) { track.stop(); track.release(); } } catch (Exception ignored) { }
                try { if (dec != null) { dec.stop(); dec.release(); } } catch (Exception ignored) { }
                try { ex.release(); } catch (Exception ignored) { }
            }
        }

        void stopAndRelease() {
            stopFlag = true;
            paused = false;
            synchronized (pauseLock) { pauseLock.notifyAll(); }
            if (thread != null) {
                thread.interrupt();
                try { thread.join(500); } catch (Exception ignored) { }
            }
        }
    }
}
