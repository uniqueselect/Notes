package com.unique.select.notes;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Sticky Foreground Service (API 19-37, specialUse) backing the Quick Capture Notification Tile.
 * Keeps Quick Capture alive and immediately responsive when MainActivity is closed, backgrounded,
 * or swiped away from Recents, and handles Notification RemoteInput & action buttons directly via
 * PendingIntent.getForegroundService() without opening the app.
 */
public final class NoteCaptureService extends Service {
    static final String ACTION_SYNC_SERVICE = "com.unique.select.notes.SYNC_CAPTURE_SERVICE";
    private static final int REQ_TASK_RESTART = 8891;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static volatile boolean insideCommand = false;

    static boolean isInsideCommand() {
        return insideCommand;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Must enter foreground immediately on API 26+ before checking stop conditions
        Notification initNotif = NoteNotificationHelper.buildQuickNotification(this);
        beginForegroundCompat(initNotif);

        insideCommand = true;
        try {
            if (intent != null && intent.getAction() != null && !ACTION_SYNC_SERVICE.equals(intent.getAction())) {
                NoteNotificationHelper.handleCaptureIntent(this, intent);
            }
        } finally {
            insideCommand = false;
        }

        if (!NoteNotificationHelper.isQuickEnabled(this) || NotesStealthManager.isWidgetsSuppressed(this)) {
            stopForegroundCompat();
            NoteNotificationHelper.cancelCaptureNotificationDirect(this);
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification fresh = NoteNotificationHelper.buildQuickNotification(this);
        beginForegroundCompat(fresh);
        NotesWidgetStorage.updateAllWidgets(this);
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        if (!NoteNotificationHelper.isQuickEnabled(this) || NotesStealthManager.isWidgetsSuppressed(this)) {
            return;
        }
        // Keep notification visible even if OEM kills service on Recents swipe, and schedule wake check
        NoteNotificationHelper.postQuickNotificationDirect(this);
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                Intent in = new Intent(this, NoteReminderReceiver.class)
                        .setPackage(getPackageName())
                        .setAction(NoteNotificationHelper.ACTION_REPOST_QUICK);
                int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
                PendingIntent pi = PendingIntent.getBroadcast(this, REQ_TASK_RESTART, in, piFlags);
                am.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 650L, pi);
            }
        } catch (Exception ignored) { }
    }

    private void beginForegroundCompat(Notification notif) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NoteNotificationHelper.ID_QUICK, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NoteNotificationHelper.ID_QUICK, notif);
        }
    }

    @SuppressWarnings("deprecation")
    private void stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
    }

    static void startOrStop(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (!NoteNotificationHelper.isQuickEnabled(app) || NotesStealthManager.isWidgetsSuppressed(app)) {
            try { app.stopService(new Intent(app, NoteCaptureService.class)); } catch (Exception ignored) { }
            NoteNotificationHelper.cancelCaptureNotificationDirect(app);
            return;
        }
        NoteNotificationHelper.ensureChannels(app);
        Intent svc = new Intent(app, NoteCaptureService.class).setAction(ACTION_SYNC_SERVICE);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(svc);
            } else {
                app.startService(svc);
            }
        } catch (RuntimeException fgsBlockedInBg) {
            // Android 12+ background FGS restriction fallback (e.g. BOOT_COMPLETED before app opened):
            // post notification via NotificationManager; its PendingIntent.getForegroundService buttons
            // carry an official Notification exemption to launch NoteCaptureService when interacted with.
            NoteNotificationHelper.postQuickNotificationDirect(app);
        }
    }
}
