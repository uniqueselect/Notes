package com.unique.select.notes;

import android.app.NotificationManager;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/** Handles inline RemoteInput actions (Title, + Note, + Article), Copy, Dismiss, and Unpin from notification bar. */
public final class NoteActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();

        if (NoteNotificationHelper.ACTION_REPOST_QUICK.equals(action)) {
            NoteNotificationHelper.showQuickCapture(context);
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

        if (Build.VERSION.SDK_INT < 20) return;
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results == null) return;

        SharedPreferences prefs = context.getSharedPreferences(NoteNotificationHelper.PREFS, Context.MODE_PRIVATE);
        if (NoteNotificationHelper.ACTION_QUICK_TITLE.equals(action)) {
            CharSequence cs = results.getCharSequence(NoteNotificationHelper.EXTRA_TITLE);
            String title = cs == null ? "" : cs.toString().trim();
            prefs.edit().putString(NoteNotificationHelper.KEY_DRAFT_TITLE, title).apply();
            NoteNotificationHelper.showQuickCapture(context);
            return;
        }

        if (NoteNotificationHelper.ACTION_QUICK_SAVE.equals(action)
                || NoteNotificationHelper.ACTION_QUICK_ARTICLE.equals(action)) {
            boolean isArticle = NoteNotificationHelper.ACTION_QUICK_ARTICLE.equals(action);
            CharSequence cs = results.getCharSequence(isArticle
                    ? NoteNotificationHelper.EXTRA_ARTICLE_BODY
                    : NoteNotificationHelper.EXTRA_BODY);
            String body = cs == null ? "" : cs.toString().trim();
            String title = prefs.getString(NoteNotificationHelper.KEY_DRAFT_TITLE, "").trim();
            if (title.isEmpty() && body.isEmpty()) {
                NoteNotificationHelper.showQuickCapture(context);
                return;
            }
            if (title.isEmpty()) {
                int nl = body.indexOf('\n');
                title = nl > 0 ? body.substring(0, Math.min(nl, 60)).trim() : (body.length() > 40 ? body.substring(0, 40).trim() : body);
            }
            NoteNotificationHelper.enqueueQuickNote(context, title, body, isArticle ? "article" : "note");
            NoteNotificationHelper.showQuickCapture(context);
            Toast.makeText(context, "Saved " + (isArticle ? "article: " : "note: ") + title, Toast.LENGTH_SHORT).show();
            MainActivity.notifyLiveUpdate("window.syncFromNativeQueue&&window.syncFromNativeQueue()");
        }
    }
}
