package com.unique.select.notes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

/**
 * Resizable Home Screen Widget replicating the exact 7-stage Notification Tile flow:
 * Stages 3-7 (Type, Subsection, Folder, Category, Tags), Reset confirmation, Prev/Next step
 * navigation, and Done all run directly INSIDE the widget via BroadcastReceiver & RemoteViewsService
 * with zero floating windows. Only freeform keyboard typing (blocked inside RemoteViews by Android OS)
 * invokes the dim-free inline keyboard bar.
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

    @SuppressWarnings("deprecation")
    static void updateAll(Context ctx, AppWidgetManager awm, int[] ids) {
        if (ctx == null || awm == null || ids == null || ids.length == 0) return;
        if (NotesStealthManager.isWidgetsSuppressed(ctx)) return;

        JSONObject d = NoteNotificationHelper.getDraftState(ctx);
        SharedPreferences prefs = ctx.getSharedPreferences(NoteNotificationHelper.PREFS, Context.MODE_PRIVATE);
        int stage = d.optInt("stage", 1);
        if (stage < 1 || stage > 7) stage = 1;
        boolean resetArmed = d.optBoolean("resetArmed", false);

        String dTitle = d.optString("title", "");
        String dBody = d.optString("body", "");
        String dKind = d.optString("kind", "note");
        boolean isPriv = d.optBoolean("isPrivate", false);
        String dSub = d.optString("sub", "");
        String dFol = d.optString("folder", "");
        String dCat = d.optString("cat", "");
        String dTags = d.optString("tags", "");
        String targetStr = NoteNotificationHelper.formatTargetSummary(prefs);

        String typeLabel = "article".equals(dKind) ? "Article" : ("file".equals(dKind) ? "File" : "Note");
        String fieldLabel = NoteNotificationHelper.stageFieldLabel(stage);
        String headText = !dTitle.isEmpty()
                ? (dTitle + " · " + fieldLabel + " (" + stage + "/7)")
                : ("Notes · " + fieldLabel + " (" + stage + "/7)");

        StringBuilder meta = new StringBuilder();
        meta.append(isPriv ? "Private · " : "Standard · ").append(typeLabel);
        if (!dSub.isEmpty()) meta.append(" · Sub: ").append(dSub);
        if (!dFol.isEmpty()) meta.append(" · Folder: ").append(dFol);
        if (!dCat.isEmpty()) meta.append(" · Cat: ").append(dCat);
        if (!dTags.isEmpty()) meta.append(" · Tags: ").append(dTags);

        String bodyPreview = dBody.isEmpty()
                ? ("Drafts synced automatically until Done")
                : dBody;

        for (int id : ids) {
            Bundle opts = awm.getAppWidgetOptions(id);
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160) : 160;
            int bodyMaxLines = stage >= 4 ? 2 : (minH >= 290 ? 18 : (minH >= 220 ? 10 : (minH >= 165 ? 5 : 2)));

            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_session_capture);
            rv.setTextViewText(R.id.widgetHeaderStep, headText);
            rv.setOnClickPendingIntent(R.id.widgetBtnPrev, broadcastPi(ctx, 8251, NoteNotificationHelper.ACTION_WIDGET_PREV));
            rv.setOnClickPendingIntent(R.id.widgetBtnNext, broadcastPi(ctx, 8252, NoteNotificationHelper.ACTION_WIDGET_NEXT));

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

            // Stage-specific IN-WIDGET controls (zero floating window for Type, Subsection, Folder, Category, Tags!)
            if (stage == 3) {
                rv.setViewVisibility(R.id.widgetInlineTypeBar, View.VISIBLE);
                rv.setViewVisibility(R.id.widgetPickList, View.GONE);
                rv.setViewVisibility(R.id.widgetPreviewBody, View.VISIBLE);

                rv.setTextViewText(R.id.widgetPickSpace, isPriv ? "Private" : "Standard");
                rv.setOnClickPendingIntent(R.id.widgetPickNote, pickKindPi(ctx, 8261, "note"));
                rv.setOnClickPendingIntent(R.id.widgetPickArticle, pickKindPi(ctx, 8262, "article"));
                rv.setOnClickPendingIntent(R.id.widgetPickFile, pickKindPi(ctx, 8263, "file"));
                rv.setOnClickPendingIntent(R.id.widgetPickSpace, broadcastPi(ctx, 8264, NoteNotificationHelper.ACTION_WIDGET_TOGGLE_SPACE));
            } else if (stage >= 4) {
                rv.setViewVisibility(R.id.widgetInlineTypeBar, View.GONE);
                rv.setViewVisibility(R.id.widgetPickList, View.VISIBLE);
                rv.setViewVisibility(R.id.widgetPreviewBody, minH >= 200 ? View.VISIBLE : View.GONE);

                Intent svc = new Intent(ctx, NotesWidgetListService.class);
                svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
                rv.setRemoteAdapter(R.id.widgetPickList, svc);

                Intent tpl = new Intent(ctx, NoteActionReceiver.class)
                        .setPackage(ctx.getPackageName())
                        .setAction(NoteNotificationHelper.ACTION_WIDGET_PICK_ITEM)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                PendingIntent tplPi = PendingIntent.getBroadcast(ctx, 8270 + stage, tpl, mutableFlags());
                rv.setPendingIntentTemplate(R.id.widgetPickList, tplPi);
            } else {
                rv.setViewVisibility(R.id.widgetInlineTypeBar, View.GONE);
                rv.setViewVisibility(R.id.widgetPickList, View.GONE);
                rv.setViewVisibility(R.id.widgetPreviewBody, View.VISIBLE);
            }

            if (resetArmed) {
                rv.setViewVisibility(R.id.widgetThreeTileBar, View.GONE);
                rv.setViewVisibility(R.id.widgetResetConfirmBar, View.VISIBLE);
                rv.setOnClickPendingIntent(R.id.widgetResetCancel, broadcastPi(ctx, 8234, NoteNotificationHelper.ACTION_WIDGET_RESET_CANCEL));
                rv.setOnClickPendingIntent(R.id.widgetResetConfirm, broadcastPi(ctx, 8235, NoteNotificationHelper.ACTION_WIDGET_RESET_CONFIRM));
            } else {
                rv.setViewVisibility(R.id.widgetThreeTileBar, View.VISIBLE);
                rv.setViewVisibility(R.id.widgetResetConfirmBar, View.GONE);
                rv.setTextViewText(R.id.widgetSlotField, stage >= 4 ? ("Type " + fieldLabel) : fieldLabel);
                PendingIntent primarySlotPi = (stage == 3)
                        ? pickKindPi(ctx, 8210 + stage, "note".equals(dKind) ? "article" : ("article".equals(dKind) ? "file" : "note"))
                        : fieldPromptPi(ctx, 8210 + stage, stage);
                rv.setOnClickPendingIntent(R.id.widgetSlotField, primarySlotPi);
                rv.setOnClickPendingIntent(R.id.widgetSlotReset, broadcastPi(ctx, 8233, NoteNotificationHelper.ACTION_WIDGET_RESET_ASK));
                rv.setOnClickPendingIntent(R.id.widgetSlotDone, broadcastPi(ctx, 8240, NoteNotificationHelper.ACTION_STAGE_DONE));
            }

            awm.updateAppWidget(id, rv);
            awm.notifyAppWidgetViewDataChanged(id, R.id.widgetPickList);
        }
    }

    private static PendingIntent broadcastPi(Context ctx, int req, String action) {
        Intent in = new Intent(ctx, NoteActionReceiver.class)
                .setPackage(ctx.getPackageName())
                .setAction(action)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        return PendingIntent.getBroadcast(ctx, req, in, immFlags());
    }

    private static PendingIntent pickKindPi(Context ctx, int req, String kind) {
        Intent in = new Intent(ctx, NoteActionReceiver.class)
                .setPackage(ctx.getPackageName())
                .setAction(NoteNotificationHelper.ACTION_WIDGET_SET_KIND)
                .putExtra(NoteNotificationHelper.EXTRA_PICK_KIND, kind)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        return PendingIntent.getBroadcast(ctx, req, in, immFlags());
    }

    private static PendingIntent fieldPromptPi(Context ctx, int req, int stage) {
        Intent in = new Intent(ctx, WidgetQuickActivity.class)
                .putExtra("native_action", "stage_input")
                .putExtra("stage", stage)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        return PendingIntent.getActivity(ctx, req, in, immFlags());
    }

    private static int immFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    private static int mutableFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
    }
}
