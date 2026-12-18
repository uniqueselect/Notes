package com.unique.select.notes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** Compact 2x2 Sticky Note Widget showcasing pinned or latest note with quick cycle & create. */
public final class NotesStickyWidgetProvider extends AppWidgetProvider {
    static final String ACTION_NEXT = "com.unique.select.notes.WIDGET_STICKY_NEXT";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateAll(context, appWidgetManager, appWidgetIds);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (context != null && intent != null && ACTION_NEXT.equals(intent.getAction()) && !NotesStealthManager.isWidgetsSuppressed(context)) {
            NotesWidgetStorage.cycleSticky(context);
        }
    }

    static void updateAll(Context ctx, AppWidgetManager awm, int[] ids) {
        if (ids == null || ids.length == 0 || NotesStealthManager.isWidgetsSuppressed(ctx)) return;
        JSONArray pool = NotesWidgetStorage.getItemsForTab(ctx, "pinned");
        if (pool.length() == 0) pool = NotesWidgetStorage.getItemsForTab(ctx, "notes");
        int imFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);

        for (int id : ids) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_sticky_note);
            JSONObject picked = null;
            if (pool.length() > 0) {
                int idx = Math.abs(NotesWidgetStorage.getStickyIndex(ctx)) % pool.length();
                picked = pool.optJSONObject(idx);
            }
            if (picked != null) {
                rv.setTextViewText(R.id.widgetStickyBadge, picked.optString("kind", "NOTE").toUpperCase() + " · #" + picked.optInt("num", 1));
                rv.setTextViewText(R.id.widgetStickyTitle, picked.optString("title", "Untitled"));
                rv.setTextViewText(R.id.widgetStickyBody, picked.optString("sub", "Tap to view or edit."));
                Intent open = new Intent(ctx, WidgetQuickActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                String oid = picked.optString("id", "");
                if ("folder".equals(picked.optString("kind"))) open.putExtra("open_folder_id", oid);
                else open.putExtra("open_note_id", oid);
                rv.setOnClickPendingIntent(R.id.widgetStickyRoot, PendingIntent.getActivity(ctx, 8300, open, imFlags));
            } else {
                rv.setTextViewText(R.id.widgetStickyBadge, "NOTES · STICKY");
                rv.setTextViewText(R.id.widgetStickyTitle, "No Pinned / Recent Note");
                rv.setTextViewText(R.id.widgetStickyBody, "Tap + to create a quick note.");
                Intent open = new Intent(ctx, WidgetQuickActivity.class).putExtra("native_action", "new_note")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                rv.setOnClickPendingIntent(R.id.widgetStickyRoot, PendingIntent.getActivity(ctx, 8300, open, imFlags));
            }
            Intent nextIn = new Intent(ctx, NotesStickyWidgetProvider.class).setAction(ACTION_NEXT);
            rv.setOnClickPendingIntent(R.id.widgetStickyNext, PendingIntent.getBroadcast(ctx, 8301, nextIn, imFlags));
            Intent newIn = new Intent(ctx, WidgetQuickActivity.class).putExtra("native_action", "new_note")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            rv.setOnClickPendingIntent(R.id.widgetStickyNew, PendingIntent.getActivity(ctx, 8302, newIn, imFlags));
            awm.updateAppWidget(id, rv);
        }
    }
}
