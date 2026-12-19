package com.unique.select.notes;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Provides in-widget selectable lists (Subsections, Folders, Categories, Tags) inside
 * NotesSessionWidgetProvider without opening any floating dialog windows.
 */
public final class NotesWidgetListService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new WidgetListFactory(getApplicationContext());
    }

    private static final class PickEntry {
        final String label;
        final String value;
        PickEntry(String label, String value) {
            this.label = label;
            this.value = value;
        }
    }

    private static final class WidgetListFactory implements RemoteViewsFactory {
        private final Context ctx;
        private final List<PickEntry> items = new ArrayList<>();
        private int currentStage = 4;

        WidgetListFactory(Context ctx) {
            this.ctx = ctx;
        }

        @Override public void onCreate() { reload(); }
        @Override public void onDataSetChanged() { reload(); }
        @Override public void onDestroy() { items.clear(); }

        private void reload() {
            items.clear();
            JSONObject draft = NoteNotificationHelper.getDraftState(ctx);
            currentStage = draft.optInt("stage", 1);
            JSONObject snap = NotesWidgetStorage.getSnapshot(ctx);

            if (currentStage == 4) {
                items.add(new PickEntry("Keep at Root (Skip) ->", "__skip__"));
                JSONArray arr = snap.optJSONArray("subsections");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", "").trim();
                    if (!nm.isEmpty()) {
                        String sec = o.optString("section", "");
                        String lbl = sec.isEmpty() ? nm : ("[" + sec + "] " + nm);
                        items.add(new PickEntry(lbl, nm));
                    }
                }
                items.add(new PickEntry("+ Type New Subsection...", "__custom__"));
            } else if (currentStage == 5) {
                items.add(new PickEntry("Root / No Folder (Skip) ->", "__skip__"));
                JSONArray arr = snap.optJSONArray("folders");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("title", "").trim();
                    int num = o.optInt("num", 0);
                    if (!nm.isEmpty()) {
                        items.add(new PickEntry((num > 0 ? ("#" + num + " · ") : "") + nm, nm));
                    }
                }
                items.add(new PickEntry("+ Type New Folder...", "__custom__"));
            } else if (currentStage == 6) {
                items.add(new PickEntry("No Category (Skip) ->", "__skip__"));
                JSONArray arr = snap.optJSONArray("categories");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", o.optString("title", "")).trim();
                    if (!nm.isEmpty()) items.add(new PickEntry(nm, nm));
                }
                items.add(new PickEntry("+ Type New Category...", "__custom__"));
            } else if (currentStage == 7) {
                JSONArray arr = snap.optJSONArray("tags");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", o.optString("title", "")).trim();
                    if (!nm.isEmpty()) items.add(new PickEntry("#" + nm, nm));
                }
                items.add(new PickEntry("+ Type New Tags...", "__custom__"));
            }
        }

        @Override public int getCount() { return items.size(); }

        @Override
        public RemoteViews getViewAt(int position) {
            if (position < 0 || position >= items.size()) return null;
            PickEntry pe = items.get(position);
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_pick_row);
            rv.setTextViewText(R.id.widgetPickRowText, pe.label);

            Intent fill = new Intent();
            fill.putExtra(NoteNotificationHelper.EXTRA_PICK_STAGE, currentStage);
            fill.putExtra(NoteNotificationHelper.EXTRA_PICK_VAL, pe.value);
            rv.setOnClickFillInIntent(R.id.widgetPickRowText, fill);
            return rv;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean hasStableIds() { return false; }
    }
}
