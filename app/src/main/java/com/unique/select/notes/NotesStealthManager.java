package com.unique.select.notes;

import android.app.Activity;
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
 * Manages Notes / KitKat Calculator Disguise / Hide Drawer Icon modes,
 * imported storage icon (for Recents, top bar & Home shortcut), custom task title,
 * strict per-mode Calculator authentication (PIN, Password, Biometric, Bio+PIN, Bio+Password),
 * PIN/Password reset, and automatic Home Widget & Notification suppression when disguised.
 */
final class NotesStealthManager {
    private static final String PREFS = "usn_stealth_prefs";
    private static final String KEY_MODE = "icon_mode";                // default | calculator | hidden
    private static final String KEY_CALC_AUTH_MODE = "calc_auth_mode"; // pin | password | biometric | bio_pin | bio_pass
    private static final String KEY_CALC_REQUIRE_BOTH = "calc_req_both";
    private static final String KEY_CALC_PIN_SALT = "calc_salt";
    private static final String KEY_CALC_PIN_HASH = "calc_hash";
    private static final String KEY_CALC_PASS_SALT = "calc_pass_salt";
    private static final String KEY_CALC_PASS_HASH = "calc_pass_hash";
    private static final String KEY_CALC_HINT = "calc_hint";
    private static final String KEY_CUSTOM_TITLE = "custom_title";
    private static final String KEY_CUSTOM_ICON_PATH = "custom_icon_path";

    static final String[] LAUNCHER_ALIASES = new String[]{
            "com.unique.select.notes.NotesAlias",
            "com.unique.select.notes.CalcAlias"
    };

    static final String[] WIDGET_PROVIDERS = new String[]{
            "com.unique.select.notes.NotesQuickWidgetProvider",
            "com.unique.select.notes.NotesFeedWidgetProvider",
            "com.unique.select.notes.NotesStickyWidgetProvider"
    };

    private NotesStealthManager() { }

