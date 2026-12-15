package com.unique.select.notes;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/**
 * Platform Notification manager (API 19-37, zero AndroidX dependencies).
 * Supports Quick Capture (Title + Note inline RemoteInput on API 20+ and Activity capture fallback)
 * and individual pinned note notifications with Unpin actions.
 */
final class NoteNotificationHelper {
    static final String CHANNEL_QUICK = "usn_quick_capture";
    static final String CHANNEL_PINNED = "usn_pinned_notes";
    static final String ACTION_QUICK_TITLE = "com.unique.select.notes.QUICK_TITLE";
    static final String ACTION_QUICK_SAVE = "com.unique.select.notes.QUICK_SAVE";
    static final String ACTION_REPOST_QUICK = "com.unique.select.notes.REPOST_QUICK";
    static final String ACTION_UNPIN_NOTE = "com.unique.select.notes.UNPIN_NOTE_NOTIF";

    static final String EXTRA_TITLE = "note_title";
    static final String EXTRA_BODY = "note_body";
    static final String EXTRA_NOTE_ID = "note_id";

    static final int ID_QUICK = 4101;
    static final String PREFS = "usn_notif_state";
    static final String KEY_QUICK_ENABLED = "quick_enabled";
    static final String KEY_DRAFT_TITLE = "draft_title";
    static final String KEY_ACTIVE_PIN_IDS = "active_pin_ids";
    static final String KEY_PENDING_NOTES = "pending_quick_notes";
    static final String KEY_PENDING_UNPINS = "pending_notif_unpins";

    private NoteNotificationHelper() { }

