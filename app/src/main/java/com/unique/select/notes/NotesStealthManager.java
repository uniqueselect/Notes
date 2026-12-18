package com.unique.select.notes;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Base64;

import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Manages launcher icon presets, App Drawer Hide, Calculator Disguise mode,
 * custom icon shortcuts, and automatic Home Widget suppression when disguised.
 */
final class NotesStealthManager {
    private static final String PREFS = "usn_stealth_prefs";
    private static final String KEY_MODE = "icon_mode";       // default | calculator | vault | noir | hidden
    private static final String KEY_CALC_PIN_SALT = "calc_salt";
    private static final String KEY_CALC_PIN_HASH = "calc_hash";
    private static final String KEY_CALC_HINT = "calc_hint";
    private static final String KEY_CUSTOM_TITLE = "custom_title";

    static final String[] LAUNCHER_ALIASES = new String[]{
            "com.unique.select.notes.NotesAlias",
            "com.unique.select.notes.CalcAlias",
            "com.unique.select.notes.VaultAlias",
            "com.unique.select.notes.NoirAlias"
    };

    static final String[] WIDGET_PROVIDERS = new String[]{
            "com.unique.select.notes.NotesQuickWidgetProvider",
            "com.unique.select.notes.NotesFeedWidgetProvider",
            "com.unique.select.notes.NotesStickyWidgetProvider"
    };

    private NotesStealthManager() { }

