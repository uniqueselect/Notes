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
 * Resizable Home Screen Session Capture Widget.
 * Adapts the exact Notification Session Capture flow (Title, Content, Paste Clipboard,
 * Folder/Subsection, Category/Tag, Type, Pin/Clear Target, Save Session) directly to the
 * Home Screen and scales the live draft preview & editor height dynamically as resized.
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

        JSONObject sess = NoteNotificationHelper.getSessionState(ctx);
        SharedPreferences prefs = ctx.getSharedPreferences(NoteNotificationHelper.PREFS, Context.MODE_PRIVATE);
        int seq = sess.optInt("sessionNum", 1);
        String sTitle = sess.optString("title", "");
        String sBody = sess.optString("body", "");
        String sKind = sess.optString("kind", "note");
        boolean sPriv = sess.optBoolean("isPrivate", false);
        String sFol = sess.optString("folder", "");
        String sSub = sess.optString("sub", "");
        String sCat = sess.optString("cat", "");
        String sTag = sess.optString("tag", "");
        String targetStr = NoteNotificationHelper.formatTargetSummary(prefs);
        boolean hasSessionLoc = !sFol.isEmpty() || !sSub.isEmpty() || !sCat.isEmpty() || !sTag.isEmpty();
        boolean hasPinned = NoteNotificationHelper.hasPinnedTarget(prefs);

        String typeLabel = "article".equals(sKind) ? "Article" : ("file".equals(sKind) ? "File" : "Note");
        String spaceLabel = sPriv ? "Private" : "Standard";

        StringBuilder meta = new StringBuilder();
        meta.append("Folder: ").append(sFol.isEmpty() ? "Root" : sFol);
        if (!sSub.isEmpty()) meta.append(" · Subsection: ").append(sSub);
        if (!sCat.isEmpty()) meta.append(" · Category: ").append(sCat);
        if (!sTag.isEmpty()) meta.append(" · Tag: #").append(sTag);

        String bodyPreview = sBody.isEmpty()
                ? "Tap Write Content or Paste Clipboard to compose in this session."
                : sBody;

        String targetLabel = hasSessionLoc ? "Pin Target" : (hasPinned ? "Clear Target" : "Set Target");

        for (int id : ids) {
            Bundle opts = awm.getAppWidgetOptions(id);
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160) : 160;
            boolean compact = minH < 155;
            int bodyMaxLines = minH >= 300 ? 22 : (minH >= 230 ? 13 : (minH >= 170 ? 6 : 2));

            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_session_capture);
            rv.setTextViewText(R.id.widgetSessBadge, "Session #" + seq + " · " + typeLabel + " (" + spaceLabel + ")");
            rv.setTextViewText(R.id.widgetBtnCycleType, "Type: " + typeLabel);
            rv.setTextViewText(R.id.widgetTargetBanner, targetStr.isEmpty()
                    ? "Pinned Target: Default Notes Root"
                    : ("Pinned Target: " + targetStr));
            rv.setViewVisibility(R.id.widgetTargetBanner, compact && targetStr.isEmpty() ? View.GONE : View.VISIBLE);
            rv.setViewVisibility(R.id.widgetSessMeta, compact && sFol.isEmpty() && sSub.isEmpty() && sCat.isEmpty() && sTag.isEmpty()
                    ? View.GONE : View.VISIBLE);

            rv.setTextViewText(R.id.widgetSessTitle, sTitle.isEmpty() ? "Title: (tap Title to enter)" : sTitle);
            rv.setTextViewText(R.id.widgetSessMeta, meta.toString());
            rv.setTextViewText(R.id.widgetSessBody, bodyPreview);
            rv.setInt(R.id.widgetSessBody, "setMaxLines", bodyMaxLines);
            rv.setTextViewText(R.id.widgetActTarget, targetLabel);

            // Direct 1-tap widget actions (zero popup overhead)
            rv.setOnClickPendingIntent(R.id.widgetBtnCycleType, broadcastPi(ctx, 8201, NoteNotificationHelper.ACTION_CYCLE_TYPE));
            rv.setOnClickPendingIntent(R.id.widgetBtnNewSess, broadcastPi(ctx, 8202, NoteNotificationHelper.ACTION_NEW_SESSION));
            rv.setOnClickPendingIntent(R.id.widgetActTarget, broadcastPi(ctx, 8203, NoteNotificationHelper.ACTION_TOGGLE_TARGET));
            rv.setOnClickPendingIntent(R.id.widgetActSave, broadcastPi(ctx, 8204, NoteNotificationHelper.ACTION_SAVE_SESSION));

            // Open main app button
            Intent openApp = new Intent(ctx, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            rv.setOnClickPendingIntent(R.id.widgetBtnOpenApp,
                    PendingIntent.getActivity(ctx, 8205, openApp, immFlags()));

            // Compact inline input / paste actions (automatically scaled by widget height!)
            rv.setOnClickPendingIntent(R.id.widgetDraftBox, overlayPi(ctx, 8210, "session_body", minH));
            rv.setOnClickPendingIntent(R.id.widgetActTitle, overlayPi(ctx, 8211, "session_title", minH));
            rv.setOnClickPendingIntent(R.id.widgetActBody, overlayPi(ctx, 8212, "session_body", minH));
            rv.setOnClickPendingIntent(R.id.widgetActPaste, overlayPi(ctx, 8213, "paste_clip", minH));
            rv.setOnClickPendingIntent(R.id.widgetActFolderSub, overlayPi(ctx, 8214, "session_folder_sub", minH));
            rv.setOnClickPendingIntent(R.id.widgetActMeta, overlayPi(ctx, 8215, "session_meta", minH));

            awm.updateAppWidget(id, rv);
        }
    }

    private static PendingIntent broadcastPi(Context ctx, int req, String action) {
        Intent in = new Intent(ctx, NoteActionReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(ctx, req, in, immFlags());
    }

    private static PendingIntent overlayPi(Context ctx, int req, String fieldMode, int widgetHeightDp) {
        Intent in = new Intent(ctx, WidgetQuickActivity.class)
                .putExtra("native_action", fieldMode)
                .putExtra("widget_height_dp", widgetHeightDp)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, req, in, immFlags());
    }

    private static int immFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }
}
