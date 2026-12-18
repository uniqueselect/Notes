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
 * Resizable Home Screen Widget replicating the exact 7-stage Notification Tile flow:
 *   [Title / Content / Type / Subsection / Folder / Category / Tags] | Reset | Done
 * Zero floating workspace or extra buttons; Reset and Done run directly via Broadcast.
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
        if (stage < 1 || stage > 7) stage = 1;

        String dTitle = d.optString("title", "");
        String dBody = d.optString("body", "");
        String dKind = d.optString("kind", "note");
        String dSub = d.optString("sub", "");
        String dFol = d.optString("folder", "");
        String dCat = d.optString("cat", "");
        String dTags = d.optString("tags", "");
        String targetStr = NoteNotificationHelper.formatTargetSummary(prefs);

        String typeLabel = "article".equals(dKind) ? "Article" : ("file".equals(dKind) ? "File" : "Note");
        String fieldLabel = NoteNotificationHelper.stageFieldLabel(stage);
        String headText = !dTitle.isEmpty()
                ? (dTitle + " · " + typeLabel + " (" + stage + "/7)")
                : ("Notes · " + fieldLabel + " (" + stage + "/7)");

        StringBuilder meta = new StringBuilder();
        meta.append("Type: ").append(typeLabel);
        if (!dSub.isEmpty()) meta.append(" · Sub: ").append(dSub);
        if (!dFol.isEmpty()) meta.append(" · Folder: ").append(dFol);
        if (!dCat.isEmpty()) meta.append(" · Cat: ").append(dCat);
        if (!dTags.isEmpty()) meta.append(" · Tags: ").append(dTags);

        String bodyPreview = dBody.isEmpty()
                ? ("Tap " + fieldLabel + " to enter · Auto-drafted until Done")
                : dBody;

        for (int id : ids) {
            Bundle opts = awm.getAppWidgetOptions(id);
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150) : 150;
            int bodyMaxLines = minH >= 290 ? 22 : (minH >= 220 ? 12 : (minH >= 165 ? 6 : 2));

            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_session_capture);
            rv.setTextViewText(R.id.widgetHeaderStep, headText);

            if (targetStr.isEmpty()) {
                rv.setViewVisibility(R.id.widgetTargetLine, View.GONE);
            } else {
                rv.setViewVisibility(R.id.widgetTargetLine, View.VISIBLE);
                rv.setTextViewText(R.id.widgetTargetLine, "Target: " + targetStr);
            }

            rv.setTextViewText(R.id.widgetPreviewTitle, dTitle.isEmpty() ? "Title: -" : dTitle);
            rv.setTextViewText(R.id.widgetPreviewMeta, meta.toString());
            rv.setTextViewText(R.id.widgetPreviewBody, bodyPreview);
            rv.setInt(R.id.widgetPreviewBody, "setMaxLines", bodyMaxLines);

            rv.setTextViewText(R.id.widgetSlotField, fieldLabel);
            rv.setOnClickPendingIntent(R.id.widgetSlotField, fieldPromptPi(ctx, 8210 + stage, stage));
            rv.setOnClickPendingIntent(R.id.widgetSnippetBox, fieldPromptPi(ctx, 8200 + stage, stage));
            rv.setOnClickPendingIntent(R.id.widgetSlotReset, broadcastPi(ctx, 8233, NoteNotificationHelper.ACTION_STAGE_RESET));
            rv.setOnClickPendingIntent(R.id.widgetSlotDone, broadcastPi(ctx, 8240, NoteNotificationHelper.ACTION_STAGE_DONE));

            awm.updateAppWidget(id, rv);
        }
    }

    private static PendingIntent broadcastPi(Context ctx, int req, String action) {
        Intent in = new Intent(ctx, NoteActionReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(ctx, req, in, immFlags());
    }

    private static PendingIntent fieldPromptPi(Context ctx, int req, int stage) {
        Intent in = new Intent(ctx, WidgetQuickActivity.class)
                .putExtra("native_action", "stage_input")
                .putExtra("stage", stage)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, req, in, immFlags());
    }

    private static int immFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }
}
