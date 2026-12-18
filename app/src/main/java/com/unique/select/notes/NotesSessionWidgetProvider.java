package com.unique.select.notes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

/**
 * Resizable Home Screen Capture Widget mirroring the Notification Tile 4-stage flow:
 * - Stage 1: Title | Content | Type
 * - Stage 2: Subsection | Folder | Category
 * - Stage 3: Tags | Set Target | Reset
 * - Stage 4: Done (only 1 button)
 * Tapping Expand or an input tile opens the full-screen translucent in-place Widget Canvas
 * directly over the Home Screen (zero MainActivity app redirect).
 */
public final class NotesSessionWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateAll(context, appWidgetManager, appWidgetIds);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager, int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        updateAll(context, appWidgetManager, new int[]{appWidgetId});
    }

    static void updateAll(Context ctx, AppWidgetManager awm, int[] ids) {
        if (ctx == null || awm == null || ids == null || ids.length == 0) return;
        if (NotesStealthManager.isWidgetsSuppressed(ctx)) return;

        JSONObject d = NoteNotificationHelper.getDraftState(ctx);
        SharedPreferences prefs = ctx.getSharedPreferences(NoteNotificationHelper.PREFS, Context.MODE_PRIVATE);
        int stage = d.optInt("stage", 1);
        int m1 = d.optInt("mask1", 0);
        int m2 = d.optInt("mask2", 0);
        int m3 = d.optInt("mask3", 0);

        String dTitle = d.optString("title", "");
        String dBody = d.optString("body", "");
        String dKind = d.optString("kind", "note");
        String dSub = d.optString("sub", "");
        String dFol = d.optString("folder", "");
        String dCat = d.optString("cat", "");
        String dTags = d.optString("tags", "");
        String targetStr = NoteNotificationHelper.formatTargetSummary(prefs);

        String typeLabel = "article".equals(dKind) ? "Article" : ("file".equals(dKind) ? "File" : "Note");
        String headText = !dTitle.isEmpty()
                ? (dTitle + " · Step " + stage + "/4")
                : (stage == 4 ? "Ready · Tap Done" : ("Notes · Step " + stage + "/4"));

        StringBuilder meta = new StringBuilder();
        meta.append("Subsection: ").append(dSub.isEmpty() ? "Root" : dSub)
                .append(" · Folder: ").append(dFol.isEmpty() ? "Root" : dFol);
        if (!dCat.isEmpty()) meta.append(" · Category: ").append(dCat);
        if (!dTags.isEmpty()) meta.append(" · Tags: ").append(dTags);

        String bodyPreview = dBody.isEmpty()
                ? "Tap any tile below or Expand to write, paste & organize right inside the widget."
                : dBody;

        for (int id : ids) {
            Bundle opts = awm.getAppWidgetOptions(id);
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150) : 150;
            boolean compact = minH < 145;
            int bodyMaxLines = minH >= 290 ? 22 : (minH >= 220 ? 12 : (minH >= 165 ? 6 : 2));

            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_session_capture);
            rv.setTextViewText(R.id.widgetHeaderStep, headText);
            rv.setTextViewText(R.id.widgetBtnCycleType, "Type: " + typeLabel);
            rv.setTextViewText(R.id.widgetTargetLine, targetStr.isEmpty() ? "Target: Default" : ("Target: " + targetStr));
            rv.setViewVisibility(R.id.widgetTargetLine, (compact && targetStr.isEmpty()) ? View.GONE : View.VISIBLE);

            rv.setTextViewText(R.id.widgetPreviewTitle, dTitle.isEmpty() ? "Title: -" : dTitle);
            rv.setTextViewText(R.id.widgetPreviewMeta, meta.toString());
            rv.setTextViewText(R.id.widgetPreviewBody, bodyPreview);
            rv.setInt(R.id.widgetPreviewBody, "setMaxLines", bodyMaxLines);

            rv.setOnClickPendingIntent(R.id.widgetBtnCycleType, broadcastPi(ctx, 8201, NoteNotificationHelper.ACTION_CYCLE_TYPE));
            rv.setOnClickPendingIntent(R.id.widgetBtnExpand, expandPi(ctx, 8202, "full_canvas", minH));
            rv.setOnClickPendingIntent(R.id.widgetSnippetBox, expandPi(ctx, 8203, "full_canvas", minH));

            if (stage == 4) {
                rv.setViewVisibility(R.id.widgetThreeTileBar, View.GONE);
                rv.setViewVisibility(R.id.widgetDoneBar, View.VISIBLE);
                rv.setOnClickPendingIntent(R.id.widgetSlotDone, broadcastPi(ctx, 8240, NoteNotificationHelper.ACTION_STAGE_DONE));
            } else {
                rv.setViewVisibility(R.id.widgetThreeTileBar, View.VISIBLE);
                rv.setViewVisibility(R.id.widgetDoneBar, View.GONE);
                if (stage == 1) {
                    rv.setTextViewText(R.id.widgetSlot1, (m1 & 1) != 0 ? "Title ✓" : "Title");
                    rv.setTextViewText(R.id.widgetSlot2, (m1 & 2) != 0 ? "Content ✓" : "Content");
                    rv.setTextViewText(R.id.widgetSlot3, (m1 & 4) != 0 ? "Type ✓" : "Type");
                    rv.setOnClickPendingIntent(R.id.widgetSlot1, expandPi(ctx, 8211, "focus_title", minH));
                    rv.setOnClickPendingIntent(R.id.widgetSlot2, expandPi(ctx, 8212, "focus_body", minH));
                    rv.setOnClickPendingIntent(R.id.widgetSlot3, expandPi(ctx, 8213, "focus_type", minH));
                } else if (stage == 2) {
                    rv.setTextViewText(R.id.widgetSlot1, (m2 & 1) != 0 ? "Subsection ✓" : "Subsection");
                    rv.setTextViewText(R.id.widgetSlot2, (m2 & 2) != 0 ? "Folder ✓" : "Folder");
                    rv.setTextViewText(R.id.widgetSlot3, (m2 & 4) != 0 ? "Category ✓" : "Category");
                    rv.setOnClickPendingIntent(R.id.widgetSlot1, expandPi(ctx, 8221, "focus_sub", minH));
                    rv.setOnClickPendingIntent(R.id.widgetSlot2, expandPi(ctx, 8222, "focus_folder", minH));
                    rv.setOnClickPendingIntent(R.id.widgetSlot3, expandPi(ctx, 8223, "focus_cat", minH));
                } else {
                    rv.setTextViewText(R.id.widgetSlot1, (m3 & 1) != 0 ? "Tags ✓" : "Tags");
                    rv.setTextViewText(R.id.widgetSlot2, (m3 & 2) != 0 ? "Set Target ✓" : "Set Target");
                    rv.setTextViewText(R.id.widgetSlot3, "Reset");
                    rv.setOnClickPendingIntent(R.id.widgetSlot1, expandPi(ctx, 8231, "focus_tags", minH));
                    rv.setOnClickPendingIntent(R.id.widgetSlot2, broadcastPi(ctx, 8232, NoteNotificationHelper.ACTION_TOGGLE_TARGET));
                    rv.setOnClickPendingIntent(R.id.widgetSlot3, broadcastPi(ctx, 8233, NoteNotificationHelper.ACTION_STAGE_RESET));
                }
            }

            awm.updateAppWidget(id, rv);
        }
    }

    private static PendingIntent broadcastPi(Context ctx, int req, String action) {
        Intent in = new Intent(ctx, NoteActionReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(ctx, req, in, immFlags());
    }

    private static PendingIntent expandPi(Context ctx, int req, String focus, int widgetHeightDp) {
        Intent in = new Intent(ctx, WidgetQuickActivity.class)
                .putExtra("native_action", focus)
                .putExtra("widget_height_dp", widgetHeightDp)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, req, in, immFlags());
    }

    private static int immFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }
}
