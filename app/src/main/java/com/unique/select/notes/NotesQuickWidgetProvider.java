package com.unique.select.notes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

/** Single Home Screen AppWidget (+ • Note): + Note, + Article, + Folder, + File, Organize, Search, Open App. */
public final class NotesQuickWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateAll(context, appWidgetManager, appWidgetIds);
    }

    static void updateAll(Context ctx, AppWidgetManager awm, int[] ids) {
        if (ids == null || ids.length == 0 || NotesStealthManager.isWidgetsSuppressed(ctx)) return;
        for (int id : ids) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_quick_dock);
            rv.setOnClickPendingIntent(R.id.widgetQuickOpenBtn, actionPi(ctx, 8100, null));
            rv.setOnClickPendingIntent(R.id.widgetBtnNote, actionPi(ctx, 8101, "new_note"));
            rv.setOnClickPendingIntent(R.id.widgetBtnArticle, actionPi(ctx, 8102, "new_article"));
            rv.setOnClickPendingIntent(R.id.widgetBtnFolder, actionPi(ctx, 8103, "new_folder"));
            rv.setOnClickPendingIntent(R.id.widgetBtnFile, actionPi(ctx, 8104, "new_file"));
            rv.setOnClickPendingIntent(R.id.widgetBtnOrganize, actionPi(ctx, 8106, "organize"));
            rv.setOnClickPendingIntent(R.id.widgetBtnSearch, actionPi(ctx, 8105, "focus_search"));
            awm.updateAppWidget(id, rv);
        }
    }

    private static PendingIntent actionPi(Context ctx, int req, String nativeAction) {
        Class<?> target = (nativeAction == null) ? MainActivity.class : WidgetQuickActivity.class;
        Intent in = new Intent(ctx, target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (nativeAction != null) in.putExtra("native_action", nativeAction);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getActivity(ctx, req, in, flags);
    }
}
