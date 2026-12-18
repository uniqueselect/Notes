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
 * Handles the 4-stage progressive Notification Bar tile AND Home Screen Widget actions:
 * Stage 1: Title, Content, Type (Note/Article/File)
 * Stage 2: Subsection, Folder, Category
 * Stage 3: Tags, Set Target, Reset
 * Stage 4: Done (saves to app and returns to Stage 1)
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
                MainActivity.notifyLiveUpdate("window.syncFromNativeQueue&&window.syncFromNativeQueue()");
            }
            return;
        }

        if (NoteNotificationHelper.ACTION_STAGE_RESET.equals(action)) {
            NoteNotificationHelper.resetAllCaptureInputs(context);
            Toast.makeText(context, "Inputs cleared.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (NoteNotificationHelper.ACTION_STAGE_DONE.equals(action)) {
            String savedMsg = NoteNotificationHelper.commitAndResetToStart(context);
            if (savedMsg == null) {
                Toast.makeText(context, "Nothing saved; returned to start.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(context, savedMsg, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (NoteNotificationHelper.ACTION_CYCLE_TYPE.equals(action)) {
            String next = NoteNotificationHelper.cycleDraftKind(context);
            String lbl = "article".equals(next) ? "Article" : ("file".equals(next) ? "File" : "Note");
            Toast.makeText(context, "Type: " + lbl, Toast.LENGTH_SHORT).show();
            return;
        }

        if (NoteNotificationHelper.ACTION_TOGGLE_TARGET.equals(action)) {
            String msg = NoteNotificationHelper.togglePinOrClearTarget(context);
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT < 20) return;
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results == null) return;
        CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_INPUT);
        String val = cs == null ? "" : cs.toString();

        if (NoteNotificationHelper.ACTION_STAGE_TITLE.equals(action)) {
            NoteNotificationHelper.submitTitle(context, val, true);
        } else if (NoteNotificationHelper.ACTION_STAGE_CONTENT.equals(action)) {
            NoteNotificationHelper.submitContent(context, val, true, true);
        } else if (NoteNotificationHelper.ACTION_STAGE_TYPE.equals(action)) {
            NoteNotificationHelper.submitType(context, val, true);
        } else if (NoteNotificationHelper.ACTION_STAGE_SUB.equals(action)) {
            NoteNotificationHelper.submitSubsection(context, val, true);
        } else if (NoteNotificationHelper.ACTION_STAGE_FOLDER.equals(action)) {
            NoteNotificationHelper.submitFolder(context, val, true);
        } else if (NoteNotificationHelper.ACTION_STAGE_CAT.equals(action)) {
            NoteNotificationHelper.submitCategory(context, val, true);
        } else if (NoteNotificationHelper.ACTION_STAGE_TAGS.equals(action)) {
            NoteNotificationHelper.submitTags(context, val, true);
        } else if (NoteNotificationHelper.ACTION_STAGE_SET_TARGET.equals(action)) {
            String msg = NoteNotificationHelper.submitSetTarget(context, val, true);
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
        }
    }
}
