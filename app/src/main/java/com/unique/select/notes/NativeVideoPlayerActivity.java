package com.unique.select.notes;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

/**
 * Lightweight, hardware-accelerated gesture-driven native video player.
 * Supports content:// URIs, device files, and internal attachments across
 * Android hardware codecs without WebView restrictions.
 */
public final class NativeVideoPlayerActivity extends Activity implements SurfaceHolder.Callback {
    static final String EXTRA_URI = "video_uri";
    static final String EXTRA_PATH = "video_path";
    static final String EXTRA_MIME = "video_mime";
    static final String EXTRA_TITLE = "video_title";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout rootLayout;
    private SurfaceView surfaceView;
    private LinearLayout topHud;
    private LinearLayout bottomHud;
    private TextView badgeOverlay;
    private TextView unlockCornerBtn;
    private TextView playPauseBtn;
    private TextView speedBtn;
    private TextView aspectBtn;
    private TextView loopBtn;
    private TextView muteBtn;
    private TextView timeCurView;
    private TextView timeDurView;
    private SeekBar seekBar;

    private MediaPlayer mediaPlayer;
    private SurfaceHolder activeHolder;
    private String srcPath = "";
    private String srcMime = "video/*";
    private String titleTxt = "Video";
    private Uri contentUri;

    private int videoW = 0;
    private int videoH = 0;
    private int aspectMode = 0; // 0 = Fit, 1 = Fill/Crop, 2 = Stretch
    private float playSpeed = 1.0f;
    private boolean muted = false;
    private boolean looping = false;
    private boolean hudVisible = true;
    private boolean screenLocked = false;
    private boolean prepared = false;
    private boolean userSeeking = false;
    private boolean landscapeMode = false;

    private final Runnable hideHudTask = new Runnable() {
        @Override public void run() {
            if (prepared && mediaPlayer != null && isPlayingSafe()) setHudVisible(false);
        }
    };

    private final Runnable progressTask = new Runnable() {
        @Override public void run() {
            updateProgressUi();
            handler.postDelayed(this, 350);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);

        Intent it = getIntent();
        if (it != null) {
            String rawU = it.getStringExtra(EXTRA_URI);
            if (rawU != null && !rawU.isEmpty()) contentUri = Uri.parse(rawU);
            if (it.hasExtra(EXTRA_PATH)) srcPath = it.getStringExtra(EXTRA_PATH);
            if (it.hasExtra(EXTRA_MIME) && it.getStringExtra(EXTRA_MIME) != null) srcMime = it.getStringExtra(EXTRA_MIME);
            if (it.hasExtra(EXTRA_TITLE) && it.getStringExtra(EXTRA_TITLE) != null) titleTxt = it.getStringExtra(EXTRA_TITLE);
        }
        if ((srcPath != null && srcPath.startsWith("content://")) && contentUri == null) {
            contentUri = Uri.parse(srcPath);
        }

        buildUi();
        handler.post(progressTask);
    }

    private void buildUi() {
        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.BLACK);

        surfaceView = new SurfaceView(this);
        FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        rootLayout.addView(surfaceView, sLp);
        surfaceView.getHolder().addCallback(this);

        // Top Translucent HUD (Back + Title + Speed indicator)
        topHud = new LinearLayout(this);
        topHud.setOrientation(LinearLayout.HORIZONTAL);
        topHud.setGravity(Gravity.CENTER_VERTICAL);
        topHud.setBackgroundColor(Color.argb(175, 6, 15, 28));
        int p10 = dp(10);
        topHud.setPadding(p10, p10, p10, p10);

        TextView backBtn = makePill("‹ Back", false);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        topHud.addView(backBtn);

