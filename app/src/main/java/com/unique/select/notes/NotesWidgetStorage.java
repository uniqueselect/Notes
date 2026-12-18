package com.unique.select.notes;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Shared snapshot & in-place edit queue backing all Home Screen AppWidgets (API 19-37). */
final class NotesWidgetStorage {
    private static final String PREFS = "usn_widget_data";
    private static final String KEY_SNAPSHOT = "snapshot_json";
    private static final String KEY_FEED_TAB = "feed_tab";
    private static final String KEY_STICKY_IDX = "sticky_idx";
    private static final String KEY_PENDING_OPS = "pending_ops_json";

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

    static JSONObject findItemById(Context ctx, String id) {
        if (id == null || id.isEmpty()) return null;
        JSONObject snap = getSnapshot(ctx);
        String[] keys = new String[]{"pinned", "notes", "articles", "folders", "files"};
        for (String k : keys) {
            JSONArray arr = optArr(snap, k);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item != null && id.equals(item.optString("id"))) {
                    return item;
                }
            }
        }
        return null;
    }

    static JSONArray searchItems(Context ctx, String query) {
        return searchItems(ctx, query, "all");
    }

    static JSONArray searchItems(Context ctx, String query, String scope) {
        JSONArray out = new JSONArray();
        String q = query == null ? "" : query.trim().toLowerCase();
        String sc = (scope == null || scope.isEmpty()) ? "all" : scope;
        JSONObject snap = getSnapshot(ctx);
        String[] keys = "all".equals(sc)
                ? new String[]{"pinned", "notes", "articles", "folders", "files", "categories", "tags", "subsections"}
                : new String[]{sc};
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (String k : keys) {
            JSONArray arr = optArr(snap, k);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) continue;
                String title = item.optString("title", item.optString("name", ""));
                String id = item.optString("id", k + "_" + i + "_" + title);
                String dedupKey = k + ":" + id;
                if ("all".equals(sc) && !"pinned".equals(k)) {
                    // Avoid duplicate card when pinned already showed the note/folder/file
                    dedupKey = id;
                }
                if (seen.contains(dedupKey)) continue;
                int numVal = item.optInt("num", item.optInt("order", 0));
                String hay = (title + " " + item.optString("sub", "")
                        + " " + item.optString("description", "")
                        + " " + item.optString("body", "")
                        + " " + item.optString("category", "")
                        + " " + item.optString("tags", "")
                        + " #" + numVal).toLowerCase();
                if (q.isEmpty() || hay.contains(q)) {
                    seen.add(dedupKey);
                    try {
                        JSONObject copy = new JSONObject(item.toString());
                        if (!copy.has("title")) copy.put("title", title);
                        if (!copy.has("kind")) {
                            String inferred = "categories".equals(k) ? "category"
                                    : ("tags".equals(k) ? "tag"
                                    : ("subsections".equals(k) ? "subsection" : k));
                            copy.put("kind", inferred);
                        }
                        if (!copy.has("num") && numVal > 0) copy.put("num", numVal);
                        out.put(copy);
                    } catch (Exception ignored) {
                        out.put(item);
                    }
                }
            }
        }
        return out;
    }

    static synchronized boolean hasPendingOps(Context ctx) {
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PENDING_OPS, "[]");
        return raw != null && !raw.trim().equals("[]") && !raw.trim().isEmpty();
    }

    static synchronized void enqueuePendingOp(Context ctx, JSONObject op) {
        if (ctx == null || op == null) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray ops = new JSONArray(p.getString(KEY_PENDING_OPS, "[]"));
            ops.put(op);
            p.edit().putString(KEY_PENDING_OPS, ops.toString()).commit();
            applyOpToSnapshotLocked(ctx, p, op);
            updateAllWidgets(ctx);
        } catch (Exception ignored) { }
    }

    static synchronized String drainPendingOps(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = p.getString(KEY_PENDING_OPS, "[]");
        p.edit().putString(KEY_PENDING_OPS, "[]").commit();
        return (raw == null || raw.trim().isEmpty()) ? "[]" : raw;
    }

    private static void applyOpToSnapshotLocked(Context ctx, SharedPreferences p, JSONObject op) {
        try {
            JSONObject snap = getSnapshot(ctx);
            String type = op.optString("op", "");
            String id = op.optString("id", "");
            String title = op.optString("title", "Untitled");
            String desc = op.optString("description", "");
            String body = op.optString("body", "");
            String preview = !desc.isEmpty() ? desc : (body.length() > 80 ? body.substring(0, 80) : body);
            if ("update_note".equals(type) || "update_folder".equals(type)) {
                String[] keys = new String[]{"notes", "articles", "pinned", "folders", "files"};
                for (String k : keys) {
                    JSONArray arr = optArr(snap, k);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.optJSONObject(i);
                        if (item != null && id.equals(item.optString("id"))) {
                            item.put("title", title);
                            item.put("description", desc);
                            item.put("body", body);
                            item.put("sub", preview);
                        }
                    }
                    snap.put(k, arr);
                }
            } else {
                if ("create_subsection".equals(type)) {
                    JSONArray subs = optArr(snap, "subsections");
                    JSONObject sub = new JSONObject()
                            .put("id", id)
                            .put("name", title)
                            .put("sectionKey", op.optString("sectionKey", "notes"))
                            .put("order", subs.length() + 1)
                            .put("isPrivate", op.optBoolean("isPrivate", false));
                    subs.put(sub);
                    snap.put("subsections", subs);
                } else if ("create_category".equals(type) || "create_tag".equals(type)) {
                    String taxKey = "create_category".equals(type) ? "categories" : "tags";
                    JSONArray taxArr = optArr(snap, taxKey);
                    JSONObject entry = new JSONObject()
                            .put("id", title.toLowerCase())
                            .put("title", title)
                            .put("name", title)
                            .put("num", taxArr.length() + 1)
                            .put("sub", "create_category".equals(type) ? "Category" : "Tag")
                            .put("kind", "create_category".equals(type) ? "category" : "tag")
                            .put("isPrivate", op.optBoolean("isPrivate", false));
                    taxArr.put(entry);
                    snap.put(taxKey, taxArr);
                } else {
                    String arrKey = "notes";
                    String kind = "note";
                    if ("create_article".equals(type)) { arrKey = "articles"; kind = "article"; }
                    else if ("create_folder".equals(type)) { arrKey = "folders"; kind = "folder"; }
                    else if ("create_file".equals(type)) { arrKey = "files"; kind = "sfile"; }
                    JSONArray arr = optArr(snap, arrKey);
                    JSONObject entry = new JSONObject()
                            .put("id", id)
                            .put("num", arr.length() + 1)
                            .put("title", title)
                            .put("description", desc)
                            .put("body", body)
                            .put("sub", preview.isEmpty() ? ("Saved via + • Note") : preview)
                            .put("category", op.optString("category", ""))
                            .put("tags", op.optString("tags", ""))
                            .put("folderId", op.optString("folderId", ""))
                            .put("subSectionId", op.optString("subSectionId", ""))
                            .put("isPrivate", op.optBoolean("isPrivate", false))
                            .put("kind", kind);
                    JSONArray next = new JSONArray();
                    next.put(entry);
                    for (int i = 0; i < arr.length(); i++) next.put(arr.opt(i));
                    snap.put(arrKey, next);
                }
            }
            p.edit().putString(KEY_SNAPSHOT, snap.toString()).commit();
        } catch (Exception ignored) { }
    }

    private static JSONArray optArr(JSONObject obj, String k) {
        JSONArray a = obj.optJSONArray(k);
        return a == null ? new JSONArray() : a;
    }

    static void updateAllWidgets(Context ctx) {
        try {
            AppWidgetManager awm = AppWidgetManager.getInstance(ctx);
            if (awm == null) return;
            NotesSessionWidgetProvider.updateAll(ctx, awm, awm.getAppWidgetIds(new ComponentName(ctx, NotesSessionWidgetProvider.class)));
        } catch (Throwable ignored) { }
    }
}
