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
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** JavaScript-to-Android bridge for locks, attachments, ZIP/7z export, theming, and sharing. */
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
                    .put("versionName", "2.6.4")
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
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Notes", text == null ? "" : text));
                    }
                } catch (Exception ignored) { }
            }
        });
    }

    @JavascriptInterface
    public void openUrl(final String url) {
        if (url == null) return;
        if (url.startsWith("https://") || url.startsWith("http://")) {
            activity.runOnUiThread(new Runnable() {
                @Override public void run() { activity.openExternalUrl(url); }
            });
        }
    }

    // ---- Theme & Appearance ----

    @JavascriptInterface
    public String getTheme() {
        return activity.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE).getString("theme", "DARK");
    }

    @JavascriptInterface
    public String setTheme(String theme) {
        if (!"DARK".equals(theme) && !"LIGHT".equals(theme)) {
            return errorJson(new IllegalArgumentException("Unsupported theme."));
        }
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
        if (hex == null || !hex.matches("^#[0-9a-fA-F]{6}$")) {
            return errorJson(new IllegalArgumentException("Invalid HEX color."));
        }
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
            if (obj.has("sectionLocks")) {
                JSONObject sec = obj.optJSONObject("sectionLocks");
                ed.putString("section_locks", sec == null ? "{}" : sec.toString());
            }
            ed.apply();
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String setLockSecret(String type, String secret) {
        try {
            if (!"pin".equals(type) && !"password".equals(type)) {
                throw new IllegalArgumentException("Unsupported secret type.");
            }
            if (secret == null || secret.trim().length() < 4) {
                throw new IllegalArgumentException("Enter at least 4 characters.");
            }
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] digest = hashSecret(secret, salt);
            String keyPrefix = "pin".equals(type) ? "pin" : "pass";
            activity.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit()
                    .putString(keyPrefix + "_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(keyPrefix + "_hash", Base64.encodeToString(digest, Base64.NO_WRAP))
                    .apply();
            return okJson();
        } catch (Exception e) {
            return errorJson(e);
        }
    }

    @JavascriptInterface
    public String verifyLockSecret(String type, String attempt) {
        try {
            if (!"pin".equals(type) && !"password".equals(type)) return "{\"ok\":false}";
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
                .apply();
        return okJson();
    }

    @JavascriptInterface
    public void requestBiometric(final String title, final String subtitle) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() { activity.authenticateBiometric(title, subtitle); }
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

    // ---- Legacy Backup & Attachment Chunked APIs (preserved for 2.6.3 compatibility) ----

    @JavascriptInterface
    public String shareBackup(String json, String format, String password) {
        try {
            if (password != null && !password.isEmpty()) {
                throw new IllegalArgumentException("Use Export Archive for password-protected exports.");
            }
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
                if (exportPayload == null || exportToken == null || !exportToken.equals(token)) {
                    throw new IllegalArgumentException("The backup export expired. Please try again.");
                }
                if (chunk == null || (long) exportPayload.length() + chunk.length() > MAX_BACKUP_BYTES) {
                    throw new IllegalArgumentException("Backup is too large to share.");
                }
                exportPayload.append(chunk);
                return okJson();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String finishBackupExport(String token) {
        final String payload, format;
        synchronized (exportLock) {
            if (exportPayload == null || exportToken == null || !exportToken.equals(token)) {
                return errorJson(new IllegalArgumentException("The backup export expired. Please try again."));
            }
            payload = exportPayload.toString();
            format = exportFormat;
            exportToken = null; exportPayload = null; exportFormat = null;
        }
        return writeAndShareBackup(payload, format);
    }

    @JavascriptInterface
    public void cancelBackupExport(String token) {
        synchronized (exportLock) {
            if (exportToken != null && exportToken.equals(token)) {
                exportToken = null; exportPayload = null; exportFormat = null;
            }
        }
    }

    private String writeAndShareBackup(String json, String format) {
        try {
            if (json == null || utf8Length(json) > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup is too large to share.");
            if (!"json".equals(format) && !"7z".equals(format)) throw new IllegalArgumentException("Choose JSON or 7z format.");
            File backups = new File(activity.getCacheDir(), "shared_backups");
            backups.mkdirs();
            File jsonFile = new File(backups, "unique-select-notes-backup-" + System.currentTimeMillis() + ".json");
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(jsonFile), StandardCharsets.UTF_8)) {
                writer.write(json);
            }
            File output = jsonFile;
            String mime = "application/json";
            if ("7z".equals(format)) {
                File archiveFile = new File(backups, "unique-select-notes-backup-" + System.currentTimeMillis() + ".7z");
                try {
                    ArchiveExporter.writeSingleFile7z(json.getBytes(StandardCharsets.UTF_8), "notes-backup.json", archiveFile);
                } finally {
                    jsonFile.delete();
                }
                output = archiveFile;
                mime = "application/x-7z-compressed";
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
                    try { activity.startActivity(Intent.createChooser(view, "Open file")); }
                    catch (Exception ignored) { }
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
    public String readAttachmentBase64(String path) {
        try {
            byte[] bytes = WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(path));
            if (bytes.length > MAX_ATTACHMENT_BYTES) return null;
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception ignored) { return null; }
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
            if (attachmentReadToken != null && attachmentReadToken.equals(token)) {
                attachmentReadToken = null; attachmentReadPayload = null;
            }
        }
    }

    @JavascriptInterface
    public String beginAttachmentWrite(String kind, String name, String mimeType) {
        try {
            if (!"image".equals(kind) && !"file".equals(kind) && !"cover".equals(kind)) {
                throw new IllegalArgumentException("Unsupported attachment type.");
            }
            synchronized (attachmentLock) {
                attachmentWriteToken = UUID.randomUUID().toString();
                attachmentWritePayload = new StringBuilder();
                attachmentWriteKind = kind;
                attachmentWriteName = name;
                attachmentWriteMime = mimeType;
                return new JSONObject().put("ok", true).put("token", attachmentWriteToken).toString();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String appendAttachmentWriteChunk(String token, String chunk) {
        try {
            synchronized (attachmentLock) {
                if (attachmentWritePayload == null || attachmentWriteToken == null || !attachmentWriteToken.equals(token)) {
                    throw new IllegalArgumentException("The attachment transfer expired. Please try again.");
                }
                if (chunk == null || (long) attachmentWritePayload.length() + chunk.length() > (long) MAX_ATTACHMENT_BYTES * 4 / 3 + 16) {
                    throw new IllegalArgumentException("The attachment is too large to restore.");
                }
                attachmentWritePayload.append(chunk);
                return okJson();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface
    public String finishAttachmentWrite(String token) {
        final String encoded, kind, name, mimeType;
        synchronized (attachmentLock) {
            if (attachmentWritePayload == null || attachmentWriteToken == null || !attachmentWriteToken.equals(token)) {
                return errorJson(new IllegalArgumentException("The attachment transfer expired. Please try again."));
            }
            encoded = attachmentWritePayload.toString();
            kind = attachmentWriteKind;
            name = attachmentWriteName;
            mimeType = attachmentWriteMime;
            attachmentWriteToken = null; attachmentWritePayload = null;
            attachmentWriteKind = null; attachmentWriteName = null; attachmentWriteMime = null;
        }
        return saveAttachmentBase64(kind, name, mimeType, encoded);
    }

    @JavascriptInterface
    public void cancelAttachmentWrite(String token) {
        synchronized (attachmentLock) {
            if (attachmentWriteToken != null && attachmentWriteToken.equals(token)) {
                attachmentWriteToken = null; attachmentWritePayload = null;
                attachmentWriteKind = null; attachmentWriteName = null; attachmentWriteMime = null;
            }
        }
    }

    @JavascriptInterface
    public String saveAttachmentBase64(String kind, String name, String mimeType, String encoded) {
        try {
            if (!"image".equals(kind) && !"file".equals(kind) && !"cover".equals(kind)) {
                throw new IllegalArgumentException("Unsupported attachment type.");
            }
            if (encoded == null || encoded.length() > (long) MAX_ATTACHMENT_BYTES * 4 / 3 + 16) {
                throw new IllegalArgumentException("The attachment is too large to restore.");
            }
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            if (bytes.length > MAX_ATTACHMENT_BYTES) throw new IllegalArgumentException("The attachment is too large to restore.");
            String prefix = "cover".equals(kind) ? "folder-cover" : ("image".equals(kind) ? "note-image" : "note-file");
            String path = WebAttachmentStorage.saveBytes(activity, bytes, prefix);
            return new JSONObject().put("ok", true).put("path", path).put("name", blank(name, "Attachment"))
                    .put("mimeType", blank(mimeType, ("image".equals(kind) || "cover".equals(kind)) ? "image/jpeg" : "application/octet-stream")).toString();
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
            if (backupToken != null && backupToken.equals(token)) {
                backupToken = null; backupPayload = null;
            }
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
            if (lower.endsWith(".7z")) return readSevenZip(temp, password);
            if (lower.endsWith(".zip")) return readZip(temp);
            long length = temp.length();
            if (length < 1 || length > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup file is empty or too large.");
            try (FileInputStream file = new FileInputStream(temp)) { return readUtf8(file, MAX_BACKUP_BYTES); }
        } finally {
            temp.delete();
        }
    }

    private String readSevenZip(File archiveFile, char[] password) throws Exception {
        try (SevenZFile archive = password == null || password.length == 0
                ? new SevenZFile(archiveFile) : new SevenZFile(archiveFile, password)) {
            SevenZArchiveEntry entry;
            while ((entry = archive.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase().endsWith(".json")) {
                    if (entry.getSize() < 1 || entry.getSize() > MAX_BACKUP_BYTES) {
                        throw new IllegalArgumentException("The archive entry is empty or too large.");
                    }
                    ByteArrayOutputStream output = new ByteArrayOutputStream((int) entry.getSize());
                    byte[] buffer = new byte[16 * 1024];
                    int total = 0, count;
                    while ((count = archive.read(buffer)) >= 0) {
                        if (count == 0) continue;
                        total += count;
                        if (total > MAX_BACKUP_BYTES) throw new IllegalArgumentException("The archive entry is too large.");
                        output.write(buffer, 0, count);
                    }
                    return new String(output.toByteArray(), StandardCharsets.UTF_8);
                }
            }
        } catch (NoClassDefFoundError error) {
            throw new IllegalArgumentException("This 7z archive uses a compression method not included in this APK.");
        }
        throw new IllegalArgumentException("No Notes JSON file was found in this 7z archive.");
    }

    private String readZip(File zipFile) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase().endsWith(".json")) {
                    return readUtf8(zip, MAX_BACKUP_BYTES);
                }
            }
        }
        throw new IllegalArgumentException("No Notes JSON file was found in this ZIP archive.");
    }

    private String queryDisplayName(Uri uri) {
        try (android.database.Cursor cursor = activity.getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        } catch (Exception ignored) { }
        return uri.getLastPathSegment() == null ? "backup.json" : uri.getLastPathSegment();
    }

    String stageBackupPayload(String content) {
        synchronized (backupLock) {
            backupToken = UUID.randomUUID().toString();
            backupPayload = content;
            return backupToken;
        }
    }

    byte[] attachmentBytes(String path) throws Exception {
        return WebAttachmentStorage.readPlainBytes(activity, safeAttachmentPath(path));
    }

    String safeAttachmentPathPublic(String path) throws Exception {
        return safeAttachmentPath(path);
    }

    private String safeAttachmentPath(String path) throws Exception {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("Attachment path is missing.");
        File root = WebAttachmentStorage.attachmentDirectory(activity).getCanonicalFile();
        File candidate = new File(path).getCanonicalFile();
        if (!candidate.getPath().startsWith(root.getPath() + File.separator)) {
            throw new SecurityException("Attachment path is outside app storage.");
        }
        return candidate.getPath();
    }

    private static void copy(InputStream input, java.io.OutputStream output, long limit) throws Exception {
        byte[] buffer = new byte[16 * 1024];
        long total = 0;
        int count;
        while ((count = input.read(buffer)) >= 0) {
            if (count == 0) continue;
            total += count;
            if (total > limit) throw new IllegalArgumentException("Backup file is too large.");
            output.write(buffer, 0, count);
        }
    }

    private static String readUtf8(InputStream input, int limit) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        copy(input, output, limit);
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private static long utf8Length(String value) {
        long length = 0;
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current <= 0x7f) length++;
            else if (current <= 0x7ff) length += 2;
            else if (Character.isHighSurrogate(current) && i + 1 < value.length() && Character.isLowSurrogate(value.charAt(i + 1))) {
                length += 4;
                i++;
            } else if (Character.isSurrogate(current)) length++;
            else length += 3;
            if (length > MAX_BACKUP_BYTES) return length;
        }
        return length;
    }

    private static String blank(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private static String okJson() { return "{\"ok\":true}"; }

    private static String errorJson(Throwable error) {
        try {
            return new JSONObject().put("ok", false)
                    .put("error", error.getMessage() == null ? "Something went wrong." : error.getMessage())
                    .toString();
        } catch (Exception ignored) {
            return "{\"ok\":false,\"error\":\"Something went wrong.\"}";
        }
    }
}
