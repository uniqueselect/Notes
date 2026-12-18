package com.unique.select.notes;

import android.app.AlarmManager;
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
import java.util.Iterator;
import java.util.Set;

/**
 * Platform Notification & Reminder Manager (API 19-37, zero AndroidX dependencies).
 * - Quick Capture Bar (IMPORTANCE_DEFAULT silent channel so buttons NEVER collapse under Silent):
 *   inline RemoteInput Title, + Note, + Article + Folder/Subsection/Category/Tag targeting.
 * - Pinned Notifications: direct Copy, Share (BAL-safe Activity), and Unpin actions.
 * - Exact Date/Time Reminders (AlarmManager + Reboot restore): high-priority alerts for any
 *   Note, Article, Folder, or File across Standard & Private spaces.
 */
final class NoteNotificationHelper {
    static final String CHANNEL_QUICK = "usn_quick_capture_v2";
    static final String CHANNEL_PINNED = "usn_pinned_notes_v2";
    static final String CHANNEL_REMINDERS = "usn_reminders_v1";

    static final String ACTION_QUICK_TITLE = "com.unique.select.notes.QUICK_TITLE";
    static final String ACTION_QUICK_SAVE = "com.unique.select.notes.QUICK_SAVE";
    static final String ACTION_QUICK_ARTICLE = "com.unique.select.notes.QUICK_ARTICLE";
    static final String ACTION_REPOST_QUICK = "com.unique.select.notes.REPOST_QUICK";
    static final String ACTION_UNPIN_NOTE = "com.unique.select.notes.UNPIN_NOTE_NOTIF";
    static final String ACTION_COPY_TEXT = "com.unique.select.notes.COPY_NOTIF_TEXT";
    static final String ACTION_DISMISS_NOTIF = "com.unique.select.notes.DISMISS_NOTIF";
    static final String ACTION_FIRE_REMINDER = "com.unique.select.notes.FIRE_REMINDER";

    static final String EXTRA_TITLE = "note_title";
    static final String EXTRA_BODY = "note_body";
    static final String EXTRA_ARTICLE_BODY = "article_body";
    static final String EXTRA_NOTE_ID = "note_id";
    static final String EXTRA_COPY_TEXT = "copy_text";
    static final String EXTRA_NOTIF_ID = "notif_id";
    static final String EXTRA_REMINDER_ID = "reminder_id";

