package com.unique.select.notes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;

/** Scrollable Workspace Feed Widget supporting Notes, Articles, Pinned, Folders & Files tabs. */
public final class NotesFeedWidgetProvider extends AppWidgetProvider {
    static final String ACTION_TAB = "com.unique.select.notes.WIDGET_FEED_TAB";
    static final String ACTION_REFRESH = "com.unique.select.notes.WIDGET_FEED_REFRESH";
    static final String EXTRA_TAB = "tab";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateAll(context, appWidgetManager, appWidgetIds);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent == null || context == null || NotesStealthManager.isWidgetsSuppressed(context)) return;
        String act = intent.getAction();
        if (ACTION_TAB.equals(act)) {
            String tab = intent.getStringExtra(EXTRA_TAB);
            if (tab != null) NotesWidgetStorage.setFeedTab(context, tab);
        } else if (ACTION_REFRESH.equals(act)) {
            NotesWidgetStorage.updateAllWidgets(context);
        }
    }

    static void updateAll(Context ctx, AppWidgetManager awm, int[] ids) {
        if (ids == null || ids.length == 0 || NotesStealthManager.isWidgetsSuppressed(ctx)) return;
        String tab = NotesWidgetStorage.getFeedTab(ctx);
        JSONArray items = NotesWidgetStorage.getItemsForTab(ctx, tab);
        for (int id : ids) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_feed);
            rv.setTextViewText(R.id.widgetFeedHeading, tab.toUpperCase() + " (" + items.length() + ")");

            Intent svc = new Intent(ctx, NotesFeedWidgetService.class);
            svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
            rv.setRemoteAdapter(R.id.widgetFeedList, svc);
            rv.setEmptyView(R.id.widgetFeedList, R.id.widgetFeedEmpty);
            rv.setViewVisibility(R.id.widgetFeedEmpty, items.length() == 0 ? View.VISIBLE : View.GONE);

            Intent rowTpl = new Intent(ctx, WidgetQuickActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int mutFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            rv.setPendingIntentTemplate(R.id.widgetFeedList, PendingIntent.getActivity(ctx, 8200, rowTpl, mutFlags));

            int imFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            String newAct = "articles".equals(tab) ? "new_article" : ("folders".equals(tab) ? "new_folder" : ("files".equals(tab) ? "new_file" : "new_note"));
            Intent addIn = new Intent(ctx, WidgetQuickActivity.class).putExtra("native_action", newAct)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            rv.setOnClickPendingIntent(R.id.widgetFeedAddBtn, PendingIntent.getActivity(ctx, 8201, addIn, imFlags));

            Intent refIn = new Intent(ctx, NotesFeedWidgetProvider.class).setAction(ACTION_REFRESH);
            rv.setOnClickPendingIntent(R.id.widgetFeedRefreshBtn, PendingIntent.getBroadcast(ctx, 8202, refIn, imFlags));

            bindTab(ctx, rv, R.id.wfTabNotes, "notes", tab, 8210, imFlags);
            bindTab(ctx, rv, R.id.wfTabArticles, "articles", tab, 8211, imFlags);
            bindTab(ctx, rv, R.id.wfTabPinned, "pinned", tab, 8212, imFlags);
            bindTab(ctx, rv, R.id.wfTabFolders, "folders", tab, 8213, imFlags);
            bindTab(ctx, rv, R.id.wfTabFiles, "files", tab, 8214, imFlags);

            awm.updateAppWidget(id, rv);
        }
    }

    private static void bindTab(Context ctx, RemoteViews rv, int viewId, String tabKey, String activeTab, int reqCode, int imFlags) {
        boolean on = tabKey.equals(activeTab);
        rv.setInt(viewId, "setBackgroundColor", on ? Color.parseColor("#38BDF8") : Color.parseColor("#2638BDF8"));
        rv.setTextColor(viewId, on ? Color.parseColor("#041322") : Color.parseColor("#E0F2FE"));
        Intent in = new Intent(ctx, NotesFeedWidgetProvider.class).setAction(ACTION_TAB).putExtra(EXTRA_TAB, tabKey);
        rv.setOnClickPendingIntent(viewId, PendingIntent.getBroadcast(ctx, reqCode, in, imFlags));
    }
}
