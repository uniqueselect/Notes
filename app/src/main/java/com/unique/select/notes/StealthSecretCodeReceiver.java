package com.unique.select.notes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** Handles dialer code (*#*#CODE#*#*) to open Notes cleanly when app drawer icon is hidden. */
public final class StealthSecretCodeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        Uri data = intent.getData();
        String host = data == null ? "" : data.getHost();
        if (NotesStealthManager.verifyDialerSecret(context, host)) {
            Intent open = new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra("dialer_unlocked", true);
            context.startActivity(open);
        }
    }
}
