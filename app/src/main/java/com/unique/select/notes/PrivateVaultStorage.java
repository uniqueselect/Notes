package com.unique.select.notes;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256 encrypted on-device storage for Private Space notes and folders.
 * Separate from standard IndexedDB so Private Space content stays encrypted at rest.
 */
final class PrivateVaultStorage {
    private static final String FILE_NAME = "private_vault.usnvault";
    private static final String KEY_ALIAS = "unique-select-notes-private-v1";
    private static final String LEGACY_PREFS = "usn_private_legacy";
    private static final String LEGACY_KEY = "pv_k1";
    private static final byte[] MAGIC_GCM = "USNPV1".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] MAGIC_CBC = "USNPV2".getBytes(StandardCharsets.US_ASCII);

    private PrivateVaultStorage() { }

    static File vaultFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    static boolean hasVault(Context context) {
        File f = vaultFile(context);
        return f.isFile() && f.length() > MAGIC_GCM.length;
    }

    static void saveVault(Context context, String json) throws Exception {
        byte[] plain = (json == null ? "{\"notes\":[],\"folders\":[]}" : json).getBytes(StandardCharsets.UTF_8);
        File target = vaultFile(context);
        File tmp = new File(context.getFilesDir(), FILE_NAME + ".tmp");
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                SecretKey key = getOrCreateApi23Key();
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, key);
                byte[] iv = cipher.getIV();
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(MAGIC_GCM);
                    fos.write(iv.length);
                    fos.write(iv);
                    try (CipherOutputStream cos = new CipherOutputStream(fos, cipher)) {
                        cos.write(plain);
                    }
                }
            } else {
                SecretKey key = getOrCreateLegacyKey(context);
                byte[] iv = new byte[16];
                new SecureRandom().nextBytes(iv);
                Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
                cipher.init(Cipher.ENCRYPT_MODE, key, new IvParameterSpec(iv));
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(MAGIC_CBC);
                    fos.write(iv);
                    try (CipherOutputStream cos = new CipherOutputStream(fos, cipher)) {
                        cos.write(plain);
                    }
                }
            }
            if (target.exists()) target.delete();
            if (!tmp.renameTo(target)) throw new IllegalStateException("Could not write Private Vault.");
        } catch (Exception e) {
            tmp.delete();
            throw e;
        }
    }

    static String loadVault(Context context) throws Exception {
        File target = vaultFile(context);
        if (!target.isFile()) return "{\"notes\":[],\"folders\":[]}";
        try (FileInputStream fis = new FileInputStream(target)) {
            byte[] magic = new byte[MAGIC_GCM.length];
            int n = readFully(fis, magic);
            if (n != magic.length) throw new IllegalStateException("Private Vault is corrupt.");
            if (same(magic, MAGIC_GCM)) {
                int ivLen = fis.read();
                if (ivLen < 8 || ivLen > 32) throw new IllegalStateException("Private Vault IV invalid.");
                byte[] iv = new byte[ivLen];
                if (readFully(fis, iv) != ivLen) throw new IllegalStateException("Private Vault truncated.");
                KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
                ks.load(null);
                SecretKey key = (SecretKey) ks.getKey(KEY_ALIAS, null);
                if (key == null) throw new IllegalStateException("Private Vault key unavailable.");
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
                return readStreamUtf8(new CipherInputStream(fis, cipher));
            }
            if (same(magic, MAGIC_CBC)) {
                byte[] iv = new byte[16];
                if (readFully(fis, iv) != 16) throw new IllegalStateException("Private Vault truncated.");
                Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateLegacyKey(context), new IvParameterSpec(iv));
                return readStreamUtf8(new CipherInputStream(fis, cipher));
            }
            throw new IllegalStateException("Unsupported Private Vault format.");
        }
    }

    private static SecretKey getOrCreateApi23Key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey existing = (SecretKey) ks.getKey(KEY_ALIAS, null);
        if (existing != null) return existing;
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return gen.generateKey();
    }

    private static SecretKey getOrCreateLegacyKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE);
        String enc = prefs.getString(LEGACY_KEY, null);
        byte[] raw;
        if (enc == null) {
            raw = new byte[32];
            new SecureRandom().nextBytes(raw);
            prefs.edit().putString(LEGACY_KEY, Base64.encodeToString(raw, Base64.NO_WRAP)).apply();
        } else {
            raw = Base64.decode(enc, Base64.NO_WRAP);
        }
        return new SecretKeySpec(raw, "AES");
    }

    private static int readFully(FileInputStream in, byte[] dst) throws Exception {
        int off = 0, r;
        while (off < dst.length && (r = in.read(dst, off, dst.length - off)) >= 0) off += r;
        return off;
    }

    private static String readStreamUtf8(CipherInputStream cis) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        try {
            while ((n = cis.read(buf)) >= 0) if (n > 0) out.write(buf, 0, n);
        } finally {
            cis.close();
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static boolean same(byte[] a, byte[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) if (a[i] != b[i]) return false;
        return true;
    }
}
