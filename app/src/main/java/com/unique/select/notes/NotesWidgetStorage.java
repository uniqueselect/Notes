package com.unique.select.notes;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Shared snapshot storage backing all Home Screen AppWidgets (API 19-37). */
final class NotesWidgetStorage {
    private static final String PREFS = "usn_widget_data";
    private static final String KEY_SNAPSHOT = "snapshot_json";
    private static final String KEY_FEED_TAB = "feed_tab";
    private static final String KEY_STICKY_IDX = "sticky_idx";

    private NotesWidgetStorage() { }

    static void saveSnapshot(Context ctx, String snapshotJson) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SNAPSHOT, snapshotJson == null ? "{}" : snapshotJson)
                .apply();
        updateAllWidgets(ctx);
    }

    static JSONObject getSnapshot(Context ctx) {
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SNAPSHOT, "{}");
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static String getFeedTab(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FEED_TAB, "notes");
    }

    static void setFeedTab(Context ctx, String tab) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_FEED_TAB, tab).commit();
        updateAllWidgets(ctx);
    }

    static int getStickyIndex(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_STICKY_IDX, 0);
    }

    static void cycleSticky(Context ctx) {
        int cur = getStickyIndex(ctx);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_STICKY_IDX, cur + 1).commit();
        updateAllWidgets(ctx);
    }

    static JSONArray getItemsForTab(Context ctx, String tab) {
        JSONObject snap = getSnapshot(ctx);
        if ("articles".equals(tab)) return optArr(snap, "articles");
        if ("pinned".equals(tab)) return optArr(snap, "pinned");
        if ("folders".equals(tab)) return optArr(snap, "folders");
        if ("files".equals(tab)) return optArr(snap, "files");
        return optArr(snap, "notes");
    }

    private static JSONArray optArr(JSONObject obj, String k) {
        JSONArray a = obj.optJSONArray(k);
        return a == null ? new JSONArray() : a;
    }

    static void updateAllWidgets(Context ctx) {
        try {
            AppWidgetManager awm = AppWidgetManager.getInstance(ctx);
            if (awm == null) return;
            NotesQuickWidgetProvider.updateAll(ctx, awm, awm.getAppWidgetIds(new ComponentName(ctx, NotesQuickWidgetProvider.class)));
            int[] feedIds = awm.getAppWidgetIds(new ComponentName(ctx, NotesFeedWidgetProvider.class));
            NotesFeedWidgetProvider.updateAll(ctx, awm, feedIds);
            if (feedIds != null && feedIds.length > 0) {
                awm.notifyAppWidgetViewDataChanged(feedIds, R.id.widgetFeedList);
            }
            NotesStickyWidgetProvider.updateAll(ctx, awm, awm.getAppWidgetIds(new ComponentName(ctx, NotesStickyWidgetProvider.class)));
        } catch (Throwable ignored) { }
    }
}
