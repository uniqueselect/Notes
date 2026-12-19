package com.unique.select.notes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Fires scheduled exact-date/time reminders, reschedules pending alarms after reboot,
 * and restores the Quick Capture Notification Tile & Widgets on boot or app update
 * even before MainActivity is opened.
 */
public final class NoteReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String act = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(act)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(act)
                || "android.intent.action.QUICKBOOT_POWERON".equals(act)) {
            NoteNotificationHelper.rescheduleAllReminders(context);
            NoteNotificationHelper.refreshAllCaptureSurfaces(context);
            return;
        }
        if (NoteNotificationHelper.ACTION_FIRE_REMINDER.equals(act)) {
            String itemId = intent.getStringExtra(NoteNotificationHelper.EXTRA_REMINDER_ID);
            if (itemId != null && !itemId.isEmpty()) {
                NoteNotificationHelper.fireReminderNotification(context, itemId);
            }
        }
    }
}
