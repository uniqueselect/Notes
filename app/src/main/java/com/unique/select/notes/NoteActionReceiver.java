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
 * Handles inline Notification Session & Home Screen Resizable Session Widget actions:
 * - RemoteInput updates: Title, Content (merge/append), Folder / Subsection, Category / Tag / Type
 * - 1-tap controls: Cycle Type (Note/Article/File), Pin/Clear Target, New Session, Save Session
 * - Pinned & Reminder controls: Copy, Dismiss, Unpin, Repost
 */
public final class NoteActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) return;
        String action = intent.getAction();

        if (NoteNotificationHelper.ACTION_REPOST_QUICK.equals(action)) {
            NoteNotificationHelper.refreshAllSessionSurfaces(context);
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

        if (NoteNotificationHelper.ACTION_CYCLE_TYPE.equals(action)) {
            String next = NoteNotificationHelper.cycleSessionKind(context);
            String lbl = "article".equals(next) ? "Article" : ("file".equals(next) ? "File" : "Note");
            Toast.makeText(context, "Session Type: " + lbl, Toast.LENGTH_SHORT).show();
            return;
        }

        if (NoteNotificationHelper.ACTION_TOGGLE_TARGET.equals(action)) {
            String msg = NoteNotificationHelper.togglePinOrClearTarget(context);
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
            return;
        }

        if (NoteNotificationHelper.ACTION_NEW_SESSION.equals(action)) {
            int seq = NoteNotificationHelper.resetSession(context);
            Toast.makeText(context, "Started Session #" + seq, Toast.LENGTH_SHORT).show();
            return;
        }

        if (NoteNotificationHelper.ACTION_SAVE_SESSION.equals(action)) {
            String savedMsg = NoteNotificationHelper.commitSession(context);
            if (savedMsg == null) {
                Toast.makeText(context, "Enter Title or Content first in this session.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(context, savedMsg, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (Build.VERSION.SDK_INT < 20) return;
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results == null) return;

        if (NoteNotificationHelper.ACTION_QUICK_TITLE.equals(action)) {
            CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_TITLE);
            NoteNotificationHelper.setSessionTitle(context, cs == null ? "" : cs.toString());
            return;
        }

        if (NoteNotificationHelper.ACTION_SESSION_BODY.equals(action)) {
            CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_BODY);
            NoteNotificationHelper.setSessionBody(context, cs == null ? "" : cs.toString(), true);
            return;
        }

        if (NoteNotificationHelper.ACTION_SESSION_FOLDER_SUB.equals(action)) {
            CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_FOLDER_SUB);
            NoteNotificationHelper.setSessionFolderAndSub(context, cs == null ? "" : cs.toString());
            return;
        }

        if (NoteNotificationHelper.ACTION_SESSION_META.equals(action)) {
            CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_META);
            NoteNotificationHelper.setSessionMetaParsed(context, cs == null ? "" : cs.toString());
        }
    }
}
