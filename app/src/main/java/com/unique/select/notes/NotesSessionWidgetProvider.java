package com.unique.select.notes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

/**
 * Resizable Home Screen Widget replicating the 7-stage Notification Tile cleanly:
 * - Stages 3-7 (Type, Standard/Private Space, Subsection, Folder, Category, Tags),
 *   Step Prev/Next navigation, Reset confirmation & Done ALL execute directly inside the widget.
 * - Stage 3 selects Note / Article / File & Standard / Private in-place without auto-skipping.
 * - Only freeform keyboard typing (prohibited inside launcher RemoteViews by Android OS)
 *   opens the minimal bottom keyboard bar.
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
        String lastCtrl = d.optString("lastCtrl", "");

        String dTitle = d.optString("title", "");
        String dBody = d.optString("body", "");
        String dKind = d.optString("kind", "note");
        boolean kindSet = d.optBoolean("kindSet", false);
        boolean spaceSet = d.optBoolean("spaceSet", false);
        boolean isPriv = d.optBoolean("isPrivate", false);
        String dSub = d.optString("sub", "");
        String dFol = d.optString("folder", "");
        String dCat = d.optString("cat", "");
        String dTags = d.optString("tags", "");
        String targetStr = NoteNotificationHelper.formatTargetSummary(prefs);

        String typeLabel = "article".equals(dKind) ? "Article" : ("file".equals(dKind) ? "File" : "Note");
        String fieldLabel = NoteNotificationHelper.stageFieldLabel(stage);
        String headText = "Step " + stage + "/7 · " + fieldLabel;

        StringBuilder metaLine = new StringBuilder();
        if (!dSub.isEmpty()) metaLine.append("Sub: ").append(dSub);
        if (!dFol.isEmpty()) { if (metaLine.length() > 0) metaLine.append(" · "); metaLine.append("Folder: ").append(dFol); }
        if (!dCat.isEmpty()) { if (metaLine.length() > 0) metaLine.append(" · "); metaLine.append("Cat: ").append(dCat); }
        if (!dTags.isEmpty()) { if (metaLine.length() > 0) metaLine.append(" · "); metaLine.append("Tags: ").append(dTags); }

        for (int id : ids) {
            Bundle opts = awm.getAppWidgetOptions(id);
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170) : 170;

            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_session_capture);
            rv.setTextViewText(R.id.widgetHeaderStep, headText);
            boolean prevAct = "prev".equals(lastCtrl);
            boolean nextAct = "next".equals(lastCtrl);
            rv.setInt(R.id.widgetBtnPrev, "setBackgroundResource", prevAct ? R.drawable.widget_pill_selected : R.drawable.widget_pill_normal);
            rv.setTextColor(R.id.widgetBtnPrev, Color.parseColor(prevAct ? "#041527" : "#E0F2FE"));
            rv.setInt(R.id.widgetBtnNext, "setBackgroundResource", nextAct ? R.drawable.widget_pill_selected : R.drawable.widget_pill_normal);
            rv.setTextColor(R.id.widgetBtnNext, Color.parseColor(nextAct ? "#041527" : "#E0F2FE"));
            rv.setOnClickPendingIntent(R.id.widgetBtnPrev, broadcastPi(ctx, 8251, NoteNotificationHelper.ACTION_WIDGET_PREV));
            rv.setOnClickPendingIntent(R.id.widgetBtnNext, broadcastPi(ctx, 8252, NoteNotificationHelper.ACTION_WIDGET_NEXT));

            // Header Standard / Private space pill (only highlighted when user explicitly clicked Header Space)
            boolean headerSpaceClicked = "space_header".equals(lastCtrl);
            rv.setTextViewText(R.id.widgetHeaderSpace, (headerSpaceClicked ? "\u2713 " : "") + (isPriv ? "Private" : "Standard"));
            rv.setInt(R.id.widgetHeaderSpace, "setBackgroundResource",
                    !headerSpaceClicked ? R.drawable.widget_pill_normal : (isPriv ? R.drawable.widget_pill_private : R.drawable.widget_pill_standard));
            rv.setTextColor(R.id.widgetHeaderSpace, Color.parseColor(headerSpaceClicked ? "#FFFFFF" : "#E0F2FE"));
            rv.setOnClickPendingIntent(R.id.widgetHeaderSpace, broadcastPi(ctx, 8264, NoteNotificationHelper.ACTION_WIDGET_TOGGLE_SPACE));

            if (targetStr.isEmpty()) {
                rv.setViewVisibility(R.id.widgetTargetLine, View.GONE);
            } else {
                rv.setViewVisibility(R.id.widgetTargetLine, View.VISIBLE);
                rv.setTextViewText(R.id.widgetTargetLine, "Target: " + targetStr);
            }

            // Read-Only Draft Summary Card
            rv.setTextViewText(R.id.widgetSummaryTitle, dTitle.isEmpty() ? "Title: Not set" : dTitle);
            rv.setTextColor(R.id.widgetSummaryTitle, dTitle.isEmpty() ? Color.parseColor("#94A3B8") : Color.parseColor("#F8FAFC"));
            rv.setTextViewText(R.id.widgetSummaryTypeBadge, typeLabel);

            if (stage >= 4 && minH < 210 && dBody.isEmpty()) {
                rv.setViewVisibility(R.id.widgetSummaryBody, View.GONE);
            } else {
                rv.setViewVisibility(R.id.widgetSummaryBody, View.VISIBLE);
                rv.setTextViewText(R.id.widgetSummaryBody, dBody.isEmpty() ? "No content yet" : dBody);
                rv.setTextColor(R.id.widgetSummaryBody, dBody.isEmpty() ? Color.parseColor("#64748B") : Color.parseColor("#CBD5E1"));
                rv.setInt(R.id.widgetSummaryBody, "setMaxLines", stage <= 2 ? (minH >= 240 ? 3 : 2) : 1);
            }

            if (metaLine.length() > 0) {
                rv.setViewVisibility(R.id.widgetSummaryMeta, View.VISIBLE);
                rv.setTextViewText(R.id.widgetSummaryMeta, metaLine.toString());
            } else {
                rv.setViewVisibility(R.id.widgetSummaryMeta, View.GONE);
            }

            // Dedicated Current-Step Interactive Panel
            rv.setTextViewText(R.id.widgetStageGuideTitle, stageGuideHeading(stage));
            if (stage <= 2) {
                rv.setViewVisibility(R.id.widgetStageQuickNew, View.GONE);
                rv.setViewVisibility(R.id.widgetStageQuickSkip, View.VISIBLE);
                rv.setTextViewText(R.id.widgetStageQuickSkip, "Next \u25B8");
                rv.setOnClickPendingIntent(R.id.widgetStageQuickSkip, broadcastPi(ctx, 8253, NoteNotificationHelper.ACTION_WIDGET_NEXT));

                rv.setViewVisibility(R.id.widgetTextPromptBox, View.VISIBLE);
                rv.setViewVisibility(R.id.widgetInlineTypeArea, View.GONE);
                rv.setViewVisibility(R.id.widgetPickList, View.GONE);

                if (stage == 1) {
                    rv.setTextViewText(R.id.widgetPromptMain, dTitle.isEmpty() ? "Tap here to enter Title" : dTitle);
                    rv.setTextViewText(R.id.widgetPromptSub, dTitle.isEmpty()
                            ? "Opens quick keyboard bar · Draft auto-saves until Done"
                            : "Tap to edit Title · Or tap Next to write Content");
                } else {
                    rv.setTextViewText(R.id.widgetPromptMain, dBody.isEmpty() ? "Tap here to write Content" : dBody);
                    rv.setTextViewText(R.id.widgetPromptSub, dBody.isEmpty()
                            ? "Opens quick keyboard bar · Auto-saves to Drafts"
                            : "Tap to append text · Or tap Next to choose Type");
                }
                rv.setInt(R.id.widgetPromptMain, "setMaxLines", minH >= 240 ? 6 : 3);
                rv.setOnClickPendingIntent(R.id.widgetTextPromptBox, fieldPromptPi(ctx, 8210 + stage, stage));
            } else if (stage == 3) {
                rv.setViewVisibility(R.id.widgetStageQuickNew, View.VISIBLE);
                rv.setTextViewText(R.id.widgetStageQuickNew, "Type...");
                rv.setOnClickPendingIntent(R.id.widgetStageQuickNew, fieldPromptPi(ctx, 8213, 3));
                rv.setViewVisibility(R.id.widgetStageQuickSkip, View.GONE);

                rv.setViewVisibility(R.id.widgetTextPromptBox, View.GONE);
                rv.setViewVisibility(R.id.widgetInlineTypeArea, View.VISIBLE);
                rv.setViewVisibility(R.id.widgetPickList, View.GONE);

                // Only highlight Type/Space in Stage 3 once explicitly clicked!
                styleTogglePill(rv, R.id.widgetPickNote, (kindSet && "note".equals(dKind)) || "kind_note".equals(lastCtrl), "Note");
                styleTogglePill(rv, R.id.widgetPickArticle, (kindSet && "article".equals(dKind)) || "kind_article".equals(lastCtrl), "Article");
                styleTogglePill(rv, R.id.widgetPickFile, (kindSet && "file".equals(dKind)) || "kind_file".equals(lastCtrl), "File");

                rv.setOnClickPendingIntent(R.id.widgetPickNote, pickKindPi(ctx, 8261, "note"));
                rv.setOnClickPendingIntent(R.id.widgetPickArticle, pickKindPi(ctx, 8262, "article"));
                rv.setOnClickPendingIntent(R.id.widgetPickFile, pickKindPi(ctx, 8263, "file"));

                // Space selector cards
                boolean stdSel = (spaceSet && !isPriv) || "space_std".equals(lastCtrl);
                boolean privSel = (spaceSet && isPriv) || "space_priv".equals(lastCtrl);
                rv.setTextViewText(R.id.widgetPickStd, (stdSel ? "\u2713 " : "") + "Standard");
                rv.setInt(R.id.widgetPickStd, "setBackgroundResource", stdSel ? R.drawable.widget_pill_standard : R.drawable.widget_pill_normal);
                rv.setTextColor(R.id.widgetPickStd, Color.parseColor(stdSel ? "#FFFFFF" : "#E0F2FE"));
                rv.setOnClickPendingIntent(R.id.widgetPickStd, pickSpacePi(ctx, 8265, false));

                rv.setTextViewText(R.id.widgetPickPriv, (privSel ? "\u2713 " : "") + "Private");
                rv.setInt(R.id.widgetPickPriv, "setBackgroundResource", privSel ? R.drawable.widget_pill_private : R.drawable.widget_pill_normal);
                rv.setTextColor(R.id.widgetPickPriv, Color.parseColor(privSel ? "#FFFFFF" : "#E0F2FE"));
                rv.setOnClickPendingIntent(R.id.widgetPickPriv, pickSpacePi(ctx, 8266, true));

                rv.setInt(R.id.widgetTypeNextBtn, "setBackgroundResource", R.drawable.widget_pill_normal);
                rv.setTextColor(R.id.widgetTypeNextBtn, Color.parseColor("#E0F2FE"));
                rv.setOnClickPendingIntent(R.id.widgetTypeNextBtn, broadcastPi(ctx, 8267, NoteNotificationHelper.ACTION_WIDGET_NEXT));
            } else {
                rv.setViewVisibility(R.id.widgetStageQuickNew, View.VISIBLE);
                rv.setTextViewText(R.id.widgetStageQuickNew, "+ Type");
                rv.setOnClickPendingIntent(R.id.widgetStageQuickNew, fieldPromptPi(ctx, 8210 + stage, stage));

                rv.setViewVisibility(R.id.widgetStageQuickSkip, View.VISIBLE);
                rv.setTextViewText(R.id.widgetStageQuickSkip, stage < 7 ? "Skip \u25B8" : "Step 1 \u25B8");
                rv.setOnClickPendingIntent(R.id.widgetStageQuickSkip, broadcastPi(ctx, 8254, NoteNotificationHelper.ACTION_WIDGET_NEXT));

                rv.setViewVisibility(R.id.widgetTextPromptBox, View.GONE);
                rv.setViewVisibility(R.id.widgetInlineTypeArea, View.GONE);
                rv.setViewVisibility(R.id.widgetPickList, View.VISIBLE);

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
            }

            // Bottom Action Bar
            if (resetArmed) {
                rv.setViewVisibility(R.id.widgetThreeTileBar, View.GONE);
                rv.setViewVisibility(R.id.widgetResetConfirmBar, View.VISIBLE);
                rv.setOnClickPendingIntent(R.id.widgetResetCancel, broadcastPi(ctx, 8234, NoteNotificationHelper.ACTION_WIDGET_RESET_CANCEL));
                rv.setOnClickPendingIntent(R.id.widgetResetConfirm, broadcastPi(ctx, 8235, NoteNotificationHelper.ACTION_WIDGET_RESET_CONFIRM));
            } else {
                rv.setViewVisibility(R.id.widgetThreeTileBar, View.VISIBLE);
                rv.setViewVisibility(R.id.widgetResetConfirmBar, View.GONE);

                String primaryLabel;
                if (stage == 1) primaryLabel = dTitle.isEmpty() ? "Enter Title" : "Edit Title";
                else if (stage == 2) primaryLabel = dBody.isEmpty() ? "Write Content" : "Add Content";
                else if (stage == 3) primaryLabel = "Enter Type";
                else primaryLabel = "Type " + fieldLabel;
                boolean fieldFocused = "field_open".equals(lastCtrl);
                rv.setInt(R.id.widgetSlotField, "setBackgroundResource", fieldFocused ? R.drawable.widget_pill_selected : R.drawable.widget_pill_normal);
                rv.setTextColor(R.id.widgetSlotField, Color.parseColor(fieldFocused ? "#041527" : "#E0F2FE"));
                rv.setTextViewText(R.id.widgetSlotField, primaryLabel);
                rv.setOnClickPendingIntent(R.id.widgetSlotField, fieldPromptPi(ctx, 8210 + stage, stage));

                rv.setInt(R.id.widgetSlotReset, "setBackgroundResource", R.drawable.widget_pill_normal);
                rv.setTextColor(R.id.widgetSlotReset, Color.parseColor("#FECACA"));
                rv.setOnClickPendingIntent(R.id.widgetSlotReset, broadcastPi(ctx, 8233, NoteNotificationHelper.ACTION_WIDGET_RESET_ASK));

                boolean doneFocused = "done".equals(lastCtrl);
                rv.setInt(R.id.widgetSlotDone, "setBackgroundResource", doneFocused ? R.drawable.widget_pill_selected : R.drawable.widget_pill_normal);
                rv.setTextColor(R.id.widgetSlotDone, Color.parseColor(doneFocused ? "#041527" : "#E0F2FE"));
                rv.setOnClickPendingIntent(R.id.widgetSlotDone, broadcastPi(ctx, 8240, NoteNotificationHelper.ACTION_STAGE_DONE));
            }

            awm.updateAppWidget(id, rv);
            if (stage >= 4) awm.notifyAppWidgetViewDataChanged(id, R.id.widgetPickList);
        }
    }

    private static void styleTogglePill(RemoteViews rv, int viewId, boolean selected, String label) {
        rv.setTextViewText(viewId, (selected ? "\u2713 " : "") + label);
        rv.setInt(viewId, "setBackgroundResource", selected ? R.drawable.widget_pill_selected : R.drawable.widget_pill_normal);
        rv.setTextColor(viewId, Color.parseColor(selected ? "#041527" : "#E2F1FF"));
    }

    private static String stageGuideHeading(int stage) {
        switch (stage) {
            case 2: return "2. Write Content";
            case 3: return "3. Choose Type & Space (in-widget)";
            case 4: return "4. Pick Subsection (tap item)";
            case 5: return "5. Pick Folder (tap item)";
            case 6: return "6. Pick Category (tap item)";
            case 7: return "7. Toggle Tags (tap multiple)";
            default: return "1. Enter Title";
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

    private static PendingIntent pickSpacePi(Context ctx, int req, boolean priv) {
        Intent in = new Intent(ctx, NoteActionReceiver.class)
                .setPackage(ctx.getPackageName())
                .setAction(NoteNotificationHelper.ACTION_WIDGET_SET_SPACE)
                .putExtra(NoteNotificationHelper.EXTRA_PICK_PRIV, priv)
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
