package com.unique.select.notes;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.text.Html;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.json.JSONArray;
import org.json.JSONObject;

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
import java.util.Map;
import java.util.UUID;

/** JavaScript-to-Android bridge for Private Vault, locks, notifications, ZIP/7z export/restore, and sharing. */
public final class NotesBridge {
    private static final int MAX_ATTACHMENT_BYTES = WebAttachmentStorage.MAX_ATTACHMENT_BYTES;
    private static final int MAX_BACKUP_BYTES = 128 * 1024 * 1024;
    private static final String SETTINGS_PREFS = "unique_select_settings";
    private static final String LOCK_PREFS = "unique_select_locks";
    private static final String DEFAULT_THEME_HEX = "#4F8EF7";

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
    private String attachmentWriteToken;
    private StringBuilder attachmentWritePayload;
    private String attachmentWriteKind;
    private String attachmentWriteName;
    private String attachmentWriteMime;

    NotesBridge(MainActivity activity) { this.activity = activity; }

    @JavascriptInterface
    public void chooseAttachment(final String kind) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.chooseAttachment(kind); }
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
                    .put("versionName", "2.6.5")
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

    // ---- Notifications (Quick Capture + Pinned Note Bar) ----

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
                NoteNotificationHelper.syncPinnedNotifications(activity, pinnedJson);
            }
        });
    }

    @JavascriptInterface
    public String drainPendingQuickNotes() {
        return NoteNotificationHelper.drainPendingQuickNotes(activity);
    }

    @JavascriptInterface
    public String drainPendingNotifUnpins() {
        return NoteNotificationHelper.drainPendingNotifUnpins(activity);
    }

    // ---- Encrypted Private Vault ----

    @JavascriptInterface
    public boolean hasPrivateVault() {
        return PrivateVaultStorage.hasVault(activity);
    }

    @JavascriptInterface
    public String unlockPrivateVault() {
        try {
            String json = PrivateVaultStorage.loadVault(activity);
            return new JSONObject().put("ok", true).put("data", json).toString();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String savePrivateVault(String json) {
        try {
            PrivateVaultStorage.saveVault(activity, json);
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
        if (!"DARK".equals(theme) && !"LIGHT".equals(theme)) return errorJson(new IllegalArgumentException("Unsupported theme."));
        activity.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE).edit().putString("theme", theme).apply();
        final boolean light = "LIGHT".equals(theme);
        final int barColor = light ? Color.rgb(237, 241, 244) : Color.rgb(12, 15, 20);
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.setSystemBars(barColor, light); }
        });
        return okJson();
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

    // ---- App Lock & Private Space Security ----

    @JavascriptInterface
    public String getLockConfig() {
        try {
            SharedPreferences p = activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            JSONObject sections = new JSONObject();
            String rawSec = p.getString("section_locks", "{}");
            try { sections = new JSONObject(rawSec); } catch (Exception ignored) { }
            return new JSONObject()
                    .put("appLock", p.getBoolean("app_lock", false))
                    .put("lockMethod", p.getString("lock_method", "pin"))
                    .put("useBiometric", p.getBoolean("use_biometric", false))
                    .put("hasPin", p.contains("pin_hash"))
                    .put("hasPassword", p.contains("pass_hash"))
                    .put("biometricAvailable", activity.isBiometricAvailable())
                    .put("sectionLocks", sections)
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
    public String setLockSecret(String type, String secret) {
        try {
            if (!"pin".equals(type) && !"password".equals(type)) throw new IllegalArgumentException("Unsupported secret type.");
            if (secret == null || secret.trim().length() < 4) throw new IllegalArgumentException("Enter at least 4 characters.");
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] digest = hashSecret(secret, salt);
            String keyPrefix = "pin".equals(type) ? "pin" : "pass";
            activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit()
                    .putString(keyPrefix + "_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(keyPrefix + "_hash", Base64.encodeToString(digest, Base64.NO_WRAP))
                    .commit();
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String verifyLockSecret(String type, String attempt) {
        try {
            if (attempt == null) return "{\"ok\":false}";
            SharedPreferences p = activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            String keyPrefix = "pin".equals(type) ? "pin" : "pass";
            String s = p.getString(keyPrefix + "_salt", null);
            String h = p.getString(keyPrefix + "_hash", null);
            if (s == null || h == null) return "{\"ok\":false}";
            byte[] salt = Base64.decode(s, Base64.NO_WRAP);
            byte[] expected = Base64.decode(h, Base64.NO_WRAP);
            byte[] actual = hashSecret(attempt, salt);
            boolean match = MessageDigest.isEqual(expected, actual);
            return new JSONObject().put("ok", match).toString();
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    @JavascriptInterface
    public String clearLockSecret(String type) {
        String keyPrefix = "pin".equals(type) ? "pin" : "pass";
        activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit()
                .remove(keyPrefix + "_salt")
                .remove(keyPrefix + "_hash")
                .commit();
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

    // ---- Multi-Select Archive Export (ZIP normal/encrypted & 7z) ----

    @JavascriptInterface
    public void exportArchive(final String payloadJson, final String optionsJson, final String actionMode) {
        activity.fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject payload = new JSONObject(payloadJson);
                    JSONObject optsObj = new JSONObject(optionsJson);
                    ArchiveExporter.ExportOptions opts = ArchiveExporter.parseOptions(optsObj);
                    File exportDir = new File(activity.getCacheDir(), "exports");
                    ArchiveExporter.ExportResult res = ArchiveExporter.exportPayload(activity, payload, opts, exportDir);
                    if ("save".equals(actionMode) && res.files.size() == 1) {
                        final File file = res.files.get(0);
                        final String mime = res.mimeType;
                        activity.runOnUiThread(new Runnable() {
                            @Override public void run() { activity.saveExportToDevice(file, mime); }
                        });
                    } else {
                        shareFiles(res.files, res.mimeType);
                    }
                    String resultJson = new JSONObject()
                            .put("ok", true)
                            .put("count", res.files.size())
                            .put("name", res.files.get(0).getName())
                            .toString();
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(resultJson) + ")");
                } catch (Exception error) {
                    String errJson = errorJson(error);
                    activity.evalJs("window.onArchiveExportResult&&window.onArchiveExportResult(" + JSONObject.quote(errJson) + ")");
                }
            }
        });
    }

    private void shareFiles(final java.util.List<File> files, final String mimeType) throws Exception {
        if (files.size() == 1) {
            final Uri uri = NativeFileProvider.expose(activity, files.get(0));
            final Intent send = new Intent(Intent.ACTION_SEND)
                    .setType(blank(mimeType, "application/octet-stream"))
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(send, "Export Archive")); }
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

    // ---- Backup & Attachment Chunked APIs ----

    @JavascriptInterface
    public String shareBackup(String json, String format, String password) {
        try {
            if (password != null && !password.isEmpty()) throw new IllegalArgumentException("Use Export Archive for password-protected exports.");
            return writeAndShareBackup(json, format);
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String beginBackupExport(String format, String password) {
        try {
            if (!"json".equals(format) && !"7z".equals(format)) throw new IllegalArgumentException("Choose JSON or 7z format.");
            if (password != null && !password.isEmpty()) throw new IllegalArgumentException("Use Export Archive for password-protected exports.");
            synchronized (exportLock) {
                exportToken = UUID.randomUUID().toString();
                exportPayload = new StringBuilder();
                exportFormat = format;
                return new JSONObject().put("ok", true).put("token", exportToken).toString();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String appendBackupExportChunk(String token, String chunk) {
        try {
            synchronized (exportLock) {
                if (exportPayload == null || exportToken == null || !exportToken.equals(token)) throw new IllegalArgumentException("Backup export expired.");
                if (chunk == null || (long) exportPayload.length() + chunk.length() > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup is too large.");
                exportPayload.append(chunk);
                return okJson();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String finishBackupExport(String token) {
        final String payload, format;
        synchronized (exportLock) {
            if (exportPayload == null || exportToken == null || !exportToken.equals(token)) return errorJson(new IllegalArgumentException("Backup export expired."));
            payload = exportPayload.toString(); format = exportFormat;
            exportToken = null; exportPayload = null; exportFormat = null;
        }
        return writeAndShareBackup(payload, format);
    }

    @JavascriptInterface
    public void cancelBackupExport(String token) {
        synchronized (exportLock) {
            if (exportToken != null && exportToken.equals(token)) { exportToken = null; exportPayload = null; exportFormat = null; }
        }
    }

    private String writeAndShareBackup(String json, String format) {
        try {
            if (json == null || utf8Length(json) > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup is too large.");
            File backups = new File(activity.getCacheDir(), "shared_backups");
            backups.mkdirs();
            File output;
            String mime;
            if ("7z".equals(format)) {
                output = new File(backups, "unique-select-notes-backup-" + System.currentTimeMillis() + ".7z");
                ArchiveExporter.writeSingleFile7z(json.getBytes(StandardCharsets.UTF_8), "notes-backup.json", output);
                mime = "application/x-7z-compressed";
            } else {
                output = new File(backups, "unique-select-notes-backup-" + System.currentTimeMillis() + ".json");
                try (Writer writer = new OutputStreamWriter(new FileOutputStream(output), StandardCharsets.UTF_8)) { writer.write(json); }
                mime = "application/json";
            }
            final Uri uri = NativeFileProvider.expose(activity, output);
            final Intent send = new Intent(Intent.ACTION_SEND).setType(mime)
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(send, "Save or share Notes backup")); }
            });
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String shareNote(final String title, String html) {
        try {
            final String text = Html.fromHtml(html == null ? "" : html).toString().trim();
            final Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, title == null ? "Notes" : title)
                    .putExtra(Intent.EXTRA_TEXT, text.isEmpty() ? (title == null ? "" : title) : text);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(send, "Share note")); }
            });
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String openAttachment(String path, String mimeType) {
        try {
            File clear = WebAttachmentStorage.exposePlainCopy(activity, safeAttachmentPath(path), "open");
            Uri uri = NativeFileProvider.expose(activity, clear);
            final Intent view = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, blank(mimeType, "application/octet-stream"))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() {
                    try { activity.startActivity(Intent.createChooser(view, "Open file")); } catch (Exception ignored) { }
                }
            });
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String shareAttachment(String path, String mimeType, String name) {
        try {
            File clear = WebAttachmentStorage.exposePlainCopy(activity, safeAttachmentPath(path), blank(name, "attachment"));
            Uri uri = NativeFileProvider.expose(activity, clear);
            final Intent send = new Intent(Intent.ACTION_SEND)
                    .setType(blank(mimeType, "application/octet-stream"))
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.startActivity(Intent.createChooser(send, "Share file")); }
            });
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String attachmentUrl(String path, String mimeType) {
        return "https://appassets.androidplatform.net/local-attachment?path=" + Uri.encode(path) + "&mime=" + Uri.encode(mimeType);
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
    public String saveAttachmentBase64(String kind, String name, String mimeType, String encoded) {
        try {
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            String prefix = "cover".equals(kind) ? "folder-cover" : ("image".equals(kind) ? "note-image" : "note-file");
            String path = WebAttachmentStorage.saveBytes(activity, bytes, prefix);
            return new JSONObject().put("ok", true).put("path", path).put("name", blank(name, "Attachment"))
                    .put("mimeType", blank(mimeType, "application/octet-stream")).toString();
        } catch (Exception error) { return errorJson(error); }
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

    JSONObject savePickedAttachment(String kind, Uri uri) throws Exception {
        if ("image".equals(kind) || "cover".equals(kind)) {
            WebAttachmentStorage.StoredFile stored = WebAttachmentStorage.saveNormalizedImage(
                    activity, uri, "cover".equals(kind) ? "folder-cover" : "note-image");
            return new JSONObject().put("ok", true).put("kind", kind)
                    .put("path", stored.path).put("name", stored.name).put("mimeType", stored.mimeType);
        }
        WebAttachmentStorage.StoredFile stored = WebAttachmentStorage.saveFile(
                activity, uri, "folder-file".equals(kind) ? "folder-file" : "note-file");
        return new JSONObject().put("ok", true).put("kind", kind)
                .put("path", stored.path).put("name", stored.name).put("mimeType", stored.mimeType);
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
            if (length < 1 || length > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup file is empty or too large.");
            try (FileInputStream file = new FileInputStream(temp)) { return readUtf8(file, MAX_BACKUP_BYTES); }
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

        // Hydrate any archivePath assets directly into encrypted WebAttachmentStorage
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

    byte[] attachmentBytes(String path) throws Exception { return WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(path)); }
    String safeAttachmentPathPublic(String path) throws Exception { return safeAttachmentPath(path); }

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

    private static long utf8Length(String value) {
        long length = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            length += (c <= 0x7f) ? 1 : (c <= 0x7ff ? 2 : 3);
            if (length > MAX_BACKUP_BYTES) return length;
        }
        return length;
    }

    private static String blank(String value, String fallback) { return value == null || value.trim().isEmpty() ? fallback : value; }
    private static String okJson() { return "{\"ok\":true}"; }
    private static String errorJson(Throwable error) {
        try { return new JSONObject().put("ok", false).put("error", error.getMessage() == null ? "Something went wrong." : error.getMessage()).toString(); }
        catch (Exception ignored) { return "{\"ok\":false,\"error\":\"Something went wrong.\"}"; }
    }
}