    static String getMode(Context ctx) {
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, "default");
        if (!"default".equals(raw) && !"calculator".equals(raw) && !"hidden".equals(raw)) return "default";
        return raw;
    }

    static String getCalcAuthMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CALC_AUTH_MODE, "none");
    }

    static boolean isCalcRequireBoth(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CALC_REQUIRE_BOTH, false);
    }

    static String getCustomTitle(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CUSTOM_TITLE, "Notes");
    }

    static void setCustomTitle(Context ctx, String title) {
        String clean = title == null ? "" : title.trim();
        if (clean.isEmpty()) clean = "Notes";
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CUSTOM_TITLE, clean).commit();
    }

    static String getCustomIconPath(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CUSTOM_ICON_PATH, "");
    }

    static void setCustomIconPath(Context ctx, String path) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_CUSTOM_ICON_PATH, path == null ? "" : path.trim())
                .commit();
    }

    static boolean isCalculatorDisguised(Context ctx) {
        return "calculator".equals(getMode(ctx));
    }

    static boolean isWidgetsSuppressed(Context ctx) {
        String m = getMode(ctx);
        return "calculator".equals(m) || "hidden".equals(m);
    }

    static boolean hasCalcPin(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_CALC_PIN_HASH);
    }

    static boolean hasCalcPassword(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_CALC_PASS_HASH);
    }

    static boolean hasCalcCode(Context ctx) {
        String auth = getCalcAuthMode(ctx);
        if ("none".equals(auth)) return false;
        if ("biometric".equals(auth)) return true;
        if ("password".equals(auth) || "bio_pass".equals(auth)) return hasCalcPassword(ctx);
        return hasCalcPin(ctx);
    }

    static String getStateJson(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            return new JSONObject()
                    .put("mode", getMode(ctx))
                    .put("calcAuthMode", getCalcAuthMode(ctx))
                    .put("calcRequireBoth", isCalcRequireBoth(ctx))
                    .put("hasCalcCode", hasCalcCode(ctx))
                    .put("hasCalcPin", hasCalcPin(ctx))
                    .put("hasCalcPassword", hasCalcPassword(ctx))
                    .put("calcHint", p.getString(KEY_CALC_HINT, ""))
                    .put("customTitle", getCustomTitle(ctx))
                    .put("customIconPath", getCustomIconPath(ctx))
                    .put("widgetsSuppressed", isWidgetsSuppressed(ctx))
                    .put("packageName", ctx.getPackageName())
                    .put("canHideCompletelyBelowQ", Build.VERSION.SDK_INT < 29)
                    .toString();
        } catch (Exception e) {
            return "{\"mode\":\"default\",\"hasCalcCode\":false}";
        }
    }

    static void setCalcCode(Context ctx, String rawCode, String hint) throws Exception {
        setCalcAuthConfig(ctx, getCalcAuthMode(ctx), rawCode, "", hint, isCalcRequireBoth(ctx));
    }

    static void setCalcAuthConfig(Context ctx, String authMode, String rawPin, String rawPassword,
                                  String hint, boolean requireBoth) throws Exception {
        String cleanMode = (authMode == null || authMode.trim().isEmpty()) ? "none" : authMode.trim();
        if (!"none".equals(cleanMode) && !"pin".equals(cleanMode) && !"password".equals(cleanMode)
                && !"biometric".equals(cleanMode) && !"bio_pin".equals(cleanMode) && !"bio_pass".equals(cleanMode)) {
            throw new IllegalArgumentException("Unsupported disguise auth mode.");
        }
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit()
                .putString(KEY_CALC_AUTH_MODE, cleanMode)
                .putBoolean(KEY_CALC_REQUIRE_BOTH, requireBoth);
        if (hint != null) ed.putString(KEY_CALC_HINT, hint.trim());

        String cleanPin = rawPin == null ? "" : rawPin.trim();
        if (!cleanPin.isEmpty()) {
            if (cleanPin.length() < 3) throw new IllegalArgumentException("Calculator PIN must be at least 3 digits.");
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] digest = sha256(cleanPin, salt);
            ed.putString(KEY_CALC_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP));
            ed.putString(KEY_CALC_PIN_HASH, Base64.encodeToString(digest, Base64.NO_WRAP));
        }

        String cleanPass = rawPassword == null ? "" : rawPassword.trim();
        if (!cleanPass.isEmpty()) {
            if (cleanPass.length() < 4) throw new IllegalArgumentException("Calculator Password must be at least 4 characters.");
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] digest = sha256(cleanPass, salt);
            ed.putString(KEY_CALC_PASS_SALT, Base64.encodeToString(salt, Base64.NO_WRAP));
            ed.putString(KEY_CALC_PASS_HASH, Base64.encodeToString(digest, Base64.NO_WRAP));
        }

        boolean willHavePin = !cleanPin.isEmpty() || hasCalcPin(ctx);
        boolean willHavePass = !cleanPass.isEmpty() || hasCalcPassword(ctx);
        if (("pin".equals(cleanMode) || "bio_pin".equals(cleanMode)) && !willHavePin) {
            throw new IllegalArgumentException("Enter a numeric Calculator PIN before saving this mode.");
        }
        if (("password".equals(cleanMode) || "bio_pass".equals(cleanMode)) && !willHavePass) {
            throw new IllegalArgumentException("Enter a Calculator Password before saving this mode.");
        }
        ed.commit();
        // If set to none while currently disguised as calculator, automatically exit disguise so user isn't locked out
        if ("none".equals(cleanMode) && isCalculatorDisguised(ctx)) {
            applyMode(ctx, "default");
        }
    }

    static boolean resetCalcSecret(Context ctx, String type) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit();
        if ("pin".equals(type) || "both".equals(type)) {
            ed.remove(KEY_CALC_PIN_SALT).remove(KEY_CALC_PIN_HASH);
        }
        if ("password".equals(type) || "both".equals(type)) {
            ed.remove(KEY_CALC_PASS_SALT).remove(KEY_CALC_PASS_HASH);
        }
        ed.commit();

        // Prevent lockout: if Calculator Disguise loses its active unlock credential, revert to default Notes & auth=none
        String am = getCalcAuthMode(ctx);
        boolean orphanedPin = ("pin".equals(am) || "bio_pin".equals(am)) && !hasCalcPin(ctx);
        boolean orphanedPass = ("password".equals(am) || "bio_pass".equals(am)) && !hasCalcPassword(ctx);
        if (orphanedPin || orphanedPass) {
            p.edit().putString(KEY_CALC_AUTH_MODE, "none").putBoolean(KEY_CALC_REQUIRE_BOTH, false).commit();
            if (isCalculatorDisguised(ctx)) {
                applyMode(ctx, "default");
                return true; // reverted disguise
            }
        }
        return false;
    }

    static boolean verifyCalcCode(Context ctx, String attempt) {
        String auth = getCalcAuthMode(ctx);
        if ("password".equals(auth) || "bio_pass".equals(auth)) return verifyCalcAuth(ctx, "password", attempt);
        if ("pin".equals(auth) || "bio_pin".equals(auth)) return verifyCalcAuth(ctx, "pin", attempt);
        return false;
    }

    static boolean verifyCalcAuth(Context ctx, String type, String attempt) {
        if (attempt == null) return false;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean isPass = "password".equals(type);
        String s = p.getString(isPass ? KEY_CALC_PASS_SALT : KEY_CALC_PIN_SALT, null);
        String h = p.getString(isPass ? KEY_CALC_PASS_HASH : KEY_CALC_PIN_HASH, null);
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
        if (verifyCalcAuth(ctx, "pin", host) || verifyCalcAuth(ctx, "password", host)) return true;
        return !hasCalcPin(ctx) && !hasCalcPassword(ctx) && "8824".equals(host.trim());
    }

    static String aliasForMode(String mode) {
        if ("calculator".equals(mode)) return "com.unique.select.notes.CalcAlias";
        if ("default".equals(mode)) return "com.unique.select.notes.NotesAlias";
        return null;
    }

    static void applyMode(Context ctx, String mode) {
        if (!"default".equals(mode) && !"calculator".equals(mode) && !"hidden".equals(mode)) {
            throw new IllegalArgumentException("Unsupported launcher mode: " + mode);
        }
        if ("calculator".equals(mode)) {
            String am = getCalcAuthMode(ctx);
            if ("none".equals(am)) {
                throw new IllegalStateException("Select an Unlock Method (Biometric / PIN / Password) first.");
            }
            if ("pin".equals(am) && !hasCalcPin(ctx)) {
                throw new IllegalStateException("PIN Only selected — set a Calculator PIN first.");
            }
            if ("password".equals(am) && !hasCalcPassword(ctx)) {
                throw new IllegalStateException("Password Only selected — set a Calculator Password first.");
            }
            if ("bio_pin".equals(am) && !hasCalcPin(ctx)) {
                throw new IllegalStateException("Biometric + PIN selected — set a Calculator PIN first.");
            }
            if ("bio_pass".equals(am) && !hasCalcPassword(ctx)) {
                throw new IllegalStateException("Biometric + Password selected — set a Calculator Password first.");
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, mode).commit();

        String targetAlias = aliasForMode(mode);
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
            NoteNotificationHelper.setStealthSuppressed(ctx, true);
        } else {
            NoteNotificationHelper.setStealthSuppressed(ctx, false);
            NotesWidgetStorage.updateAllWidgets(ctx);
        }
    }

    static void relaunchForCurrentMode(Activity activity) {
        if (activity == null) return;
        String alias = aliasForMode(getMode(activity));
        if (alias == null) return;
        Intent next = new Intent(Intent.ACTION_MAIN);
        next.addCategory(Intent.CATEGORY_LAUNCHER);
        next.setComponent(new ComponentName(activity, alias));
        next.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        if (Build.VERSION.SDK_INT >= 21) {
            activity.finishAndRemoveTask();
        } else {
            activity.finish();
        }
        activity.startActivity(next);
    }

    @SuppressWarnings("deprecation")
    static String pinCustomIconShortcut(Context ctx, String label, String imagePath) {
        try {
            String safeLabel = (label == null || label.trim().isEmpty()) ? getCustomTitle(ctx) : label.trim();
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
