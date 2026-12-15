package com.unique.select.notes;

import android.content.Intent;
import android.net.Uri;
import android.text.Html;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.sevenz.SevenZMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Thin Java adapter for Android document, attachment, archive, and sharing APIs. */
public final class NotesBridge {
    private static final int MAX_ATTACHMENT_BYTES = 20 * 1024 * 1024;
    private static final int MAX_BACKUP_BYTES = 64 * 1024 * 1024;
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

    @JavascriptInterface public void chooseAttachment(String kind) {
        activity.runOnUiThread(() -> activity.chooseAttachment(kind));
    }
    @JavascriptInterface public void chooseBackup(String password) {
        activity.runOnUiThread(() -> activity.chooseBackup(password));
    }

    @JavascriptInterface public String shareBackup(String json, String format, String password) {
        try {
            if (password != null && !password.isEmpty()) throw new IllegalArgumentException("Password-protected 7z export is not available in this test build.");
            return writeAndShareBackup(json, format);
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String beginBackupExport(String format, String password) {
        try {
            if (!"json".equals(format) && !"7z".equals(format)) throw new IllegalArgumentException("Choose JSON or 7z format.");
            if (password != null && !password.isEmpty()) throw new IllegalArgumentException("Password-protected 7z export is not available in this test build.");
            synchronized (exportLock) {
                exportToken = UUID.randomUUID().toString(); exportPayload = new StringBuilder(); exportFormat = format;
                return new JSONObject().put("ok", true).put("token", exportToken).toString();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String appendBackupExportChunk(String token, String chunk) {
        try {
            synchronized (exportLock) {
                if (exportPayload == null || exportToken == null || !exportToken.equals(token)) throw new IllegalArgumentException("The backup export expired. Please try again.");
                if (chunk == null || (long) exportPayload.length() + chunk.length() > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup is too large to share.");
                exportPayload.append(chunk);
                return okJson();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String finishBackupExport(String token) {
        final String json; final String format;
        synchronized (exportLock) {
            if (exportPayload == null || exportToken == null || !exportToken.equals(token)) return errorJson(new IllegalArgumentException("The backup export expired. Please try again."));
            json = exportPayload.toString(); format = exportFormat;
            exportToken = null; exportPayload = null; exportFormat = null;
        }
        try { return writeAndShareBackup(json, format); }
        catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public void cancelBackupExport(String token) {
        synchronized (exportLock) {
            if (exportToken != null && exportToken.equals(token)) { exportToken = null; exportPayload = null; exportFormat = null; }
        }
    }

    private String writeAndShareBackup(String json, String format) throws Exception {
        if (json == null || !"json".equals(format) && !"7z".equals(format)) throw new IllegalArgumentException("Choose JSON or 7z format.");
        long byteLength = utf8Length(json);
        if (byteLength < 1 || byteLength > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup is empty or too large to share.");
        File directory = new File(activity.getCacheDir(), "exports"); directory.mkdirs();
        String name = "Unique-Select-Notes-" + System.currentTimeMillis();
        File file = new File(directory, name + ("json".equals(format) ? ".json" : ".7z"));
        if ("json".equals(format)) {
            try (Writer output = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) { output.write(json); }
        } else {
            try (SevenZOutputFile archive = new SevenZOutputFile(file)) {
                archive.setContentCompression(SevenZMethod.COPY);
                SevenZArchiveEntry entry = new SevenZArchiveEntry();
                entry.setName("notes.json"); entry.setSize(byteLength);
                archive.putArchiveEntry(entry);
                for (int start = 0; start < json.length();) {
                    int end = Math.min(json.length(), start + 24 * 1024);
                    if (end < json.length() && end > start && Character.isHighSurrogate(json.charAt(end - 1)) && Character.isLowSurrogate(json.charAt(end))) end--;
                    archive.write(json.substring(start, end).getBytes(StandardCharsets.UTF_8)); start = end;
                }
                archive.closeArchiveEntry();
            }
        }
        Uri uri = NativeFileProvider.expose(activity, file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("json".equals(format) ? "application/json" : "application/x-7z-compressed")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.runOnUiThread(() -> activity.startActivity(Intent.createChooser(send, "Save or share Notes backup")));
        return okJson();
    }

    @JavascriptInterface public String shareNote(String title, String html) {
        try {
            String text = Html.fromHtml(html == null ? "" : html, Html.FROM_HTML_MODE_LEGACY).toString().trim();
            String content = ((title == null || title.trim().isEmpty()) ? "" : title.trim() + "\n\n") + text;
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, content);
            activity.runOnUiThread(() -> activity.startActivity(Intent.createChooser(send, "Share note")));
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String openAttachment(String path, String mimeType) {
        try {
            String safe = safeAttachmentPath(path);
            File clear = new File(new File(activity.getCacheDir(), "opened-attachments"), UUID.randomUUID().toString() + extensionFor(mimeType));
            WebAttachmentStorage.copyPlainTo(safe, clear);
            Uri uri = NativeFileProvider.expose(activity, clear);
            Intent open = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, blank(mimeType, "application/octet-stream"))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.runOnUiThread(() -> activity.startActivity(Intent.createChooser(open, "Open attachment")));
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String shareAttachment(String path, String mimeType, String name) {
        try {
            String safe = safeAttachmentPath(path);
            String extension = extensionFor(mimeType);
            String safeName = (name == null ? "attachment" : name).replaceAll("[^A-Za-z0-9._-]", "_");
            if (!safeName.contains(".")) safeName += extension;
            File clear = new File(new File(activity.getCacheDir(), "opened-attachments"), UUID.randomUUID() + "-" + safeName);
            WebAttachmentStorage.copyPlainTo(safe, clear);
            Uri uri = NativeFileProvider.expose(activity, clear);
            Intent send = new Intent(Intent.ACTION_SEND).setType(blank(mimeType, "application/octet-stream"))
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.runOnUiThread(() -> activity.startActivity(Intent.createChooser(send, "Share attachment")));
            return okJson();
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String attachmentUrl(String path, String mimeType) {
        return "https://appassets.androidplatform.net/local-attachment?path=" + Uri.encode(path) + "&mime=" + Uri.encode(mimeType);
    }
    @JavascriptInterface public String readAttachmentBase64(String path) {
        try {
            byte[] bytes = WebAttachmentStorage.readPlainBytes(safeAttachmentPath(path));
            if (bytes.length > MAX_ATTACHMENT_BYTES) return null;
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception ignored) { return null; }
    }

    @JavascriptInterface public String beginAttachmentRead(String path) {
        try {
            byte[] bytes = WebAttachmentStorage.readPlainBytes(safeAttachmentPath(path));
            if (bytes.length > MAX_ATTACHMENT_BYTES) throw new IllegalArgumentException("The attachment is too large to include in a backup.");
            synchronized (attachmentLock) {
                attachmentReadToken = UUID.randomUUID().toString();
                attachmentReadPayload = Base64.encodeToString(bytes, Base64.NO_WRAP);
                return new JSONObject().put("ok", true).put("token", attachmentReadToken).put("length", attachmentReadPayload.length()).toString();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String getAttachmentReadChunk(String token, int offset, int length) {
        synchronized (attachmentLock) {
            if (attachmentReadPayload == null || attachmentReadToken == null || !attachmentReadToken.equals(token) || offset < 0 || length < 1 || offset >= attachmentReadPayload.length()) return "";
            int end = Math.min(attachmentReadPayload.length(), offset + Math.min(length, 48 * 1024));
            return attachmentReadPayload.substring(offset, end);
        }
    }

    @JavascriptInterface public void clearAttachmentRead(String token) {
        synchronized (attachmentLock) { if (attachmentReadToken != null && attachmentReadToken.equals(token)) { attachmentReadToken = null; attachmentReadPayload = null; } }
    }

    @JavascriptInterface public String beginAttachmentWrite(String kind, String name, String mimeType) {
        try {
            if (!"image".equals(kind) && !"file".equals(kind) && !"cover".equals(kind)) throw new IllegalArgumentException("Unsupported attachment type.");
            synchronized (attachmentLock) {
                attachmentWriteToken = UUID.randomUUID().toString(); attachmentWritePayload = new StringBuilder();
                attachmentWriteKind = kind; attachmentWriteName = name; attachmentWriteMime = mimeType;
                return new JSONObject().put("ok", true).put("token", attachmentWriteToken).toString();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String appendAttachmentWriteChunk(String token, String chunk) {
        try {
            synchronized (attachmentLock) {
                if (attachmentWritePayload == null || attachmentWriteToken == null || !attachmentWriteToken.equals(token)) throw new IllegalArgumentException("The attachment transfer expired. Please try again.");
                if (chunk == null || (long) attachmentWritePayload.length() + chunk.length() > (long) MAX_ATTACHMENT_BYTES * 4 / 3 + 16) throw new IllegalArgumentException("The attachment is too large to restore.");
                attachmentWritePayload.append(chunk);
                return okJson();
            }
        } catch (Exception error) { return errorJson(error); }
    }

    @JavascriptInterface public String finishAttachmentWrite(String token) {
        final String encoded, kind, name, mimeType;
        synchronized (attachmentLock) {
            if (attachmentWritePayload == null || attachmentWriteToken == null || !attachmentWriteToken.equals(token)) return errorJson(new IllegalArgumentException("The attachment transfer expired. Please try again."));
            encoded = attachmentWritePayload.toString(); kind = attachmentWriteKind; name = attachmentWriteName; mimeType = attachmentWriteMime;
            attachmentWriteToken = null; attachmentWritePayload = null; attachmentWriteKind = null; attachmentWriteName = null; attachmentWriteMime = null;
        }
        return saveAttachmentBase64(kind, name, mimeType, encoded);
    }

    @JavascriptInterface public void cancelAttachmentWrite(String token) {
        synchronized (attachmentLock) {
            if (attachmentWriteToken != null && attachmentWriteToken.equals(token)) { attachmentWriteToken = null; attachmentWritePayload = null; attachmentWriteKind = null; attachmentWriteName = null; attachmentWriteMime = null; }
        }
    }
    @JavascriptInterface public String saveAttachmentBase64(String kind, String name, String mimeType, String encoded) {
        try {
            if (!"image".equals(kind) && !"file".equals(kind) && !"cover".equals(kind)) throw new IllegalArgumentException("Unsupported attachment type.");
            if (encoded == null || encoded.length() > (long) MAX_ATTACHMENT_BYTES * 4 / 3 + 16) throw new IllegalArgumentException("The attachment is too large to restore.");
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            if (bytes.length > MAX_ATTACHMENT_BYTES) throw new IllegalArgumentException("The attachment is too large to restore.");
            String prefix = "cover".equals(kind) ? "folder-cover" : ("image".equals(kind) ? "note-image" : "note-file");
            String path = WebAttachmentStorage.saveBytes(activity, bytes, prefix);
            return new JSONObject().put("ok", true).put("path", path).put("name", blank(name, "Attachment"))
                    .put("mimeType", blank(mimeType, ("image".equals(kind) || "cover".equals(kind)) ? "image/jpeg" : "application/octet-stream")).toString();
        } catch (Exception error) { return errorJson(error); }
    }
    @JavascriptInterface public String getTheme() {
        return activity.getSharedPreferences("unique_select_settings", 0).getString("theme", "DARK");
    }
    @JavascriptInterface public String setTheme(String theme) {
        if (!"DARK".equals(theme) && !"LIGHT".equals(theme)) return errorJson(new IllegalArgumentException("Unsupported theme."));
        activity.getSharedPreferences("unique_select_settings", 0).edit().putString("theme", theme).apply();
        return okJson();
    }
    @JavascriptInterface public String getBackupChunk(String token, int offset, int length) {
        synchronized (backupLock) {
            if (backupPayload == null || !backupToken.equals(token) || offset < 0 || length < 1 || offset >= backupPayload.length()) return "";
            int end = Math.min(backupPayload.length(), offset + Math.min(length, 48 * 1024));
            return backupPayload.substring(offset, end);
        }
    }
    @JavascriptInterface public void clearBackupPayload(String token) {
        synchronized (backupLock) { if (backupToken != null && backupToken.equals(token)) { backupToken=null; backupPayload=null; } }
    }

    JSONObject savePickedAttachment(String kind, Uri uri) throws Exception {
        if ("image".equals(kind) || "cover".equals(kind)) {
            WebAttachmentStorage.StoredFile stored = WebAttachmentStorage.saveNormalizedImage(activity, uri, "cover".equals(kind) ? "folder-cover" : "note-image");
            return new JSONObject().put("ok", true).put("kind", kind).put("path", stored.path).put("name", stored.name).put("mimeType", stored.mimeType);
        }
        WebAttachmentStorage.StoredFile stored = WebAttachmentStorage.saveFile(activity, uri, "folder-file".equals(kind) ? "folder-file" : "note-file");
        return new JSONObject().put("ok", true).put("kind", kind).put("path", stored.path).put("name", stored.name).put("mimeType", stored.mimeType);
    }

    String readBackup(Uri uri, char[] password) throws Exception {
        String displayName = queryDisplayName(uri);
        File temp = File.createTempFile("notes-restore-", ".backup", activity.getCacheDir());
        try {
            InputStream input = activity.getContentResolver().openInputStream(uri);
            if (input == null) throw new IllegalArgumentException("Could not open the selected backup.");
            try (InputStream source=input; FileOutputStream output=new FileOutputStream(temp)) { copy(source, output, MAX_BACKUP_BYTES); }
            String lower = displayName.toLowerCase();
            if (lower.endsWith(".7z")) return readSevenZip(temp, password);
            if (lower.endsWith(".zip")) return readZip(temp);
            long length = temp.length();
            if (length < 1 || length > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup file is empty or too large.");
            try (FileInputStream file = new FileInputStream(temp)) { return readUtf8(file, MAX_BACKUP_BYTES); }
        } finally { temp.delete(); }
    }

    private String readSevenZip(File archiveFile, char[] password) throws Exception {
        try (SevenZFile archive = password == null || password.length == 0 ? new SevenZFile(archiveFile) : new SevenZFile(archiveFile, password)) {
            SevenZArchiveEntry entry;
            while ((entry=archive.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase().endsWith(".json")) {
                    if (entry.getSize() < 1 || entry.getSize() > MAX_BACKUP_BYTES) throw new IllegalArgumentException("The archive entry is empty or too large.");
                    ByteArrayOutputStream output = new ByteArrayOutputStream((int) entry.getSize());
                    byte[] buffer = new byte[16 * 1024]; int total=0, count;
                    while ((count=archive.read(buffer)) >= 0) { if (count==0) continue; total+=count; if(total>MAX_BACKUP_BYTES)throw new IllegalArgumentException("The archive entry is too large."); output.write(buffer,0,count); }
                    return new String(output.toByteArray(), StandardCharsets.UTF_8);
                }
            }
        } catch (NoClassDefFoundError error) {
            throw new IllegalArgumentException("This 7z archive uses a compression method not included in this APK. Export as Notes JSON or a 7z Copy archive.");
        }
        throw new IllegalArgumentException("No Notes JSON file was found in this 7z archive.");
    }

    private String readZip(File zipFile) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry=zip.getNextEntry()) != null) if (!entry.isDirectory() && entry.getName().toLowerCase().endsWith(".json")) return readUtf8(zip, MAX_BACKUP_BYTES);
        }
        throw new IllegalArgumentException("No Notes JSON file was found in this ZIP archive.");
    }
    private String queryDisplayName(Uri uri) {
        try (android.database.Cursor cursor=activity.getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(cursor!=null&&cursor.moveToFirst())return cursor.getString(0);
        } catch(Exception ignored) { }
        return uri.getLastPathSegment()==null?"backup.json":uri.getLastPathSegment();
    }
    String stageBackupPayload(String content) {
        synchronized (backupLock) { backupToken=UUID.randomUUID().toString(); backupPayload=content; return backupToken; }
    }
    byte[] attachmentBytes(String path) throws Exception { return WebAttachmentStorage.readPlainBytes(safeAttachmentPath(path)); }

    private String safeAttachmentPath(String path) throws Exception {
        if(path==null||path.trim().isEmpty())throw new IllegalArgumentException("Attachment path is missing.");
        File root=WebAttachmentStorage.attachmentDirectory(activity).getCanonicalFile();
        File candidate=new File(path).getCanonicalFile();
        if(!candidate.getPath().startsWith(root.getPath()+File.separator))throw new SecurityException("Attachment path is outside app storage.");
        return candidate.getPath();
    }
    private static void copy(InputStream input, java.io.OutputStream output, long limit) throws Exception {
        byte[] buffer=new byte[16*1024];long total=0;int count;
        while((count=input.read(buffer))>=0){if(count==0)continue;total+=count;if(total>limit)throw new IllegalArgumentException("Backup file is too large.");output.write(buffer,0,count);}
    }
    private static String readUtf8(InputStream input, int limit) throws Exception {
        ByteArrayOutputStream output=new ByteArrayOutputStream();copy(input,output,limit);return new String(output.toByteArray(),StandardCharsets.UTF_8);
    }
    private static long utf8Length(String value) {
        long length = 0;
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current <= 0x7f) length++;
            else if (current <= 0x7ff) length += 2;
            else if (Character.isHighSurrogate(current) && i + 1 < value.length() && Character.isLowSurrogate(value.charAt(i + 1))) { length += 4; i++; }
            else if (Character.isSurrogate(current)) length++;
            else length += 3;
            if (length > MAX_BACKUP_BYTES) return length;
        }
        return length;
    }
    private static String extensionFor(String mime) {
        if(mime==null)return ".bin";
        if(mime.equals("image/jpeg"))return ".jpg";if(mime.equals("image/png"))return ".png";if(mime.equals("image/webp"))return ".webp";
        if(mime.equals("application/pdf"))return ".pdf";if(mime.equals("text/plain"))return ".txt";return ".bin";
    }
    private static String blank(String value, String fallback) { return value==null||value.trim().isEmpty()?fallback:value; }
    private static String okJson() { return "{\"ok\":true}"; }
    private static String errorJson(Throwable error) {
        try { return new JSONObject().put("ok",false).put("error",error.getMessage()==null?"Something went wrong.":error.getMessage()).toString(); }
        catch(Exception ignored) { return "{\"ok\":false,\"error\":\"Something went wrong.\"}"; }
    }
}
