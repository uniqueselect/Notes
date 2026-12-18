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
import java.util.Set;

/**
 * Platform Notification & Session Capture Engine (API 19-37, zero AndroidX dependencies).
 * - Session Notification Group (2 grouped silent IMPORTANCE_DEFAULT cards = max 6 reliable OEM actions):
 *     Card 1 (ID_QUICK = 4101): inline Title, Content (merge/append), Folder / Subsection
 *     Card 2 (ID_SESSION_CTRL = 4102): Category / Tag / Type (Note|Article|File), Set / Clear Target, Save Session
 *   Every drag-down composes one unified session task; saving commits all merged fields and starts Session #N+1
 *   while preserving any Pinned Targets displayed on the bar until cleared.
 * - Pinned Notifications: direct Copy, Share (BAL-safe Activity), and Unpin actions.
 * - Exact Date/Time Reminders (AlarmManager + Reboot restore): high-priority alerts across Standard & Private spaces.
 */
final class NoteNotificationHelper {
    static final String CHANNEL_QUICK = "usn_quick_capture_v2";
    static final String CHANNEL_PINNED = "usn_pinned_notes_v2";
    static final String CHANNEL_REMINDERS = "usn_reminders_v1";
    static final String GROUP_SESSION = "usn_session_group";

    static final String ACTION_QUICK_TITLE = "com.unique.select.notes.QUICK_TITLE";
    static final String ACTION_SESSION_BODY = "com.unique.select.notes.SESSION_BODY";
    static final String ACTION_SESSION_FOLDER_SUB = "com.unique.select.notes.SESSION_FOLDER_SUB";
    static final String ACTION_SESSION_META = "com.unique.select.notes.SESSION_META";
    static final String ACTION_TOGGLE_TARGET = "com.unique.select.notes.TOGGLE_TARGET";
    static final String ACTION_SAVE_SESSION = "com.unique.select.notes.SAVE_SESSION";
    static final String ACTION_NEW_SESSION = "com.unique.select.notes.NEW_SESSION";
    static final String ACTION_CYCLE_TYPE = "com.unique.select.notes.CYCLE_TYPE";
    static final String ACTION_REPOST_QUICK = "com.unique.select.notes.REPOST_QUICK";
    static final String ACTION_UNPIN_NOTE = "com.unique.select.notes.UNPIN_NOTE_NOTIF";
    static final String ACTION_COPY_TEXT = "com.unique.select.notes.COPY_NOTIF_TEXT";
    static final String ACTION_DISMISS_NOTIF = "com.unique.select.notes.DISMISS_NOTIF";
    static final String ACTION_FIRE_REMINDER = "com.unique.select.notes.FIRE_REMINDER";

    static final String EXTRA_TITLE = "note_title";
    static final String EXTRA_BODY = "note_body";
    static final String EXTRA_FOLDER_SUB = "folder_sub";
    static final String EXTRA_META = "session_meta";
    static final String EXTRA_NOTE_ID = "note_id";
    static final String EXTRA_COPY_TEXT = "copy_text";
    static final String EXTRA_NOTIF_ID = "notif_id";
    static final String EXTRA_REMINDER_ID = "reminder_id";

    static final int ID_QUICK = 4101;
    static final int ID_SESSION_CTRL = 4102;
    static final String PREFS = "usn_notif_state";
    static final String REMINDER_PREFS = "usn_reminders_prefs";
    static final String KEY_QUICK_ENABLED = "quick_enabled";
    static final String KEY_USER_QUICK_PREF = "user_quick_pref";
    static final String KEY_STEALTH_SUPPRESSED = "stealth_suppressed";

    // Session keys (scoped to the current capture session task)
    static final String KEY_SESSION_SEQ = "session_seq";
    static final String KEY_SESSION_TITLE = "session_title";
    static final String KEY_SESSION_BODY = "session_body";
    static final String KEY_SESSION_KIND = "session_kind"; // note | article | file
    static final String KEY_SESSION_PRIVATE = "session_private";
    static final String KEY_SESSION_FOLDER = "session_folder";
    static final String KEY_SESSION_SUB = "session_sub";
    static final String KEY_SESSION_CAT = "session_cat";
    static final String KEY_SESSION_TAG = "session_tag";

