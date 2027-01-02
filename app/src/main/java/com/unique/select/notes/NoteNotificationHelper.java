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
 * Single-Tile Step-by-Step Notification Capture + Pinned Notes + Exact Reminders (API 19-37).
 * Uses synchronous .commit() and foreground broadcasts (Intent.FLAG_RECEIVER_FOREGROUND) so ALL
 * notification actions work reliably whether the app is opened, backgrounded, or closed.
 * Reset on the Notification Tile requires entering and sending "reset" before clearing.
 */
final class NoteNotificationHelper {
    static final String CHANNEL_QUICK = "usn_quick_capture_v2";
    static final String CHANNEL_PINNED = "usn_pinned_notes_v2";
    static final String CHANNEL_REMINDERS = "usn_reminders_v1";
    static final String CHANNEL_PROGRESS = "usn_transfer_progress_v1";
    static final String CHANNEL_PROGRESS_DONE = "usn_transfer_done_v1";
    static final String CHANNEL_MEDIA_PLAYBACK = "usn_media_playback_v1";

    static final String ACTION_MEDIA_PREV = "com.unique.select.notes.MEDIA_PREV";
    static final String ACTION_MEDIA_REW = "com.unique.select.notes.MEDIA_REW";
    static final String ACTION_MEDIA_TOGGLE = "com.unique.select.notes.MEDIA_TOGGLE";
    static final String ACTION_MEDIA_FWD = "com.unique.select.notes.MEDIA_FWD";
    static final String ACTION_MEDIA_NEXT = "com.unique.select.notes.MEDIA_NEXT";
    static final String ACTION_MEDIA_STOP = "com.unique.select.notes.MEDIA_STOP";
    static final int ID_MEDIA_PLAYBACK = 4199;
    static final String KEY_MEDIA_STATE_JSON = "active_media_notif_json";

    static final String ACTION_STAGE_TITLE = "com.unique.select.notes.STAGE_TITLE";
    static final String ACTION_STAGE_CONTENT = "com.unique.select.notes.STAGE_CONTENT";
    static final String ACTION_STAGE_TYPE = "com.unique.select.notes.STAGE_TYPE";
    static final String ACTION_STAGE_SUB = "com.unique.select.notes.STAGE_SUB";
    static final String ACTION_STAGE_FOLDER = "com.unique.select.notes.STAGE_FOLDER";
    static final String ACTION_STAGE_CAT = "com.unique.select.notes.STAGE_CAT";
    static final String ACTION_STAGE_TAGS = "com.unique.select.notes.STAGE_TAGS";
    static final String ACTION_STAGE_RESET = "com.unique.select.notes.STAGE_RESET";
    static final String ACTION_STAGE_DONE = "com.unique.select.notes.STAGE_DONE";

    // Inline Widget-only controls (zero floating window)
    static final String ACTION_WIDGET_PREV = "com.unique.select.notes.WIDGET_PREV";
    static final String ACTION_WIDGET_NEXT = "com.unique.select.notes.WIDGET_NEXT";
    static final String ACTION_WIDGET_SET_KIND = "com.unique.select.notes.WIDGET_SET_KIND";
    static final String ACTION_WIDGET_TOGGLE_SPACE = "com.unique.select.notes.WIDGET_TOGGLE_SPACE";
    static final String ACTION_WIDGET_SET_SPACE = "com.unique.select.notes.WIDGET_SET_SPACE";
    static final String ACTION_WIDGET_PICK_ITEM = "com.unique.select.notes.WIDGET_PICK_ITEM";
    static final String ACTION_WIDGET_RESET_ASK = "com.unique.select.notes.WIDGET_RESET_ASK";
    static final String ACTION_WIDGET_RESET_CANCEL = "com.unique.select.notes.WIDGET_RESET_CANCEL";
    static final String ACTION_WIDGET_RESET_CONFIRM = "com.unique.select.notes.WIDGET_RESET_CONFIRM";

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
    static final String EXTRA_PICK_KIND = "pick_kind";
    static final String EXTRA_PICK_PRIV = "pick_priv";
    static final String EXTRA_PICK_VAL = "pick_val";
    static final String EXTRA_PICK_STAGE = "pick_stage";

    static final int ID_QUICK = 4101;
    static final int ID_LEGACY_CTRL = 4102;
    static final int ID_TRANSFER_PROGRESS = 7001;
    static final String PREFS = "usn_notif_state";
    static final String REMINDER_PREFS = "usn_reminders_prefs";
    static final String KEY_QUICK_ENABLED = "quick_enabled";
    static final String KEY_USER_QUICK_PREF = "user_quick_pref";
    static final String KEY_STEALTH_SUPPRESSED = "stealth_suppressed";

    static final String KEY_STAGE = "tile_stage"; // 1..7
    static final String KEY_WIDGET_RESET_ARMED = "widget_reset_armed";
    static final String KEY_LAST_WIDGET_CTRL = "last_widget_ctrl";
    static final String KEY_DRAFT_SESSION_ID = "tile_draft_sid";
    static final String KEY_DRAFT_SESSION_TS = "tile_draft_ts";
    static final String KEY_DRAFT_TITLE = "tile_title";
    static final String KEY_DRAFT_BODY = "tile_body";
    static final String KEY_DRAFT_KIND = "tile_kind";
    static final String KEY_DRAFT_PRIV_STR = "tile_private_str";
    static final String KEY_DRAFT_SUB = "tile_sub";
    static final String KEY_DRAFT_FOLDER = "tile_folder";
    static final String KEY_DRAFT_CAT = "tile_cat";
    static final String KEY_DRAFT_TAGS = "tile_tags";

