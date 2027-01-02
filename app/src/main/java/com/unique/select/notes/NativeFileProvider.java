package com.unique.select.notes;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Process-local content URIs supporting read-only or two-way writable cache sync for attachment editing. */
public final class NativeFileProvider extends ContentProvider {
    private static final class TrackedEdit {
        final File cacheFile;
        final String targetAttachmentPath;
        byte[] lastDigest;
        TrackedEdit(File cacheFile, String targetAttachmentPath, byte[] lastDigest) {
            this.cacheFile = cacheFile; this.targetAttachmentPath = targetAttachmentPath; this.lastDigest = lastDigest;
        }
    }

    private static final Map<String, File> EXPOSED = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> WRITABLE = new ConcurrentHashMap<>();
    private static final Map<String, TrackedEdit> SYNC_TRACKED = new ConcurrentHashMap<>();

    static Uri expose(Context context, File file) throws IOException {
        return exposeInternal(context, file, false, null);
    }

    static Uri exposeWritable(Context context, File file) throws IOException {
        return exposeInternal(context, file, true, null);
    }

    static Uri exposeWritableWithSync(Context context, File file, String targetAttachmentPath) throws IOException {
        return exposeInternal(context, file, true, targetAttachmentPath);
    }

    /** Exposes a validated device storage file (checked by NotesBridge.safeDevicePath) via FileProvider URI. */
    static Uri exposeDeviceFile(Context context, File file, boolean writable) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("File not found.");
        File canonical = file.getCanonicalFile();
        String id = UUID.randomUUID().toString();
        EXPOSED.put(id, canonical);
        if (writable) WRITABLE.put(id, Boolean.TRUE);
        return Uri.parse("content://" + context.getPackageName() + ".files/" + id + "/" + Uri.encode(canonical.getName()));
    }

    private static Uri exposeInternal(Context context, File file, boolean writable, String syncTargetPath) throws IOException {
        File canonical = file.getCanonicalFile();
        File cache = context.getCacheDir().getCanonicalFile();
        if (!canonical.getPath().startsWith(cache.getPath() + File.separator)) {
            throw new SecurityException("Only app cache files can be shared.");
        }
        String id = UUID.randomUUID().toString();
        EXPOSED.put(id, canonical);
        if (writable) WRITABLE.put(id, Boolean.TRUE);
        if (syncTargetPath != null && !syncTargetPath.isEmpty()) {
            SYNC_TRACKED.put(id, new TrackedEdit(canonical, syncTargetPath, digestFile(canonical)));
        }
        return Uri.parse("content://" + context.getPackageName() + ".files/" + id + "/" + Uri.encode(canonical.getName()));
    }

    private static String extractId(Uri uri) {
        if (uri == null) return null;
        java.util.List<String> segs = uri.getPathSegments();
        if (segs != null && !segs.isEmpty()) return segs.get(0);
        return uri.getLastPathSegment();
    }

    /** Syncs any external app writes on tracked cache copies back into encrypted attachment storage. */
    static boolean syncAllWritableChanges(Context context) {
        boolean anyChanged = false;
        for (TrackedEdit entry : SYNC_TRACKED.values()) {
            try {
                if (entry.cacheFile == null || !entry.cacheFile.isFile()) continue;
                byte[] curBytes = readAllBytes(entry.cacheFile);
                byte[] curDigest = sha256(curBytes);
                if (!MessageDigest.isEqual(entry.lastDigest, curDigest)) {
                    WebAttachmentStorage.overwriteBytes(context, entry.targetAttachmentPath, curBytes);
                    entry.lastDigest = curDigest;
                    anyChanged = true;
                }
            } catch (Exception ignored) { }
        }
        return anyChanged;
    }

    static void updateTrackedCacheForAttachment(String targetAttachmentPath, byte[] bytes) {
        if (targetAttachmentPath == null) return;
        byte[] d = sha256(bytes == null ? new byte[0] : bytes);
        for (TrackedEdit entry : SYNC_TRACKED.values()) {
            if (targetAttachmentPath.equals(entry.targetAttachmentPath) && entry.cacheFile != null) {
                try (FileOutputStream out = new FileOutputStream(entry.cacheFile, false)) {
                    out.write(bytes == null ? new byte[0] : bytes);
                    entry.lastDigest = d;
                } catch (Exception ignored) { }
            }
        }
    }

    private static byte[] readAllBytes(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) if (n > 0) out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static byte[] digestFile(File file) {
        try { return file != null && file.isFile() ? sha256(readAllBytes(file)) : new byte[0]; }
        catch (Exception ignored) { return new byte[0]; }
    }

    private static byte[] sha256(byte[] data) {
        try { return MessageDigest.getInstance("SHA-256").digest(data); }
        catch (Exception ignored) { return new byte[0]; }
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        File file = find(uri);
        String extension = MimeTypeMap.getFileExtensionFromUrl(file.getName());
        String type = extension == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase());
        return type == null ? "application/octet-stream" : type;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String id = extractId(uri);
        boolean canWrite = id != null && Boolean.TRUE.equals(WRITABLE.get(id));
        String m = mode == null ? "r" : mode.toLowerCase();
        if (canWrite && m.contains("w")) {
            File file = findAny(uri);
            int flags = ParcelFileDescriptor.parseMode(m);
            return ParcelFileDescriptor.open(file, flags);
        }
        if (!"r".equals(m)) throw new FileNotFoundException("This file is read-only.");
        File file = find(uri);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sortOrder) {
        File file = find(uri);
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor cursor = new MatrixCursor(columns);
        Object[] row = new Object[columns.length];
        for (int i=0;i<columns.length;i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i]=file.getName();
            else if (OpenableColumns.SIZE.equals(columns[i])) row[i]=file.length();
        }
        cursor.addRow(row);
        return cursor;
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("Read-only provider"); }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }

    private File find(Uri uri) {
        String id = extractId(uri);
        File file = id == null ? null : EXPOSED.get(id);
        if (file == null || !file.isFile()) throw new IllegalArgumentException("Shared file is no longer available.");
        return file;
    }

    private File findAny(Uri uri) {
        String id = extractId(uri);
        File file = id == null ? null : EXPOSED.get(id);
        if (file == null) throw new IllegalArgumentException("Target file is no longer available.");
        return file;
    }
}
