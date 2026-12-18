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
 * Single-Tile Progressive Notification Capture + Pinned Notes + Exact Reminders (API 19-37).
 * Notification Capture uses ONE notification tile (ID 4101) with 4 stages of <=3 SystemUI actions:
 *   Stage 1: Title | Content | Type (Note / Article / File)
 *   Stage 2: Subsection | Folder | Category
 *   Stage 3: Tags | Set Target | Reset
 *   Stage 4: Done (only 1 button; saves accumulated fields & returns to Stage 1)
 * Zero data is saved until Done is used; Reset discards draft inputs cleanly back to Stage 1.
 */
final class NoteNotificationHelper {
    static final String CHANNEL_QUICK = "usn_quick_capture_v2";
    static final String CHANNEL_PINNED = "usn_pinned_notes_v2";
    static final String CHANNEL_REMINDERS = "usn_reminders_v1";

    static final String ACTION_STAGE_TITLE = "com.unique.select.notes.STAGE_TITLE";
    static final String ACTION_STAGE_CONTENT = "com.unique.select.notes.STAGE_CONTENT";
    static final String ACTION_STAGE_TYPE = "com.unique.select.notes.STAGE_TYPE";
    static final String ACTION_STAGE_SUB = "com.unique.select.notes.STAGE_SUB";
    static final String ACTION_STAGE_FOLDER = "com.unique.select.notes.STAGE_FOLDER";
    static final String ACTION_STAGE_CAT = "com.unique.select.notes.STAGE_CAT";
    static final String ACTION_STAGE_TAGS = "com.unique.select.notes.STAGE_TAGS";
    static final String ACTION_STAGE_SET_TARGET = "com.unique.select.notes.STAGE_SET_TARGET";
    static final String ACTION_STAGE_RESET = "com.unique.select.notes.STAGE_RESET";
    static final String ACTION_STAGE_DONE = "com.unique.select.notes.STAGE_DONE";

    static final String ACTION_CYCLE_TYPE = "com.unique.select.notes.CYCLE_TYPE";
    static final String ACTION_TOGGLE_TARGET = "com.unique.select.notes.TOGGLE_TARGET";
    static final String ACTION_REPOST_QUICK = "com.unique.select.notes.REPOST_QUICK";
    static final String ACTION_UNPIN_NOTE = "com.unique.select.notes.UNPIN_NOTE_NOTIF";
    static final String ACTION_COPY_TEXT = "com.unique.select.notes.COPY_NOTIF_TEXT";
    static final String ACTION_DISMISS_NOTIF = "com.unique.select.notes.DISMISS_NOTIF";
    static final String ACTION_FIRE_REMINDER = "com.unique.select.notes.FIRE_REMINDER";

    static final String EXTRA_INPUT = "tile_input";
    static final String EXTRA_NOTE_ID = "note_id";
    static final String EXTRA_COPY_TEXT = "copy_text";
    static final String EXTRA_NOTIF_ID = "notif_id";
    static final String EXTRA_REMINDER_ID = "reminder_id";

    static final int ID_QUICK = 4101;
    static final int ID_LEGACY_CTRL = 4102;
    static final String PREFS = "usn_notif_state";
    static final String REMINDER_PREFS = "usn_reminders_prefs";
    static final String KEY_QUICK_ENABLED = "quick_enabled";
    static final String KEY_USER_QUICK_PREF = "user_quick_pref";
    static final String KEY_STEALTH_SUPPRESSED = "stealth_suppressed";

    // Current tile draft keys (never persisted into app items until Done is tapped)
    static final String KEY_STAGE = "tile_stage"; // 1, 2, 3, 4
    static final String KEY_MASK_1 = "tile_mask_1"; // 1=Title, 2=Content, 4=Type -> 7 advances to 2
    static final String KEY_MASK_2 = "tile_mask_2"; // 1=Subsection, 2=Folder, 4=Category -> 7 advances to 3
    static final String KEY_MASK_3 = "tile_mask_3"; // 1=Tags, 2=SetTarget -> 3 advances to 4
    static final String KEY_DRAFT_TITLE = "tile_title";
    static final String KEY_DRAFT_BODY = "tile_body";
    static final String KEY_DRAFT_KIND = "tile_kind"; // note | article | file
    static final String KEY_DRAFT_PRIVATE = "tile_private";
    static final String KEY_DRAFT_SUB = "tile_sub";
    static final String KEY_DRAFT_FOLDER = "tile_folder";
    static final String KEY_DRAFT_CAT = "tile_cat";
    static final String KEY_DRAFT_TAGS = "tile_tags";

