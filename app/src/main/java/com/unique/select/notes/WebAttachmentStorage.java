package com.unique.select.notes;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Android Keystore encrypted storage used only for picked attachments. */
final class WebAttachmentStorage {
    private static final int MAX_ATTACHMENT_BYTES = 20 * 1024 * 1024;
    private static final String KEY_ALIAS = "unique-select-notes-web-v1";
    private static final byte[] MAGIC = "USNWEB1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_SIZE = 12;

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
        try (InputStream source = input) { encrypt(source, output); }
        catch (Exception error) { output.delete(); throw error; }
        return new StoredFile(output.getAbsolutePath(), name, mime);
    }

    static StoredFile saveNormalizedImage(Context context, Uri uri, String prefix) throws Exception {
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
        if (bytes.length > MAX_ATTACHMENT_BYTES) throw new IllegalArgumentException("The selected image is too large to save.");
        File output = newAttachmentFile(context, prefix, ".usnimg");
        try (InputStream source = new java.io.ByteArrayInputStream(bytes)) { encrypt(source, output); }
        catch (Exception error) { output.delete(); throw error; }
        String mime = png ? "image/png" : "image/jpeg";
        return new StoredFile(output.getAbsolutePath(), "Image", mime);
    }

    static String saveBytes(Context context, byte[] bytes, String prefix) throws Exception {
        if (bytes == null || bytes.length > MAX_ATTACHMENT_BYTES) throw new IllegalArgumentException("The attachment is too large to save.");
        File output = newAttachmentFile(context, prefix, ".usnfile");
        try (InputStream source = new java.io.ByteArrayInputStream(bytes)) { encrypt(source, output); }
        catch (Exception error) { output.delete(); throw error; }
        return output.getAbsolutePath();
    }

    static byte[] readPlainBytes(String path) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        copyPlainTo(path, output);
        return output.toByteArray();
    }

    static void copyPlainTo(String path, File destination) throws Exception {
        File source = new File(path).getCanonicalFile();
        File root = null;
        // The bridge performs the app-directory containment check before calling this method.
        if (!source.isFile()) throw new IllegalArgumentException("Attachment is unavailable.");
        File parent = destination.getParentFile();
        if (parent != null) parent.mkdirs();
        try (FileOutputStream output = new FileOutputStream(destination)) { decryptTo(source, output); }
    }

    private static void copyPlainTo(String path, OutputStream destination) throws Exception {
        File source = new File(path).getCanonicalFile();
        if (!source.isFile()) throw new IllegalArgumentException("Attachment is unavailable.");
        decryptTo(source, destination);
    }

    private static void encrypt(InputStream source, File destination) throws Exception {
        SecretKey key = writeKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] alias = KEY_ALIAS.getBytes(StandardCharsets.UTF_8);
        if (alias.length < 1 || alias.length > 255) throw new IllegalStateException("Attachment key identifier is invalid.");
        try (FileOutputStream raw = new FileOutputStream(destination)) {
            raw.write(MAGIC); raw.write(alias.length); raw.write(alias); raw.write(cipher.getIV());
            try (CipherOutputStream encrypted = new CipherOutputStream(raw, cipher)) { copy(source, encrypted, MAX_ATTACHMENT_BYTES); }
        }
    }

    private static void decryptTo(File source, OutputStream destination) throws Exception {
        try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(source))) {
            input.mark(MAGIC.length + 260 + IV_SIZE);
            byte[] header = new byte[MAGIC.length];
            int read = readSome(input, header);
            if (read != MAGIC.length || !sameBytes(MAGIC, header)) {
                destination.write(header, 0, read); copy(input, destination); return;
            }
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
        }
    }

    private static SecretKey writeKey() throws Exception {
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
            if (total > limit) throw new IllegalArgumentException("Attachments are limited to 20 MB.");
            output.write(buffer, 0, count);
        }
    }
    private static int readSome(InputStream input, byte[] target) throws Exception {
        int offset=0, count;
        while (offset<target.length && (count=input.read(target,offset,target.length-offset))>=0) offset+=count;
        return offset;
    }
    private static void readFully(InputStream input, byte[] target) throws Exception {
        if(readSome(input,target)!=target.length)throw new IllegalArgumentException("Attachment header is truncated.");
    }
    private static boolean sameBytes(byte[] left, byte[] right) {
        if(left.length!=right.length)return false;
        for(int i=0;i<left.length;i++)if(left[i]!=right[i])return false;
        return true;
    }
}
