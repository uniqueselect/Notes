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
 * Supports inline RemoteInput Title, + Note, + Article capture on API 20+
 * with persistent Folder / Subsection / Category / Tag targeting via WidgetQuickActivity.
 */
final class NoteNotificationHelper {
    static final String CHANNEL_QUICK = "usn_quick_capture";
    static final String CHANNEL_PINNED = "usn_pinned_notes";
    static final String ACTION_QUICK_TITLE = "com.unique.select.notes.QUICK_TITLE";
    static final String ACTION_QUICK_SAVE = "com.unique.select.notes.QUICK_SAVE";
    static final String ACTION_QUICK_ARTICLE = "com.unique.select.notes.QUICK_ARTICLE";
    static final String ACTION_REPOST_QUICK = "com.unique.select.notes.REPOST_QUICK";
    static final String ACTION_UNPIN_NOTE = "com.unique.select.notes.UNPIN_NOTE_NOTIF";

    static final String EXTRA_TITLE = "note_title";
    static final String EXTRA_BODY = "note_body";
    static final String EXTRA_ARTICLE_BODY = "article_body";
    static final String EXTRA_NOTE_ID = "note_id";

    static final int ID_QUICK = 4101;
    static final String PREFS = "usn_notif_state";
    static final String KEY_QUICK_ENABLED = "quick_enabled";
    static final String KEY_USER_QUICK_PREF = "user_quick_pref";
    static final String KEY_DRAFT_TITLE = "draft_title";
    static final String KEY_TARGET_FOLDER_ID = "target_folder_id";
    static final String KEY_TARGET_FOLDER_NAME = "target_folder_name";
    static final String KEY_TARGET_SUBSEC_ID = "target_subsec_id";
    static final String KEY_TARGET_SUBSEC_NAME = "target_subsec_name";
    static final String KEY_TARGET_CAT = "target_cat";
    static final String KEY_TARGET_TAG = "target_tag";
    static final String KEY_ACTIVE_PIN_IDS = "active_pin_ids";
    static final String KEY_PENDING_NOTES = "pending_quick_notes";
    static final String KEY_PENDING_UNPINS = "pending_notif_unpins";

    private NoteNotificationHelper() { }

