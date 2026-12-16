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
 * Resilient AES-256 Private Space Access Gate Lock.
 * Tries AndroidKeyStore AES-256-GCM first and automatically falls back to app-private AES-256-GCM/CBC
 * if an OEM Keystore is unavailable or invalidated, preventing "Keystore operation failed" errors.
 */
final class PrivateVaultStorage {
    private static final String GATE_FILE = "private_gate.usnlock";
    private static final String LEGACY_VAULT_FILE = "private_vault.usnvault";
    private static final String KEY_ALIAS = "unique-select-notes-private-v1";
    private static final String LEGACY_PREFS = "usn_private_legacy";
    private static final String LEGACY_KEY = "pv_k1";
    private static final byte[] MAGIC_GCM = "USNPV1".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] MAGIC_CBC = "USNPV2".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] MAGIC_APP_GCM = "USNPV3".getBytes(StandardCharsets.US_ASCII);

    private PrivateVaultStorage() { }

    static File gateFile(Context context) { return new File(context.getFilesDir(), GATE_FILE); }
    static File legacyVaultFile(Context context) { return new File(context.getFilesDir(), LEGACY_VAULT_FILE); }

    static boolean hasLegacyVault(Context context) {
        File f = legacyVaultFile(context);
        return f.isFile() && f.length() > MAGIC_GCM.length;
    }

    static void deleteLegacyVault(Context context) {
        File f = legacyVaultFile(context);
        if (f.exists()) f.delete();
    }

    static void sealAccessGate(Context context, String tokenJson) throws Exception {
        byte[] plain = (tokenJson == null ? "{\"gate\":\"unlocked\"}" : tokenJson).getBytes(StandardCharsets.UTF_8);
        try {
            encryptWithKeyStore(context, gateFile(context), plain);
        } catch (Exception ksError) {
            clearKeyStoreAlias();
            encryptWithAppKey(context, gateFile(context), plain);
        }
    }

    static String openAccessGate(Context context) throws Exception {
        File gf = gateFile(context);
        if (!gf.isFile()) {
            sealAccessGate(context, "{\"gate\":\"usn-private-267\",\"ts\":" + System.currentTimeMillis() + "}");
        }
        try {
            return decryptFromFile(context, gf);
        } catch (Exception brokenGateOrKeystore) {
            // OEM Keystore invalidated or unreadable: reseal cleanly with resilient AES-256 app key
            clearKeyStoreAlias();
            if (gf.exists()) gf.delete();
            String fresh = "{\"gate\":\"usn-private-267\",\"ts\":" + System.currentTimeMillis() + "}";
            encryptWithAppKey(context, gf, fresh.getBytes(StandardCharsets.UTF_8));
            return decryptFromFile(context, gf);
        }
    }

    static String loadLegacyVault(Context context) throws Exception {
        File target = legacyVaultFile(context);
        if (!target.isFile()) return "{\"notes\":[],\"folders\":[]}";
        return decryptFromFile(context, target);
    }

    private static void clearKeyStoreAlias() {
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS);
        } catch (Exception ignored) { }
    }

    private static void encryptWithKeyStore(Context context, File target, byte[] plain) throws Exception {
        if (Build.VERSION.SDK_INT < 23) {
            encryptWithAppKey(context, target, plain);
            return;
        }
        File tmp = new File(context.getFilesDir(), target.getName() + ".tmp");
        try {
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
            if (target.exists()) target.delete();
            if (!tmp.renameTo(target)) throw new IllegalStateException("Could not write gate file.");
        } catch (Exception e) {
            tmp.delete();
            throw e;
        }
    }

    private static void encryptWithAppKey(Context context, File target, byte[] plain) throws Exception {
        File tmp = new File(context.getFilesDir(), target.getName() + ".tmp");
        try {
            SecretKey key = getOrCreateAppAesKey(context);
            if (Build.VERSION.SDK_INT >= 21) {
                byte[] iv = new byte[12];
                new SecureRandom().nextBytes(iv);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(MAGIC_APP_GCM);
                    fos.write(iv.length);
                    fos.write(iv);
                    try (CipherOutputStream cos = new CipherOutputStream(fos, cipher)) {
                        cos.write(plain);
                    }
                }
            } else {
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
            if (!tmp.renameTo(target)) throw new IllegalStateException("Could not seal AES-256 gate.");
        } catch (Exception e) {
            tmp.delete();
            throw e;
        }
    }

    private static String decryptFromFile(Context context, File target) throws Exception {
        try (FileInputStream fis = new FileInputStream(target)) {
            byte[] magic = new byte[MAGIC_GCM.length];
            int n = readFully(fis, magic);
            if (n != magic.length) throw new IllegalStateException("Private gate header is corrupt.");
            if (same(magic, MAGIC_GCM)) {
                int ivLen = fis.read();
                if (ivLen < 8 || ivLen > 32) throw new IllegalStateException("Private gate IV invalid.");
                byte[] iv = new byte[ivLen];
                if (readFully(fis, iv) != ivLen) throw new IllegalStateException("Private gate truncated.");
                KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
                ks.load(null);
                SecretKey key = (SecretKey) ks.getKey(KEY_ALIAS, null);
                if (key == null) throw new IllegalStateException("AES-256 gate key unavailable.");
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
                return readStreamUtf8(new CipherInputStream(fis, cipher));
            }
            if (same(magic, MAGIC_APP_GCM)) {
                int ivLen = fis.read();
                if (ivLen < 8 || ivLen > 32) throw new IllegalStateException("Private gate IV invalid.");
                byte[] iv = new byte[ivLen];
                if (readFully(fis, iv) != ivLen) throw new IllegalStateException("Private gate truncated.");
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateAppAesKey(context), new GCMParameterSpec(128, iv));
                return readStreamUtf8(new CipherInputStream(fis, cipher));
            }
            if (same(magic, MAGIC_CBC)) {
                byte[] iv = new byte[16];
                if (readFully(fis, iv) != 16) throw new IllegalStateException("Private gate truncated.");
                Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateAppAesKey(context), new IvParameterSpec(iv));
                return readStreamUtf8(new CipherInputStream(fis, cipher));
            }
            throw new IllegalStateException("Unsupported gate format.");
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

    private static SecretKey getOrCreateAppAesKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE);
        String enc = prefs.getString(LEGACY_KEY, null);
        byte[] raw;
        if (enc == null) {
            raw = new byte[32];
            new SecureRandom().nextBytes(raw);
            prefs.edit().putString(LEGACY_KEY, Base64.encodeToString(raw, Base64.NO_WRAP)).commit();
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
