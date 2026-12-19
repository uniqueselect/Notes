package com.unique.select.notes;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Provides clear in-widget selectable cards (Subsections, Folders, Categories, Tags)
 * inside NotesSessionWidgetProvider with active selection indicators and zero popups.
 */
public final class NotesWidgetListService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new WidgetListFactory(getApplicationContext());
    }

    private static final class PickEntry {
        final String label;
        final String value;
        final String meta;
        final boolean selected;

        PickEntry(String label, String value, String meta, boolean selected) {
            this.label = label;
            this.value = value;
            this.meta = meta;
            this.selected = selected;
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
            String curSub = draft.optString("sub", "").trim();
            String curFol = draft.optString("folder", "").trim();
            String curCat = draft.optString("cat", "").trim();
            String curTags = draft.optString("tags", "").trim().toLowerCase();
            JSONObject snap = NotesWidgetStorage.getSnapshot(ctx);

            if (currentStage == 4) {
                if (!curSub.isEmpty()) {
                    items.add(new PickEntry("Clear Subsection", "__clear__", "Reset", false));
                } else {
                    items.add(new PickEntry("Keep at Root", "__skip__", "Skip \u203A", false));
                }
                JSONArray arr = snap.optJSONArray("subsections");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", "").trim();
                    if (!nm.isEmpty()) {
                        String sec = o.optString("section", "");
                        boolean active = nm.equalsIgnoreCase(curSub);
                        items.add(new PickEntry(nm, nm, sec.isEmpty() ? "\u203A" : sec, active));
                    }
                }
                items.add(new PickEntry("+ Type New Subsection", "__custom__", "Keyboard", false));
            } else if (currentStage == 5) {
                if (!curFol.isEmpty()) {
                    items.add(new PickEntry("Clear Folder", "__clear__", "Reset", false));
                } else {
                    items.add(new PickEntry("Root / No Folder", "__skip__", "Skip \u203A", false));
                }
                JSONArray arr = snap.optJSONArray("folders");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("title", "").trim();
                    int num = o.optInt("num", 0);
                    if (!nm.isEmpty()) {
                        boolean active = nm.equalsIgnoreCase(curFol);
                        items.add(new PickEntry((num > 0 ? ("#" + num + "  ") : "") + nm, nm, "Folder", active));
                    }
                }
                items.add(new PickEntry("+ Type New Folder", "__custom__", "Keyboard", false));
            } else if (currentStage == 6) {
                if (!curCat.isEmpty()) {
                    items.add(new PickEntry("Clear Category", "__clear__", "Reset", false));
                } else {
                    items.add(new PickEntry("No Category", "__skip__", "Skip \u203A", false));
                }
                JSONArray arr = snap.optJSONArray("categories");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", o.optString("title", "")).trim();
                    if (!nm.isEmpty()) {
                        boolean active = nm.equalsIgnoreCase(curCat);
                        items.add(new PickEntry(nm, nm, "Cat", active));
                    }
                }
                items.add(new PickEntry("+ Type New Category", "__custom__", "Keyboard", false));
            } else if (currentStage == 7) {
                if (!curTags.isEmpty()) {
                    items.add(new PickEntry("Clear Selected Tags", "__clear__", "Reset", false));
                } else {
                    items.add(new PickEntry("Skip Tags", "__skip__", "Done", false));
                }
                JSONArray arr = snap.optJSONArray("tags");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", o.optString("title", "")).trim();
                    if (!nm.isEmpty()) {
                        boolean active = hasTagToken(curTags, nm);
                        items.add(new PickEntry("#" + nm, nm, active ? "Added" : "Tap", active));
                    }
                }
                items.add(new PickEntry("+ Type New Tags", "__custom__", "Keyboard", false));
            }
        }

        private static boolean hasTagToken(String curLower, String tag) {
            if (curLower.isEmpty() || tag.isEmpty()) return false;
            String t = tag.toLowerCase();
            String[] parts = curLower.split(",");
            for (String p : parts) {
                if (p.trim().equals(t)) return true;
            }
            return false;
        }

        @Override public int getCount() { return items.size(); }

        @Override
        public RemoteViews getViewAt(int position) {
            if (position < 0 || position >= items.size()) return null;
            PickEntry pe = items.get(position);
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_pick_row);
            rv.setInt(R.id.widgetPickRowRoot, "setBackgroundResource",
                    pe.selected ? R.drawable.widget_row_selected : R.drawable.widget_row_normal);
            rv.setTextViewText(R.id.widgetPickRowIcon,
                    pe.selected ? "\u2713" : ("__custom__".equals(pe.value) ? "+" : "\u25CB"));
            rv.setTextColor(R.id.widgetPickRowIcon,
                    Color.parseColor(pe.selected ? "#38BDF8" : "#7DD3FC"));
            rv.setTextViewText(R.id.widgetPickRowText, pe.label);
            rv.setTextColor(R.id.widgetPickRowText,
                    Color.parseColor(pe.selected ? "#FFFFFF" : "#E2F1FF"));
            rv.setTextViewText(R.id.widgetPickRowMeta, pe.meta);
            rv.setTextColor(R.id.widgetPickRowMeta,
                    Color.parseColor(pe.selected ? "#38BDF8" : "#7DD3FC"));

            Intent fill = new Intent();
            fill.putExtra(NoteNotificationHelper.EXTRA_PICK_STAGE, currentStage);
            fill.putExtra(NoteNotificationHelper.EXTRA_PICK_VAL, pe.value);
            rv.setOnClickFillInIntent(R.id.widgetPickRowRoot, fill);
            return rv;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean hasStableIds() { return false; }
    }
}