    static boolean isQuickEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_USER_QUICK_PREF,
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_QUICK_ENABLED, true));
    }

    static void setQuickEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_QUICK_ENABLED, enabled)
                .putBoolean(KEY_USER_QUICK_PREF, enabled)
                .apply();
        applyVisibility(context, enabled);
    }

    static void setStealthSuppressed(Context context, boolean suppressed) {
        applyVisibility(context, !suppressed && isQuickEnabled(context));
    }

    private static void applyVisibility(Context context, boolean visible) {
        if (visible) {
            showQuickCapture(context);
        } else {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID_QUICK);
        }
    }

    static void setNotifTargets(Context context, String folderId, String folderName,
                                String subSecId, String subSecName, String cat, String tag) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TARGET_FOLDER_ID, folderId == null ? "" : folderId)
                .putString(KEY_TARGET_FOLDER_NAME, folderName == null ? "" : folderName)
                .putString(KEY_TARGET_SUBSEC_ID, subSecId == null ? "" : subSecId)
                .putString(KEY_TARGET_SUBSEC_NAME, subSecName == null ? "" : subSecName)
                .putString(KEY_TARGET_CAT, cat == null ? "" : cat.trim())
                .putString(KEY_TARGET_TAG, tag == null ? "" : tag.trim())
                .apply();
        showQuickCapture(context);
    }

    static JSONObject getNotifTargets(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject o = new JSONObject();
        try {
            o.put("title", p.getString(KEY_DRAFT_TITLE, ""));
            o.put("folderId", p.getString(KEY_TARGET_FOLDER_ID, ""));
            o.put("folderName", p.getString(KEY_TARGET_FOLDER_NAME, ""));
            o.put("subSectionId", p.getString(KEY_TARGET_SUBSEC_ID, ""));
            o.put("subSectionName", p.getString(KEY_TARGET_SUBSEC_NAME, ""));
            o.put("category", p.getString(KEY_TARGET_CAT, ""));
            o.put("tag", p.getString(KEY_TARGET_TAG, ""));
        } catch (Exception ignored) { }
        return o;
    }

    static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel quick = new NotificationChannel(CHANNEL_QUICK, "Quick Capture", NotificationManager.IMPORTANCE_LOW);
            quick.setDescription("Create notes & articles with Title, Folder, Subsection, Category & Tag from notification bar.");
            quick.setShowBadge(false);
            nm.createNotificationChannel(quick);

            NotificationChannel pinned = new NotificationChannel(CHANNEL_PINNED, "Pinned Notes", NotificationManager.IMPORTANCE_DEFAULT);
            pinned.setDescription("Pinned notes kept in your notification shade.");
            pinned.setSound(null, null);
            nm.createNotificationChannel(pinned);
        }
    }

    static void showQuickCapture(Context context) {
        if (!isQuickEnabled(context) || NotesStealthManager.isWidgetsSuppressed(context)) return;
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String draftTitle = prefs.getString(KEY_DRAFT_TITLE, "");
        String fName = prefs.getString(KEY_TARGET_FOLDER_NAME, "");
        String sName = prefs.getString(KEY_TARGET_SUBSEC_NAME, "");
        String cat = prefs.getString(KEY_TARGET_CAT, "");
        String tag = prefs.getString(KEY_TARGET_TAG, "");

        StringBuilder targetSummary = new StringBuilder();
        if (!fName.isEmpty()) targetSummary.append("Fol:").append(fName);
        if (!sName.isEmpty()) { if (targetSummary.length() > 0) targetSummary.append(" · "); targetSummary.append("Sub:").append(sName); }
        if (!cat.isEmpty()) { if (targetSummary.length() > 0) targetSummary.append(" · "); targetSummary.append(cat); }
        if (!tag.isEmpty()) { if (targetSummary.length() > 0) targetSummary.append(" · "); targetSummary.append("#").append(tag); }
        String subLine = targetSummary.length() > 0
                ? (targetSummary.toString() + " · Tap for options")
                : "Tap to pick Folder/Sub/Cat/Tag or type inline below";

        Intent openIntent = new Intent(context, WidgetQuickActivity.class)
                .putExtra("native_action", "notif_capture")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(context, 101, openIntent, immutableFlags());

        Intent repostIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_REPOST_QUICK);
        PendingIntent repostPi = PendingIntent.getBroadcast(context, 102, repostIntent, immutableFlags());

        Notification.Builder b = builderFor(context, CHANNEL_QUICK)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(draftTitle.isEmpty() ? "Notes · Quick Capture" : ("Title: " + draftTitle))
                .setContentText(subLine)
                .setStyle(new Notification.BigTextStyle().bigText(subLine))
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
            RemoteInput titleRi = new RemoteInput.Builder(EXTRA_TITLE).setLabel("Set Title...").build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_edit,
                    draftTitle.isEmpty() ? "Title" : "Edit Title", titlePi)
                    .addRemoteInput(titleRi).build());

            Intent saveNoteIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_SAVE);
            PendingIntent saveNotePi = PendingIntent.getBroadcast(context, 104, saveNoteIntent, mutableFlags());
            RemoteInput noteRi = new RemoteInput.Builder(EXTRA_BODY).setLabel("Write Note & Save...").build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_save, "+ Note", saveNotePi)
                    .addRemoteInput(noteRi).build());

            Intent saveArtIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_ARTICLE);
            PendingIntent saveArtPi = PendingIntent.getBroadcast(context, 105, saveArtIntent, mutableFlags());
            RemoteInput artRi = new RemoteInput.Builder(EXTRA_ARTICLE_BODY).setLabel("Write Article & Save...").build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_agenda, "+ Article", saveArtPi)
                    .addRemoteInput(artRi).build());
        } else {
            b.addAction(android.R.drawable.ic_menu_edit, "Capture / Targets", openPi);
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

    static void enqueueQuickNote(Context context, String title, String body, String kind) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_PENDING_NOTES, "[]"));
            JSONObject obj = new JSONObject()
                    .put("title", title == null ? "" : title)
                    .put("body", body == null ? "" : body)
                    .put("kind", "article".equals(kind) ? "article" : "note")
                    .put("folderId", prefs.getString(KEY_TARGET_FOLDER_ID, ""))
                    .put("subSectionId", prefs.getString(KEY_TARGET_SUBSEC_ID, ""))
                    .put("category", prefs.getString(KEY_TARGET_CAT, ""))
                    .put("tags", prefs.getString(KEY_TARGET_TAG, ""))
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