        TextView titleView = new TextView(this);
        titleView.setText(titleTxt);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(14);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setSingleLine(true);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dp(10), 0, dp(8), 0);
        topHud.addView(titleView, tLp);

        TextView rotBtn = makePill("Rotate", false);
        rotBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                landscapeMode = !landscapeMode;
                setRequestedOrientation(landscapeMode
                        ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                scheduleAutoHide();
            }
        });
        topHud.addView(rotBtn);

        rootLayout.addView(topHud, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Center Gesture / Seek / Volume / Brightness Badge
        badgeOverlay = new TextView(this);
        badgeOverlay.setTextColor(Color.WHITE);
        badgeOverlay.setTextSize(16);
        badgeOverlay.setTypeface(null, Typeface.BOLD);
        badgeOverlay.setPadding(dp(16), dp(9), dp(16), dp(9));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(Color.argb(200, 10, 26, 48));
        badgeBg.setStroke(dp(1), Color.rgb(56, 189, 248));
        badgeBg.setCornerRadius(dp(12));
        badgeOverlay.setBackground(badgeBg);
        badgeOverlay.setVisibility(View.GONE);
        FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        rootLayout.addView(badgeOverlay, bLp);

        // Corner Unlock Pill when Screen Lock is enabled
        unlockCornerBtn = makePill("🔓 Unlock Screen", true);
        unlockCornerBtn.setVisibility(View.GONE);
        unlockCornerBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                screenLocked = false;
                unlockCornerBtn.setVisibility(View.GONE);
                setHudVisible(true);
                showBadge("Screen Unlocked");
            }
        });
        FrameLayout.LayoutParams uLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        uLp.setMargins(dp(12), dp(12), dp(12), dp(12));
        rootLayout.addView(unlockCornerBtn, uLp);

        // Bottom Translucent Theatre Control Bar
        bottomHud = new LinearLayout(this);
        bottomHud.setOrientation(LinearLayout.VERTICAL);
        bottomHud.setBackgroundColor(Color.argb(190, 6, 15, 28));
        bottomHud.setPadding(dp(10), dp(6), dp(10), dp(10));

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        timeCurView = new TextView(this);
        timeCurView.setText("00:00");
        timeCurView.setTextColor(Color.rgb(186, 230, 253));
        timeCurView.setTextSize(11);
        timeDurView = new TextView(this);
        timeDurView.setText("00:00");
        timeDurView.setTextColor(Color.rgb(186, 230, 253));
        timeDurView.setTextSize(11);

        seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && prepared && mediaPlayer != null) {
                    int dur = mediaPlayer.getDuration();
                    if (dur > 0) {
                        int tgt = (int) ((dur * (long) progress) / 1000L);
                        timeCurView.setText(formatMs(tgt));
                    }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { userSeeking = true; handler.removeCallbacks(hideHudTask); }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                userSeeking = false;
                if (prepared && mediaPlayer != null) {
                    int dur = mediaPlayer.getDuration();
                    if (dur > 0) mediaPlayer.seekTo((int) ((dur * (long) sb.getProgress()) / 1000L));
                }
                scheduleAutoHide();
            }
        });
        timeRow.addView(timeCurView);
        LinearLayout.LayoutParams skLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        skLp.setMargins(dp(8), 0, dp(8), 0);
        timeRow.addView(seekBar, skLp);
        timeRow.addView(timeDurView);
        bottomHud.addView(timeRow);

        LinearLayout ctrlRow = new LinearLayout(this);
        ctrlRow.setOrientation(LinearLayout.HORIZONTAL);
        ctrlRow.setGravity(Gravity.CENTER);
        ctrlRow.setPadding(0, dp(6), 0, 0);

        TextView rewBtn = makePill("« 10s", false);
        rewBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { seekDelta(-10000); scheduleAutoHide(); }
        });
        playPauseBtn = makePill("Pause", true);
        playPauseBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlayPause(); scheduleAutoHide(); }
        });
        TextView fwdBtn = makePill("10s »", false);
        fwdBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { seekDelta(10000); scheduleAutoHide(); }
        });
        speedBtn = makePill("1.0x", false);
        speedBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleSpeed(); scheduleAutoHide(); }
        });
        aspectBtn = makePill("Fit", false);
        aspectBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleAspect(); scheduleAutoHide(); }
        });
        muteBtn = makePill("Sound", false);
        muteBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleMute(); scheduleAutoHide(); }
        });
        loopBtn = makePill("Loop", false);
        loopBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleLoop(); scheduleAutoHide(); }
        });
        TextView lockBtn = makePill("Lock", false);
        lockBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                screenLocked = true;
                setHudVisible(false);
                unlockCornerBtn.setVisibility(View.VISIBLE);
                showBadge("Touch Locked");
            }
        });

        addSpaced(ctrlRow, rewBtn);
        addSpaced(ctrlRow, playPauseBtn);
        addSpaced(ctrlRow, fwdBtn);
        addSpaced(ctrlRow, speedBtn);
        addSpaced(ctrlRow, aspectBtn);
        addSpaced(ctrlRow, muteBtn);
        addSpaced(ctrlRow, loopBtn);
        addSpaced(ctrlRow, lockBtn);

        bottomHud.addView(ctrlRow);
        rootLayout.addView(bottomHud, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        wireTheatreGestures();
        setContentView(rootLayout);
    }

    private void addSpaced(LinearLayout row, View child) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(2), 0, dp(2), 0);
        row.addView(child, lp);
    }

    private TextView makePill(String txt, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(txt);
        tv.setTextColor(primary ? Color.rgb(4, 21, 39) : Color.rgb(224, 242, 254));
        tv.setTextSize(11);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(8), dp(6), dp(8), dp(6));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(8));
        gd.setColor(primary ? Color.rgb(56, 189, 248) : Color.argb(190, 20, 42, 72));
        gd.setStroke(dp(1), primary ? Color.WHITE : Color.argb(140, 125, 211, 252));
        tv.setBackground(gd);
        return tv;
    }

    private boolean retriedLocalCache = false;

    private void wireTheatreGestures() {
        surfaceView.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY, lastX, lastY;
            long lastTapAt = 0L;
            int touchMode = 0; // 0 = tap, 1 = horiz seek, 2 = bright, 3 = vol
            float startBright = 0.5f;
            int startVol = 0, maxVol = 1;
            int startPos = 0;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (screenLocked) {
                    if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                        unlockCornerBtn.setVisibility(View.VISIBLE);
                        showBadge("Screen Locked");
                    }
                    return true;
                }
                int w = Math.max(1, v.getWidth()), h = Math.max(1, v.getHeight());
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = lastX = ev.getX();
                        downY = lastY = ev.getY();
                        touchMode = 0;
                        WindowManager.LayoutParams wlp = getWindow().getAttributes();
                        startBright = wlp.screenBrightness < 0 ? 0.5f : wlp.screenBrightness;
                        if (am != null) {
                            maxVol = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                            startVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                        }
                        startPos = (prepared && mediaPlayer != null) ? Math.max(0, mediaPlayer.getCurrentPosition()) : 0;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = ev.getX() - downX;
                        float dy = ev.getY() - downY;
                        if (touchMode == 0 && (Math.abs(dx) > dp(18) || Math.abs(dy) > dp(18))) {
                            if (Math.abs(dx) > Math.abs(dy)) touchMode = 1;
                            else touchMode = (downX < w * 0.5f) ? 2 : 3;
                        }
                        if (touchMode == 1 && prepared && mediaPlayer != null) {
                            int dur = Math.max(1, mediaPlayer.getDuration());
                            int deltaMs = (int) ((dx / w) * Math.min(dur, 180000));
                            int target = Math.max(0, Math.min(dur, startPos + deltaMs));
                            showBadge((deltaMs >= 0 ? "+" : "") + (deltaMs / 1000) + "s · " + formatMs(target));
                            lastX = ev.getX();
                        } else if (touchMode == 2) {
                            float nextB = Math.max(0.05f, Math.min(1.0f, startBright - (dy / h) * 1.15f));
                            WindowManager.LayoutParams lp = getWindow().getAttributes();
                            lp.screenBrightness = nextB;
                            getWindow().setAttributes(lp);
                            showBadge("Brightness " + Math.round(nextB * 100) + "%");
                        } else if (touchMode == 3 && am != null) {
                            int nextV = Math.max(0, Math.min(maxVol, startVol - Math.round((dy / h) * maxVol * 1.3f)));
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, nextV, 0);
                            showBadge("Volume " + Math.round((nextV * 100f) / maxVol) + "%");
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (touchMode == 1 && prepared && mediaPlayer != null) {
                            float fdx = ev.getX() - downX;
                            int dur = Math.max(1, mediaPlayer.getDuration());
                            int deltaMs = (int) ((fdx / w) * Math.min(dur, 180000));
                            int target = Math.max(0, Math.min(dur, startPos + deltaMs));
                            mediaPlayer.seekTo(target);
                            updateProgressUi();
                        } else if (touchMode == 0) {
                            long now = System.currentTimeMillis();
                            if (now - lastTapAt < 280) {
                                if (downX < w * 0.42f) seekDelta(-10000);
                                else if (downX > w * 0.58f) seekDelta(10000);
                                else togglePlayPause();
                                lastTapAt = 0L;
                            } else {
                                lastTapAt = now;
                                final float tx = downX;
                                handler.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (lastTapAt != 0L && System.currentTimeMillis() - lastTapAt >= 260) {
                                            lastTapAt = 0L;
                                            setHudVisible(!hudVisible);
                                            if (hudVisible) scheduleAutoHide();
                                        }
                                    }
                                }, 270);
                            }
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void showBadge(String msg) {
        badgeOverlay.setText(msg);
        badgeOverlay.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideBadgeTask);
        handler.postDelayed(hideBadgeTask, 950);
    }

    private final Runnable hideBadgeTask = new Runnable() {
        @Override public void run() { badgeOverlay.setVisibility(View.GONE); }
    };

    private void setHudVisible(boolean show) {
        hudVisible = show;
        int vis = (show && !screenLocked) ? View.VISIBLE : View.GONE;
        topHud.setVisibility(vis);
        bottomHud.setVisibility(vis);
    }

    private void scheduleAutoHide() {
        handler.removeCallbacks(hideHudTask);
        handler.postDelayed(hideHudTask, 2800);
    }

    private void seekDelta(int deltaMs) {
        if (!prepared || mediaPlayer == null) return;
        int dur = Math.max(0, mediaPlayer.getDuration());
        int next = Math.max(0, Math.min(dur, mediaPlayer.getCurrentPosition() + deltaMs));
        mediaPlayer.seekTo(next);
        showBadge((deltaMs >= 0 ? "+" : "") + (deltaMs / 1000) + "s · " + formatMs(next));
        updateProgressUi();
    }

    private void togglePlayPause() {
        if (!prepared || mediaPlayer == null) return;
        if (isPlayingSafe()) {
            mediaPlayer.pause();
            playPauseBtn.setText("Play");
            handler.removeCallbacks(hideHudTask);
        } else {
            mediaPlayer.start();
            playPauseBtn.setText("Pause");
            scheduleAutoHide();
        }
    }

    private void cycleSpeed() {
        if (Build.VERSION.SDK_INT < 23 || !prepared || mediaPlayer == null) {
            Toast.makeText(this, "Playback speed requires Android 6.0+", Toast.LENGTH_SHORT).show();
            return;
        }
        float[] opts = {0.5f, 1.0f, 1.25f, 1.5f, 2.0f};
        int nextIdx = 0;
        for (int i = 0; i < opts.length; i++) if (Math.abs(playSpeed - opts[i]) < 0.05f) { nextIdx = (i + 1) % opts.length; break; }
        playSpeed = opts[nextIdx];
        try {
            mediaPlayer.setPlaybackParams(mediaPlayer.getPlaybackParams().setSpeed(playSpeed));
            speedBtn.setText(playSpeed + "x");
            showBadge("Speed " + playSpeed + "x");
        } catch (Exception e) {
            Toast.makeText(this, "Speed adjustment unsupported for this stream.", Toast.LENGTH_SHORT).show();
        }
    }

    private void cycleAspect() {
        aspectMode = (aspectMode + 1) % 3;
        String[] labels = {"Fit", "Fill", "Stretch"};
        aspectBtn.setText(labels[aspectMode]);
        applySurfaceAspect();
        showBadge("Aspect: " + labels[aspectMode]);
    }

    private void toggleMute() {
        if (mediaPlayer == null) return;
        muted = !muted;
        float vol = muted ? 0f : 1f;
        mediaPlayer.setVolume(vol, vol);
        muteBtn.setText(muted ? "Muted" : "Sound");
        showBadge(muted ? "Muted" : "Sound On");
    }

    private void toggleLoop() {
        if (mediaPlayer == null) return;
        looping = !looping;
        mediaPlayer.setLooping(looping);
        loopBtn.setText(looping ? "Loop:ON" : "Loop");
        showBadge(looping ? "Loop On" : "Loop Off");
    }

    private void applySurfaceAspect() {
        if (surfaceView == null || rootLayout == null) return;
        int rw = rootLayout.getWidth(), rh = rootLayout.getHeight();
        if (rw <= 0 || rh <= 0 || videoW <= 0 || videoH <= 0) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surfaceView.getLayoutParams();
        if (aspectMode == 2) {
            lp.width = rw; lp.height = rh;
        } else {
            float vRatio = (float) videoW / (float) videoH;
            float sRatio = (float) rw / (float) rh;
            boolean fitWidth = (aspectMode == 0) ? (vRatio > sRatio) : (vRatio < sRatio);
            if (fitWidth) { lp.width = rw; lp.height = Math.round(rw / vRatio); }
            else { lp.height = rh; lp.width = Math.round(rh * vRatio); }
        }
        lp.gravity = Gravity.CENTER;
        surfaceView.setLayoutParams(lp);
    }

    private void updateProgressUi() {
        if (!prepared || mediaPlayer == null || userSeeking) return;
        try {
            int pos = Math.max(0, mediaPlayer.getCurrentPosition());
            int dur = Math.max(0, mediaPlayer.getDuration());
            timeCurView.setText(formatMs(pos));
            timeDurView.setText(formatMs(dur));
            if (dur > 0) seekBar.setProgress((int) ((pos * 1000L) / dur));
        } catch (Exception ignored) { }
    }

    private boolean isPlayingSafe() {
        try { return mediaPlayer != null && mediaPlayer.isPlaying(); } catch (Exception e) { return false; }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        activeHolder = holder;
        initPlayer();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        applySurfaceAspect();
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        activeHolder = null;
        releasePlayer();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        rootLayout.post(new Runnable() {
            @Override public void run() { applySurfaceAspect(); }
        });
    }

    private void initPlayer() {
        if (activeHolder == null || mediaPlayer != null) return;
        try {
            final MediaPlayer mp = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= 21) {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build());
            } else {
                mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            }
            if (!retriedLocalCache && contentUri != null && (srcPath == null || srcPath.isEmpty())) {
                // Attempt direct ParcelFileDescriptor first; if content:// fails or errors before prepare, retry from cached seekable file
                try {
                    mp.setDataSource(this, contentUri);
                } catch (Exception uriErr) {
                    File cached = NotesBridge.copyUriToMediaCacheStatic(this, contentUri, srcMime, titleTxt);
                    if (cached != null && cached.isFile() && cached.length() > 0) {
                        retriedLocalCache = true;
                        srcPath = cached.getAbsolutePath();
                        contentUri = null;
                        mp.setDataSource(srcPath);
                    } else {
                        throw uriErr;
                    }
                }
            } else if (srcPath != null && !srcPath.isEmpty()) {
                mp.setDataSource(srcPath);
            } else if (contentUri != null) {
                mp.setDataSource(this, contentUri);
            } else {
                throw new IllegalArgumentException("Video source is empty.");
            }
            mp.setDisplay(activeHolder);
            mp.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener() {
                @Override public void onVideoSizeChanged(MediaPlayer p, int w, int h) {
                    videoW = w; videoH = h; applySurfaceAspect();
                }
            });
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    prepared = true;
                    videoW = p.getVideoWidth();
                    videoH = p.getVideoHeight();
                    applySurfaceAspect();
                    p.start();
                    playPauseBtn.setText("Pause");
                    updateProgressUi();
                    scheduleAutoHide();
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) {
                    if (!looping) {
                        playPauseBtn.setText("Play");
                        setHudVisible(true);
                    }
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p, int what, int extra) {
                    if (!prepared && !retriedLocalCache && contentUri != null) {
                        retriedLocalCache = true;
                        final Uri uFail = contentUri;
                        releasePlayer();
                        new Thread(new Runnable() {
                            @Override public void run() {
                                final File cached = NotesBridge.copyUriToMediaCacheStatic(NativeVideoPlayerActivity.this, uFail, srcMime, titleTxt);
                                handler.post(new Runnable() {
                                    @Override public void run() {
                                        if (cached != null && cached.isFile() && cached.length() > 0 && activeHolder != null) {
                                            srcPath = cached.getAbsolutePath();
                                            contentUri = null;
                                            initPlayer();
                                        } else {
                                            Toast.makeText(NativeVideoPlayerActivity.this, "Cannot decode video stream cleanly.", Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                });
                            }
                        }).start();
                        return true;
                    }
                    Toast.makeText(NativeVideoPlayerActivity.this, "Codec unsupported natively; choose an external player.", Toast.LENGTH_SHORT).show();
                    fallbackExternal();
                    return true;
                }
            });
            mediaPlayer = mp;
            mp.prepareAsync();
        } catch (Exception e) {
            Toast.makeText(this, "Cannot decode video natively (" + e.getMessage() + ")", Toast.LENGTH_SHORT).show();
            fallbackExternal();
        }
    }

    private void fallbackExternal() {
        try {
            Uri u = contentUri != null ? contentUri : NativeFileProvider.exposeDeviceFile(this, new File(srcPath), true);
            Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(u, srcMime == null ? "video/*" : srcMime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(view, "Play video with"));
        } catch (Exception ignored) { }
        finish();
    }

    private void releasePlayer() {
        prepared = false;
        if (mediaPlayer != null) {
            try { mediaPlayer.stop(); } catch (Exception ignored) { }
            try { mediaPlayer.release(); } catch (Exception ignored) { }
            mediaPlayer = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isPlayingSafe()) {
            try { mediaPlayer.pause(); playPauseBtn.setText("Play"); } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static String formatMs(int ms) {
        int sec = Math.max(0, ms / 1000);
        int h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }
}