    // Persistent pinned target keys (retained across sessions until cleared)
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
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_QUICK_ENABLED, true);
    }

    static boolean isUserQuickPrefEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_USER_QUICK_PREF, true);
    }

    static void setQuickEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_QUICK_ENABLED, enabled)
                .putBoolean(KEY_USER_QUICK_PREF, enabled)
                .apply();
    }

    static void setStealthSuppressed(Context context, boolean suppressed) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putBoolean(KEY_STEALTH_SUPPRESSED, suppressed).apply();
        boolean visible = !suppressed && p.getBoolean(KEY_USER_QUICK_PREF, true);
        p.edit().putBoolean(KEY_QUICK_ENABLED, visible).apply();
        if (visible) {
            showQuickCapture(context);
        } else {
            cancelSessionNotifications(context);
        }
    }

    private static void cancelSessionNotifications(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(ID_QUICK);
            nm.cancel(ID_SESSION_CTRL);
        }
    }

    static void setNotifTargets(Context context, String folderId, String folderName,
                                String subSecId, String subSecName, String cat, String tag) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TARGET_FOLDER_ID, folderId == null ? "" : folderId.trim())
                .putString(KEY_TARGET_FOLDER_NAME, folderName == null ? "" : folderName.trim())
                .putString(KEY_TARGET_SUBSEC_ID, subSecId == null ? "" : subSecId.trim())
                .putString(KEY_TARGET_SUBSEC_NAME, subSecName == null ? "" : subSecName.trim())
                .putString(KEY_TARGET_CAT, cat == null ? "" : cat.trim())
                .putString(KEY_TARGET_TAG, tag == null ? "" : tag.trim())
                .apply();
        refreshAllSessionSurfaces(context);
    }

    static void clearNotifTargets(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_TARGET_FOLDER_ID)
                .remove(KEY_TARGET_FOLDER_NAME)
                .remove(KEY_TARGET_SUBSEC_ID)
                .remove(KEY_TARGET_SUBSEC_NAME)
                .remove(KEY_TARGET_CAT)
                .remove(KEY_TARGET_TAG)
                .apply();
        refreshAllSessionSurfaces(context);
    }

    static JSONObject getNotifTargets(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject o = new JSONObject();
        try {
            o.put("title", p.getString(KEY_SESSION_TITLE, ""));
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

    static JSONObject getSessionState(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject o = new JSONObject();
        try {
            int seq = Math.max(1, p.getInt(KEY_SESSION_SEQ, 1));
            o.put("sessionNum", seq);
            o.put("title", p.getString(KEY_SESSION_TITLE, ""));
            o.put("body", p.getString(KEY_SESSION_BODY, ""));
            String kind = p.getString(KEY_SESSION_KIND, "note");
            if (!"article".equals(kind) && !"file".equals(kind)) kind = "note";
            o.put("kind", kind);
            o.put("isPrivate", p.getBoolean(KEY_SESSION_PRIVATE, false));
            o.put("folder", p.getString(KEY_SESSION_FOLDER, ""));
            o.put("sub", p.getString(KEY_SESSION_SUB, ""));
            o.put("cat", p.getString(KEY_SESSION_CAT, ""));
            o.put("tag", p.getString(KEY_SESSION_TAG, ""));
            o.put("targetFolderId", p.getString(KEY_TARGET_FOLDER_ID, ""));
            o.put("targetFolder", p.getString(KEY_TARGET_FOLDER_NAME, ""));
            o.put("targetSubId", p.getString(KEY_TARGET_SUBSEC_ID, ""));
            o.put("targetSub", p.getString(KEY_TARGET_SUBSEC_NAME, ""));
            o.put("targetCat", p.getString(KEY_TARGET_CAT, ""));
            o.put("targetTag", p.getString(KEY_TARGET_TAG, ""));
            o.put("lastTitle", p.getString(KEY_LAST_SAVED_TITLE, ""));
            o.put("lastBody", p.getString(KEY_LAST_SAVED_BODY, ""));
        } catch (Exception ignored) { }
        return o;
    }

    static boolean hasPinnedTarget(SharedPreferences p) {
        return !p.getString(KEY_TARGET_FOLDER_NAME, "").isEmpty()
                || !p.getString(KEY_TARGET_FOLDER_ID, "").isEmpty()
                || !p.getString(KEY_TARGET_SUBSEC_NAME, "").isEmpty()
                || !p.getString(KEY_TARGET_SUBSEC_ID, "").isEmpty()
                || !p.getString(KEY_TARGET_CAT, "").isEmpty()
                || !p.getString(KEY_TARGET_TAG, "").isEmpty();
    }

    static String formatTargetSummary(SharedPreferences p) {
        StringBuilder sb = new StringBuilder();
        String fn = p.getString(KEY_TARGET_FOLDER_NAME, "");
        String sn = p.getString(KEY_TARGET_SUBSEC_NAME, "");
        String ct = p.getString(KEY_TARGET_CAT, "");
        String tg = p.getString(KEY_TARGET_TAG, "");
        if (!fn.isEmpty()) sb.append("Folder: ").append(fn);
        if (!sn.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append("Subsection: ").append(sn); }
        if (!ct.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append("Category: ").append(ct); }
        if (!tg.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append("Tag: #").append(tg); }
        return sb.toString();
    }

    // ---- Session Mutators (shared by Notification Bar & Resizable Home Screen Widget) ----

    static void setSessionTitle(Context context, String title) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SESSION_TITLE, title == null ? "" : title.trim())
                .apply();
        refreshAllSessionSurfaces(context);
    }

    static void setSessionBody(Context context, String body, boolean append) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String clean = body == null ? "" : body.trim();
        if (append) {
            String prev = p.getString(KEY_SESSION_BODY, "").trim();
            if (!prev.isEmpty() && !clean.isEmpty()) {
                clean = prev + "\n\n" + clean;
            } else if (clean.isEmpty()) {
                clean = prev;
            }
        }
        p.edit().putString(KEY_SESSION_BODY, clean).apply();
        refreshAllSessionSurfaces(context);
    }

    static void setSessionFolderAndSub(Context context, String rawFolderSub) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = rawFolderSub == null ? "" : rawFolderSub.trim();
        if ("clear".equalsIgnoreCase(raw) || "none".equalsIgnoreCase(raw)) {
            p.edit().putString(KEY_SESSION_FOLDER, "").putString(KEY_SESSION_SUB, "").apply();
            refreshAllSessionSurfaces(context);
            return;
        }
        String fol = "", sub = "";
        int slash = raw.indexOf('/');
        if (slash >= 0) {
            fol = raw.substring(0, slash).trim();
            sub = raw.substring(slash + 1).trim();
        } else {
            fol = raw;
        }
        SharedPreferences.Editor ed = p.edit();
        if (!fol.isEmpty() || slash == 0) ed.putString(KEY_SESSION_FOLDER, fol);
        if (!sub.isEmpty() || slash >= 0) ed.putString(KEY_SESSION_SUB, sub);
        ed.apply();
        refreshAllSessionSurfaces(context);
    }

    static void setSessionFolderAndSubDirect(Context context, String folder, String sub) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SESSION_FOLDER, folder == null ? "" : folder.trim())
                .putString(KEY_SESSION_SUB, sub == null ? "" : sub.trim())
                .apply();
        refreshAllSessionSurfaces(context);
    }

    static void setSessionMetaParsed(Context context, String rawMeta) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = rawMeta == null ? "" : rawMeta.trim();
        if ("clear".equalsIgnoreCase(raw)) {
            p.edit().putString(KEY_SESSION_CAT, "").putString(KEY_SESSION_TAG, "").apply();
            refreshAllSessionSurfaces(context);
            return;
        }
        String kind = p.getString(KEY_SESSION_KIND, "note");
        boolean priv = p.getBoolean(KEY_SESSION_PRIVATE, false);
        StringBuilder cats = new StringBuilder();
        StringBuilder tags = new StringBuilder();

        String[] parts = raw.split("[,|]+");
        for (String part : parts) {
            String tok = part.trim();
            if (tok.isEmpty()) continue;
            String low = tok.toLowerCase();
            if ("note".equals(low) || "notes".equals(low)) { kind = "note"; continue; }
            if ("article".equals(low) || "articles".equals(low)) { kind = "article"; continue; }
            if ("file".equals(low) || "files".equals(low)) { kind = "file"; continue; }
            if ("private".equals(low)) { priv = true; continue; }
            if ("standard".equals(low)) { priv = false; continue; }
            if (tok.startsWith("#")) {
                String t = tok.substring(1).trim();
                if (!t.isEmpty()) { if (tags.length() > 0) tags.append(", "); tags.append(t); }
            } else if (low.startsWith("tag:") || low.startsWith("tags:")) {
                String t = tok.substring(tok.indexOf(':') + 1).trim();
                if (!t.isEmpty()) { if (tags.length() > 0) tags.append(", "); tags.append(t); }
            } else if (low.startsWith("cat:") || low.startsWith("category:")) {
                String c = tok.substring(tok.indexOf(':') + 1).trim();
                if (!c.isEmpty()) { if (cats.length() > 0) cats.append(", "); cats.append(c); }
            } else {
                if (cats.length() > 0) cats.append(", ");
                cats.append(tok);
            }
        }
        SharedPreferences.Editor ed = p.edit()
                .putString(KEY_SESSION_KIND, kind)
                .putBoolean(KEY_SESSION_PRIVATE, priv);
        if (cats.length() > 0) ed.putString(KEY_SESSION_CAT, cats.toString());
        if (tags.length() > 0) ed.putString(KEY_SESSION_TAG, tags.toString());
        ed.apply();
        refreshAllSessionSurfaces(context);
    }

    static void setSessionMetaDirect(Context context, String kind, boolean isPrivate, String cat, String tag) {
        String k = ("article".equals(kind) || "file".equals(kind)) ? kind : "note";
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SESSION_KIND, k)
                .putBoolean(KEY_SESSION_PRIVATE, isPrivate)
                .putString(KEY_SESSION_CAT, cat == null ? "" : cat.trim())
                .putString(KEY_SESSION_TAG, tag == null ? "" : tag.trim())
                .apply();
        refreshAllSessionSurfaces(context);
    }

    static String cycleSessionKind(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cur = p.getString(KEY_SESSION_KIND, "note");
        String next = "note".equals(cur) ? "article" : ("article".equals(cur) ? "file" : "note");
        p.edit().putString(KEY_SESSION_KIND, next).apply();
        refreshAllSessionSurfaces(context);
        return next;
    }

    static String togglePinOrClearTarget(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String sFol = p.getString(KEY_SESSION_FOLDER, "").trim();
        String sSub = p.getString(KEY_SESSION_SUB, "").trim();
        String sCat = p.getString(KEY_SESSION_CAT, "").trim();
        String sTag = p.getString(KEY_SESSION_TAG, "").trim();
        if (!sFol.isEmpty() || !sSub.isEmpty() || !sCat.isEmpty() || !sTag.isEmpty()) {
            p.edit()
                    .putString(KEY_TARGET_FOLDER_ID, "")
                    .putString(KEY_TARGET_FOLDER_NAME, sFol)
                    .putString(KEY_TARGET_SUBSEC_ID, "")
                    .putString(KEY_TARGET_SUBSEC_NAME, sSub)
                    .putString(KEY_TARGET_CAT, sCat)
                    .putString(KEY_TARGET_TAG, sTag)
                    .apply();
            refreshAllSessionSurfaces(context);
            return "Pinned Targets: " + formatTargetSummary(p);
        }
        if (hasPinnedTarget(p)) {
            clearNotifTargets(context);
            return "Cleared all Pinned Targets.";
        }
        return "Enter Folder / Subsection / Category / Tag first to pin a target.";
    }

    static int resetSession(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int nextSeq = Math.max(1, p.getInt(KEY_SESSION_SEQ, 1)) + 1;
        p.edit()
                .putInt(KEY_SESSION_SEQ, nextSeq)
                .putString(KEY_SESSION_TITLE, "")
                .putString(KEY_SESSION_BODY, "")
                .putString(KEY_SESSION_KIND, "note")
                .putBoolean(KEY_SESSION_PRIVATE, false)
                .putString(KEY_SESSION_FOLDER, "")
                .putString(KEY_SESSION_SUB, "")
                .putString(KEY_SESSION_CAT, "")
                .putString(KEY_SESSION_TAG, "")
                .apply();
        refreshAllSessionSurfaces(context);
        return nextSeq;
    }

    static String commitSession(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String title = p.getString(KEY_SESSION_TITLE, "").trim();
        String body = p.getString(KEY_SESSION_BODY, "").trim();
        if (title.isEmpty() && body.isEmpty()) {
            return null;
        }
        String kind = p.getString(KEY_SESSION_KIND, "note");
        if (!"article".equals(kind) && !"file".equals(kind)) kind = "note";
        boolean isPriv = p.getBoolean(KEY_SESSION_PRIVATE, false);

        String sFol = p.getString(KEY_SESSION_FOLDER, "").trim();
        String sSub = p.getString(KEY_SESSION_SUB, "").trim();
        String sCat = p.getString(KEY_SESSION_CAT, "").trim();
        String sTag = p.getString(KEY_SESSION_TAG, "").trim();

        String folId = sFol.isEmpty() ? p.getString(KEY_TARGET_FOLDER_ID, "") : "";
        String folNm = sFol.isEmpty() ? p.getString(KEY_TARGET_FOLDER_NAME, "") : sFol;
        String subId = sSub.isEmpty() ? p.getString(KEY_TARGET_SUBSEC_ID, "") : "";
        String subNm = sSub.isEmpty() ? p.getString(KEY_TARGET_SUBSEC_NAME, "") : sSub;
        String cat = sCat.isEmpty() ? p.getString(KEY_TARGET_CAT, "") : sCat;
        String tag = sTag.isEmpty() ? p.getString(KEY_TARGET_TAG, "") : sTag;

        if (title.isEmpty()) {
            int nl = body.indexOf('\n');
            title = nl > 0 ? body.substring(0, Math.min(nl, 60)).trim() : (body.length() > 40 ? body.substring(0, 40).trim() : body);
        }

        try {
            JSONArray arr = new JSONArray(p.getString(KEY_PENDING_NOTES, "[]"));
            JSONObject obj = new JSONObject()
                    .put("title", title)
                    .put("body", body)
                    .put("kind", kind)
                    .put("isPrivate", isPriv)
                    .put("folderId", folId)
                    .put("folderName", folNm)
                    .put("subSectionId", subId)
                    .put("subSectionName", subNm)
                    .put("category", cat)
                    .put("tags", tag)
                    .put("createdAt", System.currentTimeMillis());
            arr.put(obj);
            p.edit()
                    .putString(KEY_PENDING_NOTES, arr.toString())
                    .putString(KEY_LAST_SAVED_TITLE, title)
                    .putString(KEY_LAST_SAVED_BODY, body)
                    .apply();
        } catch (Exception ignored) { }

        resetSession(context);
        MainActivity.notifyLiveUpdate("window.syncFromNativeQueue&&window.syncFromNativeQueue()");
        String kindLabel = "article".equals(kind) ? "Article" : ("file".equals(kind) ? "File" : "Note");
        return "Saved " + kindLabel + ": " + title;
    }

    static void refreshAllSessionSurfaces(Context context) {
        showQuickCapture(context);
        NotesWidgetStorage.updateAllWidgets(context);
    }

    static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            NotificationChannel quick = new NotificationChannel(CHANNEL_QUICK, "Session Capture Bar", NotificationManager.IMPORTANCE_DEFAULT);
            quick.setDescription("Build & merge Notes, Articles & Files per notification shade session with Title, Content, Folder, Subsection, Category & Tag.");
            quick.setSound(null, null);
            quick.enableVibration(false);
            quick.setShowBadge(false);
            nm.createNotificationChannel(quick);

            NotificationChannel pinned = new NotificationChannel(CHANNEL_PINNED, "Pinned Notes", NotificationManager.IMPORTANCE_DEFAULT);
            pinned.setDescription("Pinned items kept in your notification shade with Copy, Share & Unpin.");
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
        if (!isQuickEnabled(context) || NotesStealthManager.isWidgetsSuppressed(context)) {
            cancelSessionNotifications(context);
            return;
        }
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int seq = Math.max(1, prefs.getInt(KEY_SESSION_SEQ, 1));
        String sTitle = prefs.getString(KEY_SESSION_TITLE, "");
        String sBody = prefs.getString(KEY_SESSION_BODY, "");
        String sKind = prefs.getString(KEY_SESSION_KIND, "note");
        boolean sPriv = prefs.getBoolean(KEY_SESSION_PRIVATE, false);
        String sFol = prefs.getString(KEY_SESSION_FOLDER, "");
        String sSub = prefs.getString(KEY_SESSION_SUB, "");
        String sCat = prefs.getString(KEY_SESSION_CAT, "");
        String sTag = prefs.getString(KEY_SESSION_TAG, "");
        String pinnedTarget = formatTargetSummary(prefs);

        String typeLabel = "article".equals(sKind) ? "Article" : ("file".equals(sKind) ? "File" : "Note");
        String spaceLabel = sPriv ? "Private" : "Standard";

        // ---- Card 1 (ID_QUICK): Compose Session (Title + Content + Folder / Subsection) ----
        String card1Title = "Session #" + seq + " · " + typeLabel + " (" + spaceLabel + ")"
                + (sTitle.isEmpty() ? "" : (" — " + sTitle));

        StringBuilder card1Big = new StringBuilder();
        card1Big.append("Title: ").append(sTitle.isEmpty() ? "(tap Title below)" : sTitle).append("\n");
        if (!sFol.isEmpty() || !sSub.isEmpty()) {
            card1Big.append("Session Location: ")
                    .append(sFol.isEmpty() ? "Root" : ("Folder: " + sFol))
                    .append(sSub.isEmpty() ? "" : (" · Subsection: " + sSub))
                    .append("\n");
        }
        card1Big.append("Content: ").append(sBody.isEmpty() ? "(tap Content below to write or merge text)" : sBody);
        String card1Short = sBody.isEmpty()
                ? (!sFol.isEmpty() || !sSub.isEmpty() ? ("Folder: " + sFol + " " + sSub) : "Inline session ready: enter Title, Content, Folder / Subsection")
                : sBody;

        Intent openAppIntent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openAppPi = PendingIntent.getActivity(context, 101, openAppIntent, immutableFlags());

        Intent repostIntent = new Intent(context, NoteActionReceiver.class).setAction(ACTION_REPOST_QUICK);
        PendingIntent repostPi = PendingIntent.getBroadcast(context, 102, repostIntent, immutableFlags());

        Notification.Builder b1 = builderFor(context, CHANNEL_QUICK)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(card1Title)
                .setContentText(card1Short)
                .setStyle(new Notification.BigTextStyle().bigText(card1Big.toString()))
                .setContentIntent(openAppPi)
                .setDeleteIntent(repostPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false);

        if (Build.VERSION.SDK_INT >= 20) {
            b1.setGroup(GROUP_SESSION);
            PendingIntent titlePi = PendingIntent.getBroadcast(context, 103,
                    new Intent(context, NoteActionReceiver.class).setAction(ACTION_QUICK_TITLE), mutableFlags());
            RemoteInput titleRi = new RemoteInput.Builder(EXTRA_TITLE).setLabel("Session Title...").setAllowFreeFormInput(true).build();
            b1.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_edit,
                    sTitle.isEmpty() ? "Title" : "Edit Title", titlePi).addRemoteInput(titleRi).build());

            PendingIntent bodyPi = PendingIntent.getBroadcast(context, 104,
                    new Intent(context, NoteActionReceiver.class).setAction(ACTION_SESSION_BODY), mutableFlags());
            RemoteInput bodyRi = new RemoteInput.Builder(EXTRA_BODY).setLabel("Write / Append Content...").setAllowFreeFormInput(true).build();
            b1.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_add,
                    sBody.isEmpty() ? "Content" : "Append", bodyPi).addRemoteInput(bodyRi).build());

            PendingIntent fsPi = PendingIntent.getBroadcast(context, 105,
                    new Intent(context, NoteActionReceiver.class).setAction(ACTION_SESSION_FOLDER_SUB), mutableFlags());
            RemoteInput fsRi = new RemoteInput.Builder(EXTRA_FOLDER_SUB)
                    .setLabel("Folder / Subsection (e.g. Work / Ideas)")
                    .setAllowFreeFormInput(true).build();
            b1.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_sort_by_size,
                    "Folder / Subsection", fsPi).addRemoteInput(fsRi).build());
        }
        if (Build.VERSION.SDK_INT < 26) b1.setPriority(Notification.PRIORITY_DEFAULT);
        if (Build.VERSION.SDK_INT >= 21) {
            b1.setCategory(Notification.CATEGORY_SERVICE);
            b1.setVisibility(Notification.VISIBILITY_PRIVATE);
        }

        // ---- Card 2 (ID_SESSION_CTRL): Type/Category/Tag + Pin Target + Save Session ----
        boolean hasPin = hasPinnedTarget(prefs);
        String targetLine = pinnedTarget.isEmpty() ? "Pinned Target: Default Notes Root" : ("Pinned Target: " + pinnedTarget);
        StringBuilder metaBig = new StringBuilder();
        metaBig.append(targetLine).append("\n");
        metaBig.append("Type: ").append(typeLabel).append(" · Space: ").append(spaceLabel);
        if (!sCat.isEmpty()) metaBig.append(" · Category: ").append(sCat);
        if (!sTag.isEmpty()) metaBig.append(" · Tag: #").append(sTag);
        metaBig.append("\nTap card to start a fresh blank session anytime.");

        PendingIntent newSessPi = PendingIntent.getBroadcast(context, 106,
                new Intent(context, NoteActionReceiver.class).setAction(ACTION_NEW_SESSION), immutableFlags());

        Notification.Builder b2 = builderFor(context, CHANNEL_QUICK)
                .setSmallIcon(android.R.drawable.ic_menu_save)
                .setContentTitle("Session Controls · " + typeLabel + (hasPin ? " (Targeted)" : ""))
                .setContentText(targetLine)
                .setStyle(new Notification.BigTextStyle().bigText(metaBig.toString()))
                .setContentIntent(newSessPi)
                .setDeleteIntent(repostPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false);

        if (Build.VERSION.SDK_INT >= 20) {
            b2.setGroup(GROUP_SESSION);
            PendingIntent metaPi = PendingIntent.getBroadcast(context, 107,
                    new Intent(context, NoteActionReceiver.class).setAction(ACTION_SESSION_META), mutableFlags());
            RemoteInput metaRi = new RemoteInput.Builder(EXTRA_META)
                    .setLabel("note|article|file, Category, #Tag")
                    .setAllowFreeFormInput(true).build();
            b2.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_manage,
                    "Category / Tag / Type", metaPi).addRemoteInput(metaRi).build());

            PendingIntent pinTgtPi = PendingIntent.getBroadcast(context, 108,
                    new Intent(context, NoteActionReceiver.class).setAction(ACTION_TOGGLE_TARGET), immutableFlags());
            String tgtBtnLabel = (!sFol.isEmpty() || !sSub.isEmpty() || !sCat.isEmpty() || !sTag.isEmpty())
                    ? "Pin Target"
                    : (hasPin ? "Clear Target" : "Set Target");
            b2.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_mylocation,
                    tgtBtnLabel, pinTgtPi).build());

            PendingIntent saveSessPi = PendingIntent.getBroadcast(context, 109,
                    new Intent(context, NoteActionReceiver.class).setAction(ACTION_SAVE_SESSION), immutableFlags());
            b2.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_save,
                    "Save Session", saveSessPi).build());
        }
        if (Build.VERSION.SDK_INT < 26) b2.setPriority(Notification.PRIORITY_DEFAULT);
        if (Build.VERSION.SDK_INT >= 21) {
            b2.setCategory(Notification.CATEGORY_SERVICE);
            b2.setVisibility(Notification.VISIBILITY_PRIVATE);
        }

        try {
            nm.notify(ID_QUICK, b1.build());
            nm.notify(ID_SESSION_CTRL, b2.build());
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

                if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_DEFAULT);
                if (Build.VERSION.SDK_INT >= 21) b.setVisibility(Notification.VISIBILITY_PRIVATE);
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
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    private static int mutableFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
    }
}