    static boolean isQuickEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_QUICK_ENABLED, true);
    }

    static void setQuickEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_QUICK_ENABLED, enabled).apply();
        if (enabled) showQuickCapture(context);
        else {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID_QUICK);
        }
    }

    static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel quick = new NotificationChannel(CHANNEL_QUICK, "Quick Capture", NotificationManager.IMPORTANCE_LOW);
            quick.setDescription("Create notes with title directly from the notification bar.");
            quick.setShowBadge(false);
            nm.createNotificationChannel(quick);

            NotificationChannel pinned = new NotificationChannel(CHANNEL_PINNED, "Pinned Notes", NotificationManager.IMPORTANCE_DEFAULT);
            pinned.setDescription("Pinned notes kept in your notification shade.");
            pinned.setSound(null, null);
            nm.createNotificationChannel(pinned);
        }
    }

    static void showQuickCapture(Context context) {
        if (!isQuickEnabled(context)) return;
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String draftTitle = prefs.getString(KEY_DRAFT_TITLE, "");

        Intent openIntent = new Intent(context, MainActivity.class)
                .putExtra("native_action", "quick_capture")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(context, 101, openIntent, immutableFlags());

        Intent repostIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_REPOST_QUICK);
        PendingIntent repostPi = PendingIntent.getBroadcast(context, 102, repostIntent, immutableFlags());

        Notification.Builder b = builderFor(context, CHANNEL_QUICK)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(draftTitle.isEmpty() ? "Notes · Quick Capture" : ("Title: " + draftTitle))
                .setContentText(draftTitle.isEmpty()
                        ? "Set Title or Save Note right from the notification bar."
                        : "Now tap Save Note to write and save with this title.")
                .setContentIntent(openPi)
                .setDeleteIntent(repostPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false);

        if (Build.VERSION.SDK_INT >= 21) {
            b.setCategory(Notification.CATEGORY_SERVICE);
            b.setVisibility(Notification.VISIBILITY_PRIVATE);
        }

        if (Build.VERSION.SDK_INT >= 20) {
            Intent titleIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_TITLE);
            PendingIntent titlePi = PendingIntent.getBroadcast(context, 103, titleIntent, mutableFlags());
            RemoteInput titleRi = new RemoteInput.Builder(EXTRA_TITLE).setLabel("Note title").build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_edit,
                    draftTitle.isEmpty() ? "Set Title" : "Edit Title", titlePi)
                    .addRemoteInput(titleRi).build());

            Intent saveIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_SAVE);
            PendingIntent savePi = PendingIntent.getBroadcast(context, 104, saveIntent, mutableFlags());
            RemoteInput bodyRi = new RemoteInput.Builder(EXTRA_BODY).setLabel("Write note & save").build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_save, "Save Note", savePi)
                    .addRemoteInput(bodyRi).build());
        } else {
            b.addAction(android.R.drawable.ic_menu_edit, "New Note", openPi);
        }

        try {
            nm.notify(ID_QUICK, b.build());
        } catch (SecurityException ignored) { }
    }

    static void syncPinnedNotifications(Context context, String pinnedJson) {
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> prevIds = prefs.getStringSet(KEY_ACTIVE_PIN_IDS, new HashSet<String>());
        Set<String> nextIds = new HashSet<>();

        try {
            JSONArray arr = new JSONArray(pinnedJson == null ? "[]" : pinnedJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject note = arr.getJSONObject(i);
                String id = note.optString("id", "");
                if (id.isEmpty()) continue;
                nextIds.add(id);
                int notifId = notifIdFor(id);

                String title = note.optString("title", "");
                if (title.trim().isEmpty()) title = "Pinned note";
                String body = note.optString("body", "");
                if (body.trim().isEmpty()) body = "Tap to open in Notes";
                boolean sticky = note.optBoolean("sticky", true);

                Intent openIntent = new Intent(context, MainActivity.class)
                        .putExtra("open_note_id", id)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent openPi = PendingIntent.getActivity(context, notifId, openIntent, immutableFlags());

                Intent unpinIntent = new Intent(context, NoteActionReceiver.class)
                        .setAction(ACTION_UNPIN_NOTE)
                        .putExtra(EXTRA_NOTE_ID, id);
                PendingIntent unpinPi = PendingIntent.getBroadcast(context, notifId + 1, unpinIntent, immutableFlags());

                Notification.Builder b = builderFor(context, CHANNEL_PINNED)
                        .setSmallIcon(android.R.drawable.ic_menu_agenda)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(new Notification.BigTextStyle().bigText(body))
                        .setContentIntent(openPi)
                        .setOngoing(sticky)
                        .setOnlyAlertOnce(true)
                        .setAutoCancel(!sticky);

                if (Build.VERSION.SDK_INT >= 21) {
                    b.setVisibility(Notification.VISIBILITY_PRIVATE);
                }
                if (Build.VERSION.SDK_INT >= 20) {
                    b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpinPi).build());
                } else {
                    b.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpinPi);
                }

                try {
                    nm.notify(notifId, b.build());
                } catch (SecurityException ignored) { }
            }
        } catch (Exception ignored) { }

        for (String oldId : prevIds) {
            if (!nextIds.contains(oldId)) {
                nm.cancel(notifIdFor(oldId));
            }
        }
        prefs.edit().putStringSet(KEY_ACTIVE_PIN_IDS, nextIds).apply();
    }

    static int notifIdFor(String noteId) {
        return 50000 + Math.abs(noteId.hashCode() % 40000);
    }

    static void enqueueQuickNote(Context context, String title, String body) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_PENDING_NOTES, "[]"));
            JSONObject obj = new JSONObject()
                    .put("title", title == null ? "" : title)
                    .put("body", body == null ? "" : body)
                    .put("createdAt", System.currentTimeMillis());
            arr.put(obj);
            prefs.edit().putString(KEY_PENDING_NOTES, arr.toString()).putString(KEY_DRAFT_TITLE, "").apply();
        } catch (Exception ignored) { }
    }

    static String drainPendingQuickNotes(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PENDING_NOTES, "[]");
        prefs.edit().putString(KEY_PENDING_NOTES, "[]").apply();
        return raw;
    }

    static void enqueueNotifUnpin(Context context, String noteId) {
        if (noteId == null || noteId.isEmpty()) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_PENDING_UNPINS, "[]"));
            arr.put(noteId);
            prefs.edit().putString(KEY_PENDING_UNPINS, arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    static String drainPendingNotifUnpins(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PENDING_UNPINS, "[]");
        prefs.edit().putString(KEY_PENDING_UNPINS, "[]").apply();
        return raw;
    }

    @SuppressWarnings("deprecation")
    private static Notification.Builder builderFor(Context context, String channelId) {
        if (Build.VERSION.SDK_INT >= 26) return new Notification.Builder(context, channelId);
        return new Notification.Builder(context);
    }

    private static int immutableFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }

    private static int mutableFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
        return flags;
    }
}