    static final int ID_QUICK = 4101;
    static final String PREFS = "usn_notif_state";
    static final String REMINDER_PREFS = "usn_reminders_prefs";
    static final String KEY_QUICK_ENABLED = "quick_enabled";
    static final String KEY_USER_QUICK_PREF = "user_quick_pref";
    static final String KEY_DRAFT_TITLE = "draft_title";
    static final String KEY_LAST_SAVED_TITLE = "last_saved_title";
    static final String KEY_LAST_SAVED_BODY = "last_saved_body";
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
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return p.getBoolean(KEY_USER_QUICK_PREF, p.getBoolean(KEY_QUICK_ENABLED, true));
    }

    static void setQuickEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_QUICK_ENABLED, enabled)
                .putBoolean(KEY_USER_QUICK_PREF, enabled)
                .apply();
        applyVisibility(context, enabled && !NotesStealthManager.isWidgetsSuppressed(context));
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

    static void clearNotifTargets(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_DRAFT_TITLE)
                .remove(KEY_TARGET_FOLDER_ID)
                .remove(KEY_TARGET_FOLDER_NAME)
                .remove(KEY_TARGET_SUBSEC_ID)
                .remove(KEY_TARGET_SUBSEC_NAME)
                .remove(KEY_TARGET_CAT)
                .remove(KEY_TARGET_TAG)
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
            o.put("lastTitle", p.getString(KEY_LAST_SAVED_TITLE, ""));
            o.put("lastBody", p.getString(KEY_LAST_SAVED_BODY, ""));
        } catch (Exception ignored) { }
        return o;
    }

    static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            // Use IMPORTANCE_DEFAULT (w/ silent sound) so Android SystemUI keeps Title/+Note/+Article expanded!
            NotificationChannel quick = new NotificationChannel(CHANNEL_QUICK, "Quick Capture", NotificationManager.IMPORTANCE_DEFAULT);
            quick.setDescription("Create notes & articles with Title, Folder, Subsection, Category & Tag from notification bar.");
            quick.setSound(null, null);
            quick.enableVibration(false);
            quick.setShowBadge(false);
            nm.createNotificationChannel(quick);

            NotificationChannel pinned = new NotificationChannel(CHANNEL_PINNED, "Pinned Notes", NotificationManager.IMPORTANCE_DEFAULT);
            pinned.setDescription("Pinned notes kept in your notification shade with Copy, Share & Unpin.");
            pinned.setSound(null, null);
            pinned.enableVibration(false);
            nm.createNotificationChannel(pinned);

            NotificationChannel rem = new NotificationChannel(CHANNEL_REMINDERS, "Scheduled Reminders", NotificationManager.IMPORTANCE_HIGH);
            rem.setDescription("Exact date & time reminders for Notes, Articles, Folders & Files.");
            nm.createNotificationChannel(rem);
        }
    }

    @SuppressWarnings("deprecation")
    static void showQuickCapture(Context context) {
        if (!isQuickEnabled(context) || NotesStealthManager.isWidgetsSuppressed(context)) return;
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String draftTitle = prefs.getString(KEY_DRAFT_TITLE, "");
        String lastTitle = prefs.getString(KEY_LAST_SAVED_TITLE, "");
        String fName = prefs.getString(KEY_TARGET_FOLDER_NAME, "");
        String sName = prefs.getString(KEY_TARGET_SUBSEC_NAME, "");
        String cat = prefs.getString(KEY_TARGET_CAT, "");
        String tag = prefs.getString(KEY_TARGET_TAG, "");

        StringBuilder targetSummary = new StringBuilder();
        if (!fName.isEmpty()) targetSummary.append("Fol:").append(fName);
        if (!sName.isEmpty()) { if (targetSummary.length() > 0) targetSummary.append(" · "); targetSummary.append("Sub:").append(sName); }
        if (!cat.isEmpty()) { if (targetSummary.length() > 0) targetSummary.append(" · "); targetSummary.append(cat); }
        if (!tag.isEmpty()) { if (targetSummary.length() > 0) targetSummary.append(" · "); targetSummary.append("#").append(tag); }
        if (!lastTitle.isEmpty()) { if (targetSummary.length() > 0) targetSummary.append(" · "); targetSummary.append("Last: ").append(lastTitle); }
        String subLine = targetSummary.length() > 0
                ? (targetSummary.toString() + " · Tap for targets / Copy / Share")
                : "Tap to pick Folder/Sub/Cat/Tag or Copy/Share · Or type inline below";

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

        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(Notification.PRIORITY_DEFAULT);
        }
        if (Build.VERSION.SDK_INT >= 21) {
            b.setCategory(Notification.CATEGORY_SERVICE);
            b.setVisibility(Notification.VISIBILITY_PRIVATE);
        }

        if (Build.VERSION.SDK_INT >= 20) {
            Intent titleIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_TITLE);
            PendingIntent titlePi = PendingIntent.getBroadcast(context, 103, titleIntent, mutableFlags());
            RemoteInput titleRi = new RemoteInput.Builder(EXTRA_TITLE).setLabel("Set Title...").setAllowFreeFormInput(true).build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_edit,
                    draftTitle.isEmpty() ? "Title" : "Edit Title", titlePi)
                    .addRemoteInput(titleRi).build());

            Intent saveNoteIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_SAVE);
            PendingIntent saveNotePi = PendingIntent.getBroadcast(context, 104, saveNoteIntent, mutableFlags());
            RemoteInput noteRi = new RemoteInput.Builder(EXTRA_BODY).setLabel("Write Note & Save...").setAllowFreeFormInput(true).build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_save, "+ Note", saveNotePi)
                    .addRemoteInput(noteRi).build());

            Intent saveArtIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_ARTICLE);
            PendingIntent saveArtPi = PendingIntent.getBroadcast(context, 105, saveArtIntent, mutableFlags());
            RemoteInput artRi = new RemoteInput.Builder(EXTRA_ARTICLE_BODY).setLabel("Write Article & Save...").setAllowFreeFormInput(true).build();
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_agenda, "+ Article", saveArtPi)
                    .addRemoteInput(artRi).build());
        } else {
            b.addAction(android.R.drawable.ic_menu_edit, "Capture / Targets", openPi);
        }

        try {
            nm.notify(ID_QUICK, b.build());
        } catch (SecurityException ignored) { }
    }

    @SuppressWarnings("deprecation")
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
                String fullPayload = title + "\n\n" + body;

                Intent openIntent = new Intent(context, MainActivity.class)
                        .putExtra("open_note_id", id)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent openPi = PendingIntent.getActivity(context, notifId, openIntent, immutableFlags());

                Intent copyIntent = new Intent(context, NoteActionReceiver.class)
                        .setAction(ACTION_COPY_TEXT)
                        .putExtra(EXTRA_COPY_TEXT, fullPayload);
                PendingIntent copyPi = PendingIntent.getBroadcast(context, notifId + 2, copyIntent, immutableFlags());

                Intent shareIntent = new Intent(context, WidgetQuickActivity.class)
                        .putExtra("native_action", "share_direct")
                        .putExtra("share_title", title)
                        .putExtra("share_text", fullPayload)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                PendingIntent sharePi = PendingIntent.getActivity(context, notifId + 3, shareIntent, immutableFlags());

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

                if (Build.VERSION.SDK_INT < 26) {
                    b.setPriority(Notification.PRIORITY_DEFAULT);
                }
                if (Build.VERSION.SDK_INT >= 21) {
                    b.setVisibility(Notification.VISIBILITY_PRIVATE);
                }
                if (Build.VERSION.SDK_INT >= 20) {
                    b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_set_as, "Copy", copyPi).build());
                    b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_share, "Share", sharePi).build());
                    b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpinPi).build());
                } else {
                    b.addAction(android.R.drawable.ic_menu_set_as, "Copy", copyPi);
                    b.addAction(android.R.drawable.ic_menu_share, "Share", sharePi);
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

    // ---- Scheduled Date/Time Reminders (All Sections: Standard & Private) ----

    static void scheduleReminder(Context context, String itemId, String title, String body,
                                 String kind, boolean isPrivate, long triggerAtMs) {
        if (context == null || itemId == null || itemId.isEmpty() || triggerAtMs <= 0) return;
        SharedPreferences rp = context.getSharedPreferences(REMINDER_PREFS, Context.MODE_PRIVATE);
        try {
            JSONObject obj = new JSONObject()
                    .put("id", itemId)
                    .put("title", title == null ? "Reminder" : title)
                    .put("body", body == null ? "" : body)
                    .put("kind", kind == null ? "note" : kind)
                    .put("isPrivate", isPrivate)
                    .put("triggerAtMs", triggerAtMs);
            rp.edit().putString(itemId, obj.toString()).commit();
            scheduleAlarmInternal(context, itemId, triggerAtMs);
        } catch (Exception ignored) { }
    }

    static void cancelReminder(Context context, String itemId) {
        if (context == null || itemId == null || itemId.isEmpty()) return;
        context.getSharedPreferences(REMINDER_PREFS, Context.MODE_PRIVATE).edit().remove(itemId).commit();
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(reminderAlarmPi(context, itemId));
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(reminderNotifIdFor(itemId));
        } catch (Exception ignored) { }
    }

    static void rescheduleAllReminders(Context context) {
        SharedPreferences rp = context.getSharedPreferences(REMINDER_PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        for (String key : rp.getAll().keySet()) {
            try {
                JSONObject obj = new JSONObject(rp.getString(key, "{}"));
                long trig = obj.optLong("triggerAtMs", 0);
                if (trig <= 0) continue;
                if (trig <= now) fireReminderNotification(context, key);
                else scheduleAlarmInternal(context, key, trig);
            } catch (Exception ignored) { }
        }
    }

    private static void scheduleAlarmInternal(Context context, String itemId, long triggerAtMs) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = reminderAlarmPi(context, itemId);
        try {
            boolean canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            if (Build.VERSION.SDK_INT >= 23 && canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } else if (Build.VERSION.SDK_INT >= 19) {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            }
        } catch (SecurityException se) {
            try {
                if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
                else am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } catch (Exception ignored) { }
        }
    }

    @SuppressWarnings("deprecation")
    static void fireReminderNotification(Context context, String itemId) {
        ensureChannels(context);
        SharedPreferences rp = context.getSharedPreferences(REMINDER_PREFS, Context.MODE_PRIVATE);
        String raw = rp.getString(itemId, null);
        if (raw == null) return;
        rp.edit().remove(itemId).commit();

        try {
            JSONObject obj = new JSONObject(raw);
            String kind = obj.optString("kind", "note");
            boolean isPriv = obj.optBoolean("isPrivate", false);
            boolean disguised = NotesStealthManager.isWidgetsSuppressed(context);
            String rawTitle = obj.optString("title", "Reminder");
            String rawBody = obj.optString("body", "");

            String displayTitle = disguised ? "Scheduled Alert" : ((isPriv ? "Locked " : "") + kind.toUpperCase() + " Reminder: " + rawTitle);
            String displayBody = (disguised || isPriv)
                    ? "Private reminder · Tap to verify & view inside workspace."
                    : (rawBody.trim().isEmpty() ? "Tap to open in Notes." : rawBody);
            int notifId = reminderNotifIdFor(itemId);

            Intent openIntent = new Intent(context, MainActivity.class)
                    .putExtra("open_reminder_id", itemId)
                    .putExtra("open_reminder_kind", kind)
                    .putExtra("open_reminder_priv", isPriv)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(context, notifId, openIntent, immutableFlags());

            Notification.Builder b = builderFor(context, CHANNEL_REMINDERS)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle(displayTitle)
                    .setContentText(displayBody)
                    .setStyle(new Notification.BigTextStyle().bigText(displayBody))
                    .setContentIntent(openPi)
                    .setAutoCancel(true)
                    .setDefaults(Notification.DEFAULT_ALL);

            if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
            if (Build.VERSION.SDK_INT >= 21) b.setVisibility(isPriv ? Notification.VISIBILITY_SECRET : Notification.VISIBILITY_PRIVATE);

            if (!disguised && !isPriv) {
                String payload = rawTitle + (rawBody.isEmpty() ? "" : ("\n\n" + rawBody));
                Intent copyIn = new Intent(context, NoteActionReceiver.class).setAction(ACTION_COPY_TEXT).putExtra(EXTRA_COPY_TEXT, payload);
                PendingIntent copyPi = PendingIntent.getBroadcast(context, notifId + 1, copyIn, immutableFlags());
                Intent shareIn = new Intent(context, WidgetQuickActivity.class)
                        .putExtra("native_action", "share_direct")
                        .putExtra("share_title", rawTitle)
                        .putExtra("share_text", payload)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                PendingIntent sharePi = PendingIntent.getActivity(context, notifId + 2, shareIn, immutableFlags());
                if (Build.VERSION.SDK_INT >= 20) {
                    b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_set_as, "Copy", copyPi).build());
                    b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_share, "Share", sharePi).build());
                }
            }
            Intent disIn = new Intent(context, NoteActionReceiver.class).setAction(ACTION_DISMISS_NOTIF).putExtra(EXTRA_NOTIF_ID, notifId);
            PendingIntent disPi = PendingIntent.getBroadcast(context, notifId + 3, disIn, immutableFlags());
            if (Build.VERSION.SDK_INT >= 20) {
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", disPi).build());
            }

            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(notifId, b.build());
        } catch (Exception ignored) { }
    }

    private static PendingIntent reminderAlarmPi(Context context, String itemId) {
        Intent in = new Intent(context, NoteReminderReceiver.class)
                .setAction(ACTION_FIRE_REMINDER)
                .putExtra(EXTRA_REMINDER_ID, itemId);
        return PendingIntent.getBroadcast(context, reminderNotifIdFor(itemId), in, immutableFlags());
    }

    static int notifIdFor(String noteId) {
        return 50000 + Math.abs(noteId.hashCode() % 40000);
    }

    static int reminderNotifIdFor(String itemId) {
        return 92000 + Math.abs(itemId.hashCode() % 40000);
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
            prefs.edit()
                    .putString(KEY_PENDING_NOTES, arr.toString())
                    .putString(KEY_DRAFT_TITLE, "")
                    .putString(KEY_LAST_SAVED_TITLE, title == null ? "" : title)
                    .putString(KEY_LAST_SAVED_BODY, body == null ? "" : body)
                    .apply();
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