    // Persistent pinned target keys (retained until cleared)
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
            cancelCaptureNotification(context);
        }
    }

    private static void cancelCaptureNotification(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(ID_QUICK);
            nm.cancel(ID_LEGACY_CTRL);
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
        refreshAllCaptureSurfaces(context);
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
        refreshAllCaptureSurfaces(context);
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

    static JSONObject getDraftState(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject o = new JSONObject();
        try {
            int stage = p.getInt(KEY_STAGE, 1);
            if (stage < 1 || stage > 4) stage = 1;
            String kind = p.getString(KEY_DRAFT_KIND, "note");
            if (!"article".equals(kind) && !"file".equals(kind)) kind = "note";
            o.put("stage", stage);
            o.put("mask1", p.getInt(KEY_MASK_1, 0));
            o.put("mask2", p.getInt(KEY_MASK_2, 0));
            o.put("mask3", p.getInt(KEY_MASK_3, 0));
            o.put("title", p.getString(KEY_DRAFT_TITLE, ""));
            o.put("body", p.getString(KEY_DRAFT_BODY, ""));
            o.put("kind", kind);
            o.put("isPrivate", p.getBoolean(KEY_DRAFT_PRIVATE, false));
            o.put("sub", p.getString(KEY_DRAFT_SUB, ""));
            o.put("folder", p.getString(KEY_DRAFT_FOLDER, ""));
            o.put("cat", p.getString(KEY_DRAFT_CAT, ""));
            o.put("tags", p.getString(KEY_DRAFT_TAGS, ""));
            o.put("targetFolderId", p.getString(KEY_TARGET_FOLDER_ID, ""));
            o.put("targetFolder", p.getString(KEY_TARGET_FOLDER_NAME, ""));
            o.put("targetSubId", p.getString(KEY_TARGET_SUBSEC_ID, ""));
            o.put("targetSub", p.getString(KEY_TARGET_SUBSEC_NAME, ""));
            o.put("targetCat", p.getString(KEY_TARGET_CAT, ""));
            o.put("targetTag", p.getString(KEY_TARGET_TAG, ""));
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
        if (!tg.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append("Tags: ").append(tg); }
        return sb.toString();
    }

    private static boolean isSkipToken(String v) {
        String l = v == null ? "" : v.trim().toLowerCase();
        return l.equals("-") || l.equals("skip") || l.equals("next") || l.equals("none");
    }

    private static String parseKindToken(String raw, String fallback) {
        String l = raw == null ? "" : raw.trim().toLowerCase();
        if (l.contains("article")) return "article";
        if (l.contains("file")) return "file";
        if (l.contains("note")) return "note";
        return fallback;
    }

    // ---- 4-Stage Notification Tile Input Handlers ----

    static void submitTitle(Context context, String val, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if (!isSkipToken(v)) ed.putString(KEY_DRAFT_TITLE, v);
        int m1 = p.getInt(KEY_MASK_1, 0) | 1;
        ed.putInt(KEY_MASK_1, m1);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 1 && (m1 & 7) == 7) ed.putInt(KEY_STAGE, 2);
        ed.apply();
        refreshAllCaptureSurfaces(context);
    }

    static void submitContent(Context context, String val, boolean append, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if (!isSkipToken(v)) {
            if (append) {
                String prev = p.getString(KEY_DRAFT_BODY, "").trim();
                v = (!prev.isEmpty() && !v.isEmpty()) ? (prev + "\n\n" + v) : (v.isEmpty() ? prev : v);
            }
            ed.putString(KEY_DRAFT_BODY, v);
        }
        int m1 = p.getInt(KEY_MASK_1, 0) | 2;
        ed.putInt(KEY_MASK_1, m1);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 1 && (m1 & 7) == 7) ed.putInt(KEY_STAGE, 2);
        ed.apply();
        refreshAllCaptureSurfaces(context);
    }

    static void submitType(Context context, String rawType, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = rawType == null ? "" : rawType.trim();
        SharedPreferences.Editor ed = p.edit();
        String cur = p.getString(KEY_DRAFT_KIND, "note");
        if (!isSkipToken(v)) {
            String low = v.toLowerCase();
            if (low.contains("private")) ed.putBoolean(KEY_DRAFT_PRIVATE, true);
            else if (low.contains("standard")) ed.putBoolean(KEY_DRAFT_PRIVATE, false);
            ed.putString(KEY_DRAFT_KIND, parseKindToken(v, cur));
        }
        int m1 = p.getInt(KEY_MASK_1, 0) | 4;
        ed.putInt(KEY_MASK_1, m1);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 1 && (m1 & 7) == 7) ed.putInt(KEY_STAGE, 2);
        ed.apply();
        refreshAllCaptureSurfaces(context);
    }

    static void submitSubsection(Context context, String val, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_SUB, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_SUB, v);
        int m2 = p.getInt(KEY_MASK_2, 0) | 1;
        ed.putInt(KEY_MASK_2, m2);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 2 && (m2 & 7) == 7) ed.putInt(KEY_STAGE, 3);
        ed.apply();
        refreshAllCaptureSurfaces(context);
    }

    static void submitFolder(Context context, String val, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_FOLDER, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_FOLDER, v);
        int m2 = p.getInt(KEY_MASK_2, 0) | 2;
        ed.putInt(KEY_MASK_2, m2);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 2 && (m2 & 7) == 7) ed.putInt(KEY_STAGE, 3);
        ed.apply();
        refreshAllCaptureSurfaces(context);
    }

    static void submitCategory(Context context, String val, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_CAT, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_CAT, v);
        int m2 = p.getInt(KEY_MASK_2, 0) | 4;
        ed.putInt(KEY_MASK_2, m2);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 2 && (m2 & 7) == 7) ed.putInt(KEY_STAGE, 3);
        ed.apply();
        refreshAllCaptureSurfaces(context);
    }

    static void submitTags(Context context, String val, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_TAGS, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_TAGS, v);
        int m3 = p.getInt(KEY_MASK_3, 0) | 1;
        ed.putInt(KEY_MASK_3, m3);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 3 && (m3 & 3) == 3) ed.putInt(KEY_STAGE, 4);
        ed.apply();
        refreshAllCaptureSurfaces(context);
    }

    static String submitSetTarget(Context context, String rawCommand, boolean advanceIfAllDone) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cmd = rawCommand == null ? "" : rawCommand.trim().toLowerCase();
        String msg;
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equals(cmd)) {
            ed.remove(KEY_TARGET_FOLDER_ID).remove(KEY_TARGET_FOLDER_NAME)
                    .remove(KEY_TARGET_SUBSEC_ID).remove(KEY_TARGET_SUBSEC_NAME)
                    .remove(KEY_TARGET_CAT).remove(KEY_TARGET_TAG);
            msg = "Cleared persistent target.";
        } else if ("no".equals(cmd) || isSkipToken(cmd)) {
            msg = "Keeping current target.";
        } else {
            String sFol = p.getString(KEY_DRAFT_FOLDER, "").trim();
            String sSub = p.getString(KEY_DRAFT_SUB, "").trim();
            String sCat = p.getString(KEY_DRAFT_CAT, "").trim();
            String sTag = p.getString(KEY_DRAFT_TAGS, "").trim();
            if (!sFol.isEmpty() || !sSub.isEmpty() || !sCat.isEmpty() || !sTag.isEmpty()) {
                ed.putString(KEY_TARGET_FOLDER_ID, "").putString(KEY_TARGET_FOLDER_NAME, sFol)
                        .putString(KEY_TARGET_SUBSEC_ID, "").putString(KEY_TARGET_SUBSEC_NAME, sSub)
                        .putString(KEY_TARGET_CAT, sCat).putString(KEY_TARGET_TAG, sTag);
                msg = "Target saved.";
            } else {
                msg = "Current target kept.";
            }
        }
        int m3 = p.getInt(KEY_MASK_3, 0) | 2;
        ed.putInt(KEY_MASK_3, m3);
        if (advanceIfAllDone && p.getInt(KEY_STAGE, 1) == 3 && (m3 & 3) == 3) ed.putInt(KEY_STAGE, 4);
        ed.apply();
        refreshAllCaptureSurfaces(context);
        return msg;
    }

    static void updateFullWidgetDraft(Context context, String title, String body, String kind, boolean isPriv,
                                      String sub, String folder, String cat, String tags) {
        String k = ("article".equals(kind) || "file".equals(kind)) ? kind : "note";
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_DRAFT_TITLE, title == null ? "" : title.trim())
                .putString(KEY_DRAFT_BODY, body == null ? "" : body.trim())
                .putString(KEY_DRAFT_KIND, k)
                .putBoolean(KEY_DRAFT_PRIVATE, isPriv)
                .putString(KEY_DRAFT_SUB, sub == null ? "" : sub.trim())
                .putString(KEY_DRAFT_FOLDER, folder == null ? "" : folder.trim())
                .putString(KEY_DRAFT_CAT, cat == null ? "" : cat.trim())
                .putString(KEY_DRAFT_TAGS, tags == null ? "" : tags.trim())
                .apply();
        refreshAllCaptureSurfaces(context);
    }

    static String cycleDraftKind(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cur = p.getString(KEY_DRAFT_KIND, "note");
        String next = "note".equals(cur) ? "article" : ("article".equals(cur) ? "file" : "note");
        int m1 = p.getInt(KEY_MASK_1, 0) | 4;
        SharedPreferences.Editor ed = p.edit().putString(KEY_DRAFT_KIND, next).putInt(KEY_MASK_1, m1);
        if (p.getInt(KEY_STAGE, 1) == 1 && (m1 & 7) == 7) ed.putInt(KEY_STAGE, 2);
        ed.apply();
        refreshAllCaptureSurfaces(context);
        return next;
    }

    static String togglePinOrClearTarget(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String sFol = p.getString(KEY_DRAFT_FOLDER, "").trim();
        String sSub = p.getString(KEY_DRAFT_SUB, "").trim();
        String sCat = p.getString(KEY_DRAFT_CAT, "").trim();
        String sTag = p.getString(KEY_DRAFT_TAGS, "").trim();
        if (!sFol.isEmpty() || !sSub.isEmpty() || !sCat.isEmpty() || !sTag.isEmpty()) {
            p.edit().putString(KEY_TARGET_FOLDER_ID, "").putString(KEY_TARGET_FOLDER_NAME, sFol)
                    .putString(KEY_TARGET_SUBSEC_ID, "").putString(KEY_TARGET_SUBSEC_NAME, sSub)
                    .putString(KEY_TARGET_CAT, sCat).putString(KEY_TARGET_TAG, sTag)
                    .apply();
            refreshAllCaptureSurfaces(context);
            return "Target saved: " + formatTargetSummary(p);
        }
        if (hasPinnedTarget(p)) {
            clearNotifTargets(context);
            return "Cleared targets.";
        }
        return "Enter Folder, Subsection, Category, or Tags first to set target.";
    }

    static void resetAllCaptureInputs(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_STAGE, 1)
                .putInt(KEY_MASK_1, 0)
                .putInt(KEY_MASK_2, 0)
                .putInt(KEY_MASK_3, 0)
                .putString(KEY_DRAFT_TITLE, "")
                .putString(KEY_DRAFT_BODY, "")
                .putString(KEY_DRAFT_KIND, "note")
                .putBoolean(KEY_DRAFT_PRIVATE, false)
                .putString(KEY_DRAFT_SUB, "")
                .putString(KEY_DRAFT_FOLDER, "")
                .putString(KEY_DRAFT_CAT, "")
                .putString(KEY_DRAFT_TAGS, "")
                .apply();
        refreshAllCaptureSurfaces(context);
    }

    static String commitAndResetToStart(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String title = p.getString(KEY_DRAFT_TITLE, "").trim();
        String body = p.getString(KEY_DRAFT_BODY, "").trim();
        if (title.isEmpty() && body.isEmpty()) {
            resetAllCaptureInputs(context);
            return null;
        }
        String kind = p.getString(KEY_DRAFT_KIND, "note");
        if (!"article".equals(kind) && !"file".equals(kind)) kind = "note";
        boolean isPriv = p.getBoolean(KEY_DRAFT_PRIVATE, false);

        String sFol = p.getString(KEY_DRAFT_FOLDER, "").trim();
        String sSub = p.getString(KEY_DRAFT_SUB, "").trim();
        String sCat = p.getString(KEY_DRAFT_CAT, "").trim();
        String sTag = p.getString(KEY_DRAFT_TAGS, "").trim();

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

        resetAllCaptureInputs(context);
        MainActivity.notifyLiveUpdate("window.syncFromNativeQueue&&window.syncFromNativeQueue()");
        String kindLabel = "article".equals(kind) ? "Article" : ("file".equals(kind) ? "File" : "Note");
        return "Saved " + kindLabel + ": " + title;
    }

    static void refreshAllCaptureSurfaces(Context context) {
        showQuickCapture(context);
        NotesWidgetStorage.updateAllWidgets(context);
    }

    static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            NotificationChannel quick = new NotificationChannel(CHANNEL_QUICK, "Quick Capture", NotificationManager.IMPORTANCE_DEFAULT);
            quick.setDescription("Step-by-step inline capture for Title, Content, Type, Subsection, Folder, Category, Tags, Targets & Done.");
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
            cancelCaptureNotification(context);
            return;
        }
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.cancel(ID_LEGACY_CTRL); // Strictly 1 single notification tile!

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int stage = prefs.getInt(KEY_STAGE, 1);
        if (stage < 1 || stage > 4) stage = 1;
        int m1 = prefs.getInt(KEY_MASK_1, 0);
        int m2 = prefs.getInt(KEY_MASK_2, 0);
        int m3 = prefs.getInt(KEY_MASK_3, 0);

        String dTitle = prefs.getString(KEY_DRAFT_TITLE, "");
        String dBody = prefs.getString(KEY_DRAFT_BODY, "");
        String dKind = prefs.getString(KEY_DRAFT_KIND, "note");
        String dSub = prefs.getString(KEY_DRAFT_SUB, "");
        String dFol = prefs.getString(KEY_DRAFT_FOLDER, "");
        String dCat = prefs.getString(KEY_DRAFT_CAT, "");
        String dTags = prefs.getString(KEY_DRAFT_TAGS, "");
        String targetStr = formatTargetSummary(prefs);

        String typeLabel = "article".equals(dKind) ? "Article" : ("file".equals(dKind) ? "File" : "Note");
        String titleBar = !dTitle.isEmpty()
                ? (dTitle + " · " + typeLabel)
                : (stage == 4 ? "Ready · Tap Done" : ("Notes · Step " + stage + "/4"));

        // Minimal, crystal-clear snippet of every recorded input so far
        StringBuilder snippet = new StringBuilder();
        if (!dTitle.isEmpty() || !dBody.isEmpty() || (m1 & 4) != 0) {
            snippet.append("Title: ").append(dTitle.isEmpty() ? "-" : dTitle)
                    .append(" · Type: ").append(typeLabel);
        }
        if (!dBody.isEmpty()) {
            if (snippet.length() > 0) snippet.append("\n");
            snippet.append("Content: ").append(dBody.length() > 120 ? (dBody.substring(0, 120) + "...") : dBody);
        }
        if (!dSub.isEmpty() || !dFol.isEmpty() || !dCat.isEmpty() || !dTags.isEmpty()) {
            if (snippet.length() > 0) snippet.append("\n");
            StringBuilder mLine = new StringBuilder();
            if (!dSub.isEmpty()) mLine.append("Subsection: ").append(dSub);
            if (!dFol.isEmpty()) { if (mLine.length() > 0) mLine.append(" · "); mLine.append("Folder: ").append(dFol); }
            if (!dCat.isEmpty()) { if (mLine.length() > 0) mLine.append(" · "); mLine.append("Category: ").append(dCat); }
            if (!dTags.isEmpty()) { if (mLine.length() > 0) mLine.append(" · "); mLine.append("Tags: ").append(dTags); }
            snippet.append(mLine);
        }
        if (!targetStr.isEmpty()) {
            if (snippet.length() > 0) snippet.append("\n");
            snippet.append("Target: ").append(targetStr);
        }
        if (snippet.length() == 0) {
            snippet.append("Enter Title, Content & Type inline.");
        }
        String compactText = snippet.toString().replace("\n", " | ");

        PendingIntent repostPi = PendingIntent.getBroadcast(context, 102,
                new Intent(context, NoteActionReceiver.class).setAction(ACTION_REPOST_QUICK), immutableFlags());
        PendingIntent tapPi = PendingIntent.getBroadcast(context, 101,
                new Intent(context, NoteActionReceiver.class).setAction(ACTION_REPOST_QUICK), immutableFlags());

        Notification.Builder b = builderFor(context, CHANNEL_QUICK)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(titleBar)
                .setContentText(compactText)
                .setStyle(new Notification.BigTextStyle().bigText(snippet.toString()))
                .setContentIntent(tapPi)
                .setDeleteIntent(repostPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false);

        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_DEFAULT);
        if (Build.VERSION.SDK_INT >= 21) {
            b.setCategory(Notification.CATEGORY_SERVICE);
            b.setVisibility(Notification.VISIBILITY_PRIVATE);
        }

        if (Build.VERSION.SDK_INT >= 20) {
            if (stage == 1) {
                addRiAction(b, context, 111, ACTION_STAGE_TITLE,
                        (m1 & 1) != 0 ? "Title ✓" : "Title", "Enter Title (or - to skip)...");
                addRiAction(b, context, 112, ACTION_STAGE_CONTENT,
                        (m1 & 2) != 0 ? "Content ✓" : "Content", "Enter Content (or - to skip)...");
                addRiAction(b, context, 113, ACTION_STAGE_TYPE,
                        (m1 & 4) != 0 ? "Type ✓" : "Type", "Type Note, Article, or File...");
            } else if (stage == 2) {
                addRiAction(b, context, 121, ACTION_STAGE_SUB,
                        (m2 & 1) != 0 ? "Subsection ✓" : "Subsection", "Subsection name or # (or - to skip)...");
                addRiAction(b, context, 122, ACTION_STAGE_FOLDER,
                        (m2 & 2) != 0 ? "Folder ✓" : "Folder", "Folder name or # (or - to skip)...");
                addRiAction(b, context, 123, ACTION_STAGE_CAT,
                        (m2 & 4) != 0 ? "Category ✓" : "Category", "Category name (or - to skip)...");
            } else if (stage == 3) {
                addRiAction(b, context, 131, ACTION_STAGE_TAGS,
                        (m3 & 1) != 0 ? "Tags ✓" : "Tags", "Tags (a, b) or - to skip...");
                addRiAction(b, context, 132, ACTION_STAGE_SET_TARGET,
                        (m3 & 2) != 0 ? "Set Target ✓" : "Set Target", "Type yes (pin), no (once), or clear");
                PendingIntent rstPi = PendingIntent.getBroadcast(context, 133,
                        new Intent(context, NoteActionReceiver.class).setAction(ACTION_STAGE_RESET), immutableFlags());
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_revert, "Reset", rstPi).build());
            } else {
                // Stage 4: ONLY ONE option: Done
                PendingIntent donePi = PendingIntent.getBroadcast(context, 141,
                        new Intent(context, NoteActionReceiver.class).setAction(ACTION_STAGE_DONE), immutableFlags());
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_save, "Done", donePi).build());
            }
        }

        try {
            nm.notify(ID_QUICK, b.build());
        } catch (SecurityException ignored) { }
    }

    @SuppressWarnings("deprecation")
    private static void addRiAction(Notification.Builder b, Context ctx, int req, String action,
                                    String btnLabel, String hint) {
        if (Build.VERSION.SDK_INT < 20) return;
        PendingIntent pi = PendingIntent.getBroadcast(ctx, req,
                new Intent(ctx, NoteActionReceiver.class).setAction(action), mutableFlags());
        RemoteInput ri = new RemoteInput.Builder(EXTRA_INPUT).setLabel(hint).setAllowFreeFormInput(true).build();
        b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_edit, btnLabel, pi).addRemoteInput(ri).build());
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

    // ---- Scheduled Date/Time Reminders ----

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
