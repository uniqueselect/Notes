package com.unique.select.notes;

import android.app.NotificationManager;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Handles Notification Bar & Home Screen Widget actions completely independently of MainActivity
 * (works whether the app is opened, backgrounded, or closed).
 * Reset from Notification requires sending "reset" via RemoteInput; Widget runs in-place without
 * floating windows across Type, Subsection, Folder, Category, Tags, Reset confirm & Done.
 */
public final class NoteActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) return;
        String action = intent.getAction();

        if (NoteNotificationHelper.ACTION_REPOST_QUICK.equals(action)) {
            NoteNotificationHelper.refreshAllCaptureSurfaces(context);
            return;
        }

        if (NoteNotificationHelper.ACTION_DISMISS_NOTIF.equals(action)) {
            int nid = intent.getIntExtra(NoteNotificationHelper.EXTRA_NOTIF_ID, -1);
            if (nid >= 0) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(nid);
            }
            return;
        }

        if (NoteNotificationHelper.ACTION_COPY_TEXT.equals(action)) {
            String txt = intent.getStringExtra(NoteNotificationHelper.EXTRA_COPY_TEXT);
            if (txt != null && !txt.isEmpty()) {
                try {
                    ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Notes", txt));
                    Toast.makeText(context, "Copied to clipboard.", Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) { }
            }
            return;
        }

        if (NoteNotificationHelper.ACTION_UNPIN_NOTE.equals(action)) {
            String noteId = intent.getStringExtra(NoteNotificationHelper.EXTRA_NOTE_ID);
            if (noteId != null && !noteId.isEmpty()) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(NoteNotificationHelper.notifIdFor(noteId));
                NoteNotificationHelper.enqueueNotifUnpin(context, noteId);
                MainActivity.notifyLiveUpdate("window.onWidgetPendingSync&&window.onWidgetPendingSync()");
            }
            return;
        }

        if (NoteNotificationHelper.ACTION_WIDGET_PREV.equals(action)) {
            NoteNotificationHelper.stepStageBy(context, -1);
            return;
        }
        if (NoteNotificationHelper.ACTION_WIDGET_NEXT.equals(action)) {
            NoteNotificationHelper.stepStageBy(context, 1);
            return;
        }
        if (NoteNotificationHelper.ACTION_WIDGET_SET_KIND.equals(action)) {
            String kind = intent.getStringExtra(NoteNotificationHelper.EXTRA_PICK_KIND);
            NoteNotificationHelper.setWidgetKindDirect(context, kind);
            return;
        }
        if (NoteNotificationHelper.ACTION_WIDGET_TOGGLE_SPACE.equals(action)) {
            NoteNotificationHelper.toggleWidgetSpaceDirect(context);
            return;
        }
        if (NoteNotificationHelper.ACTION_WIDGET_RESET_ASK.equals(action)) {
            NoteNotificationHelper.setWidgetResetArmed(context, true);
            return;
        }
        if (NoteNotificationHelper.ACTION_WIDGET_RESET_CANCEL.equals(action)) {
            NoteNotificationHelper.setWidgetResetArmed(context, false);
            return;
        }
        if (NoteNotificationHelper.ACTION_WIDGET_RESET_CONFIRM.equals(action)) {
            NoteNotificationHelper.resetAllCaptureInputs(context);
            Toast.makeText(context, "Cleared.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (NoteNotificationHelper.ACTION_WIDGET_PICK_ITEM.equals(action)) {
            int pStage = intent.getIntExtra(NoteNotificationHelper.EXTRA_PICK_STAGE, 4);
            String pVal = intent.getStringExtra(NoteNotificationHelper.EXTRA_PICK_VAL);
            if ("__custom__".equals(pVal)) {
                Intent pop = new Intent(context, WidgetQuickActivity.class)
                        .putExtra("stage", pStage)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                try { context.startActivity(pop); } catch (Exception ignored) { }
                return;
            }
            String sendVal = "__skip__".equals(pVal) ? "-" : (pVal == null ? "" : pVal);
            if (pStage == 4) NoteNotificationHelper.submitSubsection(context, sendVal);
            else if (pStage == 5) NoteNotificationHelper.submitFolder(context, sendVal);
            else if (pStage == 6) NoteNotificationHelper.submitCategory(context, sendVal);
            else if (pStage == 7) {
                if ("__skip__".equals(pVal)) {
                    NoteNotificationHelper.submitTags(context, "-");
                } else {
                    String cur = NoteNotificationHelper.getDraftState(context).optString("tags", "").trim();
                    String next = cur.isEmpty() ? sendVal : (cur.toLowerCase().contains(sendVal.toLowerCase()) ? cur : (cur + ", " + sendVal));
                    NoteNotificationHelper.submitTags(context, next);
                }
            }
            return;
        }

        if (NoteNotificationHelper.ACTION_STAGE_RESET.equals(action)) {
            String val = "";
            if (Build.VERSION.SDK_INT >= 20) {
                Bundle results = RemoteInput.getResultsFromIntent(intent);
                if (results != null) {
                    CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_INPUT);
                    if (cs != null) val = cs.toString().trim();
                }
            }
            if ("reset".equalsIgnoreCase(val)) {
                NoteNotificationHelper.resetAllCaptureInputs(context);
                Toast.makeText(context, "Notification tile cleared and reset.", Toast.LENGTH_SHORT).show();
            } else {
                NoteNotificationHelper.refreshAllCaptureSurfaces(context);
                Toast.makeText(context, "Type \"reset\" and send to clear the tile.", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (NoteNotificationHelper.ACTION_STAGE_DONE.equals(action)) {
            String savedMsg = NoteNotificationHelper.commitAndResetToStart(context);
            if (savedMsg == null) {
                Toast.makeText(context, "Nothing entered; ready at Title.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(context, savedMsg, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (Build.VERSION.SDK_INT < 20) return;
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results == null) return;
        CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_INPUT);
        String val = cs == null ? "" : cs.toString();

        if (NoteNotificationHelper.ACTION_STAGE_TITLE.equals(action)) {
            NoteNotificationHelper.submitTitle(context, val);
        } else if (NoteNotificationHelper.ACTION_STAGE_CONTENT.equals(action)) {
            NoteNotificationHelper.submitContent(context, val);
        } else if (NoteNotificationHelper.ACTION_STAGE_TYPE.equals(action)) {
            NoteNotificationHelper.submitType(context, val);
        } else if (NoteNotificationHelper.ACTION_STAGE_SUB.equals(action)) {
            NoteNotificationHelper.submitSubsection(context, val);
        } else if (NoteNotificationHelper.ACTION_STAGE_FOLDER.equals(action)) {
            NoteNotificationHelper.submitFolder(context, val);
        } else if (NoteNotificationHelper.ACTION_STAGE_CAT.equals(action)) {
            NoteNotificationHelper.submitCategory(context, val);
        } else if (NoteNotificationHelper.ACTION_STAGE_TAGS.equals(action)) {
            NoteNotificationHelper.submitTags(context, val);
        }
    }
}