    static String getMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, "default");
    }

    static boolean isCalculatorDisguised(Context ctx) {
        return "calculator".equals(getMode(ctx));
    }

    static boolean isWidgetsSuppressed(Context ctx) {
        String m = getMode(ctx);
        return "calculator".equals(m) || "hidden".equals(m);
    }

    static boolean hasCalcCode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_CALC_PIN_HASH);
    }

    static String getStateJson(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            return new JSONObject()
                    .put("mode", getMode(ctx))
                    .put("hasCalcCode", hasCalcCode(ctx))
                    .put("calcHint", p.getString(KEY_CALC_HINT, ""))
                    .put("customTitle", p.getString(KEY_CUSTOM_TITLE, "Notes"))
                    .put("widgetsSuppressed", isWidgetsSuppressed(ctx))
                    .put("packageName", ctx.getPackageName())
                    .put("canHideCompletelyBelowQ", Build.VERSION.SDK_INT < 29)
                    .toString();
        } catch (Exception e) {
            return "{\"mode\":\"default\",\"hasCalcCode\":false}";
        }
    }

    static void setCalcCode(Context ctx, String rawCode, String hint) throws Exception {
        String clean = rawCode == null ? "" : rawCode.trim();
        if (clean.length() < 3) throw new IllegalArgumentException("Calculator unlock code must be at least 3 characters.");
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] digest = sha256(clean, salt);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_CALC_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(KEY_CALC_PIN_HASH, Base64.encodeToString(digest, Base64.NO_WRAP))
                .putString(KEY_CALC_HINT, hint == null ? "" : hint.trim())
                .commit();
    }

    static boolean verifyCalcCode(Context ctx, String attempt) {
        if (attempt == null) return false;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String s = p.getString(KEY_CALC_PIN_SALT, null);
        String h = p.getString(KEY_CALC_PIN_HASH, null);
        if (s == null || h == null) return false;
        try {
            byte[] salt = Base64.decode(s, Base64.NO_WRAP);
            byte[] expected = Base64.decode(h, Base64.NO_WRAP);
            byte[] actual = sha256(attempt.trim(), salt);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }

    static boolean verifyDialerSecret(Context ctx, String host) {
        if (host == null) return false;
        if (verifyCalcCode(ctx, host)) return true;
        return !hasCalcCode(ctx) && "8824".equals(host.trim());
    }

    static void applyMode(Context ctx, String mode) {
        if (!"default".equals(mode) && !"calculator".equals(mode) && !"vault".equals(mode)
                && !"noir".equals(mode) && !"hidden".equals(mode)) {
            throw new IllegalArgumentException("Unsupported launcher mode: " + mode);
        }
        if ("calculator".equals(mode) && !hasCalcCode(ctx)) {
            throw new IllegalStateException("Set a Calculator unlock PIN/code first before enabling Calculator Disguise.");
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, mode).commit();

        String targetAlias = null;
        if ("default".equals(mode)) targetAlias = "com.unique.select.notes.NotesAlias";
        else if ("calculator".equals(mode)) targetAlias = "com.unique.select.notes.CalcAlias";
        else if ("vault".equals(mode)) targetAlias = "com.unique.select.notes.VaultAlias";
        else if ("noir".equals(mode)) targetAlias = "com.unique.select.notes.NoirAlias";

        PackageManager pm = ctx.getPackageManager();
        for (String cls : LAUNCHER_ALIASES) {
            int state = (cls.equals(targetAlias))
                    ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            try {
                pm.setComponentEnabledSetting(new ComponentName(ctx, cls), state, PackageManager.DONT_KILL_APP);
            } catch (Exception ignored) { }
        }

        boolean suppressWidgets = isWidgetsSuppressed(ctx);
        int wState = suppressWidgets
                ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                : PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        for (String wCls : WIDGET_PROVIDERS) {
            try {
                pm.setComponentEnabledSetting(new ComponentName(ctx, wCls), wState, PackageManager.DONT_KILL_APP);
            } catch (Exception ignored) { }
        }

        if (suppressWidgets) {
            NoteNotificationHelper.syncPinnedNotifications(ctx, "[]");
            NoteNotificationHelper.setQuickEnabled(ctx, false);
        } else {
            NotesWidgetStorage.updateAllWidgets(ctx);
        }
    }

    @SuppressWarnings("deprecation")
    static String pinCustomIconShortcut(Context ctx, String label, String imagePath) {
        try {
            String safeLabel = (label == null || label.trim().isEmpty()) ? "My Space" : label.trim();
            Bitmap bmp = null;
            if (imagePath != null && !imagePath.trim().isEmpty()) {
                try (InputStream in = WebAttachmentStorage.openPlainStream(ctx, imagePath)) {
                    Bitmap raw = BitmapFactory.decodeStream(in);
                    if (raw != null) {
                        bmp = Bitmap.createScaledBitmap(raw, 192, 192, true);
                        if (raw != bmp) raw.recycle();
                    }
                }
            }
            if (bmp == null) {
                bmp = BitmapFactory.decodeResource(ctx.getResources(), R.mipmap.ic_notes_launcher);
            }
            Intent launch = new Intent(ctx, MainActivity.class)
                    .setAction(Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (Build.VERSION.SDK_INT >= 26) {
                ShortcutManager sm = (ShortcutManager) ctx.getSystemService(Context.SHORTCUT_SERVICE);
                if (sm == null || !sm.isRequestPinShortcutSupported()) {
                    return "{\"ok\":false,\"error\":\"Launcher does not support pinned custom shortcuts.\"}";
                }
                ShortcutInfo info = new ShortcutInfo.Builder(ctx, "usn_custom_" + System.currentTimeMillis())
                        .setShortLabel(safeLabel)
                        .setLongLabel(safeLabel)
                        .setIcon(Icon.createWithBitmap(bmp))
                        .setIntent(launch)
                        .build();
                sm.requestPinShortcut(info, PendingIntent.getActivity(ctx, 7701, launch,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE).getIntentSender());
                return "{\"ok\":true}";
            } else {
                Intent add = new Intent("com.android.launcher.action.INSTALL_SHORTCUT");
                add.putExtra(Intent.EXTRA_SHORTCUT_INTENT, launch);
                add.putExtra(Intent.EXTRA_SHORTCUT_NAME, safeLabel);
                add.putExtra(Intent.EXTRA_SHORTCUT_ICON, bmp);
                ctx.sendBroadcast(add);
                return "{\"ok\":true}";
            }
        } catch (Exception e) {
            return "{\"ok\":false,\"error\":" + JSONObject.quote(e.getMessage() == null ? "Shortcut error" : e.getMessage()) + "}";
        }
    }

    private static byte[] sha256(String secret, byte[] salt) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(salt);
        md.update(secret.getBytes(StandardCharsets.UTF_8));
        return md.digest();
    }
}
