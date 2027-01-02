package com.unique.select.notes;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Html;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** JavaScript-to-Android bridge for AES-256 Private Gate, per-section locks, notifications, PDF/MD & ZIP/7z export. */
public final class NotesBridge {
    private static final long MAX_ATTACHMENT_BYTES = WebAttachmentStorage.MAX_ATTACHMENT_BYTES;
    private static final long MAX_BACKUP_BYTES = Long.MAX_VALUE;
    private static final String SETTINGS_PREFS = "unique_select_settings";
    private static final String LOCK_PREFS = "unique_select_locks";
    private static final String DEFAULT_THEME_HEX = "#38BDF8";
    private static final String[] SCOPES = {
        "app", "whole", "std_whole", "notepad",
        "all", "articles", "drafts", "folders", "files", "pinned", "categories", "tags", "hidden", "archived", "trash", "filemanager",
        "std_all", "std_articles", "std_drafts", "std_folders", "std_files", "std_pinned", "std_categories", "std_tags", "std_hidden", "std_archived", "std_trash", "std_filemanager"
    };

    private final MainActivity activity;
    private final Object backupLock = new Object();
    private final Object exportLock = new Object();
    private final Object attachmentLock = new Object();

    private String backupToken;
    private String backupPayload;
    private String exportToken;
    private StringBuilder exportPayload;
    private String exportFormat;
    private String attachmentReadToken;
    private String attachmentReadPayload;
    private final ExecutorService soundExecutor = Executors.newSingleThreadExecutor();
    private final Map<String, Integer> soundPoolIds = new java.util.HashMap<>();
    private SoundPool uiSoundPool;
    private MediaPlayer activeUiPlayer;
    private AudioTrack activeUiTrack;

    NotesBridge(MainActivity activity) { this.activity = activity; }