    // Persistent Settings -> Notification Tile Targets
    static final String KEY_TARGET_KIND = "target_kind";
    static final String KEY_TARGET_PRIVATE = "target_private";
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
                .commit();
    }

    static void setStealthSuppressed(Context context, boolean suppressed) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean visible = !suppressed && p.getBoolean(KEY_USER_QUICK_PREF, true);
        p.edit().putBoolean(KEY_STEALTH_SUPPRESSED, suppressed)
                .putBoolean(KEY_QUICK_ENABLED, visible)
                .commit();
        if (visible) {
            showQuickCapture(context);
        } else {
            cancelCaptureNotification(context);
        }
    }

    private static void cancelCaptureNotification(Context context) {
        cancelCaptureNotificationDirect(context);
    }

    static void cancelCaptureNotificationDirect(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(ID_QUICK);
            nm.cancel(ID_LEGACY_CTRL);
        }
    }

    static synchronized boolean hasPendingItems(Context context) {
        if (context == null) return false;
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String nRaw = p.getString(KEY_PENDING_NOTES, "[]");
        String uRaw = p.getString(KEY_PENDING_UNPINS, "[]");
        return (nRaw != null && !nRaw.trim().equals("[]") && !nRaw.trim().isEmpty())
                || (uRaw != null && !uRaw.trim().equals("[]") && !uRaw.trim().isEmpty());
    }

    static void setNotifTargetsJson(Context context, String jsonStr) {
        try {
            JSONObject obj = new JSONObject(jsonStr == null ? "{}" : jsonStr);
            String k = obj.optString("kind", "note");
            if (!"article".equals(k) && !"file".equals(k)) k = "note";
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_TARGET_KIND, k)
                    .putBoolean(KEY_TARGET_PRIVATE, obj.optBoolean("isPrivate", false))
                    .putString(KEY_TARGET_FOLDER_ID, obj.optString("folderId", "").trim())
                    .putString(KEY_TARGET_FOLDER_NAME, obj.optString("folderName", "").trim())
                    .putString(KEY_TARGET_SUBSEC_ID, obj.optString("subSectionId", "").trim())
                    .putString(KEY_TARGET_SUBSEC_NAME, obj.optString("subSectionName", "").trim())
                    .putString(KEY_TARGET_CAT, obj.optString("category", "").trim())
                    .putString(KEY_TARGET_TAG, obj.optString("tag", "").trim())
                    .commit();
        } catch (Exception ignored) { }
        refreshAllCaptureSurfaces(context);
    }

    static void clearNotifTargets(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_TARGET_KIND)
                .remove(KEY_TARGET_PRIVATE)
                .remove(KEY_TARGET_FOLDER_ID)
                .remove(KEY_TARGET_FOLDER_NAME)
                .remove(KEY_TARGET_SUBSEC_ID)
                .remove(KEY_TARGET_SUBSEC_NAME)
                .remove(KEY_TARGET_CAT)
                .remove(KEY_TARGET_TAG)
                .commit();
        refreshAllCaptureSurfaces(context);
    }

    static JSONObject getNotifTargets(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject o = new JSONObject();
        try {
            o.put("kind", p.getString(KEY_TARGET_KIND, "note"));
            o.put("isPrivate", p.getBoolean(KEY_TARGET_PRIVATE, false));
            o.put("folderId", p.getString(KEY_TARGET_FOLDER_ID, ""));
            o.put("folderName", p.getString(KEY_TARGET_FOLDER_NAME, ""));
            o.put("subSectionId", p.getString(KEY_TARGET_SUBSEC_ID, ""));
            o.put("subSectionName", p.getString(KEY_TARGET_SUBSEC_NAME, ""));
            o.put("category", p.getString(KEY_TARGET_CAT, ""));
            o.put("tag", p.getString(KEY_TARGET_TAG, ""));
        } catch (Exception ignored) { }
        return o;
    }

    static JSONObject getDraftState(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject o = new JSONObject();
        try {
            int stage = p.getInt(KEY_STAGE, 1);
            if (stage < 1 || stage > 7) stage = 1;
            String rawKind = p.getString(KEY_DRAFT_KIND, "");
            boolean kindSet = !rawKind.isEmpty();
            String dKind = rawKind;
            if (dKind.isEmpty()) dKind = p.getString(KEY_TARGET_KIND, "note");
            if (!"article".equals(dKind) && !"file".equals(dKind)) dKind = "note";

            String dPrivStr = p.getString(KEY_DRAFT_PRIV_STR, "");
            boolean spaceSet = !dPrivStr.isEmpty();
            boolean isPriv = dPrivStr.isEmpty() ? p.getBoolean(KEY_TARGET_PRIVATE, false) : "true".equals(dPrivStr);

            o.put("stage", stage);
            o.put("resetArmed", p.getBoolean(KEY_WIDGET_RESET_ARMED, false));
            o.put("lastCtrl", p.getString(KEY_LAST_WIDGET_CTRL, ""));
            o.put("kindSet", kindSet);
            o.put("spaceSet", spaceSet);
            o.put("draftId", p.getString(KEY_DRAFT_SESSION_ID, ""));
            o.put("title", p.getString(KEY_DRAFT_TITLE, ""));
            o.put("body", p.getString(KEY_DRAFT_BODY, ""));
            o.put("kind", dKind);
            o.put("isPrivate", isPriv);
            o.put("sub", p.getString(KEY_DRAFT_SUB, ""));
            o.put("folder", p.getString(KEY_DRAFT_FOLDER, ""));
            o.put("cat", p.getString(KEY_DRAFT_CAT, ""));
            o.put("tags", p.getString(KEY_DRAFT_TAGS, ""));
            o.put("targetKind", p.getString(KEY_TARGET_KIND, "note"));
            o.put("targetPrivate", p.getBoolean(KEY_TARGET_PRIVATE, false));
            o.put("targetFolderId", p.getString(KEY_TARGET_FOLDER_ID, ""));
            o.put("targetFolder", p.getString(KEY_TARGET_FOLDER_NAME, ""));
            o.put("targetSubId", p.getString(KEY_TARGET_SUBSEC_ID, ""));
            o.put("targetSub", p.getString(KEY_TARGET_SUBSEC_NAME, ""));
            o.put("targetCat", p.getString(KEY_TARGET_CAT, ""));
            o.put("targetTag", p.getString(KEY_TARGET_TAG, ""));
        } catch (Exception ignored) { }
        return o;
    }

    static String formatTargetSummary(SharedPreferences p) {
        StringBuilder sb = new StringBuilder();
        String tk = p.getString(KEY_TARGET_KIND, "note");
        boolean tp = p.getBoolean(KEY_TARGET_PRIVATE, false);
        String fn = p.getString(KEY_TARGET_FOLDER_NAME, "");
        String sn = p.getString(KEY_TARGET_SUBSEC_NAME, "");
        String ct = p.getString(KEY_TARGET_CAT, "");
        String tg = p.getString(KEY_TARGET_TAG, "");
        if (tp) sb.append("Private");
        if (!"note".equals(tk)) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("article".equals(tk) ? "Article" : "File");
        }
        if (!sn.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append("Sub: ").append(sn); }
        if (!fn.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append("Folder: ").append(fn); }
        if (!ct.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append("Cat: ").append(ct); }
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

    // ---- Step Navigation & Inline Widget Actions ----

    static void stepStageBy(Context context, int delta) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int cur = p.getInt(KEY_STAGE, 1);
        int next = cur + delta;
        if (next < 1) next = 7;
        if (next > 7) next = 1;
        String ctrlTag = delta < 0 ? "prev" : "next";
        p.edit().putInt(KEY_STAGE, next)
                .putBoolean(KEY_WIDGET_RESET_ARMED, false)
                .putString(KEY_LAST_WIDGET_CTRL, ctrlTag)
                .commit();
        refreshAllCaptureSurfaces(context);
    }

    static void setWidgetResetArmed(Context context, boolean armed) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_WIDGET_RESET_ARMED, armed)
                .putString(KEY_LAST_WIDGET_CTRL, armed ? "reset_ask" : "reset_cancel")
                .commit();
        NotesWidgetStorage.updateAllWidgets(context);
    }

    static void setWidgetKindDirect(Context context, String kind) {
        String k = ("article".equals(kind) || "file".equals(kind)) ? kind : "note";
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString(KEY_DRAFT_KIND, k)
                .putInt(KEY_STAGE, 3)
                .putBoolean(KEY_WIDGET_RESET_ARMED, false)
                .putString(KEY_LAST_WIDGET_CTRL, "kind_" + k)
                .commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void setWidgetSpaceDirect(Context context, boolean priv) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString(KEY_DRAFT_PRIV_STR, priv ? "true" : "false")
                .putBoolean(KEY_WIDGET_RESET_ARMED, false)
                .putString(KEY_LAST_WIDGET_CTRL, priv ? "space_priv" : "space_std")
                .commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void toggleWidgetSpaceDirect(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String dPriv = p.getString(KEY_DRAFT_PRIV_STR, "");
        boolean cur = dPriv.isEmpty() ? p.getBoolean(KEY_TARGET_PRIVATE, false) : "true".equals(dPriv);
        boolean nextPriv = !cur;
        p.edit().putString(KEY_DRAFT_PRIV_STR, nextPriv ? "true" : "false")
                .putString(KEY_LAST_WIDGET_CTRL, "space_header")
                .commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    // ---- 7-Stage Step-by-Step Handlers ([Field] | Reset | Done) ----

    static void submitTitle(Context context, String val) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if (!isSkipToken(v)) ed.putString(KEY_DRAFT_TITLE, v);
        ed.putInt(KEY_STAGE, 2).putBoolean(KEY_WIDGET_RESET_ARMED, false).putString(KEY_LAST_WIDGET_CTRL, "field_submit");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void submitContent(Context context, String val) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if (!isSkipToken(v)) {
            String prev = p.getString(KEY_DRAFT_BODY, "").trim();
            String next = (!prev.isEmpty() && !v.isEmpty()) ? (prev + "\n\n" + v) : (v.isEmpty() ? prev : v);
            ed.putString(KEY_DRAFT_BODY, next);
        }
        ed.putInt(KEY_STAGE, 3).putBoolean(KEY_WIDGET_RESET_ARMED, false).putString(KEY_LAST_WIDGET_CTRL, "field_submit");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void submitType(Context context, String rawType) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = rawType == null ? "" : rawType.trim();
        SharedPreferences.Editor ed = p.edit();
        if (!isSkipToken(v) && !v.isEmpty()) {
            String low = v.toLowerCase();
            if (low.contains("private")) ed.putString(KEY_DRAFT_PRIV_STR, "true");
            else if (low.contains("standard")) ed.putString(KEY_DRAFT_PRIV_STR, "false");
            String fallback = p.getString(KEY_DRAFT_KIND, "");
            if (fallback.isEmpty()) fallback = p.getString(KEY_TARGET_KIND, "note");
            ed.putString(KEY_DRAFT_KIND, parseKindToken(v, fallback));
        }
        ed.putInt(KEY_STAGE, 4).putBoolean(KEY_WIDGET_RESET_ARMED, false).putString(KEY_LAST_WIDGET_CTRL, "field_submit");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void submitSubsection(Context context, String val) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_SUB, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_SUB, v);
        ed.putInt(KEY_STAGE, 5).putBoolean(KEY_WIDGET_RESET_ARMED, false).putString(KEY_LAST_WIDGET_CTRL, "pick_stage_4");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void submitFolder(Context context, String val) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_FOLDER, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_FOLDER, v);
        ed.putInt(KEY_STAGE, 6).putBoolean(KEY_WIDGET_RESET_ARMED, false).putString(KEY_LAST_WIDGET_CTRL, "pick_stage_5");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void submitCategory(Context context, String val) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_CAT, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_CAT, v);
        ed.putInt(KEY_STAGE, 7).putBoolean(KEY_WIDGET_RESET_ARMED, false).putString(KEY_LAST_WIDGET_CTRL, "pick_stage_6");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    static void submitTags(Context context, String val) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String v = val == null ? "" : val.trim();
        SharedPreferences.Editor ed = p.edit();
        if ("clear".equalsIgnoreCase(v)) ed.putString(KEY_DRAFT_TAGS, "");
        else if (!isSkipToken(v)) ed.putString(KEY_DRAFT_TAGS, v);
        ed.putInt(KEY_STAGE, 7).putBoolean(KEY_WIDGET_RESET_ARMED, false).putString(KEY_LAST_WIDGET_CTRL, "pick_stage_6");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    private static boolean hasAnyDraftContent(SharedPreferences p) {
        return !p.getString(KEY_DRAFT_TITLE, "").trim().isEmpty()
                || !p.getString(KEY_DRAFT_BODY, "").trim().isEmpty()
                || !p.getString(KEY_DRAFT_SUB, "").trim().isEmpty()
                || !p.getString(KEY_DRAFT_FOLDER, "").trim().isEmpty()
                || !p.getString(KEY_DRAFT_CAT, "").trim().isEmpty()
                || !p.getString(KEY_DRAFT_TAGS, "").trim().isEmpty();
    }

    private static JSONObject buildResolvedPayload(SharedPreferences p, String opName, String draftId, long createdAt) throws Exception {
        String title = p.getString(KEY_DRAFT_TITLE, "").trim();
        String body = p.getString(KEY_DRAFT_BODY, "").trim();

        String dKind = p.getString(KEY_DRAFT_KIND, "");
        String kind = dKind.isEmpty() ? p.getString(KEY_TARGET_KIND, "note") : dKind;
        if (!"article".equals(kind) && !"file".equals(kind)) kind = "note";

        String dPrivStr = p.getString(KEY_DRAFT_PRIV_STR, "");
        boolean isPriv = dPrivStr.isEmpty() ? p.getBoolean(KEY_TARGET_PRIVATE, false) : "true".equals(dPrivStr);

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

        if ("commit".equals(opName) && title.isEmpty()) {
            if (!body.isEmpty()) {
                int nl = body.indexOf('\n');
                title = nl > 0 ? body.substring(0, Math.min(nl, 60)).trim() : (body.length() > 40 ? body.substring(0, 40).trim() : body);
            } else {
                title = !cat.isEmpty() ? cat : (!folNm.isEmpty() ? folNm : (!subNm.isEmpty() ? subNm : "Untitled"));
            }
        }

        return new JSONObject()
                .put("op", opName)
                .put("draftId", draftId)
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
                .put("createdAt", createdAt)
                .put("updatedAt", System.currentTimeMillis());
    }

    private static synchronized void upsertPendingQueue(SharedPreferences p, String draftId, JSONObject entry) {
        try {
            JSONArray prev = new JSONArray(p.getString(KEY_PENDING_NOTES, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < prev.length(); i++) {
                JSONObject item = prev.optJSONObject(i);
                if (item == null) continue;
                if (draftId != null && !draftId.isEmpty() && draftId.equals(item.optString("draftId", ""))) {
                    continue;
                }
                next.put(item);
            }
            if (entry != null) next.put(entry);
            p.edit().putString(KEY_PENDING_NOTES, next.toString()).commit();
        } catch (Exception ignored) { }
    }

    private static void syncInProgressDraftToApp(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!hasAnyDraftContent(p)) return;
        String sid = p.getString(KEY_DRAFT_SESSION_ID, "");
        long ts = p.getLong(KEY_DRAFT_SESSION_TS, 0L);
        if (sid.isEmpty()) {
            long nowMs = System.currentTimeMillis();
            sid = "tile_draft_" + nowMs;
            ts = nowMs;
            p.edit().putString(KEY_DRAFT_SESSION_ID, sid).putLong(KEY_DRAFT_SESSION_TS, ts).commit();
        }
        try {
            JSONObject obj = buildResolvedPayload(p, "upsert_draft", sid, ts);
            upsertPendingQueue(p, sid, obj);
            MainActivity.notifyLiveUpdate("window.onWidgetPendingSync&&window.onWidgetPendingSync()");
        } catch (Exception ignored) { }
    }

    static void resetAllCaptureInputs(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String sid = p.getString(KEY_DRAFT_SESSION_ID, "");
        if (!sid.isEmpty()) {
            try {
                JSONObject del = new JSONObject().put("op", "discard_draft").put("draftId", sid);
                upsertPendingQueue(p, sid, del);
                MainActivity.notifyLiveUpdate("window.onWidgetPendingSync&&window.onWidgetPendingSync()");
            } catch (Exception ignored) { }
        }
        clearStagedFieldsOnly(p);
        refreshAllCaptureSurfaces(context);
    }

    private static void clearStagedFieldsOnly(SharedPreferences p) {
        p.edit()
                .putInt(KEY_STAGE, 1)
                .putBoolean(KEY_WIDGET_RESET_ARMED, false)
                .putString(KEY_LAST_WIDGET_CTRL, "")
                .putString(KEY_DRAFT_SESSION_ID, "")
                .putLong(KEY_DRAFT_SESSION_TS, 0L)
                .putString(KEY_DRAFT_TITLE, "")
                .putString(KEY_DRAFT_BODY, "")
                .putString(KEY_DRAFT_KIND, "")
                .putString(KEY_DRAFT_PRIV_STR, "")
                .putString(KEY_DRAFT_SUB, "")
                .putString(KEY_DRAFT_FOLDER, "")
                .putString(KEY_DRAFT_CAT, "")
                .putString(KEY_DRAFT_TAGS, "")
                .commit();
    }

    static String commitAndResetToStart(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!hasAnyDraftContent(p)) {
            clearStagedFieldsOnly(p);
            refreshAllCaptureSurfaces(context);
            return null;
        }
        String sid = p.getString(KEY_DRAFT_SESSION_ID, "");
        long ts = p.getLong(KEY_DRAFT_SESSION_TS, System.currentTimeMillis());
        String savedKind = "note";
        String savedTitle = "";
        try {
            JSONObject obj = buildResolvedPayload(p, "commit", sid, ts);
            savedKind = obj.optString("kind", "note");
            savedTitle = obj.optString("title", "");
            upsertPendingQueue(p, sid, obj);
        } catch (Exception ignored) { }

        clearStagedFieldsOnly(p);
        refreshAllCaptureSurfaces(context);
        MainActivity.notifyLiveUpdate("window.syncFromNativeQueue&&window.syncFromNativeQueue()&&window.render&&window.render()");
        String kindLabel = "article".equals(savedKind) ? "Article" : ("file".equals(savedKind) ? "File" : "Note");
        return "Saved " + kindLabel + ": " + savedTitle;
    }

    /** Saves current tile capture into Drafts and resets capture stages back to Title. */
    static String saveDraftAndResetToStart(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!hasAnyDraftContent(p)) {
            clearStagedFieldsOnly(p);
            refreshAllCaptureSurfaces(context);
            return null;
        }
        String sid = p.getString(KEY_DRAFT_SESSION_ID, "");
        long ts = p.getLong(KEY_DRAFT_SESSION_TS, 0L);
        if (sid.isEmpty()) {
            long nowMs = System.currentTimeMillis();
            sid = "tile_draft_" + nowMs;
            ts = nowMs;
        }
        try {
            JSONObject obj = buildResolvedPayload(p, "upsert_draft", sid, ts);
            upsertPendingQueue(p, sid, obj);
        } catch (Exception ignored) { }

        clearStagedFieldsOnly(p);
        refreshAllCaptureSurfaces(context);
        MainActivity.notifyLiveUpdate("window.syncFromNativeQueue&&window.syncFromNativeQueue()&&window.render&&window.render()");
        return "Saved to Drafts & reset tile.";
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
            quick.setDescription("Step-by-step capture across Title, Content, Type, Subsection, Folder, Category & Tags.");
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

            NotificationChannel prog = new NotificationChannel(CHANNEL_PROGRESS, "Transfer Progress", NotificationManager.IMPORTANCE_LOW);
            prog.setDescription("Live progress while copying, moving, archiving or unarchiving files.");
            prog.setSound(null, null);
            prog.enableVibration(false);
            prog.setShowBadge(false);
            nm.createNotificationChannel(prog);

            NotificationChannel progDone = new NotificationChannel(CHANNEL_PROGRESS_DONE, "Transfer Completed", NotificationManager.IMPORTANCE_HIGH);
            progDone.setDescription("Notifications when Copy, Move, Archive, or Unarchive finishes or fails.");
            nm.createNotificationChannel(progDone);

            NotificationChannel mediaCh = new NotificationChannel(CHANNEL_MEDIA_PLAYBACK, "Mini Theatre Playback", NotificationManager.IMPORTANCE_LOW);
            mediaCh.setDescription("Playback controls and direct jump back to active Note or Article video/audio.");
            mediaCh.setSound(null, null);
            mediaCh.enableVibration(false);
            mediaCh.setShowBadge(false);
            nm.createNotificationChannel(mediaCh);
        }
    }

    static String formatElapsedLabel(long elapsedMs) {
        long ms = Math.max(0L, elapsedMs);
        if (ms < 1000L) return String.format(java.util.Locale.US, "%.2fs", ms / 1000.0);
        if (ms < 60000L) return String.format(java.util.Locale.US, "%.1fs", ms / 1000.0);
        long totalSec = ms / 1000L;
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return mins + "m " + String.format(java.util.Locale.US, "%02ds", secs);
    }

    @SuppressWarnings("deprecation")
    static void showTransferProgress(Context context, String opLabel, String itemLabel, int done, int total, long elapsedMs) {
        if (context == null || NotesStealthManager.isWidgetsSuppressed(context)) return;
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        String op = (opLabel == null || opLabel.trim().isEmpty()) ? "Working" : opLabel.trim();
        String title = total > 0 ? (op + " (" + done + "/" + total + ")") : (op + "...");
        String item = (itemLabel == null || itemLabel.trim().isEmpty()) ? "Processing..." : itemLabel.trim();
        String sub = item + " · " + formatElapsedLabel(elapsedMs);
        Intent openIntent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tapPi = PendingIntent.getActivity(context, 701, openIntent, immutableFlags());
        Notification.Builder b = builderFor(context, CHANNEL_PROGRESS)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(sub)
                .setContentIntent(tapPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false)
                .setProgress(Math.max(1, total), Math.max(0, Math.min(done, Math.max(1, total))), total <= 0);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_LOW);
        try { nm.notify(ID_TRANSFER_PROGRESS, b.build()); } catch (SecurityException ignored) { }
    }

    @SuppressWarnings("deprecation")
    static void showTransferResult(Context context, boolean ok, String opLabel, String summaryText, long elapsedMs, String errorMsg) {
        if (context == null || NotesStealthManager.isWidgetsSuppressed(context)) return;
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        String op = (opLabel == null || opLabel.trim().isEmpty()) ? "Task" : opLabel.trim();
        String elapsed = formatElapsedLabel(elapsedMs);
        String title = ok ? (op + " Done (" + elapsed + ")") : (op + " Error (" + elapsed + ")");
        String body = ok
                ? (((summaryText == null || summaryText.trim().isEmpty()) ? "Completed successfully" : summaryText.trim()) + " · Took " + elapsed)
                : (((errorMsg == null || errorMsg.trim().isEmpty()) ? "Operation failed" : errorMsg.trim()) + " · After " + elapsed);
        Intent openIntent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tapPi = PendingIntent.getActivity(context, 702, openIntent, immutableFlags());
        Notification.Builder b = builderFor(context, CHANNEL_PROGRESS_DONE)
                .setSmallIcon(ok ? android.R.drawable.stat_sys_download_done : android.R.drawable.stat_notify_error)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(tapPi)
                .setOngoing(false)
                .setAutoCancel(true)
                .setProgress(0, 0, false)
                .setDefaults(Notification.DEFAULT_ALL);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
        try { nm.notify(ID_TRANSFER_PROGRESS, b.build()); } catch (SecurityException ignored) { }
    }

    static String stageFieldLabel(int stage) {
        switch (stage) {
            case 2: return "Content";
            case 3: return "Type";
            case 4: return "Subsection";
            case 5: return "Folder";
            case 6: return "Category";
            case 7: return "Tags";
            default: return "Title";
        }
    }

    static String stageActionName(int stage) {
        switch (stage) {
            case 2: return ACTION_STAGE_CONTENT;
            case 3: return ACTION_STAGE_TYPE;
            case 4: return ACTION_STAGE_SUB;
            case 5: return ACTION_STAGE_FOLDER;
            case 6: return ACTION_STAGE_CAT;
            case 7: return ACTION_STAGE_TAGS;
            default: return ACTION_STAGE_TITLE;
        }
    }

    static String stageInputHint(int stage) {
        switch (stage) {
            case 2: return "Enter Content (or - to skip)...";
            case 3: return "Type: Note, Article, or File (- to skip)...";
            case 4: return "Subsection name or # (- to skip)...";
            case 5: return "Folder name or # (- to skip)...";
            case 6: return "Category name (- to skip)...";
            case 7: return "Tags (a, b) or - to skip...";
            default: return "Enter Title (or - to skip)...";
        }
    }

    private static Intent fgBroadcastIntent(Context ctx, String action) {
        Intent in = new Intent(ctx, NoteActionReceiver.class);
        in.setPackage(ctx.getPackageName());
        in.setAction(action);
        in.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        return in;
    }

    private static PendingIntent serviceActionPi(Context ctx, int req, String action, boolean mutable) {
        Intent in = new Intent(ctx, NoteCaptureService.class);
        in.setPackage(ctx.getPackageName());
        in.setAction(action);
        int flags = mutable ? mutableFlags() : immutableFlags();
        if (Build.VERSION.SDK_INT >= 26) {
            return PendingIntent.getForegroundService(ctx, req, in, flags);
        }
        return PendingIntent.getService(ctx, req, in, flags);
    }

    static void showQuickCapture(Context context) {
        if (NoteCaptureService.isInsideCommand()) {
            NotesWidgetStorage.updateAllWidgets(context);
            return;
        }
        NoteCaptureService.startOrStop(context);
    }

    static void postQuickNotificationDirect(Context context) {
        if (!isQuickEnabled(context) || NotesStealthManager.isWidgetsSuppressed(context)) {
            cancelCaptureNotificationDirect(context);
            return;
        }
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.cancel(ID_LEGACY_CTRL);
        try {
            nm.notify(ID_QUICK, buildQuickNotification(context));
        } catch (SecurityException ignored) { }
    }

    @SuppressWarnings("deprecation")
    static Notification buildQuickNotification(Context context) {
        ensureChannels(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int stage = prefs.getInt(KEY_STAGE, 1);
        if (stage < 1 || stage > 7) stage = 1;

        String dTitle = prefs.getString(KEY_DRAFT_TITLE, "");
        String dBody = prefs.getString(KEY_DRAFT_BODY, "");
        String dKindRaw = prefs.getString(KEY_DRAFT_KIND, "");
        String dKind = dKindRaw.isEmpty() ? prefs.getString(KEY_TARGET_KIND, "note") : dKindRaw;
        String dPrivStr = prefs.getString(KEY_DRAFT_PRIV_STR, "");
        boolean isPriv = dPrivStr.isEmpty() ? prefs.getBoolean(KEY_TARGET_PRIVATE, false) : "true".equals(dPrivStr);
        String dSub = prefs.getString(KEY_DRAFT_SUB, "");
        String dFol = prefs.getString(KEY_DRAFT_FOLDER, "");
        String dCat = prefs.getString(KEY_DRAFT_CAT, "");
        String dTags = prefs.getString(KEY_DRAFT_TAGS, "");
        String targetStr = formatTargetSummary(prefs);

        String typeLabel = (isPriv ? "Private " : "") + ("article".equals(dKind) ? "Article" : ("file".equals(dKind) ? "File" : "Note"));
        String curStepLbl = stageFieldLabel(stage);
        String titleBar = !dTitle.isEmpty()
                ? (dTitle + " · " + typeLabel + " (" + stage + "/7)")
                : ("Notes · " + curStepLbl + " (" + stage + "/7)");

        StringBuilder snippet = new StringBuilder();
        if (!dTitle.isEmpty() || !dKindRaw.isEmpty() || !dPrivStr.isEmpty()) {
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
            snippet.append("Tap to capture anytime. Works even when app is closed.");
        }
        String compactText = snippet.toString().replace("\n", " | ");

        Intent openAppIntent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tapOpenPi = PendingIntent.getActivity(context, 101, openAppIntent, immutableFlags());
        PendingIntent repostPi = PendingIntent.getBroadcast(context, 102,
                fgBroadcastIntent(context, ACTION_REPOST_QUICK), immutableFlags());

        Notification.Builder b = builderFor(context, CHANNEL_QUICK)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(titleBar)
                .setContentText(compactText)
                .setStyle(new Notification.BigTextStyle().bigText(snippet.toString()))
                .setContentIntent(tapOpenPi)
                .setDeleteIntent(repostPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false);

        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_DEFAULT);
        if (Build.VERSION.SDK_INT >= 21) {
            b.setCategory(Notification.CATEGORY_SERVICE);
            b.setVisibility(Notification.VISIBILITY_PRIVATE);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }

        if (Build.VERSION.SDK_INT >= 20) {
            addRiAction(b, context, 110 + stage, stageActionName(stage), curStepLbl, stageInputHint(stage));
            // Reset requires user to type and send "reset" before clearing the tile!
            addRiAction(b, context, 133, ACTION_STAGE_RESET, "Reset", "Type reset and send to clear...");
            PendingIntent donePi = serviceActionPi(context, 141, ACTION_STAGE_DONE, false);
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_save, "Done", donePi).build());
        }
        return b.build();
    }

    @SuppressWarnings("deprecation")
    private static void addRiAction(Notification.Builder b, Context ctx, int req, String action,
                                    String btnLabel, String hint) {
        if (Build.VERSION.SDK_INT < 20) return;
        PendingIntent pi = serviceActionPi(ctx, req, action, true);
        RemoteInput ri = new RemoteInput.Builder(EXTRA_INPUT).setLabel(hint).setAllowFreeFormInput(true).build();
        b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_edit, btnLabel, pi).addRemoteInput(ri).build());
    }

    @SuppressWarnings("deprecation")
    static void handleCaptureIntent(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) return;
        String action = intent.getAction();

        if (ACTION_REPOST_QUICK.equals(action)) {
            refreshAllCaptureSurfaces(context);
            return;
        }

        if (ACTION_DISMISS_NOTIF.equals(action)) {
            int nid = intent.getIntExtra(EXTRA_NOTIF_ID, -1);
            if (nid >= 0) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(nid);
            }
            return;
        }

        if (ACTION_COPY_TEXT.equals(action)) {
            String txt = intent.getStringExtra(EXTRA_COPY_TEXT);
            if (txt != null && !txt.isEmpty()) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Notes", txt));
                    safeToast(context, "Copied to clipboard.");
                } catch (Exception ignored) { }
            }
            return;
        }

        if (ACTION_MEDIA_PREV.equals(action) || ACTION_MEDIA_REW.equals(action)
                || ACTION_MEDIA_TOGGLE.equals(action) || ACTION_MEDIA_FWD.equals(action)
                || ACTION_MEDIA_NEXT.equals(action) || ACTION_MEDIA_STOP.equals(action)) {
            MainActivity.handleMediaNotificationAction(context, action);
            return;
        }

        if (ACTION_UNPIN_NOTE.equals(action)) {
            String noteId = intent.getStringExtra(EXTRA_NOTE_ID);
            if (noteId != null && !noteId.isEmpty()) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(notifIdFor(noteId));
                enqueueNotifUnpin(context, noteId);
                MainActivity.notifyLiveUpdate("window.onWidgetPendingSync&&window.onWidgetPendingSync()");
            }
            return;
        }

        if (ACTION_WIDGET_PREV.equals(action)) {
            stepStageBy(context, -1);
            return;
        }
        if (ACTION_WIDGET_NEXT.equals(action)) {
            stepStageBy(context, 1);
            return;
        }
        if (ACTION_WIDGET_SET_KIND.equals(action)) {
            setWidgetKindDirect(context, intent.getStringExtra(EXTRA_PICK_KIND));
            return;
        }
        if (ACTION_WIDGET_TOGGLE_SPACE.equals(action)) {
            toggleWidgetSpaceDirect(context);
            return;
        }
        if (ACTION_WIDGET_SET_SPACE.equals(action)) {
            setWidgetSpaceDirect(context, intent.getBooleanExtra(EXTRA_PICK_PRIV, false));
            return;
        }
        if (ACTION_WIDGET_RESET_ASK.equals(action)) {
            setWidgetResetArmed(context, true);
            return;
        }
        if (ACTION_WIDGET_RESET_CANCEL.equals(action)) {
            setWidgetResetArmed(context, false);
            return;
        }
        if (ACTION_WIDGET_RESET_CONFIRM.equals(action)) {
            resetAllCaptureInputs(context);
            safeToast(context, "Cleared.");
            return;
        }

        if (ACTION_WIDGET_PICK_ITEM.equals(action)) {
            int pStage = intent.getIntExtra(EXTRA_PICK_STAGE, 4);
            String pVal = intent.getStringExtra(EXTRA_PICK_VAL);
            if ("__custom__".equals(pVal)) {
                Intent pop = new Intent(context, WidgetQuickActivity.class)
                        .putExtra("stage", pStage)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                try { context.startActivity(pop); } catch (Exception ignored) { }
                return;
            }
            if ("__clear__".equals(pVal)) {
                clearStageFieldInPlace(context, pStage);
                return;
            }
            String sendVal = "__skip__".equals(pVal) ? "-" : (pVal == null ? "" : pVal);
            if (pStage == 4) submitSubsection(context, sendVal);
            else if (pStage == 5) submitFolder(context, sendVal);
            else if (pStage == 6) submitCategory(context, sendVal);
            else if (pStage == 7) {
                if ("__skip__".equals(pVal)) {
                    submitTags(context, "-");
                } else {
                    toggleWidgetDraftTag(context, sendVal);
                }
            }
            return;
        }

        if (ACTION_STAGE_RESET.equals(action)) {
            String val = "";
            if (Build.VERSION.SDK_INT >= 20) {
                android.os.Bundle results = RemoteInput.getResultsFromIntent(intent);
                if (results != null) {
                    CharSequence cs = results.getCharSequence(EXTRA_INPUT);
                    if (cs != null) val = cs.toString().trim();
                }
            }
            if ("reset".equalsIgnoreCase(val)) {
                resetAllCaptureInputs(context);
                safeToast(context, "Draft discarded and notification tile reset.");
            } else {
                String dMsg = saveDraftAndResetToStart(context);
                safeToast(context, dMsg != null ? dMsg : "Notification tile reset.");
            }
            return;
        }

        if (ACTION_STAGE_DONE.equals(action)) {
            String savedMsg = commitAndResetToStart(context);
            safeToast(context, savedMsg == null ? "Nothing entered; ready at Title." : savedMsg);
            return;
        }

        if (Build.VERSION.SDK_INT < 20) return;
        android.os.Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results == null) return;
        CharSequence cs = results.getCharSequence(EXTRA_INPUT);
        String val = cs == null ? "" : cs.toString();

        if (ACTION_STAGE_TITLE.equals(action)) submitTitle(context, val);
        else if (ACTION_STAGE_CONTENT.equals(action)) submitContent(context, val);
        else if (ACTION_STAGE_TYPE.equals(action)) submitType(context, val);
        else if (ACTION_STAGE_SUB.equals(action)) submitSubsection(context, val);
        else if (ACTION_STAGE_FOLDER.equals(action)) submitFolder(context, val);
        else if (ACTION_STAGE_CAT.equals(action)) submitCategory(context, val);
        else if (ACTION_STAGE_TAGS.equals(action)) submitTags(context, val);
    }

    private static void clearStageFieldInPlace(Context context, int pStage) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit().putBoolean(KEY_WIDGET_RESET_ARMED, false);
        if (pStage == 4) ed.putString(KEY_DRAFT_SUB, "");
        else if (pStage == 5) ed.putString(KEY_DRAFT_FOLDER, "");
        else if (pStage == 6) ed.putString(KEY_DRAFT_CAT, "");
        else if (pStage == 7) ed.putString(KEY_DRAFT_TAGS, "");
        ed.commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    private static void toggleWidgetDraftTag(Context context, String tagVal) {
        String tag = tagVal == null ? "" : tagVal.trim();
        if (tag.isEmpty()) return;
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cur = p.getString(KEY_DRAFT_TAGS, "").trim();
        String[] parts = cur.isEmpty() ? new String[0] : cur.split(",");
        StringBuilder next = new StringBuilder();
        boolean removed = false;
        for (String part : parts) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            if (t.equalsIgnoreCase(tag)) {
                removed = true;
            } else {
                if (next.length() > 0) next.append(", ");
                next.append(t);
            }
        }
        if (!removed) {
            if (next.length() > 0) next.append(", ");
            next.append(tag);
        }
        p.edit().putString(KEY_DRAFT_TAGS, next.toString())
                .putInt(KEY_STAGE, 7)
                .putBoolean(KEY_WIDGET_RESET_ARMED, false)
                .commit();
        syncInProgressDraftToApp(context);
        refreshAllCaptureSurfaces(context);
    }

    private static void safeToast(Context ctx, String msg) {
        if (ctx == null || msg == null) return;
        try {
            android.widget.Toast.makeText(ctx.getApplicationContext(), msg, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) { }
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

                Intent copyIntent = fgBroadcastIntent(context, ACTION_COPY_TEXT)
                        .putExtra(EXTRA_COPY_TEXT, fullPayload);
                PendingIntent copyPi = PendingIntent.getBroadcast(context, notifId + 2, copyIntent, immutableFlags());

                Intent shareIntent = new Intent(context, WidgetQuickActivity.class)
                        .putExtra("native_action", "share_direct")
                        .putExtra("share_title", title)
                        .putExtra("share_text", fullPayload)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                PendingIntent sharePi = PendingIntent.getActivity(context, notifId + 3, shareIntent, immutableFlags());

                Intent unpinIntent = fgBroadcastIntent(context, ACTION_UNPIN_NOTE)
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
        prefs.edit().putStringSet(KEY_ACTIVE_PIN_IDS, nextIds).commit();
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
                Intent copyIn = fgBroadcastIntent(context, ACTION_COPY_TEXT).putExtra(EXTRA_COPY_TEXT, payload);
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
            Intent disIn = fgBroadcastIntent(context, ACTION_DISMISS_NOTIF).putExtra(EXTRA_NOTIF_ID, notifId);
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

    @SuppressWarnings("deprecation")
    static void showTimerNotification(Context context, String phase, String itemTitle,
                                      String actionText, long triggerAtMs,
                                      String itemId, boolean isPrivate) {
        ensureChannels(context);
        if (NotesStealthManager.isWidgetsSuppressed(context)) return;
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            String safeId = (itemId == null || itemId.isEmpty()) ? String.valueOf(itemTitle) : itemId;
            int notifId = 96000 + Math.abs(safeId.hashCode() % 2000);
            if ("clear".equals(phase)) {
                nm.cancel(notifId);
                return;
            }
            String safeTitle = (itemTitle == null || itemTitle.trim().isEmpty()) ? "Note" : itemTitle.trim();
            String safeAct = (actionText == null || actionText.trim().isEmpty()) ? "Save Note" : actionText.trim();
            boolean isDone = "done".equals(phase);
            String targetFmt = "";
            if (!isDone && triggerAtMs > 0) {
                java.util.Calendar nowCal = java.util.Calendar.getInstance();
                java.util.Calendar trgCal = java.util.Calendar.getInstance();
                trgCal.setTimeInMillis(triggerAtMs);
                boolean sameDay = nowCal.get(java.util.Calendar.YEAR) == trgCal.get(java.util.Calendar.YEAR)
                        && nowCal.get(java.util.Calendar.DAY_OF_YEAR) == trgCal.get(java.util.Calendar.DAY_OF_YEAR);
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                        sameDay ? "HH:mm:ss" : "MMM dd, HH:mm:ss", java.util.Locale.getDefault());
                targetFmt = sdf.format(new java.util.Date(triggerAtMs));
            }
            String nTitle = isDone
                    ? ("Timer Done: " + safeAct)
                    : ((isPrivate ? "Private · " : "") + "Timer Started: " + safeAct);
            String nBody = isDone
                    ? ((isPrivate ? "Private item · " : (safeTitle + " · ")) + "Completed successfully.")
                    : ((isPrivate ? "Private item" : safeTitle) + (targetFmt.isEmpty() ? " · Timer running" : (" · Ends at " + targetFmt)));

            Intent openIntent = new Intent(context, MainActivity.class)
                    .putExtra("open_reminder_id", safeId)
                    .putExtra("open_reminder_kind", "note")
                    .putExtra("open_reminder_priv", isPrivate)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(context, notifId, openIntent, immutableFlags());
            Intent disIn = fgBroadcastIntent(context, ACTION_DISMISS_NOTIF).putExtra(EXTRA_NOTIF_ID, notifId);
            PendingIntent disPi = PendingIntent.getBroadcast(context, notifId + 1, disIn, immutableFlags());

            Notification.Builder b = builderFor(context, CHANNEL_REMINDERS)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle(nTitle)
                    .setContentText(nBody)
                    .setStyle(new Notification.BigTextStyle().bigText(nBody))
                    .setContentIntent(openPi)
                    .setAutoCancel(true)
                    .setOngoing(!isDone);
            if (isDone) b.setDefaults(Notification.DEFAULT_ALL);
            if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
            if (Build.VERSION.SDK_INT >= 21) b.setVisibility(isPrivate ? Notification.VISIBILITY_SECRET : Notification.VISIBILITY_PRIVATE);
            if (Build.VERSION.SDK_INT >= 20) {
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", disPi).build());
            }
            nm.notify(notifId, b.build());
        } catch (Exception ignored) { }
    }

    static synchronized String drainPendingQuickNotes(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PENDING_NOTES, "[]");
        prefs.edit().putString(KEY_PENDING_NOTES, "[]").commit();
        return raw;
    }

    static synchronized void enqueueNotifUnpin(Context context, String noteId) {
        if (noteId == null || noteId.isEmpty()) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_PENDING_UNPINS, "[]"));
            arr.put(noteId);
            prefs.edit().putString(KEY_PENDING_UNPINS, arr.toString()).commit();
        } catch (Exception ignored) { }
    }

    static synchronized String drainPendingNotifUnpins(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PENDING_UNPINS, "[]");
        prefs.edit().putString(KEY_PENDING_UNPINS, "[]").commit();
        return raw;
    }

    static void showOrUpdateMediaNotification(Context context, String noteId, String noteKind,
                                              String noteTitle, String mediaTitle,
                                              boolean isAudio, boolean playing, boolean isPrivate) {
        showOrUpdateMediaNotification(context, noteId, noteKind, noteTitle, mediaTitle, isAudio, playing, isPrivate, 0L, 0L);
    }

    @SuppressWarnings("deprecation")
    static void showOrUpdateMediaNotification(Context context, String noteId, String noteKind,
                                              String noteTitle, String mediaTitle,
                                              boolean isAudio, boolean playing, boolean isPrivate,
                                              long posMs, long durMs) {
        if (context == null) return;
        try {
            if (NotesStealthManager.isWidgetsSuppressed(context)) return;
            ensureChannels(context);
            String nId = noteId == null ? "" : noteId;
            String nKind = (noteKind == null || noteKind.trim().isEmpty()) ? "note" : noteKind;
            String nTitle = (noteTitle == null || noteTitle.trim().isEmpty())
                    ? (isPrivate ? "Private Item" : (nKind.equals("article") ? "Article" : "Note"))
                    : noteTitle.trim();
            String mTitle = (mediaTitle == null || mediaTitle.trim().isEmpty())
                    ? (isAudio ? "Audio" : "Video")
                    : mediaTitle.trim();
            long cleanPos = Math.max(0L, posMs);
            long cleanDur = Math.max(0L, durMs);

            JSONObject snap = new JSONObject()
                    .put("noteId", nId)
                    .put("noteKind", nKind)
                    .put("noteTitle", nTitle)
                    .put("mediaTitle", mTitle)
                    .put("isAudio", isAudio)
                    .put("playing", playing)
                    .put("isPrivate", isPrivate)
                    .put("posMs", cleanPos)
                    .put("durMs", cleanDur);
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_MEDIA_STATE_JSON, snap.toString()).commit();

            String modeWord = isAudio ? "Audio" : "Video";
            String stateWord = playing ? "Playing" : "Paused";
            String kindTag = "article".equals(nKind) ? "Article" : ("folder".equals(nKind) ? "Folder" : "Note");
            String titleLine = isPrivate
                    ? (stateWord + " " + modeWord + " \u00b7 Private")
                    : (stateWord + " " + modeWord + " \u00b7 " + kindTag + ": " + nTitle);
            String bodyLine = isPrivate ? "Tap to return & unlock Mini Theatre" : (mTitle + " \u00b7 Tap to open in " + kindTag);

            Intent openIntent = new Intent(context, MainActivity.class)
                    .putExtra("open_mt_note_id", nId)
                    .putExtra("open_mt_kind", nKind)
                    .putExtra("open_mt_priv", isPrivate)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(context, ID_MEDIA_PLAYBACK + 10, openIntent, immutableFlags());

            PendingIntent prevPi = PendingIntent.getBroadcast(context, ID_MEDIA_PLAYBACK + 5, fgBroadcastIntent(context, ACTION_MEDIA_PREV), immutableFlags());
            PendingIntent rewPi = PendingIntent.getBroadcast(context, ID_MEDIA_PLAYBACK + 1, fgBroadcastIntent(context, ACTION_MEDIA_REW), immutableFlags());
            PendingIntent togPi = PendingIntent.getBroadcast(context, ID_MEDIA_PLAYBACK + 2, fgBroadcastIntent(context, ACTION_MEDIA_TOGGLE), immutableFlags());
            PendingIntent fwdPi = PendingIntent.getBroadcast(context, ID_MEDIA_PLAYBACK + 3, fgBroadcastIntent(context, ACTION_MEDIA_FWD), immutableFlags());
            PendingIntent nextPi = PendingIntent.getBroadcast(context, ID_MEDIA_PLAYBACK + 6, fgBroadcastIntent(context, ACTION_MEDIA_NEXT), immutableFlags());
            PendingIntent stopPi = PendingIntent.getBroadcast(context, ID_MEDIA_PLAYBACK + 4, fgBroadcastIntent(context, ACTION_MEDIA_STOP), immutableFlags());

            Notification.Builder b = builderFor(context, CHANNEL_MEDIA_PLAYBACK)
                    .setSmallIcon(isAudio ? android.R.drawable.ic_lock_silent_mode_off : android.R.drawable.ic_media_play)
                    .setContentTitle(titleLine)
                    .setContentText(bodyLine)
                    .setContentIntent(openPi)
                    .setDeleteIntent(stopPi)
                    .setOngoing(playing)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(false);
            if (cleanDur > 0 && !isPrivate) {
                b.setSubText(formatNotifMs(cleanPos) + " / " + formatNotifMs(cleanDur));
            }
            if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_LOW);
            if (Build.VERSION.SDK_INT >= 21) {
                b.setVisibility(isPrivate ? Notification.VISIBILITY_SECRET : Notification.VISIBILITY_PUBLIC);
            }
            if (Build.VERSION.SDK_INT >= 20) {
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", prevPi).build());
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_rew, "-10s", rewPi).build());
                b.addAction(new Notification.Action.Builder(
                        playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        playing ? "Pause" : "Play", togPi).build());
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_ff, "+10s", fwdPi).build());
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", nextPi).build());
            }
            if (Build.VERSION.SDK_INT >= 21) {
                Api21MediaHelper.attach(context, b, titleLine, bodyLine, playing, cleanPos, cleanDur, openPi);
            }
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(ID_MEDIA_PLAYBACK, b.build());
        } catch (Exception ignored) { }
    }

    static void refreshMediaNotificationPlaying(Context context, boolean playing) {
        if (context == null) return;
        try {
            String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MEDIA_STATE_JSON, "");
            if (raw.isEmpty()) return;
            JSONObject obj = new JSONObject(raw);
            showOrUpdateMediaNotification(context, obj.optString("noteId", ""), obj.optString("noteKind", "note"),
                    obj.optString("noteTitle", "Note"), obj.optString("mediaTitle", "Media"),
                    obj.optBoolean("isAudio", false), playing, obj.optBoolean("isPrivate", false),
                    obj.optLong("posMs", 0L), obj.optLong("durMs", 0L));
        } catch (Exception ignored) { }
    }

    static void cancelMediaNotification(Context context) {
        if (context == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 21) Api21MediaHelper.release();
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_MEDIA_STATE_JSON).commit();
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID_MEDIA_PLAYBACK);
        } catch (Exception ignored) { }
    }

    private static String formatNotifMs(long ms) {
        long s = Math.max(0L, ms / 1000L);
        long h = s / 3600L;
        long m = (s % 3600L) / 60L;
        long sec = s % 60L;
        if (h > 0) return String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(java.util.Locale.US, "%d:%02d", m, sec);
    }

    private static final class Api21MediaHelper {
        private static android.media.session.MediaSession session;

        @SuppressWarnings("deprecation")
        static void attach(Context ctx, Notification.Builder b, String title, String subtitle,
                           boolean playing, long posMs, long durMs, PendingIntent openPi) {
            if (Build.VERSION.SDK_INT < 21) return;
            final Context appCtx = ctx.getApplicationContext();
            if (session == null) {
                session = new android.media.session.MediaSession(appCtx, "usn_media_session");
                session.setFlags(android.media.session.MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                        | android.media.session.MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
                session.setCallback(new android.media.session.MediaSession.Callback() {
                    @Override public void onPlay() { MainActivity.handleMediaNotificationAction(appCtx, ACTION_MEDIA_TOGGLE); }
                    @Override public void onPause() { MainActivity.handleMediaNotificationAction(appCtx, ACTION_MEDIA_TOGGLE); }
                    @Override public void onSkipToPrevious() { MainActivity.handleMediaNotificationAction(appCtx, ACTION_MEDIA_PREV); }
                    @Override public void onSkipToNext() { MainActivity.handleMediaNotificationAction(appCtx, ACTION_MEDIA_NEXT); }
                    @Override public void onRewind() { MainActivity.handleMediaNotificationAction(appCtx, ACTION_MEDIA_REW); }
                    @Override public void onFastForward() { MainActivity.handleMediaNotificationAction(appCtx, ACTION_MEDIA_FWD); }
                    @Override public void onSeekTo(long pos) { MainActivity.handleMediaNotificationSeek(appCtx, pos); }
                    @Override public void onStop() { MainActivity.handleMediaNotificationAction(appCtx, ACTION_MEDIA_STOP); }
                });
            }
            if (openPi != null) session.setSessionActivity(openPi);
            android.media.MediaMetadata.Builder mb = new android.media.MediaMetadata.Builder()
                    .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, subtitle);
            if (durMs > 0) mb.putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, durMs);
            session.setMetadata(mb.build());

            long allowed = android.media.session.PlaybackState.ACTION_PLAY
                    | android.media.session.PlaybackState.ACTION_PAUSE
                    | android.media.session.PlaybackState.ACTION_PLAY_PAUSE
                    | android.media.session.PlaybackState.ACTION_SEEK_TO
                    | android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    | android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT
                    | android.media.session.PlaybackState.ACTION_REWIND
                    | android.media.session.PlaybackState.ACTION_FAST_FORWARD
                    | android.media.session.PlaybackState.ACTION_STOP;
            android.media.session.PlaybackState state = new android.media.session.PlaybackState.Builder()
                    .setActions(allowed)
                    .setState(playing
                            ? android.media.session.PlaybackState.STATE_PLAYING
                            : android.media.session.PlaybackState.STATE_PAUSED,
                            posMs, playing ? 1.0f : 0.0f)
                    .build();
            session.setPlaybackState(state);
            session.setActive(true);
            b.setStyle(new Notification.MediaStyle()
                    .setMediaSession(session.getSessionToken())
                    .setShowActionsInCompactView(0, 2, 4));
        }

        static void release() {
            if (Build.VERSION.SDK_INT < 21 || session == null) return;
            try { session.setActive(false); } catch (Exception ignored) { }
            try { session.release(); } catch (Exception ignored) { }
            session = null;
        }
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
