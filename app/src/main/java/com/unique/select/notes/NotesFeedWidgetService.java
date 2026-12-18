package com.unique.select.notes;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

/** RemoteViewsService adapter populating Workspace Feed Widget items cleanly. */
public final class NotesFeedWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new FeedFactory(getApplicationContext());
    }

    private static final class FeedFactory implements RemoteViewsFactory {
        private final Context ctx;
        private JSONArray items = new JSONArray();

        FeedFactory(Context c) { this.ctx = c; }

        @Override public void onCreate() { reload(); }
        @Override public void onDataSetChanged() { reload(); }
        @Override public void onDestroy() { items = new JSONArray(); }

        private void reload() {
            if (NotesStealthManager.isWidgetsSuppressed(ctx)) {
                items = new JSONArray();
                return;
            }
            items = NotesWidgetStorage.getItemsForTab(ctx, NotesWidgetStorage.getFeedTab(ctx));
        }

        @Override public int getCount() { return items.length(); }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.widget_feed_row);
            JSONObject o = items.optJSONObject(position);
            if (o == null) return row;
            int num = o.optInt("num", position + 1);
            String title = o.optString("title", "Untitled");
            String sub = o.optString("sub", "");
            String kind = o.optString("kind", "NOTE");
            row.setTextViewText(R.id.wfRowNum, "#" + num);
            row.setTextViewText(R.id.wfRowTitle, title);
            row.setTextViewText(R.id.wfRowBadge, kind.toUpperCase());
            row.setTextViewText(R.id.wfRowSub, sub);

            Intent fill = new Intent();
            String id = o.optString("id", "");
            if ("folder".equals(kind)) fill.putExtra("open_folder_id", id);
            else if ("file".equals(kind) || "sfile".equals(kind)) fill.putExtra("native_action", "view_files");
            else fill.putExtra("open_note_id", id);
            row.setOnClickFillInIntent(R.id.widgetFeedRow, fill);
            return row;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean hasStableIds() { return false; }
    }
}
