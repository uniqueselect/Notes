package com.unique.select.notes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * BroadcastReceiver companion to NoteCaptureService: routes Home Screen Widget clicks,
 * Pinned/Reminder actions, and delete-swipe reposts through the shared capture dispatcher
 * completely independently of MainActivity.
 */
public final class NoteActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        NoteNotificationHelper.handleCaptureIntent(context, intent);
    }
}
