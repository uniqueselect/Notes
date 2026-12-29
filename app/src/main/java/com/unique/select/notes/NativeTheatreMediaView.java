package com.unique.select.notes;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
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
import android.media.MediaPlayer;
import android.media.TimedText;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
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
    private View darkVeil;
    private LinearLayout audioStageBadge;
    private TextView audioTitleView;
    private TextView audioMetaView;

    private LinearLayout topStrip;
    private LinearLayout bottomStrip;
    private LinearLayout gesturePill;
    private TextView gestureTextView;
    private TextView subtitleView;
    private TextView unlockCornerBtn;

    private TextView btnPin, btnDecoder, btnAudioTrack, btnSub, btnSpeed, btnZoomOut, btnZoomIn, btnSnap, btnFloat;
    private TextView btnPlayPause, btnRew, btnFwd, btnAspect, btnLoop, btnLock, timeText;
    private SeekBar seekBar;

    // Playback state
    private String currentKey = "";
    private String currentSource = "";
    private String currentMime = "";
    private String currentTitle = "Media";
    private boolean audioOnly = false;
    private String decoderMode = "HW"; // HW, HW+, SW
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
        setBackgroundColor(Color.rgb(8, 11, 16));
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

    private TextView makeBtn(String label, OnClickListener listener) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(5), dp(2), dp(5), dp(2));
        tv.setBackground(pillBg(Color.argb(120, 14, 20, 30), Color.argb(65, 255, 255, 255), 7));
        tv.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(3);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void buildUi() {
        textureView = new TextureView(activity);
        textureView.setSurfaceTextureListener(this);
        FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER);
        addView(textureView, tLp);

        darkVeil = new View(activity);
        darkVeil.setBackgroundColor(Color.BLACK);
        darkVeil.setAlpha(0f);
        addView(darkVeil, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Audio-only clean stage card (center)
        audioStageBadge = new LinearLayout(activity);
        audioStageBadge.setOrientation(LinearLayout.VERTICAL);
        audioStageBadge.setGravity(Gravity.CENTER);
        audioStageBadge.setPadding(dp(12), dp(8), dp(12), dp(8));
        audioStageBadge.setBackground(pillBg(Color.argb(190, 18, 25, 36), Color.argb(110, 96, 165, 250), 12));
        audioTitleView = new TextView(activity);
        audioTitleView.setTextColor(Color.WHITE);
        audioTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        audioTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        audioTitleView.setMaxLines(1);
        audioTitleView.setEllipsize(TextUtils.TruncateAt.END);
        audioMetaView = new TextView(activity);
        audioMetaView.setTextColor(Color.rgb(147, 197, 253));
        audioMetaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        audioStageBadge.addView(audioTitleView);
        audioStageBadge.addView(audioMetaView);
        audioStageBadge.setVisibility(GONE);
        FrameLayout.LayoutParams aLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        aLp.leftMargin = dp(16);
        aLp.rightMargin = dp(16);
        addView(audioStageBadge, aLp);

        // Top overlay control strip (sleek icons: Pin, Decoder, Aud, Sub, Speed, Zoom-, Zoom+, Snap, Float)
        topStrip = new LinearLayout(activity);
        topStrip.setOrientation(LinearLayout.HORIZONTAL);
        topStrip.setGravity(Gravity.CENTER_VERTICAL);
        topStrip.setPadding(dp(5), dp(3), dp(3), dp(3));
        topStrip.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(185, 8, 11, 16), Color.argb(25, 8, 11, 16), Color.TRANSPARENT}));

        btnPin = makeBtn("\uD83D\uDCCC", new OnClickListener() {
            @Override public void onClick(View v) {
                pinned = !pinned;
                syncBtnHighlight(btnPin, pinned);
                scheduleAutoHide();
                emitAction("pin", null);
            }
        });
        btnDecoder = makeBtn("HW", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                emitAction("decoder", null);
            }
        });
        btnAudioTrack = makeBtn("\uD83C\uDFB5", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                emitAction("audio-track", null);
            }
        });
        btnSub = makeBtn("CC", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                emitAction("subtitle", null);
            }
        });
        btnSpeed = makeBtn("1.0x", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                cycleSpeed();
                emitAction("speed-changed", null);
            }
        });
        btnZoomOut = makeBtn("\u2212", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                adjustZoom(-0.25f);
            }
        });
        btnZoomIn = makeBtn("+", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                adjustZoom(0.25f);
            }
        });
        btnSnap = makeBtn("\uD83D\uDCF7", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                captureVideoSnapshot();
            }
        });
        btnFloat = makeBtn("\u29C9", new OnClickListener() {
            @Override public void onClick(View v) {
                scheduleAutoHide();
                emitAction("float", null);
            }
        });
        topStrip.addView(btnPin);
        topStrip.addView(btnDecoder);
        topStrip.addView(btnAudioTrack);
        topStrip.addView(btnSub);
        topStrip.addView(btnSpeed);
        topStrip.addView(btnZoomOut);
        topStrip.addView(btnZoomIn);
        topStrip.addView(btnSnap);
        topStrip.addView(btnFloat);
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

        // Center gesture HUD pill
        gesturePill = new LinearLayout(activity);
        gesturePill.setOrientation(LinearLayout.HORIZONTAL);
        gesturePill.setGravity(Gravity.CENTER);
        gesturePill.setPadding(dp(12), dp(6), dp(12), dp(6));
        gesturePill.setBackground(pillBg(Color.argb(215, 14, 18, 26), Color.argb(140, 147, 197, 253), 14));
        gestureTextView = new TextView(activity);
        gestureTextView.setTextColor(Color.WHITE);
        gestureTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        gestureTextView.setTypeface(Typeface.DEFAULT_BOLD);
        gesturePill.addView(gestureTextView);
        gesturePill.setVisibility(GONE);
        addView(gesturePill, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Bottom overlay strip (SeekBar + compact buttons)
        bottomStrip = new LinearLayout(activity);
        bottomStrip.setOrientation(LinearLayout.VERTICAL);
        bottomStrip.setPadding(dp(6), dp(4), dp(6), dp(5));
        bottomStrip.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(215, 8, 11, 16), Color.argb(60, 8, 11, 16), Color.TRANSPARENT}));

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
                    showGestureHud(formatMs(t));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {
                userSeeking = true;
                mainHandler.removeCallbacks(hideHudTask);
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
        timeText.setTextColor(Color.rgb(226, 232, 240));
        timeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        timeText.setSingleLine(true);
        timeText.setPadding(dp(4), 0, dp(2), 0);
        seekRow.addView(timeText);
        bottomStrip.addView(seekRow);

        LinearLayout actRow = new LinearLayout(activity);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setGravity(Gravity.CENTER_VERTICAL);
        actRow.setPadding(0, dp(2), 0, 0);

        btnPlayPause = makeBtn("\u25B6", new OnClickListener() {
            @Override public void onClick(View v) { togglePlayPause(); scheduleAutoHide(); }
        });
        btnRew = makeBtn("\u23EA", new OnClickListener() {
            @Override public void onClick(View v) { seekBy(-10000L); scheduleAutoHide(); }
        });
        btnFwd = makeBtn("\u23E9", new OnClickListener() {
            @Override public void onClick(View v) { seekBy(10000L); scheduleAutoHide(); }
        });
        btnAspect = makeBtn("\u26F6", new OnClickListener() {
            @Override public void onClick(View v) { cycleAspect(); scheduleAutoHide(); }
        });
        btnLoop = makeBtn("\uD83D\uDD01", new OnClickListener() {
            @Override public void onClick(View v) {
                looping = !looping;
                syncBtnHighlight(btnLoop, looping);
                applyLoopInternal();
                scheduleAutoHide();
            }
        });
        btnLock = makeBtn("\uD83D\uDD12", new OnClickListener() {
            @Override public void onClick(View v) { setLocked(true); }
        });
        actRow.addView(btnPlayPause);
        actRow.addView(btnRew);
        actRow.addView(btnFwd);
        actRow.addView(btnAspect);
        actRow.addView(btnLoop);
        actRow.addView(btnLock);
        bottomStrip.addView(actRow);
        addView(bottomStrip, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        unlockCornerBtn = makeBtn("\uD83D\uDD13 Unlock", new OnClickListener() {
            @Override public void onClick(View v) { setLocked(false); }
        });
        unlockCornerBtn.setVisibility(GONE);
        FrameLayout.LayoutParams uLp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        uLp.leftMargin = dp(8);
        uLp.topMargin = dp(8);
        addView(unlockCornerBtn, uLp);
    }

    private void syncBtnHighlight(TextView btn, boolean on) {
        if (btn == null) return;
        btn.setBackground(pillBg(
                on ? Color.argb(225, 37, 99, 235) : Color.argb(120, 14, 20, 30),
                on ? Color.argb(235, 147, 197, 253) : Color.argb(65, 255, 255, 255),
                7));
        btn.setTextColor(Color.WHITE);
    }

    private void syncAllHudHighlights() {
        syncBtnHighlight(btnPin, pinned);
        syncBtnHighlight(btnDecoder, !"HW".equals(decoderMode));
        syncBtnHighlight(btnAudioTrack, audioTracksJson.length() > 1);
        syncBtnHighlight(btnSub, !externalSubCues.isEmpty() || selectedSubTrack >= 0);
        syncBtnHighlight(btnSpeed, Math.abs(playSpeed - 1.0f) > 0.05f);
        syncBtnHighlight(btnZoomOut, userZoom < 0.98f);
        syncBtnHighlight(btnZoomIn, userZoom > 1.02f);
        syncBtnHighlight(btnFloat, floating);
        syncBtnHighlight(btnPlayPause, isPlayingSafe());
        syncBtnHighlight(btnAspect, aspectMode != 0);
        syncBtnHighlight(btnLoop, looping);
        syncBtnHighlight(btnLock, locked);
    }

    private void wireGestures() {
        gestureDetector = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (locked) {
                    unlockCornerBtn.setVisibility(unlockCornerBtn.getVisibility() == VISIBLE ? GONE : VISIBLE);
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
                showGestureHud("Zoom " + Math.round(userZoom * 100f) + "%");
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
            if (audioManager != null) startVolumeFloat = (float) audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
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
                showGestureHud("\u2600 " + Math.round(nextB * 100f) + "%");
            } else if (gestureMode == 2 && audioManager != null) {
                float delta = (-dy / Math.max(dp(110), getHeight() * 0.85f)) * maxMusicVol;
                int nextV = Math.max(0, Math.min(maxMusicVol, Math.round(startVolumeFloat + delta)));
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextV, 0);
                int pct = Math.round((nextV * 100f) / maxMusicVol);
                showGestureHud("Vol " + pct + "%");
            } else if (gestureMode == 3 && durationMs > 0) {
                long cur = getCurrentPositionSafe();
                long offset = (long) ((dx / Math.max(dp(120), getWidth())) * Math.min(120000L, Math.max(30000L, durationMs / 3L)));
                gestureSeekTargetMs = Math.max(0L, Math.min(durationMs, cur + offset));
                String sign = offset >= 0 ? "+" : "";
                showGestureHud(formatMs(gestureSeekTargetMs) + " (" + sign + (offset / 1000L) + "s)");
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
            mainHandler.postDelayed(new Runnable() {
                @Override public void run() { gesturePill.setVisibility(GONE); }
            }, 650);
            return true;
        }
        return true;
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        int w = right - left;
        int h = bottom - top;
        boolean compact = (w < dp(320) || h < dp(200));
        float sp = compact ? 8.2f : 9.5f;
        int padH = compact ? dp(4) : dp(5);
        int padV = compact ? dp(2) : dp(2);
        TextView[] all = {btnPin, btnDecoder, btnAudioTrack, btnSub, btnSpeed, btnZoomOut, btnZoomIn, btnSnap, btnFloat,
                btnPlayPause, btnRew, btnFwd, btnAspect, btnLoop, btnLock};
        for (TextView b : all) {
            if (b != null) {
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
                b.setPadding(padH, padV, padH, padV);
            }
        }
        if (subtitleView != null) {
            FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) subtitleView.getLayoutParams();
            slp.bottomMargin = compact ? dp(42) : dp(56);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 10.5f : 12.5f);
            subtitleView.setLayoutParams(slp);
        }
        applySurfaceAspect();
    }

    public void setSuppressedByOverlay(boolean suppressed) {
        suppressedByOverlay = suppressed;
        setAlpha(suppressed ? 0f : 1f);
        setClickable(!suppressed);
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
        if (changed) setLayoutParams(lp);
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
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
        }
    }

    public void loadMedia(final String mediaKey, final String sourcePath, final String mimeType,
                          final String title, final boolean isAudio, final long resumeMs,
                          final String mode, final boolean swAud, final boolean isPinned,
                          final boolean isFloating, final float speedVal) {
        loadGeneration++;
        pendingResolvedMedia = null;
        awaitingSurfaceStart = false;
        releasePlayer();
        currentKey = mediaKey == null ? "" : mediaKey;
        currentSource = sourcePath == null ? "" : sourcePath;
        currentMime = mimeType == null ? "" : mimeType;
        currentTitle = TextUtils.isEmpty(title) ? "Media" : title;
        audioOnly = isAudio;
        pendingResumeMs = Math.max(0L, resumeMs);
        decoderMode = TextUtils.isEmpty(mode) ? "HW" : mode.toUpperCase(Locale.ROOT);
        pinned = isPinned;
        floating = isFloating;
        playSpeed = speedVal > 0.1f ? speedVal : 1.0f;
        userZoom = 1.0f;
        didFallbackResolve = false;
        internalTimedText = "";
        durationMs = 0L;
        while (audioTracksJson.length() > 0) audioTracksJson.remove(0);
        while (internalSubTracksJson.length() > 0) internalSubTracksJson.remove(0);

        btnDecoder.setText(decoderMode);
        btnSpeed.setText(formatSpeed(playSpeed));
        btnZoomOut.setVisibility(audioOnly ? GONE : VISIBLE);
        btnZoomIn.setVisibility(audioOnly ? GONE : VISIBLE);
        btnSnap.setVisibility(audioOnly ? GONE : VISIBLE);
        btnAspect.setVisibility(audioOnly ? GONE : VISIBLE);
        syncAllHudHighlights();

        audioStageBadge.setVisibility(audioOnly ? VISIBLE : GONE);
        textureView.setVisibility(audioOnly ? INVISIBLE : VISIBLE);
        if (audioOnly) {
            audioTitleView.setText(currentTitle);
            audioMetaView.setText(decoderMode + " • Native Audio");
        }
        syncWindowBrightness();
        setHudVisible(true);
        startPlaybackAsync();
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
                            if (!audioOnly && (renderSurface == null || !renderSurface.isValid() || getWidth() <= 4 || getHeight() <= 4)) {
                                if (renderSurface == null && textureView != null && textureView.isAvailable()) {
                                    SurfaceTexture st = textureView.getSurfaceTexture();
                                    if (st != null) renderSurface = new Surface(st);
                                }
                            }
                            if (!audioOnly && (renderSurface == null || !renderSurface.isValid() || getWidth() <= 4 || getHeight() <= 4)) {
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
        if (audioOnly || (renderSurface != null && renderSurface.isValid() && getWidth() > 4 && getHeight() > 4)) {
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
        if ("HW+".equals(decoderMode) || "SW".equals(decoderMode)) {
            startExtractorEngine(rm, "SW".equals(decoderMode));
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
                    videoW = w; videoH = h; applySurfaceAspect();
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
                    catalogMediaPlayerTracks(p);
                    if (pendingResumeMs > 800 && pendingResumeMs < durationMs - 1500) {
                        p.seekTo((int) pendingResumeMs);
                    }
                    applySpeedInternal(playSpeed, true);
                    p.start();
                    btnPlayPause.setText("\u23F8");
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
                        btnPlayPause.setText("\u25B6");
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

    private void startExtractorEngine(ResolvedMedia rm, boolean forceSw) {
        if (rm.localPath == null) {
            if (!didFallbackResolve) {
                didFallbackResolve = true;
                startPlaybackAsync();
            }
            return;
        }
        codecEngine = new ExtractorCodecEngine(rm.localPath, audioOnly ? null : renderSurface, forceSw, selectedAudioTrack);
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
        syncBtnHighlight(btnDecoder, !"HW".equals(m));
        if (audioOnly) audioMetaView.setText(decoderMode + " • Native Audio");
        if ((changed || forceReload) && !TextUtils.isEmpty(currentSource)) {
            long resumeAt = getCurrentPositionSafe();
            releasePlayer();
            pendingResumeMs = resumeAt;
            didFallbackResolve = false;
            startPlaybackAsync();
        }
    }

    public void setSwAudio(boolean enabled) {
        // Default native audio pipeline used; no cosmetic boost.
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
                btnPlayPause.setText("\u25B6");
                syncBtnHighlight(btnPlayPause, false);
                emitAction("state-changed", null);
            } else {
                hwPlayer.start();
                btnPlayPause.setText("\u23F8");
                syncBtnHighlight(btnPlayPause, true);
                emitAction("state-changed", null);
            }
        } else if (codecEngine != null) {
            boolean nowPlaying = codecEngine.togglePause();
            btnPlayPause.setText(nowPlaying ? "\u23F8" : "\u25B6");
            syncBtnHighlight(btnPlayPause, nowPlaying);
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
        updateProgressAndSubtitles();
    }

    private void cycleSpeed() {
        float[] vals = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        int next = 0;
        for (int i = 0; i < vals.length; i++) {
            if (Math.abs(playSpeed - vals[i]) < 0.05f) { next = (i + 1) % vals.length; break; }
        }
        applySpeedInternal(vals[next], true);
        showGestureHud("Speed " + formatSpeed(playSpeed));
    }

    public void setSpeed(float s) {
        applySpeedInternal(s, true);
    }

    private void applySpeedInternal(float s, boolean updateBtn) {
        playSpeed = Math.max(0.25f, Math.min(3.0f, s));
        if (updateBtn && btnSpeed != null) {
            btnSpeed.setText(formatSpeed(playSpeed));
            syncBtnHighlight(btnSpeed, Math.abs(playSpeed - 1.0f) > 0.05f);
        }
        if (hwPlayer != null && hwPrepared && Build.VERSION.SDK_INT >= 23) {
            try {
                boolean wasPlaying = isPlayingSafe();
                hwPlayer.setPlaybackParams(hwPlayer.getPlaybackParams().setSpeed(playSpeed));
                if (!wasPlaying && hwPlayer.isPlaying()) hwPlayer.pause();
            } catch (Exception ignored) { }
        } else if (codecEngine != null) {
            codecEngine.setSpeed(playSpeed);
        }
    }

    private void adjustZoom(float delta) {
        userZoom = Math.max(0.5f, Math.min(3.0f, userZoom + delta));
        if (Math.abs(userZoom - 1.0f) < 0.06f) userZoom = 1.0f;
        applySurfaceAspect();
        syncBtnHighlight(btnZoomOut, userZoom < 0.98f);
        syncBtnHighlight(btnZoomIn, userZoom > 1.02f);
        showGestureHud("Zoom " + Math.round(userZoom * 100f) + "%");
    }

    private void captureVideoSnapshot() {
        if (audioOnly || textureView == null || !textureView.isAvailable()) {
            showGestureHud("No video frame");
            return;
        }
        final Bitmap snap = textureView.getBitmap();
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
                            showGestureHud("\uD83D\uDCF7 Captured");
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

    private void cycleAspect() {
        aspectMode = (aspectMode + 1) % 3;
        String[] labels = {"\u26F6", "\u26F6 Crop", "\u26F6 Full"};
        String[] fullNames = {"Fit", "Crop", "Stretch"};
        btnAspect.setText(labels[aspectMode]);
        syncBtnHighlight(btnAspect, aspectMode != 0);
        applySurfaceAspect();
        showGestureHud(fullNames[aspectMode]);
    }

    private void setLocked(boolean lock) {
        locked = lock;
        if (lock) {
            setHudVisible(false);
            unlockCornerBtn.setVisibility(VISIBLE);
            showGestureHud("Locked");
        } else {
            unlockCornerBtn.setVisibility(GONE);
            setHudVisible(true);
            showGestureHud("Unlocked");
        }
    }

    private void setHudVisible(boolean v) {
        hudVisible = v && !locked;
        topStrip.setVisibility(hudVisible ? VISIBLE : GONE);
        bottomStrip.setVisibility(hudVisible ? VISIBLE : GONE);
        if (hudVisible) scheduleAutoHide();
        else mainHandler.removeCallbacks(hideHudTask);
    }

    private void scheduleAutoHide() {
        mainHandler.removeCallbacks(hideHudTask);
        if (isPlayingSafe() && !userSeeking && !locked) {
            mainHandler.postDelayed(hideHudTask, 3200);
        }
    }

    private void showGestureHud(String msg) {
        if (gestureTextView == null || gesturePill == null) return;
        gestureTextView.setText(msg);
        gesturePill.setVisibility(VISIBLE);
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
        if (textureView == null || audioOnly) return;
        int vw = getWidth(), vh = getHeight();
        if (vw <= 4 || vh <= 4) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) textureView.getLayoutParams();
        if (lp == null) lp = new FrameLayout.LayoutParams(vw, vh, Gravity.CENTER);
        if (videoW <= 0 || videoH <= 0 || aspectMode == 2) {
            if (lp.width != vw || lp.height != vh) {
                lp.width = vw;
                lp.height = vh;
                lp.gravity = Gravity.CENTER;
                textureView.setLayoutParams(lp);
            }
            textureView.setTransform(new Matrix());
            return;
        }
        float vRatio = (float) videoW / (float) videoH;
        float sRatio = (float) vw / (float) vh;
        int targetW, targetH;
        if (aspectMode == 0) { // Fit
            if (vRatio > sRatio) { targetW = vw; targetH = Math.max(2, Math.round(vw / vRatio)); }
            else { targetH = vh; targetW = Math.max(2, Math.round(vh * vRatio)); }
        } else { // Crop
            if (vRatio < sRatio) { targetW = vw; targetH = Math.max(2, Math.round(vw / vRatio)); }
            else { targetH = vh; targetW = Math.max(2, Math.round(vh * vRatio)); }
        }
        if (lp.width != targetW || lp.height != targetH) {
            lp.width = targetW;
            lp.height = targetH;
            lp.gravity = Gravity.CENTER;
            textureView.setLayoutParams(lp);
        }
        textureView.setTransform(new Matrix());
        textureView.setPivotX(targetW * 0.5f);
        textureView.setPivotY(targetH * 0.5f);
        textureView.setScaleX(userZoom);
        textureView.setScaleY(userZoom);
    }

    public void releasePlayer() {
        mainHandler.removeCallbacks(progressTask);
        mainHandler.removeCallbacks(hideHudTask);
        mainHandler.removeCallbacks(longPressBoostTask);
        hwPrepared = false;
        if (hwPlayer != null) {
            try { hwPlayer.stop(); } catch (Exception ignored) { }
            try { hwPlayer.release(); } catch (Exception ignored) { }
            hwPlayer = null;
        }
        if (codecEngine != null) {
            codecEngine.stopAndRelease();
            codecEngine = null;
        }
        syncWindowBrightness();
    }

    public void destroyCompletely() {
        releasePlayer();
        if (tempSeekFile != null) {
            try { tempSeekFile.delete(); } catch (Exception ignored) { }
            tempSeekFile = null;
        }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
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
        applySurfaceAspect();
        maybeLaunchAwaitingSurface();
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        if (hwPlayer != null) {
            try { hwPlayer.setSurface(null); } catch (Exception ignored) { }
        }
        if (renderSurface != null) {
            renderSurface.release();
            renderSurface = null;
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
        private final boolean forceSwCodec;
        private final int preferredAudioIdx;
        private volatile boolean stopFlag = false;
        private volatile boolean paused = false;
        private volatile boolean loop = false;
        private volatile boolean boostSwAudio = false;
        private volatile float speed = 1.0f;
        private volatile long basePosMs = 0L;
        private volatile long seekRequestMs = -1L;
        private volatile long videoSeekPendingMs = -1L;
        private final Object pauseLock = new Object();
        private volatile long audioClockMs = 0L;
        private Thread audioThread;
        private Thread videoThread;
        private int videoTrackIdx = -1;
        private int audioTrackIdx = -1;

        ExtractorCodecEngine(String path, Surface surface, boolean sw, int audTrackIdx) {
            this.filePath = path;
            this.outSurface = surface;
            this.forceSwCodec = sw;
            this.preferredAudioIdx = audTrackIdx;
        }

        void attachSurface(Surface s) {
            this.outSurface = s;
            if (!stopFlag && !audioOnly && videoTrackIdx >= 0 && videoThread == null && s != null && s.isValid()) {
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
            this.boostSwAudio = false;
            new Thread(new Runnable() {
                @Override public void run() {
                    probeAndLaunch(startMs);
                }
            }, "mt-codec-init").start();
        }

        private void probeAndLaunch(long startMs) {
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
                        if (fmt.containsKey(MediaFormat.KEY_WIDTH)) videoW = fmt.getInteger(MediaFormat.KEY_WIDTH);
                        if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) videoH = fmt.getInteger(MediaFormat.KEY_HEIGHT);
                    } else if (mime.startsWith("audio/")) {
                        audList.add(i);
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
                        isBufferingOrPreparing = false;
                        if (callback != null) callback.onError("Extractor failed: " + e.getMessage());
                    }
                });
                return;
            }

            mainHandler.post(new Runnable() {
                @Override public void run() {
                    isBufferingOrPreparing = false;
                    applySurfaceAspect();
                    notifyTracksReady();
                    btnPlayPause.setText("\u23F8");
                    syncBtnHighlight(btnPlayPause, true);
                    emitAction("state-changed", null);
                    mainHandler.removeCallbacks(progressTask);
                    mainHandler.post(progressTask);
                    scheduleAutoHide();
                }
            });

            if (audioTrackIdx >= 0) {
                audioThread = new Thread(new Runnable() {
                    @Override public void run() { runAudioLoop(startMs); }
                }, "mt-sw-audio");
                audioThread.start();
            }
            if (videoTrackIdx >= 0 && outSurface != null) {
                videoThread = new Thread(new Runnable() {
                    @Override public void run() { runVideoLoop(startMs); }
                }, "mt-codec-video");
                videoThread.start();
            }
        }

        private MediaCodec createBestCodec(String mime, boolean preferSoftware) throws Exception {
            if (preferSoftware && Build.VERSION.SDK_INT >= 21) {
                MediaCodecList list = new MediaCodecList(MediaCodecList.ALL_CODECS);
                for (MediaCodecInfo info : list.getCodecInfos()) {
                    if (info.isEncoder()) continue;
                    boolean isSw = (Build.VERSION.SDK_INT >= 29) ? info.isSoftwareOnly()
                            : (info.getName().startsWith("OMX.google.") || info.getName().startsWith("c2.android."));
                    if (!isSw) continue;
                    for (String t : info.getSupportedTypes()) {
                        if (t.equalsIgnoreCase(mime)) {
                            return MediaCodec.createByCodecName(info.getName());
                        }
                    }
                }
            }
            return MediaCodec.createDecoderByType(mime);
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
                track.play();
                dec = createBestCodec(mime, forceSwCodec);
                dec.configure(fmt, null, null, 0);
                dec.start();
                if (initialSeekMs > 0) ex.seekTo(initialSeekMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                audioClockMs = initialSeekMs;

                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean eos = false;
                float lastSpd = -1f;
                while (!stopFlag) {
                    synchronized (pauseLock) {
                        while (paused && !stopFlag) {
                            try { pauseLock.wait(100); } catch (InterruptedException ignored) { }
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
                        eos = false;
                    }
                    if (Math.abs(lastSpd - speed) > 0.02f) {
                        lastSpd = speed;
                        try {
                            if (Build.VERSION.SDK_INT >= 23) track.setPlaybackParams(track.getPlaybackParams().setSpeed(lastSpd));
                            else track.setPlaybackRate(Math.round(sampleRate * lastSpd));
                        } catch (Exception ignored) { }
                    }
                    if (!eos) {
                        int inIdx = dec.dequeueInputBuffer(8000);
                        if (inIdx >= 0) {
                            ByteBuffer buf = getInputBuf(dec, inIdx);
                            int sampleSz = ex.readSampleData(buf, 0);
                            if (sampleSz < 0) {
                                dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                eos = true;
                            } else {
                                long ptsUs = ex.getSampleTime();
                                dec.queueInputBuffer(inIdx, 0, sampleSz, ptsUs, 0);
                                ex.advance();
                            }
                        }
                    }
                    int outIdx = dec.dequeueOutputBuffer(info, 8000);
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
                                        btnPlayPause.setText("\u25B6");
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
                dec = createBestCodec(mime, forceSwCodec);
                dec.configure(fmt, outSurface, null, 0);
                dec.start();
                if (initialSeekMs > 0) ex.seekTo(initialSeekMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);

                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean eos = false;
                long lastVideoSyncMs = -1L;
                long startWallMs = System.currentTimeMillis();
                long startPtsMs = initialSeekMs;
                while (!stopFlag) {
                    synchronized (pauseLock) {
                        while (paused && !stopFlag) {
                            try { pauseLock.wait(80); } catch (InterruptedException ignored) { }
                            startWallMs = System.currentTimeMillis();
                            startPtsMs = audioTrackIdx >= 0 ? audioClockMs : lastVideoSyncMs;
                        }
                    }
                    if (stopFlag) break;
                    long vSeek = videoSeekPendingMs;
                    if (vSeek >= 0) {
                        videoSeekPendingMs = -1L;
                        ex.seekTo(vSeek * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        dec.flush();
                        startWallMs = System.currentTimeMillis();
                        startPtsMs = vSeek;
                        eos = false;
                    } else if (audioTrackIdx >= 0 && Math.abs(audioClockMs - lastVideoSyncMs) > 900 && lastVideoSyncMs >= 0) {
                        ex.seekTo(audioClockMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        dec.flush();
                        eos = false;
                    }
                    if (!eos) {
                        int inIdx = dec.dequeueInputBuffer(8000);
                        if (inIdx >= 0) {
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
                    }
                    int outIdx = dec.dequeueOutputBuffer(info, 8000);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat vOutFmt = dec.getOutputFormat();
                        if (vOutFmt.containsKey(MediaFormat.KEY_WIDTH)) videoW = vOutFmt.getInteger(MediaFormat.KEY_WIDTH);
                        if (vOutFmt.containsKey(MediaFormat.KEY_HEIGHT)) videoH = vOutFmt.getInteger(MediaFormat.KEY_HEIGHT);
                        mainHandler.post(new Runnable() {
                            @Override public void run() { applySurfaceAspect(); }
                        });
                    } else if (outIdx >= 0) {
                        long ptsMs = info.presentationTimeUs / 1000L;
                        lastVideoSyncMs = ptsMs;
                        if (audioTrackIdx < 0) {
                            long elapsed = Math.round((System.currentTimeMillis() - startWallMs) * speed);
                            audioClockMs = startPtsMs + elapsed;
                        }
                        while (!stopFlag && !paused && ptsMs > audioClockMs + 15) {
                            try { Thread.sleep(Math.min(25, Math.max(4, (ptsMs - audioClockMs) / 2))); } catch (InterruptedException ignored) { }
                            if (audioTrackIdx < 0) {
                                audioClockMs = startPtsMs + Math.round((System.currentTimeMillis() - startWallMs) * speed);
                            }
                        }
                        boolean drop = (ptsMs < audioClockMs - 140);
                        dec.releaseOutputBuffer(outIdx, !drop && outSurface != null && outSurface.isValid());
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
        }
        void setSpeed(float s) { speed = s; }
        void setLooping(boolean l) { loop = l; }

        void stopAndRelease() {
            stopFlag = true;
            paused = false;
            synchronized (pauseLock) { pauseLock.notifyAll(); }
            if (audioThread != null) try { audioThread.join(250); } catch (Exception ignored) { }
            if (videoThread != null) try { videoThread.join(250); } catch (Exception ignored) { }
        }
    }
}
