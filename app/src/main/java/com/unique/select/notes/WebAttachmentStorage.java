package com.unique.select.notes;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Encrypted on-device storage for picked images and files (API 19-37). */
final class WebAttachmentStorage {
    static final long MAX_ATTACHMENT_BYTES = Long.MAX_VALUE;
    private static final String KEY_ALIAS = "unique-select-notes-web-v1";
    private static final String LEGACY_PREFS = "usn_legacy_vault";
    private static final String LEGACY_KEY_PREF = "k_v2";
    private static final byte[] MAGIC = "USNWEB1".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] MAGIC_LEGACY = "USNWEB2".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] MAGIC_APP_GCM = "USNWEB3".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_SIZE = 12;
    private static final int CBC_IV_SIZE = 16;

    static final class StoredFile {
        final String path;
        final String name;
        final String mimeType;
        StoredFile(String path, String name, String mimeType) {
            this.path = path; this.name = name; this.mimeType = mimeType;
        }
    }

    private WebAttachmentStorage() { }

    static File attachmentDirectory(Context context) {
        return new File(context.getFilesDir(), "attachments");
    }

    static StoredFile saveFile(Context context, Uri uri, String prefix) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        String name = queryName(resolver, uri);
        if (name == null || name.trim().isEmpty()) name = "attachment";
        String mime = resolver.getType(uri);
        if (mime == null || mime.trim().isEmpty()) mime = "application/octet-stream";
        File output = newAttachmentFile(context, prefix, ".usnfile");
        InputStream input = resolver.openInputStream(uri);
        if (input == null) throw new IllegalStateException("Could not read the selected file.");
        try (InputStream source = input) { encrypt(context, source, output); }
        catch (Exception error) { output.delete(); throw error; }
        return new StoredFile(output.getAbsolutePath(), name, mime);
    }

    static StoredFile saveNormalizedImage(Context context, Uri uri, String prefix) throws Exception {
        String rawMime = context.getContentResolver().getType(uri);
        String rawName = queryName(context.getContentResolver(), uri);
        if ("image/gif".equalsIgnoreCase(rawMime) || (rawName != null && rawName.toLowerCase().endsWith(".gif"))) {
            return saveFile(context, uri, prefix);
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Could not read the selected image.");
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth < 1 || bounds.outHeight < 1) throw new IllegalArgumentException("The selected file is not a supported image.");
        int sample = 1;
        while (bounds.outWidth / (sample * 2) > 2560 || bounds.outHeight / (sample * 2) > 1440) sample *= 2;
        BitmapFactory.Options decode = new BitmapFactory.Options();
        decode.inSampleSize = sample;
        decode.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Could not read the selected image.");
            bitmap = BitmapFactory.decodeStream(input, null, decode);
        }
        if (bitmap == null) throw new IllegalArgumentException("The selected image could not be decoded.");
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        boolean png = bitmap.hasAlpha();
        boolean compressed = bitmap.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, png ? 100 : 90, encoded);
        bitmap.recycle();
        if (!compressed) throw new IllegalStateException("Could not encode the selected image.");
        byte[] bytes = encoded.toByteArray();
        File output = newAttachmentFile(context, prefix, png ? ".png" : ".jpg");
        try (ByteArrayInputStream source = new ByteArrayInputStream(bytes)) { encrypt(context, source, output); }
        catch (Exception error) { output.delete(); throw error; }
        return new StoredFile(output.getAbsolutePath(), png ? "image.png" : "image.jpg", png ? "image/png" : "image/jpeg");
    }

    static String saveBytes(Context context, byte[] bytes, String prefix) throws Exception {
        if (bytes == null) throw new IllegalArgumentException("Attachment data is empty.");
        File output = newAttachmentFile(context, prefix, ".usnfile");
        try (ByteArrayInputStream source = new ByteArrayInputStream(bytes)) { encrypt(context, source, output); }
        catch (Exception error) { output.delete(); throw error; }
        return output.getAbsolutePath();
    }

    static InputStream openPlainStream(Context context, String path) throws Exception {
        BufferedInputStream input = new BufferedInputStream(new FileInputStream(new File(path).getCanonicalFile()));
        input.mark(MAGIC.length + 260 + IV_SIZE);
        byte[] header = new byte[MAGIC.length];
        int read = readSome(input, header);
        if (read == MAGIC.length && sameBytes(MAGIC, header)) {
            int aliasLength = input.read();
            if (aliasLength < 1 || aliasLength > 255) { input.close(); throw new IllegalArgumentException("Attachment header is corrupt."); }
            byte[] aliasBytes = new byte[aliasLength]; readFully(input, aliasBytes);
            byte[] iv = new byte[IV_SIZE]; readFully(input, iv);
            KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
            SecretKey key = (SecretKey) store.getKey(new String(aliasBytes, StandardCharsets.UTF_8), null);
            if (key == null) { input.close(); throw new IllegalStateException("The attachment encryption key is unavailable."); }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new CipherInputStream(input, cipher);
        }
        if (read == MAGIC_APP_GCM.length && sameBytes(MAGIC_APP_GCM, header)) {
            byte[] iv = new byte[IV_SIZE]; readFully(input, iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, legacyKey(context), new GCMParameterSpec(128, iv));
            return new CipherInputStream(input, cipher);
        }
        if (read == MAGIC_LEGACY.length && sameBytes(MAGIC_LEGACY, header)) {
            byte[] iv = new byte[CBC_IV_SIZE]; readFully(input, iv);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, legacyKey(context), new IvParameterSpec(iv));
            return new CipherInputStream(input, cipher);
        }
        input.reset();
        return input;
    }

    static byte[] readPlainBytes(Context context, String path) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        decryptTo(context, new File(path).getCanonicalFile(), out);
        return out.toByteArray();
    }

    static byte[] readPlainBytes(File source) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        decryptTo(null, source, out);
        return out.toByteArray();
    }

    static void copyPlainToStream(Context context, File source, OutputStream destination) throws Exception {
        decryptTo(context, source, destination);
    }

    static File exposePlainCopy(Context context, String path, String prefix) throws Exception {
        File source = new File(path).getCanonicalFile();
        if (!source.isFile()) throw new IllegalArgumentException("The attachment file is missing.");
        File sharedDir = new File(context.getCacheDir(), "shared_attachments");
        sharedDir.mkdirs();
        String extension = "";
        int dot = source.getName().lastIndexOf('.');
        if (dot > 0) extension = source.getName().substring(dot);
        File copy = new File(sharedDir, prefix.replaceAll("[^A-Za-z0-9_-]", "_") + "-" + UUID.randomUUID() + extension);
        try (FileOutputStream out = new FileOutputStream(copy)) { decryptTo(context, source, out); }
        catch (Exception error) { copy.delete(); throw error; }
        return copy;
    }

    /** Creates an unencrypted cache copy inside an isolated subdir keeping the exact display filename. */
    static File exposePlainNamedCopy(Context context, String path, String exactName) throws Exception {
        File source = new File(path).getCanonicalFile();
        if (!source.isFile()) throw new IllegalArgumentException("The attachment file is missing.");
        File baseDir = new File(new File(context.getCacheDir(), "shared_attachments"), UUID.randomUUID().toString());
        baseDir.mkdirs();
        String cleanName = exactName == null ? "" : exactName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").trim();
        if (cleanName.isEmpty()) cleanName = source.getName();
        File copy = new File(baseDir, cleanName);
        try (FileOutputStream out = new FileOutputStream(copy)) { decryptTo(context, source, out); }
        catch (Exception error) { copy.delete(); throw error; }
        return copy;
    }

    /** Encrypts updated bytes back into an existing attachment path inside app-private attachments directory. */
    static void overwriteBytes(Context context, String existingPath, byte[] bytes) throws Exception {
        File target = new File(existingPath).getCanonicalFile();
        File root = attachmentDirectory(context).getCanonicalFile();
        if (!target.getPath().startsWith(root.getPath() + File.separator)) {
            throw new SecurityException("Attachment path is outside app storage.");
        }
        if (bytes == null) bytes = new byte[0];
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (ByteArrayInputStream source = new ByteArrayInputStream(bytes)) { encrypt(context, source, tmp); }
        catch (Exception error) { tmp.delete(); throw error; }
        if (target.exists() && !target.delete()) {
            try (FileOutputStream out = new FileOutputStream(target, false);
                 FileInputStream in = new FileInputStream(tmp)) {
                copy(in, out);
            } finally {
                tmp.delete();
            }
            return;
        }
        if (!tmp.renameTo(target)) {
            try (FileOutputStream out = new FileOutputStream(target, false);
                 FileInputStream in = new FileInputStream(tmp)) {
                copy(in, out);
            } finally {
                tmp.delete();
            }
        }
    }

    private static void encrypt(Context context, InputStream source, File destination) throws Exception {
        if (Build.VERSION.SDK_INT >= 23) {
            Cipher ksCipher = null;
            try {
                SecretKey key = writeKeyApi23();
                ksCipher = Cipher.getInstance("AES/GCM/NoPadding");
                ksCipher.init(Cipher.ENCRYPT_MODE, key);
            } catch (Exception ignored) {
                ksCipher = null;
            }
            if (ksCipher != null) {
                byte[] alias = KEY_ALIAS.getBytes(StandardCharsets.UTF_8);
                try (FileOutputStream raw = new FileOutputStream(destination)) {
                    raw.write(MAGIC); raw.write(alias.length); raw.write(alias); raw.write(ksCipher.getIV());
                    try (CipherOutputStream encrypted = new CipherOutputStream(raw, ksCipher)) { copy(source, encrypted); }
                }
                return;
            }
        }
        SecretKey key = legacyKey(context);
        if (Build.VERSION.SDK_INT >= 21) {
            byte[] iv = new byte[IV_SIZE];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            try (FileOutputStream raw = new FileOutputStream(destination)) {
                raw.write(MAGIC_APP_GCM); raw.write(iv);
                try (CipherOutputStream encrypted = new CipherOutputStream(raw, cipher)) { copy(source, encrypted); }
            }
            return;
        }
        byte[] iv = new byte[CBC_IV_SIZE];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new IvParameterSpec(iv));
        try (FileOutputStream raw = new FileOutputStream(destination)) {
            raw.write(MAGIC_LEGACY); raw.write(iv);
            try (CipherOutputStream encrypted = new CipherOutputStream(raw, cipher)) { copy(source, encrypted); }
        }
    }

    private static void decryptTo(Context context, File source, OutputStream destination) throws Exception {
        try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(source))) {
            input.mark(MAGIC.length + 260 + IV_SIZE);
            byte[] header = new byte[MAGIC.length];
            int read = readSome(input, header);
            if (read == MAGIC.length && sameBytes(MAGIC, header)) {
                int aliasLength = input.read();
                if (aliasLength < 1 || aliasLength > 255) throw new IllegalArgumentException("Attachment header is corrupt.");
                byte[] aliasBytes = new byte[aliasLength]; readFully(input, aliasBytes);
                byte[] iv = new byte[IV_SIZE]; readFully(input, iv);
                KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
                SecretKey key = (SecretKey) store.getKey(new String(aliasBytes, StandardCharsets.UTF_8), null);
                if (key == null) throw new IllegalStateException("The attachment encryption key is unavailable.");
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
                try (CipherInputStream clear = new CipherInputStream(input, cipher)) { copy(clear, destination); }
                return;
            }
            if (read == MAGIC_APP_GCM.length && sameBytes(MAGIC_APP_GCM, header)) {
                byte[] iv = new byte[IV_SIZE]; readFully(input, iv);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, legacyKey(context), new GCMParameterSpec(128, iv));
                try (CipherInputStream clear = new CipherInputStream(input, cipher)) { copy(clear, destination); }
                return;
            }
            if (read == MAGIC_LEGACY.length && sameBytes(MAGIC_LEGACY, header)) {
                if (context == null) throw new IllegalStateException("Context is required to decrypt legacy attachment.");
                byte[] iv = new byte[CBC_IV_SIZE]; readFully(input, iv);
                Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
                cipher.init(Cipher.DECRYPT_MODE, legacyKey(context), new IvParameterSpec(iv));
                try (CipherInputStream clear = new CipherInputStream(input, cipher)) { copy(clear, destination); }
                return;
            }
            destination.write(header, 0, read);
            copy(input, destination);
        }
    }

    private static SecretKey writeKeyApi23() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        SecretKey existing = (SecretKey) store.getKey(KEY_ALIAS, null);
        if (existing != null) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }

    private static SecretKey legacyKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE);
        String encoded = prefs.getString(LEGACY_KEY_PREF, null);
        byte[] raw;
        if (encoded == null) {
            raw = new byte[32];
            new SecureRandom().nextBytes(raw);
            prefs.edit().putString(LEGACY_KEY_PREF, Base64.encodeToString(raw, Base64.NO_WRAP)).apply();
        } else {
            raw = Base64.decode(encoded, Base64.NO_WRAP);
        }
        return new SecretKeySpec(raw, "AES");
    }

    private static File newAttachmentFile(Context context, String prefix, String extension) {
        File directory = attachmentDirectory(context); directory.mkdirs();
        String safe = prefix.replaceAll("[^A-Za-z0-9_-]", "_");
        return new File(directory, safe + "-" + System.currentTimeMillis() + "-" + UUID.randomUUID() + extension);
    }

    private static String queryName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        } catch (Exception ignored) { }
        return uri.getLastPathSegment();
    }

    private static void copy(InputStream input, OutputStream output) throws Exception {
        byte[] buffer = new byte[16 * 1024]; int count;
        while ((count = input.read(buffer)) >= 0) if (count > 0) output.write(buffer, 0, count);
    }
    private static void copy(InputStream input, OutputStream output, int limit) throws Exception {
        byte[] buffer = new byte[16 * 1024]; int count; long total = 0;
        while ((count = input.read(buffer)) >= 0) if (count > 0) {
            total += count;
            if (total > limit) throw new IllegalArgumentException("Attachments are limited to 64 MB.");
            output.write(buffer, 0, count);
        }
    }
    private static int readSome(InputStream input, byte[] target) throws Exception {
        int offset = 0, count;
        while (offset < target.length && (count = input.read(target, offset, target.length - offset)) >= 0) offset += count;
        return offset;
    }
    private static void readFully(InputStream input, byte[] target) throws Exception {
        if (readSome(input, target) != target.length) throw new IllegalArgumentException("Attachment header is truncated.");
    }
    private static boolean sameBytes(byte[] left, byte[] right) {
        if (left.length != right.length) return false;
        for (int i = 0; i < left.length; i++) if (left[i] != right[i]) return false;
        return true;
    }
}