    @JavascriptInterface
    public void chooseAttachment(final String kind) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.chooseAttachment(kind); }
        });
    }

    @JavascriptInterface
    public void chooseFolderTree() {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.chooseFolderTree(); }
        });
    }

    @JavascriptInterface
    public void chooseExternalFiles() {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.chooseExternalFiles(); }
        });
    }

    @JavascriptInterface
    public String createLocalFile(String name, String textContent, String mimeType) {
        try {
            String safeName = blank(name, "untitled.txt");
            String mime = blank(mimeType, guessMimeFromName(safeName));
            byte[] bytes = (textContent == null ? "" : textContent).getBytes(StandardCharsets.UTF_8);
            String path = WebAttachmentStorage.saveBytes(activity, bytes, "created-file");
            return new JSONObject().put("ok", true).put("kind", "file")
                    .put("path", path).put("name", safeName).put("mimeType", mime).toString();
        } catch (Exception error) {
            return errorJson(error);
        }
    }

    private static String guessMimeFromName(String name) {
        String lower = name == null ? "" : name.toLowerCase();
        if (lower.endsWith(".txt") || lower.endsWith(".log") || lower.endsWith(".md") || lower.endsWith(".csv")) return "text/plain";
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".xml")) return "application/xml";
        if (lower.endsWith(".js")) return "application/javascript";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".mp4") || lower.endsWith(".m4v")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        if (lower.endsWith(".3gp")) return "video/3gpp";
        if (lower.endsWith(".mov")) return "video/quicktime";
        if (lower.endsWith(".avi")) return "video/x-msvideo";
        if (lower.endsWith(".flv")) return "video/x-flv";
        if (lower.endsWith(".ts")) return "video/mp2t";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".wav")) return "audio/wav";
        if (lower.endsWith(".ogg") || lower.endsWith(".oga")) return "audio/ogg";
        if (lower.endsWith(".opus")) return "audio/opus";
        if (lower.endsWith(".flac")) return "audio/flac";
        if (lower.endsWith(".m4a") || lower.endsWith(".aac")) return "audio/mp4";
        if (lower.endsWith(".weba")) return "audio/webm";
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".zip")) return "application/zip";
        if (lower.endsWith(".7z")) return "application/x-7z-compressed";
        if (lower.endsWith(".tar")) return "application/x-tar";
        if (lower.endsWith(".gz") || lower.endsWith(".tgz")) return "application/gzip";
        return "application/octet-stream";
    }

    @JavascriptInterface
    public void chooseCameraImage(final String kind) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.chooseCameraImage(kind); }
        });
    }

    @JavascriptInterface
    public void chooseBackup(final String password) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.chooseBackup(password); }
        });
    }

    @JavascriptInterface
    public void saveAttachmentToDevice(final String path, final String name, final String mimeType) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.saveAttachmentToDevice(path, name, mimeType); }
        });
    }

    @JavascriptInterface
    public String getDeviceInfo() {
        try {
            return new JSONObject()
                    .put("sdk", Build.VERSION.SDK_INT)
                    .put("release", Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE)
                    .put("model", Build.MODEL == null ? "Android" : Build.MODEL)
                    .put("versionName", "3.0.30")
                    .toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    @JavascriptInterface
    public void copyText(final String text) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Notes", text == null ? "" : text));
                } catch (Exception ignored) { }
            }
        });
    }

    @JavascriptInterface
    public void openUrl(final String url) {
        if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.openExternalUrl(url); }
            });
        }
    }

    // ---- Notifications (Quick Capture + Multi-Pinned Sticky Bar) ----

    @JavascriptInterface
    public boolean isQuickNotificationEnabled() {
        return NoteNotificationHelper.isQuickEnabled(activity);
    }

    @JavascriptInterface
    public void requestNotificationPermission() {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.requestNotificationPermissionIfNeeded(); }
        });
    }

    @JavascriptInterface
    public void syncNotifications(final boolean quickEnabled, final String pinnedJson) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                NoteNotificationHelper.setQuickEnabled(activity, quickEnabled);
                NoteNotificationHelper.showQuickCapture(activity);
                NoteNotificationHelper.syncPinnedNotifications(activity, pinnedJson);
            }
        });
    }

    @JavascriptInterface
    public String drainPendingQuickNotes() {
        return NoteNotificationHelper.drainPendingQuickNotes(activity);
    }

    @JavascriptInterface
    public String getNotifTargetsJson() {
        return NoteNotificationHelper.getNotifTargets(activity).toString();
    }

    @JavascriptInterface
    public void setNotifTargetsJson(final String jsonStr) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { NoteNotificationHelper.setNotifTargetsJson(activity, jsonStr); }
        });
    }

    @JavascriptInterface
    public void clearNotifTargets() {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { NoteNotificationHelper.clearNotifTargets(activity); }
        });
    }

    @JavascriptInterface
    public String drainPendingNotifUnpins() {
        return NoteNotificationHelper.drainPendingNotifUnpins(activity);
    }

    // ---- AES-256 Private Space Gate & Legacy 2.6.5 Migration ----

    @JavascriptInterface
    public String openPrivateGate() {
        try {
            String gate = PrivateVaultStorage.openAccessGate(activity);
            return new JSONObject().put("ok", true).put("gate", gate).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String sealPrivateGate() {
        try {
            PrivateVaultStorage.sealAccessGate(activity, "{\"gate\":\"usn-private-266\",\"ts\":" + System.currentTimeMillis() + "}");
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String consumeLegacyPrivateVault() {
        try {
            if (!PrivateVaultStorage.hasLegacyVault(activity)) return "{\"ok\":true,\"hasData\":false}";
            String json = PrivateVaultStorage.loadLegacyVault(activity);
            PrivateVaultStorage.deleteLegacyVault(activity);
            return new JSONObject().put("ok", true).put("hasData", true).put("data", json).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    // ---- Wipe All Attachments on "Delete Everything" ----

    @JavascriptInterface
    public String wipeAllAppData() {
        try {
            File dir = WebAttachmentStorage.attachmentDirectory(activity);
            if (dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) for (File f : files) f.delete();
            }
            PrivateVaultStorage.deleteLegacyVault(activity);
            NoteNotificationHelper.syncPinnedNotifications(activity, "[]");
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    // ---- Theme & Appearance ----

    @JavascriptInterface
    public String getTheme() {
        return activity.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE).getString("theme", "DARK");
    }

    @JavascriptInterface
    public String setTheme(String theme) {
        if (!"DARK".equals(theme) && !"LIGHT".equals(theme) && !"GLASS".equals(theme) && !"FROST".equals(theme) && !"BW".equals(theme)) {
            return errorJson(new IllegalArgumentException("Unsupported theme."));
        }
        activity.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE).edit().putString("theme", theme).apply();
        final boolean light = "LIGHT".equals(theme);
        final int barColor = light ? Color.rgb(235, 244, 252)
                : ("BW".equals(theme) ? Color.BLACK
                : ("FROST".equals(theme) ? Color.rgb(8, 28, 54)
                : ("GLASS".equals(theme) ? Color.rgb(10, 12, 18) : Color.rgb(10, 17, 29))));
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.setSystemBars(barColor, light); }
        });
        return okJson();
    }

    @JavascriptInterface
    public void setFullscreen(final boolean enabled) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.setFullscreen(enabled); }
        });
    }

    @JavascriptInterface
    public String getThemeHex() {
        return activity.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE).getString("theme_hex", DEFAULT_THEME_HEX);
    }

    @JavascriptInterface
    public String setThemeHex(String hex) {
        if (hex == null || !hex.matches("^#[0-9a-fA-F]{6}$")) return errorJson(new IllegalArgumentException("Invalid HEX color."));
        activity.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE).edit().putString("theme_hex", hex.toUpperCase()).apply();
        return okJson();
    }

    // ---- App Lock & Per-Section PIN / Password / Biometric Security ----

    private static String modeKey(String scope) {
        return "app".equals(scope) ? "lock_method" : ("sec_" + scope + "_mode");
    }

    private static String saltKey(String scope, String type) {
        if ("app".equals(scope)) return ("pin".equals(type) ? "pin" : "pass") + "_salt";
        return "sec_" + scope + "_" + type + "_salt";
    }

    private static String hashKey(String scope, String type) {
        if ("app".equals(scope)) return ("pin".equals(type) ? "pin" : "pass") + "_hash";
        return "sec_" + scope + "_" + type + "_hash";
    }

    private static JSONObject buildScopeSecretMeta(SharedPreferences p, String scope) throws Exception {
        String mode = p.getString(modeKey(scope), "");
        boolean usesBio = "biometric".equals(mode) || mode.contains("bio");
        return new JSONObject()
                .put("hasPin", p.contains(hashKey(scope, "pin")))
                .put("hasPass", p.contains(hashKey(scope, "password")))
                .put("hasBio", usesBio)
                .put("mode", mode);
    }

    @JavascriptInterface
    public String getLockConfig() {
        try {
            SharedPreferences p = activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            JSONObject sections = new JSONObject();
            try { sections = new JSONObject(p.getString("section_locks", "{}")); } catch (Exception ignored) { }

            JSONObject secSecrets = new JSONObject();
            for (String sc : SCOPES) {
                secSecrets.put(sc, buildScopeSecretMeta(p, sc));
            }
            for (String k : p.getAll().keySet()) {
                if (!k.startsWith("sec_")) continue;
                String dynScope = null;
                if (k.endsWith("_pin_hash")) dynScope = k.substring(4, k.length() - 9);
                else if (k.endsWith("_password_hash")) dynScope = k.substring(4, k.length() - 14);
                else if (k.endsWith("_mode")) dynScope = k.substring(4, k.length() - 5);
                if (dynScope != null && !dynScope.isEmpty() && !secSecrets.has(dynScope)) {
                    secSecrets.put(dynScope, buildScopeSecretMeta(p, dynScope));
                }
            }

            return new JSONObject()
                    .put("appLock", p.getBoolean("app_lock", false))
                    .put("lockMethod", p.getString("lock_method", "biometric"))
                    .put("useBiometric", p.getBoolean("use_biometric", false))
                    .put("hasPin", p.contains(hashKey("app", "pin")))
                    .put("hasPassword", p.contains(hashKey("app", "password")))
                    .put("biometricAvailable", activity.isBiometricAvailable())
                    .put("sectionLocks", sections)
                    .put("sectionSecrets", secSecrets)
                    .toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String saveLockConfig(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            SharedPreferences.Editor ed = activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit();
            if (obj.has("appLock")) ed.putBoolean("app_lock", obj.optBoolean("appLock", false));
            if (obj.has("lockMethod")) ed.putString("lock_method", obj.optString("lockMethod", "pin"));
            if (obj.has("useBiometric")) ed.putBoolean("use_biometric", obj.optBoolean("useBiometric", false));
            if (obj.has("sectionLocks")) {
                JSONObject sec = obj.optJSONObject("sectionLocks");
                ed.putString("section_locks", sec == null ? "{}" : sec.toString());
            }
            ed.commit();
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String setSectionSecret(String scope, String type, String secret) {
        try {
            if (scope == null || scope.trim().isEmpty()) scope = "app";
            if (!"pin".equals(type) && !"password".equals(type)) throw new IllegalArgumentException("Unsupported secret type.");
            if (secret == null || secret.trim().length() < 4) throw new IllegalArgumentException("Enter at least 4 characters.");
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] digest = hashSecret(secret, salt);
            activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit()
                    .putString(saltKey(scope, type), Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(hashKey(scope, type), Base64.encodeToString(digest, Base64.NO_WRAP))
                    .commit();
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String setLockSecret(String type, String secret) {
        return setSectionSecret("app", type, secret);
    }

    static boolean verifySecretStatic(Context ctx, String scope, String type, String attempt) {
        try {
            if (attempt == null) return false;
            if (scope == null || scope.trim().isEmpty()) scope = "app";
            SharedPreferences p = ctx.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            String useScope = (p.contains(hashKey(scope, "pin")) || p.contains(hashKey(scope, "password"))) ? scope : "app";
            String s = p.getString(saltKey(useScope, type), null);
            String h = p.getString(hashKey(useScope, type), null);
            if (s == null || h == null) {
                String alt = "pin".equals(type) ? "password" : "pin";
                s = p.getString(saltKey(useScope, alt), null);
                h = p.getString(hashKey(useScope, alt), null);
            }
            if (s == null || h == null) return false;
            byte[] salt = Base64.decode(s, Base64.NO_WRAP);
            byte[] expected = Base64.decode(h, Base64.NO_WRAP);
            byte[] actual = hashSecret(attempt, salt);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }

    @JavascriptInterface
    public String verifySectionSecret(String scope, String type, String attempt) {
        try {
            return new JSONObject().put("ok", verifySecretStatic(activity, scope, type, attempt)).toString();
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    @JavascriptInterface
    public String verifyLockSecret(String type, String attempt) {
        return verifySectionSecret("app", type, attempt);
    }

    private static boolean isSupportedAuthMode(String mode) {
        return "biometric".equals(mode) || "pin".equals(mode) || "password".equals(mode)
                || "bio_pin".equals(mode) || "bio_pass".equals(mode)
                || "pin_pass".equals(mode) || "bio_pin_pass".equals(mode)
                || "inherit".equals(mode) || "none".equals(mode);
    }

    @JavascriptInterface
    public String setSectionAuthMode(String scope, String mode) {
        try {
            if (scope == null || scope.trim().isEmpty()) scope = "app";
            if (!isSupportedAuthMode(mode)) {
                throw new IllegalArgumentException("Unsupported auth mode.");
            }
            SharedPreferences.Editor ed = activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit();
            if ("inherit".equals(mode) && !"app".equals(scope)) ed.remove(modeKey(scope));
            else ed.putString(modeKey(scope), "inherit".equals(mode) ? "biometric" : mode);
            ed.commit();
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String resetSecurityToDefaults() {
        try {
            activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit().clear().commit();
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String clearSectionSecret(String scope, String type) {
        if (scope == null || scope.trim().isEmpty()) scope = "app";
        SharedPreferences p = activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit();
        if ("both".equals(type)) {
            ed.remove(saltKey(scope, "pin")).remove(hashKey(scope, "pin"));
            ed.remove(saltKey(scope, "password")).remove(hashKey(scope, "password"));
            if (!"app".equals(scope)) ed.remove(modeKey(scope));
        } else if ("biometric".equals(type)) {
            if (!"app".equals(scope)) ed.remove(modeKey(scope));
        } else {
            ed.remove(saltKey(scope, type)).remove(hashKey(scope, type));
            if (!"app".equals(scope) && type.equals(p.getString(modeKey(scope), ""))) {
                ed.remove(modeKey(scope));
            }
        }
        ed.commit();
        return okJson();
    }

    @JavascriptInterface
    public void requestBiometric(final String title, final String subtitle, final boolean hasInAppFallback) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.authenticateBiometric(title, subtitle, hasInAppFallback); }
        });
    }

    private static byte[] hashSecret(String secret, byte[] salt) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] input = secret.getBytes(StandardCharsets.UTF_8);
        md.update(salt);
        byte[] hash = md.digest(input);
        for (int i = 0; i < 4096; i++) {
            md.reset();
            md.update(salt);
            hash = md.digest(hash);
        }
        return hash;
    }

    // ---- Note Document Export (.pdf / .md with embedded images) ----

    private String finishExportOutput(List<File> files, String mimeType, String actionMode) throws Exception {
        if ("save".equals(actionMode) && files.size() == 1) {
            final File file = files.get(0);
            final String mime = blank(mimeType, "application/octet-stream");
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.saveExportToDevice(file, mime); }
            });
            return new JSONObject().put("ok", true).put("actionMode", "save")
                    .put("count", files.size()).put("name", file.getName()).toString();
        }
        if ("save_here".equals(actionMode)) {
            JSONArray savedArr = new JSONArray();
            for (File f : files) {
                byte[] bytes = readFileBytesLimited(f);
                String attPath = WebAttachmentStorage.saveBytes(activity, bytes, "exported-file");
                String fMime = files.size() == 1 ? blank(mimeType, guessMimeFromName(f.getName())) : guessMimeFromName(f.getName());
                savedArr.put(new JSONObject().put("path", attPath).put("name", f.getName())
                        .put("mimeType", fMime).put("size", bytes.length));
            }
            return new JSONObject().put("ok", true).put("actionMode", "save_here")
                    .put("count", files.size()).put("name", files.get(0).getName())
                    .put("savedFiles", savedArr).toString();
        }
        shareFiles(files, mimeType);
        return new JSONObject().put("ok", true).put("actionMode", "share")
                .put("count", files.size()).put("name", files.get(0).getName()).toString();
    }

    private static byte[] readFileBytesLimited(File f) throws Exception {
        try (FileInputStream fis = new FileInputStream(f); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = fis.read(buf)) >= 0) if (n > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    @JavascriptInterface
    public void exportTextFile(final String text, final String fileName, final String actionMode) {
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String safe = (fileName == null || fileName.trim().isEmpty()) ? "notes-list" : fileName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").trim();
                    if (!safe.toLowerCase().endsWith(".txt")) safe += ".txt";
                    File exportDir = new File(activity.getCacheDir(), "exports");
                    exportDir.mkdirs();
                    final File out = new File(exportDir, safe);
                    try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
                        w.write(text == null ? "" : text);
                    }
                    String resultJson = finishExportOutput(Collections.singletonList(out), "text/plain", actionMode);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(resultJson) + ")");
                } catch (Exception error) {
                    String errJson = errorJson(error);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(errJson) + ")");
                }
            }
        });
    }

    @JavascriptInterface
    public void exportNoteDocument(final String noteJson, final String format, final String fileName, final String actionMode) {
        final String taskId = "doc_" + System.currentTimeMillis();
        final String fmtUpper = (format == null ? "PDF" : format.toUpperCase());
        final String safeName = (fileName == null || fileName.trim().isEmpty()) ? ("note." + fmtUpper.toLowerCase()) : fileName.trim();
        final String opLabel = "Exporting " + fmtUpper;
        final long startMs = System.currentTimeMillis();
        emitTransferProgress(taskId, opLabel, safeName, 0, 1, 0L);
        updateTransferNotification(opLabel, safeName, 0, 1, 0L);
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject note = new JSONObject(noteJson);
                    File exportDir = new File(activity.getCacheDir(), "exports");
                    final File out = NoteDocumentExporter.exportNote(activity, note, format, fileName, exportDir);
                    final String fmtLower = format == null ? "pdf" : format.toLowerCase();
                    final String mime = "md".equals(fmtLower) ? "text/markdown"
                            : ("html".equals(fmtLower) ? "text/html"
                            : ("zip".equals(fmtLower) ? "application/zip" : "application/pdf"));
                    String resultJson = finishExportOutput(Collections.singletonList(out), mime, actionMode);
                    long elapsed = Math.max(1L, System.currentTimeMillis() - startMs);
                    emitTransferDone(taskId, true, "Export " + fmtUpper, safeName, elapsed, "", null);
                    finishTransferNotification(true, "Export " + fmtUpper, safeName, elapsed, "");
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(resultJson) + ")");
                } catch (Exception error) {
                    long elapsed = Math.max(1L, System.currentTimeMillis() - startMs);
                    String errMsg = error.getMessage() != null ? error.getMessage() : "Export failed";
                    emitTransferDone(taskId, false, "Export " + fmtUpper, safeName, elapsed, errMsg, null);
                    finishTransferNotification(false, "Export " + fmtUpper, safeName, elapsed, errMsg);
                    String errJson = errorJson(error);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(errJson) + ")");
                }
            }
        });
    }

    @JavascriptInterface
    public String applySettingsLocks(String locksJson) {
        try {
            JSONObject obj = new JSONObject(locksJson == null ? "{}" : locksJson);
            SharedPreferences p = activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = p.edit();
            boolean hasAppSecret = p.getString("pin_hash", null) != null || p.getString("pass_hash", null) != null;
            if (obj.has("lockMethod")) ed.putString("lock_method", obj.optString("lockMethod", "pin"));
            if (obj.has("useBiometric")) ed.putBoolean("use_biometric", obj.optBoolean("useBiometric", false));
            if (obj.has("appLock") && (hasAppSecret || obj.optBoolean("useBiometric", false))) {
                ed.putBoolean("app_lock", obj.optBoolean("appLock", false));
            }
            JSONObject secLocks = obj.optJSONObject("sectionLocks");
            if (secLocks != null) ed.putString("section_locks", secLocks.toString());
            ed.commit();
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public void exportRawFile(final String content, final String fileName, final String mimeType, final String actionMode) {
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String safe = (fileName == null || fileName.trim().isEmpty()) ? "notes-settings.json" : fileName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").trim();
                    File exportDir = new File(activity.getCacheDir(), "exports");
                    exportDir.mkdirs();
                    final File out = new File(exportDir, safe);
                    try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
                        w.write(content == null ? "" : content);
                    }
                    final String mime = blank(mimeType, "application/json");
                    String resultJson = finishExportOutput(Collections.singletonList(out), mime, actionMode);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(resultJson) + ")");
                } catch (Exception error) {
                    String errJson = errorJson(error);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(errJson) + ")");
                }
            }
        });
    }

    private void emitTransferProgress(String taskId, String opLabel, String itemLabel, int done, int total, long elapsedMs) {
        NoteNotificationHelper.showTransferProgress(activity, opLabel, itemLabel, done, total, elapsedMs);
        try {
            String js = new JSONObject()
                    .put("id", blank(taskId, "native"))
                    .put("opLabel", blank(opLabel, "Working"))
                    .put("itemLabel", blank(itemLabel, ""))
                    .put("done", done)
                    .put("total", total)
                    .put("elapsedMs", elapsedMs).toString();
            activity.evalJs("window.onNativeTransferProgress&&window.onNativeTransferProgress(" + JSONObject.quote(js) + ")");
        } catch (Exception ignored) { }
    }

    private void emitTransferDone(String taskId, boolean ok, String opLabel, String summary, long elapsedMs, String errorMsg, JSONObject extra) {
        NoteNotificationHelper.showTransferResult(activity, ok, opLabel, summary, elapsedMs, errorMsg);
        try {
            JSONObject obj = extra != null ? extra : new JSONObject();
            obj.put("id", blank(taskId, "native"))
                    .put("ok", ok)
                    .put("opLabel", blank(opLabel, "Task"))
                    .put("summary", blank(summary, ""))
                    .put("elapsedMs", elapsedMs)
                    .put("error", blank(errorMsg, ""));
            activity.evalJs("window.onNativeTransferDone&&window.onNativeTransferDone(" + JSONObject.quote(obj.toString()) + ")");
        } catch (Exception ignored) { }
    }

    @JavascriptInterface
    public void updateTransferNotification(final String opLabel, final String itemLabel, final int done, final int total, final long elapsedMs) {
        NoteNotificationHelper.showTransferProgress(activity, opLabel, itemLabel, done, total, elapsedMs);
    }

    @JavascriptInterface
    public void finishTransferNotification(final boolean ok, final String opLabel, final String summary, final long elapsedMs, final String errorMsg) {
        NoteNotificationHelper.showTransferResult(activity, ok, opLabel, summary, elapsedMs, errorMsg);
    }

    @JavascriptInterface
    public void exportArchive(final String payloadJson, final String optionsJson, final String actionMode) {
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                long t0 = System.currentTimeMillis();
                String taskId = "arc_" + t0;
                String arcName = "Archive";
                try {
                    JSONObject payload = new JSONObject(payloadJson);
                    JSONObject optsObj = new JSONObject(optionsJson);
                    ArchiveExporter.ExportOptions opts = ArchiveExporter.parseOptions(optsObj);
                    arcName = blank(optsObj.optString("fileName"), "Archive");
                    int totalEst = Math.max(1,
                            (payload.optJSONArray("notes") != null ? payload.optJSONArray("notes").length() : 0)
                          + (payload.optJSONArray("folders") != null ? payload.optJSONArray("folders").length() : 0)
                          + (payload.optJSONArray("files") != null ? payload.optJSONArray("files").length() : 0));
                    emitTransferProgress(taskId, "Archiving", arcName, 0, totalEst, 0L);
                    File exportDir = new File(activity.getCacheDir(), "exports");
                    ArchiveExporter.ExportResult res = ArchiveExporter.exportPayload(activity, payload, opts, exportDir);
                    String resultJson = finishExportOutput(res.files, res.mimeType, actionMode);
                    long elapsed = Math.max(1L, System.currentTimeMillis() - t0);
                    String doneSummary = res.files.get(0).getName() + " (" + res.files.size() + " file" + (res.files.size() == 1 ? "" : "s") + ")";
                    emitTransferDone(taskId, true, "Archiving", doneSummary, elapsed, "", null);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(resultJson) + ")");
                } catch (Exception error) {
                    long elapsed = Math.max(1L, System.currentTimeMillis() - t0);
                    String err = error.getMessage() == null ? "Archive build failed." : error.getMessage();
                    emitTransferDone(taskId, false, "Archiving", "", elapsed, err, null);
                    String errJson = errorJson(error);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(errJson) + ")");
                }
            }
        });
    }

    private void shareFiles(final java.util.List<File> files, final String mimeType) throws Exception {
        if (files.size() == 1) {
            final File single = files.get(0);
            final Uri uri = NativeFileProvider.expose(activity, single);
            final Intent send = new Intent(Intent.ACTION_SEND)
                    .setType(blank(mimeType, "application/octet-stream"))
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, single.getName())
                    .putExtra(Intent.EXTRA_TITLE, single.getName())
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri(single.getName(), uri));
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(send, "Share " + single.getName())); }
            });
            return;
        }
        final ArrayList<Uri> uris = new ArrayList<>();
        for (File f : files) uris.add(NativeFileProvider.expose(activity, f));
        final Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("application/octet-stream")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.startActivity(Intent.createChooser(send, "Export Split Volumes")); }
        });
    }

    // ---- Backup, Sharing & Attachment I/O ----

    @JavascriptInterface
    public String shareNote(final String title, String html) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("title", title == null ? "" : title);
            obj.put("html", html == null ? "" : html);
            return shareNoteRich(obj.toString());
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String shareNoteRich(String payloadJson) {
        try {
            JSONObject payload = new JSONObject(payloadJson == null ? "{}" : payloadJson);
            final String title = payload.optString("title", "").trim();
            final String desc = payload.optString("description", "").trim();
            String plain = payload.optString("contentText", "").trim();
            String html = payload.optString("html", "");
            if (plain.isEmpty() && !html.isEmpty()) {
                plain = Html.fromHtml(html).toString().trim();
            }

            StringBuilder body = new StringBuilder();
            if (!title.isEmpty()) body.append(title);
            if (!desc.isEmpty()) {
                if (body.length() > 0) body.append("\n");
                body.append(desc);
            }
            if (!plain.isEmpty()) {
                if (body.length() > 0) body.append("\n\n");
                body.append(plain);
            }
            final String fullText = body.length() > 0 ? body.toString() : "Notes";
            final String subj = title.isEmpty() ? "Notes" : title;

            JSONArray imgArr = payload.optJSONArray("images");
            final ArrayList<Uri> imageUris = new ArrayList<>();
            if (imgArr != null) {
                for (int i = 0; i < imgArr.length(); i++) {
                    String path = imgArr.optString(i, "");
                    if (path.isEmpty()) continue;
                    try {
                        File clear = WebAttachmentStorage.exposePlainCopy(activity, safeAttachmentPath(path), "share-" + (i + 1));
                        imageUris.add(NativeFileProvider.expose(activity, clear));
                    } catch (Exception ignored) { }
                }
            }

            // Copy full text & primary image URI to Clipboard so Android Clipboard supports text + image too
            try {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    if (!imageUris.isEmpty()) {
                        ClipData clip = ClipData.newUri(activity.getContentResolver(), subj, imageUris.get(0));
                        clip.addItem(new ClipData.Item(fullText, html == null ? fullText : html, null, null));
                        cm.setPrimaryClip(clip);
                    } else {
                        cm.setPrimaryClip(ClipData.newHtmlText(subj, fullText, html == null ? fullText : html));
                    }
                }
            } catch (Exception ignored) { }

            final Intent send;
            if (imageUris.size() == 1) {
                send = new Intent(Intent.ACTION_SEND)
                        .setType("image/*")
                        .putExtra(Intent.EXTRA_SUBJECT, subj)
                        .putExtra(Intent.EXTRA_TEXT, fullText)
                        .putExtra(Intent.EXTRA_STREAM, imageUris.get(0))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(ClipData.newUri(activity.getContentResolver(), subj, imageUris.get(0)));
            } else if (imageUris.size() > 1) {
                send = new Intent(Intent.ACTION_SEND_MULTIPLE)
                        .setType("image/*")
                        .putExtra(Intent.EXTRA_SUBJECT, subj)
                        .putExtra(Intent.EXTRA_TEXT, fullText)
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, imageUris)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ClipData cd = ClipData.newUri(activity.getContentResolver(), subj, imageUris.get(0));
                for (int i = 1; i < imageUris.size(); i++) cd.addItem(new ClipData.Item(imageUris.get(i)));
                send.setClipData(cd);
            } else {
                send = new Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, subj)
                        .putExtra(Intent.EXTRA_TEXT, fullText);
            }

            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(send, "Share note")); }
            });
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String openAttachment(String path, String mimeType) {
        return openAttachmentNamed(path, mimeType, null);
    }

    @JavascriptInterface
    public String openAttachmentNamed(String path, String mimeType, String exactName) {
        try {
            if (path != null && path.startsWith("content://")) {
                Uri contentUri = Uri.parse(path);
                String finalMime = blank(mimeType, blank(activity.getContentResolver().getType(contentUri), guessMimeFromName(blank(exactName, "file"))));
                final Intent view = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(contentUri, finalMime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (exactName != null && !exactName.trim().isEmpty()) {
                    try { view.putExtra(Intent.EXTRA_TITLE, exactName); } catch (Exception ignored) { }
                }
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { activity.startActivity(Intent.createChooser(view, "Open file")); } catch (Exception ignored) { }
                    }
                });
                return okJson();
            }
            if (path != null && path.startsWith("/storage/")) {
                return openDeviceFileExternal(path, mimeType);
            }
            String safePath = safeAttachmentPath(path);
            NativeFileProvider.syncAllWritableChanges(activity);
            String resolvedName = blank(exactName, new File(safePath).getName());
            File clear = WebAttachmentStorage.exposePlainNamedCopy(activity, safePath, resolvedName);
            Uri uri = NativeFileProvider.exposeWritableWithSync(activity, clear, safePath);
            String finalMime = blank(mimeType, guessMimeFromName(resolvedName));
            final Intent view = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, finalMime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try { view.putExtra(Intent.EXTRA_TITLE, resolvedName); } catch (Exception ignored) { }
            if (Build.VERSION.SDK_INT >= 16) {
                view.setClipData(ClipData.newUri(activity.getContentResolver(), resolvedName, uri));
            }
            activity.runOnUiThread(new Runnable() {
                @Override public void run() {
                    try { activity.startActivity(Intent.createChooser(view, "Open file")); } catch (Exception ignored) { }
                }
            });
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String readAttachmentText(String path) {
        try {
            if (path != null && path.startsWith("content://")) {
                return readTextPreviewFromUri(Uri.parse(path));
            }
            String safePath = safeAttachmentPath(path);
            NativeFileProvider.syncAllWritableChanges(activity);
            File sf = new File(safePath);
            if (sf.length() > 512 * 1024) {
                try (InputStream in = WebAttachmentStorage.openPlainStream(activity, safePath)) {
                    return readTextPreviewFromStream(in, sf.length());
                }
            }
            byte[] raw = WebAttachmentStorage.readPlainBytes(activity, safePath);
            String text = new String(raw, StandardCharsets.UTF_8);
            return new JSONObject().put("ok", true).put("text", text).put("size", raw.length).put("truncated", false).toString();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String writeAttachmentText(String path, String text) {
        try {
            String safePath = safeAttachmentPath(path);
            byte[] bytes = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
            WebAttachmentStorage.overwriteBytes(activity, safePath, bytes);
            NativeFileProvider.updateTrackedCacheForAttachment(safePath, bytes);
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String shareAttachment(String path, String mimeType, String name) {
        try {
            if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("Empty file path.");
            String cleanMime = blank(mimeType, guessMimeFromName(blank(name, path)));
            if (path.startsWith("content://")) {
                Uri uri = Uri.parse(path);
                String lbl = blank(name, "file");
                final Intent send = new Intent(Intent.ACTION_SEND)
                        .setType(cleanMime)
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .putExtra(Intent.EXTRA_SUBJECT, lbl)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (Build.VERSION.SDK_INT >= 16) {
                    send.setClipData(ClipData.newUri(activity.getContentResolver(), lbl, uri));
                }
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() { activity.startActivity(Intent.createChooser(send, "Share file")); }
                });
                return okJson();
            }
            String normPath = path.startsWith("file://") ? Uri.parse(path).getPath() : path;
            File devFile = resolveReadableDeviceFile(normPath);
            if (devFile != null && devFile.isFile()) {
                return shareDeviceFile(devFile.getAbsolutePath(), cleanMime);
            }
            File clear = WebAttachmentStorage.exposePlainCopy(activity, safeAttachmentPath(normPath), blank(name, "attachment"));
            Uri uri = NativeFileProvider.expose(activity, clear);
            final Intent send = new Intent(Intent.ACTION_SEND)
                    .setType(cleanMime)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, clear.getName())
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= 16) {
                send.setClipData(ClipData.newUri(activity.getContentResolver(), clear.getName(), uri));
            }
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(send, "Share file")); }
            });
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String savePastedImage(String dataUrlOrBase64, String mimeType, String name) {
        try {
            String raw = dataUrlOrBase64 == null ? "" : dataUrlOrBase64.trim();
            String detectedMime = blank(mimeType, "image/png");
            int comma = raw.indexOf(',');
            if (raw.startsWith("data:") && comma > 0) {
                String head = raw.substring(5, comma);
                int semi = head.indexOf(';');
                if (semi > 0) detectedMime = head.substring(0, semi);
                raw = raw.substring(comma + 1);
            }
            byte[] bytes = Base64.decode(raw, Base64.DEFAULT);
            if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("Empty image data.");
            String path = WebAttachmentStorage.saveBytes(activity, bytes, "pasted-img");
            String ext = detectedMime.toLowerCase().contains("gif") ? ".gif"
                    : (detectedMime.toLowerCase().contains("jpeg") || detectedMime.toLowerCase().contains("jpg") ? ".jpg"
                    : (detectedMime.toLowerCase().contains("webp") ? ".webp" : ".png"));
            return new JSONObject().put("ok", true).put("kind", "image")
                    .put("path", path)
                    .put("name", blank(name, "pasted" + ext))
                    .put("mimeType", detectedMime).toString();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String readClipboardRich() {
        try {
            final ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return new JSONObject().put("ok", true).put("hasData", false).toString();
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return new JSONObject().put("ok", true).put("hasData", false).toString();
            StringBuilder textOut = new StringBuilder();
            String htmlOut = "";
            JSONArray imagesOut = new JSONArray();
            for (int i = 0; i < clip.getItemCount(); i++) {
                ClipData.Item item = clip.getItemAt(i);
                Uri uri = item.getUri();
                if (uri != null) {
                    try {
                        String uMime = activity.getContentResolver().getType(uri);
                        if (uMime != null && uMime.toLowerCase().startsWith("image/")) {
                            imagesOut.put(savePickedAttachment("image", uri));
                        }
                    } catch (Exception ignored) { }
                }
                if (htmlOut.isEmpty() && Build.VERSION.SDK_INT >= 16 && item.getHtmlText() != null) {
                    htmlOut = item.getHtmlText();
                }
                CharSequence cs = item.getText();
                if (cs == null) cs = item.coerceToText(activity);
                if (cs != null && cs.length() > 0) {
                    if (textOut.length() > 0) textOut.append('\n');
                    textOut.append(cs);
                }
            }
            return new JSONObject().put("ok", true).put("hasData", true)
                    .put("text", textOut.toString())
                    .put("html", htmlOut)
                    .put("images", imagesOut).toString();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String attachmentUrl(String path, String mimeType) {
        if (path != null && path.startsWith("content://")) {
            return "https://appassets.androidplatform.net/content-uri?uri=" + Uri.encode(path) + "&mime=" + Uri.encode(mimeType == null ? "" : mimeType);
        }
        try {
            safeAttachmentPath(path);
            return "https://appassets.androidplatform.net/local-attachment?path=" + Uri.encode(path) + "&mime=" + Uri.encode(mimeType == null ? "" : mimeType);
        } catch (Exception ignored) {
            return "https://appassets.androidplatform.net/device-file?path=" + Uri.encode(path == null ? "" : path) + "&mime=" + Uri.encode(mimeType == null ? "" : mimeType);
        }
    }

    @JavascriptInterface
    public String beginAttachmentRead(String path) {
        try {
            byte[] bytes = WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(path));
            if (bytes.length > MAX_ATTACHMENT_BYTES) throw new IllegalArgumentException("The attachment is too large.");
            synchronized (attachmentLock) {
                attachmentReadToken = UUID.randomUUID().toString();
                attachmentReadPayload = Base64.encodeToString(bytes, Base64.NO_WRAP);
                return new JSONObject().put("ok", true).put("token", attachmentReadToken).put("length", attachmentReadPayload.length()).toString();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String getAttachmentReadChunk(String token, int offset, int length) {
        synchronized (attachmentLock) {
            if (attachmentReadPayload == null || attachmentReadToken == null || !attachmentReadToken.equals(token)
                    || offset < 0 || length < 1 || offset >= attachmentReadPayload.length()) return "";
            int end = Math.min(attachmentReadPayload.length(), offset + Math.min(length, 48 * 1024));
            return attachmentReadPayload.substring(offset, end);
        }
    }

    @JavascriptInterface
    public void clearAttachmentRead(String token) {
        synchronized (attachmentLock) {
            if (attachmentReadToken != null && attachmentReadToken.equals(token)) { attachmentReadToken = null; attachmentReadPayload = null; }
        }
    }

    @JavascriptInterface
    public String getBackupChunk(String token, int offset, int length) {
        synchronized (backupLock) {
            if (backupPayload == null || !backupToken.equals(token) || offset < 0 || length < 1 || offset >= backupPayload.length()) return "";
            int end = Math.min(backupPayload.length(), offset + Math.min(length, 48 * 1024));
            return backupPayload.substring(offset, end);
        }
    }

    @JavascriptInterface
    public void clearBackupPayload(String token) {
        synchronized (backupLock) {
            if (backupToken != null && backupToken.equals(token)) { backupToken = null; backupPayload = null; }
        }
    }

    String tryResolveLocalFilePathPublic(Uri uri) {
        return tryResolveLocalFilePath(uri);
    }

    private String queryMediaStoreDataPath(Uri tableUri, String selection, String[] args) {
        if (tableUri == null) return null;
        try (Cursor c = activity.getContentResolver().query(tableUri, new String[]{"_data"}, selection, args, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                String p = c.getString(0);
                if (p != null && !p.trim().isEmpty()) {
                    File f = new File(p.trim());
                    if (f.isFile() && f.canRead()) return f.getCanonicalPath();
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private String tryResolveLocalFilePath(Uri uri) {
        if (uri == null) return null;
        try {
            if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
                File f = new File(uri.getPath());
                if (f.isFile() && f.canRead()) return f.getCanonicalPath();
            }
            String auth = uri.getAuthority();
            if (Build.VERSION.SDK_INT >= 19 && "com.android.externalstorage.documents".equals(auth)) {
                String docId = DocumentsContract.getDocumentId(uri);
                int colon = docId.indexOf(':');
                if (colon > 0) {
                    String vol = docId.substring(0, colon);
                    String rel = docId.substring(colon + 1);
                    File cand = "primary".equalsIgnoreCase(vol)
                            ? new File(Environment.getExternalStorageDirectory(), rel)
                            : new File("/storage/" + vol, rel);
                    if (cand.isFile() && cand.canRead()) return cand.getCanonicalPath();
                }
            }
            if (Build.VERSION.SDK_INT >= 19 && "com.android.providers.downloads.documents".equals(auth)) {
                String docId = DocumentsContract.getDocumentId(uri);
                if (docId != null && docId.startsWith("raw:")) {
                    File rf = new File(docId.substring(4));
                    if (rf.isFile() && rf.canRead()) return rf.getCanonicalPath();
                }
                if (docId != null && docId.startsWith("msf:")) docId = docId.substring(4);
                try {
                    long numId = Long.parseLong(docId);
                    String p = queryMediaStoreDataPath(Uri.parse("content://downloads/public_downloads"), "_id=?", new String[]{String.valueOf(numId)});
                    if (p != null) return p;
                    p = queryMediaStoreDataPath(Uri.parse("content://downloads/my_downloads"), "_id=?", new String[]{String.valueOf(numId)});
                    if (p != null) return p;
                } catch (NumberFormatException ignored) { }
            }
            if (Build.VERSION.SDK_INT >= 19 && "com.android.providers.media.documents".equals(auth)) {
                String docId = DocumentsContract.getDocumentId(uri);
                int colon = docId == null ? -1 : docId.indexOf(':');
                if (colon > 0) {
                    String type = docId.substring(0, colon);
                    String id = docId.substring(colon + 1);
                    Uri tbl = "image".equals(type) ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            : ("video".equals(type) ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            : ("audio".equals(type) ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            : MediaStore.Files.getContentUri("external")));
                    String p = queryMediaStoreDataPath(tbl, "_id=?", new String[]{id});
                    if (p != null) return p;
                }
            }
            if ("media".equals(auth)) {
                String p = queryMediaStoreDataPath(uri, null, null);
                if (p != null) return p;
            }
        } catch (Exception ignored) { }
        return null;
    }

    private String readTextPreviewFromStream(InputStream in, long totalSize) throws Exception {
        final int MAX_PREVIEW = 262144;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int remaining = MAX_PREVIEW, n;
        boolean truncated = false;
        while ((n = in.read(buf, 0, Math.min(buf.length, remaining))) > 0) {
            baos.write(buf, 0, n);
            remaining -= n;
            if (remaining <= 0) {
                if (in.read() >= 0) truncated = true;
                break;
            }
        }
        String text = new String(baos.toByteArray(), StandardCharsets.UTF_8);
        return new JSONObject().put("ok", true).put("text", text)
                .put("truncated", truncated || (totalSize > MAX_PREVIEW))
                .put("totalBytes", totalSize > 0 ? totalSize : baos.size())
                .toString();
    }

    private String readTextPreviewFromUri(Uri uri) throws Exception {
        long sz = -1L;
        try (Cursor c = activity.getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) sz = c.getLong(0);
        } catch (Exception ignored) { }
        try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("Cannot read selected file.");
            return readTextPreviewFromStream(in, sz);
        }
    }

    JSONObject resolvePickedReference(String kind, Uri uri) throws Exception {
        String name = "Reference File";
        long size = 0L;
        try (Cursor cursor = activity.getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                if (!cursor.isNull(0) && cursor.getString(0) != null && !cursor.getString(0).trim().isEmpty()) {
                    name = cursor.getString(0).trim();
                }
                if (!cursor.isNull(1)) size = Math.max(0L, cursor.getLong(1));
            }
        } catch (Exception ignored) { }
        String mime = blank(activity.getContentResolver().getType(uri), guessMimeFromName(name));
        String directPath = tryResolveLocalFilePath(uri);
        if (directPath != null) {
            File df = new File(directPath);
            if (size <= 0L) size = df.length();
        }
        return new JSONObject().put("ok", true)
                .put("kind", kind)
                .put("isReference", true)
                .put("sourceType", directPath != null ? "device" : "content")
                .put("path", directPath != null ? directPath : uri.toString())
                .put("uri", uri.toString())
                .put("name", name)
                .put("mimeType", mime)
                .put("size", size);
    }

    JSONObject savePickedAttachment(String kind, Uri uri) throws Exception {
        if ("image".equals(kind) || "cover".equals(kind) || "feature".equals(kind) || "shortcut-icon".equals(kind) || "custom-app-icon".equals(kind) || "bulk-cover".equals(kind) || "bg-image".equals(kind) || "watermark-logo".equals(kind)) {
            WebAttachmentStorage.StoredFile stored = WebAttachmentStorage.saveNormalizedImage(
                    activity, uri, "cover".equals(kind) ? "folder-cover" : ("feature".equals(kind) ? "note-feature" : ("watermark-logo".equals(kind) ? "watermark-logo" : "note-image")));
            return new JSONObject().put("ok", true).put("kind", kind)
                    .put("path", stored.path).put("name", stored.name).put("mimeType", stored.mimeType);
        }
        String prefix = ("folder-file".equals(kind) || "standalone-file".equals(kind)) ? "folder-file" : "note-file";
        WebAttachmentStorage.StoredFile stored = WebAttachmentStorage.saveFile(activity, uri, prefix);
        return new JSONObject().put("ok", true).put("kind", kind)
                .put("path", stored.path).put("name", stored.name).put("mimeType", stored.mimeType);
    }

    JSONObject saveSharedUris(java.util.List<Uri> uris, String extraText) throws Exception {
        JSONArray files = new JSONArray();
        if (uris != null) {
            for (Uri u : uris) {
                if (u == null) continue;
                try { files.put(savePickedAttachment("standalone-file", u)); } catch (Exception ignored) { }
            }
        }
        return new JSONObject().put("ok", true).put("files", files).put("text", extraText == null ? "" : extraText);
    }

    JSONObject savePickedTree(Uri treeUri) throws Exception {
        if (Build.VERSION.SDK_INT < 21) throw new IllegalArgumentException("Folder tree picker requires Android 5.0+.");
        String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
        String rootName = queryTreeDocName(treeUri, rootDocId);
        JSONObject rootNode = walkTreeNode(treeUri, rootDocId, blank(rootName, "Imported Folder"), 0);
        return new JSONObject().put("ok", true).put("root", rootNode);
    }

    private String queryTreeDocName(Uri treeUri, String docId) {
        if (Build.VERSION.SDK_INT < 21) return docId;
        Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
        try (Cursor c = activity.getContentResolver().query(
                docUri, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) { }
        return "Imported Folder";
    }

    private JSONObject walkTreeNode(Uri treeUri, String docId, String name, int depth) throws Exception {
        JSONObject node = new JSONObject();
        node.put("name", blank(name, "Folder"));
        JSONArray filesArr = new JSONArray();
        JSONArray foldersArr = new JSONArray();
        if (depth < 8 && Build.VERSION.SDK_INT >= 21) {
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
            String[] proj = new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
            };
            try (Cursor c = activity.getContentResolver().query(childrenUri, proj, null, null, null)) {
                if (c != null) {
                    while (c.moveToNext()) {
                        String cid = c.getString(0);
                        String cname = c.getString(1);
                        String cmime = c.getString(2);
                        if (DocumentsContract.Document.MIME_TYPE_DIR.equals(cmime)) {
                            foldersArr.put(walkTreeNode(treeUri, cid, cname, depth + 1));
                        } else {
                            Uri fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cid);
                            try {
                                WebAttachmentStorage.StoredFile st = WebAttachmentStorage.saveFile(activity, fileUri, "folder-file");
                                filesArr.put(new JSONObject()
                                        .put("name", blank(cname, st.name))
                                        .put("mimeType", blank(cmime, st.mimeType))
                                        .put("path", st.path));
                            } catch (Exception ignored) { }
                        }
                    }
                }
            }
        }
        node.put("files", filesArr);
        node.put("folders", foldersArr);
        return node;
    }

    String readBackup(Uri uri, char[] password) throws Exception {
        String displayName = queryDisplayName(uri);
        File temp = File.createTempFile("notes-restore-", ".backup", activity.getCacheDir());
        try {
            InputStream input = activity.getContentResolver().openInputStream(uri);
            if (input == null) throw new IllegalArgumentException("Could not open the selected backup.");
            try (InputStream source = input; FileOutputStream output = new FileOutputStream(temp)) {
                copy(source, output, MAX_BACKUP_BYTES);
            }
            String lower = displayName.toLowerCase();
            if (lower.endsWith(".zip")) return readZipAndRestoreAssets(temp, password);
            if (lower.endsWith(".7z")) return readSevenZip(temp, password);
            long length = temp.length();
            if (length < 1) throw new IllegalArgumentException("Backup file is empty.");
            try (FileInputStream file = new FileInputStream(temp)) { return readUtf8(file, 256 * 1024 * 1024); }
        } finally {
            temp.delete();
        }
    }

    private String readZipAndRestoreAssets(File zipFile, char[] password) throws Exception {
        Map<String, byte[]> entries = ArchiveExporter.extractZipEntries(zipFile, password);
        String jsonStr = null;
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            String k = e.getKey().toLowerCase();
            if (k.endsWith("notes-export.json") || k.endsWith("notes-backup.json") || k.endsWith(".json")) {
                jsonStr = new String(e.getValue(), StandardCharsets.UTF_8);
                break;
            }
        }
        if (jsonStr == null) throw new IllegalArgumentException("No Notes JSON manifest was found in this ZIP.");
        try {
            JSONObject root = new JSONObject(jsonStr);
            JSONObject st = root.optJSONObject("state");
            if (st != null) {
                hydrateAssetsFromMap(st.optJSONArray("folders"), entries, true);
                hydrateAssetsFromMap(st.optJSONArray("notes"), entries, false);
                return root.toString();
            }
        } catch (Exception ignored) { }
        return jsonStr;
    }

    private void hydrateAssetsFromMap(JSONArray arr, Map<String, byte[]> entries, boolean isFolder) throws Exception {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            if (isFolder) {
                hydrateSingleAsset(obj.optJSONObject("cover"), entries, "folder-cover");
                JSONArray atts = obj.optJSONArray("attachments");
                if (atts != null) for (int j = 0; j < atts.length(); j++) hydrateSingleAsset(atts.optJSONObject(j), entries, "folder-file");
            } else {
                hydrateSingleAsset(obj.optJSONObject("featureImage"), entries, "note-feature");
                JSONArray assets = obj.optJSONArray("assets");
                if (assets != null) for (int j = 0; j < assets.length(); j++) hydrateSingleAsset(assets.optJSONObject(j), entries, "note-file");
            }
        }
    }

    private void hydrateSingleAsset(JSONObject asset, Map<String, byte[]> entries, String prefix) throws Exception {
        if (asset == null) return;
        String ap = asset.optString("archivePath", "");
        if (!ap.isEmpty() && entries.containsKey(ap)) {
            String newPath = WebAttachmentStorage.saveBytes(activity, entries.get(ap), prefix);
            asset.put("path", newPath);
            asset.remove("archivePath");
        } else if (!asset.optString("data", "").isEmpty()) {
            byte[] raw = Base64.decode(asset.optString("data"), Base64.DEFAULT);
            String newPath = WebAttachmentStorage.saveBytes(activity, raw, prefix);
            asset.put("path", newPath);
            asset.remove("data");
        }
    }

    private String readSevenZip(File archiveFile, char[] password) throws Exception {
        try (SevenZFile archive = password == null || password.length == 0
                ? new SevenZFile(archiveFile) : new SevenZFile(archiveFile, password)) {
            SevenZArchiveEntry entry;
            while ((entry = archive.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase().endsWith(".json")) {
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    byte[] buffer = new byte[16 * 1024];
                    int count;
                    while ((count = archive.read(buffer)) >= 0) if (count > 0) output.write(buffer, 0, count);
                    return new String(output.toByteArray(), StandardCharsets.UTF_8);
                }
            }
        } catch (NoClassDefFoundError error) {
            throw new IllegalArgumentException("Restore 7z requires XZ library on this build; use ZIP or JSON for backup/restore.");
        }
        throw new IllegalArgumentException("No Notes JSON file was found in this 7z archive.");
    }

    private String queryDisplayName(Uri uri) {
        try (android.database.Cursor cursor = activity.getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        } catch (Exception ignored) { }
        return uri.getLastPathSegment() == null ? "backup.json" : uri.getLastPathSegment();
    }

    String stageBackupPayload(String content) {
        synchronized (backupLock) { backupToken = UUID.randomUUID().toString(); backupPayload = content; return backupToken; }
    }

    InputStream attachmentStream(String path) throws Exception { return WebAttachmentStorage.openPlainStream(activity, safeAttachmentPath(path)); }
    byte[] attachmentBytes(String path) throws Exception { return WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(path)); }
    String safeAttachmentPathPublic(String path) throws Exception { return safeAttachmentPath(path); }

    static String extFromMimeStatic(String mime, String nameHint) {
        String h = nameHint == null ? "" : nameHint.trim().toLowerCase();
        int slash = h.lastIndexOf('/');
        if (slash >= 0) h = h.substring(slash + 1);
        int dot = h.lastIndexOf('.');
        if (dot > 0 && dot < h.length() - 1) {
            String ext = h.substring(dot).replaceAll("[^.a-z0-9]", "");
            if (!".usnfile".equals(ext) && !".bin".equals(ext) && ext.length() >= 2 && ext.length() <= 6) return ext;
        }
        String m = mime == null ? "" : mime.toLowerCase();
        if (m.contains("matroska")) return ".mkv";
        if (m.contains("webm")) return ".webm";
        if (m.contains("3gpp")) return ".3gp";
        if (m.contains("quicktime")) return ".mov";
        if (m.contains("video/mp4") || m.startsWith("video/")) return ".mp4";
        if (m.contains("wav")) return ".wav";
        if (m.contains("ogg")) return ".ogg";
        if (m.contains("opus")) return ".opus";
        if (m.contains("flac")) return ".flac";
        if (m.contains("audio/mp4") || m.contains("aac")) return ".m4a";
        if (m.contains("mpeg") || m.startsWith("audio/")) return ".mp3";
        if (m.contains("pdf")) return ".pdf";
        if (m.contains("png")) return ".png";
        if (m.contains("gif")) return ".gif";
        if (m.contains("webp")) return ".webp";
        if (m.contains("jpeg") || m.contains("jpg") || m.startsWith("image/")) return ".jpg";
        return ".bin";
    }

    static File copyUriToMediaCacheStatic(Context ctx, Uri contentUri, String mimeHint, String nameHint) {
        if (ctx == null || contentUri == null) return null;
        try {
            String dispName = nameHint;
            long uriSize = -1L;
            try (Cursor cur = ctx.getContentResolver().query(contentUri,
                    new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    if ((dispName == null || dispName.isEmpty()) && !cur.isNull(0)) dispName = cur.getString(0);
                    if (!cur.isNull(1)) uriSize = cur.getLong(1);
                }
            } catch (Exception ignored) { }
            String ext = extFromMimeStatic(mimeHint, dispName);
            File cacheDir = new File(ctx.getCacheDir(), "media_cache");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            String key = contentUri.toString() + "|" + uriSize;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder("uri_");
            for (int i = 0; i < 12; i++) sb.append(String.format("%02x", dig[i] & 0xff));
            File out = new File(cacheDir, sb.toString() + ext);
            if (out.isFile() && out.length() > 0) return out;
            try (InputStream in = ctx.getContentResolver().openInputStream(contentUri);
                 FileOutputStream fos = new FileOutputStream(out)) {
                if (in == null) return null;
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) >= 0) if (n > 0) fos.write(buf, 0, n);
            }
            return out.isFile() && out.length() > 0 ? out : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    File resolveAttachmentToSeekableTemp(String path) {
        return resolveAttachmentToSeekableTemp(path, ".bin");
    }

    File resolveAttachmentToSeekableTemp(String path, String extHint) {
        try {
            String safe = safeAttachmentPath(path);
            File src = new File(safe);
            if (!src.isFile()) return null;
            String useExt = (extHint != null && extHint.startsWith(".") && extHint.length() <= 6) ? extHint : ".bin";
            File cacheDir = new File(activity.getCacheDir(), "media_cache");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            String key = safe + "|" + src.length() + "|" + src.lastModified();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12; i++) sb.append(String.format("%02x", dig[i] & 0xff));
            File out = new File(cacheDir, sb.toString() + useExt);
            if (out.isFile() && out.length() > 0) return out;
            try (InputStream in = WebAttachmentStorage.openPlainStream(activity, safe);
                 FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) >= 0) if (n > 0) fos.write(buf, 0, n);
            }
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String safeAttachmentPath(String path) throws Exception {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("Attachment path is missing.");
        File root = WebAttachmentStorage.attachmentDirectory(activity).getCanonicalFile();
        File candidate = new File(path).getCanonicalFile();
        if (!candidate.getPath().startsWith(root.getPath() + File.separator)) throw new SecurityException("Attachment path is outside app storage.");
        return candidate.getPath();
    }

    private static void copy(InputStream input, java.io.OutputStream output, long limit) throws Exception {
        byte[] buffer = new byte[16 * 1024]; long total = 0; int count;
        while ((count = input.read(buffer)) >= 0) { if (count == 0) continue; total += count; if (total > limit) throw new IllegalArgumentException("Backup file is too large."); output.write(buffer, 0, count); }
    }

    private static String readUtf8(InputStream input, int limit) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream(); copy(input, output, limit); return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    @JavascriptInterface
    public void syncWidgetSnapshot(final String json) {
        NotesWidgetStorage.saveSnapshot(activity, json);
    }

    @JavascriptInterface
    public String drainWidgetPendingOps() {
        return NotesWidgetStorage.drainPendingOps(activity);
    }

    @JavascriptInterface
    public String getStealthState() {
        return NotesStealthManager.getStateJson(activity);
    }

    @JavascriptInterface
    public String setCalcCode(final String code, final String hint) {
        try {
            NotesStealthManager.setCalcCode(activity, code, hint);
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String setCalcAuthConfig(final String authMode, final String pin, final String password,
                                    final String hint, final boolean requireBoth) {
        try {
            NotesStealthManager.setCalcAuthConfig(activity, authMode, pin, password, hint, requireBoth);
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String verifyCalcCode(final String attempt) {
        try {
            return new JSONObject().put("ok", NotesStealthManager.verifyCalcCode(activity, attempt)).toString();
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    @JavascriptInterface
    public String verifyCalcAuth(final String type, final String attempt) {
        try {
            return new JSONObject().put("ok", NotesStealthManager.verifyCalcAuth(activity, type, attempt)).toString();
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    @JavascriptInterface
    public String scheduleItemReminder(final String itemId, final String title, final String body,
                                       final String kind, final boolean isPrivate, final long triggerAtMs) {
        try {
            NoteNotificationHelper.scheduleReminder(activity, itemId, title, body, kind, isPrivate, triggerAtMs);
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String cancelItemReminder(final String itemId) {
        try {
            NoteNotificationHelper.cancelReminder(activity, itemId);
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String notifyTimerEvent(final String phase, final String itemTitle, final String actionText,
                                   final long triggerAtMs, final String itemId, final boolean isPrivate) {
        try {
            NoteNotificationHelper.showTimerNotification(activity, phase, itemTitle, actionText, triggerAtMs, itemId, isPrivate);
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String resetCalcSecret(final String type) {
        try {
            boolean reverted = NotesStealthManager.resetCalcSecret(activity, type);
            if (reverted) {
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() { activity.applyStealthPresentation(); }
                });
            }
            return new JSONObject().put("ok", true).put("revertedDisguise", reverted).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String setCustomAppIcon(final String path) {
        try {
            NotesStealthManager.setCustomIconPath(activity, path);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.applyStealthPresentation(); }
            });
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String readThemePackage(final String path) {
        try {
            String safePath = safeAttachmentPath(path);
            byte[] raw = WebAttachmentStorage.readPlainBytes(activity, safePath);
            if (raw.length >= 4 && raw[0] == 'P' && raw[1] == 'K' && raw[2] == 3 && raw[3] == 4) {
                File tmp = File.createTempFile("usntheme-imp-", ".zip", activity.getCacheDir());
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(raw);
                }
                try {
                    Map<String, byte[]> entries = ArchiveExporter.extractZipEntries(tmp, null);
                    String manifestStr = null;
                    String cssStr = null;
                    for (Map.Entry<String, byte[]> en : entries.entrySet()) {
                        String lk = en.getKey().toLowerCase();
                        if (lk.equals("manifest.json") || lk.endsWith("/manifest.json") || (manifestStr == null && lk.endsWith(".json"))) {
                            manifestStr = new String(en.getValue(), StandardCharsets.UTF_8);
                        } else if (lk.equals("theme.css") || lk.endsWith("/theme.css") || (cssStr == null && lk.endsWith(".css"))) {
                            cssStr = new String(en.getValue(), StandardCharsets.UTF_8);
                        }
                    }
                    if (manifestStr == null) throw new IllegalArgumentException("Theme bundle is missing manifest.json.");
                    JSONObject obj = new JSONObject(manifestStr);
                    if (cssStr != null && !cssStr.isEmpty()) {
                        JSONObject anim = obj.optJSONObject("animation");
                        if (anim == null) anim = new JSONObject();
                        if (anim.optString("customCss", "").isEmpty()) anim.put("customCss", cssStr);
                        obj.put("animation", anim);
                    }
                    java.util.HashSet<String> consumedEntries = new java.util.HashSet<>();

                    JSONObject med = obj.optJSONObject("media");
                    if (med != null) {
                        String ap = firstNonEmpty(med.optString("archivePath", ""), med.optString("file", ""), med.optString("src", ""), med.optString("path", ""));
                        String matchedKey = findEntryKeyIgnorePrefix(entries, ap);
                        if (matchedKey != null) {
                            consumedEntries.add(matchedKey);
                            byte[] mBytes = entries.get(matchedKey);
                            if (mBytes != null && mBytes.length > 0) {
                                boolean medIsAudio = "audio".equalsIgnoreCase(med.optString("kind", "")) || isAudioFileName(matchedKey);
                                String storedPath = WebAttachmentStorage.saveBytes(activity, mBytes, medIsAudio ? "theme-audio" : "bg-media");
                                med.put("path", storedPath);
                                if (med.optString("name", "").isEmpty()) med.put("name", baseEntryName(matchedKey));
                                if (medIsAudio && med.optString("mimeType", "").isEmpty()) med.put("mimeType", guessAudioMime(matchedKey));
                                med.remove("archivePath");
                            }
                        }
                    }

                    JSONObject amb = obj.optJSONObject("ambience");
                    if (amb != null) {
                        JSONObject ambAud = amb.optJSONObject("audio");
                        if (ambAud != null) {
                            String ap = firstNonEmpty(ambAud.optString("archivePath", ""), ambAud.optString("file", ""), ambAud.optString("src", ""), ambAud.optString("path", ""));
                            String matchedKey = findEntryKeyIgnorePrefix(entries, ap);
                            if (matchedKey != null) {
                                consumedEntries.add(matchedKey);
                                byte[] aBytes = entries.get(matchedKey);
                                if (aBytes != null && aBytes.length > 0) {
                                    String storedAmb = WebAttachmentStorage.saveBytes(activity, aBytes, "theme-audio");
                                    ambAud.put("path", storedAmb);
                                    if (ambAud.optString("name", "").isEmpty()) ambAud.put("name", baseEntryName(matchedKey));
                                    if (ambAud.optString("mimeType", "").isEmpty()) ambAud.put("mimeType", guessAudioMime(matchedKey));
                                    ambAud.remove("archivePath");
                                }
                            }
                        }
                    }

                    JSONObject snds = obj.optJSONObject("sounds");
                    if (snds == null) {
                        snds = new JSONObject().put("enabled", true).put("preset", "crystal").put("volume", 70);
                        obj.put("sounds", snds);
                    }
                    JSONObject sndMap = snds.optJSONObject("map");
                    if (sndMap == null) {
                        sndMap = new JSONObject();
                        snds.put("map", sndMap);
                    }
                    // Resolve both JSONObject and plain String references in sound maps
                    List<String> mapKeys = new ArrayList<>();
                    Iterator<String> rawIt = sndMap.keys();
                    while (rawIt.hasNext()) mapKeys.add(rawIt.next());
                    for (String ev : mapKeys) {
                        Object rawVal = sndMap.opt(ev);
                        String ap = "";
                        JSONObject so = null;
                        if (rawVal instanceof JSONObject) {
                            so = (JSONObject) rawVal;
                            ap = firstNonEmpty(so.optString("archivePath", ""), so.optString("file", ""), so.optString("src", ""), so.optString("path", ""));
                        } else if (rawVal instanceof String) {
                            ap = ((String) rawVal).trim();
                            if (ap.startsWith("data:")) continue;
                            so = new JSONObject();
                        } else {
                            continue;
                        }
                        String matchedKey = findEntryKeyIgnorePrefix(entries, ap);
                        if (matchedKey != null) {
                            consumedEntries.add(matchedKey);
                            byte[] sBytes = entries.get(matchedKey);
                            if (sBytes != null && sBytes.length > 0) {
                                String storedSnd = WebAttachmentStorage.saveBytes(activity, sBytes, "theme-audio");
                                so.put("path", storedSnd);
                                if (so.optString("name", "").isEmpty()) so.put("name", baseEntryName(matchedKey));
                                if (so.optString("mimeType", "").isEmpty()) so.put("mimeType", guessAudioMime(matchedKey));
                                so.remove("archivePath");
                                so.remove("file");
                                so.remove("src");
                                sndMap.put(ev, so);
                            }
                        }
                    }
                    // Also resolve defaultAudio / bgAudio (object or string)
                    for (String slotName : new String[]{"bgAudio", "defaultAudio"}) {
                        Object rawSlot = snds.opt(slotName);
                        String ap = "";
                        JSONObject slotObj = null;
                        if (rawSlot instanceof JSONObject) {
                            slotObj = (JSONObject) rawSlot;
                            ap = firstNonEmpty(slotObj.optString("archivePath", ""), slotObj.optString("file", ""), slotObj.optString("src", ""), slotObj.optString("path", ""));
                        } else if (rawSlot instanceof String) {
                            ap = ((String) rawSlot).trim();
                            if (!ap.startsWith("data:")) slotObj = new JSONObject();
                        }
                        if (slotObj != null && !ap.isEmpty()) {
                            String matchedKey = findEntryKeyIgnorePrefix(entries, ap);
                            if (matchedKey != null) {
                                consumedEntries.add(matchedKey);
                                byte[] bBytes = entries.get(matchedKey);
                                if (bBytes != null && bBytes.length > 0) {
                                    String storedBg = WebAttachmentStorage.saveBytes(activity, bBytes, "theme-audio");
                                    slotObj.put("path", storedBg);
                                    if (slotObj.optString("name", "").isEmpty()) slotObj.put("name", baseEntryName(matchedKey));
                                    if (slotObj.optString("mimeType", "").isEmpty()) slotObj.put("mimeType", guessAudioMime(matchedKey));
                                    slotObj.remove("archivePath");
                                    snds.put(slotName, slotObj);
                                }
                            }
                        }
                    }

                    // Also extract any remaining audio files inside sounds/ or media/ in the ZIP package
                    String[] knownEvs = new String[]{
                        "tap", "open", "save", "delete", "lock", "unlock", "reorder", "error", "notify",
                        "nav_tab", "drawer_toggle", "top_drawer_toggle", "space_switch", "fullscreen_toggle",
                        "topbar_brand", "audio_toggle", "space_exit", "space_pill", "overview_stats", "folder_back",
                        "section_reorder", "subsec_chip", "subsec_add", "subsec_reorder", "subsec_search",
                        "sec_cat_chip", "sec_cat_add", "sec_cat_reorder", "sec_tag_chip", "sec_tag_add", "sec_tag_reorder",
                        "card_open", "card_menu", "card_assign_num", "card_select_chk",
                        "badge_pin", "badge_notif", "badge_lock", "badge_priv", "badge_draft", "badge_type",
                        "add_note", "add_article", "add_folder", "add_file", "add_import",
                        "sel_all", "sel_move", "sel_export", "sel_actions", "sel_delete", "sel_done",
                        "select_toggle", "filter", "search", "search_global", "search_scope",
                        "cat_section", "tag_section", "sort_filter", "refresh", "quick_actions",
                        "menu", "move", "export", "share",
                        "ed_back", "ed_fullscreen", "ed_export", "ed_share", "ed_folder_pick",
                        "ed_camera", "ed_image", "ed_video", "ed_file", "editor_format", "ed_link", "ed_paste_mode", "editor_html",
                        "ed_space", "ed_pin", "ed_timer", "ed_ambience", "ed_cover", "ed_refresh", "ed_lock", "ed_more", "ed_save",
                        "dialog_back", "dialog_close", "dialog_confirm", "dialog_cancel", "scroll_jump",
                        "trackball_tap", "trackball_longpress", "radial_item", "plugin_open", "plugin_fullscreen"
                    };
                    java.util.Arrays.sort(knownEvs, new java.util.Comparator<String>() {
                        @Override public int compare(String a, String b) { return b.length() - a.length(); }
                    });
                    for (Map.Entry<String, byte[]> en : entries.entrySet()) {
                        String k = en.getKey();
                        if (consumedEntries.contains(k) || !isAudioFileName(k)) continue;
                        byte[] extraBytes = en.getValue();
                        if (extraBytes == null || extraBytes.length == 0) continue;
                        String storedExtra = WebAttachmentStorage.saveBytes(activity, extraBytes, "theme-audio");
                        String bName = baseEntryName(k);
                        String lowNoExt = bName.toLowerCase().replaceAll("\\.[a-z0-9]{1,5}$", "");
                        String evKey = "";
                        for (String evCand : knownEvs) {
                            if (lowNoExt.equals(evCand)) { evKey = evCand; break; }
                        }
                        if (evKey.isEmpty()) {
                            for (String evCand : knownEvs) {
                                if (lowNoExt.matches("^(?:.*[^a-z0-9])?" + java.util.regex.Pattern.quote(evCand) + "(?:[^a-z0-9].*)?$")) {
                                    evKey = evCand;
                                    break;
                                }
                            }
                        }
                        JSONObject audioMeta = new JSONObject()
                                .put("path", storedExtra)
                                .put("name", bName)
                                .put("mimeType", guessAudioMime(k));
                        if (!evKey.isEmpty() && !sndMap.has(evKey)) {
                            sndMap.put(evKey, audioMeta);
                        } else if (!snds.has("defaultAudio")) {
                            snds.put("defaultAudio", audioMeta);
                        }
                    }
                    return new JSONObject().put("ok", true).put("text", obj.toString()).toString();
                } finally {
                    tmp.delete();
                }
            }
            return new JSONObject().put("ok", true).put("text", new String(raw, StandardCharsets.UTF_8)).toString();
        } catch (Exception error) {
            return errorJson(error);
        }
    }

    private static String firstNonEmpty(String... vals) {
        if (vals == null) return "";
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private static String baseEntryName(String entryKey) {
        String clean = entryKey.replace("\\", "/");
        int slash = clean.lastIndexOf('/');
        return slash >= 0 ? clean.substring(slash + 1) : clean;
    }

    private static boolean isAudioFileName(String name) {
        if (name == null) return false;
        String l = name.toLowerCase();
        return l.endsWith(".mp3") || l.endsWith(".wav") || l.endsWith(".ogg")
                || l.endsWith(".m4a") || l.endsWith(".aac") || l.endsWith(".opus")
                || l.endsWith(".flac") || l.endsWith(".weba");
    }

    private static String guessAudioMime(String name) {
        String l = name == null ? "" : name.toLowerCase();
        if (l.endsWith(".wav")) return "audio/wav";
        if (l.endsWith(".ogg") || l.endsWith(".opus")) return "audio/ogg";
        if (l.endsWith(".m4a") || l.endsWith(".aac")) return "audio/mp4";
        if (l.endsWith(".flac")) return "audio/flac";
        return "audio/mpeg";
    }

    private static String findEntryKeyIgnorePrefix(Map<String, byte[]> entries, String target) {
        if (target == null || target.isEmpty()) return null;
        String clean = target.replace("\\", "/").replaceFirst("^\\./+", "").replaceFirst("^/+", "");
        if (clean.isEmpty()) return null;
        if (entries.containsKey(clean)) return clean;
        String lowClean = clean.toLowerCase();
        String baseTarget = baseEntryName(clean).toLowerCase();
        for (Map.Entry<String, byte[]> en : entries.entrySet()) {
            String k = en.getKey().replace("\\", "/").replaceFirst("^\\./+", "").replaceFirst("^/+", "");
            if (k.equalsIgnoreCase(clean) || k.toLowerCase().endsWith("/" + lowClean)) {
                return en.getKey();
            }
        }
        for (Map.Entry<String, byte[]> en : entries.entrySet()) {
            if (baseEntryName(en.getKey()).toLowerCase().equals(baseTarget)) {
                return en.getKey();
            }
        }
        return null;
    }

    @JavascriptInterface
    public void exportThemePackage(final String specJson, final String fileName, final String actionMode) {
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject obj = new JSONObject(specJson == null ? "{}" : specJson);
                    String safeBase = (fileName == null || fileName.trim().isEmpty())
                            ? "theme.usntheme"
                            : fileName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").trim();
                    if (!safeBase.toLowerCase().endsWith(".usntheme")) safeBase += ".usntheme";
                    File exportDir = new File(activity.getCacheDir(), "exports");
                    exportDir.mkdirs();
                    final File out = new File(exportDir, safeBase);

                    try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
                        JSONObject anim = obj.optJSONObject("animation");
                        if (anim != null && !anim.optString("customCss", "").isEmpty()) {
                            String css = anim.optString("customCss", "");
                            zos.putNextEntry(new ZipEntry("theme.css"));
                            zos.write(css.getBytes(StandardCharsets.UTF_8));
                            zos.closeEntry();
                            anim.put("cssFile", "theme.css");
                        }
                        JSONObject med = obj.optJSONObject("media");
                        if (med != null && !med.optString("path", "").isEmpty()) {
                            try {
                                byte[] mBytes = WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(med.optString("path")));
                                String mName = blank(med.optString("name"), "background.bin").replaceAll("[^a-zA-Z0-9._-]+", "_");
                                String ap = "media/" + mName;
                                zos.putNextEntry(new ZipEntry(ap));
                                zos.write(mBytes);
                                zos.closeEntry();
                                med.put("archivePath", ap);
                                med.remove("path");
                            } catch (Exception ignored) { }
                        }
                        JSONObject snds = obj.optJSONObject("sounds");
                        JSONObject sndMap = snds != null ? snds.optJSONObject("map") : null;
                        if (sndMap != null) {
                            Iterator<String> keys = sndMap.keys();
                            while (keys.hasNext()) {
                                String ev = keys.next();
                                JSONObject so = sndMap.optJSONObject(ev);
                                if (so == null || so.optString("path", "").isEmpty()) continue;
                                try {
                                    byte[] sBytes = WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(so.optString("path")));
                                    String sName = blank(so.optString("name"), ev + ".mp3").replaceAll("[^a-zA-Z0-9._-]+", "_");
                                    String ap = "sounds/" + ev + "_" + sName;
                                    zos.putNextEntry(new ZipEntry(ap));
                                    zos.write(sBytes);
                                    zos.closeEntry();
                                    so.put("archivePath", ap);
                                    so.remove("path");
                                } catch (Exception ignored) { }
                            }
                        }
                        zos.putNextEntry(new ZipEntry("manifest.json"));
                        zos.write(obj.toString(2).getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                    }

                    String resultJson = finishExportOutput(Collections.singletonList(out), "application/zip", actionMode);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(resultJson) + ")");
                } catch (Exception error) {
                    String errJson = errorJson(error);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(errJson) + ")");
                }
            }
        });
    }

    @JavascriptInterface
    public String setCustomAppTitle(final String title) {
        try {
            NotesStealthManager.setCustomTitle(activity, title);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.applyStealthPresentation(); }
            });
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String setStealthMode(final String mode) {
        try {
            NotesStealthManager.applyMode(activity, mode);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.applyStealthPresentation(); }
            });
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public void relaunchStealthTask() {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { NotesStealthManager.relaunchForCurrentMode(activity); }
        });
    }

    @JavascriptInterface
    public String pinCustomShortcut(final String label, final String imagePath) {
        return NotesStealthManager.pinCustomIconShortcut(activity, label, imagePath);
    }

    @JavascriptInterface
    public void playUiSoundNative(final String preset, final String eventKey, final float volume, final String customPath, final String customDataUri) {
        final float clampedVol = Math.max(0.04f, Math.min(1.0f, volume));
        soundExecutor.execute(new Runnable() {
            @Override public void run() {
                try {
                    if ((customPath != null && !customPath.isEmpty()) || (customDataUri != null && customDataUri.startsWith("data:"))) {
                        if (playCustomUiAudioFile(clampedVol, customPath, customDataUri, eventKey)) return;
                    }
                    playSynthesizedUiTone(blank(preset, "crystal"), blank(eventKey, "tap"), clampedVol);
                } catch (Exception ignored) { }
            }
        });
    }

    private static String detectAudioExtFromBytes(byte[] raw, String fallbackMimeOrUri) {
        if (raw != null && raw.length >= 4) {
            if (raw[0] == 'R' && raw[1] == 'I' && raw[2] == 'F' && raw[3] == 'F') return ".wav";
            if (raw[0] == 'O' && raw[1] == 'g' && raw[2] == 'g' && raw[3] == 'S') return ".ogg";
            if (raw[0] == 'f' && raw[1] == 'L' && raw[2] == 'a' && raw[3] == 'C') return ".flac";
            if ((raw[0] == 'I' && raw[1] == 'D' && raw[2] == '3') || ((raw[0] & 0xff) == 0xff && (raw[1] & 0xe0) == 0xe0)) return ".mp3";
            if (raw.length >= 8 && raw[4] == 'f' && raw[5] == 't' && raw[6] == 'y' && raw[7] == 'p') return ".m4a";
        }
        String hint = fallbackMimeOrUri == null ? "" : fallbackMimeOrUri.toLowerCase();
        if (hint.contains("wav")) return ".wav";
        if (hint.contains("ogg") || hint.contains("opus")) return ".ogg";
        if (hint.contains("flac")) return ".flac";
        if (hint.contains("mp4") || hint.contains("m4a") || hint.contains("aac")) return ".m4a";
        if (hint.contains("webm") || hint.contains("weba")) return ".weba";
        return ".mp3";
    }

    @SuppressWarnings("deprecation")
    private synchronized void ensureSoundPool() {
        if (uiSoundPool != null) return;
        if (Build.VERSION.SDK_INT >= 21) {
            uiSoundPool = new SoundPool.Builder()
                    .setMaxStreams(6)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .build();
        } else {
            uiSoundPool = new SoundPool(6, AudioManager.STREAM_MUSIC, 0);
        }
    }

    private boolean playCustomUiAudioFile(float volume, String customPath, String customDataUri, String eventKey) {
        File cacheDir = new File(activity.getCacheDir(), "ui_sound_cache");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        File target = null;
        Uri contentAudioUri = null;
        try {
            if (customDataUri != null && customDataUri.startsWith("data:")) {
                int comma = customDataUri.indexOf(',');
                if (comma > 0) {
                    String header = customDataUri.substring(0, comma);
                    String b64 = customDataUri.substring(comma + 1).replaceAll("\\s+", "");
                    byte[] raw = header.contains("base64") ? Base64.decode(b64, Base64.DEFAULT) : java.net.URLDecoder.decode(b64, "UTF-8").getBytes(StandardCharsets.UTF_8);
                    if (raw.length > 0) {
                        String key = Integer.toHexString(b64.hashCode()) + "_" + raw.length;
                        String ext = detectAudioExtFromBytes(raw, header);
                        target = new File(cacheDir, "snd_" + key + ext);
                        if (!target.exists() || target.length() != raw.length) {
                            try (FileOutputStream fos = new FileOutputStream(target)) { fos.write(raw); }
                        }
                    }
                }
            } else if (customPath != null && !customPath.isEmpty()) {
                if (customPath.startsWith("content://")) {
                    contentAudioUri = Uri.parse(customPath);
                } else {
                    File devFile = resolveReadableDeviceFile(customPath);
                    if (devFile != null && devFile.isFile()) {
                        target = devFile;
                    } else {
                        String safePath = safeAttachmentPath(customPath);
                        byte[] raw = WebAttachmentStorage.readPlainBytes(activity, safePath);
                        if (raw.length > 0) {
                            String key = Integer.toHexString(safePath.hashCode()) + "_" + raw.length;
                            String ext = detectAudioExtFromBytes(raw, customPath);
                            target = new File(cacheDir, "snd_" + key + ext);
                            if (!target.exists() || target.length() != raw.length) {
                                try (FileOutputStream fos = new FileOutputStream(target)) { fos.write(raw); }
                            }
                        }
                    }
                }
            }
            if (contentAudioUri == null && (target == null || !target.exists() || target.length() == 0)) return false;

            // Fast SoundPool path for already-loaded short UI SFX clips
            if (target != null && target.length() <= 1024 * 1024) {
                ensureSoundPool();
                String abs = target.getAbsolutePath();
                Integer existingId = soundPoolIds.get(abs);
                if (existingId != null && existingId > 0) {
                    int streamId = uiSoundPool.play(existingId, volume, volume, 1, 0, 1.0f);
                    if (streamId != 0) return true;
                } else {
                    final int sid = uiSoundPool.load(abs, 1);
                    if (sid > 0) soundPoolIds.put(abs, sid);
                }
            }

            releaseActiveUiAudio();
            final MediaPlayer mp = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= 21) {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
            } else {
                mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            }
            if (contentAudioUri != null) {
                mp.setDataSource(activity, contentAudioUri);
            } else {
                mp.setDataSource(target.getAbsolutePath());
            }
            mp.setVolume(volume, volume);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) {
                    try { p.release(); } catch (Exception ignored) { }
                    if (activeUiPlayer == p) activeUiPlayer = null;
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p, int w, int e) {
                    try { p.release(); } catch (Exception ignored) { }
                    if (activeUiPlayer == p) activeUiPlayer = null;
                    return true;
                }
            });
            mp.prepare();
            activeUiPlayer = mp;
            mp.start();
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void releaseActiveUiAudio() {
        try {
            if (activeUiPlayer != null) {
                if (activeUiPlayer.isPlaying()) activeUiPlayer.stop();
                activeUiPlayer.release();
                activeUiPlayer = null;
            }
        } catch (Exception ignored) { activeUiPlayer = null; }
        try {
            if (activeUiTrack != null) {
                activeUiTrack.stop();
                activeUiTrack.release();
                activeUiTrack = null;
            }
        } catch (Exception ignored) { activeUiTrack = null; }
    }

    private void playSynthesizedUiTone(String preset, String eventKey, float volume) {
        if ("none".equals(preset)) return;
        String ev = blank(eventKey, "tap").toLowerCase();
        int evHash = Math.abs(ev.hashCode());
        int durMs = 75 + (evHash % 7) * 10; // 75ms - 135ms distinct envelope
        int sampleRate = 22050;
        if ("save".equals(ev) || "unlock".equals(ev) || "notify".equals(ev) || "ed_save".equals(ev)) durMs = 128;
        else if ("delete".equals(ev) || "error".equals(ev) || "lock".equals(ev)) durMs = 135;

        int numSamples = (sampleRate * durMs) / 1000;
        short[] samples = new short[numSamples];
        double[] scaleHz = {
            261.63, 293.66, 329.63, 349.23, 392.00, 440.00, 493.88,
            523.25, 587.33, 659.25, 698.46, 783.99, 880.00, 987.77,
            1046.50, 1174.66, 1318.51, 1396.91, 1567.98
        };
        double baseFreq = scaleHz[evHash % scaleHz.length];
        if ("delete".equals(ev) || "sel_delete".equals(ev)) baseFreq = 220.0;
        else if ("error".equals(ev)) baseFreq = 185.0;
        else if ("lock".equals(ev) || "ed_lock".equals(ev) || "badge_lock".equals(ev)) baseFreq = 311.13;
        else if ("unlock".equals(ev) || "notify".equals(ev)) baseFreq = 987.77;
        else if ("tap".equals(ev)) baseFreq = 587.33;

        int sweepMode = (evHash / 19) % 4; // 0: up fifth, 1: down fourth, 2: double-blip octave, 3: shimmer third
        int harmonicMode = (evHash / 7) % 3;
        double mult = "mechanical".equals(preset) ? 0.78 : ("soft".equals(preset) ? 0.90 : ("sci-fi".equals(preset) ? 1.28 : ("retro".equals(preset) ? 1.12 : 1.0)));
        double startF = baseFreq * mult;
        double endF = startF;
        if ("save".equals(ev) || "unlock".equals(ev) || "notify".equals(ev) || "ed_save".equals(ev) || sweepMode == 0) endF = startF * 1.498;
        else if ("delete".equals(ev) || "error".equals(ev) || sweepMode == 1) endF = Math.max(115.0, startF * 0.71);
        else if (sweepMode == 3) endF = startF * 1.25;

        double phase = 0.0;
        double phase2 = 0.0;
        for (int i = 0; i < numSamples; i++) {
            double p = (double) i / numSamples;
            double freq = startF + (endF - startF) * p;
            if (sweepMode == 2 && p >= 0.45) freq = startF * 1.50;
            phase += 2.0 * Math.PI * freq / sampleRate;
            phase2 += 2.0 * Math.PI * (freq * (harmonicMode == 2 ? 2.5 : 2.0)) / sampleRate;
            double wave;
            if ("retro".equals(preset)) {
                wave = (Math.sin(phase) >= 0 ? 0.58 : -0.58) + 0.16 * Math.sin(phase2);
            } else if ("mechanical".equals(preset)) {
                double tri = 2.0 * Math.abs(2.0 * ((phase / (2.0 * Math.PI)) % 1.0) - 1.0) - 1.0;
                wave = tri * 0.75 + 0.25 * Math.sin(phase2);
            } else if ("sci-fi".equals(preset)) {
                double saw = 2.0 * ((phase / (2.0 * Math.PI)) % 1.0) - 1.0;
                wave = saw * 0.55 + 0.35 * Math.sin(phase2);
            } else {
                wave = Math.sin(phase) * 0.78 + Math.sin(phase2) * (harmonicMode == 0 ? 0.22 : 0.14);
            }
            double attack = Math.min(1.0, i / 90.0);
            double env = Math.pow(1.0 - p, 1.45);
            if (sweepMode == 2 && p > 0.36 && p < 0.45) env *= 0.22;
            double amp = wave * attack * env * volume * 0.34;
            samples[i] = (short) Math.max(-32767, Math.min(32767, Math.round(amp * 32767.0)));
        }

        releaseActiveUiAudio();
        int byteLen = samples.length * 2;
        AudioTrack track;
        if (Build.VERSION.SDK_INT >= 21) {
            track = new AudioTrack(
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    byteLen,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE);
        } else {
            track = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, byteLen, AudioTrack.MODE_STATIC);
        }
        track.write(samples, 0, samples.length);
        activeUiTrack = track;
        track.play();
    }

    @JavascriptInterface
    public String adjustMediaVolume(final float deltaRatio) {
        try {
            AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return "{\"ok\":false}";
            int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            int next = Math.max(0, Math.min(max, Math.round(cur + deltaRatio * max)));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0);
            int pct = Math.round((next * 100f) / max);
            return new JSONObject().put("ok", true).put("percent", pct).put("current", next).put("max", max).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public int getMediaVolumePercent() {
        try {
            AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return 50;
            int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            return Math.round((am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f) / max);
        } catch (Exception e) {
            return 50;
        }
    }

    @JavascriptInterface
    public String openInAppVideoPlayer(final String sourceType, final String rawPath, final String mimeType, final String title) {
        try {
            final Intent it = new Intent(activity, NativeVideoPlayerActivity.class);
            String resolvedMime = (mimeType == null || mimeType.trim().isEmpty() || mimeType.trim().endsWith("/*"))
                    ? guessMimeFromName(blank(title, rawPath)) : mimeType.trim();
            if ("application/octet-stream".equalsIgnoreCase(resolvedMime) || resolvedMime.endsWith("/*")) resolvedMime = "video/mp4";
            it.putExtra(NativeVideoPlayerActivity.EXTRA_MIME, resolvedMime);
            it.putExtra(NativeVideoPlayerActivity.EXTRA_TITLE, blank(title, "Video"));
            if ("content".equals(sourceType) || (rawPath != null && rawPath.startsWith("content://"))) {
                Uri u = Uri.parse(rawPath);
                String local = tryResolveLocalFilePath(u);
                if (local != null) {
                    it.putExtra(NativeVideoPlayerActivity.EXTRA_PATH, local);
                } else {
                    it.setDataAndType(u, resolvedMime);
                    it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    it.putExtra(NativeVideoPlayerActivity.EXTRA_URI, rawPath);
                }
            } else if ("device".equals(sourceType)) {
                File f = resolveReadableDeviceFile(rawPath);
                if (f == null || !f.isFile()) throw new IllegalArgumentException("Video file not found.");
                it.putExtra(NativeVideoPlayerActivity.EXTRA_PATH, f.getAbsolutePath());
            } else {
                File seekable = resolveAttachmentToSeekableTemp(rawPath, extFromMimeStatic(resolvedMime, title));
                if (seekable != null && seekable.isFile()) {
                    it.putExtra(NativeVideoPlayerActivity.EXTRA_PATH, seekable.getAbsolutePath());
                } else {
                    File dev = resolveReadableDeviceFile(rawPath);
                    if (dev == null || !dev.isFile()) throw new IllegalArgumentException("Video source missing.");
                    it.putExtra(NativeVideoPlayerActivity.EXTRA_PATH, dev.getAbsolutePath());
                }
            }
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(it); }
            });
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String installHtmlPluginPackage(final String path, final String rawName) {
        try {
            String safePath = safeAttachmentPath(path);
            byte[] raw = WebAttachmentStorage.readPlainBytes(activity, safePath);
            String pluginId = "plg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            File plugRoot = new File(new File(activity.getFilesDir(), "plugins"), pluginId);
            plugRoot.mkdirs();
            String plugRootCanon = plugRoot.getCanonicalPath();
            String entryRel = "index.html";
            if (raw.length >= 4 && raw[0] == 'P' && raw[1] == 'K' && raw[2] == 3 && raw[3] == 4) {
                File tmp = File.createTempFile("usnplg-", ".zip", activity.getCacheDir());
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(raw);
                }
                try {
                    Map<String, byte[]> entries = ArchiveExporter.extractZipEntries(tmp, null);
                    String firstHtml = null;
                    String rootIndex = null;
                    for (Map.Entry<String, byte[]> en : entries.entrySet()) {
                        String key = en.getKey().replace("\\", "/");
                        if (key.endsWith("/") || key.contains("..")) continue;
                        File dst = new File(plugRoot, key).getCanonicalFile();
                        if (!dst.getPath().startsWith(plugRootCanon + File.separator)) continue;
                        File parent = dst.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        try (FileOutputStream efos = new FileOutputStream(dst)) {
                            efos.write(en.getValue());
                        }
                        String lk = key.toLowerCase();
                        if (lk.equals("index.html") || lk.equals("index.htm")) rootIndex = key;
                        else if (rootIndex == null && (lk.endsWith("/index.html") || lk.endsWith("/index.htm"))) rootIndex = key;
                        if (firstHtml == null && (lk.endsWith(".html") || lk.endsWith(".htm"))) firstHtml = key;
                    }
                    if (rootIndex != null) entryRel = rootIndex;
                    else if (firstHtml != null) entryRel = firstHtml;
                    else throw new IllegalArgumentException("ZIP plugin contains no .html entry.");
                } finally {
                    tmp.delete();
                }
            } else {
                File dst = new File(plugRoot, "index.html");
                try (FileOutputStream fos = new FileOutputStream(dst)) {
                    fos.write(raw);
                }
                entryRel = "index.html";
            }
            String disp = blank(rawName, "HTML5 Plugin").replaceAll("\\.(html?|zip)$", "");
            return new JSONObject()
                    .put("ok", true)
                    .put("id", pluginId)
                    .put("name", disp.isEmpty() ? "HTML5 Plugin" : disp)
                    .put("entryPath", entryRel)
                    .put("entryUrl", "https://appassets.androidplatform.net/plugin/" + pluginId + "/" + entryRel)
                    .toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String removeHtmlPluginPackage(final String pluginId) {
        try {
            String clean = pluginId == null ? "" : pluginId.replaceAll("[^a-zA-Z0-9_-]", "");
            if (!clean.isEmpty()) {
                File dir = new File(new File(activity.getFilesDir(), "plugins"), clean);
                deleteRec(dir);
            }
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    private static void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        File[] ch = f.listFiles();
        if (ch != null) for (File c : ch) deleteRec(c);
        f.delete();
    }

    // ---- File Manager Mode: Permissions, Volumes (Internal / External SD / OTG / Private) & Operations ----

    private File getPrivateFmRoot() {
        File r = new File(activity.getFilesDir(), "fm_private_vault");
        if (!r.exists()) r.mkdirs();
        return r;
    }

    private List<String> collectCanonicalRoots(boolean includeExternal) {
        List<String> roots = new ArrayList<>();
        try { roots.add(getPrivateFmRoot().getCanonicalPath()); } catch (Exception ignored) { }
        if (!includeExternal) return roots;
        try {
            File ext = Environment.getExternalStorageDirectory();
            if (ext != null && ext.exists()) {
                String cp = ext.getCanonicalPath();
                if (!roots.contains(cp)) roots.add(cp);
            }
        } catch (Exception ignored) { }
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                StorageManager sm = (StorageManager) activity.getSystemService(Context.STORAGE_SERVICE);
                if (sm != null) {
                    for (StorageVolume vol : sm.getStorageVolumes()) {
                        File dir = resolveVolumeDir(vol);
                        if (dir != null && dir.exists() && dir.isDirectory()) {
                            String cp = dir.getCanonicalPath();
                            if (!roots.contains(cp)) roots.add(cp);
                        }
                    }
                }
            } catch (Exception ignored) { }
        }
        String[] scanDirs = {"/storage", "/mnt/media_rw"};
        for (String sd : scanDirs) {
            File d = new File(sd);
            File[] kids = d.listFiles();
            if (kids == null) continue;
            for (File k : kids) {
                String n = k.getName();
                if ("emulated".equals(n) || "self".equals(n)) continue;
                if (k.isDirectory() && k.canRead() && k.listFiles() != null) {
                    try {
                        String cp = k.getCanonicalPath();
                        if (!roots.contains(cp)) roots.add(cp);
                    } catch (Exception ignored) { }
                }
            }
        }
        return roots;
    }

    @SuppressWarnings("deprecation")
    private File resolveVolumeDir(StorageVolume vol) {
        if (vol == null) return null;
        if (Build.VERSION.SDK_INT >= 30) {
            try { return vol.getDirectory(); } catch (Exception ignored) { }
        }
        try {
            java.lang.reflect.Method m = vol.getClass().getMethod("getPathFile");
            Object res = m.invoke(vol);
            if (res instanceof File) return (File) res;
        } catch (Exception ignored) { }
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                if (vol.isPrimary()) return Environment.getExternalStorageDirectory();
                String uuid = vol.getUuid();
                if (uuid != null && !uuid.isEmpty()) return new File("/storage/" + uuid);
            }
        } catch (Exception ignored) { }
        return null;
    }

    private File safeDevicePath(String rawPath, boolean allowPrivate, boolean requireAccess) throws Exception {
        if (rawPath == null || rawPath.trim().isEmpty()) throw new IllegalArgumentException("Empty path.");
        File f = new File(rawPath).getCanonicalFile();
        String cp = f.getPath();
        String privRoot = getPrivateFmRoot().getCanonicalPath();
        if (allowPrivate && (cp.equals(privRoot) || cp.startsWith(privRoot + File.separator))) return f;
        if (requireAccess && !activity.hasAllStorageAccess()) {
            throw new SecurityException("Storage permission required.");
        }
        List<String> roots = collectCanonicalRoots(true);
        for (String r : roots) {
            if (cp.equals(r) || cp.startsWith(r + File.separator)) return f;
        }
        throw new SecurityException("Path outside mounted storage volumes.");
    }

    File resolveReadableDeviceFile(String rawPath) {
        try {
            if (rawPath == null || rawPath.trim().isEmpty()) return null;
            File cand = new File(rawPath).getCanonicalFile();
            String cacheCanon = activity.getCacheDir().getCanonicalPath();
            String filesCanon = activity.getFilesDir().getCanonicalPath();
            String cp = cand.getPath();
            if (cp.startsWith(cacheCanon + File.separator) || cp.startsWith(filesCanon + File.separator)) {
                return cand.isFile() ? cand : null;
            }
            return safeDevicePath(rawPath, true, true);
        } catch (Exception e) {
            return null;
        }
    }

    @JavascriptInterface
    public boolean hasStorageAccess() {
        return activity.hasAllStorageAccess();
    }

    @JavascriptInterface
    public void requestStorageAccess() {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.requestAllStorageAccess(); }
        });
    }

    @JavascriptInterface
    public String getStorageVolumes() {
        try {
            boolean hasPerm = activity.hasAllStorageAccess();
            JSONArray vols = new JSONArray();
            List<String> seen = new ArrayList<>();
            File privDir = getPrivateFmRoot().getCanonicalFile();
            if (hasPerm) {
                File primary = Environment.getExternalStorageDirectory();
                if (primary != null && primary.exists()) {
                    String cp = primary.getCanonicalPath();
                    seen.add(cp);
                    vols.put(new JSONObject()
                            .put("id", "vol_internal")
                            .put("kind", "internal")
                            .put("name", "Internal Storage")
                            .put("path", cp)
                            .put("totalBytes", primary.getTotalSpace())
                            .put("freeBytes", primary.getUsableSpace())
                            .put("writable", primary.canWrite()));
                }
                if (Build.VERSION.SDK_INT >= 24) {
                    StorageManager sm = (StorageManager) activity.getSystemService(Context.STORAGE_SERVICE);
                    if (sm != null) {
                        for (StorageVolume vol : sm.getStorageVolumes()) {
                            File dir = resolveVolumeDir(vol);
                            if (dir == null || !dir.exists() || !dir.isDirectory()) continue;
                            String cp = dir.getCanonicalPath();
                            if (seen.contains(cp)) continue;
                            seen.add(cp);
                            String desc = "";
                            try { desc = vol.getDescription(activity); } catch (Exception ignored) { }
                            String low = (cp + " " + desc).toLowerCase();
                            boolean isOtg = low.contains("usb") || low.contains("otg");
                            vols.put(new JSONObject()
                                    .put("id", "vol_" + cp.hashCode())
                                    .put("kind", isOtg ? "otg" : "sdcard")
                                    .put("name", blank(desc, isOtg ? "USB OTG" : "External Storage"))
                                    .put("path", cp)
                                    .put("totalBytes", dir.getTotalSpace())
                                    .put("freeBytes", dir.getUsableSpace())
                                    .put("writable", dir.canWrite()));
                        }
                    }
                }
                String[] extraDirs = {"/storage", "/mnt/media_rw"};
                for (String sd : extraDirs) {
                    File[] kids = new File(sd).listFiles();
                    if (kids == null) continue;
                    for (File k : kids) {
                        String nm = k.getName();
                        if ("emulated".equals(nm) || "self".equals(nm) || !k.isDirectory() || !k.canRead() || k.listFiles() == null) continue;
                        String cp = k.getCanonicalPath();
                        if (seen.contains(cp)) continue;
                        seen.add(cp);
                        String low = (cp + " " + nm).toLowerCase();
                        boolean isOtg = low.contains("usb") || low.contains("otg") || sd.contains("media_rw");
                        vols.put(new JSONObject()
                                .put("id", "vol_" + cp.hashCode())
                                .put("kind", isOtg ? "otg" : "sdcard")
                                .put("name", (isOtg ? "USB / OTG · " : "External · ") + nm)
                                .put("path", cp)
                                .put("totalBytes", k.getTotalSpace())
                                .put("freeBytes", k.getUsableSpace())
                                .put("writable", k.canWrite()));
                    }
                }
            }
            return new JSONObject()
                    .put("ok", true)
                    .put("hasPermission", hasPerm)
                    .put("volumes", vols)
                    .put("privateRoot", privDir.getPath())
                    .toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String listDeviceDir(final String dirPath) {
        try {
            File dir = safeDevicePath(dirPath, true, true);
            if (!dir.isDirectory()) throw new IllegalArgumentException("Not a folder.");
            File[] kids = dir.listFiles();
            if (kids == null) throw new IllegalStateException("Cannot read directory (storage permission or media unavailable): " + dir.getPath());
            JSONArray entries = new JSONArray();
            for (File f : kids) {
                    String name = f.getName();
                    boolean isDir = f.isDirectory();
                    String ext = "";
                    int dot = name.lastIndexOf('.');
                    if (!isDir && dot > 0 && dot < name.length() - 1) ext = name.substring(dot + 1).toLowerCase();
                    entries.put(new JSONObject()
                            .put("name", name)
                            .put("path", f.getCanonicalPath())
                            .put("isDir", isDir)
                            .put("size", isDir ? 0L : f.length())
                            .put("updatedAt", f.lastModified())
                            .put("ext", ext)
                            .put("mimeType", isDir ? "inode/directory" : guessMimeFromName(name))
                            .put("hiddenDot", name.startsWith(".")));
            }
            return new JSONObject()
                    .put("ok", true)
                    .put("path", dir.getPath())
                    .put("name", dir.getName())
                    .put("parent", dir.getParent())
                    .put("entries", entries)
                    .toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String createDeviceFolder(final String parentPath, final String rawName) {
        try {
            File parent = safeDevicePath(parentPath, true, true);
            String clean = blank(rawName, "New Folder").replaceAll("[/\\\\:*?\"<>|]", "_").trim();
            File dst = new File(parent, clean).getCanonicalFile();
            if (!dst.getPath().startsWith(parent.getPath() + File.separator)) throw new SecurityException("Invalid name.");
            if (!dst.exists() && !dst.mkdirs()) throw new IllegalStateException("Could not create folder.");
            return new JSONObject().put("ok", true).put("path", dst.getPath()).put("name", dst.getName()).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String createDeviceTextFile(final String parentPath, final String rawName, final String content) {
        try {
            File parent = safeDevicePath(parentPath, true, true);
            String clean = blank(rawName, "untitled.txt").replaceAll("[/\\\\:*?\"<>|]", "_").trim();
            File dst = new File(parent, clean).getCanonicalFile();
            if (!dst.getPath().startsWith(parent.getPath() + File.separator)) throw new SecurityException("Invalid name.");
            try (FileOutputStream fos = new FileOutputStream(dst)) {
                fos.write((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            }
            return new JSONObject()
                    .put("ok", true)
                    .put("path", dst.getPath())
                    .put("name", dst.getName())
                    .put("size", dst.length())
                    .put("mimeType", guessMimeFromName(dst.getName()))
                    .toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String readDeviceTextFile(final String path) {
        try {
            if (path != null && path.startsWith("content://")) {
                return readTextPreviewFromUri(Uri.parse(path));
            }
            File f = safeDevicePath(path, true, true);
            if (!f.isFile()) throw new IllegalArgumentException("File not found.");
            try (FileInputStream fis = new FileInputStream(f)) {
                return readTextPreviewFromStream(fis, f.length());
            }
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String writeDeviceTextFile(final String path, final String text) {
        try {
            File f = safeDevicePath(path, true, true);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            }
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String renameDeviceEntry(final String path, final String newName) {
        try {
            File f = safeDevicePath(path, true, true);
            String clean = blank(newName, "").replaceAll("[/\\\\:*?\"<>|]", "_").trim();
            if (clean.isEmpty()) throw new IllegalArgumentException("Invalid name.");
            File parent = f.getParentFile();
            if (parent == null) throw new IllegalArgumentException("Cannot rename root volume.");
            File dst = new File(parent, clean).getCanonicalFile();
            if (dst.exists()) throw new IllegalStateException("A file or folder with that name already exists.");
            if (!f.renameTo(dst)) throw new IllegalStateException("Rename failed.");
            return new JSONObject().put("ok", true).put("path", dst.getPath()).put("name", dst.getName()).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String copyOrMoveDeviceEntry(final String srcPath, final String destDirPath, final boolean isMove) {
        try {
            File src = safeDevicePath(srcPath, true, true);
            File destDir = safeDevicePath(destDirPath, true, true);
            if (!destDir.isDirectory()) throw new IllegalArgumentException("Destination must be a folder.");
            File dst = new File(destDir, src.getName()).getCanonicalFile();
            if (dst.equals(src)) return new JSONObject().put("ok", true).put("path", dst.getPath()).toString();
            if (src.isDirectory() && (dst.getPath().equals(src.getPath()) || dst.getPath().startsWith(src.getPath() + File.separator))) {
                throw new IllegalArgumentException("Cannot copy/move a folder inside itself.");
            }
            if (isMove && src.renameTo(dst)) {
                return new JSONObject().put("ok", true).put("path", dst.getPath()).toString();
            }
            copyRecDevice(src, dst);
            if (isMove) deleteRec(src);
            return new JSONObject().put("ok", true).put("path", dst.getPath()).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    private static void copyRecDevice(File src, File dst) throws Exception {
        if (src.isDirectory()) {
            if (!dst.exists() && !dst.mkdirs()) throw new IllegalStateException("Cannot create target folder.");
            File[] kids = src.listFiles();
            if (kids != null) for (File k : kids) copyRecDevice(k, new File(dst, k.getName()));
        } else {
            File p = dst.getParentFile();
            if (p != null && !p.exists()) p.mkdirs();
            try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
        }
    }

    @JavascriptInterface
    public String deleteDeviceEntry(final String path) {
        try {
            File f = safeDevicePath(path, true, true);
            String cp = f.getCanonicalPath();
            for (String root : collectCanonicalRoots(true)) {
                if (cp.equals(root)) throw new SecurityException("Cannot delete a storage volume root.");
            }
            deleteRec(f);
            if (f.exists()) throw new IllegalStateException("Could not delete item.");
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String openDeviceFileExternal(final String path, final String mimeType) {
        try {
            if (path != null && path.startsWith("content://")) {
                return openAttachmentNamed(path, mimeType, "");
            }
            File f = safeDevicePath(path, true, true);
            if (!f.isFile()) throw new IllegalArgumentException("File not found.");
            Uri uri = NativeFileProvider.exposeDeviceFile(activity, f, true);
            String mime = blank(mimeType, guessMimeFromName(f.getName()));
            final Intent view = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try { view.putExtra(Intent.EXTRA_TITLE, f.getName()); } catch (Exception ignored) { }
            if (Build.VERSION.SDK_INT >= 16) view.setClipData(ClipData.newUri(activity.getContentResolver(), f.getName(), uri));
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(view, "Open with")); }
            });
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String shareDeviceFile(final String path, final String mimeType) {
        try {
            File f = safeDevicePath(path, true, true);
            if (!f.isFile()) throw new IllegalArgumentException("File not found.");
            Uri uri = NativeFileProvider.exposeDeviceFile(activity, f, false);
            String mime = blank(mimeType, guessMimeFromName(f.getName()));
            final Intent send = new Intent(Intent.ACTION_SEND)
                    .setType(mime)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, f.getName())
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= 16) {
                send.setClipData(ClipData.newUri(activity.getContentResolver(), f.getName(), uri));
            }
            activity.runOnUiThread(new Runnable() {
                @Override public void run() {
                    try { activity.startActivity(Intent.createChooser(send, "Share " + f.getName())); } catch (Exception ignored) { }
                }
            });
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String importAttachmentIntoDeviceDir(final String destDirPath, final String attPath, final String fileName) {
        try {
            File destDir = safeDevicePath(destDirPath, true, true);
            if (!destDir.isDirectory()) throw new IllegalArgumentException("Target directory missing.");
            String safeAtt = safeAttachmentPath(attPath);
            byte[] raw = WebAttachmentStorage.readPlainBytes(activity, safeAtt);
            String clean = blank(fileName, new File(safeAtt).getName()).replaceAll("[/\\\\:*?\"<>|]", "_");
            File dst = new File(destDir, clean).getCanonicalFile();
            try (FileOutputStream fos = new FileOutputStream(dst)) {
                fos.write(raw);
            }
            return new JSONObject().put("ok", true).put("path", dst.getPath()).put("name", dst.getName()).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String importDeviceFileToApp(final String srcPath) {
        try {
            File f = safeDevicePath(srcPath, true, true);
            if (!f.isFile()) throw new IllegalArgumentException("File not found.");
            byte[] raw = readFileBytesLimited(f);
            String attPath = WebAttachmentStorage.saveBytes(activity, raw, "fm-import");
            String mime = guessMimeFromName(f.getName());
            return new JSONObject().put("ok", true).put("path", attPath).put("name", f.getName())
                    .put("mimeType", mime).put("size", raw.length).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    private File resolveSourceArchiveToTemp(String sourceType, String sourcePath, StringBuilder nameOut) throws Exception {
        if ("content".equals(sourceType) || (sourcePath != null && sourcePath.startsWith("content://"))) {
            Uri u = Uri.parse(sourcePath);
            String nm = blank(queryDisplayName(u), "archive.zip");
            nameOut.append(nm);
            File tmp = File.createTempFile("usn-unarch-", "-" + nm.replaceAll("[^a-zA-Z0-9._-]", "_"), activity.getCacheDir());
            try (InputStream in = activity.getContentResolver().openInputStream(u);
                 FileOutputStream fos = new FileOutputStream(tmp)) {
                if (in == null) throw new IllegalArgumentException("Cannot open content archive.");
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) >= 0) if (n > 0) fos.write(buf, 0, n);
            }
            return tmp;
        }
        if ("device".equals(sourceType)) {
            File dev = safeDevicePath(sourcePath, true, true);
            if (!dev.isFile()) throw new IllegalArgumentException("Archive file not found.");
            nameOut.append(dev.getName());
            return dev;
        }
        String safeAtt = safeAttachmentPath(sourcePath);
        String nm = new File(safeAtt).getName();
        nameOut.append(nm);
        File tmp = File.createTempFile("usn-unarch-", "-" + nm.replaceAll("[^a-zA-Z0-9._-]", "_"), activity.getCacheDir());
        try (InputStream in = WebAttachmentStorage.openPlainStream(activity, safeAtt);
             FileOutputStream fos = new FileOutputStream(tmp)) {
            byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) if (n > 0) fos.write(buf, 0, n);
        }
        return tmp;
    }

    private static Map<String, byte[]> readArchiveMap(File archiveFile, String displayName, char[] password) throws Exception {
        String lower = blank(displayName, archiveFile.getName()).toLowerCase();
        Map<String, byte[]> out = new LinkedHashMap<>();
        if (lower.endsWith(".7z")) {
            try (SevenZFile archive = (password == null || password.length == 0)
                    ? new SevenZFile(archiveFile) : new SevenZFile(archiveFile, password)) {
                SevenZArchiveEntry entry;
                while ((entry = archive.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[16 * 1024];
                    int c;
                    while ((c = archive.read(buf)) >= 0) if (c > 0) baos.write(buf, 0, c);
                    out.put(entry.getName(), baos.toByteArray());
                }
            }
            return out;
        }
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar")) {
            boolean gz = lower.endsWith(".gz") || lower.endsWith(".tgz");
            try (InputStream fis = new BufferedInputStream(new FileInputStream(archiveFile));
                 InputStream uncomp = gz ? new GZIPInputStream(fis) : fis;
                 TarArchiveInputStream tis = new TarArchiveInputStream(uncomp)) {
                TarArchiveEntry entry;
                while ((entry = tis.getNextTarEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[16 * 1024];
                    int c;
                    while ((c = tis.read(buf)) >= 0) if (c > 0) baos.write(buf, 0, c);
                    out.put(entry.getName(), baos.toByteArray());
                }
            }
            return out;
        }
        if (lower.endsWith(".gz")) {
            try (GZIPInputStream gis = new GZIPInputStream(new FileInputStream(archiveFile))) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                int c;
                while ((c = gis.read(buf)) >= 0) if (c > 0) baos.write(buf, 0, c);
                String stripped = displayName.replaceAll("(?i)\\.gz$", "");
                out.put(stripped.isEmpty() ? "extracted.bin" : stripped, baos.toByteArray());
            }
            return out;
        }
        return ArchiveExporter.extractZipEntries(archiveFile, password);
    }

    private static String normalizeArchiveRelPath(String rawPath) {
        if (rawPath == null) return "";
        String norm = rawPath.replace('\\', '/').replaceAll("^/+", "");
        String[] parts = norm.split("/");
        List<String> clean = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) continue;
            clean.add(part.replaceAll("[:*?\"<>|\\p{Cntrl}]+", "_"));
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < clean.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(clean.get(i));
        }
        return sb.toString();
    }

    @JavascriptInterface
    public String extractArchiveToDeviceDir(final String sourceType, final String sourcePath, final String archiveName, final String destDirPath, final String password) {
        File tmpRef = null;
        try {
            File destRoot = safeDevicePath(destDirPath, true, true).getCanonicalFile();
            if (!destRoot.isDirectory()) throw new IllegalArgumentException("Destination folder not found.");
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();
            Map<String, byte[]> entries = readArchiveMap(srcFile, useName, pw);
            String rootPrefix = destRoot.getPath() + File.separator;
            int cnt = 0;
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                String rel = normalizeArchiveRelPath(e.getKey());
                if (rel.isEmpty()) continue;
                File outFile = new File(destRoot, rel).getCanonicalFile();
                if (!outFile.getPath().startsWith(rootPrefix)) continue;
                File parent = outFile.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(outFile)) { fos.write(e.getValue()); }
                cnt++;
            }
            return new JSONObject().put("ok", true).put("count", cnt).toString();
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "Archive extraction failed." : e.getMessage();
            boolean needPw = msg.toLowerCase().contains("password") || msg.toLowerCase().contains("encrypted");
            try { return new JSONObject().put("ok", false).put("needPassword", needPw).put("error", msg).toString(); }
            catch (Exception ignored) { return errorJson(e); }
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    @JavascriptInterface
    public String extractArchiveToAppAttachments(final String sourceType, final String sourcePath, final String archiveName, final String password) {
        File tmpRef = null;
        try {
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();
            Map<String, byte[]> entries = readArchiveMap(srcFile, useName, pw);
            JSONArray arr = new JSONArray();
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                String rel = normalizeArchiveRelPath(e.getKey());
                if (rel.isEmpty()) continue;
                String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                if (baseName.isEmpty()) continue;
                byte[] data = e.getValue();
                String stored = WebAttachmentStorage.saveBytes(activity, data, "extracted-file");
                arr.put(new JSONObject().put("relPath", rel).put("name", baseName)
                        .put("path", stored).put("mimeType", guessMimeFromName(baseName))
                        .put("size", data.length));
            }
            return new JSONObject().put("ok", true).put("count", arr.length()).put("entries", arr).toString();
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "Archive extraction failed." : e.getMessage();
            boolean needPw = msg.toLowerCase().contains("password") || msg.toLowerCase().contains("encrypted");
            try { return new JSONObject().put("ok", false).put("needPassword", needPw).put("error", msg).toString(); }
            catch (Exception ignored) { return errorJson(e); }
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    @JavascriptInterface
    public void copyOrMoveDeviceBatchAsync(final String pathsJson, final String destDirPath, final boolean isMove, final String taskId) {
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                long t0 = System.currentTimeMillis();
                String opLabel = isMove ? "Moving" : "Copying";
                int okCnt = 0;
                String lastErr = "";
                try {
                    File destDir = safeDevicePath(destDirPath, true, true);
                    if (!destDir.isDirectory()) throw new IllegalArgumentException("Destination must be a folder.");
                    JSONArray arr = new JSONArray(pathsJson == null ? "[]" : pathsJson);
                    int total = arr.length();
                    for (int i = 0; i < total; i++) {
                        String srcP = arr.optString(i, "");
                        String baseName = new File(srcP).getName();
                        emitTransferProgress(taskId, opLabel, baseName, i, Math.max(1, total), System.currentTimeMillis() - t0);
                        String resStr = copyOrMoveDeviceEntry(srcP, destDirPath, isMove);
                        JSONObject r = new JSONObject(resStr);
                        if (r.optBoolean("ok", false)) okCnt++;
                        else lastErr = r.optString("error", "Copy/Move failed");
                    }
                    long elapsed = Math.max(1L, System.currentTimeMillis() - t0);
                    JSONObject extra = new JSONObject().put("count", okCnt).put("destDir", destDirPath).put("isMove", isMove);
                    if (okCnt == total && lastErr.isEmpty()) {
                        emitTransferDone(taskId, true, isMove ? "Move" : "Copy", okCnt + " item(s) → " + destDir.getName(), elapsed, "", extra);
                    } else if (okCnt > 0) {
                        emitTransferDone(taskId, false, isMove ? "Move" : "Copy", okCnt + "/" + total + " done", elapsed, lastErr, extra);
                    } else {
                        emitTransferDone(taskId, false, isMove ? "Move" : "Copy", "", elapsed, blank(lastErr, "Transfer failed"), extra);
                    }
                } catch (Exception e) {
                    long elapsed = Math.max(1L, System.currentTimeMillis() - t0);
                    emitTransferDone(taskId, false, isMove ? "Move" : "Copy", "", elapsed, blank(e.getMessage(), "Transfer failed"), null);
                }
            }
        });
    }

    @JavascriptInterface
    public void extractArchiveAsync(final String archivesJson, final String destMode, final String destDirPath, final String password, final String taskId) {
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                long t0 = System.currentTimeMillis();
                String opLabel = "Unarchiving";
                File tmpRef = null;
                try {
                    JSONArray reqArr = new JSONArray(archivesJson == null ? "[]" : archivesJson);
                    int arcTotal = reqArr.length();
                    if (arcTotal == 0) throw new IllegalArgumentException("No archives selected.");
                    boolean toDevice = "device".equals(destMode);
                    File destRoot = null;
                    String rootPrefix = "";
                    if (toDevice) {
                        destRoot = safeDevicePath(destDirPath, true, true).getCanonicalFile();
                        if (!destRoot.isDirectory()) throw new IllegalArgumentException("Destination folder not found.");
                        rootPrefix = destRoot.getPath() + File.separator;
                    }
                    char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();
                    JSONArray allExtracted = new JSONArray();
                    int totalFiles = 0;

                    for (int ai = 0; ai < arcTotal; ai++) {
                        JSONObject arcObj = reqArr.getJSONObject(ai);
                        String sType = arcObj.optString("sourceType", "attachment");
                        String sPath = arcObj.optString("path", "");
                        String aName = arcObj.optString("name", "");
                        emitTransferProgress(taskId, opLabel, blank(aName, "Reading archive..."), ai, Math.max(1, arcTotal), System.currentTimeMillis() - t0);
                        StringBuilder nmBuf = new StringBuilder();
                        File srcFile = resolveSourceArchiveToTemp(sType, sPath, nmBuf);
                        tmpRef = "device".equals(sType) ? null : srcFile;
                        String useName = blank(aName, nmBuf.toString());
                        Map<String, byte[]> entries = readArchiveMap(srcFile, useName, pw);
                        if (tmpRef != null) { tmpRef.delete(); tmpRef = null; }
                        int nEntries = Math.max(1, entries.size()), eIdx = 0;
                        JSONArray entryArr = new JSONArray();
                        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                            String rel = normalizeArchiveRelPath(e.getKey());
                            eIdx++;
                            if (rel.isEmpty()) continue;
                            String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                            emitTransferProgress(taskId, opLabel, baseName, eIdx, nEntries, System.currentTimeMillis() - t0);
                            if (toDevice) {
                                File outFile = new File(destRoot, rel).getCanonicalFile();
                                if (!outFile.getPath().startsWith(rootPrefix)) continue;
                                File parent = outFile.getParentFile();
                                if (parent != null && !parent.exists()) parent.mkdirs();
                                try (FileOutputStream fos = new FileOutputStream(outFile)) { fos.write(e.getValue()); }
                            } else {
                                if (baseName.isEmpty()) continue;
                                byte[] data = e.getValue();
                                String stored = WebAttachmentStorage.saveBytes(activity, data, "extracted-file");
                                entryArr.put(new JSONObject().put("relPath", rel).put("name", baseName)
                                        .put("path", stored).put("mimeType", guessMimeFromName(baseName))
                                        .put("size", data.length));
                            }
                            totalFiles++;
                        }
                        if (!toDevice) {
                            allExtracted.put(new JSONObject().put("archiveName", useName).put("entries", entryArr));
                        }
                    }
                    long elapsed = Math.max(1L, System.currentTimeMillis() - t0);
                    JSONObject extra = new JSONObject()
                            .put("destMode", destMode)
                            .put("destDir", blank(destDirPath, ""))
                            .put("extractedCount", totalFiles)
                            .put("batches", allExtracted);
                    String sum = totalFiles + " file(s) extracted" + (toDevice && destRoot != null ? (" → " + destRoot.getName()) : "");
                    emitTransferDone(taskId, true, "Unarchive", sum, elapsed, "", extra);
                } catch (Exception e) {
                    if (tmpRef != null) tmpRef.delete();
                    long elapsed = Math.max(1L, System.currentTimeMillis() - t0);
                    String msg = e.getMessage() == null ? "Archive extraction failed." : e.getMessage();
                    boolean needPw = msg.toLowerCase().contains("password") || msg.toLowerCase().contains("encrypted");
                    try {
                        JSONObject extra = new JSONObject().put("needPassword", needPw).put("archivesJson", archivesJson).put("destMode", destMode).put("destDir", blank(destDirPath, ""));
                        emitTransferDone(taskId, false, "Unarchive", "", elapsed, msg, extra);
                    } catch (Exception ignored) { }
                }
            }
        });
    }

    @JavascriptInterface
    public String listArchiveEntries(final String sourceType, final String sourcePath, final String archiveName, final String password) {
        File tmpRef = null;
        try {
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            String lower = blank(useName, srcFile.getName()).toLowerCase();
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();
            JSONArray arr = new JSONArray();
            boolean writableZip = false;
            if (lower.endsWith(".7z")) {
                boolean hasEncrypted7z = false;
                String smallest7zEnc = "";
                long smallest7zSize = Long.MAX_VALUE;
                try (SevenZFile archive = (pw == null) ? new SevenZFile(srcFile) : new SevenZFile(srcFile, pw)) {
                    SevenZArchiveEntry e;
                    while ((e = archive.getNextEntry()) != null) {
                        if (e.isDirectory()) continue;
                        String rel = normalizeArchiveRelPath(e.getName());
                        if (rel.isEmpty()) continue;
                        boolean entryEnc = false;
                        try {
                            if (e.getContentMethods() != null) {
                                for (org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration mc : e.getContentMethods()) {
                                    if (mc != null && org.apache.commons.compress.archivers.sevenz.SevenZMethod.AES256SHA256.equals(mc.getMethod())) {
                                        entryEnc = true;
                                        break;
                                    }
                                }
                            }
                        } catch (Exception ignored) { }
                        if (entryEnc) {
                            hasEncrypted7z = true;
                            long es = Math.max(0L, e.getSize());
                            if (smallest7zEnc.isEmpty() || (es > 0 && es < smallest7zSize)) {
                                smallest7zEnc = rel;
                                smallest7zSize = es;
                            }
                        }
                        String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                        arr.put(new JSONObject().put("relPath", rel).put("name", baseName)
                                .put("size", Math.max(0L, e.getSize()))
                                .put("compressedSize", -1L)
                                .put("crc", e.getHasCrc() ? String.format("%08X", e.getCrcValue()) : "")
                                .put("method", entryEnc ? "7z-AES" : "7z")
                                .put("encrypted", entryEnc)
                                .put("modifiedAt", e.getHasLastModifiedDate() ? e.getLastModifiedDate().getTime() : 0L)
                                .put("isDir", false).put("mimeType", guessMimeFromName(baseName)));
                    }
                }
                if (hasEncrypted7z) {
                    if (pw == null || pw.length == 0) {
                        return new JSONObject().put("ok", false).put("needPassword", true)
                                .put("error", "This 7z archive is password-protected. Enter password to inspect.").toString();
                    }
                    if (!smallest7zEnc.isEmpty()) {
                        try (SevenZFile chk = new SevenZFile(srcFile, pw)) {
                            SevenZArchiveEntry ce;
                            byte[] probe = new byte[4096];
                            while ((ce = chk.getNextEntry()) != null) {
                                if (ce.isDirectory()) continue;
                                if (smallest7zEnc.equals(normalizeArchiveRelPath(ce.getName()))) {
                                    while (chk.read(probe) > 0) { /* verify stream & CRC if small, or at least header+key */ break; }
                                    break;
                                }
                            }
                        } catch (Exception err7z) {
                            return new JSONObject().put("ok", false).put("needPassword", true)
                                    .put("error", "Incorrect 7z password.").toString();
                        }
                    }
                }
            } else if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar")) {
                boolean gz = lower.endsWith(".gz") || lower.endsWith(".tgz");
                try (InputStream fis = new BufferedInputStream(new FileInputStream(srcFile));
                     InputStream uncomp = gz ? new GZIPInputStream(fis) : fis;
                     TarArchiveInputStream tis = new TarArchiveInputStream(uncomp)) {
                    TarArchiveEntry e;
                    while ((e = tis.getNextTarEntry()) != null) {
                        if (e.isDirectory()) continue;
                        String rel = normalizeArchiveRelPath(e.getName());
                        if (rel.isEmpty()) continue;
                        String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                        arr.put(new JSONObject().put("relPath", rel).put("name", baseName)
                                .put("size", Math.max(0L, e.getSize()))
                                .put("compressedSize", Math.max(0L, e.getSize()))
                                .put("crc", "")
                                .put("method", gz ? "TAR.GZ" : "TAR")
                                .put("modifiedAt", e.getModTime() != null ? e.getModTime().getTime() : 0L)
                                .put("isDir", false).put("mimeType", guessMimeFromName(baseName)));
                    }
                }
            } else if (lower.endsWith(".gz")) {
                String stripped = useName.replaceAll("(?i)\\.gz$", "");
                if (stripped.isEmpty()) stripped = "extracted.bin";
                arr.put(new JSONObject().put("relPath", stripped).put("name", stripped)
                        .put("size", srcFile.length()).put("compressedSize", srcFile.length())
                        .put("crc", "").put("method", "GZIP").put("modifiedAt", srcFile.lastModified())
                        .put("isDir", false).put("mimeType", guessMimeFromName(stripped)));
            } else {
                boolean hasEncryptedEntry = false;
                String smallestEncRel = "";
                long smallestEncSize = Long.MAX_VALUE;
                try (org.apache.commons.compress.archivers.zip.ZipFile zf = new org.apache.commons.compress.archivers.zip.ZipFile(srcFile)) {
                    Enumeration<org.apache.commons.compress.archivers.zip.ZipArchiveEntry> en = zf.getEntries();
                    while (en.hasMoreElements()) {
                        org.apache.commons.compress.archivers.zip.ZipArchiveEntry ze = en.nextElement();
                        if (ze.isDirectory()) continue;
                        String rel = normalizeArchiveRelPath(ze.getName());
                        if (rel.isEmpty()) continue;
                        if (ze.getGeneralPurposeBit().usesEncryption()) {
                            hasEncryptedEntry = true;
                            long esz = Math.max(0L, ze.getCompressedSize() >= 0 ? ze.getCompressedSize() : ze.getSize());
                            if (smallestEncRel.isEmpty() || esz < smallestEncSize) {
                                smallestEncRel = ze.getName().replace('\\', '/').replaceAll("^/+", "");
                                smallestEncSize = esz;
                            }
                        }
                        String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                        String mStr = ze.getMethod() == ZipEntry.STORED ? "Store" : (ze.getMethod() == 99 ? "AES" : "Deflate");
                        arr.put(new JSONObject().put("relPath", rel).put("name", baseName)
                                .put("size", Math.max(0L, ze.getSize()))
                                .put("compressedSize", Math.max(0L, ze.getCompressedSize()))
                                .put("crc", ze.getCrc() >= 0 ? String.format("%08X", ze.getCrc()) : "")
                                .put("method", mStr)
                                .put("modifiedAt", ze.getTime() > 0 ? ze.getTime() : 0L)
                                .put("encrypted", ze.getGeneralPurposeBit().usesEncryption())
                                .put("isDir", false).put("mimeType", guessMimeFromName(baseName)));
                    }
                }
                if (hasEncryptedEntry) {
                    if (pw == null || pw.length == 0) {
                        return new JSONObject().put("ok", false).put("needPassword", true)
                                .put("error", "This archive is password-protected. Enter password to inspect.").toString();
                    }
                    if (!smallestEncRel.isEmpty()) {
                        ArchiveExporter.verifyZipEntryPassword(srcFile, smallestEncRel, pw);
                    }
                }
                writableZip = !hasEncryptedEntry && ("device".equals(sourceType) || "attachment".equals(sourceType));
            }
            return new JSONObject().put("ok", true).put("archiveName", useName)
                    .put("archiveSize", srcFile.length()).put("writableZip", writableZip)
                    .put("count", arr.length()).put("entries", arr).toString();
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "Could not read archive." : e.getMessage();
            String lowMsg = msg.toLowerCase(java.util.Locale.ROOT);
            boolean needPw = lowMsg.contains("password") || lowMsg.contains("encrypted")
                    || e.getClass().getSimpleName().contains("PasswordRequired");
            if (needPw && e.getClass().getSimpleName().contains("PasswordRequired")) {
                msg = "This archive is password-protected. Enter password to inspect.";
            }
            try { return new JSONObject().put("ok", false).put("needPassword", needPw).put("error", msg).toString(); }
            catch (Exception ignored) { return errorJson(e); }
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    @JavascriptInterface
    public String testArchiveIntegrity(final String sourceType, final String sourcePath, final String archiveName, final String password) {
        File tmpRef = null;
        try {
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();
            Map<String, byte[]> map = readArchiveMap(srcFile, useName, pw);
            long totalBytes = 0L;
            for (byte[] v : map.values()) totalBytes += (v == null ? 0L : v.length);
            return new JSONObject().put("ok", true).put("verifiedCount", map.size()).put("totalBytes", totalBytes).toString();
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "Integrity check failed." : e.getMessage();
            boolean needPw = msg.toLowerCase().contains("password") || msg.toLowerCase().contains("encrypted");
            try { return new JSONObject().put("ok", false).put("needPassword", needPw).put("error", msg).toString(); }
            catch (Exception ignored) { return errorJson(e); }
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    @JavascriptInterface
    public String extractArchiveBatch(final String sourceType, final String sourcePath, final String archiveName,
                                      final String relPathsJson, final String destMode, final String destDirPath, final String password) {
        File tmpRef = null;
        try {
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();

            JSONArray reqArr = new JSONArray(relPathsJson == null ? "[]" : relPathsJson);
            java.util.List<String> wantPaths = new ArrayList<>();
            java.util.List<String> wantPrefixes = new ArrayList<>();
            for (int i = 0; i < reqArr.length(); i++) {
                String p = normalizeArchiveRelPath(reqArr.optString(i, ""));
                if (p.isEmpty()) continue;
                wantPaths.add(p);
                wantPrefixes.add(p + "/");
            }

            Map<String, byte[]> allMap = readArchiveMap(srcFile, useName, pw);
            boolean toDevice = "device".equals(destMode);
            File destRoot = toDevice ? safeDevicePath(destDirPath, true, true) : null;
            if (toDevice && (destRoot == null || !destRoot.isDirectory())) throw new IllegalArgumentException("Target folder unavailable.");
            String rootPrefix = toDevice ? (destRoot.getCanonicalPath() + File.separator) : "";

            JSONArray extractedArr = new JSONArray();
            int count = 0;
            for (Map.Entry<String, byte[]> e : allMap.entrySet()) {
                String rel = normalizeArchiveRelPath(e.getKey());
                if (rel.isEmpty()) continue;
                boolean hit = wantPaths.isEmpty() || wantPaths.contains(rel);
                if (!hit) {
                    for (String pfx : wantPrefixes) if (rel.startsWith(pfx)) { hit = true; break; }
                }
                if (!hit) continue;
                byte[] data = e.getValue();
                if (data == null) continue;
                String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                if (baseName.isEmpty()) continue;
                if (toDevice) {
                    File outFile = new File(destRoot, rel).getCanonicalFile();
                    if (!outFile.getPath().startsWith(rootPrefix)) continue;
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(outFile)) { fos.write(data); }
                    extractedArr.put(new JSONObject().put("relPath", rel).put("name", baseName).put("path", outFile.getAbsolutePath()).put("size", data.length));
                } else {
                    String stored = WebAttachmentStorage.saveBytes(activity, data, "extracted-file");
                    extractedArr.put(new JSONObject().put("relPath", rel).put("name", baseName)
                            .put("path", stored).put("mimeType", guessMimeFromName(baseName)).put("size", data.length));
                }
                count++;
            }
            return new JSONObject().put("ok", true).put("count", count).put("entries", extractedArr).toString();
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "Archive extraction failed." : e.getMessage();
            boolean needPw = msg.toLowerCase().contains("password") || msg.toLowerCase().contains("encrypted");
            try { return new JSONObject().put("ok", false).put("needPassword", needPw).put("error", msg).toString(); }
            catch (Exception ignored) { return errorJson(e); }
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    @JavascriptInterface
    public String modifyZipArchiveEntries(final String sourceType, final String sourcePath, final String archiveName, final String opJson, final String password) {
        File tmpRef = null;
        try {
            if (!"device".equals(sourceType) && !"attachment".equals(sourceType)) {
                throw new IllegalArgumentException("Only device or workspace ZIP archives can be modified directly.");
            }
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            if (!useName.toLowerCase().endsWith(".zip") && !srcFile.getName().toLowerCase().endsWith(".zip")) {
                throw new IllegalArgumentException("In-place editing supports .zip archives.");
            }
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();
            Map<String, byte[]> entries = readArchiveMap(srcFile, useName, pw);
            Map<String, byte[]> nextMap = new LinkedHashMap<>();
            for (Map.Entry<String, byte[]> en : entries.entrySet()) {
                String nRel = normalizeArchiveRelPath(en.getKey());
                if (!nRel.isEmpty() && en.getValue() != null) nextMap.put(nRel, en.getValue());
            }

            JSONObject op = new JSONObject(opJson == null ? "{}" : opJson);
            String action = op.optString("action", "");
            if ("delete".equals(action)) {
                JSONArray delArr = op.optJSONArray("relPaths");
                if (delArr != null) {
                    for (int i = 0; i < delArr.length(); i++) {
                        String tgt = normalizeArchiveRelPath(delArr.optString(i, ""));
                        if (tgt.isEmpty()) continue;
                        nextMap.remove(tgt);
                        String pfx = tgt + "/";
                        Iterator<String> it = nextMap.keySet().iterator();
                        while (it.hasNext()) if (it.next().startsWith(pfx)) it.remove();
                    }
                }
            } else if ("rename".equals(action)) {
                String oldRel = normalizeArchiveRelPath(op.optString("oldRelPath", ""));
                String newRel = normalizeArchiveRelPath(op.optString("newRelPath", ""));
                if (oldRel.isEmpty() || newRel.isEmpty()) throw new IllegalArgumentException("Invalid entry path.");
                if (nextMap.containsKey(oldRel)) {
                    byte[] data = nextMap.remove(oldRel);
                    nextMap.put(newRel, data);
                } else {
                    String oldPfx = oldRel + "/", newPfx = newRel + "/";
                    Map<String, byte[]> moved = new LinkedHashMap<>();
                    Iterator<Map.Entry<String, byte[]>> it = nextMap.entrySet().iterator();
                    while (it.hasNext()) {
                        Map.Entry<String, byte[]> en = it.next();
                        if (en.getKey().startsWith(oldPfx)) {
                            moved.put(newPfx + en.getKey().substring(oldPfx.length()), en.getValue());
                            it.remove();
                        }
                    }
                    nextMap.putAll(moved);
                }
            } else if ("add".equals(action)) {
                String destDir = normalizeArchiveRelPath(op.optString("destDir", ""));
                String pfx = destDir.isEmpty() ? "" : (destDir + "/");
                JSONArray items = op.optJSONArray("items");
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject it = items.optJSONObject(i);
                        if (it == null) continue;
                        String itemKind = it.optString("kind", "attachment");
                        String nm = normalizeArchiveRelPath(it.optString("name", "file"));
                        if (nm.isEmpty()) nm = "file";
                        if ("text".equals(itemKind)) {
                            nextMap.put(pfx + nm, it.optString("text", "").getBytes(StandardCharsets.UTF_8));
                        } else if ("device".equals(itemKind)) {
                            File df = resolveReadableDeviceFile(it.optString("path", ""));
                            if (df != null && df.isFile()) {
                                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                                try (FileInputStream fis = new FileInputStream(df)) {
                                    byte[] b = new byte[16 * 1024]; int n;
                                    while ((n = fis.read(b)) > 0) baos.write(b, 0, n);
                                }
                                nextMap.put(pfx + nm, baos.toByteArray());
                            }
                        } else {
                            byte[] rawAtt = WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(it.optString("path", "")));
                            nextMap.put(pfx + nm, rawAtt);
                        }
                    }
                }
            } else {
                throw new IllegalArgumentException("Unsupported archive operation.");
            }

            File outZip = File.createTempFile("usn-zip-edit-", ".zip", activity.getCacheDir());
            try {
                try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outZip))) {
                    for (Map.Entry<String, byte[]> en : nextMap.entrySet()) {
                        ZipEntry ze = new ZipEntry(en.getKey());
                        zos.putNextEntry(ze);
                        zos.write(en.getValue());
                        zos.closeEntry();
                    }
                }
                if ("device".equals(sourceType)) {
                    File origDev = safeDevicePath(sourcePath, true, true);
                    copyRecDevice(outZip, origDev);
                    return new JSONObject().put("ok", true).put("path", origDev.getAbsolutePath()).put("count", nextMap.size()).toString();
                } else {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    try (FileInputStream fis = new FileInputStream(outZip)) {
                        byte[] b = new byte[16 * 1024]; int n;
                        while ((n = fis.read(b)) > 0) baos.write(b, 0, n);
                    }
                    String newAttPath = WebAttachmentStorage.saveBytes(activity, baos.toByteArray(), "edited-zip");
                    return new JSONObject().put("ok", true).put("path", newAttPath).put("count", nextMap.size()).toString();
                }
            } finally {
                outZip.delete();
            }
        } catch (Exception e) {
            return errorJson(e);
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    private static byte[] extractSingleArchiveEntry(File archiveFile, String displayName, String targetRel, char[] password) throws Exception {
        String lower = blank(displayName, archiveFile.getName()).toLowerCase();
        if (lower.endsWith(".7z")) {
            try (SevenZFile archive = (password == null || password.length == 0)
                    ? new SevenZFile(archiveFile) : new SevenZFile(archiveFile, password)) {
                SevenZArchiveEntry entry;
                while ((entry = archive.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    if (!targetRel.equals(normalizeArchiveRelPath(entry.getName()))) continue;
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[16 * 1024];
                    int c;
                    while ((c = archive.read(buf)) >= 0) if (c > 0) baos.write(buf, 0, c);
                    return baos.toByteArray();
                }
            }
            throw new IllegalArgumentException("Entry not found inside 7z archive.");
        }
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar")) {
            boolean gz = lower.endsWith(".gz") || lower.endsWith(".tgz");
            try (InputStream fis = new BufferedInputStream(new FileInputStream(archiveFile));
                 InputStream uncomp = gz ? new GZIPInputStream(fis) : fis;
                 TarArchiveInputStream tis = new TarArchiveInputStream(uncomp)) {
                TarArchiveEntry entry;
                while ((entry = tis.getNextTarEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    if (!targetRel.equals(normalizeArchiveRelPath(entry.getName()))) continue;
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[16 * 1024];
                    int c;
                    while ((c = tis.read(buf)) >= 0) if (c > 0) baos.write(buf, 0, c);
                    return baos.toByteArray();
                }
            }
            throw new IllegalArgumentException("Entry not found inside TAR archive.");
        }
        if (lower.endsWith(".gz")) {
            try (GZIPInputStream gis = new GZIPInputStream(new FileInputStream(archiveFile))) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                int c;
                while ((c = gis.read(buf)) >= 0) if (c > 0) baos.write(buf, 0, c);
                return baos.toByteArray();
            }
        }
        return ArchiveExporter.extractSingleZipEntry(archiveFile, targetRel, password);
    }

    @JavascriptInterface
    public String extractArchiveEntryForView(final String sourceType, final String sourcePath, final String archiveName, final String entryRelPath, final String password) {
        File tmpRef = null;
        try {
            String targetRel = normalizeArchiveRelPath(entryRelPath);
            if (targetRel.isEmpty()) throw new IllegalArgumentException("Entry path missing.");
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();
            byte[] hit = extractSingleArchiveEntry(srcFile, useName, targetRel, pw);
            if (hit == null) throw new IllegalArgumentException("Entry not found inside archive.");
            String baseName = targetRel.contains("/") ? targetRel.substring(targetRel.lastIndexOf('/') + 1) : targetRel;
            String mime = guessMimeFromName(baseName);
            String stored = WebAttachmentStorage.saveBytes(activity, hit, "extracted-file");
            boolean isText = mime.startsWith("text/") || mime.contains("json") || mime.contains("xml") || mime.contains("javascript") || baseName.toLowerCase().matches(".*\\.(txt|md|log|csv|json|xml|html?|css|js|ts|py|java|c|cpp|h|sh|ya?ml|ini|conf|sql)$");
            String textVal = "";
            if (isText && hit.length <= 512 * 1024) {
                textVal = new String(hit, StandardCharsets.UTF_8);
            }
            return new JSONObject().put("ok", true).put("path", stored).put("name", baseName)
                    .put("mimeType", mime).put("size", hit.length).put("isText", isText).put("text", textVal).toString();
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "Could not open archive entry." : e.getMessage();
            boolean needPw = msg.toLowerCase().contains("password") || msg.toLowerCase().contains("encrypted")
                    || e.getClass().getSimpleName().contains("PasswordRequired");
            try { return new JSONObject().put("ok", false).put("needPassword", needPw).put("error", msg).toString(); }
            catch (Exception ignored) { return errorJson(e); }
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    @JavascriptInterface
    public String shareArchiveEntries(final String sourceType, final String sourcePath, final String archiveName,
                                      final String relPathsJson, final String password) {
        File tmpRef = null;
        try {
            StringBuilder nmBuf = new StringBuilder();
            File srcFile = resolveSourceArchiveToTemp(sourceType, sourcePath, nmBuf);
            if (!"device".equals(sourceType)) tmpRef = srcFile;
            String useName = blank(archiveName, nmBuf.toString());
            char[] pw = (password == null || password.isEmpty()) ? null : password.toCharArray();

            JSONArray reqArr = new JSONArray(relPathsJson == null ? "[]" : relPathsJson);
            List<String> wantPaths = new ArrayList<>();
            List<String> wantPrefixes = new ArrayList<>();
            for (int i = 0; i < reqArr.length(); i++) {
                String p = normalizeArchiveRelPath(reqArr.optString(i, ""));
                if (p.isEmpty()) continue;
                wantPaths.add(p);
                wantPrefixes.add(p + "/");
            }
            if (wantPaths.isEmpty()) throw new IllegalArgumentException("No archive entries selected to share.");

            File shareDir = new File(activity.getCacheDir(), "arc_share_" + System.currentTimeMillis());
            shareDir.mkdirs();
            String shareCanon = shareDir.getCanonicalPath() + File.separator;
            List<File> outFiles = new ArrayList<>();
            String firstMime = "application/octet-stream";

            if (wantPaths.size() == 1 && !wantPaths.get(0).endsWith("/")) {
                String rel = wantPaths.get(0);
                try {
                    byte[] hit = extractSingleArchiveEntry(srcFile, useName, rel, pw);
                    if (hit != null) {
                        String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                        if (baseName.isEmpty()) baseName = "entry.bin";
                        File out = new File(shareDir, baseName.replaceAll("[^a-zA-Z0-9._-]", "_"));
                        try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(hit); }
                        outFiles.add(out);
                        firstMime = guessMimeFromName(baseName);
                    }
                } catch (IllegalArgumentException notFileMatch) {
                    // Selected path may be a directory inside the archive -> fall through to batch extract
                }
            }
            if (outFiles.isEmpty()) {
                Map<String, byte[]> allMap = readArchiveMap(srcFile, useName, pw);
                for (Map.Entry<String, byte[]> e : allMap.entrySet()) {
                    String rel = normalizeArchiveRelPath(e.getKey());
                    if (rel.isEmpty() || e.getValue() == null) continue;
                    boolean hit = wantPaths.contains(rel);
                    if (!hit) {
                        for (String pfx : wantPrefixes) if (rel.startsWith(pfx)) { hit = true; break; }
                    }
                    if (!hit) continue;
                    String baseName = rel.contains("/") ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                    if (baseName.isEmpty()) continue;
                    File out = new File(shareDir, rel).getCanonicalFile();
                    if (!out.getPath().startsWith(shareCanon)) continue;
                    File par = out.getParentFile();
                    if (par != null && !par.exists()) par.mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(e.getValue()); }
                    outFiles.add(out);
                    if (outFiles.size() == 1) firstMime = guessMimeFromName(baseName);
                }
            }
            if (outFiles.isEmpty()) throw new IllegalArgumentException("No matching file(s) found inside archive.");
            shareFiles(outFiles, outFiles.size() == 1 ? firstMime : "*/*");
            return new JSONObject().put("ok", true).put("count", outFiles.size()).toString();
        } catch (Exception e) {
            return errorJson(e);
        } finally {
            if (tmpRef != null) tmpRef.delete();
        }
    }

    @JavascriptInterface
    public void mtNativeLoad(final String json) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    NativeTheatreMediaView v = activity.getNativeTheatreView();
                    if (v == null) return;
                    JSONObject obj = new JSONObject(json == null ? "{}" : json);
                    v.setAccentHex(obj.optString("themeHex", "#38BDF8"));
                    v.setFullscreenState(obj.optBoolean("fullscreen", false));
                    v.loadMedia(
                            obj.optString("mediaKey", ""),
                            obj.optString("source", ""),
                            obj.optString("mimeType", ""),
                            obj.optString("title", "Media"),
                            obj.optBoolean("isAudio", false),
                            obj.optLong("resumeMs", 0L),
                            obj.optString("decoder", "HW"),
                            obj.optBoolean("swAudio", false),
                            obj.optBoolean("pinned", false),
                            obj.optBoolean("floating", false),
                            (float) obj.optDouble("speed", 1.0)
                    );
                } catch (Exception ignored) { }
            }
        });
    }

    @JavascriptInterface
    public void mtNativeBounds(final double leftCss, final double topCss, final double widthCss, final double heightCss,
                               final double cssViewportW, final boolean visibleNow, final boolean suppressed) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                NativeTheatreMediaView v = activity.getNativeTheatreView();
                if (v == null) return;
                if (v.isTotalFullscreen()) {
                    v.setSuppressedByOverlay(false);
                    return;
                }
                v.setSuppressedByOverlay(suppressed);
                if (!visibleNow || widthCss <= 2 || heightCss <= 2) {
                    v.setBounds(0, 0, 0, 0, false);
                    return;
                }
                android.view.View parent = (android.view.View) v.getParent();
                float density = activity.getResources().getDisplayMetrics().density;
                double scale = (parent != null && parent.getWidth() > 0 && cssViewportW > 10)
                        ? ((double) parent.getWidth() / cssViewportW)
                        : density;
                int l = (int) Math.round(leftCss * scale);
                int t = (int) Math.round(topCss * scale);
                int w = (int) Math.round(widthCss * scale);
                int h = (int) Math.round(heightCss * scale);
                v.setBounds(l, t, w, h, true);
            }
        });
    }

    @JavascriptInterface
    public void mtNativeCommand(final String cmd, final String payloadJson) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    NativeTheatreMediaView v = activity.getNativeTheatreView();
                    if (v == null) return;
                    JSONObject obj = (payloadJson == null || payloadJson.isEmpty()) ? new JSONObject() : new JSONObject(payloadJson);
                    if ("stop".equals(cmd)) v.stopPlaybackCompletely();
                    else if ("toggle".equals(cmd)) v.togglePlayPause();
                    else if ("seek".equals(cmd)) v.seekTo(obj.optLong("posMs", 0L));
                    else if ("decoder".equals(cmd)) v.setDecoderMode(obj.optString("mode", "HW"), obj.optBoolean("force", false));
                    else if ("sw-audio".equals(cmd)) v.setSwAudio(obj.optBoolean("enabled", false));
                    else if ("audio-track".equals(cmd)) v.selectAudioTrack(obj.optInt("index", -1));
                    else if ("sub-track".equals(cmd)) v.selectInternalSubTrack(obj.optInt("index", -1));
                    else if ("sub-sync".equals(cmd)) v.setSubtitleSyncMs(obj.optLong("syncMs", 0L));
                    else if ("sub-size".equals(cmd)) v.setSubtitleSizeSp((float) obj.optDouble("sizeSp", 12.0));
                    else if ("ext-audio-load".equals(cmd)) v.loadExternalAudioTrack(obj.optString("path", ""), obj.optString("name", ""), obj.optLong("syncMs", 0L));
                    else if ("audio-sync".equals(cmd)) v.setAudioSyncMs(obj.optLong("syncMs", 0L));
                    else if ("speed".equals(cmd)) v.setSpeed((float) obj.optDouble("speed", 1.0));
                    else if ("pin".equals(cmd)) v.setPinned(obj.optBoolean("pinned", false));
                    else if ("float".equals(cmd)) v.setFloating(obj.optBoolean("floating", false));
                    else if ("fullscreen-state".equals(cmd)) v.setFullscreenState(obj.optBoolean("fullscreen", false));
                    else if ("total-fullscreen-enter".equals(cmd)) v.enterTotalFullscreen();
                    else if ("total-fullscreen-exit".equals(cmd)) v.exitTotalFullscreen();
                    else if ("suppressed".equals(cmd)) v.setSuppressedByOverlay(obj.optBoolean("suppressed", false));
                    else if ("accent".equals(cmd)) v.setAccentHex(obj.optString("themeHex", "#38BDF8"));
                    else if ("snapshot".equals(cmd)) v.captureSnapshotFromHeader();
                    else if ("sub-load".equals(cmd)) {
                        String rawTxt = obj.optString("text", "");
                        final String subPath = obj.optString("path", "");
                        final long syncMs = obj.optLong("syncMs", 0L);
                        if (!rawTxt.isEmpty()) {
                            v.loadExternalSubtitles(rawTxt, syncMs);
                        } else if (!subPath.isEmpty()) {
                            activity.fileExecutor.execute(new Runnable() {
                                @Override public void run() {
                                    try (InputStream in = subPath.startsWith("content://")
                                            ? activity.getContentResolver().openInputStream(Uri.parse(subPath))
                                            : WebAttachmentStorage.openPlainStream(activity, subPath)) {
                                        final String txt = in == null ? "" : readUtf8(in, 2 * 1024 * 1024);
                                        activity.runOnUiThread(new Runnable() {
                                            @Override public void run() {
                                                NativeTheatreMediaView nv = activity.getNativeTheatreView();
                                                if (nv != null) nv.loadExternalSubtitles(txt, syncMs);
                                            }
                                        });
                                    } catch (Exception ignored) { }
                                }
                            });
                        }
                    }
                } catch (Exception ignored) { }
            }
        });
    }

    private Bitmap decodeAttachmentBitmap(String path) throws Exception {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("Image path missing.");
        byte[] raw;
        try (InputStream in = path.startsWith("content://")
                ? activity.getContentResolver().openInputStream(Uri.parse(path))
                : WebAttachmentStorage.openPlainStream(activity, safeAttachmentPathOrDevice(path))) {
            if (in == null) throw new IllegalStateException("Cannot open image stream.");
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            copy(in, baos, 48 * 1024 * 1024);
            raw = baos.toByteArray();
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        opts.inMutable = true;
        Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
        if (bmp == null) throw new IllegalArgumentException("Unsupported image format.");
        if (!bmp.isMutable()) {
            Bitmap copyBmp = bmp.copy(Bitmap.Config.ARGB_8888, true);
            bmp.recycle();
            bmp = copyBmp;
        }
        return bmp;
    }

    private String safeAttachmentPathOrDevice(String path) throws Exception {
        File dev = resolveReadableDeviceFile(path);
        if (dev != null && dev.exists()) return dev.getAbsolutePath();
        return safeAttachmentPath(path);
    }

    private JSONObject saveBitmapAsAttachment(Bitmap bmp, String prefix, boolean preferPng) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        boolean png = preferPng || bmp.hasAlpha();
        bmp.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, png ? 100 : 92, baos);
        int w = bmp.getWidth(), h = bmp.getHeight();
        String mime = png ? "image/png" : "image/jpeg";
        String stored = WebAttachmentStorage.saveBytes(activity, baos.toByteArray(), prefix);
        return new JSONObject().put("ok", true).put("path", stored).put("mimeType", mime).put("width", w).put("height", h);
    }

    @JavascriptInterface
    public String applyImageWatermark(final String imagePath, final String watermarkPath, final String optsJson) {
        Bitmap base = null, logo = null;
        try {
            JSONObject opts = (optsJson == null || optsJson.isEmpty()) ? new JSONObject() : new JSONObject(optsJson);
            base = decodeAttachmentBitmap(imagePath);
            logo = decodeAttachmentBitmap(watermarkPath);
            int opacityPct = Math.max(5, Math.min(100, opts.optInt("opacity", 75)));
            int sizePct = Math.max(6, Math.min(85, opts.optInt("sizePct", 22)));
            String pos = opts.optString("position", "br");
            int bw = base.getWidth(), bh = base.getHeight();
            int baseDim = Math.min(bw, bh);
            int targetW = Math.max(16, Math.round((baseDim * sizePct) / 100f));
            float logoRatio = (float) logo.getHeight() / Math.max(1f, (float) logo.getWidth());
            int targetH = Math.max(12, Math.round(targetW * logoRatio));
            int pad = Math.max(10, Math.round(baseDim * 0.03f));

            Canvas canvas = new Canvas(base);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setAlpha(Math.round((opacityPct * 255f) / 100f));
            Rect srcR = new Rect(0, 0, logo.getWidth(), logo.getHeight());
            if ("tile".equals(pos)) {
                int stepX = Math.max(targetW + pad * 2, bw / 3);
                int stepY = Math.max(targetH + pad * 2, bh / 3);
                for (int y = pad; y < bh; y += stepY) {
                    for (int x = pad; x < bw; x += stepX) {
                        canvas.drawBitmap(logo, srcR, new RectF(x, y, x + targetW, y + targetH), paint);
                    }
                }
            } else {
                float x, y;
                if ("tl".equals(pos)) { x = pad; y = pad; }
                else if ("tr".equals(pos)) { x = bw - targetW - pad; y = pad; }
                else if ("bl".equals(pos)) { x = pad; y = bh - targetH - pad; }
                else if ("center".equals(pos)) { x = (bw - targetW) * 0.5f; y = (bh - targetH) * 0.5f; }
                else { x = bw - targetW - pad; y = bh - targetH - pad; }
                canvas.drawBitmap(logo, srcR, new RectF(x, y, x + targetW, y + targetH), paint);
            }
            return saveBitmapAsAttachment(base, "note-wm", base.hasAlpha()).toString();
        } catch (Exception e) {
            return errorJson(e);
        } finally {
            if (base != null && !base.isRecycled()) base.recycle();
            if (logo != null && !logo.isRecycled()) logo.recycle();
        }
    }

    @JavascriptInterface
    public String cropAttachmentImage(final String imagePath, final String optsJson) {
        Bitmap src = null, rotated = null, cropped = null;
        try {
            JSONObject opts = (optsJson == null || optsJson.isEmpty()) ? new JSONObject() : new JSONObject(optsJson);
            src = decodeAttachmentBitmap(imagePath);
            int rot = ((opts.optInt("rotateDeg", 0) % 360) + 360) % 360;
            Bitmap work = src;
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                rotated = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
                work = rotated;
            }
            int ww = work.getWidth(), wh = work.getHeight();
            double nx = Math.max(0.0, Math.min(0.95, opts.optDouble("x", 0.0)));
            double ny = Math.max(0.0, Math.min(0.95, opts.optDouble("y", 0.0)));
            double nw = Math.max(0.05, Math.min(1.0 - nx, opts.optDouble("w", 1.0)));
            double nh = Math.max(0.05, Math.min(1.0 - ny, opts.optDouble("h", 1.0)));
            int cx = Math.max(0, Math.min(ww - 2, (int) Math.round(nx * ww)));
            int cy = Math.max(0, Math.min(wh - 2, (int) Math.round(ny * wh)));
            int cw = Math.max(2, Math.min(ww - cx, (int) Math.round(nw * ww)));
            int ch = Math.max(2, Math.min(wh - cy, (int) Math.round(nh * wh)));
            cropped = Bitmap.createBitmap(work, cx, cy, cw, ch);
            return saveBitmapAsAttachment(cropped, "note-crop", cropped.hasAlpha()).toString();
        } catch (Exception e) {
            return errorJson(e);
        } finally {
            if (cropped != null && !cropped.isRecycled()) cropped.recycle();
            if (rotated != null && !rotated.isRecycled()) rotated.recycle();
            if (src != null && !src.isRecycled()) src.recycle();
        }
    }

    @JavascriptInterface
    public void syncMediaNotification(final boolean active, final String noteId, final String noteKind,
                                      final String noteTitle, final String mediaTitle,
                                      final boolean isAudio, final boolean playing, final boolean isPrivate,
                                      final long posMs, final long durMs) {
        if (!active) {
            NoteNotificationHelper.cancelMediaNotification(activity);
        } else {
            NoteNotificationHelper.showOrUpdateMediaNotification(activity, noteId, noteKind, noteTitle, mediaTitle, isAudio, playing, isPrivate, posMs, durMs);
        }
    }

    private static String blank(String value, String fallback) { return value == null || value.trim().isEmpty() ? fallback : value; }
    private static String okJson() { return "{\"ok\":true}"; }
    private static String errorJson(Throwable error) {
        try { return new JSONObject().put("ok", false).put("error", error.getMessage() == null ? "Something went wrong." : error.getMessage()).toString(); }
        catch (Exception ignored) { return "{\"ok\":false,\"error\":\"Something went wrong.\"}"; }
    }
}
